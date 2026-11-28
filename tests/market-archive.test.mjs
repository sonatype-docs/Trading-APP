import test from 'node:test';
import assert from 'node:assert/strict';
import {decodeMarketPriceBlock} from '../dist/market-archive.mjs';
test('delta price blocks retain millipoint prices and zero gaps',()=>{
 const input=[31123,31129,31121,31125,0,0,0,0,31125,31132,31124,31131],raw=new ArrayBuffer(input.length*4),view=new DataView(raw),previous=[0,0,0,0];
 input.forEach((value,i)=>{view.setInt32(i*4,value-previous[i%4],true);previous[i%4]=value;});
 const output=decodeMarketPriceBlock(raw);assert.deepEqual([...output],input.map(value=>value/10));
 assert.throws(()=>decodeMarketPriceBlock(new ArrayBuffer(4)),/Invalid OHLC block/);
});

test('known inactive coverage can complete a higher timeframe without extending the latest active quote',async()=>{
 const {loadMarketArchive}=await import('../dist/market-archive.mjs');
 const {chartBars}=await import('../dist/chart-feed.mjs');
 const {gzipSync}=await import('node:zlib');
 const start=Date.UTC(2026,0,1),original=globalThis.fetch;
 const meta={end:start+60000,requestedEnd:start+180000,files:['source.json.gz']};
 const rows=[[start,31.123,31.129,31.121,31.125,1],[start+60000,31.125,31.125,31.125,31.125,0],[start+120000,31.125,31.125,31.125,31.125,0]];
 globalThis.fetch=async url=>String(url).endsWith('manifest.json')?new Response(JSON.stringify(meta)):new Response(gzipSync(JSON.stringify(rows)));
 try{
  const archive=await loadMarketArchive('XAGUSD',start);assert.equal(archive.total,1);assert.equal(archive.volume.length,3);assert.deepEqual([...archive.coverage],[1,2,2]);
  const bars=chartBars(archive.prices,archive.volume,3,0,archive.total,null,archive.coverage);assert.equal(bars.observed[0],3);assert.equal(bars.values[3]/100,31.125);
 }finally{globalThis.fetch=original;}
});
