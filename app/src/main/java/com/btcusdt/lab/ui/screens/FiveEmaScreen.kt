package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.ShowChart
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.widthIn
import com.btcusdt.lab.model.FiveEmaCandidateResult
import com.btcusdt.lab.model.FiveEmaConfig
import com.btcusdt.lab.model.FiveEmaMatrixConfig
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.LabEmptyState
import com.btcusdt.lab.ui.components.LabPresetChipRow
import com.btcusdt.lab.ui.components.LabPrimaryButton
import com.btcusdt.lab.ui.components.LabSkeletonCard
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiveEmaScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectSymbol: (MarketSymbol) -> Unit,
    onUpdateConfig: ((FiveEmaConfig) -> FiveEmaConfig) -> Unit,
    onUpdateMatrixConfig: ((FiveEmaMatrixConfig) -> FiveEmaMatrixConfig) -> Unit,
    onResetDefaults: () -> Unit,
    onRunSingle: (WorkspaceDestination?) -> Unit,
    onRunMatrix: () -> Unit,
    onCancelRun: () -> Unit,
    onApplyCandidate: (FiveEmaCandidateResult, WorkspaceDestination) -> Unit,
    onLoadCandidate: (FiveEmaCandidateResult) -> Unit,
    onSaveCandidate: (FiveEmaCandidateResult) -> Unit = {},
    onDeleteSaved: (String) -> Unit = {}
) {
    val lab = LocalLabColors.current
    val cfg = state.fiveEmaConfig
    val mCfg = state.fiveEmaMatrixConfig
    var showInputs by rememberSaveable { mutableStateOf(true) }
    var showMatrixInputs by rememberSaveable { mutableStateOf(false) }
    var sortKey by rememberSaveable { mutableStateOf("VAL_PF") }
    var visibleCount by rememberSaveable { mutableStateOf(100) }
    var detailCand by remember { mutableStateOf<FiveEmaCandidateResult?>(null) }
    val totalCombos = remember(mCfg) { com.btcusdt.lab.engine.FiveEmaEngine.countMatrixCombinations(mCfg) }
    val effectiveRuns = minOf(totalCombos, mCfg.budget.coerceIn(1, 50000).toLong())

    detailCand?.let { c ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { detailCand = null },
            containerColor = lab.panelElevated,
            title = { Text("5 EMA Preset Details", color = lab.accentCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(c.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = lab.textPrimary)
                    HorizontalDivider(color = lab.subtleBorder)
                    Text("EMA Length: ${c.emaLength}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Short TF: ${c.shortTimeframeMinutes}m | Buy TF: ${c.buyTimeframeMinutes}m", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Target R:R: 1:${c.rewardRisk} | Expiry: ${c.pendingExpiry} bars", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Direction: ${c.directionMode} | Daily Max: ${c.dailyMaxEntries}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Break-Even: ${if (c.moveStopToBreakEven) "ON @ ${c.breakEvenTriggerR}R" else "OFF"}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Trailing Stop: ${if (c.enableTrailingStop) "ON @ ${c.trailStartR}R (${c.trailingDistance})" else "OFF"}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    Text("Session: ${c.sessionFilter}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    if (c.maxSpreadPctOfRisk > 0.0 || c.minAtrMult > 0.0 || c.maxAtrMult > 0.0 || c.useHtfTrend || c.minEmaGapAtr > 0.0 || c.minBodyPct > 0.0 || c.dailyMaxLosses > 0 || c.minVolMult > 0.0 || c.slReentryCandles > 0) {
                        HorizontalDivider(color = lab.subtleBorder)
                        if (c.slReentryCandles > 0) Text("SL Re-Entry: within ${c.slReentryCandles} candle(s)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.maxSpreadPctOfRisk > 0.0) Text("Max Spread/Risk: ${(c.maxSpreadPctOfRisk * 100).toInt()}%", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.minAtrMult > 0.0 || c.maxAtrMult > 0.0) Text("ATR Gate: ${c.minAtrMult}x – ${c.maxAtrMult}x", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.useHtfTrend) Text("HTF Trend: ${c.htfTimeframeMinutes}m EMA(${c.htfEmaLength})", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.minEmaGapAtr > 0.0) Text("EMA Gap: >= ${c.minEmaGapAtr}x ATR", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.minBodyPct > 0.0) Text("Min Body: ${(c.minBodyPct * 100).toInt()}%", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.dailyMaxLosses > 0) Text("Daily Max Losses: ${c.dailyMaxLosses}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        if (c.minVolMult > 0.0) Text("Min Vol: ${c.minVolMult}x SMA(20)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    Text("All: ${c.all.trades} trd • PF ${String.format(Locale.US, "%.2f", c.all.pf)} • WR ${String.format(Locale.US, "%.1f", c.all.winRate)}% • DD $${String.format(Locale.US, "%.0f", c.all.dd)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary)
                    Text("Train: $${String.format(Locale.US, "%.0f", c.train.pnl)} | Val: $${String.format(Locale.US, "%.0f", c.validation.pnl)} | Hold: $${String.format(Locale.US, "%.0f", c.holdout.pnl)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { detailCand = null }) {
                    Text("Close", color = lab.accentCyan)
                }
            }
        )
    }

    val sortedResults = remember(state.fiveEmaResults, sortKey) {
        when (sortKey) {
            "NET" -> state.fiveEmaResults.sortedByDescending { it.all.pnl }
            "ALL_PF" -> state.fiveEmaResults.sortedByDescending { it.all.pf }
            "DD" -> state.fiveEmaResults.sortedBy { it.all.dd }
            "WR" -> state.fiveEmaResults.sortedByDescending { it.all.winRate }
            else -> state.fiveEmaResults
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = lab.textPrimary)
                }
                Column {
                    Text("5 EMA Breakout", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text(
                        "${state.fiveEmaSymbol.symbol} • ${cfg.shortTimeframeMinutes}m Short / ${cfg.buyTimeframeMinutes}m Buy • 1:${cfg.rewardRisk}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                }
            }
            IconButton(onClick = onResetDefaults) {
                Icon(Icons.Default.RestartAlt, contentDescription = "Reset Defaults", tint = lab.accentCyan)
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = LabSpacing.contentMaxWidth),
            contentPadding = PaddingValues(LabSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(LabSpacing.md)
        ) {
            // Ticker Selector
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("TICKER", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(MarketSymbol.BTCUSDT to "BTC", MarketSymbol.XAUUSD to "XAU", MarketSymbol.NAS100 to "NAS100").forEach { (sym, lbl) ->
                                SelectablePill(
                                    label = lbl,
                                    selected = state.fiveEmaSymbol == sym,
                                    onClick = { onSelectSymbol(sym) },
                                    accentColor = lab.accentCyan
                                )
                            }
                        }
                        if (state.isRunningFiveEma) {
                            LinearProgressIndicator(progress = { state.fiveEmaProgress }, modifier = Modifier.fillMaxWidth())
                        }
                        if (state.fiveEmaStatus.isNotBlank()) {
                            Text(
                                state.fiveEmaStatus,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (state.fiveEmaStatus.startsWith("Error")) lab.bearish else if (state.isRunningFiveEma) lab.accentCyan else lab.textSecondary
                            )
                        }
                    }
                }
            }

            // Date Range & Single Run
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BACKTEST DATE RANGE", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val todayStr = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString() }
                            val yr1Str = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(1).toString() }
                            val mo6Str = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusMonths(6).toString() }
                            val ytdStr = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).withDayOfYear(1).toString() }
                            listOf(
                                Triple("All 5Y", "", ""),
                                Triple("1Y", yr1Str, todayStr),
                                Triple("6M", mo6Str, todayStr),
                                Triple("YTD", ytdStr, todayStr)
                            ).forEach { (lbl, s, e) ->
                                SelectablePill(
                                    label = lbl,
                                    selected = cfg.startDate == s && cfg.endDate == e,
                                    onClick = {
                                        onUpdateConfig { it.copy(startDate = s, endDate = e) }
                                        onUpdateMatrixConfig { it.copy(startDate = s, endDate = e) }
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LabPrimaryButton(
                                text = "Run Backtest",
                                icon = Icons.Default.PlayArrow,
                                onClick = { onRunSingle(null) },
                                enabled = !state.isRunningFiveEma,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (state.isRunningFiveEma) {
                            LabSkeletonCard(heightDp = 72)
                        }
                    }
                }
            }

            // Inputs
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("5 EMA Rules & Inputs", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            SelectablePill(label = if (showInputs) "Hide ▲" else "Show ▾", selected = showInputs, onClick = { showInputs = !showInputs })
                        }
                        AnimatedVisibility(visible = showInputs) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("EMA Len", cfg.emaLength.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(emaLength = x) } } }
                                    EmaNumField("Short TF(m)", cfg.shortTimeframeMinutes.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(shortTimeframeMinutes = x) } } }
                                    EmaNumField("Buy TF(m)", cfg.buyTimeframeMinutes.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(buyTimeframeMinutes = x) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Target RR", cfg.rewardRisk.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(rewardRisk = x) } } }
                                    EmaNumField("Expiry Bars", cfg.pendingExpiry.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(pendingExpiry = x) } } }
                                    EmaNumField("Daily Max", cfg.dailyMaxEntries.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(dailyMaxEntries = x) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)) {
                                    EmaNumField("Risk ($)", cfg.riskPerTrade.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(riskPerTrade = x) } } }
                                    EmaNumField("Spread (pts)", cfg.spreadPoints.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(spreadPoints = x) } } }
                                }
                                LabPresetChipRow(
                                    presets = listOf("EMA 3" to "3", "EMA 5" to "5", "EMA 10" to "10", "EMA 20" to "20"),
                                    selectedValue = cfg.emaLength.toString(),
                                    onSelect = { v -> v.toIntOrNull()?.let { len -> onUpdateConfig { it.copy(emaLength = len) } } },
                                    accentColor = lab.accentCyan
                                )
                                LabPresetChipRow(
                                    presets = listOf("Risk $10" to "10.0", "Risk $20" to "20.0", "Risk $50" to "50.0", "Risk $100" to "100.0"),
                                    selectedValue = cfg.riskPerTrade.toString(),
                                    onSelect = { v -> v.toDoubleOrNull()?.let { r -> onUpdateConfig { it.copy(riskPerTrade = r) } } },
                                    accentColor = lab.bullish
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SelectablePill("Shorts: ${if (cfg.shortsEnabled) "ON" else "OFF"}", cfg.shortsEnabled, { onUpdateConfig { it.copy(shortsEnabled = !it.shortsEnabled) } }, lab.bearish)
                                    SelectablePill("Longs: ${if (cfg.longsEnabled) "ON" else "OFF"}", cfg.longsEnabled, { onUpdateConfig { it.copy(longsEnabled = !it.longsEnabled) } }, lab.bullish)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Move Stop to Break-Even", fontSize = 13.sp, color = lab.textPrimary)
                                    Switch(checked = cfg.moveStopToBreakEven, onCheckedChange = { v -> onUpdateConfig { it.copy(moveStopToBreakEven = v) } })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Enable Trailing Stop", fontSize = 13.sp, color = lab.textPrimary)
                                    Switch(checked = cfg.enableTrailingStop, onCheckedChange = { v -> onUpdateConfig { it.copy(enableTrailingStop = v) } })
                                }
                                HorizontalDivider(color = lab.subtleBorder)
                                Text("PRE-TRADE FILTERS (0 = OFF)", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Daily Max Loss", cfg.dailyMaxLosses.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(dailyMaxLosses = x) } } }
                                    EmaNumField("SL Re-Entry (0-2)", cfg.slReentryCandles.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it in 0..5 }?.let { x -> onUpdateConfig { it.copy(slReentryCandles = x) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Max Spread/Risk", cfg.maxSpreadPctOfRisk.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(maxSpreadPctOfRisk = x) } } }
                                    EmaNumField("Min ATR Mult", cfg.minAtrMult.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(minAtrMult = x) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Max ATR Mult", cfg.maxAtrMult.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(maxAtrMult = x) } } }
                                    EmaNumField("EMA Gap ATR", cfg.minEmaGapAtr.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(minEmaGapAtr = x) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Min Body % (0-1)", cfg.minBodyPct.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it in 0.0..1.0 }?.let { x -> onUpdateConfig { it.copy(minBodyPct = x) } } }
                                    EmaNumField("Min Vol Mult", cfg.minVolMult.toString(), Modifier.weight(1f)) { v -> v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(minVolMult = x) } } }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("HTF Trend Filter (EMA)", fontSize = 13.sp, color = lab.textPrimary)
                                    Switch(checked = cfg.useHtfTrend, onCheckedChange = { v -> onUpdateConfig { it.copy(useHtfTrend = v) } })
                                }
                                if (cfg.useHtfTrend) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        EmaNumField("HTF TF (m)", cfg.htfTimeframeMinutes.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(htfTimeframeMinutes = x) } } }
                                        EmaNumField("HTF EMA Len", cfg.htfEmaLength.toString(), Modifier.weight(1f)) { v -> v.toIntOrNull()?.takeIf { it > 1 }?.let { x -> onUpdateConfig { it.copy(htfEmaLength = x) } } }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Parameter Matrix
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("5 EMA Parameter Matrix", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text(
                                    "Combos: ${java.text.NumberFormat.getIntegerInstance(Locale.US).format(totalCombos)} • Run: ${java.text.NumberFormat.getIntegerInstance(Locale.US).format(effectiveRuns)} • 1M SL/TP",
                                    fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan
                                )
                            }
                            SelectablePill(if (showMatrixInputs) "Hide ▲" else "Configure ▾", showMatrixInputs, { showMatrixInputs = !showMatrixInputs }, lab.tokyoPurple)
                        }
                        AnimatedVisibility(visible = showMatrixInputs) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("EMAs", mCfg.emaLengthsRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(emaLengthsRange = v) } }
                                    EmaNumField("TF Pairs", mCfg.tfPairsRange, Modifier.weight(1.3f), isText = true) { v -> onUpdateMatrixConfig { it.copy(tfPairsRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("RR Ratios", mCfg.rrRange, Modifier.weight(1.2f), isText = true) { v -> onUpdateMatrixConfig { it.copy(rrRange = v) } }
                                    EmaNumField("Expiry Bars", mCfg.pendingExpiryRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(pendingExpiryRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Daily Caps", mCfg.dailyMaxEntriesRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(dailyMaxEntriesRange = v) } }
                                    EmaNumField("Daily Loss", mCfg.dailyMaxLossesRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(dailyMaxLossesRange = v) } }
                                    EmaNumField("SL Re-Entry", mCfg.slReentryCandlesRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(slReentryCandlesRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("HTF Trend", mCfg.htfTrendRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(htfTrendRange = v) } }
                                    EmaNumField("HTF TF", mCfg.htfTimeframesRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(htfTimeframesRange = v) } }
                                    EmaNumField("HTF EMA", mCfg.htfEmaLengthsRange, Modifier.weight(1f), isText = true) { v -> onUpdateMatrixConfig { it.copy(htfEmaLengthsRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmaNumField("Sessions", mCfg.sessionFiltersRange, Modifier.weight(1.3f), isText = true) { v -> onUpdateMatrixConfig { it.copy(sessionFiltersRange = v) } }
                                    EmaNumField("Budget", mCfg.budget.toString(), Modifier.weight(0.8f)) { v -> v.toIntOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateMatrixConfig { it.copy(budget = x) } } }
                                }
                            }
                        }
                        if (state.isRunningFiveEma) {
                            LinearProgressIndicator(progress = { state.fiveEmaProgress }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = onCancelRun, colors = ButtonDefaults.buttonColors(containerColor = lab.bearish), modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(onClick = { showMatrixInputs = false; onRunMatrix() }, colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple), modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Matrix (${java.text.NumberFormat.getIntegerInstance(Locale.US).format(effectiveRuns)} runs • 1M)", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            val savedFiveEma = state.customPineScripts.filter { it.id.startsWith("five_ema_saved_") }
            if (savedFiveEma.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Saved 5 EMA Presets (${savedFiveEma.size})", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                            savedFiveEma.forEach { s ->
                                val emaVal = Regex("EMA=(\\d+)").find(s.code)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                val sTf = Regex("ShortTF=(\\d+)").find(s.code)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                val bTf = Regex("BuyTF=(\\d+)").find(s.code)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                val rrVal = Regex("RR=([0-9.]+)").find(s.code)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                                val expVal = Regex("Expiry=(\\d+)").find(s.code)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                val dMax = Regex("DailyMax=(\\d+)").find(s.code)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                fun loadIntoCfg() {
                                    onUpdateConfig { cur ->
                                        cur.copy(
                                            emaLength = emaVal ?: cur.emaLength,
                                            shortTimeframeMinutes = sTf ?: cur.shortTimeframeMinutes,
                                            buyTimeframeMinutes = bTf ?: cur.buyTimeframeMinutes,
                                            rewardRisk = rrVal ?: cur.rewardRisk,
                                            pendingExpiry = expVal ?: cur.pendingExpiry,
                                            dailyMaxEntries = dMax ?: cur.dailyMaxEntries
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(s.name, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = lab.textPrimary)
                                    Text(s.subtitle, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { loadIntoCfg() }, modifier = Modifier.weight(1f)) { Text("Load", fontSize = 11.sp) }
                                        OutlinedButton(onClick = { loadIntoCfg(); onRunSingle(WorkspaceDestination.STRATEGY_TESTER) }, modifier = Modifier.weight(1f)) { Text("Tester", fontSize = 11.sp) }
                                        OutlinedButton(onClick = { loadIntoCfg(); onRunSingle(WorkspaceDestination.MARKET) }, modifier = Modifier.weight(1f)) { Text("Chart", fontSize = 11.sp) }
                                        OutlinedButton(onClick = { onDeleteSaved(s.id) }, modifier = Modifier.weight(0.9f)) { Text("Del", fontSize = 11.sp, color = lab.bearish) }
                                    }
                                    HorizontalDivider(color = lab.subtleBorder)
                                }
                            }
                        }
                    }
                }
            }

            if (state.fiveEmaResults.isNotEmpty()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("VAL_PF" to "Val PF", "NET" to "Net P&L", "ALL_PF" to "All PF", "DD" to "Lowest DD", "WR" to "Win Rate").forEach { (k, lbl) ->
                            SelectablePill(label = lbl, selected = sortKey == k, onClick = { sortKey = k })
                        }
                    }
                }
                items(sortedResults.take(visibleCount), key = { "ema5_${it.rank}_${it.name}" }) { cand ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("#${cand.rank} ${cand.name}", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                                Text(
                                    "${if (cand.all.pnl >= 0) "+" else "-"}$${String.format(Locale.US, "%.2f", kotlin.math.abs(cand.all.pnl))}",
                                    fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (cand.all.pnl >= 0) lab.bullish else lab.bearish
                                )
                            }
                            Text(
                                "PF ${String.format(Locale.US, "%.2f", cand.all.pf)} • WR ${String.format(Locale.US, "%.1f", cand.all.winRate)}% • DD $${String.format(Locale.US, "%.0f", cand.all.dd)} • Trd ${cand.all.trades}",
                                fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onApplyCandidate(cand, WorkspaceDestination.MARKET) }, colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.panelBg), modifier = Modifier.weight(1f)) { Text("Chart", fontSize = 11.sp) }
                                OutlinedButton(onClick = { onApplyCandidate(cand, WorkspaceDestination.STRATEGY_TESTER) }, modifier = Modifier.weight(1f)) { Text("Tester", fontSize = 11.sp) }
                                OutlinedButton(onClick = { detailCand = cand }, modifier = Modifier.weight(1f)) { Text("Details", fontSize = 11.sp) }
                                OutlinedButton(onClick = { onSaveCandidate(cand) }, modifier = Modifier.weight(1f)) { Text("Save", fontSize = 11.sp) }
                            }
                        }
                    }
                }
                if (sortedResults.size > visibleCount) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { visibleCount += 100 },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Show +100 (${visibleCount}/${sortedResults.size})", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { visibleCount = sortedResults.size },
                                modifier = Modifier.weight(0.7f)
                            ) {
                                Text("Show All", fontSize = 11.sp)
                            }
                        }
                    }
                }
            } else {
                item {
                    LabEmptyState(
                        icon = Icons.AutoMirrored.Filled.ShowChart,
                        title = "5 EMA Matrix Ready",
                        guidance = "5m Short above EMA; Buy TF below EMA. Configure parameters or tap Run Backtest below.",
                        ctaLabel = "Run Backtest",
                        onCta = { onRunSingle(null) }
                    )
                }
            }
        }
        HorizontalDivider(color = lab.cardBorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LabSpacing.lg, vertical = LabSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LabPrimaryButton(
                text = "Run",
                icon = Icons.Default.PlayArrow,
                onClick = { onRunSingle(null) },
                enabled = !state.isRunningFiveEma,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { onRunSingle(WorkspaceDestination.MARKET) },
                enabled = !state.isRunningFiveEma,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = LabSpacing.minTap)
            ) {
                Text("Chart", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = { onRunSingle(WorkspaceDestination.STRATEGY_TESTER) },
                enabled = !state.isRunningFiveEma,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = LabSpacing.minTap)
            ) {
                Text("Tester", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun EmaNumField(label: String, value: String, modifier: Modifier = Modifier, isText: Boolean = false, onValueChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    androidx.compose.runtime.LaunchedEffect(text) {
        if (text != value) {
            kotlinx.coroutines.delay(250L)
            onValueChange(text)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (isText) KeyboardType.Text else KeyboardType.Decimal),
        modifier = modifier
    )
}
