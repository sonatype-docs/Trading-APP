#!/usr/bin/env python3
"""Render the cross-fold and holdout equity curves from the archived trade ledgers."""
import argparse
from datetime import datetime, timezone
import gzip
import json
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.dates as mdates
import matplotlib.pyplot as plt
from matplotlib.ticker import StrMethodFormatter

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "reports"
SERIES = [
    ("NDX100", 4, "NDX100 RSI flip", "#2465a4"),
    ("NDX100", 1, "NDX100 EMA50 flip", "#754c97"),
    ("XAUUSD", 7, "XAUUSD Donchian20", "#16846b"),
    ("SPX500", 3, "SPX500 ADX flip", "#ba6c27"),
]

def time(date):
    return datetime.fromisoformat(date).replace(tzinfo=timezone.utc)

def curve(row, folds, start, end):
    timestamps, equity, current = [start], [0.], 0.
    for fold in folds:
        for leg in row["ledger"][fold]:
            current += leg[6]
            timestamps.append(datetime.fromtimestamp(leg[1]*60, timezone.utc))
            equity.append(current)
    return [*timestamps, end], [*equity, current]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=REPORTS/"supertrend-equity.png")
    args = parser.parse_args()
    with gzip.open(REPORTS/"supertrend-audited-ledgers.json.gz", "rt") as f:
        data=json.load(f)
    start, validation, holdout, end=map(time,data["dates"])
    fig,(ax,bx)=plt.subplots(2,1,figsize=(11,7),layout="constrained")
    fig.suptitle("FundingPips Supertrend finalists", fontsize=17, fontweight="bold")
    for symbol,family,label,color in SERIES:
        row=next(row for row in data["rows"] if row["symbol"]==symbol and row["params"][0]==family)
        xs,ys=curve(row,("train","validation","holdout"),start,end)
        ax.step(xs,ys,where="post",label=label,linewidth=1.7,color=color)
        xs,ys=curve(row,("holdout",),holdout,end)
        bx.step(xs,ys,where="post",label=label,linewidth=1.7,color=color)
    ax.axvspan(validation,holdout,color="#dcebfa",alpha=.45,lw=0)
    ax.axvspan(holdout,end,color="#d7f3eb",alpha=.5,lw=0)
    ax.axvline(validation,color="#8096a9",linewidth=.9)
    ax.axvline(holdout,color="#8096a9",linewidth=.9)
    ax.set_title("Full test • validation shaded blue, holdout green", loc="left", fontsize=12)
    ax.legend(loc="upper left", ncols=2, frameon=False, fontsize=9)
    ax.xaxis.set_major_locator(mdates.YearLocator())
    ax.xaxis.set_major_formatter(mdates.DateFormatter("%Y"))
    bx.set_title("Holdout only • starts at zero",loc="left",fontsize=12)
    bx.xaxis.set_major_locator(mdates.MonthLocator(interval=2))
    bx.xaxis.set_major_formatter(mdates.DateFormatter("%b %Y"))
    for axis,(left,right) in zip((ax,bx),((start,end),(holdout,end))):
        axis.set_xlim(left,right)
        axis.axhline(0,color="#6b7384",linewidth=.8)
        axis.grid(axis="y",alpha=.25)
        axis.yaxis.set_major_formatter(StrMethodFormatter("${x:,.0f}"))
        axis.set_ylabel("Closed cash P&L")
        axis.spines[["right","top"]].set_visible(False)
    bx.set_xlabel("UTC exit time  ·  Fixed $100 nominal initial risk per trade")
    fig.savefig(args.output,dpi=175)

if __name__ == "__main__":
    main()
