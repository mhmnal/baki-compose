package app.baki

import androidx.compose.ui.platform.testTag

import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import kotlin.math.abs
import kotlin.math.roundToLong
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EntryDialog(
    existing: Entry?,
    initialType: String,
    settings: Settings,
    entries: List<Entry>,
    day: String,
    initialCat: String? = null,
    initialAmount: String? = null,
    initialNote: String? = null,
    initialOdo: String? = null,
    lastOdometerKm: Int? = null,
    autoFocusAmount: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, String, String, Int?) -> Unit,
    onDelete: (Entry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val amountFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(autoFocusAmount) {
        if (autoFocusAmount) {
            delay(250)
            runCatching { amountFocus.requestFocus() }
        }
    }
    var type by remember { mutableStateOf(existing?.type ?: initialType) }
    var amountDigits by remember { mutableStateOf(existing?.amount?.let(::centsDigits) ?: initialCentsDigits(initialAmount)) }
    var note by remember { mutableStateOf(existing?.note ?: initialNote ?: "") }
    var date by remember { mutableStateOf(existing?.date ?: day) }
    val dateValid = remember(date) { isValidIsoDate(date) }
    var odo by remember { mutableStateOf(existing?.odo?.toString() ?: initialOdo ?: "") }
    // Grab insurance is derived from the shift timeline; manual entry would double-charge it.
    val cats = (if (type == "income") settings.cats.catsIn else settings.cats.catsOut)
        .filterNot { isDerivedCategory(it.id) }
    var cat by remember {
        val initial = existing?.cat ?: initialCat
        mutableStateOf(if (initial != null && cats.any { it.id == initial }) initial else (cats.firstOrNull()?.id ?: if (type == "income") "otherin" else "other"))
    }
    val cents = centsFromDigits(amountDigits)

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Text("Delete", color = scheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = cents > 0 && dateValid,
                    onClick = { onSave(type, cents, cat, note, date, odo.toIntOrNull()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        disabledContainerColor = scheme.surfaceContainerHighest,
                        disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                    ),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        if (existing == null) "Log it · RM ${rm(cents)}" else "Save it",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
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
                    Text(
                        if (type == "income") "+" else "−",
                        color = scheme.onTertiaryContainer,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (existing == null) "Log money" else "Edit money",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        if (type == "income") "money in. nice." else "money out. it happens.",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
                ConnectedChoiceGroup(
                    options = listOf("Spending", "Income"),
                    selected = if (type == "expense") "Spending" else "Income",
                    onSelect = { choice ->
                        type = if (choice == "Spending") "expense" else "income"
                        cat = if (type == "expense") {
                            settings.cats.catsOut.firstOrNull { !isDerivedCategory(it.id) }?.id ?: "other"
                        } else {
                            settings.cats.catsIn.firstOrNull { !isDerivedCategory(it.id) }?.id ?: "otherin"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                CentsField(
                    digits = amountDigits,
                    onDigitsChange = { amountDigits = it },
                    label = "HOW MUCH?",
                    isError = amountDigits.isNotBlank() && cents <= 0,
                    supportingText = if (amountDigits.isNotBlank() && cents <= 0) "Enter an amount greater than zero" else null,
                    textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                    shape = MaterialTheme.shapes.extraLarge,
                    filled = true,
                    contentDescription = "Amount in Malaysian ringgit",
                    focusRequester = amountFocus,
                    colors = bakiHeroAmountColors(),
                )
                val recentAmounts = remember(entries, type, cat) {
                    recentCategoryAmounts(entries, type, cat, limit = 3)
                }
                if (existing == null && recentAmounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Text(
                            "Recent",
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        recentAmounts.forEach { amt ->
                            val selectedAmt = cents == amt
                            val pillInter = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    PlatformEffects.haptic(Haptic.SegmentTick)
                                    amountDigits = centsDigits(amt)
                                },
                                interactionSource = pillInter,
                                shape = CircleShape,
                                color = if (selectedAmt) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                                modifier = Modifier.bakiPressSquish(pillInter),
                            ) {
                                Text(
                                    "RM ${rmCompact(amt)}",
                                    color = if (selectedAmt) scheme.onSecondaryContainer else scheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    modifier = Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                                )
                            }
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    cats.forEach { c ->
                        val on = c.id == cat
                        val chipShape = morphChipShape(on)
                        Row(
                            Modifier
                                .heightIn(min = Control.primary)
                                .clip(chipShape)
                                .background(if (on) scheme.primaryContainer else scheme.surfaceContainerHigh)
                                .clickable { cat = c.id }
                                .padding(horizontal = Space.m, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Icon(
                                categoryIcon(c.id),
                                contentDescription = null,
                                tint = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.size(IconSize.inline),
                            )
                            Text(
                                c.name,
                                color = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                // fuel needs it for km/L; maintenance needs it to tie the service to the car
                if (isFuelCat(cat) || cat == "maintenance" || odo.isNotEmpty()) {
                    val service = cat == "maintenance"
                    val enteredOdo = odo.toIntOrNull()
                    OutlinedTextField(
                        value = odo,
                        onValueChange = { odo = it.filter { c -> c.isDigit() } },
                        label = {
                            Text(if (service) "Odometer at service (optional)" else "Odometer at fill-up (unlocks km/L)")
                        },
                        placeholder = lastOdometerKm?.let { last -> { Text("last: $last km") } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                        supportingText = {
                            val hint = when {
                                enteredOdo != null && lastOdometerKm != null && enteredOdo > lastOdometerKm ->
                                    "+${enteredOdo - lastOdometerKm} km since last reading ($lastOdometerKm km)"
                                lastOdometerKm != null ->
                                    "Last recorded: $lastOdometerKm km · " + if (service) "ties service to mileage" else "two fill-ups unlock km/L"
                                service -> "Keeps the service tied to the car's mileage"
                                else -> "Two fill-up readings unlock measured km/L"
                            }
                            Text(hint, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        },
                    )
                }
                OutlinedTextField(
                    value = date, onValueChange = { date = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") }, singleLine = true,
                    isError = date.isNotEmpty() && !dateValid,
                    supportingText = if (date.isNotEmpty() && !dateValid) {
                        { Text("Use a real date in YYYY-MM-DD format", color = scheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
        }
}


@Composable
internal fun PairFields(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints {
        val compact = maxWidth < 340.dp || LocalDensity.current.fontScale > 1.15f
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FormSection(label: String) {
    val scheme = MaterialTheme.colorScheme
    Spacer(Modifier.height(Space.s))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(scheme.primary),
        )
        Text(label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
    Spacer(Modifier.height(Space.s))
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShiftDialog(
    store: Store,
    existing: Shift?,
    onDismiss: () -> Unit,
    onPayouts: (Shift) -> Unit = {},
    onSave: (String, String, Double, Double, Long, Long, String, Double?, Double?, Double?, Boolean, Long, Int) -> Unit,
    onDelete: (Shift) -> Unit,
    onCalibrate: (Double) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var date by remember { mutableStateOf(existing?.date ?: todayIso()) }
    var start by remember { mutableStateOf(existing?.start ?: "") }
    var hours by remember { mutableStateOf(existing?.hours?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: "") }
    var km by remember { mutableStateOf(existing?.km?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: "") }
    var gross by remember { mutableStateOf(existing?.gross?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var incentiveDigits by remember { mutableStateOf(existing?.incentive?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var extra by remember { mutableStateOf(existing?.extra?.takeIf { it > 0 }?.let(::centsDigits).orEmpty()) }
    var breakMinText by remember { mutableStateOf(existing?.breakMinutes?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var reimbursed by remember { mutableStateOf(existing?.reimbursedTolls ?: false) }
    var kml by remember { mutableStateOf(existing?.kmPerLitre?.let { "%.1f".format(it) } ?: "") }
    var odoA by remember { mutableStateOf(existing?.odoStart?.let { "%.0f".format(it) } ?: "") }
    var odoB by remember { mutableStateOf(existing?.odoEnd?.let { "%.0f".format(it) } ?: "") }
    val odoStart = odoA.toDoubleOrNull()
    val odoEnd = odoB.toDoubleOrNull()
    val dateValid = remember(date) { isValidIsoDate(date) }
    val startValid = remember(start) { isValidClock(start) }

    val grossCents = centsFromDigits(gross)
    val incentiveCents = centsFromDigits(incentiveDigits)
    val breakMin = breakMinText.toIntOrNull() ?: 0
    val hoursValue = hours.toDoubleOrNull() ?: 0.0
    val kmValue = km.toDoubleOrNull() ?: 0.0
    val kmlValue = kml.toDoubleOrNull()?.takeIf { it > 0 }

    val preview = remember(date, start, hoursValue, kmValue, grossCents, incentiveCents, breakMin, kmlValue, odoStart, odoEnd, extra, reimbursed) {
        val charge = existing?.grabFee ?: draftCoverCharge(store, date, start)
        val probe = Shift(
            id = "__preview", date = date, start = start, hours = hoursValue, km = kmValue,
            gross = grossCents, incentive = incentiveCents, extra = centsFromDigits(extra),
            breakMinutes = breakMin, reimbursedTolls = reimbursed,
            grabFee = charge, kmPerLitre = kmlValue, odoStart = odoStart, odoEnd = odoEnd,
        )
        shiftMetrics(probe, store.settings.profit, overheadPerHour(store, date.take(7)))
    }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    val truth = payoutTruth(existing)
                    TextButton(onClick = { onPayouts(existing) }) {
                        Text(
                            if (truth.count == 0) "Add payout"
                            else "Payouts (${truth.count}) · RM ${rm(truth.received)} received",
                            color = scheme.primary, fontWeight = FontWeight.Bold,
                        )
                    }
                    TextButton(onClick = { onDelete(existing) }) {
                        Text("Delete shift", color = scheme.error, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = grossCents > 0 && hoursValue > 0 && dateValid && startValid,
                    onClick = {
                        onSave(
                            date, start, hoursValue, kmValue, grossCents,
                            centsFromDigits(extra), note.trim(), kmlValue,
                            odoStart, odoEnd, reimbursed, incentiveCents, breakMin,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(
                        if (existing == null) "Save shift" else "Save changes",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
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
                    Icon(BakiIcons.Car, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(IconSize.bar))
                }
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (existing == null) "Log shift" else "Edit shift",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text("count the real cost.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
                FormSection("When")
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = date.isNotEmpty() && !dateValid,
                    supportingText = if (date.isNotEmpty() && !dateValid) {
                        { Text("Use a real date in YYYY-MM-DD format", color = scheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                PairFields(
                    first = { m -> OutlinedTextField(
                        value = start,
                        onValueChange = { start = it.filter { c -> c.isDigit() || c == ':' }.take(5) },
                        label = { Text("Start HH:MM") },
                        singleLine = true,
                        isError = start.isNotEmpty() && !startValid,
                        supportingText = if (start.isNotEmpty() && !startValid) {
                            { Text("Use 00:00–23:59", color = scheme.error) }
                        } else null,
                        modifier = m, colors = bakiFieldColors(),
                    ) },
                    second = { m -> OutlinedTextField(value = hours, onValueChange = { hours = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Hours") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                FormSection("Pay & distance")
                PairFields(
                    first = { m -> OutlinedTextField(value = km, onValueChange = { km = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Km") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                    second = { m -> CentsField(digits = gross, onDigitsChange = { gross = it }, label = "Payout (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                )
                PairFields(
                    first = { m -> CentsField(digits = extra, onDigitsChange = { extra = it }, label = "Tolls (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = kml, onValueChange = { kml = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("km/L (opt)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                PairFields(
                    first = { m -> CentsField(digits = incentiveDigits, onDigitsChange = { incentiveDigits = it }, label = "Incentive (RM)", prefix = "", modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = breakMinText, onValueChange = { breakMinText = it.filter { c -> c.isDigit() } },
                        label = { Text("Break (min)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = m, colors = bakiFieldColors()) },
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tolls reimbursed", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
                        Text("Grab pays these back; excluded from running cost",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                    }
                    BakiSwitch(checked = reimbursed, onCheckedChange = { reimbursed = it })
                }
                FormSection("Odometer")
                PairFields(
                    first = { m -> OutlinedTextField(value = odoA, onValueChange = { odoA = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Odometer start") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                    second = { m -> OutlinedTextField(value = odoB, onValueChange = { odoB = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Odometer end") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = m, colors = bakiFieldColors()) },
                )
                if (odoStart != null && odoEnd != null && odoEnd >= odoStart) {
                    Text("odometer says ${"%.1f".format(odoEnd - odoStart)} km — this wins over the Km field",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                }
                // reconciliation: GPS vs odometer on the same shift
                val tracked = existing?.km?.takeIf { it > 0.5 }
                if (tracked != null && odoStart != null && odoEnd != null && odoEnd > odoStart) {
                    val odo = odoEnd - odoStart
                    val ratio = odo / tracked
                    Text(
                        "GPS tracked ${"%.1f".format(tracked)} km · odometer ${"%.1f".format(odo)} km · ×${"%.2f".format(ratio)}",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
                    if (ratio in 0.5..2.0) {
                        TextButton(onClick = { onCalibrate(ratio) }) {
                            Text(
                                "Use ×${"%.2f".format(ratio)} for future tracking",
                                color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box {
                        Column(Modifier.padding(Space.m)) {
                            Text(
                                "Estimated take",
                                color = scheme.onSecondaryContainer.copy(alpha = 0.76f),
                                letterSpacing = 1.2.sp,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                "RM ${rm(preview.net)}",
                                color = scheme.onSecondaryContainer,
                                style = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Cover RM ${rm(preview.grabFee)}", color = scheme.onSecondaryContainer.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.weight(1f))
                                preview.netHr?.let { rate ->
                                    Text("RM ${rm(rate)}/hr", color = scheme.onSecondaryContainer, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                            preview.grossPerKm?.let { perKm ->
                                Text("RM ${rm(perKm)}/km gross", color = scheme.onSecondaryContainer.copy(alpha = 0.72f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                val rate = preview.netHr
                if (rate != null && hoursValue > 0 && rate < store.settings.profit.targetRate) {
                    val needed = grossToClearTarget(preview, store.settings.profit.targetRate)
                    Text(
                        "Below RM ${rm(store.settings.profit.targetRate)}/hr" +
                            (needed?.let { " · need RM ${rm(it)} gross" } ?: ""),
                        color = scheme.error, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
        }
}

@Composable
internal fun ProfitDialog(profit: Profit, onDismiss: () -> Unit, onSave: (Profit) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    @Composable fun field(label: String, value: Double) = remember { mutableStateOf("%.2f".format(value)) }
    val fuel = field("fuel", profit.fuelPrice)
    val kml = field("kml", profit.kmPerLitre)
    val wear = field("wear", profit.wearPerKm)
    val target = field("target", profit.targetRate)
    val speed = field("speed", profit.avgSpeed)
    val cover = field("cover", profit.grabInsurance)
    val loan = field("loan", profit.loanMonthly)
    val roadTax = field("roadTax", profit.roadTaxYearly)
    val carIns = field("carIns", profit.carInsuranceYearly)

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                onClick = {
                    onSave(
                        Profit(
                            fuelPrice = fuel.value.toDoubleOrNull() ?: profit.fuelPrice,
                            kmPerLitre = kml.value.toDoubleOrNull() ?: profit.kmPerLitre,
                            wearPerKm = wear.value.toDoubleOrNull() ?: profit.wearPerKm,
                            targetRate = target.value.toDoubleOrNull() ?: profit.targetRate,
                            avgSpeed = speed.value.toDoubleOrNull() ?: profit.avgSpeed,
                            grabInsurance = cover.value.toDoubleOrNull() ?: profit.grabInsurance,
                            loanMonthly = loan.value.toDoubleOrNull() ?: profit.loanMonthly,
                            roadTaxYearly = roadTax.value.toDoubleOrNull() ?: profit.roadTaxYearly,
                            carInsuranceYearly = carIns.value.toDoubleOrNull() ?: profit.carInsuranceYearly,
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Save vehicle costs", fontWeight = FontWeight.Bold) }
        },
    ) {
        BakiDialogHeader("Vehicle costs & target", "the car's real numbers", "◎")
        ProfitField("Fuel price RM/L", fuel, scheme)
        ProfitField("Fuel economy km/L", kml, scheme)
        ProfitField("Wear RM/km", wear, scheme)
        ProfitField("Target RM/hr", target, scheme)
        ProfitField("Average speed km/h", speed, scheme)
        ProfitField("Grab insurance RM/day", cover, scheme)
        Spacer(Modifier.height(Space.xs))
        Text("Fixed costs, spread over the hours you drive", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        ProfitField("Car loan RM/month", loan, scheme)
        ProfitField("Road tax RM/year", roadTax, scheme)
        ProfitField("Car insurance RM/year", carIns, scheme)
        Text("Saving re-derives every shift's cost, cover and overhead.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ProfitField(label: String, state: androidx.compose.runtime.MutableState<String>, scheme: androidx.compose.material3.ColorScheme) {
    OutlinedTextField(
        value = state.value,
        onValueChange = { state.value = it.filter { c -> c.isDigit() || c == '.' } },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(), colors = bakiFieldColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AddPayoutDialog(onDismiss: () -> Unit, onAdd: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var amountDigits by remember { mutableStateOf("") }
    val cents = centsFromDigits(amountDigits)
    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                enabled = cents > 0,
                onClick = { onAdd(cents) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Add RM ${rm(cents)}", fontWeight = FontWeight.Bold) }
        },
    ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.width(Space.m))
                Column {
                    Text("Payout", color = scheme.onSurface, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text("log the cash.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                listOf(5_000L, 10_000L, 15_000L).forEach { preset ->
                    val inter = remember { MutableInteractionSource() }
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .bakiPressSquish(inter)
                            .clip(CircleShape)
                            .clickable(interactionSource = inter, indication = androidx.compose.foundation.LocalIndication.current) {
                                PlatformEffects.haptic(Haptic.Tick)
                                amountDigits = centsDigits(preset)
                            },
                    ) {
                        Text(
                            "RM ${rm(preset)}",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = Space.m, vertical = 6.dp),
                        )
                    }
                }
            }
            CentsField(
                digits = amountDigits,
                onDigitsChange = { amountDigits = it },
                label = "HOW MUCH?",
                isError = amountDigits.isNotBlank() && cents <= 0,
                supportingText = if (amountDigits.isNotBlank() && cents <= 0) "Enter an amount greater than zero" else null,
                textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
                shape = MaterialTheme.shapes.extraLarge,
                filled = true,
                colors = bakiHeroAmountColors(),
            )
        }
}



@Composable
internal fun BudgetSheet(
    repo: BakiRepo,
    onDismiss: () -> Unit,
    onSave: (Long?, Map<String, Double>, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val cats = remember(repo.store) { repo.store.settings.cats.catsOut }.filter { it.id != "grabfee" }
    val draft = remember {
        mutableStateMapOf<String, String>().apply {
            repo.store.settings.budgets.forEach { (k, v) -> this[k] = centsDigits((v * 100).roundToLong()) }
        }
    }
    var foodCap by remember {
        mutableStateOf(repo.store.settings.dailyFoodCapCents?.let(::centsDigits) ?: "")
    }
    var carry by remember { mutableStateOf(repo.store.settings.envelopeCarry) }
    var moveOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val canWrite = !repo.readOnly

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Button(
                enabled = canWrite && !saving,
                onClick = {
                    if (saving) return@Button
                    val limits = draft.mapNotNull { (k, v) ->
                        centsFromDigits(v).takeIf { it > 0L }?.let { k to it / 100.0 }
                    }.toMap()
                    val cap = centsFromDigits(foodCap).takeIf { it > 0L }
                    saving = true
                    onSave(cap, limits, carry)
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text(if (saving) "Saving…" else "Save limits", fontWeight = FontWeight.Bold) }
        },
    ) {
        BakiDialogHeader("Monthly caps & food fund", "limits for spending and daily food", "▦")
        if (!canWrite) Text("Read-only · enable writes in More → Allow writes", color = scheme.secondary, style = MaterialTheme.typography.bodyMedium)
        Text("Leave a field blank for no envelope. Base allocation applies every month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.s))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Carry unspent forward", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Text("Positive remainder rolls into next month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            BakiSwitch(checked = carry, onCheckedChange = { carry = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Daily food fund", color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
            CentsField(
                digits = foodCap,
                onDigitsChange = { foodCap = it },
                placeholder = "—",
                prefix = "",
                modifier = Modifier.width(110.dp),
                colors = bakiFieldColors(),
            )
        }
        Text(
            "This is the Food fund shown on Today. The Food row below is a separate monthly envelope; " +
                "setting one does not set the other.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.s))
        cats.forEachIndexed { index, c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Space.s)) {
                Icon(categoryIcon(c.id, c.name), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(IconSize.inline))
                Spacer(Modifier.width(Space.s))
                Text(c.name, color = scheme.onSurface, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge )
                CentsField(
                    digits = draft[c.id] ?: "",
                    onDigitsChange = { draft[c.id] = it },
                    placeholder = "—",
                    prefix = "",
                    modifier = Modifier.width(96.dp),
                    colors = bakiFieldColors(),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Move money between envelopes for this month.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { moveOpen = true }, enabled = cats.size > 1 && canWrite) {
                Text("Move", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
    if (moveOpen) {
        EnvelopeMoveDialog(repo, todayIso().take(7), cats.map { it.id to it.name }, onDismiss = { moveOpen = false })
    }
}

@Composable
internal fun EnvelopeMoveDialog(
    repo: BakiRepo,
    month: String,
    cats: List<Pair<String, String>>,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf(cats.firstOrNull()?.first ?: "") }
    var to by remember { mutableStateOf(cats.getOrNull(1)?.first ?: "") }
    var amount by remember { mutableStateOf("") }
    val value = centsFromDigits(amount) / 100.0
    BakiAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { BakiDialogHeader("Move envelope money", "virtual buckets", "↔") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text("From", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    cats.forEach { (id, name) ->
                        val on = from == id
                        Text(
                            name, color = if (on) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(min = Control.primary).clickable { from = id }.semantics { selected = on; role = Role.Tab },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Text("To", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    cats.forEach { (id, name) ->
                        val on = to == id
                        Text(
                            name, color = if (on) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(min = Control.primary).clickable { to = id }.semantics { selected = on; role = Role.Tab },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                CentsField(
                    digits = amount,
                    onDigitsChange = { amount = it },
                    label = "Amount (RM)",
                    prefix = "",
                    modifier = Modifier.fillMaxWidth(),
                    colors = bakiFieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = from.isNotBlank() && to.isNotBlank() && from != to && value > 0.0,
                onClick = {
                    scope.launch {
                        try {
                            repo.moveEnvelope(month, from, to, value)
                        } finally {
                            onDismiss()
                        }
                    }
                },
            ) { Text("Move", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = scheme.onSurfaceVariant) } },
    )
}


