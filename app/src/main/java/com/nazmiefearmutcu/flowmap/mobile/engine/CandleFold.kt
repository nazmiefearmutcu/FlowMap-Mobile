package com.nazmiefearmutcu.flowmap.mobile.engine

import com.nazmiefearmutcu.flowmap.mobile.data.Candle

/**
 * Keeps the newest candle of a higher timeframe current from the 1-minute kline stream, so a 1h or
 * 4h chart moves with every trade instead of waiting for the venue's next REST candle.
 */
object CandleFold {
    /**
     * Folds the 1-minute kline [k] into [series] (candles of [intervalMs], oldest first).
     * [previous] is the last 1-minute kline seen: only the volume added since it is counted again
     * when the same minute updates. Returns nothing; [series] is updated in place.
     */
    fun apply(series: MutableList<Candle>, previous: Candle?, k: Candle, intervalMs: Long) {
        if (series.isEmpty()) return
        val same = previous != null && previous.t == k.t
        val dv = if (same) k.volume - previous!!.volume else k.volume
        val dq = if (same) k.quoteVolume - previous!!.quoteVolume else k.quoteVolume
        val bucket = Math.floorDiv(k.t, intervalMs) * intervalMs
        val last = series.last()
        if (bucket == last.t) {
            series[series.size - 1] = last.copy(
                h = maxOf(last.h, k.h), l = minOf(last.l, k.l), c = k.c,
                volume = last.volume + dv, quoteVolume = last.quoteVolume + dq,
            )
        } else if (bucket > last.t) {
            series.add(Candle(bucket, k.o, k.h, k.l, k.c, k.volume, k.quoteVolume))
        }
    }
}
