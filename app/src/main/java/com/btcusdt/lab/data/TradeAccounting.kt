package com.btcusdt.lab.data

import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.AdvancedStats
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.DayOfWeekRow
import com.btcusdt.lab.model.EdgeDecayReport
import com.btcusdt.lab.model.EdgeHealthStatus
import com.btcusdt.lab.model.EntryDelayBucket
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.HairMissStats
import com.btcusdt.lab.model.PeriodRow
import com.btcusdt.lab.model.PositionOutcome
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SessionRow
import com.btcusdt.lab.model.StrategyStats
import com.btcusdt.lab.model.YearlyBreakdownRow
import com.btcusdt.lab.model.ZoneBreakdown
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Exact Kotlin port of dist/trade-accounting.mjs and dist/trade-insights.mjs.
 *
 * Reporting rules:
 * - Partial exit legs are grouped by (id, entryMs) into ONE original position.
 * - Each pure BE leg reports $0.00 P&L while preserving actual brokerPnl separately.
 * - Partial TP + BE retains partial realized profit and counts as ONE winning position.
 * - Partial TP + SL uses combined net sign to classify win vs loss.
 * - Pure BE and timed exits (12:30 IST new-zone close, 04:30 IST close) are excluded from
 *   the win-rate denominator, though timed exits retain their realized P&L.
 * - Neutral exits are skipped in streak calculations without breaking decisive streaks.
 */
object TradeAccounting {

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

    private fun isBeComment(comment: String?): Boolean {
        val c = (comment ?: "").trim().uppercase()
        return c == "BE" || c.contains("BREAKEVEN") || c.startsWith("BE ")
    }

    private fun isTimeExitComment(comment: String?): Boolean {
        val c = (comment ?: "").trim().uppercase()
        return c.contains("NEW ZONE") || c.contains("04:30") || c.contains("12:30") ||
            c.contains("TIME") || c.contains("CARRY") || c.contains("SESSION")
    }

    private fun isPartialComment(comment: String?): Boolean {
        val c = (comment ?: "").trim().uppercase()
        return c.contains("PARTIAL") || c.contains("1R") || c == "TP1"
    }

    fun groupPositions(rawLegs: List<RawTradeLeg>): Pair<List<AccountedPosition>, Int> {
        val openLegs = rawLegs.filter { !it.isClosed }
        val closedLegs = rawLegs.filter { it.isClosed }

        val grouped = LinkedHashMap<String, MutableList<RawTradeLeg>>()
        for (leg in closedLegs) {
            val key = "${leg.id}|${leg.entryMs}"
            grouped.getOrPut(key) { mutableListOf() }.add(leg)
        }

        val positions = ArrayList<AccountedPosition>(grouped.size)
        for ((_, legs) in grouped) {
            val sorted = legs.sortedBy { it.exitMs ?: 0L }
            val first = sorted.first()
            val last = sorted.last()

            val originalSize = sorted.sumOf { it.size }
            val brokerPnl = sorted.sumOf { it.brokerPnl ?: 0.0 }

            // Each pure BE leg reports $0.00; non-BE legs retain their broker P&L
            var reportedPnl = 0.0
            var hasBeLeg = false
            var hasTimeLeg = false
            var hasTpLeg = false
            var hasSlLeg = false
            var hasPartialTpLeg = false

            for (leg in sorted) {
                val c = (leg.exitComment ?: "").trim().uppercase()
                val isBe = isBeComment(c)
                val isTime = isTimeExitComment(c)
                val isPartial = isPartialComment(c) || (sorted.size > 1 && leg == first && (leg.brokerPnl ?: 0.0) > 0.0)

                if (isBe) {
                    hasBeLeg = true
                    // BE leg reports 0.00
                } else {
                    reportedPnl += (leg.brokerPnl ?: 0.0)
                    if (isTime) hasTimeLeg = true
                    if (isPartial) hasPartialTpLeg = true
                    if (c == "TP" || c.contains("TARGET")) hasTpLeg = true
                    if (c == "SL" || c.contains("STOP")) hasSlLeg = true
                }
            }

            val allBe = sorted.all { isBeComment(it.exitComment) }
            val allTime = sorted.all { isTimeExitComment(it.exitComment) }

            val outcome: PositionOutcome
            val isCountedInWr: Boolean
            val isWin: Boolean
            val isLoss: Boolean

            when {
                allBe -> {
                    outcome = PositionOutcome.PURE_BE
                    isCountedInWr = false
                    isWin = false
                    isLoss = false
                }
                allTime -> {
                    outcome = PositionOutcome.TIME_EXIT
                    isCountedInWr = false
                    isWin = false
                    isLoss = false
                }
                sorted.size > 1 && hasPartialTpLeg && hasBeLeg && !hasSlLeg -> {
                    // Partial TP + BE retains partial profit and counts as 1 winning position
                    outcome = PositionOutcome.PARTIAL_BE_WIN
                    isCountedInWr = true
                    isWin = true
                    isLoss = false
                }
                sorted.size > 1 && hasTimeLeg && !hasSlLeg && !hasTpLeg -> {
                    outcome = PositionOutcome.TIME_EXIT
                    isCountedInWr = false
                    isWin = false
                    isLoss = false
                }
                else -> {
                    // Decisive TP / SL / partial+SL position classified by combined reported net sign
                    when {
                        abs(reportedPnl) < 0.01 -> {
                            outcome = PositionOutcome.PURE_BE
                            isCountedInWr = false
                            isWin = false
                            isLoss = false
                        }
                        reportedPnl > 0.0 -> {
                            isCountedInWr = true
                            outcome = PositionOutcome.WIN
                            isWin = true
                            isLoss = false
                        }
                        else -> {
                            isCountedInWr = true
                            outcome = PositionOutcome.LOSS
                            isWin = false
                            isLoss = true
                        }
                    }
                }
            }

            val maxMfe = sorted.maxOf { it.mfe }
            val maxMae = sorted.maxOf { it.mae }
            val exitMs = last.exitMs ?: first.entryMs
            val durMin = max(1L, (exitMs - first.entryMs) / 60_000L)
            val commentSummary = sorted.mapNotNull { it.exitComment?.takeIf(String::isNotBlank) }
                .distinct().joinToString(" + ").ifBlank { outcome.label }

            positions.add(
                AccountedPosition(
                    id = first.id,
                    zone = first.zone,
                    side = if (originalSize >= 0.0) "BUY" else "SELL",
                    entryMs = first.entryMs,
                    exitMs = exitMs,
                    entryPrice = first.entryPrice,
                    exitPrice = last.exitPrice ?: first.entryPrice,
                    originalSize = originalSize,
                    reportedPnl = reportedPnl,
                    brokerPnl = brokerPnl,
                    outcome = outcome,
                    rawComment = commentSummary,
                    isCountedInWinRate = isCountedInWr,
                    isWin = isWin,
                    isLoss = isLoss,
                    mfe = maxMfe,
                    mae = maxMae,
                    legs = sorted,
                    durationMinutes = durMin,
                    slPrice = first.slPrice ?: sorted.firstNotNullOfOrNull { it.slPrice },
                    tpPrice = first.tpPrice ?: sorted.firstNotNullOfOrNull { it.tpPrice }
                )
            )
        }

        val openPositionCount = openLegs.map { "${it.id}|${it.entryMs}" }.distinct().size
        return positions.sortedBy { it.exitMs } to openPositionCount
    }

    fun computeStats(
        allPositions: List<AccountedPosition>,
        includedZones: Set<String> = setOf("A", "B", "C", "D"),
        openPositions: Int = 0,
        brokerEngineDrawdown: Double? = null,
        archiveStartMs: Long = 1637193600000L,
        archiveEndMs: Long = 1794990300000L
    ): StrategyStats {
        val filtered = allPositions.filter { it.zone in includedZones }.sortedBy { it.exitMs }

        var reportedNet = 0.0
        var brokerNet = 0.0
        var wins = 0
        var losses = 0
        var excluded = 0
        var grossProfit = 0.0
        var grossLoss = 0.0
        var peakEquity = 0.0
        var maxDd = 0.0

        var curWinStreak = 0
        var maxWinStreak = 0
        var curLossStreak = 0
        var maxLossStreak = 0

        var bestTrade: AccountedPosition? = null
        var worstTrade: AccountedPosition? = null

        var sumMfe = 0.0
        var sumMae = 0.0
        var sumCapture = 0.0
        var captureCount = 0
        var sumDur = 0L

        val equityPoints = ArrayList<EquityPoint>(filtered.size + 1)
        equityPoints.add(EquityPoint(archiveStartMs, 0.0, 0.0, 0.0))

        val pnlList = ArrayList<Double>(filtered.size)

        for (p in filtered) {
            reportedNet += p.reportedPnl
            brokerNet += p.brokerPnl
            pnlList.add(p.reportedPnl)

            if (p.reportedPnl > 0.0) grossProfit += p.reportedPnl
            else if (p.reportedPnl < 0.0) grossLoss += abs(p.reportedPnl)

            if (reportedNet > peakEquity) peakEquity = reportedNet
            val dd = peakEquity - reportedNet
            if (dd > maxDd) maxDd = dd

            equityPoints.add(EquityPoint(p.exitMs, reportedNet, brokerNet, dd))

            if (p.isCountedInWinRate) {
                if (p.isWin) {
                    wins++
                    curWinStreak++
                    curLossStreak = 0
                    if (curWinStreak > maxWinStreak) maxWinStreak = curWinStreak
                } else {
                    losses++
                    curLossStreak++
                    curWinStreak = 0
                    if (curLossStreak > maxLossStreak) maxLossStreak = curLossStreak
                }
            } else {
                excluded++
                // Neutral exits do not break decisive streaks
            }

            if (bestTrade == null || p.reportedPnl > bestTrade.reportedPnl) bestTrade = p
            if (worstTrade == null || p.reportedPnl < worstTrade.reportedPnl) worstTrade = p

            sumMfe += p.mfe
            sumMae += p.mae
            if (p.mfe > 0.01 && p.reportedPnl > 0.0) {
                sumCapture += (p.reportedPnl / p.mfe).coerceIn(0.0, 2.0)
                captureCount++
            }
            sumDur += p.durationMinutes
        }

        val decisive = wins + losses
        val winRate = if (decisive > 0) (wins.toDouble() / decisive) * 100.0 else 0.0
        val pf = if (grossLoss > 0.0) grossProfit / grossLoss else if (grossProfit > 0.0) 99.9 else 0.0
        val avgWin = if (wins > 0) filtered.filter { it.isWin }.sumOf { it.reportedPnl } / wins else 0.0
        val avgLoss = if (losses > 0) abs(filtered.filter { it.isLoss }.sumOf { it.reportedPnl }) / losses else 0.0
        val payoff = if (avgLoss > 0.0) avgWin / avgLoss else 0.0
        val expectancy = if (filtered.isNotEmpty()) reportedNet / filtered.size else 0.0

        val tradeSharpe = if (pnlList.size > 2) {
            val mean = reportedNet / pnlList.size
            val variance = pnlList.sumOf { (it - mean) * (it - mean) } / (pnlList.size - 1)
            val std = sqrt(variance)
            if (std > 1e-9) mean / std else 0.0
        } else 0.0

        val longs = filtered.filter { it.side == "BUY" }
        val shorts = filtered.filter { it.side == "SELL" }
        val longDec = longs.count { it.isCountedInWinRate }
        val shortDec = shorts.count { it.isCountedInWinRate }

        val zoneBreakdowns = listOf("A", "B", "C", "D").map { z ->
            val zList = filtered.filter { it.zone == z }
            buildZoneBreakdown(z, zList)
        }.sortedByDescending { it.reportedNet }

        val yearlyRows = buildYearlyRows(filtered)
        val monthlyRows = buildMonthlyRows(filtered, archiveStartMs, archiveEndMs)

        val advanced = computeAdvancedStats(
            filtered, equityPoints, pnlList, monthlyRows, archiveStartMs, archiveEndMs,
            reportedNet, wins, losses
        )

        val isAllZones = includedZones.size == 4
        return StrategyStats(
            reportedNet = reportedNet,
            brokerNet = brokerNet,
            closedPositions = filtered.size,
            openPositions = if (isAllZones) openPositions else 0,
            wins = wins,
            losses = losses,
            excluded = excluded,
            decisiveCount = decisive,
            winRate = winRate,
            profitFactor = pf,
            closedDrawdown = maxDd,
            brokerEngineDrawdown = if (isAllZones) brokerEngineDrawdown else null,
            grossProfit = grossProfit,
            grossLoss = grossLoss,
            avgWin = avgWin,
            avgLoss = avgLoss,
            payoffRatio = payoff,
            expectancy = expectancy,
            tradeSharpe = tradeSharpe,
            maxWinStreak = maxWinStreak,
            maxLossStreak = maxLossStreak,
            bestTrade = bestTrade,
            worstTrade = worstTrade,
            avgMfe = if (filtered.isNotEmpty()) sumMfe / filtered.size else 0.0,
            avgMae = if (filtered.isNotEmpty()) sumMae / filtered.size else 0.0,
            captureEfficiency = if (captureCount > 0) (sumCapture / captureCount) * 100.0 else 0.0,
            avgDurationMinutes = if (filtered.isNotEmpty()) sumDur.toDouble() / filtered.size else 0.0,
            longTrades = longs.size,
            longNet = longs.sumOf { it.reportedPnl },
            longWinRate = if (longDec > 0) longs.count { it.isWin } * 100.0 / longDec else 0.0,
            shortTrades = shorts.size,
            shortNet = shorts.sumOf { it.reportedPnl },
            shortWinRate = if (shortDec > 0) shorts.count { it.isWin } * 100.0 / shortDec else 0.0,
            equityCurve = downsampleCurve(equityPoints, 320),
            zoneBreakdowns = zoneBreakdowns,
            yearlyRows = yearlyRows,
            monthlyRows = monthlyRows,
            advanced = advanced
        )
    }

    private fun buildZoneBreakdown(zone: String, list: List<AccountedPosition>): ZoneBreakdown {
        val side = if (zone == "A" || zone == "B") "BUY" else "SELL"
        var net = 0.0
        var broker = 0.0
        var wins = 0
        var losses = 0
        var excl = 0
        var gp = 0.0
        var gl = 0.0
        var peak = 0.0
        var dd = 0.0
        for (p in list) {
            net += p.reportedPnl
            broker += p.brokerPnl
            if (p.reportedPnl > 0) gp += p.reportedPnl else if (p.reportedPnl < 0) gl += abs(p.reportedPnl)
            if (net > peak) peak = net
            if (peak - net > dd) dd = peak - net
            if (p.isCountedInWinRate) {
                if (p.isWin) wins++ else losses++
            } else excl++
        }
        val dec = wins + losses
        val wr = if (dec > 0) wins * 100.0 / dec else 0.0
        val pf = if (gl > 0) gp / gl else if (gp > 0) 99.9 else 0.0
        val avgW = if (wins > 0) list.filter { it.isWin }.sumOf { it.reportedPnl } / wins else 0.0
        val avgL = if (losses > 0) abs(list.filter { it.isLoss }.sumOf { it.reportedPnl }) / losses else 0.0
        return ZoneBreakdown(
            zone = zone,
            side = side,
            trades = list.size,
            wins = wins,
            losses = losses,
            excluded = excl,
            reportedNet = net,
            brokerNet = broker,
            winRate = wr,
            profitFactor = pf,
            avgWin = avgW,
            avgLoss = avgL,
            payoff = if (avgL > 0) avgW / avgL else 0.0,
            expectancy = if (list.isNotEmpty()) net / list.size else 0.0,
            closedDrawdown = dd,
            avgMfe = if (list.isNotEmpty()) list.map { it.mfe }.average() else 0.0,
            avgMae = if (list.isNotEmpty()) list.map { it.mae }.average() else 0.0,
            avgDurationMin = if (list.isNotEmpty()) list.map { it.durationMinutes }.average() else 0.0
        )
    }

    private fun buildYearlyRows(list: List<AccountedPosition>): List<PeriodRow> {
        val byYear = list.groupBy {
            Instant.ofEpochMilli(it.exitMs).atZone(ZoneOffset.UTC).year.toString()
        }
        return byYear.keys.sorted().map { yr ->
            summarizePeriod(yr, byYear[yr].orEmpty())
        }
    }

    private fun buildMonthlyRows(
        list: List<AccountedPosition>,
        startMs: Long,
        endMs: Long
    ): List<PeriodRow> {
        val byMonth = list.groupBy {
            val zdt = Instant.ofEpochMilli(it.exitMs).atZone(ZoneOffset.UTC)
            "%04d-%02d".format(zdt.year, zdt.monthValue)
        }
        val startZ = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC)
        val endZ = Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC)
        var ym = YearMonth.of(startZ.year, startZ.monthValue)
        val lastYm = YearMonth.of(endZ.year, endZ.monthValue)
        val rows = mutableListOf<PeriodRow>()
        while (!ym.isAfter(lastYm)) {
            val key = "%04d-%02d".format(ym.year, ym.monthValue)
            rows.add(summarizePeriod(key, byMonth[key].orEmpty()))
            ym = ym.plusMonths(1)
        }
        return rows
    }

    fun summarizePeriod(key: String, list: List<AccountedPosition>): PeriodRow {
        var net = 0.0
        var broker = 0.0
        var wins = 0
        var losses = 0
        var excl = 0
        var gp = 0.0
        var gl = 0.0
        var peak = 0.0
        var dd = 0.0
        var cw = 0
        var mw = 0
        var cl = 0
        var ml = 0
        for (p in list) {
            net += p.reportedPnl
            broker += p.brokerPnl
            if (p.reportedPnl > 0) gp += p.reportedPnl else if (p.reportedPnl < 0) gl += abs(p.reportedPnl)
            if (net > peak) peak = net
            if (peak - net > dd) dd = peak - net
            if (p.isCountedInWinRate) {
                if (p.isWin) {
                    wins++; cw++; cl = 0; if (cw > mw) mw = cw
                } else {
                    losses++; cl++; cw = 0; if (cl > ml) ml = cl
                }
            } else excl++
        }
        val dec = wins + losses
        return PeriodRow(
            key = key,
            trades = list.size,
            wins = wins,
            losses = losses,
            excluded = excl,
            reportedNet = net,
            brokerNet = broker,
            winRate = if (dec > 0) wins * 100.0 / dec else 0.0,
            profitFactor = if (gl > 0) gp / gl else if (gp > 0) 99.9 else 0.0,
            maxDrawdown = dd,
            maxWins = mw,
            maxLosses = ml
        )
    }

    fun downsampleCurve(points: List<EquityPoint>, maxPoints: Int): List<EquityPoint> {
        if (points.size <= maxPoints) return points
        val out = ArrayList<EquityPoint>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        for (i in 0 until maxPoints) {
            val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
            out.add(points[idx])
        }
        return out
    }

    private fun computeAdvancedStats(
        filtered: List<AccountedPosition>,
        equityPoints: List<EquityPoint>,
        pnlList: List<Double>,
        monthlyRows: List<PeriodRow>,
        archiveStartMs: Long,
        archiveEndMs: Long,
        reportedNet: Double,
        wins: Int,
        losses: Int
    ): AdvancedStats {
        if (filtered.isEmpty()) return AdvancedStats()

        val istOffset = ZoneOffset.ofHoursMinutes(5, 30)

        // 1. Drawdown Duration, Recovery & Time in DD (8, 10, 11, 14)
        var peakEq = 0.0
        var peakTimeMs = equityPoints.firstOrNull()?.timeMs ?: archiveStartMs
        var inDd = false
        var ddStartMs = peakTimeMs
        var maxDdDurationMs = 0L
        var totalDdTimeMs = 0L
        val recoveryTimes = ArrayList<Long>()

        for (pt in equityPoints) {
            if (pt.reportedEquity >= peakEq - 1e-9) {
                if (inDd) {
                    val dur = (pt.timeMs - ddStartMs).coerceAtLeast(0L)
                    if (dur > maxDdDurationMs) maxDdDurationMs = dur
                    totalDdTimeMs += dur
                    recoveryTimes.add(dur)
                    inDd = false
                }
                peakEq = pt.reportedEquity
                peakTimeMs = pt.timeMs
            } else {
                if (!inDd) {
                    inDd = true
                    ddStartMs = peakTimeMs
                }
            }
        }
        val lastPtTime = equityPoints.lastOrNull()?.timeMs ?: archiveEndMs
        if (inDd) {
            val tailDur = (lastPtTime - ddStartMs).coerceAtLeast(0L)
            if (tailDur > maxDdDurationMs) maxDdDurationMs = tailDur
            totalDdTimeMs += tailDur
        }
        val totalSpanMs = (lastPtTime - (equityPoints.firstOrNull()?.timeMs ?: archiveStartMs)).coerceAtLeast(1L)
        val avgRecoveryMs = if (recoveryTimes.isNotEmpty()) recoveryTimes.sum() / recoveryTimes.size else 0L
        val timeInDrawdownPct = (totalDdTimeMs.toDouble() / totalSpanMs * 100.0).coerceIn(0.0, 100.0)
        val longestFlatDays = (maxDdDurationMs / 86_400_000L).toInt()

        // 2. Prop-Firm Compliance (15, 16, 17, 19, 20)
        val dailyMap = LinkedHashMap<String, MutableList<AccountedPosition>>()
        for (p in filtered) {
            val ld = Instant.ofEpochMilli(p.exitMs).atOffset(istOffset).toLocalDate().toString()
            dailyMap.getOrPut(ld) { mutableListOf() }.add(p)
        }
        var worstDayPnl = 0.0
        var worstDayDate = ""
        var bestDayPnl = Double.NEGATIVE_INFINITY
        var worstIntradayFloat = 0.0

        for ((dayStr, dayTrades) in dailyMap) {
            var daySum = 0.0
            var minFloatInDay = 0.0
            for (t in dayTrades) {
                val floatDip = daySum - t.mae
                if (floatDip < minFloatInDay) minFloatInDay = floatDip
                daySum += t.reportedPnl
                if (daySum < minFloatInDay) minFloatInDay = daySum
            }
            if (minFloatInDay < worstIntradayFloat) worstIntradayFloat = minFloatInDay
            if (daySum < worstDayPnl) {
                worstDayPnl = daySum
                worstDayDate = dayStr
            }
            if (daySum > bestDayPnl) bestDayPnl = daySum
        }
        val capital = 100_000.0
        val worstDayPct = (worstDayPnl / capital) * 100.0
        val bestDayPctOfTotal = if (reportedNet > 1e-6 && bestDayPnl > 0.0) (bestDayPnl / reportedNet) * 100.0 else 0.0
        val calendarDays = (totalSpanMs.toDouble() / 86_400_000.0).coerceAtLeast(1.0)
        val dailyRate = reportedNet / calendarDays
        val estDaysPhase1 = if (dailyRate > 1e-6) (capital * 0.08) / dailyRate else 0.0
        val estDaysPhase2 = if (dailyRate > 1e-6) (capital * 0.05) / dailyRate else 0.0

        // 3. Execution, Excursion & Efficiency (29-35)
        fun riskUsd(p: AccountedPosition): Double {
            val slDist = p.slPrice?.let { abs(p.entryPrice - it) } ?: 0.0
            val r = if (slDist > 1e-9 && abs(p.originalSize) > 1e-9) slDist * abs(p.originalSize) else 100.0
            return r.coerceAtLeast(1.0)
        }

        var winMaeRatioSum = 0.0
        var zeroHeatWins = 0
        var winCountForExcursion = 0
        var winDurSum = 0L
        var lossDurSum = 0L
        var lossCountForExcursion = 0
        var loserMfeRSum = 0.0
        var totalMfeRSum = 0.0
        var totalMaeRSum = 0.0
        var beTotal = 0
        var beSaved = 0
        var beClipped = 0

        for (p in filtered) {
            val r = riskUsd(p)
            val mfeR = p.mfe / r
            val maeR = p.mae / r
            totalMfeRSum += mfeR
            totalMaeRSum += maeR

            if (p.isWin) {
                winCountForExcursion++
                winMaeRatioSum += (maeR * 100.0).coerceIn(0.0, 200.0)
                if (maeR <= 0.02 || p.mae <= 1.0) zeroHeatWins++
                winDurSum += p.durationMinutes
            } else if (p.isLoss) {
                lossCountForExcursion++
                lossDurSum += p.durationMinutes
                loserMfeRSum += mfeR
            }
            if (p.outcome == PositionOutcome.PURE_BE) {
                beTotal++
                val tpUsd = p.tpPrice?.let { abs(it - p.entryPrice) * abs(p.originalSize) }
                val wouldClipTp = if (tpUsd != null && tpUsd > 1.0) p.mfe >= tpUsd * 0.90 else mfeR >= 2.0
                if (wouldClipTp) {
                    beClipped++
                } else if (maeR >= 0.5 || mfeR < 1.5) {
                    beSaved++
                }
            }
        }
        val maeToSlRatio = if (winCountForExcursion > 0) winMaeRatioSum / winCountForExcursion else 0.0
        val zeroHeatWinRate = if (winCountForExcursion > 0) zeroHeatWins * 100.0 / winCountForExcursion else 0.0
        val beSaveRate = if (beTotal > 0) beSaved * 100.0 / beTotal else 0.0
        val beClippedWinnerRate = if (beTotal > 0) beClipped * 100.0 / beTotal else 0.0
        val avgWinDur = if (winCountForExcursion > 0) winDurSum.toDouble() / winCountForExcursion else 0.0
        val avgLossDur = if (lossCountForExcursion > 0) lossDurSum.toDouble() / lossCountForExcursion else 0.0
        val winnerLoserDurationRatio = if (avgLossDur > 1e-6) avgWinDur / avgLossDur else 0.0
        val loserMfeCapture = if (lossCountForExcursion > 0) loserMfeRSum / lossCountForExcursion else 0.0
        val avgMfeR = totalMfeRSum / filtered.size
        val avgMaeR = totalMaeRSum / filtered.size
        val edgeRatio = if (avgMaeR > 1e-6) avgMfeR / avgMaeR else 0.0

        // 4. Time, Session & Regime Breakdowns (36-39)
        val dowNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val dowBuckets = Array(7) { mutableListOf<AccountedPosition>() }
        val sessionOrder = listOf(
            "Asia (02:30–05:30)",
            "Tokyo (05:30–10:30)",
            "Gap (10:30–12:30)",
            "London (12:30–18:00)",
            "LDN/NY (18:00–21:30)",
            "NY Late (21:30–02:30)"
        )
        val sessionBuckets = LinkedHashMap<String, MutableList<AccountedPosition>>()
        sessionOrder.forEach { sessionBuckets[it] = mutableListOf() }

        for (p in filtered) {
            val zdt = Instant.ofEpochMilli(p.entryMs).atOffset(istOffset)
            val dowIdx = zdt.dayOfWeek.value - 1 // 0=Mon..6=Sun
            dowBuckets[dowIdx].add(p)

            val minOfDay = zdt.hour * 60 + zdt.minute
            val sessKey = when {
                minOfDay in 150 until 330 -> sessionOrder[0]
                minOfDay in 330 until 630 -> sessionOrder[1]
                minOfDay in 630 until 750 -> sessionOrder[2]
                minOfDay in 750 until 1080 -> sessionOrder[3]
                minOfDay in 1080 until 1290 -> sessionOrder[4]
                else -> sessionOrder[5]
            }
            sessionBuckets[sessKey]!!.add(p)
        }

        val dayOfWeekMatrix = (0 until 7).map { idx ->
            val list = dowBuckets[idx]
            val w = list.count { it.isWin }
            val l = list.count { it.isLoss }
            val dec = w + l
            val gp = list.filter { it.reportedPnl > 0 }.sumOf { it.reportedPnl }
            val gl = list.filter { it.reportedPnl < 0 }.sumOf { abs(it.reportedPnl) }
            DayOfWeekRow(
                day = dowNames[idx],
                dayIndex = idx,
                trades = list.size,
                wins = w,
                losses = l,
                net = list.sumOf { it.reportedPnl },
                winRate = if (dec > 0) w * 100.0 / dec else 0.0,
                profitFactor = if (gl > 0) gp / gl else if (gp > 0) 99.9 else 0.0,
                maxLossStreak = maxLossStreak(list)
            )
        }

        val sessionBreakdown = sessionOrder.map { name ->
            val list = sessionBuckets[name].orEmpty()
            val w = list.count { it.isWin }
            val l = list.count { it.isLoss }
            val dec = w + l
            val gp = list.filter { it.reportedPnl > 0 }.sumOf { it.reportedPnl }
            val gl = list.filter { it.reportedPnl < 0 }.sumOf { abs(it.reportedPnl) }
            SessionRow(
                session = name,
                trades = list.size,
                wins = w,
                losses = l,
                net = list.sumOf { it.reportedPnl },
                winRate = if (dec > 0) w * 100.0 / dec else 0.0,
                profitFactor = if (gl > 0) gp / gl else if (gp > 0) 99.9 else 0.0
            )
        }

        val activeMonths = monthlyRows.filter { it.trades > 0 }
        val monthlyConsistencyPct = if (activeMonths.isNotEmpty()) {
            activeMonths.count { it.reportedNet > 0.0 } * 100.0 / activeMonths.size
        } else 0.0
        val bestMonth = activeMonths.maxByOrNull { it.reportedNet }?.let { it.key to it.reportedNet }
        val worstMonth = activeMonths.minByOrNull { it.reportedNet }?.let { it.key to it.reportedNet }
        val sortedMonthNets = activeMonths.map { it.reportedNet }.sorted()
        val medianMonth = if (sortedMonthNets.isNotEmpty()) {
            val mid = sortedMonthNets.size / 2
            if (sortedMonthNets.size % 2 == 0) (sortedMonthNets[mid - 1] + sortedMonthNets[mid]) / 2.0
            else sortedMonthNets[mid]
        } else 0.0

        val yearlyBreakdown = buildYearlyRows(filtered).mapNotNull { yr ->
            val y = yr.key.toIntOrNull() ?: return@mapNotNull null
            YearlyBreakdownRow(
                year = y,
                trades = yr.trades,
                net = yr.reportedNet,
                profitFactor = yr.profitFactor,
                winRate = yr.winRate,
                maxDd = yr.maxDrawdown
            )
        }

        // 5. Loss Clustering Z-Score (42) — Wald-Wolfowitz runs test on decisive sequence
        var runs = 0
        var prevWin: Boolean? = null
        for (p in filtered) {
            if (!p.isCountedInWinRate) continue
            if (prevWin == null || prevWin != p.isWin) {
                runs++
                prevWin = p.isWin
            }
        }
        val decTotal = wins + losses
        val lossClusteringZScore = if (wins > 1 && losses > 1 && decTotal > 3) {
            val n1 = wins.toDouble()
            val n2 = losses.toDouble()
            val n = decTotal.toDouble()
            val expectedRuns = (2.0 * n1 * n2) / n + 1.0
            val varianceRuns = (2.0 * n1 * n2 * (2.0 * n1 * n2 - n)) / (n * n * (n - 1.0))
            if (varianceRuns > 1e-9) (runs - expectedRuns) / sqrt(varianceRuns) else 0.0
        } else 0.0

        // 6. Statistical Robustness & Monte Carlo (47, 48, 49)
        var tStatistic = 0.0
        var pValue = 1.0
        if (pnlList.size > 2) {
            val mean = reportedNet / pnlList.size
            val variance = pnlList.sumOf { (it - mean) * (it - mean) } / (pnlList.size - 1)
            val std = sqrt(variance)
            if (std > 1e-9) {
                tStatistic = mean / (std / sqrt(pnlList.size.toDouble()))
                pValue = twoTailedNormalPValue(abs(tStatistic))
            }
        }

        var monteCarlo95Dd = 0.0
        var riskOfRuinPct = 0.0
        if (pnlList.size >= 5) {
            val iterations = 1000
            val ruinThreshold = 3000.0 // 30R / Prop-firm overall loss limit ($3,000 on $100 risk)
            val arr = pnlList.toDoubleArray()
            val dds = DoubleArray(iterations)
            var ruinCount = 0
            val rng = java.util.Random(73129L)
            val n = arr.size
            for (iter in 0 until iterations) {
                // Fisher-Yates shuffle in-place
                for (i in n - 1 downTo 1) {
                    val j = rng.nextInt(i + 1)
                    val tmp = arr[i]
                    arr[i] = arr[j]
                    arr[j] = tmp
                }
                var eq = 0.0
                var pk = 0.0
                var pathDd = 0.0
                for (i in 0 until n) {
                    eq += arr[i]
                    if (eq > pk) pk = eq
                    val dd = pk - eq
                    if (dd > pathDd) pathDd = dd
                }
                dds[iter] = pathDd
                if (pathDd >= ruinThreshold) ruinCount++
            }
            dds.sort()
            monteCarlo95Dd = dds[(iterations * 0.95).toInt().coerceIn(0, iterations - 1)]
            riskOfRuinPct = (ruinCount * 100.0) / iterations
        }

        return AdvancedStats(
            maxDdDurationMs = maxDdDurationMs,
            avgRecoveryMs = avgRecoveryMs,
            timeInDrawdownPct = timeInDrawdownPct,
            longestFlatDays = longestFlatDays,
            worstDayPnl = worstDayPnl,
            worstDayPct = worstDayPct,
            worstDayDate = worstDayDate,
            worstIntradayFloat = worstIntradayFloat,
            bestDayPctOfTotal = bestDayPctOfTotal,
            estDaysPhase1 = estDaysPhase1,
            estDaysPhase2 = estDaysPhase2,
            maeToSlRatio = maeToSlRatio,
            zeroHeatWinRate = zeroHeatWinRate,
            beSaveRate = beSaveRate,
            beClippedWinnerRate = beClippedWinnerRate,
            winnerLoserDurationRatio = winnerLoserDurationRatio,
            loserMfeCapture = loserMfeCapture,
            edgeRatio = edgeRatio,
            dayOfWeekMatrix = dayOfWeekMatrix,
            sessionBreakdown = sessionBreakdown,
            monthlyConsistencyPct = monthlyConsistencyPct,
            bestMonth = bestMonth,
            worstMonth = worstMonth,
            medianMonth = medianMonth,
            yearlyBreakdown = yearlyBreakdown,
            lossClusteringZScore = lossClusteringZScore,
            tStatistic = tStatistic,
            pValue = pValue,
            monteCarlo95Dd = monteCarlo95Dd,
            riskOfRuinPct = riskOfRuinPct
        )
    }

    private fun twoTailedNormalPValue(zAbs: Double): Double {
        if (zAbs > 8.0) return 0.0
        val x = zAbs / sqrt(2.0)
        // Abramowitz & Stegun 7.1.26 erfc approximation
        val t = 1.0 / (1.0 + 0.3275911 * x)
        val poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))))
        val erfc = poly * kotlin.math.exp(-x * x)
        return erfc.coerceIn(0.0, 1.0)
    }

    /**
     * Feature #6: "Stopped by a Hair" & "Missed TP by a Hair" Analyzer.
     */
    fun computeHairMissStats(
        positions: List<AccountedPosition>,
        candles: List<Candle>,
        includedZones: Set<String> = setOf("A", "B", "C", "D"),
        slHairThresholdR: Double = 0.10,
        tpHairThresholdR: Double = 0.15,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null
    ): HairMissStats {
        val filtered = positions.filter { it.zone in includedZones }
        val losses = filtered.filter { it.isLoss }
        val wins = filtered.filter { it.isWin }
        if (losses.isEmpty()) {
            return HairMissStats(
                totalDecisiveLosses = 0,
                totalDecisiveWins = wins.size,
                slHairThresholdR = slHairThresholdR,
                tpHairThresholdR = tpHairThresholdR
            )
        }

        var missedTpCount = 0
        var recoverableUsd = 0.0
        var stoppedByHairCount = 0
        val missedIds = ArrayList<String>(8)
        val stoppedIds = ArrayList<String>(8)

        fun findStartIdx(targetMs: Long): Int {
            var lo = 0
            var hi = candles.size - 1
            var ans = candles.size
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (candles[mid].openTimeMs >= targetMs) {
                    ans = mid
                    hi = mid - 1
                } else {
                    lo = mid + 1
                }
            }
            return ans
        }

        val hasMin = minuteArchive != null && minuteArchive.size > 0
        val minScale = if (hasMin) minuteArchive!!.priceScale.toDouble().coerceAtLeast(1.0) else 100.0
        val candleStepMs = if (candles.size >= 2) (candles[1].openTimeMs - candles[0].openTimeMs).coerceAtLeast(60_000L) else 3_600_000L

        for (p in losses) {
            val sl = p.slPrice ?: continue
            val tp = p.tpPrice ?: continue
            val riskPts = abs(p.entryPrice - sl)
            if (riskPts <= 1e-6) continue
            val targetR = abs(tp - p.entryPrice) / riskPts
            val rUsd = (riskPts * abs(p.originalSize)).coerceAtLeast(1.0)
            val mfeR = p.mfe / rUsd

            if (mfeR >= (targetR - tpHairThresholdR).coerceAtLeast(0.1)) {
                missedTpCount++
                val tightR = (targetR - tpHairThresholdR).coerceAtLeast(0.5)
                recoverableUsd += (tightR * rUsd) - p.reportedPnl // turns loss into win at tightR
                if (missedIds.size < 8) missedIds.add(p.id)
            }

            val isBuy = p.side.equals("BUY", ignoreCase = true)
            val cutoffMs = p.entryMs + 16L * 3_600_000L
            var maxOvershootPts = 0.0
            var hitTpLater = false

            if (hasMin && p.entryMs >= minuteArchive!!.firstMs && p.exitMs <= minuteArchive.lastMs) {
                val exitMin = (p.exitMs / 60_000L) * 60_000L
                val raw = minuteArchive.openMs.binarySearch(exitMin)
                var idx = if (raw >= 0) raw else (-raw - 1)
                while (idx < minuteArchive.size && minuteArchive.openMs[idx] <= cutoffMs) {
                    val hi = minuteArchive.highCents[idx].toDouble() / minScale
                    val lo = minuteArchive.lowCents[idx].toDouble() / minScale
                    val overshoot = if (isBuy) (sl - lo).coerceAtLeast(0.0) else (hi - sl).coerceAtLeast(0.0)
                    if (overshoot > maxOvershootPts) maxOvershootPts = overshoot
                    val reachedTp = if (isBuy) hi >= tp else lo <= tp
                    if (reachedTp) {
                        hitTpLater = true
                        break
                    }
                    idx++
                }
            } else if (candles.isNotEmpty()) {
                // Start at the containing bar boundary so the exit bar itself is never skipped
                val exitBoundary = (p.exitMs / candleStepMs) * candleStepMs
                var idx = findStartIdx(exitBoundary)
                while (idx < candles.size && candles[idx].openTimeMs <= cutoffMs) {
                    val b = candles[idx]
                    val overshoot = if (isBuy) (sl - b.low).coerceAtLeast(0.0) else (b.high - sl).coerceAtLeast(0.0)
                    if (overshoot > maxOvershootPts) maxOvershootPts = overshoot
                    val reachedTp = if (isBuy) b.high >= tp else b.low <= tp
                    if (reachedTp) {
                        hitTpLater = true
                        break
                    }
                    idx++
                }
            }
            val overshootR = maxOvershootPts / riskPts
            if (hitTpLater && overshootR <= slHairThresholdR) {
                stoppedByHairCount++
                if (stoppedIds.size < 8) stoppedIds.add(p.id)
            }
        }

        val totalL = losses.size.coerceAtLeast(1)
        return HairMissStats(
            totalDecisiveLosses = losses.size,
            totalDecisiveWins = wins.size,
            missedTpByHairCount = missedTpCount,
            missedTpByHairPct = (missedTpCount * 100.0) / totalL,
            missedTpRecoverableUsd = recoverableUsd,
            stoppedByHairThenTpCount = stoppedByHairCount,
            stoppedByHairPct = (stoppedByHairCount * 100.0) / totalL,
            slHairThresholdR = slHairThresholdR,
            tpHairThresholdR = tpHairThresholdR,
            exampleMissedTpIds = missedIds,
            exampleStoppedByHairIds = stoppedIds
        )
    }

    /**
     * Feature #7: Entry-Delay Decay Curve (Time-to-Fill after formation vs. Win Rate & Expectancy).
     */
    fun computeEntryDelayBuckets(
        positions: List<AccountedPosition>,
        includedZones: Set<String> = setOf("A", "B", "C", "D"),
        anchorMinutesIst: Int = 750 // 12:30 IST default
    ): List<EntryDelayBucket> {
        val filtered = positions.filter { it.zone in includedZones }
        val defs = listOf(
            Triple("0–2h", 0, 120),
            Triple("2–4h", 120, 240),
            Triple("4–6h", 240, 360),
            Triple("6–8h", 360, 480),
            Triple("8–12h", 480, 720),
            Triple("12–16h", 720, 960)
        )
        val grouped = Array(defs.size) { ArrayList<AccountedPosition>() }
        for (p in filtered) {
            val z = Instant.ofEpochMilli(p.entryMs).atZone(ZoneOffset.ofHoursMinutes(5, 30))
            val entryMin = z.hour * 60 + z.minute
            val delayMin = if (entryMin >= anchorMinutesIst) entryMin - anchorMinutesIst else (1440 - anchorMinutesIst) + entryMin
            val bIdx = defs.indexOfFirst { (_, lo, hi) -> delayMin in lo until hi }
            if (bIdx >= 0) grouped[bIdx].add(p)
        }
        return defs.mapIndexed { idx, (label, lo, hi) ->
            val list = grouped[idx]
            val wins = list.count { it.isWin }
            val losses = list.count { it.isLoss }
            val dec = wins + losses
            val wr = if (dec > 0) (wins * 100.0) / dec else 0.0
            val net = list.sumOf { it.reportedPnl }
            val exp = if (list.isNotEmpty()) net / list.size else 0.0
            val gp = list.filter { it.reportedPnl > 0.0 }.sumOf { it.reportedPnl }
            val gl = list.filter { it.reportedPnl < 0.0 }.sumOf { abs(it.reportedPnl) }
            val pf = if (gl > 1e-6) gp / gl else if (gp > 0.0) 99.0 else 0.0
            EntryDelayBucket(
                label = label,
                minMinutes = lo,
                maxMinutes = hi,
                trades = list.size,
                decisiveWins = wins,
                decisiveLosses = losses,
                winRatePct = wr,
                netPnlUsd = net,
                expectancyUsd = exp,
                profitFactor = pf
            )
        }
    }

    /**
     * Feature #8: Rolling 30D / 90D "Edge Decay" Early-Warning Monitor.
     */
    fun computeEdgeDecayReport(
        strategyName: String,
        positions: List<AccountedPosition>,
        includedZones: Set<String> = setOf("A", "B", "C", "D"),
        nowMs: Long = System.currentTimeMillis()
    ): EdgeDecayReport {
        val filtered = positions.filter { it.zone in includedZones }.sortedBy { it.exitMs }
        if (filtered.isEmpty()) return EdgeDecayReport(strategyName = strategyName)

        fun wrAndPf(list: List<AccountedPosition>): Triple<Int, Double, Double> {
            val w = list.count { it.isWin }
            val l = list.count { it.isLoss }
            val d = w + l
            val wr = if (d > 0) (w * 100.0) / d else 0.0
            val gp = list.filter { it.reportedPnl > 0.0 }.sumOf { it.reportedPnl }
            val gl = list.filter { it.reportedPnl < 0.0 }.sumOf { abs(it.reportedPnl) }
            val pf = if (gl > 1e-6) gp / gl else if (gp > 0.0) 99.0 else 0.0
            return Triple(d, wr, pf)
        }

        val (_, baseWr, basePf) = wrAndPf(filtered)
        val refEnd = maxOf(nowMs, filtered.last().exitMs)
        val w30 = filtered.filter { it.exitMs >= refEnd - 30L * 86_400_000L }
        val w90 = filtered.filter { it.exitMs >= refEnd - 90L * 86_400_000L }
        val (d30, wr30, pf30) = wrAndPf(w30)
        val (d90, wr90, pf90) = wrAndPf(w90)

        if (d90 < 15 || baseWr <= 0.0 || baseWr >= 100.0) {
            return EdgeDecayReport(
                strategyName = strategyName,
                baseline5yWr = baseWr,
                baseline5yPf = basePf,
                rolling30dTrades = w30.size,
                rolling30dWr = wr30,
                rolling30dPf = pf30,
                rolling90dTrades = w90.size,
                rolling90dWr = wr90,
                rolling90dPf = pf90,
                status = EdgeHealthStatus.INSUFFICIENT_DATA,
                summary = "Insufficient 90D decisive trades ($d90/15)"
            )
        }

        val p0 = baseWr / 100.0
        val pHat = wr90 / 100.0
        val se = sqrt((p0 * (1.0 - p0)) / d90.toDouble()).coerceAtLeast(1e-6)
        val zScore = (pHat - p0) / se

        // Slide 90-day windows across 5Y ledger (step = 7 days)
        val firstMs = filtered.first().exitMs
        val winMs = 90L * 86_400_000L
        val stepMs = 7L * 86_400_000L
        val histPfs = ArrayList<Double>(260)
        var cursor = firstMs + winMs
        while (cursor <= refEnd) {
            val slice = filtered.filter { it.exitMs in (cursor - winMs)..cursor }
            if (slice.size >= 10) {
                histPfs.add(wrAndPf(slice).third)
            }
            cursor += stepMs
        }
        val pfPct = if (histPfs.isNotEmpty()) {
            (histPfs.count { it <= pf90 } * 100.0) / histPfs.size.toDouble()
        } else 50.0

        val status = when {
            zScore <= -2.0 || (pf90 < 0.85 && pfPct <= 5.0) -> EdgeHealthStatus.DECAY_WARNING
            zScore <= -1.25 || pfPct <= 15.0 -> EdgeHealthStatus.WATCH
            else -> EdgeHealthStatus.HEALTHY
        }
        val summary = "${status.name} · 90D PF ${"%.2f".format(pf90)} (${pfPct.toInt()}th pct) · Z=${"%.2f".format(zScore)}"
        return EdgeDecayReport(
            strategyName = strategyName,
            baseline5yWr = baseWr,
            baseline5yPf = basePf,
            rolling30dTrades = w30.size,
            rolling30dWr = wr30,
            rolling30dPf = pf30,
            rolling90dTrades = w90.size,
            rolling90dWr = wr90,
            rolling90dPf = pf90,
            wrZScore90d = zScore,
            pfPercentile90d = pfPct,
            status = status,
            summary = summary
        )
    }

    fun filterByPerfTuning(
        positions: List<AccountedPosition>,
        excludedWeekdays: Set<String> = emptySet(),
        excludedHours: Set<Int> = emptySet(),
        skipNewsDays: Boolean = false,
        directionFilter: String = "BOTH"
    ): List<AccountedPosition> {
        if (excludedWeekdays.isEmpty() && excludedHours.isEmpty() && !skipNewsDays && directionFilter == "BOTH") {
            return positions
        }
        val istZone = java.time.ZoneId.of("Asia/Kolkata")
        return positions.filter { p ->
            if (directionFilter != "BOTH" && p.side != directionFilter) return@filter false
            val zdt = Instant.ofEpochMilli(p.entryMs).atZone(istZone)
            if (excludedWeekdays.isNotEmpty()) {
                val dayTag = when (zdt.dayOfWeek) {
                    java.time.DayOfWeek.MONDAY -> "Mon"
                    java.time.DayOfWeek.TUESDAY -> "Tue"
                    java.time.DayOfWeek.WEDNESDAY -> "Wed"
                    java.time.DayOfWeek.THURSDAY -> "Thu"
                    java.time.DayOfWeek.FRIDAY -> "Fri"
                    java.time.DayOfWeek.SATURDAY -> "Sat"
                    java.time.DayOfWeek.SUNDAY -> "Sun"
                }
                if (dayTag in excludedWeekdays) return@filter false
            }
            if (excludedHours.isNotEmpty()) {
                val hBucket = (zdt.hour / 2) * 2
                if (hBucket in excludedHours) return@filter false
            }
            if (skipNewsDays && com.btcusdt.lab.engine.EconomicCalendar.isNewsDay(p.entryMs)) return@filter false
            true
        }
    }

    /**
     * Simulates Precision Tuning (SL cushion +R and/or TP trim -R) on a list of
     * accounted positions using chronological 1-minute intrabar resolution
     * when [minuteArchive] is provided (falling back to conservative hourly bars
     * without skipping the exit bar).
     */
    fun applyPrecisionTuning(
        positions: List<AccountedPosition>,
        candles: List<Candle>,
        slCushionR: Double = 0.0,
        tpTrimR: Double = 0.0,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null
    ): List<AccountedPosition> {
        if (slCushionR <= 0.0 && tpTrimR <= 0.0) return positions

        fun findCandleStartIdx(targetMs: Long): Int {
            var lo = 0
            var hi = candles.size - 1
            var ans = candles.size
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (candles[mid].openTimeMs >= targetMs) {
                    ans = mid
                    hi = mid - 1
                } else {
                    lo = mid + 1
                }
            }
            return ans
        }

        fun findMinIdx(arch: com.btcusdt.lab.model.PackedMinuteArchive, targetMs: Long): Int {
            val raw = arch.openMs.binarySearch(targetMs)
            return if (raw >= 0) raw else (-raw - 1)
        }

        val hasMin = minuteArchive != null && minuteArchive.size > 0
        val minScale = if (hasMin) minuteArchive!!.priceScale.toDouble().coerceAtLeast(1.0) else 100.0
        val hourStepMs = if (candles.size >= 2) (candles[1].openTimeMs - candles[0].openTimeMs).coerceAtLeast(60_000L) else 3_600_000L

        return positions.map { p ->
            val sl = p.slPrice ?: return@map p
            val tp = p.tpPrice ?: return@map p
            val riskPts = abs(p.entryPrice - sl)
            if (riskPts <= 1e-6) return@map p
            val targetR = abs(tp - p.entryPrice) / riskPts
            val rUsd = (riskPts * abs(p.originalSize)).coerceAtLeast(1.0)
            val effectiveTpR = if (tpTrimR > 0.0) (targetR - tpTrimR).coerceAtLeast(0.25) else targetR
            val tpScale = if (tpTrimR > 0.0 && targetR > 1e-6) (effectiveTpR / targetR).coerceIn(0.25, 1.0) else 1.0

            if (p.isWin) {
                if (tpTrimR <= 0.0) return@map p
                val newPnl = p.reportedPnl * tpScale
                val newBroker = p.brokerPnl * tpScale
                val newTp = if (p.side.equals("BUY", ignoreCase = true)) {
                    p.entryPrice + effectiveTpR * riskPts
                } else {
                    p.entryPrice - effectiveTpR * riskPts
                }
                return@map p.copy(
                    reportedPnl = newPnl,
                    brokerPnl = newBroker,
                    tpPrice = newTp,
                    rawComment = "${p.rawComment} (TP-${tpTrimR}R)"
                )
            }

            if (p.isLoss) {
                val isBuy = p.side.equals("BUY", ignoreCase = true)
                val checkTp = if (tpTrimR > 0.0) {
                    if (isBuy) p.entryPrice + effectiveTpR * riskPts else p.entryPrice - effectiveTpR * riskPts
                } else tp
                val widenedSl = if (slCushionR > 0.0) {
                    if (isBuy) sl - slCushionR * riskPts else sl + slCushionR * riskPts
                } else sl

                // 1) Chronological 1m verification when covered by minuteArchive (strictly checks SL before TP)
                if (hasMin && p.entryMs >= minuteArchive!!.firstMs && p.exitMs <= minuteArchive.lastMs) {
                    val exitMinBoundary = (p.exitMs / 60_000L) * 60_000L
                    val entryMinBoundary = (p.entryMs / 60_000L) * 60_000L
                    val startMs = if (tpTrimR > 0.0) entryMinBoundary else exitMinBoundary
                    val cutoffMs = p.entryMs + 24L * 3_600_000L
                    var idx = findMinIdx(minuteArchive, startMs)
                    var hitTpTimeMs: Long? = null
                    while (idx < minuteArchive.size && minuteArchive.openMs[idx] <= cutoffMs) {
                        val tMs = minuteArchive.openMs[idx]
                        val hi = minuteArchive.highCents[idx].toDouble() / minScale
                        val lo = minuteArchive.lowCents[idx].toDouble() / minScale
                        // Once at/after original SL exit minute (or after entry when tpTrim also active), check widened SL FIRST
                        val checkSlHere = (tMs >= exitMinBoundary) || (tpTrimR > 0.0 && tMs > entryMinBoundary)
                        val hitWidenedSl = checkSlHere && (if (isBuy) lo <= widenedSl else hi >= widenedSl)
                        if (hitWidenedSl) {
                            hitTpTimeMs = null
                            break
                        }
                        val reachedTp = if (isBuy) hi >= checkTp else lo <= checkTp
                        if (reachedTp) {
                            hitTpTimeMs = tMs
                            break
                        }
                        idx++
                    }
                    if (hitTpTimeMs != null) {
                        val savedPnl = effectiveTpR * rUsd
                        val tag = if (tpTrimR > 0.0 && slCushionR > 0.0) "TP (SL+${slCushionR}R/Trim-${tpTrimR}R)"
                        else if (tpTrimR > 0.0) "TP (Trim -${tpTrimR}R)"
                        else "TP (SL +${slCushionR}R)"
                        return@map p.copy(
                            reportedPnl = savedPnl,
                            brokerPnl = savedPnl,
                            outcome = PositionOutcome.WIN,
                            isWin = true,
                            isLoss = false,
                            isCountedInWinRate = true,
                            exitPrice = checkTp,
                            exitMs = hitTpTimeMs,
                            tpPrice = checkTp,
                            rawComment = tag
                        )
                    }
                    if (slCushionR > 0.0) {
                        val mult = 1.0 + slCushionR
                        return@map p.copy(
                            reportedPnl = p.reportedPnl * mult,
                            brokerPnl = p.brokerPnl * mult,
                            rawComment = "${p.rawComment} (+${slCushionR}R)"
                        )
                    }
                    return@map p
                }

                // 2) Fallback on coarse bars ONLY when minuteArchive is absent: never skip exit bar & check SL before TP
                if (tpTrimR > 0.0) {
                    val mfeR = p.mfe / rUsd
                    if (mfeR >= effectiveTpR && slCushionR <= 0.0) {
                        val savedPnl = effectiveTpR * rUsd
                        return@map p.copy(
                            reportedPnl = savedPnl,
                            brokerPnl = savedPnl,
                            outcome = PositionOutcome.WIN,
                            isWin = true,
                            isLoss = false,
                            isCountedInWinRate = true,
                            exitPrice = checkTp,
                            tpPrice = checkTp,
                            rawComment = "TP (Trim -${tpTrimR}R)"
                        )
                    }
                }

                if (slCushionR > 0.0) {
                    var hitTpTimeMs: Long? = null
                    if (candles.isNotEmpty()) {
                        val exitBarBoundary = (p.exitMs / hourStepMs) * hourStepMs
                        val cutoffMs = p.entryMs + 24L * 3_600_000L
                        var idx = findCandleStartIdx(exitBarBoundary)
                        while (idx < candles.size && candles[idx].openTimeMs <= cutoffMs) {
                            val b = candles[idx]
                            val hitWidenedSl = if (isBuy) b.low <= widenedSl else b.high >= widenedSl
                            if (hitWidenedSl) {
                                hitTpTimeMs = null
                                break
                            }
                            val reachedTp = if (isBuy) b.high >= checkTp else b.low <= checkTp
                            if (reachedTp) {
                                hitTpTimeMs = b.openTimeMs
                                break
                            }
                            idx++
                        }
                    }

                    if (hitTpTimeMs != null) {
                        val savedPnl = effectiveTpR * rUsd
                        return@map p.copy(
                            reportedPnl = savedPnl,
                            brokerPnl = savedPnl,
                            outcome = PositionOutcome.WIN,
                            isWin = true,
                            isLoss = false,
                            isCountedInWinRate = true,
                            exitPrice = checkTp,
                            exitMs = hitTpTimeMs,
                            tpPrice = checkTp,
                            rawComment = "TP (SL +${slCushionR}R)"
                        )
                    } else {
                        val mult = 1.0 + slCushionR
                        return@map p.copy(
                            reportedPnl = p.reportedPnl * mult,
                            brokerPnl = p.brokerPnl * mult,
                            rawComment = "${p.rawComment} (+${slCushionR}R)"
                        )
                    }
                }
            }
            p
        }
    }

    data class BeAnalysisStats(
        val totalPositions: Int = 0,
        val beCount: Int = 0,
        val bePct: Double = 0.0,
        val avgMfeR: Double = 0.0,
        val maxMfeR: Double = 0.0,
        val bucket0to1R: Int = 0,
        val bucket1to2R: Int = 0,
        val bucket2to3R: Int = 0,
        val bucket3to4R: Int = 0,
        val bucket4PlusR: Int = 0,
        val wouldHitSlCount: Int = 0,
        val wouldHitTpCount: Int = 0,
        val unresolvedCount: Int = 0,
        val currentNet: Double = 0.0,
        val currentWr: Double = 0.0,
        val currentPf: Double = 0.0,
        val currentDd: Double = 0.0,
        val noBeNet: Double = 0.0,
        val noBeWr: Double = 0.0,
        val noBePf: Double = 0.0,
        val noBeDd: Double = 0.0,
        val lockNet: Double = 0.0,
        val lockWr: Double = 0.0,
        val lockPf: Double = 0.0,
        val lockDd: Double = 0.0,
        val lockRecoveredCount: Int = 0,
        val isBeWorthIt: Boolean = true,
        val beValueDeltaUsd: Double = 0.0
    )

    private fun isBePosition(p: AccountedPosition): Boolean =
        p.outcome == PositionOutcome.PURE_BE || (abs(p.reportedPnl) < 0.01 && p.legs.any { it.exitId == "BE" })

    private fun traceBeOutcome(
        p: AccountedPosition,
        candles: List<Candle>,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null
    ): String {
        val sl = p.slPrice ?: return "UNRESOLVED"
        val tp = p.tpPrice ?: return "UNRESOLVED"
        val isBuy = p.side.equals("BUY", ignoreCase = true)
        val cutoffMs = p.entryMs + 24L * 3_600_000L
        if (minuteArchive != null && minuteArchive.size > 0 && p.exitMs <= minuteArchive.lastMs) {
            val scale = minuteArchive.priceScale.toDouble().coerceAtLeast(1.0)
            val startMin = (p.exitMs / 60_000L) * 60_000L
            val raw = minuteArchive.openMs.binarySearch(startMin)
            var idx = if (raw >= 0) raw else (-raw - 1)
            while (idx < minuteArchive.size && minuteArchive.openMs[idx] <= cutoffMs) {
                val hi = minuteArchive.highCents[idx].toDouble() / scale
                val lo = minuteArchive.lowCents[idx].toDouble() / scale
                val hitSl = if (isBuy) lo <= sl else hi >= sl
                val hitTp = if (isBuy) hi >= tp else lo <= tp
                if (hitSl) return "SL"
                if (hitTp) return "TP"
                idx++
            }
            return "UNRESOLVED"
        }
        if (candles.isEmpty()) return "UNRESOLVED"
        val barStep = if (candles.size >= 2) (candles[1].openTimeMs - candles[0].openTimeMs).coerceAtLeast(60_000L) else 3_600_000L
        val startBoundary = (p.exitMs / barStep) * barStep
        var lo = 0
        var hi = candles.size - 1
        var idx = candles.size
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (candles[mid].openTimeMs >= startBoundary) {
                idx = mid; hi = mid - 1
            } else {
                lo = mid + 1
            }
        }
        while (idx < candles.size && candles[idx].openTimeMs <= cutoffMs) {
            val b = candles[idx]
            val hitSl = if (isBuy) b.low <= sl else b.high >= sl
            val hitTp = if (isBuy) b.high >= tp else b.low <= tp
            if (hitSl) return "SL"
            if (hitTp) return "TP"
            idx++
        }
        return "UNRESOLVED"
    }

    private fun traceProfitLockClippedOnWinner(
        p: AccountedPosition,
        riskPts: Double,
        lockTriggerR: Double,
        lockProfitR: Double,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive?
    ): Boolean {
        if (minuteArchive == null || minuteArchive.size == 0 || riskPts <= 1e-6 || p.exitMs <= p.entryMs) return false
        if (p.exitMs > minuteArchive.lastMs) return false
        val isBuy = p.side.equals("BUY", ignoreCase = true)
        val trigPx = if (isBuy) p.entryPrice + riskPts * lockTriggerR else p.entryPrice - riskPts * lockTriggerR
        val lockPx = if (isBuy) p.entryPrice + riskPts * lockProfitR else p.entryPrice - riskPts * lockProfitR
        val scale = minuteArchive.priceScale.toDouble().coerceAtLeast(1.0)
        val startMin = ((p.entryMs / 60_000L) + 1L) * 60_000L
        val raw = minuteArchive.openMs.binarySearch(startMin)
        var idx = if (raw >= 0) raw else (-raw - 1)
        var locked = false
        while (idx < minuteArchive.size && minuteArchive.openMs[idx] <= p.exitMs) {
            val hi = minuteArchive.highCents[idx].toDouble() / scale
            val lo = minuteArchive.lowCents[idx].toDouble() / scale
            if (locked) {
                val hitLock = if (isBuy) lo <= lockPx else hi >= lockPx
                if (hitLock) return true
            }
            val reachedTrig = if (isBuy) hi >= trigPx else lo <= trigPx
            if (reachedTrig) locked = true
            idx++
        }
        return false
    }

    fun applyBeOverride(
        positions: List<AccountedPosition>,
        candles: List<Candle>,
        mode: String = "NONE",
        lockTriggerR: Double = 3.0,
        lockProfitR: Double = 1.0,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null
    ): List<AccountedPosition> {
        if (mode == "NONE") return positions
        return positions.map { p ->
            val sl = p.slPrice
            val tp = p.tpPrice
            val riskPts = if (sl != null) abs(p.entryPrice - sl) else 0.0
            val rUsd = if (riskPts > 1e-6 && abs(p.originalSize) > 1e-9) {
                (riskPts * abs(p.originalSize)).coerceAtLeast(1.0)
            } else {
                100.0
            }
            val isBuy = p.side.equals("BUY", ignoreCase = true)

            if (mode == "PROFIT_LOCK") {
                if (!isBePosition(p)) {
                    if (p.isWin && p.reportedPnl > 0.0 && riskPts > 1e-6 &&
                        traceProfitLockClippedOnWinner(p, riskPts, lockTriggerR, lockProfitR, minuteArchive)
                    ) {
                        val lockedPnl = lockProfitR * rUsd
                        val lockPx = if (isBuy) p.entryPrice + riskPts * lockProfitR else p.entryPrice - riskPts * lockProfitR
                        return@map p.copy(
                            reportedPnl = lockedPnl,
                            brokerPnl = lockedPnl,
                            outcome = PositionOutcome.WIN,
                            isCountedInWinRate = true,
                            isWin = true,
                            isLoss = false,
                            exitPrice = lockPx,
                            rawComment = "LockClip +${lockProfitR}R@${lockTriggerR}R"
                        )
                    }
                    return@map p
                }
                val mfeR = p.mfe / rUsd
                if (mfeR >= lockTriggerR) {
                    val lockedPnl = lockProfitR * rUsd
                    val lockPx = if (isBuy) p.entryPrice + riskPts * lockProfitR else p.entryPrice - riskPts * lockProfitR
                    return@map p.copy(
                        reportedPnl = lockedPnl,
                        brokerPnl = lockedPnl,
                        outcome = PositionOutcome.WIN,
                        isCountedInWinRate = true,
                        isWin = true,
                        isLoss = false,
                        exitPrice = lockPx,
                        rawComment = "Lock +${lockProfitR}R@${lockTriggerR}R"
                    )
                }
                return@map p
            }

            if (!isBePosition(p)) return@map p
            val targetR = if (tp != null && riskPts > 1e-6) abs(tp - p.entryPrice) / riskPts else 5.0
            if (mode == "NO_BE") {
                if (sl == null || tp == null) {
                    return@map p.copy(
                        reportedPnl = -rUsd,
                        brokerPnl = -rUsd,
                        outcome = PositionOutcome.LOSS,
                        isCountedInWinRate = true,
                        isWin = false,
                        isLoss = true,
                        rawComment = "No-BE -> SL"
                    )
                }
                return@map when (traceBeOutcome(p, candles, minuteArchive)) {
                    "SL" -> p.copy(
                        reportedPnl = -rUsd,
                        brokerPnl = -rUsd,
                        outcome = PositionOutcome.LOSS,
                        isCountedInWinRate = true,
                        isWin = false,
                        isLoss = true,
                        exitPrice = sl,
                        rawComment = "NoBE->SL"
                    )
                    "TP" -> {
                        val tpPnl = targetR * rUsd
                        p.copy(
                            reportedPnl = tpPnl,
                            brokerPnl = tpPnl,
                            outcome = PositionOutcome.WIN,
                            isCountedInWinRate = true,
                            isWin = true,
                            isLoss = false,
                            exitPrice = tp,
                            rawComment = "NoBE->TP"
                        )
                    }
                    else -> p
                }
            }
            p
        }
    }

    fun computeBeAnalysisStats(
        positions: List<AccountedPosition>,
        candles: List<Candle>,
        includedZones: Set<String> = setOf("A", "B", "C", "D"),
        lockTriggerR: Double = 3.0,
        lockProfitR: Double = 1.0,
        minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null
    ): BeAnalysisStats {
        val scoped = positions.filter { it.zone in includedZones }
        val beList = scoped.filter { isBePosition(it) }
        val curStats = computeStats(scoped, includedZones = includedZones)
        val noBePos = applyBeOverride(scoped, candles, "NO_BE", lockTriggerR, lockProfitR, minuteArchive)
        val noBeStats = computeStats(noBePos, includedZones = includedZones)
        val lockPos = applyBeOverride(scoped, candles, "PROFIT_LOCK", lockTriggerR, lockProfitR, minuteArchive)
        val lockStats = computeStats(lockPos, includedZones = includedZones)

        var sumMfeR = 0.0
        var maxMfeR = 0.0
        var b0 = 0; var b1 = 0; var b2 = 0; var b3 = 0; var b4 = 0
        var wouldSl = 0; var wouldTp = 0; var unres = 0
        var lockRec = 0

        for (p in beList) {
            val sl = p.slPrice
            val riskPts = if (sl != null) abs(p.entryPrice - sl) else 0.0
            val rUsd = if (riskPts > 1e-6) (riskPts * abs(p.originalSize)).coerceAtLeast(1.0) else 100.0
            val mfeR = (p.mfe / rUsd).coerceAtLeast(0.0)
            sumMfeR += mfeR
            if (mfeR > maxMfeR) maxMfeR = mfeR
            when {
                mfeR < 1.0 -> b0++
                mfeR < 2.0 -> b1++
                mfeR < 3.0 -> b2++
                mfeR < 4.0 -> b3++
                else -> b4++
            }
            if (mfeR >= lockTriggerR) lockRec++
            when (traceBeOutcome(p, candles, minuteArchive)) {
                "SL" -> wouldSl++
                "TP" -> wouldTp++
                else -> unres++
            }
        }

        val delta = curStats.reportedNet - noBeStats.reportedNet
        return BeAnalysisStats(
            totalPositions = scoped.size,
            beCount = beList.size,
            bePct = if (scoped.isNotEmpty()) (beList.size * 100.0) / scoped.size else 0.0,
            avgMfeR = if (beList.isNotEmpty()) sumMfeR / beList.size else 0.0,
            maxMfeR = maxMfeR,
            bucket0to1R = b0,
            bucket1to2R = b1,
            bucket2to3R = b2,
            bucket3to4R = b3,
            bucket4PlusR = b4,
            wouldHitSlCount = wouldSl,
            wouldHitTpCount = wouldTp,
            unresolvedCount = unres,
            currentNet = curStats.reportedNet,
            currentWr = curStats.winRate,
            currentPf = curStats.profitFactor,
            currentDd = curStats.closedDrawdown,
            noBeNet = noBeStats.reportedNet,
            noBeWr = noBeStats.winRate,
            noBePf = noBeStats.profitFactor,
            noBeDd = noBeStats.closedDrawdown,
            lockNet = lockStats.reportedNet,
            lockWr = lockStats.winRate,
            lockPf = lockStats.profitFactor,
            lockDd = lockStats.closedDrawdown,
            lockRecoveredCount = lockRec,
            isBeWorthIt = delta >= 0.0,
            beValueDeltaUsd = delta
        )
    }
}
