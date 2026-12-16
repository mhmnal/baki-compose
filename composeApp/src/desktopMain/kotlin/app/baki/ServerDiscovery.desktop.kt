package app.baki

import java.net.Inet4Address
import java.net.NetworkInterface

/** The phone finds its own server; the desk is normally the host. */
actual suspend fun discoverBakiServer(): DiscoveredServer? = null

actual fun currentNetworkState(): NetworkState = NetworkState(isLanWifi = true, networkKey = 1L)

actual fun observeLanWifiChanges(onAvailable: (Long) -> Unit): () -> Unit = {}

/** Picks the laptop's live site-local LAN IPv4 (preferring Wi-Fi/Ethernet over docker/virtual bridges). */
actual fun localLanIpv4(): String? = runCatching {
    val candidates = NetworkInterface.getNetworkInterfaces().toList()
        .filter { iface -> iface.isUp && !iface.isLoopback && !iface.isPointToPoint }
        .flatMap { iface ->
            val name = iface.name.lowercase()
            val virtual = name.startsWith("docker") || name.startsWith("br-") ||
                name.startsWith("virbr") || name.startsWith("veth") || name.startsWith("tailscale")
            val preferred = name.startsWith("wl") || name.startsWith("en") || name.startsWith("eth")
            iface.interfaceAddresses
                .mapNotNull { it.address as? Inet4Address }
                .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
                .map { addr -> Triple(addr.hostAddress ?: "", preferred, virtual) }
        }
        .filter { it.first.isNotEmpty() }
    candidates.sortedWith(
        compareBy<Triple<String, Boolean, Boolean>> { it.third } // non-virtual first
            .thenByDescending { it.second },                      // wl*/en*/eth* first
    ).firstOrNull()?.first
}.getOrNull()
