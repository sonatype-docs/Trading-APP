import test from 'node:test';
import assert from 'node:assert/strict';
import {journalModel} from '../dist/journal-model.mjs';
import {summarizeTrades} from '../dist/trade-insights.mjs';
import {timeframeMinutes,velaBars} from '../dist/vela-provider.mjs';
import {START} from '../dist/simulator.mjs';
const time=Date.parse('2026-10-01T20:00:00Z');
const trade=(id,offset,pnl,exitComment,size=1)=>({id,entry:time,exit:time+offset*60000,size,price:1000,exitPrice:1000+pnl/size,pnl,exitComment});
test('journal preserves position grouping, BE neutrality, time exits and totals across calendar',()=>{
 const result={trades:[trade('TL-A',1,50,'PARTIAL',.5),trade('TL-A',2,-.5,'BE',.5),trade('TL-B',3,-100,'SL'),trade('TL-C',4,-.5,'BE'),trade('TL-D',5,25,'12:30 IST new-zone close')]};
 const model=journalModel(result),original=summarizeTrades(result);
 assert.equal(model.summary.closed,4);assert.equal(model.summary.net,-25);assert.equal(model.summary.winRate,50);
 assert.deepEqual(model.summary.rows.map(r=>r.pnl),original.rows.map(r=>r.pnl));
 assert.equal(model.days.reduce((s,d)=>s+d.netPnl,0),original.net);
 assert.equal(model.calendar(2026,10).monthNetPnl,original.net);
 assert.equal(model.metrics.winRate,.5);assert.equal(model.edge.score,null);
 const zone=journalModel(result,{zone:'A'});assert.equal(zone.summary.net,50);assert.equal(zone.summary.closed,1);
});
test('journal date filters and calendar use the same UTC/IST midnight convention',()=>{
 const result={trades:[trade('TL-A',1,50,'TP')]};
 assert.equal(journalModel(result,{from:'2026-10-02',to:'2026-10-02',timezone:'UTC'}).summary.closed,0);
 const ist=journalModel(result,{from:'2026-10-02',to:'2026-10-02',timezone:'Asia/Kolkata'});
 assert.equal(ist.summary.closed,1);assert.equal(ist.days[0].date,'2026-10-02');
});
test('Vela adapter preserves cents, BTC volume and open times without filling gaps or partials',()=>{
 const result=velaBars({start:60,step:5,observed:new Uint32Array([5,0,4,5]),partial:new Uint8Array([0,0,0,1]),values:new Float64Array([10000,11000,9000,10500,1.25,...Array(15).fill(0)])});
 assert.deepEqual(result.rows,[{time:START+60*60000,open:100,high:110,low:90,close:105,volume:1.25}]);
 assert.equal(result.gaps,1);assert.equal(result.incomplete,2);
 assert.equal(timeframeMinutes('1D'),1440);assert.equal(timeframeMinutes('1m'),1);assert.equal(timeframeMinutes('4h'),240);
 assert.throws(()=>timeframeMinutes('1M'),/Unsupported/);
});
