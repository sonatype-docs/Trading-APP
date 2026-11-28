import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {runInThisContext} from 'node:vm';
import {appendBlock,START} from '../dist/simulator.mjs';
import {chartBars} from '../dist/chart-feed.mjs';
import {presetPine,evaluateResult} from '../dist/no-wick-matrix-core.mjs';

const config=JSON.parse(process.env.NW_CONFIG||'{}');
const source=fs.readFileSync('strategies/No-Wick-Retest-Backtest.pine','utf8');
const meta=JSON.parse(fs.readFileSync('dist/coverage.json')),tail=JSON.parse(fs.readFileSync('dist/history/tail.json'));
const prices=new Int32Array(meta.expected*4),volume=new Float64Array(meta.expected);let offset=0;
for(const [file,count] of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
for(const [i,...ohlc] of tail)prices.set(ohlc,i*4);
const vb=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat'));volume.set(new Float64Array(vb.buffer.slice(vb.byteOffset,vb.byteOffset+vb.byteLength)));
const partial=new Set(meta.early_closes.map(([time])=>(time-START)/60000));
let reply;Object.assign(globalThis,{self:{},postMessage:message=>{if(message.type!=='progress')reply=message;}});
for(const file of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','no-wick-retest-native.js','no-wick-native.js','pine-execute.js'])runInThisContext(fs.readFileSync('dist/'+file,'utf8'));
const cache=new Map();
function periodRange(name){const through=Math.floor((meta.end+19800000)/86400000)*86400000-19800000;const yearBefore=(t,n)=>{const d=new Date(t+19800000);d.setUTCFullYear(d.getUTCFullYear()-n);return d.getTime()-19800000;};return {screen:{from:START,through:yearBefore(through,4)},train:{from:START,through:yearBefore(through,2)},validation:{from:yearBefore(through,2),through:yearBefore(through,1)},holdout:{from:yearBefore(through,1),through},full:{from:START,through}}[name];}
async function executeJob({preset,name}){const period=periodRange(name),key=name+'-'+preset.step;let prepared=cache.get(key);if(!prepared){const start=Math.max(0,Math.floor((period.from-START)/60000)-Math.max(2000,...config.direction.map(v=>v*10))*preset.step),end=Math.ceil((period.through-START)/60000),bars=chartBars(prices,volume,preset.step,start,end,partial),base=chartBars(prices,volume,1,bars.start,bars.end,partial);for(const item of [bars,base])for(let i=0;i<item.partial.length;i++)if(item.partial[i])item.observed[i]=0;prepared={bars,base};cache.set(key,prepared);}
 const {bars,base}=prepared,code=presetPine(source,preset,config,period.from,period.through);reply=null;await self.onmessage({data:{code,datasetKey:key,step:preset.step,startMs:START+bars.start*60000,values:bars.values,observed:bars.observed,baseStartMs:START+base.start*60000,baseValues:base.values,baseObserved:base.observed,nativeNoWickStrategy:true}});if(reply?.type!=='result')throw Error(reply?.message??'Missing worker result');if(!reply.execution.nativeNoWickStrategy)throw Error('Pinned evaluator did not engage');const metrics=evaluateResult(reply,preset,config,period.from,period.through,bars,START+bars.start*60000);metrics.elapsedMs=0;return {preset,period:name,result:{...reply,plots:[]},metrics};}
process.on('message',async message=>{try{const value=await executeJob(message);process.send?.({id:message.id,ok:true,value});}catch(error){process.send?.({id:message.id,ok:false,error:error.stack??String(error)});}});
