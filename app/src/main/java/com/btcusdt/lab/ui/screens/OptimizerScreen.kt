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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.OptimizerCandidate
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
    onExportCsv: () -> Unit
) {
    val lab = LocalLabColors.current
    var minPf by remember { mutableDoubleStateOf(1.0) }
    var maxDd by remember { mutableDoubleStateOf(10_000.0) }
    var sortBy by remember { mutableStateOf("RANK") }

    val filtered = remember(state.optimizerCandidates, minPf, maxDd, sortBy) {
        val list = state.optimizerCandidates.filter { it.all.pf >= minPf && it.all.dd <= maxDd }
        when (sortBy) {
            "NET" -> list.sortedByDescending { it.all.pnl }
            "PF" -> list.sortedByDescending { it.all.pf }
            "DD" -> list.sortedBy { it.all.dd }
            else -> list.sortedBy { it.rank }
        }
    }

    val selected = filtered.getOrNull(state.selectedOptimizerIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0)))
        ?: state.optimizerCandidates.firstOrNull()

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
                    Text("Four-Zone Optimizer", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("${state.optimizerCandidates.size} screened presets • Fixed $100 risk", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                }
                IconButton(onClick = onExportCsv, modifier = Modifier.size(44.dp).testTag("export_optimizer_csv")) {
                    Icon(Icons.Default.Download, contentDescription = "Export Optimizer CSV", tint = lab.accentCyan)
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
                    text = "Screening estimates only (independent 1m model, fixed $100 risk, no compounding). Legacy all-closed-trades WR shown in matrix; confirm finalists in PineTS. Not TradingView-verified."
                )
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

                            if (selected.exitCounts.isNotEmpty()) {
                                val exSummary = selected.exitCounts.entries.joinToString("  •  ") { "${it.key}: ${it.value}" }
                                Text("Exits: $exSummary", fontFamily = MonoFont, fontSize = 10.5.sp, color = lab.textSecondary)
                            }
                            selected.extraBpsPnl?.let { bps ->
                                MetricKeyValueRow("Stress Test (+1 bps/side)", fmtUsd(bps), if (bps >= 0) lab.bullish else lab.bearish)
                            }

                            Button(
                                onClick = { onOpenInPineEditor(selected) },
                                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("optimizer_open_in_pine")
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Preset in Pine Editor", fontWeight = FontWeight.Bold)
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
