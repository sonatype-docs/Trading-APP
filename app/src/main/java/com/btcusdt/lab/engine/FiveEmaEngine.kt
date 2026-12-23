package com.btcusdt.lab.engine

import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.FiveEmaCandidateResult
import com.btcusdt.lab.model.FiveEmaConfig
import com.btcusdt.lab.model.FiveEmaMatrixConfig
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.Mt5EaHudTelemetry
import com.btcusdt.lab.model.Mt5Snapshot
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 5 EMA Breakout Engine:
 * - SHORT (5m default): Candle closes above EMA without touching (low > ema) -> Sell Stop at trigger low, SL = trigger high, TP = 5.0R.
 * - BUY (15m default): Candle closes below EMA without touching (high < ema) -> Buy Stop at trigger high, SL = trigger low, TP = 5.0R.
 * - Pending order stays valid until a newer trigger candle forms or expiryBars pass.
 * - Daily cap: 5 total entries per IST day combined, max 1 open position at a time.
 */
object FiveEmaEngine {

    class BarSeries(
        val openMs: LongArray,
        val open: DoubleArray,
        val high: DoubleArray,
        val low: DoubleArray,
        val close: DoubleArray,
        val volume: DoubleArray = DoubleArray(openMs.size)
    ) {
        val size: Int get() = openMs.size

        fun ema(length: Int): DoubleArray {
            val out = DoubleArray(size) { Double.NaN }
            if (size == 0 || length <= 0) return out
            if (length == 1) {
                for (i in 0 until size) out[i] = close[i]
                return out
            }
            val k = 2.0 / (length + 1.0)
            var prev = close[0]
            out[0] = prev
            for (i in 1 until size) {
                prev = close[i] * k + prev * (1.0 - k)
                out[i] = prev
            }
            return out
        }

        fun atr(period: Int = 14): DoubleArray {
            val out = DoubleArray(size)
            if (size == 0) return out
            val p = period.coerceAtLeast(1)
            var sumTr = 0.0
            for (i in 0 until size) {
                val tr = if (i == 0) {
                    high[i] - low[i]
                } else {
                    max(high[i] - low[i], max(abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1])))
                }
                if (i < p) {
                    sumTr += tr
                    out[i] = sumTr / (i + 1)
                } else {
                    out[i] = (out[i - 1] * (p - 1) + tr) / p
                }
            }
            return out
        }

        fun volumeSma(period: Int = 20): DoubleArray {
            val out = DoubleArray(size)
            if (size == 0) return out
            val p = period.coerceAtLeast(1)
            var sum = 0.0
            for (i in 0 until size) {
                sum += volume[i]
                if (i >= p) sum -= volume[i - p]
                out[i] = sum / min(i + 1, p)
            }
            return out
        }
    }

    fun buildSeries(hourly: List<Candle>, minuteArchive: PackedMinuteArchive?, tfMinutes: Int): BarSeries {
        val tf = tfMinutes.coerceAtLeast(1)
        val stepMs = tf * 60_000L
        if (minuteArchive != null && minuteArchive.size > 0) {
            val n = minuteArchive.size
            // Keep the aggregation primitive-only. Boxed ArrayList<Double> values for a
            // multi-year M1 archive can exceed the Android heap during live refresh.
            var cap = (n / tf + 16).coerceAtLeast(16)
            var oMs = LongArray(cap)
            var op = DoubleArray(cap)
            var hi = DoubleArray(cap)
            var lo = DoubleArray(cap)
            var cl = DoubleArray(cap)
            var vo = DoubleArray(cap)
            var count = 0
            var curBucket = Long.MIN_VALUE
            var curO = 0.0; var curH = 0.0; var curL = 0.0; var curC = 0.0
            val scale = minuteArchive.priceScale.toDouble()
            val tVols = minuteArchive.tickVolumes
            var curV = 0.0

            fun ensureCapacity() {
                if (count < cap) return
                val next = (cap * 2).coerceAtMost(n.coerceAtLeast(cap + 1))
                oMs = oMs.copyOf(next)
                op = op.copyOf(next)
                hi = hi.copyOf(next)
                lo = lo.copyOf(next)
                cl = cl.copyOf(next)
                vo = vo.copyOf(next)
                cap = next
            }

            for (i in 0 until n) {
                val ms = minuteArchive.openMs[i]
                val bucket = (ms / stepMs) * stepMs
                val mO = minuteArchive.openCents[i] / scale
                val mH = minuteArchive.highCents[i] / scale
                val mL = minuteArchive.lowCents[i] / scale
                val mC = minuteArchive.closeCents[i] / scale
                val mV = if (tVols != null && i < tVols.size) tVols[i].toDouble() else 1.0
                if (bucket != curBucket) {
                    if (curBucket != Long.MIN_VALUE) {
                        ensureCapacity()
                        oMs[count] = curBucket; op[count] = curO; hi[count] = curH
                        lo[count] = curL; cl[count] = curC; vo[count] = curV; count++
                    }
                    curBucket = bucket; curO = mO; curH = mH; curL = mL; curC = mC; curV = mV
                } else {
                    if (mH > curH) curH = mH
                    if (mL < curL) curL = mL
                    curC = mC
                    curV += mV
                }
            }
            if (curBucket != Long.MIN_VALUE) {
                ensureCapacity()
                oMs[count] = curBucket; op[count] = curO; hi[count] = curH
                lo[count] = curL; cl[count] = curC; vo[count] = curV; count++
            }
            return BarSeries(
                oMs.copyOf(count), op.copyOf(count), hi.copyOf(count),
                lo.copyOf(count), cl.copyOf(count), vo.copyOf(count)
            )
        }
        if (hourly.isEmpty()) return BarSeries(LongArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0))
        return BarSeries(
            LongArray(hourly.size) { hourly[it].openTimeMs },
            DoubleArray(hourly.size) { hourly[it].open },
            DoubleArray(hourly.size) { hourly[it].high },
            DoubleArray(hourly.size) { hourly[it].low },
            DoubleArray(hourly.size) { hourly[it].close },
            DoubleArray(hourly.size) { hourly[it].volume }
        )
    }

    private fun parseDateBoundMs(dateStr: String, endOfDay: Boolean): Long? {
        val s = dateStr.trim()
        if (s.isEmpty()) return null
        return runCatching {
            val ld = java.time.LocalDate.parse(s)
            val ldt = if (endOfDay) ld.atTime(23, 59, 59, 999_000_000) else ld.atStartOfDay()
            ldt.toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
    }

    private fun calcOrderQty(cfg: FiveEmaConfig, plannedEntry: Double, plannedStop: Double): Double {
        if (cfg.sizingMode == "Risk per trade") {
            val riskPerUnit = abs(plannedEntry - plannedStop)
            if (riskPerUnit <= 1e-9) return 0.0
            val step = cfg.quantityStep.coerceAtLeast(0.001)
            val rawQty = cfg.riskPerTrade.coerceAtLeast(0.01) / riskPerUnit
            return floor(rawQty / step) * step
        }
        return cfg.orderQuantity.coerceAtLeast(0.001) * 100.0
    }

    private fun isWeekendMs(ms: Long): Boolean {
        val d = Math.floorDiv(ms, 86_400_000L).toInt()
        val dow = ((d + 4) % 7 + 7) % 7
        return dow == 0 || dow == 6
    }

    private fun inSession(ms: Long, filter: String): Boolean {
        if (filter == "ALL") return true
        val istHour = (((ms + 19_800_000L) / 3_600_000L) % 24L).toInt()
        return when (filter) {
            "LDN_NY" -> istHour in 12..22
            "LDN_NY_14_22" -> istHour in 14..21
            "LONDON" -> istHour in 12..17
            "NY" -> istHour in 18..23
            else -> true
        }
    }

    private fun isAllowedDay(ms: Long, allowedDays: String): Boolean {
        val spec = allowedDays.trim()
        if (spec.isEmpty()) return true
        val d = Math.floorDiv(ms + 19_800_000L, 86_400_000L)
        val dow = (((d + 4) % 7 + 7) % 7).toInt() // 0=Sun..6=Sat
        return ",$spec,".contains(",$dow,")
    }

    fun simulateLegs(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        cfg: FiveEmaConfig
    ): List<RawTradeLeg> {
        val shortBars = buildSeries(hourly, minuteArchive, cfg.shortTimeframeMinutes)
        val buyBars = if (cfg.buyTimeframeMinutes == cfg.shortTimeframeMinutes) shortBars
        else buildSeries(hourly, minuteArchive, cfg.buyTimeframeMinutes)
        val htfBars = if (cfg.useHtfTrend) buildSeries(hourly, minuteArchive, cfg.htfTimeframeMinutes) else null

        val allLegs = simulateOnSeries(shortBars, buyBars, cfg, minuteArchive, htfBars)
        val startBound = parseDateBoundMs(cfg.startDate, endOfDay = false)
        val endBound = parseDateBoundMs(cfg.endDate, endOfDay = true)
        return if (startBound == null && endBound == null) allLegs else allLegs.filter {
            (startBound == null || it.entryMs >= startBound) && (endBound == null || it.entryMs <= endBound)
        }
    }

    fun simulateOnSeries(
        shortBars: BarSeries,
        buyBars: BarSeries,
        cfg: FiveEmaConfig,
        minuteArchive: PackedMinuteArchive? = null,
        htfBars: BarSeries? = null
    ): List<RawTradeLeg> {
        if (shortBars.size < 3 && buyBars.size < 3) return emptyList()
        val shortEma = shortBars.ema(cfg.emaLength)
        val buyEma = if (buyBars === shortBars) shortEma else buyBars.ema(cfg.emaLength)
        val shortAtr = if (cfg.minAtrMult > 0.0 || cfg.maxAtrMult > 0.0 || cfg.minEmaGapAtr > 0.0) shortBars.atr(14) else DoubleArray(0)
        val buyAtr = if (buyBars === shortBars) shortAtr else if (cfg.minAtrMult > 0.0 || cfg.maxAtrMult > 0.0 || cfg.minEmaGapAtr > 0.0) buyBars.atr(14) else DoubleArray(0)
        val shortVolSma = if (cfg.minVolMult > 0.0) shortBars.volumeSma(20) else DoubleArray(0)
        val buyVolSma = if (buyBars === shortBars) shortVolSma else if (cfg.minVolMult > 0.0) buyBars.volumeSma(20) else DoubleArray(0)
        val htfEma = if (cfg.useHtfTrend && htfBars != null) htfBars.ema(cfg.htfEmaLength) else DoubleArray(0)
        val htfStepMs = cfg.htfTimeframeMinutes.coerceAtLeast(1) * 60_000L
        val shortStepMs = cfg.shortTimeframeMinutes.coerceAtLeast(1) * 60_000L
        val buyStepMs = cfg.buyTimeframeMinutes.coerceAtLeast(1) * 60_000L

        val legs = ArrayList<RawTradeLeg>(256)
        val rr = cfg.rewardRisk.coerceAtLeast(0.1)
        val spreadPts = cfg.spreadPoints.coerceAtLeast(0.0)
        val commRate = (cfg.commissionPercent.coerceAtLeast(0.0)) / 100.0

        var posDir = 0
        var posEntry = 0.0
        var posEntryMs = 0L
        var posInitRisk = 0.0
        var posQty = 0.0
        var posSl = 0.0
        var posOrigSl = 0.0
        var posTp = 0.0
        var posHigh = 0.0
        var posLow = 0.0
        var posTfStepMs = shortStepMs
        var posIsReentry = false
        var breakEvenTriggered = false
        var profitLockTriggered = false
        var favorableExtreme = Double.NaN

        // Pending setup
        var pendingDir = 0 // 1 = BUY, -1 = SHORT
        var pendingTrigger = 0.0
        var pendingSl = 0.0
        var pendingTp = 0.0
        var pendingExpiresAtMs = Long.MAX_VALUE
        var pendingTfStepMs = shortStepMs
        var pendingIsReentry = false
        var pendingSetMs = -1L

        var curIstDay = -1
        var dayEntries = 0
        var dayLosses = 0
        var tradeSeq = 0

        fun recordExit(exitMs: Long, exitP: Double, isSl: Boolean) {
            val gross = posDir * (exitP - posEntry) * posQty
            val comm = (posEntry + exitP) * posQty * commRate
            val net = gross - comm
            val isLockExit = isSl && profitLockTriggered && (posDir * (exitP - posEntry) > 1e-6)
            val isBeExit = isSl && !isLockExit && breakEvenTriggered && (abs(exitP - posEntry) <= posInitRisk * 0.15 || abs(net) < 10.0)
            if (isSl && !isBeExit && !isLockExit) dayLosses++
            tradeSeq++
            val sideTag = if (posDir > 0) "L" else "S"
            val exitLabel = when {
                isLockExit -> "Lock +${cfg.beLockProfitR}R@${cfg.beLockTriggerR}R"
                isBeExit -> "BE"
                isSl -> "SL"
                else -> "TP"
            }
            legs.add(
                RawTradeLeg(
                    id = "EMA5-$tradeSeq-$sideTag",
                    entryMs = posEntryMs,
                    entryPrice = posEntry,
                    size = if (posDir > 0) posQty else -posQty,
                    exitMs = exitMs,
                    exitPrice = exitP,
                    exitId = when {
                        isLockExit -> "LOCK"
                        isBeExit -> "BE"
                        isSl -> "SL"
                        else -> "TP"
                    },
                    exitComment = exitLabel,
                    brokerPnl = net,
                    mfe = (if (posDir > 0) max(0.0, posHigh - posEntry) else max(0.0, posEntry - posLow)) * posQty,
                    mae = (if (posDir > 0) max(0.0, posEntry - posLow) else max(0.0, posHigh - posEntry)) * posQty,
                    highWhileOpen = posHigh,
                    lowWhileOpen = posLow,
                    slPrice = posOrigSl,
                    tpPrice = posTp
                )
            )
            posDir = 0
            breakEvenTriggered = false
            profitLockTriggered = false
            favorableExtreme = Double.NaN
        }

        fun checkDayReset(ms: Long) {
            val istDay = ((ms + 19_800_000L) / 86_400_000L).toInt()
            if (istDay != curIstDay) {
                curIstDay = istDay
                dayEntries = 0
                dayLosses = 0
            }
        }

        fun evalBar(ms: Long, o: Double, h: Double, l: Double, c: Double) {
            checkDayReset(ms)

            // 1. Evaluate open position exits
            if (posDir != 0) {
                if (h > posHigh) posHigh = h
                if (l < posLow) posLow = l
                val hitSl = if (posDir > 0) l <= posSl else h >= posSl
                val hitTp = if (posDir > 0) h >= posTp else l <= posTp
                if (hitSl || hitTp) {
                    val exitP = if (hitSl) {
                        if (posDir > 0) min(o, posSl) else max(o, posSl)
                    } else {
                        if (posDir > 0) max(o, posTp) else min(o, posTp)
                    }
                    val exitedDir = posDir
                    val exitedEntry = posEntry
                    val exitedOrigSl = posOrigSl
                    val exitedTp = posTp
                    val exitedTfMs = posTfStepMs
                    val wasReentry = posIsReentry
                    val hadBeOrLock = breakEvenTriggered || profitLockTriggered
                    recordExit(ms, exitP, isSl = hitSl)
                    if (hitSl && !hadBeOrLock && !wasReentry && cfg.slReentryCandles > 0 && pendingDir == 0) {
                        pendingDir = exitedDir
                        pendingTrigger = exitedEntry
                        pendingSl = exitedOrigSl
                        pendingTp = exitedTp
                        pendingTfStepMs = exitedTfMs
                        pendingIsReentry = true
                        pendingSetMs = ms
                        val barStart = (ms / exitedTfMs) * exitedTfMs
                        pendingExpiresAtMs = barStart + exitedTfMs * (1 + cfg.slReentryCandles)
                    }
                } else if (posInitRisk > 0.0) {
                    favorableExtreme = if (posDir > 0) max(favorableExtreme, h) else min(favorableExtreme, l)
                    if (cfg.beOverrideMode != "NO_BE") {
                        if (cfg.moveStopToBreakEven && !breakEvenTriggered) {
                            val reached = if (posDir > 0) h >= posEntry + posInitRisk * cfg.breakEvenTriggerR
                            else l <= posEntry - posInitRisk * cfg.breakEvenTriggerR
                            if (reached) breakEvenTriggered = true
                        }
                        if (cfg.moveStopToBreakEven && breakEvenTriggered) {
                            posSl = if (posDir > 0) max(posSl, posEntry) else min(posSl, posEntry)
                        }
                        if (cfg.beOverrideMode == "PROFIT_LOCK" && cfg.beLockTriggerR > 0.0) {
                            val reached = if (posDir > 0) h >= posEntry + posInitRisk * cfg.beLockTriggerR
                            else l <= posEntry - posInitRisk * cfg.beLockTriggerR
                            if (reached) profitLockTriggered = true
                            if (profitLockTriggered) {
                                val lockSl = if (posDir > 0) posEntry + posInitRisk * cfg.beLockProfitR
                                else posEntry - posInitRisk * cfg.beLockProfitR
                                posSl = if (posDir > 0) max(posSl, lockSl) else min(posSl, lockSl)
                            }
                        }
                    }
                    if (cfg.enableTrailingStop) {
                        val trOn = if (posDir > 0) favorableExtreme >= posEntry + posInitRisk * cfg.trailStartR
                        else favorableExtreme <= posEntry - posInitRisk * cfg.trailStartR
                        if (trOn) {
                            val cand = if (posDir > 0) favorableExtreme - cfg.trailingDistance else favorableExtreme + cfg.trailingDistance
                            posSl = if (posDir > 0) max(posSl, min(cand, posTp - cfg.tickSize)) else min(posSl, max(cand, posTp + cfg.tickSize))
                        }
                    }
                }
            }

            // 2. Evaluate pending entry if flat
            if (posDir == 0 && pendingDir != 0 && !(pendingIsReentry && pendingSetMs == ms)) {
                if (ms >= pendingExpiresAtMs) {
                    pendingDir = 0
                } else {
                    val dailyOk = (cfg.dailyMaxEntries <= 0 || dayEntries < cfg.dailyMaxEntries) &&
                        (cfg.dailyMaxLosses <= 0 || dayLosses < cfg.dailyMaxLosses)
                    val wkndOk = !cfg.weekdaysOnly || !isWeekendMs(ms)
                    if (dailyOk && wkndOk && inSession(ms, cfg.sessionFilter) && isAllowedDay(ms, cfg.allowedDays)) {
                        val triggered = if (pendingDir > 0) h >= pendingTrigger else l <= pendingTrigger
                        if (triggered) {
                            val actualEntry = if (pendingDir > 0) max(o, pendingTrigger) else min(o, pendingTrigger)
                            val validTp = if (pendingDir > 0) pendingTp > actualEntry else pendingTp < actualEntry
                            val validSl = if (pendingDir > 0) pendingSl < actualEntry else pendingSl > actualEntry
                            if (validTp && validSl) {
                                val qty = calcOrderQty(cfg, actualEntry, pendingSl)
                                if (qty > 0.0) {
                                    posDir = pendingDir
                                    posEntry = actualEntry
                                    posEntryMs = ms
                                    posInitRisk = abs(actualEntry - pendingSl)
                                    posQty = qty
                                    posSl = pendingSl
                                    posOrigSl = pendingSl
                                    posTp = pendingTp
                                    posHigh = h
                                    posLow = l
                                    posTfStepMs = pendingTfStepMs
                                    posIsReentry = pendingIsReentry
                                    breakEvenTriggered = false
                                    profitLockTriggered = false
                                    favorableExtreme = actualEntry
                                    dayEntries++
                                    pendingDir = 0
                                    pendingIsReentry = false

                                    val hitSl = if (posDir > 0) l <= posSl else h >= posSl
                                    val hitTp = if (posDir > 0) h >= posTp else l <= posTp
                                    if (hitSl) {
                                        val exDir = posDir; val exEntry = posEntry; val exOrigSl = posOrigSl; val exTp = posTp; val exTf = posTfStepMs; val wasRe = posIsReentry
                                        recordExit(ms, posSl, isSl = true)
                                        if (!wasRe && cfg.slReentryCandles > 0 && pendingDir == 0) {
                                            pendingDir = exDir
                                            pendingTrigger = exEntry
                                            pendingSl = exOrigSl
                                            pendingTp = exTp
                                            pendingTfStepMs = exTf
                                            pendingIsReentry = true
                                            pendingSetMs = ms
                                            pendingExpiresAtMs = (ms / exTf) * exTf + exTf * (1 + cfg.slReentryCandles)
                                        }
                                    }
                                    else if (hitTp) recordExit(ms, posTp, isSl = false)
                                }
                            } else {
                                pendingDir = 0
                            }
                        }
                    }
                }
            }
        }

        // Walk through shortBars / minuteArchive and detect closed shortBars & buyBars signals
        var sIdx = 0
        var bIdx = 0
        var sHtfIdx = 0
        var bHtfIdx = 0
        val use1m = cfg.useIntrabar1m && minuteArchive != null && minuteArchive.size > 0
        val total1m = minuteArchive?.size ?: 0
        var mIdx = 0

        fun htfEmaForShort(sigCloseMs: Long): Double {
            if (!cfg.useHtfTrend || htfBars == null || htfEma.isEmpty()) return Double.NaN
            while (sHtfIdx + 1 < htfBars.size && htfBars.openMs[sHtfIdx + 1] + htfStepMs <= sigCloseMs) sHtfIdx++
            return if (sHtfIdx < htfBars.size && htfBars.openMs[sHtfIdx] + htfStepMs <= sigCloseMs) htfEma[sHtfIdx] else Double.NaN
        }

        fun htfEmaForBuy(sigCloseMs: Long): Double {
            if (!cfg.useHtfTrend || htfBars == null || htfEma.isEmpty()) return Double.NaN
            while (bHtfIdx + 1 < htfBars.size && htfBars.openMs[bHtfIdx + 1] + htfStepMs <= sigCloseMs) bHtfIdx++
            return if (bHtfIdx < htfBars.size && htfBars.openMs[bHtfIdx] + htfStepMs <= sigCloseMs) htfEma[bHtfIdx] else Double.NaN
        }

        fun passesPreTradeFilters(
            isShort: Boolean,
            o: Double, h: Double, l: Double, c: Double,
            emaVal: Double, atrVal: Double, volVal: Double, volSmaVal: Double, htfVal: Double
        ): Boolean {
            val risk = h - l
            if (risk <= 1e-6) return false
            if (cfg.maxSpreadPctOfRisk > 0.0 && spreadPts / risk > cfg.maxSpreadPctOfRisk) return false
            if (atrVal > 0.0) {
                if (cfg.minAtrMult > 0.0 && risk < atrVal * cfg.minAtrMult) return false
                if (cfg.maxAtrMult > 0.0 && risk > atrVal * cfg.maxAtrMult) return false
                if (cfg.minEmaGapAtr > 0.0) {
                    val gap = if (isShort) (l - emaVal) else (emaVal - h)
                    if (gap < atrVal * cfg.minEmaGapAtr) return false
                }
            }
            if (cfg.minBodyPct > 0.0 && abs(c - o) / risk < cfg.minBodyPct) return false
            if (cfg.minVolMult > 0.0 && volSmaVal > 0.0 && volVal < volSmaVal * cfg.minVolMult) return false
            if (cfg.useHtfTrend) {
                if (htfVal.isNaN()) return false
                if (isShort && c >= htfVal) return false
                if (!isShort && c <= htfVal) return false
            }
            return true
        }

        fun checkClosedSignals(currentCloseMs: Long) {
            while (sIdx < shortBars.size && shortBars.openMs[sIdx] + shortStepMs <= currentCloseMs) {
                val e = shortEma[sIdx]
                val sigCloseMs = shortBars.openMs[sIdx] + shortStepMs - 1L
                val sessOk = inSession(sigCloseMs, cfg.sessionFilter) && isAllowedDay(sigCloseMs, cfg.allowedDays) && (!cfg.weekdaysOnly || !isWeekendMs(sigCloseMs))
                if (posDir == 0 && sessOk && cfg.shortsEnabled && !e.isNaN() && shortBars.low[sIdx] > e && shortBars.close[sIdx] > e) {
                    val atrV = if (sIdx < shortAtr.size) shortAtr[sIdx] else 0.0
                    val volV = if (sIdx < shortBars.volume.size) shortBars.volume[sIdx] else 0.0
                    val volSmaV = if (sIdx < shortVolSma.size) shortVolSma[sIdx] else 0.0
                    val htfV = htfEmaForShort(sigCloseMs)
                    if (passesPreTradeFilters(true, shortBars.open[sIdx], shortBars.high[sIdx], shortBars.low[sIdx], shortBars.close[sIdx], e, atrV, volV, volSmaV, htfV)) {
                        val rawLow = shortBars.low[sIdx]
                        val rawHigh = shortBars.high[sIdx]
                        val risk = rawHigh - rawLow
                        val slCush = cfg.slCushionR.coerceAtLeast(0.0) * risk
                        val tpTrim = cfg.tpTrimR.coerceAtLeast(0.0) * risk
                        pendingDir = -1
                        pendingTrigger = rawLow
                        pendingSl = rawHigh + spreadPts + slCush
                        pendingTp = (rawLow - risk * rr) + spreadPts + tpTrim
                        pendingTfStepMs = shortStepMs
                        pendingIsReentry = false
                        pendingSetMs = -1L
                        pendingExpiresAtMs = if (cfg.pendingExpiry > 0) {
                            shortBars.openMs[sIdx] + shortStepMs * (cfg.pendingExpiry + 1)
                        } else Long.MAX_VALUE
                    }
                }
                sIdx++
            }
            while (bIdx < buyBars.size && buyBars.openMs[bIdx] + buyStepMs <= currentCloseMs) {
                val e = buyEma[bIdx]
                val sigCloseMs = buyBars.openMs[bIdx] + buyStepMs - 1L
                val sessOk = inSession(sigCloseMs, cfg.sessionFilter) && isAllowedDay(sigCloseMs, cfg.allowedDays) && (!cfg.weekdaysOnly || !isWeekendMs(sigCloseMs))
                if (posDir == 0 && sessOk && cfg.longsEnabled && !e.isNaN() && buyBars.high[bIdx] < e && buyBars.close[bIdx] < e) {
                    val atrV = if (bIdx < buyAtr.size) buyAtr[bIdx] else 0.0
                    val volV = if (bIdx < buyBars.volume.size) buyBars.volume[bIdx] else 0.0
                    val volSmaV = if (bIdx < buyVolSma.size) buyVolSma[bIdx] else 0.0
                    val htfV = htfEmaForBuy(sigCloseMs)
                    if (passesPreTradeFilters(false, buyBars.open[bIdx], buyBars.high[bIdx], buyBars.low[bIdx], buyBars.close[bIdx], e, atrV, volV, volSmaV, htfV)) {
                        val rawHigh = buyBars.high[bIdx]
                        val rawLow = buyBars.low[bIdx]
                        val risk = rawHigh - rawLow
                        val slCush = cfg.slCushionR.coerceAtLeast(0.0) * risk
                        val tpTrim = cfg.tpTrimR.coerceAtLeast(0.0) * risk
                        pendingDir = 1
                        pendingTrigger = rawHigh + spreadPts
                        pendingSl = rawLow - slCush
                        pendingTp = rawHigh + risk * rr - tpTrim
                        pendingTfStepMs = buyStepMs
                        pendingIsReentry = false
                        pendingSetMs = -1L
                        pendingExpiresAtMs = if (cfg.pendingExpiry > 0) {
                            buyBars.openMs[bIdx] + buyStepMs * (cfg.pendingExpiry + 1)
                        } else Long.MAX_VALUE
                    }
                }
                bIdx++
            }
        }

        if (use1m && minuteArchive != null) {
            val scale = minuteArchive.priceScale.toDouble()
            while (mIdx < total1m) {
                val ms = minuteArchive.openMs[mIdx]
                evalBar(
                    ms,
                    minuteArchive.openCents[mIdx] / scale,
                    minuteArchive.highCents[mIdx] / scale,
                    minuteArchive.lowCents[mIdx] / scale,
                    minuteArchive.closeCents[mIdx] / scale
                )
                checkClosedSignals(ms + 60_000L)
                mIdx++
            }
        } else {
            for (i in 0 until shortBars.size) {
                val ms = shortBars.openMs[i]
                evalBar(ms, shortBars.open[i], shortBars.high[i], shortBars.low[i], shortBars.close[i])
                checkClosedSignals(ms + shortStepMs)
            }
        }

        if (posDir != 0) {
            tradeSeq++
            val sideTag = if (posDir > 0) "L" else "S"
            legs.add(
                RawTradeLeg(
                    id = "EMA5-$tradeSeq-$sideTag",
                    entryMs = posEntryMs,
                    entryPrice = posEntry,
                    size = if (posDir > 0) posQty else -posQty,
                    exitMs = null,
                    exitPrice = null,
                    exitId = null,
                    exitComment = "OPEN",
                    brokerPnl = null,
                    mfe = (if (posDir > 0) max(0.0, posHigh - posEntry) else max(0.0, posEntry - posLow)) * posQty,
                    mae = (if (posDir > 0) max(0.0, posEntry - posLow) else max(0.0, posHigh - posEntry)) * posQty,
                    highWhileOpen = posHigh,
                    lowWhileOpen = posLow,
                    slPrice = posSl,
                    tpPrice = posTp
                )
            )
        }

        return legs
    }

    internal data class MatrixMetricQuad(
        val all: PeriodMetricSnapshot,
        val train: PeriodMetricSnapshot,
        val validation: PeriodMetricSnapshot,
        val holdout: PeriodMetricSnapshot
    )

    private class MetricAccum {
        var count = 0
        var eq = 0.0
        var peak = 0.0
        var dd = 0.0
        var curW = 0
        var maxW = 0
        var curL = 0
        var maxL = 0
        var wins = 0
        var losses = 0
        var flat = 0
        var grossW = 0.0
        var grossL = 0.0

        fun add(p: Double) {
            count++
            eq += p
            if (eq > peak) peak = eq
            val d = peak - eq
            if (d > dd) dd = d
            if (p > 0.01) {
                wins++
                grossW += p
                curW++
                curL = 0
                if (curW > maxW) maxW = curW
            } else if (p < -0.01) {
                losses++
                grossL += -p
                curL++
                curW = 0
                if (curL > maxL) maxL = curL
            } else {
                flat++
            }
        }

        fun toSnapshot(): PeriodMetricSnapshot {
            if (count == 0) return PeriodMetricSnapshot(0, 0.0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
            val dec = wins + losses
            val pf = if (grossL > 1e-9) grossW / grossL else if (grossW > 0.0) 99.0 else 0.0
            val wr = if (dec > 0) (wins * 100.0) / dec else 0.0
            return PeriodMetricSnapshot(count, eq, wins, losses, flat, maxW, maxL, dd, pf, wr)
        }
    }

    internal fun simulateMatrixMetricsFast(
        shortBars: BarSeries,
        buyBars: BarSeries,
        shortEma: DoubleArray,
        buyEma: DoubleArray,
        shortAtr: DoubleArray,
        buyAtr: DoubleArray,
        shortVolSma: DoubleArray,
        buyVolSma: DoubleArray,
        htfBars: BarSeries?,
        htfEma: DoubleArray,
        cfg: FiveEmaConfig,
        minuteArchive: PackedMinuteArchive?,
        startBound: Long?,
        endBound: Long?,
        trainEnd: Long,
        valEnd: Long
    ): MatrixMetricQuad {
        val accAll = MetricAccum()
        val accTrain = MetricAccum()
        val accVal = MetricAccum()
        val accHold = MetricAccum()
        if (shortBars.size < 3 && buyBars.size < 3) {
            return MatrixMetricQuad(accAll.toSnapshot(), accTrain.toSnapshot(), accVal.toSnapshot(), accHold.toSnapshot())
        }

        val htfStepMs = cfg.htfTimeframeMinutes.coerceAtLeast(1) * 60_000L
        val shortStepMs = cfg.shortTimeframeMinutes.coerceAtLeast(1) * 60_000L
        val buyStepMs = cfg.buyTimeframeMinutes.coerceAtLeast(1) * 60_000L
        val rr = cfg.rewardRisk.coerceAtLeast(0.1)
        val spreadPts = cfg.spreadPoints.coerceAtLeast(0.0)
        val commRate = (cfg.commissionPercent.coerceAtLeast(0.0)) / 100.0
        val slCushMult = cfg.slCushionR.coerceAtLeast(0.0)
        val tpTrimMult = cfg.tpTrimR.coerceAtLeast(0.0)
        val sbMin = startBound ?: Long.MIN_VALUE
        val ebMax = endBound ?: Long.MAX_VALUE

        var posDir = 0
        var posEntry = 0.0
        var posEntryMs = 0L
        var posInitRisk = 0.0
        var posQty = 0.0
        var posSl = 0.0
        var posOrigSl = 0.0
        var posTp = 0.0
        var posTfStepMs = shortStepMs
        var posIsReentry = false
        var breakEvenTriggered = false
        var profitLockTriggered = false
        var favorableExtreme = Double.NaN

        var pendingDir = 0
        var pendingTrigger = 0.0
        var pendingSl = 0.0
        var pendingTp = 0.0
        var pendingExpiresAtMs = Long.MAX_VALUE
        var pendingTfStepMs = shortStepMs
        var pendingIsReentry = false
        var pendingSetMs = -1L

        var curIstDay = -1
        var dayEntries = 0
        var dayLosses = 0

        var sIdx = 0
        var bIdx = 0
        var sHtfIdx = 0
        var bHtfIdx = 0

        val sSize = shortBars.size
        val bSize = buyBars.size
        val sMs = shortBars.openMs
        val sOpen = shortBars.open
        val sHigh = shortBars.high
        val sLow = shortBars.low
        val sClose = shortBars.close
        val sVol = shortBars.volume
        val bMs = buyBars.openMs
        val bOpen = buyBars.open
        val bHigh = buyBars.high
        val bLow = buyBars.low
        val bClose = buyBars.close
        val bVol = buyBars.volume
        val htfMs = htfBars?.openMs

        val use1m = cfg.useIntrabar1m && minuteArchive != null && minuteArchive.size > 0
        val total1m = minuteArchive?.size ?: 0
        val totalSteps = if (use1m) total1m else sSize

        val mOpenMs = minuteArchive?.openMs ?: LongArray(0)
        val mOpenCents = minuteArchive?.openCents ?: IntArray(0)
        val mHighCents = minuteArchive?.highCents ?: IntArray(0)
        val mLowCents = minuteArchive?.lowCents ?: IntArray(0)
        val mCloseCents = minuteArchive?.closeCents ?: IntArray(0)
        val minScale = minuteArchive?.priceScale?.toDouble() ?: 100.0

        val isProfitLock = cfg.beOverrideMode == "PROFIT_LOCK" && cfg.beLockTriggerR > 0.0
        val allowBe = cfg.beOverrideMode != "NO_BE"
        val checkSpread = cfg.maxSpreadPctOfRisk > 0.0
        val checkAtr = cfg.minAtrMult > 0.0 || cfg.maxAtrMult > 0.0
        val checkGap = cfg.minEmaGapAtr > 0.0
        val checkBody = cfg.minBodyPct > 0.0
        val checkVol = cfg.minVolMult > 0.0
        val checkHtf = cfg.useHtfTrend && htfMs != null && htfEma.isNotEmpty()
        val sessionAll = cfg.sessionFilter == "ALL"

        var i = 0
        while (i < totalSteps) {
            if (use1m && posDir == 0 && pendingDir == 0) {
                val sNext = if (sIdx < sSize) sMs[sIdx] + shortStepMs else Long.MAX_VALUE
                val bNext = if (bIdx < bSize) bMs[bIdx] + buyStepMs else Long.MAX_VALUE
                val nextSig = if (sNext < bNext) sNext else bNext
                if (nextSig == Long.MAX_VALUE) break
                val targetMs = nextSig - 60_000L
                if (mOpenMs[i] < targetMs) {
                    val est = i + ((targetMs - mOpenMs[i]) / 60_000L).toInt()
                    if (est in (i + 1) until total1m && mOpenMs[est] <= targetMs) {
                        i = est
                    } else if (total1m - i > 64) {
                        var lo = i + 1
                        var hi = if (est in (i + 1) until total1m) est else total1m - 1
                        while (lo <= hi) {
                            val mid = (lo + hi) ushr 1
                            if (mOpenMs[mid] < targetMs) lo = mid + 1 else hi = mid - 1
                        }
                        i = lo
                    }
                    while (i < total1m && mOpenMs[i] < targetMs) {
                        i++
                    }
                }
                if (i >= total1m) break
            }

            val ms = if (use1m) mOpenMs[i] else sMs[i]
            val istDay = ((ms + 19_800_000L) / 86_400_000L).toInt()
            if (istDay != curIstDay) {
                curIstDay = istDay
                dayEntries = 0
                dayLosses = 0
            }

            if (posDir != 0 || pendingDir != 0) {
                val o: Double; val h: Double; val l: Double
                if (use1m) {
                    o = mOpenCents[i] / minScale
                    h = mHighCents[i] / minScale
                    l = mLowCents[i] / minScale
                } else {
                    o = sOpen[i]; h = sHigh[i]; l = sLow[i]
                }

                // 1. Evaluate open position exits
                if (posDir != 0) {
                    val hitSl = if (posDir > 0) l <= posSl else h >= posSl
                    val hitTp = if (posDir > 0) h >= posTp else l <= posTp
                    if (hitSl || hitTp) {
                        val exitP = if (hitSl) {
                            if (posDir > 0) min(o, posSl) else max(o, posSl)
                        } else {
                            if (posDir > 0) max(o, posTp) else min(o, posTp)
                        }
                        val gross = posDir * (exitP - posEntry) * posQty
                        val net = gross - (posEntry + exitP) * posQty * commRate
                        val isLockExit = hitSl && profitLockTriggered && (posDir * (exitP - posEntry) > 1e-6)
                        val isBeExit = hitSl && !isLockExit && breakEvenTriggered && (abs(exitP - posEntry) <= posInitRisk * 0.15 || abs(net) < 10.0)
                        if (hitSl && !isBeExit && !isLockExit) dayLosses++
                        if (posEntryMs in sbMin..ebMax) {
                            accAll.add(net)
                            when {
                                posEntryMs < trainEnd -> accTrain.add(net)
                                posEntryMs < valEnd -> accVal.add(net)
                                else -> accHold.add(net)
                            }
                        }
                        val exitedDir = posDir
                        val exitedEntry = posEntry
                        val exitedOrigSl = posOrigSl
                        val exitedTp = posTp
                        val exitedTfMs = posTfStepMs
                        val wasReentry = posIsReentry
                        posDir = 0
                        breakEvenTriggered = false
                        profitLockTriggered = false
                        favorableExtreme = Double.NaN
                        if (hitSl && !isBeExit && !isLockExit && !wasReentry && cfg.slReentryCandles > 0 && pendingDir == 0) {
                            pendingDir = exitedDir
                            pendingTrigger = exitedEntry
                            pendingSl = exitedOrigSl
                            pendingTp = exitedTp
                            pendingTfStepMs = exitedTfMs
                            pendingIsReentry = true
                            pendingSetMs = ms
                            val barStart = (ms / exitedTfMs) * exitedTfMs
                            pendingExpiresAtMs = barStart + exitedTfMs * (1 + cfg.slReentryCandles)
                        }
                    } else if (posInitRisk > 0.0) {
                        favorableExtreme = if (posDir > 0) max(favorableExtreme, h) else min(favorableExtreme, l)
                        if (allowBe) {
                            if (cfg.moveStopToBreakEven && !breakEvenTriggered) {
                                val reachedBe = if (posDir > 0) h >= posEntry + posInitRisk * cfg.breakEvenTriggerR
                                else l <= posEntry - posInitRisk * cfg.breakEvenTriggerR
                                if (reachedBe) breakEvenTriggered = true
                            }
                            if (cfg.moveStopToBreakEven && breakEvenTriggered) {
                                posSl = if (posDir > 0) max(posSl, posEntry) else min(posSl, posEntry)
                            }
                            if (isProfitLock) {
                                val reachedLock = if (posDir > 0) h >= posEntry + posInitRisk * cfg.beLockTriggerR
                                else l <= posEntry - posInitRisk * cfg.beLockTriggerR
                                if (reachedLock) profitLockTriggered = true
                                if (profitLockTriggered) {
                                    val lockSl = if (posDir > 0) posEntry + posInitRisk * cfg.beLockProfitR
                                    else posEntry - posInitRisk * cfg.beLockProfitR
                                    posSl = if (posDir > 0) max(posSl, lockSl) else min(posSl, lockSl)
                                }
                            }
                        }
                        if (cfg.enableTrailingStop) {
                            val trOn = if (posDir > 0) favorableExtreme >= posEntry + posInitRisk * cfg.trailStartR
                            else favorableExtreme <= posEntry - posInitRisk * cfg.trailStartR
                            if (trOn) {
                                val cand = if (posDir > 0) favorableExtreme - cfg.trailingDistance else favorableExtreme + cfg.trailingDistance
                                posSl = if (posDir > 0) max(posSl, min(cand, posTp - cfg.tickSize)) else min(posSl, max(cand, posTp + cfg.tickSize))
                            }
                        }
                    }
                }

                // 2. Evaluate pending entry if flat
                if (posDir == 0 && pendingDir != 0 && !(pendingIsReentry && pendingSetMs == ms)) {
                    if (ms >= pendingExpiresAtMs) {
                        pendingDir = 0
                    } else {
                        val dailyOk = (cfg.dailyMaxEntries <= 0 || dayEntries < cfg.dailyMaxEntries) &&
                            (cfg.dailyMaxLosses <= 0 || dayLosses < cfg.dailyMaxLosses)
                        val wkndOk = !cfg.weekdaysOnly || !isWeekendMs(ms)
                        if (dailyOk && wkndOk && (sessionAll || inSession(ms, cfg.sessionFilter)) && isAllowedDay(ms, cfg.allowedDays)) {
                            val triggered = if (pendingDir > 0) h >= pendingTrigger else l <= pendingTrigger
                            if (triggered) {
                                val actualEntry = if (pendingDir > 0) max(o, pendingTrigger) else min(o, pendingTrigger)
                                val validTp = if (pendingDir > 0) pendingTp > actualEntry else pendingTp < actualEntry
                                val validSl = if (pendingDir > 0) pendingSl < actualEntry else pendingSl > actualEntry
                                if (validTp && validSl) {
                                    val qty = calcOrderQty(cfg, actualEntry, pendingSl)
                                    if (qty > 0.0) {
                                        posDir = pendingDir
                                        posEntry = actualEntry
                                        posEntryMs = ms
                                        posInitRisk = abs(actualEntry - pendingSl)
                                        posQty = qty
                                        posSl = pendingSl
                                        posOrigSl = pendingSl
                                        posTp = pendingTp
                                        posTfStepMs = pendingTfStepMs
                                        posIsReentry = pendingIsReentry
                                        breakEvenTriggered = false
                                        profitLockTriggered = false
                                        favorableExtreme = actualEntry
                                        dayEntries++
                                        pendingDir = 0
                                        pendingIsReentry = false

                                        val hitSlNow = if (posDir > 0) l <= posSl else h >= posSl
                                        val hitTpNow = if (posDir > 0) h >= posTp else l <= posTp
                                        if (hitSlNow || hitTpNow) {
                                            val exitP = if (hitSlNow) posSl else posTp
                                            val gross = posDir * (exitP - posEntry) * posQty
                                            val net = gross - (posEntry + exitP) * posQty * commRate
                                            if (hitSlNow) dayLosses++
                                            if (posEntryMs in sbMin..ebMax) {
                                                accAll.add(net)
                                                when {
                                                    posEntryMs < trainEnd -> accTrain.add(net)
                                                    posEntryMs < valEnd -> accVal.add(net)
                                                    else -> accHold.add(net)
                                                }
                                            }
                                            val exDir = posDir; val exEntry = posEntry; val exOrigSl = posOrigSl; val exTp = posTp; val exTf = posTfStepMs; val wasRe = posIsReentry
                                            posDir = 0
                                            breakEvenTriggered = false
                                            profitLockTriggered = false
                                            favorableExtreme = Double.NaN
                                            if (hitSlNow && !wasRe && cfg.slReentryCandles > 0 && pendingDir == 0) {
                                                pendingDir = exDir
                                                pendingTrigger = exEntry
                                                pendingSl = exOrigSl
                                                pendingTp = exTp
                                                pendingTfStepMs = exTf
                                                pendingIsReentry = true
                                                pendingSetMs = ms
                                                pendingExpiresAtMs = (ms / exTf) * exTf + exTf * (1 + cfg.slReentryCandles)
                                            }
                                        }
                                    }
                                } else {
                                    pendingDir = 0
                                }
                            }
                        }
                    }
                }
            }

            // 3. Check closed signals up to bar close
            val closeNowMs = ms + (if (use1m) 60_000L else shortStepMs)
            while (sIdx < sSize && sMs[sIdx] + shortStepMs <= closeNowMs) {
                val e = shortEma[sIdx]
                val sigCloseMs = sMs[sIdx] + shortStepMs - 1L
                val sessOk = (sessionAll || inSession(sigCloseMs, cfg.sessionFilter)) && isAllowedDay(sigCloseMs, cfg.allowedDays) && (!cfg.weekdaysOnly || !isWeekendMs(sigCloseMs))
                if (posDir == 0 && sessOk && cfg.shortsEnabled && !e.isNaN() && sLow[sIdx] > e && sClose[sIdx] > e) {
                    val lo = sLow[sIdx]; val hi = sHigh[sIdx]; val risk = hi - lo
                    var pass = risk > 1e-6
                    if (pass && checkSpread && spreadPts / risk > cfg.maxSpreadPctOfRisk) pass = false
                    if (pass && (checkAtr || checkGap)) {
                        val atrV = if (sIdx < shortAtr.size) shortAtr[sIdx] else 0.0
                        if (atrV > 0.0) {
                            if (cfg.minAtrMult > 0.0 && risk < atrV * cfg.minAtrMult) pass = false
                            if (pass && cfg.maxAtrMult > 0.0 && risk > atrV * cfg.maxAtrMult) pass = false
                            if (pass && checkGap && (lo - e) < atrV * cfg.minEmaGapAtr) pass = false
                        }
                    }
                    if (pass && checkBody && abs(sClose[sIdx] - sOpen[sIdx]) / risk < cfg.minBodyPct) pass = false
                    if (pass && checkVol) {
                        val volV = if (sIdx < sVol.size) sVol[sIdx] else 0.0
                        val volSmaV = if (sIdx < shortVolSma.size) shortVolSma[sIdx] else 0.0
                        if (volSmaV > 0.0 && volV < volSmaV * cfg.minVolMult) pass = false
                    }
                    if (pass && checkHtf) {
                        while (sHtfIdx + 1 < htfMs!!.size && htfMs[sHtfIdx + 1] + htfStepMs <= sigCloseMs) sHtfIdx++
                        val htfV = if (sHtfIdx < htfMs.size && htfMs[sHtfIdx] + htfStepMs <= sigCloseMs) htfEma[sHtfIdx] else Double.NaN
                        if (htfV.isNaN() || sClose[sIdx] >= htfV) pass = false
                    }
                    if (pass) {
                        pendingDir = -1
                        pendingTrigger = lo
                        pendingSl = hi + spreadPts + slCushMult * risk
                        pendingTp = (lo - risk * rr) + spreadPts + tpTrimMult * risk
                        pendingTfStepMs = shortStepMs
                        pendingIsReentry = false
                        pendingSetMs = -1L
                        pendingExpiresAtMs = if (cfg.pendingExpiry > 0) sMs[sIdx] + shortStepMs * (cfg.pendingExpiry + 1) else Long.MAX_VALUE
                    }
                }
                sIdx++
            }
            while (bIdx < bSize && bMs[bIdx] + buyStepMs <= closeNowMs) {
                val e = buyEma[bIdx]
                val sigCloseMs = bMs[bIdx] + buyStepMs - 1L
                val sessOk = (sessionAll || inSession(sigCloseMs, cfg.sessionFilter)) && isAllowedDay(sigCloseMs, cfg.allowedDays) && (!cfg.weekdaysOnly || !isWeekendMs(sigCloseMs))
                if (posDir == 0 && sessOk && cfg.longsEnabled && !e.isNaN() && bHigh[bIdx] < e && bClose[bIdx] < e) {
                    val hi = bHigh[bIdx]; val lo = bLow[bIdx]; val risk = hi - lo
                    var pass = risk > 1e-6
                    if (pass && checkSpread && spreadPts / risk > cfg.maxSpreadPctOfRisk) pass = false
                    if (pass && (checkAtr || checkGap)) {
                        val atrV = if (bIdx < buyAtr.size) buyAtr[bIdx] else 0.0
                        if (atrV > 0.0) {
                            if (cfg.minAtrMult > 0.0 && risk < atrV * cfg.minAtrMult) pass = false
                            if (pass && cfg.maxAtrMult > 0.0 && risk > atrV * cfg.maxAtrMult) pass = false
                            if (pass && checkGap && (e - hi) < atrV * cfg.minEmaGapAtr) pass = false
                        }
                    }
                    if (pass && checkBody && abs(bClose[bIdx] - bOpen[bIdx]) / risk < cfg.minBodyPct) pass = false
                    if (pass && checkVol) {
                        val volV = if (bIdx < bVol.size) bVol[bIdx] else 0.0
                        val volSmaV = if (bIdx < buyVolSma.size) buyVolSma[bIdx] else 0.0
                        if (volSmaV > 0.0 && volV < volSmaV * cfg.minVolMult) pass = false
                    }
                    if (pass && checkHtf) {
                        while (bHtfIdx + 1 < htfMs!!.size && htfMs[bHtfIdx + 1] + htfStepMs <= sigCloseMs) bHtfIdx++
                        val htfV = if (bHtfIdx < htfMs.size && htfMs[bHtfIdx] + htfStepMs <= sigCloseMs) htfEma[bHtfIdx] else Double.NaN
                        if (htfV.isNaN() || bClose[bIdx] <= htfV) pass = false
                    }
                    if (pass) {
                        pendingDir = 1
                        pendingTrigger = hi + spreadPts
                        pendingSl = lo - slCushMult * risk
                        pendingTp = hi + risk * rr - tpTrimMult * risk
                        pendingTfStepMs = buyStepMs
                        pendingIsReentry = false
                        pendingSetMs = -1L
                        pendingExpiresAtMs = if (cfg.pendingExpiry > 0) bMs[bIdx] + buyStepMs * (cfg.pendingExpiry + 1) else Long.MAX_VALUE
                    }
                }
                bIdx++
            }
            i++
        }

        if (posDir != 0 && posEntryMs in sbMin..ebMax) {
            accAll.add(0.0)
            when {
                posEntryMs < trainEnd -> accTrain.add(0.0)
                posEntryMs < valEnd -> accVal.add(0.0)
                else -> accHold.add(0.0)
            }
        }

        return MatrixMetricQuad(accAll.toSnapshot(), accTrain.toSnapshot(), accVal.toSnapshot(), accHold.toSnapshot())
    }

    private fun parseIntTokens(s: String, fb: List<Int>) = s.split(',').mapNotNull { it.trim().toIntOrNull() }.distinct().ifEmpty { fb }
    private fun parseDoubleTokens(s: String, fb: List<Double>) = s.split(',').mapNotNull { it.trim().toDoubleOrNull() }.distinct().ifEmpty { fb }
    private fun parseStrTokens(s: String, fb: List<String>) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { fb }
    private fun parseBoolTokens(s: String, fb: List<Boolean>) = s.split(',').mapNotNull {
        when (it.trim().lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
    }.distinct().ifEmpty { fb }
    private fun parseTfPairTokens(s: String): List<Pair<Int, Int>> = s.split(',').mapNotNull { tok ->
        val parts = tok.trim().split('/')
        val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
        if (a != null && b != null && a > 0 && b > 0) a to b else null
    }.distinct().ifEmpty { listOf(5 to 15) }

    fun countMatrixCombinations(cfg: FiveEmaMatrixConfig): Long {
        val emas = parseIntTokens(cfg.emaLengthsRange, listOf(3, 5, 8, 10)).size.toLong()
        val tfPairs = parseTfPairTokens(cfg.tfPairsRange).size.toLong()
        val rrs = parseDoubleTokens(cfg.rrRange, listOf(2.0, 3.0, 4.0, 5.0, 6.0)).size.toLong()
        val expiries = parseIntTokens(cfg.pendingExpiryRange, listOf(1, 3, 5)).size.toLong()
        val dirs = parseStrTokens(cfg.directionsRange, listOf("BOTH")).size.toLong()
        val moveBeValues = parseBoolTokens(cfg.moveBeRange, listOf(false, true))
        val beRs = parseDoubleTokens(cfg.beTriggerRRange, listOf(1.0, 2.0)).size.toLong()
        val moveBes = moveBeValues.count { !it }.toLong() + moveBeValues.count { it }.toLong() * beRs
        val trailValues = parseBoolTokens(cfg.enableTrailRange, listOf(false))
        val trailStarts = parseDoubleTokens(cfg.trailStartRRange, listOf(1.0)).size.toLong()
        val trailDists = parseDoubleTokens(cfg.trailingDistRange, listOf(1.0)).size.toLong()
        val enTrails = trailValues.count { !it }.toLong() + trailValues.count { it }.toLong() * trailStarts * trailDists
        val sessions = parseStrTokens(cfg.sessionFiltersRange, listOf("ALL", "LDN_NY")).size.toLong()
        val dailyCaps = parseIntTokens(cfg.dailyMaxEntriesRange, listOf(3, 5, 8)).size.toLong()
        val htfTrendValues = parseBoolTokens(cfg.htfTrendRange, listOf(false))
        val htfTfs = parseIntTokens(cfg.htfTimeframesRange, listOf(60)).size.toLong()
        val htfEmas = parseIntTokens(cfg.htfEmaLengthsRange, listOf(100)).size.toLong()
        val htfTrends = htfTrendValues.count { !it }.toLong() + htfTrendValues.count { it }.toLong() * htfTfs * htfEmas
        val maxLosses = parseIntTokens(cfg.dailyMaxLossesRange, listOf(0)).size.toLong()
        val slReentries = parseIntTokens(cfg.slReentryCandlesRange, listOf(0, 1, 2)).map { it.coerceIn(0, 5) }.distinct().size.toLong()
        return emas * tfPairs * rrs * expiries * dirs * moveBes * enTrails * sessions * dailyCaps * htfTrends * maxLosses * slReentries
    }

    suspend fun runMatrixSweep(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        cfg: FiveEmaMatrixConfig,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): List<FiveEmaCandidateResult> {
        if (hourly.isEmpty() && (minuteArchive == null || minuteArchive.size == 0)) return emptyList()

        val emas = parseIntTokens(cfg.emaLengthsRange, listOf(3, 5, 8, 10))
        val tfPairs = parseTfPairTokens(cfg.tfPairsRange)
        val rrs = parseDoubleTokens(cfg.rrRange, listOf(2.0, 3.0, 4.0, 5.0, 6.0))
        val expiries = parseIntTokens(cfg.pendingExpiryRange, listOf(1, 3, 5))
        val dirs = parseStrTokens(cfg.directionsRange, listOf("BOTH"))
        val moveBes = parseBoolTokens(cfg.moveBeRange, listOf(false, true))
        val beRs = parseDoubleTokens(cfg.beTriggerRRange, listOf(1.0, 2.0))
        val enTrails = parseBoolTokens(cfg.enableTrailRange, listOf(false))
        val trStarts = parseDoubleTokens(cfg.trailStartRRange, listOf(1.0))
        val trDists = parseDoubleTokens(cfg.trailingDistRange, listOf(1.0))
        val sessions = parseStrTokens(cfg.sessionFiltersRange, listOf("ALL", "LDN_NY"))
        val dailyCaps = parseIntTokens(cfg.dailyMaxEntriesRange, listOf(3, 5, 8))
        val htfTrends = parseBoolTokens(cfg.htfTrendRange, listOf(false))
        val htfTfs = parseIntTokens(cfg.htfTimeframesRange, listOf(60))
        val htfEmas = parseIntTokens(cfg.htfEmaLengthsRange, listOf(100))
        val maxLosses = parseIntTokens(cfg.dailyMaxLossesRange, listOf(0))
        val slReentries = parseIntTokens(cfg.slReentryCandlesRange, listOf(0, 1, 2)).map { it.coerceIn(0, 5) }.distinct()

        data class Combo(
            val ema: Int, val sTf: Int, val bTf: Int, val rr: Double, val expiry: Int,
            val dir: String, val moveBe: Boolean, val beR: Double,
            val enTrail: Boolean, val trStart: Double, val trDist: Double,
            val session: String, val dailyCap: Int,
            val useHtf: Boolean, val htfTf: Int, val htfEma: Int,
            val maxLoss: Int, val slReentry: Int
        )

        val budget = cfg.budget.coerceIn(1, 50000)
        val moveBeSpace = moveBes.sumOf { if (it) beRs.size.toLong() else 1L }
        val trailSpace = enTrails.sumOf { if (it) trStarts.size.toLong() * trDists.size else 1L }
        val htfSpace = htfTrends.sumOf { if (it) htfTfs.size.toLong() * htfEmas.size else 1L }
        val totalSpace = emas.size.toLong() * tfPairs.size * rrs.size * expiries.size *
            dirs.size * moveBeSpace * trailSpace * sessions.size * dailyCaps.size *
            htfSpace * maxLosses.size * slReentries.size
        val sampled = ArrayList<Combo>(budget)
        val rng = java.util.Random(42L)
        if (totalSpace <= budget) {
            for (em in emas) for ((sTf, bTf) in tfPairs) for (rr in rrs) for (ex in expiries)
                for (dr in dirs) for (beOn in moveBes) for (beR in (if (beOn) beRs else listOf(1.0)))
                    for (trOn in enTrails) for (trS in (if (trOn) trStarts else listOf(1.0))) for (trD in (if (trOn) trDists else listOf(1.0)))
                        for (sf in sessions) for (dc in dailyCaps)
                            for (htfOn in htfTrends) for (hTf in (if (htfOn) htfTfs else listOf(60))) for (hEm in (if (htfOn) htfEmas else listOf(100)))
                                for (ml in maxLosses) for (reC in slReentries) {
                            sampled.add(Combo(em, sTf, bTf, rr, ex, dr, beOn, beR, trOn, trS, trD, sf, dc, htfOn, hTf, hEm, ml, reC))
                            if (sampled.size >= budget) break
                        }
        } else {
            val seenKeys = HashSet<Combo>(budget * 2)
            var attempts = 0
            val maxAttempts = budget * 5
            while (sampled.size < budget && attempts < maxAttempts) {
                attempts++
                val em = emas[rng.nextInt(emas.size)]
                val (sTf, bTf) = tfPairs[rng.nextInt(tfPairs.size)]
                val rr = rrs[rng.nextInt(rrs.size)]
                val ex = expiries[rng.nextInt(expiries.size)]
                val dr = dirs[rng.nextInt(dirs.size)]
                val beOn = moveBes[rng.nextInt(moveBes.size)]
                val beR = if (beOn) beRs[rng.nextInt(beRs.size)] else 1.0
                val trOn = enTrails[rng.nextInt(enTrails.size)]
                val trS = if (trOn) trStarts[rng.nextInt(trStarts.size)] else 1.0
                val trD = if (trOn) trDists[rng.nextInt(trDists.size)] else 1.0
                val sf = sessions[rng.nextInt(sessions.size)]
                val dc = dailyCaps[rng.nextInt(dailyCaps.size)]
                val htfOn = htfTrends[rng.nextInt(htfTrends.size)]
                val hTf = if (htfOn) htfTfs[rng.nextInt(htfTfs.size)] else 60
                val hEm = if (htfOn) htfEmas[rng.nextInt(htfEmas.size)] else 100
                val ml = maxLosses[rng.nextInt(maxLosses.size)]
                val reC = slReentries[rng.nextInt(slReentries.size)]
                val c = Combo(em, sTf, bTf, rr, ex, dr, beOn, beR, trOn, trS, trD, sf, dc, htfOn, hTf, hEm, ml, reC)
                if (seenKeys.add(c)) sampled.add(c)
            }
        }

        val seriesCache = HashMap<Int, BarSeries>()
        fun getSeries(tf: Int): BarSeries = seriesCache.getOrPut(tf) { buildSeries(hourly, minuteArchive, tf) }

        val baseSeries = getSeries(tfPairs.first().first)
        val startBound = parseDateBoundMs(cfg.startDate, endOfDay = false)
        val endBound = parseDateBoundMs(cfg.endDate, endOfDay = true)
        val rawFirstMs = baseSeries.openMs.firstOrNull() ?: 0L
        val rawLastMs = baseSeries.openMs.lastOrNull() ?: 0L
        val firstMs = startBound?.coerceAtLeast(rawFirstMs) ?: rawFirstMs
        val lastMs = endBound?.coerceAtMost(rawLastMs) ?: rawLastMs
        val span = (lastMs - firstMs).coerceAtLeast(1L)
        val trainEnd = firstMs + (span * 0.60).toLong()
        val valEnd = firstMs + (span * 0.80).toLong()

        // Prebuild needed TF series (including HTF if requested) and precompute shared EMA/ATR/VolSma arrays once
        for ((sTf, bTf) in tfPairs) {
            getSeries(sTf)
            getSeries(bTf)
        }
        for (c in sampled) {
            if (c.useHtf) getSeries(c.htfTf)
        }
        val emaCache = java.util.concurrent.ConcurrentHashMap<Long, DoubleArray>()
        fun getCachedEma(tf: Int, len: Int): DoubleArray {
            val k = (tf.toLong() shl 32) or (len.toLong() and 0xffffffffL)
            return emaCache.getOrPut(k) { getSeries(tf).ema(len) }
        }

        // Warm up unique EMA arrays before spawning workers
        for (c in sampled) {
            getCachedEma(c.sTf, c.ema)
            getCachedEma(c.bTf, c.ema)
            if (c.useHtf) getCachedEma(c.htfTf, c.htfEma)
        }

        val nextIdx = AtomicInteger(0)
        val doneCount = AtomicInteger(0)
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        val progressStep = (sampled.size / 100).coerceAtLeast(50)
        val rawResults = coroutineScope {
            (0 until workers).map {
                async(Dispatchers.Default) {
                    val local = ArrayList<FiveEmaCandidateResult>((sampled.size / workers) + 16)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val i = nextIdx.getAndIncrement()
                        if (i >= sampled.size) break
                        val c = sampled[i]
                        val idx = doneCount.incrementAndGet()
                        if (idx == 1 || idx % progressStep == 0 || idx == sampled.size) {
                            onProgress((idx.toFloat() / sampled.size.coerceAtLeast(1)).coerceIn(0f, 0.99f), "Sweeping $idx/${sampled.size} (EMA${c.ema} ${c.sTf}/${c.bTf}m ${c.rr}R)...")
                        }
                        val runCfg = FiveEmaConfig(
                            emaLength = c.ema,
                            shortTimeframeMinutes = c.sTf,
                            buyTimeframeMinutes = c.bTf,
                            longsEnabled = c.dir != "SHORT",
                            shortsEnabled = c.dir != "LONG",
                            rewardRisk = c.rr,
                            pendingExpiry = c.expiry,
                            dailyMaxEntries = c.dailyCap,
                            sizingMode = "Risk per trade",
                            orderQuantity = cfg.orderQuantity,
                            riskPerTrade = cfg.riskPerTrade,
                            quantityStep = cfg.quantityStep,
                            moveStopToBreakEven = c.moveBe,
                            breakEvenTriggerR = c.beR,
                            enableTrailingStop = c.enTrail,
                            trailStartR = c.trStart,
                            trailingDistance = c.trDist,
                            useIntrabar1m = cfg.useIntrabar1m,
                            weekdaysOnly = cfg.weekdaysOnly,
                            tickSize = cfg.tickSize,
                            commissionPercent = cfg.commissionPercent,
                            spreadPoints = cfg.spreadPoints,
                            sessionFilter = c.session,
                            useHtfTrend = c.useHtf,
                            htfTimeframeMinutes = c.htfTf,
                            htfEmaLength = c.htfEma,
                            dailyMaxLosses = c.maxLoss,
                            slReentryCandles = c.slReentry
                        )
                        val emptyArr = DoubleArray(0)
                        val sSeries = getSeries(c.sTf)
                        val bSeries = getSeries(c.bTf)
                        val htfSeries = if (c.useHtf) getSeries(c.htfTf) else null
                        val metrics = simulateMatrixMetricsFast(
                            shortBars = sSeries,
                            buyBars = bSeries,
                            shortEma = getCachedEma(c.sTf, c.ema),
                            buyEma = if (c.bTf == c.sTf) getCachedEma(c.sTf, c.ema) else getCachedEma(c.bTf, c.ema),
                            shortAtr = emptyArr,
                            buyAtr = emptyArr,
                            shortVolSma = emptyArr,
                            buyVolSma = emptyArr,
                            htfBars = htfSeries,
                            htfEma = if (c.useHtf) getCachedEma(c.htfTf, c.htfEma) else emptyArr,
                            cfg = runCfg,
                            minuteArchive = minuteArchive,
                            startBound = startBound,
                            endBound = endBound,
                            trainEnd = trainEnd,
                            valEnd = valEnd
                        )
                        val allSnap = metrics.all
                        if (allSnap.trades < 10) continue
                        val trainSnap = metrics.train
                        val valSnap = metrics.validation
                        val holdSnap = metrics.holdout
                        val beTag = if (c.moveBe) " BE${c.beR}R" else ""
                        val sfTag = if (c.session != "ALL") " ${c.session}" else ""
                        val fTags = buildString {
                            if (c.useHtf) append(" HTF${c.htfTf}/${c.htfEma}")
                            if (c.maxLoss > 0) append(" DL${c.maxLoss}")
                            if (c.slReentry > 0) append(" Re${c.slReentry}c")
                        }
                        val label = "EMA${c.ema} ${c.sTf}/${c.bTf}m ${c.rr}R ${c.dir} Exp${c.expiry} D${c.dailyCap}$beTag$sfTag$fTags"
                        local.add(
                            FiveEmaCandidateResult(
                                rank = 0,
                                name = label,
                                emaLength = c.ema,
                                shortTimeframeMinutes = c.sTf,
                                buyTimeframeMinutes = c.bTf,
                                rewardRisk = c.rr,
                                pendingExpiry = c.expiry,
                                directionMode = c.dir,
                                moveStopToBreakEven = c.moveBe,
                                breakEvenTriggerR = c.beR,
                                enableTrailingStop = c.enTrail,
                                trailStartR = c.trStart,
                                trailingDistance = c.trDist,
                                sessionFilter = c.session,
                                dailyMaxEntries = c.dailyCap,
                                useHtfTrend = c.useHtf,
                                htfTimeframeMinutes = c.htfTf,
                                htfEmaLength = c.htfEma,
                                dailyMaxLosses = c.maxLoss,
                                slReentryCandles = c.slReentry,
                                all = allSnap,
                                train = trainSnap,
                                validation = valSnap,
                                holdout = holdSnap
                            )
                        )
                    }
                    local
                }
            }.awaitAll().flatten()
        }
        onProgress(1f, "Ranked ${rawResults.size} 5-EMA presets")
        return rawResults.sortedWith(
            compareByDescending<FiveEmaCandidateResult> { it.validation.pf }
                .thenByDescending { it.all.pnl }
        ).mapIndexed { i, r -> r.copy(rank = i + 1) }
    }

    fun defaultSpreadFor(symbol: MarketSymbol): Double = when (symbol) {
        MarketSymbol.BTCUSDT -> 20.0
        MarketSymbol.XAUUSD -> 0.25
        MarketSymbol.XAGUSD -> 0.03
        MarketSymbol.NAS100 -> 1.5
        MarketSymbol.US500 -> 0.5
    }

    fun encodeConfigComment(sym: MarketSymbol, cfg: FiveEmaConfig): String {
        val o = org.json.JSONObject().apply {
            put("sym", sym.symbol)
            put("ema", cfg.emaLength)
            put("sTf", cfg.shortTimeframeMinutes)
            put("bTf", cfg.buyTimeframeMinutes)
            put("long", cfg.longsEnabled)
            put("short", cfg.shortsEnabled)
            put("rr", cfg.rewardRisk)
            put("exp", cfg.pendingExpiry)
            put("dMax", cfg.dailyMaxEntries)
            put("sizeMode", cfg.sizingMode)
            put("qty", cfg.orderQuantity)
            put("risk", cfg.riskPerTrade)
            put("qtyStep", cfg.quantityStep)
            put("be", cfg.moveStopToBreakEven)
            put("beR", cfg.breakEvenTriggerR)
            put("tr", cfg.enableTrailingStop)
            put("trS", cfg.trailStartR)
            put("trD", cfg.trailingDistance)
            put("start", cfg.startDate)
            put("end", cfg.endDate)
            put("m1", cfg.useIntrabar1m)
            put("wknd", cfg.weekdaysOnly)
            put("tick", cfg.tickSize)
            put("commission", cfg.commissionPercent)
            put("spread", cfg.spreadPoints)
            put("sf", cfg.sessionFilter)
            put("maxSpPct", cfg.maxSpreadPctOfRisk)
            put("minAtr", cfg.minAtrMult)
            put("maxAtr", cfg.maxAtrMult)
            put("htfOn", cfg.useHtfTrend)
            put("htfTf", cfg.htfTimeframeMinutes)
            put("htfEma", cfg.htfEmaLength)
            put("minGap", cfg.minEmaGapAtr)
            put("minBody", cfg.minBodyPct)
            put("dLoss", cfg.dailyMaxLosses)
            put("minVol", cfg.minVolMult)
            put("slCush", cfg.slCushionR)
            put("tpTrim", cfg.tpTrimR)
            put("beMode", cfg.beOverrideMode)
            put("lockTrig", cfg.beLockTriggerR)
            put("lockProf", cfg.beLockProfitR)
            put("reEntry", cfg.slReentryCandles)
        }
        return "// 5EMA_CFG:$o"
    }

    fun decodeConfigComment(code: String): Pair<MarketSymbol, FiveEmaConfig>? {
        val line = code.lineSequence().firstOrNull { it.startsWith("// 5EMA_CFG:") } ?: return null
        return runCatching {
            val o = org.json.JSONObject(line.removePrefix("// 5EMA_CFG:").trim())
            val sym = MarketSymbol.entries.firstOrNull { it.symbol == o.optString("sym") } ?: MarketSymbol.BTCUSDT
            val cfg = FiveEmaConfig(
                emaLength = o.optInt("ema", 5),
                shortTimeframeMinutes = o.optInt("sTf", 5),
                buyTimeframeMinutes = o.optInt("bTf", 15),
                longsEnabled = o.optBoolean("long", true),
                shortsEnabled = o.optBoolean("short", true),
                rewardRisk = o.optDouble("rr", 5.0),
                pendingExpiry = o.optInt("exp", 3),
                dailyMaxEntries = o.optInt("dMax", 5),
                sizingMode = o.optString("sizeMode", "Risk per trade"),
                orderQuantity = o.optDouble("qty", 0.10),
                riskPerTrade = o.optDouble("risk", 100.0),
                quantityStep = o.optDouble("qtyStep", 0.001),
                moveStopToBreakEven = o.optBoolean("be", false),
                breakEvenTriggerR = o.optDouble("beR", 1.0),
                enableTrailingStop = o.optBoolean("tr", false),
                trailStartR = o.optDouble("trS", 1.0),
                trailingDistance = o.optDouble("trD", 1.0),
                startDate = o.optString("start", ""),
                endDate = o.optString("end", ""),
                useIntrabar1m = o.optBoolean("m1", true),
                weekdaysOnly = o.optBoolean("wknd", false),
                tickSize = o.optDouble("tick", 0.01),
                commissionPercent = o.optDouble("commission", 0.0),
                spreadPoints = o.optDouble("spread", defaultSpreadFor(sym)),
                sessionFilter = o.optString("sf", "ALL"),
                maxSpreadPctOfRisk = o.optDouble("maxSpPct", 0.0),
                minAtrMult = o.optDouble("minAtr", 0.0),
                maxAtrMult = o.optDouble("maxAtr", 0.0),
                useHtfTrend = o.optBoolean("htfOn", false),
                htfTimeframeMinutes = o.optInt("htfTf", 60),
                htfEmaLength = o.optInt("htfEma", 100),
                minEmaGapAtr = o.optDouble("minGap", 0.0),
                minBodyPct = o.optDouble("minBody", 0.0),
                dailyMaxLosses = o.optInt("dLoss", 0),
                minVolMult = o.optDouble("minVol", 0.0),
                slCushionR = o.optDouble("slCush", 0.0),
                tpTrimR = o.optDouble("tpTrim", 0.0),
                beOverrideMode = o.optString("beMode", "NONE"),
                beLockTriggerR = o.optDouble("lockTrig", 2.0),
                beLockProfitR = o.optDouble("lockProf", 1.5),
                slReentryCandles = o.optInt("reEntry", 0)
            )
            sym to cfg
        }.getOrNull()
    }

    fun evaluateLiveRuleHud(
        displayCandles: List<Candle>,
        chartTfMinutes: Int,
        cfg: FiveEmaConfig,
        snapshot: Mt5Snapshot,
        slCushionR: Double = 0.05,
        beLockTrigR: Double = 2.0,
        beLockProfitR: Double = 1.50,
        nowMs: Long = System.currentTimeMillis(),
        candles5m: List<Candle> = emptyList(),
        candles30m: List<Candle> = emptyList()
    ): Mt5EaHudTelemetry {
        val liveEa = snapshot.eaHud
        if (liveEa != null) return liveEa

        val ist = java.time.ZoneId.of("Asia/Kolkata")
        val brokerFmt = java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss")
        val todayIst = java.time.Instant.ofEpochMilli(nowMs).atZone(ist).toLocalDate()

        fun parseDealInstant(raw: String): java.time.Instant? = runCatching {
            val s = raw.trim()
            if (s.contains("T")) java.time.Instant.parse(s)
            else java.time.LocalDateTime.parse(s.replace('-', '.'), brokerFmt).toInstant(java.time.ZoneOffset.ofHours(2))
        }.getOrNull()

        val mt5Sym = snapshot.positions.firstOrNull()?.symbol
            ?: snapshot.orders.firstOrNull()?.symbol
            ?: "BTCUSD"

        val todayDeals = snapshot.deals.filter { d ->
            val t = parseDealInstant(d.time)?.atZone(ist)?.toLocalDate()
            t == todayIst && d.symbol.equals(mt5Sym, ignoreCase = true)
        }
        val grouped = todayDeals.groupBy { it.positionId.ifBlank { it.id } }
        var wins = 0
        var losses = 0
        var be = 0
        var realizedNet = 0.0
        var grossWin = 0.0
        var grossLoss = 0.0
        var dayStreak = 0
        var closedTodayCount = 0
        val sortedGroups = grouped.values.sortedBy { legs ->
            parseDealInstant(legs.last().time)?.toEpochMilli() ?: 0L
        }
        for (legs in sortedGroups) {
            val hasOut = legs.any { it.entryType.contains("OUT", ignoreCase = true) }
            val gross = legs.sumOf { it.profit }
            val net = gross + legs.sumOf { it.commission + it.swap }
            realizedNet += net
            if (hasOut) {
                closedTodayCount++
                when {
                    kotlin.math.abs(gross) <= 0.50 -> be++
                    net > 0.0 -> {
                        wins++
                        grossWin += net
                        dayStreak = if (dayStreak >= 0) dayStreak + 1 else 1
                    }
                    else -> {
                        losses++
                        grossLoss += kotlin.math.abs(net)
                        dayStreak = if (dayStreak <= 0) dayStreak - 1 else -1
                    }
                }
            }
        }
        val dayPf = if (grossLoss > 0.0) grossWin / grossLoss else if (grossWin > 0.0) 99.0 else 0.0
        val dayAvgPnl = if (closedTodayCount > 0) realizedNet / closedTodayCount else 0.0
        val openPositions = snapshot.positions.filter { it.symbol.equals(mt5Sym, ignoreCase = true) }
        val openCount = openPositions.size
        val openIds = openPositions.map { it.id }.toSet()
        val entriesToday = (grouped.keys + openIds).size
        val floatPnl = openPositions.sumOf { it.profit + it.swap + it.commission }

        val firstPos = openPositions.firstOrNull()
        val posSummary = firstPos?.let { p ->
            val side = if (p.type.contains("BUY", ignoreCase = true)) "BUY" else "SELL"
            "OPEN $side ${"%.2f".format(java.util.Locale.US, p.volume)} @ ${"%.2f".format(java.util.Locale.US, p.openPrice)}"
        } ?: "NONE"
        val posFloatR = firstPos?.let { p ->
            val rrNet = kotlin.math.max(0.1, cfg.rewardRisk)
            val rawRisk = if (p.takeProfit != null && p.takeProfit > 0) kotlin.math.abs(p.takeProfit - p.openPrice) / rrNet
            else kotlin.math.abs(p.openPrice - (p.stopLoss ?: p.openPrice))
            val initRisk = rawRisk * (1.0 + slCushionR)
            if (initRisk > 0.0) {
                val isBuy = p.type.contains("BUY", ignoreCase = true)
                val diff = if (isBuy) (p.currentPrice - p.openPrice) else (p.openPrice - p.currentPrice)
                diff / initRisk
            } else 0.0
        } ?: 0.0

        val firstOrd = snapshot.orders.firstOrNull { it.symbol.equals(mt5Sym, ignoreCase = true) }
        val orderSummary = firstOrd?.let { o ->
            val typ = o.type.removePrefix("ORDER_TYPE_")
            "ARMED $typ ${"%.2f".format(java.util.Locale.US, o.volume)} @ ${"%.2f".format(java.util.Locale.US, o.openPrice)}"
        } ?: "NONE"

        fun emaList(bars: List<Candle>, len: Int): DoubleArray {
            val out = DoubleArray(bars.size)
            if (bars.isEmpty()) return out
            val alpha = 2.0 / (len.coerceAtLeast(1) + 1.0)
            var e = bars[0].close
            out[0] = e
            for (i in 1 until bars.size) {
                e = bars[i].close * alpha + e * (1.0 - alpha)
                out[i] = e
            }
            return out
        }

        fun atrList(bars: List<Candle>, period: Int = 14): DoubleArray {
            val out = DoubleArray(bars.size)
            if (bars.isEmpty()) return out
            val tr = DoubleArray(bars.size)
            tr[0] = bars[0].high - bars[0].low
            for (i in 1 until bars.size) {
                val pc = bars[i - 1].close
                tr[i] = kotlin.math.max(
                    bars[i].high - bars[i].low,
                    kotlin.math.max(kotlin.math.abs(bars[i].high - pc), kotlin.math.abs(bars[i].low - pc))
                )
            }
            var sum = 0.0
            val p = period.coerceAtLeast(1)
            for (i in bars.indices) {
                sum += tr[i]
                if (i >= p) sum -= tr[i - p]
                out[i] = if (i < p - 1) sum / (i + 1) else sum / p
            }
            return out
        }

        fun aggregate(bars: List<Candle>, targetMin: Int): List<Candle> {
            if (bars.isEmpty() || chartTfMinutes <= 0 || targetMin <= chartTfMinutes || targetMin % chartTfMinutes != 0) return bars
            val stepMs = targetMin * 60_000L
            val res = ArrayList<Candle>(bars.size / (targetMin / chartTfMinutes) + 2)
            var bucketStart = -1L
            var o = 0.0; var h = 0.0; var l = 0.0; var c = 0.0; var v = 0.0
            for (b in bars) {
                val bs = (b.openTimeMs / stepMs) * stepMs
                if (bs != bucketStart) {
                    if (bucketStart >= 0L) res.add(Candle(bucketStart, o, h, l, c, v))
                    bucketStart = bs
                    o = b.open; h = b.high; l = b.low; c = b.close; v = b.volume
                } else {
                    if (b.high > h) h = b.high
                    if (b.low < l) l = b.low
                    c = b.close
                    v += b.volume
                }
            }
            if (bucketStart >= 0L) res.add(Candle(bucketStart, o, h, l, c, v))
            return res
        }

        data class SideEval(
            val emaVal: Double = 0.0,
            val gapPts: Double = 0.0,
            val rangePts: Double = 0.0,
            val noTouch: Boolean = false,
            val atrMult: Double = 0.0,
            val atrOk: Boolean = false,
            val bodyPct: Double = 0.0,
            val bodyOk: Boolean = false,
            val status: String = "WAIT",
            val liveNoTouch: Boolean = false,
            val liveBodyPct: Double = 0.0,
            val secsLeft: Int = 0
        )

        fun evalSide(bars: List<Candle>, tfMin: Int, isShort: Boolean, armedHere: Boolean): SideEval {
            val stepSec = tfMin * 60
            val secsLeft = kotlin.math.max(0, stepSec - ((nowMs / 1000L) % stepSec).toInt())
            if (bars.size < 2) return SideEval(secsLeft = secsLeft)
            val ema = emaList(bars, cfg.emaLength)
            val atr = atrList(bars, 14)
            val ci = bars.lastIndex - 1
            val li = bars.lastIndex
            val cb = bars[ci]
            val cEma = ema[ci]
            val cAtr = atr[ci]
            val rng = cb.high - cb.low
            val noTouch = if (isShort) (cb.low > cEma && cb.close > cEma) else (cb.high < cEma && cb.close < cEma)
            val gapPts = if (isShort) (cb.low - cEma) else (cEma - cb.high)
            val atrMult = if (rng > 0.0 && cAtr > 0.0) rng / cAtr else 0.0
            val atrOk = cAtr > 0.0 &&
                (cfg.minAtrMult <= 0.0 || rng >= cfg.minAtrMult * cAtr) &&
                (cfg.maxAtrMult <= 0.0 || rng <= cfg.maxAtrMult * cAtr)
            val bodyPct = if (rng > 0.0) kotlin.math.abs(cb.close - cb.open) / rng else 0.0
            val bodyOk = cfg.minBodyPct <= 0.0 || bodyPct >= cfg.minBodyPct
            val status = when {
                armedHere -> "ARMED"
                !noTouch -> "WAIT_EMA"
                !atrOk -> "FAIL_ATR"
                !bodyOk -> "FAIL_BODY"
                else -> "PASS"
            }
            val lb = bars[li]
            val lEma = ema[li]
            val lRng = lb.high - lb.low
            val liveNoTouch = if (isShort) (lb.low > lEma && lb.close > lEma) else (lb.high < lEma && lb.close < lEma)
            val liveBody = if (lRng > 0.0) kotlin.math.abs(lb.close - lb.open) / lRng else 0.0
            return SideEval(
                emaVal = cEma,
                gapPts = gapPts,
                rangePts = rng,
                noTouch = noTouch,
                atrMult = atrMult,
                atrOk = atrOk,
                bodyPct = bodyPct * 100.0,
                bodyOk = bodyOk,
                status = status,
                liveNoTouch = liveNoTouch,
                liveBodyPct = liveBody * 100.0,
                secsLeft = secsLeft
            )
        }

        val sBars = when {
            cfg.shortTimeframeMinutes == 5 && candles5m.isNotEmpty() -> candles5m
            else -> aggregate(displayCandles, cfg.shortTimeframeMinutes)
        }
        val bBars = when {
            cfg.buyTimeframeMinutes == 30 && candles30m.isNotEmpty() -> candles30m
            else -> aggregate(displayCandles, cfg.buyTimeframeMinutes)
        }
        val armedSell = snapshot.orders.any { it.type.contains("SELL", ignoreCase = true) }
        val armedBuy = snapshot.orders.any { it.type.contains("BUY", ignoreCase = true) }
        val sEv = evalSide(sBars, cfg.shortTimeframeMinutes, isShort = true, armedHere = armedSell)
        val bEv = evalSide(bBars, cfg.buyTimeframeMinutes, isShort = false, armedHere = armedBuy)

        val dow = java.time.Instant.ofEpochMilli(nowMs).atZone(ist).dayOfWeek
        val isWeekend = cfg.weekdaysOnly && (dow == java.time.DayOfWeek.SATURDAY || dow == java.time.DayOfWeek.SUNDAY)
        val dailyBlocked = (cfg.dailyMaxEntries > 0 && entriesToday >= cfg.dailyMaxEntries) ||
            (cfg.dailyMaxLosses > 0 && losses >= cfg.dailyMaxLosses)
        val windowState = when {
            isWeekend -> "WEEKEND_SKIP"
            dailyBlocked -> "DAILY_CAP"
            else -> "ACTIVE"
        }

        return Mt5EaHudTelemetry(
            enabled = true,
            fromLiveEa = false,
            windowState = windowState,
            entriesToday = entriesToday,
            maxEntries = cfg.dailyMaxEntries.coerceAtLeast(1),
            lossesToday = losses,
            maxLosses = cfg.dailyMaxLosses.coerceAtLeast(1),
            winsToday = wins,
            beToday = be,
            openToday = openCount,
            realizedNetToday = realizedNet,
            floatPnlToday = floatPnl,
            posFloatR = posFloatR,
            liveSpreadPts = snapshot.liveSpreads["BTCUSDT"] ?: cfg.spreadPoints,
            sNoTouch = sEv.noTouch,
            sAtrMult = sEv.atrMult,
            sAtrOk = sEv.atrOk,
            sBodyPct = sEv.bodyPct,
            sBodyOk = sEv.bodyOk,
            sStatus = sEv.status,
            sLiveNoTouch = sEv.liveNoTouch,
            sLiveBodyPct = sEv.liveBodyPct,
            sSecsLeft = sEv.secsLeft,
            bNoTouch = bEv.noTouch,
            bAtrMult = bEv.atrMult,
            bAtrOk = bEv.atrOk,
            bBodyPct = bEv.bodyPct,
            bBodyOk = bEv.bodyOk,
            bStatus = bEv.status,
            bLiveNoTouch = bEv.liveNoTouch,
            bLiveBodyPct = bEv.liveBodyPct,
            bSecsLeft = bEv.secsLeft,
            orderSummary = orderSummary,
            posSummary = posSummary,
            lockTrigR = beLockTrigR,
            lockProfitR = beLockProfitR,
            sEmaVal = sEv.emaVal,
            sGapPts = sEv.gapPts,
            sRangePts = sEv.rangePts,
            bEmaVal = bEv.emaVal,
            bGapPts = bEv.gapPts,
            bRangePts = bEv.rangePts,
            dayPf = dayPf,
            dayAvgPnl = dayAvgPnl,
            dayStreak = dayStreak
        )
    }
}
