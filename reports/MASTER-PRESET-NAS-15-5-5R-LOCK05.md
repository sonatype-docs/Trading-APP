# MASTER PRESET (NAS High Profit) — `NDX100 • 5 EMA • 15m S / 5m L • exp2 • 5.0R • LOCK+0.5R@1.5R`

- **Preset ID:** `MASTER-NAS-5EMA-15S-5L-EXP2-5R-LOCK05`
- **Saved:** `2026-12-22 23:21 IST`
- **Status:** Locked Master Reference

## Complete Trading Rules
- **Symbol:** `NDX100` (`NAS100`) · Spread `1.5` · Qty step `0.01`
- **Indicator:** `5 EMA` on close (no pre-trade filters)
- **Short (`15m`):** Signal candle `low > EMA5` and `close > EMA5` → Sell Stop at `low`, SL at `high + spread`, TP at `low - (high - low) × 5.0 + spread`
- **Long (`5m`):** Signal candle `high < EMA5` and `close < EMA5` → Buy Stop at `high + spread`, SL at `low`, TP at `high + (high - low) × 5.0`
- **Order Expiry:** `2` candles (`30 min` Short / `10 min` Long)
- **Risk : Reward:** `1 : 5.0` *(realized avg win `1.68R` due to profit lock)*
- **Stop Management:** Move SL to **`+0.50R` profit** once price reaches **`+1.50R`** *(prospective next bar)*
- **Max Trades / Day:** `2`
- **Daily Stop Rule:** **Stop for the day after `1` winning trade** (no loss-limit stop)
- **Trading Hours (IST):** `12:00 PM – 6:00 PM` *(cancel pending orders at `18:00`)*
- **Trading Days:** `Tuesday, Wednesday, Friday`
- **Recommended Sizing:** **`$10/trade`** (Funded-Safe, `$234.54` max DD) · Standard `$15/trade` (`$351.80` max DD)

## 5-Year Verified Performance (`2021-12-10 → 2026-12-10`, Inside-1M-Loop)
- `1,214` trades · WR **`44.73%`** · Real Payoff **`1.68R`** · Spread/R **`12.08%`**
- PF **`1.36`** (`Val 1.50 / Hold 1.43`) · Recovery Factor **`10.29`** · Max Streak **`8L / 7W`**
- Net **`+$3,620.11`** (`$15R`) / **`+$2,413.41`** (`$10R`) · `45 / 61` green months (`73.8%`)
- **5 / 5 full years green:** `2022: +$214.42` · `2023: +$841.44` · `2024: +$787.57` · `2025: +$1,103.23` · `2026: +$608.52`
- **Short (`15m`):** `+$1,443.48` (`47.53% WR`) · **Long (`5m`):** `+$2,176.63` (`42.72% WR`)

## Slippage Stress Note (Watch Live!)
- `0.0 pt` slip: `+$3,620.11` (`PF 1.36`, `5/5` yrs)
- `0.5 pt` slip: `+$1,869.51` (`PF 1.17`, `4/5` yrs)
- `1.0 pt` slip: `+$529.46` (`PF 1.05`, `2/5` yrs)
- `2.0 pt` slip: `-$2,056.06` (`PF 0.84`, `0/5` yrs)
