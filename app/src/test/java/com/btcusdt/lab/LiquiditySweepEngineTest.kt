package com.btcusdt.lab

import com.btcusdt.lab.engine.LiquiditySweepEngine
import com.btcusdt.lab.model.LiquiditySweepConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquiditySweepEngineTest {

    @Test
    fun `low sweep triggers stop long and recalculates SL at RR`() {
        val t0 = 1_700_000_000_000L
        val step = 15 * 60_000L
        // Bar 0: range [100, 110]
        // Bar 1: sweeps low (95 < 100), high 105 < 110, closes inside (103 in (100,110)) -> arms Long stop @ 105, target = 110
        // Bar 2: breaks high 105 -> fills Long @ 105, SL = 105 - (110 - 105) / 5.0 = 104.0, TP = 110
        // Bar 3: hits TP 110 (low 104.5 > 104.0)
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step, t0 + 3 * step, t0 + 4 * step),
            open = doubleArrayOf(102.0, 102.0, 104.5, 106.0, 110.0),
            high = doubleArrayOf(110.0, 105.0, 106.0, 111.0, 111.0),
            low = doubleArrayOf(100.0, 95.0, 104.2, 104.5, 109.0),
            close = doubleArrayOf(104.0, 103.0, 105.5, 110.0, 110.0)
        )
        val cfg = LiquiditySweepConfig(
            strictInside = true,
            rewardRisk = 5.0,
            pendingExpiry = 1,
            useTrendFilter = false,
            orderQuantity = 0.10, // 0.10 MT5 lots = 10 Pine units
            spreadPoints = 0.0
        )
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, null, null, cfg)
        assertEquals(1, legs.size)
        val leg = legs[0]
        assertTrue(leg.isBuy)
        assertEquals(105.0, leg.entryPrice, 1e-6)
        assertEquals(104.0, leg.slPrice ?: 0.0, 1e-6)
        assertEquals(110.0, leg.tpPrice ?: 0.0, 1e-6)
        assertEquals(110.0, leg.exitPrice ?: 0.0, 1e-6)
        assertEquals(50.0, leg.brokerPnl ?: 0.0, 1e-6) // (110 - 105) * 10
    }

    @Test
    fun `pending setup expires after pendingExpiry bars`() {
        val t0 = 1_700_000_000_000L
        val step = 15 * 60_000L
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step, t0 + 3 * step, t0 + 4 * step),
            open = doubleArrayOf(102.0, 102.0, 103.0, 103.0, 103.0),
            high = doubleArrayOf(110.0, 105.0, 104.0, 104.0, 111.0),
            low = doubleArrayOf(100.0, 95.0, 101.0, 101.0, 102.0),
            close = doubleArrayOf(104.0, 103.0, 102.0, 102.0, 110.0)
        )
        val cfg = LiquiditySweepConfig(
            strictInside = true,
            rewardRisk = 5.0,
            pendingExpiry = 1,
            useTrendFilter = false
        )
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, null, null, cfg)
        assertEquals(0, legs.size)
    }

    @Test
    fun `htf trend filter blocks long when htf close below htf ema`() {
        val t0 = 1_700_000_000_000L
        val step = 15 * 60_000L
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step),
            open = doubleArrayOf(102.0, 102.0, 103.0),
            high = doubleArrayOf(110.0, 105.0, 111.0),
            low = doubleArrayOf(100.0, 95.0, 102.0),
            close = doubleArrayOf(104.0, 103.0, 110.0)
        )
        val htfClose = doubleArrayOf(90.0, 90.0, 90.0)
        val htfEma = doubleArrayOf(100.0, 100.0, 100.0)
        val cfg = LiquiditySweepConfig(useTrendFilter = true, pendingExpiry = 0)
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, htfClose, htfEma, cfg)
        assertEquals(0, legs.size)
    }

    @Test
    fun `break even moves stop to entry after 1R on subsequent bar`() {
        val t0 = 1_700_000_000_000L
        val step = 15 * 60_000L
        // Bar 0: [100, 110]
        // Bar 1: sweeps low 95, high 105, close 103 -> arms Long @ 105, target = 110
        // Bar 2: fills Long @ 105, SL = 104 (1R = 1.0)
        // Bar 3: high reaches 106.5 (+1.5R >= 1.0R) -> moves SL to 105.0 for bar 4
        // Bar 4: low drops to 104.5 -> stopped at BE 105.0 (0 PnL)
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step, t0 + 3 * step, t0 + 4 * step),
            open = doubleArrayOf(102.0, 102.0, 104.5, 105.5, 106.0),
            high = doubleArrayOf(110.0, 105.0, 105.8, 106.5, 106.2),
            low = doubleArrayOf(100.0, 95.0, 104.2, 105.2, 104.5),
            close = doubleArrayOf(104.0, 103.0, 105.5, 106.0, 104.8)
        )
        val cfg = LiquiditySweepConfig(
            strictInside = true,
            rewardRisk = 5.0,
            pendingExpiry = 1,
            useTrendFilter = false,
            orderQuantity = 0.10,
            moveStopToBreakEven = true,
            breakEvenTriggerR = 1.0,
            spreadPoints = 0.0
        )
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, null, null, cfg)
        assertEquals(1, legs.size)
        assertEquals(105.0, legs[0].exitPrice ?: 0.0, 1e-6)
        assertEquals(0.0, legs[0].brokerPnl ?: -1.0, 1e-6)
    }

    @Test
    fun `short spread shifts entry minus spread and expands SL and raises TP by spread`() {
        val t0 = 1_700_000_000_000L
        val step = 15 * 60_000L
        // Bar 0: [10000, 10200]
        // Bar 1: sweeps high 10300 (>10200), low 10100 (>10000), closes inside (10150) -> raw Short @ 10100, raw TP = 10000, raw SL = 10200
        // With spread=30: effTrigger = 10100 - 30 = 10070, effTP = 10000 + 30 = 10030, effSL = 10200 + 30 = 10230
        // Bar 2: low hits 10050 <= 10070 -> fills Short @ 10070
        // Bar 3: low hits 10025 <= 10030 -> hits shifted TP @ 10030
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step, t0 + 3 * step, t0 + 4 * step),
            open = doubleArrayOf(10100.0, 10120.0, 10090.0, 10060.0, 10040.0),
            high = doubleArrayOf(10200.0, 10300.0, 10100.0, 10080.0, 10050.0),
            low = doubleArrayOf(10000.0, 10100.0, 10050.0, 10025.0, 10010.0),
            close = doubleArrayOf(10120.0, 10150.0, 10060.0, 10030.0, 10020.0)
        )
        val cfg = LiquiditySweepConfig(
            strictInside = true,
            rewardRisk = 1.0,
            pendingExpiry = 1,
            useTrendFilter = false,
            orderQuantity = 0.01,
            spreadPoints = 30.0
        )
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, null, null, cfg)
        assertEquals(1, legs.size)
        assertEquals(10070.0, legs[0].entryPrice, 1e-6)
        assertEquals(10230.0, legs[0].slPrice ?: 0.0, 1e-6)
        assertEquals(10030.0, legs[0].tpPrice ?: 0.0, 1e-6)
        assertEquals("TP", legs[0].exitId)
        assertEquals(10030.0, legs[0].exitPrice ?: 0.0, 1e-6)
    }

    @Test
    fun `sessionFilter LDN_NY blocks Asian session setups`() {
        // 2023-11-14 01:00 UTC = 06:30 IST (outside LDN_NY 13:00..23:30 IST)
        val t0 = 1_699_923_600_000L
        val step = 15 * 60_000L
        val bars = LiquiditySweepEngine.BarSeries(
            openMs = longArrayOf(t0, t0 + step, t0 + 2 * step, t0 + 3 * step, t0 + 4 * step),
            open = doubleArrayOf(10200.0, 10200.0, 10450.0, 10600.0, 11000.0),
            high = doubleArrayOf(11000.0, 10500.0, 10600.0, 11100.0, 11100.0),
            low = doubleArrayOf(10000.0, 9500.0, 10420.0, 10450.0, 10900.0),
            close = doubleArrayOf(10400.0, 10300.0, 10550.0, 11000.0, 11000.0)
        )
        val cfg = LiquiditySweepConfig(
            strictInside = true,
            rewardRisk = 1.0,
            pendingExpiry = 1,
            useTrendFilter = false,
            orderQuantity = 0.10,
            spreadPoints = 0.0,
            sessionFilter = "LDN_NY"
        )
        val legs = LiquiditySweepEngine.simulateOnSeries(bars, null, null, cfg)
        assertEquals(0, legs.size)
    }
}
