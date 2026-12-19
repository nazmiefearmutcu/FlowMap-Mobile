package com.nazmiefearmutcu.flowmap.mobile.assistant

import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockDirectory
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockListing

/** Turns "bitcoin", "btc'nin", "Nvidia", "altın" or "NVDAUSDT" into a symbol the app can open. */
object Assets {
    private val alias = mapOf(
        "bitcoin" to "BTCUSDT", "btc" to "BTCUSDT", "ethereum" to "ETHUSDT", "eter" to "ETHUSDT", "ether" to "ETHUSDT", "eth" to "ETHUSDT", "solana" to "SOLUSDT", "ripple" to "XRPUSDT", "dogecoin" to "DOGEUSDT", "doge" to "DOGEUSDT",
        "cardano" to "ADAUSDT", "avalanche" to "AVAXUSDT", "avax" to "AVAXUSDT", "chainlink" to "LINKUSDT", "litecoin" to "LTCUSDT", "shiba" to "1000SHIBUSDT", "shib" to "1000SHIBUSDT", "pepe" to "1000PEPEUSDT", "binance coin" to "BNBUSDT",
        "altin" to "XAUUSDT", "gold" to "XAUUSDT", "ons" to "XAUUSDT", "gumus" to "XAGUSDT", "silver" to "XAGUSDT",
        "nvidia" to "US:NVDA", "apple" to "US:AAPL", "tesla" to "US:TSLA", "microsoft" to "US:MSFT", "google" to "US:GOOGL", "alphabet" to "US:GOOGL", "amazon" to "US:AMZN", "facebook" to "US:META", "netflix" to "US:NFLX",
        "sandisk" to "US:SNDK", "palantir" to "US:PLTR", "coinbase" to "US:COIN", "microstrategy" to "US:MSTR", "intel" to "US:INTC", "micron" to "US:MU", "nasdaq" to "US:QQQ", "s&p" to "US:SPY", "sp500" to "US:SPY", "spx" to "US:SPY",
    )
    /** Everyday words that are also tickers; they count only when typed in capitals. */
    private val words = ("ac al alt ama an ani ara arm art at ay az ben bir bu cal car cat coin daha de dk dur eder en et ev fat fiyat for fun gel gun haber her ile in is it its iyi kac kadar kal kar kur long low max me mi min mu ne net now on one open or oyna play price " +
        "rsi sa saat safe sag see sen short sil sms so ses son sor stop tell the time to tl top uc ust usd usdt uyar ve var ver via what when yap yaz yeni yok you all any are big can day ema macd news key low ask bid now set run top war ai app hepsi oil gas ma ust alti alarm alarmi alarmlar alarmlari alarmlarim kur kurar yarin bugun sabah aksam gece ogle hatirlat hatirlatma uyandir bildir bildirim uyari dakika saniye sonra once grafik grafigi favori favoriler tema koyu acik ekle cikar fener feneri sesi pil sarj mesaj takvim takvime toplanti etkinlik haberler haberleri ozet piyasa endeks korku remind reminder alert alerts notify wake tomorrow today morning evening night minute minutes hour hours chart theme dark light flashlight torch volume battery calendar meeting message call brief market markets gainers losers funding liquidation").split(' ').toSet()
    private val suffix = Regex("'?(?:n?[iu]n|y?[iua e]|[dt][ea]n?|n?[ea]|n?[iu]|l[ae]r|s[iu])$")

    suspend fun perps(): Map<String, String> = runCatching { AppGraph.withVenue(AppGraph.settings.venue.value) { AppGraph.tickers(it.venue, 60_000) }.second.associate { it.base to it.symbol } }.getOrDefault(emptyMap())
    private suspend fun stocks(): List<StockListing> = runCatching { StockDirectory.all() }.getOrDefault(emptyList())

    /** One name or ticker (from Claude or a slot answer); null when nothing matches. */
    suspend fun resolve(query: String): String? {
        val q = query.trim()
        val f = Parse.fold(q)
        val up = f.uppercase().replace("/", "").replace("-", "")
        if (up.startsWith("US:")) return "US:" + up.removePrefix("US:")
        alias[f]?.let { return it }
        val p = perps()
        if (up in p.values) return up
        val equity = p[up]?.let { AppGraph.nonCoinPerps()?.get(it) == "EQUITY" } == true
        if (p[up] != null && !equity) return p[up]
        val s = stocks()
        if (s.any { it.ticker == up }) return "US:$up"
        p[up]?.let { return it }
        return StockDirectory.search(s, q, 1).firstOrNull()?.symbol
    }

    /** Assets named in a sentence, in order. */
    suspend fun find(text: String): List<String> = match(text, perps(), stocks(), AppGraph.nonCoinPerps())

    fun match(text: String, p: Map<String, String>, s: List<StockListing>, nc: Map<String, String>?): List<String> {
        val f = Parse.fold(text)
        val out = LinkedHashMap<Int, String>()
        for ((k, v) in alias) Regex("(?<![a-z\\d])${Regex.escape(k)}(?:'?[a-z]{1,4})?(?![a-z\\d])").find(f)?.let { if (k.length > 3 || it.value == k || '\'' in it.value) out.putIfAbsent(it.range.first, v) }
        for (m in Regex("[A-Za-zÇĞİÖŞÜçğıöşü\\d&]+(?:'[a-zçğıöşü]+)?").findAll(text.replace('’', '\''))) {
            if (m.range.first in out.keys || out.keys.any { it <= m.range.first && m.range.first < it + 4 && it != m.range.first && f.substring(it, m.range.first).none { c -> c == ' ' } }) continue
            val typed = m.value.substringBefore('\'')
            val w = Parse.fold(typed)
            if (w.length < 2 || w.all { it.isDigit() }) continue
            val caps = typed.length >= 2 && typed == typed.uppercase() && typed.any { it.isLetter() }
            if (!caps && w in words) continue
            val up = w.uppercase()
            val hit = when {
                up in p.values -> up
                p[up] != null && nc?.get(p[up]!!) != "EQUITY" && (caps || w.length >= 3) -> p[up]
                (caps || '\'' in m.value) && s.any { it.ticker == up } -> "US:$up"
                w.length in 3..5 && p[up] != null -> if (s.any { it.ticker == up }) "US:$up" else p[up]
                else -> null
            }
            if (hit != null) out[m.range.first] = hit
        }
        // A company by name ("broadcom", "advanced micro devices"): only distinctive words of 5+ letters.
        if (out.isEmpty()) for (w in f.split(Regex("[^a-z]+"))) {
            if (w.length < 5 || w in words) continue
            val stem = listOf(w, w.replace(suffix, "")).filter { it !in words }
            val hit = stem.firstNotNullOfOrNull { x -> if (x.length < 5) null else s.filter { !it.etf && Parse.fold(it.name).split(' ', ',', '.')[0] == x }.minByOrNull { it.ticker.length } }
            if (hit != null) return listOf(hit.symbol)
        }
        return out.toSortedMap().values.distinct()
    }
}
