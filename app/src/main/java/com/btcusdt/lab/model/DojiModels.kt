package com.btcusdt.lab.model

import androidx.compose.runtime.Immutable

enum class DojiAxis(val label: String, val starter: String) {
    SIGNAL_TF("Doji timeframe · minutes", "240,1440"),
    MAX_BODY("Maximum body %", "10"),
    MIN_WICK("Minimum wick %", "5"),
    ROUND_STEP("Round interval", "100"),
    ENTRY_OFFSET("Entry offset", "10"),
    LIFE("Setup life · chart bars", "20"),
    STOP("Fixed stop distance", "10"),
    TARGET_MODE("Target mode", "DOJI_WICK,RISK_MULTIPLE,TRAILING_ONLY"),
    RR("Target R", "2"),
    BREAKEVEN("BE trigger", "10"),
    BE_PLUS("BE offset", "0"),
    TRAIL_TRIGGER("Trail trigger", "20"),
    TRAIL_DISTANCE("Trail distance", "10"),
    MAX_TRADES("Max trades/day", "5"),
    REARM("Re-arm after exit", "true")
}

data class DojiPreset(
    val symbol: MarketSymbol, val start: String = "2021-12-11", val end: String = "2026-12-01",
    val values: Map<DojiAxis, String>
) {
    operator fun get(axis: DojiAxis): String = values.getValue(axis)
    fun n(axis: DojiAxis): Double = get(axis).toDouble()
    fun i(axis: DojiAxis): Int = n(axis).toInt()
    fun bool(axis: DojiAxis): Boolean = get(axis).equals("true", true)
    val label: String get() = "Doji Breakout ${symbol.mt5Symbol} ${i(DojiAxis.SIGNAL_TF)}m"
}

data class DojiMetrics(val trades: Int = 0, val wins: Int = 0, val losses: Int = 0,
                       val net: Double = 0.0, val dd: Double = 0.0, val streak: Int = 0,
                       val grossProfit: Double = 0.0, val grossLoss: Double = 0.0) {
    val pf: Double get() = if (grossLoss > 0) grossProfit / grossLoss else if (grossProfit > 0) Double.POSITIVE_INFINITY else 0.0
    val wr: Double get() = if (trades == 0) 0.0 else wins.toDouble() / trades
}

data class DojiResult(val preset: DojiPreset, val all: DojiMetrics, val training: DojiMetrics,
                      val validation: DojiMetrics, val holdout: DojiMetrics, val legs: List<RawTradeLeg> = emptyList(),
                      val stats: StrategyStats? = null)

data class DojiState(val running: Boolean = false, val progress: Float = 0f, val status: String = "",
                     val results: List<DojiResult> = emptyList())
