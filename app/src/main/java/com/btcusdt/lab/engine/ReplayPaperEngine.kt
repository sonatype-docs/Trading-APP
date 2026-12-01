package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max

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
    val createdTimeMs: Long,
    val ocaGroup: String? = null,
    val expiryTimeMs: Long? = null,
    val label: String = "Manual"
)

data class PaperPosition(
    val id: String,
    val side: String,
    val entryPrice: Double,
    val stopLoss: Double,
    val initialStopLoss: Double = stopLoss,
    val takeProfit: Double,
    val riskUsd: Double,
    val qtyBtc: Double,
    val entryBarIndex: Int,
    val entryTimeMs: Long,
    val label: String = "Manual",
    val beMoved: Boolean = false,
    val mfeUsd: Double = 0.0,
    val maeUsd: Double = 0.0
) {
    fun unrealizedPnl(currentPrice: Double, feeRate: Double = 0.0002): Double {
        val diff = if (side == "BUY") currentPrice - entryPrice else entryPrice - currentPrice
        val gross = diff * qtyBtc
        val estCloseFee = currentPrice * qtyBtc * feeRate
        return gross - estCloseFee
    }

    fun unrealizedR(currentPrice: Double): Double {
        val riskPts = abs(entryPrice - initialStopLoss).coerceAtLeast(1e-6)
        val movePts = if (side == "BUY") currentPrice - entryPrice else entryPrice - currentPrice
        return movePts / riskPts
    }

    fun plannedRr(): Double {
        val riskPts = abs(entryPrice - initialStopLoss).coerceAtLeast(1e-6)
        return abs(takeProfit - entryPrice) / riskPts
    }

    fun currentRr(): Double = plannedRr()
}

data class PaperClosedTrade(
    val id: String,
    val side: String,
    val label: String = "Manual",
    val entryPrice: Double,
    val exitPrice: Double,
    val qtyBtc: Double,
    val pnlUsd: Double,
    val rMultiple: Double = 0.0,
    val reason: String, // "TP", "SL", "BE", "PARTIAL", "MANUAL"
    val entryTimeMs: Long,
    val exitTimeMs: Long,
    val mfeUsd: Double = 0.0,
    val maeUsd: Double = 0.0
)

data class ReplaySnapshot(
    val cursorIndex: Int,
    val pendingOrders: List<PaperOrder>,
    val openPosition: PaperPosition?,
    val closedTrades: List<PaperClosedTrade>
)

data class ReplayState(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val cursorIndex: Int = 0,
    val speedMultiplier: Int = 1,
    val startingBalanceUsd: Double = 10_000.0,
    val feeRate: Double = 0.0002,
    val draftOrder: PaperOrder? = null,
    val pendingOrders: List<PaperOrder> = emptyList(),
    val openPosition: PaperPosition? = null,
    val closedTrades: List<PaperClosedTrade> = emptyList(),
    val defaultRiskUsd: Double = 10.0,
    val defaultRr: Double = 2.0,
    val targetHourIst: Int = 14,
    val targetMinIst: Int = 0,
    val autoBeAtR: Double? = null,
    val historyStack: List<ReplaySnapshot> = emptyList(),
    val blindMode: Boolean = false,
    val blindBasePrice: Double = 0.0,
    val blindDisplayMode: String = "INDEX"
) {
    val realizedPnl: Double get() = closedTrades.sumOf { it.pnlUsd }
    val winCount: Int get() = closedTrades.count { it.pnlUsd > 0.0 }
    val lossCount: Int get() = closedTrades.count { it.pnlUsd < 0.0 }
    val winRatePct: Double get() = if (closedTrades.isEmpty()) 0.0 else (winCount * 100.0) / closedTrades.size
    fun unrealizedPnl(currentPrice: Double): Double = openPosition?.unrealizedPnl(currentPrice, feeRate) ?: 0.0
    fun netPnl(currentPrice: Double): Double = realizedPnl + unrealizedPnl(currentPrice)
    fun totalEquity(currentPrice: Double): Double = startingBalanceUsd + netPnl(currentPrice)
}

/**
 * Pure simulation engine for Bar-by-Bar Replay Paper Trading:
 * Supports Market, Limit, and Stop orders, live SL/TP/Entry dragging, R-multiple sizing,
 * partial closes, breakeven, OCA groups, order expiry, MFE/MAE tracking, and step-back undo.
 */
object ReplayPaperEngine {

    private const val MAX_HISTORY = 200

    fun formatReplayPrice(
        rawPrice: Double,
        replay: ReplayState,
        defaultFormatter: (Double) -> String
    ): String {
        if (!replay.blindMode || replay.blindBasePrice <= 0.0) return defaultFormatter(rawPrice)
        return when (replay.blindDisplayMode) {
            "PERCENT" -> java.lang.String.format(java.util.Locale.US, "%+.2f%%", ((rawPrice - replay.blindBasePrice) / replay.blindBasePrice) * 100.0)
            else -> java.lang.String.format(java.util.Locale.US, "%.2f", (rawPrice / replay.blindBasePrice) * 100.0)
        }
    }

    fun formatBlindTimeLabel(
        barMs: Long,
        baseMs: Long,
        tzOffset: java.time.ZoneOffset
    ): String {
        val dayNum = (((barMs - baseMs) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        val hm = java.time.Instant.ofEpochMilli(barMs).atOffset(tzOffset)
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        return "Day $dayNum · $hm"
    }

    fun createOrder(
        side: String,
        type: PaperOrderType,
        price: Double,
        riskUsd: Double,
        slDistancePts: Double,
        rrRatio: Double,
        barIndex: Int,
        timeMs: Long,
        ocaGroup: String? = null,
        expiryTimeMs: Long? = null,
        label: String = "Manual"
    ): PaperOrder {
        val minPts = (price * 0.0001).coerceAtLeast(0.01)
        val safeSlPts = slDistancePts.coerceAtLeast(minPts)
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
            createdTimeMs = timeMs,
            ocaGroup = ocaGroup,
            expiryTimeMs = expiryTimeMs,
            label = label
        )
    }

    fun createBracketOrder(
        side: String,
        type: PaperOrderType,
        entryPrice: Double,
        stopLoss: Double,
        takeProfit: Double,
        riskUsd: Double,
        barIndex: Int,
        timeMs: Long,
        ocaGroup: String? = null,
        expiryTimeMs: Long? = null,
        label: String = "Manual"
    ): PaperOrder {
        val riskPts = abs(entryPrice - stopLoss).coerceAtLeast(1e-6)
        val qty = riskUsd / riskPts
        return PaperOrder(
            side = side,
            type = type,
            entryPrice = entryPrice,
            stopLoss = stopLoss,
            takeProfit = takeProfit,
            riskUsd = riskUsd,
            qtyBtc = qty,
            createdBarIndex = barIndex,
            createdTimeMs = timeMs,
            ocaGroup = ocaGroup,
            expiryTimeMs = expiryTimeMs,
            label = label
        )
    }

    private fun pushHistory(state: ReplayState): List<ReplaySnapshot> {
        val snap = ReplaySnapshot(
            cursorIndex = state.cursorIndex,
            pendingOrders = state.pendingOrders,
            openPosition = state.openPosition,
            closedTrades = state.closedTrades
        )
        val next = state.historyStack + snap
        return if (next.size > MAX_HISTORY) next.takeLast(MAX_HISTORY) else next
    }

    private fun computeTradeNetAndR(
        pos: PaperPosition,
        exitPrice: Double,
        qty: Double,
        feeRate: Double
    ): Pair<Double, Double> {
        val isBuy = pos.side == "BUY"
        val diff = if (isBuy) exitPrice - pos.entryPrice else pos.entryPrice - exitPrice
        val gross = diff * qty
        val entryFee = pos.entryPrice * qty * feeRate
        val exitFee = exitPrice * qty * feeRate
        val net = gross - entryFee - exitFee
        val riskPts = abs(pos.entryPrice - pos.initialStopLoss).coerceAtLeast(1e-6)
        val rMult = diff / riskPts
        return net to rMult
    }

    fun stepForward(state: ReplayState, nextCandle: Candle, nextIdx: Int): ReplayState {
        val nextHistory = pushHistory(state)
        var openPos = state.openPosition
        val closed = state.closedTrades.toMutableList()
        var filledOcaGroup: String? = null

        // 1. Update open position MFE/MAE, check SL/TP, and apply optional auto-BE
        if (openPos != null) {
            val isBuy = openPos.side == "BUY"
            val favPts = if (isBuy) max(0.0, nextCandle.high - openPos.entryPrice) else max(0.0, openPos.entryPrice - nextCandle.low)
            val advPts = if (isBuy) max(0.0, openPos.entryPrice - nextCandle.low) else max(0.0, nextCandle.high - openPos.entryPrice)
            openPos = openPos.copy(
                mfeUsd = max(openPos.mfeUsd, favPts * openPos.qtyBtc),
                maeUsd = max(openPos.maeUsd, advPts * openPos.qtyBtc)
            )

            val hitSl = if (isBuy) nextCandle.low <= openPos.stopLoss else nextCandle.high >= openPos.stopLoss
            val hitTp = if (isBuy) nextCandle.high >= openPos.takeProfit else nextCandle.low <= openPos.takeProfit

            if (hitSl) {
                val exitPx = openPos.stopLoss
                val (net, rMult) = computeTradeNetAndR(openPos, exitPx, openPos.qtyBtc, state.feeRate)
                val reason = if (openPos.beMoved && abs(exitPx - openPos.entryPrice) <= 1e-6) "BE" else "SL"
                closed.add(
                    PaperClosedTrade(
                        id = openPos.id,
                        side = openPos.side,
                        label = openPos.label,
                        entryPrice = openPos.entryPrice,
                        exitPrice = exitPx,
                        qtyBtc = openPos.qtyBtc,
                        pnlUsd = net,
                        rMultiple = rMult,
                        reason = reason,
                        entryTimeMs = openPos.entryTimeMs,
                        exitTimeMs = nextCandle.openTimeMs,
                        mfeUsd = openPos.mfeUsd,
                        maeUsd = openPos.maeUsd
                    )
                )
                openPos = null
            } else if (hitTp) {
                val exitPx = openPos.takeProfit
                val (net, rMult) = computeTradeNetAndR(openPos, exitPx, openPos.qtyBtc, state.feeRate)
                closed.add(
                    PaperClosedTrade(
                        id = openPos.id,
                        side = openPos.side,
                        label = openPos.label,
                        entryPrice = openPos.entryPrice,
                        exitPrice = exitPx,
                        qtyBtc = openPos.qtyBtc,
                        pnlUsd = net,
                        rMultiple = rMult,
                        reason = "TP",
                        entryTimeMs = openPos.entryTimeMs,
                        exitTimeMs = nextCandle.openTimeMs,
                        mfeUsd = openPos.mfeUsd,
                        maeUsd = openPos.maeUsd
                    )
                )
                openPos = null
            } else if (state.autoBeAtR != null && !openPos.beMoved) {
                val barCloseR = openPos.unrealizedR(nextCandle.close)
                if (barCloseR >= state.autoBeAtR) {
                    openPos = openPos.copy(stopLoss = openPos.entryPrice, beMoved = true)
                }
            }
        }

        // 2. Expire and evaluate pending Limit/Stop orders
        val activeOrders = state.pendingOrders.filter { ord ->
            ord.expiryTimeMs == null || nextCandle.openTimeMs < ord.expiryTimeMs
        }
        val remainingOrders = mutableListOf<PaperOrder>()
        for (ord in activeOrders) {
            if (openPos != null) {
                if (filledOcaGroup != null && ord.ocaGroup == filledOcaGroup) continue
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
                    initialStopLoss = ord.stopLoss,
                    takeProfit = ord.takeProfit,
                    riskUsd = ord.riskUsd,
                    qtyBtc = ord.qtyBtc,
                    entryBarIndex = nextIdx,
                    entryTimeMs = nextCandle.openTimeMs,
                    label = ord.label
                )
                filledOcaGroup = ord.ocaGroup
            } else {
                remainingOrders.add(ord)
            }
        }
        val finalOrders = if (filledOcaGroup != null) {
            remainingOrders.filterNot { it.ocaGroup == filledOcaGroup }
        } else {
            remainingOrders
        }

        return state.copy(
            cursorIndex = nextIdx,
            pendingOrders = finalOrders,
            openPosition = openPos,
            closedTrades = closed,
            historyStack = nextHistory
        )
    }

    fun stepBack(state: ReplayState): ReplayState {
        val last = state.historyStack.lastOrNull() ?: return state
        return state.copy(
            isPlaying = false,
            cursorIndex = last.cursorIndex,
            pendingOrders = last.pendingOrders,
            openPosition = last.openPosition,
            closedTrades = last.closedTrades,
            historyStack = state.historyStack.dropLast(1)
        )
    }

    fun closePositionMarket(state: ReplayState, currentCandle: Candle): ReplayState {
        val pos = state.openPosition ?: return state
        val nextHistory = pushHistory(state)
        val (net, rMult) = computeTradeNetAndR(pos, currentCandle.close, pos.qtyBtc, state.feeRate)
        val closed = PaperClosedTrade(
            id = pos.id,
            side = pos.side,
            label = pos.label,
            entryPrice = pos.entryPrice,
            exitPrice = currentCandle.close,
            qtyBtc = pos.qtyBtc,
            pnlUsd = net,
            rMultiple = rMult,
            reason = "MANUAL",
            entryTimeMs = pos.entryTimeMs,
            exitTimeMs = currentCandle.openTimeMs,
            mfeUsd = pos.mfeUsd,
            maeUsd = pos.maeUsd
        )
        return state.copy(
            openPosition = null,
            closedTrades = state.closedTrades + closed,
            historyStack = nextHistory
        )
    }

    fun closePartial(state: ReplayState, currentCandle: Candle, fraction: Double = 0.5): ReplayState {
        val pos = state.openPosition ?: return state
        val f = fraction.coerceIn(0.05, 0.95)
        val nextHistory = pushHistory(state)
        val closeQty = pos.qtyBtc * f
        val remQty = (pos.qtyBtc - closeQty).coerceAtLeast(1e-8)
        val (net, rMult) = computeTradeNetAndR(pos, currentCandle.close, closeQty, state.feeRate)
        val partialTrade = PaperClosedTrade(
            id = "${pos.id}_partial_${state.closedTrades.size}",
            side = pos.side,
            label = pos.label,
            entryPrice = pos.entryPrice,
            exitPrice = currentCandle.close,
            qtyBtc = closeQty,
            pnlUsd = net,
            rMultiple = rMult,
            reason = "PARTIAL",
            entryTimeMs = pos.entryTimeMs,
            exitTimeMs = currentCandle.openTimeMs,
            mfeUsd = pos.mfeUsd * f,
            maeUsd = pos.maeUsd * f
        )
        return state.copy(
            openPosition = pos.copy(qtyBtc = remQty, riskUsd = pos.riskUsd * (1.0 - f)),
            closedTrades = state.closedTrades + partialTrade,
            historyStack = nextHistory
        )
    }

    fun moveSlToBreakeven(state: ReplayState): ReplayState {
        val pos = state.openPosition ?: return state
        return state.copy(openPosition = pos.copy(stopLoss = pos.entryPrice, beMoved = true))
    }

    fun reversePosition(state: ReplayState, currentCandle: Candle): ReplayState {
        val pos = state.openPosition ?: return state
        val closedState = closePositionMarket(state, currentCandle)
        val newSide = if (pos.side == "BUY") "SELL" else "BUY"
        val slDist = abs(pos.entryPrice - pos.initialStopLoss).coerceAtLeast(currentCandle.close * 0.002)
        val rr = pos.plannedRr().coerceIn(0.5, 10.0)
        val ord = createOrder(
            side = newSide,
            type = PaperOrderType.MARKET,
            price = currentCandle.close,
            riskUsd = state.defaultRiskUsd,
            slDistancePts = slDist,
            rrRatio = rr,
            barIndex = state.cursorIndex,
            timeMs = currentCandle.openTimeMs,
            label = pos.label
        )
        val reversedPos = PaperPosition(
            id = ord.id,
            side = ord.side,
            entryPrice = ord.entryPrice,
            stopLoss = ord.stopLoss,
            initialStopLoss = ord.stopLoss,
            takeProfit = ord.takeProfit,
            riskUsd = ord.riskUsd,
            qtyBtc = ord.qtyBtc,
            entryBarIndex = state.cursorIndex,
            entryTimeMs = currentCandle.openTimeMs,
            label = ord.label
        )
        return closedState.copy(openPosition = reversedPos)
    }

    fun updatePositionSlTp(state: ReplayState, newSl: Double? = null, newTp: Double? = null): ReplayState {
        val pos = state.openPosition ?: return state
        val isBuy = pos.side == "BUY"
        val sl = newSl ?: pos.stopLoss
        val tp = newTp?.let { candidate ->
            if (isBuy) candidate.coerceAtLeast(pos.entryPrice + 1e-4)
            else candidate.coerceAtMost(pos.entryPrice - 1e-4)
        } ?: pos.takeProfit
        val beNow = pos.beMoved || (if (isBuy) sl >= pos.entryPrice else sl <= pos.entryPrice)
        return state.copy(
            openPosition = pos.copy(stopLoss = sl, takeProfit = tp, beMoved = beNow)
        )
    }

    fun updatePendingOrder(
        state: ReplayState,
        orderId: String,
        newEntry: Double? = null,
        newSl: Double? = null,
        newTp: Double? = null,
        shiftSlTpWithEntry: Boolean = true
    ): ReplayState {
        val updated = state.pendingOrders.map { ord ->
            if (ord.id != orderId) return@map ord
            val entry = newEntry ?: ord.entryPrice
            val delta = entry - ord.entryPrice
            val sl = newSl ?: if (newEntry != null && shiftSlTpWithEntry) ord.stopLoss + delta else ord.stopLoss
            val tp = newTp ?: if (newEntry != null && shiftSlTpWithEntry) ord.takeProfit + delta else ord.takeProfit
            val isBuy = ord.side == "BUY"
            val validSl = if (isBuy) sl.coerceAtMost(entry - 1e-4) else sl.coerceAtLeast(entry + 1e-4)
            val validTp = if (isBuy) tp.coerceAtLeast(entry + 1e-4) else tp.coerceAtMost(entry - 1e-4)
            val riskPts = abs(entry - validSl).coerceAtLeast(1e-6)
            val qty = ord.riskUsd / riskPts
            ord.copy(
                entryPrice = entry,
                stopLoss = validSl,
                takeProfit = validTp,
                qtyBtc = qty
            )
        }
        return state.copy(pendingOrders = updated)
    }

    fun updateDraftOrder(
        state: ReplayState,
        newEntry: Double? = null,
        newSl: Double? = null,
        newTp: Double? = null,
        shiftSlTpWithEntry: Boolean = true
    ): ReplayState {
        val ord = state.draftOrder ?: return state
        val entry = newEntry ?: ord.entryPrice
        val delta = entry - ord.entryPrice
        val sl = newSl ?: if (newEntry != null && shiftSlTpWithEntry) ord.stopLoss + delta else ord.stopLoss
        val tp = newTp ?: if (newEntry != null && shiftSlTpWithEntry) ord.takeProfit + delta else ord.takeProfit
        val isBuy = ord.side == "BUY"
        val validSl = if (isBuy) sl.coerceAtMost(entry - 1e-4) else sl.coerceAtLeast(entry + 1e-4)
        val validTp = if (isBuy) tp.coerceAtLeast(entry + 1e-4) else tp.coerceAtMost(entry - 1e-4)
        val riskPts = abs(entry - validSl).coerceAtLeast(1e-6)
        val qty = ord.riskUsd / riskPts
        return state.copy(
            draftOrder = ord.copy(entryPrice = entry, stopLoss = validSl, takeProfit = validTp, qtyBtc = qty)
        )
    }

    fun confirmDraftOrder(state: ReplayState, currentCandle: Candle): ReplayState {
        val ord = state.draftOrder ?: return state
        if (ord.type == PaperOrderType.MARKET && state.openPosition == null) {
            val pos = PaperPosition(
                id = ord.id,
                side = ord.side,
                entryPrice = ord.entryPrice,
                stopLoss = ord.stopLoss,
                initialStopLoss = ord.stopLoss,
                takeProfit = ord.takeProfit,
                riskUsd = ord.riskUsd,
                qtyBtc = ord.qtyBtc,
                entryBarIndex = state.cursorIndex,
                entryTimeMs = currentCandle.openTimeMs,
                label = ord.label
            )
            return state.copy(draftOrder = null, openPosition = pos)
        }
        return state.copy(draftOrder = null, pendingOrders = state.pendingOrders + ord)
    }
}
