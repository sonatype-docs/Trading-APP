package com.btcusdt.lab.model

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.sign

enum class SupertrendFamily(val label: String, val rule: String) {
    FLIP("Supertrend flip", "Supertrend changes direction on a completed signal bar."),
    EMA("EMA50 trend flip", "Flip agrees with the close relative to EMA50 and its three-bar slope."),
    H4("H4 aligned flip", "Flip agrees with completed H4 Supertrend, using ATR 10 × 3."),
    ADX("ADX22 strength flip", "Flip with Wilder ADX14 of at least 22."),
    RSI("RSI momentum flip", "Flip with RSI14 at least 55 for longs or at most 45 for shorts."),
    DUAL("Dual Supertrend alignment", "Primary and slow Supertrend agree after either flips. Slow uses ATR 21 × 4.5."),
    RECLAIM("EMA20 pullback reclaim", "Close crosses back through EMA20 in the established Supertrend direction."),
    DONCHIAN("Donchian20 continuation", "Close breaks the previous 20 bars in the established Supertrend direction."),
    EXPANSION("Range expansion continuation", "Close breaks the previous bar in the Supertrend direction, with range ≥ 1.3 times prior ATR."),
    OPEN_RANGE("Opening range breakout", "Close crosses the complete 06:00–08:00 UTC range in the Supertrend direction.")
}

enum class SupertrendAxis(val label: String, val starter: String) {
    FRAME("Signal timeframe · minutes", "15,30,60,120"),
    LENGTH("ATR length", "7,10,14"),
    FACTOR("Supertrend multiplier", "2,3,4"),
    STOP("Initial stop · ATR", "1.5,2.25"),
    TARGET("Target · R", "1.25,1.75,2.5"),
    TRAIL("Stop mode", "FIXED,TRAIL"),
    SIDE("Direction", "BOTH");

    fun values(text: String): List<String> {
        val tokens = text.split(',').map { it.trim().uppercase(java.util.Locale.ROOT) }.filter { it.isNotEmpty() }
        require(tokens.isNotEmpty()) { "Enter values for $label." }
        return tokens.map { token ->
            if (this == TRAIL || this == SIDE) {
                val options = if (this == TRAIL) setOf("FIXED", "TRAIL") else setOf("BOTH", "LONG", "SHORT")
                require(token in options) { "$label accepts ${options.joinToString()}." }
                token
            } else {
                val number = token.toDoubleOrNull()
                val valid = number != null && number.isFinite() && when (this) {
                    FRAME -> number in Timeframe.entries.filter { it != Timeframe.AUTO && it.minutes <= 240 }.map { it.minutes.toDouble() }
                    LENGTH -> number in 2.0..200.0 && number % 1 == 0.0
                    FACTOR -> number in 0.5..15.0 && abs(number * 1000 - kotlin.math.round(number * 1000)) < 1e-8
                    STOP, TARGET -> number in 0.1..15.0
                    else -> false
                }
                require(valid) { "Invalid $label value: $token." }
                java.math.BigDecimal.valueOf(number!!).stripTrailingZeros().toPlainString()
            }
        }.distinct()
    }
}

data class SupertrendCosts(
    val point: Double, val fallbackSpread: Double, val commissionPerUnit: Double, val commissionPerSideRate: Double
) {
    companion object {
        fun research(symbol: MarketSymbol) = when (symbol) {
            MarketSymbol.BTCUSDT -> SupertrendCosts(.01, 20.0, 0.0, .0002)
            MarketSymbol.XAUUSD -> SupertrendCosts(.01, .20, .05, 0.0)
            MarketSymbol.XAGUSD -> SupertrendCosts(.001, .029, .001, 0.0)
            MarketSymbol.NAS100 -> SupertrendCosts(.01, 1.50, 0.0, 0.0)
            MarketSymbol.US500 -> SupertrendCosts(.01, .50, 0.0, 0.0)
        }
    }
}

data class SupertrendSettings(
    val start: String = "2021-12-11", val validation: String = "2024-12-01",
    val holdout: String = "2025-12-01", val end: String = "2026-12-01",
    val risk: Double = 100.0, val historicalSpread: Boolean = true, val slippagePoints: Double = 1.0,
    val stress: Double = 1.5, val first: Int = 360, val last: Int = 1200, val cutoff: Int = 1260,
    val hold: Int = 480, val cap: Int = 1, val weekdays: Boolean = true
) {
    fun dates(): LongArray {
        val days = listOf(start, validation, holdout, end).map(LocalDate::parse)
        require(days.zipWithNext().all { (a,b) -> a < b }) { "Date boundaries must be in chronological order." }
        return days.map { it.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.toLongArray()
    }

    fun validate() {
        dates()
        require(risk.isFinite() && risk >= .01 && risk <= 1_000_000) { "Risk must be between $0.01 and $1,000,000." }
        require(slippagePoints.isFinite() && slippagePoints in 0.0..10000.0 && stress in 1.0..5.0) {
            "Slippage must be 0–10,000 points and cost stress 1–5×."
        }
        require(first in 0..1439 && last in 1..1439 && cutoff in 1..1439 && first < last && last <= cutoff) {
            "Entry start must precede entry end and the cutoff must be at or after entry end."
        }
        require(hold in 1..1440 && cap in 1..20) { "Hold must be 1–1440 minutes and daily cap 1–20." }
    }
}

data class SupertrendPreset(
    val symbol: MarketSymbol, val family: SupertrendFamily, val frame: Int, val length: Int,
    val factor: Double, val stop: Double, val target: Double, val trail: Boolean, val side: String,
    val settings: SupertrendSettings, val costs: SupertrendCosts
) {
    val label: String get() = "Supertrend ${symbol.mt5Symbol} ${frame}m · ${family.label} · cap ${settings.cap}/day"
    val nativeSide: Double get() = when (side) { "LONG" -> 1.0; "SHORT" -> -1.0; else -> 0.0 }
}

enum class SupertrendPeriod(val label: String) {
    TRAIN("Training"), VALIDATION("Validation"), HOLDOUT("Holdout"), STRESS("Cost stress")
}

data class SupertrendMetrics(
    val trades: Int, val wins: Int, val losses: Int, val net: Double, val gain: Double, val loss: Double,
    val dd: Double, val m1Dd: Double, val timed: Int, val streak: Int, val positiveMonths: Int
) {
    val pf: Double get() = if (loss > 0) gain / loss else if (gain > 0) Double.POSITIVE_INFINITY else 0.0
    val wr: Double get() = if (trades > 0) wins.toDouble() / trades else 0.0
    val payoff: Double get() = if (wins > 0 && losses > 0 && loss > 0) (gain / wins) / (loss / losses) else 0.0
    val avg: Double get() = if (trades > 0) net / trades else 0.0
    fun score(risk: Double): Double = .40 * ln(pf.coerceIn(.01, 4.0)) +
        .30 * sign(net) * ln1p(abs(net) / m1Dd.coerceAtLeast(risk)) + .15 * (wr - .4) / .2 +
        .15 * ln(payoff.coerceIn(.05, 4.0))
}

data class SupertrendResult(val preset: SupertrendPreset, val metrics: List<SupertrendMetrics>) {
    operator fun get(period: SupertrendPeriod): SupertrendMetrics = metrics[period.ordinal]
    private val train get() = get(SupertrendPeriod.TRAIN)
    private val validation get() = get(SupertrendPeriod.VALIDATION)
    private fun meets(metrics: SupertrendMetrics) = metrics.trades >= 35 && metrics.net > 0 && metrics.pf >= 1.10 &&
        metrics.wr >= .36 && metrics.payoff >= 1.10 && metrics.positiveMonths >= 6 && metrics.m1Dd <= preset.settings.risk * 20
    val tier: Int get() = when {
        train.trades >= 90 && train.net > 0 && train.pf >= 1.05 && meets(validation) -> 2
        train.net > 0 && validation.net > 0 && validation.trades >= 20 -> 1
        else -> 0
    }
    val passed: Boolean get() = tier == 2 && meets(get(SupertrendPeriod.HOLDOUT)) && get(SupertrendPeriod.STRESS).net > 0
    val rankScore: Double get() = validation.score(preset.settings.risk)
}

data class SupertrendState(
    val running: Boolean = false, val progress: Float = 0f, val status: String = "",
    val results: List<SupertrendResult> = emptyList(), val research: List<SupertrendResult> = emptyList()
)
