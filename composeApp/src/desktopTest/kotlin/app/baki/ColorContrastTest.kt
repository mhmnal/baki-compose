package app.baki

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

class ColorContrastTest {
    private data class SeedFixture(
        val name: String,
        val dark: Boolean,
        val scheme: ColorScheme,
    )

    private fun linearize(channel: Float): Double =
        if (channel <= 0.03928f) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun relativeLuminance(c: Color): Double =
        0.2126 * linearize(c.red) + 0.7152 * linearize(c.green) + 0.0722 * linearize(c.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private val fixtures = listOf(
        SeedFixture(
            name = "Pixel Bold (EXPRESSIVE) Dark",
            dark = true,
            scheme = darkColorScheme(
                primary = Color(0xFFA4C8FF), onPrimary = Color(0xFF00315E),
                secondaryContainer = Color(0xFF394B40), onSecondaryContainer = Color(0xFFD0E8D7),
                tertiary = Color(0xFF6DD58C), tertiaryContainer = Color(0xFF8EF5AA), onTertiaryContainer = Color(0xFF00210D),
                surfaceContainerLow = Color(0xFF191C20), surfaceContainerHigh = Color(0xFF282B30),
                onSurface = Color(0xFFE2E2E9), onSurfaceVariant = Color(0xFFC3C6CF),
            ),
        ),
        SeedFixture(
            name = "Pixel Bold (EXPRESSIVE) Light",
            dark = false,
            scheme = lightColorScheme(
                primary = Color(0xFF285EA7), onPrimary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFD0E8D7), onSecondaryContainer = Color(0xFF102016),
                tertiary = Color(0xFF1E8855), tertiaryContainer = Color(0xFFA6F2C0), onTertiaryContainer = Color(0xFF00210D),
                surfaceContainerLow = Color(0xFFF3F3FA), surfaceContainerHigh = Color(0xFFE7E8EE),
                onSurface = Color(0xFF191C20), onSurfaceVariant = Color(0xFF43474E),
            ),
        ),
        SeedFixture(
            name = "Pixel Bright (VIBRANT) Dark",
            dark = true,
            scheme = darkColorScheme(
                primary = Color(0xFF9FCAFF), onPrimary = Color(0xFF003258),
                secondaryContainer = Color(0xFF3A4857), onSecondaryContainer = Color(0xFFD6E4F7),
                tertiary = Color(0xFFFFB0C8), tertiaryContainer = Color(0xFFFFD9E2), onTertiaryContainer = Color(0xFF3E001D),
                surfaceContainerLow = Color(0xFF181C22), surfaceContainerHigh = Color(0xFF272B31),
                onSurface = Color(0xFFE1E2E8), onSurfaceVariant = Color(0xFFC2C7CF),
            ),
        ),
        SeedFixture(
            name = "Pixel Bright (VIBRANT) Light",
            dark = false,
            scheme = lightColorScheme(
                primary = Color(0xFF0061A4), onPrimary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFD6E4F7), onSecondaryContainer = Color(0xFF0F1D2A),
                tertiary = Color(0xFF984061), tertiaryContainer = Color(0xFFFFD9E2), onTertiaryContainer = Color(0xFF3E001D),
                surfaceContainerLow = Color(0xFFF2F3FA), surfaceContainerHigh = Color(0xFFE7E8EE),
                onSurface = Color(0xFF191C20), onSurfaceVariant = Color(0xFF42474E),
            ),
        ),
        SeedFixture(
            name = "Pixel Soft (TONAL_SPOT) Dark",
            dark = true,
            scheme = darkColorScheme(
                primary = Color(0xFFADC6FF), onPrimary = Color(0xFF102F60),
                secondaryContainer = Color(0xFF404759), onSecondaryContainer = Color(0xFFDBE2F9),
                tertiary = Color(0xFFDFBBDE), tertiaryContainer = Color(0xFF583E5A), onTertiaryContainer = Color(0xFFFCD7FB),
                surfaceContainerLow = Color(0xFF1A1B20), surfaceContainerHigh = Color(0xFF282A2F),
                onSurface = Color(0xFFE3E2E9), onSurfaceVariant = Color(0xFFC4C6D0),
            ),
        ),
        SeedFixture(
            name = "Pixel Soft (TONAL_SPOT) Light",
            dark = false,
            scheme = lightColorScheme(
                primary = Color(0xFF445E91), onPrimary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFDBE2F9), onSecondaryContainer = Color(0xFF141B2C),
                tertiary = Color(0xFF715573), tertiaryContainer = Color(0xFFFCD7FB), onTertiaryContainer = Color(0xFF29132D),
                surfaceContainerLow = Color(0xFFF3F3FA), surfaceContainerHigh = Color(0xFFE8E7EE),
                onSurface = Color(0xFF1A1B20), onSurfaceVariant = Color(0xFF44474F),
            ),
        ),
        SeedFixture(
            name = "Low-Chroma (SPRITZ) Dark",
            dark = true,
            scheme = darkColorScheme(
                primary = Color(0xFFC6C6C9), onPrimary = Color(0xFF2F3033),
                secondaryContainer = Color(0xFF454649), onSecondaryContainer = Color(0xFFE2E2E5),
                tertiary = Color(0xFFC9C5CA), tertiaryContainer = Color(0xFF48454A), onTertiaryContainer = Color(0xFFE6E1E6),
                surfaceContainerLow = Color(0xFF1B1B1D), surfaceContainerHigh = Color(0xFF2A2A2C),
                onSurface = Color(0xFFE4E2E4), onSurfaceVariant = Color(0xFFC6C6C8),
            ),
        ),
        SeedFixture(
            name = "Low-Chroma (SPRITZ) Light",
            dark = false,
            scheme = lightColorScheme(
                primary = Color(0xFF5D5E61), onPrimary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFE2E2E5), onSecondaryContainer = Color(0xFF1A1B1E),
                tertiary = Color(0xFF605D62), tertiaryContainer = Color(0xFFE6E1E6), onTertiaryContainer = Color(0xFF1D1B1F),
                surfaceContainerLow = Color(0xFFF4F3F5), surfaceContainerHigh = Color(0xFFE8E8EA),
                onSurface = Color(0xFF1B1B1D), onSurfaceVariant = Color(0xFF464649),
            ),
        ),
        SeedFixture(
            name = "Nothing OEM Dark",
            dark = true,
            scheme = darkColorScheme(
                primary = Color(0xFFFFB4A8), onPrimary = Color(0xFF690005),
                secondaryContainer = Color(0xFF4A3D3B), onSecondaryContainer = Color(0xFFF5DDD9),
                tertiary = Color(0xFFE0C38C), tertiaryContainer = Color(0xFF584419), onTertiaryContainer = Color(0xFFFDE0A6),
                surfaceContainerLow = Color(0xFF1C1B1B), surfaceContainerHigh = Color(0xFF2B2929),
                onSurface = Color(0xFFE6E1E1), onSurfaceVariant = Color(0xFFCCC4C3),
            ),
        ),
        SeedFixture(
            name = "Nothing OEM Light",
            dark = false,
            scheme = lightColorScheme(
                primary = Color(0xFFB3261E), onPrimary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFF5DDD9), onSecondaryContainer = Color(0xFF2C1512),
                tertiary = Color(0xFF725B2E), tertiaryContainer = Color(0xFFFDE0A6), onTertiaryContainer = Color(0xFF271900),
                surfaceContainerLow = Color(0xFFF6F2F2), surfaceContainerHigh = Color(0xFFEBE6E6),
                onSurface = Color(0xFF1C1B1B), onSurfaceVariant = Color(0xFF4D4544),
            ),
        ),
    )

    @Test
    fun allSeedsMeetContrastGuarantees() {
        for (fixture in fixtures) {
            val s = fixture.scheme.withA17LuminousSurfaces(fixture.dark)
            val heroContrast = contrastRatio(s.primary, s.surfaceContainerHigh)
            assertTrue(
                heroContrast >= 4.5,
                "${fixture.name}: Today hero primary numeral contrast $heroContrast < 4.5",
            )
            val neutralHeroContrast = contrastRatio(s.onSurface, s.surfaceContainerHigh)
            assertTrue(
                neutralHeroContrast >= 7.0,
                "${fixture.name}: neutral hero numeral contrast $neutralHeroContrast < 7.0",
            )

            val primaryContrast = contrastRatio(s.onPrimary, s.primary)
            assertTrue(
                primaryContrast >= 4.5,
                "${fixture.name}: primary button contrast $primaryContrast < 4.5",
            )

            val metaContrast = contrastRatio(s.onSurfaceVariant, s.surfaceContainerLow)
            assertTrue(
                metaContrast >= 4.5,
                "${fixture.name}: metadata contrast $metaContrast < 4.5",
            )

            val navContrast = contrastRatio(s.onSecondaryContainer, s.secondaryContainer)
            assertTrue(
                navContrast >= 4.5,
                "${fixture.name}: selected nav contrast $navContrast < 4.5",
            )

            val successColor = if (fixture.dark) Color(0xFF6DD58C) else Color(0xFF1B6E3A)
            val successLow = contrastRatio(successColor, s.surfaceContainerLow)
            val successHigh = contrastRatio(successColor, s.surfaceContainerHigh)
            assertTrue(
                successLow >= 4.5 && successHigh >= 4.5,
                "${fixture.name}: fixed success contrast low=$successLow high=$successHigh < 4.5",
            )
        }
    }
}
