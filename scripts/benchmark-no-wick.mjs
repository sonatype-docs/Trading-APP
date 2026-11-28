import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {runInThisContext} from 'node:vm';
import {createHash} from 'node:crypto';
import assert from 'node:assert/strict';
import {appendBlock,START} from '../dist/simulator.mjs';
import {chartBars} from '../dist/chart-feed.mjs';
const step=+(process.argv[2]||5),from=Date.parse(process.argv[3]||'2026-10-01'),end=Date.parse(process.argv[4]||'2026-11-01');
const meta=JSON.parse(fs.readFileSync('dist/coverage.json'));
const capacity=Math.max(meta.expected,Math.ceil((end-START)/60000)),prices=new Int32Array(capacity*4),volume=new Float64Array(capacity);
let offset=0;
for(const [file,count] of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const b=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength));offset+=count*4;}
const tail=JSON.parse(fs.readFileSync('dist/history/tail.json'));for(const [i,...ohlc] of tail)prices.set(ohlc,i*4);
const vb=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat'));volume.set(new Float64Array(vb.buffer.slice(vb.byteOffset,vb.byteOffset+vb.byteLength)));
const partial=new Set(meta.early_closes.map(([time])=>(time-START)/60000));
let last=tail.at(-1)[0]+1;
while(START+last*60000<end){
 const page=await fetch('http://localhost:4173/api/candles?from='+(START+last*60000)).then(r=>r.json());
 if(!page.rows.length)break;
 for(const [time,o,h,l,c,sats,close] of page.rows){const i=(time-START)/60000;if(i>=capacity)break;prices.set([o,h,l,c],i*4);volume[i]=sats;if(close!==time+59999)partial.add(i);}
 const next=(page.rows.at(-1)[0]-START)/60000+1;if(next<=last)break;last=next;
}
const bars=chartBars(prices,volume,step,(from-START)/60000,(end-START)/60000,partial),base=chartBars(prices,volume,1,bars.start,bars.end,partial);
for(const p of [bars,base])for(let i=0;i<p.partial.length;i++)if(p.partial[i])p.observed[i]=0;
let reply,lastProgress=0;Object.assign(globalThis,{self:{},postMessage:message=>{if(message.type==='progress'){if(message.processed-lastProgress>=100000){lastProgress=message.processed;console.log('Processed',message.processed,'/',message.total);}}else reply=message;}});
for(const file of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','no-wick-retest-native.js','no-wick-native.js','pine-execute.js'])runInThisContext(fs.readFileSync('dist/'+file,'utf8'));
const code=fs.readFileSync('strategies/No-Wick-Retest-Backtest.pine','utf8');
const input={code,datasetKey:'no-wick-benchmark',step,startMs:START+bars.start*60000,values:bars.values,observed:bars.observed,baseStartMs:START+base.start*60000,baseValues:base.values,baseObserved:base.observed};
const results=[],compare=process.env.NO_WICK_COMPARE?JSON.parse(fs.readFileSync(process.env.NO_WICK_COMPARE)):null;
if(compare){assert.equal(compare.step,step);assert.equal(compare.from,from);assert.equal(compare.end,end);assert.equal(compare.bars,bars.observed.length);}
for(const fast of compare?[true]:[false,true]){
 lastProgress=0;const started=performance.now();
 await self.onmessage({data:fast&&results.length?{code,datasetKey:input.datasetKey,step,startMs:input.startMs,nativeNoWickStrategy:true}:{...input,nativeNoWickStrategy:fast}});
 if(reply.type!=='result')throw Error(reply.message);
 const summary={fast,ms:performance.now()-started,closed:reply.closed,open:reply.open,net:reply.net,dd:reply.dd,execution:reply.execution,ledgerHash:createHash('sha256').update(JSON.stringify(reply.trades)).digest('hex')};
 console.log(JSON.stringify(summary));results.push({summary,result:reply});
}
if(compare){
 const reference=compare.results[0],actual=results[0].summary;
 assert.equal(actual.execution.nativeNoWickStrategy,true);
 for(const key of ['closed','open','net','dd','ledgerHash'])assert.equal(actual[key],reference[key],key);
 console.log('Exact match to saved full-range reference ledger, net and drawdown');
}else{
assert.equal(results[1].result.execution.nativeNoWickStrategy,true,'Pinned No-Wick evaluator must engage');
try{assert.deepEqual(results[1].result.trades,results[0].result.trades);assert.equal(results[1].result.net,results[0].result.net);assert.equal(results[1].result.dd,results[0].result.dd);}catch(error){
 const a=results[0].result.trades,b=results[1].result.trades,i=a.findIndex((t,i)=>JSON.stringify(t)!==JSON.stringify(b[i]));
 console.log('FIRST DIFFERENCE',i,JSON.stringify(a[i]),JSON.stringify(b[i]));throw error;
}
console.log('Exact ledger/net/drawdown parity; speedup',results[0].summary.ms/results[1].summary.ms);
}
if(process.env.NO_WICK_REPORT)fs.writeFileSync(process.env.NO_WICK_REPORT,JSON.stringify({step,from,end,bars:bars.observed.length,sourceHash:createHash('sha256').update(code).digest('hex'),results:results.map(r=>r.summary)},null,2));
