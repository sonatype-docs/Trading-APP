import test from 'node:test';
import assert from 'node:assert/strict';
import {pineChartWindow} from '../dist/pine-chart-window.mjs';

test('automatic 1m chart execution never inherits a five-year full-archive range',()=>{
 const total=2_630_798,range=pineChartWindow({origin:Date.UTC(2021,10,18),total,start:0,end:total,step:1});
 assert.equal(range.end,total);assert.equal(range.end-range.start,10_000);
 assert.notEqual(range.from,'2021-11-18');
});

test('chart execution includes warm-up bars before the visible range',()=>{
 const range=pineChartWindow({origin:Date.UTC(2021,0,1),total:100_000,start:50_000,end:51_000,step:15});
 assert.equal(range.start,20_000);assert.equal(range.end,51_000);
});
