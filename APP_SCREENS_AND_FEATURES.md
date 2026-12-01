# BTCUSDT Backtest Lab — Complete Screens, Buttons, Features & Data Map

## Global Navigation Chrome & Widget
- **Side Drawer & Bottom Navigation (`MainActivity.kt`, `NavigationChrome.kt`)**:
  - **11 Workspaces**: `Market`, `Strategy Tester`, `MT5 Live`, `No-Wick Matrix`, `Optimizer`, `Research Lab`, `Journal`, `Tokyo Alerts`, `Vela`, `Strategy Audit`, `Pine Code Viewer`.
  - **Global Controls**: Theme switcher, Timezone toggle (`IST` / `UTC`), and live MT5 connection status badge (`TRADING ON` / `READ-ONLY`).
- **Home Screen Widget (`BtcLabWidgetProvider`)**:
  - **Data Shown**: Live BTC/USDT price, 24h change %, active strategy Net P&L, Win Rate, and 12:30 IST Tokyo–London B/C status.

---

## 1. Market (`MarketChartScreen.kt`)
Interactive TradingView-style candlestick chart with live/replay trading overlays.

- **Top Header**:
  - **Buttons**: `Menu` (open drawer), `Symbol` selector (`BTC/USDT`, `XAU/USD`, etc.), `Timeframe` selector (`1m`, `2m`, `3m`, `5m`, `10m`, `15m`, `30m`, `45m`, `1h`, `2h`, `4h`, `1D`, `1W`), `Sync` (refresh live data), `Fullscreen`.
- **Chart Scripts Legend (Top-Left)**:
  - **Buttons**: Expand/collapse legend, `Eye` (toggle visibility), `Settings` (edit Pine inputs), `Remove`, `Attach Script` dropdown (shows `5Y+Live` Net P&L, closed trades, win rate, and last sync time for each saved script).
- **Left Drawing & Chart Tools Popout**:
  - **Buttons**: `Cursor / Crosshair`, `Trendline`, `Horizontal Line`, `Fibonacci Retracement`, `Long / Short Position Tool`, `Brush / Text`, `Magnet (Snap to OHLC)`, `Clear Drawings`, `Replay Mode`, `Paper Order Board`, `Indicators` (`EMA 50/100/300`, `ATR`, `Session Boxes`, `Fibonacci Levels`, `Planned Orders`).
- **Bottom Quick Controls**:
  - **Buttons**: `+` (Zoom In), `-` (Zoom Out), `Reset View` (jumps to latest candles at 60-bar zoom), `A` (Auto-Scale Y toggle), `LATEST`, `Fit Session`.
- **Live MT5 Trade Controls**:
  - **Drag-to-Adjust**: Drag live MT5 Position SL/TP or Pending Order Entry/SL/TP lines directly on the chart.
  - **Tap-to-Edit Dialogs**: Update Entry/SL/TP, `Close Position Now`, `Cancel Pending Order`.
- **Data Shown**:
  - Merged 5Y archive + live Binance/Dukascopy candles, Tokyo/London session boxes, Gap zones, Fibonacci levels, planned limits, trade entry/exit markers, MFE/MAE callouts, live MT5 positions/orders, and focused trade banner.

---

## 2. Strategy Tester (`StrategyTesterScreen.kt`)
Backtest and continuously appended live analytics for the active strategy or combined visible strategies.

- **Header & Controls**:
  - **Buttons**: `Script Selector` (`Selected Partial`, `P05 Four-Zone`, `Original Fib`, `Baseline`, saved custom/matrix scripts), `Zone Toggles` (`A`, `B`, `C`, `D`), `Sync / Re-run`.
- **7 Tabs**:
  1. **Overview**: Net P&L (`Reported` & `Broker Cash`), Total Closed/Open Trades, Win Rate, Profit Factor, Max Drawdown, Expectancy, Streaks, Equity & Drawdown Curves.
  2. **Performance**: Gross Profit/Loss, Avg Win/Loss, Payoff Ratio, Avg R, MFE/MAE & Capture %, Duration stats, Long vs Short breakdown.
  3. **Zones**: Per-zone (`A`, `B`, `C`, `D`) leaderboard ranked by Net P&L, WR, PF, R, Drawdown.
  4. **Hour Buckets**: Performance grouped by IST/UTC entry hour buckets.
  5. **Calendar**: Monthly & daily P&L calendar grid with trade counts.
  6. **Trades**: Filterable trade ledger (`All / A / B / C / D`, `All / Wins / Losses / BE-Time`) with `Jump to Chart` action on every trade.
  7. **Pine Editor**: Edit Pine parameters/inputs, `Run / Apply to Chart`, `Save Custom Script`.
- **Data Shown**:
  - Reconciled 5Y historical trades plus continuously appended live trades.

---

## 3. MT5 Live (`Mt5LiveScreen.kt`)
Live MetaTrader 5 bridge, Mac Auto-Trader daemon controller, and Phone Mac-Offline Watchdog.

- **1. Connection & Terminal Card**:
  - **Controls**: `Use Mac Local Bridge` switch, `Bridge URL` input, `Broker Symbol` input (`BTCUSD`), `Allow Direct Trading` switch (gates new manual orders; edit/close on existing trades is always enabled), `Save & Sync`, `Test Connection`.
- **1b. Auto-Trader (Mac Daemon) Card**:
  - **Controls**: `ARMED / PAUSED` switch, `DRY RUN / LIVE` switch, `Risk $` input, `Run Cycle & Sync Now` button.
  - **Automation Runners List**: Per-runner `Enable` checkbox (`NW5320`, `P05 Four-Zone`, etc.), `DRY / LIVE` toggle pill, schedule label, and `5Y+Live` Net P&L • Trades • WR • Sync Time.
  - **Data Shown**: Active session plans (Zone, Side, Lots, Entry, SL, TP, ARMED status) and Recent Auto Events feed.
- **1c. Mac-Offline Watchdog Card**:
  - **Controls**: `Enable` switch, `Watch Times (IST, HH:MM)` input + `Save` (supports comma-separated Mon–Fri times, e.g. `12:31, 14:00`), `Check Mac Now`, `Copy B/C Ticket`, `Enable Unrestricted Background Alerts` (shown if battery optimization is active).
  - **Data Shown**: Last Mac online/offline status, timestamp, and active 10:30–12:30 IST Gap / NW5320 fallback alerts.
- **2. Account KPIs & Tabs (`POSITIONS` | `ORDERS` | `HISTORY`)**:
  - **KPIs**: Balance, Equity, Floating P&L, Margin, Free Margin, Leverage.
  - **Positions**: `Modify SL/TP`, `Close` (always enabled).
  - **Pending Orders**: `Edit Order`, `Cancel` (always enabled).
  - **History**: 30-day MT5 deal history + realized net P&L.
- **3. Manual Order Ticket**:
  - **Controls**: Order type (`BUY`, `SELL`, `BUY_LIMIT`, `SELL_LIMIT`, `BUY_STOP`, `SELL_STOP`), Symbol, Volume (lots), Entry, SL, TP, Comment, `Place Order`.

---

## 4. No-Wick Matrix (`MatrixScreen.kt`)
Multi-parameter sweep, forward-testing, and preset builder for 3m/5m/15m No-Wick strategies (`NW5320`, etc.).

- **Controls**:
  - Configure candle step (`3m`, `5m`, `15m`), EMA lengths, ATR SL/TP multipliers, BE R, daily max trades, session hours/days, `Run Matrix Sweep` / `Cancel Sweep`.
- **Views & Actions**:
  - **Ranked Candidates Table**: Filter by mode (`All`, `Single`, `Independent`), sort by `WR`, `PF`, `R/R`, `DD`, `Rec`, `Cons`.
  - **Preset Actions**: `Apply to Chart`, `Save Custom Script`, `Toggle Forward Test`, `Combined Portfolio Builder`.
  - **Forward Test Panel**: Custom start date, single vs independent mode, calendar stats.
- **Data Shown**:
  - Staged 5Y + live sub-hourly sweep metrics, parameter stability rows, and equity curves.

---

## 5. Optimizer (`OptimizerScreen.kt`)
Viewer for the pre-computed 2,025-preset Four-Zone screening matrix.

- **Buttons**: Select ranked preset (`Rank #1..#N`), `Open Preset in Pine Editor`.
- **Data Shown**: Entry/SL/TP/BE ratios for Zones `A–D`, buffer, screening Net P&L, PF, WR, and Max DD.

---

## 6. Research Lab (`ResearchScreen.kt`)
Interactive counterfactual variant tester & 2D parameter stability heatmap.

- **Buttons & Controls**: Buffer points, overnight carry exit policy, per-zone BE R, Partial TP (% at 1R), Wide-Gap filter, `Run Variant` / `Cancel`, `Heatmap`, `Open Variant on Market`.
- **Data Shown**: Counterfactual baselines using unified accounting, net P&L, PF, DD, and 2D stability heatmap grid.

---

## 7. Journal (`JournalScreen.kt`)
Trade review & note-taking workspace.

- **4 Tabs**: `Dashboard`, `Breakdown`, `Trades`, `Notes`.
- **Buttons & Filters**: Zone filter (`All`, `ZA–ZD`), Side filter (`Both`, `Buy`, `Sell`), Day-of-week filter (`Mon–Sun`), Note tag chips (`Execution`, `Gap Review`, `Zone B/C`, `BE Rule`), `Add / Edit / Delete Note`.
- **Data Shown**: Win/loss distribution, day-of-week P&L, filtered trade list, and persisted journal notes.

---

## 8. Tokyo Alerts (`TokyoAlertsScreen.kt`)
Configures and tests the 10:30–12:30 IST Gap Zone B & C alert profile.

- **Buttons & Controls**: `Enable 12:30 IST B/C Alerts` switch, `Friday Midnight IST Flat` switch, broker symbol & risk inputs, `Import Pine Inputs`, `Save Alert Profile`, `Check 12:30 IST Formation (480 M1)`, `Copy Ticket`.
- **Data Shown**: Tokyo High/Low/Range, Gap status, qualified Zone `B` & `C` Entry/SL/TP/Lots, and monitor status.

---

## 9. Vela (`VelaScreen.kt`)
Multi-market watchlist & drawing manager.

- **Buttons**: Switch active symbol (`BTC/USDT`, `XAU/USD`, etc.), `Chart` (jump to Market), `Clear All` drawings.
- **Data Shown**: Live prices, 24h changes, and saved chart drawings per symbol.

---

## 10. Strategy Audit (`AuditAndStopStudyScreens.kt`)
Provenance & reconciliation verification view.

- **Data Shown**: SHA-256 script hashes, PineTS vs ledger reconciliation totals, 1m/1s coverage counts, and audited candle corrections.

---

## 11. Pine Code Viewer (`PineViewerScreen.kt`)
Read-only viewer & exporter for bundled `.pine` strategy files.

- **Buttons**: Select Pine asset file, `Copy / Export Pine Code`.
- **Data Shown**: Full Pine Script source code (`Tokyo-London-Four-Zone-Partial.pine`, `Tokyo-London-Four-Zone.pine`, etc.).
