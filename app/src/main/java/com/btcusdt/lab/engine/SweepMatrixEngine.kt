package com.btcusdt.lab.engine

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SweepCandidateResult
import com.btcusdt.lab.model.SweepMatrixConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full Walk-Forward Matrix Engine for the EMA Sweep Trail strategy:
 * - Trend EMA filter (BOTH / BUY only / SELL only)
 * - Sweep previous candle High/Low & close inside previous candle range
 * - Pre-trade filters: IST session window, Weekdays-only, Daily Trade Cap, Min/Max Risk ATR
 * - Pending Stop entry at trigger candle Low/High with configurable expiry (0 = until replaced/EMA cross)
 * - Initial SL = sweep High/Low + buffer; optional Fixed RR TP (0 = pure opposite-sweep trailing)
 * - Trailing mode: ALWAYS (move to opposite-sweep High/Low) or TIGHTEN (ratchet only) + optional BE R
 */
object SweepMatrixEngine {

    private val IST_ZONE = ZoneId.of("Asia/Kolkata")

    private class BarSeries(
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

        fun atr(period: Int = 14): DoubleArray {
            val out = DoubleArray(size)
            if (size == 0) return out
            val p = period.coerceAtLeast(1)
            var sumTr = high[0] - low[0]
            out[0] = sumTr
            for (i in 1 until size) {
                val tr = max(
                    high[i] - low[i],
                    max(abs(high[i] - close[i - 1]), abs(low[i] - close[i - 1]))
                )
                if (i < p) {
                    sumTr += tr
                    out[i] = sumTr / (i + 1)
                } else {
                    out[i] = (out[i - 1] * (p - 1) + tr) / p
                }
            }
            return out
        }
    }

    private fun buildSeries(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        stepMinutes: Int
    ): BarSeries {
        if (stepMinutes < 60 && minuteArchive != null && minuteArchive.size > 0) {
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

        val factor = (stepMinutes / 60).coerceAtLeast(1)
        if (factor == 1) {
            return BarSeries(
                LongArray(hourly.size) { hourly[it].openTimeMs },
                DoubleArray(hourly.size) { hourly[it].open },
                DoubleArray(hourly.size) { hourly[it].high },
                DoubleArray(hourly.size) { hourly[it].low },
                DoubleArray(hourly.size) { hourly[it].close }
            )
        }
        val stepMs = factor * 3_600_000L
        val oMs = ArrayList<Long>(hourly.size / factor + 8)
        val op = ArrayList<Double>(hourly.size / factor + 8)
        val hi = ArrayList<Double>(hourly.size / factor + 8)
        val lo = ArrayList<Double>(hourly.size / factor + 8)
        val cl = ArrayList<Double>(hourly.size / factor + 8)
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

    private fun parseWindowMinutes(win: String): Pair<Int, Int>? {
        val w = win.trim().uppercase()
        if (w == "ALL" || w.isBlank()) return null
        val parts = w.split('-')
        if (parts.size != 2 || parts[0].length != 4 || parts[1].length != 4) return null
        val sm = (parts[0].substring(0, 2).toIntOrNull() ?: return null) * 60 + (parts[0].substring(2, 4).toIntOrNull() ?: return null)
        val em = (parts[1].substring(0, 2).toIntOrNull() ?: return null) * 60 + (parts[1].substring(2, 4).toIntOrNull() ?: return null)
        return sm to em
    }

    private fun simulateOnSeries(
        bars: BarSeries,
        ema: DoubleArray,
        atr: DoubleArray,
        emaLen: Int,
        rr: Double,
        bufferPts: Double,
        directionMode: String,
        trailMode: String,
        beR: Double,
        sessionWindow: String,
        weekdaysOnly: Boolean,
        dailyCap: Int,
        pendExpiryBars: Int,
        minRiskAtr: Double,
        maxRiskAtr: Double,
        riskUsdt: Double,
        commissionPercent: Double,
        spreadPoints: Double
    ): List<RawTradeLeg> {
        if (bars.size < emaLen + 5) return emptyList()
        val commRate = (commissionPercent / 100.0).coerceAtLeast(0.0)
        val spreadPts = spreadPoints.coerceAtLeast(0.0)
        val allowBuy = !directionMode.equals("SELL", ignoreCase = true)
        val allowSell = !directionMode.equals("BUY", ignoreCase = true)
        val tightenOnly = trailMode.equals("TIGHTEN", ignoreCase = true)
        val winPair = parseWindowMinutes(sessionWindow)

        val legs = ArrayList<RawTradeLeg>(512)
        var posDir = 0
        var posEntry = 0.0
        var posEntryMs = 0L
        var posEntryIdx = -1
        var posInitRisk = 0.0
        var posSl = 0.0
        var posTp: Double? = null
        var posQty = 0.0
        var posHigh = 0.0
        var posLow = 0.0
        var beLocked = false
        var tradeSeq = 0

        var pendDir = 0
        var pendEntry = 0.0
        var pendSl = 0.0
        var pendArmIdx = -1

        var curDayKey = -1L
        var tradesToday = 0

        for (i in 1 until bars.size) {
            val h = bars.high[i]
            val l = bars.low[i]
            val c = bars.close[i]
            val ms = bars.openMs[i]

            val istDayKey = Math.floorDiv(ms + 19_800_000L, 86_400_000L)
            if (istDayKey != curDayKey) {
                curDayKey = istDayKey
                tradesToday = 0
            }

            val prevH = bars.high[i - 1]
            val prevL = bars.low[i - 1]
            val sweepHighInside = h > prevH && c <= prevH && c >= prevL
            val sweepLowInside = l < prevL && c >= prevL && c <= prevH

            // 1. Manage open position
            if (posDir != 0) {
                posHigh = max(posHigh, h)
                posLow = min(posLow, l)
                val hitSl = if (posDir == 1) l <= posSl else h >= posSl
                val tpVal = posTp
                val hitTp = tpVal != null && (if (posDir == 1) h >= tpVal else l <= tpVal)
                if (hitSl) {
                    val gross = if (posDir == 1) (posSl - posEntry) * posQty else (posEntry - posSl) * posQty
                    val fees = (posEntry + posSl) * posQty * commRate + spreadPts * posQty
                    tradeSeq++
                    legs.add(
                        RawTradeLeg(
                            id = "SW-$tradeSeq",
                            entryMs = posEntryMs,
                            entryPrice = posEntry,
                            size = if (posDir == 1) posQty else -posQty,
                            exitMs = ms,
                            exitPrice = posSl,
                            exitId = "X-$tradeSeq",
                            exitComment = if (beLocked && abs(posSl - posEntry) <= 0.05) "BE" else "TRAIL_SL",
                            brokerPnl = gross - fees,
                            mfe = if (posDir == 1) max(0.0, (posHigh - posEntry) * posQty) else max(0.0, (posEntry - posLow) * posQty),
                            mae = if (posDir == 1) max(0.0, (posEntry - posLow) * posQty) else max(0.0, (posHigh - posEntry) * posQty),
                            highWhileOpen = posHigh,
                            lowWhileOpen = posLow,
                            slPrice = posSl,
                            tpPrice = posTp
                        )
                    )
                    posDir = 0
                } else if (hitTp && tpVal != null) {
                    val gross = if (posDir == 1) (tpVal - posEntry) * posQty else (posEntry - tpVal) * posQty
                    val fees = (posEntry + tpVal) * posQty * commRate + spreadPts * posQty
                    tradeSeq++
                    legs.add(
                        RawTradeLeg(
                            id = "SW-$tradeSeq",
                            entryMs = posEntryMs,
                            entryPrice = posEntry,
                            size = if (posDir == 1) posQty else -posQty,
                            exitMs = ms,
                            exitPrice = tpVal,
                            exitId = "X-$tradeSeq",
                            exitComment = "TP",
                            brokerPnl = gross - fees,
                            mfe = if (posDir == 1) max(0.0, (posHigh - posEntry) * posQty) else max(0.0, (posEntry - posLow) * posQty),
                            mae = if (posDir == 1) max(0.0, (posEntry - posLow) * posQty) else max(0.0, (posHigh - posEntry) * posQty),
                            highWhileOpen = posHigh,
                            lowWhileOpen = posLow,
                            slPrice = posSl,
                            tpPrice = posTp
                        )
                    )
                    posDir = 0
                } else {
                    if (beR > 0.0 && !beLocked && i > posEntryIdx && posInitRisk > 0.0) {
                        val trig = if (posDir == 1) posEntry + posInitRisk * beR else posEntry - posInitRisk * beR
                        val hitBe = if (posDir == 1) h >= trig else l <= trig
                        if (hitBe) {
                            beLocked = true
                            posSl = if (posDir == 1) max(posSl, posEntry) else min(posSl, posEntry)
                        }
                    }
                    if (posDir == -1 && sweepLowInside) {
                        val candSl = h + bufferPts
                        posSl = if (tightenOnly) min(posSl, candSl) else candSl
                    } else if (posDir == 1 && sweepHighInside) {
                        val candSl = l - bufferPts
                        posSl = if (tightenOnly) max(posSl, candSl) else candSl
                    }
                }
            } else if (pendDir != 0) {
                if (pendExpiryBars > 0 && (i - pendArmIdx) > pendExpiryBars) {
                    pendDir = 0
                } else {
                    val triggered = if (pendDir == 1) h >= pendEntry else l <= pendEntry
                    if (triggered) {
                        val riskPts = abs(pendEntry - pendSl)
                        if (riskPts > 0.01 && (dailyCap <= 0 || tradesToday < dailyCap)) {
                            posDir = pendDir
                            posEntry = pendEntry
                            posEntryMs = ms
                            posEntryIdx = i
                            posInitRisk = riskPts
                            posSl = pendSl
                            posTp = if (rr > 0.0) (if (pendDir == 1) pendEntry + riskPts * rr else pendEntry - riskPts * rr) else null
                            posQty = riskUsdt / riskPts
                            posHigh = h
                            posLow = l
                            beLocked = false
                            tradesToday++
                        }
                        pendDir = 0
                    }
                }
            }

            if (pendDir == -1 && c >= ema[i]) pendDir = 0
            if (pendDir == 1 && c <= ema[i]) pendDir = 0

            // Pre-trade filters before arming new sweep order
            if (posDir == 0) {
                var preOk = dailyCap <= 0 || tradesToday < dailyCap
                if (preOk && (weekdaysOnly || winPair != null)) {
                    val zdt = Instant.ofEpochMilli(ms).atZone(IST_ZONE)
                    if (weekdaysOnly && (zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY)) {
                        preOk = false
                    }
                    if (preOk && winPair != null) {
                        val cm = zdt.hour * 60 + zdt.minute
                        val (sm, em) = winPair
                        preOk = if (sm < em) (cm in sm until em) else (cm >= sm || cm < em)
                    }
                }
                if (preOk) {
                    val curAtr = atr[i]
                    if (allowSell && c < ema[i] && sweepHighInside) {
                        val candSl = h + bufferPts
                        val rPts = abs(candSl - l)
                        val atrOk = curAtr <= 0.0 || ((minRiskAtr <= 0.0 || rPts >= minRiskAtr * curAtr) && (maxRiskAtr <= 0.0 || rPts <= maxRiskAtr * curAtr))
                        if (atrOk && rPts > 0.01) {
                            pendDir = -1
                            pendEntry = l
                            pendSl = candSl
                            pendArmIdx = i
                        }
                    } else if (allowBuy && c > ema[i] && sweepLowInside) {
                        val candSl = l - bufferPts
                        val rPts = abs(h - candSl)
                        val atrOk = curAtr <= 0.0 || ((minRiskAtr <= 0.0 || rPts >= minRiskAtr * curAtr) && (maxRiskAtr <= 0.0 || rPts <= maxRiskAtr * curAtr))
                        if (atrOk && rPts > 0.01) {
                            pendDir = 1
                            pendEntry = h
                            pendSl = candSl
                            pendArmIdx = i
                        }
                    }
                }
            }
        }
        return legs
    }

    fun simulateLegs(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        stepMinutes: Int,
        emaLen: Int,
        rr: Double,
        bufferPts: Double,
        directionMode: String = "BOTH",
        trailMode: String = "ALWAYS",
        beR: Double = 0.0,
        sessionWindow: String = "ALL",
        weekdaysOnly: Boolean = false,
        dailyCap: Int = 0,
        pendExpiryBars: Int = 0,
        minRiskAtr: Double = 0.0,
        maxRiskAtr: Double = 0.0,
        riskUsdt: Double,
        commissionPercent: Double,
        spreadPoints: Double
    ): List<RawTradeLeg> {
        val bars = buildSeries(hourly, minuteArchive, stepMinutes)
        if (bars.size < emaLen + 5) return emptyList()
        return simulateOnSeries(
            bars = bars,
            ema = bars.ema(emaLen),
            atr = bars.atr(14),
            emaLen = emaLen,
            rr = rr,
            bufferPts = bufferPts,
            directionMode = directionMode,
            trailMode = trailMode,
            beR = beR,
            sessionWindow = sessionWindow,
            weekdaysOnly = weekdaysOnly,
            dailyCap = dailyCap,
            pendExpiryBars = pendExpiryBars,
            minRiskAtr = minRiskAtr,
            maxRiskAtr = maxRiskAtr,
            riskUsdt = riskUsdt,
            commissionPercent = commissionPercent,
            spreadPoints = spreadPoints
        )
    }

    suspend fun runSweepMatrix(
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        cfg: SweepMatrixConfig,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): List<SweepCandidateResult> {
        if (hourly.isEmpty()) return emptyList()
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

        val tfs = parseInts(cfg.timeframesRange, listOf(5, 15, 30))
        val emas = parseInts(cfg.emaRange, listOf(100, 200))
        val rrs = parseDoubles(cfg.rrRange, listOf(0.0, 2.0, 3.0, 5.0))
        val bufs = parseDoubles(cfg.bufferRange, listOf(0.0, 20.0))
        val dirs = parseTokens(cfg.directionsRange, listOf("BOTH"))
        val trails = parseTokens(cfg.trailModesRange, listOf("ALWAYS"))
        val bes = parseDoubles(cfg.beRange, listOf(0.0))
        val sessions = parseTokens(cfg.sessionWindowsRange, listOf("ALL"))
        val wds = parseBools(cfg.weekdaysOnlyRange, listOf(false))
        val caps = parseInts(cfg.dailyCapRange, listOf(0))
        val exps = parseInts(cfg.pendExpiryBarsRange, listOf(0))
        val minAtrs = parseDoubles(cfg.minRiskAtrRange, listOf(0.0))
        val maxAtrs = parseDoubles(cfg.maxRiskAtrRange, listOf(0.0))

        data class Combo(
            val tf: Int, val ema: Int, val rr: Double, val buf: Double,
            val dir: String, val trail: String, val be: Double, val sess: String,
            val wd: Boolean, val cap: Int, val exp: Int, val minAtr: Double, val maxAtr: Double
        )

        val allCombos = ArrayList<Combo>()
        val maxPool = 40_000
        outer@ for (tf in tfs) for (e in emas) for (r in rrs) for (b in bufs)
            for (d in dirs) for (tr in trails) for (be in bes) for (se in sessions)
                for (wd in wds) for (cp in caps) for (ex in exps) for (mn in minAtrs) for (mx in maxAtrs) {
                    allCombos.add(Combo(tf, e, r, b, d, tr, be, se, wd, cp, ex, mn, mx))
                    if (allCombos.size >= maxPool) break@outer
                }

        val budget = cfg.budget.coerceIn(1, 1000)
        val sampled = if (allCombos.size <= budget) allCombos else {
            val step = allCombos.size.toDouble() / budget.toDouble()
            (0 until budget).map { idx -> allCombos[(idx * step).toInt().coerceIn(0, allCombos.lastIndex)] }
        }

        val seriesCache = HashMap<Int, BarSeries>()
        val atrCache = HashMap<Int, DoubleArray>()
        val emaCache = HashMap<Pair<Int, Int>, DoubleArray>()

        val minMs = hourly.first().openTimeMs
        val maxMs = hourly.last().openTimeMs
        val spanMs = (maxMs - minMs).coerceAtLeast(1L)
        val trainEndMs = minMs + (spanMs * 0.60).toLong()
        val valEndMs = minMs + (spanMs * 0.80).toLong()

        fun snapFor(legs: List<RawTradeLeg>): PeriodMetricSnapshot {
            val (positions, openCnt) = TradeAccounting.groupPositions(legs)
            val s = TradeAccounting.computeStats(positions, openPositions = openCnt)
            return PeriodMetricSnapshot(
                trades = s.closedPositions,
                pnl = s.reportedNet,
                wins = s.wins,
                losses = s.losses,
                flat = s.excluded,
                maxWins = s.maxWinStreak,
                maxLosses = s.maxLossStreak,
                dd = s.closedDrawdown,
                pf = s.profitFactor,
                winRate = s.winRate
            )
        }

        val out = ArrayList<SweepCandidateResult>(sampled.size)
        for ((idx, c) in sampled.withIndex()) {
            currentCoroutineContext().ensureActive()
            onProgress((idx + 1).toFloat() / sampled.size.toFloat(), "Testing ${idx + 1}/${sampled.size} (${c.tf}m EMA${c.ema})...")
            val bars = seriesCache.getOrPut(c.tf) { buildSeries(hourly, minuteArchive, c.tf) }
            val atr = atrCache.getOrPut(c.tf) { bars.atr(14) }
            val ema = emaCache.getOrPut(c.tf to c.ema) { bars.ema(c.ema) }
            val legs = simulateOnSeries(
                bars = bars,
                ema = ema,
                atr = atr,
                emaLen = c.ema,
                rr = c.rr,
                bufferPts = c.buf,
                directionMode = c.dir,
                trailMode = c.trail,
                beR = c.be,
                sessionWindow = c.sess,
                weekdaysOnly = c.wd,
                dailyCap = c.cap,
                pendExpiryBars = c.exp,
                minRiskAtr = c.minAtr,
                maxRiskAtr = c.maxAtr,
                riskUsdt = cfg.riskUsdt,
                commissionPercent = cfg.commissionPercent,
                spreadPoints = cfg.spreadPoints
            )
            val allSnap = snapFor(legs)
            val trainSnap = snapFor(legs.filter { it.entryMs < trainEndMs })
            val valSnap = snapFor(legs.filter { it.entryMs in trainEndMs until valEndMs })
            val holdSnap = snapFor(legs.filter { it.entryMs >= valEndMs })
            val rrLbl = if (c.rr <= 0.0) "Trail" else "${c.rr}R"
            val wdLbl = if (c.wd) " • WD" else ""
            val sessLbl = if (c.sess == "ALL") "" else " • ${c.sess}"
            out.add(
                SweepCandidateResult(
                    rank = idx + 1,
                    name = "${c.tf}m E${c.ema} ${c.dir} • $rrLbl ${c.trail.take(3)} • BE${c.be}$sessLbl$wdLbl",
                    timeframeMinutes = c.tf,
                    emaLen = c.ema,
                    rr = c.rr,
                    bufferPts = c.buf,
                    directionMode = c.dir,
                    trailMode = c.trail,
                    beR = c.be,
                    sessionWindow = c.sess,
                    weekdaysOnly = c.wd,
                    dailyCap = c.cap,
                    pendExpiryBars = c.exp,
                    minRiskAtr = c.minAtr,
                    maxRiskAtr = c.maxAtr,
                    all = allSnap,
                    train = trainSnap,
                    validation = valSnap,
                    holdout = holdSnap
                )
            )
        }

        return out
            .sortedWith(compareByDescending<SweepCandidateResult> { it.validation.pf }.thenByDescending { it.all.pnl })
            .mapIndexed { i, r -> r.copy(rank = i + 1) }
    }
}
