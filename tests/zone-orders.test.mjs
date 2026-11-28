import test from 'node:test';
import assert from 'node:assert/strict';
import {zoneOrder,cycleDeadlines} from '../dist/zone-orders.mjs';
test('buy buffers expand the actual risk by forty price points',()=>{
 const order=zoneOrder({id:'A',direction:1,entryFib:0,stopFib:-1,targetFib:2},60000,61000);
 assert.equal(order.entry,60020);assert.equal(order.stop,58980);assert.equal(order.target,62000);assert.equal(order.risk,1040);
});
test('sell buffers are mirrored, targets stay unbuffered',()=>{
 const order=zoneOrder({id:'D',direction:-1,entryFib:2.7,stopFib:3.2,targetFib:-.1},60000,61000);
 assert.equal(order.entry,62680);assert.equal(order.stop,63220);assert.equal(order.target,59900);assert.equal(order.risk,540);
});
test('small ranges cannot silently create a target behind entry',()=>{
 assert.throws(()=>zoneOrder({id:'A',direction:1,entryFib:-.1,stopFib:-.5,targetFib:1.9},60000,60001),/invalid stop or target/);
});
test('daily expiry and forced close use IST across a month boundary',()=>{
 const times=cycleDeadlines(Date.parse('2026-10-31T12:30:00+05:30'));
 assert.equal(new Date(times.cancelPending).toISOString(),'2026-10-31T23:00:00.000Z');
 assert.equal(new Date(times.closePositions).toISOString(),'2026-11-01T07:00:00.000Z');
 assert.throws(()=>cycleDeadlines(times.opens+60000),/12:30 IST/);
});
