import {fork} from 'node:child_process';
import path from 'node:path';
export class NoWickWorkerPool{
 constructor(config,count=3){this.config=config;this.count=Math.max(1,Math.min(5,Number(count)||3));this.next=1;this.pending=new Map();this.idle=[];this.workers=[];for(let i=0;i<this.count;i++){const worker=fork(path.resolve('scripts/no-wick-replay-worker.mjs'),{env:{...process.env,NW_CONFIG:JSON.stringify(config)},stdio:['ignore','ignore','ignore','ipc']});worker.on('message',message=>{const task=this.pending.get(message.id);if(!task)return;this.pending.delete(message.id);this.idle.push(worker);message.ok?task.resolve(message.value):task.reject(Error(message.error));this.pump();});worker.on('exit',code=>{for(const [id,task] of this.pending){if(task.worker===worker){this.pending.delete(id);task.reject(Error('Replay worker exited '+code));}}});this.idle.push(worker);this.workers.push(worker);}}
 jobs=[];running=false;
 run(preset,name){return new Promise((resolve,reject)=>{this.jobs.push({preset,name,resolve,reject});this.pump();});}
 pump(){while(this.jobs.length&&this.idle.length){const worker=this.idle.shift(),job=this.jobs.shift(),id=this.next++;this.pending.set(id,{...job,worker});worker.send({id,preset:job.preset,name:job.name});}}
 async close(){for(const worker of this.workers)worker.kill('SIGTERM');this.workers=[];this.idle=[];}
}
