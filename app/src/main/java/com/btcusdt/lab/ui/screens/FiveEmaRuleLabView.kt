package com.btcusdt.lab.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.engine.FiveEmaEngine
import com.btcusdt.lab.engine.FiveEmaRuleLabEngine
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiveEmaRuleLabTab(
    state: LabUiState,
    onSelectSymbol: (MarketSymbol) -> Unit,
    onUpdateExpiry: (Int) -> Unit,
    onRunRuleLab: () -> Unit,
    onRunRuleLabAll: () -> Unit = {},
    onCancelRun: () -> Unit,
    onSelectRow: (String) -> Unit,
    onSelectVerdictGoal: (FiveEmaRuleLabEngine.VerdictGoal) -> Unit = {},
    onSelectLeaderboardEntry: (FiveEmaRuleLabEngine.AssetLeaderboardEntry) -> Unit = {},
    onApplyRowToConfig: (FiveEmaRuleLabEngine.RuleLabRow) -> Unit,
    onOpenChatWithQuestion: (String) -> Unit
) {
    val lab = LocalLabColors.current
    val report = state.ruleLabReport
    val verdict = state.ruleLabFinalVerdict
    val detail = report?.detailFor(state.ruleLabSelectedKey)
    val sym = state.fiveEmaSymbol
    val spread = FiveEmaEngine.defaultSpreadFor(sym)
    val riskUsd = state.fiveEmaConfig.riskPerTrade

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = LabSpacing.contentMaxWidth),
        contentPadding = PaddingValues(LabSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(LabSpacing.md)
    ) {
        // Pure Rules Header & Controls
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pure 5-EMA Rule Lab", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan, fontWeight = FontWeight.SemiBold)
                    val singleRunCount = FiveEmaRuleLabEngine.DEFAULT_TF_PAIRS.size * FiveEmaRuleLabEngine.DEFAULT_RRS.size
                    val allRunCount = FiveEmaRuleLabEngine.ALL_ASSETS.size * FiveEmaRuleLabEngine.ALL_EXPIRIES.size * singleRunCount
                    Text(
                        "Short: 5m & 15m (5 EMA) • Long: 30m & 60m (5 EMA) • RR 0.5R–8R (incl. sub-1R) • No filters • Weekdays • 1M SL/TP • Spread (${spread} pts)",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(MarketSymbol.BTCUSDT to "BTC", MarketSymbol.XAUUSD to "XAU", MarketSymbol.NAS100 to "NAS100").forEach { (s, lbl) ->
                            SelectablePill(
                                label = lbl,
                                selected = sym == s,
                                onClick = { onSelectSymbol(s) },
                                accentColor = lab.accentCyan
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Expiry bars:", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        listOf(1, 2, 3, 5).forEach { exp ->
                            SelectablePill(
                                label = "${exp}b",
                                selected = state.ruleLabPendingExpiry == exp,
                                onClick = { onUpdateExpiry(exp) },
                                accentColor = lab.tokyoPurple
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text("Risk $${"%.0f".format(riskUsd)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary)
                    }
                    if (state.isRunningRuleLab) {
                        LinearProgressIndicator(progress = { state.ruleLabProgress }, modifier = Modifier.fillMaxWidth())
                        Text(state.ruleLabStatus, fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        Button(
                            onClick = onCancelRun,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.bearish),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop Run")
                        }
                    } else {
                        Button(
                            onClick = onRunRuleLab,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.panelBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run ${sym.symbol} Exp ${state.ruleLabPendingExpiry}b ($singleRunCount runs • 1M)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = onRunRuleLabAll,
                            colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = lab.panelBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run ALL Assets × Expiries ($allRunCount runs • Verdict)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                        if (state.ruleLabStatus.isNotBlank()) {
                            Text(state.ruleLabStatus, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                        }
                    }
                }
            }
        }

        if (report == null || detail == null) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("What this run answers", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                        Text("1. Best hours & session (IST) with WR, losses & max losing streak", fontSize = 12.sp, color = lab.textSecondary)
                        Text("2. Optimal trades/day cap (1, 2, 3, 4, 5, 6, 8, Unlimited)", fontSize = 12.sp, color = lab.textSecondary)
                        Text("3. Back-to-back daily losses before stopping (1L–5L)", fontSize = 12.sp, color = lab.textSecondary)
                        Text("4. After Trade #1 wins (5R): stop for the day vs keep trading", fontSize = 12.sp, color = lab.textSecondary)
                        Text("5. Best RR (1.5R to 8R) across 5/30, 5/60, 15/30, 15/60", fontSize = 12.sp, color = lab.textSecondary)
                        Text("6. Exact streak math & histogram (why 1:5 loops into 6+ losses)", fontSize = 12.sp, color = lab.textSecondary)
                        Text("7. Hard rules to never break + Gemini AI Coach grounded in your stats", fontSize = 12.sp, color = lab.textSecondary)
                    }
                }
            }
            return@LazyColumn
        }

        val r = detail.row

        if (verdict != null) {
            item {
                val w = verdict.winner
                val wd = verdict.winnerDetail
                val badgeColor = when {
                    verdict.fundedCheckLabel.startsWith("SAFE") -> lab.bullish
                    verdict.fundedCheckLabel.startsWith("CAUTION") -> lab.warningAmber
                    else -> lab.bearish
                }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.75f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("FINAL VERDICT • ${verdict.goal.label.uppercase()}", style = MaterialTheme.typography.titleSmall, color = badgeColor, fontWeight = FontWeight.Bold)
                            Text("${verdict.totalRunsCompleted} runs • ${verdict.totalTradesAcrossAllRuns} trd", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                        }
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FiveEmaRuleLabEngine.VerdictGoal.entries.forEach { g ->
                                SelectablePill(
                                    label = g.label,
                                    selected = state.ruleLabVerdictGoal == g,
                                    onClick = { onSelectVerdictGoal(g) },
                                    accentColor = if (g == FiveEmaRuleLabEngine.VerdictGoal.FUNDED_SAFE) lab.bullish else lab.accentCyan
                                )
                            }
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Funded Check ($5K / 10% DD): ${verdict.fundedCheckLabel}",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                        Text(verdict.goal.desc, fontSize = 10.sp, color = lab.textSecondary)
                        HorizontalDivider(color = lab.subtleBorder)
                        VerdictRow("Ticker to Pick", "${w.symbol.symbol} (spread ${w.spreadPoints} pts)")
                        VerdictRow("Setup & Expiry", "EMA5 • ${w.shortTf}m S / ${w.buyTf}m L • Exp ${w.expiry}b")
                        VerdictRow("Day Start / End (IST)", verdict.dayStartEndSlots)
                        VerdictRow("Best Session (IST)", verdict.bestSessionLabel)
                        VerdictRow("Best RR to Aim For", "1:${w.rr} (PF ${"%.2f".format(w.pf)} • Val ${"%.2f".format(w.valPf)} / Hold ${"%.2f".format(w.holdoutPf)})")
                        VerdictRow("Expected WR", "${"%.1f".format(w.winRate)}% (breakeven ${"%.1f".format(wd.theoreticalBreakevenWr)}%)")
                        VerdictRow("Losing / Winning Streak", "Max ${w.maxLossStreak}L / ${w.maxWinStreak}W (${wd.row.streaks6Plus}× 6+L, ${"%.1f".format(wd.probSixLossStreakPct)}%)")
                        VerdictRow("Total Trades (Winner)", "${w.trades} (${w.wins}W / ${w.losses}L)")
                        VerdictRow("Net P&L / Max DD", "${fmtUsdSigned(w.netPnl)} / ${fmtUsdSigned(-w.maxDd)} (RF ${"%.2f".format(wd.recoveryFactor)})")
                        VerdictRow("Good Trades / Day", verdict.goodTradesPerDay)
                        VerdictRow("Back-to-Back Loss Stop", verdict.stopAfterConsecLosses)
                        VerdictRow("1st Trade Win Rule", verdict.firstWinRule)
                        VerdictRow("Best Days of Week", verdict.bestDaysLabel)
                        VerdictRow("Avoid Days", verdict.avoidDaysLabel)
                        VerdictRow("Other Key Stats", "Exp ${"%+.2f".format(w.expectancyR)}R • Green ${"%.0f".format(wd.greenDayPct)}% • ${"%.0f".format(wd.avgTradesPerMonth)} trd/mo • Buf ${fmtUsdSigned(wd.minAccountBufferUsd)}")
                        HorizontalDivider(color = lab.subtleBorder)
                        Text("Top 10 Across All Assets × Expiries (tap to inspect)", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                        verdict.leaderboard.take(10).forEachIndexed { i, e ->
                            val isSel = e.symbol == report.symbol && e.expiry == report.pendingExpiry && "${e.shortTf}/${e.buyTf}@${e.rr}" == r.key
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSel) lab.bullish.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(6.dp))
                                    .clickable { onSelectLeaderboardEntry(e) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#${i + 1} ${e.symbol.symbol.take(3)} e${e.expiry} ${e.shortTf}/${e.buyTf} ${e.rr}R", fontFamily = MonoFont, fontSize = 10.sp, color = if (isSel) lab.bullish else lab.textPrimary, modifier = Modifier.weight(1.55f))
                                Text("%.2f".format(e.pf), fontFamily = MonoFont, fontSize = 10.sp, color = if (e.pf >= 1.0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.5f))
                                Text("${"%.0f".format(e.winRate)}%", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.5f))
                                Text(fmtUsdSigned(e.netPnl), fontFamily = MonoFont, fontSize = 10.sp, color = if (e.netPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.8f))
                                Text("${e.maxLossStreak}L", fontFamily = MonoFont, fontSize = 10.sp, color = lab.warningAmber, modifier = Modifier.weight(0.45f))
                            }
                        }
                    }
                }
            }
        }

        // Summary + Why 1:5 Loops into 6+ Back-to-Back Losses
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, if (r.netPnl >= 0) lab.bullish.copy(alpha = 0.55f) else lab.bearish.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${report.symbol.symbol} • ${r.shortTf}m S / ${r.buyTf}m L @ 1:${r.rr}",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text("${report.dateRangeLabel} • Spread ${report.spreadPoints}", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary)
                        }
                        Text(
                            fmtUsdSigned(r.netPnl),
                            fontFamily = MonoFont,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (r.netPnl >= 0) lab.bullish else lab.bearish
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniMetric("PF", String.format(Locale.US, "%.2f", r.pf), lab.accentCyan)
                        MiniMetric("Val/Hold", "${"%.2f".format(r.valPf)}/${"%.2f".format(r.holdoutPf)}", lab.textPrimary)
                        MiniMetric("WR", "${"%.1f".format(r.winRate)}%", if (r.winRate > detail.theoreticalBreakevenWr) lab.bullish else lab.bearish)
                        MiniMetric("DD", fmtUsdSigned(-r.maxDd), lab.bearish)
                        MiniMetric("Max Strk", "${r.maxLossStreak}L", lab.warningAmber)
                    }
                    Surface(
                        color = lab.warningAmber.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "1:${r.rr} streak math: Breakeven WR = ${"%.1f".format(detail.theoreticalBreakevenWr)}% (actual ${"%.1f".format(r.winRate)}%). " +
                                "Chance of 6+ back-to-back losses = ${"%.1f".format(detail.probSixLossStreakPct)}%. " +
                                "Found ${r.streaks6Plus} streaks of 6+ (${r.streaks8Plus} of 8+), expected worst ~${detail.expectedMaxStreak}L.",
                            fontSize = 11.sp,
                            color = lab.textPrimary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onApplyRowToConfig(r) }, modifier = Modifier.weight(1f)) {
                            Text("Apply to 5 EMA Setup", fontSize = 11.sp)
                        }
                        Button(
                            onClick = { onOpenChatWithQuestion("How do I stop the loop of 1:${r.rr} wins followed by 6 back-to-back losses using this backtest?") },
                            colors = ButtonDefaults.buttonColors(containerColor = lab.tokyoPurple),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ask AI Coach", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // #5 Ideal RR Matrix (Tap any row to inspect all 8 answers for that TF+RR)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#5 TF × RR Matrix (tap row to inspect)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                        Text("TF / RR", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(1.35f))
                        Text("PF", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.6f))
                        Text("WR", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.65f))
                        Text("Net", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.9f))
                        Text("Strk", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.55f))
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    report.matrixRows.take(12).forEach { row ->
                        val selected = row.key == r.key
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) lab.accentCyan.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onSelectRow(row.key) }
                                .padding(vertical = 5.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${row.shortTf}/${row.buyTf}m ${row.rr}R",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) lab.accentCyan else lab.textPrimary,
                                modifier = Modifier.weight(1.35f)
                            )
                            Text(String.format(Locale.US, "%.2f", row.pf), fontFamily = MonoFont, fontSize = 11.sp, color = if (row.pf >= 1.0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.6f))
                            Text("${"%.0f".format(row.winRate)}%", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary, modifier = Modifier.weight(0.65f))
                            Text(fmtUsdSigned(row.netPnl), fontFamily = MonoFont, fontSize = 11.sp, color = if (row.netPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.9f))
                            Text("${row.maxLossStreak}L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber, modifier = Modifier.weight(0.55f))
                        }
                    }
                }
            }
        }

        // #4 After 1st-Trade Win (5R)
        item {
            val f = detail.firstWinStat
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, (if (f.verdict == "STOP") lab.warningAmber else lab.bullish).copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("#4 After 1st Trade Wins", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                        Surface(
                            color = (if (f.verdict == "STOP") lab.warningAmber else lab.bullish).copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                "VERDICT: ${f.verdict}",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (f.verdict == "STOP") lab.warningAmber else lab.bullish,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniMetric("Win Days", "${f.firstWinDays}", lab.textPrimary)
                        MiniMetric("Stop P&L", fmtUsdSigned(f.stopAfterWinPnl), lab.bullish)
                        MiniMetric("Keep P&L", fmtUsdSigned(f.continueAfterWinPnl), if (f.continueAfterWinPnl >= f.stopAfterWinPnl) lab.bullish else lab.warningAmber)
                        MiniMetric("Giveback", "${"%.0f".format(f.givebackPct)}%", lab.bearish)
                    }
                    Text(f.explanation, fontSize = 11.sp, color = lab.textSecondary)
                }
            }
        }

        // #2 Trades per Day Cap & #3 Consecutive Losses Stop
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#2 Optimal Trades per Day", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    val bestCap = detail.dailyCapStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }?.cap
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Cap", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.75f))
                        Text("PF", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.6f))
                        Text("Net", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.9f))
                        Text("DD", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.8f))
                        Text("Strk", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.weight(0.55f))
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    detail.dailyCapStats.forEach { c ->
                        val isBest = c.cap == bestCap
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text((if (c.cap == 0) "All" else "${c.cap}/d") + if (isBest) " ★" else "", fontFamily = MonoFont, fontSize = 11.sp, color = if (isBest) lab.bullish else lab.textPrimary, modifier = Modifier.weight(0.75f))
                            Text("%.2f".format(c.pf), fontFamily = MonoFont, fontSize = 11.sp, color = if (c.pf >= 1.0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.6f))
                            Text(fmtUsdSigned(c.netPnl), fontFamily = MonoFont, fontSize = 11.sp, color = if (c.netPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.9f))
                            Text(fmtUsdSigned(-c.maxDd), fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(0.8f))
                            Text("${c.maxLossStreak}L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber, modifier = Modifier.weight(0.55f))
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = lab.subtleBorder)
                    Spacer(Modifier.height(4.dp))
                    Text("#3 Stop After Back-to-Back Losses / Day", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    val bestLs = detail.lossStopStats.filter { it.trades >= 20 }.maxByOrNull { it.pf }?.stopAfterLosses
                    detail.lossStopStats.forEach { l ->
                        val isBest = l.stopAfterLosses == bestLs
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text((if (l.stopAfterLosses == 0) "All" else "${l.stopAfterLosses}L") + if (isBest) " ★" else "", fontFamily = MonoFont, fontSize = 11.sp, color = if (isBest) lab.bullish else lab.textPrimary, modifier = Modifier.weight(0.75f))
                            Text("%.2f".format(l.pf), fontFamily = MonoFont, fontSize = 11.sp, color = if (l.pf >= 1.0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.6f))
                            Text(fmtUsdSigned(l.netPnl), fontFamily = MonoFont, fontSize = 11.sp, color = if (l.netPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.9f))
                            Text(fmtUsdSigned(-l.maxDd), fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(0.8f))
                            Text("${l.maxLossStreak}L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber, modifier = Modifier.weight(0.55f))
                        }
                    }
                }
            }
        }

        // #1 Best Sessions & Hours (IST)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#1 Best Sessions, Slots & Days (IST)", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    Text(
                        "Recommended Slots: ${detail.recommendedSlots.slotsLabel} (PF ${"%.2f".format(detail.recommendedSlots.pf)}, WR ${"%.1f".format(detail.recommendedSlots.winRate)}%, ${fmtUsdSigned(detail.recommendedSlots.netPnl)})",
                        fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish
                    )
                    detail.sessionStats.forEach { s ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text("${s.name} (${s.hoursLabel})", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary, modifier = Modifier.weight(1.45f))
                            Text("%.2f".format(s.pf), fontFamily = MonoFont, fontSize = 11.sp, color = if (s.pf >= 1.0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.55f))
                            Text("${"%.0f".format(s.winRate)}%", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary, modifier = Modifier.weight(0.55f))
                            Text(fmtUsdSigned(s.netPnl), fontFamily = MonoFont, fontSize = 11.sp, color = if (s.netPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(0.85f))
                            Text("${s.maxLossStreak}L", fontFamily = MonoFont, fontSize = 10.sp, color = lab.warningAmber, modifier = Modifier.weight(0.45f))
                        }
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    val rankedHours = detail.hourStats.filter { it.trades >= 10 }.sortedByDescending { it.pf }
                    val topHrs = rankedHours.take(5)
                    val botHrs = rankedHours.takeLast(5).reversed()
                    Text("Best Hours (IST):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bullish)
                    topHrs.forEach { h ->
                        Text(
                            "• %02d:00  PF %.2f  WR %.1f%%  %s  (%d trd, max %dL)".format(Locale.US, h.hourIst, h.pf, h.winRate, fmtUsdSigned(h.netPnl), h.trades, h.maxLossStreak),
                            fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("Best Days of Week (IST):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                    detail.weekdayStats.forEach { wd ->
                        Text(
                            "• ${wd.dayName}  PF %.2f  WR %.1f%%  %s  (%d trd, max %dL)".format(Locale.US, wd.pf, wd.winRate, fmtUsdSigned(wd.netPnl), wd.trades, wd.maxLossStreak),
                            fontFamily = MonoFont, fontSize = 10.sp, color = if (wd.pf >= 1.0) lab.bullish else lab.textSecondary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("Worst Hours (Avoid):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.bearish)
                    botHrs.forEach { h ->
                        Text(
                            "• %02d:00  PF %.2f  WR %.1f%%  %s  (%d trd, max %dL)".format(Locale.US, h.hourIst, h.pf, h.winRate, fmtUsdSigned(h.netPnl), h.trades, h.maxLossStreak),
                            fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary
                        )
                    }
                }
            }
        }

        // Streak Histogram
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Losing Streak Distribution", style = MaterialTheme.typography.titleSmall, color = lab.accentCyan)
                    val maxCnt = (detail.streakHistogram.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
                    detail.streakHistogram.forEach { b ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${b.label}L", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textSecondary, modifier = Modifier.width(34.dp))
                            Box(modifier = Modifier.weight(1f).height(10.dp).background(lab.subtleBorder, RoundedCornerShape(4.dp))) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((b.count.toFloat() / maxCnt).coerceIn(0f, 1f))
                                        .height(10.dp)
                                        .background(if (b.label.startsWith("6") || b.label.startsWith("8") || b.label.startsWith("10")) lab.bearish else lab.warningAmber, RoundedCornerShape(4.dp))
                                )
                            }
                            Text("${b.count}x", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textPrimary, modifier = Modifier.width(38.dp).padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        // #8 Never-Break Rules
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#8 Rules Never to Break", style = MaterialTheme.typography.titleSmall, color = lab.tokyoPurple)
                    detail.hardRules.forEachIndexed { i, rule ->
                        Text("${i + 1}. $rule", fontSize = 11.sp, color = lab.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun FiveEmaAiCoachTab(
    state: LabUiState,
    onAskQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onJumpToRuleLab: () -> Unit
) {
    val lab = LocalLabColors.current
    val report = state.ruleLabReport
    val listState = rememberLazyListState()
    var input by rememberSaveable { mutableStateOf("") }
    val messages = state.ruleLabChatMessages

    LaunchedEffect(messages.size, state.isRuleLabChatBusy) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val starterChips = remember {
        listOf(
            "Final verdict: which ticker & all rules?",
            "Day start/end slots & best hours?",
            "Best days of the week?",
            "How many trades per day is best?",
            "After how many back-to-back losses should I stop?",
            "After a 1st-trade 5R win, stop or continue?",
            "What is the most ideal RR for me?",
            "Why do I keep hitting 6 losses in a row?",
            "Rules I should never break?"
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (report == null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(32.dp))
                        Text("Run Rule Lab First", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                        Text("The AI Coach learns directly from your completed 5-EMA matrix backtest stats so every answer uses exact numbers.", fontSize = 12.sp, color = lab.textSecondary)
                        Button(onClick = onJumpToRuleLab, colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.panelBg)) {
                            Text("Open Rule Lab", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            return@Column
        }

        // Context status strip
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sel = report.detailFor(state.ruleLabSelectedKey)?.row
            Text(
                "Grounded: ${report.symbol.symbol} ${sel?.let { "${it.shortTf}/${it.buyTf}m @ ${it.rr}R" } ?: ""} (${report.matrixRows.size} runs)",
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = lab.accentCyan
            )
            IconButton(onClick = onClearChat, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear chat", tint = lab.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        // Starter question chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            starterChips.forEach { q ->
                SelectablePill(
                    label = q,
                    selected = false,
                    onClick = { if (!state.isRuleLabChatBusy) onAskQuestion(q) },
                    accentColor = lab.tokyoPurple
                )
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Text(
                        "Ask anything about your 5-EMA backtest results, streaks, sessions, RR, or discipline rules. Uses Gemini 2.5 Flash via your Mac bridge (with instant local stats fallback if offline).",
                        fontSize = 12.sp,
                        color = lab.textSecondary
                    )
                }
            }
            items(messages, key = { it.id }) { m ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (m.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (m.isUser) lab.accentCyan.copy(alpha = 0.18f) else lab.panelElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (m.isUser) lab.accentCyan.copy(alpha = 0.45f) else lab.subtleBorder),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(m.text, fontSize = 12.sp, color = lab.textPrimary)
                            if (!m.isUser && m.provider.isNotBlank()) {
                                Text(m.provider, fontFamily = MonoFont, fontSize = 9.sp, color = lab.textSecondary)
                            }
                        }
                    }
                }
            }
            if (state.isRuleLabChatBusy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = lab.accentCyan)
                        Text("Analyzing your backtest stats...", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                    }
                }
            }
        }

        HorizontalDivider(color = lab.subtleBorder)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask about your stats...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val q = input.trim()
                    if (q.isNotEmpty() && !state.isRuleLabChatBusy) {
                        input = ""
                        onAskQuestion(q)
                    }
                },
                enabled = input.isNotBlank() && !state.isRuleLabChatBusy
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = lab.accentCyan)
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontFamily = MonoFont, fontSize = 9.sp, color = LocalLabColors.current.textSecondary)
        Text(value, fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun VerdictRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 10.sp, color = LocalLabColors.current.textSecondary, modifier = Modifier.weight(0.42f))
        Text(value, fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = LocalLabColors.current.textPrimary, modifier = Modifier.weight(0.58f))
    }
}

private fun fmtUsdSigned(v: Double): String = "${if (v >= 0) "+" else "-"}$${String.format(Locale.US, "%.0f", abs(v))}"
