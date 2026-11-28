import assert from 'node:assert/strict';
import test from 'node:test';
import {readFileSync} from 'node:fs';
import {createContext,runInContext} from 'node:vm';
import {withExitPolicy} from '../dist/exit-policy.mjs';
const scriptFiles=['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','pine-execute.js'];
async function execute(code, options={}) {
 let reply;
 const ctx=createContext({self:{},console,postMessage:msg=>{reply=msg;}});
 for(const f of scriptFiles)runInContext(readFileSync(new URL('../dist/'+f,import.meta.url),'utf8'),ctx);
 const values=Float64Array.from([100,112,95,110,1,112,125,111,120,2,122,135,120,130,2,135,140,130,138,2]);
 for(let i=0;i<values.length;i++)if(i%5!==4)values[i]*=100;
 await ctx.self.onmessage({data:{code,step:1,startMs:Date.UTC(2022,0,1),values,observed:[1,1,1,1],...options}});
 return reply;
}
test('market orders fill at following opens and net P&L reconciles',async()=>{
 const result=await execute('//@version=6\nstrategy("Known fills",initial_capital=100000)\nif bar_index == 0\n    strategy.entry("L",strategy.long,qty=1)\nif bar_index == 2\n    strategy.close("L")');
 assert.equal(result.type,'result',result.message);
 assert.equal(result.closed,1);assert.equal(result.open,0);assert.equal(result.net,23);
 assert.equal(result.trades[0].price,112);assert.equal(result.trades[0].exitPrice,135);
 assert.equal(result.trades[0].entry,Date.UTC(2022,0,1,0,1));assert.equal(result.trades[0].exit,Date.UTC(2022,0,1,0,3));
});

test('four-zone expiry toggle closes at 04:30 IST only when selected',async()=>{
 const full=readFileSync(new URL('../strategies/Tokyo-London-Four-Zone.pine',import.meta.url),'utf8');
 const expiry=full.slice(full.indexOf('if armed and regularClose and time_close >= expiresAt'),full.indexOf('// All four plans'));
 const prefix=enabled=>`//@version=6
strategy("Exit policy", initial_capital=100000)
bool closeAtExpiry = ${enabled}
bool regularClose = true
var bool armed = true
int expiresAt = timestamp("01 Jan 2022 23:00 +0000")
int setupId = 1
var array<bool> active = array.new_bool(4, true)
f_cancel_entries(int id) =>
    strategy.cancel_all()
if bar_index == 0
    strategy.entry("E",strategy.long,qty=1)
`;
 for(const enabled of [false,true]){
  const result=await execute(prefix(enabled)+expiry,{startMs:Date.UTC(2022,0,1,22,58)});
  assert.equal(result.type,'result',result.message);
  assert.equal(result.closed,enabled?1:0);
  assert.equal(result.open,enabled?0:1);
  if(enabled){
   assert.equal(result.trades[0].exitComment,'04:30 IST time close');
   // The candle ending at 23:00 UTC has its recorded opening time at 22:59.
   assert.equal(result.trades[0].exit,Date.UTC(2022,0,1,22,59));
   assert.equal(result.net,result.trades[0].pnl);
  }
 }
 const legacy=full.replace(/^bool closeAtExpiry[^\n]*\n/m,'').replace(/    if closeAtExpiry and strategy.position_size != 0\n        strategy.close_all\([^\n]+\)\n/,'');
 assert.equal((withExitPolicy(legacy,true).match(/bool closeAtExpiry/g)||[]).length,1);
 assert.match(withExitPolicy(legacy,true),/closeAtExpiry = input.bool\(true/);
 assert.equal(withExitPolicy(withExitPolicy(legacy,true),false),withExitPolicy(legacy,false));
});

test('accelerated four-zone evaluator preserves broker trades and falls back on edited logic',async()=>{
 const approvedCode=readFileSync(new URL('../strategies/Tokyo-London-Four-Zone.pine',import.meta.url),'utf8');
 const values=[];
 for(let i=0;i<4320;i++){
  const open=6000000+Math.round(7000*Math.sin(i/100)+20000*Math.cos(i/700));
  values.push(open,open+1800,open-2200,open+Math.round(Math.sin(i)*600),1);
 }
 for(const expiry of [false,true]){
  let code=withExitPolicy(approvedCode,expiry).replace('input.float(0, "Entry and SL buffer','input.float(20, "Entry and SL buffer');
  if(expiry)code=code.replace('input.float(100, "Fixed risk','input.float(123.4567, "Fixed risk')
   .replace('input.float(0, "Point value override','input.float(1.3333, "Point value override')
   .replace('input.float(0, "Quantity step override','input.float(0.00003, "Quantity step override');
  const options={values,observed:new Uint16Array(4320).fill(1),startMs:Date.UTC(2026,10,15)};
  const baseline=await execute(code,{...options,fastDrawings:false});
  const accelerated=await execute(code,{...options,approvedCode});
  assert.equal(accelerated.type,'result',accelerated.message);
  assert.equal(accelerated.execution.nativeFourZone,true);
  assert.ok(baseline.trades.length>0);
  assert.deepEqual(JSON.parse(JSON.stringify(accelerated.trades)),JSON.parse(JSON.stringify(baseline.trades)));
  assert.equal(accelerated.net,baseline.net);assert.equal(accelerated.dd,baseline.dd);
  for(const [name,fields] of Object.entries({boxes:['left','right','top','bottom'],lines:['x1','x2','y1','y2'],labels:['x','y','text']})){
   const geometry=result=>Array.from(result.art[name],item=>fields.map(key=>item[key]));
   assert.deepEqual(JSON.parse(JSON.stringify(geometry(accelerated))),JSON.parse(JSON.stringify(geometry(baseline))));
  }
 }
 const edited=approvedCode+'\nplot(ta.sma(close, 3000), "History")';
 const fallback=await execute(edited,{approvedCode});
 assert.equal(fallback.execution.nativeFourZone,false);assert.equal(fallback.execution.compact,false);
 const editedTemplate=await execute(edited,{approvedCode:edited});
 assert.equal(editedTemplate.execution.nativeFourZone,false);
});
test('configurable 2R breakeven arms after the entry bar for long and short trades',async()=>{
 const strategy=direction=>`//@version=6
strategy("BE ${direction}",initial_capital=100000)
var bool locked=false
if bar_index == 0
    strategy.entry("E",strategy.${direction},qty=1)
    strategy.exit("X",from_entry="E",stop=${direction==='long'?90:110})
if strategy.opentrades > 0
    float fill=strategy.opentrades.entry_price(0)
    float risk=math.abs(fill-${direction==='long'?90:110})
    float trigger=fill+${direction==='long'?1:-1}*risk*2.0
    if strategy.opentrades.entry_bar_index(0)<bar_index and ${direction==='long'?'high>=trigger':'low<=trigger'}
        locked:=true
    strategy.exit("X",from_entry="E",stop=locked?fill:${direction==='long'?90:110},comment_loss=locked?"BE":"SL")`;
 const pack=rows=>rows.flatMap(([o,h,l,c,v=1])=>[o*100,h*100,l*100,c*100,v]);
 const long=await execute(strategy('long'),{values:pack([[100,101,99,100],[100,105,99,100],[100,121,100,120],[120,121,99,100]]),observed:[1,1,1,1]});
 const short=await execute(strategy('short'),{values:pack([[100,101,99,100],[100,101,95,100],[100,100,79,80],[80,101,80,100]]),observed:[1,1,1,1]});
 for(const result of [long,short]){assert.equal(result.type,'result',result.message);assert.equal(result.closed,1);assert.equal(result.trades[0].exitPrice,100);assert.equal(result.trades[0].exitComment,'BE');assert.equal(result.net,0);}
});
test('unsupported external series returns a visible error',async()=>{
 const result=await execute('//@version=6\nstrategy("External")\nx=request.security("SPY","D",close)');
 assert.equal(result.type,'error');assert.match(result.message,/one historical chart series/);
});

test('10s order path changes an ambiguous bracket while signals stay on 1m bars',async()=>{
 const code='//@version=6\nstrategy("Path test",initial_capital=100000,use_bar_magnifier=true)\nif bar_index == 0\n    strategy.entry("L",strategy.long,qty=1)\n    strategy.exit("X",from_entry="L",stop=95,limit=105)';
 const origin=Date.UTC(2022,0,1);
 const parent=[10000,10000,10000,10000,1,10000,10600,9400,10000,1];
 async function scenario(highFirst){
  const seq=Array.from({length:12},()=>[10000,10000,10000,10000]);
  seq[7]=highFirst?[10000,10600,10000,10000]:[10000,10000,9400,10000];
  seq[9]=highFirst?[10000,10000,9400,10000]:[10000,10600,10000,10000];
  return execute(code,{values:parent,observed:[1,1],intrabar:Int32Array.from(seq.flat()),intraStart:origin});
 }
 const up=await scenario(true),down=await scenario(false);
 assert.equal(up.trades[0].exitPrice,105);assert.equal(down.trades[0].exitPrice,95);
 assert.equal(up.trades[0].entry,origin+60000);assert.equal(up.trades[0].exit,origin+70000);
 assert.equal(down.trades[0].exit,origin+70000);
});

test('magnifier rejects missing prices and parent mismatch',async()=>{
 const code='//@version=6\nstrategy("Guard",use_bar_magnifier=true)';
 const origin=Date.UTC(2022,0,1), values=[10000,10000,10000,10000,1];
 for(const price of [0,9999]){
  const result=await execute(code,{values,observed:[1],intrabar:new Int32Array(24).fill(price),intraStart:origin});
  assert.equal(result.type,'error');assert.match(result.message,/Unverified intrabar|OHLC mismatch/);
 }
});

test('magnifier crosses chunk boundaries with unchanged fills and UTC timestamps',async()=>{
 const code='//@version=6\nstrategy("Chunks",use_bar_magnifier=true)\nif bar_index == 0\n    strategy.entry("L",strategy.long,qty=1)\nif bar_index == 1\n    strategy.close("L")';
 const origin=Date.UTC(2022,0,1,23,59), prices=[10000,10100,10200];
 const chunks=prices.map((p,i)=>({start:origin+i*60000,end:origin+(i+1)*60000,values:new Int32Array(24).fill(p)}));
 const result=await execute(code,{startMs:origin,values:prices.flatMap(p=>[p,p,p,p,1]),observed:[1,1,1],intrabarChunks:chunks});
 assert.equal(result.type,'result',result.message);assert.equal(result.net,1);
 assert.equal(result.trades[0].entry,Date.UTC(2022,0,2));
 assert.equal(new Date(result.trades[0].entry+330*60000).toISOString(),'2022-01-02T05:30:00.000Z');
 assert.equal(result.trades.reduce((n,t)=>n+(t.pnl??0),0),result.net);
});

test('selected A partial and B BE preset matches original Pine broker execution',async()=>{
 const code=readFileSync(new URL('../strategies/Tokyo-London-Four-Zone-Partial.pine',import.meta.url),'utf8');
 const values=[];
 for(let i=0;i<4320;i++){
  const open=6000000+Math.round(7000*Math.sin(i/100)+20000*Math.cos(i/700));
  values.push(open,open+1800,open-2200,open+Math.round(Math.sin(i)*600),1);
 }
 const options={values,observed:new Uint16Array(4320).fill(1),startMs:Date.UTC(2026,10,15)};
 const baseline=await execute(code,{...options,fastDrawings:false});
 const fast=await execute(code,{...options,approvedCode:code});
 assert.equal(fast.type,'result',fast.message);assert.equal(fast.execution.nativeFourZone,true);
 assert.deepEqual(JSON.parse(JSON.stringify(fast.trades)),JSON.parse(JSON.stringify(baseline.trades)));
 assert.equal(fast.net,baseline.net);assert.equal(fast.dd,baseline.dd);
 const edited=code.replace('array.from(50, 0, 0, 0)','array.from(25, 0, 0, 0)');
 const fallback=await execute(edited,{approvedCode:edited});assert.equal(fallback.execution.nativeFourZone,false);
});
