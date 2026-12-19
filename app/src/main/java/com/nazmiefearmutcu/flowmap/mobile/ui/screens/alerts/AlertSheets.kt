package com.nazmiefearmutcu.flowmap.mobile.ui.screens.alerts

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertKind
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertNotifier
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertRules
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.PriceAlert
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.SettingToggle
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

/** Creates a price or 24 h-change alert for [symbol]. Asks for notification permission the first time. */
@Composable
fun NewAlertSheet(venue: Venue, symbol: String, last: Double, changePct: Double, initialPrice: Double?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(if (initialPrice != null && !last.isNaN() && initialPrice < last) AlertKind.BELOW else AlertKind.ABOVE) }
    var text by remember { mutableStateOf((initialPrice ?: last).takeIf { !it.isNaN() }?.let { Fmt.price(it).replace(",", "") } ?: "") }
    var repeat by remember { mutableStateOf(false) }
    var ring by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    FmSheet(onDismiss, tr("New alert · ${symbol.removePrefix("US:")}", "Yeni alarm · ${symbol.removePrefix("US:")}")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Now ${Fmt.price(last)} · 24h ${Fmt.pct(changePct)}", "Şimdi ${Fmt.price(last)} · 24 sa ${Fmt.pct(changePct)}"), color = Fm.textDim, fontSize = 13.sp)
            AlertKind.entries.forEach { k ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (k == kind) Fm.cyan.copy(alpha = 0.14f) else Fm.surfaceHigh)
                        .clickable {
                            kind = k
                            if (!k.name.startsWith("CHANGE") && text.toDoubleOrNull()?.let { it < 1 && last > 10 } == true) text = Fmt.price(last).replace(",", "")
                            if (k.name.startsWith("CHANGE") && (text.toDoubleOrNull() ?: 0.0) > 100) text = if (k == AlertKind.CHANGE_UP) "5" else "-5"
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                ) { Text(k.label, color = if (k == kind) Fm.cyan else Fm.text, fontWeight = FontWeight.Medium) }
            }
            OutlinedTextField(
                text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(if (kind.name.startsWith("CHANGE")) tr("24h change (%)", "24 saatlik değişim (%)") else tr("Price", "Fiyat")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline, focusedLabelColor = Fm.cyan, unfocusedLabelColor = Fm.textDim),
            )
            val v = text.replace(",", ".").toDoubleOrNull()
            if (v != null && !kind.name.startsWith("CHANGE") && !last.isNaN() && last > 0) {
                Text(tr("${Fmt.pct((v / last - 1) * 100)} from the current price", "Güncel fiyata göre ${Fmt.pct((v / last - 1) * 100)}"), color = Fm.textDim, fontSize = 12.sp)
            }
            OutlinedTextField(
                note, { note = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Note (optional)", "Not (isteğe bağlı)")) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Fm.text, unfocusedTextColor = Fm.text, focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline, focusedLabelColor = Fm.cyan, unfocusedLabelColor = Fm.textDim),
            )
            SettingToggle(tr("Repeat", "Tekrarla"), tr("Alert again each time the price crosses back", "Fiyat her geri dönüp geçtiğinde yeniden uyar"), repeat) { repeat = it }
            SettingToggle(tr("Ring like an alarm", "Alarm gibi çalsın"), tr("Keeps ringing on the alarm volume until you stop it", "Sen durdurana kadar alarm sesiyle çalar"), ring) { ring = it }
            Text(tr("Watched in the background too: every few seconds when the price is near the level, every minute when it is far. A level touched in between is still reported.", "Arka planda da izlenir: fiyat seviyeye yakınken birkaç saniyede, uzakken dakikada bir. Arada değip dönen seviye de bildirilir."), color = Fm.textFaint, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) }
                TextButton(
                    enabled = v != null,
                    onClick = {
                        val value = v ?: return@TextButton
                        AppGraph.alerts.add(
                            PriceAlert(
                                id = System.currentTimeMillis(), venue = venue, symbol = symbol, kind = kind, value = value, repeat = repeat, note = note, ring = ring,
                                armed = AlertRules.initialArmed(kind, value, last, changePct),
                            ),
                        )
                        AlertNotifier.ensureChannel(ctx)
                        if (Build.VERSION.SDK_INT >= 33 && !AlertNotifier.canNotify(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        onDismiss()
                    },
                ) { Text(tr("Create alert", "Alarm kur"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Every alert on the device, with switches and delete. */
@Composable
fun AlertsSheet(onNew: (() -> Unit)?, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val alerts by AppGraph.alerts.items.collectAsState()
    val ctx = LocalContext.current
    FmSheet(onDismiss, tr("Price alerts", "Fiyat alarmları")) {
        if (!AlertNotifier.canNotify(ctx)) Text(tr("Notifications are off for FlowMap; alerts will only show inside the app.", "FlowMap bildirimleri kapalı; alarmlar yalnızca uygulama içinde görünür."), color = Fm.yellow, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp))
        if (alerts.isEmpty()) Text(tr("No alerts yet. Set one from a chart: tap the bell, or tap the chart and use “+ Alert”.", "Henüz alarm yok. Grafikte zile dokunarak ya da grafiğe dokunup “+ Alarm” ile kurabilirsin."), color = Fm.textDim, modifier = Modifier.padding(18.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
            items(alerts.sortedByDescending { it.createdAt }, key = { it.id }) { a ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(a.symbol); onDismiss() }.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.describe(), color = if (a.enabled) Fm.text else Fm.textDim, fontWeight = FontWeight.SemiBold, style = Fm.num)
                        val status = when {
                            a.triggeredAt > 0 && !a.enabled -> tr("Triggered ${Fmt.ago(a.triggeredAt)}", "Tetiklendi: ${Fmt.ago(a.triggeredAt)}")
                            a.triggeredAt > 0 -> tr("Last triggered ${Fmt.ago(a.triggeredAt)} · repeating", "Son tetiklenme: ${Fmt.ago(a.triggeredAt)} · tekrarlı")
                            a.repeat -> tr("Repeating · ${a.venue.short}", "Tekrarlı · ${a.venue.short}")
                            else -> tr("Once · ${a.venue.short}", "Tek sefer · ${a.venue.short}")
                        }
                        Text(status + if (a.note.isNotBlank()) " · ${a.note}" else "", color = Fm.textDim, fontSize = 12.sp)
                    }
                    Switch(a.enabled, { on -> AppGraph.alerts.update(a.copy(enabled = on, armed = true)) }, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
                    IconButton(onClick = { AppGraph.alerts.remove(a.id) }) { Icon(Icons.Default.Delete, tr("Delete", "Sil"), tint = Fm.textDim) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (alerts.any { !it.enabled }) TextButton(onClick = { AppGraph.alerts.clearTriggered() }) { Text(tr("Clear finished", "Bitenleri temizle"), color = Fm.textDim) }
            Spacer(Modifier.weight(1f).width(1.dp))
            if (onNew != null) TextButton(onClick = onNew) { Text(tr("New alert", "Yeni alarm"), color = Fm.cyan, fontWeight = FontWeight.Bold) }
        }
    }
}
