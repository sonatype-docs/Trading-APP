import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {openFeed} from './continuous-feed.mjs';
const root=path.resolve(fileURLToPath(new URL('../dist/',import.meta.url)));
const strategyRoot=path.resolve(fileURLToPath(new URL('../strategies/',import.meta.url)));
const types={'.html':'text/html','.js':'text/javascript','.mjs':'text/javascript','.css':'text/css','.json':'application/json','.csv':'text/csv','.dat':'application/octet-stream','.run':'application/octet-stream','.map':'application/json','.pine':'text/plain; charset=utf-8'};
const port=Number(process.env.PORT||4173);
if(!Number.isInteger(port)||port<1||port>65535)throw Error('PORT must be an integer between 1 and 65535.');
const {end:archiveEnd}=JSON.parse(fs.readFileSync(path.join(root,'coverage.json'),'utf8'));
const feed=await openFeed(path.resolve(root,'../local-data/btcusdt-1m'),archiveEnd);
const server=http.createServer(async(req,res)=>{
 let pathname;
 try{pathname=decodeURIComponent(new URL(req.url,'http://localhost').pathname);}catch{res.writeHead(400);res.end('Invalid URL');return;}
 if(pathname==='/'){res.writeHead(302,{Location:'/index.html#run=tokyo-four-zone-partial-five-year.gwrU6VFyuVDAFVuSFpcdEonVj1c5mF9gYzdM7dKnBPU'});res.end();return;}
 if(req.method!=='GET'&&req.method!=='HEAD'){res.writeHead(405);res.end();return;}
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
});
