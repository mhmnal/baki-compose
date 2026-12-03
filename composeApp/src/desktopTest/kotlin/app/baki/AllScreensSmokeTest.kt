package app.baki

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Fast crash-smoke coverage across every Phone tab and Desktop view in dark and light mode.
 * Keeps full-app composition verification inside the default `desktopTest` gate (<3s) without
 * writing 100+ review PNGs to disk on every test run.
 */
class AllScreensSmokeTest {
    @Test
    fun allPhoneAndDesktopScreensComposeCleanly() = runBlocking {
        val repo = BakiRepo(
            ClientConfig(
                storageEngine = "json",
                serverUrl = "http://127.0.0.1:1",
                allowWrites = true,
                themeMode = "dark",
                reducedMotion = true,
            ),
        )
        val today = todayIso()
        runCatching { repo.addShift(date = today, start = "08:10", hours = 4.0, km = 80.0, grossCents = 9_500, note = "smoke") }
        runCatching { repo.addExpense(1_500, "food", "lunch", today) }

        var rendered = 0
        try {
            for (mode in listOf("dark", "light")) {
                repo.setThemeMode(mode)
                PhonePreview.active = true
                for (tab in 0..4) {
                    PhonePreview.initialTab = tab
                    val scene = ImageComposeScene(width = 390, height = 844, density = Density(1f)) {
                        App(repo)
                    }
                    try {
                        scene.render()
                        scene.render(50_000_000L)
                    } finally {
                        scene.close()
                    }
                    rendered++
                }
                PhonePreview.active = false
                for (view in listOf("overview", "entries", "shifts", "routes", "compare", "year", "audit", "settings")) {
                    PhonePreview.desktopView = view
                    val scene = ImageComposeScene(width = 1280, height = 800, density = Density(1f)) {
                        App(repo)
                    }
                    try {
                        scene.render()
                        scene.render(50_000_000L)
                    } finally {
                        scene.close()
                    }
                    rendered++
                }
            }
        } finally {
            PhonePreview.active = false
            PhonePreview.initialTab = 0
            PhonePreview.desktopView = null
        }
        assertTrue(rendered == 26, "Expected 26 screen smoke renders, got $rendered")
    }
}
