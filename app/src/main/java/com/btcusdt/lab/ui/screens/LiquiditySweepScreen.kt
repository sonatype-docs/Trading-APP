package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.LiquiditySweepCandidateResult
import com.btcusdt.lab.model.LiquiditySweepConfig
import com.btcusdt.lab.model.LiquiditySweepMatrixConfig
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtRatio
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

@Composable
fun LiquiditySweepScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectSymbol: (MarketSymbol) -> Unit,
    onSyncArchive: () -> Unit,
    onUpdateConfig: ((LiquiditySweepConfig) -> LiquiditySweepConfig) -> Unit,
    onResetToPineDefaults: () -> Unit,
    onUpdateMatrixConfig: ((LiquiditySweepMatrixConfig) -> LiquiditySweepMatrixConfig) -> Unit,
    onResetMatrixConfig: () -> Unit,
    onRunSingle: (WorkspaceDestination?) -> Unit,
    onRunMatrix: (Boolean) -> Unit,
    onRunAll3Tickers1Y1M: () -> Unit = {},
    onCancelMatrix: () -> Unit,
    onApplyCandidate: (LiquiditySweepCandidateResult, WorkspaceDestination) -> Unit,
    onLoadCandidateInputs: (LiquiditySweepCandidateResult) -> Unit,
    onSaveCandidate: (LiquiditySweepCandidateResult) -> Unit = {},
    onPushToLive: (Double, Boolean, Boolean) -> Unit
) {
    val lab = LocalLabColors.current
    val cfg = state.liquiditySweepConfig
    val mCfg = state.liquiditySweepMatrixConfig
    val supportedSymbols = remember { listOf(MarketSymbol.BTCUSDT, MarketSymbol.XAUUSD, MarketSymbol.NAS100) }

    var showSingleInputs by rememberSaveable { mutableStateOf(true) }
    var showMatrixInputs by rememberSaveable { mutableStateOf(false) }
    var sortKey by rememberSaveable { mutableStateOf("VAL_PF") }
    var visibleCount by rememberSaveable { mutableStateOf(50) }
    var minPfFilter by rememberSaveable { mutableStateOf(0.0) }
    var showPushDialog by remember { mutableStateOf(false) }
    var customQtyText by remember(cfg.orderQuantity) { mutableStateOf(cfg.orderQuantity.toString()) }
    var pushDryRun by remember { mutableStateOf(state.mt5AutoStatus?.dryRun ?: true) }
    var pushArmed by remember { mutableStateOf(true) }

    val sortedResults = remember(state.liquiditySweepResults, sortKey, minPfFilter) {
        val filtered = state.liquiditySweepResults.filter { it.all.pf >= minPfFilter }
        when (sortKey) {
            "NET" -> filtered.sortedByDescending { it.all.pnl }
            "ALL_PF" -> filtered.sortedByDescending { it.all.pf }
            "DD" -> filtered.sortedBy { it.all.dd }
            "WR" -> filtered.sortedByDescending { it.all.winRate }
            else -> filtered
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        // Top Bar
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(46.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Liquidity Sweep Breakout",
                        style = MaterialTheme.typography.titleMedium,
                        color = lab.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        state.liquiditySweepArchiveInfo.ifBlank { "${state.liquiditySweepSymbol.symbol} • PineScript v6" },
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onSyncArchive, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Sync, contentDescription = "Sync 1M Archive", tint = lab.accentCyan)
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Ticker Selector (BTC, XAU, NAS100)
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("TICKER & LOCAL 1M DATA", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            supportedSymbols.forEach { sym ->
                                val active = state.liquiditySweepSymbol == sym
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) lab.accentCyan else lab.panelBg,
                                    border = BorderStroke(1.dp, if (active) lab.accentCyan else lab.subtleBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectSymbol(sym) }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            when (sym) {
                                                MarketSymbol.BTCUSDT -> "BTC"
                                                MarketSymbol.XAUUSD -> "XAU"
                                                else -> "NAS100"
                                            },
                                            fontFamily = MonoFont,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) Color.Black else lab.textPrimary
                                        )
                                        Text(
                                            when (sym) {
                                                MarketSymbol.BTCUSDT -> "5Y FundingPips MT5"
                                                else -> "5Y + MT5 Live"
                                            },
                                            fontSize = 11.sp,
                                            color = if (active) Color.Black.copy(alpha = 0.75f) else lab.textMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        if (state.isRunningLiquiditySweep) {
                            LinearProgressIndicator(progress = { state.liquiditySweepProgress }, modifier = Modifier.fillMaxWidth())
                        }
                        if (state.liquiditySweepStatus.isNotBlank()) {
                            Text(
                                state.liquiditySweepStatus,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (state.isRunningLiquiditySweep) lab.accentCyan else lab.textSecondary
                            )
                        }
                    }
                }
            }

            // Direct Actions: Single Run, Chart, Tester, Push Live
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BACKTEST DATE RANGE", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LsNumField("Start (YYYY-MM-DD)", cfg.startDate, Modifier.weight(1f), isText = true) { v ->
                                onUpdateConfig { it.copy(startDate = v.trim()) }
                                onUpdateMatrixConfig { it.copy(startDate = v.trim()) }
                            }
                            LsNumField("End (YYYY-MM-DD)", cfg.endDate, Modifier.weight(1f), isText = true) { v ->
                                onUpdateConfig { it.copy(endDate = v.trim()) }
                                onUpdateMatrixConfig { it.copy(endDate = v.trim()) }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val todayStr = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString() }
                            val yr1Str = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(1).toString() }
                            val mo6Str = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusMonths(6).toString() }
                            val ytdStr = remember { java.time.LocalDate.now(java.time.ZoneOffset.UTC).withDayOfYear(1).toString() }
                            listOf(
                                Triple("All 5Y", "", ""),
                                Triple("1Y", yr1Str, todayStr),
                                Triple("6M", mo6Str, todayStr),
                                Triple("YTD", ytdStr, todayStr),
                                Triple("Feb17-Dec4", "2026-02-17", "2026-12-04")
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
                        HorizontalDivider(color = lab.subtleBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onRunSingle(null) },
                                enabled = !state.isRunningLiquiditySweep,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                            }
                            Button(
                                onClick = { onRunSingle(WorkspaceDestination.MARKET) },
                                enabled = !state.isRunningLiquiditySweep,
                                colors = ButtonDefaults.buttonColors(containerColor = lab.bullish),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Chart", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                            }
                            OutlinedButton(
                                onClick = { onRunSingle(WorkspaceDestination.STRATEGY_TESTER) },
                                enabled = !state.isRunningLiquiditySweep,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tester", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Button(
                            onClick = {
                                customQtyText = cfg.orderQuantity.toString()
                                showPushDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Push to Live Trades (Qty: ${cfg.orderQuantity})", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        state.liquiditySweepSingleStats?.let { st ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelBg,
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${st.closedPositions} trd • WR ${fmtPct(st.winRate)} • PF ${fmtRatio(st.profitFactor)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    Text(
                                        fmtUsd(st.reportedNet),
                                        fontFamily = MonoFont,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (st.reportedNet >= 0) lab.bullish else lab.bearish
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // PineScript Inputs Card
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showSingleInputs = !showSingleInputs },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                                Column(modifier = Modifier.weight(1f)) {
                                Text("PineScript Inputs (${cfg.timeframeMinutes}m • ${cfg.rewardRisk}R • Spread ${cfg.spreadPoints})", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text("StrictInside=${cfg.strictInside} • Expiry=${cfg.pendingExpiry} • HTF EMA=${if (cfg.useTrendFilter) "${cfg.trendEmaLength}@${cfg.trendTimeframeMinutes}m" else "Off"}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            }
                            Text(if (showSingleInputs) "Hide ▲" else "Edit ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }
                        AnimatedVisibility(visible = showSingleInputs) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Chart TF (m)", cfg.timeframeMinutes.toString(), Modifier.weight(1f)) { v ->
                                        v.toIntOrNull()?.takeIf { it > 0 }?.let { tf -> onUpdateConfig { it.copy(timeframeMinutes = tf) } }
                                    }
                                    LsNumField("Target RR", cfg.rewardRisk.toString(), Modifier.weight(1f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { r -> onUpdateConfig { it.copy(rewardRisk = r) } }
                                    }
                                    LsNumField("Expiry Bars", cfg.pendingExpiry.toString(), Modifier.weight(1f)) { v ->
                                        v.toIntOrNull()?.takeIf { it >= 0 }?.let { ex -> onUpdateConfig { it.copy(pendingExpiry = ex) } }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Min Sweep Ticks", cfg.minSweepTicks.toString(), Modifier.weight(0.8f)) { v ->
                                        v.toIntOrNull()?.takeIf { it >= 0 }?.let { t -> onUpdateConfig { it.copy(minSweepTicks = t) } }
                                    }
                                    LsNumField("Spread (pts)", cfg.spreadPoints.toString(), Modifier.weight(0.8f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it >= 0.0 }?.let { sp ->
                                            onUpdateConfig { it.copy(spreadPoints = sp) }
                                            onUpdateMatrixConfig { it.copy(spreadPoints = sp) }
                                        }
                                    }
                                    if (cfg.sizingMode == "Risk per trade") {
                                        LsNumField("Risk ($)", cfg.riskPerTrade.toString(), Modifier.weight(1.0f)) { v ->
                                            v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { r -> onUpdateConfig { it.copy(riskPerTrade = r) } }
                                        }
                                    } else {
                                        LsNumField("Lots", cfg.orderQuantity.toString(), Modifier.weight(1.0f)) { v ->
                                            v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { q -> onUpdateConfig { it.copy(orderQuantity = q) } }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SelectablePill(
                                        label = "Strict Inside: ${if (cfg.strictInside) "ON" else "OFF"}",
                                        selected = cfg.strictInside,
                                        onClick = { onUpdateConfig { it.copy(strictInside = !it.strictInside) } }
                                    )
                                    SelectablePill(
                                        label = "Longs: ${if (cfg.longsEnabled) "ON" else "OFF"}",
                                        selected = cfg.longsEnabled,
                                        onClick = { onUpdateConfig { it.copy(longsEnabled = !it.longsEnabled) } },
                                        accentColor = lab.bullish
                                    )
                                    SelectablePill(
                                        label = "Shorts: ${if (cfg.shortsEnabled) "ON" else "OFF"}",
                                        selected = cfg.shortsEnabled,
                                        onClick = { onUpdateConfig { it.copy(shortsEnabled = !it.shortsEnabled) } },
                                        accentColor = lab.bearish
                                    )
                                    SelectablePill(
                                        label = if (cfg.entryMode.startsWith("Stop")) "Entry: Stop Wick" else "Entry: Close",
                                        selected = cfg.entryMode.startsWith("Stop"),
                                        onClick = {
                                            onUpdateConfig {
                                                it.copy(entryMode = if (it.entryMode.startsWith("Stop")) "Wait for close beyond trigger" else "Stop order on wick break")
                                            }
                                        }
                                    )
                                    SelectablePill(
                                        label = if (cfg.sizingMode == "Risk per trade") "Sizing: Risk \$${cfg.riskPerTrade.toInt()}" else "Sizing: Fixed Lots",
                                        selected = cfg.sizingMode == "Risk per trade",
                                        onClick = {
                                            onUpdateConfig {
                                                it.copy(sizingMode = if (it.sizingMode == "Risk per trade") "Fixed quantity" else "Risk per trade")
                                            }
                                        },
                                        accentColor = lab.tokyoPurple
                                    )
                                    SelectablePill(
                                        label = if (cfg.useIntrabar1m) "Exec: 1M Real" else "Exec: Chart OHLC (TV)",
                                        selected = cfg.useIntrabar1m,
                                        onClick = { onUpdateConfig { it.copy(useIntrabar1m = !it.useIntrabar1m) } },
                                        accentColor = lab.warningAmber
                                    )
                                    SelectablePill(
                                        label = "No Sat/Sun: ${if (cfg.weekdaysOnly) "ON" else "OFF"}",
                                        selected = cfg.weekdaysOnly,
                                        onClick = { onUpdateConfig { it.copy(weekdaysOnly = !it.weekdaysOnly) } },
                                        accentColor = lab.accentCyan
                                    )
                                    SelectablePill(
                                        label = "Session: ${cfg.sessionFilter}",
                                        selected = cfg.sessionFilter != "ALL",
                                        onClick = {
                                            val order = listOf("ALL", "LDN_NY", "NY", "TOKYO_LDN")
                                            val next = order[(order.indexOf(cfg.sessionFilter).coerceAtLeast(0) + 1) % order.size]
                                            onUpdateConfig { it.copy(sessionFilter = next) }
                                        },
                                        accentColor = lab.tokyoPurple
                                    )
                                    SelectablePill(
                                        label = "MaxL/Day: ${if (cfg.dailyMaxLosses <= 0) "Off" else cfg.dailyMaxLosses}",
                                        selected = cfg.dailyMaxLosses > 0,
                                        onClick = {
                                            val next = when (cfg.dailyMaxLosses) { 0 -> 2; 2 -> 3; else -> 0 }
                                            onUpdateConfig { it.copy(dailyMaxLosses = next) }
                                        },
                                        accentColor = lab.warningAmber
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Move Stop to Break-Even", fontSize = 11.sp, color = lab.textPrimary)
                                    Switch(
                                        checked = cfg.moveStopToBreakEven,
                                        onCheckedChange = { on -> onUpdateConfig { it.copy(moveStopToBreakEven = on) } }
                                    )
                                }
                                if (cfg.moveStopToBreakEven) {
                                    LsNumField("Break-Even Trigger (R)", cfg.breakEvenTriggerR.toString(), Modifier.fillMaxWidth()) { v ->
                                        v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { r -> onUpdateConfig { it.copy(breakEvenTriggerR = r) } }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Enable Trailing Stop", fontSize = 11.sp, color = lab.textPrimary)
                                    Switch(
                                        checked = cfg.enableTrailingStop,
                                        onCheckedChange = { on -> onUpdateConfig { it.copy(enableTrailingStop = on) } }
                                    )
                                }
                                if (cfg.enableTrailingStop) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LsNumField("Trail Start (R)", cfg.trailStartR.toString(), Modifier.weight(1f)) { v ->
                                            v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { r -> onUpdateConfig { it.copy(trailStartR = r) } }
                                        }
                                        LsNumField("Trail Dist (pts)", cfg.trailingDistance.toString(), Modifier.weight(1f)) { v ->
                                            v.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { d -> onUpdateConfig { it.copy(trailingDistance = d) } }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Require HTF EMA Trend Filter", fontSize = 11.sp, color = lab.textPrimary)
                                    Switch(
                                        checked = cfg.useTrendFilter,
                                        onCheckedChange = { on -> onUpdateConfig { it.copy(useTrendFilter = on) } }
                                    )
                                }
                                if (cfg.useTrendFilter) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LsNumField("Trend TF (m)", cfg.trendTimeframeMinutes.toString(), Modifier.weight(1f)) { v ->
                                            v.toIntOrNull()?.takeIf { it > 0 }?.let { t -> onUpdateConfig { it.copy(trendTimeframeMinutes = t) } }
                                        }
                                        LsNumField("Trend EMA Len", cfg.trendEmaLength.toString(), Modifier.weight(1f)) { v ->
                                            v.toIntOrNull()?.takeIf { it >= 2 }?.let { l -> onUpdateConfig { it.copy(trendEmaLength = l) } }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onResetToPineDefaults, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset Pine 1.5R Defaults", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Matrix Sweep Card
            item {
                val theoretical = remember(mCfg) { mCfg.theoreticalCombinations() }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showMatrixInputs = !showMatrixInputs },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val isLiveSp = state.mt5Snapshot.liveSpreads.containsKey(state.liquiditySweepSymbol.symbol)
                                val spTag = if (isLiveSp) "MT5 Live" else "Default"
                                Text("Parameter Matrix (${fmtInt(theoretical.toInt())} combos)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text("Sampling ${mCfg.budget} • Spread ${cfg.spreadPoints}pt ($spTag) • Walk-Forward 60/20/20", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                            }
                            Text(if (showMatrixInputs) "Hide ▲" else "Configure ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.tokyoPurple)
                        }
                        AnimatedVisibility(visible = showMatrixInputs) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("TFs (m)", mCfg.timeframesRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(timeframesRange = v) } }
                                    LsNumField("RR Ratios", mCfg.rrRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(rrRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Strict Inside", mCfg.strictInsideRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(strictInsideRange = v) } }
                                    LsNumField("Expiry Bars", mCfg.pendingExpiryRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(pendingExpiryRange = v) } }
                                    LsNumField("Min Ticks", mCfg.minSweepTicksRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(minSweepTicksRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Directions", mCfg.directionsRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(directionsRange = v) } }
                                    LsNumField("Sizing Modes", mCfg.sizingModesRange, Modifier.weight(1.2f)) { v -> onUpdateMatrixConfig { it.copy(sizingModesRange = v) } }
                                    LsNumField("HTF Trend", mCfg.useTrendFilterRange, Modifier.weight(0.8f)) { v -> onUpdateMatrixConfig { it.copy(useTrendFilterRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Move BE", mCfg.moveBeRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(moveBeRange = v) } }
                                    LsNumField("BE R", mCfg.beTriggerRRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(beTriggerRRange = v) } }
                                    LsNumField("Trail", mCfg.enableTrailRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(enableTrailRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Trail Start R", mCfg.trailStartRRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(trailStartRRange = v) } }
                                    LsNumField("Trail Dist Pts", mCfg.trailingDistRange, Modifier.weight(1f)) { v -> onUpdateMatrixConfig { it.copy(trailingDistRange = v) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Trend TFs", mCfg.trendTimeframesRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(trendTimeframesRange = v) } }
                                    LsNumField("Trend EMAs", mCfg.trendEmaLengthsRange, Modifier.weight(1.1f)) { v -> onUpdateMatrixConfig { it.copy(trendEmaLengthsRange = v) } }
                                    LsNumField("Spread (pts)", mCfg.spreadPoints.toString(), Modifier.weight(0.8f)) { v ->
                                        v.toDoubleOrNull()?.takeIf { it >= 0.0 }?.let { sp ->
                                            onUpdateMatrixConfig { it.copy(spreadPoints = sp) }
                                            onUpdateConfig { it.copy(spreadPoints = sp) }
                                        }
                                    }
                                    LsNumField("Budget", mCfg.budget.toString(), Modifier.weight(0.7f)) { v -> v.toIntOrNull()?.let { b -> onUpdateMatrixConfig { it.copy(budget = b.coerceIn(1, 5000)) } } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LsNumField("Sessions", mCfg.sessionFiltersRange, Modifier.weight(1.2f)) { v -> onUpdateMatrixConfig { it.copy(sessionFiltersRange = v) } }
                                    LsNumField("Max Loss/Day", mCfg.dailyMaxLossesRange, Modifier.weight(0.9f)) { v -> onUpdateMatrixConfig { it.copy(dailyMaxLossesRange = v) } }
                                }
                            }
                        }
                        if (state.isRunningLiquiditySweep) {
                            LinearProgressIndicator(progress = { state.liquiditySweepProgress }, modifier = Modifier.fillMaxWidth())
                        }
                        if (state.liquiditySweepStatus.isNotBlank()) {
                            Text(
                                state.liquiditySweepStatus,
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (state.liquiditySweepStatus.startsWith("Error")) lab.bearish else if (state.isRunningLiquiditySweep) lab.accentCyan else lab.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.isRunningLiquiditySweep) {
                                Button(
                                    onClick = onCancelMatrix,
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.bearish),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop", fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Button(
                                    onClick = { showMatrixInputs = false; onRunMatrix(false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run Matrix", fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(onClick = { showMatrixInputs = false; onRunMatrix(true) }) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = "Force Rerun", tint = lab.warningAmber)
                                }
                            }
                        }
                        if (!state.isRunningLiquiditySweep) {
                            OutlinedButton(
                                onClick = { showMatrixInputs = false; onRunAll3Tickers1Y1M() },
                                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run All 3 Tickers (1Y • 1M Real)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                            }
                        }
                    }
                }
            }

            if (state.liquiditySweepResults.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("VAL_PF" to "Val PF", "NET" to "Net P&L", "ALL_PF" to "All PF", "DD" to "Lowest DD", "WR" to "Win Rate").forEach { (k, lbl) ->
                            SelectablePill(label = lbl, selected = sortKey == k, onClick = { sortKey = k })
                        }
                        SelectablePill(
                            label = "PF>=1.2",
                            selected = minPfFilter == 1.2,
                            onClick = { minPfFilter = if (minPfFilter == 1.2) 0.0 else 1.2 },
                            accentColor = lab.bullish
                        )
                    }
                }
            } else {
                item {
                    DisclaimerBanner(
                        text = "Run single settings on Chart/Tester, or run the matrix across BTC, XAU, and NAS100."
                    )
                }
            }

            items(sortedResults.take(visibleCount), key = { "ls_${it.rank}_${it.name}" }) { cand ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("#${cand.rank} ${cand.name}", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary, modifier = Modifier.weight(1f))
                            Text(
                                fmtUsd(cand.all.pnl),
                                fontFamily = MonoFont,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cand.all.pnl >= 0) lab.bullish else lab.bearish
                            )
                        }
                        Text(
                            "PF ${fmtRatio(cand.all.pf)} • WR ${fmtPct(cand.all.winRate)} • DD ${fmtUsd(cand.all.dd)} • Trd ${cand.all.trades}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                        Text(
                            "Train ${fmtUsd(cand.train.pnl)} | Val ${fmtUsd(cand.validation.pnl)} | Hold ${fmtUsd(cand.holdout.pnl)}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApplyCandidate(cand, WorkspaceDestination.MARKET) },
                                colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Chart", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
                            }
                            OutlinedButton(
                                onClick = { onApplyCandidate(cand, WorkspaceDestination.STRATEGY_TESTER) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Tester", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onLoadCandidateInputs(cand) },
                                modifier = Modifier.weight(0.9f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text("Load", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onSaveCandidate(cand) },
                                modifier = Modifier.weight(0.9f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text("Save", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPushDialog) {
        AlertDialog(
            onDismissRequest = { showPushDialog = false },
            containerColor = lab.panelElevated,
            title = { Text("Push Liquidity Sweep to Live", color = lab.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Ticker: ${state.liquiditySweepSymbol.symbol} • ${cfg.timeframeMinutes}m • ${cfg.rewardRisk}R • ${cfg.entryMode}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    OutlinedTextField(
                        value = customQtyText,
                        onValueChange = { customQtyText = it },
                        label = { Text("Custom Order Quantity (Lots)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dry Run (Log only)", fontSize = 13.sp, color = lab.textPrimary)
                        Switch(checked = pushDryRun, onCheckedChange = { pushDryRun = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Armed", fontSize = 13.sp, color = lab.textPrimary)
                        Switch(checked = pushArmed, onCheckedChange = { pushArmed = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = customQtyText.toDoubleOrNull()?.coerceAtLeast(0.001) ?: cfg.orderQuantity
                        showPushDialog = false
                        onPushToLive(qty, pushDryRun, pushArmed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple)
                ) {
                    Text("Push Runner", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPushDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LsNumField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isText: Boolean = false,
    onValueChange: (String) -> Unit
) {
    var text by remember { mutableStateOf(value) }
    androidx.compose.runtime.LaunchedEffect(value) {
        if (isText) {
            if (value != text) text = value
        } else {
            val curNum = text.toDoubleOrNull()
            val newNum = value.toDoubleOrNull()
            if (newNum == null) {
                if (value != text) text = value
            } else if (curNum == null || kotlin.math.abs(curNum - newNum) > 1e-9) {
                text = value
            }
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            onValueChange(next)
        },
        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = MonoFont, fontSize = 11.sp),
        modifier = modifier
    )
}
