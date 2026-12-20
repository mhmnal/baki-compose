package app.baki

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    hotspots: List<SpatialHotspot> = emptyList(),
    liveBeacon: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val beaconPulse = if (liveBeacon && !reduced) {
        val infinite = rememberInfiniteTransition(label = "liveBeacon")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
            label = "beaconRadius",
        ).value
    } else 0f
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
        val curZoom by androidx.compose.runtime.rememberUpdatedState(zoomScale)
        val curPan by androidx.compose.runtime.rememberUpdatedState(panOffset)
        val curOnZoomPan by androidx.compose.runtime.rememberUpdatedState(onZoomPanChange)

        val detailZoom = remember(projection, zoomScale) {
            projection?.detailZoomFor(zoomScale) ?: 0
        }
        val panBucketX = (panOffset.x / 96f).roundToInt()
        val panBucketY = (panOffset.y / 96f).roundToInt()
        LaunchedEffect(projection, detailZoom, panBucketX, panBucketY) {
            val proj = projection ?: return@LaunchedEffect
            if (detailZoom <= proj.zoom) return@LaunchedEffect
            delay(120L)
            val needed = proj.visibleTilesAt(detailZoom, curZoom, curPan).take(36)
            needed.chunked(4).forEach { batch ->
                coroutineScope {
                    batch.forEach { (z, x, y) ->
                        launch { TileCache.load(z, x, y) }
                    }
                }
            }
        }
        val interactionMod = if (interactive && onZoomPanChange != null) {
            Modifier
                .pointerInput(interactive) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (curZoom * zoom).coerceIn(1f, 12f)
                        val ratio = if (curZoom > 0.01f) nextScale / curZoom else 1f
                        val nextPan = if (nextScale <= 1.01f) Offset.Zero else curPan * ratio + pan
                        curOnZoomPan?.invoke(nextScale, nextPan)
                    }
                }
                .pointerInput(interactive) {
                    detectTapGestures(
                        onDoubleTap = {
                            PlatformEffects.haptic(Haptic.Tick)
                            when {
                                curZoom < 2.2f -> curOnZoomPan?.invoke(2.8f, curPan * (2.8f / curZoom))
                                curZoom < 5.5f -> curOnZoomPan?.invoke(6f, curPan * (6f / curZoom))
                                else -> curOnZoomPan?.invoke(1f, Offset.Zero)
                            }
                        },
                    )
                }
                .pointerInput(interactive) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (delta != 0f) {
                                    val factor = if (delta < 0f) 1.2f else 1f / 1.2f
                                    val next = (curZoom * factor).coerceIn(1f, 12f)
                                    val nextPan = if (next <= 1.01f) Offset.Zero else curPan * (next / curZoom)
                                    curOnZoomPan?.invoke(next, nextPan)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                }
        } else {
            Modifier
        }
        val dynamicMap = LocalBakiDynamicColor.current
        Canvas(Modifier.fillMaxSize().then(interactionMod)) {
            val proj = projection ?: return@Canvas
            @Suppress("UNUSED_EXPRESSION")
            tileVersion // read so a tile arriving triggers a redraw

            // basemap filter
            val darkBasemap = scheme.surface.luminance() < 0.5f
            // Desaturated luminance inversion maps OSM tiles into calm roast-charcoal cartography
            // (or wallpaper-tinted dark cartography when Dynamic Color is active).
            val darkFilter = if (darkBasemap) {
                val rOff = if (dynamicMap) 214f + scheme.primary.red * 34f else 226f
                val gOff = if (dynamicMap) 214f + scheme.primary.green * 34f else 232f
                val bOff = if (dynamicMap) 214f + scheme.primary.blue * 34f else 224f
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            -0.254f, -0.499f, -0.097f, 0f, rOff,
                            -0.254f, -0.499f, -0.097f, 0f, gOff,
                            -0.254f, -0.499f, -0.097f, 0f, bOff,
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
            // Draw base tiles first (instant zero-flicker coverage), then overlay sharper cached zoom tiles
            // directly in screen pixel space for sub-pixel exact alignment without seams or jitter.
            fun drawTileLayer(layerZoom: Int) {
                for ((z, x, y) in proj.visibleTilesAt(layerZoom, zoomScale, panOffset)) {
                    val bitmap = TileCache.peek(z, x, y) ?: continue
                    val (tl, br) = proj.tileScreenBounds(z, x, y, zoomScale, panOffset)
                    val left = floor(tl.x).toInt()
                    val top = floor(tl.y).toInt()
                    val w = (ceil(br.x).toInt() - left + 1).coerceAtLeast(1)
                    val h = (ceil(br.y).toInt() - top + 1).coerceAtLeast(1)
                    drawImage(
                        image = bitmap,
                        dstOffset = IntOffset(left, top),
                        dstSize = IntSize(w, h),
                        colorFilter = darkFilter,
                    )
                }
            }
            drawTileLayer(proj.zoom)
            if (detailZoom > proj.zoom + 1) {
                drawTileLayer(detailZoom - 1)
            }
            if (detailZoom > proj.zoom) {
                drawTileLayer(detailZoom)
            }
            // a faint veil keeps the paths readable over busy streets and harmonizes with Dynamic Color
            val veil = when {
                dynamicMap && darkBasemap -> lerp(scheme.surface, scheme.primaryContainer, 0.35f).copy(alpha = 0.16f)
                dynamicMap -> lerp(scheme.surface, scheme.primaryContainer, 0.45f).copy(alpha = 0.22f)
                darkBasemap -> scheme.surface.copy(alpha = 0.10f)
                else -> scheme.surface.copy(alpha = 0.18f)
            }
            drawRect(veil)

            val strokeInv = 1f / zoomScale.coerceAtLeast(1f).toDouble().pow(0.75).toFloat()
            val markerInv = 1f / zoomScale.coerceAtLeast(1f).toDouble().pow(0.85).toFloat()

            withTransform({
                if (zoomScale != 1f || panOffset != Offset.Zero) {
                    translate(panOffset.x, panOffset.y)
                    scale(zoomScale, zoomScale, pivot = Offset(size.width * 0.5f, size.height * 0.5f))
                }
            }) {
            // routes: dark casing for bright strokes on light OSM tiles, white casing for dark strokes
            val chevronSpacing = 72.dp.toPx() * markerInv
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
                        style = Stroke(width = 8.5.dp.toPx() * strokeInv, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                if (speedHeat) {
                    val strokeW = 4.5.dp.toPx() * strokeInv
                    for (i in 1 until projected.size) {
                        val kmh = (points[i].speed * 3.6).toFloat().coerceIn(0f, 80f)
                        val segColor = when {
                            kmh < 25f -> lerp(Color(0xFFD94A38), Color(0xFFF5B82E), (kmh / 25f).coerceIn(0f, 1f))
                            else -> lerp(Color(0xFFF5B82E), Color(0xFF4EC96F), ((kmh - 25f) / 35f).coerceIn(0f, 1f))
                        }
                        drawLine(segColor, projected[i - 1], projected[i], strokeWidth = strokeW, cap = StrokeCap.Round)
                    }
                } else {
                    val strokeW = (if (showPins) 4.5.dp.toPx() else 2.8.dp.toPx()) * strokeInv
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
                            val wing = 3.6.dp.toPx() * markerInv
                            val chev = Path().apply {
                                moveTo(mid.x - ux * wing - uy * wing * 0.8f, mid.y - uy * wing + ux * wing * 0.8f)
                                lineTo(mid.x + ux * wing * 0.6f, mid.y + uy * wing * 0.6f)
                                lineTo(mid.x - ux * wing + uy * wing * 0.8f, mid.y - uy * wing - ux * wing * 0.8f)
                            }
                            drawPath(chev, chevronColor, style = Stroke(width = 1.6.dp.toPx() * markerInv, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }

            // Spatial fare-yield (green) and zero-fare wait-trap (amber/red) halos
            if (hotspots.isNotEmpty()) {
                val yieldColor = Color(0xFF34C759)
                val trapColor = scheme.error
                hotspots.forEach { h ->
                    val center = proj.project(RoutePoint(h.lat, h.lon, 0L))
                    val c = if (h.kind == HotspotKind.FARE_YIELD) yieldColor else trapColor
                    val outerR = (14f + 16f * h.intensity).dp.toPx() * markerInv
                    val innerR = (5f + 4f * h.intensity).dp.toPx() * markerInv
                    drawCircle(c.copy(alpha = 0.14f + 0.14f * h.intensity), radius = outerR, center = center)
                    drawCircle(c.copy(alpha = 0.72f), radius = innerR, center = center)
                    drawCircle(scheme.surface.copy(alpha = 0.85f), radius = innerR * 0.42f, center = center)
                }
            }

            // A (hollow ring) / B (filled dot) markers per shift (omitted on multi-shift 30d overlays)
            if (showPins) {
                routes.forEachIndexed { rIdx, mapRoute ->
                    val textColor = if (mapRoute.color.luminance() > 0.45f) boardFace else Color.White
                    val rimColor = if (mapRoute.color.luminance() > 0.45f) boardFace else Color.White
                    val markerStyle = endpointStyle.copy(color = textColor)
                    mapRoute.route.start?.let { startPt ->
                        val startCenter = proj.project(startPt)
                        withTransform({ scale(markerInv, markerInv, pivot = startCenter) }) {
                            drawEndpoint(startCenter, mapRoute.color, rimColor, "A", measurer, markerStyle, isStart = true, fillBg = scheme.surface)
                        }
                    }
                    mapRoute.route.end?.let { endPt ->
                        val endCenter = proj.project(endPt)
                        if (liveBeacon && rIdx == routes.lastIndex) {
                            val haloR = (10f + 18f * beaconPulse).dp.toPx() * markerInv
                            drawCircle(scheme.primary.copy(alpha = (1f - beaconPulse) * 0.36f), radius = haloR, center = endCenter)
                            drawCircle(scheme.surface, radius = 9.dp.toPx() * markerInv, center = endCenter)
                            drawCircle(scheme.primary, radius = 6.dp.toPx() * markerInv, center = endCenter)
                        } else {
                            withTransform({ scale(markerInv, markerInv, pivot = endCenter) }) {
                                drawEndpoint(endCenter, mapRoute.color, rimColor, "B", measurer, markerStyle, isStart = false, fillBg = scheme.surface)
                            }
                        }
                    }
                }
            }

            if (activeFraction != null) {
                val primaryPoints = routes.firstOrNull()?.route?.points.orEmpty()
                if (primaryPoints.size >= 2) {
                    val idx = (activeFraction.coerceIn(0f, 1f) * (primaryPoints.size - 1)).roundToInt()
                    val pos = proj.project(primaryPoints[idx])
                    drawCircle(scheme.primary.copy(alpha = 0.25f), radius = 14.dp.toPx() * markerInv, center = pos)
                    drawCircle(boardFace, radius = 8.dp.toPx() * markerInv, center = pos)
                    drawCircle(scheme.primary, radius = 5.5.dp.toPx() * markerInv, center = pos)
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


/** Full-screen interactive day/overlay map with pinch-zoom, Speed Heat, Hotspots, and Timeline Replay. */
@Composable
fun DayMapFullScreen(
    date: String,
    routes: List<MapRoute>,
    showPins: Boolean = true,
    hotspots: List<SpatialHotspot> = emptyList(),
    liveBeacon: Boolean = false,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val km = routes.sumOf { routeMetres(it.route.points) } / 1000.0
    var speedHeat by remember { mutableStateOf(false) }
    var showHotspots by remember(hotspots) { mutableStateOf(hotspots.isNotEmpty()) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val primaryPts = remember(routes) { routes.firstOrNull()?.route?.points.orEmpty() }
    val canReplay = showPins && primaryPts.size >= 4
    var lastHapticBucket by remember { mutableStateOf(-1) }

    var routeBackProgress by remember { mutableFloatStateOf(0f) }
    var routeBackEdge by remember { mutableIntStateOf(0) }
    val reduceMotion = LocalReducedMotion.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PlatformPredictiveBackHandler(
            enabled = true,
            onProgress = { routeBackProgress = if (reduceMotion) 0f else it },
            onEdge = { routeBackEdge = it },
            onCancel = { routeBackProgress = 0f },
            onBack = {
                routeBackProgress = 0f
                onDismiss()
            },
        )
        Box(
            Modifier
                .fillMaxSize()
                .let { m ->
                    if (routeBackProgress > 0.005f) m.clip(RoundedCornerShape((routeBackProgress * 28f).dp)) else m
                }
                .graphicsLayer {
                    val p = routeBackProgress
                    val s = 1f - p * 0.08f
                    scaleX = s
                    scaleY = s
                    translationX = (if (routeBackEdge == 0) 1f else -1f) * p * 28.dp.toPx()
                    alpha = 1f - p * 0.20f
                }
                .background(scheme.surface)
                .systemBarsPadding()
                .padding(Space.l),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(prettyDate(date), color = scheme.onSurface, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${routes.size} shift${if (routes.size == 1) "" else "s"} · %.1f km".format(km) +
                                if (zoomScale > 1.05f) " · %.1f×".format(zoomScale) else "",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = scheme.surfaceContainerHighest,
                    ) {
                        Text(
                            "Close",
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = Space.m, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(Space.s))
                // Floating M3E pill controls: Speed Heat, Hotspots, Reset View
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    FilledTonalButton(
                        onClick = { PlatformEffects.haptic(Haptic.Tick); speedHeat = !speedHeat },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (speedHeat) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            contentColor = if (speedHeat) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ),
                    ) {
                        Text(if (speedHeat) "Speed heat · ON" else "Speed heat", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    if (hotspots.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { PlatformEffects.haptic(Haptic.Tick); showHotspots = !showHotspots },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (showHotspots) scheme.tertiaryContainer else scheme.surfaceContainerHigh,
                                contentColor = if (showHotspots) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                            ),
                        ) {
                            Text(if (showHotspots) "Hotspots · ON" else "Hotspots", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    if (zoomScale > 1.05f || panOffset != Offset.Zero) {
                        FilledTonalButton(
                            onClick = {
                                PlatformEffects.haptic(Haptic.Tick)
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            },
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    RouteMap(
                        routes = routes,
                        showPins = showPins,
                        interactive = true,
                        speedHeat = speedHeat,
                        activeFraction = scrubFraction,
                        zoomScale = zoomScale,
                        panOffset = panOffset,
                        onZoomPanChange = { s, p -> zoomScale = s; panOffset = p },
                        hotspots = if (showHotspots) hotspots else emptyList(),
                        liveBeacon = liveBeacon,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // One-hand + / − zoom buttons anchored bottom-right for crisp street-level inspection.
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Space.m),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                    .clickable(enabled = zoomScale < 11.9f) {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        val next = (zoomScale * 1.6f).coerceIn(1f, 12f)
                                        panOffset = panOffset * (next / zoomScale)
                                        zoomScale = next
                                    }
                                    .semantics { contentDescription = "Zoom in" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "+",
                                    color = if (zoomScale < 11.9f) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Box(
                                Modifier
                                    .width(24.dp)
                                    .height(1.dp)
                                    .background(scheme.outlineVariant.copy(alpha = 0.55f)),
                            )
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                                    .clickable(enabled = zoomScale > 1.05f) {
                                        PlatformEffects.haptic(Haptic.Tick)
                                        val next = (zoomScale / 1.6f).coerceIn(1f, 12f)
                                        panOffset = if (next <= 1.01f) Offset.Zero else panOffset * (next / zoomScale)
                                        zoomScale = next
                                    }
                                    .semantics { contentDescription = "Zoom out" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "−",
                                    color = if (zoomScale > 1.05f) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
                if (canReplay) {
                    Spacer(Modifier.height(Space.s))
                    val frac = scrubFraction ?: 1f
                    val activeIdx = (frac.coerceIn(0f, 1f) * (primaryPts.lastIndex)).roundToInt()
                    val activePt = primaryPts[activeIdx]
                    val kmh = (activePt.speed * 3.6).coerceIn(0.0, 160.0)
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "REPLAY · ${clockLabel(activePt)}",
                                    color = scheme.primary,
                                    fontFamily = LocalBakiMono.current,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    "${"%.0f".format(kmh)} km/h",
                                    color = scheme.onSurface,
                                    fontFamily = LocalBakiMono.current,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Slider(
                                value = frac,
                                onValueChange = { next ->
                                    scrubFraction = next
                                    val bucket = (next * 20f).toInt()
                                    if (bucket != lastHapticBucket) {
                                        lastHapticBucket = bucket
                                        PlatformEffects.haptic(Haptic.SegmentTick)
                                    }
                                },
                                valueRange = 0f..1f,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
                // legend: which colour is which shift (capped to 6 most recent on multi-week overlays)
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    routes.takeLast(6).reversed().forEach { mapRoute ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(mapRoute.color))
                            Spacer(Modifier.width(Space.s))
                            Text(mapRoute.label, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${clockLabel(mapRoute.route.start)} – ${clockLabel(mapRoute.route.end)}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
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
