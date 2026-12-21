package app.baki

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.TextStyle
import org.jetbrains.compose.resources.Font
import baki_compose.composeapp.generated.resources.Res
import baki_compose.composeapp.generated.resources.bricolage_grotesque_variable
import baki_compose.composeapp.generated.resources.ibm_plex_mono_regular
import baki_compose.composeapp.generated.resources.ibm_plex_mono_semibold
import baki_compose.composeapp.generated.resources.plus_jakarta_sans_variable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/** Fixed semantic success: finance meaning must not change with the wallpaper seed. */
private val BakiSuccessLight = Color(0xFF006C4C)
private val BakiSuccessDark = Color(0xFF7BE3B0)

@Composable
fun bakiSuccessColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) BakiSuccessDark else BakiSuccessLight

/** Role-aware contrast levels for dynamic-color text. */
enum class ContrastRole(val minRatio: Float) {
    BodyOrRowValue(4.5f),
    LargeDisplay(3.0f),
}

fun calculateContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance() + 0.05f
    val l2 = background.luminance() + 0.05f
    return maxOf(l1, l2) / minOf(l1, l2)
}

/** Prefer tertiary, then primary, then plain onSurface for positive money values. */
fun ColorScheme.resolvedPositiveColor(
    container: Color = surfaceContainerHigh,
    role: ContrastRole = ContrastRole.BodyOrRowValue,
): Color = when {
    calculateContrastRatio(tertiary, container) >= role.minRatio -> tertiary
    calculateContrastRatio(primary, container) >= role.minRatio -> primary
    else -> onSurface
}

/** Warm paper ink used on the dark cover board in both light and dark themes. */
val BakiCoverInk = androidx.compose.ui.graphics.Color(0xFFF0EDE5)
val BraunChalk = androidx.compose.ui.graphics.Color(0xFFF0EDE5)
val BraunCarbon = androidx.compose.ui.graphics.Color(0xFF1A1A18)
val BraunTitanium = androidx.compose.ui.graphics.Color(0xFF9A9891)
val BraunSignalGreen = androidx.compose.ui.graphics.Color(0xFF3B823E)
val BraunSignalGreenDark = androidx.compose.ui.graphics.Color(0xFF56B85A)
val BraunSignalYellow = androidx.compose.ui.graphics.Color(0xFFD4B018)
val BraunSignalVermilion = androidx.compose.ui.graphics.Color(0xFFB83B12)
val BraunSignalVermilionDark = androidx.compose.ui.graphics.Color(0xFFFF6B2B)

private val Md3Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Desktop motion can be removed without changing layout or contrast. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** True when the active scheme came from the Android wallpaper Dynamic Color. */
val LocalBakiDynamicColor = staticCompositionLocalOf { false }

/** Resolved light/dark state for atmospheric layers. */
val LocalBakiDark = staticCompositionLocalOf { true }

/** True when High Contrast mode is active (disables translucent/frosted sheet layers). */
val LocalBakiHighContrast = staticCompositionLocalOf { false }

/** True when frosted wallpaper Atmosphere is actively rendered behind the app. */
val LocalBakiAtmosphereActive = staticCompositionLocalOf { false }

/** Subtle Android 17 Quick-Settings hairline border when frosted Atmosphere is active; null otherwise. */
@Composable
internal fun bakiGlassBorder(): androidx.compose.foundation.BorderStroke? {
    if (!LocalBakiAtmosphereActive.current) return null
    val dark = LocalBakiDark.current
    return androidx.compose.foundation.BorderStroke(
        1.dp,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.28f else 0.35f),
    )
}

/** Dynamic Pixel experiment: solid tonal cards get the system elevation treatment. */
val LocalBakiElevated = staticCompositionLocalOf { false }

/** Flat M3E tonal system: strip decorative hero/card layers so raw system colors show. */
val LocalBakiFlatColor = staticCompositionLocalOf { false }

/** Test/preview seam: substitutes a deterministic ColorScheme for platform Dynamic Color. */
val LocalBakiDynamicSchemeOverride = staticCompositionLocalOf<ColorScheme?> { null }

/** One bundled mono so Android and desktop label typography match exactly. */
val LocalBakiMono = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
private fun bakiMonoFamily(): FontFamily = FontFamily(
    Font(Res.font.ibm_plex_mono_regular, weight = FontWeight.Normal),
    Font(Res.font.ibm_plex_mono_semibold, weight = FontWeight.SemiBold),
    Font(Res.font.ibm_plex_mono_semibold, weight = FontWeight.Bold),
)

@Composable
private fun bakiDisplayFamily(): FontFamily {
    val f400 = Font(Res.font.bricolage_grotesque_variable, weight = FontWeight(400), variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.width(96f), FontVariation.Setting("opsz", 36f)))
    val f500 = Font(Res.font.bricolage_grotesque_variable, weight = FontWeight(500), variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.width(96f), FontVariation.Setting("opsz", 36f)))
    val f600 = Font(Res.font.bricolage_grotesque_variable, weight = FontWeight(600), variationSettings = FontVariation.Settings(FontVariation.weight(600), FontVariation.width(96f), FontVariation.Setting("opsz", 36f)))
    val f700 = Font(Res.font.bricolage_grotesque_variable, weight = FontWeight(700), variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.width(96f), FontVariation.Setting("opsz", 36f)))
    val f800 = Font(Res.font.bricolage_grotesque_variable, weight = FontWeight(800), variationSettings = FontVariation.Settings(FontVariation.weight(800), FontVariation.width(94f), FontVariation.Setting("opsz", 48f)))
    return remember { FontFamily(f400, f500, f600, f700, f800) }
}

@Composable
private fun bakiSansFamily(): FontFamily {
    val f400 = Font(Res.font.plus_jakarta_sans_variable, weight = FontWeight(400), variationSettings = FontVariation.Settings(FontVariation.weight(400)))
    val f500 = Font(Res.font.plus_jakarta_sans_variable, weight = FontWeight(500), variationSettings = FontVariation.Settings(FontVariation.weight(500)))
    val f600 = Font(Res.font.plus_jakarta_sans_variable, weight = FontWeight(600), variationSettings = FontVariation.Settings(FontVariation.weight(600)))
    val f700 = Font(Res.font.plus_jakarta_sans_variable, weight = FontWeight(700), variationSettings = FontVariation.Settings(FontVariation.weight(700)))
    val f800 = Font(Res.font.plus_jakarta_sans_variable, weight = FontWeight(800), variationSettings = FontVariation.Settings(FontVariation.weight(800)))
    return remember { FontFamily(f400, f500, f600, f700, f800) }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
private fun bakiTypography(display: FontFamily, sans: FontFamily): Typography {
    val b = Typography()
    return b.copy(
        displayLarge = b.displayLarge.copy(fontFamily = display, letterSpacing = (-0.025).em, fontFeatureSettings = "tnum"),
        displayMedium = b.displayMedium.copy(fontFamily = display, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"),
        displaySmall = b.displaySmall.copy(fontFamily = display, letterSpacing = (-0.015).em, fontFeatureSettings = "tnum"),
        headlineLarge = b.headlineLarge.copy(fontFamily = display, letterSpacing = (-0.015).em, fontFeatureSettings = "tnum"),
        headlineMedium = b.headlineMedium.copy(fontFamily = display, letterSpacing = (-0.012).em, fontFeatureSettings = "tnum"),
        headlineSmall = b.headlineSmall.copy(fontFamily = display, letterSpacing = (-0.01).em, fontFeatureSettings = "tnum"),
        titleLarge = b.titleLarge.copy(fontFamily = display, letterSpacing = (-0.008).em, fontFeatureSettings = "tnum"),
        titleMedium = b.titleMedium.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        titleSmall = b.titleSmall.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        bodyLarge = b.bodyLarge.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        bodyMedium = b.bodyMedium.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        bodySmall = b.bodySmall.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        labelLarge = b.labelLarge.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        labelMedium = b.labelMedium.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        labelSmall = b.labelSmall.copy(fontFamily = sans, fontFeatureSettings = "tnum"),
        displayLargeEmphasized = b.displayLargeEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.025).em, fontFeatureSettings = "tnum"),
        displayMediumEmphasized = b.displayMediumEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"),
        displaySmallEmphasized = b.displaySmallEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em, fontFeatureSettings = "tnum"),
        headlineLargeEmphasized = b.headlineLargeEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em, fontFeatureSettings = "tnum"),
        headlineMediumEmphasized = b.headlineMediumEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.012).em, fontFeatureSettings = "tnum"),
        headlineSmallEmphasized = b.headlineSmallEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em, fontFeatureSettings = "tnum"),
        titleLargeEmphasized = b.titleLargeEmphasized.copy(fontFamily = display, fontWeight = FontWeight.Bold, letterSpacing = (-0.008).em, fontFeatureSettings = "tnum"),
        titleMediumEmphasized = b.titleMediumEmphasized.copy(fontFamily = display, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        titleSmallEmphasized = b.titleSmallEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        bodyLargeEmphasized = b.bodyLargeEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        bodyMediumEmphasized = b.bodyMediumEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        bodySmallEmphasized = b.bodySmallEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        labelLargeEmphasized = b.labelLargeEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        labelMediumEmphasized = b.labelMediumEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        labelSmallEmphasized = b.labelSmallEmphasized.copy(fontFamily = sans, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
    )
}

/** Single perfected signature edition; kept as an enum for config backward compatibility. */
enum class BakiEdition(val id: String, val label: String, val short: String) {
    OAT("oat", "Oat & Pine", "Oat");

    companion object {
        fun from(id: String?): BakiEdition = OAT
    }
}

data class BakiBloom(
    val a: androidx.compose.ui.graphics.Color,
    val b: androidx.compose.ui.graphics.Color,
    val c: androidx.compose.ui.graphics.Color,
    val core: androidx.compose.ui.graphics.Color,
)

/** Botanical prism ink spectrum: emerald -> electric lime -> warm cream-gold core. */
private val OatBloom = BakiBloom(
    a = hex(0xFFDFF56A),
    b = hex(0xFF1E7A46),
    c = hex(0xFF56D49A),
    core = hex(0xFFFFF6DC),
)

private val CopperBloom = BakiBloom(
    a = hex(0xFFF4A968),
    b = hex(0xFFA84222),
    c = hex(0xFFE8734A),
    core = hex(0xFFFFF4E0),
)

private val PetrolBloom = BakiBloom(
    a = hex(0xFF6AE8D5),
    b = hex(0xFF146B78),
    c = hex(0xFF38C9B8),
    core = hex(0xFFFCF9E8),
)

private val MidnightLiveBloom = BakiBloom(
    a = hex(0xFFFF6B2B),
    b = hex(0xFF1F1C19),
    c = hex(0xFF9E988E),
    core = hex(0xFFF6F0E4),
)

private val AmberPausedBloom = BakiBloom(
    a = hex(0xFFEBC86E),
    b = hex(0xFF5E4A24),
    c = hex(0xFFD1A44B),
    core = hex(0xFFF6F0E4),
)

private val VaultBloom = BakiBloom(
    a = hex(0xFF73E0FA),
    b = hex(0xFFC7389B),
    c = hex(0xFF2855C7),
    core = hex(0xFFFFF4FA),
)

data class BakiBoardColors(
    val face: androidx.compose.ui.graphics.Color,
    val ink: androidx.compose.ui.graphics.Color,
    val edge: androidx.compose.ui.graphics.Color,
    val bloom: BakiBloom = OatBloom,
)
val LocalBakiBoard = staticCompositionLocalOf { BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalGreenDark, OatBloom) }

fun boardFor(kind: BloomKind, mood: BloomMood = BloomMood.NORMAL): BakiBoardColors = when {
    mood == BloomMood.PAUSED -> BakiBoardColors(hex(0xFF171410), BakiCoverInk, hex(0xFFEBC86E), AmberPausedBloom)
    mood == BloomMood.NEGATIVE -> BakiBoardColors(hex(0xFF1B1210), BakiCoverInk, BraunSignalVermilionDark, CopperBloom)
    kind == BloomKind.SPEND -> BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalVermilionDark, CopperBloom)
    kind == BloomKind.SHIFTS -> BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalVermilionDark, PetrolBloom)
    kind == BloomKind.LIVE -> BakiBoardColors(hex(0xFF11100F), BakiCoverInk, BraunSignalVermilionDark, MidnightLiveBloom)
    kind == BloomKind.VAULT -> BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalYellow, VaultBloom)
    mood == BloomMood.TARGET_HIT -> BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalYellow, OatBloom)
    else -> BakiBoardColors(hex(0xFF161614), BakiCoverInk, BraunSignalGreenDark, OatBloom)
}

private fun hex(v: Long) = androidx.compose.ui.graphics.Color(v)

/** Keep the wallpaper palette but strengthen text and outlines for high-contrast mode. */
private fun ColorScheme.highContrastVariant(): ColorScheme {
    val ink = if (background.luminance() < 0.5f) Color.White else Color.Black
    return copy(
        onBackground = ink,
        onSurface = ink,
        onSurfaceVariant = ink.copy(alpha = 0.86f),
        outline = ink.copy(alpha = 0.88f),
        outlineVariant = ink.copy(alpha = 0.58f),
    )
}

/**
 * Baki's single signature identity: Oat & Pine (light) and Roast & Pine (dark), plus High Contrast.
 * MaterialTheme is the only design-token provider; there is no parallel palette.
 */
/**
 * Android 17 Quick-Settings-grade tinted surfaces: deep obsidian-tinted darks (so cards step
 * cleanly above the backdrop instead of turning muddy) and airy tinted-mist light mode.
 */
internal fun ColorScheme.withA17LuminousSurfaces(dark: Boolean, frosted: Boolean = false): ColorScheme = if (dark) {
    // Keep the dark backdrop deep like Android 17 Quick Settings (not 80% bright T20 onPrimary).
    val deepBackdrop = androidx.compose.ui.graphics.lerp(surfaceDim, onPrimary, 0.26f)
    val lowest = androidx.compose.ui.graphics.lerp(surfaceContainerLowest, onPrimary, 0.16f)
    val low = androidx.compose.ui.graphics.lerp(surfaceContainerLow, onPrimary, 0.24f)
    val mid = androidx.compose.ui.graphics.lerp(surfaceContainer, onPrimary, 0.30f)
    val high = androidx.compose.ui.graphics.lerp(surfaceContainerHigh, onPrimary, 0.38f)
    val highest = androidx.compose.ui.graphics.lerp(surfaceContainerHighest, onPrimary, 0.46f)
    copy(
        background = deepBackdrop,
        surfaceDim = deepBackdrop,
        surface = androidx.compose.ui.graphics.lerp(surface, onPrimary, 0.22f),
        surfaceContainerLowest = if (frosted) lowest.copy(alpha = 0.64f) else lowest,
        surfaceContainerLow = if (frosted) low.copy(alpha = 0.68f) else low,
        surfaceContainer = if (frosted) mid.copy(alpha = 0.74f) else mid,
        surfaceContainerHigh = if (frosted) high.copy(alpha = 0.80f) else high,
        surfaceContainerHighest = if (frosted) highest.copy(alpha = 0.86f) else highest,
    )
} else {
    val low = androidx.compose.ui.graphics.lerp(androidx.compose.ui.graphics.Color.White, primary, 0.05f)
    val mid = androidx.compose.ui.graphics.lerp(androidx.compose.ui.graphics.Color.White, primary, 0.09f)
    val high = androidx.compose.ui.graphics.lerp(androidx.compose.ui.graphics.Color.White, primary, 0.14f)
    val highest = androidx.compose.ui.graphics.lerp(androidx.compose.ui.graphics.Color.White, primary, 0.18f)
    copy(
        background = androidx.compose.ui.graphics.lerp(surfaceDim, primary, 0.20f),
        surfaceDim = androidx.compose.ui.graphics.lerp(surfaceDim, primary, 0.20f),
        surface = androidx.compose.ui.graphics.lerp(surface, primary, 0.12f),
        surfaceContainerLow = if (frosted) low.copy(alpha = 0.78f) else low,
        surfaceContainer = if (frosted) mid.copy(alpha = 0.84f) else mid,
        surfaceContainerHigh = if (frosted) high.copy(alpha = 0.88f) else high,
        surfaceContainerHighest = if (frosted) highest.copy(alpha = 0.92f) else highest,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiTheme(
    mode: String = "auto",
    edition: String = "oat",
    highContrast: Boolean = false,
    dynamicColor: Boolean = false,
    reducedMotion: Boolean = false,
    atmosphere: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    // A wallpaper change must refresh the Dynamic Color scheme, not just the atmosphere bitmap.
    val wallpaperVersion = AtmosphereRefresh.version
    val dynamicScheme = if (dynamicColor) {
        LocalBakiDynamicSchemeOverride.current ?: platformDynamicColorScheme(dark)
    } else {
        null
    }
    val frostedAtmosphere = atmosphere && dynamicScheme != null && !highContrast
    val scheme = when {
        dynamicScheme != null && highContrast -> dynamicScheme.withA17LuminousSurfaces(dark, frosted = false).highContrastVariant()
        dynamicScheme != null -> dynamicScheme.withA17LuminousSurfaces(dark, frosted = frostedAtmosphere)
        highContrast && dark -> BakiDarkHighContrast
        highContrast -> BakiLightHighContrast
        dark -> BakiDarkColors
        else -> BakiLightColors
    }
    val effectiveReducedMotion = reducedMotion || platformReducedMotion()
    PlatformSystemBars(dark, scheme.surface.toArgb())
    val board = boardFor(BloomKind.TODAY)
    val display = bakiDisplayFamily()
    val sans = bakiSansFamily()
    val mono = sans
    val type = remember(display, sans) { bakiTypography(display, sans) }
    CompositionLocalProvider(
        LocalReducedMotion provides effectiveReducedMotion,
        LocalBakiMono provides mono,
        LocalBakiBoard provides board,
        LocalBakiDynamicColor provides (dynamicScheme != null),
        LocalBakiDark provides dark,
        LocalBakiHighContrast provides highContrast,
        LocalBakiAtmosphereActive provides frostedAtmosphere,
        LocalBakiElevated provides dynamicColor,
        LocalBakiFlatColor provides dynamicColor,
    ) {
    MaterialTheme(
        colorScheme = scheme,
        typography = type,
        shapes = Md3Shapes,
        motionScheme = if (effectiveReducedMotion) {
            MotionScheme.standard()
        } else if (PhonePreview.active && PhonePreview.motionMode == "slow") {
            PreviewSlowMotionScheme
        } else if (PhonePreview.active && PhonePreview.motionMode == "standard") {
            MotionScheme.standard()
        } else {
            MotionScheme.expressive()
        },
        content = content,
    )
    }
}

/** Baki's Braun T3 / SK4 Chalk light palette. */
val BakiLightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFE5E2DA),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    inversePrimary = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    secondary = androidx.compose.ui.graphics.Color(0xFFB83B12),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFF6DDD3),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF4A1707),
    tertiary = androidx.compose.ui.graphics.Color(0xFF3B823E),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFD8EBD9),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF123314),
    background = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    onBackground = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    surface = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    onSurface = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE5E2DA),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF5A5852),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    inverseSurface = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    inverseOnSurface = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    error = androidx.compose.ui.graphics.Color(0xFFB3261E),
    onError = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    errorContainer = androidx.compose.ui.graphics.Color(0xFFF5DAD7),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFF410E0B),
    outline = androidx.compose.ui.graphics.Color(0xFF8A8780),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFC5C3BE),
    scrim = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceBright = androidx.compose.ui.graphics.Color(0xFFFAF9F6),
    surfaceDim = androidx.compose.ui.graphics.Color(0xFFE5E2DA),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFFFAF9F6),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF8F6F1),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFEFECE4),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE5E2DA),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFDCD8CE),
)

/** Baki's Braun ET66 Carbon dark palette. */
val BakiDarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF2A2A27),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    inversePrimary = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    secondary = androidx.compose.ui.graphics.Color(0xFFFF6B2B),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF1A0A04),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF4A2111),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD6C4),
    tertiary = androidx.compose.ui.graphics.Color(0xFF56B85A),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF0A240C),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF1E3A20),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFCBEED0),
    background = androidx.compose.ui.graphics.Color(0xFF0E0E0D),
    onBackground = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    surface = androidx.compose.ui.graphics.Color(0xFF0E0E0D),
    onSurface = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF2A2A27),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF9A9891),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    inverseSurface = androidx.compose.ui.graphics.Color(0xFFF0EDE5),
    inverseOnSurface = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    error = androidx.compose.ui.graphics.Color(0xFFFF8A7A),
    onError = androidx.compose.ui.graphics.Color(0xFF690005),
    errorContainer = androidx.compose.ui.graphics.Color(0xFF5C1A14),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
    outline = androidx.compose.ui.graphics.Color(0xFF6B6963),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF3A3A38),
    scrim = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceBright = androidx.compose.ui.graphics.Color(0xFF343430),
    surfaceDim = androidx.compose.ui.graphics.Color(0xFF0E0E0D),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF090908),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF1A1A18),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF21211E),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF2A2A27),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF343430),
)

/** High-contrast Braun Chalk light palette. */
val BakiLightHighContrast = BakiLightColors.copy(
    primary = androidx.compose.ui.graphics.Color(0xFF000000),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFD5D1C7),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF000000),
    secondary = androidx.compose.ui.graphics.Color(0xFF8C2500),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFFAD8CC),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF330A00),
    tertiary = androidx.compose.ui.graphics.Color(0xFF185C1C),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFCDEACC),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF062108),
    background = androidx.compose.ui.graphics.Color(0xFFFAF8F3),
    onBackground = androidx.compose.ui.graphics.Color(0xFF000000),
    surface = androidx.compose.ui.graphics.Color(0xFFFAF8F3),
    onSurface = androidx.compose.ui.graphics.Color(0xFF000000),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF2B2A26),
    outline = androidx.compose.ui.graphics.Color(0xFF45443E),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF706E66),
)

/** High-contrast Braun Carbon dark palette. */
val BakiDarkHighContrast = BakiDarkColors.copy(
    primary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF0B0B0A),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF3A3A35),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondary = androidx.compose.ui.graphics.Color(0xFFFF8F5C),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF1F0800),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF6B2A12),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiary = androidx.compose.ui.graphics.Color(0xFF7CE080),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF031F05),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF1F4D23),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    background = androidx.compose.ui.graphics.Color(0xFF070706),
    onBackground = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    surface = androidx.compose.ui.graphics.Color(0xFF070706),
    onSurface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFECEAE2),
    outline = androidx.compose.ui.graphics.Color(0xFFC8C5BC),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF8C8980),
)


/** A deliberately slow spring set for the desktop Phone Preview Motion Lab. */
private object PreviewSlowMotionScheme : MotionScheme {
    private fun <T> spatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow)
    private fun <T> effects(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow)
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spatial()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spatial()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spatial()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = effects()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = effects()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = effects()
}
