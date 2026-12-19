package app.baki

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the storage/sync durability invariants that are easy to regress silently. */
class DurabilityTest {

    private fun source(path: String): String {
        var dir = File(System.getProperty("user.dir"))
        while (true) {
            val candidate = File(dir, "src/$path")
            if (candidate.isFile) return candidate.readText()
            dir = dir.parentFile ?: error("cannot locate sources")
        }
    }

    private fun repo() = source("commonMain/kotlin/app/baki/Repo.kt")
    private fun storage() = source("commonMain/kotlin/app/baki/Storage.kt")

    @Test
    fun theOutboxBitIsPersistedInTheDeviceConfig() {
        assertEquals(true, ClientConfig(storageEngine = "json", ).pendingPush)
        val encoded = BakiJson.encodeToString(ClientConfig.serializer(), ClientConfig(storageEngine = "json", pendingPush = false))
        assertTrue(encoded.contains("\"pendingPush\":false"))
        val r = repo()
        assertTrue(r.contains("get() = config.pendingPush"), "pendingPush must read from persisted config")
        assertTrue(r.contains("StoreWrite.onLocalSave = { markDirty() }"), "local saves must mark the outbox")
    }

    @Test
    fun everyPushCarriesEveryTombstone() {
        val r = repo()
        assertTrue(r.contains("(extraIds + store.tomb.ids).distinct()"), "all local tombstones must travel")
        assertEquals(2, Regex("client\\.push\\(").findAll(r).count(), "pushes must go only through syncLocked and pushWithAllTombs")
        assertEquals(1, Regex("client\\.push\\(plan\\.snapshot").findAll(r).count(), "non-sync pushes must snapshot through one helper")
    }

    @Test
    fun backgroundSyncDoesNotFlipTheHeader() {
        val r = repo()
        assertTrue(r.contains("sync(showProgress = false)"), "background syncs must stay quiet")
        assertTrue(r.contains("if (showProgress) status = \"syncing\""), "only manual syncs show syncing")
    }

    @Test
    fun syncNetworkWorkStaysOutsideTheStateLock() {
        val r = repo()
        assertTrue(r.contains("private val syncMutex = Mutex()"), "sync passes need their own mutex")
        assertTrue(r.contains("suspend fun sync(showProgress: Boolean = true) = syncMutex.withLock"), "sync must be serialized separately")
        assertTrue(r.contains("client.push(\n                    pendingPlan.snapshot"), "full push must use a snapshot")
        assertTrue(r.contains("deleted = store.tomb.ids.distinct()"), "deletions must travel with the snapshot")
        assertTrue(r.contains("// Route work is network/file IO; it must not sit under the state lock either."), "route IO must leave the lock")
        assertTrue(r.contains("// A local add during the push keeps its outbox entry"), "concurrent local edits must stay pending")
        assertTrue(!r.contains("private suspend fun pushAll()"), "the old under-lock push path must stay gone")
    }

    @Test
    fun anUnreadableStoreIsQuarantinedAndRecoveredFromBackupOrServer() {
        val s = storage()
        assertTrue(s.contains("quarantine(\"store.json\")"), "damaged store must be kept, not overwritten")
        assertTrue(s.contains("store.json.bak"), "the previous local write must be tried")
        assertTrue(s.contains("StoreHealth.loadError"), "the failure must be surfaced")
        assertTrue(s.contains("store.json\")"), "the store file name must be explicit")
    }

    @Test
    fun localWritesAreDurable() {
        val m = source("desktopMain/kotlin/app/baki/Storage.desktop.kt")
        assertTrue(m.contains("fd.sync()"), "the temp file must be flushed before rename")
        assertTrue(m.contains(".bak"), "a previous local copy must be kept")
        assertTrue(m.contains("looksSealed"), "a corrupt store must not rotate over a good backup")
        assertTrue(m.contains("actual fun quarantine"), "quarantine must be platform-implemented")
    }
}
