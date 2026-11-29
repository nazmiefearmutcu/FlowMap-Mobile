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
 * Checks price alerts while FlowMap is in the background. Android runs periodic work at most every
 * 15 minutes; while the app is open, alerts are checked every 10 seconds instead.
 */
class AlertWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        AppGraph.init(applicationContext)
        if (AppGraph.alerts.items.value.none { it.enabled }) return Result.success()
        AppGraph.checkAlerts(maxAgeMs = 0)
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
