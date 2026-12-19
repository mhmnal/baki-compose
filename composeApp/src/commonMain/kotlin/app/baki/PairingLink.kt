package app.baki

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Desktop-to-Phone pairing bundle encoded into a baki://pair?... QR/link. */
data class PairingPayload(
    val serverUrl: String,
    val serverToken: String = "",
    val routeSecret: String = "",
    val syncRoutes: Boolean = false,
)

/**
 * Pending pairing request delivered via baki://pair deep link (native camera QR scanner)
 * or pasted manually in Settings. Shown in a 1-tap confirmation dialog before mutating config.
 */
object PendingPairing {
    var pending by mutableStateOf<PairingPayload?>(null)

    fun deliver(payload: PairingPayload) {
        pending = payload
    }

    fun clear() {
        pending = null
    }
}

/**
 * Replaces a Desktop loopback address (127.0.0.1 / localhost / 0.0.0.0) with the laptop's
 * live LAN IPv4 so a phone scanning Desktop's QR connects to the laptop over Wi-Fi while
 * Desktop itself stays pinned to 127.0.0.1.
 */
fun resolvePairingUrl(desktopUrl: String, lanIp: String?): String {
    val clean = desktopUrl.trim().trimEnd('/')
    if (clean.isEmpty()) return lanIp?.let { "http://$it:8787" } ?: ""
    val host = extractUrlHost(clean)
    val isLoopback = host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0" || host == "::1"
    if (!isLoopback || lanIp.isNullOrBlank()) return clean
    val scheme = if (clean.contains("://")) clean.substringBefore("://") else "http"
    val afterScheme = clean.substringAfter("://", clean)
    val authority = afterScheme.substringBefore('/').substringAfter('@')
    val path = afterScheme.substringAfter('/', "")
    val portPart = if (authority.startsWith("[")) {
        authority.substringAfter(']', "")
    } else if (':' in authority) {
        ":" + authority.substringAfter(':')
    } else ""
    val suffix = if (path.isNotEmpty()) "/$path" else ""
    return "$scheme://$lanIp$portPart$suffix"
}

private fun percentEncode(raw: String): String {
    val sb = StringBuilder(raw.length + 16)
    for (b in raw.encodeToByteArray()) {
        val c = b.toInt() and 0xFF
        val unreserved = (c in 'A'.code..'Z'.code) || (c in 'a'.code..'z'.code) ||
            (c in '0'.code..'9'.code) || c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
        if (unreserved) {
            sb.append(c.toChar())
        } else {
            val hi = "0123456789ABCDEF"[c ushr 4]
            val lo = "0123456789ABCDEF"[c and 0x0F]
            sb.append('%').append(hi).append(lo)
        }
    }
    return sb.toString()
}

private fun percentDecode(raw: String): String {
    val bytes = ArrayList<Byte>(raw.length)
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch == '%' && i + 2 < raw.length) {
            val v = raw.substring(i + 1, i + 3).toIntOrNull(16)
            if (v != null) {
                bytes.add(v.toByte())
                i += 3
                continue
            }
        } else if (ch == '+') {
            bytes.add('+'.code.toByte())
            i++
            continue
        }
        for (b in ch.toString().encodeToByteArray()) bytes.add(b)
        i++
    }
    return bytes.toByteArray().decodeToString()
}

fun encodePairingUri(payload: PairingPayload): String {
    val parts = mutableListOf("u=${percentEncode(payload.serverUrl.trim().trimEnd('/'))}")
    if (payload.serverToken.isNotBlank()) parts.add("t=${percentEncode(payload.serverToken.trim())}")
    if (payload.syncRoutes && payload.routeSecret.isNotBlank()) parts.add("r=${percentEncode(payload.routeSecret.trim())}")
    if (payload.syncRoutes) parts.add("sr=1") else parts.add("sr=0")
    return "baki://pair?${parts.joinToString("&")}"
}

fun parsePairingUri(raw: String): PairingPayload? {
    val trimmed = raw.trim()
    val validPrefix = trimmed.startsWith("baki://pair?", ignoreCase = true) ||
        trimmed.startsWith("baki://pair/?", ignoreCase = true)
    if (!validPrefix) return null
    val query = trimmed.substringAfter('?', "").substringBefore('#')
    if (query.isBlank()) return null
    val params = mutableMapOf<String, String>()
    for (part in query.split('&')) {
        if (part.isBlank()) continue
        val eq = part.indexOf('=')
        if (eq <= 0) continue
        val k = part.substring(0, eq)
        val v = percentDecode(part.substring(eq + 1))
        params[k] = v
    }
    val url = params["u"]?.trim()?.trimEnd('/') ?: return null
    if (url.any { it <= ' ' }) return null
    if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
        return null
    }
    if (extractUrlHost(url).isBlank()) return null
    val token = params["t"]?.trim().orEmpty()
    val routeSecret = params["r"]?.trim().orEmpty()
    val srParam = params["sr"]
    val syncRoutes = when {
        srParam == "0" || srParam.equals("false", ignoreCase = true) -> false
        srParam == "1" || srParam.equals("true", ignoreCase = true) -> true
        else -> routeSecret.isNotBlank()
    }
    return PairingPayload(
        serverUrl = url,
        serverToken = token,
        routeSecret = if (syncRoutes) routeSecret else "",
        syncRoutes = syncRoutes,
    )
}
