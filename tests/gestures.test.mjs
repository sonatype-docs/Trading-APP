import test from 'node:test';
import assert from 'node:assert/strict';
import {contactPair,gestureView} from '../dist/gestures.mjs';

const pair=(a,b)=>contactPair({x:a,y:70},{x:b,y:70});
const origin={start:2000,span:1000,pair:pair(200,400)};
const move=(a,b)=>gestureView(origin,pair(a,b),0,1000,5000);

test('parallel swipes preserve scale in both directions',()=>{
 assert.deepEqual(move(300,500),{start:1900,span:1000});
 assert.deepEqual(move(100,300),{start:2100,span:1000});
 assert.equal(move(301,499).span,1000);
});
test('pinch and translation keep the original time under the moving midpoint',()=>{
 const v=move(200,600);
 assert.equal(v.span,500);
 assert.equal(v.start+.4*v.span,origin.start+.3*origin.span);
});
test('camera stops at the ends of history and respects zoom limits',()=>{
 assert.equal(move(3000,3200).start,0);
 assert.equal(move(-3000,-2800).start,4000);
 assert.deepEqual(move(299,301),{start:0,span:5000});
 assert.equal(move(-99700,100300).span,12);
});

test('vertical dragging preserves price distance and reverses exactly',async()=>{
 const {translatePrice}=await import('../dist/gestures.mjs');
 const moved=translatePrice([100,200],50,500);
 assert.deepEqual(moved,[110,210]);
 assert.deepEqual(translatePrice(moved,-50,500),[100,200]);
 const log=translatePrice([100,200],50,500,true);
 assert.equal(log[1]/log[0],2);
 const restored=translatePrice(log,-50,500,true);
 assert.ok(Math.abs(restored[0]-100)<1e-10);
 assert.deepEqual(translatePrice([100,200],50,0),[100,200]);
});

test('price scaling keeps the cursor price anchored in linear and log mode',async()=>{
 const {scalePrice}=await import('../dist/gestures.mjs');
 assert.deepEqual(scalePrice([100,200],2,.25),[75,275]);
 const result=scalePrice([100,400],2,.5,true);
 assert.ok(Math.abs(Math.sqrt(result[0]*result[1])-200)<1e-8);
});
