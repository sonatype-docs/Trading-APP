import {performance} from 'node:perf_hooks';
import {DEFAULT_SEARCH,validateSearch,candidates} from '../dist/no-wick-matrix-core.mjs';
import {NoWickWorkerPool} from './no-wick-worker-pool.mjs';

const config=validateSearch({...DEFAULT_SEARCH,budget:5,finalists:1,holdoutCount:1,timeframes:[30],modes:['Tap level'],caps:[3],rr:[2],stops:[1],atr:[14],be:[1.5],windows:[8],filters:['none'],direction:[200],emaPairs:[[20,50]],levels:[3],wickTicks:[1],days:['23456'],levelsInSession:[true],priceSide:[false]});
const presets=candidates(config).slice(0,5);
for(const count of [2,3,5]){
 const pool=new NoWickWorkerPool(config,count), started=performance.now();
 try{
  const results=await Promise.all(presets.slice(0,count).map(p=>pool.run(p,'screen')));
  const elapsed=performance.now()-started;
  console.log(JSON.stringify({workers:count,jobs:results.length,elapsedMs:Math.round(elapsed),jobsPerSecond:Number((results.length/(elapsed/1000)).toFixed(3)),trades:results.map(r=>r.metrics.trades)}));
 }finally{await pool.close();}
}
