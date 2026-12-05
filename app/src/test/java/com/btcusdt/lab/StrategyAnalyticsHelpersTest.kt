package com.btcusdt.lab

import com.btcusdt.lab.engine.StrategyAnalyticsHelpers
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.Mt5DealHistory
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.PositionOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategyAnalyticsHelpersTest {

    @Test
    fun summarizeExitReasons_groupsAndSumsNetPnl() {
        val pos = listOf(
            AccountedPosition("1", "B", "BUY", 1000L, 2000L, 100.0, 110.0, 1.0, 10.0, 10.0, PositionOutcome.WIN, "TP", true, true, false, 10.0, 0.0, emptyList(), 15L),
            AccountedPosition("2", "C", "SELL", 3000L, 4000L, 100.0, 100.0, 1.0, 0.0, -0.5, PositionOutcome.PURE_BE, "BE", false, false, false, 5.0, 2.0, emptyList(), 15L),
            AccountedPosition("3", "B", "BUY", 5000L, 6000L, 100.0, 90.0, 1.0, -10.0, -10.0, PositionOutcome.LOSS, "SL", true, false, true, 0.0, 10.0, emptyList(), 15L)
        )
        val rows = StrategyAnalyticsHelpers.summarizeExitReasons(pos, setOf("B", "C"))
        assertEquals(3, rows.size)
        assertEquals(10.0, rows.first { it.reason == "TP" }.netPnl, 1e-6)
        assertEquals(-10.0, rows.first { it.reason == "SL" }.netPnl, 1e-6)
        assertEquals(0.0, rows.first { it.reason == "BE" }.netPnl, 1e-6)
    }

    @Test
    fun buildLiveDealsEquityCurve_tracksCumulativeAndDrawdown() {
        val deals = listOf(
            Mt5DealHistory("3", "p3", "BTCUSD", "BUY", "OUT", 0.01, 60000.0, -5.0, 0.0, 0.0, "2026.12.02 01:00:00"),
            Mt5DealHistory("2", "p2", "BTCUSD", "SELL", "OUT", 0.01, 60100.0, 15.0, -1.0, 0.0, "2026.12.01 12:00:00"),
            Mt5DealHistory("1", "p1", "BTCUSD", "BUY", "OUT", 0.01, 59900.0, 10.0, 0.0, 0.0, "2026.12.01 08:00:00")
        )
        val curve = StrategyAnalyticsHelpers.buildLiveDealsEquityCurve(deals)
        assertEquals(3, curve.size)
        assertEquals(10.0, curve[0].reportedEquity, 1e-6)
        assertEquals(24.0, curve[1].reportedEquity, 1e-6)
        assertEquals(19.0, curve[2].reportedEquity, 1e-6)
        assertEquals(-5.0, curve[2].drawdown, 1e-6)
    }

    @Test
    fun aggregatePackedToHourly_groups60MinuteBuckets() {
        val n = 120
        val base = 1_700_000_400_000L - (1_700_000_400_000L % 3_600_000L)
        val openMs = LongArray(n) { base + it * 60_000L }
        val o = IntArray(n) { 6000000 }
        val h = IntArray(n) { if (it < 60) 6050000 else 6100000 }
        val l = IntArray(n) { 5950000 }
        val c = IntArray(n) { 6020000 }
        val arch = PackedMinuteArchive(openMs, o, h, l, c)
        val hourly = StrategyAnalyticsHelpers.aggregatePackedToHourly(arch)
        assertEquals(2, hourly.size)
        assertEquals(60500.0, hourly[0].high, 1e-6)
        assertEquals(61000.0, hourly[1].high, 1e-6)
    }

    @Test
    fun noWickConfig_atrRegimeDefaultsAndNewsFieldsPresent() {
        val cfg = NoWickSearchConfig(atrRegimeFilter = true, atrMinPct = 20, atrMaxPct = 90, newsBlackoutOn = true)
        assertTrue(cfg.atrRegimeFilter)
        assertTrue(cfg.newsBlackoutOn)
        assertEquals(20, cfg.atrMinPct)
        assertEquals(90, cfg.atrMaxPct)
    }
}
