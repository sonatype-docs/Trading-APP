package com.btcusdt.lab.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.data.RepoDataLoader
import com.btcusdt.lab.engine.TokyoPlanEngine
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.TokyoAlertsConfig
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.MetricKeyValueRow
import com.btcusdt.lab.ui.components.SectionHeader
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

@Composable
fun TokyoAlertsScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onUpdateConfig: ((TokyoAlertsConfig) -> TokyoAlertsConfig) -> Unit,
    onSaveProfile: () -> Unit,
    onImportPineInputs: () -> Unit,
    onCheckLiveFormation: () -> Unit,
    onNotifyFeedback: (String) -> Unit
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current
    val cfg = state.tokyoConfig

    var expandB by remember { mutableStateOf(true) }
    var expandC by remember { mutableStateOf(true) }
    var notifAllowed by remember { mutableStateOf(TokyoPlanEngine.hasNotificationPermission(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifAllowed = granted || TokyoPlanEngine.hasNotificationPermission(context)
        if (notifAllowed) {
            onNotifyFeedback(TokyoPlanEngine.sendTestNotification(context))
        } else {
            onNotifyFeedback("Notifications denied in Android permissions")
        }
    }

    val nextFormationMs = remember(state.isCheckingTokyoAlert) {
        TokyoPlanEngine.nextFormation(System.currentTimeMillis())
    }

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
                    Text("Tokyo–London Alerts", style = MaterialTheme.typography.titleMedium, color = lab.textPrimary)
                    Text(
                        "Next 12:30 IST: ${RepoDataLoader.formatTimestamp(nextFormationMs, TimezoneMode.IST)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = lab.accentCyan
                    )
                }
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33 && !notifAllowed) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onNotifyFeedback(TokyoPlanEngine.sendTestNotification(context))
                        }
                    },
                    modifier = Modifier.size(44.dp).testTag("tokyo_alerts_test_notif")
                ) {
                    Icon(
                        Icons.Default.NotificationsActive,
                        contentDescription = "Send test alert notification",
                        tint = if (notifAllowed) lab.bullish else lab.warningAmber
                    )
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            state.tokyoAlertError?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.bearish.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, lab.bearish.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(err, color = lab.bearish, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            // Master Switches & Broker Parameters
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable 12:30 IST B/C Alerts", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text("Monitors Tokyo (04:30–10:30) & Gap (10:30–12:30 IST)", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                            }
                            Switch(
                                checked = cfg.enabled,
                                onCheckedChange = { v -> onUpdateConfig { it.copy(enabled = v) } },
                                modifier = Modifier.testTag("tokyo_alerts_enable_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Friday midnight IST flat", style = MaterialTheme.typography.bodyMedium, color = lab.textPrimary)
                                Text("Caps Friday B/C limit expiry at 690 minutes (00:00 IST)", style = MaterialTheme.typography.labelSmall, color = lab.textSecondary)
                            }
                            Switch(
                                checked = cfg.fridayFlat,
                                onCheckedChange = { v -> onUpdateConfig { it.copy(fridayFlat = v) } }
                            )
                        }

                        HorizontalDivider(color = lab.subtleBorder)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AlertNumberField(
                                label = "MT5 Broker Symbol",
                                value = cfg.brokerSymbol,
                                isNumeric = false,
                                modifier = Modifier.weight(1f),
                                onValueChange = { s -> onUpdateConfig { it.copy(brokerSymbol = s) } }
                            )
                            AlertNumberField(
                                label = "Risk (USDT)",
                                value = cfg.riskUsdt.toString(),
                                modifier = Modifier.weight(1f),
                                onValueChange = { s -> s.toDoubleOrNull()?.let { v -> onUpdateConfig { it.copy(riskUsdt = v) } } }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AlertNumberField(
                                label = "Buffer (pts)",
                                value = cfg.bufferPoints.toString(),
                                modifier = Modifier.weight(1f),
                                onValueChange = { s -> s.toDoubleOrNull()?.let { v -> onUpdateConfig { it.copy(bufferPoints = v) } } }
                            )
                            AlertNumberField(
                                label = "Alert Window (min)",
                                value = cfg.lateMinutes.toString(),
                                modifier = Modifier.weight(1f),
                                onValueChange = { s -> s.toIntOrNull()?.let { v -> onUpdateConfig { it.copy(lateMinutes = v) } } }
                            )
                        }
                    }
                }
            }

            // Zone B Card (Buy Limit)
            item {
                ZoneAlertConfigCard(
                    title = "Zone B · Buy limit",
                    accentColor = lab.zoneBuyGreen,
                    expanded = expandB,
                    onToggleExpand = { expandB = !expandB },
                    enabled = cfg.bEnabled,
                    onEnabledChange = { v -> onUpdateConfig { it.copy(bEnabled = v) } },
                    entryFib = cfg.bEntryFib,
                    stopFib = cfg.bStopFib,
                    targetFib = cfg.bTargetFib,
                    breakEvenR = cfg.bBreakEvenR,
                    expiryMin = cfg.bExpiryMinutes,
                    gapMin = cfg.bGapMin,
                    gapMax = cfg.bGapMax,
                    onUpdate = { e, s, t, be, ex, gMin, gMax ->
                        onUpdateConfig {
                            it.copy(
                                bEntryFib = e, bStopFib = s, bTargetFib = t,
                                bBreakEvenR = be, bExpiryMinutes = ex, bGapMin = gMin, bGapMax = gMax
                            )
                        }
                    }
                )
            }

            // Zone C Card (Sell Limit)
            item {
                ZoneAlertConfigCard(
                    title = "Zone C · Sell limit",
                    accentColor = lab.zoneSellTeal,
                    expanded = expandC,
                    onToggleExpand = { expandC = !expandC },
                    enabled = cfg.cEnabled,
                    onEnabledChange = { v -> onUpdateConfig { it.copy(cEnabled = v) } },
                    entryFib = cfg.cEntryFib,
                    stopFib = cfg.cStopFib,
                    targetFib = cfg.cTargetFib,
                    breakEvenR = cfg.cBreakEvenR,
                    expiryMin = cfg.cExpiryMinutes,
                    gapMin = cfg.cGapMin,
                    gapMax = cfg.cGapMax,
                    onUpdate = { e, s, t, be, ex, gMin, gMax ->
                        onUpdateConfig {
                            it.copy(
                                cEntryFib = e, cStopFib = s, cTargetFib = t,
                                cBreakEvenR = be, cExpiryMinutes = ex, cGapMin = gMin, cGapMax = gMax
                            )
                        }
                    }
                )
            }

            // Actions Row (Import Pine inputs + Save alert profile + Check live 480 M1 formation)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportPineInputs,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("tokyo_import_pine")
                        ) {
                            Text("Import Pine inputs", fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onSaveProfile,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = lab.chartBg),
                            modifier = Modifier.weight(1f).testTag("tokyo_save_profile")
                        ) {
                            Text("Save alert profile", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(
                        onClick = onCheckLiveFormation,
                        enabled = !state.isCheckingTokyoAlert,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = lab.chartBg),
                        modifier = Modifier.fillMaxWidth().testTag("tokyo_check_live_formation")
                    ) {
                        if (state.isCheckingTokyoAlert) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = lab.chartBg)
                            Spacer(Modifier.width(8.dp))
                            Text("Fetching 480 M1 candles…", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check 12:30 IST Formation (480 M1)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Latest Signal Ticket
            state.tokyoSnapshot?.let { snap ->
                item {
                    SectionHeader("Computed Zone B/C Limit Ticket", snap.source)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Formation ${RepoDataLoader.formatTimestamp(snap.formedMs, state.timezoneMode)}",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lab.accentCyan,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                val basis = state.brokerBasis
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = (if (basis.applyOffset) lab.bullish else lab.panelBg).copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        if (basis.applyOffset) "Adjusted ${if (basis.medianOffset >= 0) "+" else ""}${"%.2f".format(basis.medianOffset)}" else "Raw Feed",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = if (basis.applyOffset) lab.bullish else lab.textSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val off = if (basis.applyOffset) basis.medianOffset else 0.0
                                        val adjSnap = if (off == 0.0) snap else snap.copy(
                                            orders = snap.orders.map {
                                                it.copy(
                                                    entryPrice = it.entryPrice + off,
                                                    stopPrice = it.stopPrice + off,
                                                    targetPrice = it.targetPrice + off
                                                )
                                            }
                                        )
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("TokyoTicket", TokyoPlanEngine.formatTicket(adjSnap)))
                                        onNotifyFeedback("Copied B/C limit ticket to clipboard")
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy ticket", tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                            MetricKeyValueRow("10:30–12:30 Gap Range", "${fmtPrice(snap.gapLow)} – ${fmtPrice(snap.gapHigh)}")
                            MetricKeyValueRow("Gap Close Location", "%.3f".format(snap.gapLocation))

                            if (snap.orders.isEmpty()) {
                                Text("No B/C limits qualified for this gap location or expiry elapsed.", style = MaterialTheme.typography.bodySmall, color = lab.warningAmber)
                            } else {
                                val off = if (state.brokerBasis.applyOffset) state.brokerBasis.medianOffset else 0.0
                                snap.orders.forEach { ord ->
                                    HorizontalDivider(color = lab.subtleBorder, modifier = Modifier.padding(vertical = 4.dp))
                                    val sideCol = if (ord.zone == "B") lab.bullish else lab.bearish
                                    Text("Zone ${ord.zone} · ${ord.side}", fontFamily = MonoFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = sideCol)
                                    MetricKeyValueRow("Entry / SL / TP", "${fmtPrice(ord.entryPrice + off)} / ${fmtPrice(ord.stopPrice + off)} / ${fmtPrice(ord.targetPrice + off)}")
                                    MetricKeyValueRow("Risk / BE Trigger", "$${ord.riskUsdt} • ${ord.breakEvenR}R")
                                    MetricKeyValueRow("Expires", RepoDataLoader.formatTimestamp(ord.expiresMs, state.timezoneMode))
                                }
                            }
                        }
                    }
                }
            }

            item {
                DisclaimerBanner(
                    text = "Implements the standard Tokyo–London schedule (04:30–10:30 Tokyo, 10:30–12:30 Gap, 12:30 IST formation) using FundingPips MT5 BTCUSD closed M1 candles and PineTS half-tick rounding. Only B and C are monitored; manual broker placement and BE management."
                )
            }
        }
    }
}

@Composable
private fun ZoneAlertConfigCard(
    title: String,
    accentColor: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    entryFib: Double,
    stopFib: Double,
    targetFib: Double,
    breakEvenR: Double,
    expiryMin: Int,
    gapMin: Double,
    gapMax: Double,
    onUpdate: (Double, Double, Double, Double, Int, Double, Double) -> Unit
) {
    val lab = LocalLabColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
        border = BorderStroke(1.dp, if (enabled) accentColor.copy(alpha = 0.45f) else lab.subtleBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${if (expanded) "▼" else "▶"} $title",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
                    Text("Monitor", fontSize = 13.sp, color = lab.textSecondary)
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertNumberField("Entry Fib", entryFib.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(it, stopFib, targetFib, breakEvenR, expiryMin, gapMin, gapMax) }
                        }
                        AlertNumberField("SL Fib", stopFib.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(entryFib, it, targetFib, breakEvenR, expiryMin, gapMin, gapMax) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertNumberField("TP Fib", targetFib.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(entryFib, stopFib, it, breakEvenR, expiryMin, gapMin, gapMax) }
                        }
                        AlertNumberField("Manual BE R (0 off)", breakEvenR.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(entryFib, stopFib, targetFib, it, expiryMin, gapMin, gapMax) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertNumberField("Gap Min", gapMin.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(entryFib, stopFib, targetFib, breakEvenR, expiryMin, it, gapMax) }
                        }
                        AlertNumberField("Gap Max", gapMax.toString(), Modifier.weight(1f)) { s ->
                            s.toDoubleOrNull()?.let { onUpdate(entryFib, stopFib, targetFib, breakEvenR, expiryMin, gapMin, it) }
                        }
                    }
                    AlertNumberField("Expiry (min)", expiryMin.toString(), Modifier.fillMaxWidth()) { s ->
                        s.toIntOrNull()?.let { onUpdate(entryFib, stopFib, targetFib, breakEvenR, it, gapMin, gapMax) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertNumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isNumeric: Boolean = true,
    onValueChange: (String) -> Unit
) {
    val lab = LocalLabColors.current
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            onValueChange(next)
        },
        label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isNumeric) KeyboardType.Decimal else KeyboardType.Ascii
        ),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont, color = lab.textPrimary),
        modifier = modifier
    )
}
