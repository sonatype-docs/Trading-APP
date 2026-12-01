package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.Mt5DealHistory
import com.btcusdt.lab.model.Mt5Position
import com.btcusdt.lab.model.ShadowInterventionRecord
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class ShadowScorecard(
    val resolvedCount: Int = 0,
    val totalActualPnl: Double = 0.0,
    val totalShadowPnl: Double = 0.0,
    val netDeltaUsd: Double = 0.0,
    val helpedCount: Int = 0,
    val hurtCount: Int = 0
)

object ShadowRulesTracker {
    private val IST = ZoneId.of("Asia/Kolkata")

    fun inferStrategyTag(comment: String, symbol: String): String {
        val c = comment.uppercase()
        return when {
            "P05FO-B" in c || "P05_B" in c -> "P05_B"
            "P05FO-C" in c || "P05_C" in c -> "P05_C"
            "NW5320" in c -> "NW5320"
            "GOLD" in c || "XAU" in symbol.uppercase() -> "GOLD_2PM"
            else -> comment.ifBlank { symbol }
        }
    }

    fun inferBeTriggerR(tag: String): Double? = when {
        tag.startsWith("P05") -> 1.5
        tag.startsWith("NW") -> 2.0
        else -> null
    }

    fun nextCutoffMs(entryTimeMs: Long, tag: String): Long {
        val z = Instant.ofEpochMilli(entryTimeMs).atZone(IST)
        val cutoffHour = if (tag.startsWith("GOLD")) 23 else 12
        val cutoffMin = if (tag.startsWith("GOLD")) 59 else 30
        var target = z.withHour(cutoffHour).withMinute(cutoffMin).withSecond(0).withNano(0)
        if (target.toInstant().toEpochMilli() <= entryTimeMs) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun capturePreEdit(
        pos: Mt5Position,
        interventionType: String,
        entryTimeMs: Long,
        nowMs: Long
    ): ShadowInterventionRecord {
        val tag = inferStrategyTag(pos.comment, pos.symbol)
        val isBuy = pos.type.contains("BUY", ignoreCase = true)
        return ShadowInterventionRecord(
            id = pos.id,
            symbol = pos.symbol,
            strategyTag = tag,
            side = if (isBuy) "BUY" else "SELL",
            entryTimeMs = entryTimeMs,
            entryPrice = pos.openPrice,
            originalSl = pos.stopLoss ?: 0.0,
            originalTp = pos.takeProfit ?: 0.0,
            volume = pos.volume,
            beTriggerR = inferBeTriggerR(tag),
            sessionCutoffMs = nextCutoffMs(entryTimeMs, tag),
            interventionType = interventionType,
            interventionTimeMs = nowMs
        )
    }

    fun resolveRecord(
        rec: ShadowInterventionRecord,
        candles: List<Candle>,
        deals: List<Mt5DealHistory>,
        nowMs: Long
    ): ShadowInterventionRecord {
        val outDeal = deals.lastOrNull {
            it.positionId == rec.id && it.entryType.contains("OUT", ignoreCase = true)
        }
        val inDeal = deals.firstOrNull {
            it.positionId == rec.id && it.entryType.contains("IN", ignoreCase = true)
        }
        val actualPnl = outDeal?.let {
            it.profit + it.swap + it.commission + (inDeal?.commission ?: 0.0)
        }
        val actualExit = outDeal?.price

        val isBuy = rec.side == "BUY"
        val sl0 = rec.originalSl
        val tp0 = rec.originalTp
        val riskPts = if (sl0 > 0.0) abs(rec.entryPrice - sl0) else 0.0
        var activeSl = sl0
        var beMoved = false
        var shadowExit: Double? = null
        var shadowReason = "STILL_OPEN"

        val entryBarOpenMs = (rec.entryTimeMs / 60_000L) * 60_000L
        val endMs = minOf(nowMs, rec.sessionCutoffMs)
        val window = candles.filter { it.openTimeMs >= entryBarOpenMs && it.openTimeMs <= endMs }

        for (bar in window) {
            if (isBuy) {
                if (activeSl > 0.0 && bar.low <= activeSl) {
                    shadowExit = activeSl
                    shadowReason = if (beMoved) "BE" else "SL"
                    break
                }
                if (tp0 > 0.0 && bar.high >= tp0) {
                    shadowExit = tp0
                    shadowReason = "TP"
                    break
                }
            } else {
                if (activeSl > 0.0 && bar.high >= activeSl) {
                    shadowExit = activeSl
                    shadowReason = if (beMoved) "BE" else "SL"
                    break
                }
                if (tp0 > 0.0 && bar.low <= tp0) {
                    shadowExit = tp0
                    shadowReason = "TP"
                    break
                }
            }

            // Post-entry completed-bar BE check
            val beR = rec.beTriggerR
            if (!beMoved && beR != null && beR > 0.0 && riskPts > 1e-6 && bar.openTimeMs > entryBarOpenMs) {
                val trig = if (isBuy) rec.entryPrice + beR * riskPts else rec.entryPrice - beR * riskPts
                val hit = if (isBuy) bar.high >= trig else bar.low <= trig
                if (hit) {
                    activeSl = rec.entryPrice
                    beMoved = true
                }
            }
        }

        if (shadowExit == null && nowMs >= rec.sessionCutoffMs && window.isNotEmpty()) {
            shadowExit = window.last().close
            shadowReason = "CUTOFF"
        }

        val shadowPnl = shadowExit?.let { ex ->
            val diff = if (isBuy) (ex - rec.entryPrice) else (rec.entryPrice - ex)
            diff * rec.volume
        }
        val delta = if (actualPnl != null && shadowPnl != null) actualPnl - shadowPnl else null

        return rec.copy(
            actualExitPrice = actualExit ?: rec.actualExitPrice,
            actualPnlUsd = actualPnl ?: rec.actualPnlUsd,
            shadowExitPrice = shadowExit ?: rec.shadowExitPrice,
            shadowPnlUsd = shadowPnl ?: rec.shadowPnlUsd,
            shadowExitReason = shadowReason,
            deltaUsd = delta ?: rec.deltaUsd
        )
    }

    fun summarize(records: List<ShadowInterventionRecord>): ShadowScorecard {
        val resolved = records.filter { it.actualPnlUsd != null && it.shadowPnlUsd != null }
        val act = resolved.sumOf { it.actualPnlUsd!! }
        val shd = resolved.sumOf { it.shadowPnlUsd!! }
        val delta = act - shd
        return ShadowScorecard(
            resolvedCount = resolved.size,
            totalActualPnl = act,
            totalShadowPnl = shd,
            netDeltaUsd = delta,
            helpedCount = resolved.count { (it.deltaUsd ?: 0.0) > 0.5 },
            hurtCount = resolved.count { (it.deltaUsd ?: 0.0) < -0.5 }
        )
    }
}
