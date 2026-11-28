import test from 'node:test';
import assert from 'node:assert/strict';
import {chartBars} from '../dist/chart-feed.mjs';
import {velaBars} from '../dist/vela-provider.mjs';
test('metals retain millipoint bid precision through chart aggregation and Vela',()=>{
 const prices=new Float64Array([31.123,31.129,31.121,31.125,31.125,31.132,31.124,31.131].map(price=>price*100));
 const packet=chartBars(prices,new Float64Array([1e8,2e8]),2,0,2);
 const {rows}=velaBars(packet);assert.equal(rows.length,1);
 for(const [key,value] of Object.entries({open:31.123,high:31.132,low:31.121,close:31.131,volume:3}))assert.ok(Math.abs(rows[0][key]-value)<1e-10,key);
});
test('missing foreign minutes are not replaced by prior prices',()=>{
 const packet=chartBars(new Float64Array([3112.3,3112.9,3112.1,3112.5,0,0,0,0]),new Float64Array([1e8,0]),2,0,2);
 assert.equal(packet.observed[0],1);assert.equal(velaBars(packet).rows.length,0);
});
