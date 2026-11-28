import assert from 'node:assert/strict';
import {run,gapIndex} from '../dist/simulator.mjs';
function trade(rr,on,bars){
 const p=new Int32Array(1440*4);
 for(let i=0;i<1440;i++)p.set([10500,10900,10100,10500],i*4);
 p.set([10500,11000,10000,10500],0);
 for(let i=0;i<bars.length;i++)p.set(bars[i].map(v=>Math.round(v*100)),(i+1)*4);
 return run(p,gapIndex(p),0,rr,true,0,1,0,false,on).ledger[0];
}
const bars=[[110,115,105,114],[120,131,115,125],[125,126,109,111]];
for(const rr of [3,4]){
 const r=trade(rr,true,bars);assert.equal(r[7],'BE stop');assert.equal(r[15],0);assert.equal(r[17],2);assert.equal(r[10],100);assert.equal(r[18],110);assert.equal(r[12],10);
 assert.equal(trade(rr,false,bars)[17],null);
 const gap=trade(rr,true,[bars[0],bars[1],[108,109,106,108]]);assert.equal(gap[15],-20);
 const same=trade(rr,true,[bars[0],[120,131,109,120]]);assert.equal(same[7],'BE stop');
 const crossed=trade(rr,true,[bars[0],[120,155,109,140]]);assert.equal(crossed[7],'BE stop');
 const conflict=trade(rr,true,[[110,145,99,120]]);assert.equal(conflict[7],'Stop');assert.equal(conflict[15],-100);
}
for(const rr of [1,2])assert.deepEqual(trade(rr,true,bars),trade(rr,false,bars));
const short=trade(4,true,[[100,105,95,96],[90,95,79,85],[85,101,80,100]]);assert.equal(short[7],'BE stop');assert.equal(short[15],0);assert.equal(short[18],100);
console.log('Passed long/short BE, OFF, 1R/2R exclusions, same-bar ambiguity, stop priority and adverse gaps');
