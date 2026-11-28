import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
const root=new URL('../',import.meta.url),read=p=>JSON.parse(readFileSync(new URL(p,root)));
const m=read('dist/history/intrabar/manifest.json'),coverage=read('dist/coverage.json');
const stamp=t=>({utc:new Date(t).toISOString(),ist:new Date(t+330*60000).toISOString().replace('Z','+05:30')});
const partial=new Set(coverage.early_closes.map(([t])=>t));
const invalid=m.chunks.flatMap(c=>c.invalidMinutes), presentInvalid=invalid.filter(t=>!partial.has(t)&&!coverage.gaps.some(([a,b])=>t>=a&&t<b));
const ranges=[];
for(const t of presentInvalid){
 if(ranges.at(-1)?.endExclusive===t)ranges.at(-1).endExclusive+=60000;
 else ranges.push({start:t,endExclusive:t+60000});
}
const report={source:'Binance Spot BTCUSDT 1s archives',start:stamp(m.start),endExclusive:stamp(m.end),method:m.validation,days:m.chunks.length,verifiedMinutes:m.chunks.reduce((n,c)=>n+c.verifiedMinutes,0),chartMinutes:coverage.rows,partialChartCandles:partial.size,runnableCompleteMinutes:coverage.rows-partial.size,invalidChartMinutes:presentInvalid.length,invalidChartRanges:ranges.map(r=>({start:stamp(r.start),endExclusive:stamp(r.endExclusive),minutes:(r.endExclusive-r.start)/60000})),missingChartMinutes:coverage.missing,chartGaps:coverage.gaps.map(([a,b,n])=>({start:stamp(a),endExclusive:stamp(b),minutes:n})),sourceEarlyCloses:coverage.early_closes.map(([a,b])=>({open:stamp(a),close:stamp(b)})),unavailable:m.unavailable.map(u=>({...u,start:stamp(u.start),end:stamp(u.end)})),fullRangeReady:!presentInvalid.length&&!m.unavailable.length};
mkdirSync(new URL('reports/',root),{recursive:true});
writeFileSync(new URL('reports/intrabar-validation.json',root),JSON.stringify(report,null,2));
console.log(JSON.stringify(report,null,2));
