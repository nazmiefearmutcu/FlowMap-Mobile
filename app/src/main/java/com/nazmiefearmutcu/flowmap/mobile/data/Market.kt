package com.nazmiefearmutcu.flowmap.mobile.data

import com.nazmiefearmutcu.flowmap.mobile.core.tr

/**
 * The market the Home and Markets screens are about. [CRYPTO] reads the derivatives venues; the
 * US exchanges read Nasdaq's official screener and, for derivatives data, the venues' perpetuals
 * on that exchange's stocks (for example NVDAUSDT for Nasdaq).
 */
enum class Market(private val labelEn: String, private val labelTr: String, val exchange: String?) {
    CRYPTO("Crypto", "Kripto", null),
    NASDAQ("Nasdaq", "Nasdaq", "nasdaq"),
    NYSE("NYSE", "NYSE", "nyse"),
    AMEX("NYSE American", "NYSE American", "amex");

    val label: String get() = tr(labelEn, labelTr)
    val isStock: Boolean get() = exchange != null
}

/** Sections of the Home overview, in the user's order; each can be hidden. */
enum class OverviewSection(private val labelEn: String, private val labelTr: String) {
    SENTIMENT("Fear & Greed and breadth", "Korku-Açgözlülük ve genişlik"),
    INDICES("Indices / majors", "Endeksler / ana coinler"),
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
        OverviewItem(OverviewSection.SENTIMENT, true), OverviewItem(OverviewSection.FAVORITES, true), OverviewItem(OverviewSection.INDICES, true),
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
