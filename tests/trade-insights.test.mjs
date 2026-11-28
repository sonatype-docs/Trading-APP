import test from 'node:test';
import assert from 'node:assert/strict';
import {summarizeTrades,formatDuration} from '../dist/trade-insights.mjs';

test('trade insights reconcile P&L, risk, streaks and grouped statistics',()=>{
 const result={dd:180,trades:[
  {id:'TL-1-A',entry:0,exit:60000,price:100,size:2,exitPrice:110,pnl:20},
  {id:'TL-2-C',entry:120000,exit:240000,price:120,size:-1,exitPrice:130,pnl:-10},
  {id:'TL-3-A',entry:300000,exit:480000,price:100,size:1,exitPrice:105,pnl:5}],
  art:{plans:[{id:'TL-1-A',stop:95},{id:'TL-2-C',stop:125},{id:'TL-3-A',stop:95}]}};
 const s=summarizeTrades(result,1000);
 assert.equal(s.net,15);assert.equal(s.grossProfit,25);assert.equal(s.grossLoss,10);assert.equal(s.profitFactor,2.5);
 assert.ok(Math.abs(s.winRate-200/3)<1e-12);assert.equal(s.maxWins,1);assert.equal(s.maxLosses,1);assert.equal(s.rows[0].rMultiple,2);
 assert.deepEqual(s.byZone.map(x=>[x.name,x.trades,x.pnl]),[['A',2,25],['C',1,-10]]);
 assert.equal(s.bestZone.name,'A');assert.equal(s.worstZone.name,'C');assert.equal(s.bestZone.medianTrade,12.5);
 assert.equal(s.bestZone.profitFactor,Infinity);assert.equal(s.worstZone.maxDrawdown,10);assert.equal(s.zoneRanked[0].pnl,25);
 assert.equal(formatDuration(90*60000),'1.5h');
});

test('excluding zones recomputes every aggregate from the existing ledger',()=>{
 const trades=[
  {id:'TL-1-A',entry:0,exit:60000,price:100,size:1,pnl:30,mfe:40,mae:5},
  {id:'TL-2-B',entry:60000,exit:120000,price:100,size:1,pnl:-20,mfe:4,mae:25},
  {id:'TL-3-C',entry:120000,exit:180000,price:100,size:-1,pnl:10,mfe:15,mae:3}];
 const plans=trades.map(t=>({id:t.id,stop:t.size>0?90:110}));
 const selected=new Set(['A','C']),filtered=trades.filter(t=>selected.has(/-([A-D])$/.exec(t.id)[1]));
 const s=summarizeTrades({trades:filtered,art:{plans}},1000);
 assert.equal(s.closed,2);assert.equal(s.net,40);assert.equal(s.winRate,100);assert.equal(s.grossLoss,0);
 assert.deepEqual(s.zoneRanked.map(zone=>zone.name),['A','C']);assert.equal(s.maxClosedDrawdown,0);
});
