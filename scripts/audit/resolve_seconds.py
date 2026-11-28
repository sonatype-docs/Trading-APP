"""Resolve only ambiguous seconds using timestamped Binance aggregate trades."""
from pathlib import Path
import concurrent.futures as cf,sys,json,urllib.request,time
import pandas as pd
root=Path(__file__).resolve().parents[2]/'dist';cache=Path(sys.argv[1]);ticks=cache/'aggregate';ticks.mkdir(exist_ok=True)
df=pd.read_csv(root/'rapid-reversals-1s.csv')
levels={r[0]:(r[3],r[4]) for r in json.loads((root/'winner.json').read_text())['ledger']}
def ms(s):return pd.Timestamp(s,tz='UTC').value//1000000
def trades(sec):
 p=ticks/f'{sec}.json'
 if p.exists():return json.loads(p.read_text())
 url=f'https://data-api.binance.vision/api/v3/aggTrades?symbol=BTCUSDT&startTime={sec}&endTime={sec+999}&limit=1000'
 for attempt in range(3):
  try:
   with urllib.request.urlopen(url,timeout=15) as f:a=json.load(f)
   if not a or len(a)>=1000 or any(not sec<=x['T']<sec+1000 for x in a):return []
   a.sort(key=lambda x:x['a']);p.write_text(json.dumps(a));return a
  except Exception:time.sleep(attempt+1)
 return []
def resolve(r):
 if r.second_replay!='Order ambiguous within second':return r.second_replay,r.seconds_stop_to_tp
 t=ms(r.entry_utc);end=ms(r.later_tp_utc)+60000;rows=[]
 for start in range(t,end,1000000):
  n=min(1000,(end-start)//1000);rows+=json.loads((cache/f'{start}-{n}.json').read_text())
 h,l=levels[(ms(r.reference_utc)-1637193600000)//60000]
 side=1 if r.side=='Long' else -1;entered=False;st=None
 for b in rows:
  if not int(b[8]):continue
  sec=b[0];o,hi,lo,cl=map(float,b[1:5]);sl=lo<=r.stop if side==1 else hi>=r.stop;tp=hi>=r.target if side==1 else lo<=r.target
  if not entered and hi<=h and lo>=l:continue
  ambiguous=(not entered and (sl or tp or (hi>h and lo<l))) or (st is None and sl and tp)
  if ambiguous:
   a=trades(sec);v=[float(z['p']) for z in a]
   if not v or [v[0],max(v),min(v),v[-1]]!=[o,hi,lo,cl]:return 'Unresolved source coverage',None
   for z,price in zip(a,v):
    if not entered:
     if l<=price<=h:continue
     if (price>h)!=(side==1):return 'Different first direction',None
     entered=True
    hit=price>=r.target if side==1 else price<=r.target
    if hit:return ('Stop then TP',round((z['T']-st)/1000,3)) if st is not None else ('TP before stop',None)
    if st is None and (price<=r.stop if side==1 else price>=r.stop):st=z['T']
   continue
  if not entered:
   if ((o>h or (hi>h and o>=l))!=(side==1)):return 'Different first direction',None
   entered=True
  if tp:return ('Stop then TP',round((sec-st)/1000,3)) if st is not None else ('TP before stop',None)
  if sl and st is None:st=sec
 return 'Unresolved path',None
with cf.ThreadPoolExecutor(6) as pool:vals=list(pool.map(resolve,df.itertuples()))
df[['refined_sequence','refined_seconds_approx']]=vals
df.refined_sequence=df.refined_sequence.replace('Stop then TP in distinct seconds','Stop then TP')
df.to_csv(root/'rapid-reversals-1s.csv',index=False)
print(df.refined_sequence.value_counts())
