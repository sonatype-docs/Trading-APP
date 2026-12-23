package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.AdvisorStage
import com.btcusdt.lab.model.StrategyAdvisorConfig
import com.btcusdt.lab.model.StrategyAdvisorResult
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

@Composable
fun StrategyAdvisorScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onUpdateConfig: (StrategyAdvisorConfig) -> Unit,
    onRun: () -> Unit,
    onCancel: () -> Unit,
    onApply: (StrategyAdvisorResult, WorkspaceDestination) -> Unit,
    onSave: (StrategyAdvisorResult) -> Unit,
    onDelete: (String) -> Unit
) {
    val lab = LocalLabColors.current
    val cfg = state.strategyAdvisorConfig
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenDrawer) { Icon(Icons.Default.Menu, contentDescription = "Menu") }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strategy Advisor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Offline ordered tuning · ${state.activeSymbol.displayPair}", fontSize = 11.sp, color = lab.textSecondary)
                }
                if (state.isRunningStrategyAdvisor) IconButton(onClick = onCancel) { Icon(Icons.Default.Stop, contentDescription = "Stop") }
                else IconButton(onClick = onRun) { Icon(Icons.Default.PlayArrow, contentDescription = "Run") }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = lab.panelBg)) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Pipeline order", fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                    Text("Each order is tested separately. BE → SL/TP can produce a different ledger from SL/TP → BE.", fontSize = 11.sp, color = lab.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AdvisorStage.entries.forEach { stage ->
                            SelectablePill(label = stage.label, selected = stage in cfg.stages, onClick = {
                                val next = if (stage in cfg.stages) cfg.stages - stage else cfg.stages + stage
                                onUpdateConfig(cfg.copy(stages = next))
                            })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Candidates ${cfg.maxCandidates}", fontFamily = MonoFont, fontSize = 11.sp)
                        OutlinedButton(onClick = { onUpdateConfig(cfg.copy(maxCandidates = (cfg.maxCandidates + 100).coerceAtMost(1000))) }) { Text("+100", fontSize = 11.sp) }
                        Text("Min trades ${cfg.minTrades}", fontFamily = MonoFont, fontSize = 11.sp)
                        OutlinedButton(onClick = { onUpdateConfig(cfg.copy(minTrades = (cfg.minTrades + 10).coerceAtMost(200))) }) { Text("+10", fontSize = 11.sp) }
                    }
                    if (state.isRunningStrategyAdvisor) {
                        LinearProgressIndicator(progress = { state.strategyAdvisorProgress }, modifier = Modifier.fillMaxWidth())
                        Text(state.strategyAdvisorStatus, fontSize = 11.sp, color = lab.textSecondary)
                    } else if (state.strategyAdvisorStatus.isNotBlank()) Text(state.strategyAdvisorStatus, fontSize = 11.sp, color = lab.textSecondary)
                    val hasTrades = state.allPositions.isNotEmpty() || state.activeRawFiveEmaPositions.isNotEmpty()
                    Button(onClick = onRun, enabled = !state.isRunningStrategyAdvisor && hasTrades, modifier = Modifier.fillMaxWidth()) {
                        Text(if (!hasTrades) "Run a strategy first" else "Run offline advisor matrix")
                    }
                }
            }
        }
        item { Text("Ranked presets", style = MaterialTheme.typography.titleMedium, color = lab.accentCyan) }
        if (state.strategyAdvisorReport.isNotBlank()) item {
            Surface(color = lab.accentCyan.copy(alpha = 0.08f), shape = MaterialTheme.shapes.small) {
                Text(state.strategyAdvisorReport, modifier = Modifier.padding(9.dp), fontSize = 11.sp, color = lab.textSecondary)
            }
        }
        if (state.strategyAdvisorResults.isEmpty()) item {
            Text("No results yet. The advisor tests BE, SL/TP, and time-filter combinations against the active strategy ledger.", fontSize = 12.sp, color = lab.textSecondary)
        }
        items(state.strategyAdvisorResults, key = { it.id }) { result -> ResultCard(result, onApply, onSave) }
        if (state.savedStrategyAdvisorResults.isNotEmpty()) {
            item { HorizontalDivider(); Text("Saved presets", style = MaterialTheme.typography.titleMedium, color = lab.accentCyan) }
            items(state.savedStrategyAdvisorResults, key = { "saved-${it.id}" }) { result ->
                ResultCard(result, onApply, onSave, saved = true, onDelete = onDelete)
            }
        }
    }
}

@Composable
private fun ResultCard(
    r: StrategyAdvisorResult,
    onApply: (StrategyAdvisorResult, WorkspaceDestination) -> Unit,
    onSave: (StrategyAdvisorResult) -> Unit,
    saved: Boolean = false,
    onDelete: (String) -> Unit = {}
) {
    val lab = LocalLabColors.current
    Card(colors = CardDefaults.cardColors(containerColor = lab.panelBg)) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("#${r.id.take(4)} · ${r.shortOrder}", fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
            Text("BE ${r.beMode} ${r.beTriggerR}R/${r.beProfitR}R · SL +${r.slCushionR}R · TP -${r.tpTrimR}R", fontFamily = MonoFont, fontSize = 10.sp)
            Text("Days ${r.excludedDays.ifEmpty { setOf("none") }.joinToString()} · Hours ${r.excludedHours.ifEmpty { setOf("none") }.joinToString()}", fontSize = 10.sp, color = lab.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Net ${"%.0f".format(r.netPnl)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish)
                Text("WR ${"%.1f".format(r.winRate)}%", fontFamily = MonoFont, fontSize = 11.sp)
                Text("DD ${"%.0f".format(r.maxDrawdown)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber)
                Text("LS ${r.maxLossStreak}", fontFamily = MonoFont, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { onApply(r, WorkspaceDestination.STRATEGY_TESTER) }) { Text("Apply to Strategy", fontSize = 11.sp) }
                OutlinedButton(onClick = { onApply(r, WorkspaceDestination.MARKET) }) { Text("Chart", fontSize = 11.sp) }
                OutlinedButton(onClick = { onApply(r, WorkspaceDestination.MT5_LIVE) }) { Text("Live", fontSize = 11.sp) }
                OutlinedButton(onClick = { onSave(r) }) { Text(if (saved) "Saved" else "Save", fontSize = 11.sp) }
                if (saved) OutlinedButton(onClick = { onDelete(r.id) }) { Text("Delete", fontSize = 11.sp) }
            }
        }
    }
}
