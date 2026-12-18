package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.RawTradeLeg
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class TlNativeResolvedPreset(
    val requestedPreset: String,
    val resolvedPreset: String,
    val daysPattern: String,
    val aOn: Boolean,
    val bOn: Boolean,
    val cOn: Boolean,
    val aEntry: Double,
    val aStop: Double,
    val aTarget: Double,
    val aOffset: Double,
    val aBuffer: Double,
    val bEntry: Double,
    val bStop: Double,
    val bTarget: Double,
    val bOffset: Double,
    val bBuffer: Double,
    val cEntry: Double,
    val cStop: Double,
    val cTarget: Double,
    val cOffset: Double,
    val cBuffer: Double,
    val trendFilter: Boolean,
    val trendEmaLen: Int
)

data class TlNativeMatrixRow(
    val preset: String,
    val symbol: String,
    val resolvedPreset: String,
    val netPnl: Double,
    val winRate: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val trades: Int
)

object TlFibNativeEngine {

    val RESEARCH_PRESETS: List<String> = listOf(
        "Auto / symbol",
        "Custom",
        "Baseline",
        "Mid-zone",
        "Deep-zone",
        "Zone-edge",
        "Deep / zero offset",
        "Deep / 10pt offset",
        "Deep / nearer TP",
        "NAS both 20 buffer",
        "NAS both 30 buffer",
        "NAS both shallow",
        "NAS both middle target",
        "NAS trend 20",
        "NAS trend 50",
        "NAS trend 100",
        "NAS trend 200",
        "Gold balanced",
        "Gold deep",
        "Gold wide",
        "Gold original targets",
        "Gold both 5",
        "Gold both 10",
        "Gold both 5 nearer",
        "Gold both 5 original",
        "Gold both shallow",
        "Gold trend 20",
        "Gold trend 50",
        "Gold trend 100",
        "Gold trend 200",
        "Gold trend target1 200",
        "Gold trend target15 200",
        "Gold trend entry15 200",
        "Gold trend target175 200",
        "Gold trend target19 200",
        "Gold trend shortbuf2 200",
        "Gold trend shortbuf10 200"
    )

    private val GMT_PLUS_1 = ZoneId.of("GMT+1")

    fun resolvePreset(requestedPreset: String, symbol: String): TlNativeResolvedPreset {
        val isGoldTicker = symbol.contains("XAU", ignoreCase = true)
        var preset = requestedPreset
        var daysPattern = "23456"
        if (preset == "Auto / symbol") {
            if (isGoldTicker) {
                preset = "Gold trend target175 200"
                daysPattern = "2346"
            } else {
                preset = "NAS trend 100"
            }
        }

        var aOn = true
        var bOn = true
        var cOn = true
        var aEntry = -0.17
        var aStop = -0.4
        var aTarget = 2.0
        var aOffset = 5.0
        var aBuffer = 10.0

        var bEntry = -2.0
        var bStop = -2.25
        var bTarget = -0.4
        var bOffset = 5.0
        var bBuffer = 10.0

        var cEntry = 2.0
        var cStop = 2.25
        var cTarget = -0.17
        var cOffset = 5.0
        var cBuffer = 10.0

        if (preset != "Custom") {
            aOn = preset != "Deep / short only"
            bOn = preset != "Deep / short only"
            cOn = preset != "Deep / long only" && !preset.startsWith("Long /")
            aEntry = when {
                preset == "Mid-zone" || preset == "Long / mid-zone" -> -0.285
                preset == "Zone-edge" || preset == "Long / zone-edge" -> -0.4
                preset == "Baseline" || preset == "Long / baseline" -> -0.17
                else -> -0.35
            }
            cEntry = when (preset) {
                "Mid-zone" -> 2.125
                "Zone-edge" -> 2.25
                "Baseline" -> 2.0
                else -> 2.2
            }
            bEntry = -2.0
            aStop = -0.4
            bStop = -2.25
            cStop = 2.25
            aTarget = if (preset == "Deep / nearer TP" || preset == "Long / nearer TP") 1.0 else 2.0
            bTarget = -0.4
            cTarget = if (preset == "Deep / nearer TP") 0.0 else -0.17
            val pOff = when (preset) {
                "Deep / zero offset", "Long / zero offset" -> 0.0
                "Deep / 10pt offset" -> 10.0
                else -> 5.0
            }
            aOffset = pOff
            bOffset = pOff
            cOffset = pOff
            aBuffer = 10.0
            bBuffer = 10.0
            cBuffer = 10.0
        }

        if (preset.startsWith("NAS both ") || preset.startsWith("NAS trend ")) {
            aOn = true
            bOn = true
            cOn = true
            aEntry = if (preset == "NAS both shallow") 0.0 else -0.35
            cEntry = if (preset == "NAS both shallow") 1.0 else 2.2
            aTarget = if (preset == "NAS both middle target") 0.5 else 1.0
            cTarget = if (preset == "NAS both middle target") 0.5 else 0.0
            val nasBuf = when {
                preset == "NAS both 20 buffer" || preset.startsWith("NAS trend ") -> 20.0
                preset == "NAS both 30 buffer" -> 30.0
                else -> 10.0
            }
            aBuffer = nasBuf
            bBuffer = nasBuf
            cBuffer = nasBuf
        }

        if (preset.startsWith("Gold ")) {
            val deepGold = preset.contains("deep")
            val shortGold = preset == "Gold short" || preset == "Gold deep short"
            val longGold = preset == "Gold long" || preset == "Gold deep long" || preset.startsWith("Gold long ")
            aOn = !shortGold
            bOn = !shortGold
            cOn = !longGold
            aEntry = if (preset == "Gold long fib zero" || preset == "Gold both shallow") 0.0 else if (deepGold) -0.35 else -0.17
            bEntry = -2.0
            cEntry = when {
                preset == "Gold trend entry15 200" -> 1.5
                preset == "Gold both shallow" -> 1.0
                deepGold -> 2.2
                else -> 2.0
            }
            aTarget = when {
                preset == "Gold long nearer" || preset == "Gold both 5 nearer" || preset.startsWith("Gold trend ") -> 0.5
                preset == "Gold original targets" || preset == "Gold both 5 original" -> 2.0
                else -> 1.0
            }
            bTarget = -0.4
            cTarget = when {
                preset == "Gold trend target175 200" -> 1.75
                preset == "Gold trend target19 200" -> 1.9
                preset == "Gold trend target1 200" -> 1.0
                preset == "Gold trend target15 200" || preset.contains("shortbuf") -> 1.5
                preset == "Gold original targets" || preset == "Gold both 5 original" -> -0.17
                preset == "Gold both 5 nearer" || preset.startsWith("Gold trend ") -> 0.5
                else -> 0.0
            }
            val gOff = if (preset == "Gold wide") 0.5 else 0.25
            val gBuf = when {
                preset.startsWith("Gold trend ") || preset == "Gold both 5" || preset == "Gold both 5 nearer" || preset == "Gold both 5 original" || preset == "Gold both shallow" -> 5.0
                preset == "Gold both 10" -> 10.0
                preset == "Gold long buffer 2" -> 2.0
                preset == "Gold long buffer 5" -> 5.0
                preset == "Gold long buffer 10" -> 10.0
                preset == "Gold wide" -> 1.0
                else -> 0.5
            }
            aOffset = gOff
            bOffset = gOff
            cOffset = gOff
            aBuffer = gBuf
            bBuffer = gBuf
            cBuffer = when (preset) {
                "Gold trend shortbuf2 200" -> 2.0
                "Gold trend shortbuf10 200" -> 10.0
                else -> gBuf
            }
        }

        val trendFilter = preset.startsWith("Gold trend ") || preset.startsWith("NAS trend ")
        val trendEmaLen = when {
            preset.endsWith("20") -> 20
            preset.endsWith("50") -> 50
            preset.endsWith("100") -> 100
            else -> 200
        }

        return TlNativeResolvedPreset(
            requestedPreset = requestedPreset,
            resolvedPreset = preset,
            daysPattern = daysPattern,
            aOn = aOn, bOn = bOn, cOn = cOn,
            aEntry = aEntry, aStop = aStop, aTarget = aTarget, aOffset = aOffset, aBuffer = aBuffer,
            bEntry = bEntry, bStop = bStop, bTarget = bTarget, bOffset = bOffset, bBuffer = bBuffer,
            cEntry = cEntry, cStop = cStop, cTarget = cTarget, cOffset = cOffset, cBuffer = cBuffer,
            trendFilter = trendFilter,
            trendEmaLen = trendEmaLen
        )
    }

    private fun emaArray(bars: List<Candle>, len: Int): DoubleArray {
        val out = DoubleArray(bars.size)
        if (bars.isEmpty()) return out
        val k = 2.0 / (len + 1.0)
        var e = bars[0].close
        out[0] = e
        for (i in 1 until bars.size) {
            e = bars[i].close * k + e * (1.0 - k)
            out[i] = e
        }
        return out
    }

    private fun resolveTarget(dir: Int, entry: Double, fibTarget: Double, boundary: Double): Double? {
        val fibOk = dir * (fibTarget - entry) > 0
        val bOk = dir * (boundary - entry) > 0
        return when {
            fibOk && bOk -> if (dir == 1) min(fibTarget, boundary) else max(fibTarget, boundary)
            fibOk -> fibTarget
            bOk -> boundary
            else -> null
        }
    }

    private data class NativeOrder(
        val id: String,
        val setupId: Long,
        val zone: String,
        val dir: Int,
        val opensMs: Long,
        val expiresMs: Long,
        val entry: Double,
        val stop: Double,
        val target: Double,
        val qty: Double,
        var entered: Boolean = false,
        var entryMs: Long = 0L,
        var entryBarMs: Long = 0L,
        var done: Boolean = false
    )

    fun simulatePreset(
        hourlyCandles: List<Candle>,
        symbol: String,
        requestedPreset: String,
        riskUsd: Double = 100.0
    ): List<RawTradeLeg> {
        if (hourlyCandles.size < 30) return emptyList()
        val cfg = resolvePreset(requestedPreset, symbol)
        val ema = if (cfg.trendFilter) emaArray(hourlyCandles, cfg.trendEmaLen) else DoubleArray(0)

        val legs = ArrayList<RawTradeLeg>(2048)
        val pendingOrders = ArrayList<NativeOrder>(8)
        val activeTrades = ArrayList<NativeOrder>(8)
        val spentSetups = HashSet<Long>()

        var cycleTs = -1L
        var tokyoHi = Double.NEGATIVE_INFINITY
        var tokyoLo = Double.POSITIVE_INFINITY
        var gapHi = Double.NEGATIVE_INFINITY
        var gapLo = Double.POSITIVE_INFINITY
        var locked = false
        var lockAtMs = 0L
        var teMs = 0L
        var expiresAtMs = 0L

        for (i in hourlyCandles.indices) {
            val bar = hourlyCandles[i]
            val tMs = bar.openTimeMs
            val zdt = Instant.ofEpochMilli(tMs).atZone(GMT_PLUS_1)
            val tsZdt = if (zdt.hour >= 0) zdt.withHour(0).withMinute(0).withSecond(0).withNano(0) else zdt
            val ts = tsZdt.toInstant().toEpochMilli()

            if (cycleTs != ts) {
                cycleTs = ts
                teMs = tsZdt.plusHours(6).toInstant().toEpochMilli()
                lockAtMs = tsZdt.plusHours(8).toInstant().toEpochMilli()
                expiresAtMs = tsZdt.plusDays(1).plusHours(6).toInstant().toEpochMilli()
                tokyoHi = Double.NEGATIVE_INFINITY
                tokyoLo = Double.POSITIVE_INFINITY
                gapHi = Double.NEGATIVE_INFINITY
                gapLo = Double.POSITIVE_INFINITY
                locked = false
            }

            if (tMs in ts until teMs) {
                if (bar.high > tokyoHi) tokyoHi = bar.high
                if (bar.low < tokyoLo) tokyoLo = bar.low
            } else if (tMs in teMs until lockAtMs) {
                if (bar.high > gapHi) gapHi = bar.high
                if (bar.low < gapLo) gapLo = bar.low
            }

            val barCloseMs = tMs + 3_600_000L
            // 1. Manage open trades first (SL priority on entry candle, then TP)
            val tradeIter = activeTrades.iterator()
            while (tradeIter.hasNext()) {
                val tr = tradeIter.next()
                val isEntryBar = tMs == tr.entryBarMs
                val slHit = if (tr.dir == 1) bar.low <= tr.stop else bar.high >= tr.stop
                val tpHit = !isEntryBar && (if (tr.dir == 1) bar.high >= tr.target else bar.low <= tr.target)
                if (slHit) {
                    val pnl = -riskUsd
                    legs += RawTradeLeg(
                        id = tr.id,
                        entryMs = tr.entryMs,
                        entryPrice = tr.entry,
                        size = if (tr.dir == 1) tr.qty else -tr.qty,
                        exitMs = barCloseMs,
                        exitPrice = tr.stop,
                        exitId = "X-${tr.id}",
                        exitComment = "SL",
                        brokerPnl = pnl,
                        slPrice = tr.stop,
                        tpPrice = tr.target
                    )
                    tradeIter.remove()
                } else if (tpHit) {
                    val rDist = abs(tr.entry - tr.stop)
                    val rr = if (rDist > 1e-8) abs(tr.target - tr.entry) / rDist else 1.0
                    val pnl = riskUsd * rr
                    legs += RawTradeLeg(
                        id = tr.id,
                        entryMs = tr.entryMs,
                        entryPrice = tr.entry,
                        size = if (tr.dir == 1) tr.qty else -tr.qty,
                        exitMs = barCloseMs,
                        exitPrice = tr.target,
                        exitId = "X-${tr.id}",
                        exitComment = "TP",
                        brokerPnl = pnl,
                        slPrice = tr.stop,
                        tpPrice = tr.target
                    )
                    tradeIter.remove()
                }
            }

            // 2. Check pending OCA orders
            val ordIter = pendingOrders.iterator()
            while (ordIter.hasNext()) {
                val ord = ordIter.next()
                if (ord.setupId in spentSetups || tMs >= ord.expiresMs) {
                    ordIter.remove()
                    continue
                }
                if (tMs >= ord.opensMs && bar.low <= ord.entry && ord.entry <= bar.high) {
                    spentSetups.add(ord.setupId)
                    ord.entered = true
                    ord.entryMs = tMs
                    ord.entryBarMs = tMs
                    // Same-bar conservative SL check
                    val slHitEntry = if (ord.dir == 1) bar.low <= ord.stop else bar.high >= ord.stop
                    if (slHitEntry) {
                        legs += RawTradeLeg(
                            id = ord.id,
                            entryMs = ord.entryMs,
                            entryPrice = ord.entry,
                            size = if (ord.dir == 1) ord.qty else -ord.qty,
                            exitMs = barCloseMs,
                            exitPrice = ord.stop,
                            exitId = "X-${ord.id}",
                            exitComment = "SL",
                            brokerPnl = -riskUsd,
                            slPrice = ord.stop,
                            tpPrice = ord.target
                        )
                    } else {
                        activeTrades += ord
                    }
                    ordIter.remove()
                }
            }

            // 3. Lock setup at 12:30 IST (bar close >= lockAtMs)
            if (!locked && barCloseMs >= lockAtMs) {
                locked = true
                val tvDow = when (tsZdt.dayOfWeek) {
                    DayOfWeek.SUNDAY -> "1"
                    DayOfWeek.MONDAY -> "2"
                    DayOfWeek.TUESDAY -> "3"
                    DayOfWeek.WEDNESDAY -> "4"
                    DayOfWeek.THURSDAY -> "5"
                    DayOfWeek.FRIDAY -> "6"
                    DayOfWeek.SATURDAY -> "7"
                }
                if (tvDow in cfg.daysPattern && gapHi > gapLo && tokyoHi > tokyoLo) {
                    val emaVal = if (cfg.trendFilter) ema[i] else 0.0
                    val zones = listOf(
                        Triple("A", cfg.aOn, 1) to Triple(gapLo + (gapHi - gapLo) * cfg.aEntry + cfg.aOffset, gapLo + (gapHi - gapLo) * cfg.aStop - cfg.aBuffer, gapLo + (gapHi - gapLo) * cfg.aTarget),
                        Triple("B", cfg.bOn, 1) to Triple(gapLo + (gapHi - gapLo) * cfg.bEntry + cfg.bOffset, gapLo + (gapHi - gapLo) * cfg.bStop - cfg.bBuffer, gapLo + (gapHi - gapLo) * cfg.bTarget),
                        Triple("C", cfg.cOn, -1) to Triple(gapLo + (gapHi - gapLo) * cfg.cEntry - cfg.cOffset, gapLo + (gapHi - gapLo) * cfg.cStop + cfg.cBuffer, gapLo + (gapHi - gapLo) * cfg.cTarget)
                    )
                    for ((meta, prices) in zones) {
                        val (zName, zEnabled, dir) = meta
                        if (!zEnabled) continue
                        val trendOk = !cfg.trendFilter || (if (dir == 1) bar.close > emaVal else bar.close < emaVal)
                        if (!trendOk) continue
                        val (ePx, sPx, rawTp) = prices
                        val rDist = abs(ePx - sPx)
                        if (rDist <= 1e-6 || dir * (ePx - sPx) <= 0) continue
                        val tPx = resolveTarget(dir, ePx, rawTp, if (dir == 1) tokyoHi else tokyoLo) ?: continue
                        val qty = riskUsd / rDist
                        pendingOrders += NativeOrder(
                            id = "TL-$ts-$zName",
                            setupId = ts,
                            zone = zName,
                            dir = dir,
                            opensMs = lockAtMs,
                            expiresMs = expiresAtMs,
                            entry = ePx,
                            stop = sPx,
                            target = tPx,
                            qty = qty
                        )
                    }
                }
            }
        }
        return legs
    }
}
