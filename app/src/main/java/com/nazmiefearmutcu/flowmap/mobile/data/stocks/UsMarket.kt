package com.nazmiefearmutcu.flowmap.mobile.data.stocks

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.FearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** One stock from Nasdaq's official screener (every listed stock of an exchange in one request). */
data class StockRow(
    val ticker: String,
    val name: String,
    val last: Double,
    val change: Double,
    val changePct: Double,
    val volume: Double,
    val marketCap: Double,
    val sector: String,
    val industry: String,
    val currency: String = "USD",
) {
    /** Traded value today, for "most active". */
    val dollarVolume: Double get() = last * volume
    val symbol: String get() = "US:$ticker"
}

/**
 * Nasdaq's public screener API: last sale, change, volume, market cap, sector and industry of
 * every stock listed on Nasdaq, NYSE or NYSE American. Cached for 30 seconds per exchange.
 */
object NasdaqScreener {
    private val lock = Mutex()
    private val cache = HashMap<Market, Pair<Long, List<StockRow>>>()

    suspend fun load(market: Market, maxAgeMs: Long = 30_000): List<StockRow> = lock.withLock {
        val ex = market.exchange ?: return emptyList()
        cache[market]?.takeIf { System.currentTimeMillis() - it.first < maxAgeMs }?.let { return it.second }
        if (market.region.isNotEmpty()) {
            val rows = WorldStocks.load(market)
            cache[market] = System.currentTimeMillis() to rows
            return rows
        }
        val body = Http.get("https://api.nasdaq.com/api/screener/stocks?tableonly=true&limit=10000&exchange=$ex&download=true", Http.BROWSER_HEADERS)
        val rows = parse(body)
        cache[market] = System.currentTimeMillis() to rows
        rows
    }

    private fun num(s: String?): Double = s?.replace("$", "")?.replace(",", "")?.replace("%", "")?.trim()?.toDoubleOrNull() ?: Double.NaN

    fun parse(body: String): List<StockRow> {
        val rows = JSONObject(body).getJSONObject("data").getJSONArray("rows")
        val out = ArrayList<StockRow>(rows.length())
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            val t = o.optString("symbol").trim()
            if (t.isEmpty() || t.contains('^')) continue
            val last = num(o.optString("lastsale"))
            if (last.isNaN() || last <= 0) continue
            out += StockRow(
                ticker = t.replace('/', '.'), name = o.optString("name").trim(), last = last,
                change = num(o.optString("netchange")), changePct = num(o.optString("pctchange")),
                volume = num(o.optString("volume")), marketCap = num(o.optString("marketCap")),
                sector = o.optString("sector"), industry = o.optString("industry"),
            )
        }
        return out
    }
}

/** A US index (or index ETF) with today's intraday line. */
data class IndexQuote(val ticker: String, val name: String, val quote: StockQuote, val line: List<Candle>)

object UsIndices {
    /** Indices for each exchange; the first is the exchange's own composite. */
    fun forMarket(m: Market): List<Pair<String, String>> = when (m) {
        Market.NASDAQ -> listOf("^IXIC" to "Nasdaq Composite", "^NDX" to "Nasdaq-100", "^GSPC" to "S&P 500")
        Market.NYSE -> listOf("^NYA" to "NYSE Composite", "^DJI" to "Dow Jones", "^GSPC" to "S&P 500")
        Market.AMEX -> listOf("^XAX" to "NYSE American Composite", "^GSPC" to "S&P 500", "^RUT" to "Russell 2000")
        Market.CRYPTO -> emptyList()
        Market.US -> listOf("^GSPC" to "S&P 500", "^IXIC" to "Nasdaq Composite", "^DJI" to "Dow Jones")
        Market.TR -> listOf("XU100.IS" to "BIST 100", "XU030.IS" to "BIST 30", "XBANK.IS" to "BIST Banka")
        else -> listOf(m.benchmark to m.benchmark.removePrefix("^").substringBefore("."))
    }

    suspend fun load(m: Market): List<IndexQuote> = coroutineScope {
        forMarket(m).map { (t, n) ->
            async {
                try {
                    val (q, cs) = YahooStocks.chart(t, Interval.M5, null, null, range = "1d")
                    IndexQuote(t, n, q, cs)
                } catch (_: Exception) {
                    null
                }
            }
        }.mapNotNull { it.await() }
    }
}

/**
 * CNN's Fear & Greed Index for the US stock market (seven market indicators, 0–100), with a year
 * of daily history. The crypto index comes from alternative.me instead.
 */
object StockFearGreed {
    @Volatile private var cached: Pair<Long, List<FearGreed>>? = null

    suspend fun history(): List<FearGreed> {
        cached?.takeIf { System.currentTimeMillis() - it.first < 10 * 60_000L }?.let { return it.second }
        val body = Http.get(
            "https://production.dataviz.cnn.io/index/fearandgreed/graphdata",
            Http.BROWSER_HEADERS + mapOf("Referer" to "https://edition.cnn.com/", "Origin" to "https://edition.cnn.com"),
        )
        val list = parse(body)
        cached = System.currentTimeMillis() to list
        return list
    }

    private fun label(rating: String): String = when (rating.lowercase()) {
        "extreme fear" -> tr("Extreme fear", "Aşırı korku")
        "fear" -> tr("Fear", "Korku")
        "neutral" -> tr("Neutral", "Nötr")
        "greed" -> tr("Greed", "Açgözlülük")
        "extreme greed" -> tr("Extreme greed", "Aşırı açgözlülük")
        else -> rating
    }

    fun parse(body: String): List<FearGreed> {
        val o = JSONObject(body)
        val hist = o.optJSONObject("fear_and_greed_historical")?.optJSONArray("data")
        val out = ArrayList<FearGreed>()
        if (hist != null) for (i in 0 until hist.length()) {
            val p = hist.getJSONObject(i)
            out += FearGreed(Math.round(p.getDouble("y")).toInt(), label(p.optString("rating")), p.getDouble("x").toLong())
        }
        val now = o.optJSONObject("fear_and_greed")
        if (now != null) {
            val t = runCatching { java.time.OffsetDateTime.parse(now.getString("timestamp")).toInstant().toEpochMilli() }.getOrDefault(System.currentTimeMillis())
            val cur = FearGreed(Math.round(now.getDouble("score")).toInt(), label(now.optString("rating")), t)
            if (out.isEmpty() || out.last().t < t) out += cur else out[out.size - 1] = cur
        }
        // A daily series: keep one point per day for the last 60 days.
        return out.groupBy { it.t / 86_400_000L }.values.map { it.last() }.sortedBy { it.t }.takeLast(60)
    }
}
