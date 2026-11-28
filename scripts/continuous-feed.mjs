import {mkdir,readFile,readdir,rename,writeFile} from 'node:fs/promises';
import path from 'node:path';

const minute=60000;
const origin='https://data-api.binance.vision/api/v3/';
const dayName=t=>new Date(t).toISOString().slice(0,10)+'.json';

export function decodeKlines(raw,from,until){
 if(!Array.isArray(raw))throw Error('Unexpected Binance response');
 let previous=from-minute;
 return raw.map(k=>{
  const [time,o,h,l,c,v,close]=k;
  const prices=[o,h,l,c].map(value=>Math.round(Number(value)*100));
  const sats=Math.round(Number(v)*1e8);
  if(![o,h,l,c,v].every(value=>typeof value==='string'&&/^\d+(?:\.\d+)?$/.test(value))||
    !Number.isSafeInteger(time)||time%minute||time<=previous||time<from||time>=until||
    !Number.isSafeInteger(close)||close<time||close>=time+minute||
    !prices.every(p=>Number.isSafeInteger(p)&&p>0&&p<=2147483647)||
    prices[1]<Math.max(...prices)||prices[2]>Math.min(...prices)||
    !Number.isSafeInteger(sats)||sats<0)throw Error('Invalid Binance minute candle');
  previous=time;return [time,...prices,sats,close];
 });
}

export async function openFeed(directory,archiveEnd){
 await mkdir(directory,{recursive:true});
 const files=(await readdir(directory)).filter(f=>/^\d{4}-\d\d-\d\d\.json$/.test(f)).sort();
 const readDay=async file=>JSON.parse(await readFile(path.join(directory,file),'utf8'));
 let latest=files.length?(await readDay(files.at(-1))).at(-1)[0]:archiveEnd-minute;
 let checked=null,error=null,busy=false,retryAt=0;
 async function get(route){
  const r=await fetch(origin+route,{signal:AbortSignal.timeout(15000)});
  if(!r.ok){
   if(r.status===429||r.status===418)retryAt=Date.now()+Math.max(60,Number(r.headers.get('retry-after'))||120)*1000;
   throw Error('Binance HTTP '+r.status);
  }
  return r.json();
 }
 async function sync(){
  if(busy||Date.now()<retryAt)return;
  busy=true;
  try{
   const {serverTime}=await get('time');if(!Number.isSafeInteger(serverTime))throw Error('Invalid exchange clock');
   const until=Math.floor(serverTime/minute)*minute;
   while(latest+minute<until){
    const from=latest+minute;
    const rows=decodeKlines(await get('klines?symbol=BTCUSDT&interval=1m&limit=1000&startTime='+from+'&endTime='+(until-1)),from,until);
    if(!rows.length)throw Error('Awaiting completed candles from Binance');
    for(let i=0;i<rows.length;){
     const file=dayName(rows[i][0]),existing=files.at(-1)===file;
     const chunk=existing?await readDay(file):[];
     do{chunk.push(rows[i++]);}while(i<rows.length&&dayName(rows[i][0])===file);
     const target=path.join(directory,file);
     await writeFile(target+'.tmp',JSON.stringify(chunk));await rename(target+'.tmp',target);
     if(!existing)files.push(file);latest=chunk.at(-1)[0];
    }
   }
   error=null;
  }catch(e){error=e.message;}finally{busy=false;checked=Date.now();}
 }
 async function page(from){
  // Read only a few UTC days per response, including after a long outage.
  if(from>latest)return {rows:[],latest,checked,error,busy,archiveEnd};
  const names=files.filter(f=>f>=dayName(from)&&f<=dayName(latest)).slice(0,4);
  const rows=(await Promise.all(names.map(readDay))).flat().filter(r=>r[0]>=from);
  return {rows,latest,checked,error,busy,archiveEnd};
 }
 return {sync,page};
}
