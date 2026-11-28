// MPL-2.0. Direct evaluation of strategies/No-Wick-Retest-Backtest.pine.
// Only the pinned trading body qualifies. PineTS still executes every broker
// step and owns fills, margin, equity, commission and same-bar ordering.
function compileNoWick(code,candles,trend,step,mintick=.01){
 const retest=typeof compileNoWickRetest==='function'?compileNoWickRetest(code,candles,trend,step,mintick):null;
 if(retest)return retest;
 if(mintick!==.01)return null;
 if(step>1&&!trend)return null;
 if(typeof pineBodyFingerprint!=='function'||pineBodyFingerprint(code)!=='830fe0431c6ccf70')return null;
 let unsupported=false;
 const input=(name,fallback)=>{
  const line=code.match(new RegExp('\\b'+name+'\\s*=\\s*input\\.\\w+\\(([^\\n]+)'))?.[1];
  const value=line?.match(/^\s*("(?:\\.|[^"\\])*"|true|false|[+-]?(?:\d+(?:\.\d*)?|\.\d+))(?=\s*[,)]|$)/)?.[1];
  if(value==null){unsupported=true;return fallback;}
  return value.startsWith('"')?JSON.parse(value):value==='true'?true:value==='false'?false:Number(value);
 };
 const fast=input('fastEmaLengthInput',20),slow=input('slowEmaLengthInput',50),priceFilter=input('requirePricePositionInput',true);
 const atrLength=input('atrLengthInput',14),tp=input('takeProfitAtrInput',2),sl=input('stopLossAtrInput',1),risk=input('riskAmount',100);
 const tolerance=input('wickToleranceTicksInput',0)*.01,maxLevels=input('maxUntappedLevelsInput',3);
 const longColor=input('longLevelColorInput','#089981'),shortColor=input('shortLevelColorInput','#f23645');
 if(unsupported||(!trend&&fast<1)||slow<1||atrLength<1||maxLevels<1)return null;
 const art={boxes:[],lines:[],labels:[],plans:[]},levels=[];
 let initialized=false,activePlan=null;
 const evaluate=ctx=>{
  const api=ctx.pine.strategy,m=ctx.pine.math,c=candles[ctx.idx];
  if(!initialized){api.any({title:'No-Wick Retest Levels · Backtest',shorttitle:'No-Wick Retests',overlay:true,initial_capital:100000,pyramiding:0,margin_long:1,margin_short:1,process_orders_on_close:true,max_lines_count:500,max_boxes_count:500,max_labels_count:500,calc_bars_count:5000});initialized=true;}
  const atr=ctx.pine.ta.atr(atrLength,'nw-atr');
  const minuteClose=trend?trend[ctx.idx*3]:c.close;
  const fastValue=trend?trend[ctx.idx*3+1]:ctx.pine.ta.ema(ctx.data.close,fast,'nw-fast');
  const slowValue=trend?trend[ctx.idx*3+2]:ctx.pine.ta.ema(ctx.data.close,slow,'nw-slow');
  const bullish=m.__gt(fastValue,slowValue)&&(!priceFilter||m.__gt(minuteClose,fastValue)),bearish=m.__lt(fastValue,slowValue)&&(!priceFilter||m.__lt(minuteClose,fastValue));
  const open=ctx.strategy.position_size!==0;
  if(activePlan){activePlan.end=c.closeTime;if(!open)activePlan=null;}
  let selected=null,distance=NaN;
  for(let i=levels.length-1;i>=0;i--){
   const level=levels[i],tapped=ctx.idx>level.origin&&m.__le(c.low,level.price)&&m.__ge(c.high,level.price);
   if(tapped){
    if(!open&&(level.dir===1?bullish:bearish)&&Number.isFinite(atr)){
     const delta=ctx.pine.math.abs(c.open-level.price);
     if(!Number.isFinite(distance)||m.__lt(delta,distance)){selected=level;distance=delta;}
    }
    levels.splice(i,1);
   }
  }
  if(selected){
   // Pine := assignments apply Context.precision before these values are used
   // for sizing. Preserve that rounding at quantity-step boundaries.
   const stop=ctx.precision(selected.dir===1?c.close-atr*sl:c.close+atr*sl),target=ctx.precision(selected.dir===1?c.close+atr*tp:c.close-atr*tp);
   const points=ctx.pine.math.abs(c.close-stop);
   if(m.__gt(points,.01)){
    const id='NW-'+c.openTime;
    api.entry({id,direction:selected.dir,qty:risk/points});
    api.exit({id:'X-'+id,from_entry:id,stop,limit:target,comment_profit:'TP',comment_loss:'SL'});
    const brokerStop=m.round_to_mintick(stop),brokerTarget=m.round_to_mintick(target);
    activePlan={id:id+'@'+c.openTime,orderId:id,generic:true,session:c.openTime,start:c.openTime,end:c.closeTime,price:c.close,stop:brokerStop,initialStop:brokerStop,target:brokerTarget,zone:selected.dir>0?'BUY':'SELL'};
    art.plans.push(activePlan);
   }
  }
  const upper=m.__lt(c.close,c.open)&&m.__le(c.high-Math.max(c.open,c.close),tolerance);
  const lower=m.__gt(c.close,c.open)&&m.__le(Math.min(c.open,c.close)-c.low,tolerance);
  if(upper||lower){levels.push({origin:ctx.idx,time:c.openTime,price:lower?c.low:c.high,dir:lower?1:-1});if(levels.length>maxLevels)levels.shift();}
  // Only current untouched levels survive; filled brackets/markers come from
  // the complete broker ledger and are never limited by drawing-history inputs.
  art.lines=levels.map(level=>({x1:level.time,x2:c.closeTime,y1:level.price,y2:level.price,color:level.dir===1?longColor:shortColor,width:1,style:'style_solid'}));
 };
 return {kind:'no-wick',evaluate,art};
}
