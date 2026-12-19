package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PayoutGap(val shift: Shift, val gapCents: Long)

data class DataHealthReport(
    val payoutGaps: List<PayoutGap>,
    val missingDueBills: List<Bill>,
    val inactiveBills: List<Bill>,
    val overdueCommitments: List<Commitment> = emptyList(),
    val staleCommitments: List<Commitment> = emptyList(),
    val odometerFills: Int,
    val fuelFills: Int,
    val backupAt: Long?,
    val backupAgeDays: Long?,
    val backupBehindEntries: Boolean,
    val backupFileMissing: Boolean = false,
    val openWeek: WeekOption?,
    val weekVariances: List<WeekCloseView>,
    val coverMismatches: List<StatementCheck> = emptyList(),
) {
    val payoutGapTotal: Long get() = payoutGaps.sumOf { it.gapCents }
    val needsOdometer: Boolean get() = fuelFills > 0 && odometerFills < 2
    val backupStale: Boolean get() = backupAt == null || backupFileMissing || (backupAgeDays ?: 0) >= 7 || backupBehindEntries
    val issueCount: Int get() = payoutGaps.size + missingDueBills.size + inactiveBills.size +
        overdueCommitments.size + staleCommitments.size +
        (if (needsOdometer) 1 else 0) + (if (backupStale) 1 else 0) +
        (if (openWeek != null) 1 else 0) + weekVariances.size + coverMismatches.size

    val hasIssues: Boolean get() = issueCount > 0
}

/** Facts that need review; this is deliberately not a score or a judgement. */
fun dataHealth(
    store: Store,
    lastBackupAt: Long?,
    lastBackupEntries: Int,
    lastBackupShifts: Int = store.shifts.size,
    lastBackupStatements: Int = store.statements.size,
    lastBackupCommitments: Int = store.commitments.count { it.active },
    now: Long = nowMillis(),
    today: String = todayIso(),
    portableBackupExists: Boolean = true,
): DataHealthReport {
    val gaps = store.shifts
        .mapNotNull { shift ->
            val received = shift.payouts.sumOf { it.c }
            val gap = (shift.gross + shift.incentive - received).coerceAtLeast(0)
            if (gap > 0) PayoutGap(shift, gap) else null
        }
        .sortedByDescending { it.shift.date }

    val missingDue = store.bills
        .filter { it.active && !it.optional && it.cadence != "annual" && it.dueDay == null }
        .sortedBy { it.name }

    val paymentsByBill = store.billPayments.groupBy { it.billId }
    val overdueCommitments = Commitments.active(store)
        .filter { it.dueDate < today && !Commitments.isPaid(store, it) }
        .sortedBy { it.dueDate }
    val staleCommitments = Commitments.active(store)
        .filter { it.paidAt.isNotBlank() && !Commitments.isPaid(store, it) }
    val inactive = store.bills
        .filter { bill ->
            if (!bill.active) return@filter false
            val links = paymentsByBill[bill.id].orEmpty()
            links.isNotEmpty() && links.none { it.active }
        }
        .sortedBy { it.name }

    val fuel = store.entries.filter { isFuelCat(it.cat) }
    val odometerFuel = fuel.count { (it.odo ?: 0) > 0 }

    val backupFileMissing = lastBackupAt != null && !portableBackupExists
    val backupAge = lastBackupAt?.takeIf { portableBackupExists }?.let { ((now - it) / 86_400_000).coerceAtLeast(0) }
    val backupBehind = lastBackupAt != null && (
        lastBackupEntries < store.entries.size ||
            lastBackupShifts < store.shifts.size ||
            lastBackupStatements < store.statements.size ||
            lastBackupCommitments < store.commitments.count { it.active }
        )

    val currentWeek = weekStartOf(today)
    // Only flag completed past weeks as open so Monday morning doesn't raise a false alarm.
    val open = weekOptions(store, today).firstOrNull { it.weekStart < currentWeek && !it.isClosed && it.shiftCount > 0 }
    val variances = store.weekCloses.keys
        .filter { store.weekCloses[it]?.closedAt?.isNotBlank() == true }
        .sortedDescending()
        .mapNotNull { week ->
            val view = weekCloseView(store, week)
            if ((view.cashVariance ?: 0L) != 0L) view else null
        }

    val coverMismatches = store.statements.values
        .sortedByDescending { it.weekStart }
        .map { statementCheck(store, it) }
        .filter { it.insuranceKnown && !it.insuranceMatches }

    return DataHealthReport(
        payoutGaps = gaps,
        missingDueBills = missingDue,
        inactiveBills = inactive,
        overdueCommitments = overdueCommitments,
        staleCommitments = staleCommitments,
        odometerFills = odometerFuel,
        fuelFills = fuel.size,
        backupAt = lastBackupAt,
        backupAgeDays = backupAge,
        backupBehindEntries = backupBehind,
        backupFileMissing = backupFileMissing,
        openWeek = open,
        weekVariances = variances,
        coverMismatches = coverMismatches,
    )
}

@Composable
fun DataHealthCard(report: DataHealthReport, onOpen: () -> Unit) {
    if (!report.hasIssues) return
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                val largeType = LocalDensity.current.fontScale >= 1.3f
                if (largeType) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        PhoneSectionLabel("data health", color = scheme.primary)
                        BakiStamp("${report.issueCount} OPEN", tone = StampTone.Outline)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhoneSectionLabel("data health", color = scheme.primary, modifier = Modifier.weight(1f))
                        BakiStamp("${report.issueCount} OPEN", tone = StampTone.Outline)
                    }
                }
                if (report.payoutGaps.isNotEmpty()) {
                    Text(
                        "Payout gap · RM ${rm(report.payoutGapTotal)}",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                val detail = buildList {
                    if (report.missingDueBills.isNotEmpty()) add("${report.missingDueBills.size} bill${if (report.missingDueBills.size == 1) "" else "s"} missing a due day")
                    if (report.overdueCommitments.isNotEmpty()) add("${report.overdueCommitments.size} overdue commitment${if (report.overdueCommitments.size == 1) "" else "s"}")
                    if (report.staleCommitments.isNotEmpty()) add("${report.staleCommitments.size} paid commitment${if (report.staleCommitments.size == 1) "" else "s"} missing its expense")
                    if (report.needsOdometer) add("${report.odometerFills} of ${report.fuelFills} fuel fills have an odometer")
                    if (report.backupStale) add(
                        when {
                            report.backupFileMissing -> "backup file not found in Downloads"
                            else -> "backup is ${report.backupAgeDays?.let { "${it}d old" } ?: "missing"}"
                        },
                    )
                    if (report.openWeek != null) add("week ${report.openWeek.weekStart} is open")
                    if (report.weekVariances.isNotEmpty()) add("week close differs from statement")
                    if (report.inactiveBills.isNotEmpty()) add("${report.inactiveBills.size} inactive bill link${if (report.inactiveBills.size == 1) "" else "s"}")
                    if (report.coverMismatches.isNotEmpty()) add("${report.coverMismatches.size} Grab cover mismatch${if (report.coverMismatches.size == 1) "" else "es"}")
                }
                if (detail.isNotEmpty()) {
                    Text(detail.joinToString(" · "), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = onOpen,
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.height(48.dp),
        ) { Text("Review", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
    }
}

@Composable
fun DataHealthSheet(
    report: DataHealthReport,
    onPayout: (Shift) -> Unit,
    onEditBill: (Bill) -> Unit,
    onOdometer: () -> Unit,
    onBackup: () -> Unit,
    onOpenWeek: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BakiSheet(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(scheme.tertiaryContainer, MaterialTheme.shapes.extraSmall),
                contentAlignment = Alignment.Center,
            ) { Text("!", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) }
            Spacer(Modifier.width(Space.m))
            Column {
                PhoneSectionLabel("data health")
                Text("What still needs a look", color = scheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
        Text("These are incomplete records, not errors. Each one has a direct next step.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.s))

        if (!report.hasIssues) {
            Text("Nothing needs a look right now.", color = scheme.tertiary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            return@BakiSheet
        }

        if (report.payoutGaps.isNotEmpty()) {
            HealthSection("PAYOUT GAPS", "RM ${rm(report.payoutGapTotal)} across ${report.payoutGaps.size} shift${if (report.payoutGaps.size == 1) "" else "s"}")
            report.payoutGaps.take(5).forEach { gap ->
                HealthRow(
                    title = "${prettyDate(gap.shift.date)} · ${gap.shift.start}",
                    sub = "RM ${rm(gap.gapCents)} not recorded as received",
                    action = "Payouts",
                    onAction = { onPayout(gap.shift) },
                )
            }
        }

        if (report.missingDueBills.isNotEmpty()) {
            HealthSection("BILLS MISSING A DUE DAY", "${report.missingDueBills.size} bill${if (report.missingDueBills.size == 1) "" else "s"}")
            report.missingDueBills.forEach { bill ->
                HealthRow(bill.name, "Set a due day so the month can show it", "Edit", { onEditBill(bill) })
            }
        }

        if (report.inactiveBills.isNotEmpty()) {
            HealthSection("INACTIVE BILL LINKS", "${report.inactiveBills.size} bill${if (report.inactiveBills.size == 1) "" else "s"}")
            report.inactiveBills.forEach { bill ->
                HealthRow(bill.name, "No active payment link", "Edit") { onEditBill(bill) }
            }
        }

        if (report.needsOdometer) {
            HealthSection("ODOMETER COVERAGE", "${report.odometerFills} of ${report.fuelFills} fuel fills")
            HealthRow(
                "Measured km/L is waiting",
                "Two fuel fills with a dashboard reading unlock it",
                "Add reading",
                onOdometer,
            )
        }

        if (report.backupStale) {
            HealthSection(
                "BACKUP",
                when {
                    report.backupAt == null -> "none yet"
                    report.backupFileMissing -> "file missing"
                    else -> report.backupAgeDays?.let { "${it}d old" } ?: "file missing"
                },
            )
            HealthRow(
                "Portable backup",
                when {
                    report.backupFileMissing -> "The last export is no longer on this device"
                    report.backupBehindEntries -> "Newer ledger records are not in the last backup"
                    else -> "Create a fresh encrypted copy"
                },
                "Backup now",
                onBackup,
            )
        }

        if (report.openWeek != null) {
            HealthSection("OPEN WEEK", report.openWeek.weekStart)
            HealthRow("This week is still open", "Close it with the payout actually received", "Open week", onOpenWeek)
        }

        if (report.overdueCommitments.isNotEmpty()) {
            HealthSection("OVERDUE COMMITMENTS", "${report.overdueCommitments.size} due")
            report.overdueCommitments.take(5).forEach { c ->
                HealthRow(c.name, "Due ${c.dueDate} · RM ${rm(c.amount)}", "Open", onOpenWeek)
            }
        }

        if (report.staleCommitments.isNotEmpty()) {
            HealthSection("STALE COMMITMENT LINKS", "${report.staleCommitments.size} missing expense")
            report.staleCommitments.take(5).forEach { c ->
                HealthRow(c.name, "Marked paid but linked expense is gone", "Review", onOpenWeek)
            }
        }

        if (report.coverMismatches.isNotEmpty()) {
            HealthSection("GRAB COVER MISMATCH", "${report.coverMismatches.size} week${if (report.coverMismatches.size == 1) "" else "s"}")
            report.coverMismatches.take(3).forEach { chk ->
                HealthRow(
                    "App ${chk.appInsurance} vs statement ${chk.statementInsurance}",
                    "Check shift start times or cover clock anchor",
                    "Open week",
                    onOpenWeek,
                )
            }
        }

        report.weekVariances.take(3).forEach { view ->
            HealthSection("WEEK CLOSE VARIANCE", "week of ${view.weekStart}")
            HealthRow(
                "Received RM ${rm(view.received)}",
                "Statement weekly RM ${rm(view.statement?.weekly ?: 0.0)} · difference RM ${rm(kotlin.math.abs(view.cashVariance ?: 0L))}",
                "Open week",
                onOpenWeek,
            )
        }
    }
}

@Composable
private fun HealthSection(title: String, detail: String) {
    Spacer(Modifier.height(Space.s))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun HealthRow(title: String, sub: String, action: String?, onAction: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
            Text(sub, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (action != null) {
            TextButton(onClick = onAction, modifier = Modifier.height(48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.s)) {
                Text(action, color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
