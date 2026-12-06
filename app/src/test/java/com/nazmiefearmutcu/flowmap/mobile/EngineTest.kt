package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.engine.DepthHeatmap
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.engine.Indicators
import com.nazmiefearmutcu.flowmap.mobile.engine.OrderBook
import com.nazmiefearmutcu.flowmap.mobile.engine.TradeAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TreeMap

class EngineTest {
    private val hour = 3_600_000L

    private fun flat(n: Int, price: Double, t0: Long = 0L) = List(n) { i ->
        Candle(t0 + i * hour, price, price * 1.001, price * 0.999, price, 100.0, 1_000_000.0, 500_000.0)
    }

    @Test
    fun crossedBookDropsTheStaleBid() {
        val b = OrderBook()
        b.replace(listOf(100.0 to 1.0, 99.0 to 1.0), listOf(101.0 to 1.0, 102.0 to 1.0))
        // An ask update lands below a stale bid: the bid is the stale side.
        b.apply(emptyList(), listOf(99.5 to 2.0))
        assertEquals(99.0, b.bestBid, 0.0)
        assertEquals(99.5, b.bestAsk, 0.0)
        assertEquals(101.0, b.asks.higherKey(99.5)!!, 0.0) // real ask levels untouched
    }

    @Test
    fun minuteBucketsKeepEveryMinuteRegardlessOfVolume() {
        val m = com.nazmiefearmutcu.flowmap.mobile.engine.MinuteBuckets(60)
        val now = 10_000L * 60_000L + 30_000L
        // 5 000 events spread across the hour: none may be lost.
        repeat(5_000) { i -> m.add(now - (i % 60) * 60_000L, 1.0, i % 2 == 0, now) }
        val (l, s) = m.snapshot(now)
        assertEquals(5_000.0, l.sum() + s.sum(), 1e-9)
        // Events older than an hour are ignored entirely.
        m.add(now - 61 * 60_000L, 7.0, true, now)
        val (l1, s1) = m.snapshot(now)
        assertEquals(5_000.0, l1.sum() + s1.sum(), 1e-9)
        // The window slides: one minute later the oldest minute has left it.
        val (l2, s2) = m.snapshot(now + 60_000L)
        val oldest = l.first() + s.first()
        assertEquals(5_000.0 - oldest, l2.sum() + s2.sum(), 1e-9)
        // A venue clock a few seconds ahead still counts, in the current minute.
        m.add(now + 45_000L, 3.0, false, now)
        assertEquals(3.0 + s.last(), m.snapshot(now).second.last(), 1e-9)
    }

    @Test
    fun recordedDepthSurvivesLargeMoves() {
        val d = DepthHeatmap(capacity = 100, windowRows = 100)
        fun one(p: Double, q: Double) = TreeMap<Double, Double>(reverseOrder()).apply { put(p, q) }
        fun askOf(p: Double) = TreeMap<Double, Double>().apply { put(p, 1.0) }
        // A wall at 99.0 recorded around 100, then price runs 8% higher (beyond the ±6% window).
        d.record(0, one(99.0, 10.0), askOf(100.02), 99.0, 100.02, TradeAccumulator())
        val before = d.bidAt(0, d.rowAt(99.0))
        for (i in 1..40) { val m = 100.0 + i * 0.2; d.record(i * 1000L, one(m - 0.01, 1.0), askOf(m + 0.01), m - 0.01, m + 0.01, TradeAccumulator()) }
        assertTrue(before > 0f)
        // The first column still reports exactly what was recorded, at the same price.
        assertEquals(before, d.bidAt(0, d.rowAt(99.0)), 0f)
        assertTrue(d.rowAt(108.0) in 0 until d.rows) // and the field now also covers the new prices
    }

    @Test
    fun depthColourScaleIsHeldAfterWarmup() {
        val d = DepthHeatmap(capacity = 200, windowRows = 50)
        fun book(q: Double) = TreeMap<Double, Double>(reverseOrder()).apply { put(99.99, q) } to TreeMap<Double, Double>().apply { put(100.01, q) }
        repeat(DepthHeatmap.WARMUP) { val (b, a) = book(1.0); d.record(1000L * it, b, a, 99.99, 100.01, TradeAccumulator()) }
        val learnt = d.scaleMax
        repeat(20) { val (b, a) = book(1.5); d.record(100_000L + 1000L * it, b, a, 99.99, 100.01, TradeAccumulator()) }
        assertEquals("history must keep its colours", learnt, d.scaleMax, 0f)
    }

    @Test
    fun depthHeatmapRecordsBinsAndRecentres() {
        val d = DepthHeatmap(capacity = 10, windowRows = 100)
        val bids = TreeMap<Double, Double>(reverseOrder()).apply { put(99.99, 5.0); put(99.5, 2.0) }
        val asks = TreeMap<Double, Double>().apply { put(100.01, 3.0) }
        val acc = TradeAccumulator().apply { add(100.0, 1.0, true) }
        d.record(1000, bids, asks, 99.99, 100.01, acc)
        assertEquals(1, d.cols)
        val rb = d.rowAt(99.99)
        assertEquals(99.99 * 5.0, d.bidAt(0, rb).toDouble(), 1e-3)
        assertEquals(100.0, d.buyUsdAt(0), 1e-9)
        // Ring buffer keeps only the newest [capacity] columns.
        repeat(15) { d.record(2000L + it, bids, asks, 99.99, 100.01, TradeAccumulator()) }
        assertEquals(10, d.cols)
        assertEquals(2005L, d.colTime(0))
        // A large move re-anchors the window and keeps the mid inside it.
        val far = TreeMap<Double, Double>(reverseOrder()).apply { put(103.0, 1.0) }
        val farAsk = TreeMap<Double, Double>().apply { put(103.02, 1.0) }
        d.record(9999, far, farAsk, 103.0, 103.02, TradeAccumulator())
        assertTrue(d.rowAt(103.01) in 0 until d.rows)
    }

    @Test
    fun orderBookAppliesDeltasAndHealsCrossing() {
        val b = OrderBook()
        b.replace(listOf(100.0 to 1.0, 99.0 to 2.0), listOf(101.0 to 1.0, 102.0 to 1.0))
        b.apply(listOf(100.0 to 0.0), emptyList())
        assertEquals(99.0, b.bestBid, 0.0)
        b.apply(listOf(101.5 to 1.0), emptyList()) // crosses the 101 ask: the stale ask is dropped
        assertEquals(101.5, b.bestBid, 0.0)
        assertEquals(102.0, b.bestAsk, 0.0)
    }

    @Test
    fun formatting() {
        assertEquals("200.82M", Fmt.compact(200_820_000.0))
        assertEquals("90,282.0", Fmt.price(90282.0))
        assertEquals("+1.50%", Fmt.pct(1.5))
        assertEquals("0.0100%", Fmt.funding(0.0001).removePrefix("+"))
        assertEquals(2.0, Fmt.niceStep(1.9), 0.0)
        assertEquals(5.0, Fmt.niceStep(4.1), 0.0)
    }

    @Test
    fun paletteLutIsOpaqueAndMonotonicEnds() {
        for (p in HeatPalette.entries) {
            assertEquals(256, p.lut.size)
            assertTrue(p.lut.all { (it ushr 24) == 0xFF })
            assertEquals(p.background, p.lut[0])
        }
    }

    @Test
    fun indicators() {
        val e = Indicators.ema(doubleArrayOf(1.0, 1.0, 1.0, 1.0), 2)
        assertEquals(1.0, e[3], 1e-9)
        val r = Indicators.rsi(DoubleArray(30) { it.toDouble() })
        assertEquals(100.0, r[29], 1e-9)
    }
}
