package com.btcusdt.lab;

import android.content.Context;
import org.json.*;
import org.tukaani.xz.LZMAInputStream;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

// Daily BID M1 catch-up, independent of a desktop server. No synthetic quotes.
final class MarketFeeds {
 private final Context context;
 private final File root;
 private final Map<String,String> sources=new LinkedHashMap<>();
 private long nextSync=0,retryAt=0;
 private volatile String error=null;
 MarketFeeds(Context context){this.context=context;root=new File(context.getFilesDir(),"market-candles");sources.put("XAUUSD","XAUUSD");sources.put("XAGUSD","XAGUSD");sources.put("NAS100","USATECHIDXUSD");sources.put("US500","USA500IDXUSD");}
 private static byte[] bytes(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);return out.toByteArray();}
 private JSONObject manifest(String symbol)throws Exception{try(InputStream in=context.getAssets().open("web/markets/"+symbol+"/manifest.json")){return new JSONObject(new String(bytes(in),StandardCharsets.UTF_8));}}
 private static String day(long time){return Instant.ofEpochMilli(time).atZone(ZoneOffset.UTC).toLocalDate().toString();}
 private static void write(File file,String value)throws Exception{File parent=file.getParentFile();if(!parent.exists()&&!parent.mkdirs())throw new IOException("Cannot create market store");File temp=new File(file.getPath()+".tmp");Files.write(temp.toPath(),value.getBytes(StandardCharsets.UTF_8));Files.move(temp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);}
 private JSONArray read(File file)throws Exception{return new JSONArray(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));}
 private JSONArray fetch(String symbol,LocalDate date)throws Exception{
  String url=String.format(Locale.US,"https://datafeed.dukascopy.com/datafeed/%s/%04d/%02d/%02d/BID_candles_min_1.bi5",sources.get(symbol),date.getYear(),date.getMonthValue()-1,date.getDayOfMonth());
  HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();connection.setConnectTimeout(20000);connection.setReadTimeout(20000);
  try{
   int status=connection.getResponseCode();
   if(status==429){long seconds=120;try{seconds=Math.max(seconds,Long.parseLong(connection.getHeaderField("Retry-After")));}catch(Exception ignored){}retryAt=System.currentTimeMillis()+seconds*1000;throw new IOException("Dukascopy rate limit; retry after "+seconds+" seconds");}
   if(status!=200)throw new IOException("Dukascopy HTTP "+status+" · "+symbol+" · "+date);
   byte[] raw;try(InputStream in=connection.getInputStream()){raw=bytes(in);}JSONArray rows=new JSONArray();if(raw.length==0)return rows;
   long base=date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),previous=-1;
   try(DataInputStream in=new DataInputStream(new LZMAInputStream(new ByteArrayInputStream(raw)))){
    while(true){int first=in.read();if(first<0)break;byte[] rest=new byte[23];in.readFully(rest);byte[] record=new byte[24];record[0]=(byte)first;System.arraycopy(rest,0,record,1,23);DataInputStream row=new DataInputStream(new ByteArrayInputStream(record));
     long seconds=Integer.toUnsignedLong(row.readInt()),o=Integer.toUnsignedLong(row.readInt()),c=Integer.toUnsignedLong(row.readInt()),l=Integer.toUnsignedLong(row.readInt()),h=Integer.toUnsignedLong(row.readInt());double volume=row.readFloat();
     if(seconds<=previous||seconds>=86400||seconds%60!=0)throw new IOException("Invalid market timestamp");previous=seconds;
     if(o==0&&h==0&&l==0&&c==0)continue;
     if(l<=0||l>Math.min(o,c)||h<Math.max(o,c)||!Double.isFinite(volume)||volume<0)throw new IOException("Invalid market OHLCV");
     rows.put(new JSONArray().put(base+seconds*1000).put(o/1000d).put(h/1000d).put(l/1000d).put(c/1000d).put(volume));
    }
   }return rows;
  }finally{connection.disconnect();}
 }
 synchronized void sync(){
  long now=System.currentTimeMillis();if(now<nextSync||now<retryAt)return;
  boolean backlog=false;root.mkdirs();
  try(RandomAccessFile lockFile=new RandomAccessFile(new File(root,"sync.lock"),"rw");java.nio.channels.FileChannel channel=lockFile.getChannel()){
   java.nio.channels.FileLock lock;try{lock=channel.tryLock();}catch(java.nio.channels.OverlappingFileLockException overlap){return;}if(lock==null)return;
   try(java.nio.channels.FileLock acquired=lock){
   LocalDate today=Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate();
   for(String symbol:sources.keySet()){
    JSONObject meta=manifest(symbol);if(meta.optInt("processedDays",0)<meta.optInt("requestedDays",1))continue;
    File directory=new File(root,symbol);long from=meta.optLong("requestedEnd",meta.getLong("end"));File cursor=new File(directory,"cursor.txt");if(cursor.exists())from=Long.parseLong(new String(Files.readAllBytes(cursor.toPath()),StandardCharsets.UTF_8));
    LocalDate date=Instant.ofEpochMilli(from).atZone(ZoneOffset.UTC).toLocalDate();int fetched=0;
    while(date.isBefore(today)&&fetched<4){
     if(System.currentTimeMillis()<retryAt)return;
     File target=new File(directory,date+".json");if(!target.exists()){JSONArray rows=fetch(symbol,date);write(target,rows.toString());Thread.sleep(1500);}
     date=date.plusDays(1);fetched++;write(cursor,String.valueOf(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()));
    }backlog|=date.isBefore(today);
   }error=null;nextSync=now+(backlog?60000:3600000);
   }
  }catch(Exception failure){error=failure.getMessage();nextSync=now+120000;}
 }
 byte[] page(String symbol,long from)throws Exception{
  if(!sources.containsKey(symbol))throw new IOException("Unknown market");JSONObject meta=manifest(symbol);JSONArray result=new JSONArray();long archiveEnd=meta.optLong("requestedEnd",meta.getLong("end")),latest=meta.optLong("last",meta.getLong("end")-60000);
  // Retain known inactive records after the last active packaged candle too.
  if(from<archiveEnd){String month=day(from).substring(0,7);JSONArray names=meta.getJSONArray("files");for(int i=0;i<names.length();i++){String name=names.getString(i);if(!name.startsWith(month))continue;try(InputStream in=new GZIPInputStream(context.getAssets().open("web/markets/"+symbol+"/"+name))){JSONArray rows=new JSONArray(new String(bytes(in),StandardCharsets.UTF_8));for(int j=0;j<rows.length();j++){JSONArray row=rows.getJSONArray(j);if(row.getLong(0)>=from)result.put(row);}}break;}}
  File directory=new File(root,symbol);File[] files=directory.listFiles((d,name)->name.matches("\\d{4}-\\d{2}-\\d{2}\\.json")&&name.compareTo(day(from)+".json")>=0);
  if(files!=null){Arrays.sort(files);for(int i=0;i<Math.min(4,files.length);i++){JSONArray rows=read(files[i]);for(int j=0;j<rows.length();j++){JSONArray row=rows.getJSONArray(j);if(row.getLong(0)>=from&&row.getLong(0)>=archiveEnd)result.put(row);}}}
  if(result.length()>0)latest=Math.max(latest,result.getJSONArray(result.length()-1).getLong(0));
  return new JSONObject().put("symbol",symbol).put("source","Dukascopy").put("rows",result).put("latest",latest).put("checked",System.currentTimeMillis()).put("error",error==null?JSONObject.NULL:error).put("busy",false).toString().getBytes(StandardCharsets.UTF_8);
 }
}
