package com.nazmiefearmutcu.flowmap.mobile.ui.pro

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.DragClaim
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.lowerBound
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.onColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class DrawTool(private val labelEn: String, val points: Int) {
    TREND("Trend line", 2),
    RAY("Ray", 2),
    EXTENDED("Extended line", 2),
    ARROW("Arrow", 2),
    HLINE("Horizontal line", 1),
    HRAY("Horizontal ray", 1),
    VLINE("Vertical line", 1),
    CHANNEL("Parallel channel", 3),
    RECT("Rectangle", 2),
    FIB("Fib retracement", 2),
    PRICE_RANGE("Price range", 2),
    DATE_PRICE("Date & price range", 2),
    TEXT("Text note", 1);


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { TREND -> "Trend çizgisi"; RAY -> "Işın"; EXTENDED -> "Uzatılmış çizgi"; ARROW -> "Ok"; HLINE -> "Yatay çizgi"; HRAY -> "Yatay ışın"; VLINE -> "Dikey çizgi"; CHANNEL -> "Paralel kanal"; RECT -> "Dikdörtgen"; FIB -> "Fibonacci düzeltmesi"; PRICE_RANGE -> "Fiyat aralığı"; DATE_PRICE -> "Tarih ve fiyat aralığı"; TEXT -> "Metin notu" })
}

enum class LineDash(private val labelEn: String) { SOLID("Solid"), DASHED("Dashed"), DOTTED("Dotted");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { SOLID -> "Düz"; DASHED -> "Kesik"; DOTTED -> "Noktalı" })
}

/** A point of a drawing, anchored to a time and a price (never to the screen). */
data class DPoint(val t: Long, val p: Double)

data class Drawing(
    val id: Long,
    val tool: DrawTool,
    val pts: List<DPoint>,
    val color: Int,
    val width: Float = 2f,
    val dash: LineDash = LineDash.SOLID,
    val text: String = "",
    val locked: Boolean = false,
)

val drawColors = listOf(
    Color(0xFF29B6F6), Color(0xFFF0B90B), Color(0xFFE056C8), Color(0xFF2EBD85), Color(0xFFF6465D), Color(0xFFFF8A3D), Color(0xFF8E6CF6), Color(0xFF9AA4BF),
)

val fibLevels = doubleArrayOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0, 1.618)

/** Drawings of each symbol, persisted on the device. */
class DrawingStore(private val prefs: SharedPreferences) {
    private val _items = MutableStateFlow<List<Drawing>>(emptyList())
    val items: StateFlow<List<Drawing>> = _items.asStateFlow()
    var symbol: String = ""
        private set

    fun load(sym: String) {
        if (sym == symbol) return
        symbol = sym
        _items.value = decode(prefs.getString("draw.$sym", null))
    }

    private fun save() { prefs.edit().putString("draw.$symbol", encode(_items.value)).apply() }
    fun add(d: Drawing) { _items.value = _items.value + d; save() }
    fun update(d: Drawing) { _items.value = _items.value.map { if (it.id == d.id) d else it }; save() }
    fun remove(id: Long) { _items.value = _items.value.filterNot { it.id == id }; save() }
    fun clear() { _items.value = emptyList(); save() }
    fun lockAll(lock: Boolean) { _items.value = _items.value.map { it.copy(locked = lock) }; save() }
    /** Replaces the list without saving (live preview while dragging). */
    fun preview(d: Drawing) { _items.value = _items.value.map { if (it.id == d.id) d else it } }
    fun commit() = save()

    companion object {
        fun encode(list: List<Drawing>): String = JSONArray(list.map { d ->
            JSONObject().put("id", d.id).put("tool", d.tool.name).put("c", d.color).put("w", d.width.toDouble()).put("dash", d.dash.name)
                .put("txt", d.text).put("lock", d.locked)
                .put("pts", JSONArray(d.pts.map { JSONArray().put(it.t).put(it.p) }))
        }).toString()

        fun decode(s: String?): List<Drawing> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(s)
                List(a.length()) { i ->
                    val o = a.getJSONObject(i)
                    val pa = o.getJSONArray("pts")
                    Drawing(
                        id = o.getLong("id"),
                        tool = DrawTool.valueOf(o.getString("tool")),
                        pts = List(pa.length()) { k -> pa.getJSONArray(k).let { DPoint(it.getLong(0), it.getDouble(1)) } },
                        color = o.getInt("c"),
                        width = o.optDouble("w", 2.0).toFloat(),
                        dash = runCatching { LineDash.valueOf(o.optString("dash")) }.getOrDefault(LineDash.SOLID),
                        text = o.optString("txt"),
                        locked = o.optBoolean("lock"),
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/**
 * Geometry shared by drawing, hit-testing and dragging. Bars are drawn at their centre. Points hold
 * wall-clock times; [toAxis] places them on the chart's time axis (which cuts closed hours out of
 * stock charts), so a drawing stays put however the axis is laid out.
 */
class DrawGeom(val vp: ChartViewport, val halfBar: Long, val toAxis: (Long) -> Long = { it }) {
    fun x(p: DPoint) = vp.xToPx((toAxis(p.t) + halfBar).toDouble())
    fun y(p: DPoint) = vp.yToPx(p.p)
    fun pt(p: DPoint) = Offset(x(p), y(p))

    /** Pixel offset of a channel's parallel line from its base line. */
    fun channelOffset(d: Drawing): Float {
        if (d.pts.size < 3) return 0f
        val a = pt(d.pts[0]); val b = pt(d.pts[1]); val c = pt(d.pts[2])
        val yOnLine = if (abs(b.x - a.x) < 1e-3f) a.y else a.y + (c.x - a.x) / (b.x - a.x) * (b.y - a.y)
        return c.y - yOnLine
    }

    /** Where the channel's third-point handle is drawn: the middle of the parallel line. */
    fun channelHandle(d: Drawing): Offset {
        val a = pt(d.pts[0]); val b = pt(d.pts[1]); val off = channelOffset(d)
        return Offset((a.x + b.x) / 2, (a.y + b.y) / 2 + off)
    }

    fun handles(d: Drawing): List<Offset> = when (d.tool) {
        DrawTool.CHANNEL -> listOf(pt(d.pts[0]), pt(d.pts[1]), channelHandle(d))
        else -> d.pts.map { pt(it) }
    }
}

private fun segDist(p: Offset, a: Offset, b: Offset, ray: Boolean = false, line: Boolean = false): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 < 1e-6f) return (p - a).getDistance()
    var t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2
    if (!line) t = if (ray) max(0f, t) else t.coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Which part of a drawing is under [p]: a handle index, or -1 for the body; null for none. */
fun hitTest(d: Drawing, g: DrawGeom, p: Offset, tol: Float, w: Float, h: Float, selected: Boolean): Int? {
    if (selected) g.handles(d).forEachIndexed { i, hp -> if ((hp - p).getDistance() <= tol * 1.3f) return i }
    val pts = d.pts.map { g.pt(it) }
    val a = pts[0]
    val b = pts.getOrElse(1) { a }
    val hit = when (d.tool) {
        DrawTool.TREND, DrawTool.ARROW -> segDist(p, a, b) <= tol
        DrawTool.RAY -> segDist(p, a, b, ray = true) <= tol
        DrawTool.EXTENDED -> segDist(p, a, b, line = true) <= tol
        DrawTool.HLINE -> abs(p.y - a.y) <= tol
        DrawTool.HRAY -> abs(p.y - a.y) <= tol && p.x >= a.x - tol
        DrawTool.VLINE -> abs(p.x - a.x) <= tol
        DrawTool.CHANNEL -> {
            val off = g.channelOffset(d)
            segDist(p, a, b) <= tol || segDist(p, a + Offset(0f, off), b + Offset(0f, off)) <= tol ||
                inQuad(p, a, b, b + Offset(0f, off), a + Offset(0f, off))
        }
        DrawTool.RECT, DrawTool.PRICE_RANGE, DrawTool.DATE_PRICE -> {
            val r = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
            r.inflate(tol).contains(p)
        }
        DrawTool.FIB -> {
            val x0 = min(a.x, b.x) - tol
            val x1 = max(a.x, b.x) + tol
            p.x in x0..x1 && fibLevels.any { l -> abs(p.y - g.vp.yToPx(d.pts[1].p + (d.pts[0].p - d.pts[1].p) * l)) <= tol }
        }
        DrawTool.TEXT -> Rect(a.x - tol, a.y - 48f - tol, a.x + 220f, a.y + tol).contains(p)
    }
    return if (hit) -1 else null
}

private fun inQuad(p: Offset, a: Offset, b: Offset, c: Offset, d: Offset): Boolean {
    fun side(p1: Offset, p2: Offset) = (p2.x - p1.x) * (p.y - p1.y) - (p2.y - p1.y) * (p.x - p1.x)
    val s = listOf(side(a, b), side(b, c), side(c, d), side(d, a))
    return s.all { it >= 0 } || s.all { it <= 0 }
}

/** Extends the line a→b to the plot edges; [both] extends backwards too (otherwise it is a ray from a). */
private fun extend(a: Offset, b: Offset, w: Float, h: Float, both: Boolean): Pair<Offset, Offset> {
    val dx = b.x - a.x
    val dy = b.y - a.y
    if (abs(dx) < 1e-4f && abs(dy) < 1e-4f) return a to b
    val big = 4 * (w + h) / max(1f, hypot(dx, dy))
    val end = Offset(a.x + dx * big, a.y + dy * big)
    val start = if (both) Offset(a.x - dx * big, a.y - dy * big) else a
    return start to end
}

private fun dashOf(d: LineDash, scale: Float): PathEffect? = when (d) {
    LineDash.SOLID -> null
    LineDash.DASHED -> PathEffect.dashPathEffect(floatArrayOf(10f * scale, 6f * scale))
    LineDash.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(2f * scale, 4f * scale))
}

private val labelStyle = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)

/** Draws [d]; [selected] adds its handles. [intervalMs] counts bars for range tools. */
fun DrawScope.drawDrawing(d: Drawing, g: DrawGeom, selected: Boolean, measurer: TextMeasurer, intervalMs: Long, bg: Color) {
    if (d.pts.isEmpty()) return
    val col = Color(d.color)
    val sw = d.width * density
    val fx = dashOf(d.dash, density)
    val w = size.width
    val h = size.height
    val pts = d.pts.map { g.pt(it) }
    val a = pts[0]
    val b = pts.getOrElse(1) { a }
    fun label(text: String, at: Offset, fill: Color = col, center: Boolean = false) {
        val l = measurer.measure(text, labelStyle.copy(color = onColor(fill)))
        val pad = 3.dp.toPx()
        val left = if (center) at.x - l.size.width / 2f - pad else at.x
        val r = Rect(left, at.y - l.size.height - pad * 2, left + l.size.width + pad * 2, at.y)
        drawRoundRect(fill, r.topLeft, r.size, androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        drawText(l, topLeft = Offset(r.left + pad, r.top + pad))
    }
    when (d.tool) {
        DrawTool.TREND -> drawLine(col, a, b, sw, pathEffect = fx)
        DrawTool.ARROW -> {
            drawLine(col, a, b, sw, pathEffect = fx)
            val ang = kotlin.math.atan2(b.y - a.y, b.x - a.x)
            val len = 12.dp.toPx()
            val path = Path().apply {
                moveTo(b.x, b.y)
                lineTo(b.x - len * kotlin.math.cos(ang - 0.45f), b.y - len * kotlin.math.sin(ang - 0.45f))
                lineTo(b.x - len * kotlin.math.cos(ang + 0.45f), b.y - len * kotlin.math.sin(ang + 0.45f))
                close()
            }
            drawPath(path, col)
        }
        DrawTool.RAY -> extend(a, b, w, h, both = false).let { (s, e) -> drawLine(col, s, e, sw, pathEffect = fx) }
        DrawTool.EXTENDED -> extend(a, b, w, h, both = true).let { (s, e) -> drawLine(col, s, e, sw, pathEffect = fx) }
        DrawTool.HLINE -> {
            drawLine(col, Offset(0f, a.y), Offset(w, a.y), sw, pathEffect = fx)
            label(Fmt.price(d.pts[0].p), Offset(6.dp.toPx(), a.y - 2.dp.toPx()))
        }
        DrawTool.HRAY -> {
            drawLine(col, a, Offset(w, a.y), sw, pathEffect = fx)
            label(Fmt.price(d.pts[0].p), Offset(a.x + 4.dp.toPx(), a.y - 2.dp.toPx()))
        }
        DrawTool.VLINE -> drawLine(col, Offset(a.x, 0f), Offset(a.x, h), sw, pathEffect = fx)
        DrawTool.CHANNEL -> {
            val off = if (d.pts.size >= 3) g.channelOffset(d) else 0f
            val a2 = a + Offset(0f, off)
            val b2 = b + Offset(0f, off)
            val fill = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(b2.x, b2.y); lineTo(a2.x, a2.y); close() }
            drawPath(fill, col.copy(alpha = 0.10f))
            drawLine(col, a, b, sw, pathEffect = fx)
            drawLine(col, a2, b2, sw, pathEffect = fx)
            drawLine(col.copy(alpha = 0.6f), Offset(a.x, (a.y + a2.y) / 2), Offset(b.x, (b.y + b2.y) / 2), sw * 0.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        }
        DrawTool.RECT -> {
            val tl = Offset(min(a.x, b.x), min(a.y, b.y))
            val sz = Size(abs(b.x - a.x), abs(b.y - a.y))
            drawRect(col.copy(alpha = 0.12f), tl, sz)
            drawRect(col, tl, sz, style = Stroke(sw, pathEffect = fx))
        }
        DrawTool.FIB -> {
            val x0 = min(a.x, b.x)
            val x1 = max(a.x, b.x).coerceAtLeast(x0 + 1f)
            val p1 = d.pts[0].p
            val p2 = d.pts[1].p
            var prevY = Float.NaN
            fibLevels.forEachIndexed { i, l ->
                val price = p2 + (p1 - p2) * l
                val y = g.vp.yToPx(price)
                val c = fibColor(i)
                if (!prevY.isNaN()) drawRect(c.copy(alpha = 0.07f), Offset(x0, min(prevY, y)), Size(x1 - x0, abs(y - prevY)))
                drawLine(c, Offset(x0, y), Offset(x1, y), sw * 0.8f, pathEffect = fx)
                val t = measurer.measure("${String.format(java.util.Locale.US, "%.3f", l)} (${Fmt.price(price)})", labelStyle.copy(color = c))
                drawText(t, topLeft = Offset(x0 + 3.dp.toPx(), y - t.size.height - 1.dp.toPx()))
                prevY = y
            }
            drawLine(col.copy(alpha = 0.5f), a, b, 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        DrawTool.PRICE_RANGE, DrawTool.DATE_PRICE -> {
            val p1 = d.pts[0].p
            val p2 = d.pts[1].p
            val upMove = p2 >= p1
            val c = if (upMove) Color(0xFF2EBD85) else Color(0xFFF6465D)
            val tl = Offset(min(a.x, b.x), min(a.y, b.y))
            val sz = Size(abs(b.x - a.x).coerceAtLeast(2f), abs(b.y - a.y))
            drawRect(c.copy(alpha = 0.14f), tl, sz)
            val mx = (a.x + b.x) / 2
            drawLine(c, Offset(mx, a.y), Offset(mx, b.y), 1.5f * density)
            if (d.tool == DrawTool.DATE_PRICE) drawLine(c, Offset(a.x, (a.y + b.y) / 2), Offset(b.x, (a.y + b.y) / 2), 1.5f * density)
            val dp = p2 - p1
            val pct = if (p1 != 0.0) dp / p1 * 100 else 0.0
            var text = "${if (dp >= 0) "+" else ""}${Fmt.price(dp)} (${Fmt.pct(pct)})"
            if (d.tool == DrawTool.DATE_PRICE) {
                val dt = d.pts[1].t - d.pts[0].t
                val bars = if (intervalMs > 0) (g.toAxis(d.pts[1].t) - g.toAxis(d.pts[0].t)) / intervalMs else 0
                text += tr("  ·  ${bars} bars, ${duration(abs(dt))}", "  ·  ${bars} mum, ${duration(abs(dt))}")
            }
            label(text, Offset(mx, min(a.y, b.y) - 4.dp.toPx()), c, center = true)
        }
        DrawTool.TEXT -> {
            val t = measurer.measure(d.text.ifBlank { tr("Text", "Metin") }, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = col))
            val pad = 4.dp.toPx()
            drawRoundRect(bg.copy(alpha = 0.7f), Offset(a.x, a.y - t.size.height - pad * 2), Size(t.size.width + pad * 2, t.size.height + pad * 2), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            drawText(t, topLeft = Offset(a.x + pad, a.y - t.size.height - pad))
        }
    }
    if (selected) {
        for (hp in g.handles(d)) {
            drawCircle(bg, 7.dp.toPx(), hp)
            drawCircle(col, 7.dp.toPx(), hp, style = Stroke(2.dp.toPx()))
        }
    }
}

private fun fibColor(i: Int): Color = listOf(
    Color(0xFF9AA4BF), Color(0xFFF6465D), Color(0xFFFF8A3D), Color(0xFF2EBD85), Color(0xFF29B6F6), Color(0xFF8E6CF6), Color(0xFF9AA4BF), Color(0xFFE056C8),
)[i % 8]

fun duration(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 60 -> "${m}m"
        m < 1440 -> "${m / 60}h ${m % 60}m"
        else -> "${m / 1440}d ${(m % 1440) / 60}h"
    }
}

/**
 * Drawing state of the chart: the active tool, the selection and the drawing being placed.
 * Points are placed by dragging (press, drag, release) or by tapping twice.
 */
@Stable
class DrawController(val store: DrawingStore) {
    var tool by mutableStateOf<DrawTool?>(null)
    var selected by mutableStateOf<Long?>(null)
    var pending by mutableStateOf<Drawing?>(null)
        private set
    private var awaitingSecond = false
    var hidden by mutableStateOf(false)
    var magnet by mutableStateOf(true)
    /** Keep the tool after placing a drawing (otherwise it returns to the cursor). */
    var stayInMode by mutableStateOf(false)
    var color by mutableStateOf(drawColors[0].toArgb())
    /** Asked to collect text for a new or edited note. */
    var editText by mutableStateOf<Drawing?>(null)

    /** Chart time axis ↔ wall clock (identity for 24/7 markets); set by the chart. */
    var toAxis: (Long) -> Long = { it }
    var toReal: (Long) -> Long = { it }

    fun pickTool(t: DrawTool?) {
        tool = t
        pending = null
        awaitingSecond = false
        if (t != null) selected = null
    }

    fun selectedDrawing(): Drawing? = selected?.let { id -> store.items.value.firstOrNull { it.id == id } }

    /** Snaps a screen point to the bar under it and, with the magnet on, to its nearest O/H/L/C. */
    fun snap(p: Offset, vp: ChartViewport, candles: List<Candle>, intervalMs: Long): DPoint {
        val t = vp.pxToX(p.x)
        var price = vp.pxToY(p.y)
        var barT = Math.floorDiv(t.toLong(), intervalMs) * intervalMs
        val i = candles.lowerBound(barT)
        val c = candles.getOrNull(i)?.takeIf { it.t == barT } ?: candles.getOrNull(i - 1)?.takeIf { t >= it.t && t < it.t + intervalMs }
        if (c != null) {
            barT = c.t
            if (magnet) {
                val best = listOf(c.o, c.h, c.l, c.c).minBy { abs(vp.yToPx(it) - p.y) }
                if (abs(vp.yToPx(best) - p.y) < 36f * 1.5f) price = best
            }
        }
        return DPoint(toReal(barT), price)
    }

    private fun newDrawing(tool: DrawTool, at: DPoint) = Drawing(
        id = System.nanoTime(), tool = tool, pts = List(tool.points.coerceAtMost(2)) { at }, color = color,
    )

    private fun commit(d: Drawing, vp: ChartViewport) {
        var out = d
        if (d.tool == DrawTool.CHANNEL && d.pts.size == 2) {
            val off = (vp.priceMax - vp.priceMin) * 0.08
            out = d.copy(pts = d.pts + DPoint(d.pts[0].t, d.pts[0].p - off))
        }
        store.add(out)
        pending = null
        awaitingSecond = false
        selected = out.id
        if (!stayInMode) tool = null
        if (out.tool == DrawTool.TEXT) editText = out
    }

    /**
     * Offered every touch-down. Returns a claim while placing a drawing or dragging the selected
     * one; otherwise null so the chart pans and zooms as usual.
     */
    fun claim(p: Offset, vp: ChartViewport, candles: List<Candle>, intervalMs: Long, tol: Float): DragClaim? {
        if (hidden) return null
        val t = tool
        if (t != null) {
            val start = snap(p, vp, candles, intervalMs)
            val pend = pending
            if (pend != null && awaitingSecond) {
                pending = pend.copy(pts = listOf(pend.pts[0], start))
                return object : DragClaim {
                    override fun onMove(p: Offset) { pending = pending?.let { it.copy(pts = listOf(it.pts[0], snap(p, vp, candles, intervalMs))) } }
                    override fun onEnd(moved: Boolean) { pending?.let { commit(it, vp) } }
                    override fun onCancel() { pending = pend }
                }
            }
            pending = newDrawing(t, start)
            return object : DragClaim {
                override fun onMove(p: Offset) {
                    val sp = snap(p, vp, candles, intervalMs)
                    pending = pending?.let { if (t.points == 1) it.copy(pts = listOf(sp)) else it.copy(pts = listOf(it.pts[0], sp)) }
                }
                override fun onEnd(moved: Boolean) {
                    val cur = pending ?: return
                    if (t.points == 1 || moved) commit(cur, vp) else awaitingSecond = true
                }
                override fun onCancel() { pending = null; awaitingSecond = false }
            }
        }
        val sel = selectedDrawing() ?: return null
        if (sel.locked) return null
        val g = DrawGeom(vp, intervalMs / 2, toAxis)
        val part = hitTest(sel, g, p, tol, vp.plotW, vp.plotH, selected = true) ?: return null
        val origin = sel
        val startT = vp.pxToX(p.x)
        val startY = p.y
        return object : DragClaim {
            override fun onMove(p: Offset) {
                val moved = if (part >= 0) {
                    val sp = snap(p, vp, candles, intervalMs)
                    val pts = origin.pts.toMutableList()
                    if (origin.tool == DrawTool.CHANNEL && part == 2) {
                        // The third handle sets the channel width: keep its time, move its price.
                        pts[2] = DPoint(pts[2].t, origin.pts[2].p + (vp.pxToY(p.y) - vp.pxToY(startY)))
                    } else pts[part] = sp
                    origin.copy(pts = pts)
                } else {
                    val dt = Math.round((vp.pxToX(p.x) - startT) / intervalMs) * intervalMs
                    origin.copy(pts = origin.pts.map { q -> DPoint(toReal(toAxis(q.t) + dt), vp.pxToY(vp.yToPx(q.p) + (p.y - startY))) })
                }
                store.preview(moved)
            }
            override fun onEnd(moved: Boolean) { store.commit() }
            override fun onCancel() { store.preview(origin); store.commit() }
        }
    }

    /** A tap on the chart: selects the drawing under it. Returns true when the tap was used. */
    fun tap(p: Offset, vp: ChartViewport, intervalMs: Long, tol: Float): Boolean {
        if (hidden || tool != null) return tool != null
        val g = DrawGeom(vp, intervalMs / 2, toAxis)
        val hit = store.items.value.lastOrNull { hitTest(it, g, p, tol, vp.plotW, vp.plotH, selected = it.id == selected) != null }
        if (hit != null) { selected = hit.id; return true }
        if (selected != null) { selected = null; return true }
        return false
    }
}
