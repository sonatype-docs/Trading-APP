"""Keep the current four-market acquisition running through source reconciliation and archive audit."""
import datetime as dt,json,pathlib,subprocess,sys,time
ROOT=pathlib.Path(__file__).resolve().parents[1]
SYMBOLS=['XAUUSD','XAGUSD','NAS100','US500']
def run(script):subprocess.run([sys.executable,str(ROOT/'scripts'/script)],cwd=ROOT,check=True)
while True:
 try:
  run('fetch-markets.py')
  manifests=[json.loads((ROOT/'dist/markets'/s/'manifest.json').read_text()) for s in SYMBOLS]
  transient=[issue for m in manifests for issue in m['unavailableDays'] if 'HTTP 404' not in issue['error']]
  if transient:
   print('Unresolved network failures:',len(transient),'; retrying in 5 minutes',flush=True);time.sleep(300);continue
  run('pack-market-prices.py');run('report-markets.py');run('audit-market-packed.py')
  result={'finished':dt.datetime.now(dt.timezone.utc).isoformat(),'sourceRequestsFinished':True,'allSourceDaysAvailable':all(m.get('complete') for m in manifests),'unavailableDays':{m['symbol']:m['unavailableDays'] for m in manifests}}
  (ROOT/'reports/market-import-completion.json').write_text(json.dumps(result,indent=2))
  print('All source days processed; packed data reconciled. See market-import-completion.json for source gaps.',flush=True)
  break
 except Exception as error:
  print('Acquisition retry after failure:',str(error),flush=True);time.sleep(300)
