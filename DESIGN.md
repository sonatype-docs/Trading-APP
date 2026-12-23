# Design System: BTC Lab Desktop

## 1. Visual Theme & Atmosphere

BTC Lab is a chart-first trading cockpit: quiet, technical, and dense without feeling cramped. The chart owns the first viewport; analytics and controls sit below it in a deliberate vertical rhythm. Variance is 6, density is 7, and motion is 4. The interface should feel like a precision instrument, not a marketing dashboard.

## 2. Color Palette & Roles

- **Canvas Charcoal** (#0D1117) — application background.
- **Raised Slate** (#151B24) — panels and elevated controls.
- **Ink** (#EEF2F7) — primary text.
- **Muted Steel** (#8995A7) — metadata and secondary labels.
- **Structural Border** (#273244) — dividers and field outlines.
- **Signal Cyan** (#62B6CB) — the single accent for active state, focus and primary action.
- **Profit Green** (#42C997) — positive P&L only.
- **Loss Coral** (#F27683) — negative P&L and warnings only.

Use one neutral family throughout. Never use pure black, purple neon, or blue gradient glows.

## 3. Typography Rules

- **Display/body:** Geist or system `ui-sans-serif`, compact tracking, weight-driven hierarchy.
- **Numbers:** Geist Mono or `ui-monospace` for prices, timestamps and metrics.
- Keep headings controlled (20–28px), never oversized. Body copy is 13–14px with 1.45 line height.

## 4. Component Stylings

- **Buttons:** 36px minimum height, flat slate surfaces, tactile 1px press transform. Cyan is reserved for the primary action and active tab.
- **Panels:** 12px radius, 1px structural border, no floating neon shadow. High-density tables use dividers instead of repeated cards.
- **Inputs:** label above field, fixed height, clear focus ring in Signal Cyan.
- **Loading:** rectangular skeleton bars matching the final chart/metric geometry; no circular spinners.
- **Errors:** inline message with the exact source and next action.

## 5. Layout Principles

Use a 240px navigation rail and a chart-first content column. The Market page has a dominant 16:9 chart area followed by a compact live strip and scrollable analytics. Strategy uses a horizontal sub-navigation matching the mobile product: Overview, Performance, BE Analyser, Zones, Hour Buckets, Calendar, Trades, Presets 36×3, Pine Editor. Avoid equal three-card rows; use asymmetric 2-column grids and full-width tables.

## 6. Motion & Interaction

Use restrained 160–220ms ease-out transitions for active tabs, status changes and panel reveals. Animate opacity and transform only. Live data updates should pulse the status dot once; never reflow the entire page or reload the chart on every tick.

## 7. Anti-Patterns

Never use emojis, Inter, pure black, purple/neon gradients, outer glows, excessive rounded cards, centered hero copy, fake performance numbers, filler phrases, or empty placeholder dashboards. Never hide the chart behind a form. Never show “offline” without stating whether the local archive fallback is active.
