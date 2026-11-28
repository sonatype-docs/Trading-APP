package com.btcusdt.lab.alerts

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
import com.btcusdt.lab.model.PriceAlert
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Monitors live BTC/USDT price against user-drawn Horizontal lines, Trendlines,
 * Fibonacci levels (0.382 / 0.5 / 0.618 / 0.786), and active Zone B/C entry prices.
 * Fires local Android notifications when price crosses a level (with per-level cooldown).
 */
object PriceTouchNotifier {
    const val CHANNEL_ID = "price-touch-alerts"
    private const val PREFS_NAME = "btc_lab_price_touch_v1"
    private const val COOLDOWN_MS = 15 * 60_000L

    private var prevPrice: Double? = null
    private val prevPriceBySymbol = ConcurrentHashMap<String, Double>()

    /**
     * Checks custom one-shot PriceAlerts for [symbol] against [currentPrice].
     * Fires a high-priority notification for each crossed alert and returns the triggered list
     * so the caller can remove them immediately.
     */
    fun checkCustomPriceAlerts(
        context: Context,
        symbol: String,
        currentPrice: Double,
        alerts: List<PriceAlert>
    ): List<PriceAlert> {
        val prev = prevPriceBySymbol.put(symbol, currentPrice)
        if (prev == null || alerts.isEmpty()) return emptyList()

        val lo = min(prev, currentPrice)
        val hi = max(prev, currentPrice)
        val triggered = alerts.filter { it.symbol == symbol && it.price in lo..hi }
        if (triggered.isEmpty()) return emptyList()

        if (canPost(context)) {
            for (alert in triggered) {
                postNotification(
                    context = context,
                    notifId = alert.id.hashCode(),
                    title = "$symbol Price Alert Triggered",
                    body = "$symbol crossed ${"%.2f".format(alert.price)} (now ${"%.2f".format(currentPrice)})"
                )
            }
        }
        return triggered
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Price & Zone Touch Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
    }

    fun checkPriceCrosses(
        context: Context,
        currentPrice: Double,
        drawings: List<VelaDrawing>,
        tokyoSnapshot: TokyoAlertSnapshot?
    ) {
        val prev = prevPrice
        prevPrice = currentPrice
        if (prev == null || prev == currentPrice) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("price_touch_enabled", true)) return
        if (!canPost(context)) return

        val now = System.currentTimeMillis()
        val lo = min(prev, currentPrice)
        val hi = max(prev, currentPrice)

        fun tryAlert(key: String, title: String, body: String) {
            val lastFired = prefs.getLong("cool_$key", 0L)
            if (now - lastFired < COOLDOWN_MS) return
            prefs.edit().putLong("cool_$key", now).apply()
            postNotification(context, key.hashCode(), title, body)
        }

        // 1. User Drawings (Horizontal, Trendline slope, Fibonacci levels)
        for (d in drawings) {
            when (d.tool) {
                VelaDrawingTool.HORIZONTAL -> {
                    if (d.p1 in lo..hi) {
                        tryAlert(
                            "h_${d.id}",
                            "Price Crossed Horizontal Level",
                            "BTC/USDT crossed %.2f".format(d.p1)
                        )
                    }
                }
                VelaDrawingTool.TRENDLINE -> {
                    val dt = (d.t2Ms - d.t1Ms).toDouble()
                    if (kotlin.math.abs(dt) > 1.0) {
                        val projected = d.p1 + ((now - d.t1Ms).toDouble() / dt) * (d.p2 - d.p1)
                        if (projected in lo..hi) {
                            tryAlert(
                                "tl_${d.id}",
                                "Price Crossed Trendline",
                                "BTC/USDT touched trendline near %.2f".format(projected)
                            )
                        }
                    }
                }
                VelaDrawingTool.FIBONACCI -> {
                    val high = max(d.p1, d.p2)
                    val low = min(d.p1, d.p2)
                    val span = high - low
                    for (ratio in listOf(0.382, 0.5, 0.618, 0.786)) {
                        val lvl = low + span * ratio
                        if (lvl in lo..hi) {
                            tryAlert(
                                "fib_${d.id}_$ratio",
                                "Price Touched Fib %.3f".format(ratio),
                                "BTC/USDT crossed Fib %.3f at %.2f".format(ratio, lvl)
                            )
                        }
                    }
                }
                else -> {}
            }
        }

        // 2. Active Zone B/C Entry Levels
        tokyoSnapshot?.orders?.forEach { ord ->
            if (ord.entryPrice in lo..hi) {
                tryAlert(
                    "zone_${tokyoSnapshot.formedMs}_${ord.zone}",
                    "Zone ${ord.zone} Entry Touched!",
                    "BTC/USDT reached Zone ${ord.zone} (${ord.side}) entry at %.2f".format(ord.entryPrice)
                )
            }
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("price_touch_enabled", enabled).apply()
    }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("price_touch_enabled", true)

    fun notifyAutoEvent(context: Context, eventKey: String, title: String, body: String) {
        if (!canPost(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seenKey = "auto_seen_${eventKey.hashCode()}"
        if (prefs.getBoolean(seenKey, false)) return
        prefs.edit().putBoolean(seenKey, true).apply()
        ensureChannel(context)
        postNotification(context, 9000 + (eventKey.hashCode() and 0x0FFF), title, body)
    }

    private fun canPost(context: Context): Boolean {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }

    private fun postNotification(context: Context, notifId: Int, title: String, body: String) {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            context, notifId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(notifId, notif)
    }
}
