import test from 'node:test';
import assert from 'node:assert/strict';
import {applyPineInputs,parsePineInputs,pineTitle} from '../dist/pine-inputs.mjs';
import {readFileSync} from 'node:fs';
import {upgradeNoWick} from '../dist/no-wick-upgrade.mjs';

const code=`//@version=6
strategy("Configurable", overlay=true)
string G = "Risk"
bool enabled = input.bool(true, "Enabled", group=G)
float risk = input.float(100, "Risk, USDT", minval=1, maxval=500, step=5, group="Risk")
string mode = input.string("Zones", "Exit mode", options=["Zones", "04:30"], group=G)
string hours = input.session("0800-1700", "Hours", group=G)`;

test('Pine input controls preserve types, ranges, options and groups',()=>{
 assert.deepEqual(pineTitle(code),{kind:'strategy',name:'Configurable'});
 const inputs=parsePineInputs(code);
 assert.equal(inputs.length,4);assert.equal(inputs[1].title,'Risk, USDT');assert.equal(inputs[1].min,1);assert.equal(inputs[1].step,5);
 assert.deepEqual(inputs[2].options,['Zones','04:30']);assert.equal(inputs[3].value,'0800-1700');
});

test('Pine settings update defaults without changing surrounding source',()=>{
 const changed=applyPineInputs(code,{enabled:false,risk:125,mode:'04:30',hours:'0900-1600'});
 assert.match(changed,/input\.bool\(false,/);assert.match(changed,/input\.float\(125,/);assert.match(changed,/input\.string\("04:30",/);assert.match(changed,/input\.session\("0900-1600",/);
 assert.equal(parsePineInputs(changed).find(input=>input.variable==='risk').value,125);
});

test('full four-zone strategy exposes its controls without editing source',()=>{
 const source=readFileSync(new URL('../strategies/Tokyo-London-Four-Zone-Ready.pine',import.meta.url),'utf8'),inputs=parsePineInputs(source);
 assert.equal(pineTitle(source).kind,'strategy');assert.ok(inputs.length>=45);
 for(const name of ['riskAmount','carryMode','aEntry','aBER','aPartial','bBER','cExpiry','dTarget'])assert.ok(inputs.some(input=>input.variable===name),name);
});

test('No-Wick upgrade preserves edited inputs, adds controls, and rejects custom trading logic',()=>{
 const legacy=readFileSync(new URL('../strategies/No-Wick-Retest-Close-Legacy.pine',import.meta.url),'utf8'),retest=readFileSync(new URL('../strategies/No-Wick-Retest-Backtest.pine',import.meta.url),'utf8');
 const edited=applyPineInputs(legacy,{riskAmount:75,takeProfitAtrInput:4,fastEmaLengthInput:9});
 const upgraded=upgradeNoWick(edited,legacy,retest),inputs=Object.fromEntries(parsePineInputs(upgraded).map(i=>[i.variable,i.value]));
 assert.equal(inputs.riskAmount,75);assert.equal(inputs.takeProfitAtrInput,4);assert.equal(inputs.fastEmaLengthInput,9);
 assert.equal(inputs.trendFilterOn,true);assert.equal(inputs.directionFilterOn,true);assert.equal(inputs.breakEvenR,2);assert.equal(inputs.dailyMaxTrades,0);assert.equal(inputs.showAverages,true);
 assert.equal(upgradeNoWick(edited.replace('close - activeTradeStop','close - activeTradeStop + 1'),legacy,retest),null);
 assert.equal(upgradeNoWick(retest,legacy,retest),null);
});
