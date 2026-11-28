// Package a verified local audit result for the existing saved-run chart UI.
import {readFileSync,writeFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
const path=process.argv[2];if(!path)throw Error('Pass the completed audit report path');
const report=JSON.parse(readFileSync(path));
const variants={
 "fca6d6eb300287c44e2981e791a0ea3637c18cdc77e27c7945c61223b83622a3":{file:'Tokyo-London-Four-Zone-Partial.pine',run:'tokyo-four-zone-partial-five-year'},
 '4677bb94588ba2de8a424f794e875020c624567bc5336e2c5880a3277fe525e0':{file:'Tokyo-London-Fibonacci.pine',run:'tokyo-five-year'},
 '577aaf1c346f051aecca26bfdeb31add990d1a7812ae120e13d3075267738412':{file:'Tokyo-London-Four-Zone-Baseline.pine',run:'tokyo-four-zone-baseline-five-year'},
 'fa52256c9a86221a76d2aeb1677e9b5f42aa1a790a73e2cb4f9887a9085639a0':{file:'Tokyo-London-Four-Zone.pine',run:'tokyo-four-zone-five-year'},
 '56999200f7d85c2de6799bce7489cbb19b0aed1683dedb6cdc29ecd6218a036b':{file:'Tokyo-London-Four-Zone.pine',run:'tokyo-four-zone-five-year'}
};
const variant=variants[report.scriptSha256];if(!variant)throw Error('Audit strategy is not an approved saved-run variant');
const code=readFileSync('strategies/'+variant.file,'utf8');
if(report.scriptSha256!==createHash('sha256').update(code).digest('hex'))throw Error('Strategy changed since audit');
if(report.result.type!=='result'||Math.abs(report.difference)>1e-6)throw Error('Audit did not reconcile');
const saved={step:1,from:report.from.slice(0,10),to:new Date(Date.parse(report.toExclusive)-60000).toISOString().slice(0,10),code,result:report.result};
const server=readFileSync('scripts/serve.mjs','utf8');
const token=server.match(/#run=[a-z0-9-]+\.([A-Za-z0-9_-]{43})/)[1];
const key=await crypto.subtle.importKey('raw',Buffer.from(token,'base64url'),'AES-GCM',false,['encrypt']);
const iv=crypto.getRandomValues(new Uint8Array(12)),encrypted=await crypto.subtle.encrypt({name:'AES-GCM',iv},key,new TextEncoder().encode(JSON.stringify(saved)));
writeFileSync('dist/history/'+variant.run+'.run',Buffer.concat([iv,Buffer.from(encrypted)]));
writeFileSync('scripts/serve.mjs',server.replace(/#run=[a-z0-9-]+\./,'#run='+variant.run+'.'));
console.log('Saved '+variant.file+' run; root URL will open it after server restart.');
