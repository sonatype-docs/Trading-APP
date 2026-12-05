package com.btcusdt.lab

import com.btcusdt.lab.engine.EconomicCalendar
import com.btcusdt.lab.engine.HourBucketsEngine
import com.btcusdt.lab.engine.IndicatorEngine
import com.btcusdt.lab.engine.IndicatorSettings
import com.btcusdt.lab.engine.NoWickMatrixEngine
import com.btcusdt.lab.engine.PaperOrderType
import com.btcusdt.lab.engine.PineInputParser
import com.btcusdt.lab.engine.ReplayPaperEngine
import com.btcusdt.lab.engine.ReplayState
import com.btcusdt.lab.engine.StrategySimulator
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.BoxKind
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.FourZoneConfig
import com.btcusdt.lab.model.JournalEdgeComponents
import com.btcusdt.lab.model.JournalEdgeScore
import com.btcusdt.lab.model.NoWickPeriodMetrics
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.model.PositionOutcome
import com.btcusdt.lab.model.TimezoneMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LabEnginesTest {

    private fun sampleCandles(count: Int = 250, startPrice: Double = 60_000.0): List<Candle> {
        val list = ArrayList<Candle>(count)
        var p = startPrice
        val t0 = 1_704_067_200_000L // 2024-01-01 00:00 UTC
        for (i in 0 until count) {
            val drift = if (i % 7 < 4) 120.0 else -90.0
            val o = p
            val c = (p + drift).coerceAtLeast(1000.0)
            val h = maxOf(o, c) + 85.0
            val l = minOf(o, c) - 80.0
            list.add(Candle(t0 + i * 3_600_000L, o, h, l, c, 100.0 + (i % 15) * 10.0))
            p = c
        }
        return list
    }

    private fun samplePos(
        id: String,
        zone: String,
        side: String,
        entryMs: Long,
        exitMs: Long,
        entryPrice: Double,
        exitPrice: Double,
        pnl: Double,
        outcome: PositionOutcome
    ) = AccountedPosition(
        id = id,
        zone = zone,
        side = side,
        entryMs = entryMs,
        exitMs = exitMs,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        originalSize = 0.1,
        reportedPnl = pnl,
        brokerPnl = pnl - 2.0,
        outcome = outcome,
        rawComment = "",
        isCountedInWinRate = outcome == PositionOutcome.WIN || outcome == PositionOutcome.LOSS,
        isWin = outcome == PositionOutcome.WIN || outcome == PositionOutcome.PARTIAL_BE_WIN,
        isLoss = outcome == PositionOutcome.LOSS,
        mfe = maxOf(0.0, pnl + 15.0),
        mae = maxOf(0.0, -pnl + 15.0),
        legs = emptyList(),
        durationMinutes = (exitMs - entryMs) / 60_000L
    )

    @Test
    fun pineInputParser_parsesMultilineAndArrays() {
        val code = """
            //@version=6
            strategy("Four-Zone Test", overlay=true)
            riskUsd = input.float(100.0, "Risk (USDT)", minval=1.0, group="Risk")
            useBe = input.bool(true, "Enable BE")
            entryFibs = array.from(0.3, -2.2, 2.1, 2.8)
            stopFibs = array.from(0.0, -2.5, 2.6, 3.4)
        """.trimIndent()
        val parsed = PineInputParser.parsePineInputs(code)
        assertTrue(parsed.any { it.variable == "riskUsd" && it.value == "100.0" })
        assertTrue(parsed.any { it.variable == "useBe" && it.value == "true" })
        val mutated = PineInputParser.applyPineInputs(code, mapOf("riskUsd" to "250.0", "useBe" to "false"))
        assertTrue(mutated.contains("input.float(250.0"))
        assertTrue(mutated.contains("input.bool(false"))
    }

    @Test
    fun indicatorEngine_computesAllOverlaysAndOscillators() {
        val candles = sampleCandles(160)
        val settings = IndicatorSettings(
            showVwap = true,
            showBollinger = true,
            showSupertrend = true,
            showAtrBands = true,
            showRsi = true,
            showMacd = true,
            showStochastic = true
        )
        val out = IndicatorEngine.computeAll(candles, settings)
        assertEquals(candles.size, out.vwap.size)
        assertEquals(candles.size, out.bbUpper.size)
        assertEquals(candles.size, out.bbLower.size)
        assertEquals(candles.size, out.supertrend.size)
        assertEquals(candles.size, out.rsi14.size)
        assertEquals(candles.size, out.macdLine.size)
        assertEquals(candles.size, out.stochK.size)
        val lastIdx = candles.lastIndex
        assertTrue(out.bbUpper[lastIdx] > out.bbMid[lastIdx])
        assertTrue(out.bbMid[lastIdx] > out.bbLower[lastIdx])
        assertTrue(out.rsi14[lastIdx] in 0.0..100.0)
        assertTrue(out.stochK[lastIdx] in 0.0..100.0)
    }

    @Test
    fun economicCalendar_detectsEventsAndComparesTrades() {
        val fomc = EconomicCalendar.eventsInRange(1_704_067_200_000L, 1_735_689_600_000L)
        assertTrue(fomc.isNotEmpty())
        val newsTs = fomc.first().timestampMs
        val cleanTs = 1_704_628_800_000L // 2024-01-07 12:00 UTC (Sunday, guaranteed non-event day)
        val pos = listOf(
            samplePos("p1", "B", "BUY", newsTs, newsTs + 3_600_000L, 60_000.0, 61_000.0, 200.0, PositionOutcome.WIN),
            samplePos("p2", "C", "SELL", cleanTs, cleanTs + 3_600_000L, 61_000.0, 61_500.0, -100.0, PositionOutcome.LOSS)
        )
        val cmp = EconomicCalendar.compareNewsVsClean(pos)
        assertEquals(1, cmp.newsTrades)
        assertEquals(1, cmp.cleanTrades)
        assertEquals(200.0, cmp.newsNet, 0.01)
        assertEquals(-100.0, cmp.cleanNet, 0.01)
    }

    @Test
    fun replayPaperEngine_opensTriggersTpAndTracksEquity() {
        val t0 = 1_704_067_200_000L
        val entryOrder = ReplayPaperEngine.createOrder(
            side = "BUY",
            type = PaperOrderType.MARKET,
            price = 60_000.0,
            riskUsd = 100.0,
            slDistancePts = 500.0,
            rrRatio = 2.0,
            barIndex = 0,
            timeMs = t0
        )
        assertEquals(PaperOrderType.MARKET, entryOrder.type)
        assertEquals(59_500.0, entryOrder.stopLoss, 0.01)
        assertEquals(61_000.0, entryOrder.takeProfit, 0.01)

        val limitOrd = ReplayPaperEngine.createOrder("BUY", PaperOrderType.LIMIT, 59_500.0, 100.0, 400.0, 2.0, 0, t0)
        var rs = ReplayState(
            active = true,
            cursorIndex = 0,
            pendingOrders = listOf(limitOrd)
        )
        rs = ReplayPaperEngine.stepForward(rs, Candle(t0 + 60_000L, 59_900.0, 60_000.0, 59_400.0, 59_800.0, 10.0), 1)
        assertNotNull(rs.openPosition)
        val tp = rs.openPosition!!.takeProfit
        rs = ReplayPaperEngine.stepForward(rs, Candle(t0 + 120_000L, 59_800.0, tp + 50.0, 59_750.0, tp + 10.0, 12.0), 2)
        assertNull(rs.openPosition)
        assertEquals(1, rs.closedTrades.size)
        assertEquals("TP", rs.closedTrades.first().reason)
        assertTrue(rs.realizedPnl > 150.0)
    }

    @Test
    fun hourBucketsEngine_aggregatesHoursAndResamples() {
        val base = 1_704_067_200_000L // 2024-01-01 00:00 UTC
        val pos = listOf(
            samplePos("t1", "A", "BUY", base, base + 60_000L, 60_000.0, 61_000.0, 200.0, PositionOutcome.WIN),
            samplePos("t2", "B", "BUY", base + 3_600_000L, base + 3_720_000L, 60_000.0, 59_500.0, -100.0, PositionOutcome.LOSS)
        )
        val rows = HourBucketsEngine.hourMatrix(pos, size = 1, tz = TimezoneMode.UTC)
        assertEquals(24, rows.size)
        assertEquals(1, rows[0].trades)
        assertEquals(200.0, rows[0].netPnl, 0.01)
        assertEquals(1, rows[1].trades)
        assertEquals(-100.0, rows[1].netPnl, 0.01)
    }

    @Test
    fun noWickMatrixEngine_generatesCandidatesAndSweepsCleanly() {
        val candles = sampleCandles(1200)
        val cfg = NoWickSearchConfig(budget = 12, holdoutCount = 3, seed = 42)
        val cands = NoWickMatrixEngine.generateCandidates(cfg)
        assertTrue(cands.isNotEmpty())
        val out = runBlocking {
            NoWickMatrixEngine.runStagedSweep(candles, cfg) { _, _ -> }
        }
        assertTrue(out.candidates.isNotEmpty())
        assertFalse(out.stability.isEmpty())
    }

    @Test
    fun noWickMatrixEngine_preservesFullMultiYearHistoryAndAppendsTail() {
        // Construct 44,000 hourly bars (~5 years) plus 300 intraday 5m appended tail bars
        val startMs = 1_637_193_600_000L // 2021-11-18 00:00 UTC
        val hourly5Y = (0 until 44_000).map { i ->
            val t = startMs + i * 3_600_000L
            val wave = kotlin.math.sin(i / 24.0) * 600.0
            val o = 50_000.0 + wave
            val c = o + if (i % 2 == 0) 140.0 else -130.0
            val low = if (i % 2 == 0) o else minOf(o, c) - 80.0
            val high = if (i % 2 != 0) o else maxOf(o, c) + 80.0
            Candle(t, o, high, low, c, 250.0, minutesCovered = 60, isPartial = false)
        }
        val tailStartMs = hourly5Y.last().openTimeMs + 3_600_000L
        val appended5m = (0 until 300).map { j ->
            val t = tailStartMs + j * 300_000L
            Candle(t, 51_000.0, 51_120.0, 50_920.0, 51_050.0, 20.0, minutesCovered = 5, isPartial = false)
        }
        val cfg = NoWickSearchConfig(budget = 8, holdoutCount = 2, seed = 7)
        val out = runBlocking {
            NoWickMatrixEngine.runStagedSweep(hourly5Y, cfg, intradaySeed = appended5m) { _, _ -> }
        }
        val top = out.candidates.first()
        val preset = top.preset!!
        // Must have trades spanning multiple years (e.g. > 24 months, NOT ~17 days!)
        assertTrue("Expected multi-year full months >= 24, got ${top.full?.completeMonths}", (top.full?.completeMonths ?: 0) >= 24)
        assertTrue("Last sample trade should reflect tail appended after 2021", (top.sampleTrades.lastOrNull()?.exitMs ?: 0L) > startMs + 365L * 86_400_000L)
        // evaluatePresetFullLegs must match the swept full trade count identically
        val mergedForEval = hourly5Y + appended5m.chunked(12).map { chunk ->
            Candle(chunk.first().openTimeMs, chunk.first().open, chunk.maxOf { it.high }, chunk.minOf { it.low }, chunk.last().close, chunk.sumOf { it.volume }, minutesCovered = 60)
        }
        val evalLegs = NoWickMatrixEngine.evaluatePresetFullLegs(mergedForEval, preset, cfg)
        assertEquals(top.trades, evalLegs.size)
    }

    @Test
    fun strategySimulator_suppressesZonesBefore1230IstGapCompletion() {
        // Wednesday 2026-11-25: 10:30 IST = 05:00 UTC (1795626000000 ms)
        // Before 12:30 IST (only 10:30 IST bar present), NO zones or plans should form
        val ist = java.time.ZoneOffset.ofHoursMinutes(5, 30)
        val wed = java.time.LocalDate.of(2026, 11, 25)
        val gapStart = wed.atTime(10, 30).atZone(ist).toInstant().toEpochMilli()
        val formation1230 = wed.atTime(12, 30).atZone(ist).toInstant().toEpochMilli()
        val pre1230Bars = listOf(
            Candle(gapStart, 59_000.0, 59_300.0, 58_950.0, 59_100.0, 100.0),
            Candle(gapStart + 1_800_000L, 59_100.0, 59_200.0, 59_050.0, 59_150.0, 80.0)
        )
        val (preBoxes, prePlans) = StrategySimulator.buildCurrentDaySessionArt(pre1230Bars, FourZoneConfig())
        assertTrue(prePlans.isEmpty())
        assertTrue(preBoxes.none { it.kind == BoxKind.ZONE_BUY || it.kind == BoxKind.ZONE_SELL })
        assertTrue(preBoxes.any { it.kind == BoxKind.GAP && it.label.contains("Forming") })

        // Once 12:30 IST arrives on weekday, completed Gap + Zone A-D plans appear and London spans full 12:30-21:30 IST
        val londonMidMs = wed.atTime(17, 15).atZone(ist).toInstant().toEpochMilli()
        val londonEndExpected = formation1230 + 9 * 3_600_000L
        val post1230Bars = pre1230Bars +
            Candle(formation1230, 59_150.0, 59_250.0, 59_100.0, 59_220.0, 90.0) +
            Candle(londonMidMs, 59_220.0, 59_400.0, 58_700.0, 58_850.0, 110.0)
        val (postBoxes, postPlans) = StrategySimulator.buildCurrentDaySessionArt(post1230Bars, FourZoneConfig())
        assertEquals(4, postPlans.size)
        assertTrue(postBoxes.any { it.kind == BoxKind.GAP && it.label == "Gap" })
        assertTrue(postBoxes.count { it.kind == BoxKind.ZONE_BUY || it.kind == BoxKind.ZONE_SELL } == 4)
        val londonBox = postBoxes.first { it.kind == BoxKind.LONDON }
        assertEquals(formation1230, londonBox.leftMs)
        assertEquals(londonEndExpected, londonBox.rightMs)

        // Verify live overlay merge overwrites Gap (Forming) -> Gap without duplicating boxes
        val (mergedBoxes, _, _) = runBlocking {
            StrategySimulator.buildLiveSessionOverlays(post1230Bars, preBoxes, prePlans, emptyList(), FourZoneConfig())
        }
        assertEquals(1, mergedBoxes.count { it.kind == BoxKind.GAP })
        assertEquals(1, mergedBoxes.count { it.kind == BoxKind.LONDON })
    }

    @Test
    fun noWickMatrix_parsePresetParamsFromPine_roundTripsSingleAndCombined() {
        val cfg = NoWickSearchConfig(riskUsdt = 150.0)
        val p1 = NoWickPresetParams(
            id = "NW901",
            step = 15,
            mode = "Tap level",
            filter = "both",
            cap = 2,
            rr = 2.5,
            stopAtr = 1.5,
            atrLen = 14,
            beR = 1.5,
            directionEma = 200,
            fastEma = 9,
            slowEma = 21,
            priceSide = true,
            startHour = 13,
            endHour = 21,
            days = "1234567",
            levels = 6,
            levelsOnly = true,
            wickTicks = 3
        )
        val p2 = p1.copy(
            id = "NW412",
            step = 30,
            mode = "Retest candle close",
            cap = 3,
            rr = 3.0,
            stopAtr = 1.25,
            atrLen = 10,
            beR = 2.0,
            directionEma = 120,
            fastEma = 12,
            slowEma = 26,
            startHour = 14,
            endHour = 22
        )

        val singleTemplate = """
            //@version=6
            strategy("No-Wick Matrix", overlay=true)
            string entryMode = input.string("Retest candle close", "Entry Mode")
            bool trendFilterOn = input.bool(false, "Trend Filter")
            bool directionFilterOn = input.bool(false, "Dir Filter")
            int directionLength = input.int(100, "Dir Len")
            int fastEmaLengthInput = input.int(5, "Fast")
            int slowEmaLengthInput = input.int(15, "Slow")
            bool requirePricePositionInput = input.bool(false, "Price Side")
            int atrLengthInput = input.int(10, "ATR Len")
            float stopLossAtrInput = input.float(1.0, "SL ATR")
            float takeProfitAtrInput = input.float(2.0, "TP ATR")
            float riskAmount = input.float(100.0, "Risk")
            bool breakEvenOn = input.bool(false, "BE On")
            float breakEvenR = input.float(1.0, "BE R")
            int dailyMaxTrades = input.int(1, "Cap")
            string tradeHours = input.session("0900-1700", "Hours")
            string tradeDays = input.string("1234567", "Days")
            bool sessionLevelsOnly = input.bool(false, "Session Only")
            int maxUntappedLevelsInput = input.int(4, "Max Levels")
            int wickToleranceTicksInput = input.int(0, "Wick Ticks")
        """.trimIndent()
        val singlePine = NoWickMatrixEngine.buildPresetPineCode(singleTemplate, p1.copy(step = 60), cfg)
        val parsedSingle = NoWickMatrixEngine.parsePresetParamsFromPine(singlePine)
        assertEquals(1, parsedSingle.size)
        assertEquals(60, parsedSingle.first().step)
        val pine1m = NoWickMatrixEngine.buildPresetPineCode(singleTemplate, p1.copy(step = 1), cfg)
        val reapplied1m = com.btcusdt.lab.engine.PineInputParser.applyPineInputs(pine1m, mapOf("riskAmount" to "200"))
        assertEquals(1, NoWickMatrixEngine.parsePresetParamsFromPine(reapplied1m).first().step)
        assertEquals(p1.mode, parsedSingle.first().mode)
        assertEquals(p1.cap, parsedSingle.first().cap)
        assertEquals(p1.rr, parsedSingle.first().rr, 1e-6)
        assertEquals(p1.stopAtr, parsedSingle.first().stopAtr, 1e-6)
        assertEquals(p1.beR, parsedSingle.first().beR, 1e-6)
        assertEquals(p1.startHour, parsedSingle.first().startHour)
        assertEquals(p1.endHour, parsedSingle.first().endHour)

        val combined = CombinedPresetResult(
            id = "NW901+NW412",
            presets = listOf("NW901", "NW412"),
            presetParams = listOf(p1, p2),
            mode = "Independent",
            metrics = NoWickPeriodMetrics(
                periodName = "Full",
                positiveMonths = 0,
                completeMonths = 0,
                positiveFraction = 0.0,
                net = 0.0,
                brokerNet = 0.0,
                brokerDrawdown = 0.0,
                winRate = 0.0,
                profitFactor = 0.0,
                losingStreak = 0,
                trades = 0,
                beCount = 0,
                maxEntriesPerDay = 0,
                averagePerActiveDay = 0.0,
                feasible = true,
                reasons = emptyList(),
                edge = JournalEdgeScore(
                    score = 0.0,
                    components = JournalEdgeComponents(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
                ),
                curve = emptyList(),
                monthlyRows = emptyList(),
                hourlyRows = emptyList()
            ),
            sampleTrades = emptyList()
        )
        val combinedPine = NoWickMatrixEngine.buildCombinedPineCode(combined, cfg)
        val parsedCombined = NoWickMatrixEngine.parsePresetParamsFromPine(combinedPine)
        assertEquals(2, parsedCombined.size)
        assertEquals(listOf(p1.step, p2.step), parsedCombined.map { it.step })
        assertEquals(listOf(p1.rr, p2.rr), parsedCombined.map { it.rr })
        assertEquals(listOf(p1.beR, p2.beR), parsedCombined.map { it.beR })
        assertEquals(150.0, NoWickMatrixEngine.parseRiskFromPine(combinedPine, 100.0), 1e-6)
    }

    @Test
    fun noWickMatrix_emittedPositionsCarryExplicitSlAndTpLevels() {
        val base = 1_700_000_000_000L
        val bars = (0 until 500).map { i ->
            val drift = i * 4.0
            val osc = kotlin.math.sin(i * 0.35) * 180.0
            val open = 60_000.0 + drift + osc
            val close = open + (if (i % 3 == 0) 65.0 else -45.0)
            Candle(
                openTimeMs = base + i * 3_600_000L,
                open = open,
                high = maxOf(open, close) + 85.0,
                low = minOf(open, close) - 85.0,
                close = close,
                volume = 100.0,
                minutesCovered = 60
            )
        }
        val cfg = NoWickSearchConfig(riskUsdt = 100.0)
        val p = NoWickPresetParams(
            id = "NW_RR_TEST",
            step = 60,
            mode = "Retest candle close",
            filter = "both",
            cap = 4,
            rr = 2.0,
            stopAtr = 1.0,
            atrLen = 10,
            beR = 1.5,
            directionEma = 20,
            fastEma = 5,
            slowEma = 12,
            priceSide = false,
            startHour = 0,
            endHour = 24,
            days = "1234567",
            levels = 6,
            levelsOnly = false,
            wickTicks = 200
        )
        val legs = NoWickMatrixEngine.evaluateCombinedFullLegs(bars, listOf(p), cfg)
        if (legs.isNotEmpty()) {
            val (positions, _) = com.btcusdt.lab.data.TradeAccounting.groupPositions(legs)
            assertTrue(positions.all { it.slPrice != null && it.tpPrice != null })
            positions.forEach { pos ->
                if (pos.side == "BUY") {
                    assertTrue(pos.slPrice!! < pos.entryPrice && pos.tpPrice!! > pos.entryPrice)
                } else {
                    assertTrue(pos.slPrice!! > pos.entryPrice && pos.tpPrice!! < pos.entryPrice)
                }
            }
        }
    }

    @Test
    fun noWickMatrix_enforcesMinTradesPerMonthCalendarMonthsAndSingleModeCombined() {
        val startMs = 1_637_193_600_000L // 2021-11-18
        val endMs = 1_794_960_000_000L   // 2026-11-18 (~59 complete calendar months)
        val cfg = NoWickSearchConfig(minTradesPerMonth = 8)

        // Only 12 trades over 5 years (~0.2 trades/month) MUST NOT be feasible even if all win!
        val sparseTrades = (0 until 12).map { m ->
            val t = startMs + m * 120L * 86_400_000L
            NoWickMatrixEngine.ClosedNoWickTrade(
                presetId = "SPARSE", entryMs = t, exitMs = t + 3_600_000L,
                entryPrice = 50_000.0, exitPrice = 51_000.0, qty = 0.2,
                direction = 1, pnl = 200.0, brokerPnl = 200.0, outcome = "TP",
                worstAdverseWhileOpen = 10.0, stopPrice = 49_500.0, targetPrice = 51_000.0
            )
        }
        val sparseMetrics = NoWickMatrixEngine.computePeriodMetrics("Full (5Y)", sparseTrades, cfg, startMs, endMs)
        assertEquals(59, sparseMetrics.completeMonths)
        assertFalse("12 trades over 59 months must fail minTradesPerMonth gate", sparseMetrics.feasible)
        assertTrue(sparseMetrics.reasons.any { it.contains("Trades/mo") })

        // Verify combineSingleMode round-trips cleanly in Combined Pine Code & enforces non-overlap in Single mode
        val p1 = NoWickPresetParams(
            id = "NW824", step = 5, mode = "Tap level", startHour = 8, endHour = 23,
            cap = 4, rr = 2.0, stopAtr = 1.0, atrLen = 14, beR = 1.5, filter = "none",
            directionEma = 200, fastEma = 9, slowEma = 21, levels = 3, wickTicks = 3,
            days = "23456", levelsOnly = false, priceSide = false
        )
        val p2 = p1.copy(id = "NW275", step = 15, rr = 2.5)
        val combo = CombinedPresetResult(
            id = "NW824+NW275 · single", presets = listOf("NW824", "NW275"),
            presetParams = listOf(p1, p2), mode = "Single",
            metrics = sparseMetrics, sampleTrades = emptyList()
        )
        val code = NoWickMatrixEngine.buildCombinedPineCode(combo, cfg)
        assertTrue(NoWickMatrixEngine.parseCombinedSingleModeFromPine(code))
        val parsed = NoWickMatrixEngine.parsePresetParamsFromPine(code)
        assertEquals(2, parsed.size)
        assertEquals("none", parsed[0].filter)
        assertEquals(3, parsed[0].wickTicks)
        assertEquals(15, parsed[1].step)
    }

    @Test
    fun noWickMatrix_packedMinuteArchiveAggregatesAndEvaluatesCleanly() {
        val base = 1_700_000_100_000L // aligned to exact 5m UTC boundary
        val count = 12_000 // 12,000 1-minute bars (2,400 exact 5m bars)
        val ts = LongArray(count)
        val o = IntArray(count)
        val h = IntArray(count)
        val l = IntArray(count)
        val c = IntArray(count)
        for (i in 0 until count) {
            ts[i] = base + i * 60_000L
            val bar5 = i / 5
            val sub = i % 5
            val basePrice = 60_000.0 + bar5 * 1.5
            // Every 6th 5m bar repeats a clean uptrend setup -> rally -> retest -> TP cycle
            val phase = bar5 % 6
            val (bo, bh, bl, bc) = when (phase) {
                0 -> { // Bullish no-wick setup candle (low == open, closes higher)
                    val p0 = basePrice
                    listOf(p0, p0 + 45.0, p0, p0 + 40.0)
                }
                1 -> { // Rally above setup level while keeping 1m fastEma > slowEma
                    val p0 = basePrice + 42.0
                    listOf(p0, p0 + 60.0, p0 + 10.0, p0 + 55.0)
                }
                2 -> { // Pullback retesting previous no-wick setup low (`basePrice - 1.5*2 = basePrice - 3`), closes back up
                    val lvlTarget = basePrice - 3.0
                    val p0 = basePrice + 35.0
                    if (sub == 2) listOf(p0, p0 + 10.0, lvlTarget - 1.0, p0 + 5.0)
                    else listOf(p0, p0 + 12.0, p0 - 4.0, p0 + 8.0)
                }
                3 -> { // Rally hitting TP cleanly
                    val p0 = basePrice + 45.0
                    listOf(p0, p0 + 260.0, p0 - 5.0, p0 + 220.0)
                }
                else -> {
                    val p0 = basePrice + 50.0
                    listOf(p0, p0 + 20.0, p0 - 15.0, p0 + 12.0)
                }
            }
            o[i] = kotlin.math.round(bo * 100.0).toInt()
            h[i] = kotlin.math.round(bh * 100.0).toInt()
            l[i] = kotlin.math.round(bl * 100.0).toInt()
            c[i] = kotlin.math.round(bc * 100.0).toInt()
        }
        val packed = com.btcusdt.lab.model.PackedMinuteArchive(ts, o, h, l, c)
        val p = NoWickPresetParams(
            id = "NW_1M_TEST", step = 5, mode = "Tap level", startHour = 0, endHour = 24,
            cap = 5, rr = 2.0, stopAtr = 1.0, atrLen = 14, beR = 1.5, filter = "minute",
            directionEma = 10, fastEma = 9, slowEma = 21, levels = 5, wickTicks = 5,
            days = "1234567", levelsOnly = false, priceSide = false
        )
        val legs = NoWickMatrixEngine.evaluatePresetFullLegs(
            hourlyCandles = emptyList(),
            preset = p,
            cfg = NoWickSearchConfig(riskUsdt = 100.0),
            minuteArchive = packed
        )
        assertTrue("Packed 1m archive must produce 5m trades", legs.isNotEmpty())
        assertTrue(legs.all { it.slPrice != null && it.tpPrice != null })
    }

    @Test
    fun noWickMatrix_tapLevelDoesNotAwardPreFillTpOnEntryBar() {
        val base = 1_700_000_100_000L // aligned to exact 5m UTC boundary
        val barsCount = 45
        val totalMin = barsCount * 5
        val ts = LongArray(totalMin)
        val o = IntArray(totalMin)
        val h = IntArray(totalMin)
        val l = IntArray(totalMin)
        val c = IntArray(totalMin)

        fun setMin(bar5: Int, sub: Int, bo: Double, bh: Double, bl: Double, bc: Double) {
            val idx = bar5 * 5 + sub
            ts[idx] = base + idx * 60_000L
            o[idx] = kotlin.math.round(bo * 100.0).toInt()
            h[idx] = kotlin.math.round(bh * 100.0).toInt()
            l[idx] = kotlin.math.round(bl * 100.0).toInt()
            c[idx] = kotlin.math.round(bc * 100.0).toInt()
        }

        // First 30 bars: gentle downtrend with normal wicks so ATR & levels settle
        for (b in 0 until 30) {
            val p0 = 58_500.0 - b * 5.0
            for (sub in 0 until 5) {
                setMin(b, sub, p0, p0 + 30.0, p0 - 30.0, p0 - 2.0)
            }
        }
        // Bar 30: Bearish no-wick setup candle at high = 58,010.00 (no upper wick), closes at 57,800
        for (sub in 0 until 5) {
            val bo = if (sub == 0) 58_010.0 else 57_850.0
            val bh = if (sub == 0) 58_010.0 else 57_860.0
            setMin(30, sub, bo, bh, 57_790.0, 57_800.0)
        }
        // Bar 31: Stays below 58,010 so limit sell is armed at 58,010.00
        for (sub in 0 until 5) {
            setMin(31, sub, 57_780.0, 57_820.0, 57_700.0, 57_740.0)
        }
        // Bar 32 (entry bar): Opens at 57,740 (already below TP ~57,780!), wicks down to 57,720 in min 0-1,
        // THEN rallies up to 58,015 in min 3 (filling limit sell at 58,010), closes at 57,960 (never goes back to TP!).
        setMin(32, 0, 57_740.0, 57_760.0, 57_720.0, 57_750.0)
        setMin(32, 1, 57_750.0, 57_810.0, 57_740.0, 57_805.0)
        setMin(32, 2, 57_805.0, 57_920.0, 57_800.0, 57_910.0)
        setMin(32, 3, 57_910.0, 58_015.0, 57_905.0, 57_990.0)
        setMin(32, 4, 57_990.0, 58_005.0, 57_950.0, 57_960.0)
        // Bar 33: Consolidates near 58,000
        for (sub in 0 until 5) {
            setMin(33, sub, 57_960.0, 58_120.0, 57_940.0, 58_050.0)
        }
        // Bar 34: Rallies through SL (way above 58,010 + ATR)
        for (sub in 0 until 5) {
            setMin(34, sub, 58_050.0, 58_500.0, 58_040.0, 58_450.0)
        }
        // Remaining bars
        for (b in 35 until barsCount) {
            for (sub in 0 until 5) {
                setMin(b, sub, 58_450.0, 58_480.0, 58_420.0, 58_450.0)
            }
        }

        val packed = com.btcusdt.lab.model.PackedMinuteArchive(ts, o, h, l, c)
        val p = NoWickPresetParams(
            id = "NW1850_TEST", step = 5, mode = "Tap level", startHour = 0, endHour = 24,
            cap = 5, rr = 1.0, stopAtr = 1.0, atrLen = 14, beR = 0.0, filter = "none",
            directionEma = 10, fastEma = 9, slowEma = 21, levels = 5, wickTicks = 5,
            days = "1234567", levelsOnly = false, priceSide = false
        )
        val legs = NoWickMatrixEngine.evaluatePresetFullLegs(
            hourlyCandles = emptyList(),
            preset = p,
            cfg = NoWickSearchConfig(riskUsdt = 100.0),
            minuteArchive = packed
        )
        val trade = legs.firstOrNull { kotlin.math.abs(it.entryPrice - 58_010.0) < 0.05 }
        assertNotNull("Expected Tap-level SHORT fill at 58,010.00", trade)
        assertEquals("Pre-fill entry-bar low must NEVER be marked as TP; trade hit SL on bar 34", "SL", trade!!.exitComment)
        assertTrue("Trade net PnL must be negative", (trade.brokerPnl ?: 0.0) < 0.0)
    }

    @Test
    fun noWickMatrix_exactHoursOnlyRestrictsAllCandidates() {
        val cfg = NoWickSearchConfig(
            allowedFrom = 12,
            allowedTo = 21,
            exactHoursOnly = true,
            budget = 40
        )
        val candidates = NoWickMatrixEngine.generateCandidates(cfg)
        assertTrue(candidates.isNotEmpty())
        assertTrue(
            "Every candidate must strictly use 12..21 IST when exactHoursOnly=true",
            candidates.all { it.startHour == 12 && it.endHour == 21 }
        )
    }

    @Test
    fun noWickMatrix_multipleTradingSlotsRestrictsAllCandidates() {
        val cfg = NoWickSearchConfig(
            tradingSlots = "9-12, 18-22",
            exactHoursOnly = true,
            budget = 60
        )
        val candidates = NoWickMatrixEngine.generateCandidates(cfg)
        assertTrue(candidates.isNotEmpty())
        val allowed = setOf(9 to 12, 18 to 22)
        assertTrue(
            "Every candidate must strictly belong to one of the configured slots",
            candidates.all { (it.startHour to it.endHour) in allowed }
        )
    }
}
