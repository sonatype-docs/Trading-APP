package com.btcusdt.lab;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class TokyoAlerts {
 private static final Object CHECK_LOCK=new Object(),WEEKEND_LOCK=new Object();
 static final String CHANNEL="tokyo-london-bc",PREFS="tokyo-alerts-v1";
 final Context context;final android.content.SharedPreferences prefs;
 TokyoAlerts(Context c){context=c.getApplicationContext();prefs=context.getSharedPreferences(PREFS,0);channel();}
 private void channel(){NotificationManager manager=context.getSystemService(NotificationManager.class);manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Tokyo–London B/C zones",NotificationManager.IMPORTANCE_HIGH));}
 static JSONObject defaults()throws JSONException{
  return new JSONObject("{\"enabled\":false,\"fridayFlat\":true,\"brokerSymbol\":\"BTCUSD\",\"risk\":10,\"buffer\":0,\"lateMinutes\":60,\"bEnabled\":true,\"cEnabled\":true,\"bEntry\":-2.2,\"bStop\":-2.5,\"bTarget\":-0.5,\"bBER\":1,\"bExpiry\":960,\"bGapMin\":0,\"bGapMax\":1,\"cEntry\":2.1,\"cStop\":2.6,\"cTarget\":-0.5,\"cBER\":1.5,\"cExpiry\":960,\"cGapMin\":0,\"cGapMax\":1}");
 }
 JSONObject config()throws JSONException{JSONObject out=defaults(),saved=new JSONObject(prefs.getString("config","{}"));Iterator<String> keys=out.keys();while(keys.hasNext()){String key=keys.next();if(saved.has(key))out.put(key,saved.get(key));}return out;}
 boolean allowed(){NotificationManager manager=context.getSystemService(NotificationManager.class);NotificationChannel channel=manager.getNotificationChannel(CHANNEL);return manager.areNotificationsEnabled()&&channel!=null&&channel.getImportance()!=NotificationManager.IMPORTANCE_NONE&&(Build.VERSION.SDK_INT<33||context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED);}
 synchronized void save(String text)throws Exception{
  JSONObject input=new JSONObject(text),out=defaults();Iterator<String> keys=out.keys();while(keys.hasNext()){String key=keys.next();if(input.has(key))out.put(key,input.get(key));}
  for(String key:new String[]{"enabled","fridayFlat","bEnabled","cEnabled"})out.getBoolean(key);
  String symbol=out.getString("brokerSymbol").trim();if(!symbol.matches("[A-Za-z0-9._#-]{1,40}"))throw new IllegalArgumentException("Enter the exact MT5 BTC symbol");out.put("brokerSymbol",symbol);
  for(String key:new String[]{"risk","buffer","lateMinutes","bEntry","bStop","bTarget","cEntry","cStop","cTarget","bBER","cBER","bExpiry","cExpiry","bGapMin","bGapMax","cGapMin","cGapMax"})if(!Double.isFinite(out.getDouble(key)))throw new IllegalArgumentException("Invalid "+key);
  if(out.getDouble("risk")<=0||out.getDouble("buffer")<0||out.getInt("lateMinutes")<1||out.getInt("lateMinutes")>120)throw new IllegalArgumentException("Risk must be positive; alert window is 1–120 minutes");
  if(!out.getBoolean("bEnabled")&&!out.getBoolean("cEnabled"))throw new IllegalArgumentException("Select B or C");
  for(String z:new String[]{"b","c"})if(out.getInt(z+"Expiry")<1||out.getInt(z+"Expiry")>960||out.getDouble(z+"BER")<0||out.getDouble(z+"GapMin")>out.getDouble(z+"GapMax"))throw new IllegalArgumentException("Invalid zone expiry, BE or gap filter");
  prefs.edit().putString("config",out.toString()).remove("error").apply();TokyoAlertJob.schedule(context);
 }
 JSONObject state()throws Exception{
  AlarmManager alarm=context.getSystemService(AlarmManager.class);JSONObject state=new JSONObject().put("config",config()).put("notificationsAllowed",allowed()).put("exactAlarmAllowed",Build.VERSION.SDK_INT<31||alarm.canScheduleExactAlarms()).put("nextFormation",TokyoPlan.nextFormation(System.currentTimeMillis())).put("checked",prefs.getLong("checked",0)).put("error",prefs.getString("error",""));
  String signal=prefs.getString("signal",null);JSONObject snapshot=signal==null?null:new JSONObject(signal);
  if(snapshot!=null&&config().getBoolean("fridayFlat")){JSONArray orders=snapshot.getJSONArray("orders");long limit=TokyoPlan.expiry(snapshot.getLong("formed"),960,true);for(int i=0;i<orders.length();i++)orders.getJSONObject(i).put("expires",Math.min(orders.getJSONObject(i).getLong("expires"),limit));}
  state.put("signal",snapshot==null?JSONObject.NULL:snapshot);return state;
 }
 void check(){weekendReminder();check(false);}
 void check(boolean manual){synchronized(CHECK_LOCK){checkOnce(manual);}}
 private void checkOnce(boolean manual){
  prefs.edit().putBoolean("retry",false).apply();
  try{
   JSONObject config=config();long now=System.currentTimeMillis(),formed=TokyoPlan.activeFormation(now,Math.max(config.getInt("bExpiry"),config.getInt("cExpiry")),config.getBoolean("fridayFlat"));if(formed<0||(!manual&&!config.getBoolean("enabled")))return;boolean inAlertWindow=now<=formed+config.getInt("lateMinutes")*60000L;if(!manual&&!inAlertWindow)return;
   String key=String.valueOf(formed);boolean alreadyNotified=key.equals(prefs.getString("notified",""));if(alreadyNotified&&config.toString().equals(prefs.getString("snapshotConfig","")))return;
   String route="https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1m&startTime="+(formed-480*60000L)+"&endTime="+(formed-1)+"&limit=480";
   HttpURLConnection connection=(HttpURLConnection)new URL(route).openConnection();connection.setConnectTimeout(12000);connection.setReadTimeout(12000);JSONArray candles;
   try{if(connection.getResponseCode()!=200)throw new IOException("Binance HTTP "+connection.getResponseCode());try(InputStream in=connection.getInputStream()){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1)bytes.write(buffer,0,count);candles=new JSONArray(bytes.toString("UTF-8"));}}finally{connection.disconnect();}
   double[][] rows=new double[candles.length()][6];for(int i=0;i<rows.length;i++){JSONArray r=candles.getJSONArray(i);rows[i]=new double[]{r.getLong(0),r.getDouble(1),r.getDouble(2),r.getDouble(3),r.getDouble(4),r.getLong(6)};}
   double[] gap=TokyoPlan.gap(rows,formed);JSONArray orders=new JSONArray();for(String z:new String[]{"b","c"}){
    if(!config.getBoolean(z+"Enabled")||gap[2]<config.getDouble(z+"GapMin")||gap[2]>config.getDouble(z+"GapMax"))continue;
    double[] prices=TokyoPlan.prices(gap[0],gap[1],config.getDouble(z+"Entry"),config.getDouble(z+"Stop"),config.getDouble(z+"Target"),config.getDouble("buffer"),z.equals("b"));long expiry=TokyoPlan.expiry(formed,config.getInt(z+"Expiry"),config.getBoolean("fridayFlat"));if(now>=expiry)continue;
    orders.put(new JSONObject().put("zone",z.toUpperCase(Locale.US)).put("side",z.equals("b")?"BUY LIMIT":"SELL LIMIT").put("entry",prices[0]).put("stop",prices[1]).put("target",prices[2]).put("risk",config.getDouble("risk")).put("beR",config.getDouble(z+"BER")).put("expires",expiry));
   }
   JSONObject signal=new JSONObject().put("formed",formed).put("received",now).put("source","Binance BTCUSDT spot · closed M1").put("brokerSymbol",config.getString("brokerSymbol")).put("gapLow",gap[0]).put("gapHigh",gap[1]).put("gapLocation",gap[2]).put("orders",orders);
   prefs.edit().putString("signal",signal.toString()).putString("snapshotConfig",config.toString()).putLong("checked",now).remove("error").apply();
   if(alreadyNotified||!inAlertWindow||!config.getBoolean("enabled"))return;
   if(orders.length()==0){prefs.edit().putString("notified",key).apply();return;}
   if(!allowed()){prefs.edit().putString("error","Allow notifications to receive zone alerts").apply();return;}
   Intent review=new Intent(context,MainActivity.class).putExtra("tokyoAlerts",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   Intent meta=new Intent(context,MainActivity.class).putExtra("tokyoAlerts",true).putExtra("openMetaTrader",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   PendingIntent open=PendingIntent.getActivity(context,41801,review,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE),launch=PendingIntent.getActivity(context,41802,meta,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   Notification notification=new Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Tokyo–London · B/C zones ready").setContentText(config.getString("brokerSymbol")+" · $"+config.getDouble("risk")+" risk per order · manual entry").setStyle(new Notification.BigTextStyle().bigText(ticket(signal))).setContentIntent(open).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_view,"Open MT5 · copy prices",launch).build()).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).build();
   context.getSystemService(NotificationManager.class).notify(41800,notification);prefs.edit().putString("notified",key).apply();
  }catch(Exception e){prefs.edit().putBoolean("retry",true).putLong("checked",System.currentTimeMillis()).putString("error",e.getMessage()==null?"Zone check failed":e.getMessage()).apply();}
 }
 void weekendReminder(){
  synchronized(WEEKEND_LOCK){try{
   JSONObject config=config();long now=System.currentTimeMillis(),cutoff=TokyoPlan.nextWeekendCutoff(now-3600001);
   if(!config.getBoolean("enabled")||!config.getBoolean("fridayFlat")||now<cutoff||now>cutoff+3600000||!allowed()||String.valueOf(cutoff).equals(prefs.getString("weekendReminder","")))return;
   Intent open=new Intent(context,MainActivity.class).putExtra("tokyoAlerts",true).putExtra("openMetaTraderCleanup",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   PendingIntent action=PendingIntent.getActivity(context,41804,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   context.getSystemService(NotificationManager.class).notify(41804,new Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Friday midnight · Tokyo–London cleanup").setContentText("Cancel remaining Tokyo–London pending orders and close its open positions in MT5 manually.").setContentIntent(action).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_view,"Open MT5 for cleanup",action).build()).setAutoCancel(true).setOnlyAlertOnce(true).build());
   prefs.edit().putString("weekendReminder",String.valueOf(cutoff)).apply();
  }catch(Exception e){prefs.edit().putString("error","Friday reminder: "+e.getMessage()).apply();}}
 }
 String testNotification(){
  if(!allowed())return "Allow notifications first";
  Intent intent=new Intent(context,MainActivity.class).putExtra("tokyoAlerts",true);
  PendingIntent open=PendingIntent.getActivity(context,41803,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  context.getSystemService(NotificationManager.class).notify(41803,new Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("TEST · Tokyo–London B/C alerts").setContentText("Notification delivery works. This is not a trade signal; no orders are placed.").setContentIntent(open).setAutoCancel(true).build());return "Test notification sent; no trade signal was generated";
 }
 static String ticket(JSONObject signal)throws JSONException{
  StringBuilder text=new StringBuilder("Tokyo–London · "+signal.getString("brokerSymbol")+"\nFormation "+java.time.Instant.ofEpochMilli(signal.getLong("formed")).atZone(java.time.ZoneId.of("Asia/Kolkata"))+"\n");JSONArray orders=signal.getJSONArray("orders");for(int i=0;i<orders.length();i++){JSONObject order=orders.getJSONObject(i);text.append(String.format(Locale.US,"%s %s · Entry %.2f · SL %.2f · TP %.2f · risk $%.2f · BE %.1fR\n",order.getString("zone"),order.getString("side"),order.getDouble("entry"),order.getDouble("stop"),order.getDouble("target"),order.getDouble("risk"),order.getDouble("beR")));text.append("Expiry ").append(java.time.Instant.ofEpochMilli(order.getLong("expires")).atZone(java.time.ZoneId.of("Asia/Kolkata"))).append("\n");}return text.append("Binance spot reference prices. Check your broker's quote, contract size, volume, expiry and whether already touched. Manual placement and BE management only.").toString();
 }
}
