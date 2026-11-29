package com.nazmiefearmutcu.flowmap.mobile.ui.pro

import androidx.compose.ui.graphics.Color
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.data.pro.IndicatorConfig
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.TA
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import java.util.Locale

enum class PlotKind { LINE, STEP, DOTS, HIST, COLUMNS }

/**
 * One drawn series. [signs] colours a bar or point: +1 uses [color], −1 uses [altColor]. [shift]
 * draws value i at bar i + shift (Ichimoku's leading and lagging spans).
 */
class Plot(
    val name: String,
    val values: DoubleArray,
    val color: Color,
    val kind: PlotKind = PlotKind.LINE,
    val shift: Int = 0,
    val width: Float = 1.5f,
    val signs: IntArray? = null,
    val altColor: Color? = null,
    /** False for helper series that are drawn but not listed in the legend. */
    val inLegend: Boolean = true,
)

/** A filled area between two plots; with [altColor], the fill colour follows which plot is on top. */
class Band(val upper: Int, val lower: Int, val color: Color, val altColor: Color? = null)

class IndicatorOutput(
    val title: String,
    val plots: List<Plot>,
    val bands: List<Band> = emptyList(),
    /** Horizontal reference levels (RSI 30/70 …). */
    val levels: List<Double> = emptyList(),
    /** Fixed value range of the pane; null fits the visible values. */
    val range: Pair<Double, Double>? = null,
    val format: (Double) -> String = { Fmt.compact(it, 2) },
)

class Param(val label: String, val default: Double, val min: Double, val max: Double, val step: Double = 1.0, val decimals: Int = 0)

/** Inputs besides candles; [quote] names the volume currency (USDT for perpetuals, USD for stocks). */
class IndCtx(val intervalMs: Long, val oi: List<OiPoint>, val quote: String = "USDT")

class IndicatorDef(
    val id: String,
    val short: String,
    val name: String,
    val description: String,
    val pane: Boolean,
    val params: List<Param>,
    val compute: (Bars, List<Double>, IndCtx) -> IndicatorOutput,
) {
    fun defaults() = IndicatorConfig(id, params.map { it.default })
}

/** Line colours shared by indicators, distinguishable on dark and light themes. */
object IndColors {
    val c1 = Color(0xFFF0B90B)
    val c2 = Color(0xFFE056C8)
    val c3 = Color(0xFF8E6CF6)
    val c4 = Color(0xFF29B6F6)
    val c5 = Color(0xFFFF8A3D)
    val all = listOf(c1, c2, c3, c4, c5)
}

private fun d(v: Double, n: Int = 2) = String.format(Locale.US, "%.${n}f", v)
private fun i(v: Double) = v.toInt()
private fun priceFmt(v: Double) = Fmt.price(v)

private fun maFamily(id: String, short: String, name: String, desc: String, f: (DoubleArray, Int) -> DoubleArray) = IndicatorDef(
    id, short, name, desc, false,
    listOf(Param("Line 1", 7.0, 0.0, 500.0), Param("Line 2", 25.0, 0.0, 500.0), Param("Line 3", 99.0, 0.0, 500.0), Param("Line 4", 0.0, 0.0, 500.0), Param("Line 5", 0.0, 0.0, 500.0)),
) { b, p, _ ->
    val plots = p.mapIndexedNotNull { k, period -> if (period >= 1) Plot("$short${i(period)}", f(b.c, i(period)), IndColors.all[k % 5]) else null }
    IndicatorOutput(short, plots, format = ::priceFmt)
}

/** Every indicator FlowMap draws, in menu order. */
object IndicatorDefs {
    val overlays: List<IndicatorDef> = listOf(
        maFamily("MA", "MA", "Moving average", "Simple average of closes over each period", TA::sma),
        maFamily("EMA", "EMA", "Exponential moving average", "Average that weighs recent closes more", TA::ema),
        maFamily("WMA", "WMA", "Weighted moving average", "Linearly weighted average of closes", TA::wma),
        IndicatorDef("BOLL", "BOLL", "Bollinger bands", "Average ± standard deviations", false, listOf(Param("Period", 20.0, 2.0, 300.0), Param("Width", 2.0, 0.5, 5.0, 0.1, 1))) { b, p, _ ->
            val (m, u, l) = TA.boll(b.c, i(p[0]), p[1])
            IndicatorOutput("BOLL(${i(p[0])},${d(p[1], 1)})", listOf(Plot("MID", m, IndColors.c1), Plot("UP", u, IndColors.c2), Plot("DN", l, IndColors.c3)), listOf(Band(1, 2, IndColors.c3.copy(alpha = 0.06f))), format = ::priceFmt)
        },
        IndicatorDef("VWAP", "VWAP", "VWAP", "Volume-weighted average price, reset each session (day, week or month)", false, emptyList()) { b, _, ctx ->
            IndicatorOutput("VWAP", listOf(Plot("VWAP", TA.vwap(b, ctx.intervalMs), IndColors.c4, width = 1.8f)), format = ::priceFmt)
        },
        IndicatorDef("SAR", "SAR", "Parabolic SAR", "Trailing stop-and-reverse points", false, listOf(Param("Step", 0.02, 0.005, 0.2, 0.005, 3), Param("Max", 0.2, 0.05, 1.0, 0.01, 2))) { b, p, _ ->
            val s = TA.sar(b, p[0], p[1])
            val signs = IntArray(b.size) { if (s[it] <= b.c[it]) 1 else -1 }
            IndicatorOutput("SAR(${d(p[0], 3)},${d(p[1])})", listOf(Plot("SAR", s, Fm.buy, PlotKind.DOTS, signs = signs, altColor = Fm.sell)), format = ::priceFmt)
        },
        IndicatorDef("ST", "SUPER", "Supertrend", "ATR-based trailing trend line", false, listOf(Param("ATR period", 10.0, 1.0, 100.0), Param("Multiplier", 3.0, 0.5, 10.0, 0.1, 1))) { b, p, _ ->
            val (line, dir) = TA.supertrend(b, i(p[0]), p[1])
            IndicatorOutput("SUPER(${i(p[0])},${d(p[1], 1)})", listOf(Plot("ST", line, Fm.buy, PlotKind.STEP, width = 2f, signs = dir, altColor = Fm.sell)), format = ::priceFmt)
        },
        IndicatorDef("ICHI", "ICHIMOKU", "Ichimoku cloud", "Conversion, base, leading spans and lagging span", false,
            listOf(Param("Conversion", 9.0, 1.0, 100.0), Param("Base", 26.0, 1.0, 200.0), Param("Span B", 52.0, 1.0, 300.0), Param("Displacement", 26.0, 1.0, 200.0))) { b, p, _ ->
            val (t, k, a, bb, lag) = TA.ichimoku(b, i(p[0]), i(p[1]), i(p[2]))
            val disp = i(p[3]) - 1
            IndicatorOutput(
                "ICHIMOKU(${i(p[0])},${i(p[1])},${i(p[2])})",
                listOf(
                    Plot("TENKAN", t, IndColors.c4), Plot("KIJUN", k, IndColors.c2),
                    Plot("SPAN A", a, Fm.buy.copy(alpha = 0.8f), shift = disp, width = 1f), Plot("SPAN B", bb, Fm.sell.copy(alpha = 0.8f), shift = disp, width = 1f),
                    Plot("LAG", lag, IndColors.c1.copy(alpha = 0.8f), shift = -disp, width = 1f),
                ),
                listOf(Band(2, 3, Fm.buy.copy(alpha = 0.12f), Fm.sell.copy(alpha = 0.12f))), format = ::priceFmt,
            )
        },
        IndicatorDef("KC", "KC", "Keltner channel", "EMA ± ATR multiples", false, listOf(Param("Period", 20.0, 2.0, 300.0), Param("Multiplier", 2.0, 0.5, 6.0, 0.1, 1), Param("ATR period", 10.0, 1.0, 100.0))) { b, p, _ ->
            val (m, u, l) = TA.keltner(b, i(p[0]), p[1], i(p[2]))
            IndicatorOutput("KC(${i(p[0])},${d(p[1], 1)})", listOf(Plot("MID", m, IndColors.c4), Plot("UP", u, IndColors.c5), Plot("DN", l, IndColors.c5)), listOf(Band(1, 2, IndColors.c5.copy(alpha = 0.05f))), format = ::priceFmt)
        },
        IndicatorDef("DC", "DC", "Donchian channel", "Highest high and lowest low of the period", false, listOf(Param("Period", 20.0, 2.0, 300.0))) { b, p, _ ->
            val (m, u, l) = TA.donchian(b, i(p[0]))
            IndicatorOutput("DC(${i(p[0])})", listOf(Plot("MID", m, IndColors.c3), Plot("UP", u, IndColors.c4), Plot("DN", l, IndColors.c4)), listOf(Band(1, 2, IndColors.c4.copy(alpha = 0.05f))), format = ::priceFmt)
        },
        IndicatorDef("ENV", "ENV", "Envelope", "Moving average ± a fixed percentage", false, listOf(Param("Period", 20.0, 2.0, 300.0), Param("Percent", 2.5, 0.1, 20.0, 0.1, 1))) { b, p, _ ->
            val (m, u, l) = TA.envelope(b.c, i(p[0]), p[1])
            IndicatorOutput("ENV(${i(p[0])},${d(p[1], 1)}%)", listOf(Plot("MID", m, IndColors.c1), Plot("UP", u, IndColors.c2), Plot("DN", l, IndColors.c2)), format = ::priceFmt)
        },
    )

    val panes: List<IndicatorDef> = listOf(
        IndicatorDef("VOL", "VOL", "Volume", "Traded value per candle with its moving averages", true, listOf(Param("MA 1", 5.0, 0.0, 200.0), Param("MA 2", 10.0, 0.0, 200.0))) { b, p, ctx ->
            val signs = IntArray(b.size) { if (b.c[it] >= b.o[it]) 1 else -1 }
            val plots = arrayListOf(Plot("VOL", b.qv, Fm.buy.copy(alpha = 0.7f), PlotKind.COLUMNS, signs = signs, altColor = Fm.sell.copy(alpha = 0.7f)))
            if (p[0] >= 1) plots += Plot("MA${i(p[0])}", TA.sma(b.qv, i(p[0])), IndColors.c1)
            if (p[1] >= 1) plots += Plot("MA${i(p[1])}", TA.sma(b.qv, i(p[1])), IndColors.c2)
            IndicatorOutput("VOL(${ctx.quote})", plots, format = { Fmt.compact(it) })
        },
        IndicatorDef("MACD", "MACD", "MACD", "Difference of two EMAs, its signal line and histogram", true, listOf(Param("Fast", 12.0, 2.0, 200.0), Param("Slow", 26.0, 2.0, 400.0), Param("Signal", 9.0, 1.0, 100.0))) { b, p, _ ->
            val (dif, dea, h) = TA.macd(b.c, i(p[0]), i(p[1]), i(p[2]))
            IndicatorOutput("MACD(${i(p[0])},${i(p[1])},${i(p[2])})", listOf(Plot("MACD", h, Fm.buy, PlotKind.HIST, altColor = Fm.sell), Plot("DIF", dif, IndColors.c1), Plot("DEA", dea, IndColors.c2)), format = { Fmt.compact(it, 4) })
        },
        IndicatorDef("RSI", "RSI", "Relative strength index", "Speed of price moves on a 0–100 scale", true, listOf(Param("Line 1", 6.0, 0.0, 200.0), Param("Line 2", 12.0, 0.0, 200.0), Param("Line 3", 24.0, 0.0, 200.0))) { b, p, _ ->
            val plots = p.mapIndexedNotNull { k, n -> if (n >= 1) Plot("RSI${i(n)}", TA.rsi(b.c, i(n)), IndColors.all[k]) else null }
            IndicatorOutput("RSI", plots, levels = listOf(30.0, 70.0), range = 0.0 to 100.0, format = { d(it) })
        },
        IndicatorDef("KDJ", "KDJ", "KDJ", "Stochastic oscillator with K, D and J lines", true, listOf(Param("Period", 9.0, 2.0, 200.0), Param("K smooth", 3.0, 1.0, 50.0), Param("D smooth", 3.0, 1.0, 50.0))) { b, p, _ ->
            val (k, dd, j) = TA.kdj(b, i(p[0]), i(p[1]), i(p[2]))
            IndicatorOutput("KDJ(${i(p[0])},${i(p[1])},${i(p[2])})", listOf(Plot("K", k, IndColors.c1), Plot("D", dd, IndColors.c2), Plot("J", j, IndColors.c3)), levels = listOf(20.0, 80.0), format = { d(it) })
        },
        IndicatorDef("STOCHRSI", "StochRSI", "Stochastic RSI", "Stochastic applied to RSI", true, listOf(Param("RSI", 14.0, 2.0, 200.0), Param("Stoch", 14.0, 2.0, 200.0), Param("%K", 3.0, 1.0, 50.0), Param("%D", 3.0, 1.0, 50.0))) { b, p, _ ->
            val (k, dd) = TA.stochRsi(b.c, i(p[0]), i(p[1]), i(p[2]), i(p[3]))
            IndicatorOutput("StochRSI(${i(p[0])},${i(p[1])},${i(p[2])},${i(p[3])})", listOf(Plot("%K", k, IndColors.c1), Plot("%D", dd, IndColors.c2)), levels = listOf(20.0, 80.0), range = 0.0 to 100.0, format = { d(it) })
        },
        IndicatorDef("WR", "WR", "Williams %R", "Close relative to the period's range (0 = at the high)", true, listOf(Param("Line 1", 14.0, 0.0, 200.0), Param("Line 2", 6.0, 0.0, 200.0))) { b, p, _ ->
            val plots = p.mapIndexedNotNull { k, n -> if (n >= 1) Plot("WR${i(n)}", TA.wr(b, i(n)), IndColors.all[k]) else null }
            IndicatorOutput("WR", plots, levels = listOf(20.0, 80.0), range = 0.0 to 100.0, format = { d(it) })
        },
        IndicatorDef("OBV", "OBV", "On-balance volume", "Running total of volume signed by close direction", true, listOf(Param("MA", 30.0, 0.0, 300.0))) { b, p, _ ->
            val o = TA.obv(b)
            val plots = arrayListOf(Plot("OBV", o, IndColors.c1))
            if (p[0] >= 1) plots += Plot("MA${i(p[0])}", TA.sma(o, i(p[0])), IndColors.c2)
            IndicatorOutput("OBV", plots, format = { Fmt.compact(it) })
        },
        IndicatorDef("CCI", "CCI", "Commodity channel index", "Deviation of typical price from its average", true, listOf(Param("Period", 20.0, 2.0, 300.0))) { b, p, _ ->
            IndicatorOutput("CCI(${i(p[0])})", listOf(Plot("CCI", TA.cci(b, i(p[0])), IndColors.c4)), levels = listOf(-100.0, 100.0), format = { d(it) })
        },
        IndicatorDef("ATR", "ATR", "Average true range", "Average size of each candle's range, including gaps", true, listOf(Param("Period", 14.0, 1.0, 300.0))) { b, p, _ ->
            IndicatorOutput("ATR(${i(p[0])})", listOf(Plot("ATR", TA.atr(b, i(p[0])), IndColors.c5)), format = ::priceFmt)
        },
        IndicatorDef("DMI", "DMI", "Directional movement", "+DI, −DI and ADX trend strength", true, listOf(Param("DI period", 14.0, 2.0, 200.0), Param("ADX period", 6.0, 1.0, 200.0))) { b, p, _ ->
            val (pdi, mdi, adx) = TA.dmi(b, i(p[0]), i(p[1]))
            IndicatorOutput("DMI(${i(p[0])},${i(p[1])})", listOf(Plot("PDI", pdi, Fm.buy), Plot("MDI", mdi, Fm.sell), Plot("ADX", adx, IndColors.c1)), format = { d(it) })
        },
        IndicatorDef("ROC", "ROC", "Rate of change", "Percent change over the period", true, listOf(Param("Period", 12.0, 1.0, 300.0), Param("MA", 6.0, 0.0, 100.0))) { b, p, _ ->
            val r = TA.roc(b.c, i(p[0]))
            val plots = arrayListOf(Plot("ROC", r, IndColors.c1))
            if (p[1] >= 1) plots += Plot("MA${i(p[1])}", TA.sma(r, i(p[1])), IndColors.c2)
            IndicatorOutput("ROC(${i(p[0])})", plots, levels = listOf(0.0), format = { d(it) + "%" })
        },
        IndicatorDef("MTM", "MTM", "Momentum", "Price change over the period", true, listOf(Param("Period", 12.0, 1.0, 300.0), Param("MA", 6.0, 0.0, 100.0))) { b, p, _ ->
            val m = TA.mtm(b.c, i(p[0]))
            val plots = arrayListOf(Plot("MTM", m, IndColors.c1))
            if (p[1] >= 1) plots += Plot("MA${i(p[1])}", TA.sma(m, i(p[1])), IndColors.c2)
            IndicatorOutput("MTM(${i(p[0])})", plots, levels = listOf(0.0), format = ::priceFmt)
        },
        IndicatorDef("TRIX", "TRIX", "TRIX", "Rate of change of a triple-smoothed EMA", true, listOf(Param("Period", 12.0, 2.0, 200.0), Param("Signal", 9.0, 1.0, 100.0))) { b, p, _ ->
            val t = TA.trix(b.c, i(p[0]))
            IndicatorOutput("TRIX(${i(p[0])},${i(p[1])})", listOf(Plot("TRIX", t, IndColors.c1), Plot("MA", TA.sma(t, i(p[1])), IndColors.c2)), levels = listOf(0.0), format = { d(it, 4) })
        },
        IndicatorDef("MFI", "MFI", "Money flow index", "Volume-weighted RSI on typical price", true, listOf(Param("Period", 14.0, 2.0, 200.0))) { b, p, _ ->
            IndicatorOutput("MFI(${i(p[0])})", listOf(Plot("MFI", TA.mfi(b, i(p[0])), IndColors.c3)), levels = listOf(20.0, 80.0), range = 0.0 to 100.0, format = { d(it) })
        },
        IndicatorDef("DELTA", "DELTA", "Taker volume delta", "Aggressive buy minus sell value per candle, with its running total (Binance only)", true, emptyList()) { b, _, _ ->
            val delta = TA.takerDelta(b)
            val signs = IntArray(b.size) { if ((delta[it].takeIf { v -> !v.isNaN() } ?: 0.0) >= 0) 1 else -1 }
            IndicatorOutput("DELTA", listOf(Plot("Δ", delta, Fm.buy.copy(alpha = 0.75f), PlotKind.COLUMNS, signs = signs, altColor = Fm.sell.copy(alpha = 0.75f))), levels = listOf(0.0), format = { Fmt.compact(it) })
        },
        IndicatorDef("CVD", "CVD", "Cumulative volume delta", "Running total of taker buy minus sell value over the loaded candles (Binance only)", true, emptyList()) { b, _, _ ->
            IndicatorOutput("CVD", listOf(Plot("CVD", TA.cumulative(TA.takerDelta(b)), IndColors.c4, width = 1.8f)), format = { Fmt.compact(it) })
        },
        IndicatorDef("OI", "OI", "Open interest", "Open contracts valued in USD, at the venue's statistics interval (about 30 days kept)", true, emptyList()) { b, _, ctx ->
            IndicatorOutput("OI(USD)", listOf(Plot("OI", alignOi(b, ctx.oi), IndColors.c4, PlotKind.STEP, width = 1.8f)), format = { Fmt.compact(it) })
        },
    )

    val all: List<IndicatorDef> = overlays + panes
    private val byId = all.associateBy { it.id }
    fun get(id: String): IndicatorDef? = byId[id]

    /** Last open-interest value at or before each candle's open; NaN before coverage. */
    fun alignOi(b: Bars, oi: List<OiPoint>): DoubleArray {
        val out = DoubleArray(b.size) { Double.NaN }
        if (oi.isEmpty()) return out
        var j = 0
        for (k in 0 until b.size) {
            val t = b.t[k]
            while (j + 1 < oi.size && oi[j + 1].t <= t) j++
            if (oi[j].t <= t) out[k] = oi[j].usd
        }
        return out
    }
}

/** Turkish names, descriptions and parameter labels of the indicators (English is kept in the definitions). */
private object IndicatorTr {
    val names = mapOf(
        "MA" to "Hareketli ortalama", "EMA" to "Üstel hareketli ortalama", "WMA" to "Ağırlıklı hareketli ortalama", "BOLL" to "Bollinger bantları",
        "VWAP" to "VWAP", "SAR" to "Parabolik SAR", "ST" to "Supertrend", "ICHI" to "Ichimoku bulutu", "KC" to "Keltner kanalı", "DC" to "Donchian kanalı",
        "ENV" to "Zarf", "VOL" to "Hacim", "MACD" to "MACD", "RSI" to "Göreceli güç endeksi", "KDJ" to "KDJ", "STOCHRSI" to "Stokastik RSI",
        "WR" to "Williams %R", "OBV" to "Denge hacmi (OBV)", "CCI" to "Emtia kanal endeksi", "ATR" to "Ortalama gerçek aralık", "DMI" to "Yönsel hareket",
        "ROC" to "Değişim oranı", "MTM" to "Momentum", "TRIX" to "TRIX", "MFI" to "Para akışı endeksi", "DELTA" to "Agresif hacim farkı",
        "CVD" to "Kümülatif hacim farkı", "OI" to "Açık pozisyon",
    )
    val descriptions = mapOf(
        "MA" to "Her dönemdeki kapanışların basit ortalaması",
        "EMA" to "Son kapanışlara daha çok ağırlık veren ortalama",
        "WMA" to "Kapanışların doğrusal ağırlıklı ortalaması",
        "BOLL" to "Ortalama ± standart sapma",
        "VWAP" to "Hacim ağırlıklı ortalama fiyat; her seansta (gün, hafta ya da ay) sıfırlanır",
        "SAR" to "Takip eden dur-ve-dön noktaları",
        "ST" to "ATR tabanlı takip eden trend çizgisi",
        "ICHI" to "Dönüşüm, baz, öncü açıklıklar ve gecikmeli açıklık",
        "KC" to "EMA ± ATR katları",
        "DC" to "Dönemin en yüksek ve en düşük değeri",
        "ENV" to "Hareketli ortalama ± sabit yüzde",
        "VOL" to "Mum başına işlem değeri ve hareketli ortalamaları",
        "MACD" to "İki EMA farkı, sinyal çizgisi ve histogram",
        "RSI" to "Fiyat hareketlerinin hızı, 0–100 ölçeğinde",
        "KDJ" to "K, D ve J çizgili stokastik osilatör",
        "STOCHRSI" to "RSI'ya uygulanan stokastik",
        "WR" to "Kapanışın dönem aralığındaki yeri (0 = en yüksekte)",
        "OBV" to "Kapanış yönüne göre işaretlenmiş hacmin birikimli toplamı",
        "CCI" to "Tipik fiyatın ortalamasından sapması",
        "ATR" to "Boşluklar dahil her mumun aralığının ortalaması",
        "DMI" to "+DI, −DI ve ADX trend gücü",
        "ROC" to "Dönem boyunca yüzde değişim",
        "MTM" to "Dönem boyunca fiyat değişimi",
        "TRIX" to "Üçlü düzleştirilmiş EMA'nın değişim oranı",
        "MFI" to "Tipik fiyat üzerinde hacim ağırlıklı RSI",
        "DELTA" to "Mum başına agresif alış eksi satış değeri (yalnızca Binance)",
        "CVD" to "Yüklenen mumlar boyunca agresif alış eksi satış değerinin birikimli toplamı (yalnızca Binance)",
        "OI" to "USD cinsinden açık kontratlar, borsanın istatistik aralığında (yaklaşık 30 gün tutulur)",
    )
    val params = mapOf(
        "Line 1" to "Çizgi 1", "Line 2" to "Çizgi 2", "Line 3" to "Çizgi 3", "Line 4" to "Çizgi 4", "Line 5" to "Çizgi 5",
        "Period" to "Dönem", "Width" to "Genişlik", "Step" to "Adım", "Max" to "Azami", "ATR period" to "ATR dönemi", "Multiplier" to "Çarpan",
        "Conversion" to "Dönüşüm", "Base" to "Baz", "Span B" to "Açıklık B", "Displacement" to "Kaydırma", "Percent" to "Yüzde",
        "Fast" to "Hızlı", "Slow" to "Yavaş", "Signal" to "Sinyal", "K smooth" to "K düzleştirme", "D smooth" to "D düzleştirme",
        "DI period" to "DI dönemi", "ADX period" to "ADX dönemi",
    )
}

/** The indicator's name in the active language. */
fun IndicatorDef.title(): String = com.nazmiefearmutcu.flowmap.mobile.core.tr(name, IndicatorTr.names[id] ?: name)
fun IndicatorDef.about(): String = com.nazmiefearmutcu.flowmap.mobile.core.tr(description, IndicatorTr.descriptions[id] ?: description)
fun Param.title(): String = com.nazmiefearmutcu.flowmap.mobile.core.tr(label, IndicatorTr.params[label] ?: label)
