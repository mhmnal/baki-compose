package app.baki

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** Forward-looking money hub: Safe to Spend, Savings Goals, Monthly Bills, and Reserves & Caps. */
@Composable
fun PlanScreen(
    repo: BakiRepo,
    store: Store,
    month: String,
    onOpenCategory: ((String) -> Unit)? = null,
    onOpenUnpaidShifts: (() -> Unit)? = null,
    onManageBills: () -> Unit = {},
    onEditCaps: (() -> Unit)? = null,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    bottomInset: Dp = 188.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val allTimeCash = remember(store) { cashTruth(store, null) }
    val fundAccounts = remember(store, month) { reservesAndCaps(store, month) }
    val bills = remember(store, month) { Bills.due(store, month).sortedBy { it.dueDay ?: 99 } }
    val goals = store.settings.goals

    val unpaidBillsCents = remember(store, bills, month) {
        bills.sumOf { bill ->
            val period = Bills.periodOf(bill, month)
            if (Bills.isCovered(store, bill, period)) 0L else bill.amount
        }
    }
    val goalsSavedCents = remember(goals) { goals.sumOf { it.savedCents } }
    val unpaidCommitmentsCents = remember(store, month) { Commitments.unpaidTotal(store, month) }
    val unpaidObligationsCents = unpaidBillsCents + unpaidCommitmentsCents
    val reservedSavingsCents = remember(fundAccounts) { totalReservedSavingsCents(fundAccounts) }
    val deductReserves = store.settings.deductReservesFromSafeToSpend
    val deductedReservesCents = if (deductReserves) reservedSavingsCents else 0L
    val anchoredCashCents = allTimeCash.cashNet + store.settings.cashOffsetCents
    val safeToSpendCents = anchoredCashCents - unpaidObligationsCents - goalsSavedCents - deductedReservesCents

    var managingFund by remember { mutableStateOf<String?>(null) }
    var addingFund by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var addingGoal by remember { mutableStateOf(false) }
    var editingCashAnchor by remember { mutableStateOf(false) }
    var settlingBill by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var settlingCommitment by remember { mutableStateOf<Commitment?>(null) }
    var addingCommitment by remember { mutableStateOf(false) }

    val largeText = LocalDensity.current.fontScale >= 1.3f
    val reduceMotion = LocalReducedMotion.current
    val safeMood = if (safeToSpendCents < 0L) BloomMood.NEGATIVE else BloomMood.NORMAL

    M3eContractingHeroScaffold(
        listState = listState,
        resetKey = month,
        compactLabel = "Safe to spend",
        compactCents = safeToSpendCents,
        expandedHero = {
            Column(Modifier.fillMaxWidth()) {
                PhoneSectionLabel("safe to spend")
                Spacer(Modifier.height(Space.xs))
                BakiCoverBoard(
                    modifier = Modifier.fillMaxWidth(),
                    bloom = BloomKind.VAULT,
                    mood = safeMood,
                    sharedKey = "baki-money-hero",
                ) {
                    val board = LocalBakiBoard.current
                    HeroAmount(
                        cents = safeToSpendCents,
                        reducedMotion = reduceMotion,
                        fontFamily = bakiDisplayVariableFontFamily(800, heroDigitWidthFor(safeToSpendCents), opticalSize = 96f),
                        currencyFontFamily = bakiDisplayVariableFontFamily(400, 100f, opticalSize = 36f),
                        decimalFontFamily = bakiDisplayVariableFontFamily(550, 100f, opticalSize = 48f),
                        ink = board.ink,
                        decimalInk = board.ink.copy(alpha = 0.94f),
                        largeText = largeText,
                        height = if (largeText) null else 204.dp,
                        description = "Safe to spend RM ${rm(safeToSpendCents)}",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { heroScrollMod ->
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth().then(heroScrollMod).padding(horizontal = Space.l).testTag("plan-list"),
        verticalArrangement = Arrangement.spacedBy(Space.s),
        contentPadding = PaddingValues(top = Space.xs, bottom = bottomInset),
    ) {
        item(key = "plan-summary-strip", contentType = "strip") {
            Column(Modifier.fillMaxWidth()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainerLow,
                    border = bakiGlassBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val cashLabel = if (repo.readOnly) "CASH" else "CASH ✎"
                    val openCashAnchor = {
                        PlatformEffects.haptic(Haptic.Tick)
                        editingCashAnchor = true
                    }
                    if (largeText) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            PlanStripCell(
                                cashLabel,
                                "RM ${rm(anchoredCashCents)}",
                                scheme.onSurface,
                                Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(enabled = !repo.readOnly, onClick = openCashAnchor)
                                    .padding(vertical = Space.xs),
                            )
                            PlanStripCell("BILLS LEFT", "RM ${rm(unpaidObligationsCents)}", if (unpaidObligationsCents > 0L) scheme.secondary else bakiSuccessColor())
                            PlanStripCell("GOALS", "RM ${rm(goalsSavedCents)}", scheme.primary)
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlanStripCell(
                                cashLabel,
                                "RM ${rm(anchoredCashCents)}",
                                scheme.onSurface,
                                Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(enabled = !repo.readOnly, onClick = openCashAnchor)
                                    .padding(vertical = Space.xs),
                            )
                            Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                            PlanStripCell("BILLS LEFT", "RM ${rm(unpaidObligationsCents)}", if (unpaidObligationsCents > 0L) scheme.secondary else bakiSuccessColor(), Modifier.weight(1f))
                            Text("−", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                            PlanStripCell("GOALS", "RM ${rm(goalsSavedCents)}", scheme.primary, Modifier.weight(1f))
                        }
                    }
                    if (deductReserves && deductedReservesCents > 0L) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "− RM ${rm(deductedReservesCents)} held back in Reserved funds",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.xs))
                CashTruthBridge(
                    truth = allTimeCash,
                    modifier = Modifier.fillMaxWidth(),
                    cashCents = anchoredCashCents,
                    anchorOffsetCents = store.settings.cashOffsetCents,
                    anchoredOn = store.settings.cashAnchoredOn,
                    onClickUnpaid = if (allTimeCash.unpaid > 0L) onOpenUnpaidShifts else null,
                )
                val reassurance = unpaidPayoutReassurance(safeToSpendCents, allTimeCash.unpaid)
                if (allTimeCash.unpaid > 0L) {
                    var confirmBatchClear by remember { mutableStateOf(false) }
                    Spacer(Modifier.height(Space.xs))
                    Surface(
                        onClick = {
                            PlatformEffects.haptic(Haptic.SegmentTick)
                            onOpenUnpaidShifts?.invoke()
                        },
                        enabled = onOpenUnpaidShifts != null,
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.s),
                        ) {
                            Text(
                                reassurance ?: "RM ${rm(allTimeCash.unpaid)} in unpaid Grab shift payouts waiting to clear.",
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            if (!repo.readOnly) {
                                TextButton(
                                    onClick = {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        confirmBatchClear = true
                                    },
                                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                                ) {
                                    Text(
                                        "Mark paid",
                                        color = scheme.primary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            } else if (onOpenUnpaidShifts != null) {
                                Text(
                                    "View shifts",
                                    color = scheme.primary,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                    if (confirmBatchClear) {
                        BakiAlertDialog(
                            onDismissRequest = { confirmBatchClear = false },
                            title = { Text("Mark all unpaid shifts paid?") },
                            text = {
                                Text(
                                    "This records the remaining RM ${rm(allTimeCash.unpaid)} payout across all unpaid shifts so your Cash on hand catches up in one tap.",
                                    color = scheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.Button(onClick = {
                                    confirmBatchClear = false
                                    scope.launch { repo.markAllUnpaidShiftsCleared() }
                                }) { Text("Mark all paid") }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmBatchClear = false }) { Text("Cancel") }
                            },
                        )
                    }
                }
            }
        }

        item(key = "plan-obligations", contentType = "plate") {
            ObligationsTimelineCard(
                store = store,
                todayIso = todayIso(),
                month = month,
                readOnly = repo.readOnly,
                onSelect = if (repo.readOnly) null else { item ->
                    when (item.kind) {
                        ObligationKind.BILL -> {
                            store.bills.firstOrNull { it.id == item.sourceId }?.let { bill ->
                                settlingBill = bill to Bills.periodOf(bill, month)
                            }
                        }
                        ObligationKind.COMMITMENT -> {
                            store.commitments.firstOrNull { it.id == item.sourceId }?.let { c ->
                                settlingCommitment = c
                            }
                        }
                    }
                },
                onAddCommitment = { addingCommitment = true },
                onManageBills = onManageBills,
                onUndoCommitment = { id -> scope.launch { repo.unpayCommitment(id) } },
                onDeleteCommitment = { id -> scope.launch { repo.deleteCommitment(id) } },
            )
        }

        item(key = "plan-goals", contentType = "plate") {
            InstrumentPlate(
                title = "Savings goals",
                trailing = if (goals.isEmpty()) "none set" else "${goals.size} active",
            ) {
                if (goals.isEmpty()) {
                    // Empty state lives in the footer action; keep the card short.
                } else {
                    val stackGoal = LocalDensity.current.fontScale >= 1.3f
                    ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
                    goals.forEachIndexed { idx, g ->
                        val target = g.targetCents.coerceAtLeast(1L)
                        val frac = (g.savedCents.toDouble() / target.toDouble()).toFloat().coerceIn(0f, 1f)
                        val barFrac by animateFloatAsState(
                            targetValue = frac,
                            animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
                            label = "goal-bar-${g.id}",
                        )
                        val remaining = (g.targetCents - g.savedCents).coerceAtLeast(0L)
                        val shiftsLeft = if (remaining > 0L && g.perShiftCents > 0L) {
                            ceil(remaining.toDouble() / g.perShiftCents.toDouble()).toInt()
                        } else 0
                        val subtitle = when {
                            remaining == 0L -> "Goal reached"
                            shiftsLeft > 0 -> "~$shiftsLeft shifts left · RM ${rm(g.perShiftCents)}/shift"
                            else -> "RM ${rm(remaining)} to go"
                        }
                        Surface(
                            shape = GroupTokens.itemShape(idx, goals.size),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { editingGoal = g }
                                .padding(horizontal = Space.m, vertical = Space.m),
                        ) {
                            if (stackGoal) {
                                Text(g.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                Text("RM ${rm(g.savedCents)} / ${rm(g.targetCents)}", color = scheme.primary, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                            } else {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(g.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Text("RM ${rm(g.savedCents)} / ${rm(g.targetCents)}", color = scheme.primary, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                                }
                            }
                            Spacer(Modifier.height(Space.xs))
                            ExpressiveGoalBar(
                                progress = barFrac,
                                color = if (remaining == 0L) bakiSuccessColor() else scheme.primary,
                            )
                            Spacer(Modifier.height(Space.xs))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                if (!repo.readOnly && remaining > 0L && g.perShiftCents > 0L) {
                                    FilledTonalButton(
                                        onClick = {
                                            PlatformEffects.haptic(Haptic.Tick)
                                            val next = (g.savedCents + g.perShiftCents).coerceAtMost(g.targetCents)
                                            scope.launch {
                                                repo.saveGoals(goals.map { if (it.id == g.id) it.copy(savedCents = next) else it })
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                        modifier = Modifier.heightIn(min = 36.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = scheme.primaryContainer,
                                            contentColor = scheme.onPrimaryContainer,
                                        ),
                                    ) {
                                        Text("+ RM ${rm(g.perShiftCents)}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                                    }
                                }
                            }
                        }
                    }
                    }
                    }
                    Spacer(Modifier.height(Space.xs))
                }
                if (!repo.readOnly) {
                    val activeGoals = goals.filter { it.savedCents < it.targetCents && it.perShiftCents > 0L }
                    val splitTotal = activeGoals.sumOf { (it.targetCents - it.savedCents).coerceAtMost(it.perShiftCents) }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (activeGoals.isNotEmpty() && splitTotal > 0L) {
                            FilledTonalButton(
                                onClick = {
                                    PlatformEffects.haptic(Haptic.Tick)
                                    val updated = goals.map { g ->
                                        if (g.savedCents < g.targetCents && g.perShiftCents > 0L) {
                                            g.copy(savedCents = (g.savedCents + g.perShiftCents).coerceAtMost(g.targetCents))
                                        } else g
                                    }
                                    scope.launch { repo.saveGoals(updated) }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ),
                            ) {
                                Text(
                                    "Split shift · +RM ${rm(splitTotal)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                        TextButton(onClick = { addingGoal = true }) {
                            Text("+ Add goal", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }

        item(key = "plan-reserved", contentType = "plate") {
            InstrumentPlate(
                "Reserved",
                if (reservedSavingsCents > 0L) "RM ${rm(reservedSavingsCents)}" else "${fundAccounts.size} funds",
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Deduct from Safe to spend",
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                if (deductReserves) {
                                    "Holding RM ${rm(reservedSavingsCents)} out of spendable cash"
                                } else {
                                    "Tracking RM ${rm(reservedSavingsCents)} without reducing Safe to spend"
                                },
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = deductReserves,
                            enabled = !repo.readOnly,
                            onCheckedChange = { on ->
                                PlatformEffects.haptic(Haptic.Tick)
                                scope.launch { repo.setDeductReservesFromSafeToSpend(on) }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(Space.s))
                UnifiedFundsSection(
                    accounts = fundAccounts,
                    store = store,
                    onManageReserve = { managingFund = it },
                    onOpenCategory = onOpenCategory,
                    onEditCaps = if (repo.readOnly) null else onEditCaps,
                    onAddFund = if (repo.readOnly) null else { { addingFund = true } },
                )
            }
        }
    }
    }

    managingFund?.let { fund ->
        ReserveSheet(
            repo = repo,
            fund = fund,
            month = month,
            onOpenCategory = onOpenCategory,
            onDismiss = { managingFund = null },
        )
    }

    if (addingFund) {
        AddReservedFundSheet(repo = repo, onDismiss = { addingFund = false })
    }

    if (addingGoal || editingGoal != null) {
        GoalDialog(
            initial = editingGoal,
            onDismiss = {
                addingGoal = false
                editingGoal = null
            },
            onSave = { saved ->
                val updated = if (editingGoal == null) {
                    goals + saved
                } else {
                    goals.map { if (it.id == saved.id) saved else it }
                }
                addingGoal = false
                editingGoal = null
                scope.launch { repo.saveGoals(updated) }
            },
            onDelete = editingGoal?.let { target ->
                {
                    addingGoal = false
                    editingGoal = null
                    scope.launch { repo.saveGoals(goals.filterNot { it.id == target.id }) }
                }
            },
        )
    }

    if (addingCommitment) {
        CommitmentDialog(
            onDismiss = { addingCommitment = false },
            onSave = { items ->
                addingCommitment = false
                scope.launch {
                    items.forEach { item ->
                        repo.addCommitment(item.name, item.amountCents, item.dueDate, item.category)
                    }
                }
            },
        )
    }

    if (editingCashAnchor) {
        CashAnchorDialog(
            rawCashCents = allTimeCash.cashNet,
            anchoredCashCents = anchoredCashCents,
            offsetCents = store.settings.cashOffsetCents,
            anchoredOn = store.settings.cashAnchoredOn,
            onDismiss = { editingCashAnchor = false },
            onSave = { actualCents ->
                editingCashAnchor = false
                scope.launch { repo.setCashAnchor(actualCents) }
            },
            onClear = {
                editingCashAnchor = false
                scope.launch { repo.setCashAnchor(null) }
            },
        )
    }

    settlingCommitment?.let { target ->
        BakiAlertDialog(
            onDismissRequest = { settlingCommitment = null },
            title = { Text(target.name) },
            text = {
                Text(
                    "Mark RM ${rm(target.amount)} due ${prettyDate(target.dueDate)} as paid?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        PlatformEffects.haptic(Haptic.Confirm)
                        val id = target.id
                        settlingCommitment = null
                        scope.launch { repo.payCommitment(id) }
                    },
                ) { Text("Mark paid") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    TextButton(
                        onClick = {
                            val id = target.id
                            settlingCommitment = null
                            scope.launch { repo.deleteCommitment(id) }
                        },
                    ) { Text("Remove", color = scheme.error) }
                    TextButton(onClick = { settlingCommitment = null }) { Text("Cancel") }
                }
            },
        )
    }

    settlingBill?.let { (bill, period) ->
        SettleBillDialog(
            bill = bill,
            period = period,
            store = store,
            onDismiss = { settlingBill = null },
            onPay = { amountCents ->
                settlingBill = null
                scope.launch { repo.payBill(bill.id, period, amountCents = amountCents) }
            },
            onLink = { entryId ->
                settlingBill = null
                scope.launch { repo.linkBillPayment(bill.id, period, entryId) }
            },
        )
    }
}

@Composable
private fun CommitmentDialog(
    onDismiss: () -> Unit,
    onSave: (List<ScheduledCommitment>) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(addDays(todayIso(), 1)) }
    var category by remember { mutableStateOf("other") }
    var repeatMonths by remember { mutableStateOf(1) }
    val parsedCents = parseRmCents(amountText)
    val previewSchedule = remember(name, parsedCents, dueDate, repeatMonths, category) {
        if (parsedCents != null && parsedCents > 0L && isValidIsoDate(dueDate)) {
            generateInstallmentSchedule(name.ifBlank { "Payment" }, parsedCents, dueDate, repeatMonths, category)
        } else {
            emptyList()
        }
    }
    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (repeatMonths > 1) "New instalment plan" else "New commitment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (repeatMonths > 1) "Amount per month (RM)" else "Amount (RM)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text(if (repeatMonths > 1) "First due date (YYYY-MM-DD)" else "Due date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Repeat monthly",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                repeatMonths = (repeatMonths - 1).coerceAtLeast(1)
                            },
                            enabled = repeatMonths > 1,
                            contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 34.dp),
                        ) { Text("−") }
                        Text(
                            "${repeatMonths}×",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            modifier = Modifier.padding(horizontal = Space.xs),
                        )
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                repeatMonths = (repeatMonths + 1).coerceAtMost(12)
                            },
                            enabled = repeatMonths < 12,
                            contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                            modifier = Modifier.heightIn(min = 34.dp),
                        ) { Text("+") }
                    }
                }
                if (repeatMonths > 1 && previewSchedule.size == repeatMonths && parsedCents != null) {
                    val totalCents = parsedCents * repeatMonths
                    Text(
                        "$repeatMonths monthly payments · RM ${rm(totalCents)} total · ${prettyDate(previewSchedule.first().dueDate)} – ${prettyDate(previewSchedule.last().dueDate)}",
                        color = scheme.primary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = parseRmCents(amountText) ?: return@TextButton
                if (name.isBlank() || cents <= 0L || !isValidIsoDate(dueDate)) return@TextButton
                val items = generateInstallmentSchedule(name, cents, dueDate, repeatMonths, category)
                if (items.isNotEmpty()) onSave(items)
            }) { Text(if (repeatMonths > 1) "Add $repeatMonths" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PlanStripCell(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Text(value, color = color, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun GoalDialog(
    initial: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var targetText by remember(initial) { mutableStateOf(initial?.let { rm(it.targetCents) } ?: "") }
    var savedText by remember(initial) { mutableStateOf(initial?.let { rm(it.savedCents) } ?: "0.00") }
    var perShiftText by remember(initial) { mutableStateOf(initial?.let { rm(it.perShiftCents) } ?: "30.00") }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New savings goal" else "Edit goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                if (initial == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        FilledTonalButton(onClick = {
                            name = "Car buffer"
                            targetText = "500.00"
                            perShiftText = "30.00"
                        }) { Text("Car buffer · RM 500") }
                        FilledTonalButton(onClick = {
                            name = "Phone fund"
                            targetText = "1300.00"
                            perShiftText = "30.00"
                        }) { Text("Phone fund · RM 1,300") }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetText, onValueChange = { targetText = it }, label = { Text("Target (RM)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = savedText, onValueChange = { savedText = it }, label = { Text("Saved so far (RM)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = perShiftText, onValueChange = { perShiftText = it }, label = { Text("Set aside per shift (RM)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tCents = parseRmCents(targetText) ?: return@TextButton
                    if (name.isBlank() || tCents <= 0L) return@TextButton
                    val sCents = (parseRmCents(savedText) ?: 0L).coerceIn(0L, tCents)
                    val pCents = (parseRmCents(perShiftText) ?: 3000L).coerceAtLeast(0L)
                    onSave(
                        SavingsGoal(
                            id = initial?.id ?: "g-${nowMillis()}",
                            name = name.trim(),
                            targetCents = tCents,
                            savedCents = sCents,
                            perShiftCents = pCents,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun CashAnchorDialog(
    rawCashCents: Long,
    anchoredCashCents: Long,
    offsetCents: Long,
    anchoredOn: String?,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var amountText by remember(anchoredCashCents) { mutableStateOf(rm(anchoredCashCents)) }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync real cash") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "App cash flow: RM ${rm(rawCashCents)}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                if (anchoredOn != null) {
                    val sign = if (offsetCents >= 0L) "+" else "−"
                    Text(
                        "Anchored $anchoredOn · offset ${sign}RM ${rm(kotlin.math.abs(offsetCents))}",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Actual cash on hand (RM)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = parseRmCents(amountText) ?: return@TextButton
                    onSave(parsed)
                },
            ) { Text("Sync") }
        },
        dismissButton = {
            Row {
                if (anchoredOn != null) {
                    TextButton(onClick = onClear) {
                        Text("Reset", color = scheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun SettleBillDialog(
    bill: Bill,
    period: String,
    store: Store,
    onDismiss: () -> Unit,
    onPay: (Long) -> Unit,
    onLink: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var amountText by remember(bill.id, period) { mutableStateOf(rm(bill.amount)) }
    val candidates = remember(store, bill.id, period) {
        Bills.unlinkedExpensesInPeriod(store, bill, period).take(5)
    }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settle ${bill.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "$period · default RM ${rm(bill.amount)}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount paid (RM)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                Text(
                    "Or link an existing expense",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
                if (candidates.isEmpty()) {
                    Text(
                        "No unlinked expenses in $period yet.",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    candidates.forEach { entry ->
                        TextButton(
                            onClick = { onLink(entry.id) },
                            contentPadding = PaddingValues(horizontal = Space.xs, vertical = Space.xs),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "${entry.date} · RM ${rm(entry.amount)} · ${entry.note.ifBlank { entry.cat }}",
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = parseRmCents(amountText) ?: return@TextButton
                    if (parsed <= 0L) return@TextButton
                    onPay(parsed)
                },
            ) { Text("Pay") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun parseRmCents(raw: String): Long? =
    raw.replace("RM", "", ignoreCase = true)
        .replace(",", "")
        .trim()
        .toDoubleOrNull()
        ?.let { kotlin.math.round(it * 100.0).toLong() }

@Composable
internal fun ExpressiveGoalBar(
    progress: Float,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val target = progress.coerceIn(0f, 1f)
    val frac by androidx.compose.animation.core.animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else BakiMotion.spatialFloat(),
        label = "goal-frac",
    )
    val cornerDp by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (target >= 0.99f) 10.dp else (4f + target * 5f).dp,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(),
        label = "goal-corner",
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val radius = androidx.compose.ui.geometry.CornerRadius(cornerDp.toPx(), cornerDp.toPx())
        drawRoundRect(color = track, cornerRadius = radius)
        if (frac > 0f) {
            drawRoundRect(
                color = color,
                size = androidx.compose.ui.geometry.Size(
                    width = (size.width * frac).coerceAtLeast(size.height),
                    height = size.height,
                ),
                cornerRadius = radius,
            )
        }
    }
}
