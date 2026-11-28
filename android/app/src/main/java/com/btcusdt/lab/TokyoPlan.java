package com.btcusdt.lab;
import java.time.*;
// Standard bundled Tokyo/London schedule: 23:00–05:00 UTC Tokyo, 05:00–07:00 gap.
// Input rows are CLOSED Binance M1 candles: timestamp, O, H, L, C, close timestamp.
final class TokyoPlan {
 static final long MINUTE=60000L;
 static long formation(long now){return Instant.ofEpochMilli(now).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().atTime(12,30).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();}
 static boolean weekday(long time){int day=Instant.ofEpochMilli(time).atZone(ZoneId.of("Asia/Kolkata")).getDayOfWeek().getValue();return day<=5;}
 static long nextFormation(long now){long next=formation(now);if(next<=now)next+=86400000L;while(!weekday(next))next+=86400000L;return next;}
 static long expiry(long formed,int minutes,boolean fridayFlat){long normal=formed+minutes*MINUTE;return fridayFlat&&Instant.ofEpochMilli(formed).atZone(ZoneId.of("Asia/Kolkata")).getDayOfWeek()==DayOfWeek.FRIDAY?Math.min(normal,formed+690*MINUTE):normal;}
 static long activeFormation(long now,int minutes){return activeFormation(now,minutes,true);}
 static long activeFormation(long now,int minutes,boolean fridayFlat){long formed=formation(now);if(formed>now)formed-=86400000L;return weekday(formed)&&now<expiry(formed,minutes,fridayFlat)?formed:-1;}
 static long nextWeekendCutoff(long now){ZonedDateTime local=Instant.ofEpochMilli(now).atZone(ZoneId.of("Asia/Kolkata"));ZonedDateTime next=local.toLocalDate().atStartOfDay(local.getZone());while(next.getDayOfWeek()!=DayOfWeek.SATURDAY||next.toInstant().toEpochMilli()<=now)next=next.plusDays(1);return next.toInstant().toEpochMilli();}
 static double[] gap(double[][] rows,long formed){
  if(!weekday(formed)||rows.length!=480)throw new IllegalArgumentException("A complete weekday Tokyo + gap session is required (480 closed M1 candles)");
  long start=formed-480*MINUTE;double lo=Double.POSITIVE_INFINITY,hi=0,close=0;
  for(int i=0;i<480;i++){
   double[] r=rows[i];long time=start+i*MINUTE;
   if(r.length!=6||r[0]!=time||r[5]!=time+MINUTE-1)throw new IllegalArgumentException("Incomplete or discontinuous session candles");
   for(double value:r)if(!Double.isFinite(value))throw new IllegalArgumentException("Non-finite candle");
   if(!(r[3]>0&&r[3]<=Math.min(r[1],r[4])&&r[2]>=Math.max(r[1],r[4])))throw new IllegalArgumentException("Invalid session OHLC");
   if(i>=360){lo=Math.min(lo,r[3]);hi=Math.max(hi,r[2]);close=r[4];}
  }
  if(!(hi>lo))throw new IllegalArgumentException("No tradeable gap range");return new double[]{lo,hi,(close-lo)/(hi-lo)};
 }
 // Match the bundled PineTS arithmetic precision and its near-half tick threshold.
 static double precision(double value){return Math.abs(value)*1e10<9007199254740992d?Math.floor(value*1e10+.5)/1e10:value;}
 static double tick(double value){
  java.math.BigDecimal units=new java.math.BigDecimal(Math.abs(value)).multiply(java.math.BigDecimal.valueOf(100));
  java.math.BigDecimal whole=units.setScale(0,java.math.RoundingMode.DOWN);
  if(units.subtract(whole).compareTo(new java.math.BigDecimal("0.4999999999"))>=0)whole=whole.add(java.math.BigDecimal.ONE);
  return Math.signum(value)*whole.doubleValue()/100d;
 }
 static double fib(double lo,double hi,double level){return tick(precision(lo+precision(precision(hi-lo)*level)));}
 static double[] prices(double lo,double hi,double entryFib,double stopFib,double targetFib,double buffer,boolean buy){
  double sign=buy?1:-1,entry=tick(precision(fib(lo,hi,entryFib)+sign*buffer)),stop=tick(precision(fib(lo,hi,stopFib)-sign*buffer)),target=fib(lo,hi,targetFib);
  if(!Double.isFinite(entry+stop+target)||!(entry>0&&stop>0&&target>0&&sign*(entry-stop)>0&&sign*(target-entry)>0))throw new IllegalArgumentException("Invalid entry / SL / TP geometry");
  return new double[]{entry,stop,target};
 }
}
