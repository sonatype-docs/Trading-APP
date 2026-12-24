# MASTER PRESET — `NDX100 • NY Open ORB 15m • RAW_BO • H1 EMA20 • OPP SL • 3.0R • LOCK+1.5R@2.0R`

- **Preset ID:** `MASTER-NAS-NY-ORB15-H1E20-3R-LOCK15`
- **Saved:** `2026-12-24 00:08 IST`
- **Status:** Active Live Runner #3 (`magic 60502`, `$7.50R` alongside `EMA5 $7.50R` & `LIQ60 $7.50R`)

## Complete Trading Rules
- **Symbol:** `NDX100` (`NAS100`) · Spread `1.5 pt` · Qty step `0.01` · `$0` comm
- **Opening Range (ORB):** First `15m` candle of New York Cash Open (`09:30 – 09:45 NY`, DST-aware: `19:00–19:15 IST` EDT / `20:00–20:15 IST` EST)
- **Signal Timeframe:** `15m` closed bars after `09:45 NY` up to `16:00 NY`
- **HTF Filter:** Last closed `H1` bar at `09:45 NY` vs `H1 EMA 20` (`> EMA20` Longs only, `< EMA20` Shorts only)
- **Long Entry:** `15m close > ORB_High` (and `H1 > EMA20`) → `Buy Stop` at `15m_high + spread`, SL at `ORB_Low`, TP at `fill + 3.0 × risk`
- **Short Entry:** `15m close < ORB_Low` (and `H1 < EMA20`) → `Sell Stop` at `15m_low`, SL at `ORB_High + spread`, TP at `fill - 3.0 × risk`
- **Profit-Lock:** Move SL to `+1.50R` once price hits `+2.00R` (prospective)
- **Expiry & Daily Cap:** `1` bar (`15 min`) pending expiry (cancelled at `16:00 NY`) · Max `2` trades/day · Stop after `1` win · `Mon–Fri` · Hold open trades to SL/Lock/TP
- **5Y Headline (`$15R`, `0.5 pt` slip):** `875` trd · `38.63%` WR · `PF 1.30` · `+$2,361.87` · `DD $261.45` · `RF 9.03` · `SQN 3.52` · `Avg Spread/R 1.62%` · `5/5` yrs green
- **3-Strategy Combined (`$7.50` each):** `2,970` trd · `+$3,736.03` · `DD $200.00` · `RF 18.68` · `SQN 5.61` · `47/61` green months · `1.07%` 10k MC `$500` breach
- **Trade Ledger CSV:** [ndx100-ny-orb15-trades.csv](file:///Users/babblu/Downloads/btcusdt-backtest-lab%20(1)/reports/ndx100-ny-orb15-trades.csv)
