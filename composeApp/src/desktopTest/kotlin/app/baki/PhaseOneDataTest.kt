package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhaseOneDataTest {
    @Test
    fun oldStoresDecodeWithTheNewFieldsAbsent() {
        val raw = """{"v":1,"entries":[],"shifts":[],"settings":{"profit":{}}}"""
        val store = BakiJson.decodeFromString<Store>(raw)
        assertTrue(store.dayNotes.isEmpty())
        assertTrue(store.entries.isEmpty())
    }

    @Test
    fun dayNotesRoundTripAndLegacyReceiptIgnored() {
        val store = Store(
            entries = listOf(Entry(id = "e", date = "2026-11-14", amount = 100)),
            dayNotes = mapOf("2026-11-14" to DayNote("rainy", "2026-11-14T10:00:00Z")),
        )
        val copy = BakiJson.decodeFromString<Store>(BakiJson.encodeToString(Store.serializer(), store))
        assertEquals(100L, copy.entries.single().amount)
        assertEquals("rainy", copy.dayNotes["2026-11-14"]?.text)

        val legacyRaw = """{"v":1,"entries":[{"id":"e","date":"2026-11-14","amount":100,"receipt":"abc"}],"shifts":[],"settings":{"profit":{}}}"""
        val legacyStore = BakiJson.decodeFromString<Store>(legacyRaw)
        assertEquals(100L, legacyStore.entries.single().amount)
    }

    @Test
    fun dayNoteMergeIsLastWriterWins() {
        val first = Store(dayNotes = mapOf("2026-11-14" to DayNote("first", "2026-11-14T10:00:00Z")))
        val second = Store(dayNotes = mapOf("2026-11-14" to DayNote("second", "2026-11-14T11:00:00Z")))
        assertEquals("second", mergeStores(first, second).dayNotes["2026-11-14"]?.text)
        assertEquals("first", mergeStores(second, first).dayNotes["2026-11-14"]?.text)
    }
}
