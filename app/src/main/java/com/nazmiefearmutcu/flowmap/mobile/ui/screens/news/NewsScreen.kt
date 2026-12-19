package com.nazmiefearmutcu.flowmap.mobile.ui.screens.news

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import com.nazmiefearmutcu.flowmap.mobile.data.news.ArticleImages
import com.nazmiefearmutcu.flowmap.mobile.ui.components.NetImage
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefString
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.openUrl
import com.nazmiefearmutcu.flowmap.mobile.data.FearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.news.FearGreedRepository
import com.nazmiefearmutcu.flowmap.mobile.data.news.FeedHealth
import com.nazmiefearmutcu.flowmap.mobile.data.news.NewsCategory
import com.nazmiefearmutcu.flowmap.mobile.data.news.NewsRepository
import com.nazmiefearmutcu.flowmap.mobile.data.news.Story
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Card
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SplitBar
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NewsUi(
    val loading: Boolean = true,
    val stories: List<Story> = emptyList(),
    val health: FeedHealth? = null,
    val fetchedAt: Long = 0L,
    val fng: FearGreed? = null,
    val error: String? = null,
)

class NewsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(NewsUi())
    val ui = _ui.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(loading = true, error = null)
            val fng = try { FearGreedRepository.history(1).lastOrNull() } catch (_: Exception) { _ui.value.fng }
            try {
                val r = NewsRepository.load()
                _ui.value = NewsUi(false, r.stories, r.health, r.fetchedAt, fng, if (r.stories.isEmpty()) tr("No stories could be loaded. Check your connection.", "Hiç haber yüklenemedi. Bağlantını kontrol et.") else null)
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(loading = false, fng = fng, error = tr("News unavailable: ${e.message}", "Haberler alınamadı: ${e.message}"))
            }
        }
    }
}

/** Sort orders, like a shop's "sort by". */
private enum class NewsSort(private val en: String, private val trk: String) {
    IMPORTANT("Most important first", "En önemliden önemsize"), NEWEST("Newest first", "En yeni"), OLDEST("Oldest first", "En eski"),
    SOURCES("Most sources", "En çok kaynak"), POSITIVE("Most positive", "En olumlu"), NEGATIVE("Most negative", "En olumsuz");
    val label: String get() = tr(en, trk)
}

private enum class Tone(private val en: String, private val trk: String) {
    ALL("All", "Tümü"), POSITIVE("Positive", "Olumlu"), NEGATIVE("Negative", "Olumsuz"), NEUTRAL("Neutral", "Nötr");
    val label: String get() = tr(en, trk)
}

private const val TONE_CUT = 0.15

/**
 * News from tiered publishers, quality-gated and clustered into stories, with pictures. A sort
 * button orders them (most important, newest, most sources, most positive or negative) and a
 * filter button picks categories and tone; both choices are kept. Tap a story to read it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen() {
    val vm: NewsViewModel = viewModel { NewsViewModel() }
    val ui by vm.ui.collectAsState()
    val ctx = LocalContext.current
    var sortIx by rememberPrefInt("news.sort", NewsSort.IMPORTANT.ordinal)
    var toneIx by rememberPrefInt("news.tone", 0)
    val market by com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.market.collectAsState()
    val defaults = if (market.isStock) NewsCategory.entries.filter { it != NewsCategory.CRYPTO }.joinToString(",") { it.name } else ""
    var catPref by rememberPrefString(if (market.isStock) "news.cats.stocks" else "news.cats", defaults)
    val cats = catPref.split(',').mapNotNull { n -> NewsCategory.entries.firstOrNull { it.name == n } }.toSet()
    var sheet by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Story?>(null) }
    val sort = NewsSort.entries.getOrElse(sortIx) { NewsSort.IMPORTANT }
    val tone = Tone.entries.getOrElse(toneIx) { Tone.ALL }
    val now = ui.fetchedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
    val filtered = ui.stories.filter { s ->
        (cats.isEmpty() || s.lead.category in cats || s.related.any { it.category in cats }) &&
            when (tone) { Tone.ALL -> true; Tone.POSITIVE -> s.sentiment > TONE_CUT; Tone.NEGATIVE -> s.sentiment < -TONE_CUT; Tone.NEUTRAL -> kotlin.math.abs(s.sentiment) <= TONE_CUT }
    }
    val shown = when (sort) {
        NewsSort.IMPORTANT -> filtered.sortedByDescending { it.importance(now) }
        NewsSort.NEWEST -> filtered.sortedByDescending { it.latest }
        NewsSort.OLDEST -> filtered.sortedBy { if (it.latest > 0) it.latest else Long.MAX_VALUE }
        NewsSort.SOURCES -> filtered.sortedWith(compareByDescending<Story> { it.sources }.thenByDescending { it.latest })
        NewsSort.POSITIVE -> filtered.sortedByDescending { it.sentiment }
        NewsSort.NEGATIVE -> filtered.sortedBy { it.sentiment }
    }
    val pos = filtered.count { it.sentiment > TONE_CUT }
    val neg = filtered.count { it.sentiment < -TONE_CUT }

    PullToRefreshBox(isRefreshing = ui.loading && ui.stories.isNotEmpty(), onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("News", "Haberler"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text(
                            ui.health?.let { tr("${it.ok} of ${it.ok + it.failed} feeds · updated ${Fmt.timeMin(ui.fetchedAt)}", "${it.ok + it.failed} kaynaktan ${it.ok} · güncellendi ${Fmt.timeMin(ui.fetchedAt)}") } ?: tr("Tier 1–3 publishers only", "Yalnızca 1–3. kademe yayıncılar"),
                            color = Fm.textDim, fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = { sheet = "filter" }) { Icon(Icons.Default.FilterList, tr("Filter", "Filtre"), tint = if (cats.isNotEmpty() || tone != Tone.ALL) Fm.cyan else Fm.text) }
                    IconButton(onClick = { sheet = "sort" }) { Icon(Icons.AutoMirrored.Filled.Sort, tr("Sort", "Sırala"), tint = Fm.text) }
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(12.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tr("Headline tone", "Başlık tonu"), color = Fm.textDim, fontSize = 12.sp)
                                Text(tr("$pos positive · $neg negative · ${filtered.size - pos - neg} neutral", "$pos olumlu · $neg olumsuz · ${filtered.size - pos - neg} nötr"), color = Fm.text, fontSize = 14.sp)
                            }
                            if (!market.isStock) ui.fng?.let {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(tr("Crypto · Alternative.me", "Kripto · Alternative.me"), color = Fm.textDim, fontSize = 12.sp)
                                    Text("${it.value} · ${it.label}", color = Fm.yellow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        SplitBar(if (pos + neg > 0) pos / (pos + neg).toFloat() else 0.5f, Fm.buy, Fm.sell)
                        Text(tr("Tone comes from finance word rules on each headline and summary (phrases such as \"rate cut\" or \"misses estimates\", with negation).", "Ton, her başlık ve özetteki finans kelime kurallarından gelir (\"faiz indirimi\" ya da \"beklentiyi karşılayamadı\" gibi ifadeler, olumsuzlama dahil)."), color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            item {
                Text(
                    tr("${shown.size} stories · ${sort.label.lowercase()}", "${shown.size} haber · ${sort.label.lowercase()}") + (if (cats.isNotEmpty()) " · " + cats.joinToString { it.label } else "") + (if (tone != Tone.ALL) " · " + tone.label else ""),
                    color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp),
                )
                ui.error?.let { ErrorBanner(it, onRetry = vm::refresh, modifier = Modifier.padding(12.dp)) }
                if (ui.loading && ui.stories.isEmpty()) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Fm.cyan) }
            }
            items(shown.take(150), key = { it.lead.url }) { s -> StoryCard(s) { open = s } }
        }
    }
    open?.let { s -> StorySheet(s, { url -> ctx.openUrl(url) }) { open = null } }
    when (sheet) {
        "sort" -> FmSheet({ sheet = null }, tr("Sort by", "Sırala")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                NewsSort.entries.forEach { o -> ChoiceRow(o.label, sort == o) { sortIx = o.ordinal; sheet = null } }
            }
        }
        "filter" -> FmSheet({ sheet = null }, tr("Filter", "Filtre")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Categories", "Kategoriler"), color = Fm.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                NewsCategory.entries.forEach { c ->
                    ChoiceRow(c.label, c in cats) { catPref = (if (c in cats) cats - c else cats + c).joinToString(",") { it.name } }
                }
                if (cats.isNotEmpty()) TextButton(onClick = { catPref = "" }) { Text(tr("All categories", "Tüm kategoriler"), color = Fm.cyan) }
                Text(tr("Tone", "Ton"), color = Fm.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                Segmented(Tone.entries.map { it.label }, tone.ordinal, { toneIx = it })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) Fm.cyan.copy(alpha = 0.12f) else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (selected) Fm.cyan else Fm.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Default.Check, null, tint = Fm.cyan)
    }
}

/** The story's own picture, or the article page's share image when the feed has none. */
@Composable
private fun storyImage(s: Story): String? {
    val feed = s.image
    val page by androidx.compose.runtime.produceState<String?>(null, s.lead.url, feed) { if (feed == null) value = ArticleImages.find(s.lead.url) }
    return feed ?: page
}

private fun toneColor(v: Double) = when {
    v > TONE_CUT -> Fm.buy
    v < -TONE_CUT -> Fm.sell
    else -> Fm.textFaint
}

@Composable
private fun StoryCard(s: Story, onOpen: () -> Unit) {
    val img = storyImage(s)
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TierBadge(s.lead.tier)
                    Text(s.lead.publisher, color = Fm.cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Box(Modifier.size(8.dp).clip(CircleShape).background(toneColor(s.sentiment)))
                }
                Text("${s.lead.category.label} · ${if (s.lead.published > 0) Fmt.ago(s.lead.published) else tr("undated", "tarihsiz")}", color = Fm.textDim, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(s.lead.title, color = Fm.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            if (img != null) {
                Spacer(Modifier.width(10.dp))
                NetImage(img, Modifier.size(width = 108.dp, height = 78.dp).clip(RoundedCornerShape(10.dp)))
            }
        }
        if (s.lead.summary.isNotBlank()) {
            Text(s.lead.summary, color = Fm.textDim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        if (s.related.isNotEmpty()) {
            Text(
                tr("+${s.related.size} more from ${s.related.map { it.publisher }.distinct().joinToString(", ")}", "${s.related.map { it.publisher }.distinct().joinToString(", ")} kaynaklarından +${s.related.size} haber daha"),
                color = Fm.textFaint, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A story read inside the app: picture, full text when the feed carries it, and every source. */
@Composable
private fun StorySheet(s: Story, openUrl: (String) -> Unit, onDismiss: () -> Unit) {
    val img = storyImage(s)
    FmSheet(onDismiss, s.lead.publisher) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (img != null) NetImage(img, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TierBadge(s.lead.tier)
                Text("${s.lead.category.label} · ${if (s.lead.published > 0) Fmt.dateTime(s.lead.published) else tr("undated", "tarihsiz")}", color = Fm.textDim, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                val t = s.sentiment
                Text(if (t > TONE_CUT) tr("Positive", "Olumlu") else if (t < -TONE_CUT) tr("Negative", "Olumsuz") else tr("Neutral", "Nötr"), color = toneColor(t), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(s.lead.title, color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
            Spacer(Modifier.height(8.dp))
            val body = s.lead.content.ifBlank { s.lead.summary }
            if (body.isNotBlank()) Text(body, color = Fm.text, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { openUrl(s.lead.url) }) { Text(tr("Read the full story on ${s.lead.publisher} ↗", "Haberin tamamını ${s.lead.publisher} sitesinde oku ↗"), color = Fm.cyan, fontWeight = FontWeight.SemiBold) }
            if (s.related.isNotEmpty()) {
                Text(tr("Also reported by", "Ayrıca haber yapanlar"), color = Fm.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                s.related.forEach { r ->
                    Column(Modifier.fillMaxWidth().clickable { openUrl(r.url) }.padding(vertical = 8.dp)) {
                        Text(r.publisher, color = Fm.cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(r.title, color = Fm.text, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TierBadge(tier: Int) {
    val c = when (tier) {
        1 -> Fm.yellow
        2 -> Fm.cyan
        else -> Fm.textDim
    }
    Box(Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, c, RoundedCornerShape(4.dp)).background(Color.Transparent).padding(horizontal = 4.dp, vertical = 1.dp)) {
        Text("T$tier", color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
