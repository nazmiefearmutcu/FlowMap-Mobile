package com.nazmiefearmutcu.flowmap.mobile.assistant

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.ln

/** A number in a sentence. "65.000" can be 65000 or 65, so both readings are kept in [values]. */
class Num(val values: List<Double>, val pct: Boolean, val range: IntRange) {
    /** The reading closest to a reference price ("1.250" for ETH at 1400 is 1250, for XRP at 1.2 it is 1.25). */
    fun near(ref: Double): Double = if (ref.isNaN() || ref <= 0) values.first() else values.minBy { abs(ln(it.coerceAtLeast(1e-12) / ref)) }
}

/** A moment or a weekly schedule found in a sentence; [ranges] are the words it was read from. */
class When(val at: LocalDateTime, val days: Set<Int>, val ranges: List<IntRange>)

/** Reads Turkish and English numbers, percentages, clock times and dates. Pure text work, no Android. */
object Parse {
    private const val FROM = "İIıŞşĞğÇçÖöÜüÂâÎîÛû’‘`´"
    private const val TO = "iiissggccoouuaaiiuu''''"

    /** Lower case without Turkish accents, character for character (positions stay valid). */
    fun fold(s: String): String = buildString(s.length) { for (c in s) { val i = FROM.indexOf(c); append(if (i >= 0) TO[i] else c.lowercaseChar()) } }

    private val units = mapOf("sifir" to 0, "bir" to 1, "iki" to 2, "uc" to 3, "dort" to 4, "bes" to 5, "alti" to 6, "yedi" to 7, "sekiz" to 8, "dokuz" to 9)
    private val tens = mapOf("on" to 10, "yirmi" to 20, "otuz" to 30, "kirk" to 40, "elli" to 50, "altmis" to 60, "yetmis" to 70, "seksen" to 80, "doksan" to 90)
    private val numberTail = "(?:'?(?:y?[eaiu]|[dt][ea]n?|n[iu]n|l[iu]k|s[iu]))?"

    /** "altmış beş bin" → "65000"; leaves "bir alarm" and the English "on" alone. */
    fun digits(folded: String): String {
        val words = folded.split(' ').toMutableList()
        val out = ArrayList<String>()
        var i = 0
        while (i < words.size) {
            var j = i
            var total = 0L
            var cur = 0L
            var seen = 0
            var suffix = ""
            while (j < words.size && suffix.isEmpty() && words[j] != "yuzde") {
                val m = Regex("([a-z]+?)$numberTail[,.!?]?").matchEntire(words[j])
                val exact = words[j].trimEnd(',', '.', '!', '?')
                val base = listOfNotNull(exact, m?.groupValues?.get(1)).firstOrNull { it in units || it in tens || it == "yuz" || (seen > 0 && (it == "bin" || it == "milyon")) } ?: break
                when (base) {
                    "yuz" -> cur = (if (cur == 0L) 1 else cur) * 100
                    "bin" -> { total += (if (cur == 0L) 1 else cur) * 1000; cur = 0 }
                    "milyon" -> { total += (if (cur == 0L) 1 else cur) * 1_000_000; cur = 0 }
                    else -> cur += (units[base] ?: tens.getValue(base)).toLong()
                }
                suffix = words[j].removePrefix(base)
                seen++
                j++
            }
            val next = words.getOrNull(j).orEmpty()
            val lone = seen == 1 && (words[i] == "bir" || words[i] == "on") && out.lastOrNull() != "yuzde" && !Regex("(dakika|dk|saat|gun|hafta|bucuk|bin|milyon).*").matches(next)
            if (seen > 0 && !lone) { out += "${total + cur}" + (if (suffix.isNotEmpty() && suffix[0].isLetter()) "'$suffix" else suffix); i = j } else { out += words[i]; i++ }
        }
        return out.joinToString(" ")
    }

    private val numRx = Regex(
        "(%|yuzde |percent )?\\s?(?<![a-z\\d.,:])(\\d+(?:[.,]\\d+)*)(?![\\d:])( bucuk)?" +
            "(?: ?(?:(milyar|billion|milyon|million|thousand|bin)(?:'?(?:[eiau]|den|dan|de|da|in|un))?|(k|mn|m)(?:'[a-z]{1,3})?)(?![a-z\\d]))?(\\s?(?:%|percent\\b|yuzde\\b))?",
    )

    fun numbers(t: String): List<Num> = numRx.findAll(t).mapNotNull { m ->
        val mult = when (m.groupValues[4] + m.groupValues[5]) { "k", "bin", "thousand" -> 1e3; "m", "mn", "milyon", "million" -> 1e6; "milyar", "billion" -> 1e9; else -> 1.0 }
        val half = if (m.groupValues[3].isNotEmpty()) 0.5 else 0.0
        val vals = readings(m.groupValues[2]).map { (it + half) * mult }
        if (vals.isEmpty()) null else Num(vals, m.groupValues[1].isNotBlank() || m.groupValues[6].isNotBlank(), m.range)
    }.toList()

    /** Possible values of "65.000", "1.250,50", "0,45" … most likely first. */
    fun readings(raw: String): List<Double> {
        val seps = raw.filter { it == '.' || it == ',' }
        if (seps.isEmpty()) return listOfNotNull(raw.toDoubleOrNull())
        val last = raw.lastIndexOfAny(charArrayOf('.', ','))
        val grouped = raw.split('.', ',').drop(1).all { it.length == 3 }
        if (seps.toSet().size == 2) return listOfNotNull((raw.substring(0, last).filter { it.isDigit() } + "." + raw.substring(last + 1)).toDoubleOrNull())
        val joined = raw.filter { it.isDigit() }.toDoubleOrNull()
        if (seps.length > 1) return listOfNotNull(joined)
        val decimal = raw.replace(',', '.').toDoubleOrNull()
        return if (grouped && !raw.startsWith("0")) listOfNotNull(joined, decimal) else listOfNotNull(decimal)
    }

    private val weekdays = listOf("pazartesi" to 1, "sali" to 2, "carsamba" to 3, "persembe" to 4, "cumartesi" to 6, "cuma" to 5, "pazar" to 7, "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5, "saturday" to 6, "sunday" to 7)
    private val months = listOf("ocak", "subat", "mart", "nisan", "mayis", "haziran", "temmuz", "agustos", "eylul", "ekim", "kasim", "aralik")

    /** The time meant in [t] (folded text). [ring]: a wake-up alarm, so "yarın 5" is 05:00, not 17:00. */
    fun time(t: String, now: LocalDateTime, ring: Boolean): When? {
        val used = ArrayList<IntRange>()
        fun find(rx: String): MatchResult? = Regex(rx).find(t)?.also { used += it.range }
        // "10 dakika sonra", "1 saat 30 dakika sonra", "yarım saat sonra", "in 5 minutes"
        val unit = "(saniye|sn|dakika|dk|saat|sa|gun|hafta|seconds?|minutes?|mins?|hours?|days?|weeks?)"
        val rel = Regex("(?:\\bin )?((?:(?:\\d+(?:[.,]\\d+)?|yarim|half an)(?: bucuk)? ?$unit(?:ya|ye|lik)? ?(?:ve |and )?)+)(sonra|icinde|later|from now)?").findAll(t)
            .firstOrNull { it.groupValues[3].isNotEmpty() || it.value.startsWith("in ") || Regex("y[ae] *$").containsMatchIn(it.groupValues[1]) || Regex("(zamanlayici|sayac|timer)").containsMatchIn(t) }
        if (rel != null) {
            var sec = 0.0
            for (m in Regex("(\\d+(?:[.,]\\d+)?|yarim|half an)( bucuk)? ?$unit").findAll(rel.groupValues[1])) {
                val n = (m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 0.5) + if (m.groupValues[2].isNotEmpty()) 0.5 else 0.0
                val u = m.groupValues[3]
                sec += n * when { u.startsWith("sn") || u.startsWith("sec") || u.startsWith("sani") -> 1; u.startsWith("d") && u != "day" && u != "days" || u.startsWith("m") -> 60; u.startsWith("sa") || u.startsWith("h") && u != "hafta" -> 3600; u.startsWith("g") || u.startsWith("day") -> 86_400; else -> 604_800 }
            }
            if (sec > 0) return When(now.plusSeconds(sec.toLong()), emptySet(), listOf(rel.range))
        }
        val part = find("\\b(sabah|morning|ogleden sonra|afternoon|aksam|evening|gece yarisi|midnight|gece|tonight|night|ogle|noon)(?:lari|leri|a|e|i|ya|ye|yi|un|in)?\\b")?.groupValues?.get(1)
        // Clock
        var h = -1
        var min = 0
        find("\\b(\\d{1,2})'?y?[iu] (\\d{1,2}|ceyrek) gec[ea]")?.let { h = it.groupValues[1].toInt(); min = it.groupValues[2].toIntOrNull() ?: 15 }
        if (h < 0) find("\\b(\\d{1,2})'?y?[ea] (\\d{1,2}|ceyrek) (var|kala)")?.let { h = it.groupValues[1].toInt() - 1; min = 60 - (it.groupValues[2].toIntOrNull() ?: 15) }
        if (h < 0) find("(?:\\bsaat |\\bat )?\\b(\\d{1,2})[:.]([0-5]\\d)(?![\\d.,])(?:'?[a-z]{1,3}\\b)?(?! ?(?:bin|k|dolar|usd|\\$))")?.let { h = it.groupValues[1].toInt(); min = it.groupValues[2].toInt() }
        if (h < 0) find("\\b(\\d{1,2}) ?(am|pm)\\b")?.let { h = it.groupValues[1].toInt() % 12 + if (it.groupValues[2] == "pm") 12 else 0; used += it.range }
        val pm = used.isNotEmpty() && Regex("\\b\\d{1,2} ?(am|pm)\\b").containsMatchIn(t)
        if (h < 0) find("(?:\\bsaat |\\bat )(\\d{1,2})( bucuk)?(?:'?[a-z]{1,3}\\b)?")?.let { h = it.groupValues[1].toInt(); min = if (it.groupValues[2].isNotEmpty()) 30 else 0 }
        // "7'de", "7de", and the "7 de" / "7 ye" typed without an apostrophe.
        if (h < 0) find("\\b(\\d{1,2})( bucuk)?(?:'?(?:[dt][ea]|y?[ea])| (?:[dt][ea]|y[ea]))\\b")?.let { h = it.groupValues[1].toInt(); min = if (it.groupValues[2].isNotEmpty()) 30 else 0 }
        if (h < 0 && part != null) find("\\b(\\d{1,2})( bucuk)?(?![\\d:.,%])")?.let { h = it.groupValues[1].toInt(); min = if (it.groupValues[2].isNotEmpty()) 30 else 0 }
        // "yarın 7", "cuma 10 alarm kur"
        if (h < 0) find("\\b(\\d{1,2})( bucuk)?(?= alarm| uyandir|\\W*$)")?.takeIf { Regex("yarin|bugun|tomorrow|today|\\bher\\b|every|${weekdays.joinToString("|") { it.first }}").containsMatchIn(t) }?.let { h = it.groupValues[1].toInt(); min = if (it.groupValues[2].isNotEmpty()) 30 else 0 }
        if (h > 24) return null
        // Day
        val days = HashSet<Int>()
        var date: LocalDate? = null
        val every = find("\\b(her|every)\\b") != null
        if (find("\\b(hafta ici|weekdays?)\\b") != null) days += 1..5
        if (find("\\b(hafta sonu|weekends?)\\b") != null && every) days += listOf(6, 7)
        if (every && find("\\b(gun|day)\\b") != null) days += 1..7
        for ((w, d) in weekdays) Regex("\\b$w(?:leri|lari|si|yi|ya|ye)?\\b").find(t)?.let { m -> used += m.range; if (every || m.value != w && m.value.endsWith("ri")) days += d else if (date == null) date = now.toLocalDate().with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.of(d))) }
        if (every && days.isEmpty()) days += 1..7
        find("\\b(\\d{1,2}) (${months.joinToString("|")})(?:'?[a-z]{1,3})?\\b")?.let { m ->
            val d = runCatching { LocalDate.of(now.year, months.indexOf(m.groupValues[2]) + 1, m.groupValues[1].toInt()) }.getOrNull() ?: return null
            date = if (d < now.toLocalDate()) d.plusYears(1) else d
            if (h == m.groupValues[1].toInt() && min == 0 && !Regex("saat|:").containsMatchIn(t)) h = -1
        }
        if (find("\\b(obur gun|ertesi gun|day after tomorrow)\\b") != null) date = now.toLocalDate().plusDays(2) else if (find("\\b(yarin(?:ki)?|tomorrow)\\b") != null) date = now.toLocalDate().plusDays(1) else if (find("\\b(bugun|today|bu aksam|bu gece|tonight)\\b") != null) date = now.toLocalDate()
        if (h < 0) {
            if (date == null && days.isEmpty() && part == null) return null
            h = when (part) { "ogle", "noon" -> 12; "ogleden sonra", "afternoon" -> 15; "aksam", "evening" -> 20; "gece", "night", "tonight" -> 22; "gece yarisi", "midnight" -> 0; else -> 9 }
        } else if (!pm) when (part) {
            "aksam", "evening", "ogleden sonra", "afternoon", "tonight" -> if (h < 12) h += 12
            "gece", "night" -> if (h == 12) h = 0 else if (h in 7..11) h += 12
            "ogle", "noon" -> if (h in 1..4) h += 12
            null -> if (!ring && h in 1..6 && (date != null || days.isNotEmpty())) h += 12
            else -> Unit
        }
        val time = LocalTime.of(h % 24, min % 60)
        var at = (date ?: now.toLocalDate()).atTime(time)
        if (h == 24) at = at.plusDays(1)
        if (date == null && days.isEmpty()) {
            if (at <= now && part == null && h < 12 && !pm && at.plusHours(12) > now) at = at.plusHours(12)
            if (at <= now) at = at.plusDays(1)
        }
        if (days.isNotEmpty()) { var d = now.toLocalDate(); while (d.atTime(time) <= now || d.dayOfWeek.value !in days) d = d.plusDays(1); at = d.atTime(time) }
        return if (at <= now) null else When(at, days, used)
    }

    /** [original] without the [ranges], for "… hatırlat" texts. */
    fun without(original: String, ranges: List<IntRange>): String {
        val keep = BooleanArray(original.length) { true }
        for (r in ranges) for (i in r) if (i in keep.indices) keep[i] = false
        return original.filterIndexed { i, _ -> keep[i] }.replace(Regex("\\s+"), " ").trim()
    }
}
