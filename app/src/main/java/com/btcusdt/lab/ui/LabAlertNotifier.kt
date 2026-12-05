package com.btcusdt.lab.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Handles background Matrix sweep progress notifications (#29)
 * and distinct haptic + audio feedback for live MT5 trade events (#40).
 */
object LabAlertNotifier {
    private const val CHANNEL_SWEEP = "btclab_matrix_sweep"
    private const val SWEEP_NOTIF_ID = 4102

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_SWEEP) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_SWEEP,
                        "Matrix Sweep Progress",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows live progress when sweeping 1M archives in the background"
                    }
                )
            }
        }
    }

    private fun canNotify(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun updateSweepProgress(context: Context, symbol: String, progress: Float, status: String) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val pct = (progress * 100f).toInt().coerceIn(0, 100)
        val notif = NotificationCompat.Builder(context, CHANNEL_SWEEP)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("$symbol Matrix Sweep ($pct%)")
            .setContentText(status)
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(SWEEP_NOTIF_ID, notif)
    }

    fun completeSweepNotification(context: Context, symbol: String, summary: String) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(context, CHANNEL_SWEEP)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("$symbol Matrix Sweep Complete")
            .setContentText(summary)
            .setProgress(0, 0, false)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
        nm.notify(SWEEP_NOTIF_ID, notif)
    }

    fun triggerTradeFeedback(context: Context, kind: String) {
        val k = kind.uppercase()
        val (pattern, toneType, durMs) = when {
            "TP" in k -> Triple(longArrayOf(0, 60, 50, 120), ToneGenerator.TONE_PROP_ACK, 200)
            "SL" in k -> Triple(longArrayOf(0, 180, 60, 180), ToneGenerator.TONE_PROP_NACK, 260)
            "BE" in k -> Triple(longArrayOf(0, 70, 50, 70), ToneGenerator.TONE_PROP_BEEP2, 160)
            else -> Triple(longArrayOf(0, 90), ToneGenerator.TONE_PROP_BEEP, 140)
        }
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib != null && vib.hasVibrator()) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tg.startTone(toneType, durMs)
        }
    }
}
