package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.HourBucketsEngine
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.SavedPineScript
import com.btcusdt.lab.model.TimezoneMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import com.btcusdt.lab.model.CarryPolicy
import com.btcusdt.lab.model.FourZoneConfig
import com.btcusdt.lab.model.LayerVisibility
import com.btcusdt.lab.model.PositionOutcome
import com.btcusdt.lab.model.StrategyPresetTemplate
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.EquityDrawdownChart
import com.btcusdt.lab.ui.components.KpiCard
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.PineCodePreviewCardContent
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtRatio
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

private enum class TesterTab(val title: String) {
    OVERVIEW("Overview"),
    PERFORMANCE("Performance"),
    ZONES("Zones"),
    HOUR_BUCKETS("Hour Buckets"),
    CALENDAR("Calendar"),
    TRADES("Trades"),
    PINE_EDITOR("Pine Editor")
}

@Composable
fun StrategyTesterScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onToggleZone: (String) -> Unit,
    onSetZones: (Set<String>) -> Unit,
    onFocusTrade: (AccountedPosition) -> Unit,
    onFitAllTrades: () -> Unit = {},
    onExportCsv: () -> Unit,
    onSelectTemplate: (StrategyPresetTemplate) -> Unit,
    onUpdatePineCode: (String) -> Unit,
    onRestorePineCode: () -> Unit,
    onUpdateConfig: ((FourZoneConfig) -> FourZoneConfig) -> Unit,
    onRunStrategy: () -> Unit,
    onRunMultiple: (List<StrategyPresetTemplate>) -> Unit = {},
    onApplyPreset: (StrategyPresetTemplate) -> Unit = {},
    onCancelRun: () -> Unit,
    onToggleTimezone: () -> Unit,
    onOpenPineViewer: (String?) -> Unit,
    onUpdateLayers: ((LayerVisibility) -> LayerVisibility) -> Unit,
    onTogglePineTsVm: (Boolean) -> Unit = {},
    onToggleBarMagnifier: (Boolean) -> Unit = {},
    onUpdatePineInput: (String, String) -> Unit = { _, _ -> },
    onApplyDynamicInputs: () -> Unit = {},
    onSetHourBucketSize: (Int) -> Unit = {},
    onToggleHourBucketExcluded: (Int, Int) -> Unit = { _, _ -> },
    onResetHourExclusions: () -> Unit = {},
    onSelectCustomScript: (SavedPineScript) -> Unit = {},
    onAddCustomScript: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteCustomScript: (String) -> Unit = {},
    onSelectScriptDropdown: (String) -> Unit = {},
    onPushToAutoTrader: (riskUsd: Double, dryRun: Boolean, armed: Boolean) -> Unit = { _, _, _ -> },
    onSelectSymbol: (MarketSymbol) -> Unit = {},
    onGeneratePineWithAi: (String) -> Unit = {}
) {
    val lab = LocalLabColors.current
    val pagerState = rememberPagerState(initialPage = TesterTab.OVERVIEW.ordinal) { TesterTab.entries.size }
    val pagerScope = rememberCoroutineScope()
    val activeTab = TesterTab.entries[pagerState.currentPage]
    var showScriptMenu by remember { mutableStateOf(false) }
    var showSymbolMenu by remember { mutableStateOf(false) }
    var showPushDialog by remember { mutableStateOf(false) }
    var pushRiskText by remember { mutableStateOf("10") }
    var pushDryRun by remember { mutableStateOf(true) }

    if (showPushDialog) {
        val activeZonesText = state.includedZones.sorted().joinToString(", ").ifBlank { "None" }
        AlertDialog(
            onDismissRequest = { showPushDialog = false },
            containerColor = lab.panelElevated,
            title = { Text("Push to Mac Auto-Trader", color = lab.accentCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Strategy: ${state.activeRunLabel}\nZones: $activeZonesText\nExcluded Hours: ${state.excludedHours.size} (${state.timezoneMode.name})",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textPrimary
                    )
                    OutlinedTextField(
                        value = pushRiskText,
                        onValueChange = { pushRiskText = it },
                        label = { Text("Risk per Trade ($)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dry-Run Mode", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, fontWeight = FontWeight.Bold)
                            Text(if (pushDryRun) "Paper alerts only (recommended)" else "LIVE MT5 orders!", fontSize = 10.sp, color = if (pushDryRun) lab.warningAmber else lab.bearish)
                        }
                        Switch(checked = pushDryRun, onCheckedChange = { pushDryRun = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val r = pushRiskText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 10.0
                        showPushDialog = false
                        onPushToAutoTrader(r, pushDryRun, true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pushDryRun) lab.warningAmber else lab.bullish,
                        contentColor = Color.Black
                    )
                ) { Text(if (pushDryRun) "Push Dry-Run" else "Push & Arm LIVE", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPushDialog = false }) { Text("Cancel", color = lab.textSecondary) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        // Header with Live Script Switcher Dropdown
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                Box(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showScriptMenu = true }
                            .padding(vertical = 2.dp)
                            .testTag("strategy_script_dropdown_trigger")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Strategy Tester", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                            if (state.wsConnected) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = lab.bullish.copy(alpha = 0.18f),
                                    border = BorderStroke(0.5.dp, lab.bullish.copy(alpha = 0.65f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(lab.bullish))
                                        Text("LIVE", fontFamily = MonoFont, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = lab.bullish)
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                state.activeRunLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.accentCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Choose script",
                                tint = lab.accentCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showScriptMenu,
                        onDismissRequest = { showScriptMenu = false },
                        containerColor = lab.panelElevated
                    ) {
                        val activeStratCount = state.chartScripts.count { it.kind == "strategy" && it.visible }
                        Text(
                            "Tap name: Individual • ☑: Combine ($activeStratCount active)",
                            fontFamily = MonoFont,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = lab.accentCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        HorizontalDivider(color = lab.subtleBorder)
                        Text(
                            "Built-in Strategies",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = lab.textMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        StrategyPresetTemplate.entries.forEach { tmpl ->
                            val isCombinedChecked = state.chartScripts.any { it.id == "tpl_${tmpl.id}" && it.visible }
                            val isCur = isCombinedChecked || (!state.isCustomMatrixApplied && state.activeCustomScriptId == null && state.selectedTemplate == tmpl && activeStratCount <= 1)
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tmpl.title, color = if (isCur) lab.accentCyan else lab.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text(tmpl.subtitle, color = lab.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Checkbox(
                                            checked = isCur,
                                            onCheckedChange = { onSelectScriptDropdown("toggle:tpl:${tmpl.id}") },
                                            colors = CheckboxDefaults.colors(checkedColor = lab.accentCyan, checkmarkColor = Color.Black),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    showScriptMenu = false
                                    onSelectScriptDropdown("tpl:${tmpl.id}")
                                }
                            )
                        }
                        val bundledTemplatePaths = StrategyPresetTemplate.entries.map { it.assetFile }.toSet()
                        val extraBundled = state.pineAssets.filter { it.assetPath !in bundledTemplatePaths }
                        if (extraBundled.isNotEmpty()) {
                            HorizontalDivider(color = lab.subtleBorder)
                            Text(
                                "Bundled .pine Scripts",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.textMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            extraBundled.forEach { asset ->
                                val isCurAsset = state.chartScripts.any { it.id == "asset_${asset.fileName}" && it.visible }
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(asset.title, color = if (isCurAsset) lab.accentCyan else lab.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${asset.fileName} • ${asset.version} • ${asset.lineCount} lines", color = lab.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    },
                                    onClick = {
                                        showScriptMenu = false
                                        onSelectScriptDropdown("asset:${asset.fileName}")
                                    }
                                )
                            }
                        }
                        val attachedMatrix = state.chartScripts.filter { it.kind == "strategy" && it.template == null }
                        if (attachedMatrix.isNotEmpty() || state.customPineScripts.isNotEmpty()) {
                            HorizontalDivider(color = lab.subtleBorder)
                            Text(
                                "Applied & Saved Scripts",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.textMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            attachedMatrix.forEach { cs ->
                                val isCur = cs.visible
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cs.name, color = if (isCur) lab.bullish else lab.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                val subStats = cs.stats?.let { "${fmtUsd(it.reportedNet)} • ${it.closedPositions} trd" } ?: cs.subtitle
                                                Text(subStats, color = lab.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Checkbox(
                                                checked = isCur,
                                                onCheckedChange = { onSelectScriptDropdown("toggle:chart:${cs.id}") },
                                                colors = CheckboxDefaults.colors(checkedColor = lab.bullish, checkmarkColor = Color.Black),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        showScriptMenu = false
                                        onSelectScriptDropdown("chart:${cs.id}")
                                    }
                                )
                            }
                            state.customPineScripts.filter { saved ->
                                attachedMatrix.none { it.customScriptId == saved.id || it.name == saved.name }
                            }.forEach { saved ->
                                val isCur = state.activeCustomScriptId == saved.id || state.activeRunLabel == saved.name
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(saved.name, color = if (isCur) lab.bullish else lab.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(saved.subtitle, color = lab.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Checkbox(
                                                checked = isCur,
                                                onCheckedChange = { onSelectScriptDropdown("toggle:custom:${saved.id}") },
                                                colors = CheckboxDefaults.colors(checkedColor = lab.bullish, checkmarkColor = Color.Black),
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        showScriptMenu = false
                                        onSelectScriptDropdown("custom:${saved.id}")
                                    }
                                )
                            }
                        }
                    }
                }
                Box {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = lab.accentCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable { showSymbolMenu = true }
                            .testTag("strategy_symbol_dropdown")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                        ) {
                            Text(
                                if (state.activeSymbol == MarketSymbol.XAUUSD) "XAU" else "BTC",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.accentCyan
                            )
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Switch symbol",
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
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = lab.bullish.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clickable { showPushDialog = true }
                        .testTag("push_to_live_button")
                ) {
                    Text(
                        "Push Live",
                        fontFamily = MonoFont,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.bullish,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                IconButton(
                    onClick = onExportCsv,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("export_trades_csv_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export Trades CSV", tint = lab.accentCyan)
                }
            }
        }

        // Sub-tabs
        ScrollableTabRow(
            selectedTabIndex = activeTab.ordinal,
            containerColor = lab.panelBg,
            contentColor = lab.accentCyan,
            edgePadding = 12.dp
        ) {
            TesterTab.entries.forEach { tab ->
                Tab(
                    selected = activeTab == tab,
                    onClick = { pagerScope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                    modifier = Modifier.testTag("tester_tab_${tab.name.lowercase()}"),
                    text = {
                        Text(
                            tab.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (activeTab == tab) lab.accentCyan else lab.textSecondary
                        )
                    }
                )
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            when (TesterTab.entries[page]) {
                TesterTab.OVERVIEW -> OverviewTab(state, onToggleZone, onSetZones)
                TesterTab.PERFORMANCE -> PerformanceTab(state, onFocusTrade)
                TesterTab.ZONES -> ZonesTab(state, onToggleZone)
                TesterTab.HOUR_BUCKETS -> HourBucketsTab(
                    state = state,
                    onToggleTimezone = onToggleTimezone,
                    onSetBucketSize = onSetHourBucketSize,
                    onToggleExcluded = onToggleHourBucketExcluded,
                    onResetExclusions = onResetHourExclusions
                )
                TesterTab.CALENDAR -> CalendarMatrixTab(state)
                TesterTab.TRADES -> TradesTab(state, onFocusTrade, onFitAllTrades, onExportCsv, onToggleTimezone)
                TesterTab.PINE_EDITOR -> PineEditorTab(
                    state = state,
                    onSelectTemplate = onSelectTemplate,
                    onUpdatePineCode = onUpdatePineCode,
                    onRestorePineCode = onRestorePineCode,
                    onUpdateConfig = onUpdateConfig,
                    onRunStrategy = onRunStrategy,
                    onRunMultiple = onRunMultiple,
                    onApplyPreset = onApplyPreset,
                    onCancelRun = onCancelRun,
                    onOpenPineViewer = onOpenPineViewer,
                    onUpdateLayers = onUpdateLayers,
                    onTogglePineTsVm = onTogglePineTsVm,
                    onToggleBarMagnifier = onToggleBarMagnifier,
                    onUpdatePineInput = onUpdatePineInput,
                    onApplyDynamicInputs = onApplyDynamicInputs,
                    onSelectCustomScript = onSelectCustomScript,
                    onAddCustomScript = onAddCustomScript,
                    onDeleteCustomScript = onDeleteCustomScript,
                    onGeneratePineWithAi = onGeneratePineWithAi
                )
            }
        }
    }
}

@Composable
private fun OverviewTab(
    state: LabUiState,
    onToggleZone: (String) -> Unit,
    onSetZones: (Set<String>) -> Unit
) {
    val lab = LocalLabColors.current
    val stats = state.stats ?: return

    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DisclaimerBanner(
                text = "Reporting convention: BE portions = $0, partial TP+BE = 1 win, WR excludes pure BE & timed exits (${stats.wins}/${stats.decisiveCount}). Broker Cash Net shown separately. Independent engine — not TradingView-verified."
            )
        }

        // Feature #8: Rolling 30D / 90D Edge Decay Early-Warning Badge
        if (state.allPositions.isNotEmpty()) {
            item {
                val edgeReport = remember(state.allPositions, state.includedZones, state.activeRunLabel) {
                    TradeAccounting.computeEdgeDecayReport(
                        strategyName = state.activeRunLabel,
                        positions = state.allPositions,
                        includedZones = state.includedZones
                    )
                }
                var expandEdge by remember { mutableStateOf(false) }
                val edgeCol = when (edgeReport.status) {
                    com.btcusdt.lab.model.EdgeHealthStatus.HEALTHY -> lab.bullish
                    com.btcusdt.lab.model.EdgeHealthStatus.WATCH -> lab.warningAmber
                    com.btcusdt.lab.model.EdgeHealthStatus.DECAY_WARNING -> lab.bearish
                    com.btcusdt.lab.model.EdgeHealthStatus.INSUFFICIENT_DATA -> lab.textSecondary
                }
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, edgeCol.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { expandEdge = !expandEdge },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Edge Health: ${edgeReport.summary}",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = edgeCol,
                                modifier = Modifier.weight(1f)
                            )
                            Text(if (expandEdge) "Hide" else "30D/90D", fontSize = 10.sp, color = lab.accentCyan)
                        }
                        if (expandEdge) {
                            MetricKeyValueRow("30D (${edgeReport.rolling30dTrades}T)", "WR ${fmtPct(edgeReport.rolling30dWr)} • PF ${fmtRatio(edgeReport.rolling30dPf)}")
                            MetricKeyValueRow("90D (${edgeReport.rolling90dTrades}T)", "WR ${fmtPct(edgeReport.rolling90dWr)} • PF ${fmtRatio(edgeReport.rolling90dPf)} (${edgeReport.pfPercentile90d.toInt()}th pct)")
                            MetricKeyValueRow("5Y Baseline", "WR ${fmtPct(edgeReport.baseline5yWr)} • PF ${fmtRatio(edgeReport.baseline5yPf)}")
                        }
                    }
                }
            }
        }

        // Feature #8: Rolling 30D / 90D Edge Decay Early-Warning Badge
        if (state.allPositions.isNotEmpty()) {
            item {
                val edge = remember(state.allPositions, state.includedZones, state.activeRunLabel) {
                    TradeAccounting.computeEdgeDecayReport(
                        strategyName = state.activeRunLabel.ifBlank { "Active Strategy" },
                        positions = state.allPositions,
                        includedZones = state.includedZones
                    )
                }
                var showEdgeTable by remember { mutableStateOf(false) }
                val edgeCol = when (edge.status) {
                    com.btcusdt.lab.model.EdgeHealthStatus.HEALTHY -> lab.bullish
                    com.btcusdt.lab.model.EdgeHealthStatus.WATCH -> lab.warningAmber
                    com.btcusdt.lab.model.EdgeHealthStatus.DECAY_WARNING -> lab.bearish
                    com.btcusdt.lab.model.EdgeHealthStatus.INSUFFICIENT_DATA -> lab.textSecondary
                }
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, edgeCol.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showEdgeTable = !showEdgeTable },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Edge Health: ${edge.summary}",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = edgeCol,
                                modifier = Modifier.weight(1f)
                            )
                            Text(if (showEdgeTable) "Hide" else "30D/90D", fontSize = 10.sp, color = lab.accentCyan)
                        }
                        if (showEdgeTable) {
                            MetricKeyValueRow("30D (${edge.rolling30dTrades}T)", "WR ${fmtPct(edge.rolling30dWr)} • PF ${fmtRatio(edge.rolling30dPf)}")
                            MetricKeyValueRow("90D (${edge.rolling90dTrades}T)", "WR ${fmtPct(edge.rolling90dWr)} • PF ${fmtRatio(edge.rolling90dPf)}")
                            MetricKeyValueRow("5Y Baseline", "WR ${fmtPct(edge.baseline5yWr)} • PF ${fmtRatio(edge.baseline5yPf)}")
                        }
                    }
                }
            }
        }

        if (state.isRunningStrategy) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                state.strategyRunMessage ?: "Running simulation...",
                                style = MaterialTheme.typography.labelMedium,
                                color = lab.accentCyan,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${(state.strategyRunProgress * 100).toInt()}%",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.accentCyan
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.strategyRunProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = lab.accentCyan
                        )
                    }
                }
            }
        }

        // Instant Zone A-D Inclusion Toggles (Tokyo-London Four-Zone & Fib only; Matrix/custom scripts run in strict full-script scope)
        item {
            if (!state.isCustomMatrixApplied && state.activeCustomScriptId == null) {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Zone Inclusion Scope", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "All",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.accentCyan,
                                    modifier = Modifier
                                        .clickable { onSetZones(setOf("A", "B", "C", "D")) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("zone_filter_all")
                                )
                                Text(
                                    "None",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary,
                                    modifier = Modifier
                                        .clickable { onSetZones(emptySet()) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("zone_filter_none")
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("A", "B", "C", "D").forEach { z ->
                                val isBuy = z == "A" || z == "B"
                                SelectablePill(
                                    label = "$z • ${if (isBuy) "Buy" else "Sell"}",
                                    selected = z in state.includedZones,
                                    accentColor = if (isBuy) lab.zoneBuyGreen else lab.zoneSellTeal,
                                    onClick = { onToggleZone(z) },
                                    tag = "zone_toggle_$z",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.panelElevated,
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Selected Script Scope",
                                fontSize = 10.sp,
                                color = lab.textMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                state.activeRunLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.accentCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "${stats.closedPositions} trades • 100%",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.bullish,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Headline KPI Grid (2 columns)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "Reporting Net P&L",
                        value = fmtUsd(stats.reportedNet),
                        subtitle = "Broker Cash: ${fmtUsd(stats.brokerNet)}",
                        valueColor = if (stats.reportedNet >= 0) lab.bullish else lab.bearish,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "TP/SL Win Rate",
                        value = fmtPct(stats.winRate),
                        subtitle = "${fmtInt(stats.wins)}/${fmtInt(stats.decisiveCount)} (${fmtInt(stats.excluded)} excl.)",
                        valueColor = lab.accentCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "Profit Factor",
                        value = fmtRatio(stats.profitFactor),
                        subtitle = "Expectancy ${fmtUsd(stats.expectancy)}/tr",
                        valueColor = if (stats.profitFactor >= 1.0) lab.bullish else lab.bearish,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Closed Max DD",
                        value = fmtUsd(-stats.closedDrawdown, signed = false),
                        subtitle = stats.brokerEngineDrawdown?.let { "Engine DD: ${fmtUsd(it, signed = false)}" } ?: "Close-to-close DD",
                        valueColor = lab.bearish,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "Closed Positions",
                        value = fmtInt(stats.closedPositions),
                        subtitle = "Open: ${stats.openPositions} • Fixed $100 risk",
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Decisive Streaks",
                        value = "+${stats.maxWinStreak} / -${stats.maxLossStreak}",
                        subtitle = "Payoff ${fmtRatio(stats.payoffRatio)}x • Sharpe ${fmtRatio(stats.tradeSharpe)}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Performance & Drawdown Curve
        item {
            EquityDrawdownChart(points = stats.equityCurve, showBrokerOverlay = true)
        }

        // #34 Live MT5 Equity & Balance Overlay Comparison
        if (state.mt5Snapshot.error == null && (state.mt5Snapshot.deals.isNotEmpty() || state.mt5Snapshot.account != null)) {
            item {
                val liveAcc = state.mt5Snapshot.account
                val liveDealsNet = remember(state.mt5Snapshot.deals) {
                    state.mt5Snapshot.deals.sumOf { it.profit + it.commission + it.swap }
                }
                val liveDealsCurve = remember(state.mt5Snapshot.deals) {
                    com.btcusdt.lab.engine.StrategyAnalyticsHelpers.buildLiveDealsEquityCurve(state.mt5Snapshot.deals)
                }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Live MT5 Equity Overlay", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                            liveAcc?.let { acc ->
                                Text(
                                    "Bal ${fmtUsd(acc.balance, false)} • Eq ${fmtUsd(acc.equity, false)}",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.textSecondary
                                )
                            }
                        }
                        MetricKeyValueRow(
                            "MT5 Realized (${state.mt5Snapshot.deals.size} deals)",
                            fmtUsd(liveDealsNet),
                            if (liveDealsNet >= 0) lab.bullish else lab.bearish
                        )
                        if (liveDealsCurve.size >= 2) {
                            EquityDrawdownChart(points = liveDealsCurve, showBrokerOverlay = false)
                        }
                    }
                }
            }
        }

        // Long / Short Summary
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Direction & Excursion Summary", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    MetricKeyValueRow(
                        "Longs (${fmtInt(stats.longTrades)})",
                        "${fmtUsd(stats.longNet)}  •  WR ${fmtPct(stats.longWinRate, 1)}",
                        if (stats.longNet >= 0) lab.bullish else lab.bearish
                    )
                    MetricKeyValueRow(
                        "Shorts (${fmtInt(stats.shortTrades)})",
                        "${fmtUsd(stats.shortNet)}  •  WR ${fmtPct(stats.shortWinRate, 1)}",
                        if (stats.shortNet >= 0) lab.bullish else lab.bearish
                    )
                    MetricKeyValueRow("Avg Win / Avg Loss", "${fmtUsd(stats.avgWin)} / -${fmtUsd(stats.avgLoss, false)}")
                    MetricKeyValueRow("Avg MFE / MAE", "${fmtUsd(stats.avgMfe, false)} / ${fmtUsd(stats.avgMae, false)}")
                    MetricKeyValueRow("Capture Efficiency / Avg Hold", "${fmtPct(stats.captureEfficiency, 1)}  •  ${"%.0f".format(stats.avgDurationMinutes)} min")
                }
            }
        }

        // Drawdown Depth, Duration & Recovery (8, 10, 11, 14)
        item {
            val adv = stats.advanced
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Drawdown Duration & Recovery", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    MetricKeyValueRow("Max DD Duration", fmtDurMs(adv.maxDdDurationMs), lab.bearish)
                    MetricKeyValueRow("Avg Recovery Time", fmtDurMs(adv.avgRecoveryMs), lab.accentCyan)
                    MetricKeyValueRow("Time in Drawdown", fmtPct(adv.timeInDrawdownPct, 1), lab.warningAmber)
                    MetricKeyValueRow("Longest Flat / Stagnation", "${adv.longestFlatDays} days", lab.textPrimary)
                }
            }
        }

        // Prop-Firm / FundingPips Compliance + Realtime Phase 1 & 2 Estimator (15, 16, 17, 19, 20)
        item {
            val adv = stats.advanced
            var phase1PctText by rememberSaveable { mutableStateOf("8") }
            var phase2PctText by rememberSaveable { mutableStateOf("5") }
            val p1Pct = phase1PctText.toDoubleOrNull()?.coerceIn(0.1, 100.0) ?: 8.0
            val p2Pct = phase2PctText.toDoubleOrNull()?.coerceIn(0.1, 100.0) ?: 5.0
            val capital = 100_000.0
            val firstMs = stats.equityCurve.firstOrNull()?.timeMs ?: 0L
            val lastMs = stats.equityCurve.lastOrNull()?.timeMs ?: 0L
            val spanDays = ((lastMs - firstMs).toDouble() / 86_400_000.0).coerceAtLeast(1.0)
            val dailyRate = stats.reportedNet / spanDays
            val estDays1 = if (dailyRate > 1e-6) (capital * (p1Pct / 100.0)) / dailyRate else Double.POSITIVE_INFINITY
            val estDays2 = if (dailyRate > 1e-6) (capital * (p2Pct / 100.0)) / dailyRate else Double.POSITIVE_INFINITY

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Prop-Firm Compliance (IST)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        Text("\$100K Acct", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textMuted)
                    }
                    MetricKeyValueRow(
                        "Worst Single Day",
                        "${fmtUsd(adv.worstDayPnl)} (${fmtPct(adv.worstDayPct, 2)})" + if (adv.worstDayDate.isNotBlank()) " • ${adv.worstDayDate}" else "",
                        lab.bearish
                    )
                    MetricKeyValueRow("Worst Intraday Floating Loss", fmtUsd(adv.worstIntradayFloat), lab.bearish)
                    MetricKeyValueRow(
                        "Best Day % of Total Profit",
                        fmtPct(adv.bestDayPctOfTotal, 1) + if (adv.bestDayPctOfTotal > 35.0) " (High)" else " (OK)",
                        if (adv.bestDayPctOfTotal > 35.0) lab.warningAmber else lab.bullish
                    )
                    HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 2.dp))
                    Text("Target Pass Estimator (Realtime)", style = MaterialTheme.typography.labelMedium, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = phase1PctText,
                                onValueChange = { phase1PctText = it },
                                label = { Text("Phase 1 Target %", fontSize = 10.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (estDays1.isFinite()) "~${"%.1f".format(estDays1)} days (${fmtUsd(capital * p1Pct / 100.0, false)})" else "N/A (net ≤ 0)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (estDays1.isFinite()) lab.bullish else lab.bearish
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = phase2PctText,
                                onValueChange = { phase2PctText = it },
                                label = { Text("Phase 2 Target %", fontSize = 10.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (estDays2.isFinite()) "~${"%.1f".format(estDays2)} days (${fmtUsd(capital * p2Pct / 100.0, false)})" else "N/A (net ≤ 0)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (estDays2.isFinite()) lab.accentCyan else lab.bearish
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformanceTab(state: LabUiState, onFocusTrade: (AccountedPosition) -> Unit = {}) {
    val lab = LocalLabColors.current
    val stats = state.stats ?: return
    var showDefinitions by remember { mutableStateOf(false) }
    var slHairR by remember { mutableStateOf(0.10) }
    var tpHairR by remember { mutableStateOf(0.15) }
    val hairStats = remember(state.allPositions, state.includedZones, state.hourlyCandles, slHairR, tpHairR) {
        TradeAccounting.computeHairMissStats(
            positions = state.allPositions,
            candles = state.hourlyCandles,
            includedZones = state.includedZones,
            slHairThresholdR = slHairR,
            tpHairThresholdR = tpHairR
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Deep Statistical Breakdown", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    MetricKeyValueRow("Gross Profit", fmtUsd(stats.grossProfit), lab.bullish)
                    MetricKeyValueRow("Gross Loss", "-${fmtUsd(stats.grossLoss, false)}", lab.bearish)
                    MetricKeyValueRow("Best Position", stats.bestTrade?.let { "${it.zone} ${fmtUsd(it.reportedPnl)}" } ?: "—", lab.bullish)
                    MetricKeyValueRow("Worst Position", stats.worstTrade?.let { "${it.zone} ${fmtUsd(it.reportedPnl)}" } ?: "—", lab.bearish)
                    MetricKeyValueRow("Trade-Level Sharpe", fmtRatio(stats.tradeSharpe))
                    MetricKeyValueRow("Broker Cash Delta (BE fees)", fmtUsd(stats.brokerNet - stats.reportedNet))
                }
            }
        }

        // #38 Trade Exit Reason Breakdown
        item {
            val exitRows = remember(state.allPositions, state.includedZones) {
                com.btcusdt.lab.engine.StrategyAnalyticsHelpers.summarizeExitReasons(state.allPositions, state.includedZones)
                    .map { Triple(it.reason, "${it.count} (${fmtPct(it.pct, 1)})", it.netPnl) }
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Trade Exit Reason Breakdown", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    exitRows.forEach { (reason, countStr, net) ->
                        MetricKeyValueRow(
                            "$reason ($countStr)",
                            fmtUsd(net),
                            if (net > 0) lab.bullish else if (net < 0) lab.bearish else lab.warningAmber
                        )
                    }
                }
            }
        }

        // Feature #6: Precision Tuning (Hair-Miss Audit)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Precision Tuning (Hair-Miss Audit)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.05, 0.10, 0.15).forEach { v ->
                            SelectablePill(label = "SL Hair ${v}R", selected = slHairR == v, onClick = { slHairR = v })
                        }
                        listOf(0.10, 0.15, 0.25).forEach { v ->
                            SelectablePill(label = "TP Hair ${v}R", selected = tpHairR == v, onClick = { tpHairR = v })
                        }
                    }
                    MetricKeyValueRow(
                        "Missed TP by <${tpHairR}R",
                        "${hairStats.missedTpByHairCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.missedTpByHairPct)}) • +${fmtUsd(hairStats.missedTpRecoverableUsd, false)}",
                        lab.warningAmber
                    )
                    MetricKeyValueRow(
                        "Stopped by <${slHairR}R then TP",
                        "${hairStats.stoppedByHairThenTpCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.stoppedByHairPct)})",
                        lab.accentCyan
                    )
                    if (hairStats.exampleMissedTpIds.isNotEmpty() || hairStats.exampleStoppedByHairIds.isNotEmpty()) {
                        val posById = remember(state.allPositions) { state.allPositions.associateBy { it.id } }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            hairStats.exampleMissedTpIds.take(4).forEach { tid ->
                                posById[tid]?.let { p ->
                                    SelectablePill(label = "Near TP: ${p.zone} #${tid.takeLast(4)}", selected = false, onClick = { onFocusTrade(p) })
                                }
                            }
                            hairStats.exampleStoppedByHairIds.take(4).forEach { tid ->
                                posById[tid]?.let { p ->
                                    SelectablePill(label = "Hair SL: ${p.zone} #${tid.takeLast(4)}", selected = false, onClick = { onFocusTrade(p) })
                                }
                            }
                        }
                    }
                }
            }
        }

        // Feature #6: Precision Tuning (Hair-Miss Audit)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Precision Tuning (Hair-Miss Audit)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("SL Hair:", fontSize = 10.sp, color = lab.textSecondary)
                        listOf(0.05, 0.10, 0.15).forEach { r ->
                            SelectablePill(label = "${r}R", selected = slHairR == r, onClick = { slHairR = r })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("TP Hair:", fontSize = 10.sp, color = lab.textSecondary)
                        listOf(0.10, 0.15, 0.25).forEach { r ->
                            SelectablePill(label = "${r}R", selected = tpHairR == r, onClick = { tpHairR = r })
                        }
                    }
                    MetricKeyValueRow(
                        "Missed TP by < ${tpHairR}R",
                        "${hairStats.missedTpByHairCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.missedTpByHairPct)}) • +${fmtUsd(hairStats.missedTpRecoverableUsd, false)}",
                        lab.warningAmber
                    )
                    MetricKeyValueRow(
                        "Stopped by < ${slHairR}R then TP",
                        "${hairStats.stoppedByHairThenTpCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.stoppedByHairPct)})",
                        lab.bearish
                    )
                    val sampleIds = (hairStats.exampleStoppedByHairIds.take(3) + hairStats.exampleMissedTpIds.take(3)).distinct()
                    if (sampleIds.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            sampleIds.forEach { id ->
                                val pos = state.allPositions.firstOrNull { it.id == id }
                                if (pos != null) {
                                    SelectablePill(
                                        label = "${pos.zone} ${pos.side} ${id.take(6)}",
                                        selected = false,
                                        onClick = { onFocusTrade(pos) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Execution, Excursion & Efficiency (29-35)
        item {
            val adv = stats.advanced
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Execution, Excursion & Efficiency", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    Spacer(Modifier.height(2.dp))
                    MetricKeyValueRow("MAE-to-SL Ratio (Winners)", fmtPct(adv.maeToSlRatio, 1))
                    MetricKeyValueRow("Zero-Heat Win Rate", fmtPct(adv.zeroHeatWinRate, 1), lab.bullish)
                    MetricKeyValueRow("BE Save Rate (Would-be SL)", fmtPct(adv.beSaveRate, 1), lab.bullish)
                    MetricKeyValueRow("BE Clipped-Winner Rate", fmtPct(adv.beClippedWinnerRate, 1), lab.warningAmber)
                    MetricKeyValueRow("Winner / Loser Duration Ratio", "${fmtRatio(adv.winnerLoserDurationRatio)}x")
                    MetricKeyValueRow("MFE Capture on Losers", "${fmtRatio(adv.loserMfeCapture)}R", lab.bearish)
                    MetricKeyValueRow("Edge Ratio (E-Ratio)", "${fmtRatio(adv.edgeRatio)}x", if (adv.edgeRatio >= 1.0) lab.bullish else lab.bearish)
                }
            }
        }

        // Statistical Robustness & Monte Carlo (42, 47-49)
        item {
            val adv = stats.advanced
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Statistical Robustness & Monte Carlo (1,000x)", style = MaterialTheme.typography.titleSmall, color = lab.tokyoPurple)
                    Spacer(Modifier.height(2.dp))
                    MetricKeyValueRow(
                        "t-Statistic / p-Value",
                        "${fmtRatio(adv.tStatistic)}  •  p=${"%.4f".format(adv.pValue)}",
                        if (adv.pValue < 0.05 && adv.tStatistic > 0) lab.bullish else lab.textPrimary
                    )
                    MetricKeyValueRow("Monte Carlo 95% Worst DD", "-${fmtUsd(adv.monteCarlo95Dd, false)}", lab.bearish)
                    MetricKeyValueRow(
                        "Risk of Ruin (\$3K Limit)",
                        fmtPct(adv.riskOfRuinPct, 1),
                        if (adv.riskOfRuinPct <= 5.0) lab.bullish else lab.bearish
                    )
                    MetricKeyValueRow(
                        "Loss Clustering Z-Score",
                        "${fmtRatio(adv.lossClusteringZScore)} (${if (adv.lossClusteringZScore < -1.96) "Clustered" else if (adv.lossClusteringZScore > 1.96) "Alternating" else "Random"})",
                        if (adv.lossClusteringZScore < -1.96) lab.warningAmber else lab.textPrimary
                    )
                }
            }
        }

        // Day-of-Week Edge Matrix (36)
        item {
            val adv = stats.advanced
            SectionHeader("Day-of-Week Edge Matrix (IST)", "Performance by entry weekday")
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TableText("Day", 42, lab.textMuted, true)
                        TableText("Trd", 36, lab.textMuted, true)
                        TableText("WR %", 52, lab.textMuted, true)
                        TableText("PF", 44, lab.textMuted, true)
                        TableText("Net P&L", 82, lab.textMuted, true)
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    adv.dayOfWeekMatrix.forEach { d ->
                        val col = if (d.net >= 0) lab.bullish else lab.bearish
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TableText(d.day, 42, lab.textPrimary, true)
                            TableText(d.trades.toString(), 36, lab.textSecondary)
                            TableText(fmtPct(d.winRate, 1), 52, lab.textSecondary)
                            TableText(fmtRatio(d.profitFactor), 44, lab.textPrimary)
                            TableText(fmtUsd(d.net), 82, col, true)
                        }
                    }
                }
            }
        }

        // Session Breakdown (37)
        item {
            val adv = stats.advanced
            SectionHeader("Session Breakdown (IST)", "Asia, Tokyo, Gap, London, LDN/NY Overlap & NY Late")
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TableText("Session", 136, lab.textMuted, true)
                            TableText("Trd", 40, lab.textMuted, true)
                            TableText("W/L", 54, lab.textMuted, true)
                            TableText("WR %", 54, lab.textMuted, true)
                            TableText("PF", 44, lab.textMuted, true)
                            TableText("Net P&L", 82, lab.textMuted, true)
                        }
                        HorizontalDivider(color = lab.subtleBorder)
                        adv.sessionBreakdown.forEach { s ->
                            val col = if (s.net >= 0) lab.bullish else lab.bearish
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                                TableText(s.session, 136, lab.textPrimary, true)
                                TableText(s.trades.toString(), 40, lab.textSecondary)
                                TableText("${s.wins}/${s.losses}", 54, lab.textSecondary)
                                TableText(fmtPct(s.winRate, 1), 54, lab.textSecondary)
                                TableText(fmtRatio(s.profitFactor), 44, lab.textPrimary)
                                TableText(fmtUsd(s.net), 82, col, true)
                            }
                        }
                    }
                }
            }
        }

        // Monthly Return Consistency (38)
        item {
            val adv = stats.advanced
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Monthly Return Consistency", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    MetricKeyValueRow("Profitable Months", fmtPct(adv.monthlyConsistencyPct, 1), if (adv.monthlyConsistencyPct >= 50.0) lab.bullish else lab.warningAmber)
                    MetricKeyValueRow("Median Active Month", fmtUsd(adv.medianMonth), if (adv.medianMonth >= 0) lab.bullish else lab.bearish)
                    MetricKeyValueRow("Best Month", adv.bestMonth?.let { "${it.first} (${fmtUsd(it.second)})" } ?: "—", lab.bullish)
                    MetricKeyValueRow("Worst Month", adv.worstMonth?.let { "${it.first} (${fmtUsd(it.second)})" } ?: "—", lab.bearish)
                }
            }
        }

        // Yearly Breakdown
        item {
            SectionHeader("Yearly Breakdown (UTC)", "Closed positions by exit year")
        }
        items(stats.yearlyRows, key = { it.key }) { yr ->
            PeriodBreakdownCard(yr)
        }

        // Complete 60-Month UTC Table
        item {
            SectionHeader(
                title = "Monthly Breakdown (${stats.monthlyRows.size} Months UTC)",
                subtitle = "Full 5-year calendar including zero-trade months"
            )
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TableText("Month", 68, lab.textMuted, true)
                            TableText("Trd", 36, lab.textMuted, true)
                            TableText("Net P&L", 82, lab.textMuted, true)
                            TableText("WR %", 54, lab.textMuted, true)
                            TableText("PF", 44, lab.textMuted, true)
                            TableText("Max DD", 72, lab.textMuted, true)
                            TableText("Streak", 54, lab.textMuted, true)
                        }
                        HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 4.dp))
                        stats.monthlyRows.reversed().forEach { row ->
                            val pnlCol = when {
                                row.reportedNet > 0.0 -> lab.bullish
                                row.reportedNet < 0.0 -> lab.bearish
                                else -> lab.textMuted
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 3.dp)
                            ) {
                                TableText(row.key, 68, lab.textPrimary, true)
                                TableText(row.trades.toString(), 36, lab.textSecondary)
                                TableText(fmtUsd(row.reportedNet), 82, pnlCol, true)
                                TableText(fmtPct(row.winRate, 1), 54, lab.textSecondary)
                                TableText(fmtRatio(row.profitFactor), 44, lab.textPrimary)
                                TableText(fmtUsd(row.maxDrawdown, false), 72, lab.bearish)
                                TableText("+${row.maxWins}/-${row.maxLosses}", 54, lab.textSecondary)
                            }
                        }
                    }
                }
            }

        }

        // Macro News Days vs Clean Days Performance Impact (FOMC / CPI / NFP)
        item {
            val filteredPos = remember(state.allPositions, state.includedZones) {
                state.allPositions.filter { it.zone in state.includedZones }
            }
            val macro = remember(filteredPos) {
                com.btcusdt.lab.engine.EconomicCalendar.compareNewsVsClean(filteredPos)
            }
            if (macro.newsTrades > 0 || macro.cleanTrades > 0) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.warningAmber.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Economic Calendar: News Days vs Clean Days", style = MaterialTheme.typography.titleSmall, color = lab.warningAmber)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("FOMC / CPI / NFP", fontSize = 10.sp, color = lab.textMuted)
                                    Text(fmtUsd(macro.newsNet), fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (macro.newsNet >= 0) lab.bullish else lab.bearish)
                                    Text("${macro.newsTrades} trd • WR ${fmtPct(macro.newsWinRate, 1)} • PF ${fmtRatio(macro.newsPf)}", fontSize = 9.5.sp, color = lab.textSecondary)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Clean Non-Event Days", fontSize = 10.sp, color = lab.textMuted)
                                    Text(fmtUsd(macro.cleanNet), fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (macro.cleanNet >= 0) lab.bullish else lab.bearish)
                                    Text("${macro.cleanTrades} trd • WR ${fmtPct(macro.cleanWinRate, 1)} • PF ${fmtRatio(macro.cleanPf)}", fontSize = 9.5.sp, color = lab.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Metric Definitions
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDefinitions = !showDefinitions }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        if (showDefinitions) "▼ Metric Definitions & Accounting Rules" else "▶ Metric Definitions & Accounting Rules",
                        style = MaterialTheme.typography.titleSmall,
                        color = lab.accentCyan
                    )
                    AnimatedVisibility(visible = showDefinitions) {
                        Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• Reporting Net P&L: Pure BE exit legs are reported at $0.00. Actual fee-inclusive cash net is displayed as Broker Cash Net.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                            Text("• TP/SL-only Win Rate: Wins / (Wins + Losses). Pure BE and timed 12:30/04:30 IST closes are excluded from the denominator.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                            Text("• Partial TP + BE: Grouped as 1 original position by (OrderID, EntryTime); retains partial profit and counts as 1 win.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                            Text("• Filtered Max DD: Close-to-close drawdown over selected zones. All-zone engine intratrade DD is shown separately.", style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun PeriodBreakdownCard(row: com.btcusdt.lab.model.PeriodRow) {
    val lab = LocalLabColors.current
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(row.key, fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = lab.textPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    fmtUsd(row.reportedNet),
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = if (row.reportedNet >= 0) lab.bullish else lab.bearish
                )
            }
            Text(
                "${row.trades} trd • ${row.wins}W/${row.losses}L/${row.excluded}Ex • WR ${fmtPct(row.winRate, 1)} • PF ${fmtRatio(row.profitFactor)} • DD ${fmtUsd(row.maxDrawdown, false)}",
                style = MaterialTheme.typography.labelSmall,
                color = lab.textSecondary
            )
        }
    }
}

@Composable
private fun ZonesTab(
    state: LabUiState,
    onToggleZone: (String) -> Unit
) {
    val lab = LocalLabColors.current
    val stats = state.stats ?: return

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Zone A–D Leaderboard",
                subtitle = "Ranked best to worst by Reported Net P&L. Tap to toggle inclusion."
            )
        }
        items(stats.zoneBreakdowns, key = { it.zone }) { zb ->
            val included = zb.zone in state.includedZones
            val accent = if (zb.side == "BUY") lab.zoneBuyGreen else lab.zoneSellTeal
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, if (included) accent.copy(alpha = 0.65f) else lab.subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleZone(zb.zone) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    "ZONE ${zb.zone} • ${zb.side}",
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (!included) {
                                Spacer(Modifier.width(8.dp))
                                Text("EXCLUDED", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textMuted)
                            }
                        }
                        Text(
                            fmtUsd(zb.reportedNet),
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (zb.reportedNet >= 0) lab.bullish else lab.bearish
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MetricKeyValueRow("Broker Cash Net", fmtUsd(zb.brokerNet))
                    MetricKeyValueRow("Trades (W / L / Excl)", "${zb.trades}  (${zb.wins} / ${zb.losses} / ${zb.excluded})")
                    MetricKeyValueRow("TP/SL WR / PF / Payoff", "${fmtPct(zb.winRate, 1)}  •  ${fmtRatio(zb.profitFactor)}  •  ${fmtRatio(zb.payoff)}x")
                    MetricKeyValueRow("Expectancy / Closed DD", "${fmtUsd(zb.expectancy)}  •  ${fmtUsd(zb.closedDrawdown, false)}")
                    MetricKeyValueRow("Avg MFE / MAE / Hold", "${fmtUsd(zb.avgMfe, false)} / ${fmtUsd(zb.avgMae, false)} • ${"%.0f".format(zb.avgDurationMin)}m")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TradesTab(
    state: LabUiState,
    onFocusTrade: (AccountedPosition) -> Unit,
    onFitAllTrades: () -> Unit,
    onExportCsv: () -> Unit,
    onToggleTimezone: () -> Unit
) {
    val lab = LocalLabColors.current
    var zoneFilter by remember { mutableStateOf("ALL") }
    var outcomeFilter by remember { mutableStateOf("ALL") }
    var sortDesc by remember { mutableStateOf(true) }
    var tableMode by rememberSaveable { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(state.allPositions, state.includedZones, zoneFilter, outcomeFilter, sortDesc) {
        val base = state.allPositions.filter { p ->
            p.zone in state.includedZones &&
                (zoneFilter == "ALL" || p.zone == zoneFilter) &&
                when (outcomeFilter) {
                    "WINS" -> p.isWin
                    "LOSSES" -> p.isLoss
                    "EXCL" -> !p.isCountedInWinRate
                    else -> true
                }
        }
        if (sortDesc) base.sortedByDescending { it.exitMs } else base.sortedBy { it.exitMs }
    }

    val pageSize = 40
    val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = page.coerceIn(0, totalPages - 1)
    val pageItems = remember(filtered, safePage) {
        filtered.drop(safePage * pageSize).take(pageSize)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(lab.panelBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL", "A", "B", "C", "D").forEach { z ->
                    SelectablePill(
                        label = if (z == "ALL") "All Zones" else "Z$z",
                        selected = zoneFilter == z,
                        onClick = { zoneFilter = z; page = 0 }
                    )
                }
                listOf("ALL" to "All", "WINS" to "Wins", "LOSSES" to "Losses", "EXCL" to "BE/Time").forEach { (k, lbl) ->
                    SelectablePill(
                        label = lbl,
                        selected = outcomeFilter == k,
                        accentColor = lab.warningAmber,
                        onClick = { outcomeFilter = k; page = 0 }
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "${fmtInt(filtered.size)} positions • Page ${safePage + 1}/$totalPages",
                    style = MaterialTheme.typography.labelSmall,
                    color = lab.textSecondary,
                    maxLines = 1
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (tableMode) "Cards View" else "17-Col Table",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.tokyoPurple,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable { tableMode = !tableMode }
                    )
                    Text(
                        "Fit All",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable(onClick = onFitAllTrades)
                    )
                    Text(
                        if (sortDesc) "Newest ↓" else "Oldest ↑",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable { sortDesc = !sortDesc; page = 0 }
                    )
                    Text(
                        state.timezoneMode.label,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable(onClick = onToggleTimezone)
                    )
                    Text(
                        "CSV ↓",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.bullish,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable(onClick = onExportCsv)
                    )
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        if (tableMode) {
            val hScroll = rememberScrollState()
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .background(lab.panelBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TableText("#", 42, lab.textSecondary, bold = true)
                    TableText("Order", 84, lab.textSecondary, bold = true)
                    TableText("Side", 54, lab.textSecondary, bold = true)
                    TableText("Entry time", 130, lab.textSecondary, bold = true)
                    TableText("Exit time", 130, lab.textSecondary, bold = true)
                    TableText("Entry", 82, lab.textSecondary, bold = true)
                    TableText("Exit", 82, lab.textSecondary, bold = true)
                    TableText("Exit reason", 105, lab.textSecondary, bold = true)
                    TableText("Size BTC", 78, lab.textSecondary, bold = true)
                    TableText("Notional", 88, lab.textSecondary, bold = true)
                    TableText("Net P&L", 86, lab.textSecondary, bold = true)
                    TableText("Return", 68, lab.textSecondary, bold = true)
                    TableText("R mult", 62, lab.textSecondary, bold = true)
                    TableText("MFE", 76, lab.textSecondary, bold = true)
                    TableText("MAE", 76, lab.textSecondary, bold = true)
                    TableText("Duration", 68, lab.textSecondary, bold = true)
                    TableText("Chart", 58, lab.accentCyan, bold = true)
                }
                HorizontalDivider(color = lab.subtleBorder)
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(pageItems.size, key = { "${pageItems[it].id}_${pageItems[it].entryMs}" }) { idx ->
                        val pos = pageItems[idx]
                        val rowNum = safePage * pageSize + idx + 1
                        val notional = pos.entryPrice * pos.originalSize
                        val retPct = if (notional > 0.0) (pos.reportedPnl / notional) * 100.0 else 0.0
                        val rMult = pos.reportedPnl / 100.0
                        val pnlCol = when {
                            pos.reportedPnl > 0.0 -> lab.bullish
                            pos.reportedPnl < 0.0 -> lab.bearish
                            else -> lab.warningAmber
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(hScroll)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableText(rowNum.toString(), 42, lab.textSecondary)
                            TableText(pos.id, 84, lab.textPrimary, bold = true)
                            TableText(if (pos.side == "BUY") "Long" else "Short", 54, if (pos.side == "BUY") lab.bullish else lab.bearish, bold = true)
                            TableText(RepoDataLoader.formatTimestamp(pos.entryMs, state.timezoneMode), 130, lab.textSecondary)
                            TableText(RepoDataLoader.formatTimestamp(pos.exitMs, state.timezoneMode), 130, lab.textSecondary)
                            TableText(fmtPrice(pos.entryPrice), 82, lab.textPrimary)
                            TableText(fmtPrice(pos.exitPrice), 82, lab.textPrimary)
                            TableText("${pos.outcome.label} ${pos.rawComment}".take(16), 105, pnlCol)
                            TableText("%.5f".format(pos.originalSize), 78, lab.textPrimary)
                            TableText(fmtUsd(notional, false), 88, lab.textSecondary)
                            TableText(fmtUsd(pos.reportedPnl), 86, pnlCol, bold = true)
                            TableText(fmtPct(retPct), 68, pnlCol)
                            TableText("%.2fR".format(rMult), 62, pnlCol)
                            TableText(fmtUsd(pos.mfe, false), 76, lab.bullish)
                            TableText(fmtUsd(pos.mae, false), 76, lab.bearish)
                            TableText("${pos.durationMinutes}m", 68, lab.textSecondary)
                            Text(
                                text = "Focus ↗",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = lab.accentCyan,
                                modifier = Modifier
                                    .width(58.dp)
                                    .clickable { onFocusTrade(pos) }
                            )
                        }
                        HorizontalDivider(color = lab.subtleBorder.copy(alpha = 0.45f))
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = { if (safePage > 0) page = safePage - 1 }, enabled = safePage > 0) { Text("← Prev") }
                            Text("Page ${safePage + 1} / $totalPages", fontFamily = MonoFont, fontSize = 12.sp, color = lab.textSecondary)
                            OutlinedButton(onClick = { if (safePage < totalPages - 1) page = safePage + 1 }, enabled = safePage < totalPages - 1) { Text("Next →") }
                        }
                    }
                }
            }

        } else {

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(pageItems, key = { "${it.id}_${it.entryMs}" }) { pos ->
                val key = "${pos.id}_${pos.entryMs}"
                val isExpanded = expandedId == key
                val pnlCol = when {
                    pos.reportedPnl > 0.0 -> lab.bullish
                    pos.reportedPnl < 0.0 -> lab.bearish
                    else -> lab.warningAmber
                }
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, if (isExpanded) lab.accentCyan else lab.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedId = if (isExpanded) null else key }
                ) {
                    Column(modifier = Modifier.padding(11.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = (if (pos.side == "BUY") lab.bullish else lab.bearish).copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        "${pos.zone} ${pos.side}",
                                        fontFamily = MonoFont,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (pos.side == "BUY") lab.bullish else lab.bearish,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    pos.outcome.label,
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pnlCol
                                )
                                if (pos.legs.size > 1) {
                                    Spacer(Modifier.width(5.dp))
                                    Text("(${pos.legs.size} legs)", fontFamily = MonoFont, fontSize = 10.sp, color = lab.accentCyan)
                                }
                            }
                            Text(
                                fmtUsd(pos.reportedPnl),
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = pnlCol
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                RepoDataLoader.formatTimestamp(pos.entryMs, state.timezoneMode),
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = lab.textSecondary,
                                maxLines = 1
                            )
                            Text(
                                "${fmtPrice(pos.entryPrice)} → ${fmtPrice(pos.exitPrice)}",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = lab.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(modifier = Modifier.padding(top = 8.dp)) {
                                HorizontalDivider(color = lab.subtleBorder)
                                Spacer(Modifier.height(6.dp))
                                MetricKeyValueRow("Order ID", pos.id)
                                MetricKeyValueRow("Exit Time", RepoDataLoader.formatTimestamp(pos.exitMs, state.timezoneMode))
                                MetricKeyValueRow("Broker Cash P&L", fmtUsd(pos.brokerPnl))
                                MetricKeyValueRow("Original Size", "%.5f BTC".format(pos.originalSize))
                                MetricKeyValueRow("MFE / MAE", "${fmtUsd(pos.mfe, false)} / ${fmtUsd(pos.mae, false)}")
                                MetricKeyValueRow("Hold Duration", "${pos.durationMinutes} min  •  ${pos.rawComment}")
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onFocusTrade(pos) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("view_trade_on_chart_${pos.id}")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("View on Chart (Keep Timeframe)")
                                }
                            }
                        }
                    }
                }
            }

            // Pagination Controls
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { if (safePage > 0) page = safePage - 1 }, enabled = safePage > 0) {
                        Text("← Prev")
                    }
                    Text("Page ${safePage + 1} / $totalPages", fontFamily = MonoFont, fontSize = 12.sp, color = lab.textSecondary)
                    OutlinedButton(onClick = { if (safePage < totalPages - 1) page = safePage + 1 }, enabled = safePage < totalPages - 1) {
                        Text("Next →")
                    }
                }
            }
        }
        } // end if (!tableMode)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PineEditorTab(
    state: LabUiState,
    onSelectTemplate: (StrategyPresetTemplate) -> Unit,
    onUpdatePineCode: (String) -> Unit,
    onRestorePineCode: () -> Unit,
    onUpdateConfig: ((FourZoneConfig) -> FourZoneConfig) -> Unit,
    onRunStrategy: () -> Unit,
    onRunMultiple: (List<StrategyPresetTemplate>) -> Unit,
    onApplyPreset: (StrategyPresetTemplate) -> Unit,
    onCancelRun: () -> Unit,
    onOpenPineViewer: (String?) -> Unit,
    onUpdateLayers: ((LayerVisibility) -> LayerVisibility) -> Unit,
    onTogglePineTsVm: (Boolean) -> Unit,
    onToggleBarMagnifier: (Boolean) -> Unit,
    onUpdatePineInput: (String, String) -> Unit,
    onApplyDynamicInputs: () -> Unit,
    onSelectCustomScript: (SavedPineScript) -> Unit,
    onAddCustomScript: (String, String, String, String) -> Unit,
    onDeleteCustomScript: (String) -> Unit,
    onGeneratePineWithAi: (String) -> Unit = {}
) {
    val lab = LocalLabColors.current
    var showCodeModal by remember { mutableStateOf(false) }
    var showAddScriptModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var settingsTargetTemplate by remember { mutableStateOf<StrategyPresetTemplate?>(null) }
    var settingsTargetCustom by remember { mutableStateOf<SavedPineScript?>(null) }
    var enabledTemplateIds by rememberSaveable { mutableStateOf(setOf(StrategyPresetTemplate.SELECTED_PARTIAL.id)) }
    var draftText by remember(state.savedPineCode) { mutableStateOf(state.savedPineCode) }
    var expandedZone by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader("Pine Scripts & Strategy Settings", "Independent strategies and indicators with configurable parameters & backtest range")

        // PineTS VM + Bar Magnifier Engine Controls
        Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
            border = BorderStroke(1.dp, if (state.usePineTsVm) lab.accentCyan.copy(alpha = 0.5f) else lab.subtleBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("In-Browser PineTS Compiler & VM", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        Text(
                            if (state.usePineTsVm) "Executes arbitrary Pine v6 scripts via vendor/pinets JS VM" else "Using fast native Kotlin 4-zone simulator",
                            style = MaterialTheme.typography.labelSmall,
                            color = lab.textSecondary
                        )
                    }
                    Switch(checked = state.usePineTsVm, onCheckedChange = onTogglePineTsVm)
                }
                HorizontalDivider(color = lab.subtleBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bar Magnifier (10s Intrabar Fill Replay)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        Text(
                            "Replays 10-second sub-bars through the PineTS broker (magnifier.js)",
                            style = MaterialTheme.typography.labelSmall,
                            color = lab.textSecondary
                        )
                    }
                    Switch(checked = state.barMagnifierEnabled, onCheckedChange = onToggleBarMagnifier)
                }
            }
        }

        // Dynamic Pine Input Form (pine-inputs.mjs)
        if (state.parsedPineInputs.isNotEmpty()) {
            var inputsExpanded by rememberSaveable { mutableStateOf(false) }
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inputsExpanded = !inputsExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic Pine Inputs (${state.parsedPineInputs.size})", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Text("Parsed live from Pine v6 input.* declarations (pine-inputs.mjs)", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                        }
                        Text(if (inputsExpanded) "Hide ▲" else "Configure ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    AnimatedVisibility(visible = inputsExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = lab.subtleBorder)
                            val grouped = state.parsedPineInputs.groupBy { it.group }
                            grouped.forEach { (grp, items) ->
                                Text(grp, style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.Bold)
                                items.forEach { inp ->
                                    val curVal = state.pineInputValues[inp.variable] ?: inp.value
                                    when {
                                        inp.type == "bool" -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(inp.title, style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                                                Switch(
                                                    checked = curVal.equals("true", ignoreCase = true),
                                                    onCheckedChange = { onUpdatePineInput(inp.variable, it.toString()) }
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
                                                            onClick = { onUpdatePineInput(inp.variable, opt) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            OutlinedTextField(
                                                value = curVal,
                                                onValueChange = { onUpdatePineInput(inp.variable, it) },
                                                label = { Text("${inp.title} (${inp.type})", fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = onApplyDynamicInputs,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Inputs to Pine Script", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

        }

        // Action Buttons Row (matching web UI)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val showDrawings = state.layers.showTradeMarkers
            OutlinedButton(
                onClick = { onUpdateLayers { it.copy(showTradeMarkers = !showDrawings) } },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = if (showDrawings) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (showDrawings) "Hide trade drawings" else "Show trade drawings", fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = { showAddScriptModal = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Pine script", fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = {
                    val all = StrategyPresetTemplate.entries.map { it.id }.toSet()
                    enabledTemplateIds = if (enabledTemplateIds.size == all.size) {
                        setOf(state.selectedTemplate.id)
                    } else {
                        all
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (enabledTemplateIds.size == StrategyPresetTemplate.entries.size) "Select single" else "Select all for matrix",
                    fontSize = 11.5.sp
                )
            }
            Button(
                onClick = {
                    val selected = StrategyPresetTemplate.entries.filter { it.id in enabledTemplateIds }
                    if (selected.size > 1) {
                        onRunMultiple(selected)
                    } else {
                        if (selected.size == 1 && selected.first() != state.selectedTemplate) {
                            onSelectTemplate(selected.first())
                        }
                        onRunStrategy()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                val count = enabledTemplateIds.size
                Text(
                    if (count > 1) "Run Matrix ($count)" else "Run enabled",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Script Cards (matching web UI)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StrategyPresetTemplate.entries.forEach { tmpl ->
                val isSelected = state.selectedTemplate == tmpl
                val isEnabled = tmpl.id in enabledTemplateIds
                val showDrawings = state.layers.showTradeMarkers
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) lab.accentCyan.copy(alpha = 0.14f) else lab.panelElevated,
                    border = BorderStroke(1.dp, if (isSelected) lab.accentCyan else lab.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTemplate(tmpl) }
                        .testTag("pine_template_${tmpl.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = tmpl.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) lab.accentCyan else lab.textPrimary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isSelected) {
                                    Surface(
                                        color = lab.accentCyan.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            "Active",
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = lab.accentCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tmpl.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onUpdateLayers { it.copy(showTradeMarkers = !showDrawings) } },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("eye_button_${tmpl.id}")
                            ) {
                                Icon(
                                    imageVector = if (showDrawings) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle chart drawings visibility",
                                    tint = if (showDrawings) lab.accentCyan else lab.textMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (!isSelected) {
                                        onSelectTemplate(tmpl)
                                    }
                                    settingsTargetCustom = null
                                    settingsTargetTemplate = tmpl
                                    showSettingsModal = true
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("settings_button_${tmpl.id}")
                            ) {
                                Icon(
                                    Icons.Default.Settings,
                                    contentDescription = "Script settings",
                                    tint = lab.accentCyan,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { checked ->
                                    enabledTemplateIds = if (checked) {
                                        enabledTemplateIds + tmpl.id
                                    } else {
                                        if (enabledTemplateIds.size > 1) enabledTemplateIds - tmpl.id else enabledTemplateIds
                                    }
                                },
                                modifier = Modifier.testTag("switch_enable_${tmpl.id}")
                            )
                        }
                    }
                }
            }

        }

            // Saved Custom & Matrix Preset Scripts
            if (state.customPineScripts.isNotEmpty()) {
                Text(
                    "Saved Custom & Matrix Preset Scripts (${state.customPineScripts.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = lab.accentCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
                state.customPineScripts.forEach { cs ->
                    val isCustomSelected = state.activeCustomScriptId == cs.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCustomSelected) lab.accentCyan.copy(alpha = 0.14f) else lab.panelElevated,
                        border = BorderStroke(1.dp, if (isCustomSelected) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCustomScript(cs) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = cs.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCustomSelected) lab.accentCyan else lab.textPrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isCustomSelected) {
                                        Surface(color = lab.accentCyan.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                                            Text("Active", modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = lab.accentCyan, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(cs.subtitle, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onSelectCustomScript(cs)
                                        settingsTargetTemplate = null
                                        settingsTargetCustom = cs
                                        showSettingsModal = true
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "Script settings", tint = lab.accentCyan, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteCustomScript(cs.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove script", tint = lab.bearish, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }

        // Matrix Comparison Leaderboard (shows when matrix results are available)
        if (state.matrixComparisonResults.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Matrix Comparison Leaderboard",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.accentCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Screened ${state.matrixComparisonResults.size} presets • Ranked by Net P&L",
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.textSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = lab.accentCyan.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "Best: ${state.matrixComparisonResults.first().name}",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.accentCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = lab.subtleBorder)

                    state.matrixComparisonResults.forEachIndexed { idx, res ->
                        val isPresetActive = state.selectedTemplate == res.template
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPresetActive) lab.accentCyan.copy(alpha = 0.08f) else lab.panelBg,
                            border = BorderStroke(1.dp, if (isPresetActive) lab.accentCyan else lab.subtleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = if (idx == 0) lab.bullish.copy(alpha = 0.2f) else lab.panelElevated,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                "#${idx + 1}",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = if (idx == 0) lab.bullish else lab.textSecondary
                                            )
                                        }
                                        Text(
                                            res.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = lab.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (isPresetActive) {
                                        Text(
                                            "Active On Chart",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.accentCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Button(
                                            onClick = { onApplyPreset(res.template) },
                                            colors = ButtonDefaults.buttonColors(containerColor = lab.panelElevated, contentColor = lab.accentCyan),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text("Apply", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1.3f)) {
                                            Text("Net P&L", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1)
                                            Text(
                                                "${if (res.netPnl >= 0) "+" else ""}${"%.2f".format(res.netPnl)} USDT",
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (res.netPnl >= 0) lab.bullish else lab.bearish
                                            )
                                        }
                                        Column(modifier = Modifier.weight(0.9f)) {
                                            Text("Win Rate", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1)
                                            Text(
                                                "${"%.1f".format(res.winRatePct)}%",
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                color = lab.accentCyan
                                            )
                                        }
                                        Column(modifier = Modifier.weight(0.8f)) {
                                            Text("PF", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1)
                                            Text(
                                                "%.2f".format(res.profitFactor),
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                color = lab.textPrimary
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Max DD", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1)
                                            Text(
                                                "-$${"%.2f".format(kotlin.math.abs(res.maxDrawdown))}",
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                color = lab.bearish
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Closed Trades", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary, maxLines = 1)
                                            Text(
                                                "${res.closedPositions}",
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                color = lab.textPrimary
                                            )
                                        }
                                    }
                            }
                        }
                    }
                }
            }

        }

        // Syntax-Highlighted Code Preview + Open Reader / Editor
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
            border = BorderStroke(1.dp, lab.subtleBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved Pine Source (${state.savedPineCode.lines().size} lines)",
                            style = MaterialTheme.typography.titleSmall,
                            color = lab.textPrimary
                        )
                        Text(
                            text = "${state.pineAssets.size} .pine files in assets",
                            style = MaterialTheme.typography.labelSmall,
                            color = lab.textSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onOpenPineViewer(state.selectedTemplate.assetFile) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_pine_viewer_button")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Read", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                draftText = state.savedPineCode
                                showCodeModal = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_pine_code_editor_button")
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit", fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PineCodePreviewCardContent(
                    code = state.savedPineCode,
                    maxLinesToShow = 10
                )
            }
        }

        // Calculation Range & Execution Parameters Card (matching web UI)
        val cfg = state.editorConfig
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
            border = BorderStroke(1.dp, lab.subtleBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Calculation Range & Backtest Parameters", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { /* Full backtest dates preset */ },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Full backtest dates", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig { it.copy(startDateIso = "2021-11-18", endDateIso = "2026-11-18") }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Full archive", fontSize = 11.5.sp, color = lab.accentCyan, maxLines = 1, softWrap = false)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cfg.startDateIso,
                        onValueChange = { v -> onUpdateConfig { it.copy(startDateIso = v) } },
                        label = { Text("Backtest from • UTC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cfg.endDateIso,
                        onValueChange = { v -> onUpdateConfig { it.copy(endDateIso = v) } },
                        label = { Text("Backtest through • UTC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cfg.riskUsdt.toInt().toString(),
                        onValueChange = { v -> v.toDoubleOrNull()?.let { r -> onUpdateConfig { it.copy(riskUsdt = r.coerceIn(10.0, 10000.0)) } } },
                        label = { Text("Risk (USDT)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cfg.bufferPoints.toInt().toString(),
                        onValueChange = { v -> v.toDoubleOrNull()?.let { b -> onUpdateConfig { it.copy(bufferPoints = b.coerceIn(0.0, 200.0)) } } },
                        label = { Text("Buffer (pts)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Carry Exit Policy", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    CarryPolicy.entries.forEach { cp ->
                        SelectablePill(
                            label = cp.label,
                            selected = cfg.carryPolicy == cp,
                            onClick = { onUpdateConfig { it.copy(carryPolicy = cp) } }
                        )
                    }
                }
            }
        }

        // Run / Cancel Strategy
        if (state.isRunningStrategy) {
            LinearProgressIndicator(
                progress = { state.strategyRunProgress },
                modifier = Modifier.fillMaxWidth(),
                color = lab.accentCyan
            )
            OutlinedButton(
                onClick = onCancelRun,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cancel_strategy_run_button")
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Cancel Simulation (${(state.strategyRunProgress * 100).toInt()}%)")
            }
        } else {
            Button(
                onClick = onRunStrategy,
                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("run_strategy_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Run Strategy on Archive", fontWeight = FontWeight.Bold)
            }
        }

        state.strategyRunMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
        }
    }

    // Modal Settings Bottom Sheet (Web-parity: Editable Pine input.* fields + Execution & Zone A-D tuning)
    if (showSettingsModal && (settingsTargetTemplate != null || settingsTargetCustom != null)) {
        val targetTitle = settingsTargetCustom?.name ?: settingsTargetTemplate?.title ?: "Script Settings"
        val tmpl = settingsTargetTemplate
        val cfg = state.editorConfig
        var showAdvancedOverrides by remember { mutableStateOf(false) }
        ModalBottomSheet(
            onDismissRequest = { showSettingsModal = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(targetTitle, style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                        Text(
                            "${state.parsedPineInputs.size} editable Pine inputs • Apply updates script & runs",
                            style = MaterialTheme.typography.labelSmall,
                            color = lab.accentCyan
                        )
                    }
                    IconButton(onClick = { showSettingsModal = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = lab.textSecondary)
                    }
                }

                // 1. Editable Pine Inputs parsed directly from script source (matches web openSettings)
                if (state.parsedPineInputs.isNotEmpty()) {
                    val grouped = state.parsedPineInputs.groupBy { it.group }
                    grouped.forEach { (grp, items) ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(grp, style = MaterialTheme.typography.titleSmall, color = lab.accentCyan, fontWeight = FontWeight.Bold)
                                items.forEach { inp ->
                                    val curVal = state.pineInputValues[inp.variable] ?: inp.value
                                    when {
                                        inp.type == "bool" -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(inp.title, style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                                                Switch(
                                                    checked = curVal.equals("true", ignoreCase = true),
                                                    onCheckedChange = { onUpdatePineInput(inp.variable, it.toString()) }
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
                                                            onClick = { onUpdatePineInput(inp.variable, opt) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        else -> {
                                            OutlinedTextField(
                                                value = curVal,
                                                onValueChange = { onUpdatePineInput(inp.variable, it) },
                                                label = { Text("${inp.title} (${inp.type})", fontSize = 11.sp) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "This script has no supported input.* declarations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textSecondary
                    )
                }

                // 2. Collapsible Execution & Zone A-D Overrides
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedOverrides = !showAdvancedOverrides },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Global Execution & Zone A–D Overrides", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Text(if (showAdvancedOverrides) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        AnimatedVisibility(visible = showAdvancedOverrides) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Entry / Stop Buffer (points)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0.0, 10.0, 20.0, 30.0, 40.0).forEach { buf ->
                                        SelectablePill(
                                            label = "${buf.toInt()}pt",
                                            selected = cfg.bufferPoints == buf,
                                            onClick = { onUpdateConfig { it.copy(bufferPoints = buf) } }
                                        )
                                    }
                                }

                                Text("Overnight Carry Exit Policy", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CarryPolicy.entries.forEach { cp ->
                                        SelectablePill(
                                            label = cp.label,
                                            selected = cfg.carryPolicy == cp,
                                            onClick = { onUpdateConfig { it.copy(carryPolicy = cp) } }
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = cfg.startDateIso,
                                        onValueChange = { v -> onUpdateConfig { it.copy(startDateIso = v) } },
                                        label = { Text("From UTC") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = cfg.endDateIso,
                                        onValueChange = { v -> onUpdateConfig { it.copy(endDateIso = v) } },
                                        label = { Text("Through UTC") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = cfg.riskUsdt.toInt().toString(),
                                        onValueChange = { v -> v.toDoubleOrNull()?.let { r -> onUpdateConfig { it.copy(riskUsdt = r.coerceIn(10.0, 10000.0)) } } },
                                        label = { Text("Risk (USDT)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { onUpdateConfig { it.copy(startDateIso = "2021-11-18", endDateIso = "2026-11-18") } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Text("Full 5Y archive", fontSize = 11.5.sp, color = lab.accentCyan)
                                    }
                                }

                                Text("Per-Zone A–D Controls", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                cfg.zones.forEach { z ->
                                    ZoneConfigAccordion(
                                        zone = z,
                                        expanded = expandedZone == z.zone,
                                        onToggleExpand = { expandedZone = if (expandedZone == z.zone) null else z.zone },
                                        onUpdate = { updated ->
                                            onUpdateConfig { cur ->
                                                cur.copy(zones = cur.zones.map { if (it.zone == z.zone) updated else it })
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedButton(
                        onClick = { showSettingsModal = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onApplyDynamicInputs()
                            onRunStrategy()
                            showSettingsModal = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(46.dp)
                            .testTag("apply_settings_and_run_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Apply Settings & Run", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Add Custom Pine v6 Script Modal (matches web addDialog)
    if (showAddScriptModal) {
        val blankStrategy = "//@version=6\nstrategy(\"New strategy\", overlay=true, initial_capital=100000)\nlength = input.int(20, \"Length\", minval=1)\naverage = ta.sma(close, length)\nplot(average, \"Average\", color=color.blue, linewidth=2)\nif ta.crossover(close, average)\n    strategy.entry(\"Long\", strategy.long)\nif ta.crossunder(close, average)\n    strategy.close(\"Long\")"
        val blankIndicator = "//@version=6\nindicator(\"New indicator\", overlay=true)\nlength = input.int(20, \"Length\", minval=1)\nplot(ta.ema(close, length), \"EMA\", color=color.orange, linewidth=2)"
        var addKind by remember { mutableStateOf("strategy") }
        var addCode by remember { mutableStateOf(blankStrategy) }
        ModalBottomSheet(
            onDismissRequest = { showAddScriptModal = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Add Pine v6 Script", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectablePill(
                        label = "Strategy",
                        selected = addKind == "strategy",
                        onClick = { addKind = "strategy"; addCode = blankStrategy }
                    )
                    SelectablePill(
                        label = "Indicator",
                        selected = addKind == "indicator",
                        onClick = { addKind = "indicator"; addCode = blankIndicator }
                    )
                }
                OutlinedTextField(
                    value = addCode,
                    onValueChange = { addCode = it },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAddScriptModal = false }, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onAddCustomScript("Custom $addKind", addKind, addCode, "User Pine v6 $addKind")
                            onRunStrategy()
                            showAddScriptModal = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Text("Add & Run in PineTS VM", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Modal Pine Script Editor (Update Script is strictly separate from Run Strategy)
    if (showCodeModal) {
        ModalBottomSheet(
            onDismissRequest = { showCodeModal = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pine Script Editor", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    OutlinedButton(onClick = { onRestorePineCode(); showCodeModal = false }) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
                var aiPrompt by remember { mutableStateOf("") }
                androidx.compose.runtime.LaunchedEffect(state.savedPineCode) {
                    if (state.savedPineCode.isNotBlank()) draftText = state.savedPineCode
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        placeholder = { Text("AI Prompt (e.g. 200 EMA sweep 3R BE 1R)", fontSize = 10.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont, fontSize = 11.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { if (aiPrompt.isNotBlank()) onGeneratePineWithAi(aiPrompt) },
                        enabled = !state.aiBusy && aiPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple, contentColor = lab.textPrimary)
                    ) {
                        Text(if (state.aiBusy) "..." else "AI Gen", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont, fontSize = 11.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .testTag("pine_code_textfield")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showCodeModal = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Close") }
                    Button(
                        onClick = {
                            onUpdatePineCode(draftText)
                            showCodeModal = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = lab.chartBg),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("update_pine_script_button")
                    ) { Text("Update Script", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun TableText(text: String, widthDp: Int, color: androidx.compose.ui.graphics.Color, bold: Boolean = false) {
    Text(
        text = text,
        fontFamily = MonoFont,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        maxLines = 1,
        modifier = Modifier.width(widthDp.dp)
    )
}

private fun fmtDurMs(ms: Long): String {
    if (ms <= 0L) return "0h"
    val totalHours = ms / 3_600_000L
    val days = totalHours / 24L
    val hours = totalHours % 24L
    return when {
        days > 0L -> "${days}d ${hours}h"
        totalHours > 0L -> "${totalHours}h"
        else -> "${(ms / 60_000L).coerceAtLeast(1L)}m"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HourBucketsTab(
    state: LabUiState,
    onToggleTimezone: () -> Unit,
    onSetBucketSize: (Int) -> Unit,
    onToggleExcluded: (Int, Int) -> Unit,
    onResetExclusions: () -> Unit
) {
    val lab = LocalLabColors.current
    val zoneFiltered = remember(state.allPositions, state.includedZones) {
        state.allPositions.filter { it.zone in state.includedZones }
    }
    val rows = remember(zoneFiltered, state.hourBucketSize, state.timezoneMode) {
        HourBucketsEngine.hourMatrix(zoneFiltered, state.hourBucketSize, state.timezoneMode)
    }
    val filteredStats = remember(zoneFiltered, state.excludedHours, state.timezoneMode) {
        if (state.excludedHours.isEmpty()) state.stats
        else HourBucketsEngine.summarizeFiltered(zoneFiltered, state.excludedHours, state.timezoneMode)
    }

    var delayMode by rememberSaveable { mutableStateOf(false) }
    val delayBuckets = remember(zoneFiltered, state.activeRunLabel) {
        val lbl = state.activeRunLabel.uppercase()
        val anchor = when {
            "SBM" in lbl -> 1019
            "GOLD" in lbl || "2PM" in lbl -> 840
            else -> 750
        }
        TradeAccounting.computeEntryDelayBuckets(zoneFiltered, state.includedZones, anchor)
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                "Hour Buckets & Time-of-Day Analysis",
                "Ported from hour-buckets.mjs • Exclude specific entry hours or inspect Entry-Delay Decay"
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectablePill(label = "Clock Hour (IST)", selected = !delayMode, onClick = { delayMode = false })
                SelectablePill(label = "Entry Delay (After Formation)", selected = delayMode, onClick = { delayMode = true })
            }
        }
        if (delayMode) {
            val lateBuckets = delayBuckets.filter { it.minMinutes >= 480 && it.trades > 0 }
            val lateNet = lateBuckets.sumOf { it.netPnlUsd }
            val lateWins = lateBuckets.sumOf { it.decisiveWins }
            val lateDec = lateBuckets.sumOf { it.decisiveWins + it.decisiveLosses }
            val lateWr = if (lateDec > 0) (lateWins * 100.0) / lateDec else 0.0
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Entry-Delay Decay Curve", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        val maxAbs = delayBuckets.maxOfOrNull { kotlin.math.abs(it.netPnlUsd) }?.coerceAtLeast(1.0) ?: 1.0
                        delayBuckets.forEach { b ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(b.label, fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.width(54.dp))
                                val frac = (kotlin.math.abs(b.netPnlUsd) / maxAbs).toFloat().coerceIn(0.04f, 1f)
                                Box(
                                    modifier = Modifier.weight(1f).height(10.dp).background(lab.panelBg, RoundedCornerShape(4.dp))
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(frac).height(10.dp).background(
                                            if (b.netPnlUsd >= 0) lab.bullish else lab.bearish,
                                            RoundedCornerShape(4.dp)
                                        )
                                    )
                                }
                                Text(
                                    "${fmtUsd(b.netPnlUsd)} (${fmtPct(b.winRatePct)})",
                                    fontFamily = MonoFont,
                                    fontSize = 9.5.sp,
                                    color = if (b.netPnlUsd >= 0) lab.bullish else lab.bearish
                                )
                            }
                        }
                        if (lateBuckets.isNotEmpty()) {
                            Text(
                                "Fills > 8h after formation: ${fmtUsd(lateNet)} (${fmtPct(lateWr)} WR across ${lateBuckets.sumOf { it.trades }} trades)",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = if (lateNet < 0) lab.warningAmber else lab.bullish
                            )
                        }
                    }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HourBucketsEngine.HOUR_BUCKET_SIZES.forEach { sz ->
                            SelectablePill(
                                label = "${sz}h",
                                selected = state.hourBucketSize == sz,
                                onClick = { onSetBucketSize(sz) }
                            )
                        }
                        SelectablePill(
                            label = state.timezoneMode.label,
                            selected = true,
                            onClick = onToggleTimezone
                        )
                        if (state.excludedHours.isNotEmpty()) {
                            SelectablePill(
                                label = "Reset (${state.excludedHours.size}h)",
                                selected = false,
                                accentColor = lab.warningAmber,
                                onClick = onResetExclusions
                            )
                        }
                    }
                    filteredStats?.let { st ->
                        HorizontalDivider(color = lab.subtleBorder)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                KpiCard("Filtered Net", fmtUsd(st.reportedNet), valueColor = if (st.reportedNet >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                                KpiCard("Win Rate", fmtPct(st.winRate), valueColor = lab.accentCyan, modifier = Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                KpiCard("Profit Factor", fmtRatio(st.profitFactor), valueColor = lab.tokyoPurple, modifier = Modifier.weight(1f))
                                KpiCard("Closed Trades", fmtInt(st.closedPositions), valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

        }
        items(rows.size) { idx ->
            val r = rows[idx]
            val hoursInBucket = (0 until state.hourBucketSize).map { (r.startHour + it) % 24 }
            val isExcluded = hoursInBucket.all { it in state.excludedHours }
            val pnlCol = if (r.netPnl >= 0) lab.bullish else lab.bearish
            Card(
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isExcluded) lab.panelBg.copy(alpha = 0.5f) else lab.panelElevated
                ),
                border = BorderStroke(1.dp, if (isExcluded) lab.warningAmber.copy(alpha = 0.5f) else lab.subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExcluded(r.startHour, state.hourBucketSize) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${r.label} ${state.timezoneMode.label}" + if (isExcluded) " (EXCLUDED)" else "",
                            fontFamily = MonoFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isExcluded) lab.warningAmber else lab.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = fmtUsd(r.netPnl),
                            fontFamily = MonoFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isExcluded) lab.textSecondary else pnlCol,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "${r.trades} trd • ${r.wins}W / ${r.losses}L • WR ${fmtPct(r.winRate, 1)} • PF ${fmtRatio(r.profitFactor)}",
                        fontFamily = MonoFont,
                        fontSize = 10.5.sp,
                        color = lab.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarMatrixTab(state: LabUiState) {
    val lab = LocalLabColors.current
    val tzOffset = remember(state.timezoneMode) {
        if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
    }
    val positions = remember(state.allPositions, state.includedZones) {
        state.allPositions.filter { it.zone in state.includedZones }
    }
    val years = remember(positions, tzOffset) {
        positions.map { Instant.ofEpochMilli(it.exitMs).atOffset(tzOffset).year }.distinct().sorted()
    }
    var selectedYear by remember(years) { mutableStateOf(years.lastOrNull() ?: 2026) }
    var expandedMonth by remember { mutableStateOf<Int?>(null) }

    val yearPositions = remember(positions, selectedYear, tzOffset) {
        positions.filter { Instant.ofEpochMilli(it.exitMs).atOffset(tzOffset).year == selectedYear }
    }
    val monthlyMap = remember(yearPositions, tzOffset) {
        yearPositions.groupBy { Instant.ofEpochMilli(it.exitMs).atOffset(tzOffset).monthValue }
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                "Multi-Year Monthly Calendar Matrix",
                "Tap any month card to inspect the 7-column day-by-day P&L grid (${state.timezoneMode.label})"
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                years.forEach { yr ->
                    SelectablePill(
                        label = yr.toString(),
                        selected = selectedYear == yr,
                        onClick = { selectedYear = yr; expandedMonth = null }
                    )
                }
            }
        }
        // 12-month grid (3 columns x 4 rows)
        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        items(4) { rowIdx ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (colIdx in 0 until 3) {
                    val m = rowIdx * 3 + colIdx + 1
                    val mTrades = monthlyMap[m].orEmpty()
                    val mPnl = mTrades.sumOf { it.reportedPnl }
                    val mWins = mTrades.count { it.isWin }
                    val mLosses = mTrades.count { it.isLoss }
                    val isExp = expandedMonth == m
                    val col = when {
                        mTrades.isEmpty() -> lab.textSecondary
                        mPnl >= 0 -> lab.bullish
                        else -> lab.bearish
                    }
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isExp) lab.accentCyan.copy(alpha = 0.16f) else lab.panelElevated
                        ),
                        border = BorderStroke(1.dp, if (isExp) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { expandedMonth = if (isExp) null else m }
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("${monthNames[m - 1]} $selectedYear", fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = lab.textPrimary, maxLines = 1)
                            Text(
                                if (mTrades.isEmpty()) "—" else fmtUsd(mPnl),
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = col,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                "${mTrades.size}t ${mWins}W/${mLosses}L",
                                fontFamily = MonoFont,
                                fontSize = 9.sp,
                                color = lab.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

        }

        // Expanded 7-column Day-by-Day Calendar for selected month
        expandedMonth?.let { month ->
            val ym = YearMonth.of(selectedYear, month)
            val daysInMonth = ym.lengthOfMonth()
            val firstDow = ym.atDay(1).dayOfWeek.value % 7 // 0=Sun..6=Sat
            val dayTrades = monthlyMap[month].orEmpty().groupBy {
                Instant.ofEpochMilli(it.exitMs).atOffset(tzOffset).dayOfMonth
            }
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${monthNames[month - 1]} $selectedYear Daily Breakdown",
                            style = MaterialTheme.typography.titleSmall,
                            color = lab.accentCyan
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { d ->
                                Text(
                                    d,
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.textSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        val totalCells = firstDow + daysInMonth
                        val weeks = (totalCells + 6) / 7
                        for (w in 0 until weeks) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (dow in 0 until 7) {
                                    val cellIdx = w * 7 + dow
                                    val dayNum = cellIdx - firstDow + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val list = dayTrades[dayNum].orEmpty()
                                        val pnl = list.sumOf { it.reportedPnl }
                                        val bg = when {
                                            list.isEmpty() -> lab.panelBg
                                            pnl >= 0 -> lab.bullish.copy(alpha = 0.22f)
                                            else -> lab.bearish.copy(alpha = 0.22f)
                                        }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(bg, RoundedCornerShape(4.dp))
                                                .padding(3.dp)
                                        ) {
                                            Text("$dayNum", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textSecondary)
                                            if (list.isNotEmpty()) {
                                                Text(
                                                    "${if (pnl >= 0) "+" else ""}${pnl.toInt()}",
                                                    fontFamily = MonoFont,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (pnl >= 0) lab.bullish else lab.bearish,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f))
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
