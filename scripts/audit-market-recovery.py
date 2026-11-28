"""Independently reconcile recovered day caches with retained official API payloads."""
import datetime as dt,hashlib,json,pathlib
ROOT=pathlib.Path(__file__).resolve().parents[1];report=[]
for symbol in ['XAUUSD','XAGUSD','NAS100','US500']:
 for file in sorted((ROOT/'local-data/dukascopy'/symbol).glob('*.jetta-source')):
  raw=file.read_bytes();source=json.loads(raw);data=source['data'];day=file.name[:10]
  normalized=file.with_name(day+'.json');rows=json.loads(normalized.read_bytes())
  n=len(data['times']);assert n==len(rows) and 0<n<=1440
  assert data['shift']==60000 and data['multiplier']==.001
  assert source['source'].startswith('https://jetta.dukascopy.com/v1/candles/minute/')
  units=[round(data[key]*1000) for key in ['open','high','low','close']];stamp=data['timestamp'];previous=-1
  start=int(dt.datetime.fromisoformat(day).replace(tzinfo=dt.timezone.utc).timestamp()*1000)
  for key in ['opens','highs','lows','closes','volumes']:assert len(data[key])==n
  for i,row in enumerate(rows):
   stamp+=data['times'][i]*60000
   for k,key in enumerate(['opens','highs','lows','closes']):units[k]+=data[key][i]
   assert start<=stamp<start+86400000 and stamp%60000==0 and stamp>previous;previous=stamp
   assert row[0]==stamp and [round(p*1000) for p in row[1:5]]==units and row[5]==data['volumes'][i]
  report.append({'symbol':symbol,'day':day,'rowsReconciled':n,'sourceUrl':source['source'],'sourceSha256':hashlib.sha256(raw).hexdigest(),'cacheSha256':hashlib.sha256(normalized.read_bytes()).hexdigest(),'unquotedMinutesRetainedAsGaps':1440-n})
(ROOT/'reports/market-recovery-audit.json').write_text(json.dumps(report,indent=2))
print('Official API recovery:',len(report),'days reconciled without interpolated quotes',flush=True)
