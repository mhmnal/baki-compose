package app.baki

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

/** Fetches one raster tile. Platform-specific because image decoding differs. */
expect object TileSource {
    suspend fun fetch(z: Int, x: Int, y: Int): ImageBitmap?
}

/**
 * In-memory tile cache. Tiles are public map data, not personal data, so they stay in RAM
 * only — nothing about the user's location is written outside the encrypted route file.
 */
object TileCache {

    private const val MAX_TILES = 256
    private val lock = Any()
    private val tiles = LinkedHashMap<String, ImageBitmap>()
    private val inFlight = HashSet<String>()

    var version by mutableStateOf(0)
        private set

    fun peek(z: Int, x: Int, y: Int): ImageBitmap? = synchronized(lock) { tiles["$z/$x/$y"] }

    suspend fun load(z: Int, x: Int, y: Int) {
        val key = "$z/$x/$y"
        val shouldFetch = synchronized(lock) {
            if (tiles.containsKey(key) || !inFlight.add(key)) false else true
        }
        if (!shouldFetch) return
        val bitmap = try {
            TileSource.fetch(z, x, y)
        } finally {
            synchronized(lock) { inFlight.remove(key) }
        } ?: return
        synchronized(lock) {
            if (tiles.size >= MAX_TILES) {
                val oldest = tiles.keys.firstOrNull()
                if (oldest != null) tiles.remove(oldest)
            }
            tiles[key] = bitmap
        }
        version++
    }
}
