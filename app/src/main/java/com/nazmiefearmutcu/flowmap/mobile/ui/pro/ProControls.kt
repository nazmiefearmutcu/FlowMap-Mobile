@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.nazmiefearmutcu.flowmap.mobile.ui.pro

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.data.ChartZone
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartType
import com.nazmiefearmutcu.flowmap.mobile.data.pro.GridMode
import com.nazmiefearmutcu.flowmap.mobile.data.pro.IndicatorConfig
import com.nazmiefearmutcu.flowmap.mobile.data.pro.PriceScale
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProSettings
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ColorStyle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import java.util.Locale

// ── Toolbar ────────────────────────────────────────────────────────────────────────────────────

@Composable
fun ProToolbar(
    s: ProSettings,
    onInterval: (Interval) -> Unit,
    onMore: () -> Unit,
    onIndicators: () -> Unit,
    drawOn: Boolean,
    onDraw: () -> Unit,
    onSettings: () -> Unit,
    onAlert: () -> Unit,
    onShare: () -> Unit,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    onShowHistory: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val shown = s.favorites.sortedBy { it.ms }
        shown.forEach { iv -> IntervalChip(iv.label, iv == s.interval) { onInterval(iv) } }
        IntervalChip(if (s.interval !in shown) "${s.interval.label} ▾" else tr("More ▾", "Daha ▾"), s.interval !in shown, onMore)
        if (onShowHistory != null) IntervalChip(tr("All", "Tümü"), false, onShowHistory)
        Spacer(Modifier.width(6.dp))
        ToolIcon(Icons.Default.Functions, tr("Indicators", "Göstergeler"), false, onIndicators)
        ToolIcon(Icons.Default.Draw, tr("Drawing tools", "Çizim araçları"), drawOn, onDraw)
        ToolIcon(Icons.Default.NotificationsNone, tr("Price alert", "Fiyat alarmı"), false, onAlert)
        ToolIcon(Icons.Default.Share, tr("Share chart", "Grafiği paylaş"), false, onShare)
        ToolIcon(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, tr("Full screen", "Tam ekran"), fullscreen, onFullscreen)
        }
        ToolIcon(Icons.Default.Settings, tr("Chart settings", "Grafik ayarları"), false, onSettings)
    }
}

@Composable
fun IntervalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) Fm.surfaceTop else Color.Transparent)
            .clickable(onClick = onClick).heightIn(min = 34.dp).padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Fm.text else Fm.textDim, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
}

@Composable
fun ToolIcon(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, label, tint = if (active) Fm.cyan else Fm.textDim, modifier = Modifier.size(21.dp))
    }
}

// ── Sheets ─────────────────────────────────────────────────────────────────────────────────────

@Composable
fun FmSheet(onDismiss: () -> Unit, title: String, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fm.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(title, color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
            content()
        }
    }
}

@Composable
fun IntervalSheet(s: ProSettings, intervals: List<Interval> = Interval.chartIntervals, onPick: (Interval) -> Unit, onFavorites: (List<Interval>) -> Unit, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    FmSheet(onDismiss, tr("Interval", "Zaman dilimi")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (editing) tr("Tap to add or remove from the toolbar", "Araç çubuğuna eklemek ya da çıkarmak için dokun") else tr("Tap an interval to show it", "Göstermek için bir zaman dilimine dokun"), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = !editing }) { Text(if (editing) tr("Done", "Tamam") else tr("Edit toolbar", "Araç çubuğunu düzenle"), color = Fm.cyan) }
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            intervals.forEach { iv ->
                val fav = iv in s.favorites
                val sel = iv == s.interval
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) Fm.cyan.copy(alpha = 0.18f) else Fm.surfaceHigh)
                        .border(1.dp, if (sel) Fm.cyan else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable {
                            if (editing) onFavorites(if (fav) s.favorites - iv else s.favorites + iv) else { onPick(iv); onDismiss() }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(iv.label, color = if (sel) Fm.cyan else Fm.text, fontWeight = FontWeight.SemiBold)
                    if (editing) { Spacer(Modifier.width(6.dp)); Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, null, tint = if (fav) Fm.yellow else Fm.textDim, modifier = Modifier.size(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun ChartTypeSheet(current: ChartType, onPick: (ChartType) -> Unit, onDismiss: () -> Unit) {
    FmSheet(onDismiss, tr("Chart type", "Grafik tipi")) {
        ChartType.entries.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(t); onDismiss() }.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChartTypeGlyph(t, Modifier.size(28.dp, 20.dp))
                Spacer(Modifier.width(14.dp))
                Text(t.label, color = Fm.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (t == current) Icon(Icons.Default.Check, null, tint = Fm.cyan)
            }
        }
    }
}

/** A tiny preview of each chart style for the menu. */
@Composable
fun ChartTypeGlyph(t: ChartType, modifier: Modifier) {
    val up = Fm.up
    val down = Fm.down
    val ink = Fm.cyan
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pts = listOf(0.7f, 0.45f, 0.6f, 0.3f, 0.4f, 0.15f)
        val xs = pts.indices.map { w * (it + 0.5f) / pts.size }
        fun line(fill: Boolean, step: Boolean = false) {
            val p = androidx.compose.ui.graphics.Path()
            pts.forEachIndexed { i, v -> val y = h * v; if (i == 0) p.moveTo(xs[i], y) else { if (step) p.lineTo(xs[i], h * pts[i - 1]); p.lineTo(xs[i], y) } }
            if (fill) {
                val a = androidx.compose.ui.graphics.Path().apply { addPath(p); lineTo(xs.last(), h); lineTo(xs.first(), h); close() }
                drawPath(a, ink.copy(alpha = 0.3f))
            }
            drawPath(p, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f * density))
        }
        when (t) {
            ChartType.LINE, ChartType.LINE_MARKERS -> { line(false); if (t == ChartType.LINE_MARKERS) xs.forEachIndexed { i, x -> drawCircle(ink, 1.6f * density, androidx.compose.ui.geometry.Offset(x, h * pts[i])) } }
            ChartType.STEP -> line(false, step = true)
            ChartType.AREA -> line(true)
            ChartType.BASELINE -> { line(false); drawLine(ink.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(0f, h * 0.45f), androidx.compose.ui.geometry.Offset(w, h * 0.45f), 1f) }
            ChartType.COLUMNS -> xs.forEachIndexed { i, x -> drawRect(if (i % 2 == 0) up else down, androidx.compose.ui.geometry.Offset(x - 2.5f * density, h * pts[i]), androidx.compose.ui.geometry.Size(5f * density, h * (1 - pts[i]))) }
            else -> xs.take(4).forEachIndexed { i, x ->
                val c = if (i % 2 == 0) up else down
                val top = h * (0.2f + 0.1f * i)
                val bot = top + h * 0.45f
                drawLine(c, androidx.compose.ui.geometry.Offset(x, top - h * 0.12f), androidx.compose.ui.geometry.Offset(x, bot + h * 0.12f), 1.2f * density)
                when (t) {
                    ChartType.BARS -> {
                        drawLine(c, androidx.compose.ui.geometry.Offset(x - 3 * density, top), androidx.compose.ui.geometry.Offset(x, top), 1.2f * density)
                        drawLine(c, androidx.compose.ui.geometry.Offset(x, bot), androidx.compose.ui.geometry.Offset(x + 3 * density, bot), 1.2f * density)
                    }
                    ChartType.HIGH_LOW -> Unit
                    ChartType.HOLLOW -> if (i % 2 == 0) drawRect(c, androidx.compose.ui.geometry.Offset(x - 3 * density, top), androidx.compose.ui.geometry.Size(6 * density, bot - top), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * density))
                    else drawRect(c, androidx.compose.ui.geometry.Offset(x - 3 * density, top), androidx.compose.ui.geometry.Size(6 * density, bot - top))
                    else -> drawRect(c, androidx.compose.ui.geometry.Offset(x - 3 * density, top), androidx.compose.ui.geometry.Size(6 * density, bot - top))
                }
            }
        }
    }
}

@Composable
fun IndicatorSheet(s: ProSettings, onToggle: (IndicatorDef) -> Unit, onEdit: (IndicatorConfig, Boolean) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    FmSheet(onDismiss, tr("Indicators", "Göstergeler")) {
        Segmented(listOf(tr("Main chart (${s.overlays.size})", "Ana grafik (${s.overlays.size})"), tr("Sub panes (${s.panes.size})", "Alt paneller (${s.panes.size})")), tab, { tab = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp))
        val defs = if (tab == 0) IndicatorDefs.overlays else IndicatorDefs.panes
        val active = if (tab == 0) s.overlays else s.panes
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            items(defs, key = { it.id }) { d ->
                val cfg = active.firstOrNull { it.id == d.id }
                Row(Modifier.fillMaxWidth().clickable { onToggle(d) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.short, color = if (cfg != null) Fm.cyan else Fm.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(d.title(), color = Fm.textDim, fontSize = 13.sp)
                        }
                        Text(d.about(), color = Fm.textFaint, fontSize = 12.sp)
                    }
                    if (cfg != null && d.params.isNotEmpty()) IconButton(onClick = { onEdit(cfg, tab == 1) }) { Icon(Icons.Default.Settings, tr("Settings", "Ayarlar"), tint = Fm.textDim) }
                    Switch(cfg != null, { onToggle(d) }, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
                }
            }
        }
    }
}

@Composable
fun IndicatorEditSheet(cfg: IndicatorConfig, pane: Boolean, onSave: (IndicatorConfig) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val def = IndicatorDefs.get(cfg.id) ?: return
    val values = remember(cfg) { mutableStateListOf<Double>().apply { addAll(def.params.indices.map { cfg.params.getOrElse(it) { def.params[it].default } }) } }
    var hidden by remember(cfg) { mutableStateOf(cfg.hidden) }
    FmSheet(onDismiss, "${def.short} · ${def.title()}") {
        Text(def.about(), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            def.params.forEachIndexed { i, p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Fm.surfaceHigh).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (def.id in setOf("MA", "EMA", "WMA", "RSI", "WR")) Box(Modifier.size(10.dp).clip(CircleShape).background(IndColors.all[i % 5]))
                    Spacer(Modifier.width(8.dp))
                    Text(p.title(), color = Fm.text, modifier = Modifier.weight(1f))
                    IconButton(onClick = { values[i] = (values[i] - p.step).coerceIn(p.min, p.max) }) { Icon(Icons.Default.Remove, tr("Less", "Azalt"), tint = Fm.textDim) }
                    var text by remember(values[i]) { mutableStateOf(fmtParam(values[i], p.decimals)) }
                    OutlinedTextField(
                        text, { t -> text = t; t.toDoubleOrNull()?.let { v -> values[i] = v.coerceIn(p.min, p.max) } },
                        singleLine = true, modifier = Modifier.width(92.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
                    )
                    IconButton(onClick = { values[i] = (values[i] + p.step).coerceIn(p.min, p.max) }) { Icon(Icons.Default.Add, tr("More", "Artır"), tint = Fm.textDim) }
                }
            }
            if (def.params.any { it.min == 0.0 }) Text(tr("A period of 0 switches that line off.", "Dönemi 0 yapmak o çizgiyi kapatır."), color = Fm.textFaint, fontSize = 12.sp)
            if (!pane) SettingToggle(tr("Hide on chart", "Grafikte gizle"), tr("Keeps its settings", "Ayarları korunur"), hidden) { hidden = it }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { values.clear(); values.addAll(def.params.map { it.default }) }) { Text(tr("Reset", "Sıfırla"), color = Fm.textDim) }
            TextButton(onClick = { onRemove(); onDismiss() }) { Text(tr("Remove", "Kaldır"), color = Fm.red) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onSave(cfg.copy(params = values.toList(), hidden = hidden)); onDismiss() }) { Text(tr("Apply", "Uygula"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun fmtParam(v: Double, decimals: Int) = if (decimals == 0) v.toInt().toString() else String.format(Locale.US, "%.${decimals}f", v)

@Composable
fun SettingToggle(title: String, detail: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onChange(!value) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Fm.text, fontWeight = FontWeight.Medium)
            detail?.let { Text(it, color = Fm.textDim, fontSize = 12.sp) }
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
    }
}

@Composable
fun ChartSettingsSheet(
    s: ProSettings,
    zone: ChartZone,
    onZone: (ChartZone) -> Unit,
    onChange: ((ProSettings) -> ProSettings) -> Unit,
    onCompare: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    stock: Boolean = false,
    usSession: Boolean = stock,
    onChartType: () -> Unit,
) {
    var picking by remember { mutableStateOf<String?>(null) }
    val app = com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings
    val redUp by app.redUp.collectAsState()
    val colorStyle by app.colorStyle.collectAsState()
    val customUp by app.customUp.collectAsState()
    val customDown by app.customDown.collectAsState()
    FmSheet(onDismiss, tr("Chart settings", "Grafik ayarları")) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onChartType).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartTypeGlyph(s.chartType, Modifier.size(28.dp, 20.dp))
                Text(tr("Chart style", "Grafik ve mum stili"), color = Fm.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
                Text(s.chartType.label + " ›", color = Fm.cyan)
            }
            Label(tr("Colours", "Renkler"))
            Segmented(listOf(tr("Green up", "Yeşil yükseliş"), tr("Red up", "Kırmızı yükseliş")), if (redUp) 1 else 0, { app.setRedUp(it == 1) })
            FilterChipRow(ColorStyle.entries.map { it.label }, if (customUp == 0 && customDown == 0) setOf(colorStyle.ordinal) else emptySet(), {
                app.setColorStyle(ColorStyle.entries[it])
                app.setCustomUp(0)
                app.setCustomDown(0)
            })
            Text(tr("Rising and falling colours apply across the app.", "Yükseliş ve düşüş renkleri uygulamanın tamamında kullanılır."), color = Fm.textDim, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Rising", "Yükseliş"), Fm.up, { picking = "up" })
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Falling", "Düşüş"), Fm.down, { picking = "down" })
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Background", "Arka plan"), ChartTone.bg, { picking = "bg" })
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Grid", "Izgara"), ChartTone.grid.copy(alpha = 1f), { picking = "grid" })
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Line", "Çizgi"), ChartTone.line, { picking = "line" })
                com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch(tr("Crosshair", "İmleç"), ChartTone.cross.copy(alpha = 1f), { picking = "cross" })
            }
            Label(tr("Price scale", "Fiyat ölçeği"))
            PriceScale.entries.forEach { sc ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onChange { it.copy(scale = sc) } }.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sc.label, color = Fm.text)
                        Text(sc.detail, color = Fm.textDim, fontSize = 12.sp)
                    }
                    if (s.scale == sc) Icon(Icons.Default.Check, null, tint = Fm.cyan)
                }
            }
            SettingToggle(tr("Invert scale", "Ölçeği ters çevir"), tr("Higher prices lower on screen", "Yüksek fiyatlar ekranda aşağıda"), s.invert) { v -> onChange { it.copy(invert = v) } }
            if (usSession) {
                Label(tr("Trading session", "İşlem seansı"))
                SettingToggle(tr("Show extended hours", "Seans dışını göster"), tr("Pre-market 04:00–09:30 and after hours 16:00–19:00, New York time", "Seans öncesi 04:00–09:30 ve seans sonrası 16:00–19:00, New York saati"), s.extendedHours) { v -> onChange { it.copy(extendedHours = v) } }
                if (s.extendedHours) SettingToggle(tr("Session bands", "Seans bantları"), tr("Shade pre-market and after hours and mark where the regular session starts and ends", "Seans öncesi ve sonrasını gölgeler, normal seansın başlangıcını ve bitişini işaretler"), s.sessionBands) { v -> onChange { it.copy(sessionBands = v) } }
            }
            Label(tr("Grid lines", "Izgara çizgileri"))
            Segmented(GridMode.entries.map { it.label }, s.grid.ordinal, { i -> onChange { it.copy(grid = GridMode.entries[i]) } })
            Label(tr("On the chart", "Grafikte"))
            SettingToggle(tr("Last price line", "Son fiyat çizgisi"), null, s.lastPriceLine) { v -> onChange { it.copy(lastPriceLine = v) } }
            SettingToggle(tr("Countdown to bar close", "Mum kapanışına geri sayım"), tr("Under the price tag", "Fiyat etiketinin altında"), s.countdown) { v -> onChange { it.copy(countdown = v) } }
            SettingToggle(tr("High and low markers", "En yüksek ve en düşük işaretleri"), tr("Highest and lowest price on screen", "Ekrandaki en yüksek ve en düşük fiyat"), s.highLow) { v -> onChange { it.copy(highLow = v) } }
            SettingToggle(tr("Best bid and ask lines", "En iyi alış ve satış çizgileri"), tr("From the live order book", "Canlı emir defterinden"), s.bidAsk) { v -> onChange { it.copy(bidAsk = v) } }
            SettingToggle(tr("Mark price line", "İşaret fiyatı çizgisi"), tr("The venue's fair price for the perpetual", "Borsanın vadeli için hesapladığı adil fiyat"), s.markLine) { v -> onChange { it.copy(markLine = v) } }
            SettingToggle(tr("Price alert lines", "Fiyat alarmı çizgileri"), null, s.alertLines) { v -> onChange { it.copy(alertLines = v) } }
            SettingToggle(tr("OHLC data bar", "OHLC veri çubuğu"), tr("Open, high, low, close, change and volume", "Açılış, en yüksek, en düşük, kapanış, değişim ve hacim"), s.dataBar) { v -> onChange { it.copy(dataBar = v) } }
            SettingToggle(tr("Indicator values", "Gösterge değerleri"), tr("Legend with each line's value", "Her çizginin değerini gösteren açıklama"), s.legend) { v -> onChange { it.copy(legend = v) } }
            SettingToggle(tr("Symbol watermark", "Sembol filigranı"), null, s.watermark) { v -> onChange { it.copy(watermark = v) } }
            Label(tr("Compare", "Karşılaştır"))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onCompare).padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (s.compare.isEmpty()) tr("Add a symbol to compare", "Karşılaştırmak için sembol ekle") else s.compare.joinToString(", "), color = Fm.text, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Add, null, tint = Fm.cyan)
            }
            if (s.compare.isNotEmpty()) TextButton(onClick = { onChange { it.copy(compare = emptyList()) } }) { Text(tr("Remove compared symbols", "Karşılaştırılan sembolleri kaldır"), color = Fm.red) }
            Label(tr("Time zone", "Saat dilimi"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChartZone.entries.forEach { z ->
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(if (z == zone) Fm.cyan.copy(alpha = 0.18f) else Fm.surfaceHigh).clickable { onZone(z) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    ) { Text(z.label, color = if (z == zone) Fm.cyan else Fm.text, fontSize = 13.sp) }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { onReset(); onDismiss() }) { Text(tr("Reset chart to defaults", "Grafiği varsayılana döndür"), color = Fm.red) }
        }
    }
    when (picking) {
        "up" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Rising colour", "Yükseliş rengi"), Fm.up, { c -> if (redUp) app.setCustomDown(c.toArgb()) else app.setCustomUp(c.toArgb()) }, { picking = null }, onReset = { app.setCustomUp(0); app.setCustomDown(0) })
        "down" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Falling colour", "Düşüş rengi"), Fm.down, { c -> if (redUp) app.setCustomUp(c.toArgb()) else app.setCustomDown(c.toArgb()) }, { picking = null }, onReset = { app.setCustomUp(0); app.setCustomDown(0) })
        "bg" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Chart background", "Grafik arka planı"), ChartTone.bg, { c -> onChange { it.copy(bgColor = c.toArgb()) } }, { picking = null }, onReset = { onChange { it.copy(bgColor = 0) } })
        "grid" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Grid lines", "Izgara çizgileri"), ChartTone.grid, { c -> onChange { it.copy(gridColor = c.toArgb()) } }, { picking = null }, onReset = { onChange { it.copy(gridColor = 0) } }, withAlpha = true)
        "line" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Line and area colour", "Çizgi ve alan rengi"), ChartTone.line, { c -> onChange { it.copy(lineColor = c.toArgb()) } }, { picking = null }, onReset = { onChange { it.copy(lineColor = 0) } })
        "cross" -> com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet(tr("Crosshair", "İmleç"), ChartTone.cross, { c -> onChange { it.copy(crossColor = c.toArgb()) } }, { picking = null }, onReset = { onChange { it.copy(crossColor = 0) } }, withAlpha = true)
    }
}

@Composable
private fun Label(t: String) = Text(t, color = Fm.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

// ── Drawing tools ──────────────────────────────────────────────────────────────────────────────

fun DrawTool.icon(): ImageVector = when (this) {
    DrawTool.TREND -> Icons.Default.Timeline
    DrawTool.RAY -> Icons.Default.CallMade
    DrawTool.EXTENDED -> Icons.Default.OpenInFull
    DrawTool.ARROW -> Icons.Default.NorthEast
    DrawTool.HLINE -> Icons.Default.HorizontalRule
    DrawTool.HRAY -> Icons.Default.East
    DrawTool.VLINE -> Icons.Default.Height
    DrawTool.CHANNEL -> Icons.Default.DragHandle
    DrawTool.RECT -> Icons.Default.CropSquare
    DrawTool.FIB -> Icons.Default.Menu
    DrawTool.PRICE_RANGE -> Icons.Default.Straighten
    DrawTool.DATE_PRICE -> Icons.Default.DateRange
    DrawTool.TEXT -> Icons.Default.TextFields
}

/** Vertical palette of drawing tools shown at the chart's left edge in drawing mode. */
@Composable
fun DrawPalette(draw: DrawController, onClearAll: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Fm.surface.copy(alpha = 0.94f)).border(1.dp, Fm.outline, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState()).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DrawTool.entries.forEach { t -> PaletteButton(t.icon(), t.label, draw.tool == t) { draw.pickTool(if (draw.tool == t) null else t) } }
        Box(Modifier.width(28.dp).height(1.dp).background(Fm.outline))
        PaletteButton(Icons.Default.FilterCenterFocus, tr("Magnet: snap to open, high, low, close", "Mıknatıs: açılış, en yüksek, en düşük ya da kapanışa yapış"), draw.magnet) { draw.magnet = !draw.magnet }
        PaletteButton(Icons.Default.PushPin, tr("Keep the tool after drawing", "Çizimden sonra araç seçili kalsın"), draw.stayInMode) { draw.stayInMode = !draw.stayInMode }
        PaletteButton(if (draw.hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, tr("Show or hide drawings", "Çizimleri göster ya da gizle"), draw.hidden) { draw.hidden = !draw.hidden; draw.selected = null }
        PaletteButton(Icons.Default.DeleteSweep, tr("Delete all drawings", "Tüm çizimleri sil"), false, onClearAll)
    }
}

@Composable
private fun PaletteButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(1.dp).size(38.dp).clip(RoundedCornerShape(9.dp)).background(if (active) Fm.cyan.copy(alpha = 0.2f) else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (active) Fm.cyan else Fm.text, modifier = Modifier.size(20.dp)) }
}

/** Options for the selected drawing: colour, width, line style, lock, duplicate, text and delete. */
@Composable
fun SelectedDrawingBar(d: Drawing, store: DrawingStore, onEditText: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(Fm.surface.copy(alpha = 0.96f)).border(1.dp, Fm.outline, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        drawColors.forEach { c ->
            Box(
                Modifier.padding(3.dp).size(22.dp).clip(CircleShape).background(c)
                    .border(2.dp, if (c.toArgb() == d.color) Fm.text else Color.Transparent, CircleShape)
                    .clickable { store.update(d.copy(color = c.toArgb())) },
            )
        }
        Spacer(Modifier.width(4.dp))
        TextButton(onClick = { store.update(d.copy(width = if (d.width >= 4f) 1f else d.width + 1f)) }) { Text("${d.width.toInt()}px", color = Fm.text, fontSize = 12.sp) }
        TextButton(onClick = { store.update(d.copy(dash = LineDash.entries[(d.dash.ordinal + 1) % LineDash.entries.size])) }) { Text(d.dash.label, color = Fm.text, fontSize = 12.sp) }
        if (d.tool == DrawTool.TEXT) IconButton(onClick = onEditText) { Icon(Icons.Default.Edit, tr("Edit text", "Metni düzenle"), tint = Fm.text) }
        IconButton(onClick = { store.update(d.copy(locked = !d.locked)) }) { Icon(if (d.locked) Icons.Default.Lock else Icons.Default.LockOpen, if (d.locked) tr("Unlock", "Kilidi aç") else tr("Lock", "Kilitle"), tint = if (d.locked) Fm.yellow else Fm.text) }
        IconButton(onClick = {
            val shifted = d.copy(id = System.nanoTime(), pts = d.pts.map { DPoint(it.t, it.p * 1.004) }, locked = false)
            store.add(shifted)
        }) { Icon(Icons.Default.ContentCopy, tr("Duplicate", "Kopyala"), tint = Fm.text) }
        IconButton(onClick = { store.remove(d.id); onClose() }) { Icon(Icons.Default.Delete, tr("Delete", "Sil"), tint = Fm.red) }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, tr("Done", "Tamam"), tint = Fm.textDim) }
    }
}

@Composable
fun TextNoteDialog(initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Fm.surface,
        title = { Text(tr("Note", "Not"), color = Fm.text) },
        text = {
            OutlinedTextField(
                text, { text = it }, singleLine = false, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text(tr("Save", "Kaydet"), color = Fm.cyan, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) } },
    )
}
