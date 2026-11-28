import fs from 'node:fs';
import path from 'node:path';
import {journalModel} from '../dist/journal-model.mjs';

const root=path.resolve(new URL('..',import.meta.url).pathname),dir=path.join(root,'dist/no-wick-matrix-data');
const report=JSON.parse(fs.readFileSync(path.join(dir,'latest.json'),'utf8'));
const eligible=report.rows.filter(row=>row.full?.feasible&&row.detail).sort((a,b)=>(b.full.edge?.score??0)-(a.full.edge?.score??0));
const runDir=path.join(dir,report.id);
const ledgers=new Map(eligible.map(row=>[row.preset.id,JSON.parse(fs.readFileSync(path.join(runDir,path.basename(row.detail))))]));
const dayKey=t=>new Date(t+19800000).toISOString().slice(0,10);
function metrics(trades){
 const decisive=trades.filter(t=>t.exitComment==='TP'||t.exitComment==='SL'),wins=decisive.filter(t=>t.pnl>0),losses=decisive.filter(t=>t.pnl<0),be=trades.filter(t=>t.exitComment==='BE');
 const net=trades.reduce((s,t)=>s+(t.pnl||0),0),grossWin=wins.reduce((s,t)=>s+t.pnl,0),grossLoss=-losses.reduce((s,t)=>s+t.pnl,0),days=new Set(trades.map(t=>dayKey(t.entry))),months=new Map();
 for(const t of trades){const m=dayKey(t.exit).slice(0,7);months.set(m,(months.get(m)||0)+(t.pnl||0));}
 let equity=0,peak=0,dd=0,lossStreak=0,maxLossStreak=0,winStreak=0,maxWinStreak=0;const curve=[{time:trades[0]?.entry??0,pnl:0,drawdown:0}];for(const t of [...trades].sort((a,b)=>a.exit-b.exit)){equity+=t.pnl||0;peak=Math.max(peak,equity);dd=Math.max(dd,peak-equity);if(t.exitComment==='SL'){lossStreak++;winStreak=0;maxLossStreak=Math.max(maxLossStreak,lossStreak);}else if(t.exitComment==='TP'){winStreak++;lossStreak=0;maxWinStreak=Math.max(maxWinStreak,winStreak);}curve.push({time:t.exit,pnl:equity,drawdown:peak-equity});}
 const monthValues=[...months.entries()].sort(([a],[b])=>a.localeCompare(b)),completeValues=monthValues.length>2?monthValues.slice(1,-1).map(([,v])=>v):monthValues.map(([,v])=>v),positiveMonths=completeValues.filter(v=>v>0).length,completeMonths=completeValues.length;
 return {trades:trades.length,net,winRate:decisive.length?wins.length/decisive.length*100:0,profitFactor:grossLoss?grossWin/grossLoss:grossWin?Infinity:0,wins:wins.length,losses:losses.length,be:be.length,brokerDrawdown:dd,losingStreak:maxLossStreak,winningStreak:maxWinStreak,positiveMonths,completeMonths,positiveFraction:completeMonths?positiveMonths/completeMonths:0,activeDays:days.size,averagePerActiveDay:days.size?trades.length/days.size:0,curve};
}
function comboKey(ids){return ids.join('+');}
function combine(ids,mode='single',dailyCap=5){const source=ids.flatMap(id=>{const row=eligible.find(r=>r.preset.id===id),ledger=ledgers.get(id);return ledger.result.trades.map(t=>({...t,source:id,preset:row.preset}));}).sort((a,b)=>a.entry-b.entry||a.source.localeCompare(b.source));if(mode==='independent')return source;const picked=[],activeUntil=new Map(),dayCounts=new Map();for(const t of source){const d=dayKey(t.entry),n=dayCounts.get(d)||0;if(n>=dailyCap)continue;const overlap=picked.some(p=>t.entry<p.exit&&t.exit>p.entry);if(overlap)continue;picked.push(t);dayCounts.set(d,n+1);}return picked;}
const combinations=[];for(let mask=1;mask<(1<<eligible.length);mask++){const ids=eligible.filter((_,i)=>mask&(1<<i)).map(r=>r.preset.id);for(const mode of ['single','independent']){const trades=combine(ids,mode,Math.min(5,Math.max(...ids.map(id=>eligible.find(r=>r.preset.id===id).preset.cap))));const result=metrics(trades);result.edge=journalModel({trades},{timezone:'Asia/Kolkata',initial:report.config.capital}).edge;combinations.push({id:comboKey(ids)+' · '+mode,presets:ids,mode,metrics:result,trades});}}
const rank=(a,b)=>((b.metrics.positiveFraction-a.metrics.positiveFraction)*100+(b.metrics.profitFactor-a.metrics.profitFactor)*8+(b.metrics.winRate-a.metrics.winRate)*.05-(b.metrics.brokerDrawdown-a.metrics.brokerDrawdown)*.002-(b.metrics.losingStreak-a.metrics.losingStreak)*.3);
combinations.sort(rank);const qualifying=combinations.filter(x=>x.metrics.brokerDrawdown<=report.config.totalLoss&&x.metrics.averagePerActiveDay<=5);const top=(qualifying.length?qualifying:combinations).slice(0,20),best=top[0];
const out={archiveFormat:1,sourceReport:report.id,createdAt:new Date().toISOString(),eligible:eligible.map(r=>({id:r.preset.id,preset:r.preset,full:r.full})),combinations:top.map(x=>({...x,trades:x.trades})),best:{...best,trades:best.trades}};
fs.writeFileSync(path.join(runDir,'ensemble.json'),JSON.stringify(out));fs.writeFileSync(path.join(dir,'latest-ensemble.json'),JSON.stringify(out));
console.log(JSON.stringify({sourceReport:report.id,eligible:eligible.map(r=>r.preset.id),combinations:combinations.length,best:best.id,metrics:{...best.metrics,curve:`${best.metrics.curve.length} equity points`}}));
