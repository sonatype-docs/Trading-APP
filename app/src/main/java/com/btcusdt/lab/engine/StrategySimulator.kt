package com.btcusdt.lab.engine

import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.BoxKind
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.CarryPolicy
import com.btcusdt.lab.model.FourZoneConfig
import com.btcusdt.lab.model.FourZoneMatrixConfig
import com.btcusdt.lab.model.HeatmapCell
import com.btcusdt.lab.model.HeatmapData
import com.btcusdt.lab.model.OptimizerCandidate
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SessionBox
import com.btcusdt.lab.model.StrategyRunPayload
import com.btcusdt.lab.model.ZoneParamConfig
import com.btcusdt.lab.model.ZonePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.atomic.AtomicInteger
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Real Kotlin Tokyo-London Four-Zone Strategy Simulator.
 *
 * Uses the real historical BTC/USDT OHLC bars with:
 * - Tokyo session 04:30-10:30 IST (23:00-05:00 UTC)
 * - Gap window 10:30-12:30 IST (05:00-07:00 UTC)
 * - London session 12:30-21:30 IST (07:00-16:00 UTC)
 * - Zones A-D formed at 12:30 IST (07:00 UTC), fixed $100 risk (no compounding)
 * - Same-bar policy: BE trigger ignores the entry bar to avoid pre-fill high/low contamination,
 *   and moves stop to actual fill prospectively on subsequent bars.
 * - Independent OCA per active position + partial exit support (lot-rounded remainder).
 * - Cancellable via coroutine ensureActive() with progress callbacks.
 */
object StrategySimulator {

    private const val IST_OFFSET_MS = 19_800_000L
    private const val COMMISSION_RATE = 0.0001 // 0.01% per side

    suspend fun runFourZone(
        candles: List<Candle>,
        config: FourZoneConfig,
        commissionPercent: Double = 0.01,
        spreadPoints: Double = 0.0,
        onProgress: (Float) -> Unit = {}
    ): StrategyRunPayload {
        val startMs = parseDateStartMs(config.startDateIso)
        val endMs = parseDateEndMs(config.endDateIso)
        val filtered = candles.filter { it.openTimeMs in startMs..endMs }
        if (filtered.isEmpty()) {
            return StrategyRunPayload(config.name, "custom-kotlin-sim", config.startDateIso, config.endDateIso, emptyList(), emptyList(), emptyList(), null)
        }

        val boxes = ArrayList<SessionBox>(filtered.size / 6)
        val plans = ArrayList<ZonePlan>(filtered.size / 6)
        val rawLegs = ArrayList<RawTradeLeg>(3200)

        var feeRate = (commissionPercent / 100.0).coerceAtLeast(0.0)
        val spreadPts = spreadPoints.coerceAtLeast(0.0)
        fun makeLeg(
            id: String,
            isBuy: Boolean,
            entryPrice: Double,
            entryMs: Long,
            qty: Double,
            exitMs: Long,
            exitPrice: Double,
            comment: String,
            highWhileOpen: Double,
            lowWhileOpen: Double,
            slPrice: Double? = null,
            tpPrice: Double? = null
        ): RawTradeLeg = buildClosedLeg(id, isBuy, entryPrice, entryMs, qty, exitMs, exitPrice, comment, highWhileOpen, lowWhileOpen, feeRate, spreadPts, slPrice, tpPrice)
        var tokyoHigh = Double.NEGATIVE_INFINITY
        var tokyoLow = Double.POSITIVE_INFINITY
        var tokyoStart = 0L

        var gapHigh = Double.NEGATIVE_INFINITY
        var gapLow = Double.POSITIVE_INFINITY
        var gapStart = 0L
        var gapClose = 0.0

        var londonHigh = Double.NEGATIVE_INFINITY
        var londonLow = Double.POSITIVE_INFINITY
        var londonStart = 0L
        var inLondon = false

        data class PendingOrder(
            val id: String,
            val sessionMs: Long,
            val zoneCfg: ZoneParamConfig,
            val startMs: Long,
            val expiryMs: Long,
            val entry: Double,
            val stop: Double,
            val target: Double,
            val partialTarget: Double?,
            val riskPoints: Double,
            var filled: Boolean = false
        )

        data class OpenPosition(
            val order: PendingOrder,
            val entryMs: Long,
            val entryBarIndex: Int,
            val originalQty: Double,
            var remainingQty: Double,
            var currentStop: Double,
            var beArmed: Boolean = false,
            var partialTaken: Boolean = false,
            var highWhileOpen: Double,
            var lowWhileOpen: Double
        )

        val pendingOrders = mutableListOf<PendingOrder>()
        var openPos: OpenPosition? = null
        var currentSessionDay = -1L

        val total = filtered.size
        val stepNotify = max(1, total / 40)

        for (idx in filtered.indices) {
            if (idx % stepNotify == 0) {
                currentCoroutineContext().ensureActive()
                onProgress(idx.toFloat() / total.toFloat())
            }
            val bar = filtered[idx]
            val istMs = bar.openTimeMs + IST_OFFSET_MS
            val istZdt = Instant.ofEpochMilli(istMs).atZone(ZoneOffset.UTC)
            val hourIst = istZdt.hour
            val minuteIst = istZdt.minute
            val totalMinIst = hourIst * 60 + minuteIst
            val dow = istZdt.dayOfWeek
            val isWeekday = dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY
            val dayKey = istZdt.toLocalDate().toEpochDay()

            // 1. Update Tokyo (04:30-10:30 IST -> 04:00..09:59 on 1H bars)
            if (totalMinIst in 240 until 600) {
                if (tokyoStart == 0L || dayKey != currentSessionDay) {
                    if (tokyoStart > 0L && tokyoHigh > tokyoLow) {
                        boxes.add(SessionBox(tokyoStart, tokyoStart + 6 * 3_600_000L, tokyoHigh, tokyoLow, BoxKind.TOKYO, "Tokyo"))
                    }
                    currentSessionDay = dayKey
                    tokyoStart = bar.openTimeMs
                    tokyoHigh = bar.high
                    tokyoLow = bar.low
                    gapStart = 0L
                    gapHigh = Double.NEGATIVE_INFINITY
                    gapLow = Double.POSITIVE_INFINITY
                } else {
                    if (bar.high > tokyoHigh) tokyoHigh = bar.high
                    if (bar.low < tokyoLow) tokyoLow = bar.low
                }
            }

            // 2. Update Gap (10:30-12:30 IST -> 10:00..11:59)
            if (totalMinIst in 600 until 720) {
                if (gapStart == 0L) {
                    gapStart = bar.openTimeMs
                    gapHigh = bar.high
                    gapLow = bar.low
                } else {
                    if (bar.high > gapHigh) gapHigh = bar.high
                    if (bar.low < gapLow) gapLow = bar.low
                }
                gapClose = bar.close
            }

            // 3. Manage 04:30 IST expiry / carry close
            if (totalMinIst in 240 until 300) {
                pendingOrders.clear()
                val pos = openPos
                if (pos != null) {
                    val shouldClose = when (config.carryPolicy) {
                        CarryPolicy.END_WINDOW_0430 -> true
                        CarryPolicy.CONDITIONAL_PROFIT -> {
                            val rNow = if (pos.order.zoneCfg.isBuy) {
                                (bar.open - pos.order.entry) / pos.order.riskPoints
                            } else {
                                (pos.order.entry - bar.open) / pos.order.riskPoints
                            }
                            rNow < 0.5
                        }
                        CarryPolicy.NEW_ZONE_1230 -> false
                    }
                    if (shouldClose) {
                        rawLegs.add(
                            makeLeg(pos.order.id, pos.order.zoneCfg.isBuy, pos.order.entry, pos.entryMs, pos.remainingQty, bar.openTimeMs, bar.open, "04:30 CLOSE", pos.highWhileOpen, pos.lowWhileOpen, pos.order.stop, pos.order.target)
                        )
                        openPos = null
                    }
                }
            }

            // 4. Formation at 12:30 IST (12:00 hourly bar)
            if (totalMinIst in 720 until 780) {
                if (inLondon && londonStart > 0L && londonHigh > londonLow) {
                    boxes.add(SessionBox(londonStart, londonStart + 9 * 3_600_000L, londonHigh, londonLow, BoxKind.LONDON, "London"))
                }
                inLondon = true
                londonStart = bar.openTimeMs
                londonHigh = bar.high
                londonLow = bar.low

                // Close carried open position at 12:30 IST new-zone formation
                val carried = openPos
                if (carried != null) {
                    rawLegs.add(
                        makeLeg(carried.order.id, carried.order.zoneCfg.isBuy, carried.order.entry, carried.entryMs, carried.remainingQty, bar.openTimeMs, bar.open, "NEW ZONE", carried.highWhileOpen, carried.lowWhileOpen, carried.order.stop, carried.order.target)
                    )
                    openPos = null
                }
                pendingOrders.clear()

                if (gapStart > 0L && gapHigh > gapLow) {
                    boxes.add(SessionBox(gapStart, bar.openTimeMs, gapHigh, gapLow, BoxKind.GAP, "Gap"))
                    val gapRange = gapHigh - gapLow
                    val gapPct = if (gapClose > 0.0) (gapRange / gapClose) * 100.0 else 0.0
                    val tokyoRange = if (tokyoHigh > tokyoLow) (tokyoHigh - tokyoLow) else 0.0
                    val tokyoPct = if (gapClose > 0.0) (tokyoRange / gapClose) * 100.0 else 0.0
                    val gapTokyoRatio = if (tokyoRange > 0.0) gapRange / tokyoRange else 0.0
                    val confluenceOk =
                        (config.minTokyoRangePct <= 0.0 || tokyoPct >= config.minTokyoRangePct) &&
                        (config.maxGapTokyoRatio <= 0.0 || gapTokyoRatio <= config.maxGapTokyoRatio) &&
                        (config.maxGapRangePct <= 0.0 || gapPct <= config.maxGapRangePct)

                    if (isWeekday && gapRange > 1.0 && confluenceOk) {
                        val sessionExpiryMs = bar.openTimeMs + 16L * 3_600_000L // 04:30 IST next day
                        for (z in config.zones) {
                            if (!z.enabled) continue
                            if (z.maxGapPct > 0.0 && gapPct > z.maxGapPct) continue

                            val baseLow = if (config.useTokyoFib && tokyoHigh > tokyoLow) tokyoLow else gapLow
                            val baseRange = if (config.useTokyoFib && tokyoHigh > tokyoLow) tokyoRange else gapRange
                            val rawEntry = baseLow + z.entryRatio * baseRange
                            val rawStop = baseLow + z.stopRatio * baseRange
                            val rawTarget = baseLow + z.targetRatio * baseRange

                            val buf = config.bufferPoints
                            val entry = if (z.isBuy) rawEntry + buf else rawEntry - buf
                            val stop = if (z.isBuy) rawStop - buf else rawStop + buf
                            val target = rawTarget // targets unbuffered per repo spec
                            val riskPts = abs(entry - stop)
                            if (riskPts < 1.0) continue

                            val partialTarget = if (z.partialPercent in 1..99 && z.partialR > 0.0) {
                                if (z.isBuy) entry + z.partialR * riskPts else entry - z.partialR * riskPts
                            } else null

                            val zoneExpMs = min(sessionExpiryMs, bar.openTimeMs + z.expiryMinutes * 60_000L)
                            val ordId = "TL-${bar.openTimeMs}-${z.zone}"

                            val order = PendingOrder(
                                id = ordId,
                                sessionMs = bar.openTimeMs,
                                zoneCfg = z,
                                startMs = bar.openTimeMs,
                                expiryMs = zoneExpMs,
                                entry = entry,
                                stop = stop,
                                target = target,
                                partialTarget = partialTarget,
                                riskPoints = riskPts
                            )
                            pendingOrders.add(order)
                            plans.add(
                                ZonePlan(
                                    id = ordId,
                                    sessionMs = bar.openTimeMs,
                                    zone = z.zone,
                                    startMs = bar.openTimeMs,
                                    endMs = zoneExpMs,
                                    entryPrice = entry,
                                    stopPrice = stop,
                                    initialStopPrice = stop,
                                    targetPrice = target,
                                    partialTargetPrice = partialTarget
                                )
                            )
                            val top = max(entry, stop)
                            val bot = min(entry, stop)
                            boxes.add(
                                SessionBox(
                                    leftMs = bar.openTimeMs,
                                    rightMs = zoneExpMs,
                                    top = top,
                                    bottom = bot,
                                    kind = if (z.isBuy) BoxKind.ZONE_BUY else BoxKind.ZONE_SELL,
                                    label = "Zone ${z.zone}"
                                )
                            )
                        }
                    }
                }
            } else if (inLondon && totalMinIst in 780 until 1260) {
                if (bar.high > londonHigh) londonHigh = bar.high
                if (bar.low < londonLow) londonLow = bar.low
            }

            // 5. Manage active open position on current bar
            val active = openPos
            if (active != null) {
                active.highWhileOpen = max(active.highWhileOpen, bar.high)
                active.lowWhileOpen = min(active.lowWhileOpen, bar.low)
                val isBuy = active.order.zoneCfg.isBuy

                // Stop hit check first (conservative OHLC ordering)
                val hitStop = if (isBuy) bar.low <= active.currentStop else bar.high >= active.currentStop
                if (hitStop) {
                    val comment = if (active.beArmed) "BE" else "SL"
                    rawLegs.add(
                        makeLeg(active.order.id, isBuy, active.order.entry, active.entryMs, active.remainingQty, bar.openTimeMs, active.currentStop, comment, active.highWhileOpen, active.lowWhileOpen, active.order.stop, active.order.target)
                    )
                    openPos = null
                } else {
                    // Check partial TP
                    val pTarget = active.order.partialTarget
                    if (pTarget != null && !active.partialTaken) {
                        val hitPartial = if (isBuy) bar.high >= pTarget else bar.low <= pTarget
                        if (hitPartial) {
                            val frac = active.order.zoneCfg.partialPercent / 100.0
                            val pQty = roundLot(active.originalQty * frac)
                            val remQty = active.remainingQty - pQty
                            if (pQty > 0.0 && remQty > 0.0) {
                                rawLegs.add(
                                    makeLeg(active.order.id, isBuy, active.order.entry, active.entryMs, pQty, bar.openTimeMs, pTarget, "PARTIAL 1R", active.highWhileOpen, active.lowWhileOpen, active.order.stop, active.order.target)
                                )
                                active.remainingQty = remQty
                                active.partialTaken = true
                            }
                        }
                    }

                    // Check full target
                    val hitTp = if (isBuy) bar.high >= active.order.target else bar.low <= active.order.target
                    if (hitTp) {
                        rawLegs.add(
                            makeLeg(active.order.id, isBuy, active.order.entry, active.entryMs, active.remainingQty, bar.openTimeMs, active.order.target, "TP", active.highWhileOpen, active.lowWhileOpen, active.order.stop, active.order.target)
                        )
                        openPos = null
                    } else if (!active.beArmed && idx > active.entryBarIndex && active.order.zoneCfg.breakEvenR > 0.0) {
                        // Same-bar policy: ignore entry bar for BE arming; apply prospectively after completed trigger bar
                        val beTrigger = if (isBuy) {
                            active.order.entry + active.order.zoneCfg.breakEvenR * active.order.riskPoints
                        } else {
                            active.order.entry - active.order.zoneCfg.breakEvenR * active.order.riskPoints
                        }
                        val triggered = if (isBuy) bar.high >= beTrigger else bar.low <= beTrigger
                        if (triggered) {
                            active.beArmed = true
                            active.currentStop = active.order.entry
                        }
                    }
                }
            }

            // 6. Check pending orders for fill if flat (native OCA prevents overlapping positions)
            if (openPos == null && pendingOrders.isNotEmpty()) {
                pendingOrders.removeAll { bar.openTimeMs > it.expiryMs }
                val candidate = pendingOrders.firstOrNull { ord ->
                    !ord.filled && (bar.low <= ord.entry && bar.high >= ord.entry)
                }
                if (candidate != null) {
                    candidate.filled = true
                    val qty = roundLot(config.riskUsdt / candidate.riskPoints)
                    if (qty > 0.0) {
                        val pos = OpenPosition(
                            order = candidate,
                            entryMs = bar.openTimeMs,
                            entryBarIndex = idx,
                            originalQty = qty,
                            remainingQty = qty,
                            currentStop = candidate.stop,
                            highWhileOpen = bar.high,
                            lowWhileOpen = bar.low
                        )
                        // Check if stopped out on entry bar itself (strictly conservative)
                        val stoppedSameBar = if (candidate.zoneCfg.isBuy) {
                            bar.low <= candidate.stop && bar.close < candidate.entry
                        } else {
                            bar.high >= candidate.stop && bar.close > candidate.entry
                        }
                        if (stoppedSameBar) {
                            rawLegs.add(
                                makeLeg(candidate.id, candidate.zoneCfg.isBuy, candidate.entry, bar.openTimeMs, qty, bar.openTimeMs, candidate.stop, "SL", bar.high, bar.low, candidate.stop, candidate.target)
                            )
                        } else {
                            openPos = pos
                        }
                    }
                }
            }
        }

        // Record any remaining open position
        val tail = openPos
        if (tail != null) {
            val signed = if (tail.order.zoneCfg.isBuy) tail.remainingQty else -tail.remainingQty
            rawLegs.add(
                RawTradeLeg(
                    id = tail.order.id,
                    entryMs = tail.entryMs,
                    entryPrice = tail.order.entry,
                    size = signed,
                    exitMs = null,
                    exitPrice = null,
                    exitId = null,
                    exitComment = null,
                    brokerPnl = null,
                    highWhileOpen = tail.highWhileOpen,
                    lowWhileOpen = tail.lowWhileOpen,
                    slPrice = tail.currentStop,
                    tpPrice = tail.order.target
                )
            )
        }

        onProgress(1f)
        return StrategyRunPayload(
            label = config.name,
            scriptSha256 = "local-kotlin-four-zone-sim",
            fromUtc = config.startDateIso,
            toUtc = config.endDateIso,
            boxes = boxes,
            plans = plans,
            rawLegs = rawLegs,
            brokerEngineDrawdown = null
        )
    }

    private fun buildClosedLeg(
        id: String,
        isBuy: Boolean,
        entryPrice: Double,
        entryMs: Long,
        qty: Double,
        exitMs: Long,
        exitPrice: Double,
        comment: String,
        highWhileOpen: Double,
        lowWhileOpen: Double,
        feeRate: Double = COMMISSION_RATE,
        spreadPts: Double = 0.0,
        slPrice: Double? = null,
        tpPrice: Double? = null
    ): RawTradeLeg {
        val gross = if (isBuy) (exitPrice - entryPrice) * qty else (entryPrice - exitPrice) * qty
        val fees = (entryPrice + exitPrice) * qty * feeRate + spreadPts * qty
        val net = gross - fees
        val mfe = if (isBuy) max(0.0, (highWhileOpen - entryPrice) * qty) else max(0.0, (entryPrice - lowWhileOpen) * qty)
        val mae = if (isBuy) max(0.0, (entryPrice - lowWhileOpen) * qty) else max(0.0, (highWhileOpen - entryPrice) * qty)
        return RawTradeLeg(
            id = id,
            entryMs = entryMs,
            entryPrice = entryPrice,
            size = if (isBuy) qty else -qty,
            exitMs = exitMs,
            exitPrice = exitPrice,
            exitId = "X-$id",
            exitComment = comment,
            brokerPnl = net,
            mfe = mfe,
            mae = mae,
            highWhileOpen = highWhileOpen,
            lowWhileOpen = lowWhileOpen,
            slPrice = slPrice,
            tpPrice = tpPrice
        )
    }

    private fun roundLot(qty: Double): Double = floor(qty * 100_000.0) / 100_000.0

    private fun parseDateStartMs(iso: String): Long = runCatching {
        LocalDate.parse(iso.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrDefault(1637193600000L)

    private fun parseDateEndMs(iso: String): Long = runCatching {
        LocalDate.parse(iso.take(10)).plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrDefault(Long.MAX_VALUE)

    /**
     * Generates a 2-parameter stability heatmap (e.g. Zone A/B/C/D BE R vs Buffer or Partial %).
     */
    suspend fun generateStabilityHeatmap(
        candles: List<Candle>,
        baseConfig: FourZoneConfig
    ): HeatmapData {
        val beValues = listOf(0.0, 1.0, 1.5, 2.0, 2.5)
        val bufValues = listOf(0.0, 10.0, 20.0, 30.0)
        val cells = ArrayList<HeatmapCell>(beValues.size * bufValues.size)

        // Use recent 2.5 years for responsive on-device 20-cell grid sweep (~0.6s)
        val sweepCandles = if (candles.size > 22_000) candles.takeLast(22_000) else candles

        for (buf in bufValues) {
            for (be in beValues) {
                currentCoroutineContext().ensureActive()
                val cfg = baseConfig.copy(
                    bufferPoints = buf,
                    zones = baseConfig.zones.map { it.copy(breakEvenR = be) }
                )
                val payload = runFourZone(sweepCandles, cfg)
                val (positions, openCnt) = TradeAccounting.groupPositions(payload.rawLegs)
                val stats = TradeAccounting.computeStats(positions, openPositions = openCnt)
                cells.add(
                    HeatmapCell(
                        xLabel = if (be == 0.0) "Off" else "${be}R",
                        yLabel = "${buf.toInt()}pt",
                        netPnl = stats.reportedNet,
                        profitFactor = stats.profitFactor,
                        maxDd = stats.closedDrawdown,
                        winRate = stats.winRate
                    )
                )
            }
        }

        return HeatmapData(
            xParamName = "Break-Even R",
            yParamName = "Entry/SL Buffer",
            xLabels = beValues.map { if (it == 0.0) "Off" else "${it}R" },
            yLabels = bufValues.map { "${it.toInt()}pt" },
            cells = cells
        )
    }

    /**
     * Live interactive Fib ABCD (Four-Zone) Matrix sweep over ALL combinations
     * (or sampled to budget when budget > 0), using pre-indexed sessions + parallel CPU workers.
     */
    suspend fun runFourZoneMatrixSweep(
        candles: List<Candle>,
        matrixCfg: FourZoneMatrixConfig,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): List<OptimizerCandidate> = coroutineScope {
        if (candles.isEmpty()) return@coroutineScope emptyList()

        fun parseDoubles(raw: String, fallback: List<Double>): List<Double> =
            raw.split(',').mapNotNull { it.trim().toDoubleOrNull() }.distinct().ifEmpty { fallback }

        fun buildZoneVariants(zone: String, isBuy: Boolean, enabled: Boolean, eRaw: String, sRaw: String, tRaw: String, def: ZoneParamConfig): List<ZoneParamConfig> {
            if (!enabled) return listOf(def.copy(enabled = false))
            val entries = parseDoubles(eRaw, listOf(def.entryRatio))
            val sls = parseDoubles(sRaw, listOf(def.stopRatio))
            val tps = parseDoubles(tRaw, listOf(def.targetRatio))
            val list = ArrayList<ZoneParamConfig>()
            for (e in entries) {
                for (s in sls) {
                    for (t in tps) {
                        val valid = if (isBuy) (e > s && t > e) else (e < s && t < e)
                        if (valid) {
                            list.add(ZoneParamConfig(zone = zone, isBuy = isBuy, enabled = true, entryRatio = e, stopRatio = s, targetRatio = t, breakEvenR = 1.5))
                        }
                    }
                }
            }
            return list.ifEmpty { listOf(def.copy(enabled = true)) }
        }

        val p05 = FourZoneConfig.p05Zones()
        val zA = buildZoneVariants("A", true, matrixCfg.includeA, matrixCfg.zoneAEntries, matrixCfg.zoneASls, matrixCfg.zoneATps, p05[0])
        val zB = buildZoneVariants("B", true, matrixCfg.includeB, matrixCfg.zoneBEntries, matrixCfg.zoneBSls, matrixCfg.zoneBTps, p05[1])
        val zC = buildZoneVariants("C", false, matrixCfg.includeC, matrixCfg.zoneCEntries, matrixCfg.zoneCSls, matrixCfg.zoneCTps, p05[2])
        val zD = buildZoneVariants("D", false, matrixCfg.includeD, matrixCfg.zoneDEntries, matrixCfg.zoneDSls, matrixCfg.zoneDTps, p05[3])
        if (!matrixCfg.includeA && !matrixCfg.includeB && !matrixCfg.includeC && !matrixCfg.includeD) {
            return@coroutineScope emptyList()
        }

        val beList = parseDoubles(matrixCfg.beRange, listOf(1.5))
        val bufList = parseDoubles(matrixCfg.bufferRange, listOf(0.0))

        // 1. Pre-index daily sessions once (600x faster than re-scanning 43,832 bars per combo)
        data class FastSession(
            val sessionMs: Long,
            val baseLow: Double,
            val baseRange: Double,
            val nBars: Int,
            val h: DoubleArray,
            val l: DoubleArray,
            val carryOpen: Double
        )
        val fastSessions = ArrayList<FastSession>(2000)
        var tokH = Double.NEGATIVE_INFINITY; var tokL = Double.POSITIVE_INFINITY
        var gapH = Double.NEGATIVE_INFINITY; var gapL = Double.POSITIVE_INFINITY; var gapC = 0.0
        var curDay = -1L
        var sBars: ArrayList<Candle>? = null
        var sMs = 0L; var sWd = false
        for (bar in candles) {
            val istMs = bar.openTimeMs + IST_OFFSET_MS
            val zdt = Instant.ofEpochMilli(istMs).atZone(ZoneOffset.UTC)
            val mIst = zdt.hour * 60 + zdt.minute
            val dKey = zdt.toLocalDate().toEpochDay()
            if (mIst in 240 until 600) {
                if (dKey != curDay) {
                    val prevBars = sBars
                    if (prevBars != null && sWd && gapH > gapL && tokH > tokL) {
                        val tr = tokH - tokL; val gr = gapH - gapL
                        val tokPct = if (gapC > 0) (tr / gapC) * 100.0 else 0.0
                        val gapPct = if (gapC > 0) (gr / gapC) * 100.0 else 0.0
                        val gt = if (tr > 0) gr / tr else 0.0
                        val ok = gr > 1.0 &&
                            (matrixCfg.minTokyoRangePct <= 0.0 || tokPct >= matrixCfg.minTokyoRangePct) &&
                            (matrixCfg.maxGapTokyoRatio <= 0.0 || gt <= matrixCfg.maxGapTokyoRatio) &&
                            (matrixCfg.maxGapRangePct <= 0.0 || gapPct <= matrixCfg.maxGapRangePct)
                        if (ok && prevBars.isNotEmpty()) {
                            val bCnt = min(16, prevBars.size)
                            val carryO = if (prevBars.size > 16) prevBars[16].open else prevBars.last().close
                            fastSessions.add(
                                FastSession(
                                    sessionMs = sMs,
                                    baseLow = if (matrixCfg.useTokyoFib) tokL else gapL,
                                    baseRange = if (matrixCfg.useTokyoFib) tr else gr,
                                    nBars = bCnt,
                                    h = DoubleArray(bCnt) { prevBars[it].high },
                                    l = DoubleArray(bCnt) { prevBars[it].low },
                                    carryOpen = carryO
                                )
                            )
                        }
                    }
                    curDay = dKey; tokH = bar.high; tokL = bar.low
                    gapH = Double.NEGATIVE_INFINITY; gapL = Double.POSITIVE_INFINITY; gapC = 0.0
                    sBars = null
                } else {
                    if (bar.high > tokH) tokH = bar.high
                    if (bar.low < tokL) tokL = bar.low
                }
            } else if (mIst in 600 until 720) {
                if (bar.high > gapH) gapH = bar.high
                if (bar.low < gapL) gapL = bar.low
                gapC = bar.close
            } else {
                if (mIst >= 720 && sBars == null) {
                    sMs = bar.openTimeMs
                    sWd = zdt.dayOfWeek != DayOfWeek.SATURDAY && zdt.dayOfWeek != DayOfWeek.SUNDAY
                    sBars = ArrayList(20)
                }
                sBars?.add(bar)
            }
        }

        val minMs = candles.first().openTimeMs
        val maxMs = candles.last().openTimeMs
        val spanMs = (maxMs - minMs).coerceAtLeast(1L)
        val trainEndMs = minMs + (spanMs * 0.60).toLong()
        val valEndMs = minMs + (spanMs * 0.80).toLong()

        // 2. Build combo index list (ALL if budget <= 0, else evenly sampled)
        data class ComboSpec(val a: ZoneParamConfig, val b: ZoneParamConfig, val c: ZoneParamConfig, val d: ZoneParamConfig, val be: Double, val buf: Double)
        val totalCombosLong = zA.size.toLong() * zB.size * zC.size * zD.size * beList.size * bufList.size
        val useBudget = matrixCfg.budget
        val combos = ArrayList<ComboSpec>(min(totalCombosLong, 150_000L).toInt().coerceAtLeast(16))
        for (a in zA) for (b in zB) for (c in zC) for (d in zD) for (be in beList) for (buf in bufList) {
            combos.add(ComboSpec(a, b, c, d, be, buf))
        }
        val toRun = if (useBudget > 0 && combos.size > useBudget) {
            val step = combos.size.toDouble() / useBudget.toDouble()
            (0 until useBudget).map { idx -> combos[(idx * step).toInt().coerceIn(0, combos.lastIndex)] }
        } else combos

        val totalCount = toRun.size
        val doneCount = AtomicInteger(0)
        val commRate = (matrixCfg.commissionPercent / 100.0).coerceAtLeast(0.0)
        val spreadPts = matrixCfg.spreadPoints.coerceAtLeast(0.0)
        val riskUsdt = matrixCfg.riskUsdt

        data class FastScore(
            val spec: ComboSpec,
            val valPf: Double,
            val allPnl: Double,
            val allPf: Double
        )

        fun evalComboFast(spec: ComboSpec): FastScore {
            val enabledZones = listOf(spec.a, spec.b, spec.c, spec.d).filter { it.enabled }
            var allGp = 0.0; var allGl = 0.0; var allPnl = 0.0
            var valGp = 0.0; var valGl = 0.0
            for (sess in fastSessions) {
                var openZone: ZoneParamConfig? = null
                var openEntry = 0.0; var openStop = 0.0; var openTarget = 0.0; var openQty = 0.0; var openRpts = 0.0
                var openBar = -1; var beLocked = false
                val consumed = BooleanArray(enabledZones.size)
                var exitPnl = 0.0; var hasClosed = false
                for (bi in 0 until sess.nBars) {
                    val bh = sess.h[bi]; val bl = sess.l[bi]
                    if (openZone != null) {
                        val isBuy = openZone.isBuy
                        val curSl = if (beLocked) openEntry else openStop
                        val hitS = if (isBuy) bl <= curSl else bh >= curSl
                        if (hitS) {
                            val fees = (openEntry + curSl) * openQty * commRate + spreadPts * openQty
                            exitPnl = if (beLocked) -fees else (-riskUsdt - fees)
                            hasClosed = true; openZone = null; break
                        }
                        val hitT = if (isBuy) bh >= openTarget else bl <= openTarget
                        if (hitT) {
                            val gross = abs(openTarget - openEntry) * openQty
                            val fees = (openEntry + openTarget) * openQty * commRate + spreadPts * openQty
                            exitPnl = gross - fees
                            hasClosed = true; openZone = null; break
                        }
                        if (spec.be > 0.0 && bi > openBar && !beLocked) {
                            val trig = if (isBuy) openEntry + spec.be * openRpts else openEntry - spec.be * openRpts
                            if (if (isBuy) bh >= trig else bl <= trig) beLocked = true
                        }
                    } else {
                        for (zi in enabledZones.indices) {
                            if (consumed[zi]) continue
                            val z = enabledZones[zi]
                            val rawE = sess.baseLow + z.entryRatio * sess.baseRange
                            val rawS = sess.baseLow + z.stopRatio * sess.baseRange
                            val rawT = sess.baseLow + z.targetRatio * sess.baseRange
                            val entry = if (z.isBuy) rawE + spec.buf else rawE - spec.buf
                            val stop = if (z.isBuy) rawS - spec.buf else rawS + spec.buf
                            val rPts = abs(entry - stop)
                            if (rPts < 1.0) { consumed[zi] = true; continue }
                            val hitE = if (z.isBuy) bl <= entry else bh >= entry
                            if (hitE) {
                                consumed[zi] = true
                                val qty = riskUsdt / rPts
                                val sameBarSl = if (z.isBuy) bl <= stop else bh >= stop
                                if (sameBarSl) {
                                    val fees = (entry + stop) * qty * commRate + spreadPts * qty
                                    exitPnl = -riskUsdt - fees
                                    hasClosed = true; break
                                }
                                openZone = z; openEntry = entry; openStop = stop; openTarget = rawT; openQty = qty; openRpts = rPts; openBar = bi; beLocked = false
                                break
                            }
                        }
                        if (hasClosed) break
                    }
                }
                if (!hasClosed && openZone != null) {
                    val gross = (if (openZone.isBuy) (sess.carryOpen - openEntry) else (openEntry - sess.carryOpen)) * openQty
                    val fees = (openEntry + sess.carryOpen) * openQty * commRate + spreadPts * openQty
                    exitPnl = gross - fees
                    hasClosed = true
                }
                if (hasClosed) {
                    allPnl += exitPnl
                    if (exitPnl > 0) allGp += exitPnl else allGl += -exitPnl
                    if (sess.sessionMs in trainEndMs until valEndMs) {
                        if (exitPnl > 0) valGp += exitPnl else valGl += -exitPnl
                    }
                }
            }
            val allPf = if (allGl > 0) allGp / allGl else if (allGp > 0) 99.0 else 0.0
            val valPf = if (valGl > 0) valGp / valGl else if (valGp > 0) 99.0 else 0.0
            return FastScore(spec, valPf, allPnl, allPf)
        }

        // 3. Run all combos across CPU cores in parallel
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val chunkSize = (totalCount / workers).coerceAtLeast(1)
        val topScores = (0 until workers).map { w ->
            val from = w * chunkSize
            val to = if (w == workers - 1) totalCount else min(totalCount, (w + 1) * chunkSize)
            async(Dispatchers.Default) {
                val localList = ArrayList<FastScore>((to - from).coerceAtLeast(0))
                for (i in from until to) {
                    ensureActive()
                    localList.add(evalComboFast(toRun[i]))
                    val done = doneCount.incrementAndGet()
                    if (done % 250 == 0 || done == totalCount) {
                        onProgress(done.toFloat() / totalCount.toFloat(), "Swept $done / $totalCount combos...")
                    }
                }
                localList.sortedWith(compareByDescending<FastScore> { it.valPf }.thenByDescending { it.allPnl }).take(80)
            }
        }.awaitAll().flatten()
            .sortedWith(compareByDescending<FastScore> { it.valPf }.thenByDescending { it.allPnl })
            .take(80)

        // 4. Produce full OptimizerCandidate cards for the top 80 finalists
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

        val finalists = ArrayList<OptimizerCandidate>(topScores.size)
        for ((idx, fs) in topScores.withIndex()) {
            ensureActive()
            val zones = listOf(fs.spec.a, fs.spec.b, fs.spec.c, fs.spec.d).map { it.copy(breakEvenR = fs.spec.be) }
            val cfg = FourZoneConfig(
                name = "FZ-${idx + 1}",
                riskUsdt = riskUsdt,
                bufferPoints = fs.spec.buf,
                zones = zones,
                minTokyoRangePct = matrixCfg.minTokyoRangePct,
                maxGapTokyoRatio = matrixCfg.maxGapTokyoRatio,
                maxGapRangePct = matrixCfg.maxGapRangePct,
                useTokyoFib = matrixCfg.useTokyoFib
            )
            val payload = runFourZone(
                candles = candles,
                config = cfg,
                commissionPercent = matrixCfg.commissionPercent,
                spreadPoints = matrixCfg.spreadPoints
            )
            val legs = payload.rawLegs
            val allSnap = snapFor(legs)
            val trainSnap = snapFor(legs.filter { it.entryMs < trainEndMs })
            val valSnap = snapFor(legs.filter { it.entryMs in trainEndMs until valEndMs })
            val holdSnap = snapFor(legs.filter { it.entryMs >= valEndMs })
            val exitCounts = legs.groupingBy { it.exitComment?.ifBlank { "OTHER" } ?: "OTHER" }.eachCount()
            val activeZonesStr = zones.filter { it.enabled }.joinToString("") { it.zone }
            val beLbl = if (fs.spec.be == 0.0) "BE Off" else "BE ${fs.spec.be}R"
            finalists.add(
                OptimizerCandidate(
                    rank = idx + 1,
                    name = "L${(idx + 1).toString().padStart(3, '0')} • FZ-$activeZonesStr • ${fs.spec.buf.toInt()}pt • $beLbl",
                    buffer = fs.spec.buf,
                    breakEvenR = fs.spec.be,
                    carryMode = "CLOSE_1230",
                    all = allSnap,
                    train = trainSnap,
                    validation = valSnap,
                    holdout = holdSnap,
                    exitCounts = exitCounts,
                    extraBpsPnl = null,
                    zones = zones
                )
            )
        }
        finalists
    }

    /**
     * Generates a clean Pine Script v6 source retaining the MPL 2.0 header for any Research variant.
     */
    fun generatePineV6(config: FourZoneConfig): String {
        val zA = config.zones.firstOrNull { it.zone == "A" }
        val zB = config.zones.firstOrNull { it.zone == "B" }
        val zC = config.zones.firstOrNull { it.zone == "C" }
        val zD = config.zones.firstOrNull { it.zone == "D" }
        return buildString {
            appendLine("// This Pine Script® code is subject to the terms of the Mozilla Public License 2.0 at https://mozilla.org/MPL/2.0/")
            appendLine("// Generated from BTC/USDT Backtest Lab — Research Variant: ${config.name}")
            appendLine("//@version=6")
            appendLine("""strategy("Tokyo-London Four-Zone — ${config.name}", overlay=true, initial_capital=100000, currency=currency.USDT, commission_type=strategy.commission.percent, commission_value=0.01, default_qty_type=strategy.fixed)""")
            appendLine()
            appendLine("riskUsdt     = input.float(${config.riskUsdt}, \"Fixed Risk (USDT)\", minval=1.0)")
            appendLine("bufferPoints = input.float(${config.bufferPoints}, \"Entry/SL Buffer (Points)\", minval=0.0)")
            appendLine("carryPolicy  = input.string(\"${config.carryPolicy.name}\", \"Carry Policy\")")
            appendLine()
            listOfNotNull(zA, zB, zC, zD).forEach { z ->
                appendLine("// Zone ${z.zone} (${if (z.isBuy) "BUY" else "SELL"})")
                appendLine("enable${z.zone} = input.bool(${z.enabled}, \"Enable Zone ${z.zone}\")")
                appendLine("entry${z.zone}  = input.float(${z.entryRatio}, \"Zone ${z.zone} Entry Ratio\")")
                appendLine("stop${z.zone}   = input.float(${z.stopRatio}, \"Zone ${z.zone} Stop Ratio\")")
                appendLine("target${z.zone} = input.float(${z.targetRatio}, \"Zone ${z.zone} Target Ratio\")")
                appendLine("beR${z.zone}    = input.float(${z.breakEvenR}, \"Zone ${z.zone} Breakeven R\")")
                if (z.partialPercent > 0) {
                    appendLine("partialPct${z.zone} = input.int(${z.partialPercent}, \"Zone ${z.zone} Partial %\")")
                    appendLine("partialR${z.zone}   = input.float(${z.partialR}, \"Zone ${z.zone} Partial R\")")
                }
                if (z.maxGapPct > 0.0) {
                    appendLine("maxGapPct${z.zone}  = input.float(${z.maxGapPct}, \"Zone ${z.zone} Max Gap %\")")
                }
                appendLine()
            }
            appendLine("// Session windows (Asia/Kolkata IST): Tokyo 04:30-10:30, Gap 10:30-12:30, London 12:30-21:30")
            appendLine("// Fixed risk sizing: qty = riskUsdt / math.abs(entryPrice - stopPrice)")
            appendLine("// Same-bar BE rule: arm BE prospectively on bars strictly after the fill bar.")
        }
    }

    fun computeEmaSeries(candles: List<Candle>, period: Int): DoubleArray {
        if (candles.isEmpty()) return DoubleArray(0)
        val out = DoubleArray(candles.size)
        val k = 2.0 / (period + 1.0)
        var ema = candles[0].close
        for (i in candles.indices) {
            ema = if (i == 0) candles[i].close else candles[i].close * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }

    /**
     * Extends bundled strategy boxes/plans through live candles beyond 2026-11-18 AND builds
     * the currently forming Tokyo / Gap / London session art so chart drawings always remain
     * visible on the latest live bars.
     */
    suspend fun buildLiveSessionOverlays(
        hourlyCandles: List<Candle>,
        existingBoxes: List<SessionBox>,
        existingPlans: List<ZonePlan>,
        existingLegs: List<RawTradeLeg>,
        config: FourZoneConfig
    ): Triple<List<SessionBox>, List<ZonePlan>, List<RawTradeLeg>> {
        if (hourlyCandles.isEmpty()) return Triple(existingBoxes, existingPlans, existingLegs)

        val latestArchiveBoxMs = existingBoxes.maxOfOrNull { it.rightMs } ?: 0L
        val latestCandleMs = hourlyCandles.last().openTimeMs

        var outBoxes = existingBoxes
        var outPlans = existingPlans
        var outLegs = existingLegs

        // 1. Run Kotlin simulator across recent tail whenever live bars extend past the archived run
        if (latestCandleMs > latestArchiveBoxMs - 2 * 86_400_000L) {
            val tailCandles = if (hourlyCandles.size > 480) hourlyCandles.takeLast(480) else hourlyCandles
            val startIso = Instant.ofEpochMilli(tailCandles.first().openTimeMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
                .toString()
            val tailCfg = config.copy(startDateIso = startIso, endDateIso = "2099-12-31")
            val simPayload = runFourZone(tailCandles, tailCfg)

            val cutoffMs = existingPlans.maxOfOrNull { it.sessionMs } ?: 0L
            val legCutoffMs = existingLegs.maxOfOrNull { it.entryMs } ?: cutoffMs
            val newBoxes = simPayload.boxes.filter { it.leftMs > cutoffMs - 12 * 3_600_000L }
            val newPlans = simPayload.plans.filter { it.sessionMs > cutoffMs }
            val newLegs = simPayload.rawLegs.filter { it.entryMs >= legCutoffMs - 24 * 3_600_000L }

            if (newBoxes.isNotEmpty() || newPlans.isNotEmpty() || newLegs.isNotEmpty()) {
                val boxMap = LinkedHashMap<String, SessionBox>(existingBoxes.size + newBoxes.size + 6)
                for (b in existingBoxes) boxMap[boxCanonicalKey(b)] = b
                for (b in newBoxes) boxMap[boxCanonicalKey(b)] = b

                val planMap = LinkedHashMap<String, ZonePlan>(existingPlans.size + newPlans.size + 4)
                for (p in existingPlans) planMap[planCanonicalKey(p)] = p
                for (p in newPlans) planMap[planCanonicalKey(p)] = p

                val legMap = LinkedHashMap<String, RawTradeLeg>(existingLegs.size + newLegs.size)
                for (l in existingLegs) {
                    val key = "${l.id}_${l.entryMs}_${l.exitId ?: if (l.isClosed) "C" else "O"}"
                    legMap[key] = l
                }
                for (l in newLegs) {
                    val openKey = "${l.id}_${l.entryMs}_O"
                    if (l.isClosed) legMap.remove(openKey)
                    val key = "${l.id}_${l.entryMs}_${l.exitId ?: if (l.isClosed) "C" else "O"}"
                    legMap[key] = l
                }
                outBoxes = boxMap.values.toList()
                outPlans = planMap.values.toList()
                outLegs = legMap.values.toList()
            }
        }

        // 2. Also build live / recent Tokyo, Gap & London boxes and overwrite stale partial entries cleanly
        val liveArt = buildCurrentDaySessionArt(hourlyCandles, config)
        if (liveArt.first.isNotEmpty()) {
            val finalBoxMap = LinkedHashMap<String, SessionBox>(outBoxes.size + liveArt.first.size)
            for (b in outBoxes) finalBoxMap[boxCanonicalKey(b)] = b
            for (b in liveArt.first) finalBoxMap[boxCanonicalKey(b)] = b
            outBoxes = finalBoxMap.values.toList()
        }
        if (liveArt.second.isNotEmpty()) {
            val finalPlanMap = LinkedHashMap<String, ZonePlan>(outPlans.size + liveArt.second.size)
            for (p in outPlans) finalPlanMap[planCanonicalKey(p)] = p
            for (p in liveArt.second) finalPlanMap[planCanonicalKey(p)] = p
            outPlans = finalPlanMap.values.toList()
        }

        val sortedBoxes = outBoxes
            .distinctBy { boxCanonicalKey(it) }
            .filter { b ->
                val isZone = b.kind == BoxKind.ZONE_BUY || b.kind == BoxKind.ZONE_SELL
                !isZone || b.leftMs <= latestCandleMs
            }
            .sortedBy { it.leftMs }
        val sortedPlans = outPlans
            .distinctBy { planCanonicalKey(it) }
            .filter { it.startMs <= latestCandleMs }
            .sortedWith(compareBy<ZonePlan> { it.startMs }.thenBy { it.zone })
        return Triple(sortedBoxes, sortedPlans, outLegs)
    }

    private fun boxCanonicalKey(b: SessionBox): String {
        val date = Instant.ofEpochMilli(b.leftMs).atZone(ZoneOffset.ofHoursMinutes(5, 30)).toLocalDate()
        val zoneTag = if (b.kind == BoxKind.ZONE_BUY || b.kind == BoxKind.ZONE_SELL) {
            when {
                b.label.contains("A", ignoreCase = true) -> "A"
                b.label.contains("B", ignoreCase = true) -> "B"
                b.label.contains("C", ignoreCase = true) -> "C"
                b.label.contains("D", ignoreCase = true) -> "D"
                else -> b.label
            }
        } else ""
        return "${date}_${b.kind}_$zoneTag"
    }

    private fun planCanonicalKey(p: ZonePlan): String {
        val date = Instant.ofEpochMilli(p.sessionMs).atZone(ZoneOffset.ofHoursMinutes(5, 30)).toLocalDate()
        return "${date}_${p.zone}"
    }

    /**
     * Builds visual boxes & Zone A-D plans from real candle OHLC in the latest 72 hours
     * (never synthetic prices).
     *
     * Strategy rule: Zones A-D & planned limit orders MUST ONLY form once the 10:30-12:30 IST
     * Gap window has completely finished (>= 12:30 PM IST / formationMs) on a weekday.
     */
    fun buildCurrentDaySessionArt(
        candles: List<Candle>,
        config: FourZoneConfig
    ): Pair<List<SessionBox>, List<ZonePlan>> {
        if (candles.isEmpty()) return emptyList<SessionBox>() to emptyList()
        val tail = if (candles.size > 2000) candles.takeLast(2000) else candles
        val latestCandleOpenMs = tail.last().openTimeMs
        val barStepMs = if (tail.size >= 2) {
            (tail[tail.lastIndex].openTimeMs - tail[tail.lastIndex - 1].openTimeMs).coerceAtLeast(60_000L)
        } else 3_600_000L
        val istZone = ZoneOffset.ofHoursMinutes(5, 30)

        val boxes = mutableListOf<SessionBox>()
        val plans = mutableListOf<ZonePlan>()

        // Group bars by IST calendar date
        val byDay = tail.groupBy { bar ->
            Instant.ofEpochMilli(bar.openTimeMs).atZone(istZone).toLocalDate()
        }

        for ((dayDate, dayBars) in byDay) {
            val isWeekday = dayDate.dayOfWeek != DayOfWeek.SATURDAY && dayDate.dayOfWeek != DayOfWeek.SUNDAY
            val tokyoStartMs = dayDate.atTime(4, 30).atZone(istZone).toInstant().toEpochMilli()
            val gapStartMs = dayDate.atTime(10, 30).atZone(istZone).toInstant().toEpochMilli()
            val formationMs = dayDate.atTime(12, 30).atZone(istZone).toInstant().toEpochMilli()
            val londonEndMs = dayDate.atTime(21, 30).atZone(istZone).toInstant().toEpochMilli()

            val tokyoBars = dayBars.filter { b ->
                istMinutes(b.openTimeMs) in 270 until 630 // 04:30-10:30 IST
            }
            if (tokyoBars.isNotEmpty()) {
                val tLo = tokyoBars.minOf { it.low }
                val tHi = tokyoBars.maxOf { it.high }
                if (tHi > tLo) {
                    boxes.add(SessionBox(tokyoStartMs, gapStartMs, tHi, tLo, BoxKind.TOKYO, "Tokyo"))
                }
            }

            val gapBars = dayBars.filter { b ->
                istMinutes(b.openTimeMs) in 630 until 750 // 10:30-12:30 IST
            }
            if (gapBars.isNotEmpty()) {
                val gLo = gapBars.minOf { it.low }
                val gHi = gapBars.maxOf { it.high }
                val gClose = gapBars.last().close
                val gapComplete = latestCandleOpenMs >= formationMs
                if (gHi > gLo) {
                    val gapRightMs = if (gapComplete) formationMs else min(formationMs, max(gapStartMs + barStepMs, latestCandleOpenMs + barStepMs))
                    val gapLabel = if (gapComplete) "Gap" else "Gap (Forming)"
                    boxes.add(SessionBox(gapStartMs, gapRightMs, gHi, gLo, BoxKind.GAP, gapLabel))

                    // Strictly form Zones A-D ONLY after Gap finishes at 12:30 PM IST on weekdays
                    if (gapComplete && isWeekday) {
                        val gapRange = gHi - gLo
                        val gapPct = if (gClose > 0.0) (gapRange / gClose) * 100.0 else 0.0
                        val sessionExpiryMs = formationMs + 16L * 3_600_000L // 04:30 IST next day
                        for (z in config.zones) {
                            if (!z.enabled) continue
                            if (z.maxGapPct > 0.0 && gapPct > z.maxGapPct) continue
                            val rawE = gLo + z.entryRatio * gapRange
                            val rawS = gLo + z.stopRatio * gapRange
                            val rawT = gLo + z.targetRatio * gapRange
                            val buf = config.bufferPoints
                            val entry = if (z.isBuy) rawE + buf else rawE - buf
                            val stop = if (z.isBuy) rawS - buf else rawS + buf
                            val risk = abs(entry - stop)
                            if (risk <= 0.0) continue
                            val partialT = if (z.partialPercent in 1..99 && z.partialR > 0.0) {
                                if (z.isBuy) entry + z.partialR * risk else entry - z.partialR * risk
                            } else null
                            val zoneExpMs = min(sessionExpiryMs, formationMs + z.expiryMinutes * 60_000L)
                            val ordId = "TL-${formationMs}-${z.zone}"
                            plans.add(
                                ZonePlan(
                                    id = ordId,
                                    sessionMs = formationMs,
                                    zone = z.zone,
                                    startMs = formationMs,
                                    endMs = zoneExpMs,
                                    entryPrice = entry,
                                    stopPrice = stop,
                                    initialStopPrice = stop,
                                    targetPrice = rawT,
                                    partialTargetPrice = partialT
                                )
                            )
                            boxes.add(
                                SessionBox(
                                    leftMs = formationMs,
                                    rightMs = zoneExpMs,
                                    top = max(entry, stop),
                                    bottom = min(entry, stop),
                                    kind = if (z.isBuy) BoxKind.ZONE_BUY else BoxKind.ZONE_SELL,
                                    label = "Zone ${z.zone}"
                                )
                            )
                        }
                    }
                }
            }

            val londonBars = dayBars.filter { b ->
                istMinutes(b.openTimeMs) in 750 until 1290 // 12:30-21:30 IST
            }
            if (londonBars.isNotEmpty()) {
                val lLo = londonBars.minOf { it.low }
                val lHi = londonBars.maxOf { it.high }
                if (lHi > lLo) {
                    boxes.add(SessionBox(formationMs, londonEndMs, lHi, lLo, BoxKind.LONDON, "London"))
                }
            }
        }
        return boxes.sortedBy { it.leftMs } to plans.sortedWith(compareBy<ZonePlan> { it.startMs }.thenBy { it.zone })
    }

    private fun istMinutes(utcMs: Long): Int {
        val zdt = Instant.ofEpochMilli(utcMs + IST_OFFSET_MS).atZone(ZoneOffset.UTC)
        return zdt.hour * 60 + zdt.minute
    }
}

