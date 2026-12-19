package com.nazmiefearmutcu.flowmap.mobile.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertNotifier
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.Reminders
import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.TimeZone

/** Where the assistant wants the app to go. */
sealed interface Nav {
    data class Chart(val symbol: String) : Nav
    data class Screen(val name: String) : Nav
}

/** Lets tools ask for a permission and move around the app; the open activity fills these in. */
object Bridge {
    /** Shows Android's permission dialog and returns whether everything was granted. */
    @Volatile var ask: (suspend (List<String>) -> Boolean)? = null
    val nav = MutableSharedFlow<Nav>(extraBufferCapacity = 4)

    fun has(ctx: Context, vararg p: String) = p.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
    suspend fun ensure(ctx: Context, vararg p: String): Boolean = has(ctx, *p) || ask?.invoke(p.toList()) == true
}

/** One access the assistant can use, for the permissions page: a runtime permission list, or a settings page. */
class Access(val title: String, val why: String, val request: List<String> = emptyList(), val settings: Intent? = null, val granted: (Context) -> Boolean)

/** What the assistant does on the phone itself. Calls and messages only prepare a button the user taps. */
object Phone {
    @SuppressLint("BatteryLife")
    fun accesses(ctx: Context): List<Access> {
        val pkg = Uri.parse("package:${ctx.packageName}")
        return listOfNotNull(
            Access(
                tr("Notifications", "Bildirimler"), tr("Price alerts, alarms, reminders and briefs", "Fiyat alarmları, alarmlar, hatırlatıcılar ve özetler"),
                if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
            ) { AlertNotifier.canNotify(it) },
            Access(tr("Run in the background", "Arka planda çalışma"), tr("Keeps the phone from pausing the price watch", "Telefonun fiyat takibini durdurmasını önler"), settings = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)) {
                it.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(it.packageName)
            },
            if (Build.VERSION.SDK_INT < 31) null else Access(tr("Exact alarms", "Tam zamanlı alarm"), tr("Alarms ring at the exact minute", "Alarmlar tam dakikasında çalar"), settings = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)) { Reminders.exactAllowed(it) },
            if (Build.VERSION.SDK_INT < 34) null else Access(tr("Full-screen alarms", "Tam ekran alarm"), tr("A ringing alarm opens over the lock screen", "Çalan alarm kilit ekranının üstünde açılır"), settings = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)) {
                it.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            },
            Access(tr("Microphone", "Mikrofon"), tr("Talk instead of typing", "Yazmak yerine konuşma"), listOf(Manifest.permission.RECORD_AUDIO)) { Bridge.has(it, Manifest.permission.RECORD_AUDIO) },
            Access(tr("Calendar", "Takvim"), tr("Add events you ask for", "İstediğin etkinlikleri ekleme"), listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) { Bridge.has(it, Manifest.permission.WRITE_CALENDAR) },
            Access(tr("Contacts", "Kişiler"), tr("Find the person to call or message", "Aranacak ya da mesaj atılacak kişiyi bulma"), listOf(Manifest.permission.READ_CONTACTS)) { Bridge.has(it, Manifest.permission.READ_CONTACTS) },
            Access(tr("Phone calls", "Telefon araması"), tr("Call after you tap the button", "Düğmeye dokununca arama"), listOf(Manifest.permission.CALL_PHONE)) { Bridge.has(it, Manifest.permission.CALL_PHONE) },
        )
    }

    private fun start(ctx: Context, i: Intent): Boolean = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)

    /** (name, number) of the best contact match, or the typed number itself. */
    suspend fun contact(ctx: Context, who: String): Pair<String, String>? {
        val digits = who.filter { it.isDigit() || it == '+' }
        if (digits.length >= 3 && who.none { it.isLetter() }) return who.trim() to digits
        if (who.isBlank() || !Bridge.ensure(ctx, Manifest.permission.READ_CONTACTS)) return null
        val q = Parse.fold(who).trim()
        val all = ArrayList<Pair<String, String>>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null,
        )?.use { c -> while (c.moveToNext()) all += c.getString(0).orEmpty() to c.getString(1).orEmpty() }
        fun rank(n: String): Int {
            val f = Parse.fold(n)
            return when {
                f == q -> 0
                f.startsWith("$q ") -> 1
                f.split(' ').any { it == q } -> 2
                f.startsWith(q) -> 3
                // "Ahmeti ara": the typed word still carries its suffix.
                f.split(' ').any { it.length >= 3 && q.startsWith(it) && q.length - it.length <= 3 } -> 4
                else -> 9
            }
        }
        return all.filter { it.second.isNotBlank() }.minByOrNull { rank(it.first) }?.takeIf { rank(it.first) < 9 }
    }

    suspend fun call(ctx: Context, number: String) {
        val uri = Uri.fromParts("tel", number, null)
        if (!Bridge.ensure(ctx, Manifest.permission.CALL_PHONE) || !start(ctx, Intent(Intent.ACTION_CALL, uri))) start(ctx, Intent(Intent.ACTION_DIAL, uri))
    }

    /** Opens the SMS app (or the share sheet) with the text filled in; the user presses send. */
    fun message(ctx: Context, number: String, text: String) {
        if (number.isBlank() || !start(ctx, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", text))) {
            start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }
    }

    /** Adds an event with a 10-minute reminder to the phone's main calendar; returns its id, or null. */
    suspend fun addEvent(ctx: Context, title: String, start: Long, minutes: Int): Long? {
        if (!Bridge.ensure(ctx, Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) return null
        val cal = ctx.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY),
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}", null, null,
        )?.use { c ->
            val l = ArrayList<Pair<Long, Int>>()
            while (c.moveToNext()) l += c.getLong(0) to c.getInt(1)
            l.maxByOrNull { it.second }?.first
        } ?: return null
        val uri = ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, cal)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, start + minutes * 60_000L)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            put(CalendarContract.Events.HAS_ALARM, 1)
        }) ?: return null
        val id = ContentUris.parseId(uri)
        ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, ContentValues().apply {
            put(CalendarContract.Reminders.EVENT_ID, id)
            put(CalendarContract.Reminders.MINUTES, 10)
            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
        })
        return id
    }

    /** Opens the app whose name fits best; returns its name, or null when none does. */
    fun openApp(ctx: Context, name: String): String? {
        val q = Parse.fold(name).trim()
        if (q.length < 2) return null
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val hit = apps.filter { (label, _) ->
            val l = Parse.fold(label)
            l == q || l.startsWith(q) || (l.length >= 4 && q.startsWith(l)) || (q.length >= 4 && l.contains(q))
        }.minByOrNull { kotlin.math.abs(it.first.length - q.length) } ?: return null
        val i = pm.getLaunchIntentForPackage(hit.second) ?: return null
        return if (start(ctx, i)) hit.first else null
    }

    fun torch(ctx: Context, on: Boolean): Boolean = runCatching {
        val cm = ctx.getSystemService(CameraManager::class.java)
        cm.setTorchMode(cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }, on)
        true
    }.getOrDefault(false)

    fun volume(ctx: Context, stream: String, pct: Int): Boolean = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java)
        val s = when (stream) { "alarm" -> AudioManager.STREAM_ALARM; "ring" -> AudioManager.STREAM_RING; "notification" -> AudioManager.STREAM_NOTIFICATION; else -> AudioManager.STREAM_MUSIC }
        am.setStreamVolume(s, Math.round(am.getStreamMaxVolume(s) * pct.coerceIn(0, 100) / 100f), AudioManager.FLAG_SHOW_UI)
        true
    }.getOrDefault(false)

    fun battery(ctx: Context): Int = ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
}
