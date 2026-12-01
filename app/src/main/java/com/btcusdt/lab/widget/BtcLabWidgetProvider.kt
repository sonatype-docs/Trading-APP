package com.btcusdt.lab.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.btcusdt.lab.MainActivity
import com.btcusdt.lab.R
import com.btcusdt.lab.data.RepoDataLoader

/**
 * Glanceable Android Home Screen Widget showing live BTC/USDT price,
 * today's Tokyo/Gap range, active Zone B/C levels, and latest Strategy Net P&L.
 */
class BtcLabWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, BtcLabWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, mgr, id)
            }
        }

        fun updateWidgetState(
            context: Context,
            price: Double?,
            chgPct: Double?,
            strategyNet: Double?,
            winRate: Double?
        ) {
            val prefs = context.getSharedPreferences("btc_lab_widget_v1", Context.MODE_PRIVATE)
            prefs.edit().apply {
                if (price != null) putFloat("price", price.toFloat())
                if (chgPct != null) putFloat("chg", chgPct.toFloat())
                if (strategyNet != null) putFloat("net", strategyNet.toFloat())
                if (winRate != null) putFloat("wr", winRate.toFloat())
            }.apply()
            updateAllWidgets(context)
        }

        private fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_btc_lab)
            val prefs = context.getSharedPreferences("btc_lab_widget_v1", Context.MODE_PRIVATE)
            val price = prefs.getFloat("price", 0f)
            val chg = prefs.getFloat("chg", 0f)
            val net = prefs.getFloat("net", 0f)
            val wr = prefs.getFloat("wr", 0f)

            val snap = runCatching { RepoDataLoader(context).loadTokyoSnapshot() }.getOrNull()

            val priceText = if (price > 0f) "$%.2f (%s%.2f%%)".format(price, if (chg >= 0) "+" else "", chg) else "Tap to sync BTC/USDT"
            val gapText = if (snap != null) "Gap: %.2f – %.2f".format(snap.gapLow, snap.gapHigh) else "Tokyo/Gap: Open app to sync"
            val zoneText = if (snap != null && snap.orders.isNotEmpty()) {
                snap.orders.joinToString(" | ") { "${it.zone} ${it.side.take(1)} %.0f".format(it.entryPrice) }
            } else {
                "B/C Zones: Pending 12:30 IST"
            }
            val pnlText = if (net != 0f) "Strategy Net: %s$%.2f • WR %.1f%%".format(if (net >= 0) "+" else "-", kotlin.math.abs(net), wr) else "Strategy Net: Tap to open"

            views.setTextViewText(R.id.widget_price, priceText)
            views.setTextViewText(R.id.widget_gap, gapText)
            views.setTextViewText(R.id.widget_zones, zoneText)
            views.setTextViewText(R.id.widget_pnl, pnlText)

            val intent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(context, 41900, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            val panicIntent = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_PANIC_DIALOG, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val panicPi = PendingIntent.getActivity(context, 41901, panicIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_panic_btn, panicPi)

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
