package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.Mt5MetaApiConfig
import com.btcusdt.lab.ui.components.KpiCard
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
    val positions: List<Mt5MultiPos>,
    val orders: List<Mt5MultiOrder>
)

data class Mt5AccountsOverview(
    val totalBalance: Double,
    val totalEquity: Double,
    val totalFloatingPnl: Double,
    val totalTodayRealizedNet: Double,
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

@Composable
fun Mt5AccountsOverviewSection(cfg: Mt5MetaApiConfig) {
    val lab = LocalLabColors.current
    var overview by remember { mutableStateOf<Mt5AccountsOverview?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }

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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Portfolio Totals Card
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
            border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "All Funded Accounts",
                            style = MaterialTheme.typography.titleSmall,
                            color = lab.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        val ov = overview
                        Text(
                            if (ov != null) "${ov.connectedCount}/${ov.configuredTotal} live • ${ov.totalPositions} open • ${ov.totalOrders} pending"
                            else if (loading) "Loading…" else "Waiting for bridge",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    }
                    IconButton(onClick = { refreshNonce++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh accounts", tint = lab.accentCyan)
                    }
                }
                val ov = overview
                if (ov != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("Total Bal", money(ov.totalBalance, false), valueColor = lab.textPrimary, modifier = Modifier.weight(1f))
                        KpiCard("Total Eq", money(ov.totalEquity, false), valueColor = if (ov.totalEquity >= ov.totalBalance) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpiCard("Floating", money(ov.totalFloatingPnl), valueColor = if (ov.totalFloatingPnl >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                        KpiCard("Today Net", money(ov.totalTodayRealizedNet), valueColor = if (ov.totalTodayRealizedNet >= 0) lab.bullish else lab.bearish, modifier = Modifier.weight(1f))
                    }
                }
                errorMsg?.let {
                    Text(it, fontSize = 11.sp, color = lab.bearish, fontFamily = MonoFont)
                }
            }
        }

        // Per-account cards
        overview?.accounts?.forEach { acc ->
            val badgeColor = when (acc.status) {
                "MASTER" -> lab.accentCyan
                "SYNCED" -> lab.bullish
                "MISSING_TRADE", "LOT_MISMATCH", "EXTRA_TRADE" -> lab.bearish
                "STALE" -> lab.warningAmber
                else -> lab.textSecondary
            }
            val badgeBg = badgeColor.copy(alpha = 0.14f)
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = lab.panelElevated),
                border = BorderStroke(1.dp, if (acc.status in listOf("MISSING_TRADE", "LOT_MISMATCH")) lab.bearish.copy(alpha = 0.6f) else lab.subtleBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                acc.label,
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = lab.textPrimary
                            )
                            Text(
                                buildString {
                                    if (acc.login.isNotBlank()) append("#${acc.login} • ")
                                    append(acc.server)
                                    acc.ageSec?.let { append(" • ${it}s ago") }
                                },
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = lab.textSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBg,
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                        ) {
                            Text(
                                acc.status.replace('_', ' '),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeColor
                            )
                        }
                    }

                    if (acc.status == "NOT_CONFIGURED") {
                        Text(
                            "Add read-only Investor login/password to ~/.btclab_accounts.json and run scripts/start_readonly_accounts.sh.",
                            fontSize = 11.sp,
                            color = lab.textSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Bal ${money(acc.balance, false)}", fontFamily = MonoFont, fontSize = 11.sp, color = lab.textPrimary)
                            Text("Eq ${money(acc.equity, false)}", fontFamily = MonoFont, fontSize = 11.sp, color = if (acc.equity >= acc.balance) lab.bullish else lab.bearish)
                            Text("Float ${money(acc.floatingPnl)}", fontFamily = MonoFont, fontSize = 11.sp, color = if (acc.floatingPnl >= 0) lab.bullish else lab.bearish)
                        }
                        if (acc.positions.isNotEmpty()) {
                            HorizontalDivider(color = lab.subtleBorder)
                            acc.positions.forEach { p ->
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
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (p.profit >= 0) lab.bullish else lab.bearish
                                    )
                                }
                            }
                        }
                        if (acc.orders.isNotEmpty()) {
                            acc.orders.forEach { o ->
                                Text(
                                    "Pending: ${o.symbol} ${o.side} ${String.format(Locale.US, "%.2f", o.volume)} @ ${o.price}",
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    color = lab.warningAmber
                                )
                            }
                        }
                        if (acc.positions.isEmpty() && acc.orders.isEmpty()) {
                            Text("No open trades or pending orders.", fontSize = 11.sp, color = lab.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
