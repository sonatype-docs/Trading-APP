import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {runInThisContext} from 'node:vm';
import {createHash} from 'node:crypto';
import {appendBlock,START} from '../dist/simulator.mjs';

const from=Date.parse(process.argv[2]||'2026-11-01'),to=Date.parse(process.argv[3]||'2026-11-08');
const fastDrawings=process.argv[4]!=='baseline';
const meta=JSON.parse(fs.readFileSync('dist/coverage.json'));
if(!(from>=START&&to<=meta.end&&to>from&&from%60000===0&&to%60000===0))throw Error('Choose a minute-aligned range within the packaged archive');
const prices=new Int32Array(meta.expected*4);let offset=0;
for(const [file,count] of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){
 const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));
 appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;
}
for(const [index,...ohlc] of JSON.parse(fs.readFileSync('dist/history/tail.json')))prices.set(ohlc,index*4);
const bytes=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat')),volume=new Float64Array(bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));
const count=(to-from)/60000,values=new Float64Array(count*5),observed=new Uint16Array(count);
for(let i=0;i<count;i++){
 const m=(from-START)/60000+i;values.set(prices.subarray(m*4,m*4+4),i*5);values[i*5+4]=volume[m]/1e8;
 observed[i]=prices[m*4]&&!meta.early_closes.some(([t])=>t===from+i*60000)?1:0;
}
let reply;
const ctx=Object.assign(globalThis,{self:{},console,postMessage:r=>{if(r.type!=='progress')reply=r;}});
for(const name of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','pine-execute.js'])runInThisContext(fs.readFileSync('dist/'+name,'utf8'));
const code=fs.readFileSync(process.env.PINE_STRATEGY||'strategies/Tokyo-London-Four-Zone.pine','utf8'),started=performance.now();
await ctx.self.onmessage({data:{code,step:1,startMs:from,values,observed,fastDrawings,approvedCode:fastDrawings?code:undefined}});
if(reply.type!=='result')throw Error(reply.message);
if(process.env.BENCH_LEDGER)fs.writeFileSync(process.env.BENCH_LEDGER,JSON.stringify(reply));
console.log(JSON.stringify({fastDrawings,bars:count,seconds:(performance.now()-started)/1000,heapMB:process.memoryUsage().heapUsed/1048576,net:reply.net,closed:reply.closed,open:reply.open,
 execution:reply.execution,ledgerHash:createHash('sha256').update(JSON.stringify(reply.trades)).digest('hex'),
 artHash:createHash('sha256').update(JSON.stringify(reply.art)).digest('hex')}));
