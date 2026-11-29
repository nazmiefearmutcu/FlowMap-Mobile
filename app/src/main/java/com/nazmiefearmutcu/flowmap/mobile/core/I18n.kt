package com.nazmiefearmutcu.flowmap.mobile.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Interface language. [SYSTEM] follows the phone (Turkish when the phone is in Turkish). */
enum class Lang(private val fixed: String?) {
    SYSTEM(null), EN("English"), TR("Türkçe");

    /** Language names stay in their own language; only "System" follows the active one. */
    val label: String get() = fixed ?: tr("System", "Sistem")
}

/**
 * The active language. Reading [turkish] from a composable or a canvas subscribes it, so switching
 * the language redraws every screen at once.
 */
object L {
    var turkish by mutableStateOf(Locale.getDefault().language == "tr")
        private set

    fun apply(lang: Lang) {
        val t = when (lang) {
            Lang.TR -> true
            Lang.EN -> false
            Lang.SYSTEM -> Locale.getDefault().language == "tr"
        }
        if (t != turkish) turkish = t
        Fmt.dateLocale = if (t) Locale.forLanguageTag("tr") else Locale.US
    }
}

/** The text in the active language: English [en] or Turkish [tr]. */
fun tr(en: String, tr: String): String = if (L.turkish) tr else en
