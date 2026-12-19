package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * A clock alarm ([ring]), a reminder, or a market brief ([brief]: symbols to report, empty for the
 * user's favourites). [days] (1 = Monday … 7 = Sunday) repeats it weekly at the same local time.
 */
data class Reminder(val id: Long, val at: Long, val text: String, val ring: Boolean, val days: Set<Int> = emptySet(), val brief: List<String>? = null) {
    /** The next time after [now] this should go off, or null when a one-off has passed. */
    fun nextAfter(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (days.isEmpty()) return at.takeIf { it > now }
        val time = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
        var d = Instant.ofEpochMilli(maxOf(now, at - 1)).atZone(zone).toLocalDate()
        repeat(9) {
            val t = d.atTime(time).atZone(zone).toInstant().toEpochMilli()
            if (t > now && d.dayOfWeek.value in days) return t
            d = d.plusDays(1)
        }
        return null
    }
}

class ReminderStore(private val prefs: SharedPreferences) {
    private val _items = MutableStateFlow(decode(prefs.getString(KEY, null)))
    val items: StateFlow<List<Reminder>> = _items.asStateFlow()

    @Synchronized fun add(ctx: Context, r: Reminder) { set(_items.value + r); Reminders.schedule(ctx, r) }
    @Synchronized fun remove(ctx: Context, id: Long) { Reminders.cancel(ctx, id); set(_items.value.filterNot { it.id == id }) }
    private fun set(l: List<Reminder>) { _items.value = l; prefs.edit().putString(KEY, encode(l)).apply() }

    companion object {
        private const val KEY = "reminders_v1"
        fun encode(l: List<Reminder>): String = JSONArray(l.map { r ->
            JSONObject().put("i", r.id).put("t", r.at).put("x", r.text).put("g", r.ring).put("d", JSONArray(r.days.sorted())).apply { r.brief?.let { put("b", JSONArray(it)) } }
        }).toString()

        fun decode(s: String?): List<Reminder> = if (s.isNullOrBlank()) emptyList() else runCatching {
            val a = JSONArray(s)
            List(a.length()) { i ->
                val o = a.getJSONObject(i)
                val d = o.getJSONArray("d")
                Reminder(o.getLong("i"), o.getLong("t"), o.getString("x"), o.getBoolean("g"), List(d.length()) { d.getInt(it) }.toSet(), o.optJSONArray("b")?.let { b -> List(b.length()) { b.getString(it) } })
            }
        }.getOrDefault(emptyList())
    }
}

/** Hands reminders to Android's alarm manager, which wakes the phone at the exact minute. */
object Reminders {
    fun exactAllowed(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun intent(ctx: Context, id: Long) = PendingIntent.getBroadcast(
        ctx, id.hashCode(), Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.FIRE).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context, r: Reminder, now: Long = System.currentTimeMillis()) {
        val t = r.nextAfter(now) ?: return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = intent(ctx, r.id)
        when {
            !exactAllowed(ctx) -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
            r.ring -> am.setAlarmClock(AlarmManager.AlarmClockInfo(t, AlertNotifier.openApp(ctx, r.id.hashCode())), pi)
            else -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        }
    }

    fun cancel(ctx: Context, id: Long) = ctx.getSystemService(AlarmManager::class.java).cancel(intent(ctx, id))

    /** After a restart, an update or a clock change: schedules the future ones and rings what was missed. */
    fun restore(ctx: Context) {
        val now = System.currentTimeMillis()
        // One that came due in the last two minutes is still on its way from the alarm manager.
        for (r in AppGraph.reminders.items.value) if (r.nextAfter(now) != null) schedule(ctx, r, now) else if (now - r.at > 120_000L) {
            AlertNotifier.post(ctx, r.id.hashCode(), AlertNotifier.REMINDERS, tr("Missed while the phone was off", "Telefon kapalıyken kaçırıldı"), r.text)
            AppGraph.reminders.remove(ctx, r.id)
        }
    }
}

/** Receives due reminders, the Stop button of a ringing alarm, and phone restarts. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        AppGraph.init(ctx.applicationContext)
        when (intent.action) {
            STOP -> NotificationManagerCompat.from(ctx).cancel(intent.getIntExtra("notification", 0))
            FIRE -> fire(ctx.applicationContext, intent.getLongExtra("id", 0L))
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                Reminders.restore(ctx.applicationContext)
                PriceWatchService.sync(ctx.applicationContext)
            }
        }
    }

    private fun fire(ctx: Context, id: Long) {
        val r = AppGraph.reminders.items.value.firstOrNull { it.id == id } ?: return
        if (r.days.isEmpty()) AppGraph.reminders.remove(ctx, id) else Reminders.schedule(ctx, r)
        val nid = r.id.hashCode()
        if (r.brief == null) {
            AlertNotifier.post(ctx, nid, if (r.ring) AlertNotifier.ALARMS else AlertNotifier.REMINDERS, if (r.ring) tr("Alarm", "Alarm") else tr("Reminder", "Hatırlatıcı"), r.text, r.ring, reminderId = r.id)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val text = withTimeoutOrNull(9_000L) { runCatching { com.nazmiefearmutcu.flowmap.mobile.assistant.MarketFacts.brief(r.brief) }.getOrNull() }
                AlertNotifier.post(ctx, nid, AlertNotifier.REMINDERS, tr("Market brief", "Piyasa özeti"), text ?: tr("Prices could not be loaded; open FlowMap to see them.", "Fiyatlar alınamadı; görmek için FlowMap'i aç."))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val FIRE = "com.nazmiefearmutcu.flowmap.mobile.REMINDER"
        const val STOP = "com.nazmiefearmutcu.flowmap.mobile.STOP_ALARM"
    }
}
