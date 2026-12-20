package app.baki

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import baki_compose.composeapp.generated.resources.Res
import baki_compose.composeapp.generated.resources.bricolage_grotesque_variable
import org.jetbrains.compose.resources.Font
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The design system: spacing, radii, opacity and type.
 *
 * Everything visual should come from here rather than a literal in a screen, so the app reads as
 * one product and a change lands everywhere at once.
 */

object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    /** the 20 dp step the dialogs and cards already use */
    val ml = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
}


/** Overlay opacities, named by intent so they stop being magic numbers. */
/** The only four icon sizes: inline with text, leading a row, in the nav bar, and a hero glyph. */
object IconSize {
    val inline = 16.dp
    val row = 20.dp
    val bar = 24.dp
    val hero = 40.dp
}

/** Control heights: every interactive control clears the 48dp accessibility floor. */
object Control {
    val primary = 48.dp
    val secondary = 48.dp
}

/** Receipt stamp/pill corners; general cards keep the Material shape scale. */
val ReceiptCorner = RoundedCornerShape(20.dp)
/** Desktop Vault Masthead corners. */
val MastheadShape = RoundedCornerShape(Space.ml)

/** M3E connected-group geometry and shared icon-well tokens. */
object GroupTokens {
    val OuterRadius = Space.ml
    val InnerRadius = Space.xs
    val DefaultGap = Space.xxs
    val LedgerGap = 0.dp
    val IconWellSize = 40.dp
    val IconWellShape: RoundedCornerShape = RoundedCornerShape(12.dp)

    fun itemShape(index: Int, count: Int): RoundedCornerShape = when {
        count <= 1 -> RoundedCornerShape(OuterRadius)
        index == 0 -> RoundedCornerShape(
            topStart = OuterRadius, topEnd = OuterRadius,
            bottomStart = InnerRadius, bottomEnd = InnerRadius,
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = InnerRadius, topEnd = InnerRadius,
            bottomStart = OuterRadius, bottomEnd = OuterRadius,
        )
        else -> RoundedCornerShape(InnerRadius)
    }
}

fun m3eGroupShape(index: Int, count: Int): RoundedCornerShape = GroupTokens.itemShape(index, count)

/** Shared section header + connected item container. Header aligns to the group edge. */
@Composable
fun ConnectedGroup(
    header: String? = null,
    modifier: Modifier = Modifier,
    itemSpacing: Dp = GroupTokens.DefaultGap,
    headerSubtext: String? = null,
    trailingHeaderText: String? = null,
    trailingHeaderColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        header,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (headerSubtext != null) {
                        Text(
                            headerSubtext,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                if (trailingHeaderText != null) {
                    Text(
                        trailingHeaderText,
                        color = trailingHeaderColor,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(itemSpacing), content = content)
    }
}

/** M3 Expressive connected button segment shape: pill when selected, 20dp outer / 4dp inner when resting. */
fun m3eSegmentShape(index: Int, count: Int, selected: Boolean): RoundedCornerShape = when {
    selected || count <= 1 -> RoundedCornerShape(percent = 50)
    index == 0 -> RoundedCornerShape(topStart = Space.ml, bottomStart = Space.ml, topEnd = Space.xs, bottomEnd = Space.xs)
    index == count - 1 -> RoundedCornerShape(topStart = Space.xs, bottomStart = Space.xs, topEnd = Space.ml, bottomEnd = Space.ml)
    else -> RoundedCornerShape(Space.xs)
}

/** Parametric 10-lobe Baki seal morphing smoothly to a circle at sealAmount = 0f. */
fun bakiSealMorphShape(sealAmount: Float): androidx.compose.ui.graphics.Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = min(size.width, size.height) * 0.475f
    val steps = 96
    for (i in 0 until steps) {
        val theta = 2.0 * PI * i / steps
        val r = baseR * (1f + 0.052f * sealAmount * cos(10.0 * theta).toFloat())
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** M3 Expressive morphing FAB shape: Baki seal at rest -> circle when open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberM3eFabShape(open: Boolean): androidx.compose.ui.graphics.Shape {
    val reduced = LocalReducedMotion.current
    val motion = MaterialTheme.motionScheme
    val sealAmount by animateFloatAsState(
        targetValue = if (open) 0f else 1f,
        animationSpec = if (reduced) snap() else motion.defaultSpatialSpec(),
        label = "m3eFabShape",
    )
    return remember(sealAmount) { bakiSealMorphShape(sealAmount) }
}

/** Docked action tab: resting squircle radius, and the tighter press/open radius. */
val ActionTabRadius = 16.dp
val ActionTabPressedRadius = 22.dp
/** Recessed socket padding around the docked action tab. */
val ActionMoat = 6.dp

/** Square icon stamp for instruments and navigation, never for actions. */
val InstrumentStampShape = RoundedCornerShape(12.dp)
/** QS-style squircle inside connected receipt rows. */
val IconWellShape = RoundedCornerShape(12.dp)

/** The one empty state: an open ruled blank with one stamp. */
@Composable
fun EmptyState(
    title: String,
    hint: String? = null,
    stamp: String = "no activity",
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    BlankLedger(
        stamp = stamp,
        title = title,
        hint = hint.orEmpty(),
        modifier = modifier.padding(vertical = if (compact) Space.xs else Space.l),
    )
}

/**
 * Official M3 Expressive connected button group primitive.
 *
 * 2dp inner spacing, fully rounded outer edges, square inner edges, and shape-morphing on the
 * selected item. Use only for single-select choices that used to be segmented controls.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectedChoiceGroup(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = androidx.compose.material3.ToggleButtonDefaults.toggleButtonColors(
        containerColor = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurfaceVariant,
        checkedContainerColor = scheme.secondaryContainer,
        checkedContentColor = scheme.onSecondaryContainer,
    )
    Row(
        modifier = modifier.semantics { selectableGroup() },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val checked = selected == label
            androidx.compose.material3.ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) PlatformEffects.haptic(Haptic.SegmentTick)
                    onSelect(label)
                },
                shapes = when {
                    options.size == 1 -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                    index == 0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = colors,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Control.primary)
                    .testTag("baki-choice")
                    .semantics { role = androidx.compose.ui.semantics.Role.RadioButton },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Space.s, vertical = Space.xs),
            ) {
                Text(
                    label,
                    style = if (checked) MaterialTheme.typography.labelLargeEmphasized
                    else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** M3 Expressive shape-morphing filter chip: crisp rounded rect when idle, full pill when selected. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun morphChipShape(selected: Boolean): androidx.compose.ui.graphics.Shape {
    val reduced = LocalReducedMotion.current
    val radius by animateDpAsState(
        targetValue = if (selected) 20.dp else 10.dp,
        animationSpec = if (reduced) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "chip-morph",
    )
    return RoundedCornerShape(radius)
}


/** Shared nested scheme for content placed on a tinted card. Kept testable so card contrast cannot regress. */
internal fun md3CardScheme(
    base: androidx.compose.material3.ColorScheme,
    container: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
): androidx.compose.material3.ColorScheme = base.copy(
    onSurface = contentColor,
    onSurfaceVariant = contentColor.copy(alpha = 0.72f),
    surface = container,
    surfaceContainer = container,
    surfaceContainerLow = container,
    surfaceContainerHigh = container,
    primary = if (container == base.primaryContainer) contentColor else base.primary,
    onPrimary = if (container == base.primaryContainer) container else base.onPrimary,
)

/**
 * A compact, shaped back/forward control used by the day and month navigators.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapeNavButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ink: Color = MaterialTheme.colorScheme.onSurface,
) {
    val interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier
            .size(48.dp)
            .bakiPressSquish(interactionSource)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (enabled) background else background.copy(alpha = 0.35f))
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = androidx.compose.material3.ripple()) {
                PlatformEffects.haptic(Haptic.Tick)
                onClick()
            }
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) ink else ink.copy(alpha = 0.40f),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
    }
}

/** Consistent expressive heading for the remaining dialog shells. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiDialogHeader(
    title: String,
    subtitle: String? = null,
    symbol: String = "",
    background: Color = MaterialTheme.colorScheme.tertiaryContainer,
    ink: Color = MaterialTheme.colorScheme.onTertiaryContainer,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            if (symbol.isBlank()) {
                androidx.compose.material3.Icon(
                    BakiIcons.Sparkle,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(IconSize.row),
                )
            } else {
                Text(symbol, color = ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
        Column {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            if (subtitle != null) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Dynamic M3E variable width for Bricolage Grotesque hero numerals:
 * wide & sculptural on small numbers (0.00 / 81.60), gracefully tightening on 3–4+ digit totals.
 */
fun heroDigitWidthFor(cents: Long): Float {
    val wholeDigits = kotlin.math.abs(cents / 100L).toString().length
    return when {
        wholeDigits <= 2 -> 96f
        wholeDigits == 3 -> 86f
        else -> 76f
    }
}

/** Bricolage Grotesque variable (weight + width + optical size) for expressive hero & title numerals. */
@Composable
fun bakiDisplayVariableFontFamily(
    weight: Int,
    width: Float,
    opticalSize: Float = 72f,
): FontFamily {
    val w = weight.coerceIn(200, 800)
    val wd = width.coerceIn(75f, 100f)
    val opsz = opticalSize.coerceIn(12f, 96f)
    return FontFamily(
        Font(
            Res.font.bricolage_grotesque_variable,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w),
                FontVariation.width(wd),
                FontVariation.Setting("opsz", opsz),
            ),
        ),
    )
}

/** Backwards-compatible alias delegating to Bricolage Grotesque variable display font. */
@Composable
fun archivoVariableFontFamily(weight: Int, width: Float): FontFamily =
    bakiDisplayVariableFontFamily(weight = weight, width = width, opticalSize = 72f)

/** The phone's section voice: monospace, slash-prefixed, one size family. */
@Composable
internal fun PhoneSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val label = text.removePrefix("/ ").removePrefix("/")
    Text(
        label,
        modifier = modifier.semantics { heading() },
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = style.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Hero display size; relative roles are derived in the amount composition. */
val BakiHeroFontSize = 150.sp


/** The desk gets a slightly larger workhorse scale than the phone. */
fun desktopTypography(base: Typography): Typography = base.copy(
    bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    bodyMedium = base.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
    bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp),
    labelSmall = base.labelSmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
    labelMedium = base.labelMedium.copy(fontSize = 13.sp, lineHeight = 16.sp),
    labelLarge = base.labelLarge.copy(fontSize = 15.sp, lineHeight = 19.sp),
    titleSmall = base.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp),
    titleMedium = base.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp),
)

/** Geometric Dieter Rams / Braun brand mark; adopts wallpaper dynamic tokens when Dynamic Color is active. */
@Composable
fun BakiBrandMark(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 24.dp) {
    val scheme = MaterialTheme.colorScheme
    val dynamic = LocalBakiDynamicColor.current
    Box(
        modifier
            .size(size)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(if (dynamic) scheme.primaryContainer else scheme.onSurface),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(6.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (dynamic) scheme.primary else BraunSignalVermilionDark),
        )
    }
}

/** M3E accounting bar: rounded fill, no instrument ticks. */
@Composable
fun BraunGaugeBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
) {
    val p = progress.coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(androidx.compose.foundation.shape.CircleShape),
    ) {
        drawRect(color = trackColor)
        if (p > 0f) {
            drawRect(color = color, size = androidx.compose.ui.geometry.Size(size.width * p, size.height))
        }
    }
}


/** A 1 dp top-edge rim, drawn inside the already clipped card bounds. */
fun Modifier.qsInnerRimLight(
    cornerRadius: Dp = 28.dp,
    highlightAlpha: Float = 0.14f,
    midAlpha: Float = 0.03f,
): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = highlightAlpha),
            0.35f to Color.White.copy(alpha = midAlpha),
            1.0f to Color.Transparent,
        ),
        cornerRadius = CornerRadius(cornerRadius.toPx()),
        style = Stroke(width = stroke),
    )
}

@Composable
internal fun M3eEmptyState(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = Space.l, horizontal = Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            title,
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            subtitle,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun M3eLoadingWave(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = LocalReducedMotion.current
    val phase = if (reduced) {
        0f
    } else {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "m3e-wave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (kotlin.math.PI * 2.0).toFloat(),
            animationSpec = androidx.compose.animation.core.infiniteRepeatable<Float>(
                animation = androidx.compose.animation.core.tween<Float>(
                    durationMillis = 1200,
                    easing = androidx.compose.animation.core.LinearEasing,
                ),
            ),
            label = "m3e-wave-phase",
        ).value
    }
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(6.dp)) {
        if (reduced) {
            drawRoundRect(
                color = color.copy(alpha = 0.7f),
                cornerRadius = CornerRadius(size.height / 2f),
            )
        } else {
            val midY = size.height / 2f
            val amp = (size.height * 0.34f).coerceAtLeast(1.5f)
            val path = androidx.compose.ui.graphics.Path()
            val step = 4f
            var x = 0f
            while (x <= size.width) {
                val y = midY + kotlin.math.sin((x / 18.dp.toPx()) * kotlin.math.PI.toFloat() + phase) * amp
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += step
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
    }
}

/**
 * Android 17 M3E press shape-morph + subtle scale spring.
 * Tightens corners on press (e.g. 24.dp pill -> 12.dp squircle) with snappy spatial spring.
 */
@Composable
internal fun rememberM3ePressFeedback(
    interactionSource: androidx.compose.foundation.interaction.InteractionSource,
    restingCorner: Dp = 24.dp,
    pressedCorner: Dp = 12.dp,
): Pair<RoundedCornerShape, Float> {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val corner by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (pressed) pressedCorner else restingCorner,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "m3e-press-corner",
    )
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.96f else 1f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else BakiMotion.fastSpatialFloat(),
        label = "m3e-press-scale",
    )
    return RoundedCornerShape(corner) to scale
}

/**
 * Android 17 Pixel-style expressive Switch: check icon inside the active thumb and
 * differentiated Pixel LRA ToggleOn / ToggleOff haptics.
 */
@Composable
internal fun BakiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = { next ->
            PlatformEffects.haptic(if (next) Haptic.ToggleOn else Haptic.ToggleOff)
            onCheckedChange(next)
        },
        enabled = enabled,
        modifier = modifier,
        thumbContent = if (checked) {
            {
                androidx.compose.material3.Icon(
                    imageVector = BakiIcons.Check,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = scheme.onPrimary,
            checkedTrackColor = scheme.primary,
            uncheckedThumbColor = scheme.onSurfaceVariant,
            uncheckedTrackColor = scheme.surfaceContainerLow,
            uncheckedBorderColor = scheme.outline,
        ),
    )
}

/**
 * Android 17 M3E connected segmented pill group (outer 20.dp / inner 4.dp, press morph + SegmentTick).
 */
@Composable
internal fun BakiSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val interaction = androidx.compose.runtime.remember {
                androidx.compose.foundation.interaction.MutableInteractionSource()
            }
            val pressed by interaction.collectIsPressedAsState()
            val reduced = LocalReducedMotion.current
            val outer = GroupTokens.OuterRadius
            val inner = if (pressed && !reduced) 10.dp else GroupTokens.InnerRadius
            val shape = when {
                options.size <= 1 -> RoundedCornerShape(outer)
                idx == 0 -> RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
                idx == options.lastIndex -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
                else -> RoundedCornerShape(inner)
            }
            androidx.compose.material3.Surface(
                onClick = {
                    if (!selected) {
                        PlatformEffects.haptic(Haptic.SegmentTick)
                        onSelect(idx)
                    }
                },
                interactionSource = interaction,
                shape = shape,
                color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
