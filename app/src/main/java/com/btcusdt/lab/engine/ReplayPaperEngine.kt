package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import java.util.UUID
import kotlin.math.abs

enum class PaperOrderType { MARKET, LIMIT, STOP }

data class PaperOrder(
    val id: String = UUID.randomUUID().toString(),
    val side: String, // "BUY" or "SELL"
    val type: PaperOrderType,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val riskUsd: Double,
    val qtyBtc: Double,
    val createdBarIndex: Int,
    val createdTimeMs: Long
)

data class PaperPosition(
    val id: String,
    val side: String,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val riskUsd: Double,
    val qtyBtc: Double,
    val entryBarIndex: Int,
    val entryTimeMs: Long
) {
    fun unrealizedPnl(currentPrice: Double): Double {
        val diff = if (side == "BUY") currentPrice - entryPrice else entryPrice - currentPrice
        return diff * qtyBtc
    }

    fun currentRr(): Double {
        val riskPts = abs(entryPrice - stopLoss).coerceAtLeast(1e-6)
        val rewPts = abs(takeProfit - entryPrice)
        return rewPts / riskPts
    }
}

data class PaperClosedTrade(
    val id: String,
    val side: String,
    val entryPrice: Double,
    val exitPrice: Double,
    val qtyBtc: Double,
    val pnlUsd: Double,
    val reason: String, // "TP", "SL", "MANUAL"
    val entryTimeMs: Long,
    val exitTimeMs: Long
)

data class ReplayState(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val cursorIndex: Int = 0,
    val speedMultiplier: Int = 1,
    val pendingOrders: List<PaperOrder> = emptyList(),
    val openPosition: PaperPosition? = null,
    val closedTrades: List<PaperClosedTrade> = emptyList(),
    val defaultRiskUsd: Double = 100.0,
    val defaultRr: Double = 2.0
) {
    val realizedPnl: Double get() = closedTrades.sumOf { it.pnlUsd }
    fun totalEquity(currentPrice: Double): Double = realizedPnl + (openPosition?.unrealizedPnl(currentPrice) ?: 0.0)
}

/**
 * Pure simulation engine for Bar-by-Bar Replay Paper Trading:
 * Supports Market, Limit, and Stop orders, live SL/TP dragging, and R-multiple sizing.
 */
object ReplayPaperEngine {

    fun createOrder(
        side: String,
        type: PaperOrderType,
        price: Double,
        riskUsd: Double,
        slDistancePts: Double,
        rrRatio: Double,
        barIndex: Int,
        timeMs: Long
    ): PaperOrder {
        val safeSlPts = slDistancePts.coerceAtLeast(10.0)
        val isBuy = side == "BUY"
        val sl = if (isBuy) price - safeSlPts else price + safeSlPts
        val tp = if (isBuy) price + safeSlPts * rrRatio else price - safeSlPts * rrRatio
        val qty = riskUsd / safeSlPts
        return PaperOrder(
            side = side,
            type = type,
            entryPrice = price,
            stopLoss = sl,
            takeProfit = tp,
            riskUsd = riskUsd,
            qtyBtc = qty,
            createdBarIndex = barIndex,
            createdTimeMs = timeMs
        )
    }

    fun stepForward(state: ReplayState, nextCandle: Candle, nextIdx: Int): ReplayState {
        var openPos = state.openPosition
        val closed = state.closedTrades.toMutableList()
        val remainingOrders = mutableListOf<PaperOrder>()

        // 1. Check open position SL / TP on nextCandle
        if (openPos != null) {
            val isBuy = openPos.side == "BUY"
            val hitSl = if (isBuy) nextCandle.low <= openPos.stopLoss else nextCandle.high >= openPos.stopLoss
            val hitTp = if (isBuy) nextCandle.high >= openPos.takeProfit else nextCandle.low <= openPos.takeProfit
            if (hitSl) {
                val pnl = (if (isBuy) openPos.stopLoss - openPos.entryPrice else openPos.entryPrice - openPos.stopLoss) * openPos.qtyBtc
                closed.add(
                    PaperClosedTrade(
                        id = openPos.id, side = openPos.side, entryPrice = openPos.entryPrice,
                        exitPrice = openPos.stopLoss, qtyBtc = openPos.qtyBtc, pnlUsd = pnl,
                        reason = "SL", entryTimeMs = openPos.entryTimeMs, exitTimeMs = nextCandle.openTimeMs
                    )
                )
                openPos = null
            } else if (hitTp) {
                val pnl = (if (isBuy) openPos.takeProfit - openPos.entryPrice else openPos.entryPrice - openPos.takeProfit) * openPos.qtyBtc
                closed.add(
                    PaperClosedTrade(
                        id = openPos.id, side = openPos.side, entryPrice = openPos.entryPrice,
                        exitPrice = openPos.takeProfit, qtyBtc = openPos.qtyBtc, pnlUsd = pnl,
                        reason = "TP", entryTimeMs = openPos.entryTimeMs, exitTimeMs = nextCandle.openTimeMs
                    )
                )
                openPos = null
            }
        }

        // 2. Check pending Limit/Stop orders if flat
        for (ord in state.pendingOrders) {
            if (openPos != null) {
                remainingOrders.add(ord)
                continue
            }
            val isBuy = ord.side == "BUY"
            val triggered = when (ord.type) {
                PaperOrderType.MARKET -> true
                PaperOrderType.LIMIT -> if (isBuy) nextCandle.low <= ord.entryPrice else nextCandle.high >= ord.entryPrice
                PaperOrderType.STOP -> if (isBuy) nextCandle.high >= ord.entryPrice else nextCandle.low <= ord.entryPrice
            }
            if (triggered) {
                openPos = PaperPosition(
                    id = ord.id,
                    side = ord.side,
                    entryPrice = ord.entryPrice,
                    stopLoss = ord.stopLoss,
                    takeProfit = ord.takeProfit,
                    riskUsd = ord.riskUsd,
                    qtyBtc = ord.qtyBtc,
                    entryBarIndex = nextIdx,
                    entryTimeMs = nextCandle.openTimeMs
                )
            } else {
                remainingOrders.add(ord)
            }
        }

        return state.copy(
            cursorIndex = nextIdx,
            pendingOrders = remainingOrders,
            openPosition = openPos,
            closedTrades = closed
        )
    }
}
