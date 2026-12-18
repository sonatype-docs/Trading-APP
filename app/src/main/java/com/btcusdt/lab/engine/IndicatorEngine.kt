package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class IndicatorSettings(
    val showVwap: Boolean = false,
    val showBollinger: Boolean = false,
    val showSupertrend: Boolean = false,
    val showAtrBands: Boolean = false,
    val showRsi: Boolean = false,
    val showMacd: Boolean = false,
    val showStochastic: Boolean = false,
    val showCustomEmas: Boolean = false,
    val customEmaLengths: List<Int> = listOf(5, 20, 50, 200),
    val showSma: Boolean = false,
    val smaLength: Int = 20,
    val bbLength: Int = 20,
    val bbMult: Double = 2.0,
    val rsiLength: Int = 14,
    val supertrendPeriod: Int = 10,
    val supertrendMult: Double = 3.0
) {
    fun anyEnabled(): Boolean = showVwap || showBollinger || showSupertrend || showAtrBands || showRsi || showMacd || showStochastic || showCustomEmas || showSma
}

data class ComputedIndicators(
    val vwap: DoubleArray = DoubleArray(0),
    val bbUpper: DoubleArray = DoubleArray(0),
    val bbMid: DoubleArray = DoubleArray(0),
    val bbLower: DoubleArray = DoubleArray(0),
    val supertrend: DoubleArray = DoubleArray(0),
    val supertrendBull: BooleanArray = BooleanArray(0),
    val atrUpper: DoubleArray = DoubleArray(0),
    val atrLower: DoubleArray = DoubleArray(0),
    val rsi14: DoubleArray = DoubleArray(0),
    val macdLine: DoubleArray = DoubleArray(0),
    val macdSignal: DoubleArray = DoubleArray(0),
    val macdHist: DoubleArray = DoubleArray(0),
    val stochK: DoubleArray = DoubleArray(0),
    val stochD: DoubleArray = DoubleArray(0),
    val customEmas: Map<Int, DoubleArray> = emptyMap(),
    val sma: DoubleArray = DoubleArray(0)
)

/**
 * Vectorized TradingView-compatible Technical Indicator Suite:
 * Overlays: Custom EMAs, SMA, VWAP (UTC daily anchored), Bollinger Bands, Supertrend, ATR Bands.
 * Oscillator Sub-Panes: RSI, MACD (12, 26, 9), Stochastic (14, 3, 3).
 */
object IndicatorEngine {

    fun computeAll(candles: List<Candle>, settings: IndicatorSettings): ComputedIndicators {
        if (candles.isEmpty()) return ComputedIndicators()
        val needsAtr = settings.showSupertrend || settings.showAtrBands
        val atrSt = if (settings.showSupertrend) computeAtr(candles, settings.supertrendPeriod.coerceAtLeast(2)) else DoubleArray(0)
        val atr14 = if (settings.showAtrBands) computeAtr(candles, 14) else DoubleArray(0)

        val vwap = if (settings.showVwap) computeVwap(candles) else DoubleArray(0)
        val (bbU, bbM, bbL) = if (settings.showBollinger) computeBollinger(candles, settings.bbLength.coerceAtLeast(2), settings.bbMult.coerceAtLeast(0.5)) else Triple(DoubleArray(0), DoubleArray(0), DoubleArray(0))
        val (st, stBull) = if (settings.showSupertrend) computeSupertrend(candles, atrSt, settings.supertrendMult.coerceAtLeast(0.5)) else Pair(DoubleArray(0), BooleanArray(0))
        val (atrU, atrL) = if (settings.showAtrBands && needsAtr) computeAtrBands(candles, atr14, 1.5) else Pair(DoubleArray(0), DoubleArray(0))
        val rsi = if (settings.showRsi) computeRsi(candles, settings.rsiLength.coerceAtLeast(2)) else DoubleArray(0)
        val (mLine, mSig, mHist) = if (settings.showMacd) computeMacd(candles, 12, 26, 9) else Triple(DoubleArray(0), DoubleArray(0), DoubleArray(0))
        val (sK, sD) = if (settings.showStochastic) computeStochastic(candles, 14, 3, 3) else Pair(DoubleArray(0), DoubleArray(0))
        val customEmas = if (settings.showCustomEmas) {
            settings.customEmaLengths.distinct().filter { it >= 2 }.associateWith { computeEma(candles, it) }
        } else emptyMap()
        val sma = if (settings.showSma) computeSma(candles, settings.smaLength.coerceAtLeast(2)) else DoubleArray(0)

        return ComputedIndicators(
            vwap = vwap,
            bbUpper = bbU,
            bbMid = bbM,
            bbLower = bbL,
            supertrend = st,
            supertrendBull = stBull,
            atrUpper = atrU,
            atrLower = atrL,
            rsi14 = rsi,
            macdLine = mLine,
            macdSignal = mSig,
            macdHist = mHist,
            stochK = sK,
            stochD = sD,
            customEmas = customEmas,
            sma = sma
        )
    }

    private fun computeEma(candles: List<Candle>, period: Int): DoubleArray {
        val out = DoubleArray(candles.size)
        if (candles.isEmpty()) return out
        val k = 2.0 / (period + 1.0)
        var ema = candles[0].close
        out[0] = ema
        for (i in 1 until candles.size) {
            ema = candles[i].close * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }

    private fun computeSma(candles: List<Candle>, period: Int): DoubleArray {
        val out = DoubleArray(candles.size) { Double.NaN }
        var sum = 0.0
        for (i in candles.indices) {
            sum += candles[i].close
            if (i >= period) sum -= candles[i - period].close
            if (i >= period - 1) out[i] = sum / period
        }
        return out
    }

    private fun computeVwap(candles: List<Candle>): DoubleArray {
        val out = DoubleArray(candles.size)
        var curDay = Long.MIN_VALUE
        var cumPv = 0.0
        var cumVol = 0.0
        for (i in candles.indices) {
            val c = candles[i]
            val day = Instant.ofEpochMilli(c.openTimeMs).atOffset(ZoneOffset.UTC).toLocalDate().toEpochDay()
            if (day != curDay) {
                curDay = day
                cumPv = 0.0
                cumVol = 0.0
            }
            val typical = (c.high + c.low + c.close) / 3.0
            val v = c.volume.coerceAtLeast(1e-6)
            cumPv += typical * v
            cumVol += v
            out[i] = cumPv / cumVol
        }
        return out
    }

    private fun computeBollinger(candles: List<Candle>, period: Int, mult: Double): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val n = candles.size
        val upper = DoubleArray(n)
        val mid = DoubleArray(n)
        val lower = DoubleArray(n)
        var sum = 0.0
        for (i in 0 until n) {
            sum += candles[i].close
            if (i >= period) sum -= candles[i - period].close
            val len = min(i + 1, period)
            val sma = sum / len
            var varSum = 0.0
            for (j in max(0, i - period + 1)..i) {
                val d = candles[j].close - sma
                varSum += d * d
            }
            val std = sqrt(varSum / len)
            mid[i] = sma
            upper[i] = sma + mult * std
            lower[i] = sma - mult * std
        }
        return Triple(upper, mid, lower)
    }

    private fun computeAtr(candles: List<Candle>, period: Int): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n)
        if (n == 0) return out
        var prev = candles[0].high - candles[0].low
        out[0] = prev
        for (i in 1 until n) {
            val tr = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close))
            )
            prev = (prev * (period - 1) + tr) / period
            out[i] = prev
        }
        return out
    }

    private fun computeSupertrend(candles: List<Candle>, atr: DoubleArray, mult: Double): Pair<DoubleArray, BooleanArray> {
        val n = candles.size
        val st = DoubleArray(n)
        val bull = BooleanArray(n)
        if (n == 0) return st to bull

        var finalUpper = candles[0].high
        var finalLower = candles[0].low
        var isUp = true
        for (i in 0 until n) {
            val c = candles[i]
            val hl2 = (c.high + c.low) * 0.5
            val basicUpper = hl2 + mult * atr[i]
            val basicLower = hl2 - mult * atr[i]
            if (i == 0) {
                finalUpper = basicUpper
                finalLower = basicLower
                isUp = c.close >= hl2
            } else {
                val prevClose = candles[i - 1].close
                finalUpper = if (basicUpper < finalUpper || prevClose > finalUpper) basicUpper else finalUpper
                finalLower = if (basicLower > finalLower || prevClose < finalLower) basicLower else finalLower
                isUp = when {
                    isUp && c.close < finalLower -> false
                    !isUp && c.close > finalUpper -> true
                    else -> isUp
                }
            }
            bull[i] = isUp
            st[i] = if (isUp) finalLower else finalUpper
        }
        return st to bull
    }

    private fun computeAtrBands(candles: List<Candle>, atr: DoubleArray, mult: Double): Pair<DoubleArray, DoubleArray> {
        val n = candles.size
        val upper = DoubleArray(n)
        val lower = DoubleArray(n)
        val ema = DoubleArray(n)
        if (n == 0) return upper to lower
        val alpha = 2.0 / 21.0
        var prev = candles[0].close
        for (i in 0 until n) {
            prev = candles[i].close * alpha + prev * (1.0 - alpha)
            ema[i] = prev
            upper[i] = prev + atr[i] * mult
            lower[i] = prev - atr[i] * mult
        }
        return upper to lower
    }

    private fun computeRsi(candles: List<Candle>, period: Int): DoubleArray {
        val n = candles.size
        val out = DoubleArray(n) { 50.0 }
        if (n <= period) return out
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val diff = candles[i].close - candles[i - 1].close
            if (diff > 0) avgGain += diff else avgLoss += -diff
        }
        avgGain /= period
        avgLoss /= period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
        for (i in period + 1 until n) {
            val diff = candles[i].close - candles[i - 1].close
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
        }
        return out
    }

    private fun computeMacd(candles: List<Candle>, fast: Int, slow: Int, sig: Int): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val n = candles.size
        val macd = DoubleArray(n)
        val signal = DoubleArray(n)
        val hist = DoubleArray(n)
        if (n == 0) return Triple(macd, signal, hist)

        val aFast = 2.0 / (fast + 1.0)
        val aSlow = 2.0 / (slow + 1.0)
        val aSig = 2.0 / (sig + 1.0)
        var eFast = candles[0].close
        var eSlow = candles[0].close
        var eSig = 0.0

        for (i in 0 until n) {
            val cl = candles[i].close
            eFast = cl * aFast + eFast * (1.0 - aFast)
            eSlow = cl * aSlow + eSlow * (1.0 - aSlow)
            val m = eFast - eSlow
            eSig = if (i == 0) m else m * aSig + eSig * (1.0 - aSig)
            macd[i] = m
            signal[i] = eSig
            hist[i] = m - eSig
        }
        return Triple(macd, signal, hist)
    }

    private fun computeStochastic(candles: List<Candle>, kPeriod: Int, smoothK: Int, dPeriod: Int): Pair<DoubleArray, DoubleArray> {
        val n = candles.size
        val rawK = DoubleArray(n) { 50.0 }
        val k = DoubleArray(n) { 50.0 }
        val d = DoubleArray(n) { 50.0 }
        for (i in 0 until n) {
            val from = max(0, i - kPeriod + 1)
            var hi = Double.NEGATIVE_INFINITY
            var lo = Double.POSITIVE_INFINITY
            for (j in from..i) {
                if (candles[j].high > hi) hi = candles[j].high
                if (candles[j].low < lo) lo = candles[j].low
            }
            val span = hi - lo
            rawK[i] = if (span > 1e-8) ((candles[i].close - lo) / span) * 100.0 else 50.0
        }
        for (i in 0 until n) {
            val from = max(0, i - smoothK + 1)
            var s = 0.0
            for (j in from..i) s += rawK[j]
            k[i] = s / (i - from + 1)
        }
        for (i in 0 until n) {
            val from = max(0, i - dPeriod + 1)
            var s = 0.0
            for (j in from..i) s += k[j]
            d[i] = s / (i - from + 1)
        }
        return k to d
    }
}
