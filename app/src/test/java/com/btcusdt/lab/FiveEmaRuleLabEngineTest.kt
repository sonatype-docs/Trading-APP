package com.btcusdt.lab

import com.btcusdt.lab.engine.FiveEmaRuleLabEngine
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.RawTradeLeg
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class FiveEmaRuleLabEngineTest {

    private fun istMs(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()

    private fun leg(id: String, entryMs: Long, pnl: Double): RawTradeLeg = RawTradeLeg(
        id = id,
        entryMs = entryMs,
        entryPrice = 45000.0,
        size = 0.01,
        exitMs = entryMs + 300_000L,
        exitPrice = if (pnl > 0) 45500.0 else 44900.0,
        exitId = if (pnl > 0) "TP" else "SL",
        exitComment = if (pnl > 0) "TP" else "SL",
        brokerPnl = pnl
    )

    @Test
    fun `analyzeTrades computes streaks, caps, loss stops, post-first-win, and IST sessions accurately`() {
        val legs = listOf(
            // Day 1: 1st trade +75 (5R win), then 2 losses (-15, -15) => giveback!
            leg("d1-1", istMs(2026, 12, 14, 13, 0), 75.0),
            leg("d1-2", istMs(2026, 12, 14, 14, 0), -15.0),
            leg("d1-3", istMs(2026, 12, 14, 15, 0), -15.0),
            // Day 2: 6 consecutive losses (-15 each)
            leg("d2-1", istMs(2026, 12, 15, 18, 0), -15.0),
            leg("d2-2", istMs(2026, 12, 15, 19, 0), -15.0),
            leg("d2-3", istMs(2026, 12, 15, 20, 0), -15.0),
            leg("d2-4", istMs(2026, 12, 15, 21, 0), -15.0),
            leg("d2-5", istMs(2026, 12, 15, 22, 0), -15.0),
            leg("d2-6", istMs(2026, 12, 15, 23, 0), -15.0)
        )
        val detail = FiveEmaRuleLabEngine.analyzeTrades(5, 30, 5.0, 15.0, 20.0, legs)

        assertEquals(9, detail.row.trades)
        assertEquals(1, detail.row.wins)
        assertEquals(8, detail.row.losses)
        assertEquals(-45.0, detail.row.netPnl, 1e-6)
        assertEquals(8, detail.row.maxLossStreak)
        assertEquals(1, detail.row.streaks6Plus)
        assertEquals(1, detail.row.streaks8Plus)

        // Daily cap 1 takes only d1-1 (+75) and d2-1 (-15) => +60
        val cap1 = detail.dailyCapStats.first { it.cap == 1 }
        assertEquals(2, cap1.trades)
        assertEquals(60.0, cap1.netPnl, 1e-6)

        // Stop after 2 consecutive losses/day takes d1 (all 3, since d1 starts W,L,L) and d2 (only 2) => 5 trades
        val ls2 = detail.lossStopStats.first { it.stopAfterLosses == 2 }
        assertEquals(5, ls2.trades)
        assertEquals(15.0, ls2.netPnl, 1e-6)

        // First-win analysis: Day 1 won +75, then lost -30 on 2 extra trades
        assertEquals(1, detail.firstWinStat.firstWinDays)
        assertEquals(1, detail.firstWinStat.daysWithExtraTrades)
        assertEquals(75.0, detail.firstWinStat.stopAfterWinPnl, 1e-6)
        assertEquals(45.0, detail.firstWinStat.continueAfterWinPnl, 1e-6)
        assertEquals(-30.0, detail.firstWinStat.extraTradesPnl, 1e-6)
        assertEquals(100.0, detail.firstWinStat.givebackPct, 1e-6)

        // IST session check: London (12-17 IST) has Day 1's 3 trades (+45)
        val ldn = detail.sessionStats.first { it.name == "London" }
        assertEquals(3, ldn.trades)
        assertEquals(45.0, ldn.netPnl, 1e-6)

        // Context JSON & chatbot fallback
        val report = FiveEmaRuleLabEngine.RuleLabReport(
            symbol = MarketSymbol.BTCUSDT,
            spreadPoints = 20.0,
            riskUsd = 15.0,
            pendingExpiry = 1,
            dateRangeLabel = "2026-12-14 → 2026-12-15",
            totalTradingDays = 2,
            emaLength = 5,
            generatedAtMs = System.currentTimeMillis(),
            matrixRows = listOf(detail.row),
            bestRowKey = detail.row.key,
            detailsByKey = mapOf(detail.row.key to detail)
        )
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "which hours should i trade?").contains("London"))
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "after 5r win should i stop?").contains("First-win days: 1"))
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "why 6 losses back to back?").contains("Breakeven WR"))
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "never break rules").contains("Hard Rules"))
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "best days of the week").contains("Mon"))

        // Final Verdict across multi-asset & expiry reports
        val rep2 = report.copy(symbol = MarketSymbol.XAUUSD, spreadPoints = 0.25, pendingExpiry = 3)
        val verdict = FiveEmaRuleLabEngine.buildFinalVerdict(listOf(report, rep2), 15.0)
        assertEquals(2, verdict.totalRunsCompleted)
        assertEquals(18L, verdict.totalTradesAcrossAllRuns)
        assertTrue(verdict.summaryBullets.size >= 8)
        assertTrue(verdict.dayStartEndSlots.contains("IST"))
        assertTrue(FiveEmaRuleLabEngine.answerQuestion(report, detail.row.key, "final verdict which ticker", verdict).contains("FINAL VERDICT"))
    }

    @Test
    fun `funded safe and high wr goals reject 1_8 RR 35-loss-streak trap in favor of consistent sub-1R winner`() {
        val sampleLegs = listOf(leg("x1", istMs(2026, 12, 14, 13, 0), 15.0))
        val d = FiveEmaRuleLabEngine.analyzeTrades(5, 30, 0.75, 15.0, 20.0, sampleLegs)
        val trapRow = d.row.copy(
            key = "5/30@8.0", rr = 8.0, trades = 500, wins = 62, losses = 438,
            netPnl = 1200.0, winRate = 12.4, pf = 1.18, maxDd = 560.0,
            maxLossStreak = 35, trainPf = 1.2, valPf = 1.15, holdoutPf = 1.12
        )
        val safeRow = d.row.copy(
            key = "15/60@0.75", shortTf = 15, buyTf = 60, rr = 0.75, trades = 450, wins = 279, losses = 171,
            netPnl = 620.0, winRate = 62.0, pf = 1.22, maxDd = 105.0,
            maxLossStreak = 6, trainPf = 1.21, valPf = 1.24, holdoutPf = 1.19
        )
        val rep = FiveEmaRuleLabEngine.RuleLabReport(
            symbol = MarketSymbol.BTCUSDT, spreadPoints = 20.0, riskUsd = 15.0, pendingExpiry = 2,
            dateRangeLabel = "5Y", totalTradingDays = 1000, emaLength = 5, generatedAtMs = 0L,
            matrixRows = listOf(trapRow, safeRow), bestRowKey = safeRow.key,
            detailsByKey = mapOf(trapRow.key to d.copy(row = trapRow), safeRow.key to d.copy(row = safeRow))
        )
        val safeVerdict = FiveEmaRuleLabEngine.buildFinalVerdict(listOf(rep), 15.0, FiveEmaRuleLabEngine.VerdictGoal.FUNDED_SAFE)
        assertEquals(0.75, safeVerdict.winner.rr, 1e-6)
        assertEquals(6, safeVerdict.winner.maxLossStreak)
        assertTrue(safeVerdict.fundedSafe)
        assertTrue(safeVerdict.fundedCheckLabel.startsWith("SAFE"))

        val wrVerdict = FiveEmaRuleLabEngine.buildFinalVerdict(listOf(rep), 15.0, FiveEmaRuleLabEngine.VerdictGoal.HIGH_WR)
        assertEquals(62.0, wrVerdict.winner.winRate, 1e-6)

        val streakVerdict = FiveEmaRuleLabEngine.buildFinalVerdict(listOf(rep), 15.0, FiveEmaRuleLabEngine.VerdictGoal.LOW_STREAK)
        assertEquals(6, streakVerdict.winner.maxLossStreak)

        val pnlVerdict = FiveEmaRuleLabEngine.buildFinalVerdict(listOf(rep), 15.0, FiveEmaRuleLabEngine.VerdictGoal.MAX_PNL)
        assertEquals(8.0, pnlVerdict.winner.rr, 1e-6)
    }
}
