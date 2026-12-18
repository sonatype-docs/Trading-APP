package com.btcusdt.lab

import com.btcusdt.lab.engine.FiveEmaEngine
import com.btcusdt.lab.model.FiveEmaConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiveEmaEngineTest {

    @Test
    fun `5m short triggers when candle closes above 5 EMA without touching and hits 1_5 TP`() {
        val t0 = 1_700_000_000_000L
        val step = 5 * 60_000L
        // Bars 0..4 establish EMA around 10000; Bar 5 closes far above EMA with low=10200 (>ema) and high=10300 (risk=100)
        // Bar 6 breaks low=10200 -> Short @ 10200, SL=10300, TP=10200 - 500 = 9700
        // Bar 7 hits TP=9700
        val bars = FiveEmaEngine.BarSeries(
            openMs = LongArray(9) { t0 + it * step },
            open = doubleArrayOf(10000.0, 10000.0, 10000.0, 10000.0, 10000.0, 10210.0, 10220.0, 10100.0, 9750.0),
            high = doubleArrayOf(10010.0, 10010.0, 10010.0, 10010.0, 10010.0, 10300.0, 10250.0, 10120.0, 9760.0),
            low = doubleArrayOf(9990.0, 9990.0, 9990.0, 9990.0, 9990.0, 10200.0, 10180.0, 9680.0, 9650.0),
            close = doubleArrayOf(10000.0, 10000.0, 10000.0, 10000.0, 10000.0, 10280.0, 10190.0, 9700.0, 9720.0)
        )
        val cfg = FiveEmaConfig(
            emaLength = 5,
            shortTimeframeMinutes = 5,
            buyTimeframeMinutes = 15,
            longsEnabled = false,
            shortsEnabled = true,
            rewardRisk = 5.0,
            pendingExpiry = 3,
            dailyMaxEntries = 5,
            sizingMode = "Fixed quantity",
            orderQuantity = 0.01,
            spreadPoints = 0.0,
            useIntrabar1m = false
        )
        val legs = FiveEmaEngine.simulateOnSeries(bars, bars, cfg)
        assertEquals(1, legs.size)
        assertTrue(legs[0].size < 0)
        assertEquals(10200.0, legs[0].entryPrice, 1e-6)
        assertEquals(10300.0, legs[0].slPrice ?: 0.0, 1e-6)
        assertEquals(9700.0, legs[0].tpPrice ?: 0.0, 1e-6)
        assertEquals("TP", legs[0].exitId)
    }

    @Test
    fun `daily max entries caps trades per IST day`() {
        val t0 = 1_700_000_000_000L
        val step = 5 * 60_000L
        val n = 20
        val open = DoubleArray(n) { if (it < 5) 10000.0 else if (it % 2 == 1) 10210.0 else 10200.0 }
        val high = DoubleArray(n) { if (it < 5) 10010.0 else if (it % 2 == 1) 10300.0 else 10220.0 }
        val low = DoubleArray(n) { if (it < 5) 9990.0 else if (it % 2 == 1) 10200.0 else 9600.0 }
        val close = DoubleArray(n) { if (it < 5) 10000.0 else if (it % 2 == 1) 10280.0 else 9650.0 }
        val bars = FiveEmaEngine.BarSeries(LongArray(n) { t0 + it * step }, open, high, low, close)
        val cfg = FiveEmaConfig(
            emaLength = 5,
            longsEnabled = false,
            shortsEnabled = true,
            rewardRisk = 5.0,
            dailyMaxEntries = 2,
            sizingMode = "Fixed quantity",
            orderQuantity = 0.01,
            spreadPoints = 0.0,
            useIntrabar1m = false
        )
        val legs = FiveEmaEngine.simulateOnSeries(bars, bars, cfg)
        assertTrue(legs.size <= 2)
    }

    @Test
    fun `evaluateLiveRuleHud flags low-body candle as FAIL_BODY and computes today IST W_L_BE stats`() {
        val nowMs = 1797293000000L // 2026-12-15 00:03 UTC (~05:33 IST)
        val step = 5 * 60_000L
        val candles = List(16) { idx ->
            val t = nowMs - (15 - idx) * step
            when (idx) {
                14 -> com.btcusdt.lab.model.Candle(t, 45776.65, 45877.55, 45767.15, 45814.85, 100.0) // 34.6% body above EMA10
                15 -> com.btcusdt.lab.model.Candle(t, 45815.0, 45820.0, 45780.0, 45790.0, 50.0) // forming bar
                else -> com.btcusdt.lab.model.Candle(t, 45500.0, 45600.0, 45450.0, 45550.0, 80.0)
            }
        }
        val deals = listOf(
            com.btcusdt.lab.model.Mt5DealHistory("1", "p1", "BTCUSD", "DEAL_TYPE_SELL", "DEAL_ENTRY_IN", 0.14, 45697.95, 0.0, -2.56, 0.0, "2026.12.15 02:00:09"),
            com.btcusdt.lab.model.Mt5DealHistory("2", "p1", "BTCUSD", "DEAL_TYPE_BUY", "DEAL_ENTRY_OUT", 0.14, 45859.45, -22.61, 0.0, 0.0, "2026.12.15 02:03:53")
        )
        val snap = com.btcusdt.lab.model.Mt5Snapshot(deals = deals)
        val cfg = FiveEmaConfig(emaLength = 10, shortTimeframeMinutes = 5, buyTimeframeMinutes = 30, minAtrMult = 0.30, maxAtrMult = 3.00, minBodyPct = 0.65, dailyMaxEntries = 8, dailyMaxLosses = 4)
        val hud = FiveEmaEngine.evaluateLiveRuleHud(candles, 5, cfg, snap, nowMs = nowMs)
        assertTrue(hud.sNoTouch)
        assertEquals("FAIL_BODY", hud.sStatus)
        assertEquals(1, hud.entriesToday)
        assertEquals(0, hud.winsToday)
        assertEquals(1, hud.lossesToday)
        assertEquals(0, hud.beToday)
        assertEquals(-25.17, hud.realizedNetToday, 0.01)
        assertTrue(hud.sEmaVal > 45000.0)
        assertTrue(hud.sGapPts > 0.0)
        assertEquals(-1, hud.dayStreak)
    }

    @Test
    fun `applyPrecisionTuning does not convert real 1m SL breach into false TP win when next hour hits TP`() {
        val tEntry = 1_797_292_800_000L // 05:30 IST (00:00Z)
        val tExit = tEntry + 3 * 60_000L // 05:33 IST
        val pos = com.btcusdt.lab.model.AccountedPosition(
            id = "EMA5-TEST-S",
            zone = "A",
            side = "SELL",
            entryMs = tEntry,
            exitMs = tExit,
            entryPrice = 45705.65,
            exitPrice = 45839.05,
            originalSize = -0.75,
            reportedPnl = -100.0,
            brokerPnl = -100.0,
            outcome = com.btcusdt.lab.model.PositionOutcome.LOSS,
            rawComment = "SL",
            isCountedInWinRate = true,
            isWin = false,
            isLoss = true,
            mfe = 40.0,
            mae = -100.0,
            legs = emptyList(),
            durationMinutes = 3L,
            slPrice = 45839.05,
            tpPrice = 45138.65
        )
        // Hourly bars: 05:30 bar spikes to 45894.75 (05:36 IST) then 06:30 bar crashes to 45000.0 (below TP)
        val hourly = listOf(
            com.btcusdt.lab.model.Candle(tEntry, 45730.85, 45894.75, 45650.0, 45710.0, 100.0),
            com.btcusdt.lab.model.Candle(tEntry + 3_600_000L, 45710.0, 45720.0, 45000.0, 45050.0, 200.0)
        )
        // 1m archive includes the 05:33 overshoot (45852.65 > widenedSl 45845.72) AND 06:30 drop to TP
        val mins = listOf(tEntry, tEntry + 60_000L, tEntry + 120_000L, tExit, tEntry + 360_000L, tEntry + 3_600_000L).toLongArray()
        val hiC = intArrayOf(4573355, 4572895, 4578255, 4585265, 4589475, 4571000)
        val loC = intArrayOf(4568435, 4566305, 4571715, 4575515, 4573495, 4500000)
        val opC = intArrayOf(4573085, 4570245, 4571995, 4578255, 4573875, 4571000)
        val clC = intArrayOf(4570165, 4571995, 4578255, 4584415, 4588655, 4505000)
        val minArch = com.btcusdt.lab.model.PackedMinuteArchive(mins, opC, hiC, loC, clC)

        val resWithMin = com.btcusdt.lab.data.TradeAccounting.applyPrecisionTuning(listOf(pos), hourly, slCushionR = 0.05, tpTrimR = 0.0, minuteArchive = minArch)
        assertTrue(resWithMin[0].isLoss)
        assertEquals(com.btcusdt.lab.model.PositionOutcome.LOSS, resWithMin[0].outcome)
        assertEquals(-105.0, resWithMin[0].reportedPnl, 0.01)

        // Even coarse hourly fallback must NOT skip the 05:30 hour bar containing p.exitMs (05:33)
        val resFallback = com.btcusdt.lab.data.TradeAccounting.applyPrecisionTuning(listOf(pos), hourly, slCushionR = 0.05, tpTrimR = 0.0, minuteArchive = null)
        assertTrue(resFallback[0].isLoss)
        assertEquals(com.btcusdt.lab.model.PositionOutcome.LOSS, resFallback[0].outcome)

        // Hair-miss audit on 1m archive must also inspect the exit minute/hour and NOT flag this 0.10R+ breach as saved
        val hairWithMin = com.btcusdt.lab.data.TradeAccounting.computeHairMissStats(listOf(pos), hourly, slHairThresholdR = 0.05, minuteArchive = minArch)
        assertEquals(0, hairWithMin.stoppedByHairThenTpCount)
    }

    @Test
    fun `simulateMatrixMetricsFast matches simulateOnSeries across 1m archive and BE or profit lock`() {
        val t0 = 1_700_000_000_000L
        val count = 1440
        val openMs = LongArray(count) { t0 + it * 60_000L }
        val opC = IntArray(count)
        val hiC = IntArray(count)
        val loC = IntArray(count)
        val clC = IntArray(count)
        var px = 45000.0
        for (i in 0 until count) {
            val wave = kotlin.math.sin(i / 18.0) * 180.0 + kotlin.math.cos(i / 47.0) * 260.0
            val o = px
            val c = (45000.0 + wave)
            val h = kotlin.math.max(o, c) + 45.0
            val l = kotlin.math.min(o, c) - 45.0
            opC[i] = kotlin.math.round(o * 100.0).toInt()
            hiC[i] = kotlin.math.round(h * 100.0).toInt()
            loC[i] = kotlin.math.round(l * 100.0).toInt()
            clC[i] = kotlin.math.round(c * 100.0).toInt()
            px = c
        }
        val arch = com.btcusdt.lab.model.PackedMinuteArchive(openMs, opC, hiC, loC, clC)
        val sBars = FiveEmaEngine.buildSeries(emptyList(), arch, 5)
        val bBars = FiveEmaEngine.buildSeries(emptyList(), arch, 15)
        val cfg = FiveEmaConfig(
            emaLength = 5,
            shortTimeframeMinutes = 5,
            buyTimeframeMinutes = 15,
            rewardRisk = 3.0,
            pendingExpiry = 2,
            dailyMaxEntries = 8,
            dailyMaxLosses = 4,
            moveStopToBreakEven = true,
            breakEvenTriggerR = 1.0,
            beOverrideMode = "PROFIT_LOCK",
            beLockTriggerR = 2.0,
            beLockProfitR = 1.0,
            slCushionR = 0.05,
            useIntrabar1m = true
        )
        val fullLegs = FiveEmaEngine.simulateOnSeries(sBars, bBars, cfg, arch, null)
        val trainEnd = t0 + 800L * 60_000L
        val valEnd = t0 + 1100L * 60_000L
        val fastQuad = FiveEmaEngine.simulateMatrixMetricsFast(
            shortBars = sBars,
            buyBars = bBars,
            shortEma = sBars.ema(cfg.emaLength),
            buyEma = bBars.ema(cfg.emaLength),
            shortAtr = DoubleArray(0),
            buyAtr = DoubleArray(0),
            shortVolSma = DoubleArray(0),
            buyVolSma = DoubleArray(0),
            htfBars = null,
            htfEma = DoubleArray(0),
            cfg = cfg,
            minuteArchive = arch,
            startBound = null,
            endBound = null,
            trainEnd = trainEnd,
            valEnd = valEnd
        )
        val fullNet = fullLegs.sumOf { it.brokerPnl ?: 0.0 }
        assertEquals(fullLegs.size, fastQuad.all.trades)
        assertEquals(fullNet, fastQuad.all.pnl, 1e-6)
        val trCount = fullLegs.count { it.entryMs < trainEnd }
        val trNet = fullLegs.filter { it.entryMs < trainEnd }.sumOf { it.brokerPnl ?: 0.0 }
        assertEquals(trCount, fastQuad.train.trades)
        assertEquals(trNet, fastQuad.train.pnl, 1e-6)
    }

    @Test
    fun `slReentryCandles reenters once at original entry SL TP within window and matches fast simulator`() {
        val t0 = 1_700_000_000_000L
        val step = 5 * 60_000L
        // Bars 0..4 establish EMA around 10000
        // Bar 5: closes above EMA (low=10200, high=10300) -> Short @ 10200, SL=10300, TP=9700
        // Bar 6: breaks 10200 -> enters SHORT @ 10200 (touches EMA, no new signal)
        // Bar 7: spikes to 10310 (low 10050 touches EMA) -> SL hit! Arms re-entry @ 10200
        // Bar 8 (candle 1 after SL): drops back to 10180 -> re-enters SHORT @ 10200, SL=10300, TP=9700
        // Bar 9: hits TP=9700!
        val bars = FiveEmaEngine.BarSeries(
            openMs = LongArray(10) { t0 + it * step },
            open = doubleArrayOf(10000.0, 10000.0, 10000.0, 10000.0, 10000.0, 10210.0, 10220.0, 10250.0, 10260.0, 10100.0),
            high = doubleArrayOf(10010.0, 10010.0, 10010.0, 10010.0, 10010.0, 10300.0, 10250.0, 10310.0, 10270.0, 10110.0),
            low = doubleArrayOf(9990.0, 9990.0, 9990.0, 9990.0, 9990.0, 10200.0, 10050.0, 10050.0, 10180.0, 9680.0),
            close = doubleArrayOf(10000.0, 10000.0, 10000.0, 10000.0, 10000.0, 10280.0, 10220.0, 10280.0, 10190.0, 9700.0)
        )
        val cfg = FiveEmaConfig(
            emaLength = 5,
            shortTimeframeMinutes = 5,
            buyTimeframeMinutes = 15,
            longsEnabled = false,
            shortsEnabled = true,
            rewardRisk = 5.0,
            pendingExpiry = 3,
            dailyMaxEntries = 5,
            sizingMode = "Fixed quantity",
            orderQuantity = 0.01,
            spreadPoints = 0.0,
            useIntrabar1m = false,
            slReentryCandles = 2
        )
        val legs = FiveEmaEngine.simulateOnSeries(bars, bars, cfg)
        assertEquals(2, legs.size)
        assertEquals("SL", legs[0].exitId)
        assertEquals(10200.0, legs[1].entryPrice, 1e-6)
        assertEquals(10300.0, legs[1].slPrice ?: 0.0, 1e-6)
        assertEquals(9700.0, legs[1].tpPrice ?: 0.0, 1e-6)
        assertEquals("TP", legs[1].exitId)

        val fast = FiveEmaEngine.simulateMatrixMetricsFast(
            shortBars = bars,
            buyBars = bars,
            shortEma = bars.ema(cfg.emaLength),
            buyEma = bars.ema(cfg.emaLength),
            shortAtr = DoubleArray(0),
            buyAtr = DoubleArray(0),
            shortVolSma = DoubleArray(0),
            buyVolSma = DoubleArray(0),
            htfBars = null,
            htfEma = DoubleArray(0),
            cfg = cfg,
            minuteArchive = null,
            startBound = null,
            endBound = null,
            trainEnd = t0 + 4 * step,
            valEnd = t0 + 7 * step
        )
        assertEquals(legs.size, fast.all.trades)
        assertEquals(legs.sumOf { it.brokerPnl ?: 0.0 }, fast.all.pnl, 1e-6)
    }

    @Test
    fun `clean matrix config disables all 6 pre-trade filters and sweeps core plus HTF and SL re-entry`() {
        val mCfg = com.btcusdt.lab.model.FiveEmaMatrixConfig(
            emaLengthsRange = "5",
            tfPairsRange = "5/15",
            rrRange = "3.0,5.0",
            pendingExpiryRange = "1,2",
            dailyMaxEntriesRange = "5",
            dailyMaxLossesRange = "0,2",
            slReentryCandlesRange = "0,1",
            htfTrendRange = "false,true",
            htfTimeframesRange = "60",
            htfEmaLengthsRange = "100",
            sessionFiltersRange = "ALL",
            moveBeRange = "false",
            budget = 100
        )
        val cand = com.btcusdt.lab.model.FiveEmaCandidateResult(
            rank = 1,
            name = "test",
            emaLength = 5,
            shortTimeframeMinutes = 5,
            buyTimeframeMinutes = 15,
            rewardRisk = 5.0,
            pendingExpiry = 2,
            directionMode = "BOTH",
            moveStopToBreakEven = false,
            breakEvenTriggerR = 1.0,
            enableTrailingStop = false,
            trailStartR = 1.0,
            trailingDistance = 1.0,
            sessionFilter = "ALL",
            dailyMaxEntries = 5,
            useHtfTrend = true,
            htfTimeframeMinutes = 60,
            htfEmaLength = 100,
            dailyMaxLosses = 2,
            slReentryCandles = 1,
            all = com.btcusdt.lab.model.PeriodMetricSnapshot(20, 1000.0, 8, 12, 0, 3, 2, 100.0, 2.0, 40.0),
            train = com.btcusdt.lab.model.PeriodMetricSnapshot(10, 500.0, 4, 6, 0, 2, 2, 50.0, 2.0, 40.0),
            validation = com.btcusdt.lab.model.PeriodMetricSnapshot(5, 250.0, 2, 3, 0, 2, 1, 30.0, 2.0, 40.0),
            holdout = com.btcusdt.lab.model.PeriodMetricSnapshot(5, 250.0, 2, 3, 0, 2, 1, 30.0, 2.0, 40.0)
        )
        val applied = cand.toConfig(FiveEmaConfig(minAtrMult = 0.5, maxAtrMult = 2.0, minBodyPct = 0.5, minEmaGapAtr = 0.1, minVolMult = 1.2, maxSpreadPctOfRisk = 0.3))
        assertEquals(0.0, applied.minAtrMult, 1e-9)
        assertEquals(0.0, applied.maxAtrMult, 1e-9)
        assertEquals(0.0, applied.minBodyPct, 1e-9)
        assertEquals(0.0, applied.minEmaGapAtr, 1e-9)
        assertEquals(0.0, applied.minVolMult, 1e-9)
        assertEquals(0.0, applied.maxSpreadPctOfRisk, 1e-9)
        assertEquals(true, applied.useHtfTrend)
        assertEquals(1, applied.slReentryCandles)
        assertEquals(2, applied.dailyMaxLosses)
        assertEquals("0,1,2", com.btcusdt.lab.model.FiveEmaMatrixConfig().slReentryCandlesRange)
        assertEquals(true, com.btcusdt.lab.model.FiveEmaMatrixConfig().useIntrabar1m)
        assertEquals(32L, FiveEmaEngine.countMatrixCombinations(mCfg))
        assertEquals("0,1", mCfg.slReentryCandlesRange)
    }
}
