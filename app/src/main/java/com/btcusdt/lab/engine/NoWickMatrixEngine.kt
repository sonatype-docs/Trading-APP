package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.ForwardCalendarDay
import com.btcusdt.lab.model.ForwardCalendarMonth
import com.btcusdt.lab.model.ForwardStrategyReport
import com.btcusdt.lab.model.ForwardTestResult
import com.btcusdt.lab.model.JournalEdgeComponents
import com.btcusdt.lab.model.JournalEdgeScore
import com.btcusdt.lab.model.MatrixHourRow
import com.btcusdt.lab.model.MatrixMonthRow
import com.btcusdt.lab.model.NoWickCandidateResult
import com.btcusdt.lab.model.NoWickPeriodMetrics
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickRiskAudit
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.ParameterStabilityRow
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

data class StagedMatrixOutput(
    val candidates: List<NoWickCandidateResult>,
    val stability: List<ParameterStabilityRow>,
    val combined: List<CombinedPresetResult>
)

/**
 * Full 16-parameter Staged Walk-Forward No-Wick Matrix Engine
 * aligned with strategies/No-Wick-Retest-Backtest.pine, dist/no-wick-matrix-core.mjs,
 * and scripts/build-no-wick-ensemble.mjs (including Single & Independent Combined ensembles).
 */
object NoWickMatrixEngine {

    private val IST_ZONE = ZoneId.of("Asia/Kolkata")
    private const val MIN_TICK = 0.01

    private data class UntappedLevel(
        val id: Long,
        val price: Double,
        val direction: Int,
        var stop: Double?,
        var target: Double?,
        val originIdx: Int
    )

    private data class OpenNoWickPos(
        val entryMs: Long,
        val entryIdx: Int,
        val direction: Int,
        val entryPrice: Double,
        val stopPrice: Double,
        val targetPrice: Double,
        val qty: Double,
        var beLocked: Boolean = false
    )

    data class ClosedNoWickTrade(
        val presetId: String,
        val entryMs: Long,
        val exitMs: Long,
        val entryPrice: Double,
        val exitPrice: Double,
        val qty: Double,
        val direction: Int,
        val pnl: Double,
        val brokerPnl: Double,
        val outcome: String, // TP, BE, SL
        val worstAdverseWhileOpen: Double,
        val stopPrice: Double = 0.0,
        val targetPrice: Double = 0.0
    )

    private class PreparedStepSeries(
        val stepMinutes: Int,
        val openMs: LongArray,
        val open: DoubleArray,
        val high: DoubleArray,
        val low: DoubleArray,
        val close: DoubleArray,
        val startDayKey: IntArray,
        val startMinIst: ShortArray,
        val startDow: ByteArray,
        val closeDayKey: IntArray,
        val closeMinIst: ShortArray,
        val closeDow: ByteArray,
        val endMinus1MinIst: ShortArray,
        val endMinus1Dow: ByteArray
    ) {
        val size: Int get() = openMs.size
        private val emaCache = ConcurrentHashMap<Int, DoubleArray>()
        private val minuteEmaCache = ConcurrentHashMap<Int, DoubleArray>()
        private val atrCache = ConcurrentHashMap<Int, DoubleArray>()

        private fun evictIfHuge(map: ConcurrentHashMap<Int, DoubleArray>) {
            if (size > 1_000_000 && map.size >= 2) {
                map.clear()
            }
        }

        fun getEma(len: Int): DoubleArray {
            val safeLen = len.coerceAtLeast(2)
            emaCache[safeLen]?.let { return it }
            evictIfHuge(emaCache)
            return emaCache.getOrPut(safeLen) { emaArray(close, safeLen) }
        }

        /**
         * Exact `request.security(..., "1", ta.ema(close, len))` equivalent when [minuteArchive]
         * is loaded: walks the 2.63M 1m closes with O(1) extra memory and samples at each chart bar close.
         */
        fun getMinuteEma(len: Int, minuteArchive: PackedMinuteArchive?): DoubleArray {
            if (stepMinutes == 1 || minuteArchive == null || minuteArchive.size < 40) return getEma(len)
            val safeLen = len.coerceAtLeast(2)
            minuteEmaCache[safeLen]?.let { return it }
            evictIfHuge(minuteEmaCache)
            return minuteEmaCache.getOrPut(safeLen) {
                sampleMinuteEmaAtBars(minuteArchive, openMs, stepMinutes, safeLen)
            }
        }

        fun getAtr(len: Int): DoubleArray {
            val safeLen = len.coerceAtLeast(2)
            atrCache[safeLen]?.let { return it }
            evictIfHuge(atrCache)
            return atrCache.getOrPut(safeLen) { atrArray(high, low, close, safeLen) }
        }

        fun indexAtOrBefore(targetMs: Long): Int {
            if (openMs.isEmpty()) return -1
            var lo = 0
            var hi = openMs.lastIndex
            var ans = 0
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (openMs[mid] <= targetMs) {
                    ans = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            return ans
        }

        companion object {
            fun fromBars(bars: List<Candle>, stepMinutes: Int): PreparedStepSeries {
                val n = bars.size
                val openMs = LongArray(n)
                val open = DoubleArray(n)
                val high = DoubleArray(n)
                val low = DoubleArray(n)
                val close = DoubleArray(n)
                val startDay = IntArray(n)
                val startMin = ShortArray(n)
                val startDow = ByteArray(n)
                val closeDay = IntArray(n)
                val closeMin = ShortArray(n)
                val closeDow = ByteArray(n)
                val endM1Min = ShortArray(n)
                val endM1Dow = ByteArray(n)

                val stepMs = stepMinutes.coerceAtLeast(1) * 60_000L
                val istOffsetMs = 19_800_000L
                val dayMs = 86_400_000L
                for (i in 0 until n) {
                    val b = bars[i]
                    val t = b.openTimeMs
                    openMs[i] = t
                    open[i] = b.open
                    high[i] = b.high
                    low[i] = b.low
                    close[i] = b.close

                    val ts = t + istOffsetMs
                    val sd = Math.floorDiv(ts, dayMs).toInt()
                    startDay[i] = sd
                    startMin[i] = (Math.floorMod(ts, dayMs) / 60_000L).toInt().toShort()
                    startDow[i] = (Math.floorMod(sd.toLong() + 4L, 7L).toInt() + 1).toByte()

                    val tc = t + stepMs + istOffsetMs
                    val cd = Math.floorDiv(tc, dayMs).toInt()
                    closeDay[i] = cd
                    closeMin[i] = (Math.floorMod(tc, dayMs) / 60_000L).toInt().toShort()
                    closeDow[i] = (Math.floorMod(cd.toLong() + 4L, 7L).toInt() + 1).toByte()

                    val tm1 = t + stepMs - 1L + istOffsetMs
                    val m1d = Math.floorDiv(tm1, dayMs)
                    endM1Min[i] = (Math.floorMod(tm1, dayMs) / 60_000L).toInt().toShort()
                    endM1Dow[i] = (Math.floorMod(m1d + 4L, 7L).toInt() + 1).toByte()
                }
                return PreparedStepSeries(
                    stepMinutes = stepMinutes,
                    openMs = openMs,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    startDayKey = startDay,
                    startMinIst = startMin,
                    startDow = startDow,
                    closeDayKey = closeDay,
                    closeMinIst = closeMin,
                    closeDow = closeDow,
                    endMinus1MinIst = endM1Min,
                    endMinus1Dow = endM1Dow
                )
            }

            fun fromPackedMinutes(
                archive: PackedMinuteArchive,
                stepMinutes: Int,
                maxMinutes: Int = archive.size
            ): PreparedStepSeries {
                val safeStep = stepMinutes.coerceAtLeast(1)
                val bucketMs = safeStep * 60_000L
                val totalMin = min(archive.size, maxMinutes.coerceAtLeast(0))
                if (totalMin == 0) return fromBars(emptyList(), safeStep)

                val estBars = if (safeStep == 1) totalMin else (totalMin / safeStep) + 16
                var cap = estBars
                var openMs = LongArray(cap)
                var open = DoubleArray(cap)
                var high = DoubleArray(cap)
                var low = DoubleArray(cap)
                var close = DoubleArray(cap)
                var n = 0

                var curBucket = Long.MIN_VALUE
                var o = 0.0
                var h = Double.NEGATIVE_INFINITY
                var l = Double.POSITIVE_INFINITY
                var c = 0.0

                for (i in 0 until totalMin) {
                    val t = archive.openMs[i]
                    val b = (t / bucketMs) * bucketMs
                    val bo = archive.openCents[i] / archive.priceScale.toDouble()
                    val bh = archive.highCents[i] / archive.priceScale.toDouble()
                    val bl = archive.lowCents[i] / archive.priceScale.toDouble()
                    val bc = archive.closeCents[i] / archive.priceScale.toDouble()
                    if (b != curBucket) {
                        if (curBucket != Long.MIN_VALUE) {
                            if (n == cap) {
                                cap = cap + cap / 4 + 16
                                openMs = openMs.copyOf(cap)
                                open = open.copyOf(cap)
                                high = high.copyOf(cap)
                                low = low.copyOf(cap)
                                close = close.copyOf(cap)
                            }
                            openMs[n] = curBucket
                            open[n] = o
                            high[n] = h
                            low[n] = l
                            close[n] = c
                            n++
                        }
                        curBucket = b
                        o = bo
                        h = bh
                        l = bl
                        c = bc
                    } else {
                        if (bh > h) h = bh
                        if (bl < l) l = bl
                        c = bc
                    }
                }
                if (curBucket != Long.MIN_VALUE) {
                    if (n == cap) {
                        cap++
                        openMs = openMs.copyOf(cap)
                        open = open.copyOf(cap)
                        high = high.copyOf(cap)
                        low = low.copyOf(cap)
                        close = close.copyOf(cap)
                    }
                    openMs[n] = curBucket
                    open[n] = o
                    high[n] = h
                    low[n] = l
                    close[n] = c
                    n++
                }

                if (n != openMs.size) {
                    openMs = openMs.copyOf(n)
                    open = open.copyOf(n)
                    high = high.copyOf(n)
                    low = low.copyOf(n)
                    close = close.copyOf(n)
                }

                val startDay = IntArray(n)
                val startMin = ShortArray(n)
                val startDow = ByteArray(n)
                val closeDay = IntArray(n)
                val closeMin = ShortArray(n)
                val closeDow = ByteArray(n)
                val endM1Min = ShortArray(n)
                val endM1Dow = ByteArray(n)
                val istOffsetMs = 19_800_000L
                val dayMs = 86_400_000L
                for (i in 0 until n) {
                    val t = openMs[i]
                    val ts = t + istOffsetMs
                    val sd = Math.floorDiv(ts, dayMs).toInt()
                    startDay[i] = sd
                    startMin[i] = (Math.floorMod(ts, dayMs) / 60_000L).toInt().toShort()
                    startDow[i] = (Math.floorMod(sd.toLong() + 4L, 7L).toInt() + 1).toByte()

                    val tc = t + bucketMs + istOffsetMs
                    val cd = Math.floorDiv(tc, dayMs).toInt()
                    closeDay[i] = cd
                    closeMin[i] = (Math.floorMod(tc, dayMs) / 60_000L).toInt().toShort()
                    closeDow[i] = (Math.floorMod(cd.toLong() + 4L, 7L).toInt() + 1).toByte()

                    val tm1 = t + bucketMs - 1L + istOffsetMs
                    val m1d = Math.floorDiv(tm1, dayMs)
                    endM1Min[i] = (Math.floorMod(tm1, dayMs) / 60_000L).toInt().toShort()
                    endM1Dow[i] = (Math.floorMod(m1d + 4L, 7L).toInt() + 1).toByte()
                }
                return PreparedStepSeries(
                    stepMinutes = safeStep,
                    openMs = openMs,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    startDayKey = startDay,
                    startMinIst = startMin,
                    startDow = startDow,
                    closeDayKey = closeDay,
                    closeMinIst = closeMin,
                    closeDow = closeDow,
                    endMinus1MinIst = endM1Min,
                    endMinus1Dow = endM1Dow
                )
            }
        }
    }

    private fun roundTick(v: Double): Double = round(v * 100.0) / 100.0

    private fun parseInts(raw: String, fallback: List<Int>): List<Int> =
        raw.split(',').mapNotNull { it.trim().toIntOrNull() }.distinct().ifEmpty { fallback }

    private fun parseDoubles(raw: String, fallback: List<Double>): List<Double> =
        raw.split(',').mapNotNull { it.trim().toDoubleOrNull() }.distinct().ifEmpty { fallback }

    private fun parseStrings(raw: String, fallback: List<String>): List<String> =
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { fallback }

    private fun parseBools(raw: String, fallback: List<Boolean>): List<Boolean> =
        raw.split(',').mapNotNull {
            when (it.trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
        }.distinct().ifEmpty { fallback }

    private fun parseEmaPairs(raw: String): List<Pair<Int, Int>> =
        raw.split(',').mapNotNull { token ->
            val parts = token.trim().split('/')
            if (parts.size == 2) {
                val f = parts[0].trim().toIntOrNull()
                val s = parts[1].trim().toIntOrNull()
                if (f != null && s != null && f < s) f to s else null
            } else null
        }.distinct().ifEmpty { listOf(9 to 21, 20 to 50, 50 to 100) }

    fun generateCandidates(cfg: NoWickSearchConfig): List<NoWickPresetParams> {
        val timeframes = parseInts(cfg.timeframesRange, listOf(3, 5, 15, 30))
        val caps = parseInts(cfg.capsRange, listOf(3, 4, 5))
        val rrs = parseDoubles(cfg.rrRange, listOf(1.0, 1.5, 2.0, 2.5, 3.0))
        val stops = parseDoubles(cfg.stopsRange, listOf(0.75, 1.0, 1.5, 2.0))
        val atrs = parseInts(cfg.atrRange, listOf(7, 14, 21))
        val bes = parseDoubles(cfg.beRange, listOf(0.0, 1.0, 1.5, 2.0))
        val activeSlots = cfg.parsedTradingSlots().ifEmpty {
            listOf(cfg.allowedFrom.coerceIn(0, 23) to cfg.allowedTo.coerceIn(0, 24))
        }
        fun slotSpan(slot: Pair<Int, Int>): Int =
            (if (slot.second > slot.first) slot.second - slot.first else (24 - slot.first) + slot.second).coerceIn(1, 24)
        val maxSpan = activeSlots.maxOf { slotSpan(it) }.coerceIn(1, 24)
        val rawWindows = parseInts(cfg.windowsRange, listOf(2, 3, 4, 6, 9, 15)).distinct()
        val modes = parseStrings(cfg.modesRange, listOf("Tap level", "Retest candle close"))
        val filters = parseStrings(cfg.filtersRange, listOf("both", "chart", "minute", "none"))
        val dirs = parseInts(cfg.directionRange, listOf(100, 200, 300))
        val emaPairs = parseEmaPairs(cfg.emaPairsRange)
        val levelsList = parseInts(cfg.levelsRange, listOf(1, 3, 5))
        val wicks = parseInts(cfg.wickTicksRange, listOf(0, 1, 3))
        val daysList = parseStrings(cfg.daysRange, listOf("23456"))
        val levelsOnlyList = parseBools(cfg.levelsInSessionRange, listOf(false, true))
        val priceSideList = parseBools(cfg.priceSideRange, listOf(false, true))

        val budget = cfg.budget.coerceIn(1, 50_000)
        val out = ArrayList<NoWickPresetParams>(budget)
        val seen = HashSet<String>(budget * 2)
        var seedState = cfg.seed.toLong() and 0xFFFFFFFFL

        fun nextRand(): Double {
            seedState = (seedState * 1664525L + 1013904223L) and 0xFFFFFFFFL
            return seedState.toDouble() / 4294967296.0
        }

        fun <T> pick(list: List<T>): T = list[(nextRand() * list.size).toInt().coerceIn(0, list.lastIndex)]

        fun addIfUnique(
            step: Int, mode: String, startH: Int, endH: Int, cap: Int, rr: Double, stop: Double,
            atr: Int, be: Double, filter: String, dir: Int, ema: Pair<Int, Int>,
            lvl: Int, wick: Int, days: String, lvlOnly: Boolean, pSide: Boolean
        ) {
            val key = "$step|$mode|$startH|$endH|$cap|$rr|$stop|$atr|$be|$filter|$dir|${ema.first}/${ema.second}|$lvl|$wick|$days|$lvlOnly|$pSide"
            if (seen.add(key)) {
                val id = "NW%03d".format(out.size + 1)
                out.add(
                    NoWickPresetParams(
                        id = id, step = step, mode = mode, startHour = startH, endHour = endH,
                        cap = cap, rr = rr, stopAtr = stop, atrLen = atr, beR = be, filter = filter,
                        directionEma = dir, fastEma = ema.first, slowEma = ema.second,
                        levels = lvl, wickTicks = wick, days = days, levelsOnly = lvlOnly, priceSide = pSide
                    )
                )
            }
        }

        // If the entire Cartesian space fits inside the budget, enumerate ALL combinations deterministically
        if (cfg.theoreticalCombinations() <= budget.toLong()) {
            for (step in timeframes) {
                for (mode in modes) {
                    for (slot in activeSlots) {
                        val span = slotSpan(slot)
                        val windowsForSlot: List<Pair<Int, Int>> = if (cfg.exactHoursOnly) {
                            listOf(slot.first to slot.second)
                        } else {
                            val slotWins = rawWindows.filter { it in 1..span }.ifEmpty { listOf(span) }
                            slotWins.map { w ->
                                val sH = slot.first % 24
                                val eRaw = sH + w
                                val eH = if (slot.second == 24 && eRaw == 24) 24 else eRaw % 24
                                sH to eH
                            }.distinct()
                        }
                        for ((sH, eH) in windowsForSlot) {
                            for (cap in caps) {
                                for (rr in rrs) {
                                    for (stop in stops) {
                                        for (atr in atrs) {
                                            for (be in bes) {
                                                for (filter in filters) {
                                                    for (dir in dirs) {
                                                        for (ema in emaPairs) {
                                                            for (lvl in levelsList) {
                                                                for (wick in wicks) {
                                                                    for (days in daysList) {
                                                                        for (lvlOnly in levelsOnlyList) {
                                                                            for (pSide in priceSideList) {
                                                                                if (out.size >= budget) return out
                                                                                addIfUnique(
                                                                                    step = step, mode = mode, startH = sH, endH = eH,
                                                                                    cap = cap, rr = rr, stop = stop, atr = atr, be = be,
                                                                                    filter = filter, dir = dir, ema = ema, lvl = lvl,
                                                                                    wick = wick, days = days, lvlOnly = lvlOnly, pSide = pSide
                                                                                )
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return out
        }

        // Anchor configs first (matching no-wick-matrix-core.mjs)
        for (step in timeframes) {
            for (mode in modes) {
                for (slot in activeSlots) {
                    if (out.size >= budget) break
                    addIfUnique(
                        step = step, mode = mode, startH = slot.first, endH = slot.second,
                        cap = if (4 in caps) 4 else caps.first(),
                        rr = if (2.0 in rrs) 2.0 else rrs.first(),
                        stop = if (1.0 in stops) 1.0 else stops.first(),
                        atr = atrs.first(),
                        be = if (1.5 in bes) 1.5 else bes.first(),
                        filter = filters.first(), dir = dirs.first(), ema = emaPairs.first(),
                        lvl = levelsList.first(), wick = wicks.first(), days = daysList.first(),
                        lvlOnly = levelsOnlyList.first(), pSide = priceSideList.first()
                    )
                }
            }
        }

        var attempts = 0
        val maxAttempts = budget * 40
        while (out.size < budget && attempts < maxAttempts) {
            attempts++
            val slot = pick(activeSlots)
            val span = slotSpan(slot)
            val (startH, endH) = if (cfg.exactHoursOnly) {
                slot.first to slot.second
            } else {
                val slotWins = rawWindows.filter { it in 1..span }.ifEmpty { listOf(span) }
                val w = pick(slotWins)
                val startOffsetMax = (span - w).coerceAtLeast(0)
                val offset = (nextRand() * (startOffsetMax + 1)).toInt().coerceIn(0, startOffsetMax)
                val sH = (slot.first + offset) % 24
                val eRaw = sH + w
                val eH = if (slot.second == 24 && eRaw == 24) 24 else eRaw % 24
                sH to eH
            }
            addIfUnique(
                step = pick(timeframes), mode = pick(modes), startH = startH, endH = endH,
                cap = pick(caps), rr = pick(rrs), stop = pick(stops), atr = pick(atrs),
                be = pick(bes), filter = pick(filters), dir = pick(dirs), ema = pick(emaPairs),
                lvl = pick(levelsList), wick = pick(wicks), days = pick(daysList),
                lvlOnly = pick(levelsOnlyList), pSide = pick(priceSideList)
            )
        }
        return out
    }

    private fun mergeBaseSeries(candles1H: List<Candle>, intradaySeed: List<Candle>): List<Candle> {
        return if (candles1H.size >= 80) {
            if (intradaySeed.isEmpty()) {
                candles1H
            } else {
                val seed1H = if ((intradaySeed.firstOrNull()?.minutesCovered ?: 60) < 60) {
                    aggregate(intradaySeed, 60)
                } else {
                    intradaySeed
                }
                val lastArchiveMs = candles1H.last().openTimeMs
                val map = LinkedHashMap<Long, Candle>(candles1H.size + seed1H.size)
                for (c in candles1H) map[c.openTimeMs] = c
                for (c in seed1H) {
                    if (c.openTimeMs >= lastArchiveMs) map[c.openTimeMs] = c
                }
                map.values.sortedBy { it.openTimeMs }
            }
        } else {
            intradaySeed
        }
    }

    private fun resolveBarsForStep(
        step: Int,
        fallbackBars: List<Candle>,
        barsByStep: Map<Int, List<Candle>>,
        aggCache: ConcurrentHashMap<Int, List<Candle>>
    ): List<Candle> {
        return aggCache.getOrPut(step) {
            val direct = barsByStep[step]
            if (!direct.isNullOrEmpty()) return@getOrPut direct

            // Aggregate from the finest available divisible archive (e.g. 5m -> 10m/15m/30m, 1m -> any step)
            val finer = barsByStep.entries
                .filter { (k, v) -> k in 1 until step && step % k == 0 && v.isNotEmpty() }
                .maxByOrNull { it.key }
            if (finer != null) {
                return@getOrPut aggregate(finer.value, step)
            }

            // Fallback to coarser base if sub-hourly isn't available yet
            val baseStep = fallbackBars.firstOrNull()?.minutesCovered?.coerceAtLeast(1) ?: 60
            if (step <= baseStep) fallbackBars else aggregate(fallbackBars, step)
        }
    }

    suspend fun runStagedSweep(
        candles1H: List<Candle>,
        cfg: NoWickSearchConfig,
        intradaySeed: List<Candle> = emptyList(),
        barsByStep: Map<Int, List<Candle>> = emptyMap(),
        minuteArchive: PackedMinuteArchive? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): StagedMatrixOutput = coroutineScope {
        val baseBars = mergeBaseSeries(candles1H, intradaySeed)
        val hasMin = minuteArchive != null && minuteArchive.size >= 40
        val longestArchiveSize = maxOf(
            minuteArchive?.size ?: 0,
            barsByStep.values.maxOfOrNull { it.size } ?: 0,
            baseBars.size
        )
        if (longestArchiveSize < 40) return@coroutineScope StagedMatrixOutput(emptyList(), emptyList(), emptyList())

        val rawCandidates = generateCandidates(cfg)
        val total = rawCandidates.size.coerceAtLeast(1)
        val aggBarsCache = ConcurrentHashMap<Int, List<Candle>>()

        fun buildPrepared(step: Int, maxMinutes: Int = Int.MAX_VALUE): PreparedStepSeries {
            return if (hasMin) {
                PreparedStepSeries.fromPackedMinutes(minuteArchive!!, step, maxMinutes)
            } else {
                val resolved = resolveBarsForStep(step, baseBars, barsByStep, aggBarsCache)
                val effStep = resolved.firstOrNull()?.minutesCovered?.coerceAtLeast(1) ?: step
                PreparedStepSeries.fromBars(resolved, effStep)
            }
        }

        val uniqueSteps = rawCandidates.map { it.step }.distinct()
        onProgress(0.05f, "Screening $total variants across ${uniqueSteps.joinToString("/") { "${it}m" }}…")

        val firstMs = if (hasMin) minuteArchive!!.firstMs else ((barsByStep.values + listOf(baseBars)).maxByOrNull { it.size } ?: baseBars).first().openTimeMs
        val lastMs = if (hasMin) minuteArchive!!.lastMs else ((barsByStep.values + listOf(baseBars)).maxByOrNull { it.size } ?: baseBars).last().openTimeMs
        val spanMs = (lastMs - firstMs).coerceAtLeast(86_400_000L)
        // Walk-forward boundaries aligned with run-no-wick-matrix.mjs:
        // Screen (~first 1.25Y when 5Y, Train 0..60%, Validation 60..80%, Holdout 80..100%)
        val screenEnd = firstMs + (spanMs * 0.25).toLong()
        val trainEnd = firstMs + (spanMs * 0.60).toLong()
        val valEnd = firstMs + (spanMs * 0.80).toLong()

        // Stage 1: Multi-core Screen grouped ONE timeframe at a time to keep peak heap low on 5Y 1M data
        val cpuConcurrency = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val sem = Semaphore(cpuConcurrency)
        val doneScreen = AtomicInteger(0)

        data class ScreenEntry(
            val p: NoWickPresetParams,
            val screenMetrics: NoWickPeriodMetrics
        )

        val screenMaxMinutes = if (hasMin) {
            val idxAtEnd = lowerBoundMs(minuteArchive!!.openMs, screenEnd) + 64
            maxOf(idxAtEnd, (minuteArchive.size * 3) / 10 + 64).coerceAtMost(minuteArchive.size)
        } else Int.MAX_VALUE

        val screened = ArrayList<ScreenEntry>(rawCandidates.size)
        for ((step, stepCandidates) in rawCandidates.groupBy { it.step }) {
            currentCoroutineContext().ensureActive()
            onProgress(
                0.06f + 0.50f * (doneScreen.get().toFloat() / total),
                "Preparing ${step}m series (${stepCandidates.size} variants)…"
            )
            val prep = buildPrepared(step, screenMaxMinutes)
            val screenCutoffIdx = prep.indexAtOrBefore(screenEnd).coerceAtLeast((prep.size - 1).coerceAtMost(prep.size * 3 / 10))
            val screenEndEff = prep.openMs.getOrNull(screenCutoffIdx) ?: screenEnd
            val stepResults = stepCandidates.map { p ->
                async(Dispatchers.Default) {
                    sem.withPermit {
                        currentCoroutineContext().ensureActive()
                        val trades = simulateTrades(prep, p, cfg, maxBarExclusive = screenCutoffIdx + 1, minuteArchive = minuteArchive)
                        val screenM = computePeriodMetrics(
                            periodName = "Screening (1Y)",
                            trades = trades,
                            cfg = cfg,
                            periodStartMs = firstMs,
                            periodEndMs = screenEndEff,
                            maxCurvePoints = 48,
                            includeBreakdowns = false
                        )
                        val done = doneScreen.incrementAndGet()
                        if (done % 40 == 0 || done == total) {
                            onProgress(0.08f + 0.50f * (done.toFloat() / total), "Screening $done/$total variants (${step}m)…")
                        }
                        ScreenEntry(p, screenM)
                    }
                }
            }.awaitAll()
            screened.addAll(stepResults)
            System.gc()
        }

        val sortedScreen = screened.sortedWith(
            compareByDescending<ScreenEntry> { it.screenMetrics.feasible }
                .thenByDescending { it.screenMetrics.positiveFraction }
                .thenByDescending { it.screenMetrics.edge.score }
                .thenByDescending { it.screenMetrics.net }
        )
        screened.clear()

        val finalistPoolSize = maxOf(cfg.finalists.coerceIn(1, total), 24).coerceAtMost(total)
        val holdoutCount = cfg.holdoutCount.coerceIn(1, finalistPoolSize)
        val fullEvaluatedMap = ConcurrentHashMap<NoWickPresetParams, List<ClosedNoWickTrade>>(finalistPoolSize * 2)
        val doneFull = AtomicInteger(0)

        onProgress(0.62f, "Replaying top $finalistPoolSize finalists across full 5Y Train / Validation / Holdout…")

        // Stage 2: Replay finalists ONE timeframe at a time so only one PreparedStepSeries lives in RAM
        val finalistEntries = ArrayList<NoWickCandidateResult>(finalistPoolSize)
        val indexedFinalists = sortedScreen.take(finalistPoolSize).withIndex().toList()
        for ((step, stepFinalists) in indexedFinalists.groupBy { it.value.p.step }) {
            currentCoroutineContext().ensureActive()
            val prep = buildPrepared(step)
            val stepResults = stepFinalists.map { (rankIdx, entry) ->
                async(Dispatchers.Default) {
                    sem.withPermit {
                        currentCoroutineContext().ensureActive()
                        val p = entry.p
                        val fullTrades = simulateTrades(prep, p, cfg, maxBarExclusive = prep.size, minuteArchive = minuteArchive)
                        fullEvaluatedMap[p] = fullTrades
                        val trainM = computePeriodMetrics("Training (3Y)", fullTrades.filter { it.exitMs <= trainEnd }, cfg, firstMs, trainEnd)
                        val valM = computePeriodMetrics("Validation (1Y)", fullTrades.filter { it.exitMs in (trainEnd + 1)..valEnd }, cfg, trainEnd + 1, valEnd)
                        val holdM = computePeriodMetrics("Holdout (1Y)", fullTrades.filter { it.exitMs > valEnd }, cfg, valEnd + 1, lastMs)
                        val fullM = computePeriodMetrics("Full (5Y)", fullTrades, cfg, firstMs, lastMs)
                        val done = doneFull.incrementAndGet()
                        onProgress(0.62f + 0.28f * (done.toFloat() / finalistPoolSize), "5Y Finalists $done/$finalistPoolSize (${step}m)…")
                        NoWickCandidateResult(
                            rank = rankIdx + 1,
                            timeframeMinutes = p.step,
                            startHourIst = p.startHour,
                            endHourIst = p.endHour,
                            dailyCap = p.cap,
                            trades = fullM.trades,
                            wins = fullTrades.count { it.outcome == "TP" },
                            losses = fullTrades.count { it.outcome == "SL" },
                            beCount = fullM.beCount,
                            winRate = fullM.winRate,
                            netPnl = fullM.net,
                            profitFactor = fullM.profitFactor,
                            maxDrawdown = fullM.brokerDrawdown,
                            positiveMonths = fullM.positiveMonths,
                            completeMonths = fullM.completeMonths,
                            positiveFraction = fullM.positiveFraction,
                            audit = NoWickRiskAudit(
                                worstDailyLoss = computeWorstDailyLoss(fullTrades),
                                overallBreach = !fullM.feasible,
                                dailyBreaches = countDailyBreaches(fullTrades, cfg.dailyLossLimit),
                                maxEntriesInDay = fullM.maxEntriesPerDay,
                                feasible = fullM.feasible
                            ),
                            preset = p,
                            screen = entry.screenMetrics,
                            train = trainM,
                            validation = valM,
                            holdout = holdM,
                            full = fullM,
                            isFrozen = false,
                            sampleTrades = fullTrades.takeLast(160).map { toRawLeg(it) }
                        )
                    }
                }
            }.awaitAll()
            finalistEntries.addAll(stepResults)
            System.gc()
        }
        finalistEntries.sortBy { it.rank }

        // Remaining candidates retain accurate Screen metrics for Parameter Stability & Matrix inspection
        val nonFinalists = sortedScreen.drop(finalistPoolSize).mapIndexed { idx, entry ->
            val p = entry.p
            val m = if (idx < 300) entry.screenMetrics else entry.screenMetrics.copy(curve = emptyList())
            NoWickCandidateResult(
                rank = finalistPoolSize + idx + 1,
                timeframeMinutes = p.step,
                startHourIst = p.startHour,
                endHourIst = p.endHour,
                dailyCap = p.cap,
                trades = m.trades,
                wins = (m.trades * m.winRate / 100.0).toInt(),
                losses = (m.trades - m.beCount - (m.trades * m.winRate / 100.0).toInt()).coerceAtLeast(0),
                beCount = m.beCount,
                winRate = m.winRate,
                netPnl = m.net,
                profitFactor = m.profitFactor,
                maxDrawdown = m.brokerDrawdown,
                positiveMonths = m.positiveMonths,
                completeMonths = m.completeMonths,
                positiveFraction = m.positiveFraction,
                audit = NoWickRiskAudit(
                    worstDailyLoss = 0.0,
                    overallBreach = !m.feasible,
                    dailyBreaches = if (m.feasible) 0 else 1,
                    maxEntriesInDay = m.maxEntriesPerDay,
                    feasible = m.feasible
                ),
                preset = p,
                screen = m,
                train = null,
                validation = null,
                holdout = null,
                full = null,
                isFrozen = false,
                sampleTrades = emptyList()
            )
        }

        // Freeze finalists using Training + Validation selection (matching run-no-wick-matrix.mjs lines 74-76, holdout untouched!)
        val rankedFinalists = finalistEntries.sortedWith(
            compareByDescending<NoWickCandidateResult> {
                val trOk = it.train?.feasible ?: false
                val valOk = it.validation?.feasible ?: false
                (trOk && valOk)
            }
                .thenByDescending { it.validation?.feasible ?: false }
                .thenByDescending { minOf(it.train?.positiveFraction ?: 0.0, it.validation?.positiveFraction ?: 0.0) }
                .thenByDescending { (it.train?.edge?.score ?: 0.0) * 0.35 + (it.validation?.edge?.score ?: 0.0) * 0.65 }
                .thenByDescending { it.validation?.net ?: 0.0 }
        ).mapIndexed { index, r ->
            r.copy(rank = index + 1, isFrozen = index < holdoutCount)
        }

        val ranked = rankedFinalists + nonFinalists

        onProgress(0.92f, "Computing Stability & Single/Independent Combined Presets…")
        val stability = computeStability(ranked)
        val combined = buildCombinedPresets(rankedFinalists, fullEvaluatedMap, cfg, firstMs, lastMs, valEnd)
        onProgress(1f, "Completed ${ranked.size} variants across ${uniqueSteps.joinToString("/") { "${it}m" }} (5Y)")
        StagedMatrixOutput(ranked, stability, combined)
    }

    private fun lowerBoundMs(arr: LongArray, targetMs: Long): Int {
        var lo = 0
        var hi = arr.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (arr[mid] < targetMs) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun simulateTrades(
        prep: PreparedStepSeries,
        p: NoWickPresetParams,
        cfg: NoWickSearchConfig,
        maxBarExclusive: Int = prep.size,
        minuteArchive: PackedMinuteArchive? = null
    ): List<ClosedNoWickTrade> {
        val barCount = min(maxBarExclusive, prep.size)
        if (barCount < 40) return emptyList()

        val fastEma = prep.getMinuteEma(p.fastEma, minuteArchive)
        val slowEma = prep.getMinuteEma(p.slowEma, minuteArchive)
        val dirEma = prep.getEma(p.directionEma)
        val atr = prep.getAtr(p.atrLen)

        val levels = ArrayList<UntappedLevel>(p.levels + 2)
        var openPos: OpenNoWickPos? = null
        val closed = ArrayList<ClosedNoWickTrade>()

        var prevDayKey = -1
        var tradesToday = 0
        var worstAdverseHigh = Double.NEGATIVE_INFINITY
        var worstAdverseLow = Double.POSITIVE_INFINITY
        val wickTol = p.wickTicks * MIN_TICK
        val spreadPts = cfg.spreadPoints.coerceAtLeast(0.0)
        val commRate = cfg.commissionPercent * 2.0 / 100.0
        val slipCost = cfg.slippageTicks * MIN_TICK
        fun tradeCost(qty: Double, entryPrice: Double): Double = qty * entryPrice * commRate + slipCost + spreadPts * qty

        val allowedDaysMask = BooleanArray(8)
        for (ch in p.days) {
            val d = ch - '0'
            if (d in 1..7) allowedDaysMask[d] = true
        }
        val startMinWin = p.startHour * 60
        val endMinWin = p.endHour * 60
        val isTapMode = p.mode == "Tap level"

        fun isTimeAllowed(dow: Int, minOfDay: Int): Boolean {
            if (dow !in 1..7 || !allowedDaysMask[dow]) return false
            return if (startMinWin < endMinWin) minOfDay in startMinWin until endMinWin
            else minOfDay >= startMinWin || minOfDay < endMinWin
        }

        fun allowLongAt(idx: Int): Boolean {
            val chartOk = when (p.filter) {
                "both", "chart" -> prep.close[idx] > dirEma[idx]
                else -> true
            }
            if (!chartOk) return false
            return when (p.filter) {
                "both", "minute" -> fastEma[idx] > slowEma[idx] && (!p.priceSide || prep.close[idx] > fastEma[idx])
                else -> true
            }
        }

        fun allowShortAt(idx: Int): Boolean {
            val chartOk = when (p.filter) {
                "both", "chart" -> prep.close[idx] < dirEma[idx]
                else -> true
            }
            if (!chartOk) return false
            return when (p.filter) {
                "both", "minute" -> fastEma[idx] < slowEma[idx] && (!p.priceSide || prep.close[idx] < fastEma[idx])
                else -> true
            }
        }

        fun isAtrRegimeOk(idx: Int): Boolean {
            if (!cfg.atrRegimeFilter) return true
            val curAtr = atr[idx]
            if (curAtr <= 0.0) return false
            val win = 200
            val lo = max(0, idx - win)
            var countLe = 0
            val total = idx - lo + 1
            for (k in lo..idx) {
                if (atr[k] <= curAtr) countLe++
            }
            val pct = (countLe * 100.0) / total.toDouble()
            return pct >= cfg.atrMinPct && pct <= cfg.atrMaxPct
        }

        val startIdx = max(25, 1)
        for (i in startIdx until barCount) {
            val dayKey = prep.startDayKey[i]
            if (dayKey != prevDayKey) {
                tradesToday = 0
                prevDayKey = dayKey
            }

            val closeInSession = isTimeAllowed(prep.closeDow[i].toInt(), prep.closeMinIst[i].toInt())
            val closeEntryWindow = isTimeAllowed(prep.startDow[i].toInt(), prep.startMinIst[i].toInt()) &&
                isTimeAllowed(prep.endMinus1Dow[i].toInt(), prep.endMinus1MinIst[i].toInt())
            val entryWindow = if (isTapMode) closeInSession else closeEntryWindow

            var closedOnThisBar = false

            // 1. Existing position management BEFORE close candidate (or before Tap fill if Tap)
            val prePos = openPos
            if (prePos != null && !isTapMode) {
                worstAdverseHigh = max(worstAdverseHigh, prep.high[i])
                worstAdverseLow = min(worstAdverseLow, prep.low[i])
                val activeStop = if (prePos.beLocked) prePos.entryPrice else prePos.stopPrice
                val hitStop = if (prePos.direction == 1) prep.low[i] <= activeStop else prep.high[i] >= activeStop
                val hitTp = if (prePos.direction == 1) prep.high[i] >= prePos.targetPrice else prep.low[i] <= prePos.targetPrice

                if (hitStop) {
                    val outcome = if (prePos.beLocked) "BE" else "SL"
                    val pnl = if (prePos.beLocked) 0.0 else -cfg.riskUsdt
                    val adv = if (prePos.direction == 1) (prePos.entryPrice - worstAdverseLow) * prePos.qty else (worstAdverseHigh - prePos.entryPrice) * prePos.qty
                    closed.add(ClosedNoWickTrade(p.id, prePos.entryMs, prep.openMs[i], prePos.entryPrice, activeStop, prePos.qty, prePos.direction, pnl, pnl - tradeCost(prePos.qty, prePos.entryPrice), outcome, max(0.0, adv), prePos.stopPrice, prePos.targetPrice))
                    openPos = null
                    closedOnThisBar = true
                } else if (hitTp) {
                    val gain = abs(prePos.targetPrice - prePos.entryPrice) * prePos.qty
                    val adv = if (prePos.direction == 1) (prePos.entryPrice - worstAdverseLow) * prePos.qty else (worstAdverseHigh - prePos.entryPrice) * prePos.qty
                    closed.add(ClosedNoWickTrade(p.id, prePos.entryMs, prep.openMs[i], prePos.entryPrice, prePos.targetPrice, prePos.qty, prePos.direction, gain, gain - tradeCost(prePos.qty, prePos.entryPrice), "TP", max(0.0, adv), prePos.stopPrice, prePos.targetPrice))
                    openPos = null
                    closedOnThisBar = true
                } else if (!prePos.beLocked && i > prePos.entryIdx && p.beR > 0.0) {
                    val initRisk = abs(prePos.entryPrice - prePos.stopPrice)
                    val trigger = if (prePos.direction == 1) prePos.entryPrice + initRisk * p.beR else prePos.entryPrice - initRisk * p.beR
                    val reached = if (prePos.direction == 1) prep.high[i] >= trigger else prep.low[i] <= trigger
                    if (reached) prePos.beLocked = true
                }
            } else if (prePos != null && isTapMode) {
                // In Tap mode, if a position was ALREADY open from a prior bar, evaluate SL/TP/BE first on bar i
                worstAdverseHigh = max(worstAdverseHigh, prep.high[i])
                worstAdverseLow = min(worstAdverseLow, prep.low[i])
                val activeStop = if (prePos.beLocked) prePos.entryPrice else prePos.stopPrice
                val hitStop = if (prePos.direction == 1) prep.low[i] <= activeStop else prep.high[i] >= activeStop
                val hitTp = if (prePos.direction == 1) prep.high[i] >= prePos.targetPrice else prep.low[i] <= prePos.targetPrice

                if (hitStop) {
                    val outcome = if (prePos.beLocked) "BE" else "SL"
                    val pnl = if (prePos.beLocked) 0.0 else -cfg.riskUsdt
                    val adv = if (prePos.direction == 1) (prePos.entryPrice - worstAdverseLow) * prePos.qty else (worstAdverseHigh - prePos.entryPrice) * prePos.qty
                    closed.add(ClosedNoWickTrade(p.id, prePos.entryMs, prep.openMs[i], prePos.entryPrice, activeStop, prePos.qty, prePos.direction, pnl, pnl - tradeCost(prePos.qty, prePos.entryPrice), outcome, max(0.0, adv), prePos.stopPrice, prePos.targetPrice))
                    openPos = null
                    closedOnThisBar = true
                } else if (hitTp) {
                    val gain = abs(prePos.targetPrice - prePos.entryPrice) * prePos.qty
                    val adv = if (prePos.direction == 1) (prePos.entryPrice - worstAdverseLow) * prePos.qty else (worstAdverseHigh - prePos.entryPrice) * prePos.qty
                    closed.add(ClosedNoWickTrade(p.id, prePos.entryMs, prep.openMs[i], prePos.entryPrice, prePos.targetPrice, prePos.qty, prePos.direction, gain, gain - tradeCost(prePos.qty, prePos.entryPrice), "TP", max(0.0, adv), prePos.stopPrice, prePos.targetPrice))
                    openPos = null
                    closedOnThisBar = true
                } else if (!prePos.beLocked && i > prePos.entryIdx && p.beR > 0.0) {
                    val initRisk = abs(prePos.entryPrice - prePos.stopPrice)
                    val trigger = if (prePos.direction == 1) prePos.entryPrice + initRisk * p.beR else prePos.entryPrice - initRisk * p.beR
                    val reached = if (prePos.direction == 1) prep.high[i] >= trigger else prep.low[i] <= trigger
                    if (reached) prePos.beLocked = true
                }
            }

            // 2. Retest & Fill Check
            val dailyRoom = entryWindow && isAtrRegimeOk(i - 1) && (p.cap == 0 || (isTapMode && prep.closeDayKey[i] != dayKey) || tradesToday < p.cap)
            if (isTapMode) {
                // Tap-level orders were armed on bar (i-1) using prior bar filters & ATR (Pine lines 162-184)
                val prevLong = allowLongAt(i - 1)
                val prevShort = allowShortAt(i - 1)
                val prevAtr = atr[i - 1]
                val prevClose = prep.close[i - 1]

                // Freeze ATR brackets for armed levels BEFORE bar i opens
                if (openPos == null && !closedOnThisBar && dailyRoom && prevAtr > 0.0) {
                    for (k in levels.indices) {
                        val lvl = levels[k]
                        val sideOk = if (lvl.direction == 1) prevLong && prevClose > lvl.price else prevShort && prevClose < lvl.price
                        if (sideOk && lvl.stop == null) {
                            lvl.stop = roundTick(lvl.price - lvl.direction * prevAtr * p.stopAtr)
                            lvl.target = roundTick(lvl.price + lvl.direction * prevAtr * p.stopAtr * p.rr)
                        }
                    }
                }

                // Consume tapped levels; fill ONLY the first eligible armed order (OCA = "NW-FIRST-RETEST")
                for (n in levels.size - 1 downTo 0) {
                    val lvl = levels[n]
                    if (i > lvl.originIdx && prep.low[i] <= lvl.price && prep.high[i] >= lvl.price) {
                        val sideOk = if (lvl.direction == 1) prevLong && prevClose > lvl.price else prevShort && prevClose < lvl.price
                        if (openPos == null && !closedOnThisBar && dailyRoom && sideOk && prevAtr > 0.0) {
                            val slDist = prevAtr * p.stopAtr + spreadPts
                            val tpDist = slDist * p.rr
                            val stopPrice = lvl.stop ?: roundTick(lvl.price - lvl.direction * slDist)
                            val targetPrice = lvl.target ?: roundTick(lvl.price + lvl.direction * tpDist)
                            val riskPts = abs(lvl.price - stopPrice)
                            if (riskPts > MIN_TICK) {
                                val qty = cfg.riskUsdt / riskPts
                                val filled = OpenNoWickPos(prep.openMs[i], i, lvl.direction, lvl.price, stopPrice, targetPrice, qty)
                                openPos = filled
                                worstAdverseHigh = prep.high[i]
                                worstAdverseLow = prep.low[i]
                                tradesToday++

                                // Intraday fill: never award same-bar TP from pre-fill bar extremes.
                                // When 1M archive is available for multi-minute bars, resolve fill minute
                                // and only evaluate exits on minutes strictly after the fill minute.
                                val stepMs = prep.stepMinutes.coerceAtLeast(1) * 60_000L
                                if (minuteArchive != null && minuteArchive.size > 0 && prep.stepMinutes > 1) {
                                    val barStartMs = prep.openMs[i]
                                    val barEndMs = barStartMs + stepMs
                                    var mIdx = lowerBoundMs(minuteArchive.openMs, barStartMs)
                                    var fillMinIdx = -1
                                    while (mIdx < minuteArchive.size && minuteArchive.openMs[mIdx] < barEndMs) {
                                        val mLow = minuteArchive.lowCents[mIdx] / minuteArchive.priceScale.toDouble()
                                        val mHigh = minuteArchive.highCents[mIdx] / minuteArchive.priceScale.toDouble()
                                        if (mLow <= lvl.price && mHigh >= lvl.price) {
                                            fillMinIdx = mIdx
                                            break
                                        }
                                        mIdx++
                                    }
                                    if (fillMinIdx >= 0) {
                                        val fmLow = minuteArchive.lowCents[fillMinIdx] / minuteArchive.priceScale.toDouble()
                                        val fmHigh = minuteArchive.highCents[fillMinIdx] / minuteArchive.priceScale.toDouble()
                                        worstAdverseHigh = fmHigh
                                        worstAdverseLow = fmLow
                                        val sameMinStop = if (filled.direction == 1) fmLow <= stopPrice else fmHigh >= stopPrice
                                        if (sameMinStop) {
                                            closed.add(ClosedNoWickTrade(p.id, filled.entryMs, minuteArchive.openMs[fillMinIdx], lvl.price, stopPrice, qty, filled.direction, -cfg.riskUsdt, -cfg.riskUsdt - tradeCost(qty, lvl.price), "SL", cfg.riskUsdt, stopPrice, targetPrice))
                                            openPos = null
                                            closedOnThisBar = true
                                        } else {
                                            var postIdx = fillMinIdx + 1
                                            while (postIdx < minuteArchive.size && minuteArchive.openMs[postIdx] < barEndMs && openPos != null) {
                                                val pmLow = minuteArchive.lowCents[postIdx] / minuteArchive.priceScale.toDouble()
                                                val pmHigh = minuteArchive.highCents[postIdx] / minuteArchive.priceScale.toDouble()
                                                worstAdverseHigh = max(worstAdverseHigh, pmHigh)
                                                worstAdverseLow = min(worstAdverseLow, pmLow)
                                                val postStop = if (filled.direction == 1) pmLow <= stopPrice else pmHigh >= stopPrice
                                                val postTp = if (filled.direction == 1) pmHigh >= targetPrice else pmLow <= targetPrice
                                                if (postStop) {
                                                    val adv = if (filled.direction == 1) (lvl.price - worstAdverseLow) * qty else (worstAdverseHigh - lvl.price) * qty
                                                    closed.add(ClosedNoWickTrade(p.id, filled.entryMs, minuteArchive.openMs[postIdx], lvl.price, stopPrice, qty, filled.direction, -cfg.riskUsdt, -cfg.riskUsdt - tradeCost(qty, lvl.price), "SL", max(0.0, adv), stopPrice, targetPrice))
                                                    openPos = null
                                                    closedOnThisBar = true
                                                } else if (postTp) {
                                                    val gain = abs(targetPrice - lvl.price) * qty
                                                    val adv = if (filled.direction == 1) (lvl.price - worstAdverseLow) * qty else (worstAdverseHigh - lvl.price) * qty
                                                    closed.add(ClosedNoWickTrade(p.id, filled.entryMs, minuteArchive.openMs[postIdx], lvl.price, targetPrice, qty, filled.direction, gain, gain - tradeCost(qty, lvl.price), "TP", max(0.0, adv), stopPrice, targetPrice))
                                                    openPos = null
                                                    closedOnThisBar = true
                                                }
                                                postIdx++
                                            }
                                        }
                                    } else {
                                        val sameBarStop = if (filled.direction == 1) prep.low[i] <= stopPrice else prep.high[i] >= stopPrice
                                        if (sameBarStop) {
                                            closed.add(ClosedNoWickTrade(p.id, filled.entryMs, prep.openMs[i], lvl.price, stopPrice, qty, filled.direction, -cfg.riskUsdt, -cfg.riskUsdt - tradeCost(qty, lvl.price), "SL", cfg.riskUsdt, stopPrice, targetPrice))
                                            openPos = null
                                            closedOnThisBar = true
                                        }
                                    }
                                } else {
                                    // Without sub-bar resolution, only conservative same-bar SL is allowed;
                                    // never award same-bar TP because bar extremes may be pre-fill.
                                    val sameBarStop = if (filled.direction == 1) prep.low[i] <= stopPrice else prep.high[i] >= stopPrice
                                    if (sameBarStop) {
                                        closed.add(ClosedNoWickTrade(p.id, filled.entryMs, prep.openMs[i], lvl.price, stopPrice, qty, filled.direction, -cfg.riskUsdt, -cfg.riskUsdt - tradeCost(qty, lvl.price), "SL", cfg.riskUsdt, stopPrice, targetPrice))
                                        openPos = null
                                        closedOnThisBar = true
                                    }
                                }
                            }
                        }
                        levels.removeAt(n)
                    }
                }
            } else {
                // Retest candle close mode (Pine lines 99-137)
                var bestCloseCandidate: UntappedLevel? = null
                var bestDist = Double.POSITIVE_INFINITY
                val curLong = allowLongAt(i)
                val curShort = allowShortAt(i)
                val curAtr = atr[i]

                for (n in levels.size - 1 downTo 0) {
                    val lvl = levels[n]
                    if (i > lvl.originIdx && prep.low[i] <= lvl.price && prep.high[i] >= lvl.price) {
                        if (entryWindow && openPos == null && !closedOnThisBar && dailyRoom && curAtr > 0.0) {
                            val sideOk = if (lvl.direction == 1) curLong else curShort
                            if (sideOk) {
                                val dist = abs(prep.open[i] - lvl.price)
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestCloseCandidate = lvl
                                }
                            }
                        }
                        levels.removeAt(n)
                    }
                }

                if (bestCloseCandidate != null && openPos == null && !closedOnThisBar && curAtr > 0.0) {
                    val entryPrice = prep.close[i]
                    val slDist = curAtr * p.stopAtr + spreadPts
                    val tpDist = slDist * p.rr
                    val stopPrice = roundTick(entryPrice - bestCloseCandidate.direction * slDist)
                    val targetPrice = roundTick(entryPrice + bestCloseCandidate.direction * tpDist)
                    val riskPts = abs(entryPrice - stopPrice)
                    if (riskPts > MIN_TICK) {
                        val qty = cfg.riskUsdt / riskPts
                        openPos = OpenNoWickPos(prep.openMs[i], i, bestCloseCandidate.direction, entryPrice, stopPrice, targetPrice, qty)
                        worstAdverseHigh = prep.high[i]
                        worstAdverseLow = prep.low[i]
                        tradesToday++
                    }
                }
            }

            // 3. New No-Wick Setup Discovery at bar i close (Pine lines 138-161)
            if (!p.levelsOnly || entryWindow) {
                val buySetup = prep.close[i] > prep.open[i] && abs(min(prep.open[i], prep.close[i]) - prep.low[i]) <= wickTol
                val sellSetup = prep.close[i] < prep.open[i] && abs(prep.high[i] - max(prep.open[i], prep.close[i])) <= wickTol
                if (buySetup || sellSetup) {
                    val dir = if (buySetup) 1 else -1
                    val price = if (buySetup) prep.low[i] else prep.high[i]
                    levels.add(UntappedLevel(prep.openMs[i], price, dir, null, null, i))
                    if (levels.size > p.levels.coerceAtLeast(1)) levels.removeAt(0)
                }
            }
        }
        return closed
    }

    private fun calendarCompleteMonths(startMs: Long, endMs: Long): List<YearMonth> {
        if (startMs <= 0L || endMs < startMs) return emptyList()
        val firstYm = YearMonth.from(Instant.ofEpochMilli(startMs).atZone(IST_ZONE))
        val lastYm = YearMonth.from(Instant.ofEpochMilli(endMs).atZone(IST_ZONE))
        val all = mutableListOf<YearMonth>()
        var cur = firstYm
        while (!cur.isAfter(lastYm)) {
            all.add(cur)
            cur = cur.plusMonths(1)
        }
        // Drop partial edge months when > 2 calendar months exist (matching tests/no-wick-matrix.test.mjs)
        return if (all.size > 2) all.subList(1, all.size - 1) else all
    }

    private fun computeDailyLossStats(trades: List<ClosedNoWickTrade>, dailyLossLimit: Double? = null): Pair<Double, Int> {
        if (trades.isEmpty()) return 0.0 to 0
        val dailyNet = HashMap<Long, Double>()
        val dailyWorst = HashMap<Long, Double>()
        for (t in trades) {
            val exitDay = Math.floorDiv(t.exitMs + 19_800_000L, 86_400_000L)
            dailyNet[exitDay] = (dailyNet[exitDay] ?: 0.0) + t.brokerPnl
            dailyWorst[exitDay] = max(dailyWorst[exitDay] ?: 0.0, t.worstAdverseWhileOpen)
        }
        var worst = 0.0
        var breaches = 0
        for ((d, n) in dailyNet) {
            val loss = max(if (n < 0) -n else 0.0, dailyWorst[d] ?: 0.0)
            if (loss > worst) worst = loss
            if (dailyLossLimit != null && loss > dailyLossLimit) breaches++
        }
        return worst to breaches
    }

    private fun computeWorstDailyLoss(trades: List<ClosedNoWickTrade>): Double =
        computeDailyLossStats(trades).first

    private fun countDailyBreaches(trades: List<ClosedNoWickTrade>, dailyLossLimit: Double): Int =
        computeDailyLossStats(trades, dailyLossLimit).second

    fun computePeriodMetrics(
        periodName: String,
        trades: List<ClosedNoWickTrade>,
        cfg: NoWickSearchConfig,
        periodStartMs: Long = trades.minOfOrNull { it.entryMs } ?: 0L,
        periodEndMs: Long = trades.maxOfOrNull { it.exitMs } ?: 0L,
        maxCurvePoints: Int = 240,
        includeBreakdowns: Boolean = true
    ): NoWickPeriodMetrics {
        val sorted = if (trades.size <= 1) trades else trades.sortedBy { it.exitMs }
        var net = 0.0
        var brokerNet = 0.0
        var grossProfit = 0.0
        var grossLoss = 0.0
        var wins = 0
        var losses = 0
        var beCount = 0
        var peak = 0.0
        var brokerDd = 0.0
        var curStreak = 0
        var maxLossStreak = 0

        val dailyNet = HashMap<Long, Double>()
        val dailyEntries = HashMap<Long, Int>()
        val dailyWorst = HashMap<Long, Double>()
        val monthPnlMap = HashMap<YearMonth, Double>()
        val monthTradesMap = if (includeBreakdowns) HashMap<YearMonth, MutableList<ClosedNoWickTrade>>() else null
        val hourMap = if (includeBreakdowns) HashMap<Int, MutableList<ClosedNoWickTrade>>() else null
        val rawCurve = ArrayList<EquityPoint>(min(sorted.size, maxCurvePoints.coerceAtLeast(16)))
        val curveStride = if (maxCurvePoints in 1 until sorted.size) max(1, sorted.size / maxCurvePoints) else 1

        for (idx in sorted.indices) {
            val t = sorted[idx]
            net += t.pnl
            brokerNet += t.brokerPnl
            if (brokerNet > peak) peak = brokerNet
            val dd = peak - brokerNet
            if (dd > brokerDd) brokerDd = dd

            if (curveStride == 1 || idx % curveStride == 0 || idx == sorted.lastIndex) {
                rawCurve.add(EquityPoint(t.exitMs, net, brokerNet, dd))
            }

            when (t.outcome) {
                "TP" -> {
                    wins++
                    grossProfit += t.pnl
                    curStreak = 0
                }
                "SL" -> {
                    losses++
                    grossLoss += abs(t.pnl)
                    curStreak++
                    if (curStreak > maxLossStreak) maxLossStreak = curStreak
                }
                "BE" -> beCount++
            }

            val entryZ = Instant.ofEpochMilli(t.entryMs).atZone(IST_ZONE)
            val entryDay = entryZ.toLocalDate().toEpochDay()
            dailyEntries[entryDay] = (dailyEntries[entryDay] ?: 0) + 1
            hourMap?.getOrPut(entryZ.hour) { mutableListOf() }?.add(t)

            val exitZ = Instant.ofEpochMilli(t.exitMs).atZone(IST_ZONE)
            val exitDay = exitZ.toLocalDate().toEpochDay()
            dailyNet[exitDay] = (dailyNet[exitDay] ?: 0.0) + t.brokerPnl
            dailyWorst[exitDay] = max(dailyWorst[exitDay] ?: 0.0, t.worstAdverseWhileOpen)
            val ym = YearMonth.from(exitZ)
            monthPnlMap[ym] = (monthPnlMap[ym] ?: 0.0) + t.pnl
            monthTradesMap?.getOrPut(ym) { mutableListOf() }?.add(t)
        }
        val curve = rawCurve

        val decisive = wins + losses
        val winRate = if (decisive > 0) (wins.toDouble() / decisive) * 100.0 else 0.0
        val pf = if (grossLoss > 0.0) grossProfit / grossLoss else if (grossProfit > 0.0) 99.9 else 0.0
        val avgWin = if (wins > 0) grossProfit / wins else 0.0
        val avgLoss = if (losses > 0) grossLoss / losses else 1.0
        val avgWinLoss = if (avgLoss > 0.0) avgWin / avgLoss else 0.0

        val completeCalMonths = calendarCompleteMonths(periodStartMs, periodEndMs)
        val displayMonthKeys = if (completeCalMonths.isNotEmpty()) completeCalMonths else monthPnlMap.keys.sorted()
        val posMonths = displayMonthKeys.count { (monthPnlMap[it] ?: 0.0) > 0.0 }
        val compMonths = displayMonthKeys.size.coerceAtLeast(1)
        val posFrac = if (displayMonthKeys.isNotEmpty()) posMonths.toDouble() / compMonths else 0.0

        val monthlyRows = if (includeBreakdowns && monthTradesMap != null) {
            displayMonthKeys.map { ym ->
                val list = monthTradesMap[ym].orEmpty()
                MatrixMonthRow(
                    month = ym.toString(),
                    pnl = list.sumOf { it.pnl },
                    brokerPnl = list.sumOf { it.brokerPnl },
                    trades = list.size,
                    wins = list.count { it.outcome == "TP" },
                    losses = list.count { it.outcome == "SL" },
                    be = list.count { it.outcome == "BE" }
                )
            }
        } else emptyList()

        val hourlyRows = if (includeBreakdowns && hourMap != null) {
            (0..23).mapNotNull { hr ->
                val list = hourMap[hr] ?: return@mapNotNull null
                MatrixHourRow(
                    hourIst = hr,
                    trades = list.size,
                    wins = list.count { it.outcome == "TP" },
                    losses = list.count { it.outcome == "SL" },
                    net = list.sumOf { it.pnl }
                )
            }
        } else emptyList()

        var worstDailyLoss = 0.0
        for ((d, n) in dailyNet) {
            val loss = max(if (n < 0) -n else 0.0, dailyWorst[d] ?: 0.0)
            if (loss > worstDailyLoss) worstDailyLoss = loss
        }

        val tradesPerMonth = sorted.size.toDouble() / compMonths
        val reasons = mutableListOf<String>()
        if (worstDailyLoss > cfg.dailyLossLimit) reasons.add("Daily loss > ${cfg.dailyLossLimit.toInt()}")
        if (brokerDd > cfg.overallLossLimit) reasons.add("Max DD > ${cfg.overallLossLimit.toInt()}")
        if (sorted.isEmpty()) reasons.add("No trades")
        if (cfg.minTradesPerMonth > 0 && displayMonthKeys.isNotEmpty() && tradesPerMonth < cfg.minTradesPerMonth) {
            reasons.add("Trades/mo ${"%.1f".format(tradesPerMonth)} < ${cfg.minTradesPerMonth}")
        }

        val activeDays = dailyEntries.size.coerceAtLeast(1)
        val maxEntriesPerDay = dailyEntries.values.maxOrNull() ?: 0
        val avgPerActiveDay = sorted.size.toDouble() / activeDays

        // 6-axis Journal Edge Score (0..100)
        val cWr = (winRate / 60.0 * 100.0).coerceIn(0.0, 100.0)
        val cPf = ((pf - 0.8) / 1.8 * 100.0).coerceIn(0.0, 100.0)
        val cRr = (avgWinLoss / 3.0 * 100.0).coerceIn(0.0, 100.0)
        val cDd = ((1.0 - (brokerDd / cfg.overallLossLimit.coerceAtLeast(1.0))) * 100.0).coerceIn(0.0, 100.0)
        val cRec = if (brokerDd > 0.0) ((net / brokerDd) / 4.0 * 100.0).coerceIn(0.0, 100.0) else if (net > 0) 100.0 else 0.0
        val cCons = (posFrac * 100.0).coerceIn(0.0, 100.0)
        val totalEdge = (cWr * 0.15 + cPf * 0.20 + cRr * 0.15 + cDd * 0.20 + cRec * 0.15 + cCons * 0.15).coerceIn(0.0, 100.0)

        return NoWickPeriodMetrics(
            periodName = periodName,
            positiveMonths = posMonths,
            completeMonths = displayMonthKeys.size,
            positiveFraction = posFrac,
            net = net,
            brokerNet = brokerNet,
            brokerDrawdown = brokerDd,
            winRate = winRate,
            profitFactor = pf,
            losingStreak = maxLossStreak,
            trades = sorted.size,
            beCount = beCount,
            maxEntriesPerDay = maxEntriesPerDay,
            averagePerActiveDay = avgPerActiveDay,
            feasible = reasons.isEmpty(),
            reasons = reasons,
            edge = JournalEdgeScore(
                score = totalEdge,
                components = JournalEdgeComponents(cWr, cPf, cRr, cDd, cRec, cCons)
            ),
            curve = curve,
            monthlyRows = monthlyRows,
            hourlyRows = hourlyRows
        )
    }

    private fun computeStability(candidates: List<NoWickCandidateResult>): List<ParameterStabilityRow> {
        val sample = candidates.filter { it.preset != null }
        if (sample.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<Pair<String, String>, MutableList<NoWickCandidateResult>>()

        fun add(param: String, value: String, c: NoWickCandidateResult) {
            buckets.getOrPut(param to value) { mutableListOf() }.add(c)
        }

        for (c in sample) {
            val p = c.preset ?: continue
            add("Timeframe", "${p.step}m", c)
            add("Mode", p.mode, c)
            add("Target R", "${p.rr}R", c)
            add("Stop ATR", "${p.stopAtr}", c)
            add("BE Trigger", if (p.beR > 0) "${p.beR}R" else "Off", c)
            add("Daily Cap", "${p.cap}/day", c)
            add("Filter", p.filter, c)
            add("EMA Pair", "${p.fastEma}/${p.slowEma}", c)
        }

        return buckets.entries.map { (kv, list) ->
            val metrics = list.mapNotNull { it.full ?: it.validation ?: it.screen }
            ParameterStabilityRow(
                parameter = kv.first,
                value = kv.second,
                samples = list.size,
                feasibleCount = metrics.count { it.feasible },
                positiveFraction = if (metrics.isNotEmpty()) metrics.map { it.positiveFraction }.average() else 0.0,
                avgEdgeScore = if (metrics.isNotEmpty()) metrics.map { it.edge.score }.average() else 0.0
            )
        }
    }

    /**
     * Exact Kotlin port of `scripts/build-no-wick-ensemble.mjs`:
     * Evaluates all non-empty subsets of eligible finalists in both `Single` (non-overlapping + daily cap)
     * and `Independent` modes across the complete 5-year calendar month span.
     */
    private fun buildCombinedPresets(
        ranked: List<NoWickCandidateResult>,
        tradesByPreset: Map<NoWickPresetParams, List<ClosedNoWickTrade>>,
        cfg: NoWickSearchConfig,
        firstMs: Long,
        lastMs: Long,
        // The 4Y/1Y split boundary — matches the individual preset holdout start (valEnd ≈ 80% of span)
        trainCutMs: Long
    ): List<CombinedPresetResult> {
        val feasible = ranked.filter { it.preset != null && it.full?.feasible == true }.take(6)
        val eligible = if (feasible.size >= 2) {
            feasible
        } else {
            ranked.filter { it.preset != null && (it.full?.net ?: 0.0) > 0.0 && (it.full?.trades ?: 0) >= 60 }
                .ifEmpty { ranked.filter { it.preset != null && (it.full?.net ?: 0.0) > 0.0 } }
                .take(6)
        }
        if (eligible.isEmpty()) return emptyList()

        val combos = ArrayList<CombinedPresetResult>()
        val n = eligible.size
        for (mask in 1 until (1 shl n)) {
            val subset = ArrayList<NoWickCandidateResult>(n)
            for (bit in 0 until n) {
                if ((mask and (1 shl bit)) != 0) subset.add(eligible[bit])
            }
            val params = subset.map { it.preset!! }
            val ids = params.map { it.id }
            val source = params.flatMap { p -> tradesByPreset[p].orEmpty() }
                .sortedWith(compareBy<ClosedNoWickTrade> { it.entryMs }.thenBy { it.presetId })
            if (source.isEmpty()) continue

            val dailyCap = min(5, params.maxOf { it.cap }.coerceAtLeast(1))
            val modesToEval = if (subset.size == 1) listOf("Single") else listOf("Single", "Independent")

            for (mode in modesToEval) {
                val chosen = if (mode == "Single") {
                    applySingleModeTrades(source, dailyCap)
                } else {
                    source
                }

                // Full 5Y metrics (equity curve, overall stats)
                val fullMetrics = computePeriodMetrics("Combined (5Y)", chosen, cfg, firstMs, lastMs)

                // Training period: firstMs → trainCutMs (~4Y used for selection)
                val trainTrades = if (mode == "Single") {
                    // Re-apply single-mode filter only on training trades (preserve non-overlap within that period)
                    applySingleModeTrades(source.filter { it.exitMs <= trainCutMs }, dailyCap)
                } else {
                    chosen.filter { it.exitMs <= trainCutMs }
                }
                val trainMetrics = computePeriodMetrics("Training (4Y)", trainTrades, cfg, firstMs, trainCutMs)

                // Holdout period: trainCutMs+1 → lastMs (~1Y blind forward test)
                val holdoutTrades = if (mode == "Single") {
                    applySingleModeTrades(source.filter { it.entryMs > trainCutMs }, dailyCap)
                } else {
                    chosen.filter { it.entryMs > trainCutMs }
                }
                val holdoutMetrics = computePeriodMetrics("Forward Test (1Y)", holdoutTrades, cfg, trainCutMs + 1, lastMs)

                val suffix = if (mode == "Single") "single" else "independent"
                val displayId = if (ids.size == 1) "${ids.first()} · $suffix" else "${ids.joinToString("+")} · $suffix"
                combos.add(
                    CombinedPresetResult(
                        id = displayId,
                        presets = ids,
                        presetParams = params,
                        mode = mode,
                        metrics = fullMetrics,
                        trainMetrics = trainMetrics,
                        holdoutMetrics = holdoutMetrics,
                        sampleTrades = chosen.takeLast(160).map { toRawLeg(it) }
                    )
                )
            }
        }

        // Rank primarily by holdout (1Y forward-test) performance, then training consistency
        fun scoreHoldout(c: CombinedPresetResult): Double {
            val h = c.holdoutMetrics ?: return -9999.0
            val t = c.trainMetrics
            // Holdout must be profitable; bonus for training consistency
            return h.positiveFraction * 100.0 + h.profitFactor * 8.0 + h.winRate * 0.05 -
                h.brokerDrawdown * 0.002 - h.losingStreak * 0.3 +
                (t?.positiveFraction ?: 0.0) * 20.0  // small training consistency bonus
        }

        val qualifying = combos.filter {
            val h = it.holdoutMetrics
            (h == null || h.net > 0.0) &&
                it.metrics.brokerDrawdown <= cfg.overallLossLimit &&
                it.metrics.averagePerActiveDay <= 5.0 &&
                (it.presetParams.size >= 2 || combos.size == 1)
        }
        val multiFirst = combos.filter { it.presetParams.size >= 2 }
        val pool = when {
            qualifying.isNotEmpty() -> qualifying
            multiFirst.isNotEmpty() -> multiFirst
            else -> combos
        }
        return pool.sortedWith(
            compareByDescending<CombinedPresetResult> { it.holdoutMetrics?.net ?: it.metrics.net > 0.0 }
                .thenByDescending { scoreHoldout(it) }
        ).take(18)
    }

    private fun applySingleModeTrades(
        sortedByEntry: List<ClosedNoWickTrade>,
        dailyCap: Int
    ): List<ClosedNoWickTrade> {
        val picked = ArrayList<ClosedNoWickTrade>(sortedByEntry.size)
        val dayCounts = HashMap<Long, Int>()
        var lastExitMs = Long.MIN_VALUE
        for (t in sortedByEntry) {
            val d = Instant.ofEpochMilli(t.entryMs).atZone(IST_ZONE).toLocalDate().toEpochDay()
            val cnt = dayCounts[d] ?: 0
            if (cnt >= dailyCap) continue
            // Exact overlap guard matching build-no-wick-ensemble.mjs: `t.entry < p.exit && t.exit > p.entry`
            if (t.entryMs < lastExitMs) continue
            picked.add(t)
            if (t.exitMs > lastExitMs) lastExitMs = t.exitMs
            dayCounts[d] = cnt + 1
        }
        return picked
    }

    private val largeSeriesEvalLock = Any()

    fun evaluatePresetFullLegs(
        hourlyCandles: List<Candle>,
        preset: NoWickPresetParams,
        cfg: NoWickSearchConfig,
        barsByStep: Map<Int, List<Candle>> = emptyMap(),
        minuteArchive: PackedMinuteArchive? = null
    ): List<RawTradeLeg> {
        if (minuteArchive != null && minuteArchive.size >= 40) {
            return synchronized(largeSeriesEvalLock) {
                val prep = PreparedStepSeries.fromPackedMinutes(minuteArchive, preset.step)
                if (prep.size < preset.directionEma + 5) emptyList()
                else simulateTrades(prep, preset, cfg, minuteArchive = minuteArchive).map { toRawLeg(it) }
            }
        }
        val aggCache = ConcurrentHashMap<Int, List<Candle>>()
        val bars = resolveBarsForStep(preset.step, hourlyCandles, barsByStep, aggCache)
        if (bars.size < preset.directionEma + 5) return emptyList()
        val effStep = bars.firstOrNull()?.minutesCovered?.coerceAtLeast(1) ?: preset.step
        val prep = PreparedStepSeries.fromBars(bars, effStep)
        return simulateTrades(prep, preset, cfg).map { toRawLeg(it) }
    }

    fun evaluateCombinedFullLegs(
        hourlyCandles: List<Candle>,
        presets: List<NoWickPresetParams>,
        cfg: NoWickSearchConfig,
        barsByStep: Map<Int, List<Candle>> = emptyMap(),
        singleMode: Boolean = false,
        minuteArchive: PackedMinuteArchive? = null
    ): List<RawTradeLeg> {
        if (presets.isEmpty()) return emptyList()
        val aggCache = ConcurrentHashMap<Int, List<Candle>>()
        val trades = presets.flatMap { p ->
            if (minuteArchive != null && minuteArchive.size >= 40) {
                synchronized(largeSeriesEvalLock) {
                    val prep = PreparedStepSeries.fromPackedMinutes(minuteArchive, p.step)
                    if (prep.size < p.directionEma + 5) emptyList()
                    else simulateTrades(prep, p, cfg, minuteArchive = minuteArchive)
                }
            } else {
                val bars = resolveBarsForStep(p.step, hourlyCandles, barsByStep, aggCache)
                if (bars.size < p.directionEma + 5) emptyList()
                else {
                    val effStep = bars.firstOrNull()?.minutesCovered?.coerceAtLeast(1) ?: p.step
                    val prep = PreparedStepSeries.fromBars(bars, effStep)
                    simulateTrades(prep, p, cfg)
                }
            }
        }
        val effective = if (singleMode) {
            val dailyCap = min(5, presets.maxOf { it.cap }.coerceAtLeast(1))
            applySingleModeTrades(
                trades.sortedWith(compareBy<ClosedNoWickTrade> { it.entryMs }.thenBy { it.presetId }),
                dailyCap
            )
        } else trades
        return effective.sortedBy { it.exitMs }.map { toRawLeg(it) }
    }

    private fun buildCalendarMonths(trades: List<ClosedNoWickTrade>): List<ForwardCalendarMonth> {
        if (trades.isEmpty()) return emptyList()
        val byDay = trades.groupBy {
            Instant.ofEpochMilli(it.exitMs).atZone(IST_ZONE).toLocalDate()
        }
        val dayStats = byDay.entries.sortedBy { it.key }.map { (date, list) ->
            var wins = 0; var losses = 0; var be = 0; var net = 0.0; var broker = 0.0
            for (t in list) {
                when (t.outcome) {
                    "TP" -> wins++
                    "SL" -> losses++
                    "BE" -> be++
                }
                net += t.pnl
                broker += t.brokerPnl
            }
            ForwardCalendarDay(
                date = date.toString(),
                trades = list.size,
                wins = wins,
                losses = losses,
                beCount = be,
                netPnl = net,
                brokerPnl = broker
            )
        }
        val byMonth = dayStats.groupBy { it.date.substring(0, 7) }
        return byMonth.entries.sortedByDescending { it.key }.map { (ym, days) ->
            val tr = days.sumOf { it.trades }
            val w = days.sumOf { it.wins }
            val l = days.sumOf { it.losses }
            val be = days.sumOf { it.beCount }
            val net = days.sumOf { it.netPnl }
            val broker = days.sumOf { it.brokerPnl }
            val dec = w + l
            val wr = if (dec > 0) (w * 100.0) / dec else 0.0
            val worstDay = days.minOfOrNull { it.netPnl }?.let { if (it < 0.0) -it else 0.0 } ?: 0.0
            ForwardCalendarMonth(
                ym = ym,
                trades = tr,
                wins = w,
                losses = l,
                beCount = be,
                winRate = wr,
                netPnl = net,
                brokerPnl = broker,
                maxDayLoss = worstDay,
                days = days.sortedByDescending { it.date }
            )
        }
    }

    fun runForwardTest(
        hourlyCandles: List<Candle>,
        presets: List<NoWickPresetParams>,
        startMs: Long,
        singleMode: Boolean,
        cfg: NoWickSearchConfig,
        barsByStep: Map<Int, List<Candle>> = emptyMap(),
        minuteArchive: PackedMinuteArchive? = null
    ): ForwardTestResult {
        if (presets.isEmpty()) {
            return ForwardTestResult("", "", if (singleMode) "Single" else "Independent", emptyList(), null, emptyList())
        }
        val hasMin = minuteArchive != null && minuteArchive.size >= 40
        val aggCache = ConcurrentHashMap<Int, List<Candle>>()
        val allEndMs = if (hasMin) minuteArchive!!.lastMs else {
            (barsByStep.values.flatten().maxOfOrNull { it.openTimeMs } ?: hourlyCandles.lastOrNull()?.openTimeMs ?: System.currentTimeMillis())
        }
        val effStartMs = startMs.coerceAtMost(allEndMs)

        val tradesByPreset = LinkedHashMap<NoWickPresetParams, List<ClosedNoWickTrade>>()
        for ((step, stepPresets) in presets.groupBy { it.step }) {
            val prep = if (hasMin) {
                PreparedStepSeries.fromPackedMinutes(minuteArchive!!, step)
            } else {
                val bars = resolveBarsForStep(step, hourlyCandles, barsByStep, aggCache)
                val effStep = bars.firstOrNull()?.minutesCovered?.coerceAtLeast(1) ?: step
                PreparedStepSeries.fromBars(bars, effStep)
            }
            for (p in stepPresets) {
                if (prep.size < p.directionEma + 5) {
                    tradesByPreset[p] = emptyList()
                } else {
                    val sim = simulateTrades(prep, p, cfg, minuteArchive = minuteArchive)
                    tradesByPreset[p] = sim.filter { it.entryMs >= effStartMs }
                }
            }
        }

        val reports = presets.map { p ->
            val tr = tradesByPreset[p].orEmpty()
            val metrics = computePeriodMetrics("Forward", tr, cfg, effStartMs, allEndMs)
            ForwardStrategyReport(
                id = p.id,
                label = p.label,
                params = p,
                metrics = metrics,
                months = buildCalendarMonths(tr)
            )
        }

        val combinedTrades = if (presets.size > 1) {
            val rawAll = tradesByPreset.values.flatten()
                .sortedWith(compareBy<ClosedNoWickTrade> { it.entryMs }.thenBy { it.presetId })
            if (singleMode) {
                val dailyCap = min(5, presets.maxOf { it.cap }.coerceAtLeast(1))
                applySingleModeTrades(rawAll, dailyCap)
            } else rawAll
        } else emptyList()

        val combinedMetrics = if (presets.size > 1) {
            computePeriodMetrics("Combined Forward", combinedTrades, cfg, effStartMs, allEndMs)
        } else null
        val combinedMonths = if (presets.size > 1) buildCalendarMonths(combinedTrades) else emptyList()

        val startStr = Instant.ofEpochMilli(effStartMs).atZone(IST_ZONE).toLocalDate().toString()
        val endStr = Instant.ofEpochMilli(allEndMs).atZone(IST_ZONE).toLocalDate().toString()
        return ForwardTestResult(
            startDate = startStr,
            endDate = endStr,
            mode = if (singleMode) "Single" else "Independent",
            strategies = reports,
            combinedMetrics = combinedMetrics,
            combinedMonths = combinedMonths
        )
    }

    private fun toRawLeg(t: ClosedNoWickTrade): RawTradeLeg = RawTradeLeg(
        id = t.presetId,
        entryMs = t.entryMs,
        entryPrice = t.entryPrice,
        size = if (t.direction == 1) t.qty else -t.qty,
        exitMs = t.exitMs,
        exitPrice = t.exitPrice,
        exitId = t.outcome,
        exitComment = t.outcome,
        brokerPnl = t.brokerPnl,
        mfe = if (t.pnl > 0) t.pnl else 0.0,
        mae = t.worstAdverseWhileOpen,
        slPrice = t.stopPrice.takeIf { it > 0.0 },
        tpPrice = t.targetPrice.takeIf { it > 0.0 }
    )

    fun buildPresetPineCode(templateSource: String, p: NoWickPresetParams, cfg: NoWickSearchConfig): String {
        val hhStart = "%02d00".format(p.startHour)
        val hhEnd = "%02d00".format(p.endHour)
        val values = mapOf(
            "entryMode" to p.mode,
            "trendFilterOn" to (p.filter in listOf("both", "minute")).toString(),
            "directionFilterOn" to (p.filter in listOf("both", "chart")).toString(),
            "directionLength" to p.directionEma.toString(),
            "fastEmaLengthInput" to p.fastEma.toString(),
            "slowEmaLengthInput" to p.slowEma.toString(),
            "requirePricePositionInput" to p.priceSide.toString(),
            "atrLengthInput" to p.atrLen.toString(),
            "stopLossAtrInput" to p.stopAtr.toString(),
            "takeProfitAtrInput" to (p.stopAtr * p.rr).toString(),
            "riskAmount" to cfg.riskUsdt.toString(),
            "breakEvenOn" to (p.beR > 0.0).toString(),
            "breakEvenR" to (if (p.beR > 0.0) p.beR else 2.0).toString(),
            "dailyMaxTrades" to p.cap.toString(),
            "tradeHours" to "$hhStart-$hhEnd",
            "tradeDays" to p.days,
            "sessionLevelsOnly" to p.levelsOnly.toString(),
            "maxUntappedLevelsInput" to p.levels.toString(),
            "wickToleranceTicksInput" to p.wickTicks.toString(),
            "chartTimeframeStep" to p.step.toString()
        )
        val cleaned = templateSource.replace(Regex("^//\\s*@nw_step:\\d+\\s*\\r?\\n"), "")
        val applied = PineInputParser.applyPineInputs(cleaned, values)
        return "// @nw_step:${p.step}\n$applied"
    }

    fun buildCombinedPineCode(combined: CombinedPresetResult, cfg: NoWickSearchConfig): String {
        val isSingle = combined.mode.equals("Single", ignoreCase = true)
        val sb = StringBuilder()
        sb.appendLine("//@version=6")
        sb.appendLine("strategy(\"Combined ${combined.id}\", overlay=true, initial_capital=${cfg.capital.toInt()}, default_qty_type=strategy.fixed)")
        sb.appendLine("string G_ACC = \"01 / Combined Account\"")
        sb.appendLine("float riskAmount = input.float(${cfg.riskUsdt}, \"Fixed risk per trade\", minval=1, group=G_ACC)")
        sb.appendLine("bool combineSingleMode = input.bool($isSingle, \"Single-position non-overlapping mode\", group=G_ACC)")
        combined.presetParams.forEachIndexed { index, p ->
            val n = index + 1
            val g = "G_S$n"
            val hhStart = "%02d00".format(p.startHour)
            val hhEnd = "%02d00".format(p.endHour)
            sb.appendLine("string $g = \"Sleeve $n (${p.id})\"")
            sb.appendLine("int s${n}_step = input.int(${p.step}, \"S$n Timeframe (min)\", minval=1, group=$g)")
            sb.appendLine("string s${n}_hours = input.session(\"$hhStart-$hhEnd\", \"S$n Session IST\", group=$g)")
            sb.appendLine("string s${n}_mode = input.string(\"${p.mode}\", \"S$n Entry mode\", options=[\"Tap level\", \"Retest candle close\"], group=$g)")
            sb.appendLine("int s${n}_cap = input.int(${p.cap}, \"S$n Daily max entries\", minval=1, maxval=10, group=$g)")
            sb.appendLine("float s${n}_rr = input.float(${p.rr}, \"S$n Target R\", minval=0.5, step=0.25, group=$g)")
            sb.appendLine("float s${n}_stopAtr = input.float(${p.stopAtr}, \"S$n Stop ATR\", minval=0.25, step=0.25, group=$g)")
            sb.appendLine("int s${n}_atrLen = input.int(${p.atrLen}, \"S$n ATR length\", minval=2, group=$g)")
            sb.appendLine("float s${n}_beR = input.float(${p.beR}, \"S$n BE trigger (0=off)\", minval=0, step=0.5, group=$g)")
            sb.appendLine("string s${n}_filter = input.string(\"${p.filter}\", \"S$n Filter mode\", options=[\"both\", \"chart\", \"minute\", \"none\"], group=$g)")
            sb.appendLine("int s${n}_dirEma = input.int(${p.directionEma}, \"S$n Chart EMA\", minval=10, group=$g)")
            sb.appendLine("int s${n}_fastEma = input.int(${p.fastEma}, \"S$n Fast EMA\", minval=2, group=$g)")
            sb.appendLine("int s${n}_slowEma = input.int(${p.slowEma}, \"S$n Slow EMA\", minval=3, group=$g)")
            sb.appendLine("int s${n}_levels = input.int(${p.levels}, \"S$n Max levels\", minval=1, maxval=50, group=$g)")
            sb.appendLine("int s${n}_wickTicks = input.int(${p.wickTicks}, \"S$n Wick ticks\", minval=0, group=$g)")
            sb.appendLine("string s${n}_days = input.string(\"${p.days}\", \"S$n Trade days\", group=$g)")
            sb.appendLine("bool s${n}_levelsOnly = input.bool(${p.levelsOnly}, \"S$n Session levels only\", group=$g)")
            sb.appendLine("bool s${n}_priceSide = input.bool(${p.priceSide}, \"S$n Close on trend side\", group=$g)")
        }
        sb.appendLine("float smaRef = ta.sma(close, 20)")
        sb.appendLine("plot(smaRef, \"Combined Ref\", color=color.teal, linewidth=1)")
        return sb.toString()
    }

    fun parseCombinedSingleModeFromPine(code: String): Boolean {
        if (code.isBlank()) return false
        val inputs = PineInputParser.parsePineInputs(code).associate { it.variable to it.value }
        return inputs["combineSingleMode"]?.equals("true", ignoreCase = true) ?: false
    }

    fun parseRiskFromPine(code: String, fallback: Double = 100.0): Double {
        val inputs = PineInputParser.parsePineInputs(code).associate { it.variable to it.value }
        return inputs["riskAmount"]?.toDoubleOrNull()?.coerceIn(5.0, 10_000.0) ?: fallback
    }

    fun parsePresetParamsFromPine(code: String): List<NoWickPresetParams> {
        if (code.isBlank()) return emptyList()
        val inputs = PineInputParser.parsePineInputs(code).associate { it.variable to it.value }
        if (inputs.containsKey("s1_rr") || inputs.containsKey("s1_stopAtr")) {
            val sleeves = mutableListOf<NoWickPresetParams>()
            for (n in 1..6) {
                val rr = inputs["s${n}_rr"]?.toDoubleOrNull() ?: break
                val step = inputs["s${n}_step"]?.toIntOrNull() ?: 15
                val mode = inputs["s${n}_mode"] ?: "Tap level"
                val cap = inputs["s${n}_cap"]?.toIntOrNull() ?: 4
                val stopAtr = inputs["s${n}_stopAtr"]?.toDoubleOrNull() ?: 1.0
                val atrLen = inputs["s${n}_atrLen"]?.toIntOrNull() ?: 14
                val beR = inputs["s${n}_beR"]?.toDoubleOrNull() ?: 0.0
                val filter = inputs["s${n}_filter"] ?: "both"
                val dirEma = inputs["s${n}_dirEma"]?.toIntOrNull() ?: 200
                val fastEma = inputs["s${n}_fastEma"]?.toIntOrNull() ?: 9
                val slowEma = inputs["s${n}_slowEma"]?.toIntOrNull() ?: 21
                val levels = inputs["s${n}_levels"]?.toIntOrNull() ?: 3
                val wickTicks = inputs["s${n}_wickTicks"]?.toIntOrNull() ?: 1
                val days = inputs["s${n}_days"] ?: "23456"
                val levelsOnly = inputs["s${n}_levelsOnly"]?.equals("true", true) ?: false
                val priceSide = inputs["s${n}_priceSide"]?.equals("true", true) ?: false
                val hours = (inputs["s${n}_hours"] ?: "0800-2300").split("-")
                val sh = hours.getOrNull(0)?.take(2)?.toIntOrNull() ?: 8
                val eh = hours.getOrNull(1)?.take(2)?.toIntOrNull() ?: 23
                sleeves.add(
                    NoWickPresetParams(
                        id = "S$n", step = step, mode = mode, startHour = sh, endHour = eh,
                        cap = cap, rr = rr, stopAtr = stopAtr, atrLen = atrLen, beR = beR,
                        filter = filter, directionEma = dirEma, fastEma = fastEma, slowEma = slowEma,
                        levels = levels, wickTicks = wickTicks, days = days, levelsOnly = levelsOnly, priceSide = priceSide
                    )
                )
            }
            return sleeves
        }
        if (inputs.containsKey("entryMode") && inputs.containsKey("stopLossAtrInput")) {
            val titleName = PineInputParser.pineTitle(code).name.ifBlank { "NW" }
            val metaStep = Regex("//\\s*@nw_step:(\\d+)").find(code)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val stopAtr = inputs["stopLossAtrInput"]?.toDoubleOrNull() ?: 1.0
            val tpAtr = inputs["takeProfitAtrInput"]?.toDoubleOrNull() ?: (stopAtr * 2.0)
            val rr = if (stopAtr > 0.0) tpAtr / stopAtr else 2.0
            val hours = (inputs["tradeHours"] ?: "0800-2300").split("-")
            val sh = hours.getOrNull(0)?.take(2)?.toIntOrNull() ?: 8
            val eh = hours.getOrNull(1)?.take(2)?.toIntOrNull() ?: 23
            val trendOn = inputs["trendFilterOn"]?.equals("true", true) ?: true
            val dirOn = inputs["directionFilterOn"]?.equals("true", true) ?: true
            val filter = when {
                trendOn && dirOn -> "both"
                trendOn -> "minute"
                dirOn -> "chart"
                else -> "none"
            }
            val beOn = inputs["breakEvenOn"]?.equals("true", true) ?: true
            val beR = if (beOn) (inputs["breakEvenR"]?.toDoubleOrNull() ?: 1.5) else 0.0
            return listOf(
                NoWickPresetParams(
                    id = titleName.take(12),
                    step = metaStep ?: inputs["nw_step"]?.toIntOrNull() ?: inputs["chartTimeframeStep"]?.toIntOrNull() ?: 15,
                    mode = inputs["entryMode"] ?: "Tap level",
                    startHour = sh,
                    endHour = eh,
                    cap = inputs["dailyMaxTrades"]?.toIntOrNull() ?: 4,
                    rr = rr,
                    stopAtr = stopAtr,
                    atrLen = inputs["atrLengthInput"]?.toIntOrNull() ?: 14,
                    beR = beR,
                    filter = filter,
                    directionEma = inputs["directionLength"]?.toIntOrNull() ?: 200,
                    fastEma = inputs["fastEmaLengthInput"]?.toIntOrNull() ?: 9,
                    slowEma = inputs["slowEmaLengthInput"]?.toIntOrNull() ?: 21,
                    levels = inputs["maxUntappedLevelsInput"]?.toIntOrNull() ?: 3,
                    wickTicks = inputs["wickToleranceTicksInput"]?.toIntOrNull() ?: 1,
                    days = inputs["tradeDays"] ?: "23456",
                    levelsOnly = inputs["sessionLevelsOnly"]?.equals("true", true) ?: false,
                    priceSide = inputs["requirePricePositionInput"]?.equals("true", true) ?: false
                )
            )
        }
        return emptyList()
    }

    private fun aggregate(source: List<Candle>, tfMinutes: Int): List<Candle> {
        val bucketMs = tfMinutes * 60_000L
        val grouped = ArrayList<Candle>(source.size / 2 + 1)
        var curBucket = Long.MIN_VALUE
        var o = 0.0
        var h = Double.NEGATIVE_INFINITY
        var l = Double.POSITIVE_INFINITY
        var c = 0.0
        var vol = 0.0
        var count = 0
        for (bar in source) {
            val b = (bar.openTimeMs / bucketMs) * bucketMs
            if (b != curBucket) {
                if (curBucket != Long.MIN_VALUE) {
                    grouped.add(Candle(curBucket, o, h, l, c, vol, count, false))
                }
                curBucket = b
                o = bar.open
                h = bar.high
                l = bar.low
                c = bar.close
                vol = bar.volume
                count = bar.minutesCovered
            } else {
                h = max(h, bar.high)
                l = min(l, bar.low)
                c = bar.close
                vol += bar.volume
                count += bar.minutesCovered
            }
        }
        if (curBucket != Long.MIN_VALUE) {
            grouped.add(Candle(curBucket, o, h, l, c, vol, count, false))
        }
        return grouped
    }

    private fun emaArray(close: DoubleArray, len: Int): DoubleArray {
        val out = DoubleArray(close.size)
        if (close.isEmpty()) return out
        val alpha = 2.0 / (len + 1.0)
        var prev = close[0]
        out[0] = prev
        for (i in 1 until close.size) {
            prev = close[i] * alpha + prev * (1.0 - alpha)
            out[i] = prev
        }
        return out
    }

    private fun atrArray(high: DoubleArray, low: DoubleArray, close: DoubleArray, len: Int): DoubleArray {
        val out = DoubleArray(close.size)
        if (close.isEmpty()) return out
        var prevAtr = high[0] - low[0]
        out[0] = prevAtr
        for (i in 1 until close.size) {
            val tr = max(
                high[i] - low[i],
                max(abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1]))
            )
            prevAtr = (prevAtr * (len - 1) + tr) / len
            out[i] = prevAtr
        }
        return out
    }

    /**
     * Walks 1-minute packed closes linearly with O(1) state and samples the exact completed
     * 1-minute EMA value at each chart bar's close timestamp (`openMs + stepMinutes * 60_000L`).
     */
    private fun sampleMinuteEmaAtBars(
        archive: PackedMinuteArchive,
        barOpenMs: LongArray,
        stepMinutes: Int,
        len: Int
    ): DoubleArray {
        val out = DoubleArray(barOpenMs.size)
        if (archive.size == 0 || barOpenMs.isEmpty()) return out
        val alpha = 2.0 / (len + 1.0)
        var ema = archive.closeCents[0] / archive.priceScale.toDouble()
        var mIdx = 0
        val mTotal = archive.size
        val stepMs = stepMinutes.coerceAtLeast(1) * 60_000L

        for (bi in barOpenMs.indices) {
            val targetCloseEndMs = barOpenMs[bi] + stepMs
            while (mIdx < mTotal && archive.openMs[mIdx] < targetCloseEndMs) {
                val c = archive.closeCents[mIdx] / archive.priceScale.toDouble()
                ema = if (mIdx == 0) c else c * alpha + ema * (1.0 - alpha)
                mIdx++
            }
            out[bi] = ema
        }
        return out
    }
}
