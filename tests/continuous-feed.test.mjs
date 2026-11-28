import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import path from 'node:path';
import {decodeKlines,openFeed} from '../scripts/continuous-feed.mjs';

const m=60000,from=Date.UTC(2026,10,18,23,59);
const bar=t=>[t,'60000.00','60002.00','59999.00','60001.00','0.00000001',t+m-1];
test('feed rejects duplicate and still-forming candles and keeps exchange units',()=>{
 assert.deepEqual(decodeKlines([bar(from)],from,from+m)[0],[from,6000000,6000200,5999900,6000100,1,from+m-1]);
 assert.throws(()=>decodeKlines([bar(from),bar(from)],from,from+m));
 assert.throws(()=>decodeKlines([bar(from+m)],from,from+m));
});
test('restart resumes after the last committed candle across UTC midnight and exchange gaps',async t=>{
 const dir=await mkdtemp(path.join(tmpdir(),'btcusdt-feed-'));t.after(()=>rm(dir,{recursive:true}));
 let now=from+3*m;
 const source=[from,from+2*m,from+3*m].map(bar),requests=[];
 t.mock.method(globalThis,'fetch',async url=>{
  const q=new URL(url);
  if(q.pathname.endsWith('/time'))return Response.json({serverTime:now});
  const start=Number(q.searchParams.get('startTime'));requests.push(start);
  return Response.json(source.filter(k=>k[0]>=start&&k[0]<=Number(q.searchParams.get('endTime'))));
 });
 const original=await openFeed(dir,from);await original.sync();
 assert.deepEqual((await original.page(from)).rows.map(k=>k[0]),[from,from+2*m]);
 const resumed=await openFeed(dir,from);now+=m;await resumed.sync();await resumed.sync();
 assert.deepEqual(requests,[from,from+3*m]);
 assert.equal((await resumed.page(from)).rows.length,3);
});
