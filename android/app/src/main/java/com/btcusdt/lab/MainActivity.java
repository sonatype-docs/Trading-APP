package com.btcusdt.lab;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.webkit.JavascriptInterface;
import android.util.Base64;
import java.io.OutputStream;

public final class MainActivity extends Activity {
 private LocalServer server;
 private WebView web;
 private byte[] pendingDownload;
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  CandleSyncJob.schedule(this);
  // Edge-to-edge: fully transparent system bars, dark icons in light mode
  android.view.Window win = getWindow();
  win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
  win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
  win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
  win.setStatusBarColor(android.graphics.Color.TRANSPARENT);
  win.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
  if (android.os.Build.VERSION.SDK_INT >= 29) {
   win.setNavigationBarContrastEnforced(false);
   win.setStatusBarContrastEnforced(false);
  }
  win.getDecorView().setSystemUiVisibility(
   android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
   android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
   android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  try { server = new LocalServer(this); server.start(); } catch (Exception e) { throw new IllegalStateException("Local service could not start", e); }
  web = new WebView(this);web.setBackgroundColor(Color.BLACK);
  WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setMediaPlaybackRequiresUserGesture(true);
  web.setWebChromeClient(new WebChromeClient());
  web.addJavascriptInterface(new Downloads(), "MobileDownloads");
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView view,android.webkit.WebResourceRequest request){Uri uri=request.getUrl();if("127.0.0.1".equals(uri.getHost()))return false;if("https".equals(uri.getScheme()))startActivity(new Intent(Intent.ACTION_VIEW,uri));return true;}});
  android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.setBackgroundColor(Color.BLACK);root.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(root);
  root.setOnApplyWindowInsetsListener((view,insets)->{
   if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());view.setPadding(bars.left,bars.top,bars.right,bars.bottom);}
   else view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
   return insets;
  });
  root.requestApplyInsets();
  if(state!=null)web.restoreState(state);else web.loadUrl("http://127.0.0.1:"+server.port()+"/index.html#run=tokyo-four-zone-partial-five-year.gwrU6VFyuVDAFVuSFpcdEonVj1c5mF9gYzdM7dKnBPU");
 }
 private final class Downloads {
  @JavascriptInterface public void save(String name,String encoded){
   try{pendingDownload=Base64.decode(encoded,Base64.DEFAULT);runOnUiThread(()->{Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,name.replaceAll("[^a-zA-Z0-9._-]","_"));startActivityForResult(intent,71);});}catch(Exception ignored){}
  }
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==71&&result==RESULT_OK&&data!=null&&pendingDownload!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out!=null)out.write(pendingDownload);}catch(Exception e){android.widget.Toast.makeText(this,"Could not save file",android.widget.Toast.LENGTH_LONG).show();}finally{pendingDownload=null;}}}
 @Override protected void onSaveInstanceState(Bundle state){web.saveState(state);super.onSaveInstanceState(state);}
 @Override public void onBackPressed(){
  web.evaluateJavascript("(() => { const picker = document.querySelector('#mobile-timeframes[open]'); if (picker) { picker.close(); return true; } const wheel = document.querySelector('.mobile-chart-wheel-surface:not([hidden])'); if (wheel) { wheel.hidden = true; return true; } const menu = document.querySelector('.mobile-menu:not([hidden])'); if (menu) { menu.hidden = true; document.querySelector('.mobile-scrim').hidden = true; return true; } const studio = document.querySelector('#pine-studio:not(.minimized)'); if (studio) { document.querySelector('.report-toggle')?.click(); return true; } return false; })()", closed -> {
   if ("true".equals(closed) || isFinishing() || isDestroyed()) return;
   if (web.canGoBack()) web.goBack();
   else super.onBackPressed();
  });
 }
 @Override protected void onDestroy(){web.destroy();server.close();super.onDestroy();}
}
