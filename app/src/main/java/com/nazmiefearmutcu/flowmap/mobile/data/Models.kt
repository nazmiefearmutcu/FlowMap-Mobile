package com.nazmiefearmutcu.flowmap.mobile.data

/** Derivatives venues FlowMap Mobile reads directly (public, keyless endpoints). */
enum class Venue(val label: String, val short: String) {
    BINANCE("Binance USDⓈ-M", "Binance"),
    BYBIT("Bybit Linear", "Bybit");

    val other: Venue get() = if (this == BINANCE) BYBIT else BINANCE
}

/**
 * Candle/statistics interval. [binance] and [bybit] are each venue's own code; an empty code means the
 * venue does not serve it and candles are aggregated from [aggregateFrom]. [ms] is nominal for 1M.
 */
enum class Interval(val ms: Long, val label: String, val binance: String, val bybit: String, val bybitOi: String?, val binanceOi: String?) {
    M1(60_000L, "1m", "1m", "1", null, null),
    M3(180_000L, "3m", "3m", "3", null, null),
    M5(300_000L, "5m", "5m", "5", "5min", "5m"),
    M15(900_000L, "15m", "15m", "15", "15min", "15m"),
    M30(1_800_000L, "30m", "30m", "30", "30min", "30m"),
    H1(3_600_000L, "1h", "1h", "60", "1h", "1h"),
    H2(7_200_000L, "2h", "2h", "120", null, "2h"),
    H4(14_400_000L, "4h", "4h", "240", "4h", "4h"),
    H6(21_600_000L, "6h", "6h", "360", null, "6h"),
    H12(43_200_000L, "12h", "12h", "720", null, "12h"),
    D1(86_400_000L, "1d", "1d", "D", "1d", "1d"),
    H8(28_800_000L, "8h", "8h", "", null, null),
    D3(259_200_000L, "3d", "3d", "", null, null),
    W1(604_800_000L, "1w", "1w", "W", null, null),
    MN1(2_592_000_000L, "1M", "1M", "M", null, null),
    /** One-second candles, built on the phone from the venue's trades (no venue serves them). */
    S1(1_000L, "1s", "", "", null, null);

    fun code(v: Venue): String = if (v == Venue.BINANCE) binance else bybit

    /** True when [v] serves this interval directly. */
    fun native(v: Venue): Boolean = code(v).isNotEmpty()

    /** The interval candles are folded from when a venue does not serve this one. */
    val aggregateFrom: Interval get() = when (this) { H8 -> H4; D3 -> D1; S1 -> M1; else -> this }

    /** Open time of the candle containing [t]: weeks start on Monday, months on the 1st (UTC). */
    fun bucket(t: Long): Long = when (this) {
        W1 -> Math.floorDiv(t + 3 * 86_400_000L, ms) * ms - 3 * 86_400_000L
        MN1 -> java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).run {
            timeInMillis = t; set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0); timeInMillis
        }
        else -> Math.floorDiv(t, ms) * ms
    }

    /** Close time (exclusive) of the candle that opens at [open]. */
    fun closeOf(open: Long): Long = when (this) {
        MN1 -> java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).run { timeInMillis = open; add(java.util.Calendar.MONTH, 1); timeInMillis }
        else -> open + ms
    }

    companion object {
        /** Intervals of the technical chart, shortest first. */
        val chartIntervals = listOf(S1, M1, M3, M5, M15, M30, H1, H2, H4, H6, H8, H12, D1, D3, W1, MN1)
    }
}

data class Candle(
    val t: Long,
    val o: Double,
    val h: Double,
    val l: Double,
    val c: Double,
    val volume: Double,
    val quoteVolume: Double,
    /** Taker-buy quote volume; NaN when the venue does not publish it. */
    val takerBuyQuote: Double = Double.NaN,
)

/** Open interest valued in USD at the point in time. */
data class OiPoint(val t: Long, val usd: Double)

data class Ticker(
    val venue: Venue,
    val symbol: String,
    val last: Double,
    val changePct: Double,
    val quoteVolume: Double,
    val high: Double,
    val low: Double,
    val fundingRate: Double = Double.NaN,
    val nextFundingMs: Long = 0L,
    val openInterestUsd: Double = Double.NaN,
    val markPrice: Double = Double.NaN,
    val indexPrice: Double = Double.NaN,
    /** 24 h volume in the base asset. */
    val baseVolume: Double = Double.NaN,
    /** Price 24 h ago (for the change in quote units). */
    val open24h: Double = Double.NaN,
) {
    val base: String get() = symbol.removeSuffix("USDT").removeSuffix("USDC")
}

data class FundingPoint(val t: Long, val rate: Double)

enum class RatioKind(private val labelEn: String, private val detailEn: String) {
    GLOBAL_ACCOUNTS("Global accounts", "Share of all accounts holding net long vs net short positions"),
    TOP_ACCOUNTS("Top trader accounts", "Top 20% of traders by margin balance, counted by account"),
    TOP_POSITIONS("Top trader positions", "Top 20% of traders by margin balance, weighted by position size"),
    TAKER_VOLUME("Taker buy / sell", "Aggressive buy volume vs aggressive sell volume");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { GLOBAL_ACCOUNTS -> "Tüm hesaplar"; TOP_ACCOUNTS -> "Büyük trader hesapları"; TOP_POSITIONS -> "Büyük trader pozisyonları"; TAKER_VOLUME -> "Agresif alış / satış" })
    val detail: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(detailEn, when (this) { GLOBAL_ACCOUNTS -> "Tüm hesaplar içinde net long ve net short pozisyon tutanların payı"; TOP_ACCOUNTS -> "Marjin bakiyesine göre en büyük %20 trader, hesap sayısına göre"; TOP_POSITIONS -> "Marjin bakiyesine göre en büyük %20 trader, pozisyon büyüklüğüne göre"; TAKER_VOLUME -> "Agresif alış hacmine karşı agresif satış hacmi" })
}

data class RatioPoint(val t: Long, val long: Double, val short: Double) {
    val ratio: Double get() = if (short > 0) long / short else Double.NaN
    val longPct: Double get() = if (long + short > 0) long / (long + short) * 100 else 50.0
}

/** A forced liquidation. [longLiquidated] = a long position was closed by a sell order. */
data class Liquidation(
    val venue: Venue,
    val symbol: String,
    val longLiquidated: Boolean,
    val price: Double,
    val qty: Double,
    val time: Long,
) {
    val usd: Double get() = price * qty
}

data class Trade(val t: Long, val price: Double, val qty: Double, val buyerIsTaker: Boolean) {
    val usd: Double get() = price * qty
}

data class BookSnapshot(val lastUpdateId: Long, val bids: List<Pair<Double, Double>>, val asks: List<Pair<Double, Double>>)

data class FearGreed(val value: Int, val label: String, val t: Long)

/** How a number on screen was obtained — FlowMap never presents an estimate as an observation. */
enum class Provenance(private val badgeEn: String, private val explainEn: String) {
    LIVE_L2("L2 LIVE", "Incremental order book streamed from the venue"),
    LIVE("LIVE", "Streamed directly from the venue"),
    REST("REST", "Polled from the venue's public API"),
    ESTIMATE("ESTIMATE", "Model output computed on this device from candles and open interest — not observed orders");


    val badge: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(badgeEn, when (this) { LIVE_L2 -> "L2 CANLI"; LIVE -> "CANLI"; REST -> "REST"; ESTIMATE -> "TAHMİN" })
    val explain: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(explainEn, when (this) { LIVE_L2 -> "Borsadan canlı akan artımlı emir defteri"; LIVE -> "Borsadan doğrudan canlı akış"; REST -> "Borsanın herkese açık API'sinden düzenli sorgu"; ESTIMATE -> "Bu cihazda mum ve açık pozisyondan hesaplanan model çıktısı; gözlenmiş emir değildir" })
}
