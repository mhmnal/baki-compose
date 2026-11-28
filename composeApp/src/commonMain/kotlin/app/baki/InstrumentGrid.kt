package app.baki

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Faint ledger rule paper for instrument charts. */
fun Modifier.instrumentGrid(color: Color): Modifier = drawBehind {
    val row = 24.dp.toPx()
    val column = 48.dp.toPx()
    val line = color.copy(alpha = 0.40f)
    var y = row
    while (y < size.height) {
        drawLine(line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
        y += row
    }
    var x = column
    while (x < size.width) {
        drawLine(line, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1f)
        x += column
    }
}
