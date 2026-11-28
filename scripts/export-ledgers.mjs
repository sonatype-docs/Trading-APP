import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {appendBlock,gapIndex,run,summary,columns} from '../dist/simulator.mjs';
const root=new URL('../dist/',import.meta.url),manifest=JSON.parse(fs.readFileSync(new URL('history/manifest.json',root)));
const prices=new Int32Array(4*manifest.reduce((a,b)=>a+b[1],0));let offset=0;
for(const [name,n] of manifest){const b=gunzipSync(fs.readFileSync(new URL('history/'+name,root)));appendBlock(prices,offset,b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength));offset+=n*4;}
const {headers,exportRow}=await import('../dist/ledger.mjs');
const {createGzip}=await import('node:zlib');
const {pipeline}=await import('node:stream/promises');
const gaps=gapIndex(prices);
const folder=process.argv[2];
for(const rr of [2,3,4]){
 async function* chunks(){
  yield 'rr,'+headers.join(',')+'\n';
  for(let m=0;m<1440;m++){
   const rows=run(prices,gaps,m,rr,true).ledger;
   yield rows.map(row=>rr+','+exportRow(row).join(',')).join('\n')+'\n';
  }
 }
 await pipeline(chunks(),createGzip({level:2}),fs.createWriteStream(folder+'/BTCUSDT_'+rr+'R_daily_ledger.csv.gz'));
}
