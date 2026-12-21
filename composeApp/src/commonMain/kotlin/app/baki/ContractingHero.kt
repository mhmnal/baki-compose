package app.baki

import androidx.compose.foundation.background

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Shared M3E contracting hero layout for all 5 main tabs (Today, Spend, Shifts, Stats, Plan).
 *
 * Smoothly contracts the hero into a pinned compact pill on scroll up, auto-expands with an
 * M3E spring when scrolled/flung back to item 0, and stays PullToRefreshBox-safe by intercepting
 * downward expand gestures in onPreScroll directly on the inner LazyColumn.
 */
@Composable
internal fun M3eContractingHeroScaffold(
    listState: LazyListState,
    resetKey: Any = Unit,
    compactLabel: String,
    compactCents: Long,
    accentAmount: Boolean = false,
    topBar: (@Composable () -> Unit)? = null,
    expandedHero: @Composable () -> Unit,
    content: @Composable ColumnScope.(scrollModifier: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val maxCollapsePx = with(density) { 104.dp.toPx() }
    var collapsePx by remember(resetKey) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val heroCollapsed by remember(maxCollapsePx, listState, resetKey) {
        derivedStateOf { collapsePx >= maxCollapsePx * 0.45f || listState.firstVisibleItemIndex > 0 }
    }
    var prevCollapsed by remember(resetKey) { mutableStateOf(false) }
    LaunchedEffect(heroCollapsed) {
        if (heroCollapsed != prevCollapsed) {
            prevCollapsed = heroCollapsed
            PlatformEffects.haptic(Haptic.SegmentTick)
        }
    }
    val atListTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
    }
    var hasScrolledPastTop by remember(resetKey) { mutableStateOf(false) }
    LaunchedEffect(atListTop, listState.isScrollInProgress) {
        if (!atListTop) {
            hasScrolledPastTop = true
        } else if (hasScrolledPastTop && !listState.isScrollInProgress && collapsePx > 0f) {
            collapsePx = 0f
            hasScrolledPastTop = false
        }
    }
    val heroNestedScroll = remember(maxCollapsePx, listState, resetKey) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f && collapsePx < maxCollapsePx) {
                    val prev = collapsePx
                    collapsePx = (collapsePx - dy).coerceIn(0f, maxCollapsePx)
                    return Offset(0f, -(collapsePx - prev))
                }
                if (dy > 0f && collapsePx > 0f && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    val prev = collapsePx
                    collapsePx = (collapsePx - dy).coerceIn(0f, maxCollapsePx)
                    return Offset(0f, prev - collapsePx)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy > 0f && collapsePx > 0f && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    val prev = collapsePx
                    collapsePx = (collapsePx - dy).coerceIn(0f, maxCollapsePx)
                    return Offset(0f, prev - collapsePx)
                }
                return Offset.Zero
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = 6.dp)) {
            if (topBar != null) {
                topBar()
                Spacer(Modifier.height(Space.s))
            }
            AnimatedContent(
                targetState = heroCollapsed,
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val sizeSpring = spring<IntSize>(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                        val scaleSpring = spring<Float>(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = scaleSpring))
                            .togetherWith(fadeOut(tween(130)) + scaleOut(targetScale = 0.94f))
                            .using(SizeTransform(clip = true) { _, _ -> sizeSpring })
                    }
                },
                label = "m3eHeroMorph",
            ) { collapsed ->
                if (!collapsed) {
                    Box(
                        Modifier.fillMaxWidth().graphicsLayer {
                            // Read collapsePx strictly inside graphicsLayer (draw phase only) so
                            // scrolling the first 104dp causes zero recompositions of expandedHero().
                            val frac = if (maxCollapsePx > 0f) (collapsePx / maxCollapsePx).coerceIn(0f, 1f) else 0f
                            val scaleAnticipation = if (reduced) 1f else 1f - (frac * 0.045f)
                            val alphaAnticipation = if (reduced) 1f else 1f - (frac * 0.22f)
                            scaleX = scaleAnticipation
                            scaleY = scaleAnticipation
                            alpha = alphaAnticipation
                        },
                    ) { expandedHero() }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        CompactHeroPill(
                            label = compactLabel,
                            cents = compactCents,
                            accentAmount = accentAmount,
                            onClick = {
                                PlatformEffects.haptic(Haptic.ToggleOn)
                                scope.launch {
                                    collapsePx = 0f
                                    listState.animateScrollToItem(0)
                                }
                            },
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.28f),
                                            androidx.compose.ui.graphics.Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                    }
                }
            }
        }
        content(Modifier.nestedScroll(heroNestedScroll))
    }
}

@Composable
private fun CompactHeroPill(
    label: String,
    cents: Long,
    accentAmount: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val (pressShape, pressScale) = rememberM3ePressFeedback(interaction, restingCorner = 28.dp, pressedCorner = 16.dp)
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = pressShape,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
        modifier = Modifier.graphicsLayer { scaleX = pressScale; scaleY = pressScale },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
                RollingMoneyText(
                    cents = cents,
                    color = if (accentAmount) scheme.primary else scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
            Text(
                "Back to top",
                color = scheme.primary,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}
