package com.btcusdt.lab

import com.btcusdt.lab.engine.PaperOrderType
import com.btcusdt.lab.engine.ReplayPaperEngine
import com.btcusdt.lab.engine.ReplayState
import com.btcusdt.lab.model.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayPaperEngineTest {

    private fun bar(idx: Int, o: Double, h: Double, l: Double, c: Double): Candle =
        Candle(
            openTimeMs = 1_700_000_000_000L + idx * 60_000L,
            open = o,
            high = h,
            low = l,
            close = c,
            volume = 100.0,
            minutesCovered = 1,
            isPartial = false
        )

    @Test
    fun limitVsStopFillLogic() {
        val buyLimit = ReplayPaperEngine.createOrder(
            side = "BUY", type = PaperOrderType.LIMIT, price = 64_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0, timeMs = 1_700_000_000_000L
        )
        val buyStop = ReplayPaperEngine.createOrder(
            side = "BUY", type = PaperOrderType.STOP, price = 65_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0, timeMs = 1_700_000_000_000L
        )
        val st0 = ReplayState(active = true, feeRate = 0.0, pendingOrders = listOf(buyLimit, buyStop))
        // Bar stays strictly between 64,100 and 64,900 -> neither fills
        val st1 = ReplayPaperEngine.stepForward(st0, bar(1, 64_500.0, 64_900.0, 64_100.0, 64_600.0), 1)
        assertNull(st1.openPosition)
        assertEquals(2, st1.pendingOrders.size)

        // Bar dips to 63,950 -> Buy Limit fills
        val st2 = ReplayPaperEngine.stepForward(st1, bar(2, 64_600.0, 64_700.0, 63_950.0, 64_200.0), 2)
        assertNotNull(st2.openPosition)
        assertEquals(64_000.0, st2.openPosition!!.entryPrice, 0.001)
    }

    @Test
    fun riskAndLotSizingUpdatesOnPendingDrag() {
        val ord = ReplayPaperEngine.createOrder(
            side = "BUY", type = PaperOrderType.LIMIT, price = 64_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0, timeMs = 1_700_000_000_000L
        )
        assertEquals(0.02, ord.qtyBtc, 1e-6)

        val st = ReplayState(active = true, pendingOrders = listOf(ord))
        val updated = ReplayPaperEngine.updatePendingOrder(st, ord.id, newSl = 63_750.0)
        val dragged = updated.pendingOrders.first()
        assertEquals(10.0, dragged.riskUsd, 1e-6)
        assertEquals(0.04, dragged.qtyBtc, 1e-6)
    }

    @Test
    fun partialCloseBreakevenAndStepBack() {
        val ord = ReplayPaperEngine.createOrder(
            side = "BUY", type = PaperOrderType.MARKET, price = 64_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0, timeMs = 1_700_000_000_000L
        )
        val st0 = ReplayState(active = true, feeRate = 0.0, pendingOrders = listOf(ord))
        val st1 = ReplayPaperEngine.stepForward(st0, bar(1, 64_000.0, 64_600.0, 63_900.0, 64_500.0), 1)
        assertNotNull(st1.openPosition)

        val stPartial = ReplayPaperEngine.closePartial(st1, bar(1, 64_000.0, 64_600.0, 63_900.0, 64_500.0), 0.5)
        assertEquals(1, stPartial.closedTrades.size)
        assertEquals("PARTIAL", stPartial.closedTrades.first().reason)
        assertEquals(5.0, stPartial.closedTrades.first().pnlUsd, 1e-4)
        assertEquals(0.01, stPartial.openPosition!!.qtyBtc, 1e-6)

        val stBe = ReplayPaperEngine.moveSlToBreakeven(stPartial)
        assertTrue(stBe.openPosition!!.beMoved)
        assertEquals(64_000.0, stBe.openPosition!!.stopLoss, 1e-6)

        val stRestored = ReplayPaperEngine.stepBack(stBe)
        assertTrue(stRestored.closedTrades.isEmpty())
        assertEquals(0.02, stRestored.openPosition!!.qtyBtc, 1e-6)
    }

    @Test
    fun ocaAndExpiryCancelUntriggeredOrders() {
        val b = ReplayPaperEngine.createOrder(
            side = "BUY", type = PaperOrderType.LIMIT, price = 64_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0,
            timeMs = 1_700_000_000_000L, ocaGroup = "P05_DAY", expiryTimeMs = 1_700_000_300_000L, label = "B"
        )
        val c = ReplayPaperEngine.createOrder(
            side = "SELL", type = PaperOrderType.LIMIT, price = 66_000.0,
            riskUsd = 10.0, slDistancePts = 500.0, rrRatio = 2.0, barIndex = 0,
            timeMs = 1_700_000_000_000L, ocaGroup = "P05_DAY", expiryTimeMs = 1_700_000_300_000L, label = "C"
        )
        val st0 = ReplayState(active = true, pendingOrders = listOf(b, c))
        // Trigger Zone B -> Zone C cancelled by OCA
        val stFill = ReplayPaperEngine.stepForward(st0, bar(1, 64_500.0, 64_500.0, 63_900.0, 64_200.0), 1)
        assertNotNull(stFill.openPosition)
        assertTrue(stFill.pendingOrders.isEmpty())

        // Expiry bar removes untriggered orders
        val stExpire = ReplayPaperEngine.stepForward(st0, bar(10, 64_500.0, 64_600.0, 64_400.0, 64_500.0), 10)
        assertNull(stExpire.openPosition)
        assertTrue(stExpire.pendingOrders.isEmpty())
    }

    @Test
    fun blindReplay_formatsIndexAndPercentWithoutMutatingRawMath() {
        val stIndex = ReplayState(active = true, blindMode = true, blindBasePrice = 50_000.0, blindDisplayMode = "INDEX")
        assertEquals("102.00", ReplayPaperEngine.formatReplayPrice(51_000.0, stIndex) { "$it" })

        val stPct = stIndex.copy(blindDisplayMode = "PERCENT")
        assertEquals("+2.00%", ReplayPaperEngine.formatReplayPrice(51_000.0, stPct) { "$it" })

        val ist = java.time.ZoneOffset.ofHoursMinutes(5, 30)
        val t0 = 1_700_000_000_000L
        val label = ReplayPaperEngine.formatBlindTimeLabel(t0 + 86_400_000L, t0, ist)
        assertTrue(label.startsWith("Day 2 · "))
    }
}
