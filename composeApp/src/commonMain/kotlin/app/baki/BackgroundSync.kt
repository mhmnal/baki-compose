package app.baki

/**
 * Platform background-sync scheduler.
 * Android uses built-in JobScheduler with NETWORK_TYPE_UNMETERED so queued local edits
 * flush automatically when the phone reconnects to home Wi-Fi (ignoring cellular and
 * Wireless Android Auto P2P links). Desktop is a no-op.
 */
expect object BackgroundSync {
    fun scheduleWifiFlush()
    fun cancelWifiFlush()
}

/**
 * Process-local handle to the live UI [BakiRepo] when the app is in memory.
 * Background jobs reuse the live repo when present so two instances never race on SQLite/outbox.
 */
object ActiveRepoHolder {
    @Volatile
    var current: BakiRepo? = null
        private set

    fun attach(repo: BakiRepo) {
        current = repo
    }

    fun detach(repo: BakiRepo) {
        if (current === repo) current = null
    }
}
