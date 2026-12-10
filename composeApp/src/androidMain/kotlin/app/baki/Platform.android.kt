package app.baki

import java.time.Instant
import androidx.compose.ui.graphics.toArgb

actual fun nowMillis(): Long = System.currentTimeMillis()
actual fun nowIso(): String = Instant.now().toString()

actual fun secureRandomHex(bytes: Int): String {
    val data = ByteArray(bytes)
    java.security.SecureRandom().nextBytes(data)
    return data.joinToString("") { "%02x".format(it) }
}

private data class AccentFamily(
    val name: String,
    val base: androidx.compose.ui.graphics.Color,
    val container: androidx.compose.ui.graphics.Color,
    val high: androidx.compose.ui.graphics.Color,
    val onContainer: androidx.compose.ui.graphics.Color,
    val on: androidx.compose.ui.graphics.Color,
)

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
    fun family(
        name: String,
        baseId: Int,
        containerId: Int,
        highId: Int,
        onContainerId: Int,
        onId: Int,
    ) = AccentFamily(
        name = name,
        base = role(baseId),
        container = role(containerId),
        high = role(highId),
        onContainer = role(onContainerId),
        on = role(onId),
    )
    val a1 = family(
        "accent1",
        android.R.color.system_accent1_500,
        if (dark) android.R.color.system_accent1_800 else android.R.color.system_accent1_100,
        if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_200,
        if (dark) android.R.color.system_accent1_100 else android.R.color.system_accent1_900,
        if (dark) android.R.color.system_accent1_900 else android.R.color.system_accent1_50,
    )
    val a2 = family(
        "accent2",
        android.R.color.system_accent2_500,
        if (dark) android.R.color.system_accent2_800 else android.R.color.system_accent2_100,
        if (dark) android.R.color.system_accent2_700 else android.R.color.system_accent2_200,
        if (dark) android.R.color.system_accent2_100 else android.R.color.system_accent2_900,
        if (dark) android.R.color.system_accent2_900 else android.R.color.system_accent2_50,
    )
    val a3 = family(
        "accent3",
        android.R.color.system_accent3_500,
        if (dark) android.R.color.system_accent3_800 else android.R.color.system_accent3_100,
        if (dark) android.R.color.system_accent3_700 else android.R.color.system_accent3_200,
        if (dark) android.R.color.system_accent3_100 else android.R.color.system_accent3_900,
        if (dark) android.R.color.system_accent3_900 else android.R.color.system_accent3_50,
    )
    val neutral = family(
        "neutral2",
        android.R.color.system_neutral2_500,
        if (dark) android.R.color.system_neutral2_800 else android.R.color.system_neutral2_100,
        if (dark) android.R.color.system_neutral2_700 else android.R.color.system_neutral2_200,
        if (dark) android.R.color.system_neutral2_100 else android.R.color.system_neutral2_900,
        if (dark) android.R.color.system_neutral2_900 else android.R.color.system_neutral2_50,
    )
    val families = listOf(a1, a2, a3)
    val style = runCatching {
        android.provider.Settings.Secure.getString(
            context.contentResolver,
            "theme_customization_overlay_packages",
        )
    }.getOrDefault("?")
    fun hue(c: androidx.compose.ui.graphics.Color): Float {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        return hsv[0]
    }
    fun chroma(c: androidx.compose.ui.graphics.Color): Float {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        return hsv[1] * hsv[2]
    }
    fun hueDistance(a: Float, b: Float): Float {
        val d = kotlin.math.abs(a - b)
        return kotlin.math.min(d, 360f - d)
    }
    val isBold = style.contains("EXPRESSIVE")
    val isBright = style.contains("VIBRANT")
    val isSoft = style.contains("TONAL_SPOT") || style.contains("SPRITZ")
    val primaryHue = hue(a1.base)
    // Bright = same hue, Bold = farthest/triadic hue, Soft/Neutral = low-chroma.
    val weighted = when {
        isBold -> families.maxByOrNull { f -> hueDistance(primaryHue, hue(f.base)) }!!
        isBright -> families.minByOrNull { f -> hueDistance(primaryHue, hue(f.base)) }!!
        isSoft -> neutral
        else -> neutral
    }
    val secondaryFamily = if (weighted.name == "accent1") a2 else a1
    val tertiaryFamily = when {
        weighted.name != "accent3" -> a3
        else -> a2
    }
    fun tinted(base: androidx.compose.ui.graphics.Color, weight: Float) =
        androidx.compose.ui.graphics.lerp(base, weighted.container, weight)
    val scheme = base.copy(
        primary = weighted.base,
        onPrimary = weighted.onContainer,
        primaryContainer = weighted.container,
        onPrimaryContainer = weighted.onContainer,
        secondary = secondaryFamily.base,
        secondaryContainer = secondaryFamily.container,
        onSecondaryContainer = secondaryFamily.onContainer,
        tertiary = tertiaryFamily.base,
        tertiaryContainer = tertiaryFamily.container,
        onTertiaryContainer = tertiaryFamily.onContainer,
        // M3E hierarchy: only the hero is fully tinted; cards are tonally related, not identical.
        surfaceContainerLowest = tinted(base.surfaceContainerLowest, 0.10f),
        surfaceContainerLow = tinted(base.surfaceContainerLow, 0.18f),
        surfaceContainer = tinted(base.surfaceContainer, 0.24f),
        surfaceContainerHigh = tinted(base.surfaceContainerHigh, 0.30f),
        surfaceContainerHighest = tinted(base.surfaceContainerHighest, 0.36f),
        onSurfaceVariant = base.onSurface.copy(alpha = 0.76f),
    )
    return scheme
}
