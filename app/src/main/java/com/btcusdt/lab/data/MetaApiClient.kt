package com.btcusdt.lab.data

import com.btcusdt.lab.model.Mt5AccountInfo
import com.btcusdt.lab.model.Mt5AutoEvent
import com.btcusdt.lab.model.Mt5AutoPlan
import com.btcusdt.lab.model.Mt5AutoRunner
import com.btcusdt.lab.model.Mt5AutoStatus
import com.btcusdt.lab.model.Mt5RunnerZoneRule
import com.btcusdt.lab.model.Mt5ParkedOrder
import com.btcusdt.lab.model.Mt5BridgeHealth
import com.btcusdt.lab.model.Mt5DealHistory
import com.btcusdt.lab.model.Mt5MetaApiConfig
import com.btcusdt.lab.model.Mt5PendingOrder
import com.btcusdt.lab.model.Mt5Position
import com.btcusdt.lab.model.Mt5Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.temporal.ChronoUnit

class MetaApiClient {

    private fun baseUrl(cfg: Mt5MetaApiConfig): String {
        if (cfg.useLocalBridge) {
            return cfg.localBridgeUrl.trim().trimEnd('/')
        }
        val region = cfg.region.trim().ifEmpty { "new-york" }
        val accountId = URLEncoder.encode(cfg.accountId.trim(), "UTF-8")
        return "https://mt-client-api-v1.$region.agiliumtrade.ai/users/current/accounts/$accountId"
    }

    private fun request(
        urlStr: String,
        token: String,
        method: String = "GET",
        jsonBody: JSONObject? = null
    ): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("auth-token", token.trim())
            if (jsonBody != null) {
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
        }
        try {
            if (jsonBody != null) {
                conn.outputStream.bufferedWriter().use { it.write(jsonBody.toString()) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(body).optString("message").ifBlank { body } }.getOrDefault(body)
                error("HTTP $code: ${msg.take(220)}")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchSnapshot(cfg: Mt5MetaApiConfig, historyDays: Int = 30): Mt5Snapshot = withContext(Dispatchers.IO) {
        if (cfg.useLocalBridge) {
            val url = cfg.localBridgeUrl.trim().trimEnd('/')
            if (url.isBlank()) return@withContext Mt5Snapshot(error = "Enter your Mac Local Bridge URL (e.g. http://192.168.1.18:8095).")
            val res = request("$url/mt5/state", cfg.token)
            if (res.isFailure) {
                return@withContext Mt5Snapshot(error = res.exceptionOrNull()?.message ?: "Failed to reach local MT5 bridge")
            }
            val root = JSONObject(res.getOrThrow())
            val accJson = root.optJSONObject("account")
            val account = accJson?.let {
                Mt5AccountInfo(
                    broker = it.optString("broker", ""),
                    server = it.optString("server", ""),
                    name = it.optString("name", ""),
                    login = it.opt("login")?.toString() ?: "",
                    currency = it.optString("currency", "USD"),
                    balance = it.optDouble("balance", 0.0),
                    equity = it.optDouble("equity", 0.0),
                    margin = it.optDouble("margin", 0.0),
                    freeMargin = it.optDouble("freeMargin", 0.0),
                    leverage = it.optInt("leverage", 0),
                    tradeAllowed = it.optBoolean("tradeAllowed", false)
                )
            }
            val positions = parsePositions(root.optJSONArray("positions") ?: JSONArray())
            val orders = parseOrders(root.optJSONArray("orders") ?: JSONArray())
            val deals = parseDeals(root.optJSONArray("deals") ?: JSONArray())
            val ageSec = root.optInt("stateAgeSec", 0)
            val staleErr = if (ageSec > 20) "MT5 EA state stale (${ageSec}s old) — check MetaTrader 5 & Algo Trading on Mac" else null
            val qObj = root.optJSONObject("quote")
            val qBid = qObj?.optDouble("bid", 0.0)?.takeIf { it > 0.0 }
                ?: positions.firstOrNull { it.symbol.equals(cfg.brokerSymbol, ignoreCase = true) }?.currentPrice
            val qAsk = qObj?.optDouble("ask", 0.0)?.takeIf { it > 0.0 } ?: qBid
            val liveSpreads = buildMap<String, Double> {
                root.optJSONObject("quotes")?.let { qs ->
                    listOf("BTCUSD" to "BTCUSDT", "XAUUSD" to "XAUUSD", "NAS100" to "NAS100").forEach { (mt5Key, appKey) ->
                        qs.optJSONObject(mt5Key)?.let { item ->
                            val sp = item.optDouble("spreadPts", -1.0)
                            val b = item.optDouble("bid", 0.0)
                            val a = item.optDouble("ask", 0.0)
                            val finalSp = if (sp >= 0.0) sp else if (b > 0.0 && a >= b) (a - b) else -1.0
                            if (finalSp >= 0.0) put(appKey, (kotlin.math.round(finalSp * 100.0) / 100.0))
                        }
                    }
                }
            }
            return@withContext Mt5Snapshot(
                account = account,
                positions = positions,
                orders = orders,
                deals = deals,
                lastSyncMs = System.currentTimeMillis(),
                error = staleErr,
                quoteBid = qBid,
                quoteAsk = qAsk,
                liveSpreads = liveSpreads
            )
        }
        if (cfg.token.isBlank() || cfg.accountId.isBlank()) {
            return@withContext Mt5Snapshot(error = "Enter your MetaApi Auth Token and Account ID.")
        }
        val base = baseUrl(cfg)
        val tok = cfg.token

        val accRes = request("$base/account-information", tok)
        if (accRes.isFailure) {
            return@withContext Mt5Snapshot(error = accRes.exceptionOrNull()?.message ?: "Failed to connect to MetaApi")
        }
        val accJson = JSONObject(accRes.getOrThrow())
        val account = Mt5AccountInfo(
            broker = accJson.optString("broker", ""),
            server = accJson.optString("server", ""),
            name = accJson.optString("name", ""),
            login = accJson.opt("login")?.toString() ?: "",
            currency = accJson.optString("currency", "USD"),
            balance = accJson.optDouble("balance", 0.0),
            equity = accJson.optDouble("equity", 0.0),
            margin = accJson.optDouble("margin", 0.0),
            freeMargin = accJson.optDouble("freeMargin", 0.0),
            leverage = accJson.optInt("leverage", 0),
            tradeAllowed = accJson.optBoolean("tradeAllowed", false)
        )

        val positions = request("$base/positions", tok).getOrNull()?.let { raw ->
            parsePositions(JSONArray(raw))
        } ?: emptyList()

        val orders = request("$base/orders", tok).getOrNull()?.let { raw ->
            parseOrders(JSONArray(raw))
        } ?: emptyList()

        val endIso = Instant.now().plus(1, ChronoUnit.HOURS).toString()
        val startIso = Instant.now().minus(historyDays.toLong().coerceIn(1, 365), ChronoUnit.DAYS).toString()
        val deals = request(
            "$base/history-deals/time/${URLEncoder.encode(startIso, "UTF-8")}/${URLEncoder.encode(endIso, "UTF-8")}",
            tok
        ).getOrNull()?.let { raw ->
            parseDeals(JSONArray(raw)).reversed()
        } ?: emptyList()

        Mt5Snapshot(
            account = account,
            positions = positions,
            orders = orders,
            deals = deals,
            lastSyncMs = System.currentTimeMillis(),
            error = null
        )
    }

    private fun tradeUrl(cfg: Mt5MetaApiConfig): String =
        if (cfg.useLocalBridge) "${baseUrl(cfg)}/mt5/trade" else "${baseUrl(cfg)}/trade"

    private fun parsePositions(arr: JSONArray): List<Mt5Position> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Mt5Position(
            id = o.optString("id", ""),
            symbol = o.optString("symbol", ""),
            type = o.optString("type", ""),
            volume = o.optDouble("volume", 0.0),
            openPrice = o.optDouble("openPrice", 0.0),
            currentPrice = o.optDouble("currentPrice", o.optDouble("openPrice", 0.0)),
            stopLoss = if (o.has("stopLoss") && !o.isNull("stopLoss") && o.optDouble("stopLoss") > 0.0) o.optDouble("stopLoss") else null,
            takeProfit = if (o.has("takeProfit") && !o.isNull("takeProfit") && o.optDouble("takeProfit") > 0.0) o.optDouble("takeProfit") else null,
            profit = o.optDouble("profit", 0.0),
            swap = o.optDouble("swap", 0.0),
            commission = o.optDouble("commission", 0.0),
            time = o.optString("brokerTime", o.optString("time", "")),
            comment = o.optString("comment", "")
        )
    }

    private fun parseOrders(arr: JSONArray): List<Mt5PendingOrder> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Mt5PendingOrder(
            id = o.optString("id", ""),
            symbol = o.optString("symbol", ""),
            type = o.optString("type", ""),
            volume = o.optDouble("volume", 0.0),
            openPrice = o.optDouble("openPrice", 0.0),
            stopLoss = if (o.has("stopLoss") && !o.isNull("stopLoss") && o.optDouble("stopLoss") > 0.0) o.optDouble("stopLoss") else null,
            takeProfit = if (o.has("takeProfit") && !o.isNull("takeProfit") && o.optDouble("takeProfit") > 0.0) o.optDouble("takeProfit") else null,
            time = o.optString("brokerTime", o.optString("time", ""))
        )
    }

    private fun parseDeals(arr: JSONArray): List<Mt5DealHistory> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Mt5DealHistory(
            id = o.optString("id", ""),
            positionId = o.optString("positionId", ""),
            symbol = o.optString("symbol", ""),
            type = o.optString("type", ""),
            entryType = o.optString("entryType", ""),
            volume = o.optDouble("volume", 0.0),
            price = o.optDouble("price", 0.0),
            profit = o.optDouble("profit", 0.0),
            commission = o.optDouble("commission", 0.0),
            swap = o.optDouble("swap", 0.0),
            time = o.optString("brokerTime", o.optString("time", ""))
        )
    }

    suspend fun placeOrder(
        cfg: Mt5MetaApiConfig,
        actionType: String,
        symbol: String,
        volume: Double,
        openPrice: Double? = null,
        stopLoss: Double? = null,
        takeProfit: Double? = null,
        comment: String = "BTC Lab"
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", actionType)
            put("symbol", symbol.trim())
            put("volume", volume)
            if (openPrice != null && openPrice > 0.0) put("openPrice", openPrice)
            if (stopLoss != null && stopLoss > 0.0) put("stopLoss", stopLoss)
            if (takeProfit != null && takeProfit > 0.0) put("takeProfit", takeProfit)
            if (comment.isNotBlank()) put("comment", comment.take(31))
        }
        request(tradeUrl(cfg), cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun closePosition(
        cfg: Mt5MetaApiConfig,
        positionId: String,
        volume: Double
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "POSITION_CLOSE_ID")
            put("positionId", positionId)
            put("volume", volume)
        }
        request(tradeUrl(cfg), cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun cancelOrder(
        cfg: Mt5MetaApiConfig,
        orderId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "ORDER_CANCEL")
            put("orderId", orderId)
        }
        request(tradeUrl(cfg), cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun modifyPosition(
        cfg: Mt5MetaApiConfig,
        positionId: String,
        stopLoss: Double?,
        takeProfit: Double?
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "POSITION_MODIFY")
            put("positionId", positionId)
            if (stopLoss != null && stopLoss > 0.0) put("stopLoss", stopLoss)
            if (takeProfit != null && takeProfit > 0.0) put("takeProfit", takeProfit)
        }
        request(tradeUrl(cfg), cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun modifyOrder(
        cfg: Mt5MetaApiConfig,
        orderId: String,
        openPrice: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ): Result<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("actionType", "ORDER_MODIFY")
            put("orderId", orderId)
            put("openPrice", openPrice)
            if (stopLoss != null && stopLoss > 0.0) put("stopLoss", stopLoss)
            if (takeProfit != null && takeProfit > 0.0) put("takeProfit", takeProfit)
        }
        request(tradeUrl(cfg), cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun discoverLatestTunnelUrl(topic: String): String? = withContext(Dispatchers.IO) {
        val clean = topic.trim()
        if (clean.isBlank()) return@withContext null
        val res = request("https://ntfy.sh/$clean/json?poll=1&since=24h", token = "")
        if (res.isFailure) return@withContext null
        var latestUrl: String? = null
        val regex = Regex("https://[a-z0-9-]+\\.trycloudflare\\.com")
        res.getOrThrow().lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@forEach
            runCatching {
                val obj = JSONObject(trimmed)
                if (obj.optString("title") == "BTC Lab MT5 Tunnel") {
                    val msg = obj.optString("message", "")
                    val m = regex.find(msg)
                    if (m != null) latestUrl = m.value
                }
            }
        }
        latestUrl
    }

    suspend fun fetchAutoStatus(cfg: Mt5MetaApiConfig): Mt5AutoStatus? = withContext(Dispatchers.IO) {
        if (!cfg.useLocalBridge) return@withContext null
        val url = cfg.localBridgeUrl.trim().trimEnd('/')
        if (url.isBlank()) return@withContext null
        val res = request("$url/mt5/auto/status", cfg.token)
        if (res.isFailure) return@withContext null
        runCatching {
            val root = JSONObject(res.getOrThrow())
            val c = root.optJSONObject("config") ?: JSONObject()
            val s = root.optJSONObject("state") ?: JSONObject()
            val plansObj = s.optJSONObject("plans") ?: JSONObject()
            val plans = mutableListOf<Mt5AutoPlan>()
            for (k in plansObj.keys()) {
                val p = plansObj.optJSONObject(k) ?: continue
                plans += Mt5AutoPlan(
                    zone = p.optString("zone", k),
                    side = p.optString("side", ""),
                    orderType = p.optString("orderType", ""),
                    entry = p.optDouble("entry", 0.0),
                    sl = p.optDouble("sl", 0.0),
                    tp = p.optDouble("tp", 0.0),
                    lots = p.optDouble("lots", 0.0),
                    estRiskUsd = p.optDouble("estRiskUsd", 0.0),
                    comment = p.optString("comment", ""),
                    aiScore = if (p.has("aiScore")) p.optInt("aiScore") else null,
                    aiGrade = p.optString("aiGrade", ""),
                    aiReason = p.optString("aiReason", "")
                )
            }
            val placedArr = s.optJSONArray("placedZones") ?: JSONArray()
            val placed = (0 until placedArr.length()).map { placedArr.optString(it) }
            val parkedList = mutableListOf<Mt5ParkedOrder>()
            val runnerStatesObj = s.optJSONObject("runnerStates") ?: JSONObject()
            for (rk in runnerStatesObj.keys()) {
                val rs = runnerStatesObj.optJSONObject(rk) ?: continue
                val rPlans = rs.optJSONObject("plans") ?: JSONObject()
                val pzArr = rs.optJSONArray("parkedZones") ?: JSONArray()
                for (pi in 0 until pzArr.length()) {
                    val zk = pzArr.optString(pi)
                    val p = rPlans.optJSONObject(zk) ?: continue
                    parkedList += Mt5ParkedOrder(
                        zone = p.optString("zone", zk),
                        side = p.optString("side", ""),
                        orderType = p.optString("orderType", ""),
                        entry = p.optDouble("entry", 0.0),
                        sl = p.optDouble("sl", 0.0),
                        tp = p.optDouble("tp", 0.0),
                        lots = p.optDouble("lots", 0.0),
                        estRiskUsd = p.optDouble("estRiskUsd", 0.0),
                        comment = p.optString("comment", ""),
                        reason = "Margin Parked (>0.5% away)",
                        aiScore = if (p.has("aiScore")) p.optInt("aiScore") else null,
                        aiGrade = p.optString("aiGrade", ""),
                        aiReason = p.optString("aiReason", "")
                    )
                }
                val npObj = rs.optJSONObject("newsPausedZones") ?: JSONObject()
                for (zk in npObj.keys()) {
                    val p = npObj.optJSONObject(zk) ?: continue
                    parkedList += Mt5ParkedOrder(
                        zone = p.optString("zone", zk),
                        side = p.optString("side", ""),
                        orderType = p.optString("orderType", ""),
                        entry = p.optDouble("entry", 0.0),
                        sl = p.optDouble("sl", 0.0),
                        tp = p.optDouble("tp", 0.0),
                        lots = p.optDouble("lots", 0.0),
                        estRiskUsd = p.optDouble("estRiskUsd", 0.0),
                        comment = p.optString("comment", ""),
                        reason = "USD News Blackout",
                        aiScore = if (p.has("aiScore")) p.optInt("aiScore") else null,
                        aiGrade = p.optString("aiGrade", ""),
                        aiReason = p.optString("aiReason", "")
                    )
                }
            }
            val evArr = s.optJSONArray("events") ?: JSONArray()
            val events = (0 until evArr.length()).mapNotNull { i ->
                val e = evArr.optJSONObject(i) ?: return@mapNotNull null
                Mt5AutoEvent(
                    timeIst = e.optString("timeIst", ""),
                    kind = e.optString("kind", ""),
                    message = e.optString("message", "")
                )
            }
            val runArr = c.optJSONArray("runners") ?: JSONArray()
            val parkFar = c.optBoolean("parkFarLimits", true)
            val armPct = c.optDouble("limitArmPct", 0.5)
            val beBufPts = c.optDouble("beBufferPts", 0.0)
            val newsOn = c.optBoolean("newsBlackoutOn", false)
            val runners = (0 until runArr.length()).mapNotNull { i ->
                val r = runArr.optJSONObject(i) ?: return@mapNotNull null
                val rType = r.optString("strategyType", "FOUR_ZONE")
                val rRisk = r.optDouble("riskUsd", c.optDouble("riskUsd", 7.5))
                val sp = r.optJSONObject("strategySpec")
                val zoneRules = mutableListOf<Mt5RunnerZoneRule>()
                val rulesLines = mutableListOf<String>()
                var parsedExclHours = emptySet<Int>()
                var parsedExclDays = emptySet<String>()
                if (sp != null) {
                    val exclDaysArr = sp.optJSONArray("excludedWeekdays")
                    val exclDays = if (exclDaysArr != null) (0 until exclDaysArr.length()).mapNotNull { j ->
                        exclDaysArr.optString(j).takeIf { it.isNotBlank() }
                    } else emptyList()
                    val exclWknd = sp.optBoolean("excludeWeekends", true)
                    val allDays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    val exclSet = exclDays.map { it.take(3).lowercase() }.toMutableSet()
                    if (exclWknd) { exclSet.add("sat"); exclSet.add("sun") }
                    parsedExclDays = exclSet
                    val activeDays = allDays.filter { it.take(3).lowercase() !in exclSet }
                    val riskFmt = if (rRisk % 1.0 == 0.0) "$${rRisk.toInt()}" else "$${"%.2f".format(rRisk)}"
                    val risk10x = if ((rRisk * 10) % 1.0 == 0.0) "$${(rRisk * 10).toInt()}" else "$${"%.2f".format(rRisk * 10)}"
                    rulesLines += "Sizing: $riskFmt/trade ($5K MT5) → $risk10x (10x) • 0.01 lot floor"
                    rulesLines += "Days: ${activeDays.joinToString(", ")} (Skip: ${if (exclSet.isEmpty()) "None" else allDays.filter { it.take(3).lowercase() in exclSet }.joinToString(", ")})"
                    val exclHrsArr = sp.optJSONArray("excludedHours")
                    val exclHrs = if (exclHrsArr != null) (0 until exclHrsArr.length()).map { j -> exclHrsArr.optInt(j, -1) }.filter { it in 0..23 }.sorted() else emptyList()
                    parsedExclHours = exclHrs.toSet()
                    if (exclHrs.isNotEmpty()) {
                        rulesLines += "Skip Hours (IST): ${exclHrs.joinToString(", ") { h -> "%02d:00–%02d:00".format(h, (h + 1) % 24) }}"
                    }

                    if (rType == "FOUR_ZONE") {
                        val zsArr = sp.optJSONArray("zoneSpecs")
                        if (zsArr != null) {
                            for (j in 0 until zsArr.length()) {
                                val z = zsArr.optJSONObject(j) ?: continue
                                zoneRules += Mt5RunnerZoneRule(
                                    zone = z.optString("zone", ""),
                                    isBuy = z.optBoolean("isBuy", true),
                                    enabled = z.optBoolean("enabled", true),
                                    entryRatio = z.optDouble("entryRatio", 0.0),
                                    stopRatio = z.optDouble("stopRatio", 0.0),
                                    targetRatio = z.optDouble("targetRatio", 0.0),
                                    beRatio = z.optDouble("beRatio", 1.5),
                                    partialPct = z.optDouble("partialPct", 0.0),
                                    partialR = z.optDouble("partialR", 1.0),
                                    bufferPoints = z.optDouble("bufferPoints", sp.optDouble("bufferPoints", 0.0))
                                )
                            }
                        }
                        rulesLines += "Session: 10:30–12:30 IST Gap • Arm 12:30 IST"
                        rulesLines += "Expiries: Cancel pending & parked 04:30 IST • Carry close 12:30 IST"
                        val parkTxt = if (parkFar) "Park >${armPct}% away" else "Park OFF"
                        rulesLines += "Execution: OCA 1-at-a-time • $parkTxt • Same-bar BE guard • BE buf $beBufPts"
                        rulesLines += "News Blackout: ${if (newsOn) "ON" else "OFF"} • Return side: LIMIT/STOP"
                    } else {
                        val inp = sp.optJSONObject("pineInputs")
                        if (inp != null) {
                            val keys = inp.keys()
                            val pairs = mutableListOf<String>()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                pairs += "$k=${inp.opt(k)}"
                            }
                            if (pairs.isNotEmpty()) {
                                rulesLines += "Inputs: ${pairs.joinToString(" • ")}"
                            }
                        }
                    }
                }
                Mt5AutoRunner(
                    id = r.optString("id", ""),
                    name = r.optString("name", ""),
                    strategyType = rType,
                    enabled = r.optBoolean("enabled", true),
                    dryRun = r.optBoolean("dryRun", true),
                    riskUsd = rRisk,
                    schedule = r.optString("schedule", ""),
                    zoneRules = zoneRules,
                    rulesLines = rulesLines,
                    excludedHours = parsedExclHours,
                    excludedWeekdays = parsedExclDays
                )
            }
            Mt5AutoStatus(
                armed = c.optBoolean("armed", true),
                dryRun = c.optBoolean("dryRun", true),
                riskUsd = c.optDouble("riskUsd", 10.0),
                strategyName = s.optString("strategyName", c.optJSONObject("strategySpec")?.optString("name") ?: "P05 Four-Zone (B & C)"),
                sessionId = s.optString("sessionId", ""),
                phase = s.optString("phase", ""),
                tokyoHigh = if (s.has("tokyoHigh") && !s.isNull("tokyoHigh")) s.optDouble("tokyoHigh") else null,
                tokyoLow = if (s.has("tokyoLow") && !s.isNull("tokyoLow")) s.optDouble("tokyoLow") else null,
                tokyoRange = if (s.has("tokyoRange") && !s.isNull("tokyoRange")) s.optDouble("tokyoRange") else null,
                runners = runners,
                plans = plans.sortedBy { it.zone },
                placedZones = placed,
                parkedOrders = parkedList,
                events = events,
                lastUpdateUtc = s.optString("lastUpdateUtc", ""),
                lastError = if (s.has("lastError") && !s.isNull("lastError")) s.optString("lastError") else null,
                newsBlackoutActive = s.optJSONObject("newsBlackout")?.optBoolean("active", false) ?: false,
                newsBlackoutTitle = s.optJSONObject("newsBlackout")?.optString("title", "") ?: "",
                newsBlackoutEndsAtMs = s.optJSONObject("newsBlackout")?.optLong("endsAtMs", 0L) ?: 0L
            )
        }.getOrNull()
    }

    suspend fun updateAutoConfig(
        cfg: Mt5MetaApiConfig,
        armed: Boolean? = null,
        dryRun: Boolean? = null,
        riskUsd: Double? = null,
        triggerSync: Boolean = false,
        strategySpec: JSONObject? = null,
        strategySpecs: org.json.JSONArray? = null,
        toggleRunner: JSONObject? = null,
        removeRunnerId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!cfg.useLocalBridge) return@withContext Result.failure(IllegalStateException("Local Bridge required"))
        val url = cfg.localBridgeUrl.trim().trimEnd('/')
        val body = JSONObject().apply {
            if (armed != null) put("armed", armed)
            if (dryRun != null) put("dryRun", dryRun)
            if (riskUsd != null) put("riskUsd", riskUsd)
            if (triggerSync) put("syncRequestedAt", System.currentTimeMillis())
            if (strategySpec != null) put("strategySpec", strategySpec)
            if (strategySpecs != null) put("strategySpecs", strategySpecs)
            if (toggleRunner != null) put("toggleRunner", toggleRunner)
            if (removeRunnerId != null) put("removeRunner", removeRunnerId)
        }
        request("$url/mt5/auto/config", cfg.token, method = "POST", jsonBody = body)
    }

    suspend fun analyzeWithAi(
        cfg: Mt5MetaApiConfig,
        task: String,
        payload: JSONObject
    ): Result<com.btcusdt.lab.model.AiAnalyzeResult> = withContext(Dispatchers.IO) {
        if (!cfg.useLocalBridge) return@withContext Result.failure(IllegalStateException("Local Bridge required for AI"))
        val url = cfg.localBridgeUrl.trim().trimEnd('/')
        val body = JSONObject().put("task", task).put("payload", payload)
        request("$url/mt5/ai/analyze", cfg.token, method = "POST", jsonBody = body).map { raw ->
            val obj = JSONObject(raw)
            com.btcusdt.lab.model.AiAnalyzeResult(
                ok = obj.optBoolean("ok", false),
                provider = obj.optString("provider", ""),
                text = obj.optString("text", ""),
                pineCode = obj.optString("pineCode", "")
            )
        }
    }

    suspend fun saveGeminiKey(cfg: Mt5MetaApiConfig, apiKey: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!cfg.useLocalBridge) return@withContext Result.failure(IllegalStateException("Local Bridge required"))
        val url = cfg.localBridgeUrl.trim().trimEnd('/')
        val body = JSONObject().put("apiKey", apiKey.trim())
        request("$url/mt5/ai/config", cfg.token, method = "POST", jsonBody = body).map { raw ->
            JSONObject(raw).optBoolean("configured", false)
        }
    }

    suspend fun fetchBridgeHealth(cfg: Mt5MetaApiConfig): Mt5BridgeHealth = withContext(Dispatchers.IO) {
        if (!cfg.useLocalBridge || cfg.localBridgeUrl.isBlank()) {
            return@withContext Mt5BridgeHealth(diagnostic = "Mac bridge URL not set")
        }
        val url = cfg.localBridgeUrl.trim().trimEnd('/')
        val conn = (java.net.URL("$url/mt5/health").openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 5_000
            if (cfg.token.isNotBlank()) setRequestProperty("auth-token", cfg.token)
        }
        return@withContext try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream.bufferedReader().readText()
            val j = JSONObject(body)
            val age = if (j.has("stateAgeSeconds") && !j.isNull("stateAgeSeconds")) j.optDouble("stateAgeSeconds") else null
            val algo = j.optBoolean("algoTradingEnabled", false)
            val term = j.optBoolean("terminalConnected", false)
            val healthy = j.optBoolean("healthy", false)
            val diag = when {
                healthy -> "OK (${age?.let { "${it.toInt()}s lag" } ?: "fresh"})"
                !j.optBoolean("stateFileExists", false) -> "MT5 EA state file missing — attach BtcLabMt5Bridge EA"
                age != null && age > 60.0 -> "MT5 EA Stale (${age.toInt()}s old) — check Wine/MT5 terminal"
                !algo -> "MT5 Algo Trading is OFF — enable before formation!"
                !term -> "MT5 disconnected from broker server"
                else -> "Mac MT5 unhealthy (HTTP $code)"
            }
            Mt5BridgeHealth(
                healthy = healthy,
                bridgeOnline = j.optBoolean("bridgeOnline", true),
                stateFileExists = j.optBoolean("stateFileExists", false),
                stateAgeSeconds = age,
                algoTradingEnabled = algo,
                terminalConnected = term,
                serverTimeMs = j.optLong("serverTimeMs", System.currentTimeMillis()),
                diagnostic = diag
            )
        } catch (e: Exception) {
            Mt5BridgeHealth(diagnostic = "Mac Bridge Offline — ${e.message ?: "unreachable"}")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchBridgeCandles(
        cfg: Mt5MetaApiConfig,
        symbol: String,
        stepMinutes: Int = 1,
        limit: Int = 30_000
    ): Result<List<com.btcusdt.lab.model.Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!cfg.useLocalBridge || cfg.localBridgeUrl.isBlank()) error("Bridge URL not configured")
            val url = cfg.localBridgeUrl.trim().trimEnd('/')
            val conn = (java.net.URL("$url/mt5/candles?symbol=$symbol&step=$stepMinutes&limit=$limit").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 20_000
                if (cfg.token.isNotBlank()) setRequestProperty("auth-token", cfg.token)
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream.bufferedReader().readText()
                if (code !in 200..299) error("HTTP $code: $body")
                val payload = JSONObject(body)
                require(payload.optString("source") == "mt5_ea") {
                    "MT5 candle feed unavailable; bridge returned ${payload.optString("source", "unknown")}"
                }
                require(payload.optString("symbol") == symbol) { "MT5 candle symbol mismatch" }
                val arr = payload.optJSONArray("bars") ?: JSONArray()
                val out = ArrayList<com.btcusdt.lab.model.Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val b = arr.optJSONObject(i) ?: continue
                    val ts = b.optLong("openMs", 0L)
                    val o = b.optDouble("open", 0.0)
                    val h = b.optDouble("high", 0.0)
                    val l = b.optDouble("low", 0.0)
                    val c = b.optDouble("close", 0.0)
                    if (ts > 0L && ts % 60_000L == 0L && o > 0.0 && h >= maxOf(o, c) && l > 0.0 && l <= minOf(o, c)) {
                        out.add(com.btcusdt.lab.model.Candle(ts, o, h, l, c, b.optDouble("volume", 0.0), stepMinutes, false))
                    }
                }
                out.sortedBy { it.openTimeMs }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun fetchBridgeLiveBar(cfg: Mt5MetaApiConfig, symbol: String): Result<com.btcusdt.lab.model.Candle> = withContext(Dispatchers.IO) {
        runCatching {
            require(cfg.useLocalBridge && cfg.localBridgeUrl.isNotBlank())
            val url = cfg.localBridgeUrl.trim().trimEnd('/')
            val conn = (URL("$url/mt5/candles?symbol=$symbol&step=1&limit=1").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                if (cfg.token.isNotBlank()) setRequestProperty("auth-token", cfg.token)
            }
            try {
                require(conn.responseCode == 200) { "MT5 live bar unavailable" }
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                require(j.optString("source") == "mt5_ea" && j.optString("server") == "FundingPips-SIM1" && j.optString("symbol") == symbol)
                val b = j.optJSONObject("liveBar") ?: error("MT5 live bar missing")
                val t = b.getLong("openMs")
                val o = b.getDouble("open"); val h = b.getDouble("high")
                val l = b.getDouble("low"); val c = b.getDouble("close")
                require(t % 60_000L == 0L && o > 0 && h >= maxOf(o, c) && l > 0 && l <= minOf(o, c))
                com.btcusdt.lab.model.Candle(t, o, h, l, c, b.optDouble("volume", 0.0), 1, true)
            } finally { conn.disconnect() }
        }
    }
}
