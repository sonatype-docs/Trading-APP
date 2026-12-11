package com.btcusdt.lab.data

import android.content.Context
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.FourZoneMatrixConfig
import com.btcusdt.lab.model.JournalEdgeComponents
import com.btcusdt.lab.model.JournalEdgeScore
import com.btcusdt.lab.model.LiquiditySweepCandidateResult
import com.btcusdt.lab.model.LiquiditySweepMatrixConfig
import com.btcusdt.lab.model.MatrixRunLogEntry
import com.btcusdt.lab.model.MatrixScriptOption
import com.btcusdt.lab.model.NoWickCandidateResult
import com.btcusdt.lab.model.NoWickPeriodMetrics
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickRiskAudit
import com.btcusdt.lab.model.NoWickSearchConfig
import com.btcusdt.lab.model.OptimizerCandidate
import com.btcusdt.lab.model.ParameterStabilityRow
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.SweepCandidateResult
import com.btcusdt.lab.model.SweepMatrixConfig
import com.btcusdt.lab.model.ZoneParamConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Persistent on-device cache & run logger for all Matrix sweeps.
 * Keys each run by a deterministic SHA-256 signature of (scriptKind, symbol, archiveEndMs, params)
 * so identical re-runs return immediately from disk.
 */
class MatrixRunCache(private val context: Context) {

    private val dir: File by lazy { File(context.filesDir, "matrix_runs").apply { mkdirs() } }
    private val indexFile: File by lazy { File(dir, "index.json") }

    companion object {
        private val IST_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm 'IST'").withZone(ZoneId.of("Asia/Kolkata"))

        fun sha16(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return "fundingpips_v1_" + digest.take(8).joinToString("") { "%02x".format(it) }
        }

        fun signatureNoWick(symbol: String, archiveEndMs: Long, c: NoWickSearchConfig): String {
            val raw = "NO_WICK|$symbol|$archiveEndMs|${c.riskUsdt}|${c.dailyLossLimit}|${c.overallLossLimit}|${c.capital}|" +
                "${c.allowedFrom}|${c.allowedTo}|${c.exactHoursOnly}|${c.tradingSlots}|${c.budget}|${c.finalists}|${c.holdoutCount}|" +
                "${c.seed}|${c.minTradesPerMonth}|${c.commissionPercent}|${c.slippageTicks}|${c.spreadPoints}|" +
                "${c.timeframesRange}|${c.capsRange}|${c.rrRange}|${c.stopsRange}|${c.atrRange}|${c.beRange}|${c.windowsRange}|" +
                "${c.modesRange}|${c.filtersRange}|${c.directionRange}|${c.emaPairsRange}|${c.levelsRange}|${c.wickTicksRange}|" +
                "${c.daysRange}|${c.levelsInSessionRange}|${c.priceSideRange}|${c.atrRegimeFilter}|${c.atrMinPct}|${c.atrMaxPct}|${c.newsBlackoutOn}"
            return sha16(raw)
        }

        fun signatureFib(symbol: String, archiveEndMs: Long, c: FourZoneMatrixConfig): String {
            val raw = "FIB_ABCD|$symbol|$archiveEndMs|${c.includeA}|${c.includeB}|${c.includeC}|${c.includeD}|" +
                "${c.zoneAEntries}|${c.zoneASls}|${c.zoneATps}|${c.zoneBEntries}|${c.zoneBSls}|${c.zoneBTps}|" +
                "${c.zoneCEntries}|${c.zoneCSls}|${c.zoneCTps}|${c.zoneDEntries}|${c.zoneDSls}|${c.zoneDTps}|" +
                "${c.beRange}|${c.bufferRange}|${c.riskUsdt}|${c.commissionPercent}|${c.spreadPoints}|${c.budget}|" +
                "${c.minTokyoRangePct}|${c.maxGapTokyoRatio}|${c.maxGapRangePct}|${c.useTokyoFib}"
            return sha16(raw)
        }

        fun signatureSweep(symbol: String, archiveEndMs: Long, c: SweepMatrixConfig): String {
            val raw = "EMA_SWEEP|$symbol|$archiveEndMs|${c.timeframesRange}|${c.emaRange}|${c.rrRange}|${c.bufferRange}|" +
                "${c.directionsRange}|${c.trailModesRange}|${c.beRange}|${c.sessionWindowsRange}|${c.weekdaysOnlyRange}|" +
                "${c.dailyCapRange}|${c.pendExpiryBarsRange}|${c.minRiskAtrRange}|${c.maxRiskAtrRange}|" +
                "${c.riskUsdt}|${c.commissionPercent}|${c.spreadPoints}|${c.budget}"
            return sha16(raw)
        }

        fun signatureLiquiditySweep(symbol: String, archiveEndMs: Long, c: LiquiditySweepMatrixConfig): String {
            val raw = "LIQ_SWEEP_V4|$symbol|$archiveEndMs|${c.startDate}|${c.endDate}|${c.timeframesRange}|${c.rrRange}|${c.strictInsideRange}|" +
                "${c.entryModesRange}|${c.pendingExpiryRange}|${c.minSweepTicksRange}|${c.directionsRange}|${c.sizingModesRange}|" +
                "${c.moveBeRange}|${c.beTriggerRRange}|${c.enableTrailRange}|${c.trailStartRRange}|${c.trailingDistRange}|" +
                "${c.useTrendFilterRange}|${c.trendTimeframesRange}|${c.trendEmaLengthsRange}|${c.sessionFiltersRange}|${c.dailyMaxLossesRange}|" +
                "${c.orderQuantity}|${c.riskPerTrade}|${c.quantityStep}|${c.useIntrabar1m}|${c.weekdaysOnly}|${c.tickSize}|${c.commissionPercent}|${c.spreadPoints}|${c.budget}"
            return sha16(raw)
        }
    }

    fun listRuns(): List<MatrixRunLogEntry> = runCatching {
        if (!indexFile.exists()) return emptyList()
        val arr = JSONArray(indexFile.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (!o.optString("signature").startsWith("fundingpips_v1_")) return@mapNotNull null
            val kind = MatrixScriptOption.entries.firstOrNull { it.name == o.optString("scriptKind") } ?: return@mapNotNull null
            MatrixRunLogEntry(
                signature = o.optString("signature"),
                scriptKind = kind,
                symbol = o.optString("symbol"),
                timestampIst = o.optString("timestampIst"),
                combosCount = o.optInt("combosCount"),
                bestName = o.optString("bestName"),
                bestPf = o.optDouble("bestPf"),
                bestNet = o.optDouble("bestNet"),
                bestWr = o.optDouble("bestWr"),
                durationMs = o.optLong("durationMs")
            )
        }
    }.getOrDefault(emptyList())

    private fun saveIndex(entries: List<MatrixRunLogEntry>) {
        val arr = JSONArray()
        entries.take(50).forEach { e ->
            arr.put(
                JSONObject()
                    .put("signature", e.signature)
                    .put("scriptKind", e.scriptKind.name)
                    .put("symbol", e.symbol)
                    .put("timestampIst", e.timestampIst)
                    .put("combosCount", e.combosCount)
                    .put("bestName", e.bestName)
                    .put("bestPf", e.bestPf)
                    .put("bestNet", e.bestNet)
                    .put("bestWr", e.bestWr)
                    .put("durationMs", e.durationMs)
            )
        }
        indexFile.writeText(arr.toString())
    }

    private fun recordEntry(entry: MatrixRunLogEntry) {
        val updated = listOf(entry) + listRuns().filterNot { it.signature == entry.signature }
        saveIndex(updated)
    }

    fun deleteRun(signature: String): List<MatrixRunLogEntry> {
        runCatching { File(dir, "$signature.json").delete() }
        val updated = listRuns().filterNot { it.signature == signature }
        saveIndex(updated)
        return updated
    }

    fun hasRun(signature: String): Boolean = File(dir, "$signature.json").exists()

    // --- Fib ABCD Cache ---
    fun saveFibRun(
        signature: String,
        symbol: String,
        combosCount: Int,
        durationMs: Long,
        results: List<OptimizerCandidate>
    ): List<MatrixRunLogEntry> {
        val arr = JSONArray()
        results.forEach { c -> arr.put(encodeOptCandidate(c)) }
        File(dir, "$signature.json").writeText(JSONObject().put("results", arr).toString())
        val best = results.firstOrNull()
        recordEntry(
            MatrixRunLogEntry(
                signature = signature,
                scriptKind = MatrixScriptOption.FIB_ABCD,
                symbol = symbol,
                timestampIst = IST_FMT.format(Instant.now()),
                combosCount = combosCount,
                bestName = best?.name ?: "None",
                bestPf = best?.all?.pf ?: 0.0,
                bestNet = best?.all?.pnl ?: 0.0,
                bestWr = best?.all?.winRate ?: 0.0,
                durationMs = durationMs
            )
        )
        return listRuns()
    }

    fun loadFibRun(signature: String): List<OptimizerCandidate>? = runCatching {
        val f = File(dir, "$signature.json")
        if (!f.exists()) return null
        val arr = JSONObject(f.readText()).getJSONArray("results")
        (0 until arr.length()).map { decodeOptCandidate(arr.getJSONObject(it)) }
    }.getOrNull()

    // --- EMA Sweep Cache ---
    fun saveSweepRun(
        signature: String,
        symbol: String,
        combosCount: Int,
        durationMs: Long,
        results: List<SweepCandidateResult>
    ): List<MatrixRunLogEntry> {
        val arr = JSONArray()
        results.forEach { c -> arr.put(encodeSweepCandidate(c)) }
        File(dir, "$signature.json").writeText(JSONObject().put("results", arr).toString())
        val best = results.firstOrNull()
        recordEntry(
            MatrixRunLogEntry(
                signature = signature,
                scriptKind = MatrixScriptOption.EMA_SWEEP,
                symbol = symbol,
                timestampIst = IST_FMT.format(Instant.now()),
                combosCount = combosCount,
                bestName = best?.name ?: "None",
                bestPf = best?.all?.pf ?: 0.0,
                bestNet = best?.all?.pnl ?: 0.0,
                bestWr = best?.all?.winRate ?: 0.0,
                durationMs = durationMs
            )
        )
        return listRuns()
    }

    fun loadSweepRun(signature: String): List<SweepCandidateResult>? = runCatching {
        val f = File(dir, "$signature.json")
        if (!f.exists()) return null
        val arr = JSONObject(f.readText()).getJSONArray("results")
        (0 until arr.length()).map { decodeSweepCandidate(arr.getJSONObject(it)) }
    }.getOrNull()

    // --- Liquidity Sweep Cache ---
    fun saveLiquiditySweepRun(
        signature: String,
        symbol: String,
        combosCount: Int,
        durationMs: Long,
        results: List<LiquiditySweepCandidateResult>
    ): List<MatrixRunLogEntry> {
        val arr = JSONArray()
        results.forEach { c ->
            arr.put(
                JSONObject()
                    .put("rank", c.rank).put("name", c.name).put("tf", c.timeframeMinutes)
                    .put("rr", c.rewardRisk).put("strict", c.strictInside).put("entryMode", c.entryMode)
                    .put("expiry", c.pendingExpiry).put("ticks", c.minSweepTicks).put("dir", c.directionMode)
                    .put("sizingMode", c.sizingMode).put("orderQty", c.orderQuantity).put("riskPerTrade", c.riskPerTrade)
                    .put("moveBe", c.moveStopToBreakEven).put("beR", c.breakEvenTriggerR)
                    .put("enTrail", c.enableTrailingStop).put("trStart", c.trailStartR).put("trDist", c.trailingDistance)
                    .put("useTrend", c.useTrendFilter).put("trendTf", c.trendTimeframeMinutes).put("trendEma", c.trendEmaLength)
                    .put("all", encodeSnap(c.all)).put("train", encodeSnap(c.train))
                    .put("validation", encodeSnap(c.validation)).put("holdout", encodeSnap(c.holdout))
            )
        }
        File(dir, "$signature.json").writeText(JSONObject().put("results", arr).toString())
        val best = results.firstOrNull()
        recordEntry(
            MatrixRunLogEntry(
                signature = signature,
                scriptKind = MatrixScriptOption.LIQUIDITY_SWEEP,
                symbol = symbol,
                timestampIst = IST_FMT.format(Instant.now()),
                combosCount = combosCount,
                bestName = best?.name ?: "None",
                bestPf = best?.all?.pf ?: 0.0,
                bestNet = best?.all?.pnl ?: 0.0,
                bestWr = best?.all?.winRate ?: 0.0,
                durationMs = durationMs
            )
        )
        return listRuns()
    }

    fun loadLatestLiquiditySweepRun(symbol: String): Pair<MatrixRunLogEntry, List<LiquiditySweepCandidateResult>>? = runCatching {
        val entry = listRuns().firstOrNull {
            it.scriptKind == MatrixScriptOption.LIQUIDITY_SWEEP && it.symbol.equals(symbol, ignoreCase = true)
        } ?: return null
        val results = loadLiquiditySweepRun(entry.signature) ?: return null
        entry to results
    }.getOrNull()

    fun loadLiquiditySweepRun(signature: String): List<LiquiditySweepCandidateResult>? = runCatching {
        val f = File(dir, "$signature.json")
        if (!f.exists()) return null
        val arr = JSONObject(f.readText()).getJSONArray("results")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LiquiditySweepCandidateResult(
                rank = o.optInt("rank"), name = o.optString("name"), timeframeMinutes = o.optInt("tf"),
                rewardRisk = o.optDouble("rr"), strictInside = o.optBoolean("strict"),
                entryMode = o.optString("entryMode", "Stop order on wick break"),
                pendingExpiry = o.optInt("expiry"), minSweepTicks = o.optInt("ticks"),
                directionMode = o.optString("dir", "BOTH"),
                sizingMode = o.optString("sizingMode", "Fixed quantity"),
                orderQuantity = o.optDouble("orderQty", 0.10),
                riskPerTrade = o.optDouble("riskPerTrade", 100.0),
                moveStopToBreakEven = o.optBoolean("moveBe", false),
                breakEvenTriggerR = o.optDouble("beR", 1.0),
                enableTrailingStop = o.optBoolean("enTrail", false),
                trailStartR = o.optDouble("trStart", 1.0),
                trailingDistance = o.optDouble("trDist", 1.0),
                useTrendFilter = o.optBoolean("useTrend"), trendTimeframeMinutes = o.optInt("trendTf", 60),
                trendEmaLength = o.optInt("trendEma", 100),
                all = decodeSnap(o.getJSONObject("all")), train = decodeSnap(o.getJSONObject("train")),
                validation = decodeSnap(o.getJSONObject("validation")), holdout = decodeSnap(o.getJSONObject("holdout"))
            )
        }
    }.getOrNull()

    // --- No-Wick Cache ---
    fun saveNoWickRun(
        signature: String,
        symbol: String,
        combosCount: Int,
        durationMs: Long,
        candidates: List<NoWickCandidateResult>,
        combined: List<CombinedPresetResult>
    ): List<MatrixRunLogEntry> {
        val cArr = JSONArray()
        candidates.forEach { cArr.put(encodeNoWickCandidate(it)) }
        File(dir, "$signature.json").writeText(JSONObject().put("candidates", cArr).toString())
        val best = candidates.firstOrNull()
        recordEntry(
            MatrixRunLogEntry(
                signature = signature,
                scriptKind = MatrixScriptOption.NO_WICK,
                symbol = symbol,
                timestampIst = IST_FMT.format(Instant.now()),
                combosCount = combosCount,
                bestName = best?.preset?.id ?: "#${best?.rank ?: 1}",
                bestPf = best?.full?.profitFactor ?: best?.profitFactor ?: 0.0,
                bestNet = best?.full?.net ?: best?.netPnl ?: 0.0,
                bestWr = best?.full?.winRate ?: best?.winRate ?: 0.0,
                durationMs = durationMs
            )
        )
        return listRuns()
    }

    fun loadNoWickRun(signature: String): List<NoWickCandidateResult>? = runCatching {
        val f = File(dir, "$signature.json")
        if (!f.exists()) return null
        val arr = JSONObject(f.readText()).getJSONArray("candidates")
        (0 until arr.length()).map { decodeNoWickCandidate(arr.getJSONObject(it)) }
    }.getOrNull()

    // --- JSON Codecs ---
    private fun encodeSnap(s: PeriodMetricSnapshot) = JSONObject()
        .put("trades", s.trades).put("pnl", s.pnl).put("wins", s.wins).put("losses", s.losses)
        .put("flat", s.flat).put("maxWins", s.maxWins).put("maxLosses", s.maxLosses)
        .put("dd", s.dd).put("pf", s.pf).put("winRate", s.winRate)

    private fun decodeSnap(o: JSONObject) = PeriodMetricSnapshot(
        trades = o.optInt("trades"), pnl = o.optDouble("pnl"), wins = o.optInt("wins"), losses = o.optInt("losses"),
        flat = o.optInt("flat"), maxWins = o.optInt("maxWins"), maxLosses = o.optInt("maxLosses"),
        dd = o.optDouble("dd"), pf = o.optDouble("pf"), winRate = o.optDouble("winRate")
    )

    private fun encodeOptCandidate(c: OptimizerCandidate): JSONObject {
        val zArr = JSONArray()
        c.zones.forEach { z ->
            zArr.put(
                JSONObject().put("zone", z.zone).put("isBuy", z.isBuy).put("enabled", z.enabled)
                    .put("entryRatio", z.entryRatio).put("stopRatio", z.stopRatio).put("targetRatio", z.targetRatio)
                    .put("breakEvenR", z.breakEvenR).put("expiryMinutes", z.expiryMinutes)
                    .put("partialPercent", z.partialPercent).put("partialR", z.partialR).put("maxGapPct", z.maxGapPct)
            )
        }
        return JSONObject()
            .put("rank", c.rank).put("name", c.name).put("buffer", c.buffer).put("breakEvenR", c.breakEvenR)
            .put("carryMode", c.carryMode)
            .put("all", encodeSnap(c.all)).put("train", encodeSnap(c.train))
            .put("validation", encodeSnap(c.validation)).put("holdout", encodeSnap(c.holdout))
            .put("zones", zArr)
    }

    private fun decodeOptCandidate(o: JSONObject): OptimizerCandidate {
        val zArr = o.optJSONArray("zones") ?: JSONArray()
        val zones = (0 until zArr.length()).map { i ->
            val z = zArr.getJSONObject(i)
            ZoneParamConfig(
                zone = z.optString("zone"), isBuy = z.optBoolean("isBuy"), enabled = z.optBoolean("enabled"),
                entryRatio = z.optDouble("entryRatio"), stopRatio = z.optDouble("stopRatio"), targetRatio = z.optDouble("targetRatio"),
                breakEvenR = z.optDouble("breakEvenR"), expiryMinutes = z.optInt("expiryMinutes", 960),
                partialPercent = z.optInt("partialPercent", 0), partialR = z.optDouble("partialR", 1.0),
                maxGapPct = z.optDouble("maxGapPct", 0.0)
            )
        }
        return OptimizerCandidate(
            rank = o.optInt("rank"), name = o.optString("name"), buffer = o.optDouble("buffer"),
            breakEvenR = o.optDouble("breakEvenR"), carryMode = o.optString("carryMode"),
            all = decodeSnap(o.getJSONObject("all")), train = decodeSnap(o.getJSONObject("train")),
            validation = decodeSnap(o.getJSONObject("validation")), holdout = decodeSnap(o.getJSONObject("holdout")),
            exitCounts = emptyMap(), extraBpsPnl = null, zones = zones
        )
    }

    private fun encodeSweepCandidate(c: SweepCandidateResult) = JSONObject()
        .put("rank", c.rank).put("name", c.name).put("tf", c.timeframeMinutes).put("ema", c.emaLen)
        .put("rr", c.rr).put("buf", c.bufferPts).put("dir", c.directionMode).put("trail", c.trailMode)
        .put("beR", c.beR).put("sess", c.sessionWindow).put("wd", c.weekdaysOnly)
        .put("cap", c.dailyCap).put("exp", c.pendExpiryBars).put("minAtr", c.minRiskAtr).put("maxAtr", c.maxRiskAtr)
        .put("all", encodeSnap(c.all)).put("train", encodeSnap(c.train))
        .put("validation", encodeSnap(c.validation)).put("holdout", encodeSnap(c.holdout))

    private fun decodeSweepCandidate(o: JSONObject) = SweepCandidateResult(
        rank = o.optInt("rank"), name = o.optString("name"), timeframeMinutes = o.optInt("tf"),
        emaLen = o.optInt("ema"), rr = o.optDouble("rr"), bufferPts = o.optDouble("buf"),
        directionMode = o.optString("dir", "BOTH"), trailMode = o.optString("trail", "ALWAYS"),
        beR = o.optDouble("beR", 0.0), sessionWindow = o.optString("sess", "ALL"),
        weekdaysOnly = o.optBoolean("wd", false), dailyCap = o.optInt("cap", 0),
        pendExpiryBars = o.optInt("exp", 0), minRiskAtr = o.optDouble("minAtr", 0.0), maxRiskAtr = o.optDouble("maxAtr", 0.0),
        all = decodeSnap(o.getJSONObject("all")), train = decodeSnap(o.getJSONObject("train")),
        validation = decodeSnap(o.getJSONObject("validation")), holdout = decodeSnap(o.getJSONObject("holdout"))
    )

    private fun encodeNoWickMetrics(m: NoWickPeriodMetrics?): JSONObject? = m?.let {
        JSONObject().put("periodName", it.periodName).put("trades", it.trades)
            .put("beCount", it.beCount).put("net", it.net).put("brokerNet", it.brokerNet).put("winRate", it.winRate)
            .put("pf", it.profitFactor).put("dd", it.brokerDrawdown).put("streak", it.losingStreak)
            .put("posMo", it.positiveMonths).put("compMo", it.completeMonths).put("posFrac", it.positiveFraction)
            .put("maxDay", it.maxEntriesPerDay).put("avgDay", it.averagePerActiveDay).put("feasible", it.feasible)
    }

    private fun decodeNoWickMetrics(o: JSONObject?): NoWickPeriodMetrics? = o?.let {
        NoWickPeriodMetrics(
            periodName = it.optString("periodName"),
            positiveMonths = it.optInt("posMo"),
            completeMonths = it.optInt("compMo"),
            positiveFraction = it.optDouble("posFrac"),
            net = it.optDouble("net"),
            brokerNet = it.optDouble("brokerNet"),
            brokerDrawdown = it.optDouble("dd"),
            winRate = it.optDouble("winRate"),
            profitFactor = it.optDouble("pf"),
            losingStreak = it.optInt("streak"),
            trades = it.optInt("trades"),
            beCount = it.optInt("beCount"),
            maxEntriesPerDay = it.optInt("maxDay"),
            averagePerActiveDay = it.optDouble("avgDay"),
            feasible = it.optBoolean("feasible", true),
            reasons = emptyList(),
            edge = JournalEdgeScore(0.0, JournalEdgeComponents(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
            curve = emptyList(),
            monthlyRows = emptyList(),
            hourlyRows = emptyList()
        )
    }

    private fun encodeNoWickCandidate(c: NoWickCandidateResult): JSONObject {
        val o = JSONObject()
            .put("rank", c.rank).put("tf", c.timeframeMinutes).put("sh", c.startHourIst).put("eh", c.endHourIst)
            .put("cap", c.dailyCap).put("trades", c.trades).put("wins", c.wins).put("losses", c.losses)
            .put("be", c.beCount).put("wr", c.winRate).put("pf", c.profitFactor).put("net", c.netPnl)
            .put("dd", c.maxDrawdown).put("posMo", c.positiveMonths).put("compMo", c.completeMonths)
            .put("posFrac", c.positiveFraction).put("feasible", c.audit.feasible)
        encodeNoWickMetrics(c.train)?.let { o.put("train", it) }
        encodeNoWickMetrics(c.validation)?.let { o.put("val", it) }
        encodeNoWickMetrics(c.holdout)?.let { o.put("hold", it) }
        encodeNoWickMetrics(c.full)?.let { o.put("full", it) }
        c.preset?.let { p ->
            o.put("preset", JSONObject()
                .put("id", p.id).put("step", p.step).put("cap", p.cap).put("rr", p.rr).put("stopAtr", p.stopAtr)
                .put("atrLen", p.atrLen).put("beR", p.beR).put("startHour", p.startHour).put("endHour", p.endHour)
                .put("mode", p.mode).put("filter", p.filter).put("directionEma", p.directionEma)
                .put("fastEma", p.fastEma).put("slowEma", p.slowEma).put("levels", p.levels)
                .put("wickTicks", p.wickTicks).put("days", p.days).put("levelsOnly", p.levelsOnly).put("priceSide", p.priceSide)
            )
        }
        return o
    }

    private fun decodeNoWickCandidate(o: JSONObject): NoWickCandidateResult {
        val p = o.optJSONObject("preset")?.let { po ->
            NoWickPresetParams(
                id = po.optString("id"), step = po.optInt("step"), cap = po.optInt("cap"),
                rr = po.optDouble("rr"), stopAtr = po.optDouble("stopAtr"), atrLen = po.optInt("atrLen"),
                beR = po.optDouble("beR"), startHour = po.optInt("startHour"), endHour = po.optInt("endHour"),
                mode = po.optString("mode"), filter = po.optString("filter"), directionEma = po.optInt("directionEma"),
                fastEma = po.optInt("fastEma"), slowEma = po.optInt("slowEma"), levels = po.optInt("levels"),
                wickTicks = po.optInt("wickTicks"), days = po.optString("days"),
                levelsOnly = po.optBoolean("levelsOnly"), priceSide = po.optBoolean("priceSide")
            )
        }
        return NoWickCandidateResult(
            rank = o.optInt("rank"), timeframeMinutes = o.optInt("tf"), startHourIst = o.optInt("sh"),
            endHourIst = o.optInt("eh"), dailyCap = o.optInt("cap"), trades = o.optInt("trades"),
            wins = o.optInt("wins"), losses = o.optInt("losses"), beCount = o.optInt("be"),
            winRate = o.optDouble("wr"), profitFactor = o.optDouble("pf"), netPnl = o.optDouble("net"),
            maxDrawdown = o.optDouble("dd"), positiveMonths = o.optInt("posMo"),
            completeMonths = o.optInt("compMo"), positiveFraction = o.optDouble("posFrac"),
            audit = NoWickRiskAudit(0.0, false, 0, o.optInt("cap"), o.optBoolean("feasible", true)),
            train = decodeNoWickMetrics(o.optJSONObject("train")),
            validation = decodeNoWickMetrics(o.optJSONObject("val")),
            holdout = decodeNoWickMetrics(o.optJSONObject("hold")),
            full = decodeNoWickMetrics(o.optJSONObject("full")),
            preset = p
        )
    }
}
