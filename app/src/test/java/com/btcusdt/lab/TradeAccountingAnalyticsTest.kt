package com.btcusdt.lab

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.EdgeHealthStatus
import com.btcusdt.lab.model.PositionOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneOffset

class TradeAccountingAnalyticsTest {
    private fun pos(
        id: String,
        entryMs: Long,
        exitMs: Long,
        pnl: Double,
        mfe: Double = 0.0,
        sl: Double = 59_900.0,
        tp: Double = 60_200.0
    ): AccountedPosition {
        val isWin = pnl > 0
        return AccountedPosition(
            id = id,
            zone = "B",
            side = "BUY",
            entryMs = entryMs,
            exitMs = exitMs,
            entryPrice = 60_000.0,
            exitPrice = if (isWin) tp else sl,
            originalSize = 1.0,
            reportedPnl = pnl,
            brokerPnl = pnl,
            outcome = if (isWin) PositionOutcome.WIN else PositionOutcome.LOSS,
            rawComment = "B",
            isCountedInWinRate = true,
            isWin = isWin,
            isLoss = !isWin,
            mfe = mfe,
            mae = if (isWin) 10.0 else 100.0,
            legs = emptyList(),
            durationMinutes = 30L,
            slPrice = sl,
            tpPrice = tp
        )
    }

    @Test
    fun hairMiss_and_entryDelay_and_edgeDecay_computeAccurately() {
        val ist = ZoneOffset.ofHoursMinutes(5, 30)
        // 13:30 IST -> 1h after 12:30 IST (0-2h bucket)
        val t1330 = ZonedDateTime.of(2026, 6, 1, 13, 30, 0, 0, ist).toInstant().toEpochMilli()
        // 01:00 IST next day -> 12.5h after 12:30 IST (12-16h bucket, midnight wrap)
        val t0100 = ZonedDateTime.of(2026, 6, 2, 1, 0, 0, 0, ist).toInstant().toEpochMilli()

        val candles = listOf(
            Candle(t1330, 60_000.0, 60_050.0, 59_895.0, 59_950.0, 1.0, 60), // SL overshoot = 5 pts = 0.05R
            Candle(t1330 + 3_600_000L, 59_950.0, 60_250.0, 59_940.0, 60_200.0, 1.0, 60) // Later hits TP
        )
        // Loss with MFE = 190 USD (1.9R vs 2.0R target -> missed TP by 0.10R < 0.15R)
        val lossPos = pos("L1", t1330, t1330 + 1800_000L, -100.0, mfe = 190.0)
        val hair = TradeAccounting.computeHairMissStats(listOf(lossPos), candles, setOf("B"), slHairThresholdR = 0.10, tpHairThresholdR = 0.15)
        assertEquals(1, hair.missedTpByHairCount)
        assertEquals(1, hair.stoppedByHairThenTpCount)

        // Entry delay midnight wrap check
        val latePos = pos("W1", t0100, t0100 + 1800_000L, 200.0)
        val buckets = TradeAccounting.computeEntryDelayBuckets(listOf(lossPos, latePos), setOf("B"), anchorMinutesIst = 750)
        assertEquals(1, buckets.first { it.label == "0–2h" }.trades)
        assertEquals(1, buckets.first { it.label == "12–16h" }.trades)

        // Edge decay: 20 wins early, 20 losses in last 90D -> DECAY_WARNING
        val base = 1_700_000_000_000L
        val earlyWins = (0 until 20).map { i -> pos("W$i", base + i * 86_400_000L, base + i * 86_400_000L + 1000L, 200.0) }
        val recentStart = base + 300L * 86_400_000L
        val recentLosses = (0 until 20).map { i -> pos("RL$i", recentStart + i * 86_400_000L, recentStart + i * 86_400_000L + 1000L, -100.0) }
        val decay = TradeAccounting.computeEdgeDecayReport("P05", earlyWins + recentLosses, setOf("B"), nowMs = recentStart + 25L * 86_400_000L)
        assertEquals(EdgeHealthStatus.DECAY_WARNING, decay.status)
        assertTrue(decay.wrZScore90d <= -2.0)
    }
}
