package com.btcusdt.lab.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.btcusdt.lab.model.Mt5MetaApiConfig
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class Mt5MultiPos(
    val id: String,
    val symbol: String,
    val side: String,
    val volume: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val sl: Double,
    val tp: Double,
    val profit: Double
)

data class Mt5MultiOrder(
    val id: String,
    val symbol: String,
    val side: String,
    val type: String,
    val volume: Double,
    val price: Double,
    val sl: Double,
    val tp: Double
)

data class Mt5MultiAccount(
    val slot: String,
    val label: String,
    val isMaster: Boolean,
    val multiplier: Double,
    val status: String,
    val ageSec: Int?,
    val login: String,
    val server: String,
    val balance: Double,
    val equity: Double,
    val floatingPnl: Double,
    val todayRealizedNet: Double,
    val initialBalance: Double,
    val dailyDdPct: Double,
    val dailyDdLimit: Double,
    val dailyDdLeft: Double,
    val maxLossLimit: Double,
    val maxDdFloor: Double,
    val maxDdLeft: Double,
    val bufferPct: Double,
    val targetRulePct: Double,
    val netFromStart: Double,
    val targetGoal: Double,
    val toTargetUsd: Double,
    val targetPct: Double,
    val positions: List<Mt5MultiPos>,
    val orders: List<Mt5MultiOrder>
)

data class Mt5AccountsOverview(
    val totalBalance: Double,
    val totalEquity: Double,
    val totalFloatingPnl: Double,
    val totalTodayRealizedNet: Double,
    val totalInitialBalance: Double,
    val totalDailyDdLeft: Double,
    val totalMaxDdLeft: Double,
    val totalPositions: Int,
    val totalOrders: Int,
    val connectedCount: Int,
    val configuredTotal: Int,
    val allSynced: Boolean,
    val accounts: List<Mt5MultiAccount>
)

private suspend fun fetchAccountsOverview(cfg: Mt5MetaApiConfig): Result<Mt5AccountsOverview> =
    withContext(Dispatchers.IO) {
        runCatching {
            val base = cfg.localBridgeUrl.trim().trimEnd('/')
            require(base.isNotBlank()) { "Local bridge URL is blank." }
            val conn = (URL("$base/mt5/accounts").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 6000
                if (cfg.token.isNotBlank()) {
                    setRequestProperty("auth-token", cfg.token.trim())
                }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            require(code in 200..299) { "HTTP $code: $body" }
            val root = JSONObject(body)
            val arr = root.optJSONArray("accounts") ?: JSONArray()
            val accounts = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pArr = o.optJSONArray("positions") ?: JSONArray()
                    val pos = buildList {
                        for (j in 0 until pArr.length()) {
                            val p = pArr.optJSONObject(j) ?: continue
                            add(
                                Mt5MultiPos(
                                    id = p.optString("id"),
                                    symbol = p.optString("symbol"),
                                    side = p.optString("side"),
                                    volume = p.optDouble("volume", 0.0),
                                    openPrice = p.optDouble("openPrice", 0.0),
                                    currentPrice = p.optDouble("currentPrice", 0.0),
                                    sl = p.optDouble("sl", 0.0),
                                    tp = p.optDouble("tp", 0.0),
                                    profit = p.optDouble("profit", 0.0)
                                )
                            )
                        }
                    }
                    val oArr = o.optJSONArray("orders") ?: JSONArray()
                    val ords = buildList {
                        for (j in 0 until oArr.length()) {
                            val x = oArr.optJSONObject(j) ?: continue
                            add(
                                Mt5MultiOrder(
                                    id = x.optString("id"),
                                    symbol = x.optString("symbol"),
                                    side = x.optString("side"),
                                    type = x.optString("type"),
                                    volume = x.optDouble("volume", 0.0),
                                    price = x.optDouble("price", 0.0),
                                    sl = x.optDouble("sl", 0.0),
                                    tp = x.optDouble("tp", 0.0)
                                )
                            )
                        }
                    }
                    add(
                        Mt5MultiAccount(
                            slot = o.optString("slot"),
                            label = o.optString("label"),
                            isMaster = o.optBoolean("isMaster", false),
                            multiplier = o.optDouble("multiplier", 1.0),
                            status = o.optString("status", "NOT_CONFIGURED"),
                            ageSec = if (o.isNull("ageSec")) null else o.optInt("ageSec"),
                            login = o.optString("login"),
                            server = o.optString("server"),
                            balance = o.optDouble("balance", 0.0),
                            equity = o.optDouble("equity", 0.0),
                            floatingPnl = o.optDouble("floatingPnl", 0.0),
                            todayRealizedNet = o.optDouble("todayRealizedNet", 0.0),
                            initialBalance = o.optDouble("initialBalance", 0.0),
                            dailyDdPct = o.optDouble("dailyDdPct", 3.0),
                            dailyDdLimit = o.optDouble("dailyDdLimit", 0.0),
                            dailyDdLeft = o.optDouble("dailyDdLeft", 0.0),
                            maxLossLimit = o.optDouble("maxLossLimit", 0.0),
                            maxDdFloor = o.optDouble("maxDdFloor", 0.0),
                            maxDdLeft = o.optDouble("maxDdLeft", 0.0),
                            bufferPct = o.optDouble("bufferPct", 0.0),
                            targetRulePct = o.optDouble("targetRulePct", 6.0),
                            netFromStart = o.optDouble("netFromStart", 0.0),
                            targetGoal = o.optDouble("targetGoal", 0.0),
                            toTargetUsd = o.optDouble("toTargetUsd", 0.0),
                            targetPct = o.optDouble("targetPct", 0.0),
                            positions = pos,
                            orders = ords
                        )
                    )
                }
            }
            Mt5AccountsOverview(
                totalBalance = root.optDouble("totalBalance", 0.0),
                totalEquity = root.optDouble("totalEquity", 0.0),
                totalFloatingPnl = root.optDouble("totalFloatingPnl", 0.0),
                totalTodayRealizedNet = root.optDouble("totalTodayRealizedNet", 0.0),
                totalInitialBalance = root.optDouble("totalInitialBalance", 0.0),
                totalDailyDdLeft = root.optDouble("totalDailyDdLeft", 0.0),
                totalMaxDdLeft = root.optDouble("totalMaxDdLeft", 0.0),
                totalPositions = root.optInt("totalPositions", 0),
                totalOrders = root.optInt("totalOrders", 0),
                connectedCount = root.optInt("connectedCount", 0),
                configuredTotal = root.optInt("configuredTotal", 4),
                allSynced = root.optBoolean("allSynced", false),
                accounts = accounts
            )
        }
    }

private fun money(v: Double, showSign: Boolean = true): String {
    val absVal = kotlin.math.abs(v)
    val base = String.format(Locale.US, "$%,.2f", absVal)
    return when {
        v < 0 -> "-$base"
        showSign && v > 0 -> "+$base"
        else -> base
    }
}

private fun compactMoney(v: Double): String {
    val absVal = kotlin.math.abs(v)
    val sign = if (v < 0) "-" else ""
    return when {
        absVal >= 100_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, absVal / 1000.0)
        absVal >= 1_000.0 -> String.format(Locale.US, "%s$%.2fK", sign, absVal / 1000.0)
        else -> String.format(Locale.US, "%s$%.0f", sign, absVal)
    }
}

@Composable
fun Mt5AccountsOverviewSection(cfg: Mt5MetaApiConfig) {
    val lab = LocalLabColors.current
    var overview by remember { mutableStateOf<Mt5AccountsOverview?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var selectedSlot by rememberSaveable { mutableStateOf("master_5k") }

    LaunchedEffect(cfg.localBridgeUrl, cfg.token, refreshNonce) {
        while (isActive) {
            loading = overview == null
            val res = fetchAccountsOverview(cfg)
            loading = false
            res.onSuccess {
                overview = it
                errorMsg = null
            }.onFailure {
                errorMsg = it.message ?: "Failed to load accounts"
            }
            delay(5000)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Neutral Theme Hero Portfolio Card
        val ov = overview
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = lab.panelElevated,
            border = BorderStroke(1.dp, lab.subtleBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "FUNDED PORTFOLIO",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = lab.textSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ov != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = (if (ov.totalTodayRealizedNet >= 0) lab.bullish else lab.bearish).copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, (if (ov.totalTodayRealizedNet >= 0) lab.bullish else lab.bearish).copy(alpha = 0.40f))
                            ) {
                                Text(
                                    "${money(ov.totalTodayRealizedNet)} TODAY",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ov.totalTodayRealizedNet >= 0) lab.bullish else lab.bearish,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        IconButton(onClick = { refreshNonce++ }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh accounts", tint = lab.accentCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Text(
                    if (ov != null) money(ov.totalEquity, false) else if (loading) "Syncing…" else "$0.00",
                    fontFamily = MonoFont,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (ov != null && ov.totalEquity < ov.totalBalance) lab.bearish else lab.textPrimary
                )

                if (ov != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${ov.connectedCount}/${ov.configuredTotal} synced • ${ov.totalPositions} open • ${ov.totalOrders} pend",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = if (ov.allSynced) lab.bullish else lab.warningAmber
                        )
                        Text(
                            "Float ${money(ov.totalFloatingPnl)}",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ov.totalFloatingPnl >= 0) lab.bullish else lab.bearish
                        )
                    }
                    HorizontalDivider(color = lab.subtleBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Daily DD Left ${money(ov.totalDailyDdLeft, false)}",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = lab.textSecondary
                        )
                        Text(
                            "Max DD Left ${money(ov.totalMaxDdLeft, false)}",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = lab.accentCyan
                        )
                    }
                }
                errorMsg?.let {
                    Text(it, fontSize = 11.sp, color = lab.bearish, fontFamily = MonoFont)
                }
            }
        }

        // 2. Neutral Account Bubbles (Live Day P&L + Full Balance)
        val accounts = ov?.accounts.orEmpty()
        if (accounts.isNotEmpty()) {
            Text(
                "ACCOUNTS LIVE P&L (TAP BUBBLE FOR DETAILS)",
                fontFamily = MonoFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = lab.textSecondary,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            val orderedAccounts = remember(accounts) {
                accounts.sortedBy { a ->
                    when {
                        a.slot == "100k_1" || a.label.contains("#1") -> 0
                        a.slot == "100k_2" || a.label.contains("#2") -> 1
                        a.slot == "5k" || a.label.startsWith("5K") -> 2
                        a.slot == "10k" || a.label.startsWith("10K") -> 3
                        else -> 4
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                orderedAccounts.forEachIndexed { idx, acc ->
                    val isSel = selectedSlot == acc.slot || (orderedAccounts.none { it.slot == selectedSlot } && idx == 0)
                    val liveDayPnl = acc.todayRealizedNet + acc.floatingPnl
                    val pnlCol = when {
                        liveDayPnl > 0.005 -> lab.bullish
                        liveDayPnl < -0.005 -> lab.bearish
                        else -> lab.textSecondary
                    }
                    val borderCol = when {
                        acc.status in listOf("MISSING_TRADE", "LOT_MISMATCH", "EXTRA_TRADE") -> lab.bearish
                        isSel -> lab.accentCyan
                        else -> lab.subtleBorder
                    }
                    val shortTitle = when {
                        acc.slot == "100k_1" || acc.label.contains("#1") -> "100K₁"
                        acc.slot == "100k_2" || acc.label.contains("#2") -> "100K₂"
                        acc.slot == "5k" || acc.label.startsWith("5K") -> "5K"
                        acc.slot == "10k" || acc.label.startsWith("10K") -> "10K"
                        else -> acc.label.substringBefore(" ").take(6)
                    }
                    val multTag = when {
                        acc.isMaster || acc.slot == "5k" -> "M"
                        kotlin.math.abs(acc.multiplier - acc.multiplier.toInt()) < 0.01 -> "${acc.multiplier.toInt()}x"
                        else -> String.format(Locale.US, "%.1fx", acc.multiplier)
                    }
                    val pnlLabel = when {
                        kotlin.math.abs(liveDayPnl) >= 1000.0 -> compactMoney(liveDayPnl)
                        liveDayPnl >= 0.005 -> String.format(Locale.US, "+$%.0f", liveDayPnl)
                        liveDayPnl <= -0.005 -> String.format(Locale.US, "-$%.0f", kotlin.math.abs(liveDayPnl))
                        else -> "$0"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSel) lab.panelElevated else lab.panelBg,
                            border = BorderStroke(if (isSel) 1.8.dp else 1.dp, borderCol),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 4.dp, end = 2.dp)
                                .clip(CircleShape)
                                .clickable { selectedSlot = acc.slot }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(2.dp)
                            ) {
                                Text(shortTitle, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = lab.textPrimary, maxLines = 1)
                                Text(pnlLabel, fontFamily = MonoFont, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = pnlCol, maxLines = 1)
                                Text(money(acc.balance, false), fontFamily = MonoFont, fontSize = 8.sp, color = lab.textSecondary, maxLines = 1)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = lab.panelBg,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Text(
                                multTag,
                                fontFamily = MonoFont,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) lab.accentCyan else lab.textSecondary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            // 3. Focused Account Card (Idea 4: Real Daily DD, Max DD Floor/Buffer & Payout Target Meter, Neutral Theme)
            val focusedAcc = orderedAccounts.firstOrNull { it.slot == selectedSlot } ?: orderedAccounts.first()
            val badgeColor = when (focusedAcc.status) {
                "MASTER" -> lab.accentCyan
                "SYNCED" -> lab.bullish
                "MISSING_TRADE", "LOT_MISMATCH", "EXTRA_TRADE" -> lab.bearish
                "STALE" -> lab.warningAmber
                else -> lab.textSecondary
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = lab.panelElevated,
                border = BorderStroke(1.dp, lab.subtleBorder),
                modifier = Modifier.fillMaxWidth().animateContentSize()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(focusedAcc.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lab.textPrimary)
                            Text(
                                "#${focusedAcc.login} • ${focusedAcc.server}${focusedAcc.ageSec?.let { " • ${it}s ago" } ?: ""}",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = lab.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                focusedAcc.status.replace('_', ' '),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }

                    if (focusedAcc.status == "NOT_CONFIGURED") {
                        Text(
                            "Add Investor credentials to ~/.btclab_accounts.json and run scripts/start_readonly_accounts.sh.",
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("BALANCE", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                Text(money(focusedAcc.balance, false), fontFamily = MonoFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("EQUITY", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                Text(
                                    money(focusedAcc.equity, false),
                                    fontFamily = MonoFont,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (focusedAcc.equity >= focusedAcc.balance) lab.bullish else lab.bearish
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("TODAY", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                Text(
                                    money(focusedAcc.todayRealizedNet),
                                    fontFamily = MonoFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (focusedAcc.todayRealizedNet >= 0) lab.bullish else lab.bearish
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("FLOAT", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                Text(
                                    money(focusedAcc.floatingPnl),
                                    fontFamily = MonoFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (focusedAcc.floatingPnl >= 0) lab.bullish else lab.bearish
                                )
                            }
                        }

                        // Real Prop-Firm Guardrails & Profit Target (Idea 4)
                        HorizontalDivider(color = lab.subtleBorder)
                        var resetSec by remember { mutableLongStateOf(0L) }
                        LaunchedEffect(Unit) {
                            val brokerZone = java.time.ZoneOffset.ofHours(2) // FundingPips 00:00 EET (03:30 IST)
                            while (isActive) {
                                val nowB = java.time.ZonedDateTime.now(brokerZone)
                                val nextMid = nowB.toLocalDate().plusDays(1).atStartOfDay(brokerZone)
                                resetSec = java.time.Duration.between(nowB, nextMid).seconds.coerceAtLeast(0L)
                                delay(1000L)
                            }
                        }
                        val resetLbl = String.format(
                            Locale.US,
                            "%02d:%02d:%02d",
                            resetSec / 3600L,
                            (resetSec % 3600L) / 60L,
                            resetSec % 60L
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("DAILY DD LEFT (${focusedAcc.dailyDdPct.toInt()}%)", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                    Text(
                                        money(focusedAcc.dailyDdLeft, false),
                                        fontFamily = MonoFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (focusedAcc.dailyDdLeft >= focusedAcc.dailyDdLimit * 0.5) lab.bullish else lab.warningAmber
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("MAX DD FLOOR", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                    Text(money(focusedAcc.maxDdFloor, false), fontFamily = MonoFont, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lab.textPrimary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("TARGET (${focusedAcc.targetRulePct.toInt()}%)", fontFamily = MonoFont, fontSize = 9.sp, color = lab.textMuted)
                                    Text(money(focusedAcc.targetGoal, false), fontFamily = MonoFont, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lab.accentCyan)
                                }
                            }
                            val bufFrac = (focusedAcc.bufferPct / 100.0).toFloat().coerceIn(0f, 1f)
                            val bufCol = when {
                                focusedAcc.bufferPct >= 60.0 -> lab.bullish
                                focusedAcc.bufferPct >= 30.0 -> lab.warningAmber
                                else -> lab.bearish
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "DD Buffer: ${money(focusedAcc.maxDdLeft, false)} (${focusedAcc.bufferPct}%)",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = bufCol
                                )
                                Text(
                                    "Resets $resetLbl",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.textSecondary
                                )
                            }
                            Text(
                                if (focusedAcc.toTargetUsd <= 0.0) "Target Hit!"
                                else "To Target: ${money(focusedAcc.toTargetUsd, false)} (${focusedAcc.targetPct}%)",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = lab.textSecondary
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(lab.panelBg)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(bufFrac)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(bufCol)
                                )
                            }
                        }

                        if (focusedAcc.positions.isNotEmpty() || focusedAcc.orders.isNotEmpty()) {
                            HorizontalDivider(color = lab.subtleBorder)
                            focusedAcc.positions.forEach { p ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${p.symbol} ${p.side} ${String.format(Locale.US, "%.2f", p.volume)} @ ${p.openPrice}",
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        color = if (p.side == "BUY") lab.bullish else lab.bearish
                                    )
                                    Text(
                                        money(p.profit),
                                        fontFamily = MonoFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (p.profit >= 0) lab.bullish else lab.bearish
                                    )
                                }
                            }
                            focusedAcc.orders.forEach { o ->
                                Text(
                                    "Pending: ${o.symbol} ${o.side} ${String.format(Locale.US, "%.2f", o.volume)} @ ${o.price}",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.warningAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
