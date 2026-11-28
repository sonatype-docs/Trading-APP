import test from 'node:test';import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';import {createContext,runInContext} from 'node:vm';
import {withWeekendPolicy} from '../dist/weekend-policy.mjs';import {applyPineInputs} from '../dist/pine-inputs.mjs';
const files=['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','pine-execute.js'];
async function run(code,{step=1,values,start,approvedCode}={}){let result;const ctx=createContext({self:{},console,setTimeout,postMessage:value=>result=value});for(const file of files)runInContext(readFileSync('dist/'+file,'utf8'),ctx);await ctx.self.onmessage({data:{code,step,values,startMs:start,observed:new Uint16Array(values.length/5).fill(step),approvedCode}});return result;}
function candles(kind){const rows=[];for(let i=0;i<1580;i++){let o=60000,h=60100,l=59900,c=60050;if(i>=480){o=c=60050;h=60060;l=60040;}if(kind==='open'&&i>=600){o=c=59460;h=59470;l=59450;}if(kind==='pending'&&i>=1170){o=c=59460;h=59470;l=59450;}rows.push(o*100,h*100,l*100,c*100,1)}return rows;}
test('only known Tokyo bodies upgrade once, preserving edited inputs and original custom code',()=>{
 const old=readFileSync('strategies/archive/pre-friday-flat-Tokyo-London-Four-Zone.pine','utf8'),edited=applyPineInputs(old,{riskAmount:123.45});const upgraded=withWeekendPolicy(edited);assert.match(upgraded,/fridayFlat = input.bool\(true/);assert.match(upgraded,/123.45/);assert.equal(withWeekendPolicy(upgraded),upgraded);assert.equal(withWeekendPolicy(old+'\nplot(close)'),old+'\nplot(close)');
});
test('Friday pending entries cannot fill after midnight IST, with interpreted/native parity',async()=>{
 const approved=readFileSync('strategies/Tokyo-London-Four-Zone.pine','utf8'),start=Date.parse('2026-11-19T23:00:00Z'),values=candles('pending');
 const strict=applyPineInputs(approved,{fridayFlat:true,breakEvenOn:false}),legacy=applyPineInputs(approved,{fridayFlat:false,breakEvenOn:false});const a=await run(strict,{values,start}),b=await run(strict,{values,start,approvedCode:approved}),old=await run(legacy,{values,start});
 assert.equal(a.type,'result',a.message);assert.equal(b.type,'result',b.message);assert.deepEqual(JSON.parse(JSON.stringify(a.trades)),JSON.parse(JSON.stringify(b.trades)));assert.ok(!a.trades.some(t=>t.entry>=Date.parse('2026-11-20T18:30Z')));assert.ok(old.trades.some(t=>t.entry>=Date.parse('2026-11-20T18:30Z')),'legacy can fill overnight');assert.equal(b.execution.nativeFourZone,true);
});
test('Friday open positions close on the midnight boundary and never carry into Saturday',async()=>{
 const approved=readFileSync('strategies/Tokyo-London-Four-Zone.pine','utf8'),code=applyPineInputs(approved,{fridayFlat:true,breakEvenOn:false}),start=Date.parse('2026-11-19T23:00:00Z'),values=candles('open');const a=await run(code,{values,start}),b=await run(code,{values,start,approvedCode:approved});assert.equal(a.type,'result',a.message);assert.deepEqual(JSON.parse(JSON.stringify(a.trades)),JSON.parse(JSON.stringify(b.trades)));assert.ok(a.trades.some(t=>t.exitComment==='Friday midnight IST close'));assert.ok(a.trades.every(t=>t.exit!==null&&t.exit<Date.parse('2026-11-20T18:30Z')));
});
test('unaligned hourly charts refuse a false exact-midnight promise',async()=>{const code=readFileSync('strategies/Tokyo-London-Four-Zone.pine','utf8');const result=await run(code,{values:[6000000,6010000,5990000,6005000,1],start:Date.parse('2026-11-20'),step:60});assert.equal(result.type,'error');assert.match(result.message,/aligned intraday timeframe/);});

test('missing last Friday boundary candle rejects the report instead of inventing an exact close',async()=>{
 const approved=readFileSync('strategies/Tokyo-London-Four-Zone.pine','utf8'),values=candles('open'),observed=new Uint16Array(values.length/5).fill(1);observed[1169]=0;
 for(const native of [false,true]){let result;const ctx=createContext({self:{},console,setTimeout,postMessage:value=>result=value});for(const file of files)runInContext(readFileSync('dist/'+file,'utf8'),ctx);await ctx.self.onmessage({data:{code:approved,step:1,values,startMs:Date.parse('2026-11-19T23:00Z'),observed,approvedCode:native?approved:undefined}});assert.equal(result.type,'error');assert.match(result.message,/Missing Friday midnight boundary candle/);}
});
test('partial-profit P05 keeps accelerated and interpreted Friday-close ledgers identical',async()=>{
 const approved=readFileSync('strategies/Tokyo-London-Four-Zone-Partial.pine','utf8'),code=applyPineInputs(approved,{fridayFlat:true,breakEvenOn:false}),options={values:candles('open'),start:Date.parse('2026-11-19T23:00Z')};const a=await run(code,options),b=await run(code,{...options,approvedCode:approved});assert.equal(a.type,'result',a.message);assert.equal(b.type,'result',b.message);assert.equal(b.execution.nativeFourZone,true);assert.deepEqual(JSON.parse(JSON.stringify(a.trades)),JSON.parse(JSON.stringify(b.trades)));assert.equal(a.net,b.net);
});
