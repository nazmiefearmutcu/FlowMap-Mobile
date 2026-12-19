package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nazmiefearmutcu.flowmap.mobile.AlarmActivity
import com.nazmiefearmutcu.flowmap.mobile.MainActivity
import com.nazmiefearmutcu.flowmap.mobile.R
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr

/**
 * Every notification FlowMap posts. Alarms use the phone's alarm sound on the alarm volume and
 * repeat until stopped (Android's "insistent" flag), and open a full-screen Stop page when the
 * phone is locked.
 */
object AlertNotifier {
    const val ALERTS = "price_alerts"
    const val ALARMS = "alarms"
    const val REMINDERS = "reminders"
    const val WATCH = "price_watch"
    private const val RING_TIMEOUT = 10 * 60_000L

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ALERTS, tr("Price alerts", "Fiyat alarmları"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("Alerts you set on prices and 24 h changes", "Fiyat ve 24 saatlik değişim için kurduğun alarmlar")
        })
        nm.createNotificationChannel(NotificationChannel(ALARMS, tr("Ringing alarms", "Çalan alarmlar"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("Rings on the alarm volume until you stop it", "Sen durdurana kadar alarm sesiyle çalar")
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 700, 400, 700, 400, 700)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(REMINDERS, tr("Reminders and briefs", "Hatırlatıcılar ve özetler"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(WATCH, tr("Price watch", "Fiyat takibi"), NotificationManager.IMPORTANCE_LOW).apply {
            description = tr("Shown while FlowMap watches your alerts in the background", "FlowMap alarmlarını arka planda izlerken görünür")
            setShowBadge(false)
        })
    }

    fun canNotify(ctx: Context): Boolean = NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun openApp(ctx: Context, id: Int, symbol: String? = null): PendingIntent = PendingIntent.getActivity(
        ctx, id, Intent(ctx, MainActivity::class.java).apply { if (symbol != null) putExtra("open_symbol", symbol) }.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** A fired price alert. [at] is when the level was touched, [last] the price now. */
    fun notify(ctx: Context, a: PriceAlert, last: Double, changePct: Double, at: Long, now: Long = System.currentTimeMillis()) {
        val price = if (last.isNaN()) "" else tr(" · now ${Fmt.price(last)}", " · şimdi ${Fmt.price(last)}") + if (changePct.isNaN()) "" else " (${Fmt.pct(changePct)})"
        val late = if (now - at > 120_000L) tr("\nTouched at ${Fmt.timeMin(at)}", "\nSeviyeye ${Fmt.timeMin(at)} itibarıyla değdi") else ""
        val text = a.describe() + price + late + if (a.note.isNotBlank()) "\n${a.note}" else ""
        post(ctx, a.id.hashCode(), if (a.ring) ALARMS else ALERTS, tr("${a.display} alert", "${a.display} alarmı"), text, a.ring, a.symbol)
    }

    /** Posts a notification; [ring] makes it an alarm that repeats until stopped. False when Android blocks it. */
    fun post(ctx: Context, id: Int, channel: String, title: String, text: String, ring: Boolean = false, symbol: String? = null, reminderId: Long = 0L): Boolean {
        ensureChannel(ctx)
        if (!canNotify(ctx)) return false
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_alert).setContentTitle(title).setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setPriority(if (ring) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true).setContentIntent(openApp(ctx, id, symbol))
        if (ring) {
            val full = PendingIntent.getActivity(
                ctx, id, Intent(ctx, AlarmActivity::class.java).putExtra("id", id).putExtra("title", title).putExtra("text", text).putExtra("symbol", symbol).putExtra("reminder", reminderId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.setCategory(NotificationCompat.CATEGORY_ALARM).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setFullScreenIntent(full, true)
                .setOngoing(true).setTimeoutAfter(RING_TIMEOUT).setDeleteIntent(stop(ctx, id)).addAction(0, tr("Stop", "Durdur"), stop(ctx, id))
        }
        val n = b.build()
        if (ring) n.flags = n.flags or Notification.FLAG_INSISTENT
        return try { NotificationManagerCompat.from(ctx).notify(id, n); true } catch (_: SecurityException) { false }
    }

    private fun stop(ctx: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, id, Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.STOP).putExtra("notification", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
