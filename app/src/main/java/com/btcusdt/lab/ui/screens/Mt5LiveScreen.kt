package com.btcusdt.lab.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.engine.TokyoPlanEngine
import com.btcusdt.lab.model.Mt5MetaApiConfig
import com.btcusdt.lab.model.Mt5PendingOrder
import com.btcusdt.lab.model.Mt5Position
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.DisclaimerBanner
import com.btcusdt.lab.ui.components.KpiCard
import com.btcusdt.lab.ui.components.LabEmptyState
import com.btcusdt.lab.ui.components.LabPresetChipRow
import com.btcusdt.lab.ui.components.LabPrimaryButton
import com.btcusdt.lab.ui.components.LabSkeletonCard
import com.btcusdt.lab.ui.components.LabSurfaceCard
import com.btcusdt.lab.ui.components.SelectablePill
import com.btcusdt.lab.ui.components.fmtPrice
import com.btcusdt.lab.ui.components.fmtUsd
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val MT5_BROKER_FMT = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss")
private val MT5_IST_OUT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'IST'")
private val IST_ZONE_ID = ZoneId.of("Asia/Kolkata")

private fun formatMt5TimeIst(raw: String): String {
    val s = raw.trim()
    if (s.isBlank()) return ""
    return runCatching {
        if (s.contains("T")) {
            Instant.parse(s).atZone(IST_ZONE_ID).format(MT5_IST_OUT_FMT)
        } else {
            // MT5 broker server time (UTC+2) -> IST (UTC+5:30) = +210 minutes (+3h30m)
            val ldt = LocalDateTime.parse(s.replace('-', '.'), MT5_BROKER_FMT)
            val brokerInstant = ldt.toInstant(ZoneOffset.ofHours(2))
            brokerInstant.atZone(IST_ZONE_ID).format(MT5_IST_OUT_FMT)
        }
    }.getOrDefault(s)
}

@Composable
private fun EcgPulseWaveform(isConnected: Boolean, isSyncing: Boolean) {
    val lab = LocalLabColors.current
    val col = when {
        isConnected -> lab.bullish
        isSyncing -> lab.accentCyan
        else -> lab.bearish
    }
    val infiniteTransition = rememberInfiniteTransition(label = "ecg_wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 900 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ecg_phase"
    )
    Canvas(modifier = Modifier.width(48.dp).height(18.dp)) {
        val w = size.width
        val h = size.height
        val mid = h * 0.5f
        val pts = listOf(
            0f to mid,
            w * 0.22f to mid,
            w * 0.32f to h * 0.12f,
            w * 0.42f to h * 0.88f,
            w * 0.54f to h * 0.28f,
            w * 0.64f to mid,
            w to mid
        )
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(pts.first().first, pts.first().second)
            for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
        }
        drawPath(
            path = path,
            color = col.copy(alpha = if (isConnected || isSyncing) 0.9f else 0.4f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        )
        if (isConnected || isSyncing) {
            drawCircle(color = col, radius = 3.5f, center = Offset(w * phase, mid))
        }
    }
}

@Composable
private fun BridgeHeartbeatDot(isConnected: Boolean, isSyncing: Boolean) {
    val lab = LocalLabColors.current
    val baseColor = when {
        isConnected -> lab.bullish
        isSyncing -> lab.accentCyan
        else -> lab.bearish
    }
    val infiniteTransition = rememberInfiniteTransition(label = "bridge_heartbeat")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isSyncing) 2.1f else if (isConnected) 1.65f else 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 700 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (isConnected || isSyncing) 0.55f else 0.25f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 700 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )
    Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.24f
            drawCircle(color = baseColor.copy(alpha = pulseAlpha), radius = r * pulseScale)
            drawCircle(color = baseColor, radius = r)
        }
    }
}

@Composable
fun Mt5LiveScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onUpdateConfig: ((Mt5MetaApiConfig) -> Mt5MetaApiConfig) -> Unit,
    onSyncNow: () -> Unit,
    onPlaceOrder: (actionType: String, symbol: String, volume: Double, openPrice: Double?, sl: Double?, tp: Double?, comment: String) -> Unit,
    onClosePosition: (positionId: String, volume: Double) -> Unit,
    onCancelOrder: (orderId: String) -> Unit,
    onModifyPosition: (positionId: String, sl: Double?, tp: Double?) -> Unit,
    onModifyOrder: (orderId: String, openPrice: Double, sl: Double?, tp: Double?) -> Unit = { _, _, _, _ -> },
    onUpdateAutoConfig: (armed: Boolean?, dryRun: Boolean?, riskUsd: Double?, triggerSync: Boolean) -> Unit = { _, _, _, _ -> },
    onStopTodayToggle: (stopToday: Boolean) -> Unit = {},
    onToggleAutoRunner: (id: String, enabled: Boolean?, dryRun: Boolean?, remove: Boolean, riskUsd: Double?) -> Unit = { _, _, _, _, _ -> },
    onToggleMacWatchdog: (Boolean) -> Unit = {},
    onUpdateMacWatchdogTimes: (String) -> Unit = {},
    onRunMacWatchdogNow: () -> Unit = {},
    onUpdatePreSessionTimes: (String) -> Unit = {},
    onTogglePreSessionNotifyHealthy: (Boolean) -> Unit = {},
    onRunPreSessionHealthNow: () -> Unit = {},
    onPanicFlatAndPauseAll: () -> Unit = {},
    onClearPanicReport: () -> Unit = {},
    onToggleBrokerBasisOffset: (Boolean) -> Unit = {}
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    val cfg = state.mt5Config
    val snap = state.mt5Snapshot
    val isConnected = snap.account != null

    var showSetup by rememberSaveable { mutableStateOf(false) }
    var showPanicConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(state.openPanicDialogNonce) {
        if (state.openPanicDialogNonce > 0) showPanicConfirm = true
    }
    var activeTab by rememberSaveable { mutableStateOf("ACCOUNTS") } // ACCOUNTS | POSITIONS | ORDERS | HISTORY | TRADE
    var showToken by remember { mutableStateOf(false) }
    var modifyTarget by remember { mutableStateOf<Mt5Position?>(null) }
    var modifyOrderTarget by remember { mutableStateOf<Mt5PendingOrder?>(null) }

    // Order ticket state
    var orderType by rememberSaveable { mutableStateOf("ORDER_TYPE_BUY") }
    var orderSymbol by rememberSaveable(cfg.brokerSymbol) { mutableStateOf(cfg.brokerSymbol) }
    var orderVol by rememberSaveable { mutableStateOf("0.01") }
    var orderEntry by rememberSaveable { mutableStateOf("") }
    var orderSl by rememberSaveable { mutableStateOf("") }
    var orderTp by rememberSaveable { mutableStateOf("") }
    var orderRiskUsd by rememberSaveable { mutableStateOf("100") }
    var orderComment by rememberSaveable { mutableStateOf("BTC Lab") }
    var pendingConfirmSend by remember { mutableStateOf(false) }

    if (modifyTarget != null) {
        val pos = modifyTarget!!
        var slText by remember(pos.id) { mutableStateOf(pos.stopLoss?.toString() ?: "") }
        var tpText by remember(pos.id) { mutableStateOf(pos.takeProfit?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { modifyTarget = null },
            containerColor = lab.panelElevated,
            title = { Text("Modify ${pos.symbol} #${pos.id}", color = lab.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = slText,
                        onValueChange = { slText = it },
                        label = { Text("Stop Loss (blank = none)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                    )
                    OutlinedTextField(
                        value = tpText,
                        onValueChange = { tpText = it },
                        label = { Text("Take Profit (blank = none)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onModifyPosition(pos.id, slText.toDoubleOrNull(), tpText.toDoubleOrNull())
                        modifyTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                ) { Text("Update SL/TP", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { modifyTarget = null }) { Text("Cancel", color = lab.textSecondary) }
            }
        )
    }

    if (modifyOrderTarget != null) {
        val ord = modifyOrderTarget!!
        var entryText by remember(ord.id) { mutableStateOf(ord.openPrice.toString()) }
        var slText by remember(ord.id) { mutableStateOf(ord.stopLoss?.toString() ?: "") }
        var tpText by remember(ord.id) { mutableStateOf(ord.takeProfit?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { modifyOrderTarget = null },
            containerColor = lab.panelElevated,
            title = { Text("Edit Pending ${ord.symbol} #${ord.id}", color = lab.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entryText,
                        onValueChange = { entryText = it },
                        label = { Text("Entry Price") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                    )
                    OutlinedTextField(
                        value = slText,
                        onValueChange = { slText = it },
                        label = { Text("Stop Loss (blank = none)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                    )
                    OutlinedTextField(
                        value = tpText,
                        onValueChange = { tpText = it },
                        label = { Text("Take Profit (blank = none)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ep = entryText.toDoubleOrNull() ?: ord.openPrice
                        onModifyOrder(ord.id, ep, slText.toDoubleOrNull(), tpText.toDoubleOrNull())
                        modifyOrderTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black)
                ) { Text("Update Order", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { modifyOrderTarget = null }) { Text("Cancel", color = lab.textSecondary) }
            }
        )
    }

    if (pendingConfirmSend) {
        val vol = orderVol.toDoubleOrNull() ?: 0.0
        val entry = orderEntry.toDoubleOrNull()
        val sl = orderSl.toDoubleOrNull()
        val tp = orderTp.toDoubleOrNull()
        AlertDialog(
            onDismissRequest = { pendingConfirmSend = false },
            containerColor = lab.panelElevated,
            title = { Text("Confirm Live MT5 Order", color = lab.warningAmber) },
            text = {
                Text(
                    "Action: $orderType\nSymbol: $orderSymbol\nLots: $vol" +
                        (if (entry != null) "\nPrice: $entry" else "") +
                        (if (sl != null) "\nSL: $sl" else "") +
                        (if (tp != null) "\nTP: $tp" else ""),
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = lab.textPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmSend = false
                        onPlaceOrder(orderType, orderSymbol, vol, entry, sl, tp, orderComment)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black)
                ) { Text("Send Live Order", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmSend = false }) { Text("Cancel", color = lab.textSecondary) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        com.btcusdt.lab.ui.components.NoTradeWindowBanner(
            autoStatus = state.mt5AutoStatus,
            perfExcludedHours = state.perfExcludedHours,
            perfExcludedWeekdays = state.perfExcludedWeekdays,
            excludeWeekends = state.excludeWeekends
        )
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Menu, contentDescription = "Open drawer", tint = lab.textPrimary)
                }
                BridgeHeartbeatDot(isConnected = isConnected, isSyncing = state.isSyncingMt5)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("MT5 Live", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    val headerCap = snap.account?.let { a ->
                        val istToday = java.time.Instant.now().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate().toString()
                        val stoppedToday = state.mt5AutoStatus?.pauseUntilIstDate == istToday || snap.eaHud?.eaStoppedToday == true
                        val stateTag = when {
                            !a.tradeAllowed -> "READ-ONLY"
                            stoppedToday -> "STOPPED TODAY"
                            state.mt5AutoStatus?.armed == false || snap.eaHud?.eaPaused == true -> "PAUSED"
                            state.mt5AutoStatus?.armed == true -> "LIVE ARMED"
                            cfg.allowTrading -> "TRADING ON"
                            else -> "READY"
                        }
                        "#${a.login} • $stateTag"
                    } ?: "Bridge Offline"
                    Text(
                        headerCap,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = if (isConnected) lab.bullish else lab.warningAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.bearish.copy(alpha = 0.90f),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clickable(enabled = !state.isRunningPanicFlat) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showPanicConfirm = true
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            if (state.isRunningPanicFlat) "FLATTENING..." else "PANIC FLAT",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                IconButton(onClick = onSyncNow, enabled = !state.isSyncingMt5, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync MT5", tint = lab.accentCyan)
                }
            }
        }
        HorizontalDivider(color = lab.cardBorderSubtle)

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                contentPadding = PaddingValues(LabSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(LabSpacing.md),
                modifier = Modifier.fillMaxSize().widthIn(max = LabSpacing.contentMaxWidth)
            ) {
                if (!isConnected && !state.isSyncingMt5) {
                    item {
                        LabSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)) {
                                Icon(Icons.Default.Link, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(20.dp))
                                Text("Bridge Setup Checklist", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                            }
                            Text("1. Start Mac bridge (`mt5_local_bridge.py` on port 8095).", style = MaterialTheme.typography.bodySmall, color = lab.textBody)
                            Text("2. Confirm `BtcLabMt5Bridge.ex5` is running on BTCUSD M5.", style = MaterialTheme.typography.bodySmall, color = lab.textBody)
                            Text("3. Tap Sync MT5 to stream live positions and 1m candles.", style = MaterialTheme.typography.bodySmall, color = lab.textBody)
                            LabPrimaryButton(
                                text = "Sync MT5 Bridge Now",
                                icon = Icons.Default.Sync,
                                onClick = onSyncNow,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else if (state.isSyncingMt5 && !isConnected) {
                    item { LabSkeletonCard(heightDp = 112) }
                }
            if (showPanicConfirm) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = lab.bearish.copy(alpha = 0.14f)),
                        border = BorderStroke(1.5.dp, lab.bearish),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "EMERGENCY PANIC FLAT & PAUSE ALL",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = lab.bearish
                            )
                            Text(
                                "This will PAUSE Mac Auto-Trader, CLOSE ${snap.positions.size} open position(s), and CANCEL ${snap.orders.size} pending order(s).",
                                fontSize = 11.sp,
                                color = lab.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showPanicConfirm = false },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Cancel", fontSize = 11.sp, color = lab.textSecondary) }
                                Button(
                                    onClick = {
                                        showPanicConfirm = false
                                        onPanicFlatAndPauseAll()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.bearish, contentColor = Color.White),
                                    modifier = Modifier.weight(1.4f)
                                ) { Text("CONFIRM FLATTEN & PAUSE", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                    }
                }
            }
            state.panicFlatReport?.let { rep ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(1.dp, if (rep.contains("Failed", ignoreCase = true)) lab.bearish else lab.bullish),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rep, fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary, modifier = Modifier.weight(1f))
                            TextButton(onClick = onClearPanicReport) { Text("Dismiss", fontSize = 11.sp) }
                        }
                    }
                }
            }

            // 2. Master Account KPIs (shown on trade tabs; Accounts tab already renders full Funded Portfolio)
            snap.account?.let { acc ->
                val floatingPnl = snap.positions.sumOf { it.profit + it.swap + it.commission }
                if (activeTab != "ACCOUNTS") {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.28f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${acc.name.ifBlank { acc.login }} • ${acc.server}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                        Text("1:${acc.leverage} • ${acc.currency} • ${if (acc.tradeAllowed) "Trade Allowed" else "Read-Only"}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = (if (floatingPnl >= 0) lab.bullish else lab.bearish).copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, (if (floatingPnl >= 0) lab.bullish else lab.bearish).copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            fmtUsd(floatingPnl),
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (floatingPnl >= 0) lab.bullish else lab.bearish,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    KpiCard("Balance", fmtUsd(acc.balance, false), valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                                    KpiCard("Equity", fmtUsd(acc.equity, false), valueColor = if (acc.equity >= acc.balance) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                                    KpiCard("Free Margin", fmtUsd(acc.freeMargin, false), valueColor = lab.accentCyan, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Sub-tabs: Positions | Pending | History | Parked | Send Order
            item {
                val parkedCount = state.mt5AutoStatus?.parkedOrders?.size ?: 0
                val closedTradeCount = remember(snap.deals) {
                    snap.deals.map { it.positionId.ifBlank { it.id } }.distinct().size
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectablePill("Accounts (4)", activeTab == "ACCOUNTS", accentColor = lab.accentCyan, onClick = { activeTab = "ACCOUNTS" })
                    SelectablePill("Live (${snap.positions.size})", activeTab == "POSITIONS", accentColor = lab.bullish, onClick = { activeTab = "POSITIONS" })
                    SelectablePill("Pending (${snap.orders.size})", activeTab == "ORDERS", accentColor = lab.warningAmber, onClick = { activeTab = "ORDERS" })
                    SelectablePill("History ($closedTradeCount)", activeTab == "HISTORY", accentColor = lab.accentCyan, onClick = { activeTab = "HISTORY" })
                    SelectablePill("Parked ($parkedCount)", activeTab == "PARKED", accentColor = lab.warningAmber, onClick = { activeTab = "PARKED" })
                    SelectablePill("Send Order", activeTab == "TRADE", accentColor = lab.tokyoPurple, onClick = { activeTab = "TRADE" })
                }
            }

            when (activeTab) {
                "ACCOUNTS" -> {
                    item { Mt5AccountsOverviewSection(cfg = cfg) }
                }
                "POSITIONS" -> {
                    if (snap.positions.isEmpty()) {
                        item {
                            LabEmptyState(
                                icon = Icons.Default.CandlestickChart,
                                title = "No open MT5 positions",
                                guidance = if (isConnected) "Both NDX100 runners (5 EMA + LIQ60) are monitoring live." else "Connect the local bridge to stream open positions.",
                                ctaLabel = "Sync Now",
                                onCta = onSyncNow
                            )
                        }
                    } else {
                        items(snap.positions, key = { "pos_${it.id}" }) { pos ->
                            val isBuy = pos.type.contains("BUY", ignoreCase = true)
                            val netPnl = pos.profit + pos.swap + pos.commission
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${pos.symbol} • ${if (isBuy) "BUY" else "SELL"} ${pos.volume} lots",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (isBuy) lab.bullish else lab.bearish
                                        )
                                        Text(
                                            fmtUsd(netPnl),
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            color = if (netPnl >= 0) lab.bullish else lab.bearish
                                        )
                                    }
                                    Text(
                                        "Open ${fmtPrice(pos.openPrice)} → Now ${fmtPrice(pos.currentPrice)} • SL ${pos.stopLoss?.let { fmtPrice(it) } ?: "—"} • TP ${pos.takeProfit?.let { fmtPrice(it) } ?: "—"} • ${formatMt5TimeIst(pos.time)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { modifyTarget = pos },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Modify SL/TP", fontSize = 11.sp, color = lab.accentCyan) }
                                        Button(
                                            onClick = { onClosePosition(pos.id, pos.volume) },
                                            colors = ButtonDefaults.buttonColors(containerColor = lab.bearish, contentColor = Color.White),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Close", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                    }
                                }
                            }
                        }
                    }
                }
                "ORDERS" -> {
                    if (snap.orders.isEmpty()) {
                        item {
                            LabEmptyState(
                                icon = Icons.Default.ReceiptLong,
                                title = "No pending MT5 orders",
                                guidance = "Pending BuyStop / SellStop orders placed by the EA appear here with instant OCO control.",
                                ctaLabel = "Sync Now",
                                onCta = onSyncNow
                            )
                        }
                    } else {
                        items(snap.orders, key = { "ord_${it.id}" }) { ord ->
                            val isBuy = ord.type.contains("BUY", ignoreCase = true)
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                                border = BorderStroke(1.dp, lab.subtleBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "${ord.symbol} • ${ord.type.removePrefix("ORDER_TYPE_")} ${ord.volume} lots",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (isBuy) lab.bullish else lab.bearish
                                        )
                                        Text("@ ${fmtPrice(ord.openPrice)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber)
                                    }
                                    Text(
                                        "SL ${ord.stopLoss?.let { fmtPrice(it) } ?: "—"} • TP ${ord.takeProfit?.let { fmtPrice(it) } ?: "—"} • ${formatMt5TimeIst(ord.time)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { modifyOrderTarget = ord },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Edit Order", fontSize = 11.sp, color = lab.accentCyan) }
                                        OutlinedButton(
                                            onClick = { onCancelOrder(ord.id) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Cancel", fontSize = 11.sp, color = lab.bearish) }
                                    }
                                }
                            }
                        }
                    }
                }
                "HISTORY" -> {
                    val realizedNet = snap.deals.sumOf { it.profit + it.commission + it.swap }
                    if (state.shadowInterventions.isNotEmpty()) {
                        item {
                            val sc = remember(state.shadowInterventions) {
                                com.btcusdt.lab.engine.ShadowRulesTracker.summarize(state.shadowInterventions)
                            }
                            var showShadowRows by rememberSaveable { mutableStateOf(false) }
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                                border = BorderStroke(1.dp, if (sc.netDeltaUsd >= 0) lab.bullish.copy(alpha = 0.5f) else lab.bearish.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { showShadowRows = !showShadowRows },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Manual Interventions (${sc.resolvedCount}): ${fmtUsd(sc.netDeltaUsd)} vs Pure Rules",
                                            fontFamily = MonoFont,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (sc.netDeltaUsd >= 0) lab.bullish else lab.bearish,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(if (showShadowRows) "Hide" else "Show", fontSize = 11.sp, color = lab.accentCyan)
                                    }
                                    Text(
                                        "Actual ${fmtUsd(sc.totalActualPnl)} • Pure Rules ${fmtUsd(sc.totalShadowPnl)} • Helped ${sc.helpedCount} / Hurt ${sc.hurtCount}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    if (showShadowRows) {
                                        state.shadowInterventions.takeLast(10).reversed().forEach { rec ->
                                            val d = rec.deltaUsd
                                            Text(
                                                "${rec.strategyTag} (${rec.interventionType}) • Act ${rec.actualPnlUsd?.let { fmtUsd(it) } ?: "Open"} vs Shadow ${rec.shadowPnlUsd?.let { fmtUsd(it) } ?: "—"} (${rec.shadowExitReason ?: "—"})${d?.let { " • Δ ${fmtUsd(it)}" } ?: ""}",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                color = if ((d ?: 0.0) >= 0) lab.bullish else lab.bearish
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val combinedTrades = snap.deals
                        .groupBy { it.positionId.ifBlank { it.id } }
                        .entries
                        .mapNotNull { (pid, legs) ->
                            val inDeal = legs.firstOrNull { it.entryType.contains("IN", ignoreCase = true) }
                            val outDeal = legs.lastOrNull { it.entryType.contains("OUT", ignoreCase = true) } ?: legs.lastOrNull()
                            val ref = outDeal ?: inDeal ?: return@mapNotNull null
                            val isBuy = (inDeal ?: ref).type.contains("BUY", ignoreCase = true)
                            val entryPx = inDeal?.price ?: ref.price
                            val exitPx = outDeal?.price ?: ref.price
                            val gross = legs.sumOf { it.profit }
                            val comm = legs.sumOf { it.commission }
                            val swap = legs.sumOf { it.swap }
                            val net = gross + comm + swap
                            val outcome = when {
                                outDeal == null -> "OPEN"
                                kotlin.math.abs(gross) <= 0.50 -> "BE"
                                net > 0.0 -> "W"
                                else -> "L"
                            }
                            mapOf(
                                "pid" to pid,
                                "symbol" to ref.symbol,
                                "side" to if (isBuy) "BUY" else "SELL",
                                "vol" to (outDeal?.volume ?: inDeal?.volume ?: ref.volume),
                                "entryPx" to entryPx,
                                "exitPx" to exitPx,
                                "entryTime" to (inDeal?.time ?: ref.time),
                                "exitTime" to (outDeal?.time ?: ref.time),
                                "gross" to gross,
                                "comm" to comm,
                                "swap" to swap,
                                "net" to net,
                                "outcome" to outcome
                            )
                        }
                        .sortedByDescending { it["exitTime"] as String }
                    item {
                        val winsCnt = combinedTrades.count { it["outcome"] == "W" }
                        val lossCnt = combinedTrades.count { it["outcome"] == "L" }
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.subtleBorder)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("30D Trade History (${combinedTrades.size} trades • ${winsCnt}W/${lossCnt}L)", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Text(
                                    fmtUsd(realizedNet),
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (realizedNet >= 0) lab.bullish else lab.bearish
                                )
                            }
                        }
                    }
                    items(combinedTrades.take(100), key = { "ct_${it["pid"]}" }) { tr ->
                        var expanded by remember(tr["pid"]) { mutableStateOf(false) }
                        val net = tr["net"] as Double
                        val gross = tr["gross"] as Double
                        val comm = tr["comm"] as Double
                        val swap = tr["swap"] as Double
                        val outcome = tr["outcome"] as String
                        val badgeCol = when (outcome) {
                            "W" -> lab.bullish
                            "L" -> lab.bearish
                            "BE" -> lab.warningAmber
                            else -> lab.accentCyan
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.panelElevated,
                            border = BorderStroke(1.dp, lab.subtleBorder),
                            modifier = Modifier.clickable { expanded = !expanded }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = badgeCol.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, badgeCol)
                                        ) {
                                            Text(
                                                outcome,
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = badgeCol,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            "${tr["symbol"]} ${tr["side"]} ${tr["vol"]} • ${fmtPrice(tr["entryPx"] as Double)}→${fmtPrice(tr["exitPx"] as Double)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = lab.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        "${fmtUsd(net)} ${if (expanded) "▲" else "▾"}",
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = if (net >= 0) lab.bullish else lab.bearish
                                    )
                                }
                                if (expanded) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "#${tr["pid"]} • ${formatMt5TimeIst(tr["entryTime"] as String)} → ${formatMt5TimeIst(tr["exitTime"] as String)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textSecondary
                                    )
                                    Text(
                                        "Gross ${fmtUsd(gross)} • Comm ${fmtUsd(comm)} • Swap ${fmtUsd(swap)}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = lab.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
                "PARKED" -> {
                    val parked = state.mt5AutoStatus?.parkedOrders.orEmpty()
                    if (parked.isEmpty()) {
                        item {
                            Text(
                                "No parked orders. Far pending limits (>0.5% away) and news-paused orders appear here automatically.",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        items(parked, key = { "park_${it.zone}_${it.comment}" }) { pk ->
                            var expanded by remember(pk.zone, pk.comment) { mutableStateOf(false) }
                            val isBuy = pk.side.equals("BUY", ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.panelElevated,
                                border = BorderStroke(1.dp, lab.subtleBorder),
                                modifier = Modifier.clickable { expanded = !expanded }
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Z-${pk.zone} ${pk.side} ${pk.lots} @ ${fmtPrice(pk.entry)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isBuy) lab.bullish else lab.bearish,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val scTxt = pk.aiScore?.let { " • ${it} (${pk.aiGrade})" } ?: ""
                                        Text(
                                            "${pk.reason.substringBefore(" (")}$scTxt ${if (expanded) "▲" else "▾"}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = if ((pk.aiScore ?: 0) >= 80) lab.bullish else lab.warningAmber
                                        )
                                    }
                                    if (expanded) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${pk.comment} • SL ${fmtPrice(pk.sl)} • TP ${fmtPrice(pk.tp)} (~$${"%.2f".format(pk.estRiskUsd)})",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.textSecondary
                                        )
                                        if (pk.aiReason.isNotBlank()) {
                                            Text(
                                                "Setup Score: ${pk.aiScore ?: "—"}/100 (${pk.aiGrade}) • ${pk.aiReason}",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                color = lab.accentCyan
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "TRADE" -> {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                            border = BorderStroke(1.dp, lab.tokyoPurple.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Send Direct MT5 Order", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "ORDER_TYPE_BUY" to "Mkt Buy",
                                        "ORDER_TYPE_SELL" to "Mkt Sell",
                                        "ORDER_TYPE_BUY_LIMIT" to "Buy Limit",
                                        "ORDER_TYPE_SELL_LIMIT" to "Sell Limit",
                                        "ORDER_TYPE_BUY_STOP" to "Buy Stop",
                                        "ORDER_TYPE_SELL_STOP" to "Sell Stop"
                                    ).forEach { (typeKey, lbl) ->
                                        val isBuy = typeKey.contains("BUY")
                                        SelectablePill(
                                            label = lbl,
                                            selected = orderType == typeKey,
                                            accentColor = if (isBuy) lab.bullish else lab.bearish,
                                            onClick = { orderType = typeKey }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = orderSymbol,
                                        onValueChange = { orderSymbol = it },
                                        label = { Text("Symbol", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = orderVol,
                                        onValueChange = { orderVol = it },
                                        label = { Text("Lots", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (orderType != "ORDER_TYPE_BUY" && orderType != "ORDER_TYPE_SELL") {
                                    OutlinedTextField(
                                        value = orderEntry,
                                        onValueChange = { orderEntry = it },
                                        label = { Text("Pending Entry Price", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = orderSl,
                                        onValueChange = { orderSl = it },
                                        label = { Text("Stop Loss", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = orderTp,
                                        onValueChange = { orderTp = it },
                                        label = { Text("Take Profit", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                LabPresetChipRow(
                                    presets = listOf("$10" to "10", "$20" to "20", "$50" to "50", "$100" to "100"),
                                    selectedValue = orderRiskUsd,
                                    onSelect = { orderRiskUsd = it },
                                    accentColor = lab.accentCyan
                                )
                                // Quick Risk $ -> Lots calculator
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = orderRiskUsd,
                                        onValueChange = { orderRiskUsd = it },
                                        label = { Text("Risk $", fontSize = 11.sp) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val refEntry = orderEntry.toDoubleOrNull() ?: state.lastSyncedPrice ?: 0.0
                                            val sl = orderSl.toDoubleOrNull() ?: 0.0
                                            val rUsd = orderRiskUsd.toDoubleOrNull() ?: 100.0
                                            val dist = abs(refEntry - sl)
                                            if (refEntry > 0.0 && sl > 0.0 && dist > 0.0) {
                                                val lots = (rUsd / dist).coerceAtLeast(0.01)
                                                orderVol = "%.2f".format(lots)
                                            }
                                        },
                                        modifier = Modifier.weight(1.3f)
                                    ) {
                                        Text("Calc Lots from Risk", fontSize = 11.sp, color = lab.accentCyan)
                                    }
                                }
                                OutlinedTextField(
                                    value = orderComment,
                                    onValueChange = { orderComment = it },
                                    label = { Text("Comment", fontSize = 11.sp) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { pendingConfirmSend = true },
                                    enabled = cfg.allowTrading && isConnected && !state.isSubmittingMt5Order && (orderVol.toDoubleOrNull() ?: 0.0) > 0.0,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (orderType.contains("BUY")) lab.bullish else lab.bearish,
                                        contentColor = if (orderType.contains("BUY")) Color.Black else Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        when {
                                            !isConnected -> "Connect Local Bridge First"
                                            !cfg.allowTrading -> "Enable 'Allow Direct Trading' Above"
                                            state.isSubmittingMt5Order -> "Sending Order…"
                                            else -> "Send $orderType ($orderVol lots)"
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Local Bridge ECG Heartbeat Pill & Safety Settings (Zero-Jump)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isConnected) lab.bullish.copy(alpha = 0.08f) else lab.panelElevated),
                    border = BorderStroke(1.dp, if (isConnected) lab.bullish.copy(alpha = 0.38f) else lab.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showSetup = !showSetup },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                EcgPulseWaveform(isConnected = isConnected, isSyncing = state.isSyncingMt5)
                                Column {
                                    Text(
                                        if (isConnected) "Local Bridge • Alive" else "Local Bridge • Offline",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isConnected) lab.bullish else lab.warningAmber
                                    )
                                    Text(
                                        if (cfg.useLocalBridge) cfg.localBridgeUrl else "MetaApi Cloud",
                                        fontFamily = MonoFont,
                                        fontSize = 10.sp,
                                        color = lab.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(if (showSetup) "Hide ▲" else "Setup ▾", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                        }

                        AnimatedVisibility(visible = showSetup) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SelectablePill(
                                        label = "Local Mac Bridge",
                                        selected = cfg.useLocalBridge,
                                        accentColor = lab.bullish,
                                        onClick = { onUpdateConfig { it.copy(useLocalBridge = true) } }
                                    )
                                    SelectablePill(
                                        label = "MetaApi Cloud",
                                        selected = !cfg.useLocalBridge,
                                        accentColor = lab.accentCyan,
                                        onClick = { onUpdateConfig { it.copy(useLocalBridge = false) } }
                                    )
                                }
                                if (cfg.useLocalBridge) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = cfg.localBridgeUrl,
                                            onValueChange = { v -> onUpdateConfig { it.copy(localBridgeUrl = v.trim()) } },
                                            label = { Text("Bridge / Tunnel URL", fontSize = 11.sp) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                            modifier = Modifier.weight(1.5f)
                                        )
                                        OutlinedTextField(
                                            value = cfg.brokerSymbol,
                                            onValueChange = { v -> onUpdateConfig { it.copy(brokerSymbol = v.trim()) } },
                                            label = { Text("MT5 Symbol", fontSize = 11.sp) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = cfg.token,
                                        onValueChange = { v -> onUpdateConfig { it.copy(token = v.trim()) } },
                                        label = { Text("Bridge Secret Token", fontSize = 11.sp) },
                                        singleLine = true,
                                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            TextButton(onClick = { showToken = !showToken }) {
                                                Text(if (showToken) "Hide" else "Show", fontSize = 11.sp, color = lab.accentCyan)
                                            }
                                        },
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = cfg.token,
                                        onValueChange = { v -> onUpdateConfig { it.copy(token = v.trim()) } },
                                        label = { Text("MetaApi Auth Token", fontSize = 11.sp) },
                                        singleLine = true,
                                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            TextButton(onClick = { showToken = !showToken }) {
                                                Text(if (showToken) "Hide" else "Show", fontSize = 11.sp, color = lab.accentCyan)
                                            }
                                        },
                                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = cfg.accountId,
                                            onValueChange = { v -> onUpdateConfig { it.copy(accountId = v.trim()) } },
                                            label = { Text("Account ID", fontSize = 11.sp) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                            modifier = Modifier.weight(1.4f)
                                        )
                                        OutlinedTextField(
                                            value = cfg.brokerSymbol,
                                            onValueChange = { v -> onUpdateConfig { it.copy(brokerSymbol = v.trim()) } },
                                            label = { Text("MT5 Symbol", fontSize = 11.sp) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text("MetaApi Region", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("new-york", "london", "singapore", "vint-hill").forEach { reg ->
                                            SelectablePill(
                                                label = reg,
                                                selected = cfg.region == reg,
                                                accentColor = lab.accentCyan,
                                                onClick = { onUpdateConfig { it.copy(region = reg) } }
                                            )
                                        }
                                    }
                                }
                                Text("Auto-Refresh Interval", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0 to "Manual", 2 to "2s", 5 to "5s", 10 to "10s", 30 to "30s").forEach { (sec, lbl) ->
                                        SelectablePill(
                                            label = lbl,
                                            selected = cfg.autoRefreshSec == sec,
                                            accentColor = lab.tokyoPurple,
                                            onClick = { onUpdateConfig { it.copy(autoRefreshSec = sec) } }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Allow Direct Trading", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                                        Text("Safety lock: keep OFF for read-only viewing", fontSize = 11.sp, color = lab.textSecondary)
                                    }
                                    Switch(
                                        checked = cfg.allowTrading,
                                        onCheckedChange = { on -> onUpdateConfig { it.copy(allowTrading = on) } }
                                    )
                                }
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !state.isSyncingMt5,
                                    colors = ButtonDefaults.buttonColors(containerColor = lab.accentCyan, contentColor = Color.Black),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (state.isSyncingMt5) "Syncing MT5…" else "Connect & Sync MT5", fontWeight = FontWeight.SemiBold)
                                }
                                HorizontalDivider(color = lab.subtleBorder)
                                val basis = state.brokerBasis
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Basis (MT5 − Feed): ${if (basis.medianOffset >= 0) "+" else ""}${"%.2f".format(basis.medianOffset)} • Spread: $${"%.2f".format(basis.lastSpread)}",
                                            fontFamily = MonoFont,
                                            fontSize = 11.sp,
                                            color = lab.accentCyan
                                        )
                                        Text("Apply Broker Offset to Alerts & Tickets", fontSize = 11.sp, color = lab.textSecondary)
                                    }
                                    Switch(
                                        checked = basis.applyOffset,
                                        onCheckedChange = onToggleBrokerBasisOffset
                                    )
                                }
                            }
                        }

                        snap.error?.let { err ->
                            Text(err, fontFamily = MonoFont, fontSize = 11.sp, color = lab.bearish)
                        }
                        state.mt5OrderStatus?.let { msg ->
                            Text(msg, fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish)
                        }
                    }
                }
            }

            // 1b. P05 B & C Auto-Trader (Mac Daemon)
            if (cfg.useLocalBridge) {
                val autoSt = state.mt5AutoStatus
                item {
                    var showAutoDetails by rememberSaveable { mutableStateOf(true) }
                    val istTodayStr = remember { java.time.Instant.now().atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate().toString() }
                    val isStoppedToday = autoSt?.pauseUntilIstDate == istTodayStr || snap.eaHud?.eaStoppedToday == true
                    val isManuallyPaused = autoSt?.armed == false || snap.eaHud?.eaPaused == true
                    val isPausedAny = isStoppedToday || isManuallyPaused
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                        border = BorderStroke(
                            1.dp,
                            when {
                                autoSt == null -> lab.subtleBorder
                                isPausedAny -> lab.warningAmber.copy(alpha = 0.75f)
                                autoSt.dryRun -> lab.warningAmber.copy(alpha = 0.65f)
                                else -> lab.bullish.copy(alpha = 0.75f)
                            }
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showAutoDetails = !showAutoDetails },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Automation Runners", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                    Text(
                                        if (autoSt == null) "Sync to load runner status"
                                        else {
                                            val activeRunners = autoSt.runners.filter { it.enabled }
                                            val riskSum = activeRunners.sumOf { it.riskUsd }
                                            val rStr = if (riskSum % 1.0 == 0.0) "$${riskSum.toInt()}" else "$${"%.2f".format(riskSum)}"
                                            val modeLbl = when {
                                                isManuallyPaused -> "PAUSED"
                                                isStoppedToday -> "STOPPED TODAY · 00:00 IST"
                                                else -> "LIVE ARMED"
                                            }
                                            "$modeLbl • ${activeRunners.size}/${autoSt.runners.size} active • $rStr/entry total"
                                        },
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = when {
                                            autoSt == null -> lab.textSecondary
                                            isPausedAny -> lab.warningAmber
                                            autoSt.dryRun -> lab.warningAmber
                                            else -> lab.bullish
                                        }
                                    )
                                }
                                Text(if (showAutoDetails) "Hide ▲" else "Show ▼", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }

                            if (autoSt != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isPausedAny) {
                                        Button(
                                            onClick = { onStopTodayToggle(false) },
                                            colors = ButtonDefaults.buttonColors(containerColor = lab.bullish, contentColor = Color.Black),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                if (isStoppedToday && !isManuallyPaused) "RESUME TODAY (0ms EA + MAC)" else "RESUME TRADING",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { onUpdateAutoConfig(false, null, null, false) },
                                            border = BorderStroke(1.dp, lab.warningAmber.copy(alpha = 0.7f)),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text("PAUSE ALL", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.warningAmber, maxLines = 1)
                                        }
                                        Button(
                                            onClick = { onStopTodayToggle(true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = lab.warningAmber, contentColor = Color.Black),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text("STOP FOR TODAY", fontFamily = MonoFont, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showAutoDetails && autoSt != null) {
                                autoSt?.let { st ->
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text("Master Trading Switch", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                                                Text("Pauses new entries; open SL/BE stays active", fontSize = 11.sp, color = lab.textSecondary)
                                            }
                                            Switch(
                                                checked = st.armed && !isStoppedToday,
                                                onCheckedChange = { on ->
                                                    if (on && isStoppedToday) onStopTodayToggle(false)
                                                    else onUpdateAutoConfig(on, null, null, false)
                                                }
                                            )
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text("Paper Alerts (Mac Fallback)", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary, fontWeight = FontWeight.SemiBold)
                                                Text(if (st.dryRun) "Paper alerts only on Mac daemon" else "Live orders active", fontSize = 11.sp, color = if (st.dryRun) lab.warningAmber else lab.bullish)
                                            }
                                            Switch(
                                                checked = st.dryRun,
                                                onCheckedChange = { on -> onUpdateAutoConfig(null, on, null, false) }
                                            )
                                        }
                                        if (st.runners.isNotEmpty()) {
                                            Text("Automation Runners (${st.runners.count { it.enabled }}/${st.runners.size} active)", style = MaterialTheme.typography.labelMedium, color = lab.accentCyan)
                                            val ema5Runner = st.runners.firstOrNull { it.strategyType == "FIVE_EMA" || it.id == "master_nas_15_60_4r_lock15" }
                                            val liqRunner = st.runners.firstOrNull { it.strategyType == "LIQ_SWEEP" || it.id == "master_nas_60m_liq_sweep" }
                                            val orbRunner = st.runners.firstOrNull { it.strategyType == "NY_ORB" || it.id == "master_nas_ny_orb15" }
                                            if (ema5Runner != null && liqRunner != null) {
                                                val mode = when {
                                                    ema5Runner.enabled && liqRunner.enabled && (orbRunner?.enabled != false) -> "ALL"
                                                    ema5Runner.enabled && !liqRunner.enabled && (orbRunner?.enabled != true) -> "EMA5"
                                                    !ema5Runner.enabled && liqRunner.enabled && (orbRunner?.enabled != true) -> "LIQ"
                                                    !ema5Runner.enabled && !liqRunner.enabled && (orbRunner?.enabled == true) -> "ORB"
                                                    else -> "CUSTOM"
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    val btns = buildList {
                                                        add(Triple("EMA5", "5 EMA") {
                                                            onToggleAutoRunner(ema5Runner.id, true, null, false, null)
                                                            onToggleAutoRunner(liqRunner.id, false, null, false, null)
                                                            orbRunner?.let { onToggleAutoRunner(it.id, false, null, false, null) }
                                                        })
                                                        add(Triple("LIQ", "LIQ60") {
                                                            onToggleAutoRunner(ema5Runner.id, false, null, false, null)
                                                            onToggleAutoRunner(liqRunner.id, true, null, false, null)
                                                            orbRunner?.let { onToggleAutoRunner(it.id, false, null, false, null) }
                                                        })
                                                        if (orbRunner != null) {
                                                            add(Triple("ORB", "NY ORB") {
                                                                onToggleAutoRunner(ema5Runner.id, false, null, false, null)
                                                                onToggleAutoRunner(liqRunner.id, false, null, false, null)
                                                                onToggleAutoRunner(orbRunner.id, true, null, false, null)
                                                            })
                                                        }
                                                        add(Triple("ALL", if (orbRunner != null) "All 3 ON" else "Both ON") {
                                                            onToggleAutoRunner(ema5Runner.id, true, null, false, null)
                                                            onToggleAutoRunner(liqRunner.id, true, null, false, null)
                                                            orbRunner?.let { onToggleAutoRunner(it.id, true, null, false, null) }
                                                        })
                                                    }
                                                    btns.forEach { (key, label, onTap) ->
                                                        val active = mode == key
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = if (active) lab.accentCyan.copy(alpha = 0.22f) else lab.panelBg,
                                                            border = BorderStroke(1.dp, if (active) lab.accentCyan else lab.subtleBorder),
                                                            modifier = Modifier.weight(1f).clickable { onTap() }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(vertical = 7.dp)
                                                            ) {
                                                                Text(
                                                                    label,
                                                                    fontFamily = MonoFont,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (active) lab.accentCyan else lab.textSecondary,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            for (r in st.runners) {
                                                var showRules by rememberSaveable(r.id) { mutableStateOf(false) }
                                                val rRiskStr = if (r.riskUsd % 1.0 == 0.0) "$${r.riskUsd.toInt()}" else "$${"%.2f".format(r.riskUsd)}"
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = lab.panelBg,
                                                    border = BorderStroke(1.dp, if (r.enabled) lab.accentCyan.copy(alpha = 0.45f) else lab.subtleBorder),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Checkbox(
                                                                checked = r.enabled,
                                                                onCheckedChange = { checked -> onToggleAutoRunner(r.id, checked, null, false, null) }
                                                            )
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                                    val eh = state.runnerEdgeHealth[r.id]
                                                                    if (eh != null && eh.status != com.btcusdt.lab.model.EdgeHealthStatus.INSUFFICIENT_DATA) {
                                                                        val dotCol = when (eh.status) {
                                                                            com.btcusdt.lab.model.EdgeHealthStatus.HEALTHY -> lab.bullish
                                                                            com.btcusdt.lab.model.EdgeHealthStatus.WATCH -> lab.warningAmber
                                                                            com.btcusdt.lab.model.EdgeHealthStatus.DECAY_WARNING -> lab.bearish
                                                                            else -> lab.textMuted
                                                                        }
                                                                        androidx.compose.foundation.Canvas(modifier = Modifier.size(7.dp)) {
                                                                            drawCircle(color = dotCol)
                                                                        }
                                                                    }
                                                                    Text(
                                                                        r.name,
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = if (r.enabled) lab.textPrimary else lab.textMuted,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                Text(
                                                                    "${r.strategyType} • Risk $rRiskStr",
                                                                    fontFamily = MonoFont,
                                                                    fontSize = 11.sp,
                                                                    color = lab.textSecondary
                                                                )
                                                                if (r.schedule.isNotBlank()) {
                                                                    Text(
                                                                        r.schedule,
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        color = lab.accentCyan,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                state.runnerLiveStats[r.id]?.let { rs ->
                                                                    val syncTag = if (state.lastStrategySyncLabel.isNotBlank()) " • ${state.lastStrategySyncLabel}" else ""
                                                                    Text(
                                                                        "5Y+Live: ${fmtUsd(rs.reportedNet)} • ${rs.closedPositions}T • ${"%.1f".format(rs.winRate)}% WR$syncTag",
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        color = if (rs.reportedNet >= 0) lab.bullish else lab.bearish,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                            if (r.rulesLines.isNotEmpty() || r.zoneRules.isNotEmpty()) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(4.dp),
                                                                    color = lab.accentCyan.copy(alpha = 0.14f),
                                                                    modifier = Modifier.clickable { showRules = !showRules }
                                                                ) {
                                                                    Text(
                                                                        "Rules",
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = lab.accentCyan,
                                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                                                    )
                                                                }
                                                            }
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = if (r.dryRun) lab.warningAmber.copy(alpha = 0.16f) else lab.bullish.copy(alpha = 0.16f),
                                                                modifier = Modifier.clickable { onToggleAutoRunner(r.id, null, !r.dryRun, false, null) }
                                                            ) {
                                                                Text(
                                                                    if (r.dryRun) "DRY" else "LIVE",
                                                                    fontFamily = MonoFont,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = if (r.dryRun) lab.warningAmber else lab.bullish,
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = { onToggleAutoRunner(r.id, null, null, true, null) },
                                                                modifier = Modifier.size(28.dp)
                                                            ) {
                                                                Icon(Icons.Default.Close, contentDescription = "Remove runner", tint = lab.textMuted, modifier = Modifier.size(14.dp))
                                                            }
                                                        }
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Text("Risk:", fontFamily = MonoFont, fontSize = 10.sp, color = lab.textMuted)
                                                            listOf(5.0, 7.5, 10.0, 15.0, 20.0).forEach { amt ->
                                                                val sel = kotlin.math.abs(r.riskUsd - amt) < 0.01
                                                                val lbl = if (amt % 1.0 == 0.0) "$${amt.toInt()}" else "$${amt}"
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = if (sel) lab.accentCyan.copy(alpha = 0.22f) else lab.panelBg,
                                                                    border = BorderStroke(1.dp, if (sel) lab.accentCyan else lab.subtleBorder),
                                                                    modifier = Modifier.weight(1f).clickable {
                                                                        onToggleAutoRunner(r.id, null, null, false, amt)
                                                                    }
                                                                ) {
                                                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 4.dp)) {
                                                                        Text(
                                                                            lbl,
                                                                            fontFamily = MonoFont,
                                                                            fontSize = 10.sp,
                                                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                                            color = if (sel) lab.accentCyan else lab.textSecondary,
                                                                            maxLines = 1
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        if (showRules && (r.rulesLines.isNotEmpty() || r.zoneRules.isNotEmpty())) {
                                                            HorizontalDivider(color = lab.subtleBorder)
                                                            Column(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                for (line in r.rulesLines) {
                                                                    Text(
                                                                        line,
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        color = lab.textSecondary
                                                                    )
                                                                }
                                                                if (r.zoneRules.isNotEmpty()) {
                                                                    Spacer(Modifier.height(2.dp))
                                                                    for (zr in r.zoneRules) {
                                                                        val zCol = if (!zr.enabled) lab.textMuted else if (zr.isBuy) lab.bullish else lab.bearish
                                                                        val partTxt = if (zr.partialPct > 0.0) "Part ${zr.partialPct.toInt()}%@ ${zr.partialR}R" else "No Partial"
                                                                        Text(
                                                                            "${zr.zone} ${if (zr.isBuy) "BUY" else "SELL"}: E ${zr.entryRatio} | SL ${zr.stopRatio} | TP ${zr.targetRatio} • $partTxt • BE ${zr.beRatio}R${if (zr.bufferPoints != 0.0) " • Buf ${zr.bufferPoints}" else ""}",
                                                                            fontFamily = MonoFont,
                                                                            fontSize = 11.sp,
                                                                            color = zCol
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (st.tokyoHigh != null && st.tokyoLow != null) {
                                            Text(
                                                "Tokyo (${st.sessionId}): H ${fmtPrice(st.tokyoHigh)} | L ${fmtPrice(st.tokyoLow)} | R ${fmtPrice(st.tokyoRange ?: 0.0)}",
                                                fontFamily = MonoFont,
                                                fontSize = 11.sp,
                                                color = lab.accentCyan
                                            )
                                        }
                                        for (p in st.plans) {
                                            val placed = p.zone in st.placedZones
                                            val col = if (p.side == "BUY") lab.bullish else lab.bearish
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = lab.panelBg,
                                                border = BorderStroke(1.dp, col.copy(alpha = 0.35f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        "Zone ${p.zone} (${p.side}) • ${p.lots} lots (~$${p.estRiskUsd})${if (placed) " • ARMED" else ""}",
                                                        fontFamily = MonoFont,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = col
                                                    )
                                                    Text(
                                                        "Entry ${fmtPrice(p.entry)} | SL ${fmtPrice(p.sl)} | TP ${fmtPrice(p.tp)}",
                                                        fontFamily = MonoFont,
                                                        fontSize = 11.sp,
                                                        color = lab.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                        if (st.events.isNotEmpty()) {
                                            Text("Recent Auto Timeline", style = MaterialTheme.typography.titleSmall, color = lab.textPrimary)
                                            Column(verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
                                                st.events.take(5).forEachIndexed { idx, ev ->
                                                    val isLastEv = idx == st.events.take(5).lastIndex
                                                    val evCol = when {
                                                        ev.kind.contains("TP", true) || ev.kind.contains("LOCK", true) || ev.kind.contains("WIN", true) -> lab.bullish
                                                        ev.kind.contains("SL", true) || ev.kind.contains("FAIL", true) -> lab.bearish
                                                        ev.kind.contains("ORDER", true) || ev.kind.contains("FILL", true) -> lab.accentCyan
                                                        else -> lab.warningAmber
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Column(
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            modifier = Modifier.width(16.dp)
                                                        ) {
                                                            Spacer(Modifier.height(4.dp))
                                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(evCol))
                                                            if (!isLastEv) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(1.5.dp)
                                                                        .height(28.dp)
                                                                        .background(lab.cardBorderSubtle)
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = lab.chartBg,
                                                            border = BorderStroke(1.dp, lab.cardBorderSubtle),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.padding(horizontal = LabSpacing.sm, vertical = LabSpacing.xs),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Surface(
                                                                        shape = RoundedCornerShape(6.dp),
                                                                        color = evCol.copy(alpha = 0.14f)
                                                                    ) {
                                                                        Text(
                                                                            ev.kind,
                                                                            fontFamily = MonoFont,
                                                                            fontSize = 11.sp,
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            color = evCol,
                                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                        )
                                                                    }
                                                                    Text(
                                                                        ev.timeIst.substringAfter(" "),
                                                                        fontFamily = MonoFont,
                                                                        fontSize = 11.sp,
                                                                        color = lab.textLabel
                                                                    )
                                                                }
                                                                Text(
                                                                    ev.message,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = lab.textBody,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onUpdateAutoConfig(null, null, null, true)
                                            },
                                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = LabSpacing.minTap),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Run Cycle & Sync Auto-Trader Now", style = MaterialTheme.typography.labelLarge, color = lab.accentCyan)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1c. Phone Mac-Offline Safety Watchdog (Custom IST Timings)
            item {
                var showWatchdog by rememberSaveable { mutableStateOf(false) }
                val clipboard = LocalClipboardManager.current
                var copiedTicket by remember { mutableStateOf(false) }
                var watchTimesInput by remember(state.macWatchdogTimes) { mutableStateOf(state.macWatchdogTimes) }
                val tokyoSnap = state.tokyoSnapshot
                val isOffline = state.macWatchdogStatus.contains("OFFLINE", ignoreCase = true)
                val borderCol = if (isOffline) lab.bearish.copy(alpha = 0.7f) else lab.subtleBorder
                Card(
                    colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                    border = BorderStroke(1.dp, borderCol),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showWatchdog = !showWatchdog },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Mac-Offline Watchdog (${state.macWatchdogTimes} IST) ${if (showWatchdog) "▲" else "▼"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lab.textPrimary
                                )
                                Text(
                                    "Alerts phone if Mac or MT5 goes offline during active sessions",
                                    fontSize = 11.sp,
                                    color = lab.textSecondary
                                )
                            }
                            Switch(
                                checked = state.macWatchdogEnabled,
                                onCheckedChange = onToggleMacWatchdog
                            )
                        }
                        if (showWatchdog) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = watchTimesInput,
                                onValueChange = { watchTimesInput = it },
                                label = { Text("Watch Times (IST, HH:MM)", fontSize = 11.sp) },
                                placeholder = { Text("12:31, 14:00, 16:30", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onUpdateMacWatchdogTimes(watchTimesInput) }
                            ) {
                                Text("Save", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                        }
                        Text(
                            "Mon–Fri • Comma-separated 24h IST times (e.g. 12:31, 14:00)",
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                        Text(
                            state.macWatchdogStatus,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = if (isOffline) lab.bearish else lab.accentCyan
                        )
                        HorizontalDivider(color = lab.subtleBorder)
                        var preTimesInput by remember(state.preSessionTimes) { mutableStateOf(state.preSessionTimes) }
                        Text("Pre-Session Health Check (15m Before Formation)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = preTimesInput,
                                onValueChange = { preTimesInput = it },
                                label = { Text("Pre-Check IST Times", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = { onUpdatePreSessionTimes(preTimesInput) }) {
                                Text("Save", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                            }
                            OutlinedButton(onClick = onRunPreSessionHealthNow) {
                                Text("Test", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Notify even when healthy", fontSize = 11.sp, color = lab.textSecondary)
                            Switch(checked = state.preSessionNotifyHealthy, onCheckedChange = onTogglePreSessionNotifyHealthy)
                        }
                        Text(
                            state.preSessionStatus,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = if (state.preSessionStatus.contains("⚠️")) lab.bearish else lab.bullish
                        )
                        if (state.macWatchdogChecking) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        val wdCtx = androidx.compose.ui.platform.LocalContext.current
                        val pm = remember(wdCtx) { wdCtx.getSystemService(android.os.PowerManager::class.java) }
                        val batteryUnrestricted = remember(wdCtx, state.macWatchdogChecking) {
                            pm?.isIgnoringBatteryOptimizations(wdCtx.packageName) ?: true
                        }
                        if (!batteryUnrestricted) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val i = android.content.Intent(
                                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            android.net.Uri.parse("package:${wdCtx.packageName}")
                                        )
                                        wdCtx.startActivity(i)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Enable Unrestricted Background Alerts (Recommended)", fontFamily = MonoFont, fontSize = 11.sp, color = lab.warningAmber)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRunMacWatchdogNow,
                                enabled = !state.macWatchdogChecking,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (state.macWatchdogChecking) "Checking..." else "Check Mac Now",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = lab.accentCyan
                                )
                            }
                            Button(
                                onClick = {
                                    tokyoSnap?.let { s ->
                                        val off = if (state.brokerBasis.applyOffset) state.brokerBasis.medianOffset else 0.0
                                        val adj = if (off == 0.0) s else s.copy(
                                            orders = s.orders.map {
                                                it.copy(
                                                    entryPrice = it.entryPrice + off,
                                                    stopPrice = it.stopPrice + off,
                                                    targetPrice = it.targetPrice + off
                                                )
                                            }
                                        )
                                        clipboard.setText(AnnotatedString(TokyoPlanEngine.formatTicket(adj)))
                                        copiedTicket = true
                                    }
                                },
                                enabled = tokyoSnap != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (copiedTicket) lab.bullish else lab.accentCyan
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    if (copiedTicket) "Copied Ticket" else "Copy B/C Ticket",
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black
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
