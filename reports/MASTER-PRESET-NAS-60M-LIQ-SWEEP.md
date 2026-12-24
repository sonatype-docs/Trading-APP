# MASTER PRESET (Parallel Runner 2) — `NDX100 • 60m Structural-SL Liquidity Sweep • 5.0R • LOCK+1.5R@2.0R`

- **Preset ID:** `master_nas_60m_liq_sweep`
- **Magic Number:** `60501` (`LIQ60-EA-BUY` / `LIQ60-EA-SELL`, distinct from `5 EMA` magic `51560`)
- **Saved:** `2026-12-23`
- **Status:** Wired into `scripts/BtcLabMt5Bridge.mq5` (`v1.10`), `~/bin/mt5_local_bridge.py`, and `~/bin/btclab_auto_config.json`

## Complete Trading Rules
- **Symbol:** `NDX100` (`NAS100`) · Spread `1.5 pt` · Qty step `0.01` · Commission `$0`
- **Timeframe:** `60m` (`PERIOD_H1`)
- **HTF Trend Filter:** Confirmed closed `60m` `close` vs `60m EMA(50)`
  - Shorts only when `close < EMA(50)`
  - Longs only when `close > EMA(50)`
- **Sweep Pattern (`bar[1]` vs `bar[2]`):** `strictInside = false` (`close >= prevLow && close <= prevHigh`)
  - **Short Sweep:** `high > prevHigh && low > prevLow && close <= prevHigh && close >= prevLow && close < EMA50` → Sell Stop at `low`, SL at `high + 1.5`, TP at `entry - (sl - entry) × 5.0`
  - **Long Sweep:** `low < prevLow && high < prevHigh && close >= prevLow && close <= prevHigh && close > EMA50` → Buy Stop at `high + 1.5`, SL at `low`, TP at `entry + (entry - sl) × 5.0`
- **Min Risk Guard:** `rpu >= max(spread × 2.0, entry × 0.0003)`
- **Order Expiry:** `1` bar (`60m`, cancelled at `signalBarTime + 2h`)
- **Risk : Reward:** `1 : 5.0` *(realized payoff `2.10R` with profit lock)*
- **Stop Management:** Move SL to **`+1.50R`** once live price reaches **`+2.00R`** *(stays active even when runner is toggled OFF)*
- **Daily Rule:** Max `2` entries/day (IST), **stop for the day after `1` win** *(independent from `5 EMA`)*
- **Trading Hours & Days:** `00:00 – 24:00 IST`, `Monday – Friday` (skip Sat/Sun IST)
- **Default Risk:** **`$10/trade`** (funded-safe: `$165.83` max DD, `2.13%` 10k MC `$500` breach risk)
- **Full Audit:** [ndx100_60m_liq_sweep_stress_audit.md](file:///Users/babblu/.gemini/antigravity/brain/fa4fd26e-7f8f-410d-bd15-b40357f0995d/ndx100_60m_liq_sweep_stress_audit.md)
- **Trade Ledger CSV:** [ndx100-60m-liq-sweep-trades.csv](file:///Users/babblu/Downloads/btcusdt-backtest-lab%20(1)/reports/ndx100-60m-liq-sweep-trades.csv)
