package com.nazmiefearmutcu.flowmap.mobile.assistant

import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import com.nazmiefearmutcu.flowmap.mobile.data.RatioKind
import com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase
import com.nazmiefearmutcu.flowmap.mobile.data.news.FearGreedRepository
import com.nazmiefearmutcu.flowmap.mobile.data.news.NewsRepository
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.NasdaqScreener
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockFearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.TA
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class Quote(val symbol: String, val name: String, val last: Double, val changePct: Double, val high: Double, val low: Double, val note: String = "") {
    val line: String get() = "$name ${Fmt.price(last)} (${Fmt.pct(changePct)})"
}

/** Market facts in words, read from the same public sources as the screens. No forecasts, no advice. */
object MarketFacts {
    fun show(symbol: String) = symbol.removePrefix("US:").removeSuffix("USDT")

    suspend fun quote(symbol: String): Quote {
        if (isStock(symbol)) {
            val (q, _) = YahooStocks.chart(stockTicker(symbol), Interval.M5, null, null, range = "1d", prePost = true)
            return Quote(symbol, stockTicker(symbol), q.latest, q.changePct, q.dayHigh, q.dayLow, if (q.hasExt) tr("${q.extState?.label}: ${Fmt.pct(q.extChangePct)} from the close", "${q.extState?.label}: kapanışa göre ${Fmt.pct(q.extChangePct)}") else q.state.label)
        }
        val t = AppGraph.withVenue(AppGraph.settings.venue.value) { it.ticker(symbol) }.second
        return Quote(symbol, show(symbol), t.last, t.changePct, t.high, t.low, tr("24 h volume ${Fmt.usd(t.quoteVolume)}", "24 sa hacim ${Fmt.usd(t.quoteVolume)}"))
    }

    suspend fun price(symbol: String): String = quote(symbol).let { q -> q.line + tr("\nHigh ${Fmt.price(q.high)} · low ${Fmt.price(q.low)}\n${q.note}", "\nEn yüksek ${Fmt.price(q.high)} · en düşük ${Fmt.price(q.low)}\n${q.note}") }

    suspend fun candles(symbol: String, iv: Interval, n: Int): List<Candle> {
        val now = System.currentTimeMillis()
        if (isStock(symbol)) { val i = YahooStocks.nearest(iv); return YahooStocks.chart(stockTicker(symbol), i, now - minOf(YahooStocks.maxHistoryMs(i), i.ms * n * if (i.ms < 86_400_000L) 5 else 2), now).second.takeLast(n) }
        return AppGraph.withVenue(AppGraph.settings.venue.value) { it.candles(symbol, iv, now - iv.ms * n, now) }.second
    }

    suspend fun technicals(symbol: String, iv: Interval): String {
        val cs = candles(symbol, iv, 260)
        if (cs.size < 30) return tr("Not enough candles for ${show(symbol)} on ${iv.label}.", "${show(symbol)} için ${iv.label} grafikte yeterli mum yok.")
        val b = Bars.of(cs)
        val last = b.c.last()
        fun v(a: DoubleArray) = a.last()
        val rsi = v(TA.rsi(b.c, 14))
        val (dif, dea, _) = TA.macd(b.c, 12, 26, 9)
        val (_, up, dn) = TA.boll(b.c, 20, 2.0)
        val e20 = v(TA.ema(b.c, 20)); val e50 = v(TA.ema(b.c, 50)); val e200 = if (cs.size >= 200) v(TA.ema(b.c, 200)) else Double.NaN
        val atr = v(TA.atr(b, 14))
        fun side(x: Double) = if (x.isNaN()) "—" else "${Fmt.price(x)} " + if (last >= x) tr("(price above)", "(fiyat üstünde)") else tr("(price below)", "(fiyat altında)")
        val zone = if (rsi >= 70) tr("overbought zone", "aşırı alım bölgesi") else if (rsi <= 30) tr("oversold zone", "aşırı satım bölgesi") else tr("neutral zone", "nötr bölge")
        val recent = cs.takeLast(50)
        return listOf(
            "${show(symbol)} · ${iv.label} · ${Fmt.price(last)}",
            "RSI(14) ${Fmt.ratio(rsi)} · $zone",
            "MACD ${if (v(dif) >= v(dea)) tr("above its signal line", "sinyal çizgisinin üstünde") else tr("below its signal line", "sinyal çizgisinin altında")}",
            "EMA20 ${side(e20)}", "EMA50 ${side(e50)}", "EMA200 ${side(e200)}",
            tr("Bollinger ${Fmt.price(v(dn))} – ${Fmt.price(v(up))}", "Bollinger ${Fmt.price(v(dn))} – ${Fmt.price(v(up))}"),
            tr("Last 50 bars: high ${Fmt.price(recent.maxOf { it.h })}, low ${Fmt.price(recent.minOf { it.l })} · ATR ${Fmt.price(atr)}", "Son 50 mum: en yüksek ${Fmt.price(recent.maxOf { it.h })}, en düşük ${Fmt.price(recent.minOf { it.l })} · ATR ${Fmt.price(atr)}"),
            tr("These are measurements, not a forecast.", "Bunlar ölçümdür, tahmin değildir."),
        ).joinToString("\n")
    }

    suspend fun derivatives(symbol: String): String = coroutineScope {
        val now = System.currentTimeMillis()
        val t = async { AppGraph.withVenue(AppGraph.settings.venue.value) { it.ticker(symbol) }.second }
        val ls = async { runCatching { AppGraph.withVenue(AppGraph.settings.venue.value) { a -> a.longShort(symbol, a.ratioKinds.first(), a.statInterval(Interval.H1), 2) }.second.lastOrNull() }.getOrNull() }
        val liq = async { runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.contract(symbol), now - 86_400_000L, now, 25) }; AppGraph.archive.flush(); AppGraph.archive.totals(now - 86_400_000L, now, 86_400_000L, liqBase(symbol)) }
        val k = t.await(); val l = liq.await(); val r = ls.await()
        listOfNotNull(
            "${show(symbol)} ${Fmt.price(k.last)}",
            if (k.fundingRate.isNaN()) null else tr("Funding ${Fmt.funding(k.fundingRate)}", "Fonlama ${Fmt.funding(k.fundingRate)}"),
            if (k.openInterestUsd.isNaN()) null else tr("Open interest ${Fmt.usd(k.openInterestUsd)}", "Açık pozisyon ${Fmt.usd(k.openInterestUsd)}"),
            r?.let { "Long ${Fmt.pct(it.longPct, 1, false)} · short ${Fmt.pct(100 - it.longPct, 1, false)} (${RatioKind.GLOBAL_ACCOUNTS.label})" },
            tr("Recorded liquidations, 24 h: longs ${Fmt.usd(l.sumOf { it.second })}, shorts ${Fmt.usd(l.sumOf { it.third })}", "Kayıtlı likidasyon, 24 sa: long ${Fmt.usd(l.sumOf { it.second })}, short ${Fmt.usd(l.sumOf { it.third })}"),
        ).joinToString("\n")
    }

    suspend fun movers(market: Market, up: Boolean, n: Int = 5): String {
        val rows = if (market.isStock) NasdaqScreener.load(market).filter { it.last >= 1 && it.dollarVolume >= 5e6 && !it.changePct.isNaN() }.map { Quote(it.symbol, it.ticker, it.last, it.changePct, 0.0, 0.0) } else {
            val nc = AppGraph.nonCoinPerps()
            AppGraph.withVenue(AppGraph.settings.venue.value) { AppGraph.tickers(it.venue) }.second.filter { it.quoteVolume > 5e6 && nc?.get(it.symbol) == null }.map { Quote(it.symbol, it.base, it.last, it.changePct, 0.0, 0.0) }
        }
        val s = rows.sortedBy { if (up) -it.changePct else it.changePct }.take(n.coerceIn(1, 20))
        return (if (up) tr("Top gainers · ${market.label}", "En çok yükselenler · ${market.label}") else tr("Top losers · ${market.label}", "En çok düşenler · ${market.label}")) + "\n" + s.joinToString("\n") { it.line }
    }

    suspend fun mood(): String = coroutineScope {
        val c = async { runCatching { FearGreedRepository.history(2).last() }.getOrNull() }
        val s = async { runCatching { StockFearGreed.history().last() }.getOrNull() }
        listOfNotNull(c.await()?.let { tr("Crypto Fear & Greed: ${it.value} (${it.label})", "Kripto Korku ve Açgözlülük: ${it.value} (${it.label})") }, s.await()?.let { tr("US stocks Fear & Greed: ${it.value} (${it.label})", "ABD hisseleri Korku ve Açgözlülük: ${it.value} (${it.label})") })
            .joinToString("\n").ifEmpty { tr("The index could not be loaded.", "Endeks alınamadı.") }
    }

    /** Prices of [symbols] (the user's favourites when empty), for a chat answer or a scheduled brief. */
    suspend fun brief(symbols: List<String>): String = coroutineScope {
        val list = symbols.ifEmpty { AppGraph.settings.watchlists.value.firstOrNull()?.symbols.orEmpty() }.ifEmpty { listOf("BTCUSDT", "ETHUSDT") }.take(8)
        list.map { s -> async { runCatching { quote(s).line }.getOrNull() } }.mapNotNull { it.await() }.joinToString("\n").ifEmpty { tr("Prices could not be loaded.", "Fiyatlar alınamadı.") }
    }

    suspend fun news(query: String?, n: Int = 5): String {
        val now = System.currentTimeMillis()
        val all = NewsRepository.load(48).stories
        val q = query?.let { Parse.fold(it) }.orEmpty()
        val keys = listOf(q) + when (q) { "btc" -> listOf("bitcoin"); "eth" -> listOf("ethereum", "ether"); "sol" -> listOf("solana"); "nvda" -> listOf("nvidia"); "aapl" -> listOf("apple"); "tsla" -> listOf("tesla"); else -> emptyList() }
        val hits = if (q.isEmpty()) all else all.filter { s -> val t = " " + Parse.fold(s.lead.title + " " + s.lead.summary) + " "; keys.any { k -> Regex("\\b${Regex.escape(k)}\\b").containsMatchIn(t) } }
        if (hits.isEmpty()) return tr("No recent headline mentions \"$query\".", "Son haberlerde \"$query\" geçmiyor.")
        return hits.sortedByDescending { it.importance(now) }.take(n).joinToString("\n\n") { s ->
            val tone = if (s.sentiment > 0.15) tr("positive", "olumlu") else if (s.sentiment < -0.15) tr("negative", "olumsuz") else tr("neutral", "nötr")
            "• ${s.lead.title}\n${s.lead.publisher} · ${if (s.lead.published > 0) Fmt.ago(s.lead.published) else ""} · $tone"
        }
    }
}
