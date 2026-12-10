package com.btcusdt.lab.engine

import com.btcusdt.lab.model.PropFirmMaxLossMode
import com.btcusdt.lab.model.PropFirmRiskSweepPoint
import com.btcusdt.lab.model.PropFirmRulesPreset
import com.btcusdt.lab.model.PropFirmSimConfig
import com.btcusdt.lab.model.PropFirmSimResult
import com.btcusdt.lab.model.PropFirmSizingBasis
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object PropFirmSimEngine {

    val PRESETS: List<PropFirmRulesPreset> = listOf(
        PropFirmRulesPreset(
            id = "ftmo_2step_100k",
            name = "FTMO 2-Step ($100K)",
            category = "Forex/CFD",
            accountSize = 100_000.0,
            phasesCount = 2,
            phase1TargetPct = 10.0,
            phase2TargetPct = 5.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 4,
            maxTradingDays = 0,
            challengeFeeUsd = 540.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        ),
        PropFirmRulesPreset(
            id = "fundednext_2step_100k",
            name = "FundedNext Stellar 2-Step ($100K)",
            category = "Forex/CFD",
            accountSize = 100_000.0,
            phasesCount = 2,
            phase1TargetPct = 8.0,
            phase2TargetPct = 5.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 5,
            maxTradingDays = 0,
            challengeFeeUsd = 519.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        ),
        PropFirmRulesPreset(
            id = "fundingpips_2step_100k",
            name = "Funding Pips 2-Step ($100K)",
            category = "Forex/CFD",
            accountSize = 100_000.0,
            phasesCount = 2,
            phase1TargetPct = 8.0,
            phase2TargetPct = 5.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 3,
            maxTradingDays = 0,
            challengeFeeUsd = 399.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        ),
        PropFirmRulesPreset(
            id = "the5ers_highstakes_100k",
            name = "The5ers High Stakes ($100K)",
            category = "Forex/CFD",
            accountSize = 100_000.0,
            phasesCount = 2,
            phase1TargetPct = 8.0,
            phase2TargetPct = 5.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 3,
            maxTradingDays = 0,
            challengeFeeUsd = 495.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        ),
        PropFirmRulesPreset(
            id = "ftmo_1step_100k",
            name = "FTMO 1-Step ($100K)",
            category = "Forex/CFD",
            accountSize = 100_000.0,
            phasesCount = 1,
            phase1TargetPct = 10.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 4,
            maxTradingDays = 0,
            challengeFeeUsd = 540.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        ),
        PropFirmRulesPreset(
            id = "apex_50k_eod",
            name = "Apex Trader $50K (EOD Trail)",
            category = "Futures",
            accountSize = 50_000.0,
            phasesCount = 1,
            phase1TargetPct = 6.0,
            maxLossPct = 5.0,
            maxLossMode = PropFirmMaxLossMode.TRAILING_LOCK_BE,
            dailyLossPct = 0.0,
            minTradingDays = 7,
            maxTradingDays = 0,
            challengeFeeUsd = 167.0,
            refundFeeOnPass = false,
            fundedTargetPayoutPct = 4.0,
            profitSplitPct = 90.0
        ),
        PropFirmRulesPreset(
            id = "topstep_50k_eod",
            name = "Topstep $50K Combine (EOD)",
            category = "Futures",
            accountSize = 50_000.0,
            phasesCount = 1,
            phase1TargetPct = 6.0,
            maxLossPct = 4.0,
            maxLossMode = PropFirmMaxLossMode.EOD_TRAILING,
            dailyLossPct = 2.0,
            minTradingDays = 2,
            maxTradingDays = 0,
            challengeFeeUsd = 49.0,
            refundFeeOnPass = false,
            fundedTargetPayoutPct = 4.0,
            profitSplitPct = 90.0
        ),
        PropFirmRulesPreset(
            id = "custom",
            name = "Custom Rules",
            category = "Custom",
            accountSize = 100_000.0,
            phasesCount = 2,
            phase1TargetPct = 8.0,
            phase2TargetPct = 5.0,
            maxLossPct = 10.0,
            maxLossMode = PropFirmMaxLossMode.STATIC,
            dailyLossPct = 5.0,
            minTradingDays = 4,
            maxTradingDays = 0,
            challengeFeeUsd = 500.0,
            refundFeeOnPass = true,
            fundedTargetPayoutPct = 5.0,
            profitSplitPct = 80.0
        )
    )

    private data class SimTrade(val rMult: Double, val rawPnlUsd: Double)
    private enum class Outcome { PASS, DAILY_DD, MAX_DD, TIME_LIMIT }

    private class SplitMix64(private var state: Long) {
        fun nextLong(): Long {
            state += -7046029254386353131L
            var z = state
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }
        fun nextDouble(): Double = ((nextLong() ushr 11) * 1.1102230246251565E-16)
        fun nextInt(bound: Int): Int = ((nextLong() ushr 1) % bound).toInt()
    }

    private fun extractDayGroups(legs: List<RawTradeLeg>): Triple<List<List<SimTrade>>, DoubleArray, String> {
        if (legs.isEmpty()) return Triple(emptyList(), doubleArrayOf(0.0, 0.0, 0.0, 0.0), "No trades")

        val losses = legs.mapNotNull { it.brokerPnl?.let { p -> if (p < -1e-6) abs(p) else null } }.sorted()
        val fallback1R = if (losses.isNotEmpty()) losses[losses.size / 2].coerceAtLeast(1.0) else 100.0

        val byDay = linkedMapOf<Long, MutableList<SimTrade>>()
        var wins = 0; var lossCount = 0; var winRSum = 0.0; var lossRSum = 0.0
        for (leg in legs) {
            val pnl = leg.brokerPnl ?: continue
            val sl = leg.slPrice
            val initRisk = if (sl != null && sl.isFinite() && abs(leg.entryPrice - sl) > 1e-9 && abs(leg.size) > 1e-9) {
                abs(leg.entryPrice - sl) * abs(leg.size)
            } else {
                fallback1R
            }
            val r = (pnl / initRisk).coerceIn(-10.0, 30.0)
            if (pnl > 1e-6) {
                wins++
                winRSum += r
            } else if (pnl < -1e-6) {
                lossCount++
                lossRSum += abs(r)
            }
            val dayKey = leg.entryMs / 86_400_000L
            byDay.getOrPut(dayKey) { ArrayList(4) }.add(SimTrade(r, pnl))
        }
        val dayGroups = byDay.values.toList()
        val totalDecisive = (wins + lossCount).coerceAtLeast(1)
        val wr = (wins.toDouble() / totalDecisive) * 100.0
        val avgWinR = if (wins > 0) winRSum / wins else 0.0
        val avgLossR = if (lossCount > 0) lossRSum / lossCount else 1.0
        val tpd = if (dayGroups.isNotEmpty()) legs.size.toDouble() / dayGroups.size else 1.0
        return Triple(dayGroups, doubleArrayOf(wr, avgWinR, avgLossR, tpd), "Empirical")
    }

    private fun buildManualDayGroups(cfg: PropFirmSimConfig): List<List<SimTrade>> {
        val rng = SplitMix64(cfg.seed xor 0x9E3779B97F4A7C15uL.toLong())
        val wr = (cfg.manualWinRatePct / 100.0).coerceIn(0.01, 0.99)
        val winR = cfg.manualAvgWinR.coerceAtLeast(0.1)
        val lossR = cfg.manualAvgLossR.coerceAtLeast(0.1)
        val tpd = cfg.manualTradesPerDay.coerceIn(0.2, 30.0)
        val riskUsd = cfg.accountSize * (cfg.riskPerTradePct / 100.0)
        val days = ArrayList<List<SimTrade>>(250)
        for (d in 0 until 250) {
            val base = tpd.toInt()
            val extra = if (rng.nextDouble() < (tpd - base)) 1 else 0
            val count = (base + extra).coerceAtLeast(1)
            val list = ArrayList<SimTrade>(count)
            for (t in 0 until count) {
                val r = if (rng.nextDouble() < wr) winR else -lossR
                list.add(SimTrade(r, r * riskUsd))
            }
            days.add(list)
        }
        return days
    }

    private fun runPhase(
        rng: SplitMix64,
        dayGroups: List<List<SimTrade>>,
        cfg: PropFirmSimConfig,
        targetPct: Double,
        riskPct: Double,
        recordPath: MutableList<Double>? = null
    ): Pair<Outcome, Int> {
        val initBal = cfg.accountSize.coerceAtLeast(1000.0)
        val targetBal = initBal * (1.0 + targetPct / 100.0)
        val maxDdAmount = initBal * (cfg.maxLossPct / 100.0)
        val dailyDdAmount = initBal * (cfg.dailyLossPct / 100.0)
        val hasDailyLimit = cfg.dailyLossPct > 0.0
        val minDays = cfg.minTradingDays.coerceAtLeast(0)
        val maxDays = if (cfg.maxTradingDays > 0) cfg.maxTradingDays else 365
        val stayProb = if (cfg.blockSize <= 1) 0.0 else 1.0 - (1.0 / cfg.blockSize.toDouble())
        val nDays = dayGroups.size

        var equity = initBal
        var peakEquity = initBal
        var maxFloor = initBal - maxDdAmount
        var dayIdx = rng.nextInt(nDays)

        recordPath?.add(equity)

        for (day in 1..maxDays) {
            if (day > 1) {
                dayIdx = if (rng.nextDouble() < stayProb) (dayIdx + 1) % nDays else rng.nextInt(nDays)
            }
            val dayStartEq = equity
            val dailyFloor = dayStartEq - dailyDdAmount
            val trades = dayGroups[dayIdx]

            for (tr in trades) {
                val pnl = if (cfg.sizingBasis == PropFirmSizingBasis.STRATEGY_ACTUAL_PNL) {
                    tr.rawPnlUsd
                } else {
                    initBal * (riskPct / 100.0) * tr.rMult
                }
                equity += pnl
                if (equity > peakEquity) peakEquity = equity

                if (cfg.maxLossMode == PropFirmMaxLossMode.INTRADAY_TRAILING) {
                    maxFloor = max(maxFloor, peakEquity - maxDdAmount)
                } else if (cfg.maxLossMode == PropFirmMaxLossMode.TRAILING_LOCK_BE && maxFloor < initBal) {
                    maxFloor = min(initBal, max(maxFloor, peakEquity - maxDdAmount))
                }

                if (hasDailyLimit && equity <= dailyFloor) {
                    recordPath?.add(equity)
                    return Outcome.DAILY_DD to day
                }
                if (equity <= maxFloor) {
                    recordPath?.add(equity)
                    return Outcome.MAX_DD to day
                }
                if (equity >= targetBal && day >= minDays) {
                    recordPath?.add(equity)
                    return Outcome.PASS to day
                }
            }

            if (cfg.maxLossMode == PropFirmMaxLossMode.EOD_TRAILING) {
                maxFloor = max(maxFloor, equity - maxDdAmount)
                if (equity <= maxFloor) {
                    recordPath?.add(equity)
                    return Outcome.MAX_DD to day
                }
            }
            recordPath?.add(equity)
        }
        return Outcome.TIME_LIMIT to maxDays
    }

    private fun runBatch(
        dayGroups: List<List<SimTrade>>,
        cfg: PropFirmSimConfig,
        riskPct: Double,
        sims: Int,
        seedOffset: Long,
        collectPaths: Boolean
    ): BatchStats {
        val rng = SplitMix64(cfg.seed xor seedOffset)
        var p1Pass = 0; var p2Pass = 0; var p3Pass = 0; var allPass = 0
        var dailyBreach = 0; var maxDdBreach = 0; var timeBreach = 0
        var fundedPass = 0
        val passDays = ArrayList<Int>(sims / 4)
        val passedPaths = ArrayList<List<Double>>(8)
        val failedPaths = ArrayList<List<Double>>(8)
        val pathGrid = if (collectPaths) Array(61) { DoubleArray(sims) } else null

        val phases = cfg.phasesCount.coerceIn(1, 3)

        for (s in 0 until sims) {
            val needPath = collectPaths && (passedPaths.size < 8 || failedPaths.size < 8 || pathGrid != null)
            val path = if (needPath) ArrayList<Double>(64) else null

            val (o1, d1) = runPhase(rng, dayGroups, cfg, cfg.phase1TargetPct, riskPct, path)
            var totalDays = d1
            var finalOutcome = o1

            if (o1 == Outcome.PASS) {
                p1Pass++
                if (phases >= 2) {
                    val (o2, d2) = runPhase(rng, dayGroups, cfg, cfg.phase2TargetPct, riskPct, path)
                    totalDays += d2
                    finalOutcome = o2
                    if (o2 == Outcome.PASS) {
                        p2Pass++
                        if (phases >= 3) {
                            val (o3, d3) = runPhase(rng, dayGroups, cfg, cfg.phase3TargetPct, riskPct, path)
                            totalDays += d3
                            finalOutcome = o3
                            if (o3 == Outcome.PASS) p3Pass++
                        }
                    }
                }
            }

            when (finalOutcome) {
                Outcome.PASS -> {
                    allPass++
                    passDays.add(totalDays)
                    if (collectPaths && passedPaths.size < 8 && path != null) passedPaths.add(path)
                    // Funded stage payout check
                    val (fOut, _) = runPhase(rng, dayGroups, cfg, cfg.fundedTargetPayoutPct, riskPct, null)
                    if (fOut == Outcome.PASS) fundedPass++
                }
                Outcome.DAILY_DD -> {
                    dailyBreach++
                    if (collectPaths && failedPaths.size < 8 && path != null) failedPaths.add(path)
                }
                Outcome.MAX_DD -> {
                    maxDdBreach++
                    if (collectPaths && failedPaths.size < 8 && path != null) failedPaths.add(path)
                }
                Outcome.TIME_LIMIT -> {
                    timeBreach++
                    if (collectPaths && failedPaths.size < 8 && path != null) failedPaths.add(path)
                }
            }

            if (pathGrid != null && path != null && path.isNotEmpty()) {
                val last = path.last()
                for (step in 0..60) {
                    val idx = (step * (path.size - 1)) / 60
                    pathGrid[step][s] = if (idx < path.size) path[idx] else last
                }
            }
        }

        return BatchStats(
            sims = sims,
            p1Pass = p1Pass,
            p2Pass = p2Pass,
            p3Pass = p3Pass,
            allPass = allPass,
            fundedPass = fundedPass,
            dailyBreach = dailyBreach,
            maxDdBreach = maxDdBreach,
            timeBreach = timeBreach,
            passDays = passDays,
            passedPaths = passedPaths,
            failedPaths = failedPaths,
            pathGrid = pathGrid
        )
    }

    private class BatchStats(
        val sims: Int,
        val p1Pass: Int,
        val p2Pass: Int,
        val p3Pass: Int,
        val allPass: Int,
        val fundedPass: Int,
        val dailyBreach: Int,
        val maxDdBreach: Int,
        val timeBreach: Int,
        val passDays: List<Int>,
        val passedPaths: List<List<Double>>,
        val failedPaths: List<List<Double>>,
        val pathGrid: Array<DoubleArray>?
    )

    suspend fun simulate(
        sourceId: String,
        sourceLabel: String,
        legs: List<RawTradeLeg>,
        cfg: PropFirmSimConfig
    ): PropFirmSimResult = coroutineScope {
        val t0 = System.currentTimeMillis()
        val isManual = sourceId == "MANUAL_STATS"
        val (dayGroups, summaryStats) = if (isManual) {
            val g = buildManualDayGroups(cfg)
            g to doubleArrayOf(cfg.manualWinRatePct, cfg.manualAvgWinR, cfg.manualAvgLossR, cfg.manualTradesPerDay)
        } else {
            val (g, st, _) = extractDayGroups(legs)
            g to st
        }
        val tradeCount = if (isManual) 250 else legs.size
        require(dayGroups.isNotEmpty()) { "No trades available for Prop Firm simulation" }

        val totalSims = cfg.simulationsCount.coerceIn(500, 20_000)
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val perWorker = totalSims / workers
        val batches = (0 until workers).map { w ->
            val count = if (w == workers - 1) totalSims - perWorker * (workers - 1) else perWorker
            async(Dispatchers.Default) {
                currentCoroutineContext().ensureActive()
                runBatch(dayGroups, cfg, cfg.riskPerTradePct, count, (w + 1) * 0x517CC1B727220A95L, collectPaths = (w == 0))
            }
        }.awaitAll()

        var p1 = 0; var p2 = 0; var p3 = 0; var allPass = 0; var funded = 0
        var dailyB = 0; var maxB = 0; var timeB = 0
        val allPassDays = ArrayList<Int>(totalSims / 4)
        for (b in batches) {
            p1 += b.p1Pass; p2 += b.p2Pass; p3 += b.p3Pass; allPass += b.allPass; funded += b.fundedPass
            dailyB += b.dailyBreach; maxB += b.maxDdBreach; timeB += b.timeBreach
            allPassDays.addAll(b.passDays)
        }

        val p = allPass.toDouble() / totalSims
        val z = 1.96
        val denom = 1.0 + z * z / totalSims
        val center = (p + z * z / (2.0 * totalSims)) / denom
        val margin = (z * sqrt((p * (1.0 - p) + z * z / (4.0 * totalSims)) / totalSims)) / denom
        val ciLow = ((center - margin) * 100.0).coerceIn(0.0, 100.0)
        val ciHigh = ((center + margin) * 100.0).coerceIn(0.0, 100.0)

        val passRatePct = p * 100.0
        val fundedRateGivenPass = if (allPass > 0) funded.toDouble() / allPass else 0.0
        val payoutUsd = cfg.accountSize * (cfg.fundedTargetPayoutPct / 100.0) * (cfg.profitSplitPct / 100.0)
        val fee = cfg.challengeFeeUsd
        val expectedAttempts = if (p > 1e-5) 1.0 / p else 999.0
        val expectedCost = expectedAttempts * fee
        val expectedNetOnPass = payoutUsd + (if (cfg.refundFeeOnPass) fee else 0.0) - fee
        val evUsd = p * fundedRateGivenPass * expectedNetOnPass - (1.0 - p * fundedRateGivenPass) * fee

        allPassDays.sort()
        val medianDays = if (allPassDays.isNotEmpty()) allPassDays[allPassDays.size / 2] else 0

        val b0 = batches.first()
        val p5Path = ArrayList<Double>(61)
        val p50Path = ArrayList<Double>(61)
        val p95Path = ArrayList<Double>(61)
        val grid = b0.pathGrid
        if (grid != null) {
            for (step in 0..60) {
                val arr = grid[step].copyOf()
                arr.sort()
                p5Path.add(arr[(arr.size * 0.05).toInt().coerceIn(0, arr.lastIndex)])
                p50Path.add(arr[(arr.size * 0.50).toInt().coerceIn(0, arr.lastIndex)])
                p95Path.add(arr[(arr.size * 0.95).toInt().coerceIn(0, arr.lastIndex)])
            }
        }

        val sweepPoints = if (cfg.runRiskSweep && cfg.sizingBasis == PropFirmSizingBasis.NORMALIZED_R_RISK_PCT) {
            val risks = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0)
            risks.mapIndexed { idx, r ->
                async(Dispatchers.Default) {
                    currentCoroutineContext().ensureActive()
                    val bs = runBatch(dayGroups, cfg, r, 2500, (idx + 100L) * 0x94D049BB133111EBuL.toLong(), collectPaths = false)
                    val rp = bs.allPass.toDouble() / bs.sims
                    val rFundedGivenPass = if (bs.allPass > 0) bs.fundedPass.toDouble() / bs.allPass else 0.0
                    val rEv = rp * rFundedGivenPass * expectedNetOnPass - (1.0 - rp * rFundedGivenPass) * fee
                    val rAttempts = if (rp > 1e-5) 1.0 / rp else 999.0
                    val sortedD = bs.passDays.sorted()
                    val medD = if (sortedD.isNotEmpty()) sortedD[sortedD.size / 2] else 0
                    PropFirmRiskSweepPoint(
                        riskPct = r,
                        passRatePct = rp * 100.0,
                        expectedValueUsd = rEv,
                        expectedAttempts = rAttempts,
                        medianDays = medD,
                        fundedSurvivalPct = rFundedGivenPass * 100.0
                    )
                }
            }.awaitAll()
        } else emptyList()

        val optRisk = sweepPoints.maxByOrNull { it.expectedValueUsd }?.riskPct

        PropFirmSimResult(
            sourceId = sourceId,
            sourceLabel = sourceLabel,
            tradeCount = tradeCount,
            winRatePct = summaryStats[0],
            avgWinR = summaryStats[1],
            avgLossR = summaryStats[2],
            tradesPerDay = summaryStats[3],
            passRatePct = passRatePct,
            passRateCiLowPct = ciLow,
            passRateCiHighPct = ciHigh,
            phase1PassPct = (p1.toDouble() / totalSims) * 100.0,
            phase2PassPct = if (cfg.phasesCount >= 2 && p1 > 0) (p2.toDouble() / p1) * 100.0 else 0.0,
            phase3PassPct = if (cfg.phasesCount >= 3 && p2 > 0) (p3.toDouble() / p2) * 100.0 else 0.0,
            expectedAttempts = expectedAttempts,
            expectedCostUsd = expectedCost,
            expectedValueUsd = evUsd,
            medianDaysToFund = medianDays,
            fundedPayoutRatePct = fundedRateGivenPass * 100.0,
            dailyBreachPct = (dailyB.toDouble() / totalSims) * 100.0,
            maxDdBreachPct = (maxB.toDouble() / totalSims) * 100.0,
            timeBreachPct = (timeB.toDouble() / totalSims) * 100.0,
            samplePassedPaths = b0.passedPaths,
            sampleFailedPaths = b0.failedPaths,
            p5Path = p5Path,
            p50Path = p50Path,
            p95Path = p95Path,
            riskSweep = sweepPoints,
            optimalRiskPct = optRisk,
            durationMs = System.currentTimeMillis() - t0
        )
    }
}
