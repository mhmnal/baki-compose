package app.baki

import kotlinx.datetime.Instant

actual fun nowMillis(): Long = System.currentTimeMillis()
actual fun nowIso(): String = Instant.fromEpochMilliseconds(System.currentTimeMillis()).toString()

actual fun secureRandomHex(bytes: Int): String {
    val data = ByteArray(bytes)
    java.security.SecureRandom().nextBytes(data)
    return data.joinToString("") { "%02x".format(it) }
}

actual fun supportsDynamicColor(): Boolean =
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

@androidx.compose.runtime.Composable
actual fun platformDynamicColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    val base = if (dark) {
        androidx.compose.material3.dynamicDarkColorScheme(context)
    } else {
        androidx.compose.material3.dynamicLightColorScheme(context)
    }
    // Strict M3E roles: system owns primary/secondary/tertiary and surface luminance.
    return base

}

actual fun platformDeviceLabel(): String =
    android.os.Build.MODEL?.trim()?.takeIf { it.isNotBlank() }?.take(48) ?: "Android"
