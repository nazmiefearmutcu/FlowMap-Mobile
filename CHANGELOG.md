# Changelog

## 1.3.0 — 2026-12-19

### Assistant
The FlowMap logo at the top left of Home is now the assistant button. Write or speak in Turkish or English.
- **Price alerts that notify or ring**: "BTC 60 binin altına düşerse haber ver", "NVDA %5 yükselirse alarm çal", "tell me when ETH hits 2,000", a 24-hour change ("BTC günlük %10 düşerse"), a move both ways ("BTC %2 oynarsa"), or two alerts in one sentence. "Haber ver / bildir" sends a notification; "alarm / çalsın / uyandır" rings until you stop it.
- **Clock alarms and reminders**: "yarın 7 buçukta uyandır", "10 dakika sonra alarm kur", "hafta içi her sabah 6:45'te alarm kur", "remind me in 20 minutes to check ETH".
- **Scheduled market briefs**: "her sabah 9'da piyasa özeti gönder" sends the prices of your favourites (or the coins you name) as a notification.
- **Market questions**: prices, RSI, MACD, EMA, Bollinger and ATR for an interval, funding, open interest, long/short ratio and liquidations, top gainers and losers, news, Fear & Greed. Every figure comes from the same live sources as the app.
- **The app and the phone**: opens a chart with an interval and indicators ("BTC 15 dakikalık grafiği aç, RSI ekle"), edits favourites, switches theme and language, adds calendar events, prepares a call or a message (you tap *Call* or press send yourself), opens apps, turns the flashlight on or off, sets volumes and tells the battery level.
- Asks for what is missing ("Hangi fiyatta?", "Saat kaça?"), remembers the asset you were talking about ("peki RSI?"), lists and deletes alarms, and puts an *Undo* button under everything it creates.
- **Voice**: the microphone button uses the phone's speech recogniser; answers to spoken questions can be read aloud.
- **Two brains, the same tools**: the built-in assistant runs on the phone with no key and no server; it understands commands but does not chat freely. With your own Claude API key (*Assistant settings*; Claude Opus 5.5, Sonnet 5.5 or Haiku 5.5) it also holds a free conversation and combines several steps. The key is encrypted with the Android Keystore and left out of backups; if Claude cannot be reached, the built-in assistant takes over so an alarm never depends on a server.
- **Permissions page** (shield icon) lists what the assistant can use, why, and what is still off, with *Allow everything*.

### Alerts that really arrive
- **Instant alerts** (on by default, *Profile › Charts*): while an alert is set, a small permanent notification keeps a watch running with the app closed, checking every 5 s near the level up to every 60 s far from it. It also tests the 1-minute highs and lows since the last check, so a level touched for a moment between two checks still fires. The 15-minute background check stays as a safety net, and the watch comes back after a restart.
- **Ring like an alarm**: an alert or alarm can ring on the alarm channel until you stop it, open over the lock screen and snooze for 10 minutes.
- Alarms and reminders use Android's alarm clock, so they go off at the exact minute, and are rescheduled after a restart, an update or a time-zone change.

### World stock markets and personal Home
- **15 stock markets**: United States, Borsa İstanbul, Germany, United Kingdom, France, Japan, India, Canada, Italy, Spain, Netherlands, Switzerland, Australia, Brazil and Hong Kong. Listings come from TradingView's public screener, charts and quotes from Yahoo Finance, prices in each market's own currency, with each market's main indices.
- **Interests** on first start (markets, topics, crypto focus), editable in *Profile*. Your markets appear as tabs on Home.
- **For you** and **Recently viewed** on the overview, picked from your interests, favourites and the assets you opened. The last 100 opens are kept only on the phone; history can be turned off or cleared.

### Charts
- Older candles are paged by end time, so scrolling back no longer leaves gaps around weekends, listings or rate limits; a failed page shows *Retry* instead of stopping. Daily and longer charts can show the whole history at once, with yearly ticks on the time axis.
- The 1-second chart can compare symbols.
- Heatmap settings (overlays, style, colour ramp, liquidity threshold slider) are in one sheet; candle colours moved to the Pro chart's settings.
- Market data is parsed off the main thread, so loading a long history no longer freezes the screen.

## 1.2.0 — 2026-12-06

### Real data only
Nothing in the app is modelled or estimated any more.
- **Liquidation heatmap** now shows liquidations the venues reported:
  - Gate.io's public liquidation history, about a year back, every order with size, price and time, no key needed.
  - OKX's public 24-hour history, plus every liquidation the phone records live from Binance, Bybit and OKX.
  - A background job downloads OKX's history every 6 hours and backfills Gate.io's year, so the record keeps growing while the app is closed.
  - Each liquidation is a bubble on the candles (area ∝ value, red for longs, green for shorts) over the heatmap cells; the tooltip separates longs and shorts. Windows run from 6 hours to 3 months.
  - *Pair* shows one venue (Binance, Bybit, OKX or Gate) and *Symbol* every venue combined, so the switch now changes the picture.
- **Liquidation map** shows real open positions on Hyperliquid at the exact liquidation prices the exchange computes (public on chain):
  - Positions come from the ~700 most active accounts.
  - Bars are stacked by each position's own leverage.
  - The screen says how much of the open interest the scanned accounts cover.
- **Liq Data** shows recorded liquidations per minute (last hour), per hour (last 24 h) or per day (last 30 days), including every Gate.io contract, with totals, a per-coin ranking and tap-to-read bars. It no longer stops at 60 minutes.
- **Order-book heatmap history** before the live recording is the value actually traded at each price (the venue's own trades), instead of a profile spread over candles.
- The model selector and every "estimate" badge are gone.

### Added
- **Market selector on Home** (top right): Crypto, Nasdaq, NYSE or NYSE American.
  - For US exchanges the overview shows CNN's stock-market Fear & Greed Index, breadth of every listed stock, the exchange's indices, favourites and the top gainers, losers and most traded stocks (Nasdaq.com).
  - Funding lists the venues' stock perpetuals.
  - The crypto venue moved to *Profile › Data*.
- **Live Home**: perpetual prices and 24 h changes update every second from Binance's all-market stream (Bybit every 3 s) and flash green or red on each change. US stocks refresh every 15–30 s.
- **Customisable overview**: show, hide and reorder Fear & Greed and breadth, indices or majors, favourites, liquidations, gainers, losers and most traded. Favourites (perpetuals and stocks) appear on the overview.
- **Markets**:
  - A *Filter* button picks the market (crypto perpetuals, or every stock of Nasdaq, NYSE or NYSE American, 4 000+ on Nasdaq alone), one of your lists, and stock sectors.
  - A *Sort* button orders by volume, change, price, funding, market cap or name, high to low or low to high.
  - *Customize* switches the heat tiles and picks the second column.
- **Search**: a company name lists the stock first and its perpetual right under it ("Nvidia" → NVDA, then NVDAUSDT).
- **1-second chart** for perpetuals, built on the phone from the venue's trades (no venue serves 1 s futures candles).
- **Extended hours on stock charts**: *Chart settings › Trading session* shows or hides pre-market and after hours. *Session bands* (switchable) shade the extended hours and draw a line at each session edge.
- **Chart colours** in *Chart settings*: rising, falling, background, grid, line and crosshair, each with a colour picker (presets, hue, saturation, brightness, hex) and a theme-default reset.
- **Your own colours** in *Profile*:
  - A custom accent colour.
  - Rising and falling colours picked from the swatches.
  - A fourth candle style (*Monochrome*).
  - A candle preview.
  - The accent now colours the bottom bar, tabs and segmented controls, so a change is visible everywhere.
- **News**:
  - Pictures from the feeds, or the article's own share image.
  - Each story opens in the app with its full text when the feed carries it, plus every other publisher's report.
  - A sort button: most important first, newest, oldest, most sources, most positive, most negative.
  - A filter button: categories and tone.
  - New sources: CryptoSlate, Bitcoin Magazine, Investing.com (stocks and crypto), Benzinga and CNBC Technology.
  - Tone uses finance phrase rules with negation ("rate cut", "misses estimates", "fails to rally"), so positive and negative stories separate correctly.
- **Choices are kept**: the open tab, the Home sub-tab, the Liq Map tab, scope, venue and range, Markets filter, sort and columns, and News sort and filter all survive tab switches and restarts.
- The Liq Map chart is resized with the grip above it (up to almost the whole screen) and no longer sits fixed at the bottom.

### Changed
- **Two-finger zoom locks to an axis.**
  - Fingers placed one above the other zoom price only; side by side, time only.
  - Otherwise the dominant spread decides, and only a clearly diagonal pinch zooms both.
  - A two-finger drag never zooms.
- The grid on the Pro chart is about twice as visible, and its colour can be set.
- Heatmaps are always drawn smooth: the *Pixel* style was removed. The colour ramp in *Profile* is shown as gradient previews with real names (Viridis, FlowMap, Inferno, Ice).
- *Traditional* candle colours are now clearly different from *Fresh*.
- The *Gestures* section was removed from *Profile*.

## 1.1.0 — 2026-11-29

### Added
- **Resizable chart windows everywhere.** Drag the grip between a chart and the panel under it, or between indicator panes, to resize them. Double-tap a grip to collapse or restore. Every chart remembers its own size (Chart tab views, CVD pane, Liq Data minutes, Longs/Shorts ratio, Funding bars and open interest). *Me › Charts › Reset chart window sizes* restores the defaults.
- **Four chart views** on the Chart tab: *Simple*, *Pro*, *Heatmap* (the existing order-book heatmap) and *Depth*. The tab opens on the view chosen in *Me*.
- **Pro chart**, a new technical-chart engine:
  - 11 chart types: candles, hollow candles, Heikin Ashi, OHLC bars, line, line with markers, step line, area, baseline, columns and high-low.
  - 15 intervals from 1m to 1M (8h and 3d are folded from shorter candles on Bybit). Favourite intervals sit on the toolbar; *More* lists all of them and edits the toolbar.
  - Unlimited history: scrolling back loads older candles page by page. The newest candle streams live from the venue.
  - 11 overlay indicators (MA, EMA, WMA, Bollinger, VWAP, Parabolic SAR, Supertrend, Ichimoku, Keltner, Donchian, Envelope) and 16 pane indicators (Volume, MACD, RSI, KDJ, Stochastic RSI, Williams %R, OBV, CCI, ATR, DMI/ADX, ROC, Momentum, TRIX, MFI, taker volume delta, CVD, open interest). Every parameter can be edited; legends show each line's value.
  - 13 drawing tools (trend line, ray, extended line, arrow, horizontal line and ray, vertical line, parallel channel, rectangle, Fibonacci retracement, price range, date and price range, text note). Drawings are anchored to time and price, saved per symbol, and can be selected, moved, recoloured, restyled, locked, duplicated or deleted. Magnet snaps to open, high, low or close.
  - A crosshair across every pane with an OHLC data bar (change, amplitude, volume), a last-price tag with a countdown to the candle's close, high and low markers, optional bid/ask, mark-price and alert lines, and a symbol watermark.
  - Price scales: linear, logarithmic, percent and indexed to 100, plus an inverted scale. Grid lines, time zone (phone time, UTC or fixed offsets) and every overlay can be switched on or off.
  - Compare up to three other symbols on the same chart, rebased to the first visible close.
  - Share a picture of the chart.
- **Simple chart**: one calm line for 1D, 1W, 1M, 3M, 1Y or all time, the change over the period, a dashed opening line, and a finger that scrubs through the period with haptic ticks. Key numbers (period and 24 h high/low, volume, open interest, funding, mark price) are listed in plain words.
- **Depth chart**: cumulative bids and asks within ±0.25 % to ±10 % of the mid price, in coins or USDT, with touch inspection.
- **Order book panel**: price grouping, both/bids/asks views, coin or USDT amounts, cumulative depth shading, a buy/sell ratio bar, and the average price and sums down to a tapped level. Rows fill whatever height the panel is given.
- **Trades panel** with minimum-size filters and the buy share of listed trades; **Info panel** with mark and index price, basis, 24 h statistics, funding rate with a countdown and annualised rate, and open interest.
- **Header** with 24 h change, mark price, 24 h high/low/volume and funding, a watchlist star and the alert list.
- **Landscape and full screen**: turning the phone sideways on the Chart tab, or tapping ⛶, shows the chart alone with the system bars hidden.
- **Price alerts**: price rises to / falls to and 24 h change alerts, one-off or repeating, with an optional note. They are checked every 10 s while the app is open and about every 15 minutes in the background, and arrive as notifications. Alerts can be set from the bell, from the chart crosshair (*+ Alert*) or from the Simple view, and are drawn on the Pro chart.
- **Watchlists**: *Favourites* plus as many named lists as you like. The star adds a symbol to Favourites, or asks which lists to use when you have more than one. Markets shows a chip per list with its own order (*My order* sort); lists can be renamed, reordered and deleted, and hold US stocks as well as perpetuals. The old starred watchlist becomes Favourites.
- **Turkish**: the whole interface is available in Turkish. *Me › Language* offers System, English or Türkçe; System follows the phone. Dates use Turkish month and day names; numbers keep the 1,234.56 format in both languages.
- **Themes**: dark, light, OLED black or follow the system; four accent colours; green-up or red-up colours; *Fresh*, *Traditional* or *Colour-blind safe* (blue/orange) candle colours. Heatmaps keep their dark colour ramps in the light theme.
- **US stocks**: the search on Home and on the Chart tab also finds US-listed stocks and ETFs (Nasdaq, NYSE, NYSE American, NYSE Arca, Cboe BZX, IEX) by ticker or company name, from Nasdaq Trader's official symbol directory (kept on the phone for 7 days). Searching a company ticker such as `SNDK` now lists the Nasdaq stock first; its perpetual (SNDKUSDT) follows, marked *Stock perp*. Coin tickers such as `SOL` or `BTC` keep the perpetual first, using Binance's own classification of each contract.
  - A stock opens on the Chart tab with its own header (company, exchange, price and change from the previous close, open/closed status, day range, volume) and the Simple and Pro views. Candles and quotes come from Yahoo Finance's public chart data, refreshed every 5 s from the pre-market to the end of after hours.
  - The Pro chart cuts nights, weekends, exchange holidays and the afternoon of early-close days out of the time axis (NYSE holiday and early-close rules, 1990–2100, including one-off closures such as 2012's Hurricane Sandy), so sessions sit side by side. Yahoo's zero-volume closing point is not shown as an extra bar. It offers 1m to 1M intervals; 4h, 3d and similar fall back to the nearest one. Drawings, indicators and price alerts work as for perpetuals.
  - The Simple view's 1D period shows the last session and measures it from the previous close.
  - **Extended hours**: pre-market (04:00–09:30) and after hours (16:00–19:00, or 17:00 after an early close, New York time) are shown on stock charts, on by default and switchable in *Chart settings*. Extended-hours bars sit on a shaded band; the header and the Info panel show the pre-market or after-hours price and its move from the close; price alerts follow extended-hours trades. Drawings are stored by clock time, so they stay in place when extended hours are switched on or off. Yahoo publishes no volume for extended hours.

### Changed
- Permissions: `POST_NOTIFICATIONS` is requested when you create your first price alert. Nothing else changed: alerts are checked on the phone from public tickers.

## 1.0.2 — 2026-11-15

### Added
- **Candle timeframe on the Chart:** choose 1m, 5m, 15m, 1h, 4h or 1d. The history heatmap is rebuilt from the chosen timeframe, and the newest candle is updated live from the 1-minute stream.
- **Visible live movement:** the Chart updates four times a second while trades flow. The price line continues through the live recording to a dot at the latest trade. A price tag on the price axis and the header price flash green or red with every tick.
- **Live Liq Heatmap:** the forming candle and a price tag stream live between the 2-minute estimate refreshes. The range menu now names its candle size (for example "3 mo · 2h").

### Fixed
- **Search Assets:** picking a coin from the top search now opens its chart. Before, it only changed the selected symbol in the background, so on most Home tabs nothing seemed to happen.
- **Chart history:** the reconstructed history no longer keeps a fading "volume memory". On quieter markets such as stock perpetuals (for example SNDKUSDT), bands from hours off-screen looked like random heat and like liquidity walls that were never observed. Each minute now shows only what it traded, the same method as FlowMap desktop.

## 1.0.1 — 2026-11-15

### Fixed
- **Navigation never changes a value.** You reported Liq Map numbers changing while dragging; this release removes that whole class of problem:
  - Liq Map buckets are fixed groups of price rows, and their scales come from a fixed band around the current price.
  - Heatmap cells are combined into fixed blocks that depend only on the zoom level.
  - The inspection crosshair is pinned to a time and price, so its tooltip keeps reporting the same cell while you pan.
  - Price auto-fit no longer runs during a pan. It applies on first view, on double-tap, and to new live data at the live edge.
  - A two-finger drag only pans until the fingers clearly spread or pinch.
- **Live order book recording is lossless.** Every column keeps its own price window, so a large move never drops or shifts recorded liquidity. The colour scale is learnt in the first minute and then held.
- **Liq Map:** cumulative curves split the bucket that holds the current price row by row. The top bucket shows only prices that exist. Bars beyond the scale carry a marker. The open-interest badge shows when open-interest coverage starts.
- **All heatmaps:** colours no longer flicker while panning. Cells are combined into fixed, data-anchored blocks, cached and redrawn only when the data, zoom level, palette or threshold changes. Thin bands are no longer skipped when zoomed out.
- **Live heatmap:** the colour scale and trade-bubble size are learnt once and then held, so recorded history keeps its colours and bubble sizes. The CVD panel now shares the chart's time axis, and its range covers the whole recording.
- **Symbol view of the liquidation heatmap:** no false band when one venue's open interest history starts later. Merged open interest now counts only times where every venue has data.
- **Liquidation heatmap:** a superseded load or build can no longer overwrite a newer one. A new symbol or range opens with a fresh view instead of the previous symbol's price range.
- **Double-tap reset and axis gestures** use the current chart instead of the first one shown. Turning haptics on or off takes effect immediately.
- **Recording gaps** (app in the background) stay empty on the heatmap, the BBO lines and the CVD panel instead of repeating the last order book. Candles missed while paused, or while a stream was down, are back-filled when it returns. A trade-stream outage shows a notice.
- **Sideways swipes and pinches** no longer switch off price auto-fit or LIVE follow because of a few pixels of drift.
- **Binance streams:** a server close frame is answered, and a silence watchdog reconnects any socket that stops delivering data instead of showing it as live.
- **Order book:** connection state can no longer be overwritten by a concurrent update. Snapshot back-off resets after a successful sync. Crossed-book repair removes the stale side instead of valid asks.
- **Liquidations:** the 60-minute chart keeps every minute, however heavy the cascade.
- **Longs/Shorts** falls back to Bybit when Binance refuses the region.
- **News:** nested media titles no longer leak into headlines, HTML entities no longer cut a feed short, and opening a story without a browser shows a message instead of crashing.
- The grid now draws over the heatmap. The ticker cache locks per venue. The threshold slider saves only when you release it. The 2-minute Liq Map refresh pauses in the background. An invalid 8 h Bybit interval and dead code were removed.

### Changed
- **Chart** is now a heatmap chart. It opens on the last hour of history, reconstructed from 1-minute candles and marked as an estimate, followed by the live recording. A white price line replaces candles by default, and candles remain an option.
- Choosing another symbol pauses the current live recording and keeps it, for the two most recent markets, instead of discarding it.

## 1.0.0 — 2026-11-15

First release.
