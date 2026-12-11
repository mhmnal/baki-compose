package app.baki

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Geometry contracts that screenshots cannot assert. Uses the real App at a real density.
 */
@OptIn(ExperimentalTestApi::class)
class UiContractTest {
    private fun app(): BakiRepo {
        val live = File(LocalStore.path()).parentFile?.let { File(it, "live.json") }
        live?.delete()
        return BakiRepo(
            ClientConfig(storageEngine = "json", serverUrl = "http://127.0.0.1:1", allowWrites = true, themeMode = "light"),
        )
    }

    @Test
    fun morphFabIsIntegratedIntoTheNavigation() = runSkikoComposeUiTest(
        size = Size(720f, 1600f), density = Density(2f),
    ) {
        PhonePreview.active = true
        try {
            setContent { BakiTheme("light") { App(app()) } }
            waitForIdle()
            val fab = onNodeWithTag("fab-add").getUnclippedBoundsInRoot()
            val nav = onNodeWithTag("bottom-navigation").getUnclippedBoundsInRoot()
            assertTrue(
                fab.left.value >= nav.left.value - 1f && fab.right.value <= nav.right.value + 1f,
                "morph FAB ${fab.left.value}..${fab.right.value} should sit inside nav ${nav.left.value}..${nav.right.value}",
            )
            assertTrue(
                fab.top.value >= nav.top.value - 1f && fab.bottom.value <= nav.bottom.value + 1f,
                "morph FAB ${fab.top.value}..${fab.bottom.value} should stay inside the dock's vertical band ${nav.top.value}..${nav.bottom.value}",
            )
            onNodeWithTag("fab-add").assertWidthIsAtLeast(48.dp)
            onNodeWithTag("fab-add").assertHeightIsAtLeast(48.dp)
        } finally {
            PhonePreview.active = false
        }
    }

    @Test
    fun quickMenuOpensAboveTheDock() = runSkikoComposeUiTest(
        size = Size(720f, 1600f), density = Density(2f),
    ) {
        PhonePreview.active = true
        try {
            setContent { BakiTheme("light") { App(app()) } }
            waitForIdle()
            val fab = onNodeWithTag("fab-add").getUnclippedBoundsInRoot()
            onNodeWithTag("fab-add").performClick()
            waitForIdle()
            onNodeWithContentDescription("Close quick actions").assertExists()
            onNodeWithText("Add spending").assertExists()
            val item = onNode(
                hasAnyDescendant(hasText("Add spending")) and hasClickAction(),
                useUnmergedTree = true,
            ).getUnclippedBoundsInRoot()
            assertTrue(
                item.bottom.value <= fab.top.value + 1f,
                "menu item bottom ${item.bottom.value} was not above the FAB ${fab.top.value}",
            )
            onNode(
                hasAnyDescendant(hasText("Add spending")) and hasClickAction(),
                useUnmergedTree = true,
            ).assertHeightIsAtLeast(48.dp)
        } finally {
            PhonePreview.active = false
        }
    }

    @Test
    fun connectedChoicesMeetTouchTargets() = runSkikoComposeUiTest(
        size = Size(720f, 1600f), density = Density(2f),
    ) {
        PhonePreview.active = true
        try {
            setContent { BakiTheme("light") { App(app()) } }
            waitForIdle()
            onNodeWithTag("header-settings").performClick()
            waitForIdle()
            val choices = onAllNodesWithTag("baki-choice", useUnmergedTree = true)
            choices.fetchSemanticsNodes().forEachIndexed { index, _ ->
                choices[index].assertWidthIsAtLeast(48.dp)
                choices[index].assertHeightIsAtLeast(48.dp)
            }
        } finally {
            PhonePreview.active = false
        }
    }

    @Test
    fun todayHeroHasSpokenSummary() = runSkikoComposeUiTest(
        size = Size(720f, 1600f), density = Density(2f),
    ) {
        PhonePreview.active = true
        try {
            setContent { BakiTheme("light") { App(app()) } }
            waitForIdle()
            // The hero remains the one announcement for today's net.
            onNodeWithContentDescription("Today's take, RM", substring = true).assertExists()
        } finally {
            PhonePreview.active = false
        }
    }

    @Test
    fun wideRailStartsExpanded() = runSkikoComposeUiTest(
        size = Size(1760f, 1600f), density = Density(2f),
    ) {
        PhonePreview.active = true
        try {
            setContent { BakiTheme("light") { App(app()) } }
            waitForIdle()
            onNodeWithContentDescription("Collapse navigation").assertExists()
            onNodeWithTag("bottom-navigation").assertDoesNotExist()
        } finally {
            PhonePreview.active = false
        }
    }
}
