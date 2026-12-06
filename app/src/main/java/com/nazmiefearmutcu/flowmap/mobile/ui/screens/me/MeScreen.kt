package com.nazmiefearmutcu.flowmap.mobile.ui.screens.me

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.nazmiefearmutcu.flowmap.mobile.data.ChartView
import com.nazmiefearmutcu.flowmap.mobile.data.ChartZone
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DropdownChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorPickerSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ColorSwatch
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import androidx.compose.ui.graphics.toArgb
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.alerts.AlertsSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Accent
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ColorStyle
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ThemeMode
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.BuildConfig
import com.nazmiefearmutcu.flowmap.mobile.core.openUrl
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.ChartStyle
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.PixelLogoIcon
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.PixelWordmark
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Card
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SectionTitle
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

const val DESKTOP_URL = "https://github.com/nazmiefearmutcu/FlowMap-Trade-Terminal"

@Composable
fun MeScreen() {
    val s = AppGraph.settings
    val venue by s.venue.collectAsState()
    val palette by s.palette.collectAsState()
    val haptics by s.haptics.collectAsState()
    val keepOn by s.keepScreenOn.collectAsState()
    val lang by s.lang.collectAsState()
    val theme by s.theme.collectAsState()
    val accent by s.accent.collectAsState()
    val colorStyle by s.colorStyle.collectAsState()
    val redUp by s.redUp.collectAsState()
    val customAccent by s.customAccent.collectAsState()
    val customUp by s.customUp.collectAsState()
    val customDown by s.customDown.collectAsState()
    var picking by remember { mutableStateOf<String?>(null) }
    val chartView by s.chartView.collectAsState()
    val zone by s.zone.collectAsState()
    val alerts by AppGraph.alerts.items.collectAsState()
    var showAlerts by remember { mutableStateOf(false) }
    var sizesReset by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    fun open(url: String) = ctx.openUrl(url)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelLogoIcon(56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                PixelWordmark(height = 22.dp)
                Spacer(Modifier.height(6.dp))
                Text("ORDER FLOW · HEATMAP · MOBILE", color = Fm.cyan, fontSize = 11.sp, letterSpacing = 2.sp)
                Text(tr("Version ${BuildConfig.VERSION_NAME}", "Sürüm ${BuildConfig.VERSION_NAME}"), color = Fm.textDim, fontSize = 12.sp)
            }
        }

        SectionTitle(tr("Data", "Veri"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Preferred venue", "Tercih edilen borsa"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(Venue.entries.map { it.short }, venue.ordinal, { s.setVenue(Venue.entries[it]) })
                Text(tr("If a venue refuses your region, FlowMap switches to the other one automatically.", "Bir borsa bölgeni reddederse FlowMap otomatik olarak diğerine geçer."), color = Fm.textDim, fontSize = 12.sp)
            }
        }

        SectionTitle("Language · Dil")
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmented(com.nazmiefearmutcu.flowmap.mobile.core.Lang.entries.map { it.label }, lang.ordinal, { s.setLang(com.nazmiefearmutcu.flowmap.mobile.core.Lang.entries[it]) })
                Text(tr("Numbers keep the 1,234.56 format in both languages.", "Sayılar iki dilde de 1,234.56 biçiminde gösterilir."), color = Fm.textDim, fontSize = 12.sp)
            }
        }

        SectionTitle(tr("Appearance", "Görünüm"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Theme", "Tema"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(ThemeMode.entries.map { it.label }, theme.ordinal, { s.setTheme(ThemeMode.entries[it]) })
                Text(tr("Accent colour", "Vurgu rengi"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Text(tr("Used for selected tabs, buttons, links, switches and the live marker.", "Seçili sekmeler, düğmeler, bağlantılar, anahtarlar ve canlı işaret için kullanılır."), color = Fm.textDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Accent.entries.forEach { a ->
                        val c = if (Fm.dark) a.onDark else a.onLight
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c).border(3.dp, if (a == accent && customAccent == 0) Fm.text else Color.Transparent, CircleShape)
                                .clickable { s.setAccent(a); s.setCustomAccent(0) },
                        )
                    }
                    // Any other colour.
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(if (customAccent != 0) Color(customAccent) else Fm.surfaceTop)
                            .border(3.dp, if (customAccent != 0) Fm.text else Fm.outline, CircleShape)
                            .clickable { picking = "accent" },
                        contentAlignment = Alignment.Center,
                    ) { if (customAccent == 0) Text("+", color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                }
                Text(tr("Up and down colours", "Yükseliş ve düşüş renkleri"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(listOf(tr("Green up · red down", "Yeşil yükseliş · kırmızı düşüş"), tr("Red up · green down", "Kırmızı yükseliş · yeşil düşüş")), if (redUp) 1 else 0, { s.setRedUp(it == 1) })
                FilterChipRow(ColorStyle.entries.map { it.label }, if (customUp == 0 && customDown == 0) setOf(colorStyle.ordinal) else emptySet(), { s.setColorStyle(ColorStyle.entries[it]); s.setCustomUp(0); s.setCustomDown(0) })
                Text(tr("Tap a colour to pick your own; it is used for candles, changes and order flow everywhere.", "Kendi rengini seçmek için bir renge dokun; mumlarda, değişimlerde ve emir akışında her yerde kullanılır."), color = Fm.textDim, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatch(tr("Rising", "Yükseliş"), Fm.up, { picking = "up" })
                    Spacer(Modifier.width(18.dp))
                    ColorSwatch(tr("Falling", "Düşüş"), Fm.down, { picking = "down" })
                    Spacer(Modifier.weight(1f))
                    CandlePreview()
                }
            }
        }

        SectionTitle(tr("Charts", "Grafikler"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Chart tab opens on", "Grafik sekmesi şu görünümle açılır"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(ChartView.entries.map { it.label }, chartView.ordinal, { s.setChartView(ChartView.entries[it]) })
                Text(tr("Simple: one calm line with the period's change. Pro: candles, indicators and drawing tools. Heatmap: FlowMap's live order-book heatmap. Depth: cumulative order book.", "Basit: dönem değişimiyle sakin tek çizgi. Pro: mumlar, göstergeler ve çizim araçları. Isı haritası: FlowMap'in canlı emir defteri ısı haritası. Derinlik: kümülatif emir defteri."), color = Fm.textDim, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Time zone", "Saat dilimi"), color = Fm.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    DropdownChip(zone.label, ChartZone.entries, { it.label }, s::setZone)
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { showAlerts = true }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Price alerts", "Fiyat alarmları"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                        Text(tr("${alerts.count { it.enabled }} active · checked on this phone", "${alerts.count { it.enabled }} etkin · bu telefonda denetlenir"), color = Fm.textDim, fontSize = 12.sp)
                    }
                    Icon(Icons.Default.NotificationsNone, null, tint = Fm.cyan)
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable {
                        val p = s.prefs
                        p.edit().apply { p.all.keys.filter { it.startsWith("h.") }.forEach { remove(it) } }.apply()
                        sizesReset = true
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Reset chart window sizes", "Grafik pencere boyutlarını sıfırla"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                        Text(if (sizesReset) tr("Done: every chart opens at its default size", "Tamam: her grafik varsayılan boyutunda açılır") else tr("Every chart window remembers the size you drag it to", "Her grafik penceresi sürüklediğin boyutu hatırlar"), color = Fm.textDim, fontSize = 12.sp)
                    }
                }
            }
        }

        SectionTitle(tr("Display", "Ekran"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Heatmap colour ramp", "Isı haritası renk skalası"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Text(tr("Colours of the order-book heatmap and the liquidation heatmap: dark is little, bright is a lot.", "Emir defteri ve likidasyon ısı haritalarının renkleri: koyu az, parlak çok demektir."), color = Fm.textDim, fontSize = 12.sp)
                HeatPalette.entries.forEach { hp ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hp == palette) Fm.cyan.copy(alpha = 0.12f) else Color.Transparent)
                            .border(1.dp, if (hp == palette) Fm.cyan else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { s.setPalette(hp) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(hp.label, color = if (hp == palette) Fm.cyan else Fm.text, fontWeight = FontWeight.Medium, modifier = Modifier.width(84.dp))
                        Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(0, 48, 96, 144, 192, 255).map { Color(hp.lut[it]) })))
                    }
                }
                ToggleRow(tr("Haptic feedback", "Titreşim geri bildirimi"), tr("Vibrate when the crosshair appears", "Artı imleci çıkınca titreşsin"), haptics, s::setHaptics)
                ToggleRow(tr("Keep screen on", "Ekranı açık tut"), tr("While the live chart is open", "Canlı grafik açıkken"), keepOn, s::setKeepScreenOn)
            }
        }

        SectionTitle(tr("About", "Hakkında"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("FlowMap Mobile reads public market data directly from Binance and Bybit, curated RSS feeds and the alternative.me Fear & Greed index. ", "FlowMap Mobile, herkese açık piyasa verilerini doğrudan Binance ve Bybit'ten, seçilmiş RSS kaynaklarından ve alternative.me Korku ve Açgözlülük endeksinden okur. ") +
                        tr("There is no account, no tracking and no FlowMap server: settings stay on this phone.", "Hesap, izleme ya da FlowMap sunucusu yok: ayarlar bu telefonda kalır."),
                    color = Fm.text, fontSize = 14.sp,
                )
                Text(
                    tr("Nothing is modelled or estimated. The liquidation heatmap shows liquidations the venues reported (OKX history plus what this phone recorded from Binance, Bybit and OKX). ", "Hiçbir şey modellenmez ya da tahmin edilmez. Likidasyon ısı haritası borsaların bildirdiği likidasyonları gösterir (OKX geçmişi ve bu telefonun Binance, Bybit ve OKX'ten kaydettikleri). ") +
                        tr("The liquidation map shows the exact liquidation prices of open Hyperliquid positions, which are public on chain. Order-book heatmaps are recorded live from the venue.", "Likidasyon haritası, zincir üstünde herkese açık olan Hyperliquid pozisyonlarının kesin likidasyon fiyatlarını gösterir. Emir defteri ısı haritaları borsadan canlı kaydedilir."),
                    color = Fm.textDim, fontSize = 13.sp,
                )
                Text(
                    tr("FlowMap is not investment advice, does not recommend any security, is not a broker and cannot place orders. Data can be delayed, incomplete or unavailable.", "FlowMap yatırım tavsiyesi değildir, herhangi bir menkul kıymeti önermez, aracı kurum değildir ve emir veremez. Veriler gecikmeli, eksik ya da erişilemez olabilir."),
                    color = Fm.yellow, fontSize = 13.sp,
                )
                LinkRow(tr("FlowMap desktop (Windows, macOS, Linux)", "FlowMap masaüstü (Windows, macOS, Linux)")) { open(DESKTOP_URL) }
                LinkRow(tr("Licence: Apache 2.0", "Lisans: Apache 2.0")) { open("https://www.apache.org/licenses/LICENSE-2.0") }
                Text(tr("Price alerts are checked on this phone from public tickers; nothing is sent to FlowMap. Charts never place orders.", "Fiyat alarmları bu telefonda herkese açık fiyat verilerinden denetlenir; FlowMap'e hiçbir şey gönderilmez. Grafikler asla emir vermez."), color = Fm.textDim, fontSize = 12.sp)
                Text(tr("Data: Binance, Bybit, OKX, Hyperliquid, Nasdaq, Yahoo Finance, CNN (stock-market Fear & Greed), alternative.me and the publishers named on each story. Their terms of use apply.", "Veri: Binance, Bybit, OKX, Hyperliquid, Nasdaq, Yahoo Finance, CNN (hisse piyasası Korku ve Açgözlülük), alternative.me ve her haberde adı geçen yayıncılar. Onların kullanım koşulları geçerlidir."), color = Fm.textFaint, fontSize = 12.sp)
            }
        }
    }
    if (showAlerts) AlertsSheet(onNew = null, onOpen = { s.setSymbol(it) }, onDismiss = { showAlerts = false })
    when (picking) {
        "accent" -> ColorPickerSheet(tr("Accent colour", "Vurgu rengi"), Fm.cyan, { s.setCustomAccent(it.toArgb()) }, { picking = null }, onReset = { s.setCustomAccent(0) })
        "up" -> ColorPickerSheet(tr("Rising colour", "Yükseliş rengi"), Fm.up, { c -> if (redUp) s.setCustomDown(c.toArgb()) else s.setCustomUp(c.toArgb()) }, { picking = null }, onReset = { s.setCustomUp(0); s.setCustomDown(0) })
        "down" -> ColorPickerSheet(tr("Falling colour", "Düşüş rengi"), Fm.down, { c -> if (redUp) s.setCustomUp(c.toArgb()) else s.setCustomDown(c.toArgb()) }, { picking = null }, onReset = { s.setCustomUp(0); s.setCustomDown(0) })
    }
}

/** Three small candles in the current rising and falling colours. */
@Composable
private fun CandlePreview() {
    androidx.compose.foundation.Canvas(Modifier.size(width = 54.dp, height = 34.dp)) {
        val w = size.width / 3
        listOf(Triple(0.15f, 0.75f, true), Triple(0.35f, 0.95f, false), Triple(0.05f, 0.55f, true)).forEachIndexed { i, (top, bottom, up) ->
            val c = if (up) Fm.up else Fm.down
            val x = w * i + w / 2
            drawLine(c, androidx.compose.ui.geometry.Offset(x, size.height * (top - 0.05f).coerceAtLeast(0f)), androidx.compose.ui.geometry.Offset(x, size.height * (bottom + 0.05f).coerceAtMost(1f)), 2f)
            drawRect(c, androidx.compose.ui.geometry.Offset(x - w * 0.3f, size.height * (top + 0.1f)), androidx.compose.ui.geometry.Size(w * 0.6f, size.height * (bottom - top - 0.2f)))
        }
    }
}

@Composable
private fun ToggleRow(title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Fm.text, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Fm.textDim, fontSize = 12.sp)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Fm.cyan, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Fm.cyan)
    }
}
