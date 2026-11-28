// Adapter for the unmodified PineTS 0.13.1 browser bundle. Publish the original
// upstream source map and license alongside the runtime. The only change is a
// broker callback before the original chart-close evaluation.
import fs from 'node:fs';
const p=new URL('../dist/vendor/pinets/pinets.min.browser.js',import.meta.url);
const upstream='Gc(e),rx(e),fx(e),e.strategy.config?.calc_on_order_fills?await this._processBarWithOrderFills(e,i,c):Zc(e),mx(e)';
const adapter='this.archiveMagnifier&&e.strategy.config?.use_bar_magnifier?this.archiveMagnifier(e,Gc,rx,fx,Zc,mx):('+upstream+')';
const src=fs.readFileSync(p,'utf8');
if(!src.includes(adapter)){
 if(src.split(upstream).length!==2)throw Error('Unexpected PineTS broker version');
 fs.writeFileSync(p,src.replace(upstream,adapter));
}
