package app.baki

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetSocketAddress
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncHardeningAndRestoreTest {

    @Test
    fun syncJsonEmitsExplicitNullsForClearedNullableFields() {
        val entry = Entry(id = "e-odo", date = "2026-12-21", type = "expense", cat = "fuel", amount = 4500, odo = null, updated = "2026-12-21T10:00:00Z")
        val store = Store(
            updatedAt = "2026-12-21T10:00:00Z",
            entries = listOf(entry),
            settings = Settings(
                dailyFoodCapCents = null,
                nextServiceKm = null,
                coverAnchorMs = null,
                dailyNetTargetCents = null,
                cashAnchoredOn = null,
                reserveBaseOn = null,
            ),
        )
        val wire = BakiSyncJson.encodeToString(Store.serializer(), store)
        assertTrue(wire.contains("\"odo\":null"), "Entry.odo null must be explicit on wire")
        assertTrue(wire.contains("\"dailyFoodCapCents\":null"), "dailyFoodCapCents null must be explicit on wire")
        assertTrue(wire.contains("\"coverAnchorMs\":null"), "coverAnchorMs null must be explicit on wire")
        assertTrue(wire.contains("\"dailyNetTargetCents\":null"), "dailyNetTargetCents null must be explicit on wire")
        assertTrue(wire.contains("\"nextServiceKm\":null"), "nextServiceKm null must be explicit on wire")
        // Older/local decoder still reads it losslessly
        val decoded = BakiJson.decodeFromString(Store.serializer(), wire)
        assertEquals(store, decoded)
    }

    @Test
    fun fieldLevelSettingsMergePreservesConcurrentOfflineEditsAndAllowsClearing() {
        val base = Settings(
            dailyFoodCapCents = 2500,
            coverAnchorMs = 1_797_000_000_000L,
            dailyNetTargetCents = 15_000L,
            deductReservesFromSafeToSpend = false,
        )
        // Phone A clears dailyFoodCapCents and enables Safe-to-Spend reserve deduction at 10:05
        val localSettings = stampChangedSettingsFields(
            prev = base,
            next = base.copy(dailyFoodCapCents = null, deductReservesFromSafeToSpend = true),
            at = "2026-12-21T10:05:00Z",
        )
        // Phone B updates coverAnchorMs and dailyNetTargetCents at 10:06 (still had stale food cap & flag)
        val remoteSettings = stampChangedSettingsFields(
            prev = base,
            next = base.copy(coverAnchorMs = 1_797_500_000_000L, dailyNetTargetCents = 18_000L),
            at = "2026-12-21T10:06:00Z",
        )

        val localStore = Store(updatedAt = "2026-12-21T10:05:00Z", settings = localSettings)
        val remoteStore = Store(updatedAt = "2026-12-21T10:06:00Z", settings = remoteSettings)

        val merged = mergeStores(localStore, remoteStore)
        assertNull(merged.settings.dailyFoodCapCents, "Phone A clearing dailyFoodCapCents must survive")
        assertTrue(merged.settings.deductReservesFromSafeToSpend, "Phone A Safe-to-Spend toggle must survive")
        assertEquals(1_797_500_000_000L, merged.settings.coverAnchorMs, "Phone B coverAnchorMs must survive")
        assertEquals(18_000L, merged.settings.dailyNetTargetCents, "Phone B dailyNetTargetCents must survive")
        assertEquals("2026-12-21T10:05:00Z", merged.settings.fieldUpdated["dailyFoodCapCents"])
        assertEquals("2026-12-21T10:06:00Z", merged.settings.fieldUpdated["coverAnchorMs"])
    }

    @Test
    fun operationLogCoalescesRepeatedStoreSnapshots() {
        val tag = Random.nextLong().toString().takeLast(10)
        val logName = "coalesce-$tag.log"
        val metaName = "coalesce-$tag.meta"
        val log = OperationLog(logName, metaName)
        try {
            // Append 3 entry ops + 5 full-store replace snapshots
            repeat(3) { i ->
                val e = Entry(id = "e-$i", date = "2026-12-21", amount = 1000L + i, updated = "2026-12-21T08:0$i:00Z")
                log.append("entry", e.id, "upsert", BakiJson.encodeToString(Entry.serializer(), e), e.updated)
            }
            var lastSeq = 0L
            repeat(5) { i ->
                val snap = Store(
                    updatedAt = "2026-12-21T09:0$i:00Z",
                    entries = listOf(Entry(id = "snap-$i", date = "2026-12-21", amount = 5000L + i, updated = "2026-12-21T09:0$i:00Z")),
                )
                lastSeq = log.append("store", "store", "replace", BakiJson.encodeToString(Store.serializer(), snap), snap.updatedAt)!!
            }
            val ops = log.readAll()
            val entryOps = ops.filter { it.entity == "entry" }
            val storeOps = ops.filter { it.entity == "store" && it.kind == "replace" }
            assertEquals(3, entryOps.size, "Entry outbox operations must be preserved")
            assertEquals(1, storeOps.size, "Repeated full-store snapshots must coalesce to a single latest record")
            assertEquals(lastSeq, storeOps.single().seq)
            val replayed = applyOperations(Store(), ops)
            assertEquals("snap-4", replayed.entries.single().id)
        } finally {
            LocalStore.deleteBytes(logName)
            LocalStore.deleteBytes(metaName)
        }
    }

    @Test
    fun autoHealRefusesHttpsToHttpDowngrade() = runBlocking {
        var discoveredCalled = false
        val fakeStorage = object : LedgerStorage {
            private var saved = Store()
            override fun loadWithOperations(operationLog: OperationLog): Store = saved
            override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) { saved = store }
            override fun exportJson(): String = BakiJson.encodeToString(Store.serializer(), saved)
            override fun path(): String = "memory"
        }
        val repo = BakiRepo(
            initial = ClientConfig(
                serverUrl = "https://192.168.1.99:8443",
                serverToken = "tok",
                allowWrites = true,
            ),
            customStorage = fakeStorage,
            networkStateProvider = { NetworkState(isLanWifi = true, networkKey = 42L) },
            discoverServer = {
                discoveredCalled = true
                DiscoveredServer(url = "http://192.168.1.32:8787", host = "192.168.1.32", port = 8787, source = "mdns")
            },
            observeWifi = { {} },
            clockMs = { 1_800_000_000_000L },
        )
        try {
            repo.sync(showProgress = false)
            assertTrue(discoveredCalled, "LAN discovery should run on unreachable private HTTPS URL")
            assertEquals(
                "https://192.168.1.99:8443",
                repo.config.serverUrl,
                "Auto-heal must never downgrade an explicit HTTPS serverUrl to plain HTTP",
            )
        } finally {
            repo.close()
        }
    }

    @Test
    fun trackerClientPushSendsExplicitNullsOverWire() = runBlocking {
        var capturedBody = ""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/data") { ex ->
            capturedBody = ex.requestBody.readBytes().decodeToString()
            val body = """{"ok":true,"data":{"v":1,"entries":[]}}""".toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        val client = TrackerClient("http://127.0.0.1:${server.address.port}", token = "secret")
        try {
            val s = Store(
                updatedAt = "2026-12-21T11:00:00Z",
                entries = listOf(Entry(id = "e1", date = "2026-12-21", amount = 1200, odo = null, updated = "2026-12-21T11:00:00Z")),
                settings = Settings(dailyFoodCapCents = null, coverAnchorMs = null),
            )
            client.push(s)
            assertTrue(capturedBody.contains("\"odo\":null"))
            assertTrue(capturedBody.contains("\"dailyFoodCapCents\":null"))
            assertTrue(capturedBody.contains("\"coverAnchorMs\":null"))
        } finally {
            client.close()
            server.stop(0)
        }
    }

    @Test
    fun cleanInstallEncryptedBackupRestoreDrillIsLosslessIntoFreshSqliteDb() {
        val tag = Random.nextLong().toString().takeLast(10)
        val dbName = "clean-install-$tag.db"
        val dbFile = File(System.getProperty("user.home") ?: ".", ".local/share/baki/$dbName")
        dbFile.delete()
        val passphrase = "baki-clean-install-drill-$tag"

        val richStore = Store(
            v = 1,
            updatedAt = "2026-12-21T12:00:00Z",
            entries = listOf(
                Entry(id = "e-fuel", date = "2026-12-20", type = "expense", cat = "fuel", amount = 5500, odo = 84_210, note = "RON95", updated = "2026-12-20T09:00:00Z", loggedAt = "2026-12-20T09:00:00Z"),
                Entry(id = "e-food", date = "2026-12-21", type = "expense", cat = "food", amount = 1250, note = "Lunch", updated = "2026-12-21T05:00:00Z"),
                Entry(id = "e-inc", date = "2026-12-21", type = "income", cat = "grab", amount = 4200, note = "Standalone job", updated = "2026-12-21T06:00:00Z"),
            ),
            shifts = listOf(
                Shift(
                    id = "sh-1",
                    date = "2026-12-20",
                    start = "08:00",
                    hours = 6.5,
                    breakMinutes = 30,
                    km = 142.4,
                    gross = 19_850,
                    incentive = 2_000,
                    extra = 950,
                    reimbursedTolls = true,
                    payouts = listOf(Payout(c = 1850, at = 1_797_700_000_000L)),
                    updated = "2026-12-20T15:00:00Z",
                ),
            ),
            statements = mapOf(
                "2026-12-14" to Statement(
                    weekStart = "2026-12-14",
                    rangeText = "14 Dec - 20 Dec 2026",
                    income = 812.40,
                    deductions = 45.00,
                    weekly = 767.40,
                    transportNet = 700.00,
                    deliveryNet = 67.40,
                    otherPayments = 12.00,
                    incentives = 45.00,
                    tips = 18.50,
                    insuranceCount = 6,
                    consistent = true,
                    importedAt = "2026-12-21T08:00:00Z",
                ),
            ),
            bills = listOf(Bill(id = "bill-phone", name = "Mobile Plan", amount = 6_800, category = "phone", dueDay = 25, updated = "2026-12-01T00:00:00Z")),
            billPayments = listOf(BillPayment(billId = "bill-phone", period = "2026-12", amount = 6_800, entryId = "e-food", paidAt = "2026-12-21", updated = "2026-12-21T05:00:00Z")),
            commitments = listOf(Commitment(id = "com-rt", name = "Road Tax", amount = 9_000, dueDate = "2027-02-01", category = "car", updated = "2026-12-15T00:00:00Z")),
            dayNotes = mapOf("2026-12-20" to DayNote("Heavy rain near KLCC", "2026-12-20T16:00:00Z")),
            weekCloses = mapOf("2026-12-14" to WeekClose("2026-12-14", 76_740, "2026-12-21", "2026-12-21T08:05:00Z")),
            reserveTxns = listOf(ReserveTxn(id = "rtx-1", fund = "fund-tyres", amount = 15_000, date = "2026-12-20", note = "Tyre pot", updated = "2026-12-20T17:00:00Z")),
            odometerReadings = listOf(OdometerReading(id = "odo-1", date = "2026-12-20", km = 84_210, note = "Refuel", updated = "2026-12-20T09:00:00Z")),
            settings = Settings(
                name = "Min",
                dailyFoodCapCents = 2_500,
                dailyNetTargetCents = 16_000L,
                coverAnchorMs = 1_797_750_000_000L,
                deductReservesFromSafeToSpend = true,
                reservedFunds = listOf(
                    ReservedFund(id = "fuel", name = "Fuel", mode = "auto_km", linkedCats = listOf("fuel"), targetCents = 20_000L, updated = "2026-12-20T10:00:00Z"),
                    ReservedFund(id = "fund-tyres", name = "Tyres", mode = "sinking", targetCents = 80_000L, updated = "2026-12-20T10:00:00Z"),
                ),
                fieldUpdated = mapOf("dailyFoodCapCents" to "2026-12-20T10:00:00Z"),
            ),
            tomb = Tomb(ids = listOf("deleted-1"), cats = listOf("old-cat")),
        )
        val route = ShiftRoute(
            shiftId = "sh-1",
            date = "2026-12-20",
            points = listOf(
                RoutePoint(lat = 3.1390, lon = 101.6869, t = 1_797_700_000_000L, speed = 8.5),
                RoutePoint(lat = 3.1578, lon = 101.7117, t = 1_797_700_300_000L, speed = 11.2),
            ),
        )
        val bundle = BakiBackupBundle(
            exportedAt = "2026-12-21T12:00:00Z",
            store = richStore,
            config = ClientConfig(serverUrl = "http://100.76.195.59:8787"),
            routes = listOf(route),
        )
        val bundleJson = BakiJson.encodeToString(BakiBackupBundle.serializer(), bundle)
        val encrypted = encryptBackup(bundleJson, passphrase)
        assertNotNull(encrypted, "Backup must encrypt with passphrase")
        assertTrue(isEncryptedBackup(encrypted))
        assertNull(decryptBackup(encrypted, "wrong-passphrase"), "Wrong passphrase must fail closed")

        // Simulate clean install: decrypt envelope into brand-new empty SQLite DB and verify every table
        val decrypted = decryptBackup(encrypted, passphrase)
        assertNotNull(decrypted)
        val summary = summarizeBackup(decrypted)
        assertNotNull(summary)
        assertEquals(3, summary.entries)
        assertEquals(1, summary.shifts)
        assertEquals(1, summary.statements)
        assertEquals(1, summary.routes)

        val restoredBundle = BakiJson.decodeFromString(BakiBackupBundle.serializer(), decrypted)
        var freshDb: NormalizedSqliteStorage? = null
        try {
            freshDb = NormalizedSqliteStorage(dbName, "fresh-key-$tag")
            freshDb.save(restoredBundle.store, markDirty = false, recordOutbox = false)
            freshDb.close()

            // Re-open the fresh DB cold (as on next app launch)
            freshDb = NormalizedSqliteStorage(dbName, "fresh-key-$tag")
            val reloaded = freshDb.loadWithOperations(OperationLog("clean-empty-$tag.log", "clean-empty-$tag.meta"))
            assertEquals(richStore, reloaded, "Clean-install SQLite restore must match original Store bit-for-bit")
            assertEquals(listOf(route), restoredBundle.routes)
            assertFalse(reloaded.settings.reservedFunds.isEmpty())
        } finally {
            freshDb?.close()
            dbFile.delete()
        }
    }
}
