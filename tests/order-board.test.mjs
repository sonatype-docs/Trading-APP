import test from 'node:test';
import assert from 'node:assert/strict';
import {filledZoneArt,orderRows} from '../dist/order-board.mjs';
import {prepareArt} from '../dist/session-art.mjs';
const plans=['A','B','C','D'].map((zone,i)=>({id:zone,zone,price:100+i,stop:90+i,target:120,a:10,b:100}));
const art={boxes:[{session:'Tokyo',a:0,b:10},{}],lines:[{zoneName:'A',a:10,b:100},{caption:'fib',a:10,b:100,y1:105,y2:105}],labels:[{}],plans};
const trades=[{id:'A',entry:20,exit:30,price:101,exitComment:'TP'}];
test('saved orders recover initial stop and target from formation labels despite delayed submission',()=>{
 const session=Date.UTC(2026,10,16,23),formation=session+8*3600000;
 const prepared=prepareArt({boxes:[],lines:[],labels:[{x:formation,y:100,text:'A BUY\nE 100.00 · SL 90.00\nTP 120.00'}],plans:[{id:'A',zone:'A',session,start:formation+60000,price:100,stop:100}]});
 assert.equal(prepared.plans[0].stop,90);assert.equal(prepared.plans[0].target,120);
});
test('pending prices stay in four-row board and risk zones begin only at a fill',()=>{
 assert.equal(filledZoneArt(art,trades,19).plans.length,0);
 const before=orderRows({plans},trades,19);
 assert.equal(before.length,4);assert.equal(before[0].triggered,false);assert.equal(before[0].result,'Pending');
 const during=filledZoneArt(art,trades,25);
 assert.equal(during.plans.length,1);assert.equal(during.plans[0].a,20);assert.equal(during.plans[0].b,26);
 assert.equal(during.plans[0].price,101);assert.equal(during.boxes.filter(b=>b.session).length,1);assert.equal(during.lines.length,1);
 assert.equal(orderRows({plans},trades,25)[0].result,'Open');
 assert.equal(filledZoneArt(art,trades,90).plans[0].b,30);
 assert.equal(orderRows({plans},trades,90)[0].result,'TP');
 assert.equal(orderRows({plans},trades,101)[1].result,'Expired');
});

test('each Fibonacci band ends at its own fill, while untouched bands reach order expiry',()=>{
 const bands=(now,ledger=trades)=>filledZoneArt(art,trades,now,10,100,ledger).boxes
  .filter(b=>b.fib&&b.zoneName==='A').map(b=>[b.a,b.b]);
 assert.deepEqual(bands(19),[[10,100]]);
 assert.deepEqual(bands(25),[[10,20]]);
 assert.deepEqual(bands(90),[[10,20]]);
 assert.deepEqual(bands(90,[...trades,{id:'B',entry:25,exit:null}]),[[10,20]]);
 const untouched=filledZoneArt(art,trades,90,10,100).boxes.filter(b=>b.fib&&b.zoneName==='C');
 assert.deepEqual(untouched.map(({a,b})=>[a,b]),[[10,100]]);
 assert.deepEqual(filledZoneArt(art,trades,90,10,100,[]).boxes.filter(b=>b.fib&&b.zoneName==='A').map(({a,b})=>[a,b]),[[10,100]]);
});
