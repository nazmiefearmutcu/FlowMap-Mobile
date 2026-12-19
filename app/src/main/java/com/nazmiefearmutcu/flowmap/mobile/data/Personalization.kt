package com.nazmiefearmutcu.flowmap.mobile.data

import android.content.SharedPreferences
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

enum class Topic(private val en: String, private val turkish: String, private val pattern: Regex) {
    AI("AI & chips", "Yapay zekâ ve çipler", Regex("artificial intelligence|semiconductor|machine learning|robotics|yapay zeka|nvidia|palantir|broadcom|aselsan|reeder|mia teknoloji|ard grup|kafein yazilim|hitit bilgisayar|asml|advanced micro devices|super micro computer")),
    TECH("Technology", "Teknoloji", Regex("tech|teknoloji|software|computer|yazilim|bilisim|electronic")),
    FINANCE("Finance", "Finans", Regex("financ|bank|insurance|sigorta|investment|leasing")),
    ENERGY("Energy", "Enerji", Regex("energy|enerji|oil|gas|electric|power|utilities")),
    HEALTH("Healthcare", "Sağlık", Regex("health|pharma|medical|biotech|hospitals|ilac|saglik")),
    INDUSTRY("Industrials", "Sanayi", Regex("industr|manufactur|producer|machinery|metal|steel|defense|sanayi|aerospace")),
    CONSUMER("Consumer", "Tüketim", Regex("retail|consumer|food|beverage|textile|gida|automotive")),
    TRANSPORT("Transport", "Ulaştırma", Regex("transport|airline|logistics|shipping|airways")),
    PROPERTY("Real estate", "Gayrimenkul", Regex("real estate|property|gayrimenkul|reit"));

    val label get() = tr(en, turkish)
    fun matches(row: StockRow) = pattern.containsMatchIn("${row.sector} ${row.industry} ${row.name}".lowercase())
}

enum class CryptoFocus(private val en: String, private val turkish: String) {
    BROAD("Broad market", "Genel piyasa"), VOLUME("High volume", "Yüksek hacim"), MOVES("Big moves", "Sert hareketler");
    val label get() = tr(en, turkish)
}

data class Interests(
    val markets: List<Market> = emptyList(),
    val topics: Set<Topic> = emptySet(),
    val crypto: CryptoFocus = CryptoFocus.BROAD,
    val history: Boolean = true,
) {
    fun includes(m: Market) = m in markets || (m.us && Market.US in markets)
    fun matches(r: StockRow) = topics.isEmpty() || topics.any { it.matches(r) }
}

/** Last 100 explicit asset opens, in recency order. No inferred trades or portfolio. */
class Personalization(private val prefs: SharedPreferences, private val log: java.io.File) {
    private fun names(key: String) = prefs.getString(key, "").orEmpty().split('|').filter(String::isNotBlank)
    private val _interests = MutableStateFlow(Interests(
        names("interests.markets").mapNotNull { n -> Market.entries.find { it.name == n } },
        Topic.entries.filter { it.name in names("interests.topics") }.toSet(),
        CryptoFocus.entries.find { it.name == prefs.getString("interests.crypto", "") } ?: CryptoFocus.BROAD,
        prefs.getBoolean("interests.history", true)
    ))
    val interests = _interests.asStateFlow()
    private val _recent = MutableStateFlow(runCatching { log.readLines().take(100) }.getOrDefault(emptyList()))
    val recent = _recent.asStateFlow()

    fun save(i: Interests) {
        require(i.markets.isNotEmpty())
        prefs.edit().putString("interests.markets", i.markets.joinToString("|") { it.name })
            .putString("interests.topics", i.topics.joinToString("|") { it.name })
            .putString("interests.crypto", i.crypto.name).putBoolean("interests.history", i.history).apply()
        _interests.value = i
    }

    fun record(symbol: String) {
        if (!interests.value.history || symbol.isBlank() || '\n' in symbol || '\r' in symbol) return
        setRecent((listOf(symbol) + recent.value).take(100))
    }

    fun clear() = setRecent(emptyList())
    private fun setRecent(items: List<String>) {
        _recent.value = items
        runCatching { if (items.isEmpty()) log.delete() else log.writeText(items.joinToString("\n")) }
    }
}

/** Favourite and recently opened assets come first. Related results share an industry or a
 * similar trading-volume range. Only candidates from the displayed market are considered. */
object Discovery {
    // Exact membership matters even between exchanges in the same country.
    fun <T : Any> inMarket(symbols: List<String>, marketRows: Map<String, T>): List<T> =
        symbols.distinct().mapNotNull(marketRows::get)

    private fun affinity(recent: List<String>, watch: Set<String>): Map<String, Double> {
        val weights = watch.associateWith { 3.0 }.toMutableMap()
        recent.forEachIndexed { i, sym -> weights[sym] = (weights[sym] ?: 0.0) + 4.0 / (1 + i * 0.25) }
        return weights
    }

    fun stocks(rows: List<StockRow>, interests: Interests, recent: List<String>, watch: Set<String>): List<StockRow> {
        val weights = affinity(recent, watch)
        val industries = mutableMapOf<String, Double>()
        val sectors = mutableMapOf<String, Double>()
        rows.forEach { r ->
            val w = weights[r.symbol] ?: return@forEach
            if (r.industry.isNotBlank()) industries[r.industry] = (industries[r.industry] ?: 0.0) + w
            if (r.sector.isNotBlank()) sectors[r.sector] = (sectors[r.sector] ?: 0.0) + w
        }
        return rows.map { r ->
            val score = (weights[r.symbol] ?: 0.0) * 8 +
                (if (interests.topics.isNotEmpty() && interests.matches(r)) 18.0 else 0.0) +
                (industries[r.industry] ?: 0.0) * 2 + (sectors[r.sector] ?: 0.0)
            r to score
        }.sortedWith(compareByDescending<Pair<StockRow, Double>> { it.second }
            .thenByDescending { it.first.dollarVolume.takeIf(Double::isFinite) ?: 0.0 }).map { it.first }
    }

    fun crypto(rows: List<Ticker>, focus: CryptoFocus, recent: List<String>, watch: Set<String>): List<Ticker> {
        val weights = affinity(recent, watch)
        val ordered = rows.sortedByDescending { it.quoteVolume }
        val anchors = ordered.mapIndexedNotNull { i, t -> weights[t.symbol]?.let { i to it } }
        return ordered.mapIndexed { i, t ->
            val similar = anchors.sumOf { (rank, w) -> w / (1 + abs(i - rank) / 8.0) }
            val bias = when (focus) {
                CryptoFocus.MOVES -> abs(t.changePct).takeIf(Double::isFinite)?.coerceAtMost(50.0) ?: 0.0
                CryptoFocus.VOLUME -> 20.0 / (1 + i / 12.0)
                CryptoFocus.BROAD -> 3.0 / (1 + i / 30.0) + (abs(t.changePct).takeIf(Double::isFinite) ?: 0.0).coerceAtMost(10.0) / 10
            }
            t to ((weights[t.symbol] ?: 0.0) * 16 + similar + bias)
        }.sortedByDescending { it.second }.map { it.first }
    }
}
