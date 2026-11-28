"""Prepare the explicitly approved raw/aggregate trade source decision for 2021-12-24 05:00 UTC."""
import csv, gzip, hashlib, io, json, pathlib, urllib.request, zipfile, array
from decimal import Decimal
ROOT=pathlib.Path(__file__).resolve().parents[1];CACHE=ROOT/'.cache/intrabars/aggtrades';T=1640322000000

def archive(kind,name):
    url=f'https://data.binance.vision/data/spot/daily/{kind}/BTCUSDT/BTCUSDT-{kind}-2021-12-24.zip'
    raw=(CACHE/name).read_bytes()
    with urllib.request.urlopen(url+'.CHECKSUM',timeout=30) as r:expected=r.read().decode().split()[0]
    if hashlib.sha256(raw).hexdigest()!=expected:raise ValueError('Source checksum mismatch')
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        with z.open(z.namelist()[0]) as f:
            rows=[r for r in csv.reader(io.TextIOWrapper(f)) if T<=int(r[4 if kind=='trades' else 5])<T+60000]
    price=[Decimal(r[1]) for r in rows]
    volume=sum(Decimal(r[2]) for r in rows)
    count=len(rows) if kind=='trades' else sum(int(r[4])-int(r[3])+1 for r in rows)
    bars={}
    for r,p in zip(rows,price):
        ts=int(r[4 if kind=='trades' else 5]);bucket=ts//10000*10000
        if bucket not in bars:bars[bucket]=[p,p,p,p]
        else:bars[bucket][1]=max(bars[bucket][1],p);bars[bucket][2]=min(bars[bucket][2],p);bars[bucket][3]=p
    return dict(url=url,sha256=expected,tradeCount=count,volumeSats=int(volume*100000000),ohlc=[int(p*100) for p in [price[0],max(price),min(price),price[-1]]],bars={str(t):[int(p*100) for p in b] for t,b in bars.items()})
raw=archive('trades','2021-12-24-trades.zip');agg=archive('aggTrades','2021-12-24.zip')
for key in ['tradeCount','volumeSats','ohlc','bars']:
    if raw[key]!=agg[key]:raise ValueError('Trade archives disagree: '+key)
proposal=next(p for p in json.loads((ROOT/'reports/proposed-candle-corrections.json').read_text()) if p['start']==T)
proposal.update(currentMinuteOHLC=proposal['proposedOHLC'],currentMinuteVolumeSats=proposal['proposedVolumeSats'],proposedOHLC=raw['ohlc'],proposedVolumeSats=raw['volumeSats'],agreement=True,agreementBasis='Raw and aggregate trade archives agree on every 10-second OHLC, trade count and volume',sourceDecision='User explicitly selected both agreeing trade archives and requested recording the derived-candle disagreement',rawTradeSource=raw,aggregateTradeSource=agg)
(ROOT/'reports/trade-source-correction.json').write_text(json.dumps([proposal],indent=2))
print('Verified raw/aggregate agreement:',raw['tradeCount'],'trades;',raw['ohlc'],'cents;',raw['volumeSats'],'satoshis')
