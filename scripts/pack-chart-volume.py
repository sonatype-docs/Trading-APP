"""Package BTC volume and the partial UTC day following the backtest sample."""
from pathlib import Path
import sys, gzip, json
import numpy as np
import pandas as pd

root = Path(__file__).resolve().parents[1] / "dist"
meta = json.loads((root/"coverage.json").read_text())
minutes = meta["expected"]
volume = np.zeros(minutes, dtype="<f8")
tail_start = sum(r[1] for r in json.loads((root/"history/manifest.json").read_text()))
tail = []
for chunk in pd.read_csv(sys.argv[1], usecols=["open_time_ms","open","high","low","close","volume_btc"],chunksize=100000):
    i = (chunk.open_time_ms.to_numpy()-meta["start"])//60000
    volume[i] = np.rint(chunk.volume_btc * 100_000_000)
    for offset, row in zip(i[i>=tail_start],chunk.loc[i>=tail_start,["open","high","low","close"]].to_numpy()):
        tail.append([int(offset),*np.rint(row*100).astype(int).tolist()])
(root/"history/volume-sats.dat").write_bytes(gzip.compress(volume.tobytes(),compresslevel=4,mtime=0))
(root/"history/tail.json").write_text(json.dumps(tail,separators=(",",":")))
