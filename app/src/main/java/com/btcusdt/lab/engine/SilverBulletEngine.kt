package com.btcusdt.lab.engine

import com.btcusdt.lab.model.*
import java.time.Instant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Signals use completed bars. Orders execute exclusively against the broker's minute archive. */
object SilverBulletEngine {
    private const val MINUTE = 60_000L
    private val windows = listOf("LONDON" to 3, "AM" to 10, "PM" to 14)

    private fun PackedMinuteArchive.at(ms: Long): Int =
        openMs.binarySearch(ms).let { if (it < 0) -it - 1 else it }

    internal data class Signal(
        val index: Int, val side: Int, val near: Double, val far: Double,
        val candleStop: Double, val structureStop: Double, val target: Double,
        val avgRange: Double, val body: Double, val sweep: Double, val shifted: Boolean
    )

    internal data class Window(
        val name: String, val zone: String, val start: Long, val end: Long,
        val weekend: Boolean, val signals: List<Signal>
    )
    internal data class MissingWindow(val name: String, val weekend: Boolean)
    class Prepared internal constructor(
        internal val archive: PackedMinuteArchive,
        internal val dates: SilverDates,
        internal val windows: List<Window>,
        internal val missing: List<MissingWindow>,
        internal val trends: TrendHistory
    )
    data class Evaluation(val result: SilverResult, val legs: List<RawTradeLeg>, val plans: List<ZonePlan>)

    private data class Bar(val open: Double, val high: Double, val low: Double, val close: Double)

    internal data class TrendBar(val closeMs: Long, val open: Int, val close: Int)

    internal class TrendSeries(val bars: List<TrendBar>, val emaByLength: Map<Int, DoubleArray>) {
        fun direction(atMs: Long, rule: String, length: Int, requireImmediateClose: Boolean): Int {
            val match = bars.binarySearchBy(atMs) { it.closeMs }
            val index = if (match >= 0) match else -match - 2
            if (index < 0) return 0
            val bar = bars[index]
            if (requireImmediateClose && bar.closeMs != atMs || atMs - bar.closeMs > 7 * 1440 * MINUTE) return 0
            if (rule == "BODY") return bar.close.compareTo(bar.open)
            val ema = emaByLength[length]?.get(index) ?: return 0
            return if (ema.isFinite()) bar.close.toDouble().compareTo(ema) else 0
        }
    }

    class TrendHistory internal constructor(private val series: Map<String, TrendSeries>) {
        internal fun direction(frame: String, atMs: Long, rule: String, length: Int): Int =
            series[frame]?.direction(atMs, rule, length, requireImmediateClose = frame == "H1" && rule == "BODY") ?: 0
    }

    suspend fun prepareTrends(
        archive: PackedMinuteArchive, frames: Collection<String>, emaLengths: Collection<Int>
    ): TrendHistory {
        val context = currentCoroutineContext()
        val series = frames.distinct().mapNotNull { frame ->
            val minutes = when (frame) {
                "H1" -> 60
                "H4" -> 240
                "D1" -> 1440
                else -> return@mapNotNull null
            }
            val duration = minutes * MINUTE
            val minimum = if (frame == "H1") minutes else minutes / 2
            val bars = ArrayList<TrendBar>()
            var first = 0
            while (first < archive.size) {
                context.ensureActive()
                // Reuse the UTC bucket alignment of the app's chart timeframes.
                val start = Math.floorDiv(archive.openMs[first], duration) * duration
                val closeMs = start + duration
                val next = archive.at(closeMs)
                // H4 and D1 can contain exchange breaks. Ignore empty buckets and
                // those with fewer than half their expected minutes.
                if (next - first >= minimum && closeMs <= archive.lastMs + MINUTE) {
                    bars.add(TrendBar(closeMs, archive.openCents[first], archive.closeCents[next - 1]))
                }
                first = next
            }
            val emaByLength = emaLengths.distinct().associateWith { length ->
                val values = DoubleArray(bars.size) { Double.NaN }
                if (bars.size >= length) {
                    var ema = bars.take(length).map { it.close }.average()
                    values[length - 1] = ema
                    val alpha = 2.0 / (length + 1)
                    for (i in length until bars.size) {
                        if (i % 4096 == 0) context.ensureActive()
                        ema += (bars[i].close - ema) * alpha
                        values[i] = ema
                    }
                }
                values
            }
            frame to TrendSeries(bars, emaByLength)
        }
        return TrendHistory(series.toMap())
    }

    suspend fun prepare(
        archive: PackedMinuteArchive, dates: SilverDates, frame: Int, reference: Int,
        trends: TrendHistory = TrendHistory(emptyMap())
    ): Prepared {
        val context = currentCoroutineContext()
        val scale = archive.priceScale.toDouble()
        val complete = ArrayList<Window>()
        val missing = ArrayList<MissingWindow>()
        val startMs = max(dates.startMs, archive.firstMs)
        val endMs = min(dates.endMs, archive.lastMs + MINUTE)
        if (startMs >= endMs) return Prepared(archive, dates, complete, missing, trends)
        var day = Instant.ofEpochMilli(startMs).atZone(SilverDates.zone).toLocalDate()
        val lastDay = Instant.ofEpochMilli(endMs - 1).atZone(SilverDates.zone).toLocalDate()

        while (day <= lastDay) {
            context.ensureActive()
            val weekend = day.dayOfWeek.value >= 6
            for ((windowIndex, pair) in windows.withIndex()) {
                val (name, hour) = pair
                val start = day.atTime(hour, 0).atZone(SilverDates.zone).toInstant().toEpochMilli()
                val end = start + 60 * MINUTE
                if (start < dates.startMs || end > dates.endMs) continue
                val referenceStart = start - reference * MINUTE
                val first = archive.at(referenceStart)
                val endIndex = archive.at(end)
                val startIndex = archive.at(start)
                // Require complete context before trading. A later gap only stops
                // further signals; it does not remove signals already observed.
                if (startIndex - first != reference || archive.openMs[first] != referenceStart) {
                    missing.add(MissingWindow(name, weekend))
                    continue
                }
                var refHigh = Double.NEGATIVE_INFINITY
                var refLow = Double.POSITIVE_INFINITY
                var rangeSum = 0.0
                for (i in first until startIndex) {
                    val high = archive.highCents[i] / scale
                    val low = archive.lowCents[i] / scale
                    refHigh = max(refHigh, high)
                    refLow = min(refLow, low)
                    rangeSum += high - low
                }
                // Scale the pre-window average M1 range to the signal duration.
                val average = rangeSum / reference * kotlin.math.sqrt(frame.toDouble())
                var afterLowSweep = 0.0
                var afterHighSweep = 0.0
                var lowSinceSweep = Double.POSITIVE_INFINITY
                var highSinceSweep = Double.NEGATIVE_INFINITY
                val bars = ArrayList<Bar>(60 / frame)
                val signals = ArrayList<Signal>()
                var expected = start
                for (i in startIndex until endIndex step frame) {
                    val closeIndex = i + frame - 1
                    if (closeIndex >= endIndex || archive.openMs[i] != expected ||
                        archive.openMs[closeIndex] != expected + (frame - 1) * MINUTE) break
                    expected += frame * MINUTE
                    var high = Double.NEGATIVE_INFINITY
                    var low = Double.POSITIVE_INFINITY
                    for (j in i..closeIndex) {
                        high = max(high, archive.highCents[j] / scale)
                        low = min(low, archive.lowCents[j] / scale)
                    }
                    val bar = Bar(archive.openCents[i] / scale,
                        high, low, archive.closeCents[closeIndex] / scale)
                    // A sweep must precede the displacement candle. Use only values
                    // known at the close of the first candle of the three-bar pattern.
                    val count = bars.size
                    if (count >= 2 && average > 0) {
                        val a = bars[count - 2]
                        val b = bars[count - 1]
                        val older = bars.getOrNull(count - 3)
                        val side = when {
                            bar.low > a.high && b.close > b.open -> 1
                            bar.high < a.low && b.close < b.open -> -1
                            else -> 0
                        }
                        if (side != 0) {
                            val buy = side > 0
                            val sweep = if (buy) afterLowSweep else afterHighSweep
                            val shiftLevel = if (buy) max(a.high, older?.high ?: a.high) else min(a.low, older?.low ?: a.low)
                            val shifted = if (buy) b.close > shiftLevel else b.close < shiftLevel
                            val candleStop = if (buy) min(a.low, b.low) else max(a.high, b.high)
                            val structure = if (buy) min(candleStop, lowSinceSweep) else max(candleStop, highSinceSweep)
                            signals.add(Signal(closeIndex + 1, side,
                                if (buy) bar.low else bar.high, if (buy) a.high else a.low,
                                candleStop, structure, if (buy) refHigh else refLow,
                                average, (b.close - b.open) * side, sweep, shifted))
                        }
                    }
                    // At the next candidate, the current previous bar is its first candle.
                    if (count > 0) {
                        val previous = bars.last()
                        afterLowSweep = max(afterLowSweep, refLow - previous.low)
                        afterHighSweep = max(afterHighSweep, previous.high - refHigh)
                        if (afterLowSweep > 0) lowSinceSweep = min(lowSinceSweep, previous.low)
                        if (afterHighSweep > 0) highSinceSweep = max(highSinceSweep, previous.high)
                    }
                    bars.add(bar)
                }
                if (expected != end) missing.add(MissingWindow(name, weekend))
                if (expected > start) complete.add(Window(name, "ABC"[windowIndex].toString(), start, end, weekend, signals))
            }
            day = day.plusDays(1)
        }
        return Prepared(archive, dates, complete, missing, trends)
    }

    private class Totals {
        private var value = SilverMetrics()
        private var peak = 0.0
        private var streak = 0
        fun add(pnl: Double, exit: String) {
            val decisive = exit == "TP" || exit == "SL"
            val isWin = decisive && pnl > 0
            val isLoss = decisive && !isWin
            if (isWin) streak = 0
            if (isLoss) streak++
            val net = value.net + pnl
            peak = max(peak, net)
            value = SilverMetrics(
                value.count + 1, value.wins + if (isWin) 1 else 0, value.losses + if (isLoss) 1 else 0,
                net, value.reportedNet + if (exit == "BE") 0.0 else pnl,
                value.grossProfit + max(0.0, pnl), value.grossLoss + max(0.0, -pnl),
                max(value.drawdown, peak - net), max(value.losingStreak, streak)
            )
        }
        fun snapshot() = value
    }

    suspend fun evaluate(prepared: Prepared, preset: SilverPreset, details: Boolean = false): Evaluation {
        val context = currentCoroutineContext()
        val a = prepared.archive
        val dates = prepared.dates
        val scale = a.priceScale.toDouble()
        val all = Totals()
        val training = Totals()
        val validation = Totals()
        val holdout = Totals()
        val legs = ArrayList<RawTradeLeg>()
        val plans = ArrayList<ZonePlan>()
        val chosenWindow = preset[SilverAxis.WINDOW]
        val weekdays = preset[SilverAxis.DAYS] == "WEEKDAYS"
        fun selected(name: String, weekend: Boolean) =
            (chosenWindow == "ALL" || chosenWindow == name) && !(weekdays && weekend)
        val setup = preset[SilverAxis.SETUP]
        val direction = preset[SilverAxis.SIDE]
        val trendFrame = preset[SilverAxis.BIAS]
        val trendRule = preset[SilverAxis.TREND_RULE]
        val trendLength = preset.integer(SilverAxis.TREND_LENGTH)
        val minBody = preset.number(SilverAxis.BODY)
        val minGap = preset.number(SilverAxis.GAP)
        val minSweep = preset.number(SilverAxis.SWEEP)
        val depth = preset.number(SilverAxis.DEPTH)
        val gapStop = preset[SilverAxis.STOP] == "GAP"
        val buffer = preset.number(SilverAxis.BUFFER)
        val fixed = preset[SilverAxis.TARGET] == "FIXED"
        val multiple = preset.number(SilverAxis.RR)
        val ttl = preset.integer(SilverAxis.TTL) * MINUTE
        val hold = preset.integer(SilverAxis.HOLD) * MINUTE
        val limit = preset.integer(SilverAxis.ENTRIES)
        val firstOnly = preset[SilverAxis.FIRST] == "FIRST"
        val breakeven = preset.number(SilverAxis.BE)
        val spread = preset.spread
        val slippage = preset.number(SilverAxis.SLIP)
        val commission = preset.number(SilverAxis.COMMISSION) / 100
        val archiveEnd = a.at(dates.endMs)
        var activeUntil = 0
        var openCount = 0
        var eligible = 0

        for (window in prepared.windows) {
            context.ensureActive()
            if (!selected(window.name, window.weekend)) continue
            eligible++
            // All supported HTF boundaries fall on the hour. No new HTF bar
            // closes during the portion of this window in which an order can fill.
            val trend = if (trendFrame == "OFF") 0 else
                prepared.trends.direction(trendFrame, window.start, trendRule, trendLength)
            if (trendFrame != "OFF" && trend == 0) continue
            var fills = 0
            var nextIndex = activeUntil
            for (signal in window.signals) {
                if (fills >= limit) break
                if (signal.index < nextIndex || signal.index >= archiveEnd) continue
                val side = signal.side
                val buy = side > 0
                if ((direction == "LONG" && !buy) || (direction == "SHORT" && buy)) continue
                if (trendFrame != "OFF" && trend != side) continue
                if (signal.body < minBody * signal.avgRange || kotlin.math.abs(signal.near - signal.far) < minGap * signal.avgRange) continue
                if (setup != "FVG" && (signal.sweep <= 0 || signal.sweep < minSweep * signal.avgRange)) continue
                if (setup == "SHIFT" && !signal.shifted) continue

                val level = signal.near + depth * (signal.far - signal.near)
                // Historical M1 is bid. Long limits fill on ask, short stops/targets execute on ask.
                val entry = level + if (buy) spread else 0.0
                val stop = (if (gapStop) signal.candleStop else signal.structureStop) -
                    buffer * signal.avgRange * side + if (buy) 0.0 else spread
                val risk = (entry - stop) * side
                if (stop <= 0 || risk <= 0) continue
                val target = if (fixed) entry + side * risk * multiple else signal.target + if (buy) 0.0 else spread
                if (target <= 0 || (target - entry) * side + 1e-9 < risk * multiple) continue
                val rawQty = preset.risk / risk
                val qty = if (preset.quantityStep > 0) floor(rawQty / preset.quantityStep) * preset.quantityStep else rawQty
                if (qty <= 0 || !qty.isFinite()) continue

                val signalMs = a.openMs[signal.index - 1] + MINUTE
                val expire = min(window.end, signalMs + ttl)
                var i = signal.index
                var expected = signalMs
                while (i < archiveEnd && a.openMs[i] < expire && a.openMs[i] == expected) {
                    val touched = if (buy) a.lowCents[i] / scale + spread <= entry else a.highCents[i] / scale >= entry
                    if (touched) break
                    i++
                    expected += MINUTE
                }
                val id = "SB-${preset.symbol.mt5Symbol}-${signalMs}-${window.zone}"
                if (i >= archiveEnd || a.openMs[i] >= expire || a.openMs[i] != expected) {
                    val pendingEnd = min(expire, expected)
                    if (details && signalMs < pendingEnd) plans.add(ZonePlan(id, window.start, "SB", signalMs, pendingEnd, entry, stop, stop, target))
                    nextIndex = i
                    if (firstOnly) break
                    continue
                }

                val fill = i
                val fillMs = a.openMs[fill]
                val timeExit = fillMs + hold
                var currentStop = stop
                var exit = ""
                var price = entry
                var minPrice = entry
                var maxPrice = entry
                fills++

                while (i < archiveEnd) {
                    val quoteOffset = if (buy) 0.0 else spread
                    val open = a.openCents[i] / scale + quoteOffset
                    val low = a.lowCents[i] / scale + quoteOffset
                    val high = a.highCents[i] / scale + quoteOffset
                    if (a.openMs[i] >= timeExit) {
                        exit = "TIME"
                        price = open - side * slippage
                        break
                    }
                    val hitStop = if (buy) low <= currentStop else high >= currentStop
                    val hitTarget = if (buy) high >= target else low <= target
                    if (hitStop) {
                        exit = if (currentStop == entry) "BE" else "SL"
                        val adverse = if (buy) min(currentStop, open) else max(currentStop, open)
                        price = adverse - side * slippage
                        break
                    }
                    // Entry-minute favorable extremes may have printed before the fill.
                    if (i > fill && hitTarget) {
                        exit = "TP"
                        price = target
                        break
                    }
                    if (i > fill) {
                        maxPrice = max(maxPrice, high)
                        minPrice = min(minPrice, low)
                        if (breakeven > 0 && (if (buy) high - entry else entry - low) >= breakeven * risk) {
                            currentStop = entry
                        }
                    }
                    i++
                }

                val exitMs = if (exit.isNotEmpty()) a.openMs[i] else null
                val pnl = exitMs?.let { (price - entry) * side * qty - (entry + price) * qty * commission }
                if (exitMs != null && pnl != null) {
                    all.add(pnl, exit)
                    when {
                        exitMs < dates.validationMs -> training.add(pnl, exit)
                        exitMs < dates.holdoutMs -> validation.add(pnl, exit)
                        else -> holdout.add(pnl, exit)
                    }
                } else openCount++

                if (details) {
                    minPrice = min(minPrice, price)
                    maxPrice = max(maxPrice, price)
                    val mfe = if (buy) maxPrice - entry else entry - minPrice
                    val mae = if (buy) entry - minPrice else maxPrice - entry
                    legs.add(RawTradeLeg(id, fillMs, entry, side * qty, exitMs, exitMs?.let { price }, exitMs?.let { "X-$id" },
                        exit.ifBlank { null }, pnl, mfe, mae, maxPrice, minPrice, stop, target))
                    plans.add(ZonePlan(id, window.start, "SB", signalMs, exitMs ?: a.openMs[archiveEnd - 1] + MINUTE,
                        entry, currentStop, stop, target))
                }
                activeUntil = i + 1
                nextIndex = activeUntil
                if (firstOnly) break
            }
        }
        return Evaluation(SilverResult(preset, all.snapshot(), training.snapshot(), validation.snapshot(), holdout.snapshot(),
            openCount, eligible, prepared.missing.count { selected(it.name, it.weekend) }), legs, plans)
    }
}
