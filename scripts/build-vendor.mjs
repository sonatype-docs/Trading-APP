import {build} from 'esbuild';
import {mkdir,copyFile,cp,readFile,writeFile,readdir} from 'node:fs/promises';
import {createRequire} from 'node:module';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
const require=createRequire(import.meta.url),root=path.resolve(import.meta.dirname,'..');
const pkg=name=>path.dirname(path.dirname(require.resolve(name)));
const target=path.join(root,'dist/vendor');
await mkdir(path.join(target,'vela'),{recursive:true});
await mkdir(path.join(target,'journal'),{recursive:true});
const bundle=await build({entryPoints:[path.join(root,'scripts/vela-market-entry.mjs')],bundle:true,format:'esm',minify:true,metafile:true,legalComments:'linked',outfile:path.join(target,'vela/workspace.bundle.js')});
const exported=await import(pathToFileURL(path.join(target,'vela/workspace.bundle.js')).href+'?built='+Date.now());
if(typeof exported.VelaWorkspace!=='function')throw Error('Vela ESM bundle does not export VelaWorkspace');
if(typeof exported.registerRendererLayer!=='function')throw Error('Vela ESM bundle does not export renderer layers');
const packages=new Set(Object.keys(bundle.metafile.inputs).filter(p=>p.includes('node_modules/')).map(p=>{const name=p.split('node_modules/').at(-1).split('/');return name.slice(0,name[0].startsWith('@')?2:1).join('/');}));
const licenses=[];
for(const name of [...packages].sort()){
 const dir=path.join(root,'node_modules',name),meta=JSON.parse(await readFile(path.join(dir,'package.json'),'utf8'));
 const out=path.join(target,'vela/licenses',name.replaceAll('/','__'));await mkdir(out,{recursive:true});
 for(const file of await readdir(dir))if(/^(licen[sc]e|notice|copying)(\.|$)/i.test(file))await copyFile(path.join(dir,file),path.join(out,file));
 licenses.push({name,version:meta.version,license:meta.license});
}
await writeFile(path.join(target,'vela/licenses/packages.json'),JSON.stringify(licenses,null,2)+'\n');
for(const name of ['LICENSE','NOTICE','README.md','package.json'])await copyFile(path.join(pkg('@luxalgo/vela'),name),path.join(target,'vela',name));
await copyFile(path.join(pkg('@luxalgo/vela-ui'),'LICENSE'),path.join(target,'vela/VELA-UI-LICENSE'));
await copyFile(path.join(pkg('@luxalgo/vela-ui'),'NOTICE'),path.join(target,'vela/VELA-UI-NOTICE'));
for(const name of ['LICENSE','README.md','package.json'])await copyFile(path.join(pkg('@luxalgo/journal-core'),name),path.join(target,'journal',name));
await cp(path.join(pkg('@luxalgo/journal-core'),'dist'),path.join(target,'journal/dist'),{recursive:true});
console.log('Vendored Vela workspace and journal-core. PineTS broker patches were not modified.');
