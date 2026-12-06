package com.nazmiefearmutcu.flowmap.mobile.data.pro

import android.content.SharedPreferences
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ChartType(private val labelEn: String) {
    CANDLES("Candles"),
    HOLLOW("Hollow candles"),
    HEIKIN_ASHI("Heikin Ashi"),
    BARS("OHLC bars"),
    LINE("Line"),
    LINE_MARKERS("Line with markers"),
    STEP("Step line"),
    AREA("Area"),
    BASELINE("Baseline"),
    COLUMNS("Columns"),
    HIGH_LOW("High-low");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { CANDLES -> "Mumlar"; HOLLOW -> "İçi boş mumlar"; HEIKIN_ASHI -> "Heikin Ashi"; BARS -> "OHLC çubukları"; LINE -> "Çizgi"; LINE_MARKERS -> "İşaretli çizgi"; STEP -> "Basamak çizgi"; AREA -> "Alan"; BASELINE -> "Taban çizgisi"; COLUMNS -> "Sütunlar"; HIGH_LOW -> "Yüksek-düşük" })
}

enum class PriceScale(private val labelEn: String, private val detailEn: String) {
    LINEAR("Linear", "Equal price steps"),
    LOG("Logarithmic", "Equal percentage steps"),
    PERCENT("Percent", "Change from the first visible close"),
    INDEXED("Indexed to 100", "First visible close = 100");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { LINEAR -> "Doğrusal"; LOG -> "Logaritmik"; PERCENT -> "Yüzde"; INDEXED -> "100'e endeksli" })
    val detail: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(detailEn, when (this) { LINEAR -> "Eşit fiyat adımları"; LOG -> "Eşit yüzde adımları"; PERCENT -> "İlk görünen kapanışa göre değişim"; INDEXED -> "İlk görünen kapanış = 100" })
}

enum class GridMode(private val labelEn: String) { BOTH("Both"), HORIZONTAL("Horizontal"), VERTICAL("Vertical"), NONE("None");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { BOTH -> "İkisi"; HORIZONTAL -> "Yatay"; VERTICAL -> "Dikey"; NONE -> "Yok" })
}

/** One indicator on the chart with its parameters. */
data class IndicatorConfig(val id: String, val params: List<Double>, val hidden: Boolean = false)

/** Everything the technical chart remembers between launches. */
data class ProSettings(
    val chartType: ChartType = ChartType.CANDLES,
    val interval: Interval = Interval.M15,
    val favorites: List<Interval> = listOf(Interval.M15, Interval.H1, Interval.H4, Interval.D1),
    val overlays: List<IndicatorConfig> = listOf(IndicatorConfig("MA", listOf(7.0, 25.0, 99.0, 0.0, 0.0))),
    val panes: List<IndicatorConfig> = listOf(IndicatorConfig("VOL", listOf(5.0, 10.0))),
    val scale: PriceScale = PriceScale.LINEAR,
    val invert: Boolean = false,
    val lastPriceLine: Boolean = true,
    val countdown: Boolean = true,
    val highLow: Boolean = true,
    val bidAsk: Boolean = false,
    val markLine: Boolean = false,
    val grid: GridMode = GridMode.BOTH,
    val watermark: Boolean = true,
    val legend: Boolean = true,
    val magnet: Boolean = true,
    val dataBar: Boolean = true,
    val alertLines: Boolean = true,
    val compare: List<String> = emptyList(),
    /** Stocks: show pre-market and after-hours bars. */
    val extendedHours: Boolean = true,
    /** Stocks: shade extended hours and draw a line where each session starts and ends. */
    val sessionBands: Boolean = true,
    /** Chart colours (ARGB); 0 follows the theme. */
    val bgColor: Int = 0,
    val gridColor: Int = 0,
    val crossColor: Int = 0,
    val lineColor: Int = 0,
) {
    fun toJson(): String = JSONObject().apply {
        put("type", chartType.name); put("iv", interval.name)
        put("fav", JSONArray(favorites.map { it.name }))
        put("ov", cfgs(overlays)); put("pn", cfgs(panes))
        put("scale", scale.name); put("inv", invert); put("lpl", lastPriceLine); put("cd", countdown); put("hl", highLow)
        put("ba", bidAsk); put("mk", markLine); put("grid", grid.name); put("wm", watermark); put("lg", legend); put("mag", magnet)
        put("db", dataBar); put("al", alertLines); put("cmp", JSONArray(compare)); put("ext", extendedHours)
        put("sb", sessionBands); put("bgc", bgColor); put("grc", gridColor); put("chc", crossColor); put("lnc", lineColor)
    }.toString()

    companion object {
        private fun cfgs(l: List<IndicatorConfig>) = JSONArray(l.map { c -> JSONObject().put("id", c.id).put("p", JSONArray(c.params)).put("h", c.hidden) })
        private fun readCfgs(a: JSONArray?): List<IndicatorConfig>? = a?.let { arr ->
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val p = o.getJSONArray("p")
                IndicatorConfig(o.getString("id"), List(p.length()) { p.getDouble(it) }, o.optBoolean("h"))
            }
        }
        private inline fun <reified E : Enum<E>> enumOr(name: String?, d: E): E = enumValues<E>().firstOrNull { it.name == name } ?: d

        fun fromJson(s: String?): ProSettings {
            val d = ProSettings()
            if (s.isNullOrBlank()) return d
            return try {
                val o = JSONObject(s)
                val fav = o.optJSONArray("fav")?.let { a -> List(a.length()) { a.getString(it) }.mapNotNull { n -> Interval.entries.firstOrNull { it.name == n } } }
                ProSettings(
                    chartType = enumOr(o.optString("type"), d.chartType),
                    interval = enumOr(o.optString("iv"), d.interval),
                    favorites = fav?.takeIf { it.isNotEmpty() } ?: d.favorites,
                    overlays = readCfgs(o.optJSONArray("ov")) ?: d.overlays,
                    panes = readCfgs(o.optJSONArray("pn")) ?: d.panes,
                    scale = enumOr(o.optString("scale"), d.scale),
                    invert = o.optBoolean("inv", d.invert),
                    lastPriceLine = o.optBoolean("lpl", d.lastPriceLine),
                    countdown = o.optBoolean("cd", d.countdown),
                    highLow = o.optBoolean("hl", d.highLow),
                    bidAsk = o.optBoolean("ba", d.bidAsk),
                    markLine = o.optBoolean("mk", d.markLine),
                    grid = enumOr(o.optString("grid"), d.grid),
                    watermark = o.optBoolean("wm", d.watermark),
                    legend = o.optBoolean("lg", d.legend),
                    magnet = o.optBoolean("mag", d.magnet),
                    dataBar = o.optBoolean("db", d.dataBar),
                    alertLines = o.optBoolean("al", d.alertLines),
                    compare = o.optJSONArray("cmp")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
                    extendedHours = o.optBoolean("ext", d.extendedHours),
                    sessionBands = o.optBoolean("sb", d.sessionBands),
                    bgColor = o.optInt("bgc", 0), gridColor = o.optInt("grc", 0), crossColor = o.optInt("chc", 0), lineColor = o.optInt("lnc", 0),
                )
            } catch (_: Exception) {
                d
            }
        }
    }
}

/** Persists [ProSettings] as one JSON value. */
class ProPrefs(private val prefs: SharedPreferences) {
    private val _settings = MutableStateFlow(ProSettings.fromJson(prefs.getString(KEY, null)))
    val settings: StateFlow<ProSettings> = _settings.asStateFlow()

    fun update(f: (ProSettings) -> ProSettings) {
        val next = f(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        prefs.edit().putString(KEY, next.toJson()).apply()
    }

    fun reset() { _settings.value = ProSettings(); prefs.edit().remove(KEY).apply() }

    companion object { private const val KEY = "pro_v1" }
}
