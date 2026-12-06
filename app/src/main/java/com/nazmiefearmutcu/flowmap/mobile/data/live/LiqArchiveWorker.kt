package com.nazmiefearmutcu.flowmap.mobile.data.live

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Okx
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import java.util.concurrent.TimeUnit

/**
 * Keeps the liquidation archive complete while FlowMap is closed: every 6 hours it downloads
 * OKX's last-24-hour liquidation history for the chart's coin, the favourites and the largest
 * coins (OKX keeps 24 hours, so a 6-hour cadence never leaves a gap), and backfills Gate.io's
 * year of history a few days per run. Old rows are pruned.
 */
class LiqArchiveWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        AppGraph.init(applicationContext)
        val s = AppGraph.settings
        val coins = (listOf(s.symbol.value) + s.watchlists.value.flatMap { it.symbols }.filter { !isStock(it) } + MAJORS)
            .map { Okx.family(it) }.distinct().take(12)
        for (f in coins) runCatching { Okx.sync(AppGraph.archive, f) }
        // Gate.io: a year of history, backfilled 150 hours per coin and 300 for the whole market per run.
        val now = System.currentTimeMillis()
        val year = now - 365L * 86_400_000L
        for (sym in (listOf(s.symbol.value) + MAJORS).distinct().take(6)) runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.contract(sym), year, now, 150) }
        runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, null, now - 30L * 86_400_000L, now, 300) }
        runCatching { AppGraph.archive.prune() }
        return Result.success()
    }

    companion object {
        private const val NAME = "flowmap-liq-archive"
        private val MAJORS = listOf("BTCUSDT", "ETHUSDT", "SOLUSDT", "XRPUSDT", "DOGEUSDT")

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<LiqArchiveWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
