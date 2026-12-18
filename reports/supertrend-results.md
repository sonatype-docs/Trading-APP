# FundingPips Supertrend matrix

Tested **32,400** combinations across five tickers with historical FundingPips M1 execution. Rank is frozen by training and validation before the holdout and cost stress. All amounts use USD and $100 nominal risk per trade.

## First frozen candidate to pass holdout

**NDX100 · H4 aligned flip** — 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day. Global rank among audited presets: 1.

## Global top ten by frozen rank

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | NDX100 | H4 aligned flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $1,712 | $1,748 | 1.71 | 55% | 1.42 | $645 | 1.3 | $1,731 | Pass |
| 2 | NDX100 | ADX22 strength flip | 30m · ATR 7×3 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $2,551 | $-722 | 0.85 | 40% | 1.29 | $1,917 | 2.0 | $-750 | Watch |
| 3 | SPX500 | EMA50 trend flip | 30m · ATR 14×3 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $3,398 | $-603 | 0.91 | 39% | 1.41 | $2,000 | 2.6 | $-727 | Watch |
| 4 | NDX100 | Donchian20 continuation | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $6,417 | $119 | 1.01 | 39% | 1.58 | $2,010 | 8.0 | $-105 | Watch |
| 5 | SPX500 | RSI momentum flip | 30m · ATR 14×4 · SL 1.5 ATR · 2.5R · fixed · cap 2/day | $3,953 | $147 | 1.02 | 37% | 1.70 | $2,560 | 3.2 | $25 | Watch |
| 6 | SPX500 | Supertrend flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 2/day | $2,283 | $-85 | 0.99 | 44% | 1.26 | $1,858 | 3.2 | $-204 | Watch |
| 7 | SPX500 | ADX22 strength flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,385 | $1,002 | 1.32 | 46% | 1.52 | $778 | 1.4 | $931 | Pass |
| 8 | NDX100 | Dual Supertrend alignment | 15m · ATR 7×3 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $4,333 | $-57 | 1.00 | 36% | 1.78 | $2,474 | 7.5 | $-210 | Watch |
| 9 | SPX500 | Dual Supertrend alignment | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $1,988 | $-41 | 0.99 | 42% | 1.37 | $1,539 | 2.6 | $-154 | Watch |
| 10 | SPX500 | EMA20 pullback reclaim | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $2,440 | $-2,317 | 0.76 | 32% | 1.62 | $3,187 | 3.5 | $-2,938 | Watch |

## Full-range audited results for holdout and stress passes

Five-year figures combine the three isolated chronological folds. Drawdown is closed-equity peak-to-trough. These are separate single-ticker runs at fixed $100 initial risk per trade; they are not a combined portfolio result.

| Ticker | Rule | Preset | Trades | Trades/week | 5y net | 5y PF | 5y WR | Closed DD | Holdout net | Holdout PF | Holdout M1 DD |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| XAUUSD | EMA50 trend flip | 15m · ATR 10×2 · SL 2.25 ATR · 1.25R · fixed · cap 3/day | 1,527 | 5.9 | $6,573 | 1.10 | 45.1% | $2,834 | $1,600 | 1.13 | $1,675 |
| SPX500 | ADX22 strength flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | 408 | 1.6 | $5,841 | 1.30 | 43.4% | $1,238 | $1,002 | 1.32 | $778 |
| NDX100 | RSI momentum flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | 900 | 3.5 | $5,087 | 1.12 | 42.0% | $2,634 | $1,704 | 1.24 | $979 |
| NDX100 | Supertrend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | 930 | 3.6 | $4,875 | 1.11 | 42.3% | $2,718 | $1,604 | 1.22 | $1,079 |
| NDX100 | H4 aligned flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | 359 | 1.4 | $4,281 | 1.26 | 47.6% | $1,913 | $1,748 | 1.71 | $645 |
| NDX100 | EMA50 trend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | 544 | 2.1 | $3,705 | 1.13 | 42.6% | $1,422 | $1,558 | 1.36 | $694 |

## Presets that passed holdout and cost stress

Ranks below refer to the full frozen audit set. They preserve the pre-holdout order.

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | NDX100 | H4 aligned flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $1,712 | $1,748 | 1.71 | 55% | 1.42 | $645 | 1.3 | $1,731 | Pass |
| 7 | SPX500 | ADX22 strength flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,385 | $1,002 | 1.32 | 46% | 1.52 | $778 | 1.4 | $931 | Pass |
| 12 | XAUUSD | EMA50 trend flip | 15m · ATR 10×2 · SL 2.25 ATR · 1.25R · fixed · cap 3/day | $1,967 | $1,600 | 1.13 | 45% | 1.38 | $1,675 | 5.5 | $1,491 | Pass |
| 14 | NDX100 | Supertrend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $1,658 | $1,604 | 1.22 | 47% | 1.38 | $1,079 | 3.2 | $1,551 | Pass |
| 15 | NDX100 | RSI momentum flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $1,605 | $1,704 | 1.24 | 47% | 1.38 | $979 | 3.2 | $1,651 | Pass |
| 16 | NDX100 | EMA50 trend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $762 | $1,558 | 1.36 | 50% | 1.36 | $694 | 2.0 | $1,526 | Pass |

## Per-ticker shortlists

Each ticker has up to ten distinct rule families ranked by validation qualification and score. The holdout gate uses 35 trades, positive net, PF ≥ 1.10, cash WR ≥ 36%, payoff ≥ 1.10, six positive months, M1 drawdown ≤ 20R and positive stressed net.

### BTCUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | BTCUSD | Dual Supertrend alignment | 30m · ATR 7×2 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $1,051 | $-2,058 | 0.78 | 33% | 1.61 | $2,405 | 4.2 | $-2,750 | Watch |
| 2 | BTCUSD | H4 aligned flip | 15m · ATR 10×3 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,639 | $-3,423 | 0.66 | 29% | 1.59 | $4,859 | 2.9 | $-4,045 | Watch |
| 3 | BTCUSD | EMA20 pullback reclaim | 30m · ATR 14×2 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $904 | $265 | 1.03 | 35% | 1.90 | $1,420 | 4.7 | $-676 | Watch |
| 4 | BTCUSD | EMA50 trend flip | 30m · ATR 14×3 · SL 2.25 ATR · 1.75R · fixed · cap 2/day | $370 | $-1,027 | 0.82 | 39% | 1.27 | $1,901 | 2.4 | $-1,346 | Watch |
| 5 | BTCUSD | ADX22 strength flip | 15m · ATR 14×3 · SL 2.25 ATR · 2.5R · fixed · cap 3/day | $421 | $-5,199 | 0.54 | 29% | 1.36 | $6,055 | 3.4 | $-6,022 | Watch |
| 6 | BTCUSD | Range expansion continuation | 30m · ATR 14×3 · SL 2.25 ATR · 2.5R · trail · cap 1/day | $381 | $-695 | 0.94 | 39% | 1.46 | $2,626 | 4.6 | $-1,870 | Watch |
| 7 | BTCUSD | Supertrend flip | 30m · ATR 10×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $72 | $-2,170 | 0.65 | 39% | 1.03 | $2,430 | 2.6 | $-2,595 | Watch |
| 8 | BTCUSD | RSI momentum flip | 30m · ATR 10×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $72 | $-2,233 | 0.64 | 38% | 1.03 | $2,494 | 2.6 | $-2,657 | Watch |
| 9 | BTCUSD | Donchian20 continuation | 15m · ATR 7×2 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,811 | $-496 | 0.97 | 31% | 2.18 | $2,462 | 4.9 | $-2,140 | Watch |
| 10 | BTCUSD | Opening range breakout | 30m · ATR 7×4 · SL 2.25 ATR · 1.25R · trail · cap 1/day | $455 | $204 | 1.02 | 48% | 1.11 | $1,076 | 4.0 | $-501 | Watch |

### XAUUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | XAUUSD | Dual Supertrend alignment | 30m · ATR 10×4 · SL 2.25 ATR · 2.5R · trail · cap 1/day | $1,585 | $-807 | 0.80 | 39% | 1.24 | $1,437 | 2.1 | $-851 | Watch |
| 2 | XAUUSD | EMA50 trend flip | 15m · ATR 10×2 · SL 2.25 ATR · 1.25R · fixed · cap 3/day | $1,967 | $1,600 | 1.13 | 45% | 1.38 | $1,675 | 5.5 | $1,491 | Pass |
| 3 | XAUUSD | Range expansion continuation | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,575 | $-134 | 0.99 | 41% | 1.43 | $1,794 | 4.4 | $-494 | Watch |
| 4 | XAUUSD | Donchian20 continuation | 30m · ATR 14×4 · SL 2.25 ATR · 1.25R · fixed · cap 1/day | $2,563 | $-816 | 0.91 | 44% | 1.17 | $1,647 | 3.6 | $-860 | Watch |
| 5 | XAUUSD | EMA20 pullback reclaim | 30m · ATR 10×3 · SL 1.5 ATR · 1.75R · fixed · cap 2/day | $2,999 | $820 | 1.06 | 44% | 1.34 | $1,879 | 5.2 | $723 | Watch |
| 6 | XAUUSD | RSI momentum flip | 15m · ATR 7×2 · SL 2.25 ATR · 1.75R · fixed · cap 2/day | $1,536 | $-752 | 0.95 | 39% | 1.50 | $3,717 | 6.2 | $-883 | Watch |
| 7 | XAUUSD | H4 aligned flip | 30m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed · cap 2/day | $1,275 | $1,132 | 1.14 | 38% | 1.86 | $1,483 | 3.0 | $959 | Watch |
| 8 | XAUUSD | Opening range breakout | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $783 | $530 | 1.05 | 41% | 1.49 | $1,386 | 3.9 | $468 | Watch |
| 9 | XAUUSD | Supertrend flip | 30m · ATR 10×4 · SL 2.25 ATR · 2.5R · trail · cap 1/day | $218 | $-381 | 0.91 | 47% | 1.04 | $1,152 | 2.1 | $-423 | Watch |
| 10 | XAUUSD | ADX22 strength flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.25R · fixed · cap 2/day | $1,032 | $-334 | 0.86 | 48% | 0.95 | $752 | 1.2 | $-350 | Watch |

### XAGUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | XAGUSD | Range expansion continuation | 15m · ATR 10×3 · SL 2.25 ATR · 2.5R · trail · cap 1/day | $3,233 | $-1,804 | 0.87 | 33% | 1.77 | $3,158 | 4.8 | $-2,086 | Watch |
| 2 | XAGUSD | ADX22 strength flip | 15m · ATR 7×3 · SL 2.25 ATR · 1.25R · trail · cap 2/day | $1,031 | $-4,183 | 0.47 | 30% | 1.09 | $4,671 | 2.7 | $-3,162 | Watch |
| 3 | XAGUSD | H4 aligned flip | 30m · ATR 7×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $763 | $294 | 1.17 | 40% | 1.72 | $769 | 0.9 | $18 | Watch |
| 4 | XAGUSD | Dual Supertrend alignment | 30m · ATR 7×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,016 | $-266 | 0.94 | 42% | 1.27 | $1,032 | 2.0 | $-711 | Watch |
| 5 | XAGUSD | EMA20 pullback reclaim | 30m · ATR 10×2 · SL 2.25 ATR · 1.25R · trail · cap 1/day | $1,073 | $-1,552 | 0.77 | 35% | 1.45 | $2,022 | 3.2 | $-2,173 | Watch |
| 6 | XAGUSD | Donchian20 continuation | 30m · ATR 14×4 · SL 1.5 ATR · 2.5R · trail · cap 1/day | $1,894 | $-1,487 | 0.86 | 34% | 1.71 | $2,345 | 3.5 | $-926 | Watch |
| 7 | XAGUSD | RSI momentum flip | 30m · ATR 7×4 · SL 2.25 ATR · 2.5R · fixed · cap 2/day | $484 | $-660 | 0.87 | 41% | 1.23 | $1,264 | 2.3 | $-1,388 | Watch |
| 8 | XAGUSD | EMA50 trend flip | 30m · ATR 14×2 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $653 | $-2,228 | 0.65 | 31% | 1.46 | $3,030 | 2.3 | $-2,277 | Watch |
| 9 | XAGUSD | Supertrend flip | 30m · ATR 7×4 · SL 2.25 ATR · 2.5R · fixed · cap 2/day | $399 | $-760 | 0.85 | 41% | 1.23 | $1,264 | 2.3 | $-1,488 | Watch |
| 10 | XAGUSD | Opening range breakout | 15m · ATR 7×2 · SL 2.25 ATR · 1.25R · trail · cap 1/day | $-488 | $-5,703 | 0.55 | 25% | 1.63 | $5,938 | 4.5 | $-5,669 | Watch |

### NDX100

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | NDX100 | H4 aligned flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $1,712 | $1,748 | 1.71 | 55% | 1.42 | $645 | 1.3 | $1,731 | Pass |
| 2 | NDX100 | ADX22 strength flip | 30m · ATR 7×3 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $2,551 | $-722 | 0.85 | 40% | 1.29 | $1,917 | 2.0 | $-750 | Watch |
| 3 | NDX100 | Donchian20 continuation | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $6,417 | $119 | 1.01 | 39% | 1.58 | $2,010 | 8.0 | $-105 | Watch |
| 4 | NDX100 | Dual Supertrend alignment | 15m · ATR 7×3 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $4,333 | $-57 | 1.00 | 36% | 1.78 | $2,474 | 7.5 | $-210 | Watch |
| 5 | NDX100 | Supertrend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $1,658 | $1,604 | 1.22 | 47% | 1.38 | $1,079 | 3.2 | $1,551 | Pass |
| 6 | NDX100 | RSI momentum flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $1,605 | $1,704 | 1.24 | 47% | 1.38 | $979 | 3.2 | $1,651 | Pass |
| 7 | NDX100 | EMA50 trend flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $762 | $1,558 | 1.36 | 50% | 1.36 | $694 | 2.0 | $1,526 | Pass |
| 8 | NDX100 | Range expansion continuation | 30m · ATR 14×2 · SL 2.25 ATR · 1.25R · trail · cap 1/day | $3,985 | $-1,302 | 0.88 | 34% | 1.71 | $2,325 | 4.7 | $-1,406 | Watch |
| 9 | NDX100 | EMA20 pullback reclaim | 15m · ATR 10×4 · SL 2.25 ATR · 1.75R · trail · cap 1/day | $4,850 | $-156 | 0.99 | 34% | 1.92 | $1,974 | 4.7 | $-520 | Watch |
| 10 | NDX100 | Opening range breakout | 15m · ATR 7×2 · SL 2.25 ATR · 2.5R · fixed · cap 2/day | $5,109 | $-1,358 | 0.94 | 30% | 2.16 | $3,950 | 8.1 | $-1,559 | Watch |

### SPX500

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Holdout trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | SPX500 | EMA50 trend flip | 30m · ATR 14×3 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $3,398 | $-603 | 0.91 | 39% | 1.41 | $2,000 | 2.6 | $-727 | Watch |
| 2 | SPX500 | RSI momentum flip | 30m · ATR 14×4 · SL 1.5 ATR · 2.5R · fixed · cap 2/day | $3,953 | $147 | 1.02 | 37% | 1.70 | $2,560 | 3.2 | $25 | Watch |
| 3 | SPX500 | Supertrend flip | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 2/day | $2,283 | $-85 | 0.99 | 44% | 1.26 | $1,858 | 3.2 | $-204 | Watch |
| 4 | SPX500 | ADX22 strength flip | 30m · ATR 14×4 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,385 | $1,002 | 1.32 | 46% | 1.52 | $778 | 1.4 | $931 | Pass |
| 5 | SPX500 | Dual Supertrend alignment | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed · cap 1/day | $1,988 | $-41 | 0.99 | 42% | 1.37 | $1,539 | 2.6 | $-154 | Watch |
| 6 | SPX500 | EMA20 pullback reclaim | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $2,440 | $-2,317 | 0.76 | 32% | 1.62 | $3,187 | 3.5 | $-2,938 | Watch |
| 7 | SPX500 | H4 aligned flip | 30m · ATR 7×4 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $863 | $886 | 1.33 | 49% | 1.36 | $628 | 1.3 | $575 | Watch |
| 8 | SPX500 | Range expansion continuation | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail · cap 2/day | $2,272 | $-2,375 | 0.87 | 33% | 1.81 | $3,452 | 7.9 | $-3,019 | Watch |
| 9 | SPX500 | Opening range breakout | 15m · ATR 10×3 · SL 2.25 ATR · 2.5R · trail · cap 3/day | $2,712 | $-5,323 | 0.79 | 27% | 2.12 | $7,581 | 8.4 | $-6,179 | Watch |
| 10 | SPX500 | Donchian20 continuation | 30m · ATR 7×2 · SL 2.25 ATR · 2.5R · fixed · cap 1/day | $1,762 | $-63 | 1.00 | 35% | 1.84 | $2,371 | 4.6 | $-574 | Watch |

## Reproduce

Run `python3 scripts/run-supertrend-matrix.py` from the repo root. The frozen ranks, audited ledgers and separate full screening grid are saved beside this report.

The matrix uses independent OHLC execution. It does not include program-specific news restrictions, swaps, real tick paths or portfolio overlap. See [the test plan](supertrend-research-plan.md).
