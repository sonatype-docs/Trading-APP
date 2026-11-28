// BTCUSDT price fields in the intrabar archive are integer cents, UTC aligned.
// Only the broker traverses the intrabars. The script still sees one chart bar.
function makeMagnifier(packed, origin, milliseconds, chartStep) {
  const chunks = Array.isArray(packed) ? packed : [{start:origin,end:origin+packed.length/4*milliseconds,values:packed}];
  let chunkIndex=0;
  return function replay(context, begin, openRisk, applyPrevious, orders, finalize) {
    const columns = context.data;
    const last = columns.close.data.length - 1;
    const fields = ['open','high','low','close','openTime','closeTime'];
    const parent = fields.map(k=>columns[k].data[last]);
    while(chunkIndex<chunks.length-1 && chunks[chunkIndex].end<=parent[4])chunkIndex++;
    const chunk=chunks[chunkIndex], packed=chunk.values;
    const offset = (parent[4]-chunk.start)/milliseconds, count = chartStep*60000/milliseconds;
    if (!Number.isInteger(offset) || offset<0 || (offset+count)*4>packed.length)
      throw Error('Intrabar coverage is missing for '+new Date(parent[4]).toISOString());
    // pine-execute validates every packed bucket and its aggregate before the
    // broker starts.  Do not repeat that 15.8m-row validation inside replay.
    // While flat, a minute whose range cannot touch any resting entry has the
    // same broker result as the parent candle, so take the ordinary one-pass
    // route.  Once an entry can fill (or a position is open), retain the full
    // verified 10-second path and all same-minute stop/target behavior.
    const strategy=context.strategy;
    if(strategy?.position_size===0){
      const high=parent[1],low=parent[2];
      const actionable=(strategy.pending_orders??[]).some(order=>{
        if(order.status!=='pending'||(order.category??'entry')!=='entry'||order.bar>=context.idx)return false;
        if(order.type==='market')return true;
        const direction=order.direction==='long'||order.direction===1?1:-1;
        const limit=Number.isFinite(order.limit)&&(direction===1?low<=order.limit:high>=order.limit);
        const stop=Number.isFinite(order.stop)&&(direction===1?high>=order.stop:low<=order.stop);
        return limit||stop;
      });
      if(!actionable){begin(context);openRisk(context);applyPrevious(context);orders(context);finalize(context);return;}
    }
    let first = true;
    try {
      for (let i=0;i<count;i++) {
        const at=(offset+i)*4;
        if (!packed[at]) continue;
        for(let j=0;j<4;j++) columns[fields[j]].data[last]=packed[at+j]/100;
        columns.openTime.data[last]=parent[4]+i*milliseconds;
        columns.closeTime.data[last]=columns.openTime.data[last]+milliseconds;
        begin(context);
        if(first){openRisk(context);applyPrevious(context);first=false;}
        orders(context);
        finalize(context);
        for(const trade of context.strategy.opentrades) {
          trade._intrabarEntry=undefined;
          trade._openAt=undefined;
        }
        for(const record of context.strategy._ledger_entries??[]) record._openAt=undefined;
      }
      if(first)throw Error('Empty intrabar sequence for '+new Date(parent[4]).toISOString());
    } finally {fields.forEach((k,j)=>{columns[k].data[last]=parent[j];});}
  };
}
