package com.nazmiefearmutcu.flowmap.mobile.assistant

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** One tool the brain wants to run. */
class Call(val tool: String, val args: JSONObject = JSONObject())

/** What to do about a message: run [calls], or just answer with [say]. [unknown] means it was not understood. */
class Turn(val calls: List<Call> = emptyList(), val say: String? = null, val unknown: Boolean = false)

/**
 * The built-in brain: understands Turkish and English requests with grammar rules, on the phone,
 * without a key or a server. It keeps the last asset ("peki RSI?") and asks for what is missing
 * ("Hangi fiyatta?"). It does not chat freely; that is what connecting Claude is for.
 *
 * [find] lists the assets named in a text and [price] gives a current price (used to read "1.250").
 */
class LocalBrain(
    private val find: suspend (String) -> List<String> = Assets::find,
    private val price: suspend (String) -> Double = { runCatching { MarketFacts.quote(it).last }.getOrDefault(Double.NaN) },
    private val clock: () -> LocalDateTime = LocalDateTime::now,
) {
    private var symbol: String? = null

    /** A question in progress: the call so far and what is still missing (value, when, symbol, text). */
    private class Pending(val tool: String, val args: JSONObject, val missing: String)
    private var pending: Pending? = null

    private fun args(vararg p: Pair<String, Any?>) = JSONObject().apply { p.forEach { (k, v) -> if (v != null) put(k, v) } }
    private fun one(tool: String, vararg p: Pair<String, Any?>) = Turn(listOf(Call(tool, args(*p))))
    private fun ask(question: String, tool: String, a: JSONObject, missing: String): Turn { pending = Pending(tool, a, missing); return Turn(say = question) }
    private fun iso(t: LocalDateTime) = t.truncatedTo(ChronoUnit.SECONDS).toString()
    private fun String.has(rx: String) = Regex(rx).containsMatchIn(this)

    private val verb = "haber ver|haber et|haberim ol|bildir|uyar|alarm|soyle|notify|alert|tell me|let me know|uyandir|cal(sin|dir)|\\bring\\b|wake"
    private val cond = "\\b(ol(ur|un|dug)|gel(ir|in|dig)|cik(ar|in|tig)|dus(er|un|tug)|in(er|in|dig)|gec(er|in|tig)|ulas(ir|in|tig)|deg(er|in|dig)|as(ar|in|tig)|kir(ar|in|dig)|yuksel(ir|in|dig)|gerile(r|yin|dig)|art(ar|in|tig)|hits?\\b|reach|drops?\\b|falls?\\b|goes\\b|above\\b|below\\b|under\\b|over\\b|rises?\\b|oyna|hareket|moves?\\b)"
    private val down = "\\b(dus|in(er|in|dig)|alti(na|nda)?\\b|gerile|below|under|drops?|falls?|lower)"
    private val up = "\\b(yuksel|art(ar|in|tig)|cik(ar|in|tig)|ust(u|un)|as(ar|in|tig)|gec(er|in|tig)|above|over|rises?|higher)"
    private val ringing = "\\balarm|uyandir|cal(sin|dir)|\\bzil\\b|\\bring\\b|wake"

    suspend fun think(text: String): Turn {
        val f = Parse.fold(text.trim())
        val t = Parse.digits(f)
        val src = if (t == f) text.trim() else t
        pending?.let { p -> pending = null; resume(p, t, src)?.let { return it } }
        val named = find(text)
        named.firstOrNull()?.let { symbol = it }

        // "70 bin olursa haber ver ve 60 bine düşerse alarm çal"
        val parts = t.split(Regex(" ve | and "))
        if (parts.size in 2..4 && t.has(verb) && parts.all { Parse.numbers(it).isNotEmpty() && it.has(cond) }) {
            val calls = parts.zip(text.trim().split(Regex("(?i) ve | and ")).let { if (it.size == parts.size) it else parts }).flatMap { (p, raw) -> alert(p, find(raw).firstOrNull() ?: symbol, if (p.has(verb)) p else t)?.calls.orEmpty() }
            if (calls.size >= 2) return Turn(calls)
        }
        return small(t) ?: manage(t, named) ?: phone(t, src) ?: schedule(t, src, named) ?: app(t, named) ?: market(t, named) ?: launch(t, src)
            ?: Turn(unknown = true, say = tr("I did not understand that. Try: “tell me when BTC hits 70k”, “wake me at 7”, “NVDA price”, “ETH 4h RSI”.", "Bunu anlamadım. Şöyle deneyebilirsin: “BTC 70 bin olunca haber ver”, “yarın 7'de alarm kur”, “NVDA kaç”, “ETH 4 saatlik RSI”."))
    }

    private suspend fun resume(p: Pending, t: String, src: String): Turn? {
        if (t.has("^(vazgec|bosver|iptal|yok|hayir|cancel|never ?mind|no)\\b")) return Turn(say = tr("OK, dropped.", "Tamam, vazgeçtim."))
        val a = p.args
        when (p.missing) {
            "value" -> {
                val n = Parse.numbers(t).firstOrNull() ?: return null
                if (find(src).any { it != a.optString("symbol") }) return null
                return alert("$t olursa", a.getString("symbol"), if (a.optBoolean("ring")) "alarm" else "haber ver", n)
            }
            "when" -> {
                val w = Parse.time(t, clock(), a.optBoolean("ring")) ?: Parse.numbers(t).firstOrNull()?.let { Parse.time("saat " + t.substring(it.range).trim(), clock(), a.optBoolean("ring")) } ?: return null
                return Turn(listOf(Call(p.tool, a.put("at", iso(w.at)).put("days", JSONArray(w.days.sorted())))))
            }
            "symbol" -> { val s = find(src).firstOrNull() ?: return null; symbol = s; return Turn(listOf(Call(p.tool, a.put("symbol", s)))) }
            else -> return Turn(listOf(Call(p.tool, a.put(p.missing, src))))
        }
    }

    private fun small(t: String): Turn? = when {
        t.has("^(merhaba|selam|slm|hey|hi|hello|gunaydin|iyi aksamlar)\\W*$") -> Turn(say = tr("Hi! I can set price alerts and alarms, answer market questions and control the app and the phone. What do you need?", "Merhaba! Fiyat bildirimi ve alarm kurarım, piyasa sorularını yanıtlarım, uygulamayı ve telefonu kullanırım. Ne yapalım?"))
        t.has("^(tesekkur|sagol|sag ol|eyvallah|thanks|thank you)") -> Turn(say = tr("Any time.", "Rica ederim."))
        t.has("(neler|ne) yapabil|yardim|^help|what can you do") -> Turn(say = HELP)
        else -> null
    }

    /** Listing and deleting alarms. */
    private fun manage(t: String, named: List<String>): Turn? {
        val thing = t.has("alarm|hatirlat|bildirim|uyari|reminder|alert|ozet")
        // "çayı kapatmamı hatırlat" sets a reminder; it does not delete one.
        if (!thing || t.has("(hatirlat|animsat|uyandir)(ir misin)?\\W*$|\\bkur(ar misin)?\\b|remind me|wake me")) return null
        if (t.has("\\b(sil|iptal|kaldir|temizle|kapat|delete|cancel|remove|clear)")) return when {
            named.isNotEmpty() -> one("delete_alerts", "symbol" to named.first())
            t.has("\\b(hep|tum|butun|all)") || t.has("alarmlar|bildirimler|alarms|alerts") -> one("delete_alerts", "what" to if (t.has("fiyat|price")) "price_alerts" else if (t.has("hatirlat|reminder")) "reminders" else "all")
            else -> Turn(listOf(Call("list_alerts")), say = tr("Which one? Say the coin, or “delete all alarms”.", "Hangisini? Coin adını söyle ya da “tüm alarmları sil” de."))
        }
        if (t.has("\\b(liste|goster|neler|hangi|var mi|kac|list|show|what)") && !t.has("kur|\\d") || t.has("^(alarmlarim|bildirimlerim|hatirlaticilarim|my (alarms|alerts|reminders))\\W*$")) return one("list_alerts")
        return null
    }

    private fun phone(t: String, src: String): Turn? {
        Regex("^(.+?) (?:mesaj|sms) (?:at|yaz|gonder|yolla)(?:ar misin)?[:,]? ?(.*)$").find(t)?.let { m ->
            val who = src.substring(m.groups[1]!!.range).replace(Regex("['’]\\S+$"), "")
            val body = m.groupValues[2].let { if (it.isEmpty()) "" else src.substring(m.groups[2]!!.range) }
            return if (body.isEmpty()) ask(tr("What should it say?", "Ne yazayım?"), "prepare_message", args("who" to who), "text") else one("prepare_message", "who" to who, "text" to body)
        }
        Regex("^(?:call|text) (.+)$").find(t)?.let { if (t.startsWith("call")) return one("prepare_call", "who" to src.substring(it.groups[1]!!.range)) }
        Regex("^(.+?) (?:ara|arar misin|aramani istiyorum)\\W*$").find(t)?.let { return one("prepare_call", "who" to src.substring(it.groups[1]!!.range).replace(Regex("['’]\\S+$"), "")) }
        if (t.has("\\bfener|flashlight|torch")) return one("set_flashlight", "on" to !t.has("kapat|sondur|\\boff\\b"))
        if (t.has("\\b(sarj|pil|batarya|battery)\\b")) return one("get_battery")
        if (t.has("\\b(ses(i|ini)?|volume)\\b")) {
            val n = Parse.numbers(t).firstOrNull()?.values?.first()?.toInt() ?: if (t.has("kapat|kis|sifir|mute")) 0 else if (t.has("\\bac\\b|sonuna|full|max")) 100 else return null
            return one("set_volume", "stream" to if (t.has("alarm")) "alarm" else if (t.has("zil|ring")) "ring" else if (t.has("bildirim|notif")) "notification" else "media", "percent" to n)
        }
        return null
    }

    /** Briefs, price alerts, alarms, reminders and calendar events. */
    private suspend fun schedule(t: String, src: String, named: List<String>): Turn? {
        val ring = t.has(ringing)
        if (t.has("\\btakvim|calendar")) {
            val w = Parse.time(t, clock(), false)
            val title = clean(t, src, w?.ranges.orEmpty(), "takvim\\w*|calendar|etkinlik|event|ekle|kaydet|add|yaz")
            return if (w == null) ask(tr("When is it?", "Ne zaman?"), "add_calendar_event", args("title" to title), "start") else one("add_calendar_event", "title" to title.ifEmpty { tr("Event", "Etkinlik") }, "start" to iso(w.at))
        }
        if (t.has("\\b(ozet|brief|rapor|bulten)")) {
            val w = Parse.time(t, clock(), true)
            val syms = JSONArray(named)
            return if (w != null && (w.days.isNotEmpty() || t.has("gonder|\\bat\\b|yolla|send|bildir"))) one("create_brief", "at" to iso(w.at), "days" to JSONArray(w.days.sorted()), "symbols" to syms) else one("get_brief", "symbols" to syms)
        }
        val nums = Parse.numbers(t)
        val wantsAlert = t.has(verb)
        val remind = t.has("alarm|uyandir|hatirlat|animsat|remind|wake|zamanlayici|sayac|timer")
        if (!wantsAlert && !remind) return null
        val w = Parse.time(t, clock(), ring)
        val clockOnly = w != null && nums.all { n -> w.ranges.any { r -> n.range.last >= r.first && n.range.first <= r.last } }
        val target = named.firstOrNull() ?: symbol.takeIf { t.has(cond) && nums.isNotEmpty() }
        if (target != null && (t.has(cond) && nums.isNotEmpty() || (nums.isNotEmpty() && !clockOnly))) return alert(t, target, t)
        if (t.has(cond) && nums.isNotEmpty() && w == null && !remind) return ask(tr("Which coin or stock?", "Hangi coin ya da hisse için?"), "create_price_alert", args("value" to nums.first().values.first(), "ring" to ring), "symbol")
        if (named.isNotEmpty() && w == null) return ask(tr("At which price should I tell you?", "Hangi fiyatta haber vereyim?"), "create_price_alert", args("symbol" to named.first(), "ring" to ring), "value")
        if (!remind) return null
        val soft = t.has("hatirlat|animsat|remind")
        val body = clean(t, src, w?.ranges.orEmpty(), "alarm\\w*|kur\\w*|uyandir\\w*|hatirlat\\w*|animsat\\w*|zamanlayici|sayac|remind me|remind|set|wake me up|wake me|timer|up")
        val a = args("text" to body.ifEmpty { if (soft) tr("Reminder", "Hatırlatma") else "Alarm" }, "ring" to !soft)
        return if (w == null) ask(tr("For when?", "Saat kaça?"), "create_reminder", a, "when") else Turn(listOf(Call("create_reminder", a.put("at", iso(w.at)).put("days", JSONArray(w.days.sorted())))))
    }

    /** [t] with the time words and command words taken out, in the user's own spelling. */
    private fun clean(t: String, src: String, ranges: List<IntRange>, commands: String): String {
        val drop = ranges + Regex("\\b(?:bana|beni|lutfen|icin|diye|please|$commands)\\b").findAll(t).map { it.range }
        return Parse.without(src, drop).trim(' ', ',', '.', ':', '-', '\'', '’').split(' ').dropWhile { it.lowercase() in filler }.dropLastWhile { it.lowercase() in filler }.joinToString(" ")
    }

    private val filler = setOf("", "to", "that", "the", "for", "at", "an", "a", "bir", "saat", "ye", "ya", "e", "de", "da", "te", "ta")

    private suspend fun alert(t: String, target: String?, tone: String, number: Num? = null): Turn? {
        val s = target ?: return null
        val all = Parse.numbers(t)
        // "24 saatlik %5": the percent is the target, the hours are not.
        val n = number ?: all.firstOrNull { it.pct } ?: all.firstOrNull { !Regex("^ ?(saat|dakika|dk|gun|hour|min|day)").containsMatchIn(t.substring(it.range.last + 1)) } ?: return null
        symbol = s
        val ring = tone.has(ringing)
        val repeat = t.has("her (defa|sefer|gec|dok)|surekli|every time|each time").takeIf { it }
        val d = t.has(down)
        val u = t.has(up)
        fun make(condition: String, v: Double) = Call("create_price_alert", args("symbol" to s, "value" to v, "condition" to condition, "ring" to ring, "repeat" to repeat))
        if (n.pct) {
            val v = n.values.last()
            val kind = if (t.has("24 ?(saat|h)|gunluk|daily|\\bday\\b")) "day_change" else "percent"
            return Turn(if (d == u) listOf(make("${kind}_up", v), make("${kind}_down", v)) else listOf(make(if (d) "${kind}_down" else "${kind}_up", v)))
        }
        val v = if (n.values.size > 1) n.near(price(s)) else n.values.first()
        return Turn(listOf(make(if (d == u) "auto" else if (d) "below" else "above", v)))
    }

    private val screens = listOf("liq(uidation)? ?(map|harita)|likidasyon harita" to "liq_map", "liq(uidation)? ?(data|veri)|likidasyon veri" to "liq_data", "piyasalar|markets" to "markets", "haberler(i)? ac|open news" to "news", "profil|ayarlar|settings|profile" to "profile", "genel bakis|ana sayfa|overview|home" to "overview", "long.?short (ekran|sayfa)" to "long_short", "fonlama (ekran|sayfa)" to "funding")

    private fun interval(t: String): String? {
        Regex("\\b(\\d+) ?(saniye|sn|dakika|dk|saat|gun|hafta|ay|min|hour|day|week|[smhdwM])(?:lik|luk|s)?\\b").find(t)?.let { m ->
            val u = m.groupValues[2]
            val c = when { u.startsWith("sn") || u.startsWith("sani") || u == "s" -> "s"; u.startsWith("d") && u != "d" && u != "day" || u == "m" || u == "min" -> "m"; u.startsWith("sa") || u.startsWith("h") && u != "hafta" -> "h"; u.startsWith("g") || u.startsWith("d") -> "d"; u == "ay" -> "M"; else -> "w" }
            return m.groupValues[1] + c
        }
        return if (t.has("\\bsaatlik|hourly")) "1h" else if (t.has("\\bgunluk|daily")) "1d" else if (t.has("\\bhaftalik|weekly")) "1w" else null
    }

    private fun app(t: String, named: List<String>): Turn? {
        if (t.has("favori|favour|favor|izleme liste|watchlist") && named.isNotEmpty()) return Turn(named.map { Call("edit_favourites", args("symbol" to it, "action" to if (t.has("cikar|sil|kaldir|remove")) "remove" else "add")) })
        if (t.has("tema|\\bmod\\b|theme|mode")) {
            val v = if (t.has("oled|siyah|black")) "oled" else if (t.has("koyu|karanlik|gece|dark")) "dark" else if (t.has("acik|aydinlik|gunduz|light")) "light" else if (t.has("sistem|system")) "system" else null
            if (v != null) return one("change_setting", "name" to "theme", "value" to v)
        }
        if (t.has("ingilizce|in english|switch to english")) return one("change_setting", "name" to "language", "value" to "english")
        if (t.has("turkce|turkish")) return one("change_setting", "name" to "language", "value" to "turkish")
        val inds = listOf("rsi" to "RSI", "macd" to "MACD", "bollinger" to "BOLL", "vwap" to "VWAP", "ichimoku" to "ICHI", "supertrend" to "ST", "\\bema\\b" to "EMA", "hacim" to "VOL", "cvd" to "CVD").filter { t.has(it.first) }.map { it.second }
        val s = named.firstOrNull() ?: symbol
        if (s != null && (t.has("grafi[kg]|chart") || (t.has("\\b(ac|ekle|open|add|goster)\\b") && (inds.isNotEmpty() || interval(t) != null) && (named.isNotEmpty() || t.has("ekle|add"))))) {
            return one("open_chart", "symbol" to s, "interval" to interval(t), "indicators" to if (t.has("ekle|add|ile|with")) JSONArray(inds) else null)
        }
        if (named.isEmpty() && t.has("\\b(ac|git|goster|open|go to|show)\\b")) screens.firstOrNull { t.has(it.first) }?.let { return one("open_screen", "screen" to it.second) }
        return null
    }

    private fun market(t: String, named: List<String>): Turn? {
        val s = named.firstOrNull() ?: symbol
        val mk = if (t.has("nasdaq")) "nasdaq" else if (t.has("nyse")) "nyse" else if (t.has("hisse|stock")) "nasdaq" else "crypto"
        if (t.has("en (cok|fazla|iyi|kotu)|top |gainers|losers|yukselenler|dusenler")) {
            if (t.has("dus|kaybet|losers|kotu")) return one("get_movers", "direction" to "down", "market" to mk)
            if (t.has("yuksel|kazan|art|gainers|iyi|cik")) return one("get_movers", "direction" to "up", "market" to mk)
        }
        if (t.has("\\bhaber(ler\\w*)?\\b|\\bnews\\b|headlines")) return one("get_news", "query" to named.firstOrNull()?.let { MarketFacts.show(it) })
        if (t.has("korku|acgoz|fear|greed")) return one("get_mood")
        if (s != null && t.has("fonlama|funding|likid|liquid|acik pozisyon|open interest|long|short")) return one("get_derivatives", "symbol" to s)
        if (s != null && t.has("\\b(rsi|macd|ema|teknik|analiz|trend|destek|direnc|bollinger|technical|analy|atr|yorumla)")) return one("get_technicals", "symbol" to s, "interval" to interval(t)?.takeIf { it in setOf("1m", "5m", "15m", "30m", "1h", "4h", "1d", "1w") })
        if (named.size > 1) return one("get_brief", "symbols" to JSONArray(named))
        if (named.size == 1 || (s != null && t.has("\\b(kac|fiyat|price)"))) return one("get_price", "symbol" to s)
        if (t.has("piyasa|durum|market|fiyatlar")) return Turn(listOf(Call("get_brief"), Call("get_mood")))
        return null
    }

    private fun launch(t: String, src: String): Turn? {
        val m = Regex("^(?:open )?(.+?)(?: uygulamasini| uygulamayi)?(?: ac(?:ar misin)?)?\\W*$").find(t) ?: return null
        if (!t.has("^open | ac(ar misin)?\\W*$")) return null
        return one("open_app", "name" to src.substring(m.groups[1]!!.range).replace(Regex("['’]\\S+$"), ""))
    }

    companion object {
        val HELP: String get() = tr(
            "Things you can say:\n• tell me when BTC drops below 60k\n• ring an alarm if NVDA rises 5%\n• wake me at 7:30 tomorrow · remind me in 20 minutes to check ETH\n• send me a brief every morning at 9\n• BTC price · ETH 4h RSI · top gainers · bitcoin news · SOL funding\n• open the BTC 15m chart and add RSI · add Tesla to favourites · dark theme\n• my alarms · delete all alarms\n• call mum · flashlight on · open YouTube · add a meeting to my calendar tomorrow at 14:00",
            "Şunları söyleyebilirsin:\n• BTC 60 binin altına düşerse haber ver\n• NVDA %5 yükselirse alarm çal\n• yarın 7 buçukta uyandır · 20 dakika sonra ETH'ye bakmamı hatırlat\n• her sabah 9'da özet gönder\n• BTC kaç · ETH 4 saatlik RSI · en çok yükselenler · bitcoin haberleri · SOL fonlama\n• BTC 15 dakikalık grafiği aç, RSI ekle · Tesla'yı favorilere ekle · koyu tema\n• alarmlarım · tüm alarmları sil\n• annemi ara · feneri aç · YouTube aç · yarın 14:00'te toplantıyı takvime ekle",
        )
    }
}
