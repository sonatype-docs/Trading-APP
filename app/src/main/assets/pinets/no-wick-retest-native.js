// MPL-2.0. Direct evaluation of the pinned exact-retest Pine source.
// PineTS remains the broker for pending limits, OCA, fills and equity.
function compileNoWickRetest(code,candles,trend,step,mintick=.01){
 const canonical=code.replace(/initial_capital\s*=\s*[\d.]+/,'initial_capital=100000').replace(/commission_value\s*=\s*[\d.]+/,'commission_value=0').replace(/slippage\s*=\s*\d+/,'slippage=0');
 const fingerprint=pineBodyFingerprint(canonical),scheduled=fingerprint==='fb1cfb81249d93ce';
 if(step>1&&!trend||!scheduled&&fingerprint!=='5ecc07a02e8ab49f')return null;
 let unsupported=false;
 const input=name=>{const value=code.match(new RegExp('\\b'+name+'\\s*=\\s*input\\.\\w+\\(\\s*("[^"\\n]*"|true|false|[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))(?=\\s*[,)]|$)'))?.[1];if(value==null){unsupported=true;return 0;}return value.startsWith('"')?JSON.parse(value):value==='true'?true:value==='false'?false:Number(value);};
 const entryMode=input('entryMode'),tolerance=input('wickToleranceTicksInput')*mintick,maxLevels=input('maxUntappedLevelsInput');
 const trendOn=input('trendFilterOn'),fast=input('fastEmaLengthInput'),slow=input('slowEmaLengthInput'),priceFilter=input('requirePricePositionInput');
 const directionOn=input('directionFilterOn'),directionLength=input('directionLength'),show=input('showAverages'),showLevels=input('showLevels');
 const atrLength=input('atrLengthInput'),tp=input('takeProfitAtrInput'),sl=input('stopLossAtrInput'),risk=input('riskAmount');
 const beOn=input('breakEvenOn'),beR=input('breakEvenR'),dailyMax=input('dailyMaxTrades'),timezone=input('dailyTimezone');
 if(unsupported||!['Tap level','Retest candle close'].includes(entryMode)||![fast,slow,directionLength,atrLength,maxLevels].every(v=>Number.isInteger(v)&&v>0)||!['Asia/Kolkata','UTC'].includes(timezone))return null;
 const sessionOn=scheduled?input('sessionOn'):false,hours=scheduled?input('tradeHours'):'0000-0000',weekdays=scheduled?input('tradeDays'):'1234567',levelsOnly=scheduled?input('sessionLevelsOnly'):false;
 const from=scheduled?input('studyFrom'):0,through=scheduled?input('studyThrough'):Infinity,closeEnd=scheduled?input('closeAtStudyEnd'):false;
 const declared=(key,fallback)=>Number(code.match(new RegExp('\\b'+key+'\\s*=\\s*([0-9.]+)'))?.[1]??fallback);
 const capital=declared('initial_capital',100000),commission=declared('commission_value',0),slippage=declared('slippage',0);
 if(sessionOn&&30%step!==0)throw Error('Exact IST session boundaries require an aligned chart timeframe');
 if(unsupported||!/^\d{4}-\d{4}$/.test(hours))return null;
 const startHour=Number(hours.slice(0,2))*60+Number(hours.slice(2,4)),endHour=Number(hours.slice(5,7))*60+Number(hours.slice(7,9));
 const allowedAt=stamp=>{if(!sessionOn)return true;const date=new Date(stamp+(timezone==='Asia/Kolkata'?19800000:0)),minute=date.getUTCHours()*60+date.getUTCMinutes();return stamp>=from&&stamp<through&&weekdays.includes(String(date.getUTCDay()+1))&&(startHour<endHour?minute>=startHour&&minute<endHour:minute>=startHour||minute<endHour);};
 const art={boxes:[],lines:[],labels:[],plans:[]},levels=[];
 const plotSeries=[];
 if(show&&trendOn)plotSeries.push({title:'1m Fast EMA',color:'#2962ff',values:new Float64Array(candles.length).fill(NaN),which:0},{title:'1m Slow EMA',color:'#ff9800',values:new Float64Array(candles.length).fill(NaN),which:1});
 if(show&&directionOn)plotSeries.push({title:'Chart Direction EMA',color:'#ab47bc',width:2,values:new Float64Array(candles.length).fill(NaN),which:2});
 let initialized=false,activeId='',activeStop=NaN,activeTarget=NaN,locked=false,counted=0,tradesToday=0,previousDay;
 const offset=timezone==='Asia/Kolkata'?19800000:0;
 const evaluate=ctx=>{
  const api=ctx.pine.strategy,m=ctx.pine.math,c=candles[ctx.idx];
  if(!initialized){api.any({title:'No-Wick Retest Levels · Backtest',shorttitle:'No-Wick Retests',overlay:true,initial_capital:capital,commission_type:"percent",commission_value:commission,slippage,pyramiding:0,margin_long:1,margin_short:1,process_orders_on_close:true,calc_on_order_fills:false,max_lines_count:500,max_labels_count:500});initialized=true;}
  const s=ctx.strategy,entryWindow=entryMode==='Tap level'?allowedAt(c.closeTime+1):allowedAt(c.openTime)&&allowedAt(c.closeTime+1);
  const fastValue=trend?trend[ctx.idx*3+1]:ctx.pine.ta.ema(ctx.data.close,fast,'nw2-fast');
  const slowValue=trend?trend[ctx.idx*3+2]:ctx.pine.ta.ema(ctx.data.close,slow,'nw2-slow');
  const minuteClose=trend?trend[ctx.idx*3]:c.close,directionEma=ctx.pine.ta.ema(ctx.data.close,directionLength,'nw2-direction'),atr=ctx.pine.ta.atr(atrLength,'nw2-atr');
  const longAllowed=(!trendOn||m.__gt(fastValue,slowValue)&&(!priceFilter||m.__gt(minuteClose,fastValue)))&&(!directionOn||m.__gt(c.close,directionEma));
  const shortAllowed=(!trendOn||m.__lt(fastValue,slowValue)&&(!priceFilter||m.__lt(minuteClose,fastValue)))&&(!directionOn||m.__lt(c.close,directionEma));
  for(const plot of plotSeries)plot.values[ctx.idx]=[fastValue,slowValue,directionEma][plot.which];
  const day=Math.floor((c.openTime+offset)/86400000),nextDay=Math.floor((c.closeTime+offset)/86400000);
  if(day!==previousDay){tradesToday=0;previousDay=day;}
  const total=s.closedtrades.length+s.opentrades.length;tradesToday+=total-counted;counted=total;
  const open=s.opentrades[0];
  if(open){
   if(open.entry_id!==activeId){activeId=open.entry_id;locked=false;const level=levels.find(l=>l.id===activeId);if(level){activeStop=level.stop;activeTarget=level.target;}}
   const initialRisk=m.abs(open.entry_price-activeStop);
   if(beOn&&!locked&&open.entry_bar_index<ctx.idx&&m.__gt(initialRisk,0)&&(s.position_size>0?m.__ge(c.high,open.entry_price+initialRisk*beR):m.__le(c.low,open.entry_price-initialRisk*beR)))locked=true;
   api.exit({id:'X-'+activeId,from_entry:activeId,stop:locked?open.entry_price:activeStop,limit:activeTarget,comment_profit:'TP',comment_loss:locked?'BE':'SL'});
  }else{activeId='';locked=false;}
  const last=s.closedtrades.at(-1),closedId=last?.exit_bar_index===ctx.idx?last.entry_id:'';
  const cancel=level=>{api.cancel(level.id);if(level.id!==activeId)api.cancel('X-'+level.id);};
  let closeCandidate=null,closeDistance=NaN;
  for(let i=levels.length-1;i>=0;i--){const level=levels[i];if(level.id===activeId||level.id===closedId||ctx.idx>level.origin&&m.__le(c.low,level.price)&&m.__ge(c.high,level.price)){
   if(entryWindow&&entryMode==='Retest candle close'&&level.id!==activeId&&level.id!==closedId&&s.position_size===0&&!closedId&&(dailyMax===0||tradesToday<dailyMax)&&Number.isFinite(atr)){
    const allowed=level.dir===1?longAllowed:shortAllowed,distance=m.abs(c.open-level.price);
    if(allowed&&(!Number.isFinite(closeDistance)||m.__lt(distance,closeDistance))){closeCandidate=level;closeDistance=distance;}
   }
   cancel(level);levels.splice(i,1);
  }}
  if(closeCandidate&&s.position_size===0&&!closedId){
   const stop=m.round_to_mintick(c.close-closeCandidate.dir*atr*sl),target=m.round_to_mintick(c.close+closeCandidate.dir*atr*tp),points=m.abs(c.close-stop);
   if(m.__gt(points,mintick)){
    activeId=closeCandidate.id;activeStop=stop;activeTarget=target;locked=false;
    api.entry({id:activeId,direction:closeCandidate.dir,qty:risk/points});
    api.exit({id:'X-'+activeId,from_entry:activeId,stop,limit:target,comment_profit:'TP',comment_loss:'SL'});
   }
  }
  const buy=m.__gt(c.close,c.open)&&m.__le(Math.min(c.open,c.close)-c.low,tolerance),sell=m.__lt(c.close,c.open)&&m.__le(c.high-Math.max(c.open,c.close),tolerance);
  if((buy||sell)&&(!levelsOnly||entryWindow)){levels.push({id:'NW-'+c.openTime,time:c.openTime,origin:ctx.idx,price:buy?c.low:c.high,dir:buy?1:-1,stop:NaN,target:NaN});if(levels.length>maxLevels)cancel(levels.shift());}
  const dailyRoom=entryWindow&&(dailyMax===0||nextDay!==day||tradesToday<dailyMax);
  for(const level of levels){
   const allowed=entryMode==='Tap level'&&s.position_size===0&&!closeCandidate&&!closedId&&dailyRoom&&(level.dir===1?longAllowed&&m.__gt(c.close,level.price):shortAllowed&&m.__lt(c.close,level.price));
   if(allowed&&Number.isFinite(atr)){
    if(!Number.isFinite(level.stop)){level.stop=m.round_to_mintick(level.price-level.dir*atr*sl);level.target=m.round_to_mintick(level.price+level.dir*atr*tp);}
    const points=m.abs(level.price-level.stop);
    if(m.__gt(points,mintick)){
     api.entry({id:level.id,direction:level.dir,qty:risk/points,limit:level.price,oca_name:'NW-FIRST-RETEST',oca_type:'cancel'});
     api.exit({id:'X-'+level.id,from_entry:level.id,stop:level.stop,limit:level.target,comment_profit:'TP',comment_loss:'SL'});
    }
   }else cancel(level);
  }
  if(sessionOn&&closeEnd&&c.closeTime>=through-1){api.cancel_all();if(s.position_size!==0)api.close_all({comment:"Study end close",immediately:true});}
  art.lines=showLevels?levels.map(l=>({x1:l.time,x2:c.closeTime,y1:l.price,y2:l.price,extend:'right',color:l.dir===1?'#089981':'#f23645',width:1})):[];
 };
 return {kind:'no-wick',evaluate,art,plotSeries};
}
