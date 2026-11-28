import {describe} from '../dist/context.mjs';
import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {appendBlock,gapIndex,run,summary,columns} from '../dist/simulator.mjs';
const root=new URL('../dist/',import.meta.url),manifest=JSON.parse(fs.readFileSync(new URL('history/manifest.json',root)));
const prices=new Int32Array(4*manifest.reduce((a,b)=>a+b[1],0));let offset=0;
for(const [name,n] of manifest){const b=gunzipSync(fs.readFileSync(new URL('history/'+name,root)));appendBlock(prices,offset,b.buffer.slice(b.byteOffset,b.byteOffset+b.byteLength));offset+=n*4;}
const gaps=gapIndex(prices),rows=[];
for(const rr of [2,3,4])for(let m=0;m<1440;m++)rows.push(summary(m,rr,run(prices,gaps,m,rr)));
rows.sort((a,b)=>b[7]-a[7]);
fs.writeFileSync(new URL('results.csv',root),[columns.join(','),...rows.map(r=>r.map(x=>x==null?'':Number(x.toFixed(8))).join(','))].join('\n')+'\n');
const [m,rr]=rows[0];const winner={m,rr,...run(prices,gaps,m,rr,true)};
winner.features=describe(prices,winner.ledger);
fs.writeFileSync(new URL('winner.json',root),JSON.stringify(winner));
console.log(rows[0],rows.length);
// Cache the initial paired setup so opening the runner does not require downloading every price block.
const points=10, initial={m,rr,points,...run(prices,gaps,m,rr,true,points)};
initial.original=winner.ledger;initial.baseline=winner.s;initial.beforeFeatures=winner.features;initial.features=describe(prices,initial.ledger);
fs.writeFileSync(new URL('initial-pair.json',root),JSON.stringify(initial));
const extended=[];
for(const target of [2,3,4])for(let minute=0;minute<1440;minute++)extended.push(summary(minute,target,run(prices,gaps,minute,target,false,points)));
fs.writeFileSync(new URL('extended-results.csv',root),[columns.join(','),...extended.map(r=>r.join(','))].join('\n'));
