package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewItem
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewLayout
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewSection
import com.nazmiefearmutcu.flowmap.mobile.data.Trade
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.HlPosition
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Hyperliquid
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqEvent
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqSource
import com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase
import com.nazmiefearmutcu.flowmap.mobile.data.news.NewsCategory
import com.nazmiefearmutcu.flowmap.mobile.data.news.NewsItem
import com.nazmiefearmutcu.flowmap.mobile.data.news.Sentiment
import com.nazmiefearmutcu.flowmap.mobile.data.news.Story
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.NasdaqScreener
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockFearGreed
import com.nazmiefearmutcu.flowmap.mobile.engine.DepthMode
import com.nazmiefearmutcu.flowmap.mobile.engine.ObservedLiqField
import com.nazmiefearmutcu.flowmap.mobile.engine.PositionLiqMap
import com.nazmiefearmutcu.flowmap.mobile.engine.TradeHeatmap
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.PinchGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealDataTest {
    private val min = 60_000L

    @Test
    fun tradeHeatmapHoldsExactlyWhatTraded() {
        val trades = List(40) { i -> Trade(i * 3_000L, if (i % 2 == 0) 100.0 else 101.0, 1.0, i % 2 == 0) }
        val h = TradeHeatmap.from(trades, until = 2 * min, rows = 100, intervalMs = min)!!
        assertEquals(2, h.cols)
        var total = 0.0
        for (c in 0 until h.cols) for (r in 0 until h.rows) total += h.value(c, r)
        assertEquals(trades.sumOf { it.usd }, total, 1e-3)
        // Buys at 100 lifted the ask; sells at 101 hit the bid.
        h.mode = DepthMode.ASKS
        assertTrue(h.value(0, h.rowAt(100.0)) > 0f)
        assertEquals(0f, h.value(0, h.rowAt(101.0)))
        h.mode = DepthMode.BIDS
        assertTrue(h.value(0, h.rowAt(101.0)) > 0f)
        // A price nobody traded at stays empty.
        h.mode = DepthMode.TOTAL
        assertEquals(0f, h.value(0, h.rowAt(100.5)))
        assertNull(TradeHeatmap.from(trades.take(5), until = min))
    }

    @Test
    fun observedLiquidationsLandInTheirCell() {
        val candles = List(10) { Candle(it * min, 100.0, 102.0, 98.0, 100.0, 1.0, 100.0) }
        val ev = listOf(
            LiqEvent(2 * min + 5_000, LiqSource.OKX, "BTC", 99.0, 5_000.0, true),
            LiqEvent(2 * min + 9_000, LiqSource.BINANCE, "BTC", 99.0, 1_000.0, true),
            LiqEvent(7 * min, LiqSource.BYBIT, "BTC", 101.5, 2_000.0, false),
        )
        val f = ObservedLiqField.build(ev, candles, 0, 10 * min, min, rows = 200)!!
        val r = f.rowAt(99.0)
        assertEquals(6_000f, f.longAt(2, r), 1e-3f)
        assertEquals(0f, f.shortAt(2, r))
        assertEquals(2_000f, f.shortAt(7, f.rowAt(101.5)), 1e-3f)
        assertEquals(6_000.0, f.totalLong, 1e-6)
        assertEquals(2_000.0, f.totalShort, 1e-6)
        assertEquals(3, f.events)
        // Nothing appears where nothing was reported.
        assertEquals(0f, f.value(5, f.rowAt(100.0)))
    }

    @Test
    fun positionMapPutsLongsBelowAndShortsAbove() {
        val ps = listOf(
            HlPosition("BTC", 1.0, 100.0, 90.0, 100.0, 10.0),
            HlPosition("BTC", 2.0, 100.0, 80.0, 200.0, 5.0),
            HlPosition("BTC", -1.0, 100.0, 120.0, 100.0, 25.0),
        )
        val m = PositionLiqMap.build(ps, 100.0, 60.0)
        val b90 = m.bucketAt(90.0)
        assertEquals(100.0, m.longs.sumOf { it[b90] }, 1e-9)
        assertEquals(100.0, m.shorts.sumOf { it[m.bucketAt(120.0)] }, 1e-9)
        // Cumulative longs grow from the mark price downwards.
        assertEquals(300.0, m.cumulativeLong[m.bucketAt(80.0)], 1e-9)
        assertEquals(100.0, m.cumulativeLong[b90], 1e-9)
        assertEquals(1, PositionLiqMap.bandOf(10.0))
        assertEquals(4, PositionLiqMap.bandOf(100.0))
    }

    @Test
    fun liquidationNamesMatchAcrossVenues() {
        assertEquals("BTC", liqBase("BTCUSDT"))
        assertEquals("PEPE", liqBase("1000PEPEUSDT"))
        assertEquals("ETH", liqBase("ETH-USDT"))
        assertEquals("1INCH", liqBase("1INCHUSDT"))
        assertEquals("PEPE", liqBase("PEPE_USDT"))
        assertEquals("BTC_USDT", com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.contract("BTCUSDT"))
        assertEquals("PEPE_USDT", com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.contract("1000PEPEUSDT"))
    }

    @Test
    fun toneRulesReadFinanceHeadlines() {
        assertTrue(Sentiment.score("Bitcoin hits record high as ETF inflows surge") > 0.15)
        assertTrue(Sentiment.score("Stocks fall after Fed signals rate hike") < -0.15)
        assertTrue(Sentiment.score("Fed cuts rates for the first time this year") > 0.15)
        assertTrue(Sentiment.score("Retailer misses estimates, shares slide") < -0.15)
        assertTrue(Sentiment.score("Bitcoin fails to rally despite inflows") < 0)
        assertTrue(Sentiment.score("Analysts see record low volatility ahead") < 0)
        assertEquals(0.0, Sentiment.score("High inflation and interest rate risk"), 1e-9)
        assertEquals(Sentiment.score("Shares jump"), Sentiment.score("Shares jump"), 0.0)
    }

    @Test
    fun importanceFavoursTierSourcesAndRecency() {
        val now = 10 * 3_600_000L
        fun item(tier: Int, t: Long, title: String = "Markets move on data") = NewsItem(title, "u$tier$t", "P$tier", tier, NewsCategory.MARKETS, t, "", 0.0)
        val wire = Story(item(1, now - 600_000, "Federal Reserve cuts interest rate"), listOf(item(2, now - 500_000), item(3, now - 400_000)))
        val blog = Story(item(3, now - 600_000), emptyList())
        val old = Story(item(1, now - 9 * 3_600_000L, "Federal Reserve cuts interest rate"), emptyList())
        assertTrue(wire.importance(now) > blog.importance(now))
        assertTrue(wire.importance(now) > old.importance(now))
    }

    @Test
    fun verticalPinchNeverZoomsTime() {
        val g = PinchGate()
        g.reset(60f, 400f)
        // Fingers almost aligned vertically: the horizontal span wobbles by 40 % while the
        // vertical one spreads; only price may zoom.
        var fx = 1f
        var fy = 1f
        for (i in 1..20) {
            val (x, y) = g.factors(60f + (i % 3) * 12f, 400f + i * 8f)
            fx *= x; fy *= y
        }
        assertEquals(1f, fx, 1e-6f)
        assertTrue(fy > 1.2f)
        // A diagonal pinch zooms both.
        val d = PinchGate()
        d.reset(300f, 300f)
        val (dx, dy) = d.factors(360f, 360f)
        assertTrue(dx > 1f && dy > 1f)
        // A two-finger drag (spans unchanged) only pans.
        val p = PinchGate()
        p.reset(200f, 200f)
        assertEquals(1f to 1f, p.factors(210f, 195f))
    }

    @Test
    fun nasdaqScreenerParses() {
        val body = """{"data":{"asOf":null,"headers":{},"rows":[
            {"symbol":"NVDA","name":"NVIDIA Corporation Common Stock","lastsale":"${'$'}181.46","netchange":"-2.10","pctchange":"-1.144%","volume":"152,000,000","marketCap":"4,400,000,000,000.00","sector":"Technology","industry":"Semiconductors"},
            {"symbol":"BRK/A","name":"Berkshire","lastsale":"${'$'}700000","netchange":"10","pctchange":"0.1%","volume":"100","marketCap":"1000","sector":"Finance","industry":"Insurance"},
            {"symbol":"ZZZ","name":"No price","lastsale":"NA","netchange":"","pctchange":"","volume":"","marketCap":"","sector":"","industry":""}]}}"""
        val rows = NasdaqScreener.parse(body)
        assertEquals(2, rows.size)
        val n = rows[0]
        assertEquals("NVDA", n.ticker)
        assertEquals(181.46, n.last, 1e-9)
        assertEquals(-1.144, n.changePct, 1e-9)
        assertEquals(152_000_000.0, n.volume, 1e-3)
        assertEquals("BRK.A", rows[1].ticker)
        assertEquals("US:NVDA", n.symbol)
    }

    @Test
    fun cnnFearAndGreedParses() {
        val body = """{"fear_and_greed":{"score":39.8,"rating":"fear","timestamp":"2026-12-04T23:59:54+00:00"},
            "fear_and_greed_historical":{"data":[{"x":1764633600000,"y":29.5,"rating":"fear"},{"x":1764720000000,"y":55.2,"rating":"greed"}]}}"""
        val l = StockFearGreed.parse(body)
        assertEquals(3, l.size)
        assertEquals(40, l.last().value)
        assertEquals(55, l[1].value)
        assertTrue(l.zipWithNext().all { (a, b) -> a.t < b.t })
    }

    @Test
    fun hyperliquidStateParses() {
        val body = """{"assetPositions":[{"position":{"coin":"BTC","szi":"-1.5","entryPx":"44000","liquidationPx":"55264.3","positionValue":"66000","leverage":{"type":"cross","value":20}},"type":"oneWay"},
            {"position":{"coin":"ETH","szi":"2","entryPx":"1400","liquidationPx":null,"positionValue":"2800","leverage":{"type":"cross","value":3}},"type":"oneWay"}]}"""
        val ps = Hyperliquid.parseState(body)
        assertEquals(1, ps.size)
        val p = ps[0]
        assertEquals("BTC", p.coin)
        assertTrue(!p.long)
        assertEquals(55264.3, p.liqPx, 1e-9)
        assertEquals(20.0, p.leverage, 1e-9)
    }

    @Test
    fun overviewLayoutRoundTripsAndGrows() {
        val l = listOf(OverviewItem(OverviewSection.GAINERS, false), OverviewItem(OverviewSection.SENTIMENT, true))
        val back = OverviewLayout.decode(OverviewLayout.encode(l))
        assertEquals(l, back.take(2))
        // Sections the saved layout does not know are appended, each exactly once.
        assertEquals(OverviewSection.entries.size, back.size)
        assertEquals(OverviewLayout.default, OverviewLayout.decode(null))
        assertNotNull(OverviewLayout.decode("BOGUS:1,LOSERS:0").firstOrNull { it.section == OverviewSection.LOSERS && !it.shown })
    }
}
