import assert from 'node:assert/strict';
import {run,gapIndex} from '../dist/simulator.mjs';
function series(long){
 const p=new Int32Array(2880*4);
 for(let i=0;i<2880;i++)p.set([6500000,6500100,6499900,6500000],i*4);
 p.set([6500000,6501000,6499000,6500000],0);
 p.set(long?[6501000,6501200,6500000,6501100]:[6499000,6500000,6498800,6498900],4);
 return p;
}
for(const long of [true,false]){
 const prices=series(long),d=run(prices,gapIndex(prices),0,3,true,10,1,30,false),r=d.ledger[0];
 assert.equal(r[9],long?65040:64960);
 assert.equal(r[10],long?64980:65020);
 assert.equal(r[11],long?65220:64780);
 assert(Math.abs(r[12]*Math.abs(r[9]-r[10])-100)<1e-8);
}
const p=series(true),g=gapIndex(p);
assert.equal(run(p,g,0,3,true,0,1,30,true).ledger[0][7], 'Expiry');
const q=new Int32Array(4*7*1440);for(let i=0;i<q.length;i+=4)q.set([6500000,6501000,6499000,6500000],i);
const rows=run(q,gapIndex(q),0,3,true,0,1,30,true).ledger;
assert.equal(rows[2][7],'Weekend');assert.equal(rows[3][7],'Weekend');
console.log('Passed adverse buy/sell fills, exact risk sizing, stop/target geometry and IST weekends');
