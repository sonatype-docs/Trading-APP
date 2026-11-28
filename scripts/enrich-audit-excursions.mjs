// Add verified 10-second favorable/adverse excursion envelopes to an audit.
import {readFileSync,writeFileSync} from 'node:fs';
import {gunzipSync} from 'node:zlib';
import {createHash} from 'node:crypto';
const reportPath=process.argv[2];if(!reportPath)throw Error('Pass an audit report JSON path');
const report=JSON.parse(readFileSync(reportPath));
const trades=report.result?.trades??[];if(!trades.length)throw Error('Audit has no trades');
const manifest=JSON.parse(readFileSync('dist/history/intrabar/manifest.json'));
const state=trades.map(trade=>({trade,high:trade.price,low:trade.price,end:trade.exit??report.toExclusive}));
for(const chunk of manifest.chunks){
 const relevant=state.filter(s=>chunk.end>=s.trade.entry&&chunk.start<=s.end);if(!relevant.length)continue;
 const compressed=readFileSync('dist/history/intrabar/'+chunk.file);
 if(createHash('sha256').update(compressed).digest('hex')!==chunk.sha256)throw Error('Checksum mismatch: '+chunk.file);
 const bytes=gunzipSync(compressed),values=new Int32Array(bytes.buffer,bytes.byteOffset,bytes.byteLength/4);
 for(const s of relevant){
  const first=Math.max(0,Math.floor((s.trade.entry-chunk.start)/10000))*4,last=Math.min(values.length,Math.floor((s.end-chunk.start)/10000)*4+4);
  for(let at=first;at<last;at+=4){if(!values[at])continue;s.high=Math.max(s.high,values[at+1]/100);s.low=Math.min(s.low,values[at+2]/100);}
 }
}
for(const s of state){const quantity=Math.abs(s.trade.size),long=s.trade.size>=0;s.trade.mfe=Math.max(0,(long?s.high-s.trade.price:s.trade.price-s.low)*quantity);s.trade.mae=Math.max(0,(long?s.trade.price-s.low:s.high-s.trade.price)*quantity);s.trade.highWhileOpen=s.high;s.trade.lowWhileOpen=s.low;}
writeFileSync(reportPath,JSON.stringify(report));
console.log(JSON.stringify({file:reportPath,trades:trades.length,withExcursions:trades.filter(t=>Number.isFinite(t.mfe)&&Number.isFinite(t.mae)).length}));
