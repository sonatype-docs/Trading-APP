import concurrent.futures as cf,datetime as dt,json,pathlib,time,urllib.request,random
base=pathlib.Path(__file__).resolve().parents[2]/'dist'
cache=pathlib.Path(__import__('sys').argv[1]);cache.mkdir(parents=True,exist_ok=True)
rows=[r for r in json.loads((base/'winner.json').read_text())['ledger'] if r[1] and r[15]!=None]
targets=sorted(random.Random(2117).sample(rows,80))
def fetch(row):
 t=1637193600000+row[8]*60000
 path=cache/f'{t}.json'
 for attempt in range(3):
  try:
   if path.exists():return
   u=f'https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1s&startTime={t}&endTime={t+59999}&limit=60'
   with urllib.request.urlopen(u,timeout=18) as f: data=json.load(f)
   if [r[0] for r in data]!=list(range(t,t+60000,1000)):raise ValueError('incomplete')
   path.write_text(json.dumps(data));return
  except Exception as e:time.sleep(1+attempt)
 print('Unavailable',t,flush=True)
with cf.ThreadPoolExecutor(8) as ex:list(ex.map(fetch,targets))
print('Saved',len(list(cache.glob('*.json'))),flush=True)
