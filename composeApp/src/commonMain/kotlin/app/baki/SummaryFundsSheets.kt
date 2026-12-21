package app.baki

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.toShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

/** One M3E grouped account list for auto km reserves, persistent sinking funds, and monthly caps. */
@Composable
internal fun UnifiedFundsSection(
    accounts: List<MoneyBucket>,
    store: Store,
    onManageReserve: (String) -> Unit,
    onOpenCategory: ((String) -> Unit)? = null,
    onEditCaps: (() -> Unit)? = null,
    onAddFund: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val fundIds = remember(store.settings.reservedFunds) { store.settings.reservedFunds.map { it.id }.toSet() }
    Column(Modifier.fillMaxWidth()) {
        ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            accounts.forEachIndexed { index, account ->
                val shape = GroupTokens.itemShape(index, accounts.size)
                when (account.kind) {
                    BucketKind.RESERVE -> {
                        val balance = account.balanceCents / 100.0
                        val configuredCents = account.targetCents.takeIf { it > 0L }
                            ?: ((store.settings.reserveTargets[account.id] ?: 0.0) * 100.0).roundToLong()
                        val configured = configuredCents / 100.0
                        val target = configured.takeIf { it > 0.0 } ?: maxOf(kotlin.math.abs(balance), 1.0)
                        val progress = (balance.coerceAtLeast(0.0) / target).coerceIn(0.0, 1.0).toFloat()
                        val modeSubtitle = when (account.mode) {
                            FUND_MODE_SINKING -> if (configuredCents > 0L) {
                                "Sinking fund · target RM ${rm(configuredCents)}"
                            } else {
                                "Sinking fund · carries forward"
                            }
                            else -> "Auto from km · target RM ${rm((target * 100).roundToLong())}" +
                                if (configuredCents > 0L) "" else " (default)"
                        }
                        Surface(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                onManageReserve(account.id)
                            },
                            shape = shape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        account.label,
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "RM ${rm(account.balanceCents)}",
                                        color = if (account.warning) scheme.error else scheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                                Spacer(Modifier.height(Space.xs))
                                ExpressiveGoalBar(
                                    progress = progress,
                                    color = if (account.warning) scheme.error else scheme.primary,
                                )
                                Spacer(Modifier.height(Space.xs))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        modeSubtitle,
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "Manage",
                                        color = scheme.primary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                    BucketKind.CAP -> {
                        val limitCents = account.limitCents ?: 0L
                        val spentCents = (limitCents - account.balanceCents).coerceAtLeast(0L)
                        val fraction = if (limitCents > 0) spentCents.toFloat() / limitCents else 0f
                        val ink = when {
                            account.warning && spentCents > limitCents -> scheme.error
                            account.warning -> scheme.secondary
                            else -> scheme.tertiary
                        }
                        val catId = account.linkedCats.firstOrNull() ?: account.id.removePrefix("cap-").removePrefix("env-")
                        val name = store.settings.cats.catsOut.firstOrNull { it.id == catId }?.name
                            ?: account.label
                        val amount = "RM ${rmCompact(spentCents)} / ${rmCompact(limitCents)}" +
                            if (spentCents > limitCents) " · RM ${rmCompact(spentCents - limitCents)} over"
                            else " · RM ${rmCompact(limitCents - spentCents)} left"
                        val isManagedFund = account.id in fundIds
                        Surface(
                            onClick = {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                if (isManagedFund) {
                                    onManageReserve(account.id)
                                } else {
                                    onOpenCategory?.invoke(catId)
                                }
                            },
                            enabled = isManagedFund || onOpenCategory != null,
                            shape = shape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        name,
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        amount,
                                        color = ink,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                                Spacer(Modifier.height(Space.xs))
                                ExpressiveGoalBar(progress = fraction.coerceIn(0f, 1f), color = ink)
                                Spacer(Modifier.height(Space.xs))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Monthly cap · resets next month",
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isManagedFund) {
                                        Text(
                                            "Manage",
                                            color = scheme.primary,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            if (onEditCaps != null) {
                TextButton(onClick = onEditCaps) {
                    Text(
                        "Edit caps",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            if (onAddFund != null) {
                TextButton(onClick = onAddFund) {
                    Text(
                        "+ Add fund",
                        color = scheme.primary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
internal fun FundsSection(repo: BakiRepo, funds: Funds, onManage: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        FundRow("Fuel", "fuel", funds.fuel, repo.store.settings.reserveTargets["fuel"] ?: 0.0, scheme) { onManage("fuel") }
        Spacer(Modifier.height(Space.m))
        androidx.compose.material3.HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))
        Spacer(Modifier.height(Space.m))
        FundRow("Wear & tear", "wear", funds.wear, repo.store.settings.reserveTargets["wear"] ?: 0.0, scheme) { onManage("wear") }
        Spacer(Modifier.height(Space.s))
        Text("rolling reserve · top-ups are virtual allocations from cash", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FundRow(
    label: String,
    fundKey: String,
    fund: Fund,
    configuredTarget: Double,
    scheme: androidx.compose.material3.ColorScheme,
    onManage: () -> Unit,
) {
    val target = configuredTarget.takeIf { it > 0.0 } ?: maxOf(fund.monthSpent, fund.monthAccrued, 1.0)
    val progress = (fund.balance.coerceAtLeast(0.0) / target).coerceIn(0.0, 1.0)
    Column(Modifier.fillMaxWidth()) {
        val stack = LocalDensity.current.fontScale >= 1.3f
        if (stack) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = onManage,
                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Text("Manage", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            Text("RM ${rm(fund.balance)}", color = if (fund.balance >= 0) scheme.onSurface else scheme.error, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text("RM ${rm(fund.balance)}", color = if (fund.balance >= 0) scheme.onSurface else scheme.error, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.width(Space.xs))
                TextButton(
                    onClick = onManage,
                    contentPadding = PaddingValues(horizontal = Space.s, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Text("Manage", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(Modifier.height(Space.xs))
        val animProgress by animateFloatAsState(
            targetValue = progress.toFloat(),
            animationSpec = BakiMotion.tweenOrSnap(BakiMotion.GaugeMs),
            label = "fundProgress",
        )
        BraunGaugeBar(
            progress = animProgress,
            color = if (fund.balance >= 0) scheme.onSurface else scheme.error,
        )
        Spacer(Modifier.height(Space.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "target RM ${rm(target)}" +
                    (if (configuredTarget > 0.0) "" else " · one-month default"),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            ReserveBadge(progress.toFloat())
        }
        if (fund.monthNet < 0) {
            Text("Shortfall RM ${rm(-fund.monthNet)}", color = scheme.error, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text("this month +RM ${rm(fund.monthAccrued)} · −RM ${rm(fund.monthSpent)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        } else {
            Text("this month +RM ${rm(fund.monthAccrued)} · −RM ${rm(fund.monthSpent)}", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReserveSheet(
    repo: BakiRepo,
    fund: String,
    month: String = todayIso().take(7),
    onOpenCategory: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val canWrite = !repo.readOnly
    val resolvedFund = remember(repo.store.settings.reservedFunds, fund) {
        repo.store.settings.reservedFunds.firstOrNull { it.id == fund }
    }
    val mode = resolvedFund?.mode ?: if (isCoreAutoFund(fund)) FUND_MODE_AUTO_KM else FUND_MODE_SINKING
    val initialTargetCents = resolvedFund?.targetCents
        ?: ((repo.store.settings.reserveTargets[fund] ?: 0.0) * 100.0).roundToLong()
    var target by remember(fund) { mutableStateOf(centsDigits(initialTargetCents)) }
    var amount by remember(fund) { mutableStateOf("") }
    var status by remember(fund) { mutableStateOf("") }
    var confirmDelete by remember(fund) { mutableStateOf(false) }

    val fundName = resolvedFund?.name ?: when (fund) {
        "fuel" -> "Fuel"
        "wear" -> "Wear & tear"
        else -> fund
    }
    val txns = remember(repo.store.reserveTxns, fund) {
        repo.store.reserveTxns.filter { it.fund == fund }.sortedByDescending { it.updated }.take(8)
    }
    val currentBalanceCents = remember(repo.store, fund, month, resolvedFund) {
        if (resolvedFund != null) {
            reservedFundBalances(repo.store, month).firstOrNull { it.fund.id == fund }?.balanceCents ?: 0L
        } else {
            val f = fundStats(repo.store, null)
            ((if (fund == "fuel") f.fuel.balance else f.wear.balance) * 100.0).roundToLong()
        }
    }
    val subtitle = when (mode) {
        FUND_MODE_AUTO_KM -> "Auto reserve from shift km · RM ${rm(currentBalanceCents)}"
        FUND_MODE_SINKING -> "Sinking fund · carries forward · RM ${rm(currentBalanceCents)}"
        else -> "Monthly spending cap · RM ${rm(currentBalanceCents)} left"
    }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (canWrite && !isCoreAutoFund(fund) && resolvedFund != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete fund", color = scheme.error, style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text("◎", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(Space.m))
            Column {
                Text(
                    fundName.uppercase(),
                    color = scheme.onSurface,
                    letterSpacing = 1.sp,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
            }
        }
        Text("A virtual set-aside. No bank transfer happens.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (!canWrite) {
            Text("Read-only · enable writes in Settings → Allow writes", color = scheme.secondary, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (mode == FUND_MODE_MONTHLY_CAP) "Monthly cap RM" else "Target RM",
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
            )
            CentsField(
                digits = target,
                onDigitsChange = { target = it },
                placeholder = if (mode == FUND_MODE_AUTO_KM) "auto" else "0.00",
                prefix = "",
                modifier = Modifier.width(120.dp),
                colors = bakiFieldColorsPublic(),
            )
        }
        Text(
            if (mode == FUND_MODE_AUTO_KM) "Leave blank for the one-month default."
            else if (mode == FUND_MODE_SINKING) "Goal balance to build toward."
            else "Soft monthly allowance for linked expenses.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        CentsField(
            digits = amount,
            onDigitsChange = { amount = it },
            label = "MOVE MONEY",
            textStyle = MaterialTheme.typography.headlineMediumEmphasized.copy(fontFeatureSettings = "tnum"),
            shape = MaterialTheme.shapes.extraLarge,
            filled = true,
            colors = bakiHeroAmountColors(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button(
                enabled = canWrite && centsFromDigits(amount) > 0L,
                onClick = {
                    val cents = centsFromDigits(amount)
                    scope.launch {
                        val ok = repo.addReserveTxn(fund, cents)
                        status = if (ok) "Added RM ${rm(cents)} to $fundName" else "Could not add"
                        amount = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f),
            ) { Text("Top up") }
            TextButton(
                enabled = canWrite && centsFromDigits(amount) > 0L,
                onClick = {
                    val cents = centsFromDigits(amount)
                    scope.launch {
                        val ok = repo.addReserveTxn(fund, -cents)
                        status = if (ok) "Withdrew RM ${rm(cents)} from $fundName" else "Could not withdraw"
                        amount = ""
                    }
                },
                modifier = Modifier.weight(1f),
            ) { Text("Withdraw", color = if (canWrite) scheme.error else scheme.onSurfaceVariant) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                enabled = canWrite,
                onClick = {
                    val value = centsFromDigits(target) / 100.0
                    scope.launch {
                        repo.setReserveTarget(fund, value)
                        status = if (value > 0) "Target saved" else "Target cleared"
                    }
                },
            ) {
                Text(
                    if (mode == FUND_MODE_MONTHLY_CAP) "Save cap" else "Save target",
                    color = if (canWrite) scheme.primary else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            val linkedCat = resolvedFund?.linkedCats?.firstOrNull()
            if (linkedCat != null && onOpenCategory != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenCategory(linkedCat)
                    },
                ) { Text("View expenses") }
            }
        }
        if (mode == FUND_MODE_AUTO_KM) {
            val baseDate = repo.store.settings.reserveBaseOn
            Text(
                baseDate?.let { "Counting shifts & receipts from $it" } ?: "Counting all history (no baseline set)",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                TextButton(
                    enabled = canWrite,
                    onClick = {
                        val today = todayIso()
                        scope.launch {
                            repo.setReserveBaseline(today)
                            status = "Reserves counting from $today"
                        }
                    },
                ) { Text("Start from today") }
                if (baseDate != null) {
                    TextButton(
                        enabled = canWrite,
                        onClick = {
                            scope.launch {
                                repo.setReserveBaseline(null)
                                status = "Baseline cleared"
                            }
                        },
                    ) { Text("Clear") }
                }
                if (currentBalanceCents < 0L) {
                    TextButton(
                        enabled = canWrite,
                        onClick = {
                            val offset = -currentBalanceCents
                            scope.launch {
                                val ok = repo.addReserveTxn(fund, offset, "Baseline reset")
                                status = if (ok) "Zeroed RM ${rm(offset)}" else "Could not reset"
                            }
                        },
                    ) { Text("Zero fund", color = if (canWrite) scheme.tertiary else scheme.onSurfaceVariant) }
                }
            }
        } else if (mode == FUND_MODE_SINKING && currentBalanceCents < 0L) {
            TextButton(
                enabled = canWrite,
                onClick = {
                    val offset = -currentBalanceCents
                    scope.launch {
                        val ok = repo.addReserveTxn(fund, offset, "Balance reset")
                        status = if (ok) "Zeroed RM ${rm(offset)}" else "Could not reset"
                    }
                },
            ) { Text("Zero fund", color = if (canWrite) scheme.tertiary else scheme.onSurfaceVariant) }
        }
        if (status.isNotEmpty()) Text(status, color = scheme.primary, style = MaterialTheme.typography.bodyMedium)
        if (txns.isNotEmpty()) {
            Text("RECENT MOVEMENTS", color = scheme.onSurfaceVariant, letterSpacing = 1.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            txns.forEach { tx ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = Space.m, vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (tx.amount > 0) scheme.tertiaryContainer else scheme.errorContainer),
                    )
                    Spacer(Modifier.width(Space.s))
                    Column(Modifier.weight(1f)) {
                        Text(tx.date, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        if (tx.note.isNotBlank()) {
                            Text(tx.note, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(
                        (if (tx.amount > 0) "+" else "−") + "RM ${rm(kotlin.math.abs(tx.amount))}",
                        color = if (tx.amount > 0) scheme.tertiary else scheme.error,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                    )
                    if (canWrite) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    if (repo.deleteReserveTxn(tx.id)) status = "Movement removed"
                                }
                            },
                            contentPadding = PaddingValues(horizontal = Space.xs, vertical = 0.dp),
                        ) { Text("×", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        BakiAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $fundName?") },
            text = {
                Text(
                    "This removes the fund and its set-aside movements. Your expense entries stay untouched.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        scope.launch {
                            repo.deleteReservedFund(fund)
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

/** Create a custom persistent sinking fund (Tyres, Road tax, Insurance) or monthly category cap. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddReservedFundSheet(repo: BakiRepo, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val canWrite = !repo.readOnly
    var name by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(FUND_MODE_SINKING) }
    var linkedCat by remember { mutableStateOf<String?>(null) }
    var targetDigits by remember { mutableStateOf("") }
    var openingDigits by remember { mutableStateOf("") }
    val outCats = repo.store.settings.cats.catsOut

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(
                    enabled = canWrite && name.isNotBlank(),
                    onClick = {
                        val slug = name.trim().lowercase()
                            .replace(Regex("[^a-z0-9]+"), "-")
                            .trim('-')
                            .take(36)
                            .ifBlank { "fund" }
                        val existingIds = repo.store.settings.reservedFunds.map { it.id }.toSet()
                        val baseId = if (mode == FUND_MODE_MONTHLY_CAP && linkedCat != null) "env-$linkedCat" else "fund-$slug"
                        val id = if (baseId !in existingIds && !isCoreAutoFund(baseId)) baseId else "${baseId.take(48)}-${(nowMillis() % 10000)}"
                        val targetCents = centsFromDigits(targetDigits)
                        val openingCents = centsFromDigits(openingDigits)
                        val newFund = ReservedFund(
                            id = id,
                            name = name.trim(),
                            mode = mode,
                            linkedCats = listOfNotNull(linkedCat),
                            targetCents = targetCents,
                            carryOver = mode == FUND_MODE_SINKING,
                            active = true,
                        )
                        scope.launch {
                            val ok = repo.saveReservedFund(newFund)
                            if (ok && mode == FUND_MODE_SINKING && openingCents > 0L) {
                                repo.addReserveTxn(id, openingCents, "Opening balance")
                            }
                            if (ok) onDismiss()
                        }
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                ) { Text("Create fund") }
            }
        },
    ) {
        Text(
            "NEW RESERVED FUND",
            color = scheme.onSurface,
            letterSpacing = 1.sp,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            "Set money aside for tyres, road tax, insurance, or cap a monthly expense.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            listOf(
                Triple("Tyres", FUND_MODE_SINKING, "maintenance"),
                Triple("Road tax", FUND_MODE_SINKING, "roadtax"),
                Triple("Car insurance", FUND_MODE_SINKING, "roadtax"),
                Triple("Service", FUND_MODE_SINKING, "maintenance"),
            ).forEach { (preset, presetMode, catHint) ->
                Surface(
                    onClick = {
                        PlatformEffects.haptic(Haptic.Tick)
                        name = preset
                        mode = presetMode
                        linkedCat = outCats.firstOrNull { it.id == catHint }?.id
                    },
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh,
                ) {
                    Text(
                        preset,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                    )
                }
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Fund name") },
            placeholder = { Text("e.g. Tyres, Road tax, Food") },
            singleLine = true,
            colors = bakiFieldColorsPublic(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            listOf(
                FUND_MODE_SINKING to "Sinking fund",
                FUND_MODE_MONTHLY_CAP to "Monthly cap",
            ).forEach { (key, label) ->
                val selected = mode == key
                Surface(
                    onClick = {
                        PlatformEffects.haptic(Haptic.SegmentTick)
                        mode = key
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        label,
                        color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                        modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s),
                    )
                }
            }
        }
        Text(
            if (mode == FUND_MODE_SINKING) "Carries forward forever until spent. Ideal for tyres, service, road tax."
            else "Resets on the 1st of every month. Ideal for food, tolls, or coffee.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        CentsField(
            digits = targetDigits,
            onDigitsChange = { targetDigits = it },
            label = if (mode == FUND_MODE_SINKING) "TARGET AMOUNT (OPTIONAL)" else "MONTHLY CAP",
            textStyle = MaterialTheme.typography.headlineMediumEmphasized.copy(fontFeatureSettings = "tnum"),
            shape = MaterialTheme.shapes.extraLarge,
            filled = true,
            colors = bakiHeroAmountColors(),
        )
        if (mode == FUND_MODE_SINKING) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Opening RM", color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                CentsField(
                    digits = openingDigits,
                    onDigitsChange = { openingDigits = it },
                    placeholder = "0.00",
                    prefix = "",
                    modifier = Modifier.width(120.dp),
                    colors = bakiFieldColorsPublic(),
                )
            }
        }
        Text("DRAW FROM EXPENSE CATEGORY (OPTIONAL)", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            val noneSelected = linkedCat == null
            Surface(
                onClick = { linkedCat = null },
                shape = CircleShape,
                color = if (noneSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
            ) {
                Text(
                    "Manual only",
                    color = if (noneSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                )
            }
            outCats.filterNot { isDerivedCategory(it.id) }.take(8).forEach { cat ->
                val selected = linkedCat == cat.id
                Surface(
                    onClick = { linkedCat = cat.id },
                    shape = CircleShape,
                    color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                ) {
                    Text(
                        cat.name,
                        color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                    )
                }
            }
        }
    }
}


@Composable
internal fun ReserveBadge(progress: Float) {
    val full = progress >= 0.999f
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraSmall
    Box(
        modifier = Modifier
            .padding(start = Space.xs)
            .heightIn(min = 22.dp)
            .clip(shape)
            .background(if (full) scheme.onSurface else scheme.onSurface.copy(alpha = 0.10f))
            .border(1.dp, if (full) scheme.onSurface else scheme.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(horizontal = Space.s, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (full) "full" else "${(progress * 100).toInt()}%",
            color = if (full) scheme.tertiaryContainer else scheme.onSurfaceVariant,
            fontFamily = LocalBakiMono.current,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        )
    }
}

