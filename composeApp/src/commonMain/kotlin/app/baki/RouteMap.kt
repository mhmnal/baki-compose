package app.baki

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Read-only day map: every shift of the day on one canvas, each with its own polyline and its own
 * A → B markers, auto-fitted.
 *
 * Deliberately inert — no pan, zoom, tilt, rotate or tap handlers are installed, so it behaves as
 * a summary card rather than a map to fiddle with.
 */
@Composable
fun RouteMap(
    routes: List<MapRoute>,
    modifier: Modifier = Modifier,
    showAttribution: Boolean = true,
    showPins: Boolean = true,
    interactive: Boolean = false,
    speedHeat: Boolean = false,
    activeFraction: Float? = null,
    zoomScale: Float = 1f,
    panOffset: Offset = Offset.Zero,
    onZoomPanChange: ((scale: Float, pan: Offset) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    // subscribe to the tile cache so newly arrived tiles redraw the canvas
    val tileVersion = TileCache.version
    val measurer = rememberTextMeasurer()
    val attributionStyle = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant)
    val endpointStyle = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
    val allPoints = remember(routes) { routes.flatMap { it.route.points } }
    val mapSummary = remember(routes) {
        if (routes.isEmpty()) "Route map. No routes recorded."
        else buildString {
            append("Route map with ${routes.size} route${if (routes.size == 1) "" else "s"}. ")
            append(
                routes.joinToString("; ") { mapRoute ->
                    val km = routeMetres(mapRoute.route.points) / 1000.0
                    "${mapRoute.label}: ${"%.1f".format(km)} kilometres"
                },
            )
            append(". Starts are marked A and ends B.")
        }
    }

    BoxWithConstraints(
        modifier
            .clip(MaterialTheme.shapes.large)
            .background(scheme.surfaceContainerHigh)
            .semantics { contentDescription = mapSummary },
    ) {
        val sizePx = with(LocalDensity.current) {
            Size(maxWidth.toPx(), maxHeight.toPx())
        }
        val projection = remember(allPoints, sizePx) {
            MapProjection.fit(allPoints, sizePx)
        }

        LaunchedEffect(projection) {
            projection?.visibleTiles()?.forEach { (z, x, y) -> TileCache.load(z, x, y) }
        }

        val boardFace = LocalBakiBoard.current.face
        val interactionMod = if (interactive && onZoomPanChange != null) {
            Modifier
                .pointerInput(zoomScale, panOffset) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onZoomPanChange(zoomScale, panOffset + dragAmount)
                    }
                }
                .pointerInput(zoomScale, panOffset) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (delta != 0f) {
                                    val factor = if (delta < 0f) 1.15f else 1f / 1.15f
                                    val next = (zoomScale * factor).coerceIn(1f, 6f)
                                    val nextPan = if (next <= 1.01f) Offset.Zero else panOffset
                                    onZoomPanChange(next, nextPan)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                }
        } else {
            Modifier
        }
        Canvas(Modifier.fillMaxSize().then(interactionMod)) {
            val proj = projection ?: return@Canvas
            @Suppress("UNUSED_EXPRESSION")
            tileVersion // read so a tile arriving triggers a redraw

            withTransform({
                if (zoomScale != 1f || panOffset != Offset.Zero) {
                    translate(panOffset.x, panOffset.y)
                    scale(zoomScale, zoomScale, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
                }
            }) {
            // basemap
            val darkBasemap = scheme.surface.luminance() < 0.5f
            // Desaturated luminance inversion maps OSM tiles into calm roast-charcoal cartography
            // without turning green parks into neon magenta.
            val darkFilter = if (darkBasemap) {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            -0.254f, -0.499f, -0.097f, 0f, 226f,
                            -0.254f, -0.499f, -0.097f, 0f, 232f,
                            -0.254f, -0.499f, -0.097f, 0f, 224f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
            } else {
                null
            }
            // Subtle graticule always sits behind tiles so partial tile loads never leave blank voids.
            val gridColor = scheme.outlineVariant.copy(alpha = 0.25f)
            val step = 36.dp.toPx()
            var gx = step
            while (gx < size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += step
            }
            var gy = step
            while (gy < size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += step
            }
            for ((z, x, y) in proj.visibleTiles()) {
                val bitmap = TileCache.peek(z, x, y) ?: continue
                val topLeft = proj.tileTopLeft(x, y)
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(257, 257), // 1 px overlap hides sub-pixel seams between tiles
                    colorFilter = darkFilter,
                )
            }
            // a faint veil keeps the paths readable over busy streets
            drawRect(scheme.surface.copy(alpha = if (darkBasemap) 0.10f else 0.18f))

            // routes: dark casing for bright strokes on light OSM tiles, white casing for dark strokes
            val chevronSpacing = 72.dp.toPx()
            routes.forEach { mapRoute ->
                val points = mapRoute.route.points
                if (points.size < 2) return@forEach
                val path = Path()
                val first = proj.project(points.first())
                path.moveTo(first.x, first.y)
                val projected = ArrayList<Offset>(points.size).apply { add(first) }
                for (i in 1 until points.size) {
                    val q = proj.project(points[i])
                    path.lineTo(q.x, q.y)
                    projected.add(q)
                }
                val bright = mapRoute.color.luminance() > 0.45f
                val casing = if (bright) boardFace.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.72f)
                val chevronColor = if (bright) boardFace else Color.White
                if (showPins) {
                    drawPath(
                        path, casing,
                        style = Stroke(width = 8.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                if (speedHeat) {
                    val strokeW = 4.5.dp.toPx()
                    for (i in 1 until projected.size) {
                        val kmh = (points[i].speed * 3.6).toFloat().coerceIn(0f, 80f)
                        val segColor = when {
                            kmh < 25f -> lerp(Color(0xFFD94A38), Color(0xFFF5B82E), (kmh / 25f).coerceIn(0f, 1f))
                            else -> lerp(Color(0xFFF5B82E), Color(0xFF4EC96F), ((kmh - 25f) / 35f).coerceIn(0f, 1f))
                        }
                        drawLine(segColor, projected[i - 1], projected[i], strokeWidth = strokeW, cap = StrokeCap.Round)
                    }
                } else {
                    val strokeW = if (showPins) 4.5.dp.toPx() else 2.8.dp.toPx()
                    drawPath(
                        path, mapRoute.color,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                // Subtle directional chevrons along single-day routes; omitted on multi-shift overlays.
                if (showPins) {
                    var sinceChevron = chevronSpacing * 0.5f
                    for (i in 1 until projected.size) {
                        val p0 = projected[i - 1]
                        val p1 = projected[i]
                        val dx = p1.x - p0.x
                        val dy = p1.y - p0.y
                        val segLen = kotlin.math.hypot(dx, dy)
                        if (segLen < 1f) continue
                        sinceChevron += segLen
                        if (sinceChevron >= chevronSpacing) {
                            sinceChevron = 0f
                            val ux = dx / segLen
                            val uy = dy / segLen
                            val mid = Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f)
                            val wing = 3.6.dp.toPx()
                            val chev = Path().apply {
                                moveTo(mid.x - ux * wing - uy * wing * 0.8f, mid.y - uy * wing + ux * wing * 0.8f)
                                lineTo(mid.x + ux * wing * 0.6f, mid.y + uy * wing * 0.6f)
                                lineTo(mid.x - ux * wing + uy * wing * 0.8f, mid.y - uy * wing - ux * wing * 0.8f)
                            }
                            drawPath(chev, chevronColor, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }

            // A (hollow ring) / B (filled dot) markers per shift (omitted on multi-shift 30d overlays)
            if (showPins) {
                routes.forEach { mapRoute ->
                    val textColor = if (mapRoute.color.luminance() > 0.45f) boardFace else Color.White
                    val rimColor = if (mapRoute.color.luminance() > 0.45f) boardFace else Color.White
                    val markerStyle = endpointStyle.copy(color = textColor)
                    mapRoute.route.start?.let {
                        drawEndpoint(proj.project(it), mapRoute.color, rimColor, "A", measurer, markerStyle, isStart = true, fillBg = scheme.surface)
                    }
                    mapRoute.route.end?.let {
                        drawEndpoint(proj.project(it), mapRoute.color, rimColor, "B", measurer, markerStyle, isStart = false, fillBg = scheme.surface)
                    }
                }
            }

            if (activeFraction != null) {
                val primaryPoints = routes.firstOrNull()?.route?.points.orEmpty()
                if (primaryPoints.size >= 2) {
                    val idx = (activeFraction.coerceIn(0f, 1f) * (primaryPoints.size - 1)).roundToInt()
                    val pos = proj.project(primaryPoints[idx])
                    drawCircle(scheme.primary.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = pos)
                    drawCircle(boardFace, radius = 8.dp.toPx(), center = pos)
                    drawCircle(scheme.primary, radius = 5.5.dp.toPx(), center = pos)
                }
            }
            }

            if (showAttribution) {
                val layout = measurer.measure(
                    AnnotatedString("© OpenStreetMap"),
                    attributionStyle,
                )
                val pad = 6.dp.toPx()
                drawRect(
                    color = scheme.surface.copy(alpha = 0.72f),
                    topLeft = Offset(pad, size.height - layout.size.height - pad * 1.6f),
                    size = Size(layout.size.width + pad, layout.size.height + pad * 0.6f),
                )
                drawText(
                    layout,
                    topLeft = Offset(pad + pad * 0.5f, size.height - layout.size.height - pad * 1.2f),
                )
            }
        }
    }
}

private fun DrawScope.drawEndpoint(
    center: Offset,
    color: Color,
    rimColor: Color,
    label: String,
    measurer: TextMeasurer,
    style: TextStyle,
    isStart: Boolean,
    fillBg: Color,
) {
    if (isStart) {
        drawCircle(color, radius = 8.5.dp.toPx(), center = center)
        drawCircle(fillBg, radius = 5.5.dp.toPx(), center = center)
        val startStyle = style.copy(color = color)
        val layout = measurer.measure(AnnotatedString(label), startStyle)
        drawText(
            layout,
            topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
        )
    } else {
        drawCircle(rimColor, radius = 8.5.dp.toPx(), center = center)
        drawCircle(color, radius = 6.5.dp.toPx(), center = center)
        val layout = measurer.measure(AnnotatedString(label), style)
        drawText(
            layout,
            topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
        )
    }
}


/** Full-screen read-only day map. Still inert: it is a bigger card, not an interactive map. */
@Composable
fun DayMapFullScreen(
    date: String,
    routes: List<MapRoute>,
    showPins: Boolean = true,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val km = routes.sumOf { routeMetres(it.route.points) } / 1000.0
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(scheme.surface).padding(Space.l),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(prettyDate(date), color = scheme.onSurface, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${routes.size} shift${if (routes.size == 1) "" else "s"} · %.1f km".format(km),
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                    Text(
                        "Close", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.heightIn(min = Control.primary)
                            .clip(CircleShape).clickable { onDismiss() }
                            .padding(horizontal = Space.m, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(Space.m))
                RouteMap(routes = routes, showPins = showPins, modifier = Modifier.fillMaxWidth().weight(1f))
                Spacer(Modifier.height(Space.m))
                // legend: which colour is which shift (capped to 8 most recent on multi-week overlays)
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    routes.takeLast(8).reversed().forEach { mapRoute ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(mapRoute.color))
                            Spacer(Modifier.width(Space.s))
                            Text(mapRoute.label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${clockLabel(mapRoute.route.start)} – ${clockLabel(mapRoute.route.end)}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Fix timestamps are epoch millis; the legend must read in the driver's local time, not UTC. */
private fun clockLabel(p: RoutePoint?): String {
    val point = p ?: return "--:--"
    val local = Instant.fromEpochMilliseconds(point.t)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return "%02d:%02d".format(local.hour, local.minute)
}
