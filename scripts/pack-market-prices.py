"""Pack foreign prices like BTC: gzip Int32 deltas, with explicit millipoint scale."""
import array,gzip,hashlib,json,pathlib,struct,sys
ROOT=pathlib.Path(__file__).resolve().parents[1];START=1637193600000;BLOCK=44640
for symbol in ['XAUUSD','XAGUSD','NAS100','US500']:
 target=ROOT/'dist/markets'/symbol
 if not (target/'manifest.json').exists():continue
 meta=json.loads((target/'manifest.json').read_text());length=(meta.get('requestedEnd',meta['end'])-START)//60000
 prices=array.array('i',[0])*(length*4);volume=array.array('d',[0])*length;coverage=bytearray(length)
 rows=0
 for filename in sorted(meta['files']):
  for stamp,o,h,l,c,v in json.loads(gzip.decompress((target/filename).read_bytes())):
   minute=(stamp-START)//60000
   if stamp%60000:raise ValueError('Invalid source minute')
   if not 0<=minute<length:continue
   if coverage[minute]:raise ValueError('Duplicate source record')
   coverage[minute]=1 if v>0 else 2
   if v==0:continue
   if prices[minute*4]:raise ValueError('Duplicate minute')
   for i,p in enumerate([o,h,l,c]):
    value=round(p*1000)
    if abs(p*1000-value)>1e-5 or not 0<value<2147483648:raise ValueError('Invalid millipoint precision')
    prices[minute*4+i]=value
   volume[minute]=v;rows+=1
 if rows!=meta['count']:raise ValueError('Count mismatch')
 files=[]
 for start in range(0,length,BLOCK):
  end=min(length,start+BLOCK);previous=[0]*4;deltas=array.array('i')
  for i in range(start*4,end*4):
   column=i%4;value=prices[i];deltas.append(value-previous[column]);previous[column]=value
  vols=volume[start:end]
  if sys.byteorder!='little':deltas.byteswap();vols.byteswap()
  priceBytes=gzip.compress(deltas.tobytes(),compresslevel=4,mtime=0);volumeBytes=gzip.compress(vols.tobytes(),compresslevel=4,mtime=0)
  coverageBytes=gzip.compress(coverage[start:end],compresslevel=4,mtime=0);coverageHash=hashlib.sha256(coverageBytes).hexdigest();
  priceHash=hashlib.sha256(priceBytes).hexdigest();volumeHash=hashlib.sha256(volumeBytes).hexdigest()
  pname=f'{start}-{priceHash[:12]}.dat';cname=f'{start}-{coverageHash[:12]}.coverage.dat';vname=f'{start}-{volumeHash[:12]}.vol.dat'
  (target/cname).write_bytes(coverageBytes);(target/pname).write_bytes(priceBytes);(target/vname).write_bytes(volumeBytes)
  files.append({'start':start,'length':end-start,'prices':pname,'volume':vname,'coverage':cname,'coverageSha256':coverageHash,'priceSha256':priceHash,'volumeSha256':volumeHash})
 meta['packed']={'encoding':'gzip-int32-le-ohlc-delta','priceScale':1000,'coverageEncoding':'gzip-uint8-0-unknown-1-active-2-inactive','volumeEncoding':'gzip-float64-le-provider-volume','blockMinutes':BLOCK,'origin':START,'length':length,'files':files}
 tmp=target/'manifest.packing.tmp';tmp.write_text(json.dumps(meta));tmp.replace(target/'manifest.json');print(symbol,rows,'candles;',len(files),'verified-format blocks',flush=True)
