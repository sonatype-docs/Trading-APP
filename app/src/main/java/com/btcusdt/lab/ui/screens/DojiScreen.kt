package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.btcusdt.lab.model.*
import java.util.Locale

@Composable
fun DojiScreen(state: DojiState, saved: List<SavedPineScript>, onOpenDrawer: () -> Unit,
               onRun: (List<MarketSymbol>, Map<DojiAxis,List<String>>) -> Unit,
               onSave: (DojiPreset) -> Unit, onOpen: (DojiPreset, WorkspaceDestination, String?) -> Unit) {
    var symbols by rememberSaveable { mutableStateOf(listOf(MarketSymbol.BTCUSDT.name)) }
    var values by rememberSaveable { mutableStateOf(DojiAxis.entries.map { it.starter }) }
    val parsed = remember(values) { DojiAxis.entries.associateWith { values[it.ordinal].split(',').map { x -> x.trim() }.filter { x -> x.isNotEmpty() } } }
    val presets = state.results
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Doji Round Number Breakout", style=MaterialTheme.typography.titleMedium)
            TextButton(onClick=onOpenDrawer) { Text("Menu") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            MarketSymbol.entries.filter { it != MarketSymbol.XAGUSD }.forEach { s ->
                FilterChip(s.name in symbols, { symbols = if (s.name in symbols) symbols - s.name else symbols + s.name }, { Text(s.mt5Symbol) })
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding=PaddingValues(10.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item { Text("Matrix parameters", style=MaterialTheme.typography.titleSmall) }
            items(DojiAxis.entries.toList()) { axis ->
                OutlinedTextField(values[axis.ordinal], { text -> values = values.toMutableList().also { it[axis.ordinal] = text } },
                    label={Text(axis.label)}, modifier=Modifier.fillMaxWidth(), singleLine=true)
            }
            item {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(enabled=!state.running, onClick={ onRun(symbols.map { MarketSymbol.valueOf(it) }, parsed) }) { Text("Run matrix") }
                    Text(if(state.running) state.status else "${state.results.size} results", modifier=Modifier.padding(top=12.dp))
                }
                if(state.running) LinearProgressIndicator(state.progress, Modifier.fillMaxWidth())
            }
            item { Text("Results", style=MaterialTheme.typography.titleMedium) }
            items(presets, key={it.preset.label + it.preset.values.hashCode()}) { row ->
                val id = saved.firstOrNull { it.code == com.btcusdt.lab.data.DojiPresetCodec.encode(row.preset) }?.id
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(row.preset.label, style=MaterialTheme.typography.titleSmall)
                    val m=row.all
                    Text("${m.trades} trades · Net ${"%.2f".format(Locale.US,m.net)} · PF ${"%.2f".format(Locale.US,m.pf)} · WR ${"%.1f".format(Locale.US,m.wr*100)}% · DD ${"%.2f".format(Locale.US,m.dd)} · ${m.streak}L")
                    Text("TF ${row.preset[DojiAxis.SIGNAL_TF]}m · body ≤${row.preset[DojiAxis.MAX_BODY]}% · wick ≥${row.preset[DojiAxis.MIN_WICK]}% · grid ${row.preset[DojiAxis.ROUND_STEP]} + ${row.preset[DojiAxis.ENTRY_OFFSET]} · life ${row.preset[DojiAxis.LIFE]} bars", style=MaterialTheme.typography.bodySmall)
                    Text("Stop ${row.preset[DojiAxis.STOP]} · ${row.preset[DojiAxis.TARGET_MODE]} · RR ${row.preset[DojiAxis.RR]} · BE ${row.preset[DojiAxis.BREAKEVEN]} · trail ${row.preset[DojiAxis.TRAIL_TRIGGER]}/${row.preset[DojiAxis.TRAIL_DISTANCE]} · max/day ${row.preset[DojiAxis.MAX_TRADES]}", style=MaterialTheme.typography.bodySmall)
                    row.stats?.let { stats ->
                        Text("5Y detail: ${stats.closedPositions} closed · ${stats.openPositions} open · gross +${"%.2f".format(Locale.US,stats.grossProfit)} / -${"%.2f".format(Locale.US,stats.grossLoss)} · payoff ${"%.2f".format(Locale.US,stats.payoffRatio)} · avg ${"%.2f".format(Locale.US,stats.expectancy)} · max loss streak ${stats.maxLossStreak}", style=MaterialTheme.typography.bodySmall)
                        EquityMiniChart(stats.equityCurve)
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick={onSave(row.preset)}, enabled=id==null) { Text(if(id==null) "Save" else "Saved") }
                        TextButton(onClick={onOpen(row.preset,WorkspaceDestination.MARKET,id)}) { Text("Chart") }
                        TextButton(onClick={onOpen(row.preset,WorkspaceDestination.STRATEGY_TESTER,id)}) { Text("Strategy") }
                    }
                }}
            }
        }
    }
}

@Composable
private fun EquityMiniChart(points: List<EquityPoint>) {
    if (points.size < 2) return
    Canvas(Modifier.fillMaxWidth().height(72.dp).padding(vertical = 4.dp)) {
        val vals = points.map { it.reportedEquity }; val lo = vals.minOrNull() ?: 0.0; val hi = vals.maxOrNull() ?: 1.0
        val span = (hi - lo).coerceAtLeast(1e-9)
        val path = androidx.compose.ui.graphics.Path()
        vals.forEachIndexed { i, v ->
            val x = size.width * i / (vals.size - 1).toFloat(); val y = size.height * (1f - ((v - lo) / span).toFloat())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color(0xff00d7c4), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
    }
}
