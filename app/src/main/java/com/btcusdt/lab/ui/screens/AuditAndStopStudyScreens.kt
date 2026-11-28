package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.fmtInt
import com.btcusdt.lab.ui.components.fmtPct
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtRatio
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

@Composable
fun AuditScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit
) {
    val lab = LocalLabColors.current
    var showCorrections by remember { mutableStateOf(false) }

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
                    Text("Strategy Audit & Provenance", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text("SHA-256 verification, broker reconciliation & 1m/1s coverage", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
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
                    text = "Independent PineTS execution audit. Results reconcile sum-of-legs to net profit within floating-point precision, but are NOT TradingView-verified."
                )
            }

            item {
                SectionHeader("Preserved Strategy Audit Records", "Fixed $100 risk (invalidated compounding runs excluded)")
            }

            items(state.preservedAudits) { rec ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rec.title, style = MaterialTheme.typography.titleSmall, color = lab.accentCyan, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.VerifiedUser, contentDescription = "Audited record", tint = lab.bullish, modifier = Modifier.size(16.dp))
                        }
                        Text(rec.presetId, fontFamily = MonoFont, fontSize = 10.5.sp, color = lab.textMuted)
                        Text("SHA-256: ${rec.scriptSha256}", fontFamily = MonoFont, fontSize = 9.5.sp, color = lab.textMuted)
                        HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 4.dp))
                        MetricKeyValueRow("Date Window", rec.dateRange)
                        MetricKeyValueRow("Reporting Net / Broker Net", "${fmtUsd(rec.reportedNet)} / ${fmtUsd(rec.brokerNet)}", lab.bullish)
                        MetricKeyValueRow("Closed Trades / PF / DD", "${fmtInt(rec.closedTrades)} • ${fmtRatio(rec.profitFactor)} • ${fmtUsd(rec.drawdown, false)}")
                        MetricKeyValueRow("Win Rate", "${fmtPct(rec.winRate)} (${rec.winRateConvention})")
                        MetricKeyValueRow("Reconciliation Diff", rec.reconciliationDiff, lab.bullish)
                        Spacer(Modifier.height(2.dp))
                        Text(rec.notes, style = MaterialTheme.typography.bodySmall, color = lab.textSecondary)
                    }
                }
            }

            state.provenance?.let { prov ->
                item {
                    SectionHeader("Archive & Intrabar Data Provenance", "${prov.exchange} ${prov.symbol} • No synthesized prices")
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MetricKeyValueRow("Archive Span", "${prov.startUtc.take(10)} → ${prov.endUtc.take(10)}")
                            MetricKeyValueRow("Reconciled 1m Candles", fmtInt(prov.totalMinutes), lab.bullish)
                            MetricKeyValueRow("Verified 1s Intrabar Days", "${fmtInt(prov.intrabarDays)} days (${fmtInt(prov.verifiedIntrabarMinutes)} mins)")
                            MetricKeyValueRow("Missing Minutes (Explicit Gap)", prov.gapDescription, lab.warningAmber)
                            prov.earlyCloses.forEachIndexed { idx, ec ->
                                MetricKeyValueRow("Early Close #${idx + 1}", ec, lab.warningAmber)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCorrections = !showCorrections }
                            .testTag("toggle_candle_corrections")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "${if (showCorrections) "▼" else "▶"} User-Approved Audited Candle Corrections (${prov.corrections.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.accentCyan
                            )
                            Text(
                                "Cross-verified against Binance daily aggTrades archives; originals preserved in .backups/.",
                                style = MaterialTheme.typography.bodySmall,
                                color = lab.textSecondary
                            )
                            AnimatedVisibility(visible = showCorrections) {
                                Column(
                                    modifier = Modifier.padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    prov.corrections.forEach { c ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = lab.panelBg,
                                            border = BorderStroke(1.dp, lab.subtleBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text("${c.utc}  (${c.ist})", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = lab.textPrimary)
                                                if (c.originalOhlc.size == 4 && c.correctedOhlc.size == 4) {
                                                    Text(
                                                        "Orig: ${c.originalOhlc.joinToString("/") { fmtPrice(it) }}",
                                                        fontFamily = MonoFont,
                                                        fontSize = 9.5.sp,
                                                        color = lab.bearish
                                                    )
                                                    Text(
                                                        "Corr: ${c.correctedOhlc.joinToString("/") { fmtPrice(it) }}",
                                                        fontFamily = MonoFont,
                                                        fontSize = 9.5.sp,
                                                        color = lab.bullish
                                                    )
                                                }
                                                Text(
                                                    if (c.agreement) "Trade archive agreement: Verified" else "Exceptional raw/aggTrades override (user approved)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (c.agreement) lab.bullish else lab.warningAmber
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
    }
}

