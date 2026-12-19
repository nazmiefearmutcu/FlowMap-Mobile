package com.nazmiefearmutcu.flowmap.mobile.data

import com.nazmiefearmutcu.flowmap.mobile.core.tr

/**
 * The market the Home and Markets screens are about. [CRYPTO] reads the derivatives venues; the
 * US exchanges read Nasdaq's official screener and, for derivatives data, the venues' perpetuals
 * on that exchange's stocks (for example NVDAUSDT for Nasdaq).
 */
enum class Market(private val labelEn: String, private val labelTr: String, val exchange: String?, val region: String = "",
                  val suffix: String = "", val benchmark: String = "", val sample: String = "") {
    CRYPTO("Crypto", "Kripto", null),
    NASDAQ("Nasdaq", "Nasdaq", "nasdaq"),
    NYSE("NYSE", "NYSE", "nyse"),
    AMEX("NYSE American", "NYSE American", "amex"),
    TR("Türkiye", "Türkiye", "BIST", "turkey", ".IS", "XU100.IS", "THYAO"),
    US("United States", "ABD", "NASDAQ,NYSE,AMEX", "america", "", "^GSPC", "NVDA"),
    DE("Germany", "Almanya", "XETR", "germany", ".DE", "^GDAXI", "SAP"),
    GB("United Kingdom", "İngiltere", "LSE", "uk", ".L", "^FTSE", "SHEL"),
    FR("France", "Fransa", "EURONEXT", "france", ".PA", "^FCHI", "TTE"),
    JP("Japan", "Japonya", "TSE", "japan", ".T", "^N225", "7203"),
    IN("India", "Hindistan", "NSE", "india", ".NS", "^NSEI", "INFY"),
    CA("Canada", "Kanada", "TSX", "canada", ".TO", "^GSPTSE", "RY"),
    IT("Italy", "İtalya", "MIL", "italy", ".MI", "FTSEMIB.MI", "UCG"),
    ES("Spain", "İspanya", "BME", "spain", ".MC", "^IBEX", "SAN"),
    NL("Netherlands", "Hollanda", "EURONEXT", "netherlands", ".AS", "^AEX", "ASML"),
    CH("Switzerland", "İsviçre", "SIX", "switzerland", ".SW", "^SSMI", "NESN"),
    AU("Australia", "Avustralya", "ASX", "australia", ".AX", "^AXJO", "BHP"),
    BR("Brazil", "Brezilya", "BMFBOVESPA", "brazil", ".SA", "^BVSP", "VALE3"),
    HK("Hong Kong", "Hong Kong", "HKEX", "hongkong", ".HK", "^HSI", "0700");

    val label: String get() = tr(labelEn, labelTr)
    val isStock: Boolean get() = exchange != null
    val us get() = isStock && suffix.isEmpty()
    val provider get() = if (region.isEmpty()) "Nasdaq.com" else "TradingView"
    val description get() = when {
        !isStock -> tr("Crypto only", "Yalnızca kripto")
        this == TR -> "Borsa İstanbul · BIST"
        else -> exchange.orEmpty().uppercase().replace(",", ", ")
    }
    companion object {
        val countries get() = entries.filter { it.region.isNotEmpty() }
        fun forTicker(ticker: String) = countries.firstOrNull { it.suffix.isNotEmpty() && ticker.endsWith(it.suffix) } ?: US
    }
}

/** Sections of the Home overview, in the user's order; each can be hidden. */
enum class OverviewSection(private val labelEn: String, private val labelTr: String) {
    PERSONAL("For you", "Sana özel"),
    RECENT("Recently viewed", "Son baktıkların"),
    SENTIMENT("Fear & Greed and breadth", "Korku-Açgözlülük ve genişlik"),
    INDICES("Indices", "Endeksler"),
    FAVORITES("Favourites", "Favoriler"),
    LIQUIDATIONS("Liquidations", "Likidasyonlar"),
    GAINERS("Top gainers", "En çok yükselenler"),
    LOSERS("Top losers", "En çok düşenler"),
    ACTIVE("Most active", "En çok işlem görenler");

    val label: String get() = tr(labelEn, labelTr)
}

data class OverviewItem(val section: OverviewSection, val shown: Boolean)

object OverviewLayout {
    val default: List<OverviewItem> = listOf(
        OverviewItem(OverviewSection.SENTIMENT, true), OverviewItem(OverviewSection.PERSONAL, true),
        OverviewItem(OverviewSection.FAVORITES, true), OverviewItem(OverviewSection.RECENT, true), OverviewItem(OverviewSection.INDICES, true),
        OverviewItem(OverviewSection.LIQUIDATIONS, true), OverviewItem(OverviewSection.GAINERS, true), OverviewItem(OverviewSection.LOSERS, true),
        OverviewItem(OverviewSection.ACTIVE, false),
    )

    fun encode(l: List<OverviewItem>): String = l.joinToString(",") { "${it.section.name}:${if (it.shown) 1 else 0}" }

    /** Unknown names are dropped and sections added in a later version are appended. */
    fun decode(s: String?): List<OverviewItem> {
        if (s.isNullOrBlank()) return default
        val read = s.split(',').mapNotNull { part ->
            val (n, v) = part.split(':').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "1") }
            OverviewSection.entries.firstOrNull { it.name == n }?.let { OverviewItem(it, v != "0") }
        }.distinctBy { it.section }
        return read + default.filter { d -> read.none { it.section == d.section } }
    }
}
