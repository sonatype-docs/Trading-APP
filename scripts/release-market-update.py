"""Supervise the authorized download -> audit -> ticker backtests -> APK -> phone update."""
import datetime as dt,json,os,pathlib,shutil,subprocess,sys,time,urllib.request
ROOT=pathlib.Path(__file__).resolve().parents[1]
NODE=pathlib.Path('/Users/babblu/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/bin/node')
SDK=pathlib.Path('/Users/babblu/Library/Android/sdk');ADB=SDK/'platform-tools/adb'
SYMBOLS=['XAUUSD','XAGUSD','NAS100','US500'];STATUS=ROOT/'dist/markets/delivery-status.json'
LOGPATH=ROOT/'local-data/dukascopy/delivery.log';LOGPATH.parent.mkdir(parents=True,exist_ok=True)
LOG=LOGPATH.open('a',buffering=1);started=dt.datetime.now(dt.timezone.utc).isoformat()
def status(phase,message,**fields):
 value={'phase':phase,'message':message,'started':started,'updated':dt.datetime.now(dt.timezone.utc).isoformat(),**fields}
 STATUS.parent.mkdir(parents=True,exist_ok=True);tmp=STATUS.with_suffix('.tmp');tmp.write_text(json.dumps(value,indent=2));tmp.replace(STATUS)
 print(value['updated'],phase,message,flush=True);print(json.dumps(value),file=LOG,flush=True)
def run(args,cwd=ROOT,env=None):
 print('RUN',args,file=LOG,flush=True);subprocess.run(list(map(str,args)),cwd=cwd,env=env,stdout=LOG,stderr=subprocess.STDOUT,check=True)
def alive_url(url):
 try:
  with urllib.request.urlopen(url,timeout=3) as response:return response.status==200
 except Exception:return False
def snapshot():
 rows={}
 for symbol in SYMBOLS:
  try:
   meta=json.loads((ROOT/'dist/markets'/symbol/'manifest.json').read_text());rows[symbol]={'cachedSourceDays':len(list((ROOT/'local-data/dukascopy'/symbol).glob('*.json'))),'requestedDays':meta['requestedDays'],'publishedActiveCandles':meta['count']}
  except Exception:pass
 return rows
server=None;chrome=None
try:
 # Acquisition is resumed from existing daily caches. No periodic app automation is created.
 while True:
  status('downloading','Fetching the remaining real minute files; respecting source rate limits',markets=snapshot())
  acquisition=subprocess.Popen([sys.executable,'-u',str(ROOT/'scripts/complete-market-import.py')],cwd=ROOT,stdout=LOG,stderr=subprocess.STDOUT)
  while acquisition.poll() is None:
   time.sleep(30);status('downloading','Acquisition active; saved source files are retained across retries',markets=snapshot())
  if acquisition.returncode:raise RuntimeError('Historical acquisition process failed; see delivery.log')
  manifests=[json.loads((ROOT/'dist/markets'/symbol/'manifest.json').read_text()) for symbol in SYMBOLS]
  today=int(dt.datetime.now(dt.timezone.utc).replace(hour=0,minute=0,second=0,microsecond=0).timestamp()*1000)
  if all(meta.get('requestedEnd',meta['end'])>=today for meta in manifests):break
 status('auditing','Reconciling packed OHLC, volume, source timestamps, and coverage',markets=snapshot())
 run([sys.executable,'scripts/report-markets.py']);run([sys.executable,'scripts/audit-market-packed.py'])
 run([NODE,'--test',*sorted(str(file) for file in (ROOT/'tests').glob('*.test.mjs'))])
 if not alive_url('http://127.0.0.1:4173/index.html'):
  server=subprocess.Popen([str(NODE),'scripts/serve.mjs'],cwd=ROOT,stdout=LOG,stderr=subprocess.STDOUT)
  for _ in range(30):
   if alive_url('http://127.0.0.1:4173/index.html'):break
   time.sleep(1)
  else:raise RuntimeError('Local chart server did not start')
 if not alive_url('http://127.0.0.1:9228/json/version'):
  chrome=subprocess.Popen(['/Applications/Google Chrome.app/Contents/MacOS/Google Chrome','--headless=new','--remote-debugging-port=9228','--user-data-dir=/tmp/btc-market-verify-profile','--no-first-run','--no-default-browser-check','about:blank'],stdout=LOG,stderr=subprocess.STDOUT)
  for _ in range(30):
   if alive_url('http://127.0.0.1:9228/json/version'):break
   time.sleep(1)
  else:raise RuntimeError('Isolated chart verification browser did not start')
 ui_env=os.environ.copy();ui_env['FULL_MARKET_VERIFY']='1'
 for symbol in ['BTCUSDT',*SYMBOLS]:
  status('verifying',symbol+': checking chart, 5m/15m results, full-history 5m backtest, ledger totals, and ticker navigation')
  run([NODE,'scripts/check-market-ui.mjs',symbol],env=ui_env)
 status('building','All ticker and strategy checks passed; packaging the complete archives into Android')
 build_env=os.environ.copy();build_env['ANDROID_HOME']=str(SDK);run(['./gradlew','assembleDebug'],cwd=ROOT/'android',env=build_env)
 apk=ROOT/'android/app/build/outputs/apk/debug/app-debug.apk'
 while True:
  output=subprocess.check_output([str(ADB),'devices','-l'],text=True)
  devices=[line.split()[0] for line in output.splitlines() if '\tdevice' in line or ' device ' in line]
  samsung=[line.split()[0] for line in output.splitlines() if 'model:SM_S928B' in line and ('\tdevice' in line or ' device ' in line)]
  device=None
  for candidate in samsung:
   try:
    serial=subprocess.check_output([str(ADB),'-s',candidate,'shell','getprop','ro.serialno'],text=True,timeout=10).strip()
    if serial=='RZCY314QKZM':device=candidate;break
   except Exception:pass
  if device:break
  status('waiting-for-phone','Verified APK is ready; waiting for the authorized Samsung S24 Ultra ADB connection',apk=str(apk));time.sleep(30)
 status('installing','Installing over the existing app while preserving its private data and preferences',device=device,apk=str(apk))
 run([ADB,'-s',device,'install','-r',apk])
 run([ADB,'-s',device,'shell','monkey','-p','com.btcusdt.lab','-c','android.intent.category.LAUNCHER','1'])
 time.sleep(3)
 resumed=subprocess.check_output([str(ADB),'-s',device,'shell','dumpsys','activity','activities'],text=True)
 if not any('com.btcusdt.lab/.MainActivity' in line for line in resumed.splitlines() if 'ResumedActivity' in line):raise RuntimeError('APK installed but app launch could not be confirmed')
 package=subprocess.check_output([str(ADB),'-s',device,'shell','dumpsys','package','com.btcusdt.lab'],text=True)
 if 'versionName=1.1' not in package:raise RuntimeError('Unexpected app version after update')
 gaps={meta['symbol']:meta.get('unavailableDays',[]) for meta in manifests}
 status('installed','Android 1.1 installed and app launch confirmed; source gap details retained in the coverage report',device=device,apk=str(apk),allSourceDaysAvailable=all(meta.get('complete') for meta in manifests),unavailableDays=gaps)
except Exception as error:
 status('needs-attention',str(error),log=str(LOGPATH));raise
finally:
 if chrome:chrome.terminate()
 # Keep an owned local server available for reviewing the verified result.
 LOG.close()
