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
import com.btcusdt.lab.data.MetaApiClient
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.TokyoPlanEngine
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.Candle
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
    private const val ACTION_WATCHDOG = "com.btcusdt.lab.MAC_WATCHDOG"
    private const val ACTION_PRE_SESSION_HEALTH = "com.btcusdt.lab.PRE_SESSION_HEALTH"
    private const val ACTION_PERIODIC_SCAN = "com.btcusdt.lab.PERIODIC_SCAN"
    private const val JOB_ID_ALERT = 41800
    private const val JOB_ID_SYNC = 41805
    private const val JOB_ID_WATCHDOG = 41806
    private const val WATCHDOG_PREFS = "btc_lab_mac_watchdog_v1"

    private val IST = ZoneId.of("Asia/Kolkata")

    internal suspend fun brokerM1(loader: RepoDataLoader, limit: Int = 1500): List<Candle> {
        val cfg = loader.loadMt5Config()
        val cached = loader.loadFundingPipsTail(MarketSymbol.BTCUSDT)
        val live = MetaApiClient().fetchBridgeCandles(cfg, "BTCUSD", 1, 1500).getOrDefault(emptyList())
        val merged = loader.mergeCandles(cached, live).takeLast(100_000)
        if (live.isNotEmpty()) loader.saveFundingPipsTail(MarketSymbol.BTCUSDT, merged)
        return merged.takeLast(limit)
    }

    internal suspend fun brokerBars(loader: RepoDataLoader, minutes: Int, limit: Int): List<Candle> {
        val m1 = brokerM1(loader, limit * minutes)
        return if (minutes == 1) m1.takeLast(limit) else loader.aggregateCandles(m1, minutes).takeLast(limit)
    }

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

    fun isWatchdogEnabled(context: Context): Boolean =
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getBoolean("watchdog_enabled", true)

    fun setWatchdogEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("watchdog_enabled", enabled).apply()
        scheduleAll(context)
    }

    fun getLastWatchdogStatus(context: Context): String {
        val defaultMsg = "Scheduled for ${getWatchdogTimesLabel(context)} IST weekdays"
        return context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getString("last_status", defaultMsg) ?: defaultMsg
    }

    fun parseWatchdogTimes(raw: String): List<Pair<Int, Int>> {
        val parsed = raw.split(",", ";", " ")
            .mapNotNull { token ->
                val t = token.trim()
                if (t.isEmpty()) return@mapNotNull null
                val parts = t.split(":")
                if (parts.size != 2) return@mapNotNull null
                val h = parts[0].toIntOrNull() ?: return@mapNotNull null
                val m = parts[1].toIntOrNull() ?: return@mapNotNull null
                if (h in 0..23 && m in 0..59) h to m else null
            }
            .distinct()
            .sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
        return parsed.ifEmpty { listOf(12 to 31) }
    }

    fun formatWatchdogTimes(times: List<Pair<Int, Int>>): String =
        times.joinToString(", ") { (h, m) -> "%02d:%02d".format(h, m) }

    fun getWatchdogTimesIst(context: Context): List<Pair<Int, Int>> {
        val raw = context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getString("watchdog_times_ist", "12:31") ?: "12:31"
        return parseWatchdogTimes(raw)
    }

    fun getWatchdogTimesLabel(context: Context): String =
        formatWatchdogTimes(getWatchdogTimesIst(context))

    fun setWatchdogTimesIst(context: Context, raw: String): String {
        val canonical = formatWatchdogTimes(parseWatchdogTimes(raw))
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putString("watchdog_times_ist", canonical).apply()
        scheduleAll(context)
        return canonical
    }

    fun getPreSessionTimesIst(context: Context): List<Pair<Int, Int>> {
        val raw = context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getString("pre_session_times_ist", "12:15, 13:45, 16:45, 18:45") ?: "12:15, 13:45, 16:45, 18:45"
        return parseWatchdogTimes(raw)
    }

    fun getPreSessionTimesLabel(context: Context): String =
        formatWatchdogTimes(getPreSessionTimesIst(context))

    fun setPreSessionTimesIst(context: Context, raw: String): String {
        val canonical = formatWatchdogTimes(parseWatchdogTimes(raw))
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putString("pre_session_times_ist", canonical).apply()
        scheduleAll(context)
        return canonical
    }

    fun isPreSessionNotifyHealthy(context: Context): Boolean =
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getBoolean("pre_session_notify_healthy", false)

    fun setPreSessionNotifyHealthy(context: Context, notify: Boolean) {
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("pre_session_notify_healthy", notify).apply()
    }

    fun getLastPreSessionStatus(context: Context): String =
        context.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getString("last_pre_session_status", "Scheduled at ${getPreSessionTimesLabel(context)} IST")
            ?: "Scheduled at ${getPreSessionTimesLabel(context)} IST"

    fun nextWatchdogMs(nowMs: Long, times: List<Pair<Int, Int>> = listOf(12 to 31)): Long {
        val list = times.ifEmpty { listOf(12 to 31) }
        return list.minOf { (h, m) ->
            val sec = if (h == 12 && m == 31) 15 else 0
            var z = Instant.ofEpochMilli(nowMs).atZone(IST)
                .withHour(h).withMinute(m).withSecond(sec).withNano(0)
            if (z.toInstant().toEpochMilli() <= nowMs) {
                z = z.plusDays(1)
            }
            while (z.dayOfWeek == DayOfWeek.SATURDAY || z.dayOfWeek == DayOfWeek.SUNDAY) {
                z = z.plusDays(1)
            }
            z.toInstant().toEpochMilli()
        }
    }

    fun updateActiveRunnerTypesCache(context: Context, runners: List<com.btcusdt.lab.model.Mt5AutoRunner>) {
        val active = runners.filter { it.enabled }.map { it.strategyType.uppercase() }.distinct()
        context.applicationContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putString("active_runner_types", active.joinToString(",")).apply()
        val nm = context.applicationContext.getSystemService(NotificationManager::class.java)
        if ("FOUR_ZONE" !in active) {
            nm?.cancel(41800)
            nm?.cancel(41804)
            nm?.cancel(41806)
        }
        if ("NO_WICK" !in active) {
            nm?.cancel(41807)
        }
    }

    fun getActiveRunnerTypesCache(context: Context): Set<String> {
        val raw = context.applicationContext.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .getString("active_runner_types", null).orEmpty()
        return raw.split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
    }

    fun isRunnerTypeActiveInCache(context: Context, strategyType: String): Boolean =
        strategyType.uppercase() in getActiveRunnerTypesCache(context)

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
        val watchdogIntent = PendingIntent.getBroadcast(
            appCtx, 41806,
            Intent(appCtx, TokyoAlertAlarmReceiver::class.java).setAction(ACTION_WATCHDOG),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val now = System.currentTimeMillis()
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        val showPi = PendingIntent.getActivity(
            appCtx, 41899,
            Intent(appCtx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun scheduleWakeAlarm(triggerMs: Long, pi: PendingIntent, useAlarmClock: Boolean) {
            if (useAlarmClock && canExact) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showPi), pi)
            } else if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }

        // Schedule 5-minute exact background scan (NW5320 + Price Touch + Candle Sync)
        val scanIntent = PendingIntent.getBroadcast(
            appCtx, 41808,
            Intent(appCtx, TokyoAlertAlarmReceiver::class.java).setAction(ACTION_PERIODIC_SCAN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleWakeAlarm(now + 5 * 60_000L, scanIntent, useAlarmClock = false)

        val preHealthIntent = PendingIntent.getBroadcast(
            appCtx, 41809,
            Intent(appCtx, TokyoAlertAlarmReceiver::class.java).setAction(ACTION_PRE_SESSION_HEALTH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (isWatchdogEnabled(appCtx)) {
            val nextWd = nextWatchdogMs(now, getWatchdogTimesIst(appCtx))
            scheduleWakeAlarm(nextWd, watchdogIntent, useAlarmClock = true)
            val nextPre = nextWatchdogMs(now, getPreSessionTimesIst(appCtx))
            scheduleWakeAlarm(nextPre, preHealthIntent, useAlarmClock = false)
        } else {
            am.cancel(watchdogIntent)
            am.cancel(preHealthIntent)
        }

        val fourZoneActive = isRunnerTypeActiveInCache(appCtx, "FOUR_ZONE")
        if (!cfg.enabled || !fourZoneActive) {
            am.cancel(formIntent)
            am.cancel(weekendIntent)
            // Remove any previously posted Tokyo/Four-Zone alerts when this
            // script is not active; EMA-only mode must stay silent on zones.
            val nm = appCtx.getSystemService(NotificationManager::class.java)
            nm?.cancel(41800)
            nm?.cancel(41804)
            nm?.cancel(41806)
            return
        }

        val nextForm = nextFormationMs(now)
        scheduleWakeAlarm(nextForm, formIntent, useAlarmClock = true)

        if (cfg.fridayFlat) {
            val nextWknd = nextWeekendCutoffMs(now)
            scheduleWakeAlarm(nextWknd, weekendIntent, useAlarmClock = false)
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

    fun enqueueMacWatchdog(context: Context) {
        val js = context.getSystemService(JobScheduler::class.java) ?: return
        val job = JobInfo.Builder(JOB_ID_WATCHDOG, ComponentName(context, BackgroundMacWatchdogJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(0)
            .setOverrideDeadline(60_000L)
            .build()
        js.schedule(job)
    }

    suspend fun runMacWatchdogCheck(context: Context, forceNotifyOnOffline: Boolean = true): Pair<String, TokyoAlertSnapshot?> {
        val appCtx = context.applicationContext
        val loader = RepoDataLoader(appCtx)
        val mt5Cfg = loader.loadMt5Config()
        val tokyoCfg = loader.loadTokyoAlertsConfig()
        val client = MetaApiClient()

        val autoSt = if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
            runCatching { client.fetchAutoStatus(mt5Cfg) }.getOrNull()
        } else null
        val mt5Snap = if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
            runCatching { client.fetchSnapshot(mt5Cfg, historyDays = 1) }.getOrNull()
        } else null

        val macOnline = autoSt != null && mt5Snap != null && mt5Snap.error == null && mt5Snap.account != null
        val nowMs = System.currentTimeMillis()
        val istFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(IST)
        val timeLabel = istFmt.format(Instant.ofEpochMilli(nowMs))

        if (macOnline) {
            val msg = "Mac Online ($timeLabel IST) • ${mt5Snap!!.orders.size} pending, ${mt5Snap.positions.size} open"
            appCtx.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
                .edit().putString("last_status", msg).apply()
            return msg to null
        }

        // Mac is OFFLINE or MT5 disconnected. Tokyo B/C fallback is strictly
        // opt-in; the EMA advisor must never generate zone notifications.
        val formedMs = TokyoPlanEngine.latestClosedWeekdayFormation(nowMs)
        val startMs = formedMs - 480L * 60_000L
        val m1 = if (tokyoCfg.enabled) brokerM1(loader, 1500).filter { it.openTimeMs in startMs until formedMs } else emptyList()
        val alertSnap = runCatching {
            if (tokyoCfg.enabled && m1.size == 480) TokyoPlanEngine.computeSnapshot(m1, formedMs, nowMs, tokyoCfg) else null
        }.getOrNull()
        if (alertSnap != null) {
            loader.saveTokyoSnapshot(alertSnap)
            BtcLabWidgetProvider.updateAllWidgets(appCtx)
        }

        val m5 = brokerBars(loader, 5, 500)
        val nwSignal = NoWickWatchdogEngine.evaluateLatest(m5, nowMs)
        val nwSummary = nwSignal?.formatSummary(macOffline = true)

        val bcText = if (alertSnap != null && alertSnap.orders.isNotEmpty()) {
            alertSnap.orders.joinToString("\n") { o ->
                val dist = kotlin.math.abs(o.entryPrice - o.stopPrice).coerceAtLeast(1e-6)
                val lots = kotlin.math.max(0.01, kotlin.math.round((o.riskUsdt / dist) * 100.0) / 100.0)
                "${o.zone} ${o.side} $lots @ ${"%.2f".format(o.entryPrice)} | SL ${"%.2f".format(o.stopPrice)} | TP ${"%.2f".format(o.targetPrice)}"
            }
        } else {
            "Open Tokyo Alerts or MT5 Live to inspect today's 10:30–12:30 IST Gap."
        }
        val ticketText = listOfNotNull(bcText, nwSummary).joinToString("\n\n")

        val reason = when {
            !mt5Cfg.useLocalBridge || mt5Cfg.localBridgeUrl.isBlank() -> "Mac bridge URL not set"
            autoSt == null -> "Mac daemon unreachable"
            mt5Snap?.error != null -> mt5Snap.error
            else -> "Mac MT5 disconnected"
        }
        val statusMsg = "⚠️ Mac Offline ($timeLabel IST): $reason"
        appCtx.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putString("last_status", statusMsg).apply()

        if (forceNotifyOnOffline && tokyoCfg.enabled && PriceTouchNotifier.isEnabled(appCtx)) {
            PriceTouchNotifier.ensureChannel(appCtx)
            val intent = Intent(appCtx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(appCtx, 41806, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notif = Notification.Builder(appCtx, PriceTouchNotifier.activeChannelId(appCtx))
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("⚠️ Mac Offline — Place P05 B & C Manually")
                .setContentText(ticketText.replace("\n", " • "))
                .setStyle(Notification.BigTextStyle().bigText("$reason\n\n$ticketText"))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            appCtx.getSystemService(NotificationManager::class.java)?.notify(41806, notif)
        }
        return statusMsg to alertSnap
    }

    suspend fun checkNoWickPossibilityBg(context: Context, loader: RepoDataLoader) {
        val appCtx = context.applicationContext
        if (!PriceTouchNotifier.isEnabled(appCtx)) return
        val mt5Cfg = loader.loadMt5Config()
        val autoSt = if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
            runCatching { MetaApiClient().fetchAutoStatus(mt5Cfg) }.getOrNull()
        } else null
        if (autoSt != null) {
            updateActiveRunnerTypesCache(appCtx, autoSt.runners)
        }
        val noWickActive = if (autoSt != null) {
            autoSt.runners.any { it.strategyType.equals("NO_WICK", ignoreCase = true) && it.enabled }
        } else {
            isRunnerTypeActiveInCache(appCtx, "NO_WICK")
        }
        if (!noWickActive) {
            appCtx.getSystemService(NotificationManager::class.java)?.cancel(41807)
            return
        }
        val macOnline = autoSt != null
        val nowMs = System.currentTimeMillis()
        val m5 = brokerBars(loader, 5, 500)
        val sig = NoWickWatchdogEngine.evaluateLatest(m5, nowMs) ?: return

        val prefs = appCtx.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("last_nw_alert_key", null) == sig.key) return

        prefs.edit().putString("last_nw_alert_key", sig.key).apply()
        PriceTouchNotifier.ensureChannel(appCtx)
        val verdict = if (sig.take) "TAKE" else "SKIP"
        val title = if (macOnline) {
            "NW5320 ${sig.side} (${sig.kind}) — $verdict"
        } else {
            "⚠️ Mac Offline • NW5320 ${sig.side} (${sig.kind}) — $verdict"
        }
        val body = sig.formatSummary(macOffline = !macOnline)
        val intent = Intent(appCtx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(appCtx, 41807, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = Notification.Builder(appCtx, PriceTouchNotifier.activeChannelId(appCtx))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body.replace("\n", " • "))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        appCtx.getSystemService(NotificationManager::class.java)?.notify(41807, notif)
    }

    suspend fun runFormationCheckNow(context: Context) {
        val appCtx = context.applicationContext
        val loader = RepoDataLoader(appCtx)
        val cfg = loader.loadTokyoAlertsConfig()
        val fourZoneActive = isRunnerTypeActiveInCache(appCtx, "FOUR_ZONE")
        if (cfg.enabled && fourZoneActive) {
            val nowMs = System.currentTimeMillis()
            val formedMs = TokyoPlanEngine.latestClosedWeekdayFormation(nowMs)
            val startMs = formedMs - 480L * 60_000L
            val candles = brokerM1(loader, 1000)
            val sessionWindow = candles.filter { it.openTimeMs in startMs until formedMs }
            if (sessionWindow.size == 480) {
                val snapshot = runCatching {
                    TokyoPlanEngine.computeSnapshot(sessionWindow, formedMs, nowMs, cfg)
                }.getOrNull()
                if (snapshot != null) {
                    loader.saveTokyoSnapshot(snapshot)
                    val prefs = appCtx.getSharedPreferences("btc_lab_alerts_bg", Context.MODE_PRIVATE)
                    val key = snapshot.formedMs.toString()
                    if (prefs.getString("last_formed_notified", null) != key && canNotify(appCtx)) {
                        val summary = snapshot.orders.joinToString(" | ") {
                            "${it.zone} ${it.side} %.2f".format(it.entryPrice)
                        }.ifBlank { "No eligible B/C zones" }
                        val intent = Intent(appCtx, MainActivity::class.java)
                        val pi = PendingIntent.getActivity(appCtx, 41801, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        val notif = Notification.Builder(appCtx, CHANNEL_ID)
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("Tokyo–London · B/C zones ready")
                            .setContentText(summary)
                            .setStyle(Notification.BigTextStyle().bigText(summary))
                            .setContentIntent(pi)
                            .setAutoCancel(true)
                            .build()
                        appCtx.getSystemService(NotificationManager::class.java)?.notify(41800, notif)
                        prefs.edit().putString("last_formed_notified", key).apply()
                    }
                }
            }
        }
        checkNoWickPossibilityBg(appCtx, loader)
        var mt5Cfg = loader.loadMt5Config()
        if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
            val client = MetaApiClient()
            var snap = runCatching { client.fetchSnapshot(mt5Cfg, historyDays = 2) }.getOrNull()
            if ((snap == null || snap.error != null) && mt5Cfg.ntfyTopic.isNotBlank()) {
                val discovered = runCatching { client.discoverLatestTunnelUrl(mt5Cfg.ntfyTopic) }.getOrNull()
                if (!discovered.isNullOrBlank() && discovered != mt5Cfg.localBridgeUrl.trim().trimEnd('/')) {
                    mt5Cfg = mt5Cfg.copy(localBridgeUrl = discovered)
                    loader.saveMt5Config(mt5Cfg)
                    snap = runCatching { client.fetchSnapshot(mt5Cfg, historyDays = 2) }.getOrNull()
                }
            }
            snap?.let { PriceTouchNotifier.checkMt5Milestones(appCtx, it) }
            runCatching { client.fetchAutoStatus(mt5Cfg) }.getOrNull()?.let { autoSt ->
                updateActiveRunnerTypesCache(appCtx, autoSt.runners)
                PriceTouchNotifier.notifyAutoEvents(
                    appCtx,
                    autoSt.events,
                    autoSt.runners.filter { it.enabled }.map { it.strategyType }.toSet()
                )
            }
        }
        BtcLabWidgetProvider.updateAllWidgets(appCtx)
    }

    suspend fun runPeriodicScanNow(context: Context) {
        val appCtx = context.applicationContext
        val loader = RepoDataLoader(appCtx)
        val m1 = brokerM1(loader, 120)
        val h1 = brokerBars(loader, 60, 48)
        if (h1.isNotEmpty()) {
            val archived = loader.loadCachedCandles("1h")
            val merged = loader.mergeCandles(archived, h1).takeLast(5_000)
            loader.saveCandlesBinary("1h", merged)
            val lastCandle = m1.lastOrNull()
            val lastPrice = lastCandle?.close ?: merged.lastOrNull()?.close
            if (lastPrice != null) {
                val drawings = loader.loadUserDrawings("BTCUSDT")
                val snap = loader.loadTokyoSnapshot()
                PriceTouchNotifier.checkPriceCrosses(
                    appCtx,
                    lastPrice,
                    drawings,
                    snap,
                    loader.loadTokyoAlertsConfig().enabled && isRunnerTypeActiveInCache(appCtx, "FOUR_ZONE")
                )
                val customAlerts = loader.loadPriceAlerts("BTCUSDT")
                if (customAlerts.isNotEmpty()) {
                    val trig = PriceTouchNotifier.checkCustomPriceAlerts(
                        appCtx, "BTCUSDT", lastPrice, customAlerts, lastCandle?.low, lastCandle?.high
                    )
                    if (trig.isNotEmpty()) {
                        val trigIds = trig.map { it.id }.toSet()
                        val remaining = customAlerts.filterNot { it.id in trigIds }
                        loader.savePriceAlerts("BTCUSDT", remaining)
                        runCatching { MetaApiClient().pushPriceAlertsToBridge(loader.loadMt5Config(), remaining) }
                    }
                }
            }
        }
        checkNoWickPossibilityBg(appCtx, loader)
        var mt5Cfg = loader.loadMt5Config()
        if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
            val client = MetaApiClient()
            var snap = runCatching { client.fetchSnapshot(mt5Cfg, historyDays = 2) }.getOrNull()
            if ((snap == null || snap.error != null) && mt5Cfg.ntfyTopic.isNotBlank()) {
                val discovered = runCatching { client.discoverLatestTunnelUrl(mt5Cfg.ntfyTopic) }.getOrNull()
                if (!discovered.isNullOrBlank() && discovered != mt5Cfg.localBridgeUrl.trim().trimEnd('/')) {
                    mt5Cfg = mt5Cfg.copy(localBridgeUrl = discovered)
                    loader.saveMt5Config(mt5Cfg)
                    snap = runCatching { client.fetchSnapshot(mt5Cfg, historyDays = 2) }.getOrNull()
                }
            }
            snap?.let { PriceTouchNotifier.checkMt5Milestones(appCtx, it) }
            runCatching { client.fetchAutoStatus(mt5Cfg) }.getOrNull()?.let { autoSt ->
                updateActiveRunnerTypesCache(appCtx, autoSt.runners)
                PriceTouchNotifier.notifyAutoEvents(
                    appCtx,
                    autoSt.events,
                    autoSt.runners.filter { it.enabled }.map { it.strategyType }.toSet()
                )
            }
        }
        BtcLabWidgetProvider.updateAllWidgets(appCtx)
    }

    suspend fun runPreSessionHealthCheck(context: Context, forceNotify: Boolean = false): String {
        val appCtx = context.applicationContext
        val mt5Cfg = RepoDataLoader(appCtx).loadMt5Config()
        val health = MetaApiClient().fetchBridgeHealth(mt5Cfg)
        val istFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(IST)
        val timeLabel = istFmt.format(Instant.now())
        val statusMsg = if (health.healthy) {
            "Last Pre-Session Check: OK ($timeLabel IST · ${health.stateAgeSeconds?.toInt() ?: 0}s lag)"
        } else {
            "⚠️ Pre-Session MT5 ($timeLabel IST): ${health.diagnostic}"
        }
        appCtx.getSharedPreferences(WATCHDOG_PREFS, Context.MODE_PRIVATE)
            .edit().putString("last_pre_session_status", statusMsg).apply()

        val shouldNotify = (!health.healthy || isPreSessionNotifyHealthy(appCtx) || forceNotify) && PriceTouchNotifier.isEnabled(appCtx)
        if (shouldNotify) {
            PriceTouchNotifier.ensureChannel(appCtx)
            val intent = Intent(appCtx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(appCtx, 41809, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val title = if (health.healthy) "✅ Pre-Session MT5 Ready ($timeLabel IST)" else "⚠️ Pre-Session MT5 Alert ($timeLabel IST)"
            val notif = Notification.Builder(appCtx, PriceTouchNotifier.activeChannelId(appCtx))
                .setSmallIcon(if (health.healthy) android.R.drawable.ic_dialog_info else android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(health.diagnostic)
                .setStyle(Notification.BigTextStyle().bigText(statusMsg))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            appCtx.getSystemService(NotificationManager::class.java)?.notify(41809, notif)
        }
        return statusMsg
    }

    fun postWeekendReminder(context: Context) {
        if (!canNotify(context)) return
        if (!RepoDataLoader(context).loadTokyoAlertsConfig().enabled || !isRunnerTypeActiveInCache(context, "FOUR_ZONE")) return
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
        val appCtx = context.applicationContext
        when (intent.action) {
            "com.btcusdt.lab.TOKYO_WEEKEND_FLAT" -> {
                TokyoBackgroundScheduler.postWeekendReminder(appCtx)
                TokyoBackgroundScheduler.scheduleAll(appCtx)
                return
            }
            "com.btcusdt.lab.MAC_WATCHDOG",
            "com.btcusdt.lab.PRE_SESSION_HEALTH",
            "com.btcusdt.lab.TOKYO_FORMATION",
            "com.btcusdt.lab.PERIODIC_SCAN" -> {
                val pending = goAsync()
                val pm = appCtx.getSystemService(android.os.PowerManager::class.java)
                val wl = pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "btclab:alarm_wake")?.apply {
                    acquire(25_000L)
                }
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        when (intent.action) {
                            "com.btcusdt.lab.MAC_WATCHDOG" -> {
                                if (TokyoBackgroundScheduler.isWatchdogEnabled(appCtx)) {
                                    TokyoBackgroundScheduler.runMacWatchdogCheck(appCtx, forceNotifyOnOffline = true)
                                }
                            }
                            "com.btcusdt.lab.PRE_SESSION_HEALTH" -> {
                                if (TokyoBackgroundScheduler.isWatchdogEnabled(appCtx)) {
                                    TokyoBackgroundScheduler.runPreSessionHealthCheck(appCtx)
                                }
                            }
                            "com.btcusdt.lab.TOKYO_FORMATION" -> {
                                TokyoBackgroundScheduler.runFormationCheckNow(appCtx)
                            }
                            "com.btcusdt.lab.PERIODIC_SCAN" -> {
                                TokyoBackgroundScheduler.runPeriodicScanNow(appCtx)
                            }
                        }
                    } finally {
                        TokyoBackgroundScheduler.scheduleAll(appCtx)
                        runCatching { if (wl?.isHeld == true) wl.release() }
                        pending.finish()
                    }
                }
                return
            }
        }
        TokyoBackgroundScheduler.scheduleAll(appCtx)
    }
}

class BackgroundMacWatchdogJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (TokyoBackgroundScheduler.isWatchdogEnabled(applicationContext)) {
                    TokyoBackgroundScheduler.runMacWatchdogCheck(applicationContext, forceNotifyOnOffline = true)
                }
            } finally {
                TokyoBackgroundScheduler.scheduleAll(applicationContext)
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}

class BackgroundTokyoAlertJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val loader = RepoDataLoader(applicationContext)
                val cfg = loader.loadTokyoAlertsConfig()
                if (cfg.enabled && TokyoBackgroundScheduler.isRunnerTypeActiveInCache(applicationContext, "FOUR_ZONE")) {
                    val nowMs = System.currentTimeMillis()
                    val formedMs = TokyoPlanEngine.latestClosedWeekdayFormation(nowMs)
                    val startMs = formedMs - 480L * 60_000L
                    val candles = TokyoBackgroundScheduler.brokerM1(loader, 1000)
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
                TokyoBackgroundScheduler.checkNoWickPossibilityBg(applicationContext, loader)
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
                val m1 = TokyoBackgroundScheduler.brokerM1(loader, 120)
                val h1 = TokyoBackgroundScheduler.brokerBars(loader, 60, 48)
                if (h1.isNotEmpty()) {
                    val archived = loader.loadCachedCandles("1h")
                    val merged = loader.mergeCandles(archived, h1).takeLast(5_000)
                    loader.saveCandlesBinary("1h", merged)
                    val lastCandle = m1.lastOrNull()
                    val lastPrice = lastCandle?.close ?: merged.lastOrNull()?.close
                    if (lastPrice != null) {
                        val drawings = loader.loadUserDrawings("BTCUSDT")
                        val snap = loader.loadTokyoSnapshot()
                        PriceTouchNotifier.checkPriceCrosses(
                            applicationContext,
                            lastPrice,
                            drawings,
                            snap,
                            loader.loadTokyoAlertsConfig().enabled && TokyoBackgroundScheduler.isRunnerTypeActiveInCache(applicationContext, "FOUR_ZONE")
                        )
                        val customAlerts = loader.loadPriceAlerts("BTCUSDT")
                        if (customAlerts.isNotEmpty()) {
                            val trig = PriceTouchNotifier.checkCustomPriceAlerts(
                                applicationContext, "BTCUSDT", lastPrice, customAlerts, lastCandle?.low, lastCandle?.high
                            )
                            if (trig.isNotEmpty()) {
                                val trigIds = trig.map { it.id }.toSet()
                                val remaining = customAlerts.filterNot { it.id in trigIds }
                                loader.savePriceAlerts("BTCUSDT", remaining)
                                runCatching { MetaApiClient().pushPriceAlertsToBridge(loader.loadMt5Config(), remaining) }
                            }
                        }
                    }
                }
                TokyoBackgroundScheduler.checkNoWickPossibilityBg(applicationContext, loader)
                BtcLabWidgetProvider.updateAllWidgets(applicationContext)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
