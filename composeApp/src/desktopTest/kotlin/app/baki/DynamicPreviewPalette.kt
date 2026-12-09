package app.baki

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Deterministic wallpaper-like palette for off-device Dynamic Color previews.
 *
 * Warm terracotta + sage, deliberately distinct from Braun Chalk/Carbon so dynamic-only
 * surfaces are easy to spot in [PhoneShot]. Keep this fixture stable: it is a visual test,
 * not a live Material You extraction.
 */
internal fun dynamicPreviewScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFFFFB59A),
        onPrimary = Color(0xFF54200D),
        primaryContainer = Color(0xFF70341F),
        onPrimaryContainer = Color(0xFFFFDBCE),
        secondary = Color(0xFFC4D1AF),
        onSecondary = Color(0xFF2E371F),
        secondaryContainer = Color(0xFF444E34),
        onSecondaryContainer = Color(0xFFE0EDCB),
        tertiary = Color(0xFFA7CCDF),
        onTertiary = Color(0xFF0B3444),
        tertiaryContainer = Color(0xFF274B5C),
        onTertiaryContainer = Color(0xFFC2E8FB),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF1A120E),
        onBackground = Color(0xFFF1DFD7),
        surface = Color(0xFF1A120E),
        onSurface = Color(0xFFF1DFD7),
        surfaceVariant = Color(0xFF53433C),
        onSurfaceVariant = Color(0xFFD8C2B8),
        outline = Color(0xFFA08D84),
        outlineVariant = Color(0xFF53433C),
        surfaceDim = Color(0xFF1A120E),
        surfaceBright = Color(0xFF423732),
        surfaceContainerLowest = Color(0xFF140C09),
        surfaceContainerLow = Color(0xFF231A16),
        surfaceContainer = Color(0xFF271E1A),
        surfaceContainerHigh = Color(0xFF322823),
        surfaceContainerHighest = Color(0xFF3D322D),
        inverseSurface = Color(0xFFF1DFD7),
        inverseOnSurface = Color(0xFF392E29),
        inversePrimary = Color(0xFF8C4A32),
        scrim = Color(0xFF000000),
    )
} else {
    lightColorScheme(
        primary = Color(0xFF8C4A32),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDBCE),
        onPrimaryContainer = Color(0xFF351000),
        secondary = Color(0xFF5C6B4C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE0EDCB),
        onSecondaryContainer = Color(0xFF19210F),
        tertiary = Color(0xFF3F6374),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC2E8FB),
        onTertiaryContainer = Color(0xFF001F2A),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFFF8F5),
        onBackground = Color(0xFF231A16),
        surface = Color(0xFFFFF8F5),
        onSurface = Color(0xFF231A16),
        surfaceVariant = Color(0xFFF4DED4),
        onSurfaceVariant = Color(0xFF53433C),
        outline = Color(0xFF85736B),
        outlineVariant = Color(0xFFD8C2B8),
        surfaceDim = Color(0xFFE8D6CE),
        surfaceBright = Color(0xFFFFF8F5),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF1EA),
        surfaceContainer = Color(0xFFFBEADF),
        surfaceContainerHigh = Color(0xFFF5E4DA),
        surfaceContainerHighest = Color(0xFFEFDED4),
        inverseSurface = Color(0xFF392E29),
        inverseOnSurface = Color(0xFFFFEDE5),
        inversePrimary = Color(0xFFFFB59A),
        scrim = Color(0xFF000000),
    )
}
