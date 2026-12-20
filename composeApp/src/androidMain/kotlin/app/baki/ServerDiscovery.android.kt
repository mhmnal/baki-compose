package app.baki

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

private const val BEACON_PORT = 43871
private const val PROBE_PORT = 43872
private const val MDNS_SERVICE_TYPE = "_baki._tcp."
private const val DISCOVERY_TIMEOUT_MS = 2_800L
private const val BEACON_LISTEN_MS = 2_400L
private const val PROBE_TIMEOUT_MS = 1_800L
private const val PING_TIMEOUT_MS = 1_500

private fun isLanWifiCaps(caps: NetworkCapabilities?): Boolean {
    if (caps == null) return false
    val isLanTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    // Require internet capability on the default network so Wireless Android Auto's secondary
    // P2P Wi-Fi link (no NET_CAPABILITY_INTERNET) never looks like home Wi-Fi.
    return isLanTransport && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

actual fun currentNetworkState(): NetworkState {
    val context = AppCtx.ctx ?: return NetworkState(isLanWifi = true, networkKey = 1L)
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkState(isLanWifi = true, networkKey = 1L)
    val network = runCatching { cm.activeNetwork }.getOrNull()
        ?: return NetworkState(isLanWifi = false, networkKey = 0L)
    val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
    val onWifi = isLanWifiCaps(caps)
    return NetworkState(
        isLanWifi = onWifi,
        networkKey = if (onWifi) network.networkHandle else 0L,
    )
}

actual fun observeLanWifiChanges(onAvailable: (Long) -> Unit): () -> Unit {
    val context = AppCtx.ctx ?: return {}
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return {}
    var lastNotifiedHandle = 0L
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
            if (isLanWifiCaps(caps)) {
                val handle = network.networkHandle
                if (handle != lastNotifiedHandle) {
                    lastNotifiedHandle = handle
                    onAvailable(handle)
                }
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (isLanWifiCaps(networkCapabilities)) {
                val handle = network.networkHandle
                if (handle != lastNotifiedHandle) {
                    lastNotifiedHandle = handle
                    onAvailable(handle)
                }
            }
        }

        override fun onLost(network: Network) {
            if (network.networkHandle == lastNotifiedHandle) {
                lastNotifiedHandle = 0L
            }
        }
    }
    val registered = runCatching {
        cm.registerDefaultNetworkCallback(callback)
        true
    }.getOrDefault(false)
    if (!registered) return {}
    return {
        runCatching { cm.unregisterNetworkCallback(callback) }
    }
}

actual fun localLanIpv4(): String? = activeWifiIpv4s().firstOrNull()?.hostAddress

/**
 * Returns site-local IPv4 addresses belonging to the active Wi-Fi/Ethernet network only,
 * avoiding secondary P2P interfaces such as Wireless Android Auto.
 */
private fun activeWifiIpv4s(): List<Inet4Address> {
    val context = AppCtx.ctx
    val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    if (cm != null) {
        val active = runCatching { cm.activeNetwork }.getOrNull()
        val caps = active?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        if (active != null && isLanWifiCaps(caps)) {
            val fromLink = runCatching {
                cm.getLinkProperties(active)?.linkAddresses.orEmpty()
                    .mapNotNull { it.address as? Inet4Address }
                    .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
                    .distinctBy { it.hostAddress }
            }.getOrDefault(emptyList())
            if (fromLink.isNotEmpty()) return fromLink
        }
    }
    return runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { iface ->
                val name = iface.name.lowercase()
                iface.isUp && !iface.isLoopback && !name.startsWith("p2p") && !name.startsWith("rmnet")
            }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { ia -> ia.address as? Inet4Address }
            .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
            .distinctBy { it.hostAddress }
    }.getOrDefault(emptyList())
}

private fun parseBeaconJson(text: String, senderHost: String, source: String): DiscoveredServer? {
    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
    val app = obj.optString("app")
    if (app != "baki" && app != "scheme") return null
    val port = obj.optInt("plainPort", obj.optInt("port", 8787))
    if (port <= 0) return null
    val name = obj.optString("host").takeIf { it.isNotBlank() }
    return DiscoveredServer("http://$senderHost:$port", senderHost, port, name = name, source = source)
}

private fun verifyPing(candidate: DiscoveredServer): Boolean = runCatching {
    val conn = (URL("${candidate.url}/api/ping").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = PING_TIMEOUT_MS
        readTimeout = PING_TIMEOUT_MS
        useCaches = false
    }
    try {
        conn.responseCode in 200..299
    } finally {
        conn.disconnect()
    }
}.getOrDefault(false)

/**
 * Races all 3 channels that grab-tracker already advertises:
 * 1. mDNS (_baki._tcp) via Android NsdManager
 * 2. UDP 43871 broadcast beacon (2s server heartbeat)
 * 3. UDP 43872 unicast /24 probe on the active Wi-Fi subnet
 * The first candidate that answers GET /api/ping wins and cancels the remaining probes.
 */
actual suspend fun discoverBakiServer(): DiscoveredServer? = withContext(Dispatchers.IO) {
    if (!currentNetworkState().isLanWifi) return@withContext null

    withTimeoutOrNull(DISCOVERY_TIMEOUT_MS) {
        coroutineScope {
            val found = Channel<DiscoveredServer>(Channel.UNLIMITED)
            val pending = AtomicInteger(3)
            fun launchChannel(block: suspend () -> DiscoveredServer?) = launch {
                try {
                    block()?.let { if (verifyPing(it)) found.trySend(it) }
                } finally {
                    if (pending.decrementAndGet() == 0) found.close()
                }
            }

            launchChannel { discoverViaMdns() }
            launchChannel { discoverViaUdpBeacon() }
            launchChannel { discoverViaUdpProbe() }

            val winner = found.receiveCatching().getOrNull()
            coroutineContext.cancelChildren()
            found.close()
            winner
        }
    }
}

private suspend fun discoverViaMdns(): DiscoveredServer? = withTimeoutOrNull(2_200L) {
    val context = AppCtx.ctx ?: return@withTimeoutOrNull null
    val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return@withTimeoutOrNull null
    val result = Channel<DiscoveredServer>(Channel.UNLIMITED)
    val executor = Executors.newSingleThreadExecutor()
    val activeInfoCallbacks = mutableListOf<Any>()

    val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
        override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
        override fun onDiscoveryStarted(regType: String?) {}
        override fun onDiscoveryStopped(serviceType: String?) {}
        override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (Build.VERSION.SDK_INT >= 34) {
                val infoCb = object : NsdManager.ServiceInfoCallback {
                    override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                    override fun onServiceLost() {}
                    override fun onServiceInfoCallbackUnregistered() {}
                    override fun onServiceUpdated(info: NsdServiceInfo) {
                        val host = info.hostAddresses
                            .filterIsInstance<Inet4Address>()
                            .firstOrNull { !it.isLoopbackAddress }
                            ?.hostAddress ?: return
                        val plainPort = info.attributes["plainPort"]
                            ?.let { String(it).toIntOrNull() }
                            ?.takeIf { it > 0 }
                            ?: info.port.takeIf { it > 0 }
                            ?: 8787
                        result.trySend(
                            DiscoveredServer(
                                url = "http://$host:$plainPort",
                                host = host,
                                port = plainPort,
                                name = info.serviceName,
                                source = "mdns",
                            ),
                        )
                    }
                }
                synchronized(activeInfoCallbacks) { activeInfoCallbacks.add(infoCb) }
                runCatching { nsd.registerServiceInfoCallback(serviceInfo, executor, infoCb) }
            } else {
                @Suppress("DEPRECATION")
                runCatching {
                    nsd.resolveService(
                        serviceInfo,
                        object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = (info.host as? Inet4Address)?.hostAddress
                                    ?: info.host?.hostAddress
                                    ?: return
                                val plainPort = info.attributes["plainPort"]
                                    ?.let { String(it).toIntOrNull() }
                                    ?.takeIf { it > 0 }
                                    ?: info.port.takeIf { it > 0 }
                                    ?: 8787
                                result.trySend(
                                    DiscoveredServer(
                                        url = "http://$host:$plainPort",
                                        host = host,
                                        port = plainPort,
                                        name = info.serviceName,
                                        source = "mdns",
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    val started = runCatching {
        nsd.discoverServices(MDNS_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        true
    }.getOrDefault(false)
    if (!started) {
        executor.shutdownNow()
        return@withTimeoutOrNull null
    }
    try {
        for (candidate in result) {
            if (verifyPing(candidate)) return@withTimeoutOrNull candidate
        }
        null
    } finally {
        runCatching { nsd.stopServiceDiscovery(discoveryListener) }
        if (Build.VERSION.SDK_INT >= 34) {
            synchronized(activeInfoCallbacks) {
                for (cb in activeInfoCallbacks) {
                    runCatching { nsd.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback) }
                }
            }
        }
        executor.shutdownNow()
        result.close()
    }
}

private suspend fun discoverViaUdpBeacon(): DiscoveredServer? = withContext(Dispatchers.IO) {
    val socket = runCatching {
        DatagramSocket(null).apply {
            reuseAddress = true
            broadcast = true
            bind(InetSocketAddress(BEACON_PORT))
        }
    }.getOrNull() ?: return@withContext null

    try {
        val deadline = System.currentTimeMillis() + BEACON_LISTEN_MS
        val buffer = ByteArray(2048)
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).toInt()
            if (remaining <= 0) break
            socket.soTimeout = min(remaining, 300)
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            }
            val host = packet.address.hostAddress ?: continue
            val text = String(packet.data, packet.offset, packet.length)
            parseBeaconJson(text, host, source = "beacon")?.let { return@withContext it }
        }
    } catch (_: Exception) {
        // fall through to other channels
    } finally {
        runCatching { socket.close() }
    }
    null
}

private suspend fun discoverViaUdpProbe(): DiscoveredServer? = withContext(Dispatchers.IO) {
    val locals = activeWifiIpv4s().take(2)
    if (locals.isEmpty()) return@withContext null

    for (local in locals) {
        val parts = local.hostAddress?.split(".")
        if (parts == null || parts.size != 4) continue
        val base = "${parts[0]}.${parts[1]}.${parts[2]}"
        val own = local.hostAddress
        val payload = "baki?".toByteArray()
        val socket = runCatching { DatagramSocket() }.getOrNull() ?: continue
        try {
            socket.soTimeout = 120
            for (n in 1..254) {
                val host = "$base.$n"
                if (host == own) continue
                runCatching {
                    val target = InetAddress.getByName(host)
                    socket.send(DatagramPacket(payload, payload.size, target, PROBE_PORT))
                }
            }

            val deadline = System.currentTimeMillis() + PROBE_TIMEOUT_MS
            val buffer = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                val remaining = (deadline - System.currentTimeMillis()).toInt()
                if (remaining <= 0) break
                socket.soTimeout = min(remaining, 250)
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val host = packet.address.hostAddress ?: continue
                val text = String(packet.data, packet.offset, packet.length)
                parseBeaconJson(text, host, source = "probe")?.let { return@withContext it }
            }
        } catch (_: Exception) {
            // try the next local interface
        } finally {
            runCatching { socket.close() }
        }
    }
    null
}
