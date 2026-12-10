package app.baki

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContrastResolutionTest {
    private val darkSurface = Color(0xFF202020)
    private val low = Color(0xFF444444)
    private val mid = Color(0xFF777777)
    private val high = Color.White

    private fun scheme(tertiary: Color, primary: Color, onSurface: Color = high) = darkColorScheme(
        tertiary = tertiary,
        primary = primary,
        onSurface = onSurface,
        surfaceContainerHigh = darkSurface,
    )

    @Test
    fun whiteOnBlackIsMaximumContrast() {
        assertTrue(calculateContrastRatio(Color.White, Color.Black) > 20f)
    }

    @Test
    fun goodTertiaryWins() {
        val scheme = scheme(tertiary = high, primary = low)
        assertEquals(high, scheme.resolvedPositiveColor())
    }

    @Test
    fun lowTertiaryFallsBackToPrimary() {
        val scheme = scheme(tertiary = low, primary = high)
        assertEquals(high, scheme.resolvedPositiveColor())
    }

    @Test
    fun bothLowFallBackToOnSurface() {
        val scheme = scheme(tertiary = low, primary = low, onSurface = Color(0xFFEAEAEA))
        assertEquals(Color(0xFFEAEAEA), scheme.resolvedPositiveColor())
    }

    @Test
    fun largeDisplayAcceptsThreeToOne() {
        val scheme = scheme(tertiary = mid, primary = low)
        assertEquals(mid, scheme.resolvedPositiveColor(role = ContrastRole.LargeDisplay))
    }
}
