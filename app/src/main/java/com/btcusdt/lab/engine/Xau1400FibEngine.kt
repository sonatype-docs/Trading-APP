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
import kotlin.math.max
import kotlin.math.min

/**
 * Native 1-minute simulator for the XAUUSD 14:00 IST Fibonacci Two-Zone Strategy.
 *
 * Rules:
 * - Reference candle: 14:00 IST 1m bar, Fib drawn Low (0.0) -> High (1.0), range = High - Low.
 * - Top Short Zone: Entry +1.5, SL +2.5, TP +0.5 (1:1 R:R).
 * - Bottom Long Zone: Entry -0.5, SL -1.5, TP +0.5 (1:1 R:R).
 * - Active window: 14:01 IST until next day 13:59 IST.
 * - Conservative 1m limit-fill: if Entry & SL both fall in the same bar, Entry fills then SL immediately.
 * - Dual-entry rule: max 2 trades/day. If Trade 1 hits TP, cancel opposite zone. If Trade 1 hits SL,
 *   the opposite zone stays armed starting on the NEXT 1m bar.
 * - Costs: Fixed $100 risk per trade, $0.20/oz spread, $7.00/lot ($0.07/oz) round-trip commission.
 */
object Xau1400FibEngine {

    private const val IST_OFFSET_MS = 19_800_000L
    private const val DAY_MS = 86_400_000L
    const val DEFAULT_RISK_USDT = 100.0
    const val DEFAULT_SPREAD_OZ = 0.20
    const val DEFAULT_COMMISSION_PER_OZ = 0.07 // $7 per 100-oz lot round-trip

    private enum class Side { LONG, SHORT }

    private data class OpenTrade(
        val id: String,
        val side: Side,
        val entryMs: Long,
        val entryPrice: Double,
        val slPrice: Double,
        val tpPrice: Double,
        val sizeOz: Double,
        var highWhileOpen: Double,
        var lowWhileOpen: Double
    )

    fun simulate(
        archive: PackedMinuteArchive,
        riskUsdt: Double = DEFAULT_RISK_USDT,
        spreadOz: Double = DEFAULT_SPREAD_OZ,
        commissionPerOz: Double = DEFAULT_COMMISSION_PER_OZ,
        onProgress: (Float) -> Unit = {}
    ): StrategyRunPayload {
        val n = archive.size
        if (n == 0) {
            return StrategyRunPayload(
                label = "XAUUSD 14:00 IST Fib",
                scriptSha256 = "xau-1400-ist-fib-v1",
                fromUtc = "",
                toUtc = "",
                boxes = emptyList(),
                plans = emptyList(),
                rawLegs = emptyList(),
                brokerEngineDrawdown = 0.0
            )
        }

        val openMs = archive.openMs
        val openC = archive.openCents
        val highC = archive.highCents
        val lowC = archive.lowCents
        val closeC = archive.closeCents

        val boxes = ArrayList<SessionBox>(3000)
        val plans = ArrayList<ZonePlan>(3000)
        val rawLegs = ArrayList<RawTradeLeg>(3000)

        var refLow = 0.0
        var refHigh = 0.0
        var refRange = 0.0
        var sessionStartMs = 0L
        var sessionEndMs = 0L
        var shortEntry = 0.0
        var shortSl = 0.0
        var shortTp = 0.0
        var longEntry = 0.0
        var longSl = 0.0
        var longTp = 0.0

        var shortArmed = false
        var longArmed = false
        var openTrade: OpenTrade? = null
        var seq = 0

        var equity = 0.0
        var peakEquity = 0.0
        var maxDd = 0.0

        fun recordClosed(t: OpenTrade, exitMs: Long, exitPrice: Double, comment: String) {
            val gross = if (t.side == Side.LONG) {
                (exitPrice - t.entryPrice) * t.sizeOz
            } else {
                (t.entryPrice - exitPrice) * t.sizeOz
            }
            val comm = t.sizeOz * commissionPerOz
            val net = gross - comm

            val mfe = if (t.side == Side.LONG) {
                max(0.0, (t.highWhileOpen - t.entryPrice) * t.sizeOz)
            } else {
                max(0.0, (t.entryPrice - (t.lowWhileOpen + spreadOz)) * t.sizeOz)
            }
            val mae = if (t.side == Side.LONG) {
                max(0.0, (t.entryPrice - t.lowWhileOpen) * t.sizeOz)
            } else {
                max(0.0, ((t.highWhileOpen + spreadOz) - t.entryPrice) * t.sizeOz)
            }

            equity += net
            if (equity > peakEquity) peakEquity = equity
            val dd = peakEquity - equity
            if (dd > maxDd) maxDd = dd

            val signedSize = if (t.side == Side.LONG) t.sizeOz else -t.sizeOz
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
                    brokerPnl = net,
                    mfe = mfe,
                    mae = mae,
                    highWhileOpen = t.highWhileOpen,
                    lowWhileOpen = t.lowWhileOpen,
                    slPrice = t.slPrice,
                    tpPrice = t.tpPrice
                )
            )
        }

        val progressStep = max(1, n / 25)
        for (i in 0 until n) {
            if (i % progressStep == 0) onProgress(i.toFloat() / n)

            val ts = openMs[i]
            val o = openC[i] / archive.priceScale.toDouble()
            val h = highC[i] / archive.priceScale.toDouble()
            val l = lowC[i] / archive.priceScale.toDouble()
            val c = closeC[i] / archive.priceScale.toDouble()

            val istMs = ts + IST_OFFSET_MS
            val minOfDay = ((istMs % DAY_MS) / 60_000L).toInt()

            // Close any carried trade / cancel pending at 13:59 IST or if 14:00 IST arrives directly
            if (minOfDay == 839 || minOfDay == 840) {
                openTrade?.let { active ->
                    val exitPx = if (active.side == Side.LONG) c else c + spreadOz
                    recordClosed(active, ts, exitPx, "13:59 Session Close")
                    openTrade = null
                }
                shortArmed = false
                longArmed = false
            }

            // 14:00 IST anchor candle: draw Fib Low -> High
            if (minOfDay == 840) {
                val rng = h - l
                if (rng > 1e-6) {
                    refLow = l
                    refHigh = h
                    refRange = rng
                    sessionStartMs = ts
                    sessionEndMs = ts + DAY_MS - 60_000L

                    shortEntry = refLow + 1.5 * rng
                    shortSl = refLow + 2.5 * rng
                    shortTp = refLow + 0.5 * rng

                    longEntry = refLow - 0.5 * rng
                    longSl = refLow - 1.5 * rng
                    longTp = refLow + 0.5 * rng

                    shortArmed = true
                    longArmed = true

                    val boxRight = ts + 6 * 3_600_000L
                    boxes.add(SessionBox(ts, ts + 60_000L, refHigh, refLow, BoxKind.TOKYO, "14:00 Fib"))
                    boxes.add(SessionBox(ts, boxRight, shortSl, shortEntry, BoxKind.ZONE_SELL, "Short +1.5..+2.5"))
                    boxes.add(SessionBox(ts, boxRight, longEntry, longSl, BoxKind.ZONE_BUY, "Long -0.5..-1.5"))

                    plans.add(
                        ZonePlan(
                            id = "XAU-C-${ts}",
                            sessionMs = ts,
                            zone = "C",
                            startMs = ts + 60_000L,
                            endMs = sessionEndMs,
                            entryPrice = shortEntry,
                            stopPrice = shortSl,
                            initialStopPrice = shortSl,
                            targetPrice = shortTp
                        )
                    )
                    plans.add(
                        ZonePlan(
                            id = "XAU-B-${ts}",
                            sessionMs = ts,
                            zone = "B",
                            startMs = ts + 60_000L,
                            endMs = sessionEndMs,
                            entryPrice = longEntry,
                            stopPrice = longSl,
                            initialStopPrice = longSl,
                            targetPrice = longTp
                        )
                    )
                }
                continue
            }

            // Skip 13:59 bar for new entries
            if (minOfDay == 839) continue

            // Manage open trade
            val active = openTrade
            if (active != null) {
                if (h > active.highWhileOpen) active.highWhileOpen = h
                if (l < active.lowWhileOpen) active.lowWhileOpen = l

                if (active.side == Side.LONG) {
                    // Worst-case: check SL before TP
                    if (l <= active.slPrice) {
                        recordClosed(active, ts, active.slPrice, "SL")
                        openTrade = null
                        // Opposite zone stays armed for NEXT bar
                        continue
                    }
                    if (h >= active.tpPrice) {
                        recordClosed(active, ts, active.tpPrice, "TP")
                        openTrade = null
                        shortArmed = false
                        longArmed = false
                        continue
                    }
                } else {
                    if (h + spreadOz >= active.slPrice) {
                        recordClosed(active, ts, active.slPrice, "SL")
                        openTrade = null
                        // Opposite zone stays armed for NEXT bar
                        continue
                    }
                    if (l + spreadOz <= active.tpPrice) {
                        recordClosed(active, ts, active.tpPrice, "TP")
                        openTrade = null
                        shortArmed = false
                        longArmed = false
                        continue
                    }
                }
                continue
            }

            // No open trade: check armed zones
            if (!shortArmed && !longArmed) continue

            val shortTap = shortArmed && h >= shortEntry
            val longTap = longArmed && l <= longEntry

            if (!shortTap && !longTap) continue

            // If both tapped on same bar, pick the one closer to bar open
            val triggerShort = if (shortTap && longTap) {
                abs(o - shortEntry) <= abs(o - longEntry)
            } else {
                shortTap
            }

            val sizeOz = riskUsdt / refRange
            seq++
            if (triggerShort) {
                shortArmed = false
                val t = OpenTrade(
                    id = "XAU-$seq-C",
                    side = Side.SHORT,
                    entryMs = ts,
                    entryPrice = shortEntry,
                    slPrice = shortSl,
                    tpPrice = shortTp,
                    sizeOz = sizeOz,
                    highWhileOpen = h,
                    lowWhileOpen = l
                )
                // Same-bar worst-case SL/TP check
                if (h + spreadOz >= shortSl) {
                    recordClosed(t, ts, shortSl, "SL")
                } else if (l + spreadOz <= shortTp) {
                    recordClosed(t, ts, shortTp, "TP")
                    longArmed = false
                } else {
                    openTrade = t
                }
            } else {
                longArmed = false
                val fillPrice = longEntry + spreadOz
                val t = OpenTrade(
                    id = "XAU-$seq-B",
                    side = Side.LONG,
                    entryMs = ts,
                    entryPrice = fillPrice,
                    slPrice = longSl,
                    tpPrice = longTp,
                    sizeOz = sizeOz,
                    highWhileOpen = h,
                    lowWhileOpen = l
                )
                // Same-bar worst-case SL/TP check
                if (l <= longSl) {
                    recordClosed(t, ts, longSl, "SL")
                } else if (h >= longTp) {
                    recordClosed(t, ts, longTp, "TP")
                    shortArmed = false
                } else {
                    openTrade = t
                }
            }
        }

        // Preserve any open tail position
        openTrade?.let { active ->
            val signedSize = if (active.side == Side.LONG) active.sizeOz else -active.sizeOz
            rawLegs.add(
                RawTradeLeg(
                    id = active.id,
                    entryMs = active.entryMs,
                    entryPrice = active.entryPrice,
                    size = signedSize,
                    exitMs = null,
                    exitPrice = null,
                    exitId = null,
                    exitComment = null,
                    brokerPnl = null,
                    slPrice = active.slPrice,
                    tpPrice = active.tpPrice
                )
            )
        }

        onProgress(1f)
        val fromUtc = Instant.ofEpochMilli(openMs[0]).atOffset(ZoneOffset.UTC).toString()
        val toUtc = Instant.ofEpochMilli(openMs[n - 1]).atOffset(ZoneOffset.UTC).toString()

        return StrategyRunPayload(
            label = "XAUUSD 14:00 IST Fib (1:1)",
            scriptSha256 = "xau-1400-ist-fib-v1",
            fromUtc = fromUtc,
            toUtc = toUtc,
            boxes = boxes.takeLast(1200),
            plans = plans.takeLast(1200),
            rawLegs = rawLegs,
            brokerEngineDrawdown = maxDd
        )
    }
}
