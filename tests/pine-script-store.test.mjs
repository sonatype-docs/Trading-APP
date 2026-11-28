import test from 'node:test';
import assert from 'node:assert/strict';
import {readScriptMirror,saveScriptRegistry} from '../dist/pine-script-store.mjs';

test('Pine script registry survives a refresh through the synchronous mirror',async()=>{
 const values=new Map();
 globalThis.localStorage={getItem:key=>values.get(key)??null,setItem:(key,value)=>values.set(key,String(value))};
 const scripts=[{id:'custom',name:'Large custom strategy',kind:'strategy',code:'//@version=6\n'+('plot(close)\n'.repeat(2000)),enabled:true,visible:true}];
 const saved=await saveScriptRegistry(scripts);
 assert.equal(saved.mirrored,true);
 assert.deepEqual(readScriptMirror().scripts,scripts);
 delete globalThis.localStorage;
});

test('legacy array registry is migrated when read',()=>{
 const scripts=[{id:'legacy',code:'strategy("Legacy")'}];
 globalThis.localStorage={getItem:()=>JSON.stringify(scripts)};
 assert.deepEqual(readScriptMirror(),{updated:0,scripts});
 delete globalThis.localStorage;
});
