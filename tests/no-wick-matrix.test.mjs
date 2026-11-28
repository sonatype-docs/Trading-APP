import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {DEFAULT_SEARCH,validateSearch,candidates,presetPine,monthRange,evaluateResult,riskAudit,compareMetrics} from '../dist/no-wick-matrix-core.mjs';
import {parsePineInputs} from '../dist/pine-inputs.mjs';
test('seeded search obeys hours, fixed risk, accepted timeframes and caps',()=>{
 const c=validateSearch(),a=candidates(c);assert.deepEqual(a,candidates(c));assert.equal(a.length,c.budget);
 for(const p of a){assert.ok(p.start>=8&&p.end<=23&&p.start<p.end);assert.ok(p.cap<=5);assert.ok(30%p.step===0);}
 assert.throws(()=>validateSearch({caps:[6]}));assert.throws(()=>validateSearch({timeframes:[60]}));assert.throws(()=>validateSearch({totalLoss:50}));
 const code=presetPine(readFileSync(new URL('../strategies/No-Wick-Retest-Backtest.pine',import.meta.url),'utf8'),a[0],c,10,20),inputs=Object.fromEntries(parsePineInputs(code).map(p=>[p.variable,p.value]));
 assert.equal(inputs.riskAmount,100);assert.equal(inputs.sessionOn,true);assert.equal(inputs.studyFrom,10);assert.equal(inputs.dailyMaxTrades,4);
});
test('positive-month denominator includes inactive complete months and excludes partial edge months',()=>{
 const a=Date.parse('2021-11-18'),b=Date.parse('2026-11-18'),months=monthRange(a,b);assert.equal(months.length,61);assert.equal(months.filter(m=>m.complete).length,59);
});
test('matrix retains broker costs, BE-zero convention, TP/SL-only WR and calendar months',()=>{
 const from=Date.parse('2022-01-01T18:30:00Z'),through=Date.parse('2022-03-01T18:30:00Z');
 const trades=[{id:'a',entry:from,exit:from+60000,price:100,exitPrice:110,size:1,pnl:10,exitComment:'TP'},
 {id:'b',entry:from+120000,exit:from+180000,price:100,exitPrice:100,size:1,pnl:-2,exitComment:'BE'},
 {id:'c',entry:from+240000,exit:from+300000,price:100,exitPrice:90,size:1,pnl:-10,exitComment:'SL'}];
 const bars={values:Float64Array.from(Array.from({length:6},()=>[10000,11000,9000,10000,1]).flat()),observed:new Uint32Array(6).fill(1)};
 const m=evaluateResult({trades,net:-2,dd:12,open:0},{...candidates()[0],step:1},DEFAULT_SEARCH,from,through,bars,from);
 assert.equal(m.winRate,50);assert.equal(m.net,0);assert.equal(m.brokerNet,-2);assert.equal(m.be,1);assert.equal(m.completeMonths,1);assert.equal(m.positiveMonths,0);assert.equal(m.losingStreak,1);
 assert.throws(()=>evaluateResult({trades,net:99,dd:12,open:0},{...candidates()[0],step:1},DEFAULT_SEARCH,from,through,bars,from),/reconcile/);
});
test('risk checks include open-position adverse prices and cap, rather than closed-equity alone',()=>{
 const from=Date.parse('2022-01-03T02:30:00Z'),trades=[{entry:from,exit:from+60000,price:100,size:200,pnl:100,exitComment:'TP'}],bars={values:[10000,10100,8000,10000,1,10000,10100,9900,10050,1],observed:[1,1]};
 const audit=riskAudit({trades,dd:100},bars,from,1,{...DEFAULT_SEARCH,from,through:from+120000});
 assert.equal(audit.worstDailyLoss,4000);assert.equal(audit.overallBreach,true);assert.equal(audit.maxEntries,1);assert.equal(audit.dailyBreaches,1);
 assert.ok(compareMetrics({feasible:true,positiveFraction:.5,score:50},{feasible:false,positiveFraction:1,score:100})<0);
});
