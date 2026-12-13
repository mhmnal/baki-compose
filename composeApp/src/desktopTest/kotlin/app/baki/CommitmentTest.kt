package app.baki

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommitmentTest {
    private class MemoryStorage(var value: Store = Store()) : LedgerStorage {
        override fun loadWithOperations(log: OperationLog): Store = value
        override fun save(store: Store, markDirty: Boolean, recordOutbox: Boolean) { value = store }
        override fun path(): String = "memory"
        override fun exportJson(): String? = null
    }

    private val c = Commitment(
        id = "cm1", name = "Pixel 8a", amount = 25_175,
        dueDate = "2027-01-08", updated = "2026-12-13T00:00:00Z",
    )

    @Test
    fun jsonRoundTripKeepsDueDate() {
        val store = Store(commitments = listOf(c))
        val decoded = BakiJson.decodeFromString<Store>(BakiJson.encodeToString(Store.serializer(), store))
        assertEquals(c, decoded.commitments.single())
    }

    @Test
    fun mergeUsesNewestCommitment() {
        val remote = c.copy(amount = 26_000, updated = "2026-12-14T00:00:00Z")
        val merged = mergeStores(Store(commitments = listOf(c)), Store(commitments = listOf(remote)))
        assertEquals(26_000, merged.commitments.single().amount)
    }

    @Test
    fun safeToSpendScopeUsesDueMonth() {
        val jan = c
        val feb = c.copy(id = "cm2", name = "Feb", dueDate = "2027-02-08", updated = "x2")
        val store = Store(commitments = listOf(jan, feb))
        assertEquals(25_175, Commitments.unpaidTotal(store, "2027-01"))
        assertEquals(50_350, Commitments.unpaidTotal(store, "2027-02"))
        assertEquals(0, Commitments.unpaidTotal(store, "2026-12"))
    }

    @Test
    fun unpaidTotalCarriesPriorMonthsForward() {
        val jan = c
        val feb = c.copy(id = "cm2", name = "Feb", dueDate = "2027-02-08", updated = "x2")
        val store = Store(commitments = listOf(jan, feb))
        assertEquals(50_350, Commitments.unpaidTotal(store, "2027-03"))
        assertEquals(25_175, Commitments.unpaidTotal(store, "2027-01"))
    }

    @Test
    fun deletingLinkedExpenseReopensCommitment() = runBlocking {
        val storage = MemoryStorage(Store(commitments = listOf(c)))
        val repo = BakiRepo(
            ClientConfig(storageEngine = "json", serverUrl = "http://127.0.0.1:1", allowWrites = true),
            customStorage = storage,
        )
        assertTrue(repo.payCommitment(c.id, "2026-12-13"))
        val entryId = repo.store.commitments.single().entryId
        assertTrue(repo.deleteEntry(entryId))
        assertTrue(repo.store.commitments.single().paidAt.isBlank())
        assertEquals(25_175, Commitments.unpaidTotal(repo.store, "2027-01"))
    }

    @Test
    fun payingCreatesLinkedExpense() = runBlocking {
        val storage = MemoryStorage(Store(commitments = listOf(c)))
        val repo = BakiRepo(
            ClientConfig(storageEngine = "json", serverUrl = "http://127.0.0.1:1", allowWrites = true),
            customStorage = storage,
        )
        assertTrue(repo.payCommitment(c.id, "2026-12-13"))
        val paid = repo.store.commitments.single()
        assertTrue(paid.paidAt.isNotBlank())
        assertTrue(paid.entryId.isNotBlank())
        assertTrue(repo.store.entries.any { it.id == paid.entryId && it.amount == 25_175L && it.date == "2026-12-13" })
    }
}
