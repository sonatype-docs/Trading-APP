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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.CarryPolicy
import com.btcusdt.lab.model.FourZoneConfig
import com.btcusdt.lab.model.HeatmapData
import com.btcusdt.lab.model.ZoneParamConfig
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.DualEquityChart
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
fun ResearchScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onUpdateConfig: ((FourZoneConfig) -> FourZoneConfig) -> Unit,
    onResetConfig: () -> Unit,
    onRunResearch: () -> Unit,
    onCancelResearch: () -> Unit,
    onRunHeatmap: () -> Unit,
    onOpenOnMarket: () -> Unit,
    onExportPine: () -> Unit
) {
    val lab = LocalLabColors.current
    val cfg = state.researchConfig
    var expandedZone by remember { mutableStateOf<String?>(null) }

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
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strategy Research Lab", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("Per-zone parameters, baselines & 2D stability heatmap", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                }
                IconButton(onClick = onResetConfig, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Restore, contentDescription = "Reset research controls", tint = lab.textSecondary)
                }
                IconButton(onClick = onExportPine, modifier = Modifier.size(44.dp).testTag("research_export_pine")) {
                    Icon(Icons.Default.Download, contentDescription = "Download Pine v6", tint = lab.accentCyan)
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                DisclaimerBanner(
                    text = "Interactive Kotlin four-zone laboratory (fixed $100 risk, same-bar BE rules, TradeAccounting conventions). Independent research — not TradingView-verified."
                )
            }

            // Global Controls Card
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Global Execution Rules", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        Text("Entry / Stop Buffer (points)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf(0.0, 10.0, 20.0, 30.0, 40.0).forEach { b ->
                                SelectablePill(
                                    label = "${b.toInt()}pt",
                                    selected = cfg.bufferPoints == b,
                                    onClick = { onUpdateConfig { it.copy(bufferPoints = b) } }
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
                    }
                }
            }

            // Per-Zone A-D Collapsible Parameter Cards
            item {
                SectionHeader("Per-Zone A–D Controls", "Tap a zone to tune BE R, partial exits, expiry & wide-gap cap")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

            // Run / Cancel Buttons
            item {
                if (state.isRunningResearch) {
                    LinearProgressIndicator(progress = { state.researchProgress }, modifier = Modifier.fillMaxWidth(), color = lab.accentCyan)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onCancelResearch, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Cancel Simulation (${(state.researchProgress * 100).toInt()}%)")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunResearch,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("research_run_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(5.dp))
                            Text("Run Variant", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onRunHeatmap,
                            enabled = !state.isRunningHeatmap,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("research_heatmap_button")
                        ) {
                            if (state.isRunningHeatmap) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(5.dp))
                            Text("Heatmap")
                        }
                    }
                }
            }

            // Simulation Results + Baseline Comparison (Variant vs P05 vs BE Off)
            state.researchStats?.let { rStats ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard(
                                "Variant Net P&L",
                                fmtUsd(rStats.reportedNet),
                                "Broker: ${fmtUsd(rStats.brokerNet)}",
                                valueColor = if (rStats.reportedNet >= 0) lab.bullish else lab.bearish,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                "PF / TP-SL WR",
                                "${fmtRatio(rStats.profitFactor)} • ${fmtPct(rStats.winRate, 1)}",
                                "${fmtInt(rStats.closedPositions)} trd • DD $${rStats.closedDrawdown.toInt()}",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        DualEquityChart(
                            title = "Variant vs P05 Baseline Equity",
                            primaryLabel = "Variant",
                            primaryPoints = rStats.equityCurve,
                            secondaryLabel = "P05",
                            secondaryPoints = state.baselineP05Stats?.equityCurve.orEmpty()
                        )

                        // Baseline Comparison Table
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Counterfactual Baselines (Same Accounting)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                MetricKeyValueRow("Custom Variant", "${fmtUsd(rStats.reportedNet)} • PF ${fmtRatio(rStats.profitFactor)} • DD ${fmtUsd(rStats.closedDrawdown, false)}", lab.accentCyan)
                                state.baselineP05Stats?.let { p05 ->
                                    MetricKeyValueRow("P05 (Uniform 1.5R BE)", "${fmtUsd(p05.reportedNet)} • PF ${fmtRatio(p05.profitFactor)} • DD ${fmtUsd(p05.closedDrawdown, false)}")
                                }
                                state.baselineBeOffStats?.let { beOff ->
                                    MetricKeyValueRow("BE-Off Counterfactual", "${fmtUsd(beOff.reportedNet)} • PF ${fmtRatio(beOff.profitFactor)} • DD ${fmtUsd(beOff.closedDrawdown, false)}")
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenOnMarket,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = lab.chartBg),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("research_open_on_market")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Open Variant on Market", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2-Parameter Stability Heatmap
            state.heatmapData?.let { hm ->
                item {
                    StabilityHeatmapCard(hm)
                }
            }

            // Feature #6: Precision Tuning (Hair-Miss Audit) on Research Screen
            if (state.allPositions.isNotEmpty()) {
                item {
                    val hair = remember(state.allPositions, state.includedZones, state.hourlyCandles) {
                        com.btcusdt.lab.data.TradeAccounting.computeHairMissStats(
                            positions = state.allPositions,
                            candles = state.hourlyCandles,
                            includedZones = state.includedZones
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Hair-Miss Audit (SL 0.10R / TP 0.15R)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            MetricKeyValueRow("Missed TP by <0.15R", "${hair.missedTpByHairCount}/${hair.totalDecisiveLosses} (${fmtPct(hair.missedTpByHairPct)}) • +${fmtUsd(hair.missedTpRecoverableUsd, false)}")
                            MetricKeyValueRow("Stopped by <0.10R then TP", "${hair.stoppedByHairThenTpCount}/${hair.totalDecisiveLosses} (${fmtPct(hair.stoppedByHairPct)})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ZoneConfigAccordion(
    zone: ZoneParamConfig,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onUpdate: (ZoneParamConfig) -> Unit
) {
    val lab = LocalLabColors.current
    val accent = if (zone.isBuy) lab.zoneBuyGreen else lab.zoneSellTeal
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, if (zone.enabled) accent.copy(alpha = 0.55f) else lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Zone ${zone.zone} (${if (zone.isBuy) "BUY" else "SELL"})  •  ${zone.entryRatio}/${zone.stopRatio}/${zone.targetRatio}",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (zone.enabled) accent else lab.textMuted
                    )
                    Text(
                        "BE ${if (zone.breakEvenR == 0.0) "Off" else "${zone.breakEvenR}R"} • Partial ${zone.partialPercent}% @ ${zone.partialR}R • MaxGap ${if (zone.maxGapPct == 0.0) "Off" else "${zone.maxGapPct}%"}",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = lab.textSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = zone.enabled,
                    onCheckedChange = { onUpdate(zone.copy(enabled = it)) }
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = lab.subtleBorder)
                    Text("Break-Even Trigger (R)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(0.0, 1.0, 1.5, 2.0, 2.5).forEach { r ->
                            SelectablePill(
                                label = if (r == 0.0) "Off" else "${r}R",
                                selected = zone.breakEvenR == r,
                                accentColor = accent,
                                onClick = { onUpdate(zone.copy(breakEvenR = r)) }
                            )
                        }
                    }
                    Text("Partial Take-Profit (% at 1R)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(0, 25, 50, 75).forEach { pct ->
                            SelectablePill(
                                label = if (pct == 0) "Off" else "$pct%",
                                selected = zone.partialPercent == pct,
                                accentColor = accent,
                                onClick = { onUpdate(zone.copy(partialPercent = pct)) }
                            )
                        }
                    }
                    Text("Pre-Trade Wide-Gap Filter (Skip if Gap > X%)", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(0.0, 1.0, 1.5, 2.0).forEach { g ->
                            SelectablePill(
                                label = if (g == 0.0) "No Cap" else "<= ${g}%",
                                selected = zone.maxGapPct == g,
                                accentColor = lab.warningAmber,
                                onClick = { onUpdate(zone.copy(maxGapPct = g)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StabilityHeatmapCard(hm: HeatmapData) {
    val lab = LocalLabColors.current
    val maxNet = hm.cells.maxOfOrNull { it.netPnl } ?: 1.0
    val minNet = hm.cells.minOfOrNull { it.netPnl } ?: -1.0

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("2-Parameter Stability Heatmap", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
            Text("${hm.yParamName} (rows) × ${hm.xParamName} (columns) — Recent 2.5Y sweep", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.width(46.dp))
                        hm.xLabels.forEach { xl ->
                            Box(modifier = Modifier.width(66.dp), contentAlignment = Alignment.Center) {
                                Text(xl, fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = lab.textMuted)
                            }
                        }
                    }
                    hm.yLabels.forEach { yl ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.width(46.dp)) {
                                Text(yl, fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = lab.textMuted)
                            }
                            hm.xLabels.forEach { xl ->
                                val cell = hm.cells.firstOrNull { it.xLabel == xl && it.yLabel == yl }
                                val net = cell?.netPnl ?: 0.0
                                val norm = if (maxNet > minNet) ((net - minNet) / (maxNet - minNet)).toFloat().coerceIn(0f, 1f) else 0.5f
                                val bg = if (net >= 0) lab.bullish.copy(alpha = 0.14f + norm * 0.36f) else lab.bearish.copy(alpha = 0.18f + (1f - norm) * 0.32f)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = bg,
                                    modifier = Modifier.width(66.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "${if (net >= 0) "+" else ""}${"%.0f".format(net)}",
                                            fontFamily = MonoFont,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = lab.textPrimary
                                        )
                                        Text(
                                            "PF ${fmtRatio(cell?.profitFactor ?: 0.0)}",
                                            fontFamily = MonoFont,
                                            fontSize = 8.5.sp,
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
    }
}
