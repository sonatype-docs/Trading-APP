package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.FourZoneMatrixConfig
import com.btcusdt.lab.model.OptimizerCandidate
import com.btcusdt.lab.model.SavedMatrixPreset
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptimizerScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectCandidate: (Int) -> Unit,
    onOpenInPineEditor: (OptimizerCandidate) -> Unit,
    onExportCsv: () -> Unit,
    onUpdateFourZoneConfig: ((FourZoneMatrixConfig) -> FourZoneMatrixConfig) -> Unit = {},
    onResetFourZoneConfig: () -> Unit = {},
    onRunFourZoneMatrix: () -> Unit = {},
    onCancelFourZoneMatrix: () -> Unit = {},
    onApplyToChart: (OptimizerCandidate) -> Unit = {},
    onOpenStrategyPerf: (OptimizerCandidate) -> Unit = {},
    onSavePreset: (OptimizerCandidate) -> Unit = {},
    onLoadSavedPreset: (SavedMatrixPreset) -> Unit = {},
    onDeleteSavedPreset: (String) -> Unit = {},
    onAuditWithAi: (String, org.json.JSONArray) -> Unit = { _, _ -> },
    embedded: Boolean = false,
    showConfigOverride: Boolean? = null
) {
    val lab = LocalLabColors.current
    var liveMode by rememberSaveable { mutableStateOf(state.fourZoneLiveCandidates.isNotEmpty() || embedded) }
    var showLiveConfig by rememberSaveable { mutableStateOf(true) }
    val effectiveShowLiveConfig = showConfigOverride ?: showLiveConfig
    var showSavedLib by rememberSaveable { mutableStateOf(false) }
    var minPf by remember { mutableDoubleStateOf(1.0) }
    var maxDd by remember { mutableDoubleStateOf(10_000.0) }
    var sortBy by remember { mutableStateOf("RANK") }

    val sourceCandidates = if (liveMode) state.fourZoneLiveCandidates else state.optimizerCandidates
    val filtered = remember(sourceCandidates, minPf, maxDd, sortBy, liveMode) {
        val list = sourceCandidates.filter { it.all.pf >= minPf && it.all.dd <= maxDd }
        when (sortBy) {
            "NET" -> list.sortedByDescending { it.all.pnl }
            "PF" -> list.sortedByDescending { it.all.pf }
            "DD" -> list.sortedBy { it.all.dd }
            else -> list.sortedBy { it.rank }
        }
    }

    val selected = filtered.getOrNull(state.selectedOptimizerIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0)))
        ?: sourceCandidates.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        if (!embedded) {
            Surface(color = lab.panelBg) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Four-Zone Optimizer", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                        Text("${state.optimizerCandidates.size} screened presets • Fixed $100 risk", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                    }
                    TextButton(
                        onClick = {
                            val arr = org.json.JSONArray()
                            filtered.take(8).forEach { c ->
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
                            onAuditWithAi(if (liveMode) "Live Fib Matrix" else "Four-Zone Optimizer", arr)
                        }
                    ) {
                        Text("AI Audit", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lab.tokyoPurple)
                    }
                    IconButton(onClick = onExportCsv, modifier = Modifier.size(44.dp).testTag("export_optimizer_csv")) {
                        Icon(Icons.Default.Download, contentDescription = "Export Optimizer CSV", tint = lab.accentCyan)
                    }
                }
            }
            HorizontalDivider(color = lab.subtleBorder)
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                DisclaimerBanner(
                    text = if (liveMode) {
                        "Live Fib ABCD Matrix sweeps StrategySimulator over your loaded archive with custom zones, BE, buffer, commission & spread."
                    } else {
                        "Screening estimates only (independent 1m model, fixed $100 risk, no compounding). Legacy all-closed-trades WR shown in matrix; confirm finalists in PineTS. Not TradingView-verified."
                    }
                )
            }

            // Mode Switch: Saved 2,025 vs Live Fib Matrix
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectablePill(
                        label = "Saved (${state.optimizerCandidates.size})",
                        selected = !liveMode,
                        onClick = { liveMode = false }
                    )
                    SelectablePill(
                        label = "Live Fib Matrix (${state.fourZoneLiveCandidates.size})",
                        selected = liveMode,
                        onClick = { liveMode = true },
                        accentColor = lab.tokyoPurple
                    )
                }
            }

            // Live Fib ABCD Matrix Configurator
            if (liveMode && effectiveShowLiveConfig) {
                item {
                    val mCfg = state.fourZoneMatrixConfig
                    val theoretical = remember(mCfg) { mCfg.theoreticalCombinations() }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showLiveConfig = !showLiveConfig },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Fib ABCD Zone Matrix", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                    Text(
                                        "${fmtInt(theoretical.toInt())} combos (${if (mCfg.budget <= 0) "ALL" else "max ${mCfg.budget}"}) • Comm ${mCfg.commissionPercent}% • Spread ${mCfg.spreadPoints.toInt()}pt",
                                        fontFamily = MonoFont,
                                        fontSize = 10.sp,
                                        color = lab.textSecondary
                                    )
                                }
                                Text(if (showLiveConfig) "Hide ▲" else "Edit ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }

                            if (showLiveConfig) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SelectablePill("Tokyo Fib (Wide)", mCfg.useTokyoFib, { onUpdateFourZoneConfig { it.copy(useTokyoFib = true) } }, accentColor = lab.accentCyan)
                                    SelectablePill("Gap Fib (Tight)", !mCfg.useTokyoFib, { onUpdateFourZoneConfig { it.copy(useTokyoFib = false) } }, accentColor = lab.warningAmber)
                                    SelectablePill(
                                        label = "High-WR Preset (55%)",
                                        selected = false,
                                        onClick = {
                                            onUpdateFourZoneConfig {
                                                it.copy(
                                                    useTokyoFib = true,
                                                    includeA = false,
                                                    includeB = false,
                                                    includeC = true,
                                                    includeD = false,
                                                    zoneCEntries = "1.0,1.272,1.5",
                                                    zoneCSls = "2.522,2.772,3.0",
                                                    zoneCTps = "-0.228,0.0,0.022",
                                                    beRange = "0",
                                                    bufferRange = "0",
                                                    minTokyoRangePct = 1.0,
                                                    maxGapTokyoRatio = 0.60,
                                                    maxGapRangePct = 1.2
                                                )
                                            }
                                        },
                                        accentColor = lab.bullish
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SelectablePill("Zone A (Buy)", mCfg.includeA, { onUpdateFourZoneConfig { it.copy(includeA = !it.includeA) } }, accentColor = lab.bullish)
                                    SelectablePill("Zone B (Buy)", mCfg.includeB, { onUpdateFourZoneConfig { it.copy(includeB = !it.includeB) } }, accentColor = lab.bullish)
                                    SelectablePill("Zone C (Sell)", mCfg.includeC, { onUpdateFourZoneConfig { it.copy(includeC = !it.includeC) } }, accentColor = lab.bearish)
                                    SelectablePill("Zone D (Sell)", mCfg.includeD, { onUpdateFourZoneConfig { it.copy(includeD = !it.includeD) } }, accentColor = lab.bearish)
                                }

                                if (mCfg.includeA) {
                                    ZoneRangeRow("A (Buy)", mCfg.zoneAEntries, mCfg.zoneASls, mCfg.zoneATps,
                                        onE = { v -> onUpdateFourZoneConfig { it.copy(zoneAEntries = v) } },
                                        onS = { v -> onUpdateFourZoneConfig { it.copy(zoneASls = v) } },
                                        onT = { v -> onUpdateFourZoneConfig { it.copy(zoneATps = v) } }
                                    )
                                }
                                if (mCfg.includeB) {
                                    ZoneRangeRow("B (Buy)", mCfg.zoneBEntries, mCfg.zoneBSls, mCfg.zoneBTps,
                                        onE = { v -> onUpdateFourZoneConfig { it.copy(zoneBEntries = v) } },
                                        onS = { v -> onUpdateFourZoneConfig { it.copy(zoneBSls = v) } },
                                        onT = { v -> onUpdateFourZoneConfig { it.copy(zoneBTps = v) } }
                                    )
                                }
                                if (mCfg.includeC) {
                                    ZoneRangeRow("C (Sell)", mCfg.zoneCEntries, mCfg.zoneCSls, mCfg.zoneCTps,
                                        onE = { v -> onUpdateFourZoneConfig { it.copy(zoneCEntries = v) } },
                                        onS = { v -> onUpdateFourZoneConfig { it.copy(zoneCSls = v) } },
                                        onT = { v -> onUpdateFourZoneConfig { it.copy(zoneCTps = v) } }
                                    )
                                }
                                if (mCfg.includeD) {
                                    ZoneRangeRow("D (Sell)", mCfg.zoneDEntries, mCfg.zoneDSls, mCfg.zoneDTps,
                                        onE = { v -> onUpdateFourZoneConfig { it.copy(zoneDEntries = v) } },
                                        onS = { v -> onUpdateFourZoneConfig { it.copy(zoneDSls = v) } },
                                        onT = { v -> onUpdateFourZoneConfig { it.copy(zoneDTps = v) } }
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FzCompactField("BE R", mCfg.beRange, Modifier.weight(1f)) { v -> onUpdateFourZoneConfig { it.copy(beRange = v) } }
                                    FzCompactField("Buffer Pts", mCfg.bufferRange, Modifier.weight(1f)) { v -> onUpdateFourZoneConfig { it.copy(bufferRange = v) } }
                                    FzCompactField("Max (0=ALL)", mCfg.budget.toString(), Modifier.weight(0.75f)) { v ->
                                        val b = v.toIntOrNull() ?: if (v.isBlank()) 0 else return@FzCompactField
                                        onUpdateFourZoneConfig { it.copy(budget = b.coerceAtLeast(0)) }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FzCompactField("Risk $", mCfg.riskUsdt.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { r -> onUpdateFourZoneConfig { it.copy(riskUsdt = r.coerceAtLeast(1.0)) } } }
                                    FzCompactField("Comm %/side", mCfg.commissionPercent.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { c -> onUpdateFourZoneConfig { it.copy(commissionPercent = c.coerceAtLeast(0.0)) } } }
                                    FzCompactField("Spread Pts", mCfg.spreadPoints.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { sp -> onUpdateFourZoneConfig { it.copy(spreadPoints = sp.coerceAtLeast(0.0)) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FzCompactField("Min Tok %", mCfg.minTokyoRangePct.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { t -> onUpdateFourZoneConfig { it.copy(minTokyoRangePct = t.coerceAtLeast(0.0)) } } }
                                    FzCompactField("Max Gap/Tok", mCfg.maxGapTokyoRatio.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { g -> onUpdateFourZoneConfig { it.copy(maxGapTokyoRatio = g.coerceAtLeast(0.0)) } } }
                                    FzCompactField("Max Gap %", mCfg.maxGapRangePct.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.let { gp -> onUpdateFourZoneConfig { it.copy(maxGapRangePct = gp.coerceAtLeast(0.0)) } } }
                                }
                            }

                            if (state.isRunningFourZoneMatrix) {
                                LinearProgressIndicator(progress = { state.fourZoneMatrixProgress }, modifier = Modifier.fillMaxWidth())
                                Text(state.fourZoneMatrixStatus, fontFamily = MonoFont, fontSize = 10.sp, color = lab.accentCyan)
                            } else if (state.fourZoneMatrixStatus.isNotBlank()) {
                                Text(state.fourZoneMatrixStatus, fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (state.isRunningFourZoneMatrix) {
                                    Button(
                                        onClick = onCancelFourZoneMatrix,
                                        colors = ButtonDefaults.buttonColors(containerColor = lab.bearish),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Stop Sweep", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Button(
                                        onClick = onRunFourZoneMatrix,
                                        colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Run Fib Matrix", fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(onClick = onResetFourZoneConfig) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Selected Preset Detail Card
            if (selected != null) {
                item {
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
                                    Text("RANK #${selected.rank} SELECTED", fontFamily = MonoFont, fontSize = 10.sp, color = lab.accentCyan, fontWeight = FontWeight.Bold)
                                    Text(selected.name, style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                                }
                                Text(
                                    fmtUsd(selected.all.pnl),
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = if (selected.all.pnl >= 0) lab.bullish else lab.bearish
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard("Train (3Y)", fmtUsd(selected.train.pnl), "PF ${fmtRatio(selected.train.pf)} • DD ${fmtUsd(selected.train.dd, false)}", modifier = Modifier.weight(1f))
                                KpiCard("Validation (1Y)", fmtUsd(selected.validation.pnl), "PF ${fmtRatio(selected.validation.pf)} • DD ${fmtUsd(selected.validation.dd, false)}", modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard("Holdout (Final Y)", fmtUsd(selected.holdout.pnl), "PF ${fmtRatio(selected.holdout.pf)} • WR ${fmtPct(selected.holdout.winRate, 1)}", modifier = Modifier.weight(1f))
                                KpiCard("5Y Screening", "PF ${fmtRatio(selected.all.pf)}", "${fmtInt(selected.all.trades)} trd • DD ${fmtUsd(selected.all.dd, false)}", modifier = Modifier.weight(1f))
                            }

                            if (selected.zones.isNotEmpty()) {
                                val zSummary = selected.zones.filter { it.enabled }.joinToString("\n") { z ->
                                    "${z.zone} (${if (z.isBuy) "BUY" else "SELL"}): E ${z.entryRatio} | SL ${z.stopRatio} | TP ${z.targetRatio} | BE ${z.breakEvenR}R"
                                }
                                if (zSummary.isNotBlank()) {
                                    Text(zSummary, fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary)
                                }
                            }
                            if (selected.exitCounts.isNotEmpty()) {
                                val exSummary = selected.exitCounts.entries.joinToString("  •  ") { "${it.key}: ${it.value}" }
                                Text("Exits: $exSummary", fontFamily = MonoFont, fontSize = 10.5.sp, color = lab.textSecondary)
                            }
                            selected.extraBpsPnl?.let { bps ->
                                MetricKeyValueRow("Stress Test (+1 bps/side)", fmtUsd(bps), if (bps >= 0) lab.bullish else lab.bearish)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApplyToChart(selected) },
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Apply to Chart", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                }
                                Button(
                                    onClick = { onOpenStrategyPerf(selected) },
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple, contentColor = lab.textPrimary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Strategy Perf", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSavePreset(selected) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp), tint = lab.bullish)
                                    Spacer(Modifier.width(5.dp))
                                    Text("Save Preset", fontSize = 11.sp, color = lab.bullish)
                                }
                                OutlinedButton(
                                    onClick = { onOpenInPineEditor(selected) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("optimizer_open_in_pine")
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp), tint = lab.accentCyan)
                                    Spacer(Modifier.width(5.dp))
                                    Text("Pine Editor", fontSize = 11.sp, color = lab.accentCyan)
                                }
                            }
                        }
                    }
                }
            }

            // Saved Preset Library
            if (state.savedMatrixPresets.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showSavedLib = !showSavedLib },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Saved Presets (${state.savedMatrixPresets.size})", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text(if (showSavedLib) "Hide ▲" else "Show ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                            if (showSavedLib) {
                                state.savedMatrixPresets.forEach { sp ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sp.name, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lab.textPrimary)
                                            Text(sp.summary, fontFamily = MonoFont, fontSize = 9.5.sp, color = lab.textSecondary)
                                        }
                                        TextButton(onClick = { onLoadSavedPreset(sp) }) {
                                            Text("Load", fontSize = 11.sp, color = lab.accentCyan)
                                        }
                                        IconButton(onClick = { onDeleteSavedPreset(sp.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = lab.bearish, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Matrix Filters & Sort Controls
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Filter & Sort Matrix", "${filtered.size} matching presets")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("RANK" to "Train+Val Rank", "NET" to "Net P&L", "PF" to "Profit Factor", "DD" to "Lowest DD").forEach { (k, lbl) ->
                                SelectablePill(label = lbl, selected = sortBy == k, onClick = { sortBy = k })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            SelectablePill(label = "PF >= 1.0", selected = minPf == 1.0, onClick = { minPf = 1.0 })
                            SelectablePill(label = "PF >= 1.20", selected = minPf == 1.20, onClick = { minPf = 1.20 })
                            SelectablePill(label = "PF >= 1.25", selected = minPf == 1.25, onClick = { minPf = 1.25 })
                            SelectablePill(label = "DD <= $4k", selected = maxDd == 4000.0, onClick = { maxDd = if (maxDd == 4000.0) 10_000.0 else 4000.0 }, accentColor = lab.warningAmber)
                        }
                    }
                }
            }

            // Ranked Matrix List
            itemsIndexed(filtered.take(80), key = { idx, c -> "${c.rank}_${c.name}_$idx" }) { idx, cand ->
                val isSelected = selected?.name == cand.name && selected.rank == cand.rank
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isSelected) lab.accentCyan.copy(alpha = 0.10f) else lab.panelElevated),
                    border = BorderStroke(1.dp, if (isSelected) lab.accentCyan else lab.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectCandidate(idx) }
                ) {
                    Column(modifier = Modifier.padding(11.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "#${cand.rank}  ${cand.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.textPrimary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                fmtUsd(cand.all.pnl),
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                color = if (cand.all.pnl >= 0) lab.bullish else lab.bearish
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "PF ${fmtRatio(cand.all.pf)} • WR ${fmtPct(cand.all.winRate, 1)} • DD ${fmtUsd(cand.all.dd, false)} • Trd ${cand.all.trades}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                        Text(
                            "Train ${fmtUsd(cand.train.pnl)}  |  Val ${fmtUsd(cand.validation.pnl)}  |  Hold ${fmtUsd(cand.holdout.pnl)}",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = lab.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneRangeRow(
    title: String,
    entries: String,
    sls: String,
    tps: String,
    onE: (String) -> Unit,
    onS: (String) -> Unit,
    onT: (String) -> Unit
) {
    val lab = LocalLabColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Zone $title", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = lab.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FzCompactField("Entry", entries, Modifier.weight(1f), onE)
            FzCompactField("SL", sls, Modifier.weight(1f), onS)
            FzCompactField("TP", tps, Modifier.weight(1f), onT)
        }
    }
}

@Composable
private fun FzCompactField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 9.5.sp) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont, fontSize = 11.sp),
        modifier = modifier
    )
}
