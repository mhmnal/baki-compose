package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MoreMoneyTab(
    repo: BakiRepo,
    snackbar: SnackbarHostState,
    onEditBudgets: () -> Unit,
    onOpenWeek: () -> Unit,
    onPayouts: (Shift) -> Unit,
    onOpenOdometer: () -> Unit,
    onCreateBackup: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var linkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var editingBill by remember { mutableStateOf<Bill?>(null) }
    var addingBill by remember { mutableStateOf(false) }
    var unlinkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var historyOpen by remember { mutableStateOf(false) }
    var statementHistoryOpen by remember { mutableStateOf(false) }
    var dataHealthOpen by remember { mutableStateOf(false) }

    fun autoBillPayment(bill: Bill, period: String): Boolean {
        val p = Bills.payment(repo.store, bill, period) ?: return false
        return repo.store.entries.firstOrNull { it.id == p.entryId }?.note == "${bill.name} · $period"
    }

    fun offerBillUndo(message: String, items: List<Triple<String, String, Boolean>>) {
        if (items.isEmpty()) return
        scope.launch {
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) {
                items.forEach { (billId, period, auto) -> repo.undoBillPayment(billId, period, auto) }
            }
        }
    }

    val portableBackup = remember(repo.config.lastBackupAt) { PlatformEffects.portableBackupExists() }
    val healthReport = remember(
        repo.store,
        repo.config.lastBackupAt,
        repo.config.lastBackupEntries,
        repo.config.lastBackupShifts,
        repo.config.lastBackupStatements,
        repo.config.serverUrl,
        portableBackup,
    ) {
        dataHealth(
            repo.store,
            repo.config.lastBackupAt,
            repo.config.lastBackupEntries,
            lastBackupShifts = repo.config.lastBackupShifts,
            lastBackupStatements = repo.config.lastBackupStatements,
            lastBackupCommitments = repo.config.lastBackupCommitments,
            portableBackupExists = portableBackup,
            serverSyncConfigured = repo.config.serverUrl.isNotBlank(),
        )
    }
    DataHealthCard(healthReport, onOpen = { dataHealthOpen = true })
    if (healthReport.hasIssues) Spacer(Modifier.height(Space.l))
    if (dataHealthOpen) {
        DataHealthSheet(
            report = healthReport,
            onPayout = { dataHealthOpen = false; onPayouts(it) },
            onEditBill = { dataHealthOpen = false; editingBill = it },
            onOdometer = { dataHealthOpen = false; onOpenOdometer() },
            onBackup = { dataHealthOpen = false; onCreateBackup() },
            onOpenWeek = { dataHealthOpen = false; onOpenWeek() },
            onDismiss = { dataHealthOpen = false },
        )
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionTitle("Bills") }
        if (repo.store.bills.isEmpty() && !repo.readOnly) {
            TextButton(onClick = { addingBill = true }) { Text("Add", color = scheme.primary, style = MaterialTheme.typography.labelLarge) }
        }
    }
    Spacer(Modifier.height(Space.xs))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        val current = Bills.monthPeriod(todayIso())
        val target = Bills.nextOpenMonth(repo.store, current)
        val committed = Bills.due(repo.store, current)
        val covered = committed.count { Bills.isCovered(repo.store, it, Bills.periodOf(it, current)) }
        if (repo.store.bills.isEmpty()) {
            BlankLedger(
                stamp = "No bills",
                title = "No bills loaded yet",
                hint = if (repo.readOnly) "Bills sync from the server. Tap the status pill above to sync."
                else "Add a recurring bill or tap the status pill above to sync.",
            )
        } else {
            val committedTotal = Bills.committed(repo.store, current)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${monthLabel(current)} · RM ${rm(committedTotal)} committed",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "$covered of ${committed.size} covered · average RM ${rm(Bills.averageMonthly(repo.store))}/month incl. annual",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                TextButton(onClick = { historyOpen = true }) { Text("History", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
                if (!repo.readOnly) {
                    TextButton(onClick = { addingBill = true }) { Text("Add", color = scheme.primary, style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
        if (repo.store.bills.isNotEmpty()) {
            Text(
                "Cover before month end; covered months roll to the next.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(Space.m))
        ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            committed.forEachIndexed { index, bill ->
                val period = Bills.periodOf(bill, current)
                val isPaid = Bills.isCovered(repo.store, bill, period)
                val stackBill = LocalDensity.current.fontScale >= 1.3f
                val billActions: @Composable () -> Unit = {
                    if (isPaid) {
                        Box(
                            Modifier.heightIn(min = Control.primary).clickable { unlinkTarget = bill to period },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "covered ${Bills.paidOn(repo.store, bill, period) ?: ""}",
                                color = scheme.tertiary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            FilledTonalButton(
                                enabled = !repo.readOnly,
                                onClick = {
                                    scope.launch {
                                        if (repo.payBill(bill.id, period)) {
                                            offerBillUndo(
                                                "Marked ${bill.name} paid",
                                                listOf(Triple(bill.id, period, autoBillPayment(bill, period))),
                                            )
                                        } else {
                                            ActionFeedback.show("Could not mark paid — check writes and sync")
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("bill-mark-paid-${bill.id}"),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                ),
                            ) { Text("Mark paid") }
                            TextButton(
                                enabled = !repo.readOnly,
                                onClick = { linkTarget = bill to period },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Link") }
                        }
                    }
                }
                Surface(
                    shape = GroupTokens.itemShape(index, committed.size),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                        if (stackBill) {
                            Column(Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().heightIn(min = Control.primary).clickable { editingBill = bill }) {
                                    Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "RM ${rm(bill.amount)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                billActions()
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f).heightIn(min = Control.primary).clickable { editingBill = bill },
                                ) {
                                    Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "RM ${rm(bill.amount)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                billActions()
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.s))
        if (repo.readOnly) {
            Text(
                "Read-only mode. Enable writes in More → App to mark bills paid.",
                color = scheme.secondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Space.s))
        }
        if (repo.store.bills.isNotEmpty()) FilledTonalButton(
            onClick = {
                scope.launch {
                    val pending = Bills.unpaid(repo.store, target).map { it.id to Bills.periodOf(it, target) }
                    val n = repo.settleBills(target)
                    if (n > 0) offerBillUndo("Settled $n bill${if (n == 1) "" else "s"}", pending.map { Triple(it.first, it.second, true) })
                }
            },
            enabled = !repo.readOnly && Bills.unpaid(repo.store, target).isNotEmpty(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            ),
        ) { Text("Settle all for ${monthLabel(target)}") }

        // optional goals: only when the month actually leaves something over
        val net = monthTotals(repo.store, current).net
        repo.store.bills.filter { it.optional }.forEach { bill ->
            Spacer(Modifier.height(Space.m))
            val paid = Bills.isCovered(repo.store, bill, Bills.periodOf(bill, current))
            Text(
                "leftover this month: RM ${rm(net)}",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
            if (paid) {
                Text("${bill.name} covered", color = bakiSuccessColor(), style = MaterialTheme.typography.bodyMedium)
            } else {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val period = Bills.periodOf(bill, current)
                            if (repo.payBill(bill.id, period)) {
                                offerBillUndo("Marked ${bill.name} paid", listOf(Triple(bill.id, period, autoBillPayment(bill, period))))
                            }
                        }
                    },
                    enabled = !repo.readOnly && net >= bill.amount,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    ),
                ) { Text("Pay ${bill.name} · RM ${rm(bill.amount)}") }
            }
        }
    }

    if (historyOpen) {
        val rows = Bills.history(repo.store)
        BakiAlertDialog(
            onDismissRequest = { historyOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { BakiDialogHeader("Bill payments", "settle the month", "✓") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    if (rows.isEmpty()) {
                        Text("Nothing paid yet. Marking a bill paid records a payment here.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    rows.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${p.billName} · ${p.period}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "paid ${p.paidAt}" +
                                        when {
                                            !p.active -> " · unlinked"
                                            !p.entryExists -> " · expense deleted"
                                            else -> ""
                                        },
                                    color = if (p.active && p.entryExists) scheme.onSurfaceVariant else scheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Text("RM ${rm(p.amount)}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                            if (p.entryExists) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            if (repo.deleteEntry(p.entryId)) {
                                                historyOpen = false
                                                ActionFeedback.show("Deleted ${p.billName} expense")
                                            } else {
                                                ActionFeedback.show("Could not delete — enable Allow writes")
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = Space.xs),
                                ) { Text("Delete", color = scheme.error, style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("Close") } },
        )
    }

    unlinkTarget?.let { (bill, period) ->
        val link = Bills.payment(repo.store, bill, period)
        BakiAlertDialog(
            onDismissRequest = { unlinkTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { BakiDialogHeader("Unlink ${bill.name} · $period", "keep the ledger honest", "−") },
            text = {
                Text(
                    "Only the covered mark is removed. The RM ${rm(link?.amount ?: bill.amount)} expense stays in your ledger.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !repo.readOnly,
                    onClick = {
                        scope.launch {
                            val ok = repo.unlinkBillPayment(bill.id, period)
                            if (!ok) ActionFeedback.show("Could not unlink — enable Allow writes")
                        }
                        unlinkTarget = null
                    },
                ) { Text("Unlink", color = if (repo.readOnly) scheme.onSurfaceVariant else scheme.error) }
            },
            dismissButton = { TextButton(onClick = { unlinkTarget = null }) { Text("Cancel") } },
        )
    }

    if (addingBill || editingBill != null) {
        val existing = editingBill
        BillEditorDialog(
            existing = existing,
            categories = repo.store.settings.cats.catsOut.filterNot { isDerivedCategory(it.id) },
            scheme = scheme,
            canDelete = existing != null && !repo.readOnly,
            onSave = { bill ->
                scope.launch {
                    val ok = repo.saveBill(bill)
                    if (!ok) ActionFeedback.show("Could not save bill — enable Allow writes")
                }
                addingBill = false
                editingBill = null
            },
            onDelete = {
                existing?.let { b -> scope.launch { repo.deleteBill(b.id) } }
                editingBill = null
            },
            onDismiss = { addingBill = false; editingBill = null },
        )
    }

    linkTarget?.let { (bill, period) ->
        val candidates = Bills.linkCandidates(repo.store, bill, period)
        BakiAlertDialog(
            onDismissRequest = { linkTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { BakiDialogHeader("Link ${bill.name} · $period", "attach a payment", "+") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    if (candidates.isEmpty()) {
                        Text(
                            "No entry in that month matches this bill's amount or category. Use Mark paid to record a new one.",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text("Choose the entry that already paid this bill:", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        candidates.take(6).forEach { entry ->
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        repo.linkBillPayment(bill.id, period, entry.id)
                                        linkTarget = null
                                    }
                                },
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text(
                                    "${entry.date} · RM ${rm(entry.amount)} · ${entry.note.ifBlank { entry.cat }}",
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linkTarget = null }) { Text("Cancel") } },
        )
    }

    Spacer(Modifier.height(Space.l))
    SectionTitle("Weekly statement")
    Spacer(Modifier.height(Space.s))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
        if (repo.store.statements.isEmpty()) {
            BlankLedger(
                stamp = "No statements",
                title = "No weekly statement on file",
                hint = "Import the weekly PDF to reconcile income and insurance.",
            )
        } else {
            Text("Import another weekly PDF", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
            Text(
                "Use the PDF to reconcile income and insurance.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(Space.m))
        var importMsg by remember { mutableStateOf<String?>(null) }
        val pickStatement = rememberStatementImport { files ->
            if (files.isNullOrEmpty()) return@rememberStatementImport
            scope.launch {
                var imported = 0
                var skipped = 0
                var conflicts = 0
                var duplicates = 0
                var blocked = 0
                files.forEach { bytes ->
                    val parsed = withContext(Dispatchers.Default) {
                        PdfText.extract(bytes)?.let { StatementParse.parse(it) }
                    }
                    if (parsed == null) skipped++ else {
                        when (stageStatementImport(repo, parsed)) {
                            StatementImportOutcome.IMPORTED -> {
                                StatementReview.pendingWeek = parsed.weekStart
                                imported++
                            }
                            StatementImportOutcome.ALREADY -> {
                                StatementReview.pendingWeek = parsed.weekStart
                                duplicates++
                            }
                            StatementImportOutcome.CONFLICT -> conflicts++
                            StatementImportOutcome.BLOCKED -> blocked++
                        }
                    }
                }
                importMsg = when {
                    blocked > 0 && imported == 0 && conflicts == 0 -> "Could not import — enable Allow writes."
                    imported == 0 && conflicts == 0 && duplicates == 0 -> "None of those looked like Grab statements."
                    conflicts > 0 -> "Imported $imported · needs replace $conflicts · already imported $duplicates · skipped $skipped."
                    duplicates > 0 -> "Imported $imported · already imported $duplicates · skipped $skipped."
                    skipped == 0 -> "Imported $imported statement${if (imported == 1) "" else "s"}."
                    else -> "Imported $imported · skipped $skipped."
                }
            }
        }
        FilledTonalButton(
            onClick = { pickStatement() },
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
            ),
        ) { Text("Import statement PDFs", style = MaterialTheme.typography.labelLargeEmphasized) }
        Spacer(Modifier.height(Space.xs))
        val weeks = repo.store.statements.size
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (weeks == 1) "1 week on file" else "$weeks weeks on file",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
            if (weeks > 0) {
                TextButton(onClick = { statementHistoryOpen = true }, contentPadding = PaddingValues(0.dp)) {
                    Text(" · View all weeks", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        importMsg?.let {
            Spacer(Modifier.height(Space.s))
            Text(it, color = if (it.startsWith("Imported")) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        val latest = repo.store.statements.values.maxByOrNull { it.weekStart }
        if (latest != null) {
            Spacer(Modifier.height(Space.m))
            Text(
                latest.rangeText.ifBlank { latest.weekStart },
                color = scheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                "income RM ${rm(latest.incomeCents)} · deductions RM ${rm(latest.deductionsCents)} · weekly RM ${rm(latest.weeklyCents)}",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            )
            val check = statementCheck(repo.store, latest)
            val gapCents = check.totalLoggedGross - latest.incomeCents
            if (!check.hasLoggedActivity) {
                Text(
                    "no shifts or standalone earnings logged for this week (Grab RM ${rm(latest.incomeCents)})",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            } else {
                val countNote = if (check.standaloneCount > 0) "${check.loggedShifts} shifts + ${check.standaloneCount} standalone" else "${check.loggedShifts} shifts"
                Text(
                    "logged $countNote · RM ${rm(check.totalLoggedGross)} · Grab RM ${rm(latest.incomeCents)} · gap RM ${rm(gapCents)}",
                    color = if (abs(gapCents) < 100L) scheme.tertiary else scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
            }
            Text(
                when {
                    !check.insuranceKnown -> "insurance: statement count not recorded — re-import the PDF"
                    check.insuranceMatches -> "insurance: ${check.statementInsurance} charges match"
                    else -> "insurance: app ${check.appInsurance} vs statement ${check.statementInsurance} — check the cover rule"
                },
                color = if (check.insuranceKnown && check.insuranceMatches) scheme.tertiary else scheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) "statement reconciled"
                else "statement not reconciled · open history to review",
                color = if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) scheme.tertiary else scheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    SectionTitle("Categories")
    Spacer(Modifier.height(Space.s))
    CategoriesCard(repo, editable = !repo.readOnly)
    Spacer(Modifier.height(Space.l))
    SectionTitle("Budgets")
    Spacer(Modifier.height(Space.s))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
        Text("Monthly limits", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        val n = repo.store.settings.budgets.size
        Text(
            if (n == 0) "none set — add caps for food, fuel, tolls"
            else "$n categories capped · shown on Spending",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = { onEditBudgets() },
            enabled = !repo.readOnly,
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
            shape = CircleShape,
        ) { Text("Set limits") }
    }

    if (statementHistoryOpen) {
        StatementHistorySheet(repo = repo, onDismiss = { statementHistoryOpen = false })
    }
}

@Composable
private fun BillEditorDialog(
    existing: Bill?,
    categories: List<Cat>,
    scheme: ColorScheme,
    canDelete: Boolean,
    onSave: (Bill) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amountDigits by remember { mutableStateOf(existing?.amount?.let(::centsDigits).orEmpty()) }
    var annual by remember { mutableStateOf(existing?.cadence == "annual") }
    var category by remember { mutableStateOf(existing?.category ?: categories.firstOrNull()?.id ?: "other") }
    var optional by remember { mutableStateOf(existing?.optional ?: false) }
    var anchor by remember { mutableStateOf(existing?.anchorMonth?.toString() ?: "1") }
    var dueDay by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    TextButton(onClick = onDelete, enabled = canDelete) {
                        Text("Delete", color = if (canDelete) scheme.error else scheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = name.isNotBlank() && centsFromDigits(amountDigits) > 0L,
                    onClick = {
                        val cents = centsFromDigits(amountDigits)
                        onSave(
                            Bill(
                                id = existing?.id ?: "",
                                name = name,
                                amount = cents,
                                cadence = if (annual) "annual" else "monthly",
                                category = category,
                                optional = optional,
                                anchorMonth = if (annual) anchor.toIntOrNull()?.coerceIn(1, 12) ?: 1 else null,
                                dueDay = dueDay.toIntOrNull()?.takeIf { it in 1..31 },
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Save bill", fontWeight = FontWeight.Bold) }
            }
        },
    ) {
        BakiDialogHeader(if (existing == null) "New bill" else "Edit bill", "recurring money", "▣")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
            colors = bakiFieldColorsPublic(),
        )
        CentsField(
            digits = amountDigits,
            onDigitsChange = { amountDigits = it },
            label = "Amount RM",
            prefix = "",
            colors = bakiFieldColorsPublic(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Monthly", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            BakiSwitch(checked = annual, onCheckedChange = { annual = it })
            Text("Annual", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
        }
        if (annual) {
            OutlinedTextField(
                value = anchor,
                onValueChange = { anchor = it.filter { c -> c.isDigit() }.take(2) },
                singleLine = true,
                label = { Text("Renews in month (1-12)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                colors = bakiFieldColorsPublic(),
            )
        }
        OutlinedTextField(
            value = dueDay,
            onValueChange = { dueDay = it.filter { c -> c.isDigit() }.take(2) },
            singleLine = true,
            label = { Text("Due day (optional, 1-31)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            colors = bakiFieldColorsPublic(),
        )
        Text("Category", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            categories.forEach { c ->
                val on = c.id == category
                val chipShape = morphChipShape(on)
                Box(
                    Modifier.clip(chipShape)
                        .background(if (on) scheme.primaryContainer else scheme.surfaceContainerLow)
                        .clickable { category = c.id }
                        .padding(horizontal = Space.m, vertical = Space.xs),
                ) {
                    Text(c.name, color = if (on) scheme.onPrimaryContainer else scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Optional (pay from leftovers)", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            BakiSwitch(checked = optional, onCheckedChange = { optional = it })
        }
    }
}
