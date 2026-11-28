import fs from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {appendBlock,START} from '../dist/simulator.mjs';
import {buildOptimizationData,evaluatePreset,geometrySpace,CURRENT_PRESET,presetKey,tradeMetrics} from '../dist/four-zone-engine.mjs';

const root=new URL('../',import.meta.url),read=path=>fs.readFileSync(new URL(path,root)),json=path=>JSON.parse(read(path));
const manifest=json('dist/history/manifest.json'),coverage=json('dist/coverage.json'),prices=new Int32Array(coverage.expected*4);let offset=0;
for(const [file,count] of manifest){const bytes=gunzipSync(read('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
for(const row of json('dist/history/tail.json'))prices.set(row.slice(1),row[0]*4);
const data=buildOptimizationData(prices,coverage.early_closes.map(([time])=>time));
console.log('Prepared',data.sessions.length,'complete weekday sessions');

const baseline=evaluatePreset(data,CURRENT_PRESET,{ledger:true});
console.log('Reference simulator',JSON.stringify({trades:baseline.trades,net:baseline.endingEquity-100000,metrics:baseline.metrics}));
if(process.env.OPT_BASELINE_ONLY==='1')process.exit(0);

const cloneZone=zone=>({...zone}),singlePreset=(zone,buffer=20,breakEvenR=null)=>({buffer,breakEvenR,riskAmount:100,zones:[cloneZone(zone)]});
const compact=result=>({preset:result.preset,score:result.score,metrics:result.metrics});
const geometryLeaders=[];
for(let zone=0;zone<4;zone++){
 const rows=[];for(const geometry of geometrySpace(zone))rows.push(evaluatePreset(data,singlePreset(geometry),{throughHoldout:false}));
 rows.sort((a,b)=>b.score-a.score);geometryLeaders[zone]=rows.slice(0,12).map(row=>cloneZone(row.preset.zones[0]));
 console.log('Geometry','ABCD'[zone],'complete; leader',presetKey(rows[0].preset),rows[0].score.toFixed(4));
}

const buffers=[0,10,20,30,40],breakEvens=[null,1,1.5,2,2.5],shortlists=new Map();
for(const buffer of buffers)for(const breakEvenR of breakEvens){
 const zones=[];for(let zone=0;zone<4;zone++){
  const rows=geometryLeaders[zone].map(geometry=>evaluatePreset(data,singlePreset(geometry,buffer,breakEvenR),{throughHoldout:false})).sort((a,b)=>b.score-a.score);
  zones[zone]=rows.slice(0,3).map(row=>cloneZone(row.preset.zones[0]));
 }
 shortlists.set(buffer+'|'+(breakEvenR??'off'),zones);
}
console.log('Global buffer / breakeven screening complete');

const matrix=[],seen=new Set();
for(const buffer of buffers)for(const breakEvenR of breakEvens){
 const lists=shortlists.get(buffer+'|'+(breakEvenR??'off'));
 for(const a of lists[0])for(const b of lists[1])for(const c of lists[2])for(const d of lists[3]){
  const preset={buffer,breakEvenR,riskAmount:100,zones:[a,b,c,d].map(cloneZone)};let key;
  if(seen.has(key=presetKey(preset)))continue;seen.add(key);
  matrix.push(compact(evaluatePreset(data,preset,{throughHoldout:false})));
 }
}
matrix.sort((a,b)=>b.score-a.score);matrix.forEach((row,index)=>row.rank=index+1);
console.log('Joint matrix complete:',matrix.length,'presets');

const recommendationCandidates=[],recommendationLabels=new Map();
const add=(row,label)=>{
 if(!row)return;
 const key=presetKey(row.preset);if(!recommendationLabels.has(key))recommendationLabels.set(key,new Set());
 recommendationLabels.get(key).add(label);
 if(!recommendationCandidates.includes(row))recommendationCandidates.push(row);
};
const robust=matrix.filter(row=>row.metrics[0].profitFactor>1&&row.metrics[1].profitFactor>1&&row.metrics[0].pnl>0&&row.metrics[1].pnl>0&&row.metrics[0].r2>0&&row.metrics[1].r2>0);
add(matrix[0],'Balanced leader');
add(robust.slice().sort((a,b)=>b.metrics[1].profitFactor-a.metrics[1].profitFactor)[0],'Highest validation PF');
add(robust.slice().sort((a,b)=>b.metrics[1].r2-a.metrics[1].r2)[0],'Smoothest validation curve');
add(robust.slice().sort((a,b)=>a.metrics[1].dd-b.metrics[1].dd)[0],'Lowest validation drawdown');
add(robust.slice().sort((a,b)=>b.metrics[1].pnl-a.metrics[1].pnl)[0],'Highest validation P&L');
const promotedKey='0|1.5|0.3|0|1.9|-2.2|-2.5|-0.5|2.1|2.6|-0.5|2.8|3.4|0.3';
add(matrix.find(row=>presetKey(row.preset)===promotedKey),'Main Pine · prior P05 geometry · fixed $100 risk');
for(const row of matrix.slice(0,20))add(row,'Robust rank '+row.rank);

const fullByKey=new Map();
for(const row of matrix.slice(0,50)){
 const full=evaluatePreset(data,row.preset,{ledger:true});
 fullByKey.set(presetKey(row.preset),full);row.metrics=full.metrics;
}
const recommended=recommendationCandidates.map((row,index)=>{
 const full=fullByKey.get(presetKey(row.preset))??evaluatePreset(data,row.preset,{ledger:true});
 const zoneMetrics='ABCD'.split('').map(name=>tradeMetrics(full.ledger.filter(trade=>trade.zone===name)));
 let equity=100000;const curve=full.ledger.map(trade=>[START+trade.exitIndex*60000,equity+=trade.pnl]);
 return {id:'P'+String(index+1).padStart(2,'0'),labels:[...recommendationLabels.get(presetKey(row.preset))],selectionRank:row.rank,score:row.score,preset:row.preset,metrics:full.metrics,zoneMetrics,curve};
});

let baselineEquity=100000;const baselineCurve=baseline.ledger.map(trade=>[START+trade.exitIndex*60000,baselineEquity+=trade.pnl]);
const output={generatedAt:new Date().toISOString(),method:{chartInterval:'1m',training:'2021-11-18 through 2024-11-17',validation:'2024-11-18 through 2025-11-17',holdout:'2025-11-18 through 2026-11-17',rankedWithoutHoldout:true,geometryCandidatesPerZone:geometrySpace(0).length,buffers,breakEvens:breakEvens.map(v=>v??'Off'),jointPresets:matrix.length,commissionPercent:.001,slippageTicks:10,riskAmount:100,warning:'Independent one-minute optimizer. Final presets require PineTS confirmation before live use.'},
 baseline:{preset:CURRENT_PRESET,metrics:baseline.metrics,endingEquity:baseline.endingEquity,curve:baselineCurve},recommended,matrix:matrix.map(({rank,score,preset,metrics})=>({rank,score,preset,metrics}))};
fs.writeFileSync(new URL('dist/four-zone-matrix.json',root),JSON.stringify(output));

const metricColumns=['trades','winRate','pnl','dd','profitFactor','avg','maxLossStreak','r2','profitableYears'];
const headers=['rank','score','buffer_points','breakeven_r',...CURRENT_PRESET.zones.flatMap(zone=>[zone.name+'_entry',zone.name+'_stop',zone.name+'_target']),...['train','validation','holdout'].flatMap(period=>metricColumns.map(metric=>period+'_'+metric))];
const csv=[headers.join(',')];
for(const row of matrix){const values=[row.rank,row.score,row.preset.buffer,row.preset.breakEvenR??'Off',...row.preset.zones.flatMap(zone=>[zone.entry,zone.stop,zone.target]),...row.metrics.flatMap(metric=>metricColumns.map(key=>metric?.[key]??''))];csv.push(values.join(','));}
fs.writeFileSync(new URL('dist/four-zone-matrix.csv',root),csv.join('\n'));
console.log('Wrote dist/four-zone-matrix.json and .csv; top selection score',matrix[0].score.toFixed(4));
