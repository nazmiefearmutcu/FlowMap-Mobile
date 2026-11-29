package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.engine.CandleHeatmap
import com.nazmiefearmutcu.flowmap.mobile.engine.DepthMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleHeatmapTest {
    private fun c(i: Int, o: Double, h: Double, l: Double, close: Double, qv: Double) =
        Candle(i * 60_000L, o, h, l, close, qv / close, qv)

    @Test
    fun bandWeightsMatchDesktopErodeShape() {
        val w = CandleHeatmap.bandWeights(0, 10, 7)
        assertEquals(1.0, w.sum(), 1e-12)
        assertEquals(7, w.indices.maxBy { w[it] }) // peak at the close row
        assertTrue(w.first() > 0 && w.last() > 0) // floor keeps the band edges visible
        assertTrue(w[0] < w[7] && w[10] < w[7])
    }

    @Test
    fun eachMinuteShowsOnlyWhatItTraded() {
        val cs = listOf(c(0, 100.0, 101.0, 99.0, 100.5, 1_000.0), c(1, 100.5, 102.0, 100.0, 101.0, 2_000.0))
        val h = CandleHeatmap.from(cs, until = 10 * 60_000L, rows = 200)!!
        for ((i, cd) in cs.withIndex()) {
            // Mass preserved per minute, and nothing carried over from the previous minute.
            assertEquals(cd.quoteVolume, (0 until h.rows).sumOf { h.value(i, it).toDouble() }, cd.quoteVolume * 1e-5)
            assertTrue((0 until h.rows).filter { h.rowPrice(it) < cd.l - h.priceStep || h.rowPrice(it) > cd.h + h.priceStep }.all { h.value(i, it) == 0f })
            // Split at the close: asks only above it, bids at or below it.
            val close = h.rowAt(cd.c)
            h.mode = DepthMode.ASKS
            assertTrue((0 until close).all { h.value(i, it) == 0f })
            h.mode = DepthMode.BIDS
            assertTrue((close + 2 until h.rows).all { h.value(i, it) == 0f })
            h.mode = DepthMode.TOTAL
        }
        // The first candle's band (99-101) leaves no trace in the second minute below 100.
        assertEquals(0f, h.value(1, h.rowAt(99.3)), 0f)
    }

    @Test
    fun historyStopsWhereRecordingStarts() {
        val cs = (0 until 10).map { c(it, 100.0, 101.0, 99.0, 100.0, 1_000.0) }
        val h = CandleHeatmap.from(cs, until = 5 * 60_000L + 30_000L)!!
        assertEquals(5, h.cols) // the minute containing the first live column is left to live data
        assertNull(CandleHeatmap.from(cs.take(1), until = Long.MAX_VALUE))
    }
}
