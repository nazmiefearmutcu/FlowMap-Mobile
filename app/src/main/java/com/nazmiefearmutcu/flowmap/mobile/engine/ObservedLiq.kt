package com.nazmiefearmutcu.flowmap.mobile.engine

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.HlPosition
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqEvent
import kotlin.math.floor

/**
 * Liquidation heatmap of recorded events: each cell is the dollar value of the liquidations a
 * venue reported in that time column and price row. Nothing is spread, faded or modelled; an
 * empty cell means no liquidation was reported there.
 */
class ObservedLiqField(
    override val cols: Int,
    override val rows: Int,
    override val priceMin: Double,
    override val priceStep: Double,
    private val start: Long,
    override val colDurationMs: Long,
    private val longs: FloatArray,
    private val shorts: FloatArray,
    override val scaleMax: Float,
    val candles: List<Candle>,
    val events: Int,
    val totalLong: Double,
    val totalShort: Double,
    /** Time of the first event in the window, or 0. */
    val firstEvent: Long,
) : HeatField {
    override fun colTime(c: Int): Long = start + c * colDurationMs
    override fun value(c: Int, r: Int): Float = longs[c * rows + r] + shorts[c * rows + r]
    fun longAt(c: Int, r: Int): Float = longs[c * rows + r]
    fun shortAt(c: Int, r: Int): Float = shorts[c * rows + r]
    val lastPrice: Double get() = candles.lastOrNull()?.c ?: Double.NaN
    // A column with no recording is not a gap: it is a time with no liquidations.
    override fun isGap(prevStart: Long, nextStart: Long): Boolean = false

    companion object {
        /**
         * [from]..[to] is split into columns of [intervalMs]; prices span the candles' range
         * (with every event inside it) in [rows] rows. The colour scale tops out at the 97th
         * percentile of non-empty cells, so one huge print does not wash out the rest; the
         * tooltip always shows exact values.
         */
        fun build(events: List<LiqEvent>, candles: List<Candle>, from: Long, to: Long, intervalMs: Long, rows: Int = 120): ObservedLiqField? {
            if (candles.isEmpty() && events.isEmpty()) return null
            var lo = candles.minOfOrNull { it.l } ?: Double.MAX_VALUE
            var hi = candles.maxOfOrNull { it.h } ?: -Double.MAX_VALUE
            // Outliers far from where price traded (bad prints) do not stretch the map.
            for (e in events) if (lo == Double.MAX_VALUE || (e.price > lo * 0.7 && e.price < hi * 1.3)) { lo = minOf(lo, e.price); hi = maxOf(hi, e.price) }
            if (lo >= hi) { lo *= 0.99; hi *= 1.01 }
            val pad = (hi - lo) * 0.06
            lo -= pad; hi += pad
            val step = (hi - lo) / rows
            val start = Math.floorDiv(from, intervalMs) * intervalMs
            val cols = (((to - start) / intervalMs) + 1).toInt().coerceIn(1, 2000)
            val longs = FloatArray(cols * rows)
            val shorts = FloatArray(cols * rows)
            var tl = 0.0
            var ts = 0.0
            var n = 0
            var first = 0L
            for (e in events) {
                val c = ((e.t - start) / intervalMs).toInt()
                val r = floor((e.price - lo) / step).toInt()
                if (c !in 0 until cols || r !in 0 until rows) continue
                if (e.long) { longs[c * rows + r] += e.usd.toFloat(); tl += e.usd } else { shorts[c * rows + r] += e.usd.toFloat(); ts += e.usd }
                if (n == 0) first = e.t
                n++
            }
            val nonZero = ArrayList<Float>()
            for (i in longs.indices) { val v = longs[i] + shorts[i]; if (v > 0) nonZero += v }
            nonZero.sort()
            val scale = if (nonZero.isEmpty()) 1f else nonZero[((nonZero.size - 1) * 0.97).toInt()].coerceAtLeast(1f)
            return ObservedLiqField(cols, rows, lo, step, start, intervalMs, longs, shorts, scale, candles, n, tl, ts, first)
        }
    }
}

/**
 * Liquidation map of real open positions: for each price bucket, the position value that would
 * be liquidated there (longs below the mark price, shorts above), split by leverage band, plus
 * the cumulative curves from the mark price outwards.
 */
class PositionLiqMap(val positions: List<HlPosition>, val mark: Double, val bucket: Double, val priceMin: Double, val buckets: Int) {
    /** [band][bucket] value of longs / shorts liquidated in the bucket. */
    val longs = Array(BANDS.size) { DoubleArray(buckets) }
    val shorts = Array(BANDS.size) { DoubleArray(buckets) }
    val cumulativeLong = DoubleArray(buckets)
    val cumulativeShort = DoubleArray(buckets)

    init {
        for (p in positions) {
            val b = bucketAt(p.liqPx)
            if (b !in 0 until buckets) continue
            val band = bandOf(p.leverage)
            val v = if (p.valueUsd.isNaN()) kotlin.math.abs(p.size) * mark else p.valueUsd
            if (p.long) longs[band][b] += v else shorts[band][b] += v
        }
        val mb = bucketAt(mark).coerceIn(0, buckets - 1)
        var acc = 0.0
        for (b in mb downTo 0) { acc += longs.sumOf { it[b] }; cumulativeLong[b] = acc }
        acc = 0.0
        for (b in mb until buckets) { acc += shorts.sumOf { it[b] }; cumulativeShort[b] = acc }
    }

    fun bucketAt(p: Double): Int = floor((p - priceMin) / bucket).toInt()
    fun bucketLow(b: Int) = priceMin + b * bucket
    fun bucketHigh(b: Int) = priceMin + (b + 1) * bucket
    fun bucketPrice(b: Int) = priceMin + (b + 0.5) * bucket
    fun total(b: Int): Double = longs.sumOf { it[b] } + shorts.sumOf { it[b] }

    companion object {
        /** Leverage bands (upper bounds) for colouring; the leverage is each position's own. */
        val BANDS = listOf(5.0, 10.0, 25.0, 50.0, Double.MAX_VALUE)
        fun bandLabel(i: Int): String = when (i) { 0 -> "≤5x"; 1 -> "5–10x"; 2 -> "10–25x"; 3 -> "25–50x"; else -> ">50x" }
        fun bandOf(lev: Double): Int = if (lev.isNaN()) 2 else BANDS.indexOfFirst { lev <= it }.coerceAtLeast(0)

        /** Buckets of about [span]/36 around the mark price, rounded to a stable power-of-two step. */
        fun build(positions: List<HlPosition>, mark: Double, span: Double): PositionLiqMap {
            val raw = span / 36.0
            var step = 1e-8
            while (step * 2 <= raw) step *= 2
            val lo = floor((mark * 0.2) / step) * step
            val n = ((mark * 1.8 - lo) / step).toInt().coerceIn(10, 20_000)
            return PositionLiqMap(positions, mark, step, lo, n)
        }
    }
}
