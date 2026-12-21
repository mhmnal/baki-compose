package app.baki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Tracks active frosted sheets so the app root applies frame-0 GPU Modifier.blur() behind them. */
internal object BakiSheetOverlayState {
    var openCount by mutableIntStateOf(0)
}

/**
 * Standard Material 3 modal bottom sheet.
 *
 * The sheet owns the scrim, drag handle, 28dp shape and dismiss gesture. Instead of flaky
 * cross-window `FLAG_BLUR_BEHIND`, it signals [BakiSheetOverlayState] so Compose blurs the
 * underlying app directly on the GPU from frame 0 with zero scroll delay or wallpaper conflict.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BakiSheet(
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val reduced = LocalReducedMotion.current
    val seam = remember { Animatable(0f) }
    val entrance = remember { Animatable(if (reduced) 1f else 0f) }
    val enterSpec = BakiMotion.fastSpatialFloat()
    LaunchedEffect(Unit) {
        if (reduced) seam.snapTo(1f) else seam.animateTo(1f, tween(460))
    }
    LaunchedEffect(Unit) {
        if (!reduced) entrance.animateTo(1f, enterSpec)
    }
    val seamColor = MaterialTheme.colorScheme.primary
    val highContrast = LocalBakiHighContrast.current
    val blurActive = rememberSheetBlurSupported(enabled = !reduced && !highContrast)

    DisposableEffect(blurActive) {
        if (blurActive) BakiSheetOverlayState.openCount++
        onDispose {
            if (blurActive) {
                BakiSheetOverlayState.openCount = (BakiSheetOverlayState.openCount - 1).coerceAtLeast(0)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (blurActive) 0.90f else 0.98f),
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
        ),
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = if (blurActive) 0.30f else 0.44f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) },
        tonalElevation = 0.dp,
    ) {
        PlatformApplySheetBlur(enabled = blurActive, blurRadiusDp = 18f)
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (reduced) Modifier
                    else Modifier.graphicsLayer {
                        alpha = entrance.value
                        translationY = (1f - entrance.value) * 14.dp.toPx()
                    },
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
        val seamAlpha = (sin(seam.value * PI).toFloat() * 0.34f).coerceIn(0f, 0.34f)
        Canvas(Modifier.fillMaxWidth().height(1.dp)) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, seamColor.copy(alpha = seamAlpha), Color.Transparent),
                ),
                topLeft = Offset.Zero,
            )
        }
        Column(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = Space.ml)
                    .padding(top = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                content()
            }
            if (footer != null) {
                val seamAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (scrollState.canScrollForward) 0.45f else 0f,
                    animationSpec = BakiMotion.tweenOrSnap(150),
                    label = "sheetSeam",
                )
                androidx.compose.material3.HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = seamAlpha),
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = Space.ml)
                        .padding(top = Space.m, bottom = Space.xl),
                ) {
                    footer()
                }
            } else {
                androidx.compose.foundation.layout.Spacer(
                    Modifier.imePadding().navigationBarsPadding().height(Space.ml),
                )
            }
        }
    }    }
}
