import test from 'node:test';
import assert from 'node:assert/strict';
import {resultKey} from '../dist/pine-cache.mjs';

test('result cache identity covers strategy, runtime, dates, prices and verified intrabars',async()=>{
 const bars={start:0,step:1,values:new Float64Array([100,101,99,100,1]),observed:new Uint32Array([1])};
 const chunks=[{start:0,end:60000,values:new Int32Array([100,101,99,100])}];
 const key=await resultKey(['engine'],'source',bars,chunks);
 assert.equal(await resultKey(['engine'],'source',structuredClone(bars),structuredClone(chunks)),key);
 assert.notEqual(await resultKey(['new engine'],'source',bars,chunks),key);
 assert.notEqual(await resultKey(['engine'],'changed risk',bars,chunks),key);
 for(const property of ['start','step']){
  const changed=structuredClone(bars);changed[property]++;
  assert.notEqual(await resultKey(['engine'],'source',changed,chunks),key);
 }
 for(const property of ['values','observed']){
  const changed=structuredClone(bars);changed[property][0]++;
  assert.notEqual(await resultKey(['engine'],'source',changed,chunks),key);
 }
 const corrected=structuredClone(chunks);corrected[0].values[1]++;
 assert.notEqual(await resultKey(['engine'],'source',bars,corrected),key);
 const moved=structuredClone(chunks);moved[0].start=10000;
 assert.notEqual(await resultKey(['engine'],'source',bars,moved),key);
});
