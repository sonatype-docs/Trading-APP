# Keep WebView @JavascriptInterface bridge methods
-keepclassmembers class com.btcusdt.lab.engine.PineTsWebViewEngine$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep XZ / LZMA classes used by Dukascopy .bi5 decompression
-keep class org.tukaani.xz.** { *; }
