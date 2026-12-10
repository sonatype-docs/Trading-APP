package com.btcusdt.lab.engine

import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.Mt5DealHistory
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class Mt5JournalTrade(
    val positionId: String,
    val symbol: String,
    val side: String, // BUY or SELL
    val volume: Double,
    val entryPrice: Double,
    val exitPrice: Double,
    val entryMs: Long,
    val exitMs: Long,
    val holdMinutes: Double,
    val grossPnl: Double,
    val commission: Double,
    val swap: Double,
    val netPnl: Double,
    val exitCount: Int,
    val weekday: String,
    val hourIst: Int,
    val session: String,
    val dateIst: LocalDate
)

data class JournalBucketStat(
    val label: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val winRate: Double,
    val profitFactor: Double,
    val netPnl: Double
)

data class Mt5JournalStats(
    // Core (12)
    val netPnl: Double,
    val grossProfit: Double,
    val grossLoss: Double,
    val profitFactor: Double,
    val expectancyPerTrade: Double,
    val expectancyPerDay: Double,
    val winRate: Double,
    val lossRate: Double,
    val beRate: Double,
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    // Zella Score & Ratios (8)
    val zellaScore: Double,
    val sharpeRatio: Double,
    val sortinoRatio: Double,
    val calmarRatio: Double,
    val recoveryFactor: Double,
    val payoffRatio: Double,
    val kellyPct: Double,
    val sqn: Double,
    // Averages & Extremes (10)
    val avgWin: Double,
    val avgLoss: Double,
    val largestWin: Double,
    val largestLoss: Double,
    val medianPnl: Double,
    val stdDevPnl: Double,
    val totalVolume: Double,
    val avgVolume: Double,
    val totalCommission: Double,
    val totalSwap: Double,
    // Drawdown & Streaks (8)
    val maxDrawdownUsd: Double,
    val maxDrawdownPct: Double,
    val avgDrawdownUsd: Double,
    val currentStreak: Int,
    val maxWinStreak: Int,
    val maxLossStreak: Int,
    val longestDdTrades: Int,
    val underwaterTrades: Int,
    // Daily & Consistency (8)
    val tradingDays: Int,
    val winningDays: Int,
    val losingDays: Int,
    val dayWinRate: Double,
    val bestDayUsd: Double,
    val worstDayUsd: Double,
    val avgDailyPnl: Double,
    val consistencyBestDayPct: Double,
    // Time & Duration (6)
    val avgHoldMin: Double,
    val avgWinHoldMin: Double,
    val avgLossHoldMin: Double,
    val shortestHoldMin: Double,
    val longestHoldMin: Double,
    val tradesPerDay: Double,
    // Execution & Breakdown (6)
    val longTrades: Int,
    val longWinRate: Double,
    val longNetPnl: Double,
    val shortTrades: Int,
    val shortWinRate: Double,
    val shortNetPnl: Double,
    val partialExitTrades: Int,
    val bestSymbol: String,
    val bestSession: String,
    val bestWeekday: String,
    // Series & Buckets
    val equityCurve: List<EquityPoint>,
    val dailyPnl: List<Pair<LocalDate, Double>>,
    val bySymbol: List<JournalBucketStat>,
    val byWeekday: List<JournalBucketStat>,
    val bySession: List<JournalBucketStat>,
    val byHourIst: List<JournalBucketStat>
)

object Mt5JournalEngine {
    private val MT5_TIME_FMT = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss")
    private val IST = ZoneId.of("Asia/Kolkata")

    private fun parseBrokerMs(raw: String): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        return runCatching {
            LocalDateTime.parse(s, MT5_TIME_FMT)
                .toInstant(ZoneOffset.ofHours(2))
                .toEpochMilli()
        }.getOrDefault(0L)
    }

    private fun sessionForIstHour(h: Int): String = when (h) {
        in 5..12 -> "Tokyo"
        in 13..17 -> "London"
        in 18..23 -> "New York"
        else -> "Late/Asia"
    }

    fun buildTrades(deals: List<Mt5DealHistory>): List<Mt5JournalTrade> {
        if (deals.isEmpty()) return emptyList()
        val byPos = deals.groupBy { it.positionId }
        val out = ArrayList<Mt5JournalTrade>(byPos.size)
        for ((pid, list) in byPos) {
            if (pid.isBlank()) continue
            val ins = list.filter { it.entryType.contains("IN", ignoreCase = true) && !it.entryType.contains("OUT", ignoreCase = true) }
            val outs = list.filter { it.entryType.contains("OUT", ignoreCase = true) }
            if (outs.isEmpty()) continue
            val inVol = ins.sumOf { it.volume }.takeIf { it > 0.0 } ?: outs.sumOf { it.volume }
            val outVol = outs.sumOf { it.volume }.takeIf { it > 0.0 } ?: inVol
            val entryPx = if (ins.isNotEmpty() && inVol > 0.0) {
                ins.sumOf { it.price * it.volume } / inVol
            } else {
                outs.first().price
            }
            val exitPx = if (outVol > 0.0) outs.sumOf { it.price * it.volume } / outVol else outs.last().price
            val firstIn = ins.minByOrNull { parseBrokerMs(it.time) } ?: outs.minByOrNull { parseBrokerMs(it.time) }!!
            val lastOut = outs.maxByOrNull { parseBrokerMs(it.time) }!!
            val entryMs = parseBrokerMs(firstIn.time)
            val exitMs = parseBrokerMs(lastOut.time).coerceAtLeast(entryMs)
            val holdMin = ((exitMs - entryMs) / 60_000.0).coerceAtLeast(0.0)
            val side = if (ins.isNotEmpty()) {
                if (firstIn.type.contains("BUY", ignoreCase = true)) "BUY" else "SELL"
            } else {
                if (lastOut.type.contains("SELL", ignoreCase = true)) "BUY" else "SELL"
            }
            val gross = list.sumOf { it.profit }
            val comm = list.sumOf { it.commission }
            val swap = list.sumOf { it.swap }
            val net = gross + comm + swap
            val zdt = Instant.ofEpochMilli(if (exitMs > 0L) exitMs else System.currentTimeMillis()).atZone(IST)
            val wd = zdt.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            out += Mt5JournalTrade(
                positionId = pid,
                symbol = lastOut.symbol.ifBlank { firstIn.symbol },
                side = side,
                volume = outVol,
                entryPrice = entryPx,
                exitPrice = exitPx,
                entryMs = entryMs,
                exitMs = exitMs,
                holdMinutes = holdMin,
                grossPnl = gross,
                commission = comm,
                swap = swap,
                netPnl = net,
                exitCount = outs.size,
                weekday = wd,
                hourIst = zdt.hour,
                session = sessionForIstHour(zdt.hour),
                dateIst = zdt.toLocalDate()
            )
        }
        return out.sortedBy { it.exitMs }
    }

    private fun bucketStats(trades: List<Mt5JournalTrade>, keyFn: (Mt5JournalTrade) -> String): List<JournalBucketStat> {
        return trades.groupBy(keyFn).map { (lbl, list) ->
            val wins = list.count { it.netPnl > 0.01 }
            val losses = list.count { it.netPnl < -0.01 }
            val gp = list.filter { it.netPnl > 0.0 }.sumOf { it.netPnl }
            val gl = list.filter { it.netPnl < 0.0 }.sumOf { -it.netPnl }
            val pf = if (gl > 0.0) gp / gl else if (gp > 0.0) 99.0 else 0.0
            val wr = if (wins + losses > 0) wins * 100.0 / (wins + losses) else 0.0
            JournalBucketStat(lbl, list.size, wins, losses, wr, pf, list.sumOf { it.netPnl })
        }
    }

    fun computeStats(trades: List<Mt5JournalTrade>, accountBalance: Double = 5000.0): Mt5JournalStats {
        if (trades.isEmpty()) {
            return Mt5JournalStats(
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0, 0, 0, 0, 0,
                0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                0, 0.0, 0.0, 0, 0.0, 0.0, 0, "—", "—", "—",
                emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
            )
        }

        val sorted = trades.sortedBy { it.exitMs }
        val total = sorted.size
        val winList = sorted.filter { it.netPnl > 0.01 }
        val lossList = sorted.filter { it.netPnl < -0.01 }
        val beList = sorted.filter { abs(it.netPnl) <= 0.01 }

        val netPnl = sorted.sumOf { it.netPnl }
        val gp = winList.sumOf { it.netPnl }
        val gl = lossList.sumOf { -it.netPnl }
        val pf = if (gl > 0.0) gp / gl else if (gp > 0.0) 99.0 else 0.0
        val winRate = winList.size * 100.0 / total
        val lossRate = lossList.size * 100.0 / total
        val beRate = beList.size * 100.0 / total
        val expTrade = netPnl / total

        val avgWin = if (winList.isNotEmpty()) gp / winList.size else 0.0
        val avgLoss = if (lossList.isNotEmpty()) gl / lossList.size else 0.0
        val payoff = if (avgLoss > 0.0) avgWin / avgLoss else if (avgWin > 0.0) 99.0 else 0.0
        val largestWin = winList.maxOfOrNull { it.netPnl } ?: 0.0
        val largestLoss = lossList.minOfOrNull { it.netPnl } ?: 0.0

        val pnls = sorted.map { it.netPnl }.sorted()
        val medianPnl = if (total % 2 == 1) pnls[total / 2] else (pnls[total / 2 - 1] + pnls[total / 2]) / 2.0
        val variance = sorted.sumOf { (it.netPnl - expTrade) * (it.netPnl - expTrade) } / max(1, total - 1)
        val stdDev = sqrt(variance)
        val downVar = sorted.filter { it.netPnl < 0.0 }.sumOf { it.netPnl * it.netPnl } / max(1, total)
        val downDev = sqrt(downVar)
        val sharpe = if (stdDev > 1e-6) (expTrade / stdDev) * sqrt(total.toDouble()) else 0.0
        val sortino = if (downDev > 1e-6) (expTrade / downDev) * sqrt(total.toDouble()) else 0.0
        val sqn = if (stdDev > 1e-6) (expTrade / stdDev) * sqrt(total.toDouble().coerceAtMost(100.0)) else 0.0

        val pWin = winList.size.toDouble() / total
        val kellyPct = if (payoff > 0.0) ((pWin - (1.0 - pWin) / payoff) * 100.0).coerceIn(-100.0, 100.0) else 0.0

        // Equity curve, Drawdowns & Streaks
        var eq = 0.0
        var peak = 0.0
        var maxDd = 0.0
        var ddSum = 0.0
        var ddCount = 0
        var curDdLen = 0
        var maxDdLen = 0
        var underwater = 0
        val curve = ArrayList<EquityPoint>(total + 1)
        curve += EquityPoint(sorted.first().entryMs, 0.0, 0.0, 0.0)

        var curStreak = 0
        var maxWinStreak = 0
        var maxLossStreak = 0

        for (t in sorted) {
            eq += t.netPnl
            if (eq >= peak) {
                peak = eq
                curDdLen = 0
            } else {
                val dd = peak - eq
                if (dd > maxDd) maxDd = dd
                ddSum += dd
                ddCount++
                curDdLen++
                if (curDdLen > maxDdLen) maxDdLen = curDdLen
                underwater++
            }
            curve += EquityPoint(t.exitMs, eq, eq, peak - eq)

            if (t.netPnl > 0.01) {
                curStreak = if (curStreak > 0) curStreak + 1 else 1
                if (curStreak > maxWinStreak) maxWinStreak = curStreak
            } else if (t.netPnl < -0.01) {
                curStreak = if (curStreak < 0) curStreak - 1 else -1
                if (-curStreak > maxLossStreak) maxLossStreak = -curStreak
            }
        }
        val baseCap = accountBalance.coerceAtLeast(100.0)
        val maxDdPct = (maxDd / (baseCap + peak).coerceAtLeast(100.0)) * 100.0
        val avgDd = if (ddCount > 0) ddSum / ddCount else 0.0
        val recovery = if (maxDd > 1e-6) netPnl / maxDd else if (netPnl > 0) 99.0 else 0.0
        val calmar = if (maxDdPct > 1e-6) (netPnl / baseCap * 100.0) / maxDdPct else 0.0

        // Daily stats
        val dailyMap = sorted.groupBy { it.dateIst }.toSortedMap()
        val dailyList = dailyMap.map { (d, list) -> d to list.sumOf { it.netPnl } }
        val tradingDays = dailyList.size
        val winDays = dailyList.count { it.second > 0.01 }
        val lossDays = dailyList.count { it.second < -0.01 }
        val dayWr = if (tradingDays > 0) winDays * 100.0 / tradingDays else 0.0
        val bestDay = dailyList.maxOfOrNull { it.second } ?: 0.0
        val worstDay = dailyList.minOfOrNull { it.second } ?: 0.0
        val avgDaily = if (tradingDays > 0) netPnl / tradingDays else 0.0
        val consistencyBestPct = if (netPnl > 0.0) (bestDay / netPnl * 100.0).coerceIn(0.0, 100.0) else 100.0

        // Zella Score (0 - 100)
        val pfScore = (pf.coerceIn(0.0, 3.0) / 3.0) * 30.0
        val wrScore = (winRate.coerceIn(0.0, 75.0) / 75.0) * 25.0
        val ddScore = (1.0 - (maxDdPct / 25.0).coerceIn(0.0, 1.0)) * 25.0
        val consScore = (dayWr / 100.0) * 20.0
        val zellaScore = (pfScore + wrScore + ddScore + consScore).coerceIn(0.0, 100.0)

        // Hold times
        val avgHold = sorted.sumOf { it.holdMinutes } / total
        val avgWinHold = if (winList.isNotEmpty()) winList.sumOf { it.holdMinutes } / winList.size else 0.0
        val avgLossHold = if (lossList.isNotEmpty()) lossList.sumOf { it.holdMinutes } / lossList.size else 0.0
        val shortestHold = sorted.minOfOrNull { it.holdMinutes } ?: 0.0
        val longestHold = sorted.maxOfOrNull { it.holdMinutes } ?: 0.0

        // Long vs Short
        val longs = sorted.filter { it.side == "BUY" }
        val shorts = sorted.filter { it.side == "SELL" }
        val longWr = if (longs.isNotEmpty()) longs.count { it.netPnl > 0.01 } * 100.0 / longs.size else 0.0
        val shortWr = if (shorts.isNotEmpty()) shorts.count { it.netPnl > 0.01 } * 100.0 / shorts.size else 0.0

        val bySymbol = bucketStats(sorted) { it.symbol }.sortedByDescending { it.netPnl }
        val wdOrder = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val byWeekday = bucketStats(sorted) { it.weekday }.sortedBy { wdOrder.indexOf(it.label).let { idx -> if (idx < 0) 9 else idx } }
        val bySession = bucketStats(sorted) { it.session }.sortedByDescending { it.netPnl }
        val byHour = bucketStats(sorted) { "%02d:00".format(it.hourIst) }.sortedBy { it.label }

        return Mt5JournalStats(
            netPnl = netPnl,
            grossProfit = gp,
            grossLoss = gl,
            profitFactor = pf,
            expectancyPerTrade = expTrade,
            expectancyPerDay = avgDaily,
            winRate = winRate,
            lossRate = lossRate,
            beRate = beRate,
            totalTrades = total,
            wins = winList.size,
            losses = lossList.size,
            zellaScore = zellaScore,
            sharpeRatio = sharpe,
            sortinoRatio = sortino,
            calmarRatio = calmar,
            recoveryFactor = recovery,
            payoffRatio = payoff,
            kellyPct = kellyPct,
            sqn = sqn,
            avgWin = avgWin,
            avgLoss = avgLoss,
            largestWin = largestWin,
            largestLoss = largestLoss,
            medianPnl = medianPnl,
            stdDevPnl = stdDev,
            totalVolume = sorted.sumOf { it.volume },
            avgVolume = sorted.sumOf { it.volume } / total,
            totalCommission = sorted.sumOf { it.commission },
            totalSwap = sorted.sumOf { it.swap },
            maxDrawdownUsd = maxDd,
            maxDrawdownPct = maxDdPct,
            avgDrawdownUsd = avgDd,
            currentStreak = curStreak,
            maxWinStreak = maxWinStreak,
            maxLossStreak = maxLossStreak,
            longestDdTrades = maxDdLen,
            underwaterTrades = underwater,
            tradingDays = tradingDays,
            winningDays = winDays,
            losingDays = lossDays,
            dayWinRate = dayWr,
            bestDayUsd = bestDay,
            worstDayUsd = worstDay,
            avgDailyPnl = avgDaily,
            consistencyBestDayPct = consistencyBestPct,
            avgHoldMin = avgHold,
            avgWinHoldMin = avgWinHold,
            avgLossHoldMin = avgLossHold,
            shortestHoldMin = shortestHold,
            longestHoldMin = longestHold,
            tradesPerDay = if (tradingDays > 0) total.toDouble() / tradingDays else 0.0,
            longTrades = longs.size,
            longWinRate = longWr,
            longNetPnl = longs.sumOf { it.netPnl },
            shortTrades = shorts.size,
            shortWinRate = shortWr,
            shortNetPnl = shorts.sumOf { it.netPnl },
            partialExitTrades = sorted.count { it.exitCount > 1 },
            bestSymbol = bySymbol.firstOrNull()?.label ?: "—",
            bestSession = bySession.firstOrNull()?.label ?: "—",
            bestWeekday = byWeekday.maxByOrNull { it.netPnl }?.label ?: "—",
            equityCurve = curve,
            dailyPnl = dailyList,
            bySymbol = bySymbol,
            byWeekday = byWeekday,
            bySession = bySession,
            byHourIst = byHour
        )
    }
}
