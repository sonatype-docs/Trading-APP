#!/usr/bin/env python3
"""Pack audited FundingPips MT5 CSVs with empirically checked UTC conversion.

The old server history is UTC+3 year round through October 2025. Since the
November 2025 weekend it is UTC+2 winter / UTC+3 on US DST dates. This was
independently matched against Binance BTC returns on both sides of the switch.
No candle or price is synthesized.
"""

import csv
import gzip
import json
import struct
from datetime import datetime, timezone
from functools import lru_cache
from pathlib import Path
from zoneinfo import ZoneInfo


BASE = Path(__file__).resolve().parents[1] / "local-data/fundingpips-sim1-m1"
SYMBOLS = ("BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500")
SCALE = 1000
NY = ZoneInfo("America/New_York")
FIRST_SEASONAL_SERVER_HOUR = int(datetime(2025, 11, 2, tzinfo=timezone.utc).timestamp()) // 3600
ROW = struct.Struct(">qiiiiiii")  # UTC ms, OHLC x1000, tick volume, spread points, real volume
HEADER = struct.Struct(">4siiqq")  # magic, row count, price scale, first UTC ms, last UTC ms


@lru_cache(maxsize=80_000)
def server_offset_hours(server_hour: int) -> int:
    if server_hour < FIRST_SEASONAL_SERVER_HOUR:
        return 3
    # The winter candidate is sufficient to determine the New York DST state.
    candidate_utc = server_hour * 3600 - 2 * 3600
    return 3 if datetime.fromtimestamp(candidate_utc, timezone.utc).astimezone(NY).dst().total_seconds() else 2


def broker_to_utc_ms(server_raw: int) -> int:
    return (server_raw - server_offset_hours(server_raw // 3600) * 3600) * 1000


def scaled(text: str) -> int:
    whole, dot, fraction = text.partition(".")
    if not dot:
        return int(whole) * SCALE
    if len(fraction) > 3 and any(x != "0" for x in fraction[3:]):
        raise ValueError(f"Source price exceeds 0.001 precision: {text}")
    sign = -1 if whole.startswith("-") else 1
    return int(whole) * SCALE + sign * int((fraction[:3] + "000")[:3])


def main() -> None:
    coverage = json.loads((BASE / "coverage.json").read_text())
    output = BASE / "packed"
    output.mkdir(exist_ok=True)
    manifest = {"source": "FundingPips-SIM1 MT5 CopyRates M1", "price_scale": SCALE,
                "time_conversion": "UTC+3 through October 2025; then UTC+2 winter / UTC+3 US DST; empirically checked against BTC spot returns",
                "symbols": {}}
    for symbol in SYMBOLS:
        expected = coverage["symbols"][symbol]["rows"]
        expected_first = broker_to_utc_ms(coverage["symbols"][symbol]["first_server_time_raw"])
        expected_last = broker_to_utc_ms(coverage["symbols"][symbol]["last_server_time_raw"])
        first = last = previous = 0
        count = 0
        path = output / f"{symbol}.fpm1.gz"
        with gzip.open(BASE / f"{symbol}.csv.gz", "rt", newline="") as source, gzip.open(path, "wb", compresslevel=1) as target:
            target.write(HEADER.pack(b"FPM1", expected, SCALE, expected_first, expected_last))
            for row in csv.DictReader(source):
                utc_ms = broker_to_utc_ms(int(row["server_time_raw"]))
                if previous and utc_ms <= previous:
                    raise ValueError(f"{symbol}: converted timestamps overlap at row {count + 1}")
                if not first:
                    first = utc_ms
                last = previous = utc_ms
                values = [scaled(row[key]) for key in ("open", "high", "low", "close")]
                target.write(ROW.pack(utc_ms, *values, int(row["tick_volume"]),
                                      int(row["spread_points"]), int(row["real_volume"])))
                count += 1
        if count != expected or first != expected_first or last != expected_last:
            raise ValueError(f"{symbol}: packed range/count differs from the source audit")
        manifest["symbols"][symbol] = {"rows": count, "first_utc_ms": first, "last_utc_ms": last,
                                        "file": path.name, "bytes": path.stat().st_size}
        print(symbol, count, first, last, path.stat().st_size, flush=True)
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")


if __name__ == "__main__":
    main()
