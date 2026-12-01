package com.btcusdt.lab

import com.btcusdt.lab.engine.PanicFlatCoordinator
import com.btcusdt.lab.model.Mt5PendingOrder
import com.btcusdt.lab.model.Mt5Position
import com.btcusdt.lab.model.Mt5Snapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanicFlatOrderTest {
    @Test
    fun panicFlat_pausesAutoTraderStrictlyBeforeCancellingOrClosing() = runBlocking {
        val callOrder = mutableListOf<String>()
        val snap = Mt5Snapshot(
            positions = listOf(
                Mt5Position("p1", "BTCUSD", "POSITION_TYPE_BUY", 0.02, 60000.0, 60100.0, 59500.0, 61000.0, 2.0, 0.0, 0.0, "")
            ),
            orders = listOf(
                Mt5PendingOrder("o1", "BTCUSD", "ORDER_TYPE_SELL_LIMIT", 0.01, 62000.0, 62500.0, 59000.0, "")
            )
        )
        val res = PanicFlatCoordinator.execute(
            pauseAutoTrader = {
                callOrder.add("PAUSE")
                true
            },
            fetchSnapshot = {
                callOrder.add("FETCH")
                snap
            },
            cancelOrder = { o ->
                callOrder.add("CANCEL_${o.id}")
                Result.success("OK")
            },
            closePosition = { p ->
                callOrder.add("CLOSE_${p.id}")
                Result.success("OK")
            }
        )
        assertEquals("PAUSE", callOrder.first())
        assertEquals("FETCH", callOrder[1])
        assertTrue(res.pauseOk)
        assertEquals(1, res.closedPositions)
        assertEquals(1, res.cancelledOrders)
        assertTrue(res.failedTickets.isEmpty())
    }
}
