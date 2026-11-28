"""Counterfactual stop replay for the archived 21:17 UTC 4R signals."""
import csv,gzip,json
from pathlib import Path
from datetime import datetime,timezone,timedelta
import numpy as np
import pandas as pd
root=Path(__file__).resolve().parents[2]/'dist'
base=datetime(2021,11,18,tzinfo=timezone.utc)
def stamp(i):return (base+timedelta(minutes=int(i))).strftime('%Y-%m-%d %H:%M')
def save(name,rows):
 with (root/name).open('w',newline='') as f:
  w=csv.DictWriter(f,fieldnames=list(rows[0]));w.writeheader();w.writerows(rows)
manifest=json.loads((root/'history/manifest.json').read_text())
bars=np.concatenate([np.frombuffer(gzip.decompress((root/'history'/f).read_bytes()),dtype='<i4').reshape(n,4).cumsum(axis=0) for f,n in manifest])
ledger=json.loads((root/'winner.json').read_text())['ledger']
grid=[0,.1,.25,.5,1,2,3,5,10,15,20,25,30,40,50,75,100]
cases=[];fills=[]
for row in ledger:
 i,p,_,_,_,_,side,old,entrybar,en,sl,tp,_,exitbar,_,oldpnl,_=row
 if oldpnl is None:continue
 sign=1 if side=='Long' else -1
 en,sl,tp=(int(round(x*100)) for x in (en,sl,tp))
 # In signed coordinates larger means more favorable for either direction.
 op,hi,lo,cl=(bars[entrybar:i+1440]*sign).T
 good,bad=(hi,lo) if sign==1 else (lo,hi)
 entry,stop,target=en*sign,sl*sign,tp*sign
 if old=='Stop':
  j=exitbar-entrybar;future=np.flatnonzero(good[j+1:]>=target)
  dt=int(future[0]+1) if len(future) else None
  # Exclude the target-touch bar for lower bound, include it for upper bound.
  depth=max(0,stop-int(min(bad[j:j+dt]))) /100 if dt else None
  upper=max(0,stop-int(min(bad[j:j+dt+1]))) /100 if dt else None
  cases.append(dict(reference_utc=stamp(i),period=['Train','Holdout'][p],side=side,entry_utc=stamp(entrybar),entry=en/100,stop=sl/100,target=tp/100,stop_utc=stamp(exitbar),stop_bar_overshoot=(stop-int(bad[j]))/100,stop_bar_also_touched_target=int(good[j]>=target),later_tp_utc=stamp(exitbar+dt) if dt else '',minutes_to_later_tp=dt,overshoot_through_prior_bar=depth,overshoot_including_tp_bar=upper))
 for buf in grid:
  newstop=stop-buf*100;risk=entry-newstop
  stops=np.flatnonzero(bad<=newstop)
  for mode in ['Original TP','Reset 4R']:
   goal=target if mode=='Original TP' else entry+4*risk
   wins=np.flatnonzero(good>=goal)
   js=int(stops[0]) if len(stops) else len(op);jw=int(wins[0]) if len(wins) else len(op)
   if js<=jw and js<len(op):k=js;out='Stop';ex=newstop if k==0 else min(newstop,op[k])
   elif jw<len(op):k=jw;out='Target';ex=goal
   else:k=len(op)-1;out='Expiry';ex=cl[-1]
   pnl=float(100*(ex-entry)/risk)
   if buf==0:assert abs(oldpnl-pnl)<1e-6 and old==out and exitbar==entrybar+k
   fills.append(dict(reference_utc=stamp(i),period=['Train','Holdout'][p],side=side,buffer=buf,mode=mode,old=old,out=out,pnl=pnl,oldpnl=oldpnl,exit_utc=stamp(entrybar+k),stop=newstop*sign/100,target=goal*sign/100,qty=10000/risk))
save('stopped-cases.csv',cases);save('stop-replays.csv',fills)
f=pd.DataFrame(fills);stats=[]
for (period,mode,buf),g in f.groupby(['period','mode','buffer']):
 a=g.pnl.to_numpy();eq=np.r_[0,a.cumsum()];dd=float(max(np.maximum.accumulate(eq)-eq))
 stats.append(dict(period=period,mode=mode,buffer=float(buf),trades=len(g),pnl=float(sum(a)),dd=dd,win=float(100*(a>0).mean()),pf=float(a[a>0].sum()/-a[a<0].sum()),rescued=int(((g.old=='Stop')&(g.out=='Target')).sum()),lost=int(((g.old=='Target')&(g.out=='Stop')).sum()),score=float(sum(a)/dd)))
leaders={}
for mode in ['Reset 4R','Original TP']:
 best=max((s for s in stats if s['period']=='Train' and s['mode']==mode),key=lambda s:s['score'])
 g=f[(f['mode']==mode)&(f.buffer==best['buffer'])].copy()
 g['year']=g.reference_utc.map(lambda d:sum(d[:10]>=f'{y}-11-18' for y in range(2022,2026))+1)
 g['original_width']=g.reference_utc.map({stamp(r[0]):abs(r[9]-r[10]) for r in ledger if r[15]!=None})
 h=g[g.period=='Holdout'];delta=(h.pnl-h.oldpnl).to_numpy()
 rng=np.random.default_rng(2117)
 ix=(rng.integers(0,len(h),size=(10000,52,1))+np.arange(7))%len(h)
 leaders[mode]=dict(buffer=best['buffer'],annual=g.groupby('year')[['pnl','oldpnl']].sum().values.tolist(),delta_ci=np.quantile(delta[ix.reshape(10000,-1)].sum(axis=1),[.025,.975]).tolist(),width=[[label,len(t),float(t.oldpnl.sum()),float(t.pnl.sum())] for label,t in [('Below $1',h[h.original_width<1]),('$1 or more',h[h.original_width>=1])]])
report={'stats':stats,'cases':cases,'leaders':leaders}
(root/'stop-study.json').write_text(json.dumps(report,separators=(',',':')))
for p in ['Train','Holdout']:
 c=pd.DataFrame(cases).query('period==@p');v=c.minutes_to_later_tp
 print(p,len(c),[(h,int((v<=h).sum())) for h in [1,5,15,60,9999]],'amb',c.stop_bar_also_touched_target.sum(),'exact',sum(c.stop_bar_overshoot==0))
print(pd.DataFrame(stats).query('period=="Holdout"').to_string(index=False))
print('train leaders',pd.DataFrame(stats).query('period=="Train"').sort_values('score',ascending=False).groupby('mode').head(1))
