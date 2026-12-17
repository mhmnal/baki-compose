package app.baki

import java.time.Instant

actual fun nowMillis(): Long =
    System.getProperty("baki.testNowMillis")?.toLongOrNull() ?: System.currentTimeMillis()
actual fun nowIso(): String = Instant.now().toString()

actual fun secureRandomHex(bytes: Int): String {
    val data = ByteArray(bytes)
    java.security.SecureRandom().nextBytes(data)
    return data.joinToString("") { "%02x".format(it) }
}

actual fun supportsDynamicColor(): Boolean = false

@androidx.compose.runtime.Composable
actual fun platformDynamicColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme? = null

actual fun platformDeviceLabel(): String =
    runCatching { java.net.InetAddress.getLocalHost().hostName }
        .getOrNull()
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { "Desktop ($it)".take(48) }
        ?: "Linux Desktop"
