package com.btcusdt.lab.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.btcusdt.lab.MainActivity
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.TokyoAlertsConfig
import com.btcusdt.lab.model.TokyoZoneAlertOrder
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Exact Kotlin port of TokyoPlan.java & TokyoAlerts.java.
 * Computes 12:30 IST formation timestamps, Friday midnight IST expiry caps,
 * 480-minute FundingPips MT5 M1 Tokyo+Gap ranges, and PineTS half-tick rounded Zone B/C levels.
 */
object TokyoPlanEngine {

    private const val MINUTE_MS = 60_000L
    private const val DAY_MS = 86_400_000L
    const val CHANNEL_ID = "tokyo-london-bc"
    private val IST_ZONE = ZoneId.of("Asia/Kolkata")
    private val TICK_THRESHOLD = BigDecimal("0.4999999999")

    fun formation(nowMs: Long): Long = Instant.ofEpochMilli(nowMs)
        .atZone(IST_ZONE)
        .toLocalDate()
        .atTime(12, 30)
        .atZone(IST_ZONE)
        .toInstant()
        .toEpochMilli()

    fun isWeekday(timeMs: Long): Boolean {
        val day = Instant.ofEpochMilli(timeMs).atZone(IST_ZONE).dayOfWeek.value
        return day <= 5
    }

    fun nextFormation(nowMs: Long): Long {
        var next = formation(nowMs)
        if (next <= nowMs) next += DAY_MS
        while (!isWeekday(next)) next += DAY_MS
        return next
    }

    fun expiry(formedMs: Long, minutes: Int, fridayFlat: Boolean): Long {
        val normal = formedMs + minutes * MINUTE_MS
        val isFriday = Instant.ofEpochMilli(formedMs).atZone(IST_ZONE).dayOfWeek == DayOfWeek.FRIDAY
        return if (fridayFlat && isFriday) min(normal, formedMs + 690 * MINUTE_MS) else normal
    }

    fun activeFormation(nowMs: Long, maxExpiryMinutes: Int, fridayFlat: Boolean): Long {
        var formed = formation(nowMs)
        if (formed > nowMs) formed -= DAY_MS
        return if (isWeekday(formed) && nowMs < expiry(formed, maxExpiryMinutes, fridayFlat)) formed else -1L
    }

    fun latestClosedWeekdayFormation(nowMs: Long): Long {
        var formed = formation(nowMs)
        if (formed > nowMs) formed -= DAY_MS
        while (!isWeekday(formed)) formed -= DAY_MS
        return formed
    }

    fun precision(value: Double): Double =
        if (kotlin.math.abs(value) * 1e10 < 9007199254740992.0) {
            floor(value * 1e10 + 0.5) / 1e10
        } else value

    fun tick(value: Double): Double {
        val units = BigDecimal(kotlin.math.abs(value)).multiply(BigDecimal.valueOf(100))
        var whole = units.setScale(0, RoundingMode.DOWN)
        if (units.subtract(whole).compareTo(TICK_THRESHOLD) >= 0) {
            whole = whole.add(BigDecimal.ONE)
        }
        return sign(value) * whole.toDouble() / 100.0
    }

    fun fib(lo: Double, hi: Double, level: Double): Double =
        tick(precision(lo + precision(precision(hi - lo) * level)))

    fun prices(
        lo: Double,
        hi: Double,
        entryFib: Double,
        stopFib: Double,
        targetFib: Double,
        buffer: Double,
        isBuy: Boolean
    ): Triple<Double, Double, Double> {
        val s = if (isBuy) 1.0 else -1.0
        val entry = tick(precision(fib(lo, hi, entryFib) + s * buffer))
        val stop = tick(precision(fib(lo, hi, stopFib) - s * buffer))
        val target = fib(lo, hi, targetFib)
        require(
            entry.isFinite() && stop.isFinite() && target.isFinite() &&
                entry > 0.0 && stop > 0.0 && target > 0.0 &&
                s * (entry - stop) > 0.0 && s * (target - entry) > 0.0
        ) {
            "Invalid entry / SL / TP geometry"
        }
        return Triple(entry, stop, target)
    }

    fun validateConfig(cfg: TokyoAlertsConfig) {
        val sym = cfg.brokerSymbol.trim()
        require(sym.matches(Regex("[A-Za-z0-9._#-]{1,40}"))) {
            "Enter a valid broker symbol (e.g. BTCUSD)"
        }
        require(cfg.riskUsdt > 0.0 && cfg.bufferPoints >= 0.0 && cfg.lateMinutes in 1..120) {
            "Risk must be positive; alert window must be 1–120 minutes"
        }
        require(cfg.bEnabled || cfg.cEnabled) {
            "Enable Zone B or Zone C monitoring"
        }
        require(
            cfg.bExpiryMinutes in 1..960 && cfg.cExpiryMinutes in 1..960 &&
                cfg.bBreakEvenR >= 0.0 && cfg.cBreakEvenR >= 0.0 &&
                cfg.bGapMin <= cfg.bGapMax && cfg.cGapMin <= cfg.cGapMax
        ) {
            "Invalid zone expiry, breakeven R, or gap location bounds"
        }
    }

    fun computeSnapshot(
        candlesM1: List<Candle>,
        formedMs: Long,
        nowMs: Long,
        cfg: TokyoAlertsConfig
    ): TokyoAlertSnapshot {
        require(isWeekday(formedMs) && candlesM1.size == 480) {
            "A complete weekday Tokyo + gap session is required (480 closed M1 candles)"
        }
        val start = formedMs - 480 * MINUTE_MS
        var lo = Double.POSITIVE_INFINITY
        var hi = 0.0
        var close = 0.0

        for (i in 0 until 480) {
            val c = candlesM1[i]
            val expectedTime = start + i * MINUTE_MS
            require(c.openTimeMs == expectedTime) {
                "Incomplete or discontinuous M1 session candles at offset $i"
            }
            require(
                c.low > 0.0 && c.low <= min(c.open, c.close) && c.high >= max(c.open, c.close)
            ) {
                "Invalid OHLC bar at offset $i"
            }
            if (i >= 360) {
                lo = min(lo, c.low)
                hi = max(hi, c.high)
                close = c.close
            }
        }
        require(hi > lo) { "No tradeable 10:30–12:30 IST gap range" }
        val gapLoc = (close - lo) / (hi - lo)

        val orders = mutableListOf<TokyoZoneAlertOrder>()
        if (cfg.bEnabled && gapLoc in cfg.bGapMin..cfg.bGapMax) {
            val exp = expiry(formedMs, cfg.bExpiryMinutes, cfg.fridayFlat)
            if (nowMs < exp) {
                val (e, s, t) = prices(lo, hi, cfg.bEntryFib, cfg.bStopFib, cfg.bTargetFib, cfg.bufferPoints, true)
                orders.add(TokyoZoneAlertOrder("B", "BUY LIMIT", e, s, t, cfg.riskUsdt, cfg.bBreakEvenR, exp))
            }
        }
        if (cfg.cEnabled && gapLoc in cfg.cGapMin..cfg.cGapMax) {
            val exp = expiry(formedMs, cfg.cExpiryMinutes, cfg.fridayFlat)
            if (nowMs < exp) {
                val (e, s, t) = prices(lo, hi, cfg.cEntryFib, cfg.cStopFib, cfg.cTargetFib, cfg.bufferPoints, false)
                orders.add(TokyoZoneAlertOrder("C", "SELL LIMIT", e, s, t, cfg.riskUsdt, cfg.cBreakEvenR, exp))
            }
        }

        return TokyoAlertSnapshot(
            formedMs = formedMs,
            receivedMs = nowMs,
            source = "FundingPips MT5 BTCUSD · 480 closed M1",
            brokerSymbol = cfg.brokerSymbol.trim(),
            gapLow = lo,
            gapHigh = hi,
            gapLocation = gapLoc,
            orders = orders
        )
    }

    fun formatTicket(snapshot: TokyoAlertSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("Tokyo–London · ${snapshot.brokerSymbol}")
        sb.appendLine("Formation ${Instant.ofEpochMilli(snapshot.formedMs).atZone(IST_ZONE)}")
        sb.appendLine(
            String.format(
                Locale.US,
                "Gap %.2f – %.2f (loc %.3f)",
                snapshot.gapLow,
                snapshot.gapHigh,
                snapshot.gapLocation
            )
        )
        for (o in snapshot.orders) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%s %s · Entry %.2f · SL %.2f · TP %.2f · risk $%.2f · BE %.1fR",
                    o.zone, o.side, o.entryPrice, o.stopPrice, o.targetPrice, o.riskUsdt, o.breakEvenR
                )
            )
            sb.appendLine("Expiry ${Instant.ofEpochMilli(o.expiresMs).atZone(IST_ZONE)}")
        }
        sb.append("FundingPips MT5 M1 reference prices. Check the current broker quote and volume before manual placement.")
        return sb.toString()
    }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Tokyo–London B/C zones", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun sendTestNotification(context: Context): String {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return "Grant notification permission first"
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            41803,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("TEST · Tokyo–London B/C alerts")
            .setContentText("Notification delivery verified. No live orders are placed automatically.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(41803, notification)
        return "Test notification delivered"
    }
}
