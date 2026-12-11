#!/usr/bin/env python3
"""Audit locally exported FundingPips MT5 M1 CSVs without filling gaps."""

import argparse
import csv
import json
from datetime import datetime, timezone
from pathlib import Path


SYMBOLS = ("BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500")


def inspect(path: Path) -> dict:
    rows = 0
    first = last = None
    first_text = last_text = ""
    previous = None
    duplicate_or_reversed = 0
    invalid_ohlc = 0
    off_grid = 0
    gap_count = 0
    gap_minutes = 0
    largest_gaps = []
    spread_min = spread_max = None
    with path.open(newline="") as stream:
        reader = csv.DictReader(stream)
        for row in reader:
            ts = int(row["server_time_raw"])
            o, h, l, c = (float(row[name]) for name in ("open", "high", "low", "close"))
            spread = int(row["spread_points"])
            if first is None:
                first, first_text = ts, row["server_time_text"]
            last, last_text = ts, row["server_time_text"]
            rows += 1
            if ts % 60:
                off_grid += 1
            if previous is not None:
                delta = ts - previous
                if delta <= 0:
                    duplicate_or_reversed += 1
                elif delta > 60:
                    gap_count += 1
                    gap_minutes += delta // 60 - 1
                    largest_gaps.append((delta // 60 - 1, previous, ts))
                    largest_gaps.sort(reverse=True)
                    del largest_gaps[10:]
            previous = ts
            if l <= 0 or h < max(o, c) or l > min(o, c):
                invalid_ohlc += 1
            spread_min = spread if spread_min is None else min(spread_min, spread)
            spread_max = spread if spread_max is None else max(spread_max, spread)
    return {
        "rows": rows,
        "first_server_time": first_text,
        "last_server_time": last_text,
        "first_server_time_raw": first,
        "last_server_time_raw": last,
        "duplicate_or_reversed_timestamps": duplicate_or_reversed,
        "invalid_ohlc": invalid_ohlc,
        "off_minute_grid": off_grid,
        "intervals_over_one_minute": gap_count,
        "minutes_without_bars_including_closed_sessions": gap_minutes,
        "largest_intervals": [
            {"minutes_without_bars": size, "before_raw": before, "after_raw": after}
            for size, before, after in largest_gaps
        ],
        "spread_points_min": spread_min,
        "spread_points_max": spread_max,
        "bytes": path.stat().st_size,
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    base = args.directory
    status_path = base / "fundingpips_m1_export_status.csv"
    with status_path.open(newline="") as stream:
        statuses = list(csv.DictReader(stream))
    summary = {
        "source": "FundingPips-SIM1 MetaTrader 5 CopyRates(PERIOD_M1)",
        "timestamp_basis": "MT5 broker server clock; UTC conversion not assumed",
        "audited_at_utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "symbols": {},
    }
    tail_path = base / "fundingpips_m1_tail_status.csv"
    if tail_path.exists():
        with tail_path.open(newline="") as stream:
            tails = list(csv.DictReader(stream))
    else:
        tails = []
    for symbol in SYMBOLS:
        path = base / f"fundingpips_m1_{symbol}.csv"
        selected = [row for row in statuses if row["symbol"] == symbol]
        metrics = inspect(path)
        metrics["monthly_blocks"] = len(selected)
        metrics["monthly_blocks_ok"] = sum(row["status"] == "OK" for row in selected)
        metrics["monthly_blocks_failed"] = [row for row in selected if row["status"] != "OK"]
        metrics["monthly_count_sum"] = sum(int(row["bars"]) for row in selected if row["status"] == "OK")
        selected_tails = [row for row in tails if row["symbol"] == symbol]
        metrics["tail_status"] = [row["status"] for row in selected_tails]
        metrics["tail_count_sum"] = sum(int(row["bars"]) for row in selected_tails if row["status"] == "OK")
        metrics["row_count_matches_export_logs"] = (
            metrics["rows"] == metrics["monthly_count_sum"] + metrics["tail_count_sum"]
        )
        summary["symbols"][symbol] = metrics
    text = json.dumps(summary, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(text)
    print(text)


if __name__ == "__main__":
    main()
