package com.btcusdt.lab;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

final class LocalServer implements Closeable {
 private final Context context;
 private final ServerSocket socket;
 private final ExecutorService requests=Executors.newCachedThreadPool();
 private final ScheduledExecutorService updates=Executors.newSingleThreadScheduledExecutor();
 private final File directory;
 private volatile long latest,checked;
 private volatile String error;
 private volatile boolean busy;
 private final long archiveEnd;
 LocalServer(Context context) throws Exception { this(context,true); }
 LocalServer(Context context,boolean serve) throws Exception {
  this.context=context.getApplicationContext();socket=serve?new ServerSocket(41737,32,InetAddress.getByName("127.0.0.1")):null;
  directory=new File(context.getFilesDir(),"candles");if(!directory.exists()&&!directory.mkdirs())throw new IOException("Cannot create candle store");
  JSONObject coverage=new JSONObject(readAsset("web/coverage.json"));archiveEnd=coverage.getLong("end");latest=archiveEnd-60000;
  File[] files=directory.listFiles((d,n)->n.matches("\\d{4}-\\d{2}-\\d{2}\\.json"));
  if(files!=null&&files.length>0){Arrays.sort(files);JSONArray last=readRows(files[files.length-1]);if(last.length()>0)latest=last.getJSONArray(last.length()-1).getLong(0);}
 }
 int port(){return socket.getLocalPort();}
 void start(){requests.execute(()->{while(!socket.isClosed())try{Socket client=socket.accept();requests.execute(()->handle(client));}catch(IOException ignored){}});updates.scheduleWithFixedDelay(this::sync,0,60,TimeUnit.SECONDS);}
 private String readAsset(String name)throws IOException{try(InputStream in=context.getAssets().open(name)){return new String(readAll(in),StandardCharsets.UTF_8);}}
 private static byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}
 private JSONArray readRows(File f)throws Exception{return new JSONArray(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));}
 private static String day(long ms){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));return f.format(new Date(ms));}
 private JSONObject get(String route)throws Exception {return new JSONObject(request(route));}
 private String request(String route)throws Exception {HttpsURLConnection c=(HttpsURLConnection)new URL("https://data-api.binance.vision/api/v3/"+route).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(15000);try{if(c.getResponseCode()!=200)throw new IOException("Binance HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream()){return new String(readAll(in),StandardCharsets.UTF_8);}}finally{c.disconnect();}}
 void sync(){
  busy=true;
  try(RandomAccessFile lockFile=new RandomAccessFile(new File(directory,"sync.lock"),"rw");java.nio.channels.FileChannel channel=lockFile.getChannel()){
   java.nio.channels.FileLock lock;
   try{lock=channel.tryLock();}catch(java.nio.channels.OverlappingFileLockException e){return;}
   if(lock==null)return;
   try(java.nio.channels.FileLock acquired=lock){
   File[] existing=directory.listFiles((d,n)->n.matches("\\d{4}-\\d{2}-\\d{2}\\.json"));
   if(existing!=null&&existing.length>0){Arrays.sort(existing);JSONArray last=readRows(existing[existing.length-1]);if(last.length()>0)latest=last.getJSONArray(last.length()-1).getLong(0);}

   long until=get("time").getLong("serverTime")/60000*60000;
   while(latest+60000<until){
    long from=latest+60000;JSONArray source=new JSONArray(request("klines?symbol=BTCUSDT&interval=1m&limit=1000&startTime="+from+"&endTime="+(until-1)));if(source.length()==0)throw new IOException("Awaiting completed Binance candles");
    Map<String,JSONArray> days=new LinkedHashMap<>();long prior=latest;
    for(int i=0;i<source.length();i++){
     JSONArray k=source.getJSONArray(i);long time=k.getLong(0),end=k.getLong(6);if(time%60000!=0||time<=prior||time<from||time>=until||end<time||end>=time+60000)throw new IOException("Invalid candle timestamp");
     long[] p=new long[4];for(int j=0;j<4;j++)p[j]=Math.round(k.getDouble(j+1)*100);long sats=Math.round(k.getDouble(5)*100000000d);
     if(p[2]<=0||p[1]>Integer.MAX_VALUE||p[1]<Math.max(Math.max(p[0],p[2]),p[3])||p[2]>Math.min(Math.min(p[0],p[1]),p[3])||sats<0)throw new IOException("Invalid candle prices");
     String name=day(time);JSONArray rows=days.get(name);if(rows==null){File target=new File(directory,name+".json");rows=target.exists()?readRows(target):new JSONArray();days.put(name,rows);}
     JSONArray row=new JSONArray();row.put(time);for(long price:p)row.put(price);row.put(sats);row.put(end);rows.put(row);prior=time;
    }
    for(Map.Entry<String,JSONArray> entry:days.entrySet()){
     File target=new File(directory,entry.getKey()+".json"),temp=new File(directory,entry.getKey()+".tmp");try(FileOutputStream out=new FileOutputStream(temp)){out.write(entry.getValue().toString().getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
     Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);latest=entry.getValue().getJSONArray(entry.getValue().length()-1).getLong(0);
    }
   }error=null;
   }
  }catch(Exception e){error=e.getMessage();}finally{checked=System.currentTimeMillis();busy=false;}
 }
 private byte[] feed(long from)throws Exception{
  JSONArray result=new JSONArray();File[] files=directory.listFiles((d,n)->n.matches("\\d{4}-\\d{2}-\\d{2}\\.json")&&n.compareTo(day(from)+".json")>=0);if(files!=null){Arrays.sort(files);for(int i=0;i<Math.min(4,files.length);i++){JSONArray rows=readRows(files[i]);for(int j=0;j<rows.length();j++)if(rows.getJSONArray(j).getLong(0)>=from)result.put(rows.getJSONArray(j));}}
  JSONObject response=new JSONObject();response.put("rows",result);response.put("latest",latest);response.put("checked",checked);response.put("busy",busy);response.put("error",error==null?JSONObject.NULL:error);response.put("archiveEnd",archiveEnd);return response.toString().getBytes(StandardCharsets.UTF_8);
 }
 private void handle(Socket client){
  try(Socket c=client){c.setSoTimeout(15000);BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.US_ASCII));String first=reader.readLine();if(first==null)return;String[] parts=first.split(" ");String line;while((line=reader.readLine())!=null&&!line.isEmpty()){}if(parts.length<2||!parts[0].equals("GET"))return;
   URI uri=new URI(parts[1]);String path=uri.getPath();if(path.contains("..")||path.contains("\\"))throw new IOException("Invalid path");byte[] bytes;String type;
   if(path.equals("/api/sync")){updates.execute(this::sync);bytes="{\"started\":true}".getBytes(StandardCharsets.UTF_8);type="application/json";}
   else if(path.equals("/api/candles")){String query=uri.getQuery();long from=query!=null&&query.startsWith("from=")?Long.parseLong(query.substring(5)):archiveEnd;bytes=feed(from);type="application/json";}
   else {String asset=(path.equals("/mobile.css")||path.equals("/mobile.js"))?path.substring(1):path.startsWith("/strategies/")?path.substring(1):"web/"+(path.equals("/")?"index.html":path.substring(1));try(InputStream in=context.getAssets().open(asset)){bytes=readAll(in);}type=mime(path);
    if(path.endsWith(".html")||path.equals("/")){String html=new String(bytes,StandardCharsets.UTF_8);html=html.replace("</head>","<link rel=\"stylesheet\" href=\"/mobile.css\"><script src=\"/mobile.js\"></script></head>");bytes=html.getBytes(StandardCharsets.UTF_8);}}
   OutputStream out=c.getOutputStream();out.write(("HTTP/1.1 200 OK\r\nContent-Type: "+type+"\r\nContent-Length: "+bytes.length+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(bytes);out.flush();
  }catch(Exception ignored){}
 }
 private String mime(String path){if(path.endsWith(".html"))return "text/html; charset=utf-8";if(path.endsWith(".mjs")||path.endsWith(".js"))return "text/javascript; charset=utf-8";if(path.endsWith(".css"))return "text/css";if(path.endsWith(".json"))return "application/json";if(path.endsWith(".pine"))return "text/plain";return "application/octet-stream";}
 public void close(){updates.shutdownNow();requests.shutdownNow();try{if(socket!=null)socket.close();}catch(IOException ignored){}}
}
