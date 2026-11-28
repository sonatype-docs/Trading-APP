"""Publish cached source days using the importer's coverage and flat-record policy."""
import datetime as dt,fcntl,importlib.util,pathlib
ROOT=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('market_import',ROOT/'scripts/fetch-markets.py')
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
lockpath=ROOT/'local-data/dukascopy/import.lock';lockpath.parent.mkdir(parents=True,exist_ok=True)
with lockpath.open('a') as lock:
 try:fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
 except BlockingIOError:raise SystemExit('The running importer already publishes cached candles; no concurrent publication needed.')
 total=(module.END-module.START).days
 for symbol in module.SYMBOLS:
  target=ROOT/'dist/markets'/symbol/'manifest.json'
  if target.exists():
   import json
   current=json.loads(target.read_text())
   if current.get('complete') and current.get('requestedDays')==total:continue
  cached=len(list((ROOT/'local-data/dukascopy'/symbol).glob('*.json')))
  if cached:module.publish(symbol,[],cached,total)
