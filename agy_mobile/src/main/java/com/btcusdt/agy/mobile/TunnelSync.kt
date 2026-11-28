package com.btcusdt.agy.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AgyPrefs {
    private const val PREFS_NAME = "agy_mobile_prefs"
    const val DEFAULT_NTFY_TOPIC = "btclab-agy-c812e940"
    const val ACTION_TUNNEL_URL_UPDATED = "com.btcusdt.agy.mobile.TUNNEL_URL_UPDATED"
    const val EXTRA_URL = "url"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isLoggedIn(context: Context): Boolean {
        val p = prefs(context)
        return p.getBoolean("logged_in", false) && !(p.getString("access_token", "")).isNullOrBlank()
    }

    fun getServerUrl(context: Context): String = prefs(context).getString("server_url", "") ?: ""

    fun getAccessToken(context: Context): String = prefs(context).getString("access_token", "") ?: ""

    fun getNtfyTopic(context: Context): String =
        (prefs(context).getString("ntfy_topic", DEFAULT_NTFY_TOPIC) ?: DEFAULT_NTFY_TOPIC).ifBlank { DEFAULT_NTFY_TOPIC }

    fun getConvId(context: Context): String =
        (prefs(context).getString("conv_id", "mobile_main") ?: "mobile_main").ifBlank { "mobile_main" }

    fun isLiveSyncEnabled(context: Context): Boolean = prefs(context).getBoolean("live_sync_enabled", true)

    fun setLiveSyncEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("live_sync_enabled", enabled).commit()
    }

    fun saveLogin(context: Context, url: String, token: String, topic: String) {
        prefs(context).edit()
            .putString("server_url", url.trim().trimEnd('/'))
            .putString("access_token", token.trim())
            .putString("ntfy_topic", topic.trim().ifBlank { DEFAULT_NTFY_TOPIC })
            .putBoolean("logged_in", true)
            .commit()
    }

    fun saveServerUrl(context: Context, url: String): Boolean {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) return false
        val p = prefs(context)
        val prev = p.getString("server_url", "") ?: ""
        if (prev == clean) return false
        p.edit().putString("server_url", clean).commit()
        return true
    }

    fun saveConvId(context: Context, convId: String) {
        prefs(context).edit().putString("conv_id", convId).commit()
    }

    fun logout(context: Context) {
        prefs(context).edit().putBoolean("logged_in", false).commit()
    }

    fun getSelectedModel(context: Context): String =
        (prefs(context).getString("selected_model", "gemini-4-hydrogen") ?: "gemini-4-hydrogen").ifBlank { "gemini-4-hydrogen" }

    fun saveSelectedModel(context: Context, model: String) {
        prefs(context).edit().putString("selected_model", model.trim().ifBlank { "gemini-4-hydrogen" }).commit()
    }

    fun getThinkingLevel(context: Context): String =
        (prefs(context).getString("thinking_level", "medium") ?: "medium").ifBlank { "medium" }

    fun saveThinkingLevel(context: Context, level: String) {
        prefs(context).edit().putString("thinking_level", level.trim()).commit()
    }

    fun getServiceTier(context: Context): String =
        (prefs(context).getString("service_tier", "standard") ?: "standard").ifBlank { "standard" }

    fun saveServiceTier(context: Context, tier: String) {
        prefs(context).edit().putString("service_tier", tier.trim()).commit()
    }

    fun getBehaviorMode(context: Context): String =
        (prefs(context).getString("behavior_mode", "autonomous") ?: "autonomous").ifBlank { "autonomous" }

    fun saveBehaviorMode(context: Context, mode: String) {
        prefs(context).edit().putString("behavior_mode", mode.trim()).commit()
    }
}

object TunnelNotifier {
    private const val CHANNEL_UPDATES = "agy_tunnel_updates"
    private const val CHANNEL_SYNC = "agy_live_sync"
    const val NOTIF_SYNC_ID = 4101
    private const val NOTIF_UPDATE_ID = 4102

    private val tunnelRegex = Regex("https://[a-z0-9-]+\\.trycloudflare\\.com")

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_UPDATES) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_UPDATES,
                    "Mac Link Updates",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies when the Mac Antigravity tunnel link changes after restart or reconnect."
                }
            )
        }
        if (nm.getNotificationChannel(CHANNEL_SYNC) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SYNC,
                    "Background Link Sync",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "Keeps Antigravity Mobile synced with your Mac tunnel link."
                    setShowBadge(false)
                }
            )
        }
    }

    fun buildSyncNotification(context: Context, currentUrl: String): Notification {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val host = currentUrl.removePrefix("https://").ifBlank { "Waiting for link..." }
        return NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_agy_mobile)
            .setContentTitle("Antigravity Link Sync Active")
            .setContentText(host)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .build()
    }

    fun extractTunnelUrl(jsonLine: String): String? = runCatching {
        val obj = JSONObject(jsonLine.trim())
        if (obj.optString("event", "message") != "message") return@runCatching null
        if (obj.optString("title") != "Antigravity Mobile Tunnel") return@runCatching null
        tunnelRegex.find(obj.optString("message", ""))?.value
    }.getOrNull()

    /**
     * Persists a newly discovered Mac tunnel URL, notifies MainActivity if active,
     * and posts a high-priority notification with a Copy Link action.
     */
    fun handleDiscoveredUrl(context: Context, url: String, notifyUser: Boolean = true): Boolean {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank()) return false
        val p = AgyPrefs.prefs(context)
        val prevNotified = p.getString("last_notified_url", "") ?: ""
        val urlChanged = AgyPrefs.saveServerUrl(context, clean)

        context.sendBroadcast(
            Intent(AgyPrefs.ACTION_TUNNEL_URL_UPDATED)
                .setPackage(context.packageName)
                .putExtra(AgyPrefs.EXTRA_URL, clean)
        )

        if (notifyUser && clean != prevNotified) {
            p.edit().putString("last_notified_url", clean).commit()
            postLinkUpdatedNotification(context, clean)
        }
        return urlChanged
    }

    private fun postLinkUpdatedNotification(context: Context, url: String) {
        ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            context,
            20,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val copyIntent = PendingIntent.getBroadcast(
            context,
            21,
            Intent(context, CopyLinkReceiver::class.java).putExtra(AgyPrefs.EXTRA_URL, url),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_agy_mobile)
            .setContentTitle("Mac Antigravity Link Updated")
            .setContentText(url)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$url\nAntigravity Mobile switched automatically."))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .addAction(0, "Copy Link", copyIntent)
            .build()
        runCatching { nm.notify(NOTIF_UPDATE_ID, notif) }
    }
}

object TunnelScheduler {
    private const val JOB_ID = 4199

    fun ensureBackgroundSync(context: Context) {
        schedulePeriodicJob(context)
        if (AgyPrefs.isLoggedIn(context) && AgyPrefs.isLiveSyncEnabled(context)) {
            startMonitorService(context)
        }
    }

    fun schedulePeriodicJob(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        val info = JobInfo.Builder(JOB_ID, ComponentName(context, TunnelSyncJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(info) }
    }

    fun startMonitorService(context: Context) {
        val intent = Intent(context, TunnelMonitorService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    fun stopMonitorService(context: Context) {
        runCatching { context.stopService(Intent(context, TunnelMonitorService::class.java)) }
    }
}

/**
 * Maintains an active ntfy JSON stream and ConnectivityManager callback while signed in
 * so Mac restarts and network reconnects push the new tunnel URL to the phone in seconds.
 */
class TunnelMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var streamJob: Job? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(
            TunnelNotifier.NOTIF_SYNC_ID,
            TunnelNotifier.buildSyncNotification(this, AgyPrefs.getServerUrl(this))
        )
        registerNetworkWatcher()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AgyPrefs.isLoggedIn(this) || !AgyPrefs.isLiveSyncEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(
            TunnelNotifier.NOTIF_SYNC_ID,
            TunnelNotifier.buildSyncNotification(this, AgyPrefs.getServerUrl(this))
        )
        ensureStreamLoop()
        return START_STICKY
    }

    private fun registerNetworkWatcher() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                serviceScope.launch { pollOnceAndUpdate() }
            }
        }
        netCallback = cb
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, cb) }
    }

    private fun ensureStreamLoop() {
        if (streamJob?.isActive == true) return
        streamJob = serviceScope.launch {
            var backoffMs = 2000L
            while (isActive && AgyPrefs.isLoggedIn(this@TunnelMonitorService) && AgyPrefs.isLiveSyncEnabled(this@TunnelMonitorService)) {
                val topic = AgyPrefs.getNtfyTopic(this@TunnelMonitorService)
                var conn: HttpURLConnection? = null
                try {
                    val streamUrl = URL("https://ntfy.sh/$topic/json?since=all")
                    conn = (streamUrl.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 75000
                    }
                    if (conn.responseCode in 200..299) {
                        backoffMs = 2000L
                        conn.inputStream.bufferedReader().use { reader ->
                            while (isActive) {
                                val line = reader.readLine() ?: break
                                val found = TunnelNotifier.extractTunnelUrl(line) ?: continue
                                TunnelNotifier.handleDiscoveredUrl(this@TunnelMonitorService, found, notifyUser = true)
                                val nm = getSystemService(NotificationManager::class.java)
                                nm?.notify(
                                    TunnelNotifier.NOTIF_SYNC_ID,
                                    TunnelNotifier.buildSyncNotification(this@TunnelMonitorService, found)
                                )
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Transient network switch or keepalive timeout; reconnect cleanly
                } finally {
                    runCatching { conn?.disconnect() }
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(30000L)
            }
        }
    }

    private suspend fun pollOnceAndUpdate() {
        val topic = AgyPrefs.getNtfyTopic(this)
        val latest = AgyRemoteClient.discoverTunnelUrl(topic) ?: return
        TunnelNotifier.handleDiscoveredUrl(this, latest, notifyUser = true)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(TunnelNotifier.NOTIF_SYNC_ID, TunnelNotifier.buildSyncNotification(this, latest))
    }

    override fun onDestroy() {
        val cm = getSystemService(ConnectivityManager::class.java)
        netCallback?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
        serviceScope.cancel()
        super.onDestroy()
    }
}

/**
 * Fallback periodic & post-reboot sync job so tunnel changes are discovered even if the service was killed.
 */
class TunnelSyncJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        if (!AgyPrefs.isLoggedIn(this)) return false
        scope.launch {
            val latest = AgyRemoteClient.discoverTunnelUrl(AgyPrefs.getNtfyTopic(this@TunnelSyncJobService))
            if (!latest.isNullOrBlank()) {
                TunnelNotifier.handleDiscoveredUrl(this@TunnelSyncJobService, latest, notifyUser = true)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        scope.cancel()
        return true
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (AgyPrefs.isLoggedIn(context)) {
            TunnelScheduler.schedulePeriodicJob(context)
        }
    }
}

class CopyLinkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val url = intent?.getStringExtra(AgyPrefs.EXTRA_URL).orEmpty()
        if (url.isBlank()) return
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("Antigravity Link", url))
        Toast.makeText(context, "Copied Mac link", Toast.LENGTH_SHORT).show()
    }
}
