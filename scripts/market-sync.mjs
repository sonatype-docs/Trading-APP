import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
export function startMarketSync(root){
 let running=false;
 const sync=()=>{
  if(running)return;
  const symbols=['XAUUSD','XAGUSD','NAS100','US500'],today=Math.floor(Date.now()/86400000)*86400000;
  try{
   const manifests=symbols.map(symbol=>JSON.parse(fs.readFileSync(path.join(root,'dist/markets',symbol,'manifest.json'))));
   if(manifests.some(meta=>(meta.processedDays??0)<meta.requestedDays))return; // The initial supervised import owns recovery.
   if(manifests.every(meta=>(meta.requestedEnd??meta.end)>=today))return;
  }catch{return;}
  running=true;
  const log=fs.createWriteStream(path.join(root,'local-data/dukascopy/daily-sync.log'),{flags:'a'});
  const child=spawn('python3',[path.join(root,'scripts/complete-market-import.py')],{cwd:root});child.stdout.pipe(log,{end:false});child.stderr.pipe(log,{end:false});
  const finish=()=>{running=false;log.end();};child.on('error',finish);child.on('close',finish);
 };
 sync();const timer=setInterval(sync,3600000);timer.unref();return ()=>clearInterval(timer);
}
