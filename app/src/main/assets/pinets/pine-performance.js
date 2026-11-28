// Restrict history compaction to the bundled strategy body. Input defaults and
// zone geometry may change, but arbitrary Pine programs retain full history.
function pineBodySignature(source){
 source=source.replace(/^bool closeAtExpiry[^\n]*\n/m,'')
  .replace(/(array<float>\s+(?:entryFibs|stopFibs|targetFibs)\s*=\s*array\.from)\([^\n]*\)/g,'$1()');
 const tokens=source.match(/\/\/[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|[A-Za-z_]\w*|\d+(?:\.\d+)?|[^\s]/g)??[];
 const out=[];
 for(let i=0;i<tokens.length;i++){
  if(tokens[i].startsWith('//'))continue;
  if(tokens[i]==='input'&&tokens[i+1]==='.'&&tokens[i+3]==='('){
   out.push('input',tokens[i+2]);let depth=1;i+=4;
   while(i<tokens.length&&depth){if(tokens[i]==='(')depth++;if(tokens[i]===')')depth--;i++;}
   i--;continue;
  }
  out.push(tokens[i]);
 }
 return out.join(' ');
}
function pineBodyFingerprint(source){
 let hash=14695981039346656037n;
 for(const ch of pineBodySignature(source))hash=BigInt.asUintN(64,(hash^BigInt(ch.charCodeAt(0)))*1099511628211n);
 return hash.toString(16);
}
function installPinePerformance(engine,code,approvedCode){
 if(!approvedCode||pineBodySignature(code)!==pineBodySignature(approvedCode))return false;
 const execute=engine._executeIterations,installed=new WeakSet();
 engine._executeIterations=async function(ctx,fn,start,end){
  if(!installed.has(ctx)){
   installed.add(ctx);
   for(const key of ['opentrades','closedtrades']){
    const original=ctx.pine.strategy[key];let tick=-1,value;
    ctx.pine.strategy[key]=(...args)=>{
     if(tick!==ctx._execTick){tick=ctx._execTick;value=original(...args);}
     return value;
    };
   }
  }
  for(let i=start;i<end;i+=240){
   await execute.call(this,ctx,fn,i,Math.min(end,i+240));
   const seen=new Set();
   const trim=a=>{if(Array.isArray(a)&&!seen.has(a)){seen.add(a);if(a.length>2048)a.splice(0,a.length-2048);}};
   for(const scope of [ctx,...(ctx.lctx?.values()??[])])for(const type of ['const','var','let','params'])for(const value of Object.values(scope[type]??{}))trim(value?.data??value);
  }
 };
 return true;
}
