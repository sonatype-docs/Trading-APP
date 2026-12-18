package com.btcusdt.lab.engine

import com.btcusdt.lab.model.*
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import java.time.LocalDate
import java.time.ZoneOffset

object DojiEngine {
    private data class Bar(val t: Long, val o: Double, val h: Double, val l: Double, val c: Double)
    data class Evaluation(val result: DojiResult, val legs: List<RawTradeLeg>)
    private var cachedArchive: PackedMinuteArchive? = null
    private var cachedMinuteBars: List<Bar> = emptyList()

    private fun archiveBars(a: PackedMinuteArchive, tf: Int): List<Bar> {
        if (tf == 1 && cachedArchive === a && cachedMinuteBars.isNotEmpty()) return cachedMinuteBars
        val out = ArrayList<Bar>(); if (a.size == 0) return out
        val dur = tf * 60_000L; var i = 0
        while (i < a.size) {
            val start = Math.floorDiv(a.openMs[i], dur) * dur; var j = i + 1
            while (j < a.size && a.openMs[j] < start + dur) j++
            out += Bar(start, a.openCents[i]/100.0, a.highCents.slice(i until j).maxOrNull()!!/100.0,
                a.lowCents.slice(i until j).minOrNull()!!/100.0, a.closeCents[j-1]/100.0); i = j
        }
        if (tf == 1) { cachedArchive = a; cachedMinuteBars = out }
        return out
    }

    fun evaluate(a: PackedMinuteArchive, p: DojiPreset): Evaluation {
        val tf = p.i(DojiAxis.SIGNAL_TF); val src = archiveBars(a, tf); val legs = ArrayList<RawTradeLeg>()
        val startMs = LocalDate.parse(p.start).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMs = LocalDate.parse(p.end).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val bodyMax = p.n(DojiAxis.MAX_BODY)/100; val wickMin = p.n(DojiAxis.MIN_WICK)/100
        val step=p.n(DojiAxis.ROUND_STEP); val off=p.n(DojiAxis.ENTRY_OFFSET); val life=p.i(DojiAxis.LIFE)
        val stopDist=p.n(DojiAxis.STOP); val mode=p[DojiAxis.TARGET_MODE]; val rr=p.n(DojiAxis.RR)
        val be=p.n(DojiAxis.BREAKEVEN); val bePlus=p.n(DojiAxis.BE_PLUS); val trailTrig=p.n(DojiAxis.TRAIL_TRIGGER); val trailDist=p.n(DojiAxis.TRAIL_DISTANCE)
        val maxDay=p.i(DojiAxis.MAX_TRADES).coerceAtMost(5); val rearm=p.bool(DojiAxis.REARM); val byMinute=archiveBars(a,1)
        var lastSignal=-1; var setup: Bar?=null; var long=0.0; var short=0.0; var setupBars=0; var entries=0; var day=Long.MIN_VALUE
        var pos: RawTradeLeg?=null; var best=0.0; var stop=0.0; var target:Double?=null
        fun finish(exit: Bar, px: Double, comment: String) { val q=pos ?: return; val pnl=(px-q.entryPrice)*q.size; legs += q.copy(exitMs=exit.t,exitPrice=px,exitId=comment,exitComment=comment,brokerPnl=pnl,slPrice=stop,tpPrice=target); pos=null; best=0.0; stop=0.0; target=null }
        for (b in byMinute) {
            if (b.t < startMs || b.t >= endMs) continue
            val d=b.t/86_400_000L; if (d!=day) { day=d; entries=0 }
            val si=src.indexOfLast { it.t <= b.t }
            if (si>0 && si!=lastSignal) { lastSignal=si; val s=src[si-1]; val r=s.h-s.l; val body=abs(s.c-s.o); val uw=s.h-max(s.o,s.c); val lw=min(s.o,s.c)-s.l; if(r>0 && body<=r*bodyMax && uw>=r*wickMin && lw>=r*wickMin) { setup=s; setupBars=0; long=(floor(s.c/step)+1)*step+off; short=(ceil(s.c/step)-1)*step-off } }
            if (setup!=null && pos==null) { setupBars++; if(setupBars>life) setup=null }
            if (pos==null && setup!=null && entries<maxDay) {
                if (b.h>=long) { pos=RawTradeLeg("DOJI-L-${b.t}",b.t,long,1.0,null,null,null,null,null,slPrice=long-stopDist); stop=long-stopDist; target=if(mode=="RISK_MULTIPLE") long+stopDist*rr else if(mode=="DOJI_WICK" && setup!!.h>long) setup!!.h else null; entries++; setup=null }
                else if (b.l<=short) { pos=RawTradeLeg("DOJI-S-${b.t}",b.t,short,-1.0,null,null,null,null,null,slPrice=short+stopDist); stop=short+stopDist; target=if(mode=="RISK_MULTIPLE") short-stopDist*rr else if(mode=="DOJI_WICK" && setup!!.l<short) setup!!.l else null; entries++; setup=null }
            }
            pos?.let { q -> if(q.size>0) { best=max(best,b.h); if(be>0 && best>=q.entryPrice+be) stop=max(stop,q.entryPrice+bePlus); if(trailTrig>0 && best>=q.entryPrice+trailTrig) stop=max(stop,best-trailDist); if(b.l<=stop) finish(b,stop,"SL/BE") else if(target!=null && b.h>=target!!) finish(b,target!!,"TP") } else { best=if(best==0.0)b.l else min(best,b.l); if(be>0 && best<=q.entryPrice-be) stop=min(stop,q.entryPrice-bePlus); if(trailTrig>0 && best<=q.entryPrice-trailTrig) stop=min(stop,best+trailDist); if(b.h>=stop) finish(b,stop,"SL/BE") else if(target!=null && b.l<=target!!) finish(b,target!!,"TP") } }
        }
        val all = metrics(legs); val result=DojiResult(p,all,all,all,all,legs); return Evaluation(result,legs)
    }
    private fun metrics(legs: List<RawTradeLeg>): DojiMetrics { val closed=legs.filter{it.isClosed}; var net=0.0; var peak=0.0; var dd=0.0; var streak=0; var maxStreak=0; var wins=0; var losses=0; var gp=0.0; var gl=0.0; for(l in closed){ val x=l.brokerPnl!!; net+=x; peak=max(peak,net); dd=max(dd,peak-net); if(x>0){wins++;gp+=x;streak=0}else if(x<0){losses++;gl-=x;streak++;maxStreak=max(maxStreak,streak)} }; return DojiMetrics(closed.size,wins,losses,net,dd,maxStreak,gp,gl) }
}
