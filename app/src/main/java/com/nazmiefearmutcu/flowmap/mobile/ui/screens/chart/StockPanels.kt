package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.MarketState
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuote
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

private fun stateColor(s: MarketState?): Color = when (s) {
    MarketState.OPEN -> Fm.green
    MarketState.PRE, MarketState.POST -> Fm.orange
    else -> Fm.textFaint
}

/** Header of a US stock: ticker and company, price and change, market status and day statistics. */
@Composable
fun StockHeader(ticker: String, q: StockQuote?, error: String?, watched: Boolean, onSymbol: () -> Unit, onWatch: () -> Unit, onAlerts: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSymbol).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ticker, color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Icon(Icons.Default.ArrowDropDown, tr("Change symbol", "Sembolü değiştir"), tint = Fm.text)
            }
            Column(Modifier.weight(1f)) {
                Text(q?.name ?: "", color = Fm.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("Stock · ${q?.exchange.orEmpty()} · ${q?.currency.orEmpty()}", "Hisse · ${q?.exchange.orEmpty()} · ${q?.currency.orEmpty()}"), color = Fm.textFaint, fontSize = 11.sp, maxLines = 1)
            }
            IconButton(onClick = onWatch, modifier = Modifier.size(40.dp)) { Icon(if (watched) Icons.Default.Star else Icons.Default.StarBorder, tr("Watchlist", "İzleme listesi"), tint = if (watched) Fm.yellow else Fm.textDim) }
            IconButton(onClick = onAlerts, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.NotificationsNone, tr("Price alerts", "Fiyat alarmları"), tint = Fm.textDim) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val up = (q?.change ?: 0.0) >= 0
                Text(q?.let { Fmt.money(it.price) } ?: "—", color = priceFlash(q?.price ?: Double.NaN, if (up) Fm.up else Fm.down), fontWeight = FontWeight.Bold, fontSize = 24.sp, style = Fm.num)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (q != null) Text("${if (up) "+" else ""}${Fmt.moneyDelta(q.change)} (${Fmt.pct(q.changePct)})", color = if (up) Fm.up else Fm.down, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, style = Fm.num)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(7.dp).clip(CircleShape).background(stateColor(q?.state)))
                    Spacer(Modifier.width(4.dp))
                    Text(q?.state?.label ?: if (error != null) tr("Unavailable", "Alınamadı") else tr("Loading…", "Yükleniyor…"), color = Fm.textDim, fontSize = 12.sp, maxLines = 1)
                }
            }
            Column(Modifier.width(184.dp).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    Mini(tr("Day high", "Gün yükseği"), q?.let { Fmt.money(it.dayHigh) } ?: "—", Modifier.weight(1f))
                    Mini(tr("Day low", "Gün düşüğü"), q?.let { Fmt.money(it.dayLow) } ?: "—", Modifier.weight(1f))
                }
                Row {
                    Mini(tr("Volume", "Hacim"), q?.let { Fmt.compact(it.volume) } ?: "—", Modifier.weight(1f))
                    Mini(tr("Prev close", "Önceki kapanış"), q?.let { Fmt.money(it.previousClose) } ?: "—", Modifier.weight(1f))
                }
            }
        }
        // Pre-market or after-hours price, measured from the regular-session close.
        if (q != null && q.hasExt) {
            val up = q.extChange >= 0
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Text(if (q.extState == MarketState.PRE) tr("Pre-market", "Seans öncesi") else tr("After hours", "Seans sonrası"), color = Fm.textDim, fontSize = 12.sp)
                Spacer(Modifier.width(6.dp))
                Text(Fmt.money(q.extPrice), color = Fm.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Fm.num)
                Spacer(Modifier.width(6.dp))
                Text("${if (up) "+" else ""}${Fmt.moneyDelta(q.extChange)} (${Fmt.pct(q.extChangePct)})", color = if (up) Fm.up else Fm.down, fontSize = 12.sp, style = Fm.num)
                Spacer(Modifier.width(6.dp))
                Text(Fmt.timeMin(q.extTime), color = Fm.textFaint, fontSize = 11.sp, style = Fm.num)
            }
        }
        error?.takeIf { q == null }?.let { Text(it, color = Fm.red, fontSize = 12.sp) }
    }
}

@Composable
private fun Mini(k: String, v: String, modifier: Modifier) {
    Column(modifier) {
        Text(k, color = Fm.textDim, fontSize = 10.sp, lineHeight = 12.sp)
        Text(v, color = Fm.text, fontSize = 11.5.sp, lineHeight = 14.sp, style = Fm.num, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Key numbers of a stock under the chart (stocks have no free order book or tape). */
@Composable
fun StockInfoPanel(q: StockQuote?, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(tr("Key statistics", "Temel istatistikler"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
        if (q == null) { Text(tr("Loading…", "Yükleniyor…"), color = Fm.textDim); return@Column }
        Row2(tr("Last price", "Son fiyat"), "${Fmt.money(q.price)} ${q.currency}")
        Row2(tr("Change", "Değişim"), "${Fmt.moneyDelta(q.change)} (${Fmt.pct(q.changePct)})", if (q.change >= 0) Fm.up else Fm.down)
        if (q.hasExt) Row2(
            if (q.extState == MarketState.PRE) tr("Pre-market", "Seans öncesi") else tr("After hours", "Seans sonrası"),
            "${Fmt.money(q.extPrice)} (${Fmt.pct(q.extChangePct)})", if (q.extChange >= 0) Fm.up else Fm.down,
        )
        Row2(tr("Previous close", "Önceki kapanış"), Fmt.money(q.previousClose))
        Row2(tr("Day range", "Gün aralığı"), "${Fmt.money(q.dayLow)} – ${Fmt.money(q.dayHigh)}")
        Row2(tr("52-week range", "52 hafta aralığı"), "${Fmt.money(q.low52)} – ${Fmt.money(q.high52)}")
        val pos52 = if (q.high52 > q.low52) (q.price - q.low52) / (q.high52 - q.low52) * 100 else Double.NaN
        Row2(tr("Position in 52-week range", "52 hafta aralığındaki konum"), Fmt.pct(pos52, 0, false))
        Row2(tr("Volume (shares)", "Hacim (adet)"), Fmt.compact(q.volume))
        Row2(tr("Traded value (approx.)", "İşlem değeri (yaklaşık)"), Fmt.compact(q.volume * q.price) + " " + q.currency)
        Row2(tr("Exchange", "Borsa"), q.exchange)
        Row2(tr("Status", "Durum"), q.state.label)
        Row2(tr("Last trade", "Son işlem"), if (q.marketTime > 0) Fmt.dateTime(q.marketTime) else "—")
        Spacer(Modifier.size(6.dp))
        ProvenanceBadge(Provenance.REST, extra = tr("Yahoo Finance · listing: Nasdaq Trader", "Yahoo Finance · liste: Nasdaq Trader"))
        if (com.nazmiefearmutcu.flowmap.mobile.data.Market.forTicker(q.ticker).us) Text(tr("Stock prices can be delayed. Regular session 09:30–16:00, pre-market from 04:00 and after hours until 19:00 (New York). Yahoo publishes no volume for extended hours.", "Hisse fiyatları gecikmeli olabilir. Normal seans 09:30–16:00; seans öncesi 04:00'ten, seans sonrası 19:00'a kadar (New York). Yahoo uzatılmış saatlerde hacim yayınlamaz."), color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Row2(k: String, v: String, color: Color = Fm.text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(v, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Fm.num)
    }
}
