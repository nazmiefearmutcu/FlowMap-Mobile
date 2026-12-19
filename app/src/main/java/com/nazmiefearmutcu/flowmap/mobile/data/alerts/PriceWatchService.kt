package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nazmiefearmutcu.flowmap.mobile.R
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Watches the user's alerts while the app is closed, so a notification arrives within seconds
 * instead of at Android's next 15-minute slot. It exists only while an alert is switched on and
 * stops itself after the last one fires.
 */
class PriceWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wake: PowerManager.WakeLock? = null
    /** Cuts the wait short: an alert changed, or the phone woke for a far-off check. */
    private val nudge = Channel<Unit>(Channel.CONFLATED)
    private var shownAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppGraph.init(applicationContext)
        try {
            ServiceCompat.startForeground(this, ID, note(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (wake == null) wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flowmap:prices").apply { setReferenceCounted(false) }
        nudge.trySend(Unit)
        if (job?.isActive != true) job = scope.launch {
            launch { AppGraph.alerts.items.drop(1).collect { nudge.trySend(Unit) } }
            while (isActive) {
                if (AppGraph.alerts.items.value.none { it.enabled }) break
                // The open app checks on its own; the wake lock keeps the phone awake only between close checks.
                wake?.acquire(90_000L)
                val wait = try {
                    withTimeoutOrNull(60_000L) { AlertEngine.check() } ?: 20_000L
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    20_000L
                }
                if (System.currentTimeMillis() - shownAt > 30_000L) {
                    shownAt = System.currentTimeMillis()
                    getSystemService(NotificationManager::class.java).notify(ID, note())
                }
                if (wait > 60_000L) {
                    // A closed market: let the phone sleep and have Android wake the watch again.
                    val tick = PendingIntent.getForegroundService(this@PriceWatchService, 0, Intent(this@PriceWatchService, PriceWatchService::class.java), PendingIntent.FLAG_IMMUTABLE)
                    getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, tick)
                    wake?.release()
                }
                withTimeoutOrNull(wait) { nudge.receive() }
            }
            coroutineContext.cancelChildren()
            stopSelf()
        }
        return START_STICKY
    }

    private fun note() = AlertNotifier.ensureChannel(this).let {
        val n = AppGraph.alerts.items.value.count { it.enabled }
        NotificationCompat.Builder(this, AlertNotifier.WATCH).setSmallIcon(R.drawable.ic_stat_alert)
            .setContentTitle(tr("Watching $n price alert${if (n == 1) "" else "s"}", "$n fiyat alarmı izleniyor"))
            .setContentText(if (AlertEngine.lastOk > 0) tr("Last check ${Fmt.timeSec(AlertEngine.lastOk)}", "Son kontrol ${Fmt.timeSec(AlertEngine.lastOk)}") else tr("Starting…", "Başlıyor…"))
            .setOngoing(true).setSilent(true).setShowWhen(false).setContentIntent(AlertNotifier.openApp(this, ID)).build()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { wake?.release() }
        super.onDestroy()
    }

    companion object {
        private const val ID = 7_001

        /** Starts or stops the watch to match the alerts and the user's choice. */
        fun sync(ctx: Context) {
            val want = AppGraph.settings.instantAlerts.value && AppGraph.alerts.items.value.any { it.enabled }
            val i = Intent(ctx, PriceWatchService::class.java)
            // Android may refuse a start from the background; the 15-minute job still covers it.
            if (want) runCatching { ContextCompat.startForegroundService(ctx, i) } else runCatching { ctx.stopService(i) }
        }
    }
}
