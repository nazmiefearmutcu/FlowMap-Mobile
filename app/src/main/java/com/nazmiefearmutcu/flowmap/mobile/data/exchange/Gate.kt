package com.nazmiefearmutcu.flowmap.mobile.data.exchange

import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqEvent
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqSource
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationArchive
import com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray

/**
 * Gate.io publishes the liquidation history of its USDT perpetuals without a key: every
 * liquidation order with its size, fill price and time, about a year back, one hour per request
 * (at most 1 000 orders; busier hours are split). Sizes are in contracts; the contract table
 * gives coins per contract (BTC_USDT: 0.0001 BTC).
 */
object Gate {
    private const val REST = "https://api.gateio.ws/api/v4/futures/usdt"
    private const val HOUR = 3_600_000L
    /** Coins per contract, kept on the phone (the full contract table is 1.3 MB; one contract is 1 KB). */
    private val multipliers = java.util.concurrent.ConcurrentHashMap<String, Double>()
    @Volatile private var loaded = false
    // Gate allows 200 public requests per 10 s; six in flight stays well inside it.
    private val gate = Semaphore(6)

    /** Gate's contract for an app symbol: BTCUSDT → BTC_USDT, 1000PEPEUSDT → PEPE_USDT. */
    fun contract(symbol: String): String = liqBase(symbol) + "_USDT"

    private fun loadSaved() {
        if (loaded) return
        loaded = true
        com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.prefs.getString("gate.mult", null)?.split(';')?.forEach { kv ->
            val i = kv.indexOf('=')
            if (i > 0) kv.substring(i + 1).toDoubleOrNull()?.let { multipliers[kv.substring(0, i)] = it }
        }
    }

    /** Fetches the multipliers of [contracts] not known yet (in parallel, one small request each). */
    private suspend fun ensureMultipliers(contracts: Set<String>) = coroutineScope {
        loadSaved()
        val missing = contracts.filter { !multipliers.containsKey(it) }
        if (missing.isEmpty()) return@coroutineScope
        missing.map { c ->
            async {
                gate.withPermit { runCatching { org.json.JSONObject(Http.get("$REST/contracts/$c")).optString("quanto_multiplier").toDoubleOrNull() }.getOrNull() }?.let { multipliers[c] = it }
            }
        }.awaitAll()
        com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.prefs.edit().putString("gate.mult", multipliers.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    /** Liquidations of [contract] (every contract when null) in [fromMs, toMs), at most one hour. */
    suspend fun window(contract: String?, fromMs: Long, toMs: Long): List<LiqEvent> {
        val url = "$REST/liq_orders?limit=1000&from=${fromMs / 1000}&to=${toMs / 1000}" + (contract?.let { "&contract=$it" } ?: "")
        val a = gate.withPermit { JSONArray(Http.get(url)) }
        // A full page may have cut the hour short: split it and fetch both halves.
        if (a.length() >= 1000 && toMs - fromMs > 120_000L) {
            val mid = fromMs + (toMs - fromMs) / 2
            return window(contract, fromMs, mid) + window(contract, mid, toMs)
        }
        val out = ArrayList<LiqEvent>(a.length())
        ensureMultipliers((0 until a.length()).map { a.getJSONObject(it).optString("contract") }.filter { it.isNotEmpty() }.toSet())
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val c = o.optString("contract")
            val size = o.optString("size").toDoubleOrNull() ?: continue
            val px = o.optString("fill_price").toDoubleOrNull()?.takeIf { it > 0 } ?: o.optString("order_price").toDoubleOrNull() ?: continue
            val t = o.optLong("time") * 1000
            val m = multipliers[c] ?: Double.NaN
            if (m.isNaN() || size == 0.0) continue
            // A positive size is the liquidated long position (its order sells).
            out += LiqEvent(t, LiqSource.GATE, liqBase(c), px, kotlin.math.abs(size) * m * px, size > 0)
        }
        return out
    }

    /**
     * Makes the archive hold Gate's liquidations of [contract] (every contract when null) over
     * [fromMs, toMs): first everything newer than what was fetched before, then older hours back
     * to [fromMs], at most [maxWindows] hourly requests per call. Coverage is remembered, so a
     * later call (or the background job) continues where this one stopped.
     */
    suspend fun ensure(archive: LiquidationArchive, contract: String?, fromMs: Long, toMs: Long, maxWindows: Int = 200) = coroutineScope {
        val key = contract ?: "*"
        var lo = archive.fetchedUntil("gate.lo:$key")
        val hi = archive.fetchedUntil("gate.hi:$key")
        val windows = ArrayList<Pair<Long, Long>>()
        // Newer than the covered range (or, the first time, the newest hours).
        var start = if (hi > 0) hi - 60_000L else maxOf(fromMs, toMs - maxWindows * HOUR)
        while (start < toMs && windows.size < maxWindows) { windows += start to minOf(start + HOUR, toMs); start += HOUR }
        if (lo == 0L) lo = if (hi > 0) hi else maxOf(fromMs, toMs - maxWindows * HOUR)
        // Older than the covered range, back to fromMs.
        var back = lo
        while (back > fromMs && windows.size < maxWindows) { windows += (back - HOUR) to back; back -= HOUR }
        val results = windows.map { (a, b) -> async { a to runCatching { window(contract, a, b) }.getOrNull() } }.awaitAll()
        val ok = results.filter { it.second != null }
        archive.insert(ok.flatMap { it.second!! })
        // Only hours that actually loaded extend the remembered coverage.
        val failed = results.filter { it.second == null }.map { it.first }
        if (failed.isEmpty() && windows.isNotEmpty()) {
            archive.setFetchedUntil("gate.hi:$key", maxOf(hi, windows.maxOf { it.second }))
            archive.setFetchedUntil("gate.lo:$key", minOf(lo, back))
        }
    }
}
