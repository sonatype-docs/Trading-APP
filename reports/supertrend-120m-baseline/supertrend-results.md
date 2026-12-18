# FundingPips Supertrend matrix

Tested **21,600** combinations across five tickers with historical FundingPips M1 execution. Rank is frozen by training and validation before the holdout and cost stress. All amounts use USD and $100 nominal risk per trade.

## First frozen candidate to pass holdout

**NDX100 · RSI momentum flip** — 120m · ATR 7×2 · SL 1.5 ATR · 1.25R · fixed. Global rank among audited presets: 2.

## Global top ten by frozen rank

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | NDX100 | ADX22 strength flip | 60m · ATR 14×4 · SL 1.5 ATR · 1.25R · fixed | $1,768 | $-740 | 0.63 | 39% | 0.96 | $878 | 0.7 | $-747 | Watch |
| 2 | NDX100 | RSI momentum flip | 120m · ATR 7×2 · SL 1.5 ATR · 1.25R · fixed | $1,496 | $695 | 1.38 | 54% | 1.18 | $552 | 1.2 | $582 | Pass |
| 3 | NDX100 | Supertrend flip | 60m · ATR 14×4 · SL 1.5 ATR · 1.75R · fixed | $2,127 | $-373 | 0.90 | 41% | 1.29 | $684 | 1.5 | $-390 | Watch |
| 4 | NDX100 | H4 aligned flip | 60m · ATR 7×2 · SL 1.5 ATR · 1.75R · trail | $3,130 | $-113 | 0.97 | 40% | 1.49 | $1,019 | 1.6 | $-135 | Watch |
| 5 | SPX500 | ADX22 strength flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,040 | $501 | 1.27 | 48% | 1.36 | $685 | 1.2 | $440 | Pass |
| 6 | NDX100 | Dual Supertrend alignment | 120m · ATR 7×2 · SL 1.5 ATR · 1.75R · fixed | $1,231 | $734 | 1.36 | 51% | 1.28 | $768 | 1.4 | $540 | Pass |
| 7 | XAUUSD | EMA50 trend flip | 60m · ATR 14×2 · SL 2.25 ATR · 1.75R · trail | $1,234 | $381 | 1.21 | 51% | 1.17 | $423 | 1.2 | $265 | Pass |
| 8 | SPX500 | RSI momentum flip | 60m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail | $2,054 | $-1,327 | 0.74 | 40% | 1.11 | $1,898 | 2.2 | $-1,453 | Watch |
| 9 | NDX100 | EMA50 trend flip | 60m · ATR 10×3 · SL 2.25 ATR · 1.25R · trail | $969 | $1,096 | 1.58 | 57% | 1.18 | $569 | 1.5 | $1,076 | Pass |
| 10 | SPX500 | Supertrend flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,403 | $446 | 1.13 | 47% | 1.26 | $520 | 2.1 | $344 | Pass |

## All ten presets that passed holdout and cost stress

Ranks below refer to the full frozen audit set. They preserve the pre-holdout order.

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 2 | NDX100 | RSI momentum flip | 120m · ATR 7×2 · SL 1.5 ATR · 1.25R · fixed | $1,496 | $695 | 1.38 | 54% | 1.18 | $552 | 1.2 | $582 | Pass |
| 5 | SPX500 | ADX22 strength flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,040 | $501 | 1.27 | 48% | 1.36 | $685 | 1.2 | $440 | Pass |
| 6 | NDX100 | Dual Supertrend alignment | 120m · ATR 7×2 · SL 1.5 ATR · 1.75R · fixed | $1,231 | $734 | 1.36 | 51% | 1.28 | $768 | 1.4 | $540 | Pass |
| 7 | XAUUSD | EMA50 trend flip | 60m · ATR 14×2 · SL 2.25 ATR · 1.75R · trail | $1,234 | $381 | 1.21 | 51% | 1.17 | $423 | 1.2 | $265 | Pass |
| 9 | NDX100 | EMA50 trend flip | 60m · ATR 10×3 · SL 2.25 ATR · 1.25R · trail | $969 | $1,096 | 1.58 | 57% | 1.18 | $569 | 1.5 | $1,076 | Pass |
| 10 | SPX500 | Supertrend flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,403 | $446 | 1.13 | 47% | 1.26 | $520 | 2.1 | $344 | Pass |
| 11 | XAUUSD | H4 aligned flip | 60m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $1,576 | $681 | 1.28 | 48% | 1.36 | $628 | 1.2 | $531 | Pass |
| 13 | XAUUSD | Donchian20 continuation | 120m · ATR 7×4 · SL 2.25 ATR · 1.25R · fixed | $954 | $1,142 | 1.71 | 57% | 1.28 | $344 | 1.6 | $1,123 | Pass |
| 19 | XAUUSD | Opening range breakout | 120m · ATR 7×4 · SL 1.5 ATR · 2.5R · fixed | $1,605 | $1,245 | 1.24 | 50% | 1.26 | $639 | 2.9 | $1,196 | Pass |
| 21 | XAUUSD | Supertrend flip | 60m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $2,066 | $765 | 1.14 | 46% | 1.36 | $1,056 | 2.6 | $586 | Pass |

## Per-ticker shortlists

Each ticker has up to ten distinct rule families ranked by validation qualification and score. The holdout gate uses 35 trades, positive net, PF ≥ 1.10, cash WR ≥ 36%, payoff ≥ 1.10, six positive months, M1 drawdown ≤ 20R and positive stressed net.

### BTCUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | BTCUSD | EMA20 pullback reclaim | 120m · ATR 14×3 · SL 2.25 ATR · 1.25R · trail | $536 | $-138 | 0.93 | 51% | 0.88 | $678 | 1.6 | $-336 | Watch |
| 2 | BTCUSD | Range expansion continuation | 120m · ATR 7×4 · SL 2.25 ATR · 1.75R · fixed | $951 | $-606 | 0.82 | 44% | 1.04 | $1,048 | 2.6 | $-817 | Watch |
| 3 | BTCUSD | Opening range breakout | 120m · ATR 7×4 · SL 2.25 ATR · 1.75R · fixed | $891 | $-512 | 0.89 | 46% | 1.07 | $1,083 | 3.2 | $-765 | Watch |
| 4 | BTCUSD | ADX22 strength flip | 120m · ATR 14×2 · SL 2.25 ATR · 1.75R · fixed | $324 | $-630 | 0.50 | 33% | 1.00 | $903 | 0.8 | $-687 | Watch |
| 5 | BTCUSD | Supertrend flip | 120m · ATR 14×2 · SL 2.25 ATR · 2.5R · fixed | $324 | $-708 | 0.69 | 40% | 1.02 | $1,181 | 1.6 | $-828 | Watch |
| 6 | BTCUSD | RSI momentum flip | 120m · ATR 7×3 · SL 2.25 ATR · 1.25R · fixed | $126 | $-325 | 0.74 | 39% | 1.17 | $595 | 1.1 | $-409 | Watch |
| 7 | BTCUSD | H4 aligned flip | 60m · ATR 7×4 · SL 2.25 ATR · 1.25R · fixed | $337 | $210 | 1.88 | 59% | 1.31 | $312 | 0.3 | $177 | Watch |
| 8 | BTCUSD | Dual Supertrend alignment | 60m · ATR 7×2 · SL 2.25 ATR · 1.75R · fixed | $315 | $-512 | 0.88 | 40% | 1.31 | $1,162 | 2.3 | $-755 | Watch |
| 9 | BTCUSD | EMA50 trend flip | 120m · ATR 7×3 · SL 2.25 ATR · 1.25R · fixed | $80 | $13 | 1.02 | 43% | 1.32 | $331 | 0.9 | $-57 | Watch |
| 10 | BTCUSD | Donchian20 continuation | 120m · ATR 7×4 · SL 2.25 ATR · 1.25R · fixed | $119 | $-3 | 1.00 | 44% | 1.25 | $461 | 1.5 | $-116 | Watch |

### XAUUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | XAUUSD | EMA50 trend flip | 60m · ATR 14×2 · SL 2.25 ATR · 1.75R · trail | $1,234 | $381 | 1.21 | 51% | 1.17 | $423 | 1.2 | $265 | Pass |
| 2 | XAUUSD | H4 aligned flip | 60m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $1,576 | $681 | 1.28 | 48% | 1.36 | $628 | 1.2 | $531 | Pass |
| 3 | XAUUSD | Donchian20 continuation | 120m · ATR 7×4 · SL 2.25 ATR · 1.25R · fixed | $954 | $1,142 | 1.71 | 57% | 1.28 | $344 | 1.6 | $1,123 | Pass |
| 4 | XAUUSD | Range expansion continuation | 60m · ATR 10×2 · SL 1.5 ATR · 1.75R · trail | $2,540 | $-725 | 0.92 | 41% | 1.31 | $2,321 | 3.9 | $-797 | Watch |
| 5 | XAUUSD | Opening range breakout | 120m · ATR 7×4 · SL 1.5 ATR · 2.5R · fixed | $1,605 | $1,245 | 1.24 | 50% | 1.26 | $639 | 2.9 | $1,196 | Pass |
| 6 | XAUUSD | Supertrend flip | 60m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $2,066 | $765 | 1.14 | 46% | 1.36 | $1,056 | 2.6 | $586 | Pass |
| 7 | XAUUSD | Dual Supertrend alignment | 30m · ATR 10×4 · SL 2.25 ATR · 2.5R · trail | $1,585 | $-807 | 0.80 | 39% | 1.24 | $1,437 | 2.1 | $-851 | Watch |
| 8 | XAUUSD | EMA20 pullback reclaim | 120m · ATR 10×3 · SL 1.5 ATR · 1.25R · fixed | $754 | $-1,300 | 0.57 | 39% | 0.88 | $1,428 | 1.5 | $-1,324 | Watch |
| 9 | XAUUSD | RSI momentum flip | 60m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $2,300 | $1,598 | 1.45 | 54% | 1.23 | $818 | 1.8 | $1,557 | Watch |
| 10 | XAUUSD | ADX22 strength flip | 120m · ATR 14×2 · SL 1.5 ATR · 1.75R · fixed | $299 | $-163 | 0.91 | 49% | 0.94 | $533 | 1.1 | $-230 | Watch |

### XAGUSD

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | XAGUSD | ADX22 strength flip | 120m · ATR 14×2 · SL 1.5 ATR · 2.5R · fixed | $603 | $-466 | 0.76 | 38% | 1.22 | $671 | 1.0 | $-752 | Watch |
| 2 | XAGUSD | RSI momentum flip | 120m · ATR 14×2 · SL 1.5 ATR · 1.25R · fixed | $428 | $-762 | 0.68 | 37% | 1.15 | $938 | 1.1 | $-1,132 | Watch |
| 3 | XAGUSD | Supertrend flip | 120m · ATR 14×2 · SL 1.5 ATR · 1.25R · fixed | $934 | $-1,424 | 0.60 | 37% | 1.03 | $1,665 | 1.7 | $-1,939 | Watch |
| 4 | XAGUSD | EMA20 pullback reclaim | 60m · ATR 10×4 · SL 2.25 ATR · 2.5R · fixed | $273 | $-1,415 | 0.71 | 38% | 1.19 | $1,993 | 2.6 | $-1,923 | Watch |
| 5 | XAGUSD | Dual Supertrend alignment | 120m · ATR 7×4 · SL 2.25 ATR · 2.5R · fixed | $50 | $211 | 1.52 | 56% | 1.21 | $354 | 0.5 | $145 | Watch |
| 6 | XAGUSD | EMA50 trend flip | 120m · ATR 14×2 · SL 1.5 ATR · 1.25R · fixed | $15 | $-803 | 0.56 | 35% | 1.05 | $1,103 | 0.8 | $-1,125 | Watch |
| 7 | XAGUSD | H4 aligned flip | 60m · ATR 7×4 · SL 1.5 ATR · 1.25R · fixed | $469 | $-243 | 0.73 | 37% | 1.25 | $577 | 0.4 | $-124 | Watch |
| 8 | XAGUSD | Range expansion continuation | 120m · ATR 7×2 · SL 2.25 ATR · 2.5R · fixed | $967 | $597 | 1.25 | 48% | 1.33 | $971 | 2.5 | $308 | Watch |
| 9 | XAGUSD | Donchian20 continuation | 30m · ATR 14×4 · SL 1.5 ATR · 2.5R · trail | $1,894 | $-1,487 | 0.86 | 34% | 1.71 | $2,345 | 3.5 | $-926 | Watch |
| 10 | XAGUSD | Opening range breakout | 120m · ATR 10×2 · SL 2.25 ATR · 1.25R · trail | $319 | $-385 | 0.91 | 46% | 1.08 | $1,171 | 3.3 | $-927 | Watch |

### NDX100

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | NDX100 | ADX22 strength flip | 60m · ATR 14×4 · SL 1.5 ATR · 1.25R · fixed | $1,768 | $-740 | 0.63 | 39% | 0.96 | $878 | 0.7 | $-747 | Watch |
| 2 | NDX100 | RSI momentum flip | 120m · ATR 7×2 · SL 1.5 ATR · 1.25R · fixed | $1,496 | $695 | 1.38 | 54% | 1.18 | $552 | 1.2 | $582 | Pass |
| 3 | NDX100 | Supertrend flip | 60m · ATR 14×4 · SL 1.5 ATR · 1.75R · fixed | $2,127 | $-373 | 0.90 | 41% | 1.29 | $684 | 1.5 | $-390 | Watch |
| 4 | NDX100 | H4 aligned flip | 60m · ATR 7×2 · SL 1.5 ATR · 1.75R · trail | $3,130 | $-113 | 0.97 | 40% | 1.49 | $1,019 | 1.6 | $-135 | Watch |
| 5 | NDX100 | Dual Supertrend alignment | 120m · ATR 7×2 · SL 1.5 ATR · 1.75R · fixed | $1,231 | $734 | 1.36 | 51% | 1.28 | $768 | 1.4 | $540 | Pass |
| 6 | NDX100 | EMA50 trend flip | 60m · ATR 10×3 · SL 2.25 ATR · 1.25R · trail | $969 | $1,096 | 1.58 | 57% | 1.18 | $569 | 1.5 | $1,076 | Pass |
| 7 | NDX100 | Donchian20 continuation | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail | $3,844 | $-131 | 0.99 | 36% | 1.77 | $1,711 | 4.6 | $-278 | Watch |
| 8 | NDX100 | Opening range breakout | 60m · ATR 7×4 · SL 1.5 ATR · 1.75R · trail | $1,982 | $-2,623 | 0.77 | 37% | 1.32 | $3,482 | 3.7 | $-2,918 | Watch |
| 9 | NDX100 | Range expansion continuation | 30m · ATR 14×2 · SL 2.25 ATR · 1.25R · trail | $3,985 | $-1,302 | 0.88 | 34% | 1.71 | $2,325 | 4.7 | $-1,406 | Watch |
| 10 | NDX100 | EMA20 pullback reclaim | 15m · ATR 10×4 · SL 2.25 ATR · 1.75R · trail | $4,850 | $-156 | 0.99 | 34% | 1.92 | $1,974 | 4.7 | $-520 | Watch |

### SPX500

| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | M1 DD | Trades/wk | Stressed net | Gate |
|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 | SPX500 | ADX22 strength flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,040 | $501 | 1.27 | 48% | 1.36 | $685 | 1.2 | $440 | Pass |
| 2 | SPX500 | RSI momentum flip | 60m · ATR 10×2 · SL 2.25 ATR · 2.5R · trail | $2,054 | $-1,327 | 0.74 | 40% | 1.11 | $1,898 | 2.2 | $-1,453 | Watch |
| 3 | SPX500 | Supertrend flip | 120m · ATR 10×2 · SL 1.5 ATR · 1.75R · fixed | $1,403 | $446 | 1.13 | 47% | 1.26 | $520 | 2.1 | $344 | Pass |
| 4 | SPX500 | EMA50 trend flip | 30m · ATR 14×3 · SL 2.25 ATR · 2.5R · trail | $2,666 | $-683 | 0.88 | 39% | 1.35 | $1,585 | 2.1 | $-781 | Watch |
| 5 | SPX500 | Dual Supertrend alignment | 30m · ATR 14×4 · SL 2.25 ATR · 1.75R · fixed | $1,988 | $-41 | 0.99 | 42% | 1.37 | $1,539 | 2.6 | $-154 | Watch |
| 6 | SPX500 | EMA20 pullback reclaim | 30m · ATR 10×2 · SL 2.25 ATR · 2.5R · fixed | $2,440 | $-2,317 | 0.76 | 32% | 1.62 | $3,187 | 3.5 | $-2,938 | Watch |
| 7 | SPX500 | H4 aligned flip | 120m · ATR 7×2 · SL 1.5 ATR · 1.25R · fixed | $584 | $798 | 1.97 | 61% | 1.25 | $266 | 0.7 | $746 | Watch |
| 8 | SPX500 | Donchian20 continuation | 30m · ATR 7×2 · SL 2.25 ATR · 2.5R · fixed | $1,762 | $-63 | 1.00 | 35% | 1.84 | $2,371 | 4.6 | $-574 | Watch |
| 9 | SPX500 | Range expansion continuation | 120m · ATR 14×3 · SL 2.25 ATR · 1.25R · trail | $239 | $-1,711 | 0.61 | 43% | 0.80 | $2,450 | 2.6 | $-1,819 | Watch |
| 10 | SPX500 | Opening range breakout | 60m · ATR 10×3 · SL 1.5 ATR · 2.5R · trail | $752 | $-2,393 | 0.79 | 34% | 1.55 | $3,762 | 3.5 | $-2,540 | Watch |

## Reproduce

Run `python3 scripts/run-supertrend-matrix.py` from the repo root. The frozen ranks, audited ledgers and separate full screening grid are saved beside this report.

The matrix uses independent OHLC execution. It does not include program-specific news restrictions, swaps, real tick paths or portfolio overlap. See [the test plan](supertrend-research-plan.md).
