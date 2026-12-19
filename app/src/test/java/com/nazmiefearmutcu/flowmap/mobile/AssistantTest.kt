package com.nazmiefearmutcu.flowmap.mobile

import com.nazmiefearmutcu.flowmap.mobile.assistant.Action
import com.nazmiefearmutcu.flowmap.mobile.assistant.Assets
import com.nazmiefearmutcu.flowmap.mobile.assistant.Chat
import com.nazmiefearmutcu.flowmap.mobile.assistant.LocalBrain
import com.nazmiefearmutcu.flowmap.mobile.assistant.Msg
import com.nazmiefearmutcu.flowmap.mobile.assistant.Parse
import com.nazmiefearmutcu.flowmap.mobile.assistant.StreamAccumulator
import com.nazmiefearmutcu.flowmap.mobile.assistant.Tools
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertKind
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertRules
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertStore
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.PriceAlert
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.Reminder
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockListing
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AssistantTest {
    private val perps = listOf("BTC", "ETH", "SOL", "XRP", "DOGE", "AVAX", "LINK", "PAXG", "XAU", "NVDA", "TSLA", "SUI", "ONE", "PLAY", "GAS", "TIA", "W", "SAGA", "HER", "ACE", "ARB", "OP", "SEI").associateWith { "${it}USDT" }
    private val stocks = listOf("NVDA" to "NVIDIA Corporation", "TSLA" to "Tesla, Inc.", "AAPL" to "Apple Inc.", "AVGO" to "Broadcom Inc.", "COIN" to "Coinbase Global", "ON" to "ON Semiconductor", "ALL" to "Allstate", "SNDK" to "Sandisk Corporation", "KUR" to "Kur Inc", "AMD" to "Advanced Micro Devices", "ALRM" to "Alarm.com Holdings", "BAND" to "Bandwidth Inc", "CALM" to "Cal-Maine Foods", "TEMPUS" to "Tempus AI", "MARKET" to "Market Vectors Trust", "NEWS" to "Newsmax Inc", "TEMA" to "Tema Oil")
        .map { StockListing(it.first, it.second, "Q", false) }
    private val nonCoin = mapOf("NVDAUSDT" to "EQUITY", "TSLAUSDT" to "EQUITY", "XAUUSDT" to "COMMODITY")
    private val prices = mapOf("BTCUSDT" to 64_000.0, "ETHUSDT" to 1_900.0, "XRPUSDT" to 1.31, "US:NVDA" to 182.0, "XAUUSDT" to 4_150.0)

    /** Sunday, 6 December 2026, 14:20. */
    private val now = LocalDateTime.of(2026, 12, 6, 14, 20)
    private fun brain() = LocalBrain({ Assets.match(it, perps, stocks, nonCoin) }, { prices[it] ?: 100.0 }, { now })

    /** "tool key=value …" for each call; "?" for a question or answer, "!" when not understood. */
    private suspend fun LocalBrain.told(q: String): String {
        val t = think(q)
        if (t.unknown) return "!"
        if (t.calls.isEmpty()) return "?"
        return t.calls.joinToString(" + ") { c -> c.tool + c.args.keySet().sorted().filter { k -> c.args[k].toString().let { it != "false" && it != "[]" } }.joinToString("") { k -> " $k=" + c.args[k].toString().removeSuffix(".0").replace("\"", "") } }
    }

    private fun table(rows: String) = runTest {
        val wrong = rows.trimIndent().lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val (q, want) = line.split(" => ").map { it.trim() }
            val got = brain().told(q)
            if (got == want) null else "$q\n   want $want\n   got  $got"
        }
        assertTrue(wrong.joinToString("\n", "\n"), wrong.isEmpty())
    }

    @Test
    fun priceAlerts() = table(
        """
        BTC 70 bin olunca haber ver => create_price_alert condition=auto symbol=BTCUSDT value=70000
        bitcoin 70.000 olduğunda bana bildir => create_price_alert condition=auto symbol=BTCUSDT value=70000
        BTC 60 binin altına düşerse haber ver => create_price_alert condition=below symbol=BTCUSDT value=60000
        btc 65k'yı geçerse alarm çal => create_price_alert condition=above ring=true symbol=BTCUSDT value=65000
        Bitcoin altmış beş bine gelince alarm kur => create_price_alert condition=auto ring=true symbol=BTCUSDT value=65000
        BTC için 70000'e alarm kur => create_price_alert condition=auto ring=true symbol=BTCUSDT value=70000
        fiyat 70 bine geldiğinde bana haber ver btc => create_price_alert condition=auto symbol=BTCUSDT value=70000
        eth 2.000 dolar olursa uyar => create_price_alert condition=auto symbol=ETHUSDT value=2000
        XRP 1,250 olursa haber ver => create_price_alert condition=auto symbol=XRPUSDT value=1.25
        NVDA %5 yükselirse alarm çal => create_price_alert condition=percent_up ring=true symbol=US:NVDA value=5
        nvidia yüzde 3 düşerse haber ver => create_price_alert condition=percent_down symbol=US:NVDA value=3
        BTC günlük %10 düşerse haber ver => create_price_alert condition=day_change_down symbol=BTCUSDT value=10
        altın 4200 olunca beni uyandır => create_price_alert condition=auto ring=true symbol=XAUUSDT value=4200
        BTC 70 bin olursa haber ver ve 60 bine düşerse alarm çal => create_price_alert condition=auto symbol=BTCUSDT value=70000 + create_price_alert condition=below ring=true symbol=BTCUSDT value=60000
        tell me when BTC drops below 60k => create_price_alert condition=below symbol=BTCUSDT value=60000
        alert me when ethereum hits 2,000 => create_price_alert condition=auto symbol=ETHUSDT value=2000
        Ring an alarm if NVDA rises 5% => create_price_alert condition=percent_up ring=true symbol=US:NVDA value=5
        SNDK 300 doları geçince haber ver => create_price_alert condition=above symbol=US:SNDK value=300
        BTC alarmı kur => ?
        BTC 24 saatlik %5 düşerse haber ver => create_price_alert condition=day_change_down symbol=BTCUSDT value=5
        sol 24 saatte yüzde 8 yükselirse alarm çal => create_price_alert condition=day_change_up ring=true symbol=SOLUSDT value=8
        doge 0,5 olursa haber ver => create_price_alert condition=auto symbol=DOGEUSDT value=0.5
        remind me when BTC hits 70k => create_price_alert condition=auto symbol=BTCUSDT value=70000
        BTC 70 bin olunca hatırlat => create_price_alert condition=auto symbol=BTCUSDT value=70000
        wake me if btc falls to 55k => create_price_alert condition=below ring=true symbol=BTCUSDT value=55000
        btc 100k olursa bana haber verir misin => create_price_alert condition=auto symbol=BTCUSDT value=100000
        Bitcoin 63.500 doların altına inerse beni uyar => create_price_alert condition=below symbol=BTCUSDT value=63500
        solana 250 dolara ulaşırsa haber ver => create_price_alert condition=auto symbol=SOLUSDT value=250
        eth yüzde on artarsa haber ver => create_price_alert condition=percent_up symbol=ETHUSDT value=10
        tesla 400 doları aşarsa alarm kur => create_price_alert condition=above ring=true symbol=US:TSLA value=400
        BTC %2 oynarsa haber ver => create_price_alert condition=percent_up symbol=BTCUSDT value=2 + create_price_alert condition=percent_down symbol=BTCUSDT value=2
        ETH 1800 olursa çalsın => create_price_alert condition=auto ring=true symbol=ETHUSDT value=1800
        notify me if btc goes above 70k => create_price_alert condition=above symbol=BTCUSDT value=70000
        """,
    )

    @Test
    fun clockAlarmsAndReminders() = table(
        """
        yarın 7'de alarm kur => create_reminder at=2026-12-07T07:00 ring=true text=Alarm
        bana alarm kur => ?
        yarin 7 de alarm kur => create_reminder at=2026-12-07T07:00 ring=true text=Alarm
        yarın 6 da uyandır beni => create_reminder at=2026-12-07T06:00 ring=true text=Alarm
        yarın 8'e alarmımı kur => create_reminder at=2026-12-07T08:00 ring=true text=Alarm
        alarm kur saat 23:15 => create_reminder at=2026-12-06T23:15 ring=true text=Alarm
        yarın 8 alarm kur => create_reminder at=2026-12-07T08:00 ring=true text=Alarm
        sabah 7 ye alarm kur => create_reminder at=2026-12-07T07:00 ring=true text=Alarm
        15 dk sonra fırını kapatmamı hatırlat => create_reminder at=2026-12-06T14:35 text=fırını kapatmamı
        her pazartesi 10'da toplantıyı hatırlat => create_reminder at=2026-12-07T10:00 days=[1] text=toplantıyı
        5 dakikalık zamanlayıcı kur => create_reminder at=2026-12-06T14:25 ring=true text=Alarm
        yarın saat 3'te doktoru hatırlat => create_reminder at=2026-12-07T15:00 text=doktoru
        alarmı iptal et => list_alerts
        saat 8 buçukta alarm kur => create_reminder at=2026-12-06T20:30 ring=true text=Alarm
        yarın sabah yedi buçukta uyandır => create_reminder at=2026-12-07T07:30 ring=true text=Alarm
        10 dakika sonra alarm kur => create_reminder at=2026-12-06T14:30 ring=true text=Alarm
        on dakikaya alarm kur => create_reminder at=2026-12-06T14:30 ring=true text=Alarm
        yarım saat sonra çayı kapatmamı hatırlat => create_reminder at=2026-12-06T14:50 text=çayı kapatmamı
        20 dakika sonra ETH'ye bakmamı hatırlat => create_reminder at=2026-12-06T14:40 text=ETH'ye bakmamı
        akşam 9'da grafiğe bakmayı hatırlat => create_reminder at=2026-12-06T21:00 text=grafiğe bakmayı
        hafta içi her sabah 6:45'te alarm kur => create_reminder at=2026-12-07T06:45 days=[1,2,3,4,5] ring=true text=Alarm
        cuma 15:30'da tarım dışı istihdamı hatırlat => create_reminder at=2026-12-11T15:30 text=tarım dışı istihdamı
        Wake me at 7:30 tomorrow => create_reminder at=2026-12-07T07:30 ring=true text=Alarm
        Remind me in 20 minutes to check ETH => create_reminder at=2026-12-06T14:40 text=check ETH
        set an alarm for 6 pm => create_reminder at=2026-12-06T18:00 ring=true text=Alarm
        Her sabah 9'da piyasa özeti gönder => create_brief at=2026-12-07T09:00 days=[1,2,3,4,5,6,7]
        Send me a brief every morning at 9 => create_brief at=2026-12-07T09:00 days=[1,2,3,4,5,6,7]
        yarın 14:00'te toplantıyı takvime ekle => add_calendar_event start=2026-12-07T14:00 title=toplantıyı
        alarmlarım => list_alerts
        hangi alarmlar var => list_alerts
        tüm alarmları sil => delete_alerts what=all
        BTC alarmını sil => delete_alerts symbol=BTCUSDT
        delete all alarms => delete_alerts what=all
        """,
    )

    @Test
    fun marketAndApp() = table(
        """
        BTC kaç => get_price symbol=BTCUSDT
        bitcoin ne kadar => get_price symbol=BTCUSDT
        NVDA price => get_price symbol=US:NVDA
        broadcom fiyatı => get_price symbol=US:AVGO
        eth => get_price symbol=ETHUSDT
        ETH 4 saatlik RSI => get_technicals interval=4h symbol=ETHUSDT
        BTC RSI => get_technicals symbol=BTCUSDT
        SOL fonlama => get_derivatives symbol=SOLUSDT
        btc likidasyonları => get_derivatives symbol=BTCUSDT
        En çok yükselenler => get_movers direction=up market=crypto
        bugün en çok düşen hisseler => get_movers direction=down market=nasdaq
        Top gainers => get_movers direction=up market=crypto
        Bitcoin haberleri => get_news query=BTC
        son haberler neler => get_news
        korku endeksi kaç => get_mood
        Piyasa özeti => get_brief
        Market brief => get_brief
        BTC 15 dakikalık grafiği aç, RSI ekle => open_chart indicators=[RSI] interval=15m symbol=BTCUSDT
        Open the BTC 15m chart and add RSI => open_chart indicators=[RSI] interval=15m symbol=BTCUSDT
        likidasyon haritasını aç => open_screen screen=liq_map
        Tesla'yı favorilere ekle => edit_favourites action=add symbol=US:TSLA
        koyu tema yap => change_setting name=theme value=dark
        Neler yapabilirsin? => ?
        annemi ara => prepare_call who=annemi
        Ahmet'e mesaj at: geç kalacağım => prepare_message text=geç kalacağım who=Ahmet
        feneri aç => set_flashlight on=true
        feneri kapat => set_flashlight
        alarm sesini 80 yap => set_volume percent=80 stream=alarm
        şarj kaç => get_battery
        YouTube aç => open_app name=YouTube
        hayatın anlamı nedir => !
        """,
    )

    @Test
    fun followUpsKeepTheSubject() = runTest {
        val b = brain()
        assertEquals("get_price symbol=BTCUSDT", b.told("btc kaç"))
        assertEquals("get_technicals symbol=BTCUSDT", b.told("peki rsi?"))
        assertEquals("create_price_alert condition=auto symbol=BTCUSDT value=70000", b.told("70 bin olursa haber ver"))
        assertEquals("?", b.told("ETH alarmı kur"))
        assertEquals("create_price_alert condition=auto ring=true symbol=ETHUSDT value=2100", b.told("2100"))
        assertEquals("?", b.told("alarm kur"))
        assertEquals("create_reminder at=2026-12-07T07:00 ring=true text=Alarm", b.told("yarın 7"))
        assertEquals("?", b.told("alarm kur"))
        assertEquals("?", b.told("vazgeç"))
        assertEquals("get_price symbol=SOLUSDT", b.told("sol kaç"))
    }

    @Test
    fun everydayWordsAreNotAssets() {
        for (s in listOf("bana alarm kur", "her sabah 9'da özet gönder", "ses aç", "one more time", "ne var ne yok")) assertEquals(s, emptyList<String>(), Assets.match(s, perps, stocks, nonCoin))
        assertEquals(listOf("BTCUSDT", "ETHUSDT"), Assets.match("btc'nin ve ethereum'un durumu", perps, stocks, nonCoin))
    }

    @Test
    fun numbersReadBothWays() {
        assertEquals(listOf(65_000.0, 65.0), Parse.readings("65.000"))
        assertEquals(listOf(1_250.5), Parse.readings("1.250,50"))
        assertEquals(listOf(0.45), Parse.readings("0,45"))
        assertEquals(1_500_000.0, Parse.numbers("1,5 milyon").single().values.single(), 0.0)
    }

    private fun candle(t: Long, h: Double, l: Double) = Candle(t, l, h, l, l, 0.0, 0.0, 0.0)
    private val alert = PriceAlert(1, Venue.BINANCE, "BTCUSDT", AlertKind.ABOVE, 70_000.0, createdAt = 600_000, armed = true, ring = true)

    @Test
    fun touchBetweenChecksStillFires() {
        val (next, at) = AlertRules.replay(alert, listOf(candle(600_000, 69_000.0, 68_000.0), candle(660_000, 70_010.0, 68_000.0)), 68_500.0, now = 900_000)
        assertEquals(719_000L, at)
        assertEquals(false, next.enabled)
        // The high came before the alert existed.
        assertNull(AlertRules.replay(alert, listOf(candle(540_000, 71_000.0, 68_000.0)), 68_500.0, now = 900_000).second)
        assertNotNull(AlertRules.replay(alert, emptyList(), 70_000.0, now = 900_000).second)
        // A repeating alert re-arms only after the price has left the level.
        val again = AlertRules.replay(alert.copy(repeat = true), emptyList(), 70_100.0, now = 900_000).first
        assertNull(AlertRules.replay(again, listOf(candle(960_000, 70_200.0, 70_050.0)), 70_100.0, now = 1_000_000).second)
        assertEquals(true, AlertRules.replay(again, emptyList(), 69_900.0, now = 1_100_000).first.armed)
        assertEquals(listOf(alert), AlertStore.decode(AlertStore.encode(listOf(alert))))
    }

    @Test
    fun remindersRepeatOnTheirDays() {
        val z = ZoneId.of("Europe/Istanbul")
        fun ms(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli()
        val r = Reminder(1, ms(7, 9), "x", true, setOf(1, 5))
        assertEquals(ms(7, 9), r.nextAfter(ms(6, 12), z))
        assertEquals(ms(11, 9), r.nextAfter(ms(7, 9), z))
        assertNull(r.copy(days = emptySet()).nextAfter(ms(7, 9), z))
    }

    @Test
    fun claudeStreamIsRebuilt() {
        val said = StringBuilder()
        val a = StreamAccumulator { said.append(it) }
        listOf(
            """{"type":"message_start","message":{}}""",
            """{"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}""",
            """{"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"abc"}}""",
            """{"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}""",
            """{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"Kuru"}}""",
            """{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"yorum"}}""",
            """{"type":"content_block_start","index":2,"content_block":{"type":"tool_use","id":"t1","name":"create_price_alert","input":{}}}""",
            """{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"{\"symbol\":\"BTC\","}}""",
            """{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"\"value\":70000}"}}""",
            """{"type":"content_block_stop","index":2}""",
            """{"type":"message_delta","delta":{"stop_reason":"tool_use"}}""",
            """{"type":"message_stop"}""",
        ).forEach { a.event(JSONObject(it)) }
        assertEquals("Kuruyorum", said.toString())
        assertEquals("tool_use", a.stop)
        assertTrue(a.done)
        val c = a.content()
        assertEquals("abc", c.getJSONObject(0).getString("signature"))
        assertEquals(70_000, c.getJSONObject(2).getJSONObject("input").getInt("value"))
    }

    @Test
    fun toolSchemasAndChatAreValidJson() {
        for (t in Tools.all) {
            val s = JSONObject(t.schema().toString()).getJSONObject("input_schema")
            assertTrue(t.name, t.required.all { s.getJSONObject("properties").has(it) })
        }
        val l = listOf(Msg(1, true, "selam"), Msg(2, false, "ok", listOf("kart"), listOf(Action("Geri al", "undo_alert", "5"))))
        assertEquals(l, Chat.decode(Chat.encode(l)))
    }
}
