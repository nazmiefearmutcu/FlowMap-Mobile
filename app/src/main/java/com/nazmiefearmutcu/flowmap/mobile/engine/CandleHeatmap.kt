package com.nazmiefearmutcu.flowmap.mobile.engine

import com.nazmiefearmutcu.flowmap.mobile.data.Trade
import kotlin.math.floor

/**
 * History for the live heatmap from the venue's own trades: each column is one candle of the
 * chosen timeframe and each cell the exact value traded at that price in that time. Trades that
 * hit the bid (seller-initiated) form the bid side, trades that lifted the ask the ask side.
 * Nothing is spread or estimated; a price nobody traded at stays empty. No venue publishes past
 * order books, so before the live recording this traded-value history is what can be shown.
 */
class TradeHeatmap private constructor(
    override val cols: Int,
    override val rows: Int,
    override val priceMin: Double,
    override val priceStep: Double,
    private val start: Long,
    private val bids: FloatArray,
    private val asks: FloatArray,
    override val scaleMax: Float,
    /** First time not covered (live recording starts here). */
    val until: Long,
    override val colDurationMs: Long,
    /** Trades the history was built from. */
    val trades: Int,
) : HeatField {
    var mode = DepthMode.TOTAL
    override fun colTime(c: Int): Long = start + c * colDurationMs
    override fun value(c: Int, r: Int): Float {
        val i = c * rows + r
        return when (mode) {
            DepthMode.TOTAL -> bids[i] + asks[i]
            DepthMode.BIDS -> bids[i]
            DepthMode.ASKS -> asks[i]
        }
    }
    // A column without trades is a quiet time, not a missing recording.
    override fun isGap(prevStart: Long, nextStart: Long): Boolean = false

    companion object {
        /** Builds from trades before [until]; null when fewer than 20 trades qualify. */
        fun from(trades: List<Trade>, until: Long, rows: Int = 600, intervalMs: Long = 60_000L): TradeHeatmap? {
            val ts = trades.filter { it.t < until && it.price > 0 && it.qty > 0 }
            if (ts.size < 20) return null
            val lo = ts.minOf { it.price }
            val hi = ts.maxOf { it.price }
            val pad = maxOf((hi - lo) * 0.03, hi * 0.0005)
            val pMin = lo - pad
            val step = (hi + pad - pMin) / rows
            val start = Math.floorDiv(ts.minOf { it.t }, intervalMs) * intervalMs
            val cols = (Math.floorDiv(until - 1 - start, intervalMs) + 1).toInt().coerceIn(1, 2000)
            val bids = FloatArray(cols * rows)
            val asks = FloatArray(cols * rows)
            for (t in ts) {
                val c = ((t.t - start) / intervalMs).toInt()
                val r = floor((t.price - pMin) / step).toInt()
                if (c !in 0 until cols || r !in 0 until rows) continue
                if (t.buyerIsTaker) asks[c * rows + r] += t.usd.toFloat() else bids[c * rows + r] += t.usd.toFloat()
            }
            val nz = ArrayList<Float>()
            for (i in bids.indices) { val v = bids[i] + asks[i]; if (v > 0) nz += v }
            nz.sort()
            val scale = if (nz.isEmpty()) 1f else nz[((nz.size - 1) * 0.98).toInt()].coerceAtLeast(1e-6f)
            return TradeHeatmap(cols, rows, pMin, step, start, bids, asks, scale, until, intervalMs, ts.size)
        }
    }
}
