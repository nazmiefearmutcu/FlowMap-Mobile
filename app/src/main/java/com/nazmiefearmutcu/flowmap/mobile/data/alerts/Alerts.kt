package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nazmiefearmutcu.flowmap.mobile.MainActivity
import com.nazmiefearmutcu.flowmap.mobile.R
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class AlertKind(private val labelEn: String, val short: String) {
    ABOVE("Price rises to", "≥"),
    BELOW("Price falls to", "≤"),
    CHANGE_UP("24h change rises to (%)", "24h ≥"),
    CHANGE_DOWN("24h change falls to (%)", "24h ≤");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { ABOVE -> "Fiyat şuna yükselirse"; BELOW -> "Fiyat şuna düşerse"; CHANGE_UP -> "24 sa değişim şuna yükselirse (%)"; CHANGE_DOWN -> "24 sa değişim şuna düşerse (%)" })
}

/** A local price alert. Nothing leaves the phone: FlowMap polls public tickers and notifies on the device. */
data class PriceAlert(
    val id: Long,
    val venue: Venue,
    val symbol: String,
    val kind: AlertKind,
    val value: Double,
    /** Re-arms after the condition clears, instead of switching off after the first trigger. */
    val repeat: Boolean = false,
    val enabled: Boolean = true,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val triggeredAt: Long = 0L,
    /** Whether the condition held at the last check; an alert fires when it turns true. */
    val armed: Boolean = true,
    /** Rings like an alarm clock until stopped, instead of a normal notification. */
    val ring: Boolean = false,
    /** Since when the alert has been waiting; touches in candles from here on count. */
    val armedAt: Long = createdAt,
) {
    val isPrice: Boolean get() = kind == AlertKind.ABOVE || kind == AlertKind.BELOW

    /** Symbol as shown to people ("SNDK" for the stock, "SNDKUSDT" for the perpetual). */
    val display: String get() = symbol.removePrefix("US:")

    fun describe(): String = when (kind) {
        AlertKind.ABOVE -> "$display ≥ ${Fmt.price(value)}"
        AlertKind.BELOW -> "$display ≤ ${Fmt.price(value)}"
        AlertKind.CHANGE_UP -> "$display ${if (symbol.startsWith("US:")) "day" else "24h"} ≥ ${Fmt.pct(value)}"
        AlertKind.CHANGE_DOWN -> "$display ${if (symbol.startsWith("US:")) "day" else "24h"} ≤ ${Fmt.pct(value)}"
    }
}

object AlertRules {
    fun holds(a: PriceAlert, t: Ticker): Boolean = when (a.kind) {
        AlertKind.ABOVE -> t.last >= a.value
        AlertKind.BELOW -> t.last <= a.value
        AlertKind.CHANGE_UP -> t.changePct >= a.value
        AlertKind.CHANGE_DOWN -> t.changePct <= a.value
    }

    /**
     * Evaluates [a] against [t]. Returns the updated alert and whether it fired. An alert fires only
     * on the transition into its condition, so an alert created while already true waits for the next
     * crossing instead of firing at once.
     */
    fun step(a: PriceAlert, t: Ticker, now: Long = System.currentTimeMillis()): Pair<PriceAlert, Boolean> {
        if (!a.enabled || t.last.isNaN()) return a to false
        val h = holds(a, t)
        return when {
            h && a.armed -> a.copy(armed = false, triggeredAt = now, enabled = a.repeat) to true
            !h && !a.armed -> a.copy(armed = true) to false
            else -> a to false
        }
    }

    /**
     * Evaluates a price alert against one-minute candles as well as the [last] price, so a level
     * that was only touched between two checks still fires. A candle's high and low count only if
     * the alert was already waiting when that candle opened; anything earlier is not its business.
     * Returns the updated alert and the time of the touch, or null when it did not fire.
     */
    fun replay(a: PriceAlert, candles: List<com.nazmiefearmutcu.flowmap.mobile.data.Candle>, last: Double, now: Long = System.currentTimeMillis()): Pair<PriceAlert, Long?> {
        if (!a.enabled || !a.isPrice || last.isNaN()) return a to null
        fun hit(p: Double) = if (a.kind == AlertKind.ABOVE) p >= a.value else p <= a.value
        if (!a.armed) return (if (hit(last)) a else a.copy(armed = true, armedAt = now)) to null
        val touch = candles.firstOrNull { it.t >= a.armedAt && hit(if (a.kind == AlertKind.ABOVE) it.h else it.l) }
        val at = touch?.let { minOf(it.t + 59_000L, now) } ?: if (hit(last)) now else return a to null
        return a.copy(armed = false, triggeredAt = at, enabled = a.repeat) to at
    }

    /** New alerts start disarmed when their condition already holds at the current price. */
    fun initialArmed(kind: AlertKind, value: Double, last: Double, changePct: Double): Boolean = when (kind) {
        AlertKind.ABOVE -> last < value
        AlertKind.BELOW -> last > value
        AlertKind.CHANGE_UP -> changePct < value
        AlertKind.CHANGE_DOWN -> changePct > value
    }
}

class AlertStore(private val prefs: SharedPreferences) {
    private val _items = MutableStateFlow(decode(prefs.getString(KEY, null)))
    val items: StateFlow<List<PriceAlert>> = _items.asStateFlow()

    private val _fired = MutableSharedFlow<PriceAlert>(extraBufferCapacity = 8)
    /** Alerts that just fired, for an in-app banner. */
    val fired: SharedFlow<PriceAlert> = _fired.asSharedFlow()

    @Synchronized fun add(a: PriceAlert) { _items.value = _items.value + a; save() }
    @Synchronized fun update(a: PriceAlert) { _items.value = _items.value.map { if (it.id == a.id) a else it }; save() }
    @Synchronized fun remove(id: Long) { _items.value = _items.value.filterNot { it.id == id }; save() }
    @Synchronized fun clearTriggered() { _items.value = _items.value.filter { it.enabled }; save() }

    /** Stores a checked alert unless it was changed or deleted meanwhile; announces it when it [fired]. */
    @Synchronized
    fun commit(before: PriceAlert, after: PriceAlert, fired: Boolean): Boolean {
        if (_items.value.none { it == before }) return false
        if (before != after) { _items.value = _items.value.map { if (it.id == after.id) after else it }; save() }
        if (fired) _fired.tryEmit(after)
        return true
    }

    private fun save() { prefs.edit().putString(KEY, encode(_items.value)).apply() }

    companion object {
        private const val KEY = "alerts_v1"

        fun encode(list: List<PriceAlert>): String = JSONArray(list.map { a ->
            JSONObject().put("id", a.id).put("v", a.venue.name).put("s", a.symbol).put("k", a.kind.name).put("x", a.value)
                .put("r", a.repeat).put("e", a.enabled).put("n", a.note).put("c", a.createdAt).put("t", a.triggeredAt).put("a", a.armed).put("g", a.ring).put("w", a.armedAt)
        }).toString()

        fun decode(s: String?): List<PriceAlert> {
            if (s.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(s)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    PriceAlert(
                        id = o.getLong("id"), venue = Venue.valueOf(o.getString("v")), symbol = o.getString("s"), kind = AlertKind.valueOf(o.getString("k")),
                        value = o.getDouble("x"), repeat = o.optBoolean("r"), enabled = o.optBoolean("e", true), note = o.optString("n"),
                        createdAt = o.optLong("c"), triggeredAt = o.optLong("t"), armed = o.optBoolean("a", true),
                        ring = o.optBoolean("g"), armedAt = o.optLong("w", o.optLong("c")),
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

