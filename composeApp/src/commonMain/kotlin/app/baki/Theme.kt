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
import baki_compose.composeapp.generated.resources.archivo_variable
import baki_compose.composeapp.generated.resources.ibm_plex_mono_regular
import baki_compose.composeapp.generated.resources.ibm_plex_mono_semibold
import androidx.compose.ui.unit.dp

/** MD3 Expressive shape scale. */
/** Cover is square by design; it is not a card. */
val BakiHeroShape = RoundedCornerShape(0.dp)

/** Cover is a brand material, not a theme surface: deep pine field with warm paper ink. */
val BakiCover = androidx.compose.ui.graphics.Color(0xFF0B331E)
val BakiCoverInk = androidx.compose.ui.graphics.Color(0xFFF6F0E4)

private val Md3Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Desktop motion can be removed without changing layout or contrast. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** One bundled mono so Android and desktop label typography match exactly. */
val LocalBakiMono = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
private fun bakiMonoFamily(): FontFamily = FontFamily(
    Font(Res.font.ibm_plex_mono_regular, weight = FontWeight.Normal),
    Font(Res.font.ibm_plex_mono_semibold, weight = FontWeight.SemiBold),
)

@Composable
private fun bakiSansFamily(): FontFamily = FontFamily(
    Font(Res.font.archivo_variable, weight = FontWeight(400), variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.width(100f))),
    Font(Res.font.archivo_variable, weight = FontWeight(500), variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.width(100f))),
    Font(Res.font.archivo_variable, weight = FontWeight(600), variationSettings = FontVariation.Settings(FontVariation.weight(600), FontVariation.width(100f))),
    Font(Res.font.archivo_variable, weight = FontWeight(700), variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.width(100f))),
    Font(Res.font.archivo_variable, weight = FontWeight(800), variationSettings = FontVariation.Settings(FontVariation.weight(800), FontVariation.width(100f))),
)

private fun bakiTypography(sans: FontFamily): Typography {
    val b = Typography()
    return b.copy(
        displayLarge = b.displayLarge.copy(fontFamily = sans),
        displayMedium = b.displayMedium.copy(fontFamily = sans),
        displaySmall = b.displaySmall.copy(fontFamily = sans),
        headlineLarge = b.headlineLarge.copy(fontFamily = sans),
        headlineMedium = b.headlineMedium.copy(fontFamily = sans),
        headlineSmall = b.headlineSmall.copy(fontFamily = sans),
        titleLarge = b.titleLarge.copy(fontFamily = sans),
        titleMedium = b.titleMedium.copy(fontFamily = sans),
        titleSmall = b.titleSmall.copy(fontFamily = sans),
        bodyLarge = b.bodyLarge.copy(fontFamily = sans),
        bodyMedium = b.bodyMedium.copy(fontFamily = sans),
        bodySmall = b.bodySmall.copy(fontFamily = sans),
        labelLarge = b.labelLarge.copy(fontFamily = sans),
        labelMedium = b.labelMedium.copy(fontFamily = sans),
        labelSmall = b.labelSmall.copy(fontFamily = sans),
    )
}

enum class BakiEdition(val id: String, val label: String, val short: String) {
    OAT("oat", "Oat & Pine", "Oat"),
    BONE("bone", "Bone & Ink", "Bone"),
    CLAY("clay", "Clay & Olive", "Clay"),
    SLATE("slate", "Slate & Brass", "Slate");

    companion object {
        fun from(id: String?): BakiEdition = entries.firstOrNull { it.id == id } ?: OAT
    }
}

data class BakiBloom(
    val a: androidx.compose.ui.graphics.Color,
    val b: androidx.compose.ui.graphics.Color,
    val c: androidx.compose.ui.graphics.Color,
    val core: androidx.compose.ui.graphics.Color,
    val red: androidx.compose.ui.graphics.Color,
    val cyan: androidx.compose.ui.graphics.Color,
)

private val OatBloom = BakiBloom(hex(0xFFDFF56A), hex(0xFF71F0C8), hex(0xFFFF6B4A), hex(0xFFF4FFD9), hex(0xFFFF3D2E), hex(0xFF37E6FF))
private val BoneBloom = BakiBloom(hex(0xFFF2C66D), hex(0xFFA9E9F5), hex(0xFFFF6B5A), hex(0xFFFFF7E6), hex(0xFFFF4A3D), hex(0xFF67E8F9))
private val ClayBloom = BakiBloom(hex(0xFFD7F26A), hex(0xFFF5B07A), hex(0xFFFF5F45), hex(0xFFFFF3D6), hex(0xFFFF4B36), hex(0xFF62E6D8))
private val SlateBloom = BakiBloom(hex(0xFFCFF56A), hex(0xFF8FE9F2), hex(0xFFFF6B4A), hex(0xFFF4FFFF), hex(0xFFFF4A38), hex(0xFF3DDFFF))
data class BakiBoardColors(
    val face: androidx.compose.ui.graphics.Color,
    val ink: androidx.compose.ui.graphics.Color,
    val edge: androidx.compose.ui.graphics.Color,
    val bloom: BakiBloom = OatBloom,
)
val LocalBakiBoard = staticCompositionLocalOf { BakiBoardColors(hex(0xFF080808), BakiCoverInk, hex(0xFFDFF56A), OatBloom) }

private data class EditionPalette(
    val page: androidx.compose.ui.graphics.Color,
    val paper: androidx.compose.ui.graphics.Color,
    val low: androidx.compose.ui.graphics.Color,
    val high: androidx.compose.ui.graphics.Color,
    val ink: androidx.compose.ui.graphics.Color,
    val muted: androidx.compose.ui.graphics.Color,
    val action: androidx.compose.ui.graphics.Color,
    val actionInk: androidx.compose.ui.graphics.Color,
    val actionContainer: androidx.compose.ui.graphics.Color,
    val actionContainerInk: androidx.compose.ui.graphics.Color,
    val attention: androidx.compose.ui.graphics.Color,
    val attentionContainer: androidx.compose.ui.graphics.Color,
    val attentionInk: androidx.compose.ui.graphics.Color,
    val board: androidx.compose.ui.graphics.Color,
    val boardInk: androidx.compose.ui.graphics.Color,
    val edge: androidx.compose.ui.graphics.Color,
)

private fun hex(v: Long) = androidx.compose.ui.graphics.Color(v)
private val BONE_LIGHT = EditionPalette(hex(0xFFF2EEE4), hex(0xFFFBF7EE), hex(0xFFE9E2D4), hex(0xFFDED5C4), hex(0xFF1B1915), hex(0xFF5C554A), hex(0xFF1C1B18), hex(0xFFF7F1E4), hex(0xFFE4D4B4), hex(0xFF1C1B18), hex(0xFF8E3024), hex(0xFFF0D7D0), hex(0xFF3A0B03), hex(0xFF1C1B18), hex(0xFFF7F1E4), hex(0xFFC9A45C))
private val BONE_DARK = EditionPalette(hex(0xFF141311), hex(0xFF1A1815), hex(0xFF211E1A), hex(0xFF2A251F), hex(0xFFF3EDE2), hex(0xFFCFC5B5), hex(0xFFD9B86B), hex(0xFF20160A), hex(0xFF3A2E1B), hex(0xFFF4E3BE), hex(0xFFF0A08B), hex(0xFF6B2418), hex(0xFFFFDAD0), hex(0xFF111110), hex(0xFFF3EDE2), hex(0xFFC9A45C))
private val CLAY_LIGHT = EditionPalette(hex(0xFFF3EADF), hex(0xFFFBF5EB), hex(0xFFEADCCB), hex(0xFFDFCFB9), hex(0xFF241F18), hex(0xFF615548), hex(0xFF2C3A24), hex(0xFFF9F4E7), hex(0xFFD8CBB4), hex(0xFF2C3A24), hex(0xFFB44A2E), hex(0xFFF1D4C7), hex(0xFF3A1208), hex(0xFF2C3A24), hex(0xFFF9F4E7), hex(0xFFE7DFC9))
private val CLAY_DARK = EditionPalette(hex(0xFF181512), hex(0xFF211B16), hex(0xFF2A221B), hex(0xFF342A20), hex(0xFFF3E9DD), hex(0xFFD4C5B4), hex(0xFFDCE6C7), hex(0xFF1E2817), hex(0xFF3D4B30), hex(0xFFE7DFC9), hex(0xFFE39A83), hex(0xFF5A2A1D), hex(0xFFFFDAD0), hex(0xFF354528), hex(0xFFF3E9DD), hex(0xFFE7DFC9))
private val SLATE_LIGHT = EditionPalette(hex(0xFFEEF0EF), hex(0xFFFAF9F5), hex(0xFFE2E6E4), hex(0xFFD7DDDA), hex(0xFF18201F), hex(0xFF53615E), hex(0xFF1C2B31), hex(0xFFF2F5F2), hex(0xFFE4D4B4), hex(0xFF1C2B31), hex(0xFFC75A37), hex(0xFFF0D4CB), hex(0xFF3A1208), hex(0xFF1C2B31), hex(0xFFF2F5F2), hex(0xFFC9A45C))
private val SLATE_DARK = EditionPalette(hex(0xFF101416), hex(0xFF181D20), hex(0xFF20272A), hex(0xFF293235), hex(0xFFEDF1EF), hex(0xFFC1CBC7), hex(0xFFE0C07A), hex(0xFF241A0A), hex(0xFF3A3020), hex(0xFFF5E4BE), hex(0xFFF09A82), hex(0xFF5A2519), hex(0xFFFFDAD0), hex(0xFF24373F), hex(0xFFEDF1EF), hex(0xFFC9A45C))

private fun paletteFor(edition: BakiEdition, dark: Boolean): EditionPalette? = when (edition) {
    BakiEdition.OAT -> null
    BakiEdition.BONE -> if (dark) BONE_DARK else BONE_LIGHT
    BakiEdition.CLAY -> if (dark) CLAY_DARK else CLAY_LIGHT
    BakiEdition.SLATE -> if (dark) SLATE_DARK else SLATE_LIGHT
}

private fun boardFor(edition: BakiEdition, dark: Boolean): BakiBoardColors = when (edition) {
    BakiEdition.OAT -> if (dark) BakiBoardColors(hex(0xFF080808), BakiCoverInk, hex(0xFFDFF56A), OatBloom) else BakiBoardColors(hex(0xFF080808), BakiCoverInk, hex(0xFFDFF56A), OatBloom)
    BakiEdition.BONE -> BakiBoardColors(hex(0xFF080808), hex(0xFFF7F1E4), hex(0xFFC9A45C), BoneBloom)
    BakiEdition.CLAY -> BakiBoardColors(hex(0xFF080808), hex(0xFFF9F4E7), hex(0xFFE7DFC9), ClayBloom)
    BakiEdition.SLATE -> BakiBoardColors(hex(0xFF080808), hex(0xFFF2F5F2), hex(0xFFC9A45C), SlateBloom)
}

private fun themed(base: ColorScheme, p: EditionPalette): ColorScheme = base.copy(
    background = p.page, surface = p.paper,
    onBackground = p.ink, onSurface = p.ink, onSurfaceVariant = p.muted,
    surfaceVariant = p.high,
    surfaceContainerLowest = p.paper,
    surfaceContainerLow = p.low,
    surfaceContainer = p.high,
    surfaceContainerHigh = p.high,
    surfaceContainerHighest = p.high,
    primary = p.action, onPrimary = p.actionInk,
    primaryContainer = p.actionContainer, onPrimaryContainer = p.actionContainerInk,
    inversePrimary = p.edge,
    secondary = p.attention, onSecondary = p.actionInk,
    secondaryContainer = p.attentionContainer, onSecondaryContainer = p.attentionInk,
    tertiary = p.edge, onTertiary = p.actionContainerInk,
    tertiaryContainer = p.actionContainer, onTertiaryContainer = p.actionContainerInk,
    surfaceTint = p.action,
)

/**
 * Baki's Roast & Pine signature is the default. Dynamic Material You remains an optional source.
 * MaterialTheme is the only design-token provider; there is no parallel palette.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiTheme(
    mode: String = "auto",
    edition: String = "oat",
    highContrast: Boolean = false,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val selected = BakiEdition.from(edition)
    val palette = paletteFor(selected, dark)
    val scheme = if (palette == null) {
        if (highContrast) {
            if (dark) BakiDarkHighContrast else BakiLightHighContrast
        } else if (dark) BakiDarkColors else BakiLightColors
    } else {
        val base = when {
            highContrast && dark -> BakiDarkHighContrast
            highContrast -> BakiLightHighContrast
            dark -> BakiDarkColors
            else -> BakiLightColors
        }
        themed(base, palette)
    }
    val board = boardFor(selected, dark)
    val sans = bakiSansFamily()
    val mono = bakiMonoFamily()
    val type = remember(sans) { bakiTypography(sans) }
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion, LocalBakiMono provides mono, LocalBakiBoard provides board) {
    MaterialTheme(
        colorScheme = scheme,
        typography = type,
        shapes = Md3Shapes,
        motionScheme = if (reducedMotion) {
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

/** Baki's fixed Oat & Pine light palette. */
val BakiLightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF0B331E),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFF7F1E4),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFCBEAD5),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF0B331E),
    inversePrimary = androidx.compose.ui.graphics.Color(0xFFA7E8BD),
    secondary = androidx.compose.ui.graphics.Color(0xFFB8432A),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFFBD9CF),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF3B0D02),
    tertiary = androidx.compose.ui.graphics.Color(0xFF7A5100),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFBE0B0),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF2A1C00),
    background = androidx.compose.ui.graphics.Color(0xFFF4EFE6),
    onBackground = androidx.compose.ui.graphics.Color(0xFF1B1712),
    surface = androidx.compose.ui.graphics.Color(0xFFFFFCF5),
    onSurface = androidx.compose.ui.graphics.Color(0xFF1B1712),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE8E0D4),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF51483D),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFF0B331E),
    inverseSurface = androidx.compose.ui.graphics.Color(0xFF332E27),
    inverseOnSurface = androidx.compose.ui.graphics.Color(0xFFF7F1E4),
    error = androidx.compose.ui.graphics.Color(0xFFB3261E),
    onError = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    errorContainer = androidx.compose.ui.graphics.Color(0xFFF9DEDC),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFF410E0B),
    outline = androidx.compose.ui.graphics.Color(0xFF776C60),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFD4C9BA),
    scrim = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceBright = androidx.compose.ui.graphics.Color(0xFFFFFDF8),
    surfaceDim = androidx.compose.ui.graphics.Color(0xFFE7DED1),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF7F0E4),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFF5EEE3),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFEFE6D9),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFE8DED1),
)

/** Baki's fixed Roast & Pine dark palette. */
val BakiDarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFA7E8BD),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF1B110B),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF2B4A36),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD7F7E2),
    inversePrimary = androidx.compose.ui.graphics.Color(0xFF0B331E),
    secondary = androidx.compose.ui.graphics.Color(0xFFFFB4A0),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF5A1808),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF7A2D18),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD0),
    tertiary = androidx.compose.ui.graphics.Color(0xFFF2C66D),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF3A2900),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF564000),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFE2A6),
    background = androidx.compose.ui.graphics.Color(0xFF161210),
    onBackground = androidx.compose.ui.graphics.Color(0xFFF2ECE4),
    surface = androidx.compose.ui.graphics.Color(0xFF161210),
    onSurface = androidx.compose.ui.graphics.Color(0xFFF2ECE4),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF4B443B),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFD6CCC0),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFFA7E8BD),
    inverseSurface = androidx.compose.ui.graphics.Color(0xFFF2ECE4),
    inverseOnSurface = androidx.compose.ui.graphics.Color(0xFF332E27),
    error = androidx.compose.ui.graphics.Color(0xFFFFB4AB),
    onError = androidx.compose.ui.graphics.Color(0xFF690005),
    errorContainer = androidx.compose.ui.graphics.Color(0xFF93000A),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
    outline = androidx.compose.ui.graphics.Color(0xFFA79A8B),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF554D43),
    scrim = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceBright = androidx.compose.ui.graphics.Color(0xFF3E342B),
    surfaceDim = androidx.compose.ui.graphics.Color(0xFF161210),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF0F0C09),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF211B16),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF211B16),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF2A231D),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF352B23),
)

/** High-contrast Oat & Pine variants. */
val BakiLightHighContrast = BakiLightColors.copy(
    primary = androidx.compose.ui.graphics.Color(0xFF062B18),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFDF8),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF001B0D),
    secondary = androidx.compose.ui.graphics.Color(0xFF8F2D17),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF2A0700),
    tertiary = androidx.compose.ui.graphics.Color(0xFF5F4000),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF1F1400),
    background = androidx.compose.ui.graphics.Color(0xFFFFFBF4),
    onBackground = androidx.compose.ui.graphics.Color(0xFF000000),
    surface = androidx.compose.ui.graphics.Color(0xFFFFFBF4),
    onSurface = androidx.compose.ui.graphics.Color(0xFF000000),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF2E2822),
    outline = androidx.compose.ui.graphics.Color(0xFF4A4035),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF7A6B5B),
)

/** High-contrast Roast & Pine variants. */
val BakiDarkHighContrast = BakiDarkColors.copy(
    primary = androidx.compose.ui.graphics.Color(0xFFC8F7D9),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF001509),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF1E4A2D),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondary = androidx.compose.ui.graphics.Color(0xFFFFDAD0),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF2A0802),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF7A2D18),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiary = androidx.compose.ui.graphics.Color(0xFFFFE2A6),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF231800),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF5C4300),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    background = androidx.compose.ui.graphics.Color(0xFF080605),
    onBackground = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    surface = androidx.compose.ui.graphics.Color(0xFF080605),
    onSurface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFF2ECE4),
    outline = androidx.compose.ui.graphics.Color(0xFFD6CCC0),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFA79A8B),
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
