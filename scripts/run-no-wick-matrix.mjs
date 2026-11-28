import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {gunzipSync} from 'node:zlib';
import {runInThisContext} from 'node:vm';
import {createHash} from 'node:crypto';
import {appendBlock,START} from '../dist/simulator.mjs';
import {chartBars} from '../dist/chart-feed.mjs';
import {validateSearch,candidates,presetPine,evaluateResult,compareMetrics,stability,theoreticalCombinations,MATRIX_VERSION} from '../dist/no-wick-matrix-core.mjs';
import {NoWickWorkerPool} from './no-wick-worker-pool.mjs';
const root=fileURLToPath(new URL('../',import.meta.url));process.chdir(root);
const dir=path.join(root,'dist/no-wick-matrix-data');fs.mkdirSync(dir,{recursive:true});
const atomic=(file,data)=>{fs.writeFileSync(file+'.tmp',JSON.stringify(data));fs.renameSync(file+'.tmp',file);};
const config=validateSearch(process.argv[2]?JSON.parse(fs.readFileSync(process.argv[2])):{});
const id=new Date().toISOString().replaceAll(/[:.]/g,'-'),output=path.join(dir,id);fs.mkdirSync(output,{recursive:true});
const source=fs.readFileSync('strategies/No-Wick-Retest-Backtest.pine','utf8');
const state={version:MATRIX_VERSION,id,started:new Date().toISOString(),status:'running',phase:'loading',config,completed:0,total:0,rows:[],frozen:[],notes:[
 'Seeded staged sample, not exhaustive. Screening and selection use training/validation only; holdout is frozen before it is read.',
 'Fixed cash risk; single position; IST entry schedule and filled-entry cap are part of the broker replay, never post-filtered.',
 'BE reporting = $0 and excluded from TP/SL win rate. Broker cash P&L, including costs, remains separate for account limits.',
 'Account daily loss resets at midnight IST using prior completed-bar equity. Overall limit is static $3,000 below initial balance, not trailing. Broker drawdown is also limited to $3,000.',
 'Risk stress uses entire entry/exit candle extremes conservatively. No tick-path verification or funded-account guarantee. Gaps/partial candles are excluded explicitly.',
 'Zero costs are an explicit uncosted assumption until actual commission/slippage are supplied. No FundingPips spread is inferred from Binance candles.',
 'Trades may continue outside entry hours until SL/TP/BE; no new entries outside the chosen session. Artificial period-end closes are reported separately from decisive TP/SL outcomes.'
 ]};
function save(){state.updated=new Date().toISOString();atomic(path.join(output,'report.json'),state);atomic(path.join(dir,'latest.json'),state);atomic(path.join(dir,'status.json'),{id,status:state.status,phase:state.phase,completed:state.completed,total:state.total,current:state.current,progress:state.progress,started:state.started,updated:state.updated,error:state.error});}
function archive(){const dump={...state,archivedAt:new Date().toISOString(),archiveFormat:1};atomic(path.join(output,'dump.json'),dump);let index=[];try{index=JSON.parse(fs.readFileSync(path.join(dir,'campaign-index.json')));}catch{}index=[...index.filter(x=>x.id!==state.id),{id:state.id,status:state.status,started:state.started,updated:state.updated,sampled:state.sampled,completed:state.completed,total:state.total,config:state.config,archivedAt:dump.archivedAt}].sort((a,b)=>String(b.updated).localeCompare(String(a.updated)));atomic(path.join(dir,'campaign-index.json'),index);}
let cancelled=false;process.on('SIGTERM',()=>{cancelled=true;state.status='cancelled';state.phase='cancelled';save();archive();process.exit(0);});
function phase(text){state.phase=text;state.progress=null;save();console.log(text);}
try{
 const meta=JSON.parse(fs.readFileSync('dist/coverage.json')),tail=JSON.parse(fs.readFileSync('dist/history/tail.json'));
 const prices=new Int32Array(meta.expected*4),volume=new Float64Array(meta.expected);let offset=0;
 for(const [file,count] of JSON.parse(fs.readFileSync('dist/history/manifest.json'))){const bytes=gunzipSync(fs.readFileSync('dist/history/'+file));appendBlock(prices,offset,bytes.buffer.slice(bytes.byteOffset,bytes.byteOffset+bytes.byteLength));offset+=count*4;}
 for(const [i,...ohlc] of tail)prices.set(ohlc,i*4);
 const vb=gunzipSync(fs.readFileSync('dist/history/volume-sats.dat'));volume.set(new Float64Array(vb.buffer.slice(vb.byteOffset,vb.byteOffset+vb.byteLength)));
 const partial=new Set(meta.early_closes.map(([time])=>(time-START)/60000)),through=Math.floor((meta.end+19800000)/86400000)*86400000-19800000;
 const yearBefore=(t,n)=>{const date=new Date(t+19800000);date.setUTCFullYear(date.getUTCFullYear()-n);return date.getTime()-19800000;};
 const periods={screen:{from:START,through:yearBefore(through,4)},train:{from:START,through:yearBefore(through,2)},validation:{from:yearBefore(through,2),through:yearBefore(through,1)},holdout:{from:yearBefore(through,1),through},full:{from:START,through}};
 state.periods=periods;state.source={symbol:'BTCUSDT',source:'Binance Spot audited packaged minute archive',start:START,end:meta.end,through,missingMinutes:meta.missing,partialMinutes:partial.size,
  manifestHash:createHash('sha256').update(fs.readFileSync('dist/history/manifest.json')).digest('hex'),sourceHash:createHash('sha256').update(source).digest('hex'),execution:'Pinned No-Wick native evaluator + existing PineTS broker; chart OHLC fills; real minute EMA series; no 10-second replay'};
 let reply,lastSave=0;Object.assign(globalThis,{self:{},postMessage:message=>{if(message.type==='progress'){if(Date.now()-lastSave>1500){state.progress={phase:message.phase,processed:message.processed,total:message.total};save();lastSave=Date.now();}}else reply=message;}});
 for(const file of ['vendor/pinets/pinets.min.browser.js','magnifier.js','pine-art.js','pine-performance.js','four-zone-native.js','no-wick-retest-native.js','no-wick-native.js','pine-execute.js'])runInThisContext(fs.readFileSync('dist/'+file,'utf8'));
 const pool=candidates(config);state.total=pool.length*3+Math.min(config.holdoutCount,pool.length)*2;state.sampled=pool.length;state.theoreticalCombinations=theoreticalCombinations(config);state.executionPlan='Every generated candidate is replayed through screening, training and validation. Holdout and full replay remain frozen finalist stages.';save();
 let preparedKey='',cachedBars=null;
 async function runInProcess(p,name){
  if(cancelled)throw Error('Cancelled');const period=periods[name],key=name+'-'+p.step;
  state.current={preset:p.id,timeframe:p.step,period:name,from:period.from,through:period.through};state.progress=null;save();
  let data;const start=Math.max(0,Math.floor((period.from-START)/60000)-Math.max(2000,...config.direction.map(v=>v*10))*p.step),end=Math.ceil((period.through-START)/60000);
  if(key!==preparedKey){
   const bars=chartBars(prices,volume,p.step,start,end,partial),base=chartBars(prices,volume,1,bars.start,bars.end,partial);
   for(const item of [bars,base])for(let i=0;i<item.partial.length;i++)if(item.partial[i])item.observed[i]=0;
   data={values:bars.values,observed:bars.observed,baseValues:base.values,baseObserved:base.observed,baseStartMs:START+base.start*60000};cachedBars=bars;preparedKey=key;
  }
  const code=presetPine(source,p,config,period.from,period.through),started=performance.now();
  await self.onmessage({data:{...data,code,datasetKey:key,step:p.step,startMs:START+cachedBars.start*60000,nativeNoWickStrategy:true}});
  if(reply?.type!=='result')throw Error(reply?.message??'Missing engine result');if(!reply.execution.nativeNoWickStrategy)throw Error('Pinned evaluator did not engage; campaign stopped');
  const metrics=evaluateResult(reply,p,config,period.from,period.through,cachedBars,START+cachedBars.start*60000);metrics.elapsedMs=performance.now()-started;
  const ledger={preset:p,period:name,sourceHash:state.source.sourceHash,result:{...reply,plots:[]},metrics};
  atomic(path.join(output,p.id+'-'+name+'.json'),ledger);
  const compact={...metrics};delete compact.curve;delete compact.hours;delete compact.months;
  state.completed++;console.log(p.id,name,p.step+'m',metrics.trades+' trades',Math.round(metrics.net)+' net',metrics.positiveMonths+'/'+metrics.completeMonths+' positive',metrics.feasible?'PASS':metrics.reasons.join(', '));save();return compact;
 }
 const workerCount=Math.max(2,Math.min(5,Number(process.env.NW_WORKERS||3)));state.workerCount=workerCount;state.executionPlan+=` Worker pool: ${workerCount} isolated PineTS processes.`;const poolRunner=new NoWickWorkerPool(config,workerCount);
 async function run(p,name){if(cancelled)throw Error('Cancelled');const period=periods[name],started=performance.now();state.current={preset:p.id,timeframe:p.step,period:name,from:period.from,through:period.through};state.progress=null;save();const ledger=await poolRunner.run(p,name);ledger.metrics.elapsedMs=performance.now()-started;atomic(path.join(output,p.id+'-'+name+'.json'),ledger);const compact={...ledger.metrics};delete compact.curve;delete compact.hours;delete compact.months;state.completed++;console.log(p.id,name,p.step+'m',ledger.metrics.trades+' trades',Math.round(ledger.metrics.net)+' net',ledger.metrics.positiveMonths+'/'+ledger.metrics.completeMonths+' positive',ledger.metrics.feasible?'PASS':ledger.metrics.reasons.join(', '));save();return compact;}
 async function runStage(rows,name,assign){let cursor=0;const lane=async()=>{while(true){if(cancelled)throw Error('Cancelled');const row=rows[cursor++];if(!row)return;assign(row,await run(row.preset,name));save();}};await Promise.all(Array.from({length:workerCount},lane));}
 phase('screening · first training year');
 // Group by timeframe to reuse decoded candle data and minute trend caches.
 for(const p of pool.slice().sort((a,b)=>a.step-b.step))state.rows.push({preset:p});
 await runStage(state.rows,'screen',(row,result)=>{row.screen=result;});
 const shortlist=state.rows.slice().sort((a,b)=>compareMetrics(a.screen,b.screen));
 state.shortlist=shortlist.slice(0,config.finalists).map(r=>r.preset.id);phase('training · every generated candidate');
 await runStage(shortlist.slice().sort((a,b)=>a.preset.step-b.preset.step),'train',(row,result)=>{row.train=result;});
 phase('validation · every generated candidate');
 await runStage(shortlist.slice().sort((a,b)=>a.preset.step-b.preset.step),'validation',(row,result)=>{row.validation=result;row.selection={...row.validation,feasible:row.train.feasible&&row.validation.feasible,score:row.train.score*.35+row.validation.score*.65,positiveFraction:Math.min(row.train.positiveFraction,row.validation.positiveFraction)};});
 const frozen=shortlist.slice().sort((a,b)=>compareMetrics(a.selection,b.selection)).slice(0,config.holdoutCount);
 state.frozen=frozen.map(r=>r.preset.id);state.frozenAt=new Date().toISOString();state.stability=stability(state.rows);save();
 phase('untouched holdout · frozen finalists');
 await runStage(frozen,'holdout',(row,result)=>{row.holdout=result;});
 phase('five-year replay · frozen finalists');
 await runStage(frozen,'full',(row,result)=>{row.full=result;const liveCode=presetPine(source,row.preset,config).replace('input.bool(false, "Show enabled EMA lines"','input.bool(true, "Show enabled EMA lines"').replace('input.bool(false, "Show pending no-wick levels"','input.bool(true, "Show pending no-wick levels"');fs.writeFileSync(path.join(output,row.preset.id+'.pine'),liveCode);row.pine=id+'/'+row.preset.id+'.pine';row.detail=id+'/'+row.preset.id+'-full.json';});
 await poolRunner.close();
 state.status='complete';state.phase='complete';state.finished=new Date().toISOString();state.recommended=frozen.filter(r=>r.selection.feasible&&r.holdout.feasible&&r.full.feasible).map(r=>r.preset.id);state.total=state.completed;save();archive();
 console.log('Complete:',state.completed,'replays; qualifying frozen presets:',state.recommended.join(', ')||'none');
}catch(error){state.status='failed';state.error=error.stack??String(error);state.phase='failed';save();archive();console.error(error);process.exitCode=1;}
