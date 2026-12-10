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
    val style = runCatching {
        android.provider.Settings.Secure.getString(
            context.contentResolver,
            "theme_customization_overlay_packages",
        )
    }.getOrDefault("?")
    // Pixel labels map to system theme styles. Bold is color-coded, not restrained.
    val isBold = style.contains("EXPRESSIVE")
    val isBright = style.contains("VIBRANT")
    val isSoft = style.contains("TONAL_SPOT") || style.contains("SPRITZ")
    val accent = if (isBold) a3 else a1
    val accentContainer = if (isBold) a3Container else a1Container
    val accentOnContainer = if (isBold) a3OnContainer else a1OnContainer
    // Bold cards visibly carry the green; Bright cards carry blue; Soft stays lighter.
    val surfaceWeight = when {
        isBold -> 0.52f
        isBright -> 0.38f
        isSoft -> 0.18f
        else -> 0.05f
    }
    val surfaceWeights = floatArrayOf(
        surfaceWeight * 0.60f,
        surfaceWeight * 0.80f,
        surfaceWeight * 1.00f,
        surfaceWeight * 1.20f,
        surfaceWeight * 1.40f,
    )
    fun mix(base: androidx.compose.ui.graphics.Color, weight: Float) =
        androidx.compose.ui.graphics.lerp(base, accentContainer, weight.coerceAtMost(0.72f))
    val scheme = base.copy(
        // Bold keeps a blue secondary so the palette stays multicolor, not monochrome green.
        primary = accent,
        onPrimary = accentOnContainer,
        primaryContainer = accentContainer,
        onPrimaryContainer = accentOnContainer,
        secondary = if (isBold) a1 else a2,
        secondaryContainer = if (isBold) a1Container else a2Container,
        onSecondaryContainer = if (isBold) a1OnContainer else a2OnContainer,
        tertiary = a3,
        tertiaryContainer = a3Container,
        onTertiaryContainer = a3OnContainer,
        surfaceContainerLowest = mix(base.surfaceContainerLowest, surfaceWeights[0]),
        surfaceContainerLow = mix(base.surfaceContainerLow, surfaceWeights[1]),
        surfaceContainer = mix(base.surfaceContainer, surfaceWeights[2]),
        surfaceContainerHigh = mix(base.surfaceContainerHigh, surfaceWeights[3]),
        surfaceContainerHighest = mix(base.surfaceContainerHighest, surfaceWeights[4]),
    )
    return scheme
}
