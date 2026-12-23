package app.baki

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlin.math.abs
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToLong
import kotlin.math.max
import kotlin.random.Random

/** A collision-proof-enough id: timestamp + random suffix. */
fun newId(prefix: String = "c"): String {
    val t = (nowMillis()).toString(36)
    val r = (0 until 6).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")
    return "$prefix-$t$r"
}

/**
 * Two-way sync with the tracker server.
 *
 * Read is safe; writes go through [addExpense] which saves locally first, then pushes the merged
 * store. The server merges by id with tombstones, so the phone and this app can both write.
 */
class BakiRepo(
    initial: ClientConfig = loadConfig(),
    customStorage: LedgerStorage? = null,
    private val networkStateProvider: () -> NetworkState = ::currentNetworkState,
    private val discoverServer: suspend () -> DiscoveredServer? = ::discoverBakiServer,
    private val observeWifi: ((Long) -> Unit) -> () -> Unit = ::observeLanWifiChanges,
    private val clockMs: () -> Long = ::nowMillis,
) {
    private val storage: LedgerStorage = customStorage ?: when (initial.storageEngine) {
        "sqlite" -> NormalizedSqliteStorage()
        else -> JsonLedgerStorage
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val syncMutex = Mutex()
    private var client = TrackerClient(initial.serverUrl, initial.serverToken)
    private var wifiDisposer: (() -> Unit)? = null
    private var lastAutoDiscoverKey: Long? = null
    private var lastAutoDiscoverAt: Long = 0L

    var config by mutableStateOf(initial)
        private set
    private val operationLog = OperationLog()

    var store by mutableStateOf(storage.loadWithOperations(operationLog))
        private set
    private var lastObservedSettings: Settings = store.settings
    var live by mutableStateOf(loadLive())
        private set
    var status by mutableStateOf("local")
        private set
    var lastError by mutableStateOf<String?>(null)
    /** True when configured with a private LAN IP while on mobile data / non-LAN Wi-Fi. */
    var pausedOnCellular by mutableStateOf(false)
        private set
    /** when the last successful pull finished */
    var lastSyncAt by mutableStateOf<Long?>(null)
    /** when the last successful upload finished */
    var lastPushAt by mutableStateOf<Long?>(null)
        private set
    /** records that differed on both sides during the last pull; newest edit wins. */
    var lastMergeConflicts by mutableStateOf(0)
        private set
    /** Latest release APK advertised by the LAN sync server (`/api/latest`), if reachable. */
    var latestLanApk by mutableStateOf<LatestApkInfo?>(null)
        private set
    /** Live server health & device diagnostics (`/api/health`), if reachable. */
    var serverHealth by mutableStateOf<ServerHealth?>(null)
        private set
    private var lastRoutePullMs: Long = 0L
    private val lastRoutePullBySince = HashMap<String, Long>()

    fun close() {
        runCatching { wifiDisposer?.invoke() }
        wifiDisposer = null
        scope.cancel()
        client.close()
        runCatching { (storage as? NormalizedSqliteStorage)?.close() }
    }

    val readOnly: Boolean get() = !config.allowWrites
    val storagePath: String get() = storage.path()

    /** Number of entry operations that have not yet been covered by a successful full push. */
    fun outboxDepth(): Int = operationLog.pendingCount()

    private fun recordEntry(entry: Entry, kind: String): Long? {
        val payload = if (kind == "upsert") BakiJson.encodeToString(Entry.serializer(), entry) else ""
        return operationLog.append("entry", entry.id, kind, payload, entry.updated)
    }

    private fun markEntrySnapshot(seq: Long?) {
        if (seq != null && StoreHealth.saveError == null) operationLog.markSnapshot(seq)
    }

    /** Database I/O must not hold the UI dispatcher; the in-memory Store is already current. */
    private suspend fun persistLocal(
        store: Store = this.store,
        markDirty: Boolean = true,
        recordOutbox: Boolean = markDirty,
    ) = withContext(Dispatchers.Default) {
        val toSave = if (markDirty && store.settings != lastObservedSettings) {
            val stampedSettings = stampChangedSettingsFields(
                lastObservedSettings,
                store.settings,
                store.updatedAt.ifBlank { nowIso() },
            )
            lastObservedSettings = stampedSettings
            if (stampedSettings != store.settings) {
                val updated = store.copy(settings = stampedSettings)
                if (this@BakiRepo.store === store) this@BakiRepo.store = updated
                updated
            } else store
        } else {
            lastObservedSettings = store.settings
            store
        }
        if (markDirty && config.allowWrites && !pendingPush) {
            pendingPush = true
        }
        storage.save(toSave, markDirty = markDirty, recordOutbox = recordOutbox)
    }

    private fun persistConfig(snapshot: ClientConfig = config) {
        scope.launch(Dispatchers.Default) { saveConfig(snapshot) }
    }

    private val bgPushMutex = Mutex()
    private val pendingBgTombs = mutableSetOf<String>()
    private var bgPushJob: Job? = null

    /** Coalesce rapid interactive writes into one background push after a short quiet window. */
    private fun pushInBackground(ids: List<String> = emptyList()) {
        scope.launch(Dispatchers.Default) {
            bgPushMutex.withLock {
                pendingBgTombs.addAll(ids)
                bgPushJob?.cancel()
                bgPushJob = scope.launch(Dispatchers.Default) {
                    delay(250)
                    val batch = bgPushMutex.withLock {
                        val copy = pendingBgTombs.toList()
                        pendingBgTombs.clear()
                        copy
                    }
                    pushWithTombs(batch)
                }
            }
        }
    }

    private fun blocked(): Boolean {
        if (config.allowWrites) return false
        lastError = "Read-only mode: writes are off (More → Allow writes)"
        return true
    }

    fun setAllowWrites(on: Boolean) {
        config = config.copy(allowWrites = on)
        persistConfig(config)
        lastError = null
        PlatformEffects.tapFeedback()
    }

    /** Tolls are a pass-through (Grab reimburses instantly), but the category must exist to log them. */
    fun ensureTollCategory() {
        if (blocked()) return
        val cats = store.settings.cats
        if (cats.catsOut.any { it.id == "toll" }) return
        scope.launch {
            val ok = mutex.withLock {
                if (blocked()) return@withLock false
                val curCats = store.settings.cats
                if (curCats.catsOut.any { it.id == "toll" }) return@withLock false
                store = store.copy(
                    settings = store.settings.copy(
                        cats = curCats.copy(catsOut = curCats.catsOut + Cat("toll", "Toll", "\uD83D\uDEE3")),
                    ),
                    updatedAt = nowIso(),
                )
                persistLocal(store)
                true
            }
            if (ok) runCatching { pushWithTombs(emptyList()) }
        }
    }

    fun start() {
        ensureTollCategory()
        ensureReservedFundsMigrated()
        // Defer route-store pruning past startup frames so post-launch frame bursts settle cleanly to 0.
        scope.launch {
            delay(3_000)
            runCatching {
                RouteStore.prune()
                RouteStore.pruneOrphans(routeKeysInUse())
            }
        }
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
        // the location tracker, widget, and quick tile write live.json outside this process;
        // poll every 4s while a shift is live and back off to 12s while idle to avoid unnecessary wakeups.
        scope.launch {
            while (true) {
                delay(if (live != null) 4_000 else 12_000)
                val disk = loadLive()
                if (disk != live) live = disk
            }
        }
        // Clean up any legacy provisional fee-live-* entries from older versions by tombstoning them.
        if (config.allowWrites) {
            val legacyLiveFees = store.entries.filter { it.id.startsWith("fee-live-") }.map { it.id }
            if (legacyLiveFees.isNotEmpty()) {
                scope.launch {
                    mutex.withLock {
                        if (blocked()) return@withLock
                        val ids = store.entries.filter { it.id.startsWith("fee-live-") }.map { it.id }
                        if (ids.isEmpty()) return@withLock
                        store = store.copy(
                            entries = store.entries.filterNot { it.id.startsWith("fee-live-") },
                            tomb = store.tomb.copy(ids = (store.tomb.ids + ids).distinct()),
                            updatedAt = nowIso(),
                        )
                        persistLocal(store)
                    }
                }
            }
        }
        if (config.serverUrl.isNotBlank()) startSyncLoops()
    }

    private var syncLoopsStarted = false
    private val pushedRouteIds = mutableSetOf<String>()
    private var lastRoutePullAt = 0L

    private fun shouldPauseForCellular(): Boolean {
        val url = config.serverUrl
        if (url.isBlank() || !isPrivateLanUrl(url)) return false
        return !networkStateProvider().isLanWifi
    }

    private fun startSyncLoops() {
        if (syncLoopsStarted) return
        syncLoopsStarted = true
        wifiDisposer = observeWifi { _ ->
            pausedOnCellular = false
            lastAutoDiscoverKey = null
            lastAutoDiscoverAt = 0L
            if (config.serverUrl.isNotBlank()) {
                scope.launch { runCatching { sync(showProgress = false) } }
            }
        }
        scope.launch {
            while (true) {
                if (config.serverUrl.isNotBlank()) {
                    if (shouldPauseForCellular()) {
                        pausedOnCellular = true
                        delay(15_000)
                        continue
                    }
                    pausedOnCellular = false
                    runCatching { sync(showProgress = false) }
                }
                delay(if (status == "offline") 5_000 else 20_000)
            }
        }
        scope.launch {
            while (true) {
                if (config.serverUrl.isNotBlank()) {
                    if (shouldPauseForCellular()) {
                        delay(15_000)
                        continue
                    }
                    runCatching {
                        client.events().collect { sync(showProgress = false) }
                    }
                }
                delay(3_000)          // server restarts / network blips: retry the stream
            }
        }
    }

    private data class PushPlan(
        val snapshot: Store,
        val deleted: List<String>,
        val undelete: List<String>,
        val depth: Int,
        val updatedAt: String,
    )

    private suspend fun pushPendingOutbox() {
        if (!config.allowWrites) return
        val pending = operationLog.pendingOutbox()
        if (pending.isEmpty()) return
        try {
            val accepted = client.pushOps(pending.take(100)).toSet()
            var acked: Long? = null
            for (op in pending.sortedBy { it.seq }) {
                if (op.id !in accepted) break
                acked = op.seq
            }
            if (acked != null) {
                val hadStoreReplace = pending.any { it.seq <= acked && it.entity == "store" }
                operationLog.acknowledgeThrough(acked)
                if (operationLog.pendingCount() == 0 && hadStoreReplace) pendingPush = false
            }
        } catch (_: UnsupportedOperationException) {
            // Old server: fall through to the whole-store push.
        } catch (e: Exception) {
            lastError = e.message
        }
    }

    /**
     * When a saved private LAN IP stops answering on Wi-Fi (e.g. router DHCP moved the laptop),
     * discover the Baki server once per Wi-Fi network handle, verify pull/auth against it,
     * and silently persist the new LAN URL.
     */
    private suspend fun tryAutoHealLanPull(originalError: Exception): Pair<Boolean, Store?> {
        if (originalError is SyncAuthException || originalError is SyncHttpException) return false to null
        if (!isPrivateLanUrl(config.serverUrl)) return false to null
        val net = networkStateProvider()
        if (!net.isLanWifi) return false to null
        val now = clockMs()
        if (lastAutoDiscoverKey == net.networkKey && now - lastAutoDiscoverAt < 5 * 60_000L) {
            return false to null
        }
        lastAutoDiscoverKey = net.networkKey
        lastAutoDiscoverAt = now

        val found = runCatching { discoverServer() }.getOrNull() ?: return false to null
        if (found.url.trimEnd('/') == config.serverUrl.trimEnd('/')) return false to null
        // Never silently downgrade an explicit HTTPS server URL to plain HTTP via LAN discovery.
        val configuredHttps = config.serverUrl.trim().startsWith("https://", ignoreCase = true)
        val discoveredHttp = found.url.trim().startsWith("http://", ignoreCase = true)
        if (configuredHttps && discoveredHttp) return false to null

        val candidate = TrackerClient(found.url, config.serverToken)
        return try {
            val pulled = candidate.pull()
            val oldClient = client
            client = candidate
            oldClient.close()
            config = config.copy(serverUrl = found.url)
            persistConfig(config)
            lastAutoDiscoverKey = null
            lastAutoDiscoverAt = 0L
            true to pulled
        } catch (authErr: SyncAuthException) {
            candidate.close()
            if (config.serverToken.isBlank()) {
                val oldClient = client
                client = TrackerClient(found.url, config.serverToken)
                oldClient.close()
                config = config.copy(serverUrl = found.url)
                persistConfig(config)
            }
            throw authErr
        } catch (_: Exception) {
            candidate.close()
            false to null
        }
    }

    /**
     * Network work never runs under [mutex]. A slow server must not make a local add wait.
     * [syncMutex] only serializes sync passes; local mutations can proceed while a push is in flight.
     */
    suspend fun sync(showProgress: Boolean = true) = syncMutex.withLock {
        // Keystore/file crypto must never run on the UI dispatcher.
        withContext(Dispatchers.Default) { syncLocked(showProgress) }
    }

    private suspend fun syncLocked(showProgress: Boolean) {
        if (shouldPauseForCellular()) {
            pausedOnCellular = true
            status = if (store.entries.isEmpty() && store.shifts.isEmpty()) "offline" else "cached"
            lastError = null
            return
        }
        pausedOnCellular = false
        if (showProgress) status = "syncing"
        // Push the durable operation outbox first. This is outside the state mutex.
        pushPendingOutbox()

        var healed = false
        val remote = try {
            client.pull()
        } catch (e: Exception) {
            try {
                val (didHeal, healedRemote) = tryAutoHealLanPull(e)
                if (didHeal) {
                    healed = true
                    healedRemote
                } else {
                    status = if (store.entries.isEmpty() && store.shifts.isEmpty()) "offline" else "cached"
                    lastError = e.message
                    return
                }
            } catch (authErr: SyncAuthException) {
                status = if (store.entries.isEmpty() && store.shifts.isEmpty()) "offline" else "cached"
                lastError = authErr.message
                return
            }
        }
        // If DHCP auto-heal just swapped to the laptop's new IP, retry any queued ops immediately.
        if (healed) pushPendingOutbox()

        var plan: PushPlan? = null
        mutex.withLock {
            try {
                val hasLocalData = store.updatedAt.isNotBlank() ||
                    store.entries.isNotEmpty() ||
                    store.shifts.isNotEmpty() ||
                    store.statements.isNotEmpty() ||
                    store.bills.isNotEmpty() ||
                    store.commitments.isNotEmpty() ||
                    store.tomb.ids.isNotEmpty() ||
                    operationLog.pendingCount() > 0
                val keepLocalSettings = config.allowWrites && pendingPush && hasLocalData
                if (remote != null) {
                    lastMergeConflicts = mergeReport(store, remote).total
                    val baseMerged = mergeStores(store, remote, keepLocalSettings = keepLocalSettings)
                    // Read-only clients (Desktop) never edit Store.settings locally, so adopt non-empty
                    // remote settings verbatim (self-heals pre-0.160 stale defaults without clobbering on a blank server).
                    val remoteHasData = remote.updatedAt.isNotBlank() ||
                        remote.entries.isNotEmpty() ||
                        remote.shifts.isNotEmpty() ||
                        remote.statements.isNotEmpty() ||
                        remote.bills.isNotEmpty() ||
                        remote.commitments.isNotEmpty() ||
                        remote.settings.fieldUpdated.isNotEmpty()
                    val merged = if (!config.allowWrites && remoteHasData) baseMerged.copy(settings = remote.settings) else baseMerged
                    if (merged != store) {
                        store = merged
                        persistLocal(store, markDirty = false)
                    }
                    if (!config.allowWrites && pendingPush) {
                        pendingPush = false
                    } else if (config.allowWrites && pendingPush && !hasLocalData) {
                        // Brand-new install with no local writes yet: adopt remote settings without pushing defaults back.
                        pendingPush = false
                    }
                }
                if (config.allowWrites && pendingPush && hasLocalData) {
                    val neededDerived = store.entries
                        .filter { it.cat == "grabfee" || it.id.startsWith("statement-auto-") }
                        .map { it.id }
                    val resurrect = (neededDerived.filter { it in store.tomb.ids } + config.pendingUndeleteIds).distinct()
                    plan = PushPlan(
                        snapshot = store,
                        deleted = store.tomb.ids.distinct(),
                        undelete = resurrect,
                        depth = operationLog.pendingCount(),
                        updatedAt = store.updatedAt,
                    )
                }
            } catch (e: Exception) {
                status = if (store.entries.isEmpty() && store.shifts.isEmpty()) "offline" else "cached"
                lastError = e.message
                return@withLock
            }
        }

        var pushError: String? = null
        val pendingPlan = plan
        if (pendingPlan != null) {
            try {
                val saved = client.push(
                    pendingPlan.snapshot,
                    deletedIds = pendingPlan.deleted,
                    undeleteIds = pendingPlan.undelete,
                )
                mutex.withLock {
                    val unchangedSinceSnapshot =
                        store.updatedAt == pendingPlan.updatedAt &&
                            operationLog.pendingCount() == pendingPlan.depth
                    val merged = mergeStores(store, saved, keepLocalSettings = true)
                    if (merged != store) store = merged
                    if (pendingPlan.undelete.isNotEmpty()) {
                        store = store.copy(tomb = store.tomb.copy(ids = store.tomb.ids - pendingPlan.undelete.toSet()))
                        clearUndelete(pendingPlan.undelete)
                    }
                    persistLocal(store, markDirty = false)
                    // A local add during the push keeps its outbox entry; the next pass uploads it.
                    if (unchangedSinceSnapshot) {
                        operationLog.acknowledgeAll()
                        pendingPush = false
                    }
                    lastPushAt = nowMillis()
                }
            } catch (e: Exception) {
                pushError = e.message
            }
        }

        // Route work is network/file IO; it must not sit under the state lock either.
        // Only upload dirty/unpushed traces and throttle background pulls to 5 min.
        runCatching { pushRoutes() }
        val nowMs = nowMillis()
        if (showProgress || nowMs - lastRoutePullAt >= 5 * 60_000L) {
            runCatching {
                pullRoutes(addDays(todayIso(), -45))
                lastRoutePullAt = nowMs
            }
        }

        mutex.withLock {
            if (pushError != null) {
                status = if (store.entries.isEmpty() && store.shifts.isEmpty()) "offline" else "cached"
                lastError = pushError
            } else {
                status = "synced"
                lastError = null
                lastSyncAt = nowMillis()
            }
        }
    }

    /** Statements are keyed by week, so re-importing a corrected statement replaces it while keeping app-entered fields. */
    suspend fun saveStatement(statement: Statement): Boolean {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            val existing = store.statements[statement.weekStart]
            val mergedStatement = if (existing != null) {
                statement.copy(
                    netGsf = if (statement.netGsf > 0.0) statement.netGsf else existing.netGsf,
                    netGsfRate = if (statement.netGsfRate > 0.0) statement.netGsfRate else existing.netGsfRate,
                    deliveryIncentive = if (statement.deliveryIncentive > 0.0) statement.deliveryIncentive else existing.deliveryIncentive,
                )
            } else statement
            val prevTomb = store.tomb.ids
            store = postStatementIncome(
                store.copy(
                    statements = store.statements + (mergedStatement.weekStart to mergedStatement),
                    updatedAt = nowIso(),
                ),
                mergedStatement,
            )
            val revived = prevTomb - store.tomb.ids.toSet()
            if (revived.isNotEmpty()) queueUndelete(revived)
            persistLocal(store)
            true
        }
        if (shouldPush) runCatching { pushWithTombs(emptyList()) }
        return shouldPush
    }

    /** Adds a bill, or updates one by id. Amounts are cents; an empty id means "new". */
    suspend fun saveBill(bill: Bill): Boolean = mutex.withLock {
        if (config.allowWrites.not()) return false
        val id = bill.id.ifBlank { newId("bill") }
        val clean = bill.copy(
            id = id,
            name = bill.name.trim().take(60),
            amount = bill.amount.coerceAtLeast(0),
            category = bill.category.ifBlank { "other" },
            anchorMonth = bill.anchorMonth?.takeIf { it in 1..12 },
            dueDay = bill.dueDay?.takeIf { it in 1..31 },
            updated = nowIso(),
            active = true,
        )
        if (clean.name.isBlank()) return false
        store = store.copy(
            bills = store.bills.filterNot { it.id == id } + clean,
            updatedAt = nowIso(),
        )
        persistLocal(store)
        pushInBackground()
        true
    }

    /** Soft-deletes: the server keeps the record (with the flag) so the removal syncs. */
    suspend fun deleteBill(id: String): Boolean = mutex.withLock {
        if (config.allowWrites.not()) return false
        val existing = store.bills.firstOrNull { it.id == id } ?: return false
        val stamp = nowIso()
        // A soft-deleted bill keeps its payment history. Active links are unlinked, but their
        // expenses stay in the ledger — deleting a commitment must not delete spent money.
        store = store.copy(
            bills = store.bills.map { if (it.id == id) existing.copy(active = false, updated = stamp) else it },
            billPayments = store.billPayments.map {
                if (it.billId == id && it.active) it.copy(active = false, updated = stamp) else it
            },
            updatedAt = stamp,
        )
        persistLocal(store)
        pushInBackground()
        true
    }

    /**
     * Removes the link between a bill period and its expense. The money stays in the ledger; only the
     * "covered" claim goes away, and the change syncs because the row is flagged inactive.
     */
    suspend fun unlinkBillPayment(billId: String, period: String): Boolean = mutex.withLock {
        if (config.allowWrites.not()) return false
        val link = store.billPayments.firstOrNull { it.active && it.billId == billId && it.period == period }
            ?: return false
        store = store.copy(
            billPayments = store.billPayments.map {
                if (it.billId == billId && it.period == period) it.copy(active = false, updated = nowIso()) else it
            },
            updatedAt = nowIso(),
        )
        persistLocal(store)
        pushInBackground()
        true
    }

    suspend fun addCommitment(
        name: String,
        amountCents: Long,
        dueDate: String,
        category: String = "other",
        note: String = "",
    ): Boolean {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || amountCents <= 0L || !isValidIsoDate(dueDate)) return false
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val now = nowIso()
            val c = Commitment(
                id = newId("cm"),
                name = cleanName,
                amount = amountCents,
                dueDate = dueDate,
                category = category,
                note = note.trim(),
                updated = now,
            )
            store = store.copy(commitments = store.commitments + c, updatedAt = now)
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Undo a commitment payment and remove the expense it created. */
    suspend fun unpayCommitment(id: String): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val c = store.commitments.firstOrNull { it.id == id } ?: return@withLock false
            val entryId = c.entryId
            if (entryId.isBlank()) return@withLock false
            val stamp = nowIso()
            store = store.copy(
                entries = store.entries.filterNot { it.id == entryId },
                commitments = store.commitments.map {
                    if (it.id == id) it.copy(paidAt = "", entryId = "", updated = stamp) else it
                },
                tomb = Tomb(ids = (store.tomb.ids + entryId).distinct(), cats = store.tomb.cats),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    suspend fun deleteCommitment(id: String): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val existing = store.commitments.firstOrNull { it.id == id } ?: return@withLock false
            val now = nowIso()
            store = store.copy(
                commitments = store.commitments.map { if (it.id == id) existing.copy(active = false, updated = now) else it },
                updatedAt = now,
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Pays a one-off commitment by creating the matching ordinary expense. */
    suspend fun payCommitment(id: String, date: String = todayIso()): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val c = store.commitments.firstOrNull { it.id == id && it.active && !Commitments.isPaid(store, it) }
                ?: return@withLock false
            val now = nowIso()
            val entry = Entry(
                id = newId("e"), date = date, type = "expense", cat = c.category,
                amount = c.amount, note = c.note.ifBlank { c.name },
                updated = now, loggedAt = now,
            )
            store = store.copy(
                entries = store.entries + entry,
                commitments = store.commitments.map {
                    if (it.id == id) it.copy(paidAt = now, entryId = entry.id, updated = now) else it
                },
                updatedAt = now,
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Pays one bill for a period: an expense entry dated today plus the link that marks it covered. */
    suspend fun payBill(
        billId: String,
        period: String,
        date: String = todayIso(),
        note: String = "",
        amountCents: Long? = null,
    ): Boolean {
        val ok = mutex.withLock { payBillLocked(billId, period, date, note, amountCents) }
        if (ok) {
            ActionFeedback.show("Bill marked paid")
            pushInBackground()
        }
        return ok
    }

    /** Undo a bill payment. Auto-created expenses are removed; manually linked ones stay. */
    /** Close a Monday–Sunday week with the payout actually received. Never locks shifts. */
    suspend fun closeWeek(weekStart: String, receivedCents: Long): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            if (!isValidIsoDate(weekStart) || weekStartOf(weekStart) != weekStart) return@withLock false
            val stamp = nowIso()
            val close = WeekClose(
                weekStart = weekStart,
                receivedCents = receivedCents.coerceAtLeast(0),
                closedAt = stamp,
                updated = stamp,
            )
            store = store.copy(weekCloses = store.weekCloses + (weekStart to close), updatedAt = stamp)
            persistLocal(store)
            // The close is the natural recovery checkpoint; verify a local encrypted copy before upload.
            withContext(Dispatchers.Default) { RecoverySnapshot.save(store) }
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /**
     * Allocate a statement payout across the week's unpaid shift gaps. The payouts are labelled
     * as statement-funded, never as observed cash.
     */
    suspend fun allocateStatementPayout(weekStart: String, amountCents: Long): Int = mutex.withLock {
        if (blocked()) return@withLock 0
        if (amountCents <= 0L) return@withLock 0
        val before = store.shifts
        val after = allocateStatementPayouts(before, weekStart, amountCents)
        val added = after.zip(before).count { (a, b) -> a.payouts.size != b.payouts.size }
        if (added == 0) return@withLock 0
        store = store.copy(shifts = after, updatedAt = nowIso())
        persistLocal(store)
        added
    }

    /** Write a verified local recovery copy now. Never overwrite recovery mode with stale JSON. */
    suspend fun saveRecoverySnapshot(): Boolean = withContext(Dispatchers.Default) {
        if (StoreHealth.recoveryWarning != null) return@withContext false
        RecoverySnapshot.save(store)
    }

    /** First launch after an upgrade should not wait for Sunday to have a recovery copy. */
    suspend fun ensureRecoverySnapshot(): Boolean = withContext(Dispatchers.Default) {
        if (StoreHealth.recoveryWarning != null) return@withContext false
        if (RecoverySnapshot.load() != null) return@withContext false
        RecoverySnapshot.save(store)
    }

    /** Update the new weekly GSF/breakdown metadata without changing the PDF payout. */
    suspend fun updateStatementBreakdown(
        weekStart: String,
        incentivesCents: Long,
        tipsCents: Long,
        netGsfCents: Long,
        netGsfRate: Double,
        deliveryIncentiveCents: Long,
        otherPaymentsCents: Long? = null,
    ): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val st = store.statements[weekStart] ?: return@withLock false
            val updated = st.copy(
                incentives = incentivesCents / 100.0,
                tips = tipsCents / 100.0,
                netGsf = netGsfCents / 100.0,
                netGsfRate = netGsfRate.coerceIn(0.0, 100.0),
                deliveryIncentive = deliveryIncentiveCents / 100.0,
                otherPayments = otherPaymentsCents?.let { it / 100.0 } ?: st.otherPayments,
                importedAt = nowIso(),
            )
            val prevTomb = store.tomb.ids
            store = postStatementIncome(
                store.copy(statements = store.statements + (weekStart to updated), updatedAt = nowIso()),
                updated,
            )
            val revived = prevTomb - store.tomb.ids.toSet()
            if (revived.isNotEmpty()) queueUndelete(revived)
            persistLocal(store)
            true
        }
        if (ok) runCatching { pushWithTombs(emptyList()) }
        return ok
    }

    /** Post incentives/tips for every imported statement. Idempotent; safe on every launch. */
    suspend fun postAllStatementIncome(): Boolean = mutex.withLock {
        if (blocked()) return@withLock false
        var next = store
        for (st in store.statements.values) next = postStatementIncome(next, st)
        if (next.entries == store.entries) return@withLock false
        store = next.copy(updatedAt = nowIso())
        persistLocal(store)
        pushInBackground()
        true
    }

    /** Reopen a closed week; the entered amount is retained for the next close. */
    suspend fun reopenWeek(weekStart: String): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val existing = store.weekCloses[weekStart] ?: return@withLock false
            val stamp = nowIso()
            store = store.copy(
                weekCloses = store.weekCloses + (weekStart to existing.copy(closedAt = "", updated = stamp)),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    suspend fun undoBillPayment(billId: String, period: String, removeEntry: Boolean): Boolean {
        val tombIds = mutex.withLock {
            if (config.allowWrites.not()) return@withLock null
            val link = store.billPayments.firstOrNull { it.active && it.billId == billId && it.period == period }
                ?: return@withLock null
            val entryId = link.entryId
            val nextEntries = if (removeEntry) store.entries.filterNot { it.id == entryId } else store.entries
            val nextTomb = if (removeEntry) store.tomb.copy(ids = (store.tomb.ids + entryId).distinct()) else store.tomb
            store = store.copy(
                entries = nextEntries,
                billPayments = store.billPayments.map {
                    if (it.billId == billId && it.period == period) it.copy(active = false, updated = nowIso()) else it
                },
                tomb = nextTomb,
                updatedAt = nowIso(),
            )
            persistLocal(store)
            if (removeEntry) listOf(entryId) else emptyList()
        } ?: return false
        pushWithTombs(tombIds)
        return true
    }

    private suspend fun payBillLocked(
        billId: String,
        period: String,
        date: String,
        note: String,
        amountCents: Long? = null,
    ): Boolean {
        if (config.allowWrites.not()) return false
        val bill = store.bills.firstOrNull { it.id == billId } ?: return false
        // Only an ACTIVE link blocks a new payment. An unlinked/undone row stays in the store
        // as a sync tombstone; it must not make the bill permanently unpayable.
        if (store.billPayments.any { it.active && it.billId == billId && it.period == period }) return false
        val actualAmount = amountCents?.takeIf { it > 0L } ?: bill.amount
        val now = nowIso()
        val entry = Entry(
            id = newId("e"), date = date, type = "expense", cat = bill.category,
            amount = actualAmount, note = note.ifBlank { "${bill.name} · $period" },
            updated = now, loggedAt = now,
        )
        val payment = BillPayment(billId, period, actualAmount, entry.id, date, now)
        val existing = store.billPayments.any { it.billId == billId && it.period == period }
        store = store.copy(
            entries = store.entries + entry,
            billPayments = if (existing) {
                store.billPayments.map { if (it.billId == billId && it.period == period) payment else it }
            } else store.billPayments + payment,
            updatedAt = now,
        )
        persistLocal(store)
        return true
    }

    /**
     * Marks a period covered using an expense that already exists (the rent you logged by hand, the
     * phone bill you entered as "Phone"). No new money is recorded.
     */
    suspend fun linkBillPayment(billId: String, period: String, entryId: String): Boolean {
        val ok = mutex.withLock {
            if (config.allowWrites.not()) return@withLock false
            val bill = store.bills.firstOrNull { it.id == billId } ?: return@withLock false
            if (store.billPayments.any { it.active && it.billId == billId && it.period == period }) return@withLock false
            val entry = store.entries.firstOrNull { it.id == entryId && it.type != "income" } ?: return@withLock false
            val now = nowIso()
            val link = BillPayment(billId, period, entry.amount, entry.id, entry.date, now)
            val existing = store.billPayments.any { it.billId == billId && it.period == period }
            store = store.copy(
                billPayments = if (existing) {
                    store.billPayments.map { if (it.billId == billId && it.period == period) link else it }
                } else store.billPayments + link,
                updatedAt = now,
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show("Bill linked")
            pushInBackground()
        }
        return ok
    }

    /** Settles every committed bill still open for [monthLabel]. Returns how many were paid. */
    suspend fun settleBills(monthLabel: String, date: String = todayIso()): Int {
        val n = mutex.withLock {
            if (config.allowWrites.not()) return@withLock 0
            val open = Bills.unpaid(store, monthLabel)
            var count = 0
            open.forEach { bill ->
                if (payBillLocked(bill.id, Bills.periodOf(bill, monthLabel), date, "")) count++
            }
            count
        }
        if (n > 0) runCatching { pushWithTombs(emptyList()) }
        return n
    }

    suspend fun addExpense(amountCents: Long, cat: String, note: String, date: String, odo: Int? = null) =
        addEntry("expense", amountCents, cat, note, date, odo)

    /** Returns the new entry's id so a quick-add can offer undo. */
    suspend fun addEntry(
        type: String, amountCents: Long, cat: String, note: String, date: String, odo: Int? = null,
    ): String? {
        val id = mutex.withLock {
            if (blocked()) return@withLock null
            if (amountCents <= 0L) return@withLock null
            if (!isValidIsoDate(date)) return@withLock null
            // Grab insurance is derived from the shift timeline. A manual duplicate would double the fee.
            if (isDerivedCategory(cat)) return@withLock null
            val stamp = nowIso()
            val entry = Entry(
                id = newId(), date = date, type = type, cat = cat, amount = amountCents,
                note = note, updated = stamp, loggedAt = stamp, odo = odo,
            )
            store = store.copy(entries = store.entries + entry, updatedAt = stamp)
            val opSeq = recordEntry(entry, "upsert")
            persistLocal(store, recordOutbox = false)  // entry op was appended above
            markEntrySnapshot(opSeq)
            entry.id
        }
        // The durable outbox owns the upload. Do not make the user wait for a network round-trip.
        return id
    }

    /** Every route key that must survive a sweep: stored shifts plus the one being recorded. */
    private fun routeKeysInUse(): Set<String> =
        store.shifts.mapTo(mutableSetOf()) { it.id } + listOfNotNull(live?.id)

    /** Log a past shift. The cover fee is derived from the 24h rule, never typed. */
    suspend fun addShift(
        date: String, start: String, hours: Double, km: Double,
        grossCents: Long, extraCents: Long = 0, note: String = "",
        odoStart: Double? = null, odoEnd: Double? = null,
        reimbursedTolls: Boolean = false,
        incentiveCents: Long = 0L, breakMinutes: Int = 0,
    ) {
        mutex.withLock {
        if (blocked()) return@withLock
        if (!isValidIsoDate(date) || !isValidClock(start)) return@withLock
        val charge = draftCoverCharge(store, date, start)
        val shift = Shift(
            id = newId("s"), date = date, start = start, hours = hours, km = km,
            gross = grossCents, extra = extraCents, incentive = incentiveCents,
            breakMinutes = breakMinutes, reimbursedTolls = reimbursedTolls,
            grabFee = charge, note = note, odoStart = odoStart, odoEnd = odoEnd, updated = nowIso(),
        )
        // recompute over the whole timeline so earlier shifts stay correct
        val withShift = store.copy(shifts = store.shifts + shift, updatedAt = nowIso())
        store = recomputeCover(withShift).first
        persistLocal(store)
    }
    // Local write is committed; never hold the state lock waiting for the server.
    scope.launch { runCatching { sync(showProgress = false) } }
    }

    fun startLive() {
        if (live != null) return
        live = LiveShift(id = newId("r"), start = nowMillis())
        saveLive(live)
        PlatformEffects.successFeedback()
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    /** Immediately reloads live.json after an out-of-UI mutation (notification inline fare / widget). */
    fun refreshLiveFromDisk() {
        val disk = loadLive()
        if (disk != live) live = disk
    }

    /**
     * Back-dates or adjusts the start timestamp of an in-progress live shift (e.g. driver went online
     * in Grab before opening Baki). Optionally anchors the 24h Grab Cover clock to the same moment.
     */
    suspend fun adjustLiveStart(
        newStartMs: Long,
        syncCoverAnchor: Boolean = false,
        now: Long = clockMs(),
    ): Boolean {
        val current = live ?: return false
        val earliest = now - 16L * 3_600_000L
        val clamped = newStartMs.coerceIn(earliest, now)
        val adjustedPauses = current.pauses.mapNotNull { p ->
            val from = max(p.from, clamped)
            val to = p.to
            if (to != null && to <= from) null else p.copy(from = from)
        }
        val updated = current.copy(start = clamped, pauses = adjustedPauses)
        live = updated
        saveLive(updated)
        PlatformEffects.liveChanged(updated.start, liveTotalCents(updated))
        PlatformEffects.dataChanged()
        if (syncCoverAnchor) {
            setCoverAnchor(clamped)
        }
        return true
    }

    private var lastCoverCheck = 0L

    /**
     * Provisional cover fee while a shift is running: derived purely in memory and never persisted
     * into [store.entries] or pushed to the server (preventing resurrection / double-charge after
     * the finished shift writes its authoritative `fee-<shiftId>` entry).
     */
    fun liveCoverFeeCents(now: Long = nowMillis()): Long {
        val current = live ?: return 0L
        val fee = (store.settings.profit.grabInsurance * 100).roundToLong()
        if (fee <= 0L) return 0L
        return liveRenewedWindows(store, current.start, now) * fee
    }

    @Suppress("UNUSED_PARAMETER")
    fun ensureLiveCover(now: Long = nowMillis()) {
        // Intentionally no-op: live cover is derived via liveCoverFeeCents() so we never perform
        // unlocked SQLite writes on Main or leak provisional fee-live-* rows to the sync server.
    }

    /** Tombstone any legacy provisional live fee if one ever existed from an older app version. */
    private fun clearLiveCover(id: String) {
        val entryId = "fee-live-$id"
        if (store.entries.none { it.id == entryId }) return
        store = store.copy(
            entries = store.entries.filterNot { it.id == entryId },
            tomb = store.tomb.copy(ids = (store.tomb.ids + entryId).distinct()),
            updatedAt = nowIso(),
        )
    }

    fun pauseLive() {
        val current = live ?: return
        if (isPaused(current)) return
        live = current.copy(pauses = current.pauses + LivePause(from = nowMillis()))
        saveLive(live)
        PlatformEffects.tapFeedback()
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    fun resumeLive() {
        val current = live ?: return
        if (!isPaused(current)) return
        val now = nowMillis()
        live = current.copy(
            pauses = current.pauses.mapIndexed { i, p ->
                if (i == current.pauses.lastIndex && p.to == null) p.copy(to = now) else p
            },
        )
        saveLive(live)
        PlatformEffects.tapFeedback()
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    /** Correct a payout that was entered wrong, before the shift ends. */
    suspend fun updatePayout(index: Int, cents: Long) = mutex.withLock {
        val current = live ?: return@withLock
        if (index !in current.payouts.indices || cents <= 0) return@withLock
        val list = current.payouts.toMutableList()
        list[index] = list[index].copy(c = cents)
        live = current.copy(payouts = list)
        saveLive(live)
        PlatformEffects.haptic(Haptic.Confirm)
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    /** Remove a payout; returns it so the caller can offer undo. */
    suspend fun removePayout(index: Int): Payout? = mutex.withLock {
        val current = live ?: return@withLock null
        if (index !in current.payouts.indices) return@withLock null
        val list = current.payouts.toMutableList()
        val removed = list.removeAt(index)
        live = current.copy(payouts = list)
        saveLive(live)
        PlatformEffects.haptic(Haptic.Warn)
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
        removed
    }

    /** Put a removed payout back where it was (undo). */
    suspend fun insertPayout(index: Int, payout: Payout) = mutex.withLock {
        val current = live ?: return@withLock
        val list = current.payouts.toMutableList()
        list.add(index.coerceIn(0, list.size), payout)
        live = current.copy(payouts = list)
        saveLive(live)
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    // ---- payouts on a shift that has already ended -------------------------
    // The breakdown is synced, so a correction here reaches the other device too.
    // Gross is the recorded/expected earning. Payouts are cash received; editing them must not
    // rewrite the recorded amount or the outstanding balance would always collapse to zero.

    suspend fun updateShiftPayout(shiftId: String, index: Int, cents: Long) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val shift = store.shifts.firstOrNull { it.id == shiftId } ?: return@withLock false
            if (index !in shift.payouts.indices || cents <= 0) return@withLock false
            val list = shift.payouts.toMutableList()
            list[index] = list[index].copy(c = cents)
            storeShiftPayoutsLocked(shift, list)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    suspend fun removeShiftPayout(shiftId: String, index: Int): Payout? {
        val removed = mutex.withLock {
            if (blocked()) return@withLock null
            val shift = store.shifts.firstOrNull { it.id == shiftId } ?: return@withLock null
            if (index !in shift.payouts.indices) return@withLock null
            val list = shift.payouts.toMutableList()
            val out = list.removeAt(index)
            storeShiftPayoutsLocked(shift, list)
            out
        }
        if (removed != null) pushWithTombs(emptyList())
        return removed
    }

    suspend fun insertShiftPayout(shiftId: String, index: Int, payout: Payout) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val shift = store.shifts.firstOrNull { it.id == shiftId } ?: return@withLock false
            val list = shift.payouts.toMutableList()
            list.add(index.coerceIn(0, list.size), payout)
            storeShiftPayoutsLocked(shift, list)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    suspend fun addShiftPayout(shiftId: String, cents: Long) {
        val ok = mutex.withLock {
            if (blocked() || cents <= 0) return@withLock false
            val shift = store.shifts.firstOrNull { it.id == shiftId } ?: return@withLock false
            // a payout discovered after the fact is stamped with the shift's own start, not "now",
            // so the week review is not told you were idle at 3am
            val at = shiftStartMs(shift)
            storeShiftPayoutsLocked(shift, shift.payouts + Payout(c = cents, at = at))
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    private suspend fun storeShiftPayoutsLocked(shift: Shift, payouts: List<Payout>) {
        val edited = shift.copy(payouts = payouts, updated = nowIso())
        store = recomputeCover(
            store.copy(shifts = store.shifts.map { if (it.id == shift.id) edited else it }, updatedAt = nowIso()),
        ).first
        persistLocal(store)
    }

    fun addPayout(cents: Long) {
        // a payout while paused is fine; it does not resume the break
        val current = live ?: return
        if (cents <= 0) return
        live = current.copy(payouts = current.payouts + Payout(cents, nowMillis()))
        saveLive(live)
        PlatformEffects.tapFeedback()
        live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
    }

    /** Records a Grab pass-through toll during a live shift without penalizing net profit. */
    fun addLivePassThroughToll(cents: Long) {
        if (cents <= 0L) return
        val current = live ?: return
        val next = current.copy(tollPassThroughCents = current.tollPassThroughCents + cents)
        live = next
        saveLive(next)
        PlatformEffects.haptic(Haptic.Confirm)
        ActionFeedback.show("Added RM ${rm(cents)} Grab toll (pass-through)")
    }

    /** Ends the live shift and writes it as an ordinary shift, cover fee derived by the rule. */
    suspend fun endLive(
        now: Long = nowMillis(),
        overrideGrossCents: Long? = null,
        incentiveCents: Long = 0L,
        extraCents: Long = 0L,
        reimbursedTolls: Boolean = false,
        note: String = "",
        odoEnd: Double? = null,
        overrideBreakMinutes: Int? = null,
        markSettled: Boolean = false,
    ): Shift? {
        val finishedShift: Shift? = mutex.withLock {
            if (blocked()) return@withLock null
            val current = live ?: return@withLock null
            val effectiveEnd = now.coerceAtLeast(current.start + 60_000L)
            val total = overrideGrossCents ?: liveTotalCents(current)
            val date = startDate(current.start)
            val start = startClock(current.start)
            val autoBreakMin = ((pausedMs(current, effectiveEnd) + 30_000L) / 60_000L).toInt().coerceIn(0, 24 * 60)
            val breakMinutes = (overrideBreakMinutes ?: autoBreakMin).coerceIn(0, 24 * 60)
            val elapsedMs = (effectiveEnd - current.start).coerceAtLeast(0L)
            val workedMs = (elapsedMs - breakMinutes * 60_000L).coerceAtLeast(3 * 60_000L)
            // breaks do not count as working time, but they do extend the wall-clock cover window
            val hours = max(0.05, workedMs / 3_600_000.0)
            val measuredKm = current.km * store.settings.gpsCorrection

            if (total <= 0) {                     // nothing earned: nothing to write
                live = null
                saveLive(null)
                clearLiveCover(current.id)
                persistLocal(store)
                PlatformEffects.liveChanged(null, 0)
                PlatformEffects.haptic(Haptic.Confirm)
                return@withLock null
            }

            val charge = draftCoverCharge(store, date, start, hours, breakMinutes)
            val shiftId = newId("s")
            val routeKey = current.id.ifBlank { shiftId }
            runCatching { Calibration.rememberRaw(shiftId, current.km) }
            val pending = drainRouteBuffer()
            if (pending.isNotEmpty()) RouteStore.append(routeKey, date, pending)
            val loggedPaid = liveTotalCents(current)
            val expectedTotal = total + incentiveCents
            val finalPayouts = if (markSettled && expectedTotal > loggedPaid) {
                current.payouts + Payout(c = expectedTotal - loggedPaid, at = effectiveEnd)
            } else {
                current.payouts
            }
            val shift = Shift(
                id = shiftId, date = date, start = start, hours = hours, breakMinutes = breakMinutes,
                km = if (measuredKm >= 0.3) measuredKm else 0.0,
                gross = total, extra = extraCents, incentive = incentiveCents,
                reimbursedTolls = reimbursedTolls, note = note.trim(),
                odoEnd = odoEnd?.takeIf { it > 0.0 },
                grabFee = charge, updated = nowIso(),
                payouts = finalPayouts,
            )
            store = recomputeCover(store.copy(shifts = store.shifts + shift, updatedAt = nowIso())).first
            clearLiveCover(current.id)
            persistLocal(store)
            runCatching {
                RouteStore.rename(routeKey, shiftId)
                RouteStore.finalize(shiftId)
                RouteStore.pruneOrphans(routeKeysInUse())
            }
            pushedRouteIds.remove(shiftId)
            live = null
            saveLive(null)
            PlatformEffects.liveChanged(null, 0)
            PlatformEffects.haptic(Haptic.Confirm)
            store.shifts.firstOrNull { it.id == shiftId } ?: shift
        }
        if (finishedShift != null) {
            pushWithTombs(emptyList())
            runCatching { pushRoutes() }
        }
        return finishedShift
    }

    fun discardLive() {
        val id = live?.id
        live = null
        saveLive(null)
        PlatformEffects.liveChanged(null, 0)
        if (id != null) {
            scope.launch {
                mutex.withLock {
                    clearLiveCover(id)
                    storage.save(store)
                }
            }
        }
    }

    /** Edit an existing entry in place; a newer `updated` wins the merge. */
    suspend fun updateEntry(
        entry: Entry, type: String, amountCents: Long, cat: String, note: String, date: String,
        odo: Int? = null, clearOdo: Boolean = false,
    ) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            if (!isValidIsoDate(date)) return@withLock false
            val edited = entry.copy(
                type = type, amount = amountCents, cat = cat, note = note, date = date,
                odo = if (clearOdo) null else (odo ?: entry.odo),
                updated = nowIso(),
            )
            if (store.entries.none { it.id == entry.id }) return@withLock false
            val opStamp = nowIso()
            store = store.copy(
                entries = store.entries.map { if (it.id == entry.id) edited else it },
                updatedAt = opStamp,
            )
            val opSeq = recordEntry(edited, "upsert")
            persistLocal(store, recordOutbox = false)
            markEntrySnapshot(opSeq)
            PlatformEffects.haptic(Haptic.Confirm)
            true
        }
        if (shouldPush) pushInBackground()
    }

    /** Restore a deleted entry with its exact original fields (including odo and linked BillPayment/Commitment). */
    suspend fun restoreEntry(
        entry: Entry,
        linkedPayment: BillPayment? = null,
        linkedCommitment: Commitment? = null,
    ) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            val stamp = nowIso()
            val revived = entry.copy(updated = stamp)
            val nextPayments = if (linkedPayment != null) {
                store.billPayments.map {
                    if (it.billId == linkedPayment.billId && it.period == linkedPayment.period) {
                        linkedPayment.copy(active = true, updated = stamp)
                    } else it
                }
            } else store.billPayments
            val nextCommitments = if (linkedCommitment != null) {
                store.commitments.map {
                    if (it.id == linkedCommitment.id) {
                        it.copy(paidAt = linkedCommitment.paidAt, entryId = revived.id, updated = stamp)
                    } else it
                }
            } else store.commitments
            val linkedChanged = nextPayments != store.billPayments || nextCommitments != store.commitments
            store = store.copy(
                entries = store.entries.filterNot { it.id == revived.id } + revived,
                billPayments = nextPayments,
                commitments = nextCommitments,
                tomb = store.tomb.copy(ids = store.tomb.ids - revived.id),
                updatedAt = stamp,
            )
            queueUndelete(listOf(revived.id))
            val opSeq = recordEntry(revived, "upsert")
            persistLocal(store, recordOutbox = linkedChanged)
            markEntrySnapshot(opSeq)
            PlatformEffects.haptic(Haptic.Confirm)
            true
        }
        if (shouldPush) pushInBackground()
    }

    /** Restore a deleted shift with all original fields (payouts, breaks, incentives, tolls, route). */
    suspend fun restoreShift(shift: Shift, route: ShiftRoute? = null) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            val stamp = nowIso()
            val revived = shift.copy(updated = stamp)
            val feeId = "fee-${revived.id}"
            val next = store.copy(
                shifts = store.shifts.filterNot { it.id == revived.id } + revived,
                tomb = store.tomb.copy(ids = store.tomb.ids - setOf(revived.id, feeId)),
                updatedAt = stamp,
            )
            store = recomputeCover(next).first
            queueUndelete(listOf(revived.id, feeId))
            persistLocal(store)
            if (route != null) {
                runCatching { RouteStore.put(route) }
                pushedRouteIds.remove(revived.id)
            }
            PlatformEffects.haptic(Haptic.Confirm)
            true
        }
        if (shouldPush) pushInBackground()
    }

    /** Write the note shown on a day page. */
    suspend fun setDayNote(date: String, text: String): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val clean = text.trim().take(500)
            val stamp = nowIso()
            store = store.copy(
                dayNotes = store.dayNotes + (date to DayNote(clean, stamp)),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    /** Mark a day page reviewed, or reopen it. Edits remain allowed either way. */
    suspend fun setDayClosed(date: String, closed: Boolean): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val stamp = nowIso()
            store = store.copy(
                dayCloses = store.dayCloses + (date to DayClose(closed, stamp)),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    /** Mark a statement week reconciled, or reopen it. */
    suspend fun setStatementReconciled(weekStart: String, reconciled: Boolean): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (weekStart !in store.statements) return@withLock false
            val stamp = nowIso()
            store = store.copy(
                statementMarks = store.statementMarks + (weekStart to StatementMark(reconciled, stamp)),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    /** Attach an odometer to an already-saved entry without changing its amount or date. */
    suspend fun setEntryOdometer(id: String, odo: Int): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val entry = store.entries.firstOrNull { it.id == id } ?: return@withLock false
            if (entry.odo == odo) return@withLock true
            val stamp = nowIso()
            store = store.copy(
                entries = store.entries.map {
                    if (it.id == id) it.copy(odo = odo, updated = stamp) else it
                },
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    /** Edit a shift; the cover rule re-runs because the date or start may have moved. */
    suspend fun updateShift(
        shift: Shift, date: String, start: String, hours: Double, km: Double,
        grossCents: Long, extraCents: Long, note: String, kmPerLitre: Double?,
        odoStart: Double? = null, odoEnd: Double? = null, reimbursedTolls: Boolean = false,
        incentiveCents: Long? = null, breakMinutes: Int? = null,
    ) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            if (!isValidIsoDate(date) || !isValidClock(start)) return@withLock false
            var learned: Double? = null
            if (km > 0.0 && shift.km > 0.0 && abs(km - shift.km) / shift.km > 0.02) {
                learned = runCatching { Calibration.learn(shift.id, km) }.getOrNull()
            }
            val edited = shift.copy(
                date = date, start = start, hours = hours, km = km, gross = grossCents, extra = extraCents,
                incentive = incentiveCents ?: shift.incentive,
                breakMinutes = breakMinutes ?: shift.breakMinutes,
                reimbursedTolls = reimbursedTolls, note = note, kmPerLitre = kmPerLitre,
                odoStart = odoStart, odoEnd = odoEnd, updated = nowIso(),
            )
            store = store.copy(
                shifts = store.shifts.map { if (it.id == shift.id) edited else it },
                settings = learned?.let { factor ->
                    store.settings.copy(gpsCorrection = factor)
                } ?: store.settings,
                updatedAt = nowIso(),
            )
            store = recomputeCover(store).first
            reconcileStatementsForDatesLocked(listOf(shift.date, date))
            persistLocal(store)
            PlatformEffects.haptic(Haptic.Confirm)
            true
        }
        if (shouldPush) pushInBackground()
    }

    private fun reconcileStatementsForDatesLocked(dates: List<String>) {
        if (store.statements.isEmpty()) return
        val prevTomb = store.tomb.ids
        for (st in store.statements.values) {
            val weekEnd = addDays(st.weekStart, 6)
            if (dates.any { it in st.weekStart..weekEnd }) {
                store = postStatementIncome(store, st)
            }
        }
        val revived = prevTomb - store.tomb.ids.toSet()
        if (revived.isNotEmpty()) queueUndelete(revived)
    }

    /** Vehicle costs and target rate — the numbers every shift calculation uses. */
    suspend fun updateProfit(profit: Profit) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(profit = profit),
                updatedAt = nowIso(),
            )
            store = recomputeCover(store).first
            persistLocal(store)
            PlatformEffects.haptic(Haptic.Confirm)
            true
        }
        if (shouldPush) pushInBackground()
    }

    /** Removing a shift also removes its linked insurance entry and re-runs the cover rule. */
    suspend fun deleteShift(id: String): ShiftRoute? {
        val (shouldPush, savedRoute, feeId) = mutex.withLock {
            if (blocked()) return@withLock Triple(false, null, "")
            PlatformEffects.haptic(Haptic.Warn)
            val route = runCatching { RouteStore.route(id) }.getOrNull()
            val removedShift = store.shifts.firstOrNull { it.id == id }
            val fId = "fee-$id"
            val next = store.copy(
                shifts = store.shifts.filter { it.id != id },
                entries = store.entries.filter { it.id != fId },
                tomb = Tomb(ids = (store.tomb.ids + id + fId).distinct(), cats = store.tomb.cats),
                updatedAt = nowIso(),
            )
            store = recomputeCover(next).first
            if (removedShift != null) reconcileStatementsForDatesLocked(listOf(removedShift.date))
            persistLocal(store)
            runCatching { RouteStore.delete(id) }
            Triple(true, route, fId)
        }
        if (shouldPush) pushInBackground(listOf(id, feeId))
        return savedRoute
    }

    suspend fun deleteEntry(id: String): Boolean = mutex.withLock {
        if (blocked()) return@withLock false
        PlatformEffects.haptic(Haptic.Warn)
        val stamp = nowIso()
        val next = store.copy(
            entries = store.entries.filter { it.id != id },
            // A bill/commitment payment must not survive its expense. Otherwise it looks paid
            // forever and keeps colliding with a stale active link.
            billPayments = store.billPayments.map {
                if (it.entryId == id && it.active) it.copy(active = false, updated = stamp) else it
            },
            commitments = store.commitments.map {
                if (it.entryId == id && it.paidAt.isNotBlank()) it.copy(paidAt = "", entryId = "", updated = stamp) else it
            },
            tomb = Tomb(ids = (store.tomb.ids + id).distinct(), cats = store.tomb.cats),
            updatedAt = stamp,
        )
        val linkedChanged = next.billPayments != store.billPayments || next.commitments != store.commitments
        store = next
        val opSeq = operationLog.append("entry", id, "delete", updated = stamp)
        persistLocal(store, recordOutbox = linkedChanged)
        markEntrySnapshot(opSeq)
        // Local deletion is immediate; the tombstone/outbox upload happens on the sync loop.
        true
    }

    /**
     * Durable outbox bit. Set after every local store save, cleared only after the server accepted a
     * push. It lives in the device config so an edit made offline still uploads after a restart.
     */
    var pendingPush: Boolean
        get() = config.pendingPush
        private set(value) {
            if (config.pendingPush == value) return
            config = config.copy(pendingPush = value)
            saveConfig(config)
            if (value && config.allowWrites && config.serverUrl.isNotBlank()) {
                BackgroundSync.scheduleWifiFlush()
            } else if (!value) {
                BackgroundSync.cancelWifiFlush()
            }
        }

    init {
        StoreWrite.onLocalSave = { markDirty() }
        StoreWrite.operationLog = operationLog
        StoreHealth.loadError?.let { lastError = it }
        // A replayed operation or a crash before the snapshot save must still reach the server.
        if (operationLog.pendingCount() > 0) markDirty()
        if (config.pendingPush && config.allowWrites && config.serverUrl.isNotBlank()) {
            BackgroundSync.scheduleWifiFlush()
        }
    }

    private fun markDirty() {
        if (!config.pendingPush) pendingPush = true
        else if (config.allowWrites && config.serverUrl.isNotBlank()) BackgroundSync.scheduleWifiFlush()
    }

    private fun queueUndelete(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val merged = (config.pendingUndeleteIds + ids).distinct()
        if (merged != config.pendingUndeleteIds) {
            config = config.copy(pendingUndeleteIds = merged)
            persistConfig(config)
        }
    }

    private fun clearUndelete(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val remaining = config.pendingUndeleteIds - ids.toSet()
        if (remaining != config.pendingUndeleteIds) {
            config = config.copy(pendingUndeleteIds = remaining)
            persistConfig(config)
        }
    }

    /**
     * The only non-sync helper that talks to the push endpoint. It always sends the union of the
     * explicit tombstones and everything already in [Store.tomb], snapshots under [mutex], and
     * releases [mutex] before doing network IO.
     */
    private suspend fun pushWithAllTombs(extraIds: List<String> = emptyList()): Boolean {
        val plan = mutex.withLock {
            val neededDerived = store.entries
                .filter { it.cat == "grabfee" || it.id.startsWith("statement-auto-") }
                .map { it.id }
            val resurrect = (neededDerived.filter { it in store.tomb.ids } + config.pendingUndeleteIds).distinct()
            val deleted = (extraIds + store.tomb.ids).distinct()
            PushPlan(
                snapshot = store,
                deleted = deleted,
                undelete = resurrect,
                depth = operationLog.pendingCount(),
                updatedAt = store.updatedAt,
            )
        }
        val saved = client.push(plan.snapshot, deletedIds = plan.deleted, undeleteIds = plan.undelete)
        return mutex.withLock {
            val unchangedSinceSnapshot =
                store.updatedAt == plan.updatedAt &&
                    operationLog.pendingCount() == plan.depth
            store = mergeStores(store, saved, keepLocalSettings = true)
            if (plan.undelete.isNotEmpty()) {
                store = store.copy(tomb = store.tomb.copy(ids = store.tomb.ids - plan.undelete.toSet()))
                clearUndelete(plan.undelete)
            }
            persistLocal(store, markDirty = false)
            if (unchangedSinceSnapshot) {
                operationLog.acknowledgeAll()
                pendingPush = false
            }
            lastPushAt = nowMillis()
            unchangedSinceSnapshot
        }
    }

    private suspend fun pushWithTombs(ids: List<String>) {
        if (!config.allowWrites) return
        if (shouldPauseForCellular()) {
            pausedOnCellular = true
            status = "cached"
            lastError = null
            pendingPush = true
            return
        }
        try {
            val settled = pushWithAllTombs(ids)
            status = if (settled) "synced" else "cached"
            pausedOnCellular = false
        } catch (e: Exception) {
            status = "cached"
            lastError = e.message
            pendingPush = true
        }
    }

    suspend fun addCategory(name: String) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (name.isBlank()) return@withLock false
            val id = name.lowercase().replace(" ", "-").filter { it.isLetterOrDigit() || it == '-' }
            if (id.isBlank()) return@withLock false
            if (store.settings.cats.catsOut.any { it.id == id }) return@withLock false
            val cat = Cat(id = id, name = name.trim(), icon = "🏷️")
            store = store.copy(
                settings = store.settings.copy(cats = store.settings.cats.copy(catsOut = store.settings.cats.catsOut + cat)),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    /** Renames a category in place; the id never changes, so history keeps pointing at it. */
    suspend fun renameCategory(id: String, name: String) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val clean = name.trim().take(24)
            if (clean.isBlank()) return@withLock false
            val cats = store.settings.cats
            val out = cats.catsOut.map { if (it.id == id) it.copy(name = clean) else it }
            val inn = cats.catsIn.map { if (it.id == id) it.copy(name = clean) else it }
            if (out == cats.catsOut && inn == cats.catsIn) return@withLock false
            store = store.copy(
                settings = store.settings.copy(cats = Cats(inn, out)),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    suspend fun removeCategory(id: String) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            // refuse while entries still reference it, so history never loses its label
            if (store.entries.any { it.cat == id }) return@withLock false
            val cats = store.settings.cats
            store = store.copy(
                settings = store.settings.copy(cats = cats.copy(catsOut = cats.catsOut.filter { it.id != id })),
                tomb = store.tomb.copy(cats = (store.tomb.cats + id).distinct()),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (shouldPush) pushWithTombs(emptyList())
    }

    /** Remember that a portable backup was created, so Settings can report backup health. */
    fun markBackupExported(json: String) {
        config = config.copy(
            lastBackupAt = nowMillis(),
            lastBackupEntries = store.entries.size,
            lastBackupShifts = store.shifts.size,
            lastBackupStatements = store.statements.size,
            lastBackupCommitments = store.commitments.count { it.active },
            lastBackupBytes = json.encodeToByteArray().size.toLong(),
        )
        persistConfig(config)
    }

    /** Merge a backup file into what is already here (never destructive). */
    suspend fun importJson(text: String, passphrase: String = ""): Int {
        val (added, shouldPush) = mutex.withLock {
            // Restoring a local backup is deliberately allowed in read-only mode. It mutates this
            // device only; the upload below is still gated by allowWrites.
            val bundle = runCatching {
                BakiJson.decodeFromString(BakiBackupBundle.serializer(), text)
            }.getOrNull()
            val incoming = bundle?.store ?: runCatching {
                BakiJson.decodeFromString(Store.serializer(), text)
            }.getOrElse {
                lastError = "That file isn't a Baki backup"
                return@withLock 0 to false
            }
            val before = store.entries.size + store.shifts.size
            val merged = mergeStores(store, incoming)
            store = if (
                merged.settings.reservedFunds.isEmpty() &&
                (merged.settings.budgets.isNotEmpty() || merged.settings.reserveTargets.isNotEmpty() || merged.reserveTxns.isNotEmpty())
            ) {
                migrateEnvelopesToFunds(merged)
            } else {
                merged
            }
            persistLocal(store)
            val count = (store.entries.size + store.shifts.size) - before
            bundle?.config?.let { saved ->
                // A restore must never silently turn writes on. The user re-enables explicitly.
                config = saved.copy(
                    allowWrites = false,
                    pendingPush = true,
                    lastRestoreAt = nowMillis(),
                    lastRestoreAdded = count,
                )
                saveConfig(config)
                val oldClient = client
                client = TrackerClient(config.serverUrl, config.serverToken)
                oldClient.close()
                pushedRouteIds.clear()
                lastRoutePullMs = 0L
                if (config.serverUrl.isNotBlank()) startSyncLoops()
            }
            bundle?.calibration?.let { runCatching { Calibration.restore(it) } }
            bundle?.routes?.forEach { runCatching { RouteStore.put(it) } }
            // Also restore server-embedded sealed route blobs (`sealedRoutes` from server `.bakienc` snapshots).
            val sealedRoutes = extractSealedRoutes(text)
            if (sealedRoutes.isNotEmpty()) {
                val secrets = listOf(passphrase, config.routeSecret, config.serverToken)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                for (rec in sealedRoutes) {
                    val bytes = runCatching { RouteBase64.decode(rec.blob) }.getOrNull() ?: continue
                    val decoded = secrets.firstNotNullOfOrNull { secret ->
                        runCatching { RouteCrypto.open(secret, bytes).decodeToString() }.getOrNull()
                    } ?: continue
                    runCatching {
                        val route = BakiJson.decodeFromString(ShiftRoute.serializer(), decoded)
                        RouteStore.put(route)
                    }
                }
            }
            if (bundle?.config == null) {
                config = config.copy(lastRestoreAt = nowMillis(), lastRestoreAdded = count)
                saveConfig(config)
            }
            count to config.allowWrites
        }
        if (shouldPush) pushWithTombs(emptyList())
        return added
    }

    /** Forget the local copy and pull again from the server. */
    suspend fun resetLocal() {
        mutex.withLock {
            store = Store()
            operationLog.acknowledgeAll()
            client.clearEtags()
            pushedRouteIds.clear()
            lastRoutePullMs = 0L
            lastRoutePullBySince.clear()
            persistLocal(store, markDirty = false)
            pendingPush = false
        }
        sync()
    }

    /** Learn the GPS/odometer ratio from a shift where both are known. */
    suspend fun setGpsCorrection(factor: Double) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (factor <= 0.5 || factor >= 2.0) return@withLock false   // refuse nonsense
            store = store.copy(
                settings = store.settings.copy(gpsCorrection = factor),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    fun setDeskLedgerPrefs(query: String, category: String, sort: String) {
        if (config.deskQuery == query && config.deskCategory == category && config.deskSort == sort) return
        config = config.copy(deskQuery = query, deskCategory = category, deskSort = sort)
        persistConfig(config)
    }

    /** Persist the Desktop workspace locally; this never enters the synced Store. */
    fun setDeskWorkspace(workspace: DeskWorkspace) {
        if (config.deskWorkspace == workspace) return
        config = config.copy(deskWorkspace = workspace)
        persistConfig(config)
    }

    fun setDeskFontScale(scale: Float) {
        val clamped = clampDeskFontScale(scale)
        if (config.deskFontScale == clamped) return
        config = config.copy(deskFontScale = clamped)
        persistConfig(config)
    }

    suspend fun setServiceBaseline(km: Int?, date: String?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(
                    serviceOdoBase = km?.takeIf { it > 0 },
                    serviceOdoBaseOn = date,
                ),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushWithTombs(emptyList())
            PlatformEffects.tapFeedback()
            ActionFeedback.show(if (km != null) "Service baseline set" else "Service baseline cleared")
        }
    }

    /** Add a manual dashboard reading; fuel and shift odometers remain automatic anchors. */
    suspend fun addOdometerReading(date: String, km: Int, note: String = ""): Boolean {
        val ok = mutex.withLock {
            if (blocked() || km <= 0 || !isValidIsoDate(date)) return@withLock false
            val stamp = nowIso()
            val reading = OdometerReading(id = newId("odo"), date = date, km = km, note = note.trim().take(80), updated = stamp)
            store = store.copy(odometerReadings = store.odometerReadings + reading, updatedAt = stamp)
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
        return ok
    }

    /** Set or clear (limit <= 0) a monthly cap for one category. */
    suspend fun setBudget(cat: String, limit: Double) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val next = store.settings.budgets.toMutableMap()
            if (limit <= 0.0) next.remove(cat) else next[cat] = limit
            store = store.copy(
                settings = store.settings.copy(budgets = next),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushWithTombs(emptyList())
    }

    /** One-time lossless migration from legacy budgets/reserveTargets into unified reservedFunds. */
    fun ensureReservedFundsMigrated() {
        if (blocked()) return
        if (store.settings.reservedFunds.isNotEmpty()) return
        if (store.settings.budgets.isEmpty() && store.settings.reserveTargets.isEmpty() && store.reserveTxns.isEmpty()) return
        scope.launch {
            val ok = mutex.withLock {
                if (blocked() || store.settings.reservedFunds.isNotEmpty()) return@withLock false
                val migrated = migrateEnvelopesToFunds(store)
                if (migrated == store) return@withLock false
                store = migrated
                persistLocal(store)
                true
            }
            if (ok) pushInBackground()
        }
    }

    suspend fun setBudgets(all: Map<String, Double>) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val clean = all.filterValues { it > 0.0 }
            val stamp = nowIso()
            val updatedFunds = if (store.settings.reservedFunds.isNotEmpty()) {
                val base = store.settings.reservedFunds.toMutableList()
                // Update existing env-* monthly_cap funds or add newly budgeted ones
                clean.forEach { (catId, rm) ->
                    val fundId = "env-$catId"
                    val targetCents = kotlin.math.round(rm * 100.0).toLong()
                    val idx = base.indexOfFirst { it.id == fundId }
                    if (idx >= 0) {
                        base[idx] = base[idx].copy(targetCents = targetCents, active = true, updated = stamp)
                    } else if (isValidFundId(fundId)) {
                        val label = store.settings.cats.catsOut.firstOrNull { it.id == catId }?.name
                            ?: catId.replaceFirstChar { it.uppercase() }
                        base += ReservedFund(
                            id = fundId,
                            name = label,
                            mode = if (store.settings.envelopeCarry) FUND_MODE_SINKING else FUND_MODE_MONTHLY_CAP,
                            linkedCats = listOf(catId),
                            targetCents = targetCents,
                            carryOver = store.settings.envelopeCarry,
                            active = true,
                            updated = stamp,
                        )
                    }
                }
                // Deactivate env-* monthly_cap funds removed from budgets (preserve sinking funds with balances)
                base.map { f ->
                    if (f.id.startsWith("env-") && f.mode == FUND_MODE_MONTHLY_CAP) {
                        val cat = f.id.removePrefix("env-")
                        if (cat !in clean) f.copy(active = false, targetCents = 0L, updated = stamp) else f
                    } else f
                }
            } else {
                store.settings.reservedFunds
            }
            store = store.copy(
                settings = store.settings.copy(budgets = clean, reservedFunds = updatedFunds),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show("Budgets saved")
            pushInBackground()
        }
    }

    suspend fun setEnvelopeCarry(on: Boolean) {
        val shouldPush = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(envelopeCarry = on),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (shouldPush) pushInBackground()
    }

    /** Move envelope money within one month without changing the base allocation. */
    suspend fun moveEnvelope(month: String, from: String, to: String, amount: Double): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (from == to || amount <= 0.0) return@withLock false
            val current = store.envelopeMoves[month].orEmpty()
            val updated = current + (from to (current[from] ?: 0.0) - amount) + (to to (current[to] ?: 0.0) + amount)
            store = store.copy(
                envelopeMoves = store.envelopeMoves + (month to updated),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    suspend fun setReserveTarget(fund: String, target: Double) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (!isValidFundId(fund)) return@withLock false
            val stamp = nowIso()
            val targetCents = kotlin.math.round(target.coerceAtLeast(0.0) * 100.0).toLong()
            val nextTargets = if (isCoreAutoFund(fund)) {
                if (target > 0.0) store.settings.reserveTargets + (fund to target)
                else store.settings.reserveTargets - fund
            } else store.settings.reserveTargets
            val nextFunds = if (store.settings.reservedFunds.any { it.id == fund }) {
                store.settings.reservedFunds.map {
                    if (it.id == fund) it.copy(targetCents = targetCents, updated = stamp) else it
                }
            } else {
                store.settings.reservedFunds
            }
            val nextBudgets = if (fund.startsWith("env-") && nextFunds.any { it.id == fund && it.mode == FUND_MODE_MONTHLY_CAP }) {
                val cat = fund.removePrefix("env-")
                if (target > 0.0) store.settings.budgets + (cat to target) else store.settings.budgets - cat
            } else store.settings.budgets
            store = store.copy(
                settings = store.settings.copy(
                    reserveTargets = nextTargets,
                    reservedFunds = nextFunds,
                    budgets = nextBudgets,
                ),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
    }

    /** Create or update a unified ReservedFund (auto_km, monthly_cap, or sinking). */
    suspend fun saveReservedFund(fund: ReservedFund): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (!isValidFundId(fund.id) || fund.name.isBlank()) return@withLock false
            val stamp = nowIso()
            // Ensure legacy funds/budgets are materialized first so adding a custom fund never hides Fuel/Wear/Caps.
            val baseStore = if (store.settings.reservedFunds.isEmpty()) {
                migrateEnvelopesToFunds(store, now = stamp)
            } else store
            val cleanFund = fund.copy(
                name = fund.name.trim().take(64),
                targetCents = fund.targetCents.coerceAtLeast(0L),
                updated = stamp,
            )
            val existing = baseStore.settings.reservedFunds
            val nextFunds = if (existing.any { it.id == cleanFund.id }) {
                existing.map { if (it.id == cleanFund.id) cleanFund else it }
            } else {
                existing + cleanFund
            }
            val nextTargets = if (isCoreAutoFund(cleanFund.id)) {
                val rm = cleanFund.targetCents / 100.0
                if (rm > 0.0) baseStore.settings.reserveTargets + (cleanFund.id to rm)
                else baseStore.settings.reserveTargets - cleanFund.id
            } else baseStore.settings.reserveTargets
            val nextBudgets = if (cleanFund.mode == FUND_MODE_MONTHLY_CAP && cleanFund.linkedCats.size == 1) {
                val cat = cleanFund.linkedCats.first()
                val rm = cleanFund.targetCents / 100.0
                if (rm > 0.0 && cleanFund.active) baseStore.settings.budgets + (cat to rm)
                else baseStore.settings.budgets - cat
            } else baseStore.settings.budgets
            store = baseStore.copy(
                settings = baseStore.settings.copy(
                    reservedFunds = nextFunds,
                    reserveTargets = nextTargets,
                    budgets = nextBudgets,
                ),
                tomb = baseStore.tomb.copy(ids = baseStore.tomb.ids - cleanFund.id),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show("${fund.name.trim()} saved")
            pushInBackground()
        }
        return ok
    }

    /** Delete a custom reserved fund (never removes core Fuel/Wear auto reserves) and tombstone its ID + txns. */
    suspend fun deleteReservedFund(fundId: String): Boolean {
        val tombIds = mutex.withLock {
            if (blocked() || isCoreAutoFund(fundId)) return@withLock null
            val target = store.settings.reservedFunds.firstOrNull { it.id == fundId } ?: return@withLock null
            val stamp = nowIso()
            val removedTxnIds = store.reserveTxns.filter { it.fund == fundId }.map { it.id }
            val allDead = (listOf(fundId) + removedTxnIds).distinct()
            val nextBudgets = if (target.mode == FUND_MODE_MONTHLY_CAP && target.linkedCats.size == 1) {
                store.settings.budgets - target.linkedCats.first()
            } else store.settings.budgets
            store = store.copy(
                settings = store.settings.copy(
                    reservedFunds = store.settings.reservedFunds.filterNot { it.id == fundId },
                    budgets = nextBudgets,
                ),
                reserveTxns = store.reserveTxns.filterNot { it.fund == fundId },
                tomb = store.tomb.copy(ids = (store.tomb.ids + allDead).distinct()),
                updatedAt = stamp,
            )
            persistLocal(store)
            allDead
        } ?: return false
        ActionFeedback.show("Fund removed")
        pushInBackground(tombIds)
        return true
    }

    /** Opt-in toggle: deduct positive reserved balances from Plan's Safe to Spend hero. */
    suspend fun setDeductReservesFromSafeToSpend(on: Boolean): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(deductReservesFromSafeToSpend = on),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Store the planning-only set-aside percentage for weekly payouts. */
    suspend fun setSetAsidePercent(percent: Int): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val clean = percent.coerceIn(0, 50)
            store = store.copy(settings = store.settings.copy(setAsidePercent = clean), updatedAt = nowIso())
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Positive amount adds to the virtual reserve; negative withdraws from it. */
    suspend fun addReserveTxn(fund: String, amountCents: Long, note: String = "", date: String = todayIso()): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (!isValidFundId(fund) || amountCents == 0L) return@withLock false
            val stamp = nowIso()
            val tx = ReserveTxn(newId("res"), fund, amountCents, date, note.trim().take(120), stamp)
            store = store.copy(reserveTxns = store.reserveTxns + tx, updatedAt = stamp)
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
        return ok
    }

    /** Remove a single reserve movement and tombstone its ID so sync never resurrects it. */
    suspend fun deleteReserveTxn(id: String): Boolean {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            if (store.reserveTxns.none { it.id == id }) return@withLock false
            val stamp = nowIso()
            store = store.copy(
                reserveTxns = store.reserveTxns.filterNot { it.id == id },
                tomb = store.tomb.copy(ids = (store.tomb.ids + id).distinct()),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground(listOf(id))
        return ok
    }

    /**
     * Upload sealed traces for recent shifts. Opt-in and silent: a failure here must never disturb a
     * ledger sync, so the caller wraps it.
     */
    suspend fun pushRoutes(days: Int = 45, force: Boolean = false) {
        if (!config.allowWrites || Caps.isDesktop) return
        val secret = config.routeSecret
        if (!config.syncRoutes || secret.isBlank()) return
        val cutoff = addDays(todayIso(), -days)
        val items = mutableListOf<RouteBlob>()
        store.shifts.filter { it.date >= cutoff }.forEach { shift ->
            if (!force && shift.id in pushedRouteIds) return@forEach
            val route = RouteStore.route(shift.id) ?: return@forEach
            if (route.points.size < 2) return@forEach
            val plain = BakiJson.encodeToString(ShiftRoute.serializer(), route).encodeToByteArray()
            val sealed = RouteCrypto.seal(secret, plain)
            val motion = analyzeRouteMotion(route)
            val deadhead = analyzeShiftDeadhead(shift, route)
            val summary = motion?.let { m ->
                RouteBlobSummary(
                    movingPct = m.movingPct,
                    avgMovingKmh = m.avgMovingKmh,
                    waitMs = m.waitingMs,
                    fareCount = deadhead?.fareCount ?: shift.payouts.size,
                    deadheadKm = deadhead?.totalEmptyKm ?: 0.0,
                )
            }
            items += RouteBlob(shift.id, shift.date, RouteBase64.encode(sealed), summary = summary)
        }
        if (items.isNotEmpty()) {
            client.pushRoutes(items)
            items.forEach { pushedRouteIds += it.shiftId }
            lastPushAt = nowMillis()
        }
    }

    /** Pull and open traces since [since]; returns how many were stored (0 on 304 Not Modified). */
    suspend fun pullRoutes(since: String): Int = withContext(Dispatchers.Default) {
        val secret = config.routeSecret
        if (secret.isBlank()) return@withContext 0
        val startedAt = nowMillis()
        val cursor = lastRoutePullBySince[since] ?: 0L
        val items = client.pullRoutesDelta(since, updatedAfterMs = cursor) ?: return@withContext 0
        var stored = 0
        items.forEach { item ->
            runCatching {
                val plain = RouteCrypto.open(secret, RouteBase64.decode(item.blob))
                val route = BakiJson.decodeFromString(ShiftRoute.serializer(), plain.decodeToString())
                RouteStore.put(route)
                pushedRouteIds += route.shiftId
                stored++
            }
        }
        if (items.isNotEmpty()) {
            lastRoutePullBySince[since] = startedAt
            lastRoutePullMs = startedAt
        }
        stored
    }

    /** Quietly refreshes `/api/latest` and `/api/health` when Settings opens; never disrupts sync. */
    suspend fun refreshServerMeta() {
        if (pausedOnCellular || config.serverUrl.isBlank()) return
        val latest = client.checkLatestApk()
        if (latest != null) latestLanApk = latest
        val health = client.fetchHealth()
        if (health != null) serverHealth = health
    }

    /** Triggers an on-demand AES-256-GCM encrypted backup snapshot on the LAN server. */
    suspend fun triggerServerBackup(): ServerBackupResult? {
        val result = client.triggerEncryptedBackup()
        if (result?.ok == true) {
            client.fetchHealth()?.let { serverHealth = it }
        }
        return result
    }

    fun setRouteSync(enabled: Boolean, secret: String) {
        config = config.copy(syncRoutes = enabled, routeSecret = secret.trim())
        persistConfig(config)
        pushedRouteIds.clear()
        lastRoutePullMs = 0L
        if (enabled && secret.isNotBlank()) scope.launch { runCatching { pushRoutes(force = true) } }
    }

    /** Sets or clears (null = Auto) the driver's Stage-2 daily net take-home target. */
    suspend fun setDailyNetTarget(cents: Long?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(dailyNetTargetCents = cents?.takeIf { it > 0L }),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            live?.let { PlatformEffects.liveChanged(it.start, liveTotalCents(it)) }
            ActionFeedback.show(if (cents != null && cents > 0L) "Daily goal set to RM ${rmCompact(cents)}" else "Daily goal set to Auto")
            pushInBackground()
        }
    }

    /** A device-wide daily food guardrail; null clears it. */
    suspend fun setDailyFoodCap(cents: Long?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(dailyFoodCapCents = cents?.takeIf { it > 0 }),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show("Food cap saved")
            pushInBackground()
        }
    }

    /** Forward savings goals (car buffer, phone fund, etc.). */
    suspend fun saveGoals(goals: List<SavingsGoal>) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(goals = goals),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show("Goals saved")
            pushInBackground()
        }
    }

    /** Optional baseline date for Fuel & Wear reserves; null clears it. */
    suspend fun setReserveBaseline(date: String?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(reserveBaseOn = date?.takeIf { it.isNotBlank() }),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show(if (date.isNullOrBlank()) "Reserve baseline cleared" else "Reserves reset from $date")
            pushInBackground()
        }
    }

    /** Align Plan's Safe to Spend with real-world cash on hand without creating fake ledger entries. */
    suspend fun setCashAnchor(actualCashCents: Long?, date: String = todayIso()) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val (offset, anchoredOn) = if (actualCashCents == null) {
                0L to null
            } else {
                val rawCash = cashTruth(store, null).cashNet
                (actualCashCents - rawCash) to date
            }
            store = store.copy(
                settings = store.settings.copy(
                    cashOffsetCents = offset,
                    cashAnchoredOn = anchoredOn,
                ),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show(if (actualCashCents == null) "Cash anchor cleared" else "Cash synced to RM ${rm(actualCashCents)}")
            pushInBackground()
        }
    }

    /** Align the 24h Grab insurance clock to when the driver actually went online in Grab Driver. */
    suspend fun setCoverAnchor(epochMs: Long?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = recomputeCover(
                store.copy(
                    settings = store.settings.copy(coverAnchorMs = epochMs),
                    updatedAt = nowIso(),
                ),
            ).first
            persistLocal(store)
            true
        }
        if (ok) {
            ActionFeedback.show(
                if (epochMs == null) "Cover clock reset to shifts"
                else "Grab cover synced · until ${clockOf(epochMs + DAY_MS)}",
            )
            pushInBackground()
        }
    }

    /** The service target is user-set; null clears it. */
    suspend fun setServiceTarget(km: Int?, date: String?) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(nextServiceKm = km, nextServiceOn = date),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) pushInBackground()
    }

    suspend fun upsertVehicleTracker(tracker: VehicleTracker) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val stamp = nowIso()
            val clean = tracker.copy(name = tracker.name.trim().take(32), updated = stamp)
            if (clean.name.isEmpty()) return@withLock false
            val list = store.settings.vehicleTrackers.filterNot { it.id == clean.id } + clean
            store = store.copy(
                settings = store.settings.copy(vehicleTrackers = list),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushInBackground()
            ActionFeedback.show("${tracker.name.trim()} saved")
        }
    }

    suspend fun removeVehicleTracker(id: String) {
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val list = store.settings.vehicleTrackers.filterNot { it.id == id }
            if (list.size == store.settings.vehicleTrackers.size) return@withLock false
            store = store.copy(
                settings = store.settings.copy(vehicleTrackers = list),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushInBackground()
            ActionFeedback.show("Tracker removed")
        }
    }

    suspend fun completeVehicleTracker(id: String, currentOdoKm: Int?, today: String = todayIso()) {
        var nextLabel: String? = null
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            val stamp = nowIso()
            var changed = false
            val list = store.settings.vehicleTrackers.map { t ->
                if (t.id == id) {
                    changed = true
                    val next = advanceVehicleTracker(t, currentOdoKm, today, stamp)
                    nextLabel = if (next.kind == "km") "${next.name} → ${next.targetKm} km"
                    else "${next.name} → ${prettyDate(next.targetDate.orEmpty())}"
                    next
                } else t
            }
            if (!changed) return@withLock false
            store = store.copy(
                settings = store.settings.copy(vehicleTrackers = list),
                updatedAt = stamp,
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushInBackground()
            nextLabel?.let { ActionFeedback.show(it) }
        }
    }

    suspend fun updateKmPerLitre(kml: Double) {
        if (kml !in 3.0..40.0) return
        val rounded = (kml * 10.0).roundToLong() / 10.0
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(profit = store.settings.profit.copy(kmPerLitre = rounded)),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushInBackground()
            PlatformEffects.successFeedback()
            ActionFeedback.show("Consumption updated to %.1f km/L".format(rounded))
        }
    }

    suspend fun updateFuelPrice(rmPerLitre: Double) {
        if (rmPerLitre !in 0.5..15.0) return
        val rounded = (rmPerLitre * 100.0).roundToLong() / 100.0
        val ok = mutex.withLock {
            if (blocked()) return@withLock false
            store = store.copy(
                settings = store.settings.copy(profit = store.settings.profit.copy(fuelPrice = rounded)),
                updatedAt = nowIso(),
            )
            persistLocal(store)
            true
        }
        if (ok) {
            pushInBackground()
            ActionFeedback.show("Fuel price set to RM %.2f/L".format(rounded))
        }
    }

    fun setThemeMode(mode: String) {
        config = config.copy(themeMode = mode)
        persistConfig(config)
        PlatformEffects.tapFeedback()
        ActionFeedback.show("Theme saved")
    }

    fun setHighContrast(on: Boolean) {
        config = config.copy(highContrast = on)
        persistConfig(config)
        ActionFeedback.show(if (on) "High contrast on" else "Standard contrast")
        PlatformEffects.tapFeedback()
    }

    fun setDynamicColor(on: Boolean) {
        config = config.copy(dynamicColor = on)
        persistConfig(config)
        ActionFeedback.show(if (on) "Dynamic color on" else "Braun palette")
        PlatformEffects.tapFeedback()
    }

    fun setAtmosphere(on: Boolean) {
        config = config.copy(atmosphere = on)
        persistConfig(config)
        if (on) PlatformEffects.requestAtmosphereAccess()
        ActionFeedback.show(if (on) "Wallpaper atmosphere on" else "Wallpaper atmosphere off")
        PlatformEffects.tapFeedback()
    }

    fun setEdition(id: String) {
        val clean = BakiEdition.from(id).id
        config = config.copy(edition = clean)
        persistConfig(config)
        PlatformEffects.tapFeedback()
        ActionFeedback.show("${BakiEdition.from(clean).label} saved")
    }


    fun setReducedMotion(on: Boolean) {
        config = config.copy(reducedMotion = on)
        persistConfig(config)
        PlatformEffects.tapFeedback()
        ActionFeedback.show(if (on) "Reduced motion on" else "Reduced motion off")
    }

    fun setServer(url: String, token: String = config.serverToken) {
        val clean = url.trim().trimEnd('/')
        if (clean.isEmpty()) return
        config = config.copy(serverUrl = clean, serverToken = token.trim())
        persistConfig(config)
        val oldClient = client
        client = TrackerClient(clean, config.serverToken)
        oldClient.close()
        pausedOnCellular = false
        lastAutoDiscoverKey = null
        lastAutoDiscoverAt = 0L
        pushedRouteIds.clear()
        lastRoutePullMs = 0L
        lastRoutePullBySince.clear()
        latestLanApk = null
        serverHealth = null
        startSyncLoops()
        scope.launch { runCatching { sync() } }
    }

    /** Credits the remaining unpaid balance on every unpaid shift in one atomic batch (e.g. Grab transfer cleared). */
    suspend fun markAllUnpaidShiftsCleared(): Int {
        val count = mutex.withLock {
            if (blocked()) return@withLock 0
            val now = clockMs()
            val stamp = nowIso()
            val coveredUntil = statementCoveredUntil(store)
            var cleared = 0
            val updated = store.shifts.map { sh ->
                if (coveredUntil != null && sh.date <= coveredUntil) return@map sh
                val expected = sh.gross + sh.incentive
                val paid = sh.payouts.sumOf { it.c }
                val remaining = expected - paid
                if (remaining > 0L) {
                    cleared++
                    sh.copy(
                        payouts = sh.payouts + Payout(c = remaining, at = now),
                        updated = stamp,
                    )
                } else sh
            }
            if (cleared == 0) return@withLock 0
            store = store.copy(shifts = updated, updatedAt = stamp)
            persistLocal(store)
            cleared
        }
        if (count > 0) {
            pushWithTombs(emptyList())
            PlatformEffects.successFeedback()
            PlatformEffects.dataChanged()
            ActionFeedback.show(if (count == 1) "Marked 1 shift paid" else "Marked $count shifts paid")
        }
        return count
    }

    /** Applies a confirmed Desktop-to-Phone pairing bundle (URL + token + optional route key). */
    fun applyPairing(payload: PairingPayload) {
        val cleanUrl = payload.serverUrl.trim().trimEnd('/')
        if (cleanUrl.isEmpty()) return
        val nextRouteSecret = if (payload.routeSecret.isNotBlank()) payload.routeSecret.trim() else config.routeSecret
        val nextSyncRoutes = if (payload.routeSecret.isNotBlank()) payload.syncRoutes else config.syncRoutes
        config = config.copy(
            serverUrl = cleanUrl,
            serverToken = payload.serverToken.trim(),
            routeSecret = nextRouteSecret,
            syncRoutes = nextSyncRoutes,
        )
        persistConfig(config)
        val oldClient = client
        client = TrackerClient(cleanUrl, config.serverToken)
        oldClient.close()
        pausedOnCellular = false
        lastAutoDiscoverKey = null
        lastAutoDiscoverAt = 0L
        lastRoutePullMs = 0L
        lastRoutePullBySince.clear()
        pushedRouteIds.clear()
        latestLanApk = null
        serverHealth = null
        startSyncLoops()
        scope.launch { runCatching { sync() } }
        PlatformEffects.successFeedback()
        ActionFeedback.show("Paired with ${extractUrlHost(cleanUrl)}")
    }
}
