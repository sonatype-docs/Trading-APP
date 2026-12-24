package com.btcusdt.lab.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.EconomicCalendar
import com.btcusdt.lab.engine.IndicatorSettings
import com.btcusdt.lab.engine.PaperOrderType
import com.btcusdt.lab.engine.PineInputParser
import com.btcusdt.lab.engine.StrategySimulator
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.BoxKind
import com.btcusdt.lab.alerts.PriceTouchNotifier
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.ChartScriptAttachment
import com.btcusdt.lab.model.ChartType
import com.btcusdt.lab.model.CustomThemePalette
import com.btcusdt.lab.model.LayerVisibility
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.SessionBox
import com.btcusdt.lab.model.StrategyPresetTemplate
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.Timeframe
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import com.btcusdt.lab.model.ZonePlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MarketChartScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSelectMarketSymbol: (MarketSymbol) -> Unit,
    onSyncLive: () -> Unit,
    onSelectChartType: (ChartType) -> Unit,
    onUpdateLayers: ((LayerVisibility) -> LayerVisibility) -> Unit,
    onSelectDrawingTool: (VelaDrawingTool) -> Unit,
    onToggleDrawingToolbar: () -> Unit,
    onAddDrawing: (VelaDrawing) -> Unit,
    onClearDrawings: () -> Unit,
    onSelectTimelineRange: (Int) -> Unit,
    onFitLatestSession: () -> Unit,
    onJumpLatest: () -> Unit,
    onJumpSession: (Long) -> Unit,
    onToggleTimezone: () -> Unit,
    onToggleTheme: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onClearFocusedTrade: () -> Unit = {},
    onBackToTrades: () -> Unit = {},
    onUpdateIndicatorSettings: ((IndicatorSettings) -> IndicatorSettings) -> Unit = {},
    onStartReplay: (Int?) -> Unit = {},
    onStartReplayAtDateTime: (Long?, Int, Int, Boolean, String) -> Unit = { _, _, _, _, _ -> },
    onRevealBlindReplayDate: () -> Unit = {},
    onSetReplayTargetTime: (Int, Int) -> Unit = { _, _ -> },
    onJumpReplayNextDay: () -> Unit = {},
    onExitReplay: () -> Unit = {},
    onToggleReplayPlay: () -> Unit = {},
    onStepReplay: () -> Unit = {},
    onStepReplayBack: () -> Unit = {},
    onJumpReplayNextSession: (Int) -> Unit = {},
    onSetReplaySpeed: (Int) -> Unit = {},
    onSetReplayRisk: (Double) -> Unit = {},
    onSetReplayRr: (Double) -> Unit = {},
    onPlacePaperOrder: (String, PaperOrderType, Double?, Double, Double) -> Unit = { _, _, _, _, _ -> },
    onConfirmDraftOrder: () -> Unit = {},
    onDiscardDraftOrder: () -> Unit = {},
    onDragDraftOrder: (Double?, Double?, Double?) -> Unit = { _, _, _ -> },
    onPlaceReplayP05Bc: () -> Unit = {},
    onUpdatePaperSlTp: (Double?, Double?) -> Unit = { _, _ -> },
    onDragReplayOrder: (String, Double?, Double?, Double?) -> Unit = { _, _, _, _ -> },
    onCancelReplayOrder: (String) -> Unit = {},
    onCancelAllReplayOrders: () -> Unit = {},
    onClosePaperPosition: () -> Unit = {},
    onCloseReplayHalf: () -> Unit = {},
    onMoveReplayBe: () -> Unit = {},
    onReverseReplayPosition: () -> Unit = {},
    onUpdateDrawing: (VelaDrawing) -> Unit = {},
    onUndoDrawing: () -> Unit = {},
    onToggleSnapToOhlc: () -> Unit = {},
    onToggleMacroEvents: () -> Unit = {},
    onUpdateCustomThemePalette: ((CustomThemePalette) -> CustomThemePalette) -> Unit = {},
    onTogglePriceTouch: (Boolean) -> Unit = {},
    onLoadOlderCandles: (Long) -> Unit = {},
    onStepFocusedTrade: (Int) -> Unit = {},
    onToggleScriptsLegend: () -> Unit = {},
    onToggleScriptVisibility: (String) -> Unit = {},
    onToggleScriptStats: (String) -> Unit = {},
    onOpenScriptSettings: (String) -> Unit = {},
    onRemoveChartScript: (String) -> Unit = {},
    onDismissScriptSettings: () -> Unit = {},
    onApplyScriptSettings: (String, Map<String, String>) -> Unit = { _, _ -> },
    onAttachScriptToChart: (String) -> Unit = {},
    onModifyMt5Position: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    onModifyMt5Order: (String, Double, Double?, Double?) -> Unit = { _, _, _, _ -> },
    onCloseMt5Position: (String, Double) -> Unit = { _, _ -> },
    onCancelMt5Order: (String) -> Unit = {},
    onAddPriceAlert: (Double) -> Unit = {},
    onRemovePriceAlert: (String) -> Unit = {},
    onClearPriceAlerts: () -> Unit = {}
) {
    val lab = LocalLabColors.current
    val haptic = LocalHapticFeedback.current
    val fullCandles = state.displayCandles
    val candles = remember(fullCandles, state.replayState.active, state.replayState.cursorIndex) {
        if (state.replayState.active && fullCandles.isNotEmpty()) {
            fullCandles.subList(0, (state.replayState.cursorIndex + 1).coerceIn(1, fullCandles.size))
        } else fullCandles
    }
    var tapToPlaceOrder by remember { mutableStateOf(false) }
    var showReplayLedger by remember { mutableStateOf(false) }
    var showStartReplaySheet by remember { mutableStateOf(false) }
    var showEditReplayTimeDialog by remember { mutableStateOf(false) }
    var fibCursorPos by remember { mutableStateOf<Offset?>(null) }
    var fibSnappedPoint by remember { mutableStateOf<Pair<Long, Double>?>(null) }
    LaunchedEffect(state.activeDrawingTool) {
        if (state.activeDrawingTool == VelaDrawingTool.FIBONACCI) {
            fibCursorPos = null
            fibSnappedPoint = null
        } else {
            fibCursorPos = null
            fibSnappedPoint = null
        }
    }
    val tapToPlaceRef = rememberUpdatedState(tapToPlaceOrder)

    // Chart viewport state: rightBarFloat can go up to candles.size + 100 (100 bars future space)
    var visibleBars by remember { mutableFloatStateOf(72f) }
    var rightBarFloat by remember { mutableFloatStateOf(0f) }
    var isManualY by remember { mutableStateOf(false) }
    var manualMinPrice by remember { mutableDoubleStateOf(60_000.0) }
    var manualMaxPrice by remember { mutableDoubleStateOf(65_000.0) }
    var initializedSize by remember { mutableIntStateOf(0) }
    var prevFirstCandleMs by remember { mutableLongStateOf(0L) }
    var prevLastCandleMs by remember { mutableLongStateOf(0L) }
    var prevViewportTf by remember { mutableStateOf<Timeframe?>(null) }
    var prevViewportSym by remember { mutableStateOf<MarketSymbol?>(null) }
    var nowSecMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val gestureScope = rememberCoroutineScope()
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }

    fun chartZoomBounds(totalBars: Int): Pair<Float, Float> {
        val minB = min(24f, totalBars.toFloat()).coerceAtLeast(12f)
        val maxB = min(160f, totalBars.toFloat().coerceAtLeast(24f))
        return minB to maxB
    }

    fun animateChartViewTo(targetVis: Float, targetRight: Float, resetAutoY: Boolean = false) {
        if (candles.isEmpty()) return
        val (minBars, maxBars) = chartZoomBounds(candles.size)
        val clampedVis = targetVis.coerceIn(minBars, maxBars)
        val minRight = (clampedVis * 0.85f).coerceIn(10f, max(10f, candles.size.toFloat()))
        val maxRight = candles.size + 100f
        val clampedRight = targetRight.coerceIn(minRight, maxRight)
        val startVis = visibleBars
        val startRight = rightBarFloat
        if (resetAutoY) isManualY = false
        flingJob?.cancel()
        zoomAnimJob?.cancel()
        zoomAnimJob = gestureScope.launch {
            Animatable(0f).animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
            ) {
                val t = value
                visibleBars = startVis + (clampedVis - startVis) * t
                rightBarFloat = startRight + (clampedRight - startRight) * t
            }
        }
    }

    // 1-second ticker for live next-candle countdown on right price scale
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            nowSecMs = now
            val waitMs = (1000L - (now % 1000L) + 15L).coerceIn(100L, 1050L)
            delay(waitMs)
        }
    }

    // Crosshair, hover, drawings & sheets
    var crosshairBarIndex by remember { mutableStateOf<Int?>(null) }
    var crosshairPrice by remember { mutableStateOf<Double?>(null) }
    var crosshairPlotXPx by remember { mutableFloatStateOf(0f) }
    var crosshairPlotYPx by remember { mutableFloatStateOf(-1f) }
    var pendingAlertPrice by remember { mutableStateOf<Double?>(null) }
    var showAlertsManager by remember { mutableStateOf(false) }
    var isHoverCrosshair by remember { mutableStateOf(false) }
    var activeAxisDrag by remember { mutableStateOf<String?>(null) }
    var pendingDrawingAnchor by remember { mutableStateOf<Pair<Long, Double>?>(null) }
    var radialWheelCenter by remember { mutableStateOf<Offset?>(null) }
    var showOrderBoard by remember { mutableStateOf(false) }
    var showAllTfSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showIndicatorsSheet by remember { mutableStateOf(false) }
    var showPaletteSheet by remember { mutableStateOf(false) }
    var showSessionPicker by remember { mutableStateOf(false) }
    var showSymbolMenu by remember { mutableStateOf(false) }
    var showHeartbeatDialog by remember { mutableStateOf(false) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    var mt5DragKind by remember { mutableStateOf<String?>(null) }
    var mt5DragId by remember { mutableStateOf<String?>(null) }
    var mt5DragPreviewPrice by remember { mutableStateOf<Double?>(null) }
    var mt5PendingDragConfirm by remember { mutableStateOf<Triple<String, String, Double>?>(null) }
    var mt5EditPosId by remember { mutableStateOf<String?>(null) }
    var mt5EditOrdId by remember { mutableStateOf<String?>(null) }
    val mt5SnapshotRef = rememberUpdatedState(state.mt5Snapshot)
    val mt5ConfigRef = rememberUpdatedState(state.mt5Config)

    val activeEmaLen = remember(state.chartScripts) {
        state.chartScripts.firstOrNull { it.kind == "strategy" && it.visible }?.let { cs ->
            com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(cs.pineCode)?.second?.emaLength
                ?: Regex("""\bEMA\s*(\d+)\b|^\s*(\d+)\s*EMA\b""", RegexOption.IGNORE_CASE)
                    .find(cs.name)
                    ?.let { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull() }
        }
    }
    val scriptEma = remember(candles, candles.size, candles.lastOrNull()?.close, state.activeTimeframe, state.activeSymbol, activeEmaLen) {
        if (activeEmaLen != null) StrategySimulator.computeEmaSeries(candles, activeEmaLen) else DoubleArray(0)
    }
    val ema20 = remember(candles, state.activeTimeframe, state.activeSymbol, activeEmaLen) {
        if (activeEmaLen == null) StrategySimulator.computeEmaSeries(candles, 20) else DoubleArray(0)
    }
    val ema50 = remember(candles, state.activeTimeframe, state.activeSymbol, activeEmaLen) {
        if (activeEmaLen == null) StrategySimulator.computeEmaSeries(candles, 50) else DoubleArray(0)
    }
    val ema200 = remember(candles, state.activeTimeframe, state.activeSymbol, activeEmaLen) {
        if (activeEmaLen == null) StrategySimulator.computeEmaSeries(candles, 200) else DoubleArray(0)
    }
    val atrSeries = remember(candles, state.layers.atrLength, state.layers.showAtr) {
        if (!state.layers.showAtr || candles.isEmpty()) DoubleArray(0)
        else computeWilderAtrSeries(candles, state.layers.atrLength.coerceIn(1, 200))
    }

    LaunchedEffect(candles.size, candles.firstOrNull()?.openTimeMs, candles.lastOrNull()?.openTimeMs, state.activeTimeframe, state.activeSymbol) {
        if (candles.isNotEmpty()) {
            val firstMs = candles.first().openTimeMs
            val lastMs = candles.last().openTimeMs
            val contextChanged = prevViewportTf != state.activeTimeframe || prevViewportSym != state.activeSymbol
            if (initializedSize == 0 || contextChanged) {
                prevViewportTf = state.activeTimeframe
                prevViewportSym = state.activeSymbol
                prevFirstCandleMs = firstMs
                prevLastCandleMs = lastMs
                initializedSize = candles.size
                val (minB, maxB) = chartZoomBounds(candles.size)
                visibleBars = 90f.coerceIn(minB, maxB)
                if (!state.replayState.active) {
                    rightBarFloat = candles.size.toFloat() + 6f
                }
                isManualY = false
            } else if (prevFirstCandleMs > 0L && firstMs < prevFirstCandleMs) {
                // Older candles were prepended on the left: preserve viewport timestamp without jumping back!
                val prepended = candles.indexOfFirst { it.openTimeMs >= prevFirstCandleMs }.coerceAtLeast(0)
                if (prepended > 0) {
                    rightBarFloat += prepended.toFloat()
                }
                prevFirstCandleMs = firstMs
                prevLastCandleMs = lastMs
                initializedSize = candles.size
            } else if (!state.replayState.active && lastMs > prevLastCandleMs) {
                val atRightEdge = rightBarFloat >= initializedSize - 3f
                val delta = candles.size - initializedSize
                if (atRightEdge) {
                    if (firstMs > prevFirstCandleMs && delta == 0) {
                        rightBarFloat = candles.size.toFloat() + 6f
                    } else if (delta > 0) {
                        rightBarFloat = (rightBarFloat + delta.toFloat()).coerceIn(visibleBars * 0.85f, candles.size + 100f)
                    }
                }
                prevFirstCandleMs = firstMs
                prevLastCandleMs = lastMs
                initializedSize = candles.size
            } else if (abs(candles.size - initializedSize) > 150) {
                prevFirstCandleMs = firstMs
                prevLastCandleMs = lastMs
                initializedSize = candles.size
            }
        }
    }

    LaunchedEffect(state.replayState.active, state.replayState.cursorIndex) {
        if (state.replayState.active && candles.isNotEmpty()) {
            val targetVis = visibleBars.coerceIn(24f, 120f)
            val targetRight = (state.replayState.cursorIndex + targetVis * 0.5f)
                .coerceIn(1f, candles.size + 100f)
            animateChartViewTo(targetVis, targetRight, resetAutoY = true)
        }
    }

    // Automatically request deeper historical Binance bars as user pans near left edge on intraday timeframes
    LaunchedEffect(candles.firstOrNull()?.openTimeMs, state.activeTimeframe, state.activeSymbol, state.replayState.active) {
        if (state.replayState.active) return@LaunchedEffect
        val oldestMs = candles.firstOrNull()?.openTimeMs ?: return@LaunchedEffect
        if (!state.activeTimeframe.isLiveIntraday) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { rightBarFloat - visibleBars }
            .collect { leftIdx ->
                if (leftIdx < 65f) {
                    onLoadOlderCandles(oldestMs)
                }
            }
    }

    LaunchedEffect(state.replayState.active) {
        if (!state.replayState.active) {
            tapToPlaceOrder = false
            showReplayLedger = false
            crosshairBarIndex = null
            crosshairPrice = null
            radialWheelCenter = null
        }
    }

    LaunchedEffect(state.latestNonce) {
        if (state.latestNonce > 0 && candles.isNotEmpty() && !state.replayState.active) {
            val targetVis = 60f.coerceAtMost(candles.size.toFloat().coerceAtLeast(24f))
            val targetRight = candles.size.toFloat() + 6f
            crosshairBarIndex = null
            crosshairPrice = null
            animateChartViewTo(targetVis, targetRight, resetAutoY = true)
        }
    }

    LaunchedEffect(state.jumpNonce) {
        val targetMs = state.jumpToTimeMs
        if (state.jumpNonce > 0 && targetMs != null && candles.isNotEmpty()) {
            val idx = findNearestCandleIndex(candles, targetMs)
            val targetVis = (state.jumpVisibleBars ?: 68f).coerceAtLeast(35f)
            val targetRight = (idx + targetVis * 0.65f).coerceIn(35f, candles.size + 100f)
            crosshairBarIndex = null
            crosshairPrice = null
            animateChartViewTo(targetVis, targetRight, resetAutoY = true)
        }
    }

    BackHandler(enabled = pendingDrawingAnchor != null || state.activeDrawingTool != VelaDrawingTool.CURSOR || radialWheelCenter != null || crosshairBarIndex != null || showOrderBoard) {
        when {
            pendingDrawingAnchor != null -> pendingDrawingAnchor = null
            state.activeDrawingTool != VelaDrawingTool.CURSOR -> onSelectDrawingTool(VelaDrawingTool.CURSOR)
            radialWheelCenter != null -> radialWheelCenter = null
            crosshairBarIndex != null -> {
                crosshairBarIndex = null
                crosshairPrice = null
            }
            showOrderBoard -> showOrderBoard = false
        }
    }

    val sortedBoxes = remember(state.boxes) { state.boxes.sortedBy { it.leftMs } }
    val sortedPlans = remember(state.plans) {
        state.plans.sortedWith(compareBy<ZonePlan> { it.startMs }.thenBy { it.zone })
    }
    val planById = remember(state.plans) {
        HashMap<String, ZonePlan>(state.plans.size * 2 + 1).apply {
            for (pl in state.plans) putIfAbsent(pl.id, pl)
        }
    }
    val sortedPositions = remember(state.allPositions) { state.allPositions.sortedBy { it.entryMs } }

    // Fast O(1) trigger lookup maps for Zone Boxes & Planned Orders (closed + live open legs)
    val closedById = remember(state.allPositions) {
        HashMap<String, AccountedPosition>(state.allPositions.size * 2).apply {
            for (p in state.allPositions) putIfAbsent(p.id, p)
        }
    }
    val openById = remember(state.openLegs) {
        HashMap<String, com.btcusdt.lab.model.RawTradeLeg>(state.openLegs.size * 2 + 1).apply {
            for (l in state.openLegs) putIfAbsent(l.id, l)
        }
    }
    val triggerByStartZone = remember(sortedPlans, closedById, openById) {
        HashMap<String, Long>(sortedPlans.size / 4 + 8).apply {
            for (pl in sortedPlans) {
                val trigMs = closedById[pl.id]?.entryMs ?: openById[pl.id]?.entryMs
                if (trigMs != null) {
                    put("${pl.startMs}_${pl.zone}", trigMs)
                    put("${pl.sessionMs}_${pl.zone}", trigMs)
                }
            }
        }
    }

    // Only track viewport state for the order board while the popup is actually open
    val boardPlans by remember(sortedPlans, candles) {
        derivedStateOf {
            if (!showOrderBoard || sortedPlans.isEmpty() || candles.isEmpty()) emptyList()
            else {
                val rightVisibleTimeMs = candles[rightBarFloat.roundToInt().coerceIn(0, candles.lastIndex)].openTimeMs
                var idx = lowerBoundPlans(sortedPlans, rightVisibleTimeMs + 1L) - 1
                if (idx < 0) idx = sortedPlans.lastIndex
                var latestBcSession = Long.MIN_VALUE
                var scan = idx
                while (scan >= 0) {
                    val p = sortedPlans[scan]
                    if (p.zone == "B" || p.zone == "C") {
                        latestBcSession = max(latestBcSession, p.sessionMs)
                        if (p.startMs < latestBcSession - 12 * 3_600_000L) break
                    }
                    scan--
                }
                if (latestBcSession == Long.MIN_VALUE) emptyList()
                else {
                    val lo = lowerBoundPlans(sortedPlans, latestBcSession - 3_600_000L)
                    val matched = mutableListOf<ZonePlan>()
                    for (i in lo until sortedPlans.size) {
                        val p = sortedPlans[i]
                        if (p.startMs > latestBcSession + 3_600_000L) break
                        if (p.sessionMs == latestBcSession && (p.zone == "B" || p.zone == "C")) {
                            matched.add(p)
                        }
                    }
                    matched.distinctBy { it.zone }.sortedBy { it.zone }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        val priceAxisWidthPx = with(LocalDensity.current) { 64.dp.toPx() }
        // 1. Vela Full-Width Top Chart Toolbar (<= 52dp, hidden in Fullscreen Mode)
        if (!state.isChartFullscreen) {
        Surface(color = lab.panelBg, tonalElevation = 0.dp) {
            val headerAccent = if (lab.isDark) Color.White else lab.accentCyan
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.size(32.dp).testTag("drawer_menu_button")
                ) {
                    Icon(Icons.Default.Menu, contentDescription = "Open navigation drawer", tint = lab.textPrimary, modifier = Modifier.size(19.dp))
                }

                // Symbol Switcher + Live Price Stack
                Box {
                    Column(
                        modifier = Modifier
                            .clickable { showSymbolMenu = true }
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                            .testTag("market_symbol_selector")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${state.activeSymbol.badgeIcon} ${state.activeSymbol.displayPair}",
                                style = MaterialTheme.typography.titleSmall,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = lab.accentCyan.copy(alpha = 0.14f),
                                border = BorderStroke(0.5.dp, lab.accentCyan.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = state.activeTimeframe.label,
                                    fontFamily = MonoFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = lab.accentCyan,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                            if (state.mt5Snapshot.quoteBid != null && state.mt5Snapshot.quoteAsk != null) {
                                val sp = (state.mt5Snapshot.quoteAsk - state.mt5Snapshot.quoteBid).coerceAtLeast(0.0)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Sp %.${state.activeSymbol.decimals}f".format(sp),
                                    fontFamily = MonoFont,
                                    fontSize = 8.5.sp,
                                    color = lab.textMuted,
                                    maxLines = 1
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Switch market", tint = lab.textSecondary, modifier = Modifier.size(15.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val lastPrice = state.lastSyncedPrice ?: candles.lastOrNull()?.close ?: 0.0
                            Text(
                                text = "%.${state.activeSymbol.decimals}f".format(lastPrice),
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textPrimary,
                                maxLines = 1
                            )
                            state.priceChange24hPct?.let { chg ->
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${if (chg >= 0) "+" else ""}${fmtPct(chg)}",
                                    fontFamily = MonoFont,
                                    fontSize = 9.5.sp,
                                    color = if (chg >= 0) lab.bullish else lab.bearish,
                                    maxLines = 1
                                )
                            }
                            if (state.wsConnected) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(lab.bullish)
                                        .testTag("ws_live_dot")
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showSymbolMenu,
                        onDismissRequest = { showSymbolMenu = false },
                        modifier = Modifier.background(lab.panelElevated)
                    ) {
                        MarketSymbol.entries.forEach { sym ->
                            DropdownMenuItem(
                                text = {
                                    Text("${sym.badgeIcon} ${sym.displayPair} (${sym.sourceLabel})", fontSize = 12.sp, color = lab.textPrimary)
                                },
                                onClick = {
                                    showSymbolMenu = false
                                    onSelectMarketSymbol(sym)
                                }
                            )
                        }
                    }
                }

                // Heartbeat + Refresh & Fullscreen in top-right header
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 3.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val autoSt = state.mt5AutoStatus
                    val hbUpdateMs = remember(autoSt?.lastUpdateUtc) {
                        val raw = autoSt?.lastUpdateUtc?.trim().orEmpty()
                        if (raw.isBlank()) null else runCatching {
                            val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'")
                            java.time.LocalDateTime.parse(raw, fmt).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
                        }.getOrNull()
                    }
                    val hbAgeSec = if (hbUpdateMs != null) ((System.currentTimeMillis() - hbUpdateMs) / 1000L).coerceAtLeast(0L) else 9999L
                    val mt5LiveOk = state.mt5Snapshot.account != null && state.mt5Snapshot.error == null
                    val macOnline = autoSt != null && mt5LiveOk && hbAgeSec <= 90L
                    val hbHealthy = macOnline && autoSt?.lastError.isNullOrBlank()
                    val istTodayStr = remember { java.time.Instant.now().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate().toString() }
                    val isStoppedToday = autoSt?.pauseUntilIstDate == istTodayStr || state.mt5Snapshot.eaHud?.eaStoppedToday == true
                    val isPausedAny = autoSt?.armed == false || isStoppedToday || state.mt5Snapshot.eaHud?.eaPaused == true
                    val newsActive = autoSt?.newsBlackoutActive == true
                    val hbColor = when {
                        autoSt == null -> lab.bearish
                        !hbHealthy -> lab.bearish
                        newsActive -> lab.tokyoPurple
                        isPausedAny -> lab.warningAmber
                        else -> lab.bullish
                    }
                    val hbLabel = when {
                        autoSt == null -> "OFF"
                        !mt5LiveOk || !autoSt.lastError.isNullOrBlank() || hbAgeSec > 90L -> "ERR"
                        newsActive -> "NEWS"
                        autoSt.armed == false || state.mt5Snapshot.eaHud?.eaPaused == true -> "PAUSED"
                        isStoppedToday -> "STOP DAY"
                        autoSt.parkedOrders.isNotEmpty() -> "WATCH ${autoSt.parkedOrders.size}P"
                        else -> "WATCH"
                    }
                    val pulseAlpha = if (hbHealthy && !isPausedAny) {
                        val inf = rememberInfiniteTransition(label = "hb_pulse")
                        inf.animateFloat(
                            initialValue = 0.35f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "hb_alpha"
                        ).value
                    } else 1.0f

                    val macColor = if (macOnline) lab.bullish else lab.bearish
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clickable { showHeartbeatDialog = true }
                            .padding(horizontal = 3.dp)
                            .testTag("auto_trader_heartbeat")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.testTag("mac_online_heartbeat")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(macColor)
                            )
                            Text(
                                text = if (macOnline) "MAC" else "NO MAC",
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = MonoFont,
                                    fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = macColor,
                                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(hbColor.copy(alpha = pulseAlpha))
                            )
                            Text(
                                text = hbLabel,
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = MonoFont,
                                    fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = hbColor,
                                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(Modifier.width(5.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.panelElevated,
                        border = BorderStroke(1.dp, lab.cardBorderSubtle),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(onClick = onSyncLive)
                            .testTag("sync_live_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.isLiveSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = headerAccent)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Sync live market data", tint = headerAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(Modifier.width(4.dp))

                    // Fullscreen Mode (#expand)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.panelElevated,
                        border = BorderStroke(1.dp, lab.cardBorderSubtle),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(onClick = onToggleFullscreen)
                            .testTag("expand_fullscreen_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Fullscreen chart",
                                tint = headerAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder, thickness = 1.dp)
        }

        val newsAutoSt = state.mt5AutoStatus
        val newsEndsAtMs = newsAutoSt?.newsBlackoutEndsAtMs ?: 0L
        var nowTickMs by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(newsAutoSt?.newsBlackoutActive, newsEndsAtMs) {
            while (newsAutoSt?.newsBlackoutActive == true && newsEndsAtMs > 0L) {
                nowTickMs = System.currentTimeMillis()
                if (nowTickMs >= newsEndsAtMs) break
                kotlinx.coroutines.delay(1000L)
            }
        }
        val newsStillActive = newsAutoSt?.newsBlackoutActive == true && (newsEndsAtMs == 0L || nowTickMs < newsEndsAtMs)
        if (!state.isChartFullscreen && newsStillActive) {
            val autoSt = newsAutoSt
            val endsAtMs = newsEndsAtMs
            val remSec = if (endsAtMs > nowTickMs) (endsAtMs - nowTickMs) / 1000L else 0L
            val timerLabel = if (endsAtMs > 0L) "${remSec / 60}m ${"%02d".format(remSec % 60)}s" else ""
            val pendCnt = state.mt5Snapshot.orders.size
            val openCnt = state.mt5Snapshot.positions.size
            val warnSuffix = if (pendCnt > 0 || openCnt > 0) {
                "   •   WARNING: $pendCnt pending order(s) & $openCnt open position(s) active on MT5"
            } else ""
            val bannerMsg = "⚠ NEWS BLOCK: ${autoSt?.newsBlackoutTitle?.ifBlank { "USD High-Impact News" }} — Automation & new orders paused$warnSuffix"
            Surface(
                color = lab.warningAmber.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showHeartbeatDialog = true }
                    .testTag("news_blackout_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = bannerMsg,
                        fontFamily = MonoFont,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.warningAmber,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                velocity = 28.dp
                            )
                    )
                    if (timerLabel.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = timerLabel,
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = lab.warningAmber,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = lab.warningAmber.copy(alpha = 0.55f), thickness = 1.dp)
        }
        if (!state.isChartFullscreen) {
            com.btcusdt.lab.ui.components.NoTradeWindowBanner(
                autoStatus = state.mt5AutoStatus,
                perfExcludedHours = state.perfExcludedHours,
                perfExcludedWeekdays = state.perfExcludedWeekdays,
                excludeWeekends = state.excludeWeekends,
                onClick = { showHeartbeatDialog = true }
            )
        }

        // 2. Full-bleed Vela Interactive Chart Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(lab.chartBg)
        ) {
            val density = LocalDensity.current
            val stageW = with(density) { maxWidth.toPx() }
            val stageH = with(density) { maxHeight.toPx() }
            val timeAxisHeightPx = with(density) { 26.dp.toPx() }
            val plotW = (stageW - priceAxisWidthPx).coerceAtLeast(100f)
            val plotH = (stageH - timeAxisHeightPx).coerceAtLeast(100f)

            val inspectedIdx = remember(candles, crosshairBarIndex) {
                val idx = crosshairBarIndex
                if (idx != null && idx in candles.indices) idx else candles.lastIndex
            }
            val inspectedCandle = candles.getOrNull(inspectedIdx)
            val barStepMs = state.activeTimeframe.durationMs.coerceAtLeast(60_000L)

            // Latest refs for stable pointerInput (never cancels mid-drag/pinch & zero recompositions on pan/zoom!)
            val candlesRef = rememberUpdatedState(candles)
            val activeToolRef = rememberUpdatedState(state.activeDrawingTool)
            val activeSymbolCodeRef = rememberUpdatedState(state.activeSymbol.symbol)
            val showToolbarRef = rememberUpdatedState(state.showDrawingToolbar)
            val showBoardRef = rememberUpdatedState(showOrderBoard)
            val pendingAnchorRef = rememberUpdatedState(pendingDrawingAnchor)
            val radialCenterRef = rememberUpdatedState(radialWheelCenter)
            val crosshairRef = rememberUpdatedState(crosshairBarIndex)
            val barStepMsRef = rememberUpdatedState(barStepMs)
            val snapOhlcRef = rememberUpdatedState(state.snapToOhlc)
            val drawingsRef = rememberUpdatedState(state.userDrawings)
            val replayRef = rememberUpdatedState(state.replayState)

            fun snapHighLow(curCandles: List<Candle>, barFloat: Float, rawPrice: Double): Pair<Long, Double> {
                val idx = barFloat.roundToInt().coerceIn(0, curCandles.lastIndex)
                val c = curCandles[idx]
                val dh = abs(c.high - rawPrice)
                val dl = abs(c.low - rawPrice)
                return c.openTimeMs to (if (dh <= dl) c.high else c.low)
            }

            fun snapPriceIfNeeded(curCandles: List<Candle>, barFloat: Float, rawPrice: Double): Double {
                if (!snapOhlcRef.value || curCandles.isEmpty()) return rawPrice
                val c = curCandles[barFloat.roundToInt().coerceIn(0, curCandles.lastIndex)]
                var best = c.open
                var bestDist = abs(c.open - rawPrice)
                val dh = abs(c.high - rawPrice)
                if (dh < bestDist) { bestDist = dh; best = c.high }
                val dl = abs(c.low - rawPrice)
                if (dl < bestDist) { bestDist = dl; best = c.low }
                val dc = abs(c.close - rawPrice)
                if (dc < bestDist) { best = c.close }
                return best
            }

            // Cached Paints & Formatters (zero allocations inside Canvas onDraw)
            val labelPaint = remember {
                Paint().apply {
                    isAntiAlias = true
                    typeface = Typeface.MONOSPACE
                }
            }
            val pillPaint = remember {
                Paint().apply {
                    isAntiAlias = true
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
            }
            val invPaint = remember {
                Paint().apply {
                    isAntiAlias = true
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
            }
            val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
            val chDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
            val currentPriceDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
            val tzOffset = remember(state.timezoneMode) {
                if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
            }
            val timeFmt = remember(tzOffset) { DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(tzOffset) }
            val hoverFmt = remember(tzOffset) { DateTimeFormatter.ofPattern("EEE dd MMM HH:mm").withZone(tzOffset) }

            fun currentPriceBounds(curCandles: List<Candle>): Pair<Double, Double> {
                return if (isManualY) {
                    manualMinPrice to manualMaxPrice
                } else {
                    computeAutoPriceRange(curCandles, rightBarFloat, visibleBars)
                }
            }

            fun switchToManualY(curCandles: List<Candle>) {
                if (!isManualY) {
                    val (autoMin, autoMax) = computeAutoPriceRange(curCandles, rightBarFloat, visibleBars)
                    manualMinPrice = autoMin
                    manualMaxPrice = autoMax
                    isManualY = true
                }
            }

            // Interactive Canvas (all viewport reads happen in draw phase -> zero recompositions while panning/zooming)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("market_chart_canvas")
                    .pointerInput(plotW, plotH) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val curCandles = candlesRef.value
                                if (curCandles.isEmpty()) continue
                                when (ev.type) {
                                    PointerEventType.Move, PointerEventType.Enter -> {
                                        val pt = ev.changes.firstOrNull()?.position ?: continue
                                        val isPressed = ev.changes.any { it.pressed }
                                        if (!isPressed && pt.x in 0f..plotW && pt.y in 0f..plotH) {
                                            val curLeftIdxF = rightBarFloat - visibleBars
                                            val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                            val barIdx = (curLeftIdxF + (pt.x / plotW) * visibleBars).roundToInt()
                                                .coerceIn(0, curCandles.lastIndex)
                                            crosshairBarIndex = barIdx
                                            crosshairPrice = curMaxP - (pt.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                            isHoverCrosshair = true
                                        }
                                    }
                                    PointerEventType.Exit -> {
                                        if (isHoverCrosshair) {
                                            crosshairBarIndex = null
                                            crosshairPrice = null
                                            isHoverCrosshair = false
                                        }
                                    }
                                    PointerEventType.Scroll -> {
                                        val ch = ev.changes.firstOrNull() ?: continue
                                        val scrollY = ch.scrollDelta.y
                                        if (scrollY != 0f) {
                                            val (minBars, maxBars) = chartZoomBounds(curCandles.size)
                                            val minRight = min(15f, curCandles.size.toFloat()).coerceAtLeast(1f)
                                            val maxRight = curCandles.size + 100f
                                            val frac = (ch.position.x / plotW).coerceIn(0f, 1f)
                                            val anchorBar = (rightBarFloat - visibleBars) + frac * visibleBars
                                            val factor = if (scrollY > 0f) 1.12f else 0.89f
                                            val newVis = (visibleBars * factor).coerceIn(minBars, maxBars)
                                            visibleBars = newVis
                                            rightBarFloat = (anchorBar + newVis * (1f - frac)).coerceIn(minRight, maxRight)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(plotW, plotH, priceAxisWidthPx) {
                        awaitEachGesture {
                            flingJob?.cancel()
                            zoomAnimJob?.cancel()
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val downPos = firstDown.position
                            val downTime = System.currentTimeMillis()
                            val onPriceAxis = downPos.x >= plotW
                            val onTimeAxis = !onPriceAxis && downPos.y >= plotH
                            var moved = false
                            var multiTouch = false
                            var wasMulti = false
                            var longPressTriggered = false
                            var prevPos = downPos
                            var activeDragPaperLine: String? = null
                            var activeDragPaperOrderId: String? = null
                            var activeDragPaperOrderPart: String? = null
                            var activeDragDrawingId: String? = null
                            var activeDragDrawingPart: String? = null
                            var activeDragMt5Kind: String? = null
                            var activeDragMt5Id: String? = null
                            var tapMt5PosId: String? = null
                            var tapMt5OrdId: String? = null
                            val hitTolPx = with(density) { 20.dp.toPx() }
                            run {
                                val curC = candlesRef.value
                                if (curC.isNotEmpty() && !onPriceAxis && downPos.y < plotH) {
                                    val (cMinP, cMaxP) = currentPriceBounds(curC)
                                    val leftIdx = rightBarFloat - visibleBars
                                    fun pyFor(p: Double) = (((cMaxP - p) / (cMaxP - cMinP).coerceAtLeast(1e-6)) * plotH).toFloat()
                                    fun pxFor(tMs: Long) = ((findInterpolatedIndex(curC, tMs, barStepMsRef.value) - leftIdx) / visibleBars) * plotW

                                    // 1. Check Replay SL/TP & Pending Order Entry/SL/TP line drag
                                    val rPos = replayRef.value.openPosition
                                    if (replayRef.value.active && rPos != null) {
                                        if (abs(downPos.y - pyFor(rPos.takeProfit)) < hitTolPx) activeDragPaperLine = "TP"
                                        else if (abs(downPos.y - pyFor(rPos.stopLoss)) < hitTolPx) activeDragPaperLine = "SL"
                                    }
                                    if (replayRef.value.active && activeDragPaperLine == null) {
                                        val draft = replayRef.value.draftOrder
                                        if (draft != null) {
                                            when {
                                                abs(downPos.y - pyFor(draft.entryPrice)) < hitTolPx -> {
                                                    activeDragPaperOrderId = "__DRAFT__"; activeDragPaperOrderPart = "ENTRY"
                                                }
                                                abs(downPos.y - pyFor(draft.stopLoss)) < hitTolPx -> {
                                                    activeDragPaperOrderId = "__DRAFT__"; activeDragPaperOrderPart = "SL"
                                                }
                                                abs(downPos.y - pyFor(draft.takeProfit)) < hitTolPx -> {
                                                    activeDragPaperOrderId = "__DRAFT__"; activeDragPaperOrderPart = "TP"
                                                }
                                            }
                                        }
                                        if (activeDragPaperOrderId == null) {
                                            for (ord in replayRef.value.pendingOrders) {
                                                when {
                                                    abs(downPos.y - pyFor(ord.entryPrice)) < hitTolPx -> {
                                                        activeDragPaperOrderId = ord.id; activeDragPaperOrderPart = "ENTRY"; break
                                                    }
                                                    abs(downPos.y - pyFor(ord.stopLoss)) < hitTolPx -> {
                                                        activeDragPaperOrderId = ord.id; activeDragPaperOrderPart = "SL"; break
                                                    }
                                                    abs(downPos.y - pyFor(ord.takeProfit)) < hitTolPx -> {
                                                        activeDragPaperOrderId = ord.id; activeDragPaperOrderPart = "TP"; break
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // 1b. Check Live MT5 Positions / Pending Orders SL/TP/Entry drag or tap-to-edit
                                    if (activeDragPaperLine == null) {
                                        val allowMt5Drag = true
                                        for (pos in mt5SnapshotRef.value.positions) {
                                            val sl = pos.stopLoss?.takeIf { it > 0.0 }
                                            val tp = pos.takeProfit?.takeIf { it > 0.0 }
                                            if (allowMt5Drag && sl != null && abs(downPos.y - pyFor(sl)) < hitTolPx) {
                                                activeDragMt5Kind = "POS_SL"; activeDragMt5Id = pos.id
                                                mt5DragKind = "POS_SL"; mt5DragId = pos.id; mt5DragPreviewPrice = sl
                                                break
                                            }
                                            if (allowMt5Drag && tp != null && abs(downPos.y - pyFor(tp)) < hitTolPx) {
                                                activeDragMt5Kind = "POS_TP"; activeDragMt5Id = pos.id
                                                mt5DragKind = "POS_TP"; mt5DragId = pos.id; mt5DragPreviewPrice = tp
                                                break
                                            }
                                            if (abs(downPos.y - pyFor(pos.openPrice)) < hitTolPx) {
                                                tapMt5PosId = pos.id
                                            }
                                        }
                                        if (activeDragMt5Kind == null && tapMt5PosId == null) {
                                            for (ord in mt5SnapshotRef.value.orders) {
                                                val sl = ord.stopLoss?.takeIf { it > 0.0 }
                                                val tp = ord.takeProfit?.takeIf { it > 0.0 }
                                                if (allowMt5Drag && sl != null && abs(downPos.y - pyFor(sl)) < hitTolPx) {
                                                    activeDragMt5Kind = "ORD_SL"; activeDragMt5Id = ord.id
                                                    mt5DragKind = "ORD_SL"; mt5DragId = ord.id; mt5DragPreviewPrice = sl
                                                    break
                                                }
                                                if (allowMt5Drag && tp != null && abs(downPos.y - pyFor(tp)) < hitTolPx) {
                                                    activeDragMt5Kind = "ORD_TP"; activeDragMt5Id = ord.id
                                                    mt5DragKind = "ORD_TP"; mt5DragId = ord.id; mt5DragPreviewPrice = tp
                                                    break
                                                }
                                                if (allowMt5Drag && abs(downPos.y - pyFor(ord.openPrice)) < hitTolPx) {
                                                    activeDragMt5Kind = "ORD_ENTRY"; activeDragMt5Id = ord.id
                                                    mt5DragKind = "ORD_ENTRY"; mt5DragId = ord.id; mt5DragPreviewPrice = ord.openPrice
                                                    tapMt5OrdId = ord.id
                                                    break
                                                }
                                            }
                                        }
                                    }
                                    // 2. Check LONG_BOX / SHORT_BOX circular handles (Entry/TP/SL)
                                    if (activeDragPaperLine == null && activeDragMt5Kind == null) {
                                        for (d in drawingsRef.value.asReversed()) {
                                            if (d.tool != VelaDrawingTool.LONG_BOX && d.tool != VelaDrawingTool.SHORT_BOX) continue
                                            val isLong = d.tool == VelaDrawingTool.LONG_BOX
                                            val x1 = pxFor(d.t1Ms)
                                            val x2 = pxFor(d.t2Ms)
                                            val lx = min(x1, x2).coerceIn(0f, plotW)
                                            val rx = max(x1, x2).coerceIn(minOf(lx + 56f, plotW), plotW)
                                            val entryP = d.p1
                                            val slDist = abs(d.p2 - entryP).coerceAtLeast(entryP * 0.002)
                                            val slP = if (isLong) min(d.p2, entryP - entryP * 0.0005) else max(d.p2, entryP + entryP * 0.0005)
                                            val tpP = d.tpPrice ?: if (isLong) entryP + slDist * 2.0 else entryP - slDist * 2.0
                                            when {
                                                hypot(downPos.x - lx, downPos.y - pyFor(entryP)) <= hitTolPx -> {
                                                    activeDragDrawingId = d.id; activeDragDrawingPart = "ENTRY"
                                                }
                                                hypot(downPos.x - rx, downPos.y - pyFor(tpP)) <= hitTolPx -> {
                                                    activeDragDrawingId = d.id; activeDragDrawingPart = "TP"
                                                }
                                                hypot(downPos.x - rx, downPos.y - pyFor(slP)) <= hitTolPx -> {
                                                    activeDragDrawingId = d.id; activeDragDrawingPart = "SL"
                                                }
                                            }
                                            if (activeDragDrawingId != null) break
                                        }
                                    }
                                }
                            }
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(firstDown.uptimeMillis, downPos)

                            while (true) {
                                val event = awaitPointerEvent()
                                val changes = event.changes
                                val activePointers = changes.count { it.pressed }
                                val curCandles = candlesRef.value
                                val (minBars, maxBars) = chartZoomBounds(curCandles.size)
                                val minRight = (visibleBars * 0.85f).coerceIn(10f, max(10f, curCandles.size.toFloat()))
                                val maxRight = curCandles.size + 100f

                                if (activePointers == 0) {
                                    if (activeDragMt5Kind != null && activeDragMt5Id != null) {
                                        val finalP = mt5DragPreviewPrice
                                        if (moved && finalP != null) {
                                            mt5PendingDragConfirm = Triple(activeDragMt5Kind!!, activeDragMt5Id!!, finalP)
                                        } else if (!moved && tapMt5OrdId != null) {
                                            mt5EditOrdId = tapMt5OrdId
                                        }
                                        mt5DragKind = null
                                        mt5DragId = null
                                        mt5DragPreviewPrice = null
                                        break
                                    }
                                    if (!moved && !multiTouch && !longPressTriggered && tapMt5PosId != null) {
                                        mt5EditPosId = tapMt5PosId
                                        break
                                    }
                                    if (!moved && !multiTouch && !longPressTriggered && replayRef.value.active && tapToPlaceRef.value && !onPriceAxis && downPos.y < plotH && curCandles.isNotEmpty()) {
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val tapPrice = curMaxP - (downPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        val curPrice = curCandles.last().close
                                        val side = if (tapPrice <= curPrice) "BUY" else "SELL"
                                        val ordType = PaperOrderType.LIMIT
                                        onPlacePaperOrder(side, ordType, tapPrice, replayRef.value.defaultRiskUsd, replayRef.value.defaultRr)
                                        tapToPlaceOrder = false
                                        break
                                    }
                                    if (!moved && !multiTouch && !longPressTriggered) {
                                        val activeTool = activeToolRef.value
                                        if (activeTool == VelaDrawingTool.FIBONACCI && !onPriceAxis && downPos.y < plotH && curCandles.isNotEmpty()) {
                                            val anchor1 = pendingAnchorRef.value
                                            val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                            val curLeftIdxF = rightBarFloat - visibleBars
                                            val elevY = (downPos.y - with(density) { 72.dp.toPx() }).coerceIn(0f, plotH)
                                            val rawP = curMaxP - (elevY / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                            val barFloat = curLeftIdxF + (downPos.x / plotW) * visibleBars
                                            val tapT = timeForInterpolatedIndex(curCandles, barFloat, barStepMsRef.value)
                                            if (anchor1 == null) {
                                                val snapped = fibSnappedPoint ?: snapHighLow(curCandles, barFloat, rawP)
                                                pendingDrawingAnchor = snapped
                                                fibSnappedPoint = tapT to rawP
                                            } else {
                                                val freePt = fibSnappedPoint ?: (tapT to rawP)
                                                onAddDrawing(
                                                    VelaDrawing(
                                                        id = UUID.randomUUID().toString(),
                                                        symbol = activeSymbolCodeRef.value,
                                                        tool = VelaDrawingTool.FIBONACCI,
                                                        t1Ms = anchor1.first,
                                                        p1 = anchor1.second,
                                                        t2Ms = freePt.first,
                                                        p2 = freePt.second
                                                    )
                                                )
                                                pendingDrawingAnchor = null
                                                fibCursorPos = null
                                                fibSnappedPoint = null
                                                onSelectDrawingTool(VelaDrawingTool.CURSOR)
                                            }
                                        } else if (activeTool != VelaDrawingTool.CURSOR && !onPriceAxis && downPos.y < plotH && curCandles.isNotEmpty()) {
                                            val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                            val curLeftIdxF = rightBarFloat - visibleBars
                                            val rawTapPrice = curMaxP - (downPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                            val barFloat = curLeftIdxF + (downPos.x / plotW) * visibleBars
                                            val tapPrice = snapPriceIfNeeded(curCandles, barFloat, rawTapPrice)
                                            val tapTimeMs = timeForInterpolatedIndex(curCandles, barFloat, barStepMsRef.value)
                                            if (activeTool.pointsNeeded == 1) {
                                                val isPosTool = activeTool == VelaDrawingTool.LONG_BOX || activeTool == VelaDrawingTool.SHORT_BOX
                                                val slOff = tapPrice * 0.008
                                                val p2Auto = when (activeTool) {
                                                    VelaDrawingTool.LONG_BOX -> tapPrice - slOff
                                                    VelaDrawingTool.SHORT_BOX -> tapPrice + slOff
                                                    else -> tapPrice
                                                }
                                                val t2Auto = if (isPosTool) tapTimeMs + barStepMsRef.value * 16L else tapTimeMs
                                                val tpAuto = when (activeTool) {
                                                    VelaDrawingTool.LONG_BOX -> tapPrice + slOff * 2.0
                                                    VelaDrawingTool.SHORT_BOX -> tapPrice - slOff * 2.0
                                                    else -> null
                                                }
                                                onAddDrawing(
                                                    VelaDrawing(
                                                        id = UUID.randomUUID().toString(),
                                                        symbol = activeSymbolCodeRef.value,
                                                        tool = activeTool,
                                                        t1Ms = tapTimeMs,
                                                        p1 = tapPrice,
                                                        t2Ms = t2Auto,
                                                        p2 = p2Auto,
                                                        tpPrice = tpAuto
                                                    )
                                                )
                                                pendingDrawingAnchor = null
                                            } else {
                                                val anchor1 = pendingAnchorRef.value
                                                if (anchor1 == null) {
                                                    pendingDrawingAnchor = tapTimeMs to tapPrice
                                                } else {
                                                    onAddDrawing(
                                                        VelaDrawing(
                                                            id = UUID.randomUUID().toString(),
                                                            symbol = activeSymbolCodeRef.value,
                                                            tool = activeTool,
                                                            t1Ms = anchor1.first,
                                                            p1 = anchor1.second,
                                                            t2Ms = tapTimeMs,
                                                            p2 = tapPrice
                                                        )
                                                    )
                                                    pendingDrawingAnchor = null
                                                }
                                            }
                                        } else {
                                            val now = System.currentTimeMillis()
                                            if (showBoardRef.value) {
                                                showOrderBoard = false
                                            } else if (showToolbarRef.value) {
                                                onToggleDrawingToolbar()
                                            } else if (now - lastTapMs < 300L) {
                                                isManualY = false
                                                if (!onPriceAxis) {
                                                    crosshairBarIndex = null
                                                    crosshairPrice = null
                                                    radialWheelCenter = null
                                                }
                                                lastTapMs = 0L
                                            } else {
                                                lastTapMs = now
                                                if (radialCenterRef.value != null) {
                                                    radialWheelCenter = null
                                                } else if (crosshairRef.value != null) {
                                                    crosshairBarIndex = null
                                                    crosshairPrice = null
                                                } else if (!onPriceAxis && downPos.y < plotH && !replayRef.value.active) {
                                                    radialWheelCenter = downPos
                                                }
                                            }
                                        }
                                    } else if (moved && activeDragPaperLine == null && activeDragDrawingId == null && !multiTouch && !onPriceAxis && !onTimeAxis && !longPressTriggered && curCandles.isNotEmpty()) {
                                        val vel = velocityTracker.calculateVelocity()
                                        val speed = hypot(vel.x, vel.y)
                                        if (speed > 140f) {
                                            val nx = vel.x / speed
                                            val ny = vel.y / speed
                                            flingJob = gestureScope.launch {
                                                var lastS = 0f
                                                Animatable(0f).animateDecay(
                                                    initialVelocity = speed,
                                                    animationSpec = exponentialDecay(frictionMultiplier = 2.4f)
                                                ) {
                                                    val ds = value - lastS
                                                    lastS = value
                                                    val dxFling = ds * nx
                                                    val dyFling = ds * ny
                                                    val barsDelta = (dxFling / plotW) * visibleBars
                                                    rightBarFloat = (rightBarFloat - barsDelta).coerceIn(minRight, maxRight)
                                                    if (isManualY) {
                                                        val span = (manualMaxPrice - manualMinPrice).coerceAtLeast(1e-6)
                                                        val deltaP = (dyFling / plotH) * span
                                                        manualMinPrice += deltaP
                                                        manualMaxPrice += deltaP
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    activeDragPaperLine = null
                                    activeDragPaperOrderId = null
                                    activeDragPaperOrderPart = null
                                    activeDragDrawingId = null
                                    activeDragDrawingPart = null
                                    activeAxisDrag = null
                                    break
                                }

                                if (activePointers >= 2) {
                                    multiTouch = true
                                    wasMulti = true
                                    moved = true
                                    radialWheelCenter = null
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)

                                    if (zoom != 1f && zoom.isFinite()) {
                                        val safeZoom = zoom.coerceIn(0.6f, 1.65f)
                                        val frac = (centroid.x / plotW).coerceIn(0f, 1f)
                                        val anchorBar = (rightBarFloat - visibleBars) + frac * visibleBars
                                        val newVis = (visibleBars / safeZoom).coerceIn(minBars, maxBars)
                                        visibleBars = newVis
                                        rightBarFloat = (anchorBar + newVis * (1f - frac)).coerceIn(minRight, maxRight)
                                    }
                                    if (pan.x != 0f) {
                                        val barsDelta = (pan.x / plotW) * visibleBars
                                        rightBarFloat = (rightBarFloat - barsDelta).coerceIn(minRight, maxRight)
                                    }
                                    if (abs(pan.y) > 0.4f && curCandles.isNotEmpty()) {
                                        switchToManualY(curCandles)
                                        val span = (manualMaxPrice - manualMinPrice).coerceAtLeast(1e-6)
                                        val deltaP = (pan.y / plotH) * span
                                        manualMinPrice += deltaP
                                        manualMaxPrice += deltaP
                                    }
                                    changes.forEach { if (it.positionChanged()) it.consume() }
                                } else {
                                    val ch = changes.firstOrNull { it.pressed } ?: break
                                    val curPos = ch.position
                                    if (wasMulti) {
                                        wasMulti = false
                                        prevPos = curPos
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(ch.uptimeMillis, curPos)
                                        if (ch.positionChanged()) ch.consume()
                                        continue
                                    }
                                    val dx = curPos.x - prevPos.x
                                    val dy = curPos.y - prevPos.y
                                    val totalDy = curPos.y - downPos.y
                                    val distFromStart = hypot(curPos.x - downPos.x, totalDy)
                                    val elapsed = System.currentTimeMillis() - downTime
                                    velocityTracker.addPosition(ch.uptimeMillis, curPos)

                                    if (!moved && elapsed > 320L && distFromStart < 18f && !onPriceAxis && !onTimeAxis && activeToolRef.value == VelaDrawingTool.CURSOR && activeDragPaperLine == null && activeDragDrawingId == null) {
                                        longPressTriggered = true
                                        radialWheelCenter = null
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }

                                    if (activeDragPaperLine != null && curCandles.isNotEmpty()) {
                                        moved = true
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val dragP = curMaxP - (curPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        if (activeDragPaperLine == "SL") onUpdatePaperSlTp(dragP, null)
                                        else onUpdatePaperSlTp(null, dragP)
                                        ch.consume()
                                    } else if (activeDragPaperOrderId != null && curCandles.isNotEmpty()) {
                                        moved = true
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val dragP = curMaxP - (curPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        if (activeDragPaperOrderId == "__DRAFT__") {
                                            when (activeDragPaperOrderPart) {
                                                "ENTRY" -> onDragDraftOrder(dragP, null, null)
                                                "SL" -> onDragDraftOrder(null, dragP, null)
                                                "TP" -> onDragDraftOrder(null, null, dragP)
                                            }
                                        } else {
                                            when (activeDragPaperOrderPart) {
                                                "ENTRY" -> onDragReplayOrder(activeDragPaperOrderId!!, dragP, null, null)
                                                "SL" -> onDragReplayOrder(activeDragPaperOrderId!!, null, dragP, null)
                                                "TP" -> onDragReplayOrder(activeDragPaperOrderId!!, null, null, dragP)
                                            }
                                        }
                                        ch.consume()
                                    } else if (activeDragMt5Kind != null && curCandles.isNotEmpty()) {
                                        moved = true
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val rawP = curMaxP - (curPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        mt5DragPreviewPrice = kotlin.math.round(rawP * 100.0) / 100.0
                                        ch.consume()
                                    } else if (activeDragDrawingId != null && curCandles.isNotEmpty()) {
                                        moved = true
                                        val d = drawingsRef.value.firstOrNull { it.id == activeDragDrawingId }
                                        if (d != null) {
                                            val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                            val curLeftIdxF = rightBarFloat - visibleBars
                                            val barFloat = curLeftIdxF + (curPos.x / plotW) * visibleBars
                                            val rawP = curMaxP - (curPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                            val dragP = snapPriceIfNeeded(curCandles, barFloat, rawP)
                                            val isLong = d.tool == VelaDrawingTool.LONG_BOX
                                            val updated = when (activeDragDrawingPart) {
                                                "ENTRY" -> {
                                                    val slDist = d.p2 - d.p1
                                                    val tpDist = (d.tpPrice ?: if (isLong) d.p1 - slDist * 2.0 else d.p1 + slDist * 2.0) - d.p1
                                                    d.copy(p1 = dragP, p2 = dragP + slDist, tpPrice = dragP + tpDist)
                                                }
                                                "TP" -> d.copy(tpPrice = dragP)
                                                else -> d.copy(p2 = dragP)
                                            }
                                            onUpdateDrawing(updated)
                                        }
                                        ch.consume()
                                    } else if (activeToolRef.value == VelaDrawingTool.FIBONACCI && !onPriceAxis && !onTimeAxis && curCandles.isNotEmpty() && (moved || distFromStart > 4f)) {
                                        moved = true
                                        val elevOffsetPx = with(density) { 72.dp.toPx() }
                                        val cx = curPos.x.coerceIn(0f, plotW)
                                        val cy = (curPos.y - elevOffsetPx).coerceIn(0f, plotH)
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val curLeftIdxF = rightBarFloat - visibleBars
                                        val barFloat = curLeftIdxF + (cx / plotW) * visibleBars
                                        val rawP = curMaxP - (cy / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        val pt = if (pendingAnchorRef.value == null) {
                                            snapHighLow(curCandles, barFloat, rawP)
                                        } else {
                                            timeForInterpolatedIndex(curCandles, barFloat, barStepMsRef.value) to rawP
                                        }
                                        fibSnappedPoint = pt
                                        fibCursorPos = Offset(cx, cy)
                                        ch.consume()
                                    } else if (longPressTriggered && curCandles.isNotEmpty()) {
                                        val curLeftIdxF = rightBarFloat - visibleBars
                                        val (curMinP, curMaxP) = currentPriceBounds(curCandles)
                                        val barIdx = (curLeftIdxF + (curPos.x / plotW) * visibleBars).roundToInt()
                                            .coerceIn(0, curCandles.lastIndex)
                                        crosshairBarIndex = barIdx
                                        crosshairPrice = curMaxP - (curPos.y / plotH).coerceIn(0f, 1f) * (curMaxP - curMinP)
                                        ch.consume()
                                    } else if (moved || distFromStart > 7f) {
                                        moved = true
                                        radialWheelCenter = null
                                        when {
                                            onPriceAxis -> {
                                                activeAxisDrag = "Y"
                                                if (curCandles.isNotEmpty()) {
                                                    switchToManualY(curCandles)
                                                    val curSpan = (manualMaxPrice - manualMinPrice).coerceAtLeast(1e-6)
                                                    val mid = (manualMaxPrice + manualMinPrice) * 0.5
                                                    val scale = exp((dy / 220f).toDouble()).coerceIn(0.75, 1.35)
                                                    val maxSpan = max(mid * 3.0, 500_000.0)
                                                    val minSpan = max(mid * 0.0003, 0.01)
                                                    val newSpan = (curSpan * scale).coerceIn(minSpan, maxSpan)
                                                    manualMinPrice = mid - newSpan * 0.5
                                                    manualMaxPrice = mid + newSpan * 0.5
                                                }
                                            }
                                            onTimeAxis -> {
                                                activeAxisDrag = "X"
                                                val scaleFactor = exp((dx / 220f).toDouble()).toFloat().coerceIn(0.75f, 1.35f)
                                                val centerBar = rightBarFloat - visibleBars * 0.5f
                                                val newVis = (visibleBars * scaleFactor).coerceIn(minBars, maxBars)
                                                visibleBars = newVis
                                                rightBarFloat = (centerBar + newVis * 0.5f).coerceIn(minRight, maxRight)
                                            }
                                            else -> {
                                                val barsDelta = (dx / plotW) * visibleBars
                                                rightBarFloat = (rightBarFloat - barsDelta).coerceIn(minRight, maxRight)
                                                if (curCandles.isNotEmpty()) {
                                                    val totalDx = curPos.x - downPos.x
                                                    if (!isManualY && abs(totalDy) > 54f && abs(totalDy) > abs(totalDx) * 1.35f) {
                                                        switchToManualY(curCandles)
                                                    }
                                                    if (isManualY) {
                                                        val span = (manualMaxPrice - manualMinPrice).coerceAtLeast(1e-6)
                                                        val deltaP = (dy / plotH) * span
                                                        manualMinPrice += deltaP
                                                        manualMaxPrice += deltaP
                                                    }
                                                }
                                            }
                                        }
                                        ch.consume()
                                    }
                                    prevPos = curPos
                                }
                            }
                        }
                    }
            ) {
                val visBars = visibleBars
                val rightIdxF = rightBarFloat.coerceIn(1f, (candles.size + 100).toFloat())
                val leftIdxF = rightIdxF - visBars
                val firstVis = leftIdxF.toInt().coerceIn(0, (candles.size - 1).coerceAtLeast(0))
                val lastVis = rightIdxF.toInt().coerceIn(0, (candles.size - 1).coerceAtLeast(0))
                val (minPrice, maxPrice) = currentPriceBounds(candles)
                val barW = plotW / visBars

                fun xForIndex(i: Float): Float = ((i - leftIdxF) / visBars) * plotW
                fun yForPrice(p: Double): Float = (((maxPrice - p) / (maxPrice - minPrice)) * plotH).toFloat()
                fun xForTime(tMs: Long): Float {
                    if (candles.isEmpty()) return 0f
                    return xForIndex(findInterpolatedIndex(candles, tMs, barStepMs))
                }

                // 0. Vela Background Watermark & Logo
                drawVelaWatermarkAndLogo(state.activeSymbol, state.activeTimeframe.label, plotW, plotH, lab)

                // 1. Dynamic TradingView-style Nice Price Grid Lines & Right Price Axis
                labelPaint.color = lab.axisText.toArgb()
                labelPaint.textSize = 9.5.sp.toPx()
                val pFmt = "%.${state.activeSymbol.decimals.coerceAtMost(2)}f"
                val priceSpan = (maxPrice - minPrice).coerceAtLeast(1e-6)
                val niceStep = computeNicePriceStep(priceSpan, targetLines = 6)
                var gridPrice = ceil(minPrice / niceStep) * niceStep
                var safetyCounter = 0
                while (gridPrice <= maxPrice && safetyCounter++ < 24) {
                    val py = yForPrice(gridPrice)
                    if (py in 10f..(plotH - 10f)) {
                        drawLine(lab.gridLine, Offset(0f, py), Offset(plotW, py), strokeWidth = 1f)
                        drawContext.canvas.nativeCanvas.drawText(
                            pFmt.format(gridPrice),
                            plotW + 4.dp.toPx(),
                            py + 3.5.dp.toPx(),
                            labelPaint
                        )
                    }
                    gridPrice += niceStep
                }
                drawLine(lab.subtleBorder, Offset(plotW, 0f), Offset(plotW, plotH), strokeWidth = 1.2f)
                drawLine(lab.subtleBorder, Offset(0f, plotH), Offset(size.width, plotH), strokeWidth = 1.2f)

                if (candles.isEmpty()) return@Canvas

                val firstBarTime = candles[firstVis].openTimeMs
                val lastBarTime = candles[lastVis].openTimeMs
                val visStartMs = firstBarTime - barStepMs * 24
                val visEndMs = lastBarTime + barStepMs * 110
                val layers = state.layers

                // 2. Session Boxes & Waiting Entry Zone Boxes (Zones stop when triggered)
                val boxStartIdx = lowerBoundBoxes(sortedBoxes, visStartMs - 48L * 3_600_000L)
                for (bi in boxStartIdx until sortedBoxes.size) {
                    val box = sortedBoxes[bi]
                    if (box.leftMs > visEndMs) break
                    if (box.rightMs < visStartMs) continue
                    val zoneLetter = when {
                        box.label.contains("A", ignoreCase = true) -> "A"
                        box.label.contains("B", ignoreCase = true) -> "B"
                        box.label.contains("C", ignoreCase = true) -> "C"
                        box.label.contains("D", ignoreCase = true) -> "D"
                        else -> ""
                    }
                    val visible = when (box.kind) {
                        BoxKind.TOKYO -> layers.showTokyo
                        BoxKind.GAP -> layers.showGap
                        BoxKind.LONDON -> layers.showLondon
                        BoxKind.ZONE_BUY -> when (zoneLetter) {
                            "A" -> layers.showZoneA
                            "B" -> layers.showZoneB
                            else -> layers.showZoneA || layers.showZoneB
                        }
                        BoxKind.ZONE_SELL -> when (zoneLetter) {
                            "C" -> layers.showZoneC
                            "D" -> layers.showZoneD
                            else -> layers.showZoneC || layers.showZoneD
                        }
                    }
                    if (!visible) continue

                    val isZoneBox = box.kind == BoxKind.ZONE_BUY || box.kind == BoxKind.ZONE_SELL
                    val effectiveRightMs = if (isZoneBox && zoneLetter.isNotEmpty()) {
                        val trigMs = triggerByStartZone["${box.leftMs}_$zoneLetter"]
                        if (trigMs != null) min(box.rightMs, max(trigMs, box.leftMs + barStepMs))
                        else box.rightMs
                    } else box.rightMs

                    val rawBx1 = xForTime(box.leftMs)
                    if (rawBx1 >= plotW) continue
                    val bx1 = rawBx1.coerceIn(-12f, plotW)
                    val bx2 = xForTime(effectiveRightMs).coerceIn(0f, plotW + 12f)
                    if (bx2 <= bx1 + 1f) continue
                    val by1 = yForPrice(box.top).coerceIn(0f, plotH)
                    val by2 = yForPrice(box.bottom).coerceIn(0f, plotH)
                    if (by2 <= by1 + 1f) continue

                    val baseColor = when (box.kind) {
                        BoxKind.TOKYO -> lab.tokyoPurple
                        BoxKind.GAP -> lab.gapAmber
                        BoxKind.LONDON -> lab.londonCyan
                        BoxKind.ZONE_BUY -> lab.zoneBuyGreen
                        BoxKind.ZONE_SELL -> lab.zoneSellTeal
                    }
                    if (layers.showFills) {
                        drawRect(
                            color = baseColor.copy(alpha = if (isZoneBox) 0.28f else 0.16f),
                            topLeft = Offset(bx1, by1),
                            size = Size(bx2 - bx1, by2 - by1)
                        )
                    }
                    drawRect(
                        color = baseColor.copy(alpha = if (isZoneBox) 0.92f else 0.85f),
                        topLeft = Offset(bx1, by1),
                        size = Size(bx2 - bx1, by2 - by1),
                        style = Stroke(width = if (isZoneBox) 2.2f else 1.8f)
                    )
                    if (layers.showLabels && (bx2 - bx1) > 26f && box.label.isNotBlank()) {
                        drawVelaPill(
                            text = box.label,
                            x = bx1 + 3f,
                            y = by1 + 9.dp.toPx(),
                            bgColor = Color.Black,
                            textColor = Color.White,
                            plotW = plotW,
                            plotH = plotH,
                            borderColor = baseColor
                        )
                    }
                }

                // 3. Planned Entry Lines & Trigger-Only SL/TP Risk-Reward Zones
                val planRrDrawnIds = HashSet<String>(16)
                if (layers.showFibonacci) {
                    val planStartIdx = lowerBoundPlans(sortedPlans, visStartMs - 48L * 3_600_000L)
                    val visiblePlans = ArrayList<ZonePlan>(8)
                    val seenPlanKeys = HashSet<String>(8)
                    for (pi in planStartIdx until sortedPlans.size) {
                        val plan = sortedPlans[pi]
                        if (plan.startMs > visEndMs) break
                        val pos = closedById[plan.id]
                        val openLeg = if (pos == null) openById[plan.id] else null
                        val maxSpanEnd = max(plan.endMs, pos?.exitMs ?: if (openLeg != null) visEndMs else plan.endMs)
                        if (maxSpanEnd < visStartMs) continue
                        val zoneOn = when (plan.zone) {
                            "A" -> layers.showZoneA
                            "B" -> layers.showZoneB
                            "C" -> layers.showZoneC
                            "D" -> layers.showZoneD
                            else -> true
                        }
                        if (!zoneOn) continue
                        if (!seenPlanKeys.add("${plan.sessionMs}_${plan.zone}")) continue
                        visiblePlans.add(plan)
                    }
                    val latestVisSession = visiblePlans.maxOfOrNull { it.sessionMs }

                    val darkPillBg = Color.Black
                    val brightBuy = Color(0xFF22C55E)
                    val brightSell = Color(0xFFEF4444)
                    val darkSlFill = Color(0xFF991B1B).copy(alpha = if (lab.isDark) 0.50f else 0.36f)
                    val darkTpFill = Color(0xFF065F46).copy(alpha = if (lab.isDark) 0.44f else 0.32f)
                    val slStroke = Color(0xFFEF4444)
                    val tpStroke = Color(0xFF10B981)

                    for (plan in visiblePlans) {
                        val pos = closedById[plan.id]
                        val openLeg = if (pos == null) openById[plan.id] else null
                        val triggerMs = pos?.entryMs ?: openLeg?.entryMs
                        val isTriggered = triggerMs != null
                        val isLatest = plan.sessionMs == latestVisSession

                        val entryCol = if (plan.isBuy) brightBuy else brightSell
                        val yEntry = yForPrice(plan.entryPrice).coerceIn(0f, plotH)

                        // A. Waiting Entry Line: shown only from startMs until triggerMs (or expiry if never triggered)
                        val waitEndMs = triggerMs?.let { min(plan.endMs.coerceAtLeast(it), it) } ?: plan.endMs
                        val xWait1 = xForTime(plan.startMs).coerceIn(0f, plotW)
                        val xWait2 = xForTime(waitEndMs).coerceIn(0f, plotW)
                        if (xWait2 > xWait1 + 1f) {
                            drawLine(entryCol, Offset(xWait1, yEntry), Offset(xWait2, yEntry), strokeWidth = 2.6f)
                            if (!isTriggered && layers.showLabels && isLatest && (xWait2 - xWait1) > 30f) {
                                val sideTag = if (plan.isBuy) "BUY" else "SELL"
                                drawVelaPill(
                                    "${plan.zone} $sideTag ${fmtPrice(plan.entryPrice)}",
                                    xWait1 + 4f,
                                    yEntry,
                                    darkPillBg,
                                    entryCol,
                                    plotW,
                                    plotH,
                                    borderColor = entryCol
                                )
                            }
                        }

                        // B. SL & TP Zones: drawn ONLY after the entry triggers (from triggerMs to exit/active)
                        if (triggerMs != null) {
                            planRrDrawnIds.add(plan.id)
                            val slLevel = if (plan.initialStopPrice > 0.0) plan.initialStopPrice else plan.stopPrice
                            val hasValidTp = plan.targetPrice > 0.0
                            val yStop = yForPrice(slLevel).coerceIn(0f, plotH)
                            val yTarget = if (hasValidTp) yForPrice(plan.targetPrice).coerceIn(0f, plotH) else yEntry

                            val tradeEndMs = pos?.exitMs ?: max(triggerMs + barStepMs * 4, candles.last().openTimeMs + barStepMs * 6)
                            val xTrig = xForTime(triggerMs).coerceIn(0f, plotW)
                            val xTradeEnd = max(xForTime(tradeEndMs).coerceIn(0f, plotW), xTrig + max(barW, 10f)).coerceAtMost(plotW)

                            if (xTradeEnd > xTrig + 1f) {
                                if (layers.showRiskRewardBoxes) {
                                    val slTop = min(yEntry, yStop)
                                    val slH = abs(yStop - yEntry).coerceAtLeast(2f)
                                    drawRect(
                                        color = darkSlFill,
                                        topLeft = Offset(xTrig, slTop),
                                        size = Size(xTradeEnd - xTrig, slH)
                                    )
                                    drawRect(
                                        color = slStroke.copy(alpha = 0.85f),
                                        topLeft = Offset(xTrig, slTop),
                                        size = Size(xTradeEnd - xTrig, slH),
                                        style = Stroke(width = 1.6f)
                                    )

                                    if (hasValidTp) {
                                        val tpTop = min(yEntry, yTarget)
                                        val tpH = abs(yTarget - yEntry).coerceAtLeast(2f)
                                        drawRect(
                                            color = darkTpFill,
                                            topLeft = Offset(xTrig, tpTop),
                                            size = Size(xTradeEnd - xTrig, tpH)
                                        )
                                        drawRect(
                                            color = tpStroke.copy(alpha = 0.82f),
                                            topLeft = Offset(xTrig, tpTop),
                                            size = Size(xTradeEnd - xTrig, tpH),
                                            style = Stroke(width = 1.6f)
                                        )
                                    }
                                }

                                drawLine(entryCol, Offset(xTrig, yEntry), Offset(xTradeEnd, yEntry), strokeWidth = 2.4f)
                                drawLine(slStroke, Offset(xTrig, yStop), Offset(xTradeEnd, yStop), strokeWidth = 2.0f, pathEffect = dashEffect)
                                if (hasValidTp) {
                                    drawLine(tpStroke, Offset(xTrig, yTarget), Offset(xTradeEnd, yTarget), strokeWidth = 2.0f, pathEffect = dashEffect)
                                }

                                if (layers.showLabels && (isLatest || (xTradeEnd - xTrig) > 36f)) {
                                    val sideTag = if (plan.isBuy) "BUY" else "SELL"
                                    val closeSpacing = abs(yStop - yEntry) < 18.dp.toPx()
                                    val slLabelX = if (closeSpacing) xTrig + 110.dp.toPx() else xTrig + 4f
                                    drawVelaPill(
                                        "${plan.zone} $sideTag ${fmtPrice(plan.entryPrice)}",
                                        xTrig + 4f,
                                        yEntry,
                                        darkPillBg,
                                        entryCol,
                                        plotW,
                                        plotH,
                                        borderColor = entryCol
                                    )
                                    drawVelaPill(
                                        "${plan.zone} SL ${fmtPrice(slLevel)}",
                                        slLabelX,
                                        yStop,
                                        darkPillBg,
                                        slStroke,
                                        plotW,
                                        plotH,
                                        borderColor = slStroke
                                    )
                                    if (hasValidTp) {
                                        drawVelaPill(
                                            "${plan.zone} TP ${fmtPrice(plan.targetPrice)}",
                                            xTrig + 4f,
                                            yTarget,
                                            darkPillBg,
                                            tpStroke,
                                            plotW,
                                            plotH,
                                            borderColor = tpStroke
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Volume Histogram
                if (layers.showVolume && firstVis <= lastVis) {
                    var maxVol = 1.0
                    for (i in firstVis..lastVis) {
                        if (candles[i].volume > maxVol) maxVol = candles[i].volume
                    }
                    val volMaxH = plotH * 0.16f
                    val bw = (barW * 0.68f).coerceAtLeast(1.5f)
                    for (i in firstVis..lastVis) {
                        val c = candles[i]
                        val cx = xForIndex(i.toFloat())
                        val vh = ((c.volume / maxVol) * volMaxH).toFloat()
                        val col = if (c.close >= c.open) lab.bullish.copy(alpha = 0.24f) else lab.bearish.copy(alpha = 0.24f)
                        drawRect(col, topLeft = Offset(cx - bw / 2f, plotH - vh), size = Size(bw, vh))
                    }
                }

                // 5. Price Series
                if (firstVis <= lastVis) {
                    when (state.chartType) {
                        ChartType.LINE -> {
                            val path = Path()
                            for (i in firstVis..lastVis) {
                                val c = candles[i]
                                val x = xForIndex(i.toFloat())
                                val y = yForPrice(c.close)
                                if (i == firstVis) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color = lab.accentCyan, style = Stroke(width = 2.2f))
                        }
                        ChartType.OHLC -> {
                            val tick = (barW * 0.36f).coerceAtLeast(2f)
                            for (i in firstVis..lastVis) {
                                val c = candles[i]
                                val x = xForIndex(i.toFloat())
                                val col = if (c.close >= c.open) lab.bullish else lab.bearish
                                drawLine(col, Offset(x, yForPrice(c.high)), Offset(x, yForPrice(c.low)), strokeWidth = 1.5f)
                                drawLine(col, Offset(x - tick, yForPrice(c.open)), Offset(x, yForPrice(c.open)), strokeWidth = 1.5f)
                                drawLine(col, Offset(x, yForPrice(c.close)), Offset(x + tick, yForPrice(c.close)), strokeWidth = 1.5f)
                            }
                        }
                        ChartType.CANDLE -> {
                            val bodyW = (barW * 0.66f).coerceIn(1.8f, 18f)
                            for (i in firstVis..lastVis) {
                                val c = candles[i]
                                val x = xForIndex(i.toFloat())
                                val isUp = c.close >= c.open
                                val col = if (isUp) lab.bullish else lab.bearish
                                val yH = yForPrice(c.high)
                                val yL = yForPrice(c.low)
                                val yO = yForPrice(c.open)
                                val yC = yForPrice(c.close)

                                drawLine(col, Offset(x, yH), Offset(x, yL), strokeWidth = 1.3f)
                                drawRect(
                                    color = if (c.isPartial) lab.warningAmber else col,
                                    topLeft = Offset(x - bodyW / 2f, min(yO, yC)),
                                    size = Size(bodyW, max(1.5f, abs(yC - yO)))
                                )
                            }
                        }
                    }
                }

                // 6. Vela EMA 20 / 50 / 200 Trend Lines + Built-In Technical Indicator Overlays
                if (layers.showEmas || activeEmaLen != null) {
                    drawEmaLines(scriptEma, ema20, ema50, ema200, firstVis, lastVis, ::xForIndex, ::yForPrice, plotH)
                }

                val ind = state.computedIndicators
                val indCfg = state.indicatorSettings
                if (firstVis <= lastVis && candles.isNotEmpty()) {
                    fun drawPriceSeriesLine(values: DoubleArray, col: Color, width: Float = 1.6f, dashed: Boolean = false) {
                        if (values.size < candles.size) return
                        val path = Path()
                        var started = false
                        val endVis = min(lastVis, values.lastIndex)
                        for (i in firstVis..endVis) {
                            val v = values[i]
                            if (!v.isFinite()) continue
                            val x = xForIndex(i.toFloat())
                            val y = yForPrice(v).coerceIn(0f, plotH)
                            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                        }
                        if (started) {
                            drawPath(
                                path,
                                color = col,
                                style = Stroke(width = width, pathEffect = if (dashed) dashEffect else null)
                            )
                        }
                    }
                    if (indCfg.showVwap) drawPriceSeriesLine(ind.vwap, Color(0xFFFFD54F), 1.8f)
                    if (indCfg.showSma) drawPriceSeriesLine(ind.sma, Color(0xFFF472B6), 1.7f)
                    if (indCfg.showCustomEmas && ind.customEmas.isNotEmpty()) {
                        val emaColors = listOf(
                            Color(0xFF38BDF8), // cyan-blue
                            Color(0xFFF59E0B), // amber
                            Color(0xFFA78BFA), // purple
                            Color(0xFF34D399), // emerald
                            Color(0xFFFB7185)  // rose
                        )
                        ind.customEmas.entries.sortedBy { it.key }.forEachIndexed { idx, (_, series) ->
                            drawPriceSeriesLine(series, emaColors[idx % emaColors.size], 1.7f)
                        }
                    }
                    if (indCfg.showBollinger) {
                        drawPriceSeriesLine(ind.bbUpper, lab.accentCyan.copy(alpha = 0.78f), 1.2f)
                        drawPriceSeriesLine(ind.bbMid, lab.accentCyan.copy(alpha = 0.55f), 1.1f, dashed = true)
                        drawPriceSeriesLine(ind.bbLower, lab.accentCyan.copy(alpha = 0.78f), 1.2f)
                    }
                    if (indCfg.showAtrBands) {
                        drawPriceSeriesLine(ind.atrUpper, Color(0xFFA855F7).copy(alpha = 0.75f), 1.1f, dashed = true)
                        drawPriceSeriesLine(ind.atrLower, Color(0xFFA855F7).copy(alpha = 0.75f), 1.1f, dashed = true)
                    }
                    if (indCfg.showSupertrend && ind.supertrend.size >= candles.size) {
                        val endVis = min(lastVis, ind.supertrend.lastIndex)
                        for (i in (firstVis + 1)..endVis) {
                            val stPrev = ind.supertrend[i - 1]
                            val stCur = ind.supertrend[i]
                            if (!stPrev.isFinite() || !stCur.isFinite()) continue
                            val stCol = if (ind.supertrendBull.getOrNull(i) != false) lab.bullish else lab.bearish
                            drawLine(
                                stCol,
                                Offset(xForIndex((i - 1).toFloat()), yForPrice(stPrev).coerceIn(0f, plotH)),
                                Offset(xForIndex(i.toFloat()), yForPrice(stCur).coerceIn(0f, plotH)),
                                strokeWidth = 2.0f
                            )
                        }
                    }
                }

                // 6a. Economic Calendar Macro Event Flags (FOMC / CPI / NFP)
                if (state.showMacroEvents && firstVis <= lastVis) {
                    val eventsInView = EconomicCalendar.eventsInRange(visStartMs, visEndMs)
                    for (ev in eventsInView) {
                        val ex = xForTime(ev.timestampMs)
                        if (ex < 0f || ex > plotW) continue
                        val eCol = when (ev.kind) {
                            com.btcusdt.lab.engine.MacroEventKind.FOMC -> Color(0xFFF97316)
                            com.btcusdt.lab.engine.MacroEventKind.CPI -> Color(0xFFEAB308)
                            com.btcusdt.lab.engine.MacroEventKind.NFP -> Color(0xFFA855F7)
                        }
                        drawLine(eCol.copy(alpha = 0.55f), Offset(ex, 0f), Offset(ex, plotH), strokeWidth = 1.2f, pathEffect = dashEffect)
                        drawVelaPill(ev.kind.tag, ex + 2f, plotH - 18.dp.toPx(), eCol.copy(alpha = 0.90f), Color.Black, plotW, plotH)
                    }
                }

                // 6a2. Replay Paper Trading Open Position, Pending Orders & Closed Trade Markers
                if (state.replayState.active) {
                    val rPos = state.replayState.openPosition
                    if (rPos != null) {
                        val isBuy = rPos.side == "BUY"
                        val yE = yForPrice(rPos.entryPrice).coerceIn(0f, plotH)
                        val yS = yForPrice(rPos.stopLoss).coerceIn(0f, plotH)
                        val yT = yForPrice(rPos.takeProfit).coerceIn(0f, plotH)
                        // Shaded TP (green) & SL (red) zones
                        val tpTop = minOf(yE, yT)
                        val tpH = kotlin.math.abs(yT - yE)
                        if (tpH > 1f) drawRect(lab.bullish.copy(alpha = 0.10f), Offset(0f, tpTop), androidx.compose.ui.geometry.Size(plotW, tpH))
                        val slTop = minOf(yE, yS)
                        val slH = kotlin.math.abs(yS - yE)
                        if (slH > 1f) drawRect(lab.bearish.copy(alpha = 0.10f), Offset(0f, slTop), androidx.compose.ui.geometry.Size(plotW, slH))

                        val slDiff = if (isBuy) rPos.stopLoss - rPos.entryPrice else rPos.entryPrice - rPos.stopLoss
                        val slUsd = slDiff * rPos.qtyBtc
                        val slR = slDiff / kotlin.math.abs(rPos.entryPrice - rPos.initialStopLoss).coerceAtLeast(1e-6)
                        val tpDiff = if (isBuy) rPos.takeProfit - rPos.entryPrice else rPos.entryPrice - rPos.takeProfit
                        val tpUsd = tpDiff * rPos.qtyBtc
                        val tpR = tpDiff / kotlin.math.abs(rPos.entryPrice - rPos.initialStopLoss).coerceAtLeast(1e-6)

                        drawLine(lab.accentCyan, Offset(0f, yE), Offset(plotW, yE), strokeWidth = 2.0f)
                        drawLine(lab.bearish, Offset(0f, yS), Offset(plotW, yS), strokeWidth = 2.0f, pathEffect = dashEffect)
                        drawLine(lab.bullish, Offset(0f, yT), Offset(plotW, yT), strokeWidth = 2.0f, pathEffect = dashEffect)
                        drawVelaPill("PAPER ${rPos.side} ${pFmt.format(rPos.entryPrice)}", 12f, yE - 12f, lab.accentCyan, Color.Black, plotW, plotH)
                        drawVelaPill("SL ${pFmt.format(rPos.stopLoss)} (${"%+.2f".format(slUsd)} / ${"%+.2f".format(slR)}R)", plotW - 220f, yS - 12f, lab.bearish, Color.White, plotW, plotH)
                        drawVelaPill("TP ${pFmt.format(rPos.takeProfit)} (${"%+.2f".format(tpUsd)} / ${"%+.2f".format(tpR)}R)", plotW - 220f, yT - 12f, lab.bullish, Color.Black, plotW, plotH)
                    }
                    state.replayState.draftOrder?.let { dOrd ->
                        val yo = yForPrice(dOrd.entryPrice).coerceIn(0f, plotH)
                        val yOs = yForPrice(dOrd.stopLoss).coerceIn(0f, plotH)
                        val yOt = yForPrice(dOrd.takeProfit).coerceIn(0f, plotH)
                        drawLine(lab.accentCyan, Offset(0f, yo), Offset(plotW, yo), strokeWidth = 2.0f)
                        drawLine(lab.bearish, Offset(0f, yOs), Offset(plotW, yOs), strokeWidth = 1.8f, pathEffect = dashEffect)
                        drawLine(lab.bullish, Offset(0f, yOt), Offset(plotW, yOt), strokeWidth = 1.8f, pathEffect = dashEffect)
                        drawVelaPill("DRAFT ${dOrd.type.name} ${dOrd.side} ${pFmt.format(dOrd.entryPrice)} (Drag)", 14f, yo - 12f, lab.accentCyan, Color.Black, plotW, plotH)
                        drawVelaPill("SL ${pFmt.format(dOrd.stopLoss)} (Drag)", plotW - 150f, yOs - 12f, lab.bearish, Color.White, plotW, plotH)
                        drawVelaPill("TP ${pFmt.format(dOrd.takeProfit)} (Drag)", plotW - 150f, yOt - 12f, lab.bullish, Color.Black, plotW, plotH)
                    }
                    for (ord in state.replayState.pendingOrders) {
                        val yo = yForPrice(ord.entryPrice).coerceIn(0f, plotH)
                        val yOs = yForPrice(ord.stopLoss).coerceIn(0f, plotH)
                        val yOt = yForPrice(ord.takeProfit).coerceIn(0f, plotH)
                        drawLine(lab.warningAmber, Offset(0f, yo), Offset(plotW, yo), strokeWidth = 1.6f, pathEffect = dashEffect)
                        drawLine(lab.bearish.copy(alpha = 0.7f), Offset(0f, yOs), Offset(plotW, yOs), strokeWidth = 1.2f, pathEffect = dashEffect)
                        drawLine(lab.bullish.copy(alpha = 0.7f), Offset(0f, yOt), Offset(plotW, yOt), strokeWidth = 1.2f, pathEffect = dashEffect)
                        drawVelaPill("${ord.label} ${ord.type.name} ${ord.side} @ ${pFmt.format(ord.entryPrice)} (${"%.4f".format(ord.qtyBtc)})", 14f, yo - 12f, lab.warningAmber, Color.Black, plotW, plotH)
                    }
                    for (ct in state.replayState.closedTrades) {
                        val x1 = xForTime(ct.entryTimeMs)
                        val x2 = xForTime(ct.exitTimeMs)
                        if (x2 < -40f || x1 > plotW + 40f) continue
                        val y1 = yForPrice(ct.entryPrice).coerceIn(0f, plotH)
                        val y2 = yForPrice(ct.exitPrice).coerceIn(0f, plotH)
                        val col = if (ct.pnlUsd >= 0) lab.bullish else lab.bearish
                        drawLine(col.copy(alpha = 0.75f), Offset(x1, y1), Offset(x2, y2), strokeWidth = 1.8f, pathEffect = dashEffect)
                        drawCircle(col, radius = 5f, center = Offset(x1, y1))
                        drawCircle(col, radius = 5f, center = Offset(x2, y2))
                        drawVelaPill("${"%+.2f".format(ct.rMultiple)}R", x2 + 6f, y2 - 10f, col, if (ct.pnlUsd >= 0) Color.Black else Color.White, plotW, plotH)
                    }
                }

                // 6a3. Live MT5 Positions & Pending Orders Overlay (supports drag SL/TP/Entry)
                if (state.mt5Snapshot.positions.isNotEmpty() || state.mt5Snapshot.orders.isNotEmpty()) {
                    for (pos in state.mt5Snapshot.positions) {
                        val isBuy = pos.type.contains("BUY", ignoreCase = true)
                        val net = pos.profit + pos.swap + pos.commission
                        val yE = yForPrice(pos.openPrice).coerceIn(0f, plotH)
                        val lineCol = if (isBuy) lab.bullish else lab.bearish
                        drawLine(lineCol, Offset(0f, yE), Offset(plotW, yE), strokeWidth = 1.8f)
                        drawVelaPill(
                            "MT5 ${if (isBuy) "BUY" else "SELL"} ${pos.volume} @ ${pFmt.format(pos.openPrice)} (${if (net >= 0) "+$${"%.2f".format(net)}" else "-$${"%.2f".format(-net)}"})",
                            12f, yE - 12f, lineCol, if (isBuy) Color.Black else Color.White, plotW, plotH
                        )
                        val effSl = if (mt5DragId == pos.id && mt5DragKind == "POS_SL") mt5DragPreviewPrice else pos.stopLoss?.takeIf { it > 0.0 }
                        effSl?.let { sl ->
                            val yS = yForPrice(sl).coerceIn(0f, plotH)
                            drawLine(lab.bearish, Offset(0f, yS), Offset(plotW, yS), strokeWidth = 1.6f, pathEffect = dashEffect)
                            drawVelaPill("MT5 SL ${pFmt.format(sl)}", plotW - 125f, yS - 12f, lab.bearish, Color.White, plotW, plotH)
                        }
                        val effTp = if (mt5DragId == pos.id && mt5DragKind == "POS_TP") mt5DragPreviewPrice else pos.takeProfit?.takeIf { it > 0.0 }
                        effTp?.let { tp ->
                            val yT = yForPrice(tp).coerceIn(0f, plotH)
                            drawLine(lab.bullish, Offset(0f, yT), Offset(plotW, yT), strokeWidth = 1.6f, pathEffect = dashEffect)
                            drawVelaPill("MT5 TP ${pFmt.format(tp)}", plotW - 125f, yT - 12f, lab.bullish, Color.Black, plotW, plotH)
                        }
                    }
                    for (ord in state.mt5Snapshot.orders) {
                        val effEntry = if (mt5DragId == ord.id && mt5DragKind == "ORD_ENTRY") mt5DragPreviewPrice ?: ord.openPrice else ord.openPrice
                        val yo = yForPrice(effEntry).coerceIn(0f, plotH)
                        drawLine(lab.warningAmber, Offset(0f, yo), Offset(plotW, yo), strokeWidth = 1.5f, pathEffect = dashEffect)
                        drawVelaPill(
                            "MT5 ${ord.type.removePrefix("ORDER_TYPE_")} ${ord.volume} @ ${pFmt.format(effEntry)}",
                            14f, yo - 12f, lab.warningAmber, Color.Black, plotW, plotH
                        )
                        val effSl = if (mt5DragId == ord.id && mt5DragKind == "ORD_SL") mt5DragPreviewPrice else ord.stopLoss?.takeIf { it > 0.0 }
                        effSl?.let { sl ->
                            val yS = yForPrice(sl).coerceIn(0f, plotH)
                            drawLine(lab.bearish, Offset(0f, yS), Offset(plotW, yS), strokeWidth = 1.3f, pathEffect = dashEffect)
                            drawVelaPill("ORD SL ${pFmt.format(sl)}", plotW - 125f, yS - 12f, lab.bearish, Color.White, plotW, plotH)
                        }
                        val effTp = if (mt5DragId == ord.id && mt5DragKind == "ORD_TP") mt5DragPreviewPrice else ord.takeProfit?.takeIf { it > 0.0 }
                        effTp?.let { tp ->
                            val yT = yForPrice(tp).coerceIn(0f, plotH)
                            drawLine(lab.bullish, Offset(0f, yT), Offset(plotW, yT), strokeWidth = 1.3f, pathEffect = dashEffect)
                            drawVelaPill("ORD TP ${pFmt.format(tp)}", plotW - 125f, yT - 12f, lab.bullish, Color.Black, plotW, plotH)
                        }
                    }
                }

                // 6b. PineTS VM Overlay Plot Series
                if (state.pinePlots.isNotEmpty() && candles.isNotEmpty()) {
                    for (series in state.pinePlots) {
                        if (!series.overlay || series.points.size < 2) continue
                        val plotCol = try {
                            Color(android.graphics.Color.parseColor(series.colorHex))
                        } catch (_: Exception) {
                            lab.accentCyan
                        }
                        val path = Path()
                        var started = false
                        for (pt in series.points) {
                            val x = xForTime(pt.timeMs)
                            if (x < -40f || x > plotW + 40f) continue
                            val y = yForPrice(pt.value).coerceIn(0f, plotH)
                            if (!started) {
                                path.moveTo(x, y)
                                started = true
                            } else {
                                path.lineTo(x, y)
                            }
                        }
                        if (started) {
                            drawPath(path, color = plotCol, style = Stroke(width = series.width.coerceIn(1, 5).toFloat()))
                        }
                    }
                }

                // 6c. Axis Drag Zoom Highlight Feedback
                if (activeAxisDrag == "Y") {
                    drawRect(
                        color = lab.accentCyan.copy(alpha = 0.14f),
                        topLeft = Offset(plotW, 0f),
                        size = Size(priceAxisWidthPx, plotH)
                    )
                } else if (activeAxisDrag == "X") {
                    drawRect(
                        color = lab.accentCyan.copy(alpha = 0.14f),
                        topLeft = Offset(0f, plotH),
                        size = Size(plotW, timeAxisHeightPx)
                    )
                }

                // 7. Executed Trade Markers & TradingView-style Entry / SL (Red) / TP (Green) Risk-Reward Zones
                if (layers.showTradeMarkers) {
                    val focused = state.focusedPosition
                    val posStartIdx = lowerBoundPositions(sortedPositions, visStartMs - 14L * 86_400_000L)
                    var pillsDrawn = 0
                    val darkSlFill = Color(0xFF991B1B).copy(alpha = if (lab.isDark) 0.44f else 0.30f)
                    val darkTpFill = Color(0xFF065F46).copy(alpha = if (lab.isDark) 0.40f else 0.28f)
                    val slStroke = Color(0xFFEF4444)
                    val tpStroke = Color(0xFF10B981)
                    val buyEntryCol = Color(0xFF22C55E)
                    val sellEntryCol = Color(0xFFEF4444)

                    for (ti in posStartIdx until sortedPositions.size) {
                        val pos = sortedPositions[ti]
                        if (pos.entryMs > visEndMs) break
                        if (pos.exitMs < visStartMs) continue
                        val isFourZoneTrade = pos.id.startsWith("TL-", ignoreCase = true) ||
                            pos.id.endsWith("-A", ignoreCase = true) ||
                            pos.id.endsWith("-B", ignoreCase = true) ||
                            pos.id.endsWith("-C", ignoreCase = true) ||
                            pos.id.endsWith("-D", ignoreCase = true)
                        val posZoneVisible = if (!isFourZoneTrade) true else when (pos.zone) {
                            "A" -> layers.showZoneA
                            "B" -> layers.showZoneB
                            "C" -> layers.showZoneC
                            "D" -> layers.showZoneD
                            else -> true
                        }
                        if (!posZoneVisible) continue
                        val rawXEntry = xForTime(pos.entryMs)
                        val rawXExit = xForTime(pos.exitMs)
                        if (rawXEntry > plotW || rawXExit < 0f) continue
                        val xEntry = rawXEntry.coerceIn(0f, plotW)
                        val xExit = rawXExit.coerceIn(0f, plotW)
                        val yEntry = yForPrice(pos.entryPrice).coerceIn(0f, plotH)
                        val yExit = yForPrice(pos.exitPrice).coerceIn(0f, plotH)

                        val isFocused = focused != null && focused.id == pos.id && focused.entryMs == pos.entryMs
                        val isBuySide = pos.side == "BUY"
                        val tradeCol = when {
                            pos.reportedPnl > 0.0 -> lab.bullish
                            pos.reportedPnl < 0.0 -> lab.bearish
                            else -> lab.warningAmber
                        }

                        val alreadyDrawnInPlans = pos.id in planRrDrawnIds
                        val matchedPlan = planById[pos.id]
                        val explicitSl = pos.slPrice ?: matchedPlan?.let { if (it.initialStopPrice > 0.0) it.initialStopPrice else it.stopPrice }?.takeIf { it > 0.0 }
                        val explicitTp = pos.tpPrice ?: matchedPlan?.targetPrice?.takeIf { it > 0.0 }
                        val resolvedSl = explicitSl ?: when {
                            pos.reportedPnl < 0.0 && pos.exitPrice > 0.0 -> pos.exitPrice
                            explicitTp != null && pos.entryPrice > 0.0 -> {
                                val dist = abs(explicitTp - pos.entryPrice)
                                if (isBuySide) (pos.entryPrice - dist).coerceAtLeast(1.0) else pos.entryPrice + dist
                            }
                            else -> null
                        }
                        val resolvedTp = explicitTp ?: when {
                            pos.reportedPnl > 0.0 && pos.exitPrice > 0.0 -> pos.exitPrice
                            resolvedSl != null && pos.entryPrice > 0.0 -> {
                                val risk = abs(pos.entryPrice - resolvedSl).coerceAtLeast(1.0)
                                if (isBuySide) pos.entryPrice + risk else (pos.entryPrice - risk).coerceAtLeast(1.0)
                            }
                            else -> null
                        }

                        val minBoxW = max(barW * 2.2f, 10.dp.toPx())
                        val xBoxEnd = max(xExit, xEntry + minBoxW).coerceAtMost(plotW)
                        val hasRrGeometry = !alreadyDrawnInPlans && (isFocused || layers.showRiskRewardBoxes || state.isCustomMatrixApplied) &&
                            (resolvedSl != null || resolvedTp != null) && xBoxEnd > xEntry + 1f

                        if (hasRrGeometry) {
                            // Red SL Zone (Entry -> Stop Loss)
                            resolvedSl?.let { slLvl ->
                                val yStop = yForPrice(slLvl).coerceIn(0f, plotH)
                                val slTop = min(yEntry, yStop)
                                val slH = abs(yStop - yEntry).coerceAtLeast(2f)
                                drawRect(
                                    color = darkSlFill.copy(alpha = if (isFocused) 0.56f else darkSlFill.alpha),
                                    topLeft = Offset(xEntry, slTop),
                                    size = Size(xBoxEnd - xEntry, slH)
                                )
                                drawRect(
                                    color = slStroke.copy(alpha = if (isFocused) 0.96f else 0.80f),
                                    topLeft = Offset(xEntry, slTop),
                                    size = Size(xBoxEnd - xEntry, slH),
                                    style = Stroke(width = if (isFocused) 1.8f else 1.2f)
                                )
                                drawLine(
                                    color = slStroke,
                                    start = Offset(xEntry, yStop),
                                    end = Offset(xBoxEnd, yStop),
                                    strokeWidth = if (isFocused) 2.2f else 1.5f,
                                    pathEffect = dashEffect
                                )
                            }

                            // Green TP Zone (Entry -> Take Profit)
                            resolvedTp?.let { tpLvl ->
                                val yTarget = yForPrice(tpLvl).coerceIn(0f, plotH)
                                val tpTop = min(yEntry, yTarget)
                                val tpH = abs(yTarget - yEntry).coerceAtLeast(2f)
                                drawRect(
                                    color = darkTpFill.copy(alpha = if (isFocused) 0.52f else darkTpFill.alpha),
                                    topLeft = Offset(xEntry, tpTop),
                                    size = Size(xBoxEnd - xEntry, tpH)
                                )
                                drawRect(
                                    color = tpStroke.copy(alpha = if (isFocused) 0.96f else 0.80f),
                                    topLeft = Offset(xEntry, tpTop),
                                    size = Size(xBoxEnd - xEntry, tpH),
                                    style = Stroke(width = if (isFocused) 1.8f else 1.2f)
                                )
                                drawLine(
                                    color = tpStroke,
                                    start = Offset(xEntry, yTarget),
                                    end = Offset(xBoxEnd, yTarget),
                                    strokeWidth = if (isFocused) 2.2f else 1.5f,
                                    pathEffect = dashEffect
                                )
                            }

                            // Solid Entry Line across trade span
                            val entryLineCol = if (isBuySide) buyEntryCol else sellEntryCol
                            drawLine(
                                color = entryLineCol,
                                start = Offset(xEntry, yEntry),
                                end = Offset(xBoxEnd, yEntry),
                                strokeWidth = if (isFocused) 2.8f else 2.0f
                            )
                        } else if (!alreadyDrawnInPlans && (isFocused || layers.showRiskRewardBoxes || state.isCustomMatrixApplied)) {
                            drawRect(
                                color = tradeCol.copy(alpha = if (isFocused) 0.26f else 0.11f),
                                topLeft = Offset(min(xEntry, xExit), min(yEntry, yExit)),
                                size = Size(abs(xExit - xEntry).coerceAtLeast(8f), abs(yExit - yEntry).coerceAtLeast(6f))
                            )
                        }

                        drawLine(
                            color = tradeCol.copy(alpha = if (isFocused) 0.96f else 0.82f),
                            start = Offset(xEntry, yEntry),
                            end = Offset(xExit, yExit),
                            strokeWidth = if (isFocused) 2.8f else 1.8f,
                            pathEffect = if (isFocused) null else dashEffect
                        )

                        // Bold directional Entry triangle (▲ BUY / ▼ SELL)
                        val entryFill = if (isBuySide) lab.bullish else lab.bearish
                        val triHalf = if (isFocused) 8.dp.toPx() else if (state.isCustomMatrixApplied) 6.5.dp.toPx() else 5.dp.toPx()
                        val triPath = Path().apply {
                            if (isBuySide) {
                                moveTo(xEntry, yEntry - triHalf)
                                lineTo(xEntry - triHalf * 0.85f, yEntry + triHalf * 0.75f)
                                lineTo(xEntry + triHalf * 0.85f, yEntry + triHalf * 0.75f)
                            } else {
                                moveTo(xEntry, yEntry + triHalf)
                                lineTo(xEntry - triHalf * 0.85f, yEntry - triHalf * 0.75f)
                                lineTo(xEntry + triHalf * 0.85f, yEntry - triHalf * 0.75f)
                            }
                            close()
                        }
                        drawPath(triPath, color = entryFill)
                        drawPath(triPath, color = Color.White, style = Stroke(width = if (isFocused) 2.0f else 1.2f))

                        // Exit ring marker
                        drawCircle(Color.Black.copy(alpha = 0.75f), radius = if (isFocused) 6.dp.toPx() else 4.dp.toPx(), center = Offset(xExit, yExit))
                        drawCircle(tradeCol, radius = if (isFocused) 6.dp.toPx() else 4.dp.toPx(), center = Offset(xExit, yExit), style = Stroke(width = 2.2f))

                        if (layers.showLabels && (isFocused || ((hasRrGeometry && barW >= 5f && (xBoxEnd - xEntry) > 36.dp.toPx()) || abs(xExit - xEntry) > 40f) && pillsDrawn < 4)) {
                            pillsDrawn++
                            if (hasRrGeometry) {
                                val sideTag = if (isBuySide) "BUY" else "SELL"
                                drawVelaPill(
                                    "${pos.id} $sideTag ${fmtPrice(pos.entryPrice)}",
                                    xEntry + 3f,
                                    yEntry,
                                    Color.Black,
                                    entryFill,
                                    plotW,
                                    plotH,
                                    borderColor = entryFill
                                )
                                resolvedSl?.let { slLvl ->
                                    val yStop = yForPrice(slLvl).coerceIn(0f, plotH)
                                    val closeSl = abs(yStop - yEntry) < 18.dp.toPx()
                                    drawVelaPill(
                                        "SL ${fmtPrice(slLvl)}",
                                        if (closeSl) xEntry + 108.dp.toPx() else xEntry + 3f,
                                        yStop,
                                        Color.Black,
                                        slStroke,
                                        plotW,
                                        plotH,
                                        borderColor = slStroke
                                    )
                                }
                                resolvedTp?.let { tpLvl ->
                                    val yTarget = yForPrice(tpLvl).coerceIn(0f, plotH)
                                    drawVelaPill(
                                        "TP ${fmtPrice(tpLvl)} • ${pos.outcome.label} ${fmtUsd(pos.reportedPnl)}",
                                        xEntry + 3f,
                                        yTarget,
                                        Color.Black,
                                        tpStroke,
                                        plotW,
                                        plotH,
                                        borderColor = tpStroke
                                    )
                                }
                            } else {
                                if (isFocused || state.isCustomMatrixApplied) {
                                    val sideShort = if (isBuySide) "▲ BUY" else "▼ SELL"
                                    drawVelaPill(
                                        "$sideShort ${pos.id}",
                                        xEntry,
                                        if (isBuySide) yEntry + 15.dp.toPx() else yEntry - 15.dp.toPx(),
                                        Color.Black,
                                        entryFill,
                                        plotW,
                                        plotH,
                                        borderColor = entryFill
                                    )
                                }
                                drawVelaPill(
                                    "${pos.outcome.label} ${fmtUsd(pos.reportedPnl)}",
                                    xExit,
                                    yExit - 14.dp.toPx(),
                                    Color.Black,
                                    tradeCol,
                                    plotW,
                                    plotH,
                                    borderColor = tradeCol
                                )
                            }
                        }
                    }

                    // Draw any open unclosed strategy legs (entry -> latest bar) so live positions always show on chart
                    if (candles.isNotEmpty() && state.openLegs.isNotEmpty()) {
                        val tailMs = candles.last().openTimeMs + barStepMs * 3L
                        for (openLeg in state.openLegs) {
                            if (openLeg.id in planRrDrawnIds) continue
                            val rawXEntry = xForTime(openLeg.entryMs)
                            val rawXEnd = xForTime(tailMs)
                            if (rawXEntry > plotW || rawXEnd < 0f) continue
                            val xEntry = rawXEntry.coerceIn(0f, plotW)
                            val xBoxEnd = max(rawXEnd.coerceAtMost(plotW), xEntry + max(barW * 2.2f, 10.dp.toPx())).coerceAtMost(plotW)
                            val yEntry = yForPrice(openLeg.entryPrice).coerceIn(0f, plotH)
                            val isBuySide = openLeg.size >= 0.0
                            val entryCol = if (isBuySide) buyEntryCol else sellEntryCol
                            val showOpenBox = (layers.showRiskRewardBoxes || state.isCustomMatrixApplied) && xBoxEnd > xEntry + 1f
                            if (showOpenBox) {
                                openLeg.slPrice?.takeIf { it > 0.0 }?.let { slLvl ->
                                    val yStop = yForPrice(slLvl).coerceIn(0f, plotH)
                                    val slTop = min(yEntry, yStop)
                                    val slH = abs(yStop - yEntry).coerceAtLeast(2f)
                                    drawRect(darkSlFill, Offset(xEntry, slTop), Size(xBoxEnd - xEntry, slH))
                                    drawRect(slStroke.copy(alpha = 0.85f), Offset(xEntry, slTop), Size(xBoxEnd - xEntry, slH), style = Stroke(width = 1.4f))
                                    drawLine(slStroke, Offset(xEntry, yStop), Offset(xBoxEnd, yStop), strokeWidth = 1.6f, pathEffect = dashEffect)
                                }
                                openLeg.tpPrice?.takeIf { it > 0.0 }?.let { tpLvl ->
                                    val yTarget = yForPrice(tpLvl).coerceIn(0f, plotH)
                                    val tpTop = min(yEntry, yTarget)
                                    val tpH = abs(yTarget - yEntry).coerceAtLeast(2f)
                                    drawRect(darkTpFill, Offset(xEntry, tpTop), Size(xBoxEnd - xEntry, tpH))
                                    drawRect(tpStroke.copy(alpha = 0.85f), Offset(xEntry, tpTop), Size(xBoxEnd - xEntry, tpH), style = Stroke(width = 1.4f))
                                    drawLine(tpStroke, Offset(xEntry, yTarget), Offset(xBoxEnd, yTarget), strokeWidth = 1.6f, pathEffect = dashEffect)
                                }
                                drawLine(entryCol, Offset(xEntry, yEntry), Offset(xBoxEnd, yEntry), strokeWidth = 2.2f)
                            }
                            val triHalf = 6.5.dp.toPx()
                            val triPath = Path().apply {
                                if (isBuySide) {
                                    moveTo(xEntry, yEntry - triHalf)
                                    lineTo(xEntry - triHalf * 0.85f, yEntry + triHalf * 0.75f)
                                    lineTo(xEntry + triHalf * 0.85f, yEntry + triHalf * 0.75f)
                                } else {
                                    moveTo(xEntry, yEntry + triHalf)
                                    lineTo(xEntry - triHalf * 0.85f, yEntry - triHalf * 0.75f)
                                    lineTo(xEntry + triHalf * 0.85f, yEntry - triHalf * 0.75f)
                                }
                                close()
                            }
                            drawPath(triPath, color = entryCol)
                            drawPath(triPath, color = Color.White, style = Stroke(width = 1.4f))
                        }
                    }
                }

                // 8. Interactive User Vela Drawings
                val candleStepPx = plotW / visibleBars.coerceAtLeast(1f)
                if (layers.showUserDrawings) {
                    drawUserVelaDrawings(
                        drawings = state.userDrawings,
                        pendingAnchor = pendingDrawingAnchor,
                        xForTime = ::xForTime,
                        yForPrice = ::yForPrice,
                        plotW = plotW,
                        plotH = plotH,
                        decimals = state.activeSymbol.decimals,
                        lab = lab,
                        candleStepPx = candleStepPx
                    )
                }

                // 8a. Elevated Magnetic Fib Cursor & Live 4-Level Red Preview
                if (state.activeDrawingTool == VelaDrawingTool.FIBONACCI && candles.isNotEmpty()) {
                    val snapPt = fibSnappedPoint
                    val curScreen = if (snapPt != null) {
                        Offset(xForTime(snapPt.first).coerceIn(0f, plotW), yForPrice(snapPt.second).coerceIn(0f, plotH))
                    } else {
                        fibCursorPos ?: Offset(plotW * 0.5f, plotH * 0.4f)
                    }
                    drawLine(lab.accentCyan.copy(alpha = 0.7f), Offset(0f, curScreen.y), Offset(plotW, curScreen.y), strokeWidth = 1.2f, pathEffect = dashEffect)
                    drawLine(lab.accentCyan.copy(alpha = 0.7f), Offset(curScreen.x, 0f), Offset(curScreen.x, plotH), strokeWidth = 1.2f, pathEffect = dashEffect)
                    drawCircle(lab.accentCyan, radius = 7f, center = curScreen)
                    val pFmtFib = "%.${state.activeSymbol.decimals}f"
                    val snapPrice = snapPt?.second ?: (maxPrice - (curScreen.y / plotH).coerceIn(0f, 1f) * (maxPrice - minPrice))
                    val ptNum = if (pendingDrawingAnchor == null) "Pt 1" else "Pt 2"
                    drawVelaPill("$ptNum ${pFmtFib.format(snapPrice)} • Tap to lock", (curScreen.x + 10f).coerceAtMost(plotW - 180f), (curScreen.y - 18f).coerceAtLeast(18f), lab.accentCyan, Color.Black, plotW, plotH)

                    pendingDrawingAnchor?.let { a1 ->
                        val previewEndX = maxOf(xForTime(a1.first), curScreen.x).coerceIn(0f, plotW)
                        val extRightX = (previewEndX + 20f * candleStepPx).coerceIn(minOf(previewEndX + 40f, plotW), plotW)
                        val lowP = minOf(a1.second, snapPrice)
                        val highP = maxOf(a1.second, snapPrice)
                        val span = (highP - lowP).coerceAtLeast(1e-6)
                        val redCol = Color(0xFFF23645)
                        drawLine(lab.textSecondary.copy(alpha = 0.7f), Offset(xForTime(a1.first), yForPrice(a1.second)), curScreen, strokeWidth = 1.4f, pathEffect = dashEffect)
                        listOf(2.5, 1.5, -0.5, -1.5).forEach { lvl ->
                            val lp = lowP + span * lvl
                            val ly = yForPrice(lp).coerceIn(0f, plotH)
                            drawLine(redCol.copy(alpha = 0.85f), Offset(previewEndX, ly), Offset(extRightX, ly), strokeWidth = 1.6f)
                        }
                    }
                }

                // 8b. Current Session Zone Levels on Right Price Scale (only active/current session zones)
                val latestChartMs = candles.last().openTimeMs
                val currentZoneSessionMs = sortedPlans.lastOrNull { plan ->
                    val zoneOn = when (plan.zone) {
                        "A" -> layers.showZoneA
                        "B" -> layers.showZoneB
                        "C" -> layers.showZoneC
                        "D" -> layers.showZoneD
                        else -> true
                    }
                    zoneOn && (plan.endMs >= latestChartMs || openById[plan.id] != null)
                }?.sessionMs
                if (currentZoneSessionMs != null && layers.showFibonacci) {
                    val zonePillH = 14.5.dp.toPx()
                    val minGapPx = 14.dp.toPx()
                    val usedAxisYs = mutableListOf<Float>()
                    val activeZonePlans = sortedPlans.filter { plan ->
                        plan.sessionMs == currentZoneSessionMs &&
                            closedById[plan.id] == null &&
                            when (plan.zone) {
                                "A" -> layers.showZoneA
                                "B" -> layers.showZoneB
                                "C" -> layers.showZoneC
                                "D" -> layers.showZoneD
                                else -> true
                            }
                    }
                    // Order Priority: Zone Entry + High/Low stop bounds for each active current zone
                    for (plan in activeZonePlans) {
                        val stopLvl = if (plan.initialStopPrice > 0.0) plan.initialStopPrice else plan.stopPrice
                        val highLvl = max(plan.entryPrice, stopLvl)
                        val lowLvl = min(plan.entryPrice, stopLvl)
                        val zoneCol = if (plan.isBuy) lab.zoneBuyGreen else Color(0xFFEF4444)
                        val txtCol = if (plan.isBuy) Color.Black else Color.White
                        // Show Entry first, then the opposite boundary (High for Sell, Low for Buy)
                        val levelsToDraw = if (plan.isBuy) {
                            listOf(highLvl to "${plan.zone}", lowLvl to "${plan.zone}L")
                        } else {
                            listOf(highLvl to "${plan.zone}H", lowLvl to "${plan.zone}")
                        }
                        for ((lvlPrice, tag) in levelsToDraw) {
                            val py = (((maxPrice - lvlPrice) / (maxPrice - minPrice).coerceAtLeast(1e-6)) * plotH).toFloat()
                            if (py < zonePillH * 0.5f + 2f || py > plotH - zonePillH * 0.5f - 2f) continue
                            if (usedAxisYs.any { abs(it - py) < minGapPx }) continue
                            usedAxisYs.add(py)

                            drawLine(
                                color = zoneCol.copy(alpha = 0.72f),
                                start = Offset(plotW - 10.dp.toPx(), py),
                                end = Offset(plotW, py),
                                strokeWidth = 1.5f
                            )
                            val pillTop = py - zonePillH * 0.5f
                            drawRect(color = zoneCol.copy(alpha = 0.92f), topLeft = Offset(plotW, pillTop), size = Size(priceAxisWidthPx, zonePillH))
                            pillPaint.color = txtCol.toArgb()
                            pillPaint.textSize = 8.sp.toPx()
                            drawContext.canvas.nativeCanvas.drawText(
                                "$tag ${pFmt.format(lvlPrice)}",
                                plotW + 2.5.dp.toPx(),
                                pillTop + zonePillH * 0.74f,
                                pillPaint
                            )
                        }
                    }

                    // Shared TP Green Line + Right Price Bar Pill (only for current session, deduplicated when shared by B & C)
                    val uniqueTpPrices = ArrayList<Double>(2)
                    for (plan in activeZonePlans) {
                        val tp = plan.targetPrice
                        if (tp > 0.0 && uniqueTpPrices.none { abs(it - tp) < 1.0 }) {
                            uniqueTpPrices.add(tp)
                        }
                    }
                    val tpGreen = Color(0xFF10B981)
                    val xTpStart = xForTime(currentZoneSessionMs).coerceIn(0f, plotW)
                    for (tpPrice in uniqueTpPrices) {
                        val yTp = (((maxPrice - tpPrice) / (maxPrice - minPrice).coerceAtLeast(1e-6)) * plotH).toFloat()
                        if (yTp < zonePillH * 0.5f + 2f || yTp > plotH - zonePillH * 0.5f - 2f) continue
                        drawLine(
                            color = tpGreen.copy(alpha = 0.88f),
                            start = Offset(xTpStart, yTp),
                            end = Offset(plotW, yTp),
                            strokeWidth = 1.8f,
                            pathEffect = dashEffect
                        )
                        if (usedAxisYs.none { abs(it - yTp) < minGapPx }) {
                            usedAxisYs.add(yTp)
                            val pillTop = yTp - zonePillH * 0.5f
                            drawRect(color = tpGreen, topLeft = Offset(plotW, pillTop), size = Size(priceAxisWidthPx, zonePillH))
                            pillPaint.color = Color.Black.toArgb()
                            pillPaint.textSize = 8.sp.toPx()
                            drawContext.canvas.nativeCanvas.drawText(
                                "TP ${pFmt.format(tpPrice)}",
                                plotW + 2.dp.toPx(),
                                pillTop + zonePillH * 0.74f,
                                pillPaint
                            )
                        }
                    }
                }

                // 9. Current Price Dashed Line + Right Axis Pill + Attached Live Countdown Timer
                val lastClose = candles.last().close
                val pricePillH = 17.dp.toPx()
                val timerPillH = 15.dp.toPx()
                val yLast = yForPrice(lastClose).coerceIn(pricePillH * 0.5f + 2f, (plotH - pricePillH * 0.5f - timerPillH - 2f).coerceAtLeast(pricePillH))
                val priceLineCol = if (lab.isDark) Color.White else lab.accentCyan
                drawLine(
                    color = priceLineCol.copy(alpha = 0.65f),
                    start = Offset(0f, yLast),
                    end = Offset(plotW, yLast),
                    strokeWidth = 1f,
                    pathEffect = currentPriceDash
                )
                val pricePillTop = yLast - pricePillH * 0.5f
                drawRect(color = priceLineCol, topLeft = Offset(plotW, pricePillTop), size = Size(priceAxisWidthPx, pricePillH))
                pillPaint.color = Color.Black.toArgb()
                pillPaint.textSize = 9.sp.toPx()
                drawContext.canvas.nativeCanvas.drawText(
                    com.btcusdt.lab.engine.ReplayPaperEngine.formatReplayPrice(lastClose, state.replayState) { pFmt.format(it) },
                    plotW + 3.dp.toPx(),
                    pricePillTop + pricePillH * 0.72f,
                    pillPaint
                )

                val timerText = formatCandleCountdown(state.activeTimeframe, nowSecMs)
                val timerTop = pricePillTop + pricePillH
                val timerBg = if (lab.isDark) Color(0xFF141414) else lab.panelElevated
                val timerTxtCol = if (lab.isDark) Color.White else lab.textPrimary
                drawRect(color = timerBg, topLeft = Offset(plotW, timerTop), size = Size(priceAxisWidthPx, timerPillH))
                drawRect(color = priceLineCol.copy(alpha = 0.55f), topLeft = Offset(plotW, timerTop), size = Size(priceAxisWidthPx, timerPillH), style = Stroke(width = 1f))
                pillPaint.color = timerTxtCol.toArgb()
                pillPaint.textSize = 8.5.sp.toPx()
                drawContext.canvas.nativeCanvas.drawText(timerText, plotW + 4.dp.toPx(), timerTop + timerPillH * 0.73f, pillPaint)

                // 10. Bottom Time Axis Labels
                val timeStep = max(1, (visBars / 4.2f).roundToInt())
                var ti = firstVis
                while (ti <= lastVis) {
                    val cx = xForIndex(ti.toFloat())
                    if (cx > 24f && cx < plotW - 44f) {
                        val txt = if (state.replayState.blindMode && candles.isNotEmpty()) {
                            com.btcusdt.lab.engine.ReplayPaperEngine.formatBlindTimeLabel(candles[ti].openTimeMs, candles.first().openTimeMs, tzOffset)
                        } else {
                            timeFmt.format(Instant.ofEpochMilli(candles[ti].openTimeMs))
                        }
                        drawContext.canvas.nativeCanvas.drawText(txt, cx - 28.dp.toPx(), plotH + 16.dp.toPx(), labelPaint)
                    }
                    ti += timeStep
                }

                // 10b. Active Custom Price Alerts (dashed amber line + right-axis pill)
                if (state.priceAlerts.isNotEmpty()) {
                    val alertColor = Color(0xFFF59E0B)
                    for (alert in state.priceAlerts) {
                        if (alert.symbol != state.activeSymbol.symbol) continue
                        val ay = yForPrice(alert.price)
                        if (ay in 0f..plotH) {
                            drawLine(
                                color = alertColor,
                                start = Offset(0f, ay),
                                end = Offset(plotW, ay),
                                strokeWidth = 1.6f,
                                pathEffect = chDash
                            )
                            drawRect(
                                color = alertColor,
                                topLeft = Offset(plotW, ay - 9.dp.toPx()),
                                size = Size(priceAxisWidthPx, 18.dp.toPx())
                            )
                            invPaint.color = Color.Black.toArgb()
                            invPaint.textSize = 8.5.sp.toPx()
                            drawContext.canvas.nativeCanvas.drawText(
                                "🔔 ${pFmt.format(alert.price)}",
                                plotW + 2.dp.toPx(),
                                ay + 3.dp.toPx(),
                                invPaint
                            )
                        }
                    }
                }

                // 11. Long-press Crosshair
                val chIdx = crosshairBarIndex
                if (chIdx != null && chIdx in candles.indices) {
                    val cx = xForIndex(chIdx.toFloat()).coerceIn(0f, plotW)
                    val cPrice = crosshairPrice ?: candles[chIdx].close
                    val cy = yForPrice(cPrice).coerceIn(0f, plotH)
                    crosshairPlotXPx = plotW
                    crosshairPlotYPx = cy
                    drawLine(lab.textSecondary, Offset(cx, 0f), Offset(cx, plotH), strokeWidth = 1.1f, pathEffect = chDash)
                    drawLine(lab.textSecondary, Offset(0f, cy), Offset(plotW, cy), strokeWidth = 1.1f, pathEffect = chDash)

                    drawRect(lab.textPrimary, Offset(plotW, cy - 9.dp.toPx()), Size(priceAxisWidthPx, 18.dp.toPx()))
                    invPaint.color = lab.chartBg.toArgb()
                    invPaint.textSize = 9.sp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(pFmt.format(cPrice), plotW + 3.dp.toPx(), cy + 3.5.dp.toPx(), invPaint)

                    val hoverTxt = if (state.replayState.blindMode && candles.isNotEmpty()) {
                        "${com.btcusdt.lab.engine.ReplayPaperEngine.formatBlindTimeLabel(candles[chIdx].openTimeMs, candles.first().openTimeMs, tzOffset)} ${state.timezoneMode.label}"
                    } else {
                        "${hoverFmt.format(Instant.ofEpochMilli(candles[chIdx].openTimeMs))} ${state.timezoneMode.label}"
                    }
                    val boxW = 138.dp.toPx()
                    val bx = (cx - boxW / 2f).coerceIn(2f, (plotW - boxW).coerceAtLeast(2f))
                    drawRect(lab.textPrimary, Offset(bx, plotH + 2f), Size(boxW, timeAxisHeightPx - 4f))
                    drawContext.canvas.nativeCanvas.drawText(hoverTxt, bx + 5.dp.toPx(), plotH + 16.dp.toPx(), invPaint)
                }
            }

            // 3. Vela Unified Top-Left Telemetry: OHLC + TradingView Scripts Legend (Wind/Unwind) + Focused Trade Callout
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (state.showDrawingToolbar) 48.dp else 8.dp, top = 6.dp, end = 78.dp)
            ) {
                inspectedCandle?.let { bar ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = lab.chartBg.copy(alpha = 0.80f)
                    ) {
                        val isUp = bar.close >= bar.open
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            val fmtOhlc: (Double) -> String = { v ->
                                com.btcusdt.lab.engine.ReplayPaperEngine.formatReplayPrice(v, state.replayState) { fmtPrice(it) }
                            }
                            Text("O ${fmtOhlc(bar.open)}", fontFamily = MonoFont, fontSize = 9.5.sp, color = lab.textSecondary, maxLines = 1, softWrap = false)
                            Text("H ${fmtOhlc(bar.high)}", fontFamily = MonoFont, fontSize = 9.5.sp, color = lab.bullish, maxLines = 1, softWrap = false)
                            Text("L ${fmtOhlc(bar.low)}", fontFamily = MonoFont, fontSize = 9.5.sp, color = lab.bearish, maxLines = 1, softWrap = false)
                            Text("C ${fmtOhlc(bar.close)}", fontFamily = MonoFont, fontSize = 9.5.sp, color = if (isUp) lab.bullish else lab.bearish, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            if (state.layers.showAtr && atrSeries.isNotEmpty()) {
                                val atrVal = atrSeries.getOrNull(inspectedIdx) ?: atrSeries.lastOrNull() ?: 0.0
                                Text(
                                    "ATR(${state.layers.atrLength}) ${fmtPrice(atrVal)}",
                                    fontFamily = MonoFont,
                                    fontSize = 9.5.sp,
                                    color = lab.accentCyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // TradingView-style Chart Scripts Legend below OHLC
                if (state.chartScripts.isNotEmpty()) {
                    LaunchedEffect(
                        state.isScriptsLegendExpanded,
                        state.chartScripts.size,
                        state.settingsTargetChartScriptId
                    ) {
                        if (state.isScriptsLegendExpanded && state.settingsTargetChartScriptId == null) {
                            kotlinx.coroutines.delay(4_500L)
                            onToggleScriptsLegend()
                        }
                    }
                    val e20 = inspectedCandle?.let { ema20.getOrNull(inspectedIdx) ?: it.close }
                    val e50 = inspectedCandle?.let { ema50.getOrNull(inspectedIdx) ?: it.close }
                    val e200 = inspectedCandle?.let { ema200.getOrNull(inspectedIdx) ?: it.close }

                    AnimatedVisibility(
                        visible = state.isScriptsLegendExpanded,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            state.chartScripts.forEach { script ->
                                val isVis = script.visible
                                val isIndicator = script.kind == "indicator"
                                val activeBorder = when {
                                    !isVis -> lab.cardBorderSubtle
                                    script.isMatrixPreset -> lab.bullish.copy(alpha = 0.28f)
                                    isIndicator -> lab.cardBorderSubtle
                                    else -> lab.accentCyan.copy(alpha = 0.28f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isVis) lab.panelBg.copy(alpha = 0.88f) else lab.chartBg.copy(alpha = 0.56f),
                                    border = BorderStroke(1.dp, activeBorder),
                                    modifier = Modifier.testTag("chart_script_row_${script.id}")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = script.name,
                                                fontSize = 10.sp,
                                                fontWeight = if (isVis) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isVis) lab.textPrimary else lab.textMuted,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .clickable { onToggleScriptVisibility(script.id) }
                                            )
                                            if (script.showStats && isVis) {
                                                if (script.id == "ind_ema_ribbon" && e20 != null && e50 != null && e200 != null) {
                                                    Text(
                                                        "${e20.toInt()}/${e50.toInt()}/${e200.toInt()}",
                                                        fontFamily = MonoFont,
                                                        fontSize = 8.5.sp,
                                                        color = Color(0xFF38BDF8),
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                } else if (script.stats != null) {
                                                    val stNet = script.stats.reportedNet
                                                    val netShort = if (stNet >= 0) "+$${stNet.toInt()}" else "-$${(-stNet).toInt()}"
                                                    Text(
                                                        "$netShort • ${script.stats.closedPositions}t",
                                                        fontFamily = MonoFont,
                                                        fontSize = 8.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (stNet >= 0) lab.bullish else lab.bearish,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                            // Eye toggle ON/OFF for drawings/trades specific to this script
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clickable { onToggleScriptVisibility(script.id) }
                                                    .testTag("chart_script_eye_${script.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isVis) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                    contentDescription = "Toggle ${script.name} visibility",
                                                    tint = if (isVis) lab.accentCyan else lab.textMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            // Stats badge toggle
                                            if (script.kind == "strategy") {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clickable { onToggleScriptStats(script.id) }
                                                        .testTag("chart_script_stats_${script.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.BarChart,
                                                        contentDescription = "Toggle ${script.name} stats",
                                                        tint = if (script.showStats && isVis) lab.warningAmber else lab.textMuted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            // Settings icon: opens Pine Script settings & inputs specific to this script
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clickable { onOpenScriptSettings(script.id) }
                                                    .testTag("chart_script_settings_${script.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Settings,
                                                    contentDescription = "Settings for ${script.name}",
                                                    tint = if (isVis) lab.textPrimary else lab.textMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            // X icon: removes the script completely from chart
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clickable { onRemoveChartScript(script.id) }
                                                    .testTag("chart_script_remove_${script.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Remove ${script.name} from chart",
                                                    tint = lab.bearish.copy(alpha = if (isVis) 0.9f else 0.65f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Roll/Wind & Unwind Handle + Quick Script Selector Dropdown right below scripts list
                    var showChartScriptPicker by remember { mutableStateOf(false) }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = lab.panelElevated.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, lab.subtleBorder),
                            modifier = Modifier
                                .clickable { onToggleScriptsLegend() }
                                .testTag("chart_scripts_wind_handle")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isScriptsLegendExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (state.isScriptsLegendExpanded) "Roll up chart scripts" else "Unwind chart scripts",
                                    tint = lab.accentCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                if (!state.isScriptsLegendExpanded) {
                                    Text(
                                        "Scripts (${state.chartScripts.size})",
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = lab.textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = lab.panelElevated.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .clickable { showChartScriptPicker = true }
                                    .testTag("chart_scripts_add_dropdown")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Choose script", tint = lab.accentCyan, modifier = Modifier.size(11.dp))
                                    Text("Scripts", fontFamily = MonoFont, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = lab.accentCyan)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(12.dp))
                                }
                            }

                            DropdownMenu(
                                expanded = showChartScriptPicker,
                                onDismissRequest = { showChartScriptPicker = false },
                                containerColor = lab.panelElevated
                            ) {
                                if (state.chartScripts.none { it.id == "ind_ema_ribbon" }) {
                                    DropdownMenuItem(
                                        text = { Text("EMA Ribbon 20/50/200", color = lab.textPrimary, fontSize = 11.5.sp) },
                                        onClick = { showChartScriptPicker = false; onAttachScriptToChart("ind_ema_ribbon") }
                                    )
                                }
                                StrategyPresetTemplate.entries.forEach { tmpl ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(tmpl.title, color = lab.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                                Text(tmpl.subtitle, color = lab.textSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        },
                                        onClick = { showChartScriptPicker = false; onAttachScriptToChart("tpl:${tmpl.id}") }
                                    )
                                }
                                if (state.customPineScripts.isNotEmpty()) {
                                    HorizontalDivider(color = lab.subtleBorder)
                                    state.customPineScripts.forEach { cs ->
                                        DropdownMenuItem(
                                            text = {
                                                val liveSt = state.savedScriptStats[cs.id]
                                                val sub = if (liveSt != null) {
                                                    val syncTag = if (state.lastStrategySyncLabel.isNotBlank()) " • ${state.lastStrategySyncLabel}" else ""
                                                    "5Y+Live: ${fmtUsd(liveSt.reportedNet)} • ${liveSt.closedPositions}T • ${"%.1f".format(liveSt.winRate)}% WR$syncTag"
                                                } else cs.subtitle
                                                Column {
                                                    Text(cs.name, color = lab.bullish, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(sub, color = if (liveSt != null) lab.accentCyan else lab.textSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            },
                                            onClick = { showChartScriptPicker = false; onAttachScriptToChart("custom:${cs.id}") }
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = (if (state.layers.showLabels) lab.accentCyan else lab.panelElevated).copy(alpha = if (state.layers.showLabels) 0.18f else 0.88f),
                            border = BorderStroke(1.dp, if (state.layers.showLabels) lab.accentCyan.copy(alpha = 0.65f) else lab.subtleBorder),
                            modifier = Modifier
                                .clickable { onUpdateLayers { it.copy(showLabels = !it.showLabels) } }
                                .testTag("chart_labels_toggle")
                        ) {
                            Text(
                                text = if (state.layers.showLabels) "Labels: ON" else "Labels: OFF",
                                fontFamily = MonoFont,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.layers.showLabels) lab.accentCyan else lab.textMuted,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Focused Trade Callout Banner (stacks cleanly below Legend)
                state.focusedPosition?.let { pos ->
                    val sortedForStep = remember(state.allPositions) { state.allPositions.sortedBy { it.entryMs } }
                    val stepIdx = remember(pos, sortedForStep) {
                        sortedForStep.indexOfFirst { it.id == pos.id && it.entryMs == pos.entryMs }.coerceAtLeast(0)
                    }
                    val titleLabel = if (state.isCustomMatrixApplied) {
                        "${pos.id} ${pos.side} • ${pos.outcome.label} • ${fmtUsd(pos.reportedPnl)}"
                    } else {
                        "Zone ${pos.zone} ${pos.side} • ${pos.outcome.label} • ${fmtUsd(pos.reportedPnl)} (${pos.durationMinutes}m)"
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.panelElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, if (pos.reportedPnl >= 0) lab.bullish else lab.bearish)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { onBackToTrades() }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Trades",
                                    tint = lab.accentCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = titleLabel,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pos.reportedPnl >= 0) lab.bullish else lab.bearish,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (sortedForStep.size > 1) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onStepFocusedTrade(-1) }
                                ) {
                                    Text(
                                        text = "◀",
                                        fontFamily = MonoFont,
                                        fontSize = 12.sp,
                                        color = lab.accentCyan
                                    )
                                }
                                Text(
                                    text = "${stepIdx + 1}/${sortedForStep.size}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable { onStepFocusedTrade(1) }
                                ) {
                                    Text(
                                        text = "▶",
                                        fontFamily = MonoFont,
                                        fontSize = 12.sp,
                                        color = lab.accentCyan
                                    )
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { onClearFocusedTrade() }
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear focused trade",
                                    tint = lab.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3b. Top-right collapsible 3-preset live status table (mirrors MT5 chart HUD)
            if (state.mt5Snapshot.eaHud != null) {
                ThreeStratLiveTableOverlay(
                    hud = state.mt5Snapshot.eaHud,
                    autoStatus = state.mt5AutoStatus,
                    symbolLabel = state.activeSymbol.displayPair,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(
                            top = if (state.isChartFullscreen) 46.dp else 6.dp,
                            end = 56.dp
                        )
                )
            }

            // 4. Left-Edge Collapsible Vela Drawing Toolbar + Slim Expand Handle
            if (!state.showDrawingToolbar) {
                VelaDrawingEdgeHandle(
                    activeTool = state.activeDrawingTool,
                    onExpand = onToggleDrawingToolbar,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(bottom = 28.dp)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = state.showDrawingToolbar,
                enter = slideInHorizontally { -it } + fadeIn(),
                exit = slideOutHorizontally { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp, bottom = 28.dp)
            ) {
                VelaDrawingToolbar(
                    activeTool = state.activeDrawingTool,
                    showDrawings = state.layers.showUserDrawings,
                    hasUserDrawings = state.userDrawings.isNotEmpty(),
                    snapToOhlc = state.snapToOhlc,
                    indicatorsEnabled = state.indicatorSettings.anyEnabled(),
                    replayActive = state.replayState.active,
                    customPaletteEnabled = state.customThemePalette.enabled,
                    orderBoardOpen = showOrderBoard,
                    themeMode = state.themeMode,
                    onSelectTool = { tool ->
                        pendingDrawingAnchor = null
                        onSelectDrawingTool(tool)
                    },
                    onToggleShowDrawings = { onUpdateLayers { it.copy(showUserDrawings = !it.showUserDrawings, showFibonacci = !it.showFibonacci || !it.showUserDrawings) } },
                    onToggleSnap = onToggleSnapToOhlc,
                    onUndoDrawing = onUndoDrawing,
                    onClearDrawings = onClearDrawings,
                    onOpenIndicators = { showIndicatorsSheet = true },
                    onToggleReplay = {
                        if (state.replayState.active) onExitReplay()
                        else onStartReplay((candles.size - 32).coerceAtLeast(10))
                    },
                    onOpenPalette = { showPaletteSheet = true },
                    onToggleOrderBoard = { showOrderBoard = !showOrderBoard },
                    onToggleTheme = onToggleTheme,
                    onCollapse = onToggleDrawingToolbar
                )
            }

            // 5. Active Drawing Tool Instruction Pill
            if (state.activeDrawingTool != VelaDrawingTool.CURSOR) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = (if (lab.isDark) Color.White else lab.accentCyan).copy(alpha = 0.94f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hint = when {
                            state.activeDrawingTool.pointsNeeded == 1 -> "Tap chart to place ${state.activeDrawingTool.label}"
                            pendingDrawingAnchor == null -> "Tap point 1 for ${state.activeDrawingTool.label}"
                            else -> "Tap point 2 to finish ${state.activeDrawingTool.label}"
                        }
                        Text(hint, fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Cancel drawing",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp).clickable {
                                pendingDrawingAnchor = null
                                onSelectDrawingTool(VelaDrawingTool.CURSOR)
                            }
                        )
                    }
                }
            }

            // 6. Focused Trade Callout is rendered stacked inside #3 Top-Left Column above so it never overlaps Legend

            // 6b. Crosshair '+' Add Price Alert Button (right edge of chart, aligned to crosshair Y)
            val activeChIdx = crosshairBarIndex
            if (activeChIdx != null && activeChIdx in candles.indices && crosshairPlotXPx > 0f && crosshairPlotYPx >= 0f) {
                val activeChPrice = crosshairPrice ?: candles[activeChIdx].close
                val density = androidx.compose.ui.platform.LocalDensity.current
                val xOff = with(density) { (crosshairPlotXPx - 28.dp.toPx()).roundToInt().coerceAtLeast(0) }
                val yOff = with(density) { (crosshairPlotYPx - 13.dp.toPx()).roundToInt().coerceAtLeast(0) }
                Surface(
                    shape = CircleShape,
                    color = lab.warningAmber,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(x = xOff, y = yOff) }
                        .size(26.dp)
                        .clickable { pendingAlertPrice = activeChPrice }
                        .testTag("crosshair_add_alert_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Add price alert",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 6c. Mouse Hover / Crosshair Trade Tooltip + Fullscreen Exit Pill + Auto Y Pill (O(log N) binary search)
            val hoveredTrade = remember(crosshairBarIndex, candles, sortedPositions) {
                val idx = crosshairBarIndex ?: return@remember null
                val bar = candles.getOrNull(idx) ?: return@remember null
                val tolMs = barStepMs * 3L / 2L
                val startScan = lowerBoundPositions(sortedPositions, bar.openTimeMs - 14L * 86_400_000L)
                var hit: AccountedPosition? = null
                for (i in startScan until sortedPositions.size) {
                    val pos = sortedPositions[i]
                    if (pos.entryMs > bar.openTimeMs + tolMs) break
                    if (abs(pos.entryMs - bar.openTimeMs) <= tolMs || abs(pos.exitMs - bar.openTimeMs) <= tolMs) {
                        hit = pos
                        break
                    }
                }
                hit
            }
            if (hoveredTrade != null && crosshairBarIndex != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = lab.panelElevated.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, if (hoveredTrade.reportedPnl >= 0) lab.bullish else lab.bearish),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 74.dp)
                        .clickable { onClearFocusedTrade(); }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = "${hoveredTrade.id} • Zone ${hoveredTrade.zone} ${hoveredTrade.side} (${hoveredTrade.outcome.label})",
                            fontFamily = MonoFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hoveredTrade.reportedPnl >= 0) lab.bullish else lab.bearish
                        )
                        Text(
                            text = "${fmtPrice(hoveredTrade.entryPrice)} → ${fmtPrice(hoveredTrade.exitPrice)} • Net ${fmtUsd(hoveredTrade.reportedPnl)} (${"%.2f".format(hoveredTrade.reportedPnl / 100.0)}R)",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = lab.textPrimary
                        )
                    }
                }
            }

            if (state.isChartFullscreen) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = lab.panelElevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 70.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${state.activeSymbol.displayPair} ${state.activeTimeframe.label}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = lab.textPrimary,
                            modifier = Modifier.clickable { showAllTfSheet = true }
                        )
                        Icon(
                            Icons.Default.FullscreenExit,
                            contentDescription = "Exit Fullscreen",
                            tint = lab.accentCyan,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onToggleFullscreen() }
                        )
                    }
                }
            }

            if (isManualY) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = lab.accentCyan.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 32.dp)
                        .clickable {
                            isManualY = false
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                ) {
                    Text(
                        text = "Auto Y",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            // 7. Full-Width B/C Order Board Popup (toggled from Header icon beside TF selector)
            androidx.compose.animation.AnimatedVisibility(
                visible = showOrderBoard,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                OrderBoardCard(
                    plans = boardPlans,
                    positions = state.allPositions,
                    openLegs = state.openLegs,
                    onDismiss = { showOrderBoard = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 8. Floating Quick Controls (Bottom): Animated + / - / Reset Chart View
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = if (state.showDrawingToolbar) 48.dp else 8.dp, end = 68.dp, bottom = 34.dp)
                    .horizontalScroll(rememberScrollState())
            ) {

                val ctrlTint = if (lab.isDark) Color.White else lab.accentCyan
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = lab.panelElevated.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clickable {
                                    if (candles.isNotEmpty()) {
                                        val centerBar = rightBarFloat - visibleBars * 0.5f
                                        val newVis = visibleBars * 0.72f
                                        animateChartViewTo(newVis, centerBar + newVis * 0.5f)
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .testTag("chart_zoom_in_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom in chart", tint = ctrlTint, modifier = Modifier.size(14.dp))
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(lab.subtleBorder)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clickable {
                                    if (candles.isNotEmpty()) {
                                        val centerBar = rightBarFloat - visibleBars * 0.5f
                                        val newVis = visibleBars * 1.38f
                                        animateChartViewTo(newVis, centerBar + newVis * 0.5f)
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .testTag("chart_zoom_out_button")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom out chart", tint = ctrlTint, modifier = Modifier.size(14.dp))
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(lab.subtleBorder)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clickable {
                                    crosshairBarIndex = null
                                    crosshairPrice = null
                                    radialWheelCenter = null
                                    isManualY = false
                                    if (state.replayState.active) {
                                        val vis = visibleBars.coerceIn(24f, 120f)
                                        rightBarFloat = (state.replayState.cursorIndex + vis * 0.5f).coerceIn(1f, candles.size + 100f)
                                    } else {
                                        visibleBars = 60f.coerceAtMost(candles.size.toFloat().coerceAtLeast(24f))
                                        rightBarFloat = candles.size.toFloat() + 6f
                                        onJumpLatest()
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .testTag("chart_reset_view_button")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset chart view", tint = ctrlTint, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // 8b. TradingView Bottom-Right Auto-Scale ("A") Toggle Corner
            val autoScaleCol = if (!isManualY) (if (lab.isDark) Color.White else lab.accentCyan) else lab.textMuted
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .width(64.dp)
                    .height(26.dp)
                    .clickable {
                        isManualY = !isManualY
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    .testTag("chart_autoscale_toggle")
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (!isManualY) autoScaleCol.copy(alpha = 0.16f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (!isManualY) autoScaleCol.copy(alpha = 0.6f) else lab.subtleBorder)
                ) {
                    Text(
                        text = "A",
                        fontFamily = MonoFont,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = autoScaleCol,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }

            // 9. MT5-Style Radial Wheel
            androidx.compose.animation.AnimatedVisibility(
                visible = radialWheelCenter != null,
                enter = fadeIn(animationSpec = tween(140)),
                exit = fadeOut(animationSpec = tween(120))
            ) {
                radialWheelCenter?.let { rawCenter ->
                    val wheelRadiusPx = with(density) { 122.dp.toPx() }
                    val clampedX = rawCenter.x.coerceIn(wheelRadiusPx + 12f, (stageW - wheelRadiusPx - 12f).coerceAtLeast(wheelRadiusPx + 12f))
                    val clampedY = rawCenter.y.coerceIn(wheelRadiusPx + 12f, (stageH - wheelRadiusPx - 12f).coerceAtLeast(wheelRadiusPx + 12f))
                    RadialActionWheel(
                        centerPx = Offset(clampedX, clampedY),
                        activeTfLabel = state.activeTimeframe.label,
                        onDismiss = { radialWheelCenter = null },
                        onSelectItem = { item ->
                            radialWheelCenter = null
                            when (item.id) {
                                "ALL_TF" -> showAllTfSheet = true
                                "LAYERS" -> showLayersSheet = true
                                "LATEST" -> onJumpLatest()
                                else -> item.timeframe?.let(onSelectTimeframe)
                            }
                        }
                    )
                }
            }
        }

        // 2b. Stacked Oscillator Sub-Panes (RSI 14, MACD 12/26/9, Stochastic 14/3/3)
        OscillatorSubPanes(
            settings = state.indicatorSettings,
            indicators = state.computedIndicators,
            candleCount = candles.size,
            rightBarFloat = rightBarFloat,
            visibleBars = visibleBars,
            priceAxisWidthPx = priceAxisWidthPx
        )

        // 2c. Bar-by-Bar Replay & Paper Trading HUD + Dock
        if (state.replayState.active) {
            val replayPrice = candles.lastOrNull()?.close ?: state.lastSyncedPrice ?: 0.0
            ReplayTopHudBar(
                replay = state.replayState,
                currentPrice = replayPrice,
                onMoveBe = onMoveReplayBe,
                onCloseHalf = onCloseReplayHalf,
                onClosePosition = onClosePaperPosition,
                onReversePosition = onReverseReplayPosition
            )
            ReplayPaperTradingBar(
                replay = state.replayState,
                currentPrice = replayPrice,
                tapToPlaceActive = tapToPlaceOrder,
                onToggleTapToPlace = { tapToPlaceOrder = !tapToPlaceOrder },
                onTogglePlay = onToggleReplayPlay,
                onStepBack = onStepReplayBack,
                onStepForward = onStepReplay,
                onJumpNextDay = onJumpReplayNextDay,
                onEditTargetTime = { showEditReplayTimeDialog = true },
                onSetSpeed = onSetReplaySpeed,
                onSetRisk = onSetReplayRisk,
                onSetRr = onSetReplayRr,
                onExitReplay = onExitReplay,
                onPlaceOrder = onPlacePaperOrder,
                onConfirmDraftOrder = onConfirmDraftOrder,
                onDiscardDraftOrder = onDiscardDraftOrder,
                onCancelAllOrders = onCancelAllReplayOrders,
                onPlaceP05Bc = onPlaceReplayP05Bc,
                onToggleFibTool = {
                    val next = if (state.activeDrawingTool == VelaDrawingTool.FIBONACCI) VelaDrawingTool.CURSOR else VelaDrawingTool.FIBONACCI
                    onSelectDrawingTool(next)
                },
                fibActive = state.activeDrawingTool == VelaDrawingTool.FIBONACCI,
                onOpenLedger = { showReplayLedger = true }
            )
        }
        if (showReplayLedger && state.replayState.active) {
            ReplayLedgerSheet(
                replay = state.replayState,
                currentPrice = candles.lastOrNull()?.close ?: state.lastSyncedPrice ?: 0.0,
                onDismiss = { showReplayLedger = false },
                onCancelPendingOrder = onCancelReplayOrder,
                onSelectTradeTime = { targetMs ->
                    val idx = candles.indexOfFirst { it.openTimeMs >= targetMs }.takeIf { it >= 0 } ?: candles.lastIndex
                    rightBarFloat = (idx + visibleBars * 0.5f).coerceIn(1f, candles.size + 100f)
                    showReplayLedger = false
                },
                onRevealDate = onRevealBlindReplayDate
            )
        }

        // 3. Vela Bottom Timeline Range Strip (1D | 1W | 1M | 1Y | 5Y | Calendar | Alerts)
        VelaTimelineBar(
            candles = candles,
            firstVisProvider = {
                if (candles.isNotEmpty()) rightBarFloat.roundToInt().minus(visibleBars.roundToInt()).coerceIn(0, candles.lastIndex) else 0
            },
            lastVisProvider = {
                if (candles.isNotEmpty()) rightBarFloat.roundToInt().coerceIn(0, candles.lastIndex) else 0
            },
            timezone = state.timezoneMode,
            alertCount = state.priceAlerts.count { it.symbol == state.activeSymbol.symbol },
            replayActive = state.replayState.active,
            onSelectRangeDays = onSelectTimelineRange,
            onOpenSessionPicker = { showSessionPicker = true },
            onOpenAlerts = { showAlertsManager = true },
            onToggleReplay = { if (state.replayState.active) onExitReplay() else showStartReplaySheet = true }
        )
    }

    if (showStartReplaySheet) {
        val defMs = fullCandles.getOrNull((fullCandles.size - 32).coerceAtLeast(0))?.openTimeMs ?: System.currentTimeMillis()
        StartReplaySheet(
            initialHourIst = state.replayState.targetHourIst,
            initialMinIst = state.replayState.targetMinIst,
            defaultStartMs = defMs,
            onDismiss = { showStartReplaySheet = false },
            onStartReplay = { startMs, h, m, blind, dispMode ->
                showStartReplaySheet = false
                onStartReplayAtDateTime(startMs, h, m, blind, dispMode)
            }
        )
    }

    if (showEditReplayTimeDialog) {
        EditReplayTargetTimeDialog(
            currentHour = state.replayState.targetHourIst,
            currentMin = state.replayState.targetMinIst,
            onDismiss = { showEditReplayTimeDialog = false },
            onSave = { h, m ->
                showEditReplayTimeDialog = false
                onSetReplayTargetTime(h, m)
            }
        )
    }

    if (showHeartbeatDialog) {
        val autoSt = state.mt5AutoStatus
        AlertDialog(
            onDismissRequest = { showHeartbeatDialog = false },
            containerColor = lab.panelElevated,
            title = { Text("Auto-Trader Heartbeat", style = MaterialTheme.typography.titleMedium, color = lab.accentCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (autoSt == null) {
                        Text("Bridge unreachable — auto-trader status unavailable.", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bearish)
                    } else {
                        val mt5Ok = state.mt5Snapshot.account != null && state.mt5Snapshot.error == null
                        Text("Mac Bridge: ${if (autoSt != null) "ONLINE" else "OFFLINE"}", fontFamily = MonoFont, fontSize = 11.sp, color = if (autoSt != null) lab.bullish else lab.bearish)
                        Text("MT5 Terminal: ${if (mt5Ok) "CONNECTED" else "DISCONNECTED"}", fontFamily = MonoFont, fontSize = 11.sp, color = if (mt5Ok) lab.bullish else lab.bearish)
                        Text("Armed: ${if (autoSt.armed) "YES" else "NO"} • Mode: ${if (autoSt.dryRun) "DRY" else "LIVE"}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary)
                        Text("News Guard: ${if (autoSt.newsBlackoutActive) "BLACKOUT (${autoSt.newsBlackoutTitle})" else "CLEAR"}", fontFamily = MonoFont, fontSize = 11.sp, color = if (autoSt.newsBlackoutActive) lab.tokyoPurple else lab.bullish)
                        Text("FundingPips M1: ${if (state.wsConnected) "LIVE" else "ARCHIVE ONLY"}", fontFamily = MonoFont, fontSize = 11.sp, color = if (state.wsConnected) lab.bullish else lab.warningAmber)
                        Text("Phase: ${autoSt.phase.ifBlank { "—" }}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        Text("Last Heartbeat: ${autoSt.lastUpdateUtc.ifBlank { "—" }}", fontFamily = MonoFont, fontSize = 10.5.sp, color = lab.textSecondary)
                        if (!autoSt.lastError.isNullOrBlank()) {
                            Text("Error: ${autoSt.lastError}", fontFamily = MonoFont, fontSize = 10.5.sp, color = lab.bearish)
                        }
                        if (autoSt.parkedOrders.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Watching Parked Orders (${autoSt.parkedOrders.size}):", fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = lab.accentCyan)
                            autoSt.parkedOrders.forEach { pk ->
                                Text("• Z-${pk.zone} ${pk.side} ${pk.lots} @ ${"%.2f".format(pk.entry)} (${pk.reason.substringBefore(" (")})", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHeartbeatDialog = false }) { Text("Close") }
            }
        )
    }

    // Bottom Sheet 1: Complete 17-Interval All Timeframes Picker
    // MT5 Chart Drag Confirmation Dialog
    mt5PendingDragConfirm?.let { (kind, id, newPrice) ->
        val pos = state.mt5Snapshot.positions.firstOrNull { it.id == id }
        val ord = state.mt5Snapshot.orders.firstOrNull { it.id == id }
        val label = when (kind) {
            "POS_SL" -> "Position #$id Stop Loss → ${fmtPrice(newPrice)}"
            "POS_TP" -> "Position #$id Take Profit → ${fmtPrice(newPrice)}"
            "ORD_ENTRY" -> "Pending #$id Entry → ${fmtPrice(newPrice)}"
            "ORD_SL" -> "Pending #$id Stop Loss → ${fmtPrice(newPrice)}"
            else -> "Pending #$id Take Profit → ${fmtPrice(newPrice)}"
        }
        AlertDialog(
            onDismissRequest = { mt5PendingDragConfirm = null },
            containerColor = lab.panelElevated,
            title = { Text("Confirm MT5 Chart Edit", color = lab.accentCyan) },
            text = { Text(label, fontFamily = MonoFont, fontSize = 12.sp, color = lab.textPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            kind == "POS_SL" && pos != null -> onModifyMt5Position(pos.id, newPrice, pos.takeProfit)
                            kind == "POS_TP" && pos != null -> onModifyMt5Position(pos.id, pos.stopLoss, newPrice)
                            kind == "ORD_ENTRY" && ord != null -> onModifyMt5Order(ord.id, newPrice, ord.stopLoss, ord.takeProfit)
                            kind == "ORD_SL" && ord != null -> onModifyMt5Order(ord.id, ord.openPrice, newPrice, ord.takeProfit)
                            kind == "ORD_TP" && ord != null -> onModifyMt5Order(ord.id, ord.openPrice, ord.stopLoss, newPrice)
                        }
                        mt5PendingDragConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black)
                ) { Text("Apply to MT5", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { mt5PendingDragConfirm = null }) { Text("Cancel", color = lab.textSecondary) }
            }
        )
    }

    // MT5 Tap-to-Edit Live Position Dialog
    mt5EditPosId?.let { pid ->
        val pos = state.mt5Snapshot.positions.firstOrNull { it.id == pid }
        if (pos == null) {
            mt5EditPosId = null
        } else {
            var slText by remember(pos.id) { mutableStateOf(pos.stopLoss?.takeIf { it > 0.0 }?.toString() ?: "") }
            var tpText by remember(pos.id) { mutableStateOf(pos.takeProfit?.takeIf { it > 0.0 }?.toString() ?: "") }
            AlertDialog(
                onDismissRequest = { mt5EditPosId = null },
                containerColor = lab.panelElevated,
                title = { Text("Edit MT5 ${pos.symbol} #${pos.id}", color = lab.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${if (pos.type.contains("BUY", true)) "BUY" else "SELL"} ${pos.volume} lots @ ${fmtPrice(pos.openPrice)}",
                            fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan
                        )
                        OutlinedTextField(
                            value = slText,
                            onValueChange = { slText = it },
                            label = { Text("Stop Loss") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                        )
                        OutlinedTextField(
                            value = tpText,
                            onValueChange = { tpText = it },
                            label = { Text("Take Profit") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                        )
                        OutlinedButton(
                            onClick = {
                                onCloseMt5Position(pos.id, pos.volume)
                                mt5EditPosId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Close Position Now", color = lab.bearish, fontWeight = FontWeight.Bold) }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = true,
                        onClick = {
                            onModifyMt5Position(pos.id, slText.toDoubleOrNull(), tpText.toDoubleOrNull())
                            mt5EditPosId = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                    ) { Text("Update SL/TP", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { mt5EditPosId = null }) { Text("Close", color = lab.textSecondary) }
                }
            )
        }
    }

    // MT5 Tap-to-Edit Pending Order Dialog
    mt5EditOrdId?.let { oid ->
        val ord = state.mt5Snapshot.orders.firstOrNull { it.id == oid }
        if (ord == null) {
            mt5EditOrdId = null
        } else {
            var entryText by remember(ord.id) { mutableStateOf(ord.openPrice.toString()) }
            var slText by remember(ord.id) { mutableStateOf(ord.stopLoss?.takeIf { it > 0.0 }?.toString() ?: "") }
            var tpText by remember(ord.id) { mutableStateOf(ord.takeProfit?.takeIf { it > 0.0 }?.toString() ?: "") }
            AlertDialog(
                onDismissRequest = { mt5EditOrdId = null },
                containerColor = lab.panelElevated,
                title = { Text("Edit Pending ${ord.symbol} #${ord.id}", color = lab.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = entryText,
                            onValueChange = { entryText = it },
                            label = { Text("Entry Price") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                        )
                        OutlinedTextField(
                            value = slText,
                            onValueChange = { slText = it },
                            label = { Text("Stop Loss") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                        )
                        OutlinedTextField(
                            value = tpText,
                            onValueChange = { tpText = it },
                            label = { Text("Take Profit") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                        )
                        OutlinedButton(
                            onClick = {
                                onCancelMt5Order(ord.id)
                                mt5EditOrdId = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Cancel Pending Order", color = lab.bearish, fontWeight = FontWeight.Bold) }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = true,
                        onClick = {
                            onModifyMt5Order(ord.id, entryText.toDoubleOrNull() ?: ord.openPrice, slText.toDoubleOrNull(), tpText.toDoubleOrNull())
                            mt5EditOrdId = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                    ) { Text("Update Order", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { mt5EditOrdId = null }) { Text("Close", color = lab.textSecondary) }
                }
            )
        }
    }

    if (showAllTfSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAllTfSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
                Text("Select Chart Timeframe (17 Intervals)", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text("1H–1D aggregate the archive. 1m–45m stream live market klines.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                Spacer(Modifier.height(12.dp))
                SelectablePill("Auto (1H Archive)", state.activeTimeframe == Timeframe.AUTO, { onSelectTimeframe(Timeframe.AUTO); showAllTfSheet = false }, tag = "tf_auto")
                Spacer(Modifier.height(12.dp))
                Text("Intraday", style = MaterialTheme.typography.labelMedium, color = lab.textMuted)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Timeframe.minuteFrames.forEach { tf ->
                        SelectablePill(tf.label, state.activeTimeframe == tf, { onSelectTimeframe(tf); showAllTfSheet = false }, tag = "tf_${tf.label}")
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Hourly & Daily", style = MaterialTheme.typography.labelMedium, color = lab.textMuted)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Timeframe.hourDayFrames.forEach { tf ->
                        SelectablePill(tf.label, state.activeTimeframe == tf, { onSelectTimeframe(tf); showAllTfSheet = false }, tag = "tf_${tf.label}")
                    }
                }
            }
        }
    }

    // Bottom Sheet 2: Layers & Vela Indicator Settings
    pendingAlertPrice?.let { alertPrice ->
        AlertDialog(
            onDismissRequest = { pendingAlertPrice = null },
            containerColor = lab.panelElevated,
            title = {
                Text(
                    "Add Price Alert",
                    style = MaterialTheme.typography.titleMedium,
                    color = lab.warningAmber
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${state.activeSymbol.displayPair} @ ${fmtPrice(alertPrice)}",
                        fontFamily = MonoFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.textPrimary
                    )
                    Text(
                        "Triggers once when price crosses this level, then removes automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddPriceAlert(alertPrice)
                        pendingAlertPrice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.warningAmber, contentColor = Color.Black),
                    modifier = Modifier.testTag("confirm_add_price_alert_button")
                ) {
                    Text("Add Price Alert", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAlertPrice = null }) {
                    Text("Cancel", color = lab.textSecondary)
                }
            }
        )
    }

    if (showAlertsManager) {
        val alertCtx = LocalContext.current
        val symAlerts = state.priceAlerts.filter { it.symbol == state.activeSymbol.symbol }
        var alertSoundLabel by remember { mutableStateOf(PriceTouchNotifier.getSelectedSoundLabel(alertCtx)) }
        var usingDefaultBell by remember { mutableStateOf(PriceTouchNotifier.isUsingDefaultBell(alertCtx)) }
        val soundPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                }
                PriceTouchNotifier.setCustomSystemSound(alertCtx, pickedUri)
                alertSoundLabel = PriceTouchNotifier.getSelectedSoundLabel(alertCtx)
                usingDefaultBell = PriceTouchNotifier.isUsingDefaultBell(alertCtx)
            }
        }
        ModalBottomSheet(onDismissRequest = { showAlertsManager = false }, containerColor = lab.panelBg) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Active Price Alerts (${symAlerts.size})", style = MaterialTheme.typography.titleMedium, color = lab.warningAmber)
                        Text("${state.activeSymbol.displayPair} • Auto-removed once crossed", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                    }
                    if (symAlerts.isNotEmpty()) {
                        TextButton(onClick = {
                            onClearPriceAlerts()
                            showAlertsManager = false
                        }) {
                            Text("Clear All", color = lab.bearish, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.panelElevated,
                    border = BorderStroke(1.dp, lab.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                                Column {
                                    Text("Notification Sound", fontSize = 11.sp, color = lab.textSecondary)
                                    Text(
                                        alertSoundLabel,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                            TextButton(
                                onClick = { PriceTouchNotifier.sendTestAlertNotification(alertCtx) },
                                modifier = Modifier.testTag("test_alert_sound_button")
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test", color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    PriceTouchNotifier.resetToDefaultBell(alertCtx)
                                    alertSoundLabel = PriceTouchNotifier.getSelectedSoundLabel(alertCtx)
                                    usingDefaultBell = PriceTouchNotifier.isUsingDefaultBell(alertCtx)
                                },
                                border = BorderStroke(1.dp, if (usingDefaultBell) lab.warningAmber else lab.subtleBorder),
                                modifier = Modifier.weight(1f).testTag("use_unique_bell_button")
                            ) {
                                Text(
                                    "Unique Bell",
                                    fontSize = 12.sp,
                                    color = if (usingDefaultBell) lab.warningAmber else lab.textPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Price Alert Sound")
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                        putExtra(
                                            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                            if (usingDefaultBell) null else PriceTouchNotifier.getSelectedSoundUri(alertCtx)
                                        )
                                    }
                                    soundPickerLauncher.launch(pickerIntent)
                                },
                                border = BorderStroke(1.dp, if (!usingDefaultBell) lab.accentCyan else lab.subtleBorder),
                                modifier = Modifier.weight(1f).testTag("pick_system_sound_button")
                            ) {
                                Text(
                                    "System Sound",
                                    fontSize = 12.sp,
                                    color = if (!usingDefaultBell) lab.accentCyan else lab.textPrimary
                                )
                            }
                        }
                    }
                }
                if (symAlerts.isEmpty()) {
                    Text(
                        "No active alerts. Long-press the chart to place the crosshair and tap + to add an alert.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(symAlerts, key = { it.id }) { alert ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelElevated,
                                border = BorderStroke(1.dp, lab.warningAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Notifications, contentDescription = null, tint = lab.warningAmber, modifier = Modifier.size(16.dp))
                                        Text(
                                            fmtPrice(alert.price),
                                            fontFamily = MonoFont,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = lab.textPrimary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemovePriceAlert(alert.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove alert", tint = lab.bearish, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            val l = state.layers
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Vela Style, Indicators & Overlay Layers", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChartType.entries.forEach { ct ->
                        SelectablePill(ct.label, state.chartType == ct, { onSelectChartType(ct) }, tag = "chart_type_${ct.name}")
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Vela Indicators & Drawings", style = MaterialTheme.typography.labelMedium, color = lab.textMuted)
                LayerToggleRow("EMA 3 / 20 / 50 / 200 Lines", Color(0xFF38BDF8), l.showEmas) { v -> onUpdateLayers { it.copy(showEmas = v) } }
                LayerToggleRow("ATR (${l.atrLength}) Always-On Readout", lab.accentCyan, l.showAtr) { v -> onUpdateLayers { it.copy(showAtr = v) } }
                if (l.showAtr) {
                    var atrDraft by remember(l.atrLength) { mutableStateOf(l.atrLength.toString()) }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 2.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = atrDraft,
                            onValueChange = { next ->
                                atrDraft = next.filter { it.isDigit() }.take(3)
                                atrDraft.toIntOrNull()?.let { len ->
                                    if (len in 1..200) onUpdateLayers { it.copy(atrLength = len) }
                                }
                            },
                            label = { Text("ATR Length", fontSize = 10.sp) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                            modifier = Modifier.width(105.dp)
                        )
                        listOf(7, 14, 21).forEach { presetLen ->
                            SelectablePill(
                                label = "ATR $presetLen",
                                selected = l.atrLength == presetLen,
                                accentColor = lab.accentCyan,
                                onClick = {
                                    atrDraft = presetLen.toString()
                                    onUpdateLayers { it.copy(atrLength = presetLen) }
                                }
                            )
                        }
                    }
                }
                LayerToggleRow("SL / TP Risk-Reward Shaded Zones", lab.bullish, l.showRiskRewardBoxes) { v -> onUpdateLayers { it.copy(showRiskRewardBoxes = v) } }
                LayerToggleRow("User Vela Drawings", lab.warningAmber, l.showUserDrawings) { v -> onUpdateLayers { it.copy(showUserDrawings = v) } }
                HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 6.dp))
                Text("Sessions & Strategy Geometry", style = MaterialTheme.typography.labelMedium, color = lab.textMuted)
                LayerToggleRow("Tokyo Session (04:30–10:30 IST)", lab.tokyoPurple, l.showTokyo) { v -> onUpdateLayers { it.copy(showTokyo = v) } }
                LayerToggleRow("Gap Window (10:30–12:30 IST)", lab.gapAmber, l.showGap) { v -> onUpdateLayers { it.copy(showGap = v) } }
                LayerToggleRow("London Session (12:30–21:30 IST)", lab.londonCyan, l.showLondon) { v -> onUpdateLayers { it.copy(showLondon = v) } }
                LayerToggleRow("Fibonacci Planned Levels & Risk", lab.accentCyan, l.showFibonacci) { v -> onUpdateLayers { it.copy(showFibonacci = v) } }
                LayerToggleRow("Zone A (Buy 0.3 / 0.0 / 1.9)", lab.zoneBuyGreen, l.showZoneA) { v -> onUpdateLayers { it.copy(showZoneA = v) } }
                LayerToggleRow("Zone B (Buy -2.2 / -2.5 / -0.5)", lab.zoneBuyGreen, l.showZoneB) { v -> onUpdateLayers { it.copy(showZoneB = v) } }
                LayerToggleRow("Zone C (Sell 2.1 / 2.6 / -0.5)", lab.zoneSellTeal, l.showZoneC) { v -> onUpdateLayers { it.copy(showZoneC = v) } }
                LayerToggleRow("Zone D (Sell 2.8 / 3.4 / 0.3)", lab.zoneSellTeal, l.showZoneD) { v -> onUpdateLayers { it.copy(showZoneD = v) } }
                HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 6.dp))
                LayerToggleRow("Overlay Labels & Badges", lab.textSecondary, l.showLabels) { v -> onUpdateLayers { it.copy(showLabels = v) } }
                LayerToggleRow("Box & Zone Shading Fills", lab.textSecondary, l.showFills) { v -> onUpdateLayers { it.copy(showFills = v) } }
                LayerToggleRow("Executed Trade Markers", lab.bullish, l.showTradeMarkers) { v -> onUpdateLayers { it.copy(showTradeMarkers = v) } }
                LayerToggleRow("Volume Histogram", lab.textSecondary, l.showVolume) { v -> onUpdateLayers { it.copy(showVolume = v) } }
            }
        }
    }

    // Bottom Sheet 3: Session Date Selector & Fit Session
    if (showSessionPicker) {
        val uniqueSessions = remember(state.plans) {
            state.plans.map { it.sessionMs }.distinct().sortedDescending().take(240)
        }
        ModalBottomSheet(onDismissRequest = { showSessionPicker = false }, containerColor = lab.panelBg) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("Jump & Fit Trading Session", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                Text("Select a Tokyo–London session date to center the Vela chart on its formation and A–D plans.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(uniqueSessions, key = { it }) { sessMs ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.panelElevated,
                            border = BorderStroke(1.dp, lab.subtleBorder),
                            modifier = Modifier.fillMaxWidth().clickable {
                                showSessionPicker = false
                                onJumpSession(sessMs)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val itemAccent = if (lab.isDark) Color.White else lab.accentCyan
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, tint = itemAccent, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(RepoDataLoader.formatTimestamp(sessMs, state.timezoneMode), fontFamily = MonoFont, fontSize = 12.sp, color = lab.textPrimary)
                                }
                                Text("Fit →", fontFamily = MonoFont, fontSize = 11.sp, color = itemAccent)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showIndicatorsSheet) {
        IndicatorsModalSheet(
            settings = state.indicatorSettings,
            showMacroEvents = state.showMacroEvents,
            priceTouchEnabled = state.priceTouchEnabled,
            onUpdate = onUpdateIndicatorSettings,
            onToggleMacroEvents = onToggleMacroEvents,
            onTogglePriceTouch = onTogglePriceTouch,
            onDismiss = { showIndicatorsSheet = false }
        )
    }

    if (showPaletteSheet) {
        ThemePaletteModalSheet(
            palette = state.customThemePalette,
            onUpdatePalette = onUpdateCustomThemePalette,
            onDismiss = { showPaletteSheet = false }
        )
    }

    // Bottom Sheet 6: Chart Script Settings & Dynamic Pine Inputs Modal
    val targetScript = state.settingsTargetChartScriptId?.let { id ->
        state.chartScripts.firstOrNull { it.id == id }
    }
    if (targetScript != null) {
        ChartScriptSettingsModalSheet(
            script = targetScript,
            onToggleVisible = { onToggleScriptVisibility(targetScript.id) },
            onToggleStats = { onToggleScriptStats(targetScript.id) },
            onRemove = {
                onRemoveChartScript(targetScript.id)
                onDismissScriptSettings()
            },
            onApply = { updatedValues -> onApplyScriptSettings(targetScript.id, updatedValues) },
            onDismiss = onDismissScriptSettings
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ChartScriptSettingsModalSheet(
    script: ChartScriptAttachment,
    onToggleVisible: () -> Unit,
    onToggleStats: () -> Unit,
    onRemove: () -> Unit,
    onApply: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    val parsedInputs = remember(script.pineCode) {
        if (script.pineCode.isNotBlank()) PineInputParser.parsePineInputs(script.pineCode) else emptyList()
    }
    val nativeFiveEma = remember(script.pineCode) {
        com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(script.pineCode)
    }
    var editedValues by remember(script.id, script.pineCode) {
        mutableStateOf(parsedInputs.associate { it.variable to it.value })
    }
    var nativeValues by remember(script.id, script.pineCode) {
        mutableStateOf(nativeFiveEma?.second?.let { fiveEmaChartValues(it) }.orEmpty())
    }
    var showSource by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(script.name, style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text(script.subtitle, style = MaterialTheme.typography.labelSmall, color = lab.accentCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRemove,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = lab.bearish, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Remove", fontSize = 11.sp, color = lab.bearish)
                }
            }

            HorizontalDivider(color = lab.subtleBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Show Drawings on Chart", style = MaterialTheme.typography.bodyMedium, color = lab.textPrimary)
                Switch(checked = script.visible, onCheckedChange = { onToggleVisible() })
            }

            if (script.kind == "strategy") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show Inline Stats on Chart", style = MaterialTheme.typography.bodyMedium, color = lab.textPrimary)
                    Switch(checked = script.showStats, onCheckedChange = { onToggleStats() })
                }
            }

            if (parsedInputs.isNotEmpty()) {
                HorizontalDivider(color = lab.subtleBorder)
                Text("Pine Script Inputs (${parsedInputs.size})", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                parsedInputs.forEach { inp ->
                    val curVal = editedValues[inp.variable] ?: inp.value
                    when {
                        inp.type == "bool" -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(inp.title, style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = curVal.equals("true", ignoreCase = true),
                                    onCheckedChange = { c -> editedValues = editedValues + (inp.variable to c.toString()) }
                                )
                            }
                        }
                        !inp.options.isNullOrEmpty() -> {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(inp.title, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    inp.options.forEach { opt ->
                                        SelectablePill(
                                            label = opt,
                                            selected = curVal == opt,
                                            onClick = { editedValues = editedValues + (inp.variable to opt) }
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            OutlinedTextField(
                                value = curVal,
                                onValueChange = { next -> editedValues = editedValues + (inp.variable to next) },
                                label = { Text(inp.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (nativeFiveEma != null) {
                HorizontalDivider(color = lab.subtleBorder)
                Text("Native 5 EMA Inputs", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                Text("These values are simulated by the native 1-minute engine, then reflected in Strategy Tester.", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                val numericFields = listOf(
                    "emaLength" to "EMA length", "shortTimeframeMinutes" to "Short timeframe (minutes)",
                    "buyTimeframeMinutes" to "Buy timeframe (minutes)", "rewardRisk" to "Target R", "pendingExpiry" to "Pending expiry (bars)",
                    "breakEvenTriggerR" to "Break-even trigger R",
                    "dailyMaxEntries" to "Daily max entries", "spreadPoints" to "Spread (points)", "sessionFilter" to "Session filter",
                    "maxSpreadPctOfRisk" to "Max spread / risk", "minAtrMult" to "Min ATR multiplier", "maxAtrMult" to "Max ATR multiplier",
                    "htfTimeframeMinutes" to "HTF timeframe (minutes)", "htfEmaLength" to "HTF EMA length", "minEmaGapAtr" to "Min EMA gap ATR",
                    "minBodyPct" to "Min body %", "dailyMaxLosses" to "Daily max losses", "minVolMult" to "Min volume multiplier",
                    "slReentryCandles" to "SL re-entry candles"
                )
                numericFields.forEach { (key, label) ->
                    OutlinedTextField(
                        value = nativeValues[key].orEmpty(),
                        onValueChange = { nativeValues = nativeValues + (key to it) },
                        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                listOf(
                    "longsEnabled" to "Longs enabled", "shortsEnabled" to "Shorts enabled",
                    "moveStopToBreakEven" to "Move stop to break-even", "enableTrailingStop" to "Trailing stop",
                    "useHtfTrend" to "Use HTF trend"
                ).forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = lab.textPrimary)
                        Switch(
                            checked = nativeValues[key].equals("true", ignoreCase = true),
                            onCheckedChange = { nativeValues = nativeValues + (key to it.toString()) }
                        )
                    }
                }
            }

            if (script.pineCode.isNotBlank()) {
                OutlinedButton(
                    onClick = { showSource = !showSource },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showSource) "Hide Pine Source" else "View Pine Source", fontSize = 12.sp)
                }
                if (showSource) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.chartBg,
                        border = BorderStroke(1.dp, lab.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            script.pineCode,
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = lab.textSecondary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Close")
                }
                if (parsedInputs.isNotEmpty() || nativeFiveEma != null) {
                    Button(
                        onClick = { onApply(if (nativeFiveEma != null) nativeValues else editedValues) },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("Apply & Re-run", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun fiveEmaChartValues(cfg: com.btcusdt.lab.model.FiveEmaConfig): Map<String, String> = mapOf(
    "emaLength" to cfg.emaLength.toString(), "shortTimeframeMinutes" to cfg.shortTimeframeMinutes.toString(),
    "buyTimeframeMinutes" to cfg.buyTimeframeMinutes.toString(), "longsEnabled" to cfg.longsEnabled.toString(),
    "shortsEnabled" to cfg.shortsEnabled.toString(), "rewardRisk" to cfg.rewardRisk.toString(),
    "pendingExpiry" to cfg.pendingExpiry.toString(), "dailyMaxEntries" to cfg.dailyMaxEntries.toString(),
    "moveStopToBreakEven" to cfg.moveStopToBreakEven.toString(), "breakEvenTriggerR" to cfg.breakEvenTriggerR.toString(),
    "enableTrailingStop" to cfg.enableTrailingStop.toString(), "trailStartR" to cfg.trailStartR.toString(),
    "trailingDistance" to cfg.trailingDistance.toString(), "spreadPoints" to cfg.spreadPoints.toString(),
    "sessionFilter" to cfg.sessionFilter, "maxSpreadPctOfRisk" to cfg.maxSpreadPctOfRisk.toString(),
    "minAtrMult" to cfg.minAtrMult.toString(), "maxAtrMult" to cfg.maxAtrMult.toString(),
    "useHtfTrend" to cfg.useHtfTrend.toString(), "htfTimeframeMinutes" to cfg.htfTimeframeMinutes.toString(),
    "htfEmaLength" to cfg.htfEmaLength.toString(), "minEmaGapAtr" to cfg.minEmaGapAtr.toString(),
    "minBodyPct" to cfg.minBodyPct.toString(), "dailyMaxLosses" to cfg.dailyMaxLosses.toString(),
    "minVolMult" to cfg.minVolMult.toString(), "slReentryCandles" to cfg.slReentryCandles.toString(),
    "startDate" to cfg.startDate, "endDate" to cfg.endDate
)

@Composable
private fun LayerToggleRow(
    label: String,
    dotColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = lab.textPrimary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun findNearestCandleIndex(candles: List<Candle>, targetMs: Long): Int {
    if (candles.isEmpty()) return 0
    var lo = 0
    var hi = candles.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (candles[mid].openTimeMs < targetMs) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun findInterpolatedIndex(candles: List<Candle>, timeMs: Long, barStepMs: Long): Float {
    if (candles.isEmpty()) return 0f
    val first = candles.first().openTimeMs
    val last = candles.last().openTimeMs
    if (timeMs <= first) return ((timeMs - first).toDouble() / barStepMs).toFloat()
    if (timeMs >= last) return candles.lastIndex + ((timeMs - last).toDouble() / barStepMs).toFloat()
    val idx = findNearestCandleIndex(candles, timeMs)
    if (idx <= 0) return 0f
    val tPrev = candles[idx - 1].openTimeMs
    val tCur = candles[idx].openTimeMs
    val span = (tCur - tPrev).coerceAtLeast(1L)
    val frac = ((timeMs - tPrev).toDouble() / span).coerceIn(0.0, 1.0)
    return (idx - 1) + frac.toFloat()
}

private fun timeForInterpolatedIndex(candles: List<Candle>, barFloat: Float, barStepMs: Long): Long {
    if (candles.isEmpty()) return System.currentTimeMillis()
    val idx = barFloat.toInt()
    if (idx < 0) return candles.first().openTimeMs + (barFloat * barStepMs).toLong()
    if (idx >= candles.lastIndex) return candles.last().openTimeMs + ((barFloat - candles.lastIndex) * barStepMs).toLong()
    val frac = (barFloat - idx).coerceIn(0f, 1f)
    val t0 = candles[idx].openTimeMs
    val t1 = candles[idx + 1].openTimeMs
    return t0 + ((t1 - t0) * frac).toLong()
}

private fun lowerBoundBoxes(boxes: List<SessionBox>, targetMs: Long): Int {
    var lo = 0
    var hi = boxes.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (boxes[mid].leftMs < targetMs) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun lowerBoundPlans(plans: List<ZonePlan>, targetMs: Long): Int {
    var lo = 0
    var hi = plans.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (plans[mid].startMs < targetMs) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun lowerBoundPositions(positions: List<AccountedPosition>, targetMs: Long): Int {
    var lo = 0
    var hi = positions.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (positions[mid].entryMs < targetMs) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun computeAutoPriceRange(
    candles: List<Candle>,
    rightBarFloat: Float,
    visibleBars: Float
): Pair<Double, Double> {
    if (candles.isEmpty()) return 60_000.0 to 65_000.0
    val rightIdxF = rightBarFloat.coerceIn(1f, (candles.size + 100).toFloat())
    val leftIdxF = rightIdxF - visibleBars
    val innerFirst = ceil(leftIdxF.toDouble()).toInt().coerceAtLeast(0)
    val innerLast = floor(rightIdxF.toDouble()).toInt().coerceAtMost(candles.lastIndex)

    var minP = Double.POSITIVE_INFINITY
    var maxP = Double.NEGATIVE_INFINITY
    if (innerFirst <= innerLast) {
        for (i in innerFirst..innerLast) {
            val c = candles[i]
            if (c.low < minP) minP = c.low
            if (c.high > maxP) maxP = c.high
        }
    }

    // Smooth fractional edge-bar interpolation so zooming/panning across bar boundaries never steps
    val leftIdx = floor(leftIdxF.toDouble()).toInt()
    if (leftIdx in candles.indices && leftIdx < innerFirst) {
        val wL = (1f - (leftIdxF - leftIdx)).coerceIn(0f, 1f).toDouble()
        val lc = candles[leftIdx]
        if (!minP.isFinite()) {
            minP = lc.low
            maxP = lc.high
        } else {
            if (lc.low < minP) minP -= (minP - lc.low) * wL
            if (lc.high > maxP) maxP += (lc.high - maxP) * wL
        }
    }

    val rightIdx = floor(rightIdxF.toDouble()).toInt()
    if (rightIdx in candles.indices && rightIdx > innerLast) {
        val wR = (rightIdxF - rightIdx).coerceIn(0f, 1f).toDouble()
        val rc = candles[rightIdx]
        if (!minP.isFinite()) {
            minP = rc.low
            maxP = rc.high
        } else {
            if (rc.low < minP) minP -= (minP - rc.low) * wR
            if (rc.high > maxP) maxP += (rc.high - maxP) * wR
        }
    }

    if (!minP.isFinite() || !maxP.isFinite()) {
        val fallback = candles[rightBarFloat.roundToInt().coerceIn(0, candles.lastIndex)]
        minP = fallback.low
        maxP = fallback.high
    }

    val rawSpan = (maxP - minP).coerceAtLeast(minP * 0.002 + 1.0)
    val pad = rawSpan * 0.14
    return (minP - pad) to (maxP + pad)
}

private fun computeNicePriceStep(span: Double, targetLines: Int = 6): Double {
    if (!span.isFinite() || span <= 0.0) return 100.0
    val rawStep = span / targetLines.coerceAtLeast(2)
    val mag = 10.0.pow(floor(log10(rawStep)))
    val norm = rawStep / mag
    val niceNorm = when {
        norm < 1.5 -> 1.0
        norm < 2.25 -> 2.0
        norm < 3.5 -> 2.5
        norm < 7.5 -> 5.0
        else -> 10.0
    }
    return niceNorm * mag
}

private fun formatCandleCountdown(tf: Timeframe, nowMs: Long): String {
    val barMs = tf.durationMs.coerceAtLeast(60_000L)
    val remSecTotal = ((barMs - 1L - (nowMs % barMs)) / 1000L).coerceAtLeast(0L)
    if (tf == Timeframe.M1) {
        return "%02ds".format(remSecTotal.coerceIn(0L, 59L))
    }
    val hours = remSecTotal / 3600L
    val mins = (remSecTotal % 3600L) / 60L
    val secs = remSecTotal % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}

private fun computeWilderAtrSeries(candles: List<Candle>, len: Int): DoubleArray {
    val out = DoubleArray(candles.size)
    if (candles.isEmpty()) return out
    val safeLen = len.coerceIn(1, 200)
    var prevAtr = candles[0].high - candles[0].low
    out[0] = prevAtr
    for (i in 1 until candles.size) {
        val c = candles[i]
        val prevClose = candles[i - 1].close
        val tr = maxOf(
            c.high - c.low,
            abs(c.high - prevClose),
            abs(c.low - prevClose)
        )
        prevAtr = (prevAtr * (safeLen - 1) + tr) / safeLen
        out[i] = prevAtr
    }
    return out
}

@Composable
private fun ThreeStratLiveTableOverlay(
    hud: com.btcusdt.lab.model.Mt5EaHudTelemetry,
    autoStatus: com.btcusdt.lab.model.Mt5AutoStatus?,
    symbolLabel: String,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    var expanded by remember { mutableStateOf(true) }

    // Parse "ACTIVE | 0/2 W0 | R$8 | UP" style strings emitted by MT5 EA
    fun parseRunner(raw: String, fallbackState: String, fallbackMax: Int, fallbackWait: String): Array<String> {
        val parts = raw.split("|").map { it.trim() }
        if (parts.size < 4) return arrayOf(fallbackState, "0/$fallbackMax", "W0", "\$7.5", fallbackWait)
        val st = parts[0].ifBlank { fallbackState }
        val trd = parts[1].substringBefore(" ").ifBlank { "0/$fallbackMax" }
        val wins = parts[1].substringAfter(" ", "W0").ifBlank { "W0" }
        val risk = parts[2].removePrefix("R").ifBlank { "\$7.5" }
        val tail = parts[3].ifBlank { fallbackWait }
        return arrayOf(st, trd, wins, risk, tail)
    }

    val runners = autoStatus?.runners.orEmpty()
    val ema5R = runners.firstOrNull { it.strategyType == "FIVE_EMA" || it.id == "master_nas_15_60_4r_lock15" }
    val liqR = runners.firstOrNull { it.strategyType == "LIQ_SWEEP" || it.id == "master_nas_60m_liq_sweep" }
    val orbR = runners.firstOrNull { it.strategyType == "NY_ORB" || it.id == "master_nas_ny_orb15" }

    val ema5RiskVal = ema5R?.riskUsd ?: 7.5
    val liqRiskVal = liqR?.riskUsd ?: 7.5
    val orbRiskVal = orbR?.riskUsd ?: 7.5

    val ema5State = when {
        hud.eaStoppedToday -> "STOP"
        hud.eaPaused -> "PAUSED"
        ema5R?.enabled == false -> "OFF"
        hud.windowState == "OUT_SESSION" -> "OUT_WIN"
        else -> hud.windowState.take(7)
    }
    val sTimer = "%02d:%02d".format((hud.sSecsLeft / 60).coerceAtLeast(0), (hud.sSecsLeft % 60).coerceAtLeast(0))
    val bTimer = "%02d:%02d".format((hud.bSecsLeft / 60).coerceAtLeast(0), (hud.bSecsLeft % 60).coerceAtLeast(0))
    val ema5Wait = when {
        hud.posSummary != "NONE" -> "OPEN ${"%+.2fR".format(hud.posFloatR)}"
        hud.orderSummary != "NONE" -> hud.orderSummary.take(18)
        ema5State == "PAUSED" -> "Paused"
        ema5State == "STOP" -> "Stopped Today"
        ema5State == "OFF" -> "Disabled"
        ema5State == "OUT_WIN" -> "Wed-Fri 14:00 IST"
        else -> "15m:$sTimer 60m:$bTimer"
    }

    val liqParsed = parseRunner(hud.liqStatus, if (liqR?.enabled == false) "OFF" else "WAIT", 2, "H1 Sweep+EMA50")
    val liqState = liqParsed[0]
    val liqTrd = liqParsed[1]
    val liqCount = liqTrd.substringBefore("/").toIntOrNull() ?: 0
    val liqWins = liqParsed[2].removePrefix("W").toIntOrNull() ?: 0
    val liqTail = liqParsed[4]
    val liqWait = when {
        liqTail.startsWith("OPEN") || liqTail.startsWith("ARMED") -> liqTail
        liqState == "OFF" -> "Disabled"
        liqState == "PAUSED" -> "Paused"
        liqState == "WKND" -> "Monday Open"
        liqState == "CAP" -> if (liqWins > 0) "1W Cap Done" else "Daily Cap Done"
        else -> "Sweep+EMA50 $liqTail"
    }

    val orbParsed = parseRunner(hud.orbStatus, if (orbR?.enabled == false) "OFF" else "WAIT_NY", 2, "NY 09:30 Open")
    val orbState = orbParsed[0]
    val orbTrd = orbParsed[1]
    val orbCount = orbTrd.substringBefore("/").toIntOrNull() ?: 0
    val orbWins = orbParsed[2].removePrefix("W").toIntOrNull() ?: 0
    val orbTail = orbParsed[4]
    val orbWait = when {
        orbTail.startsWith("OPEN") || orbTail.startsWith("ARMED") -> orbTail
        orbState == "OFF" -> "Disabled"
        orbState == "PAUSED" -> "Paused"
        orbState == "WKND" -> "Mon NY Open"
        orbState == "WAIT_NY" -> "NY 09:30 Open"
        orbState == "CAP" -> if (orbWins > 0) "1W Cap Done" else "Daily Cap Done"
        else -> "15m Brk+EMA20"
    }

    val totalTrd = hud.entriesToday + liqCount + orbCount
    val totalWins = hud.winsToday + liqWins + orbWins
    val totalLosses = hud.lossesToday
    val totalNet = hud.realizedNetToday + hud.floatPnlToday
    val netColor = when {
        totalNet > 0.01 -> lab.bullish
        totalNet < -0.01 -> lab.bearish
        else -> lab.textPrimary
    }
    val activeCount = listOf(ema5State, liqState, orbState).count { it != "OFF" && it != "PAUSED" && it != "STOP" }
    fun stateColor(st: String): Color = when (st) {
        "ACTIVE" -> lab.bullish
        "OUT_WIN", "WAIT_NY", "WKND", "CAP", "WAIT" -> lab.warningAmber
        else -> lab.bearish
    }
    fun fmtUsd(v: Double): String = "${if (v >= 0) "+" else "-"}\$${"%.2f".format(kotlin.math.abs(v))}"

    val mono = androidx.compose.ui.text.TextStyle(
        fontFamily = MonoFont,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
    )

    @Composable
    fun PresetRow(name: String, st: String, trd: String, risk: Double, wait: String) {
        val sc = stateColor(st)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(name, style = mono.copy(fontWeight = FontWeight.Bold), color = lab.textPrimary, modifier = Modifier.width(34.dp), maxLines = 1)
            Text(st, style = mono.copy(fontWeight = FontWeight.SemiBold), color = sc, modifier = Modifier.width(42.dp), maxLines = 1)
            Text(trd, style = mono, color = lab.textPrimary, modifier = Modifier.width(20.dp), maxLines = 1)
            Text("\$${"%.1f".format(risk)}", style = mono, color = lab.textSecondary, modifier = Modifier.width(26.dp), maxLines = 1)
            Text(wait, style = mono, color = if (wait.startsWith("OPEN") || wait.startsWith("ARMED")) lab.warningAmber else lab.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = lab.panelBg.copy(alpha = 0.93f),
        border = BorderStroke(1.dp, lab.cardBorderSubtle),
        modifier = modifier
            .widthIn(min = 112.dp, max = 256.dp)
            .clickable { expanded = !expanded }
            .testTag("chart_three_strat_table")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (activeCount == 3 && !hud.eaPaused) lab.bullish else lab.warningAmber)
                )
                Text(
                    text = if (expanded) "$symbolLabel · 3-STRAT ($activeCount/3 ON)"
                    else "$activeCount/3 · ${totalTrd}T · ${fmtUsd(totalNet)}",
                    style = mono.copy(fontSize = 8.4.sp, fontWeight = FontWeight.Bold),
                    color = if (expanded) lab.textPrimary else netColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (expanded) {
                    Text(
                        text = "Sprd ${"%.1f".format(hud.liveSpreadPts)}",
                        style = mono.copy(fontSize = 7.5.sp),
                        color = lab.textSecondary,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle 3-Strategy Table",
                    tint = lab.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
            }

            if (expanded) {
                // Combined Today Summary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(lab.panelElevated.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TODAY: ${totalTrd}T (${totalWins}W/${totalLosses}L/${hud.beToday}B)",
                        style = mono.copy(fontWeight = FontWeight.SemiBold),
                        color = lab.textPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = fmtUsd(totalNet),
                        style = mono.copy(fontWeight = FontWeight.Bold),
                        color = netColor,
                        maxLines = 1
                    )
                }

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("PLAN", style = mono.copy(fontSize = 7.sp), color = lab.textSecondary, modifier = Modifier.width(34.dp))
                    Text("STATE", style = mono.copy(fontSize = 7.sp), color = lab.textSecondary, modifier = Modifier.width(42.dp))
                    Text("TRD", style = mono.copy(fontSize = 7.sp), color = lab.textSecondary, modifier = Modifier.width(20.dp))
                    Text("RISK", style = mono.copy(fontSize = 7.sp), color = lab.textSecondary, modifier = Modifier.width(26.dp))
                    Text("WAITING FOR", style = mono.copy(fontSize = 7.sp), color = lab.textSecondary, modifier = Modifier.weight(1f))
                }

                HorizontalDivider(color = lab.cardBorderSubtle, thickness = 0.5.dp)
                PresetRow("EMA5", ema5State, "${hud.entriesToday}/${hud.maxEntries}", ema5RiskVal, ema5Wait)
                PresetRow("LIQ60", liqState, liqTrd, liqRiskVal, liqWait)
                PresetRow("ORB15", orbState, orbTrd, orbRiskVal, orbWait)
                HorizontalDivider(color = lab.cardBorderSubtle, thickness = 0.5.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "EMA ${"%.0f".format(hud.sEmaVal)}/${"%.0f".format(hud.bEmaVal)} · Gap ${"%+.0f".format(hud.sGapPts)}/${"%+.0f".format(hud.bGapPts)}",
                        style = mono.copy(fontSize = 7.2.sp),
                        color = lab.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = "Max \$${"%.1f".format(ema5RiskVal + liqRiskVal + orbRiskVal)}",
                        style = mono.copy(fontSize = 7.2.sp),
                        color = lab.textPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveRulesHudOverlay(
    state: LabUiState,
    candles: List<Candle>,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    var hudExpanded by rememberSaveable { mutableStateOf(true) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val activeFiveEmaCfg = remember(state.chartScripts, state.fiveEmaConfig) {
        state.chartScripts.firstOrNull { it.kind == "strategy" && it.visible }?.let {
            com.btcusdt.lab.engine.FiveEmaEngine.decodeConfigComment(it.pineCode)?.second
        } ?: state.fiveEmaConfig
    }
    val hud = remember(
        candles.size,
        candles.lastOrNull()?.close,
        candles.lastOrNull()?.openTimeMs,
        state.live5mCandles.lastOrNull()?.close,
        state.live30mCandles.lastOrNull()?.close,
        state.activeTimeframe,
        activeFiveEmaCfg,
        state.mt5Snapshot,
        state.perfSlCushionR,
        state.beLockTriggerR,
        state.beLockProfitR,
        nowMs
    ) {
        com.btcusdt.lab.engine.FiveEmaEngine.evaluateLiveRuleHud(
            displayCandles = candles,
            chartTfMinutes = state.activeTimeframe.minutes,
            cfg = activeFiveEmaCfg,
            snapshot = state.mt5Snapshot,
            slCushionR = state.perfSlCushionR.takeIf { it > 0.0 } ?: 0.05,
            beLockTrigR = state.beLockTriggerR.takeIf { it > 0.0 } ?: 2.0,
            beLockProfitR = state.beLockProfitR.takeIf { it > 0.0 } ?: 1.50,
            nowMs = nowMs,
            candles5m = state.live5mCandles,
            candles30m = state.live30mCandles
        )
    }

    val totalDayNet = hud.realizedNetToday + hud.floatPnlToday
    val netCol = if (totalDayNet >= 0.0) lab.bullish else lab.bearish
    val winCol = when (hud.windowState) {
        "ACTIVE" -> lab.bullish
        "DAILY_CAP", "WEEKEND_SKIP" -> lab.bearish
        else -> lab.warningAmber
    }
    val decided = hud.winsToday + hud.lossesToday
    val wrPct = if (decided > 0) (hud.winsToday * 100.0) / decided else 0.0
    val shortTimer = "%02d:%02d".format(hud.sSecsLeft / 60, hud.sSecsLeft % 60)
    val buyTimer = "%02d:%02d".format(hud.bSecsLeft / 60, hud.bSecsLeft % 60)
    val balStr = state.mt5Snapshot.account?.let { "\$${it.balance.toInt()}" } ?: "—"
    val eqStr = state.mt5Snapshot.account?.let { "\$${it.equity.toInt()}" } ?: "—"
    val liveRiskUsd = state.mt5AutoStatus?.runners?.firstOrNull { it.enabled }?.riskUsd
        ?: state.mt5AutoStatus?.riskUsd
        ?: activeFiveEmaCfg.riskPerTrade

    fun badgeColor(ok: Boolean, waitFallback: Boolean = false) = when {
        ok -> lab.bullish
        waitFallback -> lab.warningAmber
        else -> lab.bearish
    }

    val tightStyle = androidx.compose.ui.text.TextStyle(
        fontFamily = MonoFont,
        fontSize = 7.6.sp,
        lineHeight = 9.sp,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
    )

    @Composable
    fun HudRow2(col1: String, col1Col: Color, col2: String, col2Col: Color) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(col1, style = tightStyle, color = col1Col, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            Text(col2, style = tightStyle.copy(fontWeight = FontWeight.SemiBold), color = col2Col, maxLines = 1)
        }
    }

    val waitSummary = when {
        hud.windowState == "PAUSED" || hud.eaPaused -> "PAUSED: EA + Mac Halted" to lab.warningAmber
        hud.windowState == "STOPPED_TODAY" || hud.eaStoppedToday -> "STOPPED TODAY (00:00 IST)" to lab.warningAmber
        hud.windowState == "WEEKEND_SKIP" -> "WAIT: Mon IST (Wknd)" to lab.bearish
        hud.windowState == "DAILY_CAP" -> "WAIT: Next Day Cap (${hud.entriesToday}/${hud.maxEntries})" to lab.bearish
        hud.posSummary != "NONE" -> "OPEN: ${"%+.2f".format(hud.posFloatR)}R ${hud.posSummary.take(14)}" to netCol
        hud.orderSummary != "NONE" -> "FILL: ${hud.orderSummary.removePrefix("ARMED ").take(17)}" to lab.warningAmber
        hud.sLiveNoTouch -> "WAIT: 5m S close ($shortTimer)" to lab.warningAmber
        hud.bLiveNoTouch -> "WAIT: 30m B close ($buyTimer)" to lab.warningAmber
        !hud.sNoTouch && !hud.bNoTouch -> "WAIT: 5m>EMA / 30m<EMA ($shortTimer)" to lab.textSecondary
        hud.sNoTouch && (!hud.sAtrOk || !hud.sBodyOk) ->
            "WAIT: 5mS ${if (!hud.sAtrOk) "ATR" else "Body"} ($shortTimer)" to lab.bearish
        hud.bNoTouch && (!hud.bAtrOk || !hud.bBodyOk) ->
            "WAIT: 30mB ${if (!hud.bAtrOk) "ATR" else "Body"} ($buyTimer)" to lab.bearish
        else -> "ARMING: 5m:$shortTimer 30m:$buyTimer" to lab.accentCyan
    }
    val liveEmaRunner = if (hud.fromLiveEa) {
        state.mt5AutoStatus?.runners?.firstOrNull { it.enabled && it.strategyType == "FIVE_EMA" }
    } else null
    val effMinAtr = liveEmaRunner?.minAtrMult ?: activeFiveEmaCfg.minAtrMult
    val effMaxAtr = liveEmaRunner?.maxAtrMult ?: activeFiveEmaCfg.maxAtrMult
    val effMinBody = liveEmaRunner?.minBodyPct ?: activeFiveEmaCfg.minBodyPct
    val effMaxSpread = liveEmaRunner?.spreadPoints?.takeIf { it > 0.0 } ?: activeFiveEmaCfg.spreadPoints
    val minAtrStr = if (effMinAtr > 0.0) "%.1f".format(effMinAtr) else "0"
    val maxAtrStr = if (effMaxAtr > 0.0) "${"%.1f".format(effMaxAtr)}x" else "∞"
    val minBodyInt = (effMinBody * 100.0).toInt()
    val maxSpreadPtsCfg = effMaxSpread.coerceAtLeast(1.0)
    val dayCapOk = hud.entriesToday < hud.maxEntries
    val lossCapOk = hud.lossesToday < hud.maxLosses
    val gapOk = hud.sNoTouch || hud.bNoTouch
    val atrAnyOk = hud.sAtrOk || hud.bAtrOk
    val bodyAnyOk = hud.sBodyOk || hud.bBodyOk
    val liveArmedOk = hud.sLiveNoTouch || hud.bLiveNoTouch
    val spreadOk = hud.liveSpreadPts <= maxSpreadPtsCfg * 1.5

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = lab.panelBg.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, lab.cardBorderSubtle),
        modifier = modifier
            .widthIn(max = 208.dp)
            .clickable { hudExpanded = !hudExpanded }
            .testTag("chart_live_rules_hud")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // 1. Compact Header + Wait Status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(winCol)
                )
                Text(
                    text = if (hudExpanded) "111·${hud.windowState.take(6)} 5m:$shortTimer 30m:$buyTimer"
                    else "${hud.entriesToday}/${hud.maxEntries}T ${hud.winsToday}W/${hud.lossesToday}L ${fmtUsd(totalDayNet)} $shortTimer",
                    style = tightStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.SemiBold),
                    color = if (hudExpanded) lab.accentCyan else netCol,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = if (hudExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle Rules HUD",
                    tint = lab.accentCyan,
                    modifier = Modifier.size(11.dp)
                )
            }

            if (hudExpanded) {
                // Waiting For banner up top
                Text(
                    text = waitSummary.first,
                    style = tightStyle.copy(fontSize = 7.6.sp, fontWeight = FontWeight.SemiBold),
                    color = waitSummary.second,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(waitSummary.second.copy(alpha = 0.12f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.5.dp)
                )

                // SECTION 1: 2-Column Rules Table (Col 1 = Parameter (min-max range), Col 2 = Satisfied/Not)
                HudRow2("PARAMETER (RANGE)", lab.accentCyan, "SATISFIED?", lab.accentCyan)
                HudRow2(
                    "Entries (0–${hud.maxEntries}/d)",
                    lab.textMuted,
                    "${if (dayCapOk) "✓" else "✗"} ${hud.entriesToday}/${hud.maxEntries}",
                    badgeColor(dayCapOk)
                )
                HudRow2(
                    "Losses (0–${hud.maxLosses}/d)",
                    lab.textMuted,
                    "${if (lossCapOk) "✓" else "✗"} ${hud.lossesToday}/${hud.maxLosses}",
                    badgeColor(lossCapOk)
                )
                HudRow2(
                    "EMA Gap (>0S|<0B)",
                    lab.textMuted,
                    "${if (gapOk) "✓" else "⏳"} ${"%+.0f".format(hud.sGapPts)}|${"%+.0f".format(hud.bGapPts)}",
                    badgeColor(gapOk, true)
                )
                HudRow2(
                    "ATR ($minAtrStr–$maxAtrStr)",
                    lab.textMuted,
                    "${if (atrAnyOk) "✓" else "✗"} ${"%.1f".format(hud.sAtrMult)}|${"%.1f".format(hud.bAtrMult)}x",
                    badgeColor(atrAnyOk)
                )
                HudRow2(
                    "Body ($minBodyInt–100%)",
                    lab.textMuted,
                    "${if (bodyAnyOk) "✓" else "✗"} ${"%.0f".format(hud.sBodyPct)}|${"%.0f".format(hud.bBodyPct)}%",
                    badgeColor(bodyAnyOk)
                )
                HudRow2(
                    "Live Bar (NoTouch)",
                    lab.textMuted,
                    "${if (liveArmedOk) "⏳" else "·"} ${if (hud.sLiveNoTouch) "5S" else if (hud.bLiveNoTouch) "30B" else "NONE"}",
                    if (liveArmedOk) lab.warningAmber else lab.textMuted
                )
                HudRow2(
                    "Spread (0–${maxSpreadPtsCfg.toInt()}pt)",
                    lab.textMuted,
                    "${if (spreadOk) "✓" else "✗"} ${"%.0f".format(hud.liveSpreadPts)}pt",
                    badgeColor(spreadOk)
                )

                HorizontalDivider(color = lab.cardBorderSubtle)

                // SECTION 2 (Below Section 1): Today IST Stats & Live Execution
                HudRow2(
                    "TODAY IST (W/L/B)",
                    lab.accentCyan,
                    "${hud.winsToday}/${hud.lossesToday}/${hud.beToday} (${if (decided > 0) "${"%.0f".format(wrPct)}%" else "—"})",
                    if (wrPct >= 40) lab.bullish else lab.textPrimary
                )
                HudRow2(
                    "Net P&L (Open)",
                    lab.textMuted,
                    "${fmtUsd(totalDayNet)} (Op ${hud.openToday})",
                    netCol
                )
                HudRow2(
                    "PF / Avg Trade",
                    lab.textMuted,
                    "${if (decided > 0) "%.1f".format(hud.dayPf) else "—"} / ${if (decided > 0) "${if (hud.dayAvgPnl >= 0) "+" else "-"}\$${kotlin.math.abs(hud.dayAvgPnl).toInt()}" else "—"}",
                    if (hud.dayPf >= 1.0) lab.bullish else lab.textSecondary
                )
                HudRow2(
                    "Bal / Eq (Strk)",
                    lab.textMuted,
                    "$balStr/$eqStr (S${if (hud.dayStreak > 0) "+${hud.dayStreak}" else hud.dayStreak})",
                    if ((state.mt5Snapshot.account?.equity ?: 0.0) >= (state.mt5Snapshot.account?.balance ?: 0.0)) lab.bullish else lab.bearish
                )
                val bePolicyTag = when (state.beOverrideMode) {
                    "PROFIT_LOCK" -> "Lk+${"%.1f".format(hud.lockProfitR)}@${"%.1f".format(hud.lockTrigR)}"
                    "NO_BE" -> "NoBE"
                    else -> "BE${activeFiveEmaCfg.breakEvenTriggerR}R"
                }
                HudRow2(
                    "Exec / Policy",
                    lab.textMuted,
                    "R\$${liveRiskUsd.toInt()}·$bePolicyTag",
                    lab.accentCyan
                )
            }
        }
    }
}
