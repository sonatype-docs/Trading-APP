# MASTER PRESET (NAS Slippage-Proof King) — `NDX100 • 5 EMA • 15m S / 60m L • exp2 • 4.0R • LOCK+1.5R@2.0R`

- **Preset ID:** `MASTER-NAS-5EMA-15S-60L-EXP2-4R-LOCK15`
- **Saved:** `2026-12-22 23:29 IST`
- **Status:** Locked Master Reference

## Complete Trading Rules
- **Symbol:** `NDX100` (`NAS100`) · Spread `1.5` · Qty step `0.01`
- **Indicator:** `5 EMA` on close (no pre-trade filters)
- **Short (`15m`):** Signal candle `low > EMA5` and `close > EMA5` → Sell Stop at `low`, SL at `high + spread`, TP at `low - (high - low) × 4.0 + spread`
- **Long (`60m`):** Signal candle `high < EMA5` and `close < EMA5` → Buy Stop at `high + spread`, SL at `low`, TP at `high + (high - low) × 4.0`
- **Order Expiry:** `2` candles (`30 min` Short / `2 hr` Long)
- **Risk : Reward:** `1 : 4.0` *(realized avg win `2.03R` due to profit lock)*
- **Stop Management:** Move SL to **`+1.50R` profit** once price reaches **`+2.00R`** *(prospective next bar)*
- **Daily Rule:** `1` trade/day max *(identical to cap 2/3 with stop after 1W or 1L)*
- **Trading Hours (IST):** `2:00 PM – 10:00 PM` *(cancel pending orders at `10:00 PM`)*
- **Trading Days:** `Wednesday, Thursday, Friday`
- **Risk Sizing:** **`$15/trade`** (`$194.45` max DD, `39%` of `$500` limit) · **`$10/trade` Funded-Safe** (`$129.63` max DD, `26%` of `$500` limit)
- **Full Trade Ledger CSV:** [nas-15-60-4R-lock15-trades.csv](file:///Users/babblu/Downloads/btcusdt-backtest-lab%20(1)/reports/nas-15-60-4R-lock15-trades.csv)

## Slippage Stress Table (`$15/trade`)
- `0.0 pt`: `+$2,277.55` · PF `1.34` · DD `$179.90` · RF `12.66` · `5/5` yrs
- **`0.5 pt` *(Headline)*:** **`+$1,819.29`** · **PF `1.26`** · **DD `$194.45`** · **RF `9.36`** · **`5/5` yrs**
- `1.0 pt`: `+$1,198.10` · PF `1.17` · DD `$296.77` · RF `4.04` · `4/5` yrs
- `1.5 pt`: `+$705.61` · PF `1.10` · DD `$387.33` · RF `1.82` · `4/5` yrs
- `2.0 pt`: `+$153.50` · PF `1.02` · DD `$536.49` · RF `0.29` · `3/5` yrs
