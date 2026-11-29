package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertKind
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertRules
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertStore
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.PriceAlert
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartType
import com.nazmiefearmutcu.flowmap.mobile.data.pro.IndicatorConfig
import com.nazmiefearmutcu.flowmap.mobile.data.pro.PriceScale
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProSettings
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.TA
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DPoint
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawTool
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.Drawing
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawingStore
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.LineDash
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.countdown
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.priceTicks
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.visibleRange
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.group
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.tickOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaTest {
    private val closes = doubleArrayOf(44.34, 44.09, 44.15, 43.61, 44.33, 44.83, 45.10, 45.42, 45.84, 46.08, 45.89, 46.03, 45.61, 46.28, 46.28, 46.00, 46.03, 46.41, 46.22, 45.64)

    private fun bars(c: DoubleArray, spread: Double = 0.5): Bars {
        val n = c.size
        return Bars(
            LongArray(n) { it * 60_000L }, DoubleArray(n) { if (it == 0) c[0] else c[it - 1] }, DoubleArray(n) { c[it] + spread },
            DoubleArray(n) { c[it] - spread }, c, DoubleArray(n) { 10.0 + it }, DoubleArray(n) { (10.0 + it) * c[it] }, DoubleArray(n) { (10.0 + it) * c[it] * 0.6 },
        )
    }

    @Test fun smaAveragesTheWindow() {
        val s = TA.sma(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), 3)
        assertTrue(s[0].isNaN() && s[1].isNaN())
        assertEquals(2.0, s[2], 1e-12); assertEquals(3.0, s[3], 1e-12); assertEquals(4.0, s[4], 1e-12)
    }

    @Test fun emaSeedsWithSmaThenSmooths() {
        val e = TA.ema(doubleArrayOf(1.0, 2.0, 3.0, 4.0), 3)
        assertEquals(2.0, e[2], 1e-12)          // SMA of the first three
        assertEquals(3.0, e[3], 1e-12)          // 4*0.5 + 2*0.5
    }

    @Test fun wmaWeightsRecentValues() {
        val w = TA.wma(doubleArrayOf(1.0, 2.0, 3.0), 3)
        assertEquals((1 * 1 + 2 * 2 + 3 * 3) / 6.0, w[2], 1e-12)
    }

    @Test fun rsiMatchesWilderReference() {
        // Wilder's classic example (prices rounded to cents): average gain 3.34/14, loss 1.40/14.
        val r = TA.rsi(closes, 14)
        assertEquals(100 - 100 / (1 + 3.34 / 1.40), r[14], 1e-6)
        assertTrue(r.drop(14).all { it in 0.0..100.0 })
    }

    @Test fun bollingerIsSymmetricAroundTheAverage() {
        val (m, u, l) = TA.boll(closes, 5, 2.0)
        for (i in 4 until closes.size) assertEquals(u[i] - m[i], m[i] - l[i], 1e-9)
    }

    @Test fun macdHistogramIsDifMinusDea() {
        val (dif, dea, h) = TA.macd(closes, 3, 6, 2)
        for (i in closes.indices) if (!h[i].isNaN()) assertEquals(dif[i] - dea[i], h[i], 1e-12)
    }

    @Test fun oscillatorsStayInRange() {
        val b = bars(closes)
        val (k, d, _) = TA.kdj(b, 9, 3, 3)
        assertTrue(k.filter { !it.isNaN() }.all { it in 0.0..100.0 } && d.filter { !it.isNaN() }.all { it in 0.0..100.0 })
        val (sk, sd) = TA.stochRsi(closes, 5, 5, 3, 3)
        assertTrue(sk.filter { !it.isNaN() }.all { it in 0.0..100.0 } && sd.filter { !it.isNaN() }.all { it in 0.0..100.0 })
        assertTrue(TA.wr(b, 5).filter { !it.isNaN() }.all { it in 0.0..100.0 })
        assertTrue(TA.mfi(b, 5).filter { !it.isNaN() }.all { it in 0.0..100.0 })
    }

    @Test fun heikinAshiFollowsItsDefinition() {
        val b = bars(closes)
        val (o, h, l, c) = TA.heikinAshi(b)
        for (i in 1 until b.size) {
            assertEquals((b.o[i] + b.h[i] + b.l[i] + b.c[i]) / 4, c[i], 1e-12)
            assertEquals((o[i - 1] + c[i - 1]) / 2, o[i], 1e-12)
            assertTrue(h[i] >= maxOf(o[i], c[i]) && l[i] <= minOf(o[i], c[i]))
        }
    }

    @Test fun sarAndSupertrendTrailOnTheRightSide() {
        val up = DoubleArray(40) { 100.0 + it }
        val b = bars(up, 0.4)
        val s = TA.sar(b, 0.02, 0.2)
        for (i in 5 until 40) assertTrue("SAR below price in an uptrend", s[i] < b.l[i])
        val (line, dir) = TA.supertrend(b, 5, 2.0)
        for (i in 10 until 40) { assertEquals(1, dir[i]); assertTrue(line[i] < b.c[i]) }
    }

    @Test fun obvAndDeltaAccumulate() {
        val b = bars(doubleArrayOf(1.0, 2.0, 1.5, 3.0))
        assertEquals(doubleArrayOf(0.0, 11.0, -1.0, 12.0).toList(), TA.obv(b).toList())
        val d = TA.takerDelta(b)
        assertEquals(2 * b.tbq[1] - b.qv[1], d[1], 1e-9)
        assertEquals(d.sum(), TA.cumulative(d).last(), 1e-6)
    }

    @Test fun vwapResetsEachUtcDay() {
        val day = 86_400_000L
        val b = Bars(longArrayOf(0, 3_600_000, day), doubleArrayOf(1.0, 1.0, 5.0), doubleArrayOf(1.0, 1.0, 5.0), doubleArrayOf(1.0, 1.0, 5.0), doubleArrayOf(1.0, 3.0, 5.0), doubleArrayOf(1.0, 1.0, 1.0), DoubleArray(3), DoubleArray(3))
        val v = TA.vwap(b, 3_600_000L)
        assertEquals((1.0 + 5.0 / 3) / 2, v[1], 1e-9)
        assertEquals(5.0, v[2], 1e-9) // new day starts over
    }

    @Test fun ichimokuAndChannelsHaveExpectedShape() {
        val b = bars(DoubleArray(80) { 100 + kotlin.math.sin(it / 5.0) * 5 })
        val ich = TA.ichimoku(b, 9, 26, 52)
        assertEquals(5, ich.size)
        val (m, u, l) = TA.donchian(b, 10)
        for (i in 9 until 80) assertTrue(l[i] <= m[i] && m[i] <= u[i])
        val (km, ku, kl) = TA.keltner(b, 20, 2.0, 10)
        for (i in 25 until 80) assertTrue(kl[i] < km[i] && km[i] < ku[i])
    }
}

class ProEngineTest {
    private fun candle(t: Long, o: Double, h: Double, l: Double, c: Double, v: Double = 1.0) = Candle(t, o, h, l, c, v, v * c, v * c / 2)

    @Test fun aggregateFoldsShorterCandles() {
        val h4 = Interval.H4.ms
        val base = listOf(candle(0, 10.0, 12.0, 9.0, 11.0), candle(h4, 11.0, 15.0, 10.0, 14.0), candle(2 * h4, 14.0, 14.5, 13.0, 13.5))
        val out = ProFeed.aggregate(base, Interval.H8)
        assertEquals(2, out.size)
        assertEquals(10.0, out[0].o, 0.0); assertEquals(15.0, out[0].h, 0.0); assertEquals(9.0, out[0].l, 0.0); assertEquals(14.0, out[0].c, 0.0)
        assertEquals(2.0, out[0].volume, 0.0)
        assertEquals(2 * h4, out[1].t)
    }

    @Test fun mergeKeepsOrderAndPrefersFreshCandles() {
        val m = ProFeed.merge(listOf(candle(0, 1.0, 1.0, 1.0, 1.0), candle(60_000, 2.0, 2.0, 2.0, 2.0)), listOf(candle(60_000, 3.0, 3.0, 3.0, 3.0), candle(-60_000, 0.0, 0.0, 0.0, 0.0)))
        assertEquals(listOf(-60_000L, 0L, 60_000L), m.map { it.t })
        assertEquals(3.0, m.last().c, 0.0)
    }

    @Test fun weeklyAndMonthlyBucketsAlignToCalendar() {
        // 2026-11-19 (a Thursday) 12:00 UTC belongs to the week starting Monday 2026-11-16.
        val thursday = 1_795_089_600_000L
        val monday = 1_794_787_200_000L
        assertEquals(monday, Interval.W1.bucket(thursday))
        // and to the month starting 2026-11-01.
        assertEquals(1_793_491_200_000L, Interval.MN1.bucket(thursday))
        assertEquals(1_796_083_200_000L, Interval.MN1.closeOf(1_793_491_200_000L))
    }

    @Test fun settingsSurviveARoundTrip() {
        val s = ProSettings(
            chartType = ChartType.HEIKIN_ASHI, interval = Interval.H8, favorites = listOf(Interval.M5, Interval.D3),
            overlays = listOf(IndicatorConfig("BOLL", listOf(21.0, 2.5), hidden = true)), panes = listOf(IndicatorConfig("RSI", listOf(14.0, 0.0, 0.0))),
            scale = PriceScale.LOG, invert = true, countdown = false, compare = listOf("ETHUSDT"),
        )
        assertEquals(s, ProSettings.fromJson(s.toJson()))
        assertEquals(ProSettings(), ProSettings.fromJson("not json"))
    }

    @Test fun drawingsSurviveARoundTrip() {
        val d = listOf(
            Drawing(1, DrawTool.FIB, listOf(DPoint(0, 100.0), DPoint(60_000, 110.0)), 0xFF29B6F6.toInt(), 3f, LineDash.DASHED, "", locked = true),
            Drawing(2, DrawTool.TEXT, listOf(DPoint(5, 1.5)), 0xFFF0B90B.toInt(), text = "breakout"),
        )
        assertEquals(d, DrawingStore.decode(DrawingStore.encode(d)))
    }

    @Test fun logAxisKeepsPricesAndRoundTrips() {
        val v = ChartViewport().apply { plotW = 1000f; plotH = 1000f; logY = true; set(0.0, 1.0, kotlin.math.ln(100.0), kotlin.math.ln(400.0)) }
        assertEquals(500f, v.yToPx(200.0), 0.01f) // geometric middle
        assertEquals(200.0, v.pxToY(500f), 1e-6)
        v.invertY = true
        assertEquals(0f, v.yToPx(100.0), 0.01f) // lowest price at the top when inverted
        val ticks = priceTicks(v, 6)
        assertTrue(ticks.isNotEmpty() && ticks.all { it in 100.0..400.0 })
    }

    @Test fun visibleRangeCoversTheWindow() {
        val t = LongArray(100) { it * 60_000L }
        val v = ChartViewport().apply { plotW = 100f; plotH = 100f; set(10 * 60_000.0, 20 * 60_000.0, 0.0, 1.0) }
        val r = visibleRange(t, v, 60_000L, extra = 0)
        assertTrue(r.first <= 10 && r.last >= 20)
    }

    @Test fun countdownFormats() {
        assertEquals("42s", countdown(42_000))
        assertEquals("12:05", countdown(725_000))
        assertEquals("3:12:05", countdown(11_525_000))
        assertEquals("2d 4h", countdown(2 * 86_400_000L + 4 * 3_600_000L))
    }

    @Test fun orderBookGroupsByStep() {
        val bids = listOf(100.3 to 1.0, 100.1 to 2.0, 99.9 to 3.0)
        val asks = listOf(100.4 to 1.0, 100.6 to 1.5, 101.2 to 2.0)
        assertEquals(0.1, tickOf(bids, asks), 1e-9)
        val gb = group(bids, 1.0, true)
        assertEquals(listOf(100.0 to 3.0, 99.0 to 3.0), gb)
        val ga = group(asks, 1.0, false)
        assertEquals(listOf(101.0 to 2.5, 102.0 to 2.0), ga)
    }
}

class AlertTest {
    private fun ticker(last: Double, chg: Double = 0.0) = Ticker(Venue.BINANCE, "BTCUSDT", last, chg, 0.0, 0.0, 0.0)
    private val above = PriceAlert(1, Venue.BINANCE, "BTCUSDT", AlertKind.ABOVE, 100.0)

    @Test fun firesOnceOnCrossing() {
        var (a, fired) = AlertRules.step(above, ticker(99.0))
        assertFalse(fired)
        AlertRules.step(a, ticker(101.0)).let { a = it.first; fired = it.second }
        assertTrue(fired)
        assertFalse("one-shot alerts switch off", a.enabled)
        assertFalse(AlertRules.step(a, ticker(102.0)).second)
    }

    @Test fun repeatingAlertRearmsAfterClearing() {
        var a = above.copy(repeat = true)
        a = AlertRules.step(a, ticker(101.0)).also { assertTrue(it.second) }.first
        a = AlertRules.step(a, ticker(102.0)).also { assertFalse("no repeat while still above", it.second) }.first
        a = AlertRules.step(a, ticker(98.0)).first
        assertTrue(AlertRules.step(a, ticker(100.5)).second)
    }

    @Test fun alertCreatedWhileTrueWaitsForTheNextCrossing() {
        val armed = AlertRules.initialArmed(AlertKind.ABOVE, 100.0, last = 105.0, changePct = 0.0)
        assertFalse(armed)
        val a = above.copy(armed = armed)
        assertFalse(AlertRules.step(a, ticker(106.0)).second)
        val cleared = AlertRules.step(a, ticker(99.0)).first
        assertTrue(AlertRules.step(cleared, ticker(101.0)).second)
    }

    @Test fun changeAlertsUseTheDailyPercentage() {
        val a = PriceAlert(2, Venue.BYBIT, "ETHUSDT", AlertKind.CHANGE_DOWN, -5.0)
        assertTrue(AlertRules.step(a, ticker(1.0, chg = -6.0)).second)
        assertFalse(AlertRules.step(a, ticker(1.0, chg = -4.0)).second)
    }

    @Test fun alertsSurviveARoundTrip() {
        val list = listOf(above.copy(note = "breakout", repeat = true, triggeredAt = 5, armed = false))
        assertEquals(list, AlertStore.decode(AlertStore.encode(list)))
    }
}
