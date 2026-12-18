package com.btcusdt.lab.engine

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.LiquiditySweepCandidateResult
import com.btcusdt.lab.model.LiquiditySweepConfig
import com.btcusdt.lab.model.LiquiditySweepMatrixConfig
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Exact PineScript v6 port of "Liquidity Sweep Breakout Strategy (1.5R)":
 * - Immediate-previous-candle sweep detection (strictInside on/off, minSweepTicks)
 * - Optional confirmed higher-timeframe EMA trend filter ([close[1], ta.ema(close, len)[1]])
 * - Single pending setup / single open position, replacement on newer valid sweep, pending expiry
 * - Entry confirmation: "Stop order on wick break" or "Wait for close beyond trigger"
 * - Fixed first-candle target (high[1] / low[1]); stop recalculated from actual fill at rewardRiskInput
 * - Sizing: "Fixed quantity" or "Risk per trade"
 */
object LiquiditySweepEngine {

    class BarSeries(
        val openMs: LongArray,
        val open: DoubleArray,
        val high: DoubleArray,
        val low: DoubleArray,
        val close: DoubleArray
    ) {
        val size: Int get() = openMs.size

        fun ema(period: Int): DoubleArray {
            val out = DoubleArray(size)
            if (size == 0) return out
            val p = period.coerceAtLeast(1)
            val k = 2.0 / (p + 1.0)
            var e = close[0]
            out[0] = e
            for (i in 1 until size) {
                e = close[i] * k + e * (1.0 - k)
                out[i] = e
            }
            return out
        }
    }

    fun buildSeries(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        stepMinutes: Int
    ): BarSeries {
        if (minuteArchive != null && minuteArchive.size > 0) {
            val stepMs = stepMinutes.coerceAtLeast(1) * 60_000L
            val n = minuteArchive.size
            val oMs = ArrayList<Long>(n / stepMinutes + 16)
            val op = ArrayList<Double>(n / stepMinutes + 16)
            val hi = ArrayList<Double>(n / stepMinutes + 16)
            val lo = ArrayList<Double>(n / stepMinutes + 16)
            val cl = ArrayList<Double>(n / stepMinutes + 16)
            var curBucket = -1L
            var bOpen = 0.0; var bHigh = 0.0; var bLow = 0.0; var bClose = 0.0
            for (i in 0 until n) {
                val ms = minuteArchive.openMs[i]
                val bucket = (ms / stepMs) * stepMs
                val o = minuteArchive.openCents[i] / minuteArchive.priceScale.toDouble()
                val h = minuteArchive.highCents[i] / minuteArchive.priceScale.toDouble()
                val l = minuteArchive.lowCents[i] / minuteArchive.priceScale.toDouble()
                val c = minuteArchive.closeCents[i] / minuteArchive.priceScale.toDouble()
                if (bucket != curBucket) {
                    if (curBucket >= 0L) {
                        oMs.add(curBucket); op.add(bOpen); hi.add(bHigh); lo.add(bLow); cl.add(bClose)
                    }
                    curBucket = bucket; bOpen = o; bHigh = h; bLow = l; bClose = c
                } else {
                    if (h > bHigh) bHigh = h
                    if (l < bLow) bLow = l
                    bClose = c
                }
            }
            if (curBucket >= 0L) {
                oMs.add(curBucket); op.add(bOpen); hi.add(bHigh); lo.add(bLow); cl.add(bClose)
            }
            return BarSeries(oMs.toLongArray(), op.toDoubleArray(), hi.toDoubleArray(), lo.toDoubleArray(), cl.toDoubleArray())
        }
        val effectiveStep = max(60, stepMinutes)
        if (effectiveStep == 60) {
            val n = hourly.size
            val oMs = LongArray(n) { hourly[it].openTimeMs }
            val op = DoubleArray(n) { hourly[it].open }
            val hi = DoubleArray(n) { hourly[it].high }
            val lo = DoubleArray(n) { hourly[it].low }
            val cl = DoubleArray(n) { hourly[it].close }
            return BarSeries(oMs, op, hi, lo, cl)
        }
        val stepMs = effectiveStep * 60_000L
        val oMs = ArrayList<Long>(hourly.size / 2 + 16)
        val op = ArrayList<Double>(hourly.size / 2 + 16)
        val hi = ArrayList<Double>(hourly.size / 2 + 16)
        val lo = ArrayList<Double>(hourly.size / 2 + 16)
        val cl = ArrayList<Double>(hourly.size / 2 + 16)
        var curBucket = -1L
        var bOpen = 0.0; var bHigh = 0.0; var bLow = 0.0; var bClose = 0.0
        for (c in hourly) {
            val bucket = (c.openTimeMs / stepMs) * stepMs
            if (bucket != curBucket) {
                if (curBucket >= 0L) {
                    oMs.add(curBucket); op.add(bOpen); hi.add(bHigh); lo.add(bLow); cl.add(bClose)
                }
                curBucket = bucket; bOpen = c.open; bHigh = c.high; bLow = c.low; bClose = c.close
            } else {
                if (c.high > bHigh) bHigh = c.high
                if (c.low < bLow) bLow = c.low
                bClose = c.close
            }
        }
        if (curBucket >= 0L) {
            oMs.add(curBucket); op.add(bOpen); hi.add(bHigh); lo.add(bLow); cl.add(bClose)
        }
        return BarSeries(oMs.toLongArray(), op.toDoubleArray(), hi.toDoubleArray(), lo.toDoubleArray(), cl.toDoubleArray())
    }

    /**
     * Maps each chart bar to the latest confirmed closed HTF bar's (close[1], ema[1]).
     */
    fun alignConfirmedHtf(
        chartOpenMs: LongArray,
        htfBars: BarSeries,
        htfStepMinutes: Int,
        htfEma: DoubleArray
    ): Pair<DoubleArray, DoubleArray> {
        val n = chartOpenMs.size
        val htfCloseOut = DoubleArray(n) { Double.NaN }
        val htfEmaOut = DoubleArray(n) { Double.NaN }
        if (htfBars.size == 0) return htfCloseOut to htfEmaOut
        val htfStepMs = htfStepMinutes.coerceAtLeast(1) * 60_000L
        var hPtr = -1
        for (i in 0 until n) {
            val t = chartOpenMs[i]
            while (hPtr + 1 < htfBars.size && htfBars.openMs[hPtr + 1] + htfStepMs <= t) {
                hPtr++
            }
            if (hPtr >= 0) {
                htfCloseOut[i] = htfBars.close[hPtr]
                htfEmaOut[i] = htfEma[hPtr]
            }
        }
        return htfCloseOut to htfEmaOut
    }

    private fun calcOrderQty(cfg: LiquiditySweepConfig, plannedEntry: Double, plannedStop: Double): Double {
        if (cfg.sizingMode == "Risk per trade") {
            val riskPerUnit = abs(plannedEntry - plannedStop)
            if (riskPerUnit <= 1e-9) return 0.0
            val step = cfg.quantityStep.coerceAtLeast(0.001)
            val rawQty = cfg.riskPerTrade.coerceAtLeast(0.01) / riskPerUnit
            return floor(rawQty / step) * step
        }
        return cfg.orderQuantity.coerceAtLeast(0.001) * 100.0
    }

    fun simulateOnSeries(
        bars: BarSeries,
        htfClose: DoubleArray?,
        htfEma: DoubleArray?,
        cfg: LiquiditySweepConfig,
        minuteArchive: PackedMinuteArchive? = null
    ): List<RawTradeLeg> {
        val n = bars.size
        if (n < 5) return emptyList()
        val rr = cfg.rewardRisk.coerceIn(0.1, 20.0)
        val tick = cfg.tickSize.coerceAtLeast(1e-8)
        val sweepBuffer = cfg.minSweepTicks.coerceAtLeast(0) * tick
        val commRate = (cfg.commissionPercent / 100.0).coerceAtLeast(0.0)
        val spreadPts = cfg.spreadPoints.coerceAtLeast(0.0)
        val isStopMode = cfg.entryMode != "Wait for close beyond trigger"
        val stepMs = cfg.timeframeMinutes.coerceAtLeast(1) * 60_000L
        val useMinutes = cfg.useIntrabar1m && minuteArchive != null && minuteArchive.size > 0 && cfg.timeframeMinutes > 1
        var mPtr = 0
        if (useMinutes && minuteArchive != null && bars.size > 1) {
            val firstNeedMs = bars.openMs[1]
            var lo = 0
            var hi = minuteArchive.size - 1
            var ans = minuteArchive.size
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (minuteArchive.openMs[mid] >= firstNeedMs) {
                    ans = mid
                    hi = mid - 1
                } else {
                    lo = mid + 1
                }
            }
            mPtr = ans
        }

        val legs = ArrayList<RawTradeLeg>(512)
        var tradeSeq = 0
        var curIstDay = -1
        var dayTrades = 0
        var dayLosses = 0

        // Position state
        var posDir = 0 // 1 = Long, -1 = Short, 0 = Flat
        var posEntry = 0.0
        var posEntryMs = 0L
        var posEntryBarIdx = -1
        var posInitRisk = 0.0
        var posQty = 0.0
        var posSl = 0.0
        var posTp = 0.0
        var posHigh = 0.0
        var posLow = 0.0
        var breakEvenTriggered = false
        var favorableExtreme = Double.NaN

        // Pending setup state
        var setupPending = false
        var pendingIsLong = false
        var entryOrderSubmitted = false
        var setupTarget = Double.NaN
        var setupTrigger = Double.NaN
        var setupSignalBar = -1

        for (i in 1 until n) {
            val tMs = bars.openMs[i]
            val o = bars.open[i]
            val h = bars.high[i]
            val l = bars.low[i]
            val c = bars.close[i]
            val prevH = bars.high[i - 1]
            val prevL = bars.low[i - 1]

            var closedThisCalc = false

            fun recordExit(exitMs: Long, exitP: Double, isSl: Boolean) {
                val gross = posDir * (exitP - posEntry) * posQty
                val comm = (posEntry + exitP) * posQty * commRate
                val net = gross - comm
                val entryIstDay = ((posEntryMs + 19_800_000L) / 86_400_000L).toInt()
                if (entryIstDay == curIstDay) {
                    dayTrades++
                    if (net < -1e-6) dayLosses++
                }
                val isBeExit = isSl && breakEvenTriggered && abs(exitP - posEntry) <= 1e-6
                tradeSeq++
                val sideTag = if (posDir > 0) "L" else "S"
                legs.add(
                    RawTradeLeg(
                        id = "LS-$tradeSeq-$sideTag",
                        entryMs = posEntryMs,
                        entryPrice = posEntry,
                        size = if (posDir > 0) posQty else -posQty,
                        exitMs = exitMs,
                        exitPrice = exitP,
                        exitId = if (isBeExit) "BE" else if (isSl) "SL" else "TP",
                        exitComment = if (isBeExit) "BE" else if (isSl) "SL" else "TP",
                        brokerPnl = net,
                        mfe = (if (posDir > 0) max(0.0, posHigh - posEntry) else max(0.0, posEntry - posLow)) * posQty,
                        mae = (if (posDir > 0) max(0.0, posEntry - posLow) else max(0.0, posHigh - posEntry)) * posQty,
                        highWhileOpen = posHigh,
                        lowWhileOpen = posLow,
                        slPrice = posSl,
                        tpPrice = posTp
                    )
                )
                posDir = 0
                closedThisCalc = true
                breakEvenTriggered = false
                favorableExtreme = Double.NaN
                setupTarget = Double.NaN
                setupTrigger = Double.NaN
                setupSignalBar = -1
            }

            fun evalSubBar(subMs: Long, so: Double, sh: Double, sl: Double, sc: Double) {
                if (posDir == 0 && setupPending && entryOrderSubmitted && isStopMode && !setupTarget.isNaN() && !setupTrigger.isNaN()) {
                    // 1x Spread Rule (Bid chart):
                    // LONG:  Buy at Ask (setupTrigger + spreadPts), exit SL/TP at Bid (rawSL / rawTP)
                    // SHORT: Sell at Bid (setupTrigger), exit SL/TP at Ask (rawSL + spreadPts / rawTP + spreadPts)
                    val effTrigger = if (pendingIsLong) setupTrigger + spreadPts else setupTrigger
                    val effTp = if (pendingIsLong) setupTarget else setupTarget + spreadPts
                    val triggered = if (pendingIsLong) sh >= effTrigger else sl <= effTrigger
                    if (triggered) {
                        val actualEntry = if (pendingIsLong) max(so, effTrigger) else min(so, effTrigger)
                        val validTarget = if (pendingIsLong) effTp > actualEntry else effTp < actualEntry
                        if (validTarget) {
                            val rawDist = abs(setupTarget - setupTrigger)
                            val actualStop = if (pendingIsLong) {
                                setupTrigger - rawDist / rr
                            } else {
                                (setupTrigger + rawDist / rr) + spreadPts
                            }
                            val minRiskPts = max(spreadPts * 2.0, actualEntry * 0.0003)
                            val slDistPts = abs(actualEntry - actualStop)
                            val qty = if (slDistPts >= minRiskPts) calcOrderQty(cfg, actualEntry, actualStop) else 0.0
                            if (qty > 0.0) {
                                posDir = if (pendingIsLong) 1 else -1
                                posEntry = actualEntry
                                posEntryMs = subMs
                                posEntryBarIdx = i
                                posInitRisk = slDistPts
                                posQty = qty
                                posSl = actualStop
                                posTp = effTp
                                posHigh = sh
                                posLow = sl
                                breakEvenTriggered = false
                                favorableExtreme = actualEntry
                                setupPending = false
                                entryOrderSubmitted = false

                                val hitTp = if (posDir > 0) sh >= posTp else sl <= posTp
                                val rawHitSl = if (posDir > 0) sl <= posSl else sh >= posSl
                                // Conservative tie-break: if SL is touched on entry bar/subbar, do not assume TP hit first
                                val postFillSl = rawHitSl
                                if (postFillSl) {
                                    recordExit(subMs, posSl, isSl = true)
                                } else if (hitTp) {
                                    recordExit(subMs, posTp, isSl = false)
                                }
                            }
                        } else {
                            setupPending = false
                            entryOrderSubmitted = false
                            setupTarget = Double.NaN
                            setupTrigger = Double.NaN
                            setupSignalBar = -1
                        }
                    }
                } else if (posDir != 0) {
                    if (sh > posHigh) posHigh = sh
                    if (sl < posLow) posLow = sl
                    val hitSl = if (posDir > 0) sl <= posSl else sh >= posSl
                    val hitTp = if (posDir > 0) sh >= posTp else sl <= posTp
                    if (hitSl || hitTp) {
                        val exitP = if (hitSl) {
                            if (posDir > 0) min(so, posSl) else max(so, posSl)
                        } else {
                            if (posDir > 0) max(so, posTp) else min(so, posTp)
                        }
                        recordExit(subMs, exitP, isSl = hitSl)
                    }
                }
            }

            // 1 & 2. Evaluate pending stop fills and open position exits (1m intrabar when available)
            if (useMinutes && minuteArchive != null && (posDir != 0 || (setupPending && entryOrderSubmitted && isStopMode))) {
                val barEndMs = tMs + stepMs
                while (mPtr < minuteArchive.size && minuteArchive.openMs[mPtr] < tMs) mPtr++
                var mIdx = mPtr
                while (mIdx < minuteArchive.size && minuteArchive.openMs[mIdx] < barEndMs) {
                    if (!closedThisCalc) {
                        evalSubBar(
                            minuteArchive.openMs[mIdx],
                            minuteArchive.openCents[mIdx] / minuteArchive.priceScale.toDouble(),
                            minuteArchive.highCents[mIdx] / minuteArchive.priceScale.toDouble(),
                            minuteArchive.lowCents[mIdx] / minuteArchive.priceScale.toDouble(),
                            minuteArchive.closeCents[mIdx] / minuteArchive.priceScale.toDouble()
                        )
                    }
                    mIdx++
                }
                mPtr = mIdx
            } else {
                evalSubBar(tMs, o, h, l, c)
            }

            if (posDir != 0 && !closedThisCalc && i > posEntryBarIdx && posInitRisk > 0.0) {
                // Pine BE & Trailing Stop evaluation on completed chart bar (applies prospectively)
                favorableExtreme = if (posDir > 0) max(favorableExtreme, h) else min(favorableExtreme, l)
                if (cfg.moveStopToBreakEven && !breakEvenTriggered) {
                    val reached = if (posDir > 0) {
                        h >= posEntry + posInitRisk * cfg.breakEvenTriggerR
                    } else {
                        l <= posEntry - posInitRisk * cfg.breakEvenTriggerR
                    }
                    if (reached) breakEvenTriggered = true
                }
                if (cfg.moveStopToBreakEven && breakEvenTriggered) {
                    posSl = if (posDir > 0) max(posSl, posEntry) else min(posSl, posEntry)
                }
                if (cfg.enableTrailingStop) {
                    val trailActive = if (posDir > 0) {
                        favorableExtreme >= posEntry + posInitRisk * cfg.trailStartR
                    } else {
                        favorableExtreme <= posEntry - posInitRisk * cfg.trailStartR
                    }
                    if (trailActive) {
                        val td = cfg.trailingDistance.coerceAtLeast(tick)
                        if (posDir > 0) {
                            val cand = min(favorableExtreme - td, posTp - tick)
                            posSl = max(posSl, cand)
                        } else {
                            val cand = max(favorableExtreme + td, posTp + tick)
                            posSl = min(posSl, cand)
                        }
                    }
                }
            }

            // 3. Confirmed close of bar i: sweep detection & pending setup updates
            val closesInsidePrevious = if (cfg.strictInside) (c > prevL && c < prevH) else (c >= prevL && c <= prevH)
            val takesPreviousHigh = h > prevH && (h - prevH) >= sweepBuffer
            val takesPreviousLow = l < prevL && (prevL - l) >= sweepBuffer
            val sweptHighOnly = closesInsidePrevious && takesPreviousHigh && !takesPreviousLow
            val sweptLowOnly = closesInsidePrevious && takesPreviousLow && !takesPreviousHigh
            val shortSweep = sweptHighOnly && l > prevL
            val longSweep = sweptLowOnly && h < prevH

            var longTrendAllowed = true
            var shortTrendAllowed = true
            if (cfg.useTrendFilter && htfClose != null && htfEma != null) {
                val tc = htfClose[i]
                val te = htfEma[i]
                if (!tc.isNaN() && !te.isNaN()) {
                    longTrendAllowed = tc > te
                    shortTrendAllowed = tc < te
                } else {
                    longTrendAllowed = false
                    shortTrendAllowed = false
                }
            }

            val pendingExpired = setupPending && posDir == 0 && cfg.pendingExpiry > 0 && setupSignalBar >= 0 && (i - setupSignalBar) > cfg.pendingExpiry
            if (pendingExpired) {
                setupPending = false
                entryOrderSubmitted = false
                setupTarget = Double.NaN
                setupTrigger = Double.NaN
                setupSignalBar = -1
            }

            // Replace older unfilled setup if a newer valid sweep forms
            val replacementShort = setupPending && posDir == 0 && !closedThisCalc && !pendingExpired && cfg.shortsEnabled && shortSweep && shortTrendAllowed
            val replacementLong = setupPending && posDir == 0 && !closedThisCalc && !pendingExpired && cfg.longsEnabled && longSweep && longTrendAllowed
            if (replacementShort || replacementLong) {
                setupPending = false
                entryOrderSubmitted = false
                setupTarget = Double.NaN
                setupTrigger = Double.NaN
                setupSignalBar = -1
            }

            // Close-confirmed breakout entry ("Wait for close beyond trigger")
            if (setupPending && !entryOrderSubmitted && !pendingExpired && posDir == 0 && !isStopMode) {
                if (pendingIsLong && c > setupTrigger + spreadPts) {
                    val actualEntry = c
                    val effTp = setupTarget
                    if (actualEntry < effTp) {
                        val rawDist = abs(setupTarget - setupTrigger)
                        val plannedStop = setupTrigger - rawDist / rr
                        val qty = calcOrderQty(cfg, actualEntry, plannedStop)
                        if (qty > 0.0) {
                            posDir = 1
                            posEntry = actualEntry
                            posEntryMs = tMs
                            posEntryBarIdx = i
                            posInitRisk = abs(actualEntry - plannedStop)
                            posQty = qty
                            posSl = plannedStop
                            posTp = effTp
                            posHigh = c
                            posLow = c
                            breakEvenTriggered = false
                            favorableExtreme = actualEntry
                            setupPending = false
                            entryOrderSubmitted = false
                        } else {
                            setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                        }
                    } else {
                        setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                    }
                } else if (!pendingIsLong && c < setupTrigger) {
                    val actualEntry = c
                    val effTp = setupTarget + spreadPts
                    if (actualEntry > effTp) {
                        val rawDist = abs(setupTarget - setupTrigger)
                        val plannedStop = (setupTrigger + rawDist / rr) + spreadPts
                        val qty = calcOrderQty(cfg, actualEntry, plannedStop)
                        if (qty > 0.0) {
                            posDir = -1
                            posEntry = actualEntry
                            posEntryMs = tMs
                            posEntryBarIdx = i
                            posInitRisk = abs(actualEntry - plannedStop)
                            posQty = qty
                            posSl = plannedStop
                            posTp = effTp
                            posHigh = c
                            posLow = c
                            breakEvenTriggered = false
                            favorableExtreme = actualEntry
                            setupPending = false
                            entryOrderSubmitted = false
                        } else {
                            setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                        }
                    } else {
                        setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                    }
                }
            }

            fun isWeekendMs(ms: Long): Boolean {
                if (!cfg.weekdaysOnly) return false
                val istDay = ((ms + 19_800_000L) / 86_400_000L).toInt()
                val dow = ((istDay + 4) % 7 + 7) % 7
                return dow == 0 || dow == 6
            }

            fun isAllowedSessionMs(ms: Long): Boolean {
                val mode = cfg.sessionFilter.uppercase()
                if (mode == "ALL" || mode.isBlank()) return true
                val istMinOfDay = (((ms + 19_800_000L) % 86_400_000L) / 60_000L).toInt()
                return when (mode) {
                    "LDN_NY" -> istMinOfDay in (13 * 60)..(23 * 60 + 30)
                    "NY" -> istMinOfDay >= (18 * 60) || istMinOfDay <= (2 * 60 + 30)
                    "TOKYO_LDN" -> istMinOfDay in (5 * 60 + 30)..(18 * 60 + 30)
                    else -> true
                }
            }

            val barIstDay = ((tMs + 19_800_000L) / 86_400_000L).toInt()
            if (barIstDay != curIstDay) {
                curIstDay = barIstDay
                dayTrades = 0
                dayLosses = 0
            }
            val dailyCapOk = (cfg.dailyMaxTrades <= 0 || dayTrades < cfg.dailyMaxTrades) &&
                (cfg.dailyMaxLosses <= 0 || dayLosses < cfg.dailyMaxLosses)

            // Arm a fresh sweep only when flat, in allowed session/day, and under daily caps
            val canArmSetup = posDir == 0 && !setupPending && !closedThisCalc && !isWeekendMs(tMs) && isAllowedSessionMs(tMs) && dailyCapOk
            val acceptedShort = canArmSetup && cfg.shortsEnabled && shortSweep && shortTrendAllowed
            val acceptedLong = canArmSetup && cfg.longsEnabled && longSweep && longTrendAllowed

            if (acceptedShort) {
                val rewardDistance = l - prevL
                if (rewardDistance > 0.0) {
                    setupPending = true
                    pendingIsLong = false
                    entryOrderSubmitted = false
                    setupTarget = prevL
                    setupTrigger = l
                    setupSignalBar = i
                    if (isStopMode) {
                        val plannedStop = l + (l - prevL) / rr
                        val plannedQty = calcOrderQty(cfg, l, plannedStop)
                        if (plannedQty > 0.0) {
                            entryOrderSubmitted = true
                        } else {
                            setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                        }
                    }
                }
            } else if (acceptedLong) {
                val rewardDistance = prevH - h
                if (rewardDistance > 0.0) {
                    setupPending = true
                    pendingIsLong = true
                    entryOrderSubmitted = false
                    setupTarget = prevH
                    setupTrigger = h
                    setupSignalBar = i
                    if (isStopMode) {
                        val plannedStop = h - (prevH - h) / rr
                        val plannedQty = calcOrderQty(cfg, h, plannedStop)
                        if (plannedQty > 0.0) {
                            entryOrderSubmitted = true
                        } else {
                            setupPending = false; setupTarget = Double.NaN; setupTrigger = Double.NaN; setupSignalBar = -1
                        }
                    }
                }
            }
        }
        return legs
    }

    private fun parseDateBoundMs(dateStr: String, endOfDay: Boolean): Long? {
        val s = dateStr.trim()
        if (s.isBlank()) return null
        return runCatching {
            val d = java.time.LocalDate.parse(s)
            if (endOfDay) d.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() - 1L
            else d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
    }

    fun simulateLegs(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        cfg: LiquiditySweepConfig
    ): List<RawTradeLeg> {
        val bars = buildSeries(hourly, minuteArchive, cfg.timeframeMinutes)
        if (bars.size < 5) return emptyList()
        var htfClose: DoubleArray? = null
        var htfEma: DoubleArray? = null
        if (cfg.useTrendFilter) {
            val htfStep = max(cfg.timeframeMinutes, cfg.trendTimeframeMinutes)
            val htfBars = buildSeries(hourly, minuteArchive, htfStep)
            val emaArr = htfBars.ema(cfg.trendEmaLength)
            val aligned = alignConfirmedHtf(bars.openMs, htfBars, htfStep, emaArr)
            htfClose = aligned.first
            htfEma = aligned.second
        }
        val allLegs = simulateOnSeries(bars, htfClose, htfEma, cfg, minuteArchive)
        val startMs = parseDateBoundMs(cfg.startDate, endOfDay = false)
        val endMs = parseDateBoundMs(cfg.endDate, endOfDay = true)
        if (startMs == null && endMs == null) return allLegs
        return allLegs.filter { leg ->
            (startMs == null || leg.entryMs >= startMs) && (endMs == null || leg.entryMs <= endMs)
        }
    }

    suspend fun runMatrixSweep(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        cfg: LiquiditySweepMatrixConfig,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): List<LiquiditySweepCandidateResult> {
        if (hourly.isEmpty() && (minuteArchive == null || minuteArchive.size == 0)) return emptyList()

        fun parseInts(s: String, fb: List<Int>) = s.split(',').mapNotNull { it.trim().toIntOrNull() }.distinct().ifEmpty { fb }
        fun parseDoubles(s: String, fb: List<Double>) = s.split(',').mapNotNull { it.trim().toDoubleOrNull() }.distinct().ifEmpty { fb }
        fun parseTokens(s: String, fb: List<String>) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { fb }
        fun parseBools(s: String, fb: List<Boolean>) = s.split(',').mapNotNull {
            when (it.trim().lowercase()) {
                "true", "1", "yes" -> true
                "false", "0", "no" -> false
                else -> null
            }
        }.distinct().ifEmpty { fb }

        val tfs = parseInts(cfg.timeframesRange, listOf(15, 30, 60))
        val rrs = parseDoubles(cfg.rrRange, listOf(1.5, 2.0, 2.5, 3.0, 3.5, 4.0, 4.5, 5.0))
        val stricts = parseBools(cfg.strictInsideRange, listOf(true))
        val entryModes = parseTokens(cfg.entryModesRange, listOf("Stop order on wick break"))
        val expiries = parseInts(cfg.pendingExpiryRange, listOf(1, 2, 3))
        val ticksList = parseInts(cfg.minSweepTicksRange, listOf(0))
        val dirs = parseTokens(cfg.directionsRange, listOf("BOTH"))
        val sizingModes = parseTokens(cfg.sizingModesRange, listOf("Fixed quantity", "Risk per trade"))
        val moveBes = parseBools(cfg.moveBeRange, listOf(true))
        val beRs = parseDoubles(cfg.beTriggerRRange, listOf(1.0, 2.0, 3.0, 4.0))
        val enTrails = parseBools(cfg.enableTrailRange, listOf(false))
        val trStarts = parseDoubles(cfg.trailStartRRange, listOf(1.0))
        val trDists = parseDoubles(cfg.trailingDistRange, listOf(1.0))
        val useTrends = parseBools(cfg.useTrendFilterRange, listOf(true))
        val trendTfs = parseInts(cfg.trendTimeframesRange, listOf(60))
        val trendEmas = parseInts(cfg.trendEmaLengthsRange, listOf(50, 100, 150, 200))
        val sessionFilters = parseTokens(cfg.sessionFiltersRange, listOf("ALL"))
        val dailyMaxLossesList = parseInts(cfg.dailyMaxLossesRange, listOf(0))

        data class Combo(
            val tf: Int, val rr: Double, val strict: Boolean, val entryMode: String,
            val expiry: Int, val ticks: Int, val dir: String, val sizingMode: String,
            val moveBe: Boolean, val beR: Double,
            val enTrail: Boolean, val trStart: Double, val trDist: Double,
            val useTrend: Boolean, val trendTf: Int, val trendEma: Int,
            val sessionFilter: String, val dailyMaxLosses: Int
        )

        val allCombos = ArrayList<Combo>(2500)
        for (tf in tfs) for (rr in rrs) for (st in stricts) for (em in entryModes)
            for (ex in expiries) for (tk in ticksList) for (dr in dirs) for (sm in sizingModes)
                for (beOn in moveBes) for (trOn in enTrails) for (ut in useTrends)
                    for (sf in sessionFilters) for (dml in dailyMaxLossesList) {
                        val beList = if (beOn) beRs else listOf(1.0)
                        val trSList = if (trOn) trStarts else listOf(1.0)
                        val trDList = if (trOn) trDists else listOf(1.0)
                        val ttfList = if (ut) trendTfs.filter { it > tf }.ifEmpty { listOf(max(tf, trendTfs.first())) } else listOf(trendTfs.first())
                        val teList = if (ut) trendEmas else listOf(trendEmas.first())
                        for (beR in beList) for (trS in trSList) for (trD in trDList) for (ttf in ttfList) for (te in teList) {
                            allCombos.add(Combo(tf, rr, st, em, ex, tk, dr, sm, beOn, beR, trOn, trS, trD, ut, ttf, te, sf, dml))
                        }
                    }

        val budget = cfg.budget.coerceIn(1, 5000)
        val sampled = if (allCombos.size <= budget) allCombos else allCombos.shuffled(java.util.Random(42L)).take(budget)

        val seriesCache = HashMap<Int, BarSeries>()
        val htfCache = HashMap<Triple<Int, Int, Int>, Pair<DoubleArray, DoubleArray>>()

        fun getSeries(tf: Int): BarSeries = seriesCache.getOrPut(tf) { buildSeries(hourly, minuteArchive, tf) }

        val startBound = parseDateBoundMs(cfg.startDate, endOfDay = false)
        val endBound = parseDateBoundMs(cfg.endDate, endOfDay = true)
        val rawFirstMs = getSeries(tfs.first()).openMs.firstOrNull() ?: 0L
        val rawLastMs = getSeries(tfs.first()).openMs.lastOrNull() ?: 0L
        val firstMs = startBound?.coerceAtLeast(rawFirstMs) ?: rawFirstMs
        val lastMs = endBound?.coerceAtMost(rawLastMs) ?: rawLastMs
        val span = (lastMs - firstMs).coerceAtLeast(1L)
        val trainEnd = firstMs + (span * 0.60).toLong()
        val valEnd = firstMs + (span * 0.80).toLong()

        fun sliceRange(series: BarSeries): IntRange {
            if (series.size == 0 || (startBound == null && endBound == null)) return 0 until series.size
            val sBound = startBound?.let { it - 2L * 86_400_000L } ?: Long.MIN_VALUE
            val eBound = endBound ?: Long.MAX_VALUE
            var lo = 0; var hi = series.size - 1; var startIdx = 0
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (series.openMs[mid] >= sBound) { startIdx = mid; hi = mid - 1 } else lo = mid + 1
            }
            lo = startIdx; hi = series.size - 1; var endIdx = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (series.openMs[mid] <= eBound) { endIdx = mid; lo = mid + 1 } else hi = mid - 1
            }
            return if (startIdx <= endIdx) startIdx..endIdx else 0 until 0
        }

        val slicedSeriesCache = HashMap<Int, Pair<BarSeries, IntRange>>()
        fun getSlicedSeries(tf: Int): Pair<BarSeries, IntRange> = slicedSeriesCache.getOrPut(tf) {
            val full = getSeries(tf)
            val r = sliceRange(full)
            if (r.first == 0 && r.last == full.size - 1) full to r
            else if (r.isEmpty()) BarSeries(LongArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0), DoubleArray(0)) to (0 until 0)
            else BarSeries(
                full.openMs.copyOfRange(r.first, r.last + 1),
                full.open.copyOfRange(r.first, r.last + 1),
                full.high.copyOfRange(r.first, r.last + 1),
                full.low.copyOfRange(r.first, r.last + 1),
                full.close.copyOfRange(r.first, r.last + 1)
            ) to r
        }

        for (c in sampled) {
            val (slicedBars, r) = getSlicedSeries(c.tf)
            if (c.useTrend && slicedBars.size > 0) {
                htfCache.getOrPut(Triple(c.tf, c.trendTf, c.trendEma)) {
                    val fullBars = getSeries(c.tf)
                    val htfBars = getSeries(c.trendTf)
                    val (hc, he) = alignConfirmedHtf(fullBars.openMs, htfBars, c.trendTf, htfBars.ema(c.trendEma))
                    if (r.first == 0 && r.last == fullBars.size - 1) hc to he
                    else hc.copyOfRange(r.first, r.last + 1) to he.copyOfRange(r.first, r.last + 1)
                }
            }
        }

        fun snap(legs: List<RawTradeLeg>): PeriodMetricSnapshot {
            if (legs.isEmpty()) return PeriodMetricSnapshot(0, 0.0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
            var eq = 0.0; var peak = 0.0; var dd = 0.0
            var curW = 0; var maxW = 0; var curL = 0; var maxL = 0
            var wins = 0; var losses = 0; var flat = 0
            var grossW = 0.0; var grossL = 0.0
            for (l in legs) {
                val p = l.brokerPnl ?: 0.0
                eq += p
                if (eq > peak) peak = eq
                val d = peak - eq
                if (d > dd) dd = d
                if (p > 1e-6) {
                    wins++; grossW += p; curW++; curL = 0; if (curW > maxW) maxW = curW
                } else if (p < -1e-6) {
                    losses++; grossL += -p; curL++; curW = 0; if (curL > maxL) maxL = curL
                } else {
                    flat++
                }
            }
            val dec = wins + losses
            val pf = if (grossL > 1e-9) grossW / grossL else if (grossW > 0.0) 99.0 else 0.0
            val wr = if (dec > 0) (wins * 100.0) / dec else 0.0
            return PeriodMetricSnapshot(
                trades = legs.size,
                pnl = eq,
                wins = wins,
                losses = losses,
                flat = flat,
                maxWins = maxW,
                maxLosses = maxL,
                dd = dd,
                pf = pf,
                winRate = wr
            )
        }

        val doneCount = AtomicInteger(0)
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val chunkSize = ((sampled.size + workers - 1) / workers).coerceAtLeast(1)
        val rawResults = coroutineScope {
            sampled.chunked(chunkSize).map { chunk ->
                async(Dispatchers.Default) {
                    val local = ArrayList<LiquiditySweepCandidateResult>(chunk.size)
                    for (c in chunk) {
                        currentCoroutineContext().ensureActive()
                        val idx = doneCount.incrementAndGet()
                        if (idx % 25 == 0 || idx == sampled.size) {
                            onProgress((idx.toFloat() / sampled.size.coerceAtLeast(1)).coerceIn(0f, 0.99f), "Sweeping $idx/${sampled.size} (${c.tf}m ${c.rr}R)...")
                        }
                        val bars = getSlicedSeries(c.tf).first
                        var htfClose: DoubleArray? = null
                        var htfEma: DoubleArray? = null
                        if (c.useTrend) {
                            val aligned = htfCache[Triple(c.tf, c.trendTf, c.trendEma)]
                            htfClose = aligned?.first
                            htfEma = aligned?.second
                        }
                        val runCfg = LiquiditySweepConfig(
                            timeframeMinutes = c.tf,
                            strictInside = c.strict,
                            longsEnabled = c.dir != "SHORT",
                            shortsEnabled = c.dir != "LONG",
                            minSweepTicks = c.ticks,
                            tickSize = cfg.tickSize,
                            entryMode = c.entryMode,
                            rewardRisk = c.rr,
                            pendingExpiry = c.expiry,
                            sizingMode = c.sizingMode,
                            orderQuantity = cfg.orderQuantity,
                            riskPerTrade = cfg.riskPerTrade,
                            quantityStep = cfg.quantityStep,
                            useIntrabar1m = cfg.useIntrabar1m,
                            weekdaysOnly = cfg.weekdaysOnly,
                            moveStopToBreakEven = c.moveBe,
                            breakEvenTriggerR = c.beR,
                            enableTrailingStop = c.enTrail,
                            trailStartR = c.trStart,
                            trailingDistance = c.trDist,
                            useTrendFilter = c.useTrend,
                            trendTimeframeMinutes = c.trendTf,
                            trendEmaLength = c.trendEma,
                            commissionPercent = cfg.commissionPercent,
                            spreadPoints = cfg.spreadPoints,
                            sessionFilter = c.sessionFilter,
                            dailyMaxLosses = c.dailyMaxLosses
                        )
                        val allLegs = simulateOnSeries(bars, htfClose, htfEma, runCfg, minuteArchive)
                        val legs = if (startBound == null && endBound == null) allLegs else allLegs.filter {
                            (startBound == null || it.entryMs >= startBound) && (endBound == null || it.entryMs <= endBound)
                        }
                        val allSnap = snap(legs)
                        if (allSnap.trades < 15) continue
                        val trainSnap = snap(legs.filter { it.entryMs < trainEnd })
                        val valSnap = snap(legs.filter { it.entryMs in trainEnd until valEnd })
                        val holdSnap = snap(legs.filter { it.entryMs >= valEnd })
                        val emTag = if (c.entryMode.startsWith("Stop")) "STP" else "CLS"
                        val stTag = if (c.strict) "STR" else "INC"
                        val trTag = if (c.useTrend) "EMA${c.trendEma}@${c.trendTf}m" else "NoEMA"
                        val beTag = if (c.moveBe) " BE${c.beR}R" else ""
                        val tlTag = if (c.enTrail) " TR${c.trStart}R/${c.trDist}" else ""
                        val sfTag = if (c.sessionFilter != "ALL") " ${c.sessionFilter}" else ""
                        val dlTag = if (c.dailyMaxLosses > 0) " MaxL${c.dailyMaxLosses}" else ""
                        val szTag = if (c.sizingMode == "Risk per trade") " Risk\$${cfg.riskPerTrade.toInt()}" else " Fix${cfg.orderQuantity}"
                        val label = "${c.tf}m ${c.rr}R $emTag $stTag $trTag ${c.dir} Exp${c.expiry}$beTag$tlTag$sfTag$dlTag$szTag"
                        local.add(
                            LiquiditySweepCandidateResult(
                                rank = 0,
                                name = label,
                                timeframeMinutes = c.tf,
                                rewardRisk = c.rr,
                                strictInside = c.strict,
                                entryMode = c.entryMode,
                                pendingExpiry = c.expiry,
                                minSweepTicks = c.ticks,
                                directionMode = c.dir,
                                sizingMode = c.sizingMode,
                                orderQuantity = cfg.orderQuantity,
                                riskPerTrade = cfg.riskPerTrade,
                                moveStopToBreakEven = c.moveBe,
                                breakEvenTriggerR = c.beR,
                                enableTrailingStop = c.enTrail,
                                trailStartR = c.trStart,
                                trailingDistance = c.trDist,
                                useTrendFilter = c.useTrend,
                                trendTimeframeMinutes = c.trendTf,
                                trendEmaLength = c.trendEma,
                                weekdaysOnly = cfg.weekdaysOnly,
                                sessionFilter = c.sessionFilter,
                                dailyMaxLosses = c.dailyMaxLosses,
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
        onProgress(1f, "Ranked ${rawResults.size} Liquidity Sweep presets")
        return rawResults.sortedWith(
            compareByDescending<LiquiditySweepCandidateResult> { it.validation.pf }
                .thenByDescending { it.all.pnl }
        ).mapIndexed { i, r -> r.copy(rank = i + 1) }
    }

    fun defaultSpreadFor(symbol: com.btcusdt.lab.model.MarketSymbol): Double = when (symbol) {
        com.btcusdt.lab.model.MarketSymbol.BTCUSDT -> 30.0
        com.btcusdt.lab.model.MarketSymbol.XAUUSD -> 0.20
        else -> 1.5
    }

    fun encodeConfigComment(symbol: com.btcusdt.lab.model.MarketSymbol, cfg: LiquiditySweepConfig): String {
        val o = org.json.JSONObject().apply {
            put("symbol", symbol.symbol)
            put("tf", cfg.timeframeMinutes)
            put("strict", cfg.strictInside)
            put("longs", cfg.longsEnabled)
            put("shorts", cfg.shortsEnabled)
            put("minTicks", cfg.minSweepTicks)
            put("tickSize", cfg.tickSize)
            put("entryMode", cfg.entryMode)
            put("rr", cfg.rewardRisk)
            put("expiry", cfg.pendingExpiry)
            put("sizingMode", cfg.sizingMode)
            put("orderQty", cfg.orderQuantity)
            put("riskPerTrade", cfg.riskPerTrade)
            put("qtyStep", cfg.quantityStep)
            put("moveBe", cfg.moveStopToBreakEven)
            put("beR", cfg.breakEvenTriggerR)
            put("enTrail", cfg.enableTrailingStop)
            put("trStart", cfg.trailStartR)
            put("trDist", cfg.trailingDistance)
            put("useTrend", cfg.useTrendFilter)
            put("trendTf", cfg.trendTimeframeMinutes)
            put("trendEma", cfg.trendEmaLength)
            put("startDate", cfg.startDate)
            put("endDate", cfg.endDate)
            put("use1m", cfg.useIntrabar1m)
            put("weekdaysOnly", cfg.weekdaysOnly)
            put("commPct", cfg.commissionPercent)
            put("spreadPts", cfg.spreadPoints)
            put("sessionFilter", cfg.sessionFilter)
            put("dailyMaxLosses", cfg.dailyMaxLosses)
        }
        return "// LS_CFG:$o"
    }

    fun decodeConfigComment(pineCode: String): Pair<com.btcusdt.lab.model.MarketSymbol, LiquiditySweepConfig>? = runCatching {
        val line = pineCode.lineSequence().firstOrNull { it.startsWith("// LS_CFG:") } ?: return null
        val o = org.json.JSONObject(line.removePrefix("// LS_CFG:").trim())
        val symStr = o.optString("symbol", "BTCUSDT")
        val sym = com.btcusdt.lab.model.MarketSymbol.entries.firstOrNull { it.symbol == symStr }
            ?: com.btcusdt.lab.model.MarketSymbol.BTCUSDT
        val defSpread = defaultSpreadFor(sym)
        val cfg = LiquiditySweepConfig(
            timeframeMinutes = o.optInt("tf", 15),
            strictInside = o.optBoolean("strict", true),
            longsEnabled = o.optBoolean("longs", true),
            shortsEnabled = o.optBoolean("shorts", true),
            minSweepTicks = o.optInt("minTicks", 0),
            tickSize = o.optDouble("tickSize", 0.01),
            entryMode = o.optString("entryMode", "Stop order on wick break"),
            rewardRisk = o.optDouble("rr", 5.0),
            pendingExpiry = o.optInt("expiry", 1),
            sizingMode = o.optString("sizingMode", "Fixed quantity"),
            orderQuantity = o.optDouble("orderQty", 0.10),
            riskPerTrade = o.optDouble("riskPerTrade", 100.0),
            quantityStep = o.optDouble("qtyStep", 0.001),
            moveStopToBreakEven = o.optBoolean("moveBe", false),
            breakEvenTriggerR = o.optDouble("beR", 1.0),
            enableTrailingStop = o.optBoolean("enTrail", false),
            trailStartR = o.optDouble("trStart", 1.0),
            trailingDistance = o.optDouble("trDist", 1.0),
            useTrendFilter = o.optBoolean("useTrend", true),
            trendTimeframeMinutes = o.optInt("trendTf", 60),
            trendEmaLength = o.optInt("trendEma", 100),
            startDate = o.optString("startDate", ""),
            endDate = o.optString("endDate", ""),
            useIntrabar1m = o.optBoolean("use1m", true),
            weekdaysOnly = o.optBoolean("weekdaysOnly", false),
            commissionPercent = o.optDouble("commPct", 0.0),
            spreadPoints = o.optDouble("spreadPts", defSpread),
            sessionFilter = o.optString("sessionFilter", "ALL"),
            dailyMaxLosses = o.optInt("dailyMaxLosses", 0)
        )
        sym to cfg
    }.getOrNull()
}
