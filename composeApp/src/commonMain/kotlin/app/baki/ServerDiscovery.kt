package app.baki

/** A Baki server found on the current local network. */
data class DiscoveredServer(
    val url: String,
    val host: String,
    val port: Int,
    val name: String? = null,
    val source: String = "",
)

/**
 * Snapshot of the active network route.
 * [isLanWifi] is true only when the default route is Wi-Fi or Ethernet with internet capability
 * (deliberately excluding secondary P2P Wi-Fi links such as Wireless Android Auto).
 * [networkKey] changes whenever Android moves to a different Wi-Fi network.
 */
data class NetworkState(
    val isLanWifi: Boolean,
    val networkKey: Long = 0L,
)

/**
 * Probes the current Wi-Fi/Ethernet subnet for Baki's server (mDNS _baki._tcp, UDP 43871 beacon,
 * and UDP 43872 unicast responder). Returns null when not on a LAN Wi-Fi or no server answers.
 */
expect suspend fun discoverBakiServer(): DiscoveredServer?

/** Current active network state (Android inspects ConnectivityManager; Desktop assumes LAN). */
expect fun currentNetworkState(): NetworkState

/**
 * Fires [onAvailable] with the new network handle whenever the device's default route transitions
 * onto Wi-Fi/Ethernet with internet. Returns a disposer callback.
 */
expect fun observeLanWifiChanges(onAvailable: (Long) -> Unit): () -> Unit

/** Best non-loopback site-local IPv4 address for this machine, used by Desktop QR pairing. */
expect fun localLanIpv4(): String?

/** Extracts the lowercase hostname from an http(s) URL (strips scheme, userinfo, port, brackets). */
fun extractUrlHost(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    val afterScheme = trimmed.substringAfter("://", trimmed)
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfter('@')
    if (hostPort.startsWith('[')) {
        return hostPort.substringAfter('[').substringBefore(']').lowercase()
    }
    return hostPort.substringBefore(':').lowercase()
}

/**
 * True when [url] targets a private home/LAN address that cannot be reached over mobile data
 * (RFC1918, loopback, link-local, or .local mDNS). Public domains and Tailscale CGNAT (100.64/10,
 * *.ts.net) return false so remote sync continues working on 4G/5G.
 */
fun isPrivateLanUrl(url: String): Boolean {
    val host = extractUrlHost(url).substringBefore('%')
    if (host.isEmpty()) return false
    if (host == "localhost" || host == "::1" || host.endsWith(".local")) return true
    if (host.contains(':')) {
        val h = host.lowercase()
        // RFC 4193 ULA (fc00::/7) and RFC 4291 link-local (fe80::/10)
        return h.startsWith("fc") || h.startsWith("fd") ||
            h.startsWith("fe8") || h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb")
    }
    val parts = host.split('.')
    if (parts.size != 4) return false
    val a = parts[0].toIntOrNull() ?: return false
    val b = parts[1].toIntOrNull() ?: return false
    val c = parts[2].toIntOrNull() ?: return false
    val d = parts[3].toIntOrNull() ?: return false
    if (a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255) return false
    return when {
        a == 10 -> true
        a == 127 -> true
        a == 169 && b == 254 -> true
        a == 172 && b in 16..31 -> true
        a == 192 && b == 168 -> true
        else -> false
    }
}
