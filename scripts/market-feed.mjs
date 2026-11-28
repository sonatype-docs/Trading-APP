import {readFile,readdir} from 'node:fs/promises';
import path from 'node:path';
export const foreignSymbols=new Set(['XAUUSD','XAGUSD','NAS100','US500']);
export async function marketCandlePage(root,symbol,from){
 if(!foreignSymbols.has(symbol))throw Error('Unknown market');
 const directory=path.join(root,'local-data','dukascopy',symbol),manifest=JSON.parse(await readFile(path.join(root,'dist','markets',symbol,'manifest.json'),'utf8'));
 const day=new Date(from).toISOString().slice(0,10),files=(await readdir(directory)).filter(name=>/^\d{4}-\d{2}-\d{2}\.json$/.test(name)&&name>=day+'.json').sort().slice(0,8);
 const rows=(await Promise.all(files.map(async name=>JSON.parse(await readFile(path.join(directory,name),'utf8'))))).flat().filter(row=>row[0]>=from).sort((a,b)=>a[0]-b[0]);
 return {rows,latest:Math.max(manifest.last??manifest.end-60000,rows.at(-1)?.[0]??0),checked:Date.parse(manifest.retrieved),error:manifest.complete?null:manifest.status,busy:!manifest.complete,complete:manifest.complete,source:'Dukascopy',symbol};
}
