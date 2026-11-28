// Headless execution of the unchanged strategy through the same browser runtime.
import {readFileSync,writeFileSync,mkdirSync,existsSync} from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {createHash} from 'node:crypto';
import {createContext,runInContext,runInThisContext} from 'node:vm';
import {appendBlock,START} from '../dist/simulator.mjs';
const root=new URL('../',import.meta.url), read=p=>readFileSync(new URL(p,root)), json=p=>JSON.parse(read(p));
const scriptName=process.env.PINE_SCRIPT||'Tokyo-London-Fibonacci.pine';
if(!['Tokyo-London-Fibonacci.pine','Tokyo-London-Four-Zone.pine'].includes(scriptName))throw Error('Unsupported Pine audit script');
const coverage=json('dist/coverage.json');
const start=process.argv[2]?Date.parse(process.argv[2]):START, end=process.argv[3]?Date.parse(process.argv[3]):coverage.end;
if(!(start>=START&&end<=coverage.end&&end>start&&start%60000===0&&end%60000===0))throw Error('Invalid minute-aligned range');
const manifest=json('dist/history/intrabar/manifest.json');
const partialMinutes=new Set(coverage.early_closes.map(([t])=>t));
const selected=manifest.chunks.filter(c=>c.end>start&&c.start<end);
let cursor=start;const invalid=[];
for(const c of selected){
 if(c.start>cursor)throw Error('Unavailable intrabars: '+new Date(cursor).toISOString());
 cursor=Math.max(cursor,c.end);
 invalid.push(...c.invalidMinutes.filter(t=>t>=start&&t<end&&!partialMinutes.has(t)&&!coverage.gaps.some(([a,b])=>t>=a&&t<b)));
}
if(cursor<end)throw Error('Unavailable intrabars: '+new Date(cursor).toISOString());
if(invalid.length)throw Error(`${invalid.length} chart minutes lack verified intrabars; first ${new Date(invalid[0]).toISOString()}. Full run remains blocked.`);
const n=(end-start)/60000, prices=new Int32Array(coverage.expected*4);
let offset=0;const minuteBlockHashes=[];
for(const [file,count] of json('dist/history/manifest.json')){
 const compressed=read('dist/history/'+file);minuteBlockHashes.push({file,sha256:createHash('sha256').update(compressed).digest('hex')});
 const bytes=gunzipSync(compressed);
 appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;
}
for(const row of json('dist/history/tail.json'))prices.set(row.slice(1),row[0]*4);
const volumeBytes=gunzipSync(read('dist/history/volume-sats.dat'));
const volumes=new Float64Array(volumeBytes.buffer.slice(volumeBytes.byteOffset,volumeBytes.byteOffset+volumeBytes.byteLength));
const values=new Float64Array(n*5),observed=new Uint16Array(n);
for(let i=0;i<n;i++){
 const at=(start-START)/60000+i;
 values.set(prices.subarray(at*4,at*4+4),i*5);values[i*5+4]=(volumes[at]??0)/1e8;
 observed[i]=prices[at*4]&&!partialMinutes.has(start+i*60000)?1:0;
}
const intrabarChunks=selected.map(c=>{
 const zipped=read('dist/history/intrabar/'+c.file);
 if(createHash('sha256').update(zipped).digest('hex')!==c.sha256)throw Error('Checksum mismatch: '+c.file);
 const b=gunzipSync(zipped);return {start:c.start,end:c.end,values:new Int32Array(b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength))};
});
let result;
const native=process.env.PINE_NATIVE==='1';
const globals={self:{},console,postMessage:r=>{result=r;}};
const ctx=native?Object.assign(globalThis,globals):createContext(globals);
const evaluateCode=source=>native?runInThisContext(source):runInContext(source,ctx);
for(const file of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-execute.js'])evaluateCode(read('dist/'+file).toString());
const bounded=process.env.PINE_BOUNDED==='1';
const boundedHashes={'Tokyo-London-Fibonacci.pine':'4677bb94588ba2de8a424f794e875020c624567bc5336e2c5880a3277fe525e0','Tokyo-London-Four-Zone.pine':'56999200f7d85c2de6799bce7489cbb19b0aed1683dedb6cdc29ecd6218a036b'};
if(bounded&&createHash('sha256').update(read('strategies/'+scriptName)).digest('hex')!==boundedHashes[scriptName])throw Error('Bounded history is audited only for a validated unchanged strategy script.');
ctx.bounded=bounded;
ctx.compactAuditContext=context=>{
 if(!bounded)return;
 const seen=new Set();
 const trim=a=>{if(Array.isArray(a)&&!seen.has(a)){seen.add(a);if(a.length>2048)a.splice(0,a.length-2048);}};
 // Only script-local histories are compacted. Absolute-index market data,
 // incremental EMA state, live orders, risk and the complete ledger remain intact.
 for(const scope of [context,...(context.lctx?.values()??[])])for(const type of ['const','var','let','params'])for(const value of Object.values(scope[type]??{}))trim(value?.data??value);
 for(const plot of Object.values(context.plots))trim(plot.data);
 if(Array.isArray(context.result))trim(context.result);else for(const value of Object.values(context.result??{}))trim(value);
};
let lastProgress=Date.now();
ctx.auditProgress=(done,total,context)=>{if(Date.now()-lastProgress>10000){lastProgress=Date.now();console.log('Progress',done,'/',total,'bars; heap',Math.round(process.memoryUsage().heapUsed/1048576),'MiB');
 if(process.env.PINE_PROFILE){let series=0,cells=0;for(const scope of [context,...(context.lctx?.values()??[])])for(const type of ['const','var','let','params'])for(const value of Object.values(scope[type]??{})){if(value?.data){series++;cells+=value.data.length;}}console.log('Profile',JSON.stringify({series,cells,localContexts:context.lctx?.size,plots:Object.fromEntries(Object.entries(context.plots).map(([k,v])=>[k,v.data.length])),resultLength:context.result?.length}));}
}};
evaluateCode(`{
 const original=PineTSLib.PineTS.prototype._executeIterations;
 PineTSLib.PineTS.prototype._executeIterations=async function(context,fn,start,end){
  const evaluate=bounded?async c=>{
   const value=await fn(c);
   for(const helper of c._drawingHelpers){
    if(helper.syncToPlot&&!helper._auditSync){
     const sync=helper.syncToPlot.bind(helper);helper._auditSync=true;helper._auditOriginalSync=sync;
     helper.syncToPlot=()=>{if(c.idx===end-1)sync();};
    }
   }
   return value;
  }:fn;
  // Refresh the sampling boundary on every chunk without altering drawing objects.
  if(bounded)for(const helper of context._drawingHelpers){if(helper._auditOriginalSync)helper.syncToPlot=()=>{if(context.idx===end-1)helper._auditOriginalSync();};}
  await original.call(this,context,evaluate,start,end);
  compactAuditContext(context);
  auditProgress(end,this.open.length,context);
 };
}`);
const code=read('strategies/'+scriptName).toString();
console.log('Executing',n,'minutes from',new Date(start).toISOString());
await ctx.self.onmessage({data:{code,step:1,startMs:start,values,observed,intrabarChunks}});
if(result.type!=='result')throw Error(result.message);
const ledgerNet=result.trades.filter(t=>t.exit!==null).reduce((sum,t)=>sum+(t.pnl??0),0);
const commissionPercent=+(code.match(/\bcommission_value\s*=\s*([\d.]+)/)?.[1]??0),commissionRate=commissionPercent/100;
const openEntryFees=result.trades.filter(t=>t.exit===null).reduce((sum,t)=>sum+Math.abs(t.size*t.price)*commissionRate,0);
const reconciledNet=ledgerNet-openEntryFees,difference=reconciledNet-result.net;
if(Math.abs(difference)>0.000001)throw Error(`Ledger mismatch ${ledgerNet} - open entry fees ${openEntryFees} = ${reconciledNet} vs ${result.net}`);
const report={data:{coverageSha256:createHash('sha256').update(read('dist/coverage.json')).digest('hex'),intrabarManifestSha256:createHash('sha256').update(read('dist/history/intrabar/manifest.json')).digest('hex'),minuteBlockHashes,correctionAudit:existsSync(new URL('dist/history/candle-corrections.json',root))?'dist/history/candle-corrections.json':null},nativeExecution:native,boundedHistory:bounded?2048:null,from:new Date(start).toISOString(),toExclusive:new Date(end).toISOString(),scriptSha256:createHash('sha256').update(code).digest('hex'),ledgerNet,openEntryFees,reconciledNet,difference,result};
mkdirSync(new URL('reports/',root),{recursive:true});
const variant=scriptName==='Tokyo-London-Fibonacci.pine'?'':'four-zone-';
const name=`${native?'native-':''}${bounded?'bounded-':''}${variant}pine-${report.from.slice(0,10)}-${report.toExclusive.slice(0,10)}.json`;
writeFileSync(new URL('reports/'+name,root),JSON.stringify(report));
console.log(JSON.stringify({file:'reports/'+name,closed:result.closed,open:result.open,net:result.net,ledgerNet,openEntryFees,reconciledNet,markers:result.trades.length}));
