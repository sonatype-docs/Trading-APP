package com.btcusdt.lab.alerts

import com.btcusdt.lab.model.Candle
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

data class NoWickWatchdogSignal(
    val kind: String,      // "RETEST" or "SETUP"
    val key: String,
    val side: String,      // "BUY" or "SELL"
    val entry: Double,
    val sl: Double,
    val tp: Double,
    val lots: Double,
    val riskUsd: Double,
    val ema300: Double,
    val atr21: Double,
    val take: Boolean,
    val reason: String
) {
    fun formatSummary(macOffline: Boolean): String {
        val verdict = if (take) "TAKE" else "SKIP"
        val prefix = if (macOffline) "⚠️ Mac Offline • " else ""
        return "${prefix}NW5320 $side ($kind) → $verdict ($reason)\n" +
            "Entry ${"%.2f".format(entry)} | SL ${"%.2f".format(sl)} | TP ${"%.2f".format(tp)} | Qty ${"%.2f".format(lots)} lots (~$${"%.2f".format(riskUsd)})"
    }
}

/**
 * Evaluates the live NW5320 5m No-Wick rules on the phone (used for Mac-offline fallback
 * and trade-possibility notifications with Entry, SL, TP, Qty, and TAKE/SKIP verdict).
 */
object NoWickWatchdogEngine {
    private val IST = ZoneId.of("Asia/Kolkata")
    private const val STEP_MS = 5L * 60_000L
    private const val DIR_LEN = 300
    private const val ATR_LEN = 21
    private const val SL_ATR = 1.5
    private const val TP_ATR = 2.25
    private const val MAX_LEVELS = 5

    private fun inScheduleIst(tsMs: Long): Boolean {
        val dt = Instant.ofEpochMilli(tsMs).atZone(IST)
        val dow = dt.dayOfWeek
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false
        val mins = dt.hour * 60 + dt.minute
        return mins in (11 * 60) until (15 * 60)
    }

    private fun inEntryWindow(openMs: Long): Boolean {
        val closeMs = openMs + STEP_MS - 1L
        return inScheduleIst(openMs) && inScheduleIst(closeMs)
    }

    private fun emaLast(values: List<Double>, length: Int): Double {
        if (values.isEmpty()) return 0.0
        val k = 2.0 / (length + 1.0)
        var ema = values.first()
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    private fun atrLast(bars: List<Candle>, length: Int): Double {
        if (bars.size < 2) return 0.0
        val trs = DoubleArray(bars.size)
        trs[0] = bars[0].high - bars[0].low
        for (i in 1 until bars.size) {
            val b = bars[i]
            val pc = bars[i - 1].close
            trs[i] = max(b.high - b.low, max(abs(b.high - pc), abs(b.low - pc)))
        }
        var rma = 0.0
        val n = minOf(length, trs.size)
        for (i in 0 until n) rma += trs[i]
        rma /= n.toDouble()
        for (i in n until trs.size) {
            rma = (rma * (length - 1) + trs[i]) / length.toDouble()
        }
        return rma
    }

    private data class Level(val idx: Int, val price: Double, val dir: Int)

    fun evaluateLatest(
        bars5m: List<Candle>,
        nowMs: Long,
        riskUsd: Double = 10.0
    ): NoWickWatchdogSignal? {
        val completed = bars5m.filter { it.openTimeMs + STEP_MS - 1L < nowMs }
        if (completed.size < 50) return null

        val lastBar = completed.last()
        val ema300 = emaLast(completed.map { it.close }, DIR_LEN)
        val atr21 = atrLast(completed, ATR_LEN)
        if (atr21 <= 0.0) return null

        val levels = ArrayList<Level>(MAX_LEVELS + 2)
        val tappedOnLast = ArrayList<Level>()

        for (idx in completed.indices) {
            val b = completed[idx]
            val ew = inEntryWindow(b.openTimeMs)
            val isLast = idx == completed.lastIndex

            for (n in levels.size - 1 downTo 0) {
                val lv = levels[n]
                if (idx > lv.idx && b.low <= lv.price && lv.price <= b.high) {
                    if (isLast) tappedOnLast.add(lv)
                    levels.removeAt(n)
                }
            }

            if (!isLast && ew) {
                if (b.close > b.open && abs(b.open - b.low) <= 1e-6) {
                    levels.add(Level(idx, b.low, 1))
                    if (levels.size > MAX_LEVELS) levels.removeAt(0)
                } else if (b.close < b.open && abs(b.high - b.open) <= 1e-6) {
                    levels.add(Level(idx, b.high, -1))
                    if (levels.size > MAX_LEVELS) levels.removeAt(0)
                }
            }
        }

        val windowOk = inEntryWindow(lastBar.openTimeMs)

        // Priority 1: Live Retest Tap on the latest completed 5m candle
        if (tappedOnLast.isNotEmpty() && windowOk) {
            val sorted = tappedOnLast.sortedBy { abs(lastBar.open - it.price) }
            val picked = sorted.firstOrNull { lv ->
                if (lv.dir == 1) lastBar.close > ema300 else lastBar.close < ema300
            } ?: sorted.first()

            val isBuy = picked.dir == 1
            val emaOk = if (isBuy) lastBar.close > ema300 else lastBar.close < ema300
            val entry = round(lastBar.close * 100.0) / 100.0
            val slDist = SL_ATR * atr21
            val tpDist = TP_ATR * atr21
            val sl = round((if (isBuy) entry - slDist else entry + slDist) * 100.0) / 100.0
            val tp = round((if (isBuy) entry + tpDist else entry - tpDist) * 100.0) / 100.0
            val dist = abs(entry - sl).coerceAtLeast(1e-6)
            val lots = max(0.01, round((riskUsd / dist) * 100.0) / 100.0)
            val reason = if (emaOk) {
                if (isBuy) "EMA300 bullish & 11:00–15:00 IST" else "EMA300 bearish & 11:00–15:00 IST"
            } else {
                if (isBuy) "close below EMA300" else "close above EMA300"
            }
            return NoWickWatchdogSignal(
                kind = "RETEST",
                key = "RETEST_${lastBar.openTimeMs}_${picked.idx}_${picked.dir}",
                side = if (isBuy) "BUY" else "SELL",
                entry = entry,
                sl = sl,
                tp = tp,
                lots = lots,
                riskUsd = riskUsd,
                ema300 = ema300,
                atr21 = atr21,
                take = emaOk,
                reason = reason
            )
        }

        // Priority 2: Newly formed untapped No-Wick level on the previous completed 5m candle
        if (levels.isNotEmpty() && windowOk) {
            val newest = levels.last()
            if (newest.idx == completed.size - 2) {
                val isBuy = newest.dir == 1
                val emaOk = if (isBuy) lastBar.close > ema300 else lastBar.close < ema300
                val entry = round(newest.price * 100.0) / 100.0
                val slDist = SL_ATR * atr21
                val tpDist = TP_ATR * atr21
                val sl = round((if (isBuy) entry - slDist else entry + slDist) * 100.0) / 100.0
                val tp = round((if (isBuy) entry + tpDist else entry - tpDist) * 100.0) / 100.0
                val dist = abs(entry - sl).coerceAtLeast(1e-6)
                val lots = max(0.01, round((riskUsd / dist) * 100.0) / 100.0)
                val reason = if (emaOk) {
                    "waiting 5m retest, EMA300 agrees"
                } else {
                    if (isBuy) "close below EMA300" else "close above EMA300"
                }
                return NoWickWatchdogSignal(
                    kind = "SETUP",
                    key = "SETUP_${newest.idx}_${entry}_${newest.dir}",
                    side = if (isBuy) "BUY" else "SELL",
                    entry = entry,
                    sl = sl,
                    tp = tp,
                    lots = lots,
                    riskUsd = riskUsd,
                    ema300 = ema300,
                    atr21 = atr21,
                    take = emaOk,
                    reason = reason
                )
            }
        }

        return null
    }
}
