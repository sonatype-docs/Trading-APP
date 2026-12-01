package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.data.TradeAccounting
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.KpiCard
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtRatio
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

private data class JournalDayBucket(
    val date: LocalDate,
    val netPnl: Double,
    val trades: Int,
    val wins: Int,
    val losses: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onToggleTimezone: () -> Unit,
    onFocusTrade: (AccountedPosition) -> Unit,
    onAddNote: (dateKey: String, title: String, body: String, tag: String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onExportCsv: () -> Unit
) {
    val lab = LocalLabColors.current
    var subTab by remember { mutableIntStateOf(0) }
    var zoneFilter by remember { mutableStateOf("ALL") }
    var sideFilter by remember { mutableStateOf("ALL") }
    var rangeDays by remember { mutableIntStateOf(0) } // 0 = All history, 30, 90, 365

    val zoneId = remember(state.timezoneMode) {
        if (state.timezoneMode == TimezoneMode.IST) ZoneId.of("Asia/Kolkata") else ZoneOffset.UTC
    }

    val filteredPositions = remember(state.allPositions, zoneFilter, sideFilter, rangeDays) {
        val latestMs = state.allPositions.maxOfOrNull { it.exitMs } ?: System.currentTimeMillis()
        val cutoffMs = if (rangeDays > 0) latestMs - rangeDays * 86_400_000L else Long.MIN_VALUE
        state.allPositions.filter { p ->
            (zoneFilter == "ALL" || p.zone == zoneFilter) &&
                (sideFilter == "ALL" || p.side == sideFilter) &&
                p.exitMs >= cutoffMs
        }
    }

    val summaryStats = remember(filteredPositions) {
        TradeAccounting.computeStats(filteredPositions, includedZones = setOf("A", "B", "C", "D"), openPositions = 0)
    }

    val dayBuckets = remember(filteredPositions, zoneId) {
        filteredPositions.groupBy { p ->
            Instant.ofEpochMilli(p.exitMs).atZone(zoneId).toLocalDate()
        }.mapValues { (d, list) ->
            JournalDayBucket(
                date = d,
                netPnl = list.sumOf { it.reportedPnl },
                trades = list.size,
                wins = list.count { it.isWin },
                losses = list.count { it.isLoss }
            )
        }
    }
    val activeDays = dayBuckets.values.size
    val winDays = dayBuckets.values.count { it.netPnl > 0.0 }
    val dayWinRate = if (activeDays > 0) (winDays.toDouble() / activeDays) * 100.0 else 0.0

    val availableMonths = remember(dayBuckets) {
        dayBuckets.keys.map { YearMonth.from(it) }.distinct().sorted()
    }
    var selectedMonthIdx by remember(availableMonths.size) {
        mutableIntStateOf((availableMonths.size - 1).coerceAtLeast(0))
    }
    val currentMonth = availableMonths.getOrNull(selectedMonthIdx) ?: YearMonth.now(zoneId)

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
                    Text("Strategy Journal", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("${filteredPositions.size} closed positions • ${state.timezoneMode.label} midnight", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = lab.panelElevated,
                    border = BorderStroke(1.dp, lab.subtleBorder),
                    modifier = Modifier.clickable(onClick = onToggleTimezone)
                ) {
                    Text(
                        state.timezoneMode.label,
                        fontFamily = MonoFont,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = lab.accentCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                IconButton(onClick = onExportCsv, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Download, contentDescription = "Export CSV", tint = lab.accentCyan)
                }
            }
        }

        val tabs = listOf("Dashboard", "Breakdown", "Trades", "Notes")
        TabRow(
            selectedTabIndex = subTab,
            containerColor = lab.panelBg,
            contentColor = lab.accentCyan,
            indicator = { pos ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(pos[subTab]),
                    color = lab.accentCyan
                )
            }
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    text = { Text(title, fontSize = 12.sp, fontWeight = if (subTab == idx) FontWeight.Bold else FontWeight.Medium) },
                    modifier = Modifier.testTag("journal_tab_${title.lowercase()}")
                )
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        // Compact Shared Filters Strip
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(lab.panelBg.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            listOf("ALL" to "All Zones", "A" to "ZA", "B" to "ZB", "C" to "ZC", "D" to "ZD").forEach { (z, lbl) ->
                SelectablePill(lbl, zoneFilter == z, { zoneFilter = z })
            }
            listOf("ALL" to "Both Sides", "BUY" to "Buy", "SELL" to "Sell").forEach { (s, lbl) ->
                SelectablePill(lbl, sideFilter == s, { sideFilter = s }, lab.bullish)
            }
            listOf(0 to "All 5Y", 30 to "30D", 90 to "90D", 365 to "1Y").forEach { (d, lbl) ->
                SelectablePill(lbl, rangeDays == d, { rangeDays = d }, lab.warningAmber)
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        when (subTab) {
            0 -> {
                // Dashboard: 5 Headline KPI cards + Interactive Monthly Calendar Grid
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (state.shadowInterventions.isNotEmpty()) {
                        item {
                            val sc = remember(state.shadowInterventions) {
                                com.btcusdt.lab.engine.ShadowRulesTracker.summarize(state.shadowInterventions)
                            }
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                                border = BorderStroke(1.dp, if (sc.netDeltaUsd >= 0) lab.bullish.copy(alpha = 0.45f) else lab.bearish.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "Manual Interventions: ${fmtUsd(sc.netDeltaUsd)} vs Pure Rules",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        color = if (sc.netDeltaUsd >= 0) lab.bullish else lab.bearish
                                    )
                                    Text(
                                        "Actual ${fmtUsd(sc.totalActualPnl)} • Untouched ${fmtUsd(sc.totalShadowPnl)} • ${sc.helpedCount} helped / ${sc.hurtCount} hurt",
                                        fontFamily = MonoFont,
                                        fontSize = 10.sp,
                                        color = lab.textSecondary
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard(
                                title = "NET P&L",
                                value = fmtUsd(summaryStats.reportedNet),
                                subtitle = "${summaryStats.closedPositions} closed positions",
                                valueColor = if (summaryStats.reportedNet >= 0) lab.bullish else lab.bearish,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "TP/SL WIN RATE",
                                value = fmtPct(summaryStats.winRate),
                                subtitle = "${summaryStats.wins}W / ${summaryStats.losses}L",
                                valueColor = lab.accentCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard(
                                    title = "PROFIT FACTOR",
                                    value = fmtRatio(summaryStats.profitFactor),
                                    subtitle = "${fmtUsd(summaryStats.grossProfit, false)} / ${fmtUsd(summaryStats.grossLoss, false)}",
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "AVG WIN / LOSS",
                                    value = fmtRatio(summaryStats.payoffRatio),
                                    subtitle = "${fmtUsd(summaryStats.avgWin, false)} / ${fmtUsd(summaryStats.avgLoss, false)}",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            KpiCard(
                                title = "DAY WIN RATE",
                                value = fmtPct(dayWinRate),
                                subtitle = "$winDays winning / $activeDays active days",
                                valueColor = if (dayWinRate >= 50) lab.bullish else lab.textPrimary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Monthly Calendar Widget
                    item {
                        val monthDays = dayBuckets.values.filter { YearMonth.from(it.date) == currentMonth }
                        val monthNet = monthDays.sumOf { it.netPnl }
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { if (selectedMonthIdx > 0) selectedMonthIdx-- },
                                        enabled = selectedMonthIdx > 0,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = lab.textPrimary)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${currentMonth.month.name.take(3)} ${currentMonth.year}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = lab.textPrimary)
                                        Text(
                                            "Month Net: ${fmtUsd(monthNet)} (${monthDays.sumOf { it.trades }} trades)",
                                            fontFamily = MonoFont,
                                            fontSize = 10.5.sp,
                                            color = if (monthNet >= 0) lab.bullish else lab.bearish
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (selectedMonthIdx < availableMonths.lastIndex) selectedMonthIdx++ },
                                        enabled = selectedMonthIdx < availableMonths.lastIndex,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = lab.textPrimary)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                                        Text(
                                            d,
                                            fontFamily = MonoFont,
                                            fontSize = 9.5.sp,
                                            color = lab.textMuted,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                val firstDay = currentMonth.atDay(1)
                                val leadingBlanks = (firstDay.dayOfWeek.value - 1) // Mon=0..Sun=6
                                val daysInMonth = currentMonth.lengthOfMonth()
                                val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                                for (week in 0 until totalCells / 7) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        for (col in 0 until 7) {
                                            val cellIdx = week * 7 + col
                                            val dayNum = cellIdx - leadingBlanks + 1
                                            if (dayNum in 1..daysInMonth) {
                                                val date = currentMonth.atDay(dayNum)
                                                val bucket = dayBuckets[date]
                                                val bg = when {
                                                    bucket == null -> lab.panelBg.copy(alpha = 0.55f)
                                                    bucket.netPnl > 0.0 -> lab.bullish.copy(alpha = 0.22f)
                                                    bucket.netPnl < 0.0 -> lab.bearish.copy(alpha = 0.22f)
                                                    else -> lab.warningAmber.copy(alpha = 0.16f)
                                                }
                                                val borderCol = when {
                                                    bucket == null -> lab.subtleBorder
                                                    bucket.netPnl > 0.0 -> lab.bullish.copy(alpha = 0.6f)
                                                    bucket.netPnl < 0.0 -> lab.bearish.copy(alpha = 0.6f)
                                                    else -> lab.warningAmber.copy(alpha = 0.5f)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(0.95f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(bg)
                                                        .padding(3.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.fillMaxSize(),
                                                        verticalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("$dayNum", fontFamily = MonoFont, fontSize = 8.5.sp, color = lab.textSecondary)
                                                        if (bucket != null) {
                                                            val pnlStr = if (abs(bucket.netPnl) >= 1000) {
                                                                "${if (bucket.netPnl >= 0) "+" else "-"}${"%.1f".format(abs(bucket.netPnl) / 1000)}k"
                                                            } else {
                                                                "${if (bucket.netPnl >= 0) "+" else "-"}${"%.0f".format(abs(bucket.netPnl))}"
                                                            }
                                                            Text(
                                                                pnlStr,
                                                                fontFamily = MonoFont,
                                                                fontSize = 8.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (bucket.netPnl >= 0) lab.bullish else lab.bearish,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // Breakdown: Weekday performance + Zone breakdown
                val weekdayStats = remember(filteredPositions, zoneId) {
                    DayOfWeek.entries.map { dow ->
                        val items = filteredPositions.filter {
                            Instant.ofEpochMilli(it.exitMs).atZone(zoneId).dayOfWeek == dow
                        }
                        Triple(dow.name.take(3), items.size, items.sumOf { it.reportedPnl })
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        SectionHeader("Performance by Weekday (${state.timezoneMode.label})", "Excludes BE from WR; groups partial exits")
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                weekdayStats.forEach { (name, count, net) ->
                                    MetricKeyValueRow(
                                        "$name ($count trades)",
                                        fmtUsd(net),
                                        if (net >= 0) lab.bullish else lab.bearish
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader("Zone Leaderboard", "Ranked by Net P&L")
                    }
                    items(summaryStats.zoneBreakdowns) { zb ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Zone ${zb.zone} (${zb.side})", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                                    Text(fmtUsd(zb.reportedNet), fontFamily = MonoFont, fontWeight = FontWeight.Bold, color = if (zb.reportedNet >= 0) lab.bullish else lab.bearish)
                                }
                                MetricKeyValueRow("Trades / WR / PF", "${zb.trades} • ${fmtPct(zb.winRate)} • ${fmtRatio(zb.profitFactor)}")
                                MetricKeyValueRow("Expectancy / DD", "${fmtUsd(zb.expectancy)} • ${fmtUsd(zb.closedDrawdown, false)}")
                            }
                        }
                    }
                }
            }

            2 -> {
                // Trades: Filterable list with Focus on Vela Chart
                val recentFirst = remember(filteredPositions) { filteredPositions.asReversed().take(250) }
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        SectionHeader("Recent Accounted Positions (${recentFirst.size} shown)", "Tap any trade to jump to Vela Chart")
                    }
                    items(recentFirst, key = { "${it.id}_${it.entryMs}" }) { pos ->
                        val col = when {
                            pos.reportedPnl > 0 -> lab.bullish
                            pos.reportedPnl < 0 -> lab.bearish
                            else -> lab.warningAmber
                        }
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onFocusTrade(pos) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Zone ${pos.zone} ${pos.side} • ${pos.outcome.label}", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = lab.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                    Text(fmtUsd(pos.reportedPnl), fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = col, maxLines = 1, softWrap = false)
                                }
                                Text(
                                    "${RepoDataLoader.formatTimestamp(pos.entryMs, state.timezoneMode)} • Entry ${fmtPrice(pos.entryPrice)} → Exit ${fmtPrice(pos.exitPrice)}",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // Notes: Persisted execution journal notes
                var noteTitle by remember { mutableStateOf("") }
                var noteBody by remember { mutableStateOf("") }
                var noteTag by remember { mutableStateOf("Execution") }
                val todayStr = remember(zoneId) { LocalDate.now(zoneId).toString() }

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Add Trading Journal Note", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                                OutlinedTextField(
                                    value = noteTitle,
                                    onValueChange = { noteTitle = it },
                                    label = { Text("Headline / Session") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = noteBody,
                                    onValueChange = { noteBody = it },
                                    label = { Text("Execution notes, Fib reaction, discipline…") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Execution", "Gap Review", "Zone B/C", "BE Rule").forEach { t ->
                                        SelectablePill(t, noteTag == t, { noteTag = t })
                                    }
                                }
                                Button(
                                    onClick = {
                                        onAddNote(todayStr, noteTitle, noteBody, noteTag)
                                        noteTitle = ""
                                        noteBody = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                                    modifier = Modifier.fillMaxWidth().testTag("journal_save_note")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save Journal Note", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    items(state.journalNotes, key = { it.id }) { n ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(n.title, style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                        Text("${n.dateKey} • ${n.tag}", fontFamily = MonoFont, fontSize = 10.sp, color = lab.accentCyan)
                                    }
                                    IconButton(onClick = { onDeleteNote(n.id) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete note", tint = lab.bearish, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (n.body.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
