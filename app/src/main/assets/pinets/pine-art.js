// Capture the geometry left by the script after each group of chart bars.
// The broker and the compiled strategy receive the same context and bar order.
function observePineArt(engine, candles, source) {
  const boxes=new Map(), lines=new Map(), labels=new Map(), plans=new Map();
  const genericBrackets=new Map();let capturedClosed=0;
  const enabled=/\b(?:box|label|line)\s*\.\s*new\s*\(/.test(source);
  const strategy=/\bstrategy\s*\(/.test(source);
  if (!enabled&&!strategy) return ()=>null;
  const tokyo=source.includes('TLF ') && source.includes('A shifted entry');
  const readTime=(x,loc)=>loc==='bt'||loc==='bar_time'?x:candles[x]?.openTime;
  function snapshot(plots, name, map, xKeys){
    for(const key of ['__'+name+'__','__'+name+'_overlay__']){
      const list=plots[key]?.data?.at(-1)?.value??[];
      for(const obj of list){
        if(obj._deleted) continue;
        const converted={...obj};
        for(const k of xKeys) converted[k]=readTime(obj[k],obj.xloc);
        if(xKeys.every(k=>Number.isFinite(converted[k])))map.set(obj.id,converted);
      }
    }
  }
  function recordOrders(ctx){
    const candle=candles[ctx.idx];
    if(!tokyo){
      for(const order of ctx.strategy?.pending_orders??[]){
        if(order.status!=='pending'||order.category!=='exit'||!order.from_entry)continue;
        const prior=genericBrackets.get(order.from_entry)??{};
        if(Number.isFinite(order.stop)){prior.initialStop??=order.stop;prior.managedStop=order.stop;}
        if(Number.isFinite(order.limit))prior.target=order.limit;
        genericBrackets.set(order.from_entry,prior);
      }
      const closed=ctx.strategy?.closedtrades??[],newClosed=closed.slice(capturedClosed);capturedClosed=closed.length;
      for(const trade of [...newClosed,...(ctx.strategy?.opentrades??[])]){
        const id=trade.entry_id+'@'+trade.entry_time;
        const p=plans.get(id)??{id,orderId:trade.entry_id,generic:true,session:trade.entry_time,start:trade.entry_time,price:trade.entry_price,zone:trade.size>=0?'BUY':'SELL'};
        p.end=trade.exit_time??candle.closeTime;
        const known=genericBrackets.get(trade.entry_id);
        if(known){p.initialStop??=known.initialStop;p.stop=p.initialStop;p.target=known.target;p.managedStop=known.managedStop;}
        for(const bracket of ctx.strategy?.pending_orders??[]){
          if(bracket.status!=='pending'||bracket.category!=='exit'||bracket.from_entry&&bracket.from_entry!==trade.entry_id)continue;
          if(Number.isFinite(bracket.stop)){p.initialStop??=bracket.stop;p.stop=p.initialStop;}
          if(Number.isFinite(bracket.limit))p.target=bracket.limit;
        }
        plans.set(id,p);
      }
      for(const trade of newClosed)genericBrackets.delete(trade.entry_id);
      return;
    }
    for(const order of ctx.strategy?.pending_orders??[]){
      if(order.status!=='pending'||order.category!=='entry'||!Number.isFinite(order.limit))continue;
      const m=/^TL-(\d{13})-([ABCD])$/.exec(order.id);
      if(!m)continue;
      const p=plans.get(order.id)??{id:order.id,session:+m[1],zone:m[2],start:candle.closeTime,price:order.limit};
      p.end=Math.min(candle.closeTime+(candle.closeTime-candle.openTime),candles.at(-1).closeTime);
      const bracket=ctx.strategy.pending_orders.find(o=>o.from_entry===order.id&&o.category==='exit'&&o.id==='X-'+order.id);
      if(Number.isFinite(bracket?.stop)){p.stop=bracket.stop;p.initialStop??=bracket.stop;}
      if(Number.isFinite(bracket?.limit))p.target=bracket.limit;
      plans.set(order.id,p);
    }
    for(const bracket of ctx.strategy?.pending_orders??[]){
      if(bracket.status!=='pending'||bracket.category!=='exit'||!bracket.from_entry)continue;
      const p=plans.get(bracket.from_entry);if(!p)continue;
      if(bracket.id?.startsWith('P-')){if(Number.isFinite(bracket.limit))p.partialTarget=bracket.limit;continue;}
      if(Number.isFinite(bracket.stop)){p.stop=bracket.stop;p.initialStop??=bracket.stop;}
      if(Number.isFinite(bracket.limit))p.target=bracket.limit;
    }
  }
  const execute=engine._executeIterations,serializers=new WeakMap();
  engine._executeIterations=async function(ctx,fn,start,end){
    let boundary=end;
    const installed=new WeakSet();
    const observe=async context=>{
      const value=await fn(context);
      if(strategy)recordOrders(context);
      // Geometry is consumed once per capture chunk. Serializing every object
      // on every minute duplicated the same drawing state millions of times.
      if(engine.archiveFastDrawings)for(const helper of context._drawingHelpers){
        if(!helper.syncToPlot||installed.has(helper))continue;
        const sync=serializers.get(helper)??helper.syncToPlot.bind(helper);serializers.set(helper,sync);installed.add(helper);
        helper.syncToPlot=()=>{if(context.idx===boundary-1)sync();};
      }
      return value;
    };
    for(let i=start;i<end;i+=240){
      boundary=Math.min(end,i+240);
      await execute.call(this,ctx,observe,i,boundary);
      snapshot(ctx.plots,'boxes',boxes,['left','right']);
      snapshot(ctx.plots,'lines',lines,['x1','x2']);
      snapshot(ctx.plots,'labels',labels,['x']);
      if(engine.archiveFastDrawings){
        // These are output histories, never the strategy's input series.
        for(const [key,plot] of Object.entries(ctx.plots))if(key.startsWith('__')&&plot.data?.length>2)plot.data.splice(0,plot.data.length-2);
        if(Array.isArray(ctx.result)&&ctx.result.length>2)ctx.result.splice(0,ctx.result.length-2);
      }
    }
  };
  return ()=>({boxes:[...boxes.values()],lines:[...lines.values()],labels:[...labels.values()],plans:[...plans.values()]});
}
