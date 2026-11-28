import assert from 'node:assert/strict';
import fs from 'node:fs';import {gunzipSync} from 'node:zlib';
import {appendBlock,START} from '../dist/simulator.mjs';
import {accountTrades,decisiveOutcome} from '../dist/trade-accounting.mjs';
import {outcomes} from '../dist/research-stats.mjs';
const report=JSON.parse(fs.readFileSync('reports/native-bounded-four-zone-partial-pine-2021-11-18-2026-11-18.json'));
const meta=JSON.parse(fs.readFileSync('dist/coverage.json')),prices=new Int32Array(meta.expected*4);let offset=0;
for(const [file,count]of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
for(const [i,...ohlc]of JSON.parse(fs.readFileSync('dist/history/tail.json')))prices.set(ohlc,i*4);
const partials=new Set(meta.early_closes.map(([t])=>(t-START)/60000));
const vb=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat')),volume=new Float64Array(vb.buffer.slice(vb.byteOffset,vb.byteOffset+vb.byteLength));
const close=i=>prices[i*4+3],valid=i=>i>=0&&close(i)>0&&!partials.has(i);
function range(a,b){let hi=-Infinity,lo=Infinity,tr=0;for(let i=a;i<b;i++){if(!valid(i)||!valid(i-1))return null;const h=prices[i*4+1],l=prices[i*4+2];hi=Math.max(hi,h);lo=Math.min(lo,l);tr+=Math.max(h-l,Math.abs(h-close(i-1)),Math.abs(l-close(i-1)));}return {hi,lo,atr:tr/(b-a)};}
export function features(trade){
 const entryIndex=Math.round((trade.entry-START)/60000),session=+trade.id.split('-')[1],lockIndex=(session+28800000-START)/60000,zone=trade.id.at(-1),dir=zone==='A'||zone==='B'?1:-1;
 const gap=range(lockIndex-120,lockIndex),tokyo=range(lockIndex-480,lockIndex-120),recent=range(entryIndex-15,entryIndex);
 if(!gap||!tokyo||!recent||!valid(entryIndex-1))return null;
 const p=close(entryIndex-1),gc=close(lockIndex-1),size=gap.hi-gap.lo,atr=recent.atr,at=entryIndex-1;
 const f={zone,entryAgeMinutes:entryIndex-lockIndex,gapRangePct:size/gc*100,gapCloseLocation:(gc-gap.lo)/size,gapTokyoRatio:size/(tokyo.hi-tokyo.lo),tokyoRangePct:(tokyo.hi-tokyo.lo)/gc*100,atrPct:atr/p*100,weekday:new Date(trade.entry).getUTCDay(),hourIST:(new Date(trade.entry+19800000).getUTCHours()),lastCloseLocation:(p-prices[at*4+2])/(prices[at*4+1]-prices[at*4+2]||1),lastBodyATR:(p-prices[at*4])*dir/(atr||1),lastRangeATR:(prices[at*4+1]-prices[at*4+2])/(atr||1)};
 for(const lookback of [5,15,60]){const r=range(entryIndex-lookback,entryIndex);f['momentum'+lookback+'ATR']=r?(p-close(entryIndex-lookback-1))*dir/(atr||1):null;}
 for(const hours of [24,200]){let sum=0,good=true;for(let h=0;h<hours;h++){const i=Math.floor(entryIndex/60)*60-h*60-1;if(!valid(i)){good=false;break;}sum+=close(i);}f['trend'+hours+'Pct']=good?(p-sum/hours)*dir/p*100:null;}
 let recentVolume=0;for(let i=entryIndex-5;i<entryIndex;i++)recentVolume+=volume[i]??0;
 let referenceVolume=0,referenceDays=0;
 for(let day=1;day<=20;day++){const start=entryIndex-5-day*1440;if(start<0||!range(start,start+5))continue;let sum=0;for(let i=start;i<start+5;i++)sum+=volume[i]??0;referenceVolume+=sum;referenceDays++;}
 f.relativeVolume5=referenceDays>=10&&referenceVolume>0?recentVolume/(referenceVolume/referenceDays):null;
 return f;
}
const rows=accountTrades(report.result.trades).filter(t=>t.exit!==null).map(t=>({...t,features:features(t),period:t.entry<Date.UTC(2024,10,18)?0:t.entry<Date.UTC(2025,10,18)?1:2}));
let futureMutationChecks=0;
 for(let k=0;k<10;k++){const t=rows[Math.floor((rows.length-1)*k/9)],i=(t.entry-START)/60000,future=prices.slice(i*4),futureVolume=volume.slice(i);prices.fill(12345,i*4);volume.fill(98765,i);assert.deepEqual(features(t),t.features);prices.set(future,i*4);volume.set(futureVolume,i);futureMutationChecks++;}
 const baseline=outcomes(rows),trials=[];
const specs={relativeVolume5:[.25,.5,1,2,3,5],entryAgeMinutes:[30,60,120,240,480,720],gapRangePct:[.2,.3,.5,.75,1,1.5,2],gapCloseLocation:[.1,.25,.5,.75,.9],gapTokyoRatio:[.25,.5,.75,1,1.5],tokyoRangePct:[.5,1,2,3],atrPct:[.03,.05,.1,.2],lastCloseLocation:[.1,.25,.5,.75,.9],lastBodyATR:[-1,-.5,0,.5,1],lastRangeATR:[1,2,3,4],momentum5ATR:[-3,-1,0,1,3],momentum15ATR:[-5,-2,0,2,5],momentum60ATR:[-10,-5,0,5,10],trend24Pct:[-2,-1,0,1,2],trend200Pct:[-5,-2,0,2,5]};
const skip=(row,rule)=>{if(!row.features||rule.zone==='Shorts'&&!['C','D'].includes(row.features.zone)||!['All','Shorts'].includes(rule.zone)&&row.features.zone!==rule.zone)return false;const test=(feature,op,threshold)=>{const v=row.features[feature];return Number.isFinite(v)&&(op==='<'?v<threshold:v>threshold);};return test(rule.feature,rule.op,rule.threshold)&&(!rule.andFeature||test(rule.andFeature,rule.andOp,rule.andThreshold));};
function score(rule){const removed=rows.filter(t=>skip(t,rule)),kept=rows.filter(t=>!skip(t,rule));if(removed.length<15)return;
 const assess=(subset)=>{const cut=subset.filter(t=>skip(t,rule)),remain=subset.filter(t=>!skip(t,rule)),wins=cut.filter(t=>decisiveOutcome(t)==='win'),losses=cut.filter(t=>decisiveOutcome(t)==='loss');return {removed:cut.length,profitableSkipped:cut.filter(t=>t.pnl>0).length,positiveUSDMissed:cut.filter(t=>t.pnl>0).reduce((s,t)=>s+t.pnl,0),winsSkipped:wins.length,lossesAvoided:losses.length,lossUSDAvoided:-losses.reduce((s,t)=>s+t.pnl,0),winnerUSDMissed:wins.reduce((s,t)=>s+t.pnl,0),netBenefit:-cut.reduce((s,t)=>s+t.pnl,0),after:outcomes(remain)};};
 const all=assess(rows),periods=[0,1,2].map(p=>assess(rows.filter(t=>t.period===p)));
 const train=periods[0],validation=periods[1];
 const qualifies=train.lossesAvoided>=15&&train.netBenefit>0&&validation.lossesAvoided>=5&&validation.netBenefit>0&&train.profitableSkipped<=Math.max(1,train.lossesAvoided*.15)&&validation.profitableSkipped<=Math.max(1,validation.lossesAvoided*.15);
 trials.push({rule,...all,periods,qualifies});
}
for(const zone of ['All','A','B','C','D'])for(const [feature,thresholds]of Object.entries(specs))for(const threshold of thresholds)for(const op of ['<','>'])score({zone,feature,op,threshold});
for(const zone of ['C','D','Shorts'])for(const [andFeature,andOp,andThreshold]of [['trend24Pct','<',0],['trend24Pct','<',-1],['momentum15ATR','<',-2],['momentum15ATR','<',-5],['relativeVolume5','>',2],['relativeVolume5','<',.5],['lastRangeATR','>',2],['lastBodyATR','<',-1],['entryAgeMinutes','>',240],['gapCloseLocation','>',.75],['gapCloseLocation','<',.25]])score({zone,feature:'gapRangePct',op:'>',threshold:1,andFeature,andOp,andThreshold});
const candidates=trials.filter(t=>t.qualifies).sort((a,b)=>b.periods[1].netBenefit-a.periods[1].netBenefit||b.periods[0].netBenefit-a.periods[0].netBenefit);
const zeroWin=trials.filter(t=>t.profitableSkipped===0&&t.lossesAvoided>=10).sort((a,b)=>b.lossesAvoided-a.lossesAvoided);
const csv=(path,headers,values)=>{const q=v=>'"'+String(v??'').replaceAll('"','""')+'"';fs.writeFileSync(path,[headers,...values].map(row=>row.map(q).join(',')).join('\n'));};
const featureNames=Object.keys(rows.find(t=>t.features).features);
const exportRows=items=>items.map(t=>[t.id,new Date(t.entry).toISOString(),new Date(t.entry+19800000).toISOString().replace('Z',' IST'),new Date(t.exit).toISOString(),t.pnl,t.brokerPnl,t.exitComment,t.finalExitReason??'',t.price,t.exitPrice,t.size,t.pnl>=0?(t.exitComment==='BE'?'BE':'Non-losing position'):t.legs?.some(leg=>leg.exitComment==='PARTIAL')?'Partial TP followed by losing remainder':t.exitComment==='SL'?'Full SL':'Negative time exit',!!t.features&&['C','D'].includes(t.features.zone)&&t.features.gapRangePct>1,t.features?new Date(t.entry-60000).toISOString():'',...featureNames.map(k=>t.features?.[k])]);
const headers=['Order ID','Entry UTC','Entry IST','Exit UTC','Reported P&L','Broker P&L','Outcome','Final leg outcome','Entry price','Final exit price','Original signed BTC quantity','Loss or position category','Wide-gap C/D rule would skip','Last permitted feature candle UTC',...featureNames];
csv('reports/selected-all-losses-pretrade.csv',headers,exportRows(rows.filter(t=>t.pnl<0)));
csv('reports/selected-all-trades-pretrade.csv',headers,exportRows(rows));
csv('reports/pretrade-filter-comparison.csv',['Zone','Skip feature','Operator','Threshold','Losses avoided','TP wins skipped','All profitable positions skipped','Profits missed USDT','Net benefit USDT','After P&L','After WR','After DD','After PF','Train benefit','Validation benefit','Final year benefit','Qualifies before final-year review','Complete rule JSON'],trials.map(t=>[t.rule.zone,t.rule.feature,t.rule.op,t.rule.threshold,t.lossesAvoided,t.winsSkipped,t.profitableSkipped,t.positiveUSDMissed,t.netBenefit,t.after.pnl,t.after.winRate,t.after.dd,t.after.pf,...t.periods.map(p=>p.netBenefit),t.qualifies,JSON.stringify(t.rule)]));
const result={futureMutationChecks,method:'Retrospective removal diagnostic on actual PineTS position ledger. Predictors end strictly before entry candle. Thresholds fixed grids; candidate ranking uses first three years plus validation year. Final year already viewed, diagnostic only. Removal estimates do not include replacement orders or changed later fills. No rules deployed.',featureTiming:'Formation fields use data ending at 12:30 IST. Entry features use candles strictly before entry minute. Same-minute high/low and final fill price are excluded.',baseline,totalLosingPositions:rows.filter(t=>t.pnl<0).length,decisiveLosses:rows.filter(t=>decisiveOutcome(t)==='loss').length,missingFeatures:rows.filter(t=>!t.features).length,trialCount:trials.length,candidates,zeroWin,trials};
fs.writeFileSync('reports/pretrade-loss-study.json',JSON.stringify(result,null,2));console.log(JSON.stringify({baseline,losses:result.totalLosingPositions,missingFeatures:result.missingFeatures,trials:trials.length,candidates:candidates.slice(0,15),zeroWin:zeroWin.slice(0,10)},null,2));
