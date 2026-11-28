import fs from 'node:fs';
const origin='http://127.0.0.1:9228',symbol=process.argv[2]||'XAGUSD';
const target=await fetch(origin+'/json/new?'+encodeURIComponent('http://localhost:4173/index.html?symbol='+symbol),{method:'PUT'}).then(r=>r.json());
const socket=new WebSocket(target.webSocketDebuggerUrl);await new Promise((resolve,reject)=>{socket.onopen=resolve;socket.onerror=reject;});let serial=0;const pending=new Map(),errors=[];
socket.onmessage=({data})=>{const msg=JSON.parse(data);if(msg.id){const request=pending.get(msg.id);if(request){pending.delete(msg.id);msg.error?request.reject(Error(msg.error.message)):request.resolve(msg.result);}}if(msg.method==='Runtime.exceptionThrown')errors.push(msg.params.exceptionDetails.exception?.description??msg.params.exceptionDetails.text);};
const send=(method,params={})=>new Promise((resolve,reject)=>{const id=++serial;pending.set(id,{resolve,reject});socket.send(JSON.stringify({id,method,params}));});
await send('Runtime.enable');await send('Page.enable');await send('Emulation.setDeviceMetricsOverride',{width:1280,height:900,deviceScaleFactor:1,mobile:false});
const evaluate=async expression=>{const result=await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(result.exceptionDetails)throw Error(result.exceptionDetails.text);return result.result.value;};
for(let i=0;i<60;i++){await new Promise(r=>setTimeout(r,1000));const ready=await evaluate("!!document.querySelector('.market-plot.vela-active')");if(ready)break;}
const noWick=fs.readFileSync('strategies/No-Wick-Retest-Backtest.pine','utf8');
await evaluate(`(()=>{const row=[...document.querySelectorAll('.pine-script-row')].find(row=>row.textContent.includes('No-Wick Retest'));if(row){row.querySelector('.pine-script-select').click();return;}[...document.querySelectorAll('#pine-script-manager header button')].find(button=>button.textContent.includes('Add script')).click();const form=document.querySelector('.pine-manager-dialog form');form.elements.code.value=${JSON.stringify(noWick)};form.elements.name.value='No-Wick Retest Levels';form.requestSubmit(form.querySelector('button[value="add"]'));})()`);
await evaluate(`(()=>{const scope=document.querySelector('select[aria-label="Calculation range"]');if(scope&&scope.value!=='chart'){scope.value='chart';scope.dispatchEvent(new Event('change'));}})()`);
const runs=[];
for(const tf of JSON.parse(process.env.VERIFY_TIMEFRAMES||'[5,15]')){
 await evaluate(`document.querySelector('[data-tf="${tf}"]').click()`);
 let snapshot;
 for(let i=0;i<120;i++){
  await new Promise(r=>setTimeout(r,1000));
  snapshot=await evaluate(`(()=>{const current=window.btcStrategyInsights,result=current?.result;return {timeframe:current?.timeframe,name:current?.name,symbol:result?.marketSymbol,status:document.querySelector('#pine-status')?.textContent,tf:document.querySelector('[data-tf="${tf}"]')?.getAttribute('aria-pressed'),closed:result?.trades?.filter(t=>t.exit!==null).length,open:result?.trades?.filter(t=>t.exit===null).length,net:result?.net,sum:result?.trades?.filter(t=>t.exit!==null).reduce((sum,t)=>sum+(t.brokerPnl??t.pnl),0),plans:result?.art?.plans?.length,currency:result?.currency,running:!document.querySelector('#pine-cancel')?.disabled};})()`);
  if(snapshot.symbol===symbol&&snapshot.name?.includes('No-Wick')&&snapshot.tf==='true'&&snapshot.timeframe===tf&&!snapshot.running)break;
 }
 if(snapshot.symbol!==symbol||!snapshot.name?.includes('No-Wick')||snapshot.running||(snapshot.tf!=='true'||snapshot.timeframe!==tf))throw Error('Selected symbol/strategy/timeframe failed: '+JSON.stringify(snapshot));
 if(Math.abs(snapshot.sum-snapshot.net)>1e-6)throw Error('Ledger P&L does not reconcile');
 if(snapshot.closed>0&&!snapshot.plans)throw Error('Missing strategy chart geometry');
 runs.push({requestedTimeframe:tf,...snapshot});
}
if(process.env.FULL_MARKET_VERIFY==='1'){
 await evaluate(`document.querySelector('[data-tf="5"]').click()`);await new Promise(r=>setTimeout(r,1500));
 await evaluate(`document.querySelector('#pine-all').click();document.querySelector('#pine-form').requestSubmit()`);
 let full;
 for(let i=0;i<600;i++){
  await new Promise(r=>setTimeout(r,1000));
  full=await evaluate(`(()=>{const current=window.btcStrategyInsights,result=current?.result;return {symbol:result?.marketSymbol,timeframe:current?.timeframe,from:current?.from,to:current?.to,closed:result?.trades?.filter(t=>t.exit!==null).length,net:result?.net,sum:result?.trades?.filter(t=>t.exit!==null).reduce((sum,t)=>sum+(t.brokerPnl??t.pnl),0),plans:result?.art?.plans?.length,currency:result?.currency,running:!document.querySelector('#pine-cancel')?.disabled,status:document.querySelector('#pine-status')?.textContent};})()`);
  if(full.symbol===symbol&&full.timeframe===5&&full.from==='2021-11-18'&&!full.running)break;
 }
 if(full.symbol!==symbol||full.from!=='2021-11-18'||full.timeframe!==5||full.running||!full.closed||!full.plans||Math.abs(full.sum-full.net)>1e-6)throw Error('Full historical backtest failed: '+JSON.stringify(full));
 runs.push({scope:'Full history',...full});
}
const state=await evaluate(`({symbol:document.querySelector('.ticker-picker')?.textContent,ready:!!document.querySelector('.market-plot.vela-active'),status:document.querySelector('#chart-status')?.textContent,quote:document.querySelector('#quote')?.textContent,terminal:document.querySelector('#terminal')?.getBoundingClientRect().toJSON(),plot:document.querySelector('.market-plot')?.getBoundingClientRect().toJSON()})`);
await evaluate("document.querySelector('.ticker-picker').click()");const picker=await evaluate("({open:document.querySelector('.symbol-dialog').open,count:document.querySelectorAll('.symbol-result').length})");
fs.mkdirSync('reports/ui',{recursive:true});const screen=await send('Page.captureScreenshot',{format:'png'});fs.writeFileSync('reports/ui/'+symbol+'-picker.png',Buffer.from(screen.data,'base64'));
await evaluate("document.querySelector('.symbol-dialog').close()");const chart=await send('Page.captureScreenshot',{format:'png'});fs.writeFileSync('reports/ui/'+symbol+'-chart.png',Buffer.from(chart.data,'base64'));
const nextSymbol={BTCUSDT:'XAUUSD',XAUUSD:'XAGUSD',XAGUSD:'NAS100',NAS100:'US500',US500:'BTCUSDT'}[symbol];
await evaluate(`document.querySelector('.ticker-picker').click();document.querySelector('.symbol-dialog input').value='${nextSymbol}';document.querySelector('.symbol-dialog input').dispatchEvent(new Event('input'));document.querySelector('.symbol-result').click()`);
let switched;
for(let i=0;i<120;i++){
 await new Promise(r=>setTimeout(r,1000));
 try{switched=await evaluate(`({url:location.href,header:document.querySelector('.ticker-picker')?.textContent,result:window.btcStrategyInsights?.result?.marketSymbol,ready:!!document.querySelector('.market-plot.vela-active')})`);}catch{continue;}
 if(switched.ready&&switched.result===nextSymbol)break;
}
if(!switched?.url.includes('symbol='+nextSymbol)||switched.result!==nextSymbol||!switched.ready)throw Error('Ticker picker did not switch its strategy result: '+JSON.stringify(switched));
const report={state,picker,runs,switched,errors};fs.writeFileSync('reports/ui/'+symbol+'-verification.json',JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2));socket.close();await fetch(origin+'/json/close/'+target.id);
if(!state.ready||picker.count!==5||errors.length)process.exitCode=1;
