package com.btcusdt.lab.engine

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.TimezoneMode
import java.time.Instant
import java.time.ZoneOffset

/**
 * Kotlin port of dist/hour-buckets.mjs.
 * Groups trades into 1h, 2h, 3h, 4h, or 6h entry-hour buckets in IST or UTC
 * and computes filtered performance statistics.
 */
data class HourBucketRow(
    val startHour: Int,
    val endHour: Int,
    val label: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val excludedCount: Int,
    val winRate: Double,
    val profitFactor: Double,
    val netPnl: Double,
    val brokerNet: Double,
    val maxLossStreak: Int = 0
)

object HourBucketsEngine {
    val HOUR_BUCKET_SIZES = listOf(1, 2, 3, 4, 6)
    val ALL_HOURS: Set<Int> = (0..23).toSet()

    private fun maxLossStreak(positions: List<AccountedPosition>): Int {
        var current = 0
        var longest = 0
        positions.sortedBy { it.exitMs }.forEach { p ->
            if (!p.isCountedInWinRate) return@forEach
            if (p.isLoss) {
                current++
                if (current > longest) longest = current
            } else {
                current = 0
            }
        }
        return longest
    }

    fun entryHour(entryMs: Long, tz: TimezoneMode): Int {
        val offset = if (tz == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
        return Instant.ofEpochMilli(entryMs).atOffset(offset).hour
    }

    fun hourBucket(hour: Int, size: Int): Int {
        return (hour / size) * size
    }

    fun bucketLabel(start: Int, size: Int): String {
        val end = (start + size) % 24
        return "%02d:00–%02d:00".format(start, end)
    }

    fun filterEntryHours(
        positions: List<AccountedPosition>,
        enabledHours: Set<Int>,
        tz: TimezoneMode
    ): List<AccountedPosition> {
        return positions.filter { entryHour(it.entryMs, tz) in enabledHours }
    }

    fun hourMatrix(
        positions: List<AccountedPosition>,
        size: Int,
        tz: TimezoneMode
    ): List<HourBucketRow> {
        val safeSize = if (size in HOUR_BUCKET_SIZES) size else 2
        val count = 24 / safeSize
        return (0 until count).map { idx ->
            val start = idx * safeSize
            val selected = positions.filter { pos ->
                hourBucket(entryHour(pos.entryMs, tz), safeSize) == start
            }
            val wins = selected.count { it.isWin }
            val losses = selected.count { it.isLoss }
            val decisive = wins + losses
            val wr = if (decisive > 0) (wins.toDouble() / decisive) * 100.0 else 0.0
            val grossProfit = selected.filter { it.reportedPnl > 0.0 }.sumOf { it.reportedPnl }
            val grossLoss = selected.filter { it.reportedPnl < 0.0 }.sumOf { -it.reportedPnl }
            val pf = if (grossLoss > 0.0) grossProfit / grossLoss else if (grossProfit > 0.0) 99.9 else 0.0
            HourBucketRow(
                startHour = start,
                endHour = (start + safeSize) % 24,
                label = bucketLabel(start, safeSize),
                trades = selected.size,
                wins = wins,
                losses = losses,
                excludedCount = selected.count { !it.isCountedInWinRate },
                winRate = wr,
                profitFactor = pf,
                netPnl = selected.sumOf { it.reportedPnl },
                brokerNet = selected.sumOf { it.brokerPnl },
                maxLossStreak = maxLossStreak(selected)
            )
        }
    }

    fun summarizeFiltered(
        positions: List<AccountedPosition>,
        excludedHours: Set<Int>,
        tz: TimezoneMode
    ): com.btcusdt.lab.model.StrategyStats {
        val enabled = ALL_HOURS - excludedHours
        val filtered = filterEntryHours(positions, enabled, tz)
        return TradeAccounting.computeStats(filtered, setOf("A", "B", "C", "D"))
    }
}
