import fs from 'node:fs';
import path from 'node:path';
import {spawn} from 'node:child_process';
import {validateSearch} from '../dist/no-wick-matrix-core.mjs';
let child;
export async function matrixRequest(req,res,root){
 const pathname=new URL(req.url,'http://localhost').pathname;if(!pathname.startsWith('/api/no-wick-matrix'))return false;
 const json=(code,data)=>{res.writeHead(code,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify(data));};
 const dir=path.join(root,'dist/no-wick-matrix-data');fs.mkdirSync(dir,{recursive:true});
 if(req.method==='GET'&&pathname==='/api/no-wick-matrix'){json(200,{available:true,running:!!child,pid:child?.pid});return true;}
 const host=req.headers.host,origin=req.headers.origin;
 if(req.method!=='POST'||!['127.0.0.1','::1','::ffff:127.0.0.1'].includes(req.socket.remoteAddress)||origin&&origin!=='http://'+host){json(403,{error:'Use the local same-origin desktop server'});return true;}
 if(pathname==='/api/no-wick-matrix/cancel'){if(child)child.kill('SIGTERM');json(200,{cancelled:!!child});return true;}
 if(pathname!=='/api/no-wick-matrix/start'){json(404,{error:'Unknown action'});return true;}
 if(child){json(409,{error:'A campaign is already running'});return true;}
 try{
  let body='';for await(const chunk of req){body+=chunk;if(body.length>24000)throw Error('Configuration is too large');}
  const config=validateSearch(JSON.parse(body||'{}')),local=path.join(root,'local-data/no-wick-matrix');fs.mkdirSync(local,{recursive:true});
  const file=path.join(local,'config-'+Date.now()+'.json');fs.writeFileSync(file,JSON.stringify(config));
  const log=fs.openSync(path.join(local,'latest.log'),'w');
  child=spawn(process.execPath,['--max-old-space-size=4096','--expose-gc',path.join(root,'scripts/run-no-wick-matrix.mjs'),file],{cwd:root,stdio:['ignore',log,log]});fs.closeSync(log);
  child.on('exit',()=>{child=null;});child.on('error',error=>{child=null;fs.writeFileSync(path.join(dir,'status.json'),JSON.stringify({status:'failed',error:error.message}));});
  json(202,{started:true,pid:child.pid});
 }catch(error){json(400,{error:error.message});}
 return true;
}
