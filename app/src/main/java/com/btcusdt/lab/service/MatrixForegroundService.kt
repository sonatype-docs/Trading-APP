package com.btcusdt.lab.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.btcusdt.lab.MainActivity
import com.btcusdt.lab.R

class MatrixForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "btclab:MatrixSweepWakeLock")?.apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L) // up to 60 min max safety timeout
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "BTC Lab Matrix"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Running Matrix sweep in background..."
        val pct = intent?.getIntExtra(EXTRA_PCT, -1) ?: -1
        val notif = buildNotification(this, title, text, pct)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "matrix_sweep_bg"
        private const val NOTIF_ID = 44091
        private const val ACTION_START = "com.btcusdt.lab.MATRIX_START"
        private const val ACTION_STOP = "com.btcusdt.lab.MATRIX_STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PCT = "pct"

        private var lastUpdateMs = 0L

        private fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "Matrix Background Runner", NotificationManager.IMPORTANCE_LOW)
                    )
                }
            }
        }

        private fun buildNotification(ctx: Context, title: String, text: String, pct: Int): Notification {
            ensureChannel(ctx)
            val pi = PendingIntent.getActivity(
                ctx,
                0,
                Intent(ctx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .apply {
                    if (pct in 0..100) setProgress(100, pct, false)
                    else setProgress(100, 0, true)
                }
                .build()
        }

        fun start(ctx: Context, title: String, text: String) {
            runCatching {
                val intent = Intent(ctx, MatrixForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_TEXT, text)
                    putExtra(EXTRA_PCT, 0)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ctx.startForegroundService(intent)
                } else {
                    ctx.startService(intent)
                }
            }
        }

        fun update(ctx: Context, title: String, text: String, progress: Float) {
            val now = System.currentTimeMillis()
            if (now - lastUpdateMs < 900L && progress < 0.99f) return
            lastUpdateMs = now
            runCatching {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
                nm.notify(NOTIF_ID, buildNotification(ctx, title, text, pct))
            }
        }

        fun stop(ctx: Context) {
            runCatching {
                val intent = Intent(ctx, MatrixForegroundService::class.java).apply { action = ACTION_STOP }
                ctx.startService(intent)
            }
        }
    }
}
