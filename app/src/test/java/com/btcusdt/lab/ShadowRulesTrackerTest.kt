package com.btcusdt.lab

import com.btcusdt.lab.engine.ShadowRulesTracker
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.Mt5DealHistory
import com.btcusdt.lab.model.Mt5Position
import org.junit.Assert.assertEquals
import org.junit.Test

class ShadowRulesTrackerTest {
    @Test
    fun resolveRecord_earlyCloseVsShadowTpShowsNegativeDelta() {
        val t0 = 1_700_000_000_000L
        val pos = Mt5Position(
            id = "999",
            symbol = "BTCUSD",
            type = "POSITION_TYPE_BUY",
            volume = 0.01,
            openPrice = 60_000.0,
            currentPrice = 60_300.0,
            stopLoss = 59_500.0,
            takeProfit = 61_000.0,
            profit = 3.0,
            swap = 0.0,
            commission = 0.0,
            time = "2026.12.01 07:00:00",
            comment = "P05FO-B-20261201"
        )
        val rec = ShadowRulesTracker.capturePreEdit(pos, "EARLY_CLOSE", t0, t0 + 120_000L)
        val candles = listOf(
            Candle(t0, 60_000.0, 60_300.0, 59_900.0, 60_250.0, 10.0, 1),
            Candle(t0 + 60_000L, 60_250.0, 60_600.0, 60_200.0, 60_550.0, 10.0, 1),
            Candle(t0 + 120_000L, 60_550.0, 61_050.0, 60_500.0, 61_000.0, 10.0, 1)
        )
        val deals = listOf(
            Mt5DealHistory("d1", "999", "BTCUSD", "DEAL_TYPE_SELL", "DEAL_ENTRY_OUT", 0.01, 60_300.0, 3.0, 0.0, 0.0, "")
        )
        val resolved = ShadowRulesTracker.resolveRecord(rec, candles, deals, t0 + 180_000L)
        assertEquals("TP", resolved.shadowExitReason)
        assertEquals(10.0, resolved.shadowPnlUsd!!, 1e-6)
        assertEquals(3.0, resolved.actualPnlUsd!!, 1e-6)
        assertEquals(-7.0, resolved.deltaUsd!!, 1e-6)
    }
}
