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

    /** Applies [t] tickers to every active alert; returns those that fired. */
    @Synchronized
    fun evaluate(tickers: Map<Pair<Venue, String>, Ticker>): List<PriceAlert> {
        val fired = ArrayList<PriceAlert>()
        var changed = false
        val next = _items.value.map { a ->
            val t = tickers[a.venue to a.symbol] ?: return@map a
            val (n, f) = AlertRules.step(a, t)
            if (n != a) changed = true
            if (f) fired += n
            n
        }
        if (changed) { _items.value = next; save() }
        fired.forEach { _fired.tryEmit(it) }
        return fired
    }

    private fun save() { prefs.edit().putString(KEY, encode(_items.value)).apply() }

    companion object {
        private const val KEY = "alerts_v1"

        fun encode(list: List<PriceAlert>): String = JSONArray(list.map { a ->
            JSONObject().put("id", a.id).put("v", a.venue.name).put("s", a.symbol).put("k", a.kind.name).put("x", a.value)
                .put("r", a.repeat).put("e", a.enabled).put("n", a.note).put("c", a.createdAt).put("t", a.triggeredAt).put("a", a.armed)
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
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/** Posts alert notifications on the device. */
object AlertNotifier {
    private const val CHANNEL = "price_alerts"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Price alerts", "Fiyat alarmları"), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = tr("Alerts you set on prices and 24 h changes", "Fiyat ve 24 saatlik değişim için kurduğun alarmlar")
                })
            }
        }
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(ctx: Context, a: PriceAlert, t: Ticker?) {
        ensureChannel(ctx)
        if (!canNotify(ctx)) return
        val open = PendingIntent.getActivity(
            ctx, a.id.toInt(), Intent(ctx, MainActivity::class.java).putExtra("open_symbol", a.symbol).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = t?.let { tr(" · now ${Fmt.price(it.last)} (${Fmt.pct(it.changePct)})", " · şimdi ${Fmt.price(it.last)} (${Fmt.pct(it.changePct)})") } ?: ""
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(tr("${a.display} alert", "${a.display} alarmı"))
            .setContentText(a.describe() + now)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.describe() + now + if (a.note.isNotBlank()) "\n${a.note}" else ""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(a.id.toInt(), n) } catch (_: SecurityException) {}
    }
}
