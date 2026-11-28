"""Fetch checksummed Binance 1s archives; publish only exactly reconciled 10s days.
Resume by rerunning. Raw ZIPs are discarded after processing to bound disk use.
No missing second is filled. Invalid minutes are zeroed and reported.
"""
import array, calendar, concurrent.futures, csv, datetime as dt, gzip, hashlib, io, json, pathlib, sys, urllib.request, zipfile
ROOT = pathlib.Path(__file__).resolve().parents[1]
H = ROOT / 'dist/history'
OUT = H / 'intrabar'
OUT.mkdir(parents=True, exist_ok=True)
META = json.loads((ROOT / 'dist/coverage.json').read_text())
START, END = META['start'], META['end']
UTC = dt.timezone.utc

def request(url):
    with urllib.request.urlopen(url, timeout=90) as r: return r.read()

def unpack(raw):
    a = array.array('i'); a.frombytes(raw)
    if sys.byteorder != 'little': a.byteswap()
    return a

def packed(a):
    b = array.array('i', a)
    if sys.byteorder != 'little': b.byteswap()
    return b.tobytes()

def minutes():
    result = array.array('i')
    for name, count in json.loads((H/'manifest.json').read_text()):
        a = unpack(gzip.decompress((H/name).read_bytes())); prev = [0]*4
        for i, v in enumerate(a):
            prev[i%4] += v; a[i] = prev[i%4]
        result.extend(a)
    for row in json.loads((H/'tail.json').read_text()):
        at = row[0]*4
        if at >= len(result): result.extend([0]*(at+4-len(result)))
        result[at:at+4] = array.array('i', row[1:])
    return result

PRICES = minutes()
def cents(s):
    whole, _, frac = s.partition('.')
    if any(c != '0' for c in frac[2:]): raise ValueError('Sub-cent price')
    return int(whole)*100 + int((frac+'00')[:2])

def process(job):
    tag, kind, begin, end = job
    receipt = OUT / (tag+'.json')
    if receipt.exists():
        saved = json.loads(receipt.read_text())
        if saved.get('formatVersion') == 2 and all((OUT/c['file']).exists() and hashlib.sha256((OUT/c['file']).read_bytes()).hexdigest() == c['sha256'] for c in saved['chunks']): return saved
    url = f'https://data.binance.vision/data/spot/{kind}/klines/BTCUSDT/1s/BTCUSDT-1s-{tag}.zip'
    result = dict(formatVersion=2, part=tag, start=begin, end=end, source=url, chunks=[], unavailable=[])
    try:
        check = request(url+'.CHECKSUM').decode().split()[0]
        raw = request(url)
        if hashlib.sha256(raw).hexdigest() != check: raise ValueError('Archive checksum mismatch')
        result['sourceSha256'] = check
        days = {}
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            with z.open(z.namelist()[0]) as f:
                for row in csv.reader(io.TextIOWrapper(f)):
                    t = int(row[0]); t = t//1000 if t >= 10**15 else t
                    if not begin <= t < end: continue
                    if t%1000: raise ValueError('Second not aligned')
                    day = t//86400000*86400000
                    if day not in days:
                        days[day] = (array.array('i',[0])*(8640*4), array.array('H',[0])*8640)
                    values, counts = days[day]; slot = (t-day)//10000; at = slot*4
                    v = [cents(s) for s in row[1:5]]
                    if not 0 < v[2] <= min(v[0],v[3]) <= max(v[0],v[3]) <= v[1]: raise ValueError('Invalid OHLC')
                    bit = 1 << (t%10000//1000)
                    if counts[slot] >= bit: raise ValueError('Duplicate or unordered second')
                    counts[slot] |= bit
                    if int(row[8]) == 0: continue  # Exchange carry-forward prices are not trades.
                    if values[at] == 0: values[at:at+4] = array.array('i',v)
                    else:
                        values[at+1] = max(values[at+1],v[1]); values[at+2] = min(values[at+2],v[2]); values[at+3] = v[3]
        for day in range(begin//86400000*86400000, end, 86400000):
            first, last = max(begin,day), min(end,day+86400000)
            values, counts = days.get(day,(array.array('i',[0])*34560,array.array('H',[0])*8640))
            bad = []; verified = 0
            for t in range(first,last,60000):
                slot=(t-day)//10000; at=slot*4; p=(t-START)//60000*4
                expected=list(PRICES[p:p+4])
                active=[j for j in range(at,at+24,4) if values[j]]
                actual=[values[active[0]],max(values[j+1] for j in active),min(values[j+2] for j in active),values[active[-1]+3]] if active else [0]*4
                if list(counts[slot:slot+6]) != [1023]*6 or actual != expected or not expected[0]:
                    bad.append(t); values[at:at+24]=array.array('i',[0])*24
                else: verified += 1
            offset=(first-day)//10000*4
            data=gzip.compress(packed(values[offset:offset+(last-first)//10000*4]),mtime=0)
            name=str(first)+'.dat'; (OUT/name).write_bytes(data)
            result['chunks'].append(dict(file=name,start=first,end=last,sha256=hashlib.sha256(data).hexdigest(),verifiedMinutes=verified,invalidMinutes=bad))
        receipt.write_text(json.dumps(result))
        print(tag, 'verified',sum(c['verifiedMinutes'] for c in result['chunks']), 'invalid',sum(len(c['invalidMinutes']) for c in result['chunks']),flush=True)
    except Exception as e:
        result['unavailable'].append(dict(start=begin,end=end,reason=str(e)))
        print(tag,'UNAVAILABLE',str(e),flush=True)
    return result

def main():
    jobs=[]; cursor=dt.datetime.fromtimestamp(START/1000,UTC); end=dt.datetime.fromtimestamp(END/1000,UTC)
    while cursor < end:
        month=cursor.replace(day=1,hour=0,minute=0)+dt.timedelta(days=calendar.monthrange(cursor.year,cursor.month)[1])
        monthly=month <= end
        last=month if monthly else min(cursor.replace(hour=0,minute=0)+dt.timedelta(days=1),end)
        jobs.append((cursor.strftime('%Y-%m' if monthly else '%Y-%m-%d'),'monthly' if monthly else 'daily',int(cursor.timestamp()*1000),int(last.timestamp()*1000)))
        cursor=last
    with concurrent.futures.ProcessPoolExecutor(6) as pool:
        results=list(pool.map(process,jobs))
    manifest=dict(version=1,intervalMs=10000,start=START,end=END,validation='Exact integer-cent traded OHLC match; all 60 source seconds required; zero-trade exchange carry-forward candles excluded',chunks=sorted([c for r in results for c in r['chunks']],key=lambda c:c['start']),unavailable=[u for r in results for u in r['unavailable']],sources=[dict(part=r['part'],url=r['source'],sha256=r.get('sourceSha256')) for r in results])
    (OUT/'manifest.json').write_text(json.dumps(manifest,separators=(',',':')))
    print('DONE',len(manifest['chunks']),'days;',len(manifest['unavailable']),'unavailable periods',flush=True)
if __name__ == '__main__': main()
