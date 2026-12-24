package com.btcusdt.lab.model

import androidx.compose.runtime.Immutable

enum class WorkspaceDestination(val label: String, val shortLabel: String) {
    MARKET("Market", "Market"),
    STRATEGY_TESTER("Strategy Tester", "Strategy"),
    MT5_LIVE("MT5 Live", "MT5"),
    MATRIX("Matrix Lab", "Matrix"),
    LIQUIDITY_SWEEP("Liquidity Sweep", "Liq Sweep"),
    FIVE_EMA("5 EMA Breakout", "5 EMA"),
    SAVED_STRATEGIES("Saved Strategies", "Saved"),
    SILVER_BULLET("Silver Bullet", "Silver Bullet"),
    SUPERTREND("Supertrend", "Supertrend"),
    DOJI_BREAKOUT("Doji Breakout", "Doji"),
    PROP_FIRM("Prop Firm", "Prop Firm"),
    RESEARCH("Research Lab", "Research"),
    JOURNAL("Journal", "Journal"),
    TOKYO_ALERTS("Tokyo Alerts", "Alerts"),
    VELA("Vela", "Vela"),
    AUDIT("Strategy Audit", "Audit"),
    PINE_VIEWER("Pine Code Viewer", "Pine Code"),
    STRATEGY_ADVISOR("Strategy Advisor", "Advisor")
}

enum class Timeframe(
    val label: String,
    val binanceInterval: String?,
    val minutes: Int,
    val isLiveIntraday: Boolean
) {
    AUTO("Auto", "1h", 60, false),
    M1("1m", "1m", 1, true),
    M2("2m", "1m", 2, true),
    M3("3m", "3m", 3, true),
    M5("5m", "5m", 5, true),
    M10("10m", "5m", 10, true),
    M15("15m", "15m", 15, true),
    M30("30m", "30m", 30, true),
    M45("45m", "15m", 45, true),
    H1("1H", "1h", 60, false),
    H2("2H", "2h", 120, false),
    H3("3H", "1h", 180, false),
    H4("4H", "4h", 240, false),
    H6("6H", "6h", 360, false),
    H8("8H", "8h", 480, false),
    H12("12H", "12h", 720, false),
    D1("1D", "1d", 1440, false);

    val durationMs: Long get() = minutes * 60_000L

    companion object {
        val allSelectable: List<Timeframe> = entries.toList()
        val minuteFrames: List<Timeframe> = listOf(M1, M2, M3, M5, M10, M15, M30, M45)
        val hourDayFrames: List<Timeframe> = listOf(H1, H2, H3, H4, H6, H8, H12, D1)
    }
}

enum class ChartType(val label: String) {
    CANDLE("Candles"),
    OHLC("OHLC Bars"),
    LINE("Line")
}

enum class ThemeMode(val label: String, val shortLabel: String) {
    DARK_NAVY("Dark Theme", "Dark"),
    PURE_AMOLED("Pure AMOLED", "AMOLED"),
    CATPPUCCIN_MOCHA("Catppuccin Mocha", "Mocha"),
    LIGHT("Light Theme", "Light");

    fun next(): ThemeMode = when (this) {
        DARK_NAVY -> PURE_AMOLED
        PURE_AMOLED -> CATPPUCCIN_MOCHA
        CATPPUCCIN_MOCHA -> LIGHT
        LIGHT -> DARK_NAVY
    }
}

@Immutable
data class CustomThemePalette(
    val enabled: Boolean = false,
    val bullishHex: Long = 0xFF10B981L,
    val bearishHex: Long = 0xFFEF4444L,
    val accentHex: Long = 0xFF38BDF8L,
    val tokyoAlpha: Float = 0.14f,
    val gapAlpha: Float = 0.14f,
    val londonAlpha: Float = 0.12f,
    val gridAlpha: Float = 0.16f
)

enum class TimezoneMode(val label: String, val offsetMs: Long) {
    IST("IST", 19_800_000L),
    UTC("UTC", 0L)
}

@Immutable
data class Candle(
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val minutesCovered: Int = 60,
    val isPartial: Boolean = false
)

enum class BoxKind {
    TOKYO, GAP, LONDON, ZONE_BUY, ZONE_SELL
}

@Immutable
data class SessionBox(
    val leftMs: Long,
    val rightMs: Long,
    val top: Double,
    val bottom: Double,
    val kind: BoxKind,
    val label: String = ""
)

@Immutable
data class ZonePlan(
    val id: String,
    val sessionMs: Long,
    val zone: String,
    val startMs: Long,
    val endMs: Long,
    val entryPrice: Double,
    val stopPrice: Double,
    val initialStopPrice: Double,
    val targetPrice: Double,
    val partialTargetPrice: Double? = null
) {
    val isBuy: Boolean get() = zone == "A" || zone == "B" || targetPrice > entryPrice
    val riskPoints: Double get() = kotlin.math.abs(entryPrice - initialStopPrice)
}

@Immutable
data class RawTradeLeg(
    val id: String,
    val entryMs: Long,
    val entryPrice: Double,
    val size: Double,
    val exitMs: Long?,
    val exitPrice: Double?,
    val exitId: String?,
    val exitComment: String?,
    val brokerPnl: Double?,
    val mfe: Double = 0.0,
    val mae: Double = 0.0,
    val highWhileOpen: Double? = null,
    val lowWhileOpen: Double? = null,
    val slPrice: Double? = null,
    val tpPrice: Double? = null
) {
    val isClosed: Boolean get() = exitMs != null && exitPrice != null && brokerPnl != null
    val isBuy: Boolean get() = size >= 0.0
    val zone: String
        get() {
            val parts = id.split("-")
            val last = parts.lastOrNull()?.uppercase() ?: ""
            return when {
                last in listOf("A", "B", "C", "D") -> last
                id.contains("-A", ignoreCase = true) -> "A"
                id.contains("-B", ignoreCase = true) -> "B"
                id.contains("-C", ignoreCase = true) -> "C"
                id.contains("-D", ignoreCase = true) -> "D"
                else -> "A"
            }
        }
}

enum class PositionOutcome(val label: String) {
    WIN("TP"),
    PARTIAL_BE_WIN("TP+BE"),
    LOSS("SL"),
    PURE_BE("BE"),
    TIME_EXIT("TIME"),
    OPEN("OPEN")
}

@Immutable
data class AccountedPosition(
    val id: String,
    val zone: String,
    val side: String,
    val entryMs: Long,
    val exitMs: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val originalSize: Double,
    val reportedPnl: Double,
    val brokerPnl: Double,
    val outcome: PositionOutcome,
    val rawComment: String,
    val isCountedInWinRate: Boolean,
    val isWin: Boolean,
    val isLoss: Boolean,
    val mfe: Double,
    val mae: Double,
    val legs: List<RawTradeLeg>,
    val durationMinutes: Long,
    val slPrice: Double? = null,
    val tpPrice: Double? = null
)

@Immutable
data class EquityPoint(
    val timeMs: Long,
    val reportedEquity: Double,
    val brokerEquity: Double,
    val drawdown: Double
)

@Immutable
data class ZoneBreakdown(
    val zone: String,
    val side: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val excluded: Int,
    val reportedNet: Double,
    val brokerNet: Double,
    val winRate: Double,
    val profitFactor: Double,
    val avgWin: Double,
    val avgLoss: Double,
    val payoff: Double,
    val expectancy: Double,
    val closedDrawdown: Double,
    val avgMfe: Double,
    val avgMae: Double,
    val avgDurationMin: Double
)

@Immutable
data class PeriodRow(
    val key: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val excluded: Int,
    val reportedNet: Double,
    val brokerNet: Double,
    val winRate: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val maxWins: Int,
    val maxLosses: Int
)

// --- Supporting data classes for advanced stats ---

@Immutable
data class DayOfWeekRow(
    val day: String,
    val dayIndex: Int,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val net: Double,
    val winRate: Double,
    val profitFactor: Double,
    val maxLossStreak: Int = 0
)

@Immutable
data class SessionRow(
    val session: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val net: Double,
    val winRate: Double,
    val profitFactor: Double
)

@Immutable
data class YearlyBreakdownRow(
    val year: Int,
    val trades: Int,
    val net: Double,
    val profitFactor: Double,
    val winRate: Double,
    val maxDd: Double
)

@Immutable
data class AdvancedStats(
    // Drawdown Duration & Recovery (8, 10, 11, 14)
    val maxDdDurationMs: Long = 0L,
    val avgRecoveryMs: Long = 0L,
    val timeInDrawdownPct: Double = 0.0,
    val longestFlatDays: Int = 0,

    // Prop-Firm Compliance (15, 16, 17, 19, 20)
    val worstDayPnl: Double = 0.0,
    val worstDayPct: Double = 0.0,
    val worstDayDate: String = "",
    val worstIntradayFloat: Double = 0.0,
    val bestDayPctOfTotal: Double = 0.0,
    val estDaysPhase1: Double = 0.0,
    val estDaysPhase2: Double = 0.0,

    // Excursion & Efficiency (29-35)
    val maeToSlRatio: Double = 0.0,
    val zeroHeatWinRate: Double = 0.0,
    val beSaveRate: Double = 0.0,
    val beClippedWinnerRate: Double = 0.0,
    val winnerLoserDurationRatio: Double = 0.0,
    val loserMfeCapture: Double = 0.0,
    val edgeRatio: Double = 0.0,

    // Time & Session Breakdowns (36-39)
    val dayOfWeekMatrix: List<DayOfWeekRow> = emptyList(),
    val sessionBreakdown: List<SessionRow> = emptyList(),
    val monthlyConsistencyPct: Double = 0.0,
    val bestMonth: Pair<String, Double>? = null,
    val worstMonth: Pair<String, Double>? = null,
    val medianMonth: Double = 0.0,
    val yearlyBreakdown: List<YearlyBreakdownRow> = emptyList(),

    // Streaks & Clustering (42)
    val lossClusteringZScore: Double = 0.0,

    // Statistical Robustness & Monte Carlo (47, 48, 49)
    val tStatistic: Double = 0.0,
    val pValue: Double = 0.0,
    val monteCarlo95Dd: Double = 0.0,
    val riskOfRuinPct: Double = 0.0
)

@Immutable
data class StrategyStats(
    val reportedNet: Double,
    val brokerNet: Double,
    val closedPositions: Int,
    val openPositions: Int,
    val wins: Int,
    val losses: Int,
    val excluded: Int,
    val decisiveCount: Int,
    val winRate: Double,
    val profitFactor: Double,
    val closedDrawdown: Double,
    val brokerEngineDrawdown: Double?,
    val grossProfit: Double,
    val grossLoss: Double,
    val avgWin: Double,
    val avgLoss: Double,
    val payoffRatio: Double,
    val expectancy: Double,
    val tradeSharpe: Double,
    val maxWinStreak: Int,
    val maxLossStreak: Int,
    val bestTrade: AccountedPosition?,
    val worstTrade: AccountedPosition?,
    val avgMfe: Double,
    val avgMae: Double,
    val captureEfficiency: Double,
    val avgDurationMinutes: Double,
    val longTrades: Int,
    val longNet: Double,
    val longWinRate: Double,
    val shortTrades: Int,
    val shortNet: Double,
    val shortWinRate: Double,
    val equityCurve: List<EquityPoint>,
    val zoneBreakdowns: List<ZoneBreakdown>,
    val yearlyRows: List<PeriodRow>,
    val monthlyRows: List<PeriodRow>,
    val advanced: AdvancedStats = AdvancedStats()
)

enum class AdvisorStage(val label: String) {
    BE("Break-even"),
    SL_TP("SL / TP tuning"),
    TIME_FILTER("Days / hours")
}

@Immutable
data class StrategyAdvisorConfig(
    val stages: List<AdvisorStage> = AdvisorStage.entries.toList(),
    val beModes: List<String> = listOf("NONE", "NO_BE", "PROFIT_LOCK"),
    val beTriggersR: List<Double> = listOf(1.5, 2.0, 3.0),
    val beProfitR: List<Double> = listOf(0.5, 1.0),
    val slCushionsR: List<Double> = listOf(0.0, 0.10, 0.20),
    val tpTrimsR: List<Double> = listOf(0.0, 0.10, 0.20),
    val excludedDays: List<Set<String>> = listOf(emptySet(), setOf("Mon"), setOf("Tue"), setOf("Wed"), setOf("Thu"), setOf("Fri")),
    val excludedHours: List<Set<Int>> = listOf(emptySet(), setOf(0), setOf(2), setOf(4), setOf(6), setOf(8), setOf(10), setOf(12), setOf(14), setOf(16), setOf(18), setOf(20), setOf(22)),
    val maxCandidates: Int = 120,
    val minTrades: Int = 20,
    val ddWeight: Double = 3.0,
    val lossStreakWeight: Double = 2.0,
    val winRateWeight: Double = 1.0,
    val netWeight: Double = 1.0,
    val smoothnessWeight: Double = 1.5
)

@Immutable
data class StrategyAdvisorResult(
    val id: String,
    val symbol: MarketSymbol,
    val stageOrder: List<AdvisorStage>,
    val beMode: String,
    val beTriggerR: Double,
    val beProfitR: Double,
    val slCushionR: Double,
    val tpTrimR: Double,
    val excludedDays: Set<String>,
    val excludedHours: Set<Int>,
    val trades: Int,
    val netPnl: Double,
    val winRate: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val maxLossStreak: Int,
    val curveSmoothness: Double,
    val score: Double,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val shortOrder: String get() = stageOrder.joinToString(" → ") { it.label }
    val title: String get() = "${symbol.displayPair} · ${shortOrder}"
}

@Immutable
data class LayerVisibility(
    val showTokyo: Boolean = true,
    val showGap: Boolean = true,
    val showLondon: Boolean = true,
    val showFibonacci: Boolean = true,
    val showZoneA: Boolean = false,
    val showZoneB: Boolean = true,
    val showZoneC: Boolean = true,
    val showZoneD: Boolean = false,
    val showLabels: Boolean = true,
    val showFills: Boolean = true,
    val showTradeMarkers: Boolean = true,
    val showVolume: Boolean = true,
    val showEmas: Boolean = true,
    val showAtr: Boolean = true,
    val atrLength: Int = 14,
    val showUserDrawings: Boolean = true,
    val showRiskRewardBoxes: Boolean = true
)

@Immutable
data class Mt5MetaApiConfig(
    val useLocalBridge: Boolean = true,
    val localBridgeUrl: String = "http://192.168.1.18:8095",
    val token: String = "",
    val accountId: String = "",
    val region: String = "london",
    val brokerSymbol: String = "BTCUSD",
    val allowTrading: Boolean = true,
    val autoRefreshSec: Int = 2,
    val ntfyTopic: String = "btclab-mt5-f87f00e0d4ac"
)

@Immutable
data class Mt5AccountInfo(
    val broker: String = "",
    val server: String = "",
    val name: String = "",
    val login: String = "",
    val currency: String = "USD",
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val freeMargin: Double = 0.0,
    val leverage: Int = 0,
    val tradeAllowed: Boolean = false
)

@Immutable
data class Mt5Position(
    val id: String,
    val symbol: String,
    val type: String,
    val volume: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val stopLoss: Double?,
    val takeProfit: Double?,
    val profit: Double,
    val swap: Double,
    val commission: Double,
    val time: String,
    val comment: String = ""
)

@Immutable
data class Mt5PendingOrder(
    val id: String,
    val symbol: String,
    val type: String,
    val volume: Double,
    val openPrice: Double,
    val stopLoss: Double?,
    val takeProfit: Double?,
    val time: String
)

@Immutable
data class Mt5DealHistory(
    val id: String,
    val positionId: String,
    val symbol: String,
    val type: String,
    val entryType: String,
    val volume: Double,
    val price: Double,
    val profit: Double,
    val commission: Double,
    val swap: Double,
    val time: String
)

@Immutable
data class Mt5EaHudTelemetry(
    val enabled: Boolean = true,
    val fromLiveEa: Boolean = false,
    val windowState: String = "ACTIVE",
    val entriesToday: Int = 0,
    val maxEntries: Int = 8,
    val lossesToday: Int = 0,
    val maxLosses: Int = 4,
    val winsToday: Int = 0,
    val beToday: Int = 0,
    val openToday: Int = 0,
    val realizedNetToday: Double = 0.0,
    val floatPnlToday: Double = 0.0,
    val posFloatR: Double = 0.0,
    val liveSpreadPts: Double = 0.0,
    val sNoTouch: Boolean = false,
    val sAtrMult: Double = 0.0,
    val sAtrOk: Boolean = false,
    val sBodyPct: Double = 0.0,
    val sBodyOk: Boolean = false,
    val sStatus: String = "WAIT",
    val sLiveNoTouch: Boolean = false,
    val sLiveBodyPct: Double = 0.0,
    val sSecsLeft: Int = 0,
    val bNoTouch: Boolean = false,
    val bAtrMult: Double = 0.0,
    val bAtrOk: Boolean = false,
    val bBodyPct: Double = 0.0,
    val bBodyOk: Boolean = false,
    val bStatus: String = "WAIT",
    val bLiveNoTouch: Boolean = false,
    val bLiveBodyPct: Double = 0.0,
    val bSecsLeft: Int = 0,
    val orderSummary: String = "NONE",
    val posSummary: String = "NONE",
    val lockTrigR: Double = 2.0,
    val lockProfitR: Double = 1.50,
    val sEmaVal: Double = 0.0,
    val sGapPts: Double = 0.0,
    val sRangePts: Double = 0.0,
    val bEmaVal: Double = 0.0,
    val bGapPts: Double = 0.0,
    val bRangePts: Double = 0.0,
    val dayPf: Double = 0.0,
    val dayAvgPnl: Double = 0.0,
    val dayStreak: Int = 0,
    val eaPaused: Boolean = false,
    val eaStoppedToday: Boolean = false,
    val liqStatus: String = "",
    val orbStatus: String = ""
)

@Immutable
data class Mt5Snapshot(
    val account: Mt5AccountInfo? = null,
    val positions: List<Mt5Position> = emptyList(),
    val orders: List<Mt5PendingOrder> = emptyList(),
    val deals: List<Mt5DealHistory> = emptyList(),
    val lastSyncMs: Long = 0L,
    val error: String? = null,
    val quoteBid: Double? = null,
    val quoteAsk: Double? = null,
    val liveSpreads: Map<String, Double> = emptyMap(),
    val eaHud: Mt5EaHudTelemetry? = null
)

@Immutable
data class Mt5BridgeHealth(
    val healthy: Boolean = false,
    val bridgeOnline: Boolean = false,
    val stateFileExists: Boolean = false,
    val stateAgeSeconds: Double? = null,
    val algoTradingEnabled: Boolean = false,
    val terminalConnected: Boolean = false,
    val serverTimeMs: Long = 0L,
    val diagnostic: String = ""
)

@Immutable
data class BrokerBasisState(
    val symbol: String,
    val applyOffset: Boolean = false,
    val samples: List<Double> = emptyList(),
    val medianOffset: Double = 0.0,
    val lastMt5Bid: Double = 0.0,
    val lastMt5Ask: Double = 0.0,
    val lastSpread: Double = 0.0,
    val lastUpdatedMs: Long = 0L
)

@Immutable
data class ShadowInterventionRecord(
    val id: String,
    val symbol: String,
    val strategyTag: String,
    val side: String,
    val entryTimeMs: Long,
    val entryPrice: Double,
    val originalSl: Double,
    val originalTp: Double,
    val volume: Double,
    val beTriggerR: Double?,
    val sessionCutoffMs: Long,
    val interventionType: String,
    val interventionTimeMs: Long,
    val actualExitPrice: Double? = null,
    val actualPnlUsd: Double? = null,
    val shadowExitPrice: Double? = null,
    val shadowPnlUsd: Double? = null,
    val shadowExitReason: String? = null,
    val deltaUsd: Double? = null
)

@Immutable
data class HairMissStats(
    val totalDecisiveLosses: Int = 0,
    val totalDecisiveWins: Int = 0,
    val missedTpByHairCount: Int = 0,
    val missedTpByHairPct: Double = 0.0,
    val missedTpRecoverableUsd: Double = 0.0,
    val stoppedByHairThenTpCount: Int = 0,
    val stoppedByHairPct: Double = 0.0,
    val slHairThresholdR: Double = 0.10,
    val tpHairThresholdR: Double = 0.15,
    val exampleMissedTpIds: List<String> = emptyList(),
    val exampleStoppedByHairIds: List<String> = emptyList()
)

@Immutable
data class EntryDelayBucket(
    val label: String,
    val minMinutes: Int,
    val maxMinutes: Int,
    val trades: Int,
    val decisiveWins: Int,
    val decisiveLosses: Int,
    val winRatePct: Double,
    val netPnlUsd: Double,
    val expectancyUsd: Double,
    val profitFactor: Double
)

enum class EdgeHealthStatus { HEALTHY, WATCH, DECAY_WARNING, INSUFFICIENT_DATA }

@Immutable
data class EdgeDecayReport(
    val strategyName: String,
    val baseline5yWr: Double = 0.0,
    val baseline5yPf: Double = 0.0,
    val rolling30dTrades: Int = 0,
    val rolling30dWr: Double = 0.0,
    val rolling30dPf: Double = 0.0,
    val rolling90dTrades: Int = 0,
    val rolling90dWr: Double = 0.0,
    val rolling90dPf: Double = 0.0,
    val wrZScore90d: Double = 0.0,
    val pfPercentile90d: Double = 50.0,
    val status: EdgeHealthStatus = EdgeHealthStatus.INSUFFICIENT_DATA,
    val summary: String = "Insufficient 90D trades"
)

@Immutable
data class Mt5AutoPlan(
    val zone: String,
    val side: String,
    val orderType: String,
    val entry: Double,
    val sl: Double,
    val tp: Double,
    val lots: Double,
    val estRiskUsd: Double,
    val comment: String,
    val aiScore: Int? = null,
    val aiGrade: String = "",
    val aiReason: String = ""
)

@Immutable
data class Mt5AutoEvent(
    val timeIst: String,
    val kind: String,
    val message: String
)

@Immutable
data class Mt5ParkedOrder(
    val zone: String,
    val side: String,
    val orderType: String,
    val entry: Double,
    val sl: Double,
    val tp: Double,
    val lots: Double,
    val estRiskUsd: Double,
    val comment: String = "",
    val reason: String = "Margin Parked",
    val aiScore: Int? = null,
    val aiGrade: String = "",
    val aiReason: String = ""
)

@Immutable
data class AiAnalyzeResult(
    val ok: Boolean,
    val provider: String = "",
    val text: String = "",
    val pineCode: String = ""
)

@Immutable
data class Mt5RunnerZoneRule(
    val zone: String,
    val isBuy: Boolean,
    val enabled: Boolean,
    val entryRatio: Double,
    val stopRatio: Double,
    val targetRatio: Double,
    val beRatio: Double,
    val partialPct: Double,
    val partialR: Double,
    val bufferPoints: Double
)

@Immutable
data class Mt5AutoRunner(
    val id: String,
    val name: String,
    val strategyType: String,
    val enabled: Boolean = true,
    val dryRun: Boolean = true,
    val riskUsd: Double = 10.0,
    val schedule: String = "",
    val zoneRules: List<Mt5RunnerZoneRule> = emptyList(),
    val rulesLines: List<String> = emptyList(),
    val excludedHours: Set<Int> = emptySet(),
    val excludedWeekdays: Set<String> = emptySet(),
    val sessionFilter: String = "ALL",
    val minAtrMult: Double = 0.0,
    val maxAtrMult: Double = 0.0,
    val minBodyPct: Double = 0.0,
    val spreadPoints: Double = 0.0
)

@Immutable
data class Mt5AutoStatus(
    val armed: Boolean = true,
    val dryRun: Boolean = true,
    val riskUsd: Double = 10.0,
    val strategyName: String = "P05 Four-Zone (B & C)",
    val sessionId: String = "",
    val phase: String = "",
    val tokyoHigh: Double? = null,
    val tokyoLow: Double? = null,
    val tokyoRange: Double? = null,
    val runners: List<Mt5AutoRunner> = emptyList(),
    val plans: List<Mt5AutoPlan> = emptyList(),
    val placedZones: List<String> = emptyList(),
    val parkedOrders: List<Mt5ParkedOrder> = emptyList(),
    val events: List<Mt5AutoEvent> = emptyList(),
    val lastUpdateUtc: String = "",
    val lastError: String? = null,
    val newsBlackoutActive: Boolean = false,
    val newsBlackoutTitle: String = "",
    val newsBlackoutEndsAtMs: Long = 0L,
    val pauseUntilIstDate: String = ""
)

enum class StrategyPresetTemplate(
    val id: String,
    val title: String,
    val assetFile: String,
    val subtitle: String
) {
    SELECTED_PARTIAL(
        "selected_partial",
        "Selected Partial (Active)",
        "strategies/Tokyo-London-Four-Zone-Partial.pine",
        "A 50% @ 1R, B BE 1R, A/C/D BE 1.5R, 0 buf"
    ),
    P05(
        "p05",
        "P05 Four-Zone",
        "strategies/Tokyo-London-Four-Zone.pine",
        "Uniform 1.5R BE, no partial, 0 buf"
    ),
    BASELINE(
        "baseline",
        "Four-Zone Baseline",
        "strategies/Tokyo-London-Four-Zone-Baseline.pine",
        "Earlier four-zone geometry, 20pt buffer"
    ),
    ORIGINAL_FIB(
        "original_fib",
        "Original Fibonacci",
        "strategies/Tokyo-London-Fibonacci.pine",
        "Original 3-zone Tokyo-London Fibonacci"
    ),
    XAU_1400_FIB(
        "xau_1400_fib",
        "XAUUSD 14:00 IST Fib",
        "strategies/XAUUSD-1400-IST-Fib.pine",
        "Gold 5Y 1m • 14:00 IST Fib (-0.5/-1.5, +1.5/+2.5) • 1:1"
    ),
    IST_GOLD_FIB_SBM(
        "ist_gold_fib_sbm",
        "IST Gold Fib (2 PM & SBM 5/7 PM)",
        "strategies/IST-Gold-Fib-2PM-SBM.pine",
        "Gold 5Y 1m • 2 PM IST or SBM (5 PM & 7 PM clubbed 3m) • 3:1 R:R"
    )
}

enum class CarryPolicy(val label: String) {
    NEW_ZONE_1230("Close at 12:30 IST"),
    END_WINDOW_0430("Close at 04:30 IST"),
    CONDITIONAL_PROFIT("Hold if > 0.5R at 04:30")
}

@Immutable
data class ZoneParamConfig(
    val zone: String,
    val isBuy: Boolean,
    val enabled: Boolean = true,
    val entryRatio: Double,
    val stopRatio: Double,
    val targetRatio: Double,
    val breakEvenR: Double,
    val expiryMinutes: Int = 960,
    val partialPercent: Int = 0,
    val partialR: Double = 1.0,
    val maxGapPct: Double = 0.0
)

@Immutable
data class FourZoneConfig(
    val name: String = "Selected Partial",
    val riskUsdt: Double = 100.0,
    val bufferPoints: Double = 0.0,
    val carryPolicy: CarryPolicy = CarryPolicy.NEW_ZONE_1230,
    val startDateIso: String = "2021-12-10",
    val endDateIso: String = "2026-12-10",
    val zones: List<ZoneParamConfig> = defaultSelectedZones(),
    val minTokyoRangePct: Double = 0.0,
    val maxGapTokyoRatio: Double = 0.0,
    val maxGapRangePct: Double = 0.0,
    val useTokyoFib: Boolean = false
) {
    companion object {
        fun defaultSelectedZones(): List<ZoneParamConfig> = listOf(
            ZoneParamConfig("A", true, true, 0.3, 0.0, 1.9, 1.5, 960, 50, 1.0, 0.0),
            ZoneParamConfig("B", true, true, -2.2, -2.5, -0.5, 1.0, 960, 0, 1.0, 0.0),
            ZoneParamConfig("C", false, true, 2.1, 2.6, -0.5, 1.5, 960, 0, 1.0, 0.0),
            ZoneParamConfig("D", false, true, 2.8, 3.4, 0.3, 1.5, 960, 0, 1.0, 0.0)
        )

        fun p05Zones(): List<ZoneParamConfig> = listOf(
            ZoneParamConfig("A", true, true, 0.3, 0.0, 1.9, 1.5, 960, 0, 1.0, 0.0),
            ZoneParamConfig("B", true, true, -2.2, -2.5, -0.5, 1.5, 960, 0, 1.0, 0.0),
            ZoneParamConfig("C", false, true, 2.1, 2.6, -0.5, 1.5, 960, 0, 1.0, 0.0),
            ZoneParamConfig("D", false, true, 2.8, 3.4, 0.3, 1.5, 960, 0, 1.0, 0.0)
        )

        fun baselineZones(): List<ZoneParamConfig> = listOf(
            ZoneParamConfig("A", true, true, -0.1, -0.5, 1.9, 0.0, 960, 0, 1.0, 0.0),
            ZoneParamConfig("B", true, true, -1.9, -2.35, -0.5, 0.0, 960, 0, 1.0, 0.0),
            ZoneParamConfig("C", false, true, 1.9, 2.35, -0.1, 0.0, 960, 0, 1.0, 0.0),
            ZoneParamConfig("D", false, true, 2.7, 3.2, -0.1, 0.0, 960, 0, 1.0, 0.0)
        )
    }
}

@Immutable
data class PresetComparisonResult(
    val template: StrategyPresetTemplate,
    val name: String,
    val netPnl: Double,
    val winRatePct: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val closedPositions: Int
)

@Immutable
data class PeriodMetricSnapshot(
    val trades: Int,
    val pnl: Double,
    val wins: Int,
    val losses: Int,
    val flat: Int,
    val maxWins: Int,
    val maxLosses: Int,
    val dd: Double,
    val pf: Double,
    val winRate: Double
)

@Immutable
data class OptimizerCandidate(
    val rank: Int,
    val name: String,
    val buffer: Double,
    val breakEvenR: Double,
    val carryMode: String,
    val all: PeriodMetricSnapshot,
    val train: PeriodMetricSnapshot,
    val validation: PeriodMetricSnapshot,
    val holdout: PeriodMetricSnapshot,
    val exitCounts: Map<String, Int>,
    val extraBpsPnl: Double?,
    val zones: List<ZoneParamConfig>
)

@Immutable
data class FourZoneMatrixConfig(
    val includeA: Boolean = true,
    val includeB: Boolean = true,
    val includeC: Boolean = true,
    val includeD: Boolean = true,
    val zoneAEntries: String = "0.2,0.3,0.5",
    val zoneASls: String = "0.0,-0.1",
    val zoneATps: String = "1.5,1.9,2.3",
    val zoneBEntries: String = "-2.0,-2.2,-2.4",
    val zoneBSls: String = "-2.5,-2.7",
    val zoneBTps: String = "-0.5,0.0",
    val zoneCEntries: String = "1.9,2.1,2.3",
    val zoneCSls: String = "2.5,2.6,2.8",
    val zoneCTps: String = "-0.5,0.0",
    val zoneDEntries: String = "2.6,2.8,3.0",
    val zoneDSls: String = "3.2,3.4",
    val zoneDTps: String = "0.0,0.3",
    val beRange: String = "0,1.0,1.5,2.0",
    val bufferRange: String = "0,20",
    val riskUsdt: Double = 100.0,
    val commissionPercent: Double = 0.02,
    val spreadPoints: Double = 20.0,
    val budget: Int = 0,
    val minTokyoRangePct: Double = 1.0,
    val maxGapTokyoRatio: Double = 0.60,
    val maxGapRangePct: Double = 1.2,
    val useTokyoFib: Boolean = true
) {
    fun theoreticalCombinations(): Long {
        fun parseCnt(s: String) = s.split(',').mapNotNull { it.trim().toDoubleOrNull() }.distinct().size.coerceAtLeast(1).toLong()
        var total = parseCnt(beRange) * parseCnt(bufferRange)
        if (includeA) total *= parseCnt(zoneAEntries) * parseCnt(zoneASls) * parseCnt(zoneATps)
        if (includeB) total *= parseCnt(zoneBEntries) * parseCnt(zoneBSls) * parseCnt(zoneBTps)
        if (includeC) total *= parseCnt(zoneCEntries) * parseCnt(zoneCSls) * parseCnt(zoneCTps)
        if (includeD) total *= parseCnt(zoneDEntries) * parseCnt(zoneDSls) * parseCnt(zoneDTps)
        return total.coerceAtLeast(1L)
    }
}

@Immutable
data class SweepMatrixConfig(
    val timeframesRange: String = "5,15,30",
    val emaRange: String = "100,200",
    val rrRange: String = "0,2,3,5",
    val bufferRange: String = "0,20",
    val directionsRange: String = "BOTH,BUY,SELL",
    val trailModesRange: String = "ALWAYS,TIGHTEN",
    val beRange: String = "0,1.0,1.5",
    val sessionWindowsRange: String = "ALL,0800-2300,1230-2130",
    val weekdaysOnlyRange: String = "false,true",
    val dailyCapRange: String = "0,3,5",
    val pendExpiryBarsRange: String = "0,1,3",
    val minRiskAtrRange: String = "0,0.3",
    val maxRiskAtrRange: String = "0,2.5",
    val riskUsdt: Double = 100.0,
    val commissionPercent: Double = 0.02,
    val spreadPoints: Double = 20.0,
    val budget: Int = 250
) {
    fun theoreticalCombinations(): Long {
        fun cnt(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().size.coerceAtLeast(1).toLong()
        return cnt(timeframesRange) * cnt(emaRange) * cnt(rrRange) * cnt(bufferRange) *
            cnt(directionsRange) * cnt(trailModesRange) * cnt(beRange) *
            cnt(sessionWindowsRange) * cnt(weekdaysOnlyRange) * cnt(dailyCapRange) *
            cnt(pendExpiryBarsRange) * cnt(minRiskAtrRange) * cnt(maxRiskAtrRange)
    }
}

@Immutable
data class SweepCandidateResult(
    val rank: Int,
    val name: String,
    val timeframeMinutes: Int,
    val emaLen: Int,
    val rr: Double,
    val bufferPts: Double,
    val directionMode: String = "BOTH",
    val trailMode: String = "ALWAYS",
    val beR: Double = 0.0,
    val sessionWindow: String = "ALL",
    val weekdaysOnly: Boolean = false,
    val dailyCap: Int = 0,
    val pendExpiryBars: Int = 0,
    val minRiskAtr: Double = 0.0,
    val maxRiskAtr: Double = 0.0,
    val all: PeriodMetricSnapshot,
    val train: PeriodMetricSnapshot,
    val validation: PeriodMetricSnapshot,
    val holdout: PeriodMetricSnapshot
)

enum class MatrixScriptOption(val label: String, val shortLabel: String) {
    NO_WICK("No-Wick Retest (16D)", "No-Wick"),
    FIB_ABCD("Fib ABCD Four-Zone", "Fib ABCD"),
    EMA_SWEEP("EMA Sweep Trail", "EMA Sweep"),
    LIQUIDITY_SWEEP("Liquidity Sweep Breakout", "Liq Sweep")
}

@Immutable
data class LiquiditySweepConfig(
    val timeframeMinutes: Int = 15,
    val strictInside: Boolean = true,
    val longsEnabled: Boolean = true,
    val shortsEnabled: Boolean = true,
    val minSweepTicks: Int = 0,
    val tickSize: Double = 0.01,
    val entryMode: String = "Stop order on wick break",
    val rewardRisk: Double = 5.0,
    val pendingExpiry: Int = 1,
    val sizingMode: String = "Fixed quantity", // "Fixed quantity" or "Risk per trade"
    val orderQuantity: Double = 0.10, // MT5 lots: 0.10 = 10 Pine units, 0.01 = 1 Pine unit
    val riskPerTrade: Double = 100.0,
    val quantityStep: Double = 0.001,
    val moveStopToBreakEven: Boolean = false,
    val breakEvenTriggerR: Double = 1.0,
    val enableTrailingStop: Boolean = false,
    val trailStartR: Double = 1.0,
    val trailingDistance: Double = 1.0,
    val useTrendFilter: Boolean = true,
    val trendTimeframeMinutes: Int = 60,
    val trendEmaLength: Int = 100,
    val startDate: String = "",
    val endDate: String = "",
    val useIntrabar1m: Boolean = true,
    val weekdaysOnly: Boolean = false,
    val commissionPercent: Double = 0.0,
    val spreadPoints: Double = 30.0,
    val sessionFilter: String = "ALL", // "ALL", "LDN_NY", "NY", "TOKYO_LDN"
    val dailyMaxTrades: Int = 0, // 0 = unlimited
    val dailyMaxLosses: Int = 0  // 0 = unlimited
)

@Immutable
data class LiquiditySweepMatrixConfig(
    val timeframesRange: String = "30,60,120",
    val rrRange: String = "0.8,1.0,1.2,1.5",
    val strictInsideRange: String = "true",
    val entryModesRange: String = "Stop order on wick break",
    val pendingExpiryRange: String = "1,2,3",
    val minSweepTicksRange: String = "0",
    val directionsRange: String = "BOTH",
    val sizingModesRange: String = "Risk per trade",
    val moveBeRange: String = "true",
    val beTriggerRRange: String = "0.6,0.75,1.0",
    val enableTrailRange: String = "false",
    val trailStartRRange: String = "1.0",
    val trailingDistRange: String = "1.0",
    val useTrendFilterRange: String = "true",
    val trendTimeframesRange: String = "60",
    val trendEmaLengthsRange: String = "50,100,150,200",
    val sessionFiltersRange: String = "ALL,LDN_NY",
    val dailyMaxLossesRange: String = "0,2",
    val startDate: String = "",
    val endDate: String = "",
    val orderQuantity: Double = 0.10,
    val riskPerTrade: Double = 100.0,
    val quantityStep: Double = 0.001,
    val useIntrabar1m: Boolean = true,
    val weekdaysOnly: Boolean = false,
    val tickSize: Double = 0.01,
    val commissionPercent: Double = 0.0,
    val spreadPoints: Double = 30.0,
    val budget: Int = 2500
) {
    fun theoreticalCombinations(): Long {
        fun cnt(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().size.coerceAtLeast(1).toLong()
        val hasBeOn = moveBeRange.split(',').any { it.trim().lowercase() in listOf("true", "1", "yes") }
        val beMult = if (hasBeOn) cnt(beTriggerRRange) else 1L
        return cnt(timeframesRange) * cnt(rrRange) * cnt(strictInsideRange) *
            cnt(entryModesRange) * cnt(pendingExpiryRange) * cnt(minSweepTicksRange) *
            cnt(directionsRange) * cnt(sizingModesRange) * cnt(moveBeRange) * beMult *
            cnt(enableTrailRange) * cnt(useTrendFilterRange) *
            cnt(trendTimeframesRange) * cnt(trendEmaLengthsRange) *
            cnt(sessionFiltersRange) * cnt(dailyMaxLossesRange)
    }
}

@Immutable
data class LiquiditySweepCandidateResult(
    val rank: Int,
    val name: String,
    val timeframeMinutes: Int,
    val rewardRisk: Double,
    val strictInside: Boolean,
    val entryMode: String,
    val pendingExpiry: Int,
    val minSweepTicks: Int,
    val directionMode: String,
    val sizingMode: String = "Fixed quantity",
    val orderQuantity: Double = 0.10,
    val riskPerTrade: Double = 100.0,
    val moveStopToBreakEven: Boolean = false,
    val breakEvenTriggerR: Double = 1.0,
    val enableTrailingStop: Boolean = false,
    val trailStartR: Double = 1.0,
    val trailingDistance: Double = 1.0,
    val useTrendFilter: Boolean,
    val trendTimeframeMinutes: Int,
    val trendEmaLength: Int,
    val weekdaysOnly: Boolean = false,
    val sessionFilter: String = "ALL",
    val dailyMaxLosses: Int = 0,
    val all: PeriodMetricSnapshot,
    val train: PeriodMetricSnapshot,
    val validation: PeriodMetricSnapshot,
    val holdout: PeriodMetricSnapshot
) {
    fun toConfig(base: LiquiditySweepConfig): LiquiditySweepConfig = base.copy(
        timeframeMinutes = timeframeMinutes,
        rewardRisk = rewardRisk,
        strictInside = strictInside,
        entryMode = entryMode,
        pendingExpiry = pendingExpiry,
        minSweepTicks = minSweepTicks,
        longsEnabled = directionMode != "SHORT",
        shortsEnabled = directionMode != "LONG",
        sizingMode = sizingMode,
        orderQuantity = orderQuantity,
        riskPerTrade = riskPerTrade,
        moveStopToBreakEven = moveStopToBreakEven,
        breakEvenTriggerR = breakEvenTriggerR,
        enableTrailingStop = enableTrailingStop,
        trailStartR = trailStartR,
        trailingDistance = trailingDistance,
        useTrendFilter = useTrendFilter,
        trendTimeframeMinutes = trendTimeframeMinutes,
        trendEmaLength = trendEmaLength,
        weekdaysOnly = weekdaysOnly,
        sessionFilter = sessionFilter,
        dailyMaxLosses = dailyMaxLosses
    )
}

@Immutable
data class MatrixRunLogEntry(
    val signature: String,
    val scriptKind: MatrixScriptOption,
    val symbol: String,
    val timestampIst: String,
    val combosCount: Int,
    val bestName: String,
    val bestPf: Double,
    val bestNet: Double,
    val bestWr: Double,
    val durationMs: Long
)

@Immutable
data class HeatmapCell(
    val xLabel: String,
    val yLabel: String,
    val netPnl: Double,
    val profitFactor: Double,
    val maxDd: Double,
    val winRate: Double
)

@Immutable
data class HeatmapData(
    val xParamName: String,
    val yParamName: String,
    val xLabels: List<String>,
    val yLabels: List<String>,
    val cells: List<HeatmapCell>
)

enum class MarketSymbol(
    val symbol: String,
    val displayPair: String,
    val sourceLabel: String,
    val dukascopyCode: String?,
    val decimals: Int,
    val badgeIcon: String
) {
    BTCUSDT("BTCUSDT", "BTC / USD", "FundingPips MT5", null, 2, "₿"),
    XAUUSD("XAUUSD", "XAU / USD", "FundingPips MT5", "XAUUSD", 2, "Au"),
    XAGUSD("XAGUSD", "XAG / USD", "FundingPips MT5", "XAGUSD", 3, "Ag"),
    NAS100("NAS100", "NAS100", "FundingPips MT5", "USATECHIDXUSD", 2, "NQ"),
    US500("US500", "US500", "FundingPips MT5", "USA500IDXUSD", 2, "SP");

    val mt5Symbol: String get() = when (this) {
        BTCUSDT -> "BTCUSD"
        XAUUSD -> "XAUUSD"
        XAGUSD -> "XAGUSD"
        NAS100 -> "NDX100"
        US500 -> "SPX500"
    }
}

enum class VelaDrawingTool(val label: String, val pointsNeeded: Int) {
    CURSOR("Cursor", 0),
    TRENDLINE("Trendline", 2),
    HORIZONTAL("Horiz Line", 1),
    FIBONACCI("Fib Retrace", 2),
    LONG_BOX("Long R:R", 2),
    SHORT_BOX("Short R:R", 2),
    MEASURE("Measure", 2)
}

@Immutable
data class VelaDrawing(
    val id: String,
    val symbol: String,
    val tool: VelaDrawingTool,
    val t1Ms: Long,
    val p1: Double,
    val t2Ms: Long,
    val p2: Double,
    val label: String = "",
    val createdMs: Long = System.currentTimeMillis(),
    val tpPrice: Double? = null,
    val riskUsd: Double = 100.0
)

@Immutable
data class PriceAlert(
    val id: String,
    val symbol: String,
    val price: Double,
    val createdMs: Long = System.currentTimeMillis()
)

@Immutable
data class TokyoAlertsConfig(
    val enabled: Boolean = false,
    val fridayFlat: Boolean = true,
    val brokerSymbol: String = "BTCUSD",
    val riskUsdt: Double = 7.5,
    val bufferPoints: Double = 0.0,
    val lateMinutes: Int = 60,
    val bEnabled: Boolean = true,
    val bEntryFib: Double = -2.2,
    val bStopFib: Double = -2.5,
    val bTargetFib: Double = -0.5,
    val bBreakEvenR: Double = 1.0,
    val bExpiryMinutes: Int = 960,
    val bGapMin: Double = 0.0,
    val bGapMax: Double = 1.0,
    val cEnabled: Boolean = true,
    val cEntryFib: Double = 2.1,
    val cStopFib: Double = 2.6,
    val cTargetFib: Double = -0.5,
    val cBreakEvenR: Double = 1.5,
    val cExpiryMinutes: Int = 960,
    val cGapMin: Double = 0.0,
    val cGapMax: Double = 1.0
)

@Immutable
data class TokyoZoneAlertOrder(
    val zone: String,
    val side: String,
    val entryPrice: Double,
    val stopPrice: Double,
    val targetPrice: Double,
    val riskUsdt: Double,
    val breakEvenR: Double,
    val expiresMs: Long
)

@Immutable
data class TokyoAlertSnapshot(
    val formedMs: Long,
    val receivedMs: Long,
    val source: String,
    val brokerSymbol: String,
    val gapLow: Double,
    val gapHigh: Double,
    val gapLocation: Double,
    val orders: List<TokyoZoneAlertOrder>
)

@Immutable
data class JournalNote(
    val id: String,
    val dateKey: String,
    val title: String,
    val body: String,
    val tag: String = "Execution",
    val updatedMs: Long = System.currentTimeMillis()
)

@Immutable
data class NoWickBenchmarkRecord(
    val runLabel: String,
    val stepMinutes: Int,
    val bars: Int,
    val closedTrades: Int,
    val openTrades: Int,
    val netPnl: Double,
    val maxDrawdown: Double,
    val elapsedMs: Long,
    val sourceHash: String,
    val ledgerHash: String
)

@Immutable
data class NoWickSearchConfig(
    // Legacy compatibility fields
    val riskUsdt: Double = 100.0,
    val dailyLossLimit: Double = 1000.0,
    val overallLossLimit: Double = 3000.0,
    val entryMode: String = "Tap level",
    val fastEma: Int = 20,
    val slowEma: Int = 50,
    val directionEma: Int = 200,
    val tpAtr: Double = 3.0,
    val slAtr: Double = 1.0,
    val breakEvenR: Double = 1.5,
    // 13 Account & Campaign Limit fields (matching DEFAULT_SEARCH in no-wick-matrix-core.mjs)
    val capital: Double = 100_000.0,
    val allowedFrom: Int = 8,
    val allowedTo: Int = 23,
    val exactHoursOnly: Boolean = false,
    val tradingSlots: String = "",
    val budget: Int = 3000,
    val finalists: Int = 12,
    val holdoutCount: Int = 5,
    val seed: Int = 73129,
    val minTradesPerMonth: Int = 8,
    val commissionPercent: Double = 0.0,
    val slippageTicks: Int = 0,
    val spreadPoints: Double = 0.0,
    // 16 Multi-Parameter Comma-Separated Range fields
    val timeframesRange: String = "3,5,15,30",
    val capsRange: String = "3,4,5",
    val rrRange: String = "1,1.5,2,2.5,3",
    val stopsRange: String = "0.75,1,1.5,2",
    val atrRange: String = "7,14,21",
    val beRange: String = "0,1,1.5,2",
    val windowsRange: String = "2,3,4,6,9,15",
    val modesRange: String = "Tap level,Retest candle close",
    val filtersRange: String = "both,chart,minute,none",
    val directionRange: String = "100,200,300",
    val emaPairsRange: String = "9/21,20/50,50/100",
    val levelsRange: String = "1,3,5",
    val wickTicksRange: String = "0,1,3",
    val daysRange: String = "23456",
    val levelsInSessionRange: String = "false,true",
    val priceSideRange: String = "false,true",
    // Volatility regime (ATR percentile) & USD News Blackout filters
    val atrRegimeFilter: Boolean = false,
    val atrMinPct: Int = 15,
    val atrMaxPct: Int = 95,
    val newsBlackoutOn: Boolean = false,
    val newsBeforeMin: Int = 15,
    val newsAfterMin: Int = 5
) {
    fun parsedTradingSlots(): List<Pair<Int, Int>> {
        if (tradingSlots.isBlank()) return emptyList()
        return tradingSlots.split(',').mapNotNull { token ->
            val parts = token.trim().split('-')
            if (parts.size != 2) return@mapNotNull null
            val f = parts[0].trim().toIntOrNull()?.coerceIn(0, 23) ?: return@mapNotNull null
            val t = parts[1].trim().toIntOrNull()?.coerceIn(0, 24) ?: return@mapNotNull null
            if (f == t) null else f to t
        }.distinct()
    }

    fun theoreticalCombinations(): Long {
        fun count(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.size.coerceAtLeast(1).toLong()
        val slots = parsedTradingSlots()
        val winCount = when {
            slots.isNotEmpty() && exactHoursOnly -> slots.size.toLong()
            slots.isNotEmpty() -> slots.size.toLong() * count(windowsRange)
            exactHoursOnly -> 1L
            else -> count(windowsRange)
        }
        return count(timeframesRange) * count(capsRange) * count(rrRange) * count(stopsRange) *
            count(atrRange) * count(beRange) * winCount * count(modesRange) *
            count(filtersRange) * count(directionRange) * count(emaPairsRange) * count(levelsRange) *
            count(wickTicksRange) * count(daysRange) * count(levelsInSessionRange) * count(priceSideRange)
    }
}

@Immutable
data class ForwardCalendarDay(
    val date: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val beCount: Int,
    val netPnl: Double,
    val brokerPnl: Double
)

@Immutable
data class ForwardCalendarMonth(
    val ym: String,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val beCount: Int,
    val winRate: Double,
    val netPnl: Double,
    val brokerPnl: Double,
    val maxDayLoss: Double,
    val days: List<ForwardCalendarDay>
)

@Immutable
data class ForwardStrategyReport(
    val id: String,
    val label: String,
    val params: NoWickPresetParams,
    val metrics: NoWickPeriodMetrics,
    val months: List<ForwardCalendarMonth>
)

@Immutable
data class ForwardTestResult(
    val startDate: String,
    val endDate: String,
    val mode: String,
    val strategies: List<ForwardStrategyReport>,
    val combinedMetrics: NoWickPeriodMetrics?,
    val combinedMonths: List<ForwardCalendarMonth>
)

@Immutable
data class NoWickPresetParams(
    val id: String,
    val step: Int,
    val mode: String,
    val startHour: Int,
    val endHour: Int,
    val cap: Int,
    val rr: Double,
    val stopAtr: Double,
    val atrLen: Int,
    val beR: Double,
    val filter: String,
    val directionEma: Int,
    val fastEma: Int,
    val slowEma: Int,
    val levels: Int,
    val wickTicks: Int,
    val days: String,
    val levelsOnly: Boolean,
    val priceSide: Boolean
) {
    val label: String
        get() = "${step}m · %02d:00–%02d:00 IST · $mode · $cap/d · ${rr}R · SL ${stopAtr}ATR · BE ${if (beR > 0) "${beR}R" else "off"} · $filter · EMA $directionEma/$fastEma/$slowEma".format(startHour, endHour)
}

@Immutable
data class JournalEdgeComponents(
    val winRate: Double,
    val profitFactor: Double,
    val avgWinLoss: Double,
    val drawdown: Double,
    val recovery: Double,
    val consistency: Double
)

@Immutable
data class JournalEdgeScore(
    val score: Double,
    val components: JournalEdgeComponents
)

@Immutable
data class MatrixMonthRow(
    val month: String,
    val pnl: Double,
    val brokerPnl: Double,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val be: Int
)

@Immutable
data class MatrixHourRow(
    val hourIst: Int,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val net: Double
)

@Immutable
data class NoWickPeriodMetrics(
    val periodName: String,
    val positiveMonths: Int,
    val completeMonths: Int,
    val positiveFraction: Double,
    val net: Double,
    val brokerNet: Double,
    val brokerDrawdown: Double,
    val winRate: Double,
    val profitFactor: Double,
    val losingStreak: Int,
    val trades: Int,
    val beCount: Int,
    val maxEntriesPerDay: Int,
    val averagePerActiveDay: Double,
    val feasible: Boolean,
    val reasons: List<String>,
    val edge: JournalEdgeScore,
    val curve: List<EquityPoint>,
    val monthlyRows: List<MatrixMonthRow>,
    val hourlyRows: List<MatrixHourRow>
)

enum class MatrixPeriodFilter(val label: String) {
    SCREEN("Screening (1Y)"),
    TRAIN("Training (3Y)"),
    VALIDATION("Validation (1Y)"),
    HOLDOUT("Holdout (1Y)"),
    FULL("Full (5Y)")
}

enum class MatrixStatusFilter(val label: String) {
    ALL("All sampled"),
    VALIDATION("Validated finalists"),
    FROZEN("Frozen holdout"),
    PASS("Passed all checks"),
    FAIL("Failed checks")
}

@Immutable
data class NoWickRiskAudit(
    val worstDailyLoss: Double,
    val overallBreach: Boolean,
    val dailyBreaches: Int,
    val maxEntriesInDay: Int,
    val feasible: Boolean
)

@Immutable
data class NoWickCandidateResult(
    val rank: Int,
    val timeframeMinutes: Int,
    val startHourIst: Int,
    val endHourIst: Int,
    val dailyCap: Int,
    val trades: Int,
    val wins: Int,
    val losses: Int,
    val beCount: Int,
    val winRate: Double,
    val netPnl: Double,
    val profitFactor: Double,
    val maxDrawdown: Double,
    val positiveMonths: Int,
    val completeMonths: Int,
    val positiveFraction: Double,
    val audit: NoWickRiskAudit,
    val preset: NoWickPresetParams? = null,
    val screen: NoWickPeriodMetrics? = null,
    val train: NoWickPeriodMetrics? = null,
    val validation: NoWickPeriodMetrics? = null,
    val holdout: NoWickPeriodMetrics? = null,
    val full: NoWickPeriodMetrics? = null,
    val isFrozen: Boolean = false,
    val sampleTrades: List<RawTradeLeg> = emptyList()
)

@Immutable
data class ParameterStabilityRow(
    val parameter: String,
    val value: String,
    val samples: Int,
    val feasibleCount: Int,
    val positiveFraction: Double,
    val avgEdgeScore: Double
)

@Immutable
data class CombinedPresetResult(
    val id: String,
    val presets: List<String>,
    val presetParams: List<NoWickPresetParams>,
    val mode: String,
    /** Full 5Y combined metrics (for equity curve and overall stats) */
    val metrics: NoWickPeriodMetrics,
    /** Training period metrics (first ~4Y used to select the combination) */
    val trainMetrics: NoWickPeriodMetrics? = null,
    /** Forward-test holdout metrics (final ~1Y, never seen during selection) */
    val holdoutMetrics: NoWickPeriodMetrics? = null,
    val sampleTrades: List<RawTradeLeg>
)

@Immutable
data class SavedMatrixPreset(
    val id: String,
    val name: String,
    val isCombined: Boolean,
    val summary: String,
    val pineCode: String,
    val savedAtMs: Long
)

@Immutable
data class SavedPineScript(
    val id: String,
    val name: String,
    val kind: String,
    val code: String,
    val subtitle: String,
    val createdAtMs: Long
)

@Immutable
data class PendingApplyPreset(
    val name: String,
    val subtitle: String,
    val pineCode: String,
    val rawLegs: List<RawTradeLeg>,
    val isCombined: Boolean,
    val presetParams: List<NoWickPresetParams> = emptyList()
)

@Immutable
data class ChartScriptAttachment(
    val id: String,
    val name: String,
    val subtitle: String,
    val kind: String = "strategy", // "strategy" or "indicator"
    val pineCode: String = "",
    val visible: Boolean = true,
    val showStats: Boolean = true,
    val showBoxes: Boolean = true,
    val positions: List<AccountedPosition> = emptyList(),
    val openLegs: List<RawTradeLeg> = emptyList(),
    val boxes: List<SessionBox> = emptyList(),
    val plans: List<ZonePlan> = emptyList(),
    val stats: StrategyStats? = null,
    val template: StrategyPresetTemplate? = null,
    val customScriptId: String? = null,
    val isMatrixPreset: Boolean = false,
    val matrixParams: List<NoWickPresetParams> = emptyList()
)

@Immutable
data class MarketCoverageRecord(
    val symbol: String,
    val complete: Boolean,
    val status: String,
    val activeCandles: Int,
    val inactiveSourceRecords: Int,
    val downloadedDays: Int,
    val requestedDays: Int,
    val firstUtc: String,
    val lastUtc: String,
    val unknownMinutes: Int,
    val note: String
)

@Immutable
data class CandleCorrectionRecord(
    val startMs: Long,
    val utc: String,
    val ist: String,
    val originalOhlc: List<Double>,
    val correctedOhlc: List<Double>,
    val agreement: Boolean,
    val sourceUrl: String
)

@Immutable
data class DataProvenance(
    val exchange: String,
    val symbol: String,
    val startUtc: String,
    val endUtc: String,
    val totalMinutes: Int,
    val verifiedIntrabarMinutes: Int,
    val intrabarDays: Int,
    val missingMinutes: Int,
    val gapDescription: String,
    val earlyCloses: List<String>,
    val corrections: List<CandleCorrectionRecord>
)

@Immutable
data class PreservedAuditRecord(
    val title: String,
    val presetId: String,
    val scriptSha256: String,
    val dateRange: String,
    val reportedNet: Double,
    val brokerNet: Double,
    val closedTrades: Int,
    val winRate: Double,
    val winRateConvention: String,
    val profitFactor: Double,
    val drawdown: Double,
    val reconciliationDiff: String,
    val notes: String
)

@Immutable
data class PreTradeFilterSummary(
    val which: String,
    val rule: String,
    val before: PeriodMetricSnapshot,
    val after: PeriodMetricSnapshot,
    val actualBrokerNet: Double,
    val removedPositions: Int,
    val removedLosses: Int,
    val removedWins: Int,
    val lossDollarsAvoided: Double,
    val profitDollarsMissed: Double,
    val newPositions: Int,
    val newPositionPnl: Double,
    val trainBefore: PeriodMetricSnapshot?,
    val trainAfter: PeriodMetricSnapshot?,
    val valBefore: PeriodMetricSnapshot?,
    val valAfter: PeriodMetricSnapshot?,
    val finalBefore: PeriodMetricSnapshot?,
    val finalAfter: PeriodMetricSnapshot?
)

@Immutable
data class PreTradeCase(
    val orderId: String,
    val entryUtc: String,
    val entryIst: String,
    val zone: String,
    val outcome: String,
    val reportedPnl: Double,
    val brokerPnl: Double,
    val category: String,
    val wideGapWouldSkip: Boolean,
    val gapRangePct: Double,
    val entryAgeMin: Int,
    val atrPct: Double,
    val momentum15Atr: Double
)

@Immutable
data class StrategyRunPayload(
    val label: String,
    val scriptSha256: String,
    val fromUtc: String,
    val toUtc: String,
    val boxes: List<SessionBox>,
    val plans: List<ZonePlan>,
    val rawLegs: List<RawTradeLeg>,
    val brokerEngineDrawdown: Double?
)

@Immutable
data class PineAssetFile(
    val fileName: String,
    val assetPath: String,
    val title: String,
    val version: String,
    val lineCount: Int,
    val byteSize: Int
)

/**
 * Compact primitive column store for the full 5-year 1-minute BTCUSDT archive (~2.63M bars).
 * Prices are stored as integer cents (1 USD = 100 cents), avoiding millions of heap Candle objects.
 */
class PackedMinuteArchive(
    val openMs: LongArray,
    val openCents: IntArray,
    val highCents: IntArray,
    val lowCents: IntArray,
    val closeCents: IntArray,
    val priceScale: Int = 100,
    val tickVolumes: IntArray? = null,
    val spreadPoints: IntArray? = null,
    val realVolumes: IntArray? = null
) {
    val size: Int get() = openMs.size
    val firstMs: Long get() = if (openMs.isNotEmpty()) openMs[0] else 0L
    val lastMs: Long get() = if (openMs.isNotEmpty()) openMs[openMs.lastIndex] else 0L
}

// =====================================================================
// Prop Firm Monte Carlo Simulator (LuxAlgo prop-firm-sim port)
// =====================================================================

enum class PropFirmMaxLossMode(val label: String) {
    STATIC("Static (Initial Balance)"),
    EOD_TRAILING("EOD Trailing High"),
    INTRADAY_TRAILING("Intraday Peak Trailing"),
    TRAILING_LOCK_BE("Trailing (Locks at BE)")
}

enum class PropFirmSizingBasis(val label: String) {
    NORMALIZED_R_RISK_PCT("Normalized R-Multiple (Risk %)"),
    STRATEGY_ACTUAL_PNL("Strategy Actual P&L ($)")
}

@Immutable
data class PropFirmRulesPreset(
    val id: String,
    val name: String,
    val category: String,
    val accountSize: Double = 100_000.0,
    val phasesCount: Int = 2,
    val phase1TargetPct: Double = 10.0,
    val phase2TargetPct: Double = 5.0,
    val phase3TargetPct: Double = 5.0,
    val maxLossPct: Double = 10.0,
    val maxLossMode: PropFirmMaxLossMode = PropFirmMaxLossMode.STATIC,
    val dailyLossPct: Double = 5.0,
    val minTradingDays: Int = 4,
    val maxTradingDays: Int = 0, // 0 = unlimited
    val challengeFeeUsd: Double = 540.0,
    val refundFeeOnPass: Boolean = true,
    val fundedTargetPayoutPct: Double = 5.0,
    val profitSplitPct: Double = 80.0
)

@Immutable
data class PropFirmSimConfig(
    val presetId: String = "custom",
    val accountSize: Double = 100_000.0,
    val phasesCount: Int = 1,
    val phase1TargetPct: Double = 5.0,
    val phase2TargetPct: Double = 5.0,
    val phase3TargetPct: Double = 5.0,
    val maxLossPct: Double = 3.0,
    val maxLossMode: PropFirmMaxLossMode = PropFirmMaxLossMode.STATIC,
    val dailyLossPct: Double = 1.0,
    val minTradingDays: Int = 0,
    val maxTradingDays: Int = 0,
    val challengeFeeUsd: Double = 100.0,
    val refundFeeOnPass: Boolean = true,
    val fundedTargetPayoutPct: Double = 5.0,
    val profitSplitPct: Double = 85.0,
    val sizingBasis: PropFirmSizingBasis = PropFirmSizingBasis.NORMALIZED_R_RISK_PCT,
    val riskPerTradePct: Double = 1.0,
    val simulationsCount: Int = 10_000,
    val seed: Long = 42L,
    val blockSize: Int = 5,
    val runRiskSweep: Boolean = true,
    val manualWinRatePct: Double = 40.0,
    val manualAvgWinR: Double = 2.0,
    val manualAvgLossR: Double = 1.0,
    val manualTradesPerDay: Double = 2.5
) {
    fun applyPreset(p: PropFirmRulesPreset): PropFirmSimConfig = copy(
        presetId = p.id,
        accountSize = p.accountSize,
        phasesCount = p.phasesCount,
        phase1TargetPct = p.phase1TargetPct,
        phase2TargetPct = p.phase2TargetPct,
        phase3TargetPct = p.phase3TargetPct,
        maxLossPct = p.maxLossPct,
        maxLossMode = p.maxLossMode,
        dailyLossPct = p.dailyLossPct,
        minTradingDays = p.minTradingDays,
        maxTradingDays = p.maxTradingDays,
        challengeFeeUsd = p.challengeFeeUsd,
        refundFeeOnPass = p.refundFeeOnPass,
        fundedTargetPayoutPct = p.fundedTargetPayoutPct,
        profitSplitPct = p.profitSplitPct
    )
}

@Immutable
data class PropFirmSourceOption(
    val id: String,
    val label: String,
    val group: String,
    val detail: String
)

@Immutable
data class PropFirmRiskSweepPoint(
    val riskPct: Double,
    val passRatePct: Double,
    val expectedValueUsd: Double,
    val expectedAttempts: Double,
    val medianDays: Int,
    val fundedSurvivalPct: Double
)

@Immutable
data class PropFirmSimResult(
    val sourceId: String,
    val sourceLabel: String,
    val tradeCount: Int,
    val winRatePct: Double,
    val avgWinR: Double,
    val avgLossR: Double,
    val tradesPerDay: Double,
    val passRatePct: Double,
    val passRateCiLowPct: Double,
    val passRateCiHighPct: Double,
    val phase1PassPct: Double,
    val phase2PassPct: Double,
    val phase3PassPct: Double,
    val expectedAttempts: Double,
    val expectedCostUsd: Double,
    val expectedValueUsd: Double,
    val medianDaysToFund: Int,
    val fundedPayoutRatePct: Double,
    val dailyBreachPct: Double,
    val maxDdBreachPct: Double,
    val timeBreachPct: Double,
    val samplePassedPaths: List<List<Double>>,
    val sampleFailedPaths: List<List<Double>>,
    val p5Path: List<Double>,
    val p50Path: List<Double>,
    val p95Path: List<Double>,
    val riskSweep: List<PropFirmRiskSweepPoint>,
    val optimalRiskPct: Double?,
    val durationMs: Long
)

data class FiveEmaConfig(
    val emaLength: Int = 5,
    val shortTimeframeMinutes: Int = 5,
    val buyTimeframeMinutes: Int = 15,
    val longsEnabled: Boolean = true,
    val shortsEnabled: Boolean = true,
    val rewardRisk: Double = 5.0,
    val pendingExpiry: Int = 3,
    val dailyMaxEntries: Int = 5,
    val sizingMode: String = "Risk per trade",
    val orderQuantity: Double = 0.10,
    val riskPerTrade: Double = 100.0,
    val quantityStep: Double = 0.001,
    val moveStopToBreakEven: Boolean = false,
    val breakEvenTriggerR: Double = 1.0,
    val enableTrailingStop: Boolean = false,
    val trailStartR: Double = 1.0,
    val trailingDistance: Double = 1.0,
    val startDate: String = "",
    val endDate: String = "",
    val useIntrabar1m: Boolean = true,
    val weekdaysOnly: Boolean = false,
    val tickSize: Double = 0.01,
    val commissionPercent: Double = 0.0,
    val spreadPoints: Double = 30.0,
    val sessionFilter: String = "ALL",
    val maxSpreadPctOfRisk: Double = 0.0,
    val minAtrMult: Double = 0.0,
    val maxAtrMult: Double = 0.0,
    val useHtfTrend: Boolean = false,
    val htfTimeframeMinutes: Int = 60,
    val htfEmaLength: Int = 100,
    val minEmaGapAtr: Double = 0.0,
    val minBodyPct: Double = 0.0,
    val dailyMaxLosses: Int = 0,
    val minVolMult: Double = 0.0,
    val slCushionR: Double = 0.0,
    val tpTrimR: Double = 0.0,
    val beOverrideMode: String = "NONE",
    val beLockTriggerR: Double = 2.0,
    val beLockProfitR: Double = 1.5,
    val allowedDays: String = "",
    val slReentryCandles: Int = 0
)

data class FiveEmaMatrixConfig(
    val emaLengthsRange: String = "3,5,8,10,13",
    val tfPairsRange: String = "5/15,5/30,15/15,15/30,15/60",
    val rrRange: String = "2.0,3.0,4.0,5.0,6.0",
    val pendingExpiryRange: String = "1,2,3,5,8",
    val directionsRange: String = "BOTH",
    val moveBeRange: String = "false,true",
    val beTriggerRRange: String = "1.0,1.5,2.0,3.0",
    val enableTrailRange: String = "false",
    val trailStartRRange: String = "1.0",
    val trailingDistRange: String = "1.0",
    val sessionFiltersRange: String = "ALL,LDN_NY,LONDON,NY",
    val dailyMaxEntriesRange: String = "2,3,5,8,10",
    val startDate: String = "",
    val endDate: String = "",
    val orderQuantity: Double = 0.10,
    val riskPerTrade: Double = 100.0,
    val quantityStep: Double = 0.001,
    val useIntrabar1m: Boolean = true,
    val weekdaysOnly: Boolean = false,
    val tickSize: Double = 0.01,
    val commissionPercent: Double = 0.0,
    val spreadPoints: Double = 30.0,
    val htfTrendRange: String = "false,true",
    val htfTimeframesRange: String = "30,60,120,240",
    val htfEmaLengthsRange: String = "20,50,100,200",
    val dailyMaxLossesRange: String = "0,1,2,3,4",
    val slReentryCandlesRange: String = "0,1,2",
    val budget: Int = 20000
)

data class FiveEmaCandidateResult(
    val rank: Int,
    val name: String,
    val emaLength: Int,
    val shortTimeframeMinutes: Int,
    val buyTimeframeMinutes: Int,
    val rewardRisk: Double,
    val pendingExpiry: Int,
    val directionMode: String,
    val moveStopToBreakEven: Boolean,
    val breakEvenTriggerR: Double,
    val enableTrailingStop: Boolean,
    val trailStartR: Double,
    val trailingDistance: Double,
    val sessionFilter: String,
    val dailyMaxEntries: Int,
    val maxSpreadPctOfRisk: Double = 0.0,
    val minAtrMult: Double = 0.0,
    val maxAtrMult: Double = 0.0,
    val useHtfTrend: Boolean = false,
    val htfTimeframeMinutes: Int = 60,
    val htfEmaLength: Int = 100,
    val minEmaGapAtr: Double = 0.0,
    val minBodyPct: Double = 0.0,
    val dailyMaxLosses: Int = 0,
    val minVolMult: Double = 0.0,
    val slReentryCandles: Int = 0,
    val all: PeriodMetricSnapshot,
    val train: PeriodMetricSnapshot,
    val validation: PeriodMetricSnapshot,
    val holdout: PeriodMetricSnapshot
) {
    fun toConfig(base: FiveEmaConfig): FiveEmaConfig = base.copy(
        emaLength = emaLength,
        shortTimeframeMinutes = shortTimeframeMinutes,
        buyTimeframeMinutes = buyTimeframeMinutes,
        longsEnabled = directionMode != "SHORT",
        shortsEnabled = directionMode != "LONG",
        rewardRisk = rewardRisk,
        pendingExpiry = pendingExpiry,
        moveStopToBreakEven = moveStopToBreakEven,
        breakEvenTriggerR = breakEvenTriggerR,
        enableTrailingStop = enableTrailingStop,
        trailStartR = trailStartR,
        trailingDistance = trailingDistance,
        sessionFilter = sessionFilter,
        dailyMaxEntries = dailyMaxEntries,
        maxSpreadPctOfRisk = maxSpreadPctOfRisk,
        minAtrMult = minAtrMult,
        maxAtrMult = maxAtrMult,
        useHtfTrend = useHtfTrend,
        htfTimeframeMinutes = htfTimeframeMinutes,
        htfEmaLength = htfEmaLength,
        minEmaGapAtr = minEmaGapAtr,
        minBodyPct = minBodyPct,
        dailyMaxLosses = dailyMaxLosses,
        minVolMult = minVolMult,
        slReentryCandles = slReentryCandles
    )
}

@Immutable
data class SavedComboStrategy(
    val id: String,
    val name: String,
    val baseScriptId: String,
    val baseScriptName: String,
    val symbol: MarketSymbol,
    val pineCode: String,
    val excludedWeekdays: Set<String> = emptySet(),
    val excludedHours: Set<Int> = emptySet(),
    val skipNewsDays: Boolean = false,
    val directionFilter: String = "BOTH",
    val slCushionR: Double = 0.0,
    val tpTrimR: Double = 0.0,
    val beOverrideMode: String = "NONE",
    val beLockTriggerR: Double = 3.0,
    val beLockProfitR: Double = 1.0,
    val includedZones: Set<String> = setOf("A", "B", "C", "D"),
    val excludeWeekends: Boolean = false,
    val netPnl: Double = 0.0,
    val winRate: Double = 0.0,
    val profitFactor: Double = 0.0,
    val maxDd: Double = 0.0,
    val tradesCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class PeakEndSummary(
    val title: String,
    val headlineMetric: String,
    val badgeText: String,
    val summaryLine: String,
    val disciplineNote: String,
    val nextActionLabel: String = "View",
    val nextDestination: WorkspaceDestination? = null,
    val isPositive: Boolean = true
)


