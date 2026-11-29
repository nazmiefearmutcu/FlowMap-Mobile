# Changelog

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
