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
    val style by s.style.collectAsState()
    val palette by s.palette.collectAsState()
    val haptics by s.haptics.collectAsState()
    val keepOn by s.keepScreenOn.collectAsState()
    val lang by s.lang.collectAsState()
    val theme by s.theme.collectAsState()
    val accent by s.accent.collectAsState()
    val colorStyle by s.colorStyle.collectAsState()
    val redUp by s.redUp.collectAsState()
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
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Accent.entries.forEach { a ->
                        val c = if (Fm.dark) a.onDark else a.onLight
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c).border(3.dp, if (a == accent) Fm.text else Color.Transparent, CircleShape)
                                .clickable { s.setAccent(a) },
                        )
                    }
                }
                Text(tr("Up and down colours", "Yükseliş ve düşüş renkleri"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(listOf(tr("Green up · red down", "Yeşil yükseliş · kırmızı düşüş"), tr("Red up · green down", "Kırmızı yükseliş · yeşil düşüş")), if (redUp) 1 else 0, { s.setRedUp(it == 1) })
                Segmented(ColorStyle.entries.map { it.label }, colorStyle.ordinal, { s.setColorStyle(ColorStyle.entries[it]) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Rising ", "Yükseliş "), color = Fm.textDim, fontSize = 13.sp)
                    Box(Modifier.size(width = 26.dp, height = 12.dp).clip(RoundedCornerShape(3.dp)).background(Fm.up))
                    Spacer(Modifier.width(14.dp))
                    Text(tr("Falling ", "Düşüş "), color = Fm.textDim, fontSize = 13.sp)
                    Box(Modifier.size(width = 26.dp, height = 12.dp).clip(RoundedCornerShape(3.dp)).background(Fm.down))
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
                Text(tr("Heatmap style", "Isı haritası stili"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(ChartStyle.entries.map { it.label }, style.ordinal, { s.setStyle(ChartStyle.entries[it]) })
                Text(tr("Colour ramp", "Renk skalası"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                Segmented(HeatPalette.entries.map { it.label }, palette.ordinal, { s.setPalette(HeatPalette.entries[it]) })
                ToggleRow(tr("Haptic feedback", "Titreşim geri bildirimi"), tr("Vibrate when the crosshair appears", "Artı imleci çıkınca titreşsin"), haptics, s::setHaptics)
                ToggleRow(tr("Keep screen on", "Ekranı açık tut"), tr("While the live chart is open", "Canlı grafik açıkken"), keepOn, s::setKeepScreenOn)
            }
        }

        SectionTitle(tr("Gestures", "Hareketler"))
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Gesture(Icons.Default.PanTool, tr("One finger", "Tek parmak"), tr("Drag anywhere to move through time and price. Flick to glide.", "Zaman ve fiyatta gezinmek için herhangi bir yeri sürükle. Hızlıca kaydırırsan kaymaya devam eder."))
                Gesture(Icons.Default.ZoomIn, tr("Two or more fingers", "İki ya da daha fazla parmak"), tr("Pinch sideways to zoom time, up-down to zoom price, diagonally for both. Move fingers together to pan.", "Zamanı yakınlaştırmak için yatay, fiyatı yakınlaştırmak için dikey, ikisi için çapraz kıstır. Kaydırmak için parmakları birlikte hareket ettir."))
                Gesture(Icons.Default.TouchApp, tr("Tap / long-press", "Dokun / basılı tut"), tr("Tap to inspect a point, tap again to hide. Long-press and drag to scrub.", "Bir noktayı incelemek için dokun, gizlemek için yeniden dokun. Basılı tutup sürükleyerek gez."))
                Gesture(Icons.Default.Height, tr("Axes", "Eksenler"), tr("Drag the price axis to stretch price, the time axis to stretch time. Double-tap an axis to auto-fit.", "Fiyatı germek için fiyat eksenini, zamanı germek için zaman eksenini sürükle. Otomatik sığdırmak için eksene çift dokun."))
                Gesture(Icons.Default.ZoomOutMap, tr("Double-tap", "Çift dokunma"), tr("Resets the view. The LIVE button returns to the newest data.", "Görünümü sıfırlar. CANLI düğmesi en yeni veriye döner."))
                Gesture(Icons.Default.DragHandle, tr("Grips", "Tutamaçlar"), tr("Drag the grip between a chart and the panel under it, or between indicator panes, to resize them. Double-tap a grip to collapse or restore.", "Grafik ile altındaki panel ya da gösterge panelleri arasındaki tutamacı sürükleyerek boyutlandır. Daraltmak ya da geri açmak için tutamaca çift dokun."))
                Gesture(Icons.Default.ScreenRotation, tr("Landscape", "Yatay"), tr("Turn the phone sideways on the Chart tab, or tap ⛶, for a full-screen chart.", "Tam ekran grafik için Grafik sekmesinde telefonu yan çevir ya da ⛶ simgesine dokun."))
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
                    tr("Liquidation heatmaps and maps are estimates computed on the device from candles, open interest and taker flow. ", "Likidasyon ısı haritaları ve haritaları cihazda mumlar, açık pozisyon ve agresif işlem akışından hesaplanan tahminlerdir. ") +
                        tr("No venue publishes where positions would be liquidated. Order-book heatmaps are recorded live from the venue while the app is open.", "Hiçbir borsa pozisyonların nerede likide olacağını yayınlamaz. Emir defteri ısı haritaları uygulama açıkken borsadan canlı kaydedilir."),
                    color = Fm.textDim, fontSize = 13.sp,
                )
                Text(
                    tr("FlowMap is not investment advice, does not recommend any security, is not a broker and cannot place orders. Data can be delayed, incomplete or unavailable.", "FlowMap yatırım tavsiyesi değildir, herhangi bir menkul kıymeti önermez, aracı kurum değildir ve emir veremez. Veriler gecikmeli, eksik ya da erişilemez olabilir."),
                    color = Fm.yellow, fontSize = 13.sp,
                )
                LinkRow(tr("FlowMap desktop (Windows, macOS, Linux)", "FlowMap masaüstü (Windows, macOS, Linux)")) { open(DESKTOP_URL) }
                LinkRow(tr("Licence: Apache 2.0", "Lisans: Apache 2.0")) { open("https://www.apache.org/licenses/LICENSE-2.0") }
                Text(tr("Price alerts are checked on this phone from public tickers; nothing is sent to FlowMap. Charts never place orders.", "Fiyat alarmları bu telefonda herkese açık fiyat verilerinden denetlenir; FlowMap'e hiçbir şey gönderilmez. Grafikler asla emir vermez."), color = Fm.textDim, fontSize = 12.sp)
                Text(tr("Data: Binance, Bybit, alternative.me and the publishers named on each story. Their terms of use apply.", "Veri: Binance, Bybit, alternative.me ve her haberde adı geçen yayıncılar. Onların kullanım koşulları geçerlidir."), color = Fm.textFaint, fontSize = 12.sp)
            }
        }
    }
    if (showAlerts) AlertsSheet(onNew = null, onOpen = { s.setSymbol(it) }, onDismiss = { showAlerts = false })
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
private fun Gesture(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = Fm.cyan, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Fm.text, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Fm.textDim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Fm.cyan, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Fm.cyan)
    }
}
