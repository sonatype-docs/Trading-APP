"""Encode monthly OHLC prices as integer cents for the breakout simulator."""
import gzip
import json
import sys
from pathlib import Path
import numpy as np
import pandas as pd

root = Path(__file__).resolve().parents[1] / 'dist/history'
root.mkdir(exist_ok=True)
start = 1637193600000
end = 1794960000000
prices = np.zeros(((end-start)//60000, 4), dtype='<i4')
for chunk in pd.read_csv(sys.argv[1], usecols=['open_time_ms','open','high','low','close'], chunksize=100000):
    chunk = chunk[chunk.open_time_ms.between(start,end-1)]
    values = chunk[['open','high','low','close']].to_numpy()*100
    rounded = np.rint(values)
    assert np.allclose(values,rounded,rtol=0,atol=0.000001)
    prices[(chunk.open_time_ms.to_numpy()-start)//60000] = rounded
manifest = []
for i in range(0,len(prices),44640):
    block = prices[i:i+44640]
    # Delta encode each price series for smaller downloads.
    delta = np.diff(block,axis=0,prepend=np.zeros((1,4),dtype='<i4'))
    name = f'{i}.dat'
    (root/name).write_bytes(gzip.compress(delta.astype('<i4').tobytes(),compresslevel=4,mtime=0))
    manifest.append([name,len(block)])
(root/'manifest.json').write_text(json.dumps(manifest))
