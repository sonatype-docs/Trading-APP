package com.btcusdt.lab.engine

import com.btcusdt.lab.model.BrokerBasisState
import kotlin.math.abs

object BrokerBasisCalibrator {
    private const val MAX_SAMPLES = 30

    fun recordSample(
        current: BrokerBasisState,
        bid: Double,
        ask: Double,
        feedClose: Double,
        nowMs: Long,
        lastFeedCandleMs: Long
    ): BrokerBasisState {
        if (bid <= 0.0 || ask <= 0.0 || feedClose <= 0.0) return current
        if (abs(nowMs - lastFeedCandleMs) > 90_000L) return current

        val mt5Mid = (bid + ask) / 2.0
        val rawOffset = mt5Mid - feedClose
        val outlierLimit = if (current.symbol.contains("XAU", ignoreCase = true)) 25.0 else 1_500.0
        if (abs(rawOffset) > outlierLimit) return current

        val updatedSamples = (current.samples + rawOffset).takeLast(MAX_SAMPLES)
        val sorted = updatedSamples.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }

        return current.copy(
            samples = updatedSamples,
            medianOffset = median,
            lastMt5Bid = bid,
            lastMt5Ask = ask,
            lastSpread = (ask - bid).coerceAtLeast(0.0),
            lastUpdatedMs = nowMs
        )
    }

    fun adjustForBroker(price: Double, basis: BrokerBasisState?): Double =
        if (basis?.applyOffset == true) price + basis.medianOffset else price
}
