"""Reproduce the locked 21:17 UTC, fixed-$100 study from packed spot candles.
Optional argument: directory of public Binance 1s kline JSON files named by entry-minute epoch ms.
"""
import gzip,json,sys
from pathlib import Path
from datetime import datetime,timezone
import numpy as np
import pandas as pd
ROOT=Path(__file__).resolve().parents[2]/'dist'
START=1637193600000
clock=1277
chunks=[np.cumsum(np.frombuffer(gzip.decompress((ROOT/'history'/f).read_bytes()),dtype='<i4').reshape(n,4),axis=0) for f,n in json.loads((ROOT/'history/manifest.json').read_text())]
prices=np.concatenate(chunks)
def date(i):
 return datetime.fromtimestamp((START+i*60000)/1000,timezone.utc)
def sim(i,rr=4,sec=None,delay=False,ticks=0):
 end=i+1440
 if end>len(prices) or i<1461*1440<end or not prices[i:end,0].all():return
 _,h,l,_=prices[i]
 if h==l:return
 direction=0;pending=0;amb=False;both=False
 for j in range(i+1,end):
  bars=[prices[j]] if sec is None or j!=sec[0] else sec[1]
  for o,hi,lo,c in bars:
   fresh=direction==0
   if fresh:
    if delay:
     if not pending:
      pending=1 if c>h else -1 if c<l else 0
      continue
     direction=pending;entry=o;stop=l if direction==1 else h
     if direction*(entry-stop)<=0:return
    else:
     if hi<h+max(ticks,1) and lo>l-max(ticks,1):continue
     both=bool(hi>h and lo<l and l<=o<=h)
     direction=-1 if o<=l-max(ticks,1) or hi<h+max(ticks,1) else 1
     entry=max(h+ticks,o) if direction==1 else min(l-ticks,o)
     stop=l if direction==1 else h
    entrybar=j;risk=abs(entry-stop);goal=entry+direction*rr*risk
   st=lo<=stop if direction==1 else hi>=stop
   win=hi>=goal if direction==1 else lo<=goal
   if not st and not win and j+1<end:continue
   amb=bool((st and fresh) or (st and win))
   exit=(stop if fresh else min(stop,o) if direction==1 else max(stop,o)) if st else goal if win else c
   return dict(i=i,pnl=float(100*direction*(exit-entry)/risk),side='Long' if direction==1 else 'Short',entrybar=entrybar,exitbar=j,entry=float(entry/100),stop=float(stop/100),ex=float(exit/100),risk=float(risk/100),notional=float(100*entry/risk),turn=float(100*(entry+exit)/risk),amb=amb,both=both)
def stats(x):
 a=np.asarray(x,dtype=float); eq=np.r_[0,np.cumsum(a)]; loss=-a[a<0].sum()
 return dict(n=len(a),pnl=float(a.sum()),dd=float((np.maximum.accumulate(eq)-eq).max()),win=float((a>0).mean()*100),avg=float(a.mean()),pf=float(a[a>0].sum()/loss) if loss else None)
d=pd.DataFrame([t for i in range(clock,len(prices),1440) if (t:=sim(i))]);d['year']=[sum(dt>=datetime(y,11,18,tzinfo=timezone.utc) for y in (2022,2023,2024,2025)) for dt in map(date,d.i)]
train=d[d.year<4];test=d[d.year==4];hold=test.pnl.to_numpy()
winner=json.loads((ROOT/'winner.json').read_text());ref=[r for r in winner['ledger'] if r[15]!=None]
assert np.array_equal(d.i,[r[0] for r in ref]) and np.allclose(d.pnl,[r[15] for r in ref]) and np.array_equal(d.side,[r[6] for r in ref])
results=pd.read_csv(ROOT/'results.csv')
report={'years':[stats(x.pnl) for _,x in d.groupby('year')],'train':stats(train.pnl),'test':stats(hold),'full':stats(d.pnl),'side':{k:stats(v.pnl) for k,v in test.groupby('side')}}
report['rr']=[]
for rr in [2,3,4]:
 r=results.query('minute_utc==1277 and rr==@rr').iloc[0]
 report['rr'].append([rr,r.train_pnl_usd,r.test_pnl_usd,r.test_dd_usd,r.test_win_pct])
report['neighbors']=[]
for radius in [1,5,15,30,720]:
 pop=results[(results.rr==4)&(results.minute_utc!=clock)]
 if radius<720:pop=pop[abs(pop.minute_utc-clock)<=radius]
 v=pop.test_pnl_usd
 report['neighbors'].append([radius,len(v),v.median(),v.min(),v.max(),int((v>0).sum())])
report['rank']=int((results.query('rr==4').test_pnl_usd>hold.sum()).sum()+1)
report['costs']=[[bp,*[stats(test.pnl-test.turn*bp/10000)[k] for k in ('pnl','dd')]] for bp in [0,.1,.25,.5,1,2]]
report['breakeven']=hold.sum()/test.turn.sum()*10000
report['notional']=list(np.quantile(test.notional,[.5,.9,.99,1]))
report['stop']=list(np.quantile(test.risk,[0,.5,.9]))
report['caps']=[[cap, int((test.notional>cap).sum()), stats(test.pnl*np.minimum(1,cap/test.notional))['pnl']] for cap in [10000,50000,100000]]
report['bootstrap']=[]
for block in (7,14,28):
 rng=np.random.default_rng(2117);paths=hold[(rng.integers(0,len(hold),size=(10000,int(np.ceil(len(hold)/block)),1))+np.arange(block))%len(hold)].reshape(10000,-1)[:,:len(hold)]
 eq=np.column_stack([np.zeros(10000),paths.cumsum(axis=1)]);dd=(np.maximum.accumulate(eq,axis=1)-eq).max(axis=1)
 report['bootstrap'].append([block,*np.quantile(paths.mean(axis=1),[.025,.975]),np.quantile(dd,.95)])
report['amb']=int(test.amb.sum());report['both']=int(test.both.sum())
delayed=[v['pnl'] for i in range(1461*1440+clock,len(prices),1440) if (v:=sim(i,delay=True))]
report['delayed']=stats(delayed)
monthly=test.groupby([date(i).strftime('%Y-%m') for i in test.i]).pnl.sum()
report['monthly']=[[k,float(v)] for k,v in monthly.items()]
report['duration']=list(np.quantile(test.exitbar-test.entrybar,[.5,.9]))
report['zero_hold']=int((test.exitbar==test.entrybar).sum())
report['weeks']=list(np.quantile(np.convolve(hold,np.ones(30),'valid'),[0,.5,1]))
report['ticks']=[]
for ticks in [1,2,5]:
 vals=[v['pnl'] for i in test.i if (v:=sim(int(i),ticks=ticks))]
 report['ticks'].append([ticks,*[stats(vals)[k] for k in ('n','pnl','dd','win')]])
report['sized']=[]
for cap in [10000,50000,100000]:
 scale=np.minimum(1,cap/test.notional)
 report['sized'].append([cap,*[float((scale*(test.pnl-test.turn*bp/10000)).sum()) for bp in (0,.1,1,5)]])
report['ranges']=[]
for a,b in [(0,.1),(.1,1),(1,10),(10,50),(50,1e20)]:
 trades=test[(test.risk>=a)&(test.risk<b)]
 report['ranges'].append([a,b,len(trades),float(trades.pnl.sum()),float(trades.turn.sum()/test.turn.sum()*100)])
report['monthly_ist']=[[k,float(v)] for k,v in test.groupby([(date(i)+pd.Timedelta(minutes=330)).strftime('%Y-%m') for i in test.i]).pnl.sum().items()]
near=[]
for m in range(clock-5,clock+6):
 if m==clock:continue
 near.append([v['pnl'] if (v:=sim(int(i)+m-clock)) else np.nan for i in test.i])
diff=hold-np.nanmean(near,axis=0)
rng=np.random.default_rng(2117)
ids=(rng.integers(0,len(diff),size=(10000,52,1))+np.arange(7))%len(diff)
report['excess']=[float(diff.mean()),*np.quantile(diff[ids.reshape(10000,-1)].mean(axis=1),[.025,.975])]
samples=[]
if len(sys.argv)>1:
 for f in sorted(Path(sys.argv[1]).glob('*.json')):
  j=(int(f.stem)-START)//60000;t=test[test.entrybar==j].iloc[0]
  rows=json.loads(f.read_text());bars=[np.rint(np.array(r[1:5],dtype=float)*100).astype(int) for r in rows if int(r[8])>0]
  if not bars:continue
  a=np.asarray(bars)
  if not np.array_equal([a[0,0],max(a[:,1]),min(a[:,2]),a[-1,3]],prices[j]):continue
  v=sim(int(t.i),sec=(j,bars));samples.append([date(int(t.i)).strftime('%Y-%m-%d'),t.pnl,v['pnl'],t.side,v['side']])
report['sample']=samples
(ROOT/'audit.json').write_text(json.dumps(report,default=lambda x:x.item(),separators=(',',':'),allow_nan=False))
print(json.dumps({k:v for k,v in report.items() if k!='sample'},default=lambda x:x.item()),'samples',len(samples),flush=True)
