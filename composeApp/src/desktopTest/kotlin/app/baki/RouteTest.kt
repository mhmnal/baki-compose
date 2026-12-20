package app.baki

import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Route maths, simplification and the encrypted route store. */
class RouteTest {

    private fun sample(n: Int = 200, lat: Double = 3.14, lon: Double = 101.69): List<RoutePoint> =
        (0 until n).map { i ->
            RoutePoint(
                lat = lat + i * 0.00045,          // ~50 m per step north
                lon = lon + i * 0.00020,
                t = 1_700_000_000_000 + i * 2_000L,
                speed = 12.0,
            )
        }

    @Test
    fun straightLineSimplifiesToItsEndpoints() {
        val line = (0 until 50).map { i ->
            RoutePoint(3.14 + i * 0.0001, 101.69, 1_700_000_000_000 + i * 2_000L)
        }
        val simplified = simplifyRoute(line)
        assertEquals(2, simplified.size)
        assertEquals(line.first(), simplified.first())
        assertEquals(line.last(), simplified.last())
    }

    @Test
    fun simplificationKeepsCorners() {
        val corner = listOf(
            RoutePoint(3.1400, 101.6900, 0),
            RoutePoint(3.1400, 101.6950, 1_000),   // 500 m east
            RoutePoint(3.1450, 101.6950, 2_000),   // 500 m north
        )
        val simplified = simplifyRoute(corner)
        assertEquals(3, simplified.size, "a right angle is not a straight line")
    }

    @Test
    fun routeLengthIsAboutRight() {
        // 1 degree of latitude is ~111.3 km
        val a = RoutePoint(3.0, 101.0, 0)
        val b = RoutePoint(4.0, 101.0, 1_000)
        val km = routeMetres(listOf(a, b)) / 1000.0
        assertTrue(abs(km - 111.3) < 1.5, "expected ~111.3 km, was $km")
    }

    @Test
    fun projectionFitsEveryPointInsideTheCanvas() {
        val points = sample()
        val size = Size(900f, 420f)
        val projection = mapProjectionForTest(points, size)
        assertNotNull(projection)
        points.forEach { p ->
            val q = projection.project(p)
            assertTrue(q.x in 0f..size.width, "x out of bounds: ${q.x}")
            assertTrue(q.y in 0f..size.height, "y out of bounds: ${q.y}")
        }
    }

    @Test
    fun aStandstillDoesNotDivideByZero() {
        val one = listOf(RoutePoint(3.14, 101.69, 0))
        val projection = mapProjectionForTest(one, Size(900f, 420f))
        assertNotNull(projection, "a single fix still needs a map")
    }

    @Test
    fun storeRoundTripsAppendSimplifyAndDelete() = runBlocking {
        val id = "test-route-${nowMillis()}"
        val date = todayIso()
        RouteStore.append(id, date, sample(30).take(10))
        RouteStore.append(id, date, sample(30).drop(10))
        val stored = RouteStore.route(id)
        assertNotNull(stored)
        assertEquals(30, stored.points.size)
        assertEquals(date, stored.date)

        RouteStore.finalize(id)
        val simplified = RouteStore.route(id)
        assertNotNull(simplified)
        assertTrue(simplified.points.size in 2..30, "simplification should not grow the route")
        assertEquals(stored.points.first(), simplified.points.first())
        assertEquals(stored.points.last(), simplified.points.last())

        assertTrue(RouteStore.routesForDate(date).any { it.shiftId == id })

        RouteStore.delete(id)
        assertEquals(null, RouteStore.route(id))
    }

    @Test
    fun detailZoomAndVisibleTilesSharpenOnZoomIn() {
        val points = listOf(
            RoutePoint(3.02, 101.58, 0),
            RoutePoint(3.16, 101.72, 1_000),
        )
        val size = Size(900f, 900f)
        val proj = assertNotNull(mapProjectionForTest(points, size))
        assertEquals(proj.zoom, proj.detailZoomFor(1.0f))
        assertEquals((proj.zoom + 1).coerceAtMost(17), proj.detailZoomFor(2.0f))
        assertEquals((proj.zoom + 2).coerceAtMost(17), proj.detailZoomFor(3.5f))
        assertEquals((proj.zoom + 3).coerceAtMost(17), proj.detailZoomFor(8.0f))
        assertTrue(proj.detailZoomFor(64f, maxZoom = 17) <= 17)

        val detailZ = proj.detailZoomFor(4.0f)
        val tiles = proj.visibleTilesAt(detailZ, zoomScale = 4.0f, panOffset = androidx.compose.ui.geometry.Offset.Zero)
        assertTrue(tiles.isNotEmpty(), "zoomed viewport must resolve visible detail tiles")
        assertTrue(tiles.all { it.first == detailZ })
        // At 4x zoom with detailZ = zoom + 2, every detail tile maps to 256px in screen space.
        val sampleTile = tiles.first()
        val (tl, br) = proj.tileScreenBounds(sampleTile.first, sampleTile.second, sampleTile.third, 4.0f, androidx.compose.ui.geometry.Offset.Zero)
        val expectedSpan = 256f * 4.0f / (1 shl (detailZ - proj.zoom))
        assertTrue(abs((br.x - tl.x) - expectedSpan) < 0.5f, "tile width mismatch: ${br.x - tl.x} vs $expectedSpan")
        assertTrue(abs((br.y - tl.y) - expectedSpan) < 0.5f, "tile height mismatch: ${br.y - tl.y} vs $expectedSpan")
    }

    private fun mapProjectionForTest(points: List<RoutePoint>, size: Size): MapProjection? {
        // MapProjection.fit is the production entry point
        return MapProjection.fit(points, size)
    }
}
