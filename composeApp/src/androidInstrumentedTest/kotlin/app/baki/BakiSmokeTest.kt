package app.baki

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Self-contained Android instrumentation smoke suite (.verify / debug builds).
 * Exercises the real Android Compose shell, SQLCipher encrypted storage, and backup restore
 * without requiring external manual fixtures on /sdcard.
 */
@RunWith(AndroidJUnit4::class)
class BakiSmokeTest {
    @get:Rule(order = 0)
    val locationPermission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun encryptedBackupRestoreDrillWorksOnAndroidSqlite() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        AppCtx.attach(ctx)
        val fixture = app.activity.getExternalFilesDir(null)?.resolve("baki-restore-test.json")
        if (fixture != null && fixture.exists()) {
            val restored = loadLocal()
            val expected = summarizeBackup(fixture.readText()) ?: error("fixture was not a backup")
            assertEquals(expected.entries, restored.entries.size)
            assertEquals(expected.shifts, restored.shifts.size)
            return
        }
        // Verify isolated .verify / .verify.debug package guard cannot miss debug verify builds.
        assertTrue(isVerifyPackage("app.baki.compose.verify"))
        assertTrue(isVerifyPackage("app.baki.compose.verify.debug"))
        assertTrue(!isVerifyPackage("app.baki.compose"))
        assertTrue(!isVerifyPackage("app.baki.compose.debug"))

        // Self-contained clean-install encrypted v2 (PBKDF2) restore drill through BakiRepo + Android SQLCipher.
        val sampleStore = Store(
            v = 1,
            updatedAt = "2026-12-21T10:00:00Z",
            entries = listOf(
                Entry(id = "and-e1", date = "2026-12-21", type = "expense", cat = "fuel", amount = 4_800L, odo = 85_000, updated = "2026-12-21T09:00:00Z"),
            ),
            shifts = listOf(
                Shift(id = "and-s1", date = "2026-12-21", start = "08:00", hours = 4.5, km = 92.0, gross = 15_500L, updated = "2026-12-21T12:30:00Z"),
            ),
            settings = Settings(
                dailyFoodCapCents = 2_500,
                deductReservesFromSafeToSpend = true,
                reservedFunds = listOf(
                    ReservedFund(id = "fuel", name = "Fuel", mode = FUND_MODE_AUTO_KM, linkedCats = listOf("fuel"), targetCents = 20_000L, updated = "2026-12-21T08:00:00Z"),
                ),
            ),
        )
        val pass = "android-smoke-drill-key"
        val json = BakiJson.encodeToString(BakiBackupBundle.serializer(), BakiBackupBundle(exportedAt = "2026-12-21T10:00:00Z", store = sampleStore))
        val sealed = encryptBackup(json, pass)
        assertNotNull(sealed)
        assertTrue(sealed!!.startsWith(ENCRYPTED_BACKUP_PREFIX))
        assertTrue(isEncryptedBackup(sealed))
        val opened = decryptBackup(sealed, pass)
        assertNotNull(opened)

        val dbName = "baki-smoke-restore.db"
        ctx.deleteDatabase(dbName)
        val storage = NormalizedSqliteStorage(dbName, "android-smoke-db-key")
        val repo = BakiRepo(
            initial = ClientConfig(storageEngine = "sqlite", serverUrl = "", allowWrites = true, pendingPush = false),
            customStorage = storage,
        )
        try {
            val added = kotlinx.coroutines.runBlocking { repo.importJson(opened!!) }
            assertTrue("importJson must restore entry and shift into Android SQLCipher", added >= 2)
            val loaded = storage.loadWithOperations(OperationLog("smoke-op.log", "smoke-op.meta"))
            assertEquals(1, loaded.entries.size)
            assertEquals(1, loaded.shifts.size)
            assertEquals(2_500L, loaded.settings.dailyFoodCapCents)
            assertTrue(loaded.settings.deductReservesFromSafeToSpend)
            assertTrue(loaded.settings.reservedFunds.any { it.id == "fuel" && it.targetCents == 20_000L })
        } finally {
            repo.close()
            ctx.deleteDatabase(dbName)
        }
    }

    @Test
    fun phoneShellNavigationAndCoreTabsWork() {
        app.waitUntil(15_000) {
            runCatching {
                app.onAllNodesWithText("Today").fetchSemanticsNodes().isNotEmpty() ||
                    app.onAllNodesWithText("Baki").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }

        app.onNodeWithContentDescription("Stats").performClick()
        app.waitForIdle()
        app.onNodeWithContentDescription("Plan").performClick()
        app.waitForIdle()
        app.onNodeWithContentDescription("Settings").performClick()
        app.waitForIdle()
        app.onNodeWithText("Money").assertIsDisplayed()
        app.onNodeWithText("Work").performClick()
        app.waitForIdle()
        app.onNodeWithText("App").performClick()
        app.waitForIdle()
        app.onNodeWithText("Server address").assertIsDisplayed()
    }
}
