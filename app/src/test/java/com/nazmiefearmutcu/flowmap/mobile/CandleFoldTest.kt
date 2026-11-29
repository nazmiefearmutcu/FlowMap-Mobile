package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.engine.CandleFold
import org.junit.Assert.assertEquals
import org.junit.Test

class CandleFoldTest {
    private val hour = 3_600_000L
    private fun m(t: Long, o: Double, h: Double, l: Double, c: Double, v: Double) = Candle(t, o, h, l, c, v, v * c)

    @Test
    fun minuteUpdatesKeepTheHourCandleLiveWithoutDoubleCountingVolume() {
        val series = mutableListOf(Candle(0L, 100.0, 101.0, 99.0, 100.0, 10.0, 1000.0))
        // The same minute updates three times: volume grows 1 → 2 → 3, the hour adds only 3.
        var prev: Candle? = null
        for ((i, v) in listOf(1.0, 2.0, 3.0).withIndex()) {
            val k = m(5 * 60_000L, 100.0, 102.0 + i, 98.5, 101.5 + i, v)
            CandleFold.apply(series, prev, k, hour)
            prev = k
        }
        val c = series.single()
        assertEquals(13.0, c.volume, 1e-9)
        assertEquals(104.0, c.h, 1e-9)
        assertEquals(98.5, c.l, 1e-9)
        assertEquals(103.5, c.c, 1e-9)
        // The next minute counts in full.
        val k2 = m(6 * 60_000L, 103.5, 103.6, 103.0, 103.1, 2.0)
        CandleFold.apply(series, prev, k2, hour)
        assertEquals(15.0, series.single().volume, 1e-9)
        assertEquals(103.1, series.single().c, 1e-9)
    }

    @Test
    fun aNewHourStartsANewCandle() {
        val series = mutableListOf(Candle(0L, 100.0, 101.0, 99.0, 100.0, 10.0, 1000.0))
        CandleFold.apply(series, null, m(hour + 60_000L, 100.0, 100.5, 99.8, 100.2, 4.0), hour)
        assertEquals(2, series.size)
        assertEquals(hour, series.last().t)
        assertEquals(4.0, series.last().volume, 1e-9)
    }
}
