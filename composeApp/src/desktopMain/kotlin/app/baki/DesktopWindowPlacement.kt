package app.baki

/** Pure screen geometry for the Desktop window-position fallback. */
internal data class ScreenBounds(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Keep a saved window position when it still intersects any screen; otherwise clamp it into
 * the primary screen. Returns null when no screen geometry is available.
 */
internal fun clampWindowPosition(
    savedX: Int,
    savedY: Int,
    windowWidth: Int,
    windowHeight: Int,
    screens: List<ScreenBounds>,
): Pair<Int, Int>? {
    if (screens.isEmpty()) return null
    val intersects = screens.any { s ->
        savedX < s.x + s.width && savedX + windowWidth > s.x &&
            savedY < s.y + s.height && savedY + windowHeight > s.y
    }
    if (intersects) return savedX to savedY
    val primary = screens.first()
    val maxX = (primary.x + primary.width - windowWidth).coerceAtLeast(primary.x)
    val maxY = (primary.y + primary.height - windowHeight).coerceAtLeast(primary.y)
    return savedX.coerceIn(primary.x, maxX) to savedY.coerceIn(primary.y, maxY)
}
