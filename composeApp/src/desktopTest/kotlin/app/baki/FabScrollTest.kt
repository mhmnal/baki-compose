package app.baki

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FabScrollTest {
    @Test
    fun scrollingDownRetreatsTheActionTab() {
        assertEquals(true, fabHiddenForScroll(atTop = false, deltaPx = 24))
    }

    @Test
    fun scrollingUpReturnsIt() {
        assertEquals(false, fabHiddenForScroll(atTop = false, deltaPx = -8))
    }

    @Test
    fun theTopOfTheLedgerAlwaysShowsIt() {
        assertEquals(false, fabHiddenForScroll(atTop = true, deltaPx = 120))
    }

    @Test
    fun aFrameWithNoDirectionLeavesItAlone() {
        assertNull(fabHiddenForScroll(atTop = false, deltaPx = 0))
    }
}
