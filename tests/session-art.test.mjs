import test from 'node:test';
import assert from 'node:assert/strict';
import {prepareArt,visibleArt,priceBounds,sessionDescription} from '../dist/session-art.mjs';
test('planned order bounds include buffered stops and target prices',()=>{
 assert.deepEqual(priceBounds({boxes:[],lines:[],plans:[{price:60020,stop:58980,target:62000}]},59900,60100),[58980,62000]);
 const text=sessionDescription({plans:[{zone:'D',price:60000,stop:61020}]});
 assert.match(text,/D short limit/);assert.match(text,/SL 61,020.00/);assert.match(text,/risk 1,020.00 pts/);
});
test('planned zones remain visible through the next 04:30 IST cutoff',()=>{
 const session=Date.parse('2026-11-01T23:00:00Z'),start=Date.parse('2026-11-02T07:00:00Z');
 const art=prepareArt({boxes:[],lines:[],labels:[],plans:[{id:'TL-x-A',zone:'A',session,start,end:start+60000,price:60020,stop:58980},{id:'TL-x-D',zone:'D',session,start,end:start+60000,price:62000,stop:63000}]});
 assert.equal(art.plans[0].b-art.plans[0].a,960);
 assert.equal(art.plans[0].b,(session+86400000-Date.parse('2021-11-18T00:00:00Z'))/60000);
 assert.equal(visibleArt(art,art.plans[0].a+500,art.plans[0].a+501).plans.length,2);
});
test('session colors recover groups and plan labels recover targets',()=>{
 const tokyo=Date.parse('2026-11-02T23:00:00Z'),gap=tokyo+21600000,london=gap+7200000,start=london;
 const box=(left,right,border_color)=>({left,right,top:61000,bottom:60000,border_color});
 const art=prepareArt({
  boxes:[box(tokyo,gap,'#a78bfa'),box(gap,london,'#f59e0b'),box(london,london+32400000,'#22d3ee')],lines:[],
  labels:[{x:start,y:60020,text:'A BUY\nE 60020.00 · SL 58980.00\nTP 62000.00'}],
  plans:[{id:'TL-x-A',zone:'A',session:tokyo,start,end:start+60000,price:60020,stop:58980}]
 });
 assert.equal(art.groups.length,1);
 assert.equal(art.groups[0].gap.session,'Gap');
 assert.equal(art.groups[0].london.session,'London');
 assert.equal(art.groups[0].plans[0].target,62000);
});
