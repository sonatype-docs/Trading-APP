"""Compare buffer lift with minute versus second-replayed entries on the prior random 80-trade audit."""
from pathlib import Path
import json,sys,gzip
import numpy as np,pandas as pd
root=Path(__file__).resolve().parents[2]/'dist';cache=Path(sys.argv[1]);path=root/'stop-study.json';data=json.loads(path.read_text())
base=1637193600000
prices=np.concatenate([np.frombuffer(gzip.decompress((root/'history'/f).read_bytes()),dtype='<i4').reshape(n,4).cumsum(axis=0) for f,n in json.loads((root/'history/manifest.json').read_text())])
rows={base+r[8]*60000:r for r in json.loads((root/'winner.json').read_text())['ledger'] if r[15]!=None}
vals=[]
for f in sorted(cache.glob('*.json')):
 r=rows[int(f.stem)];i,j=r[0],r[8];h,l=prices[i,1:3]
 bars=[np.rint(np.array(k[1:5],dtype=float)*100).astype(int) for k in json.loads(f.read_text()) if int(k[8])>0]
 a=np.array(bars)
 assert np.array_equal([a[0,0],max(a[:,1]),min(a[:,2]),a[-1,3]],prices[j])
 seq=np.concatenate((a,prices[j+1:i+1440]))
 for b in [0,.5,2,10,20,30]:
  d=0
  for n,(o,hi,lo,c) in enumerate(seq):
   fresh=d==0
   if fresh:
    if hi<=h and lo>=l:continue
    d=-1 if o<l or hi<=h else 1;e=max(h,o) if d==1 else min(l,o)
    stop=l-b*100 if d==1 else h+b*100;distance=abs(e-stop);target=e+d*4*distance
   sl=lo<=stop if d==1 else hi>=stop;tp=hi>=target if d==1 else lo<=target
   if sl or tp or n==len(seq)-1:
    ex=(stop if fresh else min(stop,o) if d==1 else max(stop,o)) if sl else target if tp else c
    vals.append([pd.Timestamp(base+i*60000,unit='ms').strftime('%Y-%m-%d %H:%M'),b,100*d*(ex-e)/distance]);break
v=pd.DataFrame(vals,columns=['reference_utc','buffer','second_pnl'])
r=pd.read_csv(root/'stop-replays.csv').query("mode=='Reset 4R'")
v=v.merge(r[['reference_utc','buffer','pnl']],validate='one_to_one')
assert len(v)==480
data['sample']=v.groupby('buffer')[['pnl','second_pnl']].sum().reset_index().values.tolist()
path.write_text(json.dumps(data,separators=(',',':')))
print(data['sample'])
