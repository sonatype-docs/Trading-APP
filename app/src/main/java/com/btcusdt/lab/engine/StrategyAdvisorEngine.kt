package com.btcusdt.lab.engine

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.StrategyAdvisorConfig
import com.btcusdt.lab.model.StrategyAdvisorResult
import com.btcusdt.lab.model.AdvisorStage
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

/** Offline ordered-pipeline optimizer. It deliberately uses the same accounting
 * functions as Strategy Tuner, so a result can be reproduced and applied directly. */
object StrategyAdvisorEngine {
    private data class Candidate(
        val beMode: String,
        val beTrigger: Double,
        val beProfit: Double,
        val sl: Double,
        val tp: Double,
        val days: Set<String>,
        val hours: Set<Int>
    )

    fun run(
        symbol: MarketSymbol,
        base: List<AccountedPosition>,
        candles: List<Candle>,
        archive: PackedMinuteArchive?,
        config: StrategyAdvisorConfig,
        onProgress: (Float) -> Unit = {}
    ): List<StrategyAdvisorResult> {
        if (base.isEmpty() || config.stages.isEmpty()) return emptyList()
        val orders = permutations(config.stages.distinct())
        val candidates = buildCandidates(config).let { all ->
            if (all.size <= config.maxCandidates) all
            else all.filterIndexed { index, _ -> index % (all.size / config.maxCandidates.coerceAtLeast(1)).coerceAtLeast(1) == 0 }.take(config.maxCandidates)
        }
        val total = (orders.size * candidates.size).coerceAtLeast(1)
        val out = ArrayList<StrategyAdvisorResult>(minOf(config.maxCandidates, 80))
        var done = 0
        for (order in orders) {
            for (candidate in candidates) {
                val transformed = apply(order, candidate, base, candles, archive)
                val metrics = metrics(transformed)
                if (metrics.trades >= config.minTrades) {
                    out.add(
                        StrategyAdvisorResult(
                            id = UUID.randomUUID().toString(), symbol = symbol,
                            stageOrder = order, beMode = candidate.beMode,
                            beTriggerR = candidate.beTrigger, beProfitR = candidate.beProfit,
                            slCushionR = candidate.sl, tpTrimR = candidate.tp,
                            excludedDays = candidate.days, excludedHours = candidate.hours,
                            trades = metrics.trades, netPnl = metrics.net,
                            winRate = metrics.wr, profitFactor = metrics.pf,
                            maxDrawdown = metrics.dd, maxLossStreak = metrics.lossStreak,
                            curveSmoothness = metrics.smoothness,
                            score = score(metrics, config)
                        )
                    )
                }
                done++
                if ((done and 15) == 0) onProgress(done.toFloat() / total.toFloat())
            }
        }
        return out.sortedByDescending { it.score }.take(config.maxCandidates)
    }

    private fun buildCandidates(c: StrategyAdvisorConfig): List<Candidate> {
        val out = ArrayList<Candidate>()
        val modes = c.beModes.ifEmpty { listOf("NONE") }
        for (m in modes) for (trigger in c.beTriggersR.ifEmpty { listOf(0.0) })
            for (profit in c.beProfitR.ifEmpty { listOf(0.0) })
                for (sl in c.slCushionsR.ifEmpty { listOf(0.0) })
                    for (tp in c.tpTrimsR.ifEmpty { listOf(0.0) })
                        for (days in c.excludedDays.ifEmpty { listOf(emptySet()) })
                            for (hours in c.excludedHours.ifEmpty { listOf(emptySet()) }) {
                                if (m == "NONE" || m == "NO_BE" || m == "PROFIT_LOCK") {
                                    out += Candidate(m, trigger, profit, sl, tp, days, hours)
                                }
                            }
        return out
    }

    private fun apply(
        order: List<AdvisorStage>, c: Candidate, base: List<AccountedPosition>,
        candles: List<Candle>, archive: PackedMinuteArchive?
    ): List<AccountedPosition> {
        var current = base
        for (stage in order) {
            current = when (stage) {
                AdvisorStage.BE -> TradeAccounting.applyBeOverride(current, candles, c.beMode, c.beTrigger, c.beProfit, archive)
                AdvisorStage.SL_TP -> TradeAccounting.applyPrecisionTuning(current, candles, c.sl, c.tp, archive)
                AdvisorStage.TIME_FILTER -> TradeAccounting.filterByPerfTuning(current, c.days, c.hours)
            }
        }
        return current
    }

    private data class Metrics(val trades: Int, val net: Double, val wr: Double, val pf: Double, val dd: Double, val lossStreak: Int, val smoothness: Double)

    private fun metrics(positions: List<AccountedPosition>): Metrics {
        val sorted = positions.sortedBy { it.exitMs }
        var net = 0.0; var peak = 0.0; var dd = 0.0; var wins = 0; var losses = 0
        var winGross = 0.0; var lossGross = 0.0; var streak = 0; var maxStreak = 0
        val changes = ArrayList<Double>(sorted.size)
        for (p in sorted) {
            val before = net; net += p.reportedPnl; changes += net - before
            if (net > peak) peak = net
            dd = maxOf(dd, peak - net)
            if (p.isCountedInWinRate) {
                if (p.isWin) { wins++; streak = 0; winGross += p.reportedPnl }
                else { losses++; streak++; maxStreak = maxOf(maxStreak, streak); lossGross += abs(p.reportedPnl) }
            }
        }
        val decisive = wins + losses
        val mean = if (changes.isEmpty()) 0.0 else changes.average()
        val variance = if (changes.size < 2) 0.0 else changes.sumOf { (it - mean) * (it - mean) } / changes.size
        val smooth = 1.0 / (1.0 + sqrt(variance))
        return Metrics(sorted.size, net, if (decisive > 0) wins * 100.0 / decisive else 0.0,
            if (lossGross > 1e-9) winGross / lossGross else if (winGross > 0.0) 99.9 else 0.0,
            dd, maxStreak, smooth)
    }

    private fun score(m: Metrics, c: StrategyAdvisorConfig): Double =
        m.net * c.netWeight - m.dd * c.ddWeight - m.lossStreak * 100.0 * c.lossStreakWeight +
            m.wr * 10.0 * c.winRateWeight + m.smoothness * 100.0 * c.smoothnessWeight

    private fun permutations(items: List<AdvisorStage>): List<List<AdvisorStage>> {
        if (items.size <= 1) return listOf(items)
        val out = ArrayList<List<AdvisorStage>>()
        items.forEachIndexed { i, item ->
            val rest = items.toMutableList().also { it.removeAt(i) }
            permutations(rest).forEach { out += listOf(item) + it }
        }
        return out
    }
}
