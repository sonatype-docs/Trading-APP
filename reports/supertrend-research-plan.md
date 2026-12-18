# FundingPips Supertrend research plan

Screen two-sided, fixed-risk intraday strategies on 15m and 30m signal bars, comparing daily trade caps of 1, 2 and 3 per ticker. The study searches for positive expectancy with a smooth curve and measures the trade-off between win rate, achieved payoff and frequency. A candidate must earn its place on validation before seeing the final year. Study results are independent M1 screening estimates.

## Ten entry rule families

All signal calculations are causal. ATR and Supertrend use Wilder smoothing and the trailing-band equations documented by TradingView. Prices and signal candles are derived from FundingPips SIM1 M1 bid quotes.

| ID | Entry family | Trigger on a closed signal candle |
|---|---|---|
| 0 | Supertrend flip | Supertrend changes side. |
| 1 | EMA trend flip | Flip with close on the same side of EMA50 and EMA50 sloping in that direction over three signal candles. |
| 2 | H4 aligned flip | Flip in the direction of the most recent completed, fully covered H4 Supertrend (ATR10, multiplier 3), at most four hours old. |
| 3 | ADX strength flip | Flip with Wilder ADX14 of at least 22. |
| 4 | RSI momentum flip | Flip with RSI14 at least 55 for longs or at most 45 for shorts. |
| 5 | Dual Supertrend alignment | Primary and slower Supertrend (ATR21, multiplier 4.5) agree after either changes into alignment. |
| 6 | EMA pullback reclaim | With primary Supertrend already aligned, close crosses back through EMA20 in its direction. |
| 7 | Donchian continuation | With primary Supertrend already aligned, close beyond the preceding 20 signal candles. |
| 8 | Range expansion continuation | With primary Supertrend already aligned, close beyond the previous candle's extreme on a range of at least 1.3 times prior ATR. |
| 9 | Opening range breakout | Close crosses out of the complete 06:00–08:00 UTC range in the Supertrend direction. |

## Matrix and execution

- All five tickers. Signal bars of 15 or 30 minutes. ATR 7, 10 or 14. Supertrend multiplier 2, 3 or 4. Initial stop 1.5 or 2.25 ATR. Target 1.25, 1.75 or 2.5 times initial risk. Compare a fixed stop with a Supertrend trail. Both exit on an opposite confirmed Supertrend. Compare a maximum of 1, 2 or 3 filled entries per ticker per UTC weekday. Total grid 32,400 ticker/preset combinations.
- Entries occur on the first M1 open after a complete signal candle, between 06:00 inclusive and 20:00 exclusive UTC. Skip unavailable opening minutes and setups whose spread exceeds 25% of initial stop distance. Allow one open position per symbol and the selected daily filled-entry cap; a new trade can start only after the prior trade exits. Exit at the earlier of eight hours after entry or 21:00 UTC, on the first available quote. Phase boundaries close at the last in-phase quote if necessary.
- Use $100 nominal initial price risk per position and fractional exposure. Historical spread points convert using the raw MT5 export precision. For zero or missing spread, use per-symbol price spreads BTCUSD 20.0, XAUUSD 0.20, XAGUSD 0.029, NDX100 1.50 and SPX500 0.50. Assume one point of adverse slippage on market fills, 0.04% round trip for BTCUSD, $5 per round trip lot for metals (100 oz gold or 5,000 oz silver), and zero commission for indices. These are explicit research cost assumptions. Stress multiplies spread, slippage and commission by 1.5. Limit targets require a post-entry minute and stops take priority on ambiguous minutes. Gap stops can lose more than nominal risk. No synthetic candles.
- Cash win rate counts any positive net close, including time exits. A realized payoff ratio is average cash win divided by average cash loss. Planned R:R and realized payoff are both shown. Closed drawdown is peak-to-trough realized cash equity. M1 mark drawdown uses executable-side extremes and a conservative within-minute order, so it can exceed realized drawdown. Ranking uses the M1 measure.

## Ranking and frozen holdout

Common date range runs from 11 December 2021 to 30 November 2026 UTC. Training ends before 1 December 2024, validation before 1 December 2025, and the final year is holdout. Indicators may warm up with earlier candles. Entry and exit positions are isolated by fold.

Before holdout, prefer training with at least 90 closes, positive net and PF ≥ 1.05, plus validation with at least 35 closes, positive net, PF ≥ 1.10, cash WR ≥ 36%, realized payoff ≥ 1.10, at least six profitable months and M1 drawdown ≤ 20R. Score combines validation PF, net divided by drawdown, WR and payoff. Freeze the ten highest ranked distinct ticker and rule pairs globally. Also freeze ten presets per ticker, favoring rule diversity within the same qualification tier. If qualifying rows are scarce, show screened alternatives as watchlist rows. The report identifies the first frozen qualifier with positive, sufficiently sampled holdout and positive stressed holdout. It does not reorder by holdout return.

The benchmark ranks isolated ticker strategies. Simultaneous trades across tickers, challenge-specific news and drawdown limits, exact lot rounding, broker tick paths, and account-specific fee schedules require a separate validation pass.
