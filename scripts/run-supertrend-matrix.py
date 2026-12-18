#!/usr/bin/env python3
"""Build, screen, freeze rankings, and audit FundingPips Supertrend presets."""
import datetime as dt
import gzip
import json
import math
import os
from pathlib import Path
import subprocess
import tempfile
from concurrent.futures import ThreadPoolExecutor

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "reports"
DATA = ROOT / "local-data/fundingpips-sim1-m1/packed"
FAMILIES = [
    "Supertrend flip", "EMA50 trend flip", "H4 aligned flip", "ADX22 strength flip", "RSI momentum flip",
    "Dual Supertrend alignment", "EMA20 pullback reclaim", "Donchian20 continuation",
    "Range expansion continuation", "Opening range breakout"
]
COSTS = {
    "BTCUSD": (.01, 20., 0., .0002), "XAUUSD": (.01, .20, .05, 0.),
    "XAGUSD": (.001, .029, .001, 0.), "NDX100": (.01, 1.5, 0., 0.), "SPX500": (.01, .5, 0., 0.)
}
RESEARCH_DATES = ["2021-12-11", "2024-12-01", "2025-12-01", "2026-12-01"]
STOPS = [1.5, 2.25]
TARGETS = [1.25, 1.75, 2.5]
DAILY_CAPS = [1, 2, 3]

def stamp(day):
    return str(int(dt.datetime.fromisoformat(day).replace(tzinfo=dt.timezone.utc).timestamp() // 60))

def metrics(fields):
    n, wins, losses, net, gain, loss, dd, mark, timed, streak, months = map(float, fields)
    return dict(trades=int(n), wins=int(wins), losses=int(losses), net=net, gross_win=gain, gross_loss=loss,
                cash_wr=wins/n if n else 0., pf=gain/loss if loss else (99. if gain else 0.),
                payoff=(gain/wins)/(loss/losses) if wins and losses else 0.,
                closed_dd=dd, m1_dd=mark, timed=int(timed), loss_streak=int(streak), positive_months=int(months))

def status(train, val):
    if (train["trades"] >= 90 and train["net"] > 0 and train["pf"] >= 1.05 and
        val["trades"] >= 35 and val["net"] > 0 and val["pf"] >= 1.10 and val["cash_wr"] >= .36 and
        val["payoff"] >= 1.10 and val["positive_months"] >= 6 and val["m1_dd"] <= 2000):
        return 2
    if train["net"] > 0 and val["net"] > 0 and val["trades"] >= 20:
        return 1
    return 0

def score(v):
    return (.40*math.log(max(.01,min(4.,v["pf"]))) +
            .30*math.copysign(math.log1p(abs(v["net"])/max(100.,v["m1_dd"])),v["net"]) +
            .15*(v["cash_wr"]-.4)/.2 + .15*math.log(max(.05,min(4.,v["payoff"]))))

def parse(symbol, line):
    f = line.split()
    p = list(map(int, f[:7]))
    a, b = metrics(f[7:18]), metrics(f[18:29])
    return dict(symbol=symbol, params=p, family=FAMILIES[p[0]], train=a, validation=b, tier=status(a,b), score=score(b))

def rank(row):
    return (-row["tier"], -row["score"], -row["validation"]["trades"], row["symbol"], row["params"])

def diversified(rows, limit, key):
    chosen, seen = [], set()
    for tier in (2, 1, 0):
        group = [row for row in rows if row["tier"] == tier]
        for row in group:
            identity = key(row)
            if identity not in seen:
                chosen.append(row)
                seen.add(identity)
                if len(chosen) == limit:
                    return chosen
    return chosen

def argv(binary, symbol, mode, requests="", cap=1):
    return [str(binary), str(DATA / f"{symbol}.fpm1.gz"), *map(str,COSTS[symbol]),
            *map(stamp,RESEARCH_DATES), mode, str(requests), str(cap)]

def compile_engine(binary):
    args = ["clang++", "-std=c++17", "-O3", "-Wall", "-Wextra"]
    if os.uname().sysname == "Darwin":
        sdk = subprocess.check_output(["xcrun","--show-sdk-path"], text=True).strip()
        inc = Path(sdk) / "usr/include/c++/v1"
        if inc.exists():
            args += ["-isysroot", sdk, "-isystem", str(inc)]
    subprocess.run([*args, str(ROOT/"scripts/supertrend-matrix.cpp"), "-lz", "-o", str(binary)], check=True)

def run_screen(binary, symbol, cap):
    result = subprocess.run(argv(binary,symbol,"screen",cap=cap), check=True, text=True, capture_output=True)
    rows = [parse(symbol,line) for line in result.stdout.splitlines()]
    for row in rows:
        row["cap"] = cap
    if len(rows) != 2160 or len({tuple(row["params"]) for row in rows}) != len(rows):
        raise RuntimeError(f"{symbol} matrix incomplete: {len(rows)}")
    print(f"{symbol} cap {cap}: screened {len(rows):,} presets, {sum(r['tier']==2 for r in rows)} qualified", flush=True)
    return rows

def run_audit(binary, directory, symbol, requests):
    path = directory / f"{symbol}.requests"
    path.write_text("".join(" ".join(map(str,row["params"]))+f" {row['cap']}\n" for row in requests))
    out = subprocess.check_output(argv(binary,symbol,"audit",path),text=True)
    results = {}
    for line in out.splitlines():
        f=line.split()
        if f[0]=="S":
            preset=tuple(map(int,f[1:8]))+(int(f[8]),)
            phase=("train","validation","holdout","stress")[int(f[9])]
            result=metrics(f[10:])
            legs=[]
            results.setdefault(preset,{})[phase]=(result,legs)
        elif f[0]=="T":
            legs.append([*map(int,f[1:4]),*map(float,f[4:8]),f[8]])
        else:
            raise RuntimeError(f"Unknown audit output {f[0]}")
    for row in requests:
        phases=results[tuple(row["params"])+(row["cap"],)]
        for phase,(stat,ledger) in phases.items():
            if phase in ("train","validation") and stat != row[phase]:
                raise RuntimeError(f"{symbol} rank/ledger rerun mismatch")
            if phase!="stress":
                if len(ledger)!=stat["trades"] or abs(sum(trade[6] for trade in ledger)-stat["net"])>1e-5:
                    raise RuntimeError(f"{symbol} unreconciled ledger")
                if any(a[1]>=b[0] for a,b in zip(ledger,ledger[1:])):
                    raise RuntimeError(f"{symbol} overlapping positions")
        row["holdout"]=phases["holdout"][0]
        row["stress"]=phases["stress"][0]
        row["ledger"]={phase:ledger for phase,(_,ledger) in phases.items() if phase!="stress"}

def passes(row):
    h,s = row["holdout"],row["stress"]
    return (row["tier"] == 2 and h["trades"]>=35 and h["net"]>0 and h["pf"]>=1.10 and
            h["cash_wr"]>=.36 and h["payoff"]>=1.10 and h["m1_dd"]<=2000 and
            h["positive_months"]>=6 and s["net"]>0)

def compact_preset(row):
    _,tf,atr,factor,stop,target,trail=row["params"]
    return f"{tf}m · ATR {atr}×{factor} · SL {STOPS[stop]:g} ATR · {TARGETS[target]:g}R · {'trail' if trail else 'fixed'} · cap {row['cap']}/day"

def row_line(row, label):
    v,h,s=row["validation"],row["holdout"],row["stress"]
    return (f"| {label} | {row['symbol']} | {row['family']} | {compact_preset(row)} | "
            f"${v['net']:,.0f} | ${h['net']:,.0f} | {h['pf']:.2f} | {h['cash_wr']:.0%} | "
            f"{h['payoff']:.2f} | ${h['m1_dd']:,.0f} | {h['trades']/52.14:.1f} | "
            f"${s['net']:,.0f} | {'Pass' if passes(row) else 'Watch'} |")

def full_metrics(row):
    trades=[trade for phase in ("train","validation","holdout") for trade in row["ledger"][phase]]
    wins=[trade[6] for trade in trades if trade[6]>0]
    losses=[trade[6] for trade in trades if trade[6]<0]
    equity=peak=drawdown=0.0
    for trade in trades:
        equity+=trade[6]
        peak=max(peak,equity)
        drawdown=max(drawdown,peak-equity)
    weeks=(dt.date.fromisoformat(RESEARCH_DATES[3])-dt.date.fromisoformat(RESEARCH_DATES[0])).days/7
    return dict(trades=len(trades),trades_week=len(trades)/weeks,net=sum(t[6] for t in trades),
                pf=sum(wins)/-sum(losses) if losses else 99.,wr=len(wins)/len(trades) if trades else 0.,dd=drawdown)

def write_report(top, per_symbol, frozen, rows):
    candidate=next((row for row in frozen if passes(row)),None)
    header = ("| Rank | Ticker | Rule | Preset | Val net | Holdout net | Holdout PF | Cash WR | Payoff | "
              "M1 DD | Holdout trades/wk | Stressed net | Gate |\n"
              "|---:|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---|")
    lines=["# FundingPips Supertrend matrix","",
           f"Tested **{len(rows):,}** combinations across five tickers with historical FundingPips M1 execution. "
           "Rank is frozen by training and validation before the holdout and cost stress. All amounts use USD and $100 nominal risk per trade.",
           "", "## First frozen candidate to pass holdout", ""]
    if candidate:
        lines.append(f"**{candidate['symbol']} · {candidate['family']}** — {compact_preset(candidate)}. "
                     f"Global rank among audited presets: {frozen.index(candidate)+1}.")
    else:
        lines.append("No audited preset passed all research gates.")
    lines.extend(["","## Global top ten by frozen rank","",header,*[row_line(row,i+1) for i,row in enumerate(top)],
                  "", "## Full-range audited results for holdout and stress passes", "",
                  "Five-year figures combine the three isolated chronological folds. Drawdown is closed-equity peak-to-trough. "
                  "These are separate single-ticker runs at fixed $100 initial risk per trade; they are not a combined portfolio result.", "",
                  "| Ticker | Rule | Preset | Trades | Trades/week | 5y net | 5y PF | 5y WR | Closed DD | Holdout net | Holdout PF | Holdout M1 DD |",
                  "|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|"])
    passed=sorted((row for row in frozen if passes(row)),key=lambda row:(-full_metrics(row)["net"],-row["score"]))
    for row in passed:
        m=full_metrics(row); h=row["holdout"]
        lines.append(f"| {row['symbol']} | {row['family']} | {compact_preset(row)} | {m['trades']:,} | {m['trades_week']:.1f} | ${m['net']:,.0f} | {m['pf']:.2f} | {m['wr']:.1%} | ${m['dd']:,.0f} | ${h['net']:,.0f} | {h['pf']:.2f} | ${h['m1_dd']:,.0f} |")
    lines.extend([
                  "", "## Presets that passed holdout and cost stress", "",
                  "Ranks below refer to the full frozen audit set. They preserve the pre-holdout order.", "",
                  header, *[row_line(row, i+1) for i,row in enumerate(frozen) if passes(row)],
                  "", "## Per-ticker shortlists", "",
                  "Each ticker has up to ten distinct rule families ranked by validation qualification and score. "
                  "The holdout gate uses 35 trades, positive net, PF ≥ 1.10, cash WR ≥ 36%, payoff ≥ 1.10, six positive months, "
                  "M1 drawdown ≤ 20R and positive stressed net.",""])
    for symbol, picks in per_symbol.items():
        lines.extend([f"### {symbol}","",header,*[row_line(row,i+1) for i,row in enumerate(picks)],""])
    lines.extend(["## Reproduce", "", "Run `python3 scripts/run-supertrend-matrix.py` from the repo root. "
                  "The frozen ranks, audited ledgers and separate full screening grid are saved beside this report.",
                  "", "The matrix uses independent OHLC execution. It does not include program-specific news restrictions, "
                  "swaps, real tick paths or portfolio overlap. See [the test plan](supertrend-research-plan.md)."])
    (REPORTS/"supertrend-results.md").write_text("\n".join(lines)+"\n")

def main():
    with tempfile.TemporaryDirectory() as tmp:
        directory=Path(tmp); binary=directory/"supertrend-matrix"
        compile_engine(binary)
        jobs=[(symbol,cap) for cap in DAILY_CAPS for symbol in COSTS]
        with ThreadPoolExecutor(max_workers=3) as executor:
            rows=sorted([row for rs in executor.map(lambda job: run_screen(binary,*job), jobs) for row in rs],key=rank)
        top=diversified(rows,10,lambda row:(row["symbol"],row["params"][0]))
        per={s:diversified([row for row in rows if row["symbol"]==s],10,lambda row:row["params"][0]) for s in COSTS}
        def key(row):
            return row["symbol"],tuple(row["params"]),row["cap"]
        frozen=sorted({key(row):row for picks in [top,*per.values()] for row in picks}.values(),key=rank)
        (REPORTS/"supertrend-frozen-ranks.json").write_text(json.dumps({
            "dates":RESEARCH_DATES, "global":[key(row) for row in top],
            "by_ticker":{s:[key(row) for row in picks] for s,picks in per.items()},
            "audit":[key(row) for row in frozen]},indent=2)+"\n")
        with gzip.open(REPORTS/"supertrend-matrix.json.gz","wt") as f:
            json.dump({"dates":RESEARCH_DATES,"costs":COSTS,"rows":rows},f,separators=(",",":"))
        print(f"Frozen {len(frozen)} unique presets before holdout",flush=True)
        with ThreadPoolExecutor(max_workers=3) as executor:
            list(executor.map(lambda s: run_audit(binary,directory,s,[r for r in frozen if r["symbol"]==s]),COSTS))
        with gzip.open(REPORTS/"supertrend-audited-ledgers.json.gz","wt") as f:
            json.dump({"dates":RESEARCH_DATES,"rows":frozen},f,separators=(",",":"))
        (REPORTS/"supertrend-mobile-shortlist.json").write_text(json.dumps({
            "dates": RESEARCH_DATES,
            "rows": [{k:v for k,v in row.items() if k!="ledger"} for row in frozen]
        }, separators=(",",":"))+"\n")
        write_report(top,per,frozen,rows)
        print(f"Verified {len(frozen)} detailed ledgers, {sum(map(passes,frozen))} passed holdout and stress",flush=True)

if __name__ == "__main__":
    main()
