package app.baki

/**
 * Same rule as mergeStores() in index.html: newest `updated` wins per id, tombstones win
 * over everything, statements take the newest import per week, profit settings are last-writer.
 */
fun mergeStores(
    a: Store,
    b: Store,
    dead: Set<String> = emptySet(),
    deadCats: Set<String> = emptySet(),
    /** Keep this device's settings when it has an unsent local change. */
    keepLocalSettings: Boolean = false,
): Store {
    // tombstones are authoritative: a record deleted on any client must not come back
    val deadIds = dead + a.tomb.ids + b.tomb.ids
    val deadCategories = deadCats + a.tomb.cats + b.tomb.cats
    val entries = LinkedHashMap<String, Entry>()
    for (e in a.entries + b.entries) {
        if (e.id in deadIds) continue
        val cur = entries[e.id]
        if (cur == null || e.updated >= cur.updated) {
            entries[e.id] = e
        }
    }
    val shifts = LinkedHashMap<String, Shift>()
    for (s in a.shifts + b.shifts) {
        if (s.id in deadIds) continue
        val cur = shifts[s.id]
        if (cur == null || s.updated >= cur.updated) shifts[s.id] = s
    }
    val statements = LinkedHashMap<String, Statement>(b.statements)
    for ((week, st) in a.statements) {
        val cur = statements[week]
        if (cur == null || st.importedAt > cur.importedAt) statements[week] = st
    }
    val remoteNewer = b.updatedAt >= a.updatedAt
    val catsIn = LinkedHashMap<String, Cat>()
    for (c in if (remoteNewer) a.settings.cats.catsIn + b.settings.cats.catsIn else b.settings.cats.catsIn + a.settings.cats.catsIn) {
        if (c.id !in deadCategories) catsIn[c.id] = c
    }
    val catsOut = LinkedHashMap<String, Cat>()
    for (c in if (remoteNewer) a.settings.cats.catsOut + b.settings.cats.catsOut else b.settings.cats.catsOut + a.settings.cats.catsOut) {
        if (c.id !in deadCategories) catsOut[c.id] = c
    }

    val dayNotes = LinkedHashMap<String, DayNote>()
    for ((date, note) in a.dayNotes + b.dayNotes) {
        val cur = dayNotes[date]
        if (cur == null || note.updated >= cur.updated) dayNotes[date] = note
    }
    val weekCloses = LinkedHashMap<String, WeekClose>()
    for ((week, close) in a.weekCloses + b.weekCloses) {
        val cur = weekCloses[week]
        if (cur == null || close.updated >= cur.updated) weekCloses[week] = close
    }
    val dayCloses = LinkedHashMap<String, DayClose>()
    for ((date, close) in a.dayCloses + b.dayCloses) {
        val cur = dayCloses[date]
        if (cur == null || close.updated >= cur.updated) dayCloses[date] = close
    }
    val statementMarks = LinkedHashMap<String, StatementMark>()
    for ((week, mark) in a.statementMarks + b.statementMarks) {
        val cur = statementMarks[week]
        if (cur == null || mark.updated >= cur.updated) statementMarks[week] = mark
    }
    val odometerReadings = LinkedHashMap<String, OdometerReading>()
    for (r in a.odometerReadings + b.odometerReadings) {
        val cur = odometerReadings[r.id]
        if (cur == null || r.updated >= cur.updated) odometerReadings[r.id] = r
    }
    val reserveTxns = LinkedHashMap<String, ReserveTxn>()
    for (tx in a.reserveTxns + b.reserveTxns) {
        if (tx.id in deadIds) continue
        val cur = reserveTxns[tx.id]
        if (cur == null || tx.updated >= cur.updated) reserveTxns[tx.id] = tx
    }
    val commitments = LinkedHashMap<String, Commitment>()
    for (c in a.commitments + b.commitments) {
        val cur = commitments[c.id]
        if (cur == null || c.updated >= cur.updated) commitments[c.id] = c
    }
    val envelopeMoves = LinkedHashMap<String, Map<String, Double>>()
    for (source in if (remoteNewer) listOf(a.envelopeMoves, b.envelopeMoves) else listOf(b.envelopeMoves, a.envelopeMoves)) {
        for ((month, moves) in source) {
            envelopeMoves[month] = (envelopeMoves[month].orEmpty() + moves)
        }
    }

    return Store(
        v = 1,
        updatedAt = maxOf(a.updatedAt, b.updatedAt),
        entries = entries.values.toList(),
        shifts = shifts.values.toList(),
        statements = statements,
        settings = if (keepLocalSettings) {
            // A local setting change is still in the outbox. Do not let a pull from a stale
            // remote overwrite it before the push reaches the server.
            a.settings
        } else {
            val pickRemote = b.updatedAt >= a.updatedAt
            val remoteIsNewer = b.updatedAt.isNotEmpty() && b.updatedAt >= a.updatedAt
            val newer = if (pickRemote) b.settings else a.settings
            val older = if (pickRemote) a.settings else b.settings
            val aFieldTs = a.settings.fieldUpdated
            val bFieldTs = b.settings.fieldUpdated
            val mergedFieldUpdated = LinkedHashMap<String, String>(aFieldTs)
            for ((k, ts) in bFieldTs) {
                val cur = mergedFieldUpdated[k]
                if (cur == null || ts >= cur) mergedFieldUpdated[k] = ts
            }
            fun <T> pickField(key: String, localVal: T, remoteVal: T, legacyFallback: () -> T): T {
                val tsA = aFieldTs[key].orEmpty()
                val tsB = bFieldTs[key].orEmpty()
                return when {
                    tsA.isNotEmpty() && tsB.isNotEmpty() -> if (tsB >= tsA) remoteVal else localVal
                    tsB.isNotEmpty() -> if (aFieldTs.isNotEmpty() || a.updatedAt.isEmpty() || tsB >= a.updatedAt) remoteVal else localVal
                    tsA.isNotEmpty() -> if (bFieldTs.isNotEmpty() || b.updatedAt.isEmpty() || tsA >= b.updatedAt) localVal else remoteVal
                    else -> legacyFallback()
                }
            }
            Settings(
                name = pickField("name", a.settings.name, b.settings.name) { newer.name.ifEmpty { older.name } },
                cats = Cats(catsIn.values.toList(), catsOut.values.toList()),
                profit = pickField("profit", a.settings.profit, b.settings.profit) { newer.profit },
                gpsCorrection = pickField("gpsCorrection", a.settings.gpsCorrection, b.settings.gpsCorrection) { newer.gpsCorrection },
                budgets = pickField("budgets", a.settings.budgets, b.settings.budgets) {
                    if (remoteIsNewer) b.settings.budgets else a.settings.budgets.ifEmpty { b.settings.budgets }
                },
                dailyFoodCapCents = pickField("dailyFoodCapCents", a.settings.dailyFoodCapCents, b.settings.dailyFoodCapCents) {
                    newer.dailyFoodCapCents
                },
                nextServiceKm = pickField("nextServiceKm", a.settings.nextServiceKm, b.settings.nextServiceKm) {
                    newer.nextServiceKm
                },
                nextServiceOn = pickField("nextServiceOn", a.settings.nextServiceOn, b.settings.nextServiceOn) {
                    newer.nextServiceOn
                },
                // Newer timestamped stores win cleanly (allowing settings to be disabled/cleared);
                // legacy servers without updatedAt preserve local Phase 3 fields.
                envelopeCarry = pickField("envelopeCarry", a.settings.envelopeCarry, b.settings.envelopeCarry) {
                    if (remoteIsNewer) b.settings.envelopeCarry else (b.settings.envelopeCarry || a.settings.envelopeCarry)
                },
                reserveTargets = pickField("reserveTargets", a.settings.reserveTargets, b.settings.reserveTargets) {
                    if (remoteIsNewer) b.settings.reserveTargets else (b.settings.reserveTargets + a.settings.reserveTargets)
                },
                serviceOdoBase = pickField("serviceOdoBase", a.settings.serviceOdoBase, b.settings.serviceOdoBase) {
                    if (remoteIsNewer) b.settings.serviceOdoBase else (a.settings.serviceOdoBase ?: b.settings.serviceOdoBase)
                },
                serviceOdoBaseOn = pickField("serviceOdoBaseOn", a.settings.serviceOdoBaseOn, b.settings.serviceOdoBaseOn) {
                    if (remoteIsNewer) b.settings.serviceOdoBaseOn else (a.settings.serviceOdoBaseOn ?: b.settings.serviceOdoBaseOn)
                },
                setAsidePercent = pickField("setAsidePercent", a.settings.setAsidePercent, b.settings.setAsidePercent) {
                    if (remoteIsNewer) b.settings.setAsidePercent else if (a.settings.setAsidePercent > 0) a.settings.setAsidePercent else b.settings.setAsidePercent
                },
                goals = pickField("goals", a.settings.goals, b.settings.goals) {
                    if (remoteIsNewer) b.settings.goals.ifEmpty { a.settings.goals } else a.settings.goals.ifEmpty { b.settings.goals }
                },
                reserveBaseOn = pickField("reserveBaseOn", a.settings.reserveBaseOn, b.settings.reserveBaseOn) {
                    if (remoteIsNewer) (b.settings.reserveBaseOn ?: a.settings.reserveBaseOn) else (a.settings.reserveBaseOn ?: b.settings.reserveBaseOn)
                },
                cashOffsetCents = pickField("cashOffsetCents", a.settings.cashOffsetCents, b.settings.cashOffsetCents) {
                    if (remoteIsNewer) {
                        if (b.settings.cashAnchoredOn != null) b.settings.cashOffsetCents else a.settings.cashOffsetCents
                    } else {
                        if (a.settings.cashAnchoredOn != null) a.settings.cashOffsetCents else b.settings.cashOffsetCents
                    }
                },
                cashAnchoredOn = pickField("cashAnchoredOn", a.settings.cashAnchoredOn, b.settings.cashAnchoredOn) {
                    if (remoteIsNewer) {
                        b.settings.cashAnchoredOn ?: a.settings.cashAnchoredOn
                    } else {
                        a.settings.cashAnchoredOn ?: b.settings.cashAnchoredOn
                    }
                },
                coverAnchorMs = pickField("coverAnchorMs", a.settings.coverAnchorMs, b.settings.coverAnchorMs) {
                    if (remoteIsNewer) {
                        b.settings.coverAnchorMs ?: a.settings.coverAnchorMs
                    } else {
                        a.settings.coverAnchorMs ?: b.settings.coverAnchorMs
                    }
                },
                dailyNetTargetCents = pickField("dailyNetTargetCents", a.settings.dailyNetTargetCents, b.settings.dailyNetTargetCents) {
                    if (remoteIsNewer) {
                        b.settings.dailyNetTargetCents ?: a.settings.dailyNetTargetCents
                    } else {
                        a.settings.dailyNetTargetCents ?: b.settings.dailyNetTargetCents
                    }
                },
                vehicleTrackers = pickField("vehicleTrackers", a.settings.vehicleTrackers, b.settings.vehicleTrackers) {
                    if (remoteIsNewer) {
                        b.settings.vehicleTrackers.ifEmpty { a.settings.vehicleTrackers }
                    } else {
                        a.settings.vehicleTrackers.ifEmpty { b.settings.vehicleTrackers }
                    }
                },
                reservedFunds = run {
                    val merged = LinkedHashMap<String, ReservedFund>()
                    for (f in a.settings.reservedFunds + b.settings.reservedFunds) {
                        if (f.id in deadIds) continue
                        val cur = merged[f.id]
                        if (cur == null || f.updated >= cur.updated) merged[f.id] = f
                    }
                    merged.values.toList()
                },
                deductReservesFromSafeToSpend = pickField(
                    "deductReservesFromSafeToSpend",
                    a.settings.deductReservesFromSafeToSpend,
                    b.settings.deductReservesFromSafeToSpend,
                ) {
                    if (remoteIsNewer) {
                        b.settings.deductReservesFromSafeToSpend
                    } else {
                        a.settings.deductReservesFromSafeToSpend
                    }
                },
                fieldUpdated = mergedFieldUpdated,
            )
        },
        // bills merge by id (newest wins); a payment is unique per bill+period
        bills = (a.bills + b.bills)
            .groupBy { it.id }
            .map { (_, list) -> list.maxByOrNull { it.updated }!! },
        billPayments = (a.billPayments + b.billPayments)
            .groupBy { it.billId to it.period }
            .map { (_, list) -> list.maxByOrNull { it.updated }!! },
        commitments = commitments.values.toList(),
        dayNotes = dayNotes,
        dayCloses = dayCloses,
        weekCloses = weekCloses,
        statementMarks = statementMarks,
        envelopeMoves = envelopeMoves,
        reserveTxns = reserveTxns.values.toList(),
        odometerReadings = odometerReadings.values.toList(),
        // keep the union, so a removal is never forgotten by a later merge
        tomb = Tomb(
            ids = (a.tomb.ids + b.tomb.ids).distinct(),
            cats = (a.tomb.cats + b.tomb.cats).distinct(),
        ),
    )
}


/**
 * How many records changed on both sides since the last shared point. This is a *report*, not a
 * resolver: [mergeStores] uses newest-`updated` wins and tombstones win. Surfacing the count stops
 * a cross-device overlap from disappearing silently.
 */
data class MergeReport(
    val entries: Int = 0,
    val shifts: Int = 0,
    val bills: Int = 0,
    val commitments: Int = 0,
    val settings: Boolean = false,
) {
    val total: Int get() = entries + shifts + bills + commitments + if (settings) 1 else 0
}

fun mergeReport(a: Store, b: Store): MergeReport {
    val dead = a.tomb.ids + b.tomb.ids
    val ae = a.entries.associateBy { it.id }
    val be = b.entries.associateBy { it.id }
    val asx = a.shifts.associateBy { it.id }
    val bsx = b.shifts.associateBy { it.id }
    val aber = a.bills.associateBy { it.id }
    val bber = b.bills.associateBy { it.id }
    val entries = ae.keys.intersect(be.keys).count { id ->
        id !in dead && ae[id] != be[id] && ae[id]?.updated != be[id]?.updated
    }
    val shifts = asx.keys.intersect(bsx.keys).count { id ->
        id !in dead && asx[id] != bsx[id] && asx[id]?.updated != bsx[id]?.updated
    }
    val bills = aber.keys.intersect(bber.keys).count { id ->
        aber[id] != bber[id] && aber[id]?.updated != bber[id]?.updated
    }
    val acm = a.commitments.associateBy { it.id }
    val bcm = b.commitments.associateBy { it.id }
    val commitments = acm.keys.intersect(bcm.keys).count { id ->
        acm[id] != bcm[id] && acm[id]?.updated != bcm[id]?.updated
    }
    val settings = a.settings != b.settings
    return MergeReport(entries, shifts, bills, commitments, settings)
}
