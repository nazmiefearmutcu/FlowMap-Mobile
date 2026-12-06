package com.nazmiefearmutcu.flowmap.mobile.data.live

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nazmiefearmutcu.flowmap.mobile.data.Liquidation
import com.nazmiefearmutcu.flowmap.mobile.data.Venue

/** Where a recorded liquidation came from. OKX is a liquidation source only (no charts). */
enum class LiqSource(val short: String) { BINANCE("Binance"), BYBIT("Bybit"), OKX("OKX"), GATE("Gate") }

/** One liquidation a venue reported. [usd] is price × size; [long] is a liquidated long position. */
data class LiqEvent(val t: Long, val source: LiqSource, val base: String, val price: Double, val usd: Double, val long: Boolean)

/** "BTCUSDT" → "BTC", "1000PEPEUSDT" → "PEPE", "BTC-USDT" / "BTC_USDT" → "BTC": one name per coin across venues. */
fun liqBase(symbol: String): String {
    var b = symbol.uppercase().substringBefore('-').substringBefore('_').removeSuffix("USDT").removeSuffix("USDC").removeSuffix("PERP")
    for (p in listOf("1000000", "100000", "10000", "1000")) if (b.startsWith(p) && b.length > p.length && b[p.length].isLetter()) { b = b.removePrefix(p); break }
    return b
}

fun Liquidation.toEvent(): LiqEvent = LiqEvent(time, if (venue == Venue.BINANCE) LiqSource.BINANCE else LiqSource.BYBIT, liqBase(symbol), price, price * qty, longLiquidated)

/**
 * Every liquidation the phone has seen, kept for 400 days in a small SQLite table: the live
 * streams of Binance, Bybit and OKX while the app runs, plus the history Gate.io (about a year)
 * and OKX (24 hours) publish, fetched when a chart opens and by a background job.
 * Nothing is inferred: each row is a liquidation a venue reported. Duplicates (the same OKX
 * event from the stream and from history) are ignored by the table's key.
 */
class LiquidationArchive(context: Context) : SQLiteOpenHelper(context, "liquidations.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE liq (t INTEGER NOT NULL, src INTEGER NOT NULL, base TEXT NOT NULL, price REAL NOT NULL, usd REAL NOT NULL, long INTEGER NOT NULL, PRIMARY KEY (src, base, t, price, usd)) WITHOUT ROWID")
        db.execSQL("CREATE INDEX liq_base_t ON liq (base, t)")
        db.execSQL("CREATE INDEX liq_t ON liq (t)")
        db.execSQL("CREATE TABLE fetched (key TEXT PRIMARY KEY, until INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private val pending = ArrayList<LiqEvent>()

    /** Queues a live event; [flush] writes queued events in one transaction. */
    fun add(e: LiqEvent) = synchronized(pending) { pending += e }

    fun flush() {
        val batch = synchronized(pending) { if (pending.isEmpty()) return; ArrayList(pending).also { pending.clear() } }
        insert(batch)
    }

    fun insert(events: List<LiqEvent>) {
        if (events.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues()
            for (e in events) {
                if (e.usd.isNaN() || e.price.isNaN() || e.usd <= 0) continue
                cv.clear()
                cv.put("t", e.t); cv.put("src", e.source.ordinal); cv.put("base", e.base)
                cv.put("price", e.price); cv.put("usd", e.usd); cv.put("long", if (e.long) 1 else 0)
                db.insertWithOnConflict("liq", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Events of one coin (or every coin when [base] is null) in [from, to), optionally one source. */
    fun events(base: String?, from: Long, to: Long, source: LiqSource? = null): List<LiqEvent> {
        val where = StringBuilder("t >= ? AND t < ?")
        val args = arrayListOf(from.toString(), to.toString())
        if (base != null) { where.append(" AND base = ?"); args += base }
        if (source != null) { where.append(" AND src = ?"); args += source.ordinal.toString() }
        val out = ArrayList<LiqEvent>()
        readableDatabase.query("liq", arrayOf("t", "src", "base", "price", "usd", "long"), where.toString(), args.toTypedArray(), null, null, "t").use { c ->
            while (c.moveToNext()) out += LiqEvent(c.getLong(0), LiqSource.entries[c.getInt(1)], c.getString(2), c.getDouble(3), c.getDouble(4), c.getInt(5) == 1)
        }
        return out
    }

    /** Long and short totals per [bucketMs] bucket over [from, to) (all coins unless [base]). */
    fun totals(from: Long, to: Long, bucketMs: Long, base: String? = null, source: LiqSource? = null): List<Triple<Long, Double, Double>> {
        val where = StringBuilder("t >= ? AND t < ?")
        val args = arrayListOf(from.toString(), to.toString())
        if (base != null) { where.append(" AND base = ?"); args += base }
        if (source != null) { where.append(" AND src = ?"); args += source.ordinal.toString() }
        val sql = "SELECT (t / $bucketMs) * $bucketMs AS b, SUM(CASE WHEN long = 1 THEN usd ELSE 0 END), SUM(CASE WHEN long = 0 THEN usd ELSE 0 END) FROM liq WHERE $where GROUP BY b ORDER BY b"
        val out = ArrayList<Triple<Long, Double, Double>>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c -> while (c.moveToNext()) out += Triple(c.getLong(0), c.getDouble(1), c.getDouble(2)) }
        return out
    }

    /** Largest coins by liquidated value over [from, to). */
    fun topCoins(from: Long, to: Long, limit: Int = 20): List<Triple<String, Double, Double>> {
        val sql = "SELECT base, SUM(CASE WHEN long = 1 THEN usd ELSE 0 END) AS l, SUM(CASE WHEN long = 0 THEN usd ELSE 0 END) AS s FROM liq WHERE t >= ? AND t < ? GROUP BY base ORDER BY l + s DESC LIMIT $limit"
        val out = ArrayList<Triple<String, Double, Double>>()
        readableDatabase.rawQuery(sql, arrayOf(from.toString(), to.toString())).use { c -> while (c.moveToNext()) out += Triple(c.getString(0), c.getDouble(1), c.getDouble(2)) }
        return out
    }

    /** Oldest recorded event (all sources, or one), or 0 when empty. */
    fun oldest(base: String? = null, source: LiqSource? = null): Long {
        val where = listOfNotNull(base?.let { "base = ?" }, source?.let { "src = ?" }).joinToString(" AND ").ifEmpty { "1 = 1" }
        val args = listOfNotNull(base, source?.ordinal?.toString()).toTypedArray()
        readableDatabase.rawQuery("SELECT MIN(t) FROM liq WHERE $where", args).use { c -> return if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L }
    }

    /** Remembers how far a history download reached, so the next one only fetches newer events. */
    fun fetchedUntil(key: String): Long =
        readableDatabase.rawQuery("SELECT until FROM fetched WHERE key = ?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    fun setFetchedUntil(key: String, until: Long) {
        writableDatabase.insertWithOnConflict("fetched", null, ContentValues().apply { put("key", key); put("until", until) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun prune(keepMs: Long = 400L * 86_400_000L) {
        writableDatabase.delete("liq", "t < ?", arrayOf((System.currentTimeMillis() - keepMs).toString()))
    }
}
