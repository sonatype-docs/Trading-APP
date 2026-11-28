package com.btcusdt.lab.engine

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

data class PinePlotPoint(
    val timeMs: Long,
    val value: Double
)

data class PinePlotSeries(
    val key: String,
    val title: String,
    val overlay: Boolean,
    val colorHex: String,
    val width: Int,
    val points: List<PinePlotPoint>
)

data class PineTsRunResult(
    val rawLegs: List<RawTradeLeg>,
    val plots: List<PinePlotSeries>,
    val netProfit: Double,
    val maxDrawdown: Double,
    val elapsedMs: Long,
    val magnified: Boolean,
    val realIntrabarUsed: Boolean,
    val barCount: Int
)

/**
 * In-Browser (WebView) PineTS Compiler & Virtual Machine Engine.
 * - Pre-warmable on app boot (Fix #14)
 * - Streams up to 45,000 candles via chunked transfer (Fix #5)
 * - Supports compileFourZone + compileNoWick native evaluators (Fix #1)
 * - Supports real Binance 1s->10s intrabar arrays for Bar Magnifier (Fix #2)
 * - Enforces timeout watchdog with clean cancellation & error recovery (Fix #20)
 */
class PineTsWebViewEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var pageReady = CompletableDeferred<Unit>()
    private var activeRun: CompletableDeferred<PineTsRunResult>? = null
    private var progressCallback: ((Float, String) -> Unit)? = null
    private var lastCandleCacheKey: String? = null

    suspend fun prewarm() {
        runCatching { ensureInitialized() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureInitialized() {
        if (webView != null && pageReady.isCompleted) return
        withContext(Dispatchers.Main) {
            if (webView == null) {
                pageReady = CompletableDeferred()
                val wv = WebView(context.applicationContext)
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.allowFileAccess = false
                wv.addJavascriptInterface(Bridge(), "PineBridge")
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val url = request?.url ?: return null
                        if (url.host == "appassets.local") {
                            val rel = url.path?.trimStart('/') ?: return null
                            return try {
                                val bytes = context.assets.open(rel).use { it.readBytes() }
                                val mime = when {
                                    rel.endsWith(".html") -> "text/html"
                                    rel.endsWith(".js") || rel.endsWith(".mjs") -> "text/javascript"
                                    rel.endsWith(".json") -> "application/json"
                                    else -> "text/plain"
                                }
                                WebResourceResponse(
                                    mime,
                                    "utf-8",
                                    200,
                                    "OK",
                                    mapOf("Access-Control-Allow-Origin" to "*"),
                                    ByteArrayInputStream(bytes)
                                )
                            } catch (_: Exception) {
                                WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                            }
                        }
                        return null
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!pageReady.isCompleted) pageReady.complete(Unit)
                    }
                }
                wv.loadUrl("https://appassets.local/pinets/runner.html")
                webView = wv
            }
        }
        pageReady.await()
    }

    suspend fun runScript(
        code: String,
        candles: List<Candle>,
        stepMinutes: Int,
        marketSymbol: String,
        useMagnifier: Boolean,
        realIntrabar10s: IntArray? = null,
        realIntrabarStartMs: Long = 0L,
        onProgress: (Float, String) -> Unit
    ): PineTsRunResult {
        ensureInitialized()
        val deferred = CompletableDeferred<PineTsRunResult>()
        activeRun = deferred
        progressCallback = onProgress

        val bounded = if (candles.size > 45_000) candles.takeLast(45_000) else candles
        val cacheKey = "${marketSymbol}|${stepMinutes}|${bounded.size}|${bounded.firstOrNull()?.openTimeMs ?: 0L}|${bounded.lastOrNull()?.openTimeMs ?: 0L}"

        if (cacheKey != lastCandleCacheKey) {
            // Chunked candle push so full 5Y 1H archive (43,832+ bars) never hits single JS call limits
            withContext(Dispatchers.Main) {
                webView?.evaluateJavascript("window.resetPineCandles && window.resetPineCandles();", null)
            }
            val chunkSize = 5_000
            for (startIdx in bounded.indices step chunkSize) {
                val endIdx = minOf(bounded.size, startIdx + chunkSize)
                val chunkJson = withContext(Dispatchers.Default) {
                    val arr = JSONArray()
                    for (i in startIdx until endIdx) {
                        val c = bounded[i]
                        arr.put(
                            JSONArray().apply {
                                put(c.openTimeMs)
                                put(c.open)
                                put(c.high)
                                put(c.low)
                                put(c.close)
                                put(c.volume)
                            }
                        )
                    }
                    arr.toString()
                }
                val quoted = JSONObject.quote(chunkJson)
                withContext(Dispatchers.Main) {
                    webView?.evaluateJavascript("window.pushPineCandles($quoted);", null)
                }
            }
            lastCandleCacheKey = cacheKey
        }

        val metaPayload = withContext(Dispatchers.Default) {
            JSONObject().apply {
                put("code", code)
                put("step", stepMinutes)
                put("marketSymbol", marketSymbol)
                put("useMagnifier", useMagnifier)
                put("useBuffered", true)
                if (realIntrabar10s != null && realIntrabar10s.isNotEmpty()) {
                    put("realIntrabarStart", realIntrabarStartMs)
                    val ia = JSONArray()
                    for (v in realIntrabar10s) ia.put(v)
                    put("realIntrabar10s", ia)
                }
            }.toString()
        }

        val escapedPayload = JSONObject.quote(metaPayload)
        withContext(Dispatchers.Main) {
            webView?.evaluateJavascript("window.runPineScript($escapedPayload);", null)
        }

        return try {
            withTimeout(50_000L) {
                deferred.await()
            }
        } catch (e: Exception) {
            cancel()
            throw e
        }
    }

    fun cancel() {
        mainHandler.post {
            webView?.evaluateJavascript("window.cancelPineRun && window.cancelPineRun();", null)
        }
        activeRun?.cancel()
        activeRun = null
    }

    fun dispose() {
        cancel()
        mainHandler.post {
            webView?.apply {
                stopLoading()
                removeJavascriptInterface("PineBridge")
                destroy()
            }
            webView = null
            pageReady = CompletableDeferred()
            lastCandleCacheKey = null
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onProgress(progress: Double, message: String) {
            progressCallback?.invoke(progress.toFloat().coerceIn(0f, 1f), message)
        }

        @JavascriptInterface
        fun onResult(jsonString: String) {
            try {
                val root = JSONObject(jsonString)
                val tradesArr = root.optJSONArray("trades") ?: JSONArray()
                val legs = ArrayList<RawTradeLeg>(tradesArr.length())
                for (i in 0 until tradesArr.length()) {
                    val t = tradesArr.getJSONObject(i)
                    val entryMs = t.optLong("entryTime", 0L)
                    val entryPrice = t.optDouble("entryPrice", 0.0)
                    val entryId = t.optString("entryId", "Trade-${i + 1}")
                    val size = t.optDouble("size", 0.0)
                    val exitMs = if (t.isNull("exitTime")) null else t.optLong("exitTime")
                    val exitPrice = if (t.isNull("exitPrice")) null else t.optDouble("exitPrice")
                    val exitId = if (t.isNull("exitId")) null else t.optString("exitId")
                    val exitComment = if (t.isNull("exitComment")) null else t.optString("exitComment")
                    val pnl = t.optDouble("pnl", 0.0)
                    val mfe = t.optDouble("mfe", 0.0)
                    val mae = t.optDouble("mae", 0.0)
                    legs.add(
                        RawTradeLeg(
                            id = entryId,
                            entryMs = entryMs,
                            entryPrice = entryPrice,
                            size = size,
                            exitMs = exitMs,
                            exitPrice = exitPrice,
                            exitId = exitId,
                            exitComment = exitComment ?: "PineTS",
                            brokerPnl = if (exitMs != null) pnl else null,
                            mfe = mfe,
                            mae = mae
                        )
                    )
                }

                val plotsArr = root.optJSONArray("plots") ?: JSONArray()
                val plots = ArrayList<PinePlotSeries>(plotsArr.length())
                for (i in 0 until plotsArr.length()) {
                    val p = plotsArr.getJSONObject(i)
                    val ptsArr = p.optJSONArray("points") ?: JSONArray()
                    val pts = ArrayList<PinePlotPoint>(ptsArr.length())
                    for (j in 0 until ptsArr.length()) {
                        val pt = ptsArr.getJSONArray(j)
                        pts.add(PinePlotPoint(pt.getLong(0), pt.getDouble(1)))
                    }
                    plots.add(
                        PinePlotSeries(
                            key = p.optString("key"),
                            title = p.optString("title"),
                            overlay = p.optBoolean("overlay", true),
                            colorHex = p.optString("color", "#2962ff"),
                            width = p.optInt("width", 2),
                            points = pts
                        )
                    )
                }

                val res = PineTsRunResult(
                    rawLegs = legs,
                    plots = plots,
                    netProfit = root.optDouble("net", 0.0),
                    maxDrawdown = root.optDouble("dd", 0.0),
                    elapsedMs = root.optLong("elapsedMs", 0L),
                    magnified = root.optBoolean("magnified", false),
                    realIntrabarUsed = root.optBoolean("realIntrabarUsed", false),
                    barCount = root.optInt("count", 0)
                )
                activeRun?.complete(res)
            } catch (e: Exception) {
                activeRun?.completeExceptionally(e)
            } finally {
                activeRun = null
            }
        }

        @JavascriptInterface
        fun onError(message: String) {
            activeRun?.completeExceptionally(IllegalStateException(message))
            activeRun = null
        }
    }
}
