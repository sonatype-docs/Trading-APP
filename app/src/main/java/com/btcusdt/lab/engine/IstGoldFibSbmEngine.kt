package com.btcusdt.lab.engine

import com.btcusdt.lab.model.BoxKind
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SessionBox
import com.btcusdt.lab.model.StrategyRunPayload
import com.btcusdt.lab.model.ZonePlan
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Native 1-minute simulator for the "IST Gold Fib Strategy (2 PM & SBM 5/7 PM)" Pine v6 script.
 *
 * Supports both:
 * - Mode "2 PM IST": 14:00 IST reference candle Fib (+1.5/+2.5 short, -0.5/-1.5 long), 3:1 R:R, up to 2 trades/day.
 * - Mode "SBM (5 PM & 7 PM)": 3-candle clubbed setups (16:56-16:58 -> 17:00 window, 18:56-18:58 -> 19:00 window)
 *   with 5 PM + 7 PM pyramiding when aligned & SL within 5 PM, or 7 PM takeover otherwise.
 */
object IstGoldFibSbmEngine {

    private const val IST_OFFSET_MS = 19_800_000L
    private const val DAY_MS = 86_400_000L
    const val MODE_2PM = "2 PM IST"
    const val MODE_SBM = "SBM (5 PM & 7 PM)"

    data class Params(
        val strategyMode: String = MODE_2PM,
        val ref2pmHour: Int = 14,
        val ref2pmMinute: Int = 0,
        val sbm5CandleHour: Int = 16,
        val sbm5StartMin: Int = 56,
        val sbm5EndMin: Int = 58,
        val sbm5TradeHour: Int = 17,
        val sbm7CandleHour: Int = 18,
        val sbm7StartMin: Int = 56,
        val sbm7EndMin: Int = 58,
        val sbm7TradeHour: Int = 19,
        val upperEntryRatio: Double = 1.5,
        val upperStopRatio: Double = 2.5,
        val lowerEntryRatio: Double = -0.5,
        val lowerStopRatio: Double = -1.5,
        val rewardRisk: Double = 3.0,
        val fixedRiskUsd: Double = 10.0,
        val quantityMin: Double = 0.001,
        val quantityStep: Double = 0.001,
        val pointValue: Double = 1.0,
        val cutoffHour: Int = 23,
        val cutoffMinute: Int = 59,
        val maxTrades2pm: Int = 2
    )

    fun parseParams(pineCode: String?): Params {
        if (pineCode.isNullOrBlank()) return Params()
        fun strVal(varName: String, def: String): String {
            val rx = Regex("""\b$varName\s*=\s*input\.string\(\s*"([^"]+)"""")
            return rx.find(pineCode)?.groupValues?.getOrNull(1) ?: def
        }
        fun intVal(varName: String, def: Int): Int {
            val rx = Regex("""\b$varName\s*=\s*input\.int\(\s*(-?\d+)""")
            return rx.find(pineCode)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: def
        }
        fun dblVal(varName: String, def: Double): Double {
            val rx = Regex("""\b$varName\s*=\s*input\.float\(\s*(-?\d+(?:\.\d+)?)""")
            return rx.find(pineCode)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: def
        }
        return Params(
            strategyMode = strVal("strategyModeInput", MODE_2PM),
            ref2pmHour = intVal("ref2pmHourInput", 14),
            ref2pmMinute = intVal("ref2pmMinuteInput", 0),
            sbm5CandleHour = intVal("sbm5CandleHourInput", 16),
            sbm5StartMin = intVal("sbm5StartMinInput", 56),
            sbm5EndMin = intVal("sbm5EndMinInput", 58),
            sbm5TradeHour = intVal("sbm5TradeHourInput", 17),
            sbm7CandleHour = intVal("sbm7CandleHourInput", 18),
            sbm7StartMin = intVal("sbm7StartMinInput", 56),
            sbm7EndMin = intVal("sbm7EndMinInput", 58),
            sbm7TradeHour = intVal("sbm7TradeHourInput", 19),
            upperEntryRatio = dblVal("upperEntryRatioInput", 1.5),
            upperStopRatio = dblVal("upperStopRatioInput", 2.5),
            lowerEntryRatio = dblVal("lowerEntryRatioInput", -0.5),
            lowerStopRatio = dblVal("lowerStopRatioInput", -1.5),
            rewardRisk = dblVal("rewardRiskInput", 3.0),
            fixedRiskUsd = dblVal("fixedRiskUsdInput", 10.0),
            quantityMin = dblVal("quantityMinInput", 0.001),
            quantityStep = dblVal("quantityStepInput", 0.001),
            pointValue = dblVal("pointValueInput", 1.0),
            cutoffHour = intVal("cutoffHourInput", 23),
            cutoffMinute = intVal("cutoffMinuteInput", 59),
            maxTrades2pm = intVal("maxTrades2pmInput", 2).coerceIn(1, 2)
        )
    }

    private enum class Side { LONG, SHORT }

    private data class OpenTrade(
        val id: String,
        val entryId: String,
        val side: Side,
        val entryMs: Long,
        val entryPrice: Double,
        val slPrice: Double,
        val tpPrice: Double,
        val qty: Double,
        var highWhileOpen: Double,
        var lowWhileOpen: Double
    )

    fun simulate(
        archive: PackedMinuteArchive,
        pineCode: String? = null,
        onProgress: (Float) -> Unit = {}
    ): StrategyRunPayload {
        val p = parseParams(pineCode)
        val n = archive.size
        if (n == 0) {
            return StrategyRunPayload(
                label = "IST Gold Fib (${p.strategyMode})",
                scriptSha256 = "ist-gold-fib-sbm-v1",
                fromUtc = "",
                toUtc = "",
                boxes = emptyList(),
                plans = emptyList(),
                rawLegs = emptyList(),
                brokerEngineDrawdown = 0.0
            )
        }

        val openMs = archive.openMs
        val highC = archive.highCents
        val lowC = archive.lowCents
        val closeC = archive.closeCents

        val boxes = ArrayList<SessionBox>(4000)
        val plans = ArrayList<ZonePlan>(4000)
        val rawLegs = ArrayList<RawTradeLeg>(4000)

        val openTrades = ArrayList<OpenTrade>(2)
        var seq = 0
        var equity = 0.0
        var peakEquity = 0.0
        var maxDd = 0.0

        fun riskQuantity(closePx: Double, stopPx: Double): Double {
            val unitRisk = abs(closePx - stopPx) * p.pointValue
            val minimum = ceil(p.quantityMin / p.quantityStep) * p.quantityStep
            if (unitRisk <= 1e-12) return minimum
            val rounded = floor(p.fixedRiskUsd / unitRisk / p.quantityStep + 1e-9) * p.quantityStep
            return max(minimum, rounded)
        }

        fun recordClosed(t: OpenTrade, exitMs: Long, exitPrice: Double, comment: String): Double {
            val gross = if (t.side == Side.LONG) {
                (exitPrice - t.entryPrice) * t.qty
            } else {
                (t.entryPrice - exitPrice) * t.qty
            }
            val mfe = if (t.side == Side.LONG) {
                max(0.0, (t.highWhileOpen - t.entryPrice) * t.qty)
            } else {
                max(0.0, (t.entryPrice - t.lowWhileOpen) * t.qty)
            }
            val mae = if (t.side == Side.LONG) {
                max(0.0, (t.entryPrice - t.lowWhileOpen) * t.qty)
            } else {
                max(0.0, (t.highWhileOpen - t.entryPrice) * t.qty)
            }

            equity += gross
            if (equity > peakEquity) peakEquity = equity
            val dd = peakEquity - equity
            if (dd > maxDd) maxDd = dd

            val signedSize = if (t.side == Side.LONG) t.qty else -t.qty
            rawLegs.add(
                RawTradeLeg(
                    id = t.id,
                    entryMs = t.entryMs,
                    entryPrice = t.entryPrice,
                    size = signedSize,
                    exitMs = exitMs,
                    exitPrice = exitPrice,
                    exitId = comment,
                    exitComment = comment,
                    brokerPnl = gross,
                    mfe = mfe,
                    mae = mae,
                    highWhileOpen = t.highWhileOpen,
                    lowWhileOpen = t.lowWhileOpen,
                    slPrice = t.slPrice,
                    tpPrice = t.tpPrice
                )
            )
            return gross
        }

        // Day-scoped state
        var prevDayKey = Long.MIN_VALUE
        var dayDone = false
        var cutoffReached = false

        // 2 PM state
        var upperEntry2pm = 0.0
        var upperStop2pm = 0.0
        var lowerEntry2pm = 0.0
        var lowerStop2pm = 0.0
        var setupReady2pm = false
        var trades2pmToday = 0
        var firstSide2pm = 0
        var secondAllowed2pm = false

        // SBM 5 PM & 7 PM state
        var sbm5TempHigh = Double.NaN
        var sbm5TempLow = Double.NaN
        var sbm5UpperEntry = 0.0
        var sbm5UpperStop = 0.0
        var sbm5LowerEntry = 0.0
        var sbm5LowerStop = 0.0
        var sbm5SetupReady = false
        var trades5pmToday = 0
        var dir5pm = 0
        var stop5pm = 0.0

        var sbm7TempHigh = Double.NaN
        var sbm7TempLow = Double.NaN
        var sbm7UpperEntry = 0.0
        var sbm7UpperStop = 0.0
        var sbm7LowerEntry = 0.0
        var sbm7LowerStop = 0.0
        var sbm7SetupReady = false
        var trades7pmToday = 0
        var dir7pm1 = 0
        var sbm7pmAllowed = false
        var sbm7pmSecondAllowed = false

        val isSbm = p.strategyMode == MODE_SBM
        val progressStep = max(1, n / 25)

        for (i in 0 until n) {
            if (i % progressStep == 0) onProgress(i.toFloat() / n)

            val ts = openMs[i]
            val h = highC[i] / archive.priceScale.toDouble()
            val l = lowC[i] / archive.priceScale.toDouble()
            val c = closeC[i] / archive.priceScale.toDouble()

            val istMs = ts + IST_OFFSET_MS
            val dayKey = Math.floorDiv(istMs, DAY_MS)
            val minOfDay = Math.floorMod(istMs, DAY_MS).toInt() / 60_000
            val curHour = minOfDay / 60
            val curMin = minOfDay % 60
            val isCutoffBar = curHour * 60 + curMin >= p.cutoffHour * 60 + p.cutoffMinute

            var closedTradeThisBar = false

            // 1. Check exits on currently open trades
            if (openTrades.isNotEmpty()) {
                val iter = openTrades.iterator()
                while (iter.hasNext()) {
                    val t = iter.next()
                    if (h > t.highWhileOpen) t.highWhileOpen = h
                    if (l < t.lowWhileOpen) t.lowWhileOpen = l

                    val hitSl = if (t.side == Side.LONG) l <= t.slPrice else h >= t.slPrice
                    val hitTp = if (t.side == Side.LONG) h >= t.tpPrice else l <= t.tpPrice

                    if (hitSl || hitTp) {
                        val exitPx = if (hitSl) t.slPrice else t.tpPrice
                        val comment = if (hitSl) "SL" else "TP"
                        val pnl = recordClosed(t, ts, exitPx, comment)
                        iter.remove()
                        closedTradeThisBar = true

                        if (!isSbm) {
                            if ((t.entryId == "Long 1" || t.entryId == "Short 1") && !cutoffReached) {
                                if (pnl < 0.0 && p.maxTrades2pm > 1) {
                                    secondAllowed2pm = true
                                } else {
                                    dayDone = true
                                }
                            } else if (t.entryId == "Long 2" || t.entryId == "Short 2") {
                                dayDone = true
                            }
                        } else {
                            when (t.entryId) {
                                "SBM 5PM" -> {
                                    if (pnl > 0.0) dayDone = true else sbm7pmAllowed = true
                                }
                                "SBM 7PM 1" -> {
                                    if (pnl > 0.0) dayDone = true else sbm7pmSecondAllowed = true
                                }
                                "SBM 7PM 2" -> {
                                    dayDone = true
                                }
                            }
                        }
                    }
                }
            }

            // 2. New IST day boundary reset
            if (dayKey != prevDayKey) {
                if (openTrades.isNotEmpty()) {
                    for (t in openTrades) {
                        recordClosed(t, ts, c, "IST day boundary safety")
                    }
                    openTrades.clear()
                    closedTradeThisBar = true
                }
                prevDayKey = dayKey
                dayDone = false
                cutoffReached = false

                setupReady2pm = false
                trades2pmToday = 0
                firstSide2pm = 0
                secondAllowed2pm = false

                sbm5TempHigh = Double.NaN
                sbm5TempLow = Double.NaN
                sbm5SetupReady = false
                trades5pmToday = 0
                dir5pm = 0
                stop5pm = 0.0

                sbm7TempHigh = Double.NaN
                sbm7TempLow = Double.NaN
                sbm7SetupReady = false
                trades7pmToday = 0
                dir7pm1 = 0
                sbm7pmAllowed = false
                sbm7pmSecondAllowed = false
            }

            // 3. Cutoff execution
            if (isCutoffBar) {
                if (openTrades.isNotEmpty()) {
                    for (t in openTrades) {
                        recordClosed(t, ts, c, "IST daily cutoff")
                    }
                    openTrades.clear()
                }
                dayDone = true
                cutoffReached = true
                continue
            }

            // 4. Strategy execution
            if (!isSbm) {
                val is2pmRefBar = curHour == p.ref2pmHour && curMin == p.ref2pmMinute
                if (is2pmRefBar) {
                    val r2pm = h - l
                    upperEntry2pm = l + r2pm * p.upperEntryRatio
                    upperStop2pm = l + r2pm * p.upperStopRatio
                    lowerEntry2pm = l + r2pm * p.lowerEntryRatio
                    lowerStop2pm = l + r2pm * p.lowerStopRatio
                    setupReady2pm = r2pm > 0.0 && upperStop2pm > upperEntry2pm && lowerEntry2pm > lowerStop2pm

                    if (setupReady2pm) {
                        val dayEndMs = ts + (23 * 60 + 59 - minOfDay) * 60_000L
                        val boxRight = ts + 6 * 3_600_000L
                        boxes.add(SessionBox(ts, ts + 60_000L, h, l, BoxKind.TOKYO, "2PM Ref"))
                        boxes.add(SessionBox(ts, boxRight, upperStop2pm, upperEntry2pm, BoxKind.ZONE_SELL, "2PM Short"))
                        boxes.add(SessionBox(ts, boxRight, lowerEntry2pm, lowerStop2pm, BoxKind.ZONE_BUY, "2PM Long"))
                        plans.add(ZonePlan("IST2PM-C-$ts", ts, "C", ts + 60_000L, dayEndMs, upperEntry2pm, upperStop2pm, upperStop2pm, upperEntry2pm - (upperStop2pm - upperEntry2pm) * p.rewardRisk))
                        plans.add(ZonePlan("IST2PM-B-$ts", ts, "B", ts + 60_000L, dayEndMs, lowerEntry2pm, lowerStop2pm, lowerStop2pm, lowerEntry2pm + (lowerEntry2pm - lowerStop2pm) * p.rewardRisk))
                    }
                    continue
                }

                if (!setupReady2pm || dayDone || cutoffReached || closedTradeThisBar || openTrades.isNotEmpty()) continue

                val upperTouched = h >= upperEntry2pm && l <= upperEntry2pm
                val lowerTouched = l <= lowerEntry2pm && h >= lowerEntry2pm
                val bothTouched = upperTouched && lowerTouched

                val canEnterFirst = trades2pmToday == 0
                val canEnterSecond = trades2pmToday == 1 && secondAllowed2pm

                if ((canEnterFirst || canEnterSecond) && bothTouched) {
                    dayDone = true
                    continue
                }

                if (canEnterFirst) {
                    if (upperTouched) {
                        val riskDist = upperStop2pm - c
                        if (riskDist > 0.0) {
                            seq++
                            firstSide2pm = -1
                            trades2pmToday = 1
                            openTrades.add(
                                OpenTrade(
                                    id = "IST2PM-C-$seq",
                                    entryId = "Short 1",
                                    side = Side.SHORT,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = upperStop2pm,
                                    tpPrice = c - riskDist * p.rewardRisk,
                                    qty = riskQuantity(c, upperStop2pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    } else if (lowerTouched) {
                        val riskDist = c - lowerStop2pm
                        if (riskDist > 0.0) {
                            seq++
                            firstSide2pm = 1
                            trades2pmToday = 1
                            openTrades.add(
                                OpenTrade(
                                    id = "IST2PM-B-$seq",
                                    entryId = "Long 1",
                                    side = Side.LONG,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = lowerStop2pm,
                                    tpPrice = c + riskDist * p.rewardRisk,
                                    qty = riskQuantity(c, lowerStop2pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    }
                } else if (canEnterSecond) {
                    if (firstSide2pm == -1 && lowerTouched) {
                        val riskDist = c - lowerStop2pm
                        if (riskDist > 0.0) {
                            seq++
                            trades2pmToday = 2
                            secondAllowed2pm = false
                            openTrades.add(
                                OpenTrade(
                                    id = "IST2PM-B2-$seq",
                                    entryId = "Long 2",
                                    side = Side.LONG,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = lowerStop2pm,
                                    tpPrice = c + riskDist * p.rewardRisk,
                                    qty = riskQuantity(c, lowerStop2pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    } else if (firstSide2pm == 1 && upperTouched) {
                        val riskDist = upperStop2pm - c
                        if (riskDist > 0.0) {
                            seq++
                            trades2pmToday = 2
                            secondAllowed2pm = false
                            openTrades.add(
                                OpenTrade(
                                    id = "IST2PM-C2-$seq",
                                    entryId = "Short 2",
                                    side = Side.SHORT,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = upperStop2pm,
                                    tpPrice = c - riskDist * p.rewardRisk,
                                    qty = riskQuantity(c, upperStop2pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    }
                }
            } else {
                // SBM Mode (5 PM & 7 PM)
                val isSbm5Bar = curHour == p.sbm5CandleHour && curMin in p.sbm5StartMin..p.sbm5EndMin
                if (isSbm5Bar) {
                    sbm5TempHigh = if (sbm5TempHigh.isNaN()) h else max(sbm5TempHigh, h)
                    sbm5TempLow = if (sbm5TempLow.isNaN()) l else min(sbm5TempLow, l)
                    if (curMin == p.sbm5EndMin) {
                        val r5 = sbm5TempHigh - sbm5TempLow
                        sbm5UpperEntry = sbm5TempLow + r5 * p.upperEntryRatio
                        sbm5UpperStop = sbm5TempLow + r5 * p.upperStopRatio
                        sbm5LowerEntry = sbm5TempLow + r5 * p.lowerEntryRatio
                        sbm5LowerStop = sbm5TempLow + r5 * p.lowerStopRatio
                        sbm5SetupReady = r5 > 0.0 && sbm5UpperStop > sbm5UpperEntry && sbm5LowerEntry > sbm5LowerStop
                        if (sbm5SetupReady) {
                            val boxRight = ts + 3 * 3_600_000L
                            boxes.add(SessionBox(ts - 120_000L, ts + 60_000L, sbm5TempHigh, sbm5TempLow, BoxKind.TOKYO, "SBM 5PM Ref"))
                            boxes.add(SessionBox(ts, boxRight, sbm5UpperStop, sbm5UpperEntry, BoxKind.ZONE_SELL, "SBM 5PM Short"))
                            boxes.add(SessionBox(ts, boxRight, sbm5LowerEntry, sbm5LowerStop, BoxKind.ZONE_BUY, "SBM 5PM Long"))
                            plans.add(ZonePlan("SBM5-C-$ts", ts, "C", ts + 60_000L, boxRight, sbm5UpperEntry, sbm5UpperStop, sbm5UpperStop, sbm5UpperEntry - (sbm5UpperStop - sbm5UpperEntry) * p.rewardRisk))
                            plans.add(ZonePlan("SBM5-B-$ts", ts, "B", ts + 60_000L, boxRight, sbm5LowerEntry, sbm5LowerStop, sbm5LowerStop, sbm5LowerEntry + (sbm5LowerEntry - sbm5LowerStop) * p.rewardRisk))
                        }
                    }
                }

                val isSbm7Bar = curHour == p.sbm7CandleHour && curMin in p.sbm7StartMin..p.sbm7EndMin
                if (isSbm7Bar) {
                    sbm7TempHigh = if (sbm7TempHigh.isNaN()) h else max(sbm7TempHigh, h)
                    sbm7TempLow = if (sbm7TempLow.isNaN()) l else min(sbm7TempLow, l)
                    if (curMin == p.sbm7EndMin) {
                        val r7 = sbm7TempHigh - sbm7TempLow
                        sbm7UpperEntry = sbm7TempLow + r7 * p.upperEntryRatio
                        sbm7UpperStop = sbm7TempLow + r7 * p.upperStopRatio
                        sbm7LowerEntry = sbm7TempLow + r7 * p.lowerEntryRatio
                        sbm7LowerStop = sbm7TempLow + r7 * p.lowerStopRatio
                        sbm7SetupReady = r7 > 0.0 && sbm7UpperStop > sbm7UpperEntry && sbm7LowerEntry > sbm7LowerStop
                        if (sbm7SetupReady) {
                            val boxRight = ts + 4 * 3_600_000L
                            boxes.add(SessionBox(ts - 120_000L, ts + 60_000L, sbm7TempHigh, sbm7TempLow, BoxKind.LONDON, "SBM 7PM Ref"))
                            boxes.add(SessionBox(ts, boxRight, sbm7UpperStop, sbm7UpperEntry, BoxKind.ZONE_SELL, "SBM 7PM Short"))
                            boxes.add(SessionBox(ts, boxRight, sbm7LowerEntry, sbm7LowerStop, BoxKind.ZONE_BUY, "SBM 7PM Long"))
                            plans.add(ZonePlan("SBM7-C-$ts", ts, "C", ts + 60_000L, boxRight, sbm7UpperEntry, sbm7UpperStop, sbm7UpperStop, sbm7UpperEntry - (sbm7UpperStop - sbm7UpperEntry) * p.rewardRisk))
                            plans.add(ZonePlan("SBM7-B-$ts", ts, "B", ts + 60_000L, boxRight, sbm7LowerEntry, sbm7LowerStop, sbm7LowerStop, sbm7LowerEntry + (sbm7LowerEntry - sbm7LowerStop) * p.rewardRisk))
                        }
                    }
                }

                // 5 PM trading window
                val curTotalMin = curHour * 60 + curMin
                val in5pmWindow = sbm5SetupReady && !dayDone && !cutoffReached && !closedTradeThisBar &&
                    curTotalMin >= p.sbm5TradeHour * 60 && curTotalMin < p.sbm7CandleHour * 60 + p.sbm7StartMin
                if (in5pmWindow && trades5pmToday == 0 && openTrades.isEmpty()) {
                    val upperTouched5 = h >= sbm5UpperEntry && l <= sbm5UpperEntry
                    val lowerTouched5 = l <= sbm5LowerEntry && h >= sbm5LowerEntry
                    if (upperTouched5 && lowerTouched5) {
                        trades5pmToday = 1
                        sbm7pmAllowed = true
                    } else if (upperTouched5) {
                        val riskDist5 = sbm5UpperStop - c
                        if (riskDist5 > 0.0) {
                            seq++
                            stop5pm = sbm5UpperStop
                            dir5pm = -1
                            trades5pmToday = 1
                            openTrades.add(
                                OpenTrade(
                                    id = "SBM5-C-$seq",
                                    entryId = "SBM 5PM",
                                    side = Side.SHORT,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = stop5pm,
                                    tpPrice = c - riskDist5 * p.rewardRisk,
                                    qty = riskQuantity(c, stop5pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        }
                    } else if (lowerTouched5) {
                        val riskDist5 = c - sbm5LowerStop
                        if (riskDist5 > 0.0) {
                            seq++
                            stop5pm = sbm5LowerStop
                            dir5pm = 1
                            trades5pmToday = 1
                            openTrades.add(
                                OpenTrade(
                                    id = "SBM5-B-$seq",
                                    entryId = "SBM 5PM",
                                    side = Side.LONG,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = stop5pm,
                                    tpPrice = c + riskDist5 * p.rewardRisk,
                                    qty = riskQuantity(c, stop5pm),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        }
                    }
                }

                if (curHour >= p.sbm7TradeHour && trades5pmToday == 0) {
                    sbm7pmAllowed = true
                }

                val pos5pm = openTrades.firstOrNull { it.entryId == "SBM 5PM" }
                val in7pmWindow = sbm7SetupReady && !dayDone && !cutoffReached && !closedTradeThisBar && curHour >= p.sbm7TradeHour
                val canEnter7pm1 = in7pmWindow && trades7pmToday == 0 && (sbm7pmAllowed || pos5pm != null)
                val canEnter7pm2 = in7pmWindow && trades7pmToday == 1 && sbm7pmSecondAllowed && openTrades.isEmpty()

                if (canEnter7pm1) {
                    val upperTouched7 = h >= sbm7UpperEntry && l <= sbm7UpperEntry
                    val lowerTouched7 = l <= sbm7LowerEntry && h >= sbm7LowerEntry
                    if (upperTouched7 && lowerTouched7) {
                        trades7pmToday = 1
                        dayDone = true
                    } else if (upperTouched7) {
                        val riskDist7 = sbm7UpperStop - c
                        if (riskDist7 > 0.0) {
                            dir7pm1 = -1
                            if (pos5pm != null) {
                                val sameDirection = dir5pm == -1
                                val slWithin = sbm7UpperStop <= stop5pm
                                if (!sameDirection || !slWithin) {
                                    recordClosed(pos5pm, ts, c, "Close 5PM: 7PM takeover")
                                    openTrades.remove(pos5pm)
                                }
                                seq++
                                trades7pmToday = 1
                                openTrades.add(
                                    OpenTrade(
                                        id = "SBM7-C1-$seq",
                                        entryId = "SBM 7PM 1",
                                        side = Side.SHORT,
                                        entryMs = ts,
                                        entryPrice = c,
                                        slPrice = sbm7UpperStop,
                                        tpPrice = c - riskDist7 * p.rewardRisk,
                                        qty = riskQuantity(c, sbm7UpperStop),
                                        highWhileOpen = h,
                                        lowWhileOpen = l
                                    )
                                )
                            } else if (openTrades.isEmpty()) {
                                seq++
                                trades7pmToday = 1
                                openTrades.add(
                                    OpenTrade(
                                        id = "SBM7-C1-$seq",
                                        entryId = "SBM 7PM 1",
                                        side = Side.SHORT,
                                        entryMs = ts,
                                        entryPrice = c,
                                        slPrice = sbm7UpperStop,
                                        tpPrice = c - riskDist7 * p.rewardRisk,
                                        qty = riskQuantity(c, sbm7UpperStop),
                                        highWhileOpen = h,
                                        lowWhileOpen = l
                                    )
                                )
                            }
                        }
                    } else if (lowerTouched7) {
                        val riskDist7 = c - sbm7LowerStop
                        if (riskDist7 > 0.0) {
                            dir7pm1 = 1
                            if (pos5pm != null) {
                                val sameDirection = dir5pm == 1
                                val slWithin = sbm7LowerStop >= stop5pm
                                if (!sameDirection || !slWithin) {
                                    recordClosed(pos5pm, ts, c, "Close 5PM: 7PM takeover")
                                    openTrades.remove(pos5pm)
                                }
                                seq++
                                trades7pmToday = 1
                                openTrades.add(
                                    OpenTrade(
                                        id = "SBM7-B1-$seq",
                                        entryId = "SBM 7PM 1",
                                        side = Side.LONG,
                                        entryMs = ts,
                                        entryPrice = c,
                                        slPrice = sbm7LowerStop,
                                        tpPrice = c + riskDist7 * p.rewardRisk,
                                        qty = riskQuantity(c, sbm7LowerStop),
                                        highWhileOpen = h,
                                        lowWhileOpen = l
                                    )
                                )
                            } else if (openTrades.isEmpty()) {
                                seq++
                                trades7pmToday = 1
                                openTrades.add(
                                    OpenTrade(
                                        id = "SBM7-B1-$seq",
                                        entryId = "SBM 7PM 1",
                                        side = Side.LONG,
                                        entryMs = ts,
                                        entryPrice = c,
                                        slPrice = sbm7LowerStop,
                                        tpPrice = c + riskDist7 * p.rewardRisk,
                                        qty = riskQuantity(c, sbm7LowerStop),
                                        highWhileOpen = h,
                                        lowWhileOpen = l
                                    )
                                )
                            }
                        }
                    }
                } else if (canEnter7pm2) {
                    val upperTouched7 = h >= sbm7UpperEntry && l <= sbm7UpperEntry
                    val lowerTouched7 = l <= sbm7LowerEntry && h >= sbm7LowerEntry
                    if (dir7pm1 == -1 && lowerTouched7) {
                        val riskDist7 = c - sbm7LowerStop
                        if (riskDist7 > 0.0) {
                            seq++
                            trades7pmToday = 2
                            sbm7pmSecondAllowed = false
                            openTrades.add(
                                OpenTrade(
                                    id = "SBM7-B2-$seq",
                                    entryId = "SBM 7PM 2",
                                    side = Side.LONG,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = sbm7LowerStop,
                                    tpPrice = c + riskDist7 * p.rewardRisk,
                                    qty = riskQuantity(c, sbm7LowerStop),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    } else if (dir7pm1 == 1 && upperTouched7) {
                        val riskDist7 = sbm7UpperStop - c
                        if (riskDist7 > 0.0) {
                            seq++
                            trades7pmToday = 2
                            sbm7pmSecondAllowed = false
                            openTrades.add(
                                OpenTrade(
                                    id = "SBM7-C2-$seq",
                                    entryId = "SBM 7PM 2",
                                    side = Side.SHORT,
                                    entryMs = ts,
                                    entryPrice = c,
                                    slPrice = sbm7UpperStop,
                                    tpPrice = c - riskDist7 * p.rewardRisk,
                                    qty = riskQuantity(c, sbm7UpperStop),
                                    highWhileOpen = h,
                                    lowWhileOpen = l
                                )
                            )
                        } else {
                            dayDone = true
                        }
                    }
                }
            }
        }

        onProgress(1f)
        val fromUtc = Instant.ofEpochMilli(openMs[0]).atOffset(ZoneOffset.UTC).toString()
        val toUtc = Instant.ofEpochMilli(openMs[n - 1]).atOffset(ZoneOffset.UTC).toString()

        return StrategyRunPayload(
            label = "IST Gold Fib (${p.strategyMode})",
            scriptSha256 = "ist-gold-fib-sbm-v1-${p.strategyMode}",
            fromUtc = fromUtc,
            toUtc = toUtc,
            boxes = boxes,
            plans = plans,
            rawLegs = rawLegs,
            brokerEngineDrawdown = maxDd
        )
    }
}
