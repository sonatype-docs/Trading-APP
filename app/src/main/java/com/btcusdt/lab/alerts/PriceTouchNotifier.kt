package com.btcusdt.lab.alerts

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import com.btcusdt.lab.MainActivity
import com.btcusdt.lab.R
import com.btcusdt.lab.model.Mt5Snapshot
import com.btcusdt.lab.model.PriceAlert
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Monitors live BTC/USDT price against user-drawn Horizontal lines, Trendlines,
 * Fibonacci levels (0.382 / 0.5 / 0.618 / 0.786), and active Zone B/C entry prices.
 * Fires local Android notifications when price crosses a level (with per-level cooldown).
 */
object PriceTouchNotifier {
    const val CHANNEL_ID = "price-touch-alerts"
    private const val CHANNEL_BELL_DEFAULT = "price-touch-bell-v1"
    private const val CHANNEL_SILENT = "price-touch-silent-v1"
    private const val PREFS_NAME = "btc_lab_price_touch_v1"
    private const val KEY_SOUND_URI = "alert_sound_uri"
    private const val KEY_SOUND_LABEL = "alert_sound_label"
    private const val SOUND_SILENT = "silent"
    private const val DEFAULT_BELL_LABEL = "Unique Trading Bell"
    private const val COOLDOWN_MS = 15 * 60_000L

    private var prevPrice: Double? = null
    private val prevPriceBySymbol = ConcurrentHashMap<String, Double>()

    private fun canonicalAlertSymbol(symbol: String): String = when (symbol.uppercase().trim()) {
        "BTCUSD", "BTCUSDT" -> "BTC"
        "XAUUSD", "XAUUSDT" -> "XAU"
        "XAGUSD", "XAGUSDT" -> "XAG"
        "NDX100", "USTEC", "NAS100" -> "NDX100"
        "SPX500", "US500" -> "SPX500"
        else -> symbol.uppercase().trim()
    }

    /**
     * Checks custom one-shot PriceAlerts for [symbol] against [currentPrice] (plus optional live M1 [barLow]/[barHigh] wick).
     * Persists the last seen price across restarts so background/cold-start polls never miss a cross.
     * Fires a high-priority notification for each crossed alert and returns the triggered list
     * so the caller can remove them immediately.
     */
    fun checkCustomPriceAlerts(
        context: Context,
        symbol: String,
        currentPrice: Double,
        alerts: List<PriceAlert>,
        barLow: Double? = null,
        barHigh: Double? = null
    ): List<PriceAlert> {
        if (currentPrice <= 0.0) return emptyList()
        val canon = canonicalAlertSymbol(symbol)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevKey = "last_custom_px_$canon"
        val prev = prevPriceBySymbol.put(canon, currentPrice)
            ?: prefs.getString(prevKey, null)?.toDoubleOrNull()
        prefs.edit().putString(prevKey, currentPrice.toString()).apply()

        val bounds = ArrayList<Double>(4).apply {
            if (prev != null && prev > 0.0) add(prev)
            add(currentPrice)
            if (barLow != null && barLow > 0.0) add(barLow)
            if (barHigh != null && barHigh > 0.0) add(barHigh)
        }
        if (bounds.size < 2 || alerts.isEmpty()) return emptyList()

        val lo = bounds.min()
        val hi = bounds.max()
        val triggered = alerts.filter { canonicalAlertSymbol(it.symbol) == canon && it.price in lo..hi }
        if (triggered.isEmpty()) return emptyList()

        if (canPost(context)) {
            for (alert in triggered) {
                val labelSym = alert.symbol.ifBlank { symbol }
                postNotification(
                    context = context,
                    notifId = alert.id.hashCode(),
                    title = "$labelSym Price Alert Triggered",
                    body = "$labelSym crossed ${"%.2f".format(alert.price)} (now ${"%.2f".format(currentPrice)})"
                )
            }
        }
        return triggered
    }

    fun defaultBellUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.price_alert_bell}")

    fun getSelectedSoundUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SOUND_URI, null)
        return when {
            raw.isNullOrBlank() -> defaultBellUri(context)
            raw == SOUND_SILENT -> null
            else -> Uri.parse(raw)
        }
    }

    fun getSelectedSoundLabel(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SOUND_URI, null)
        if (raw.isNullOrBlank()) return DEFAULT_BELL_LABEL
        if (raw == SOUND_SILENT) return "Silent"
        return prefs.getString(KEY_SOUND_LABEL, null)?.takeIf { it.isNotBlank() } ?: "System Notification"
    }

    fun isUsingDefaultBell(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SOUND_URI, null).isNullOrBlank()

    fun resetToDefaultBell(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SOUND_URI)
            .putString(KEY_SOUND_LABEL, DEFAULT_BELL_LABEL)
            .apply()
        ensureChannel(context)
    }

    fun setCustomSystemSound(context: Context, uri: Uri?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (uri == null) {
            prefs.edit()
                .putString(KEY_SOUND_URI, SOUND_SILENT)
                .putString(KEY_SOUND_LABEL, "Silent")
                .apply()
        } else {
            val label = runCatching {
                RingtoneManager.getRingtone(context, uri)?.getTitle(context)
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "System Notification"
            prefs.edit()
                .putString(KEY_SOUND_URI, uri.toString())
                .putString(KEY_SOUND_LABEL, label)
                .apply()
        }
        ensureChannel(context)
    }

    fun activeChannelId(context: Context): String {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SOUND_URI, null)
        return when {
            raw.isNullOrBlank() -> CHANNEL_BELL_DEFAULT
            raw == SOUND_SILENT -> CHANNEL_SILENT
            else -> "price-touch-snd-${raw.hashCode().toUInt().toString(16)}"
        }
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val targetId = activeChannelId(context)
        nm.notificationChannels
            .filter { it.id != targetId && (it.id == CHANNEL_ID || it.id.startsWith("price-touch-")) }
            .forEach { nm.deleteNotificationChannel(it.id) }
        if (nm.getNotificationChannel(targetId) == null) {
            val channel = NotificationChannel(
                targetId,
                "Price & Zone Touch Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(getSelectedSoundUri(context), attrs)
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun sendTestAlertNotification(context: Context): Boolean {
        if (canPost(context)) {
            postNotification(
                context = context,
                notifId = 41999,
                title = "Price Alert Sound Test",
                body = "Active sound: ${getSelectedSoundLabel(context)}"
            )
            return true
        }
        val uri = getSelectedSoundUri(context) ?: return false
        return runCatching {
            RingtoneManager.getRingtone(context, uri)?.play()
            true
        }.getOrDefault(false)
    }

    fun checkPriceCrosses(
        context: Context,
        currentPrice: Double,
        drawings: List<VelaDrawing>,
        tokyoSnapshot: TokyoAlertSnapshot?,
        tokyoAlertsEnabled: Boolean = false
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
        if (tokyoAlertsEnabled) tokyoSnapshot?.orders?.forEach { ord ->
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

    val ALERTABLE_AUTO_KINDS = setOf(
        "MARGIN_ARM", "PLACED", "PARTIAL_TP", "BE_MOVED", "CARRY_CLOSE", "CANCELLED",
        "OCA_CANCEL", "NEWS_PAUSE", "NEWS_RESUME",
        "DRY_PLACE", "DRY_PARTIAL", "DRY_BE", "DRY_CLOSE", "DRY_CANCEL",
        "NW_PLAN", "NW_PLACED", "NW_BE", "DRY_NW",
        "LS_PLACED", "LS_SL_TRAIL", "LS_SL_BE",
        "EMA5_PLACED", "ENTRY_FOUND", "ENTRY_FILLED", "BE_TRIGGERED", "TP_HIT", "SL_HIT", "BE_CLOSED", "AUTO_RESUMED"
    )

    private val FOUR_ZONE_ONLY_KINDS = setOf("MARGIN_ARM", "PARTIAL_TP", "CARRY_CLOSE", "OCA_CANCEL", "DRY_PARTIAL")
    private val NO_WICK_ONLY_KINDS = setOf("NW_PLAN", "NW_PLACED", "NW_BE", "DRY_NW")
    private val LIQ_SWEEP_ONLY_KINDS = setOf("LS_PLACED", "LS_SL_TRAIL", "LS_SL_BE")
    private val FIVE_EMA_ONLY_KINDS = setOf("EMA5_PLACED")

    fun notifyAutoEvents(
        context: Context,
        events: List<com.btcusdt.lab.model.Mt5AutoEvent>,
        activeRunnerTypes: Set<String> = emptySet()
    ) {
        if (!isEnabled(context)) return
        val normalized = activeRunnerTypes.map { it.uppercase() }.toSet()
        events.take(8).forEach { ev ->
            if (ev.kind !in ALERTABLE_AUTO_KINDS) return@forEach
            val blocked = when {
                ev.kind in FOUR_ZONE_ONLY_KINDS -> "FOUR_ZONE" !in normalized
                ev.kind in NO_WICK_ONLY_KINDS -> "NO_WICK" !in normalized
                ev.kind in LIQ_SWEEP_ONLY_KINDS -> "LIQUIDITY_SWEEP" !in normalized
                ev.kind in FIVE_EMA_ONLY_KINDS -> "FIVE_EMA" !in normalized
                else -> false
            }
            if (blocked) return@forEach
            val key = "${ev.timeIst}_${ev.kind}_${ev.message}"
            notifyAutoEvent(context, key, "BTC Lab Auto • ${ev.kind}", ev.message)
        }
    }

    fun notifyAutoEvent(context: Context, eventKey: String, title: String, body: String) {
        if (!canPost(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seenKey = "auto_seen_${eventKey.hashCode()}"
        if (prefs.getBoolean(seenKey, false)) return
        prefs.edit().putBoolean(seenKey, true).apply()
        ensureChannel(context)
        postNotification(context, 9000 + (eventKey.hashCode() and 0x0FFF), title, body)
    }

    /**
     * Checks live MT5 open positions and recently closed deals for +1.0R, +1.5R (BE trigger),
     * SL-moved-to-BE, TP hit, or SL hit milestones and fires deduplicated notifications.
     */
    fun checkMt5Milestones(context: Context, snap: Mt5Snapshot) {
        if (snap.account == null || snap.error != null || !isEnabled(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevOpen = prefs.getStringSet("mt5_prev_open_ids", emptySet())?.toSet() ?: emptySet()
        val currentIds = snap.positions.map { it.id }.toSet()

        fun fmtUsd(v: Double): String = if (v >= 0) "+$${"%.2f".format(v)}" else "-$${"%.2f".format(abs(v))}"

        // 1. Open positions: newly opened, +1.0R, +1.5R (BE Trigger), and SL moved to BE
        for (pos in snap.positions) {
            val isBuy = pos.type.contains("BUY", ignoreCase = true)
            val sl = pos.stopLoss ?: 0.0
            val netUsd = pos.profit + pos.swap + pos.commission
            if (pos.id !in prevOpen) {
                notifyAutoEvent(
                    context,
                    "mt5_${pos.id}_opened",
                    "🟢 ${pos.symbol} #${pos.id} Opened (${if (isBuy) "BUY" else "SELL"})",
                    "${pos.volume} lots @ ${"%.2f".format(pos.openPrice)} • SL ${pos.stopLoss?.let { "%.2f".format(it) } ?: "—"} • TP ${pos.takeProfit?.let { "%.2f".format(it) } ?: "—"}"
                )
            }
            val rKey = "mt5_init_r_${pos.id}"
            var initR = prefs.getFloat(rKey, 0f).toDouble()
            val curDist = if (sl > 0.0) abs(pos.openPrice - sl) else 0.0
            if (initR <= 1.0 && curDist > 1.0) {
                initR = curDist
                prefs.edit().putFloat(rKey, initR.toFloat()).apply()
            }
            if (initR > 1.0) {
                val move = if (isBuy) pos.currentPrice - pos.openPrice else pos.openPrice - pos.currentPrice
                val rMult = move / initR
                if (rMult >= 1.0) {
                    notifyAutoEvent(
                        context,
                        "mt5_${pos.id}_1_0R",
                        "📈 ${pos.symbol} #${pos.id} hit +1.0R",
                        "${if (isBuy) "BUY" else "SELL"} ${pos.volume} lots • Net ${fmtUsd(netUsd)} (${"%.2f".format(rMult)}R)"
                    )
                }
                if (rMult >= 1.5) {
                    notifyAutoEvent(
                        context,
                        "mt5_${pos.id}_1_5R",
                        "🛡️ ${pos.symbol} #${pos.id} hit +1.5R (BE Trigger)",
                        "${if (isBuy) "BUY" else "SELL"} ${pos.volume} lots • Net ${fmtUsd(netUsd)} (${"%.2f".format(rMult)}R)"
                    )
                }
                val atBe = sl > 0.0 && ((isBuy && sl >= pos.openPrice - 0.5) || (!isBuy && sl <= pos.openPrice + 0.5))
                if (atBe) {
                    notifyAutoEvent(
                        context,
                        "mt5_${pos.id}_be_moved",
                        "🔒 ${pos.symbol} #${pos.id} moved to Breakeven",
                        "Entry ${"%.2f".format(pos.openPrice)} • SL ${"%.2f".format(sl)} • Net ${fmtUsd(netUsd)}"
                    )
                }
            }
        }

        // 2. Positions that just closed since last poll -> TP / SL / BE exit alert
        val closedIds = prevOpen - currentIds
        for (pid in closedIds) {
            val outDeal = snap.deals.firstOrNull {
                it.positionId == pid && it.entryType.contains("OUT", ignoreCase = true)
            } ?: continue
            val netUsd = outDeal.profit + outDeal.commission + outDeal.swap
            val title = when {
                netUsd > 1.0 -> "🎯 ${outDeal.symbol} #$pid Closed in Profit (${fmtUsd(netUsd)})"
                netUsd < -1.0 -> "🛑 ${outDeal.symbol} #$pid Hit SL (${fmtUsd(netUsd)})"
                else -> "⚖️ ${outDeal.symbol} #$pid Closed at BE (${fmtUsd(netUsd)})"
            }
            notifyAutoEvent(
                context,
                "mt5_${pid}_closed_${outDeal.id}",
                title,
                "Exit @ ${"%.2f".format(outDeal.price)} • ${outDeal.volume} lots • Net ${fmtUsd(netUsd)}"
            )
        }

        prefs.edit().putStringSet("mt5_prev_open_ids", currentIds).apply()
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
        val notif = Notification.Builder(context, activeChannelId(context))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(notifId, notif)
    }
}
