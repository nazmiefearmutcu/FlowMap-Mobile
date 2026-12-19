package com.nazmiefearmutcu.flowmap.mobile.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.*
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.*
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.*
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

@Composable
private fun Pick(title: String, selected: Boolean, detail: String = "", action: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.clip(shape).background(if (selected) Fm.cyan.copy(alpha = .12f) else Fm.surface)
        .border(1.dp, if (selected) Fm.cyan else Fm.outline, shape).clickable(onClick = action)
        .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (selected) {
            Icon(Icons.Default.Check, null, tint = Fm.cyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Column(if (detail.isEmpty()) Modifier else Modifier.weight(1f)) {
            Text(title, color = Fm.text, fontSize = if (detail.isEmpty()) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) Text(detail, color = Fm.textDim, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestSetup(initial: Interests, save: (Interests) -> Unit, cancel: () -> Unit) {
    var stocks by rememberSaveable { mutableStateOf(initial.markets.any { it.isStock }) }
    var crypto by rememberSaveable { mutableStateOf(Market.CRYPTO in initial.markets) }
    var countries by rememberSaveable { mutableStateOf(initial.markets.filter { it.isStock }.map { it.name }) }
    var topics by rememberSaveable { mutableStateOf(initial.topics.map { it.name }) }
    var focus by rememberSaveable { mutableStateOf(initial.crypto) }
    var history by rememberSaveable { mutableStateOf(initial.history) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    val editing = initial.markets.isNotEmpty()
    val steps = listOf("assets") + (if (stocks) listOf("country", "topic") else emptyList()) +
        (if (crypto) listOf("crypto") else emptyList()) + "summary"
    val page = steps[step]
    val selected = (if (stocks) countries.map { Market.valueOf(it) } else emptyList()) +
        (if (crypto) listOf(Market.CRYPTO) else emptyList())
    val ready = when (page) {
        "assets" -> stocks || crypto
        "country" -> countries.isNotEmpty()
        else -> true
    }
    fun back() { if (step > 0) step-- else cancel() }
    BackHandler(step > 0 || editing) { back() }
    Column(Modifier.fillMaxSize().background(Fm.bg).systemBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PixelLogoIcon(36.dp)
            PixelWordmark(height = 18.dp)
            Spacer(Modifier.weight(1f))
            if (step > 0) Text("${step + 1} / ${steps.size}", color = Fm.textDim)
        }
        key(page) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(22.dp))
                val (title, hint) = when (page) {
                    "assets" -> tr("What do you follow?", "Neyi takip ediyorsun?") to tr("Choose one or both. You can change this in Profile.", "Birini veya ikisini seç. Daha sonra Profil’den değiştirebilirsin.")
                    "country" -> tr("Which markets?", "Hangi ülkeler?") to tr("Your first choice opens on Home. Pin as many as you like.", "İlk seçtiğin ülke ana sayfada açılır. Birden çok ülke seçebilirsin.")
                    "topic" -> tr("What interests you?", "Hangi alanlar ilgini çekiyor?") to tr("Pick themes for suggestions or keep all sectors.", "Öneriler için sektör ve temaları seçebilir veya tümünü takip edebilirsin.")
                    "crypto" -> tr("Your crypto view", "Kriptoda neye bakarsın?") to tr("This sets the order of suggestions. All pairs stay available.", "Önerileri buna göre sıralayacağız. Tüm pariteler erişilebilir kalacak.")
                    else -> tr("Your markets", "Piyasaların hazır") to selected.joinToString(" · ") { it.label }
                }
                Text(title, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, color = Fm.text)
                Text(hint, fontSize = 16.sp, lineHeight = 23.sp, color = Fm.textDim)
                Spacer(Modifier.height(6.dp))
                when (page) {
                    "assets" -> {
                        Pick(tr("Stocks", "Hisseler"), stocks, tr("Countries, exchanges and industries", "Ülkeler, borsalar ve sektörler")) { stocks = !stocks }
                        Pick(tr("Crypto", "Kripto"), crypto, tr("Pairs, liquidity and futures", "Pariteler, likidite ve vadeli işlemler")) { crypto = !crypto }
                    }
                    "country" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Market.countries.forEach { m -> Pick(m.label, m.name in countries) {
                            countries = if (m.name in countries) countries - m.name else countries + m.name
                        } }
                    }
                    "topic" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pick(tr("All sectors", "Tüm sektörler"), topics.isEmpty()) { topics = emptyList() }
                        Topic.entries.forEach { t -> Pick(t.label, t.name in topics) {
                            topics = if (t.name in topics) topics - t.name else topics + t.name
                        } }
                    }
                    "crypto" -> CryptoFocus.entries.forEach { f ->
                        Pick(f.label, focus == f, when (f) {
                            CryptoFocus.BROAD -> tr("A mix of liquid pairs", "Farklı hacimlerdeki pariteler")
                            CryptoFocus.VOLUME -> tr("Most traded in 24 hours", "24 saatte en çok işlem görenler")
                            CryptoFocus.MOVES -> tr("Largest changes in either direction", "En çok yükselen ve düşenler")
                        }) { focus = f }
                    }
                    else -> {
                        if (stocks) Text(topics.joinToString(" · ") { Topic.valueOf(it).label }.ifBlank { tr("All sectors", "Tüm sektörler") }, color = Fm.text)
                        if (crypto) Text(tr("Crypto · ", "Kripto · ") + focus.label, color = Fm.text)
                        SettingToggle(tr("Use viewing history", "İzleme geçmişini kullan"), historyDetail(), history) { history = it }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0 || editing) TextButton(onClick = ::back) { Text(if (step > 0) tr("Back", "Geri") else tr("Cancel", "İptal"), color = Fm.textDim) }
            Button(onClick = {
                if (page != "summary") step++
                else save(Interests(selected, if (stocks) topics.map { Topic.valueOf(it) }.toSet() else emptySet(), focus, history))
            }, enabled = ready, colors = ButtonDefaults.buttonColors(containerColor = Fm.cyan, contentColor = com.nazmiefearmutcu.flowmap.mobile.ui.chart.onColor(Fm.cyan),
                disabledContainerColor = Fm.surfaceHigh, disabledContentColor = Fm.textDim),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text(if (page == "summary") tr("Save and open", "Kaydet ve başla") else tr("Continue", "Devam et"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun historyDetail() = tr("The last 100 symbols you open stay on this device. Clear them in Profile.", "Açtığın son 100 sembol bu cihazda saklanır. Geçmişi Profil’den silebilirsin.")

@Composable
fun InterestControls() {
    val s = AppGraph.settings
    val i by s.personal.interests.collectAsState()
    val recent by s.personal.recent.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    SectionTitle(tr("My markets", "Piyasalarım"))
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { s.editingInterests.value = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(i.markets.joinToString(" · ") { it.label }, color = Fm.text, modifier = Modifier.weight(1f))
                Icon(Icons.Default.Settings, tr("Edit interests", "İlgi alanlarını düzenle"), tint = Fm.cyan)
            }
            SettingToggle(tr("Use viewing history", "İzleme geçmişini kullan"), historyDetail(), i.history) { s.personal.save(i.copy(history = it)) }
            if (recent.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text(tr("Clear history", "Geçmişi sil"), color = Fm.red) }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(tr("Clear viewing history?", "İzleme geçmişi silinsin mi?")) },
        confirmButton = { TextButton(onClick = { s.personal.clear(); confirm = false }) { Text(tr("Clear", "Sil")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Cancel", "İptal")) } })
}

@Composable
fun MarketStrip(active: Market, select: (Market) -> Unit) {
    val i by AppGraph.settings.personal.interests.collectAsState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DropdownChip(active.label, (i.markets + Market.CRYPTO + Market.countries + Market.entries).distinct(), { it.label }, select, optionDetail = { it.description })
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            i.markets.filter { it != active }.forEach { m -> TextButton(onClick = { select(m) }) { Text(m.label, color = Fm.textDim) } }
        }
    }
}
