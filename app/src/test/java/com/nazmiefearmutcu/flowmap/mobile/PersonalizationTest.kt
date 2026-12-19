package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.data.*
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockRow
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.WorldStocks
import org.junit.Assert.*
import org.junit.Test

class PersonalizationTest {
    @Test fun favoritesAndHistoryAreUniqueAndInMarketEvenWithMixedSavedLists() {
        val saved = listOf("BTCUSDT", "ETHUSDT", "SOLUSDT", "US:JPM", "US:NVDA", "US:ASELS.IS", "US:AMD", "US:NVDA")
        val nasdaq = mapOf("US:AMD" to "AMD", "US:NVDA" to "NVDA")
        assertEquals(listOf("NVDA", "AMD"), Discovery.inMarket(saved, nasdaq))
        assertTrue(Discovery.inMarket(saved.take(4), nasdaq).isEmpty())
        assertTrue(Discovery.inMarket(saved, emptyMap<String, String>()).isEmpty())
        assertEquals(listOf("ASELS"), Discovery.inMarket(saved, mapOf("US:ASELS.IS" to "ASELS")))
        assertEquals(listOf("BTC", "ETH", "SOL"), Discovery.inMarket(saved, mapOf("ETHUSDT" to "ETH", "SOLUSDT" to "SOL", "BTCUSDT" to "BTC")))
    }

    @Test fun regionalListingsKeepSuffixCurrencyAndExchange() {
        val tr = WorldStocks.parse(Market.TR, """{"data":[{"d":["ASELS","Aselsan",120,5,400,8900,"Technology","Defense","TRY","BIST"]},{"d":["BAD","Missing",null]}]}""").single()
        assertEquals("US:ASELS.IS", tr.symbol)
        assertEquals("TRY", tr.currency)
        assertEquals(Market.TR, Market.forTicker(tr.ticker))
        val hk = WorldStocks.parse(Market.HK, """{"data":[{"d":["700","Tencent",100,0,300,50000,"Technology","Internet","HKD","HKEX"]}]}""").single()
        assertEquals("0700.HK", hk.ticker)
        assertEquals(Market.HK, Market.forTicker(hk.ticker))
        for (market in Market.countries) assertEquals(market, Market.forTicker(market.sample + market.suffix))
    }

    @Test fun relatedIndustryAndChosenTopicsRankAheadOfUnrelatedVolume() {
        fun row(ticker: String, industry: String, volume: Double) =
            StockRow(ticker, ticker, 10.0, 1.0, 1.0, volume, 1.0, industry, industry)
        val bank = row("BANK", "Banking", 10000.0)
        val gpu = row("NVDA", "Semiconductors", 500.0)
        val cpu = row("AMD", "Semiconductors", 200.0)
        val stocks = listOf(bank, gpu, cpu)
        val prefs = Interests(listOf(Market.US), setOf(Topic.AI))
        assertTrue(prefs.includes(Market.NASDAQ))
        assertFalse(prefs.includes(Market.TR))
        assertEquals(listOf(gpu, cpu, bank), Discovery.stocks(stocks, prefs, listOf("BTCUSDT"), emptySet()))
        assertEquals(listOf(cpu, gpu, bank), Discovery.stocks(stocks, Interests(), listOf(cpu.symbol), emptySet()))
        assertEquals(listOf(gpu, cpu, bank), Discovery.stocks(stocks, Interests(), emptyList(), setOf(gpu.symbol)))
    }

    @Test fun cryptoRespectsFocusAndRelatedVolume() {
        val coins = (1..40).map { Ticker(Venue.BINANCE, "C${it}USDT", 1.0, if (it == 20) -15.0 else 0.0, 50.0 - it, 2.0, 0.5) }
        fun rank(focus: CryptoFocus, history: List<String> = emptyList()) = Discovery.crypto(coins, focus, history, emptySet())
        assertEquals(coins.first(), rank(CryptoFocus.VOLUME).first())
        assertEquals(coins[19], rank(CryptoFocus.MOVES).first())
        val personalized = rank(CryptoFocus.BROAD, listOf(coins.last().symbol, coins.last().symbol))
        assertEquals(coins.last(), personalized.first())
        assertEquals(coins[38], personalized[1])
    }
}
