package app.baki

import androidx.compose.material3.toShape

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong


/** Net per day across the month, as bars above and below a zero line. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HoursHeatmap(store: Store, precomputedBlocks: List<HourBlock>? = null) {
    val scheme = MaterialTheme.colorScheme
    val blocks = precomputedBlocks ?: remember(store) { hourHeatmap(store) }
    if (blocks.isEmpty()) return
    val peak = blocks.maxOf { it.rate }.coerceAtLeast(1.0)
    val days = listOf("M", "T", "W", "T", "F", "S", "S")
    val shortDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    var selected by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var hovered by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Spacer(Modifier.width(Space.l))
            listOf("00", "04", "08", "12", "16", "20").forEach {
                Text(it, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(Modifier.height(3.dp))
        val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(blocks) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val labelW = Space.l.toPx()
                            val gridW = (size.width - labelW).coerceAtLeast(1f)
                            val b = (((pos.x - labelW) / gridW) * 6f).toInt().coerceIn(0, 5)
                            val d = ((pos.y / size.height.coerceAtLeast(1)) * 7f).toInt().coerceIn(0, 6)
                            if (selected != (d to b)) {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                selected = d to b
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val labelW = Space.l.toPx()
                            val gridW = (size.width - labelW).coerceAtLeast(1f)
                            val b = (((change.position.x - labelW) / gridW) * 6f).toInt().coerceIn(0, 5)
                            val d = ((change.position.y / size.height.coerceAtLeast(1)) * 7f).toInt().coerceIn(0, 6)
                            if (selected != (d to b)) {
                                PlatformEffects.haptic(Haptic.SegmentTick)
                                selected = d to b
                            }
                        },
                    )
                },
        ) {
        for (d in 0..6) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(days[d], color = scheme.onSurfaceVariant, modifier = Modifier.width(Space.l), style = MaterialTheme.typography.labelSmall)
                for (b in 0..5) {
                    val cell = blocks.firstOrNull { it.day == d && it.block == b }
                    val rate = cell?.rate ?: 0.0
                    val has = (cell?.hours ?: 0.0) >= 0.25
                    val fraction = if (has) (rate / peak).coerceIn(0.08, 1.0).toFloat() else 0f
                    val start = "%02d:00".format(b * 4)
                    val end = "%02d:00".format((b + 1) * 4)
                    val isSel = selected == (d to b)
                    val cellInter = remember { MutableInteractionSource() }
                    val isHov by cellInter.collectIsHoveredAsState()
                    LaunchedEffect(isHov) {
                        if (isHov) hovered = d to b else if (hovered == (d to b)) hovered = null
                    }
                    val blockDescription = if (has) {
                        "${dayNames[d]} $start–$end, RM ${rm((rate * 100.0).roundToLong())} per hour"
                    } else {
                        "${dayNames[d]} $start–$end, no driving"
                    }
                    val isPeak = has && rate >= peak * 0.999
                    val cellBg = when {
                        !has -> scheme.surfaceContainerHigh
                        isPeak -> scheme.tertiary
                        else -> scheme.onSurface.copy(alpha = 0.14f + fraction * 0.72f)
                    }
                    val cellShape = MaterialTheme.shapes.extraSmall
                    val cellScale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (isSel) 1.08f else 1f,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "heatCellPop",
                    )
                    Box(
                        Modifier.weight(1f).height(22.dp)
                            .graphicsLayer { scaleX = cellScale; scaleY = cellScale }
                            .clip(cellShape)
                            .background(cellBg)
                            .border(
                                width = if (isSel) 1.5.dp else 0.5.dp,
                                color = if (isSel) scheme.secondary else scheme.outlineVariant.copy(alpha = 0.45f),
                                shape = cellShape,
                            )
                            .hoverable(cellInter)
                            .clickable(interactionSource = cellInter, indication = androidx.compose.foundation.LocalIndication.current) {
                                PlatformEffects.haptic(Haptic.Tick)
                                selected = if (isSel) null else (d to b)
                            }
                            .semantics { contentDescription = blockDescription },
                    )
                }
            }
        }
        }
        Spacer(Modifier.height(Space.s))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.xxs),
        ) {
            Text("Low", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            listOf(0f, 0.28f, 0.52f, 0.76f, 1f).forEach { step ->
                Box(
                    Modifier
                        .size(width = 14.dp, height = 10.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(
                            if (step == 0f) scheme.surfaceContainerHigh
                            else scheme.onSurface.copy(alpha = 0.14f + step * 0.72f),
                        ),
                )
            }
            Text("High", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(Space.xs))
            Box(
                Modifier
                    .size(width = 14.dp, height = 10.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(scheme.tertiary),
            )
            Text("Peak", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
        val active = selected ?: hovered
        androidx.compose.animation.AnimatedVisibility(
            visible = active != null,
            enter = androidx.compose.animation.fadeIn(BakiMotion.tweenOrSnap(BakiMotion.TabFadeMs)) +
                androidx.compose.animation.expandVertically(BakiMotion.tweenOrSnap(180)),
            exit = androidx.compose.animation.fadeOut(BakiMotion.tweenOrSnap(120)) +
                androidx.compose.animation.shrinkVertically(BakiMotion.tweenOrSnap(150)),
        ) {
        active?.let { (d, b) ->
            val cell = blocks.firstOrNull { it.day == d && it.block == b }
            val start = "%02d:00".format(b * 4)
            val end = "%02d:00".format((b + 1) * 4)
            Spacer(Modifier.height(Space.xs))
            Text(
                if (cell != null && cell.hours >= 0.25) {
                    "${shortDays[d]} $start–$end · RM ${rm((cell.rate * 100.0).roundToLong())}/hr · ${"%.1f".format(cell.hours)}h"
                } else {
                    "${shortDays[d]} $start–$end · no driving"
                },
                color = scheme.onSurface,
                fontFamily = LocalBakiMono.current,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        }
    }
}


