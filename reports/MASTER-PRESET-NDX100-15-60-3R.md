# MASTER PRESET — NDX100 (`NAS100`) • `5 EMA • 15m S / 60m L • exp2b • 3.0R`

- **Preset ID:** `MASTER-NDX100-5EMA-15S-60L-EXP2-3R`
- **Saved:** `2026-12-22 22:28 IST`
- **Status:** Locked Master Reference

## Complete Trading Rules
- **Symbol:** `NDX100` (`NAS100`) · Spread `1.5` · Qty step `0.01`
- **Indicator:** `5 EMA` on close (no pre-trade filters)
- **Short (`15m`):** Signal candle `low > EMA5` and `close > EMA5` → Sell Stop at `low`, SL at `high + spread`, TP at `low - (high - low) × 3.0 + spread`
- **Long (`60m`):** Signal candle `high < EMA5` and `close < EMA5` → Buy Stop at `high + spread`, SL at `low`, TP at `high + (high - low) × 3.0`
- **Order Expiry:** `2` trigger-timeframe bars (`exp2b`)
- **RR:** `3.0R` (fixed, no BE / no profit lock)
- **Daily Cap:** `1` trade/day max
- **Session Window:** `12:00–22:00 IST`
- **Days:** `Tue–Fri` (skip `Mon`, `Sat`, `Sun`)
- **Risk Sizing:** **`$10/trade` Funded-Safe** (`$297.69` max DD, `60%` of `$500` limit) · **`$15/trade` Standard** (`$446.53` max DD, `89%` of `$500` limit)
- **Execution:** 1M intrabar SL/TP validation

## 5-Year Performance (`2021-12-10 → 2026-12-10`, FundingPips-SIM1 M1 UTC)
- `1,012` trades (`308W / 704L`) · WR **`30.43%`** · PF **`1.17`** (`Val 1.07 / Hold 1.06`)
- Net **`+$1,767.86`** (`$15R`) / **`+$1,178.57`** (`$10R`) · Recovery Factor **`3.96`**
- Max Streak **`13L / 5W`** (avg `3.29L`) · Longest DD **`272 days`** (`2025-04-30 → 2026-01-27`)
- **`37 / 61` green months (`60.7%`)** · **6 / 6 years profitable** (`2021: +$31.87`, `2022: +$321.43`, `2023: +$789.36`, `2024: +$223.88`, `2025: +$244.03`, `2026: +$157.30`)
- Short (`15m`): `745 trd`, `31.1% WR`, `PF 1.18`, `+$1,410.50` (`$15R`)
- Long (`60m`): `267 trd`, `28.5% WR`, `PF 1.13`, `+$357.36` (`$15R`)

## Linked Files
- Detailed 61-month report: [ndx100_15_60_3r_5y_report.md](file:///Users/babblu/.gemini/antigravity/brain/fa4fd26e-7f8f-410d-bd15-b40357f0995d/ndx100_15_60_3r_5y_report.md)
- Full trade ledger CSV: [ndx100-15-60-3R-trades.csv](file:///Users/babblu/Downloads/btcusdt-backtest-lab%20(1)/reports/ndx100-15-60-3R-trades.csv)
