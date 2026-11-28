"""Reconcile every packaged OHLC/volume point against its normalized source rows."""
import array,gzip,hashlib,json,pathlib,sys,runpy
ROOT=pathlib.Path(__file__).resolve().parents[1];report={}
runpy.run_path(str(ROOT/'scripts/audit-market-recovery.py'))
for symbol in ['XAUUSD','XAGUSD','NAS100','US500']:
 target=ROOT/'dist/markets'/symbol;meta=json.loads((target/'manifest.json').read_text());packed=meta['packed'];prices=array.array('i',[0])*(packed['length']*4);volume=array.array('d',[0])*packed['length'];coverage=bytearray(packed['length'])
 for block in packed['files']:
  p=(target/block['prices']).read_bytes();v=(target/block['volume']).read_bytes()
  c=(target/block['coverage']).read_bytes();assert hashlib.sha256(c).hexdigest()==block['coverageSha256'];coverage[block['start']:block['start']+block['length']]=gzip.decompress(c)
  assert hashlib.sha256(p).hexdigest()==block['priceSha256'];assert hashlib.sha256(v).hexdigest()==block['volumeSha256']
  delta=array.array('i');delta.frombytes(gzip.decompress(p));vol=array.array('d');vol.frombytes(gzip.decompress(v))
  if sys.byteorder!='little':delta.byteswap();vol.byteswap()
  assert len(delta)==block['length']*4;assert len(vol)==block['length'];previous=[0]*4
  for i,value in enumerate(delta):previous[i%4]+=value;prices[block['start']*4+i]=previous[i%4]
  volume[block['start']:block['start']+block['length']]=vol
 count=0
 for file in meta['files']:
  for stamp,o,h,l,c,v in json.loads(gzip.decompress((target/file).read_bytes())):
   at=(stamp-packed['origin'])//60000
   if at>=packed['length']:assert v==0;continue
   if v==0:assert coverage[at]==2 and not prices[at*4] and volume[at]==0;continue
   assert coverage[at]==1
   assert list(prices[at*4:at*4+4])==[round(x*1000) for x in [o,h,l,c]],(symbol,stamp)
   assert volume[at]==v,(symbol,stamp,'volume');count+=1
 assert sum(bool(prices[i]) for i in range(0,len(prices),4))==count==meta['count']
 report[symbol]={'candlesReconciled':count,'chunksChecked':len(packed['files']),'ohlcScale':1000,'sha256Verified':True,'completeHistory':meta.get('complete',False)}
 print(symbol,count,'exact OHLC and volume matches',flush=True)
(ROOT/'reports/market-packed-audit.json').write_text(json.dumps(report,indent=2))
