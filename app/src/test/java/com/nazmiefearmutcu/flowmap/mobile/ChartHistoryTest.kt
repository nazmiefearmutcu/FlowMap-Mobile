package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Venues
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.SecondFeed
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.axisTicks
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.visibleRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ChartHistoryTest {
    private fun bar(t: Long) = Candle(t, 1.0, 2.0, 0.5, 1.5, 1.0, 2.0)

    @Test fun longStockRangeDoesNotUseListingPriceAsPreviousClose() {
        val body = """{"chart":{"result":[{"meta":{"regularMarketPrice":105,"chartPreviousClose":0.044,"regularMarketChangePercent":5},
            "timestamp":[100,86500],"indicators":{"quote":[{"close":[100,105]}]}}]}}"""
        for (iv in listOf(Interval.D1, Interval.W1, Interval.MN1)) {
            val q = com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks.parse(body, "X", intervalMs = iv.ms).first
            assertEquals(100.0, q.previousClose, 1e-6)
            assertEquals(5.0, q.change, 1e-6)
        }
    }

    @Test fun cursorExcludesOverlapsAndKeepsOlderBarsAcrossGaps() {
        val rows = listOf(60L, 50L, 50L, 10L, 5L).map(::bar)
        assertEquals(listOf(5L, 10L, 50L), ProFeed.historyPage(rows, 59L, Interval.M1, true).map { it.t })
        assertTrue(ProFeed.historyPage(rows, 4L, Interval.M1, true).isEmpty())
    }

    @Test fun foldedPagesMatchOneContinuousRequestEvenAtSplitBuckets() {
        for (target in listOf(Interval.H8, Interval.D3)) {
            val rows = (1L..2405L).map { bar(it * target.aggregateFrom.ms) }
            var end = rows.last().t
            val result = mutableListOf<Candle>()
            while (true) {
                val batch = rows.filter { it.t <= end }.takeLast(ProFeed.PAGE)
                val page = ProFeed.historyPage(batch, end, target, false)
                if (page.isEmpty()) break
                result.addAll(0, page)
                end = page.first().t - 1
            }
            assertEquals(ProFeed.aggregate(rows, target), result)
        }
    }

    @Test fun zoomAndPanRequestMoreHistoryWithoutANewTrade() {
        for (iv in Interval.chartIntervals) {
            val ms = iv.ms
            val first = 1_500_000_000_000L
            val vp = ChartViewport().apply {
                plotW = 1000f
                dataStart = first.toDouble()
                dataEnd = dataStart + 1000 * ms
                minXSpan = 8.0 * ms
            }
            assertFalse(vp.needsHistory(first, ms))
            vp.set(vp.dataEnd - 100 * ms, vp.dataEnd, 1.0, 2.0)
            assertFalse(vp.needsHistory(first, ms))
            vp.zoom(0.1f, 1f, 1000f, 0f)
            assertTrue(vp.needsHistory(first, ms))
            val oldX = vp.xMin
            vp.dataStart -= 1000 * ms
            assertFalse(vp.needsHistory(vp.dataStart.toLong(), ms))
            assertEquals(oldX, vp.xMin, 0.0)
            vp.pan(940f, 0f)
            assertTrue(vp.needsHistory(vp.dataStart.toLong(), ms))
        }
    }

    @Test fun showAllKeepsTheFirstAndLastDailyBarsOnScreen() {
        val d = Interval.D1.ms
        val candles = (0L..2650L).map { bar(1_568_000_000_000L + it * d) }
        val vp = ChartViewport()
        vp.set(1.0, 2.0, 1.0, 2.0)
        vp.autoY = false
        vp.follow = false
        val end = candles.last().t + d
        vp.showHistory(candles.first().t, end)
        vp.followTo(end.toDouble(), 0.08)
        val bars = Bars.of(candles)
        assertEquals(candles.indices, visibleRange(bars.t, vp, d, 0))
        assertTrue(vp.autoY && vp.follow)
        assertTrue(axisTicks(vp, bars, d, false).all { it.label.matches(Regex("[0-9]{4}")) })
    }

    @Test fun liveSecondHistory() {
        assumeTrue(System.getenv("FLOWMAP_LIVE_HISTORY_TEST") == "1")
        runBlocking {
            for (venue in Venue.entries) {
                val feed = SecondFeed(venue, "ETHUSDT")
                try {
                    feed.start()
                    val initial = withTimeout(30_000) { feed.state.first { !it.loading && it.candles.isNotEmpty() } }
                    assertTrue(initial.error == null)
                    if (venue == Venue.BYBIT) {
                        assertTrue(initial.reachedStart)
                    } else {
                        val oldest = initial.candles.first().t
                        feed.loadOlder()
                        val older = withTimeout(30_000) {
                            feed.state.first { it.historyError != null || it.candles.first().t < oldest }
                        }
                        assertTrue(older.historyError, older.historyError == null)
                        assertTrue(older.candles.zipWithNext().all { (a, b) -> a.t < b.t })
                    }
                } finally {
                    feed.stop()
                }
            }
        }
    }

    /** Opt in to testing both public REST APIs. Normal builds need no network. */
    @Test fun liveExchangeHistory() {
        assumeTrue(System.getenv("FLOWMAP_LIVE_HISTORY_TEST") == "1")
        runBlocking {
            for (venue in Venue.entries) {
                val api = Venues.api(venue)
                for (iv in Interval.chartIntervals.filter { it != Interval.S1 }) {
                    val native = iv.native(venue)
                    val base = if (native) iv else iv.aggregateFrom
                    val symbol = if (iv.ordinal % 2 == 0) "BTCUSDT" else "ETHUSDT"
                    var end = System.currentTimeMillis()
                    var total = 0
                    var pages = 0
                    while (pages < if (iv.ms >= Interval.D1.ms) 12 else 2) {
                        val rows = api.candlesEndingAt(symbol, base, end, ProFeed.PAGE)
                        val page = ProFeed.historyPage(rows, end, iv, native)
                        if (page.isEmpty()) break
                        assertTrue(page.zipWithNext().all { (a, b) -> a.t < b.t })
                        if (pages > 0) assertEquals(end + 1, iv.closeOf(page.last().t))
                        total += page.size
                        end = page.first().t - 1
                        pages++
                    }
                    if (iv.ms >= Interval.D1.ms) {
                        assertTrue(pages < 12)
                        // Bybit ETHUSDT weekly bars start in March 2021, after BTCUSDT.
                        val cutoff = if (venue == Venue.BYBIT && symbol == "ETHUSDT") "2021-04-01" else "2021-01-01"
                        assertTrue("$venue $symbol $iv stopped at $end", end < java.time.Instant.parse("${cutoff}T00:00:00Z").toEpochMilli())
                    } else assertEquals(2, pages)
                    println("$venue $symbol $iv $total bars in $pages pages, oldest ${java.time.Instant.ofEpochMilli(end + 1)}")
                }
            }
        }
    }
}
