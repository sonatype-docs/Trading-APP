# BTC/USDT Lab — UI/UX feature and design brief

**Audience:** UI/UX designer, mobile product designer, frontend developer and QA.  
**Purpose:** Provide a detailed reference for choosing screenshots and redesigning the existing application.  
**Primary device:** Android phone, especially Samsung Galaxy S24 Ultra. Desktop remains supported.  
**Scope:** Existing app capabilities and the user's requested presentation and interaction requirements. The latest chart-wheel and Fibonacci lifecycle changes are in progress and must be verified on the installed build.

## 1. Product and design direction

BTC/USDT Lab is a chart-led market analysis and strategy backtesting workspace. It displays BTC/USDT candles, session and Fibonacci drawings, simulated orders and trades, strategy performance, parameter optimization, and research. Users need to move naturally from viewing the current chart to inspecting a trade, reviewing its statistics, adjusting strategy inputs and comparing historical results.

The desired experience is a polished trading platform with the density, responsiveness, chart interaction and visual hierarchy associated with TradingView. The user also provided an MT5-style circular menu as inspiration for quick chart actions. Use these references to guide usability, information hierarchy, scales, candles and interaction; adapt them to the app's own controls and identity.

### Design priorities

1. The chart is the primary screen and should receive most of the available vertical space.
2. Every existing workflow remains discoverable through navigation, even when panels are collapsed.
3. Use compact cards, tabs, collapsible sections, charts and clear visual grouping to make complex statistics easy to scan.
4. Make mobile controls comfortably tappable and text legible at actual phone size. Avoid tiny hamburger, strategy, settings and chart action icons.
5. Use smooth, restrained transitions and responsive touch gestures. Data-heavy views should remain usable during loading and calculation.
6. Support both AMOLED black and a complete light theme, including all report widgets, tables, popups and active states.
7. Preserve selected settings, chart timeframe and locally stored data through refresh and app updates.

### Reference screenshots to collect

| Reference | What the designer should study |
| --- | --- |
| Mobile trading chart in dark and light themes | Chart-to-chrome ratio, candle spacing, scale, crosshair, contrast and typography. |
| Chart with visible sessions, pending zones and executed trade | Visual separation of background session areas, Fibonacci bands, entry, stop, target and markers. |
| Circular chart action menu | How the ring opens at the tap location, selected timeframe state, button spacing and dismissal. |
| Strategy tester overview | Headline metrics, performance/drawdown switch, chart, hierarchy and compact controls. |
| Trade list and trade detail | Entry and exit information, outcome color, filters and how a trade opens on the chart. |
| Zone analytics and monthly performance | Leaderboards, comparisons, streaks and dense data presented clearly. |
| Optimizer results and preset detail | Filterable/sortable matrix, recommendation cards, risk metrics and equity curves. |
| Settings, navigation drawer and script editor | Control sizes, theme states, collapsibles and editing workflow. |

## 2. App map

| Area | Purpose | Key destination or interaction |
| --- | --- | --- |
| Market | Main candle chart, session geometry, zones and trade markers. | Open strategy report, chart settings, layers, data sync and trade details. |
| Strategy Tester | Configure or edit a Pine strategy, run it and inspect results. | Overview, performance, trades, zone analysis and Pine editor. |
| Optimizer | Explore the saved four-zone parameter matrix and compare presets. | Select a candidate, inspect curves and period/zone metrics, open in Pine editor. |
| Research | Configure per-zone behavior, run scenarios and inspect stability and trade analysis. | Run/cancel, compare, export or open a variant on Market. |
| Runner | Separate reference-candle breakout research engine. | Comparison, rankings, monthly calendar, ledger and rules. |
| Strategy audit | Existing audit and source/data checks. | Review the preserved strategy and its results. |
| Stop study | Existing research into stop-outs, buffers and subsequent price movement. | Filter studies, inspect cases and export data. |

Navigation to all areas must remain available on Android and desktop. Do not merge the Runner breakout model into the four-zone Pine strategy: they are separate workflows with different assumptions.

## 3. Mobile layout and navigation

### Market screen

- **Top bar:** compact height, hamburger menu, BTC/USDT identity/logo and a clearly recognizable sync action. The latest request removes the timeframe selector from this header.
- **Chart:** fills the space between the compact header and bottom navigation. The OHLC values appear on one compact line inside the chart at the upper left, rather than in a separate blank strip.
- **Sidebars:** hide the permanent drawing toolbar on the left and the permanent utility bar on the right on mobile. Drawing visibility and settings remain available through controls or the menu.
- **Bottom navigation:** a slightly taller, nonintrusive, horizontally scrollable bar with softly faded edges when more items are available. It links to Market, Strategy Tester and other existing areas. Clearly show the selected destination. Use readable text and generous tap targets.
- **Strategy panel:** collapsed by default and accessible through navigation. Expanding it exposes the existing report and editor; collapsing it returns attention to the chart. Its tabs must be reachable without losing the current context.
- **Hamburger drawer:** workspace destinations, theme, chart settings, drawing visibility, sessions and levels, volume visibility, latest-candle action and feed status. Items need clear labels, current state and touch targets.
- **Floating actions:** latest candle and chart layers are available without making the chart feel crowded. Respect the chart's visible scale and labels.

### Circular timeframe and chart menu

The latest requested interaction is: tap empty chart space to open a themed circular action menu near the tap, constrained to remain onscreen. It should offer common timeframes, show the current selection, provide access to all supported timeframes, and retain relevant existing actions such as layers and latest candle. The center or an outside tap closes it; Android Back should dismiss an open menu. It must not open when the user drags, pinches, manipulates the price scale, selects a drawing, or taps a trade marker. Long press remains available for chart inspection. Validate the interaction on the real device before treating it as complete.

The complete interval list currently includes Auto, 1m, 2m, 3m, 5m, 10m, 15m, 30m, 45m, 1H, 2H, 3H, 4H, 6H, 8H, 12H and 1D. Selection should persist when the app refreshes, after navigating to a trade, and across updates.

### Secondary screens

Secondary pages retain the workspace menu and horizontal navigation. Use collapsible cards and mobile-friendly filters; allow wide tables to scroll horizontally with visible cues and sticky identifiers where practical. Preserve access to exports, detailed rows and all controls.

## 4. Visual system

### Themes

- **AMOLED dark:** true black primary background, carefully differentiated dark surfaces, subtle borders and grid lines, readable light text.
- **Light:** white or near-white surfaces with dark text, subtle separators and sufficient contrast in all tables, inputs, tabs, cards, charts and modal surfaces.
- Selected timeframe, tab, navigation item, filter and toggle must be obvious in both themes. Light theme must not inherit unreadable light text or dark widgets.
- Use green/teal for positive P&L and favorable areas, red for losses and stop areas, and distinguish pending, active, neutral and incomplete states with labels as well as color.

### Hierarchy and components

- Use clear typography for instrument, active timeframe, price, status, section headings and values. Align numeric columns and use consistent decimal precision.
- Headlines and summary values should scan quickly; explanatory definitions should be available without dominating the screen.
- Cards and sections should have compact headers, clear open/closed indicators and sensible spacing. The user wants most dense sections collapsible.
- Provide loading, empty, no matching results, disabled, calculating, cancelled, completed and error states where relevant.
- Sortable table headers should show current sort field and direction. Filters should show active state, result count and a reset action. Preserve paging and export controls.
- Avoid relying on hover for mobile. Support touch, visible focus, accessible names and sufficient target sizes.

## 5. Market chart

### Candles, scale and interaction

- Display historical BTC/USDT Spot candles with open, high, low, close and volume; support candle, line and OHLC views where available.
- Display a meaningful price scale on the right with regular readable price increments that move correctly with the chart. Dragging/scaling the axis must update prices and geometry consistently; support resetting automatic price scale.
- Support horizontal and vertical pan, pinch/scroll zoom and smooth movement. Limit maximum zoom so candles do not become excessively far apart. Permit up to roughly 100 candles of future space to the right when the user drags the chart.
- Crosshair/inspection should show the selected candle's price and date, weekday and time along the axes. Long press provides touch inspection; mouse hover supports desktop. Keep the selected timezone clear.
- Allow volume to be shown or hidden. A user can return to the latest candle after browsing history.
- Mark gaps and incomplete candles explicitly rather than implying continuous complete data. Respect actual available history and avoid inventing candles.

### Session and drawing layers

Render Tokyo, the intervening gap and London session regions, Fibonacci levels/bands, four order zones, labels, fills and trade markers. Provide independent visibility switches for session categories, Fibonacci, zones A–D, labels, fills and individual user drawings. User drawings and settings must remain accessible although the permanent side toolbar is hidden on mobile. Layers are on by default as requested, while user changes persist.

Show planned Fibonacci zones until their own order triggers or its entry window expires. Each untouched zone continues independently until the pending-order cutoff; an executed zone must not restart after its trade closes. Once filled, show the entry and the green target/red stop areas for that trade from entry through its actual exit. Maintain an accurate distinction between the Fibonacci band and the buffered entry/stop prices. The exact lifecycle is a current implementation/verification item, not a promise that every installed build already behaves this way.

### Four-row order board

A compact, collapsible board sits near the chart's top right. It represents the current setup with one row for each zone A–D. Each row shows zone and BUY/SELL, entry, SL, TP, triggered yes/no and result such as pending, open, TP, SL, other close or expired. The board should reflect the session being inspected and the chart's point in time. Use horizontal scrolling or an expanded sheet on smaller screens without dropping fields. Do not let the board permanently obscure essential price action.

### Chart navigation from reports

Selecting **View** on a trade navigates/focuses the chart at that trade, retaining the user's selected chart timeframe. Show entry and exit markers with correct time and price. Session date/focus controls make an individual setup easy to inspect. Returning to the report should retain filters and context where possible.

## 6. Strategy rules and configuration

### Selected preset and older baseline

The currently selected preset uses fixed **100 USDT initial risk per position**, with no equity compounding. It takes 50% of zone A at 1R, leaving the remaining position at its original target; zone B moves its stop to breakeven at 1R; zones A, C and D use 1.5R breakeven. The selected P05 geometry is A buy 0.3/0/1.9, B buy −2.2/−2.5/−0.5, C sell 2.1/2.6/−0.5 and D sell 2.8/3.4/0.3 (entry/SL/TP); it uses zero buffer. Display the actual selected script and inputs, not a hard-coded older set of values.

The earlier user-confirmed baseline remains a separate configuration: A buy −0.1/−0.5/1.9; B buy −1.9/−2.35/−0.5; C sell 1.9/2.35/−0.1; D sell 2.7/3.2/−0.1. Its 20-point buffer adds to buy entry and subtracts from buy SL; subtracts from sell entry and adds to sell SL; targets remain unbuffered. These two presets must not be visually confused.

The four daily orders are independently represented. Zones form at 12:30 IST; pending orders expire at 04:30 IST. Open-position exit policy is configurable between closing at 04:30 IST and carrying until new zones at 12:30 IST. Show the selected policy and relevant times clearly. Research also offers conditional carry with a configurable R threshold.

### Pine editor and execution

- Show selected strategy name and settings compactly. A pencil/edit action opens the source in a popup; source remains hidden on the main chart until requested.
- Provide editable source, Update/Apply and dismissal controls with a clear distinction between updating the editor and actually running the strategy.
- Allow template selection, load template, start/end UTC date, full archive, signal candle interval, breakeven enable and trigger, exit policy, run and cancel. The currently selected preset may contain zone-specific settings in its script/research controls.
- Default to minute-based execution for speed. Optional precise intrabar replay must visibly state coverage and validation limitations. Show progress, elapsed time and cancellation; never imply that a long run is stuck without status.
- Existing results and historical reports remain visible until a new result successfully replaces them. Cached reruns should be clearly responsive.

## 7. Strategy report and trade analytics

The strategy panel should feel like a trading platform's tester, with a compact tab row and sections that can expand. The designer should supply layouts for overview, performance, trade list, zone analysis and editor.

### Overview and curves

Show net P&L, return where available, maximum drawdown, profitable trades with numerator/denominator, profit factor and total trades. Provide performance and drawdown curve views, with readable axes, positive/negative colors and a clear selected state. Indicate the date range, strategy/preset and zone filter that produced the displayed figures. Distinguish reporting P&L from actual broker cash net where shown.

### Zone inclusion and comparison

Provide A–D toggles plus All/None. These filters recompute displayed statistics and curve from the completed ledger without rerunning the strategy. Clearly indicate which zones are included. Rank best and worst zones by net P&L and show context such as win rate, profit factor, trade count, drawdown, average result and streaks. A visually compact leaderboard and sortable table should support comparison rather than burying the results in prose.

### Deeper insights

Organize existing metrics into compact, readable groups: gross profit/loss, average win/loss, payoff ratio, expectancy, trade-return Sharpe, longest winning/losing streak, best/worst trade, average maximum favorable/adverse excursion, capture and closed-equity drawdown. Include long versus short and yearly breakdowns. Support month-by-month P&L, wins, losses and streaks over the available five-year period, including months with no trades. Show definitions or explanatory help for metrics whose meaning is not obvious.

### Trade list

Provide filters for side, zone, outcome and IST/UTC time display, plus pagination, sorting and CSV export where available. For each original position make it easy to inspect order ID/zone, long or short, entry and exit timestamps and prices, exit reason, BTC size, notional, net P&L, return, R multiple, MFE, MAE and duration. A mobile card or expandable row can replace an extremely wide initial view, but all fields and the chart-focus action must remain accessible.

### Win-rate and breakeven accounting

Win rate counts winning decisive TP/SL positions divided by winning plus losing decisive TP/SL positions. Pure breakeven and timed exits do not enter that denominator. Each BE exit portion is reported as $0 for the reporting convention. A trade that takes a partial profit and then exits the remainder at BE retains the partial profit and counts as one winning position. Group partial exit legs into the original position; do not count them as multiple independent trades. Actual broker cash net can differ due to costs and must be labeled separately. Neutral exits are skipped in streaks in the main report. Keep definitions visible enough that users can interpret the figures.

## 8. Optimizer

The existing saved matrix screens combinations of zone entry/SL/TP, buffer and breakeven. Give the page a clear progression from summary to recommended presets, selected preset detail and the full matrix.

- Show recommendation cards with ranking context, validation P&L, profit factor, drawdown, win rate and curve quality where available. Clearly identify train, validation and holdout periods.
- Selecting a card updates preset parameters, period/zone breakdowns, equity and drawdown curves. Allow the curve period to be changed.
- Expose buffer, BE, minimum validation PF, maximum validation drawdown and sort filters; provide reset and match count.
- The complete matrix must be sortable by relevant columns, horizontally scrollable on mobile, paginated and exportable. Keep row identity and View action easy to reach.
- Provide Open preset in Pine editor and preset JSON download. Collapsible sections cover search space, validation method and original baseline.
- The saved optimizer matrix uses its historical all-closed-trades win-rate convention; the current main report uses TP/SL-only accounting. Label this difference near comparisons.

## 9. Strategy research

Research is the existing customizable scenario workspace. Give global controls and each zone's parameters a clear, compact layout. On mobile, a zone card or expandable row can replace the wide table while retaining all fields.

- Global: UTC date range, buffer, carry policy and conditional carry threshold.
- Per zone: enable, entry/SL/TP Fibonacci values, entry expiry, BE trigger, gap closing-location range, partial percentage and partial target R.
- Parameter stability grid: choose zone, X and Y parameters, and value lists; each cell represents a joint replay of enabled zones. Show the metric and selected/best cell clearly.
- Results include preset comparisons, performance curve, monthly P&L and streaks, entry funnel by zone, breakeven outcome comparison and sortable trades. Explain matching where BE comparisons depend on matching entries.
- Provide run, cancel, reset, open variant on Market, download Pine variant and export JSON. Make progress and result availability clear.
- Research uses an independent minute screening engine. A candidate opened on Market must be run through the Pine tester to get that tester's results.

## 10. Runner, audit and stop study

### Breakout Runner

The Runner is a separate reference-candle strategy. Its controls include reference timeframe and UTC time, reward target, entry spread, weekend exclusion, optional BE, optional stop extension and fixed $100 initial risk. Its views are comparison, rankings, monthly calendar, trade ledger and data/rules. Comparison includes original versus adjusted stop curves and drawdown, trade changes, filters/cohorts and annual metrics. Rankings support timeframe, target and time filters, custom R, sorting and exports. Keep this page reachable but do not mix its results with the four-zone strategy.

### Strategy audit

Make the existing strategy audit accessible from navigation. Present the preserved strategy, execution/data context and results as a readable review screen. Do not label independent PineTS results as TradingView verified.

### Stop study

Keep the existing stop-out study available: time to later target, stop-distance replay, before/after and annual comparisons, sequencing, position-size sensitivity and individual stopped cases. Retain period, target, timing and excursion filters and CSV exports. Use collapsible sections and clear descriptions of the study's assumptions.

## 11. Candle data and sync

The app contains a multi-year BTC/USDT minute archive and can add completed candles. The Android app downloads directly on the phone and keeps added data in app-private storage; it should not depend on the Mac being on. Present sync action, latest completed candle timestamp, syncing/up-to-date/catching-up/error state and a useful retry path. Background timing is subject to Android scheduling. Preserve gaps and partial candle indicators.

For the bundled four-zone strategy, recent chart geometry and fills can update from new candles; the saved historical report retains its saved period and totals. Make the distinction between recent chart updates and an explicitly rerun report understandable. Arbitrary edited scripts may need a manual run. Keep data, preferences and drafts when installing an update.

Data-quality UI includes candle count, latest close/time, coverage, missing minutes, duplicates and verified interval counts. Present detailed provenance and corrections as expandable information rather than cluttering the chart.

## 12. Key interaction journeys for design and QA

1. **Open and inspect:** launch into the chart, see instrument and latest candle, pan/zoom, long press for crosshair and read OHLC/time/price.
2. **Change timeframe:** tap empty chart, select a timeframe on the radial menu or All TF, close it and verify selected interval remains after refresh and trade focus.
3. **Understand an order:** expand the four-row board, identify an untouched pending zone, then inspect an executed zone with its entry/SL/TP and final result.
4. **Review strategy:** open Strategy Tester from navigation, inspect metrics and performance, toggle zones, see the updated curve and compare best/worst zones.
5. **Inspect a trade:** filter and sort the ledger, expand details, choose View, inspect markers on the chart and return without losing context.
6. **Edit and run:** open the pencil editor, edit and update code, adjust dates or BE/exit settings, run, observe progress or cancel, then inspect results.
7. **Compare presets:** open Optimizer, filter/sort matrix, inspect a recommendation and its period curves, then open it in the Pine editor.
8. **Research a variant:** adjust zone expiry, gap position, BE or partial settings, run, inspect monthly/zone/BE/stability results and export or open on Market.
9. **Switch appearance and data:** change theme, toggle volume/drawings, sync candles and confirm status and retained preferences after restarting.

## 13. Design handoff checklist

- Provide Android portrait screens for both themes: chart, crosshair, radial menu, expanded order board, navigation/settings, expanded Strategy Tester, report overview, trade list/detail, zone analytics, optimizer, research controls/results and Pine editor.
- Provide component states for active/inactive, expanded/collapsed, pending/open/closed/expired, positive/negative/neutral, loading/error/empty and selected sorting/filtering.
- Include realistic long prices, negative values, multi-year dates, large P&L figures and narrow-screen overflow. Use actual app labels and data relationships.
- Specify touch targets, type sizes, spacing, chart colors, grid and axis contrast, panel behavior, sheet sizing, gestures and motion. Check both AMOLED and white themes.
- Preserve all existing features and explicit distinctions between selected preset, older baseline, Runner, optimizer screening and Pine results.
- Verify on the physical phone: radial menu taps and dismissal, timeframe persistence, independent zone expiry/fill behavior, trade focus, chart gestures, theme contrast, navigation and retained data after update.
