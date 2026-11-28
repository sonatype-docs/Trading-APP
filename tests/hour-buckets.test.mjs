import test from 'node:test';
import assert from 'node:assert/strict';
import {entryHour,filterEntryHours,hourMatrix,bucketLabel} from '../dist/hour-buckets.mjs';

const at=value=>Date.parse(value);
const trades=[
 {id:'A',entry:at('2026-11-18T18:45:00Z'),exit:at('2026-11-18T19:00:00Z'),price:100,size:1,pnl:30,exitComment:'TP'},
 {id:'B',entry:at('2026-11-18T20:00:00Z'),exit:at('2026-11-18T21:00:00Z'),price:100,size:1,pnl:-20,exitComment:'SL'},
 {id:'C',entry:at('2026-11-19T01:00:00Z'),exit:at('2026-11-19T01:10:00Z'),price:100,size:1,pnl:0,exitComment:'BE'}
];

test('entry hours use the entry instant and cross IST midnight correctly',()=>{
 assert.equal(entryHour(trades[0].entry,'UTC'),18);
 assert.equal(entryHour(trades[0].entry,'IST'),0);
 assert.equal(entryHour(trades[1].entry,'IST'),1);
 assert.equal(bucketLabel(22,2),'22:00–00:00');
});

test('hour matrix reconciles to the ledger and excludes BE from win rate',()=>{
 const matrix=hourMatrix(trades,2,'IST',1000);
 assert.equal(matrix.length,12);
 assert.equal(matrix[0].closed,2);
 assert.equal(matrix[0].net,10);
 assert.equal(matrix[0].winRate,50);
 assert.equal(matrix[0].profitFactor,1.5);
 assert.equal(matrix[3].closed,1);
 assert.equal(matrix[3].decisive,0);
 assert.equal(matrix.reduce((sum,row)=>sum+row.net,0),10);
 const filtered=filterEntryHours(trades,new Set([0]),'IST');
 assert.deepEqual(filtered.map(trade=>trade.id),['A']);
});
