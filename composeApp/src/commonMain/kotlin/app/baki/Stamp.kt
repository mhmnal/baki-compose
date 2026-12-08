package app.baki

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class StampTone { Lime, Outline, Pine, Alert }

/** A ledger stamp: square, monospace, and reserved for meaningful state. */
@Composable
fun BakiStamp(
    text: String,
    tone: StampTone = StampTone.Outline,
    dot: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val board = LocalBakiBoard.current
    val fill = when (tone) {
        StampTone.Lime -> scheme.tertiaryContainer
        StampTone.Outline -> scheme.surface.copy(alpha = 0.55f)
        StampTone.Pine -> scheme.primary
        StampTone.Alert -> scheme.secondaryContainer
    }
    val ink = when (tone) {
        StampTone.Lime -> scheme.onTertiaryContainer
        StampTone.Outline -> scheme.onSurfaceVariant
        StampTone.Pine -> scheme.onPrimary
        StampTone.Alert -> scheme.onSecondaryContainer
    }
    val reduceMotion = LocalReducedMotion.current
    var lastText by remember { mutableStateOf(text) }
    var lastTone by remember { mutableStateOf(tone) }
    val press = remember { Animatable(1f) }
    LaunchedEffect(text, tone, reduceMotion) {
        if (text != lastText || tone != lastTone) {
            lastText = text
            lastTone = tone
            if (reduceMotion) {
                press.snapTo(1f)
            } else {
                press.snapTo(0.84f)
                press.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 620f))
            }
        }
    }
    Surface(
        modifier = modifier.graphicsLayer { scaleX = press.value; scaleY = press.value },
        shape = ReceiptCorner,
        color = fill,
        contentColor = ink,
        border = BorderStroke(
            1.dp,
            when (tone) {
                StampTone.Outline -> scheme.outline.copy(alpha = 0.55f)
                StampTone.Lime -> scheme.tertiary.copy(alpha = 0.45f)
                else -> ColorTransparent
            },
        ),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (dot) Box(Modifier.size(6.dp).clip(CircleShape).background(ink))
            Text(
                text.uppercase(),
                fontFamily = LocalBakiMono.current,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private val ColorTransparent = androidx.compose.ui.graphics.Color.Transparent
