// Research replay only. Production strategy/runtime files are unchanged.
import fs from 'node:fs';import {gunzipSync} from 'node:zlib';import {runInThisContext} from 'node:vm';import {createHash} from 'node:crypto';
import {appendBlock,START} from '../dist/simulator.mjs';import {summarizeTrades} from '../dist/trade-insights.mjs';
const from=Date.parse(process.argv[2]||'2021-11-18'),to=Date.parse(process.argv[3]||'2026-11-18T08:24Z'),which=process.argv[4]||'both',fast=process.argv[5]!=='baseline',threshold=Number(process.argv[6]||1);
if(![.75,1,1.5,2].includes(threshold))throw Error('Choose a prespecified threshold');
if(!['both','C','D'].includes(which))throw Error('Choose both, C or D');
const meta=JSON.parse(fs.readFileSync('dist/coverage.json'));if(from<START||to>meta.end||to<=from)throw Error('Invalid archive range');
const base=fs.readFileSync('strategies/Tokyo-London-Four-Zone-Partial.pine','utf8'),zoneCondition=which==='both'?'zone >= 2':'zone == '+(which==='C'?2:3);
const code=base.replace('and direction * (target - entry) > 0)', 'and direction * (target - entry) > 0 and not ('+zoneCondition+' and (gapHi - gapLo) / close * 100 > '+threshold+'))');
if(code===base)throw Error('Could not install formation filter');
const prices=new Int32Array(meta.expected*4);let offset=0;
for(const [file,count]of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
for(const [i,...ohlc]of JSON.parse(fs.readFileSync('dist/history/tail.json')))prices.set(ohlc,i*4);
const vb=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat')),volume=new Float64Array(vb.buffer.slice(vb.byteOffset,vb.byteOffset+vb.byteLength)),count=(to-from)/60000,values=new Float64Array(count*5),observed=new Uint16Array(count);
for(let i=0;i<count;i++){const m=(from-START)/60000+i;values.set(prices.subarray(m*4,m*4+4),i*5);values[i*5+4]=volume[m]/1e8;observed[i]=prices[m*4]&&!meta.early_closes.some(([t])=>t===from+i*60000)?1:0;}
let reply;globalThis.self={};globalThis.postMessage=r=>{if(r.type!=='progress')reply=r;};
for(const file of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','pine-execute.js']){
 let runtime=fs.readFileSync('dist/'+file,'utf8');
 if(file==='four-zone-native.js'){
  // Pin this exact research source only for this disposable process.
  runtime=runtime.replace("fingerprint==='b3d0de8f823769b9'","fingerprint==='"+pineBodyFingerprint(code)+"'");
  const predicate=which==='both'?'z>=2':'z==='+ (which==='C'?2:3);
  runtime=runtime.replace('active[z]=dir*(e-s)>0&&dir*(t-e)>0;', 'active[z]=dir*(e-s)>0&&dir*(t-e)>0;if('+predicate+'&&(gh-gl)/c.close*100>'+threshold+')active[z]=false;');
 }
 runInThisContext(runtime);
}
const started=Date.now();await self.onmessage({data:{code,step:1,startMs:from,values,observed,fastDrawings:fast,approvedCode:fast?code:undefined}});if(reply.type!=='result')throw Error(reply.message);
const s=summarizeTrades(reply),summary={which,threshold,from,to,fast,seconds:(Date.now()-started)/1000,net:s.net,brokerNet:reply.net,closed:s.closed,wins:s.wins,losses:s.losses,winRate:s.winRate,dd:s.maxClosedDrawdown,pf:s.profitFactor,maxLosses:s.maxLosses,ledgerHash:createHash('sha256').update(JSON.stringify(reply.trades)).digest('hex')};
const output=process.env.STUDY_OUTPUT||'/tmp/pretrade-replay-'+which+'-'+(fast?'fast':'regular')+'.json';fs.writeFileSync(output,JSON.stringify({summary,code,result:reply}));console.log(JSON.stringify(summary));
