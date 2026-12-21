package app.baki

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Starts opening the encrypted SQLite ledger on [Dispatchers.Default] as soon as
 * `MainActivity.onCreate` attaches `LocalStore` — running in parallel with Compose view inflation
 * instead of waiting for Compose's first frame to launch `LaunchedEffect`.
 */
internal object RepoPreloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var pending: CompletableDeferred<BakiRepo>? = null

    /** Kick off background `BakiRepo` initialization once per launch. Safe to call multiple times. */
    fun warmUp(factory: () -> BakiRepo = { BakiRepo() }) {
        if (pending != null) return
        val deferred = CompletableDeferred<BakiRepo>()
        pending = deferred
        scope.launch {
            try {
                deferred.complete(factory())
            } catch (t: Throwable) {
                pending = null
                deferred.completeExceptionally(t)
            }
        }
    }

    /** Consume the pre-warmed [BakiRepo] if started, or initialize one off the main thread. */
    suspend fun awaitOrCreate(factory: () -> BakiRepo = { BakiRepo() }): BakiRepo {
        val current = pending
        pending = null
        if (current != null) {
            runCatching { return current.await() }
        }
        return factory()
    }

    /** Test seam: clears any unconsumed preloaded repo. */
    fun resetForTest() {
        pending = null
    }
}
