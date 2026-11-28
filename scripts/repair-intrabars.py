"""Reconcile rejected minutes against real, consecutively paginated aggregate trades.
Run after fetch-intrabars.py. Source responses and checksums are retained locally.
"""
import importlib.util, json, hashlib, gzip, array, pathlib, urllib.parse, time, datetime, zipfile, io, csv, concurrent.futures, sys
spec=importlib.util.spec_from_file_location('intrabar_fetch',pathlib.Path(__file__).with_name('fetch-intrabars.py'))
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)
CACHE=f.ROOT/'.cache/intrabars/aggtrades';CACHE.mkdir(parents=True,exist_ok=True)
API='https://data-api.binance.vision/api/v3/aggTrades'

def trades(t):
    cache=CACHE/(str(t)+'.json')
    if cache.exists(): return json.loads(cache.read_text())
    rows=[]; params=dict(symbol='BTCUSDT',startTime=t,endTime=t+59999,limit=1000)
    previous=None
    while True:
        batch=json.loads(f.request(API+'?'+urllib.parse.urlencode(params)))
        if not isinstance(batch,list):raise ValueError(str(batch))
        for row in batch:
            if previous is not None and row['a']!=previous+1:raise ValueError('Aggregate trade ID gap')
            previous=row['a']
            if row['T']>=t+60000:break
            if row['T']<t:raise ValueError('Aggregate trade before range')
            if rows and row['T']<rows[-1]['T']:raise ValueError('Out-of-order aggregate trade')
            rows.append(row)
        if len(batch)<1000 or (batch and batch[-1]['T']>=t+60000):break
        params=dict(symbol='BTCUSDT',fromId=batch[-1]['a']+1,limit=1000)
        time.sleep(.1)
    cache.write_text(json.dumps(rows,separators=(',',':')))
    return rows

ARCHIVE_CACHE={}
TARGET_MINUTES=None
def archived_trades(t):
    day=t//86400000*86400000
    if day not in ARCHIVE_CACHE:
        tag=datetime.datetime.fromtimestamp(day/1000,datetime.timezone.utc).strftime('%Y-%m-%d')
        url=f'https://data.binance.vision/data/spot/daily/aggTrades/BTCUSDT/BTCUSDT-aggTrades-{tag}.zip'
        path=CACHE/(tag+'.zip')
        expected=f.request(url+'.CHECKSUM').decode().split()[0]
        raw=path.read_bytes() if path.exists() else f.request(url)
        if hashlib.sha256(raw).hexdigest()!=expected:raise ValueError('Aggregate archive checksum mismatch')
        path.write_bytes(raw);minutes={}
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            with z.open(z.namelist()[0]) as handle:
                for r in csv.reader(io.TextIOWrapper(handle)):
                    ts=int(r[5]);ts=ts//1000 if ts>=10**15 else ts
                    if day<=ts<day+86400000 and ts//60000*60000 in (TARGET_MINUTES or {t}):
                        minutes.setdefault(ts//60000*60000,[]).append(dict(a=int(r[0]),p=r[1],T=ts))
        ARCHIVE_CACHE.clear() # Bound retained daily trade objects.
        ARCHIVE_CACHE[day]=(minutes,dict(source=url,sha256=expected))
    minutes,source=ARCHIVE_CACHE[day]
    rows=minutes.get(t,[])
    for a,b in zip(rows,rows[1:]):
        if b['a']!=a['a']+1 or b['T']<a['T']:raise ValueError('Aggregate archive sequence gap')
    return rows,source

def recover(t, archive=False):
    if archive: rows,provenance=archived_trades(t)
    else:
        rows=trades(t);provenance=dict(source=API,sha256=hashlib.sha256((CACHE/(str(t)+'.json')).read_bytes()).hexdigest())
    values=array.array('i',[0])*24
    for r in rows:
        at=(r['T']-t)//10000*4; p=f.cents(r['p'])
        if not values[at]:values[at:at+4]=array.array('i',[p]*4)
        else:values[at+1]=max(values[at+1],p);values[at+2]=min(values[at+2],p);values[at+3]=p
    active=[i for i in range(0,24,4) if values[i]]
    actual=[values[active[0]],max(values[i+1] for i in active),min(values[i+2] for i in active),values[active[-1]+3]] if active else [0]*4
    at=(t-f.START)//60000*4;expected=list(f.PRICES[at:at+4])
    if actual!=expected or not actual[0]:
        if not archive:return recover(t,True)
        raise ValueError(f'Aggregate-trade OHLC {actual} differs from minute {expected}')
    return values,dict(start=t,rows=len(rows),**provenance)

def recover_raw_trades(t):
    tag=datetime.datetime.fromtimestamp(t/1000,datetime.timezone.utc).strftime('%Y-%m-%d')
    url=f'https://data.binance.vision/data/spot/daily/trades/BTCUSDT/BTCUSDT-trades-{tag}.zip'
    path=CACHE/(tag+'-trades.zip');expected=f.request(url+'.CHECKSUM').decode().split()[0]
    raw=path.read_bytes() if path.exists() else f.request(url)
    if hashlib.sha256(raw).hexdigest()!=expected:raise ValueError('Raw trade checksum mismatch')
    path.write_bytes(raw);values=array.array('i',[0])*24;count=0;previous=None
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        with z.open(z.namelist()[0]) as handle:
            for row in csv.reader(io.TextIOWrapper(handle)):
                ts=int(row[4]);ts=ts//1000 if ts>=10**15 else ts
                if not t<=ts<t+60000:continue
                trade_id=int(row[0])
                if previous is not None and trade_id!=previous+1:raise ValueError('Raw trade ID gap')
                previous=trade_id;count+=1;at=(ts-t)//10000*4;p=f.cents(row[1])
                if not values[at]:values[at:at+4]=array.array('i',[p]*4)
                else:values[at+1]=max(values[at+1],p);values[at+2]=min(values[at+2],p);values[at+3]=p
    active=[i for i in range(0,24,4) if values[i]]
    actual=[values[active[0]],max(values[i+1] for i in active),min(values[i+2] for i in active),values[active[-1]+3]] if active else [0]*4
    ref=(t-f.START)//60000*4
    if actual!=list(f.PRICES[ref:ref+4]) or not active:raise ValueError('Raw trades do not reconcile: '+str(actual))
    return values,dict(start=t,source=url,rows=count,sha256=expected)

def recover_seconds(t):
    url=f'https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1s&startTime={t}&endTime={t+59999}&limit=60'
    path=CACHE/(str(t)+'-1s.json')
    raw=path.read_bytes() if path.exists() else f.request(url);rows=json.loads(raw)
    if [r[0] for r in rows]!=list(range(t,t+60000,1000)):raise ValueError('API second coverage incomplete')
    values=array.array('i',[0])*24
    native_empty=all(not int(r[8]) for r in rows)
    for r in rows:
        if not native_empty and not int(r[8]):continue
        at=(r[0]-t)//10000*4;v=[f.cents(x) for x in r[1:5]]
        if not values[at]:values[at:at+4]=array.array('i',v)
        else:values[at+1]=max(values[at+1],v[1]);values[at+2]=min(values[at+2],v[2]);values[at+3]=v[3]
    active=[i for i in range(0,24,4) if values[i]]
    actual=[values[active[0]],max(values[i+1] for i in active),min(values[i+2] for i in active),values[active[-1]+3]] if active else [0]*4
    at=(t-f.START)//60000*4;expected=list(f.PRICES[at:at+4])
    if actual!=expected or not actual[0]:raise ValueError(f'API second OHLC {actual} differs from minute {expected}')
    (CACHE/(str(t)+'-1s.json')).write_bytes(raw)
    return values,dict(start=t,source=url,rows=60,exchangeProvidedZeroTradeBars=native_empty,sha256=hashlib.sha256(raw).hexdigest())

def repair_chunk(c):
    global TARGET_MINUTES
    targets=[t for t in c['invalidMinutes'] if f.PRICES[(t-f.START)//60000*4] and t not in {x[0] for x in f.META['early_closes']}]
    if not targets:return c,[]
    TARGET_MINUTES=set(targets)
    values=f.unpack(gzip.decompress((f.OUT/c['file']).read_bytes()));changed=False;audit=[]
    for t in targets:
        try:
            tag=datetime.datetime.fromtimestamp(t/1000,datetime.timezone.utc).strftime('%Y-%m-%d')
            if (CACHE/(tag+'.zip')).exists():
                try:recovered,source=recover(t,archive=True)
                except Exception:
                    try:recovered,source=recover_seconds(t)
                    except Exception:recovered,source=recover_raw_trades(t)
            else:
                try:recovered,source=recover_seconds(t)
                except Exception:
                    try:recovered,source=recover(t,archive=True)
                    except Exception:recovered,source=recover_raw_trades(t)
            offset=(t-c['start'])//10000*4;values[offset:offset+24]=recovered
            c['invalidMinutes'].remove(t);c['verifiedMinutes']+=1;c.setdefault('repairs',[]).append(source)
            changed=True;audit.append(dict(start=t,status='reconciled',**{k:v for k,v in source.items() if k!='start'}))
        except Exception as e:
            audit.append(dict(start=t,status='unresolved',reason=str(e)))
    if changed:
        data=gzip.compress(f.packed(values),mtime=0);(f.OUT/c['file']).write_bytes(data);c['sha256']=hashlib.sha256(data).hexdigest()
    print(c['file'], 'reconciled', sum(a['status']=='reconciled' for a in audit),'unresolved',sum(a['status']=='unresolved' for a in audit),flush=True)
    return c,audit

def main():
    receipts=[json.loads(p.read_text()) for p in sorted(f.OUT.glob('20*.json'))]
    recorded={c['file']:c for r in receipts if r.get('formatVersion')==2 for c in r['chunks']}
    partial='--receipts' in sys.argv
    manifest=dict(chunks=sorted(recorded.values(),key=lambda c:c['start'])) if partial else json.loads((f.OUT/'manifest.json').read_text())
    if not partial:manifest['chunks']=[recorded.get(c['file'],c) for c in manifest['chunks']]
    audit=[];chunks=[]
    with concurrent.futures.ProcessPoolExecutor(6) as pool:
        for c,events in pool.map(repair_chunk,manifest['chunks']):chunks.append(c);audit.extend(events)
    manifest['chunks']=chunks
    # Keep resumable receipts synchronized with repaired chunks.
    chunks={c['file']:c for c in manifest['chunks']}
    for path in f.OUT.glob('20*.json'):
        r=json.loads(path.read_text());r['chunks']=[chunks.get(c['file'],c) for c in r['chunks']];path.write_text(json.dumps(r))
    manifest['repairs']=audit
    manifest['validation']='Exact integer-cent parent OHLC; checksummed source archives or complete API responses. Trade-bearing seconds are used, with native exchange OHLC retained for fully zero-trade minutes. No prices synthesized.'
    if not partial:
        temp=f.OUT/'manifest.tmp';temp.write_text(json.dumps(manifest,separators=(',',':')));temp.replace(f.OUT/'manifest.json')
    (f.ROOT/'reports').mkdir(exist_ok=True)
    report=f.ROOT/'reports/intrabar-repairs.json'
    existing=json.loads(report.read_text()) if report.exists() else []
    merged={r['start']:r for r in existing+audit}
    for t,_ in f.META['early_closes']:
        if t in merged and merged[t]['status']=='unresolved':merged[t]['status']='excluded-partial';merged[t]['reason']='Source close precedes the minute boundary; retained on chart and excluded from strategy execution.'
    report.write_text(json.dumps(list(merged.values()),indent=2))
if __name__=='__main__':main()
