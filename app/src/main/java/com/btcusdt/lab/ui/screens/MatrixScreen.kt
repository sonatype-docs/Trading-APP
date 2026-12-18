package com.btcusdt.lab.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.engine.NoWickMatrixEngine
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.ForwardCalendarMonth
import com.btcusdt.lab.model.ForwardTestResult
import com.btcusdt.lab.model.JournalEdgeScore
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.MatrixPeriodFilter
import com.btcusdt.lab.model.MatrixStatusFilter
import com.btcusdt.lab.model.NoWickCandidateResult
import com.btcusdt.lab.model.NoWickPeriodMetrics
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.KpiCard
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtRatio
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MatrixScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onUpdateConfig: ((NoWickSearchConfig) -> NoWickSearchConfig) -> Unit,
    onRunSweep: () -> Unit,
    onCancelSweep: () -> Unit = {},
    onResetConfig: () -> Unit = {},
    onApplyNormalPreset: (NoWickCandidateResult) -> Unit = {},
    onApplyCombinedPreset: (CombinedPresetResult) -> Unit = {},
    onConfirmApplyPreset: (Boolean) -> Unit = {},
    onDismissApplyPreset: () -> Unit = {},
    onSavePresetToLibrary: (String, String, Boolean, String, String) -> Unit = { _, _, _, _, _ -> },
    onDeleteSavedPreset: (String) -> Unit = {},
    onExportCandidatePine: (NoWickCandidateResult) -> Unit,
    onExportCsv: () -> Unit,
    onSyncMinuteArchive: () -> Unit = {},
    onToggleForwardPreset: (NoWickPresetParams) -> Unit = {},
    onAddForwardPresets: (List<NoWickPresetParams>) -> Unit = {},
    onSetForwardStartDate: (String) -> Unit = {},
    onSetForwardSingleMode: (Boolean) -> Unit = {},
    onRunForwardTest: () -> Unit = {},
    onSelectSymbol: (MarketSymbol) -> Unit = {},
    onUpdateSweepConfig: ((com.btcusdt.lab.model.SweepMatrixConfig) -> com.btcusdt.lab.model.SweepMatrixConfig) -> Unit = {},
    onResetSweepConfig: () -> Unit = {},
    onRunSweepMatrix: () -> Unit = {},
    onCancelSweepMatrix: () -> Unit = {},
    onApplySweepCandidate: (com.btcusdt.lab.model.SweepCandidateResult, Boolean) -> Unit = { _, _ -> },
    onAuditWithAi: (String, org.json.JSONArray) -> Unit = { _, _ -> },
    onSelectMatrixScript: (com.btcusdt.lab.model.MatrixScriptOption) -> Unit = {},
    onRunUnifiedMatrix: (Boolean) -> Unit = {},
    onCancelUnifiedMatrix: () -> Unit = {},
    onLoadMatrixLogEntry: (com.btcusdt.lab.model.MatrixRunLogEntry) -> Unit = {},
    onDeleteMatrixLogEntry: (String) -> Unit = {},
    onSelectOptimizerCandidate: (Int) -> Unit = {},
    onOpenCandidateInPineEditor: (com.btcusdt.lab.model.OptimizerCandidate) -> Unit = {},
    onExportOptimizerCsv: () -> Unit = {},
    onUpdateFourZoneConfig: ((com.btcusdt.lab.model.FourZoneMatrixConfig) -> com.btcusdt.lab.model.FourZoneMatrixConfig) -> Unit = {},
    onResetFourZoneConfig: () -> Unit = {},
    onApplyOptimizerToChart: (com.btcusdt.lab.model.OptimizerCandidate) -> Unit = {},
    onOpenOptimizerStrategyPerf: (com.btcusdt.lab.model.OptimizerCandidate) -> Unit = {},
    onSaveOptimizerPreset: (com.btcusdt.lab.model.OptimizerCandidate) -> Unit = {},
    onLoadSavedOptimizerPreset: (com.btcusdt.lab.model.SavedMatrixPreset) -> Unit = {}
) {
    val lab = LocalLabColors.current
    val cfg = state.noWickSearchConfig
    var noWickSubTab by rememberSaveable { mutableStateOf("PRESETS") } // PRESETS | COMBINED | FORWARD
    var paramsExpanded by rememberSaveable { mutableStateOf(true) }
    var showRunLog by rememberSaveable { mutableStateOf(false) }
    var showScriptMenu by remember { mutableStateOf(false) }

    val activeTab = noWickSubTab

    var inspectingCandidate by remember { mutableStateOf<NoWickCandidateResult?>(null) }
    var inspectingCombined by remember { mutableStateOf<CombinedPresetResult?>(null) }

    var showLimits by rememberSaveable { mutableStateOf(false) }
    var showRanges by rememberSaveable { mutableStateOf(false) }
    var showFineFilters by rememberSaveable { mutableStateOf(false) }
    var showStability by rememberSaveable { mutableStateOf(false) }
    var showSavedLib by rememberSaveable { mutableStateOf(false) }
    var showSymbolMenu by remember { mutableStateOf(false) }

    var periodFilter by remember { mutableStateOf(MatrixPeriodFilter.VALIDATION) }
    var statusFilter by remember { mutableStateOf(MatrixStatusFilter.ALL) }
    var sortKey by remember { mutableStateOf("POS_MO") }

    // 7 Numeric Fine-Tuning Threshold Filters
    var minPosMonths by remember { mutableStateOf("") }
    var minWinRate by remember { mutableStateOf("") }
    var maxLossStreak by remember { mutableStateOf("") }
    var minPf by remember { mutableStateOf("") }
    var maxDd by remember { mutableStateOf("") }
    var minEdge by remember { mutableStateOf("") }
    var maxAvgDay by remember { mutableStateOf("") }

    var selectedPresetId by remember { mutableStateOf<String?>(null) }
    var selectedCombinedId by remember { mutableStateOf<String?>(null) }
    var curveMode by remember { mutableStateOf("pnl") } // pnl | brokerPnl | drawdown

    // Combined Presets Table Sort & Filters
    var comboModeFilter by remember { mutableStateOf("ALL") } // ALL | SINGLE | INDEPENDENT
    var comboSortKey by remember { mutableStateOf("DEFAULT") } // DEFAULT | NET | POS_MO | WR | PF | DD | EDGE | DAY | STREAK
    var showComboFilters by rememberSaveable { mutableStateOf(false) }
    var comboSearch by remember { mutableStateOf("") }
    var comboMinPosMonths by remember { mutableStateOf("") }
    var comboMinWr by remember { mutableStateOf("") }
    var comboMinPf by remember { mutableStateOf("") }
    var comboMaxDd by remember { mutableStateOf("") }
    var comboMaxStreak by remember { mutableStateOf("") }
    var comboMinDay by remember { mutableStateOf("") }

    fun metricFor(c: NoWickCandidateResult): NoWickPeriodMetrics? = when (periodFilter) {
        MatrixPeriodFilter.SCREEN -> c.screen
        MatrixPeriodFilter.TRAIN -> c.train
        MatrixPeriodFilter.VALIDATION -> c.validation
        MatrixPeriodFilter.HOLDOUT -> c.holdout
        MatrixPeriodFilter.FULL -> c.full
    }

    val filteredCombinedPresets = remember(
        state.combinedPresets, comboModeFilter, comboSortKey,
        comboSearch, comboMinPosMonths, comboMinWr, comboMinPf, comboMaxDd, comboMaxStreak, comboMinDay
    ) {
        val q = comboSearch.trim().lowercase()
        val mPos = comboMinPosMonths.toIntOrNull()
        val mWr = comboMinWr.toDoubleOrNull()
        val mPf = comboMinPf.toDoubleOrNull()
        val mDd = comboMaxDd.toDoubleOrNull()
        val mStrk = comboMaxStreak.toIntOrNull()
        val mDay = comboMinDay.toDoubleOrNull()

        val filtered = state.combinedPresets.filter { combo ->
            val m = combo.metrics
            val modeOk = when (comboModeFilter) {
                "SINGLE" -> combo.mode.equals("Single", ignoreCase = true)
                "INDEPENDENT" -> combo.mode.equals("Independent", ignoreCase = true)
                else -> true
            }
            val searchOk = q.isEmpty() ||
                combo.id.lowercase().contains(q) ||
                combo.presets.any { it.lowercase().contains(q) }
            modeOk && searchOk &&
                (mPos == null || m.positiveMonths >= mPos) &&
                (mWr == null || m.winRate >= mWr) &&
                (mPf == null || m.profitFactor >= mPf) &&
                (mDd == null || m.brokerDrawdown <= mDd) &&
                (mStrk == null || m.losingStreak <= mStrk) &&
                (mDay == null || m.averagePerActiveDay >= mDay)
        }
        when (comboSortKey) {
            "NET" -> filtered.sortedByDescending { it.metrics.net }
            "POS_MO" -> filtered.sortedWith(compareByDescending<CombinedPresetResult> { it.metrics.positiveFraction }.thenByDescending { it.metrics.net })
            "WR" -> filtered.sortedByDescending { it.metrics.winRate }
            "PF" -> filtered.sortedByDescending { it.metrics.profitFactor }
            "DD" -> filtered.sortedBy { it.metrics.brokerDrawdown }
            "EDGE" -> filtered.sortedByDescending { it.metrics.edge.score }
            "DAY" -> filtered.sortedByDescending { it.metrics.averagePerActiveDay }
            "STREAK" -> filtered.sortedBy { it.metrics.losingStreak }
            else -> filtered
        }
    }

    val filteredCandidates = remember(
        state.noWickCandidates, periodFilter, statusFilter, sortKey,
        minPosMonths, minWinRate, maxLossStreak, minPf, maxDd, minEdge, maxAvgDay
    ) {
        val mPos = minPosMonths.toIntOrNull()
        val mWr = minWinRate.toDoubleOrNull()
        val mStrk = maxLossStreak.toIntOrNull()
        val mPf = minPf.toDoubleOrNull()
        val mDd = maxDd.toDoubleOrNull()
        val mEdg = minEdge.toDoubleOrNull()
        val mDay = maxAvgDay.toDoubleOrNull()

        state.noWickCandidates.filter { c ->
            val m = metricFor(c)
            val statusOk = when (statusFilter) {
                MatrixStatusFilter.ALL -> true
                MatrixStatusFilter.VALIDATION -> c.validation != null
                MatrixStatusFilter.FROZEN -> c.isFrozen
                MatrixStatusFilter.PASS -> m?.feasible == true
                MatrixStatusFilter.FAIL -> m != null && !m.feasible
            }
            if (!statusOk || m == null) return@filter false
            (mPos == null || m.positiveMonths >= mPos) &&
                (mWr == null || m.winRate >= mWr) &&
                (mStrk == null || m.losingStreak <= mStrk) &&
                (mPf == null || m.profitFactor >= mPf) &&
                (mDd == null || m.brokerDrawdown <= mDd) &&
                (mEdg == null || m.edge.score >= mEdg) &&
                (mDay == null || m.averagePerActiveDay <= mDay)
        }.sortedWith { a, b ->
            val ma = metricFor(a)
            val mb = metricFor(b)
            when (sortKey) {
                "NET" -> (mb?.net ?: 0.0).compareTo(ma?.net ?: 0.0)
                "EDGE" -> (mb?.edge?.score ?: 0.0).compareTo(ma?.edge?.score ?: 0.0)
                "WR" -> (mb?.winRate ?: 0.0).compareTo(ma?.winRate ?: 0.0)
                "PF" -> (mb?.profitFactor ?: 0.0).compareTo(ma?.profitFactor ?: 0.0)
                "DD" -> (ma?.brokerDrawdown ?: 0.0).compareTo(mb?.brokerDrawdown ?: 0.0)
                "DAY" -> (mb?.averagePerActiveDay ?: 0.0).compareTo(ma?.averagePerActiveDay ?: 0.0)
                "STREAK" -> (ma?.losingStreak ?: Int.MAX_VALUE).compareTo(mb?.losingStreak ?: Int.MAX_VALUE)
                else -> {
                    val cmp = (mb?.positiveFraction ?: 0.0).compareTo(ma?.positiveFraction ?: 0.0)
                    if (cmp != 0) cmp else (mb?.net ?: 0.0).compareTo(ma?.net ?: 0.0)
                }
            }
        }
    }

    val selectedCandidate = remember(filteredCandidates, selectedPresetId) {
        filteredCandidates.firstOrNull { (it.preset?.id ?: "R${it.rank}") == selectedPresetId }
    }
    val selectedCombined = remember(state.combinedPresets, selectedCombinedId) {
        state.combinedPresets.firstOrNull { it.id == selectedCombinedId }
    }

    // Confirmation Popup when clicking Apply to Chart on a Normal or Combined Preset
    state.pendingApplyPreset?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissApplyPreset,
            containerColor = lab.panelElevated,
            title = {
                Text("Apply Preset to Chart", color = lab.textPrimary, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Do you also want to save '${pending.name}' under Pine Editor scripts so you can run it anytime and tune its ranked parameters?",
                        color = lab.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        pending.subtitle,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmApplyPreset(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                ) {
                    Text("Save to Scripts & Apply", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismissApplyPreset) {
                        Text("Cancel", color = lab.textSecondary)
                    }
                    TextButton(onClick = { onConfirmApplyPreset(false) }) {
                        Text("Apply Only", color = lab.warningAmber)
                    }
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(if (state.minuteArchiveBarsCount > 0) lab.bullish else lab.warningAmber, CircleShape)
                        )
                        Text("No-Wick Matrix Lab", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    }
                    Text(
                        if (state.minuteArchiveBarsCount > 0) "${state.activeSymbol.symbol} • ${fmtInt(state.minuteArchiveBarsCount)} 1M Bars"
                        else "${state.activeSymbol.symbol} • 5Y 1M Archive",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = lab.accentCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clickable { showSymbolMenu = true }
                            .testTag("matrix_symbol_dropdown")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (state.activeSymbol == MarketSymbol.XAUUSD) "XAU" else "BTC",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.accentCyan
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Switch Matrix symbol",
                                tint = lab.accentCyan,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showSymbolMenu,
                        onDismissRequest = { showSymbolMenu = false },
                        modifier = Modifier.background(lab.panelElevated)
                    ) {
                        listOf(MarketSymbol.BTCUSDT, MarketSymbol.XAUUSD).forEach { sym ->
                            val isSel = state.activeSymbol == sym
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${sym.badgeIcon} ${sym.displayPair} (${sym.sourceLabel})",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSel) lab.accentCyan else lab.textPrimary
                                    )
                                },
                                onClick = {
                                    showSymbolMenu = false
                                    onSelectSymbol(sym)
                                }
                            )
                        }
                    }
                }
                if (state.minuteArchiveBarsCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = lab.panelElevated,
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Text(
                            "${"%.2f".format(state.minuteArchiveBarsCount / 1_000_000.0)}M BARS",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                TextButton(
                    onClick = {
                        val arr = org.json.JSONArray()
                        when (state.selectedMatrixScript) {
                            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> {
                                state.sweepMatrixResults.take(8).forEach { c ->
                                    arr.put(org.json.JSONObject()
                                        .put("name", c.name)
                                        .put("trainPf", c.train.pf)
                                        .put("valPf", c.validation.pf)
                                        .put("holdPf", c.holdout.pf)
                                        .put("allPf", c.all.pf)
                                        .put("allPnl", c.all.pnl)
                                        .put("dd", c.all.dd)
                                        .put("trades", c.all.trades)
                                    )
                                }
                                onAuditWithAi("EMA Sweep Matrix", arr)
                            }
                            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> {
                                state.liquiditySweepResults.take(8).forEach { c ->
                                    arr.put(org.json.JSONObject()
                                        .put("name", c.name)
                                        .put("trainPf", c.train.pf)
                                        .put("valPf", c.validation.pf)
                                        .put("holdPf", c.holdout.pf)
                                        .put("allPf", c.all.pf)
                                        .put("allPnl", c.all.pnl)
                                        .put("dd", c.all.dd)
                                        .put("trades", c.all.trades)
                                    )
                                }
                                onAuditWithAi("Liquidity Sweep Matrix", arr)
                            }
                            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> {
                                val src = state.fourZoneLiveCandidates.ifEmpty { state.optimizerCandidates }
                                src.take(8).forEach { c ->
                                    arr.put(org.json.JSONObject()
                                        .put("name", c.name)
                                        .put("trainPf", c.train.pf)
                                        .put("valPf", c.validation.pf)
                                        .put("holdPf", c.holdout.pf)
                                        .put("allPf", c.all.pf)
                                        .put("allPnl", c.all.pnl)
                                        .put("dd", c.all.dd)
                                        .put("trades", c.all.trades)
                                    )
                                }
                                onAuditWithAi("Fib ABCD Matrix", arr)
                            }
                            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> {
                                filteredCandidates.take(8).forEach { c ->
                                    val tr = c.train; val va = c.validation; val ho = c.holdout; val al = c.full
                                    val cName = c.preset?.id ?: "#${c.rank} (${c.timeframeMinutes}m)"
                                    arr.put(org.json.JSONObject()
                                        .put("name", cName)
                                        .put("trainPf", tr?.profitFactor ?: 0.0)
                                        .put("valPf", va?.profitFactor ?: 0.0)
                                        .put("holdPf", ho?.profitFactor ?: 0.0)
                                        .put("allPf", al?.profitFactor ?: 0.0)
                                        .put("allPnl", al?.net ?: 0.0)
                                        .put("dd", al?.brokerDrawdown ?: 0.0)
                                        .put("trades", al?.trades ?: 0)
                                    )
                                }
                                onAuditWithAi("No-Wick Matrix", arr)
                            }
                        }
                    }
                ) {
                    Text("AI Audit", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.tokyoPurple)
                }
                IconButton(
                    onClick = {
                        if (state.selectedMatrixScript == com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD) {
                            onExportOptimizerCsv()
                        } else {
                            onExportCsv()
                        }
                    },
                    enabled = if (state.selectedMatrixScript == com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD) {
                        state.fourZoneLiveCandidates.isNotEmpty() || state.optimizerCandidates.isNotEmpty()
                    } else {
                        state.noWickCandidates.isNotEmpty()
                    },
                    modifier = Modifier.size(40.dp).testTag("export_matrix_csv")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export Matrix CSV", tint = lab.accentCyan)
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        // Unified Script Selector + Run Controls + Run Log + Parameters Toggle
        val isAnyRunning = when (state.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> state.isRunningMatrix
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> state.isRunningFourZoneMatrix
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> state.isRunningSweepMatrix
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> state.isRunningLiquiditySweep
        }
        val activeProgress = when (state.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> state.matrixProgress
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> state.fourZoneMatrixProgress
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> state.sweepMatrixProgress
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> state.liquiditySweepProgress
        }
        val activeStatusText = when (state.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> state.matrixStatusMessage.orEmpty()
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> state.fourZoneMatrixStatus
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> state.sweepMatrixStatus
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> state.liquiditySweepStatus
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(lab.panelBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.panelElevated,
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().clickable { showScriptMenu = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SCRIPT", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                Text(
                                    state.selectedMatrixScript.label,
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lab.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Script", tint = lab.accentCyan)
                        }
                    }
                    DropdownMenu(expanded = showScriptMenu, onDismissRequest = { showScriptMenu = false }) {
                        com.btcusdt.lab.model.MatrixScriptOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(opt.label, fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(opt.shortLabel, fontSize = 11.sp, color = lab.textSecondary)
                                    }
                                },
                                onClick = {
                                    showScriptMenu = false
                                    onSelectMatrixScript(opt)
                                    paramsExpanded = true
                                }
                            )
                        }
                    }
                }

                if (isAnyRunning) {
                    Button(
                        onClick = onCancelUnifiedMatrix,
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bearish),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = {
                            paramsExpanded = false
                            showRunLog = false
                            onRunUnifiedMatrix(false)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                    }
                    IconButton(
                        onClick = {
                            paramsExpanded = false
                            showRunLog = false
                            onRunUnifiedMatrix(true)
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Force Rerun", tint = lab.warningAmber)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectablePill(
                    label = if (paramsExpanded) "Params ▲" else "Params ▾",
                    selected = paramsExpanded,
                    onClick = { paramsExpanded = !paramsExpanded },
                    accentColor = lab.warningAmber
                )
                SelectablePill(
                    label = "Run Log (${state.matrixRunLogs.size})",
                    selected = showRunLog,
                    onClick = { showRunLog = !showRunLog },
                    accentColor = lab.tokyoPurple
                )
                if (state.lastMatrixCacheHit) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = lab.bullish.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.55f))
                    ) {
                        Text(
                            "CACHE HIT",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.bullish,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (state.selectedMatrixScript == com.btcusdt.lab.model.MatrixScriptOption.NO_WICK) {
                    SelectablePill(
                        label = "Candidates (${filteredCandidates.size})",
                        selected = !paramsExpanded && activeTab == "PRESETS",
                        onClick = { paramsExpanded = false; noWickSubTab = "PRESETS" }
                    )
                    SelectablePill(
                        label = "Ensembles (${filteredCombinedPresets.size})",
                        selected = !paramsExpanded && activeTab == "COMBINED",
                        onClick = { paramsExpanded = false; noWickSubTab = "COMBINED" },
                        accentColor = lab.bullish
                    )
                    SelectablePill(
                        label = "Forward (${state.forwardSelectedPresets.size})",
                        selected = !paramsExpanded && activeTab == "FORWARD",
                        onClick = { paramsExpanded = false; noWickSubTab = "FORWARD" }
                    )
                }
            }

            if (isAnyRunning) {
                LinearProgressIndicator(progress = { activeProgress }, modifier = Modifier.fillMaxWidth())
            }
            if (activeStatusText.isNotBlank()) {
                Text(
                    activeStatusText,
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = if (isAnyRunning) lab.accentCyan else lab.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AnimatedVisibility(visible = showRunLog) {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "SAVED MATRIX RUN LOG (${state.matrixRunLogs.size})",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.tokyoPurple
                        )
                        if (state.matrixRunLogs.isEmpty()) {
                            Text(
                                "No cached runs yet. Run any script on 5Y data to log and cache results for instant reload.",
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                        } else {
                            state.matrixRunLogs.take(12).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(lab.panelBg, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${entry.scriptKind.shortLabel} • ${entry.symbol}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = lab.textPrimary
                                        )
                                        Text(
                                            "${entry.timestampIst} • ${entry.combosCount} results • ${entry.durationMs}ms • Top PF ${fmtRatio(entry.bestPf)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            showRunLog = false
                                            paramsExpanded = false
                                            onLoadMatrixLogEntry(entry)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Load", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                                    }
                                    IconButton(
                                        onClick = { onDeleteMatrixLogEntry(entry.signature) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Delete log", tint = lab.textMuted, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        when (state.selectedMatrixScript) {
            com.btcusdt.lab.model.MatrixScriptOption.FIB_ABCD -> {
                OptimizerScreen(
                    state = state,
                    onOpenDrawer = onOpenDrawer,
                    onSelectCandidate = onSelectOptimizerCandidate,
                    onOpenInPineEditor = onOpenCandidateInPineEditor,
                    onExportCsv = onExportOptimizerCsv,
                    onUpdateFourZoneConfig = onUpdateFourZoneConfig,
                    onResetFourZoneConfig = onResetFourZoneConfig,
                    onRunFourZoneMatrix = {
                        paramsExpanded = false
                        onRunUnifiedMatrix(false)
                    },
                    onCancelFourZoneMatrix = onCancelUnifiedMatrix,
                    onApplyToChart = onApplyOptimizerToChart,
                    onOpenStrategyPerf = onOpenOptimizerStrategyPerf,
                    onSavePreset = onSaveOptimizerPreset,
                    onLoadSavedPreset = onLoadSavedOptimizerPreset,
                    onDeleteSavedPreset = onDeleteSavedPreset,
                    onAuditWithAi = onAuditWithAi,
                    embedded = true,
                    showConfigOverride = paramsExpanded
                )
            }
            com.btcusdt.lab.model.MatrixScriptOption.EMA_SWEEP -> {
                EmaSweepMatrixTab(
                    state = state,
                    onUpdateConfig = onUpdateSweepConfig,
                    onResetConfig = onResetSweepConfig,
                    onRunSweep = {
                        paramsExpanded = false
                        onRunUnifiedMatrix(false)
                    },
                    onCancelSweep = onCancelUnifiedMatrix,
                    onApplyCandidate = onApplySweepCandidate,
                    showConfigOverride = paramsExpanded
                )
            }
            com.btcusdt.lab.model.MatrixScriptOption.LIQUIDITY_SWEEP -> {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Open Liquidity Sweep from the navigation drawer for BTC / XAU / NAS100 controls, single run, matrix, and live push.",
                        color = lab.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            com.btcusdt.lab.model.MatrixScriptOption.NO_WICK -> {
                if (paramsExpanded) {
                    SweepTabContent(
                        state = state,
                        cfg = cfg,
                        onUpdateConfig = onUpdateConfig,
                        onResetConfig = onResetConfig,
                        onRunSweep = {
                            paramsExpanded = false
                            onRunUnifiedMatrix(false)
                        },
                        onCancelSweep = onCancelUnifiedMatrix,
                        onSyncMinuteArchive = onSyncMinuteArchive,
                        onDeleteSavedPreset = onDeleteSavedPreset
                    )
                } else when (activeTab) {
                    "FORWARD" -> {
                        ForwardTestTabContent(
                            state = state,
                            onTogglePreset = onToggleForwardPreset,
                            onAddPresets = onAddForwardPresets,
                            onSetStartDate = onSetForwardStartDate,
                            onSetSingleMode = onSetForwardSingleMode,
                            onRunForwardTest = onRunForwardTest,
                            onOpenSweep = { paramsExpanded = true }
                        )
                    }
                    "COMBINED" -> {
                        CombinedTabContent(
                            state = state,
                            filteredCombinedPresets = filteredCombinedPresets,
                            comboModeFilter = comboModeFilter,
                            onChangeComboMode = { comboModeFilter = it },
                            comboSortKey = comboSortKey,
                            onChangeComboSort = { comboSortKey = it },
                            comboSearch = comboSearch,
                            onChangeComboSearch = { comboSearch = it },
                            onOpenComboFilters = { showComboFilters = true },
                            onInspectCombined = { inspectingCombined = it },
                            onToggleForwardPresets = onAddForwardPresets,
                            onApplyCombined = onApplyCombinedPreset,
                            onSaveToLibrary = onSavePresetToLibrary
                        )
                    }
                    else -> {
                        PresetsTabContent(
                            state = state,
                            filteredCandidates = filteredCandidates,
                            periodFilter = periodFilter,
                            onChangePeriod = { periodFilter = it },
                            statusFilter = statusFilter,
                            onChangeStatus = { statusFilter = it },
                            sortKey = sortKey,
                            onChangeSort = { sortKey = it },
                            onOpenFilters = { showFineFilters = true },
                            onClearPeriod = { periodFilter = MatrixPeriodFilter.VALIDATION },
                            onClearStatus = { statusFilter = MatrixStatusFilter.ALL },
                            onClearSort = { sortKey = "POS_MO" },
                            minPosMonths = minPosMonths,
                            onClearMinPosMonths = { minPosMonths = "" },
                            minWinRate = minWinRate,
                            onClearMinWinRate = { minWinRate = "" },
                            maxLossStreak = maxLossStreak,
                            onClearMaxStreak = { maxLossStreak = "" },
                            minPf = minPf,
                            onClearMinPf = { minPf = "" },
                            maxDd = maxDd,
                            onClearMaxDd = { maxDd = "" },
                            minEdge = minEdge,
                            onClearMinEdge = { minEdge = "" },
                            maxAvgDay = maxAvgDay,
                            onClearMaxAvgDay = { maxAvgDay = "" },
                            onResetAllFilters = {
                                periodFilter = MatrixPeriodFilter.VALIDATION
                                statusFilter = MatrixStatusFilter.ALL
                                sortKey = "POS_MO"
                                minPosMonths = ""
                                minWinRate = ""
                                maxLossStreak = ""
                                minPf = ""
                                maxDd = ""
                                minEdge = ""
                                maxAvgDay = ""
                            },
                            metricFor = ::metricFor,
                            onInspectCandidate = { inspectingCandidate = it },
                            onApplyCandidate = onApplyNormalPreset,
                            onToggleForwardPreset = onToggleForwardPreset,
                            onGoToSweep = { paramsExpanded = true }
                        )
                    }
                }
            }
        }

        if (showFineFilters) {
            PresetFilterSheet(
                periodFilter = periodFilter,
                onChangePeriod = { periodFilter = it },
                statusFilter = statusFilter,
                onChangeStatus = { statusFilter = it },
                minPosMonths = minPosMonths,
                onChangeMinPosMonths = { minPosMonths = it },
                minWinRate = minWinRate,
                onChangeMinWinRate = { minWinRate = it },
                maxLossStreak = maxLossStreak,
                onChangeMaxStreak = { maxLossStreak = it },
                minPf = minPf,
                onChangeMinPf = { minPf = it },
                maxDd = maxDd,
                onChangeMaxDd = { maxDd = it },
                minEdge = minEdge,
                onChangeMinEdge = { minEdge = it },
                maxAvgDay = maxAvgDay,
                onChangeMaxAvgDay = { maxAvgDay = it },
                onResetAll = {
                    periodFilter = MatrixPeriodFilter.VALIDATION
                    statusFilter = MatrixStatusFilter.ALL
                    minPosMonths = ""
                    minWinRate = ""
                    maxLossStreak = ""
                    minPf = ""
                    maxDd = ""
                    minEdge = ""
                    maxAvgDay = ""
                },
                onDismiss = { showFineFilters = false }
            )
        }

        if (showComboFilters) {
            ComboFilterSheet(
                comboModeFilter = comboModeFilter,
                onChangeComboMode = { comboModeFilter = it },
                comboSearch = comboSearch,
                onChangeComboSearch = { comboSearch = it },
                comboMinPosMonths = comboMinPosMonths,
                onChangeMinPosMonths = { comboMinPosMonths = it },
                comboMinWr = comboMinWr,
                onChangeMinWr = { comboMinWr = it },
                comboMinPf = comboMinPf,
                onChangeMinPf = { comboMinPf = it },
                comboMaxDd = comboMaxDd,
                onChangeMaxDd = { comboMaxDd = it },
                comboMaxStreak = comboMaxStreak,
                onChangeMaxStreak = { comboMaxStreak = it },
                comboMinDay = comboMinDay,
                onChangeMinDay = { comboMinDay = it },
                onResetAll = {
                    comboModeFilter = "ALL"
                    comboSearch = ""
                    comboMinPosMonths = ""
                    comboMinWr = ""
                    comboMinPf = ""
                    comboMaxDd = ""
                    comboMaxStreak = ""
                    comboMinDay = ""
                },
                onDismiss = { showComboFilters = false }
            )
        }

        inspectingCandidate?.let { c ->
            CandidateDetailSheet(
                candidate = c,
                cfg = cfg,
                metricFor = ::metricFor,
                curveMode = curveMode,
                onChangeCurveMode = { curveMode = it },
                onApplyToChart = { onApplyNormalPreset(c) },
                onSaveToLibrary = onSavePresetToLibrary,
                onOpenPine = { onExportCandidatePine(c) },
                onDismiss = { inspectingCandidate = null }
            )
        }

        inspectingCombined?.let { combo ->
            CombinedDetailSheet(
                combo = combo,
                cfg = cfg,
                curveMode = curveMode,
                onChangeCurveMode = { curveMode = it },
                onApplyToChart = { onApplyCombinedPreset(combo) },
                onSaveToLibrary = onSavePresetToLibrary,
                onDismiss = { inspectingCombined = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetsTabContent(
    state: LabUiState,
    filteredCandidates: List<NoWickCandidateResult>,
    periodFilter: MatrixPeriodFilter,
    onChangePeriod: (MatrixPeriodFilter) -> Unit,
    statusFilter: MatrixStatusFilter,
    onChangeStatus: (MatrixStatusFilter) -> Unit,
    sortKey: String,
    onChangeSort: (String) -> Unit,
    onOpenFilters: () -> Unit,
    onClearPeriod: () -> Unit,
    onClearStatus: () -> Unit,
    onClearSort: () -> Unit,
    minPosMonths: String,
    onClearMinPosMonths: () -> Unit,
    minWinRate: String,
    onClearMinWinRate: () -> Unit,
    maxLossStreak: String,
    onClearMaxStreak: () -> Unit,
    minPf: String,
    onClearMinPf: () -> Unit,
    maxDd: String,
    onClearMaxDd: () -> Unit,
    minEdge: String,
    onClearMinEdge: () -> Unit,
    maxAvgDay: String,
    onClearMaxAvgDay: () -> Unit,
    onResetAllFilters: () -> Unit,
    metricFor: (NoWickCandidateResult) -> NoWickPeriodMetrics?,
    onInspectCandidate: (NoWickCandidateResult) -> Unit,
    onApplyCandidate: (NoWickCandidateResult) -> Unit,
    onToggleForwardPreset: (NoWickPresetParams) -> Unit,
    onGoToSweep: () -> Unit
) {
    val lab = LocalLabColors.current
    var periodMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val sortOptions = listOf(
        "POS_MO" to "+Months",
        "NET" to "Net P&L",
        "EDGE" to "Edge Score",
        "WR" to "Win Rate",
        "PF" to "Profit Factor",
        "DD" to "Low Drawdown",
        "DAY" to "Trades/Day",
        "STREAK" to "Low Streak"
    )
    val currentSortLabel = sortOptions.firstOrNull { it.first == sortKey }?.second ?: "Sort"

    val activeFilterCount = (if (statusFilter != MatrixStatusFilter.ALL) 1 else 0) +
        listOf(minPosMonths, minWinRate, maxLossStreak, minPf, maxDd, minEdge, maxAvgDay).count { it.isNotBlank() }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DisclaimerBanner(
                text = "Staged Walk-Forward (Screen 1Y → Train 3Y → Validate 1Y → Holdout 1Y) with FundingPips risk checks, BE = $0, and Journal Edge Score."
            )
        }

        // Compact Controls Bar: Period Selector + Sort Dropdown + Filters Button
        item {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Period Dropdown
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { periodMenuOpen = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        periodFilter.label,
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.accentCyan
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = periodMenuOpen,
                                onDismissRequest = { periodMenuOpen = false }
                            ) {
                                MatrixPeriodFilter.entries.forEach { pf ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                pf.label,
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = if (periodFilter == pf) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (periodFilter == pf) lab.accentCyan else lab.textPrimary
                                            )
                                        },
                                        onClick = {
                                            onChangePeriod(pf)
                                            periodMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        // Sort Dropdown
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { sortMenuOpen = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        "Sort: $currentSortLabel",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.bullish
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = lab.bullish, modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false }
                            ) {
                                sortOptions.forEach { (k, lbl) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                lbl,
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = if (sortKey == k) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (sortKey == k) lab.bullish else lab.textPrimary
                                            )
                                        },
                                        onClick = {
                                            onChangeSort(k)
                                            sortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        // Filters Pill Button
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (activeFilterCount > 0) lab.accentCyan.copy(alpha = 0.16f) else lab.panelBg,
                            border = BorderStroke(1.dp, if (activeFilterCount > 0) lab.accentCyan else lab.subtleBorder),
                            modifier = Modifier.clickable { onOpenFilters() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = "Filters",
                                    tint = if (activeFilterCount > 0) lab.accentCyan else lab.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (activeFilterCount > 0) lab.accentCyan else lab.textSecondary
                                )
                            }
                        }

                        // Candidates Count Badge
                        Text(
                            "${filteredCandidates.size} / ${state.noWickCandidates.size}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    }

                    if (periodFilter != MatrixPeriodFilter.SCREEN && state.noWickCandidates.size > filteredCandidates.size) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Showing ${filteredCandidates.size} finalists (${periodFilter.label}) out of ${state.noWickCandidates.size} swept.",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textMuted,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onChangePeriod(MatrixPeriodFilter.SCREEN) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("View All ${state.noWickCandidates.size}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                        }
                    }

                    // Active Filters Chips Row
                    if (activeFilterCount > 0 || periodFilter != MatrixPeriodFilter.VALIDATION || sortKey != "POS_MO") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (statusFilter != MatrixStatusFilter.ALL) {
                                SelectablePill(
                                    label = "Status: ${statusFilter.label} ✕",
                                    selected = true,
                                    accentColor = lab.tokyoPurple,
                                    onClick = onClearStatus
                                )
                            }
                            if (minPosMonths.isNotBlank()) {
                                SelectablePill(
                                    label = "Min +Mo: $minPosMonths ✕",
                                    selected = true,
                                    accentColor = lab.bullish,
                                    onClick = onClearMinPosMonths
                                )
                            }
                            if (minWinRate.isNotBlank()) {
                                SelectablePill(
                                    label = "Min WR: $minWinRate% ✕",
                                    selected = true,
                                    accentColor = lab.bullish,
                                    onClick = onClearMinWinRate
                                )
                            }
                            if (maxLossStreak.isNotBlank()) {
                                SelectablePill(
                                    label = "Max Streak: $maxLossStreak ✕",
                                    selected = true,
                                    accentColor = lab.warningAmber,
                                    onClick = onClearMaxStreak
                                )
                            }
                            if (minPf.isNotBlank()) {
                                SelectablePill(
                                    label = "Min PF: $minPf ✕",
                                    selected = true,
                                    accentColor = lab.bullish,
                                    onClick = onClearMinPf
                                )
                            }
                            if (maxDd.isNotBlank()) {
                                SelectablePill(
                                    label = "Max DD: $$maxDd ✕",
                                    selected = true,
                                    accentColor = lab.bearish,
                                    onClick = onClearMaxDd
                                )
                            }
                            if (minEdge.isNotBlank()) {
                                SelectablePill(
                                    label = "Min Edge: $minEdge ✕",
                                    selected = true,
                                    accentColor = lab.accentCyan,
                                    onClick = onClearMinEdge
                                )
                            }
                            if (maxAvgDay.isNotBlank()) {
                                SelectablePill(
                                    label = "Max Tr/d: $maxAvgDay ✕",
                                    selected = true,
                                    accentColor = lab.textSecondary,
                                    onClick = onClearMaxAvgDay
                                )
                            }
                            TextButton(
                                onClick = onResetAllFilters,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Reset All", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber)
                            }
                        }
                    }
                }
            }
        }

        // Candidates List or Empty State
        if (state.noWickCandidates.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(36.dp))
                        Text(
                            "No Matrix Candidates Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.textPrimary
                        )
                        Text(
                            "Configure your parameter space and launch the 5Y Walk-Forward matrix sweep to discover top-performing non-wick trading presets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = lab.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onGoToSweep,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Sweep Setup", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else if (filteredCandidates.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "No candidates match current filters (${state.noWickCandidates.size} candidates total).",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                        Button(
                            onClick = onResetAllFilters,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.warningAmber, contentColor = Color.Black)
                        ) {
                            Text("Reset All Filters", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            items(filteredCandidates.take(80), key = { "${it.preset?.id ?: it.rank}_${it.timeframeMinutes}_${it.startHourIst}" }) { c ->
                val m = metricFor(c) ?: return@items
                val p = c.preset
                val id = p?.id ?: "R${c.rank}"
                val isTop = c.rank == 1 || c.isFrozen
                val borderCol = if (isTop) lab.bullish.copy(alpha = 0.65f) else lab.subtleBorder

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(if (isTop) 1.2.dp else 1.dp, borderCol),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInspectCandidate(c) }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Header Row: Rank badge + ID + Timeframe/Session + Feasible Pill + Star
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isTop) lab.bullish else lab.accentCyan,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "#${c.rank}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.Black
                                        )
                                    }
                                }
                                Text(
                                    id,
                                    fontFamily = MonoFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lab.textPrimary
                                )
                                Text(
                                    "${c.timeframeMinutes}m • %02d-%02d IST".format(c.startHourIst, c.endHourIst),
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                            }
                            var showFailTooltip by remember { mutableStateOf(false) }
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (m.feasible) lab.bullish.copy(alpha = 0.16f) else lab.bearish.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, if (m.feasible) lab.bullish else lab.bearish),
                                    modifier = if (!m.feasible) Modifier.clickable { showFailTooltip = true } else Modifier
                                ) {
                                    Text(
                                        if (m.feasible) "PASS" else "FAIL ⓘ",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (m.feasible) lab.bullish else lab.bearish,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (!m.feasible) {
                                    val failReasons = remember(m) {
                                        val defCfg = NoWickSearchConfig()
                                        m.reasons.ifEmpty {
                                            buildList {
                                                if (m.brokerDrawdown > defCfg.overallLossLimit) add("Max DD $${"%.0f".format(m.brokerDrawdown)} > $${defCfg.overallLossLimit.toInt()}")
                                                if (m.trades == 0) add("No trades")
                                                if (isEmpty()) add("Daily loss > $${defCfg.dailyLossLimit.toInt()} or Trades/mo < ${defCfg.minTradesPerMonth} (re-run sweep for exact breakdown)")
                                            }
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showFailTooltip,
                                        onDismissRequest = { showFailTooltip = false },
                                        modifier = Modifier.background(lab.panelElevated)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "Why Failed (${m.periodName})",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = lab.bearish
                                            )
                                            failReasons.forEach { reason ->
                                                Text(
                                                    "• $reason",
                                                    fontFamily = MonoFont,
                                                    fontSize = 11.sp,
                                                    color = lab.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4-Column KPI Grid
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Net P&L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(
                                        fmtUsd(m.net),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = if (m.net >= 0) lab.bullish else lab.bearish
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Profit Factor", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(
                                        fmtRatio(m.profitFactor),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        color = lab.textPrimary
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Win Rate", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(
                                        fmtPct(m.winRate),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        color = lab.bullish
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(6.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Edge Score", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(
                                        "%.0f".format(m.edge.score),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        color = lab.accentCyan
                                    )
                                }
                            }
                        }

                        // Secondary Stats & Sparkline preview
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "DD ${fmtUsd(m.brokerDrawdown, false)} • ${m.positiveMonths}/${m.completeMonths} +mo • Streak ${m.losingStreak}L",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                        }
                        if (m.curve.size >= 4) {
                            MatrixMiniSparkline(
                                curve = m.curve,
                                lineColor = if (m.net >= 0) lab.bullish else lab.bearish,
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }

                        // Parameter Chips Row
                        if (p != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    "${p.step}m" to false,
                                    p.mode to false,
                                    "SL ${p.stopAtr}x" to false,
                                    (if (p.beR > 0) "BE ${p.beR}R" else "BE Off") to false,
                                    "TP ${p.rr}R" to true,
                                    "%02d-%02d IST".format(p.startHour, p.endHour) to false
                                ).forEach { (chip, highlight) ->
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (highlight) lab.accentCyan.copy(alpha = 0.16f) else lab.panelBg,
                                        border = BorderStroke(1.dp, if (highlight) lab.accentCyan.copy(alpha = 0.6f) else lab.subtleBorder)
                                    ) {
                                        Text(
                                            chip,
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (highlight) lab.accentCyan else lab.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Actions: Inspect Details | Apply | Forward
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onInspectCandidate(c) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(32.dp)
                            ) {
                                Text("Inspect", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                            }
                            OutlinedButton(
                                onClick = { onApplyCandidate(c) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1.2f).height(32.dp)
                            ) {
                                Text("Apply to Chart", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                            }
                            if (p != null) {
                                val inFwd = state.forwardSelectedPresets.any { it.id == p.id }
                                Button(
                                    onClick = { onToggleForwardPreset(p) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (inFwd) lab.bullish else lab.panelBg,
                                        contentColor = if (inFwd) Color.Black else lab.bullish
                                    ),
                                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.6f)),
                                    modifier = Modifier.weight(1.2f).height(32.dp)
                                ) {
                                    Text(if (inFwd) "✓ Finalised" else "+ Forward", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CombinedTabContent(
    state: LabUiState,
    filteredCombinedPresets: List<CombinedPresetResult>,
    comboModeFilter: String,
    onChangeComboMode: (String) -> Unit,
    comboSortKey: String,
    onChangeComboSort: (String) -> Unit,
    comboSearch: String,
    onChangeComboSearch: (String) -> Unit,
    onOpenComboFilters: () -> Unit,
    onInspectCombined: (CombinedPresetResult) -> Unit,
    onToggleForwardPresets: (List<NoWickPresetParams>) -> Unit,
    onApplyCombined: (CombinedPresetResult) -> Unit,
    onSaveToLibrary: (String, String, Boolean, String, String) -> Unit
) {
    val lab = LocalLabColors.current
    var sortMenuOpen by remember { mutableStateOf(false) }

    val comboSortOptions = listOf(
        "DEFAULT" to "Best Composite",
        "NET" to "Net P&L",
        "POS_MO" to "+Months",
        "WR" to "Win Rate",
        "PF" to "Profit Factor",
        "DD" to "Low Drawdown",
        "EDGE" to "Edge Score",
        "DAY" to "Trades/Day",
        "STREAK" to "Low Streak"
    )
    val currentSortLabel = comboSortOptions.firstOrNull { it.first == comboSortKey }?.second ?: "Sort"

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (state.combinedPresets.isNotEmpty()) {
            val best = state.combinedPresets.first()
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Best Ensemble", style = MaterialTheme.typography.titleSmall, color = lab.bullish, fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = lab.bullish.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, lab.bullish)
                            ) {
                                Text(
                                    best.mode,
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.bullish,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            best.presets.joinToString(" + "),
                            fontFamily = MonoFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.textPrimary
                        )
                        Text(
                            "${best.metrics.positiveMonths}/${best.metrics.completeMonths} +mo • Net ${fmtUsd(best.metrics.net)} • PF ${fmtRatio(best.metrics.profitFactor)} • ${"%.2f".format(best.metrics.averagePerActiveDay)}/d",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    }
                }
            }
        }

        // Compact Mode & Filter Controls
        item {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Mode Pills
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("ALL" to "All Modes", "SINGLE" to "Single", "INDEPENDENT" to "Independent").forEach { (k, lbl) ->
                            SelectablePill(lbl, comboModeFilter == k, accentColor = lab.tokyoPurple, onClick = { onChangeComboMode(k) })
                        }
                    }

                    // Sort & Filter Row
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Sort Dropdown
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { sortMenuOpen = true }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        "Sort: $currentSortLabel",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.bullish
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = lab.bullish, modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false }
                            ) {
                                comboSortOptions.forEach { (k, lbl) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                lbl,
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = if (comboSortKey == k) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (comboSortKey == k) lab.bullish else lab.textPrimary
                                            )
                                        },
                                        onClick = {
                                            onChangeComboSort(k)
                                            sortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        // Filters Button
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.panelBg,
                            border = BorderStroke(1.dp, lab.subtleBorder),
                            modifier = Modifier.clickable { onOpenComboFilters() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "Filters", tint = lab.accentCyan, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Filters", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                            }
                        }

                        Text(
                            "${filteredCombinedPresets.size} / ${state.combinedPresets.size}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    }

                    // Search input
                    MatrixNumField(
                        label = "Search Preset ID (e.g. NW824)",
                        value = comboSearch,
                        modifier = Modifier.fillMaxWidth(),
                        onValueChange = onChangeComboSearch
                    )
                }
            }
        }

        // Combined Items or Empty State
        if (state.combinedPresets.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Text(
                        "No combined presets yet. Sweeps that yield multiple passing candidates will automatically generate multi-strategy ensembles here.",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (filteredCombinedPresets.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Text(
                        "No combined presets match current filters.",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredCombinedPresets, key = { "combo_${it.id}" }) { combo ->
                val m = combo.metrics
                val tm = combo.trainMetrics
                val hm = combo.holdoutMetrics
                val isSingle = combo.mode.equals("Single", ignoreCase = true)
                val modeColor = if (isSingle) lab.accentCyan else lab.tokyoPurple
                val displayTitle = combo.presets.joinToString(" + ").ifBlank { combo.id }

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInspectCombined(combo) }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Top row: ID + Mode + +Months
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = modeColor.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, modeColor)
                                ) {
                                    Text(
                                        combo.mode,
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = modeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    displayTitle,
                                    fontFamily = MonoFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lab.textPrimary
                                )
                            }
                            Text(
                                "${m.positiveMonths}/${m.completeMonths} +mo",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.bullish
                            )
                        }

                        // Constituent Strategy Pills
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            combo.presets.forEach { pid ->
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = lab.panelBg,
                                    border = BorderStroke(1.dp, lab.subtleBorder)
                                ) {
                                    Text(
                                        pid,
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.accentCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // 4-Column KPI Grid (Row 1)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Net P&L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtUsd(m.net), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (m.net >= 0) lab.bullish else lab.bearish)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("PF", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtRatio(m.profitFactor), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Win Rate", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtPct(m.winRate), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Max DD", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtUsd(m.brokerDrawdown, false), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.warningAmber)
                                }
                            }
                        }

                        // 4-Column KPI Grid (Row 2): Edge | Trades/Day | Streak | BE
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Edge Score", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text("%.0f / 100".format(m.edge.score), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Trades / d", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text("${"%.2f".format(m.averagePerActiveDay)}/d", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Streak", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text("${m.losingStreak}L", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bearish)
                                }
                            }
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Trades / BE", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text("${m.trades} / ${m.beCount}", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textSecondary)
                                }
                            }
                        }

                        Text(
                            "Broker Cash: ${fmtUsd(m.brokerNet)} • Max/day: ${m.maxEntriesPerDay}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )

                        if (m.curve.size >= 4) {
                            MatrixMiniSparkline(
                                curve = m.curve,
                                lineColor = if (m.net >= 0) lab.bullish else lab.bearish,
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }

                        // Train 4Y vs Holdout 1Y comparison strip (if available)
                        if (tm != null || hm != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Train 4Y", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                        Text(if (tm != null) "${fmtUsd(tm.net)} • PF ${fmtRatio(tm.profitFactor)}" else "—", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    }
                                }
                                Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Holdout 1Y", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                        Text(if (hm != null) "${fmtUsd(hm.net)} • PF ${fmtRatio(hm.profitFactor)}" else "—", fontFamily = MonoFont, fontSize = 11.sp, color = if ((hm?.net ?: 0.0) >= 0) lab.bullish else lab.bearish)
                                    }
                                }
                            }
                        }

                        // Bottom Actions Row: Inspect Details | Apply | Finalise for Forward
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onInspectCombined(combo) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(32.dp)
                            ) {
                                Text("Inspect", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                            }
                            OutlinedButton(
                                onClick = { onApplyCombined(combo) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1.2f).height(32.dp)
                            ) {
                                Text("Apply to Chart", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                            }
                            val allInForward = combo.presetParams.isNotEmpty() && combo.presetParams.all { p -> state.forwardSelectedPresets.any { it.id == p.id } }
                            Button(
                                onClick = { onToggleForwardPresets(combo.presetParams) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (allInForward) lab.bullish else lab.panelBg,
                                    contentColor = if (allInForward) Color.Black else lab.bullish
                                ),
                                border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1.4f).height(32.dp)
                            ) {
                                Text(if (allInForward) "✓ Finalised" else "+ Forward (${combo.presetParams.size})", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SweepTabContent(
    state: LabUiState,
    cfg: NoWickSearchConfig,
    onUpdateConfig: ((NoWickSearchConfig) -> NoWickSearchConfig) -> Unit,
    onResetConfig: () -> Unit,
    onRunSweep: () -> Unit,
    onCancelSweep: () -> Unit,
    onSyncMinuteArchive: () -> Unit,
    onDeleteSavedPreset: (String) -> Unit
) {
    val lab = LocalLabColors.current
    var showLimits by rememberSaveable { mutableStateOf(false) }
    var showRanges by rememberSaveable { mutableStateOf(false) }
    var showParamSpace by rememberSaveable { mutableStateOf(false) }
    var showStability by rememberSaveable { mutableStateOf(false) }
    var showSavedLib by rememberSaveable { mutableStateOf(false) }
    var showSymbolMenu by remember { mutableStateOf(false) }

    val theoretical = remember(cfg) { cfg.theoreticalCombinations() }
    val effectiveCount = remember(cfg, theoretical) {
        minOf(theoretical, cfg.budget.coerceIn(1, 50_000).toLong()).toInt().coerceAtLeast(1)
    }
    val firstBarMs = state.minuteArchiveStartMs.takeIf { it > 0L } ?: state.hourlyCandles.firstOrNull()?.openTimeMs
    val lastBarMs = state.minuteArchiveEndMs.takeIf { it > 0L } ?: state.hourlyCandles.lastOrNull()?.openTimeMs
    val spanText = remember(state.minuteArchiveBarsCount, state.isSyncingMinuteArchive, state.minuteArchiveStatus, state.hourlyCandles.size, firstBarMs, lastBarMs, state.timezoneMode) {
        val dateSpan = if (firstBarMs != null && lastBarMs != null) {
            val z = if (state.timezoneMode.name == "IST") java.time.ZoneId.of("Asia/Kolkata") else java.time.ZoneOffset.UTC
            val f = java.time.Instant.ofEpochMilli(firstBarMs).atZone(z).toLocalDate()
            val l = java.time.Instant.ofEpochMilli(lastBarMs).atZone(z).toLocalDate()
            "($f → $l)"
        } else ""
        when {
            state.minuteArchiveBarsCount > 0 ->
                "Matrix Archive: ${fmtInt(state.minuteArchiveBarsCount)} 1M bars $dateSpan • Exact 1m EMA + Chart OHLC"
            state.isSyncingMinuteArchive ->
                "Matrix Archive: ${state.minuteArchiveStatus}"
            else ->
                "Matrix Archive: 1M base not synced (${state.minuteArchiveStatus}) — tap Sync 1M"
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DisclaimerBanner(
                text = "Configure parameter space, account limits, and trading hours, then run the 5Y Walk-Forward sweep."
            )
        }

        // 1. Archive & Data Health Card
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            spanText,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.minuteArchiveBarsCount > 0) lab.bullish else lab.warningAmber,
                            modifier = Modifier.weight(1f)
                        )
                        if (!state.isSyncingMinuteArchive) {
                            TextButton(
                                onClick = onSyncMinuteArchive,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    if (state.minuteArchiveBarsCount > 0) "Refresh 1M" else "Sync 1M",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.accentCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (state.isSyncingMinuteArchive) {
                        LinearProgressIndicator(color = lab.bullish, modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        "Theoretical Cartesian: ${"%,d".format(theoretical)} • Variants to run: ${fmtInt(effectiveCount)} (budget ${fmtInt(cfg.budget)})",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan
                    )
                }
            }
        }

        // 2. Parameter Space Quick Grid (collapsible)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showParamSpace = !showParamSpace },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Parameter Space Overview", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        Text(if (showParamSpace) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    AnimatedVisibility(visible = showParamSpace) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("TF", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                val activeTfs = cfg.timeframesRange.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
                                listOf(1, 3, 5, 15, 30, 60).forEach { tf ->
                                    val sel = tf in activeTfs
                                    val lbl = if (tf == 60) "1h" else "${tf}m"
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = if (sel) lab.accentCyan else lab.panelElevated,
                                        border = BorderStroke(1.dp, if (sel) lab.accentCyan else lab.subtleBorder),
                                        modifier = Modifier.clickable {
                                            onUpdateConfig { c ->
                                                val cur = c.timeframesRange.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
                                                val next = if (tf in cur && cur.size > 1) cur - tf else cur + tf
                                                c.copy(timeframesRange = next.sorted().joinToString(","))
                                            }
                                        }
                                    ) {
                                        Text(
                                            lbl,
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (sel) Color.Black else lab.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Surface(shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("R:R Targets", fontSize = 11.sp, color = lab.textMuted)
                                        Text(cfg.rrRange, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Stop ATR Mult", fontSize = 11.sp, color = lab.textMuted)
                                        Text(cfg.stopsRange, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Surface(shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("BE R Triggers", fontSize = 11.sp, color = lab.textMuted)
                                        Text(cfg.beRange, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Risk / Trade", fontSize = 11.sp, color = lab.textMuted)
                                        Text("$${cfg.riskUsdt.toInt()} • ${cfg.modesRange}", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Search & Account Limits (13 fields)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showLimits = !showLimits },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Account & Campaign Limits (13 fields)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                        Text(if (showLimits) "Hide ▲" else "Configure ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    AnimatedVisibility(visible = showLimits) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Capital $", cfg.capital.toInt().toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(capital = it) } } }
                                MatrixNumField("Risk $", cfg.riskUsdt.toInt().toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(riskUsdt = it) } } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Daily Loss $", cfg.dailyLossLimit.toInt().toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(dailyLossLimit = it) } } }
                                MatrixNumField("Total Loss $", cfg.overallLossLimit.toInt().toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(overallLossLimit = it) } } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("From IST Hr", cfg.allowedFrom.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(allowedFrom = it.coerceIn(0, 23)) } } }
                                MatrixNumField("To IST Hr", cfg.allowedTo.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(allowedTo = it.coerceIn(1, 24)) } } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Finalists", cfg.finalists.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(finalists = it.coerceIn(1, 48)) } } }
                                MatrixNumField("Holdouts", cfg.holdoutCount.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(holdoutCount = it.coerceIn(1, 20)) } } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Seed", cfg.seed.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(seed = it) } } }
                                MatrixNumField("Min Tr/Mo", cfg.minTradesPerMonth.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(minTradesPerMonth = it) } } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Comm %", cfg.commissionPercent.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(commissionPercent = it) } } }
                                MatrixNumField("Slippage Ticks", cfg.slippageTicks.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(slippageTicks = it) } } }
                                MatrixNumField("Spread Pts", cfg.spreadPoints.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { onUpdateConfig { c -> c.copy(spreadPoints = it.coerceAtLeast(0.0)) } } }
                            }
                        }
                    }
                }
            }
        }

        // 4. Parameter Ranges (16 dimensions)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showRanges = !showRanges },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Parameter Ranges (16 dimensions)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                        Text(if (showRanges) "Hide ▲" else "Edit Ranges ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    AnimatedVisibility(visible = showRanges) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Timeframes (m)", cfg.timeframesRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(timeframesRange = v) } }
                                MatrixNumField("Daily Caps", cfg.capsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(capsRange = v) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Target R", cfg.rrRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(rrRange = v) } }
                                MatrixNumField("Stop ATR", cfg.stopsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(stopsRange = v) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("ATR Lengths", cfg.atrRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(atrRange = v) } }
                                MatrixNumField("BE R (0=off)", cfg.beRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(beRange = v) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Widths (hr)", cfg.windowsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(windowsRange = v) } }
                                MatrixNumField("Filters", cfg.filtersRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(filtersRange = v) } }
                            }
                            MatrixNumField("Entry Modes", cfg.modesRange, Modifier.fillMaxWidth()) { v -> onUpdateConfig { it.copy(modesRange = v) } }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Chart EMAs", cfg.directionRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(directionRange = v) } }
                                MatrixNumField("EMA Pairs", cfg.emaPairsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(emaPairsRange = v) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Levels", cfg.levelsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(levelsRange = v) } }
                                MatrixNumField("Wick Ticks", cfg.wickTicksRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(wickTicksRange = v) } }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MatrixNumField("Weekdays", cfg.daysRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(daysRange = v) } }
                                MatrixNumField("Lvl in Sess", cfg.levelsInSessionRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(levelsInSessionRange = v) } }
                            }
                            MatrixNumField("Price Side", cfg.priceSideRange, Modifier.fillMaxWidth()) { v -> onUpdateConfig { it.copy(priceSideRange = v) } }
                        }
                    }
                }
            }
        }

        // 5. Trading Hours Builder
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Trading Hours (IST) — Add 1 or multiple free time slots",
                        style = MaterialTheme.typography.titleSmall,
                        color = lab.textPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MatrixNumField("From Hr (0-23)", cfg.allowedFrom.toString(), Modifier.weight(1f)) { v ->
                            v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(allowedFrom = it.coerceIn(0, 23)) } }
                        }
                        MatrixNumField("To Hr (1-24)", cfg.allowedTo.toString(), Modifier.weight(1f)) { v ->
                            v.toIntOrNull()?.let { onUpdateConfig { c -> c.copy(allowedTo = it.coerceIn(1, 24)) } }
                        }
                        SelectablePill(
                            label = "+ Add Slot",
                            selected = false,
                            accentColor = lab.bullish,
                            onClick = {
                                onUpdateConfig { c ->
                                    if (c.allowedFrom == c.allowedTo) c
                                    else {
                                        val existing = c.parsedTradingSlots().toMutableList()
                                        val slot = c.allowedFrom to c.allowedTo
                                        if (slot !in existing) existing.add(slot)
                                        c.copy(tradingSlots = existing.joinToString(",") { "${it.first}-${it.second}" })
                                    }
                                }
                            }
                        )
                    }
                    val activeSlots = remember(cfg.tradingSlots) { cfg.parsedTradingSlots() }
                    if (activeSlots.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            activeSlots.forEach { (f, t) ->
                                SelectablePill(
                                    label = "%02d:00–%02d:00 IST ✕".format(f, t),
                                    selected = true,
                                    accentColor = lab.bullish,
                                    onClick = {
                                        onUpdateConfig { c ->
                                            val next = c.parsedTradingSlots().filterNot { it.first == f && it.second == t }
                                            c.copy(tradingSlots = next.joinToString(",") { "${it.first}-${it.second}" })
                                        }
                                    }
                                )
                            }
                            SelectablePill(
                                label = "Clear Slots",
                                selected = false,
                                accentColor = lab.warningAmber,
                                onClick = { onUpdateConfig { c -> c.copy(tradingSlots = "") } }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SelectablePill(
                            label = if (cfg.exactHoursOnly) "Exact Hours" else "Sub-Windows",
                            selected = cfg.exactHoursOnly,
                            accentColor = lab.bullish,
                            onClick = { onUpdateConfig { c -> c.copy(exactHoursOnly = !c.exactHoursOnly) } }
                        )
                        listOf(
                            Triple("24h (0-24)", 0, 24),
                            Triple("Tokyo (5-14)", 5, 14),
                            Triple("London (12-21)", 12, 21),
                            Triple("NY (18-3)", 18, 3),
                            Triple("Ldn+NY (12-23)", 12, 23),
                            Triple("Default (8-23)", 8, 23)
                        ).forEach { (lbl, f, t) ->
                            SelectablePill(
                                label = lbl,
                                selected = activeSlots.isEmpty() && cfg.allowedFrom == f && cfg.allowedTo == t,
                                accentColor = lab.tokyoPurple,
                                onClick = { onUpdateConfig { c -> c.copy(allowedFrom = f, allowedTo = t) } }
                            )
                        }
                    }
                }
            }
        }

        // 6. Variant Budget & Action Buttons
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MatrixNumField(
                            label = "Variants Budget (≤50k)",
                            value = cfg.budget.toString(),
                            modifier = Modifier.weight(1f)
                        ) { v ->
                            v.toIntOrNull()?.let {
                                onUpdateConfig { c -> c.copy(budget = it.coerceIn(1, 50_000)) }
                            }
                        }
                        OutlinedButton(onClick = onResetConfig, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Reset", fontSize = 11.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val maxPossible = minOf(theoretical, 50_000L).toInt().coerceAtLeast(1)
                        listOf(
                            "1,000" to 1_000,
                            "3,000" to 3_000,
                            "10,000" to 10_000,
                            "25,000" to 25_000,
                            "50,000" to 50_000,
                            "All (${fmtInt(maxPossible)})" to maxPossible
                        ).distinctBy { it.second }.forEach { (lbl, bVal) ->
                            SelectablePill(
                                label = lbl,
                                selected = cfg.budget == bVal,
                                accentColor = lab.accentCyan,
                                onClick = { onUpdateConfig { c -> c.copy(budget = bVal) } }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.isRunningMatrix) {
                            Button(
                                onClick = onCancelSweep,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.bearish, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop Campaign", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = onRunSweep,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth().testTag("matrix_run_sweep")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Matrix (${fmtInt(effectiveCount)})", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (state.isRunningMatrix) {
                        LinearProgressIndicator(
                            progress = { state.matrixProgress.coerceIn(0f, 1f) },
                            color = lab.accentCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    state.matrixStatusMessage?.let {
                        Text(it, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    }
                }
            }
        }

        // 7. Parameter Stability Summary
        if (state.noWickStability.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showStability = !showStability },
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Parameter Stability (${state.noWickStability.size} values)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Text(if (showStability) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        AnimatedVisibility(visible = showStability) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.noWickStability.forEach { st ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${st.parameter}: ${st.value}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "${st.feasibleCount}/${st.samples} • +${fmtPct(st.positiveFraction * 100)} • Edge ${"%.0f".format(st.avgEdgeScore)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = lab.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Saved Presets Library
        if (state.savedMatrixPresets.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showSavedLib = !showSavedLib },
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Saved Presets Library (${state.savedMatrixPresets.size})", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                            Text(if (showSavedLib) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        AnimatedVisibility(visible = showSavedLib) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.savedMatrixPresets.forEach { sp ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sp.name, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                            Text(sp.summary, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { onDeleteSavedPreset(sp.id) }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Delete", tint = lab.bearish, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetFilterSheet(
    periodFilter: MatrixPeriodFilter,
    onChangePeriod: (MatrixPeriodFilter) -> Unit,
    statusFilter: MatrixStatusFilter,
    onChangeStatus: (MatrixStatusFilter) -> Unit,
    minPosMonths: String,
    onChangeMinPosMonths: (String) -> Unit,
    minWinRate: String,
    onChangeMinWinRate: (String) -> Unit,
    maxLossStreak: String,
    onChangeMaxStreak: (String) -> Unit,
    minPf: String,
    onChangeMinPf: (String) -> Unit,
    maxDd: String,
    onChangeMaxDd: (String) -> Unit,
    minEdge: String,
    onChangeMinEdge: (String) -> Unit,
    maxAvgDay: String,
    onChangeMaxAvgDay: (String) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Candidate Fine-Tuning Filters", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lab.textSecondary)
                }
            }

            Text("Evaluation Period", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatrixPeriodFilter.entries.forEach { pf ->
                    SelectablePill(pf.label, periodFilter == pf, onClick = { onChangePeriod(pf) })
                }
            }

            Text("Pass/Fail Status", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MatrixStatusFilter.entries.forEach { sf ->
                    SelectablePill(sf.label, statusFilter == sf, accentColor = lab.tokyoPurple, onClick = { onChangeStatus(sf) })
                }
            }

            Text("7 Numeric Thresholds", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Min +Months", minPosMonths, Modifier.weight(1f), onChangeMinPosMonths)
                MatrixNumField("Min WR %", minWinRate, Modifier.weight(1f), onChangeMinWinRate)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Max Streak", maxLossStreak, Modifier.weight(1f), onChangeMaxStreak)
                MatrixNumField("Min PF", minPf, Modifier.weight(1f), onChangeMinPf)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Max DD $", maxDd, Modifier.weight(1f), onChangeMaxDd)
                MatrixNumField("Min Edge", minEdge, Modifier.weight(1f), onChangeMinEdge)
            }
            MatrixNumField("Max Trades / Day", maxAvgDay, Modifier.fillMaxWidth(), onChangeMaxAvgDay)

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onResetAll,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset All", color = lab.warningAmber)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Apply & Close", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComboFilterSheet(
    comboModeFilter: String,
    onChangeComboMode: (String) -> Unit,
    comboSearch: String,
    onChangeComboSearch: (String) -> Unit,
    comboMinPosMonths: String,
    onChangeMinPosMonths: (String) -> Unit,
    comboMinWr: String,
    onChangeMinWr: (String) -> Unit,
    comboMinPf: String,
    onChangeMinPf: (String) -> Unit,
    comboMaxDd: String,
    onChangeMaxDd: (String) -> Unit,
    comboMaxStreak: String,
    onChangeMaxStreak: (String) -> Unit,
    comboMinDay: String,
    onChangeMinDay: (String) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Combined Threshold Filters", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lab.textSecondary)
                }
            }

            Text("Mode Selection", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All Modes", "SINGLE" to "Single", "INDEPENDENT" to "Independent").forEach { (k, lbl) ->
                    SelectablePill(lbl, comboModeFilter == k, accentColor = lab.tokyoPurple, onClick = { onChangeComboMode(k) })
                }
            }

            MatrixNumField("Search Preset ID (e.g. NW824)", comboSearch, Modifier.fillMaxWidth(), onChangeComboSearch)

            Text("Thresholds", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Min +Months", comboMinPosMonths, Modifier.weight(1f), onChangeMinPosMonths)
                MatrixNumField("Min WR %", comboMinWr, Modifier.weight(1f), onChangeMinWr)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Min PF", comboMinPf, Modifier.weight(1f), onChangeMinPf)
                MatrixNumField("Max DD $", comboMaxDd, Modifier.weight(1f), onChangeMaxDd)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixNumField("Max Streak", comboMaxStreak, Modifier.weight(1f), onChangeMaxStreak)
                MatrixNumField("Min Trades/d", comboMinDay, Modifier.weight(1f), onChangeMinDay)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onResetAll,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset All", color = lab.warningAmber)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Apply & Close", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidateDetailSheet(
    candidate: NoWickCandidateResult,
    cfg: NoWickSearchConfig,
    metricFor: (NoWickCandidateResult) -> NoWickPeriodMetrics?,
    curveMode: String,
    onChangeCurveMode: (String) -> Unit,
    onApplyToChart: () -> Unit,
    onSaveToLibrary: (String, String, Boolean, String, String) -> Unit,
    onOpenPine: () -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    val m = metricFor(candidate) ?: candidate.validation ?: candidate.train ?: candidate.screen ?: candidate.full
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Candidate Details", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lab.textSecondary)
                }
            }
            if (m != null) {
                val selId = candidate.preset?.id ?: "R${candidate.rank}"
                PresetDetailCard(
                    title = "Preset $selId • ${candidate.timeframeMinutes}m ${candidate.startHourIst}:00 IST",
                    subtitle = "Rank #${candidate.rank} • Status: ${if (m.feasible) "PASS" else "FAIL"} • Edge ${"%.0f".format(m.edge.score)}",
                    metrics = m,
                    presetParams = candidate.preset?.let { listOf(it) } ?: emptyList(),
                    trainMetrics = candidate.train,
                    holdoutMetrics = candidate.holdout,
                    curveMode = curveMode,
                    onChangeCurveMode = onChangeCurveMode,
                    onApplyToChart = {
                        onApplyToChart()
                        onDismiss()
                    },
                    onSaveToLibrary = {
                        val id = candidate.preset?.id ?: "NW-${candidate.rank}"
                        val code = candidate.preset?.let { NoWickMatrixEngine.buildPresetPineCode("//@version=6\nstrategy(\"$id\")", it, cfg) } ?: ""
                        onSaveToLibrary(id, id, false, candidate.preset?.label ?: "", code)
                    },
                    onOpenPine = onOpenPine
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CombinedDetailSheet(
    combo: CombinedPresetResult,
    cfg: NoWickSearchConfig,
    curveMode: String,
    onChangeCurveMode: (String) -> Unit,
    onApplyToChart: () -> Unit,
    onSaveToLibrary: (String, String, Boolean, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lab.panelBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Combined Ensemble Details", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lab.textSecondary)
                }
            }
            PresetDetailCard(
                title = "Combined · ${combo.presets.joinToString(" + ")}",
                subtitle = "${combo.mode} mode • ${combo.presetParams.size} constituent presets",
                metrics = combo.metrics,
                presetParams = combo.presetParams,
                trainMetrics = combo.trainMetrics,
                holdoutMetrics = combo.holdoutMetrics,
                curveMode = curveMode,
                onChangeCurveMode = onChangeCurveMode,
                onApplyToChart = {
                    onApplyToChart()
                    onDismiss()
                },
                onSaveToLibrary = {
                    val code = NoWickMatrixEngine.buildCombinedPineCode(combo, cfg)
                    onSaveToLibrary("Combined · ${combo.id}", combo.id, true, combo.mode, code)
                },
                onOpenPine = null
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ForwardTestTabContent(
    state: LabUiState,
    onTogglePreset: (NoWickPresetParams) -> Unit,
    onAddPresets: (List<NoWickPresetParams>) -> Unit,
    onSetStartDate: (String) -> Unit,
    onSetSingleMode: (Boolean) -> Unit,
    onRunForwardTest: () -> Unit,
    onOpenSweep: () -> Unit
) {
    val lab = LocalLabColors.current
    val istZone = remember { java.time.ZoneId.of("Asia/Kolkata") }
    val today = remember { java.time.LocalDate.now(istZone) }
    var expandedMonthKey by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DisclaimerBanner(
                text = "Finalise 1 or more presets, pick any start date (IST), and run a blind Forward Test on the 1M archive with full monthly & daily calendar stats."
            )
        }

        // 1. Strategy Multi-Select & Quick Finalise
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "1. Finalised Strategies (${state.forwardSelectedPresets.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = lab.textPrimary
                        )
                        if (state.noWickCandidates.isEmpty()) {
                            TextButton(onClick = onOpenSweep, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                                Text("Go to Matrix Sweep", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                        }
                    }

                    if (state.forwardSelectedPresets.isEmpty()) {
                        Text(
                            "No presets finalised yet. Tap presets below or use '+ Forward' in Matrix Sweep.",
                            style = MaterialTheme.typography.bodySmall,
                            color = lab.textSecondary
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.forwardSelectedPresets.forEach { p ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = lab.panelBg,
                                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.id, fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = lab.bullish)
                                            Text(p.label, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                        }
                                        IconButton(onClick = { onTogglePreset(p) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = lab.bearish, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Search across ALL Matrix Presets, Combined Presets & Saved Library by ID (e.g. NW1032)
                    var forwardSearch by remember { mutableStateOf("") }
                    MatrixNumField(
                        label = "Search Preset ID (e.g. NW1032)",
                        value = forwardSearch,
                        modifier = Modifier.fillMaxWidth()
                    ) { forwardSearch = it }

                    val query = forwardSearch.trim().lowercase()
                    if (query.isNotEmpty()) {
                        val allSearchable = remember(state.noWickCandidates, state.combinedPresets, state.savedMatrixPresets) {
                            val map = LinkedHashMap<String, NoWickPresetParams>()
                            for (c in state.noWickCandidates) {
                                c.preset?.let { map.putIfAbsent(it.id, it) }
                            }
                            for (combo in state.combinedPresets) {
                                for (cp in combo.presetParams) {
                                    map.putIfAbsent(cp.id, cp)
                                }
                            }
                            for (sp in state.savedMatrixPresets) {
                                NoWickMatrixEngine.parsePresetParamsFromPine(sp.pineCode).forEach { spParam ->
                                    map.putIfAbsent(spParam.id, spParam)
                                }
                            }
                            map.values.toList()
                        }
                        val matches = remember(allSearchable, query) {
                            allSearchable.filter { p ->
                                p.id.lowercase().contains(query) || p.label.lowercase().contains(query)
                            }.take(25)
                        }
                        if (matches.isEmpty()) {
                            Text(
                                "No preset matching '$forwardSearch' found in ${allSearchable.size} presets.",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                        } else {
                            Text(
                                "Matches (${matches.size}${if (matches.size == 25) "+" else ""}) — tap to add/remove:",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.accentCyan
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                matches.forEach { p ->
                                    val sel = state.forwardSelectedPresets.any { it.id == p.id }
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (sel) lab.bullish.copy(alpha = 0.12f) else lab.panelBg,
                                        border = BorderStroke(1.dp, if (sel) lab.bullish.copy(alpha = 0.5f) else lab.subtleBorder),
                                        modifier = Modifier.fillMaxWidth().clickable { onTogglePreset(p) }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(p.id, fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = if (sel) lab.bullish else lab.textPrimary)
                                                Text(p.label, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (sel) "✓ Added" else "+ Add",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (sel) lab.bullish else lab.accentCyan
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quick add from Combined Presets
                    if (state.combinedPresets.isNotEmpty()) {
                        Text("Quick Add from Combined Presets", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.combinedPresets.take(12).forEach { combo ->
                                val allIn = combo.presetParams.isNotEmpty() && combo.presetParams.all { cp ->
                                    state.forwardSelectedPresets.any { it.id == cp.id }
                                }
                                SelectablePill(
                                    label = (if (allIn) "✓ " else "+ ") + combo.presets.joinToString("+"),
                                    selected = allIn,
                                    accentColor = lab.tokyoPurple,
                                    onClick = { onAddPresets(combo.presetParams) }
                                )
                            }
                        }
                    }

                    // Quick add from Top Matrix Presets
                    val topParams = state.noWickCandidates.mapNotNull { it.preset }.take(20)
                    if (topParams.isNotEmpty()) {
                        Text("Quick Add from Matrix Presets", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            topParams.forEach { p ->
                                val sel = state.forwardSelectedPresets.any { it.id == p.id }
                                SelectablePill(
                                    label = "${if (sel) "✓ " else "+ "}${p.id} (${p.step}m)",
                                    selected = sel,
                                    accentColor = lab.accentCyan,
                                    onClick = { onTogglePreset(p) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Start Date, Mode & Run
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Forward Test Window & Mode", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "30D" to today.minusDays(30).toString(),
                            "90D" to today.minusDays(90).toString(),
                            "6M" to today.minusMonths(6).toString(),
                            "1Y" to today.minusYears(1).toString(),
                            "2Y" to today.minusYears(2).toString()
                        ).forEach { (lbl, dStr) ->
                            SelectablePill(
                                label = lbl,
                                selected = state.forwardStartDate == dStr,
                                accentColor = lab.accentCyan,
                                onClick = { onSetStartDate(dStr) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MatrixNumField(
                            label = "Start Date (YYYY-MM-DD IST)",
                            value = state.forwardStartDate,
                            modifier = Modifier.weight(1f)
                        ) { onSetStartDate(it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePill(
                            label = "Independent",
                            selected = !state.forwardSingleMode,
                            accentColor = lab.tokyoPurple,
                            onClick = { onSetSingleMode(false) }
                        )
                        SelectablePill(
                            label = "Single (Non-Overlap)",
                            selected = state.forwardSingleMode,
                            accentColor = lab.tokyoPurple,
                            onClick = { onSetSingleMode(true) }
                        )
                    }
                    Button(
                        onClick = onRunForwardTest,
                        enabled = !state.isRunningForwardTest && state.forwardSelectedPresets.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (state.isRunningForwardTest) "Running Forward Test…" else "Run Forward Test (${state.forwardSelectedPresets.size} strategies)",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (state.isRunningForwardTest) {
                        LinearProgressIndicator(color = lab.bullish, modifier = Modifier.fillMaxWidth())
                    }
                    state.forwardTestError?.let { err ->
                        Text(err, fontFamily = MonoFont, fontSize = 11.sp, color = lab.bearish)
                    }
                }
            }
        }

        // 3. Results: Overall + Per-Runner Summary Table, Combined Portfolio, and Individual Strategy Calendar Stats
        val res = state.forwardTestResult
        if (res != null) {
            item {
                ForwardSummaryTableCard(res)
            }
            if (res.combinedMetrics != null) {
                item {
                    ForwardReportCard(
                        title = "Combined Portfolio (${res.mode} • ${res.strategies.size} strategies)",
                        subtitle = "${res.startDate} → ${res.endDate} IST",
                        metrics = res.combinedMetrics,
                        months = res.combinedMonths,
                        expandedMonthKey = expandedMonthKey,
                        onToggleMonth = { k -> expandedMonthKey = if (expandedMonthKey == k) null else k }
                    )
                }
            }
            items(res.strategies, key = { "fwd_${it.id}" }) { strat ->
                ForwardReportCard(
                    title = "${strat.id} • ${strat.params.step}m (${strat.params.mode})",
                    subtitle = "${res.startDate} → ${res.endDate} IST • ${strat.label}",
                    metrics = strat.metrics,
                    months = strat.months,
                    expandedMonthKey = expandedMonthKey,
                    onToggleMonth = { k -> expandedMonthKey = if (expandedMonthKey == k) null else k }
                )
            }
        }
    }
}

@Composable
private fun ForwardSummaryTableCard(res: ForwardTestResult) {
    val lab = LocalLabColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Runners & Overall Summary (${res.startDate} → ${res.endDate} IST)",
                style = MaterialTheme.typography.titleSmall,
                color = lab.accentCyan
            )
            res.combinedMetrics?.let { cm ->
                ForwardSummaryRow(
                    name = "OVERALL (${res.mode})",
                    sub = "${res.strategies.size} strategies • ${res.combinedMonths.sumOf { it.days.size }} active days",
                    metrics = cm,
                    worstDay = res.combinedMonths.maxOfOrNull { it.maxDayLoss } ?: 0.0,
                    highlight = true
                )
            }
            res.strategies.forEach { s ->
                ForwardSummaryRow(
                    name = "${s.id} (${s.params.step}m)",
                    sub = "${"%02d:00–%02d:00 IST".format(s.params.startHour, s.params.endHour)} • ${s.params.mode} • ${s.params.rr}R",
                    metrics = s.metrics,
                    worstDay = s.months.maxOfOrNull { it.maxDayLoss } ?: 0.0,
                    highlight = false
                )
            }
        }
    }
}

@Composable
private fun ForwardSummaryRow(
    name: String,
    sub: String,
    metrics: NoWickPeriodMetrics,
    worstDay: Double,
    highlight: Boolean
) {
    val lab = LocalLabColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) lab.accentCyan.copy(alpha = 0.08f) else lab.panelBg,
        border = BorderStroke(1.dp, if (highlight) lab.accentCyan.copy(alpha = 0.45f) else lab.subtleBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = if (highlight) lab.accentCyan else lab.textPrimary)
                Text(
                    fmtUsd(metrics.net),
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = if (metrics.net >= 0) lab.bullish else lab.bearish
                )
            }
            Text(sub, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
            Text(
                "Trd ${fmtInt(metrics.trades)} (${"%.2f".format(metrics.averagePerActiveDay)}/d, max ${metrics.maxEntriesPerDay}/d) • WR ${fmtPct(metrics.winRate)} • PF ${fmtRatio(metrics.profitFactor)}",
                fontFamily = MonoFont,
                fontSize = 11.sp,
                color = lab.textPrimary
            )
            Text(
                "DD ${fmtUsd(metrics.brokerDrawdown, false)} • Cash ${fmtUsd(metrics.brokerNet)} • Worst day -${fmtUsd(worstDay, false)} • BE ${metrics.beCount} • ${metrics.losingStreak}L • Edge ${"%.0f".format(metrics.edge.score)}",
                fontFamily = MonoFont,
                fontSize = 11.sp,
                color = lab.textSecondary
            )
        }
    }
}

@Composable
private fun ForwardReportCard(
    title: String,
    subtitle: String,
    metrics: NoWickPeriodMetrics,
    months: List<ForwardCalendarMonth>,
    expandedMonthKey: String?,
    onToggleMonth: (String) -> Unit
) {
    val lab = LocalLabColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, if (metrics.net >= 0) lab.bullish.copy(alpha = 0.55f) else lab.bearish.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Text(subtitle, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                }
                Text(
                    fmtUsd(metrics.net),
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (metrics.net >= 0) lab.bullish else lab.bearish
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Trades / Day", "${fmtInt(metrics.trades)} (${"%.2f".format(metrics.averagePerActiveDay)}/d)", valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                KpiCard("Win Rate", fmtPct(metrics.winRate), valueColor = if (metrics.winRate >= 45) lab.bullish else lab.warningAmber, modifier = Modifier.weight(1f))
                KpiCard("PF", fmtRatio(metrics.profitFactor), valueColor = if (metrics.profitFactor >= 1.25) lab.bullish else lab.textPrimary, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("+Months", "${metrics.positiveMonths}/${metrics.completeMonths}", valueColor = lab.accentCyan, modifier = Modifier.weight(1f))
                KpiCard("Max DD", fmtUsd(metrics.brokerDrawdown, false), valueColor = lab.bearish, modifier = Modifier.weight(1f))
                KpiCard("BE / Streak", "${metrics.beCount} / ${metrics.losingStreak}L", valueColor = lab.textSecondary, modifier = Modifier.weight(1f))
            }
            val worstDay = months.maxOfOrNull { it.maxDayLoss } ?: 0.0
            val activeDays = months.sumOf { it.days.size }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Broker Cash", fmtUsd(metrics.brokerNet), valueColor = if (metrics.brokerNet >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                KpiCard("Max/d • Days", "${metrics.maxEntriesPerDay}/d • ${activeDays}d", valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                KpiCard("Worst Day • Edge", "-${fmtUsd(worstDay, false)} • ${"%.0f".format(metrics.edge.score)}", valueColor = lab.warningAmber, modifier = Modifier.weight(1f))
            }

            if (metrics.curve.size >= 2) {
                val strokeColor = if (metrics.net >= 0) lab.bullish else lab.bearish
                val curve = metrics.curve
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(lab.chartBg, RoundedCornerShape(8.dp))
                        .drawWithCache {
                            var minV = Double.POSITIVE_INFINITY
                            var maxV = Double.NEGATIVE_INFINITY
                            for (pt in curve) {
                                val v = pt.reportedEquity
                                if (v < minV) minV = v
                                if (v > maxV) maxV = v
                            }
                            val span = (maxV - minV).coerceAtLeast(1.0)
                            val path = Path()
                            val denom = (curve.size - 1).coerceAtLeast(1).toFloat()
                            for (idx in curve.indices) {
                                val x = (idx / denom) * size.width
                                val y = size.height - ((curve[idx].reportedEquity - minV) / span).toFloat() * (size.height - 10f) - 5f
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            onDrawBehind {
                                drawPath(path, color = strokeColor, style = Stroke(width = 2.4f))
                            }
                        }
                )
            }

            // Detailed Monthly + Daily Calendar Stats
            Text("Calendar Stats (${months.size} months • tap a month for daily breakdown)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
            if (months.isEmpty()) {
                Text("No closed trades in this forward-test window.", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    months.forEach { mo ->
                        val mKey = "$title|${mo.ym}"
                        val isExp = expandedMonthKey == mKey
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (mo.netPnl >= 0) lab.bullish.copy(alpha = 0.08f) else lab.bearish.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, if (mo.netPnl >= 0) lab.bullish.copy(alpha = 0.3f) else lab.bearish.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth().clickable { onToggleMonth(mKey) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${mo.ym}  (${mo.wins}W / ${mo.losses}L / ${mo.beCount}BE • ${fmtPct(mo.winRate)})",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        fmtUsd(mo.netPnl),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (mo.netPnl >= 0) lab.bullish else lab.bearish
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${mo.trades} trades • Worst day -${fmtUsd(mo.maxDayLoss, false)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    Text(
                                        if (isExp) "Hide days ▲" else "${mo.days.size} active days ▼",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.accentCyan
                                    )
                                }
                                AnimatedVisibility(visible = isExp) {
                                    Column(
                                        modifier = Modifier.padding(top = 4.dp).background(lab.chartBg.copy(alpha = 0.65f), RoundedCornerShape(5.dp)).padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        mo.days.forEach { d ->
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    "${d.date} • ${d.trades}t (${d.wins}W/${d.losses}L/${d.beCount}BE)",
                                                    fontFamily = MonoFont,
                                                    fontSize = 11.sp,
                                                    color = lab.textSecondary
                                                )
                                                Text(
                                                    fmtUsd(d.netPnl),
                                                    fontFamily = MonoFont,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (d.netPnl >= 0) lab.bullish else lab.bearish
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixNumField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    var draft by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (draft != value && (draft.isEmpty() || draft.toDoubleOrNull() == null || draft.toDoubleOrNull() != value.toDoubleOrNull())) {
            draft = value
        }
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { next ->
            draft = next
            onValueChange(next)
        },
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetDetailCard(
    title: String,
    subtitle: String,
    metrics: NoWickPeriodMetrics,
    presetParams: List<NoWickPresetParams> = emptyList(),
    trainMetrics: NoWickPeriodMetrics? = null,
    holdoutMetrics: NoWickPeriodMetrics? = null,
    curveMode: String,
    onChangeCurveMode: (String) -> Unit,
    onApplyToChart: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onOpenPine: (() -> Unit)?
) {
    val lab = LocalLabColors.current
    var showBreakdown by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = lab.accentCyan)
            Text(subtitle, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)

            // --- Train / Forward-Test two-column summary (combined presets only) ---
            if (trainMetrics != null || holdoutMetrics != null) {
                val hm = holdoutMetrics
                val tm = trainMetrics
                val holdoutPositive = (hm?.net ?: 0.0) >= 0
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = lab.panelBg,
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Training 4Y", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textSecondary)
                            Text(
                                if (tm != null) fmtUsd(tm.net) else fmtUsd(metrics.net),
                                fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if ((tm?.net ?: metrics.net) >= 0) lab.bullish else lab.bearish
                            )
                            Text(if (tm != null) "${tm.positiveMonths}/${tm.completeMonths} +mo" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            Text(if (tm != null) "WR ${fmtPct(tm.winRate)} • PF ${fmtRatio(tm.profitFactor)}" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            Text(if (tm != null) "DD ${fmtUsd(tm.brokerDrawdown, false)} • ${tm.losingStreak}L" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = if (holdoutPositive) lab.bullish.copy(alpha = 0.1f) else lab.bearish.copy(alpha = 0.1f),
                        border = BorderStroke(1.5.dp, if (holdoutPositive) lab.bullish.copy(alpha = 0.6f) else lab.bearish.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Forward Test 1Y",
                                    fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (holdoutPositive) lab.bullish else lab.bearish
                                )
                                Text(if (holdoutPositive) "✓ PASS" else "✗ FAIL", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (holdoutPositive) lab.bullish else lab.bearish)
                            }
                            Text(
                                if (hm != null) fmtUsd(hm.net) else "—",
                                fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (holdoutPositive) lab.bullish else lab.bearish
                            )
                            Text(if (hm != null) "${hm.positiveMonths}/${hm.completeMonths} +mo" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            Text(if (hm != null) "WR ${fmtPct(hm.winRate)} • PF ${fmtRatio(hm.profitFactor)}" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            Text(if (hm != null) "DD ${fmtUsd(hm.brokerDrawdown, false)} • ${hm.losingStreak}L" else "", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        }
                    }
                }
                HorizontalDivider(color = lab.subtleBorder)
                Text("Full 5Y Combined Stats", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, fontWeight = FontWeight.SemiBold)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Net P&L", fmtUsd(metrics.net), valueColor = if (metrics.net >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                KpiCard("Broker DD", fmtUsd(metrics.brokerDrawdown, false), valueColor = lab.warningAmber, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Journal Edge", "${"%.0f".format(metrics.edge.score)} / 100", valueColor = lab.accentCyan, modifier = Modifier.weight(1f))
                KpiCard("WR / PF", "${fmtPct(metrics.winRate, 1)} • ${fmtRatio(metrics.profitFactor)}", valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Trades / Day", "${fmtInt(metrics.trades)} (${"%.2f".format(metrics.averagePerActiveDay)}/d)", valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                KpiCard("+Months / Streak", "${metrics.positiveMonths}/${metrics.completeMonths} +mo • ${metrics.losingStreak}L", valueColor = lab.bullish, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("BE Excluded", "${fmtInt(metrics.beCount)} (max ${metrics.maxEntriesPerDay}/d)", valueColor = lab.textSecondary, modifier = Modifier.weight(1f))
                KpiCard("Broker Cash", fmtUsd(metrics.brokerNet), valueColor = if (metrics.brokerNet >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
            }

            if (presetParams.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = lab.panelBg,
                    border = BorderStroke(1.dp, lab.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (presetParams.size > 1) "Constituent Preset Specs (${presetParams.size})" else "Preset Specifications",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.accentCyan
                        )
                        presetParams.forEachIndexed { idx, p ->
                            if (idx > 0) HorizontalDivider(color = lab.subtleBorder)
                            Text(
                                "${p.id} • TF ${p.step}m • RR ${p.rr}R • SL ${p.stopAtr} ATR (len ${p.atrLen}) • BE ${if (p.beR > 0) "${p.beR}R" else "Off"}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textPrimary
                            )
                            Text(
                                "IST ${"%02d:00–%02d:00".format(p.startHour, p.endHour)} • ${p.mode} (${p.cap}/d) • ${p.filter} • EMA ${p.directionEma}/${p.fastEma}/${p.slowEma}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                            Text(
                                "Levels=${p.levels} • Wick=${p.wickTicks}t • Days=${p.days} • LvlOnly=${if (p.levelsOnly) "Y" else "N"} • PriceSide=${if (p.priceSide) "Y" else "N"}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                        }
                    }
                }
            }

            // Curve Switcher + Equity/DD Canvas + 6-Axis Edge Radar
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectablePill("BE-neutral P&L", curveMode == "pnl", onClick = { onChangeCurveMode("pnl") })
                SelectablePill("Broker cash", curveMode == "brokerPnl", onClick = { onChangeCurveMode("brokerPnl") })
                SelectablePill("Drawdown", curveMode == "drawdown", accentColor = lab.bearish, onClick = { onChangeCurveMode("drawdown") })
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MatrixCurveCanvas(
                    curve = metrics.curve,
                    mode = curveMode,
                    modifier = Modifier.weight(1.2f).height(150.dp)
                )
                EdgeRadarCanvas(
                    edge = metrics.edge,
                    modifier = Modifier.weight(1f).height(150.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApplyToChart,
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.45f).testTag("apply_preset_to_chart_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Apply to Chart", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onSaveToLibrary,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Save", fontSize = 11.sp, maxLines = 1, softWrap = false)
                }
                if (onOpenPine != null) {
                    OutlinedButton(
                        onClick = onOpenPine,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Pine", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().clickable { showBreakdown = !showBreakdown },
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Monthly (${metrics.monthlyRows.size}m) & Hourly IST Breakdown", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                Text(if (showBreakdown) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
            }
            AnimatedVisibility(visible = showBreakdown) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    metrics.monthlyRows.takeLast(12).forEach { mr ->
                        MetricKeyValueRow("${mr.month} (${mr.trades}t)", fmtUsd(mr.pnl))
                    }
                    if (metrics.hourlyRows.isNotEmpty()) {
                        HorizontalDivider(color = lab.subtleBorder)
                        metrics.hourlyRows.forEach { hr ->
                            MetricKeyValueRow("%02d:00 IST (${hr.trades}t)".format(hr.hourIst), fmtUsd(hr.net))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixCurveCanvas(curve: List<EquityPoint>, mode: String, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    val col = if (mode == "drawdown") lab.bearish else lab.bullish
    Spacer(
        modifier = modifier
            .background(lab.chartBg, RoundedCornerShape(8.dp))
            .drawWithCache {
                if (curve.size < 2) {
                    onDrawBehind { }
                } else {
                    var minV = Double.POSITIVE_INFINITY
                    var maxV = Double.NEGATIVE_INFINITY
                    for (pt in curve) {
                        val v = when (mode) {
                            "brokerPnl" -> pt.brokerEquity
                            "drawdown" -> -pt.drawdown
                            else -> pt.reportedEquity
                        }
                        if (v < minV) minV = v
                        if (v > maxV) maxV = v
                    }
                    val span = (maxV - minV).coerceAtLeast(1.0)
                    val path = Path()
                    val denom = (curve.size - 1).coerceAtLeast(1).toFloat()
                    for (idx in curve.indices) {
                        val pt = curve[idx]
                        val v = when (mode) {
                            "brokerPnl" -> pt.brokerEquity
                            "drawdown" -> -pt.drawdown
                            else -> pt.reportedEquity
                        }
                        val x = (idx / denom) * size.width
                        val y = size.height - (((v - minV) / span) * (size.height - 16f) + 8f).toFloat()
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    onDrawBehind {
                        drawPath(path, color = col, style = Stroke(width = 2.2f))
                    }
                }
            }
    )
}

@Composable
private fun EdgeRadarCanvas(edge: JournalEdgeScore, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    Canvas(modifier = modifier.background(lab.chartBg, RoundedCornerShape(8.dp))) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = (minOf(size.width, size.height) * 0.34f)
        val keys = listOf("WR", "PF", "R/R", "DD", "Rec", "Cons")
        val vals = listOf(
            edge.components.winRate,
            edge.components.profitFactor,
            edge.components.avgWinLoss,
            edge.components.drawdown,
            edge.components.recovery,
            edge.components.consistency
        )

        for (ring in 1..4) {
            val rr = r * (ring / 4f)
            val p = Path()
            for (i in keys.indices) {
                val a = -Math.PI / 2.0 + i * 2.0 * Math.PI / keys.size
                val x = cx + (cos(a) * rr).toFloat()
                val y = cy + (sin(a) * rr).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = lab.subtleBorder, style = Stroke(width = 1f))
        }

        val area = Path()
        for (i in keys.indices) {
            val a = -Math.PI / 2.0 + i * 2.0 * Math.PI / keys.size
            val frac = (vals[i] / 100.0).coerceIn(0.05, 1.0)
            val x = cx + (cos(a) * r * frac).toFloat()
            val y = cy + (sin(a) * r * frac).toFloat()
            if (i == 0) area.moveTo(x, y) else area.lineTo(x, y)
        }
        area.close()
        drawPath(area, color = lab.bullish.copy(alpha = 0.28f))
        drawPath(area, color = lab.bullish, style = Stroke(width = 2f))

        val tp = Paint().apply {
            isAntiAlias = true
            color = lab.textSecondary.toArgb()
            textSize = 9.sp.toPx()
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
        for (i in keys.indices) {
            val a = -Math.PI / 2.0 + i * 2.0 * Math.PI / keys.size
            val lx = cx + (cos(a) * (r + 14.dp.toPx())).toFloat()
            val ly = cy + (sin(a) * (r + 14.dp.toPx())).toFloat() + 3.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText(keys[i], lx, ly, tp)
        }
    }
}

@Composable
private fun MatrixMiniSparkline(
    curve: List<EquityPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (curve.size < 2 || size.width <= 2f || size.height <= 2f) return@Canvas
        val minV = curve.minOf { it.reportedEquity }
        val maxV = curve.maxOf { it.reportedEquity }
        val span = (maxV - minV).coerceAtLeast(1e-6)
        val linePath = Path()
        val fillPath = Path()
        curve.forEachIndexed { idx, pt ->
            val x = (idx.toFloat() / (curve.size - 1).coerceAtLeast(1)) * size.width
            val y = size.height - ((pt.reportedEquity - minV) / span).toFloat() * (size.height - 4f) - 2f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(path = linePath, color = lineColor, style = Stroke(width = 2.2f))
    }
}

@Composable
private fun EmaSweepMatrixTab(
    state: LabUiState,
    onUpdateConfig: ((com.btcusdt.lab.model.SweepMatrixConfig) -> com.btcusdt.lab.model.SweepMatrixConfig) -> Unit,
    onResetConfig: () -> Unit,
    onRunSweep: () -> Unit,
    onCancelSweep: () -> Unit,
    onApplyCandidate: (com.btcusdt.lab.model.SweepCandidateResult, Boolean) -> Unit,
    showConfigOverride: Boolean? = null
) {
    val lab = LocalLabColors.current
    val cfg = state.sweepMatrixConfig
    var showCfg by rememberSaveable { mutableStateOf(true) }
    val effectiveShowCfg = showConfigOverride ?: showCfg
    var sortKey by remember { mutableStateOf("VAL_PF") }
    var minPfFilter by remember { mutableStateOf(0.0) }
    val theoretical = remember(cfg) { cfg.theoreticalCombinations() }
    val displayResults = remember(state.sweepMatrixResults, sortKey, minPfFilter) {
        val base = state.sweepMatrixResults.filter { it.all.pf >= minPfFilter }
        when (sortKey) {
            "NET" -> base.sortedByDescending { it.all.pnl }
            "ALL_PF" -> base.sortedByDescending { it.all.pf }
            "DD" -> base.sortedBy { it.all.dd }
            "WR" -> base.sortedByDescending { it.all.winRate }
            else -> base
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DisclaimerBanner(
                text = "EMA Sweep Trail: Price < EMA = Sell only (vice versa Buy). Sweep prev High/Low & close inside -> Stop entry at trigger Low/High -> Opposite sweep always moves SL."
            )
        }
        if (effectiveShowCfg) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showCfg = !showCfg },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("EMA Sweep Trail Matrix", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text(
                                    "${fmtInt(theoretical.toInt())} combos (sampling ${cfg.budget}) • Comm ${cfg.commissionPercent}% • Spread ${cfg.spreadPoints.toInt()}pt",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                            }
                            Text(if (effectiveShowCfg) "Hide ▲" else "Edit ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        if (effectiveShowCfg) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("Timeframes (m)", cfg.timeframesRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(timeframesRange = v) } }
                            MatrixNumField("EMA Lengths", cfg.emaRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(emaRange = v) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("RR TP (0=Trail)", cfg.rrRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(rrRange = v) } }
                            MatrixNumField("SL Buffer Pts", cfg.bufferRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(bufferRange = v) } }
                            MatrixNumField("BE R (0=Off)", cfg.beRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(beRange = v) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("Dir (BOTH/BUY/SELL)", cfg.directionsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(directionsRange = v) } }
                            MatrixNumField("Trail (ALWAYS/TIGHTEN)", cfg.trailModesRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(trailModesRange = v) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("IST Sessions", cfg.sessionWindowsRange, Modifier.weight(1.3f)) { v -> onUpdateConfig { it.copy(sessionWindowsRange = v) } }
                            MatrixNumField("Weekdays", cfg.weekdaysOnlyRange, Modifier.weight(0.7f)) { v -> onUpdateConfig { it.copy(weekdaysOnlyRange = v) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("Daily Cap", cfg.dailyCapRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(dailyCapRange = v) } }
                            MatrixNumField("Pend Exp Bars", cfg.pendExpiryBarsRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(pendExpiryBarsRange = v) } }
                            MatrixNumField("Budget", cfg.budget.toString(), Modifier.weight(0.8f)) { v -> v.toIntOrNull()?.let { b -> onUpdateConfig { it.copy(budget = b.coerceIn(1, 1000)) } } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("Min SL ATR", cfg.minRiskAtrRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(minRiskAtrRange = v) } }
                            MatrixNumField("Max SL ATR", cfg.maxRiskAtrRange, Modifier.weight(1f)) { v -> onUpdateConfig { it.copy(maxRiskAtrRange = v) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MatrixNumField("Risk $", cfg.riskUsdt.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { r -> onUpdateConfig { it.copy(riskUsdt = r.coerceAtLeast(1.0)) } } }
                            MatrixNumField("Comm %/side", cfg.commissionPercent.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { c -> onUpdateConfig { it.copy(commissionPercent = c.coerceAtLeast(0.0)) } } }
                            MatrixNumField("Spread Pts", cfg.spreadPoints.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { sp -> onUpdateConfig { it.copy(spreadPoints = sp.coerceAtLeast(0.0)) } } }
                        }
                    }
                    if (state.isRunningSweepMatrix) {
                        LinearProgressIndicator(progress = { state.sweepMatrixProgress }, modifier = Modifier.fillMaxWidth())
                        Text(state.sweepMatrixStatus, fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    } else if (state.sweepMatrixStatus.isNotBlank()) {
                        Text(state.sweepMatrixStatus, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.isRunningSweepMatrix) {
                            Button(onClick = onCancelSweep, colors = ButtonDefaults.buttonColors(containerColor = lab.bearish), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop Sweep", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(onClick = onRunSweep, colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run EMA Sweep Matrix", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        OutlinedButton(onClick = onResetConfig) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        }
        if (state.sweepMatrixResults.isNotEmpty()) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("VAL_PF" to "Val PF", "NET" to "Net P&L", "ALL_PF" to "All PF", "DD" to "Lowest DD", "WR" to "Win Rate").forEach { (k, lbl) ->
                        SelectablePill(label = lbl, selected = sortKey == k, onClick = { sortKey = k })
                    }
                    SelectablePill(label = "PF>=1.1", selected = minPfFilter == 1.1, onClick = { minPfFilter = if (minPfFilter == 1.1) 0.0 else 1.1 }, accentColor = lab.bullish)
                }
            }
        }
        items(displayResults, key = { "sw_${it.rank}_${it.name}" }) { cand ->
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("#${cand.rank}  ${cand.name}", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                        Text(
                            fmtUsd(cand.all.pnl),
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (cand.all.pnl >= 0) lab.bullish else lab.bearish
                        )
                    }
                    Text(
                        "PF ${fmtRatio(cand.all.pf)} • WR ${fmtPct(cand.all.winRate, 1)} • DD ${fmtUsd(cand.all.dd, false)} • Trd ${cand.all.trades}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    Text(
                        "Train ${fmtUsd(cand.train.pnl)}  |  Val ${fmtUsd(cand.validation.pnl)}  |  Hold ${fmtUsd(cand.holdout.pnl)}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApplyCandidate(cand, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Apply to Chart", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        OutlinedButton(
                            onClick = { onApplyCandidate(cand, false) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Strategy Perf", fontSize = 11.sp, color = lab.tokyoPurple) }
                    }
                }
            }
        }
    }
}
