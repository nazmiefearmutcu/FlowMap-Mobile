package com.nazmiefearmutcu.flowmap.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

/** Ready-made colours: greens, reds, warm, cool and greys. */
val PresetColors: List<Color> = listOf(
    0xFF2EBD85, 0xFF0ECB81, 0xFF26A69A, 0xFF00C853, 0xFF3DFF9F, 0xFF66BB6A, 0xFF8BC34A, 0xFFCDDC39,
    0xFFF6465D, 0xFFEF5350, 0xFFFF1744, 0xFFD32F2F, 0xFFFE3B5B, 0xFFFF5722, 0xFFFF9800, 0xFFF7931A,
    0xFFF0B90B, 0xFFFFEB3B, 0xFF5AF5E3, 0xFF00BCD4, 0xFF3D8BFD, 0xFF2962FF, 0xFF1D64D8, 0xFF7C4DFF,
    0xFFB57BFF, 0xFFE056C8, 0xFFFF4081, 0xFFFFFFFF, 0xFFE6E9F0, 0xFF9AA4BF, 0xFF6B7385, 0xFF000000,
).map { Color(it) }

private fun hsv(c: Color): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }
private fun fromHsv(h: Float, s: Float, v: Float, alpha: Float = 1f): Color = Color(android.graphics.Color.HSVToColor((alpha * 255).toInt(), floatArrayOf(h, s, v)))

fun Color.hex(): String = String.format(java.util.Locale.US, "#%06X", toArgb() and 0xFFFFFF)

fun parseHex(s: String): Color? {
    val t = s.trim().removePrefix("#")
    if (t.length != 6 && t.length != 8) return null
    val v = t.toLongOrNull(16) ?: return null
    return if (t.length == 6) Color(0xFF000000 or v) else Color(v)
}

/**
 * Picks any colour: a preset, or hue / saturation / brightness sliders, or a hex code.
 * [onReset] (when given) returns to the theme's own colour.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerSheet(title: String, initial: Color, onPick: (Color) -> Unit, onDismiss: () -> Unit, onReset: (() -> Unit)? = null, withAlpha: Boolean = false) {
    val start = remember { hsv(initial) }
    var h by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var v by remember { mutableFloatStateOf(start[2]) }
    var a by remember { mutableFloatStateOf(initial.alpha) }
    val color = fromHsv(h, sat, v, if (withAlpha) a else 1f)
    var hexText by remember { mutableStateOf(initial.hex()) }
    fun set(c: Color) {
        val x = hsv(c); h = x[0]; sat = x[1]; v = x[2]; hexText = c.hex()
    }
    FmSheet(onDismiss, title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 64.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)).background(color).border(1.dp, Fm.outline, RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    hexText, { t -> hexText = t; parseHex(t)?.let { c -> val x = hsv(c); h = x[0]; sat = x[1]; v = x[2] } },
                    singleLine = true, label = { Text("HEX") }, modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetColors.forEach { c ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(c)
                            .border(2.dp, if (c.toArgb() == color.copy(alpha = 1f).toArgb()) Fm.text else Fm.outline, CircleShape)
                            .clickable { set(c) },
                    )
                }
            }
            GradientSlider(tr("Hue", "Ton"), h / 360f, (0..12).map { fromHsv(it * 30f, 1f, 1f) }) { h = it * 360f; hexText = fromHsv(h, sat, v).hex() }
            GradientSlider(tr("Saturation", "Doygunluk"), sat, listOf(fromHsv(h, 0f, v), fromHsv(h, 1f, v))) { sat = it; hexText = fromHsv(h, sat, v).hex() }
            GradientSlider(tr("Brightness", "Parlaklık"), v, listOf(Color.Black, fromHsv(h, sat, 1f))) { v = it; hexText = fromHsv(h, sat, v).hex() }
            if (withAlpha) GradientSlider(tr("Opacity", "Opaklık"), a, listOf(color.copy(alpha = 0f), color.copy(alpha = 1f))) { a = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (onReset != null) TextButton(onClick = { onReset(); onDismiss() }) { Text(tr("Theme default", "Tema varsayılanı"), color = Fm.textDim) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) }
                TextButton(onClick = { onPick(color); onDismiss() }) { Text(tr("Apply", "Uygula"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GradientSlider(label: String, value: Float, colors: List<Color>, onChange: (Float) -> Unit) {
    Column {
        Text(label, color = Fm.textDim, fontSize = 12.sp)
        Slider(
            value = value.coerceIn(0f, 1f), onValueChange = onChange,
            colors = SliderDefaults.colors(thumbColor = Color.White),
            thumb = { Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White).border(2.dp, Color.Black.copy(alpha = 0.4f), CircleShape)) },
            track = { Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(colors))) },
        )
    }
}

/** A tappable colour swatch with a caption, used in settings rows. */
@Composable
fun ColorSwatch(label: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 30.dp, height = 18.dp).clip(RoundedCornerShape(4.dp)).background(color).border(1.dp, Fm.outline, RoundedCornerShape(4.dp)))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Fm.text, fontSize = 13.sp)
    }
}
