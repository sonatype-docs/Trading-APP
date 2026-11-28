package com.btcusdt.lab.alerts

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.btcusdt.lab.MainActivity
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.TokyoPlanEngine
import com.btcusdt.lab.widget.BtcLabWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Background Exact-Alarm 12:30 IST Tokyo Alert & Friday 00:00 IST Weekend Cleanup Scheduler
 * plus periodic background candle sync & price-touch notification checks.
 */
object TokyoBackgroundScheduler {
    const val CHANNEL_ID = "tokyo-london-bc"
    private const val ACTION_FORMATION = "com.btcusdt.lab.TOKYO_FORMATION"
    private const val ACTION_WEEKEND_FLAT = "com.btcusdt.lab.TOKYO_WEEKEND_FLAT"
    private const val JOB_ID_ALERT = 41800
    private const val JOB_ID_SYNC = 41805

    private val IST = ZoneId.of("Asia/Kolkata")

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Tokyo–London B/C zones",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        PriceTouchNotifier.ensureChannel(context)
    }

    fun canNotify(context: Context): Boolean {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val ch = nm.getNotificationChannel(CHANNEL_ID) ?: return false
        return nm.areNotificationsEnabled() &&
            ch.importance != NotificationManager.IMPORTANCE_NONE &&
            (Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    fun nextFormationMs(nowMs: Long): Long {
        var z = Instant.ofEpochMilli(nowMs).atZone(IST)
            .withHour(12).withMinute(30).withSecond(5).withNano(0)
        if (z.toInstant().toEpochMilli() <= nowMs) {
            z = z.plusDays(1)
        }
        while (z.dayOfWeek == DayOfWeek.SATURDAY || z.dayOfWeek == DayOfWeek.SUNDAY) {
            z = z.plusDays(1)
        }
        return z.toInstant().toEpochMilli()
    }

    fun nextWeekendCutoffMs(nowMs: Long): Long {
        var z: ZonedDateTime = Instant.ofEpochMilli(nowMs).atZone(IST)
            .withHour(0).withMinute(0).withSecond(5).withNano(0)
        while (z.dayOfWeek != DayOfWeek.SATURDAY || z.toInstant().toEpochMilli() <= nowMs) {
            z = z.plusDays(1)
        }
        return z.toInstant().toEpochMilli()
    }

    fun scheduleAll(context: Context) {
        val appCtx = context.applicationContext
        ensureChannel(appCtx)
        schedulePeriodicSync(appCtx)

        val am = appCtx.getSystemService(AlarmManager::class.java) ?: return
        val cfg = RepoDataLoader(appCtx).loadTokyoAlertsConfig()

        val formIntent = PendingIntent.getBroadcast(
            appCtx, 41800,
            Intent(appCtx, TokyoAlertAlarmReceiver::class.java).setAction(ACTION_FORMATION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val weekendIntent = PendingIntent.getBroadcast(
            appCtx, 41804,
            Intent(appCtx, TokyoAlertAlarmReceiver::class.java).setAction(ACTION_WEEKEND_FLAT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!cfg.enabled) {
            am.cancel(formIntent)
            am.cancel(weekendIntent)
            return
        }

        val now = System.currentTimeMillis()
        val nextForm = nextFormationMs(now)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextForm, formIntent)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextForm, formIntent)
        }

        if (cfg.fridayFlat) {
            val nextWknd = nextWeekendCutoffMs(now)
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWknd, weekendIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextWknd, weekendIntent)
            }
        } else {
            am.cancel(weekendIntent)
        }
    }

    fun schedulePeriodicSync(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        val existing = js.getPendingJob(JOB_ID_SYNC)
        if (existing != null) return
        val job = JobInfo.Builder(JOB_ID_SYNC, ComponentName(context, BackgroundCandleSyncJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15 * 60_000L)
            .setPersisted(true)
            .build()
        js.schedule(job)
    }

    fun enqueueImmediateAlertCheck(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        val job = JobInfo.Builder(JOB_ID_ALERT, ComponentName(context, BackgroundTokyoAlertJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(0)
            .setOverrideDeadline(120_000L)
            .build()
        js.schedule(job)
    }

    fun postWeekendReminder(context: Context) {
        if (!canNotify(context)) return
        val prefs = context.getSharedPreferences("btc_lab_alerts_bg", Context.MODE_PRIVATE)
        val cutoffKey = nextWeekendCutoffMs(System.currentTimeMillis() - 3_600_000L).toString()
        if (prefs.getString("last_weekend_key", null) == cutoffKey) return

        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, 41804, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Friday midnight · Tokyo–London cleanup")
            .setContentText("Cancel remaining Tokyo–London pending orders and close open positions manually.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(41804, notif)
        prefs.edit().putString("last_weekend_key", cutoffKey).apply()
    }
}

class TokyoAlertAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "com.btcusdt.lab.TOKYO_WEEKEND_FLAT") {
            TokyoBackgroundScheduler.postWeekendReminder(context)
        }
        TokyoBackgroundScheduler.scheduleAll(context)
        TokyoBackgroundScheduler.enqueueImmediateAlertCheck(context)
    }
}

class BackgroundTokyoAlertJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val loader = RepoDataLoader(applicationContext)
                val cfg = loader.loadTokyoAlertsConfig()
                if (cfg.enabled) {
                    val nowMs = System.currentTimeMillis()
                    val formedMs = TokyoPlanEngine.latestClosedWeekdayFormation(nowMs)
                    val startMs = formedMs - 480L * 60_000L
                    val candles = loader.fetchBinanceKlines("1m", limit = 1000).getOrDefault(emptyList())
                    val sessionWindow = candles.filter { it.openTimeMs in startMs until formedMs }
                    if (sessionWindow.size == 480) {
                        val snapshot = runCatching {
                            TokyoPlanEngine.computeSnapshot(sessionWindow, formedMs, nowMs, cfg)
                        }.getOrNull()
                        if (snapshot != null) {
                            loader.saveTokyoSnapshot(snapshot)
                            val prefs = getSharedPreferences("btc_lab_alerts_bg", MODE_PRIVATE)
                            val key = snapshot.formedMs.toString()
                            if (prefs.getString("last_formed_notified", null) != key && TokyoBackgroundScheduler.canNotify(applicationContext)) {
                                val summary = snapshot.orders.joinToString(" | ") {
                                    "${it.zone} ${it.side} %.2f".format(it.entryPrice)
                                }.ifBlank { "No eligible B/C zones" }
                                val intent = Intent(applicationContext, MainActivity::class.java)
                                val pi = PendingIntent.getActivity(applicationContext, 41801, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                                val notif = Notification.Builder(applicationContext, TokyoBackgroundScheduler.CHANNEL_ID)
                                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                                    .setContentTitle("Tokyo–London · B/C zones ready")
                                    .setContentText(summary)
                                    .setStyle(Notification.BigTextStyle().bigText(summary))
                                    .setContentIntent(pi)
                                    .setAutoCancel(true)
                                    .build()
                                getSystemService(NotificationManager::class.java)?.notify(41800, notif)
                                prefs.edit().putString("last_formed_notified", key).apply()
                            }
                        }
                    }
                }
                BtcLabWidgetProvider.updateAllWidgets(applicationContext)
            } finally {
                TokyoBackgroundScheduler.scheduleAll(applicationContext)
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}

class BackgroundCandleSyncJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val loader = RepoDataLoader(applicationContext)
                val m1 = loader.fetchBinanceKlines("1m", limit = 120).getOrDefault(emptyList())
                val h1 = loader.fetchBinanceKlines("1h", limit = 48).getOrDefault(emptyList())
                if (h1.isNotEmpty()) {
                    val archived = loader.loadCachedCandles("1h")
                    val merged = loader.mergeCandles(archived, h1).takeLast(5_000)
                    loader.saveCandlesBinary("1h", merged)
                    val lastPrice = m1.lastOrNull()?.close ?: merged.lastOrNull()?.close
                    if (lastPrice != null) {
                        val drawings = loader.loadUserDrawings("BTCUSDT")
                        val snap = loader.loadTokyoSnapshot()
                        PriceTouchNotifier.checkPriceCrosses(applicationContext, lastPrice, drawings, snap)
                    }
                }
                BtcLabWidgetProvider.updateAllWidgets(applicationContext)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
