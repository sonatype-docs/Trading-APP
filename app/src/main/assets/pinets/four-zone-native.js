// This Source Code Form is subject to the terms of the Mozilla Public License,
// v. 2.0. https://mozilla.org/MPL/2.0/
// Derived from strategies/Tokyo-London-Four-Zone.pine.
// Direct evaluation of the bundled four-zone strategy. Orders still go through
// PineTS's original broker, including OCA, margin, commission and fill ordering.
function compileFourZone(code,approved,candles,step){
 if(typeof pineBodySignature!=='function'||!approved||pineBodySignature(code)!==pineBodySignature(approved))return null;
 // A changed file on disk must not silently approve different trading logic.
 const fingerprint=pineBodyFingerprint(code),partialPreset=['b3d0de8f823769b9','86b41eef88b878f6'].includes(fingerprint);
 if(!partialPreset&&!['e848b326f531a1af','e8e5429ad72d31a2'].includes(fingerprint))return null;
 let unsupportedInput=false;
 const input=(name,fallback)=>{
  const line=code.match(new RegExp('\\b'+name+'\\s*=\\s*input\\.\\w+\\(([^\\n]+)'))?.[1];
  const value=line?.match(/^\s*("(?:\\.|[^"\\])*"|true|false|[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?)(?=\s*[,)]|$)/)?.[1];
  if(value==null){if(line)unsupportedInput=true;return fallback;}
  return value.startsWith('"')?JSON.parse(value):value==='true'?true:value==='false'?false:Number(value);
 };
 if(input('tz','GMT+1')!=='GMT+1'||input('tokyo','0000-0600')!=='0000-0600'||input('london','0800-1700')!=='0800-1700')return null;
 const date=name=>{
  const text=code.match(new RegExp('\\b'+name+'\\s*=\\s*input\\.time\\(timestamp\\("([^"]+)"'))?.[1];
  return text?Date.parse(text):NaN;
 };
 const from=date('fromDate'),to=date('toDate');if(!Number.isFinite(from)||!Number.isFinite(to))return null;
 const fibs=name=>{
  const text=code.match(new RegExp('array<float>\\s+'+name+'\\s*=\\s*array\\.from\\(([^)]+)\\)'))?.[1];
  const values=text?.split(',').map(Number);
  return values?.length===4&&values.every(Number.isFinite)?values:null;
 };
 const ef=fibs('entryFibs'),sf=fibs('stopFibs'),tf=fibs('targetFibs');if(!ef||!sf||!tf)return null;
 const risk=input('riskAmount',100),buffer=input('buffer',0),pv=input('valueOverride',0),qs=input('qtyOverride',0);
 const pointValue=pv>0?pv:1,qtyStep=qs>0?qs:.00001;
 const beOn=input('breakEvenOn',true),beR=input('breakEvenR',1.5),conservative=input('conservative',true),closeAtExpiry=input('closeAtExpiry',false);
 const fridayFlat=input('fridayFlat',false);
 if(fridayFlat&&(step>=1440||30%step!==0))throw Error('Friday midnight IST cutoff requires an aligned intraday timeframe: 1, 2, 3, 5, 10, 15 or 30 minutes.');
 const sessions=input('sessionsOn',true),fibOn=input('fibOn',true),labelsOn=input('labelsOn',true),days=String(input('days','23456'));
 const alpha=value=>Math.round(Math.max(0,Math.min(100,100-value))*2.55).toString(16).padStart(2,'0');
 const sessionAlpha=alpha(input('sessionTransp',94)),zoneAlpha=alpha(input('zoneTransp',88));
 if(unsupportedInput)return null;
 const art={boxes:[],lines:[],labels:[],plans:[]},entries=[],stops=[],targets=[],initialQty=[],partialDone=new Set(),active=[false,false,false,false];
 const colors={Tokyo:'#a78bfa',Gap:'#f59e0b',London:'#22d3ee'};
 const letter=i=>'ABCD'[i],zone=id=>Math.max(0,'ABCD'.indexOf(id.slice(-1)));
 let initialized=false,setupId,opensAt,expiresAt,armed=false,processedClosed=0,openId='',beLocked=false;
 let cycle,th,tl,gh,gl,tc,gc,complete=false,bad=false,locked=false,tokyoBox,gapBox,londonBox;
 function box(session,left,right,high,low){
  const b={left,right,top:high,bottom:low,border_color:colors[session],bgcolor:colors[session]+sessionAlpha};
  art.boxes.push(b);return b;
 }
 const cancel=(api,id)=>{for(let i=0;i<4;i++){const key='TL-'+id+'-'+letter(i);api.cancel(key);api.cancel('X-'+key);if(partialPreset)api.cancel('P-'+key);}};
 const evaluate=ctx=>{
  const api=ctx.pine.strategy,c=candles[ctx.idx],time=c.openTime,closeTime=c.closeTime;
  const round=n=>ctx.pine.math.round_to_mintick(n);
  if(!initialized){
   api.any({title:'Tokyo-London Fibonacci | Four Zone P05',overlay:true,initial_capital:100000,default_qty_type:'fixed',default_qty_value:1,pyramiding:1,close_entries_rule:'ANY',margin_long:1,margin_short:1,commission_type:'percent',commission_value:.001,slippage:10,use_bar_magnifier:false,calc_on_every_tick:false,calc_on_order_fills:false,process_orders_on_close:false,max_lines_count:500,max_boxes_count:500,max_labels_count:500});
   initialized=true;
  }
  const state=ctx.strategy,position=state.position_size,open=position!==0?api.opentrades():null;
  const ts=Math.floor((time+3600000)/86400000)*86400000-3600000,te=ts+21600000,lock=ts+28800000,londonEnd=ts+61200000,next=ts+86400000;
  if(open&&Number(open)>0){
   const id=open.entry_id(0),z=zone(id);
   if(id!==openId){openId=id;beLocked=false;active[z]=false;}
   const fill=open.entry_price(0),initialRisk=Math.abs(fill-stops[z]);
   if(beOn&&!beLocked&&open.entry_bar_index(0)<ctx.idx&&initialRisk>0&&
    (position>0?c.high>=fill+initialRisk*(partialPreset?(z===1?1:1.5):beR):c.low<=fill-initialRisk*(partialPreset?(z===1?1:1.5):beR)))beLocked=true;
  }else{openId='';beLocked=false;}
  if(state.closedtrades.length>processedClosed){
   for(let i=processedClosed;i<state.closedtrades.length;i++){
    const closed=state.closedtrades[i],id=closed.entry_id;if(partialPreset&&closed.exit_id==='P-'+id)partialDone.add(id);if(id.includes('TL-'+setupId+'-'))active[zone(id)]=false;
   }
   processedClosed=state.closedtrades.length;
  }
  if(cycle!==ts){
   cycle=ts;th=tl=gh=gl=undefined;tc=ts;gc=te;complete=false;bad=step>=1440;locked=false;
   tokyoBox=gapBox=londonBox=null;
  }
  if(time<te&&closeTime>ts&&(time<ts||closeTime>te)||time<lock&&closeTime>te&&(time<te||closeTime>lock))bad=true;
  if(time>=ts&&time<te&&closeTime<=te){
   if(time!==tc)bad=true;tc=closeTime;th=th==null?c.high:Math.max(th,c.high);tl=tl==null?c.low:Math.min(tl,c.low);
   if(sessions){tokyoBox??=box('Tokyo',ts,closeTime,th,tl);Object.assign(tokyoBox,{right:closeTime,top:th,bottom:tl});}
   if(closeTime===te)complete=!bad&&tc===te;
  }
  if(time>=te&&time<lock&&closeTime<=lock){
   if(time!==gc)bad=true;gc=closeTime;gh=gh==null?c.high:Math.max(gh,c.high);gl=gl==null?c.low:Math.min(gl,c.low);
   if(sessions){gapBox??=box('Gap',te,closeTime,gh,gl);Object.assign(gapBox,{right:closeTime,top:gh,bottom:gl});}
  }
  if(!locked&&closeTime>=lock){
   locked=true;
   if(position!==0)api.close_all({comment:'12:30 IST new-zone close',immediately:true,alert_message:'TLF NEW ZONE CLOSE'});
   if(setupId!=null)cancel(api,setupId);
   armed=false;active.fill(false);
   const weekday=new Date(ts+3600000).getUTCDay()+1;
   if(days.includes(String(weekday))&&lock>=from&&lock<=to&&step<1440&&!bad&&complete&&gc===lock&&gh>gl){
    setupId=ts;opensAt=lock;expiresAt=next;
    for(let z=0;z<4;z++){
     const dir=z<2?1:-1,price=f=>round(gl+(gh-gl)*f),e=price(ef[z])+dir*buffer,s=price(sf[z])-dir*buffer,t=price(tf[z]);
     entries[z]=round(e);stops[z]=round(s);targets[z]=t;active[z]=dir*(e-s)>0&&dir*(t-e)>0;
     if(fibOn){
      const color=dir===1?'#10b981':'#14b8a6',rawE=price(ef[z]),rawS=price(sf[z]);
      art.boxes.push({left:lock,right:next,top:Math.max(rawE,rawS),bottom:Math.min(rawE,rawS),border_color:color,bgcolor:color+zoneAlpha});
      for(const [value,ink,style,width]of [[entries[z],color,'style_solid',2],[stops[z],'#ef4444','style_dashed',1],[t,'#38bdf8','style_dotted',1]])art.lines.push({x1:lock,x2:next,y1:value,y2:value,color:ink,style,width});
      if(labelsOn)art.labels.push({x:lock,y:entries[z],text:letter(z)+(dir===1?' BUY':' SELL')+'\nE '+entries[z].toFixed(2)+' · SL '+stops[z].toFixed(2)+'\nTP '+t.toFixed(2)});
     }
    }
    armed=true;
   }
  }
  if(time>=lock&&time<londonEnd&&sessions){
   londonBox??=box('London',lock,Math.min(closeTime,londonEnd),c.high,c.low);
   Object.assign(londonBox,{right:Math.min(closeTime,londonEnd),top:Math.max(londonBox.top,c.high),bottom:Math.min(londonBox.bottom,c.low)});
  }
  const fridayCutoff=new Date(lock+19800000).getUTCDay()===5?(Math.floor((lock+19800000)/86400000)+1)*86400000-19800000:Infinity;
  if(fridayFlat&&closeTime>=fridayCutoff&&(armed||position!==0)){
   if(time>=fridayCutoff)throw Error('Missing Friday midnight boundary candle; cannot verify a flat weekend.');
   if(setupId!=null)cancel(api,setupId);
   if(position!==0)api.close_all({comment:'Friday midnight IST close',immediately:true,alert_message:'TLF FRIDAY FLAT'});
   armed=false;active.fill(false);return;
  }
  if(armed&&closeTime>=expiresAt){
   cancel(api,setupId);
   if(closeAtExpiry&&position!==0)api.close_all({comment:'04:30 IST time close',immediately:true,alert_message:'TLF 04:30 CLOSE'});
   armed=false;active.fill(false);
  }
  if(armed&&position===0&&closeTime>=opensAt&&closeTime<expiresAt)for(let z=0;z<4;z++)if(active[z]){
   const dir=z<2?1:-1,e=entries[z],s=stops[z],t=targets[z],perUnit=Math.abs(e-s)*pointValue;
   const qty=perUnit>0&&risk>0?Math.floor((risk/perUnit)/qtyStep+1e-10)*qtyStep:0;
   if(qty>=qtyStep){
    initialQty[z]=qty;
    const id='TL-'+setupId+'-'+letter(z),returnSide=dir===1?c.close<e:c.close>e;
    api.entry({id,direction:dir,qty,limit:e,stop:returnSide?e:NaN,oca_name:'OCA-'+setupId,oca_type:'cancel',comment:letter(z)+(dir===1?' LONG':' SHORT'),alert_message:'TLF ENTRY '+id});
    api.exit({id:'X-'+id,from_entry:id,...(partialPreset&&z===0?{qty:initialQty[z]-Math.floor(initialQty[z]*.5/qtyStep+1e-10)*qtyStep,oca_name:'RUN-'+id}:{}),stop:s,limit:conservative?NaN:t,comment_loss:'SL',comment_profit:'TP',alert_loss:'TLF SL '+id,alert_profit:'TLF TP '+id});
    if(partialPreset&&z===0)api.exit({id:'P-'+id,from_entry:id,oca_name:'PART-'+id,qty:Math.floor(initialQty[z]*.5/qtyStep+1e-10)*qtyStep,stop:s,comment_loss:'SL',comment_profit:'PARTIAL'});
   }
  }
  if(open&&Number(open)>0){
   const id=open.entry_id(0),z=zone(id);
   api.exit({id:'X-'+id,from_entry:id,...(partialPreset&&z===0?{qty:initialQty[z]-Math.floor(initialQty[z]*.5/qtyStep+1e-10)*qtyStep,oca_name:'RUN-'+id}:{}),stop:beOn&&beLocked?open.entry_price(0):stops[z],limit:targets[z],comment_loss:beOn&&beLocked?'BE':'SL',comment_profit:'TP',alert_loss:(beOn&&beLocked?'TLF BE ':'TLF SL ')+id,alert_profit:'TLF TP '+id});
   if(partialPreset&&z===0&&!partialDone.has(id)&&Math.abs(position)>initialQty[z]-Math.floor(initialQty[z]*.5/qtyStep+1e-10)*qtyStep+.000001){
    const fill=open.entry_price(0),stop=beOn&&beLocked?fill:stops[z];
    api.exit({id:'P-'+id,from_entry:id,oca_name:'PART-'+id,qty:Math.floor(initialQty[z]*.5/qtyStep+1e-10)*qtyStep,stop,limit:fill+Math.abs(fill-stops[z]),comment_loss:beLocked?'BE':'SL',comment_profit:'PARTIAL'});
   }
  }
 };
 return {evaluate,art};
}
