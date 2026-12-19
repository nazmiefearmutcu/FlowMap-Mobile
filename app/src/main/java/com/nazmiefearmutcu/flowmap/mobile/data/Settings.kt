package com.nazmiefearmutcu.flowmap.mobile.data

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.content.Context
import android.content.SharedPreferences
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Accent
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ColorStyle
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ChartStyle(private val labelEn: String) { PIXEL("Pixel"), SMOOTH("Smooth");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { PIXEL -> "Piksel"; SMOOTH -> "Yumuşak" })
}

/** Which chart the Chart tab shows: a calm line chart, the full technical chart, FlowMap's heatmap or market depth. */
enum class ChartView(private val labelEn: String) { SIMPLE("Simple"), PRO("Pro"), HEATMAP("Heatmap"), DEPTH("Depth");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { SIMPLE -> "Basit"; PRO -> "Pro"; HEATMAP -> "Isı haritası"; DEPTH -> "Derinlik" })
}

/** Time zone for chart axes and timestamps. [offsetMin] is null for the phone's own zone. */
enum class ChartZone(private val labelEn: String, val offsetMin: Int?) {
    LOCAL("Phone time", null),
    UTC("UTC", 0),
    LONDON("UTC+1", 60),
    ISTANBUL("UTC+3 (Istanbul)", 180),
    DUBAI("UTC+4", 240),
    INDIA("UTC+5:30", 330),
    SINGAPORE("UTC+8", 480),
    TOKYO("UTC+9", 540),
    NEW_YORK("UTC−5", -300),
    LOS_ANGELES("UTC−8", -480),
    ;

    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { LOCAL -> "Telefon saati"; UTC -> "UTC"; LONDON -> "UTC+1"; ISTANBUL -> "UTC+3 (İstanbul)"; DUBAI -> "UTC+4"; INDIA -> "UTC+5:30"; SINGAPORE -> "UTC+8"; TOKYO -> "UTC+9"; NEW_YORK -> "UTC−5"; LOS_ANGELES -> "UTC−8" })


    fun timeZone(): java.util.TimeZone = offsetMin?.let { java.util.SimpleTimeZone(it * 60_000, label) } ?: java.util.TimeZone.getDefault()
}

/** User preferences, persisted in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    internal val prefs: SharedPreferences = context.getSharedPreferences("flowmap", Context.MODE_PRIVATE)

    val personal = Personalization(prefs, java.io.File(context.noBackupFilesDir, "asset-opens"))
    val editingInterests = MutableStateFlow(false)

    fun applyInterests(i: Interests) {
        val firstRun = personal.interests.value.markets.isEmpty()
        if (firstRun) saveLists(_lists.value)
        personal.save(i)
        val m = if (!firstRun && i.includes(market.value)) market.value else i.markets.first()
        if (firstRun || market.value != m) setMarket(m)
        editingInterests.value = false
    }

    private fun <T> state(initial: T) = MutableStateFlow(initial)
    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        enumValues<E>().getOrElse(prefs.getInt(key, default.ordinal)) { default }

    private val _venue = state(Venue.entries.getOrElse(prefs.getInt("venue", 0)) { Venue.BINANCE })
    val venue: StateFlow<Venue> = _venue.asStateFlow()

    private val _palette = state(HeatPalette.entries.getOrElse(prefs.getInt("palette", 0)) { HeatPalette.VIRIDIS })
    val palette: StateFlow<HeatPalette> = _palette.asStateFlow()

    private val _threshold = state(prefs.getFloat("threshold", 0.40f))
    val threshold: StateFlow<Float> = _threshold.asStateFlow()

    // Heatmaps are always drawn smooth (the pixel style was removed in 1.2).
    private val _style = state(ChartStyle.SMOOTH)
    val style: StateFlow<ChartStyle> = _style.asStateFlow()

    private val _symbol = state(prefs.getString("symbol", "BTCUSDT") ?: "BTCUSDT")
    /** The perpetual shown by the Home, Liq Map and Chart screens. */
    val symbol: StateFlow<String> = _symbol.asStateFlow()

    private val _stock = state(prefs.getString("stock", null))
    /** A US stock ticker shown on the Chart tab instead of [symbol]; null for the perpetual. */
    val stock: StateFlow<String?> = _stock.asStateFlow()

    private val _lists = state(WatchLists.decode(prefs.getString("watchlists_v1", null)) ?: listOf(
        // First run of this version: the old single watchlist becomes the default list.
        WatchList(null, prefs.getStringSet("watchlist",
            if (prefs.getBoolean("disclaimer_v1", false) && personal.interests.value.markets.isEmpty())
                setOf("BTCUSDT", "ETHUSDT", "SOLUSDT") else emptySet())!!.toList().sorted()),
    ))
    /** Named watchlists in the user's order; the first is the default ("Favorites"). */
    val watchlists: StateFlow<List<WatchList>> = _lists.asStateFlow()

    private val _watchlist = state(_lists.value.flatMap { it.symbols }.toSet())
    /** Every symbol on any watchlist (for stars and sorting). */
    val watchlist: StateFlow<Set<String>> = _watchlist.asStateFlow()

    private val _haptics = state(prefs.getBoolean("haptics", true))
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()

    private val _keepScreenOn = state(prefs.getBoolean("keep_screen_on", true))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _disclaimerAccepted = state(prefs.getBoolean("disclaimer_v1", false))
    val disclaimerAccepted: StateFlow<Boolean> = _disclaimerAccepted.asStateFlow()

    private val _gestureHintSeen = state(prefs.getBoolean("gesture_hint_v1", false))
    val gestureHintSeen: StateFlow<Boolean> = _gestureHintSeen.asStateFlow()

    // Appearance
    private val _theme = state(enumPref("theme", ThemeMode.DARK))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _accent = state(enumPref("accent", Accent.CYAN))
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    private val _colorStyle = state(enumPref("color_style", ColorStyle.FRESH))
    val colorStyle: StateFlow<ColorStyle> = _colorStyle.asStateFlow()

    private val _redUp = state(prefs.getBoolean("red_up", false))
    /** True for the "red up, green down" convention. */
    val redUp: StateFlow<Boolean> = _redUp.asStateFlow()

    private val _chartView = state(enumPref("chart_view", ChartView.PRO))
    val chartView: StateFlow<ChartView> = _chartView.asStateFlow()

    private val _zone = state(enumPref("zone", ChartZone.LOCAL))
    val zone: StateFlow<ChartZone> = _zone.asStateFlow()

    private val _customAccent = state(prefs.getInt("accent_custom", 0))
    /** A user-picked accent (ARGB); 0 follows [accent]. */
    val customAccent: StateFlow<Int> = _customAccent.asStateFlow()

    private val _customUp = state(prefs.getInt("up_custom", 0))
    /** User-picked rising/falling colours (ARGB); 0 follows [colorStyle]. */
    val customUp: StateFlow<Int> = _customUp.asStateFlow()
    private val _customDown = state(prefs.getInt("down_custom", 0))
    val customDown: StateFlow<Int> = _customDown.asStateFlow()

    private val _instantAlerts = state(prefs.getBoolean("instant_alerts", true))
    /** Watch alerts in the background within seconds (uses some battery) instead of every 15 minutes. */
    val instantAlerts: StateFlow<Boolean> = _instantAlerts.asStateFlow()

    private val _market = state(enumPref("market", Market.CRYPTO))
    /** The market Home and Markets are about. */
    val market: StateFlow<Market> = _market.asStateFlow()

    private val _overview = state(OverviewLayout.decode(prefs.getString("overview_v1", null)))
    /** Order and visibility of the Home overview sections. */
    val overview: StateFlow<List<OverviewItem>> = _overview.asStateFlow()

    private val _lang = state(enumPref("lang", com.nazmiefearmutcu.flowmap.mobile.core.Lang.SYSTEM))
    /** Interface language. */
    val lang: StateFlow<com.nazmiefearmutcu.flowmap.mobile.core.Lang> = _lang.asStateFlow()

    init {
        Fmt.timeZone = _zone.value.timeZone()
        com.nazmiefearmutcu.flowmap.mobile.core.L.apply(_lang.value)
    }

    fun setLang(l: com.nazmiefearmutcu.flowmap.mobile.core.Lang) {
        com.nazmiefearmutcu.flowmap.mobile.core.L.apply(l)
        _lang.value = l
        prefs.edit().putInt("lang", l.ordinal).apply()
    }

    fun setCustomAccent(argb: Int) { _customAccent.value = argb; prefs.edit().putInt("accent_custom", argb).apply() }
    fun setCustomUp(argb: Int) { _customUp.value = argb; prefs.edit().putInt("up_custom", argb).apply() }
    fun setCustomDown(argb: Int) { _customDown.value = argb; prefs.edit().putInt("down_custom", argb).apply() }
    fun setInstantAlerts(b: Boolean) { _instantAlerts.value = b; prefs.edit().putBoolean("instant_alerts", b).apply() }
    fun setMarket(m: Market) {
        _market.value = m
        prefs.edit().putInt("market", m.ordinal).apply()
        if (!m.isStock) setStock(null)
        else {
            val last = if (m.region.isNotEmpty() && personal.interests.value.history) personal.recent.value.firstOrNull {
                it.startsWith("US:") && Market.forTicker(it.removePrefix("US:")) == (if (m.us) Market.US else m)
            }?.removePrefix("US:") else null
            setStock(last ?: m.sample.ifEmpty { when (m) { Market.NYSE -> "JPM"; Market.AMEX -> "UUUU"; else -> "NVDA" } } + m.suffix)
        }
    }
    fun setOverview(l: List<OverviewItem>) { _overview.value = l; prefs.edit().putString("overview_v1", OverviewLayout.encode(l)).apply() }

    /** Small UI choices (open tab, sort, filter) that are kept across navigation and launches. */
    fun uiInt(key: String, default: Int): Int = prefs.getInt("ui.$key", default)
    fun setUiInt(key: String, v: Int) { prefs.edit().putInt("ui.$key", v).apply() }
    fun uiString(key: String, default: String): String = prefs.getString("ui.$key", default) ?: default
    fun setUiString(key: String, v: String) { prefs.edit().putString("ui.$key", v).apply() }

    fun setVenue(v: Venue) { _venue.value = v; prefs.edit().putInt("venue", v.ordinal).apply() }
    fun setPalette(p: HeatPalette) { _palette.value = p; prefs.edit().putInt("palette", p.ordinal).apply() }
    /** Live preview while a slider moves; call [commitThreshold] when the drag ends to persist it. */
    fun previewThreshold(t: Float) { _threshold.value = t }
    fun commitThreshold() { prefs.edit().putFloat("threshold", _threshold.value).apply() }
    fun setStyle(s: ChartStyle) { _style.value = s; prefs.edit().putInt("style", s.ordinal).apply() }
    fun setSymbol(s: String) {
        personal.record(s)
        if (s.startsWith("US:")) return setStock(s.removePrefix("US:"))
        _symbol.value = s
        _stock.value = null
        prefs.edit().putString("symbol", s).remove("stock").apply()
    }
    /** Shows a US stock on the Chart tab; the perpetual screens keep their symbol. */
    fun setStock(ticker: String?) { _stock.value = ticker; prefs.edit().putString("stock", ticker).apply() }
    fun setHaptics(b: Boolean) { _haptics.value = b; prefs.edit().putBoolean("haptics", b).apply() }
    fun setKeepScreenOn(b: Boolean) { _keepScreenOn.value = b; prefs.edit().putBoolean("keep_screen_on", b).apply() }
    fun acceptDisclaimer() { _disclaimerAccepted.value = true; prefs.edit().putBoolean("disclaimer_v1", true).apply() }
    fun markGestureHintSeen() { _gestureHintSeen.value = true; prefs.edit().putBoolean("gesture_hint_v1", true).apply() }
    fun setTheme(t: ThemeMode) { _theme.value = t; prefs.edit().putInt("theme", t.ordinal).apply() }
    fun setAccent(a: Accent) { _accent.value = a; prefs.edit().putInt("accent", a.ordinal).apply() }
    fun setColorStyle(c: ColorStyle) { _colorStyle.value = c; prefs.edit().putInt("color_style", c.ordinal).apply() }
    fun setRedUp(b: Boolean) { _redUp.value = b; prefs.edit().putBoolean("red_up", b).apply() }
    fun setChartView(v: ChartView) { _chartView.value = v; prefs.edit().putInt("chart_view", v.ordinal).apply() }
    fun setZone(z: ChartZone) {
        Fmt.timeZone = z.timeZone()
        _zone.value = z
        prefs.edit().putInt("zone", z.ordinal).apply()
    }

    /** Remembered height (dp) of a resizable panel; each chart has its own [key]. */
    fun panelHeight(key: String, default: Float): Float = prefs.getFloat("h.$key", default)
    fun setPanelHeight(key: String, dp: Float) { prefs.edit().putFloat("h.$key", dp).apply() }
    fun clearPanelHeight(key: String) { prefs.edit().remove("h.$key").apply() }

    private fun saveLists(l: List<WatchList>) {
        _lists.value = l
        _watchlist.value = l.flatMap { it.symbols }.toSet()
        prefs.edit().putString("watchlists_v1", WatchLists.encode(l)).apply()
    }

    /** Adds [symbol] to the default list, or removes it from every list when it is on one. */
    fun toggleWatch(symbol: String) {
        val l = _lists.value
        saveLists(if (l.any { symbol in it.symbols }) l.map { it.copy(symbols = it.symbols - symbol) } else WatchLists.setMember(l, 0, symbol, true))
    }

    fun setInList(list: Int, symbol: String, member: Boolean) = saveLists(WatchLists.setMember(_lists.value, list, symbol, member))
    fun addList(name: String): Int { saveLists(_lists.value + WatchList(name.trim().ifBlank { tr("List", "Liste") }, emptyList())); return _lists.value.size - 1 }
    fun renameList(list: Int, name: String) = saveLists(_lists.value.mapIndexed { i, w -> if (i == list) w.copy(name = name.trim().ifBlank { w.name }) else w })
    /** The default list can be emptied but not deleted. */
    fun deleteList(list: Int) { if (list > 0) saveLists(_lists.value.filterIndexed { i, _ -> i != list }) }
    fun moveInList(list: Int, from: Int, to: Int) = saveLists(WatchLists.move(_lists.value, list, from, to))
}

/** A named watchlist; [name] null is the default list, shown as "Favorites". */
data class WatchList(val name: String?, val symbols: List<String>)

object WatchLists {
    fun encode(l: List<WatchList>): String = org.json.JSONArray(l.map { w ->
        org.json.JSONObject().put("n", w.name ?: org.json.JSONObject.NULL).put("s", org.json.JSONArray(w.symbols))
    }).toString()

    fun decode(s: String?): List<WatchList>? {
        if (s.isNullOrBlank()) return null
        return try {
            val a = org.json.JSONArray(s)
            List(a.length()) { i ->
                val o = a.getJSONObject(i)
                val syms = o.getJSONArray("s")
                WatchList(if (o.isNull("n")) null else o.getString("n"), List(syms.length()) { syms.getString(it) })
            }.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    fun setMember(l: List<WatchList>, list: Int, symbol: String, member: Boolean): List<WatchList> = l.mapIndexed { i, w ->
        when {
            i != list -> w
            member && symbol !in w.symbols -> w.copy(symbols = w.symbols + symbol)
            !member -> w.copy(symbols = w.symbols - symbol)
            else -> w
        }
    }

    fun move(l: List<WatchList>, list: Int, from: Int, to: Int): List<WatchList> = l.mapIndexed { i, w ->
        if (i != list || from !in w.symbols.indices || to !in w.symbols.indices) w
        else w.copy(symbols = w.symbols.toMutableList().apply { add(to, removeAt(from)) })
    }
}
