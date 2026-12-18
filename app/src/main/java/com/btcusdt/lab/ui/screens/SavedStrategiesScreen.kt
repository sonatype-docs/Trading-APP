package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.FiveEmaEngine
import com.btcusdt.lab.model.SavedComboStrategy
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.LabEmptyState
import com.btcusdt.lab.ui.components.LabPrimaryButton
import com.btcusdt.lab.ui.components.LabSurfaceCard
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedStrategiesScreen(
    state: LabUiState,
    onApplyCombo: (SavedComboStrategy, WorkspaceDestination) -> Unit,
    onDeleteCombo: (String) -> Unit,
    onNavigateToStrategy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    var detailsCombo by remember { mutableStateOf<SavedComboStrategy?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("RECENT") }

    val filteredCombos = remember(state.savedComboStrategies, searchQuery, sortBy) {
        val q = searchQuery.trim().lowercase()
        val list = if (q.isEmpty()) state.savedComboStrategies else state.savedComboStrategies.filter {
            it.name.lowercase().contains(q) || it.baseScriptName.lowercase().contains(q) || it.symbol.symbol.lowercase().contains(q)
        }
        when (sortBy) {
            "PF" -> list.sortedByDescending { it.profitFactor }
            "PNL" -> list.sortedByDescending { it.netPnl }
            else -> list.sortedByDescending { it.createdAtMs }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = LabSpacing.contentMaxWidth),
            contentPadding = PaddingValues(LabSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(LabSpacing.md)
        ) {
            item {
                LabSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = lab.accentCyan)
                        Text(
                            text = "Saved Combo Strategies",
                            style = MaterialTheme.typography.titleMedium,
                            color = lab.textPrimary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            color = lab.accentTint,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${state.savedComboStrategies.size} saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = lab.accentCyan,
                                modifier = Modifier.padding(horizontal = LabSpacing.sm, vertical = LabSpacing.xs)
                            )
                        }
                    }
                    Text(
                        text = "Base script + Weekday, 2H IST, Precision (SL+/TP-), BE, and Zone settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textLabel
                    )
                    if (state.savedComboStrategies.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filter combos by name or ticker…", style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = lab.textLabel) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)) {
                            SelectablePill("Recent", sortBy == "RECENT", { sortBy = "RECENT" }, lab.accentCyan)
                            SelectablePill("Top PF", sortBy == "PF", { sortBy = "PF" }, lab.bullish)
                            SelectablePill("Top Net", sortBy == "PNL", { sortBy = "PNL" }, lab.bullish)
                        }
                    }
                }
            }

            if (filteredCombos.isEmpty()) {
                item {
                    if (state.savedComboStrategies.isEmpty()) {
                        LabEmptyState(
                            icon = Icons.Default.Bookmark,
                            title = "No saved combo strategies yet",
                            guidance = "Tune a strategy in Strategy Tester and tap Save Combo to store it here.",
                            ctaLabel = "Go to Strategy Tester",
                            onCta = onNavigateToStrategy
                        )
                    } else {
                        LabEmptyState(
                            icon = Icons.Default.Search,
                            title = "No combos match \"$searchQuery\"",
                            guidance = "Clear the filter or inspect all saved presets.",
                            ctaLabel = "Clear Filter",
                            onCta = { searchQuery = "" }
                        )
                    }
                }
            } else {
                items(filteredCombos, key = { it.id }) { combo ->
                    SavedComboCard(
                        combo = combo,
                        state = state,
                        onApplyStrategy = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onApplyCombo(combo, WorkspaceDestination.STRATEGY_TESTER)
                        },
                        onOpenChart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onApplyCombo(combo, WorkspaceDestination.MARKET)
                        },
                        onShowDetails = { detailsCombo = combo },
                        onDelete = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeleteCombo(combo.id)
                        }
                    )
                }
            }
        }
    }

    detailsCombo?.let { c ->
        var showRawPine by remember(c.id) { mutableStateOf(false) }
        val decodedEma = remember(c.pineCode) { FiveEmaEngine.decodeConfigComment(c.pineCode)?.second }
        AlertDialog(
            onDismissRequest = { detailsCombo = null },
            containerColor = lab.panelElevated,
            titleContentColor = lab.textPrimary,
            textContentColor = lab.textPrimary,
            title = {
                Text(c.name, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(LabSpacing.sm)
                ) {
                    DetailRow("Base Script", c.baseScriptName.ifBlank { "Active Strategy" })
                    DetailRow("Symbol", c.symbol.displayPair)
                    DetailRow("Saved At", RepoDataLoader.formatTimestamp(c.createdAtMs, state.timezoneMode))
                    HorizontalDivider(color = lab.cardBorderSubtle)
                    DetailRow("Net P&L", String.format(Locale.US, "%+.2f USDT", c.netPnl))
                    DetailRow("Win Rate", String.format(Locale.US, "%.2f%%", c.winRate))
                    DetailRow("Profit Factor", String.format(Locale.US, "%.2f", c.profitFactor))
                    DetailRow("Max Drawdown", String.format(Locale.US, "%.2f USDT", c.maxDd))
                    DetailRow("Closed Trades", "${c.tradesCount}")
                    HorizontalDivider(color = lab.cardBorderSubtle)
                    if (decodedEma != null) {
                        Text("Parsed Entry Rules", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
                        DetailRow("EMA & Timeframes", "EMA ${decodedEma.emaLength} • ${decodedEma.shortTimeframeMinutes}m Short / ${decodedEma.buyTimeframeMinutes}m Buy")
                        DetailRow("Target & Expiry", "1:${decodedEma.rewardRisk} RR • ${decodedEma.pendingExpiry} bar expiry")
                        DetailRow("ATR & Body Gate", "${decodedEma.minAtrMult}x–${decodedEma.maxAtrMult}x ATR • Body ≥ ${(decodedEma.minBodyPct * 100).toInt()}%")
                        DetailRow("Daily Risk Limits", "Max ${decodedEma.dailyMaxEntries} entries / ${decodedEma.dailyMaxLosses} losses")
                        HorizontalDivider(color = lab.cardBorderSubtle)
                    }
                    DetailRow("Excluded Weekdays", if (c.excludedWeekdays.isEmpty()) "None" else c.excludedWeekdays.sorted().joinToString(", "))
                    DetailRow("Excluded 2H IST", if (c.excludedHours.isEmpty()) "None" else c.excludedHours.sorted().joinToString(", ") { "%02d:00".format(it) })
                    DetailRow("Skip News Days", if (c.skipNewsDays) "Yes" else "No")
                    DetailRow("Direction Filter", c.directionFilter)
                    DetailRow("Precision SL Cushion", String.format(Locale.US, "+%.2f R", c.slCushionR))
                    DetailRow("Precision TP Trim", String.format(Locale.US, "-%.2f R", c.tpTrimR))
                    DetailRow(
                        "BE Analyser Mode",
                        when (c.beOverrideMode) {
                            "NO_BE" -> "No BE (Take SL or TP)"
                            "PROFIT_LOCK" -> String.format(Locale.US, "Lock +%.2fR at %.2fR", c.beLockProfitR, c.beLockTriggerR)
                            else -> "Strategy Default (${c.beOverrideMode})"
                        }
                    )
                    DetailRow("Included Zones", c.includedZones.sorted().joinToString(", "))
                    DetailRow("Exclude Weekends", if (c.excludeWeekends) "Yes" else "No")
                    if (c.pineCode.isNotBlank()) {
                        HorizontalDivider(color = lab.cardBorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Raw Pine Config", style = MaterialTheme.typography.labelMedium, color = lab.textLabel)
                            TextButton(
                                onClick = { showRawPine = !showRawPine },
                                modifier = Modifier.defaultMinSize(minHeight = LabSpacing.minTap)
                            ) {
                                Text(if (showRawPine) "Hide" else "Show Raw", color = lab.accentCyan)
                            }
                        }
                        if (showRawPine) {
                            Surface(
                                color = lab.chartBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, lab.cardBorderSubtle)
                            ) {
                                Text(
                                    text = c.pineCode.take(900) + if (c.pineCode.length > 900) "\n..." else "",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = lab.textBody,
                                    modifier = Modifier.padding(LabSpacing.sm)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                LabPrimaryButton(
                    text = "Apply Combo",
                    onClick = {
                        detailsCombo = null
                        onApplyCombo(c, WorkspaceDestination.STRATEGY_TESTER)
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { detailsCombo = null },
                    modifier = Modifier.defaultMinSize(minHeight = LabSpacing.minTap)
                ) {
                    Text("Close", color = lab.textLabel)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedComboCard(
    combo: SavedComboStrategy,
    state: LabUiState,
    onApplyStrategy: () -> Unit,
    onOpenChart: () -> Unit,
    onShowDetails: () -> Unit,
    onDelete: () -> Unit
) {
    val lab = LocalLabColors.current
    val pnlColor = if (combo.netPnl >= 0.0) lab.bullish else lab.bearish
    LabSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
                Text(
                    text = combo.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = lab.textPrimary
                )
                Text(
                    text = "${combo.baseScriptName.ifBlank { "Strategy" }} • ${combo.symbol.displayPair} • ${RepoDataLoader.formatTimestamp(combo.createdAtMs, state.timezoneMode)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = lab.textLabel
                )
            }
            IconButton(onClick = onShowDetails, modifier = Modifier.size(LabSpacing.minTap)) {
                Icon(Icons.Default.Info, contentDescription = "Details", tint = lab.accentCyan)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(LabSpacing.minTap)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = lab.bearish)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricPill("Net P&L", String.format(Locale.US, "%+.0f$", combo.netPnl), pnlColor)
            MetricPill("Win Rate", String.format(Locale.US, "%.1f%%", combo.winRate), lab.textPrimary)
            MetricPill("PF", String.format(Locale.US, "%.2f", combo.profitFactor), lab.textPrimary)
            MetricPill("Max DD", String.format(Locale.US, "%.0f$", combo.maxDd), lab.bearish)
            MetricPill("Trades", "${combo.tradesCount}", lab.textPrimary)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(LabSpacing.sm)
        ) {
            val wdLabel = if (combo.excludedWeekdays.isEmpty()) "All Days" else "Skip ${combo.excludedWeekdays.sorted().joinToString(",")}"
            val hrLabel = if (combo.excludedHours.isEmpty()) "All Hours" else "Skip ${combo.excludedHours.size}x2H IST"
            val precLabel = "SL +${String.format(Locale.US, "%.2f", combo.slCushionR)}R / TP -${String.format(Locale.US, "%.2f", combo.tpTrimR)}R"
            val beLabel = when (combo.beOverrideMode) {
                "NO_BE" -> "BE: Off"
                "PROFIT_LOCK" -> String.format(Locale.US, "Lock +%.1fR@%.1fR", combo.beLockProfitR, combo.beLockTriggerR)
                else -> "BE: Default"
            }
            val dirLabel = "Dir: ${combo.directionFilter}"
            val zoneLabel = "Zones: ${combo.includedZones.sorted().joinToString("")}"
            listOfNotNull(
                wdLabel,
                hrLabel,
                precLabel,
                beLabel,
                dirLabel,
                zoneLabel,
                if (combo.skipNewsDays) "No News" else null,
                if (combo.excludeWeekends) "No Weekends" else null
            ).forEach { chipText ->
                Surface(
                    color = lab.chartBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, lab.cardBorderSubtle)
                ) {
                    Text(
                        text = chipText,
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textLabel,
                        modifier = Modifier.padding(horizontal = LabSpacing.sm, vertical = LabSpacing.xs)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)
        ) {
            LabPrimaryButton(
                text = "Apply",
                icon = Icons.Default.PlayArrow,
                onClick = onApplyStrategy,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onOpenChart,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = LabSpacing.minTap),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, lab.cardBorderSubtle),
                contentPadding = PaddingValues(vertical = LabSpacing.sm)
            ) {
                Icon(Icons.Default.CandlestickChart, contentDescription = null, modifier = Modifier.size(16.dp), tint = lab.textBody)
                Spacer(modifier = Modifier.width(LabSpacing.xs))
                Text("Chart", style = MaterialTheme.typography.labelLarge, color = lab.textBody)
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    val lab = LocalLabColors.current
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = lab.textLabel)
        Text(text = value, fontFamily = MonoFont, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val lab = LocalLabColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = lab.textLabel)
        Spacer(modifier = Modifier.width(LabSpacing.md))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
    }
}
