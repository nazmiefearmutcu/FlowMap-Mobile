package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.BinanceParse
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.MarketState
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockDirectory
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockListing
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsSessionTime
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.ui.components.stocksFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StocksTest {
    private val nasdaq = """
        Symbol|Security Name|Market Category|Test Issue|Financial Status|Round Lot Size|ETF|NextShares
        AAPL|Apple Inc. - Common Stock|Q|N|N|100|N|N
        SNDK|Sandisk Corporation - Common Stock When-Issued|Q|N|N|10|N|N
        QQQ|Invesco QQQ Trust, Series 1|G|N|N|100|Y|N
        ZXZZT|NASDAQ TEST STOCK|G|Y|N|100|N|N
        File Creation Time: 1128202620:00|||||||
    """.trimIndent()
    private val other = """
        ACT Symbol|Security Name|Exchange|CQS Symbol|ETF|Round Lot Size|Test Issue|NASDAQ Symbol
        SOL|Emeren Group Ltd Common Stock|N|SOL|N|100|N|SOL
        BTC|Grayscale Bitcoin Mini Trust ETF|P|BTC|Y|100|N|BTC
        SND|Smart Sand, Inc. Common Stock|Z|SND|N|100|N|SND
        File Creation Time: 1128202620:00|||||||
    """.trimIndent()

    private val all = StockDirectory.parseNasdaq(nasdaq) + StockDirectory.parseOther(other)

    @Test fun directoryParsesBothFilesAndDropsTestIssues() {
        assertEquals(listOf("AAPL", "SNDK", "QQQ", "SOL", "BTC", "SND"), all.map { it.ticker })
        assertEquals(StockListing("SNDK", "Sandisk Corporation", "Nasdaq GS", false), all[1])
        assertEquals("NYSE", all.first { it.ticker == "SOL" }.exchange)
        assertTrue(all.first { it.ticker == "BTC" }.etf)
    }

    @Test fun searchRanksExactTickerThenPrefixThenName() {
        assertEquals(listOf("SNDK"), StockDirectory.search(all, "sndk").map { it.ticker })
        assertEquals(listOf("SND", "SNDK"), StockDirectory.search(all, "snd").map { it.ticker })
        assertEquals("SNDK", StockDirectory.search(all, "sandisk").first().ticker)
        assertEquals("AAPL", StockDirectory.search(all, "apple").first().ticker)
    }

    @Test fun listedStockComesBeforeItsStockPerpetual() {
        val hits = StockDirectory.search(all, "SNDK")
        assertTrue(stocksFirst("sndk", hits, mapOf("SNDK" to "SNDKUSDT"), mapOf("SNDKUSDT" to "EQUITY")))
        // Without Binance's classification an exact, non-ETF stock still wins.
        assertTrue(stocksFirst("sndk", hits, mapOf("SNDK" to "SNDKUSDT"), null))
    }

    @Test fun coinTickersKeepTheirPerpetualFirst() {
        assertFalse(stocksFirst("SOL", StockDirectory.search(all, "SOL"), mapOf("SOL" to "SOLUSDT"), emptyMap()))
        assertFalse(stocksFirst("BTC", StockDirectory.search(all, "BTC"), mapOf("BTC" to "BTCUSDT"), null))
        // A company name with no perpetual lists the stock.
        assertTrue(stocksFirst("APPLE", StockDirectory.search(all, "APPLE"), emptyMap(), emptyMap()))
    }

    @Test fun binanceExchangeInfoMarksNonCoinPerpetuals() {
        val info = """{"symbols":[{"symbol":"BTCUSDT","underlyingType":"COIN"},{"symbol":"SNDKUSDT","underlyingType":"EQUITY"},{"symbol":"XAUUSDT","underlyingType":"COMMODITY"}]}"""
        assertEquals(mapOf("SNDKUSDT" to "EQUITY", "XAUUSDT" to "COMMODITY"), BinanceParse.nonCoinUnderlyings(info))
    }

    @Test fun yahooChartParsesQuoteAndSkipsEmptyBars() {
        val body = """{"chart":{"result":[{"meta":{"currency":"USD","symbol":"SNDK","fullExchangeName":"NasdaqGS","regularMarketPrice":85.36,
            "previousClose":73.61,"regularMarketChangePercent":15.963,"regularMarketDayHigh":85.44,"regularMarketDayLow":77.1,"regularMarketVolume":97928204,
            "fiftyTwoWeekHigh":294.3,"fiftyTwoWeekLow":23.46,"longName":"Sandisk Corporation","regularMarketTime":1795802400,
            "currentTradingPeriod":{"pre":{"start":1795770000,"end":1795789800},"regular":{"start":1795789800,"end":1795802400},"post":{"start":1795802400,"end":1795816800}}},
            "timestamp":[1795789800,1795790100,1795790400],"indicators":{"quote":[{"open":[80.0,null,81.0],"high":[81.0,null,82.0],"low":[79.5,null,80.5],"close":[80.5,null,81.5],"volume":[1000,null,2000]}]}}],"error":null}}"""
        val (q, candles) = YahooStocks.parse(body, "SNDK", now = 1795790000_000L)
        assertEquals(2, candles.size)
        assertEquals(1795789800_000L, candles[0].t)
        assertEquals(81.5 * 2000, candles[1].quoteVolume, 1e-9)
        assertEquals("Sandisk Corporation", q.name)
        assertEquals(85.36 - 73.61, q.change, 1e-9)
        assertEquals(MarketState.OPEN, q.state)
        assertEquals(MarketState.CLOSED, YahooStocks.parse(body, "SNDK", now = 1795900000_000L).first.state)
    }

    @Test fun yahooZeroVolumePointAtTheCloseIsDropped() {
        val body = """{"chart":{"result":[{"meta":{"regularMarketPrice":85.0,"previousClose":80.0,"regularMarketTime":1795790700},"timestamp":[1795789800,1795790700],
            "indicators":{"quote":[{"open":[84.0,85.0],"high":[86.0,99.0],"low":[83.0,85.0],"close":[85.0,85.0],"volume":[1000,0]}]}}]}}"""
        assertEquals(1, YahooStocks.parse(body, "X", intervalMs = Interval.M15.ms).second.size)
    }

    @Test fun yahooClosingPointInsideTheLastBarIsDropped() {
        val body = """{"chart":{"result":[{"meta":{"regularMarketPrice":85.0,"previousClose":80.0},"timestamp":[1795789800,1795791600],
            "indicators":{"quote":[{"open":[84.0,85.0],"high":[86.0,99.0],"low":[83.0,85.0],"close":[85.0,85.0],"volume":[1000,0]}]}}]}}"""
        assertEquals(2, YahooStocks.parse(body, "X").second.size)
        val bars = YahooStocks.parse(body, "X", intervalMs = Interval.H1.ms).second
        assertEquals(1, bars.size)
        assertEquals(86.0, bars[0].h, 0.0)
    }

    @Test fun extendedHoursAxisJoinsAfterHoursToTheNextPreMarket() {
        val m5 = UsSessionTime(Interval.M5.ms, extended = true)
        val fri1855 = 1795218900_000L // Fri 2026-11-20 18:55 New York, last after-hours bar
        val mon0400 = 1795424400_000L // Mon 2026-11-23 04:00, first pre-market bar
        assertEquals(5 * 60_000L, m5.toAxis(mon0400) - m5.toAxis(fri1855))
        for (t in listOf(fri1855, mon0400, 1795444200_000L)) assertEquals(t, m5.toReal(m5.toAxis(t)))
        assertTrue(m5.isExtended(1795435200_000L))   // 07:00
        assertFalse(m5.isExtended(1795447800_000L))  // 10:30
        assertTrue(m5.isExtended(1795471200_000L))   // 17:00
        assertFalse(m5.inSession(1795478400_000L))   // 19:00, past Yahoo's after-hours data
        assertFalse(m5.inSession(1795420800_000L))   // 03:00
        // After an early close, after hours ends at 17:00 and joins Monday's pre-market.
        assertEquals(5 * 60_000L, m5.toAxis(1796029200_000L) - m5.toAxis(1795816500_000L))
    }

    @Test fun hourlyExtendedBarsDoNotOverlapAtTheOpenAndClose() {
        val h1 = UsSessionTime(Interval.H1.ms, extended = true)
        // Yahoo's hourly bars: … 09:00 (half an hour), 09:30 … 15:30 (half an hour), 16:00 …
        assertEquals(Interval.H1.ms, h1.toAxis(1795444200_000L) - h1.toAxis(1795442400_000L))
        assertEquals(Interval.H1.ms, h1.toAxis(1795467600_000L) - h1.toAxis(1795465800_000L))
    }

    @Test fun afterHoursPriceIsReportedApartFromTheClose() {
        val body = """{"chart":{"result":[{"meta":{"regularMarketPrice":80.0,"previousClose":78.0,"regularMarketTime":1795208400},
            "timestamp":[1795208100,1795208400,1795208700],"indicators":{"quote":[{"open":[79.0,80.0,80.5],"high":[80.0,81.0,81.0],
            "low":[79.0,80.0,80.4],"close":[80.0,80.6,80.8],"volume":[1000,0,0]}]}}]}}"""
        val (q, bars) = YahooStocks.parse(body, "X", intervalMs = Interval.M5.ms, prePost = true)
        assertEquals(3, bars.size)
        assertEquals(MarketState.POST, q.extState)
        assertEquals(80.8, q.extPrice, 0.0)
        assertEquals(80.8, q.latest, 0.0)
        assertEquals(1.0, q.extChangePct, 1e-9)
        // Without extended hours the after-hours points are not bars and there is no extended price.
        val (q2, bars2) = YahooStocks.parse(body, "X", intervalMs = Interval.M5.ms)
        assertEquals(1, bars2.size)
        assertFalse(q2.hasExt)
    }

    @Test fun calendarRulesMatchThePublishedSchedules() {
        // NYSE schedules 2023–2027 (holidays and 13:00 early closes), as published by the exchange.
        val holidays = longArrayOf(19359L, 19373L, 19408L, 19454L, 19506L, 19527L, 19542L, 19604L, 19684L, 19716L, 19723L, 19737L, 19772L, 19811L, 19870L, 19893L, 19908L, 19968L, 20055L, 20082L, 20089L, 20097L, 20108L, 20136L, 20196L, 20234L, 20258L, 20273L, 20332L, 20419L, 20447L, 20454L, 20472L, 20500L, 20546L, 20598L, 20623L, 20637L, 20703L, 20783L, 20812L, 20819L, 20836L, 20864L, 20903L, 20969L, 20987L, 21004L, 21067L, 21147L, 21176L)
        val early = longArrayOf(19541L, 19685L, 19907L, 20056L, 20081L, 20272L, 20420L, 20446L, 20784L, 20811L, 21148L)
        val from = 19358L // 2023-01-01
        val to = 21184L   // 2028-01-01
        assertEquals(holidays.toList(), com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsMarketCalendar.holidays.filter { it in from until to })
        assertEquals(early.toList(), com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsMarketCalendar.earlyCloses.filter { it in from until to })
        // Far beyond the old fixed table: Thanksgiving 2031 is Thursday 27 November.
        assertTrue(com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsMarketCalendar.isHoliday(java.time.LocalDate.of(2031, 11, 27).toEpochDay()))
        assertEquals(java.time.LocalDate.of(2030, 4, 21), com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsMarketCalendar.easter(2030))
    }

    @Test fun drawingPointsKeepWallClockTimeAndLandOnTheirBar() {
        val bar = 1795444200_000L // Mon 2026-11-23 09:30
        for (ext in listOf(false, true)) {
            val map = UsSessionTime(Interval.M5.ms, extended = ext)
            val axis = map.toAxis(bar)
            val vp = com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport().apply { plotW = 1000f; plotH = 1000f; set(axis - 3_000_000.0, axis + 3_000_000.0, 80.0, 90.0) }
            val g = com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawGeom(vp, Interval.M5.ms / 2) { map.toAxis(it) }
            // The same stored point sits on the same bar with or without extended hours.
            assertEquals(vp.xToPx((axis + Interval.M5.ms / 2).toDouble()), g.x(com.nazmiefearmutcu.flowmap.mobile.ui.pro.DPoint(bar, 85.0)), 0.01f)
        }
    }

    @Test fun unsupportedIntervalsMapToTheNearestStockInterval() {
        assertEquals(Interval.H1, YahooStocks.nearest(Interval.H4))
        assertEquals(Interval.D1, YahooStocks.nearest(Interval.D3))
        assertEquals(Interval.M5, YahooStocks.nearest(Interval.M3))
        assertEquals(Interval.M15, YahooStocks.nearest(Interval.M15))
    }

    @Test fun sessionAxisClosesNightsAndWeekends() {
        val m5 = UsSessionTime(Interval.M5.ms)
        // Friday 2026-11-20 15:55 New York (20:55 UTC) and Monday 2026-11-23 09:30 (14:30 UTC).
        val fri = 1795208100_000L
        val mon = 1795444200_000L
        assertEquals(5 * 60_000L, m5.toAxis(mon) - m5.toAxis(fri))
        assertEquals(fri, m5.toReal(m5.toAxis(fri)))
        assertEquals(mon, m5.toReal(m5.toAxis(mon)))
        // Hourly bars: the half-hour last bar still leaves a full bar before the next session.
        val h1 = UsSessionTime(Interval.H1.ms)
        val fri1530 = 1795206600_000L
        assertEquals(Interval.H1.ms, h1.toAxis(mon) - h1.toAxis(fri1530))
        // Daily bars: Friday and Monday are neighbours.
        val d1 = UsSessionTime(Interval.D1.ms)
        assertEquals(Interval.D1.ms, d1.toAxis(mon) - d1.toAxis(fri))
    }

    @Test fun sessionAxisSkipsHolidaysAndEarlyCloses() {
        val m5 = UsSessionTime(Interval.M5.ms)
        val wed1555 = 1795640100_000L // Wed 2026-11-25 15:55 New York; Thanksgiving follows
        val fri0930 = 1795789800_000L // Fri 2026-11-27 09:30, an early close (13:00)
        val fri1255 = 1795802100_000L
        val mon0930 = 1796049000_000L // Mon 2026-11-30 09:30
        assertEquals(5 * 60_000L, m5.toAxis(fri0930) - m5.toAxis(wed1555))
        assertEquals(5 * 60_000L, m5.toAxis(mon0930) - m5.toAxis(fri1255))
        for (t in listOf(wed1555, fri0930, fri1255, mon0930)) assertEquals(t, m5.toReal(m5.toAxis(t)))
        val d1 = UsSessionTime(Interval.D1.ms)
        assertEquals(Interval.D1.ms, d1.toAxis(fri0930) - d1.toAxis(wed1555))
        assertEquals(Interval.D1.ms, d1.toAxis(mon0930) - d1.toAxis(fri0930))
        assertEquals(1795737600_000L, Math.floorDiv(d1.toReal(d1.toAxis(fri0930)), 86_400_000L) * 86_400_000L)
    }
}
