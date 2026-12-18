package com.btcusdt.lab.model

import java.time.LocalDate
import java.time.ZoneId

enum class SilverAxis(val label: String, val baseline: String, val starter: String = baseline) {
    FRAME("Signal timeframe · minutes", "1", "1,3,5"),
    REFERENCE("Pre-window reference · minutes", "60"),
    WINDOW("Window", "AM", "AM,LONDON,PM"),
    SETUP("Confirmation", "SHIFT", "FVG,SWEEP,SHIFT"),
    SIDE("Direction", "BOTH"),
    BIAS("HTF trend timeframe", "OFF", "OFF,H1,H4,D1"),
    BODY("Displacement body / average range", "1"),
    GAP("Minimum FVG / average range", "0"),
    SWEEP("Minimum sweep / average range", "0"),
    DEPTH("FVG depth · 0 edge, 0.5 midpoint", "0", "0,0.5"),
    STOP("Stop anchor", "STRUCTURE"),
    BUFFER("Stop buffer / average range", "0"),
    TARGET("Target", "FIXED"),
    RR("Target R or minimum liquidity target R", "2", "1.5,2,3"),
    TTL("Limit expiry · minutes", "20"),
    HOLD("Maximum hold · minutes", "90"),
    ENTRIES("Maximum fills per window", "1"),
    FIRST("Gap selection", "FIRST"),
    BE("Breakeven trigger R · 0 off", "0"),
    SPREAD("Spread multiplier", "1"),
    SLIP("Slippage per market exit · price units", "0"),
    COMMISSION("Commission per side · percent of notional", "0"),
    DAYS("Trading days", "WEEKDAYS"),
    TREND_RULE("HTF trend rule", "BODY"),
    TREND_LENGTH("HTF EMA length", "20");

    val choices: String? get() = when (this) {
        WINDOW -> "AM, LONDON, PM, ALL"
        SETUP -> "FVG, SWEEP, SHIFT"
        SIDE -> "BOTH, LONG, SHORT"
        BIAS -> "OFF, H1, H4, D1"
        TREND_RULE -> "BODY, EMA"
        STOP -> "STRUCTURE, GAP"
        TARGET -> "FIXED, LIQUIDITY"
        FIRST -> "FIRST, ANY"
        DAYS -> "WEEKDAYS, ALL"
        else -> null
    }

    fun values(input: String): List<String> {
        val result = input.split(',').map { it.trim().uppercase(java.util.Locale.ROOT) }.filter { it.isNotEmpty() }
        require(result.isNotEmpty()) { "Enter at least one value for $label." }
        return result.map { raw ->
            val value = if (this == BIAS && raw == "DAILY") "D1" else raw
            val options = choices
            if (options != null) {
                require(value in options.split(", ")) { "$label accepts $options." }
                value
            } else {
                val number = value.toDoubleOrNull()
                val valid = number != null && number.isFinite() && when (this) {
                    FRAME -> number in listOf(1.0, 2.0, 3.0, 5.0, 10.0, 15.0, 30.0)
                    TREND_LENGTH -> number in 2.0..500.0 && number % 1 == 0.0
                    REFERENCE -> number in 5.0..720.0 && number % 1 == 0.0
                    TTL, HOLD -> number in 1.0..720.0 && number % 1 == 0.0
                    ENTRIES -> number in 1.0..10.0 && number % 1 == 0.0
                    DEPTH -> number in 0.0..1.0
                    RR -> number in 0.1..50.0
                    COMMISSION -> number in 0.0..5.0
                    SLIP -> number in 0.0..10000.0
                    else -> number in 0.0..50.0
                }
                require(valid) { "Invalid value '$value' for $label." }
                java.math.BigDecimal.valueOf(number!!).stripTrailingZeros().toPlainString()
            }
        }.distinct()
    }
}

data class SilverPreset(
    val symbol: MarketSymbol,
    val start: String,
    val end: String,
    val baseSpread: Double,
    val risk: Double,
    val quantityStep: Double,
    val values: Map<SilverAxis, String>
) {
    operator fun get(axis: SilverAxis): String = values.getValue(axis)
    fun number(axis: SilverAxis): Double = get(axis).toDouble()
    fun integer(axis: SilverAxis): Int = get(axis).toInt()
    val frame: Int get() = integer(SilverAxis.FRAME)
    val spread: Double get() = baseSpread * number(SilverAxis.SPREAD)
    val label: String get() = "Silver Bullet ${symbol.mt5Symbol} ${frame}m ${get(SilverAxis.WINDOW)}"
}

data class SilverDates(val startMs: Long, val endMs: Long, val validationMs: Long, val holdoutMs: Long) {
    companion object {
        val zone: ZoneId = ZoneId.of("America/New_York")
        fun parse(start: String, end: String): SilverDates {
            val first = LocalDate.parse(start)
            val after = LocalDate.parse(end).plusDays(1)
            val days = java.time.temporal.ChronoUnit.DAYS.between(first, after)
            require(days >= 5) { "Choose at least five calendar days for the three test periods." }
            fun stamp(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
            return SilverDates(stamp(first), stamp(after), stamp(first.plusDays(days * 3 / 5)), stamp(first.plusDays(days * 4 / 5)))
        }
    }
}

data class SilverMetrics(
    val count: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val net: Double = 0.0,
    val reportedNet: Double = 0.0,
    val grossProfit: Double = 0.0,
    val grossLoss: Double = 0.0,
    val drawdown: Double = 0.0,
    val losingStreak: Int = 0
) {
    val winRate: Double get() = if (wins + losses > 0) 100.0 * wins / (wins + losses) else 0.0
    val pf: Double get() = if (grossLoss > 0) grossProfit / grossLoss else if (grossProfit > 0) Double.POSITIVE_INFINITY else 0.0
    val expectancy: Double get() = if (count > 0) net / count else 0.0
}

data class SilverResult(
    val preset: SilverPreset,
    val all: SilverMetrics,
    val training: SilverMetrics,
    val validation: SilverMetrics,
    val holdout: SilverMetrics,
    val openCount: Int,
    val eligibleWindows: Int,
    val incompleteWindows: Int
)

data class SilverState(
    val running: Boolean = false,
    val progress: Float = 0f,
    val status: String = "",
    val results: List<SilverResult> = emptyList()
)

/** Enumerates distinct trend settings before multiplying the remaining matrix axes. */
object SilverTrendMatrix {
    val axes = setOf(SilverAxis.BIAS, SilverAxis.TREND_RULE, SilverAxis.TREND_LENGTH)

    fun variants(values: Map<SilverAxis, List<String>>): List<Map<SilverAxis, String>> = buildList {
        for (frame in values.getValue(SilverAxis.BIAS)) {
            val rules = if (frame == "OFF") listOf(SilverAxis.TREND_RULE.baseline)
                else values.getValue(SilverAxis.TREND_RULE)
            for (rule in rules) {
                val lengths = if (rule == "EMA") values.getValue(SilverAxis.TREND_LENGTH)
                    else listOf(SilverAxis.TREND_LENGTH.baseline)
                for (length in lengths) {
                    add(mapOf(SilverAxis.BIAS to frame, SilverAxis.TREND_RULE to rule, SilverAxis.TREND_LENGTH to length))
                }
            }
        }
    }

    fun count(symbolCount: Int, values: Map<SilverAxis, List<String>>): Long =
        values.filterKeys { it !in axes }.values.fold(symbolCount.toLong() * variants(values).size) { count, axis ->
            (count * axis.size).coerceAtMost(20_001L)
        }
}
