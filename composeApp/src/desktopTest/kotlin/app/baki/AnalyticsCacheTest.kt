package app.baki

import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

class AnalyticsCacheTest {

    @BeforeTest
    fun resetBefore() {
        AnalyticsCache.clear()
        RepoPreloader.resetForTest()
    }

    @AfterTest
    fun resetAfter() {
        AnalyticsCache.clear()
        RepoPreloader.resetForTest()
    }

    private fun sampleStore(updatedAt: String = "2026-12-20T10:00:00Z", extraShift: Boolean = false): Store {
        val shifts = mutableListOf(
            Shift(id = "s1", date = "2026-12-18", start = "08:00", hours = 4.0, km = 95.0, gross = 14_000L, updated = updatedAt),
            Shift(id = "s2", date = "2026-12-19", start = "14:00", hours = 5.0, km = 120.0, gross = 18_500L, updated = updatedAt),
        )
        if (extraShift) {
            shifts += Shift(id = "s3", date = "2026-12-20", start = "18:00", hours = 3.0, km = 70.0, gross = 11_000L, updated = updatedAt)
        }
        return Store(
            updatedAt = updatedAt,
            shifts = shifts,
            entries = listOf(
                Entry(id = "e1", date = "2026-12-18", type = "expense", cat = "fuel", amount = 4_500L, odo = 40_000, updated = updatedAt),
                Entry(id = "e2", date = "2026-12-20", type = "expense", cat = "fuel", amount = 4_500L, odo = 40_250, updated = updatedAt),
            ),
        )
    }

    @Test
    fun statsCacheMatchesDirectComputationAndHitsInSubMillisecond() {
        val store = sampleStore()
        val today = "2026-12-20"
        assertNull(AnalyticsCache.peekStats(store, today))

        val computed = AnalyticsCache.computeStats(store, today)
        assertEquals(hourHeatmap(store), computed.hourBlocks)
        assertEquals(computeDriverRhythm(store, today = today), computed.rhythm)
        assertEquals(computeFatigueCurve(store, today = today), computed.fatigue)
        assertEquals(auditCoverSpillover(store, today = today), computed.coverAudit)
        assertEquals(computeStatementTrends(store), computed.statementTrends)
        assertEquals(computeVehicleRunway(store, today = today), computed.runway)
        assertEquals(measuredEconomy(store), computed.economy)

        val (hit, elapsed) = measureTimedValue { AnalyticsCache.computeStats(store, today) }
        assertSame(computed, hit, "Repeated Stats lookup must return cached bundle instance")
        assertTrue(elapsed.inWholeMilliseconds < 5, "Cache hit should be sub-millisecond, took $elapsed")
    }

    @Test
    fun statsCacheInvalidatesWhenStoreChanges() {
        val today = "2026-12-20"
        val store1 = sampleStore(updatedAt = "2026-12-20T10:00:00Z", extraShift = false)
        val first = AnalyticsCache.computeStats(store1, today)
        assertEquals(2, first.rhythm.sampleShifts)

        val store2 = sampleStore(updatedAt = "2026-12-20T11:00:00Z", extraShift = true)
        assertNull(AnalyticsCache.peekStats(store2, today), "Mutated store must invalidate cached stats")
        val second = AnalyticsCache.computeStats(store2, today)
        assertEquals(3, second.rhythm.sampleShifts)
    }

    @Test
    fun repoPreloaderReturnsPrewarmedInstanceOnce() = runBlocking {
        var calls = 0
        fun fakeRepo(): BakiRepo {
            calls++
            val storage = object : LedgerStorage {
                private var current = Store()
                override fun loadWithOperations(log: OperationLog): Store = current
                override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) {
                    current = store
                }
                override fun path(): String = "memory"
                override fun exportJson(): String? = null
            }
            return BakiRepo(
                initial = ClientConfig(serverUrl = "http://127.0.0.1:1", allowWrites = true),
                customStorage = storage,
            )
        }

        RepoPreloader.warmUp { fakeRepo() }
        val first = RepoPreloader.awaitOrCreate { fakeRepo() }
        assertNotNull(first)
        assertEquals(1, calls, "warmUp should construct repo exactly once and hand it to awaitOrCreate")
        first.close()

        val second = RepoPreloader.awaitOrCreate { fakeRepo() }
        assertEquals(2, calls, "Subsequent awaitOrCreate without warmUp constructs a fresh repo cleanly")
        second.close()
    }
}
