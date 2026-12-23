package app.baki

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Zero-skip end-to-end tests against a real ephemeral Node `server/server.mjs` and
 * cross-platform PBKDF2 v2 backup crypto interop (Kotlin <-> Node.js).
 */
class SyncSafetyAndBackupV2Test {

    private fun memoryStorage(initial: Store = Store()): LedgerStorage = object : LedgerStorage {
        private var current = initial
        override fun loadWithOperations(log: OperationLog): Store = current
        override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) {
            current = store
        }
        override fun path(): String = "memory"
        override fun exportJson(): String? = null
    }

    @Test
    fun readOnlyDesktopAdoptsPhoneSettingsEvenWithLegacyPendingPushTrue() = runBlocking {
        EphemeralTestServer.start().use { srv ->
            // 1. Phone pushes rich settings (profit, budgets, ReservedFunds, goals, trackers, cash anchor)
            val phone = BakiRepo(
                initial = ClientConfig(storageEngine = "json", serverUrl = srv.baseUrl, allowWrites = true, pendingPush = false),
                customStorage = memoryStorage(),
            )
            try {
                val customProfit = Profit(fuelPrice = 2.05, kmPerLitre = 14.8, wearPerKm = 0.11, targetRate = 24.0)
                phone.updateProfit(customProfit)
                phone.setDailyFoodCap(2_500L)
                assertTrue(
                    phone.saveReservedFund(
                        ReservedFund(
                            id = "fund-tyres",
                            name = "Tyres",
                            mode = FUND_MODE_SINKING,
                            linkedCats = listOf("maintenance"),
                            targetCents = 80_000L,
                            updated = nowIso(),
                        ),
                    ),
                )
                assertTrue(phone.setDeductReservesFromSafeToSpend(true))
                phone.setCashAnchor(50_000L, date = "2026-12-23")
                phone.sync()
                assertNull(phone.lastError, "phone sync error: ${phone.lastError}, status=${phone.status}")
                val onServer = TrackerClient(srv.baseUrl).pull()
                assertNotNull(onServer, "server store should be pullable")
                assertEquals(14.8, onServer.settings.profit.kmPerLitre, 0.001, "server should have phone's kmPerLitre (phone.pendingPush=${phone.pendingPush}, phone.kmPerLitre=${phone.store.settings.profit.kmPerLitre})")

                // 2. Read-only Desktop starts with legacy pendingPush=true and stale default settings + newer updatedAt!
                val staleDesktopStore = Store(
                    updatedAt = "2026-12-24T23:59:59Z",
                    settings = Settings(), // defaults!
                )
                val desktop = BakiRepo(
                    initial = ClientConfig(storageEngine = "json", serverUrl = srv.baseUrl, allowWrites = false, pendingPush = true),
                    customStorage = memoryStorage(staleDesktopStore),
                )
                try {
                    desktop.sync()
                    assertFalse(desktop.pendingPush, "Read-only Desktop must clear stale pendingPush after pull")
                    assertEquals(14.8, desktop.store.settings.profit.kmPerLitre, 0.001)
                    assertEquals(24.0, desktop.store.settings.profit.targetRate, 0.001)
                    assertEquals(2_500L, desktop.store.settings.dailyFoodCapCents)
                    assertTrue(desktop.store.settings.deductReservesFromSafeToSpend)
                    assertEquals("2026-12-23", desktop.store.settings.cashAnchoredOn)
                    assertTrue(desktop.store.settings.reservedFunds.any { it.id == "fund-tyres" && it.targetCents == 80_000L })
                } finally {
                    desktop.close()
                }
            } finally {
                phone.close()
            }
        }
    }

    @Test
    fun freshWritableInstallDoesNotClobberServerSettingsWithDefaults() = runBlocking {
        EphemeralTestServer.start().use { srv ->
            val phone1 = BakiRepo(
                initial = ClientConfig(storageEngine = "json", serverUrl = srv.baseUrl, allowWrites = true, pendingPush = false),
                customStorage = memoryStorage(),
            )
            try {
                phone1.updateProfit(Profit(fuelPrice = 2.10, kmPerLitre = 15.2, targetRate = 25.0))
                phone1.setDailyFoodCap(3_000L)
                phone1.sync()

                // Brand-new writable install starts with empty Store() and even legacy pendingPush=true
                val freshPhone = BakiRepo(
                    initial = ClientConfig(storageEngine = "json", serverUrl = srv.baseUrl, allowWrites = true, pendingPush = true),
                    customStorage = memoryStorage(Store()),
                )
                try {
                    freshPhone.sync()
                    assertFalse(freshPhone.pendingPush, "Blank install should clear pendingPush after adopting remote")
                    assertEquals(15.2, freshPhone.store.settings.profit.kmPerLitre, 0.001)
                    assertEquals(3_000L, freshPhone.store.settings.dailyFoodCapCents)

                    // Confirm server itself was NOT overwritten with default settings!
                    val remote = TrackerClient(srv.baseUrl).pull()
                    assertNotNull(remote)
                    assertEquals(15.2, remote.settings.profit.kmPerLitre, 0.001)
                    assertEquals(3_000L, remote.settings.dailyFoodCapCents)
                } finally {
                    freshPhone.close()
                }
            } finally {
                phone1.close()
            }
        }
    }

    @Test
    fun endToEndBillEntryAndShiftSyncWorksAgainstLiveEphemeralServer() = runBlocking {
        EphemeralTestServer.start(token = "e2e-tok-99").use { srv ->
            val repo = BakiRepo(
                initial = ClientConfig(
                    storageEngine = "json",
                    serverUrl = srv.baseUrl,
                    serverToken = "e2e-tok-99",
                    allowWrites = true,
                    pendingPush = false,
                ),
                customStorage = memoryStorage(),
            )
            try {
                assertNotNull(repo.addExpense(1_450L, "food", "nasi lemak", "2026-12-23"))
                assertTrue(repo.saveBill(Bill("bill-phone", "CelcomDigi", 8_500L, "monthly", "phone", dueDay = 15)))
                assertTrue(repo.payBill("bill-phone", "2026-12"))
                repo.sync()

                val remote = TrackerClient(srv.baseUrl, "e2e-tok-99").pull()
                assertNotNull(remote)
                assertTrue(remote.entries.any { it.cat == "food" && it.amount == 1_450L })
                assertTrue(remote.billPayments.any { it.billId == "bill-phone" && it.period == "2026-12" && it.active })
            } finally {
                repo.close()
            }
        }
    }

    @Test
    fun backupV2SaltedPbkdf2InteroperatesWithNodeServerAndLegacyV1RemainsReadable() {
        val plain = """{"format":"baki-backup-v2","entries":[{"id":"e1","amount":2450}]}"""
        val pass = "baki-strong-passphrase-2026"

        val sealedA = encryptBackup(plain, pass)
        val sealedB = encryptBackup(plain, pass)
        assertNotNull(sealedA)
        assertNotNull(sealedB)
        assertTrue(sealedA.startsWith(ENCRYPTED_BACKUP_PREFIX))
        assertNotEquals(sealedA, sealedB, "Each v2 backup must use a fresh random salt and IV")
        assertTrue(isEncryptedBackup(sealedA))
        assertEquals(plain, decryptBackup(sealedA, pass))
        assertNull(decryptBackup(sealedA, "wrong-passphrase"))

        // Legacy v1 (BAKI-BACKUP-1: RT1 SHA-256) remains decryptable on Kotlin.
        val legacyV1 = ENCRYPTED_BACKUP_PREFIX_V1 + RouteBase64.encode(RouteCrypto.seal(pass, plain.encodeToByteArray()))
        assertTrue(isEncryptedBackup(legacyV1))
        assertEquals(plain, decryptBackup(legacyV1, pass))

        // Cross-platform verification with real Node server/backup-crypto.mjs!
        var root = File(System.getProperty("user.dir")).canonicalFile
        repeat(5) { if (!File(root, "server/backup-crypto.mjs").exists()) root = root.parentFile ?: root }
        val script = """
            import { encryptBackup, decryptBackup } from './server/backup-crypto.mjs';
            const fromKt = process.env.FROM_KT;
            const pass = process.env.PASS;
            const dec = decryptBackup(fromKt, pass);
            if (dec !== process.env.PLAIN) throw new Error('Node failed to decrypt Kotlin v2 backup');
            process.stdout.write(encryptBackup(dec, pass));
        """.trimIndent()
        val pb = ProcessBuilder("node", "--input-type=module", "-e", script).directory(root)
        pb.environment()["FROM_KT"] = sealedA
        pb.environment()["PASS"] = pass
        pb.environment()["PLAIN"] = plain
        val proc = pb.start()
        val fromNode = proc.inputStream.bufferedReader().readText()
        val err = proc.errorStream.bufferedReader().readText()
        assertEquals(0, proc.waitFor(), "Node interop script failed: $err")
        assertTrue(fromNode.startsWith(ENCRYPTED_BACKUP_PREFIX))
        assertEquals(plain, decryptBackup(fromNode, pass), "Kotlin must decrypt Node v2 PBKDF2 backup")
    }

    @Test
    fun stampChangedSettingsFieldsCoversCatsAndReservedFunds() {
        val prev = Settings()
        val addedCat = prev.cats.copy(catsOut = prev.cats.catsOut + Cat("wash2", "Polish", "✨"))
        val addedFund = prev.reservedFunds + ReservedFund(id = "tyres", name = "Tyres", mode = "sinking", targetCents = 80000L)
        val stamped = stampChangedSettingsFields(prev, prev.copy(cats = addedCat, reservedFunds = addedFund), at = "2026-12-24T01:00:00Z")
        assertEquals("2026-12-24T01:00:00Z", stamped.fieldUpdated["cats"])
        assertEquals("2026-12-24T01:00:00Z", stamped.fieldUpdated["reservedFunds"])
    }

    @Test
    fun serverBackupSealedRoutesAreCountedAndRestoredByImportJson() = runBlocking {
        val secret = "server-backup-secret-0161"
        val route = ShiftRoute(
            shiftId = "s-route-0161",
            date = "2026-12-24",
            points = listOf(
                RoutePoint(lat = 3.139, lon = 101.687, t = 1798000000000L, speed = 8.5),
                RoutePoint(lat = 3.148, lon = 101.695, t = 1798000060000L, speed = 9.2),
            ),
        )
        val routeJson = BakiJson.encodeToString(ShiftRoute.serializer(), route)
        val sealedBlob = RouteBase64.encode(RouteCrypto.seal(secret, routeJson.encodeToByteArray()))
        val storePayload = Store(
            updatedAt = "2026-12-24T01:00:00Z",
            entries = listOf(Entry("e-r1", "2026-12-24", "expense", "fuel", 3500L, "RON95", updated = "2026-12-24T01:00:00Z")),
        )
        val storeJson = BakiJson.encodeToString(Store.serializer(), storePayload).trimEnd('}')
        val serverBackupJson = """$storeJson,"sealedRoutes":[{"shiftId":"s-route-0161","date":"2026-12-24","blob":"$sealedBlob","at":"2026-12-24T01:00:00Z"}]}"""

        val summary = summarizeBackup(serverBackupJson)
        assertNotNull(summary)
        assertEquals(1, summary.routes, "summarizeBackup must count server sealedRoutes")

        val repo = BakiRepo(
            initial = ClientConfig(storageEngine = "json", serverUrl = "", allowWrites = false, pendingPush = false),
            customStorage = memoryStorage(),
        )
        try {
            val added = repo.importJson(serverBackupJson, passphrase = secret)
            assertEquals(1, added)
            val restoredRoute = RouteStore.route("s-route-0161")
            assertNotNull(restoredRoute, "importJson must decrypt and restore server sealedRoutes")
            assertEquals("2026-12-24", restoredRoute.date)
            assertEquals(2, restoredRoute.points.size)
        } finally {
            RouteStore.delete("s-route-0161")
            repo.close()
        }
    }

    @Test
    fun readOnlyDesktopPreservesRestoredSettingsWhenServerIsBlank() = runBlocking {
        EphemeralTestServer.start().use { srv ->
            val restored = Store(
                updatedAt = "2026-12-24T01:00:00Z",
                entries = listOf(Entry("e-local", "2026-12-24", "income", "earnings", 9000L, "Local", updated = "2026-12-24T01:00:00Z")),
                settings = Settings(dailyNetTargetCents = 19500L, fieldUpdated = mapOf("dailyNetTargetCents" to "2026-12-24T01:00:00Z")),
            )
            val desk = BakiRepo(
                initial = ClientConfig(
                    storageEngine = "json",
                    serverUrl = srv.baseUrl,
                    allowWrites = false,
                    pendingPush = false,
                ),
                customStorage = memoryStorage(restored),
            )
            try {
                desk.sync()
                assertEquals(19500L, desk.store.settings.dailyNetTargetCents, "Blank server must not clobber read-only Desktop settings")
            } finally {
                desk.close()
            }
        }
    }
}
