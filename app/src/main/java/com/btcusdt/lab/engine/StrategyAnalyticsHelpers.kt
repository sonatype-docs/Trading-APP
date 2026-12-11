package com.btcusdt.lab.engine

import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.Mt5DealHistory
import com.btcusdt.lab.model.PackedMinuteArchive
import kotlin.math.max
import kotlin.math.min

/**
 * Modular analytics & data-aggregation helpers extracted from MainViewModel / UI screens (#41/#42).
 */
object StrategyAnalyticsHelpers {

    data class ExitReasonSummary(
        val reason: String,
        val count: Int,
        val pct: Double,
        val netPnl: Double
    )

    fun summarizeExitReasons(
        positions: List<AccountedPosition>,
        includedZones: Set<String>
    ): List<ExitReasonSummary> {
        val scoped = positions.filter { it.zone in includedZones }
        val total = scoped.size.coerceAtLeast(1)
        return scoped.groupBy { it.outcome.label }
            .entries
            .sortedByDescending { it.value.size }
            .map { (reason, list) ->
                ExitReasonSummary(
                    reason = reason,
                    count = list.size,
                    pct = (list.size * 100.0) / total,
                    netPnl = list.sumOf { it.reportedPnl }
                )
            }
    }

    fun buildLiveDealsEquityCurve(deals: List<Mt5DealHistory>): List<EquityPoint> {
        if (deals.isEmpty()) return emptyList()
        var cum = 0.0
        var peak = 0.0
        return deals.reversed().mapIndexed { idx, d ->
            cum += d.profit + d.commission + d.swap
            if (cum > peak) peak = cum
            EquityPoint(
                timeMs = idx.toLong(),
                reportedEquity = cum,
                brokerEquity = cum,
                drawdown = cum - peak
            )
        }
    }

    fun aggregatePackedToHourly(arch: PackedMinuteArchive): List<Candle> {
        if (arch.size == 0) return emptyList()
        val out = ArrayList<Candle>(arch.size / 60 + 64)
        var curBucket = Long.MIN_VALUE
        var o = 0.0
        var h = Double.NEGATIVE_INFINITY
        var l = Double.POSITIVE_INFINITY
        var c = 0.0
        var mins = 0
        for (i in 0 until arch.size) {
            val t = arch.openMs[i]
            val b = (t / 3_600_000L) * 3_600_000L
            val bo = arch.openCents[i] / arch.priceScale.toDouble()
            val bh = arch.highCents[i] / arch.priceScale.toDouble()
            val bl = arch.lowCents[i] / arch.priceScale.toDouble()
            val bc = arch.closeCents[i] / arch.priceScale.toDouble()
            if (b != curBucket) {
                if (curBucket != Long.MIN_VALUE) {
                    out.add(Candle(curBucket, o, h, l, c, 0.0, mins, mins < 60))
                }
                curBucket = b; o = bo; h = bh; l = bl; c = bc; mins = 1
            } else {
                h = max(h, bh)
                l = min(l, bl)
                c = bc
                mins++
            }
        }
        if (curBucket != Long.MIN_VALUE) {
            out.add(Candle(curBucket, o, h, l, c, 0.0, mins, mins < 60))
        }
        return out
    }
}
