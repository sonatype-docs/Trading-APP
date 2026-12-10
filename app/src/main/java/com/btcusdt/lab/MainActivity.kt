package com.btcusdt.lab

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.MainViewModel
import com.btcusdt.lab.ui.components.LabDrawerSheet
import com.btcusdt.lab.ui.components.ScrollableBottomDock
import com.btcusdt.lab.ui.screens.AuditScreen
import com.btcusdt.lab.ui.screens.JournalScreen
import com.btcusdt.lab.ui.screens.MarketChartScreen
import com.btcusdt.lab.ui.screens.Mt5LiveScreen
import com.btcusdt.lab.ui.screens.MatrixScreen
import com.btcusdt.lab.ui.screens.OptimizerScreen
import com.btcusdt.lab.ui.screens.PineViewerScreen
import com.btcusdt.lab.ui.screens.ResearchScreen
import com.btcusdt.lab.ui.screens.StrategyTesterScreen
import com.btcusdt.lab.ui.screens.TokyoAlertsScreen
import com.btcusdt.lab.ui.screens.VelaScreen
import com.btcusdt.lab.ui.theme.BtcLabTheme
import com.btcusdt.lab.ui.theme.LocalLabColors
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_PANIC_DIALOG = "open_panic_dialog"
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PANIC_DIALOG, false)) {
            viewModel.triggerPanicDialogFromWidget()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(EXTRA_OPEN_PANIC_DIALOG, false) == true) {
            viewModel.triggerPanicDialogFromWidget()
        }
        com.btcusdt.lab.alerts.TokyoBackgroundScheduler.ensureChannel(this)
        com.btcusdt.lab.alerts.TokyoBackgroundScheduler.scheduleAll(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4109)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            val chrome by viewModel.chromeState.collectAsStateWithLifecycle()
            val themeMode = chrome.first
            val customPalette = chrome.second
            val isFullscreen = chrome.third

            LaunchedEffect(themeMode, isFullscreen) {
                if (themeMode != ThemeMode.LIGHT) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (isFullscreen) {
                    controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
            }

            BtcLabTheme(themeMode = themeMode, customPalette = customPalette) {
                BtcLabRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun BtcLabRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lab = LocalLabColors.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // SAF CreateDocument export launcher for CSV / Pine files
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingRestorePreview by remember { mutableStateOf<com.btcusdt.lab.data.WorkspaceBackupPreview?>(null) }
    val backupExportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.exportWorkspaceBackupJson(excludeSecrets = true)
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }
    val backupImportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val preview = com.btcusdt.lab.data.WorkspaceBackupManager.inspectBackup(text)
                if (preview.valid) {
                    pendingRestoreJson = text
                    pendingRestorePreview = preview
                }
            }
        }
    }
    pendingRestorePreview?.let { prev ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingRestorePreview = null; pendingRestoreJson = null },
            title = { Text("Restore .btclab Backup") },
            text = {
                Text(
                    "Found ${prev.entryCount} settings:\n" +
                        "• ${prev.drawingsCount} drawings\n" +
                        "• ${prev.customScriptsCount} custom scripts\n" +
                        "• ${prev.notesCount} journal notes\n" +
                        "• ${prev.alertsCount} price alerts\n\n" +
                        "Restore now?"
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    pendingRestoreJson?.let { viewModel.restoreWorkspaceBackupJson(it) }
                    pendingRestorePreview = null
                    pendingRestoreJson = null
                }) { Text("Restore") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    pendingRestorePreview = null
                    pendingRestoreJson = null
                }) { Text("Cancel") }
            }
        )
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val req = state.pendingExport
        if (uri != null && req != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(req.content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Saved ${req.fileName}") }
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar("Export failed: ${err.message}") }
            }
        }
        viewModel.clearPendingExport()
    }

    LaunchedEffect(state.pendingExport) {
        state.pendingExport?.let { req ->
            exportLauncher.launch(req.fileName)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // BackHandler: close drawer first, or exit chart fullscreen, or return from secondary tabs to Market home
    BackHandler(enabled = drawerState.isOpen || state.isChartFullscreen || state.destination != WorkspaceDestination.MARKET) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            state.isChartFullscreen -> viewModel.setChartFullscreen(false)
            else -> viewModel.navigateTo(WorkspaceDestination.MARKET)
        }
    }

    if (state.isBooting) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lab.chartBg),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = lab.accentCyan)
                Spacer(Modifier.height(14.dp))
                Text("Loading 5-Year BTC/USDT Archive…", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text("Parsing 43,800+ candles & 2,861 audited positions", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
            }
        }
        return
    }

    if (state.bootError != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lab.chartBg)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Archive load error: ${state.bootError}",
                style = MaterialTheme.typography.bodyMedium,
                color = lab.bearish
            )
        }
        return
    }

    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen || state.destination != WorkspaceDestination.MARKET,
        drawerContent = {
            LabDrawerSheet(
                state = state,
                onSelectDestination = { dest ->
                    viewModel.navigateTo(dest)
                    scope.launch { drawerState.close() }
                },
                onToggleTheme = viewModel::toggleTheme,
                onToggleTimezone = viewModel::toggleTimezone,
                onSelectChartType = viewModel::setChartType,
                onSyncLive = {
                    viewModel.syncLiveBinance()
                    scope.launch { drawerState.close() }
                },
                onExportWorkspace = {
                    val today = java.time.LocalDate.now().toString().replace("-", "")
                    backupExportLauncher.launch("btclab-backup-$today.btclab")
                    scope.launch { drawerState.close() }
                },
                onImportWorkspace = {
                    backupImportLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(lab.panelBg)
                .statusBarsPadding(),
            containerColor = lab.chartBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!(state.destination == WorkspaceDestination.MARKET && state.isChartFullscreen)) {
                    val mt5OpenCnt = state.mt5Snapshot.positions.size
                    val mt5LivePnl = if (mt5OpenCnt > 0) {
                        state.mt5Snapshot.positions.sumOf { it.profit + it.swap + it.commission }
                    } else null
                    ScrollableBottomDock(
                        current = state.destination,
                        mt5LivePnl = mt5LivePnl,
                        mt5OpenCount = mt5OpenCnt,
                        onSelect = viewModel::navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (state.destination) {
                    WorkspaceDestination.MARKET -> MarketChartScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onSelectTimeframe = viewModel::selectTimeframe,
                        onSelectMarketSymbol = { sym -> viewModel.selectMarketSymbol(sym, openChartAfter = false) },
                        onSyncLive = { viewModel.syncLiveBinance(silent = false) },
                        onSelectChartType = viewModel::setChartType,
                        onUpdateLayers = viewModel::updateLayers,
                        onSelectDrawingTool = viewModel::selectDrawingTool,
                        onToggleDrawingToolbar = viewModel::toggleDrawingToolbar,
                        onAddDrawing = viewModel::addUserDrawing,
                        onClearDrawings = viewModel::clearUserDrawings,
                        onSelectTimelineRange = viewModel::selectTimelineRange,
                        onFitLatestSession = viewModel::fitLatestSession,
                        onJumpLatest = viewModel::jumpToLatest,
                        onJumpSession = viewModel::jumpToSessionTime,
                        onToggleTimezone = viewModel::toggleTimezone,
                        onToggleTheme = viewModel::toggleTheme,
                        onToggleFullscreen = viewModel::toggleChartFullscreen,
                        onClearFocusedTrade = viewModel::clearFocusedTrade,
                        onBackToTrades = { viewModel.navigateTo(WorkspaceDestination.STRATEGY_TESTER) },
                        onUpdateIndicatorSettings = viewModel::updateIndicatorSettings,
                        onStartReplay = viewModel::startReplayAt,
                        onStartReplayAtDateTime = viewModel::startReplayAtDateTime,
                        onRevealBlindReplayDate = viewModel::revealBlindReplayDate,
                        onSetReplayTargetTime = viewModel::setReplayTargetTime,
                        onJumpReplayNextDay = viewModel::jumpReplayToNextDay,
                        onExitReplay = viewModel::exitReplayMode,
                        onToggleReplayPlay = viewModel::toggleReplayPlay,
                        onStepReplay = viewModel::stepReplayForward,
                        onStepReplayBack = viewModel::stepReplayBack,
                        onJumpReplayNextSession = viewModel::jumpReplayToNextSession,
                        onSetReplaySpeed = viewModel::setReplaySpeed,
                        onSetReplayRisk = viewModel::setReplayRisk,
                        onSetReplayRr = viewModel::setReplayRr,
                        onPlacePaperOrder = viewModel::placePaperOrder,
                        onConfirmDraftOrder = viewModel::confirmDraftOrder,
                        onDiscardDraftOrder = viewModel::discardDraftOrder,
                        onDragDraftOrder = viewModel::dragDraftOrder,
                        onPlaceReplayP05Bc = viewModel::placeReplayP05BcSession,
                        onUpdatePaperSlTp = viewModel::updatePaperPositionSlTp,
                        onDragReplayOrder = viewModel::dragReplayPendingOrder,
                        onCancelReplayOrder = viewModel::cancelReplayOrder,
                        onCancelAllReplayOrders = viewModel::cancelAllReplayOrders,
                        onClosePaperPosition = viewModel::closePaperPositionNow,
                        onCloseReplayHalf = viewModel::closeReplayHalf,
                        onMoveReplayBe = viewModel::moveReplaySlToBe,
                        onReverseReplayPosition = viewModel::reverseReplayPosition,
                        onUpdateDrawing = viewModel::updateUserDrawing,
                        onUndoDrawing = viewModel::undoLastUserDrawing,
                        onToggleSnapToOhlc = viewModel::toggleSnapToOhlc,
                        onToggleMacroEvents = viewModel::toggleMacroEvents,
                        onUpdateCustomThemePalette = viewModel::updateCustomThemePalette,
                        onTogglePriceTouch = viewModel::togglePriceTouchNotifications,
                        onLoadOlderCandles = viewModel::loadOlderChartHistory,
                        onStepFocusedTrade = viewModel::stepAppliedTrade,
                        onToggleScriptsLegend = viewModel::toggleChartScriptsLegendExpanded,
                        onToggleScriptVisibility = viewModel::toggleChartScriptVisibility,
                        onToggleScriptStats = viewModel::toggleChartScriptStats,
                        onOpenScriptSettings = viewModel::openChartScriptSettings,
                        onRemoveChartScript = viewModel::removeChartScript,
                        onDismissScriptSettings = viewModel::dismissChartScriptSettings,
                        onApplyScriptSettings = viewModel::applyChartScriptSettings,
                        onAttachScriptToChart = viewModel::attachScriptToChartFromDropdown,
                        onModifyMt5Position = viewModel::modifyMt5Position,
                        onModifyMt5Order = viewModel::modifyMt5Order,
                        onCloseMt5Position = viewModel::closeMt5Position,
                        onCancelMt5Order = viewModel::cancelMt5Order,
                        onAddPriceAlert = viewModel::addPriceAlert,
                        onRemovePriceAlert = viewModel::removePriceAlert,
                        onClearPriceAlerts = viewModel::clearPriceAlerts
                    )
                    WorkspaceDestination.STRATEGY_TESTER -> StrategyTesterScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onToggleZone = viewModel::toggleZoneFilter,
                        onSetZones = viewModel::setIncludedZones,
                        onToggleExcludeWeekends = viewModel::toggleExcludeWeekends,
                        onUpdatePerfTuning = viewModel::updatePerfTuning,
                        onPushToAutoTrader = viewModel::pushActiveStrategyToAutoTrader,
                        onFocusTrade = viewModel::focusTradeOnChart,
                        onFitAllTrades = viewModel::fitAllTradesOnChart,
                        onExportCsv = viewModel::requestExportTradesCsv,
                        onSelectTemplate = viewModel::selectPineTemplate,
                        onSelectScriptDropdown = viewModel::selectScriptForStatsAndChart,
                        onUpdatePineCode = viewModel::updateSavedPineScript,
                        onRestorePineCode = viewModel::restoreOriginalTemplateScript,
                        onUpdateConfig = viewModel::updateEditorConfig,
                        onRunStrategy = viewModel::runActiveStrategy,
                        onRunMultiple = viewModel::runMultipleStrategies,
                        onApplyPreset = viewModel::applyPresetAsActive,
                        onCancelRun = viewModel::cancelStrategyRun,
                        onToggleTimezone = viewModel::toggleTimezone,
                        onOpenPineViewer = viewModel::openPineAssetViewer,
                        onUpdateLayers = viewModel::updateLayers,
                        onTogglePineTsVm = viewModel::togglePineTsVm,
                        onToggleBarMagnifier = viewModel::toggleBarMagnifier,
                        onUpdatePineInput = viewModel::updatePineInputValue,
                        onApplyDynamicInputs = viewModel::applyDynamicInputsToScript,
                        onSetHourBucketSize = viewModel::setHourBucketSize,
                        onToggleHourBucketExcluded = viewModel::toggleHourBucketExcluded,
                        onResetHourExclusions = viewModel::resetHourExclusions,
                        onSelectCustomScript = viewModel::selectCustomPineScript,
                        onAddCustomScript = viewModel::addCustomPineScript,
                        onDeleteCustomScript = viewModel::deleteCustomPineScript,
                        onSelectSymbol = { sym -> viewModel.selectMarketSymbol(sym, openChartAfter = false) },
                        onGeneratePineWithAi = viewModel::generatePineWithAi
                    )
                    WorkspaceDestination.RESEARCH -> ResearchScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onUpdateConfig = viewModel::updateResearchConfig,
                        onResetConfig = viewModel::resetResearchConfig,
                        onRunResearch = viewModel::runResearchSimulation,
                        onCancelResearch = viewModel::cancelResearchRun,
                        onRunHeatmap = viewModel::runResearchHeatmap,
                        onOpenOnMarket = viewModel::openResearchVariantOnMarket,
                        onExportPine = viewModel::requestExportResearchPine
                    )
                    WorkspaceDestination.MATRIX -> MatrixScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onUpdateConfig = viewModel::updateNoWickConfig,
                        onRunSweep = viewModel::runNoWickMatrixSweep,
                        onCancelSweep = viewModel::cancelNoWickMatrixSweep,
                        onResetConfig = viewModel::resetNoWickSearchConfig,
                        onApplyNormalPreset = viewModel::requestApplyNormalPresetToChart,
                        onApplyCombinedPreset = viewModel::requestApplyCombinedPresetToChart,
                        onConfirmApplyPreset = viewModel::confirmApplyPendingPreset,
                        onDismissApplyPreset = viewModel::dismissPendingApplyPreset,
                        onSavePresetToLibrary = viewModel::saveMatrixPresetToLibrary,
                        onDeleteSavedPreset = viewModel::deleteSavedMatrixPreset,
                        onExportCandidatePine = viewModel::exportNoWickCandidatePine,
                        onExportCsv = viewModel::requestExportNoWickCsv,
                        onSyncMinuteArchive = viewModel::syncMinuteArchiveNow,
                        onToggleForwardPreset = viewModel::toggleForwardPreset,
                        onAddForwardPresets = viewModel::addForwardPresets,
                        onSetForwardStartDate = viewModel::setForwardStartDate,
                        onSetForwardSingleMode = viewModel::setForwardSingleMode,
                        onRunForwardTest = viewModel::runForwardTest,
                        onSelectSymbol = { sym -> viewModel.selectMarketSymbol(sym, openChartAfter = false) },
                        onUpdateSweepConfig = viewModel::updateSweepMatrixConfig,
                        onResetSweepConfig = viewModel::resetSweepMatrixConfig,
                        onRunSweepMatrix = viewModel::runSweepMatrix,
                        onCancelSweepMatrix = viewModel::cancelSweepMatrix,
                        onApplySweepCandidate = { c, openChart ->
                            viewModel.applySweepCandidate(c, if (openChart) WorkspaceDestination.MARKET else WorkspaceDestination.STRATEGY_TESTER)
                        },
                        onAuditWithAi = viewModel::auditCandidatesWithAi,
                        onSelectMatrixScript = viewModel::selectMatrixScript,
                        onRunUnifiedMatrix = viewModel::runUnifiedMatrix,
                        onCancelUnifiedMatrix = viewModel::cancelUnifiedMatrix,
                        onLoadMatrixLogEntry = viewModel::loadMatrixLogEntry,
                        onDeleteMatrixLogEntry = viewModel::deleteMatrixLogEntry,
                        onSelectOptimizerCandidate = viewModel::selectOptimizerCandidate,
                        onOpenCandidateInPineEditor = viewModel::openCandidateInPineEditor,
                        onExportOptimizerCsv = viewModel::requestExportOptimizerCsv,
                        onUpdateFourZoneConfig = viewModel::updateFourZoneMatrixConfig,
                        onResetFourZoneConfig = viewModel::resetFourZoneMatrixConfig,
                        onApplyOptimizerToChart = { c -> viewModel.applyOptimizerCandidate(c, WorkspaceDestination.MARKET) },
                        onOpenOptimizerStrategyPerf = { c -> viewModel.applyOptimizerCandidate(c, WorkspaceDestination.STRATEGY_TESTER) },
                        onSaveOptimizerPreset = viewModel::saveOptimizerCandidate,
                        onLoadSavedOptimizerPreset = viewModel::openSavedOptimizerPreset
                    )
                    WorkspaceDestination.LIQUIDITY_SWEEP -> com.btcusdt.lab.ui.screens.LiquiditySweepScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onSelectSymbol = viewModel::selectLiquiditySweepSymbol,
                        onSyncArchive = viewModel::syncLiquiditySweepArchive,
                        onUpdateConfig = viewModel::updateLiquiditySweepConfig,
                        onResetToPineDefaults = viewModel::resetLiquiditySweepConfigToPineDefaults,
                        onUpdateMatrixConfig = viewModel::updateLiquiditySweepMatrixConfig,
                        onResetMatrixConfig = viewModel::resetLiquiditySweepMatrixConfig,
                        onRunSingle = viewModel::runLiquiditySweepSingle,
                        onRunMatrix = viewModel::runLiquiditySweepMatrix,
                        onRunAll3Tickers1Y1M = viewModel::runAllLiquiditySweepTickers1Y1M,
                        onCancelMatrix = viewModel::cancelLiquiditySweepMatrix,
                        onApplyCandidate = viewModel::applyLiquiditySweepCandidate,
                        onLoadCandidateInputs = { cand ->
                            viewModel.updateLiquiditySweepConfig { cand.toConfig(it) }
                            viewModel.showSnackbar("Loaded '${cand.name}' inputs")
                        },
                        onSaveCandidate = viewModel::saveLiquiditySweepCandidate,
                        onPushToLive = viewModel::pushLiquiditySweepToLive
                    )
                    WorkspaceDestination.PROP_FIRM -> com.btcusdt.lab.ui.screens.PropFirmScreen(
                        state = state,
                        sources = viewModel.availablePropFirmSources(state),
                        onSelectSource = viewModel::selectPropFirmSource,
                        onSelectPreset = viewModel::selectPropFirmPreset,
                        onUpdateConfig = viewModel::updatePropFirmConfig,
                        onRunSimulation = viewModel::runPropFirmSimulation,
                        onCancelSimulation = viewModel::cancelPropFirmSimulation,
                        onOpenDrawer = openDrawer
                    )
                    WorkspaceDestination.JOURNAL -> JournalScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onToggleTimezone = viewModel::toggleTimezone,
                        onFocusTrade = viewModel::focusTradeOnChart,
                        onAddNote = viewModel::addJournalNote,
                        onDeleteNote = viewModel::deleteJournalNote,
                        onExportCsv = viewModel::requestExportTradesCsv,
                        onSyncMt5Now = viewModel::syncMt5Now
                    )
                    WorkspaceDestination.TOKYO_ALERTS -> TokyoAlertsScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onUpdateConfig = viewModel::updateTokyoConfig,
                        onSaveProfile = viewModel::saveTokyoConfig,
                        onImportPineInputs = viewModel::importPineInputsToTokyoAlerts,
                        onCheckLiveFormation = viewModel::checkLiveTokyoFormation,
                        onNotifyFeedback = viewModel::showSnackbar
                    )
                    WorkspaceDestination.VELA -> VelaScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onSelectMarket = viewModel::selectMarketSymbol,
                        onUpdateLayers = viewModel::updateLayers,
                        onSelectDrawingTool = viewModel::selectDrawingTool,
                        onFocusDrawing = viewModel::focusDrawing,
                        onDeleteDrawing = viewModel::deleteUserDrawing,
                        onClearDrawings = viewModel::clearUserDrawings
                    )
                    WorkspaceDestination.AUDIT -> AuditScreen(
                        state = state,
                        onOpenDrawer = openDrawer
                    )
                    WorkspaceDestination.PINE_VIEWER -> PineViewerScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onSelectPineAsset = viewModel::selectPineAsset,
                        onCopyFeedback = viewModel::showSnackbar,
                        onExportPine = viewModel::requestExportPineAsset
                    )
                    WorkspaceDestination.MT5_LIVE -> Mt5LiveScreen(
                        state = state,
                        onOpenDrawer = openDrawer,
                        onUpdateConfig = viewModel::updateMt5Config,
                        onSyncNow = viewModel::syncMt5Now,
                        onPlaceOrder = viewModel::placeMt5Order,
                        onClosePosition = viewModel::closeMt5Position,
                        onCancelOrder = viewModel::cancelMt5Order,
                        onModifyPosition = viewModel::modifyMt5Position,
                        onModifyOrder = viewModel::modifyMt5Order,
                        onUpdateAutoConfig = viewModel::updateMt5AutoConfig,
                        onToggleAutoRunner = viewModel::toggleAutoRunner,
                        onToggleMacWatchdog = viewModel::toggleMacWatchdog,
                        onUpdateMacWatchdogTimes = viewModel::updateMacWatchdogTimes,
                        onRunMacWatchdogNow = viewModel::runMacWatchdogNow,
                        onUpdatePreSessionTimes = viewModel::updatePreSessionTimes,
                        onTogglePreSessionNotifyHealthy = viewModel::togglePreSessionNotifyHealthy,
                        onRunPreSessionHealthNow = viewModel::runPreSessionHealthNow,
                        onPanicFlatAndPauseAll = viewModel::executePanicFlatAndPauseAll,
                        onClearPanicReport = viewModel::clearPanicReport,
                        onToggleBrokerBasisOffset = viewModel::toggleBrokerBasisOffset
                    )
                }
            }
        }
    }

    if (state.showAiDialog) {
        var keyDraft by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        var showKeyBox by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::dismissAiDialog,
            title = {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(state.aiReportTitle.ifBlank { "AI Analysis" })
                    if (state.aiReportProvider.isNotBlank()) {
                        androidx.compose.material3.Text(
                            "Provider: ${state.aiReportProvider}",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall
                        )
                    }
                }
            },
            text = {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    if (state.aiBusy) {
                        androidx.compose.material3.LinearProgressIndicator(modifier = androidx.compose.ui.Modifier.fillMaxWidth())
                    }
                    androidx.compose.material3.Text(
                        text = state.aiReportText,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                    if (showKeyBox) {
                        androidx.compose.material3.OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { androidx.compose.material3.Text("Gemini API Key (saved on Mac)") },
                            singleLine = true,
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                        )
                        androidx.compose.material3.Button(
                            onClick = {
                                if (keyDraft.isNotBlank()) {
                                    viewModel.saveAiGeminiKey(keyDraft)
                                    showKeyBox = false
                                }
                            },
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                        ) { androidx.compose.material3.Text("Save Gemini Key") }
                    }
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showKeyBox = !showKeyBox }) {
                    androidx.compose.material3.Text(if (showKeyBox) "Hide Key" else "Gemini Key")
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::dismissAiDialog) {
                    androidx.compose.material3.Text("Close")
                }
            }
        )
    }
}
