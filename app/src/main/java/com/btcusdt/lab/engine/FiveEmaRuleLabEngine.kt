package com.btcusdt.lab.engine

import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.FiveEmaConfig
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.RawTradeLeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Pure 5-EMA Rule Lab Engine.
 * Runs pure user rules (no pre-trade filters, no weekends, real per-asset spread, 1M intrabar SL/TP):
 * - Short TF: 5m & 15m (5 EMA)
 * - Long TF: 30m & 60m (5 EMA)
 * Supports single-asset runs AND full multi-asset × multi-expiry sweeps with a Final Verdict.
 */
object FiveEmaRuleLabEngine {

    private val IST = ZoneId.of("Asia/Kolkata")
    private val DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(IST)

    val ALL_ASSETS: List<MarketSymbol> = listOf(
        MarketSymbol.BTCUSDT,
        MarketSymbol.XAUUSD,
        MarketSymbol.NAS100
    )

    val ALL_EXPIRIES: List<Int> = listOf(1, 2, 3, 5)

    val DEFAULT_TF_PAIRS: List<Pair<Int, Int>> = listOf(
        5 to 30,
        5 to 60,
        15 to 30,
        15 to 60
    )

    val DEFAULT_RRS: List<Double> = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0)

    enum class VerdictGoal(val label: String, val desc: String) {
        FUNDED_SAFE("Funded Safe", "Profitable + low streak + low DD (never picks 35L traps)"),
        HIGH_WR("High WR", "Highest profitable win rate (includes 0.5R–1.25R)"),
        LOW_STREAK("Low Streak", "Shortest losing streak among profitable combos"),
        BALANCED("Balanced", "OOS Profit Factor + steady WR + Recovery Factor"),
        MAX_PNL("Max P&L", "Highest net profit (PF >= 1.05)")
    }

    data class HourStat(
        val hourIst: Int,
        val trades: Int,
        val wins: Int,
        val losses: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxLossStreak: Int,
        val avgLossesPerDay: Double
    )

    data class SessionStat(
        val name: String,
        val hoursLabel: String,
        val trades: Int,
        val wins: Int,
        val losses: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxLossStreak: Int
    )

    data class WeekdayStat(
        val dayName: String,
        val trades: Int,
        val wins: Int,
        val losses: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxLossStreak: Int
    )

    data class TimeSlotVerdict(
        val slotsLabel: String,
        val hoursIncluded: List<Int>,
        val trades: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxLossStreak: Int
    )

    data class DailyCapStat(
        val cap: Int, // 0 = Unlimited
        val trades: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxDd: Double,
        val maxLossStreak: Int,
        val greenDayPct: Double,
        val avgTradesPerDay: Double
    )

    data class LossStopStat(
        val stopAfterLosses: Int, // 0 = Unlimited
        val trades: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxDd: Double,
        val maxLossStreak: Int,
        val greenDayPct: Double
    )

    data class FirstWinStat(
        val firstWinDays: Int,
        val daysWithExtraTrades: Int,
        val stopAfterWinPnl: Double,
        val continueAfterWinPnl: Double,
        val extraTradesCount: Int,
        val extraTradesPnl: Double,
        val givebackDays: Int,
        val givebackPct: Double,
        val verdict: String, // "STOP" or "CONTINUE"
        val explanation: String
    )

    data class StreakBucket(
        val label: String,
        val count: Int
    )

    data class RuleLabRow(
        val key: String, // "5/30@5.0"
        val shortTf: Int,
        val buyTf: Int,
        val rr: Double,
        val trades: Int,
        val wins: Int,
        val losses: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxDd: Double,
        val expectancyR: Double,
        val maxLossStreak: Int,
        val maxWinStreak: Int,
        val streaks6Plus: Int,
        val streaks8Plus: Int,
        val trainPf: Double,
        val valPf: Double,
        val holdoutPf: Double,
        val score: Double
    )

    data class RuleLabChatMessage(
        val id: String,
        val isUser: Boolean,
        val text: String,
        val provider: String = "",
        val timestampMs: Long = System.currentTimeMillis()
    )

    data class RuleLabDetail(
        val row: RuleLabRow,
        val hourStats: List<HourStat>,
        val sessionStats: List<SessionStat>,
        val weekdayStats: List<WeekdayStat>,
        val recommendedSlots: TimeSlotVerdict,
        val dailyCapStats: List<DailyCapStat>,
        val lossStopStats: List<LossStopStat>,
        val firstWinStat: FirstWinStat,
        val streakHistogram: List<StreakBucket>,
        val theoreticalBreakevenWr: Double,
        val probSixLossStreakPct: Double,
        val expectedMaxStreak: Int,
        val recoveryFactor: Double,
        val greenDayPct: Double,
        val avgTradesPerMonth: Double,
        val minAccountBufferUsd: Double,
        val hardRules: List<String>
    )

    data class AssetLeaderboardEntry(
        val symbol: MarketSymbol,
        val spreadPoints: Double,
        val expiry: Int,
        val shortTf: Int,
        val buyTf: Int,
        val rr: Double,
        val trades: Int,
        val wins: Int,
        val losses: Int,
        val netPnl: Double,
        val winRate: Double,
        val pf: Double,
        val maxDd: Double,
        val maxLossStreak: Int,
        val maxWinStreak: Int,
        val trainPf: Double,
        val valPf: Double,
        val holdoutPf: Double,
        val expectancyR: Double,
        val score: Double,
        val report: RuleLabReport
    )

    data class FinalVerdict(
        val goal: VerdictGoal,
        val winner: AssetLeaderboardEntry,
        val winnerDetail: RuleLabDetail,
        val assetsTested: List<MarketSymbol>,
        val expiriesTested: List<Int>,
        val totalRunsCompleted: Int,
        val totalTradesAcrossAllRuns: Long,
        val riskPerTradeUsd: Double,
        val fundedCheckLabel: String, // e.g. "SAFE: 6L × $15 = -$90 (18% of $500 DD)"
        val fundedSafe: Boolean,
        val dayStartEndSlots: String,
        val bestSessionLabel: String,
        val bestDaysLabel: String,
        val avoidDaysLabel: String,
        val goodTradesPerDay: String,
        val stopAfterConsecLosses: String,
        val firstWinRule: String,
        val leaderboard: List<AssetLeaderboardEntry>,
        val summaryBullets: List<String>
    ) {
        fun buildContextJson(): String {
            val w = winner
            val d = winnerDetail
            return JSONObject().apply {
                put("verdictType", "ALL_ASSETS_ALL_EXPIRIES")
                put("goal", goal.name)
                put("fundedCheck", fundedCheckLabel)
                put("assetsTested", JSONArray(assetsTested.map { it.symbol }))
                put("expiriesTested", JSONArray(expiriesTested))
                put("totalRunsCompleted", totalRunsCompleted)
                put("totalTradesAcrossAllRuns", totalTradesAcrossAllRuns)
                put("winner", JSONObject().apply {
                    put("ticker", w.symbol.symbol)
                    put("spreadPts", w.spreadPoints)
                    put("expiryBars", w.expiry)
                    put("tfPair", "${w.shortTf}m Short / ${w.buyTf}m Long")
                    put("bestRR", w.rr)
                    put("expectedWrPct", round2(w.winRate))
                    put("breakevenWrPct", round2(d.theoreticalBreakevenWr))
                    put("trades", w.trades)
                    put("wins", w.wins)
                    put("losses", w.losses)
                    put("netPnlUsd", round2(w.netPnl))
                    put("pf", round2(w.pf))
                    put("trainPf", round2(w.trainPf))
                    put("valPf", round2(w.valPf))
                    put("holdoutPf", round2(w.holdoutPf))
                    put("maxDdUsd", round2(w.maxDd))
                    put("recoveryFactor", round2(d.recoveryFactor))
                    put("expectancyR", round2(w.expectancyR))
                    put("maxLossStreak", w.maxLossStreak)
                    put("maxWinStreak", w.maxWinStreak)
                    put("streaks6Plus", d.row.streaks6Plus)
                    put("prob6LossPct", round2(d.probSixLossStreakPct))
                    put("minAccountBufferUsd", round2(d.minAccountBufferUsd))
                    put("greenDayPct", round2(d.greenDayPct))
                    put("avgTradesPerMonth", round2(d.avgTradesPerMonth))
                    put("dayStartEndSlotsIst", dayStartEndSlots)
                    put("bestSession", bestSessionLabel)
                    put("bestDays", bestDaysLabel)
                    put("avoidDays", avoidDaysLabel)
                    put("goodTradesPerDay", goodTradesPerDay)
                    put("stopAfterConsecLosses", stopAfterConsecLosses)
                    put("firstWinRule", firstWinRule)
                })
                put("topLeaderboard", JSONArray().apply {
                    leaderboard.take(15).forEach { e ->
                        put(JSONObject().apply {
                            put("ticker", e.symbol.symbol)
                            put("exp", e.expiry)
                            put("combo", "${e.shortTf}/${e.buyTf}m ${e.rr}R")
                            put("trades", e.trades)
                            put("wr", round2(e.winRate))
                            put("pf", round2(e.pf))
                            put("valPf", round2(e.valPf))
                            put("holdPf", round2(e.holdoutPf))
                            put("net", round2(e.netPnl))
                            put("dd", round2(e.maxDd))
                            put("maxLStrk", e.maxLossStreak)
                            put("maxWStrk", e.maxWinStreak)
                        })
                    }
                })
                put("weekdaysIst", JSONArray().apply {
                    d.weekdayStats.forEach { wd ->
                        put(JSONObject().put("day", wd.dayName).put("trades", wd.trades).put("wr", round2(wd.winRate)).put("pf", round2(wd.pf)).put("net", round2(wd.netPnl)).put("maxLStrk", wd.maxLossStreak))
                    }
                })
                put("summaryRules", JSONArray(summaryBullets))
            }.toString()
        }
    }

    data class RuleLabReport(
        val symbol: MarketSymbol,
        val spreadPoints: Double,
        val riskUsd: Double,
        val pendingExpiry: Int,
        val dateRangeLabel: String,
        val totalTradingDays: Int,
        val emaLength: Int,
        val generatedAtMs: Long,
        val matrixRows: List<RuleLabRow>,
        val bestRowKey: String,
        val detailsByKey: Map<String, RuleLabDetail>
    ) {
        fun detailFor(key: String?): RuleLabDetail? =
            detailsByKey[key] ?: detailsByKey[bestRowKey] ?: detailsByKey.values.firstOrNull()

        fun buildContextJson(selectedKey: String? = null, verdict: FinalVerdict? = null): String {
            if (verdict != null) {
                val base = JSONObject(verdict.buildContextJson())
                detailFor(selectedKey)?.let { d ->
                    base.put("selectedDetail", JSONObject().apply {
                        put("hoursIst", JSONArray().apply {
                            d.hourStats.forEach { h ->
                                put(JSONObject().put("hour", "%02d:00".format(Locale.US, h.hourIst)).put("trd", h.trades).put("wr", round2(h.winRate)).put("pf", round2(h.pf)).put("net", round2(h.netPnl)).put("strk", h.maxLossStreak))
                            }
                        })
                    })
                }
                return base.toString()
            }
            val d = detailFor(selectedKey) ?: return "{}"
            val r = d.row
            return JSONObject().apply {
                put("symbol", symbol.symbol)
                put("rules", "Pure 5-EMA, NO pre-trade filters, NO weekends, real spread, 1M intrabar SL/TP")
                put("spreadPts", spreadPoints)
                put("riskUsd", riskUsd)
                put("emaLength", emaLength)
                put("pendingExpiryBars", pendingExpiry)
                put("dateRange", dateRangeLabel)
                put("totalTradingDays", totalTradingDays)
                put("selectedCombo", JSONObject().apply {
                    put("tfPair", "${r.shortTf}m Short / ${r.buyTf}m Long")
                    put("rr", r.rr)
                    put("trades", r.trades)
                    put("wins", r.wins)
                    put("losses", r.losses)
                    put("netPnlUsd", round2(r.netPnl))
                    put("winRatePct", round2(r.winRate))
                    put("pf", round2(r.pf))
                    put("maxDdUsd", round2(r.maxDd))
                    put("recoveryFactor", round2(d.recoveryFactor))
                    put("expectancyR", round2(r.expectancyR))
                    put("maxLossStreak", r.maxLossStreak)
                    put("maxWinStreak", r.maxWinStreak)
                    put("streaks6Plus", r.streaks6Plus)
                    put("streaks8Plus", r.streaks8Plus)
                    put("trainPf", round2(r.trainPf))
                    put("valPf", round2(r.valPf))
                    put("holdoutPf", round2(r.holdoutPf))
                    put("breakevenWrPct", round2(d.theoreticalBreakevenWr))
                    put("prob6ConsecLossesPct", round2(d.probSixLossStreakPct))
                    put("expectedMaxStreak", d.expectedMaxStreak)
                    put("recommendedSlotsIst", d.recommendedSlots.slotsLabel)
                    put("greenDayPct", round2(d.greenDayPct))
                    put("avgTradesPerMonth", round2(d.avgTradesPerMonth))
                })
                put("allTfRrMatrix", JSONArray().apply {
                    matrixRows.sortedByDescending { it.score }.forEach { row ->
                        put(JSONObject().apply {
                            put("combo", "${row.shortTf}/${row.buyTf}m ${row.rr}R")
                            put("trades", row.trades)
                            put("wr", round2(row.winRate))
                            put("pf", round2(row.pf))
                            put("net", round2(row.netPnl))
                            put("dd", round2(row.maxDd))
                            put("maxLossStrk", row.maxLossStreak)
                            put("maxWinStrk", row.maxWinStreak)
                            put("valPf", round2(row.valPf))
                            put("holdPf", round2(row.holdoutPf))
                        })
                    }
                })
                put("sessionsIst", JSONArray().apply {
                    d.sessionStats.forEach { s ->
                        put(JSONObject().put("session", s.name).put("hours", s.hoursLabel).put("trades", s.trades).put("wr", round2(s.winRate)).put("pf", round2(s.pf)).put("net", round2(s.netPnl)).put("maxLossStrk", s.maxLossStreak))
                    }
                })
                put("weekdaysIst", JSONArray().apply {
                    d.weekdayStats.forEach { wd ->
                        put(JSONObject().put("day", wd.dayName).put("trades", wd.trades).put("wr", round2(wd.winRate)).put("pf", round2(wd.pf)).put("net", round2(wd.netPnl)).put("maxLossStrk", wd.maxLossStreak))
                    }
                })
                put("hoursIst", JSONArray().apply {
                    d.hourStats.forEach { h ->
                        put(JSONObject().put("hour", String.format(Locale.US, "%02d:00", h.hourIst)).put("trades", h.trades).put("wr", round2(h.winRate)).put("pf", round2(h.pf)).put("net", round2(h.netPnl)).put("maxLossStrk", h.maxLossStreak))
                    }
                })
                put("dailyCapStats", JSONArray().apply {
                    d.dailyCapStats.forEach { c ->
                        put(JSONObject().put("cap", if (c.cap == 0) "ALL" else c.cap).put("trades", c.trades).put("net", round2(c.netPnl)).put("pf", round2(c.pf)).put("dd", round2(c.maxDd)).put("maxLossStrk", c.maxLossStreak).put("greenDayPct", round2(c.greenDayPct)))
                    }
                })
                put("consecutiveLossStopStats", JSONArray().apply {
                    d.lossStopStats.forEach { l ->
                        put(JSONObject().put("stopAfter", if (l.stopAfterLosses == 0) "ALL" else l.stopAfterLosses).put("trades", l.trades).put("net", round2(l.netPnl)).put("pf", round2(l.pf)).put("dd", round2(l.maxDd)).put("maxLossStrk", l.maxLossStreak).put("greenDayPct", round2(l.greenDayPct)))
                    }
                })
                put("afterFirstWin", JSONObject().apply {
                    val f = d.firstWinStat
                    put("firstWinDays", f.firstWinDays)
                    put("stopAfterWinPnl", round2(f.stopAfterWinPnl))
                    put("continueAfterWinPnl", round2(f.continueAfterWinPnl))
                    put("extraTradesPnl", round2(f.extraTradesPnl))
                    put("givebackPct", round2(f.givebackPct))
                    put("verdict", f.verdict)
                })
                put("hardRules", JSONArray().apply { d.hardRules.forEach { put(it) } })
            }.toString()
        }
    }

    suspend fun run(
        symbol: MarketSymbol,
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        riskUsd: Double = 15.0,
        spreadPoints: Double = FiveEmaEngine.defaultSpreadFor(symbol),
        pendingExpiry: Int = 1,
        emaLength: Int = 5,
        tfPairs: List<Pair<Int, Int>> = DEFAULT_TF_PAIRS,
        rrs: List<Double> = DEFAULT_RRS,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): RuleLabReport {
        val seriesCache = HashMap<Int, FiveEmaEngine.BarSeries>()
        fun getSeries(tf: Int) = seriesCache.getOrPut(tf) { FiveEmaEngine.buildSeries(hourly, minuteArchive, tf) }
        return runWithSeriesCache(
            symbol, seriesCache, { getSeries(it) }, hourly, minuteArchive,
            riskUsd, spreadPoints, pendingExpiry, emaLength, tfPairs, rrs, onProgress
        )
    }

    /** Fast reuse variant when sweeping multiple expiries for the same asset (builds BarSeries once!). */
    suspend fun runWithSeriesCache(
        symbol: MarketSymbol,
        @Suppress("UNUSED_PARAMETER") seriesCache: HashMap<Int, FiveEmaEngine.BarSeries>,
        getSeries: (Int) -> FiveEmaEngine.BarSeries,
        hourly: List<Candle>,
        minuteArchive: PackedMinuteArchive?,
        riskUsd: Double = 15.0,
        spreadPoints: Double = FiveEmaEngine.defaultSpreadFor(symbol),
        pendingExpiry: Int = 1,
        emaLength: Int = 5,
        tfPairs: List<Pair<Int, Int>> = DEFAULT_TF_PAIRS,
        rrs: List<Double> = DEFAULT_RRS,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): RuleLabReport {
        tfPairs.forEach { (sTf, bTf) ->
            getSeries(sTf)
            getSeries(bTf)
        }

        val combos = ArrayList<Triple<Int, Int, Double>>(tfPairs.size * rrs.size)
        for ((sTf, bTf) in tfPairs) for (rr in rrs) combos.add(Triple(sTf, bTf, rr))

        val firstMs = minuteArchive?.openMs?.firstOrNull() ?: hourly.firstOrNull()?.openTimeMs ?: 0L
        val lastMs = minuteArchive?.openMs?.lastOrNull() ?: hourly.lastOrNull()?.openTimeMs ?: 0L
        val span = (lastMs - firstMs).coerceAtLeast(1L)
        val trainEnd = firstMs + (span * 0.60).toLong()
        val valEnd = firstMs + (span * 0.80).toLong()
        val dateRange = if (firstMs > 0 && lastMs > 0) {
            "${DATE_FMT.format(Instant.ofEpochMilli(firstMs))} → ${DATE_FMT.format(Instant.ofEpochMilli(lastMs))}"
        } else "All available data"

        val done = AtomicInteger(0)
        val nextIdx = AtomicInteger(0)
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

        val pairs = coroutineScope {
            (0 until workers).map {
                async(Dispatchers.Default) {
                    val out = ArrayList<Pair<RuleLabRow, RuleLabDetail>>()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val idx = nextIdx.getAndIncrement()
                        if (idx >= combos.size) break
                        val (sTf, bTf, rr) = combos[idx]
                        val cfg = FiveEmaConfig(
                            emaLength = emaLength,
                            shortTimeframeMinutes = sTf,
                            buyTimeframeMinutes = bTf,
                            longsEnabled = true,
                            shortsEnabled = true,
                            rewardRisk = rr,
                            pendingExpiry = pendingExpiry,
                            dailyMaxEntries = 0,
                            dailyMaxLosses = 0,
                            sizingMode = "Risk per trade",
                            riskPerTrade = riskUsd,
                            quantityStep = if (symbol == MarketSymbol.BTCUSDT) 0.001 else 0.01,
                            moveStopToBreakEven = false,
                            enableTrailingStop = false,
                            useIntrabar1m = true,
                            weekdaysOnly = true,
                            spreadPoints = spreadPoints,
                            sessionFilter = "ALL",
                            maxSpreadPctOfRisk = 0.0,
                            minAtrMult = 0.0,
                            maxAtrMult = 0.0,
                            useHtfTrend = false,
                            minEmaGapAtr = 0.0,
                            minBodyPct = 0.0,
                            minVolMult = 0.0,
                            slCushionR = 0.0,
                            tpTrimR = 0.0,
                            beOverrideMode = "NONE",
                            slReentryCandles = 0
                        )
                        val legs = FiveEmaEngine.simulateOnSeries(
                            shortBars = getSeries(sTf),
                            buyBars = getSeries(bTf),
                            cfg = cfg,
                            minuteArchive = minuteArchive,
                            htfBars = null
                        ).filter { it.exitMs != null && it.brokerPnl != null }
                        val detail = analyzeTrades(sTf, bTf, rr, riskUsd, spreadPoints, legs, trainEnd, valEnd)
                        out.add(detail.row to detail)
                        val finished = done.incrementAndGet()
                        onProgress(
                            finished.toFloat() / combos.size.coerceAtLeast(1),
                            "${symbol.symbol} exp${pendingExpiry}b • $finished/${combos.size}: ${sTf}/${bTf}m ${rr}R"
                        )
                    }
                    out
                }
            }.awaitAll().flatten()
        }

        val sortedRows = pairs.map { it.first }.sortedByDescending { it.score }
        val detailsMap = pairs.associate { it.first.key to it.second }
        val bestKey = sortedRows.firstOrNull()?.key ?: ""
        val weekdayDaysCount = ((span / 86_400_000L) * 5L / 7L).toInt().coerceAtLeast(1)

        return RuleLabReport(
            symbol = symbol,
            spreadPoints = spreadPoints,
            riskUsd = riskUsd,
            pendingExpiry = pendingExpiry,
            dateRangeLabel = dateRange,
            totalTradingDays = weekdayDaysCount,
            emaLength = emaLength,
            generatedAtMs = System.currentTimeMillis(),
            matrixRows = sortedRows,
            bestRowKey = bestKey,
            detailsByKey = detailsMap
        )
    }

    /** Score an entry specifically for the chosen objective (uncapped streak penalties for funded accounts!). */
    fun scoreEntry(e: AssetLeaderboardEntry, goal: VerdictGoal): Double {
        if (e.trades < 30) return -1e9
        val profitable = e.pf >= 1.0 && e.netPnl > 0.0
        val oosPf = if (e.valPf > 0.0 && e.holdoutPf > 0.0) (e.pf * 0.35 + e.valPf * 0.35 + e.holdoutPf * 0.30) else e.pf
        return when (goal) {
            VerdictGoal.FUNDED_SAFE -> {
                if (!profitable) return -1000.0 + e.pf
                val oosBonus = if (e.valPf >= 1.0 && e.holdoutPf >= 1.0) 3.0 else 0.0
                val streakPen = if (e.maxLossStreak <= 8) e.maxLossStreak * 0.08 else (0.64 + (e.maxLossStreak - 8) * 0.45)
                val wrBonus = (e.winRate / 100.0) * 1.6
                val ddPen = ((e.maxDd / maxOf(1.0, e.trades * 0.01 + 100.0)) * 0.02).coerceAtMost(2.5)
                (oosPf * 2.0 + wrBonus + oosBonus - streakPen - ddPen)
            }
            VerdictGoal.HIGH_WR -> {
                if (e.pf < 1.02 || e.netPnl <= 0.0) return -1000.0 + e.winRate * 0.01
                val streakPen = if (e.maxLossStreak > 12) (e.maxLossStreak - 12) * 1.5 else 0.0
                e.winRate + (e.pf - 1.0) * 8.0 - streakPen
            }
            VerdictGoal.LOW_STREAK -> {
                if (!profitable) return -1000.0 - e.maxLossStreak
                val wrTie = e.winRate * 0.02
                val pfTie = (e.pf - 1.0).coerceAtLeast(0.0) * 2.0
                -(e.maxLossStreak * 2.0) + wrTie + pfTie
            }
            VerdictGoal.BALANCED -> {
                if (!profitable) return -1000.0 + e.pf
                val streakPen = if (e.maxLossStreak <= 10) e.maxLossStreak * 0.04 else (0.4 + (e.maxLossStreak - 10) * 0.25)
                (oosPf * 1.8 + (e.winRate / 100.0) * 0.8 + if (e.valPf >= 1.0 && e.holdoutPf >= 1.0) 1.0 else 0.0) - streakPen
            }
            VerdictGoal.MAX_PNL -> {
                if (e.pf < 1.05) return -1000.0 + e.netPnl * 0.0001
                e.netPnl
            }
        }
    }

    /** Combine reports from all assets × all expiries into a single Final Verdict ranked by [goal]. */
    fun buildFinalVerdict(
        reports: List<RuleLabReport>,
        riskPerTradeUsd: Double,
        goal: VerdictGoal = VerdictGoal.FUNDED_SAFE,
        accountMaxDdUsd: Double = 500.0 // 10% of $5,000 funded account
    ): FinalVerdict {
        val entries = ArrayList<AssetLeaderboardEntry>()
        var totalRuns = 0
        var totalTrades = 0L
        for (rep in reports) {
            totalRuns += rep.matrixRows.size
            for (r in rep.matrixRows) {
                totalTrades += r.trades.toLong()
                val raw = AssetLeaderboardEntry(
                    symbol = rep.symbol,
                    spreadPoints = rep.spreadPoints,
                    expiry = rep.pendingExpiry,
                    shortTf = r.shortTf,
                    buyTf = r.buyTf,
                    rr = r.rr,
                    trades = r.trades,
                    wins = r.wins,
                    losses = r.losses,
                    netPnl = r.netPnl,
                    winRate = r.winRate,
                    pf = r.pf,
                    maxDd = r.maxDd,
                    maxLossStreak = r.maxLossStreak,
                    maxWinStreak = r.maxWinStreak,
                    trainPf = r.trainPf,
                    valPf = r.valPf,
                    holdoutPf = r.holdoutPf,
                    expectancyR = r.expectancyR,
                    score = r.score,
                    report = rep
                )
                entries.add(raw.copy(score = scoreEntry(raw, goal)))
            }
        }
        val ranked = entries.sortedByDescending { it.score }
        val winner = ranked.first()
        val detail = winner.report.detailFor("${winner.shortTf}/${winner.buyTf}@${winner.rr}")
            ?: winner.report.detailFor(winner.report.bestRowKey)!!

        val worstStreakLossUsd = winner.maxLossStreak * riskPerTradeUsd
        val ddPctOfFunded = (maxOf(winner.maxDd, worstStreakLossUsd) / accountMaxDdUsd.coerceAtLeast(1.0)) * 100.0
        val fundedSafe = winner.maxLossStreak <= 10 && winner.maxDd < accountMaxDdUsd && worstStreakLossUsd < accountMaxDdUsd
        val fundedStatus = when {
            maxOf(winner.maxDd, worstStreakLossUsd) >= accountMaxDdUsd -> "BLOW RISK"
            winner.maxLossStreak <= 8 && ddPctOfFunded <= 65.0 -> "SAFE"
            else -> "CAUTION"
        }
        val fundedCheckLabel = "$fundedStatus: ${winner.maxLossStreak}L × \$${"%.0f".format(riskPerTradeUsd)} = -\$${"%.0f".format(worstStreakLossUsd)} (${"%.0f".format(ddPctOfFunded)}% of \$${"%.0f".format(accountMaxDdUsd)} DD)"

        val bestSess = detail.sessionStats.filter { it.name != "All 24h" && it.trades >= 20 }.maxByOrNull { it.pf }
        val sortedDays = detail.weekdayStats.filter { it.trades >= 10 }.sortedByDescending { it.pf }
        val bestDays = sortedDays.filter { it.pf >= 1.0 }.take(3).joinToString(", ") { "${it.dayName} (PF ${"%.2f".format(it.pf)})" }
            .ifBlank { sortedDays.take(2).joinToString(", ") { "${it.dayName} (PF ${"%.2f".format(it.pf)})" }.ifBlank { "All weekdays" } }
        val avoidDays = sortedDays.filter { it.pf < 0.95 }.takeLast(2).joinToString(", ") { "${it.dayName} (PF ${"%.2f".format(it.pf)})" }
            .ifBlank { "None strongly negative" }

        val bestCap = detail.dailyCapStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
        val goodCapLabel = bestCap?.let {
            if (it.cap == 0) "No cap (PF ${"%.2f".format(it.pf)}, DD ${fmtUsd(it.maxDd)})"
            else "${it.cap} trades/day (PF ${"%.2f".format(it.pf)}, DD ${fmtUsd(it.maxDd)}, Strk ${it.maxLossStreak}L)"
        } ?: "3 trades/day"

        val bestLossStop = detail.lossStopStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
        val stopLossLabel = bestLossStop?.let {
            if (it.stopAfterLosses == 0) "No hard stop (PF ${"%.2f".format(it.pf)})"
            else "Stop after ${it.stopAfterLosses} back-to-back losses/day (PF ${"%.2f".format(it.pf)}, DD ${fmtUsd(it.maxDd)})"
        } ?: "Stop after 2 back-to-back losses"

        val fw = detail.firstWinStat
        val fwLabel = "${fw.verdict} (${if (fw.verdict == "STOP") "saved ${fmtUsd(-fw.extraTradesPnl)}" else "added ${fmtUsd(fw.extraTradesPnl)}"}, ${"%.0f".format(fw.givebackPct)}% giveback)"

        val slotsStr = detail.recommendedSlots.slotsLabel
        val sessStr = bestSess?.let { "${it.name} (${it.hoursLabel}, PF ${"%.2f".format(it.pf)})" } ?: "All 24h"

        val bullets = buildList {
            add("Ticker to pick: ${winner.symbol.symbol} (spread ${winner.spreadPoints} pts) • Expiry ${winner.expiry} bar(s) • Short ${winner.shortTf}m / Long ${winner.buyTf}m (5 EMA).")
            add("Best RR to aim for: 1:${winner.rr} (PF ${"%.2f".format(winner.pf)}, Val ${"%.2f".format(winner.valPf)}, Hold ${"%.2f".format(winner.holdoutPf)}, Expectancy ${"%+.2f".format(winner.expectancyR)}R).")
            add("Expected WR: ${"%.1f".format(winner.winRate)}% (breakeven ${"%.1f".format(detail.theoreticalBreakevenWr)}%) across ${winner.trades} trades (${winner.wins}W / ${winner.losses}L).")
            add("Trading slots (IST): $slotsStr (Best single session: $sessStr).")
            add("Best days: $bestDays • Avoid: $avoidDays.")
            add("Daily limits: $goodCapLabel • $stopLossLabel.")
            add("1st trade win rule: $fwLabel.")
            add("Streaks: Max ${winner.maxLossStreak} losses / Max ${winner.maxWinStreak} wins (${detail.row.streaks6Plus} streaks of 6+L, ${"%.1f".format(detail.probSixLossStreakPct)}% chance after any win).")
            add("Risk buffer: Min ${fmtUsd(detail.minAccountBufferUsd)} at \$${"%.0f".format(riskPerTradeUsd)}/trade • Recovery Factor ${"%.2f".format(detail.recoveryFactor)} • Green days ${"%.0f".format(detail.greenDayPct)}%.")
        }

        return FinalVerdict(
            goal = goal,
            winner = winner,
            winnerDetail = detail,
            assetsTested = reports.map { it.symbol }.distinct(),
            expiriesTested = reports.map { it.pendingExpiry }.distinct().sorted(),
            totalRunsCompleted = totalRuns,
            totalTradesAcrossAllRuns = totalTrades,
            riskPerTradeUsd = riskPerTradeUsd,
            fundedCheckLabel = fundedCheckLabel,
            fundedSafe = fundedSafe,
            dayStartEndSlots = slotsStr,
            bestSessionLabel = sessStr,
            bestDaysLabel = bestDays,
            avoidDaysLabel = avoidDays,
            goodTradesPerDay = goodCapLabel,
            stopAfterConsecLosses = stopLossLabel,
            firstWinRule = fwLabel,
            leaderboard = ranked,
            summaryBullets = bullets
        )
    }

    /** Pure deterministic analyzer for any completed trade list (easy to unit test!). */
    fun analyzeTrades(
        shortTf: Int,
        buyTf: Int,
        rr: Double,
        riskUsd: Double,
        spreadPoints: Double,
        rawLegs: List<RawTradeLeg>,
        trainEnd: Long = Long.MAX_VALUE,
        valEnd: Long = Long.MAX_VALUE
    ): RuleLabDetail {
        val legs = rawLegs.filter { it.exitMs != null && it.brokerPnl != null }.sortedBy { it.entryMs }
        val key = "$shortTf/$buyTf@$rr"

        var wins = 0; var losses = 0; var net = 0.0; var grossWin = 0.0; var grossLoss = 0.0
        var peak = 0.0; var dd = 0.0
        var curLossStreak = 0; var maxLossStreak = 0
        var curWinStreak = 0; var maxWinStreak = 0
        val lossStreaks = ArrayList<Int>()

        var trWin = 0.0; var trLoss = 0.0
        var vlWin = 0.0; var vlLoss = 0.0
        var hdWin = 0.0; var hdLoss = 0.0

        for (t in legs) {
            val pnl = t.brokerPnl ?: 0.0
            net += pnl
            if (net > peak) peak = net
            val curDd = peak - net
            if (curDd > dd) dd = curDd
            if (pnl > 0.0) {
                wins++; grossWin += pnl
                if (curLossStreak > 0) { lossStreaks.add(curLossStreak); curLossStreak = 0 }
                curWinStreak++; if (curWinStreak > maxWinStreak) maxWinStreak = curWinStreak
            } else {
                losses++; grossLoss += abs(pnl)
                if (curWinStreak > 0) curWinStreak = 0
                curLossStreak++; if (curLossStreak > maxLossStreak) maxLossStreak = curLossStreak
            }
            when {
                t.entryMs < trainEnd -> if (pnl > 0.0) trWin += pnl else trLoss += abs(pnl)
                t.entryMs < valEnd -> if (pnl > 0.0) vlWin += pnl else vlLoss += abs(pnl)
                else -> if (pnl > 0.0) hdWin += pnl else hdLoss += abs(pnl)
            }
        }
        if (curLossStreak > 0) lossStreaks.add(curLossStreak)

        val trades = legs.size
        val wr = if (trades > 0) wins * 100.0 / trades else 0.0
        val pf = calcPf(grossWin, grossLoss)
        val trainPf = calcPf(trWin, trLoss)
        val valPf = calcPf(vlWin, vlLoss)
        val holdPf = calcPf(hdWin, hdLoss)
        val expR = if (trades > 0 && riskUsd > 0.0) (net / trades) / riskUsd else 0.0
        val s6 = lossStreaks.count { it >= 6 }
        val s8 = lossStreaks.count { it >= 8 }

        val score = if (trades < 30 || pf < 1.0 || net <= 0.0) -1000.0 + pf else {
            val oosPf = if (valPf > 0.0 && holdPf > 0.0) (pf * 0.35 + valPf * 0.35 + holdPf * 0.30) else pf
            val oosBonus = if (valPf >= 1.0 && holdPf >= 1.0) 1.5 else 0.0
            val streakPenalty = if (maxLossStreak <= 8) maxLossStreak * 0.06 else (0.48 + (maxLossStreak - 8) * 0.35)
            val wrBonus = (wr / 100.0) * 1.2
            (oosPf * 2.0 + wrBonus + oosBonus - streakPenalty)
        }

        val row = RuleLabRow(
            key = key, shortTf = shortTf, buyTf = buyTf, rr = rr,
            trades = trades, wins = wins, losses = losses, netPnl = net,
            winRate = wr, pf = pf, maxDd = dd, expectancyR = expR,
            maxLossStreak = maxLossStreak, maxWinStreak = maxWinStreak,
            streaks6Plus = s6, streaks8Plus = s8,
            trainPf = trainPf, valPf = valPf, holdoutPf = holdPf, score = score
        )

        // 1. Hourly, Session, Weekday Stats (IST)
        val byHour = (0..23).map { h ->
            buildHourStat(h, legs.filter { istHour(it.entryMs) == h })
        }
        val recommendedSlots = buildRecommendedSlots(byHour, legs)

        val sessionDefs = listOf(
            Triple("Asia", "05–12 IST", 5..11),
            Triple("London", "12–17 IST", 12..16),
            Triple("LDN + NY", "17–22 IST", 17..21),
            Triple("NY Late", "22–05 IST", listOf(22, 23, 0, 1, 2, 3, 4)),
            Triple("LDN+NY Full", "12–22 IST", 12..21),
            Triple("All 24h", "00–24 IST", 0..23)
        )
        val sessions = sessionDefs.map { (name, lbl, hrs) ->
            val hSet = hrs.toSet()
            val ss = legs.filter { istHour(it.entryMs) in hSet }
            val m = basicStats(ss)
            SessionStat(name, lbl, ss.size, m.wins, m.losses, m.net, m.wr, m.pf, m.maxLossStreak)
        }

        val dayOrder = listOf(
            DayOfWeek.MONDAY to "Mon",
            DayOfWeek.TUESDAY to "Tue",
            DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu",
            DayOfWeek.FRIDAY to "Fri"
        )
        val weekdayStats = dayOrder.map { (dow, label) ->
            val ds = legs.filter { Instant.ofEpochMilli(it.entryMs).atZone(IST).dayOfWeek == dow }
            val m = basicStats(ds)
            WeekdayStat(label, ds.size, m.wins, m.losses, m.net, m.wr, m.pf, m.maxLossStreak)
        }

        val byDay = legs.groupBy { istDay(it.entryMs) }.toSortedMap()
        val totalDaysActive = byDay.size.coerceAtLeast(1)
        val allGreenDays = byDay.count { (_, list) -> list.sumOf { it.brokerPnl ?: 0.0 } > 0.0 }
        val greenDayPct = allGreenDays * 100.0 / totalDaysActive
        val spanMonths = if (legs.size >= 2) {
            ((legs.last().entryMs - legs.first().entryMs) / (30.44 * 86_400_000.0)).coerceAtLeast(1.0)
        } else 1.0
        val avgTradesPerMonth = trades / spanMonths
        val recoveryFactor = if (dd > 0.0) net / dd else if (net > 0.0) 9.99 else 0.0
        val minBuffer = maxOf(dd * 1.5, riskUsd * maxLossStreak * 1.2)

        // 2. Daily Trade Cap Replay
        val capStats = listOf(1, 2, 3, 4, 5, 6, 8, 0).map { cap ->
            val filtered = ArrayList<RawTradeLeg>(legs.size)
            var greenDays = 0
            for ((_, dayList) in byDay) {
                val slice = if (cap == 0) dayList else dayList.take(cap)
                filtered.addAll(slice)
                if (slice.sumOf { it.brokerPnl ?: 0.0 } > 0.0) greenDays++
            }
            val m = basicStats(filtered)
            DailyCapStat(
                cap = cap, trades = filtered.size, netPnl = m.net,
                winRate = m.wr, pf = m.pf, maxDd = m.dd, maxLossStreak = m.maxLossStreak,
                greenDayPct = greenDays * 100.0 / totalDaysActive,
                avgTradesPerDay = filtered.size.toDouble() / totalDaysActive
            )
        }

        // 3. Consecutive Losses Per Day Stop Replay
        val lossStopStats = listOf(1, 2, 3, 4, 5, 0).map { maxConsec ->
            val filtered = ArrayList<RawTradeLeg>(legs.size)
            var greenDays = 0
            for ((_, dayList) in byDay) {
                var dayConsecLoss = 0
                var dayNet = 0.0
                for (t in dayList) {
                    if (maxConsec > 0 && dayConsecLoss >= maxConsec) break
                    filtered.add(t)
                    val pnl = t.brokerPnl ?: 0.0
                    dayNet += pnl
                    if (pnl <= 0.0) dayConsecLoss++ else dayConsecLoss = 0
                }
                if (dayNet > 0.0) greenDays++
            }
            val m = basicStats(filtered)
            LossStopStat(
                stopAfterLosses = maxConsec, trades = filtered.size, netPnl = m.net,
                winRate = m.wr, pf = m.pf, maxDd = m.dd, maxLossStreak = m.maxLossStreak,
                greenDayPct = greenDays * 100.0 / totalDaysActive
            )
        }

        // 4. After 1st Trade Wins -> Stop vs Continue
        var firstWinDays = 0; var daysWithExtra = 0; var stopPnl = 0.0; var contPnl = 0.0
        var extraCount = 0; var extraPnl = 0.0; var givebackDays = 0
        for ((_, dayList) in byDay) {
            val first = dayList.firstOrNull() ?: continue
            val firstPnl = first.brokerPnl ?: 0.0
            if (firstPnl > 0.0) {
                firstWinDays++
                stopPnl += firstPnl
                val rest = dayList.drop(1)
                val restPnl = rest.sumOf { it.brokerPnl ?: 0.0 }
                contPnl += firstPnl + restPnl
                if (rest.isNotEmpty()) {
                    daysWithExtra++
                    extraCount += rest.size
                    extraPnl += restPnl
                    if (restPnl < 0.0) givebackDays++
                }
            }
        }
        val givebackPct = if (daysWithExtra > 0) givebackDays * 100.0 / daysWithExtra else 0.0
        val fwVerdict = if (daysWithExtra >= 10 && extraPnl < 0.0) "STOP" else "CONTINUE"
        val fwExpl = if (firstWinDays == 0) {
            "No first-trade wins recorded in this sample."
        } else if (fwVerdict == "STOP") {
            "Stopping after Trade #1 win saved ${fmtUsd(-extraPnl)} across $daysWithExtra days (${"%.0f".format(givebackPct)}% of days gave back profit on follow-up trades)."
        } else {
            "Follow-up trades after Trade #1 win added ${fmtUsd(extraPnl)} ($extraCount trades, ${"%.0f".format(givebackPct)}% gave back some profit)."
        }
        val firstWinStat = FirstWinStat(
            firstWinDays, daysWithExtra, stopPnl, contPnl, extraCount, extraPnl,
            givebackDays, givebackPct, fwVerdict, fwExpl
        )

        val buckets = listOf(
            StreakBucket("1", lossStreaks.count { it == 1 }),
            StreakBucket("2", lossStreaks.count { it == 2 }),
            StreakBucket("3", lossStreaks.count { it == 3 }),
            StreakBucket("4", lossStreaks.count { it == 4 }),
            StreakBucket("5", lossStreaks.count { it == 5 }),
            StreakBucket("6–7", lossStreaks.count { it in 6..7 }),
            StreakBucket("8–9", lossStreaks.count { it in 8..9 }),
            StreakBucket("10+", lossStreaks.count { it >= 10 })
        )

        val beWr = 100.0 / (1.0 + rr)
        val lossProb = (1.0 - (wr / 100.0)).coerceIn(0.01, 0.99)
        val p6 = lossProb.pow(6.0) * 100.0
        val expectedMax = if (trades > 1 && lossProb < 0.999) {
            (ln(trades * (1.0 - lossProb)) / (-ln(lossProb))).toInt().coerceAtLeast(1)
        } else maxLossStreak

        val bestSess = sessions.filter { it.name != "All 24h" && it.trades >= 20 }.maxByOrNull { it.pf }
        val worstHr = byHour.filter { it.trades >= 15 }.minByOrNull { it.pf }
        val bestCap = capStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
        val bestLossStop = lossStopStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
        val bestDay = weekdayStats.filter { it.trades >= 10 }.maxByOrNull { it.pf }
        val rules = buildList {
            add("At 1:${rr} RR (breakeven WR ${"%.1f".format(beWr)}%), current WR is ${"%.1f".format(wr)}%. A 6-loss streak happens on ${"%.1f".format(p6)}% of streak starts — expected worst ~$expectedMax losses. Never double lot size.")
            add("Trade slots (IST): ${recommendedSlots.slotsLabel} (PF ${"%.2f".format(recommendedSlots.pf)}, WR ${"%.1f".format(recommendedSlots.winRate)}%).")
            bestSess?.let { add("Best session: ${it.name} (${it.hoursLabel}) — PF ${"%.2f".format(it.pf)}, Net ${fmtUsd(it.netPnl)}, Max Strk ${it.maxLossStreak}L.") }
            bestDay?.let { add("Best weekday: ${it.dayName} (PF ${"%.2f".format(it.pf)}, WR ${"%.1f".format(it.winRate)}%, Net ${fmtUsd(it.netPnl)}).") }
            worstHr?.let { add("Avoid weak hour: %02d:00 IST — PF %.2f, Net %s, Max Strk %dL.".format(Locale.US, it.hourIst, it.pf, fmtUsd(it.netPnl), it.maxLossStreak)) }
            bestCap?.let { add("Daily trade cap: ${if (it.cap == 0) "No cap" else "${it.cap} trades/day"} gave best PF (${"%.2f".format(it.pf)}, DD ${fmtUsd(it.maxDd)}).") }
            bestLossStop?.let { add("Daily loss stop: ${if (it.stopAfterLosses == 0) "No stop" else "Stop after ${it.stopAfterLosses} consec. losses"} gave best PF (${"%.2f".format(it.pf)}, DD ${fmtUsd(it.maxDd)}).") }
            add("After Trade #1 win: $fwVerdict — $fwExpl")
            add("Keep fixed risk (\$${"%.0f".format(riskUsd)}/trade) and spread (${spreadPoints} pts). Min account buffer: ${fmtUsd(minBuffer)}.")
        }

        return RuleLabDetail(
            row = row, hourStats = byHour, sessionStats = sessions,
            weekdayStats = weekdayStats, recommendedSlots = recommendedSlots,
            dailyCapStats = capStats, lossStopStats = lossStopStats,
            firstWinStat = firstWinStat, streakHistogram = buckets,
            theoreticalBreakevenWr = beWr, probSixLossStreakPct = p6,
            expectedMaxStreak = expectedMax, recoveryFactor = recoveryFactor,
            greenDayPct = greenDayPct, avgTradesPerMonth = avgTradesPerMonth,
            minAccountBufferUsd = minBuffer, hardRules = rules
        )
    }

    private fun buildRecommendedSlots(byHour: List<HourStat>, legs: List<RawTradeLeg>): TimeSlotVerdict {
        val goodHours = byHour.filter { it.trades >= 10 && it.pf >= 1.05 }.map { it.hourIst }.sorted()
        val picked = if (goodHours.isNotEmpty()) goodHours else {
            byHour.filter { it.trades >= 5 }.sortedByDescending { it.pf }.take(6).map { it.hourIst }.sorted()
        }
        if (picked.isEmpty()) {
            val m = basicStats(legs)
            return TimeSlotVerdict("00:00–24:00 IST", (0..23).toList(), legs.size, m.net, m.wr, m.pf, m.maxLossStreak)
        }
        // Merge contiguous hours into slots e.g. [12,13,14,18,19] -> "12:00–15:00 & 18:00–20:00 IST"
        val ranges = ArrayList<String>()
        var start = picked[0]
        var end = picked[0]
        for (i in 1 until picked.size) {
            if (picked[i] == end + 1) {
                end = picked[i]
            } else {
                ranges.add("%02d:00–%02d:00".format(Locale.US, start, (end + 1) % 24))
                start = picked[i]; end = picked[i]
            }
        }
        ranges.add("%02d:00–%02d:00".format(Locale.US, start, (end + 1) % 24))
        val hSet = picked.toSet()
        val filtered = legs.filter { istHour(it.entryMs) in hSet }
        val m = basicStats(filtered)
        return TimeSlotVerdict(ranges.joinToString(" & ") + " IST", picked, filtered.size, m.net, m.wr, m.pf, m.maxLossStreak)
    }

    /** Instant deterministic Q&A fallback grounded 100% in the Rule Lab report / Final Verdict. */
    fun answerQuestion(
        report: RuleLabReport,
        selectedKey: String?,
        rawQuestion: String,
        verdict: FinalVerdict? = null
    ): String {
        val d = report.detailFor(selectedKey) ?: return "Run the Rule Lab matrix first so I have real backtest stats to analyze."
        val r = d.row
        val q = rawQuestion.lowercase(Locale.US)

        return when {
            verdict != null && (q.contains("verdict") || q.contains("ticker") || q.contains("asset") || q.contains("which pair") || q.contains("expiry") || q.contains("all rule") || q.contains("pick")) -> {
                buildString {
                    appendLine("FINAL VERDICT (${verdict.totalRunsCompleted} runs • ${verdict.totalTradesAcrossAllRuns} trades):")
                    verdict.summaryBullets.forEachIndexed { idx, b -> appendLine("${idx + 1}. $b") }
                    appendLine("\nTop 5 Across All Assets × Expiries:")
                    verdict.leaderboard.take(5).forEachIndexed { i, e ->
                        appendLine("${i + 1}. ${e.symbol.symbol} exp${e.expiry}b ${e.shortTf}/${e.buyTf}m @ ${e.rr}R: PF ${"%.2f".format(e.pf)} | WR ${"%.1f".format(e.winRate)}% | ${fmtUsd(e.netPnl)} | Strk ${e.maxLossStreak}L")
                    }
                }.trim()
            }
            q.contains("day") && (q.contains("week") || q.contains("mon") || q.contains("tue") || q.contains("wed") || q.contains("thu") || q.contains("fri") || q.contains("best")) -> {
                buildString {
                    appendLine("Best Days of the Week (IST, ${r.shortTf}/${r.buyTf}m @ ${r.rr}R):")
                    d.weekdayStats.sortedByDescending { it.pf }.forEach {
                        appendLine("• ${it.dayName}: PF ${"%.2f".format(it.pf)} | WR ${"%.1f".format(it.winRate)}% | ${fmtUsd(it.netPnl)} | ${it.trades} trd | Strk ${it.maxLossStreak}L")
                    }
                }.trim()
            }
            q.contains("slot") || q.contains("start") || q.contains("hour") || q.contains("time") || q.contains("session") || q.contains("when") -> {
                val topSess = d.sessionStats.filter { it.name != "All 24h" }.sortedByDescending { it.pf }
                val topHrs = d.hourStats.filter { it.trades >= 10 }.sortedByDescending { it.pf }.take(5)
                val badHrs = d.hourStats.filter { it.trades >= 10 }.sortedBy { it.pf }.take(5)
                buildString {
                    appendLine("Recommended Trading Slots (IST): ${d.recommendedSlots.slotsLabel}")
                    appendLine("• Combined: PF ${"%.2f".format(d.recommendedSlots.pf)} | WR ${"%.1f".format(d.recommendedSlots.winRate)}% | ${fmtUsd(d.recommendedSlots.netPnl)} | Strk ${d.recommendedSlots.maxLossStreak}L")
                    appendLine("\nSessions:")
                    topSess.forEach { appendLine("• ${it.name} (${it.hoursLabel}): PF ${"%.2f".format(it.pf)} | WR ${"%.1f".format(it.winRate)}% | ${fmtUsd(it.netPnl)}") }
                    appendLine("\nTop 5 Hours (IST):")
                    topHrs.forEach { appendLine("• %02d:00: PF %.2f | WR %.1f%% | %s".format(Locale.US, it.hourIst, it.pf, it.winRate, fmtUsd(it.netPnl))) }
                    appendLine("\nWorst 5 Hours (Skip):")
                    badHrs.forEach { appendLine("• %02d:00: PF %.2f | WR %.1f%% | %s".format(Locale.US, it.hourIst, it.pf, it.winRate, fmtUsd(it.netPnl))) }
                }.trim()
            }
            q.contains("how many trade") || q.contains("trades a day") || q.contains("cap") || q.contains("per day") -> {
                buildString {
                    val best = d.dailyCapStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
                    appendLine("Daily Trade Cap Test (${r.shortTf}/${r.buyTf}m @ ${r.rr}R):")
                    d.dailyCapStats.forEach {
                        val lbl = if (it.cap == 0) "No cap" else "${it.cap}/day"
                        val mark = if (it.cap == best?.cap) " ★" else ""
                        appendLine("• $lbl$mark: PF ${"%.2f".format(it.pf)} | ${fmtUsd(it.netPnl)} | DD ${fmtUsd(it.maxDd)} | Strk ${it.maxLossStreak} | Green ${"%.0f".format(it.greenDayPct)}%")
                    }
                }.trim()
            }
            (q.contains("back to back") || q.contains("consecutive") || q.contains("daily loss")) && (q.contains("stop") || q.contains("limit") || q.contains("how many")) -> {
                buildString {
                    val best = d.lossStopStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }
                    appendLine("Daily Back-to-Back Loss Stop (${r.shortTf}/${r.buyTf}m @ ${r.rr}R):")
                    d.lossStopStats.forEach {
                        val lbl = if (it.stopAfterLosses == 0) "Never stop" else "Stop @ ${it.stopAfterLosses}L"
                        val mark = if (it.stopAfterLosses == best?.stopAfterLosses) " ★" else ""
                        appendLine("• $lbl$mark: PF ${"%.2f".format(it.pf)} | ${fmtUsd(it.netPnl)} | DD ${fmtUsd(it.maxDd)} | Max Strk ${it.maxLossStreak}")
                    }
                }.trim()
            }
            q.contains("1st") || q.contains("first") || q.contains("5r win") || q.contains("after a win") || q.contains("after win") -> {
                val f = d.firstWinStat
                buildString {
                    appendLine("After Trade #1 Wins — Verdict: ${f.verdict}")
                    appendLine("• First-win days: ${f.firstWinDays} (${f.daysWithExtraTrades} had follow-up trades)")
                    appendLine("• Stop after 1st win: ${fmtUsd(f.stopAfterWinPnl)}")
                    appendLine("• Continue trading: ${fmtUsd(f.continueAfterWinPnl)} (extra ${f.extraTradesCount} trades: ${fmtUsd(f.extraTradesPnl)})")
                    appendLine("• Days that gave back profit: ${f.givebackDays} (${"%.0f".format(f.givebackPct)}%)")
                    appendLine(f.explanation)
                }.trim()
            }
            q.contains("rr") || q.contains("r:r") || q.contains("ratio") || q.contains("target") || q.contains("best") -> {
                buildString {
                    appendLine("Top 8 TF × RR Combos (${report.symbol.symbol}, exp${report.pendingExpiry}b, spread ${report.spreadPoints}):")
                    report.matrixRows.take(8).forEachIndexed { idx, row ->
                        appendLine("${idx + 1}. ${row.shortTf}/${row.buyTf}m @ ${row.rr}R: PF ${"%.2f".format(row.pf)} (Val ${"%.2f".format(row.valPf)} / Hold ${"%.2f".format(row.holdoutPf)}) | WR ${"%.1f".format(row.winRate)}% | ${fmtUsd(row.netPnl)} | Strk ${row.maxLossStreak}")
                    }
                }.trim()
            }
            q.contains("streak") || q.contains("loop") || q.contains("lose") || q.contains("loss") || q.contains("back to back") || q.contains("overcome") -> {
                buildString {
                    appendLine("Why the 1:${r.rr} Win → Losing Streak Loop Happens:")
                    appendLine("• Breakeven WR at 1:${r.rr} is ${"%.1f".format(d.theoreticalBreakevenWr)}%. Actual WR is ${"%.1f".format(r.winRate)}%.")
                    appendLine("• Probability of 6+ losses in a row from any win: ${"%.1f".format(d.probSixLossStreakPct)}%.")
                    appendLine("• Observed: ${r.streaks6Plus} streaks of 6+, ${r.streaks8Plus} streaks of 8+, worst = ${r.maxLossStreak}L / best win streak = ${r.maxWinStreak}W (expected ~${d.expectedMaxStreak}L).")
                    appendLine("\nStreak Histogram:")
                    d.streakHistogram.forEach { appendLine("• ${it.label} losses: ${it.count}x") }
                }.trim()
            }
            q.contains("rule") || q.contains("never") || q.contains("remember") || q.contains("summary") -> {
                buildString {
                    appendLine("Hard Rules for ${report.symbol.symbol} (${r.shortTf}/${r.buyTf}m @ ${r.rr}R):")
                    d.hardRules.forEachIndexed { idx, rule -> appendLine("${idx + 1}. $rule") }
                }.trim()
            }
            else -> {
                if (verdict != null) {
                    buildString {
                        appendLine("FINAL VERDICT SUMMARY:")
                        verdict.summaryBullets.forEachIndexed { i, b -> appendLine("${i + 1}. $b") }
                    }.trim()
                } else {
                    buildString {
                        appendLine("${report.symbol.symbol} Pure 5-EMA Summary (${r.shortTf}/${r.buyTf}m @ ${r.rr}R, Exp ${report.pendingExpiry}b):")
                        appendLine("• Net ${fmtUsd(r.netPnl)} | PF ${"%.2f".format(r.pf)} | WR ${"%.1f".format(r.winRate)}% | ${r.trades} trades (${r.wins}W/${r.losses}L)")
                        appendLine("• Slots: ${d.recommendedSlots.slotsLabel} | Max Strk ${r.maxLossStreak}L / ${r.maxWinStreak}W")
                        appendLine("• After 1st win: ${d.firstWinStat.verdict}")
                    }.trim()
                }
            }
        }
    }

    private data class BasicStats(val wins: Int, val losses: Int, val net: Double, val wr: Double, val pf: Double, val dd: Double, val maxLossStreak: Int)

    private fun basicStats(legs: List<RawTradeLeg>): BasicStats {
        var wins = 0; var losses = 0; var net = 0.0; var gw = 0.0; var gl = 0.0
        var peak = 0.0; var dd = 0.0; var curL = 0; var maxL = 0
        for (t in legs) {
            val p = t.brokerPnl ?: 0.0
            net += p
            if (net > peak) peak = net
            if (peak - net > dd) dd = peak - net
            if (p > 0.0) { wins++; gw += p; curL = 0 }
            else { losses++; gl += abs(p); curL++; if (curL > maxL) maxL = curL }
        }
        val n = legs.size
        return BasicStats(wins, losses, net, if (n > 0) wins * 100.0 / n else 0.0, calcPf(gw, gl), dd, maxL)
    }

    private fun buildHourStat(h: Int, hs: List<RawTradeLeg>): HourStat {
        val m = basicStats(hs)
        val days = hs.map { istDay(it.entryMs) }.distinct().size.coerceAtLeast(1)
        return HourStat(h, hs.size, m.wins, m.losses, m.net, m.wr, m.pf, m.maxLossStreak, m.losses.toDouble() / days)
    }

    private fun calcPf(win: Double, loss: Double): Double = when {
        loss > 0.0 -> win / loss
        win > 0.0 -> 9.99
        else -> 0.0
    }

    private fun istHour(ms: Long): Int = ((((ms + 19_800_000L) / 3_600_000L) % 24L + 24L) % 24L).toInt()
    private fun istDay(ms: Long): Int = ((ms + 19_800_000L) / 86_400_000L).toInt()
    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
    private fun fmtUsd(v: Double): String = "${if (v >= 0) "+" else "-"}$${String.format(Locale.US, "%.0f", abs(v))}"
}
