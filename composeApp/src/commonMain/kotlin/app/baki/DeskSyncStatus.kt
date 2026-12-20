package app.baki

enum class DeskSyncKind { SYNCED, SYNCING, PENDING_PUSH, CACHED, ERROR, NOT_SYNCED }

/** One truthful desktop sync state; detailed diagnostics stay in Settings. */
data class DeskSyncState(
    val kind: DeskSyncKind,
    val label: String,
    val detail: String = "",
)

internal fun deskSyncState(
    status: String,
    lastSyncAt: Long?,
    lastError: String?,
    pendingPush: Boolean,
    outboxDepth: Int,
    pausedOnCellular: Boolean,
    hasServer: Boolean,
    writable: Boolean,
): DeskSyncState {
    if (!hasServer) return DeskSyncState(DeskSyncKind.NOT_SYNCED, "Not synced", "No server configured")
    if (status == "syncing") return DeskSyncState(DeskSyncKind.SYNCING, "Syncing…")
    if (pausedOnCellular || status == "offline" || status == "cached") {
        return DeskSyncState(
            DeskSyncKind.CACHED,
            "Cached / offline",
            when {
                pausedOnCellular -> "Paused on mobile data"
                lastError != null -> lastError
                else -> "Showing cached data"
            },
        )
    }
    if (lastError != null) return DeskSyncState(DeskSyncKind.ERROR, "Sync error", lastError)
    if (writable && (pendingPush || outboxDepth > 0)) {
        return DeskSyncState(
            DeskSyncKind.PENDING_PUSH,
            "Pending push",
            if (outboxDepth > 0) "$outboxDepth local operation(s) waiting" else "Local work waiting to upload",
        )
    }
    if (status == "synced") {
        val label = lastSyncAt?.let { "Synced · ${clockOf(it)}" } ?: "Synced"
        return DeskSyncState(DeskSyncKind.SYNCED, label)
    }
    return DeskSyncState(DeskSyncKind.NOT_SYNCED, "Not synced", "Waiting for first sync")
}

internal fun BakiRepo.deskSyncState(): DeskSyncState = deskSyncState(
    status = status,
    lastSyncAt = lastSyncAt,
    lastError = lastError,
    pendingPush = pendingPush,
    outboxDepth = outboxDepth(),
    pausedOnCellular = pausedOnCellular,
    hasServer = config.serverUrl.isNotBlank(),
    writable = config.allowWrites,
)
