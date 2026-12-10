package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.JournalBucketStat
import com.btcusdt.lab.engine.Mt5JournalEngine
import com.btcusdt.lab.engine.Mt5JournalStats
import com.btcusdt.lab.engine.Mt5JournalTrade
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.JournalNote
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.EquityDrawdownChart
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
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun JournalScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onToggleTimezone: () -> Unit,
    onFocusTrade: (AccountedPosition) -> Unit,
    onAddNote: (String, String, String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onExportCsv: () -> Unit,
    onSyncMt5Now: () -> Unit = {}
) {
    val lab = LocalLabColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Calendar", "Analytics", "Trades & Notes")

    val deals = state.mt5Snapshot.deals
    val acctBalance = state.mt5Snapshot.account?.balance ?: 5000.0
    val trades = remember(deals) { Mt5JournalEngine.buildTrades(deals) }
    val stats = remember(trades, acctBalance) { Mt5JournalEngine.computeStats(trades, acctBalance) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "MT5 Trading Journal",
                        style = MaterialTheme.typography.titleMedium,
                        color = lab.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${trades.size} MT5 trades • ${deals.size} deals • Bal $${"%.2f".format(acctBalance)}",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = lab.accentCyan
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = lab.bullish.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, lab.bullish.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clickable { onSyncMt5Now() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync MT5", tint = lab.bullish, modifier = Modifier.size(14.dp))
                        Text("Sync MT5", fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = lab.bullish)
                    }
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = lab.panelBg,
            contentColor = lab.accentCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = lab.accentCyan
                )
            }
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            title,
                            fontSize = 11.5.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) lab.accentCyan else lab.textSecondary,
                            maxLines = 1
                        )
                    }
                )
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        if (trades.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("No closed MT5 trades synced yet", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                    Text(
                        "Tap Sync MT5 above to pull your MT5 deal history and build your 55+ metric TradeZella journal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lab.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onSyncMt5Now,
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg)
                    ) {
                        Text("Sync MT5 Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            when (selectedTab) {
                0 -> JournalOverviewTab(stats)
                1 -> JournalCalendarTab(trades)
                2 -> JournalAnalyticsTab(stats)
                else -> JournalTradesAndNotesTab(
                    trades = trades,
                    notes = state.journalNotes,
                    onAddNote = onAddNote,
                    onDeleteNote = onDeleteNote
                )
            }
        }
    }
}

private fun fmtHold(min: Double): String {
    if (min < 1.0) return "${(min * 60).toInt()}s"
    if (min < 60.0) return "${"%.1f".format(min)}m"
    val h = (min / 60.0).toInt()
    val m = (min % 60.0).toInt()
    return "${h}h ${m}m"
}

@Composable
private fun JournalOverviewTab(stats: Mt5JournalStats) {
    val lab = LocalLabColors.current
    val zellaCol = when {
        stats.zellaScore >= 75.0 -> lab.bullish
        stats.zellaScore >= 50.0 -> lab.warningAmber
        else -> lab.bearish
    }
    val zellaGrade = when {
        stats.zellaScore >= 80.0 -> "A+"
        stats.zellaScore >= 70.0 -> "A"
        stats.zellaScore >= 55.0 -> "B"
        else -> "C"
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Zella Score Hero Card
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, zellaCol.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ZELLA SCORE", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textMuted)
                            Text(
                                "${"%.1f".format(stats.zellaScore)} / 100  (Grade $zellaGrade)",
                                fontFamily = MonoFont,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = zellaCol
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = zellaCol.copy(alpha = 0.16f)
                        ) {
                            Text(
                                "${stats.wins}W • ${stats.losses}L",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = zellaCol,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (stats.zellaScore / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = zellaCol,
                        trackColor = lab.panelBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        "Best Symbol: ${stats.bestSymbol} • Best Session: ${stats.bestSession} • Best Day: ${stats.bestWeekday}",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = lab.accentCyan
                    )
                }
            }
        }

        // 2. 6-KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard("NET P&L", fmtUsd(stats.netPnl), "Gross ${fmtUsd(stats.grossProfit - stats.grossLoss)}", if (stats.netPnl >= 0) lab.bullish else lab.bearish, Modifier.weight(1f))
                    KpiCard("WIN RATE", fmtPct(stats.winRate), "${stats.wins}W / ${stats.losses}L", if (stats.winRate >= 45.0) lab.bullish else lab.warningAmber, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard("PROFIT FACTOR", fmtRatio(stats.profitFactor), "Payoff ${fmtRatio(stats.payoffRatio)}x", if (stats.profitFactor >= 1.2) lab.bullish else lab.warningAmber, Modifier.weight(1f))
                    KpiCard("EXPECTANCY", fmtUsd(stats.expectancyPerTrade), "${fmtUsd(stats.expectancyPerDay)}/day", if (stats.expectancyPerTrade >= 0) lab.bullish else lab.bearish, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard("MAX DRAWDOWN", fmtUsd(-stats.maxDrawdownUsd), "${fmtPct(stats.maxDrawdownPct)} peak", lab.bearish, Modifier.weight(1f))
                    KpiCard("TRADING DAYS", fmtInt(stats.tradingDays), "Day WR ${fmtPct(stats.dayWinRate)}", lab.accentCyan, Modifier.weight(1f))
                }
            }
        }

        // 3. Equity & Drawdown Curve
        item {
            EquityDrawdownChart(points = stats.equityCurve, showBrokerOverlay = false)
        }

        // 4. Daily Net P&L Bar Chart
        if (stats.dailyPnl.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Daily Net P&L (${stats.dailyPnl.size} days)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        val maxAbs = stats.dailyPnl.maxOf { abs(it.second) }.coerceAtLeast(1.0)
                        val bullCol = lab.bullish
                        val bearCol = lab.bearish
                        val gridCol = lab.gridLine
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val midY = h * 0.5f
                            drawLine(gridCol, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.2f)
                            val n = stats.dailyPnl.size.coerceAtLeast(1)
                            val slot = w / n
                            val barW = (slot * 0.68f).coerceAtLeast(3f)
                            stats.dailyPnl.forEachIndexed { idx, (_, pnl) ->
                                val ratio = (abs(pnl) / maxAbs).toFloat().coerceIn(0f, 1f)
                                val barH = (ratio * (h * 0.44f)).coerceAtLeast(2f)
                                val x = idx * slot + (slot - barW) * 0.5f
                                val top = if (pnl >= 0) midY - barH else midY
                                drawRect(
                                    color = if (pnl >= 0) bullCol else bearCol,
                                    topLeft = Offset(x, top),
                                    size = Size(barW, barH)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. All 55+ TradeZella Metrics in Clean Categorized Cards
        item {
            StatSectionCard("Core & Risk-Adjusted Ratios (14)") {
                MetricKeyValueRow("Net P&L", fmtUsd(stats.netPnl), if (stats.netPnl >= 0) lab.bullish else lab.bearish)
                MetricKeyValueRow("Gross Profit", fmtUsd(stats.grossProfit), lab.bullish)
                MetricKeyValueRow("Gross Loss", fmtUsd(-stats.grossLoss), lab.bearish)
                MetricKeyValueRow("Profit Factor", fmtRatio(stats.profitFactor))
                MetricKeyValueRow("Win / Loss / BE Rate", "${fmtPct(stats.winRate)} / ${fmtPct(stats.lossRate)} / ${fmtPct(stats.beRate)}")
                MetricKeyValueRow("Expectancy / Trade", fmtUsd(stats.expectancyPerTrade))
                MetricKeyValueRow("Expectancy / Day", fmtUsd(stats.expectancyPerDay))
                MetricKeyValueRow("Zella Score", "${"%.1f".format(stats.zellaScore)} / 100", zellaCol)
                MetricKeyValueRow("Sharpe Ratio", fmtRatio(stats.sharpeRatio))
                MetricKeyValueRow("Sortino Ratio", fmtRatio(stats.sortinoRatio))
                MetricKeyValueRow("Calmar Ratio", fmtRatio(stats.calmarRatio))
                MetricKeyValueRow("Recovery Factor", fmtRatio(stats.recoveryFactor))
                MetricKeyValueRow("Kelly Criterion", fmtPct(stats.kellyPct))
                MetricKeyValueRow("SQN (System Quality)", fmtRatio(stats.sqn))
            }
        }

        item {
            StatSectionCard("Averages, Extremes & Costs (11)") {
                MetricKeyValueRow("Payoff Ratio (Avg W/L)", fmtRatio(stats.payoffRatio))
                MetricKeyValueRow("Average Win", fmtUsd(stats.avgWin), lab.bullish)
                MetricKeyValueRow("Average Loss", fmtUsd(-stats.avgLoss), lab.bearish)
                MetricKeyValueRow("Largest Win", fmtUsd(stats.largestWin), lab.bullish)
                MetricKeyValueRow("Largest Loss", fmtUsd(stats.largestLoss), lab.bearish)
                MetricKeyValueRow("Median Trade P&L", fmtUsd(stats.medianPnl))
                MetricKeyValueRow("P&L Std Deviation", fmtUsd(stats.stdDevPnl))
                MetricKeyValueRow("Total Volume", "${"%.2f".format(stats.totalVolume)} lots")
                MetricKeyValueRow("Average Volume", "${"%.2f".format(stats.avgVolume)} lots")
                MetricKeyValueRow("Total Commissions", fmtUsd(stats.totalCommission), lab.bearish)
                MetricKeyValueRow("Total Swaps", fmtUsd(stats.totalSwap))
            }
        }

        item {
            StatSectionCard("Drawdown, Streaks & Consistency (14)") {
                MetricKeyValueRow("Max Drawdown ($)", fmtUsd(-stats.maxDrawdownUsd), lab.bearish)
                MetricKeyValueRow("Max Drawdown (%)", fmtPct(stats.maxDrawdownPct), lab.bearish)
                MetricKeyValueRow("Average Drawdown", fmtUsd(-stats.avgDrawdownUsd))
                MetricKeyValueRow("Longest DD (Trades)", "${stats.longestDdTrades}")
                MetricKeyValueRow("Underwater Trades", "${stats.underwaterTrades}")
                MetricKeyValueRow("Current Streak", if (stats.currentStreak >= 0) "+${stats.currentStreak}W" else "${stats.currentStreak}L")
                MetricKeyValueRow("Max Win Streak", "${stats.maxWinStreak}", lab.bullish)
                MetricKeyValueRow("Max Loss Streak", "${stats.maxLossStreak}", lab.bearish)
                MetricKeyValueRow("Trading Days", "${stats.tradingDays} (${stats.winningDays}W / ${stats.losingDays}L)")
                MetricKeyValueRow("Day Win Rate", fmtPct(stats.dayWinRate))
                MetricKeyValueRow("Best Day", fmtUsd(stats.bestDayUsd), lab.bullish)
                MetricKeyValueRow("Worst Day", fmtUsd(stats.worstDayUsd), lab.bearish)
                MetricKeyValueRow("Average Daily P&L", fmtUsd(stats.avgDailyPnl))
                MetricKeyValueRow("Best-Day % of Profit", fmtPct(stats.consistencyBestDayPct))
            }
        }

        item {
            StatSectionCard("Duration, Direction & Execution (12)") {
                MetricKeyValueRow("Avg Hold Time", fmtHold(stats.avgHoldMin))
                MetricKeyValueRow("Avg Win Hold Time", fmtHold(stats.avgWinHoldMin), lab.bullish)
                MetricKeyValueRow("Avg Loss Hold Time", fmtHold(stats.avgLossHoldMin), lab.bearish)
                MetricKeyValueRow("Shortest / Longest Hold", "${fmtHold(stats.shortestHoldMin)} / ${fmtHold(stats.longestHoldMin)}")
                MetricKeyValueRow("Trades / Day", "${"%.2f".format(stats.tradesPerDay)}")
                MetricKeyValueRow("Longs", "${stats.longTrades}T • ${fmtPct(stats.longWinRate)} WR • ${fmtUsd(stats.longNetPnl)}")
                MetricKeyValueRow("Shorts", "${stats.shortTrades}T • ${fmtPct(stats.shortWinRate)} WR • ${fmtUsd(stats.shortNetPnl)}")
                MetricKeyValueRow("Partial-Exit Trades", "${stats.partialExitTrades}")
                MetricKeyValueRow("Best Symbol", stats.bestSymbol, lab.accentCyan)
                MetricKeyValueRow("Best Session (IST)", stats.bestSession, lab.accentCyan)
                MetricKeyValueRow("Best Weekday", stats.bestWeekday, lab.accentCyan)
            }
        }
    }
}

@Composable
private fun StatSectionCard(title: String, content: @Composable () -> Unit) {
    val lab = LocalLabColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
            HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 4.dp))
            content()
        }
    }
}

@Composable
private fun JournalCalendarTab(trades: List<Mt5JournalTrade>) {
    val lab = LocalLabColors.current
    val months = remember(trades) {
        trades.map { YearMonth.from(it.dateIst) }.distinct().sorted()
    }
    var monthIdx by remember(months.size) { mutableIntStateOf((months.size - 1).coerceAtLeast(0)) }
    val curMonth = months.getOrNull(monthIdx) ?: YearMonth.now(ZoneId.of("Asia/Kolkata"))
    val dailyMap = remember(trades, curMonth) {
        trades.filter { YearMonth.from(it.dateIst) == curMonth }.groupBy { it.dateIst }
    }
    val monthNet = dailyMap.values.flatten().sumOf { it.netPnl }
    val monthTrades = dailyMap.values.sumOf { it.size }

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
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { if (monthIdx > 0) monthIdx-- }, enabled = monthIdx > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Prev", tint = lab.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${curMonth.month.name.take(3)} ${curMonth.year}", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                            Text(
                                "${fmtUsd(monthNet)} • $monthTrades trades",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = if (monthNet >= 0) lab.bullish else lab.bearish
                            )
                        }
                        IconButton(onClick = { if (monthIdx < months.lastIndex) monthIdx++ }, enabled = monthIdx < months.lastIndex) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = lab.textPrimary)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                            Text(d, fontFamily = MonoFont, fontSize = 10.sp, color = lab.textMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        }
                    }

                    val firstDay = curMonth.atDay(1)
                    val offset = (firstDay.dayOfWeek.value - 1).coerceIn(0, 6)
                    val totalDays = curMonth.lengthOfMonth()
                    val cells = offset + totalDays
                    val rows = (cells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..6) {
                                val dayNum = r * 7 + c - offset + 1
                                if (dayNum in 1..totalDays) {
                                    val date = curMonth.atDay(dayNum)
                                    val dayList = dailyMap[date].orEmpty()
                                    val dayPnl = dayList.sumOf { it.netPnl }
                                    val bg = when {
                                        dayList.isEmpty() -> lab.panelBg
                                        dayPnl >= 0 -> lab.bullish.copy(alpha = 0.20f)
                                        else -> lab.bearish.copy(alpha = 0.20f)
                                    }
                                    val fg = when {
                                        dayList.isEmpty() -> lab.textMuted
                                        dayPnl >= 0 -> lab.bullish
                                        else -> lab.bearish
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = bg,
                                        border = BorderStroke(1.dp, if (dayList.isEmpty()) lab.subtleBorder else fg.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f).aspectRatio(0.95f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(3.dp),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("$dayNum", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textSecondary)
                                            if (dayList.isNotEmpty()) {
                                                Text(
                                                    if (dayPnl >= 0) "+$${dayPnl.toInt()}" else "-$${abs(dayPnl).toInt()}",
                                                    fontFamily = MonoFont,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = fg,
                                                    maxLines = 1
                                                )
                                                Text("${dayList.size}T", fontFamily = MonoFont, fontSize = 7.5.sp, color = lab.textMuted)
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(0.95f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalAnalyticsTab(stats: Mt5JournalStats) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { BucketCard("Performance by Symbol", stats.bySymbol) }
        item { BucketCard("Performance by Session (IST)", stats.bySession) }
        item { BucketCard("Performance by Weekday", stats.byWeekday) }
        item { BucketCard("Performance by Hour (IST)", stats.byHourIst) }
    }
}

@Composable
private fun BucketCard(title: String, rows: List<JournalBucketStat>) {
    val lab = LocalLabColors.current
    val maxAbs = rows.maxOfOrNull { abs(it.netPnl) }?.coerceAtLeast(1.0) ?: 1.0
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
            if (rows.isEmpty()) {
                Text("No data", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
            } else {
                for (r in rows) {
                    val col = if (r.netPnl >= 0) lab.bullish else lab.bearish
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${r.label} (${r.trades}T • ${fmtPct(r.winRate, 0)} WR • PF ${fmtRatio(r.profitFactor)})", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary)
                            Text(fmtUsd(r.netPnl), fontFamily = MonoFont, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = col)
                        }
                        LinearProgressIndicator(
                            progress = { (abs(r.netPnl) / maxAbs).toFloat().coerceIn(0.03f, 1f) },
                            color = col,
                            trackColor = lab.panelBg,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalTradesAndNotesTab(
    trades: List<Mt5JournalTrade>,
    notes: List<JournalNote>,
    onAddNote: (String, String, String, String) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    val lab = LocalLabColors.current
    var symFilter by remember { mutableStateOf("ALL") }
    var sideFilter by remember { mutableStateOf("ALL") }
    var outcomeFilter by remember { mutableStateOf("ALL") }
    var setupTag by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    val symbols = remember(trades) { listOf("ALL") + trades.map { it.symbol }.distinct().sorted() }
    val filtered = remember(trades, symFilter, sideFilter, outcomeFilter) {
        trades.asReversed().filter { t ->
            (symFilter == "ALL" || t.symbol == symFilter) &&
                (sideFilter == "ALL" || t.side == sideFilter) &&
                (outcomeFilter == "ALL" || (outcomeFilter == "WIN" && t.netPnl > 0.01) || (outcomeFilter == "LOSS" && t.netPnl < -0.01))
        }
    }
    val fmt = remember { DateTimeFormatter.ofPattern("MMM dd HH:mm").withZone(ZoneId.of("Asia/Kolkata")) }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("Add Trade Note")
                    OutlinedTextField(
                        value = setupTag,
                        onValueChange = { setupTag = it },
                        label = { Text("Setup / Tag (e.g., Zone A, Mistake, FOMO)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Lesson / Execution Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (noteText.isNotBlank()) {
                                val todayKey = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
                                onAddNote(todayKey, setupTag.ifBlank { "MT5 Trade Note" }, noteText.trim(), setupTag.ifBlank { "General" })
                                setupTag = ""
                                noteText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Note", fontWeight = FontWeight.Bold)
                    }
                    if (notes.isNotEmpty()) {
                        HorizontalDivider(color = lab.subtleBorder)
                        for (n in notes.take(5)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("[${n.tag}] ${n.title}: ${n.body}", fontSize = 11.sp, color = lab.textPrimary)
                                }
                                IconButton(onClick = { onDeleteNote(n.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = lab.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                symbols.forEach { s ->
                    SelectablePill(label = s, selected = symFilter == s, onClick = { symFilter = s })
                }
                listOf("ALL", "BUY", "SELL").forEach { s ->
                    SelectablePill(label = if (s == "ALL") "All Sides" else s, selected = sideFilter == s, onClick = { sideFilter = s }, accentColor = lab.accentCyan)
                }
                listOf("ALL", "WIN", "LOSS").forEach { o ->
                    SelectablePill(label = if (o == "ALL") "All Outcomes" else o, selected = outcomeFilter == o, onClick = { outcomeFilter = o }, accentColor = if (o == "WIN") lab.bullish else lab.bearish)
                }
            }
        }

        items(filtered, key = { it.positionId }) { t ->
            val col = if (t.netPnl >= 0) lab.bullish else lab.bearish
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, col.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${t.symbol} ${t.side} • ${"%.2f".format(t.volume)} lots${if (t.exitCount > 1) " (${t.exitCount} exits)" else ""}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = lab.textPrimary
                        )
                        Text(fmtUsd(t.netPnl), fontFamily = MonoFont, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = col)
                    }
                    Text(
                        "Entry ${fmtPrice(t.entryPrice)} → Exit ${fmtPrice(t.exitPrice)} • Hold ${fmtHold(t.holdMinutes)}",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = lab.textSecondary
                    )
                    Text(
                        "${fmt.format(Instant.ofEpochMilli(t.exitMs))} IST • ${t.session} (${t.weekday}) • Comm ${fmtUsd(t.commission)}",
                        fontFamily = MonoFont,
                        fontSize = 9.5.sp,
                        color = lab.textMuted
                    )
                }
            }
        }
    }
}
