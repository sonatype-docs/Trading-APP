"""Prepare, but never apply, official-source corrections to the packaged snapshot."""
import importlib.util, pathlib, json, gzip, array, hashlib, datetime
from decimal import Decimal
spec=importlib.util.spec_from_file_location('repair',pathlib.Path(__file__).with_name('repair-intrabars.py'))
r=importlib.util.module_from_spec(spec);spec.loader.exec_module(r)
f=r.f

def main():
    audit=json.loads((f.ROOT/'reports/intrabar-repairs.json').read_text())
    r.TARGET_MINUTES={e['start'] for e in audit if e['status']=='unresolved'}
    volumes=array.array('d');volumes.frombytes(gzip.decompress((f.H/'volume-sats.dat').read_bytes()))
    if f.sys.byteorder!='little':volumes.byteswap()
    proposals=[]
    for event in audit:
        if event['status']!='unresolved':continue
        t=event['start'];at=(t-f.START)//60000
        record=dict(start=t,utc=datetime.datetime.fromtimestamp(t/1000,datetime.timezone.utc).isoformat(),ist=datetime.datetime.fromtimestamp(t/1000,datetime.timezone(datetime.timedelta(minutes=330))).isoformat(),originalOHLC=list(f.PRICES[at*4:at*4+4]),originalVolumeSats=int(volumes[at]),applied=False)
        try:
            url=f'https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1m&startTime={t}&endTime={t+59999}&limit=1'
            raw=f.request(url);rows=json.loads(raw)
            if len(rows)!=1 or rows[0][0]!=t:raise ValueError('Minute API unavailable')
            row=rows[0];ohlc=[f.cents(v) for v in row[1:5]]
            (r.CACHE/(str(t)+'-1m.json')).write_bytes(raw)
            # A proposal is marked agreed only when actual archived trades match the current minute API.
            trades,source=r.archived_trades(t)
            actual=[f.cents(trades[0]['p']),max(f.cents(x['p']) for x in trades),min(f.cents(x['p']) for x in trades),f.cents(trades[-1]['p'])] if trades else [0]*4
            record.update(proposedOHLC=ohlc,proposedVolumeSats=int(Decimal(row[5])*100000000),sourceClose=row[6],minuteSource=url,minuteSha256=hashlib.sha256(raw).hexdigest(),tradeSource=source,tradeOHLC=actual,agreement=actual==ohlc and ohlc!=record['originalOHLC'])
        except Exception as e:record['error']=str(e);record['agreement']=False
        proposals.append(record)
    path=f.ROOT/'reports/proposed-candle-corrections.json';path.write_text(json.dumps(proposals,indent=2))
    print('Prepared',len(proposals),'proposals;',sum(p['agreement'] for p in proposals),'agree with current minute API and archived trades; no candles changed.')
if __name__=='__main__':main()
