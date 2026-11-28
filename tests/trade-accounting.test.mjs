import test from 'node:test';
import assert from 'node:assert/strict';
import {accountTrades,reportingTrade} from '../dist/trade-accounting.mjs';
import {outcomes} from '../dist/research-stats.mjs';
import {summarizeTrades} from '../dist/trade-insights.mjs';
test('pure BE is zero, skipped by win rate and skipped without breaking streaks',()=>{
 const trades=[{id:'A',entry:0,exit:1,pnl:-100,exitComment:'SL'}, {id:'B',entry:2,exit:3,pnl:-.5,exitComment:'BE'}, {id:'C',entry:4,exit:5,pnl:-100,exitComment:'SL'}, {id:'D',entry:6,exit:7,pnl:200,exitComment:'TP'}, {id:'E',entry:8,exit:9,pnl:50,exitComment:'12:30 IST new-zone close'}];
 const result=summarizeTrades({trades});
 assert.equal(result.net,50);assert.equal(result.rows[1].pnl,0);assert.equal(result.rows[1].brokerPnl,-.5);
 assert.equal(result.wins,1);assert.equal(result.losses,2);assert.equal(result.decisive,3);assert.ok(Math.abs(result.winRate-100/3)<1e-10);assert.equal(result.maxLosses,2);
 const stats=outcomes(trades);assert.equal(stats.pnl,50);assert.ok(Math.abs(stats.winRate-100/3)<1e-10);assert.equal(stats.maxLosses,2);
});
test('partial TP plus BE counts one original position and retains partial profits',()=>{
 const trades=[{id:'TL-1-A',entry:0,exit:1,size:.5,price:100,pnl:49.9,exitComment:'PARTIAL'}, {id:'TL-1-A',entry:0,exit:2,size:.5,price:100,pnl:-.4,exitComment:'BE'}];
 const result=accountTrades(trades);assert.equal(result.length,1);assert.equal(result[0].pnl,49.9);assert.equal(result[0].brokerPnl,49.5);assert.equal(result[0].size,1);
 const summary=summarizeTrades({trades});assert.equal(summary.closed,1);assert.equal(summary.wins,1);assert.equal(summary.winRate,100);
 assert.deepEqual(accountTrades(result),result);
});
test('partial TP plus SL uses whole-position result, BE screening retains only partial proceeds',()=>{
 const trades=[{id:'A',entry:0,exit:1,size:.5,pnl:49,exitComment:'PARTIAL'}, {id:'A',entry:0,exit:2,size:.5,pnl:-51,exitComment:'SL'}];
 assert.equal(summarizeTrades({trades}).losses,1);
 const raw={reason:'BE',entry:100,dir:1,pnl:49.3,partial:{qty:.5,price:200,realizedPnl:49.9}};
 assert.equal(reportingTrade(raw).pnl,49.9);assert.equal(outcomes([raw]).wins,1);
});
