import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {appendBlock,gapIndex,run,summary,columns} from '../dist/simulator.mjs';
import {describe} from '../dist/context.mjs';
const base=new URL('../dist/',import.meta.url);
const files=JSON.parse(fs.readFileSync(new URL('history/manifest.json',base)));
const prices=new Int32Array(4*files.reduce((n,r)=>n+r[1],0));let offset=0;
for(const [file,n] of files){const b=gunzipSync(fs.readFileSync(new URL('history/'+file,base)));appendBlock(prices,offset,b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength));offset+=n*4;}
const gaps=gapIndex(prices),rows=[];
for(const tf of [1,3,5,15,30]){
 for(const rr of [1,2,3,4])for(let m=0;m<1440;m++)rows.push([tf,...summary(m,rr,run(prices,gaps,m,rr,false,10,tf,30,true,true))]);
 console.log('Completed',tf+'m');
 fs.writeFileSync(new URL('matrix.csv',base),[['entry_tf_minutes',...columns,'spread_price_points','skip_weekends_ist','extra_sl_points','be_at_2r_3r_4r'].join(','),...rows.map(r=>[...r,30,1,10,1].join(','))].join('\n'));
}
const best=rows.reduce((a,b)=>a[8]>=b[8]?a:b);
const [tf,m,rr]=best;
const d={tf,m,rr,points:10,spread:30,skipWeekends:true,breakEven:true,...run(prices,gaps,m,rr,true,10,tf,30,true,true)};
const original=run(prices,gaps,m,rr,true,0,tf,30,true,true);
d.original=original.ledger;d.baseline=original.s;d.features=describe(prices,d.ledger,tf);d.beforeFeatures=describe(prices,original.ledger,tf);
fs.writeFileSync(new URL('initial-pair.json',base),JSON.stringify(d));
console.log('Train-selected leader',best);
