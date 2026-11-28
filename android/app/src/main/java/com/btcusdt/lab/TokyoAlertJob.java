package com.btcusdt.lab;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;

public final class TokyoAlertJob extends JobService {
 static void schedule(Context context){
  AlarmManager manager=context.getSystemService(AlarmManager.class);PendingIntent event=PendingIntent.getBroadcast(context,41800,new Intent(context,TokyoAlertReceiver.class).setAction("com.btcusdt.lab.TOKYO_FORMATION"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  try{if(!new TokyoAlerts(context).config().getBoolean("enabled")){manager.cancel(event);manager.cancel(PendingIntent.getBroadcast(context,41804,new Intent(context,TokyoAlertReceiver.class).setAction("com.btcusdt.lab.TOKYO_WEEKEND_FLAT"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));return;}}catch(Exception e){return;}
  PendingIntent weekend=PendingIntent.getBroadcast(context,41804,new Intent(context,TokyoAlertReceiver.class).setAction("com.btcusdt.lab.TOKYO_WEEKEND_FLAT"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  try{if(new TokyoAlerts(context).config().getBoolean("fridayFlat")){long time=TokyoPlan.nextWeekendCutoff(System.currentTimeMillis());if(Build.VERSION.SDK_INT<31||manager.canScheduleExactAlarms())manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,weekend);else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,weekend);}else manager.cancel(weekend);}catch(Exception ignored){}
  long next=TokyoPlan.nextFormation(System.currentTimeMillis());
  if(Build.VERSION.SDK_INT<31||manager.canScheduleExactAlarms())manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,event);else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,event);
 }
 static void enqueue(Context context){context.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(41800,new ComponentName(context,TokyoAlertJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(0).setOverrideDeadline(120000).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());}
 @Override public boolean onStartJob(JobParameters parameters){new Thread(()->{TokyoAlerts alerts=new TokyoAlerts(this);alerts.check();schedule(this);jobFinished(parameters,alerts.prefs.getBoolean("retry",false));},"tokyo-zone-check").start();return true;}
 @Override public boolean onStopJob(JobParameters parameters){return true;}
}
