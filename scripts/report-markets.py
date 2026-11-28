"""Validate source quotes and report active coverage without filling market closures."""
import gzip,json,pathlib,math,datetime as dt
ROOT=pathlib.Path(__file__).resolve().parents[1];report={}
for symbol in ['XAUUSD','XAGUSD','NAS100','US500']:
 path=ROOT/'dist/markets'/symbol
 if not (path/'manifest.json').exists():report[symbol]={'complete':False,'error':'No manifest'};continue
 meta=json.loads((path/'manifest.json').read_text());count=0;prior=-1;first=None;last=None;missing=0;inactive=0
 for name in sorted(meta['files']):
  for stamp,o,h,l,c,v in json.loads(gzip.decompress((path/name).read_bytes())):
   if stamp<=prior or stamp%60000 or not (0<l<=min(o,c)<=max(o,c)<=h) or v<0 or not all(map(math.isfinite,[o,h,l,c,v])):raise ValueError((symbol,stamp,'invalid OHLCV/time'))
   if prior>=0:missing+=(stamp-prior)//60000-1
   prior=stamp
   if any(abs(round(price*1000)-price*1000)>1e-5 for price in [o,h,l,c]):raise ValueError('Source precision mismatch')
   if v==0:inactive+=1;continue
   if first is None:first=stamp
   last=stamp;count+=1
 if count!=meta['count']:raise ValueError((symbol,'manifest count mismatch',count,meta['count']))
 report[symbol]={'complete':bool(meta.get('complete',False)),'status':meta['status'],'activeCandles':count,'inactiveSourceRecords':inactive,'downloadedDays':meta['downloadedDays'],'requestedDays':meta['requestedDays'],'first':dt.datetime.fromtimestamp(first/1000,dt.timezone.utc).isoformat() if first else None,'last':dt.datetime.fromtimestamp(last/1000,dt.timezone.utc).isoformat() if last else None,'unknownMinutesBetweenSourceRecords':missing,'note':'Zero-volume source records represent known inactive minutes, are excluded from candles, and retained for coverage. Unknown source gaps are not filled.'}
target=ROOT/'reports/market-coverage.json';target.write_text(json.dumps(report,indent=2));print(json.dumps(report,indent=2))
