# BTC/USDT Backtest Lab for Mac and Codex

Standalone local copy of the hosted source and packaged market data. Requires Node.js 22 or newer and a current Safari, Chrome or Firefox browser. Normal startup has no npm dependencies.

## Start on your Mac

1. Extract the ZIP into a permanent folder such as ~/Projects/BTCUSDT-Codex.
2. Open that folder as a project in the Codex app.
3. In Terminal, from that folder, run npm start.
4. Open http://localhost:4173.

You can also open Start.command. If macOS restricts that launcher, run npm start in Terminal. Stop with Control-C. Use PORT=4174 npm start if the default port is occupied.

The root URL opens the saved five-year selected A-partial/B-BE Tokyo–London Pine run with session boxes, Fibonacci levels, all four planned entry/SL/TP zones and trade markers. Use the session-date selector and **Fit session** to inspect a complete setup at one-minute resolution. The previous candle high/low breakout overlay is disabled on the local Market page. The Runner is available at http://localhost:4173/backtest.html.

## Included files

The Market page starts at the latest completed BTC/USDT minute. While the local server is running it checks Binance Spot every minute, even when the browser is closed. After a restart it backfills from its last saved candle. The original archive stays intact. New OHLCV data is persisted in UTC day files in `local-data/btcusdt-1m/`. Missing minutes remain gaps. The top bar shows the latest candle time and update status. Use **Latest candle** to resume following the chart after browsing history. Pine can use the extended range with minute fills; existing saved reports retain their original results and verified intrabar coverage still applies.

Market navigation stays visible above the compact timeframe bar. The theme button switches light/dark. Chart settings contains category, zone A–D, and individual user-drawing visibility switches. Pine Editor opens script editing with **Edit script** in a modal; **Update script** applies the draft to the editor controls. Strategy execution still uses **Run strategy**. Timeframe selection persists across refresh. Drag up to 100 chart bars into future space; zoom limits keep at least 35 bars visible.

The active four-zone script automatically refreshes recent session geometry and fills using a five-day warm-up in the isolated PineTS minute engine. The chart status shows completion or a delayed update. The historical report retains its saved period and totals. Recent chart overlays use minute execution and do not add intrabar coverage. This automatic chart update supports the bundled four-zone script; arbitrary scripts require explicit execution.

## Backtest performance

The bundled four-zone strategy has an accelerated evaluator in `dist/four-zone-native.js`. It evaluates the strategy directly while continuing to use the original PineTS broker for orders, OCA, fills, fees, margin, and equity. A pinned fingerprint of the strategy body gates this path. Supported input defaults and numeric zone geometry can vary. Edited trading logic, custom session schedules, or precise Bar Magnifier execution use the regular Pine path. The standalone Pine audit remains a separate reference execution.

Drawing snapshots are captured at the existing geometry sampling boundaries instead of serializing every drawing on every minute. The accelerated evaluator keeps a bounded current-candle window while the broker retains its complete ledger and absolute market data. Chart geometry is indexed by time and order ID when displayed.

Completed browser results are cached in IndexedDB, with hashes covering the exact strategy source, runtime sources, candle values, observed-minute counts, and intrabar data/timestamps. Identical requests reuse a cached result. Candle corrections, new data, changed settings, and runtime changes produce a different key. Up to eight results are retained, and cache failures fall back to ordinary execution.

Verification covered the full 2,629,945-minute packaged range. Every field of all 2,862 trade records, net profit, and maximum drawdown matched the saved independent Pine audit exactly. The accelerated replay measured 54.35 seconds in Node. After chart indexing improvements, the fresh five-year browser execution measured 38.03 seconds and an identical cached rerun measured 0.74 seconds on this Mac. Reproduce baseline/accelerated comparisons with `node scripts/benchmark-pine.mjs 2026-10-01 2026-11-01 baseline` and the same command ending in `fast`. Timings vary with hardware and dataset size.

Trade-ledger **View** and session focus preserve the selected chart timeframe. The **Open trade exit** selector in Pine Editor chooses between the next 12:30 IST zone formation (default) and a 04:30 IST position close. Pending orders expire at 04:30 IST in either mode. Apply the selected mode with **Run strategy**; the report's expanded statistics identify the mode used in that completed run. Older saved four-zone scripts receive the optional exit input in the editor with the default carry-to-new-zones behavior.

- dist/ contains the chart, Runner, simulation engine, Pine editor/runtime, datasets, research tables and saved results.
- dist/history/ contains the packed five-year minute OHLC and volume data, plus the final partial-day tail.
- strategies/Tokyo-London-Fibonacci.pine is the preserved original Pine v6 strategy.
- strategies/Tokyo-London-Four-Zone.pine is the promoted P05 four-order strategy: A buy 0.3/0/1.9, B buy −2.2/−2.5/−0.5, C sell 2.1/2.6/−0.5 and D sell 2.8/3.4/0.3. It uses no entry/stop buffer and moves the stop to the actual fill after a later completed bar reaches 1.5R. strategies/Tokyo-London-Four-Zone-Baseline.pine preserves the earlier 20-point-buffer rules. Orders form at 12:30 IST, untriggered orders cancel at 04:30 IST, and a carried position closes at the next 12:30 IST formation.
- strategies/saved-run.json contains the previously verified October–November results and chart geometry.
- scripts/ contains the local server, matrix builder and data utilities.
- tests/ contains simulation, chart and Pine broker checks.
- AGENTS.md gives Codex the architecture, conventions and unfinished work.

The Strategy Performance section includes a cumulative P&L/drawdown chart, headline statistics, MFE/MAE and capture, payoff and expectancy, streaks, best/worst trades, zone/side/year breakdowns, and a filterable per-trade ledger. Every ledger row can focus its trade on the Market chart and all enriched fields can be exported to CSV. Ledger times can be switched between IST and UTC.

The four-zone tester also exposes **Move SL to breakeven**, **BE trigger · R**, and **Precise 10s fill replay** controls beside the template selector. P05 defaults breakeven on at 1.5R; precise replay remains off. The fast default executes from one-minute OHLC only; enable precise replay when you specifically need within-minute order-path resolution. A trigger is recognized only after a post-entry chart bar completes, avoiding false activation from prices printed before an intrabar fill. The replacement stop is the actual filled entry price and applies to subsequent execution; commissions can still make a price-breakeven exit slightly negative.

The **Optimizer** at http://localhost:4173/optimizer.html screens the approved entry, stop, target, buffer and breakeven ranges. It uses three years for training, one year for validation and keeps the final year sealed until ranking is frozen. Recommended presets include period and zone statistics, equity and drawdown comparisons, complete-matrix filters, CSV/JSON downloads and an action that opens the preset in the Pine editor. Nearly every optimizer section is collapsible.

## Commands

npm start — launch the local app.
npm test — run the existing Node tests.
npm run matrix — rebuild the reference-candle strategy matrix using settings in scripts/build-spread-matrix.mjs. This writes matrix.csv and initial-pair.json. It does not run the Pine strategy.
npm run matrix:four-zone — rebuild the staged four-zone optimizer. It writes dist/four-zone-matrix.json and dist/four-zone-matrix.csv.

Python data-fetching utilities require Python 3. Packaging utilities also use numpy and pandas. Raw source ZIP/CSV files are fetched separately by those utilities. The packaged candles needed to run the app are included.

## Data and current limitations

The minute archive spans 18 November 2021 through 18 November 2026 at 08:24 UTC, with 2,629,865 candles and one 80-minute gap. It is a historical snapshot.

Full-range intrabars now cover the full dataset in 1,827 checksummed daily chunks under `dist/history/intrabar/`. Real Binance one-second candles, aggregate trades, and raw trades were reconciled to minute OHLC in integer cents. Eleven source corrections are recorded in `dist/history/candle-corrections.json`, with original files retained under `.backups/`. The 80-minute gap is preserved; two early-close candles remain visible as partials and are excluded from Pine execution. The coverage and runtime OHLC guards remain active. See `reports/intrabar-validation-independent.json` and `reports/correction-validation.json`.

Reproduction: `npm run intrabar:fetch`, `npm run intrabar:repair`, and `npm run intrabar:report`. Run `python3 scripts/validate-intrabars.py` for the independent binary audit and `python3 scripts/verify-corrections.py` to verify corrections and backups. Fetch/repair scripts preserve correction and source metadata; do not replace the minute archive with a stale snapshot.

The unchanged original strategy is audited with `PINE_NATIVE=1 PINE_BOUNDED=1 npm run audit:pine`. The bounded mode is restricted by script SHA-256 to the audited original, preserves the full broker ledger and incremental indicators, and matches unbounded results exactly on the first and last month. It is a local audit path, not a claim of TradingView equivalence.

The independent PineTS 0.13.1 runtime has a broker adapter. Its results have no verified equivalence to TradingView. External request series, imports and tick replay are restricted.

The preserved five-year P05 one-minute Pine audit uses a constant 100 USDT initial risk per trade with no equity compounding. It has 2,861 closed trades, one open tail position and PineTS net P&L 36,682.69486277087 USDT. Closed-trade P&L is 36,683.11149257587 USDT; subtracting the independently calculated 0.416629804815 USDT entry commission on the open trade reconciles PineTS net within floating-point precision. Win rate is 15.414%, profit factor is 1.2119 and engine maximum drawdown is 4,457.15 USDT. Precise 10-second fill replay was disabled. This is PineTS-audited, not TradingView-verified. The report is `reports/native-bounded-four-zone-pine-2021-11-18-2026-11-18.json` and the packaged run is `dist/history/tokyo-four-zone-five-year.run`. The superseded compounding result is retained only in files containing `p05-compounding`; it is not the active run. The prior unprofitable rules remain in files containing `baseline`.

The optimizer is a fast independent one-minute simulator, not PineTS and not TradingView. Its current-rule replay matches the PineTS trade count exactly, but its net result differs by about 2% and three same-minute sequences differ over five years. Treat optimizer output as comparative screening. Load a finalist into the Pine editor and run PineTS before adopting it. Ranking never uses the holdout period, and a profitable holdout is not proof of future performance.

The preserved original strategy audit remains available separately in `reports/native-bounded-pine-2021-11-18-2026-11-18.json` and `dist/history/tokyo-five-year.run`. It has 772 closed trades and net P&L 9,925.49 USDT; it is not the default four-zone result.

Browser-local settings and edits from the hosted site do not migrate automatically. Paste later versions into the Pine editor or update the file in strategies/.

## Source and licensing

Exported from hosted source commit 1ae7ab2aa662621d72353a843231df461655e35c. This copy adds local startup and handover files and disables the Market breakout overlay.

PineTS license and upstream source map are in dist/vendor/pinets/. The Pine script retains its Mozilla Public License notice. Preserve these notices in distributions.

The project runs locally without a hosting account or credentials.

## Strategy research

Open /strategy-lab.html from Research in the navigation. Each zone has editable entry/SL/TP Fibonacci levels, enabled state, entry expiry (1–960 minutes after formation), BE threshold (0 disables it), formation gap closing-location limits (0–1), partial exit size (0–less than 100%) and partial target R. Global controls select date range, price buffer, and open-position carry to 12:30 IST, close at 04:30 IST, or conditional carry above an editable R threshold. Initial risk stays fixed at 100 USDT.

Research runs in a cancellable worker using the independent one-minute optimizer broker. It shows selected/P05/BE-off comparisons, a cumulative P&L curve, every UTC exit month including empty months, overall and monthly win/loss streaks, zone entry funnels, matched BE counterfactuals, sortable trade details and an editable two-parameter stability heatmap. BE comparisons match zone, session and entry minute and flag changed entries. Export the complete research result to JSON. Settings persist locally.

The packaged minute snapshot supplies research data. Sessions with missing/partial candles anywhere through the following formation are excluded. Selected chart dates use the inclusive UI end date. Partial exits activate after the entry candle, preserve the original total quantity, charge fees on each exited portion, and leave the remainder at its original target with the selected BE management. A zero-net trade resets both streaks. Monthly buckets use exit time in UTC, with a new streak count within each month.

Open variant on Market loads the generated editable Pine source into the main editor. Run it there to calculate PineTS results and chart overlays. Download Pine variant retains the bundled source's MPL notice. These extended scripts use regular PineTS execution, so their speed differs from the accelerated bundled strategy. Research screening and generated Pine results require reconciliation before adopting a variant, particularly with partial fills and same-minute order sequences.

The main strategy report also includes a collapsible monthly table and overall streaks derived directly from its completed ledger, respecting zone inclusion filters.

## Selected partial-profit preset and BE reporting

The selected template is Tokyo-London-Four-Zone-Partial.pine. A exits a lot-rounded 50% at 1R and keeps the exact remainder at its original target. B moves its stop to entry at 1R; A/C/D retain 1.5R BE management. The summed exit quantities equal the original quantity, including odd minimum-lot counts. Initial risk stays fixed at 100 USDT. Other zone geometry, buffers and schedules follow P05.

Reporting now treats each BE exit portion as zero P&L. Broker cash P&L retains actual fees and slippage and appears separately as Broker net. Partial exit legs are grouped by original entry ID and entry timestamp into one position. A partial TP followed by BE retains its partial realized profit and counts as one winning position. A partial TP followed by SL uses the combined realized position result to classify win/loss. Pure BE and timed exits are excluded from the TP/SL win-rate denominator. Neutral exits are skipped in streaks without ending a streak. Timed-exit proceeds still contribute to equity, P&L and drawdown. A position with a realized partial profit and a remaining open portion remains an open position until fully closed.

Win rate is winning decisive positions divided by winning plus losing decisive positions. Charts, monthly reports, zone analytics, research metrics and CSV exports use this convention. The previous historical comparison CSV and stored optimizer matrices retain the convention used when those research artifacts were produced. Re-run research to generate results under the new convention.

The selected preset has a fingerprint-gated accelerated evaluator. Its October 2026 broker ledger, cash net and engine drawdown exactly matched regular PineTS execution. It also has a synthetic multi-session parity regression test. Modified partial proportions or per-zone thresholds use the regular PineTS path.

The active selected five-year run is saved in dist/history/tokyo-four-zone-partial-five-year.run. Reporting net is 30,231.97 USDT, actual broker cash net is 29,460.10 USDT, TP/SL-only win rate is 29.1064% (684/2350), adjusted closed-equity DD is 3,583.81 USDT, actual engine DD is 3,687.97 USDT, and the longest decisive losing streak is 18. Its 4,011 closed exit legs form 2,861 closed original positions plus one open tail position. Raw broker ledger reconciles within 1e-6. See reports/selected-preset-summary.json. Historical comparison WR figures used the former all-trade denominator and must be recomputed before comparing to these statistics.

## Android APK

The Android project is in `android/`. Build a local debug APK with `cd android && ./gradlew assembleDebug` using JDK 17 and Android SDK 35. The build packages `dist/` and `strategies/`, including the full bundled candle archive and saved runs. Install `android/app/build/outputs/apk/debug/app-debug.apk` on an Android device. The debug-signed APK is for direct installation and testing.

The phone runs the chart and strategy engine locally. A loopback service serves packaged assets and stores newly downloaded closed Binance BTC/USDT minute candles in app-private storage. It polls while the app runs and schedules a network-constrained Android job for background catch-up. Android controls the exact timing of background jobs, and force-stopping the app suspends jobs until the app is launched again. The feed catches up from its last stored candle. Gaps are retained and the exchange clock determines which minutes have closed. Historical intrabar coverage remains limited to the packaged verified archive.

The mobile layout uses a chart-first market screen with a compact ticker and sync header. Tap an empty spot on the chart to open the circular timeframe and chart-action wheel; **All TF** opens the complete timeframe picker. The workspace and settings drawer, floating latest-candle/layer actions, taller horizontal navigation dock, and collapsed strategy report remain available. Pending Fibonacci zones extend to each order's 04:30 IST expiry or stop at that zone's fill; filled trades show their entry, SL and TP geometry through exit. The Runner and other workspace pages use phone-sized cards, controls and horizontally scrollable view tabs. AMOLED black and light themes are available. Settings and editor drafts are stored on the phone. Files exported from the interface open the Android document picker. Data and preferences are local to the installation, and uninstalling removes them.
