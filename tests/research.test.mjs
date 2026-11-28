import test from 'node:test';
import assert from 'node:assert/strict';
import {monthlyStats,outcomes,compareBE} from '../dist/research-stats.mjs';
import {researchPine} from '../dist/research-pine.mjs';
import {readFileSync} from 'node:fs';
test('monthly report includes empty months and reconciles streaks and totals',()=>{
 const trades=[{exit:Date.UTC(2022,0,1),pnl:10},{exit:Date.UTC(2022,0,2),pnl:-4},{exit:Date.UTC(2022,2,1),pnl:-5}];
 const months=monthlyStats(trades,Date.UTC(2022,0,1),Date.UTC(2022,3,1));
 assert.equal(months.length,3);assert.equal(months[1].trades,0);
 assert.equal(months.reduce((s,m)=>s+m.pnl,0),1);assert.equal(outcomes(trades).maxLosses,2);
});
test('BE comparison excludes a changed entry and preserves matched benefit',()=>{
 const a=[{session:1,zone:'A',entryIndex:2,reason:'BE',pnl:-1},{session:1,zone:'B',entryIndex:4,reason:'BE',pnl:-1}];
 const b=[{session:1,zone:'A',entryIndex:2,reason:'SL',pnl:-101},{session:1,zone:'B',entryIndex:5,reason:'TP',pnl:200}];
 const rows=compareBE(a,b);assert.equal(rows[0].delta,100);assert.equal(rows[1].delta,null);
});
test('generated Pine includes zone cancellation, gap filter, fixed risk and partial brackets',()=>{
 const zones='ABCD'.split('').map((name,i)=>({name,dir:i<2?1:-1,entry:i<2?0:2,stop:i<2?-1:3,target:1,enabled:true,beR:2,expiryMinutes:120,gapMin:.2,gapMax:.8,partialPct:25,partialR:2}));
 const source=researchPine(readFileSync('strategies/Tokyo-London-Four-Zone.pine','utf8'),{zones,buffer:10,carryMode:'conditional',carryR:1});
 assert.match(source,/riskAmount = input.float\(100/);assert.match(source,/researchExpiry.get\(zone\)/);assert.match(source,/strategy.exit\("P-"/);assert.match(source,/researchGapMin.get/);
 assert.doesNotMatch(source,/undefined/);
});
import {buildOptimizationData,evaluatePreset} from '../dist/four-zone-engine.mjs';
test('research expiry, gap eligibility and partial exits affect actual fills',()=>{
 const prices=new Int32Array(1440*4);
 for(let i=0;i<1440;i++)prices.set([10000,10000,10000,10000],i*4);
 prices.set([10100,10100,10100,10100],9*4);
 prices.set([10100,10100,10100,10100],10*4);
 prices.set([10000,10000,9900,10000],11*4);
 prices.set([10000,10200,10000,10200],12*4);
 prices.set([10200,10400,10200,10400],13*4);
 const data=buildOptimizationData(prices);data.sessions=[{lock:Date.UTC(2022,0,1,7),lockIndex:10,expiry:100,nextLock:200,gapHigh:10100,gapLow:9900,closingLocation:.5,period:0,year:0}];
 const zone={name:'A',dir:1,entry:.5,stop:-.5,target:2.5,enabled:true,beR:null,expiryMinutes:90,gapMin:0,gapMax:1,partialPct:50,partialR:1};
 const preset={zones:[zone],buffer:0,riskAmount:100};
 const result=evaluatePreset(data,preset,{ledger:true});
 assert.equal(result.trades,1);assert.ok(result.ledger[0].partial.qty>0);
 const full=evaluatePreset(data,{...preset,zones:[{...zone,partialPct:0}]},{ledger:true});
 assert.ok(result.ledger[0].pnl<full.ledger[0].pnl);
 assert.equal(evaluatePreset(data,{...preset,zones:[{...zone,expiryMinutes:1}]}).trades,0);
 assert.equal(evaluatePreset(data,{...preset,zones:[{...zone,gapMin:.6}]}).funnel.A.eligible,0);
});
