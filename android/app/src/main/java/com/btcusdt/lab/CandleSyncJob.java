package com.btcusdt.lab;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

public final class CandleSyncJob extends JobService {
 static void schedule(Context context){
  JobScheduler scheduler=(JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
  JobInfo job=new JobInfo.Builder(41737,new ComponentName(context,CandleSyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L).setPersisted(true).build();
  scheduler.schedule(job);
 }
 @Override public boolean onStartJob(JobParameters parameters){
  new Thread(()->{boolean retry=false;try(LocalServer feed=new LocalServer(this,false)){feed.sync();}catch(Exception e){retry=true;}jobFinished(parameters,retry);},"candle-sync").start();return true;
 }
 @Override public boolean onStopJob(JobParameters parameters){return true;}
}
