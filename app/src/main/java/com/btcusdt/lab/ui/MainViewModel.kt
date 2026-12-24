package com.btcusdt.lab.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.btcusdt.lab.alerts.PriceTouchNotifier
import com.btcusdt.lab.alerts.TokyoBackgroundScheduler
import com.btcusdt.lab.data.BinanceWebSocketClient
import com.btcusdt.lab.data.LiveKlineTick
import com.btcusdt.lab.data.MetaApiClient
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.engine.ComputedIndicators
import com.btcusdt.lab.engine.IndicatorEngine
import com.btcusdt.lab.engine.IndicatorSettings
import com.btcusdt.lab.engine.NoWickMatrixEngine
import com.btcusdt.lab.engine.PaperOrderType
import com.btcusdt.lab.engine.PineInputDef
import com.btcusdt.lab.engine.PineInputParser
import com.btcusdt.lab.engine.PinePlotSeries
import com.btcusdt.lab.engine.PineTsWebViewEngine
import com.btcusdt.lab.engine.ReplayPaperEngine
import com.btcusdt.lab.engine.ReplayState
import com.btcusdt.lab.engine.StrategySimulator
import com.btcusdt.lab.engine.TokyoPlanEngine
import com.btcusdt.lab.engine.IstGoldFibSbmEngine
import com.btcusdt.lab.engine.Xau1400FibEngine
import com.btcusdt.lab.model.CustomThemePalette
import com.btcusdt.lab.widget.BtcLabWidgetProvider
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.BrokerBasisState
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.EdgeDecayReport
import com.btcusdt.lab.model.ShadowInterventionRecord
import com.btcusdt.lab.model.ChartScriptAttachment
import com.btcusdt.lab.model.Mt5AutoStatus
import com.btcusdt.lab.model.ChartType
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.DataProvenance
import com.btcusdt.lab.model.ForwardTestResult
import com.btcusdt.lab.model.FourZoneConfig
import com.btcusdt.lab.model.HeatmapData
import com.btcusdt.lab.model.JournalNote
import com.btcusdt.lab.model.LayerVisibility
import com.btcusdt.lab.model.MarketCoverageRecord
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.Mt5MetaApiConfig
import com.btcusdt.lab.model.Mt5Snapshot
import com.btcusdt.lab.model.NoWickBenchmarkRecord
import com.btcusdt.lab.model.NoWickCandidateResult
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.model.OptimizerCandidate
import com.btcusdt.lab.model.ParameterStabilityRow
import com.btcusdt.lab.model.PendingApplyPreset
import com.btcusdt.lab.model.PineAssetFile
import com.btcusdt.lab.model.PresetComparisonResult
import com.btcusdt.lab.model.PreservedAuditRecord
import com.btcusdt.lab.model.PriceAlert
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SavedMatrixPreset
import com.btcusdt.lab.model.SavedPineScript
import com.btcusdt.lab.model.SessionBox
import com.btcusdt.lab.model.StrategyPresetTemplate
import com.btcusdt.lab.model.StrategyRunPayload
import com.btcusdt.lab.model.StrategyStats
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.Timeframe
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.TokyoAlertsConfig
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.model.StrategyAdvisorConfig
import com.btcusdt.lab.model.StrategyAdvisorResult
import com.btcusdt.lab.model.AdvisorStage
import com.btcusdt.lab.model.ZonePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.max

data class ExportRequest(
    val fileName: String,
    val mimeType: String,
    val content: String
)

@androidx.compose.runtime.Immutable
data class LabUiState(
    val isBooting: Boolean = true,
    val bootError: String? = null,
    val destination: WorkspaceDestination = WorkspaceDestination.MARKET,
    val isChartFullscreen: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK_NAVY,
    val timezoneMode: TimezoneMode = TimezoneMode.IST,
    val activeTimeframe: Timeframe = Timeframe.H1,
    val activeSymbol: MarketSymbol = MarketSymbol.NAS100,
    val chartType: ChartType = ChartType.CANDLE,
    val layers: LayerVisibility = LayerVisibility(),

    // Market candle data + Vela drawing tools
    val hourlyCandles: List<Candle> = emptyList(),
    val displayCandles: List<Candle> = emptyList(),
    val live5mCandles: List<Candle> = emptyList(),
    val live30mCandles: List<Candle> = emptyList(),
    val minuteArchive: com.btcusdt.lab.model.PackedMinuteArchive? = null,
    val isLiveSyncing: Boolean = false,
    val syncStatusText: String = "Archive ready",
    val lastSyncedPrice: Double? = null,
    val priceChange24hPct: Double? = null,
    val activeDrawingTool: VelaDrawingTool = VelaDrawingTool.CURSOR,
    val showDrawingToolbar: Boolean = false,
    val userDrawings: List<VelaDrawing> = emptyList(),
    val marketCoverages: List<MarketCoverageRecord> = emptyList(),

    // Active Strategy Overlay + Tester state
    val activeRunLabel: String = "Selected Partial (5Y PineTS Run)",
    val activeScriptSha256: String = "",
    val boxes: List<SessionBox> = emptyList(),
    val plans: List<ZonePlan> = emptyList(),
    val allPositions: List<AccountedPosition> = emptyList(),
    val openLegs: List<RawTradeLeg> = emptyList(),
    val openPositionsCount: Int = 0,
    val brokerEngineDrawdown: Double? = null,
    val includedZones: Set<String> = setOf("A", "B", "C", "D"),
    val excludeWeekends: Boolean = false,
    val perfExcludedWeekdays: Set<String> = emptySet(),
    val perfExcludedHours: Set<Int> = emptySet(),
    val perfSkipNewsDays: Boolean = false,
    val perfDirectionFilter: String = "BOTH",
    val perfSlCushionR: Double = 0.0,
    val perfTpTrimR: Double = 0.0,
    val beOverrideMode: String = "NONE",
    val beLockTriggerR: Double = 3.0,
    val beLockProfitR: Double = 1.0,
    val tlNativePreset: String = "Auto / symbol",
    val tlNativeMatrixRows: List<com.btcusdt.lab.engine.TlNativeMatrixRow> = emptyList(),
    val isRunningTlNativeMatrix: Boolean = false,
    val stats: StrategyStats? = null,
    val isCustomMatrixApplied: Boolean = false,
    val activeSimNativeFiveEma: Boolean = false,
    val activeRawFiveEmaPositions: List<AccountedPosition> = emptyList(),

    // Market focus signals (monotonically incremented request IDs)
    val jumpToTimeMs: Long? = null,
    val jumpVisibleBars: Float? = null,
    val jumpNonce: Int = 0,
    val latestNonce: Int = 0,
    val focusedPosition: AccountedPosition? = null,
    val showSessionJumpSheet: Boolean = false,

    // Pine Editor & Strategy Runner state
    val selectedTemplate: StrategyPresetTemplate = StrategyPresetTemplate.SELECTED_PARTIAL,
    val savedPineCode: String = "",
    val parsedPineInputs: List<PineInputDef> = emptyList(),
    val pineInputValues: Map<String, String> = emptyMap(),
    val usePineTsVm: Boolean = true,
    val barMagnifierEnabled: Boolean = false,
    val pinePlots: List<PinePlotSeries> = emptyList(),
    val hourBucketSize: Int = 2,
    val excludedHours: Set<Int> = emptySet(),
    val editorConfig: FourZoneConfig = FourZoneConfig(),
    val isRunningStrategy: Boolean = false,
    val strategyRunProgress: Float = 0f,
    val strategyRunMessage: String? = null,
    val matrixComparisonResults: List<PresetComparisonResult> = emptyList(),

    // Optimizer Matrix
    val optimizerCandidates: List<OptimizerCandidate> = emptyList(),
    val selectedOptimizerIndex: Int = 0,
    val fourZoneMatrixConfig: com.btcusdt.lab.model.FourZoneMatrixConfig = com.btcusdt.lab.model.FourZoneMatrixConfig(),
    val fourZoneLiveCandidates: List<OptimizerCandidate> = emptyList(),
    val isRunningFourZoneMatrix: Boolean = false,
    val fourZoneMatrixProgress: Float = 0f,
    val fourZoneMatrixStatus: String = "",
    // EMA Sweep Trail Matrix
    val sweepMatrixConfig: com.btcusdt.lab.model.SweepMatrixConfig = com.btcusdt.lab.model.SweepMatrixConfig(),
    val sweepMatrixResults: List<com.btcusdt.lab.model.SweepCandidateResult> = emptyList(),
    val isRunningSweepMatrix: Boolean = false,
    val sweepMatrixProgress: Float = 0f,
    val sweepMatrixStatus: String = "",
    // AI Assistant (Auditor & Pine Generator)
    val aiBusy: Boolean = false,
    val aiReportTitle: String = "",
    val aiReportText: String = "",
    val aiReportProvider: String = "",
    val showAiDialog: Boolean = false,

    // Research Lab
    val researchConfig: FourZoneConfig = FourZoneConfig(name = "Custom Research Variant"),
    val researchStats: StrategyStats? = null,
    val researchPayload: StrategyRunPayload? = null,
    val isRunningResearch: Boolean = false,
    val researchProgress: Float = 0f,
    val heatmapData: HeatmapData? = null,
    val isRunningHeatmap: Boolean = false,
    val baselineP05Stats: StrategyStats? = null,
    val baselineBeOffStats: StrategyStats? = null,

    // Unified Matrix Lab + Run Cache
    val selectedMatrixScript: com.btcusdt.lab.model.MatrixScriptOption = com.btcusdt.lab.model.MatrixScriptOption.NO_WICK,
    val matrixRunLogs: List<com.btcusdt.lab.model.MatrixRunLogEntry> = emptyList(),
    val lastMatrixCacheHit: Boolean = false,

    // Liquidity Sweep Breakout Strategy
    val liquiditySweepSymbol: MarketSymbol = MarketSymbol.BTCUSDT,
    val liquiditySweepConfig: com.btcusdt.lab.model.LiquiditySweepConfig = com.btcusdt.lab.model.LiquiditySweepConfig(),
    val liquiditySweepMatrixConfig: com.btcusdt.lab.model.LiquiditySweepMatrixConfig = com.btcusdt.lab.model.LiquiditySweepMatrixConfig(),
    val liquiditySweepResults: List<com.btcusdt.lab.model.LiquiditySweepCandidateResult> = emptyList(),
    val liquiditySweepSingleStats: StrategyStats? = null,
    val fiveEmaSymbol: MarketSymbol = MarketSymbol.NAS100,
    val fiveEmaConfig: com.btcusdt.lab.model.FiveEmaConfig = com.btcusdt.lab.model.FiveEmaConfig(),
    val fiveEmaMatrixConfig: com.btcusdt.lab.model.FiveEmaMatrixConfig = com.btcusdt.lab.model.FiveEmaMatrixConfig(),
    val fiveEmaResults: List<com.btcusdt.lab.model.FiveEmaCandidateResult> = emptyList(),
    val isRunningFiveEma: Boolean = false,
    val fiveEmaProgress: Float = 0f,
    val fiveEmaStatus: String = "",
    val fiveEmaSingleStats: StrategyStats? = null,
    // Pure 5-EMA Rule Lab & AI Coach
    val ruleLabReport: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabReport? = null,
    val ruleLabAllReports: List<com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabReport> = emptyList(),
    val ruleLabVerdictGoal: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.VerdictGoal = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.VerdictGoal.FUNDED_SAFE,
    val ruleLabFinalVerdict: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.FinalVerdict? = null,
    val ruleLabSelectedKey: String? = null,
    val ruleLabPendingExpiry: Int = 1,
    val isRunningRuleLab: Boolean = false,
    val ruleLabProgress: Float = 0f,
    val ruleLabStatus: String = "",
    val ruleLabChatMessages: List<com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabChatMessage> = emptyList(),
    val isRuleLabChatBusy: Boolean = false,
    val savedComboStrategies: List<com.btcusdt.lab.model.SavedComboStrategy> = emptyList(),
    val silverBullet: com.btcusdt.lab.model.SilverState = com.btcusdt.lab.model.SilverState(),
    val supertrend: com.btcusdt.lab.model.SupertrendState = com.btcusdt.lab.model.SupertrendState(),
    val doji: com.btcusdt.lab.model.DojiState = com.btcusdt.lab.model.DojiState(),
    // Offline ordered-pipeline Strategy Advisor
    val strategyAdvisorConfig: com.btcusdt.lab.model.StrategyAdvisorConfig = com.btcusdt.lab.model.StrategyAdvisorConfig(),
    val strategyAdvisorResults: List<com.btcusdt.lab.model.StrategyAdvisorResult> = emptyList(),
    val savedStrategyAdvisorResults: List<com.btcusdt.lab.model.StrategyAdvisorResult> = emptyList(),
    val isRunningStrategyAdvisor: Boolean = false,
    val strategyAdvisorProgress: Float = 0f,
    val strategyAdvisorStatus: String = "",
    val strategyAdvisorReport: String = "",
    val isRunningLiquiditySweep: Boolean = false,
    val liquiditySweepProgress: Float = 0f,
    val liquiditySweepStatus: String = "",
    val liquiditySweepArchiveInfo: String = "",

    // Prop Firm Monte Carlo Simulator (LuxAlgo prop-firm-sim)
    val propFirmConfig: com.btcusdt.lab.model.PropFirmSimConfig = com.btcusdt.lab.model.PropFirmSimConfig(),
    val propFirmSourceId: String = "ACTIVE_TESTER",
    val propFirmResult: com.btcusdt.lab.model.PropFirmSimResult? = null,
    val isRunningPropFirm: Boolean = false,
    val propFirmStatus: String = "",

    // No-Wick Matrix
    val noWickBenchmarks: List<NoWickBenchmarkRecord> = emptyList(),
    val noWickSearchConfig: NoWickSearchConfig = NoWickSearchConfig(),
    val noWickCandidates: List<NoWickCandidateResult> = emptyList(),
    val noWickStability: List<ParameterStabilityRow> = emptyList(),
    val combinedPresets: List<CombinedPresetResult> = emptyList(),
    val savedMatrixPresets: List<SavedMatrixPreset> = emptyList(),
    val isRunningMatrix: Boolean = false,
    val matrixProgress: Float = 0f,
    val matrixStatusMessage: String? = null,
    val pendingApplyPreset: PendingApplyPreset? = null,
    val minuteArchiveBarsCount: Int = 0,
    val minuteArchiveStartMs: Long = 0L,
    val minuteArchiveEndMs: Long = 0L,
    val isSyncingMinuteArchive: Boolean = false,
    val minuteArchiveStatus: String = "FundingPips MT5 M1 archive",

    // Custom Saved Pine Scripts (from Matrix or Add Script)
    val customPineScripts: List<SavedPineScript> = emptyList(),
    val activeCustomScriptId: String? = null,
    val savedScriptStats: Map<String, StrategyStats> = emptyMap(),
    val runnerLiveStats: Map<String, StrategyStats> = emptyMap(),
    val runnerEdgeHealth: Map<String, EdgeDecayReport> = emptyMap(),
    val lastStrategySyncLabel: String = "",

    // TradingView-style Chart Scripts Legend (top-left under OHLC)
    val chartScripts: List<ChartScriptAttachment> = emptyList(),
    val isScriptsLegendExpanded: Boolean = false,
    val settingsTargetChartScriptId: String? = null,

    // Real-time WebSocket, Indicators, Replay Paper Trader, Macro Events, Custom Theme & Price Push
    val wsConnected: Boolean = false,
    val wsStatusText: String = "WS idle",
    val indicatorSettings: IndicatorSettings = IndicatorSettings(),
    val computedIndicators: ComputedIndicators = ComputedIndicators(),
    val replayState: ReplayState = ReplayState(),
    val snapToOhlc: Boolean = false,
    val showMacroEvents: Boolean = true,
    val customThemePalette: CustomThemePalette = CustomThemePalette(),
    val priceTouchEnabled: Boolean = true,
    val priceAlerts: List<PriceAlert> = emptyList(),

    // Journal
    val journalNotes: List<JournalNote> = emptyList(),

    // Tokyo Alerts
    val tokyoConfig: TokyoAlertsConfig = TokyoAlertsConfig(),
    val tokyoSnapshot: TokyoAlertSnapshot? = null,
    val isCheckingTokyoAlert: Boolean = false,
    val tokyoAlertError: String? = null,

    // Audit & Provenance
    val provenance: DataProvenance? = null,
    val preservedAudits: List<PreservedAuditRecord> = emptyList(),

    // Pine Script Asset Viewer
    val pineAssets: List<PineAssetFile> = emptyList(),
    val selectedPineAsset: PineAssetFile? = null,
    val selectedPineAssetCode: String = "",

    // Forward Test (multi-strategy custom start date + calendar stats)
    val forwardSelectedPresets: List<NoWickPresetParams> = emptyList(),
    val forwardStartDate: String = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(90).toString(),
    val forwardSingleMode: Boolean = false,
    val isRunningForwardTest: Boolean = false,
    val forwardTestResult: ForwardTestResult? = null,
    val forwardTestError: String? = null,

    // MT5 Live (MetaApi)
    val mt5Config: Mt5MetaApiConfig = Mt5MetaApiConfig(),
    val mt5Snapshot: Mt5Snapshot = Mt5Snapshot(),
    val mt5AutoStatus: Mt5AutoStatus? = null,
    val macWatchdogEnabled: Boolean = true,
    val macWatchdogTimes: String = "12:31",
    val macWatchdogStatus: String = "Scheduled for 12:31 IST weekdays",
    val macWatchdogChecking: Boolean = false,
    val preSessionTimes: String = "12:15, 13:45, 16:45, 18:45",
    val preSessionStatus: String = "Scheduled at 12:15, 13:45, 16:45, 18:45 IST",
    val preSessionNotifyHealthy: Boolean = false,
    val isRunningPanicFlat: Boolean = false,
    val panicFlatReport: String? = null,
    val openPanicDialogNonce: Int = 0,
    val isSyncingMt5: Boolean = false,
    val isSubmittingMt5Order: Boolean = false,
    val mt5OrderStatus: String? = null,
    val brokerBasis: BrokerBasisState = BrokerBasisState(symbol = "BTCUSDT"),
    val shadowInterventions: List<ShadowInterventionRecord> = emptyList(),

    // Snackbar / status banner
    val snackbarMessage: String? = null,
    val pendingExport: ExportRequest? = null,
    val uiFocusMode: Boolean = false,
    val peakEndSummary: com.btcusdt.lab.model.PeakEndSummary? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val loader = RepoDataLoader(application.applicationContext)
    private val metaApiClient = MetaApiClient()
    private val pineTsEngine = PineTsWebViewEngine(application.applicationContext)
    private val persistedFiveEmaSelection = loader.loadFiveEmaSelection()

    private val _uiState = MutableStateFlow(
        LabUiState(
            themeMode = loader.loadThemeMode(),
            timezoneMode = loader.loadTimezoneMode(),
            activeTimeframe = loader.loadTimeframe(),
            chartType = loader.loadChartType(),
            layers = loader.loadLayers(),
            uiFocusMode = loader.loadUiFocusMode(),
            mt5Config = loader.loadMt5Config(),
            macWatchdogEnabled = TokyoBackgroundScheduler.isWatchdogEnabled(application.applicationContext),
            macWatchdogTimes = TokyoBackgroundScheduler.getWatchdogTimesLabel(application.applicationContext),
            macWatchdogStatus = TokyoBackgroundScheduler.getLastWatchdogStatus(application.applicationContext),
            preSessionTimes = TokyoBackgroundScheduler.getPreSessionTimesLabel(application.applicationContext),
            preSessionStatus = TokyoBackgroundScheduler.getLastPreSessionStatus(application.applicationContext),
            preSessionNotifyHealthy = TokyoBackgroundScheduler.isPreSessionNotifyHealthy(application.applicationContext),
            userDrawings = loader.loadUserDrawings(MarketSymbol.BTCUSDT.symbol),
            priceAlerts = loader.loadPriceAlerts(MarketSymbol.BTCUSDT.symbol),
            tokyoConfig = loader.loadTokyoAlertsConfig(),
            tokyoSnapshot = loader.loadTokyoSnapshot(),
            journalNotes = loader.loadJournalNotes(),
            customPineScripts = loader.loadCustomPineScripts(),
            savedMatrixPresets = loader.loadSavedMatrixPresets(),
            savedStrategyAdvisorResults = loader.loadStrategyAdvisorResults(),
            customThemePalette = loader.loadCustomThemePalette(),
            priceTouchEnabled = PriceTouchNotifier.isEnabled(application.applicationContext),
            brokerBasis = loader.loadBrokerBasisState(MarketSymbol.BTCUSDT.symbol),
            shadowInterventions = loader.loadShadowInterventions(),
            perfExcludedWeekdays = loader.loadPerfTuning().excludedWeekdays,
            perfExcludedHours = loader.loadPerfTuning().excludedHours,
            perfSkipNewsDays = loader.loadPerfTuning().skipNewsDays,
            perfDirectionFilter = loader.loadPerfTuning().directionFilter,
            perfSlCushionR = loader.loadPerfTuning().slCushionR,
            perfTpTrimR = loader.loadPerfTuning().tpTrimR,
            beOverrideMode = loader.loadPerfTuning().beMode,
            beLockTriggerR = loader.loadPerfTuning().beLockTriggerR,
            beLockProfitR = loader.loadPerfTuning().beLockProfitR,
            fiveEmaSymbol = persistedFiveEmaSelection?.first ?: MarketSymbol.NAS100,
            fiveEmaConfig = persistedFiveEmaSelection?.second ?: com.btcusdt.lab.model.FiveEmaConfig(),
            fiveEmaMatrixConfig = com.btcusdt.lab.model.FiveEmaMatrixConfig(
                spreadPoints = persistedFiveEmaSelection?.second?.spreadPoints ?: 30.0
            ),
            fiveEmaResults = loader.loadFiveEmaResults((persistedFiveEmaSelection?.first ?: MarketSymbol.NAS100).symbol),
            savedComboStrategies = loader.loadComboStrategies(),
            indicatorSettings = loader.loadIndicatorSettings()
        )
    )
    val uiState: StateFlow<LabUiState> = _uiState.asStateFlow()

    val chromeState: StateFlow<Triple<ThemeMode, CustomThemePalette, Boolean>> = _uiState
        .map { Triple(it.themeMode, it.customThemePalette, it.isChartFullscreen) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = Triple(ThemeMode.DARK_NAVY, CustomThemePalette(), false)
        )

    private var strategyRunJob: Job? = null
    private var strategyAdvisorJob: Job? = null
    private var researchRunJob: Job? = null
    private var matrixRunJob: Job? = null
    private var liveSyncJob: Job? = null
    private var olderHistoryJob: Job? = null
    private var olderHistoryTargetBeforeMs: Long = Long.MAX_VALUE
    private var realtimeEvalJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var replayPlayJob: Job? = null
    private var mt5PollJob: Job? = null

    private val wsClient = BinanceWebSocketClient(
        scope = viewModelScope,
        onTick = ::handleLiveWsTick,
        onStateChange = { connected, status ->
            _uiState.update { it.copy(wsConnected = connected, wsStatusText = status) }
        }
    )

    private var selectedPayloadCache: StrategyRunPayload? = null
    private val dukascopyM1Cache = mutableMapOf<MarketSymbol, List<Candle>>()
    private val symbolDisplayCache = mutableMapOf<MarketSymbol, Pair<List<Candle>, Timeframe>>()
    private var archive5mCache: List<Candle> = emptyList()
    private var archive3mCache: List<Candle> = emptyList()
    private var packedMinuteCache: com.btcusdt.lab.model.PackedMinuteArchive? = null
    private var xauPackedMinuteCache: com.btcusdt.lab.model.PackedMinuteArchive? = null
    private var xauHourlyCache: List<Candle> = emptyList()
    private var nas100PackedMinuteCache: com.btcusdt.lab.model.PackedMinuteArchive? = null
    private var nas100HourlyCache: List<Candle> = emptyList()
    private var symbolSwitchJob: Job? = null
    private var minuteArchiveSyncJob: Job? = null
    private var lastAlertedAutoEventKey: String? = null
    private var lastSyncedAlertsKey: String? = null

    private fun mergeSortedCandles(archive: List<Candle>, live: List<Candle>): List<Candle> {
        if (archive.isEmpty()) return live
        if (live.isEmpty()) return archive
        val lastArchMs = archive.last().openTimeMs
        val tailStart = live.indexOfFirst { it.openTimeMs > lastArchMs }
        if (tailStart < 0) return archive
        val out = ArrayList<Candle>(archive.size + (live.size - tailStart))
        out.addAll(archive)
        for (i in tailStart until live.size) {
            out.add(live[i])
        }
        return out
    }

    @Volatile
    private var lastSubHourlyTailSyncMs: Long = 0L

    private fun buildMatrixBarsByStep(): Map<Int, List<Candle>> = emptyMap()

    private suspend fun ensureMatrixBarsByStepSynced(force: Boolean = false): Map<Int, List<Candle>> = emptyMap()

    private suspend fun ensurePackedMinuteForMatrix(
        onStatus: (String) -> Unit = {}
    ): com.btcusdt.lab.model.PackedMinuteArchive? =
        ensurePackedMinuteForSymbol(MarketSymbol.BTCUSDT, onStatus)

    fun syncMinuteArchiveNow() {
        if (minuteArchiveSyncJob?.isActive == true) return
        minuteArchiveSyncJob = viewModelScope.launch {
            ensurePackedMinuteForSymbol(_uiState.value.activeSymbol)
        }
    }

    private val fundingPipsArchives = mutableMapOf<MarketSymbol, com.btcusdt.lab.model.PackedMinuteArchive>()
    private val fundingPipsHourly = mutableMapOf<MarketSymbol, List<Candle>>()
    private val fundingPipsTails = mutableMapOf<MarketSymbol, List<Candle>>()
    private var lastSyncedBridgeTailAtMs: Long = 0L
    private var lastLiveBarMinuteMs: Long = 0L

    private fun compactInactiveScripts(scripts: List<ChartScriptAttachment>): List<ChartScriptAttachment> =
        scripts.map { cs ->
            if (cs.kind == "strategy" && !cs.visible && (cs.positions.isNotEmpty() || cs.openLegs.isNotEmpty())) {
                cs.copy(positions = emptyList(), openLegs = emptyList())
            } else cs
        }

    private suspend fun ensurePackedMinuteForSymbol(
        symbol: MarketSymbol,
        onStatus: (String) -> Unit = {}
    ): com.btcusdt.lab.model.PackedMinuteArchive? {
        fundingPipsArchives[symbol]?.let { return it }
        _uiState.update { it.copy(isSyncingMinuteArchive = true, minuteArchiveStatus = "Loading FundingPips ${symbol.mt5Symbol} M1…") }
        return runCatching {
            // Keep at most 1 full 5Y 1m archive in RAM (~110MB) so multi-symbol switches never exhaust 512MB heap
            if (fundingPipsArchives.isNotEmpty()) {
                fundingPipsArchives.clear()
                packedMinuteCache = null
                xauPackedMinuteCache = null
                nas100PackedMinuteCache = null
                dukascopyM1Cache.clear()
            }
            val loaded = loader.loadFundingPipsMinuteArchive(symbol)
            require(loaded.size >= 40) { "Empty FundingPips ${symbol.mt5Symbol} archive" }
            fundingPipsArchives[symbol] = loaded
            when (symbol) {
                MarketSymbol.BTCUSDT -> packedMinuteCache = loaded
                MarketSymbol.XAUUSD -> xauPackedMinuteCache = loaded
                MarketSymbol.NAS100 -> nas100PackedMinuteCache = loaded
                else -> Unit
            }
            onStatus("${loaded.size} ${symbol.mt5Symbol} FundingPips M1 bars loaded")
            _uiState.update {
                if (it.activeSymbol == symbol) it.copy(
                    minuteArchiveBarsCount = loaded.size,
                    minuteArchiveStartMs = loaded.firstMs,
                    minuteArchiveEndMs = loaded.lastMs,
                    isSyncingMinuteArchive = false,
                    minuteArchiveStatus = "${loaded.size} ${symbol.mt5Symbol} FundingPips M1 bars ready"
                ) else it.copy(isSyncingMinuteArchive = false)
            }
            loaded
        }.onFailure { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            _uiState.update { it.copy(isSyncingMinuteArchive = false, minuteArchiveStatus = "FundingPips archive error: ${err.message}") }
        }.getOrNull()
    }

    private suspend fun ensurePackedMinuteWithTail(
        symbol: MarketSymbol,
        onStatus: (String) -> Unit = {}
    ): com.btcusdt.lab.model.PackedMinuteArchive? {
        // Most callers (including BE/precision tuning) already have the live combined
        // archive in state. Returning it avoids a second 5-year array allocation.
        _uiState.value.minuteArchive?.let { current ->
            if (_uiState.value.activeSymbol == symbol) return current
        }
        val arch = ensurePackedMinuteForSymbol(symbol, onStatus) ?: return null
        // Historical strategy/tuning runs do not need the tiny bridge tail. Returning
        // the cached archive avoids a second five-year allocation; live chart code
        // overlays the tail directly when it renders candles.
        return arch
    }

    private val fundingPipsHourlyLastMinMs = HashMap<MarketSymbol, Long>()

    private suspend fun ensureHourlyForSymbol(
        symbol: MarketSymbol,
        minuteArch: com.btcusdt.lab.model.PackedMinuteArchive?
    ): List<Candle> {
        val cached = fundingPipsHourly[symbol]
        val minLastMs = minuteArch?.lastMs ?: 0L
        if (cached != null && minLastMs > 0L && fundingPipsHourlyLastMinMs[symbol] == minLastMs) {
            return cached
        }
        val archive = minuteArch ?: ensurePackedMinuteWithTail(symbol) ?: return emptyList()
        val hourly = withContext(Dispatchers.Default) {
            com.btcusdt.lab.engine.StrategyAnalyticsHelpers.aggregatePackedToHourly(archive)
        }
        fundingPipsHourly[symbol] = hourly
        if (archive.size > 0) fundingPipsHourlyLastMinMs[symbol] = archive.lastMs
        when (symbol) {
            MarketSymbol.XAUUSD -> xauHourlyCache = hourly
            MarketSymbol.NAS100 -> nas100HourlyCache = hourly
            else -> Unit
        }
        return hourly
    }

    private suspend fun ensureMatrixArchivesFor(
        params: List<com.btcusdt.lab.model.NoWickPresetParams>,
        symbol: MarketSymbol = _uiState.value.activeSymbol,
        onStatus: (String) -> Unit = {}
    ): Pair<Map<Int, List<Candle>>, com.btcusdt.lab.model.PackedMinuteArchive?> =
        emptyMap<Int, List<Candle>>() to ensurePackedMinuteForSymbol(symbol, onStatus)

    private val matrixRunCache by lazy { com.btcusdt.lab.data.MatrixRunCache(getApplication()) }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val logs = matrixRunCache.listRuns()
            _uiState.update { it.copy(matrixRunLogs = logs) }
        }
        bootRepositoryData()
        startAutoRefreshLoop()
    }

    private fun startAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                if (!_uiState.value.isBooting && !_uiState.value.isLiveSyncing) {
                    syncLiveBinance(silent = true)
                }
            }
        }
    }

    private fun bootRepositoryData() {
        viewModelScope.launch {
            runCatching {
                val savedChartScriptsAtBoot = loader.loadChartScriptsState()
                val startupEma = savedChartScriptsAtBoot.orEmpty()
                    .asSequence()
                    .filter { it.kind == "strategy" && it.visible }
                    .mapNotNull { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) }
                    .firstOrNull()
                val startupSymbol = startupEma?.first ?: _uiState.value.fiveEmaSymbol
                val (archWithTail, hourly, selectedPayload, pineCode) = kotlinx.coroutines.coroutineScope {
                    val hDef = async(Dispatchers.IO) {
                        val archive = loader.loadFundingPipsMinuteArchive(startupSymbol)
                        val tail = loader.loadFundingPipsTail(startupSymbol).filter { it.openTimeMs > archive.lastMs }
                        // Materialize the persisted MT5 tail into the in-memory archive
                        // once at boot. The EMA simulator must see the same continuation
                        // candles that the chart sees; keeping the tail overlay-only here
                        // made strategy results stop at the static archive date.
                        val effectiveArchive = if (tail.isNotEmpty()) {
                            withContext(Dispatchers.Default) { appendTailToArchive(archive, tail) }
                        } else archive
                        packedMinuteCache = effectiveArchive
                        fundingPipsArchives[startupSymbol] = effectiveArchive
                        // Retain the persisted tail metadata for incremental bridge
                        // polling; effectiveArchive already contains these bars, so
                        // render/sync paths filter them by archive.lastMs.
                        fundingPipsTails[startupSymbol] = tail
                        val bars = com.btcusdt.lab.engine.StrategyAnalyticsHelpers.aggregatePackedToHourly(effectiveArchive)
                        fundingPipsHourly[startupSymbol] = bars
                        effectiveArchive to bars
                    }
                    val sDef = async(Dispatchers.IO) {
                        StrategyRunPayload("FundingPips MT5 • run strategy for broker results", "fundingpips-m1-unrun", "", "", emptyList(), emptyList(), emptyList(), null)
                    }
                    val pDef = async(Dispatchers.IO) { loader.loadPineScript(StrategyPresetTemplate.SELECTED_PARTIAL) }
                    val (fullArch, bars) = hDef.await()
                    data class BootData(val arch: com.btcusdt.lab.model.PackedMinuteArchive, val hourly: List<Candle>, val payload: StrategyRunPayload, val pine: String)
                    BootData(fullArch, bars, sDef.await(), pDef.await())
                }
                selectedPayloadCache = selectedPayload

                // Keep audited 5-year stats strictly from selectedPayload
                val (positions, openCnt) = withContext(Dispatchers.Default) {
                    TradeAccounting.groupPositions(selectedPayload.rawLegs)
                }
                val stats = withContext(Dispatchers.Default) {
                    TradeAccounting.computeStats(
                        allPositions = positions,
                        includedZones = setOf("A", "B", "C", "D"),
                        openPositions = openCnt,
                        brokerEngineDrawdown = selectedPayload.brokerEngineDrawdown
                    )
                }

                // Extend chart drawings (boxes & Zone A-D plans) through live recent sessions so drawings ALWAYS show
                val (mergedBoxes, mergedPlans, mergedLegs) = withContext(Dispatchers.Default) {
                    StrategySimulator.buildLiveSessionOverlays(
                        hourlyCandles = hourly,
                        existingBoxes = selectedPayload.boxes,
                        existingPlans = selectedPayload.plans,
                        existingLegs = selectedPayload.rawLegs,
                        config = FourZoneConfig()
                    )
                }
                val (mergedPositions, _) = withContext(Dispatchers.Default) {
                    if (mergedLegs.size == selectedPayload.rawLegs.size) positions to openCnt
                    else TradeAccounting.groupPositions(mergedLegs)
                }
                val pineAssets = loader.listPineAssetFiles()
                val initialAsset = pineAssets.firstOrNull()
                val initialAssetCode = initialAsset?.let { loader.loadPineAssetContent(it.assetPath) } ?: pineCode

                val tf = _uiState.value.activeTimeframe
                val display = if (tf.isLiveIntraday) {
                    buildDisplayFromPackedTail(archWithTail, maxOf(1, tf.minutes), 10_000)
                } else {
                    buildDisplayCandlesFor(hourly, tf)
                }
                val init5m = buildDisplayFromPackedTail(archWithTail, 5, 120)
                val init30m = buildDisplayFromPackedTail(archWithTail, 30, 120)
                val bootIndicators = withContext(Dispatchers.Default) {
                    IndicatorEngine.computeAll(display, _uiState.value.indicatorSettings)
                }
                val lastBar = hourly.lastOrNull()
                val prev24 = hourly.getOrNull((hourly.size - 25).coerceAtLeast(0))
                val chg24 = if (lastBar != null && prev24 != null && prev24.close > 0.0) {
                    ((lastBar.close - prev24.close) / prev24.close) * 100.0
                } else null

                val parsedInputs = PineInputParser.parsePineInputs(pineCode)
                val minHeader = packedMinuteCache?.let { Triple(it.size, it.firstMs, it.lastMs) }
                val savedChartScripts = savedChartScriptsAtBoot
                val savedExcludeWeekends = loader.loadExcludeWeekends()
                val savedPropFirmConfig = loader.loadPropFirmConfig()
                var needRefreshVisibleCustom = false
                _uiState.update { st ->
                    val initialScripts = if (savedChartScripts != null) {
                        savedChartScripts.map { cs ->
                            when {
                                cs.id == "ind_ema_ribbon" -> cs.copy(visible = st.layers.showEmas)
                                cs.template == StrategyPresetTemplate.SELECTED_PARTIAL -> cs.copy(
                                    subtitle = selectedPayload.label,
                                    pineCode = pineCode,
                                    positions = mergedPositions,
                                    openLegs = mergedLegs.filter { !it.isClosed },
                                    boxes = mergedBoxes,
                                    plans = mergedPlans,
                                    stats = stats
                                )
                                else -> {
                                    if (cs.visible && cs.kind == "strategy") needRefreshVisibleCustom = true
                                    cs
                                }
                            }
                        }
                    } else {
                        buildList<ChartScriptAttachment> {
                            add(
                                ChartScriptAttachment(
                                    id = "ind_ema_ribbon",
                                    name = "EMA Ribbon",
                                    subtitle = "20 / 50 / 200 close",
                                    kind = "indicator",
                                    visible = st.layers.showEmas,
                                    showStats = true
                                )
                            )
                            add(
                                ChartScriptAttachment(
                                    id = "tpl_${StrategyPresetTemplate.SELECTED_PARTIAL.id}",
                                    name = "TL Fib Strategy",
                                    subtitle = selectedPayload.label,
                                    kind = "strategy",
                                    pineCode = pineCode,
                                    visible = true,
                                    showStats = true,
                                    showBoxes = true,
                                    positions = mergedPositions,
                                    openLegs = mergedLegs.filter { !it.isClosed },
                                    boxes = mergedBoxes,
                                    plans = mergedPlans,
                                    stats = stats,
                                    template = StrategyPresetTemplate.SELECTED_PARTIAL
                                )
                            )
                            st.customPineScripts.forEach { cs ->
                                val parsedMatrix = NoWickMatrixEngine.parsePresetParamsFromPine(cs.code)
                                add(
                                    ChartScriptAttachment(
                                        id = "custom_${cs.id}",
                                        name = cs.name,
                                        subtitle = cs.subtitle,
                                        kind = cs.kind,
                                        pineCode = cs.code,
                                        visible = false,
                                        showStats = true,
                                        showBoxes = false,
                                        customScriptId = cs.id,
                                        isMatrixPreset = parsedMatrix.isNotEmpty(),
                                        matrixParams = parsedMatrix
                                    )
                                )
                            }
                        }
                    }
                    val visibleStratInit = initialScripts.filter { it.kind == "strategy" && it.visible }
                    val rawInitPositions = visibleStratInit.flatMap { it.positions }.sortedBy { it.exitMs }
                    val initRunLabel = if (savedChartScripts != null && visibleStratInit.isNotEmpty()) {
                        when {
                            visibleStratInit.size > 1 -> "Combined (${visibleStratInit.size} scripts)"
                            else -> visibleStratInit.first().name
                        }
                    } else selectedPayload.label
                    val initPositions = if (savedChartScripts != null && rawInitPositions.isEmpty()) {
                        loader.loadActivePositionsCache(initRunLabel) ?: rawInitPositions
                    } else rawInitPositions
                    val initOpenLegs = visibleStratInit.flatMap { it.openLegs }
                    val initFourZone = visibleStratInit.lastOrNull { it.boxes.isNotEmpty() || it.plans.isNotEmpty() }
                    val initBoxes = initFourZone?.boxes ?: emptyList()
                    val initPlans = initFourZone?.plans ?: emptyList()
                    val initHasCustomOnly = visibleStratInit.isEmpty() || visibleStratInit.all { it.template == null }
                    val initIsFiveEma = visibleStratInit.any {
                        com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null
                    }
                    val initStats = if (savedChartScripts != null) {
                        val baseInit = applyAllPositionFilters(
                            initPositions, savedExcludeWeekends, st.timezoneMode,
                            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
                        )
                        val effInitPos = if (initIsFiveEma) baseInit else TradeAccounting.applyBeOverride(
                            TradeAccounting.applyPrecisionTuning(
                                baseInit,
                                hourly,
                                st.perfSlCushionR,
                                st.perfTpTrimR,
                                minuteArchive = archWithTail
                            ),
                            hourly,
                            st.beOverrideMode,
                            st.beLockTriggerR,
                            st.beLockProfitR,
                            minuteArchive = archWithTail
                        )
                        val anyPerfFilter = st.perfExcludedWeekdays.isNotEmpty() || st.perfExcludedHours.isNotEmpty() || st.perfSkipNewsDays || st.perfDirectionFilter != "BOTH" || st.perfSlCushionR > 0.0 || st.perfTpTrimR > 0.0 || st.beOverrideMode != "NONE"
                        TradeAccounting.computeStats(
                            allPositions = effInitPos,
                            includedZones = st.includedZones,
                            openPositions = initOpenLegs.size,
                            brokerEngineDrawdown = if (!savedExcludeWeekends && !anyPerfFilter && visibleStratInit.size == 1) visibleStratInit.first().stats?.brokerEngineDrawdown else null
                        )
                    } else if (savedExcludeWeekends || st.perfExcludedWeekdays.isNotEmpty() || st.perfExcludedHours.isNotEmpty() || st.perfSkipNewsDays || st.perfDirectionFilter != "BOTH") {
                        val effMerged = applyAllPositionFilters(
                            mergedPositions, savedExcludeWeekends, st.timezoneMode,
                            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
                        )
                        TradeAccounting.computeStats(
                            allPositions = effMerged,
                            includedZones = st.includedZones,
                            openPositions = openCnt,
                            brokerEngineDrawdown = null
                        )
                    } else stats
                    val hydratedScripts = if (savedChartScripts != null && rawInitPositions.isEmpty() && initPositions.isNotEmpty()) {
                        initialScripts.map { cs ->
                            if (cs.kind == "strategy" && cs.visible && cs.positions.isEmpty() && cs.name == initRunLabel) {
                                cs.copy(positions = initPositions)
                            } else cs
                        }
                    } else initialScripts
                    st.copy(
                        isBooting = false,
                        excludeWeekends = savedExcludeWeekends,
                        propFirmConfig = savedPropFirmConfig,
                        minuteArchiveBarsCount = minHeader?.first ?: 0,
                        minuteArchiveStartMs = minHeader?.second ?: 0L,
                        minuteArchiveEndMs = minHeader?.third ?: 0L,
                        minuteArchiveStatus = if (minHeader != null) "${minHeader.first} FundingPips ${startupSymbol.mt5Symbol} M1 bars ready" else "FundingPips archive unavailable",
                        hourlyCandles = hourly,
                        displayCandles = display,
                        computedIndicators = bootIndicators,
                        live5mCandles = init5m,
                        live30mCandles = init30m,
                        minuteArchive = archWithTail,
                        lastSyncedPrice = lastBar?.close,
                        priceChange24hPct = chg24,
                        syncStatusText = if (hourly.isNotEmpty()) "Vela • ${hourly.size} 1H bars" else "Offline • Tap Sync Live",
                        activeRunLabel = initRunLabel,
                        activeSymbol = startupSymbol,
                        userDrawings = loader.loadUserDrawings(startupSymbol.symbol),
                        priceAlerts = loader.loadPriceAlerts(startupSymbol.symbol),
                        activeScriptSha256 = selectedPayload.scriptSha256,
                        boxes = if (savedChartScripts != null) initBoxes else mergedBoxes,
                        plans = if (savedChartScripts != null) initPlans else mergedPlans,
                        allPositions = if (savedChartScripts != null) initPositions else mergedPositions,
                        openLegs = if (savedChartScripts != null) initOpenLegs else mergedLegs.filter { !it.isClosed },
                        openPositionsCount = if (savedChartScripts != null) initOpenLegs.size else openCnt,
                        brokerEngineDrawdown = if (savedChartScripts != null) initStats.brokerEngineDrawdown else selectedPayload.brokerEngineDrawdown,
                        stats = initStats,
                        savedPineCode = pineCode,
                        parsedPineInputs = parsedInputs,
                        pineInputValues = parsedInputs.associate { it.variable to it.value },
                        chartScripts = hydratedScripts,
                        isCustomMatrixApplied = visibleStratInit.any { it.isMatrixPreset },
                        activeSimNativeFiveEma = initIsFiveEma,
                        pineAssets = pineAssets,
                        selectedPineAsset = initialAsset,
                        selectedPineAssetCode = initialAssetCode
                    )
                }
                val visibleRestores = _uiState.value.chartScripts.filter { it.kind == "strategy" && it.visible && it.positions.isEmpty() }
                android.util.Log.i("BtcLabBoot", "label='${_uiState.value.activeRunLabel}' allPos=${_uiState.value.allPositions.size} visibleRestores=${visibleRestores.map { it.id + "|" + it.name }}")
                if (visibleRestores.isNotEmpty() && _uiState.value.allPositions.isEmpty()) {
                    val emaRestore = visibleRestores.lastOrNull {
                        it.id.startsWith("five_ema_") ||
                            it.name.startsWith("5 EMA ") ||
                            com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null
                    }
                    val lsRestore = visibleRestores.lastOrNull { it.id.startsWith("liq_sweep_") || it.name.startsWith("Liq Sweep ") }
                    val activeLbl = _uiState.value.activeRunLabel
                    val preferEma = emaRestore != null && (lsRestore == null || activeLbl.startsWith("5 EMA "))
                    if (preferEma && emaRestore != null) {
                        val decoded = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(emaRestore.pineCode) ?: run {
                            val m = Regex("5 EMA (\\S+) (\\d+)/(\\d+)m ([0-9.]+)R").find(emaRestore.name)
                            if (m != null) {
                                val sym = MarketSymbol.entries.firstOrNull { it.symbol == m.groupValues[1] } ?: MarketSymbol.BTCUSDT
                                val sTf = m.groupValues[2].toIntOrNull() ?: 5
                                val bTf = m.groupValues[3].toIntOrNull() ?: 15
                                val rr = m.groupValues[4].toDoubleOrNull() ?: 5.0
                                val savedCand = _uiState.value.fiveEmaResults.firstOrNull {
                                    it.shortTimeframeMinutes == sTf && it.buyTimeframeMinutes == bTf && kotlin.math.abs(it.rewardRisk - rr) < 1e-6 && it.moveStopToBreakEven
                                } ?: _uiState.value.fiveEmaResults.firstOrNull {
                                    it.shortTimeframeMinutes == sTf && it.buyTimeframeMinutes == bTf && kotlin.math.abs(it.rewardRisk - rr) < 1e-6
                                }
                                val baseCfg = com.btcusdt.lab.model.FiveEmaConfig(shortTimeframeMinutes = sTf, buyTimeframeMinutes = bTf, rewardRisk = rr)
                                sym to (savedCand?.toConfig(baseCfg) ?: baseCfg)
                            } else null
                        }
                        android.util.Log.i("BtcLabBoot", "emaRestore decoded=$decoded")
                        if (decoded != null) {
                            _uiState.update { it.copy(fiveEmaSymbol = decoded.first, fiveEmaConfig = decoded.second) }
                            runFiveEmaSingle(destination = null, restoreActiveStats = true)
                        }
                    } else if (lsRestore != null) {
                        val decoded = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(lsRestore.pineCode)
                        android.util.Log.i("BtcLabBoot", "lsRestore decoded=$decoded")
                        if (decoded != null) {
                            _uiState.update { it.copy(liquiditySweepSymbol = decoded.first, liquiditySweepConfig = decoded.second) }
                            runLiquiditySweepSingle(destination = null, restoreActiveStats = true)
                        }
                    }
                }
                // Defer secondary tab datasets (Optimizer, Provenance, Audits, Coverage, Benchmarks) until after initial chart render
                viewModelScope.launch(Dispatchers.IO) {
                    val optDef = async { loader.loadOptimizerCandidates() }
                    val provDef = async { loader.loadDataProvenance() }
                    val audDef = async { loader.getPreservedAuditRecords(selectedPayload.scriptSha256) }
                    val covDef = async { loader.loadMarketCoverage() }
                    val benchDef = async { loader.loadNoWickBenchmarks() }
                    val opt = optDef.await()
                    val prov = provDef.await()
                    val aud = audDef.await()
                    val cov = covDef.await()
                    val bench = benchDef.await()
                    _uiState.update { cur ->
                        cur.copy(
                            optimizerCandidates = opt,
                            provenance = prov,
                            preservedAudits = aud,
                            marketCoverages = cov,
                            noWickBenchmarks = bench
                        )
                    }
                }
                val bootVisibleEma = _uiState.value.chartScripts
                    .asSequence()
                    .filter { it.kind == "strategy" && it.visible }
                    .mapNotNull { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) }
                    .firstOrNull { it.first == startupSymbol }
                android.util.Log.i("BtcLabBoot", "effectiveArchiveLast=${archWithTail.lastMs} tailStart=${fundingPipsTails[startupSymbol]?.firstOrNull()?.openTimeMs} bootEma=${bootVisibleEma != null} active=${_uiState.value.activeSymbol}")
                if (bootVisibleEma != null) {
                    // Always replay the visible EMA against the effective archive once
                    // after boot. Cached positions can end at the static archive date;
                    // this guarantees persisted MT5-tail candles are incorporated.
                    lastStrategyCandleSyncMs = archWithTail.lastMs
                    refreshActiveStrategyOnNewCandles(startupSymbol, hourly, archWithTail, force = true)
                } else if (needRefreshVisibleCustom) {
                    refreshActiveStrategiesRealtime(hourly)
                } else if (_uiState.value.chartScripts.any { it.kind == "strategy" && it.visible }) {
                    val latestPosMs = _uiState.value.allPositions.maxOfOrNull { it.exitMs } ?: 0L
                    if (archWithTail.lastMs > latestPosMs + 60_000L) {
                        lastStrategyCandleSyncMs = archWithTail.lastMs
                        refreshActiveStrategyOnNewCandles(MarketSymbol.BTCUSDT, hourly, archWithTail)
                    }
                }

                // Trigger initial matrix sweep, live WS stream, PineTS prewarm, background scheduler & 1M archive sync
                if (minHeader == null || minHeader.first < 2_400_000) {
                    syncMinuteArchiveNow()
                }
                syncLiveBinance(silent = true)
                startMt5AutoPolling()
                TokyoBackgroundScheduler.scheduleAll(getApplication())
                BtcLabWidgetProvider.updateWidgetState(
                    context = getApplication(),
                    price = lastBar?.close,
                    chgPct = chg24,
                    strategyNet = stats.reportedNet,
                    winRate = stats.winRate
                )
                viewModelScope.launch { pineTsEngine.prewarm() }
                viewModelScope.launch {
                    val latestLs = withContext(Dispatchers.IO) {
                        matrixRunCache.loadLatestLiquiditySweepRun(_uiState.value.liquiditySweepSymbol.symbol)
                    }
                    if (latestLs != null) {
                        _uiState.update { st ->
                            if (st.liquiditySweepResults.isEmpty()) {
                                st.copy(
                                    liquiditySweepResults = latestLs.second,
                                    liquiditySweepStatus = "Restored ${latestLs.second.size} ${latestLs.first.symbol} presets (${latestLs.first.timestampIst})"
                                )
                            } else st
                        }
                    }
                }
                viewModelScope.launch {
                    loader.loadMatrixSnapshot()?.let { cached ->
                        _uiState.update { st ->
                            if (st.noWickCandidates.isEmpty()) {
                                st.copy(
                                    noWickCandidates = cached.candidates,
                                    noWickStability = cached.stability,
                                    combinedPresets = cached.combined,
                                    matrixStatusMessage = "Restored ${cached.candidates.size} variants • ${cached.combined.size} combined"
                                )
                            } else st
                        }
                    }
                }
                syncLiveBinance(silent = true)
            }.onFailure { err ->
                android.util.Log.e("BtcLabBoot", "boot failed before live strategy refresh", err)
                _uiState.update {
                    it.copy(isBooting = false, bootError = err.message ?: "Failed to load repository archive")
                }
            }
        }
    }

    // --- Navigation & Global Preferences ---

    fun navigateTo(dest: WorkspaceDestination) {
        _uiState.update { it.copy(destination = dest, isChartFullscreen = false) }
    }

    fun toggleChartFullscreen() {
        _uiState.update { it.copy(isChartFullscreen = !it.isChartFullscreen) }
    }

    fun setChartFullscreen(enabled: Boolean) {
        _uiState.update { it.copy(isChartFullscreen = enabled) }
    }

    fun toggleTheme() {
        val next = _uiState.value.themeMode.next()
        loader.saveThemeMode(next)
        _uiState.update { it.copy(themeMode = next) }
    }

    fun toggleUiFocusMode() {
        val next = !_uiState.value.uiFocusMode
        loader.saveUiFocusMode(next)
        _uiState.update {
            it.copy(
                uiFocusMode = next,
                snackbarMessage = if (next) "Focus Mode enabled (core 5 views)" else "Quant Lab Mode enabled (all 17 tools)"
            )
        }
    }

    fun dismissPeakEndSummary() {
        _uiState.update { it.copy(peakEndSummary = null) }
    }

    fun toggleTimezone() {
        val next = if (_uiState.value.timezoneMode == TimezoneMode.IST) TimezoneMode.UTC else TimezoneMode.IST
        loader.saveTimezoneMode(next)
        _uiState.update { it.copy(timezoneMode = next) }
    }

    fun setChartType(type: ChartType) {
        loader.saveChartType(type)
        _uiState.update { it.copy(chartType = type) }
    }

    fun updateLayers(transform: (LayerVisibility) -> LayerVisibility) {
        val updated = transform(_uiState.value.layers)
        loader.saveLayers(updated)
        _uiState.update { st ->
            st.copy(
                layers = updated,
                chartScripts = st.chartScripts.map { if (it.id == "ind_ema_ribbon") it.copy(visible = updated.showEmas) else it }
            )
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearPendingExport() {
        _uiState.update { it.copy(pendingExport = null) }
    }

    // --- Vela Drawing Tools & Multi-Market Switching ---

    fun selectDrawingTool(tool: VelaDrawingTool) {
        _uiState.update { it.copy(activeDrawingTool = tool) }
    }

    fun toggleDrawingToolbar() {
        _uiState.update { it.copy(showDrawingToolbar = !it.showDrawingToolbar) }
    }

    fun updateUserDrawing(drawing: VelaDrawing) {
        val sym = _uiState.value.activeSymbol.symbol
        val next = _uiState.value.userDrawings.map { if (it.id == drawing.id) drawing else it }
        loader.saveUserDrawings(sym, next)
        _uiState.update { it.copy(userDrawings = next) }
    }

    fun undoLastUserDrawing() {
        val sym = _uiState.value.activeSymbol.symbol
        val cur = _uiState.value.userDrawings
        if (cur.isEmpty()) return
        val next = cur.dropLast(1)
        loader.saveUserDrawings(sym, next)
        _uiState.update { it.copy(userDrawings = next, snackbarMessage = "Undid last drawing") }
    }

    fun toggleSnapToOhlc() {
        _uiState.update { it.copy(snapToOhlc = !it.snapToOhlc) }
    }

    fun toggleMacroEvents() {
        _uiState.update { it.copy(showMacroEvents = !it.showMacroEvents) }
    }

    fun updateCustomThemePalette(transform: (CustomThemePalette) -> CustomThemePalette) {
        val next = transform(_uiState.value.customThemePalette)
        loader.saveCustomThemePalette(next)
        _uiState.update { it.copy(customThemePalette = next) }
    }

    fun togglePriceTouchNotifications(enabled: Boolean) {
        PriceTouchNotifier.setEnabled(getApplication(), enabled)
        _uiState.update { it.copy(priceTouchEnabled = enabled) }
    }

    // --- Technical Indicator Overlay Suite ---

    fun updateIndicatorSettings(transform: (IndicatorSettings) -> IndicatorSettings) {
        val next = transform(_uiState.value.indicatorSettings)
        loader.saveIndicatorSettings(next)
        viewModelScope.launch {
            val candles = _uiState.value.displayCandles
            val computed = withContext(Dispatchers.Default) {
                IndicatorEngine.computeAll(candles, next)
            }
            _uiState.update { it.copy(indicatorSettings = next, computedIndicators = computed) }
        }
    }

    // --- Live Binance WebSocket Tick Handler (appends closed 1m bars to 5Y archive) ---

    private fun handleLiveWsTick(tick: LiveKlineTick) {
        val st = _uiState.value
        if (st.activeSymbol != MarketSymbol.BTCUSDT) return
        val tfMin = st.activeTimeframe.minutes.coerceAtLeast(1)
        val updatedDisplay = BinanceWebSocketClient.mergeLiveTickIntoCandles(st.displayCandles, tick, tfMin)

        val updatedHourly = if (tick.isClosed) {
            val c1m = Candle(
                openTimeMs = tick.openTimeMs,
                open = tick.open,
                high = tick.high,
                low = tick.low,
                close = tick.close,
                volume = tick.volume,
                minutesCovered = 1,
                isPartial = false
            )
            viewModelScope.launch(Dispatchers.IO) {
                loader.appendLiveClosed1mToArchive(c1m)
            }
            BinanceWebSocketClient.mergeLiveTickIntoCandles(st.hourlyCandles, tick, 60)
        } else {
            st.hourlyCandles
        }

        PriceTouchNotifier.checkPriceCrosses(
            context = getApplication(),
            currentPrice = tick.close,
            drawings = st.userDrawings,
            tokyoSnapshot = st.tokyoSnapshot,
            tokyoAlertsEnabled = st.tokyoConfig.enabled &&
                com.btcusdt.lab.alerts.TokyoBackgroundScheduler.isRunnerTypeActiveInCache(getApplication(), "FOUR_ZONE")
        )
        val triggeredAlerts = PriceTouchNotifier.checkCustomPriceAlerts(
            context = getApplication(),
            symbol = st.activeSymbol.symbol,
            currentPrice = tick.close,
            alerts = st.priceAlerts,
            barLow = tick.low,
            barHigh = tick.high
        )
        val remainingAlerts = if (triggeredAlerts.isNotEmpty()) {
            val trigIds = triggeredAlerts.map { it.id }.toSet()
            val next = st.priceAlerts.filterNot { it.id in trigIds }
            loader.savePriceAlerts(st.activeSymbol.symbol, next)
            viewModelScope.launch { runCatching { metaApiClient.pushPriceAlertsToBridge(_uiState.value.mt5Config, next) } }
            next
        } else {
            st.priceAlerts
        }

        val computed = if (st.indicatorSettings != IndicatorSettings()) {
            IndicatorEngine.computeAll(updatedDisplay, st.indicatorSettings)
        } else {
            st.computedIndicators
        }

        _uiState.update {
            it.copy(
                displayCandles = if (it.replayState.active) it.displayCandles else updatedDisplay,
                hourlyCandles = updatedHourly,
                computedIndicators = if (it.replayState.active) it.computedIndicators else computed,
                lastSyncedPrice = tick.close,
                priceAlerts = remainingAlerts,
                snackbarMessage = if (triggeredAlerts.isNotEmpty()) {
                    "🔔 ${triggeredAlerts.first().symbol} crossed ${"%.2f".format(triggeredAlerts.first().price)}"
                } else it.snackbarMessage,
                syncStatusText = "WS Live ${st.activeTimeframe.label} • ${updatedDisplay.size} bars"
            )
        }

        if (tick.isClosed) {
            refreshActiveStrategiesRealtime(updatedHourly)
            BtcLabWidgetProvider.updateWidgetState(
                context = getApplication(),
                price = tick.close,
                chgPct = st.priceChange24hPct,
                strategyNet = _uiState.value.stats?.reportedNet ?: st.stats?.reportedNet,
                winRate = _uiState.value.stats?.winRate ?: st.stats?.winRate
            )
        }
    }

    // --- Bar-by-Bar Replay & Paper Trading Simulator ---

    fun startReplayAt(barIndex: Int? = null) {
        val candles = _uiState.value.displayCandles
        if (candles.size < 20) return
        val target = barIndex ?: (candles.size - 32).coerceAtLeast(15)
        val safeIdx = target.coerceIn(15, candles.lastIndex - 1)
        val (th, tm) = loader.loadReplayTargetTime()
        replayPlayJob?.cancel()
        _uiState.update {
            it.copy(
                replayState = ReplayState(
                    active = true,
                    isPlaying = false,
                    cursorIndex = safeIdx,
                    targetHourIst = th,
                    targetMinIst = tm
                ),
                snackbarMessage = "Replay started at bar #$safeIdx (daily candle ${"%02d:%02d".format(th, tm)} IST)"
            )
        }
    }

    private var preReplayDisplayCandles: List<Candle>? = null

    fun startReplayAtDateTime(
        startMs: Long?,
        targetHourIst: Int,
        targetMinIst: Int,
        blindMode: Boolean = false,
        blindDisplayMode: String = "INDEX"
    ) {
        loader.saveReplayTargetTime(targetHourIst, targetMinIst)
        replayPlayJob?.cancel()
        viewModelScope.launch {
            val st = _uiState.value
            if (preReplayDisplayCandles == null && st.displayCandles.isNotEmpty()) {
                preReplayDisplayCandles = st.displayCandles
            }
            val desiredMs = startMs ?: st.displayCandles.getOrNull((st.displayCandles.size - 32).coerceAtLeast(15))?.openTimeMs
                ?: System.currentTimeMillis()
            var candles = st.displayCandles
            val outsideWindow = candles.isEmpty() || desiredMs < candles.first().openTimeMs || desiredMs > candles.last().openTimeMs
            if (outsideWindow) {
                _uiState.update { it.copy(snackbarMessage = "Loading FundingPips ${st.activeSymbol.mt5Symbol} Replay…") }
                val arch = ensurePackedMinuteForSymbol(st.activeSymbol)
                if (arch != null) {
                    val from = desiredMs - 3L * 86_400_000L
                    val until = desiredMs + 60L * 86_400_000L
                    val first = arch.openMs.binarySearch(from).let { if (it < 0) -it - 1 else it }
                    val window = ArrayList<Candle>()
                    for (i in first until arch.size) {
                        val ms = arch.openMs[i]
                        if (ms > until) break
                        val scale = arch.priceScale.toDouble()
                        window.add(Candle(ms, arch.openCents[i] / scale, arch.highCents[i] / scale,
                            arch.lowCents[i] / scale, arch.closeCents[i] / scale,
                            (arch.tickVolumes?.get(i) ?: 0).toDouble(), 1, false))
                    }
                    if (window.isNotEmpty()) candles = window
                }
            }
            if (candles.size < 20) {
                _uiState.update { it.copy(snackbarMessage = "Not enough candles loaded for Replay") }
                return@launch
            }
            val foundIdx = candles.indexOfFirst { it.openTimeMs >= desiredMs }.takeIf { it >= 0 } ?: (candles.size - 2)
            val safeIdx = foundIdx.coerceIn(15.coerceAtMost(candles.lastIndex), (candles.lastIndex - 1).coerceAtLeast(0))
            val basePrice = candles.getOrNull(safeIdx)?.open ?: candles.first().open
            _uiState.update {
                it.copy(
                    displayCandles = candles,
                    replayState = ReplayState(
                        active = true,
                        isPlaying = false,
                        cursorIndex = safeIdx,
                        targetHourIst = targetHourIst.coerceIn(0, 23),
                        targetMinIst = targetMinIst.coerceIn(0, 59),
                        blindMode = blindMode,
                        blindBasePrice = basePrice,
                        blindDisplayMode = blindDisplayMode
                    ),
                    snackbarMessage = if (blindMode) {
                        "Blind Replay started ($blindDisplayMode) • Locked ${"%02d:%02d".format(targetHourIst, targetMinIst)} IST"
                    } else {
                        "Replay started • Daily candle locked at ${"%02d:%02d".format(targetHourIst, targetMinIst)} IST"
                    }
                )
            }
        }
    }

    fun exitReplayMode() {
        replayPlayJob?.cancel()
        val restored = preReplayDisplayCandles
        preReplayDisplayCandles = null
        _uiState.update {
            it.copy(
                displayCandles = restored ?: it.displayCandles,
                replayState = ReplayState(),
                activeDrawingTool = VelaDrawingTool.CURSOR,
                focusedPosition = null
            )
        }
    }

    fun setReplayTargetTime(hour: Int, minute: Int) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        loader.saveReplayTargetTime(h, m)
        _uiState.update {
            it.copy(
                replayState = it.replayState.copy(targetHourIst = h, targetMinIst = m),
                snackbarMessage = "Locked daily candle time: ${"%02d:%02d".format(h, m)} IST"
            )
        }
    }

    fun jumpReplayToNextDay() {
        val st = _uiState.value
        val candles = st.displayCandles
        var rs = st.replayState
        if (!rs.active || rs.cursorIndex >= candles.lastIndex) return
        replayPlayJob?.cancel()
        rs = rs.copy(isPlaying = false)

        val curBar = candles.getOrNull(rs.cursorIndex) ?: return
        // Settle open position & clear intraday pending orders for the day
        if (rs.openPosition != null) {
            rs = ReplayPaperEngine.closePositionMarket(rs, curBar)
        }
        if (rs.pendingOrders.isNotEmpty()) {
            rs = rs.copy(pendingOrders = emptyList())
        }

        val istOffsetMs = 19_800_000L
        val dayMs = 86_400_000L
        val curDayKey = Math.floorDiv(curBar.openTimeMs + istOffsetMs, dayMs)
        val targetMinOfDay = rs.targetHourIst * 60 + rs.targetMinIst

        var nextIdx = -1
        for (i in (rs.cursorIndex + 1) until candles.size) {
            val bar = candles[i]
            val istMs = bar.openTimeMs + istOffsetMs
            val dKey = Math.floorDiv(istMs, dayMs)
            val minOfDay = Math.floorMod(istMs, dayMs).toInt() / 60_000
            if (dKey > curDayKey && minOfDay >= targetMinOfDay) {
                nextIdx = i
                break
            }
        }
        if (nextIdx < 0) {
            _uiState.update { it.copy(replayState = rs, snackbarMessage = "End of loaded candles reached") }
            return
        }
        _uiState.update {
            it.copy(
                replayState = rs.copy(cursorIndex = nextIdx),
                snackbarMessage = "Jumped to next day ${"%02d:%02d".format(rs.targetHourIst, rs.targetMinIst)} IST (bar #$nextIdx)"
            )
        }
    }


    fun stepReplayForward() {
        val st = _uiState.value
        val candles = st.displayCandles
        val rs = st.replayState
        if (!rs.active || rs.cursorIndex >= candles.lastIndex) {
            replayPlayJob?.cancel()
            _uiState.update { it.copy(replayState = it.replayState.copy(isPlaying = false)) }
            return
        }
        val nextIdx = rs.cursorIndex + 1
        val nextState = ReplayPaperEngine.stepForward(rs, candles[nextIdx], nextIdx)
        _uiState.update { it.copy(replayState = nextState) }
    }

    fun revealBlindReplayDate() {
        val st = _uiState.value
        if (!st.replayState.active) return
        val barMs = st.displayCandles.getOrNull(st.replayState.cursorIndex)?.openTimeMs
        val dateStr = barMs?.let { RepoDataLoader.formatTimestamp(it, st.timezoneMode) } ?: "Unknown"
        _uiState.update {
            it.copy(
                replayState = it.replayState.copy(blindMode = false),
                snackbarMessage = "Revealed Replay Date: $dateStr"
            )
        }
    }

    fun toggleReplayPlay() {
        val rs = _uiState.value.replayState
        if (!rs.active) return
        if (rs.isPlaying) {
            replayPlayJob?.cancel()
            _uiState.update { it.copy(replayState = it.replayState.copy(isPlaying = false)) }
        } else {
            _uiState.update { it.copy(replayState = it.replayState.copy(isPlaying = true)) }
            replayPlayJob?.cancel()
            replayPlayJob = viewModelScope.launch {
                while (isActive && _uiState.value.replayState.isPlaying) {
                    val spd = _uiState.value.replayState.speedMultiplier.coerceIn(1, 20)
                    delay((900L / spd).coerceAtLeast(60L))
                    stepReplayForward()
                }
            }
        }
    }

    fun setReplaySpeed(multiplier: Int) {
        _uiState.update { it.copy(replayState = it.replayState.copy(speedMultiplier = multiplier.coerceIn(1, 20))) }
    }

    fun placePaperOrder(
        side: String,
        type: PaperOrderType,
        priceOverride: Double? = null,
        riskUsd: Double = 100.0,
        rrRatio: Double = 2.0
    ) {
        val st = _uiState.value
        val rs = st.replayState
        if (!rs.active) return
        val candles = st.displayCandles
        val curBar = candles.getOrNull(rs.cursorIndex) ?: return
        // Compute visible 20-bar range so Entry, SL, and TP always appear inside the chart view!
        val startI = (rs.cursorIndex - 19).coerceAtLeast(0)
        var avgBarRange = 0.0
        for (i in startI..rs.cursorIndex) {
            avgBarRange += (candles[i].high - candles[i].low)
        }
        avgBarRange = (avgBarRange / (rs.cursorIndex - startI + 1).coerceAtLeast(1)).coerceAtLeast(curBar.close * 0.0003)
        val slDist = (avgBarRange * 2.0).coerceIn(curBar.close * 0.0004, curBar.close * 0.003)
        val defaultEntry = when (type) {
            PaperOrderType.MARKET -> curBar.close
            PaperOrderType.LIMIT -> if (side == "BUY") curBar.close - slDist * 0.9 else curBar.close + slDist * 0.9
            PaperOrderType.STOP -> if (side == "BUY") curBar.close + slDist * 0.9 else curBar.close - slDist * 0.9
        }
        val entryPrice = priceOverride ?: defaultEntry
        val order = ReplayPaperEngine.createOrder(
            side = side,
            type = type,
            price = entryPrice,
            riskUsd = riskUsd,
            slDistancePts = slDist,
            rrRatio = rrRatio,
            barIndex = rs.cursorIndex,
            timeMs = curBar.openTimeMs
        )
        _uiState.update {
            it.copy(
                replayState = rs.copy(draftOrder = order, defaultRiskUsd = riskUsd, defaultRr = rrRatio),
                snackbarMessage = "Adjust Entry/SL/TP lines, then tap Confirm Order"
            )
        }
    }

    fun dragDraftOrder(newEntry: Double? = null, newSl: Double? = null, newTp: Double? = null) {
        _uiState.update { st ->
            st.copy(replayState = ReplayPaperEngine.updateDraftOrder(st.replayState, newEntry, newSl, newTp))
        }
    }

    fun confirmDraftOrder() {
        val st = _uiState.value
        val curBar = st.displayCandles.getOrNull(st.replayState.cursorIndex) ?: return
        val draft = st.replayState.draftOrder ?: return
        val next = ReplayPaperEngine.confirmDraftOrder(st.replayState, curBar)
        _uiState.update {
            it.copy(
                replayState = next,
                snackbarMessage = "Confirmed ${draft.type.name} ${draft.side} @ ${"%.2f".format(draft.entryPrice)}"
            )
        }
    }

    fun discardDraftOrder() {
        _uiState.update { st ->
            st.copy(replayState = st.replayState.copy(draftOrder = null))
        }
    }

    fun updatePaperPositionSlTp(newSl: Double? = null, newTp: Double? = null) {
        _uiState.update { st ->
            st.copy(replayState = ReplayPaperEngine.updatePositionSlTp(st.replayState, newSl, newTp))
        }
    }

    fun dragReplayPendingOrder(
        orderId: String,
        newEntry: Double? = null,
        newSl: Double? = null,
        newTp: Double? = null
    ) {
        _uiState.update { st ->
            st.copy(replayState = ReplayPaperEngine.updatePendingOrder(st.replayState, orderId, newEntry, newSl, newTp))
        }
    }

    fun closePaperPositionNow() {
        val st = _uiState.value
        val curBar = st.displayCandles.getOrNull(st.replayState.cursorIndex) ?: return
        val next = ReplayPaperEngine.closePositionMarket(st.replayState, curBar)
        val last = next.closedTrades.lastOrNull()
        _uiState.update {
            it.copy(
                replayState = next,
                snackbarMessage = if (last != null) "Closed ${last.side} @ ${"%.2f".format(last.exitPrice)} (${"%.2f".format(last.pnlUsd)} USD)" else it.snackbarMessage
            )
        }
    }

    fun closeReplayHalf() {
        val st = _uiState.value
        val curBar = st.displayCandles.getOrNull(st.replayState.cursorIndex) ?: return
        val next = ReplayPaperEngine.closePartial(st.replayState, curBar, 0.5)
        val last = next.closedTrades.lastOrNull()
        _uiState.update {
            it.copy(
                replayState = next,
                snackbarMessage = if (last != null) "Closed 50% @ ${"%.2f".format(last.exitPrice)} (${"%.2f".format(last.pnlUsd)} USD)" else it.snackbarMessage
            )
        }
    }

    fun moveReplaySlToBe() {
        _uiState.update { st ->
            val next = ReplayPaperEngine.moveSlToBreakeven(st.replayState)
            st.copy(replayState = next, snackbarMessage = "Stop Loss moved to Breakeven")
        }
    }

    fun reverseReplayPosition() {
        val st = _uiState.value
        val curBar = st.displayCandles.getOrNull(st.replayState.cursorIndex) ?: return
        val next = ReplayPaperEngine.reversePosition(st.replayState, curBar)
        _uiState.update {
            it.copy(replayState = next, snackbarMessage = "Reversed position to ${next.openPosition?.side ?: ""}")
        }
    }

    fun cancelReplayOrder(orderId: String) {
        _uiState.update { st ->
            st.copy(replayState = st.replayState.copy(pendingOrders = st.replayState.pendingOrders.filterNot { it.id == orderId }))
        }
    }

    fun cancelAllReplayOrders() {
        _uiState.update { st ->
            st.copy(replayState = st.replayState.copy(pendingOrders = emptyList()))
        }
    }

    fun stepReplayBack() {
        replayPlayJob?.cancel()
        _uiState.update { st ->
            st.copy(replayState = ReplayPaperEngine.stepBack(st.replayState))
        }
    }

    fun jumpReplayToNextSession(targetIstMinute: Int = 750) {
        val st = _uiState.value
        val candles = st.displayCandles
        var rs = st.replayState
        if (!rs.active || rs.cursorIndex >= candles.lastIndex) return
        replayPlayJob?.cancel()
        rs = rs.copy(isPlaying = false)
        val istOffsetMs = 19_800_000L
        val dayMs = 86_400_000L
        var idx = rs.cursorIndex
        while (idx < candles.lastIndex) {
            idx++
            val bar = candles[idx]
            rs = ReplayPaperEngine.stepForward(rs, bar, idx)
            val minOfDay = Math.floorMod(bar.openTimeMs + istOffsetMs, dayMs).toInt() / 60_000
            if (minOfDay == targetIstMinute || (idx > rs.cursorIndex && minOfDay in targetIstMinute..(targetIstMinute + 59) && candles.getOrNull(idx - 1)?.let { Math.floorMod(it.openTimeMs + istOffsetMs, dayMs).toInt() / 60_000 < targetIstMinute } == true)) {
                break
            }
        }
        _uiState.update {
            it.copy(
                replayState = rs,
                snackbarMessage = "Jumped to bar #$idx"
            )
        }
    }

    fun setReplayRisk(usd: Double) {
        _uiState.update { it.copy(replayState = it.replayState.copy(defaultRiskUsd = usd.coerceAtLeast(1.0))) }
    }

    fun setReplayRr(rr: Double) {
        _uiState.update { it.copy(replayState = it.replayState.copy(defaultRr = rr.coerceIn(0.5, 10.0))) }
    }

    fun placeReplayP05BcSession() {
        val st = _uiState.value
        val rs = st.replayState
        if (!rs.active) return
        val candles = st.displayCandles
        val curBar = candles.getOrNull(rs.cursorIndex) ?: return
        val istOffsetMs = 19_800_000L
        val dayMs = 86_400_000L

        // Find the most recent 10:30-12:30 IST gap (630..749 minOfDay) before or at cursorIndex
        val searchStart = (rs.cursorIndex - 2000).coerceAtLeast(0)
        var gapHigh = Double.NEGATIVE_INFINITY
        var gapLow = Double.POSITIVE_INFINITY
        var lastGapDay = Long.MIN_VALUE
        for (i in rs.cursorIndex downTo searchStart) {
            val bar = candles[i]
            val istMs = bar.openTimeMs + istOffsetMs
            val dKey = Math.floorDiv(istMs, dayMs)
            val minOfDay = Math.floorMod(istMs, dayMs).toInt() / 60_000
            if (minOfDay in 630..749) {
                if (lastGapDay == Long.MIN_VALUE) lastGapDay = dKey
                if (dKey == lastGapDay) {
                    gapHigh = maxOf(gapHigh, bar.high)
                    gapLow = minOf(gapLow, bar.low)
                } else break
            } else if (lastGapDay != Long.MIN_VALUE && dKey < lastGapDay) {
                break
            }
        }
        if (!gapHigh.isFinite() || !gapLow.isFinite() || gapHigh <= gapLow) {
            _uiState.update { it.copy(snackbarMessage = "No 10:30–12:30 IST gap found near replay cursor") }
            return
        }

        val rng = gapHigh - gapLow
        // P05 Zone B (Buy -2.2 / -2.5 / -0.5) & Zone C (Sell 2.1 / 2.6 / -0.5)
        val bEntry = gapLow + (-2.2) * rng
        val bSl = gapLow + (-2.5) * rng
        val bTp = gapLow + (-0.5) * rng
        val cEntry = gapLow + 2.1 * rng
        val cSl = gapLow + 2.6 * rng
        val cTp = gapLow + (-0.5) * rng

        val oca = "P05_${lastGapDay}"
        val expiryMs = (lastGapDay + 1L) * dayMs - istOffsetMs + 270L * 60_000L // next 04:30 IST
        val risk = rs.defaultRiskUsd

        val ordB = ReplayPaperEngine.createBracketOrder(
            side = "BUY",
            type = if (curBar.close <= bEntry) PaperOrderType.STOP else PaperOrderType.LIMIT,
            entryPrice = bEntry,
            stopLoss = bSl,
            takeProfit = bTp,
            riskUsd = risk,
            barIndex = rs.cursorIndex,
            timeMs = curBar.openTimeMs,
            ocaGroup = oca,
            expiryTimeMs = expiryMs,
            label = "B"
        )
        val ordC = ReplayPaperEngine.createBracketOrder(
            side = "SELL",
            type = if (curBar.close >= cEntry) PaperOrderType.STOP else PaperOrderType.LIMIT,
            entryPrice = cEntry,
            stopLoss = cSl,
            takeProfit = cTp,
            riskUsd = risk,
            barIndex = rs.cursorIndex,
            timeMs = curBar.openTimeMs,
            ocaGroup = oca,
            expiryTimeMs = expiryMs,
            label = "C"
        )
        _uiState.update {
            it.copy(
                replayState = rs.copy(
                    pendingOrders = rs.pendingOrders.filterNot { o -> o.ocaGroup == oca } + listOf(ordB, ordC)
                ),
                snackbarMessage = "Staged P05 B (${"%.2f".format(bEntry)}) & C (${"%.2f".format(cEntry)})"
            )
        }
    }

    fun addUserDrawing(drawing: VelaDrawing) {
        val sym = _uiState.value.activeSymbol.symbol
        val next = _uiState.value.userDrawings + drawing
        loader.saveUserDrawings(sym, next)
        _uiState.update {
            it.copy(
                userDrawings = next,
                activeDrawingTool = VelaDrawingTool.CURSOR,
                snackbarMessage = "${drawing.tool.label} added to $sym"
            )
        }
    }

    fun deleteUserDrawing(id: String) {
        val sym = _uiState.value.activeSymbol.symbol
        val next = _uiState.value.userDrawings.filterNot { it.id == id }
        loader.saveUserDrawings(sym, next)
        _uiState.update { it.copy(userDrawings = next) }
    }

    fun clearUserDrawings() {
        val sym = _uiState.value.activeSymbol.symbol
        loader.saveUserDrawings(sym, emptyList())
        _uiState.update {
            it.copy(
                userDrawings = emptyList(),
                activeDrawingTool = VelaDrawingTool.CURSOR,
                snackbarMessage = "Cleared Vela drawings for $sym"
            )
        }
    }

    fun addPriceAlert(price: Double) {
        if (price <= 0.0) return
        val sym = _uiState.value.activeSymbol.symbol
        val alert = PriceAlert(
            id = "pa_${System.currentTimeMillis()}_${_uiState.value.priceAlerts.size}",
            symbol = sym,
            price = price
        )
        val next = _uiState.value.priceAlerts + alert
        loader.savePriceAlerts(sym, next)
        _uiState.update {
            it.copy(
                priceAlerts = next,
                snackbarMessage = "🔔 Alert set for $sym @ ${"%.2f".format(price)}"
            )
        }
        viewModelScope.launch { runCatching { metaApiClient.pushPriceAlertsToBridge(_uiState.value.mt5Config, next) } }
    }

    fun removePriceAlert(id: String) {
        val sym = _uiState.value.activeSymbol.symbol
        val next = _uiState.value.priceAlerts.filterNot { it.id == id }
        loader.savePriceAlerts(sym, next)
        _uiState.update { it.copy(priceAlerts = next) }
        viewModelScope.launch { runCatching { metaApiClient.pushPriceAlertsToBridge(_uiState.value.mt5Config, next) } }
    }

    fun clearPriceAlerts() {
        val sym = _uiState.value.activeSymbol.symbol
        loader.savePriceAlerts(sym, emptyList())
        _uiState.update {
            it.copy(
                priceAlerts = emptyList(),
                snackbarMessage = "Cleared all price alerts for $sym"
            )
        }
        viewModelScope.launch { runCatching { metaApiClient.pushPriceAlertsToBridge(_uiState.value.mt5Config, emptyList()) } }
    }

    fun focusDrawing(drawing: VelaDrawing) {
        _uiState.update {
            it.copy(
                jumpToTimeMs = drawing.t1Ms,
                jumpVisibleBars = 72f,
                jumpNonce = it.jumpNonce + 1,
                destination = WorkspaceDestination.MARKET
            )
        }
    }

    fun selectMarketSymbol(symbol: MarketSymbol, openChartAfter: Boolean = false) {
        val prevSymbol = _uiState.value.activeSymbol
        val prevDisplay = _uiState.value.displayCandles
        val curTf = _uiState.value.activeTimeframe
        if (prevSymbol != symbol && prevDisplay.isNotEmpty()) {
            symbolDisplayCache[prevSymbol] = prevDisplay to curTf
        }
        val cachedForNew = symbolDisplayCache[symbol]?.takeIf { it.second == curTf }?.first
        val savedDrawings = loader.loadUserDrawings(symbol.symbol)
        val savedAlerts = loader.loadPriceAlerts(symbol.symbol)
        _uiState.update {
            it.copy(
                activeSymbol = symbol,
                displayCandles = if (prevSymbol == symbol) it.displayCandles else (cachedForNew ?: emptyList()),
                lastSyncedPrice = if (prevSymbol == symbol) it.lastSyncedPrice else cachedForNew?.lastOrNull()?.close,
                priceChange24hPct = if (prevSymbol == symbol) it.priceChange24hPct else null,
                boxes = if (prevSymbol == symbol) it.boxes else emptyList(),
                plans = if (prevSymbol == symbol) it.plans else emptyList(),
                syncStatusText = if (prevSymbol == symbol) it.syncStatusText else "Loading ${symbol.symbol}...",
                userDrawings = savedDrawings,
                priceAlerts = savedAlerts,
                activeDrawingTool = VelaDrawingTool.CURSOR,
                focusedPosition = null,
                latestNonce = if (prevSymbol != symbol && cachedForNew != null) it.latestNonce + 1 else it.latestNonce,
                destination = if (openChartAfter) WorkspaceDestination.MARKET else it.destination
            )
        }
        if (symbol == MarketSymbol.BTCUSDT) {
            selectTimeframe(_uiState.value.activeTimeframe)
        } else {
            syncDukascopyMarket(symbol, silent = false)
        }
        if (prevSymbol != symbol) {
            switchMatrixAndStrategyForSymbol(symbol)
        }
    }

    private fun switchMatrixAndStrategyForSymbol(symbol: MarketSymbol) {
        symbolSwitchJob?.cancel()
        symbolSwitchJob = viewModelScope.launch {
            // 1. Load symbol-specific Matrix snapshot immediately
            val snap = loader.loadMatrixSnapshot(symbol.symbol)
            _uiState.update { cur ->
                val msg = if (snap != null) {
                    "Loaded ${snap.candidates.size} ${symbol.symbol} Matrix presets (${snap.combined.size} combined)"
                } else {
                    "No ${symbol.symbol} Matrix sweep yet — tap Run Matrix Sweep"
                }
                cur.copy(
                    noWickCandidates = snap?.candidates ?: emptyList(),
                    noWickStability = snap?.stability ?: emptyList(),
                    combinedPresets = snap?.combined ?: emptyList(),
                    forwardTestResult = null,
                    matrixStatusMessage = msg
                )
            }
            // 2. Ensure 5Y 1M archive for this symbol & re-evaluate active scripts
            val minuteArch = ensurePackedMinuteWithTail(symbol)
            val symHourly = ensureHourlyForSymbol(symbol, minuteArch)
            _uiState.update { cur -> if (cur.activeSymbol != symbol) cur else cur.copy(minuteArchive = minuteArch) }
            val stNow = _uiState.value
            if (stNow.activeSymbol != symbol) return@launch
            val visibleScripts = stNow.chartScripts.filter { it.kind == "strategy" && it.visible }
            if (visibleScripts.isEmpty()) return@launch

            val updatedScripts = stNow.chartScripts.map { script ->
                if (script.kind != "strategy" || !script.visible) return@map script
                val emaDecoded = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(script.pineCode)
                if (emaDecoded != null) {
                    val spread = stNow.mt5Snapshot.liveSpreads[symbol.symbol]
                        ?: com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(symbol)
                    val emaCfg = emaDecoded.second.copy(spreadPoints = spread)
                    val legs = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, minuteArch, emaCfg)
                    }
                    val (pos, openCnt) = TradeAccounting.groupPositions(legs)
                    val stats = TradeAccounting.computeStats(pos, openPositions = openCnt)
                    val label = "EMA${emaCfg.emaLength} ${symbol.symbol} ${emaCfg.shortTimeframeMinutes}/${emaCfg.buyTimeframeMinutes}m ${emaCfg.rewardRisk}R"
                    script.copy(
                        id = "five_ema_${symbol.symbol}_${emaCfg.hashCode()}",
                        name = label,
                        subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                        pineCode = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(symbol, emaCfg) + "\n// 5 EMA Breakout ($label)",
                        positions = pos,
                        openLegs = legs.filter { !it.isClosed },
                        stats = stats,
                        isMatrixPreset = true
                    )
                } else {
                val mParams = script.matrixParams.ifEmpty {
                    NoWickMatrixEngine.parsePresetParamsFromPine(script.pineCode)
                }
                if (mParams.isNotEmpty()) {
                    val risk = NoWickMatrixEngine.parseRiskFromPine(script.pineCode, stNow.noWickSearchConfig.riskUsdt)
                    val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(script.pineCode)
                    val evalCfg = stNow.noWickSearchConfig.copy(riskUsdt = risk)
                    val (pos, openCnt, rawLegs, stats) = withContext(Dispatchers.Default) {
                        val rl = NoWickMatrixEngine.evaluateCombinedFullLegs(
                            symHourly,
                            mParams,
                            evalCfg,
                            singleMode = isSingle,
                            minuteArchive = minuteArch
                        )
                        val (p, oc) = TradeAccounting.groupPositions(rl)
                        val s = TradeAccounting.computeStats(
                            p,
                            includedZones = setOf("A", "B", "C", "D"),
                            openPositions = oc,
                            archiveStartMs = minuteArch?.firstMs ?: 0L,
                            archiveEndMs = minuteArch?.lastMs ?: 0L
                        )
                        Quadruple(p, oc, rl, s)
                    }
                    script.copy(
                        positions = pos,
                        openLegs = rawLegs.filter { !it.isClosed },
                        stats = stats,
                        boxes = emptyList(),
                        plans = emptyList(),
                        isMatrixPreset = true,
                        matrixParams = mParams
                    )
                } else if (symbol == MarketSymbol.XAUUSD && script.template == StrategyPresetTemplate.XAU_1400_FIB && minuteArch != null) {
                    val payload = withContext(Dispatchers.Default) {
                        Xau1400FibEngine.simulate(minuteArch, riskUsdt = stNow.editorConfig.riskUsdt)
                    }
                    val (pos, openCnt) = TradeAccounting.groupPositions(payload.rawLegs)
                    val stats = TradeAccounting.computeStats(
                        pos,
                        includedZones = setOf("A", "B", "C", "D"),
                        openPositions = openCnt,
                        brokerEngineDrawdown = payload.brokerEngineDrawdown,
                        archiveStartMs = minuteArch.firstMs,
                        archiveEndMs = minuteArch.lastMs
                    )
                    script.copy(
                        positions = pos,
                        openLegs = payload.rawLegs.filter { !it.isClosed },
                        boxes = payload.boxes,
                        plans = payload.plans,
                        stats = stats
                    )
                } else if (symbol == MarketSymbol.XAUUSD && script.template == StrategyPresetTemplate.IST_GOLD_FIB_SBM && minuteArch != null) {
                    val payload = withContext(Dispatchers.Default) {
                        IstGoldFibSbmEngine.simulate(minuteArch, pineCode = script.pineCode)
                    }
                    val (pos, openCnt) = TradeAccounting.groupPositions(payload.rawLegs)
                    val stats = TradeAccounting.computeStats(
                        pos,
                        includedZones = setOf("A", "B", "C", "D"),
                        openPositions = openCnt,
                        brokerEngineDrawdown = payload.brokerEngineDrawdown,
                        archiveStartMs = minuteArch.firstMs,
                        archiveEndMs = minuteArch.lastMs
                    )
                    script.copy(
                        positions = pos,
                        openLegs = payload.rawLegs.filter { !it.isClosed },
                        boxes = payload.boxes,
                        plans = payload.plans,
                        stats = stats
                    )
                } else if (script.template != null && script.template != StrategyPresetTemplate.XAU_1400_FIB && script.template != StrategyPresetTemplate.IST_GOLD_FIB_SBM) {
                    val tmplCfg = configForTemplate(script.template)
                    val payload = if (symbol == MarketSymbol.BTCUSDT && script.template == StrategyPresetTemplate.SELECTED_PARTIAL && selectedPayloadCache != null) {
                        selectedPayloadCache!!
                    } else {
                        withContext(Dispatchers.Default) { StrategySimulator.runFourZone(symHourly, tmplCfg) }
                    }
                    val (liveBoxes, livePlans, liveLegs) = withContext(Dispatchers.Default) {
                        StrategySimulator.buildLiveSessionOverlays(
                            hourlyCandles = symHourly.takeLast(1200),
                            existingBoxes = payload.boxes,
                            existingPlans = payload.plans,
                            existingLegs = payload.rawLegs,
                            config = tmplCfg
                        )
                    }
                    val (pos, openCnt) = TradeAccounting.groupPositions(liveLegs)
                    val stats = TradeAccounting.computeStats(
                        pos,
                        includedZones = stNow.includedZones,
                        openPositions = openCnt,
                        brokerEngineDrawdown = payload.brokerEngineDrawdown
                    )
                    script.copy(
                        boxes = liveBoxes,
                        plans = livePlans,
                        positions = pos,
                        openLegs = liveLegs.filter { !it.isClosed },
                        stats = stats
                    )
                } else if (script.id.startsWith("liq_sweep_") || com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(script.pineCode) != null) {
                    val decoded = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(script.pineCode)
                    val lsCfg = decoded?.second ?: stNow.liquiditySweepConfig
                    val legs = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(symHourly, minuteArch, lsCfg)
                    }
                    val (pos, openCnt) = TradeAccounting.groupPositions(legs)
                    val stats = TradeAccounting.computeStats(pos, openPositions = openCnt)
                    val newName = "Liq Sweep ${symbol.symbol} ${lsCfg.timeframeMinutes}m ${lsCfg.rewardRisk}R"
                    script.copy(
                        name = newName,
                        subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                        positions = pos,
                        openLegs = legs.filter { !it.isClosed },
                        stats = stats
                    )
                } else {
                    script
                }
                }
            }
            if (_uiState.value.activeSymbol == symbol) {
                syncStateFromVisibleScripts(updatedScripts, _uiState.value)
                val activeEma = updatedScripts.lastOrNull { it.kind == "strategy" && it.visible }
                    ?.let { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) }
                if (activeEma != null) {
                    _uiState.update { cur ->
                        cur.copy(
                            fiveEmaSymbol = symbol,
                            fiveEmaConfig = activeEma.second,
                            minuteArchive = minuteArch,
                            hourlyCandles = symHourly
                        )
                    }
                    loader.saveFiveEmaSelection(symbol, activeEma.second)
                }
            }
        }
    }

    private fun buildDisplayFromPackedTail(
        arch: com.btcusdt.lab.model.PackedMinuteArchive,
        targetMins: Int,
        maxDisplayBars: Int = 10_000
    ): List<Candle> {
        if (arch.size == 0) return emptyList()
        val step = targetMins.coerceAtLeast(1)
        val stepMs = step * 60_000L
        val startIdx = (arch.size - maxDisplayBars * step).coerceAtLeast(0)
        val out = ArrayList<Candle>(minOf(maxDisplayBars + 16, arch.size - startIdx))
        var curBucket = -1L
        var bOpen = 0.0; var bHigh = 0.0; var bLow = 0.0; var bClose = 0.0
        var bVolume = 0.0; var bCount = 0
        for (i in startIdx until arch.size) {
            val ms = arch.openMs[i]
            val bucket = (ms / stepMs) * stepMs
            val o = arch.openCents[i] / arch.priceScale.toDouble()
            val h = arch.highCents[i] / arch.priceScale.toDouble()
            val l = arch.lowCents[i] / arch.priceScale.toDouble()
            val c = arch.closeCents[i] / arch.priceScale.toDouble()
            if (bucket != curBucket) {
                if (curBucket >= 0L) {
                    out.add(Candle(curBucket, bOpen, bHigh, bLow, bClose, bVolume, bCount, bCount < step))
                }
                curBucket = bucket; bOpen = o; bHigh = h; bLow = l; bClose = c
                bVolume = (arch.tickVolumes?.get(i) ?: 0).toDouble(); bCount = 1
            } else {
                if (h > bHigh) bHigh = h
                if (l < bLow) bLow = l
                bClose = c
                bVolume += (arch.tickVolumes?.get(i) ?: 0).toDouble(); bCount++
            }
        }
        if (curBucket >= 0L) {
            out.add(Candle(curBucket, bOpen, bHigh, bLow, bClose, bVolume, bCount, bCount < step))
        }
        return out
    }

    /**
     * Builds the visible candles without materialising a second five-year archive.
     * The live bridge tail is small, so it is folded into the same aggregation after
     * the historical portion has been read from the packed columns.
     */
    private fun buildDisplayFromPackedAndTail(
        arch: com.btcusdt.lab.model.PackedMinuteArchive,
        tail: List<Candle>,
        targetMins: Int,
        maxDisplayBars: Int = 10_000
    ): List<Candle> {
        if (tail.isEmpty()) return buildDisplayFromPackedTail(arch, targetMins, maxDisplayBars)
        if (arch.size == 0) return aggregateTailCandles(tail, targetMins).takeLast(maxDisplayBars)
        val step = targetMins.coerceAtLeast(1)
        val stepMs = step * 60_000L
        val historyMinutes = (maxDisplayBars * step - tail.size).coerceAtLeast(step)
        val startIdx = (arch.size - historyMinutes).coerceAtLeast(0)
        val out = ArrayList<Candle>(maxDisplayBars + 16)
        var curBucket = -1L
        var bOpen = 0.0; var bHigh = 0.0; var bLow = 0.0; var bClose = 0.0
        var bVolume = 0.0; var bCount = 0
        fun add(ms: Long, o: Double, h: Double, l: Double, c: Double, volume: Double) {
            val bucket = (ms / stepMs) * stepMs
            if (bucket != curBucket) {
                if (curBucket >= 0L) out.add(Candle(curBucket, bOpen, bHigh, bLow, bClose, bVolume, bCount, bCount < step))
                curBucket = bucket; bOpen = o; bHigh = h; bLow = l; bClose = c
                bVolume = volume; bCount = 1
            } else {
                if (h > bHigh) bHigh = h
                if (l < bLow) bLow = l
                bClose = c; bVolume += volume; bCount++
            }
        }
        for (i in startIdx until arch.size) {
            add(
                arch.openMs[i],
                arch.openCents[i] / arch.priceScale.toDouble(),
                arch.highCents[i] / arch.priceScale.toDouble(),
                arch.lowCents[i] / arch.priceScale.toDouble(),
                arch.closeCents[i] / arch.priceScale.toDouble(),
                (arch.tickVolumes?.get(i) ?: 0).toDouble()
            )
        }
        for (c in tail) add(c.openTimeMs, c.open, c.high, c.low, c.close, c.volume)
        if (curBucket >= 0L) out.add(Candle(curBucket, bOpen, bHigh, bLow, bClose, bVolume, bCount, bCount < step))
        return if (out.size > maxDisplayBars) out.takeLast(maxDisplayBars) else out
    }

    private fun aggregateTailCandles(tail: List<Candle>, targetMins: Int): List<Candle> {
        if (tail.isEmpty()) return emptyList()
        val step = targetMins.coerceAtLeast(1)
        val stepMs = step * 60_000L
        val out = ArrayList<Candle>((tail.size / step) + 2)
        var bucket = -1L
        var open = 0.0; var high = 0.0; var low = 0.0; var close = 0.0; var volume = 0.0; var count = 0
        for (c in tail) {
            val next = (c.openTimeMs / stepMs) * stepMs
            if (next != bucket) {
                if (bucket >= 0L) out.add(Candle(bucket, open, high, low, close, volume, count, count < step))
                bucket = next; open = c.open; high = c.high; low = c.low; close = c.close; volume = c.volume; count = 1
            } else {
                if (c.high > high) high = c.high
                if (c.low < low) low = c.low
                close = c.close; volume += c.volume; count++
            }
        }
        if (bucket >= 0L) out.add(Candle(bucket, open, high, low, close, volume, count, count < step))
        return out
    }

    private fun effectiveFiveEmaConfig(
        cfg: com.btcusdt.lab.model.FiveEmaConfig,
        st: LabUiState = _uiState.value
    ): com.btcusdt.lab.model.FiveEmaConfig {
        val effBeMode = if (st.beOverrideMode == "NONE" && cfg.beOverrideMode == "PROFIT_LOCK") cfg.beOverrideMode else st.beOverrideMode
        val lockTrig = if (st.beOverrideMode == "PROFIT_LOCK") st.beLockTriggerR else cfg.beLockTriggerR
        val lockProf = if (st.beOverrideMode == "PROFIT_LOCK") st.beLockProfitR else cfg.beLockProfitR
        return cfg.copy(
            slCushionR = st.perfSlCushionR,
            tpTrimR = st.perfTpTrimR,
            beOverrideMode = effBeMode,
            beLockTriggerR = lockTrig,
            beLockProfitR = lockProf
        )
    }

    private fun updateFiveEmaConfigFromChartInputs(
        base: com.btcusdt.lab.model.FiveEmaConfig,
        values: Map<String, String>
    ): com.btcusdt.lab.model.FiveEmaConfig = base.copy(
        emaLength = values["emaLength"]?.toIntOrNull()?.coerceAtLeast(1) ?: base.emaLength,
        shortTimeframeMinutes = values["shortTimeframeMinutes"]?.toIntOrNull()?.coerceAtLeast(1) ?: base.shortTimeframeMinutes,
        buyTimeframeMinutes = values["buyTimeframeMinutes"]?.toIntOrNull()?.coerceAtLeast(1) ?: base.buyTimeframeMinutes,
        longsEnabled = values["longsEnabled"]?.toBooleanStrictOrNull() ?: base.longsEnabled,
        shortsEnabled = values["shortsEnabled"]?.toBooleanStrictOrNull() ?: base.shortsEnabled,
        rewardRisk = values["rewardRisk"]?.toDoubleOrNull()?.coerceAtLeast(0.1) ?: base.rewardRisk,
        pendingExpiry = values["pendingExpiry"]?.toIntOrNull()?.coerceAtLeast(0) ?: base.pendingExpiry,
        dailyMaxEntries = values["dailyMaxEntries"]?.toIntOrNull()?.coerceAtLeast(0) ?: base.dailyMaxEntries,
        moveStopToBreakEven = values["moveStopToBreakEven"]?.toBooleanStrictOrNull() ?: base.moveStopToBreakEven,
        breakEvenTriggerR = values["breakEvenTriggerR"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.breakEvenTriggerR,
        enableTrailingStop = values["enableTrailingStop"]?.toBooleanStrictOrNull() ?: base.enableTrailingStop,
        trailStartR = values["trailStartR"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.trailStartR,
        trailingDistance = values["trailingDistance"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.trailingDistance,
        spreadPoints = values["spreadPoints"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.spreadPoints,
        sessionFilter = values["sessionFilter"]?.takeIf { it.isNotBlank() } ?: base.sessionFilter,
        maxSpreadPctOfRisk = values["maxSpreadPctOfRisk"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.maxSpreadPctOfRisk,
        minAtrMult = values["minAtrMult"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.minAtrMult,
        maxAtrMult = values["maxAtrMult"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.maxAtrMult,
        useHtfTrend = values["useHtfTrend"]?.toBooleanStrictOrNull() ?: base.useHtfTrend,
        htfTimeframeMinutes = values["htfTimeframeMinutes"]?.toIntOrNull()?.coerceAtLeast(1) ?: base.htfTimeframeMinutes,
        htfEmaLength = values["htfEmaLength"]?.toIntOrNull()?.coerceAtLeast(2) ?: base.htfEmaLength,
        minEmaGapAtr = values["minEmaGapAtr"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.minEmaGapAtr,
        minBodyPct = values["minBodyPct"]?.toDoubleOrNull()?.coerceIn(0.0, 1.0) ?: base.minBodyPct,
        dailyMaxLosses = values["dailyMaxLosses"]?.toIntOrNull()?.coerceAtLeast(0) ?: base.dailyMaxLosses,
        minVolMult = values["minVolMult"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: base.minVolMult,
        slReentryCandles = values["slReentryCandles"]?.toIntOrNull()?.coerceIn(0, 5) ?: base.slReentryCandles,
        startDate = values["startDate"] ?: base.startDate,
        endDate = values["endDate"] ?: base.endDate
    )

    private fun hasBridgeTailGap(archLastMs: Long, tail: List<Candle>): Boolean {
        if (tail.isEmpty()) return true
        if (tail.first().openTimeMs - archLastMs > 90 * 60_000L) return true
        for (i in 1 until tail.size) {
            val gap = tail[i].openTimeMs - tail[i - 1].openTimeMs
            if (gap > 90 * 60_000L) {
                if (gap > 60L * 3_600_000L) return true
                val midDow = java.time.Instant.ofEpochMilli((tail[i - 1].openTimeMs + tail[i].openTimeMs) / 2L)
                    .atOffset(java.time.ZoneOffset.UTC).dayOfWeek
                if (midDow != java.time.DayOfWeek.SATURDAY && midDow != java.time.DayOfWeek.SUNDAY) return true
            }
        }
        return false
    }

    private fun syncDukascopyMarket(symbol: MarketSymbol, silent: Boolean, forceNetwork: Boolean = false) {
        if (!forceNetwork && liveSyncJob?.isActive == true) return
        liveSyncJob?.cancel()
        liveSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(isLiveSyncing = true, syncStatusText = "Loading FundingPips ${symbol.mt5Symbol}…") }
            var arch = ensurePackedMinuteForSymbol(symbol)
            if (arch == null) {
                _uiState.update { it.copy(isLiveSyncing = false, syncStatusText = "FundingPips archive unavailable") }
                return@launch
            }
            val tf = _uiState.value.activeTimeframe
            val step = maxOf(1, tf.minutes)
            val maxBars = if (step <= 3) 20_000 else if (step <= 15) 14_000 else 10_000
            var hasArchGap = false
            if (arch.size > 2) {
                val startScan = (arch.size - 3_000).coerceAtLeast(1)
                for (i in startScan until arch.size) {
                    val gap = arch.openMs[i] - arch.openMs[i - 1]
                    if (gap > 90 * 60_000L) {
                        if (gap > 60L * 3_600_000L) { hasArchGap = true; break }
                        val midDow = java.time.Instant.ofEpochMilli((arch.openMs[i - 1] + arch.openMs[i]) / 2L)
                            .atOffset(java.time.ZoneOffset.UTC).dayOfWeek
                        if (midDow != java.time.DayOfWeek.SATURDAY && midDow != java.time.DayOfWeek.SUNDAY) {
                            hasArchGap = true; break
                        }
                    }
                }
            }
            if (forceNetwork || hasArchGap) {
                val cleanBase = withContext(Dispatchers.IO) { runCatching { loader.loadFundingPipsMinuteArchive(symbol) }.getOrNull() }
                if (cleanBase != null) {
                    arch = cleanBase
                    fundingPipsArchives[symbol] = cleanBase
                    fundingPipsTails.remove(symbol)
                    when (symbol) {
                        MarketSymbol.BTCUSDT -> packedMinuteCache = cleanBase
                        MarketSymbol.XAUUSD -> xauPackedMinuteCache = cleanBase
                        MarketSymbol.NAS100 -> nas100PackedMinuteCache = cleanBase
                        else -> Unit
                    }
                    android.util.Log.i("BtcLabSync", "reloaded clean base ${symbol.mt5Symbol} lastMs=${cleanBase.lastMs} hasArchGap=$hasArchGap")
                }
            }
            val cachedTail = if (forceNetwork || hasArchGap) emptyList() else (fundingPipsTails[symbol] ?: withContext(Dispatchers.IO) {
                loader.loadFundingPipsTail(symbol).also { fundingPipsTails[symbol] = it }
            })
            val needFullTail = forceNetwork || hasArchGap || hasBridgeTailGap(arch.lastMs, cachedTail)
            val fetchLimit = if (needFullTail) 50_000 else 1500
            val sinceMs = if (needFullTail) (arch.lastMs - 60_000L) else (cachedTail.last().openTimeMs - 10 * 60_000L)
            val fetched = metaApiClient.fetchBridgeCandles(_uiState.value.mt5Config, symbol.mt5Symbol, 1, fetchLimit, sinceMs)
            android.util.Log.i("BtcLabSync", "bridge ${symbol.mt5Symbol} ok=${fetched.isSuccess} bars=${fetched.getOrNull()?.size ?: 0} err=${fetched.exceptionOrNull()?.message}")
            val newBars = fetched.getOrNull().orEmpty().filter { it.openTimeMs > arch.lastMs }
            val tail = loader.mergeCandles(cachedTail, newBars).filter { it.openTimeMs > arch.lastMs }
            if (tail.isNotEmpty()) {
                fundingPipsTails[symbol] = tail
                if (newBars.isNotEmpty()) withContext(Dispatchers.IO) { loader.saveFundingPipsTail(symbol, tail) }
            }
            lastSyncedBridgeTailAtMs = System.currentTimeMillis()
            if (_uiState.value.replayState.active || _uiState.value.activeSymbol != symbol) {
                _uiState.update { it.copy(isLiveSyncing = false) }
                return@launch
            }
            // Materialize the bridge tail once when it advances the archive. This
            // restores live strategy continuation while avoiding a five-year copy
            // on every poll: after caching, subsequent polls see no new tail until
            // another live candle arrives.
            var effectiveMinuteArch = arch
            if (tail.isNotEmpty() && tail.last().openTimeMs > arch.lastMs) {
                effectiveMinuteArch = withContext(Dispatchers.Default) { appendTailToArchive(arch, tail) }
                fundingPipsArchives[symbol] = effectiveMinuteArch
                when (symbol) {
                    MarketSymbol.BTCUSDT -> packedMinuteCache = effectiveMinuteArch
                    MarketSymbol.XAUUSD -> xauPackedMinuteCache = effectiveMinuteArch
                    MarketSymbol.NAS100 -> nas100PackedMinuteCache = effectiveMinuteArch
                    else -> Unit
                }
            }
            val effectiveTail = tail.filter { it.openTimeMs > effectiveMinuteArch.lastMs }
            val display = withContext(Dispatchers.Default) { buildDisplayFromPackedAndTail(effectiveMinuteArch, effectiveTail, step, maxBars) }
            val hud5m = withContext(Dispatchers.Default) { buildDisplayFromPackedAndTail(effectiveMinuteArch, effectiveTail, 5, 120) }
            val hud30m = withContext(Dispatchers.Default) { buildDisplayFromPackedAndTail(effectiveMinuteArch, effectiveTail, 30, 120) }
            val hourly = mergeSortedCandles(
                ensureHourlyForSymbol(symbol, effectiveMinuteArch),
                aggregateTailCandles(effectiveTail, 60)
            )
            val prevLastMs = _uiState.value.displayCandles.lastOrNull()?.openTimeMs ?: 0L
            val last = display.lastOrNull()
            val prev = display.getOrNull((display.size - 25).coerceAtLeast(0))
            val appendedNewer = last != null && last.openTimeMs > prevLastMs
            _uiState.update { st ->
                if (st.activeSymbol != symbol) st else st.copy(
                    displayCandles = display,
                    live5mCandles = hud5m,
                    live30mCandles = hud30m,
                    minuteArchive = effectiveMinuteArch,
                    hourlyCandles = hourly,
                    isLiveSyncing = false,
                    wsConnected = fetched.isSuccess,
                    wsStatusText = if (fetched.isSuccess) "MT5 M1 live" else "MT5 M1 unavailable",
                    lastSyncedPrice = last?.close,
                    priceChange24hPct = if (last != null && prev != null && prev.close > 0) (last.close - prev.close) / prev.close * 100 else null,
                    syncStatusText = if (fetched.isSuccess) "FundingPips MT5 live • ${display.size} ${tf.label} bars" else "FundingPips archive • live bridge unavailable",
                    latestNonce = if ((!silent || appendedNewer) && st.focusedPosition == null) st.latestNonce + 1 else st.latestNonce,
                    snackbarMessage = if (!silent && fetched.isFailure) fetched.exceptionOrNull()?.message else st.snackbarMessage
                )
            }
            if (hourly.isNotEmpty()) {
                // The packed archive remains immutable; use the overlaid tail's
                // timestamp for refresh throttling so live strategy state can still
                // update without copying the archive.
                val latestMinMs = effectiveTail.lastOrNull()?.openTimeMs ?: effectiveMinuteArch.lastMs
                val needsInitialSim = _uiState.value.allPositions.isEmpty() && _uiState.value.chartScripts.any { it.kind == "strategy" && it.visible }
                if (latestMinMs > lastStrategyCandleSyncMs || needsInitialSim) {
                    lastStrategyCandleSyncMs = latestMinMs
                    refreshActiveStrategyOnNewCandles(symbol, hourly, effectiveMinuteArch)
                }
            }
        }
    }

    private var lastStrategyCandleSyncMs: Long = 0L
    private var lastStrategyRefreshWallMs: Long = 0L
    // A cancelled live-sync coroutine may still be inside the CPU-bound simulator until
    // its current loop yields. Do not allow a second full-archive refresh to overlap it.
    private var strategyRefreshInFlight = false

    private fun appendTailToArchive(
        arch: com.btcusdt.lab.model.PackedMinuteArchive,
        tail: List<Candle>
    ): com.btcusdt.lab.model.PackedMinuteArchive {
        if (tail.isEmpty()) return arch
        val baseN = arch.size
        val extraN = tail.size
        val total = baseN + extraN
        val scale = arch.priceScale.toDouble()
        val openMs = arch.openMs.copyOf(total)
        val openC = arch.openCents.copyOf(total)
        val highC = arch.highCents.copyOf(total)
        val lowC = arch.lowCents.copyOf(total)
        val closeC = arch.closeCents.copyOf(total)
        val vols = IntArray(total)
        val srcVols = arch.tickVolumes
        if (srcVols != null) {
            System.arraycopy(srcVols, 0, vols, 0, minOf(srcVols.size, baseN))
        }
        for (i in 0 until extraN) {
            val c = tail[i]
            val idx = baseN + i
            openMs[idx] = c.openTimeMs
            openC[idx] = kotlin.math.round(c.open * scale).toInt()
            highC[idx] = kotlin.math.round(c.high * scale).toInt()
            lowC[idx] = kotlin.math.round(c.low * scale).toInt()
            closeC[idx] = kotlin.math.round(c.close * scale).toInt()
            vols[idx] = c.volume.toInt().coerceAtLeast(0)
        }
        return com.btcusdt.lab.model.PackedMinuteArchive(
            openMs = openMs,
            openCents = openC,
            highCents = highC,
            lowCents = lowC,
            closeCents = closeC,
            priceScale = arch.priceScale,
            tickVolumes = vols
        )
    }

    private suspend fun refreshActiveStrategyOnNewCandles(
        symbol: MarketSymbol,
        hourly: List<Candle>,
        fullMinuteArch: com.btcusdt.lab.model.PackedMinuteArchive,
        ignoreSymbolMismatch: Boolean = false,
        force: Boolean = false
    ) {
        val st = _uiState.value
        if (!ignoreSymbolMismatch && st.activeSymbol != symbol) return
        val now = System.currentTimeMillis()
        if (!force && now - lastStrategyRefreshWallMs < 5 * 60_000L) return
        val visibleStrats = st.chartScripts.filter { it.kind == "strategy" && it.visible }
        val activeScript = visibleStrats.lastOrNull {
            com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode)?.first == symbol ||
                com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(it.pineCode)?.first == symbol
        } ?: visibleStrats.lastOrNull() ?: return
        if (strategyRefreshInFlight) return
        strategyRefreshInFlight = true
        lastStrategyRefreshWallMs = now
        val fiveEmaDecoded = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(activeScript.pineCode)
        val liqDecoded = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(activeScript.pineCode)
        try {
            val effFiveEmaCfg = fiveEmaDecoded?.let { effectiveFiveEmaConfig(it.second, st) }
            val (newLegs, rawBaseLegs) = withContext(Dispatchers.Default) {
                when {
                    fiveEmaDecoded != null && effFiveEmaCfg != null && fiveEmaDecoded.first == symbol -> {
                        val simLegs = com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(hourly, fullMinuteArch, effFiveEmaCfg)
                        val needRawBe = effFiveEmaCfg.slCushionR > 0.0 || effFiveEmaCfg.tpTrimR > 0.0 || effFiveEmaCfg.beOverrideMode != "NONE"
                        val baseLegs = if (needRawBe) {
                            com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(
                                hourly, fullMinuteArch,
                                effFiveEmaCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                            )
                        } else null
                        simLegs to baseLegs
                    }
                    liqDecoded != null && liqDecoded.first == symbol ->
                        com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, fullMinuteArch, liqDecoded.second) to null
                    else -> null to null
                }
            }
            if (newLegs != null) {
            val (rawPositions, openCnt) = TradeAccounting.groupPositions(newLegs)
            android.util.Log.i("BtcLabStrategy", "refresh symbol=$symbol legs=${newLegs.size} positions=${rawPositions.size} archiveLast=${fullMinuteArch.lastMs} force=$force")
            val rawBasePositions = rawBaseLegs?.let { TradeAccounting.groupPositions(it).first } ?: emptyList()
            val baseFiltered = applyAllPositionFilters(
                rawPositions, st.excludeWeekends, st.timezoneMode,
                st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
            )
            val effectivePositions = if (fiveEmaDecoded != null) baseFiltered else {
                val precApplied = TradeAccounting.applyPrecisionTuning(baseFiltered, hourly, st.perfSlCushionR, st.perfTpTrimR, minuteArchive = fullMinuteArch)
                TradeAccounting.applyBeOverride(precApplied, hourly, st.beOverrideMode, st.beLockTriggerR, st.beLockProfitR, minuteArchive = fullMinuteArch)
            }
            val newStats = TradeAccounting.computeStats(
                allPositions = effectivePositions,
                includedZones = st.includedZones,
                openPositions = openCnt,
                brokerEngineDrawdown = null
            )
            withContext(Dispatchers.IO) { loader.saveActivePositionsCache(st.activeRunLabel, rawPositions) }
            _uiState.update { cur ->
                if (!ignoreSymbolMismatch && cur.activeSymbol != symbol) cur else {
                    val updatedScripts = compactInactiveScripts(cur.chartScripts.map { cs ->
                        if (cs.id == activeScript.id) {
                            cs.copy(
                                subtitle = "${newStats.closedPositions} trades • PF ${"%.2f".format(newStats.profitFactor)}",
                                positions = rawPositions,
                                openLegs = newLegs.filter { !it.isClosed },
                                stats = newStats
                            )
                        } else cs
                    })
                    loader.saveChartScriptsState(updatedScripts)
                    cur.copy(
                        allPositions = rawPositions,
                        openLegs = newLegs.filter { !it.isClosed },
                        openPositionsCount = openCnt,
                        activeSimNativeFiveEma = fiveEmaDecoded != null,
                        activeRawFiveEmaPositions = if (fiveEmaDecoded != null) rawBasePositions else cur.activeRawFiveEmaPositions,
                        stats = newStats,
                        chartScripts = updatedScripts
                    )
                }
            }
            }
        } finally {
            strategyRefreshInFlight = false
        }
    }

    // --- Market Chart Timeframes & Live Binance Spot Sync ---

    fun selectTimeframe(tf: Timeframe) {
        loader.saveTimeframe(tf)
        val sym = _uiState.value.activeSymbol
        val arch = fundingPipsArchives[sym]
        if (arch != null && !_uiState.value.replayState.active) {
            viewModelScope.launch {
                val tail = fundingPipsTails[sym].orEmpty().filter { it.openTimeMs > arch.lastMs }
                val step = maxOf(1, tf.minutes)
                val maxBars = if (step <= 3) 20_000 else if (step <= 15) 14_000 else 10_000
                val rebuilt = withContext(Dispatchers.Default) {
                    buildDisplayFromPackedAndTail(arch, tail, step, maxBars)
                }
                _uiState.update { cur ->
                    if (cur.activeSymbol != sym) cur else cur.copy(
                        activeTimeframe = tf,
                        displayCandles = if (rebuilt.isNotEmpty()) rebuilt else cur.displayCandles
                    )
                }
                syncDukascopyMarket(sym, silent = true)
            }
        } else {
            _uiState.update { it.copy(activeTimeframe = tf) }
            if (!_uiState.value.replayState.active) syncDukascopyMarket(sym, silent = true)
        }
    }

    private fun buildDisplayCandlesFor(hourly: List<Candle>, tf: Timeframe): List<Candle> {
        return when (tf) {
            Timeframe.AUTO, Timeframe.H1 -> hourly
            Timeframe.H2 -> loader.aggregateCandles(hourly, 120)
            Timeframe.H3 -> loader.aggregateCandles(hourly, 180)
            Timeframe.H4 -> loader.aggregateCandles(hourly, 240)
            Timeframe.H6 -> loader.aggregateCandles(hourly, 360)
            Timeframe.H8 -> loader.aggregateCandles(hourly, 480)
            Timeframe.H12 -> loader.aggregateCandles(hourly, 720)
            Timeframe.D1 -> loader.aggregateCandles(hourly, 1440)
            else -> hourly
        }
    }

    fun syncLiveBinance(silent: Boolean = false) {
        if (!_uiState.value.replayState.active) syncDukascopyMarket(_uiState.value.activeSymbol, silent, forceNetwork = true)
    }

    fun jumpToLatest() {
        _uiState.update {
            it.copy(
                latestNonce = it.latestNonce + 1,
                focusedPosition = null,
                destination = WorkspaceDestination.MARKET
            )
        }
    }

    fun fitLatestSession() {
        val plans = _uiState.value.plans
        val candles = _uiState.value.displayCandles
        if (candles.isEmpty()) return
        val targetMs = if (plans.isNotEmpty()) {
            val latestPlanMs = plans.last().sessionMs
            if (latestPlanMs <= candles.last().openTimeMs && latestPlanMs >= candles.first().openTimeMs) latestPlanMs
            else plans.lastOrNull { it.sessionMs <= candles.last().openTimeMs }?.sessionMs ?: candles.last().openTimeMs
        } else candles.last().openTimeMs

        _uiState.update {
            it.copy(
                jumpToTimeMs = targetMs,
                jumpVisibleBars = 52f,
                jumpNonce = it.jumpNonce + 1,
                destination = WorkspaceDestination.MARKET
            )
        }
    }

    fun selectTimelineRange(days: Int) {
        val st = _uiState.value
        val candles = st.displayCandles
        if (candles.isEmpty()) return
        // For 1Y / 5Y on sub-hourly timeframes, seamlessly switch to 1H where full 5Y archive (2021-11-18 -> now) is loaded locally
        if (days >= 90 && st.activeTimeframe.isLiveIntraday && st.activeSymbol == MarketSymbol.BTCUSDT && st.hourlyCandles.size > 1000) {
            val h1 = buildDisplayCandlesFor(st.hourlyCandles, Timeframe.H1)
            val barsNeeded = (days * 24f).coerceIn(48f, max(60f, h1.size.toFloat()))
            loader.saveTimeframe(Timeframe.H1)
            _uiState.update {
                it.copy(
                    activeTimeframe = Timeframe.H1,
                    displayCandles = h1,
                    jumpToTimeMs = h1.last().openTimeMs,
                    jumpVisibleBars = barsNeeded,
                    jumpNonce = it.jumpNonce + 1,
                    syncStatusText = "Vela BTCUSDT 1H • ${h1.size} bars",
                    snackbarMessage = "Switched to 1H archive to view ${days}d history"
                )
            }
            return
        }
        val tfMins = st.activeTimeframe.minutes.coerceAtLeast(1)
        val barsNeeded = ((days * 1440.0) / tfMins).toFloat().coerceIn(35f, max(60f, candles.size.toFloat()))
        val targetStartMs = candles.last().openTimeMs - days * 86_400_000L
        if (st.activeSymbol == MarketSymbol.BTCUSDT && st.activeTimeframe.isLiveIntraday && targetStartMs < candles.first().openTimeMs) {
            loadOlderChartHistory(candles.first().openTimeMs)
        }
        _uiState.update {
            it.copy(
                jumpToTimeMs = candles.last().openTimeMs,
                jumpVisibleBars = barsNeeded,
                jumpNonce = it.jumpNonce + 1
            )
        }
    }

    /**
     * Automatically fetches older historical Binance klines when panning left past currently loaded intraday bars,
     * merging into disk cache and prepending seamlessly onto displayCandles.
     */
    fun loadOlderChartHistory(beforeMs: Long) {
        if (olderHistoryJob?.isActive == true) return
        val symbol = _uiState.value.activeSymbol
        val tf = _uiState.value.activeTimeframe
        olderHistoryJob = viewModelScope.launch {
            val arch = ensurePackedMinuteForSymbol(symbol) ?: return@launch
            val step = maxOf(1, tf.minutes)
            val end = arch.openMs.binarySearch(beforeMs).let { if (it < 0) -it - 1 else it }
            val first = (end - step * 5000).coerceAtLeast(0)
            val raw = ArrayList<Candle>(end - first)
            val scale = arch.priceScale.toDouble()
            for (i in first until end) raw.add(Candle(arch.openMs[i], arch.openCents[i] / scale,
                arch.highCents[i] / scale, arch.lowCents[i] / scale, arch.closeCents[i] / scale,
                (arch.tickVolumes?.get(i) ?: 0).toDouble(), 1, false))
            val older = if (step == 1) raw else loader.aggregateCandles(raw, step)
            _uiState.update { st ->
                if (st.activeSymbol != symbol || st.activeTimeframe != tf) st else st.copy(
                    displayCandles = loader.mergeCandles(older, st.displayCandles),
                    syncStatusText = "FundingPips ${symbol.mt5Symbol} • loaded older ${tf.label} bars"
                )
            }
        }
    }

    fun stepAppliedTrade(delta: Int) {
        val st = _uiState.value
        val list = st.allPositions.sortedBy { it.entryMs }
        if (list.isEmpty()) return
        val curIdx = st.focusedPosition?.let { f -> list.indexOfFirst { it.id == f.id && it.entryMs == f.entryMs } } ?: list.lastIndex
        val nextIdx = (curIdx + delta).coerceIn(0, list.lastIndex)
        focusTradeOnChart(list[nextIdx])
    }

    fun focusTradeOnChart(position: AccountedPosition) {
        val st = _uiState.value
        val stepMs = st.activeTimeframe.minutes.coerceAtLeast(1) * 60_000L
        val durationBars = ((position.exitMs - position.entryMs).coerceAtLeast(stepMs) / stepMs.toFloat())
        // Port of pineChartWindow: include warmup/context bars around entry->exit
        val targetVis = (durationBars * 2.4f + 28f).coerceIn(42f, 220f)
        val midTimeMs = (position.entryMs + position.exitMs) / 2L
        _uiState.update {
            it.copy(
                focusedPosition = position,
                jumpToTimeMs = midTimeMs,
                jumpVisibleBars = targetVis,
                jumpNonce = it.jumpNonce + 1,
                destination = WorkspaceDestination.MARKET
            )
        }
    }

    fun clearFocusedTrade() {
        _uiState.update { it.copy(focusedPosition = null) }
    }

    fun fitAllTradesOnChart() {
        val st = _uiState.value
        val positions = st.allPositions.filter { it.zone in st.includedZones }
        if (positions.isEmpty() || st.displayCandles.isEmpty()) return
        val minEntry = positions.minOf { it.entryMs }
        val maxExit = positions.maxOf { it.exitMs }
        val stepMs = st.activeTimeframe.minutes.coerceAtLeast(1) * 60_000L
        val spanBars = ((maxExit - minEntry) / stepMs.toFloat()).coerceIn(60f, 600f)
        val midTimeMs = (minEntry + maxExit) / 2L
        _uiState.update {
            it.copy(
                jumpToTimeMs = midTimeMs,
                jumpVisibleBars = spanBars,
                jumpNonce = it.jumpNonce + 1,
                destination = WorkspaceDestination.MARKET,
                snackbarMessage = "Showing ${positions.size} trades on chart"
            )
        }
    }

    fun jumpToSessionTime(sessionMs: Long) {
        _uiState.update {
            it.copy(
                jumpToTimeMs = sessionMs,
                jumpVisibleBars = 54f,
                jumpNonce = it.jumpNonce + 1,
                showSessionJumpSheet = false,
                destination = WorkspaceDestination.MARKET
            )
        }
    }

    // --- Strategy Tester Zone Inclusion Toggles ---

    fun toggleZoneFilter(zone: String) {
        val current = _uiState.value.includedZones
        val next = if (zone in current) current - zone else current + zone
        recomputeStatsForZones(next)
    }

    fun setIncludedZones(zones: Set<String>) {
        recomputeStatsForZones(zones)
    }

    fun toggleExcludeWeekends() {
        val st = _uiState.value
        val nextExclude = !st.excludeWeekends
        loader.saveExcludeWeekends(nextExclude)
        val filtered = applyAllPositionFilters(
            st.allPositions, nextExclude, st.timezoneMode,
            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
        )
        val anyPerf = st.perfExcludedWeekdays.isNotEmpty() || st.perfExcludedHours.isNotEmpty() || st.perfSkipNewsDays || st.perfDirectionFilter != "BOTH"
        val newStats = TradeAccounting.computeStats(
            allPositions = filtered,
            includedZones = st.includedZones,
            openPositions = st.openPositionsCount,
            brokerEngineDrawdown = if (nextExclude || anyPerf) null else st.brokerEngineDrawdown
        )
        _uiState.update { it.copy(excludeWeekends = nextExclude, stats = newStats) }
    }

    fun updatePerfTuning(
        excludedWeekdays: Set<String> = _uiState.value.perfExcludedWeekdays,
        excludedHours: Set<Int> = _uiState.value.perfExcludedHours,
        skipNewsDays: Boolean = _uiState.value.perfSkipNewsDays,
        directionFilter: String = _uiState.value.perfDirectionFilter
    ) {
        val st = _uiState.value
        loader.savePerfTuning(
            RepoDataLoader.PerfTuningPrefs(excludedWeekdays, excludedHours, skipNewsDays, directionFilter, st.perfSlCushionR, st.perfTpTrimR, st.beOverrideMode, st.beLockTriggerR, st.beLockProfitR)
        )
        _uiState.update {
            it.copy(
                perfExcludedWeekdays = excludedWeekdays,
                perfExcludedHours = excludedHours,
                perfSkipNewsDays = skipNewsDays,
                perfDirectionFilter = directionFilter
            )
        }
        viewModelScope.launch {
            val cur = _uiState.value
            val anyPerf = excludedWeekdays.isNotEmpty() || excludedHours.isNotEmpty() || skipNewsDays || directionFilter != "BOTH" || cur.perfSlCushionR > 0.0 || cur.perfTpTrimR > 0.0 || cur.beOverrideMode != "NONE"
            val newStats = withContext(Dispatchers.Default) {
                val filtered = applyAllPositionFilters(
                    cur.allPositions, cur.excludeWeekends, cur.timezoneMode,
                    excludedWeekdays, excludedHours, skipNewsDays, directionFilter
                )
                val tuned = if (cur.activeSimNativeFiveEma) filtered else {
                    val arch = cur.minuteArchive ?: fundingPipsArchives[cur.activeSymbol]
                    val prec = TradeAccounting.applyPrecisionTuning(filtered, cur.hourlyCandles, cur.perfSlCushionR, cur.perfTpTrimR, minuteArchive = arch)
                    TradeAccounting.applyBeOverride(prec, cur.hourlyCandles, cur.beOverrideMode, cur.beLockTriggerR, cur.beLockProfitR, minuteArchive = arch)
                }
                TradeAccounting.computeStats(
                    allPositions = tuned,
                    includedZones = cur.includedZones,
                    openPositions = cur.openPositionsCount,
                    brokerEngineDrawdown = if (cur.excludeWeekends || anyPerf) null else cur.brokerEngineDrawdown
                )
            }
            _uiState.update { s ->
                val updatedScripts = compactInactiveScripts(s.chartScripts.map { cs ->
                    if (cs.kind == "strategy" && cs.visible) {
                        cs.copy(subtitle = "${newStats.closedPositions} trades • PF ${"%.2f".format(newStats.profitFactor)}", stats = newStats)
                    } else cs
                })
                s.copy(stats = newStats, chartScripts = updatedScripts)
            }
        }
    }

    fun updateStrategyAdvisorConfig(config: com.btcusdt.lab.model.StrategyAdvisorConfig) {
        _uiState.update { it.copy(strategyAdvisorConfig = config) }
    }

    fun runStrategyAdvisor() {
        strategyAdvisorJob?.cancel()
        val snapshot = _uiState.value
        val base = snapshot.activeRawFiveEmaPositions.ifEmpty { snapshot.allPositions }
        if (base.isEmpty()) {
            _uiState.update { it.copy(strategyAdvisorStatus = "Add or run a strategy first") }
            return
        }
        strategyAdvisorJob = viewModelScope.launch {
            _uiState.update { it.copy(isRunningStrategyAdvisor = true, strategyAdvisorProgress = 0f, strategyAdvisorStatus = "Testing ordered pipelines…") }
            runCatching {
                withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.StrategyAdvisorEngine.run(
                        symbol = snapshot.activeSymbol,
                        base = base,
                        candles = snapshot.hourlyCandles,
                        archive = snapshot.minuteArchive,
                        config = snapshot.strategyAdvisorConfig
                    ) { p ->
                        _uiState.update { it.copy(strategyAdvisorProgress = p, strategyAdvisorStatus = "Testing ${(p * 100).toInt()}%") }
                    }
                }
            }.onSuccess { results ->
                val best = results.firstOrNull()
                val report = best?.let {
                    "Top pipeline: ${it.shortOrder}. Net ${"%.0f".format(it.netPnl)}, DD ${"%.0f".format(it.maxDrawdown)}, WR ${"%.1f".format(it.winRate)}%, max losing streak ${it.maxLossStreak}. Apply it to Strategy to validate the same settings on the live ledger."
                } ?: "No candidate met the minimum trade count. Lower Min trades or widen the parameter grid."
                _uiState.update { it.copy(strategyAdvisorResults = results, strategyAdvisorReport = report, isRunningStrategyAdvisor = false, strategyAdvisorProgress = 1f, strategyAdvisorStatus = "${results.size} ranked presets") }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _uiState.update { it.copy(isRunningStrategyAdvisor = false, strategyAdvisorStatus = "Advisor error: ${err.message}") }
            }
        }
    }

    fun cancelStrategyAdvisor() {
        strategyAdvisorJob?.cancel()
        _uiState.update { it.copy(isRunningStrategyAdvisor = false, strategyAdvisorStatus = "Advisor cancelled") }
    }

    fun saveStrategyAdvisorPreset(result: com.btcusdt.lab.model.StrategyAdvisorResult) {
        val updated = (_uiState.value.savedStrategyAdvisorResults.filterNot { it.id == result.id } + result).takeLast(50)
        loader.saveStrategyAdvisorResults(updated)
        _uiState.update { it.copy(savedStrategyAdvisorResults = updated, snackbarMessage = "Saved advisor preset") }
    }

    fun deleteStrategyAdvisorPreset(id: String) {
        val updated = _uiState.value.savedStrategyAdvisorResults.filterNot { it.id == id }
        loader.saveStrategyAdvisorResults(updated)
        _uiState.update { it.copy(savedStrategyAdvisorResults = updated) }
    }

    fun applyStrategyAdvisorPreset(result: com.btcusdt.lab.model.StrategyAdvisorResult, destination: WorkspaceDestination = WorkspaceDestination.STRATEGY_TESTER) {
        val st = _uiState.value
        loader.savePerfTuning(
            RepoDataLoader.PerfTuningPrefs(
                result.excludedDays, result.excludedHours, false, "BOTH",
                result.slCushionR, result.tpTrimR, result.beMode, result.beTriggerR, result.beProfitR
            )
        )
        _uiState.update {
            it.copy(
                destination = destination,
                perfExcludedWeekdays = result.excludedDays,
                perfExcludedHours = result.excludedHours,
                perfSkipNewsDays = false,
                perfDirectionFilter = "BOTH",
                perfSlCushionR = result.slCushionR,
                perfTpTrimR = result.tpTrimR,
                beOverrideMode = result.beMode,
                beLockTriggerR = result.beTriggerR,
                beLockProfitR = result.beProfitR,
                snackbarMessage = "Applied advisor preset · ${result.shortOrder}"
            )
        }
        // Reuse one recalculation pass so a one-tap apply cannot start three
        // overlapping five-year simulations.
        viewModelScope.launch {
            val cur = _uiState.value
            val raw = cur.activeRawFiveEmaPositions.ifEmpty { cur.allPositions }
            val tuned = withContext(Dispatchers.Default) {
                val filtered = TradeAccounting.filterByPerfTuning(raw, cur.perfExcludedWeekdays, cur.perfExcludedHours)
                val precision = TradeAccounting.applyPrecisionTuning(filtered, cur.hourlyCandles, cur.perfSlCushionR, cur.perfTpTrimR, cur.minuteArchive)
                TradeAccounting.applyBeOverride(precision, cur.hourlyCandles, cur.beOverrideMode, cur.beLockTriggerR, cur.beLockProfitR, cur.minuteArchive)
            }
            val stats = TradeAccounting.computeStats(tuned, includedZones = cur.includedZones, openPositions = cur.openPositionsCount)
            _uiState.update { s ->
                val scripts = compactInactiveScripts(s.chartScripts.map { cs ->
                    if (cs.kind == "strategy" && cs.visible) cs.copy(positions = tuned, openLegs = tuned.flatMap { it.legs }.filter { !it.isClosed }, stats = stats, subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}") else cs
                })
                s.copy(allPositions = tuned, stats = stats, chartScripts = scripts)
            }
        }
    }

    fun updatePerfPrecision(slCushionR: Double, tpTrimR: Double) {
        val st = _uiState.value
        val sCush = slCushionR.coerceAtLeast(0.0)
        val tTrim = tpTrimR.coerceAtLeast(0.0)
        loader.savePerfTuning(
            RepoDataLoader.PerfTuningPrefs(st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter, sCush, tTrim, st.beOverrideMode, st.beLockTriggerR, st.beLockProfitR)
        )
        val decodedFiveEmaSym = st.chartScripts
            .lastOrNull { it.kind == "strategy" && it.visible && com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null }
            ?.let { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode)?.first }
        if (decodedFiveEmaSym != null) {
            _uiState.update {
                it.copy(
                    perfSlCushionR = sCush,
                    perfTpTrimR = tTrim,
                    isRunningStrategy = true,
                    strategyRunProgress = 0.35f,
                    strategyRunMessage = "Recalculating precision on 1m archive…",
                    snackbarMessage = when {
                        sCush > 0.0 && tTrim > 0.0 -> "Precision applied: SL +${"%.2f".format(sCush)}R & TP -${"%.2f".format(tTrim)}R"
                        sCush > 0.0 -> "Precision applied: SL +${"%.2f".format(sCush)}R"
                        tTrim > 0.0 -> "Precision applied: TP -${"%.2f".format(tTrim)}R"
                        else -> "Precision settings reset"
                    }
                )
            }
            viewModelScope.launch {
                try {
                    val cur = _uiState.value
                    val arch = ensurePackedMinuteWithTail(decodedFiveEmaSym) ?: cur.minuteArchive ?: return@launch
                    val symHourly = ensureHourlyForSymbol(decodedFiveEmaSym, arch)
                    while (strategyRefreshInFlight) delay(100L)
                    refreshActiveStrategyOnNewCandles(decodedFiveEmaSym, symHourly, arch, ignoreSymbolMismatch = true, force = true)
                } finally {
                    _uiState.update { it.copy(isRunningStrategy = false, strategyRunProgress = 1f, strategyRunMessage = null) }
                }
            }
            return
        }
        _uiState.update {
            it.copy(
                perfSlCushionR = sCush,
                perfTpTrimR = tTrim,
                activeSimNativeFiveEma = false,
                isRunningStrategy = true,
                strategyRunProgress = 0.45f,
                strategyRunMessage = "Applying 1m precision tuning…"
            )
        }
        viewModelScope.launch {
            try {
                val cur = _uiState.value
                val arch = cur.minuteArchive ?: ensurePackedMinuteWithTail(cur.activeSymbol)
                val symHourly = if (cur.hourlyCandles.isNotEmpty()) cur.hourlyCandles else ensureHourlyForSymbol(cur.activeSymbol, arch)
                val anyPerf = cur.perfExcludedWeekdays.isNotEmpty() || cur.perfExcludedHours.isNotEmpty() || cur.perfSkipNewsDays || cur.perfDirectionFilter != "BOTH" || sCush > 0.0 || tTrim > 0.0 || cur.beOverrideMode != "NONE"
                val newStats = withContext(Dispatchers.Default) {
                    val baseFiltered = applyAllPositionFilters(
                        cur.allPositions, cur.excludeWeekends, cur.timezoneMode,
                        cur.perfExcludedWeekdays, cur.perfExcludedHours, cur.perfSkipNewsDays, cur.perfDirectionFilter
                    )
                    val precisionApplied = TradeAccounting.applyBeOverride(
                        TradeAccounting.applyPrecisionTuning(baseFiltered, symHourly, sCush, tTrim, minuteArchive = arch),
                        symHourly, cur.beOverrideMode, cur.beLockTriggerR, cur.beLockProfitR, minuteArchive = arch
                    )
                    TradeAccounting.computeStats(
                        allPositions = precisionApplied,
                        includedZones = cur.includedZones,
                        openPositions = cur.openPositionsCount,
                        brokerEngineDrawdown = if (cur.excludeWeekends || anyPerf) null else cur.brokerEngineDrawdown
                    )
                }
                _uiState.update { s ->
                    val updatedScripts = compactInactiveScripts(s.chartScripts.map { cs ->
                        if (cs.kind == "strategy" && cs.visible) {
                            cs.copy(subtitle = "${newStats.closedPositions} trades • PF ${"%.2f".format(newStats.profitFactor)}", stats = newStats)
                        } else cs
                    })
                    s.copy(
                        stats = newStats,
                        chartScripts = updatedScripts,
                        snackbarMessage = when {
                            sCush > 0.0 && tTrim > 0.0 -> "Precision applied: SL +${"%.2f".format(sCush)}R & TP -${"%.2f".format(tTrim)}R"
                            sCush > 0.0 -> "Precision applied: SL +${"%.2f".format(sCush)}R"
                            tTrim > 0.0 -> "Precision applied: TP -${"%.2f".format(tTrim)}R"
                            else -> "Precision settings reset"
                        }
                    )
                }
            } finally {
                _uiState.update { it.copy(isRunningStrategy = false, strategyRunProgress = 1f, strategyRunMessage = null) }
            }
        }
    }

    fun updateBeOverride(mode: String, lockTriggerR: Double = _uiState.value.beLockTriggerR, lockProfitR: Double = _uiState.value.beLockProfitR) {
        val st = _uiState.value
        loader.savePerfTuning(
            RepoDataLoader.PerfTuningPrefs(st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter, st.perfSlCushionR, st.perfTpTrimR, mode, lockTriggerR, lockProfitR)
        )
        val decodedFiveEmaSym = st.chartScripts
            .lastOrNull { it.kind == "strategy" && it.visible && com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null }
            ?.let { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode)?.first }
        if (decodedFiveEmaSym != null) {
            _uiState.update {
                it.copy(
                    beOverrideMode = mode,
                    beLockTriggerR = lockTriggerR,
                    beLockProfitR = lockProfitR,
                    isRunningStrategy = true,
                    strategyRunProgress = 0.35f,
                    strategyRunMessage = "Recalculating BE policy on 1m archive…",
                    snackbarMessage = when (mode) {
                        "NO_BE" -> "BE Override: No BE (Take SL or TP)"
                        "PROFIT_LOCK" -> "BE Override: Lock +${lockProfitR}R after ${lockTriggerR}R"
                        else -> "BE Override reset to strategy default"
                    }
                )
            }
            viewModelScope.launch {
                try {
                    val cur = _uiState.value
                    val arch = ensurePackedMinuteWithTail(decodedFiveEmaSym) ?: cur.minuteArchive ?: return@launch
                    val symHourly = ensureHourlyForSymbol(decodedFiveEmaSym, arch)
                    while (strategyRefreshInFlight) delay(100L)
                    refreshActiveStrategyOnNewCandles(decodedFiveEmaSym, symHourly, arch, ignoreSymbolMismatch = true, force = true)
                } finally {
                    _uiState.update { it.copy(isRunningStrategy = false, strategyRunProgress = 1f, strategyRunMessage = null) }
                }
            }
            return
        }
        _uiState.update {
            it.copy(
                beOverrideMode = mode,
                beLockTriggerR = lockTriggerR,
                beLockProfitR = lockProfitR,
                activeSimNativeFiveEma = false,
                isRunningStrategy = true,
                strategyRunProgress = 0.45f,
                strategyRunMessage = "Applying BE policy on 1m archive…"
            )
        }
        viewModelScope.launch {
            try {
                val cur = _uiState.value
                val arch = cur.minuteArchive ?: ensurePackedMinuteWithTail(cur.activeSymbol)
                val symHourly = if (cur.hourlyCandles.isNotEmpty()) cur.hourlyCandles else ensureHourlyForSymbol(cur.activeSymbol, arch)
                val anyPerf = cur.perfExcludedWeekdays.isNotEmpty() || cur.perfExcludedHours.isNotEmpty() || cur.perfSkipNewsDays || cur.perfDirectionFilter != "BOTH" || cur.perfSlCushionR > 0.0 || cur.perfTpTrimR > 0.0 || mode != "NONE"
                val newStats = withContext(Dispatchers.Default) {
                    val baseFiltered = applyAllPositionFilters(
                        cur.allPositions, cur.excludeWeekends, cur.timezoneMode,
                        cur.perfExcludedWeekdays, cur.perfExcludedHours, cur.perfSkipNewsDays, cur.perfDirectionFilter
                    )
                    val precApplied = TradeAccounting.applyPrecisionTuning(baseFiltered, symHourly, cur.perfSlCushionR, cur.perfTpTrimR, minuteArchive = arch)
                    val beApplied = TradeAccounting.applyBeOverride(precApplied, symHourly, mode, lockTriggerR, lockProfitR, minuteArchive = arch)
                    TradeAccounting.computeStats(
                        allPositions = beApplied,
                        includedZones = cur.includedZones,
                        openPositions = cur.openPositionsCount,
                        brokerEngineDrawdown = if (cur.excludeWeekends || anyPerf) null else cur.brokerEngineDrawdown
                    )
                }
                _uiState.update { s ->
                    val updatedScripts = compactInactiveScripts(s.chartScripts.map { cs ->
                        if (cs.kind == "strategy" && cs.visible) {
                            cs.copy(subtitle = "${newStats.closedPositions} trades • PF ${"%.2f".format(newStats.profitFactor)}", stats = newStats)
                        } else cs
                    })
                    s.copy(
                        stats = newStats,
                        chartScripts = updatedScripts,
                        snackbarMessage = when (mode) {
                            "NO_BE" -> "BE Override: No BE (Take SL or TP)"
                            "PROFIT_LOCK" -> "BE Override: Lock +${lockProfitR}R after ${lockTriggerR}R"
                            else -> "BE Override reset to strategy default"
                        }
                    )
                }
            } finally {
                _uiState.update { it.copy(isRunningStrategy = false, strategyRunProgress = 1f, strategyRunMessage = null) }
            }
        }
    }

    private fun applyAllPositionFilters(
        positions: List<AccountedPosition>,
        excludeWeekends: Boolean,
        tz: TimezoneMode,
        excludedWeekdays: Set<String>,
        excludedHours: Set<Int>,
        skipNewsDays: Boolean,
        directionFilter: String
    ): List<AccountedPosition> {
        val wkndFiltered = filterWeekendPositions(positions, excludeWeekends, tz)
        return TradeAccounting.filterByPerfTuning(
            positions = wkndFiltered,
            excludedWeekdays = excludedWeekdays,
            excludedHours = excludedHours,
            skipNewsDays = skipNewsDays,
            directionFilter = directionFilter
        )
    }

    private fun filterWeekendPositions(
        positions: List<AccountedPosition>,
        excludeWeekends: Boolean,
        tz: TimezoneMode
    ): List<AccountedPosition> {
        if (!excludeWeekends) return positions
        val offsetMs = if (tz == TimezoneMode.IST) 19_800_000L else 0L
        return positions.filter { p ->
            val day = ((p.entryMs + offsetMs) / 86_400_000L).toInt()
            val dow = ((day + 4) % 7 + 7) % 7
            dow != 0 && dow != 6
        }
    }

    private fun recomputeStatsForZones(zones: Set<String>) {
        val st = _uiState.value
        val filtered = applyAllPositionFilters(
            st.allPositions, st.excludeWeekends, st.timezoneMode,
            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
        )
        val anyPerf = st.perfExcludedWeekdays.isNotEmpty() || st.perfExcludedHours.isNotEmpty() || st.perfSkipNewsDays || st.perfDirectionFilter != "BOTH"
        val newStats = TradeAccounting.computeStats(
            allPositions = filtered,
            includedZones = zones,
            openPositions = st.openPositionsCount,
            brokerEngineDrawdown = if (st.excludeWeekends || anyPerf) null else st.brokerEngineDrawdown
        )
        _uiState.update { it.copy(includedZones = zones, stats = newStats) }
    }

    // --- Pine Script Editor & Strategy Runner ---

    private fun configForTemplate(template: StrategyPresetTemplate): FourZoneConfig = when (template) {
        StrategyPresetTemplate.SELECTED_PARTIAL -> FourZoneConfig(
            name = "Selected Partial",
            bufferPoints = 0.0,
            zones = FourZoneConfig.defaultSelectedZones()
        )
        StrategyPresetTemplate.P05 -> FourZoneConfig(
            name = "P05 Four-Zone",
            bufferPoints = 0.0,
            zones = FourZoneConfig.p05Zones()
        )
        StrategyPresetTemplate.BASELINE -> FourZoneConfig(
            name = "Four-Zone Baseline",
            bufferPoints = 20.0,
            zones = FourZoneConfig.baselineZones()
        )
        StrategyPresetTemplate.ORIGINAL_FIB -> FourZoneConfig(
            name = "Original Fibonacci",
            bufferPoints = 0.0,
            zones = FourZoneConfig.defaultSelectedZones().take(3)
        )
        StrategyPresetTemplate.XAU_1400_FIB -> FourZoneConfig(
            name = "XAUUSD 14:00 IST Fib",
            riskUsdt = 100.0,
            bufferPoints = 0.0,
            zones = emptyList()
        )
        StrategyPresetTemplate.IST_GOLD_FIB_SBM -> FourZoneConfig(
            name = "IST Gold Fib (2 PM & SBM 5/7 PM)",
            riskUsdt = 10.0,
            bufferPoints = 0.0,
            zones = emptyList()
        )
    }

    fun selectPineTemplate(template: StrategyPresetTemplate) {
        viewModelScope.launch {
            val code = loader.loadPineScript(template)
            val cfg = configForTemplate(template)
            val parsed = PineInputParser.parsePineInputs(code)
            _uiState.update {
                it.copy(
                    selectedTemplate = template,
                    activeCustomScriptId = null,
                    isCustomMatrixApplied = false,
                    savedPineCode = code,
                    parsedPineInputs = parsed,
                    pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                    editorConfig = cfg
                )
            }
        }
    }

    fun selectCustomPineScript(script: SavedPineScript) {
        val parsed = PineInputParser.parsePineInputs(script.code)
        _uiState.update {
            it.copy(
                activeCustomScriptId = script.id,
                savedPineCode = script.code,
                parsedPineInputs = parsed,
                pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                snackbarMessage = "Selected '${script.name}'"
            )
        }
        if (NoWickMatrixEngine.parsePresetParamsFromPine(script.code).isNotEmpty()) {
            selectScriptForStatsAndChart("custom:${script.id}")
        }
    }

    fun addCustomPineScript(name: String, kind: String, code: String, subtitle: String = "Custom Pine v6 script") {
        val title = PineInputParser.pineTitle(code).name.ifBlank { name }
        val script = SavedPineScript(
            id = "custom_${System.currentTimeMillis()}",
            name = title,
            kind = kind,
            code = code,
            subtitle = subtitle,
            createdAtMs = System.currentTimeMillis()
        )
        val updated = _uiState.value.customPineScripts + script
        loader.saveCustomPineScripts(updated)
        val parsed = PineInputParser.parsePineInputs(code)
        _uiState.update {
            it.copy(
                customPineScripts = updated,
                activeCustomScriptId = script.id,
                savedPineCode = code,
                parsedPineInputs = parsed,
                pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                snackbarMessage = "Saved '$title' to Pine Editor scripts"
            )
        }
    }

    fun deleteCustomPineScript(id: String) {
        val updated = _uiState.value.customPineScripts.filterNot { it.id == id }
        loader.saveCustomPineScripts(updated)
        _uiState.update { st ->
            st.copy(
                customPineScripts = updated,
                activeCustomScriptId = if (st.activeCustomScriptId == id) null else st.activeCustomScriptId,
                snackbarMessage = "Removed script"
            )
        }
    }

    fun updateSavedPineScript(newCode: String) {
        val st = _uiState.value
        val customId = st.activeCustomScriptId
        val parsed = PineInputParser.parsePineInputs(newCode)
        if (customId != null) {
            val updated = st.customPineScripts.map {
                if (it.id == customId) it.copy(code = newCode, name = PineInputParser.pineTitle(newCode).name) else it
            }
            loader.saveCustomPineScripts(updated)
            _uiState.update {
                it.copy(
                    customPineScripts = updated,
                    savedPineCode = newCode,
                    parsedPineInputs = parsed,
                    pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                    snackbarMessage = "Updated custom script"
                )
            }
        } else {
            val tmpl = st.selectedTemplate
            loader.savePineDraft(tmpl.id, newCode)
            _uiState.update {
                it.copy(
                    savedPineCode = newCode,
                    parsedPineInputs = parsed,
                    pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                    snackbarMessage = "Script updated (${tmpl.title})"
                )
            }
        }
    }

    fun restoreOriginalTemplateScript() {
        viewModelScope.launch {
            val tmpl = _uiState.value.selectedTemplate
            val orig = loader.loadOriginalPineScript(tmpl)
            loader.savePineDraft(tmpl.id, orig)
            val parsed = PineInputParser.parsePineInputs(orig)
            _uiState.update {
                it.copy(
                    savedPineCode = orig,
                    parsedPineInputs = parsed,
                    pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                    snackbarMessage = "Restored original ${tmpl.title}"
                )
            }
        }
    }

    fun updatePineInputValue(variable: String, value: String) {
        _uiState.update { st ->
            st.copy(pineInputValues = st.pineInputValues + (variable to value))
        }
    }

    fun applyDynamicInputsToScript() {
        val st = _uiState.value
        val updated = PineInputParser.applyPineInputs(st.savedPineCode, st.pineInputValues)
        updateSavedPineScript(updated)
    }

    fun togglePineTsVm(enabled: Boolean) {
        _uiState.update { it.copy(usePineTsVm = enabled) }
    }

    fun toggleBarMagnifier(enabled: Boolean) {
        _uiState.update { it.copy(barMagnifierEnabled = enabled) }
    }

    fun setHourBucketSize(size: Int) {
        _uiState.update { it.copy(hourBucketSize = size) }
    }

    fun toggleHourBucketExcluded(startHour: Int, size: Int) {
        val hours = (0 until size).map { (startHour + it) % 24 }.toSet()
        _uiState.update { st ->
            val allInBucketExcluded = hours.all { it in st.excludedHours }
            val next = if (allInBucketExcluded) st.excludedHours - hours else st.excludedHours + hours
            st.copy(excludedHours = next)
        }
    }

    fun resetHourExclusions() {
        _uiState.update { it.copy(excludedHours = emptySet()) }
    }

    fun updateEditorConfig(transform: (FourZoneConfig) -> FourZoneConfig) {
        _uiState.update { it.copy(editorConfig = transform(it.editorConfig)) }
    }

    fun selectPineAsset(asset: PineAssetFile) {
        viewModelScope.launch {
            val content = loader.loadPineAssetContent(asset.assetPath)
            _uiState.update {
                it.copy(
                    selectedPineAsset = asset,
                    selectedPineAssetCode = content
                )
            }
        }
    }

    fun openPineAssetViewer(assetPath: String? = null) {
        val target = assetPath?.let { path ->
            _uiState.value.pineAssets.firstOrNull { it.assetPath == path }
        } ?: _uiState.value.selectedPineAsset ?: _uiState.value.pineAssets.firstOrNull()
        if (target != null && target.assetPath != _uiState.value.selectedPineAsset?.assetPath) {
            selectPineAsset(target)
        }
        _uiState.update { it.copy(destination = WorkspaceDestination.PINE_VIEWER) }
    }

    fun requestExportPineAsset(fileName: String, content: String) {
        _uiState.update {
            it.copy(pendingExport = ExportRequest(fileName, "text/plain", content))
        }
    }

    fun runActiveStrategy() {
        strategyRunJob?.cancel()
        val st = _uiState.value
        val cfg = st.editorConfig
        val tmpl = st.selectedTemplate
        val useVm = st.usePineTsVm
        val useMag = st.barMagnifierEnabled
        if (useMag) {
            _uiState.update { it.copy(snackbarMessage = "FundingPips tick replay is unavailable; turn off Bar Magnifier to use broker M1 candles") }
            return
        }
        val isFullSelectedDefault = !useMag && tmpl == StrategyPresetTemplate.SELECTED_PARTIAL &&
            cfg.startDateIso.contains("2021-11-18") && cfg.endDateIso.contains("2026-11-18") &&
            selectedPayloadCache?.rawLegs?.isNotEmpty() == true && !useVm

        strategyRunJob = viewModelScope.launch {
            val modeTag = if (useVm) "PineTS VM" else "Fast Engine"
            _uiState.update {
                it.copy(
                    isRunningStrategy = true,
                    isCustomMatrixApplied = false,
                    strategyRunProgress = 0.05f,
                    strategyRunMessage = "Starting $modeTag (${cfg.name})..."
                )
            }
            runCatching {
                val activeMatrixCode = PineInputParser.applyPineInputs(st.savedPineCode, st.pineInputValues)
                val activeMatrixParams = if (st.isCustomMatrixApplied || st.activeCustomScriptId != null) {
                    NoWickMatrixEngine.parsePresetParamsFromPine(activeMatrixCode)
                } else emptyList()

                if (st.activeCustomScriptId == null && (tmpl == StrategyPresetTemplate.XAU_1400_FIB || tmpl == StrategyPresetTemplate.IST_GOLD_FIB_SBM)) {
                    val xauArchive = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD)
                        ?: error("FundingPips XAUUSD archive unavailable")
                    if (xauArchive.size == 0) {
                        error("No XAUUSD 1-minute bars returned from Dukascopy")
                    }
                    val effectiveCode = PineInputParser.applyPineInputs(st.savedPineCode, st.pineInputValues)
                    val payload = withContext(Dispatchers.Default) {
                        if (tmpl == StrategyPresetTemplate.IST_GOLD_FIB_SBM) {
                            IstGoldFibSbmEngine.simulate(
                                archive = xauArchive,
                                pineCode = effectiveCode
                            ) { p ->
                                _uiState.update {
                                    it.copy(
                                        strategyRunProgress = 0.6f + p * 0.35f,
                                        strategyRunMessage = "Simulating ${tmpl.title} (${(p * 100).toInt()}%)..."
                                    )
                                }
                            }
                        } else {
                            Xau1400FibEngine.simulate(
                                archive = xauArchive,
                                riskUsdt = cfg.riskUsdt
                            ) { p ->
                                _uiState.update {
                                    it.copy(
                                        strategyRunProgress = 0.6f + p * 0.35f,
                                        strategyRunMessage = "Simulating XAUUSD 14:00 IST Fib (${(p * 100).toInt()}%)..."
                                    )
                                }
                            }
                        }
                    }
                    val (positions, openCnt) = withContext(Dispatchers.Default) {
                        TradeAccounting.groupPositions(payload.rawLegs)
                    }
                    val stats = withContext(Dispatchers.Default) {
                        TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = setOf("A", "B", "C", "D"),
                            openPositions = openCnt,
                            brokerEngineDrawdown = payload.brokerEngineDrawdown,
                            archiveStartMs = xauArchive.firstMs,
                            archiveEndMs = xauArchive.lastMs
                        )
                    }
                    val scriptId = "tpl_${tmpl.id}"
                    val recentXauCandles = withContext(Dispatchers.Default) {
                        val mins = max(1, _uiState.value.activeTimeframe.minutes)
                        val windowBars = when {
                            mins >= 60 -> 120_000
                            mins >= 15 -> 43_200
                            else -> 21_600
                        }
                        val startIdx = max(0, xauArchive.size - windowBars)
                        val m1 = (startIdx until xauArchive.size).map { idx ->
                            Candle(
                                openTimeMs = xauArchive.openMs[idx],
                                open = xauArchive.openCents[idx] / xauArchive.priceScale.toDouble(),
                                high = xauArchive.highCents[idx] / xauArchive.priceScale.toDouble(),
                                low = xauArchive.lowCents[idx] / xauArchive.priceScale.toDouble(),
                                close = xauArchive.closeCents[idx] / xauArchive.priceScale.toDouble(),
                                volume = 0.0,
                                minutesCovered = 1,
                                isPartial = false
                            )
                        }
                        dukascopyM1Cache[MarketSymbol.XAUUSD] = m1
                        if (mins == 1) m1 else loader.aggregateCandles(m1, mins)
                    }
                    _uiState.update { cur ->
                        val att = ChartScriptAttachment(
                            id = scriptId,
                            name = tmpl.title,
                            subtitle = "${xauArchive.size} XAU 1m bars • ${stats.closedPositions} trades",
                            kind = "strategy",
                            pineCode = effectiveCode,
                            visible = true,
                            showStats = true,
                            showBoxes = true,
                            positions = positions,
                            openLegs = payload.rawLegs.filter { !it.isClosed },
                            boxes = payload.boxes,
                            plans = payload.plans,
                            stats = stats,
                            template = tmpl
                        )
                        val updatedList = cur.chartScripts
                            .filterNot { it.id == scriptId }
                            .map { if (it.kind == "strategy") it.copy(visible = false) else it } + att
                        cur.copy(
                            activeSymbol = MarketSymbol.XAUUSD,
                            displayCandles = if (recentXauCandles.isNotEmpty()) recentXauCandles else cur.displayCandles,
                            lastSyncedPrice = recentXauCandles.lastOrNull()?.close ?: cur.lastSyncedPrice,
                            isRunningStrategy = false,
                            strategyRunProgress = 1f,
                            strategyRunMessage = "Completed: ${stats.closedPositions} XAUUSD positions (${xauArchive.size} 1m bars)",
                            activeRunLabel = payload.label,
                            activeScriptSha256 = payload.scriptSha256,
                            includedZones = setOf("A", "B", "C", "D"),
                            boxes = payload.boxes,
                            plans = payload.plans,
                            allPositions = positions,
                            openLegs = att.openLegs,
                            openPositionsCount = att.openLegs.size,
                            brokerEngineDrawdown = payload.brokerEngineDrawdown,
                            pinePlots = emptyList(),
                            stats = stats,
                            chartScripts = updatedList,
                            latestNonce = cur.latestNonce + 1,
                            snackbarMessage = "${tmpl.title}: ${stats.closedPositions} trades (${xauArchive.size} bars)"
                        )
                    }
                } else if (activeMatrixParams.isNotEmpty()) {
                    val risk = NoWickMatrixEngine.parseRiskFromPine(activeMatrixCode, st.noWickSearchConfig.riskUsdt)
                    val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(activeMatrixCode)
                    val evalCfg = st.noWickSearchConfig.copy(riskUsdt = risk)
                    val sym = st.activeSymbol
                    val (barsByStep, minuteArch) = ensureMatrixArchivesFor(activeMatrixParams, sym) { msg ->
                        _uiState.update { it.copy(strategyRunMessage = msg) }
                    }
                    val symHourly = ensureHourlyForSymbol(sym, minuteArch)
                    val (positions, openCnt, rawLegs, stats) = withContext(Dispatchers.Default) {
                        val rl = NoWickMatrixEngine.evaluateCombinedFullLegs(
                            symHourly,
                            activeMatrixParams,
                            evalCfg,
                            barsByStep = barsByStep,
                            singleMode = isSingle,
                            minuteArchive = minuteArch
                        )
                        val (p, oc) = TradeAccounting.groupPositions(rl)
                        val s = TradeAccounting.computeStats(p, includedZones = setOf("A", "B", "C", "D"), openPositions = oc)
                        Quadruple(p, oc, rl, s)
                    }
                    val title = PineInputParser.pineTitle(activeMatrixCode).name.ifBlank {
                        activeMatrixParams.firstOrNull()?.id ?: cfg.name
                    }
                    val modeTag = if (isSingle) "single" else "independent"
                    val subtitle = if (activeMatrixParams.size == 1) {
                        activeMatrixParams.first().label
                    } else {
                        "${activeMatrixParams.size} sleeves • $modeTag • risk $${risk.toInt()}"
                    }
                    val scriptId = st.activeCustomScriptId?.let { "custom_$it" } ?: "matrix_${activeMatrixParams.first().id}"
                    _uiState.update { cur ->
                        val att = ChartScriptAttachment(
                            id = scriptId,
                            name = title,
                            subtitle = subtitle,
                            kind = "strategy",
                            pineCode = activeMatrixCode,
                            visible = true,
                            showStats = true,
                            showBoxes = false,
                            positions = positions,
                            openLegs = rawLegs.filter { !it.isClosed },
                            stats = stats,
                            customScriptId = st.activeCustomScriptId,
                            isMatrixPreset = true,
                            matrixParams = activeMatrixParams
                        )
                        val updatedList = cur.chartScripts
                            .filterNot { it.id == scriptId || (st.activeCustomScriptId != null && it.customScriptId == st.activeCustomScriptId) }
                            .map { if (it.kind == "strategy") it.copy(visible = false) else it } + att
                        loader.saveChartScriptsState(updatedList)
                        val visStrat = updatedList.filter { it.kind == "strategy" && it.visible }
                        val combinedPos = visStrat.flatMap { it.positions }.sortedBy { it.exitMs }
                        val combinedOpen = visStrat.flatMap { it.openLegs }
                        val combinedStats = TradeAccounting.computeStats(
                            allPositions = combinedPos,
                            includedZones = cur.includedZones,
                            openPositions = combinedOpen.size
                        )
                        cur.copy(
                            isRunningStrategy = false,
                            isCustomMatrixApplied = true,
                            strategyRunProgress = 1f,
                            strategyRunMessage = "Completed: ${stats.closedPositions} positions ($subtitle)",
                            activeRunLabel = if (visStrat.size > 1) "${visStrat.size} Active Scripts ($title)" else title,
                            savedPineCode = activeMatrixCode,
                            boxes = emptyList(),
                            plans = emptyList(),
                            allPositions = combinedPos,
                            openLegs = combinedOpen,
                            openPositionsCount = combinedOpen.size,
                            brokerEngineDrawdown = null,
                            pinePlots = emptyList(),
                            stats = combinedStats,
                            chartScripts = updatedList,
                            snackbarMessage = "Strategy run complete: ${stats.closedPositions} positions ($subtitle)"
                        )
                    }
                } else if (useVm) {
                    val scriptCode = activeMatrixCode
                    val stepMin = activeMatrixParams.firstOrNull()?.step?.coerceAtLeast(1)
                        ?: st.activeTimeframe.minutes.coerceAtLeast(1)
                    val candles = if (activeMatrixParams.size == 1 && stepMin != st.activeTimeframe.minutes && stepMin < 60) {
                        val (barsByStep, minuteArch) = ensureMatrixArchivesFor(activeMatrixParams)
                        if (minuteArch != null && stepMin == 1) {
                            (maxOf(0, minuteArch.size - 10_000) until minuteArch.size).map { idx ->
                                Candle(
                                    openTimeMs = minuteArch.openMs[idx],
                                    open = minuteArch.openCents[idx] / minuteArch.priceScale.toDouble(),
                                    high = minuteArch.highCents[idx] / minuteArch.priceScale.toDouble(),
                                    low = minuteArch.lowCents[idx] / minuteArch.priceScale.toDouble(),
                                    close = minuteArch.closeCents[idx] / minuteArch.priceScale.toDouble(),
                                    volume = 0.0,
                                    minutesCovered = 1,
                                    isPartial = false
                                )
                            }
                        } else {
                            barsByStep[stepMin]?.takeLast(10_000) ?: st.displayCandles.ifEmpty { st.hourlyCandles }
                        }
                    } else {
                        st.displayCandles.ifEmpty { st.hourlyCandles }
                    }
                    var real10s: IntArray? = null
                    var realStart = 0L
                    if (useMag && candles.isNotEmpty() && stepMin == 1) {
                        _uiState.update { cur -> cur.copy(strategyRunMessage = "Fetching real Binance 1s intrabars for Bar Magnifier…") }
                        val endMs = candles.last().openTimeMs + 60_000L
                        val startMs = maxOf(candles.first().openTimeMs, endMs - 6 * 3_600_000L)
                        val fetched10s = loader.fetchBinance1sAs10s(startMs, endMs)
                        if (fetched10s.isNotEmpty() && fetched10s.any { it != 0 }) {
                            real10s = fetched10s
                            realStart = startMs
                        }
                    }
                    val vmResult = pineTsEngine.runScript(
                        code = scriptCode,
                        candles = candles,
                        stepMinutes = stepMin,
                        marketSymbol = st.activeSymbol.symbol,
                        useMagnifier = useMag,
                        realIntrabar10s = real10s,
                        realIntrabarStartMs = realStart
                    ) { p, msg ->
                        _uiState.update { cur -> cur.copy(strategyRunProgress = p, strategyRunMessage = msg) }
                    }
                    val (positions, openCnt) = withContext(Dispatchers.Default) {
                        TradeAccounting.groupPositions(vmResult.rawLegs)
                    }
                    val stats = withContext(Dispatchers.Default) {
                        TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = _uiState.value.includedZones,
                            openPositions = openCnt,
                            brokerEngineDrawdown = vmResult.maxDrawdown
                        )
                    }
                    val (liveBoxes, livePlans, liveLegs) = withContext(Dispatchers.Default) {
                        StrategySimulator.buildLiveSessionOverlays(
                            hourlyCandles = st.hourlyCandles,
                            existingBoxes = st.boxes,
                            existingPlans = st.plans,
                            existingLegs = vmResult.rawLegs,
                            config = cfg
                        )
                    }
                    val title = PineInputParser.pineTitle(scriptCode).name
                    val magLabel = if (vmResult.magnified) " + 10s Magnifier" else ""
                    val scriptId = st.activeCustomScriptId?.let { "custom_$it" } ?: "tpl_${tmpl.id}"
                    _uiState.update { cur ->
                        val att = ChartScriptAttachment(
                            id = scriptId,
                            name = title.ifBlank { tmpl.title },
                            subtitle = "PineTS VM$magLabel",
                            kind = "strategy",
                            pineCode = scriptCode,
                            visible = true,
                            showStats = true,
                            showBoxes = true,
                            positions = positions,
                            openLegs = liveLegs.filter { leg -> !leg.isClosed },
                            boxes = liveBoxes,
                            plans = livePlans,
                            stats = stats,
                            template = if (st.activeCustomScriptId == null) tmpl else null,
                            customScriptId = st.activeCustomScriptId
                        )
                        val updatedList = cur.chartScripts
                            .filterNot { it.id == scriptId } + att
                        val visStrat = updatedList.filter { it.kind == "strategy" && it.visible }
                        val combinedPos = visStrat.flatMap { it.positions }.sortedBy { it.exitMs }
                        val combinedOpen = visStrat.flatMap { it.openLegs }
                        val combinedStats = TradeAccounting.computeStats(
                            allPositions = combinedPos,
                            includedZones = cur.includedZones,
                            openPositions = combinedOpen.size,
                            brokerEngineDrawdown = if (visStrat.size == 1) vmResult.maxDrawdown else null
                        )
                        cur.copy(
                            isRunningStrategy = false,
                            strategyRunProgress = 1f,
                            strategyRunMessage = "PineTS VM ($title$magLabel): ${stats.closedPositions} trades in ${vmResult.elapsedMs}ms",
                            activeRunLabel = if (visStrat.size > 1) "${visStrat.size} Active Scripts ($title)" else "PineTS VM • $title$magLabel",
                            boxes = liveBoxes,
                            plans = livePlans,
                            allPositions = combinedPos,
                            openLegs = combinedOpen,
                            openPositionsCount = combinedOpen.size,
                            brokerEngineDrawdown = if (visStrat.size == 1) vmResult.maxDrawdown else null,
                            pinePlots = vmResult.plots,
                            stats = combinedStats,
                            chartScripts = updatedList,
                            snackbarMessage = "PineTS VM complete: ${stats.closedPositions} positions (${vmResult.elapsedMs}ms)"
                        )
                    }
                } else {
                    val payload = if (isFullSelectedDefault) {
                        selectedPayloadCache!!
                    } else {
                        withContext(Dispatchers.Default) {
                            StrategySimulator.runFourZone(_uiState.value.hourlyCandles, cfg) { p ->
                                _uiState.update { it.copy(strategyRunProgress = p) }
                            }
                        }
                    }
                    val (positions, openCnt) = withContext(Dispatchers.Default) {
                        TradeAccounting.groupPositions(payload.rawLegs)
                    }
                    val stats = withContext(Dispatchers.Default) {
                        TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = _uiState.value.includedZones,
                            openPositions = openCnt,
                            brokerEngineDrawdown = payload.brokerEngineDrawdown
                        )
                    }
                    val (liveBoxes, livePlans, liveLegs) = withContext(Dispatchers.Default) {
                        StrategySimulator.buildLiveSessionOverlays(
                            hourlyCandles = _uiState.value.hourlyCandles,
                            existingBoxes = payload.boxes,
                            existingPlans = payload.plans,
                            existingLegs = payload.rawLegs,
                            config = cfg
                        )
                    }
                    val scriptId = "tpl_${tmpl.id}"
                    _uiState.update { cur ->
                        val att = ChartScriptAttachment(
                            id = scriptId,
                            name = tmpl.title,
                            subtitle = payload.label,
                            kind = "strategy",
                            pineCode = st.savedPineCode,
                            visible = true,
                            showStats = true,
                            showBoxes = true,
                            positions = positions,
                            openLegs = liveLegs.filter { leg -> !leg.isClosed },
                            boxes = liveBoxes,
                            plans = livePlans,
                            stats = stats,
                            template = tmpl
                        )
                        val updatedList = cur.chartScripts
                            .filterNot { it.id == scriptId } + att
                        val visStrat = updatedList.filter { it.kind == "strategy" && it.visible }
                        val combinedPos = visStrat.flatMap { it.positions }.sortedBy { it.exitMs }
                        val combinedOpen = visStrat.flatMap { it.openLegs }
                        val combinedStats = TradeAccounting.computeStats(
                            allPositions = combinedPos,
                            includedZones = cur.includedZones,
                            openPositions = combinedOpen.size,
                            brokerEngineDrawdown = if (visStrat.size == 1) payload.brokerEngineDrawdown else null
                        )
                        cur.copy(
                            isRunningStrategy = false,
                            strategyRunProgress = 1f,
                            strategyRunMessage = "Completed: ${stats.closedPositions} positions (${payload.label})",
                            activeRunLabel = if (visStrat.size > 1) "${visStrat.size} Active Scripts (${tmpl.title})" else payload.label,
                            activeScriptSha256 = payload.scriptSha256,
                            boxes = liveBoxes,
                            plans = livePlans,
                            allPositions = combinedPos,
                            openLegs = combinedOpen,
                            openPositionsCount = combinedOpen.size,
                            brokerEngineDrawdown = if (visStrat.size == 1) payload.brokerEngineDrawdown else null,
                            pinePlots = emptyList(),
                            stats = combinedStats,
                            chartScripts = updatedList,
                            snackbarMessage = "Strategy run complete: ${stats.closedPositions} positions"
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunMessage = "Cancelled or error: ${err.message}"
                    )
                }
            }
        }
    }

    fun cancelStrategyRun() {
        pineTsEngine.cancel()
        strategyRunJob?.cancel()
        _uiState.update { it.copy(isRunningStrategy = false, strategyRunMessage = "Run cancelled") }
    }

    fun applyPresetAsActive(template: StrategyPresetTemplate) {
        selectScriptForStatsAndChart("tpl:${template.id}")
    }

    fun runMultipleStrategies(templates: List<StrategyPresetTemplate>) {
        if (templates.isEmpty()) {
            showSnackbar("Please select at least one script to run")
            return
        }
        if (templates.size == 1) {
            val single = templates.first()
            if (single != _uiState.value.selectedTemplate) {
                selectPineTemplate(single)
            }
            runActiveStrategy()
            return
        }

        strategyRunJob?.cancel()
        strategyRunJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunningStrategy = true,
                    strategyRunProgress = 0.05f,
                    strategyRunMessage = "Starting Matrix Sweep across ${templates.size} presets..."
                )
            }
            runCatching {
                val hourly = _uiState.value.hourlyCandles
                val results = mutableListOf<PresetComparisonResult>()
                val total = templates.size
                templates.forEachIndexed { idx, tmpl ->
                    val cfg = when (tmpl) {
                        StrategyPresetTemplate.SELECTED_PARTIAL -> FourZoneConfig(
                            name = "Selected Partial",
                            bufferPoints = 0.0,
                            zones = FourZoneConfig.defaultSelectedZones()
                        )
                        StrategyPresetTemplate.P05 -> FourZoneConfig(
                            name = "P05 Four-Zone",
                            bufferPoints = 0.0,
                            zones = FourZoneConfig.p05Zones()
                        )
                        StrategyPresetTemplate.BASELINE -> FourZoneConfig(
                            name = "Four-Zone Baseline",
                            bufferPoints = 20.0,
                            zones = FourZoneConfig.baselineZones()
                        )
                        StrategyPresetTemplate.ORIGINAL_FIB -> FourZoneConfig(
                            name = "Original Fibonacci",
                            bufferPoints = 0.0,
                            zones = FourZoneConfig.defaultSelectedZones().take(3)
                        )
                        StrategyPresetTemplate.XAU_1400_FIB -> configForTemplate(StrategyPresetTemplate.XAU_1400_FIB)
                        StrategyPresetTemplate.IST_GOLD_FIB_SBM -> configForTemplate(StrategyPresetTemplate.IST_GOLD_FIB_SBM)
                    }
                    _uiState.update {
                        it.copy(
                            strategyRunProgress = (idx.toFloat() + 0.1f) / total.toFloat(),
                            strategyRunMessage = "Simulating ${tmpl.title} (${idx + 1}/$total)..."
                        )
                    }
                    val isFullSelectedDefault = tmpl == StrategyPresetTemplate.SELECTED_PARTIAL &&
                        selectedPayloadCache?.rawLegs?.isNotEmpty() == true
                    val payload = when {
                        isFullSelectedDefault -> selectedPayloadCache!!
                        tmpl == StrategyPresetTemplate.XAU_1400_FIB -> {
                            val xau = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD) ?: error("FundingPips XAUUSD archive unavailable")
                            withContext(Dispatchers.Default) { Xau1400FibEngine.simulate(xau, riskUsdt = cfg.riskUsdt) }
                        }
                        tmpl == StrategyPresetTemplate.IST_GOLD_FIB_SBM -> {
                            val xau = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD) ?: error("FundingPips XAUUSD archive unavailable")
                            val scriptSrc = loader.loadPineScript(tmpl)
                            withContext(Dispatchers.Default) { IstGoldFibSbmEngine.simulate(xau, pineCode = scriptSrc) }
                        }
                        else -> withContext(Dispatchers.Default) {
                            StrategySimulator.runFourZone(hourly, cfg)
                        }
                    }
                    val (positions, openCnt) = withContext(Dispatchers.Default) {
                        TradeAccounting.groupPositions(payload.rawLegs)
                    }
                    val stats = withContext(Dispatchers.Default) {
                        TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = setOf("A", "B", "C", "D"),
                            openPositions = openCnt,
                            brokerEngineDrawdown = payload.brokerEngineDrawdown
                        )
                    }
                    results.add(
                        PresetComparisonResult(
                            template = tmpl,
                            name = tmpl.title,
                            netPnl = stats.reportedNet,
                            winRatePct = stats.winRate,
                            profitFactor = stats.profitFactor,
                            maxDrawdown = stats.closedDrawdown,
                            closedPositions = stats.closedPositions
                        )
                    )
                }

                // Sort results by net P&L descending (best performing preset #1)
                val sorted = results.sortedByDescending { it.netPnl }
                val best = sorted.first()

                val bestCfg = when (best.template) {
                    StrategyPresetTemplate.SELECTED_PARTIAL -> FourZoneConfig(name = "Selected Partial", bufferPoints = 0.0, zones = FourZoneConfig.defaultSelectedZones())
                    StrategyPresetTemplate.P05 -> FourZoneConfig(name = "P05 Four-Zone", bufferPoints = 0.0, zones = FourZoneConfig.p05Zones())
                    StrategyPresetTemplate.BASELINE -> FourZoneConfig(name = "Four-Zone Baseline", bufferPoints = 20.0, zones = FourZoneConfig.baselineZones())
                    StrategyPresetTemplate.ORIGINAL_FIB -> FourZoneConfig(name = "Original Fibonacci", bufferPoints = 0.0, zones = FourZoneConfig.defaultSelectedZones().take(3))
                    StrategyPresetTemplate.XAU_1400_FIB -> configForTemplate(StrategyPresetTemplate.XAU_1400_FIB)
                    StrategyPresetTemplate.IST_GOLD_FIB_SBM -> configForTemplate(StrategyPresetTemplate.IST_GOLD_FIB_SBM)
                }
                val bestPayload = if (best.template == StrategyPresetTemplate.SELECTED_PARTIAL && selectedPayloadCache != null) {
                    selectedPayloadCache!!
                } else {
                    withContext(Dispatchers.Default) { StrategySimulator.runFourZone(hourly, bestCfg) }
                }
                val (bestPositions, bestOpenCnt) = withContext(Dispatchers.Default) {
                    TradeAccounting.groupPositions(bestPayload.rawLegs)
                }
                val bestStats = withContext(Dispatchers.Default) {
                    TradeAccounting.computeStats(
                        allPositions = bestPositions,
                        includedZones = _uiState.value.includedZones,
                        openPositions = bestOpenCnt,
                        brokerEngineDrawdown = bestPayload.brokerEngineDrawdown
                    )
                }
                val (liveBoxes, livePlans, liveLegs) = withContext(Dispatchers.Default) {
                    StrategySimulator.buildLiveSessionOverlays(
                        hourlyCandles = hourly,
                        existingBoxes = bestPayload.boxes,
                        existingPlans = bestPayload.plans,
                        existingLegs = bestPayload.rawLegs,
                        config = bestCfg
                    )
                }

                val pineCode = loader.loadPineScript(best.template)

                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        strategyRunMessage = "Matrix complete: ${best.name} ranked #1 (+${"%.2f".format(best.netPnl)} USDT)",
                        matrixComparisonResults = sorted,
                        selectedTemplate = best.template,
                        editorConfig = bestCfg,
                        savedPineCode = pineCode,
                        activeRunLabel = bestPayload.label,
                        activeScriptSha256 = bestPayload.scriptSha256,
                        boxes = liveBoxes,
                        plans = livePlans,
                        allPositions = bestPositions,
                        openLegs = liveLegs.filter { leg -> !leg.isClosed },
                        openPositionsCount = bestOpenCnt,
                        brokerEngineDrawdown = bestPayload.brokerEngineDrawdown,
                        stats = bestStats,
                        snackbarMessage = "Matrix finished! Best: ${best.name} (${"%.1f".format(best.winRatePct)}% WR, PF ${"%.2f".format(best.profitFactor)})"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunMessage = "Matrix error: ${err.message}"
                    )
                }
            }
        }
    }

    // --- Optimizer Actions ---

    private var fourZoneMatrixJob: Job? = null

    fun selectOptimizerCandidate(index: Int) {
        _uiState.update { it.copy(selectedOptimizerIndex = index) }
    }

    fun updateFourZoneMatrixConfig(transform: (com.btcusdt.lab.model.FourZoneMatrixConfig) -> com.btcusdt.lab.model.FourZoneMatrixConfig) {
        _uiState.update { it.copy(fourZoneMatrixConfig = transform(it.fourZoneMatrixConfig)) }
    }

    fun resetFourZoneMatrixConfig() {
        _uiState.update { it.copy(fourZoneMatrixConfig = com.btcusdt.lab.model.FourZoneMatrixConfig()) }
    }

    fun runFourZoneMatrix(forceRerun: Boolean = false) {
        val stateSnap = _uiState.value
        val candles = stateSnap.hourlyCandles
        if (candles.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Load candle archive first before running Fib Matrix") }
            return
        }
        fourZoneMatrixJob?.cancel()
        val cfg = stateSnap.fourZoneMatrixConfig
        val sym = stateSnap.activeSymbol.symbol
        val archiveEndMs = candles.lastOrNull()?.openTimeMs ?: 0L
        val sig = com.btcusdt.lab.data.MatrixRunCache.signatureFib(sym, archiveEndMs, cfg)
        _uiState.update {
            it.copy(
                isRunningFourZoneMatrix = true,
                fourZoneMatrixProgress = 0f,
                fourZoneMatrixStatus = "Checking cache / starting Fib ABCD sweep..."
            )
        }
        fourZoneMatrixJob = viewModelScope.launch {
            try {
                if (!forceRerun) {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadFibRun(sig) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                fourZoneLiveCandidates = cached,
                                selectedOptimizerIndex = 0,
                                isRunningFourZoneMatrix = false,
                                fourZoneMatrixProgress = 1f,
                                lastMatrixCacheHit = true,
                                fourZoneMatrixStatus = "Cache hit: loaded ${cached.size} Fib presets immediately",
                                snackbarMessage = "Cache hit! Loaded ${cached.size} Fib presets"
                            )
                        }
                        return@launch
                    }
                }
                val t0 = System.currentTimeMillis()
                val results = withContext(Dispatchers.Default) {
                    StrategySimulator.runFourZoneMatrixSweep(candles, cfg) { prog, msg ->
                        _uiState.update { it.copy(fourZoneMatrixProgress = prog, fourZoneMatrixStatus = msg) }
                    }
                }
                val logs = withContext(Dispatchers.IO) {
                    matrixRunCache.saveFibRun(sig, sym, results.size, System.currentTimeMillis() - t0, results)
                }
                _uiState.update {
                    it.copy(
                        fourZoneLiveCandidates = results,
                        selectedOptimizerIndex = 0,
                        isRunningFourZoneMatrix = false,
                        fourZoneMatrixProgress = 1f,
                        lastMatrixCacheHit = false,
                        matrixRunLogs = logs,
                        fourZoneMatrixStatus = "Completed ${results.size} Fib presets",
                        snackbarMessage = "Fib ABCD Matrix complete (${results.size} presets)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update {
                    it.copy(isRunningFourZoneMatrix = false, fourZoneMatrixStatus = "Sweep cancelled")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRunningFourZoneMatrix = false, fourZoneMatrixStatus = "Error: ${e.message}")
                }
            }
        }
    }

    fun cancelFourZoneMatrix() {
        fourZoneMatrixJob?.cancel()
        _uiState.update { it.copy(isRunningFourZoneMatrix = false, fourZoneMatrixStatus = "Sweep cancelled") }
    }

    // --- EMA Sweep Trail Matrix Actions ---

    private var sweepMatrixJob: Job? = null

    fun updateSweepMatrixConfig(transform: (com.btcusdt.lab.model.SweepMatrixConfig) -> com.btcusdt.lab.model.SweepMatrixConfig) {
        _uiState.update { it.copy(sweepMatrixConfig = transform(it.sweepMatrixConfig)) }
    }

    fun resetSweepMatrixConfig() {
        _uiState.update { it.copy(sweepMatrixConfig = com.btcusdt.lab.model.SweepMatrixConfig()) }
    }

    fun runSweepMatrix(forceRerun: Boolean = false) {
        val stateSnap = _uiState.value
        val hourly = stateSnap.hourlyCandles
        if (hourly.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Load candle archive first") }
            return
        }
        sweepMatrixJob?.cancel()
        val cfg = stateSnap.sweepMatrixConfig
        val sym = stateSnap.activeSymbol.symbol
        val archiveEndMs = hourly.lastOrNull()?.openTimeMs ?: 0L
        val sig = com.btcusdt.lab.data.MatrixRunCache.signatureSweep(sym, archiveEndMs, cfg)
        _uiState.update {
            it.copy(isRunningSweepMatrix = true, sweepMatrixProgress = 0f, sweepMatrixStatus = "Checking cache / starting EMA Sweep...")
        }
        sweepMatrixJob = viewModelScope.launch {
            try {
                if (!forceRerun) {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadSweepRun(sig) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                sweepMatrixResults = cached,
                                isRunningSweepMatrix = false,
                                sweepMatrixProgress = 1f,
                                lastMatrixCacheHit = true,
                                sweepMatrixStatus = "Cache hit: loaded ${cached.size} EMA Sweep presets immediately",
                                snackbarMessage = "Cache hit! Loaded ${cached.size} EMA Sweep presets"
                            )
                        }
                        return@launch
                    }
                }
                val t0 = System.currentTimeMillis()
                val results = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.SweepMatrixEngine.runSweepMatrix(hourly, packedMinuteCache, cfg) { prog, msg ->
                        _uiState.update { it.copy(sweepMatrixProgress = prog, sweepMatrixStatus = msg) }
                    }
                }
                val logs = withContext(Dispatchers.IO) {
                    matrixRunCache.saveSweepRun(sig, sym, results.size, System.currentTimeMillis() - t0, results)
                }
                _uiState.update {
                    it.copy(
                        sweepMatrixResults = results,
                        isRunningSweepMatrix = false,
                        sweepMatrixProgress = 1f,
                        lastMatrixCacheHit = false,
                        matrixRunLogs = logs,
                        sweepMatrixStatus = "Completed ${results.size} EMA Sweep presets",
                        snackbarMessage = "EMA Sweep Matrix complete (${results.size} presets)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isRunningSweepMatrix = false, sweepMatrixStatus = "Sweep cancelled") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningSweepMatrix = false, sweepMatrixStatus = "Error: ${e.message}") }
            }
        }
    }

    fun cancelSweepMatrix() {
        sweepMatrixJob?.cancel()
        _uiState.update { it.copy(isRunningSweepMatrix = false, sweepMatrixStatus = "Sweep cancelled") }
    }

    fun dismissAiDialog() {
        _uiState.update { it.copy(showAiDialog = false) }
    }

    fun saveAiGeminiKey(key: String) {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            val res = metaApiClient.saveGeminiKey(cfg, key)
            _uiState.update {
                it.copy(
                    snackbarMessage = if (res.isSuccess) "Gemini API key saved on Mac bridge" else "Failed saving key: ${res.exceptionOrNull()?.message}"
                )
            }
        }
    }

    fun auditCandidatesWithAi(source: String, candidates: org.json.JSONArray) {
        val cfg = _uiState.value.mt5Config
        _uiState.update { it.copy(aiBusy = true, showAiDialog = true, aiReportTitle = "AI $source Audit", aiReportText = "Analyzing walk-forward candidates...") }
        viewModelScope.launch {
            val payload = org.json.JSONObject().put("source", source).put("candidates", candidates)
            val res = metaApiClient.analyzeWithAi(cfg, "audit_matrix", payload)
            _uiState.update {
                if (res.isSuccess) {
                    val r = res.getOrThrow()
                    it.copy(aiBusy = false, aiReportProvider = r.provider, aiReportText = r.text)
                } else {
                    it.copy(aiBusy = false, aiReportText = "Error: ${res.exceptionOrNull()?.message}")
                }
            }
        }
    }

    fun generatePineWithAi(prompt: String) {
        if (prompt.isBlank()) return
        val cfg = _uiState.value.mt5Config
        _uiState.update { it.copy(aiBusy = true, snackbarMessage = "Generating Pine v6...") }
        viewModelScope.launch {
            val payload = org.json.JSONObject().put("prompt", prompt.trim())
            val res = metaApiClient.analyzeWithAi(cfg, "generate_pine", payload)
            if (res.isSuccess) {
                val r = res.getOrThrow()
                if (r.pineCode.isNotBlank()) {
                    val parsed = PineInputParser.parsePineInputs(r.pineCode)
                    _uiState.update {
                        it.copy(
                            aiBusy = false,
                            savedPineCode = r.pineCode,
                            parsedPineInputs = parsed,
                            pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                            snackbarMessage = "${r.text} (${r.provider})"
                        )
                    }
                } else {
                    _uiState.update { it.copy(aiBusy = false, snackbarMessage = "AI returned empty code") }
                }
            } else {
                _uiState.update { it.copy(aiBusy = false, snackbarMessage = "AI Pine error: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun applySweepCandidate(
        candidate: com.btcusdt.lab.model.SweepCandidateResult,
        destination: WorkspaceDestination = WorkspaceDestination.MARKET
    ) {
        val hourly = _uiState.value.hourlyCandles
        if (hourly.isEmpty()) return
        val cfg = _uiState.value.sweepMatrixConfig
        viewModelScope.launch {
            val legs = withContext(Dispatchers.Default) {
                com.btcusdt.lab.engine.SweepMatrixEngine.simulateLegs(
                    hourly = hourly,
                    minuteArchive = packedMinuteCache,
                    stepMinutes = candidate.timeframeMinutes,
                    emaLen = candidate.emaLen,
                    rr = candidate.rr,
                    bufferPts = candidate.bufferPts,
                    directionMode = candidate.directionMode,
                    trailMode = candidate.trailMode,
                    beR = candidate.beR,
                    sessionWindow = candidate.sessionWindow,
                    weekdaysOnly = candidate.weekdaysOnly,
                    dailyCap = candidate.dailyCap,
                    pendExpiryBars = candidate.pendExpiryBars,
                    minRiskAtr = candidate.minRiskAtr,
                    maxRiskAtr = candidate.maxRiskAtr,
                    riskUsdt = cfg.riskUsdt,
                    commissionPercent = cfg.commissionPercent,
                    spreadPoints = cfg.spreadPoints
                )
            }
            val (positions, openCnt) = TradeAccounting.groupPositions(legs)
            val stats = TradeAccounting.computeStats(positions, openPositions = openCnt)
            val pine = runCatching { loader.loadPineAssetContent("strategies/EMA-Sweep-Trail.pine") }.getOrDefault("")
            val overlay = ChartScriptAttachment(
                id = "sweep_${candidate.rank}_${candidate.name.hashCode()}",
                name = "EMA Sweep: ${candidate.name}",
                subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                kind = "strategy",
                pineCode = pine,
                visible = true,
                showStats = true,
                showBoxes = false,
                positions = positions,
                openLegs = legs.filter { !it.isClosed },
                stats = stats
            )
            _uiState.update {
                val keptIndicators = it.chartScripts.filter { s -> s.kind == "indicator" }
                it.copy(
                    activeRunLabel = "EMA Sweep: ${candidate.name}",
                    allPositions = positions,
                    openLegs = legs.filter { leg -> !leg.isClosed },
                    openPositionsCount = openCnt,
                    brokerEngineDrawdown = null,
                    stats = stats,
                    savedPineCode = pine.ifBlank { it.savedPineCode },
                    chartScripts = listOf(overlay) + keptIndicators,
                    destination = destination,
                    snackbarMessage = "Applied '${candidate.name}' (${stats.closedPositions} trades)"
                )
            }
        }
    }

    // --- Liquidity Sweep Breakout Strategy Actions ---

    private var liquiditySweepJob: Job? = null

    fun selectLiquiditySweepSymbol(sym: MarketSymbol) {
        val cachedRun = matrixRunCache.loadLatestLiquiditySweepRun(sym.symbol)
        val snapNow = _uiState.value.mt5Snapshot
        val defSpread = snapNow.liveSpreads[sym.symbol] ?: com.btcusdt.lab.engine.LiquiditySweepEngine.defaultSpreadFor(sym)
        _uiState.update {
            it.copy(
                liquiditySweepSymbol = sym,
                liquiditySweepConfig = it.liquiditySweepConfig.copy(spreadPoints = defSpread),
                liquiditySweepMatrixConfig = it.liquiditySweepMatrixConfig.copy(spreadPoints = defSpread),
                liquiditySweepResults = cachedRun?.second ?: it.liquiditySweepResults,
                liquiditySweepStatus = cachedRun?.let { (entry, list) ->
                    "Restored ${list.size} ${sym.symbol} presets (${entry.timestampIst})"
                } ?: "Loading ${sym.symbol} 1M archive..."
            )
        }
        viewModelScope.launch {
            val mt5Cfg = _uiState.value.mt5Config
            if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
                val freshSnap = runCatching { metaApiClient.fetchSnapshot(mt5Cfg, 1) }.getOrNull()
                if (freshSnap != null && freshSnap.error == null) {
                    val liveSp = freshSnap.liveSpreads[sym.symbol]
                    _uiState.update { cur ->
                        val nextCfg = if (liveSp != null && cur.liquiditySweepSymbol == sym) cur.liquiditySweepConfig.copy(spreadPoints = liveSp) else cur.liquiditySweepConfig
                        val nextMCfg = if (liveSp != null && cur.liquiditySweepSymbol == sym) cur.liquiditySweepMatrixConfig.copy(spreadPoints = liveSp) else cur.liquiditySweepMatrixConfig
                        cur.copy(mt5Snapshot = freshSnap, liquiditySweepConfig = nextCfg, liquiditySweepMatrixConfig = nextMCfg)
                    }
                }
            }
            var arch = ensurePackedMinuteForSymbol(sym)
            val count = arch?.size ?: 0
            val span = if (arch != null && arch.size > 0) {
                val s = java.time.Instant.ofEpochMilli(arch.firstMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                val e = java.time.Instant.ofEpochMilli(arch.lastMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                "$s → $e"
            } else ""
            _uiState.update {
                it.copy(
                    liquiditySweepArchiveInfo = if (count > 0) "${sym.symbol}: %,d 1M bars ($span)".format(count) else "${sym.symbol}: 1M archive unavailable",
                    liquiditySweepStatus = if (count > 0) "Ready (${sym.symbol} • %,d 1M bars • $span)".format(count) else "Tap Sync 1M to download ${sym.symbol} data"
                )
            }
        }
    }

    fun syncLiquiditySweepArchive() {
        val sym = _uiState.value.liquiditySweepSymbol
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningLiquiditySweep = true, liquiditySweepProgress = 0.05f, liquiditySweepStatus = "Syncing ${sym.symbol} 1M + latest candles...") }
            val arch = ensurePackedMinuteForSymbol(sym) { msg ->
                _uiState.update { it.copy(liquiditySweepStatus = msg) }
            }
            val count = arch?.size ?: 0
            val span = if (arch != null && arch.size > 0) {
                val s = java.time.Instant.ofEpochMilli(arch.firstMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                val e = java.time.Instant.ofEpochMilli(arch.lastMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                "$s → $e"
            } else ""
            _uiState.update {
                it.copy(
                    isRunningLiquiditySweep = false,
                    liquiditySweepProgress = 1f,
                    liquiditySweepArchiveInfo = if (count > 0) "${sym.symbol}: %,d 1M bars ($span)".format(count) else "No 1M bars",
                    liquiditySweepStatus = if (count > 0) "Synced ${sym.symbol} (%,d 1M bars • $span)".format(count) else "Sync failed for ${sym.symbol}",
                    snackbarMessage = if (count > 0) "${sym.symbol}: %,d 1M bars ($span)".format(count) else "Sync failed"
                )
            }
        }
    }

    fun updateLiquiditySweepConfig(transform: (com.btcusdt.lab.model.LiquiditySweepConfig) -> com.btcusdt.lab.model.LiquiditySweepConfig) {
        _uiState.update { it.copy(liquiditySweepConfig = transform(it.liquiditySweepConfig)) }
    }

    fun resetLiquiditySweepConfigToPineDefaults() {
        _uiState.update {
            it.copy(
                liquiditySweepConfig = com.btcusdt.lab.model.LiquiditySweepConfig(
                    timeframeMinutes = 15,
                    strictInside = false,
                    longsEnabled = true,
                    shortsEnabled = true,
                    minSweepTicks = 0,
                    entryMode = "Stop order on wick break",
                    rewardRisk = 1.5,
                    pendingExpiry = 0,
                    orderQuantity = 0.01, // 0.01 MT5 lots = 1 Pine unit
                    moveStopToBreakEven = false,
                    breakEvenTriggerR = 1.0,
                    enableTrailingStop = false,
                    trailStartR = 1.0,
                    trailingDistance = 1.0,
                    useTrendFilter = false,
                    trendTimeframeMinutes = 60,
                    trendEmaLength = 50
                ),
                snackbarMessage = "Reset to PineScript 1.5R defaults (0.01 lots)"
            )
        }
    }

    fun updateLiquiditySweepMatrixConfig(transform: (com.btcusdt.lab.model.LiquiditySweepMatrixConfig) -> com.btcusdt.lab.model.LiquiditySweepMatrixConfig) {
        _uiState.update { it.copy(liquiditySweepMatrixConfig = transform(it.liquiditySweepMatrixConfig)) }
    }

    fun resetLiquiditySweepMatrixConfig() {
        _uiState.update { it.copy(liquiditySweepMatrixConfig = com.btcusdt.lab.model.LiquiditySweepMatrixConfig()) }
    }

    fun runLiquiditySweepSingle(destination: WorkspaceDestination? = null, restoreActiveStats: Boolean = false) {
        val sym = _uiState.value.liquiditySweepSymbol
        val cfg = _uiState.value.liquiditySweepConfig
        liquiditySweepJob?.cancel()
        _uiState.update { it.copy(isRunningLiquiditySweep = true, liquiditySweepProgress = 0.2f, liquiditySweepStatus = "Running ${sym.symbol} ${cfg.timeframeMinutes}m (${cfg.rewardRisk}R)...") }
        liquiditySweepJob = viewModelScope.launch {
            runCatching {
                val arch = ensurePackedMinuteWithTail(sym)
                val hourly = ensureHourlyForSymbol(sym, arch)
                val legs = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, cfg)
                }
                val (positions, openCnt) = TradeAccounting.groupPositions(legs)
                val effPositions = filterWeekendPositions(positions, _uiState.value.excludeWeekends, _uiState.value.timezoneMode)
                val stats = TradeAccounting.computeStats(effPositions, openPositions = openCnt)
                val rawPine = runCatching { loader.loadPineAssetContent("strategies/Liquidity-Sweep-Breakout.pine") }.getOrDefault("")
                val pine = com.btcusdt.lab.engine.LiquiditySweepEngine.encodeConfigComment(sym, cfg) + "\n" + rawPine
                if (destination != null || restoreActiveStats) {
                    if (destination != null) {
                        symbolSwitchJob?.cancel()
                        liveSyncJob?.cancel()
                    }
                    val targetTf = Timeframe.entries.firstOrNull { it.minutes == cfg.timeframeMinutes } ?: Timeframe.M15
                    val chartBars = withContext(Dispatchers.Default) {
                        when {
                            arch != null && arch.size > 0 -> buildDisplayFromPackedTail(arch, targetTf.minutes, maxDisplayBars = 10_000)
                            hourly.isNotEmpty() -> buildDisplayCandlesFor(hourly, targetTf)
                            else -> _uiState.value.displayCandles
                        }
                    }
                    val label = "Liq Sweep ${sym.symbol} ${cfg.timeframeMinutes}m ${cfg.rewardRisk}R"
                    val overlay = ChartScriptAttachment(
                        id = "liq_sweep_${sym.symbol}_${cfg.hashCode()}",
                        name = label,
                        subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                        kind = "strategy",
                        pineCode = pine,
                        visible = true,
                        showStats = true,
                        showBoxes = false,
                        isMatrixPreset = true,
                        positions = positions,
                        openLegs = legs.filter { !it.isClosed },
                        stats = stats
                    )
                    val newScripts = _uiState.value.chartScripts
                        .filterNot { it.id == overlay.id || it.name == overlay.name }
                        .map { if (it.kind == "strategy") it.copy(visible = false) else it } + overlay
                    loader.saveChartScriptsState(newScripts)
                    withContext(Dispatchers.IO) { loader.saveActivePositionsCache(label, positions) }
                    _uiState.update {
                        it.copy(
                            activeSymbol = sym,
                            activeTimeframe = targetTf,
                            displayCandles = if (chartBars.isNotEmpty()) chartBars else it.displayCandles,
                            isRunningLiquiditySweep = false,
                            liquiditySweepProgress = 1f,
                            liquiditySweepSingleStats = stats,
                            liquiditySweepStatus = "Done: ${stats.closedPositions} trd • Net ${"%.2f".format(stats.reportedNet)} • PF ${"%.2f".format(stats.profitFactor)}",
                            activeRunLabel = label,
                            isCustomMatrixApplied = true,
                            includedZones = setOf("A", "B", "C", "D"),
                            boxes = emptyList(),
                            plans = emptyList(),
                            focusedPosition = null,
                            allPositions = positions,
                            openLegs = legs.filter { l -> !l.isClosed },
                            openPositionsCount = openCnt,
                            activeSimNativeFiveEma = false,
                            brokerEngineDrawdown = null,
                            stats = stats,
                            savedPineCode = pine.ifBlank { it.savedPineCode },
                            chartScripts = newScripts,
                            latestNonce = it.latestNonce + 1,
                            destination = destination ?: it.destination,
                            snackbarMessage = if (destination != null) "Applied $label (${stats.closedPositions} trades)" else it.snackbarMessage
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isRunningLiquiditySweep = false,
                            liquiditySweepProgress = 1f,
                            liquiditySweepSingleStats = stats,
                            liquiditySweepStatus = "Single Run: ${stats.closedPositions} trd • Net ${"%.2f".format(stats.reportedNet)} • WR ${"%.1f".format(stats.winRate)}% • PF ${"%.2f".format(stats.profitFactor)}"
                        )
                    }
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _uiState.update {
                    it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "Error: ${err.message}")
                }
            }
        }
    }

    fun runLiquiditySweepMatrix(forceRerun: Boolean = false) {
        val sym = _uiState.value.liquiditySweepSymbol
        val singleCfg = _uiState.value.liquiditySweepConfig
        val mCfg = _uiState.value.liquiditySweepMatrixConfig.copy(
            useIntrabar1m = singleCfg.useIntrabar1m,
            weekdaysOnly = singleCfg.weekdaysOnly,
            orderQuantity = singleCfg.orderQuantity,
            riskPerTrade = singleCfg.riskPerTrade,
            quantityStep = singleCfg.quantityStep,
            commissionPercent = singleCfg.commissionPercent,
            spreadPoints = singleCfg.spreadPoints
        )
        liquiditySweepJob?.cancel()
        _uiState.update { it.copy(isRunningLiquiditySweep = true, liquiditySweepProgress = 0.05f, liquiditySweepStatus = "Checking cache / preparing ${sym.symbol} Matrix...") }
        liquiditySweepJob = viewModelScope.launch {
            com.btcusdt.lab.service.MatrixForegroundService.start(
                getApplication(),
                "Liq Sweep All-3 (1Y • 1M Real)",
                "Starting BTC, XAU, NAS100..."
            )
            try {
                val arch = ensurePackedMinuteForSymbol(sym)
                val hourly = ensureHourlyForSymbol(sym, arch)
                val endMs = arch?.lastMs?.takeIf { it > 0L } ?: hourly.lastOrNull()?.openTimeMs ?: 0L
                val sig = com.btcusdt.lab.data.MatrixRunCache.signatureLiquiditySweep(sym.symbol, endMs, mCfg)
                if (!forceRerun) {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadLiquiditySweepRun(sig) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                isRunningLiquiditySweep = false,
                                liquiditySweepProgress = 1f,
                                liquiditySweepResults = cached,
                                lastMatrixCacheHit = true,
                                liquiditySweepStatus = "Cache hit: loaded ${cached.size} ${sym.symbol} presets",
                                snackbarMessage = "Cache hit! Loaded ${cached.size} ${sym.symbol} presets"
                            )
                        }
                        return@launch
                    }
                }
                val t0 = System.currentTimeMillis()
                com.btcusdt.lab.service.MatrixForegroundService.start(
                    getApplication(),
                    "Liq Sweep Matrix (${sym.symbol})",
                    "Running ${mCfg.budget} combos..."
                )
                val results = try {
                    withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.LiquiditySweepEngine.runMatrixSweep(hourly, arch, mCfg) { p, msg ->
                            com.btcusdt.lab.service.MatrixForegroundService.update(getApplication(), "Liq Sweep Matrix (${sym.symbol})", msg, p)
                            _uiState.update { it.copy(liquiditySweepProgress = p, liquiditySweepStatus = msg) }
                        }
                    }
                } finally {
                    com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
                }
                val logs = withContext(Dispatchers.IO) {
                    matrixRunCache.saveLiquiditySweepRun(sig, sym.symbol, results.size, System.currentTimeMillis() - t0, results)
                }
                _uiState.update {
                    it.copy(
                        isRunningLiquiditySweep = false,
                        liquiditySweepProgress = 1f,
                        liquiditySweepResults = results,
                        lastMatrixCacheHit = false,
                        matrixRunLogs = logs,
                        liquiditySweepStatus = "Completed ${results.size} ${sym.symbol} Liquidity Sweep presets",
                        snackbarMessage = "Liquidity Sweep Matrix complete (${results.size} presets)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "Matrix cancelled") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "Error: ${e.message}") }
            }
        }
    }

    fun runAllLiquiditySweepTickers1Y1M() {
        val singleCfg = _uiState.value.liquiditySweepConfig
        val baseMCfg = _uiState.value.liquiditySweepMatrixConfig.copy(
            useIntrabar1m = true,
            weekdaysOnly = singleCfg.weekdaysOnly,
            orderQuantity = singleCfg.orderQuantity,
            riskPerTrade = singleCfg.riskPerTrade,
            quantityStep = singleCfg.quantityStep,
            commissionPercent = singleCfg.commissionPercent
        )
        val tickers = listOf(MarketSymbol.BTCUSDT, MarketSymbol.XAUUSD, MarketSymbol.NAS100)
        liquiditySweepJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningLiquiditySweep = true,
                liquiditySweepProgress = 0.02f,
                liquiditySweepStatus = "Starting 1Y • 1M Real Matrix across BTC, XAU, NAS100..."
            )
        }
        liquiditySweepJob = viewModelScope.launch {
            com.btcusdt.lab.service.MatrixForegroundService.start(
                getApplication(),
                "Liq Sweep All-3 (1Y • 1M Real)",
                "Starting BTC, XAU, NAS100..."
            )
            try {
                val summaryParts = mutableListOf<String>()
                var activeResults: List<com.btcusdt.lab.model.LiquiditySweepCandidateResult>? = null
                var latestLogs = _uiState.value.matrixRunLogs

                for ((idx, sym) in tickers.withIndex()) {
                    _uiState.update {
                        it.copy(
                            liquiditySweepProgress = (idx.toFloat() / tickers.size.toFloat()).coerceAtLeast(0.03f),
                            liquiditySweepStatus = "[${idx + 1}/3] Loading ${sym.symbol} 1M archive..."
                        )
                    }
                    val arch = ensurePackedMinuteForSymbol(sym)
                    val hourly = ensureHourlyForSymbol(sym, arch)
                    val endMs = arch?.lastMs?.takeIf { it > 0L } ?: hourly.lastOrNull()?.openTimeMs ?: System.currentTimeMillis()
                    val endDate = java.time.Instant.ofEpochMilli(endMs).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    val startDate = endDate.minusYears(1)
                    val symSpread = _uiState.value.mt5Snapshot.liveSpreads[sym.symbol]
                        ?: com.btcusdt.lab.engine.LiquiditySweepEngine.defaultSpreadFor(sym)
                    val symCfg = baseMCfg.copy(
                        useIntrabar1m = true,
                        startDate = startDate.toString(),
                        endDate = endDate.toString(),
                        spreadPoints = symSpread
                    )
                    val sig = com.btcusdt.lab.data.MatrixRunCache.signatureLiquiditySweep(sym.symbol, endMs, symCfg)
                    val t0 = System.currentTimeMillis()
                    val results = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.LiquiditySweepEngine.runMatrixSweep(hourly, arch, symCfg) { p, msg ->
                            val overall = (idx + p.coerceIn(0f, 1f)) / tickers.size.toFloat()
                            val stText = "[${idx + 1}/3 ${sym.symbol} 1Y•1M Sp=$symSpread] $msg"
                            com.btcusdt.lab.service.MatrixForegroundService.update(getApplication(), "Liq Sweep All-3 (1Y • 1M)", stText, overall)
                            _uiState.update {
                                it.copy(
                                    liquiditySweepProgress = overall,
                                    liquiditySweepStatus = stText
                                )
                            }
                        }
                    }
                    latestLogs = withContext(Dispatchers.IO) {
                        matrixRunCache.saveLiquiditySweepRun(sig, sym.symbol, results.size, System.currentTimeMillis() - t0, results)
                    }
                    if (sym == _uiState.value.liquiditySweepSymbol) {
                        activeResults = results
                    }
                    val top = results.firstOrNull()
                    summaryParts += if (top != null) {
                        "${sym.symbol}: ${top.timeframeMinutes}m ${top.rewardRisk}R (PF ${"%.2f".format(top.all.pf)})"
                    } else {
                        "${sym.symbol}: 0 presets"
                    }
                }

                val summaryText = "All 3 Tickers (1Y • 1M Real) Done — ${summaryParts.joinToString(" | ")}"
                _uiState.update { cur ->
                    cur.copy(
                        isRunningLiquiditySweep = false,
                        liquiditySweepProgress = 1f,
                        liquiditySweepResults = activeResults ?: cur.liquiditySweepResults,
                        lastMatrixCacheHit = false,
                        matrixRunLogs = latestLogs,
                        liquiditySweepStatus = summaryText,
                        snackbarMessage = "1Y • 1M Real complete for BTC, XAU & NAS100"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "All-3 Matrix cancelled") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "Error: ${e.message}") }
            } finally {
                com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
            }
        }
    }

    fun cancelLiquiditySweepMatrix() {
        liquiditySweepJob?.cancel()
        _uiState.update { it.copy(isRunningLiquiditySweep = false, liquiditySweepStatus = "Cancelled") }
    }

    // =========================================================================
    // Prop Firm Monte Carlo Simulator (LuxAlgo prop-firm-sim)
    // =========================================================================
    private var propFirmJob: Job? = null

    fun availablePropFirmSources(st: LabUiState = _uiState.value): List<com.btcusdt.lab.model.PropFirmSourceOption> {
        val list = ArrayList<com.btcusdt.lab.model.PropFirmSourceOption>(st.savedComboStrategies.size + 1)
        list.add(
            com.btcusdt.lab.model.PropFirmSourceOption(
                id = "ACTIVE_TESTER",
                label = "Active Strategy Tester (${st.activeRunLabel})",
                group = "Active",
                detail = "${st.allPositions.size} positions"
            )
        )
        for (c in st.savedComboStrategies) {
            list.add(
                com.btcusdt.lab.model.PropFirmSourceOption(
                    id = "COMBO_${c.id}",
                    label = c.name,
                    group = "Saved Combos",
                    detail = "${c.symbol.symbol} • ${c.tradesCount}t • ${String.format("%.1f", c.winRate)}% WR"
                )
            )
        }
        return list
    }

    fun selectPropFirmSource(id: String) {
        _uiState.update { it.copy(propFirmSourceId = id) }
    }

    fun updatePropFirmConfig(transform: (com.btcusdt.lab.model.PropFirmSimConfig) -> com.btcusdt.lab.model.PropFirmSimConfig) {
        val next = transform(_uiState.value.propFirmConfig)
        _uiState.update { it.copy(propFirmConfig = next) }
        loader.savePropFirmConfig(next)
    }

    fun selectPropFirmPreset(preset: com.btcusdt.lab.model.PropFirmRulesPreset) {
        val next = _uiState.value.propFirmConfig.applyPreset(preset)
        _uiState.update { it.copy(propFirmConfig = next) }
        loader.savePropFirmConfig(next)
    }

    fun cancelPropFirmSimulation() {
        propFirmJob?.cancel()
        _uiState.update { it.copy(isRunningPropFirm = false, propFirmStatus = "Cancelled") }
    }

    fun runPropFirmSimulation() {
        val st = _uiState.value
        val sourceId = st.propFirmSourceId
        val cfg = st.propFirmConfig
        val sourceOpt = availablePropFirmSources(st).firstOrNull { it.id == sourceId }
        val sourceLabel = sourceOpt?.label ?: sourceId

        propFirmJob?.cancel()
        _uiState.update { it.copy(isRunningPropFirm = true, propFirmStatus = "Loading trades for $sourceLabel...") }
        propFirmJob = viewModelScope.launch {
            try {
                val legs: List<RawTradeLeg> = when {
                    sourceId == "MANUAL_STATS" -> emptyList()
                    sourceId == "ACTIVE_TESTER" -> {
                        val base = applyAllPositionFilters(
                            st.allPositions, st.excludeWeekends, st.timezoneMode,
                            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
                        )
                        val tuned = if (st.activeSimNativeFiveEma) base else {
                            val prec = TradeAccounting.applyPrecisionTuning(base, st.hourlyCandles, st.perfSlCushionR, st.perfTpTrimR, minuteArchive = st.minuteArchive)
                            TradeAccounting.applyBeOverride(prec, st.hourlyCandles, st.beOverrideMode, st.beLockTriggerR, st.beLockProfitR, minuteArchive = st.minuteArchive)
                        }
                        tuned.filter { it.zone in st.includedZones }.flatMap { it.legs }
                    }
                    sourceId.startsWith("COMBO_") -> {
                        val cid = sourceId.removePrefix("COMBO_")
                        val combo = st.savedComboStrategies.firstOrNull { it.id == cid }
                            ?: error("Saved combo not found")
                        val arch = ensurePackedMinuteForSymbol(combo.symbol)
                        val hourly = ensureHourlyForSymbol(combo.symbol, arch)
                        val emaDec = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(combo.pineCode)
                        val lsDec = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(combo.pineCode)
                        val rawLegs = withContext(Dispatchers.Default) {
                            when {
                                emaDec != null -> com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(
                                    hourly,
                                    arch,
                                    emaDec.second.copy(
                                        slCushionR = combo.slCushionR,
                                        tpTrimR = combo.tpTrimR,
                                        beOverrideMode = combo.beOverrideMode,
                                        beLockTriggerR = combo.beLockTriggerR,
                                        beLockProfitR = combo.beLockProfitR
                                    )
                                )
                                lsDec != null -> com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, lsDec.second)
                                else -> StrategySimulator.runFourZone(hourly, configForTemplate(StrategyPresetTemplate.SELECTED_PARTIAL)).rawLegs
                            }
                        }
                        val (rawPos, _) = TradeAccounting.groupPositions(rawLegs)
                        val base = applyAllPositionFilters(
                            rawPos, combo.excludeWeekends, st.timezoneMode,
                            combo.excludedWeekdays, combo.excludedHours, combo.skipNewsDays, combo.directionFilter
                        )
                        val eff = if (emaDec != null) base else {
                            val prec = TradeAccounting.applyPrecisionTuning(base, hourly, combo.slCushionR, combo.tpTrimR, minuteArchive = arch)
                            TradeAccounting.applyBeOverride(prec, hourly, combo.beOverrideMode, combo.beLockTriggerR, combo.beLockProfitR, minuteArchive = arch)
                        }
                        eff.filter { it.zone in combo.includedZones }.flatMap { it.legs }
                    }
                    sourceId == "SCRIPT_FOUR_ZONE_PARTIAL" -> {
                        selectedPayloadCache?.rawLegs ?: withContext(Dispatchers.Default) {
                            StrategySimulator.runFourZone(st.hourlyCandles, configForTemplate(StrategyPresetTemplate.SELECTED_PARTIAL)).rawLegs
                        }
                    }
                    sourceId == "SCRIPT_FOUR_ZONE_P05" -> withContext(Dispatchers.Default) {
                        StrategySimulator.runFourZone(st.hourlyCandles, configForTemplate(StrategyPresetTemplate.P05)).rawLegs
                    }
                    sourceId == "SCRIPT_LIQ_SWEEP" -> {
                        val sym = st.liquiditySweepSymbol
                        val arch = ensurePackedMinuteForSymbol(sym)
                        val hourly = ensureHourlyForSymbol(sym, arch)
                        withContext(Dispatchers.Default) {
                            com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, st.liquiditySweepConfig)
                        }
                    }
                    sourceId == "SCRIPT_IST_GOLD" -> {
                        val xau = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD) ?: error("FundingPips XAUUSD archive unavailable")
                        val code = loader.loadPineScript(StrategyPresetTemplate.IST_GOLD_FIB_SBM)
                        withContext(Dispatchers.Default) { IstGoldFibSbmEngine.simulate(xau, pineCode = code).rawLegs }
                    }
                    sourceId == "SCRIPT_XAU_1400" -> {
                        val xau = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD) ?: error("FundingPips XAUUSD archive unavailable")
                        withContext(Dispatchers.Default) { Xau1400FibEngine.simulate(xau, riskUsdt = st.editorConfig.riskUsdt).rawLegs }
                    }
                    sourceId.startsWith("CHART_SCRIPT:") -> {
                        val id = sourceId.removePrefix("CHART_SCRIPT:")
                        val cs = st.chartScripts.firstOrNull { it.id == id } ?: error("Chart script not found")
                        val decodedLs = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(cs.pineCode)
                        if (cs.positions.isNotEmpty()) {
                            cs.positions.flatMap { it.legs }
                        } else if (decodedLs != null) {
                            val arch = ensurePackedMinuteForSymbol(decodedLs.first)
                            val hourly = ensureHourlyForSymbol(decodedLs.first, arch)
                            withContext(Dispatchers.Default) {
                                com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, decodedLs.second)
                            }
                        } else {
                            val arch = ensurePackedMinuteForSymbol(st.activeSymbol)
                            val hourly = ensureHourlyForSymbol(st.activeSymbol, arch)
                            pineTsEngine.runScript(
                                code = cs.pineCode,
                                candles = hourly,
                                stepMinutes = 60,
                                marketSymbol = st.activeSymbol.symbol,
                                useMagnifier = false,
                                onProgress = { _, msg -> _uiState.update { cur -> cur.copy(propFirmStatus = msg) } }
                            ).rawLegs
                        }
                    }
                    sourceId.startsWith("CUSTOM_SCRIPT:") -> {
                        val id = sourceId.removePrefix("CUSTOM_SCRIPT:")
                        val saved = st.customPineScripts.firstOrNull { it.id == id } ?: error("Saved script not found")
                        val decodedLs = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(saved.code)
                        if (decodedLs != null) {
                            val arch = ensurePackedMinuteForSymbol(decodedLs.first)
                            val hourly = ensureHourlyForSymbol(decodedLs.first, arch)
                            withContext(Dispatchers.Default) {
                                com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, decodedLs.second)
                            }
                        } else {
                            val arch = ensurePackedMinuteForSymbol(st.activeSymbol)
                            val hourly = ensureHourlyForSymbol(st.activeSymbol, arch)
                            pineTsEngine.runScript(
                                code = saved.code,
                                candles = hourly,
                                stepMinutes = 60,
                                marketSymbol = st.activeSymbol.symbol,
                                useMagnifier = false,
                                onProgress = { _, msg -> _uiState.update { cur -> cur.copy(propFirmStatus = msg) } }
                            ).rawLegs
                        }
                    }
                    sourceId.startsWith("SAVED_PRESET:") -> {
                        val id = sourceId.removePrefix("SAVED_PRESET:")
                        val preset = st.savedMatrixPresets.firstOrNull { it.id == id }
                            ?: error("Saved preset not found")
                        val arch = ensurePackedMinuteForSymbol(st.activeSymbol)
                        val hourly = ensureHourlyForSymbol(st.activeSymbol, arch)
                        pineTsEngine.runScript(
                            code = preset.pineCode,
                            candles = hourly,
                            stepMinutes = 60,
                            marketSymbol = st.activeSymbol.symbol,
                            useMagnifier = false,
                            onProgress = { _, msg -> _uiState.update { cur -> cur.copy(propFirmStatus = msg) } }
                        ).rawLegs
                    }
                    sourceId.startsWith("LS_CAND:") -> {
                        val idx = sourceId.removePrefix("LS_CAND:").toIntOrNull() ?: -1
                        val cand = st.liquiditySweepResults.getOrNull(idx) ?: error("Liquidity Sweep preset not found")
                        val sym = st.liquiditySweepSymbol
                        val arch = ensurePackedMinuteForSymbol(sym)
                        val hourly = ensureHourlyForSymbol(sym, arch)
                        val runCfg = cand.toConfig(st.liquiditySweepConfig)
                        withContext(Dispatchers.Default) {
                            com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(hourly, arch, runCfg)
                        }
                    }
                    sourceId.startsWith("NW_CAND:") -> {
                        val idx = sourceId.removePrefix("NW_CAND:").toIntOrNull() ?: -1
                        val cand = st.noWickCandidates.getOrNull(idx) ?: error("No-Wick preset not found")
                        val p = cand.preset
                        if (p != null) {
                            val sym = st.activeSymbol
                            val (barsByStep, minuteArch) = ensureMatrixArchivesFor(listOf(p), sym)
                            val symHourly = ensureHourlyForSymbol(sym, minuteArch)
                            withContext(Dispatchers.Default) {
                                NoWickMatrixEngine.evaluatePresetFullLegs(symHourly, p, st.noWickSearchConfig, barsByStep = barsByStep, minuteArchive = minuteArch)
                            }
                        } else cand.sampleTrades
                    }
                    sourceId.startsWith("EMA_CAND:") -> {
                        val idx = sourceId.removePrefix("EMA_CAND:").toIntOrNull() ?: -1
                        val cand = st.sweepMatrixResults.getOrNull(idx) ?: error("EMA Sweep preset not found")
                        val sym = st.activeSymbol
                        val arch = ensurePackedMinuteForSymbol(sym)
                        val hourly = ensureHourlyForSymbol(sym, arch)
                        val smCfg = st.sweepMatrixConfig
                        withContext(Dispatchers.Default) {
                            com.btcusdt.lab.engine.SweepMatrixEngine.simulateLegs(
                                hourly = hourly,
                                minuteArchive = arch,
                                stepMinutes = cand.timeframeMinutes,
                                emaLen = cand.emaLen,
                                rr = cand.rr,
                                bufferPts = cand.bufferPts,
                                directionMode = cand.directionMode,
                                trailMode = cand.trailMode,
                                beR = cand.beR,
                                sessionWindow = cand.sessionWindow,
                                weekdaysOnly = cand.weekdaysOnly,
                                dailyCap = cand.dailyCap,
                                pendExpiryBars = cand.pendExpiryBars,
                                minRiskAtr = cand.minRiskAtr,
                                maxRiskAtr = cand.maxRiskAtr,
                                riskUsdt = smCfg.riskUsdt,
                                commissionPercent = smCfg.commissionPercent,
                                spreadPoints = smCfg.spreadPoints
                            )
                        }
                    }
                    else -> st.allPositions.flatMap { it.legs }
                }

                if (sourceId != "MANUAL_STATS" && legs.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isRunningPropFirm = false,
                            propFirmStatus = "Selected source has 0 trades — run it first or pick another source."
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(propFirmStatus = "Running ${cfg.simulationsCount} Monte Carlo journeys...")
                }

                val result = com.btcusdt.lab.engine.PropFirmSimEngine.simulate(
                    sourceId = sourceId,
                    sourceLabel = sourceLabel,
                    legs = legs,
                    cfg = cfg
                )

                _uiState.update {
                    it.copy(
                        isRunningPropFirm = false,
                        propFirmResult = result,
                        propFirmStatus = "Done in ${result.durationMs}ms • Pass ${String.format("%.1f", result.passRatePct)}% • EV ${fmtUsdSimple(result.expectedValueUsd)}",
                        snackbarMessage = "Prop Firm Sim: ${String.format("%.1f", result.passRatePct)}% pass rate"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isRunningPropFirm = false, propFirmStatus = "Cancelled") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningPropFirm = false, propFirmStatus = "Error: ${e.message}") }
            }
        }
    }

    private fun fmtUsdSimple(v: Double): String = if (v >= 0) "+\$${String.format("%.0f", v)}" else "-\$${String.format("%.0f", kotlin.math.abs(v))}"

    fun applyLiquiditySweepCandidate(
        cand: com.btcusdt.lab.model.LiquiditySweepCandidateResult,
        destination: WorkspaceDestination = WorkspaceDestination.MARKET
    ) {
        _uiState.update { it.copy(liquiditySweepConfig = cand.toConfig(it.liquiditySweepConfig)) }
        runLiquiditySweepSingle(destination)
    }

    // --- 5 EMA Breakout Strategy & Matrix Actions ---

    private var fiveEmaJob: Job? = null

    fun selectFiveEmaSymbol(sym: MarketSymbol) {
        val defSpread = _uiState.value.mt5Snapshot.liveSpreads[sym.symbol] ?: com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(sym)
        val cached = loader.loadFiveEmaResults(sym.symbol)
        val nextCfg = _uiState.value.fiveEmaConfig.copy(spreadPoints = defSpread)
        loader.saveFiveEmaSelection(sym, nextCfg)
        _uiState.update {
            it.copy(
                fiveEmaSymbol = sym,
                fiveEmaConfig = nextCfg,
                fiveEmaMatrixConfig = it.fiveEmaMatrixConfig.copy(spreadPoints = defSpread),
                fiveEmaResults = cached,
                fiveEmaStatus = if (cached.isNotEmpty()) "Restored ${cached.size} ${sym.symbol} 5-EMA presets" else "Selected ${sym.symbol} (Spread $defSpread)"
            )
        }
    }

    fun updateFiveEmaConfig(transform: (com.btcusdt.lab.model.FiveEmaConfig) -> com.btcusdt.lab.model.FiveEmaConfig) {
        val st = _uiState.value
        val next = transform(st.fiveEmaConfig)
        loader.saveFiveEmaSelection(st.fiveEmaSymbol, next)
        _uiState.update { it.copy(fiveEmaConfig = next) }
    }

    fun updateFiveEmaMatrixConfig(transform: (com.btcusdt.lab.model.FiveEmaMatrixConfig) -> com.btcusdt.lab.model.FiveEmaMatrixConfig) {
        _uiState.update { it.copy(fiveEmaMatrixConfig = transform(it.fiveEmaMatrixConfig)) }
    }

    fun resetFiveEmaDefaults() {
        val sym = _uiState.value.fiveEmaSymbol
        val defSpread = _uiState.value.mt5Snapshot.liveSpreads[sym.symbol] ?: com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(sym)
        val nextCfg = com.btcusdt.lab.model.FiveEmaConfig(spreadPoints = defSpread)
        loader.saveFiveEmaSelection(sym, nextCfg)
        _uiState.update {
            it.copy(
                fiveEmaConfig = nextCfg,
                fiveEmaMatrixConfig = com.btcusdt.lab.model.FiveEmaMatrixConfig(spreadPoints = defSpread),
                fiveEmaStatus = "Reset to 5 EMA (5m Short / 15m Buy • 1:5 RR • 5/day)"
            )
        }
    }

    fun cancelFiveEmaRun() {
        fiveEmaJob?.cancel()
        com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
        _uiState.update { it.copy(isRunningFiveEma = false, fiveEmaStatus = "Cancelled") }
    }

    private var ruleLabJob: Job? = null

    fun updateRuleLabExpiry(exp: Int) {
        _uiState.update { it.copy(ruleLabPendingExpiry = exp.coerceIn(1, 5)) }
    }

    fun selectRuleLabRow(key: String) {
        _uiState.update { it.copy(ruleLabSelectedKey = key) }
    }

    fun selectRuleLabVerdictGoal(goal: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.VerdictGoal) {
        val st = _uiState.value
        val reports = st.ruleLabAllReports.ifEmpty { listOfNotNull(st.ruleLabReport) }
        if (reports.isEmpty()) {
            _uiState.update { it.copy(ruleLabVerdictGoal = goal) }
            return
        }
        val riskUsd = st.fiveEmaConfig.riskPerTrade.coerceAtLeast(1.0)
        val verdict = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.buildFinalVerdict(reports, riskUsd, goal)
        val w = verdict.winner
        _uiState.update {
            it.copy(
                ruleLabVerdictGoal = goal,
                ruleLabFinalVerdict = verdict,
                fiveEmaSymbol = w.symbol,
                ruleLabPendingExpiry = w.expiry,
                ruleLabReport = w.report,
                ruleLabSelectedKey = "${w.shortTf}/${w.buyTf}@${w.rr}",
                ruleLabStatus = "${goal.label}: ${w.symbol.symbol} exp${w.expiry}b ${w.shortTf}/${w.buyTf}m @ 1:${w.rr} (WR ${"%.1f".format(w.winRate)}%, PF ${"%.2f".format(w.pf)}, Strk ${w.maxLossStreak}L)"
            )
        }
    }

    fun selectRuleLabLeaderboardEntry(entry: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.AssetLeaderboardEntry) {
        _uiState.update {
            it.copy(
                fiveEmaSymbol = entry.symbol,
                ruleLabPendingExpiry = entry.expiry,
                ruleLabReport = entry.report,
                ruleLabSelectedKey = "${entry.shortTf}/${entry.buyTf}@${entry.rr}"
            )
        }
    }

    fun applyRuleLabRowToConfig(row: com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabRow) {
        val sym = _uiState.value.fiveEmaSymbol
        val spread = com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(sym)
        val exp = _uiState.value.ruleLabPendingExpiry
        _uiState.update { st ->
            st.copy(
                fiveEmaConfig = st.fiveEmaConfig.copy(
                    emaLength = 5,
                    shortTimeframeMinutes = row.shortTf,
                    buyTimeframeMinutes = row.buyTf,
                    rewardRisk = row.rr,
                    pendingExpiry = exp,
                    weekdaysOnly = true,
                    spreadPoints = spread,
                    maxSpreadPctOfRisk = 0.0,
                    minAtrMult = 0.0,
                    maxAtrMult = 0.0,
                    minEmaGapAtr = 0.0,
                    minBodyPct = 0.0,
                    minVolMult = 0.0,
                    useHtfTrend = false
                ),
                snackbarMessage = "Applied ${row.shortTf}m S / ${row.buyTf}m L @ 1:${row.rr} (5 EMA, no filters)"
            )
        }
    }

    fun cancelFiveEmaRuleLab() {
        ruleLabJob?.cancel()
        com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
        _uiState.update { it.copy(isRunningRuleLab = false, ruleLabStatus = "Cancelled") }
    }

    fun runFiveEmaRuleLab() {
        val st = _uiState.value
        val sym = st.fiveEmaSymbol
        val riskUsd = st.fiveEmaConfig.riskPerTrade.coerceAtLeast(1.0)
        val spread = com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(sym)
        val exp = st.ruleLabPendingExpiry
        ruleLabJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningRuleLab = true,
                ruleLabProgress = 0.02f,
                ruleLabStatus = "Loading ${sym.symbol} 1M archive for pure 5-EMA matrix..."
            )
        }
        ruleLabJob = viewModelScope.launch {
            try {
                val arch = ensurePackedMinuteWithTail(sym)
                val hourly = ensureHourlyForSymbol(sym, arch)
                com.btcusdt.lab.service.MatrixForegroundService.start(
                    getApplication(),
                    "5 EMA Rule Lab (${sym.symbol})",
                    "Running 4 TF × 8 RR pure matrix on 1M data..."
                )
                val report = try {
                    withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaRuleLabEngine.run(
                            symbol = sym,
                            hourly = hourly,
                            minuteArchive = arch,
                            riskUsd = riskUsd,
                            spreadPoints = spread,
                            pendingExpiry = exp,
                            emaLength = 5
                        ) { p, msg ->
                            com.btcusdt.lab.service.MatrixForegroundService.update(
                                getApplication(),
                                "5 EMA Rule Lab (${sym.symbol})",
                                msg,
                                p
                            )
                            _uiState.update { it.copy(ruleLabProgress = p, ruleLabStatus = msg) }
                        }
                    }
                } finally {
                    com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
                }
                val best = report.detailFor(report.bestRowKey)?.row
                _uiState.update {
                    it.copy(
                        isRunningRuleLab = false,
                        ruleLabProgress = 1f,
                        ruleLabReport = report,
                        ruleLabAllReports = listOf(report),
                        ruleLabFinalVerdict = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.buildFinalVerdict(listOf(report), riskUsd, st.ruleLabVerdictGoal),
                        ruleLabSelectedKey = report.bestRowKey,
                        ruleLabStatus = if (best != null) {
                            "Done • Best: ${best.shortTf}/${best.buyTf}m @ ${best.rr}R (PF ${"%.2f".format(best.pf)}, Strk ${best.maxLossStreak}L)"
                        } else "Completed 32 runs",
                        snackbarMessage = "Rule Lab complete for ${sym.symbol} (${report.matrixRows.size} runs)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningRuleLab = false, ruleLabStatus = "Error: ${e.message}") }
            }
        }
    }

    fun runFiveEmaRuleLabAllAssetsAndExpiries() {
        val st = _uiState.value
        val riskUsd = st.fiveEmaConfig.riskPerTrade.coerceAtLeast(1.0)
        val assets = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.ALL_ASSETS
        val expiries = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.ALL_EXPIRIES
        val totalBatches = (assets.size * expiries.size).coerceAtLeast(1)
        val runsPerBatch = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.DEFAULT_TF_PAIRS.size * com.btcusdt.lab.engine.FiveEmaRuleLabEngine.DEFAULT_RRS.size
        ruleLabJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningRuleLab = true,
                ruleLabProgress = 0.01f,
                ruleLabStatus = "Starting ALL Assets (${assets.size}) × ALL Expiries (${expiries.size}) = ${totalBatches * runsPerBatch} runs..."
            )
        }
        ruleLabJob = viewModelScope.launch {
            try {
                com.btcusdt.lab.service.MatrixForegroundService.start(
                    getApplication(),
                    "5 EMA Rule Lab (All Assets)",
                    "Running ${assets.size} assets × ${expiries.size} expiries on 1M data..."
                )
                val reports = ArrayList<com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabReport>()
                var batchIdx = 0
                try {
                    for (sym in assets) {
                        val arch = ensurePackedMinuteWithTail(sym)
                        val hourly = ensureHourlyForSymbol(sym, arch)
                        if (hourly.isEmpty() && (arch == null || arch.size == 0)) {
                            batchIdx += expiries.size
                            continue
                        }
                        val spread = com.btcusdt.lab.engine.FiveEmaEngine.defaultSpreadFor(sym)
                        val seriesCache = HashMap<Int, com.btcusdt.lab.engine.FiveEmaEngine.BarSeries>()
                        val getSeries: (Int) -> com.btcusdt.lab.engine.FiveEmaEngine.BarSeries = { tf ->
                            seriesCache.getOrPut(tf) { com.btcusdt.lab.engine.FiveEmaEngine.buildSeries(hourly, arch, tf) }
                        }
                        for (exp in expiries) {
                            val bStart = batchIdx
                            val rep = withContext(Dispatchers.Default) {
                                com.btcusdt.lab.engine.FiveEmaRuleLabEngine.runWithSeriesCache(
                                    symbol = sym,
                                    seriesCache = seriesCache,
                                    getSeries = getSeries,
                                    hourly = hourly,
                                    minuteArchive = arch,
                                    riskUsd = riskUsd,
                                    spreadPoints = spread,
                                    pendingExpiry = exp,
                                    emaLength = 5
                                ) { subP, msg ->
                                    val totalP = ((bStart + subP) / totalBatches.toFloat()).coerceIn(0f, 0.99f)
                                    val label = "${bStart + 1}/$totalBatches • $msg"
                                    com.btcusdt.lab.service.MatrixForegroundService.update(
                                        getApplication(),
                                        "5 EMA Rule Lab (All)",
                                        label,
                                        totalP
                                    )
                                    _uiState.update { it.copy(ruleLabProgress = totalP, ruleLabStatus = label) }
                                }
                            }
                            reports.add(rep)
                            batchIdx++
                        }
                    }
                } finally {
                    com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
                }
                if (reports.isEmpty()) {
                    _uiState.update { it.copy(isRunningRuleLab = false, ruleLabStatus = "No candle data available for any asset.") }
                    return@launch
                }
                val verdict = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.FiveEmaRuleLabEngine.buildFinalVerdict(reports, riskUsd, st.ruleLabVerdictGoal)
                }
                val w = verdict.winner
                _uiState.update {
                    it.copy(
                        isRunningRuleLab = false,
                        ruleLabProgress = 1f,
                        fiveEmaSymbol = w.symbol,
                        ruleLabPendingExpiry = w.expiry,
                        ruleLabReport = w.report,
                        ruleLabAllReports = reports,
                        ruleLabFinalVerdict = verdict,
                        ruleLabSelectedKey = "${w.shortTf}/${w.buyTf}@${w.rr}",
                        ruleLabStatus = "FINAL VERDICT: ${w.symbol.symbol} exp${w.expiry}b ${w.shortTf}/${w.buyTf}m @ 1:${w.rr} (PF ${"%.2f".format(w.pf)}, WR ${"%.1f".format(w.winRate)}%)",
                        snackbarMessage = "All-Assets Final Verdict ready (${verdict.totalRunsCompleted} runs)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningRuleLab = false, ruleLabStatus = "Error: ${e.message}") }
            }
        }
    }

    fun clearRuleLabChat() {
        _uiState.update { it.copy(ruleLabChatMessages = emptyList()) }
    }

    fun askRuleLabCoach(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty()) return
        val st = _uiState.value
        val report = st.ruleLabReport ?: return
        val selectedKey = st.ruleLabSelectedKey
        val userMsg = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabChatMessage(
            id = "u_${System.nanoTime()}",
            isUser = true,
            text = question
        )
        val historySnapshot = (st.ruleLabChatMessages + userMsg).takeLast(8)
        _uiState.update {
            it.copy(
                ruleLabChatMessages = it.ruleLabChatMessages + userMsg,
                isRuleLabChatBusy = true
            )
        }
        val verdict = st.ruleLabFinalVerdict
        viewModelScope.launch {
            val mt5Cfg = loader.loadMt5Config()
            val contextJson = withContext(Dispatchers.Default) { report.buildContextJson(selectedKey, verdict) }
            var replyText = ""
            var providerLabel = "Local Stats Engine"
            if (mt5Cfg.useLocalBridge && mt5Cfg.localBridgeUrl.isNotBlank()) {
                val payload = org.json.JSONObject().apply {
                    put("question", question)
                    put("context", contextJson)
                    put("history", org.json.JSONArray().apply {
                        historySnapshot.forEach { m ->
                            put(org.json.JSONObject().put("isUser", m.isUser).put("text", m.text))
                        }
                    })
                }
                val aiRes = runCatching { metaApiClient.analyzeWithAi(mt5Cfg, "rule_lab_chat", payload) }.getOrNull()
                val resObj = aiRes?.getOrNull()
                if (resObj != null && resObj.ok && resObj.text.isNotBlank()) {
                    replyText = resObj.text.trim()
                    providerLabel = if (resObj.provider == "gemini") "Gemini 2.5 Flash • Grounded in Rule Lab" else "Mac AI Engine"
                }
            }
            if (replyText.isBlank()) {
                replyText = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.answerQuestion(report, selectedKey, question, verdict)
                providerLabel = "Local Stats Engine (offline fallback)"
            }
            val botMsg = com.btcusdt.lab.engine.FiveEmaRuleLabEngine.RuleLabChatMessage(
                id = "a_${System.nanoTime()}",
                isUser = false,
                text = replyText,
                provider = providerLabel
            )
            _uiState.update {
                it.copy(
                    ruleLabChatMessages = it.ruleLabChatMessages + botMsg,
                    isRuleLabChatBusy = false
                )
            }
        }
    }

    fun runFiveEmaSingle(destination: WorkspaceDestination? = null, restoreActiveStats: Boolean = false) {
        val sym = _uiState.value.fiveEmaSymbol
        val cfg = _uiState.value.fiveEmaConfig
        val effCfg = effectiveFiveEmaConfig(cfg, _uiState.value)
        loader.saveFiveEmaSelection(sym, cfg)
        fiveEmaJob?.cancel()
        _uiState.update { it.copy(isRunningFiveEma = true, fiveEmaProgress = 0.2f, fiveEmaStatus = "Running ${sym.symbol} ${cfg.shortTimeframeMinutes}m/${cfg.buyTimeframeMinutes}m EMA${cfg.emaLength}...") }
        fiveEmaJob = viewModelScope.launch {
            runCatching {
                val arch = ensurePackedMinuteWithTail(sym)
                val hourly = ensureHourlyForSymbol(sym, arch)
                val legs = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(hourly, arch, effCfg)
                }
                val (positions, openCnt) = TradeAccounting.groupPositions(legs)
                val effPositions = applyAllPositionFilters(
                    positions, _uiState.value.excludeWeekends, _uiState.value.timezoneMode,
                    _uiState.value.perfExcludedWeekdays, _uiState.value.perfExcludedHours,
                    _uiState.value.perfSkipNewsDays, _uiState.value.perfDirectionFilter
                )
                val stats = TradeAccounting.computeStats(effPositions, openPositions = openCnt)
                val rawBasePos = if (effCfg.slCushionR > 0.0 || effCfg.tpTrimR > 0.0 || effCfg.beOverrideMode != "NONE") {
                    val baseLegs = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(
                            hourly, arch, effCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                        )
                    }
                    TradeAccounting.groupPositions(baseLegs).first
                } else emptyList()
                if (destination != null || restoreActiveStats) {
                    if (destination != null) {
                        symbolSwitchJob?.cancel()
                        liveSyncJob?.cancel()
                    }
                    val targetTf = Timeframe.entries.firstOrNull { it.minutes == cfg.shortTimeframeMinutes } ?: Timeframe.M5
                    val chartBars = withContext(Dispatchers.Default) {
                        when {
                            arch != null && arch.size > 0 -> buildDisplayFromPackedTail(arch, targetTf.minutes, maxDisplayBars = 10_000)
                            hourly.isNotEmpty() -> buildDisplayCandlesFor(hourly, targetTf)
                            else -> _uiState.value.displayCandles
                        }
                    }
                    val label = "EMA${cfg.emaLength} ${sym.symbol} ${cfg.shortTimeframeMinutes}/${cfg.buyTimeframeMinutes}m ${cfg.rewardRisk}R"
                    val overlay = ChartScriptAttachment(
                        id = "five_ema_${sym.symbol}_${cfg.hashCode()}",
                        name = label,
                        subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                        kind = "strategy",
                        pineCode = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(sym, cfg) + "\n// 5 EMA Breakout ($label)",
                        visible = true,
                        showStats = true,
                        showBoxes = false,
                        isMatrixPreset = true,
                        positions = positions,
                        openLegs = legs.filter { !it.isClosed },
                        stats = stats
                    )
                    val newScripts = _uiState.value.chartScripts
                        .filterNot { it.id == overlay.id || it.name == overlay.name }
                        .map { if (it.kind == "strategy") it.copy(visible = false) else it } + overlay
                    loader.saveChartScriptsState(newScripts)
                    val layersOn = _uiState.value.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true)
                    loader.saveLayers(layersOn)
                    withContext(Dispatchers.IO) { loader.saveActivePositionsCache(label, positions) }
                    _uiState.update {
                        it.copy(
                            activeSymbol = sym,
                            activeTimeframe = targetTf,
                            displayCandles = if (chartBars.isNotEmpty()) chartBars else it.displayCandles,
                            minuteArchive = arch,
                            hourlyCandles = hourly,
                            layers = layersOn,
                            isRunningFiveEma = false,
                            fiveEmaProgress = 1f,
                            fiveEmaSingleStats = stats,
                            fiveEmaStatus = "Done: ${stats.closedPositions} trd • Net ${"%.2f".format(stats.reportedNet)} • PF ${"%.2f".format(stats.profitFactor)}",
                            activeRunLabel = label,
                            isCustomMatrixApplied = true,
                            includedZones = setOf("A", "B", "C", "D"),
                            boxes = emptyList(),
                            plans = emptyList(),
                            focusedPosition = null,
                            allPositions = positions,
                            openLegs = legs.filter { l -> !l.isClosed },
                            openPositionsCount = openCnt,
                            activeSimNativeFiveEma = true,
                            activeRawFiveEmaPositions = rawBasePos,
                            brokerEngineDrawdown = null,
                            stats = stats,
                            chartScripts = newScripts,
                            latestNonce = it.latestNonce + 1,
                            destination = destination ?: it.destination,
                            snackbarMessage = if (destination != null) "Applied $label (${stats.closedPositions} trades)" else it.snackbarMessage
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isRunningFiveEma = false,
                            fiveEmaProgress = 1f,
                            fiveEmaSingleStats = stats,
                            fiveEmaStatus = "Single Run: ${stats.closedPositions} trd • Net ${"%.2f".format(stats.reportedNet)} • WR ${"%.1f".format(stats.winRate)}% • PF ${"%.2f".format(stats.profitFactor)}"
                        )
                    }
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _uiState.update { it.copy(isRunningFiveEma = false, fiveEmaStatus = "Error: ${err.message}") }
            }
        }
    }

    fun runFiveEmaMatrix() {
        val sym = _uiState.value.fiveEmaSymbol
        val singleCfg = _uiState.value.fiveEmaConfig
        val mCfg = _uiState.value.fiveEmaMatrixConfig.copy(
            useIntrabar1m = true,
            weekdaysOnly = singleCfg.weekdaysOnly,
            orderQuantity = singleCfg.orderQuantity,
            riskPerTrade = singleCfg.riskPerTrade,
            quantityStep = singleCfg.quantityStep,
            commissionPercent = singleCfg.commissionPercent,
            spreadPoints = singleCfg.spreadPoints
        )
        fiveEmaJob?.cancel()
        _uiState.update { it.copy(isRunningFiveEma = true, fiveEmaProgress = 0.05f, fiveEmaStatus = "Preparing ${sym.symbol} 5-EMA Matrix...") }
        fiveEmaJob = viewModelScope.launch {
            try {
                val arch = ensurePackedMinuteForSymbol(sym)
                val hourly = ensureHourlyForSymbol(sym, arch)
                com.btcusdt.lab.service.MatrixForegroundService.start(
                    getApplication(),
                    "5 EMA Matrix (${sym.symbol})",
                    "Running ${mCfg.budget} combos..."
                )
                val results = try {
                    withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaEngine.runMatrixSweep(hourly, arch, mCfg) { p, msg ->
                            com.btcusdt.lab.service.MatrixForegroundService.update(getApplication(), "5 EMA Matrix (${sym.symbol})", msg, p)
                            _uiState.update { it.copy(fiveEmaProgress = p, fiveEmaStatus = msg) }
                        }
                    }
                } finally {
                    com.btcusdt.lab.service.MatrixForegroundService.stop(getApplication())
                }
                val t0 = android.os.SystemClock.elapsedRealtime()
                withContext(Dispatchers.IO) {
                    loader.saveFiveEmaResults(sym.symbol, results)
                }
                val saveMs = android.os.SystemClock.elapsedRealtime() - t0
                val topCand = results.firstOrNull()
                _uiState.update {
                    it.copy(
                        isRunningFiveEma = false,
                        fiveEmaProgress = 1f,
                        fiveEmaResults = results,
                        fiveEmaStatus = "Completed ${results.size} ${sym.symbol} 5-EMA presets (${saveMs}ms save)",
                        snackbarMessage = "5 EMA Matrix complete (${results.size} presets)",
                        peakEndSummary = com.btcusdt.lab.model.PeakEndSummary(
                            title = "5 EMA Matrix Complete",
                            headlineMetric = topCand?.let { tc ->
                                "PF ${"%.2f".format(tc.all.pf)} • WR ${"%.1f".format(tc.all.winRate)}%"
                            } ?: "${results.size} presets tested",
                            badgeText = "${results.size} ${sym.symbol} PRESETS",
                            summaryLine = topCand?.let { tc ->
                                "Top ranked preset '${tc.name}' achieved \$${"%.0f".format(tc.all.pnl)} net across ${tc.all.trades} trades (DD \$${"%.0f".format(tc.all.dd)})."
                            } ?: "Saved matrix sweep in ${saveMs}ms.",
                            disciplineNote = "Walk-forward 60/20/20 validation complete — zero post-trade lookahead filters.",
                            nextActionLabel = "Done",
                            isPositive = (topCand?.all?.pnl ?: 0.0) >= 0.0
                        )
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isRunningFiveEma = false, fiveEmaStatus = "Matrix cancelled") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunningFiveEma = false, fiveEmaStatus = "Error: ${e.message}") }
            }
        }
    }

    fun applyFiveEmaCandidate(
        cand: com.btcusdt.lab.model.FiveEmaCandidateResult,
        destination: WorkspaceDestination = WorkspaceDestination.MARKET
    ) {
        _uiState.update { it.copy(fiveEmaConfig = cand.toConfig(it.fiveEmaConfig)) }
        runFiveEmaSingle(destination)
    }

    fun saveFiveEmaCandidate(cand: com.btcusdt.lab.model.FiveEmaCandidateResult) {
        val sym = _uiState.value.fiveEmaSymbol
        val cfg = cand.toConfig(_uiState.value.fiveEmaConfig)
        val id = "five_ema_saved_${sym.symbol}_${cand.name.hashCode()}"
        val code = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(sym, cfg) +
            "\n// 5 EMA Breakout (${sym.symbol}): ${cand.name}"
        val script = SavedPineScript(
            id = id,
            name = "5 EMA ${sym.symbol} ${cand.name}",
            subtitle = "PF ${"%.2f".format(cand.all.pf)} • WR ${"%.1f".format(cand.all.winRate)}% • ${cand.all.trades} trd",
            kind = "strategy",
            code = code,
            createdAtMs = System.currentTimeMillis()
        )
        val updated = _uiState.value.customPineScripts.filterNot { it.id == id } + script
        loader.saveCustomPineScripts(updated)
        _uiState.update {
            it.copy(
                customPineScripts = updated,
                snackbarMessage = "Saved '${script.name}' to Scripts"
            )
        }
    }

    fun selectTlNativePreset(preset: String) {}
    fun runTlNativeAllPresetsMatrix() {}
    fun applyTlNativePresetOnSymbol(preset: String, sym: MarketSymbol) {}
    fun silverDefaultSpread(sym: MarketSymbol): Double = 1.0
    fun runSilverMatrix(syms: List<MarketSymbol>, axes: Map<com.btcusdt.lab.model.SilverAxis, List<String>>, spreads: Map<MarketSymbol, Double>, start: String, end: String, risk: Double, step: Double) {}
    fun cancelSilverMatrix() {}
    fun saveSilverPreset(p: com.btcusdt.lab.model.SilverPreset) {}
    fun openSilverPreset(p: com.btcusdt.lab.model.SilverPreset, dest: WorkspaceDestination, id: String?) {}
    fun loadSupertrendResearch() {}
    fun cancelSupertrendMatrix() {}
    fun runSupertrendMatrix(syms: List<MarketSymbol>, fams: List<com.btcusdt.lab.model.SupertrendFamily>, axes: Map<com.btcusdt.lab.model.SupertrendAxis, List<String>>, cfg: com.btcusdt.lab.model.SupertrendSettings, costs: Map<MarketSymbol, com.btcusdt.lab.model.SupertrendCosts>) {}
    fun saveSupertrendPreset(r: com.btcusdt.lab.model.SupertrendPreset) {}
    fun openSupertrendPreset(r: com.btcusdt.lab.model.SupertrendPreset, dest: WorkspaceDestination, id: String?) {}
    fun runDojiMatrix(syms: List<MarketSymbol>, axes: Map<com.btcusdt.lab.model.DojiAxis, List<String>>) {}
    fun saveDojiPreset(r: com.btcusdt.lab.model.DojiPreset) {}
    fun openDojiPreset(r: com.btcusdt.lab.model.DojiPreset, dest: WorkspaceDestination, id: String?) {}

    fun saveLiquiditySweepCandidate(cand: com.btcusdt.lab.model.LiquiditySweepCandidateResult) {
        val st = _uiState.value
        val sym = st.liquiditySweepSymbol
        val lCfg = cand.toConfig(st.liquiditySweepConfig)
        viewModelScope.launch {
            val rawPine = runCatching { loader.loadPineAssetContent("strategies/Liquidity-Sweep-Breakout.pine") }.getOrDefault("")
            val pine = com.btcusdt.lab.engine.LiquiditySweepEngine.encodeConfigComment(sym, lCfg) + "\n" + rawPine
            val name = "Liq Sweep ${sym.symbol} ${cand.timeframeMinutes}m ${cand.rewardRisk}R"
            val sub = "${cand.name} • PF ${"%.2f".format(cand.all.pf)} • WR ${"%.1f".format(cand.all.winRate)}%"
            val script = SavedPineScript(
                id = "saved_ls_${sym.symbol}_${cand.name.hashCode()}",
                name = name,
                subtitle = sub,
                kind = "strategy",
                code = pine,
                createdAtMs = System.currentTimeMillis()
            )
            val updated = _uiState.value.customPineScripts.filterNot { it.id == script.id || it.name == script.name } + script
            loader.saveCustomPineScripts(updated)
            _uiState.update {
                it.copy(
                    customPineScripts = updated,
                    snackbarMessage = "Saved '$name' to Strategy & Prop Firm"
                )
            }
        }
    }

    fun pushLiquiditySweepToLive(customQty: Double, dryRun: Boolean, armed: Boolean) {
        val st = _uiState.value
        val sym = st.liquiditySweepSymbol
        val lCfg = st.liquiditySweepConfig.copy(orderQuantity = customQty.coerceAtLeast(0.001))
        val mt5Sym = when (sym) {
            MarketSymbol.XAUUSD -> "XAUUSD"
            MarketSymbol.NAS100 -> "NAS100"
            else -> "BTCUSD"
        }
        val runnerName = "LiqSweep ${sym.symbol} ${lCfg.timeframeMinutes}m"
        val specJson = org.json.JSONObject().apply {
            put("name", runnerName)
            put("strategyType", "LIQUIDITY_SWEEP")
            put("symbol", mt5Sym)
            put("marketSymbol", sym.symbol)
            put("weekdaysOnly", lCfg.weekdaysOnly || sym != MarketSymbol.BTCUSDT)
            put("inputs", org.json.JSONObject().apply {
                put("timeframeMinutes", lCfg.timeframeMinutes)
                put("strictInside", lCfg.strictInside)
                put("longsEnabled", lCfg.longsEnabled)
                put("shortsEnabled", lCfg.shortsEnabled)
                put("minSweepTicks", lCfg.minSweepTicks)
                put("tickSize", lCfg.tickSize)
                put("entryMode", lCfg.entryMode)
                put("rewardRisk", lCfg.rewardRisk)
                put("pendingExpiry", lCfg.pendingExpiry)
                put("orderQuantity", lCfg.orderQuantity)
                put("moveStopToBreakEven", lCfg.moveStopToBreakEven)
                put("breakEvenTriggerR", lCfg.breakEvenTriggerR)
                put("enableTrailingStop", lCfg.enableTrailingStop)
                put("trailStartR", lCfg.trailStartR)
                put("trailingDistance", lCfg.trailingDistance)
                put("useTrendFilter", lCfg.useTrendFilter)
                put("trendTimeframeMinutes", lCfg.trendTimeframeMinutes)
                put("trendEmaLength", lCfg.trendEmaLength)
                put("spreadPoints", lCfg.spreadPoints)
                put("sessionFilter", lCfg.sessionFilter)
                put("dailyMaxLosses", lCfg.dailyMaxLosses)
            })
        }
        viewModelScope.launch {
            val res = metaApiClient.updateAutoConfig(
                cfg = st.mt5Config,
                armed = armed,
                dryRun = dryRun,
                riskUsd = 100.0,
                triggerSync = true,
                strategySpec = specJson
            )
            if (res.isSuccess) {
                kotlinx.coroutines.delay(1200L)
                val autoSt = metaApiClient.fetchAutoStatus(st.mt5Config)
                _uiState.update {
                    it.copy(
                        mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                        liquiditySweepConfig = lCfg,
                        snackbarMessage = "Pushed '$runnerName' (qty=${lCfg.orderQuantity}) to MT5 (${if (dryRun) "DRY" else "LIVE"})"
                    )
                }
            } else {
                _uiState.update { it.copy(snackbarMessage = "Push failed: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun openCandidateInPineEditor(candidate: OptimizerCandidate) {
        val cfg = FourZoneConfig(
            name = candidate.name,
            riskUsdt = _uiState.value.fourZoneMatrixConfig.riskUsdt,
            bufferPoints = candidate.buffer,
            zones = candidate.zones.ifEmpty { FourZoneConfig.p05Zones() }
        )
        val generatedPine = StrategySimulator.generatePineV6(cfg)
        _uiState.update {
            it.copy(
                editorConfig = cfg,
                savedPineCode = generatedPine,
                destination = WorkspaceDestination.STRATEGY_TESTER,
                snackbarMessage = "Loaded '${candidate.name}' into Pine Editor"
            )
        }
    }

    fun applyOptimizerCandidate(candidate: OptimizerCandidate, destination: WorkspaceDestination = WorkspaceDestination.MARKET) {
        val candles = _uiState.value.hourlyCandles
        if (candles.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Load candle archive first") }
            return
        }
        val mCfg = _uiState.value.fourZoneMatrixConfig
        val cfg = FourZoneConfig(
            name = candidate.name,
            riskUsdt = mCfg.riskUsdt,
            bufferPoints = candidate.buffer,
            zones = candidate.zones.ifEmpty { FourZoneConfig.p05Zones() },
            minTokyoRangePct = mCfg.minTokyoRangePct,
            maxGapTokyoRatio = mCfg.maxGapTokyoRatio,
            maxGapRangePct = mCfg.maxGapRangePct,
            useTokyoFib = mCfg.useTokyoFib
        )
        val generatedPine = StrategySimulator.generatePineV6(cfg)
        viewModelScope.launch {
            val payload = withContext(Dispatchers.Default) {
                StrategySimulator.runFourZone(
                    candles = candles,
                    config = cfg,
                    commissionPercent = mCfg.commissionPercent,
                    spreadPoints = mCfg.spreadPoints
                )
            }
            val (positions, openCnt) = TradeAccounting.groupPositions(payload.rawLegs)
            val activeZones = cfg.zones.filter { it.enabled }.map { it.zone }.toSet().ifEmpty { setOf("A", "B", "C", "D") }
            val stats = TradeAccounting.computeStats(positions, includedZones = activeZones, openPositions = openCnt)
            val overlay = ChartScriptAttachment(
                id = "opt_${candidate.rank}_${candidate.name.hashCode()}",
                name = candidate.name,
                subtitle = "Four-Zone Optimizer • ${stats.closedPositions} trades",
                kind = "strategy",
                pineCode = generatedPine,
                visible = true,
                showStats = true,
                showBoxes = true,
                positions = positions,
                openLegs = payload.rawLegs.filter { leg -> !leg.isClosed },
                boxes = payload.boxes,
                plans = payload.plans,
                stats = stats
            )
            _uiState.update {
                val keptIndicators = it.chartScripts.filter { s -> s.kind == "indicator" }
                it.copy(
                    activeRunLabel = candidate.name,
                    activeScriptSha256 = payload.scriptSha256,
                    includedZones = activeZones,
                    boxes = payload.boxes,
                    plans = payload.plans,
                    allPositions = positions,
                    openLegs = payload.rawLegs.filter { leg -> !leg.isClosed },
                    openPositionsCount = openCnt,
                    brokerEngineDrawdown = null,
                    stats = stats,
                    savedPineCode = generatedPine,
                    editorConfig = cfg,
                    chartScripts = listOf(overlay) + keptIndicators,
                    destination = destination,
                    snackbarMessage = "Applied '${candidate.name}' (${stats.closedPositions} trades)"
                )
            }
        }
    }

    fun saveOptimizerCandidate(candidate: OptimizerCandidate) {
        val mCfg = _uiState.value.fourZoneMatrixConfig
        val cfg = FourZoneConfig(
            name = candidate.name,
            riskUsdt = mCfg.riskUsdt,
            bufferPoints = candidate.buffer,
            zones = candidate.zones.ifEmpty { FourZoneConfig.p05Zones() },
            minTokyoRangePct = mCfg.minTokyoRangePct,
            maxGapTokyoRatio = mCfg.maxGapTokyoRatio,
            maxGapRangePct = mCfg.maxGapRangePct,
            useTokyoFib = mCfg.useTokyoFib
        )
        val generatedPine = StrategySimulator.generatePineV6(cfg)
        val id = "fz_${candidate.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
        val summary = "Net $${"%.0f".format(candidate.all.pnl)} • PF ${"%.2f".format(candidate.all.pf)} • WR ${"%.1f".format(candidate.all.winRate)}% • DD $${"%.0f".format(candidate.all.dd)}"
        saveMatrixPresetToLibrary(candidate.name, id, false, summary, generatedPine)
        addCustomPineScript(candidate.name, "Four-Zone", generatedPine, summary)
    }

    fun openSavedOptimizerPreset(preset: SavedMatrixPreset) {
        val parsed = PineInputParser.parsePineInputs(preset.pineCode)
        _uiState.update {
            it.copy(
                savedPineCode = preset.pineCode,
                parsedPineInputs = parsed,
                pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                destination = WorkspaceDestination.STRATEGY_TESTER,
                snackbarMessage = "Loaded '${preset.name}' into Strategy & Pine Editor"
            )
        }
    }

    // --- Research Lab Actions ---

    fun updateResearchConfig(transform: (FourZoneConfig) -> FourZoneConfig) {
        _uiState.update { it.copy(researchConfig = transform(it.researchConfig)) }
    }

    fun resetResearchConfig() {
        _uiState.update {
            it.copy(researchConfig = FourZoneConfig(name = "Custom Research Variant"))
        }
    }

    fun runResearchSimulation() {
        researchRunJob?.cancel()
        val cfg = _uiState.value.researchConfig
        researchRunJob = viewModelScope.launch {
            _uiState.update { it.copy(isRunningResearch = true, researchProgress = 0.05f) }
            runCatching {
                val candles = _uiState.value.hourlyCandles
                val payload = withContext(Dispatchers.Default) {
                    StrategySimulator.runFourZone(candles, cfg) { p ->
                        _uiState.update { it.copy(researchProgress = p) }
                    }
                }
                val (positions, openCnt) = withContext(Dispatchers.Default) {
                    TradeAccounting.groupPositions(payload.rawLegs)
                }
                val stats = withContext(Dispatchers.Default) {
                    TradeAccounting.computeStats(positions, openPositions = openCnt)
                }

                var p05Stats = _uiState.value.baselineP05Stats
                var beOffStats = _uiState.value.baselineBeOffStats
                if (p05Stats == null || beOffStats == null) {
                    val p05Payload = withContext(Dispatchers.Default) {
                        StrategySimulator.runFourZone(candles, FourZoneConfig(name = "P05", zones = FourZoneConfig.p05Zones()))
                    }
                    val (p05Pos, p05Open) = TradeAccounting.groupPositions(p05Payload.rawLegs)
                    p05Stats = TradeAccounting.computeStats(p05Pos, openPositions = p05Open)

                    val beOffCfg = FourZoneConfig(
                        name = "BE Off",
                        zones = FourZoneConfig.p05Zones().map { it.copy(breakEvenR = 0.0) }
                    )
                    val beOffPayload = withContext(Dispatchers.Default) {
                        StrategySimulator.runFourZone(candles, beOffCfg)
                    }
                    val (bePos, beOpen) = TradeAccounting.groupPositions(beOffPayload.rawLegs)
                    beOffStats = TradeAccounting.computeStats(bePos, openPositions = beOpen)
                }

                _uiState.update {
                    it.copy(
                        isRunningResearch = false,
                        researchProgress = 1f,
                        researchPayload = payload,
                        researchStats = stats,
                        baselineP05Stats = p05Stats,
                        baselineBeOffStats = beOffStats,
                        snackbarMessage = "Research run complete (${stats.closedPositions} trades)"
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isRunningResearch = false) }
            }
        }
    }

    fun cancelResearchRun() {
        researchRunJob?.cancel()
        _uiState.update { it.copy(isRunningResearch = false) }
    }

    fun runResearchHeatmap() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningHeatmap = true) }
            runCatching {
                val hm = withContext(Dispatchers.Default) {
                    StrategySimulator.generateStabilityHeatmap(_uiState.value.hourlyCandles, _uiState.value.researchConfig)
                }
                _uiState.update { it.copy(isRunningHeatmap = false, heatmapData = hm) }
            }.onFailure {
                _uiState.update { it.copy(isRunningHeatmap = false) }
            }
        }
    }

    fun openResearchVariantOnMarket() {
        val payload = _uiState.value.researchPayload ?: return
        val stats = _uiState.value.researchStats ?: return
        val (positions, openCnt) = TradeAccounting.groupPositions(payload.rawLegs)
        val pine = StrategySimulator.generatePineV6(_uiState.value.researchConfig)
        _uiState.update {
            it.copy(
                activeRunLabel = "Research: ${payload.label}",
                activeScriptSha256 = payload.scriptSha256,
                boxes = payload.boxes,
                plans = payload.plans,
                allPositions = positions,
                openLegs = payload.rawLegs.filter { leg -> !leg.isClosed },
                openPositionsCount = openCnt,
                brokerEngineDrawdown = null,
                stats = stats,
                savedPineCode = pine,
                editorConfig = it.researchConfig,
                destination = WorkspaceDestination.MARKET,
                snackbarMessage = "Applied '${payload.label}' to Market chart"
            )
        }
    }

    // --- No-Wick Matrix Actions ---

    fun updateNoWickConfig(transform: (NoWickSearchConfig) -> NoWickSearchConfig) {
        _uiState.update { it.copy(noWickSearchConfig = transform(it.noWickSearchConfig)) }
    }

    fun selectMatrixScript(opt: com.btcusdt.lab.model.MatrixScriptOption) {
        _uiState.update { it.copy(selectedMatrixScript = opt, lastMatrixCacheHit = false) }
    }

    fun runUnifiedMatrix(forceRerun: Boolean = false) {
        when (_uiState.value.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> runNoWickMatrixSweep(forceRerun)
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> runFourZoneMatrix(forceRerun)
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> runSweepMatrix(forceRerun)
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> runLiquiditySweepMatrix(forceRerun)
        }
    }

    fun cancelUnifiedMatrix() {
        when (_uiState.value.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> cancelNoWickMatrixSweep()
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> cancelFourZoneMatrix()
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> cancelSweepMatrix()
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> cancelLiquiditySweepMatrix()
        }
    }

    fun loadMatrixLogEntry(entry: com.btcusdt.lab.model.MatrixRunLogEntry) {
        viewModelScope.launch {
            val opt = entry.scriptKind
            when (opt) {
                com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadNoWickRun(entry.signature) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                selectedMatrixScript = opt,
                                noWickCandidates = cached,
                                lastMatrixCacheHit = true,
                                matrixStatusMessage = "Loaded ${cached.size} logged No-Wick variants",
                                snackbarMessage = "Loaded ${cached.size} variants from Run Log"
                            )
                        }
                    }
                }
                com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadFibRun(entry.signature) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                selectedMatrixScript = opt,
                                fourZoneLiveCandidates = cached,
                                selectedOptimizerIndex = 0,
                                lastMatrixCacheHit = true,
                                fourZoneMatrixStatus = "Loaded ${cached.size} logged Fib presets",
                                snackbarMessage = "Loaded ${cached.size} Fib presets from Run Log"
                            )
                        }
                    }
                }
                com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadSweepRun(entry.signature) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                selectedMatrixScript = opt,
                                sweepMatrixResults = cached,
                                lastMatrixCacheHit = true,
                                sweepMatrixStatus = "Loaded ${cached.size} logged EMA Sweep presets",
                                snackbarMessage = "Loaded ${cached.size} EMA Sweep presets from Run Log"
                            )
                        }
                    }
                }
                com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadLiquiditySweepRun(entry.signature) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                selectedMatrixScript = opt,
                                liquiditySweepResults = cached,
                                lastMatrixCacheHit = true,
                                liquiditySweepStatus = "Loaded ${cached.size} logged Liquidity Sweep presets",
                                snackbarMessage = "Loaded ${cached.size} Liquidity Sweep presets from Run Log"
                            )
                        }
                    }
                }
            }
        }
    }

    fun deleteMatrixLogEntry(signature: String) {
        viewModelScope.launch {
            val logs = withContext(Dispatchers.IO) { matrixRunCache.deleteRun(signature) }
            _uiState.update { it.copy(matrixRunLogs = logs, snackbarMessage = "Removed run from log") }
        }
    }

    fun runNoWickMatrixSweep(forceRerun: Boolean = false) {
        matrixRunJob?.cancel()
        val stateSnap0 = _uiState.value
        val cfg = stateSnap0.noWickSearchConfig
        val sym0 = stateSnap0.activeSymbol.symbol
        val archiveEndMs0 = stateSnap0.hourlyCandles.lastOrNull()?.openTimeMs ?: 0L
        val sig = com.btcusdt.lab.data.MatrixRunCache.signatureNoWick(sym0, archiveEndMs0, cfg)
        val estCount = minOf(cfg.theoreticalCombinations(), cfg.budget.coerceIn(1, 50_000).toLong()).toInt().coerceAtLeast(1)
        matrixRunJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunningMatrix = true,
                    matrixProgress = 0.02f,
                    matrixStatusMessage = "Checking cache / preparing $estCount variants…"
                )
            }
            runCatching {
                if (!forceRerun) {
                    val cached = withContext(Dispatchers.IO) { matrixRunCache.loadNoWickRun(sig) }
                    if (cached != null) {
                        _uiState.update {
                            it.copy(
                                isRunningMatrix = false,
                                matrixProgress = 1f,
                                noWickCandidates = cached,
                                lastMatrixCacheHit = true,
                                matrixStatusMessage = "Cache hit: loaded ${cached.size} No-Wick variants immediately",
                                snackbarMessage = "Cache hit! Loaded ${cached.size} No-Wick variants"
                            )
                        }
                        return@launch
                    }
                }
                val t0 = System.currentTimeMillis()
                val stateSnap = _uiState.value
                val sym = stateSnap.activeSymbol
                _uiState.update {
                    it.copy(
                        matrixStatusMessage = if (sym == MarketSymbol.XAUUSD) {
                            "Loading FundingPips XAUUSD 5-year M1 archive…"
                        } else {
                            "Loading FundingPips ${sym.mt5Symbol} 5-year M1 archive…"
                        }
                    )
                }
                val minuteArchive = ensurePackedMinuteForSymbol(sym) { msg ->
                    _uiState.update { it.copy(matrixStatusMessage = msg) }
                }
                val effectiveHourly = ensureHourlyForSymbol(sym, minuteArchive)
                val barsByStep = emptyMap<Int, List<Candle>>()

                val firstMsSpan = minuteArchive?.firstMs?.takeIf { it > 0L }
                    ?: barsByStep[5]?.firstOrNull()?.openTimeMs
                    ?: effectiveHourly.firstOrNull()?.openTimeMs
                val lastMsSpan = minuteArchive?.lastMs?.takeIf { it > 0L }
                    ?: barsByStep[5]?.lastOrNull()?.openTimeMs
                    ?: effectiveHourly.lastOrNull()?.openTimeMs
                val firstDate = firstMsSpan?.let {
                    RepoDataLoader.formatTimestamp(it, stateSnap.timezoneMode).take(10)
                } ?: "—"
                val lastDate = lastMsSpan?.let {
                    RepoDataLoader.formatTimestamp(it, stateSnap.timezoneMode).take(10)
                } ?: "—"
                val dataSummary = when {
                    minuteArchive != null && minuteArchive.size >= 40 -> "${sym.symbol} %,d 1M bars".format(minuteArchive.size)
                    archive3mCache.isNotEmpty() || archive5mCache.isNotEmpty() -> buildString {
                        if (archive3mCache.isNotEmpty()) append("${archive3mCache.size / 1000}k 3m + ")
                        if (archive5mCache.isNotEmpty()) append("${archive5mCache.size / 1000}k 5m")
                    }
                    else -> "${effectiveHourly.size} 1H"
                }
                _uiState.update { st ->
                    val updatedDisp = if (st.activeSymbol == MarketSymbol.BTCUSDT && !st.activeTimeframe.isLiveIntraday) {
                        buildDisplayCandlesFor(effectiveHourly, st.activeTimeframe)
                    } else st.displayCandles
                    st.copy(
                        hourlyCandles = if (sym == MarketSymbol.BTCUSDT) effectiveHourly else st.hourlyCandles,
                        displayCandles = updatedDisp,
                        matrixStatusMessage = "Sweeping $estCount variants on $dataSummary ($firstDate → $lastDate)…"
                    )
                }
                val output = withContext(Dispatchers.Default) {
                    NoWickMatrixEngine.runStagedSweep(
                        candles1H = effectiveHourly,
                        cfg = cfg,
                        barsByStep = barsByStep,
                        minuteArchive = minuteArchive
                    ) { p, msg ->
                        _uiState.update { it.copy(matrixProgress = p, matrixStatusMessage = msg) }
                        LabAlertNotifier.updateSweepProgress(getApplication(), sym.symbol, p, msg)
                    }
                }
                loader.saveMatrixSnapshot(output.candidates, output.stability, output.combined, sym.symbol)
                val logs = withContext(Dispatchers.IO) {
                    matrixRunCache.saveNoWickRun(
                        sig,
                        sym.symbol,
                        output.candidates.size,
                        System.currentTimeMillis() - t0,
                        output.candidates,
                        output.combined
                    )
                }
                val doneSummary = "Completed ${output.candidates.size} variants on $dataSummary ($firstDate → $lastDate) • ${output.combined.size} combined"
                LabAlertNotifier.completeSweepNotification(getApplication(), sym.symbol, doneSummary)
                _uiState.update {
                    it.copy(
                        isRunningMatrix = false,
                        matrixProgress = 1f,
                        noWickCandidates = output.candidates,
                        noWickStability = output.stability,
                        combinedPresets = output.combined,
                        lastMatrixCacheHit = false,
                        matrixRunLogs = logs,
                        matrixStatusMessage = doneSummary,
                        snackbarMessage = "Matrix complete on $dataSummary ($firstDate → $lastDate)"
                    )
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isRunningMatrix = false,
                        matrixStatusMessage = "Error: ${err.message}",
                        snackbarMessage = "Matrix error: ${err.message}"
                    )
                }
            }
        }
    }

    fun cancelNoWickMatrixSweep() {
        matrixRunJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningMatrix = false,
                matrixStatusMessage = "Campaign stopped (${it.noWickCandidates.size} completed)"
            )
        }
    }

    fun toggleForwardPreset(preset: NoWickPresetParams) {
        _uiState.update { st ->
            val exists = st.forwardSelectedPresets.any { it.id == preset.id }
            val next = if (exists) {
                st.forwardSelectedPresets.filterNot { it.id == preset.id }
            } else {
                st.forwardSelectedPresets + preset
            }
            st.copy(
                forwardSelectedPresets = next,
                snackbarMessage = if (exists) "Removed ${preset.id} from Forward Test" else "Finalised ${preset.id} for Forward Test (${next.size})"
            )
        }
    }

    fun addForwardPresets(presets: List<NoWickPresetParams>) {
        if (presets.isEmpty()) return
        _uiState.update { st ->
            val seen = st.forwardSelectedPresets.map { it.id }.toMutableSet()
            val next = st.forwardSelectedPresets.toMutableList()
            for (p in presets) {
                if (seen.add(p.id)) next.add(p)
            }
            st.copy(
                forwardSelectedPresets = next,
                snackbarMessage = "Finalised ${presets.size} preset(s) for Forward Test (${next.size} total)"
            )
        }
    }

    fun setForwardStartDate(dateStr: String) {
        _uiState.update { it.copy(forwardStartDate = dateStr) }
    }

    fun setForwardSingleMode(single: Boolean) {
        _uiState.update { it.copy(forwardSingleMode = single) }
    }

    fun updateMt5Config(transform: (Mt5MetaApiConfig) -> Mt5MetaApiConfig) {
        var shouldRestart = false
        _uiState.update { st ->
            val next = transform(st.mt5Config)
            loader.saveMt5Config(next)
            shouldRestart = next.autoRefreshSec != st.mt5Config.autoRefreshSec ||
                next.useLocalBridge != st.mt5Config.useLocalBridge ||
                next.localBridgeUrl != st.mt5Config.localBridgeUrl
            st.copy(mt5Config = next)
        }
        if (shouldRestart) startMt5AutoPolling()
    }

    private fun startMt5AutoPolling() {
        mt5PollJob?.cancel()
        val cfg = _uiState.value.mt5Config
        val ready = if (cfg.useLocalBridge) cfg.localBridgeUrl.isNotBlank() else (cfg.token.isNotBlank() && cfg.accountId.isNotBlank())
        if (!ready) return
        mt5PollJob = viewModelScope.launch {
            syncMt5Now()
            val intervalSec = _uiState.value.mt5Config.autoRefreshSec
            if (intervalSec > 0) {
                while (true) {
                    kotlinx.coroutines.delay(intervalSec * 1000L)
                    val curCfg = _uiState.value.mt5Config
                    val curReady = if (curCfg.useLocalBridge) curCfg.localBridgeUrl.isNotBlank() else (curCfg.token.isNotBlank() && curCfg.accountId.isNotBlank())
                    if (!curReady || curCfg.autoRefreshSec <= 0) break
                    syncMt5Now()
                }
            }
        }
    }

    fun syncMt5Now() {
        var cfg = _uiState.value.mt5Config
        if (_uiState.value.isSyncingMt5) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingMt5 = true, mt5OrderStatus = null) }
            var snap = metaApiClient.fetchSnapshot(cfg)
            if (cfg.useLocalBridge && snap.error != null && cfg.ntfyTopic.isNotBlank()) {
                val discovered = metaApiClient.discoverLatestTunnelUrl(cfg.ntfyTopic)
                if (!discovered.isNullOrBlank() && discovered != cfg.localBridgeUrl.trim().trimEnd('/')) {
                    cfg = cfg.copy(localBridgeUrl = discovered)
                    updateMt5Config { it.copy(localBridgeUrl = discovered) }
                    snap = metaApiClient.fetchSnapshot(cfg)
                }
            }
            val autoSt = metaApiClient.fetchAutoStatus(cfg)
            autoSt?.events?.firstOrNull()?.let { latestEv ->
                val latestKey = "${latestEv.timeIst}_${latestEv.kind}_${latestEv.message}"
                if (lastAlertedAutoEventKey != null && lastAlertedAutoEventKey != latestKey &&
                    latestEv.kind in PriceTouchNotifier.ALERTABLE_AUTO_KINDS
                ) {
                    LabAlertNotifier.triggerTradeFeedback(getApplication(), latestEv.kind)
                }
                lastAlertedAutoEventKey = latestKey
            }
            autoSt?.let {
                com.btcusdt.lab.alerts.TokyoBackgroundScheduler.updateActiveRunnerTypesCache(getApplication(), it.runners)
                PriceTouchNotifier.notifyAutoEvents(
                    getApplication(),
                    it.events,
                    it.runners.filter { r -> r.enabled }.map { r -> r.strategyType }.toSet()
                )
            }
            PriceTouchNotifier.checkMt5Milestones(getApplication(), snap)
            val stNow = _uiState.value
            val feedBar = stNow.displayCandles.lastOrNull() ?: stNow.hourlyCandles.lastOrNull()
            val updatedBasis = if (snap.quoteBid != null && snap.quoteAsk != null && feedBar != null) {
                val next = com.btcusdt.lab.engine.BrokerBasisCalibrator.recordSample(
                    current = stNow.brokerBasis.copy(symbol = stNow.activeSymbol.symbol),
                    bid = snap.quoteBid,
                    ask = snap.quoteAsk,
                    feedClose = feedBar.close,
                    nowMs = System.currentTimeMillis(),
                    lastFeedCandleMs = feedBar.openTimeMs + 60_000L
                )
                loader.saveBrokerBasisState(next)
                next
            } else stNow.brokerBasis
            val resolvedShadows = resolveShadowInterventionsInternal(stNow.shadowInterventions, snap, stNow.hourlyCandles)
            val liveSymbol = stNow.activeSymbol
            val liveBar = if (!stNow.replayState.active) {
                metaApiClient.fetchBridgeLiveBar(cfg, liveSymbol.mt5Symbol).getOrNull()
            } else null
            val liveAlertPx = liveBar?.close ?: snap.quoteBid ?: stNow.lastSyncedPrice
            val alertsSyncKey = stNow.priceAlerts.joinToString(";") { "${it.id}:${it.symbol}:${it.price}" }
            if (cfg.useLocalBridge && alertsSyncKey != lastSyncedAlertsKey && stNow.priceAlerts.isNotEmpty()) {
                val pushRes = metaApiClient.pushPriceAlertsToBridge(cfg, stNow.priceAlerts)
                if (pushRes.isSuccess) lastSyncedAlertsKey = alertsSyncKey
            }
            val triggeredCustom = if (liveAlertPx != null && liveAlertPx > 0.0 && stNow.priceAlerts.isNotEmpty()) {
                PriceTouchNotifier.checkCustomPriceAlerts(
                    context = getApplication(),
                    symbol = liveSymbol.symbol,
                    currentPrice = liveAlertPx,
                    alerts = stNow.priceAlerts,
                    barLow = liveBar?.low,
                    barHigh = liveBar?.high
                )
            } else emptyList()
            if (liveAlertPx != null && liveAlertPx > 0.0) {
                PriceTouchNotifier.checkPriceCrosses(
                    context = getApplication(),
                    currentPrice = liveAlertPx,
                    drawings = stNow.userDrawings,
                    tokyoSnapshot = stNow.tokyoSnapshot,
                    tokyoAlertsEnabled = stNow.tokyoConfig.enabled &&
                        com.btcusdt.lab.alerts.TokyoBackgroundScheduler.isRunnerTypeActiveInCache(getApplication(), "FOUR_ZONE")
                )
            }
            val remainingCustomAlerts = if (triggeredCustom.isNotEmpty()) {
                val trigIds = triggeredCustom.map { it.id }.toSet()
                val next = stNow.priceAlerts.filterNot { it.id in trigIds }
                loader.savePriceAlerts(liveSymbol.symbol, next)
                lastSyncedAlertsKey = next.joinToString(";") { "${it.id}:${it.symbol}:${it.price}" }
                metaApiClient.pushPriceAlertsToBridge(cfg, next)
                next
            } else stNow.priceAlerts
            val minuteRolled = liveBar != null && liveBar.openTimeMs > lastLiveBarMinuteMs
            if (liveBar != null) lastLiveBarMinuteMs = maxOf(lastLiveBarMinuteMs, liveBar.openTimeMs)
            val needBackfillGap = liveBar != null && stNow.activeSymbol == liveSymbol && !stNow.replayState.active &&
                stNow.displayCandles.lastOrNull()?.let { liveBar.openTimeMs - it.openTimeMs > 90 * 60_000L } == true
            val shouldSyncCompleted = !stNow.replayState.active && !stNow.isLiveSyncing && (
                minuteRolled || needBackfillGap ||
                    (snap.account != null && snap.error == null && System.currentTimeMillis() - lastSyncedBridgeTailAtMs >= 20_000L)
                )
            _uiState.update {
                val nextDisplay = if (liveBar != null && it.activeSymbol == liveSymbol && !it.replayState.active) {
                    val bucketMs = maxOf(1, it.activeTimeframe.minutes) * 60_000L
                    val bucket = (liveBar.openTimeMs / bucketMs) * bucketMs
                    val last = it.displayCandles.lastOrNull()
                    when {
                        last == null -> it.displayCandles + liveBar.copy(openTimeMs = bucket)
                        bucket > last.openTimeMs && (bucket - last.openTimeMs <= 90 * 60_000L) -> it.displayCandles + liveBar.copy(openTimeMs = bucket)
                        bucket == last.openTimeMs -> it.displayCandles.dropLast(1) + last.copy(
                            high = maxOf(last.high, liveBar.high), low = minOf(last.low, liveBar.low),
                            close = liveBar.close, isPartial = true
                        )
                        else -> it.displayCandles
                    }
                } else it.displayCandles
                it.copy(
                    isSyncingMt5 = false,
                    mt5Snapshot = snap,
                    mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                    brokerBasis = updatedBasis,
                    shadowInterventions = resolvedShadows,
                    priceAlerts = if (triggeredCustom.isNotEmpty()) remainingCustomAlerts else it.priceAlerts,
                    displayCandles = nextDisplay,
                    wsConnected = liveBar != null,
                    wsStatusText = if (liveBar != null) "MT5 live candle" else "MT5 live candle unavailable",
                    lastSyncedPrice = liveBar?.close ?: it.lastSyncedPrice
                )
            }
            if (shouldSyncCompleted && liveSyncJob?.isActive != true) {
                syncDukascopyMarket(liveSymbol, silent = true)
            }
        }
    }

    fun updateMt5AutoConfig(
        armed: Boolean? = null,
        dryRun: Boolean? = null,
        riskUsd: Double? = null,
        triggerSync: Boolean = false,
        stopToday: Boolean? = null
    ) {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            val res = metaApiClient.updateAutoConfig(cfg, armed, dryRun, riskUsd, triggerSync, stopToday = stopToday)
            if (res.isSuccess) {
                if (triggerSync) kotlinx.coroutines.delay(1500L)
                val autoSt = metaApiClient.fetchAutoStatus(cfg)
                val snap = metaApiClient.fetchSnapshot(cfg, historyDays = 2)
                _uiState.update {
                    it.copy(
                        mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                        mt5Snapshot = if (snap.error == null || snap.account != null) snap else it.mt5Snapshot,
                        snackbarMessage = when (stopToday) {
                            true -> "Trading stopped for today (resumes 00:00 IST tomorrow)"
                            false -> "Trading automation resumed"
                            else -> if (armed == false) "Trading automation paused" else if (armed == true) "Trading automation armed" else it.snackbarMessage
                        }
                    )
                }
            } else {
                _uiState.update { it.copy(snackbarMessage = "Auto-Trader update failed: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun toggleAutoRunner(id: String, enabled: Boolean? = null, dryRun: Boolean? = null, remove: Boolean = false, riskUsd: Double? = null) {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            val toggleObj = if (!remove) org.json.JSONObject().apply {
                put("id", id)
                if (enabled != null) put("enabled", enabled)
                if (dryRun != null) put("dryRun", dryRun)
                if (riskUsd != null) put("riskUsd", riskUsd)
            } else null
            val res = metaApiClient.updateAutoConfig(
                cfg = cfg,
                triggerSync = true,
                toggleRunner = toggleObj,
                removeRunnerId = if (remove) id else null
            )
            if (res.isSuccess) {
                kotlinx.coroutines.delay(900L)
                val autoSt = metaApiClient.fetchAutoStatus(cfg)
                _uiState.update { it.copy(mt5AutoStatus = autoSt ?: it.mt5AutoStatus) }
            } else {
                _uiState.update { it.copy(snackbarMessage = "Runner update failed: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun pushActiveStrategyToAutoTrader(riskUsd: Double, dryRun: Boolean, armed: Boolean) {
        val st = _uiState.value
        val cfg = st.mt5Config
        val activeFiveEma = st.chartScripts.firstOrNull {
            it.visible && (it.id.startsWith("five_ema_") || com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null)
        }
        if (activeFiveEma != null || st.activeRunLabel.startsWith("5 EMA")) {
            val decoded = activeFiveEma?.let { com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) }
            val emaSym = decoded?.first ?: st.activeSymbol
            val emaCfg = decoded?.second ?: st.fiveEmaConfig
            val mt5Sym = when (emaSym) {
                MarketSymbol.XAUUSD -> "XAUUSD"
                MarketSymbol.NAS100 -> "NAS100"
                MarketSymbol.US500 -> "US500"
                MarketSymbol.XAGUSD -> "XAGUSD"
                else -> "BTCUSD"
            }
            val mergedExclHours = (st.excludedHours + st.perfExcludedHours.flatMap { listOf(it, (it + 1) % 24) }).distinct().sorted()
            val mergedExclDays = (st.perfExcludedWeekdays + (if (st.excludeWeekends || emaCfg.weekdaysOnly) setOf("Sat", "Sun") else emptySet())).distinct().sorted()
            val runnerName = st.activeRunLabel.ifBlank { "5 EMA ${emaSym.symbol} ${emaCfg.shortTimeframeMinutes}/${emaCfg.buyTimeframeMinutes}m ${emaCfg.rewardRisk}R" }
            val specJson = org.json.JSONObject().apply {
                put("id", "five_ema_live")
                put("name", runnerName)
                put("strategyType", "FIVE_EMA")
                put("symbol", mt5Sym)
                put("marketSymbol", emaSym.symbol)
                put("weekdaysOnly", emaCfg.weekdaysOnly || st.excludeWeekends)
                put("excludedHours", org.json.JSONArray(mergedExclHours))
                put("excludedWeekdays", org.json.JSONArray(mergedExclDays))
                put("skipNewsDays", st.perfSkipNewsDays)
                put("directionFilter", st.perfDirectionFilter)
                put("inputs", org.json.JSONObject().apply {
                    put("emaLength", emaCfg.emaLength)
                    put("shortTimeframeMinutes", emaCfg.shortTimeframeMinutes)
                    put("buyTimeframeMinutes", emaCfg.buyTimeframeMinutes)
                    put("longsEnabled", emaCfg.longsEnabled)
                    put("shortsEnabled", emaCfg.shortsEnabled)
                    put("rewardRisk", emaCfg.rewardRisk)
                    put("pendingExpiry", emaCfg.pendingExpiry)
                    put("dailyMaxEntries", emaCfg.dailyMaxEntries)
                    put("sessionFilter", emaCfg.sessionFilter)
                    put("spreadPoints", emaCfg.spreadPoints)
                    put("minAtrMult", emaCfg.minAtrMult)
                    put("maxAtrMult", emaCfg.maxAtrMult)
                    put("minBodyPct", emaCfg.minBodyPct)
                    put("dailyMaxLosses", emaCfg.dailyMaxLosses)
                    put("maxSpreadPctOfRisk", emaCfg.maxSpreadPctOfRisk)
                    put("minEmaGapAtr", emaCfg.minEmaGapAtr)
                    put("minVolMult", emaCfg.minVolMult)
                    put("useHtfTrend", emaCfg.useHtfTrend)
                    put("htfTimeframeMinutes", emaCfg.htfTimeframeMinutes)
                    put("htfEmaLength", emaCfg.htfEmaLength)
                    put("moveStopToBreakEven", emaCfg.moveStopToBreakEven)
                    put("breakEvenTriggerR", emaCfg.breakEvenTriggerR)
                    put("enableTrailingStop", emaCfg.enableTrailingStop)
                    put("trailStartR", emaCfg.trailStartR)
                    put("trailingDistance", emaCfg.trailingDistance)
                    put("slCushionR", st.perfSlCushionR)
                    put("tpTrimR", st.perfTpTrimR)
                    put("beOverrideMode", st.beOverrideMode)
                    put("beLockTriggerR", st.beLockTriggerR)
                    put("beLockProfitR", st.beLockProfitR)
                })
            }
            val specsArr = org.json.JSONArray().put(specJson)
            viewModelScope.launch {
                val res = metaApiClient.updateAutoConfig(
                    cfg = cfg,
                    armed = armed,
                    dryRun = dryRun,
                    riskUsd = riskUsd,
                    triggerSync = true,
                    strategySpec = specJson,
                    strategySpecs = specsArr
                )
                if (res.isSuccess) {
                    kotlinx.coroutines.delay(1200L)
                    val autoSt = metaApiClient.fetchAutoStatus(cfg)
                    _uiState.update {
                        it.copy(
                            mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                            snackbarMessage = "Pushed '$runnerName' (FIVE_EMA on $mt5Sym) to MT5 (${if (dryRun) "DRY" else "LIVE"})",
                            peakEndSummary = com.btcusdt.lab.model.PeakEndSummary(
                                title = if (dryRun) "Runner Pushed (Dry-Run)" else "Live Strategy Armed",
                                headlineMetric = "$mt5Sym • Risk \$${"%.0f".format(riskUsd)}",
                                badgeText = if (dryRun) "DRY-RUN" else "LIVE MT5",
                                summaryLine = "Runner '$runnerName' synced to MT5 bridge with exact pre-trade trigger rules and BE lock settings.",
                                disciplineNote = "Strict trigger-close rules enforced — zero mid-bar lookahead or manual override drift.",
                                nextActionLabel = "Open MT5 Live",
                                nextDestination = WorkspaceDestination.MT5_LIVE,
                                isPositive = true
                            )
                        )
                    }
                } else {
                    _uiState.update { it.copy(snackbarMessage = "Push failed: ${res.exceptionOrNull()?.message}") }
                }
            }
            return
        }
        val activeLiqSweep = st.chartScripts.firstOrNull {
            it.visible && (it.id.startsWith("liq_sweep_") || it.id.startsWith("asset_Liquidity-Sweep") || com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(it.pineCode) != null)
        }
        if (activeLiqSweep != null || st.activeRunLabel.startsWith("Liq Sweep")) {
            val decoded = activeLiqSweep?.let { com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(it.pineCode) }
            val lsSym = decoded?.first ?: st.activeSymbol
            val lsCfg = decoded?.second ?: st.liquiditySweepConfig
            val mt5Sym = when (lsSym) {
                MarketSymbol.XAUUSD -> "XAUUSD"
                MarketSymbol.NAS100 -> "NAS100"
                else -> "BTCUSD"
            }
            val runnerName = "LiqSweep ${lsSym.symbol} ${lsCfg.timeframeMinutes}m"
            val specJson = org.json.JSONObject().apply {
                put("name", runnerName)
                put("strategyType", "LIQUIDITY_SWEEP")
                put("symbol", mt5Sym)
                put("marketSymbol", lsSym.symbol)
                put("weekdaysOnly", lsCfg.weekdaysOnly || lsSym != MarketSymbol.BTCUSDT)
                put("inputs", org.json.JSONObject().apply {
                    put("timeframeMinutes", lsCfg.timeframeMinutes)
                    put("strictInside", lsCfg.strictInside)
                    put("longsEnabled", lsCfg.longsEnabled)
                    put("shortsEnabled", lsCfg.shortsEnabled)
                    put("minSweepTicks", lsCfg.minSweepTicks)
                    put("tickSize", lsCfg.tickSize)
                    put("entryMode", lsCfg.entryMode)
                    put("rewardRisk", lsCfg.rewardRisk)
                    put("pendingExpiry", lsCfg.pendingExpiry)
                    put("orderQuantity", lsCfg.orderQuantity)
                    put("sizingMode", lsCfg.sizingMode)
                    put("riskPerTrade", lsCfg.riskPerTrade)
                    put("moveStopToBreakEven", lsCfg.moveStopToBreakEven)
                    put("breakEvenTriggerR", lsCfg.breakEvenTriggerR)
                    put("enableTrailingStop", lsCfg.enableTrailingStop)
                    put("trailStartR", lsCfg.trailStartR)
                    put("trailingDistance", lsCfg.trailingDistance)
                    put("useTrendFilter", lsCfg.useTrendFilter)
                    put("trendTimeframeMinutes", lsCfg.trendTimeframeMinutes)
                    put("trendEmaLength", lsCfg.trendEmaLength)
                })
            }
            viewModelScope.launch {
                val res = metaApiClient.updateAutoConfig(
                    cfg = cfg,
                    armed = armed,
                    dryRun = dryRun,
                    riskUsd = riskUsd,
                    triggerSync = true,
                    strategySpec = specJson
                )
                if (res.isSuccess) {
                    kotlinx.coroutines.delay(1200L)
                    val autoSt = metaApiClient.fetchAutoStatus(cfg)
                    _uiState.update {
                        it.copy(
                            mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                            snackbarMessage = "Pushed '$runnerName' (LIQUIDITY_SWEEP on $mt5Sym) to MT5 (${if (dryRun) "DRY" else "LIVE"})"
                        )
                    }
                } else {
                    _uiState.update { it.copy(snackbarMessage = "Push failed: ${res.exceptionOrNull()?.message}") }
                }
            }
            return
        }
        val customScript = st.activeCustomScriptId?.let { id -> st.customPineScripts.firstOrNull { it.id == id } }
        val isNoWick = st.isCustomMatrixApplied || (customScript?.kind?.contains("no_wick", ignoreCase = true) == true)
        val stratName = st.activeRunLabel.ifBlank { st.editorConfig.name }

        fun buildSpecForScript(
            name: String,
            isNw: Boolean,
            code: String,
            inputsMap: Map<String, String>
        ): org.json.JSONObject = org.json.JSONObject().apply {
            put("name", name)
            put("strategyType", if (isNw) "NO_WICK" else "FOUR_ZONE")
            put("symbol", when (st.activeSymbol) {
                MarketSymbol.XAUUSD -> "XAUUSD"
                MarketSymbol.NAS100 -> "NAS100"
                else -> "BTCUSD"
            })
            put("marketSymbol", st.activeSymbol.symbol)
            put("bufferPoints", st.editorConfig.bufferPoints)
            put("timezoneMode", st.timezoneMode.name)
            put("hourBucketSize", st.hourBucketSize)
            val mergedExclHours = (st.excludedHours + st.perfExcludedHours.flatMap { listOf(it, (it + 1) % 24) }).distinct().sorted()
            val mergedExclDays = (st.perfExcludedWeekdays + (if (st.excludeWeekends) setOf("Sat", "Sun") else emptySet())).toList()
            put("excludedHours", org.json.JSONArray(mergedExclHours))
            put("excludeWeekends", st.excludeWeekends || ("Sat" in mergedExclDays && "Sun" in mergedExclDays))
            put("excludedWeekdays", org.json.JSONArray(mergedExclDays))
            if (!isNw) {
                val zArr = org.json.JSONArray()
                for (z in st.editorConfig.zones) {
                    val zoneEnabled = z.zone in st.includedZones && z.enabled
                    zArr.put(org.json.JSONObject().apply {
                        put("zone", z.zone)
                        put("isBuy", z.isBuy)
                        put("enabled", zoneEnabled)
                        put("entryRatio", z.entryRatio)
                        put("stopRatio", z.stopRatio)
                        put("targetRatio", z.targetRatio)
                        put("beRatio", z.breakEvenR)
                        put("partialPct", z.partialPercent)
                        put("partialR", z.partialR)
                        put("bufferPoints", st.editorConfig.bufferPoints)
                    })
                }
                put("zoneSpecs", zArr)
            } else {
                val inputsObj = org.json.JSONObject()
                for ((k, v) in inputsMap) inputsObj.put(k, v)
                val matrixParams = NoWickMatrixEngine.parsePresetParamsFromPine(code)
                if (matrixParams.isNotEmpty() && !inputsObj.has("nw_step")) {
                    inputsObj.put("nw_step", matrixParams.first().step.toString())
                }
                if (matrixParams.isNotEmpty()) {
                    put("timeframeMinutes", matrixParams.first().step)
                }
                put("pineInputs", inputsObj)
            }
        }

        val visibleStrats = st.chartScripts.filter { it.kind == "strategy" && it.visible }
        val specsBundle = if (visibleStrats.size > 1) {
            org.json.JSONArray().apply {
                visibleStrats.forEach { sc ->
                    val isNw = sc.isMatrixPreset || NoWickMatrixEngine.parsePresetParamsFromPine(sc.pineCode).isNotEmpty()
                    val inpMap = PineInputParser.parsePineInputs(sc.pineCode).associate { it.variable to it.value }
                    put(buildSpecForScript(sc.name, isNw, sc.pineCode, inpMap))
                }
            }
        } else null

        val specJson = buildSpecForScript(stratName, isNoWick, customScript?.code ?: st.savedPineCode, st.pineInputValues)

        viewModelScope.launch {
            val res = metaApiClient.updateAutoConfig(
                cfg = cfg,
                armed = armed,
                dryRun = dryRun,
                riskUsd = riskUsd,
                triggerSync = true,
                strategySpec = if (specsBundle == null) specJson else null,
                strategySpecs = specsBundle
            )
            if (res.isSuccess) {
                kotlinx.coroutines.delay(1500L)
                val autoSt = metaApiClient.fetchAutoStatus(cfg)
                val pushedLabel = if (specsBundle != null) "${visibleStrats.size} Active Scripts" else "'$stratName'"
                _uiState.update {
                    it.copy(
                        mt5AutoStatus = autoSt ?: it.mt5AutoStatus,
                        snackbarMessage = "Pushed $pushedLabel to Mac Auto-Trader (${if (dryRun) "DRY RUN" else "LIVE"})"
                    )
                }
            } else {
                _uiState.update { it.copy(snackbarMessage = "Push failed: ${res.exceptionOrNull()?.message}") }
            }
        }
    }

    fun placeMt5Order(
        actionType: String,
        symbol: String,
        volume: Double,
        openPrice: Double?,
        sl: Double?,
        tp: Double?,
        comment: String
    ) {
        val cfg = _uiState.value.mt5Config
        if (!cfg.allowTrading) {
            _uiState.update { it.copy(snackbarMessage = "Enable 'Allow Direct Trading' first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMt5Order = true, mt5OrderStatus = null) }
            val res = metaApiClient.placeOrder(cfg, actionType, symbol, volume, openPrice, sl, tp, comment)
            if (res.isSuccess) {
                val snap = metaApiClient.fetchSnapshot(cfg)
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = snap,
                        mt5OrderStatus = "Order executed: $actionType $symbol ($volume lots)",
                        snackbarMessage = "MT5 order sent: $actionType $symbol"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = it.mt5Snapshot.copy(error = res.exceptionOrNull()?.message)
                    )
                }
            }
        }
    }

    fun toggleBrokerBasisOffset(enabled: Boolean) {
        val next = _uiState.value.brokerBasis.copy(applyOffset = enabled)
        loader.saveBrokerBasisState(next)
        _uiState.update {
            it.copy(
                brokerBasis = next,
                snackbarMessage = if (enabled) "Broker offset (${"%+.2f".format(next.medianOffset)}) applied to alerts & tickets" else "Broker offset disabled"
            )
        }
    }

    private fun captureShadowIfNeeded(positionId: String, interventionType: String) {
        val st = _uiState.value
        if (st.shadowInterventions.any { it.id == positionId }) return
        val pos = st.mt5Snapshot.positions.firstOrNull { it.id == positionId } ?: return
        val entryMs = runCatching {
            java.time.LocalDateTime.parse(pos.time, java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss"))
                .toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        }.getOrElse { System.currentTimeMillis() - 60_000L }
        val rec = com.btcusdt.lab.engine.ShadowRulesTracker.capturePreEdit(pos, interventionType, entryMs, System.currentTimeMillis())
        val updated = (st.shadowInterventions + rec).takeLast(500)
        loader.saveShadowInterventions(updated)
        _uiState.update { it.copy(shadowInterventions = updated) }
    }

    private suspend fun resolveShadowInterventionsInternal(
        current: List<ShadowInterventionRecord>,
        snap: Mt5Snapshot,
        hourly: List<Candle>
    ): List<ShadowInterventionRecord> {
        if (current.isEmpty()) return current
        val nowMs = System.currentTimeMillis()
        val m1 = loader.loadFundingPipsTail(_uiState.value.activeSymbol)
        val candles = if (m1.isNotEmpty()) m1 else hourly
        var changed = false
        val updated = current.map { rec ->
            if (rec.actualPnlUsd != null && rec.shadowExitReason != null && rec.shadowExitReason != "STILL_OPEN") {
                rec
            } else {
                val res = com.btcusdt.lab.engine.ShadowRulesTracker.resolveRecord(rec, candles, snap.deals, nowMs)
                if (res != rec) changed = true
                res
            }
        }
        if (changed) loader.saveShadowInterventions(updated)
        return updated
    }

    fun closeMt5Position(positionId: String, volume: Double) {
        captureShadowIfNeeded(positionId, "EARLY_CLOSE")
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMt5Order = true, mt5OrderStatus = null) }
            val res = metaApiClient.closePosition(cfg, positionId, volume)
            if (res.isSuccess) {
                val snap = metaApiClient.fetchSnapshot(cfg)
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = snap,
                        mt5OrderStatus = "Closed position #$positionId",
                        snackbarMessage = "Closed MT5 position #$positionId"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = it.mt5Snapshot.copy(error = res.exceptionOrNull()?.message)
                    )
                }
            }
        }
    }

    fun cancelMt5Order(orderId: String) {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMt5Order = true, mt5OrderStatus = null) }
            val res = metaApiClient.cancelOrder(cfg, orderId)
            if (res.isSuccess) {
                val snap = metaApiClient.fetchSnapshot(cfg)
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = snap,
                        mt5OrderStatus = "Cancelled order #$orderId",
                        snackbarMessage = "Cancelled MT5 order #$orderId"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = it.mt5Snapshot.copy(error = res.exceptionOrNull()?.message)
                    )
                }
            }
        }
    }

    fun modifyMt5Position(positionId: String, sl: Double?, tp: Double?) {
        val prevPos = _uiState.value.mt5Snapshot.positions.firstOrNull { it.id == positionId }
        val kind = if (prevPos != null && sl != null && prevPos.stopLoss != sl) "SL_MOVED" else "TP_MOVED"
        captureShadowIfNeeded(positionId, kind)
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMt5Order = true, mt5OrderStatus = null) }
            val res = metaApiClient.modifyPosition(cfg, positionId, sl, tp)
            if (res.isSuccess) {
                val snap = metaApiClient.fetchSnapshot(cfg)
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = snap,
                        mt5OrderStatus = "Modified position #$positionId",
                        snackbarMessage = "Updated MT5 SL/TP #$positionId"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = it.mt5Snapshot.copy(error = res.exceptionOrNull()?.message),
                        snackbarMessage = "MT5 modify failed: ${res.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun modifyMt5Order(orderId: String, openPrice: Double, sl: Double?, tp: Double?) {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingMt5Order = true, mt5OrderStatus = null) }
            val res = metaApiClient.modifyOrder(cfg, orderId, openPrice, sl, tp)
            if (res.isSuccess) {
                val snap = metaApiClient.fetchSnapshot(cfg)
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = snap,
                        mt5OrderStatus = "Modified order #$orderId",
                        snackbarMessage = "Updated MT5 pending order #$orderId"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isSubmittingMt5Order = false,
                        mt5Snapshot = it.mt5Snapshot.copy(error = res.exceptionOrNull()?.message),
                        snackbarMessage = "MT5 order modify failed: ${res.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun runForwardTest() {
        val st = _uiState.value
        val presets = st.forwardSelectedPresets
        if (presets.isEmpty()) {
            _uiState.update { it.copy(forwardTestError = "Select at least 1 preset to run forward test.") }
            return
        }
        val parsedDate = runCatching { java.time.LocalDate.parse(st.forwardStartDate.trim()) }.getOrNull()
        if (parsedDate == null) {
            _uiState.update { it.copy(forwardTestError = "Invalid start date. Use YYYY-MM-DD (e.g. 2025-11-26).") }
            return
        }
        val istZone = java.time.ZoneId.of("Asia/Kolkata")
        val startMs = parsedDate.atStartOfDay(istZone).toInstant().toEpochMilli()

        viewModelScope.launch {
            _uiState.update { it.copy(isRunningForwardTest = true, forwardTestError = null) }
            runCatching {
                archive3mCache = emptyList()
                archive5mCache = emptyList()
                val sym = st.activeSymbol
                val minuteArch = ensurePackedMinuteForSymbol(sym)
                val hourly = ensureHourlyForSymbol(sym, minuteArch)
                val res = withContext(Dispatchers.Default) {
                    NoWickMatrixEngine.runForwardTest(
                        hourlyCandles = hourly,
                        presets = presets,
                        startMs = startMs,
                        singleMode = st.forwardSingleMode,
                        cfg = st.noWickSearchConfig,
                        minuteArchive = minuteArch
                    )
                }
                _uiState.update {
                    it.copy(
                        isRunningForwardTest = false,
                        forwardTestResult = res,
                        forwardTestError = null
                    )
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                _uiState.update {
                    it.copy(
                        isRunningForwardTest = false,
                        forwardTestError = "Forward test error: ${err.message ?: err.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    fun resetNoWickSearchConfig() {
        _uiState.update { it.copy(noWickSearchConfig = NoWickSearchConfig()) }
    }

    fun requestApplyNormalPresetToChart(candidate: NoWickCandidateResult) {
        viewModelScope.launch {
            val baseTemplate = runCatching {
                loader.loadPineAssetContent("strategies/No-Wick-Retest-Backtest.pine")
            }.getOrDefault("//@version=6\nstrategy(\"No-Wick Matrix Preset\", overlay=true)")
            val p = candidate.preset
            val cfg = _uiState.value.noWickSearchConfig
            val pineCode = if (p != null) {
                NoWickMatrixEngine.buildPresetPineCode(baseTemplate, p, cfg)
            } else {
                baseTemplate
            }
            val fullLegs = if (p != null) {
                val sym = _uiState.value.activeSymbol
                val (barsByStep, minuteArch) = ensureMatrixArchivesFor(listOf(p), sym)
                val symHourly = ensureHourlyForSymbol(sym, minuteArch)
                withContext(Dispatchers.Default) {
                    NoWickMatrixEngine.evaluatePresetFullLegs(symHourly, p, cfg, barsByStep = barsByStep, minuteArchive = minuteArch)
                }
            } else candidate.sampleTrades
            val name = p?.id ?: "NW-Rank-${candidate.rank}"
            val sub = p?.label ?: "${candidate.timeframeMinutes}m • ${candidate.startHourIst}-${candidate.endHourIst} IST"
            _uiState.update {
                it.copy(
                    pendingApplyPreset = PendingApplyPreset(
                        name = name,
                        subtitle = sub,
                        pineCode = pineCode,
                        rawLegs = if (fullLegs.isNotEmpty()) fullLegs else candidate.sampleTrades,
                        isCombined = false,
                        presetParams = if (p != null) listOf(p) else emptyList()
                    )
                )
            }
        }
    }

    fun requestApplyCombinedPresetToChart(combined: CombinedPresetResult) {
        viewModelScope.launch {
            val cfg = _uiState.value.noWickSearchConfig
            val pineCode = NoWickMatrixEngine.buildCombinedPineCode(combined, cfg)
            val isSingleMode = combined.mode.equals("Single", ignoreCase = true)
            val fullLegs = if (combined.presetParams.isNotEmpty()) {
                val sym = _uiState.value.activeSymbol
                val (barsByStep, minuteArch) = ensureMatrixArchivesFor(combined.presetParams, sym)
                val symHourly = ensureHourlyForSymbol(sym, minuteArch)
                withContext(Dispatchers.Default) {
                    NoWickMatrixEngine.evaluateCombinedFullLegs(
                        hourlyCandles = symHourly,
                        presets = combined.presetParams,
                        cfg = cfg,
                        barsByStep = barsByStep,
                        singleMode = isSingleMode,
                        minuteArchive = minuteArch
                    )
                }
            } else combined.sampleTrades
            _uiState.update {
                it.copy(
                    pendingApplyPreset = PendingApplyPreset(
                        name = "Combined · ${combined.id}",
                        subtitle = "${combined.presets.size} sleeves • ${combined.mode}",
                        pineCode = pineCode,
                        rawLegs = if (fullLegs.isNotEmpty()) fullLegs else combined.sampleTrades,
                        isCombined = true,
                        presetParams = combined.presetParams
                    )
                )
            }
        }
    }

    fun confirmApplyPendingPreset(saveToScripts: Boolean) {
        val stNow = _uiState.value
        val pending = stNow.pendingApplyPreset ?: return
        val (positions, openCnt) = TradeAccounting.groupPositions(pending.rawLegs)
        val stats = TradeAccounting.computeStats(
            allPositions = positions,
            includedZones = setOf("A", "B", "C", "D"),
            openPositions = openCnt,
            brokerEngineDrawdown = null
        )
        // Pick the most recent trade to center/focus so the user immediately sees the preset entries on screen
        val focusPos = positions.lastOrNull()
        val curCandles = stNow.displayCandles
        val needHourlyFallback = focusPos != null &&
            stNow.activeTimeframe.isLiveIntraday &&
            stNow.hourlyCandles.isNotEmpty() &&
            (curCandles.isEmpty() || curCandles.first().openTimeMs > focusPos.entryMs)
        val nextTf = if (needHourlyFallback) Timeframe.H1 else stNow.activeTimeframe
        val nextDisplay = if (needHourlyFallback) {
            loader.saveTimeframe(Timeframe.H1)
            buildDisplayCandlesFor(stNow.hourlyCandles, Timeframe.H1)
        } else curCandles

        val stepMs = nextTf.minutes.coerceAtLeast(1) * 60_000L
        val targetVis = focusPos?.let { p ->
            val durBars = ((p.exitMs - p.entryMs).coerceAtLeast(stepMs) / stepMs.toFloat())
            (durBars * 2.4f + 36f).coerceIn(48f, 220f)
        } ?: 120f
        val targetMidMs = focusPos?.let { (it.entryMs + it.exitMs) / 2L }

        val customScriptObj = if (saveToScripts) {
            val script = SavedPineScript(
                id = "matrix_${System.currentTimeMillis()}",
                name = pending.name,
                kind = "strategy",
                code = pending.pineCode,
                subtitle = pending.subtitle,
                createdAtMs = System.currentTimeMillis()
            )
            val updatedSaved = stNow.customPineScripts.filterNot { it.name == script.name } + script
            loader.saveCustomPineScripts(updatedSaved)
            script to updatedSaved
        } else null

        val attId = "matrix_${pending.name}"
        val openLegsOnly = pending.rawLegs.filter { leg -> !leg.isClosed }
        val newAttachment = ChartScriptAttachment(
            id = attId,
            name = pending.name,
            subtitle = pending.subtitle,
            kind = "strategy",
            pineCode = pending.pineCode,
            visible = true,
            showStats = true,
            showBoxes = false,
            positions = positions,
            openLegs = openLegsOnly,
            stats = stats,
            customScriptId = customScriptObj?.first?.id,
            isMatrixPreset = true,
            matrixParams = pending.presetParams
        )
        val updatedChartScripts = stNow.chartScripts
            .filterNot { it.id == attId || it.name == pending.name }
            .map { if (it.kind == "strategy") it.copy(visible = false) else it } + newAttachment
        loader.saveChartScriptsState(updatedChartScripts)

        val parsed = PineInputParser.parsePineInputs(pending.pineCode)
        val visStrat = updatedChartScripts.filter { it.kind == "strategy" && it.visible }
        val primaryVisFourZone = visStrat.lastOrNull { it.boxes.isNotEmpty() || it.plans.isNotEmpty() }
        val combinedPositions = visStrat.flatMap { it.positions }.sortedBy { it.exitMs }
        val combinedOpenLegs = visStrat.flatMap { it.openLegs }
        val combinedStats = TradeAccounting.computeStats(
            allPositions = combinedPositions,
            includedZones = setOf("A", "B", "C", "D"),
            openPositions = combinedOpenLegs.size,
            brokerEngineDrawdown = null
        )
        _uiState.update {
            it.copy(
                customPineScripts = customScriptObj?.second ?: it.customPineScripts,
                activeCustomScriptId = customScriptObj?.first?.id,
                savedPineCode = pending.pineCode,
                parsedPineInputs = parsed,
                pineInputValues = parsed.associate { inp -> inp.variable to inp.value },
                includedZones = setOf("A", "B", "C", "D"),
                activeRunLabel = if (visStrat.size > 1) "${visStrat.size} Active Scripts (${pending.name})" else pending.name,
                isCustomMatrixApplied = true,
                brokerEngineDrawdown = null,
                activeTimeframe = nextTf,
                displayCandles = nextDisplay,
                layers = it.layers.copy(showTradeMarkers = true, showLabels = true, showRiskRewardBoxes = true),
                boxes = primaryVisFourZone?.boxes ?: emptyList(),
                plans = primaryVisFourZone?.plans ?: emptyList(),
                allPositions = combinedPositions,
                openLegs = combinedOpenLegs,
                openPositionsCount = combinedOpenLegs.size,
                pinePlots = emptyList(),
                stats = combinedStats,
                chartScripts = updatedChartScripts,
                isScriptsLegendExpanded = true,
                focusedPosition = focusPos,
                jumpToTimeMs = targetMidMs ?: it.jumpToTimeMs,
                jumpVisibleBars = targetVis,
                jumpNonce = if (targetMidMs != null) it.jumpNonce + 1 else it.jumpNonce,
                pendingApplyPreset = null,
                destination = WorkspaceDestination.MARKET,
                snackbarMessage = if (positions.isNotEmpty()) {
                    "${if (saveToScripts) "Saved" else "Applied"} '${pending.name}' • Showing ${positions.size} entries on ${nextTf.label} chart"
                } else {
                    "${if (saveToScripts) "Saved" else "Applied"} '${pending.name}' (0 closed trades on current range)"
                }
            )
        }
    }

    // --- TradingView-Style Chart Scripts Legend Controls ---

    fun toggleChartScriptsLegendExpanded() {
        _uiState.update { it.copy(isScriptsLegendExpanded = !it.isScriptsLegendExpanded) }
    }

    fun toggleChartScriptVisibility(scriptId: String) {
        val st = _uiState.value
        if (scriptId == "ind_ema_ribbon") {
            val nextEma = !st.layers.showEmas
            loader.saveLayers(st.layers.copy(showEmas = nextEma))
            _uiState.update { cur ->
                val updated = cur.chartScripts.map { if (it.id == scriptId) it.copy(visible = nextEma) else it }
                loader.saveChartScriptsState(updated)
                cur.copy(
                    layers = cur.layers.copy(showEmas = nextEma),
                    chartScripts = updated
                )
            }
            return
        }
        val target = st.chartScripts.firstOrNull { it.id == scriptId } ?: return
        val turningOn = !target.visible
        if (turningOn) {
            val layersOn = st.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true)
            loader.saveLayers(layersOn)
            _uiState.update { it.copy(layers = layersOn) }
            if (target.positions.isEmpty() && target.boxes.isEmpty() && target.pineCode.isNotBlank()) {
                val optId = target.template?.let { "tpl:${it.id}" } ?: "chart:$scriptId"
                selectScriptForStatsAndChart(optId)
                return
            }
            // Allow multiple strategy scripts to be visible simultaneously on the chart
            val updated = _uiState.value.chartScripts.map { cs ->
                if (cs.id == scriptId) cs.copy(visible = true) else cs
            }
            val latestPos = target.positions.lastOrNull()
            val curCandles = _uiState.value.displayCandles
            val needHourly = latestPos != null &&
                _uiState.value.activeTimeframe.isLiveIntraday &&
                _uiState.value.hourlyCandles.isNotEmpty() &&
                (curCandles.isEmpty() || curCandles.first().openTimeMs > latestPos.entryMs)
            if (needHourly && latestPos != null) {
                loader.saveTimeframe(Timeframe.H1)
                val nextDisplay = buildDisplayCandlesFor(_uiState.value.hourlyCandles, Timeframe.H1)
                val stepMs = 3_600_000L
                val durBars = ((latestPos.exitMs - latestPos.entryMs).coerceAtLeast(stepMs) / stepMs.toFloat())
                val targetVis = (durBars * 2.4f + 36f).coerceIn(48f, 220f)
                _uiState.update { cur ->
                    cur.copy(
                        activeTimeframe = Timeframe.H1,
                        displayCandles = nextDisplay,
                        focusedPosition = latestPos,
                        jumpToTimeMs = (latestPos.entryMs + latestPos.exitMs) / 2L,
                        jumpVisibleBars = targetVis,
                        jumpNonce = cur.jumpNonce + 1
                    )
                }
            }
            syncStateFromVisibleScripts(updated, _uiState.value, primaryScriptOverride = target.copy(visible = true), resetZones = true)
        } else {
            val updated = st.chartScripts.map { if (it.id == scriptId) it.copy(visible = false) else it }
            syncStateFromVisibleScripts(updated, st)
        }
    }

    fun toggleChartScriptStats(scriptId: String) {
        _uiState.update { st ->
            val updated = st.chartScripts.map { if (it.id == scriptId) it.copy(showStats = !it.showStats) else it }
            loader.saveChartScriptsState(updated)
            st.copy(chartScripts = updated)
        }
    }

    fun removeChartScript(scriptId: String) {
        val st = _uiState.value
        val removed = st.chartScripts.firstOrNull { it.id == scriptId } ?: return
        val remaining = st.chartScripts.filterNot { it.id == scriptId }
        if (scriptId == "ind_ema_ribbon") {
            val nextLayers = st.layers.copy(showEmas = false)
            loader.saveLayers(nextLayers)
            loader.saveChartScriptsState(remaining)
            _uiState.update {
                it.copy(
                    layers = nextLayers,
                    chartScripts = remaining,
                    settingsTargetChartScriptId = if (it.settingsTargetChartScriptId == scriptId) null else it.settingsTargetChartScriptId,
                    snackbarMessage = "Removed '${removed.name}' from chart"
                )
            }
            return
        }
        syncStateFromVisibleScripts(remaining, st, removedName = removed.name)
    }

    private fun syncStateFromVisibleScripts(
        updatedScripts: List<ChartScriptAttachment>,
        baseState: LabUiState,
        removedName: String? = null,
        primaryScriptOverride: ChartScriptAttachment? = null,
        resetZones: Boolean = false
    ) {
        val normalizedScripts = if (primaryScriptOverride != null) {
            updatedScripts.map { if (it.kind == "strategy") it.copy(visible = it.id == primaryScriptOverride.id) else it }
        } else updatedScripts
        val visibleStrat = normalizedScripts.filter { it.kind == "strategy" && it.visible }
        val activeStrat = primaryScriptOverride ?: visibleStrat.lastOrNull()
        val combinedPositions = visibleStrat.flatMap { it.positions }.sortedBy { it.exitMs }
        val combinedOpenLegs = visibleStrat.flatMap { it.openLegs }
        val primaryFourZone = visibleStrat.lastOrNull { it.boxes.isNotEmpty() || it.plans.isNotEmpty() }
        val combinedBoxes = primaryFourZone?.boxes ?: emptyList()
        val combinedPlans = primaryFourZone?.plans ?: emptyList()
        val hasMatrixVis = visibleStrat.any { it.isMatrixPreset }
        val effectiveZones = if (resetZones || hasMatrixVis || activeStrat?.customScriptId != null) {
            setOf("A", "B", "C", "D")
        } else {
            baseState.includedZones
        }
        val brokerDd = if (!hasMatrixVis && visibleStrat.size == 1) {
            activeStrat?.stats?.brokerEngineDrawdown
        } else null
        val focusedStillVis = baseState.focusedPosition?.let { f ->
            combinedPositions.any { it.id == f.id && it.entryMs == f.entryMs }
        } == true

        val isNativeFiveEma = visibleStrat.any {
            com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode) != null
        }
        val effCombined = applyAllPositionFilters(
            combinedPositions,
            baseState.excludeWeekends,
            baseState.timezoneMode,
            baseState.perfExcludedWeekdays,
            baseState.perfExcludedHours,
            baseState.perfSkipNewsDays,
            baseState.perfDirectionFilter
        )
        val tunedCombined = if (isNativeFiveEma) effCombined else {
            val arch = baseState.minuteArchive ?: fundingPipsArchives[baseState.activeSymbol]
            val prec = TradeAccounting.applyPrecisionTuning(effCombined, baseState.hourlyCandles, baseState.perfSlCushionR, baseState.perfTpTrimR, minuteArchive = arch)
            TradeAccounting.applyBeOverride(prec, baseState.hourlyCandles, baseState.beOverrideMode, baseState.beLockTriggerR, baseState.beLockProfitR, minuteArchive = arch)
        }
        val anyPerf = baseState.perfExcludedWeekdays.isNotEmpty() || baseState.perfExcludedHours.isNotEmpty() || baseState.perfSkipNewsDays || baseState.perfDirectionFilter != "BOTH" || baseState.perfSlCushionR > 0.0 || baseState.perfTpTrimR > 0.0 || baseState.beOverrideMode != "NONE"
        val updatedStats = TradeAccounting.computeStats(
            allPositions = tunedCombined,
            includedZones = effectiveZones,
            openPositions = combinedOpenLegs.size,
            brokerEngineDrawdown = if (baseState.excludeWeekends || anyPerf) null else brokerDd
        )
        val activeCode = activeStrat?.pineCode?.takeIf { it.isNotBlank() }
        val activeParsed = activeCode?.let { PineInputParser.parsePineInputs(it) }
        val resolvedLabel = when {
            visibleStrat.isEmpty() -> "No active strategy"
            visibleStrat.size > 1 -> "${visibleStrat.size} Active Scripts (${activeStrat?.name ?: ""})"
            activeStrat?.template == StrategyPresetTemplate.SELECTED_PARTIAL && activeStrat.subtitle.isNotBlank() ->
                activeStrat.subtitle
            activeStrat?.template != null -> activeStrat.template.title
            else -> activeStrat?.name ?: baseState.activeRunLabel
        }

        val nextLayers = if (primaryScriptOverride != null && visibleStrat.isNotEmpty()) {
            baseState.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true).also {
                loader.saveLayers(it)
            }
        } else {
            baseState.layers
        }
        val compactedScripts = compactInactiveScripts(updatedScripts)
        loader.saveChartScriptsState(compactedScripts)
        _uiState.update { cur ->
            cur.copy(
                layers = nextLayers,
                chartScripts = compactedScripts,
                allPositions = combinedPositions,
                openLegs = combinedOpenLegs,
                openPositionsCount = combinedOpenLegs.size,
                boxes = combinedBoxes,
                plans = combinedPlans,
                stats = updatedStats,
                brokerEngineDrawdown = brokerDd,
                includedZones = effectiveZones,
                isCustomMatrixApplied = hasMatrixVis,
                activeSimNativeFiveEma = isNativeFiveEma,
                activeCustomScriptId = if (visibleStrat.size == 1) activeStrat?.customScriptId else cur.activeCustomScriptId,
                selectedTemplate = if (visibleStrat.size == 1 && activeStrat?.template != null) activeStrat.template else cur.selectedTemplate,
                editorConfig = if (visibleStrat.size == 1 && activeStrat?.template != null) configForTemplate(activeStrat.template) else cur.editorConfig,
                savedPineCode = if (visibleStrat.size == 1 && activeCode != null) activeCode else cur.savedPineCode,
                parsedPineInputs = if (visibleStrat.size == 1 && activeParsed != null) activeParsed else cur.parsedPineInputs,
                pineInputValues = if (visibleStrat.size == 1 && activeParsed != null) activeParsed.associate { it.variable to it.value } else cur.pineInputValues,
                activeRunLabel = resolvedLabel,
                pinePlots = if (visibleStrat.isEmpty() || hasMatrixVis) emptyList() else cur.pinePlots,
                focusedPosition = if (focusedStillVis) cur.focusedPosition else null,
                settingsTargetChartScriptId = if (updatedScripts.none { it.id == cur.settingsTargetChartScriptId }) null else cur.settingsTargetChartScriptId,
                snackbarMessage = if (removedName != null) "Removed '$removedName' from chart" else cur.snackbarMessage
            )
        }
    }

    /**
     * Re-evaluates visible active strategy attachments whenever live candles stream or sync,
     * keeping Strategy Tester KPIs, Equity Curve, Trades, and Chart Legend inline stats updated in realtime.
     */
    private fun refreshActiveStrategiesRealtime(hourly: List<Candle>) {
        if (hourly.size < 40 || _uiState.value.isRunningMatrix) return
        realtimeEvalJob?.cancel()
        realtimeEvalJob = viewModelScope.launch(Dispatchers.Default) {
            val st = _uiState.value
            val barsByStep = ensureMatrixBarsByStepSynced()
            var changed = false
            val updatedScripts = st.chartScripts.map { script ->
                if (script.kind != "strategy" || !script.visible) {
                    script
                } else {
                    val mParams = script.matrixParams.ifEmpty {
                        if (script.isMatrixPreset || script.pineCode.contains("No-Wick") || script.pineCode.contains("Combined ")) {
                            NoWickMatrixEngine.parsePresetParamsFromPine(script.pineCode)
                        } else emptyList()
                    }
                    if (mParams.isNotEmpty()) {
                        val risk = NoWickMatrixEngine.parseRiskFromPine(script.pineCode, st.noWickSearchConfig.riskUsdt)
                        val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(script.pineCode)
                        val cfg = st.noWickSearchConfig.copy(riskUsdt = risk)
                        val rawLegs = NoWickMatrixEngine.evaluateCombinedFullLegs(hourly, mParams, cfg, barsByStep = barsByStep, singleMode = isSingle, minuteArchive = packedMinuteCache)
                        val (positions, openCnt) = TradeAccounting.groupPositions(rawLegs)
                        val stats = TradeAccounting.computeStats(positions, includedZones = setOf("A", "B", "C", "D"), openPositions = openCnt)
                        changed = true
                        script.copy(
                            isMatrixPreset = true,
                            matrixParams = mParams,
                            positions = positions,
                            openLegs = rawLegs.filter { !it.isClosed },
                            stats = stats
                        )
                    } else if (script.template == StrategyPresetTemplate.SELECTED_PARTIAL && selectedPayloadCache != null) {
                        val base = selectedPayloadCache!!
                        val (liveBoxes, livePlans, liveLegs) = StrategySimulator.buildLiveSessionOverlays(
                            hourlyCandles = hourly.takeLast(1200),
                            existingBoxes = base.boxes,
                            existingPlans = base.plans,
                            existingLegs = base.rawLegs,
                            config = configForTemplate(StrategyPresetTemplate.SELECTED_PARTIAL)
                        )
                        val (positions, openCnt) = TradeAccounting.groupPositions(liveLegs)
                        val stats = TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = st.includedZones,
                            openPositions = openCnt,
                            brokerEngineDrawdown = base.brokerEngineDrawdown
                        )
                        changed = true
                        script.copy(
                            boxes = liveBoxes,
                            plans = livePlans,
                            positions = positions,
                            openLegs = liveLegs.filter { !it.isClosed },
                            stats = stats
                        )
                    } else if (script.template != null) {
                        val tmplCfg = configForTemplate(script.template)
                        val payload = StrategySimulator.runFourZone(hourly, tmplCfg)
                        val (liveBoxes, livePlans, liveLegs) = StrategySimulator.buildLiveSessionOverlays(
                            hourlyCandles = hourly.takeLast(1200),
                            existingBoxes = payload.boxes,
                            existingPlans = payload.plans,
                            existingLegs = payload.rawLegs,
                            config = tmplCfg
                        )
                        val (positions, openCnt) = TradeAccounting.groupPositions(liveLegs)
                        val stats = TradeAccounting.computeStats(
                            allPositions = positions,
                            includedZones = st.includedZones,
                            openPositions = openCnt,
                            brokerEngineDrawdown = payload.brokerEngineDrawdown
                        )
                        changed = true
                        script.copy(
                            boxes = liveBoxes,
                            plans = livePlans,
                            positions = positions,
                            openLegs = liveLegs.filter { !it.isClosed },
                            stats = stats
                        )
                    } else if (script.id.startsWith("liq_sweep_") || com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(script.pineCode) != null) {
                        val decoded = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(script.pineCode)
                        val lsSym = decoded?.first ?: when {
                            script.id.contains("NAS100") || script.name.contains("NAS100") -> MarketSymbol.NAS100
                            script.id.contains("XAUUSD") || script.name.contains("XAUUSD") -> MarketSymbol.XAUUSD
                            script.id.contains("BTCUSDT") || script.name.contains("BTCUSDT") -> MarketSymbol.BTCUSDT
                            else -> st.liquiditySweepSymbol
                        }
                        val lsCfg = decoded?.second ?: st.liquiditySweepConfig
                        val lsArch = ensurePackedMinuteWithTail(lsSym)
                        val lsHourly = ensureHourlyForSymbol(lsSym, lsArch)
                        val legs = com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(lsHourly, lsArch, lsCfg)
                        val (positions, openCnt) = TradeAccounting.groupPositions(legs)
                        val stats = TradeAccounting.computeStats(positions, openPositions = openCnt)
                        changed = true
                        script.copy(
                            name = "Liq Sweep ${lsSym.symbol} ${lsCfg.timeframeMinutes}m ${lsCfg.rewardRisk}R",
                            subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                            positions = positions,
                            openLegs = legs.filter { !it.isClosed },
                            stats = stats
                        )
                    } else if (script.id.startsWith("five_ema_") || script.name.startsWith("5 EMA ") || com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(script.pineCode) != null) {
                        val decoded = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(script.pineCode) ?: run {
                            val m = Regex("(?:5 EMA|EMA\\d+) (\\S+) (\\d+)/(\\d+)m ([0-9.]+)R").find(script.name)
                            if (m != null) {
                                val sym = MarketSymbol.entries.firstOrNull { it.symbol == m.groupValues[1] } ?: MarketSymbol.BTCUSDT
                                val sTf = m.groupValues[2].toIntOrNull() ?: 5
                                val bTf = m.groupValues[3].toIntOrNull() ?: 15
                                val rr = m.groupValues[4].toDoubleOrNull() ?: 5.0
                                val savedCand = st.fiveEmaResults.firstOrNull {
                                    it.shortTimeframeMinutes == sTf && it.buyTimeframeMinutes == bTf && kotlin.math.abs(it.rewardRisk - rr) < 1e-6 && it.moveStopToBreakEven
                                } ?: st.fiveEmaResults.firstOrNull {
                                    it.shortTimeframeMinutes == sTf && it.buyTimeframeMinutes == bTf && kotlin.math.abs(it.rewardRisk - rr) < 1e-6
                                }
                                val baseCfg = com.btcusdt.lab.model.FiveEmaConfig(shortTimeframeMinutes = sTf, buyTimeframeMinutes = bTf, rewardRisk = rr)
                                sym to (savedCand?.toConfig(baseCfg) ?: baseCfg)
                            } else null
                        }
                        if (decoded != null) {
                            val arch = ensurePackedMinuteWithTail(decoded.first)
                            val symHourly = ensureHourlyForSymbol(decoded.first, arch)
                            val effCfg = effectiveFiveEmaConfig(decoded.second, st)
                            val legs = com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, arch, effCfg)
                            val (positions, openCnt) = TradeAccounting.groupPositions(legs)
                            val filteredPos = applyAllPositionFilters(
                                positions, st.excludeWeekends, st.timezoneMode,
                                st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
                            )
                            val stats = TradeAccounting.computeStats(filteredPos, includedZones = setOf("A", "B", "C", "D"), openPositions = openCnt)
                            val needRawBe = effCfg.slCushionR > 0.0 || effCfg.tpTrimR > 0.0 || effCfg.beOverrideMode != "NONE"
                            if (needRawBe && script.visible) {
                                val baseLegs = com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(
                                    symHourly, arch, effCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                                )
                                val basePos = TradeAccounting.groupPositions(baseLegs).first
                                _uiState.update { it.copy(activeRawFiveEmaPositions = basePos) }
                            }
                            changed = true
                            val newName = "EMA${decoded.second.emaLength} ${decoded.first.symbol} ${decoded.second.shortTimeframeMinutes}/${decoded.second.buyTimeframeMinutes}m ${decoded.second.rewardRisk}R"
                            withContext(Dispatchers.IO) { loader.saveActivePositionsCache(newName, positions) }
                            val rawBaseCfg = decoded.second.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                            script.copy(
                                subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                                pineCode = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(decoded.first, rawBaseCfg) + "\n// 5 EMA Breakout ($newName)",
                                positions = positions,
                                openLegs = legs.filter { !it.isClosed },
                                stats = stats
                            )
                        } else script
                    } else {
                        script
                    }
                }
            }
            // Also refresh stats for visible/runner-matched custom scripts (reuse cached stats for inactive ones to avoid 1m OOM)
            val savedMap = LinkedHashMap<String, StrategyStats>(st.savedScriptStats)
            updatedScripts.forEach { sc ->
                val cid = sc.customScriptId
                val s = sc.stats
                if (cid != null && s != null) savedMap[cid] = s
            }
            val activeRunnerNames = st.mt5AutoStatus?.runners?.filter { it.enabled }?.map { it.name }.orEmpty()
            st.customPineScripts.forEach { cs ->
                val neededForRunner = activeRunnerNames.any { it.equals(cs.name, ignoreCase = true) }
                if (!savedMap.containsKey(cs.id) && (neededForRunner || cs.id == st.activeCustomScriptId)) {
                    val mParams = NoWickMatrixEngine.parsePresetParamsFromPine(cs.code)
                    if (mParams.isNotEmpty()) {
                        val risk = NoWickMatrixEngine.parseRiskFromPine(cs.code, st.noWickSearchConfig.riskUsdt)
                        val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(cs.code)
                        val cfg = st.noWickSearchConfig.copy(riskUsdt = risk)
                        val rawLegs = NoWickMatrixEngine.evaluateCombinedFullLegs(hourly, mParams, cfg, barsByStep = barsByStep, singleMode = isSingle, minuteArchive = packedMinuteCache)
                        val (positions, openCnt) = TradeAccounting.groupPositions(rawLegs)
                        savedMap[cs.id] = TradeAccounting.computeStats(positions, includedZones = setOf("A", "B", "C", "D"), openPositions = openCnt)
                    }
                }
            }
            val runnerMap = LinkedHashMap<String, StrategyStats>()
            val runnerHealthMap = LinkedHashMap<String, EdgeDecayReport>()
            st.mt5AutoStatus?.runners?.forEach { runner ->
                val match = updatedScripts.firstOrNull { sc ->
                    sc.name.equals(runner.name, ignoreCase = true) ||
                        (runner.strategyType == "FOUR_ZONE" && !sc.isMatrixPreset && sc.template != null) ||
                        (runner.strategyType == "NO_WICK" && sc.isMatrixPreset && sc.name.contains(runner.name, ignoreCase = true))
                }
                val matchStats = match?.stats ?: st.customPineScripts.firstOrNull {
                    it.name.equals(runner.name, ignoreCase = true)
                }?.let { savedMap[it.id] }
                if (matchStats != null) {
                    runnerMap[runner.id] = matchStats
                }
                val matchPos = match?.positions ?: emptyList()
                if (matchPos.isNotEmpty()) {
                    runnerHealthMap[runner.id] = TradeAccounting.computeEdgeDecayReport(runner.name, matchPos)
                }
            }
            val timeLbl = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.of("Asia/Kolkata"))
                .format(java.time.Instant.now()) + " IST"

            if (changed) {
                syncStateFromVisibleScripts(updatedScripts, _uiState.value)
                _uiState.value.stats?.let { s ->
                    BtcLabWidgetProvider.updateWidgetState(
                        context = getApplication(),
                        price = hourly.lastOrNull()?.close,
                        chgPct = _uiState.value.priceChange24hPct,
                        strategyNet = s.reportedNet,
                        winRate = s.winRate
                    )
                }
            }
            _uiState.update {
                it.copy(
                    savedScriptStats = savedMap,
                    runnerLiveStats = runnerMap,
                    runnerEdgeHealth = runnerHealthMap,
                    lastStrategySyncLabel = timeLbl
                )
            }
        }
    }

    /**
     * Selects ANY script from the Strategy Tester or Chart dropdown (built-in templates,
     * active Matrix presets, or saved custom Pine scripts), isolates Strategy Tester tabs
     * strictly to that selected script, and evaluates fresh realtime stats over all candles.
     */
    fun selectScriptForStatsAndChart(optionId: String) {
        if (optionId == "ind_ema_ribbon") {
            toggleChartScriptVisibility("ind_ema_ribbon")
            return
        }
        val isToggleCombine = optionId.startsWith("toggle:")
        val rawOption = optionId.removePrefix("toggle:")
        if (isToggleCombine) {
            val stCur = _uiState.value
            val targetId = when {
                rawOption.startsWith("tpl:") -> "tpl_${rawOption.removePrefix("tpl:")}"
                rawOption.startsWith("chart:") -> rawOption.removePrefix("chart:")
                rawOption.startsWith("asset:") -> "asset_${rawOption.removePrefix("asset:")}"
                rawOption.startsWith("custom:") -> {
                    val cid = rawOption.removePrefix("custom:")
                    val saved = stCur.customPineScripts.firstOrNull { it.id == cid }
                    stCur.chartScripts.firstOrNull {
                        it.customScriptId == cid || it.id == "custom_$cid" || (saved != null && it.name == saved.name)
                    }?.id
                }
                else -> null
            }
            val existing = targetId?.let { tid -> stCur.chartScripts.firstOrNull { it.id == tid } }
            if (existing != null) {
                if (existing.visible) {
                    val visCount = stCur.chartScripts.count { it.kind == "strategy" && it.visible }
                    if (visCount <= 1) {
                        showSnackbar("At least 1 script must remain selected")
                        return
                    }
                    val nextScripts = stCur.chartScripts.map { if (it.id == existing.id) it.copy(visible = false) else it }
                    syncStateFromVisibleScripts(nextScripts, stCur)
                    return
                } else if (existing.positions.isNotEmpty() || existing.boxes.isNotEmpty()) {
                    val nextScripts = stCur.chartScripts.map { if (it.id == existing.id) it.copy(visible = true) else it }
                    syncStateFromVisibleScripts(nextScripts, stCur, primaryScriptOverride = existing)
                    return
                }
            }
        }
        strategyRunJob?.cancel()
        realtimeEvalJob?.cancel()
        strategyRunJob = viewModelScope.launch {
            val st = _uiState.value
            val hourly = st.hourlyCandles

            suspend fun activateFourZoneTemplate(tmpl: StrategyPresetTemplate, keepOthersVisible: Boolean = isToggleCombine) {
                val code = loader.loadPineScript(tmpl)
                val cfg = configForTemplate(tmpl)
                if (tmpl == StrategyPresetTemplate.XAU_1400_FIB || tmpl == StrategyPresetTemplate.IST_GOLD_FIB_SBM) {
                    _uiState.update {
                        it.copy(
                            isRunningStrategy = true,
                            strategyRunProgress = 0.05f,
                            strategyRunMessage = "Loading XAUUSD 5Y 1m archive...",
                            pinePlots = emptyList()
                        )
                    }
                    runCatching {
                        val xau = ensurePackedMinuteForSymbol(MarketSymbol.XAUUSD)
                            ?: error("FundingPips XAUUSD archive unavailable")
                        if (xau.size == 0) error("No XAUUSD 1-minute bars returned from Dukascopy")
                        val payload = withContext(Dispatchers.Default) {
                            if (tmpl == StrategyPresetTemplate.IST_GOLD_FIB_SBM) {
                                IstGoldFibSbmEngine.simulate(xau, pineCode = code) { p ->
                                    _uiState.update { it.copy(strategyRunProgress = 0.6f + p * 0.35f) }
                                }
                            } else {
                                Xau1400FibEngine.simulate(xau, riskUsdt = cfg.riskUsdt) { p ->
                                    _uiState.update { it.copy(strategyRunProgress = 0.6f + p * 0.35f) }
                                }
                            }
                        }
                        val (pos, oc, s) = withContext(Dispatchers.Default) {
                            val (pList, openCount) = TradeAccounting.groupPositions(payload.rawLegs)
                            val stObj = TradeAccounting.computeStats(
                                allPositions = pList,
                                includedZones = setOf("A", "B", "C", "D"),
                                openPositions = openCount,
                                brokerEngineDrawdown = payload.brokerEngineDrawdown,
                                archiveStartMs = xau.firstMs,
                                archiveEndMs = xau.lastMs
                            )
                            Triple(pList, openCount, stObj)
                        }
                        val recentXauCandles = withContext(Dispatchers.Default) {
                            val mins = max(1, _uiState.value.activeTimeframe.minutes)
                            val windowBars = when {
                                mins >= 60 -> 120_000
                                mins >= 15 -> 43_200
                                else -> 21_600
                            }
                            val startIdx = max(0, xau.size - windowBars)
                            val m1 = (startIdx until xau.size).map { idx ->
                                Candle(
                                    openTimeMs = xau.openMs[idx],
                                    open = xau.openCents[idx] / xau.priceScale.toDouble(),
                                    high = xau.highCents[idx] / xau.priceScale.toDouble(),
                                    low = xau.lowCents[idx] / xau.priceScale.toDouble(),
                                    close = xau.closeCents[idx] / xau.priceScale.toDouble(),
                                    volume = 0.0,
                                    minutesCovered = 1,
                                    isPartial = false
                                )
                            }
                            dukascopyM1Cache[MarketSymbol.XAUUSD] = m1
                            if (mins == 1) m1 else loader.aggregateCandles(m1, mins)
                        }
                        val scriptId = "tpl_${tmpl.id}"
                        val att = ChartScriptAttachment(
                            id = scriptId,
                            name = tmpl.title,
                            subtitle = "${xau.size} XAU 1m bars • ${s.closedPositions} trades",
                            kind = "strategy",
                            pineCode = code,
                            visible = true,
                            showStats = true,
                            showBoxes = true,
                            positions = pos,
                            openLegs = payload.rawLegs.filter { !it.isClosed },
                            boxes = payload.boxes,
                            plans = payload.plans,
                            stats = s,
                            template = tmpl
                        )
                        _uiState.update { cur ->
                            val updatedList = cur.chartScripts
                                .filterNot { it.id == scriptId }
                                .map { if (it.kind == "strategy" && !keepOthersVisible) it.copy(visible = false) else it } + att
                            cur.copy(
                                activeSymbol = MarketSymbol.XAUUSD,
                                displayCandles = if (recentXauCandles.isNotEmpty()) recentXauCandles else cur.displayCandles,
                                lastSyncedPrice = recentXauCandles.lastOrNull()?.close ?: cur.lastSyncedPrice,
                                selectedTemplate = tmpl,
                                activeCustomScriptId = null,
                                isCustomMatrixApplied = false,
                                savedPineCode = code,
                                parsedPineInputs = PineInputParser.parsePineInputs(code),
                                editorConfig = cfg,
                                isRunningStrategy = false,
                                strategyRunProgress = 1f,
                                strategyRunMessage = "Completed: ${s.closedPositions} XAUUSD trades",
                                activeRunLabel = payload.label,
                                activeScriptSha256 = payload.scriptSha256,
                                includedZones = setOf("A", "B", "C", "D"),
                                boxes = payload.boxes,
                                plans = payload.plans,
                                allPositions = pos,
                                openLegs = att.openLegs,
                                openPositionsCount = oc,
                                brokerEngineDrawdown = payload.brokerEngineDrawdown,
                                stats = s,
                                chartScripts = updatedList,
                                latestNonce = cur.latestNonce + 1,
                                snackbarMessage = "Loaded ${tmpl.title} (${s.closedPositions} trades)"
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update { cur ->
                            cur.copy(
                                isRunningStrategy = false,
                                strategyRunProgress = 0f,
                                strategyRunMessage = "XAUUSD load failed: ${err.message}",
                                snackbarMessage = "XAUUSD fetch failed: ${err.message}"
                            )
                        }
                    }
                    return
                }
                val isSelectedFull = tmpl == StrategyPresetTemplate.SELECTED_PARTIAL && selectedPayloadCache != null
                _uiState.update {
                    it.copy(
                        isRunningStrategy = !isSelectedFull,
                        strategyRunProgress = 0.25f,
                        strategyRunMessage = "Running ${tmpl.title}...",
                        pinePlots = emptyList()
                    )
                }
                val (positions, openCnt, stats, liveBoxes, livePlans, liveLegs, subLabel) = withContext(Dispatchers.Default) {
                    val payload = if (isSelectedFull) selectedPayloadCache!! else StrategySimulator.runFourZone(hourly, cfg)
                    val (lb, lp, ll) = StrategySimulator.buildLiveSessionOverlays(
                        hourlyCandles = hourly.takeLast(1200),
                        existingBoxes = payload.boxes,
                        existingPlans = payload.plans,
                        existingLegs = payload.rawLegs,
                        config = cfg
                    )
                    val (pos, oc) = TradeAccounting.groupPositions(ll)
                    val s = TradeAccounting.computeStats(
                        allPositions = pos,
                        includedZones = setOf("A", "B", "C", "D"),
                        openPositions = oc,
                        brokerEngineDrawdown = payload.brokerEngineDrawdown
                    )
                    EvalTemplateBundle(pos, oc, s, lb, lp, ll, payload.label)
                }
                val scriptId = "tpl_${tmpl.id}"
                val att = ChartScriptAttachment(
                    id = scriptId,
                    name = if (tmpl == StrategyPresetTemplate.SELECTED_PARTIAL) "TL Fib Strategy" else tmpl.title,
                    subtitle = subLabel,
                    kind = "strategy",
                    pineCode = code,
                    visible = true,
                    showStats = true,
                    showBoxes = true,
                    positions = positions,
                    openLegs = liveLegs.filter { !it.isClosed },
                    boxes = liveBoxes,
                    plans = livePlans,
                    stats = stats,
                    template = tmpl
                )
                val nextScripts = _uiState.value.chartScripts
                    .filterNot { it.id == scriptId }
                    .map { if (!keepOthersVisible && it.kind == "strategy") it.copy(visible = false) else it } + att
                syncStateFromVisibleScripts(nextScripts, _uiState.value, primaryScriptOverride = att, resetZones = true)
                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        layers = it.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true),
                        strategyRunMessage = "Active: ${tmpl.title} (${stats.closedPositions} trades)"
                    )
                }
            }

            suspend fun activateMatrixScript(
                attId: String,
                name: String,
                code: String,
                mParams: List<NoWickPresetParams>,
                customId: String?,
                keepOthersVisible: Boolean = isToggleCombine
            ) {
                val risk = NoWickMatrixEngine.parseRiskFromPine(code, st.noWickSearchConfig.riskUsdt)
                val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(code)
                val evalCfg = st.noWickSearchConfig.copy(riskUsdt = risk)
                val sym = _uiState.value.activeSymbol
                val (barsByStep, minuteArch) = ensureMatrixArchivesFor(mParams, sym) { msg ->
                    _uiState.update { it.copy(strategyRunMessage = msg) }
                }
                val symHourly = ensureHourlyForSymbol(sym, minuteArch)
                val (pos, openCnt, rawLegs, stats) = withContext(Dispatchers.Default) {
                    val rl = NoWickMatrixEngine.evaluateCombinedFullLegs(symHourly, mParams, evalCfg, barsByStep = barsByStep, singleMode = isSingle, minuteArchive = minuteArch)
                    val (p, oc) = TradeAccounting.groupPositions(rl)
                    val s = TradeAccounting.computeStats(p, includedZones = setOf("A", "B", "C", "D"), openPositions = oc)
                    Quadruple(p, oc, rl, s)
                }
                val modeTag = if (isSingle) "single" else "independent"
                val subtitle = if (mParams.size == 1) mParams.first().label else "${mParams.size} sleeves • $modeTag • risk $${risk.toInt()}"
                val newAtt = ChartScriptAttachment(
                    id = attId,
                    name = name,
                    subtitle = subtitle,
                    kind = "strategy",
                    pineCode = code,
                    visible = true,
                    showStats = true,
                    showBoxes = false,
                    positions = pos,
                    openLegs = rawLegs.filter { !it.isClosed },
                    stats = stats,
                    customScriptId = customId,
                    isMatrixPreset = true,
                    matrixParams = mParams
                )
                val nextScripts = _uiState.value.chartScripts
                    .filterNot { it.id == attId || it.name == name || (customId != null && it.customScriptId == customId) }
                    .map { if (!keepOthersVisible && it.kind == "strategy") it.copy(visible = false) else it } + newAtt
                syncStateFromVisibleScripts(nextScripts, _uiState.value, primaryScriptOverride = newAtt, resetZones = true)
                val latestPos = pos.lastOrNull()
                val curDisplay = _uiState.value.displayCandles
                val needHourly = latestPos != null &&
                    _uiState.value.activeTimeframe.isLiveIntraday &&
                    hourly.isNotEmpty() &&
                    (curDisplay.isEmpty() || curDisplay.first().openTimeMs > latestPos.entryMs)
                val nextTf = if (needHourly) Timeframe.H1 else _uiState.value.activeTimeframe
                val nextDisplay = if (needHourly) {
                    loader.saveTimeframe(Timeframe.H1)
                    buildDisplayCandlesFor(hourly, Timeframe.H1)
                } else curDisplay
                val stepMs = nextTf.minutes.coerceAtLeast(1) * 60_000L
                val targetVis = latestPos?.let { p ->
                    val durBars = ((p.exitMs - p.entryMs).coerceAtLeast(stepMs) / stepMs.toFloat())
                    (durBars * 2.4f + 36f).coerceIn(48f, 220f)
                }
                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        pinePlots = emptyList(),
                        activeTimeframe = nextTf,
                        displayCandles = nextDisplay,
                        layers = it.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true),
                        focusedPosition = latestPos,
                        jumpToTimeMs = latestPos?.let { p -> (p.entryMs + p.exitMs) / 2L } ?: it.jumpToTimeMs,
                        jumpVisibleBars = targetVis ?: it.jumpVisibleBars,
                        jumpNonce = if (latestPos != null) it.jumpNonce + 1 else it.jumpNonce,
                        strategyRunMessage = "Active: $name (${pos.size} trades)"
                    )
                }
            }

            suspend fun activateCustomPineVm(
                attId: String,
                name: String,
                subtitle: String,
                code: String,
                customId: String?,
                keepOthersVisible: Boolean = isToggleCombine
            ) {
                _uiState.update {
                    it.copy(
                        isRunningStrategy = true,
                        strategyRunProgress = 0.1f,
                        strategyRunMessage = "Running $name via PineTS VM..."
                    )
                }
                val hasPineDecl = code.contains("strategy(") || code.contains("indicator(")
                if (!hasPineDecl) {
                    _uiState.update {
                        it.copy(
                            isRunningStrategy = false,
                            strategyRunMessage = "Open this preset from its tab (5 EMA / Liq Sweep) to run.",
                            snackbarMessage = "Open '$name' from its strategy tab to re-run."
                        )
                    }
                    return
                }
                val vmCandles = st.displayCandles.ifEmpty { hourly }
                val stepMin = st.activeTimeframe.minutes.coerceAtLeast(1)
                val vmResult = try {
                    pineTsEngine.runScript(
                        code = code,
                        candles = vmCandles,
                        stepMinutes = stepMin,
                        marketSymbol = st.activeSymbol.symbol,
                        useMagnifier = st.barMagnifierEnabled
                    ) { p, msg ->
                        _uiState.update { cur -> cur.copy(strategyRunProgress = p, strategyRunMessage = msg) }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (err: Exception) {
                    _uiState.update {
                        it.copy(
                            isRunningStrategy = false,
                            strategyRunMessage = "Error: ${err.message}",
                            snackbarMessage = "Script error: ${err.message ?: "Failed to run"}"
                        )
                    }
                    return
                }
                val (pos, openCnt) = TradeAccounting.groupPositions(vmResult.rawLegs)
                val stats = TradeAccounting.computeStats(
                    allPositions = pos,
                    includedZones = setOf("A", "B", "C", "D"),
                    openPositions = openCnt,
                    brokerEngineDrawdown = vmResult.maxDrawdown
                )
                val newAtt = ChartScriptAttachment(
                    id = attId,
                    name = name,
                    subtitle = subtitle,
                    kind = "strategy",
                    pineCode = code,
                    visible = true,
                    showStats = true,
                    showBoxes = false,
                    positions = pos,
                    openLegs = vmResult.rawLegs.filter { !it.isClosed },
                    stats = stats,
                    customScriptId = customId
                )
                val nextScripts = _uiState.value.chartScripts
                    .filterNot { it.id == attId || (customId != null && it.customScriptId == customId) }
                    .map { if (!keepOthersVisible && it.kind == "strategy") it.copy(visible = false) else it } + newAtt
                syncStateFromVisibleScripts(nextScripts, _uiState.value, primaryScriptOverride = newAtt, resetZones = true)
                _uiState.update {
                    it.copy(
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        pinePlots = vmResult.plots,
                        strategyRunMessage = "Active: $name (${pos.size} trades)"
                    )
                }
            }

            suspend fun activateLiquiditySweepScript(
                attId: String,
                lsSym: MarketSymbol,
                lsCfg: com.btcusdt.lab.model.LiquiditySweepConfig,
                keepOthersVisible: Boolean = isToggleCombine
            ) {
                _uiState.update {
                    it.copy(
                        isRunningStrategy = true,
                        strategyRunProgress = 0.15f,
                        strategyRunMessage = "Running Liq Sweep ${lsSym.symbol} ${lsCfg.timeframeMinutes}m (${lsCfg.rewardRisk}R)..."
                    )
                }
                val arch = ensurePackedMinuteForSymbol(lsSym)
                val symHourly = ensureHourlyForSymbol(lsSym, arch)
                val legs = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.LiquiditySweepEngine.simulateLegs(symHourly, arch, lsCfg)
                }
                val (pos, openCnt) = TradeAccounting.groupPositions(legs)
                val stats = TradeAccounting.computeStats(pos, openPositions = openCnt)
                val rawPine = runCatching { loader.loadPineAssetContent("strategies/Liquidity-Sweep-Breakout.pine") }.getOrDefault("")
                val pine = com.btcusdt.lab.engine.LiquiditySweepEngine.encodeConfigComment(lsSym, lsCfg) + "\n" + rawPine
                val label = "Liq Sweep ${lsSym.symbol} ${lsCfg.timeframeMinutes}m ${lsCfg.rewardRisk}R"
                val newAtt = ChartScriptAttachment(
                    id = attId,
                    name = label,
                    subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                    kind = "strategy",
                    pineCode = pine,
                    visible = true,
                    showStats = true,
                    showBoxes = false,
                    isMatrixPreset = true,
                    positions = pos,
                    openLegs = legs.filter { !it.isClosed },
                    stats = stats
                )
                val nextScripts = _uiState.value.chartScripts
                    .filterNot { it.id == attId }
                    .map { if (!keepOthersVisible && it.kind == "strategy") it.copy(visible = false) else it } + newAtt
                syncStateFromVisibleScripts(nextScripts, _uiState.value, primaryScriptOverride = newAtt, resetZones = true)
                _uiState.update {
                    it.copy(
                        activeSymbol = lsSym,
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        pinePlots = emptyList(),
                        strategyRunMessage = "Active: $label (${pos.size} trades)"
                    )
                }
            }

            suspend fun activateFiveEmaScript(
                attId: String,
                emaSym: MarketSymbol,
                emaCfg: com.btcusdt.lab.model.FiveEmaConfig,
                nameOverride: String? = null,
                keepOthersVisible: Boolean = isToggleCombine
            ) {
                val label = nameOverride ?: "EMA${emaCfg.emaLength} ${emaSym.symbol} ${emaCfg.shortTimeframeMinutes}/${emaCfg.buyTimeframeMinutes}m ${emaCfg.rewardRisk}R"
                _uiState.update {
                    it.copy(
                        isRunningStrategy = true,
                        strategyRunProgress = 0.25f,
                        strategyRunMessage = "Running $label..."
                    )
                }
                val arch = ensurePackedMinuteWithTail(emaSym)
                val symHourly = ensureHourlyForSymbol(emaSym, arch)
                val curSt = _uiState.value
                val effCfg = effectiveFiveEmaConfig(emaCfg, curSt)
                val legs = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, arch, effCfg)
                }
                val (pos, openCnt) = TradeAccounting.groupPositions(legs)
                val filteredPos = applyAllPositionFilters(
                    pos, curSt.excludeWeekends, curSt.timezoneMode,
                    curSt.perfExcludedWeekdays, curSt.perfExcludedHours, curSt.perfSkipNewsDays, curSt.perfDirectionFilter
                )
                val stats = TradeAccounting.computeStats(filteredPos, includedZones = setOf("A", "B", "C", "D"), openPositions = openCnt)
                val rawPineCfg = emaCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                val pine = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(emaSym, rawPineCfg) + "\n// 5 EMA Breakout ($label)"
                val rawBase = if (effCfg.slCushionR > 0.0 || effCfg.tpTrimR > 0.0 || effCfg.beOverrideMode != "NONE") {
                    val bLegs = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, arch, effCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE"))
                    }
                    TradeAccounting.groupPositions(bLegs).first
                } else emptyList()
                val newAtt = ChartScriptAttachment(
                    id = attId,
                    name = label,
                    subtitle = "${stats.closedPositions} trades • PF ${"%.2f".format(stats.profitFactor)}",
                    kind = "strategy",
                    pineCode = pine,
                    visible = true,
                    showStats = true,
                    showBoxes = false,
                    isMatrixPreset = true,
                    positions = pos,
                    openLegs = legs.filter { !it.isClosed },
                    stats = stats
                )
                val nextScripts = _uiState.value.chartScripts
                    .filterNot { it.id == attId }
                    .map { if (!keepOthersVisible && it.kind == "strategy") it.copy(visible = false) else it } + newAtt
                withContext(Dispatchers.IO) { loader.saveActivePositionsCache(label, pos) }
                syncStateFromVisibleScripts(nextScripts, _uiState.value, primaryScriptOverride = newAtt, resetZones = true)
                _uiState.update {
                    it.copy(
                        activeSymbol = emaSym,
                        fiveEmaSymbol = emaSym,
                        fiveEmaConfig = effCfg,
                        activeSimNativeFiveEma = true,
                        activeRawFiveEmaPositions = rawBase,
                        isRunningStrategy = false,
                        strategyRunProgress = 1f,
                        pinePlots = emptyList(),
                        strategyRunMessage = "Active: $label (${pos.size} trades)"
                    )
                }
            }

            when {
                rawOption.startsWith("tpl:") -> {
                    val id = rawOption.removePrefix("tpl:")
                    val tmpl = StrategyPresetTemplate.entries.firstOrNull { it.id == id } ?: return@launch
                    activateFourZoneTemplate(tmpl)
                }
                rawOption.startsWith("chart:") -> {
                    val id = rawOption.removePrefix("chart:")
                    val target = _uiState.value.chartScripts.firstOrNull { it.id == id } ?: return@launch
                    val decodedLs = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(target.pineCode)
                    val decodedEma = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(target.pineCode)
                    if (target.template != null) {
                        activateFourZoneTemplate(target.template)
                    } else if (target.id.startsWith("five_ema_") || decodedEma != null) {
                        val emaSym = decodedEma?.first ?: _uiState.value.fiveEmaSymbol
                        val emaCfg = decodedEma?.second ?: _uiState.value.fiveEmaConfig
                        activateFiveEmaScript(target.id, emaSym, emaCfg, target.name)
                    } else if (target.id.startsWith("liq_sweep_") || decodedLs != null) {
                        val lsSym = decodedLs?.first ?: when {
                            target.id.contains("NAS100") || target.name.contains("NAS100") -> MarketSymbol.NAS100
                            target.id.contains("XAUUSD") || target.name.contains("XAUUSD") -> MarketSymbol.XAUUSD
                            target.id.contains("BTCUSDT") || target.name.contains("BTCUSDT") -> MarketSymbol.BTCUSDT
                            else -> _uiState.value.liquiditySweepSymbol
                        }
                        val lsCfg = decodedLs?.second ?: _uiState.value.liquiditySweepConfig
                        activateLiquiditySweepScript(target.id, lsSym, lsCfg)
                    } else {
                        val mParams = target.matrixParams.ifEmpty { NoWickMatrixEngine.parsePresetParamsFromPine(target.pineCode) }
                        if (mParams.isNotEmpty()) {
                            activateMatrixScript(target.id, target.name, target.pineCode, mParams, target.customScriptId)
                        } else {
                            activateCustomPineVm(target.id, target.name, target.subtitle, target.pineCode, target.customScriptId)
                        }
                    }
                }
                rawOption.startsWith("asset:") -> {
                    val fileName = rawOption.removePrefix("asset:")
                    val asset = _uiState.value.pineAssets.firstOrNull { it.fileName == fileName } ?: return@launch
                    val code = loader.loadPineAssetContent(asset.assetPath)
                    val attId = "asset_${asset.fileName}"
                    val mParams = NoWickMatrixEngine.parsePresetParamsFromPine(code)
                    if (fileName.contains("Liquidity-Sweep", ignoreCase = true) || code.contains("Liquidity Sweep Breakout Strategy")) {
                        activateLiquiditySweepScript(attId, _uiState.value.liquiditySweepSymbol, _uiState.value.liquiditySweepConfig)
                    } else if (mParams.isNotEmpty()) {
                        activateMatrixScript(attId, asset.title, code, mParams, null)
                    } else {
                        activateCustomPineVm(attId, asset.title, "${asset.fileName} • ${asset.version}", code, null)
                    }
                }
                rawOption.startsWith("custom:") -> {
                    val cid = rawOption.removePrefix("custom:")
                    val saved = _uiState.value.customPineScripts.firstOrNull { it.id == cid } ?: return@launch
                    val existingAtt = _uiState.value.chartScripts.firstOrNull {
                        it.customScriptId == cid || it.id == "custom_$cid" || it.name == saved.name
                    }
                    val attId = existingAtt?.id ?: "custom_${saved.id}"
                    val decodedLs = com.btcusdt.lab.engine.LiquiditySweepEngine.decodeConfigComment(saved.code)
                    val decodedEma = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(saved.code)
                    val mParams = NoWickMatrixEngine.parsePresetParamsFromPine(saved.code)
                    if (decodedEma != null) {
                        activateFiveEmaScript(attId, decodedEma.first, decodedEma.second, saved.name)
                    } else if (decodedLs != null) {
                        activateLiquiditySweepScript(attId, decodedLs.first, decodedLs.second)
                    } else if (mParams.isNotEmpty()) {
                        activateMatrixScript(attId, saved.name, saved.code, mParams, saved.id)
                    } else {
                        activateCustomPineVm(attId, saved.name, saved.subtitle, saved.code, saved.id)
                    }
                }
            }
        }
    }

    fun attachScriptToChartFromDropdown(optionId: String) {
        selectScriptForStatsAndChart(optionId)
    }

    fun openChartScriptSettings(scriptId: String) {
        _uiState.update { it.copy(settingsTargetChartScriptId = scriptId) }
    }

    fun dismissChartScriptSettings() {
        _uiState.update { it.copy(settingsTargetChartScriptId = null) }
    }

    fun applyChartScriptSettings(
        scriptId: String,
        updatedValues: Map<String, String>,
        jumpToLatestTrade: Boolean = false
    ) {
        val st = _uiState.value
        val script = st.chartScripts.firstOrNull { it.id == scriptId } ?: return
        if (scriptId == "ind_ema_ribbon") {
            _uiState.update { it.copy(settingsTargetChartScriptId = null, snackbarMessage = "Updated EMA Ribbon settings") }
            return
        }
        viewModelScope.launch {
            val newCode = if (script.pineCode.isNotBlank() && updatedValues.isNotEmpty()) {
                PineInputParser.applyPineInputs(script.pineCode, updatedValues)
            } else script.pineCode

            val nativeEma = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(script.pineCode)
            if (nativeEma != null) {
                val nextCfg = updateFiveEmaConfigFromChartInputs(nativeEma.second, updatedValues)
                val nextCode = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(nativeEma.first, nextCfg) +
                    "\n// 5 EMA Breakout (${script.name})"
                val nextSaved = script.customScriptId?.let { cid ->
                    val mapped = st.customPineScripts.map { cs -> if (cs.id == cid) cs.copy(code = nextCode) else cs }
                    loader.saveCustomPineScripts(mapped)
                    mapped
                }
                val nextScripts = _uiState.value.chartScripts.map { cs ->
                    if (cs.id == scriptId) cs.copy(pineCode = nextCode, subtitle = "Updated native 5 EMA • ${nextCfg.shortTimeframeMinutes}/${nextCfg.buyTimeframeMinutes}m") else cs
                }
                loader.saveChartScriptsState(nextScripts)
                loader.saveFiveEmaSelection(nativeEma.first, nextCfg)
                _uiState.update { cur ->
                    cur.copy(
                        customPineScripts = nextSaved ?: cur.customPineScripts,
                        fiveEmaSymbol = nativeEma.first,
                        fiveEmaConfig = nextCfg,
                        settingsTargetChartScriptId = null,
                        snackbarMessage = "Updated native 5 EMA settings; re-running…"
                    )
                }
                selectScriptForStatsAndChart("chart:$scriptId")
                return@launch
            }

            // Persist custom script changes if linked
            val updatedSavedCustom = script.customScriptId?.let { cid ->
                val mapped = st.customPineScripts.map { cs -> if (cs.id == cid) cs.copy(code = newCode) else cs }
                loader.saveCustomPineScripts(mapped)
                mapped
            }

            val resolvedMatrixParams = script.matrixParams.ifEmpty {
                NoWickMatrixEngine.parsePresetParamsFromPine(newCode)
            }
            if (resolvedMatrixParams.isNotEmpty()) {
                val baseCfg = st.noWickSearchConfig
                val nextRisk = updatedValues["riskAmount"]?.toDoubleOrNull()?.coerceIn(5.0, 10_000.0)
                    ?: NoWickMatrixEngine.parseRiskFromPine(newCode, baseCfg.riskUsdt)
                val modCfg = baseCfg.copy(riskUsdt = nextRisk)
                val updatedParams = resolvedMatrixParams.mapIndexed { idx, p ->
                    val prefix = if (resolvedMatrixParams.size > 1) "s${idx + 1}_" else ""
                    val stepV = updatedValues["${prefix}step"]?.toIntOrNull()?.coerceIn(1, 1440) ?: p.step
                    val modeV = updatedValues["${prefix}mode"] ?: updatedValues["entryMode"] ?: p.mode
                    val capV = (updatedValues["${prefix}cap"] ?: updatedValues["dailyMaxTrades"])?.toIntOrNull()?.coerceIn(0, 20) ?: p.cap
                    val stopAtrV = (updatedValues["${prefix}stopAtr"] ?: updatedValues["stopLossAtrInput"])?.toDoubleOrNull()?.coerceIn(0.2, 10.0) ?: p.stopAtr
                    val tpAtrV = updatedValues["takeProfitAtrInput"]?.toDoubleOrNull()
                    val rrV = updatedValues["${prefix}rr"]?.toDoubleOrNull()?.coerceIn(0.3, 20.0)
                        ?: if (tpAtrV != null && stopAtrV > 0.0) (tpAtrV / stopAtrV) else p.rr
                    val atrV = (updatedValues["${prefix}atrLen"] ?: updatedValues["atrLengthInput"])?.toIntOrNull()?.coerceIn(2, 100) ?: p.atrLen
                    val beOn = updatedValues["breakEvenOn"]?.equals("true", ignoreCase = true) ?: (p.beR > 0.0)
                    val beR = (updatedValues["${prefix}beR"] ?: updatedValues["breakEvenR"])?.toDoubleOrNull()?.coerceIn(0.0, 10.0)
                        ?: p.beR
                    val dirEmaV = (updatedValues["${prefix}dirEma"] ?: updatedValues["directionLength"])?.toIntOrNull()?.coerceIn(5, 500) ?: p.directionEma
                    val fastV = (updatedValues["${prefix}fastEma"] ?: updatedValues["fastEmaLengthInput"])?.toIntOrNull()?.coerceIn(2, 200) ?: p.fastEma
                    val slowV = (updatedValues["${prefix}slowEma"] ?: updatedValues["slowEmaLengthInput"])?.toIntOrNull()?.coerceIn(3, 400) ?: p.slowEma
                    val wickV = updatedValues["wickToleranceTicksInput"]?.toIntOrNull()?.coerceIn(0, 50) ?: p.wickTicks
                    val sessStr = (updatedValues["${prefix}hours"] ?: updatedValues["tradeHours"]) ?: ""
                    val sessParts = sessStr.split("-")
                    val sh = sessParts.getOrNull(0)?.take(2)?.toIntOrNull()?.coerceIn(0, 23) ?: p.startHour
                    val eh = sessParts.getOrNull(1)?.take(2)?.toIntOrNull()?.coerceIn(1, 24) ?: p.endHour
                    p.copy(
                        step = stepV, mode = modeV, cap = capV, stopAtr = stopAtrV, rr = rrV, atrLen = atrV,
                        beR = if (prefix.isEmpty() && !beOn) 0.0 else beR,
                        directionEma = dirEmaV, fastEma = fastV, slowEma = slowV, wickTicks = wickV,
                        startHour = sh, endHour = eh
                    )
                }
                val isSingle = NoWickMatrixEngine.parseCombinedSingleModeFromPine(newCode)
                val (barsByStep, minuteArch) = ensureMatrixArchivesFor(updatedParams)
                val rawLegs = withContext(Dispatchers.Default) {
                    NoWickMatrixEngine.evaluateCombinedFullLegs(st.hourlyCandles, updatedParams, modCfg, barsByStep = barsByStep, singleMode = isSingle, minuteArchive = minuteArch)
                }
                val (positions, openCnt) = TradeAccounting.groupPositions(rawLegs)
                val stats = TradeAccounting.computeStats(positions, openPositions = openCnt)
                val updatedAttachment = script.copy(
                    pineCode = newCode,
                    visible = true,
                    positions = positions,
                    openLegs = rawLegs.filter { !it.isClosed },
                    stats = stats,
                    isMatrixPreset = true,
                    matrixParams = updatedParams,
                    subtitle = if (updatedParams.size == 1) updatedParams.first().label else "${updatedParams.size} sleeves • risk $${nextRisk.toInt()}"
                )
                val nextList = _uiState.value.chartScripts
                    .map { cs -> if (cs.id == scriptId) updatedAttachment else if (cs.kind == "strategy") cs.copy(visible = false) else cs }
                val latestPos = if (jumpToLatestTrade) positions.lastOrNull() else null
                _uiState.update { cur ->
                    cur.copy(
                        customPineScripts = updatedSavedCustom ?: cur.customPineScripts,
                        layers = cur.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true),
                        settingsTargetChartScriptId = null,
                        focusedPosition = latestPos ?: cur.focusedPosition,
                        jumpToTimeMs = latestPos?.let { (it.entryMs + it.exitMs) / 2L } ?: cur.jumpToTimeMs,
                        jumpNonce = if (latestPos != null) cur.jumpNonce + 1 else cur.jumpNonce,
                        snackbarMessage = "Updated '${script.name}': ${positions.size} trades (${stats.reportedNet.let { if (it >= 0) "+$${"%.0f".format(it)}" else "-$${"%.0f".format(-it)}" }})"
                    )
                }
                syncStateFromVisibleScripts(nextList, _uiState.value, primaryScriptOverride = updatedAttachment, resetZones = true)
            } else {
                // Pine v6 script / Four-Zone template settings update
                val parsed = PineInputParser.parsePineInputs(newCode)
                val vmCandles = st.displayCandles.ifEmpty { st.hourlyCandles }
                val stepMin = st.activeTimeframe.minutes.coerceAtLeast(1)
                val result = runCatching {
                    pineTsEngine.runScript(
                        code = newCode,
                        candles = vmCandles,
                        stepMinutes = stepMin,
                        marketSymbol = st.activeSymbol.symbol,
                        useMagnifier = st.barMagnifierEnabled
                    ) { _, _ -> }
                }.getOrNull()
                val rawLegs = result?.rawLegs ?: emptyList()
                val (positions, openCnt) = TradeAccounting.groupPositions(rawLegs)
                val stats = TradeAccounting.computeStats(positions, openPositions = openCnt, brokerEngineDrawdown = result?.maxDrawdown)
                val updatedAttachment = script.copy(
                    pineCode = newCode,
                    visible = true,
                    positions = positions,
                    openLegs = rawLegs.filter { !it.isClosed },
                    stats = stats
                )
                val nextList = _uiState.value.chartScripts.map { if (it.id == scriptId) updatedAttachment else it }
                val latestPos = if (jumpToLatestTrade) positions.lastOrNull() else null
                _uiState.update { cur ->
                    cur.copy(
                        customPineScripts = updatedSavedCustom ?: cur.customPineScripts,
                        savedPineCode = if (cur.activeCustomScriptId == script.customScriptId) newCode else cur.savedPineCode,
                        parsedPineInputs = if (cur.activeCustomScriptId == script.customScriptId) parsed else cur.parsedPineInputs,
                        pineInputValues = if (cur.activeCustomScriptId == script.customScriptId) parsed.associate { it.variable to it.value } else cur.pineInputValues,
                        settingsTargetChartScriptId = null,
                        focusedPosition = latestPos ?: cur.focusedPosition,
                        jumpToTimeMs = latestPos?.let { (it.entryMs + it.exitMs) / 2L } ?: cur.jumpToTimeMs,
                        jumpNonce = if (latestPos != null) cur.jumpNonce + 1 else cur.jumpNonce,
                        snackbarMessage = "Re-ran '${script.name}' (${positions.size} entries)"
                    )
                }
                syncStateFromVisibleScripts(nextList, _uiState.value)
            }
        }
    }

    fun dismissPendingApplyPreset() {
        _uiState.update { it.copy(pendingApplyPreset = null) }
    }

    fun saveMatrixPresetToLibrary(name: String, id: String, isCombined: Boolean, summary: String, pineCode: String) {
        val item = SavedMatrixPreset(
            id = id,
            name = name,
            isCombined = isCombined,
            summary = summary,
            pineCode = pineCode,
            savedAtMs = System.currentTimeMillis()
        )
        val updated = _uiState.value.savedMatrixPresets.filterNot { it.id == id } + item
        loader.saveSavedMatrixPresets(updated)
        _uiState.update {
            it.copy(savedMatrixPresets = updated, snackbarMessage = "Saved '$name' to preset library")
        }
    }

    fun deleteSavedMatrixPreset(id: String) {
        val updated = _uiState.value.savedMatrixPresets.filterNot { it.id == id }
        loader.saveSavedMatrixPresets(updated)
        _uiState.update { it.copy(savedMatrixPresets = updated) }
    }

    fun exportNoWickCandidatePine(candidate: NoWickCandidateResult) {
        viewModelScope.launch {
            val baseTemplate = runCatching {
                loader.loadPineAssetContent("strategies/No-Wick-Retest-Backtest.pine")
            }.getOrDefault("//@version=6\nstrategy(\"No-Wick Matrix Preset\", overlay=true)")
            val p = candidate.preset
            val code = if (p != null) {
                NoWickMatrixEngine.buildPresetPineCode(baseTemplate, p, _uiState.value.noWickSearchConfig)
            } else {
                baseTemplate
            }
            _uiState.update {
                it.copy(
                    selectedPineAssetCode = code,
                    destination = WorkspaceDestination.PINE_VIEWER,
                    snackbarMessage = "Loaded Matrix Rank #${candidate.rank} Pine preset"
                )
            }
        }
    }

    // --- Journal Actions ---

    fun addJournalNote(dateKey: String, title: String, body: String, tag: String) {
        if (title.isBlank() && body.isBlank()) return
        val note = JournalNote(
            id = UUID.randomUUID().toString(),
            dateKey = dateKey,
            title = title.ifBlank { "Session Note" },
            body = body.trim(),
            tag = tag,
            updatedMs = System.currentTimeMillis()
        )
        val next = listOf(note) + _uiState.value.journalNotes
        loader.saveJournalNotes(next)
        _uiState.update { it.copy(journalNotes = next, snackbarMessage = "Saved journal note") }
    }

    fun deleteJournalNote(id: String) {
        val next = _uiState.value.journalNotes.filterNot { it.id == id }
        loader.saveJournalNotes(next)
        _uiState.update { it.copy(journalNotes = next) }
    }

    // --- Tokyo Alerts Actions ---

    fun updateTokyoConfig(transform: (TokyoAlertsConfig) -> TokyoAlertsConfig) {
        _uiState.update { it.copy(tokyoConfig = transform(it.tokyoConfig), tokyoAlertError = null) }
    }

    fun toggleMacWatchdog(enabled: Boolean) {
        TokyoBackgroundScheduler.setWatchdogEnabled(getApplication(), enabled)
        val times = _uiState.value.macWatchdogTimes
        _uiState.update {
            it.copy(
                macWatchdogEnabled = enabled,
                snackbarMessage = if (enabled) "Mac-Offline Watchdog armed for $times IST" else "Mac-Offline Watchdog paused"
            )
        }
    }

    fun updateMacWatchdogTimes(raw: String) {
        val canonical = TokyoBackgroundScheduler.setWatchdogTimesIst(getApplication(), raw)
        _uiState.update {
            it.copy(
                macWatchdogTimes = canonical,
                macWatchdogStatus = "Scheduled for $canonical IST weekdays",
                snackbarMessage = "Watchdog times saved: $canonical IST"
            )
        }
    }

    fun runMacWatchdogNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(macWatchdogChecking = true) }
            val (msg, snap) = TokyoBackgroundScheduler.runMacWatchdogCheck(getApplication(), forceNotifyOnOffline = true)
            _uiState.update {
                it.copy(
                    macWatchdogChecking = false,
                    macWatchdogStatus = msg,
                    tokyoSnapshot = snap ?: it.tokyoSnapshot,
                    snackbarMessage = msg
                )
            }
        }
    }

    fun updatePreSessionTimes(raw: String) {
        val canonical = TokyoBackgroundScheduler.setPreSessionTimesIst(getApplication(), raw)
        _uiState.update {
            it.copy(
                preSessionTimes = canonical,
                preSessionStatus = "Scheduled at $canonical IST",
                snackbarMessage = "Pre-session health times saved: $canonical IST"
            )
        }
    }

    fun togglePreSessionNotifyHealthy(enabled: Boolean) {
        TokyoBackgroundScheduler.setPreSessionNotifyHealthy(getApplication(), enabled)
        _uiState.update { it.copy(preSessionNotifyHealthy = enabled) }
    }

    fun runPreSessionHealthNow() {
        viewModelScope.launch {
            val msg = TokyoBackgroundScheduler.runPreSessionHealthCheck(getApplication(), forceNotify = true)
            _uiState.update { it.copy(preSessionStatus = msg, snackbarMessage = msg) }
        }
    }

    fun triggerPanicDialogFromWidget() {
        _uiState.update {
            it.copy(
                destination = WorkspaceDestination.MT5_LIVE,
                openPanicDialogNonce = it.openPanicDialogNonce + 1
            )
        }
        syncMt5Now()
    }

    fun clearPanicReport() {
        _uiState.update { it.copy(panicFlatReport = null) }
    }

    fun executePanicFlatAndPauseAll() {
        val cfg = _uiState.value.mt5Config
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningPanicFlat = true, panicFlatReport = null) }
            val result = com.btcusdt.lab.engine.PanicFlatCoordinator.execute(
                pauseAutoTrader = {
                    if (!cfg.useLocalBridge) false
                    else metaApiClient.updateAutoConfig(cfg, armed = false, dryRun = null, riskUsd = null, triggerSync = false).isSuccess
                },
                fetchSnapshot = { metaApiClient.fetchSnapshot(cfg, historyDays = 1) },
                cancelOrder = { ord -> metaApiClient.cancelOrder(cfg, ord.id) },
                closePosition = { pos -> metaApiClient.closePosition(cfg, pos.id, pos.volume) }
            )
            val finalSnap = metaApiClient.fetchSnapshot(cfg, historyDays = 30)
            val finalAuto = if (cfg.useLocalBridge) metaApiClient.fetchAutoStatus(cfg) else null
            _uiState.update {
                it.copy(
                    isRunningPanicFlat = false,
                    mt5Snapshot = finalSnap,
                    mt5AutoStatus = finalAuto ?: it.mt5AutoStatus,
                    panicFlatReport = result.summary,
                    snackbarMessage = result.summary
                )
            }
        }
    }

    fun exportWorkspaceBackupJson(excludeSecrets: Boolean = true): String {
        val prefs = com.btcusdt.lab.data.WorkspaceBackupManager.prefs(getApplication())
        return com.btcusdt.lab.data.WorkspaceBackupManager.exportToJson(prefs, excludeSecrets = excludeSecrets)
    }

    fun restoreWorkspaceBackupJson(rawJson: String) {
        val prefs = com.btcusdt.lab.data.WorkspaceBackupManager.prefs(getApplication())
        val res = com.btcusdt.lab.data.WorkspaceBackupManager.restoreFromJson(prefs, rawJson)
        if (res.isSuccess) {
            reloadAfterWorkspaceRestore(res.getOrDefault(0))
        } else {
            _uiState.update { it.copy(snackbarMessage = "Restore failed: ${res.exceptionOrNull()?.message}") }
        }
    }

    fun reloadAfterWorkspaceRestore(restoredCount: Int = 0) {
        val ctx = getApplication<Application>().applicationContext
        val sym = _uiState.value.activeSymbol.symbol
        _uiState.update {
            it.copy(
                themeMode = loader.loadThemeMode(),
                timezoneMode = loader.loadTimezoneMode(),
                activeTimeframe = loader.loadTimeframe(),
                chartType = loader.loadChartType(),
                layers = loader.loadLayers(),
                mt5Config = loader.loadMt5Config(),
                userDrawings = loader.loadUserDrawings(sym),
                priceAlerts = loader.loadPriceAlerts(sym),
                tokyoConfig = loader.loadTokyoAlertsConfig(),
                tokyoSnapshot = loader.loadTokyoSnapshot(),
                journalNotes = loader.loadJournalNotes(),
                customPineScripts = loader.loadCustomPineScripts(),
                savedMatrixPresets = loader.loadSavedMatrixPresets(),
                customThemePalette = loader.loadCustomThemePalette(),
                priceTouchEnabled = PriceTouchNotifier.isEnabled(ctx),
                snackbarMessage = if (restoredCount > 0) "Restored $restoredCount workspace settings" else "Workspace reloaded"
            )
        }
        TokyoBackgroundScheduler.scheduleAll(ctx)
    }

    fun saveTokyoConfig() {
        val cfg = _uiState.value.tokyoConfig
        runCatching {
            TokyoPlanEngine.validateConfig(cfg)
            loader.saveTokyoAlertsConfig(cfg)
        }.onSuccess {
            TokyoBackgroundScheduler.scheduleAll(getApplication())
            _uiState.update {
                it.copy(
                    tokyoAlertError = null,
                    snackbarMessage = "Saved Tokyo–London B/C alert profile (${cfg.brokerSymbol}) & scheduled exact alarm"
                )
            }
        }.onFailure { err ->
            _uiState.update { it.copy(tokyoAlertError = err.message ?: "Invalid alert profile") }
        }
    }

    fun importPineInputsToTokyoAlerts() {
        val editorZones = _uiState.value.editorConfig.zones
        val zB = editorZones.firstOrNull { it.zone == "B" }
        val zC = editorZones.firstOrNull { it.zone == "C" }
        _uiState.update { st ->
            st.copy(
                tokyoConfig = st.tokyoConfig.copy(
                    bufferPoints = st.editorConfig.bufferPoints,
                    bEnabled = zB?.enabled ?: st.tokyoConfig.bEnabled,
                    bEntryFib = zB?.entryRatio ?: st.tokyoConfig.bEntryFib,
                    bStopFib = zB?.stopRatio ?: st.tokyoConfig.bStopFib,
                    bTargetFib = zB?.targetRatio ?: st.tokyoConfig.bTargetFib,
                    bBreakEvenR = zB?.breakEvenR ?: st.tokyoConfig.bBreakEvenR,
                    bExpiryMinutes = zB?.expiryMinutes ?: st.tokyoConfig.bExpiryMinutes,
                    cEnabled = zC?.enabled ?: st.tokyoConfig.cEnabled,
                    cEntryFib = zC?.entryRatio ?: st.tokyoConfig.cEntryFib,
                    cStopFib = zC?.stopRatio ?: st.tokyoConfig.cStopFib,
                    cTargetFib = zC?.targetRatio ?: st.tokyoConfig.cTargetFib,
                    cBreakEvenR = zC?.breakEvenR ?: st.tokyoConfig.cBreakEvenR,
                    cExpiryMinutes = zC?.expiryMinutes ?: st.tokyoConfig.cExpiryMinutes
                ),
                tokyoAlertError = null,
                snackbarMessage = "Imported Zone B/C inputs from active Pine strategy"
            )
        }
    }

    fun checkLiveTokyoFormation() {
        val cfg = _uiState.value.tokyoConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingTokyoAlert = true, tokyoAlertError = null) }
            runCatching {
                TokyoPlanEngine.validateConfig(cfg)
                val now = System.currentTimeMillis()
                val formed = TokyoPlanEngine.latestClosedWeekdayFormation(now)
                val startMs = formed - 480 * 60_000L
                val endMs = formed - 1L
                val m1 = metaApiClient.fetchBridgeCandles(_uiState.value.mt5Config, "BTCUSD", 1, 1500)
                    .getOrThrow().filter { it.openTimeMs in startMs..endMs }
                require(m1.size == 480) { "FundingPips MT5 session has missing or unavailable M1 bars" }
                val snap = TokyoPlanEngine.computeSnapshot(m1, formed, now, cfg)
                loader.saveTokyoSnapshot(snap)
                snap
            }.onSuccess { snap ->
                _uiState.update {
                    it.copy(
                        isCheckingTokyoAlert = false,
                        tokyoSnapshot = snap,
                        snackbarMessage = "Computed 12:30 IST Gap & B/C limits (${snap.orders.size} active orders)"
                    )
                }
                BtcLabWidgetProvider.updateAllWidgets(getApplication())
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCheckingTokyoAlert = false,
                        tokyoAlertError = err.message ?: "Formation check failed"
                    )
                }
            }
        }
    }

    // --- Real File Exports (SAF CreateDocument) ---

    fun requestExportTradesCsv() {
        val st = _uiState.value
        val tz = st.timezoneMode
        val filtered = st.allPositions.filter { it.zone in st.includedZones }
        val sb = StringBuilder()
        sb.appendLine("#,Order,Side,EntryTime,ExitTime,Entry,Exit,ExitReason,SizeBTC,Notional,NetPnL,ReturnPct,RMultiple,MFE,MAE,DurationMin,BrokerPnL")
        filtered.forEachIndexed { idx, p ->
            val notional = p.entryPrice * p.originalSize
            val retPct = if (notional > 0.0) (p.reportedPnl / notional) * 100.0 else 0.0
            val rMult = p.reportedPnl / 100.0
            sb.append(idx + 1).append(',')
                .append('"').append(p.id).append("\",")
                .append(if (p.side == "BUY") "Long" else "Short").append(',')
                .append('"').append(RepoDataLoader.formatTimestamp(p.entryMs, tz)).append("\",")
                .append('"').append(RepoDataLoader.formatTimestamp(p.exitMs, tz)).append("\",")
                .append("%.2f".format(p.entryPrice)).append(',')
                .append("%.2f".format(p.exitPrice)).append(',')
                .append('"').append(p.outcome.label).append(" (").append(p.rawComment).append(")\",")
                .append("%.5f".format(p.originalSize)).append(',')
                .append("%.2f".format(notional)).append(',')
                .append("%.2f".format(p.reportedPnl)).append(',')
                .append("%.4f".format(retPct)).append(',')
                .append("%.2f".format(rMult)).append(',')
                .append("%.2f".format(p.mfe)).append(',')
                .append("%.2f".format(p.mae)).append(',')
                .append(p.durationMinutes).append(',')
                .append("%.2f".format(p.brokerPnl)).append('\n')
        }
        _uiState.update {
            it.copy(pendingExport = ExportRequest("btcusdt-trades-17col-ledger.csv", "text/csv", sb.toString()))
        }
    }

    fun requestExportOptimizerCsv() {
        val cands = _uiState.value.optimizerCandidates
        val sb = StringBuilder()
        sb.appendLine("Rank,Name,Buffer,BE_R,AllTrades,AllNet,AllPF,AllWR,AllDD,TrainNet,ValNet,HoldoutNet")
        for (c in cands) {
            sb.append(c.rank).append(",\"").append(c.name).append("\",")
                .append(c.buffer).append(',').append(c.breakEvenR).append(',')
                .append(c.all.trades).append(',').append("%.2f".format(c.all.pnl)).append(',')
                .append("%.3f".format(c.all.pf)).append(',').append("%.2f".format(c.all.winRate)).append(',')
                .append("%.2f".format(c.all.dd)).append(',').append("%.2f".format(c.train.pnl)).append(',')
                .append("%.2f".format(c.validation.pnl)).append(',').append("%.2f".format(c.holdout.pnl)).append('\n')
        }
        _uiState.update {
            it.copy(pendingExport = ExportRequest("four-zone-optimizer-matrix.csv", "text/csv", sb.toString()))
        }
    }

    fun requestExportResearchPine() {
        val code = StrategySimulator.generatePineV6(_uiState.value.researchConfig)
        _uiState.update {
            it.copy(pendingExport = ExportRequest("Tokyo-London-Four-Zone-Variant.pine", "text/plain", code))
        }
    }

    fun requestExportNoWickCsv() {
        val list = _uiState.value.noWickCandidates
        val sb = StringBuilder()
        sb.appendLine("Rank,TimeframeMin,StartIST,EndIST,DailyCap,Trades,Wins,Losses,BE,WinRate,NetPnL,PF,MaxDD,PositiveMonths,CompleteMonths,WorstDailyLoss,Feasible")
        for (c in list) {
            sb.append(c.rank).append(',')
                .append(c.timeframeMinutes).append(',')
                .append(c.startHourIst).append(',')
                .append(c.endHourIst).append(',')
                .append(c.dailyCap).append(',')
                .append(c.trades).append(',')
                .append(c.wins).append(',')
                .append(c.losses).append(',')
                .append(c.beCount).append(',')
                .append("%.2f".format(c.winRate)).append(',')
                .append("%.2f".format(c.netPnl)).append(',')
                .append("%.3f".format(c.profitFactor)).append(',')
                .append("%.2f".format(c.maxDrawdown)).append(',')
                .append(c.positiveMonths).append(',')
                .append(c.completeMonths).append(',')
                .append("%.2f".format(c.audit.worstDailyLoss)).append(',')
                .append(c.audit.feasible).append('\n')
        }
        _uiState.update {
            it.copy(pendingExport = ExportRequest("no-wick-matrix-candidates.csv", "text/csv", sb.toString()))
        }
    }

    fun saveCurrentComboStrategy(customName: String? = null) {
        val st = _uiState.value
        val activeScript = st.chartScripts.firstOrNull { it.kind == "strategy" && it.visible }
            ?: st.chartScripts.firstOrNull { it.kind == "strategy" }
        val baseFiltered = applyAllPositionFilters(
            st.allPositions, st.excludeWeekends, st.timezoneMode,
            st.perfExcludedWeekdays, st.perfExcludedHours, st.perfSkipNewsDays, st.perfDirectionFilter
        )
        val effApplied = if (st.activeSimNativeFiveEma) baseFiltered else {
            val precApplied = TradeAccounting.applyPrecisionTuning(baseFiltered, st.hourlyCandles, st.perfSlCushionR, st.perfTpTrimR, minuteArchive = st.minuteArchive)
            TradeAccounting.applyBeOverride(precApplied, st.hourlyCandles, st.beOverrideMode, st.beLockTriggerR, st.beLockProfitR, minuteArchive = st.minuteArchive)
        }
        val tunedStats = TradeAccounting.computeStats(
            allPositions = effApplied,
            includedZones = st.includedZones,
            openPositions = st.openPositionsCount,
            brokerEngineDrawdown = null
        )
        val baseName = activeScript?.name ?: st.activeRunLabel
        val resolvedName = customName?.trim()?.takeIf { it.isNotBlank() }
            ?: "$baseName (${st.activeSymbol.displayPair})"
        val combo = com.btcusdt.lab.model.SavedComboStrategy(
            id = "combo_${System.currentTimeMillis()}",
            name = resolvedName,
            baseScriptId = activeScript?.id.orEmpty(),
            baseScriptName = baseName,
            symbol = st.activeSymbol,
            pineCode = activeScript?.pineCode.orEmpty(),
            excludedWeekdays = st.perfExcludedWeekdays,
            excludedHours = st.perfExcludedHours,
            skipNewsDays = st.perfSkipNewsDays,
            directionFilter = st.perfDirectionFilter,
            slCushionR = st.perfSlCushionR,
            tpTrimR = st.perfTpTrimR,
            beOverrideMode = st.beOverrideMode,
            beLockTriggerR = st.beLockTriggerR,
            beLockProfitR = st.beLockProfitR,
            includedZones = st.includedZones,
            excludeWeekends = st.excludeWeekends,
            netPnl = tunedStats.reportedNet,
            winRate = tunedStats.winRate,
            profitFactor = tunedStats.profitFactor,
            maxDd = tunedStats.closedDrawdown,
            tradesCount = tunedStats.closedPositions,
            createdAtMs = System.currentTimeMillis()
        )
        val updated = listOf(combo) + st.savedComboStrategies
        loader.saveComboStrategies(updated)
        _uiState.update {
            it.copy(
                savedComboStrategies = updated,
                snackbarMessage = "Saved combo '${combo.name}' to Saved Strategies",
                peakEndSummary = com.btcusdt.lab.model.PeakEndSummary(
                    title = "Combo Snapshot Saved",
                    headlineMetric = "${if (combo.netPnl >= 0) "+" else ""}${"%.0f".format(combo.netPnl)} USDT • PF ${"%.2f".format(combo.profitFactor)}",
                    badgeText = "SAVED COMBO",
                    summaryLine = "'${combo.name}' saved with ${combo.tradesCount} closed trades (${"%.1f".format(combo.winRate)}% WR, DD \$${"%.0f".format(combo.maxDd)}).",
                    disciplineNote = "Locked rules, precision tuning & BE behaviour stored together for 1-tap reload.",
                    nextActionLabel = "Open Saved",
                    nextDestination = WorkspaceDestination.SAVED_STRATEGIES,
                    isPositive = combo.netPnl >= 0.0
                )
            )
        }
    }

    fun applySavedComboStrategy(
        combo: com.btcusdt.lab.model.SavedComboStrategy,
        destination: WorkspaceDestination = WorkspaceDestination.STRATEGY_TESTER
    ) {
        loader.savePerfTuning(
            RepoDataLoader.PerfTuningPrefs(
                excludedWeekdays = combo.excludedWeekdays,
                excludedHours = combo.excludedHours,
                skipNewsDays = combo.skipNewsDays,
                directionFilter = combo.directionFilter,
                slCushionR = combo.slCushionR,
                tpTrimR = combo.tpTrimR,
                beMode = combo.beOverrideMode,
                beLockTriggerR = combo.beLockTriggerR,
                beLockProfitR = combo.beLockProfitR
            )
        )
        if (_uiState.value.activeSymbol != combo.symbol) {
            selectMarketSymbol(combo.symbol, openChartAfter = false)
        }
        val layersOn = _uiState.value.layers.copy(showTradeMarkers = true, showRiskRewardBoxes = true, showLabels = true)
        loader.saveLayers(layersOn)
        _uiState.update {
            it.copy(
                layers = layersOn,
                perfExcludedWeekdays = combo.excludedWeekdays,
                perfExcludedHours = combo.excludedHours,
                perfSkipNewsDays = combo.skipNewsDays,
                perfDirectionFilter = combo.directionFilter,
                perfSlCushionR = combo.slCushionR,
                perfTpTrimR = combo.tpTrimR,
                beOverrideMode = combo.beOverrideMode,
                beLockTriggerR = combo.beLockTriggerR,
                beLockProfitR = combo.beLockProfitR,
                includedZones = combo.includedZones,
                excludeWeekends = combo.excludeWeekends,
                destination = destination,
                snackbarMessage = "Applied '${combo.name}'"
            )
        }
        val decodedEma = com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(combo.pineCode)
        val stNow = _uiState.value
        val matchScript = stNow.chartScripts.firstOrNull {
            it.id == combo.baseScriptId || it.name == combo.baseScriptName
        }
        if (decodedEma != null) {
            val effComboCfg = decodedEma.second.copy(
                slCushionR = combo.slCushionR,
                tpTrimR = combo.tpTrimR,
                beOverrideMode = combo.beOverrideMode,
                beLockTriggerR = combo.beLockTriggerR,
                beLockProfitR = combo.beLockProfitR
            )
            _uiState.update {
                it.copy(fiveEmaSymbol = decodedEma.first, fiveEmaConfig = effComboCfg)
            }
            viewModelScope.launch {
                val arch = ensurePackedMinuteWithTail(decodedEma.first)
                val symHourly = ensureHourlyForSymbol(decodedEma.first, arch)
                val legs = withContext(Dispatchers.Default) {
                    com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, arch, effComboCfg)
                }
                val (pos, openCnt) = TradeAccounting.groupPositions(legs)
                val baseFiltered = applyAllPositionFilters(
                    pos, combo.excludeWeekends, _uiState.value.timezoneMode,
                    combo.excludedWeekdays, combo.excludedHours, combo.skipNewsDays, combo.directionFilter
                )
                val tunedStats = TradeAccounting.computeStats(baseFiltered, includedZones = combo.includedZones, openPositions = openCnt)
                val rawBase = if (effComboCfg.slCushionR > 0.0 || effComboCfg.tpTrimR > 0.0 || effComboCfg.beOverrideMode != "NONE") {
                    val bLegs = withContext(Dispatchers.Default) {
                        com.btcusdt.lab.engine.FiveEmaEngine.simulateLegs(symHourly, arch, effComboCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE"))
                    }
                    TradeAccounting.groupPositions(bLegs).first
                } else emptyList()
                val attId = matchScript?.id ?: combo.baseScriptId.ifBlank { "five_ema_${decodedEma.first.symbol}_${effComboCfg.hashCode()}" }
                val label = combo.baseScriptName.ifBlank { "EMA${effComboCfg.emaLength} ${decodedEma.first.symbol} ${effComboCfg.shortTimeframeMinutes}/${effComboCfg.buyTimeframeMinutes}m ${effComboCfg.rewardRisk}R" }
                val rawComboCfg = effComboCfg.copy(slCushionR = 0.0, tpTrimR = 0.0, beOverrideMode = "NONE")
                val overlay = ChartScriptAttachment(
                    id = attId,
                    name = label,
                    subtitle = "${tunedStats.closedPositions} trades • PF ${"%.2f".format(tunedStats.profitFactor)}",
                    kind = "strategy",
                    pineCode = com.btcusdt.lab.engine.FiveEmaEngine.encodeConfigComment(decodedEma.first, rawComboCfg) + "\n// 5 EMA Breakout ($label)",
                    visible = true,
                    showStats = true,
                    showBoxes = false,
                    isMatrixPreset = true,
                    positions = pos,
                    openLegs = legs.filter { !it.isClosed },
                    stats = tunedStats
                )
                val newScripts = _uiState.value.chartScripts
                    .filterNot { it.id == attId || it.name == label }
                    .map { if (it.kind == "strategy") it.copy(visible = false) else it } + overlay
                loader.saveChartScriptsState(newScripts)
                withContext(Dispatchers.IO) { loader.saveActivePositionsCache(label, pos) }
                val tfTarget = Timeframe.entries.firstOrNull { it.minutes == effComboCfg.shortTimeframeMinutes } ?: _uiState.value.activeTimeframe
                val chartBars = if (arch != null && arch.size > 0) withContext(Dispatchers.Default) { buildDisplayFromPackedTail(arch, tfTarget.minutes, 10_000) } else _uiState.value.displayCandles
                _uiState.update { cur ->
                    cur.copy(
                        activeSymbol = decodedEma.first,
                        activeTimeframe = tfTarget,
                        displayCandles = if (chartBars.isNotEmpty()) chartBars else cur.displayCandles,
                        hourlyCandles = symHourly,
                        activeRunLabel = label,
                        isCustomMatrixApplied = true,
                        activeSimNativeFiveEma = true,
                        activeRawFiveEmaPositions = rawBase,
                        allPositions = pos,
                        openLegs = legs.filter { !it.isClosed },
                        openPositionsCount = openCnt,
                        stats = tunedStats,
                        chartScripts = newScripts,
                        latestNonce = cur.latestNonce + 1,
                        destination = destination
                    )
                }
            }
            return
        }
        val needsActivation = matchScript != null && !matchScript.visible
        if (needsActivation) selectScriptForStatsAndChart("chart:${matchScript!!.id}")
        viewModelScope.launch {
            if (needsActivation) delay(250L)
            val refreshed = _uiState.value
            val baseFiltered = applyAllPositionFilters(
                refreshed.allPositions, combo.excludeWeekends, refreshed.timezoneMode,
                combo.excludedWeekdays, combo.excludedHours, combo.skipNewsDays, combo.directionFilter
            )
            val precApplied = TradeAccounting.applyPrecisionTuning(baseFiltered, refreshed.hourlyCandles, combo.slCushionR, combo.tpTrimR, minuteArchive = refreshed.minuteArchive)
            val beApplied = TradeAccounting.applyBeOverride(precApplied, refreshed.hourlyCandles, combo.beOverrideMode, combo.beLockTriggerR, combo.beLockProfitR, minuteArchive = refreshed.minuteArchive)
            val anyPerf = combo.excludedWeekdays.isNotEmpty() || combo.excludedHours.isNotEmpty() || combo.skipNewsDays ||
                combo.directionFilter != "BOTH" || combo.slCushionR > 0.0 || combo.tpTrimR > 0.0 || combo.beOverrideMode != "NONE"
            val newStats = TradeAccounting.computeStats(
                allPositions = beApplied,
                includedZones = combo.includedZones,
                openPositions = refreshed.openPositionsCount,
                brokerEngineDrawdown = if (combo.excludeWeekends || anyPerf) null else refreshed.brokerEngineDrawdown
            )
            _uiState.update {
                it.copy(
                    stats = newStats,
                    destination = destination,
                    snackbarMessage = "Applied '${combo.name}'"
                )
            }
        }
    }

    fun deleteSavedComboStrategy(id: String) {
        val updated = _uiState.value.savedComboStrategies.filterNot { it.id == id }
        loader.saveComboStrategies(updated)
        _uiState.update {
            it.copy(
                savedComboStrategies = updated,
                snackbarMessage = "Deleted saved combo"
            )
        }
    }

    override fun onCleared() {
        wsClient.stop()
        replayPlayJob?.cancel()
        pineTsEngine.dispose()
        super.onCleared()
    }
}

private data class EvalTemplateBundle(
    val positions: List<com.btcusdt.lab.model.AccountedPosition>,
    val openCount: Int,
    val stats: com.btcusdt.lab.model.StrategyStats,
    val liveBoxes: List<com.btcusdt.lab.model.SessionBox>,
    val livePlans: List<com.btcusdt.lab.model.ZonePlan>,
    val liveLegs: List<com.btcusdt.lab.model.RawTradeLeg>,
    val label: String
)

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
