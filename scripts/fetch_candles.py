"""Download, check and normalize the BTCUSDT 1m spot dataset."""
import argparse
import calendar
from concurrent.futures import ThreadPoolExecutor
import csv
from datetime import datetime, timedelta, timezone
from decimal import Decimal
import gzip
from hashlib import sha256
import io
import json
from pathlib import Path
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import urlopen
from zipfile import ZipFile

ARCHIVE = 'https://data.binance.vision/data/spot'
API = 'https://data-api.binance.vision/api/v3/klines'
MINUTE = 60_000
HEADER = ('open_time_ms', 'open', 'high', 'low', 'close', 'volume_btc',
          'close_time_ms', 'quote_volume_usdt', 'trade_count',
          'taker_buy_volume_btc', 'taker_buy_quote_volume_usdt', 'ignore')


def utc(ms):
    return datetime.fromtimestamp(ms / 1000, timezone.utc).isoformat().replace('+00:00', 'Z')


def millis(dt):
    return int(dt.timestamp()) * 1000


def request(url):
    for attempt in range(5):
        try:
            with urlopen(url, timeout=22) as response:
                return response.read()
        except HTTPError as error:
            if error.code in (403, 404) or (400 <= error.code < 500 and error.code != 429):
                raise
            time.sleep(2 ** attempt)
            failure = error
        except OSError as error:
            time.sleep(2 ** attempt)
            failure = error
    raise failure


def load_archive(url, cache):
    path = cache / url.rsplit('/', 1)[1]
    check = path.with_suffix('.zip.CHECKSUM')
    if not check.exists():
        check.write_bytes(request(url + '.CHECKSUM'))
    expected = check.read_text().split()[0]
    raw = path.read_bytes() if path.exists() else None
    if raw is None or sha256(raw).hexdigest() != expected:
        raw = request(url)
        if sha256(raw).hexdigest() != expected:
            raise ValueError(f'Checksum mismatch: {url}')
        path.write_bytes(raw)
    with ZipFile(io.BytesIO(raw)) as archive:
        member, = archive.namelist()
        with archive.open(member) as rows:
            return list(csv.reader(io.TextIOWrapper(rows, encoding='utf-8')))


def load_part(part, cache):
    tag, kind, first, last = part
    if kind:
        url = f'{ARCHIVE}/{kind}/klines/BTCUSDT/1m/BTCUSDT-1m-{tag}.zip'
        try:
            return load_archive(url, cache), url
        except HTTPError as error:
            if error.code not in (403, 404):
                raise
    rows = []
    for cursor in range(first, last, 1000 * MINUTE):
        query = urlencode(dict(symbol='BTCUSDT', interval='1m', startTime=cursor,
                               endTime=min(last, cursor + 1000 * MINUTE) - 1, limit=1000))
        rows.extend(json.loads(request(f'{API}?{query}')))
    return rows, API


def parts(start, end):
    first = start
    today = end.replace(hour=0, minute=0, second=0, microsecond=0)
    while first < end:
        month_end = first.replace(day=1, hour=0, minute=0) + timedelta(
            days=calendar.monthrange(first.year, first.month)[1])
        if month_end <= today:
            last = month_end
            tag, kind = first.strftime('%Y-%m'), 'monthly'
        elif first < today:
            last = first.replace(hour=0, minute=0) + timedelta(days=1)
            tag, kind = first.strftime('%Y-%m-%d'), 'daily'
        else:
            last = end
            tag, kind = 'latest', None
        yield tag, kind, millis(first), millis(last)
        first = last


def normalized(ts):
    timestamp = int(ts)
    return timestamp // 1000 if timestamp >= 10**15 else timestamp


def make_dataset(start, end, output, dashboard, cache):
    jobs = list(parts(start, end))
    start_ms, end_ms = millis(start), millis(end)
    gaps, sources, hourly, early_closes = [], [], [], []
    expected = start_ms
    count = duplicates = 0
    previous = None
    dataset_path = output / 'BTCUSDT_1m_Binance_Spot.csv.gz'
    with dataset_path.open('wb') as raw, gzip.GzipFile(fileobj=raw, mode='wb', compresslevel=4, mtime=0) as zipped, \
            io.TextIOWrapper(zipped, encoding='utf-8', newline='') as handle, ThreadPoolExecutor(max_workers=12) as pool:
        writer = csv.writer(handle, lineterminator='\n')
        writer.writerow(HEADER)
        futures = [pool.submit(load_part, job, cache) for job in jobs]
        for (tag, _, first, last), future in zip(jobs, futures):
            rows, source = future.result()
            part_count = 0
            for row in rows:
                timestamp, close_time = normalized(row[0]), normalized(row[6])
                if not first <= timestamp < last:
                    continue
                row[0], row[6] = timestamp, close_time
                if timestamp < expected:
                    if row != previous:
                        raise ValueError(f'Conflicting or out-of-order candle at {utc(timestamp)}')
                    duplicates += 1
                    continue
                if timestamp % MINUTE or not timestamp <= close_time < timestamp + MINUTE:
                    raise ValueError(f'Candle timestamp alignment at {utc(timestamp)}')
                if close_time < timestamp + MINUTE - 1:
                    early_closes.append([timestamp, close_time])
                opening, high, low, close, volume = map(Decimal, row[1:6])
                if not (0 < low <= min(opening, close) <= max(opening, close) <= high and volume >= 0):
                    raise ValueError(f'Invalid OHLCV at {utc(timestamp)}')
                if timestamp > expected:
                    gaps.append([expected, timestamp, (timestamp - expected) // MINUTE])
                expected, previous = timestamp + MINUTE, row
                writer.writerow(row)
                count += 1
                part_count += 1
                hour = timestamp - timestamp % 3_600_000
                o, h, l, c, v = map(float, (opening, high, low, close, volume))
                if not hourly or hourly[-1][0] != hour:
                    hourly.append([hour, o, h, l, c, v, 1])
                else:
                    candle = hourly[-1]
                    candle[2] = max(candle[2], h)
                    candle[3] = min(candle[3], l)
                    candle[4] = c
                    candle[5] += v
                    candle[6] += 1
            sources.append({'part': tag, 'url': source, 'rows': part_count})
            print(f'{tag}: {part_count:,} rows ({count:,} total)', flush=True)
    if expected < end_ms:
        gaps.append([expected, end_ms, (end_ms - expected) // MINUTE])
    missing = sum(gap[2] for gap in gaps)
    total = (end_ms - start_ms) // MINUTE
    assert count + missing == total
    metadata = dict(symbol='BTCUSDT', exchange='Binance Spot', interval='1m', start=start_ms,
                    end=end_ms, rows=count, expected=total, missing=missing, duplicates=duplicates,
                    last=previous[0], gaps=gaps, early_closes=early_closes, sources=sources, columns=HEADER)
    (dashboard / 'coverage.json').write_text(json.dumps(metadata, separators=(',', ':')))
    for candle in hourly:
        candle[5] = round(candle[5], 8)
    (dashboard / 'hourly.json').write_text(json.dumps(hourly, separators=(',', ':')))
    print(json.dumps({k: v for k, v in metadata.items() if k != 'sources'}), flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--start', required=True)
    parser.add_argument('--end', required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--dashboard', type=Path, required=True)
    parser.add_argument('--cache', type=Path, required=True)
    args = parser.parse_args()
    for directory in (args.output, args.dashboard, args.cache):
        directory.mkdir(parents=True, exist_ok=True)
    limits = [datetime.fromisoformat(date).astimezone(timezone.utc) for date in (args.start, args.end)]
    if limits[0] >= limits[1] or any(dt.second or dt.microsecond for dt in limits):
        parser.error('Use an increasing, minute-aligned UTC range.')
    make_dataset(*limits, args.output, args.dashboard, args.cache)
