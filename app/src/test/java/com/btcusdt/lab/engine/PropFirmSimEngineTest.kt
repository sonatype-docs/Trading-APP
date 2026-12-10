package com.btcusdt.lab.engine

import com.btcusdt.lab.model.PropFirmSimConfig
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PropFirmSimEngineTest {

    @Test
    fun deterministicSeedProducesIdenticalResults() = runBlocking {
        val baseMs = 1_700_000_000_000L
        val legs = (0 until 120).map { i ->
            val isWin = i % 3 == 0
            val entry = 2500.0
            val sl = 2490.0
            val pnl = if (isWin) 300.0 else -100.0
            RawTradeLeg(
                id = "T$i",
                entryMs = baseMs + (i / 2) * 86_400_000L + (i % 2) * 3_600_000L,
                entryPrice = entry,
                size = 10.0,
                exitMs = baseMs + (i / 2) * 86_400_000L + (i % 2) * 3_600_000L + 1_800_000L,
                exitPrice = if (isWin) 2530.0 else 2490.0,
                exitId = if (isWin) "TP" else "SL",
                exitComment = "",
                brokerPnl = pnl,
                slPrice = sl,
                tpPrice = 2530.0
            )
        }
        val cfg = PropFirmSimConfig(simulationsCount = 2000, seed = 42L, runRiskSweep = true)
        val r1 = PropFirmSimEngine.simulate("TEST", "Test Source", legs, cfg)
        val r2 = PropFirmSimEngine.simulate("TEST", "Test Source", legs, cfg)

        assertEquals(r1.passRatePct, r2.passRatePct, 1e-9)
        assertEquals(r1.expectedValueUsd, r2.expectedValueUsd, 1e-9)
        assertEquals(r1.optimalRiskPct, r2.optimalRiskPct)
        assertTrue(r1.passRatePct > 0.0)
        assertTrue(r1.riskSweep.isNotEmpty())
        assertTrue(r1.p50Path.size == 61)
    }

    @Test
    fun manualStatsAndEodTrailingPresetRunCleanly() = runBlocking {
        val apex = PropFirmSimEngine.PRESETS.first { it.id == "apex_50k_eod" }
        val cfg = PropFirmSimConfig(simulationsCount = 1000, runRiskSweep = false)
            .applyPreset(apex)
            .copy(manualWinRatePct = 45.0, manualAvgWinR = 2.0, manualAvgLossR = 1.0, manualTradesPerDay = 2.0)

        val res = PropFirmSimEngine.simulate("MANUAL_STATS", "Manual Stats", emptyList(), cfg)
        assertTrue(res.passRatePct in 0.0..100.0)
        assertEquals(100.0, res.passRatePct + res.dailyBreachPct + res.maxDdBreachPct + res.timeBreachPct, 0.2)
    }
}
