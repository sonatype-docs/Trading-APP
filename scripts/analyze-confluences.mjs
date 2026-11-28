import fs from 'node:fs';import {gunzipSync} from 'node:zlib';
import {appendBlock,START} from '../dist/simulator.mjs';
import {buildOptimizationData,evaluatePreset} from '../dist/four-zone-engine.mjs';
import {outcomes} from '../dist/research-stats.mjs';
const meta=JSON.parse(fs.readFileSync('dist/coverage.json')),prices=new Int32Array(meta.expected*4);let offset=0;
for(const [file,count] of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
for(const [i,...ohlc] of JSON.parse(fs.readFileSync('dist/history/tail.json')))prices.set(ohlc,i*4);
const data=buildOptimizationData(prices,meta.early_closes.map(([t])=>t));
const base={buffer:0,riskAmount:100,breakEvenR:1.5,carryMode:'zones',zones:[['A',1,.3,0,1.9],['B',1,-2.2,-2.5,-.5],['C',-1,2.1,2.6,-.5],['D',-1,2.8,3.4,.3]].map(([name,dir,entry,stop,target])=>({name,dir,entry,stop,target}))};
const summarize=rows=>outcomes(rows.slice().sort((a,b)=>a.exitIndex-b.exitIndex));
function evaluate(name,preset=base,sessions=data.sessions){const r=evaluatePreset({...data,sessions},preset,{ledger:true});return {name,preset,all:summarize(r.ledger),periods:[0,1,2].map(p=>summarize(r.ledger.filter(t=>t.period===p))),ledger:r.ledger};}
const baseline=evaluate('P05 baseline'),trials=[];
const add=(name,preset,sessions)=>{const r=evaluate(name,preset,sessions);trials.push(r);return r;};
for(let z=0;z<4;z++){
 const tweak=(name,props)=>{const p=structuredClone(base);Object.assign(p.zones[z],props);add(base.zones[z].name+' '+name,p);};
 for(const v of [120,240,360,480,720])tweak('expiry '+v,{expiryMinutes:v});
 for(const v of [null,1,2,2.5,3])tweak('BE '+v,{beR:v});
 for(const [min,max] of [[0,.25],[.25,.75],[.75,1],[0,.5],[.5,1],[.1,.9]])tweak('gap '+min+'-'+max,{gapMin:min,gapMax:max});
 for(const pct of [25,50])for(const r of [1,2,3])tweak('partial '+pct+'% at '+r+'R',{partialPct:pct,partialR:r});
 tweak('disabled',{enabled:false});
}
for(const carryMode of ['expiry','conditional'])for(const carryR of carryMode==='expiry'?[0]:[0,.5,1,2])add('carry '+carryMode+' '+carryR,{...base,carryMode,carryR});
// Formation-only conditions use completed candles. Thresholds fixed before scoring.
for(const s of data.sessions){
 let th=0,tl=Infinity;for(let i=s.lockIndex-480;i<s.lockIndex-120;i++){th=Math.max(th,prices[i*4+1]);tl=Math.min(tl,prices[i*4+2]);}
 s.rangePct=(s.gapHigh-s.gapLow)/prices[(s.lockIndex-1)*4+3]*100;s.ratio=(s.gapHigh-s.gapLow)/(th-tl);s.tokyoInside=s.gapHigh<=th&&s.gapLow>=tl;
 const close=prices[(s.lockIndex-1)*4+3],prior=prices[(s.lockIndex-1440)*4+3];s.dayMove=(close-prior)/prior*100;
}
for(const min of [.1,.2,.3,.5])add('gap range >= '+min+'%',base,data.sessions.filter(s=>s.rangePct>=min));
for(const max of [.5,1,1.5,2])add('gap range <= '+max+'%',base,data.sessions.filter(s=>s.rangePct<=max));
for(const min of [.25,.5,.75])add('gap/Tokyo >= '+min,base,data.sessions.filter(s=>s.ratio>=min));
for(const inside of [true,false])add('gap inside Tokyo '+inside,base,data.sessions.filter(s=>s.tokyoInside===inside));
// Directional trend uses hourly closes ending before formation.
for(const hours of [24,60,200])for(const mode of ['follow','fade']){
 const up=[],down=[];
 for(const session of data.sessions){const i=session.lockIndex;if(i<hours*60)continue;let sum=0;for(let h=1;h<=hours;h++)sum+=prices[(i-h*60-1)*4+3];const above=prices[(i-1)*4+3]>=sum/hours;(above?up:down).push(session);}
 const longs=structuredClone(base),shorts=structuredClone(base);longs.zones.forEach(z=>z.enabled=z.dir===1);shorts.zones.forEach(z=>z.enabled=z.dir===-1);
 const a=evaluate('a',mode==='follow'?longs:shorts,up),b=evaluate('b',mode==='follow'?shorts:longs,down),ledger=[...a.ledger,...b.ledger].sort((a,b)=>a.exitIndex-b.exitIndex);
 trials.push({name:hours+'h average '+mode,preset:base,all:summarize(ledger),periods:[0,1,2].map(p=>summarize(ledger.filter(t=>t.period===p))),ledger});
}
for(const weekday of [1,2,3,4,5])add('skip weekday '+weekday,base,data.sessions.filter(s=>new Date(s.lock).getUTCDay()!==weekday));
const b1=structuredClone(base);b1.zones[1].beR=1;
add('B1 + gap >= 0.3%',b1,data.sessions.filter(s=>s.rangePct>=.3));
add('B1 + conditional carry 0',{...b1,carryMode:'conditional',carryR:0});
add('B1 + gap >= 0.3% + conditional carry 0',{...b1,carryMode:'conditional',carryR:0},data.sessions.filter(s=>s.rangePct>=.3));
const c8=structuredClone(b1);c8.zones[2].expiryMinutes=480;add('B1 + C expiry 480',c8);
// Select using earlier periods only. Require a positive improvement in BOTH.
const eligible=trials.filter(r=>r.periods[0].pnl>baseline.periods[0].pnl&&r.periods[1].pnl>baseline.periods[1].pnl&&r.periods[0].pf>=baseline.periods[0].pf&&r.periods[1].pf>=baseline.periods[1].pf);
eligible.sort((a,b)=>(b.periods[0].pnl+b.periods[1].pnl)-(a.periods[0].pnl+a.periods[1].pnl));
const combined=structuredClone(base),chosen=[];
for(let z=0;z<4;z++){const r=eligible.find(r=>r.name.startsWith(base.zones[z].name+' '));if(r){combined.zones[z]=r.preset.zones[z];chosen.push(r.name);}}
const combo=evaluate('Combined earlier-period selections '+chosen.join('; '),combined);
const buckets=[];for(const zone of 'ABCD')for(let hour=0;hour<24;hour+=4){const rows=baseline.ledger.filter(t=>t.zone===zone&&((new Date(START+t.entryIndex*60000).getUTCHours()+5.5)%24)>=hour&&((new Date(START+t.entryIndex*60000).getUTCHours()+5.5)%24)<hour+4);if(rows.length)buckets.push({zone,hour,...summarize(rows)});}
const compact=r=>{const {ledger,...rest}=r;return {...rest,exitCounts:Object.fromEntries(['TP','SL','BE','NEW ZONE','04:30 CLOSE'].map(reason=>[reason,ledger.filter(t=>t.reason===reason).length])),extraOneBasisPointPerSide:summarize(ledger.map(t=>({...t,pnl:t.pnl-.0001*(t.qty*t.entry+(t.qty-(t.partial?.qty??0))*t.exit+(t.partial?.qty??0)*(t.partial?.price??0))})))};};
const output={created:new Date().toISOString(),archiveStart:meta.start,archiveEnd:meta.end,trialsTested:trials.length,method:'One-minute independent screening. Fixed $100 risk. Selection uses first three years and next validation year; final year is retrospective and already viewed.',sessions:data.sessions.length,baseline:compact(baseline),trials:trials.map(compact),eligible:eligible.map(r=>r.name),combined:compact(combo),buckets};
fs.writeFileSync('reports/confluence-study.json',JSON.stringify(output,null,2));
console.log(JSON.stringify({sessions:data.sessions.length,baseline:compact(baseline),eligible:eligible.slice(0,15).map(compact),combined:compact(combo),topAll:trials.slice().sort((a,b)=>b.all.pnl-a.all.pnl).slice(0,8).map(compact)},null,2));
