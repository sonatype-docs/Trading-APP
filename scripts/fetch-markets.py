"""Resume validated Dukascopy BID M1 daily downloads; respect shared rate limits."""
import http.client,math,random,email.utils,concurrent.futures,datetime as dt,gzip,json,lzma,pathlib,struct,time,urllib.request,urllib.error,urllib.parse,threading,os
ROOT=pathlib.Path(__file__).resolve().parents[1]
START=dt.date(2021,11,18)
END=dt.datetime.now(dt.timezone.utc).date()
SYMBOLS={'XAUUSD':'XAUUSD','XAGUSD':'XAGUSD','NAS100':'USATECHIDXUSD','US500':'USA500IDXUSD'}
lock=threading.Lock();next_request=0;retry_after=0;connections=threading.local();request_interval=.5;last_limit=0;successes=0

def throttle():
 global next_request
 while True:
  with lock:
   now=time.monotonic();delay=max(next_request,retry_after)-now
   if delay<=0:next_request=now+request_interval;return
  time.sleep(min(delay,5))

def decode(raw,day):
 data=lzma.decompress(raw) if raw else b''
 if len(data)%24:raise ValueError('Invalid daily record bytes')
 base=int(dt.datetime.combine(day,dt.time(),dt.timezone.utc).timestamp()*1000);rows=[];previous=-1
 for offset in range(0,len(data),24):
  sec,o,c,l,h,v=struct.unpack('>5If',data[offset:offset+24])
  if sec>=86400 or sec%60 or sec<=previous:raise ValueError('Invalid minute timestamp')
  previous=sec
  if o==h==l==c==0:continue
  if not (0<l<=min(o,c)<=max(o,c)<=h) or not math.isfinite(v) or v<0:raise ValueError('Invalid OHLCV')
  rows.append([base+sec*1000,o/1000,h/1000,l/1000,c/1000,v])
 return rows

def atomic(path,data):
 path.parent.mkdir(parents=True,exist_ok=True);tmp=path.with_suffix(path.suffix+'.tmp');tmp.write_bytes(data);tmp.replace(path)

def download(url):
 global request_interval,successes
 # urllib closes each TLS connection. Reuse one verified HTTPS connection per worker.
 connection=getattr(connections,'value',None)
 if connection is None:
  connection=http.client.HTTPSConnection('datafeed.dukascopy.com',timeout=22);connections.value=connection
 path=urllib.parse.urlsplit(url).path
 try:
  connection.request('GET',path,headers={'User-Agent':'BTCUSDT-Backtest-Lab/1.1','Accept':'application/octet-stream','Connection':'keep-alive'})
  response=connection.getresponse();raw=response.read()
  if response.will_close:connection.close();connections.value=None
  if response.status!=200:raise urllib.error.HTTPError(url,response.status,response.reason,response.headers,None)
  with lock:
   successes+=1
   if successes%100==0 and time.monotonic()-last_limit>120:request_interval=max(.5,request_interval*.9)
  return raw
 except urllib.error.HTTPError:
  raise
 except Exception:
  connection.close();connections.value=None;raise

def day_job(args):
 global retry_after,request_interval,last_limit
 symbol,source,day=args;cache=ROOT/'local-data/dukascopy'/symbol/(str(day)+'.json')
 if cache.exists():return symbol,day,json.loads(cache.read_text())
 url=f'https://datafeed.dukascopy.com/datafeed/{source}/{day.year}/{day.month-1:02d}/{day.day:02d}/BID_candles_min_1.bi5'
 attempt=0;rate_attempt=0
 while attempt<5:
  throttle()
  try:
   raw=download(url)
   rows=decode(raw,day);atomic(cache.with_suffix('.bi5'),raw);atomic(cache,json.dumps(rows,separators=(',',':')).encode());return symbol,day,rows
  except urllib.error.HTTPError as error:
   if error.code==429:
    header=error.headers.get('Retry-After','');server_delay=0
    try:server_delay=max(0,float(header))
    except ValueError:
     try:server_delay=max(0,email.utils.parsedate_to_datetime(header).timestamp()-time.time())
     except (ValueError,TypeError,AttributeError):pass
    delay=max(server_delay,min(60,5*(2**rate_attempt)))+random.uniform(0,1);rate_attempt+=1
    with lock:
     retry_after=max(retry_after,time.monotonic()+delay);request_interval=min(3,max(1,request_interval*1.5));last_limit=time.monotonic()
    print('RATE LIMITED; waiting',round(delay,1),'seconds; retaining pending day',symbol,day,flush=True)
    atomic(ROOT/'local-data/dukascopy/source-status.json',json.dumps({'status':'Rate limited','symbol':symbol,'day':str(day),'retryAfterSeconds':delay,'serverRetryAfter':header,'checked':dt.datetime.now(dt.timezone.utc).isoformat()}).encode())
    if rate_attempt>=4:return symbol,day,{'day':str(day),'error':'Transient HTTP 429; retry in next acquisition pass'}
    continue
   if error.code==404:return symbol,day,{'day':str(day),'error':'Source HTTP 404; no daily file'}
   message=str(error)
  except Exception as error:message=str(error)
  attempt+=1;print('SOURCE RETRY',symbol,day,attempt,message,flush=True);time.sleep(min(30,attempt*5))
 return symbol,day,{'day':str(day),'error':message}

def publish(symbol,errors,completed,total):
 target=ROOT/'dist/markets'/symbol;months={};month_mtimes={};count=0;source_count=0;first=None;last=None
 for file in sorted((ROOT/'local-data/dukascopy'/symbol).glob('*.json')):
  rows=json.loads(file.read_text());month=file.stem[:7];months.setdefault(month,[]).extend(rows);month_mtimes[month]=max(month_mtimes.get(month,0),file.stat().st_mtime_ns);source_count+=len(rows)
  for row in rows:
   if row[5]>0:count+=1;first=row[0] if first is None else min(first,row[0]);last=row[0] if last is None else max(last,row[0])
 files=[]
 for month,rows in sorted(months.items()):
  name=month+'.json.gz';output=target/name
  if not output.exists() or output.stat().st_mtime_ns<month_mtimes[month]:
   rows.sort(key=lambda row:row[0]);atomic(output,gzip.compress(json.dumps(rows,separators=(',',':')).encode()))
  files.append(name)
 recoveries=[]
 for file in sorted((ROOT/'local-data/dukascopy'/symbol).glob('*.jetta-source')):
  recovery=json.loads(file.read_text());recoveries.append({'day':file.name[:10],'sourceUrl':recovery['source'],'sourceRecords':len(recovery['data']['times']),'retrieved':recovery['retrieved']})
 origin=int(dt.datetime.combine(START,dt.time(),dt.timezone.utc).timestamp()*1000);requested_end=int(dt.datetime.combine(END,dt.time(),dt.timezone.utc).timestamp()*1000)
 meta={'symbol':symbol,'source':'Dukascopy','sourceSymbol':SYMBOLS[symbol],'sourceRecoveries':recoveries,'sourceUrl':'https://datafeed.dukascopy.com/datafeed/','priceSide':'bid','volumeKind':'provider quote volume','start':origin,'requestedEnd':requested_end,'end':last+60000 if last is not None else requested_end,'first':first,'last':last,'count':count,'sourceRecords':source_count,'inactiveRecords':source_count-count,'flatPolicy':'Zero-volume source records retained as known inactive minutes; excluded from OHLC and strategy bars','files':files,'downloadedDays':len(list((ROOT/'local-data/dukascopy'/symbol).glob('*.json'))),'processedDays':completed,'requestedDays':total,'unavailableDays':errors,'status':'Download complete' if completed==total and not errors else 'Download finished with source gaps' if completed==total else 'Import in progress','readyForBacktest':completed==total and not any('HTTP 404' not in str(issue['error']) for issue in errors),'complete':completed==total and not errors,'retrieved':dt.datetime.now(dt.timezone.utc).isoformat()}
 atomic(target/'manifest.json',json.dumps(meta).encode());print(symbol,completed,'/',total,'days;',count,'candles;',len(errors),'unavailable days',flush=True)

def main():
 import fcntl
 lockpath=ROOT/'local-data/dukascopy/import.lock';lockpath.parent.mkdir(parents=True,exist_ok=True)
 runlock=lockpath.open('w')
 try:fcntl.flock(runlock,fcntl.LOCK_EX|fcntl.LOCK_NB)
 except BlockingIOError:raise SystemExit('A market import is already running')
 days=[START+dt.timedelta(days=i) for i in reversed(range((END-START).days))];counts={s:0 for s in SYMBOLS};errors={s:[] for s in SYMBOLS}
 tasks=[]
 for day in days:
  for symbol,source in SYMBOLS.items():
   if (ROOT/'local-data/dukascopy'/symbol/(str(day)+'.json')).exists():counts[symbol]+=1
   else:tasks.append((symbol,source,day))
 for symbol in SYMBOLS:publish(symbol,errors[symbol],counts[symbol],len(days))
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
  for job in concurrent.futures.as_completed([pool.submit(day_job,args) for args in tasks]):
   symbol,day,result=job.result();counts[symbol]+=1
   if isinstance(result,dict):errors[symbol].append(result)
   if counts[symbol]%200==0 or counts[symbol]==len(days):publish(symbol,errors[symbol],counts[symbol],len(days))
   atomic(ROOT/'local-data/dukascopy/progress.json',json.dumps({'checked':dt.datetime.now(dt.timezone.utc).isoformat(),'processedDays':counts,'requestedDays':len(days),'errors':{s:len(rows) for s,rows in errors.items()}}).encode())
if __name__=='__main__':main()
