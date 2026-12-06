<p align="center">
  <img src="docs/media/banner.png" alt="FlowMap — See the liquidity. Heatmap · Order flow · DOM" width="100%">
</p>

# FlowMap Mobile

FlowMap Mobile brings the FlowMap liquidity heatmap to Android. It shows where resting orders sit, where positions were and would be liquidated, how price moves through them, and what the market is saying about it, all on a phone. The order book, trades and liquidations stream directly from Binance and Bybit. There is no account and no FlowMap server, and the app never places orders.

It is the mobile companion of the [FlowMap Trade Terminal](https://github.com/nazmiefearmutcu/FlowMap-Trade-Terminal) desktop app. It brings together, in one app, parts that were separate desktop projects:

| From | What it contributes to the mobile app |
|---|---|
| **FlowMap** | Live order-book heatmap recorded on the device, best bid/offer, trade bubbles, CVD, DOM ladder and tape; Pixel and Smooth chart styles |
| **Crocodile** | Normalised, keyless venue connectors (Binance USDⓈ-M and Bybit linear) with provenance labels on every number |
| **Awareness** | Curated tier 1–3 publisher feeds, a quality gate against promotional headlines, story clustering and headline tone |
| **showMe** | Market monitor: heat tiles, sortable perpetuals table, watchlist, funding and open interest |

> **Status:** 1.2.0, Android only, in English and Turkish (*Me › Language*). Every chart shows recorded data; nothing is modelled or estimated. See the [changelog](CHANGELOG.md).
>
> **[Download the APK](https://github.com/nazmiefearmutcu/FlowMap-Mobile/releases/latest)**: a development-signed test build for Android 8.0 or later. Check it against `SHA256SUMS.txt`.

## Screens

<p align="center">
  <img src="docs/media/screen-liq-heatmap.png" width="24%" alt="Liquidation heatmap">
  <img src="docs/media/screen-liq-map.png" width="24%" alt="Liquidation map by leverage">
  <img src="docs/media/screen-chart.png" width="24%" alt="Live order-book heatmap with DOM">
  <img src="docs/media/screen-liq-data.png" width="24%" alt="Live liquidations">
</p>
<p align="center">
  <img src="docs/media/screen-overview.png" width="24%" alt="Market overview">
  <img src="docs/media/screen-markets.png" width="24%" alt="Markets">
  <img src="docs/media/screen-news.png" width="24%" alt="News">
</p>

| Tab | What it shows |
|---|---|
| **Home › Overview** | Fear & Greed, market breadth, BTC/ETH/SOL with 48 h sparklines, the live liquidation tally, top gainers and losers |
| **Home › Liq Map** | *Liq Heatmap*: recorded liquidations over time with candles (6 h to 1 month, Binance, Bybit and OKX, four colour ramps, minimum-size slider). *Liq Map*: real Hyperliquid positions by liquidation price and leverage, with cumulative long and short curves. *Pair* shows one venue's liquidations; *Symbol* adds up every venue. The chart is resized with the grip above it. |
| **Home › Liq Data** | Forced liquidations from Binance (all markets) and Bybit (most active symbols): totals, a per-minute chart, a by-symbol breakdown and a filterable live feed |
| **Home › Longs/Shorts** | Global account, top-trader account, top-trader position and taker buy/sell ratios, from 5 m to 1 d |
| **Home › Funding** | Funding rates of every perpetual on both venues side by side, plus funding history and 14-day open interest for the selected symbol |
| **Search** | One search on Home and on the Chart tab finds Binance/Bybit perpetuals and US-listed stocks and ETFs by ticker or company name. A company ticker (SNDK) lists the stock first and its stock-tracking perpetual after it; a coin ticker (SOL, BTC) lists the perpetual first. Stock charts include pre-market and after hours (shaded), switchable in Chart settings. |
| **Markets** | Heat tiles of the most traded contracts or stocks, then search, a *Filter* button (crypto perpetuals with live tickers, or every stock listed on Nasdaq, NYSE or NYSE American, by sector), a *Sort* button and *Customize*, and your own watchlists: *Favourites* plus as many named lists as you like, each with its own order, which can be renamed, reordered and deleted. US stocks can be added to them too. Tap a row to open the live chart; long-press it to open its Liq Map. |
| **Chart** | Four views over a resizable panel with the order book (grouping, bids/asks view, coin or USDT amounts, cumulative depth, buy/sell ratio), trades and contract details (mark and index price, basis, funding countdown, open interest). *Simple*: one calm line for 1D–All with the period's change and finger scrubbing. *Pro*: candles in 11 styles, 15 intervals with unlimited scroll-back, 11 overlay and 16 pane indicators, 13 drawing tools, crosshair with an OHLC data bar, countdown to candle close, log/percent/indexed/inverted scales, compare symbols, price-alert lines and chart sharing. *Heatmap*: FlowMap's liquidity heatmap with a 1m to 1d candle timeframe; 12 hours of history are reconstructed from 1-minute candles (marked `ESTIMATE`) and the live order book, recorded once per second, continues at the right edge, with price line, BBO, trade bubbles, VWAP and a resizable CVD pane. *Depth*: cumulative bids and asks within ±0.25 % to ±10 % of the mid price. Turn the phone sideways for a full-screen chart. |
| **News** | Stories from the Fed, ECB, BoE, BoJ, SEC, Bloomberg, WSJ, FT, CNBC, MarketWatch, The Economist, CoinDesk, Cointelegraph, Decrypt and The Block, grouped by event, with each publisher's tier |
| **Me** | Venue; theme (dark, light, OLED black, system), accent colour, green-up or red-up and colour-blind-safe candle colours; the Chart tab's opening view, time zone, price alerts and chart window sizes; heatmap style, colour ramp, haptics and keep-screen-on; the gesture guide; data sources and the disclaimer |

## Gestures

Every chart uses one multi-touch engine. Any part of the chart can be reached without menus.

| Gesture | Effect |
|---|---|
| One finger drag | Pans freely in time and price; a flick keeps it gliding |
| Two or more fingers | Move together to pan. Pinch **sideways** to zoom time, **up and down** to zoom price, **diagonally** for both, always around your fingers. Zoom starts only after a clear spread or pinch (8%), so a two-finger drag never rescales by accident. |
| Tap | Shows the crosshair and tooltip at that point; tap again to hide them |
| Long-press and drag | Scrubs the crosshair, with a haptic tick |
| Drag the price axis / time axis | Stretches that axis only |
| Double-tap the chart | Resets the view; double-tap an axis to fit it again |
| **LIVE** button | Returns to the newest data after you pan back in time |
| ⛶ button or turning the phone | Full-screen landscape chart; Back exits |
| Drag a grip | Resizes the chart, the panel under it or an indicator pane; double-tap a grip to collapse or restore. Each chart remembers its size. |
| Drawing mode (✎) | Pick a tool, then drag on the chart or tap its points. Tap a drawing to select it; drag its handles or body to edit it. |
| Simple view | One finger scrubs through the period with haptic ticks; nothing pans or zooms. |

## How the numbers are made

FlowMap shows recorded data only: nothing is modelled or estimated. Every chart carries a badge saying where its data came from.

| Badge | Meaning |
|---|---|
| `L2 LIVE` | Incremental order book from the venue. Binance books are rebuilt from a REST snapshot plus `depthUpdate` events, following Binance's U/u/pu sequencing; a gap triggers a resync. Bybit sends its own snapshot and deltas. |
| `LIVE` | Streamed or recorded from the venue (trades, liquidations) |
| `REST` | Polled from the venue's public API (tickers, ratios, funding, candles, trades) |

**Liquidation heatmap.** Each cell is the dollar value of the liquidations a venue reported in that time column and price row, and each liquidation is also drawn as a bubble on the candles. The data comes from these places:
- Gate.io's public liquidation history, about a year back, one hour per request; it is downloaded as you open longer windows and backfilled by the background job.
- OKX's public liquidation history, which covers the last 24 hours.
- Every liquidation the phone records live from Binance, Bybit and OKX while the app runs.
- A background job that downloads OKX's history every 6 hours, so the record keeps growing with the app closed.

Records are kept for 400 days in a local SQLite table. *Pair* shows one venue and *Symbol* adds up all four. The colour scale tops out at the 97th percentile of non-empty cells; the tooltip shows exact long and short values.

**Liquidation map.** Hyperliquid is an on-chain exchange, so every account's open positions and the exact price at which the exchange would liquidate them are public. The app reads the most active accounts: the head of Hyperliquid's own leaderboard, fetched as a 1.5 MB range of the file. It then asks the exchange for each account's positions and sums the position value at each liquidation price, stacked by leverage band. The map covers the scanned accounts only, and the screen states their share of open interest. Coins not listed on Hyperliquid have no map.

**Heatmap history.** No venue publishes past order books. Before the live recording starts, the order-book heatmap shows the value actually traded at each price per candle, from the venue's own trades (Binance: the latest 10 000 aggregated trades; Bybit: the latest 1 000). Seller-initiated trades form the bid side, buyer-initiated the ask side. A cyan line marks where the real order-book recording starts.

**1-second candles** are built on the phone from the venue's trades, because no venue serves 1 s futures candles. A second without trades repeats the previous close with zero volume.

**Navigation never changes a value.** Panning moves the picture and nothing else. Heatmap cells are combined into fixed blocks tied to the data, liquidation-map buckets are fixed groups of price rows, and every colour and bar scale is set from the data, not from what is on screen. Zooming switches between power-of-two block sizes. Price auto-fit never runs during a pan: it applies on first view, on double-tap, and to new live data at the live edge. A two-finger drag only pans until the fingers clearly spread or pinch. The inspection crosshair is pinned to a time and price, not a screen position, so its tooltip keeps reporting the same cell while you pan. The live heatmap learns its colour scale over its first minute and then holds it, so recorded history keeps its colours.

**Live data limits.** Binance and Bybit publish liquidations live only, so their record starts when the app first runs (Gate.io serves about a year and OKX 24 hours of history). Binance sends at most one liquidation per symbol per second. The order-book heatmap exists only for the time the app has been recording: about 50 minutes at one column per second, kept in memory and never written to disk. If Binance refuses your region (HTTP 451/403), the app switches to Bybit and says so.

**Not investment advice.** FlowMap Mobile does not recommend any security, is not a broker and cannot place trades. Data can be delayed, incomplete or unavailable. Each provider's terms of use apply to the data you view.

## Privacy

- No account, no analytics, no advertising identifiers, no crash reporting.
- Network requests go only to `fapi.binance.com`, `fstream.binance.com`, `api.bybit.com`, `stream.bybit.com`, `api.alternative.me`, `www.nasdaqtrader.com` (US stock symbol directory), `query1.finance.yahoo.com` (US stock candles and quotes), `api.nasdaq.com` (every listed stock's quote), `production.dataviz.cnn.io` (stock-market Fear & Greed), `www.okx.com` and `ws.okx.com` (liquidations), `api.gateio.ws` (liquidation history), `api.hyperliquid.xyz` and `stats-data.hyperliquid.xyz` (on-chain positions), the RSS hosts listed in [`News.kt`](app/src/main/java/com/nazmiefearmutcu/flowmap/mobile/data/news/News.kt) and, for stories without a picture, the story's own page (its share image only). Cleartext HTTP is disabled.
- Settings, watchlists, price alerts and drawings are stored in the app's private preferences. The US stock symbol directory is cached in the app's private files for 7 days.
- Price alerts are checked on the phone from the venues' public tickers: every 10 s while the app is open and about every 15 minutes in the background.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, and `POST_NOTIFICATIONS` (asked for when you create your first price alert).

## Build

Requirements: JDK 17 and an Android SDK with platform 36. The Gradle wrapper downloads Gradle 8.13.

```bash
./gradlew :app:testDebugUnitTest
```

```bash
./gradlew :app:assembleDebug
```

Release builds are minified with R8 (about 1.3 MB). To sign one for Google Play, set `FLOWMAP_STORE_FILE`, `FLOWMAP_STORE_PASSWORD`, `FLOWMAP_KEY_ALIAS` and `FLOWMAP_KEY_PASSWORD` (or a git-ignored `keystore.properties`), then build the bundle:

```bash
./gradlew :app:bundleRelease
```

Without signing variables, the release APK is signed with the debug key so that it can be side-loaded for testing.

Minimum Android version: 8.0 (API 26). Target: API 36.

### Project layout

```
app/src/main/java/com/nazmiefearmutcu/flowmap/mobile/
├── data/            venue REST clients, WebSocket streams, live session, liquidation hub, news, settings
├── data/pro/        candle feed with paging and live klines, 24 h ticker feed, chart preferences
├── data/alerts/     price alerts, their rules, notifications and the background check
├── engine/          liquidation model, order book, depth recorder, palettes, indicators (pure Kotlin, unit-tested)
├── engine/ta/       technical-analysis library behind the Pro chart's indicators (unit-tested)
└── ui/
    ├── chart/       viewport math (linear, log, inverted), multi-touch gestures, heatmap rasteriser, axes, tooltip, overlays
    ├── pro/         Pro chart engine: renderers, indicator definitions, drawings, toolbar and sheets
    ├── theme/       dark, light and OLED palettes, accents and up/down colour styles
    ├── brand/       16×16 pixel logo and 5×7 pixel font
    ├── components/  shared controls
    └── screens/     home (overview, liq map, liq data, longs/shorts, funding), markets, chart, news, me
scripts/brand/pixel_assets.py   generates launcher icons and the README artwork from the logo grid
```

## Brand

<p align="center">
  <img src="docs/media/brand-logo.png" width="70%" alt="FlowMap logo lockups">
</p>

The logo is a 16 × 16 pixel grid. Every pixel is a whole number, so it scales to 16, 32, 64, 128 and 256 px without blur. The same grid draws the launcher icon, the in-app logo and the wordmark.

<p align="center">
  <img src="docs/media/brand-icon-sizes.png" width="80%" alt="Icon at 256, 128, 64, 32 and 16 px">
</p>

<p align="center">
  <img src="docs/media/brand-marks.png" width="80%" alt="Three marks: heat line, depth ladder, heat bubble">
</p>

To regenerate the icons and artwork:

```bash
python scripts/brand/pixel_assets.py --pdf "Pixel Bookmap Logo.pdf"
```

## Licence

[Apache License 2.0](LICENSE). Copyright 2026 Nazmi Efe Armutcu.
