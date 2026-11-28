import test from 'node:test';import assert from 'node:assert/strict';import {mkdtempSync,writeFileSync,rmSync} from 'node:fs';import {tmpdir} from 'node:os';import path from 'node:path';import {execFileSync} from 'node:child_process';
test('Android Tokyo alert model requires complete sessions and preserves B/C prices, buffers, expiry schedule and weekdays',()=>{
 const folder=mkdtempSync(path.join(tmpdir(),'tokyo-alert-model-'));
 try{const harness=path.join(folder,'TokyoPlanHarness.java');writeFileSync(harness,`package com.btcusdt.lab;
public class TokyoPlanHarness {
 static void require(boolean yes){if(!yes)throw new AssertionError();}
 public static void main(String[] args){
  long formed=java.time.Instant.parse("2026-11-23T07:00:00Z").toEpochMilli();
  require(TokyoPlan.formation(formed+3600000)==formed);require(TokyoPlan.weekday(formed));
  require(TokyoPlan.nextFormation(java.time.Instant.parse("2026-11-20T07:00:00Z").toEpochMilli())==formed);
  double[][] rows=new double[480][6];for(int i=0;i<480;i++){long t=formed-(480-i)*60000L;rows[i]=new double[]{t,60000,60100,59900,60050,t+59999};}
  double[] gap=TokyoPlan.gap(rows,formed);require(gap[0]==59900&&gap[1]==60100&&gap[2]==.75);
  double[] b=TokyoPlan.prices(gap[0],gap[1],-2.2,-2.5,-.5,0,true);require(b[0]==59460&&b[1]==59400&&b[2]==59800);
  double[] c=TokyoPlan.prices(gap[0],gap[1],2.1,2.6,-.5,20,false);require(c[0]==60300&&c[1]==60440&&c[2]==59800);
  rows[20][0]+=60000;boolean rejected=false;try{TokyoPlan.gap(rows,formed);}catch(IllegalArgumentException e){rejected=true;}require(rejected);
  require(!TokyoPlan.weekday(formed-86400000L));
  require(TokyoPlan.activeFormation(formed-60000,960)==-1);
  long friday=java.time.Instant.parse("2026-11-20T07:00:00Z").toEpochMilli();require(TokyoPlan.activeFormation(friday+689*60000L,960)==friday);require(TokyoPlan.activeFormation(friday+690*60000L,960)==-1);
  require(TokyoPlan.activeFormation(friday+959*60000L,960,false)==friday);
  require(TokyoPlan.expiry(friday,960,true)==friday+690*60000L);
  require(TokyoPlan.nextWeekendCutoff(friday)==friday+690*60000L);
  require(formed+960*60000L==java.time.Instant.parse("2026-11-23T23:00:00Z").toEpochMilli());
  boolean bad=false;try{TokyoPlan.prices(59900,60100,-2.5,-2.2,-.5,0,true);}catch(IllegalArgumentException e){bad=true;}require(bad);
  System.out.print("OK");
 }
}`);execFileSync('/usr/bin/javac',['-d',folder,'android/app/src/main/java/com/btcusdt/lab/TokyoPlan.java',harness]);assert.equal(execFileSync('/usr/bin/java',['-cp',folder,'com.btcusdt.lab.TokyoPlanHarness'],{encoding:'utf8'}),'OK');}finally{rmSync(folder,{recursive:true,force:true})}
});

test('alert input import retains B/C geometry and refuses incompatible schedules',async()=>{
 const {readFileSync}=await import('node:fs'),{tokyoAlertInputs}=await import('../dist/tokyo-alert-inputs.mjs');
 const ready=readFileSync('strategies/Tokyo-London-Four-Zone-Ready.pine','utf8'),legacy=readFileSync('strategies/Tokyo-London-Four-Zone-Partial.pine','utf8');
 for(const source of [ready,legacy]){const input=tokyoAlertInputs(source);assert.equal(input.bEntry,-2.2);assert.equal(input.cStop,2.6);assert.equal(input.bBER,1);assert.equal(input.cBER,1.5);assert.equal(input.bExpiry,960);assert.ok(!('risk' in input));}
 assert.throws(()=>tokyoAlertInputs(ready.replace('GMT+1','GMT+2')),/standard weekday/);
});

test('B/C alert prices agree with actual bundled Pine formation levels on a closed M1 session',async()=>{
 const {readFileSync}=await import('node:fs'),{createContext,runInContext}=await import('node:vm'),{applyPineInputs}=await import('../dist/pine-inputs.mjs');
 let reply;const ctx=createContext({self:{},console,setTimeout,postMessage:msg=>{reply=msg}});
 for(const name of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','pine-execute.js'])runInContext(readFileSync('dist/'+name,'utf8'),ctx);
 const code=applyPineInputs(readFileSync('strategies/Tokyo-London-Four-Zone-Ready.pine','utf8'),{aEnabled:false,dEnabled:false,riskAmount:10});
 const formed=Date.parse('2026-11-16T07:00:00Z'),values=new Float64Array(481*5);for(let i=0;i<481;i++)values.set([6000000,6010000,5990000,6005000,1],i*5);
 await ctx.self.onmessage({data:{code,step:1,startMs:formed-480*60000,values,observed:new Uint16Array(481).fill(1)}});
 assert.equal(reply.type,'result',reply.message);const labels=reply.art.labels;const buy=labels.find(p=>p.text.startsWith('B BUY')),sell=labels.find(p=>p.text.startsWith('C SELL'));assert.ok(buy&&sell);assert.equal(buy.y,59460);assert.match(buy.text,/SL 59400.00/);assert.match(buy.text,/TP 59800.00/);assert.equal(sell.y,60320);assert.match(sell.text,/SL 60420.00/);assert.match(sell.text,/TP 59800.00/);
});

test('Android Fib cent rounding matches PineTS including half-cent targets and fractional buffers',async()=>{
 const {readFileSync}=await import('node:fs'),{createContext,runInContext}=await import('node:vm');
 const fixtures=[[59900.01,60100,-2.2,-2.5,-.5,0,true],[60000.1,60001.13,-2.2,-2.5,-.5,.015,true],[59900.03,60100.06,2.1,2.6,-.5,20,false],[60000.12,60001.15,2.1,2.6,-.5,0,false]];
 const folder=mkdtempSync(path.join(tmpdir(),'tokyo-round-'));try{
  const harness=path.join(folder,'RoundHarness.java');writeFileSync(harness,'package com.btcusdt.lab; public class RoundHarness {public static void main(String[] args){'+fixtures.map(f=>'for(double value:TokyoPlan.prices('+f.join(',')+'))System.out.println(value);').join('')+'}}');execFileSync('/usr/bin/javac',['-d',folder,'android/app/src/main/java/com/btcusdt/lab/TokyoPlan.java',harness]);const native=execFileSync('/usr/bin/java',['-cp',folder,'com.btcusdt.lab.RoundHarness'],{encoding:'utf8'}).trim().split('\n').map(Number);
  let reply;const ctx=createContext({self:{},console,setTimeout,postMessage:msg=>reply=msg});for(const name of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','pine-execute.js'])runInContext(readFileSync('dist/'+name,'utf8'),ctx);
  const lines=fixtures.flatMap(([lo,hi,e,s,t,b,buy],i)=>{const sign=buy?1:-1;return [`plot(math.round_to_mintick(math.round_to_mintick(${lo} + (${hi} - ${lo}) * ${e}) + ${sign*b}),"E${i}")`,`plot(math.round_to_mintick(math.round_to_mintick(${lo} + (${hi} - ${lo}) * ${s}) - ${sign*b}),"S${i}")`,`plot(math.round_to_mintick(${lo} + (${hi} - ${lo}) * ${t}),"T${i}")`]});
  await ctx.self.onmessage({data:{code:'//@version=6\nindicator("Fib rounding")\n'+lines.join('\n'),step:1,startMs:Date.UTC(2026,10,16),values:new Float64Array([6000000,6010000,5990000,6005000,1]),observed:[1]}});assert.equal(reply.type,'result',reply.message);const expected=Array.from(reply.plots,p=>p.values[0]);assert.deepEqual(native,expected);
 }finally{rmSync(folder,{recursive:true,force:true})}
});
