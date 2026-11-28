package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Lime board edge; the only coloured depth in the system. */
val BakiBoardEdge = Color(0xFFDFF56A)

/** A bound ledger board: square corners with one cut at the bottom-right. */
class CoverShape(private val cut: Dp = 26.dp) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height) * 0.45f)
        val path = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(2.dp.value * density.density, 2.dp.value * density.density)))
            moveTo(size.width - c, size.height)
            lineTo(size.width, size.height - c)
            lineTo(size.width, size.height)
            close()
        }
        // Cut the bottom-right corner out of the rounded board.
        val cutPath = Path().apply {
            moveTo(size.width - c, size.height + 1f)
            lineTo(size.width + 1f, size.height - c)
            lineTo(size.width + 1f, size.height + 1f)
            close()
        }
        return Outline.Generic(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, path, cutPath))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BakiSeal(modifier: Modifier = Modifier) {
    Box(modifier.size(26.dp)) {
        Box(
            Modifier.matchParentSize().clip(MaterialShapes.SoftBurst.toShape())
                .background(BakiCoverInk.copy(alpha = 0.24f)),
        )
        Box(
            Modifier.matchParentSize().padding(3.dp).clip(MaterialShapes.SoftBurst.toShape())
                .background(BakiCoverInk.copy(alpha = 0.82f)),
        )
    }
}

/** Cut-corner pine board with one lime board edge showing at the right and bottom. */
@Composable
fun BakiCoverBoard(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier) {
        val shape = CoverShape()
        Box(
            Modifier.matchParentSize().offset(6.dp, 6.dp)
                .clip(shape).background(BakiBoardEdge),
        )
        Box(
            Modifier.fillMaxWidth().clip(shape).background(BakiCover),
            content = content,
        )
    }
}
