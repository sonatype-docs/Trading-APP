import assert from 'node:assert/strict';
import test from 'node:test';
import {chartBars} from '../dist/chart-feed.mjs';
test('UTC buckets retain edges, source count, gaps and exact BTC volume',()=>{
 const p=Int32Array.from([0,0,0,0,100,150,90,125,126,180,120,135,0,0,0,0,0,0,0,0,0,0,0,0,170,210,140,190]);
 const v=Float64Array.of(0,10,8,0,0,0,6);
 const bars=chartBars(p,v,3,1,7);
 assert.deepEqual([...bars.observed],[2,0,1]);
 assert.deepEqual([...bars.values],[100,180,90,135,18/1e8,0,0,0,0,0,170,210,140,190,6/1e8]);
 assert.equal(chartBars(p,v,3,6,7).start,6);
});

test('source partials retain OHLC and counts while marking their aggregate incomplete',()=>{
 const prices=Int32Array.from([100,110,90,105,105,120,100,115]);
 const volume=Float64Array.from([100000000,200000000]);
 const result=chartBars(prices,volume,2,0,2,new Set([1]));
 assert.deepEqual([...result.values],[100,120,90,115,3]);
 assert.deepEqual([...result.observed],[2]);
 assert.deepEqual([...result.partial],[1]);
});
