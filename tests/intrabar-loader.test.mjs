import test from 'node:test';
import assert from 'node:assert/strict';
import {gzipSync} from 'node:zlib';
import {createHash} from 'node:crypto';
import {loadIntrabars} from '../dist/intrabar-loader.mjs';
const raw=new Int32Array(24).fill(10000), compressed=gzipSync(raw);
const chunk={file:'day.dat',start:0,end:60000,sha256:createHash('sha256').update(compressed).digest('hex')};
function fixture(chunks=[chunk],bytes=compressed){
 const calls=[];
 return {calls,fetcher:async url=>{calls.push(url);return url.endsWith('manifest.json')?Response.json({version:1,intervalMs:10000,chunks}):new Response(bytes);}};
}
test('loads only requested chunks and verifies bytes',async()=>{
 const f=fixture([chunk,{...chunk,start:60000,end:120000,file:'next.dat'}]);
 const result=await loadIntrabars(0,60000,f);
 assert.equal(result.length,1);assert.deepEqual(result[0].values,raw);assert.equal(f.calls.length,2);
});
test('rejects uncovered periods before fetching prices',async()=>{
 const f=fixture();await assert.rejects(loadIntrabars(0,120000,f),/coverage is unavailable/);assert.equal(f.calls.length,1);
});
test('rejects changed chunk bytes',async()=>{
 await assert.rejects(loadIntrabars(0,60000,fixture([chunk],new Uint8Array([1,2,3]))),/checksum mismatch/);
});
test('blocks invalid chart minutes but preserves explicit chart gaps',async()=>{
 const c={...chunk,invalidMinutes:[0]};
 await assert.rejects(loadIntrabars(0,60000,fixture([c])),/validation failed/);
 const result=await loadIntrabars(0,60000,{...fixture([c]),observed:[0]});
 assert.equal(result.length,1);
});
