package app.baki

import java.time.Instant

actual fun nowMillis(): Long = System.currentTimeMillis()
actual fun nowIso(): String = Instant.now().toString()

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
    fun role(id: Int) = androidx.compose.ui.graphics.Color(runCatching { context.getColor(id) }.getOrDefault(0))
    val a1 = role(android.R.color.system_accent1_500)
    val a1Container = role(if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_100)
    val a1OnContainer = role(if (dark) android.R.color.system_accent1_100 else android.R.color.system_accent1_900)
    val a2 = role(android.R.color.system_accent2_500)
    val a2Container = role(if (dark) android.R.color.system_accent2_700 else android.R.color.system_accent2_100)
    val a2OnContainer = role(if (dark) android.R.color.system_accent2_100 else android.R.color.system_accent2_900)
    val a3 = role(android.R.color.system_accent3_500)
    val a3Container = role(if (dark) android.R.color.system_accent3_700 else android.R.color.system_accent3_100)
    val a3OnContainer = role(if (dark) android.R.color.system_accent3_100 else android.R.color.system_accent3_900)
    val scheme = base.copy(
        primary = a1,
        primaryContainer = a1Container,
        onPrimaryContainer = a1OnContainer,
        secondary = a2,
        secondaryContainer = a2Container,
        onSecondaryContainer = a2OnContainer,
        tertiary = a3,
        tertiaryContainer = a3Container,
        onTertiaryContainer = a3OnContainer,
    )
    return scheme
}
