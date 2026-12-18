package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.model.LayerVisibility
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VelaScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectMarket: (MarketSymbol, Boolean) -> Unit,
    onUpdateLayers: ((LayerVisibility) -> LayerVisibility) -> Unit,
    onSelectDrawingTool: (VelaDrawingTool) -> Unit,
    onFocusDrawing: (VelaDrawing) -> Unit,
    onDeleteDrawing: (String) -> Unit,
    onClearDrawings: () -> Unit
) {
    val lab = LocalLabColors.current
    val layers = state.layers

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
                    Text("Vela Multi-Market Terminal", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("${state.activeSymbol.displayPair} • ${state.userDrawings.size} saved drawings", style = MaterialTheme.typography.labelSmall, color = lab.accentCyan)
                }
                Button(
                    onClick = { onSelectMarket(state.activeSymbol, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.padding(end = 8.dp).testTag("vela_open_chart_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chart", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                SectionHeader("Vela Market Instruments", "FundingPips-SIM1 MT5 M1 history + live broker candles")
            }

            items(MarketSymbol.entries) { sym ->
                val cov = state.marketCoverages.firstOrNull { it.symbol == sym.symbol }
                val active = state.activeSymbol == sym
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, if (active) lab.accentCyan else lab.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMarket(sym, true) }
                        .testTag("vela_market_${sym.symbol}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = lab.accentCyan.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        sym.badgeIcon,
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lab.accentCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(sym.displayPair, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                    Text(sym.sourceLabel, style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                                }
                            }
                            Text(
                                if (active) "ACTIVE →" else "Open →",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) lab.bullish else lab.accentCyan
                            )
                        }
                        if (cov != null) {
                            MetricKeyValueRow("5Y Coverage", "${fmtInt(cov.activeCandles)} active 1m • ${cov.downloadedDays}/${cov.requestedDays}d")
                            MetricKeyValueRow("Span", "${cov.firstUtc.take(10)} → ${cov.lastUtc.take(10)}")
                        } else {
                            MetricKeyValueRow("5Y Coverage", "2,375,715 FundingPips BTCUSD M1 + live broker tail")
                        }
                    }
                }
            }

            // Vela Drawing & Indicator Studio
            item {
                SectionHeader("Vela Chart Indicators & Drawing Studio", "Select a tool to draw on Vela Market chart")
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VelaDrawingTool.entries.forEach { tool ->
                                SelectablePill(
                                    label = tool.label,
                                    selected = state.activeDrawingTool == tool,
                                    onClick = {
                                        onSelectDrawingTool(tool)
                                        if (tool != VelaDrawingTool.CURSOR) {
                                            onSelectMarket(state.activeSymbol, true)
                                        }
                                    }
                                )
                            }
                        }
                        HorizontalDivider(color = lab.subtleBorder)
                        VelaLayerSwitch("EMA 20 / 50 / 200 Trend Lines", layers.showEmas) { v ->
                            onUpdateLayers { it.copy(showEmas = v) }
                        }
                        VelaLayerSwitch("Tokyo / Gap / London Session Boxes", layers.showTokyo && layers.showGap) { v ->
                            onUpdateLayers { it.copy(showTokyo = v, showGap = v, showLondon = v) }
                        }
                        VelaLayerSwitch("Fibonacci Levels & Zone A–D Plans", layers.showFibonacci) { v ->
                            onUpdateLayers { it.copy(showFibonacci = v) }
                        }
                        VelaLayerSwitch("SL / TP Risk-Reward Shaded Boxes", layers.showRiskRewardBoxes) { v ->
                            onUpdateLayers { it.copy(showRiskRewardBoxes = v) }
                        }
                        VelaLayerSwitch("Show Saved User Drawings (${state.userDrawings.size})", layers.showUserDrawings) { v ->
                            onUpdateLayers { it.copy(showUserDrawings = v) }
                        }
                    }
                }
            }

            // Saved User Drawings Inspector
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Saved Drawings (${state.activeSymbol.symbol})", "Tap any drawing to jump on chart")
                    if (state.userDrawings.isNotEmpty()) {
                        OutlinedButton(onClick = onClearDrawings) {
                            Text("Clear All", fontSize = 11.sp, color = lab.bearish)
                        }
                    }
                }
            }

            if (state.userDrawings.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Text(
                            "No user drawings yet for ${state.activeSymbol.symbol}. Pick a tool above or use the left Vela drawing toolbar directly on the Market chart.",
                            style = MaterialTheme.typography.bodySmall,
                            color = lab.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.userDrawings, key = { it.id }) { d ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onFocusDrawing(d) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.tool.label, fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = lab.accentCyan)
                                Text(
                                    "${fmtPrice(d.p1)} → ${fmtPrice(d.p2)}  •  ${RepoDataLoader.formatTimestamp(d.t1Ms, state.timezoneMode)}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteDrawing(d.id) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete drawing", tint = lab.bearish, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VelaLayerSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = lab.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
