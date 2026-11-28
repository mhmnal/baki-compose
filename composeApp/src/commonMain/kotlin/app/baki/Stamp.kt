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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class StampTone { Lime, Outline, Pine }

/** A ledger stamp: square, monospace, and reserved for meaningful state. */
@Composable
fun BakiStamp(
    text: String,
    tone: StampTone = StampTone.Outline,
    dot: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fill = when (tone) {
        StampTone.Lime -> BakiBoardEdge
        StampTone.Outline -> scheme.surface.copy(alpha = 0.55f)
        StampTone.Pine -> scheme.primary
    }
    val ink = when (tone) {
        StampTone.Lime -> BakiCover
        StampTone.Outline -> scheme.onSurfaceVariant
        StampTone.Pine -> scheme.onPrimary
    }
    Surface(
        modifier = modifier,
        shape = ReceiptCorner,
        color = fill,
        contentColor = ink,
        border = BorderStroke(1.dp, if (tone == StampTone.Outline) scheme.outline.copy(alpha = 0.55f) else ColorTransparent),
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
