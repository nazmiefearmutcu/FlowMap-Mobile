package com.nazmiefearmutcu.flowmap.mobile.data.exchange

import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqEvent
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqSource
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationArchive
import com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase
import com.nazmiefearmutcu.flowmap.mobile.data.stream.StreamEvent
import com.nazmiefearmutcu.flowmap.mobile.data.stream.webSocketFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * OKX publishes every liquidation of its perpetual swaps: live on a public WebSocket channel and
 * as history for the last 24 hours over REST. Sizes are in contracts; [contractValue] converts
 * them to coins (BTC-USDT-SWAP: 0.01 BTC per contract).
 */
object Okx {
    private const val REST = "https://www.okx.com/api/v5"
    private val ctLock = Mutex()
    private val ctVal = HashMap<String, Double>()

    /** Coins per contract of the USDT swap of [family] ("BTC-USDT"), cached; NaN when unknown. */
    suspend fun contractValue(family: String): Double = ctLock.withLock {
        ctVal[family]?.let { return it }
        if (ctVal.isEmpty()) {
            // One request lists every USDT swap.
            runCatching {
                val a = JSONObject(Http.get("$REST/public/instruments?instType=SWAP")).getJSONArray("data")
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    if (o.optString("ctType") == "linear") o.optString("ctVal").toDoubleOrNull()?.let { ctVal[o.getString("instFamily")] = it }
                }
            }
        }
        ctVal[family] ?: Double.NaN
    }

    /** The OKX swap family for an app symbol: BTCUSDT → BTC-USDT, 1000PEPEUSDT → PEPE-USDT. */
    fun family(symbol: String): String = liqBase(symbol) + "-USDT"

    /**
     * Downloads liquidations of [family] back to [since] (at most OKX's 24 hours), newest first,
     * 100 per page, and returns them oldest first.
     */
    suspend fun history(family: String, since: Long, maxPages: Int = 40): List<LiqEvent> {
        val cv = contractValue(family)
        if (cv.isNaN()) return emptyList()
        val base = liqBase(family)
        val out = ArrayList<LiqEvent>()
        var after: Long? = null
        for (page in 0 until maxPages) {
            val url = "$REST/public/liquidation-orders?instType=SWAP&instFamily=$family&state=filled&limit=100" + (after?.let { "&after=$it" } ?: "")
            val data = JSONObject(Http.get(url)).optJSONArray("data") ?: break
            if (data.length() == 0) break
            val det = data.getJSONObject(0).optJSONArray("details") ?: break
            if (det.length() == 0) break
            var oldest = Long.MAX_VALUE
            for (i in 0 until det.length()) {
                val d = det.getJSONObject(i)
                val ts = d.optString("ts").toLongOrNull() ?: continue
                oldest = minOf(oldest, ts)
                val px = d.optString("bkPx").toDoubleOrNull() ?: continue
                val sz = d.optString("sz").toDoubleOrNull() ?: continue
                // posSide "long" (or side "sell" in net mode) is a liquidated long.
                val long = when (d.optString("posSide")) { "long" -> true; "short" -> false; else -> d.optString("side") == "sell" }
                if (ts >= since) out += LiqEvent(ts, LiqSource.OKX, base, px, px * sz * cv, long)
            }
            if (oldest <= since || oldest == Long.MAX_VALUE) break
            after = oldest
            delay(110) // OKX allows 20 requests per 2 s on this endpoint
        }
        return out.sortedBy { it.t }
    }

    /** Fetches what is missing for [family] since the last download and stores it. */
    suspend fun sync(archive: LiquidationArchive, family: String) {
        val key = "okx:$family"
        val now = System.currentTimeMillis()
        val from = maxOf(archive.fetchedUntil(key) - 60_000L, now - 24 * 3_600_000L)
        val events = history(family, from)
        archive.insert(events)
        archive.setFetchedUntil(key, now)
    }

    /** Every OKX swap liquidation as it happens (contract sizes converted on arrival). */
    fun liveLiquidations(): Flow<StreamEvent> = webSocketFlow(
        "wss://ws.okx.com/ws/v5/public",
        listOf("{\"op\":\"subscribe\",\"args\":[{\"channel\":\"liquidation-orders\",\"instType\":\"SWAP\"}]}"),
        ping = "ping",
        silenceMs = 10 * 60_000L,
        parse = ::parseLive,
    )

    private fun parseLive(text: String): List<StreamEvent> {
        if (!text.startsWith("{")) return emptyList()
        val o = JSONObject(text)
        val data = o.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<StreamEvent>()
        for (i in 0 until data.length()) {
            val x = data.getJSONObject(i)
            val fam = x.optString("instFamily")
            if (!fam.endsWith("-USDT")) continue
            val det = x.optJSONArray("details") ?: continue
            for (j in 0 until det.length()) {
                val d = det.getJSONObject(j)
                val ts = d.optString("ts").toLongOrNull() ?: continue
                val px = d.optString("bkPx").toDoubleOrNull() ?: continue
                val sz = d.optString("sz").toDoubleOrNull() ?: continue
                val long = when (d.optString("posSide")) { "long" -> true; "short" -> false; else -> d.optString("side") == "sell" }
                // Contracts are converted by the receiver, which can wait for the contract table.
                out += StreamEvent.Raw(OkxLive(fam, ts, px, sz, long))
            }
        }
        return out
    }

    /** A live OKX liquidation before contract conversion. */
    data class OkxLive(val family: String, val t: Long, val price: Double, val contracts: Double, val long: Boolean)
}
