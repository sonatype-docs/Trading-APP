"""Resolve baseline five-minute reversal candidates with public Binance one-second prints."""
from pathlib import Path
import pandas as pd,numpy as np,json,urllib.request,time,sys
from concurrent.futures import ThreadPoolExecutor
root=Path(__file__).resolve().parents[2]/'dist'
cache=Path(sys.argv[1]);cache.mkdir(exist_ok=True,parents=True)
df=pd.read_csv(root/'stopped-cases.csv').query("period=='Holdout' and minutes_to_later_tp<=5")
winner=json.loads((root/'winner.json').read_text())
levels={r[0]:(r[3],r[4]) for r in winner['ledger']}
def ms(s):return pd.Timestamp(s,tz='UTC').value//1000000
def fetch(t,n):
 p=cache/f'{t}-{n}.json'
 if p.exists():return json.loads(p.read_text())
 u=f'https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1s&startTime={t}&endTime={t+1000*n-1}&limit={n}'
 for attempt in range(3):
  try:
   with urllib.request.urlopen(u,timeout=20) as f:rows=json.load(f)
   if [r[0] for r in rows]!=list(range(t,t+1000*n,1000)):raise ValueError('incomplete')
   p.write_text(json.dumps(rows));return rows
  except Exception:time.sleep(attempt+1)
 raise ValueError('unavailable')
def classify(r):
 t=ms(r.entry_utc);end=ms(r.later_tp_utc)+60000
 rows=[]
 try:
  for start in range(t,end,1000000):rows+=fetch(start,min(1000,(end-start)//1000))
 except ValueError:return ['Source unavailable',None,None]
 h,l=levels[(ms(r.reference_utc)-1637193600000)//60000];d=0;st=None;stprice=r.stop;goal=r.target
 for rec in rows:
  if int(rec[8])==0:continue
  sec=rec[0];o,hi,lo=map(float,rec[1:4]);fresh=not d
  if fresh:
   up=hi>h;dn=lo<l
   if not up and not dn:continue
   if up and dn and l<=o<=h:return ['Ambiguous direction within second',None,None]
   d=-1 if o<l or not up else 1
   if (d==1)!=(r.side=='Long'):return ['Different first direction',None,None]
  hitSL=lo<=stprice if d==1 else hi>=stprice
  hitTP=hi>=goal if d==1 else lo<=goal
  if st is None:
   if (hitSL and hitTP) or (fresh and (hitSL or hitTP)):return ['Order ambiguous within second',None,None]
   if hitTP:return ['TP before stop',None,None]
   if hitSL:st=sec
  elif hitTP:return ['Stop then TP in distinct seconds',round((sec-st)/1000),round((st-ms(r.stop_utc))/1000)]
 return ['Sequence unconfirmed',None,None]
with ThreadPoolExecutor(8) as pool:resolved=list(pool.map(classify,df.itertuples()))
df[['second_replay','seconds_stop_to_tp','stop_seconds_from_baseline_bar']]=resolved
df.to_csv(root/'rapid-reversals-1s.csv',index=False)
print(df.second_replay.value_counts(),flush=True)
