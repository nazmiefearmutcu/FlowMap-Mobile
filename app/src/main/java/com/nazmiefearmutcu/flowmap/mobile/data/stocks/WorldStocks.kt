package com.nazmiefearmutcu.flowmap.mobile.data.stocks

import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Primary stock listings only. Keep the exchange suffix in the ticker across search, lists and charts. */
object WorldStocks {
    suspend fun load(market: Market): List<StockRow> = withContext(Dispatchers.IO) {
        require(market.region.isNotEmpty())
        fun filter(field: String, op: String, value: Any) =
            JSONObject().put("left", field).put("operation", op).put("right", value)
        val request = JSONObject()
            .put("columns", JSONArray(listOf("name", "description", "close", "change", "volume", "market_cap_basic", "sector", "industry", "currency", "exchange")))
            .put("filter", JSONArray().put(filter("type", "equal", "stock"))
                .put(filter("exchange", "in_range", JSONArray(market.exchange!!.split(','))))
                .put(filter("is_primary", "equal", true)))
            .put("sort", JSONObject().put("sortBy", "Value.Traded").put("sortOrder", "desc"))
            .put("range", JSONArray(listOf(0, 10000)))
        val body = Http.postJson("https://scanner.tradingview.com/${market.region}/scan", request.toString())
        parse(market, body).also { check(it.isNotEmpty()) }
    }

    fun parse(market: Market, body: String): List<StockRow> {
        val rows = JSONObject(body).getJSONArray("data")
        return buildList {
            for (i in 0 until rows.length()) {
                val d = rows.getJSONObject(i).getJSONArray("d")
                val name = d.optString(0).trim()
                val price = d.optDouble(2)
                if (name.isBlank() || !price.isFinite() || price <= 0) continue
                val code = when (market) {
                    Market.HK -> name.padStart(4, '0')
                    Market.US -> name
                    else -> name.trimEnd('.').replace('.', '-')
                }
                val pct = d.optDouble(3)
                add(StockRow(code + market.suffix, d.optString(1), price,
                    if (pct.isFinite() && pct > -100) price * pct / (100 + pct) else Double.NaN,
                    pct, d.optDouble(4), d.optDouble(5), d.optString(6), d.optString(7), d.optString(8)))
            }
        }.distinctBy { it.ticker }
    }
}
