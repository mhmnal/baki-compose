package app.baki

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Ensures the connected-group selection actually animates instead of snapping. The frame is
 * advanced explicitly, so this is deterministic and independent of wall-clock animation.
 */
@OptIn(ExperimentalTestApi::class)
class MotionContractTest {
    @Test
    fun connectedGroupMorphsAcrossFrames() = runSkikoComposeUiTest(
        size = Size(720f, 1200f),
        density = Density(2f),
    ) {
        mainClock.autoAdvance = false
        var selected by mutableStateOf("Money")
        setContent {
            BakiTheme("light") {
                ConnectedChoiceGroup(
                    options = listOf("Money", "Shift", "App"),
                    selected = selected,
                    onSelect = { selected = it },
                )
            }
        }
        waitForIdle()
        onNodeWithText("Shift").performClick()
        mainClock.advanceTimeBy(16)
        val mid = captureToImage().toPixelMap()
        mainClock.advanceTimeBy(1_000)
        val settled = captureToImage().toPixelMap()
        var different = 0
        for (y in 0 until mid.height) {
            for (x in 0 until mid.width) {
                if (mid[x, y] != settled[x, y]) different++
            }
        }
        assertFalse(different == 0, "selected group snapped instead of morphing")
    }

    @Test
    fun coverSealAnimatesEntranceAndLiveBreathAndRespectsReducedMotion() = runSkikoComposeUiTest(
        size = Size(160f, 160f),
        density = Density(2f),
    ) {
        mainClock.autoAdvance = false
        var reduced by mutableStateOf(false)
        setContent {
            BakiTheme("dark") {
                CompositionLocalProvider(LocalReducedMotion provides reduced) {
                    Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                        BakiSeal(live = true)
                    }
                }
            }
        }
        mainClock.advanceTimeBy(40)
        val beforePress = captureToImage().toPixelMap()
        mainClock.advanceTimeBy(500)
        val afterPress = captureToImage().toPixelMap()
        var pressDiff = 0
        for (y in 0 until beforePress.height) {
            for (x in 0 until beforePress.width) {
                if (beforePress[x, y] != afterPress[x, y]) pressDiff++
            }
        }
        assertFalse(pressDiff == 0, "BakiSeal stayed static during entrance press")

        // Verify live breathing visibly changes across half a breath cycle (~1.1s).
        mainClock.advanceTimeBy(1_100)
        val breathPeak = captureToImage().toPixelMap()
        var breathDiff = 0
        for (y in 0 until afterPress.height) {
            for (x in 0 until afterPress.width) {
                if (afterPress[x, y] != breathPeak[x, y]) breathDiff++
            }
        }
        assertFalse(breathDiff == 0, "BakiSeal failed to breathe while live=true")

        // Verify reduced motion holds the seal still.
        reduced = true
        mainClock.advanceTimeBy(500)
        val reducedA = captureToImage().toPixelMap()
        mainClock.advanceTimeBy(1_100)
        val reducedB = captureToImage().toPixelMap()
        var reducedDiff = 0
        for (y in 0 until reducedA.height) {
            for (x in 0 until reducedA.width) {
                if (reducedA[x, y] != reducedB[x, y]) reducedDiff++
            }
        }
        assertEquals(0, reducedDiff, "BakiSeal moved while LocalReducedMotion=true")
    }
}
