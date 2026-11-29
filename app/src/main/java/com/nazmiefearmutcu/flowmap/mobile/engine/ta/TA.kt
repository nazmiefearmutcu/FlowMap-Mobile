package com.nazmiefearmutcu.flowmap.mobile.engine.ta

import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Column arrays of a candle series, the input of every indicator. */
class Bars(
    val t: LongArray,
    val o: DoubleArray,
    val h: DoubleArray,
    val l: DoubleArray,
    val c: DoubleArray,
    /** Volume in the base asset. */
    val v: DoubleArray,
    /** Volume in the quote asset (USDT). */
    val qv: DoubleArray,
    /** Taker-buy quote volume; NaN where the venue does not publish it. */
    val tbq: DoubleArray,
    /** Wall-clock open time of each bar; differs from [t] when the chart closes market-closed gaps. */
    val real: LongArray = t,
) {
    val size: Int get() = c.size

    companion object {
        fun of(cs: List<Candle>, real: LongArray? = null): Bars {
            val n = cs.size
            val t = LongArray(n) { cs[it].t }
            return Bars(
                t, DoubleArray(n) { cs[it].o }, DoubleArray(n) { cs[it].h }, DoubleArray(n) { cs[it].l },
                DoubleArray(n) { cs[it].c }, DoubleArray(n) { cs[it].volume }, DoubleArray(n) { cs[it].quoteVolume }, DoubleArray(n) { cs[it].takerBuyQuote },
                real ?: t,
            )
        }
    }
}

/**
 * Technical-analysis functions. Every function returns an array the size of its input, with NaN
 * until enough bars exist (the warm-up). Conventions follow common charting platforms; the unit
 * tests pin the formulas.
 */
object TA {
    private fun nan(n: Int) = DoubleArray(n) { Double.NaN }

    fun sma(x: DoubleArray, n: Int): DoubleArray {
        val out = nan(x.size)
        if (n <= 0) return out
        var sum = 0.0
        var count = 0
        for (i in x.indices) {
            val v = x[i]
            if (v.isNaN()) { sum = 0.0; count = 0; continue }
            sum += v; count++
            if (count > n) { sum -= x[i - n]; count = n }
            if (count == n) out[i] = sum / n
        }
        return out
    }

    /** Exponential moving average seeded with the SMA of its first [n] values. */
    fun ema(x: DoubleArray, n: Int): DoubleArray = smooth(x, n, 2.0 / (n + 1))

    /** Wilder's moving average (RMA), used by RSI, ATR and DMI. */
    fun rma(x: DoubleArray, n: Int): DoubleArray = smooth(x, n, 1.0 / n)

    private fun smooth(x: DoubleArray, n: Int, k: Double): DoubleArray {
        val out = nan(x.size)
        if (n <= 0) return out
        var seedSum = 0.0
        var seedCount = 0
        var prev = Double.NaN
        for (i in x.indices) {
            val v = x[i]
            if (v.isNaN()) continue
            if (prev.isNaN()) {
                seedSum += v; seedCount++
                if (seedCount == n) { prev = seedSum / n; out[i] = prev }
            } else {
                prev = v * k + prev * (1 - k)
                out[i] = prev
            }
        }
        return out
    }

    /** Linearly weighted moving average. */
    fun wma(x: DoubleArray, n: Int): DoubleArray {
        val out = nan(x.size)
        if (n <= 0) return out
        val denom = n * (n + 1) / 2.0
        for (i in n - 1 until x.size) {
            var s = 0.0
            var ok = true
            for (j in 0 until n) {
                val v = x[i - j]
                if (v.isNaN()) { ok = false; break }
                s += v * (n - j)
            }
            if (ok) out[i] = s / denom
        }
        return out
    }

    /** Population standard deviation over [n] values. */
    fun stdev(x: DoubleArray, n: Int): DoubleArray {
        val out = nan(x.size)
        val m = sma(x, n)
        for (i in x.indices) {
            if (m[i].isNaN()) continue
            var s = 0.0
            for (j in 0 until n) { val d = x[i - j] - m[i]; s += d * d }
            out[i] = sqrt(s / n)
        }
        return out
    }

    fun highest(x: DoubleArray, n: Int): DoubleArray {
        val out = nan(x.size)
        for (i in n - 1 until x.size) {
            var m = -Double.MAX_VALUE
            for (j in 0 until n) m = max(m, x[i - j])
            out[i] = m
        }
        return out
    }

    fun lowest(x: DoubleArray, n: Int): DoubleArray {
        val out = nan(x.size)
        for (i in n - 1 until x.size) {
            var m = Double.MAX_VALUE
            for (j in 0 until n) m = min(m, x[i - j])
            out[i] = m
        }
        return out
    }

    fun typical(b: Bars) = DoubleArray(b.size) { (b.h[it] + b.l[it] + b.c[it]) / 3 }

    fun trueRange(b: Bars) = DoubleArray(b.size) { i ->
        if (i == 0) b.h[0] - b.l[0]
        else max(b.h[i] - b.l[i], max(abs(b.h[i] - b.c[i - 1]), abs(b.l[i] - b.c[i - 1])))
    }

    fun atr(b: Bars, n: Int) = rma(trueRange(b), n)

    /** Bollinger bands: middle SMA and ± [k] standard deviations. */
    fun boll(c: DoubleArray, n: Int, k: Double): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val mid = sma(c, n)
        val sd = stdev(c, n)
        return Triple(mid, DoubleArray(c.size) { mid[it] + k * sd[it] }, DoubleArray(c.size) { mid[it] - k * sd[it] })
    }

    /** MACD: DIF = EMA(fast) − EMA(slow), DEA = EMA(DIF, signal), histogram = DIF − DEA. */
    fun macd(c: DoubleArray, fast: Int, slow: Int, signal: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val f = ema(c, fast)
        val s = ema(c, slow)
        val dif = DoubleArray(c.size) { f[it] - s[it] }
        val dea = ema(dif, signal)
        return Triple(dif, dea, DoubleArray(c.size) { dif[it] - dea[it] })
    }

    /** Wilder RSI. */
    fun rsi(c: DoubleArray, n: Int): DoubleArray {
        val out = nan(c.size)
        if (c.size <= n || n <= 0) return out
        var gain = 0.0
        var loss = 0.0
        for (i in 1..n) {
            val d = c[i] - c[i - 1]
            if (d > 0) gain += d else loss -= d
        }
        gain /= n; loss /= n
        out[n] = if (loss == 0.0) 100.0 else 100 - 100 / (1 + gain / loss)
        for (i in n + 1 until c.size) {
            val d = c[i] - c[i - 1]
            gain = (gain * (n - 1) + max(d, 0.0)) / n
            loss = (loss * (n - 1) + max(-d, 0.0)) / n
            out[i] = if (loss == 0.0) 100.0 else 100 - 100 / (1 + gain / loss)
        }
        return out
    }

    /** KDJ stochastic: K and D are smoothed with weights 1/[m1] and 1/[m2] starting at 50; J = 3K − 2D. */
    fun kdj(b: Bars, n: Int, m1: Int, m2: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val hh = highest(b.h, n)
        val ll = lowest(b.l, n)
        val k = nan(b.size)
        val d = nan(b.size)
        val j = nan(b.size)
        var pk = 50.0
        var pd = 50.0
        for (i in b.indices()) {
            if (hh[i].isNaN()) continue
            val range = hh[i] - ll[i]
            val rsv = if (range <= 0) 50.0 else (b.c[i] - ll[i]) / range * 100
            pk = (rsv + (m1 - 1) * pk) / m1
            pd = (pk + (m2 - 1) * pd) / m2
            k[i] = pk; d[i] = pd; j[i] = 3 * pk - 2 * pd
        }
        return Triple(k, d, j)
    }

    /** Stochastic RSI: %K = SMA(stoch(RSI), k), %D = SMA(%K, d). */
    fun stochRsi(c: DoubleArray, rsiN: Int, stochN: Int, kN: Int, dN: Int): Pair<DoubleArray, DoubleArray> {
        val r = rsi(c, rsiN)
        val st = nan(c.size)
        for (i in c.indices) {
            if (i < stochN - 1) continue
            var hi = -Double.MAX_VALUE
            var lo = Double.MAX_VALUE
            var ok = true
            for (j in 0 until stochN) { val v = r[i - j]; if (v.isNaN()) { ok = false; break }; hi = max(hi, v); lo = min(lo, v) }
            if (ok) st[i] = if (hi - lo <= 0) 0.0 else (r[i] - lo) / (hi - lo) * 100
        }
        val k = sma(st, kN)
        return k to sma(k, dN)
    }

    /** Williams %R on a 0–100 scale (0 = at the high of the window, 100 = at the low). */
    fun wr(b: Bars, n: Int): DoubleArray {
        val hh = highest(b.h, n)
        val ll = lowest(b.l, n)
        return DoubleArray(b.size) { i -> if (hh[i].isNaN() || hh[i] - ll[i] <= 0) Double.NaN else (hh[i] - b.c[i]) / (hh[i] - ll[i]) * 100 }
    }

    fun obv(b: Bars): DoubleArray {
        val out = DoubleArray(b.size)
        for (i in 1 until b.size) {
            out[i] = out[i - 1] + when {
                b.c[i] > b.c[i - 1] -> b.v[i]
                b.c[i] < b.c[i - 1] -> -b.v[i]
                else -> 0.0
            }
        }
        return out
    }

    fun cci(b: Bars, n: Int): DoubleArray {
        val tp = typical(b)
        val m = sma(tp, n)
        val out = nan(b.size)
        for (i in b.indices()) {
            if (m[i].isNaN()) continue
            var md = 0.0
            for (j in 0 until n) md += abs(tp[i - j] - m[i])
            md /= n
            out[i] = if (md == 0.0) 0.0 else (tp[i] - m[i]) / (0.015 * md)
        }
        return out
    }

    /** Directional movement: +DI, −DI and ADX (Wilder). */
    fun dmi(b: Bars, n: Int, adxN: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val size = b.size
        val up = DoubleArray(size)
        val dn = DoubleArray(size)
        for (i in 1 until size) {
            val u = b.h[i] - b.h[i - 1]
            val d = b.l[i - 1] - b.l[i]
            up[i] = if (u > d && u > 0) u else 0.0
            dn[i] = if (d > u && d > 0) d else 0.0
        }
        val tr = rma(trueRange(b), n)
        val pu = rma(up, n)
        val pd = rma(dn, n)
        val pdi = DoubleArray(size) { if (tr[it].isNaN() || tr[it] == 0.0) Double.NaN else pu[it] / tr[it] * 100 }
        val mdi = DoubleArray(size) { if (tr[it].isNaN() || tr[it] == 0.0) Double.NaN else pd[it] / tr[it] * 100 }
        val dx = DoubleArray(size) { val s = pdi[it] + mdi[it]; if (s.isNaN() || s == 0.0) Double.NaN else abs(pdi[it] - mdi[it]) / s * 100 }
        return Triple(pdi, mdi, rma(dx, adxN))
    }

    /** Rate of change in percent over [n] bars. */
    fun roc(c: DoubleArray, n: Int) = DoubleArray(c.size) { i -> if (i < n || c[i - n] == 0.0) Double.NaN else (c[i] - c[i - n]) / c[i - n] * 100 }

    /** Momentum: price change over [n] bars. */
    fun mtm(c: DoubleArray, n: Int) = DoubleArray(c.size) { i -> if (i < n) Double.NaN else c[i] - c[i - n] }

    /** TRIX: percent change of a triple-smoothed EMA. */
    fun trix(c: DoubleArray, n: Int): DoubleArray {
        val e3 = ema(ema(ema(c, n), n), n)
        return DoubleArray(c.size) { i -> if (i == 0 || e3[i - 1].isNaN() || e3[i - 1] == 0.0) Double.NaN else (e3[i] - e3[i - 1]) / e3[i - 1] * 100 }
    }

    /** Money flow index. */
    fun mfi(b: Bars, n: Int): DoubleArray {
        val tp = typical(b)
        val out = nan(b.size)
        for (i in n until b.size) {
            var pos = 0.0
            var neg = 0.0
            for (j in 0 until n) {
                val k = i - j
                val flow = tp[k] * b.v[k]
                if (tp[k] > tp[k - 1]) pos += flow else if (tp[k] < tp[k - 1]) neg += flow
            }
            out[i] = if (neg == 0.0) 100.0 else 100 - 100 / (1 + pos / neg)
        }
        return out
    }

    /** Parabolic SAR. */
    fun sar(b: Bars, step: Double, maxStep: Double): DoubleArray {
        val out = nan(b.size)
        if (b.size < 2) return out
        var long = b.c[1] >= b.c[0]
        var af = step
        var ep = if (long) b.h[0] else b.l[0]
        var sar = if (long) b.l[0] else b.h[0]
        for (i in 1 until b.size) {
            sar += af * (ep - sar)
            if (long) {
                sar = min(sar, min(b.l[i - 1], if (i > 1) b.l[i - 2] else b.l[i - 1]))
                if (b.l[i] < sar) { long = false; sar = ep; ep = b.l[i]; af = step }
                else if (b.h[i] > ep) { ep = b.h[i]; af = min(af + step, maxStep) }
            } else {
                sar = max(sar, max(b.h[i - 1], if (i > 1) b.h[i - 2] else b.h[i - 1]))
                if (b.h[i] > sar) { long = true; sar = ep; ep = b.h[i]; af = step }
                else if (b.l[i] < ep) { ep = b.l[i]; af = min(af + step, maxStep) }
            }
            out[i] = sar
        }
        return out
    }

    /** Supertrend: the trailing line and its direction (+1 up, −1 down). */
    fun supertrend(b: Bars, n: Int, mult: Double): Pair<DoubleArray, IntArray> {
        val a = atr(b, n)
        val line = nan(b.size)
        val dir = IntArray(b.size)
        var upper = Double.NaN
        var lower = Double.NaN
        var d = 1
        for (i in b.indices()) {
            if (a[i].isNaN()) continue
            val mid = (b.h[i] + b.l[i]) / 2
            val bu = mid + mult * a[i]
            val bl = mid - mult * a[i]
            val prevClose = if (i > 0) b.c[i - 1] else b.c[i]
            upper = if (upper.isNaN() || bu < upper || prevClose > upper) bu else upper
            lower = if (lower.isNaN() || bl > lower || prevClose < lower) bl else lower
            d = if (d == 1 && b.c[i] < lower) -1 else if (d == -1 && b.c[i] > upper) 1 else d
            line[i] = if (d == 1) lower else upper
            dir[i] = d
        }
        return line to dir
    }

    /** Ichimoku lines. Spans A/B are computed at each bar and drawn [displacement] bars ahead; the lagging span is drawn behind. */
    fun ichimoku(b: Bars, conv: Int, base: Int, spanB: Int): List<DoubleArray> {
        fun mid(n: Int): DoubleArray { val hh = highest(b.h, n); val ll = lowest(b.l, n); return DoubleArray(b.size) { (hh[it] + ll[it]) / 2 } }
        val tenkan = mid(conv)
        val kijun = mid(base)
        val a = DoubleArray(b.size) { (tenkan[it] + kijun[it]) / 2 }
        val bb = mid(spanB)
        return listOf(tenkan, kijun, a, bb, b.c.copyOf())
    }

    fun keltner(b: Bars, n: Int, mult: Double, atrN: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val m = ema(b.c, n)
        val a = atr(b, atrN)
        return Triple(m, DoubleArray(b.size) { m[it] + mult * a[it] }, DoubleArray(b.size) { m[it] - mult * a[it] })
    }

    fun donchian(b: Bars, n: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val hh = highest(b.h, n)
        val ll = lowest(b.l, n)
        return Triple(DoubleArray(b.size) { (hh[it] + ll[it]) / 2 }, hh, ll)
    }

    fun envelope(c: DoubleArray, n: Int, pct: Double): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val m = sma(c, n)
        return Triple(m, DoubleArray(c.size) { m[it] * (1 + pct / 100) }, DoubleArray(c.size) { m[it] * (1 - pct / 100) })
    }

    /**
     * VWAP anchored to a session: each UTC day for intraday bars, each week (Monday) for daily bars
     * and each month for weekly or longer bars.
     */
    fun vwap(b: Bars, intervalMs: Long): DoubleArray {
        val out = nan(b.size)
        var anchor = Long.MIN_VALUE
        var pv = 0.0
        var vol = 0.0
        for (i in b.indices()) {
            val a = sessionAnchor(b.real[i], intervalMs)
            if (a != anchor) { anchor = a; pv = 0.0; vol = 0.0 }
            pv += (b.h[i] + b.l[i] + b.c[i]) / 3 * b.v[i]
            vol += b.v[i]
            out[i] = if (vol > 0) pv / vol else Double.NaN
        }
        return out
    }

    internal fun sessionAnchor(t: Long, intervalMs: Long): Long {
        val day = 86_400_000L
        return when {
            intervalMs < day -> t / day
            intervalMs < 7 * day -> (t / day + 3) / 7 // epoch was a Thursday; weeks start on Monday
            else -> java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).run { timeInMillis = t; get(java.util.Calendar.YEAR) * 12L + get(java.util.Calendar.MONTH) }
        }
    }

    /** Heikin-Ashi candles as (open, high, low, close). */
    fun heikinAshi(b: Bars): List<DoubleArray> {
        val n = b.size
        val ho = DoubleArray(n)
        val hc = DoubleArray(n)
        val hh = DoubleArray(n)
        val hl = DoubleArray(n)
        for (i in 0 until n) {
            hc[i] = (b.o[i] + b.h[i] + b.l[i] + b.c[i]) / 4
            ho[i] = if (i == 0) (b.o[0] + b.c[0]) / 2 else (ho[i - 1] + hc[i - 1]) / 2
            hh[i] = max(b.h[i], max(ho[i], hc[i]))
            hl[i] = min(b.l[i], min(ho[i], hc[i]))
        }
        return listOf(ho, hh, hl, hc)
    }

    /** Aggressive buy minus sell value per bar, from taker-buy quote volume (NaN where unpublished). */
    fun takerDelta(b: Bars) = DoubleArray(b.size) { val tb = b.tbq[it]; if (tb.isNaN()) Double.NaN else 2 * tb - b.qv[it] }

    /** Running sum of [x], skipping NaN values. */
    fun cumulative(x: DoubleArray): DoubleArray {
        val out = nan(x.size)
        var s = 0.0
        var any = false
        for (i in x.indices) { if (!x[i].isNaN()) { s += x[i]; any = true }; if (any) out[i] = s }
        return out
    }

    private fun Bars.indices() = 0 until size
}
