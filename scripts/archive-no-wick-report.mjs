import fs from 'node:fs';
import path from 'node:path';

const root=path.resolve(new URL('..',import.meta.url).pathname);
const dir=path.join(root,'dist/no-wick-matrix-data');
const latest=JSON.parse(fs.readFileSync(path.join(dir,'latest.json'),'utf8'));
if(!latest.id)throw Error('latest report has no campaign id');
const runDir=path.join(dir,latest.id);fs.mkdirSync(runDir,{recursive:true});
const dump={...latest,archivedAt:new Date().toISOString(),archiveFormat:1};
fs.writeFileSync(path.join(runDir,'dump.json'),JSON.stringify(dump));
fs.writeFileSync(path.join(runDir,'report.json'),JSON.stringify(dump));
let index=[];try{index=JSON.parse(fs.readFileSync(path.join(dir,'campaign-index.json'),'utf8'));}catch{}
index=[...index.filter(x=>x.id!==latest.id),{id:latest.id,status:latest.status,started:latest.started,updated:latest.updated,sampled:latest.sampled,completed:latest.completed,total:latest.total,config:latest.config,archivedAt:dump.archivedAt}].sort((a,b)=>String(b.updated).localeCompare(String(a.updated)));
fs.writeFileSync(path.join(dir,'campaign-index.json'),JSON.stringify(index,null,2));
console.log(JSON.stringify({id:latest.id,dump:path.relative(root,path.join(runDir,'dump.json')),campaigns:index.length}));
