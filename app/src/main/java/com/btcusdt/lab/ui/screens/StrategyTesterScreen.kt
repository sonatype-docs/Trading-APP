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
import androidx.compose.material.icons.filled.Bookmark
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
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.foundation.layout.defaultMinSize
import com.btcusdt.lab.ui.components.LabPrimaryButton
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

private enum class TesterTab(val title: String) {
    OVERVIEW("Overview"),
    PERFORMANCE("Performance"),
    BE_ANALYSER("BE Analyser"),
    ZONES("Zones"),
    HOUR_BUCKETS("Hour Buckets"),
    CALENDAR("Calendar"),
    TRADES("Trades"),
    NATIVE_PRESETS("Presets 36×3"),
    PINE_EDITOR("Pine Editor")
}

@Composable
fun StrategyTesterScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onToggleZone: (String) -> Unit,
    onSetZones: (Set<String>) -> Unit,
    onToggleExcludeWeekends: () -> Unit = {},
    onUpdatePerfTuning: (Set<String>, Set<Int>, Boolean, String) -> Unit = { _, _, _, _ -> },
    onUpdatePerfPrecision: (Double, Double) -> Unit = { _, _ -> },
    onUpdateBeOverride: (String, Double, Double) -> Unit = { _, _, _ -> },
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
    onGeneratePineWithAi: (String) -> Unit = {},
    onSelectTlNativePreset: (String) -> Unit = {},
    onRunTlNativeMatrix: () -> Unit = {},
    onApplyTlNativeRow: (String, MarketSymbol) -> Unit = { _, _ -> },
    onSaveComboStrategy: (String?) -> Unit = {}
) {
    val lab = LocalLabColors.current
    val pagerState = rememberPagerState(initialPage = TesterTab.OVERVIEW.ordinal) { TesterTab.entries.size }
    val pagerScope = rememberCoroutineScope()
    val activeTab = TesterTab.entries[pagerState.currentPage]
    var showScriptMenu by remember { mutableStateOf(false) }
    var showSymbolMenu by remember { mutableStateOf(false) }
    var showPushDialog by remember { mutableStateOf(false) }
    var pushRiskText by remember { mutableStateOf("7.5") }
    var pushDryRun by remember { mutableStateOf(true) }
    var showSaveComboDialog by remember { mutableStateOf(false) }
    var comboNameInput by remember { mutableStateOf("") }

    if (showSaveComboDialog) {
        AlertDialog(
            onDismissRequest = { showSaveComboDialog = false },
            containerColor = lab.panelElevated,
            title = { Text("Save Preset + Fine-Tuning Combo", color = lab.accentCyan, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves ${state.activeRunLabel} (${state.activeSymbol.displayPair}) with Weekdays, 2H IST, Precision (SL +${state.perfSlCushionR}R / TP -${state.perfTpTrimR}R), BE Mode (${state.beOverrideMode}), and Zones.",
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    OutlinedTextField(
                        value = comboNameInput,
                        onValueChange = { comboNameInput = it },
                        label = { Text("Combo Name (optional)") },
                        placeholder = { Text("${state.activeRunLabel} (${state.activeSymbol.displayPair})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveComboDialog = false
                        onSaveComboStrategy(comboNameInput.ifBlank { null })
                        comboNameInput = ""
                    }
                ) {
                    Text("Save Combo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveComboDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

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
                    val parsedR = pushRiskText.toDoubleOrNull() ?: 7.5
                    OutlinedTextField(
                        value = pushRiskText,
                        onValueChange = { pushRiskText = it },
                        label = { Text("MT5 Risk ($ on 5K • 10x = \$${"%.0f".format(parsedR * 10)})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "\$${"%.2f".format(parsedR)} on \$5K MT5 → \$${"%.2f".format(parsedR * 10)} on \$100K (10x copier)",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.accentCyan
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dry-Run Mode", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                            Text(if (pushDryRun) "Paper alerts only (recommended)" else "LIVE MT5 orders!", fontSize = 11.sp, color = if (pushDryRun) lab.warningAmber else lab.bearish)
                        }
                        Switch(checked = pushDryRun, onCheckedChange = { pushDryRun = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val r = pushRiskText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 7.5
                        showPushDialog = false
                        onPushToAutoTrader(r, pushDryRun, true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pushDryRun) lab.warningAmber else lab.bullish,
                        contentColor = Color.Black
                    )
                ) { Text(if (pushDryRun) "Push Dry-Run" else "Push & Arm LIVE", fontWeight = FontWeight.SemiBold) }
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
                    .padding(horizontal = 8.dp),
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
                            .padding(vertical = 4.dp)
                            .testTag("strategy_script_dropdown_trigger")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Strategy Tester", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                            if (state.wsConnected) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = lab.bullish.copy(alpha = 0.18f),
                                    border = BorderStroke(0.5.dp, lab.bullish.copy(alpha = 0.65f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(lab.bullish))
                                        Text("LIVE", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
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
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.accentCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        HorizontalDivider(color = lab.subtleBorder)
                        Text(
                            "Built-in Strategies",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.textMuted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        StrategyPresetTemplate.entries.forEach { tmpl ->
                            val isCombinedChecked = state.chartScripts.any { it.id == "tpl_${tmpl.id}" && it.visible }
                            val isCur = isCombinedChecked || (!state.isCustomMatrixApplied && state.activeCustomScriptId == null && state.selectedTemplate == tmpl && activeStratCount <= 1)
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tmpl.title, color = if (isCur) lab.accentCyan else lab.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(tmpl.subtitle, color = lab.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            extraBundled.forEach { asset ->
                                val isCurAsset = state.chartScripts.any { it.id == "asset_${asset.fileName}" && it.visible }
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(asset.title, color = if (isCurAsset) lab.accentCyan else lab.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${asset.fileName} • ${asset.version} • ${asset.lineCount} lines", color = lab.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            attachedMatrix.forEach { cs ->
                                val isCur = cs.visible
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cs.name, color = if (isCur) lab.bullish else lab.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                val subStats = cs.stats?.let { "${fmtUsd(it.reportedNet)} • ${it.closedPositions} trd" } ?: cs.subtitle
                                                Text(subStats, color = lab.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(saved.name, color = if (isCur) lab.bullish else lab.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(saved.subtitle, color = lab.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            .padding(end = 8.dp)
                            .clickable { showSymbolMenu = true }
                            .testTag("strategy_symbol_dropdown")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                when (state.activeSymbol) {
                                    MarketSymbol.XAUUSD -> "XAU"
                                    MarketSymbol.NAS100 -> "NAS"
                                    MarketSymbol.US500 -> "S&P"
                                    MarketSymbol.BTCUSDT -> "BTC"
                                    MarketSymbol.XAGUSD -> "XAG"
                                },
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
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
                        MarketSymbol.entries.forEach { sym ->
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = lab.bullish,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = { showSaveComboDialog = true },
                    modifier = Modifier
                        .size(LabSpacing.minTap)
                        .testTag("save_combo_header_button")
                ) {
                    Icon(Icons.Default.Bookmark, contentDescription = "Save Combo Strategy", tint = lab.accentCyan)
                }
                IconButton(
                    onClick = onExportCsv,
                    modifier = Modifier
                        .size(LabSpacing.minTap)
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

        val tunedPositions by androidx.compose.runtime.produceState(
            initialValue = TradeAccounting.filterByPerfTuning(
                positions = state.allPositions,
                excludedWeekdays = state.perfExcludedWeekdays,
                excludedHours = state.perfExcludedHours,
                skipNewsDays = state.perfSkipNewsDays,
                directionFilter = state.perfDirectionFilter
            ),
            state.allPositions,
            state.hourlyCandles,
            state.minuteArchive?.lastMs,
            state.activeSimNativeFiveEma,
            state.perfExcludedWeekdays,
            state.perfExcludedHours,
            state.perfSkipNewsDays,
            state.perfDirectionFilter,
            state.perfSlCushionR,
            state.perfTpTrimR,
            state.beOverrideMode,
            state.beLockTriggerR,
            state.beLockProfitR
        ) {
            val perfFiltered = TradeAccounting.filterByPerfTuning(
                positions = state.allPositions,
                excludedWeekdays = state.perfExcludedWeekdays,
                excludedHours = state.perfExcludedHours,
                skipNewsDays = state.perfSkipNewsDays,
                directionFilter = state.perfDirectionFilter
            )
            value = if (state.activeSimNativeFiveEma || (state.perfSlCushionR <= 0.0 && state.perfTpTrimR <= 0.0 && state.beOverrideMode == "NONE")) {
                perfFiltered
            } else {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val precApplied = TradeAccounting.applyPrecisionTuning(
                        positions = perfFiltered,
                        candles = state.hourlyCandles,
                        slCushionR = state.perfSlCushionR,
                        tpTrimR = state.perfTpTrimR,
                        minuteArchive = state.minuteArchive
                    )
                    TradeAccounting.applyBeOverride(
                        positions = precApplied,
                        candles = state.hourlyCandles,
                        mode = state.beOverrideMode,
                        lockTriggerR = state.beLockTriggerR,
                        lockProfitR = state.beLockProfitR,
                        minuteArchive = state.minuteArchive
                    )
                }
            }
        }
        val tunedState = remember(state, tunedPositions) {
            if (tunedPositions === state.allPositions) {
                state
            } else {
                val tzOff = if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
                val effTuned = if (state.excludeWeekends) tunedPositions.filter { !isWeekendTime(it.entryMs, tzOff) } else tunedPositions
                val recomputedStats = TradeAccounting.computeStats(
                    allPositions = effTuned,
                    includedZones = state.includedZones,
                    openPositions = state.openPositionsCount,
                    brokerEngineDrawdown = null
                )
                state.copy(allPositions = tunedPositions, stats = recomputedStats)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            when (TesterTab.entries[page]) {
                TesterTab.OVERVIEW -> OverviewTab(
                    state = tunedState,
                    onToggleZone = onToggleZone,
                    onSetZones = onSetZones,
                    onToggleExcludeWeekends = onToggleExcludeWeekends,
                    onSaveComboStrategy = onSaveComboStrategy,
                    onUpdatePerfPrecision = onUpdatePerfPrecision,
                    onUpdateBeOverride = onUpdateBeOverride
                )
                TesterTab.PERFORMANCE -> PerformanceTab(tunedState, onFocusTrade, onUpdatePerfTuning, onUpdatePerfPrecision)
                TesterTab.BE_ANALYSER -> BeAnalyserTab(state, onUpdateBeOverride)
                TesterTab.ZONES -> ZonesTab(tunedState, onToggleZone)
                TesterTab.HOUR_BUCKETS -> HourBucketsTab(
                    state = tunedState,
                    onToggleTimezone = onToggleTimezone,
                    onSetBucketSize = onSetHourBucketSize,
                    onToggleExcluded = onToggleHourBucketExcluded,
                    onResetExclusions = onResetHourExclusions
                )
                TesterTab.CALENDAR -> CalendarMatrixTab(tunedState)
                TesterTab.TRADES -> TradesTab(tunedState, onFocusTrade, onFitAllTrades, onExportCsv, onToggleTimezone)
                TesterTab.NATIVE_PRESETS -> NativePresetsTab(
                    state = state,
                    onSelectTlNativePreset = onSelectTlNativePreset,
                    onRunTlNativeMatrix = onRunTlNativeMatrix,
                    onApplyTlNativeRow = onApplyTlNativeRow
                )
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
        HorizontalDivider(color = lab.cardBorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(lab.panelBg)
                .padding(horizontal = LabSpacing.lg, vertical = LabSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LabPrimaryButton(
                text = "Push Live",
                onClick = { showPushDialog = true },
                containerColor = lab.bullish,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedButton(
                onClick = { showSaveComboDialog = true },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, lab.cardBorderSubtle),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = LabSpacing.minTap)
            ) {
                Icon(Icons.Default.Bookmark, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(LabSpacing.xs))
                Text("Save", style = MaterialTheme.typography.labelLarge, color = lab.accentCyan)
            }
            OutlinedButton(
                onClick = onExportCsv,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, lab.cardBorderSubtle),
                modifier = Modifier.weight(0.9f).defaultMinSize(minHeight = LabSpacing.minTap)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = lab.textBody, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(LabSpacing.xs))
                Text("CSV", style = MaterialTheme.typography.labelLarge, color = lab.textBody)
            }
        }
    }
}

@Composable
private fun NativePresetsTab(
    state: LabUiState,
    onSelectTlNativePreset: (String) -> Unit,
    onRunTlNativeMatrix: () -> Unit,
    onApplyTlNativeRow: (String, MarketSymbol) -> Unit
) {
    val lab = LocalLabColors.current
    var showPresetMenu by remember { mutableStateOf(false) }
    var symMatrixFilter by remember { mutableStateOf("ALL") }
    val resolved = remember(state.tlNativePreset, state.activeSymbol) {
        com.btcusdt.lab.engine.TlFibNativeEngine.resolvePreset(state.tlNativePreset, state.activeSymbol.symbol)
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("TL Fib Native • Preset & Ticker Matrix", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    Text(
                        "Active: ${state.activeSymbol.symbol} → ${resolved.resolvedPreset} (Trend ${if (resolved.trendFilter) "EMA ${resolved.trendEmaLen}" else "OFF"} • Days ${resolved.daysPattern})",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    Text(
                        "Zones: A(${resolved.aOn}: ${resolved.aEntry}/${resolved.aStop}/${resolved.aTarget}) • B(${resolved.bOn}: ${resolved.bEntry}/${resolved.bStop}/${resolved.bTarget}) • C(${resolved.cOn}: ${resolved.cEntry}/${resolved.cStop}/${resolved.cTarget})",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(onClick = { showPresetMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(state.tlNativePreset, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            DropdownMenu(expanded = showPresetMenu, onDismissRequest = { showPresetMenu = false }) {
                                com.btcusdt.lab.engine.TlFibNativeEngine.RESEARCH_PRESETS.forEach { presetOpt ->
                                    DropdownMenuItem(
                                        text = { Text(presetOpt, fontSize = 13.sp) },
                                        onClick = {
                                            showPresetMenu = false
                                            onSelectTlNativePreset(presetOpt)
                                        }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = onRunTlNativeMatrix,
                            enabled = !state.isRunningTlNativeMatrix,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg)
                        ) {
                            Text(if (state.isRunningTlNativeMatrix) "Scanning…" else "Scan All 36×3", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (state.isRunningTlNativeMatrix) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (state.tlNativeMatrixRows.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "BTCUSDT", "XAUUSD", "NAS100").forEach { fSym ->
                        SelectablePill(
                            label = if (fSym == "ALL") "All Tickers (${state.tlNativeMatrixRows.size})" else fSym.removeSuffix("USDT"),
                            selected = symMatrixFilter == fSym,
                            onClick = { symMatrixFilter = fSym }
                        )
                    }
                }
            }
            val rows = state.tlNativeMatrixRows.filter { symMatrixFilter == "ALL" || it.symbol == symMatrixFilter }
            items(rows, key = { "${it.symbol}_${it.preset}" }) { row ->
                val symEnum = when (row.symbol) {
                    "XAUUSD" -> MarketSymbol.XAUUSD
                    "NAS100" -> MarketSymbol.NAS100
                    else -> MarketSymbol.BTCUSDT
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = lab.panelElevated,
                    border = BorderStroke(1.dp, if (row.netPnl > 0) lab.bullish.copy(alpha = 0.35f) else lab.subtleBorder),
                    modifier = Modifier.fillMaxWidth().clickable { onApplyTlNativeRow(row.preset, symEnum) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${row.symbol.removeSuffix("USDT")} • ${row.preset}", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${row.trades}T • WR ${fmtPct(row.winRate, 1)} • PF ${fmtRatio(row.profitFactor)} • DD ${fmtUsd(-row.maxDrawdown)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        }
                        Text(fmtUsd(row.netPnl), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (row.netPnl >= 0) lab.bullish else lab.bearish)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private data class CombinedSizingStats(
    val label: String, val net: String, val dd: String, val rf: String, val longestDd: String,
    val sharpe: String, val sortino: String, val calmar: String, val ulcer: String, val sqn: String,
    val grMo: String, val grQtr: String, val worstDay: String, val bestMo: String, val worstMo: String,
    val mc500: String, val mcP50: String, val mcP95: String, val mcP99: String
)

@Composable
private fun CombinedLivePortfolioCard() {
    val lab = LocalLabColors.current
    var sizingIdx by rememberSaveable { mutableIntStateOf(0) } // 0=3-Strat $7.5 (LIVE), 1=3-Strat $10, 2=3-Strat $12.5
    var showCorr by rememberSaveable { mutableStateOf(true) }
    var showYoy by rememberSaveable { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }

    val s = when (sizingIdx) {
        1 -> CombinedSizingStats("\$10×3", "+\$4,981", "\$267", "18.68", "186d", "2.15", "4.10", "3.74", "1.45%", "5.61", "47/61 (77%)", "19/21 (91%)", "-\$52", "+\$330", "-\$160", "9.36%", "\$340", "\$560", "\$710")
        2 -> CombinedSizingStats("\$12.5×3", "+\$6,227", "\$333", "18.68", "186d", "2.15", "4.10", "3.74", "1.81%", "5.61", "47/61 (77%)", "19/21 (91%)", "-\$65", "+\$412", "-\$200", "21.5%", "\$425", "\$700", "\$887")
        else -> CombinedSizingStats("\$7.5×3", "+\$3,736", "\$200", "18.68", "186d", "2.15", "4.10", "3.74", "1.09%", "5.61", "47/61 (77%)", "19/21 (91%)", "-\$39", "+\$248", "-\$120", "1.07%", "\$255", "\$420", "\$532")
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "LIVE 3-STRAT • NDX100 (EMA5 + LIQ60 + ORB15)",
                        style = MaterialTheme.typography.titleSmall,
                        color = lab.bullish,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "2,970 trd (48.7/mo) • 38.0% WR • PF 1.27 • 5/5 yrs green • 0.5pt slip",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = lab.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = lab.bullish.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.5f))
                ) {
                    Text(
                        "LIVE ${s.label}",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.bullish,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Sizing selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("\$7.5×3 Live", "\$10×3 Growth", "\$12.5×3 Full").forEachIndexed { idx, txt ->
                    val sel = sizingIdx == idx
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) lab.accentCyan.copy(alpha = 0.2f) else lab.panelBg,
                        border = BorderStroke(1.dp, if (sel) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier.weight(1f).clickable { sizingIdx = idx }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text(
                                txt,
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sel) lab.accentCyan else lab.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Core KPI Grid (2 rows x 4)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KpiMiniBox("NET 5Y", s.net, lab.bullish, Modifier.weight(1f))
                KpiMiniBox("MAX DD", s.dd, lab.warningAmber, Modifier.weight(1f))
                KpiMiniBox("RF", s.rf, lab.accentCyan, Modifier.weight(1f))
                KpiMiniBox("SQN", s.sqn, lab.bullish, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KpiMiniBox("SHARPE", s.sharpe, lab.textPrimary, Modifier.weight(1f))
                KpiMiniBox("GREEN MO", s.grMo.substringBefore(" "), lab.bullish, Modifier.weight(1f))
                KpiMiniBox("GREEN QTR", s.grQtr.substringBefore(" "), lab.bullish, Modifier.weight(1f))
                KpiMiniBox("MC \$500", s.mc500, if (sizingIdx == 2) lab.warningAmber else lab.bullish, Modifier.weight(1f))
            }

            AnimatedVisibility(visible = showCorr) {
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("CORRELATION & SOLO BREAKDOWN", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        Text("Daily r: EMA5 vs LIQ60 = +0.029 • ORB15 vs EMA5 = +0.011 • ORB15 vs LIQ60 = +0.210", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary)
                        Text("Solo @\$7.5R → EMA5 +\$910 • LIQ60 +\$1,646 • NY ORB15 +\$1,181 (Spr/R 1.62%)", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                        Text("Fleet 3M Projection (1x/1.5x/15x/8x): +\$4,782 normal (95–97.5% pass, 0% daily breach)", fontFamily = MonoFont, fontSize = 10.sp, color = lab.bullish)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectablePill(label = if (showCorr) "Corr/3M ▲" else "Corr/3M ▾", selected = showCorr, onClick = { showCorr = !showCorr }, accentColor = lab.accentCyan)
                SelectablePill(label = if (showYoy) "YoY ▲" else "YoY ▾", selected = showYoy, onClick = { showYoy = !showYoy }, accentColor = lab.accentCyan)
                SelectablePill(label = if (showRules) "Rules ▲" else "Rules ▾", selected = showRules, onClick = { showRules = !showRules }, accentColor = lab.bullish)
            }

            AnimatedVisibility(visible = showYoy) {
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NY ORB 15m YOY (@\$15R) — 5/5 FULL YEARS GREEN", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        listOf(
                            "2021 (Dec): +\$178  | 2022: +\$582 (Bear winner)",
                            "2023      : +\$394  | 2024: +\$769",
                            "2025      : +\$317  | 2026: +\$122"
                        ).forEach { line ->
                            Text(line, fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showRules) {
                Surface(shape = RoundedCornerShape(8.dp), color = lab.panelBg, border = BorderStroke(1.dp, lab.subtleBorder), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("1 • 5 EMA (Magic 51560 • \$7.5R)", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                        Text("15m S / 60m L • exp2 • 1:4.0R • Lock +1.5@2.0 • 1/day • Wed–Fri 14–22 IST", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                        HorizontalDivider(color = lab.subtleBorder)
                        Text("2 • LIQ60 SWEEP (Magic 60501 • \$7.5R)", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        Text("60m sweep inside prev bar • H1 EMA50 • exp1 • 1:5.0R • Lock +1.5@2.0 • 2/d (1W) • Mon–Fri 24h", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                        HorizontalDivider(color = lab.subtleBorder)
                        Text("3 • NY ORB 15m (Magic 60502 • \$7.5R)", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                        Text("09:30–09:45 NY ORB (DST) • 15m breakout • H1 EMA20 • OPP SL • 1:3.0R • Lock +1.5@2.0 • exp1 • 2/d (1W) • Hold", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = lab.panelBg,
        border = BorderStroke(1.dp, lab.subtleBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted, maxLines = 1)
            Text(value, fontFamily = MonoFont, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun OverviewTab(
    state: LabUiState,
    onToggleZone: (String) -> Unit,
    onSetZones: (Set<String>) -> Unit,
    onToggleExcludeWeekends: () -> Unit,
    onSaveComboStrategy: (String?) -> Unit = {},
    onUpdatePerfPrecision: (Double, Double) -> Unit = { _, _ -> },
    onUpdateBeOverride: (String, Double, Double) -> Unit = { _, _, _ -> }
) {
    val lab = LocalLabColors.current
    val stats = state.stats ?: return
    var showSaveComboDialog by remember { mutableStateOf(false) }
    var comboNameInput by remember { mutableStateOf("") }

    if (showSaveComboDialog) {
        AlertDialog(
            onDismissRequest = { showSaveComboDialog = false },
            containerColor = lab.panelElevated,
            title = { Text("Save Preset + Fine-Tuning Combo", color = lab.accentCyan, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saves ${state.activeRunLabel} (${state.activeSymbol.displayPair}) with Weekdays, 2H IST, Precision (SL +${state.perfSlCushionR}R / TP -${state.perfTpTrimR}R), BE Mode (${state.beOverrideMode}), and Zones.",
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    OutlinedTextField(
                        value = comboNameInput,
                        onValueChange = { comboNameInput = it },
                        label = { Text("Combo Name (optional)") },
                        placeholder = { Text("${state.activeRunLabel} (${state.activeSymbol.displayPair})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveComboDialog = false
                        onSaveComboStrategy(comboNameInput.ifBlank { null })
                        comboNameInput = ""
                    }
                ) {
                    Text("Save Combo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveComboDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            CombinedLivePortfolioCard()
        }
        val nativeRun = state.chartScripts.lastOrNull {
            it.visible && (it.id.startsWith("silver_chart_") || it.id.startsWith("st_chart_"))
        }?.stats
        if (nativeRun != null && nativeRun.closedPositions != stats.closedPositions) {
            item {
                DisclaimerBanner(
                    text = "Strategy filters show ${stats.closedPositions} of ${nativeRun.closedPositions} preset trades. The matrix shows the full preset before Strategy filters."
                )
            }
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { expandEdge = !expandEdge },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Edge Health: ${edgeReport.summary}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = edgeCol,
                                modifier = Modifier.weight(1f)
                            )
                            Text(if (expandEdge) "Hide" else "30D/90D", fontSize = 11.sp, color = lab.accentCyan)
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

        // Feature #8: Rolling 30D / 90D Edge Decay Early-Warning Badge (single instance)

        if (state.isRunningStrategy) {
            item {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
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
                                fontWeight = FontWeight.SemiBold,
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
            val isFourZoneScope = !state.isCustomMatrixApplied &&
                state.activeCustomScriptId == null &&
                !state.activeRunLabel.startsWith("Liq Sweep") &&
                state.allPositions.any { it.zone in setOf("A", "B", "C", "D") }
            if (isFourZoneScope) {
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Zone Inclusion Scope", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                SelectablePill(
                                    label = if (state.excludeWeekends) "No Sat/Sun: ON" else "No Sat/Sun: OFF",
                                    selected = state.excludeWeekends,
                                    onClick = onToggleExcludeWeekends,
                                    accentColor = lab.warningAmber
                                )
                                Text(
                                    "All",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.accentCyan,
                                    modifier = Modifier
                                        .clickable { onSetZones(setOf("A", "B", "C", "D")) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                        .testTag("zone_filter_all")
                                )
                                Text(
                                    "None",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary,
                                    modifier = Modifier
                                        .clickable { onSetZones(emptySet()) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                        .testTag("zone_filter_none")
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Selected Script Scope",
                                    fontSize = 11.sp,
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SelectablePill(
                                    label = "Save Combo",
                                    selected = true,
                                    onClick = { showSaveComboDialog = true },
                                    accentColor = lab.accentCyan
                                )
                            }
                        }
                        val hasPrecision = state.perfSlCushionR > 0.0 || state.perfTpTrimR > 0.0
                        val hasBeOverride = state.beOverrideMode != "NONE"
                        if (hasPrecision || hasBeOverride) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (state.perfSlCushionR > 0.0) {
                                    SelectablePill(
                                        label = "SL +${"%.2f".format(state.perfSlCushionR)}R ✕",
                                        selected = true,
                                        accentColor = lab.accentCyan,
                                        onClick = { onUpdatePerfPrecision(0.0, state.perfTpTrimR) }
                                    )
                                }
                                if (state.perfTpTrimR > 0.0) {
                                    SelectablePill(
                                        label = "TP -${"%.2f".format(state.perfTpTrimR)}R ✕",
                                        selected = true,
                                        accentColor = lab.warningAmber,
                                        onClick = { onUpdatePerfPrecision(state.perfSlCushionR, 0.0) }
                                    )
                                }
                                if (hasBeOverride) {
                                    val beLbl = if (state.beOverrideMode == "PROFIT_LOCK") {
                                        "Lock +${"%.2f".format(state.beLockProfitR)}R@${"%.1f".format(state.beLockTriggerR)}R ✕"
                                    } else "No-BE ✕"
                                    SelectablePill(
                                        label = beLbl,
                                        selected = true,
                                        accentColor = if (state.beOverrideMode == "PROFIT_LOCK") lab.bullish else lab.warningAmber,
                                        onClick = { onUpdateBeOverride("NONE", state.beLockTriggerR, state.beLockProfitR) }
                                    )
                                }
                            }
                        }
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    fontSize = 11.sp,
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
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Prop-Firm Compliance (IST)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        Text("\$100K Acct", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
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
                    HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Target Pass Estimator (Realtime)", style = MaterialTheme.typography.labelMedium, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = phase1PctText,
                                onValueChange = { phase1PctText = it },
                                label = { Text("Phase 1 Target %", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (estDays1.isFinite()) "~${"%.1f".format(estDays1)} days (${fmtUsd(capital * p1Pct / 100.0, false)})" else "N/A (net ≤ 0)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (estDays1.isFinite()) lab.bullish else lab.bearish
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = phase2PctText,
                                onValueChange = { phase2PctText = it },
                                label = { Text("Phase 2 Target %", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (estDays2.isFinite()) "~${"%.1f".format(estDays2)} days (${fmtUsd(capital * p2Pct / 100.0, false)})" else "N/A (net ≤ 0)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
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
private fun PerformanceTab(
    state: LabUiState,
    onFocusTrade: (AccountedPosition) -> Unit = {},
    onUpdatePerfTuning: (Set<String>, Set<Int>, Boolean, String) -> Unit = { _, _, _, _ -> },
    onUpdatePerfPrecision: (Double, Double) -> Unit = { _, _ -> }
) {
    val lab = LocalLabColors.current
    if (state.stats == null) return
    var showDefinitions by remember { mutableStateOf(false) }
    var slHairR by remember { mutableStateOf(0.10) }
    var tpHairR by remember { mutableStateOf(0.15) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    infoDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            containerColor = lab.panelElevated,
            titleContentColor = lab.textPrimary,
            textContentColor = lab.textSecondary,
            title = { Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) },
            text = { Text(body, fontSize = 13.sp, lineHeight = 17.sp) },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text("Got it", color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    val basePositions = remember(
        state.allPositions,
        state.includedZones,
        state.excludeWeekends,
        state.timezoneMode
    ) {
        val z = state.allPositions.filter { it.zone in state.includedZones }
        if (!state.excludeWeekends) z else {
            val off = if (state.timezoneMode == TimezoneMode.IST) 19_800_000L else 0L
            z.filter { p ->
                val d = ((p.entryMs + off) / 86_400_000L).toInt()
                val dow = ((d + 4) % 7 + 7) % 7
                dow != 0 && dow != 6
            }
        }
    }

    val excludedDaysSet = state.perfExcludedWeekdays
    val excludedHoursSet = state.perfExcludedHours
    val skipNewsDays = state.perfSkipNewsDays
    val dirFilter = state.perfDirectionFilter
    val anyWhatIf = excludedDaysSet.isNotEmpty() || excludedHoursSet.isNotEmpty() || skipNewsDays || dirFilter != "BOTH"

    val baselineStats = remember(basePositions, state.includedZones) {
        TradeAccounting.computeStats(basePositions, includedZones = state.includedZones)
    }
    val whatIfPositions = remember(
        basePositions, excludedDaysSet, excludedHoursSet, skipNewsDays, dirFilter
    ) {
        TradeAccounting.filterByPerfTuning(basePositions, excludedDaysSet, excludedHoursSet, skipNewsDays, dirFilter)
    }
    val stats = remember(whatIfPositions, state.includedZones, state.openPositionsCount) {
        TradeAccounting.computeStats(
            allPositions = whatIfPositions,
            includedZones = state.includedZones,
            openPositions = state.openPositionsCount,
            brokerEngineDrawdown = null
        )
    }

    val hairStats by androidx.compose.runtime.produceState(
        initialValue = com.btcusdt.lab.model.HairMissStats(
            totalDecisiveLosses = stats.losses,
            totalDecisiveWins = stats.wins,
            slHairThresholdR = slHairR,
            tpHairThresholdR = tpHairR
        ),
        whatIfPositions,
        state.includedZones,
        state.hourlyCandles,
        state.minuteArchive?.lastMs,
        slHairR,
        tpHairR
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            TradeAccounting.computeHairMissStats(
                positions = whatIfPositions,
                candles = state.hourlyCandles,
                includedZones = state.includedZones,
                slHairThresholdR = slHairR,
                tpHairThresholdR = tpHairR,
                minuteArchive = state.minuteArchive
            )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Interactive Strategy Tuner & Live What-If Simulator (all detailed sections remain below)
        item {
            val adv = baselineStats.advanced
            val overallPf = baselineStats.profitFactor.coerceAtLeast(0.5)
            val weakDays = remember(adv, overallPf) {
                adv.dayOfWeekMatrix.filter { it.trades >= 5 && (it.net < 0.0 || it.profitFactor < overallPf * 0.85) }.map { it.day }
            }
            val hourBuckets = remember(basePositions) {
                HourBucketsEngine.hourMatrix(basePositions, 2, TimezoneMode.IST)
            }
            val weakHours = remember(hourBuckets, overallPf) {
                hourBuckets.filter { it.trades >= 5 && (it.netPnl < 0.0 || it.profitFactor < overallPf * 0.85) }.map { it.startHour }.toSet()
            }
            val lossHotspotDays = remember(adv.dayOfWeekMatrix) {
                adv.dayOfWeekMatrix.filter { it.losses > 0 }
                    .sortedWith(compareByDescending<com.btcusdt.lab.model.DayOfWeekRow> { it.losses }.thenByDescending { it.maxLossStreak })
            }
            val lossHotspotHours = remember(hourBuckets) {
                hourBuckets.filter { it.losses > 0 }
                    .sortedWith(compareByDescending<com.btcusdt.lab.engine.HourBucketRow> { it.losses }.thenByDescending { it.maxLossStreak })
            }
            val macroCompare = remember(basePositions) {
                com.btcusdt.lab.engine.EconomicCalendar.compareNewsVsClean(basePositions)
            }
            val newsIsWeak = macroCompare.newsTrades >= 5 && (macroCompare.newsNet < 0.0 || macroCompare.newsPf < macroCompare.cleanPf * 0.92)
            val buyList = remember(basePositions) { basePositions.filter { it.side == "BUY" } }
            val sellList = remember(basePositions) { basePositions.filter { it.side == "SELL" } }
            val buyPf = remember(buyList) {
                val gp = buyList.filter { it.reportedPnl > 0 }.sumOf { it.reportedPnl }
                val gl = buyList.filter { it.reportedPnl < 0 }.sumOf { -it.reportedPnl }
                if (gl > 0) gp / gl else if (gp > 0) 99.0 else 0.0
            }
            val sellPf = remember(sellList) {
                val gp = sellList.filter { it.reportedPnl > 0 }.sumOf { it.reportedPnl }
                val gl = sellList.filter { it.reportedPnl < 0 }.sumOf { -it.reportedPnl }
                if (gl > 0) gp / gl else if (gp > 0) 99.0 else 0.0
            }

            val whatIfStats = remember(whatIfPositions, anyWhatIf, stats, baselineStats) {
                if (!anyWhatIf) stats else TradeAccounting.computeStats(whatIfPositions, includedZones = state.includedZones)
            }

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Strategy Tuner & Live What-If", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                            Text("Tap days, 2h IST windows, or side to test improvements live", fontSize = 11.sp, color = lab.textSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val nextDir = when {
                                        buyList.size >= 20 && sellList.size >= 20 && buyPf < 1.0 && sellPf > 1.1 -> "SELL"
                                        buyList.size >= 20 && sellList.size >= 20 && sellPf < 1.0 && buyPf > 1.1 -> "BUY"
                                        else -> "BOTH"
                                    }
                                    onUpdatePerfTuning(weakDays.toSet(), weakHours, newsIsWeak, nextDir)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Drop Weak", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                            }
                            if (anyWhatIf) {
                                TextButton(
                                    onClick = {
                                        onUpdatePerfTuning(emptySet(), emptySet(), false, "BOTH")
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("Reset", fontSize = 11.sp, color = lab.textMuted)
                                }
                            }
                        }
                    }

                    // 1. Plain-English Tuning Advice (based on actual PF drag, Hair-Miss, MFE/MAE)
                    val tpHairPct = hairStats.missedTpByHairPct
                    val slHairPct = hairStats.stoppedByHairPct
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (weakHours.isNotEmpty()) {
                            Text(
                                "• Weakest IST hours (PF < ${fmtRatio(overallPf * 0.85)}): ${weakHours.sorted().joinToString { "${it}-${it + 2}h" }}",
                                fontSize = 11.sp, color = lab.warningAmber
                            )
                        }
                        if (weakDays.isNotEmpty()) {
                            Text(
                                "• Below-avg weekdays: ${weakDays.joinToString(", ")}",
                                fontSize = 11.sp, color = lab.warningAmber
                            )
                        }
                        if (slHairPct >= 10.0) {
                            Text(
                                "• ${fmtPct(slHairPct, 0)} of losses clipped SL by <${slHairR}R — consider slightly wider SL / lower RR or higher BE trigger.",
                                fontSize = 11.sp, color = lab.accentCyan
                            )
                        } else if (tpHairPct >= 10.0) {
                            Text(
                                "• ${fmtPct(tpHairPct, 0)} of losses missed TP by <${tpHairR}R — moving BE earlier or taking partial TP can lock those wins.",
                                fontSize = 11.sp, color = lab.accentCyan
                            )
                        }
                    }

                    if (lossHotspotDays.isNotEmpty() || lossHotspotHours.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.warningAmber.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, lab.warningAmber.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("LOSS HOTSPOTS · ENTRY TIME", fontFamily = MonoFont, fontSize = 10.sp, color = lab.warningAmber)
                                if (lossHotspotDays.isNotEmpty()) {
                                    Text(
                                        "Days: " + lossHotspotDays.take(3).joinToString("  ") { "${it.day} ${it.losses}L / ${it.maxLossStreak}LS / WR ${fmtPct(it.winRate, 0)}" },
                                        fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary
                                    )
                                }
                                if (lossHotspotHours.isNotEmpty()) {
                                    Text(
                                        "2H IST: " + lossHotspotHours.take(3).joinToString("  ") { "${it.startHour}-${it.endHour} ${it.losses}L / ${it.maxLossStreak}LS / WR ${fmtPct(it.winRate, 0)}" },
                                        fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary
                                    )
                                }
                                Text("L = losing positions · LS = longest consecutive losing streak in that bucket. Tap a day or 2H window below to exclude it.", fontSize = 10.sp, color = lab.textMuted)
                            }
                        }
                    }

                    // 2. Interactive Weekday Filter Pills
                    Text("WEEKDAYS (TAP TO EXCLUDE)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        adv.dayOfWeekMatrix.forEach { d ->
                            val isExcl = d.day in excludedDaysSet
                            val isWeak = d.day in weakDays
                            SelectablePill(
                                label = "${d.day} WR ${fmtPct(d.winRate, 0)} · ${d.losses}L/${d.maxLossStreak}LS",
                                selected = !isExcl,
                                onClick = {
                                    val nextDays = if (isExcl) excludedDaysSet - d.day else excludedDaysSet + d.day
                                    onUpdatePerfTuning(nextDays, excludedHoursSet, skipNewsDays, dirFilter)
                                },
                                accentColor = if (isWeak) lab.warningAmber else lab.bullish
                            )
                        }
                    }

                    // 3. Interactive 2H IST Hour Window Pills
                    if (hourBuckets.isNotEmpty()) {
                        Text("2H IST WINDOWS (TAP TO EXCLUDE)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            hourBuckets.forEach { hb ->
                                val isExcl = hb.startHour in excludedHoursSet
                                val isWeak = hb.startHour in weakHours
                                SelectablePill(
                                    label = "${hb.startHour}-${hb.endHour} WR ${fmtPct(hb.winRate, 0)} · ${hb.losses}L/${hb.maxLossStreak}LS",
                                    selected = !isExcl,
                                    onClick = {
                                        val nextHrs = if (isExcl) excludedHoursSet - hb.startHour else excludedHoursSet + hb.startHour
                                        onUpdatePerfTuning(excludedDaysSet, nextHrs, skipNewsDays, dirFilter)
                                    },
                                    accentColor = if (isWeak) lab.warningAmber else lab.accentCyan
                                )
                            }
                        }
                    }

                    // 4. Direction & Macro News Controls
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePill(
                            label = "Both (${fmtRatio(overallPf)})",
                            selected = dirFilter == "BOTH",
                            onClick = { onUpdatePerfTuning(excludedDaysSet, excludedHoursSet, skipNewsDays, "BOTH") }
                        )
                        SelectablePill(
                            label = "Longs (${fmtRatio(buyPf)})",
                            selected = dirFilter == "BUY",
                            onClick = { onUpdatePerfTuning(excludedDaysSet, excludedHoursSet, skipNewsDays, "BUY") },
                            accentColor = lab.bullish
                        )
                        SelectablePill(
                            label = "Shorts (${fmtRatio(sellPf)})",
                            selected = dirFilter == "SELL",
                            onClick = { onUpdatePerfTuning(excludedDaysSet, excludedHoursSet, skipNewsDays, "SELL") },
                            accentColor = lab.bearish
                        )
                        if (macroCompare.newsTrades > 0) {
                            SelectablePill(
                                label = "Skip News (PF ${fmtRatio(macroCompare.newsPf)})",
                                selected = skipNewsDays,
                                onClick = { onUpdatePerfTuning(excludedDaysSet, excludedHoursSet, !skipNewsDays, dirFilter) },
                                accentColor = lab.tokyoPurple
                            )
                        }
                    }

                    // 5. Live Current vs Tuned Scorecard
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.panelBg,
                        border = BorderStroke(1.dp, if (anyWhatIf) lab.bullish.copy(alpha = 0.5f) else lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("METRIC", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted, modifier = Modifier.weight(1.1f))
                                Text("CURRENT", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted, modifier = Modifier.weight(1f))
                                Text(if (anyWhatIf) "TUNED" else "PREVIEW", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan, modifier = Modifier.weight(1f))
                            }
                            HorizontalDivider(color = lab.subtleBorder)
                            @Composable
                            fun cmpRow(lbl: String, cur: String, nxt: String, improved: Boolean) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(lbl, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(1.1f))
                                    Text(cur, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary, modifier = Modifier.weight(1f))
                                    Text(
                                        nxt,
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (!anyWhatIf) lab.textMuted else if (improved) lab.bullish else lab.bearish,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            val curExp = if (baselineStats.closedPositions > 0) baselineStats.reportedNet / baselineStats.closedPositions else 0.0
                            val nxtExp = if (whatIfStats.closedPositions > 0) whatIfStats.reportedNet / whatIfStats.closedPositions else 0.0
                            cmpRow("Net P&L", fmtUsd(baselineStats.reportedNet), fmtUsd(whatIfStats.reportedNet), whatIfStats.reportedNet >= baselineStats.reportedNet)
                            cmpRow("Win Rate", fmtPct(baselineStats.winRate), fmtPct(whatIfStats.winRate), whatIfStats.winRate >= baselineStats.winRate)
                            cmpRow("Profit Factor", fmtRatio(baselineStats.profitFactor), fmtRatio(whatIfStats.profitFactor), whatIfStats.profitFactor >= baselineStats.profitFactor)
                            cmpRow("Expectancy/tr", fmtUsd(curExp), fmtUsd(nxtExp), nxtExp >= curExp)
                            cmpRow("Max DD", fmtUsd(-baselineStats.closedDrawdown), fmtUsd(-whatIfStats.closedDrawdown), whatIfStats.closedDrawdown <= baselineStats.closedDrawdown)
                            cmpRow("Trades", fmtInt(baselineStats.closedPositions), fmtInt(whatIfStats.closedPositions), true)
                        }
                    }
                }
            }
        }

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
            val exitRows = remember(whatIfPositions, state.includedZones) {
                com.btcusdt.lab.engine.StrategyAnalyticsHelpers.summarizeExitReasons(whatIfPositions, state.includedZones)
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

        // Feature #6: Unified Precision Tuning (Hair-Miss Audit & SL/TP Cushion Simulator)
        item {
            val slPreviewPos by androidx.compose.runtime.produceState(
                initialValue = whatIfPositions,
                whatIfPositions, state.hourlyCandles, state.minuteArchive?.lastMs, slHairR, state.activeSimNativeFiveEma
            ) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    val rawSl = TradeAccounting.applyPrecisionTuning(
                        positions = whatIfPositions,
                        candles = state.hourlyCandles,
                        slCushionR = slHairR,
                        tpTrimR = 0.0,
                        minuteArchive = state.minuteArchive
                    )
                    if (state.activeSimNativeFiveEma && slHairR > 0.0) {
                        // Fixed-dollar risk strategies reduce position lot size by 1/(1 + slHairR) when widening SL
                        val lotScale = 1.0 / (1.0 + slHairR)
                        rawSl.map { p ->
                            if (p.isWin) p.copy(reportedPnl = p.reportedPnl * lotScale, brokerPnl = p.brokerPnl * lotScale)
                            else if (p.isLoss) p.copy(reportedPnl = p.reportedPnl * lotScale, brokerPnl = p.brokerPnl * lotScale)
                            else p
                        }
                    } else rawSl
                }
            }
            val tpPreviewPos by androidx.compose.runtime.produceState(
                initialValue = whatIfPositions,
                whatIfPositions, state.hourlyCandles, state.minuteArchive?.lastMs, tpHairR
            ) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    TradeAccounting.applyPrecisionTuning(
                        positions = whatIfPositions,
                        candles = state.hourlyCandles,
                        slCushionR = 0.0,
                        tpTrimR = tpHairR,
                        minuteArchive = state.minuteArchive
                    )
                }
            }
            val slProjStats = remember(slPreviewPos, state.includedZones) {
                TradeAccounting.computeStats(slPreviewPos, includedZones = state.includedZones)
            }
            val tpProjStats = remember(tpPreviewPos, state.includedZones) {
                TradeAccounting.computeStats(tpPreviewPos, includedZones = state.includedZones)
            }
            val curWr = stats.winRate
            val slSaved = (slProjStats.wins - stats.wins).coerceAtLeast(0)
            val slProjNet = slProjStats.reportedNet
            val slProjWr = slProjStats.winRate
            val slProjPf = slProjStats.profitFactor
            val tpSaved = (tpProjStats.wins - stats.wins).coerceAtLeast(0)
            val tpProjNet = tpProjStats.reportedNet
            val tpProjWr = tpProjStats.winRate
            val tpProjPf = tpProjStats.profitFactor
            val slProjLosses = slProjStats.losses
            val tpProjLosses = tpProjStats.losses
            val avgWin = if (stats.wins > 0) stats.grossProfit / stats.wins else 0.0
            val avgLoss = if (stats.losses > 0) stats.grossLoss / stats.losses else 0.0

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Precision Tuning (Hair-Miss Audit)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                            Text(
                                "Test SL cushion (+R) & TP trim (-R) impact on Win Rate, PF & Net P&L",
                                fontSize = 11.sp, color = lab.textSecondary
                            )
                        }
                        IconButton(
                            onClick = {
                                infoDialog = "Precision Tuning (Hair-Miss Audit)" to
                                    "• Stopped by <SL> then TP: Losses where price poked just past your Stop Loss by less than the chosen R cushion, then reversed and hit your full Take Profit.\n\n" +
                                    "• SL +${slHairR}R Projection: Shows what happens if you widen SL by +${slHairR}R at the same lot size — you recover $slSaved losing trades into wins, while the remaining $slProjLosses true losses cost ${(slHairR * 100).toInt()}% more.\n\n" +
                                    "• TP -${tpHairR}R Projection: Shows what happens if you pull your Take Profit closer by ${tpHairR}R — you capture $tpSaved near-miss wins, while existing wins pay slightly less."
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = "Info", tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("SL +:", fontSize = 11.sp, color = lab.textSecondary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.05, 0.10, 0.15, 0.20, 0.25).forEach { r ->
                                SelectablePill(label = "+${r}R", selected = slHairR == r, onClick = { slHairR = r })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("TP -:", fontSize = 11.sp, color = lab.textSecondary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.10, 0.15, 0.20, 0.25).forEach { r ->
                                SelectablePill(label = "-${r}R", selected = tpHairR == r, onClick = { tpHairR = r })
                            }
                        }
                    }

                    MetricKeyValueRow(
                        "Stopped by <${slHairR}R then hit TP",
                        "${hairStats.stoppedByHairThenTpCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.stoppedByHairPct)})",
                        lab.accentCyan
                    )
                    MetricKeyValueRow(
                        "Missed TP by <${tpHairR}R",
                        "${hairStats.missedTpByHairCount}/${hairStats.totalDecisiveLosses} (${fmtPct(hairStats.missedTpByHairPct)}) • +${fmtUsd(hairStats.missedTpRecoverableUsd, false)}",
                        lab.warningAmber
                    )

                    // Impact Comparison Table
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(lab.panelBg.copy(alpha = 0.7f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("METRIC", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textMuted, modifier = Modifier.weight(1.1f))
                            Text("CURRENT", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textMuted, modifier = Modifier.weight(0.9f))
                            Text("SL +${slHairR}R", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan, modifier = Modifier.weight(0.95f))
                            Text("TP -${tpHairR}R", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.warningAmber, modifier = Modifier.weight(0.95f))
                        }
                        HorizontalDivider(color = lab.subtleBorder)
                        @Composable
                        fun HairImpactRow(label: String, cur: String, slV: String, slCol: Color, tpV: String, tpCol: Color) {
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(1.1f))
                                Text(cur, fontSize = 11.sp, fontWeight = FontWeight.Normal, color = lab.textPrimary, modifier = Modifier.weight(0.9f))
                                Text(slV, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = slCol, modifier = Modifier.weight(0.95f))
                                Text(tpV, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tpCol, modifier = Modifier.weight(0.95f))
                            }
                        }
                        HairImpactRow(
                            "Saved Wins",
                            "0",
                            "+$slSaved", if (slSaved > 0) lab.bullish else lab.textMuted,
                            "+$tpSaved", if (tpSaved > 0) lab.bullish else lab.textMuted
                        )
                        HairImpactRow(
                            "Win Rate",
                            fmtPct(curWr, 2),
                            fmtPct(slProjWr, 2), if (slProjWr > curWr) lab.bullish else lab.textPrimary,
                            fmtPct(tpProjWr, 2), if (tpProjWr > curWr) lab.bullish else lab.textPrimary
                        )
                        HairImpactRow(
                            "Profit Factor",
                            fmtRatio(stats.profitFactor),
                            fmtRatio(slProjPf), if (slProjPf >= stats.profitFactor) lab.bullish else lab.bearish,
                            fmtRatio(tpProjPf), if (tpProjPf >= stats.profitFactor) lab.bullish else lab.bearish
                        )
                        HairImpactRow(
                            "Net P&L",
                            fmtUsd(stats.reportedNet, false),
                            fmtUsd(slProjNet, false), if (slProjNet >= stats.reportedNet) lab.bullish else lab.bearish,
                            fmtUsd(tpProjNet, false), if (tpProjNet >= stats.reportedNet) lab.bullish else lab.bearish
                        )
                    }

                    // Apply Precision Settings to Live Strategy Stats
                    val slActive = state.perfSlCushionR > 0.0
                    val tpActive = state.perfTpTrimR > 0.0
                    if (slActive || tpActive) {
                        val appliedTags = buildList {
                            if (slActive) add("SL +${"%.2f".format(state.perfSlCushionR)}R")
                            if (tpActive) add("TP -${"%.2f".format(state.perfTpTrimR)}R")
                        }.joinToString(" • ")
                        Text(
                            "Active on Strategy Stats: $appliedTags (Net ${fmtUsd(stats.reportedNet, false)} • WR ${fmtPct(stats.winRate, 2)} • PF ${fmtRatio(stats.profitFactor)} • DD ${fmtUsd(-stats.closedDrawdown, false)})",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.bullish
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePill(
                            label = if (state.perfSlCushionR == slHairR) "SL +${slHairR}R Active" else "Apply SL +${slHairR}R",
                            selected = state.perfSlCushionR == slHairR,
                            accentColor = lab.accentCyan,
                            onClick = {
                                val nextSl = if (state.perfSlCushionR == slHairR) 0.0 else slHairR
                                onUpdatePerfPrecision(nextSl, state.perfTpTrimR)
                            }
                        )
                        SelectablePill(
                            label = if (state.perfTpTrimR == tpHairR) "TP -${tpHairR}R Active" else "Apply TP -${tpHairR}R",
                            selected = state.perfTpTrimR == tpHairR,
                            accentColor = lab.warningAmber,
                            onClick = {
                                val nextTp = if (state.perfTpTrimR == tpHairR) 0.0 else tpHairR
                                onUpdatePerfPrecision(state.perfSlCushionR, nextTp)
                            }
                        )
                        SelectablePill(
                            label = "Apply Both",
                            selected = state.perfSlCushionR == slHairR && state.perfTpTrimR == tpHairR,
                            accentColor = lab.bullish,
                            onClick = { onUpdatePerfPrecision(slHairR, tpHairR) }
                        )
                        if (slActive || tpActive) {
                            SelectablePill(
                                label = "Reset Precision",
                                selected = false,
                                accentColor = lab.bearish,
                                onClick = { onUpdatePerfPrecision(0.0, 0.0) }
                            )
                        }
                    }

                    if (hairStats.exampleStoppedByHairIds.isNotEmpty() || hairStats.exampleMissedTpIds.isNotEmpty()) {
                        val posById = remember(whatIfPositions) { whatIfPositions.associateBy { it.id } }
                        Text("Tap a sample trade to inspect on Chart:", fontSize = 11.sp, color = lab.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            hairStats.exampleStoppedByHairIds.take(4).forEach { tid ->
                                posById[tid]?.let { p ->
                                    SelectablePill(label = "Hair SL: ${p.zone} #${tid.takeLast(4)}", selected = false, onClick = { onFocusTrade(p) })
                                }
                            }
                            hairStats.exampleMissedTpIds.take(4).forEach { tid ->
                                posById[tid]?.let { p ->
                                    SelectablePill(label = "Near TP: ${p.zone} #${tid.takeLast(4)}", selected = false, onClick = { onFocusTrade(p) })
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Execution, Excursion & Efficiency", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        IconButton(
                            onClick = {
                                infoDialog = "Execution, Excursion & Efficiency" to
                                    "• MAE-to-SL Ratio (Winners): How close your winning trades came to hitting SL before winning. Lower = cleaner entries.\n\n" +
                                    "• Zero-Heat Win Rate: % of winners that went straight into profit with almost no drawdown.\n\n" +
                                    "• BE Save / Clipped-Winner Rate: How often Break-Even saved a losing trade vs cut a trade that later hit TP.\n\n" +
                                    "• Edge Ratio (E-Ratio): Ratio of favorable excursion (MFE) to adverse excursion (MAE). Above 1.0x = entries have positive timing edge."
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = "Execution Info", tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                        }
                    }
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
            @Composable
            fun InfoStatRow(
                label: String,
                value: String,
                valueColor: Color = lab.textPrimary,
                infoTitle: String,
                infoBody: String
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { infoDialog = infoTitle to infoBody }
                    ) {
                        Text(label, fontSize = 11.sp, color = lab.textSecondary)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "Explain $label",
                            tint = lab.tokyoPurple,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(value, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
                }
            }

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Statistical Robustness & Monte Carlo (1,000x)", style = MaterialTheme.typography.titleSmall, color = lab.tokyoPurple)
                        Text("Tap (i) for guide", fontSize = 11.sp, color = lab.textMuted)
                    }
                    Spacer(Modifier.height(2.dp))
                    InfoStatRow(
                        label = "t-Statistic / p-Value",
                        value = "${fmtRatio(adv.tStatistic)}  •  p=${"%.4f".format(adv.pValue)}",
                        valueColor = if (adv.pValue < 0.05 && adv.tStatistic > 0) lab.bullish else lab.textPrimary,
                        infoTitle = "t-Statistic & p-Value",
                        infoBody = "Measures whether your strategy's profit is a REAL edge or just lucky coin flips.\n\n" +
                            "• t-Statistic (${fmtRatio(adv.tStatistic)}): Higher than +2.0 means the edge is strong relative to trade-to-trade noise.\n" +
                            "• p-Value (${"%.4f".format(adv.pValue)}): The probability this result happened by pure luck. Below 0.05 means 95%+ statistically confident the edge is real (below 0.01 = 99%+)."
                    )
                    InfoStatRow(
                        label = "Monte Carlo 95% Worst DD",
                        value = "-${fmtUsd(adv.monteCarlo95Dd, false)}",
                        valueColor = lab.bearish,
                        infoTitle = "Monte Carlo 95% Worst Drawdown",
                        infoBody = "Shuffles your historical trade order 1,000 times to see how bad a losing streak could get purely from trade-order luck.\n\n" +
                            "• Your 95% Worst DD is -${fmtUsd(adv.monteCarlo95Dd, false)}: In 95 out of 100 random sequences of your trades, the deepest drawdown stayed within this limit.\n\n" +
                            "• Takeaway: Size your account or Prop Firm drawdown limit larger than ${fmtUsd(adv.monteCarlo95Dd, false)} so a normal unlucky streak doesn't blow the account."
                    )
                    InfoStatRow(
                        label = "Risk of Ruin (\$3K Limit)",
                        value = fmtPct(adv.riskOfRuinPct, 1),
                        valueColor = if (adv.riskOfRuinPct <= 5.0) lab.bullish else lab.bearish,
                        infoTitle = "Risk of Ruin (\$3K Limit)",
                        infoBody = "Estimated % chance of losing \$3,000 from your starting balance before your profits carry you safely ahead (at $100 fixed risk per trade).\n\n" +
                            "• Current Risk: ${fmtPct(adv.riskOfRuinPct, 1)} — ${if (adv.riskOfRuinPct <= 1.0) "Very safe (<1% chance of hitting a $3K drawdown)." else if (adv.riskOfRuinPct <= 5.0) "Low risk, acceptable for most prop rules." else "Elevated risk — consider reducing risk per trade or dropping weak hours."}"
                    )
                    val zLabel = if (adv.lossClusteringZScore < -1.96) "Clustered" else if (adv.lossClusteringZScore > 1.96) "Alternating" else "Random"
                    InfoStatRow(
                        label = "Loss Clustering Z-Score",
                        value = "${fmtRatio(adv.lossClusteringZScore)} ($zLabel)",
                        valueColor = if (adv.lossClusteringZScore < -1.96) lab.warningAmber else lab.textPrimary,
                        infoTitle = "Loss Clustering Z-Score (${fmtRatio(adv.lossClusteringZScore)} • $zLabel)",
                        infoBody = "Tests whether your wins and losses happen independently or clump together in streaks (Wald-Wolfowitz Runs Test).\n\n" +
                            "• Between -1.96 and +1.96 = RANDOM (Healthy!): Your current score (${fmtRatio(adv.lossClusteringZScore)}) means losses do NOT clump abnormally — each trade is independent like a fair coin/edge.\n" +
                            "• Below -1.96 = CLUSTERED: Losses tend to trigger more losses in a row (common in regime-dependent strategies; consider pausing after 3 losses).\n" +
                            "• Above +1.96 = ALTERNATING: Wins and losses flip back and forth rapidly."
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
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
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

        // Yearly Breakdown (collapsed by default)
        item {
            var expandYearly by rememberSaveable { mutableStateOf(false) }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandYearly = !expandYearly },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Yearly Breakdown (${stats.yearlyRows.size} Years UTC)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        Text(if (expandYearly) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    if (expandYearly) {
                        stats.yearlyRows.forEach { yr ->
                            PeriodBreakdownCard(yr)
                        }
                    }
                }
            }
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
                        .padding(12.dp)
                ) {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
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
            val filteredPos = remember(whatIfPositions) { whatIfPositions }
            val macro = remember(filteredPos) {
                com.btcusdt.lab.engine.EconomicCalendar.compareNewsVsClean(filteredPos)
            }
            if (macro.newsTrades > 0 || macro.cleanTrades > 0) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.warningAmber.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Economic Calendar: News Days vs Clean Days", style = MaterialTheme.typography.titleSmall, color = lab.warningAmber)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("FOMC / CPI / NFP", fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtUsd(macro.newsNet), fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (macro.newsNet >= 0) lab.bullish else lab.bearish)
                                    Text("${macro.newsTrades} trd • WR ${fmtPct(macro.newsWinRate, 1)} • PF ${fmtRatio(macro.newsPf)}", fontSize = 11.sp, color = lab.textSecondary)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("Clean Non-Event Days", fontSize = 11.sp, color = lab.textMuted)
                                    Text(fmtUsd(macro.cleanNet), fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (macro.cleanNet >= 0) lab.bullish else lab.bearish)
                                    Text("${macro.cleanTrades} trd • WR ${fmtPct(macro.cleanWinRate, 1)} • PF ${fmtRatio(macro.cleanPf)}", fontSize = 11.sp, color = lab.textSecondary)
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
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(row.key, fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = lab.textPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    fmtUsd(row.reportedNet),
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (!included) {
                                Spacer(Modifier.width(8.dp))
                                Text("EXCLUDED", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                            }
                        }
                        Text(
                            fmtUsd(zb.reportedNet),
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.SemiBold,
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

    val filtered = remember(state.allPositions, state.includedZones, state.excludeWeekends, state.timezoneMode, zoneFilter, outcomeFilter, sortDesc) {
        val off = if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
        val base = state.allPositions.filter { p ->
            p.zone in state.includedZones &&
                (!state.excludeWeekends || !isWeekendTime(p.entryMs, off)) &&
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        fontWeight = FontWeight.SemiBold,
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                fontWeight = FontWeight.SemiBold,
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
                            Text("Page ${safePage + 1} / $totalPages", fontFamily = MonoFont, fontSize = 13.sp, color = lab.textSecondary)
                            OutlinedButton(onClick = { if (safePage < totalPages - 1) page = safePage + 1 }, enabled = safePage < totalPages - 1) { Text("Next →") }
                        }
                    }
                }
            }

        } else {
        val groupedByDate = remember(pageItems, state.timezoneMode) {
            pageItems.groupBy { RepoDataLoader.formatTimestamp(it.entryMs, state.timezoneMode).take(10) }
                .entries.toList()
        }
        var expandedDate by rememberSaveable { mutableStateOf<String?>(groupedByDate.firstOrNull()?.key) }

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(groupedByDate, key = { it.key }) { (dateStr, dayTrades) ->
                val dayPnl = dayTrades.sumOf { it.reportedPnl }
                val dayW = dayTrades.count { it.isWin }
                val dayL = dayTrades.count { it.isLoss }
                val dayBe = dayTrades.count { !it.isWin && !it.isLoss }
                val isDayOpen = expandedDate == dateStr
                val dayCol = if (dayPnl > 0.0) lab.bullish else if (dayPnl < 0.0) lab.bearish else lab.warningAmber
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                    border = BorderStroke(1.dp, if (isDayOpen) lab.accentCyan.copy(alpha = 0.6f) else lab.subtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedDate = if (isDayOpen) null else dateStr },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(dateStr, fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                Text("${dayTrades.size} trades • ${dayW}W/${dayL}L/${dayBe}BE", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(fmtUsd(dayPnl), fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = dayCol)
                                Text(if (isDayOpen) "▲" else "▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                        }
                        if (isDayOpen) {
                            dayTrades.forEach { pos ->
                                val key = "${pos.id}_${pos.entryMs}"
                                val isExpanded = expandedId == key
                                val pnlCol = when {
                                    pos.reportedPnl > 0.0 -> lab.bullish
                                    pos.reportedPnl < 0.0 -> lab.bearish
                                    else -> lab.warningAmber
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(lab.panelElevated)
                                        .clickable { expandedId = if (isExpanded) null else key }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${pos.zone} ${pos.side} • ${pos.outcome.label}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = lab.textPrimary
                                        )
                                        Text(
                                            "${RepoDataLoader.formatTimestamp(pos.entryMs, state.timezoneMode).drop(11)} → ${RepoDataLoader.formatTimestamp(pos.exitMs, state.timezoneMode).drop(11)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.textMuted
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(fmtUsd(pos.reportedPnl), fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = pnlCol)
                                        Text(
                                            "Chart",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.accentCyan,
                                            modifier = Modifier.clickable { onFocusTrade(pos) }
                                        )
                                    }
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
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { if (safePage > 0) page = safePage - 1 }, enabled = safePage > 0) {
                        Text("← Prev")
                    }
                    Text("Page ${safePage + 1} / $totalPages", fontFamily = MonoFont, fontSize = 13.sp, color = lab.textSecondary)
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
            .padding(16.dp),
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
                                Text(grp, style = MaterialTheme.typography.labelMedium, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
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
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text("Apply Inputs to Pine Script", fontWeight = FontWeight.SemiBold)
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Text(if (showDrawings) "Hide trade drawings" else "Show trade drawings", fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = { showAddScriptModal = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Pine script", fontSize = 11.sp)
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
                    fontSize = 11.sp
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = lab.accentCyan,
                                            fontWeight = FontWeight.SemiBold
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
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp)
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
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                            Text("Active", modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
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
                                fontWeight = FontWeight.SemiBold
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.accentCyan,
                                fontWeight = FontWeight.SemiBold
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
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = if (idx == 0) lab.bullish.copy(alpha = 0.2f) else lab.panelElevated,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                "#${idx + 1}",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                fontFamily = MonoFont,
                                                fontWeight = FontWeight.SemiBold,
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
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        Button(
                                            onClick = { onApplyPreset(res.template) },
                                            colors = ButtonDefaults.buttonColors(containerColor = lab.panelElevated, contentColor = lab.accentCyan),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text("Apply", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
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
                                                fontSize = 13.sp,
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
                                                fontSize = 13.sp,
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
                                                fontSize = 13.sp,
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
                                                fontSize = 13.sp,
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenPineViewer(state.selectedTemplate.assetFile) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_pine_viewer_button")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Read", fontSize = 13.sp)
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
                            Text("Edit", fontSize = 13.sp)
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
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Calculation Range & Backtest Parameters", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { /* Full backtest dates preset */ },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Full backtest dates", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig { it.copy(startDateIso = "2021-11-18", endDateIso = "2026-11-18") }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Full archive", fontSize = 11.sp, color = lab.accentCyan, maxLines = 1, softWrap = false)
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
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
                Text("Run Strategy on Archive", fontWeight = FontWeight.SemiBold)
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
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
                                Text(grp, style = MaterialTheme.typography.titleSmall, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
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
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Entry / Stop Buffer (points)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        Text("Full 5Y archive", fontSize = 11.sp, color = lab.accentCyan)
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
                        Text("Apply Settings & Run", fontWeight = FontWeight.SemiBold)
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
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Text("Add & Run in PineTS VM", fontWeight = FontWeight.SemiBold)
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
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        placeholder = { Text("AI Prompt (e.g. 200 EMA sweep 3R BE 1R)", fontSize = 11.sp) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont, fontSize = 11.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { if (aiPrompt.isNotBlank()) onGeneratePineWithAi(aiPrompt) },
                        enabled = !state.aiBusy && aiPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple, contentColor = lab.textPrimary)
                    ) {
                        Text(if (state.aiBusy) "..." else "AI Gen", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                    ) { Text("Update Script", fontWeight = FontWeight.SemiBold) }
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
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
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
    val zoneFiltered = remember(state.allPositions, state.includedZones, state.excludeWeekends, state.timezoneMode) {
        val off = if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
        state.allPositions.filter { p ->
            p.zone in state.includedZones && (!state.excludeWeekends || !isWeekendTime(p.entryMs, off))
        }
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                Text(b.label, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.width(54.dp))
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
                                    fontSize = 11.sp,
                                    color = if (b.netPnlUsd >= 0) lab.bullish else lab.bearish
                                )
                            }
                        }
                        if (lateBuckets.isNotEmpty()) {
                            Text(
                                "Fills > 8h after formation: ${fmtUsd(lateNet)} (${fmtPct(lateWr)} WR across ${lateBuckets.sumOf { it.trades }} trades)",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                KpiCard("Filtered Net", fmtUsd(st.reportedNet), valueColor = if (st.reportedNet >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                                KpiCard("Win Rate", fmtPct(st.winRate), valueColor = lab.accentCyan, modifier = Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        .padding(horizontal = 12.dp, vertical = 12.dp),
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
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isExcluded) lab.warningAmber else lab.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = fmtUsd(r.netPnl),
                            fontFamily = MonoFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isExcluded) lab.textSecondary else pnlCol,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "${r.trades} trd • ${r.wins}W / ${r.losses}L • WR ${fmtPct(r.winRate, 1)} • PF ${fmtRatio(r.profitFactor)}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun isWeekendTime(ms: Long, offset: ZoneOffset): Boolean {
    val dow = Instant.ofEpochMilli(ms).atOffset(offset).dayOfWeek
    return dow == java.time.DayOfWeek.SATURDAY || dow == java.time.DayOfWeek.SUNDAY
}

@Composable
private fun CalendarMatrixTab(state: LabUiState) {
    val lab = LocalLabColors.current
    val tzOffset = remember(state.timezoneMode) {
        if (state.timezoneMode == TimezoneMode.IST) ZoneOffset.ofHoursMinutes(5, 30) else ZoneOffset.UTC
    }
    val positions = remember(state.allPositions, state.includedZones, state.excludeWeekends, tzOffset) {
        state.allPositions.filter { p ->
            p.zone in state.includedZones &&
                (!state.excludeWeekends || (!isWeekendTime(p.entryMs, tzOffset) && !isWeekendTime(p.exitMs, tzOffset)))
        }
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                "Multi-Year Monthly Calendar Matrix",
                "Tap any month card to inspect the 7-column day-by-day P&L grid (${state.timezoneMode.label})"
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    val mBe = mTrades.count { !it.isWin && !it.isLoss }
                    val mDecisive = mWins + mLosses
                    val mWr = if (mDecisive > 0) (mWins * 100.0) / mDecisive else 0.0
                    val isExp = expandedMonth == m
                    val col = when {
                        mTrades.isEmpty() -> lab.textSecondary
                        mPnl >= 0 -> lab.bullish
                        else -> lab.bearish
                    }
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isExp) lab.accentCyan.copy(alpha = 0.16f) else lab.panelElevated
                        ),
                        border = BorderStroke(1.dp, if (isExp) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { expandedMonth = if (isExp) null else m }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${monthNames[m - 1]} $selectedYear", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 1)
                            Text(
                                if (mTrades.isEmpty()) "—" else fmtUsd(mPnl),
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = col,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                "${mWins}W/${mLosses}L/${mBe}BE",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                if (mDecisive > 0) "WR ${fmtPct(mWr, 1)}" else "WR —",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (mDecisive > 0) lab.accentCyan else lab.textMuted,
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    fontSize = 11.sp,
                                    color = lab.textSecondary,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        val totalCells = firstDow + daysInMonth
                        val weeks = (totalCells + 6) / 7
                        for (w in 0 until weeks) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                                .height(64.dp)
                                                .background(bg, RoundedCornerShape(4.dp))
                                                .padding(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("$dayNum", fontFamily = MonoFont, fontSize = 11.sp, lineHeight = 11.sp, color = lab.textSecondary)
                                            if (list.isNotEmpty()) {
                                                val wCnt = list.count { it.isWin }
                                                val lCnt = list.count { it.isLoss }
                                                val pnlLabel = if (kotlin.math.abs(pnl) in 0.01..9.99) {
                                                    "${if (pnl >= 0) "+" else ""}${"%.1f".format(java.util.Locale.US, pnl)}"
                                                } else {
                                                    "${if (pnl >= 0) "+" else ""}${kotlin.math.round(pnl).toInt()}"
                                                }
                                                Text(
                                                    pnlLabel,
                                                    fontFamily = MonoFont,
                                                    fontSize = 11.sp,
                                                    lineHeight = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (pnl >= 0) lab.bullish else lab.bearish,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    "${list.size}t ${wCnt}W/${lCnt}L",
                                                    fontFamily = MonoFont,
                                                    fontSize = 11.sp,
                                                    lineHeight = 9.sp,
                                                    color = lab.textSecondary,
                                                    maxLines = 1,
                                                    softWrap = false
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeAnalyserTab(
    state: LabUiState,
    onUpdateBeOverride: (String, Double, Double) -> Unit
) {
    val lab = LocalLabColors.current
    var triggerR by rememberSaveable { mutableStateOf(state.beLockTriggerR) }
    var lockProfitR by rememberSaveable { mutableStateOf(state.beLockProfitR) }
    androidx.compose.runtime.LaunchedEffect(state.beLockTriggerR, state.beLockProfitR) {
        triggerR = state.beLockTriggerR
        lockProfitR = state.beLockProfitR
    }

    val basePositions by androidx.compose.runtime.produceState(
        initialValue = emptyList(),
        state.allPositions,
        state.activeRawFiveEmaPositions,
        state.activeSimNativeFiveEma,
        state.hourlyCandles,
        state.minuteArchive?.lastMs,
        state.perfExcludedWeekdays,
        state.perfExcludedHours,
        state.perfSkipNewsDays,
        state.perfDirectionFilter,
        state.perfSlCushionR,
        state.perfTpTrimR
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val src = if (state.activeSimNativeFiveEma && state.activeRawFiveEmaPositions.isNotEmpty()) {
                state.activeRawFiveEmaPositions
            } else {
                state.allPositions
            }
            val perf = TradeAccounting.filterByPerfTuning(
                src,
                state.perfExcludedWeekdays,
                state.perfExcludedHours,
                state.perfSkipNewsDays,
                state.perfDirectionFilter
            )
            TradeAccounting.applyPrecisionTuning(perf, state.hourlyCandles, state.perfSlCushionR, state.perfTpTrimR, minuteArchive = state.minuteArchive)
        }
    }

    val beStats by androidx.compose.runtime.produceState(
        initialValue = TradeAccounting.BeAnalysisStats(),
        basePositions, state.hourlyCandles, state.minuteArchive?.lastMs, state.includedZones, triggerR, lockProfitR
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            TradeAccounting.computeBeAnalysisStats(
                positions = basePositions,
                candles = state.hourlyCandles,
                includedZones = state.includedZones,
                lockTriggerR = triggerR,
                lockProfitR = lockProfitR,
                minuteArchive = state.minuteArchive
            )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                "Break-Even (BE) Analyser",
                "Track BE exits, MFE R:R reached before BE, Would-Be SL/TP outcomes & Profit-Lock simulation"
            )
        }

        // 1. Verdict & Overview Card
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, (if (beStats.isBeWorthIt) lab.bullish else lab.warningAmber).copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val verdict = if (beStats.beCount == 0) {
                        "No Break-Even exits in current strategy"
                    } else if (beStats.isBeWorthIt) {
                        "VERDICT: BE IS WORTH IT (+${fmtUsd(beStats.beValueDeltaUsd, false)} vs No-BE)"
                    } else {
                        "VERDICT: NO-BE OUTPERFORMS BY ${fmtUsd(-beStats.beValueDeltaUsd, false)}"
                    }
                    Text(
                        verdict,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (beStats.beCount == 0) lab.textSecondary else if (beStats.isBeWorthIt) lab.bullish else lab.warningAmber
                    )
                    HorizontalDivider(color = lab.subtleBorder)
                    MetricKeyValueRow("Trades Closed in BE", "${beStats.beCount} / ${beStats.totalPositions} (${fmtPct(beStats.bePct, 1)})", lab.accentCyan)
                    MetricKeyValueRow("Avg MFE Before BE", "${fmtRatio(beStats.avgMfeR)}R (Max ${fmtRatio(beStats.maxMfeR)}R)", lab.textPrimary)
                    MetricKeyValueRow("Would-Be SL (Saved Losses)", "${beStats.wouldHitSlCount} trades", lab.bullish)
                    MetricKeyValueRow("Would-Be TP (Clipped Winners)", "${beStats.wouldHitTpCount} trades", lab.bearish)
                    if (beStats.unresolvedCount > 0) {
                        MetricKeyValueRow("Unresolved (Within 24h)", "${beStats.unresolvedCount} trades", lab.textMuted)
                    }
                }
            }
        }

        // 2. MFE R:R Distribution Before BE
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MFE R:R Reached Before Returning to BE", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    val totalBe = beStats.beCount.coerceAtLeast(1)
                    listOf(
                        "0.0R – 1.0R" to beStats.bucket0to1R,
                        "1.0R – 2.0R" to beStats.bucket1to2R,
                        "2.0R – 3.0R" to beStats.bucket2to3R,
                        "3.0R – 4.0R" to beStats.bucket3to4R,
                        "4.0R+" to beStats.bucket4PlusR
                    ).forEach { (lbl, cnt) ->
                        val pct = (cnt * 100.0) / totalBe
                        MetricKeyValueRow(lbl, "$cnt trades (${fmtPct(pct, 1)})", if (cnt > 0) lab.accentCyan else lab.textMuted)
                    }
                }
            }
        }

        // 3. Profit-Lock Simulator & 3-Way Comparison
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Profit-Lock Trail vs BE vs No-BE", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    Text(
                        "Lock profit (+R) once trade reaches Trigger R (recovered ${beStats.lockRecoveredCount} BE trades)",
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Trigger:", fontSize = 11.sp, color = lab.textSecondary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(2.0, 3.0, 4.0).forEach { r ->
                                SelectablePill(label = "${r}R", selected = triggerR == r, onClick = {
                                    triggerR = r
                                    if (state.beOverrideMode == "PROFIT_LOCK") onUpdateBeOverride("PROFIT_LOCK", r, lockProfitR)
                                })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Lock:", fontSize = 11.sp, color = lab.textSecondary, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0.5, 1.0, 1.5, 2.0).forEach { r ->
                                SelectablePill(label = "+${r}R", selected = lockProfitR == r, onClick = {
                                    lockProfitR = r
                                    if (state.beOverrideMode == "PROFIT_LOCK") onUpdateBeOverride("PROFIT_LOCK", triggerR, r)
                                })
                            }
                        }
                    }

                    // 3-way table
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(lab.panelBg.copy(alpha = 0.7f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("METRIC", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textMuted, modifier = Modifier.weight(1.0f))
                            Text("BE (CUR)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textMuted, modifier = Modifier.weight(1.0f))
                            Text("NO BE", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.warningAmber, modifier = Modifier.weight(1.0f))
                            Text("LOCK +${lockProfitR}R", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish, modifier = Modifier.weight(1.05f))
                        }
                        HorizontalDivider(color = lab.subtleBorder)
                        @Composable
                        fun BeRow(lbl: String, c: String, n: String, l: String) {
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(lbl, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(1.0f))
                                Text(c, fontSize = 11.sp, color = lab.textPrimary, modifier = Modifier.weight(1.0f))
                                Text(n, fontSize = 11.sp, color = lab.warningAmber, modifier = Modifier.weight(1.0f))
                                Text(l, fontSize = 11.sp, color = lab.bullish, modifier = Modifier.weight(1.05f))
                            }
                        }
                        BeRow("Net P&L", fmtUsd(beStats.currentNet, false), fmtUsd(beStats.noBeNet, false), fmtUsd(beStats.lockNet, false))
                        BeRow("Win Rate", fmtPct(beStats.currentWr, 1), fmtPct(beStats.noBeWr, 1), fmtPct(beStats.lockWr, 1))
                        BeRow("Profit Factor", fmtRatio(beStats.currentPf), fmtRatio(beStats.noBePf), fmtRatio(beStats.lockPf))
                        BeRow("Max DD", fmtUsd(-beStats.currentDd, false), fmtUsd(-beStats.noBeDd, false), fmtUsd(-beStats.lockDd, false))
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectablePill(
                            label = if (state.beOverrideMode == "NO_BE") "No-BE Active" else "Apply No-BE",
                            selected = state.beOverrideMode == "NO_BE",
                            accentColor = lab.warningAmber,
                            onClick = { onUpdateBeOverride(if (state.beOverrideMode == "NO_BE") "NONE" else "NO_BE", triggerR, lockProfitR) }
                        )
                        SelectablePill(
                            label = if (state.beOverrideMode == "PROFIT_LOCK") "Lock +${lockProfitR}R Active" else "Apply Lock +${lockProfitR}R",
                            selected = state.beOverrideMode == "PROFIT_LOCK",
                            accentColor = lab.bullish,
                            onClick = { onUpdateBeOverride(if (state.beOverrideMode == "PROFIT_LOCK") "NONE" else "PROFIT_LOCK", triggerR, lockProfitR) }
                        )
                        if (state.beOverrideMode != "NONE") {
                            SelectablePill(
                                label = "Reset BE",
                                selected = false,
                                accentColor = lab.bearish,
                                onClick = { onUpdateBeOverride("NONE", triggerR, lockProfitR) }
                            )
                        }
                    }
                }
            }
        }
    }
}
