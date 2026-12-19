package com.nazmiefearmutcu.flowmap.mobile.data.stocks

import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.HttpError
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.TimeZone
import kotlin.math.min

/** Prefix that marks a US-listed stock in a symbol string ("US:SNDK"), as opposed to a perpetual ("SNDKUSDT"). */
const val STOCK_PREFIX = "US:"

fun isStock(symbol: String) = symbol.startsWith(STOCK_PREFIX)
fun stockTicker(symbol: String) = symbol.removePrefix(STOCK_PREFIX)

/** A security from the official Nasdaq Trader symbol directory. */
data class StockListing(val ticker: String, val name: String, val exchange: String, val etf: Boolean) {
    val symbol: String get() = STOCK_PREFIX + ticker
}

/**
 * Every security listed on Nasdaq, NYSE, NYSE American, NYSE Arca, Cboe BZX and IEX, from Nasdaq
 * Trader's public symbol directory. Kept on the phone for seven days; a stale copy is used when the
 * download fails.
 */
object StockDirectory {
    private const val NASDAQ = "https://www.nasdaqtrader.com/dynamic/symdir/nasdaqlisted.txt"
    private const val OTHER = "https://www.nasdaqtrader.com/dynamic/symdir/otherlisted.txt"
    private const val TTL = 7 * 86_400_000L
    private val lock = Mutex()
    @Volatile private var memory: List<StockListing>? = null

    private val otherExchanges = mapOf("N" to "NYSE", "A" to "NYSE American", "P" to "NYSE Arca", "Z" to "Cboe BZX", "V" to "IEX")
    private val nasdaqTiers = mapOf("Q" to "Nasdaq GS", "G" to "Nasdaq GM", "S" to "Nasdaq CM")

    /** Parses nasdaqlisted.txt (pipe-separated; the last line is the file creation time). */
    fun parseNasdaq(text: String): List<StockListing> = text.lineSequence().drop(1).mapNotNull { line ->
        val f = line.split('|')
        if (f.size < 8 || f[3] == "Y" || line.startsWith("File Creation")) return@mapNotNull null
        StockListing(f[0], cleanName(f[1]), nasdaqTiers[f[2]] ?: "Nasdaq", f[6] == "Y")
    }.toList()

    /** Parses otherlisted.txt. */
    fun parseOther(text: String): List<StockListing> = text.lineSequence().drop(1).mapNotNull { line ->
        val f = line.split('|')
        if (f.size < 8 || f[6] == "Y" || line.startsWith("File Creation")) return@mapNotNull null
        StockListing(f[0], cleanName(f[1]), otherExchanges[f[2]] ?: f[2], f[4] == "Y")
    }.toList()

    /** "Sandisk Corporation - Common Stock When-Issued" → "Sandisk Corporation". */
    fun cleanName(raw: String): String {
        val cut = listOf(" - ", " Common Stock", " Class A", " Ordinary Shares", " American Depositary").map { raw.indexOf(it) }.filter { it > 0 }.minOrNull()
        return (if (cut != null) raw.substring(0, cut) else raw).trim()
    }

    private fun cacheFile(): File? = runCatching { File(AppGraph.app.filesDir, "us_stocks_v1.txt") }.getOrNull()

    suspend fun all(): List<StockListing> = lock.withLock {
        memory?.let { return it }
        val file = cacheFile()
        val fresh = file?.takeIf { it.exists() && System.currentTimeMillis() - it.lastModified() < TTL }
        val list = if (fresh != null) decode(withContext(Dispatchers.IO) { fresh.readText() }) else try {
            coroutineScope {
                val a = async { Http.get(NASDAQ) }
                val b = async { Http.get(OTHER) }
                val l = parseNasdaq(a.await()) + parseOther(b.await())
                file?.let { f -> withContext(Dispatchers.IO) { f.writeText(encode(l)) } }
                l
            }
        } catch (e: Exception) {
            file?.takeIf { it.exists() }?.let { decode(withContext(Dispatchers.IO) { it.readText() }) } ?: throw e
        }
        memory = list
        list
    }

    private fun encode(l: List<StockListing>) = l.joinToString("\n") { "${it.ticker}|${it.name}|${it.exchange}|${if (it.etf) 1 else 0}" }
    private fun decode(s: String) = s.lineSequence().mapNotNull { line ->
        val f = line.split('|')
        if (f.size < 4) null else StockListing(f[0], f[1], f[2], f[3] == "1")
    }.toList()

    /**
     * Ranks listings for a query: exact ticker first, then ticker prefix, then a name starting with
     * the query, then a name containing it; stocks before ETFs, shorter tickers first.
     */
    fun search(all: List<StockListing>, query: String, limit: Int = 8): List<StockListing> {
        val q = query.trim().uppercase()
        if (q.isEmpty()) return emptyList()
        fun rank(s: StockListing): Int {
            val name = s.name.uppercase()
            return when {
                s.ticker == q -> 0
                s.ticker.startsWith(q) -> 1
                name.startsWith(q) -> 2
                name.split(' ', '-', ',', '.').any { it.startsWith(q) } -> 3
                q.length >= 3 && name.contains(q) -> 4
                else -> 99
            }
        }
        return all.asSequence().map { it to rank(it) }.filter { it.second < 99 }
            .sortedWith(compareBy<Pair<StockListing, Int>> { it.second }.thenBy { it.first.etf }.thenBy { it.first.ticker.length }.thenBy { it.first.ticker })
            .take(limit).map { it.first }.toList()
    }
}

enum class MarketState(private val labelEn: String) { PRE("Pre-market"), OPEN("Open"), POST("After hours"), CLOSED("Closed");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { PRE -> "Seans öncesi"; OPEN -> "Açık"; POST -> "Seans sonrası"; CLOSED -> "Kapalı" })
}

/** Latest price and day statistics of a stock. */
data class StockQuote(
    val ticker: String,
    val name: String,
    val exchange: String,
    val currency: String,
    val price: Double,
    val previousClose: Double,
    val changePct: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val volume: Double,
    val high52: Double,
    val low52: Double,
    val marketTime: Long,
    val state: MarketState,
    /** End of today's regular session (epoch ms), or 0. */
    val regularEnd: Long,
    /** Latest pre-market or after-hours price, NaN when the last trade was in the regular session. */
    val extPrice: Double = Double.NaN,
    val extTime: Long = 0L,
    /** [MarketState.PRE] or [MarketState.POST] for [extPrice]. */
    val extState: MarketState? = null,
    /** End of the session window the market is in now (pre, regular or after hours), or 0. */
    val sessionEnd: Long = 0L,
) {
    val change: Double get() = price - previousClose
    val hasExt: Boolean get() = extState != null && !extPrice.isNaN()
    /** Extended-hours move against the regular-session close. */
    val extChange: Double get() = extPrice - price
    val extChangePct: Double get() = if (price > 0) (extPrice / price - 1) * 100 else Double.NaN
    /** The newest traded price, including pre-market and after hours. */
    val latest: Double get() = if (hasExt && extTime > marketTime) extPrice else price
}

/** New York wall-clock helpers for the US stock session. */
object UsClock {
    val ny: TimeZone = TimeZone.getTimeZone("America/New_York")
    private const val DAY = 86_400_000L
    fun localDay(t: Long): Long = Math.floorDiv(t + ny.getOffset(t), DAY)
    fun minuteOfDay(t: Long): Int = (Math.floorMod(t + ny.getOffset(t), DAY) / 60_000L).toInt()
    /** Regular close in minutes after midnight: 16:00, or 13:00 on early-close days. */
    fun regularEnd(day: Long): Int = if (UsMarketCalendar.isEarlyClose(day)) 780 else 960
    /** End of after-hours data in minutes (Yahoo serves until 19:00, or 17:00 after an early close). */
    fun postEnd(day: Long): Int = if (UsMarketCalendar.isEarlyClose(day)) 1020 else 1140
    const val PRE_START = 240
    const val OPEN = 570
}

/** Candles and quotes of US stocks from Yahoo Finance's public chart endpoint (keyless). */
object YahooStocks {
    private const val BASE = "https://query1.finance.yahoo.com/v8/finance/chart/"

    /** Yahoo's interval code, or null when the stock chart does not offer it. */
    fun code(i: Interval): String? = when (i) {
        Interval.M1 -> "1m"; Interval.M5 -> "5m"; Interval.M15 -> "15m"; Interval.M30 -> "30m"; Interval.H1 -> "60m"
        Interval.D1 -> "1d"; Interval.W1 -> "1wk"; Interval.MN1 -> "1mo"
        else -> null
    }

    val intervals = listOf(Interval.M1, Interval.M5, Interval.M15, Interval.M30, Interval.H1, Interval.D1, Interval.W1, Interval.MN1)

    /** The closest interval a stock chart offers (4h → 1h, 3d → 1d …). */
    fun nearest(i: Interval): Interval = if (code(i) != null) i else when {
        i.ms < Interval.M5.ms -> Interval.M5
        i.ms < Interval.D1.ms -> Interval.H1
        i.ms < Interval.W1.ms -> Interval.D1
        else -> Interval.W1
    }

    /** How far back Yahoo serves each intraday interval (1m: 30 days, at most 8 per request). */
    fun maxHistoryMs(i: Interval): Long = when (i) {
        Interval.M1 -> 29 * 86_400_000L
        Interval.M5, Interval.M15, Interval.M30 -> 59 * 86_400_000L
        Interval.H1 -> 729 * 86_400_000L
        else -> Long.MAX_VALUE
    }

    fun maxSpanPerRequestMs(i: Interval): Long = when (i) {
        Interval.M1 -> 7 * 86_400_000L
        Interval.M5, Interval.M15, Interval.M30 -> 59 * 86_400_000L
        Interval.H1 -> 729 * 86_400_000L
        else -> Long.MAX_VALUE
    }

    internal fun yahooTicker(t: String) = if (!Market.forTicker(t).us) t else t.replace('.', '-').replace("$", "-P")

    /** [prePost] adds pre-market (04:00–09:30) and after-hours bars to intraday intervals. */
    suspend fun chart(ticker: String, i: Interval, fromMs: Long?, toMs: Long?, range: String? = null, prePost: Boolean = false): Pair<StockQuote, List<Candle>> {
        val c = code(i) ?: throw IllegalArgumentException(com.nazmiefearmutcu.flowmap.mobile.core.tr("Interval ${i.label} not available for stocks", "${i.label} aralığı hisseler için yok"))
        val t = URLEncoder.encode(yahooTicker(ticker), "UTF-8")
        val span = if (range != null) "range=$range" else "period1=${(fromMs ?: 0) / 1000}&period2=${(toMs ?: System.currentTimeMillis()) / 1000}"
        val useExtended = prePost && Market.forTicker(ticker).us && i.ms < Interval.D1.ms
        val body = try {
            Http.get("$BASE$t?interval=$c&$span&includePrePost=${useExtended}&events=")
        } catch (e: HttpError) {
            // Yahoo answers 4xx with a JSON description (unknown symbol, range not available).
            val msg = runCatching { JSONObject(e.message?.substringAfter(": ") ?: "").getJSONObject("chart").getJSONObject("error").getString("description") }.getOrNull()
            throw HttpError(e.code, e.url, msg ?: com.nazmiefearmutcu.flowmap.mobile.core.tr("Stock data unavailable", "Hisse verisi alınamadı"))
        }
        return parse(body, ticker, intervalMs = i.ms, prePost = useExtended)
    }

    /**
     * Parses a chart response. Yahoo appends a zero-volume point at the closing time inside the last
     * intraday bar; with [intervalMs] set, such points are dropped so they do not show as extra bars.
     */
    fun parse(body: String, ticker: String, now: Long = System.currentTimeMillis(), intervalMs: Long = 0L, prePost: Boolean = false): Pair<StockQuote, List<Candle>> {
        val root = JSONObject(body).getJSONObject("chart")
        val res = root.optJSONArray("result")?.optJSONObject(0)
            ?: throw HttpError(404, ticker, root.optJSONObject("error")?.optString("description") ?: com.nazmiefearmutcu.flowmap.mobile.core.tr("No data for $ticker", "$ticker için veri yok"))
        val m = res.getJSONObject("meta")
        val ts = res.optJSONArray("timestamp")
        val q = res.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
        val out = ArrayList<Candle>()
        // Yahoo adds a zero-volume point at the closing time; it is not a bar.
        val closeAt = m.optLong("regularMarketTime", Long.MAX_VALUE / 2000) * 1000
        if (ts != null && q != null) {
            val o = q.optJSONArray("open"); val h = q.optJSONArray("high"); val l = q.optJSONArray("low")
            val cl = q.optJSONArray("close"); val v = q.optJSONArray("volume")
            for (k in 0 until ts.length()) {
                val c = cl?.optDouble(k, Double.NaN) ?: Double.NaN
                if (c.isNaN()) continue
                val vol = v?.optDouble(k, 0.0)?.takeIf { !it.isNaN() } ?: 0.0
                val t = ts.getLong(k) * 1000
                val prev = out.lastOrNull()
                // Extended-hours bars carry no volume, so only the point inside the previous bar is dropped then.
                if (intervalMs in 1 until 86_400_000L && vol == 0.0 && prev != null && (t < prev.t + intervalMs || (!prePost && t >= closeAt))) continue
                out += Candle(
                    t = ts.getLong(k) * 1000, o = o?.optDouble(k, c)?.takeIf { !it.isNaN() } ?: c, h = h?.optDouble(k, c)?.takeIf { !it.isNaN() } ?: c,
                    l = l?.optDouble(k, c)?.takeIf { !it.isNaN() } ?: c, c = c, volume = vol, quoteVolume = vol * c,
                )
            }
        }
        val price = m.optDouble("regularMarketPrice", out.lastOrNull()?.c ?: Double.NaN)
        // chartPreviousClose is the baseline of the requested range, not yesterday's close.
        val pct = m.optDouble("regularMarketChangePercent", Double.NaN)
        val prev = m.optDouble("previousClose", Double.NaN).takeIf { it > 0.0 }
            ?: when {
                intervalMs == Interval.D1.ms && out.size >= 2 -> out[out.lastIndex - 1].c
                pct.isFinite() && pct > -100 -> price / (1 + pct / 100)
                m.optString("range") == "1d" -> m.optDouble("chartPreviousClose", Double.NaN)
                else -> Double.NaN
            }
        val chg = pct.takeIf { it.isFinite() } ?: if (prev > 0) (price / prev - 1) * 100 else Double.NaN
        val period = m.optJSONObject("currentTradingPeriod")
        fun window(name: String): Pair<Long, Long>? = period?.optJSONObject(name)?.let { it.optLong("start") * 1000 to it.optLong("end") * 1000 }
        val pre = window("pre")
        val reg = window("regular")
        val post = window("post")
        val state = when {
            reg != null && now in reg.first until reg.second -> MarketState.OPEN
            pre != null && now in pre.first until pre.second -> MarketState.PRE
            post != null && now in post.first until post.second -> MarketState.POST
            else -> MarketState.CLOSED
        }
        val quote = StockQuote(
            ticker = ticker,
            name = m.optString("longName").ifBlank { m.optString("shortName").ifBlank { ticker } },
            exchange = m.optString("fullExchangeName").ifBlank { m.optString("exchangeName") },
            currency = m.optString("currency", "USD"),
            price = price, previousClose = prev, changePct = chg,
            dayHigh = m.optDouble("regularMarketDayHigh", Double.NaN), dayLow = m.optDouble("regularMarketDayLow", Double.NaN),
            volume = m.optDouble("regularMarketVolume", Double.NaN),
            high52 = m.optDouble("fiftyTwoWeekHigh", Double.NaN), low52 = m.optDouble("fiftyTwoWeekLow", Double.NaN),
            marketTime = m.optLong("regularMarketTime") * 1000, state = state, regularEnd = reg?.second ?: 0L,
            sessionEnd = when (state) { MarketState.PRE -> pre?.second; MarketState.OPEN -> reg?.second; MarketState.POST -> post?.second; else -> null } ?: 0L,
        )
        // With extended hours, the last bar outside 09:30–close is the pre-market or after-hours price.
        val last = out.lastOrNull()
        if (prePost && last != null && last.t > quote.marketTime - intervalMs) {
            val minute = UsClock.minuteOfDay(last.t)
            val ext = when {
                minute < UsClock.OPEN -> MarketState.PRE
                minute >= UsClock.regularEnd(UsClock.localDay(last.t)) -> MarketState.POST
                else -> null
            }
            if (ext != null) return quote.copy(extPrice = last.c, extTime = last.t, extState = ext) to out
        }
        return quote to out
    }
}

/**
 * NYSE/Nasdaq full-day holidays and 13:00 early closes as epoch days (New York dates), computed from
 * the exchanges' rules for 1990–2100 plus the unscheduled closures since 2001.
 */
object UsMarketCalendar {
    val holidays: LongArray
    val earlyCloses: LongArray

    /** Closures outside the yearly rules (national mourning, 9/11, Hurricane Sandy). */
    private val special = listOf(
        "2001-09-11", "2001-09-12", "2001-09-13", "2001-09-14", "2004-06-11", "2007-01-02", "2012-10-29", "2012-10-30",
        "2018-12-05", "2025-01-09",
    ).map { java.time.LocalDate.parse(it).toEpochDay() }

    init {
        val h = java.util.TreeSet<Long>(special)
        val e = java.util.TreeSet<Long>()
        for (y in 1990..2100) {
            val days = rules(y)
            h.addAll(days.first)
            e.addAll(days.second)
        }
        e.removeAll(h)
        holidays = h.toLongArray()
        earlyCloses = e.toLongArray()
    }

    /** One year's holidays and early closes. */
    fun rules(y: Int): Pair<List<Long>, List<Long>> {
        fun d(m: Int, day: Int) = java.time.LocalDate.of(y, m, day)
        fun nth(m: Int, dow: java.time.DayOfWeek, n: Int) = d(m, 1).with(java.time.temporal.TemporalAdjusters.dayOfWeekInMonth(n, dow))
        fun last(m: Int, dow: java.time.DayOfWeek) = d(m, 1).with(java.time.temporal.TemporalAdjusters.lastInMonth(dow))
        // A Saturday holiday moves to Friday, a Sunday one to Monday (New Year's Day on a Saturday is not moved).
        fun observed(x: java.time.LocalDate, saturdayToFriday: Boolean = true): java.time.LocalDate? = when (x.dayOfWeek) {
            java.time.DayOfWeek.SATURDAY -> if (saturdayToFriday) x.minusDays(1) else null
            java.time.DayOfWeek.SUNDAY -> x.plusDays(1)
            else -> x
        }
        val mon = java.time.DayOfWeek.MONDAY
        val hol = listOfNotNull(
            observed(d(1, 1), saturdayToFriday = false),
            if (y >= 1998) nth(1, mon, 3) else null,
            nth(2, mon, 3),
            easter(y).minusDays(2),
            last(5, mon),
            if (y >= 2022) observed(d(6, 19)) else null,
            observed(d(7, 4)),
            nth(9, mon, 1),
            nth(11, java.time.DayOfWeek.THURSDAY, 4),
            observed(d(12, 25)),
        )
        fun weekday(x: java.time.LocalDate) = x.dayOfWeek != java.time.DayOfWeek.SATURDAY && x.dayOfWeek != java.time.DayOfWeek.SUNDAY
        val early = listOfNotNull(
            d(7, 3).takeIf { weekday(it) && it.dayOfWeek != java.time.DayOfWeek.FRIDAY },
            nth(11, java.time.DayOfWeek.THURSDAY, 4).plusDays(1),
            d(12, 24).takeIf { weekday(it) },
        ).filter { it !in hol }
        return hol.map { it.toEpochDay() } to early.map { it.toEpochDay() }
    }

    /** Gregorian Easter Sunday (anonymous algorithm). */
    fun easter(y: Int): java.time.LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = ((h + l - 7 * m + 114) % 31) + 1
        return java.time.LocalDate.of(y, month, day)
    }

    /** How many entries of the sorted [days] are before [day]. */
    fun countBefore(days: LongArray, day: Long): Int {
        var lo = 0
        var hi = days.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (days[mid] < day) lo = mid + 1 else hi = mid }
        return lo
    }

    fun isHoliday(day: Long) = java.util.Arrays.binarySearch(holidays, day) >= 0
    fun isEarlyClose(day: Long) = java.util.Arrays.binarySearch(earlyCloses, day) >= 0
}

/**
 * Maps stock bar times to a continuous "trading time" axis so the chart has no empty nights,
 * weekends or holidays. Intraday bars keep the 09:30–16:00 New York session (09:30–13:00 on
 * early-close days); with [extended], also pre-market from 04:00 and after hours until 19:00 (17:00
 * after an early close). Daily bars keep trading days only. Each part of the day starts a new bar
 * grid, as Yahoo's bars do (hourly bars: 04:00 … 09:00, 09:30 … 15:30, 16:00 …). The mapping depends
 * only on the time itself, so drawings stay where they were put.
 */
class UsSessionTime(private val intervalMs: Long, private val extended: Boolean = false) {
    private val ny: TimeZone = UsClock.ny
    private val day = 86_400_000L
    private val intraday = intervalMs < day
    private fun roundUp(len: Long) = ((len + intervalMs - 1) / intervalMs) * intervalMs

    /** The day's session parts in minutes after midnight. */
    private fun segments(early: Boolean): List<Pair<Int, Int>> {
        val close = if (early) 780 else 960
        return if (!extended) listOf(UsClock.OPEN to close)
        else listOf(UsClock.PRE_START to UsClock.OPEN, UsClock.OPEN to close, close to (if (early) 1020 else 1140))
    }

    private fun segLen(s: Pair<Int, Int>): Long = roundUp((s.second - s.first) * 60_000L)
    private val fullMs: Long = if (intraday) segments(false).sumOf { segLen(it) } else day
    private val halfMs: Long = if (intraday) segments(true).sumOf { segLen(it) } else day

    /** Weekday number counted from Monday 1970-01-05 (epoch day 4); a weekend day maps to the next Monday. */
    private fun weekdayIndex(epochDay: Long): Long {
        val d = epochDay - 4
        return Math.floorDiv(d, 7L) * 5 + min(Math.floorMod(d, 7L), 5L)
    }

    private fun epochDayOf(index: Long): Long = 4 + Math.floorDiv(index, 5L) * 7 + Math.floorMod(index, 5L)

    private fun isTrading(d: Long) = Math.floorMod(d - 4, 7L) < 5 && !UsMarketCalendar.isHoliday(d)

    /** Trading days before [d]. */
    private fun tradingIndex(d: Long): Long = weekdayIndex(d) - UsMarketCalendar.countBefore(UsMarketCalendar.holidays, d)

    private fun dayStart(d: Long): Long =
        tradingIndex(d) * fullMs - UsMarketCalendar.countBefore(UsMarketCalendar.earlyCloses, d) * (fullMs - halfMs)

    /** Whether [t] falls in a session part this axis shows (bars outside it are not drawn). */
    fun inSession(t: Long): Boolean {
        if (!intraday) return true
        val d = UsClock.localDay(t)
        val m = UsClock.minuteOfDay(t)
        return isTrading(d) && segments(UsMarketCalendar.isEarlyClose(d)).any { m >= it.first && m < it.second }
    }

    /** Whether [t] is pre-market or after hours. */
    fun isExtended(t: Long): Boolean {
        if (!intraday || !extended) return false
        val m = UsClock.minuteOfDay(t)
        return m < UsClock.OPEN || m >= UsClock.regularEnd(UsClock.localDay(t))
    }

    fun toAxis(t: Long): Long {
        val local = t + ny.getOffset(t)
        val d = Math.floorDiv(local, day)
        if (!intraday) return tradingIndex(d) * day
        val ms = Math.floorMod(local, day)
        var acc = 0L
        val segs = segments(UsMarketCalendar.isEarlyClose(d))
        for (s in segs) {
            val a = s.first * 60_000L
            val len = segLen(s)
            if (ms < a) return dayStart(d) + acc
            if (ms < s.second * 60_000L) return dayStart(d) + acc + min(ms - a, len - 1)
            acc += len
        }
        return dayStart(d) + acc - 1
    }

    private fun nextTrading(d: Long): Long { var n = d + 1; while (!isTrading(n)) n++; return n }
    private fun prevTrading(d: Long): Long { var n = d - 1; while (!isTrading(n)) n--; return n }

    fun toReal(x: Long): Long {
        if (!intraday) {
            val idx = Math.floorDiv(x, day)
            var d = epochDayOf(idx)
            while (!isTrading(d)) d++
            while (tradingIndex(nextTrading(d)) <= idx) d = nextTrading(d)
            while (tradingIndex(d) > idx) d = prevTrading(d)
            return d * day + 14 * 3_600_000L + 30 * 60_000L
        }
        var d = epochDayOf(Math.floorDiv(x, fullMs))
        while (!isTrading(d)) d++
        while (dayStart(nextTrading(d)) <= x) d = nextTrading(d)
        while (dayStart(d) > x) d = prevTrading(d)
        var off = x - dayStart(d)
        var minuteMs = 0L
        for (s in segments(UsMarketCalendar.isEarlyClose(d))) {
            val len = segLen(s)
            if (off < len) { minuteMs = s.first * 60_000L + off; break }
            off -= len
            minuteMs = s.second * 60_000L
        }
        val local = d * day + minuteMs
        return local - ny.getOffset(local - ny.rawOffset)
    }
}
