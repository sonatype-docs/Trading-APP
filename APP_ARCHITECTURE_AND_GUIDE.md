# BTCUSDT / XAUUSD Backtest Lab — Complete App Map, Logic, Data & Automation Guide

> **Audience**: AI Coding Assistants / Engineers onboarding onto this repository.  
> **App Package**: `com.btcusdt.lab` (Application ID: `com.aistudio.btcusdtlab.kxmzqr`)  
> **GitHub Remote**: `https://github.com/sonatype-docs/Trading-APP.git` (`main`)

---

## 1. Tech Stack & Build Configuration
- **Platform**: Native Android (Kotlin, Jetpack Compose, Material 3)
- **SDK & Toolchain**: `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, `Java 17`, Gradle `9.8.1`
- **Architecture**: Single-Activity (`MainActivity.kt`) + unidirectional `StateFlow<LabUiState>` (`MainViewModel.kt`) + pure Kotlin simulation engines + `RepoDataLoader` for network/disk/asset I/O + `PineTsWebViewEngine` for arbitrary Pine Script v6 execution.
- **Bundled Assets (`app/build.gradle.kts` -> `copyRepoAssets`)**:
  - Copies `strategies/*.pine` into `assets/strategies/`
  - Copies precomputed 5-year reports and `hourly.json`, `coverage.json`, `candle_corrections.json`, `confluence_study.json`, `pretrade_comparison.json`, `no_wick_benchmark.json`, `market_coverage.json` into `assets/data/`.

---

## 2. App Map (11 Workspaces in `WorkspaceDestination`)
Defined in `app/src/main/java/com/btcusdt/lab/model/Models.kt` and routed in `app/src/main/java/com/btcusdt/lab/MainActivity.kt`:

| Destination | Screen File(s) | Purpose & Key Capabilities |
| :--- | :--- | :--- |
| `MARKET` | `MarketChartScreen.kt`, `VelaChartOverlay.kt`, `ChartToolsAndPanes.kt` | Hardware-accelerated Canvas chart (`BTCUSDT` via Binance, `XAUUSD` via Dukascopy), session boxes, Fibonacci/zone overlays, user drawings, persistent price alerts, Replay & Paper Trader, live MT5 order drag, and attached scripts. |
| `STRATEGY_TESTER` | `StrategyTesterScreen.kt` | Pine v6 editor, dynamic `PineInputParser` controls, preset/bundled/custom script selector, 5-year backtest runner, equity/drawdown curves, zone A–D toggles, trade ledger, and multi-strategy matrix comparison. |
| `MT5_LIVE` | `Mt5LiveScreen.kt` | MetaAPI Cloud MT5 bridge: live account balance/equity, open positions & pending orders, 1-tap Tokyo–London Zone B/C order staging, and auto-trading toggle. |
| `MATRIX` | `MatrixScreen.kt` | No-Wick Retest 5-year 1-minute matrix runner, period/forward breakdown, and edge scoring. |
| `OPTIMIZER` | `OptimizerScreen.kt` | Displays precomputed four-zone parameter screening results (train/validation split). |
| `RESEARCH` | `ResearchScreen.kt` | Confluence & pretrade replay comparison studies (`confluence_study.json`, `pretrade_comparison.json`). |
| `JOURNAL` | `JournalScreen.kt` | Trade journal, session/hourly/monthly/yearly breakdowns, and edge score metrics. |
| `TOKYO_ALERTS` | `TokyoAlertsScreen.kt` | Background Tokyo–London B/C zone monitor, weekend cleanup reminders, and live price-touch alert settings. |
| `VELA` | `VelaScreen.kt` | Multi-market overview / watchlist & quick symbol launcher. |
| `AUDIT` | `AuditAndStopStudyScreens.kt` | Data coverage audit, candle corrections (`candle_corrections.json`), and intrabar verification summary. |
| `PINE_VIEWER` | `PineViewerScreen.kt`, `PineCodeViewer.kt`, `PineSyntaxHighlighter.kt` | Read-only Pine Script code viewer with syntax highlighting and export/copy actions for all `.pine` files in `assets/strategies/`. |

---

## 3. Data Handling & Live Feeds

### 3.1 `RepoDataLoader.kt` (`app/src/main/java/com/btcusdt/lab/data/RepoDataLoader.kt`)
- **BTCUSDT Historical & Live**:
  - Bundled 5-year hourly archive (`assets/data/hourly.json`) and precomputed selected 5-year run (`assets/data/selected_run.json`).
  - Live REST klines via `https://data-api.binance.vision/api/v3/klines`:
    - `fetchBinanceKlines(interval, limit, startTimeMs, endTimeMs)`
    - `fetchBinanceKlinesDeep(...)` & `syncIntradaySeamless(...)` for contiguous intraday history
    - `loadBtcReplayWindow(targetStartMs, interval, pages)` for loading historical replay slices from any date.
- **XAUUSD Historical & Live (Dukascopy)**:
  - Decodes Dukascopy `.bi5` LZMA binary tick/minute feeds (`fetchSingleDukascopyDay`).
  - `fetchDukascopyRecentCandles(symbol, daysBack = 3)`: fetches recent days in parallel (`coroutineScope` + `async`) with local JSON cache fallback.
  - `loadXauReplayWindow(targetStartMs, windowDays = 10)`: slices the 5Y packed binary archive if cached on disk, otherwise fetches only the targeted 10-day window in parallel for fast replay startup.
  - `loadOrFetchXauUsd5YearArchive(yearsBack = 5)`: builds/loads `PackedMinuteArchive` (integer cents) for full 5-year 1-minute XAUUSD simulations.
- **Persistence (`SharedPreferences`)**:
  - `vela_drawings_<symbol>`: User chart drawings
  - `vela_price_alerts_<symbol>`: Persistent one-shot price alerts
  - `customPineScripts`: User-created Pine v6 scripts
  - `replay_target_hour_ist` / `replay_target_min_ist`: Locked daily IST candle time for Replay `Next Day` jumps
  - Theme mode, custom palette, timeframe, and indicator settings.

### 3.2 `BinanceWebSocketClient.kt` (`app/src/main/java/com/btcusdt/lab/data/BinanceWebSocketClient.kt`)
- Streams live `btcusdt@kline_*` ticks to `MainViewModel`.
- Updates `displayCandles` and evaluates `PriceTouchNotifier.checkCustomPriceAlerts` + `PriceTouchNotifier.checkPriceCrosses` on live ticks.
- **Replay Guard**: Live candle updates (`displayCandles`) and `syncDukascopyMarket` / `selectTimeframe` are blocked from overwriting `displayCandles` while `replayState.active == true`.

---

## 4. Core Strategy Engines & Trade Accounting

### 4.1 `TradeAccounting.kt` (`app/src/main/java/com/btcusdt/lab/data/TradeAccounting.kt`)
- Groups partial exit legs by `(id, entryMs)` into one `AccountedPosition`.
- **Zone Mapping**: `RawTradeLeg.zone` extracts `-A`, `-B`, `-C`, `-D` from trade IDs (default `"A"`). `computeStats` filters by `includedZones` (`A/B/C/D`).
- **Accounting Rules**:
  - Pure Breakeven (`BE`) legs report `$0.00` and are excluded from the win-rate denominator while preserving `brokerPnl`.
  - `Partial TP + BE` retains partial profit and counts as `1` winning position.
  - `Partial TP + SL` uses combined net sign to classify win vs. loss.
  - Timed exits (`12:30 IST`, `04:30 IST`) retain realized P&L and are excluded from win rate.

### 4.2 Simulation Engines (`app/src/main/java/com/btcusdt/lab/engine/`)
- **`StrategySimulator.kt`**: Native 4-Zone (`A/B/C/D`) Tokyo–London simulator + `buildLiveSessionOverlays` / `buildCurrentDaySessionArt`.
- **`Xau1400FibEngine.kt`**: 5-year 1-minute XAUUSD `14:00 IST` Fib (`-0.5/-1.5`, `+1.5/+2.5`, 1:1 R:R, dual-entry after SL).
- **`IstGoldFibSbmEngine.kt`**: 5-year 1-minute XAUUSD simulator for `strategies/IST-Gold-Fib-2PM-SBM.pine`:
  - Supports **2 PM IST** mode (14:00 IST candle, 3:1 R:R, up to 2 trades/day) and **SBM (5 PM & 7 PM)** mode (3-candle clubbed ranges `16:56–16:58` & `18:56–18:58`, pyramiding/takeover, `23:59 IST` cutoff).
  - Parses user-edited inputs (`strategyModeInput`, Fib ratios, `rewardRiskInput`, `fixedRiskUsdInput`, cutoff, etc.) via `PineInputParser.applyPineInputs`.
- **`NoWickMatrixEngine.kt`**: 1-minute No-Wick Retest matrix engine.
- **`PineTsWebViewEngine.kt` & `PineInputParser.kt`**: Runs arbitrary Pine v6 scripts inside an isolated WebView (`PineTS`) with optional 10s Bar Magnifier. *(5Y XAUUSD templates `XAU_1400_FIB` and `IST_GOLD_FIB_SBM` bypass PineTS VM in `MainViewModel.runStrategy()` so they always run on the full 5-year 1m archive.)*
- **`IndicatorEngine.kt` & `HourBucketsEngine.kt`**: EMA, SMA, Bollinger Bands, RSI, MACD, VWAP, ATR, and hourly performance bucketing.

---

## 5. Chart UI, Gold Fib Tool & Replay Paper Trader

### 5.1 Chart Layout & Toolbars (`MarketChartScreen.kt`, `VelaChartOverlay.kt`)
- **Top Header**: Symbol/price info + **Refresh** (`sync_live_button`) and **Fullscreen** (`expand_fullscreen_button`) only.
- **Left Popout Dock (`VelaDrawingToolbar`)**: Vertically scrollable tool window containing Cursor, Crosshair, Horizontal, Trendline, Fib, Long/Short Risk Box, Indicators, Replay, Custom Palette, Order Board, and Theme.
- **Bottom Timeline Strip (`VelaTimelineBar`)**: `1D 1W 1M 1Y 5Y` range shortcuts, **Session Calendar** (`DateRange`), **Price Alerts Bell** (`active_alerts_chip`), and 1-tap **`Replay`** pill (`timeline_replay_button`).

### 5.2 Custom 4-Level Gold Fib Tool (`VelaDrawingTool.FIBONACCI`)
- **Elevated Magnetic Cursor**: Dragging/swiping moves a crosshair `72dp` above your finger so your finger never obscures the candle wick.
  - **Point 1**: Snaps magnetically (`snapHighLow`) to the nearest candle **High** or **Low**; tap anywhere to lock Point 1.
  - **Point 2**: Moves **freely** across any candles left or right (not restricted to 1 candle); tap anywhere to lock Point 2 and complete.
- **Rendering**: Draws the dashed anchor line between Point 1 and Point 2 plus **only** the 4 red Fib levels (`2.5`, `1.5`, `-0.5`, `-1.5`) extending **20 candles right** with price labels.

### 5.3 Interactive Bar-by-Bar Replay & Paper Trader (`ReplayPaperEngine.kt`, `ChartToolsAndPanes.kt`)
- **Zero-Copy Slicing**: Uses `fullCandles.subList(0, cursorIndex + 1)` to avoid per-bar list allocations.
- **Start Replay Date + Custom Time (`StartReplaySheet`)**:
  - Uses native Android `DatePickerDialog` + `TimePickerDialog` (plus `HH`/`MM` steppers) to start from any historical date/time on BTCUSDT or XAUUSD.
  - Persists the chosen daily IST candle time (`targetHourIst:targetMinIst`) for `Next Day` jumps.
- **Draft -> Adjust -> Confirm Order Flow**:
  - `MARKET / LIMIT / STOP` dropdown + `1x–20x` speed dropdown + Risk (`$10–$100`) + R:R (`1R–3R`) + `Fib` + `Tap Place`.
  - Tapping **Buy** or **Sell** creates a `draftOrder` with Entry/SL/TP scaled to the recent 20-bar visible range so all lines spawn inside the current viewport.
  - Drag `DRAFT` Entry/SL/TP lines on chart -> tap **`✓ Confirm`** -> place additional orders before stepping candles.
  - `Cancel (N)` clears placed pending orders before hitting `Next Day`.
- **Live HUD & Ledger (`ReplayTopHudBar`, `ReplayLedgerSheet`)**:
  - Real-time `NET` P&L, `Equity`, `W/L%`, live `R` + `$` open position chip, and 1-tap `BE` / `50%` / `Close` / `Rev` pills.
  - `Next Day`: settles open position at market, clears leftover intraday pending orders, and swipes/centers the next day's locked IST candle on screen.
  - 200-step `stepBack()` undo stack, OCA group cancellation, order expiry, MFE/MAE tracking, and `ReplayLedgerSheet` with equity curve sparkline.
  - **Replay Mode Guards**: Disables the tap-to-open TF radial wheel during Replay; Reset (`RestartAlt`) re-centers on the active Replay cursor; exiting Replay clears all draft/pending/open Replay overlays and restores live candles.

---

## 6. Live MT5 Bridge, Automation & Sound Alerts

### 6.1 `MetaApiClient.kt` (`app/src/main/java/com/btcusdt/lab/data/MetaApiClient.kt`)
- Connects to MetaAPI Cloud MT5 REST endpoints for live account state, order placement, SL/TP/Entry chart-drag modifications (with confirmation dialog), and position closing.

### 6.2 `TokyoBackgroundScheduler.kt` & `TokyoPlanEngine.kt`
- `JobScheduler` + `AlarmManager` periodic background jobs:
  - `BackgroundTokyoAlertJob`: Fetches 1m klines, computes Tokyo–London B/C zones, saves snapshot, updates `BtcLabWidgetProvider`, and posts notifications.
  - `BackgroundCandleSyncJob`: Syncs 1m/1h candles and triggers `PriceTouchNotifier.checkPriceCrosses`.
  - `TokyoAlertAlarmReceiver`: Posts Friday midnight weekend cleanup reminders.

### 6.3 `PriceTouchNotifier.kt` (`app/src/main/java/com/btcusdt/lab/alerts/PriceTouchNotifier.kt`)
- Monitors custom one-shot `PriceAlert`s, user drawings (Horizontal, Trendline, Fib), and Tokyo–London Zone B/C entries.
- **Custom & System Alert Sounds**:
  - Default sound: bundled `app/src/main/res/raw/price_alert_bell.wav` (double-chime trading bell).
  - In-app **Active Price Alerts** sheet (`MarketChartScreen.kt`) lets the user switch between **Unique Bell**, any **System Notification Sound** (`RingtoneManager.ACTION_RINGTONE_PICKER`), or **Test** sound.
  - Dynamically creates sound-keyed `IMPORTANCE_HIGH` `NotificationChannel`s (`price-touch-bell-v1`, `price-touch-silent-v1`, `price-touch-snd-<hash>`) and deletes stale `price-touch-*` channels so sound changes take effect immediately on Android 8+.

---

## 7. Bundled Pine Scripts (`strategies/`)
- `Tokyo-London-Four-Zone-Partial.pine` (Active preset: A 50% @ 1R, B BE 1R, A/C/D BE 1.5R)
- `Tokyo-London-Four-Zone.pine` (P05 uniform 1.5R BE)
- `Tokyo-London-Four-Zone-Baseline.pine`
- `Tokyo-London-Four-Zone-Ready.pine`
- `Tokyo-London-Fibonacci.pine` (Original 3-zone)
- `XAUUSD-1400-IST-Fib.pine`
- `IST-Gold-Fib-2PM-SBM.pine` (2 PM IST & SBM 5/7 PM)
- `No-Wick-Retest-Backtest.pine`
- `No-Wick-Retest-Close-Legacy.pine`

---

## 8. Build, Unit Tests & Device Deployment
- **Unit Tests (`app/src/test/java/com/btcusdt/lab/`)**:
  - `LabEnginesTest.kt`
  - `Xau1400FibEngineTest.kt`
  - `IstGoldFibSbmEngineTest.kt`
  - `ReplayPaperEngineTest.kt`
- **Build & Test**:
  ```bash
  GRADLE_9=$(find ~/.gradle/wrapper/dists/gradle-9.8.1-bin -name "gradle" -type f | head -n 1)
  "$GRADLE_9" :app:assembleDebug :app:testDebugUnitTest :app:assembleRelease
  ```
- **Install & Launch on Connected Phone**:
  ```bash
  ~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-release.apk
  ~/Library/Android/sdk/platform-tools/adb shell am start -W -n com.aistudio.btcusdtlab.kxmzqr/com.btcusdt.lab.MainActivity
  ```
