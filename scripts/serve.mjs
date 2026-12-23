import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import {gunzipSync} from 'node:zlib';
import {fileURLToPath} from 'node:url';
import {openFeed} from './continuous-feed.mjs';
import {createRequire} from 'node:module';
const require = createRequire(import.meta.url);
// OpenTick's MIT-licensed browser engine is reused for paper-account and indicator
// semantics so the terminal behaves like the upstream page while candles come from
// this lab's validated FundingPips archive.
const OT = require('./opentick-engine.cjs');
const root=path.resolve(fileURLToPath(new URL('../dist/',import.meta.url)));
const strategyRoot=path.resolve(fileURLToPath(new URL('../strategies/',import.meta.url)));
const types={'.html':'text/html','.js':'text/javascript','.mjs':'text/javascript','.css':'text/css','.json':'application/json','.csv':'text/csv','.dat':'application/octet-stream','.run':'application/octet-stream','.map':'application/json','.pine':'text/plain; charset=utf-8'};
const port=Number(process.env.PORT||4173);
if(!Number.isInteger(port)||port<1||port>65535)throw Error('PORT must be an integer between 1 and 65535.');
const coverageFile=path.join(root,'coverage.json');
const {end:archiveEnd}=fs.existsSync(coverageFile)?JSON.parse(fs.readFileSync(coverageFile,'utf8')):{end:0};
const strategyFile=path.resolve(fileURLToPath(new URL('../desktop-data/strategies.json',import.meta.url)));
if(!fs.existsSync(strategyFile))fs.writeFileSync(strategyFile,JSON.stringify({strategies:[],active:null},null,2));
const bridgeBase=process.env.MT5_BRIDGE_URL||'http://127.0.0.1:8095';
const bridgeToken=process.env.MT5_BRIDGE_TOKEN||'';
const localSymbolFiles={BTCUSD:'BTCUSD.csv.gz',XAUUSD:'XAUUSD.csv.gz',XAGUSD:'XAGUSD.csv.gz',NDX100:'NDX100.csv.gz',SPX500:'SPX500.csv.gz'};
const localCandleCache=new Map();
function localCandles(symbol,limit=500){
 const file=localSymbolFiles[symbol];if(!file)return [];
 let rows=localCandleCache.get(symbol);
 if(!rows){
  const raw=gunzipSync(fs.readFileSync(path.resolve('local-data/fundingpips-sim1-m1',file))).toString('utf8').trim().split('\n');
  rows=raw.slice(1).map(line=>{const [server,_,open,high,low,close,volume,spread]=line.split(',');return {openMs:Number(server)*1000,open:Number(open),high:Number(high),low:Number(low),close:Number(close),volume:Number(volume),spread:Number(spread)} }).filter(x=>Number.isFinite(x.openMs)&&Number.isFinite(x.close));
  localCandleCache.set(symbol,rows);
 }
 return rows.slice(-limit);
}
function localSeries(symbol){
 const file=localSymbolFiles[symbol];if(!file)return [];
 localCandles(symbol,1);
 return localCandleCache.get(symbol)||[];
}

// ---------- OpenTick adapter ----------
const openTickInstruments=[
 {id:1,symbol:'BTCUSD',base:'BTC',quote:'USD',tick:0.01,maxLeverage:20},
 {id:2,symbol:'XAUUSD',base:'XAU',quote:'USD',tick:0.01,maxLeverage:20},
 {id:3,symbol:'XAGUSD',base:'XAG',quote:'USD',tick:0.001,maxLeverage:20},
 {id:4,symbol:'NDX100',base:'NDX',quote:'USD',tick:0.1,maxLeverage:20},
 {id:5,symbol:'SPX500',base:'SPX',quote:'USD',tick:0.1,maxLeverage:20},
];
const openTickById=new Map(openTickInstruments.map(i=>[i.id,i]));
const openTickBySymbol=new Map(openTickInstruments.map(i=>[i.symbol,i]));
const openTickTfSec={ '1m':60,'5m':300,'15m':900,'30m':1800,'1h':3600,'4h':14400,'1d':86400,'1w':604800 };
const openTickBarsCache=new Map();
const openTickBridgeRefreshed=new Map();
const openTickPaper=new OT.PaperEngine();
const openTickAlerts=[];
const openTickClients=new Set();
const openTickReplay=new Map();
let openTickAlertId=1;
const openTickLast=new Map();
function openTickRaw(symbol){
 const rows=localSeries(symbol);
 return rows.map(r=>({t:Math.floor(r.openMs/1000),o:r.open,h:r.high,l:r.low,c:r.close,v:Number(r.volume)||0}));
}
async function openTickRefreshFromBridge(symbol){
 const now=Date.now(),last=openTickBridgeRefreshed.get(symbol)||0;
 if(now-last<15000)return;
 openTickBridgeRefreshed.set(symbol,now);
 try{
  const headers=bridgeToken?{'auth-token':bridgeToken}:{};
  const health=await fetch(bridgeBase+'/mt5/health',{headers});
  if(!health.ok)return;
  const h=await health.json();
  // Do not replace a verified archive with stale terminal data. A fresh EA cache is
  // appended only when its last completed candle is newer than our local snapshot.
  if(!h.healthy||Number(h.stateAgeSeconds)>180)return;
  const response=await fetch(`${bridgeBase}/mt5/candles?symbol=${encodeURIComponent(symbol)}&step=1&limit=30000`,{headers});
  if(!response.ok)return;
  const body=await response.json(),incoming=(body.bars||[]).map(b=>({openMs:Number(b.openMs),open:Number(b.open),high:Number(b.high),low:Number(b.low),close:Number(b.close),volume:Number(b.volume)||0,spread:Number(b.spreadPoints)||0})).filter(b=>Number.isFinite(b.openMs)&&Number.isFinite(b.close)).sort((a,b)=>a.openMs-b.openMs);
  if(!incoming.length)return;
  // Merge newer bars and refresh the current in-progress minute when MT5 sends
  // an updated OHLC. This preserves continuity without waiting for the next bar.
  const current=localSeries(symbol); let merged=current,changed=false;
  for(const bar of incoming){
   const tailMs=merged.at(-1)?.openMs||0;
   if(bar.openMs<tailMs)continue;
   if(bar.openMs===tailMs){
    const tail=merged.at(-1);
    if(tail.open!==bar.open||tail.high!==bar.high||tail.low!==bar.low||tail.close!==bar.close||tail.volume!==bar.volume||tail.spread!==bar.spread){
     if(!changed)merged=current.slice(); merged[merged.length-1]=bar; changed=true;
    }
   }else{if(!changed)merged=current.slice(); merged.push(bar); changed=true;}
  }
  if(changed){localCandleCache.set(symbol,merged);for(const key of openTickBarsCache.keys())if(key.startsWith(symbol+'|'))openTickBarsCache.delete(key);}
 }catch{/* The archive remains available when the bridge is offline. */}
}
function openTickBars(symbol,tf){
 const key=`${symbol}|${tf}`;let bars=openTickBarsCache.get(key);if(bars)return bars;
 const raw=openTickRaw(symbol),step=openTickTfSec[tf]||60;
 bars=step===60?raw:OT.resample(raw,step);openTickBarsCache.set(key,bars);return bars;
}
function openTickIndicators(bars,shown,q){
 const from=shown[0]?.t??0,cut=points=>points.filter(p=>p.t>=from&&Number.isFinite(p.v));
 const per=(v,d)=>Math.min(500,Math.max(1,Number(v)||d));
 const bb=OT.bollinger(bars,per(q.bb,20),Number(q.bbk)>0&&Number(q.bbk)<=10?Number(q.bbk):2);
 const md=OT.macd(bars,12,26,9),st=OT.stochastic(bars,per(q.stochk,14),per(q.stochd,3));
 return {sma:cut(OT.sma(bars,per(q.sma,20))),ema:cut(OT.ema(bars,per(q.ema,50))),
  bbUpper:cut(bb.upper),bbMiddle:cut(bb.middle),bbLower:cut(bb.lower),
  vwap:cut(OT.vwap(bars,0)),rsi:cut(OT.rsi(bars,per(q.rsi,14))),
  macd:cut(md.macd),macdSignal:cut(md.signal),macdHist:cut(md.hist),
  atr:cut(OT.atr(bars,per(q.atr,14))),stochK:cut(st.k),stochD:cut(st.d)};
}
function openTickCandlePayload(q){
 const inst=openTickById.get(Number(q.symbol))||openTickInstruments[0],tf=openTickTfSec[q.tf]?q.tf:'1m';
 const all=openTickBars(inst.symbol,tf),limit=Math.min(5000,Math.max(10,Number(q.limit)||500));
 let end=all.length;
 const before=Number(q.before),at=Number(q.at);
 if(Number.isFinite(at)){
  let lo=0,hi=all.length;
  while(lo<hi){const mid=(lo+hi)>>1;if(all[mid].t<at)lo=mid+1;else hi=mid;}
  const center=Math.max(0,Math.min(all.length-1,lo)),half=Math.floor(limit/2);
  end=Math.min(all.length,center+half);
  const centeredStart=Math.max(0,end-limit);
  const start=centeredStart;
  const shown=all.slice(start,end),source=all.slice(Math.max(0,start-1500),end);
  return {symbolId:inst.id,tf,replay:'off',candles:shown,hasEarlier:start>0,hasLater:end<all.length,earlierBefore:shown[0]?.t||null,laterAfter:shown.at(-1)?.t||null,...openTickIndicators(source,shown,q)};
 } else if(Number.isFinite(before)){
  let lo=0,hi=all.length;
  while(lo<hi){const mid=(lo+hi)>>1;if(all[mid].t<before)lo=mid+1;else hi=mid;}
  end=lo;
 }
 const start=Math.max(0,end-limit),shown=all.slice(start,end),source=all.slice(Math.max(0,start-1500),end);
 return {symbolId:inst.id,tf,replay:'off',candles:shown,hasEarlier:start>0,hasLater:end<all.length,earlierBefore:shown[0]?.t||null,laterAfter:shown.at(-1)?.t||null,...openTickIndicators(source,shown,q)};
}
function openTickQuote(inst){
 const rows=localSeries(inst.symbol),last=rows.at(-1)?.close||0,prior=rows.at(-1441)?.close||last;
 const tick=inst.tick||0.01,bid=Math.max(tick,last-tick),ask=last+tick;
 openTickPaper.setLastPrice(inst.id,OT.toMicro(last));
 return {id:inst.id,last,bid,ask,change24h:prior?((last-prior)/prior)*100:0};
}
function openTickAccount(){
 const s=openTickPaper.snapshot(),M=OT.fromMicro;
 const orderOut=o=>({id:o.id,symbolId:o.symbolId,side:o.side,kind:o.kind,status:o.status,triggered:!!o.triggered,qty:M(o.qty),limit:M(o.limit),stop:M(o.stop),sl:M(o.sl),tp:M(o.tp),reserved:M(o.reserved),createdMs:o.createdMs});
 const closedOut=c=>({...c,qty:M(c.qty),entry:M(c.entry),exit:M(c.exit),pnl:M(c.pnl),fee:M(c.fee),remaining:M(c.remaining||0),partial:!!c.partial});
 return {account:{balance:M(s.balance),equity:M(s.equity),marginUsed:M(s.marginUsed),freeMargin:M(s.freeMargin),unrealizedPnl:M(s.unrealizedPnl),realizedPnl:M(s.realizedPnl),fees:M(s.fees)},
  positions:openTickPaper.positions.map(p=>({...p,qty:M(p.qty),entry:M(p.entry),mark:M(p.mark),sl:M(p.sl),tp:M(p.tp),margin:M(p.margin),pnl:M(p.pnl)})),
  orders:openTickPaper.orders.map(orderOut),fills:openTickPaper.fills.slice(-100).reverse().map(f=>({...f,qty:M(f.qty),price:M(f.price),fee:M(f.fee)})),
  closed:openTickPaper.closed.slice(-100).reverse().map(closedOut),rejected:openTickPaper.rejected.slice(-100).reverse().map(orderOut)};
}
function openTickDom(symbol,levels=12){
 const inst=openTickById.get(Number(symbol))||openTickInstruments[0],q=openTickQuote(inst);
 return OT.syntheticBook(inst.id,OT.toMicro(q.last),OT.toMicro(inst.tick),Math.min(50,Math.max(1,Number(levels)||12)));
}
function openTickStreamPayload(events=[]){
 return {t:Date.now(),quotes:openTickInstruments.map(openTickQuote),account:openTickAccount().account,events};
}
function broadcastOpenTick(events=[]){
 const payload=openTickStreamPayload(events),frame=`data: ${JSON.stringify(payload)}\n\n`;
 for(const res of openTickClients){try{res.write(frame)}catch{openTickClients.delete(res);}}
}
function tickOpenTickPaper(){
 const events=[];
 for(const inst of openTickInstruments){
  void openTickRefreshFromBridge(inst.symbol);
  const q=openTickQuote(inst),previous=openTickLast.get(inst.id)??q.last;
  // Mark only when the archive has advanced; this prevents duplicate fills/events
  // while keeping the SSE quote stream alive for the chart.
  if(q.last!==previous){
   const closed=openTickPaper.mark(inst.id,OT.toMicro(q.last),Date.now());
   for(const c of closed)events.push({type:'close',position:{...c,qty:OT.fromMicro(c.qty),entry:OT.fromMicro(c.entry),exit:OT.fromMicro(c.exit),pnl:OT.fromMicro(c.pnl),fee:OT.fromMicro(c.fee)}});
   for(const a of OT.evaluateAlerts(openTickAlerts,inst.id,previous,q.last,Math.floor(Date.now()/1000)))events.push({type:'alert',...a});
  }
  openTickLast.set(inst.id,q.last);
 }
 broadcastOpenTick(events);
}
function aggregateRows(rows,step){
 const out=[];let current=null;
 for(const r of rows){const bucket=Math.floor(r.openMs/(step*60000))*(step*60000);if(!current||current.openMs!==bucket){if(current)out.push(current);current={openMs:bucket,open:r.open,high:r.high,low:r.low,close:r.close,volume:r.volume};}else{current.high=Math.max(current.high,r.high);current.low=Math.min(current.low,r.low);current.close=r.close;current.volume+=r.volume;}}
 if(current)out.push(current);return out;
}
function runEmaScreen(rows,cfg={}){
 const step=Math.max(1,Number(cfg.entryTf)||5),len=Math.max(2,Number(cfg.emaLength)||10),rr=Math.max(.25,Number(cfg.rr)||2),risk=Math.max(1,Number(cfg.risk)||20),spread=Math.max(0,Number(cfg.spread)||20),weekends=Boolean(cfg.weekends);
 const bars=cfg.bars||aggregateRows(rows,step),ema=[],atr=[],period=14;let e=bars[0]?.close||0;
 for(let i=0;i<bars.length;i++){const b=bars[i];e=i?b.close*(2/(len+1))+e*(1-2/(len+1)):b.close;ema.push(e);const tr=i?Math.max(b.high-b.low,Math.abs(b.high-bars[i-1].close),Math.abs(b.low-bars[i-1].close)):b.high-b.low;atr.push(i?((atr[i-1]*(period-1)+tr)/period):tr);}
 let pos=null,equity=0,peak=0,maxDD=0,wins=0,losses=0,grossWin=0,grossLoss=0,day=-1,dayTrades=0,weekend=false;const trades=[],curve=[];
 const finish=(exit,win)=>{const pnl=win?risk*rr:-risk;equity+=pnl;peak=Math.max(peak,equity);maxDD=Math.max(maxDD,peak-equity);if(win){wins++;grossWin+=pnl}else{losses++;grossLoss+=-pnl}trades.push({entryMs:pos.entryMs,exitMs:exit.openMs,side:pos.side,pnl,outcome:win?'WIN':'LOSS'});pos=null;};
 for(let i=Math.max(len+2,period+2);i<bars.length;i++){const b=bars[i],dayKey=Math.floor(b.openMs/86400000);if(dayKey!==day){day=dayKey;dayTrades=0;weekend=[0,6].includes(new Date(b.openMs).getUTCDay())}if(pos){if(pos.side==='BUY'){if(b.low<=pos.sl)finish(b,false);else if(b.high>=pos.tp)finish(b,true)}else{if(b.high>=pos.sl)finish(b,false);else if(b.low<=pos.tp)finish(b,true)}}if(i%500===0||!pos)curve.push({t:b.openMs,v:equity});if(pos||dayTrades>=5||(!weekends&&weekend))continue;const prev=bars[i-1],crossUp=prev.close<=ema[i-1]&&b.close>ema[i],crossDn=prev.close>=ema[i-1]&&b.close<ema[i];if(!crossUp&&!crossDn)continue;const side=crossUp?'BUY':'SELL',unit=Math.max(atr[i]*1.5,0.01),entry=b.close+(side==='BUY'?spread/2:-spread/2);pos={entryMs:b.openMs,side,sl:entry+(side==='BUY'?-unit:unit),tp:entry+(side==='BUY'?unit*rr:-unit*rr)};dayTrades++;}
 if(pos)trades.push({entryMs:pos.entryMs,exitMs:null,side:pos.side,pnl:0,outcome:'OPEN'});const net=equity,decisive=wins+losses;return {trades,curve:curve.slice(-500),closedTrades:decisive,openTrades:trades.filter(t=>t.outcome==='OPEN').length,net,winRate:decisive?wins/decisive*100:0,profitFactor:grossLoss?grossWin/grossLoss:0,maxDrawdown:maxDD,wins,losses};
}
function runEmaMatrix(symbol,cfg={}){const rows=localSeries(symbol);const emAs=[Number(cfg.emaLength)||5,8,10,13,20],tfs=[5,15,30],rrs=[1.5,2,3,5],results=[],barsByTf=new Map(tfs.map(tf=>[tf,aggregateRows(rows,tf)]));for(const emaLength of emAs)for(const entryTf of tfs)for(const rr of rrs){const metrics=runEmaScreen(rows,{...cfg,emaLength,entryTf,rr,bars:barsByTf.get(entryTf)});results.push({id:`ema-${emaLength}-${entryTf}-${rr}`,label:`EMA${emaLength} · ${entryTf}m · ${rr}R`,emaLength,entryTf,rr,...metrics});}results.sort((a,b)=>(b.net-b.maxDrawdown*.25+b.profitFactor*10)-(a.net-a.maxDrawdown*.25+a.profitFactor*10));return {symbol,source:'FundingPips local archive screening estimate',bars:rows.length,generatedAt:Date.now(),results:results.slice(0,60),top:results[0]};}
async function readBody(req){let raw='';for await(const chunk of req)raw+=chunk;return raw?JSON.parse(raw):{};}
async function bridge(pathname){const headers=bridgeToken?{'auth-token':bridgeToken}:{};const r=await fetch(bridgeBase+pathname,{headers});const body=await r.text();return {status:r.status,body,headers:{'Content-Type':r.headers.get('content-type')||'application/json'}};}
const feed=await openFeed(path.resolve(root,'../local-data/btcusdt-1m'),archiveEnd);
const server=http.createServer(async(req,res)=>{
 let pathname;
 try{pathname=decodeURIComponent(new URL(req.url,'http://localhost').pathname);}catch{res.writeHead(400);res.end('Invalid URL');return;}
 const requestUrl=new URL(req.url,'http://localhost');
 if(pathname==='/'){res.writeHead(302,{Location:'/opentick.html'});res.end();return;}
 if(req.method!=='GET'&&req.method!=='HEAD'&&req.method!=='POST'){res.writeHead(405);res.end();return;}
 // OpenTick-compatible API. The terminal is paper-only; all candle prices come from
 // the validated FundingPips M1 archive, while the existing MT5 bridge remains exposed
 // under /api/mt5/* for the Lab screens.
 if(pathname==='/api/health'&&req.method==='GET'){res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify({ok:true,name:'opentick',server:'btc-lab'}));return;}
 if(pathname==='/api/instruments'&&req.method==='GET'){const instruments=openTickInstruments.map(i=>({...i,...openTickQuote(i)}));res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(instruments));return;}
 if(pathname==='/api/candles'&&req.method==='GET'&&(requestUrl.searchParams.has('symbol')||requestUrl.searchParams.has('tf')||requestUrl.searchParams.has('limit'))){
  try{const symbol=(openTickById.get(Number(requestUrl.searchParams.get('symbol')))||openTickInstruments[0]).symbol;await openTickRefreshFromBridge(symbol);const body=openTickCandlePayload(Object.fromEntries(requestUrl.searchParams));res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(body));}
  catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;
 }
 if(pathname==='/api/dom'&&req.method==='GET'){try{res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(openTickDom(requestUrl.searchParams.get('symbol'),requestUrl.searchParams.get('levels'))));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/account'&&req.method==='GET'){res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(openTickAccount()));return;}
 if(pathname==='/api/stream'&&req.method==='GET'){res.writeHead(200,{'Content-Type':'text/event-stream','Cache-Control':'no-store','Connection':'keep-alive'});openTickClients.add(res);res.write(`data: ${JSON.stringify(openTickStreamPayload())}\n\n`);req.on('close',()=>openTickClients.delete(res));return;}
 if(pathname==='/api/replay'&&req.method==='GET'){const symbol=Number(requestUrl.searchParams.get('symbol')||1),inst=openTickById.get(symbol)||openTickInstruments[0],r=openTickReplay.get(symbol)||{state:'off',tf:'1m',cursor:0,speed:1};const bars=openTickBars(inst.symbol,r.tf);res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify({ok:true,...r,len:bars.length,time:bars[r.cursor]?.t||0,chartOnly:true}));return;}
 if(pathname==='/api/replay'&&req.method==='POST'){try{const q=requestUrl.searchParams,symbol=Number(q.get('symbol')||1),inst=openTickById.get(symbol)||openTickInstruments[0],tf=openTickTfSec[q.get('tf')||'1m']?(q.get('tf')||'1m'):'1m',bars=openTickBars(inst.symbol,tf),r=openTickReplay.get(symbol)||{state:'off',tf,cursor:0,speed:1};r.tf=tf;r.state=q.get('action')==='stop'?'off':q.get('action')==='start'?'paused':q.get('action')==='play'?'playing':q.get('action')==='pause'?'paused':r.state;if(q.has('index'))r.cursor=Math.max(0,Math.min(bars.length-1,Number(q.get('index'))||0));if(q.get('action')==='step')r.cursor=Math.min(bars.length-1,r.cursor+(r.speed||1));if(q.get('action')==='speed'&&[1,2,5,10].includes(Number(q.get('value'))))r.speed=Number(q.get('value'));if(r.state==='off')r.cursor=Math.max(0,bars.length-1);openTickReplay.set(symbol,r);res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true,...r,len:bars.length,time:bars[r.cursor]?.t||0,chartOnly:true}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/alerts'&&req.method==='GET'){const sym=Number(requestUrl.searchParams.get('symbol')||0);res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(openTickAlerts.filter(a=>!sym||a.symbolId===sym).map(({last,...a})=>a)));return;}
 if(pathname==='/api/orders'&&req.method==='POST'){
  try{const q=requestUrl.searchParams, symbol=Number(q.get('symbol')||1), side=String(q.get('side')||'').toUpperCase(), kind=String(q.get('kind')||'MARKET').toUpperCase();
   const inst=openTickById.get(symbol);if(!inst)throw Error('Unknown symbol');
   const n=k=>{const v=q.get(k);return v==null||v===''?0:Number(v);};
   const order=openTickPaper.placeOrder(symbol,side,kind,OT.toMicro(n('qty')),OT.toMicro(n('price')),OT.toMicro(n('stop')),OT.toMicro(n('sl')),OT.toMicro(n('tp')),Date.now());
   res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true,orderId:order.id,filled:order.status==='FILLED'}));
  }catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;
 }
 if(pathname==='/api/orders/cancel'&&req.method==='POST'){try{openTickPaper.cancelOrder(Number(requestUrl.searchParams.get('id')));res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/positions/close'&&req.method==='POST'){try{const q=requestUrl.searchParams,closed=openTickPaper.closePosition(Number(q.get('id')),q.has('qty')?OT.toMicro(Number(q.get('qty'))):0,Date.now());res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true,realizedPnl:OT.fromMicro(closed.pnl),fee:OT.fromMicro(closed.fee),partial:closed.partial}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/positions/modify'&&req.method==='POST'){try{const q=requestUrl.searchParams;openTickPaper.modifyPosition(Number(q.get('id')),OT.toMicro(Number(q.get('sl')||0)),OT.toMicro(Number(q.get('tp')||0)));res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/account/reset'&&req.method==='POST'){openTickPaper.reset();res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true}));return;}
 if(pathname==='/api/alerts'&&req.method==='POST'){try{const q=requestUrl.searchParams,symbol=Number(q.get('symbol')||1),p1=Number(q.get('p1'));if(!Number.isFinite(p1)||p1<=0)throw Error("Parameter 'p1' must be a positive price");const alert={id:openTickAlertId++,symbolId:symbol,kind:['trendline','ray','extended'].includes(q.get('kind'))?q.get('kind'):'horizontal',t1:Number(q.get('t1')||0),p1,t2:Number(q.get('t2')||0),p2:Number(q.get('p2')||p1),enabled:true,label:String(q.get('label')||'').slice(0,80),last:0};openTickAlerts.push(alert);const {last,...out}=alert;res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true,alert:out}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/alerts/delete'&&req.method==='POST'){try{const id=Number(requestUrl.searchParams.get('id')),i=openTickAlerts.findIndex(a=>a.id===id);if(i<0)throw Error('Alert not found');openTickAlerts.splice(i,1);res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:true}));}catch(e){res.writeHead(400,{'Content-Type':'application/json'});res.end(JSON.stringify({ok:false,error:e.message}));}return;}
 if(pathname==='/api/strategies'&&req.method==='GET'){res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(fs.readFileSync(strategyFile));return;}
 if(pathname==='/api/strategies'&&req.method==='POST'){try{const incoming=await readBody(req);const data=JSON.parse(fs.readFileSync(strategyFile));data.strategies=[...(data.strategies||[]).filter(s=>s.id!==incoming.id),incoming];fs.writeFileSync(strategyFile,JSON.stringify(data,null,2));res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify(incoming));}catch(e){res.writeHead(400);res.end(JSON.stringify({message:e.message}));}return;}
 if(pathname==='/api/strategies/activate'&&req.method==='POST'){try{const incoming=await readBody(req);const data=JSON.parse(fs.readFileSync(strategyFile));data.active=incoming;fs.writeFileSync(strategyFile,JSON.stringify(data,null,2));res.writeHead(200,{'Content-Type':'application/json'});res.end(JSON.stringify(data));}catch(e){res.writeHead(400);res.end(JSON.stringify({message:e.message}));}return;}
 if(pathname.startsWith('/api/mt5/')&&req.method==='GET'){try{const q=new URL(req.url,'http://localhost').search;const b=await bridge(pathname.replace(/^\/api/,'')+q);res.writeHead(b.status,b.headers);res.end(b.body);}catch(e){res.writeHead(503,{'Content-Type':'application/json'});res.end(JSON.stringify({message:'MT5 bridge unavailable',detail:e.message}));}return;}
 if(pathname==='/api/local/candles'&&req.method==='GET'){try{const q=new URL(req.url,'http://localhost').searchParams;const symbol=(q.get('symbol')||'BTCUSD').toUpperCase();const limit=Math.min(2000,Math.max(50,Number(q.get('limit')||500)));res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify({symbol,source:'FundingPips local archive',bars:localCandles(symbol,limit)}));}catch(e){res.writeHead(500,{'Content-Type':'application/json'});res.end(JSON.stringify({message:e.message}));}return;}
 if(pathname==='/api/ema/matrix'&&req.method==='POST'){try{const cfg=await readBody(req);const symbol=String(cfg.symbol||'BTCUSD').toUpperCase();const result=runEmaMatrix(symbol,cfg);res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(result));}catch(e){res.writeHead(500,{'Content-Type':'application/json'});res.end(JSON.stringify({message:e.message}));}return;}
 if(pathname==='/api/candles'){
  const from=Number(new URL(req.url,'http://localhost').searchParams.get('from')??archiveEnd);
  if(!Number.isSafeInteger(from)||from<archiveEnd||from%60000||from>8640000000000000){res.writeHead(400);res.end();return;}
  try{
   const page=await feed.page(from);res.writeHead(200,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(page));
  }catch{res.writeHead(503);res.end('Local candle store unavailable');}
  return;
 }
 const isStrategy=pathname.startsWith('/strategies/');
 const base=isStrategy?strategyRoot:root;
 const relative=isStrategy?pathname.slice('/strategies'.length):pathname;
 const file=path.resolve(base,'.'+relative);
 if(!file.startsWith(base+path.sep)){res.writeHead(403);res.end();return;}
 fs.stat(file,(error,stat)=>{
  if(error||!stat.isFile()){res.writeHead(404);res.end('File unavailable');return;}
  res.writeHead(200,{'Content-Type':types[path.extname(file)]||'application/octet-stream','Content-Length':stat.size,'Cache-Control':'no-cache','X-Content-Type-Options':'nosniff'});
  if(req.method==='HEAD'){res.end();return;}
  const stream=fs.createReadStream(file);stream.on('error',()=>res.destroy());stream.pipe(res);
 });
});
server.on('error',e=>{console.error(e.code==='EADDRINUSE'?'Port is busy. Try PORT=4174 npm start':e.message);process.exitCode=1;});
server.listen(port,'127.0.0.1',()=>{
 console.log('BTC/USDT Lab running at http://localhost:'+port+'\nPress Control-C to stop.');
 void feed.sync();setInterval(()=>void feed.sync(),60000).unref();
 setInterval(tickOpenTickPaper,2000).unref();
});
