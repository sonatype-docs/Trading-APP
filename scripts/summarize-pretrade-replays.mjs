import fs from 'node:fs';
import {accountTrades,decisiveOutcome} from '../dist/trade-accounting.mjs';
import {outcomes} from '../dist/research-stats.mjs';
const original=JSON.parse(fs.readFileSync('reports/native-bounded-four-zone-partial-pine-2021-11-18-2026-11-18.json')).result;
const closed=result=>accountTrades(result.trades).filter(t=>t.exit!==null);
const baseline=closed(original),key=t=>t.id+'|'+t.entry;
const period=t=>t.entry<Date.UTC(2024,10,18)?0:t.entry<Date.UTC(2025,10,18)?1:2;
const summaries=[];
for(const which of ['D','both','C15','both15']){
 const replay=JSON.parse(fs.readFileSync('reports/pretrade-wide-gap-'+which+'-replay.json')),after=closed(replay.result),beforeKeys=new Set(baseline.map(key)),afterKeys=new Set(after.map(key));
 const ledgerNet=replay.result.trades.filter(t=>t.exit!==null).reduce((sum,t)=>sum+t.pnl,0),openFees=replay.result.trades.filter(t=>t.exit===null).reduce((sum,t)=>sum+Math.abs(t.size*t.price)*.00001,0),reconciliationDifference=ledgerNet-openFees-replay.result.net;if(Math.abs(reconciliationDifference)>1e-6)throw Error('Candidate cash reconciliation failed');
 const removed=baseline.filter(t=>!afterKeys.has(key(t))),added=after.filter(t=>!beforeKeys.has(key(t)));
 const periods=[0,1,2].map(p=>({before:outcomes(baseline.filter(t=>period(t)===p)),after:outcomes(after.filter(t=>period(t)===p))}));
 const summary={which,reconciliationDifference,rule:'Skip '+(which.startsWith('both')?'C and D':which.startsWith('C')?'C':'D')+' when formation gap range / formation close > '+(replay.summary.threshold??1)+'%. Known at 12:30 IST.',before:outcomes(baseline),after:outcomes(after),actualBrokerNet:replay.result.net,removedOriginalPositions:removed.length,removedDecisiveLosses:removed.filter(t=>decisiveOutcome(t)==='loss').length,removedNegativePositions:removed.filter(t=>t.pnl<0).length,removedTPWins:removed.filter(t=>decisiveOutcome(t)==='win').length,removedProfitablePositions:removed.filter(t=>t.pnl>0).length,lossDollarsAvoided:-removed.filter(t=>t.pnl<0).reduce((s,t)=>s+t.pnl,0),profitableDollarsMissed:removed.filter(t=>t.pnl>0).reduce((s,t)=>s+t.pnl,0),newPositions:added.length,newPositionPnl:added.reduce((s,t)=>s+t.pnl,0),periods};summaries.push(summary);
 const columns=['Change','Order ID','Entry UTC','Exit UTC','Reported P&L','Outcome','Final leg outcome'];const records=[...removed.map(t=>['Removed original',t.id,new Date(t.entry).toISOString(),new Date(t.exit).toISOString(),t.pnl,t.exitComment,t.finalExitReason??'']),...added.map(t=>['New replacement',t.id,new Date(t.entry).toISOString(),new Date(t.exit).toISOString(),t.pnl,t.exitComment,t.finalExitReason??''])];const q=x=>'"'+String(x).replaceAll('"','""')+'"';fs.writeFileSync('reports/pretrade-'+which+'-trade-changes.csv',[columns,...records].map(row=>row.map(q).join(',')).join('\n'));
}
const monthFast=JSON.parse(fs.readFileSync('/tmp/pretrade-both-month-fast.json')),monthRegular=JSON.parse(fs.readFileSync('/tmp/pretrade-both-month-regular.json'));
if(monthFast.summary.ledgerHash!==monthRegular.summary.ledgerHash)throw Error('Research native/regular parity failed');
const fast15=JSON.parse(fs.readFileSync('/tmp/pretrade-both15-month-fast.json')),regular15=JSON.parse(fs.readFileSync('/tmp/pretrade-both15-month-regular.json'));if(fast15.summary.ledgerHash!==regular15.summary.ledgerHash)throw Error('1.5% parity failed');
const result={parity15:fast15.summary.ledgerHash,method:'Full five-year PineTS broker replay of research candidates. Actual replacement orders included. Research candidates are separate from the active preset. Combined predicates matched regular PineTS on June 2022; single-zone selectors use the same predicate with narrower scope. All periods have already been viewed, so this is retrospective research.',parity:{from:'2022-06-01',toExclusive:'2022-07-01',ledgerHash:monthFast.summary.ledgerHash,net:monthFast.summary.brokerNet},summaries};
fs.writeFileSync('reports/pretrade-replay-comparison.json',JSON.stringify(result,null,2));console.log(JSON.stringify(summaries,null,2));
