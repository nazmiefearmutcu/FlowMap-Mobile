package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import java.util.concurrent.TimeUnit

/**
 * Safety net for price alerts: every 15 minutes (Android's shortest period) it checks them and
 * restarts [PriceWatchService] if the phone stopped it. One-minute highs and lows since the last
 * check are tested too, so even then a touched level is reported.
 */
class AlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        AppGraph.init(applicationContext)
        if (AppGraph.alerts.items.value.none { it.enabled }) return Result.success()
        AlertEngine.check()
        PriceWatchService.sync(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "flowmap-price-alerts"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun cancel(ctx: Context) { WorkManager.getInstance(ctx).cancelUniqueWork(NAME) }
    }
}
