from pathlib import Path
import json
import pandas as pd
import numpy as np
root=Path(__file__).resolve().parents[2]/'dist';path=root/'stop-study.json';d=json.loads(path.read_text())
df=pd.read_csv(root/'rapid-reversals-1s.csv');mapping=df.set_index('reference_utc')
for c in d['cases']:
 if c['reference_utc'] in mapping.index:c['sequence']=mapping.loc[c['reference_utc'],'refined_sequence']
count=df.refined_sequence.value_counts();n=len(df);confirmed=int(count.get('Stop then TP',0));before=int(count.get('TP before stop',0));other=int(count.get('Different first direction',0))
d['secondNote']=f'All {n} holdout cases with a later target within five bars were replayed from entry using traded one-second candles. Ambiguous seconds were checked against ordered Binance aggregate trades where their prices matched the second OHLC. At the original price levels: {confirmed} showed the modeled direction, then stop, then target; {before} reached target before stop; {other} broke in the opposite direction first; {n-confirmed-before-other} remained unresolved. These are observed prices, not verified order fills.'
replay=pd.read_csv(root/'stop-replays.csv').query("period=='Holdout' and mode=='Reset 4R'").copy()
w=json.loads((root/'winner.json').read_text());en={pd.Timestamp(1637193600000+r[0]*60000,unit='ms').strftime('%Y-%m-%d %H:%M'):r[9] for r in w['ledger'] if r[15]!=None}
replay['entry']=replay.reference_utc.map(en);replay['exit']=replay.entry+np.where(replay.side=='Long',1,-1)*replay.pnl/replay.qty
d['cost']=[]
for b,g in replay.groupby('buffer'):
 qscale=np.minimum(1,50000/(g.qty*g.entry))
 d['cost'].append([float(b),float(sum(qscale*g.pnl)),float(sum(qscale*(g.pnl-.0001*g.qty*(g.entry+g.exit))))])
path.write_text(json.dumps(d,separators=(',',':')))
print(d['secondNote'],[(b,round(a),round(c)) for b,a,c in d['cost'] if b in [0,.5,10,20,30]])
print(pd.DataFrame(d['stats']).query('period=="Holdout" and mode=="Reset 4R" and buffer==.5').to_dict('records'))
