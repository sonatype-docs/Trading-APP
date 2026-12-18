package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.engine.PropFirmSimEngine
import com.btcusdt.lab.model.PropFirmMaxLossMode
import com.btcusdt.lab.model.PropFirmRiskSweepPoint
import com.btcusdt.lab.model.PropFirmRulesPreset
import com.btcusdt.lab.model.PropFirmSimConfig
import com.btcusdt.lab.model.PropFirmSimResult
import com.btcusdt.lab.model.PropFirmSizingBasis
import com.btcusdt.lab.model.PropFirmSourceOption
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import kotlin.math.max
import kotlin.math.min

@Composable
fun PropFirmScreen(
    state: LabUiState,
    sources: List<PropFirmSourceOption>,
    onSelectSource: (String) -> Unit,
    onSelectPreset: (PropFirmRulesPreset) -> Unit,
    onUpdateConfig: ((PropFirmSimConfig) -> PropFirmSimConfig) -> Unit,
    onRunSimulation: () -> Unit,
    onCancelSimulation: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val lab = LocalLabColors.current
    val cfg = state.propFirmConfig
    val res = state.propFirmResult
    val activeSource = sources.firstOrNull { it.id == state.propFirmSourceId } ?: sources.firstOrNull()
    var showSourcePicker by remember { mutableStateOf(false) }
    var showRulesEditor by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(lab.panelBg)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Prop Firm Monte Carlo", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                Text(
                    "LuxAlgo Engine • 10,000 Paths • Seed ${cfg.seed}",
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = lab.accentCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { if (state.isRunningPropFirm) onCancelSimulation() else onRunSimulation() }) {
                Icon(
                    imageVector = if (state.isRunningPropFirm) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = "Run Simulation",
                    tint = if (state.isRunningPropFirm) lab.bearish else lab.accentCyan
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Source Strategy / Preset / Combo Dropdown Card
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("STRATEGY / PRESET / COMBO SOURCE", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = lab.panelElevated,
                            border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSourcePicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeSource?.label ?: "Select Strategy / Preset",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = lab.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (activeSource != null) {
                                        Text(
                                            text = "${activeSource.group} • ${activeSource.detail}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.accentCyan
                                        )
                                    }
                                }
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose source", tint = lab.accentCyan)
                            }
                        }

                        if (state.propFirmSourceId == "MANUAL_STATS") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PfNumField("Win Rate %", cfg.manualWinRatePct.toString(), Modifier.weight(1f)) { v ->
                                    v.toDoubleOrNull()?.takeIf { it in 1.0..99.0 }?.let { x -> onUpdateConfig { it.copy(manualWinRatePct = x) } }
                                }
                                PfNumField("Avg Win R", cfg.manualAvgWinR.toString(), Modifier.weight(1f)) { v ->
                                    v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { x -> onUpdateConfig { it.copy(manualAvgWinR = x) } }
                                }
                                PfNumField("Avg Loss R", cfg.manualAvgLossR.toString(), Modifier.weight(1f)) { v ->
                                    v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { x -> onUpdateConfig { it.copy(manualAvgLossR = x) } }
                                }
                                PfNumField("Trd/Day", cfg.manualTradesPerDay.toString(), Modifier.weight(1f)) { v ->
                                    v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { x -> onUpdateConfig { it.copy(manualTradesPerDay = x) } }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Prop Firm Ruleset & Sizing Card
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showRulesEditor = !showRulesEditor },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Prop Firm Rules (${cfg.phasesCount}-Step • ${fmtUsd(cfg.accountSize)})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = lab.textPrimary
                                )
                                Text(
                                    "Tgt ${cfg.phase1TargetPct}%${if (cfg.phasesCount >= 2) "/${cfg.phase2TargetPct}%" else ""} • MaxDD ${cfg.maxLossPct}% (${cfg.maxLossMode.name.take(6)}) • Daily ${cfg.dailyLossPct}%",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                            }
                            Text(if (showRulesEditor) "Hide ▲" else "Edit ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }

                        // Preset selector pills
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PropFirmSimEngine.PRESETS.forEach { preset ->
                                SelectablePill(
                                    label = preset.name,
                                    selected = cfg.presetId == preset.id,
                                    onClick = { onSelectPreset(preset) }
                                )
                            }
                        }

                        // Sizing Basis & Risk % quick row
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SelectablePill(
                                label = if (cfg.sizingBasis == PropFirmSizingBasis.NORMALIZED_R_RISK_PCT) "Sizing: Risk %" else "Sizing: Actual $",
                                selected = cfg.sizingBasis == PropFirmSizingBasis.NORMALIZED_R_RISK_PCT,
                                onClick = {
                                    onUpdateConfig {
                                        it.copy(
                                            sizingBasis = if (it.sizingBasis == PropFirmSizingBasis.NORMALIZED_R_RISK_PCT)
                                                PropFirmSizingBasis.STRATEGY_ACTUAL_PNL
                                            else PropFirmSizingBasis.NORMALIZED_R_RISK_PCT
                                        )
                                    }
                                },
                                accentColor = lab.tokyoPurple
                            )
                            if (cfg.sizingBasis == PropFirmSizingBasis.NORMALIZED_R_RISK_PCT) {
                                PfNumField("Risk % / Trade", cfg.riskPerTradePct.toString(), Modifier.weight(1f)) { v ->
                                    v.toDoubleOrNull()?.takeIf { it in 0.05..10.0 }?.let { r -> onUpdateConfig { it.copy(riskPerTradePct = r) } }
                                }
                            }
                            PfNumField("Sims", cfg.simulationsCount.toString(), Modifier.weight(0.9f)) { v ->
                                v.toIntOrNull()?.let { n -> onUpdateConfig { it.copy(simulationsCount = n.coerceIn(500, 20_000)) } }
                            }
                        }

                        AnimatedVisibility(visible = showRulesEditor) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PfNumField("Account $", cfg.accountSize.toInt().toString(), Modifier.weight(1.2f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it >= 1000 }?.let { a -> onUpdateConfig { it.copy(presetId = "custom", accountSize = a) } }
                                    }
                                    PfNumField("Phases", cfg.phasesCount.toString(), Modifier.weight(0.8f)) { v ->
                                        v.toIntOrNull()?.let { p -> onUpdateConfig { it.copy(presetId = "custom", phasesCount = p.coerceIn(1, 3)) } }
                                    }
                                    PfNumField("P1 Tgt %", cfg.phase1TargetPct.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", phase1TargetPct = x) } }
                                    }
                                    if (cfg.phasesCount >= 2) {
                                        PfNumField("P2 Tgt %", cfg.phase2TargetPct.toString(), Modifier.weight(1f)) { v ->
                                            v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", phase2TargetPct = x) } }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PfNumField("Max DD %", cfg.maxLossPct.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", maxLossPct = x) } }
                                    }
                                    PfNumField("Daily DD %", cfg.dailyLossPct.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", dailyLossPct = x) } }
                                    }
                                    PfNumField("Min Days", cfg.minTradingDays.toString(), Modifier.weight(0.9f)) { v ->
                                        v.toIntOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", minTradingDays = x) } }
                                    }
                                    PfNumField("Max Days", cfg.maxTradingDays.toString(), Modifier.weight(0.9f)) { v ->
                                        v.toIntOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", maxTradingDays = x) } }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PropFirmMaxLossMode.entries.forEach { mode ->
                                        SelectablePill(
                                            label = mode.label,
                                            selected = cfg.maxLossMode == mode,
                                            onClick = { onUpdateConfig { it.copy(presetId = "custom", maxLossMode = mode) } }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PfNumField("Fee $", cfg.challengeFeeUsd.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", challengeFeeUsd = x) } }
                                    }
                                    PfNumField("Payout %", cfg.fundedTargetPayoutPct.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", fundedTargetPayoutPct = x) } }
                                    }
                                    PfNumField("Split %", cfg.profitSplitPct.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it in 10.0..100.0 }?.let { x -> onUpdateConfig { it.copy(presetId = "custom", profitSplitPct = x) } }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Refund Fee on Pass", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    Switch(checked = cfg.refundFeeOnPass, onCheckedChange = { on -> onUpdateConfig { it.copy(refundFeeOnPass = on) } })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Run Optimal Risk % Sweep (0.25%–3%)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    Switch(checked = cfg.runRiskSweep, onCheckedChange = { on -> onUpdateConfig { it.copy(runRiskSweep = on) } })
                                }
                            }
                        }

                        if (state.propFirmStatus.isNotBlank()) {
                            Text(state.propFirmStatus, fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        if (state.isRunningPropFirm) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = lab.accentCyan, trackColor = lab.panelElevated)
                        }

                        Button(
                            onClick = { if (state.isRunningPropFirm) onCancelSimulation() else onRunSimulation() },
                            colors = ButtonDefaults.buttonColors(containerColor = if (state.isRunningPropFirm) lab.bearish else lab.accentCyan),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (state.isRunningPropFirm) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = if (state.isRunningPropFirm) Color.White else Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isRunningPropFirm) "Stop Simulation" else "Run ${fmtInt(cfg.simulationsCount)} Monte Carlo Journeys",
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.isRunningPropFirm) Color.White else Color.Black
                            )
                        }
                    }
                }
            }

            // 3. Simulation Results Dashboard
            if (res == null) {
                item {
                    DisclaimerBanner(
                        text = "Select any strategy, saved preset, or matrix combo above and run 10,000 stationary-bootstrap Monte Carlo journeys under exact Prop Firm drawdown & daily-loss rules."
                    )
                }
            } else {
                // Empirical source metrics summary
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.panelElevated,
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.28f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(res.sourceLabel, style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            Text(
                                "${fmtInt(res.tradeCount)} trades • WR ${fmtPct(res.winRatePct)} • AvgWin ${String.format("%.2f", res.avgWinR)}R / AvgLoss ${String.format("%.2f", res.avgLossR)}R • ${String.format("%.2f", res.tradesPerDay)} trd/day",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary
                            )
                        }
                    }
                }

                // Headline KPIs (2x2 grid)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PfKpiCard(
                                title = "PASS PROBABILITY",
                                value = fmtPct(res.passRatePct),
                                sub = "95% CI ${fmtPct(res.passRateCiLowPct)}–${fmtPct(res.passRateCiHighPct)}",
                                color = if (res.passRatePct >= 25.0) lab.bullish else lab.warningAmber,
                                modifier = Modifier.weight(1f)
                            )
                            PfKpiCard(
                                title = "EXPECTED VALUE (EV)",
                                value = fmtUsd(res.expectedValueUsd),
                                sub = "Funded Payout: ${fmtPct(res.fundedPayoutRatePct)}",
                                color = if (res.expectedValueUsd >= 0) lab.bullish else lab.bearish,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PfKpiCard(
                                title = "EXPECTED ATTEMPTS",
                                value = String.format("%.2fx", res.expectedAttempts),
                                sub = "Est. Cost ${fmtUsd(res.expectedCostUsd)}",
                                color = lab.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            PfKpiCard(
                                title = "MEDIAN TIME TO FUND",
                                value = if (res.medianDaysToFund > 0) "${res.medianDaysToFund} days" else "N/A",
                                sub = "P1 ${fmtPct(res.phase1PassPct)}${if (cfg.phasesCount >= 2) " • P2 ${fmtPct(res.phase2PassPct)}" else ""}",
                                color = lab.accentCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Breach Breakdown Bar
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("OUTCOME & BREACH BREAKDOWN", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                            val pPass = (res.passRatePct / 100.0).toFloat().coerceIn(0f, 1f)
                            val pDaily = (res.dailyBreachPct / 100.0).toFloat().coerceIn(0f, 1f)
                            val pMax = (res.maxDdBreachPct / 100.0).toFloat().coerceIn(0f, 1f)
                            val pTime = (res.timeBreachPct / 100.0).toFloat().coerceIn(0f, 1f)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(lab.panelElevated)
                            ) {
                                if (pPass > 0.005f) Box(Modifier.weight(pPass).fillMaxSize().background(lab.bullish))
                                if (pDaily > 0.005f) Box(Modifier.weight(pDaily).fillMaxSize().background(lab.warningAmber))
                                if (pMax > 0.005f) Box(Modifier.weight(pMax).fillMaxSize().background(lab.bearish))
                                if (pTime > 0.005f) Box(Modifier.weight(pTime).fillMaxSize().background(lab.textMuted))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Pass ${fmtPct(res.passRatePct)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish)
                                Text("Daily DD ${fmtPct(res.dailyBreachPct)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber)
                                Text("Max DD ${fmtPct(res.maxDdBreachPct)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bearish)
                                if (res.timeBreachPct > 0.1) {
                                    Text("Time ${fmtPct(res.timeBreachPct)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                }
                            }
                        }
                    }
                }

                // Monte Carlo Equity Fan Chart
                if (res.p50Path.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("MONTE CARLO EQUITY FAN (P5 / P50 / P95)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                    Text("${res.durationMs}ms", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                }
                                PropFirmFanChart(res = res, cfg = cfg, modifier = Modifier.fillMaxWidth().height(170.dp))
                            }
                        }
                    }
                }

                // Optimal Risk % Sweep Chart & Table
                if (res.riskSweep.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelBg),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("OPTIMAL RISK % SWEEP", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                                        res.optimalRiskPct?.let { opt ->
                                            Text("Peak EV at ${String.format("%.2f", opt)}% risk/trade", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    res.optimalRiskPct?.let { opt ->
                                        OutlinedButton(
                                            onClick = {
                                                onUpdateConfig { it.copy(riskPerTradePct = opt) }
                                                onRunSimulation()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Apply ${String.format("%.2f", opt)}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                PropFirmRiskSweepChart(points = res.riskSweep, optimalRiskPct = res.optimalRiskPct, modifier = Modifier.fillMaxWidth().height(150.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    res.riskSweep.forEach { pt ->
                                        val isOpt = res.optimalRiskPct == pt.riskPct
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (isOpt) lab.bullish.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("${String.format("%.2f", pt.riskPct)}%", fontFamily = MonoFont, fontSize = 11.sp, color = if (isOpt) lab.bullish else lab.textPrimary, fontWeight = if (isOpt) FontWeight.SemiBold else FontWeight.Normal)
                                            Text("Pass ${fmtPct(pt.passRatePct)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                            Text("EV ${fmtUsd(pt.expectedValueUsd)}", fontFamily = MonoFont, fontSize = 11.sp, color = if (pt.expectedValueUsd >= 0) lab.bullish else lab.bearish)
                                            Text("${pt.medianDays}d", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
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

    if (showSourcePicker) {
        PropFirmSourcePickerDialog(
            sources = sources,
            selectedId = state.propFirmSourceId,
            onSelect = {
                onSelectSource(it)
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false }
        )
    }
}

@Composable
private fun PfKpiCard(title: String, value: String, sub: String, color: Color, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelBg),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
            Text(value, fontFamily = MonoFont, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
            Text(sub, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PropFirmFanChart(res: PropFirmSimResult, cfg: PropFirmSimConfig, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    val initBal = cfg.accountSize
    val totalTargetPct = cfg.phase1TargetPct + (if (cfg.phasesCount >= 2) cfg.phase2TargetPct else 0.0)
    val targetBal = initBal * (1.0 + totalTargetPct / 100.0)
    val floorBal = initBal * (1.0 - cfg.maxLossPct / 100.0)

    val allVals = ArrayList<Double>(256)
    allVals.add(targetBal); allVals.add(floorBal)
    allVals.addAll(res.p5Path); allVals.addAll(res.p95Path)
    val minY = allVals.minOrNull() ?: floorBal
    val maxY = allVals.maxOrNull() ?: targetBal
    val spanY = (maxY - minY).coerceAtLeast(1.0)

    Canvas(modifier = modifier.background(lab.panelElevated, RoundedCornerShape(8.dp)).padding(8.dp)) {
        val w = size.width
        val h = size.height
        fun yOf(v: Double): Float = (h - ((v - minY) / spanY).toFloat() * h).coerceIn(0f, h)

        // Target & Max DD dashed lines
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        drawLine(lab.bullish.copy(alpha = 0.6f), Offset(0f, yOf(targetBal)), Offset(w, yOf(targetBal)), strokeWidth = 2f, pathEffect = dash)
        drawLine(lab.bearish.copy(alpha = 0.6f), Offset(0f, yOf(floorBal)), Offset(w, yOf(floorBal)), strokeWidth = 2f, pathEffect = dash)
        drawLine(lab.textMuted.copy(alpha = 0.3f), Offset(0f, yOf(initBal)), Offset(w, yOf(initBal)), strokeWidth = 1.5f)

        fun drawSeries(pts: List<Double>, color: Color, width: Float) {
            if (pts.size < 2) return
            val path = Path()
            pts.forEachIndexed { i, v ->
                val x = (i.toFloat() / (pts.size - 1)) * w
                val y = yOf(v)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = width))
        }

        res.sampleFailedPaths.forEach { drawSeries(it, lab.bearish.copy(alpha = 0.18f), 1.5f) }
        res.samplePassedPaths.forEach { drawSeries(it, lab.bullish.copy(alpha = 0.22f), 1.5f) }
        drawSeries(res.p5Path, lab.bearish.copy(alpha = 0.85f), 2.5f)
        drawSeries(res.p50Path, lab.accentCyan, 4f)
        drawSeries(res.p95Path, lab.bullish.copy(alpha = 0.85f), 2.5f)
    }
}

@Composable
private fun PropFirmRiskSweepChart(points: List<PropFirmRiskSweepPoint>, optimalRiskPct: Double?, modifier: Modifier = Modifier) {
    val lab = LocalLabColors.current
    Canvas(modifier = modifier.background(lab.panelElevated, RoundedCornerShape(8.dp)).padding(12.dp)) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val minEv = min(0.0, points.minOf { it.expectedValueUsd })
        val maxEv = max(1.0, points.maxOf { it.expectedValueUsd })
        val spanEv = (maxEv - minEv).coerceAtLeast(1.0)

        val zeroY = (h - ((0.0 - minEv) / spanEv).toFloat() * h).coerceIn(0f, h)
        drawLine(lab.textMuted.copy(alpha = 0.4f), Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.5f)

        val evPath = Path()
        val passPath = Path()
        points.forEachIndexed { idx, pt ->
            val x = (idx.toFloat() / (points.size - 1)) * w
            val yEv = (h - ((pt.expectedValueUsd - minEv) / spanEv).toFloat() * h).coerceIn(0f, h)
            val yPass = (h - (pt.passRatePct / 100.0).toFloat() * h).coerceIn(0f, h)
            if (idx == 0) {
                evPath.moveTo(x, yEv); passPath.moveTo(x, yPass)
            } else {
                evPath.lineTo(x, yEv); passPath.lineTo(x, yPass)
            }
            if (optimalRiskPct == pt.riskPct) {
                drawCircle(lab.bullish, radius = 8f, center = Offset(x, yEv))
            }
        }
        drawPath(passPath, color = lab.accentCyan.copy(alpha = 0.7f), style = Stroke(width = 2.5f))
        drawPath(evPath, color = lab.bullish, style = Stroke(width = 3.5f))
    }
}

@Composable
private fun PropFirmSourcePickerDialog(
    sources: List<PropFirmSourceOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(sources, query) {
        if (query.isBlank()) sources
        else sources.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.group.contains(query, ignoreCase = true) ||
                it.detail.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lab.panelElevated,
        title = { Text("Choose Strategy / Preset / Combo", color = lab.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(420.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filter scripts, presets, combos...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { opt ->
                        val active = opt.id == selectedId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) lab.accentCyan.copy(alpha = 0.14f) else lab.panelBg,
                            border = BorderStroke(1.dp, if (active) lab.accentCyan else lab.subtleBorder),
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(opt.id) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(opt.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${opt.group} • ${opt.detail}", fontFamily = MonoFont, fontSize = 11.sp, color = if (active) lab.accentCyan else lab.textMuted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PfNumField(label: String, value: String, modifier: Modifier = Modifier, onValue: (String) -> Unit) {
    var text by remember(label) { mutableStateOf(value) }
    androidx.compose.runtime.LaunchedEffect(value) {
        val curN = text.toDoubleOrNull()
        val valN = value.toDoubleOrNull()
        if (text != value && (curN == null || valN == null || kotlin.math.abs(curN - valN) > 1e-9)) {
            text = value
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onValue(it)
        },
        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
