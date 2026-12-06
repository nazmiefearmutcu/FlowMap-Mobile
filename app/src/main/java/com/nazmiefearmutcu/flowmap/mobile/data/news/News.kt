package com.nazmiefearmutcu.flowmap.mobile.data.news

import android.util.Xml
import com.nazmiefearmutcu.flowmap.mobile.data.FearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.Http
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.sqrt

enum class NewsCategory(private val labelEn: String) {
    CRYPTO("Crypto"),
    MARKETS("Markets"),
    ECONOMY("Economy"),
    CENTRAL_BANKS("Central banks"),
    REGULATION("Regulation");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { CRYPTO -> "Kripto"; MARKETS -> "Piyasalar"; ECONOMY -> "Ekonomi"; CENTRAL_BANKS -> "Merkez bankaları"; REGULATION -> "Düzenleme" })
}

/** Publisher tier, from the Awareness registry: 1 official + top wires, 2 major financial press, 3 quality specialist. */
data class Feed(val publisher: String, val tier: Int, val category: NewsCategory, val url: String)

data class NewsItem(
    val title: String,
    val url: String,
    val publisher: String,
    val tier: Int,
    val category: NewsCategory,
    val published: Long,
    val summary: String,
    val sentiment: Double,
    /** Picture from the feed (media:content, enclosure or the first image in the story), or null. */
    val image: String? = null,
    /** Longer text of the story when the feed carries it (up to 4 000 characters). */
    val content: String = "",
)

/** Several publishers covering the same event, grouped around the highest-tier, earliest report. */
data class Story(val lead: NewsItem, val related: List<NewsItem>) {
    val sources: Int get() = 1 + related.map { it.publisher }.distinct().count { it != lead.publisher }
    val sentiment: Double get() = (listOf(lead) + related).map { it.sentiment }.average()
    val latest: Long get() = maxOf(lead.published, related.maxOfOrNull { it.published } ?: 0L)
    val image: String? get() = lead.image ?: related.firstNotNullOfOrNull { it.image }

    /**
     * Importance for "most important first": publisher tier, how many publishers carry the
     * story, market-moving topics and how strongly toned it is, fading with age. Deterministic.
     */
    fun importance(now: Long = System.currentTimeMillis()): Double {
        val tierW = when (lead.tier) { 1 -> 3.0; 2 -> 2.0; else -> 1.0 }
        val text = (lead.title + " " + lead.summary).lowercase(Locale.US)
        val topics = IMPACT.count { it in text }.coerceAtMost(3)
        val hours = if (latest > 0) (now - latest) / 3_600_000.0 else 48.0
        return (tierW + 1.5 * (sources - 1) + 1.2 * topics + 2.0 * kotlin.math.abs(sentiment)) / (1.0 + hours / 12.0)
    }

    companion object {
        private val IMPACT = listOf(
            "federal reserve", "the fed", "powell", "rate cut", "rate hike", "interest rate", "inflation", "cpi", "jobs report", "payrolls", "gdp",
            "recession", "tariff", "sec ", "etf", "bitcoin", "ether", "nvidia", "apple", "microsoft", "earnings", "bankrupt", "hack", "war", "sanction", "ecb", "opec",
        )
    }
}

data class FeedHealth(val ok: Int, val failed: Int)

/**
 * Curated feeds (English, tiers 1–3) taken from the Awareness publisher registry.
 * Each URL was verified live by Awareness; only public RSS/Atom is used.
 */
object FeedRegistry {
    val feeds = listOf(
        Feed("CoinDesk", 3, NewsCategory.CRYPTO, "https://www.coindesk.com/arc/outboundfeeds/rss/"),
        Feed("Cointelegraph", 3, NewsCategory.CRYPTO, "https://cointelegraph.com/rss"),
        Feed("Decrypt", 3, NewsCategory.CRYPTO, "https://decrypt.co/feed"),
        Feed("The Block", 3, NewsCategory.CRYPTO, "https://www.theblock.co/rss.xml"),
        Feed("Bloomberg", 1, NewsCategory.MARKETS, "https://feeds.bloomberg.com/markets/news.rss"),
        Feed("The Wall Street Journal", 2, NewsCategory.MARKETS, "https://feeds.a.dj.com/rss/RSSMarketsMain.xml"),
        Feed("CNBC", 2, NewsCategory.MARKETS, "https://www.cnbc.com/id/100003114/device/rss/rss.html"),
        Feed("MarketWatch", 2, NewsCategory.MARKETS, "https://feeds.content.dowjones.io/public/rss/mw_topstories"),
        Feed("Financial Times", 2, NewsCategory.MARKETS, "https://www.ft.com/markets?format=rss"),
        Feed("Bloomberg", 1, NewsCategory.ECONOMY, "https://feeds.bloomberg.com/economics/news.rss"),
        Feed("CNBC", 2, NewsCategory.ECONOMY, "https://www.cnbc.com/id/20910258/device/rss/rss.html"),
        Feed("Financial Times", 2, NewsCategory.ECONOMY, "https://www.ft.com/global-economy?format=rss"),
        Feed("The Economist", 2, NewsCategory.ECONOMY, "https://www.economist.com/finance-and-economics/rss.xml"),
        Feed("Federal Reserve", 1, NewsCategory.CENTRAL_BANKS, "https://www.federalreserve.gov/feeds/press_all.xml"),
        Feed("European Central Bank", 1, NewsCategory.CENTRAL_BANKS, "https://www.ecb.europa.eu/rss/press.html"),
        Feed("Bank of England", 1, NewsCategory.CENTRAL_BANKS, "https://www.bankofengland.co.uk/rss/news"),
        Feed("Bank of Japan", 1, NewsCategory.CENTRAL_BANKS, "https://www.boj.or.jp/en/rss/whatsnew.xml"),
        Feed("U.S. SEC", 1, NewsCategory.REGULATION, "https://www.sec.gov/news/pressreleases.rss"),
        Feed("CryptoSlate", 3, NewsCategory.CRYPTO, "https://cryptoslate.com/feed/"),
        Feed("Bitcoin Magazine", 3, NewsCategory.CRYPTO, "https://bitcoinmagazine.com/feed"),
        Feed("Investing.com", 3, NewsCategory.CRYPTO, "https://www.investing.com/rss/news_301.rss"),
        Feed("Investing.com", 3, NewsCategory.MARKETS, "https://www.investing.com/rss/news_25.rss"),
        Feed("Benzinga", 3, NewsCategory.MARKETS, "https://www.benzinga.com/feed"),
        Feed("CNBC", 2, NewsCategory.MARKETS, "https://www.cnbc.com/id/19854910/device/rss/rss.html"),
    )
}

/**
 * Headline tone from finance word rules: phrases first ("record high", "rate cut", "misses
 * estimates"), then single words, with negation ("not", "fails to") flipping the next three
 * words. Ambiguous words ("high", "record", "cut", "risk", "inflation") count only inside a
 * phrase. The title weighs twice the summary. Deterministic: the same text always scores the same.
 */
object Sentiment {
    private val positivePhrases = listOf(
        "record high", "all-time high", "all time high", "new high", "rate cut", "rate cuts", "cuts rates", "cut rates", "beats estimates", "beat estimates",
        "beats expectations", "beat expectations", "tops estimates", "better than expected", "better-than-expected", "raises guidance", "raised guidance",
        "etf approval", "approves etf", "short squeeze", "inflation cools", "inflation eases", "cooling inflation", "soft landing", "buyback", "share repurchase",
        "upgraded to buy", "price target raised", "raises price target", "strong demand", "record profit", "record revenue", "trade deal", "ceasefire",
    )
    private val negativePhrases = listOf(
        "record low", "all-time low", "rate hike", "rate hikes", "raises rates", "misses estimates", "missed estimates", "misses expectations", "worse than expected",
        "worse-than-expected", "cuts guidance", "cut guidance", "lowers guidance", "job cuts", "cuts jobs", "layoffs", "lays off", "hot inflation", "inflation rises",
        "inflation jumps", "inflation accelerates", "sticky inflation", "price target cut", "downgraded to sell", "files for bankruptcy", "bank run", "margin call",
        "trade war", "sell-off", "selloff", "bear market", "death cross",
    )
    private val positive = setOf(
        "surge", "surges", "surged", "soar", "soars", "soared", "rally", "rallies", "rallied", "jump", "jumps", "jumped", "climb", "climbs", "climbed",
        "gain", "gains", "gained", "rise", "rises", "rose", "rising", "rebound", "rebounds", "rebounded", "recover", "recovers", "recovered", "recovery",
        "beat", "beats", "strong", "stronger", "strongest", "growth", "boost", "boosts", "boosted", "upgrade", "upgrades", "upgraded", "approval", "approved",
        "approves", "inflows", "bullish", "optimism", "optimistic", "profit", "profits", "profitable", "expands", "expansion", "outperform", "outperforms",
        "breakout", "milestone", "adoption", "wins", "win", "partnership", "launches", "record-breaking",
    )
    private val negative = setOf(
        "fall", "falls", "fell", "falling", "drop", "drops", "dropped", "plunge", "plunges", "plunged", "slump", "slumps", "slumped", "crash", "crashes",
        "crashed", "tumble", "tumbles", "tumbled", "slide", "slides", "slid", "sink", "sinks", "sank", "decline", "declines", "declined", "loss", "losses",
        "lose", "loses", "weak", "weaker", "weakest", "miss", "misses", "missed", "downgrade", "downgrades", "downgraded", "outflows", "bearish", "fear",
        "fears", "hack", "hacked", "exploit", "exploited", "lawsuit", "sues", "sued", "fraud", "probe", "investigation", "charged", "ban", "bans", "banned",
        "default", "defaults", "recession", "liquidated", "liquidations", "warning", "warns", "warned", "crisis", "tariff", "tariffs", "bankruptcy",
        "bankrupt", "collapse", "collapses", "collapsed", "scandal", "delisted", "delist", "halted", "outage", "stolen", "panic", "volatile", "turmoil",
    )
    private val negators = setOf("not", "no", "never", "without", "fails", "failed", "fail", "unlikely", "despite")

    private fun words(text: String): List<String> = text.lowercase(Locale.US).split(Regex("[^a-z\\-]+")).filter { it.isNotBlank() }

    /** Raw positive minus negative hits of one text. */
    private fun hits(text: String): Pair<Int, Int> {
        var t = " " + text.lowercase(Locale.US).replace(Regex("[^a-z\\- ]+"), " ") + " "
        var p = 0
        var n = 0
        for (ph in positivePhrases) while (" $ph " in t) { p++; t = t.replaceFirst(" $ph ", " ") }
        for (ph in negativePhrases) while (" $ph " in t) { n++; t = t.replaceFirst(" $ph ", " ") }
        val w = words(t)
        var flip = 0
        for (x in w) {
            if (x in negators) { flip = 3; continue }
            val pos = x in positive
            val neg = x in negative
            if (pos || neg) { if ((pos && flip == 0) || (neg && flip > 0)) p++ else n++ }
            if (flip > 0) flip--
        }
        return p to n
    }

    /** Score in [-1, 1]; 0 when no rule matches. */
    fun score(title: String, summary: String = ""): Double {
        val (tp, tn) = hits(title)
        val (sp, sn) = hits(summary)
        val p = 2 * tp + sp
        val n = 2 * tn + sn
        if (p + n == 0) return 0.0
        return ((p - n) / sqrt((p + n).toDouble() + 2.0)).coerceIn(-1.0, 1.0)
    }

    /** One text (title only), for callers that have no summary. */
    fun score(text: String): Double = score(text, "")
}

object NewsQuality {
    private val promo = listOf(
        "price prediction", "could reach", "presale", "pre-sale", "sponsored", "giveaway", "best crypto to buy",
        "top crypto to buy", "100x", "1000x", "next big", "don't miss", "press release", "airdrop guide",
    )

    /** Awareness quality gate: no promotional or near-empty headlines. */
    fun accept(title: String): Boolean {
        val t = title.lowercase(Locale.US)
        if (t.split(' ').count { it.isNotBlank() } < 4) return false
        return promo.none { it in t }
    }
}

object StoryClusterer {
    private val stop = setOf(
        "the", "and", "for", "with", "from", "that", "this", "into", "over", "after", "amid", "says", "said", "will", "its", "are",
        "was", "has", "have", "new", "how", "why", "what", "who", "more", "than", "but", "not", "you", "your", "about", "as", "on",
    )

    fun tokens(title: String): Set<String> =
        title.lowercase(Locale.US).split(Regex("[^a-z0-9$]+")).filter { it.length >= 3 && it !in stop }.toSet()

    fun similar(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val inter = a.intersect(b).size.toDouble()
        return inter >= 3 && inter / (a.size + b.size - inter) >= 0.34
    }

    fun cluster(items: List<NewsItem>): List<Story> {
        val sorted = items.sortedWith(compareBy<NewsItem> { it.tier }.thenBy { it.published })
        val groups = ArrayList<Pair<Set<String>, MutableList<NewsItem>>>()
        for (it in sorted) {
            val tk = tokens(it.title)
            val g = groups.firstOrNull { (lead, _) -> similar(lead, tk) }
            if (g != null) g.second += it else groups += tk to mutableListOf(it)
        }
        return groups.map { (_, list) -> Story(list.first(), list.drop(1)) }.sortedByDescending { it.latest }
    }
}

object FeedParser {
    private val datePatterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss zzz",
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mmXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "EEE, dd MMM yyyy HH:mm Z",
    )

    fun parseDate(s: String?): Long {
        if (s.isNullOrBlank()) return 0L
        // RFC 822 allows "Z", "UT" and "GMT" as zones; SimpleDateFormat's Z wants a numeric offset.
        val v = s.trim().replace(Regex(" (Z|UT|UTC|GMT)$"), " +0000")
        for (p in datePatterns) {
            try {
                val f = SimpleDateFormat(p, Locale.US)
                if (p.endsWith("'Z'")) f.timeZone = java.util.TimeZone.getTimeZone("UTC")
                return f.parse(v)?.time ?: continue
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private val namedEntities = mapOf(
        "&nbsp;" to " ", "&amp;" to "&", "&quot;" to "\"", "&apos;" to "'", "&lt;" to "<", "&gt;" to ">",
        "&rsquo;" to "’", "&lsquo;" to "‘", "&rdquo;" to "”", "&ldquo;" to "“",
        "&mdash;" to "—", "&ndash;" to "–", "&hellip;" to "…",
    )

    fun stripHtml(s: String): String {
        var t = s.replace(Regex("<[^>]+>"), " ")
        for ((k, v) in namedEntities) t = t.replace(k, v)
        t = t.replace(Regex("&#(x?)([0-9a-fA-F]+);")) { m ->
            val code = m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        return t.replace(Regex("[ \\t\\r\\n]+"), " ").trim()
    }

    /**
     * Parses RSS 2.0, RSS 1.0 (RDF) and Atom into (title, link, date, summary). Only direct children
     * of an item are read, so nested elements such as media:title never leak into the headline.
     * Relaxed mode keeps undeclared HTML entities (&rsquo;) from aborting the rest of the feed.
     */
    fun parse(xml: String): List<RawEntry> {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        runCatching { p.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        p.setInput(StringReader(xml))
        val out = ArrayList<RawEntry>()
        var itemDepth = -1
        var title = ""
        var link = ""
        var date = ""
        var summary = ""
        var content = ""
        var image: String? = null
        var field = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val name = p.name.substringAfter(':')
                    if (itemDepth < 0 && (name == "item" || name == "entry")) {
                        itemDepth = p.depth; title = ""; link = ""; date = ""; summary = ""; content = ""; image = null; field = ""
                    } else if (itemDepth >= 0 && image == null && (p.name == "media:content" || p.name == "media:thumbnail" || p.name == "enclosure")) {
                        // Pictures can sit in a media:group, so any depth inside the item counts.
                        val url = p.getAttributeValue(null, "url")
                        val type = p.getAttributeValue(null, "type") ?: ""
                        val medium = p.getAttributeValue(null, "medium") ?: ""
                        if (url != null && url.startsWith("http") && (type.startsWith("image") || medium == "image" || p.name == "media:thumbnail" || (type.isEmpty() && medium.isEmpty() && Regex("\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE).containsMatchIn(url)))) image = url
                    } else if (itemDepth >= 0 && p.depth == itemDepth + 1) {
                        // Exact element names: a namespaced look-alike (media:title) is not a field.
                        field = when (p.name) {
                            "title" -> "title"
                            "link" -> "link"
                            "pubDate", "published", "updated", "dc:date" -> "date"
                            "description", "summary" -> "summary"
                            "content", "content:encoded" -> "content"
                            else -> ""
                        }
                        if (field == "link") {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            if (href != null && (rel == null || rel == "alternate") && link.isEmpty()) link = href
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> if (itemDepth >= 0 && p.depth == itemDepth + 1) {
                    val t = p.text ?: ""
                    when (field) {
                        "title" -> title += t
                        "link" -> if (t.isNotBlank() && link.isEmpty()) link = t.trim()
                        "date" -> if (date.isBlank()) date = t
                        "summary" -> if (summary.length < 4000) summary += t
                        "content" -> if (content.length < 12000) content += t
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = p.name.substringAfter(':')
                    if (itemDepth >= 0 && p.depth == itemDepth && (name == "item" || name == "entry")) {
                        itemDepth = -1
                        if (title.isNotBlank() && link.isNotBlank()) {
                            val img = image ?: firstImage(content) ?: firstImage(summary)
                            val body = stripHtml(content.ifBlank { summary })
                            out += RawEntry(stripHtml(title), link.trim(), parseDate(date), stripHtml(summary).take(280), img, body.take(4000))
                        }
                    } else if (itemDepth >= 0 && p.depth == itemDepth + 1) {
                        field = ""
                    }
                }
            }
            // next() folds CDATA and entity references into TEXT events.
            ev = try {
                p.next()
            } catch (_: Exception) {
                XmlPullParser.END_DOCUMENT
            }
        }
        return out
    }

    data class RawEntry(val title: String, val link: String, val published: Long, val summary: String, val image: String? = null, val content: String = "")

    private val imgTag = Regex("<img[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

    /** First picture in an HTML fragment (skipping tracking pixels and icons). */
    fun firstImage(html: String): String? = imgTag.findAll(html).map { it.groupValues[1].replace("&amp;", "&") }
        .firstOrNull { it.startsWith("http") && !it.contains("pixel") && !it.contains("feedburner") && !it.endsWith(".gif") }
}

object NewsRepository {
    data class Result(val stories: List<Story>, val health: FeedHealth, val fetchedAt: Long)

    suspend fun load(maxAgeHours: Int = 72): Result = coroutineScope {
        val cutoff = System.currentTimeMillis() - maxAgeHours * 3_600_000L
        val results = FeedRegistry.feeds.map { feed ->
            async {
                withTimeoutOrNull(15_000) {
                    try {
                        FeedParser.parse(Http.get(feed.url)).mapNotNull { e ->
                            if (!NewsQuality.accept(e.title)) return@mapNotNull null
                            // Undated entries are kept but never presented as new: they sort last.
                            val ts = e.published
                            if (ts in 1 until cutoff) return@mapNotNull null
                            NewsItem(e.title, e.link, feed.publisher, feed.tier, feed.category, ts, e.summary, Sentiment.score(e.title, e.summary), e.image, e.content)
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        }.awaitAll()
        val items = results.filterNotNull().flatten().distinctBy { it.url }
        Result(StoryClusterer.cluster(items), FeedHealth(results.count { it != null }, results.count { it == null }), System.currentTimeMillis())
    }
}

object FearGreedRepository {
    private fun label(c: String): String = when (c.lowercase(Locale.US)) {
        "extreme fear" -> com.nazmiefearmutcu.flowmap.mobile.core.tr("Extreme fear", "Aşırı korku")
        "fear" -> com.nazmiefearmutcu.flowmap.mobile.core.tr("Fear", "Korku")
        "neutral" -> com.nazmiefearmutcu.flowmap.mobile.core.tr("Neutral", "Nötr")
        "greed" -> com.nazmiefearmutcu.flowmap.mobile.core.tr("Greed", "Açgözlülük")
        "extreme greed" -> com.nazmiefearmutcu.flowmap.mobile.core.tr("Extreme greed", "Aşırı açgözlülük")
        else -> c
    }

    /** Crypto Fear & Greed Index by alternative.me; newest first in the API, returned oldest first. */
    suspend fun history(days: Int = 60): List<FearGreed> {
        val o = JSONObject(Http.get("https://api.alternative.me/fng/?limit=$days"))
        val arr = o.getJSONArray("data")
        return List(arr.length()) { i ->
            arr.getJSONObject(i).let { FearGreed(it.getString("value").toInt(), label(it.getString("value_classification")), it.getString("timestamp").toLong() * 1000) }
        }.sortedBy { it.t }
    }
}

/**
 * The picture an article page declares for sharing (og:image), for feeds that carry none. Only
 * the first 96 KB of the page are read; results (including "none") are cached for the session.
 */
object ArticleImages {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val gate = kotlinx.coroutines.sync.Semaphore(3)
    private val og = Regex("<meta[^>]+(?:property|name)=[\"'](?:og:image|twitter:image)[\"'][^>]*content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val og2 = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]*(?:property|name)=[\"'](?:og:image|twitter:image)[\"']", RegexOption.IGNORE_CASE)

    suspend fun find(url: String): String? {
        cache[url]?.let { return it.ifEmpty { null } }
        val found = gate.withPermit {
            runCatching {
                val html = Http.getRange(url, 96_000)
                (og.find(html) ?: og2.find(html))?.groupValues?.get(1)?.replace("&amp;", "&")?.takeIf { it.startsWith("http") }
            }.getOrNull()
        }
        cache[url] = found ?: ""
        return found
    }
}
