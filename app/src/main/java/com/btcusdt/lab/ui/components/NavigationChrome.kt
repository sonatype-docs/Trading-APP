package com.btcusdt.lab.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.btcusdt.lab.model.ChartType
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.WorkspaceDestination
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.theme.LabSpacing
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont

fun iconForDestination(dest: WorkspaceDestination): ImageVector = when (dest) {
    WorkspaceDestination.MARKET -> Icons.AutoMirrored.Filled.ShowChart
    WorkspaceDestination.STRATEGY_TESTER -> Icons.Default.Analytics
    WorkspaceDestination.SAVED_STRATEGIES -> Icons.Default.Bookmark
    WorkspaceDestination.RESEARCH -> Icons.Default.Science
    WorkspaceDestination.MATRIX -> Icons.Default.GridOn
    WorkspaceDestination.LIQUIDITY_SWEEP -> Icons.Default.CandlestickChart
    WorkspaceDestination.FIVE_EMA -> Icons.AutoMirrored.Filled.ShowChart
    WorkspaceDestination.SILVER_BULLET -> Icons.Default.Tune
    WorkspaceDestination.SUPERTREND -> Icons.AutoMirrored.Filled.ShowChart
    WorkspaceDestination.DOJI_BREAKOUT -> Icons.Default.Tune
    WorkspaceDestination.PROP_FIRM -> Icons.Default.VerifiedUser
    WorkspaceDestination.JOURNAL -> Icons.AutoMirrored.Filled.MenuBook
    WorkspaceDestination.TOKYO_ALERTS -> Icons.Default.NotificationsActive
    WorkspaceDestination.VELA -> Icons.Default.CandlestickChart
    WorkspaceDestination.AUDIT -> Icons.Default.VerifiedUser
    WorkspaceDestination.PINE_VIEWER -> Icons.Default.Code
    WorkspaceDestination.STRATEGY_ADVISOR -> Icons.Default.Analytics
    WorkspaceDestination.MT5_LIVE -> Icons.Default.AccountBalanceWallet
}

@Composable
fun ScrollableBottomDock(
    current: WorkspaceDestination,
    mt5LivePnl: Double? = null,
    mt5OpenCount: Int = 0,
    focusMode: Boolean = false,
    onSelect: (WorkspaceDestination) -> Unit
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val dockDestinations = remember(focusMode) {
        if (focusMode) {
            listOf(
                WorkspaceDestination.MARKET,
                WorkspaceDestination.STRATEGY_TESTER,
                WorkspaceDestination.SAVED_STRATEGIES,
                WorkspaceDestination.MT5_LIVE,
                WorkspaceDestination.JOURNAL
            )
        } else {
            WorkspaceDestination.entries
        }
    }
    val dockBg = if (lab.isDark) Color(0xFF121418) else lab.panelBg
    val tabBounds = remember { mutableStateMapOf<WorkspaceDestination, Pair<Float, Float>>() }
    val activeBounds = tabBounds[current]
    val targetCenter = activeBounds?.let { it.first + it.second * 0.5f } ?: 0f
    val targetWidth = activeBounds?.second ?: 0f

    val animCenter by animateFloatAsState(
        targetValue = targetCenter,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "dockSpotCenter"
    )
    val animWidth by animateFloatAsState(
        targetValue = targetWidth,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "dockSpotWidth"
    )
    val showLivePnlGlobal = current == WorkspaceDestination.MT5_LIVE && mt5OpenCount > 0 && mt5LivePnl != null
    val targetSpotColor = if (showLivePnlGlobal) {
        if ((mt5LivePnl ?: 0.0) >= 0.0) lab.bullish else lab.bearish
    } else lab.accentCyan
    val animSpotColor by animateColorAsState(
        targetValue = targetSpotColor,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "dockSpotColor"
    )

    Surface(
        color = dockBg,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = lab.subtleBorder, thickness = 1.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                if (animWidth > 1f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val cx = animCenter - scrollState.value.toFloat()
                        val w = animWidth
                        val barW = 26.dp.toPx().coerceAtMost(w * 0.54f)
                        val barH = 1.2.dp.toPx()

                        // Seamless crease-free radial spotlight fading left, right, and downward
                        val spotR = size.height * 0.98f
                        withTransform({
                            scale(scaleX = 1.32f, scaleY = 1.0f, pivot = androidx.compose.ui.geometry.Offset(cx, 0f))
                        }) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.00f to animSpotColor.copy(alpha = 0.22f),
                                    0.36f to animSpotColor.copy(alpha = 0.11f),
                                    0.70f to animSpotColor.copy(alpha = 0.035f),
                                    1.00f to Color.Transparent,
                                    center = androidx.compose.ui.geometry.Offset(cx, 0f),
                                    radius = spotR
                                ),
                                radius = spotR,
                                center = androidx.compose.ui.geometry.Offset(cx, 0f)
                            )
                        }
                        // Soft centered icon halo
                        val haloR = size.height * 0.44f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.00f to animSpotColor.copy(alpha = 0.09f),
                                0.65f to animSpotColor.copy(alpha = 0.025f),
                                1.00f to Color.Transparent,
                                center = androidx.compose.ui.geometry.Offset(cx, size.height * 0.42f),
                                radius = haloR
                            ),
                            radius = haloR,
                            center = androidx.compose.ui.geometry.Offset(cx, size.height * 0.42f)
                        )
                        // Subtle top bloom
                        drawRoundRect(
                            color = animSpotColor.copy(alpha = 0.16f),
                            topLeft = androidx.compose.ui.geometry.Offset(cx - barW * 0.55f, 0f),
                            size = androidx.compose.ui.geometry.Size(barW * 1.1f, barH * 2.0f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barH, barH)
                        )
                        // Super-thin crisp top bar centered on cx
                        drawRoundRect(
                            color = animSpotColor,
                            topLeft = androidx.compose.ui.geometry.Offset(cx - barW / 2f, 0f),
                            size = androidx.compose.ui.geometry.Size(barW, barH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barH / 2f, barH / 2f)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dockDestinations.forEach { dest ->
                        val active = dest == current
                        val showLivePnl = dest == WorkspaceDestination.MT5_LIVE && mt5OpenCount > 0 && mt5LivePnl != null
                        val pnlCol = if ((mt5LivePnl ?: 0.0) >= 0.0) lab.bullish else lab.bearish
                        val activeTint = if (showLivePnl) pnlCol else lab.accentCyan
                        val inactiveTint = if (lab.isDark) Color.White.copy(alpha = 0.58f) else lab.textMuted
                        val tint = if (active || showLivePnl) activeTint else inactiveTint

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .widthIn(min = 74.dp)
                                .fillMaxHeight()
                                .onGloballyPositioned { coords ->
                                    tabBounds[dest] = coords.positionInParent().x to coords.size.width.toFloat()
                                }
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(dest)
                                }
                                .testTag("dock_${dest.name.lowercase()}")
                        ) {

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                if (showLivePnl) {
                                    val pnlVal = mt5LivePnl!!
                                    val pnlStr = if (pnlVal >= 0.0) "+$${"%.2f".format(pnlVal)}" else "-$${"%.2f".format(-pnlVal)}"
                                    Text(
                                        text = pnlStr,
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pnlCol,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "$mt5OpenCount LIVE",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pnlCol.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Icon(
                                        imageVector = iconForDestination(dest),
                                        contentDescription = dest.label,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = dest.shortLabel,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = tint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Subtle faded right edge indicator when scrollable
                if (scrollState.canScrollForward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(22.dp)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, dockBg)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun LabDrawerSheet(
    state: LabUiState,
    onSelectDestination: (WorkspaceDestination) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleFocusMode: () -> Unit = {},
    onToggleTimezone: () -> Unit,
    onSelectChartType: (ChartType) -> Unit,
    onSyncLive: () -> Unit,
    onExportWorkspace: () -> Unit = {},
    onImportWorkspace: () -> Unit = {}
) {
    val lab = LocalLabColors.current
    val haptics = LocalHapticFeedback.current
    var destQuery by remember { mutableStateOf("") }

    ModalDrawerSheet(
        drawerContainerColor = if (lab.isDark) Color(0xFF0E1116) else lab.panelBg,
        drawerContentColor = lab.textPrimary,
        modifier = Modifier.width(314.dp)
    ) {
        val acc = state.mt5Snapshot.account
        val floatPnl = acc?.let { it.equity - it.balance } ?: 0.0
        val lastPrice = state.displayCandles.lastOrNull()?.close ?: 0.0
        val tradingOn = state.mt5Config.allowTrading && (acc?.tradeAllowed == true)

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LabSpacing.lg, vertical = LabSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(LabSpacing.md)
        ) {
            // 1. Brand Header (BTC LAB + status pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = lab.accentCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.CandlestickChart, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text("BTC LAB", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = lab.accentCyan.copy(alpha = 0.14f)
                    ) {
                        Text(
                            "• ${state.activeTimeframe.label}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lab.accentCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 2. Real Live MT5 Account Card
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = lab.panelElevated,
                border = BorderStroke(1.dp, lab.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = lab.textSecondary, modifier = Modifier.size(15.dp))
                            Text(
                                acc?.let { "${it.broker} #${it.login}" } ?: "MT5 Not Synced",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = (if (acc == null) lab.textMuted else if (tradingOn) lab.bullish else lab.warningAmber).copy(alpha = 0.16f)
                        ) {
                            Text(
                                if (acc == null) "OFFLINE" else if (tradingOn) "• TRADING ON" else "• READ-ONLY",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (acc == null) lab.textMuted else if (tradingOn) lab.bullish else lab.warningAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("BALANCE", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                            Text(
                                acc?.let { fmtUsd(it.balance) } ?: "—",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.textPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("FLOAT P&L", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                            Text(
                                acc?.let { fmtUsd(floatPnl) } ?: "—",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (acc == null) lab.textMuted else if (floatPnl >= 0.0) lab.bullish else lab.bearish
                            )
                        }
                        Column(modifier = Modifier.weight(0.9f), horizontalAlignment = Alignment.End) {
                            Text("MT5 LIVE", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
                            Text(
                                "${state.mt5Snapshot.positions.size}P • ${state.mt5Snapshot.orders.size}O",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = lab.accentCyan
                            )
                        }
                    }
                }
            }

            // 3. Focus Mode / Quant Lab Toggle + Smart Search + Destinations
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = lab.panelElevated,
                border = BorderStroke(1.dp, lab.cardBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = LabSpacing.md, vertical = LabSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (state.uiFocusMode) "Focus Mode (Core 5)" else "Quant Lab (All 17)",
                            style = MaterialTheme.typography.titleSmall,
                            color = lab.textPrimary
                        )
                        Text(
                            if (state.uiFocusMode) "Calm view: Chart, Strategy, Saved, MT5, Journal" else "Full workbench & matrix research screens",
                            style = MaterialTheme.typography.bodySmall,
                            color = lab.textLabel
                        )
                    }
                    Switch(
                        checked = state.uiFocusMode,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFocusMode()
                        }
                    )
                }
            }

            if (!state.uiFocusMode) {
                OutlinedTextField(
                    value = destQuery,
                    onValueChange = { destQuery = it },
                    placeholder = { Text("Jump to screen (e.g. Matrix, Prop, 5 EMA)...", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = lab.textLabel) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (destQuery.isBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        listOf(
                            "MT5 Live" to WorkspaceDestination.MT5_LIVE,
                            "5 EMA" to WorkspaceDestination.FIVE_EMA,
                            "Saved" to WorkspaceDestination.SAVED_STRATEGIES,
                            "Matrix" to WorkspaceDestination.MATRIX,
                            "Advisor" to WorkspaceDestination.STRATEGY_ADVISOR
                        ).forEach { (lbl, dst) ->
                            SelectablePill(label = lbl, selected = state.destination == dst, onClick = { onSelectDestination(dst) })
                        }
                    }
                }
            }

            val allHubGroups = listOf(
                "CORE WORKSPACE" to listOf(
                    WorkspaceDestination.MARKET,
                    WorkspaceDestination.STRATEGY_TESTER,
                    WorkspaceDestination.STRATEGY_ADVISOR,
                    WorkspaceDestination.SAVED_STRATEGIES,
                    WorkspaceDestination.MT5_LIVE,
                    WorkspaceDestination.JOURNAL
                ),
                "CHART & ALERTS" to listOf(
                    WorkspaceDestination.TOKYO_ALERTS,
                    WorkspaceDestination.VELA,
                    WorkspaceDestination.PINE_VIEWER
                ),
                "LABS & MATRIX" to listOf(
                    WorkspaceDestination.MATRIX,
                    WorkspaceDestination.FIVE_EMA,
                    WorkspaceDestination.LIQUIDITY_SWEEP,
                    WorkspaceDestination.SUPERTREND,
                    WorkspaceDestination.DOJI_BREAKOUT,
                    WorkspaceDestination.SILVER_BULLET,
                    WorkspaceDestination.RESEARCH
                ),
                "RISK & AUDIT" to listOf(
                    WorkspaceDestination.PROP_FIRM,
                    WorkspaceDestination.AUDIT
                )
            )
            val q = destQuery.trim().lowercase()
            val hubGroups = allHubGroups.mapNotNull { (hub, list) ->
                val visList = list.filter { dest ->
                    (!state.uiFocusMode || hub == "CORE WORKSPACE") &&
                        (q.isEmpty() || dest.label.lowercase().contains(q) || dest.shortLabel.lowercase().contains(q))
                }
                if (visList.isEmpty()) null else hub to visList
            }
            Column(verticalArrangement = Arrangement.spacedBy(LabSpacing.xs)) {
                var idx = 0
                hubGroups.forEach { (hubTitle, destinations) ->
                    Text(
                        hubTitle,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = lab.accentCyan.copy(alpha = 0.85f),
                        modifier = Modifier.padding(start = LabSpacing.sm, top = LabSpacing.md, bottom = LabSpacing.xs)
                    )
                    destinations.forEach { dest ->
                        val itemIdx = idx++
                        val selected = state.destination == dest
                    val badgeText = when (dest) {
                        WorkspaceDestination.MARKET -> if (lastPrice > 0.0) "${state.activeSymbol.symbol} ${fmtPrice(lastPrice)}" else state.activeSymbol.displayPair
                        WorkspaceDestination.STRATEGY_TESTER -> "${state.stats?.closedPositions ?: 0} trd"
                        WorkspaceDestination.SAVED_STRATEGIES -> "${state.savedComboStrategies.size} saved"
                        WorkspaceDestination.MT5_LIVE -> if (state.mt5Snapshot.positions.isNotEmpty()) fmtUsd(floatPnl) else "${state.mt5Snapshot.orders.size} ord"
                        WorkspaceDestination.MATRIX -> "${state.matrixRunLogs.size} runs"
                        WorkspaceDestination.LIQUIDITY_SWEEP -> "${state.liquiditySweepSymbol.badgeIcon} ${state.liquiditySweepResults.size}"
                        WorkspaceDestination.FIVE_EMA -> "${state.fiveEmaSymbol.badgeIcon} ${state.fiveEmaResults.size}"
                        WorkspaceDestination.SUPERTREND -> "${state.supertrend.results.size} presets"
                        WorkspaceDestination.DOJI_BREAKOUT -> "${state.doji.results.size} presets"
                        WorkspaceDestination.SILVER_BULLET -> "${state.silverBullet.results.size} presets"
                        WorkspaceDestination.PROP_FIRM -> state.propFirmResult?.let { "${String.format("%.1f", it.passRatePct)}% pass" } ?: "Monte Carlo"
                        WorkspaceDestination.RESEARCH -> "Custom"
                        WorkspaceDestination.JOURNAL -> "${state.journalNotes.size} notes"
                        WorkspaceDestination.TOKYO_ALERTS -> "Tokyo"
                        WorkspaceDestination.VELA -> "Clean"
                        WorkspaceDestination.AUDIT -> "5Y"
                        WorkspaceDestination.PINE_VIEWER -> "${state.pineAssets.size} files"
                        WorkspaceDestination.STRATEGY_ADVISOR -> "${state.strategyAdvisorResults.size} ranked"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) lab.accentCyan.copy(alpha = 0.12f) else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.35f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = LabSpacing.minTap)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDestination(dest)
                            }
                            .testTag("drawer_nav_${dest.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = LabSpacing.sm, vertical = LabSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LabSpacing.sm)
                        ) {
                            Text(
                                "%02d".format(itemIdx + 1),
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (selected) lab.accentCyan else lab.textMuted
                            )
                            Icon(
                                iconForDestination(dest),
                                contentDescription = dest.label,
                                tint = if (selected) lab.accentCyan else lab.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                dest.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) lab.textPrimary else lab.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = lab.panelElevated
                            ) {
                                Text(
                                    badgeText,
                                    fontFamily = MonoFont,
                                    fontSize = 11.sp,
                                    color = if (dest == WorkspaceDestination.MT5_LIVE && state.mt5Snapshot.positions.isNotEmpty()) {
                                        if (floatPnl >= 0.0) lab.bullish else lab.bearish
                                    } else if (selected) lab.accentCyan else lab.textMuted,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    }
                }
            }

            HorizontalDivider(color = lab.subtleBorder)

            // 4. Display & Feed Settings
            Text("DISPLAY & FEED", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textMuted)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleTheme() }
                    .padding(vertical = 4.dp)
                    .testTag("drawer_theme_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        when (state.themeMode) {
                            ThemeMode.LIGHT -> Icons.Default.LightMode
                            ThemeMode.DARK_NAVY -> Icons.Default.DarkMode
                            ThemeMode.PURE_AMOLED -> Icons.Default.Contrast
                            ThemeMode.CATPPUCCIN_MOCHA -> Icons.Default.DarkMode
                        },
                        contentDescription = null,
                        tint = lab.accentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(state.themeMode.label, style = MaterialTheme.typography.bodySmall, color = lab.textPrimary)
                }
                Surface(shape = RoundedCornerShape(4.dp), color = lab.panelElevated) {
                    Text(
                        state.themeMode.shortLabel,
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = lab.accentCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Timezone (${state.timezoneMode.label})", style = MaterialTheme.typography.bodySmall, color = lab.textPrimary)
                Switch(
                    checked = state.timezoneMode == TimezoneMode.IST,
                    onCheckedChange = { onToggleTimezone() },
                    modifier = Modifier.testTag("drawer_timezone_switch")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartType.entries.forEach { ct ->
                    SelectablePill(
                        label = ct.label,
                        selected = state.chartType == ct,
                        onClick = { onSelectChartType(ct) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportWorkspace,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export .btclab", fontFamily = MonoFont, fontSize = 11.sp, color = lab.accentCyan)
                }
                OutlinedButton(
                    onClick = onImportWorkspace,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Restore .btclab", fontFamily = MonoFont, fontSize = 11.sp, color = lab.bullish)
                }
            }

            // 5. Bridge Footer & Sync Action
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = lab.panelElevated,
                border = BorderStroke(1.dp, lab.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Bridge: ${if (state.mt5Config.useLocalBridge) "Mac Local" else "MetaApi"}",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = lab.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = (if (state.wsConnected) lab.bullish else lab.warningAmber).copy(alpha = 0.16f)
                    ) {
                        Text(
                            if (state.wsConnected) "MT5 LIVE" else "MT5 ARCHIVE",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.wsConnected) lab.bullish else lab.warningAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = lab.accentCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSyncLive)
                    .testTag("drawer_sync_live")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Live ${state.activeSymbol.symbol}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = lab.accentCyan)
                }
            }
        }
    }
}
