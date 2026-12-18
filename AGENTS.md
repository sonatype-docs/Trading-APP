# Project handover

Read README.md. This buildless HTML/JS app serves dist/ using Node 22+. It uses worker modules and must be served over HTTP. Run npm start and npm test.

## User priorities and pending work

The Market chart uses Pine trades, Tokyo/London session boxes, the intervening gap, Fibonacci levels and planned limits. The old high/low breakout overlay is disabled on Market. Runner remains a separate feature.

Full-range intrabars have been fetched and independently validated: 1,827 daily chunks, 2,629,864 reconciled source minutes, 80 missing minutes, and two early-close candles excluded from Pine (one of the partials also reconciles). Eleven minute OHLC/volume corrections are user-approved and audited in dist/history/candle-corrections.json. Original files are in .backups/. The exceptional 24 Dec 2021 05:00 UTC correction uses agreeing raw/aggregate trade archives per explicit user choice; the conflicting derived candle is retained in the audit. Never synthesize prices. Keep runtime coverage and OHLC guards.

The original five-year Pine run is complete and saved in reports/native-bounded-pine-2021-11-18-2026-11-18.json and dist/history/tokyo-five-year.run. It has 772 closed trades, zero open trades, native net P&L 9,925.494367816174 USDT, ledger sum 9,925.494367816294, and 772 chart markers. The first and last month exactly match unbounded execution, including geometry. scripts/run-pine-audit.mjs supports PINE_NATIVE=1 PINE_BOUNDED=1 for the unchanged original script hash. Preserve the original strategy and saved result.

The main four-zone strategy is the optimizer-selected P05 in strategies/Tokyo-London-Four-Zone.pine; the original Fibonacci strategy remains unchanged and the earlier four-zone rules are preserved in strategies/Tokyo-London-Four-Zone-Baseline.pine. P05 plans are A buy 0.3/0/1.9, B buy −2.2/−2.5/−0.5, C sell 2.1/2.6/−0.5 and D sell 2.8/3.4/0.3, with zero buffer and breakeven at 1.5R. All plans remain logically active, while native OCA prevents overlapping fills and surviving plans re-arm after a position closes. Untriggered plans cancel at 04:30 IST and carried positions close at 12:30 IST. The Pine editor template selector loads P05 or the original Fibonacci source.

P05 price-breakeven management defaults on at 1.5R. The Studio mirrors it as an on/off control and editable R input. It measures R from the actual filled entry to the original stop, ignores the entry candle to avoid pre-fill high/low contamination, and moves the stop to the actual fill after a later completed trigger bar. The moved stop applies prospectively; commission can leave a small net loss. Preserve this same-bar policy when changing it.

The full five-year P05 one-minute run is complete in reports/native-bounded-four-zone-pine-2021-11-18-2026-11-18.json and dist/history/tokyo-four-zone-five-year.run, and is the local root default. Risk is fixed at 100 USDT per trade with no compounding. It has 2,861 closed trades, one open tail trade, PineTS net P&L 36,682.69486277087 USDT, closed-ledger P&L 36,683.11149257587 and 0.416629804815 USDT open-entry commission, which reconcile within floating-point precision. Win rate is 15.414%, profit factor is 1.2119 and engine maximum drawdown is 4,457.15 USDT. Precise 10-second fill replay is disabled. The invalidated compounding result is preserved only with `p05-compounding` in its filename; never present it as the active result. The prior baseline report/run are preserved with `baseline` in their filenames. Do not present this result as TradingView-verified.

Chart updates are complete: vertical drag and two-contact vertical pan, cursor-anchored price scaling, bottom hover weekday/date/time/timezone, right-axis hover price, time-axis drag zoom, keyboard price pan and free zoom/pan are implemented. Planned orders persist through their full lifecycle and show entry-to-stop risk shading, exact entry/SL/TP geometry, labels and risk points. Session grouping falls back to the script's captured session colors when text labels are absent, so the date selector and Fit session remain available in packaged runs.

Trade analytics are implemented in dist/trade-insights.mjs and rendered by dist/studio.mjs: performance/drawdown curves, headline metrics, MFE/MAE and capture, payoff/expectancy, streaks, best/worst trades, zone/side/year groupings, IST/UTC filters and an enriched CSV/ledger with chart-focus actions. The zone leaderboard ranks best/worst by total net P&L and derives its advanced PF, payoff, R, drawdown, consistency, excursion and duration statistics directly from the completed ledger without rerunning Pine. Zone A–D inclusion toggles instantly recompute every statistic, curve, breakdown, ledger and CSV scope from that ledger; filtered max drawdown is explicitly close-to-close rather than the engine's all-zone intratrade drawdown. MFE/MAE use the validated 10-second envelope when precise replay is enabled. The four-zone template defaults to one-minute OHLC execution; verified 10-second fill replay is an optional tester control. Excursion analytics use time-indexed candle/chunk ranges and must not rescan the full archive for every trade. Current verification is 28 JavaScript tests plus 4 Python intrabar tests and Safari visual QA.

The four-zone optimizer is implemented in dist/four-zone-engine.mjs, scripts/build-four-zone-matrix.mjs and dist/optimizer.{html,css,mjs}. It exhaustively screens 270 geometries per zone, retests the leading candidates over buffers 0/10/20/30/40 and breakeven off/1/1.5/2/2.5R, then ranks 2,025 joint presets using three training years plus one validation year. Every preset risks a constant 100 USDT per trade; do not reintroduce equity compounding. The final year remains sealed until ranks are frozen. Outputs are dist/four-zone-matrix.json and .csv. The optimizer uses a fast independent one-minute broker model and is for comparative screening. Label its results as screening estimates, never PineTS- or TradingView-verified; confirm finalists through PineTS.

## Architecture

dist/market.mjs and market-worker.mjs handle canvas drawing, gestures, data and overlays.
dist/chart-feed.mjs aggregates candles in UTC.
dist/history-loader.mjs decodes minute OHLC. Prices use integer cents. Packed volume uses integer satoshis.
dist/studio.mjs handles Pine editor, dates, results and sandbox.
dist/pine-frame.html isolates the Pine worker.
dist/pine-execute.js runs PineTS.
dist/magnifier.js replays verified intrabars through the broker.
dist/pine-art.js captures script geometry and planned orders.
dist/session-art.mjs renders session and Fibonacci geometry.
dist/four-zone-engine.mjs provides the independent staged-optimizer broker and statistics.
dist/optimizer.mjs renders the saved optimizer matrix without rerunning it.
dist/vendor/pinets/ contains patched PineTS 0.13.1, its license and upstream source map.
scripts/enable-magnifier.mjs documents the broker patch.
scripts/build-four-zone-matrix.mjs regenerates the four-zone screening matrix.
dist/simulator.mjs implements the separate reference-candle engine.

## Verification and workflow

Run relevant existing tests. Reconcile sum of trade P&Ls to net profit. Check UTC and IST timestamps. Preserve initial risk definitions and same-bar execution policies. Display gaps and partial candles explicitly. Independent PineTS results must not be described as TradingView-verified.

Preview locally. Publish only when requested in this local project. Preserve original script and third-party licensing. Never commit credentials or browser state.

The user-selected active preset is now strategies/Tokyo-London-Four-Zone-Partial.pine, derived from P05. A takes 50% at 1R with exact lot-rounded remainder at original target; B BE is 1R; A/C/D BE remains 1.5R. The previous P05 source/run is preserved. research-pine.mjs generates research variants. four-zone-native.js supports the pinned selected source body plus the original P05. Keep native-versus-regular Pine parity tests when changing partial handling. Separate OCA groups protect partial and runner exits, and partial quantity plus runner quantity must equal original quantity exactly.

User reporting rules live in dist/trade-accounting.mjs. Each pure BE leg reports zero P&L and is excluded from win rate. Group partials by original ID plus entry timestamp. Partial TP plus BE retains partial profits and counts one win, as explicitly confirmed by the user. Decisive partial+SL positions use combined net sign. Time exits are excluded from WR but retain their P&L. Neutral outcomes are skipped without breaking decisive streaks. Preserve brokerPnl and display actual broker cash net separately. All comparisons must use the same accounting convention. Previously generated optimizer/comparison artifacts retain legacy conventions until regenerated.

## Unslop UI & Copy Standard
- Write crisp, concrete UI copy. Strip AI-isms, filler adjectives (`seamless`, `robust`, `comprehensive`, `holistic`, `pivotal`, `paramount`, `cutting-edge`, `state-of-the-art`), hedging stacks, and multi-sentence card subtitles.
- Keep technical terms, numbers, symbols, and error messages exact.
- Pattern for status/descriptions: `[concrete observation]. [why or implication]. [what to do next].`
- Avoid redundant disclaimer banners and verbose empty-state paragraphs; prefer one-line actionable text.
