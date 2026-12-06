package com.nazmiefearmutcu.flowmap.mobile.data.exchange

import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One open position on Hyperliquid with the exchange's own liquidation price. */
data class HlPosition(val coin: String, val size: Double, val entry: Double, val liqPx: Double, val valueUsd: Double, val leverage: Double) {
    val long: Boolean get() = size > 0
}

/** Positions of the scanned accounts for one coin, with how much of the market they cover. */
data class HlCoinPositions(
    val coin: String,
    val positions: List<HlPosition>,
    val markPx: Double,
    /** Open interest in coins (one side). */
    val openInterest: Double,
    val accountsScanned: Int,
    val accountsTotal: Int,
    val updatedAt: Long,
) {
    /** Share of open interest held by the scanned accounts (each position counts once per side). */
    val coverage: Double get() = if (openInterest > 0) positions.sumOf { kotlin.math.abs(it.size) } / 2.0 / openInterest else 0.0
}

data class HlScan(val running: Boolean = false, val scanned: Int = 0, val total: Int = 0, val updatedAt: Long = 0L, val error: String? = null)

/**
 * Hyperliquid is an on-chain exchange: every account's positions, including the exact price at
 * which the exchange would liquidate them, are public. FlowMap reads the most active accounts
 * (the head of Hyperliquid's own leaderboard, fetched as a 1.5 MB range of the 40 MB file) and
 * asks the exchange for each account's open positions. The resulting liquidation map is made of
 * real positions and real liquidation prices; it covers the scanned accounts only, and the
 * screen says how much of the open interest that is.
 */
object Hyperliquid {
    private const val INFO = "https://api.hyperliquid.xyz/info"
    private const val LEADERBOARD = "https://stats-data.hyperliquid.xyz/Mainnet/leaderboard"
    private const val ACCOUNTS = 700
    private val lock = Mutex()
    @Volatile private var addresses: Pair<Long, List<String>>? = null
    @Volatile private var positions: Pair<Long, List<HlPosition>>? = null
    @Volatile private var meta: Pair<Long, Map<String, Pair<Double, Double>>>? = null
    private val _scan = MutableStateFlow(HlScan())
    val scan: StateFlow<HlScan> = _scan.asStateFlow()

    private suspend fun info(body: String): String = Http.postJson(INFO, body)

    /** The most active accounts by 30-day volume (the leaderboard is sorted that way), cached for a day. */
    private suspend fun accounts(): List<String> {
        addresses?.takeIf { System.currentTimeMillis() - it.first < 86_400_000L }?.let { return it.second }
        val prefs = AppGraph.settings.prefs
        val saved = prefs.getString("hl.accounts", null)
        val savedAt = prefs.getLong("hl.accounts_at", 0L)
        if (saved != null && System.currentTimeMillis() - savedAt < 86_400_000L) {
            val l = saved.split(',').filter { it.length == 42 }
            addresses = savedAt to l
            return l
        }
        val head = Http.getRange(LEADERBOARD, 1_500_000)
        val found = Regex("\"ethAddress\"\\s*:\\s*\"(0x[0-9a-fA-F]{40})\"").findAll(head).map { it.groupValues[1] }.distinct().take(ACCOUNTS).toList()
        if (found.isNotEmpty()) {
            prefs.edit().putString("hl.accounts", found.joinToString(",")).putLong("hl.accounts_at", System.currentTimeMillis()).apply()
            addresses = System.currentTimeMillis() to found
        }
        return found
    }

    /** Mark price and open interest (coins) per coin, cached for a minute. */
    private suspend fun marketMeta(): Map<String, Pair<Double, Double>> {
        meta?.takeIf { System.currentTimeMillis() - it.first < 60_000L }?.let { return it.second }
        val a = org.json.JSONArray(info("{\"type\":\"metaAndAssetCtxs\"}"))
        val uni = a.getJSONObject(0).getJSONArray("universe")
        val ctx = a.getJSONArray(1)
        val m = HashMap<String, Pair<Double, Double>>()
        for (i in 0 until minOf(uni.length(), ctx.length())) {
            val c = ctx.getJSONObject(i)
            m[uni.getJSONObject(i).getString("name")] = (c.optString("markPx").toDoubleOrNull() ?: Double.NaN) to (c.optString("openInterest").toDoubleOrNull() ?: 0.0)
        }
        meta = System.currentTimeMillis() to m
        return m
    }

    fun listsCoin(coin: String): Boolean? = meta?.second?.containsKey(coin)

    /**
     * Positions of [coin] ("BTC") from every scanned account. One scan serves every coin and is
     * reused for 3 minutes; progress is published on [scan] while it runs.
     */
    suspend fun coin(coin: String, force: Boolean = false): HlCoinPositions = withContext(Dispatchers.IO) {
        val m = marketMeta()
        val all = lock.withLock {
            val hit = positions
            if (!force && hit != null && System.currentTimeMillis() - hit.first < 180_000L) hit.second else sweep().also { positions = System.currentTimeMillis() to it }
        }
        val (mark, oi) = m[coin] ?: (Double.NaN to 0.0)
        val st = _scan.value
        HlCoinPositions(coin, all.filter { it.coin == coin }, mark, oi, st.scanned, st.total, positions?.first ?: 0L)
    }

    private suspend fun sweep(): List<HlPosition> = coroutineScope {
        val list = try { accounts() } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _scan.value = HlScan(error = e.message); throw e
        }
        _scan.value = HlScan(running = true, scanned = 0, total = list.size)
        // Hyperliquid allows 1200 request weight per minute; each state costs 2, so 6 in flight
        // with a short pause stays well inside the limit.
        val gate = Semaphore(6)
        var done = 0
        val results = list.map { addr ->
            async {
                gate.withPermit {
                    val r = runCatching { parseState(info("{\"type\":\"clearinghouseState\",\"user\":\"$addr\"}")) }.getOrDefault(emptyList())
                    delay(60)
                    synchronized(this@Hyperliquid) { done++; if (done % 20 == 0 || done == list.size) _scan.value = HlScan(true, done, list.size) }
                    r
                }
            }
        }.awaitAll().flatten()
        _scan.value = HlScan(false, list.size, list.size, System.currentTimeMillis())
        results
    }

    fun parseState(body: String): List<HlPosition> {
        val o = JSONObject(body)
        val a = o.optJSONArray("assetPositions") ?: return emptyList()
        val out = ArrayList<HlPosition>()
        for (i in 0 until a.length()) {
            val p = a.getJSONObject(i).optJSONObject("position") ?: continue
            val liq = p.optString("liquidationPx").toDoubleOrNull() ?: continue
            val size = p.optString("szi").toDoubleOrNull() ?: continue
            if (size == 0.0 || liq <= 0) continue
            out += HlPosition(
                coin = p.getString("coin"), size = size, entry = p.optString("entryPx").toDoubleOrNull() ?: Double.NaN, liqPx = liq,
                valueUsd = p.optString("positionValue").toDoubleOrNull() ?: Double.NaN,
                leverage = p.optJSONObject("leverage")?.optDouble("value", Double.NaN) ?: Double.NaN,
            )
        }
        return out
    }
}
