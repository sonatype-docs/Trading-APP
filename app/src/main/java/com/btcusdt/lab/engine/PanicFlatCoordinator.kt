package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Mt5PendingOrder
import com.btcusdt.lab.model.Mt5Position
import com.btcusdt.lab.model.Mt5Snapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class PanicFlatResult(
    val pauseOk: Boolean,
    val closedPositions: Int,
    val totalPositions: Int,
    val cancelledOrders: Int,
    val totalOrders: Int,
    val failedTickets: List<String>,
    val summary: String
)

object PanicFlatCoordinator {
    /**
     * Executes emergency flatten in strict PAUSE-FIRST order:
     * 1) Pause Auto-Trader so it cannot re-arm/re-open mid-flatten
     * 2) Fetch fresh MT5 snapshot
     * 3) Cancel all pending orders in parallel
     * 4) Close all open positions in parallel
     */
    suspend fun execute(
        pauseAutoTrader: suspend () -> Boolean,
        fetchSnapshot: suspend () -> Mt5Snapshot,
        cancelOrder: suspend (Mt5PendingOrder) -> Result<String>,
        closePosition: suspend (Mt5Position) -> Result<String>
    ): PanicFlatResult {
        val paused = pauseAutoTrader()
        val snap = fetchSnapshot()
        val failed = ArrayList<String>()

        val (cancelledOk, closedOk) = coroutineScope {
            val cancelJobs = snap.orders.map { ord ->
                async {
                    val r = cancelOrder(ord)
                    if (r.isFailure) failed.add("Order #${ord.id}")
                    r.isSuccess
                }
            }
            val closeJobs = snap.positions.map { pos ->
                async {
                    val r = closePosition(pos)
                    if (r.isFailure) failed.add("Pos #${pos.id}")
                    r.isSuccess
                }
            }
            cancelJobs.awaitAll().count { it } to closeJobs.awaitAll().count { it }
        }

        val summary = buildString {
            append(if (paused) "Paused Auto-Trader" else "Auto-Trader pause failed")
            append(" · Closed $closedOk/${snap.positions.size} positions")
            append(" · Cancelled $cancelledOk/${snap.orders.size} orders")
            if (failed.isNotEmpty()) append(" · Failed: ${failed.joinToString(", ")}")
        }
        return PanicFlatResult(
            pauseOk = paused,
            closedPositions = closedOk,
            totalPositions = snap.positions.size,
            cancelledOrders = cancelledOk,
            totalOrders = snap.orders.size,
            failedTickets = failed,
            summary = summary
        )
    }
}
