package app.baki

import androidx.compose.material3.MaterialTheme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToLong

/** Fuel and wear per km, resolved against the shift's own km/L when it has one. */
data class CostRates(val fuel: Double, val wear: Double, val kmPerLitre: Double) {
    val total: Double get() = fuel + wear
}

fun costRates(cfg: Profit, shiftKmPerLitre: Double? = null): CostRates {
    val eff = if ((shiftKmPerLitre ?: 0.0) > 0) shiftKmPerLitre!! else cfg.kmPerLitre
    val fuel = if (eff > 0) cfg.fuelPrice / eff else 0.0
    return CostRates(fuel, cfg.wearPerKm, eff)
}

/** Odometer wins, then the entered km, then an estimate from hours at average speed. */
fun shiftKm(sh: Shift, cfg: Profit = Profit()): Double {
    val a = sh.odoStart; val b = sh.odoEnd
    if (a != null && b != null && b > a) return b - a
    if (sh.km > 0) return sh.km
    return sh.hours * cfg.avgSpeed
}

data class ShiftMetrics(
    val km: Double, val fuel: Double, val wear: Double, val running: Double,
    val gross: Double, val extraCost: Double, val grabFee: Double, val net: Double,
    val hrs: Double, val netHr: Double?,
    val grossCents: Long = cents(gross),
    val fuelCents: Long = cents(fuel),
    val wearCents: Long = cents(wear),
    val extraCostCents: Long = cents(extraCost),
    val grabFeeCents: Long = cents(grabFee),
    val overheadCents: Long = 0L,
) {
    /** Exact integer-cent running cost (fuel + wear). */
    val runningCents: Long get() = fuelCents + wearCents
    /** Exact integer-cent net profit: gross - running - extra - grabFee - overhead (zero float drift). */
    val netCents: Long get() = grossCents - runningCents - extraCostCents - grabFeeCents - overheadCents
    /** Exact integer-cent hourly net rate, or null when hours <= 0. */
    val netPerHourCents: Long? get() = if (hrs > 0.0) (netCents.toDouble() / hrs).roundToLong() else null
    /** Gross per km is a yield check that does not pretend to be net profit. */
    val grossPerKm: Double? get() = if (km > 0.01) gross / km else null
    /** Descriptive yield bands; deliberately independent of the configurable floor. */
    val band: String get() = when {
        netHr == null -> "none"
        netHr < 12 -> "quiet"
        netHr < 15 -> "slow"
        netHr < 20 -> "steady"
        netHr < 25 -> "good"
        else -> "peak"
    }
}

/**
 * Fixed costs per month: the loan instalment, plus road tax and car insurance spread evenly.
 * These are real money that the per-shift maths used to ignore.
 */
fun monthlyOverhead(profit: Profit): Double =
    profit.loanMonthly + profit.roadTaxYearly / 12.0 + profit.carInsuranceYearly / 12.0

fun monthDrivenHours(store: Store, month: String): Double =
    store.shifts.filter { it.date.startsWith(month) }.sumOf { it.hours }

/** Fixed costs apportioned over the hours actually driven that month, with an early-month floor. */
fun overheadPerHour(store: Store, month: String): Double {
    val hours = monthDrivenHours(store, month)
    if (hours <= 0.0) return 0.0
    val denom = if (month == todayIso().take(7) && hours < 20.0) {
        val cutoff = addDays(todayIso(), -30)
        val trailing30Hours = store.shifts.filter { it.date >= cutoff && it.date <= todayIso() }.sumOf { it.hours }
        maxOf(hours, trailing30Hours, 20.0)
    } else hours
    return monthlyOverhead(store.settings.profit) / denom
}

/** Gross needed for this shift shape to clear [target] per hour, all else unchanged. */
fun grossToClearTarget(m: ShiftMetrics, target: Double): Double? =
    if (m.hrs <= 0.01) null else m.gross + (target * m.hrs - m.net)

/** The one display/export definition: net after running cost, cover and fixed-cost apportionment. */
fun operatingMetrics(store: Store, sh: Shift): ShiftMetrics =
    shiftMetrics(sh, store.settings.profit, overheadPerHour(store, sh.date.take(7)))

fun shiftMetrics(sh: Shift, cfg: Profit = Profit(), overheadPerHour: Double = 0.0): ShiftMetrics {
    val c = costRates(cfg, sh.kmPerLitre)
    val km = shiftKm(sh, cfg)
    val fuel = km * c.fuel
    val wear = km * c.wear
    val running = fuel + wear
    val grossCents = sh.gross + sh.incentive
    val extraCostCents = if (sh.reimbursedTolls) 0L else sh.extra
    val grabFeeCents = sh.grabFee ?: cents(cfg.grabInsurance)
    val fuelCents = cents(fuel)
    val wearCents = cents(wear)
    val overheadCents = cents(overheadPerHour * sh.hours)
    // Preserve Double display fields for callers while deriving exact integer-cent accounting fields.
    val gross = grossCents / 100.0
    val extra = extraCostCents / 100.0
    val grabFee = grabFeeCents / 100.0
    val net = gross - running - extra - grabFee - overheadPerHour * sh.hours
    val netHr = if (sh.hours > 0) net / sh.hours else null
    return ShiftMetrics(
        km = km,
        fuel = fuel,
        wear = wear,
        running = running,
        gross = gross,
        extraCost = extra,
        grabFee = grabFee,
        net = net,
        hrs = sh.hours,
        netHr = netHr,
        grossCents = grossCents,
        fuelCents = fuelCents,
        wearCents = wearCents,
        extraCostCents = extraCostCents,
        grabFeeCents = grabFeeCents,
        overheadCents = overheadCents,
    )
}

/**
 * Precision tabular money display with non-breaking `RM\u00A0` prefix, bold whole digits,
 * and subtly stepped-down fractional cents.
 */
@Composable
fun BakiAmountText(
    cents: Long,
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
) {
    val formatted = rm(cents)
    val neg = formatted.startsWith("\u2212") || formatted.startsWith("-")
    val body = if (neg) formatted.drop(1) else formatted
    val signPrefix = when {
        neg -> "\u2212"
        signed && cents > 0L -> "+"
        else -> ""
    }
    val dot = body.lastIndexOf('.')
    val whole = if (dot >= 0) body.substring(0, dot) else body
    val frac = if (dot >= 0) body.substring(dot) else ""
    val baseSize = if (style.fontSize.isSpecified) style.fontSize else 16.sp
    val annotated = androidx.compose.ui.text.buildAnnotatedString {
        if (signPrefix.isNotEmpty()) append(signPrefix)
        pushStyle(
            androidx.compose.ui.text.SpanStyle(
                fontWeight = FontWeight.Medium,
                color = color.copy(alpha = 0.78f),
                fontSize = baseSize * 0.86f,
            ),
        )
        append("RM\u00A0")
        pop()
        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = color))
        append(whole)
        pop()
        if (frac.isNotEmpty()) {
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontWeight = FontWeight.SemiBold,
                    color = color.copy(alpha = 0.82f),
                    fontSize = baseSize * 0.84f,
                ),
            )
            append(frac)
            pop()
        }
    }
    Text(
        annotated,
        color = color,
        style = style.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
        modifier = modifier,
    )
}

/** Direction-aware spring per-digit slot reel; rolls up on increases, down on decreases, snaps under reduced motion. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RollingMoneyText(
    cents: Long,
    style: TextStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
    prefix: String = "RM\u00A0",
) {
    val reduced = LocalReducedMotion.current
    val sign = if (cents < 0L) "−" else ""
    val magText = if (cents == Long.MIN_VALUE) "92,233,720,368,547,758.08" else rm(kotlin.math.abs(cents))
    val text = sign + prefix + magText
    if (reduced) {
        Text(text, color = color, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1, modifier = modifier)
        return
    }
    var prevCents by remember { mutableStateOf(cents) }
    val direction = if (cents >= prevCents) 1 else -1
    LaunchedEffect(cents) { prevCents = cents }
    val motion = MaterialTheme.motionScheme
    Row(modifier) {
        text.forEachIndexed { idx, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(motion.fastSpatialSpec()) { full -> direction * (full / 2) } + fadeIn(motion.fastEffectsSpec()))
                        .togetherWith(slideOutVertically(motion.fastSpatialSpec()) { full -> -direction * (full / 2) } + fadeOut(motion.fastEffectsSpec()))
                },
                label = "roll-$idx",
            ) { c ->
                Text(c.toString(), color = color, style = style.copy(fontFeatureSettings = "tnum"), maxLines = 1)
            }
        }
    }
}

/**
 * The app's one animated figure: the value eases to its new amount so the digits change in place
 * rather than snapping. Shared by every hero number so Spending, Shifts and Summary move exactly
 * like Today does.
 *
 * It enters at zero, so opening a page counts the figure up instead of showing it already settled —
 * and any later change (a category filter, a month) animates from wherever it was.
 */
@Composable
fun EasedMoney(
    cents: Long,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    prefix: String = "RM ",
) {
    val reducedMotion = LocalReducedMotion.current
    var fromCents by remember { mutableStateOf(cents) }
    var toCents by remember { mutableStateOf(cents) }
    val progress = remember { Animatable(1f) }
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(cents, reducedMotion) {
        if (cents == toCents && progress.value == 1f) return@LaunchedEffect
        val cur = fromCents + ((toCents - fromCents).toDouble() * progress.value.toDouble()).roundToLong()
        fromCents = cur
        toCents = cents
        if (reducedMotion) {
            fromCents = cents
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = motion.defaultSpatialSpec(),
            )
        }
    }
    val displayCents = if (progress.value >= 1f) toCents
    else fromCents + ((toCents - fromCents).toDouble() * progress.value.toDouble()).roundToLong()
    Text(
        prefix + rm(displayCents),
        color = color,
        style = style,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 18.sp,
            maxFontSize = if (style.fontSize.isSpecified) style.fontSize else 57.sp,
            stepSize = 1.sp,
        ),
        modifier = modifier,
    )
}

/** Normalize a money field as the user types: digits, one decimal point, at most 2 decimals. */
fun cleanMoneyInput(raw: String): String {
    val normalized = raw.replace(',', '.').filter { it.isDigit() || it == '.' }
    val firstDot = normalized.indexOf('.')
    if (firstDot < 0) return normalized.take(9)
    val whole = normalized.substring(0, firstDot).take(9)
    val fraction = normalized.substring(firstDot + 1).filter { it.isDigit() }.take(2)
    return "$whole.$fraction"
}

/** Exact cents parser for user-entered ringgit strings; avoids Double rounding at the boundary. */
fun parseMoneyCents(raw: String): Long? {
    val clean = cleanMoneyInput(raw)
    if (clean.isBlank() || clean == ".") return null
    val whole = clean.substringBefore('.').ifBlank { "0" }.toLongOrNull() ?: return null
    val fraction = clean.substringAfter('.', "").padEnd(2, '0').take(2).toLongOrNull() ?: 0L
    return whole * 100 + fraction
}
