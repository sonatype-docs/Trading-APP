package com.btcusdt.lab.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import com.btcusdt.lab.engine.NoWickMatrixEngine
import com.btcusdt.lab.engine.FiveEmaEngine
import com.btcusdt.lab.engine.IndicatorSettings
import com.btcusdt.lab.engine.StagedMatrixOutput
import com.btcusdt.lab.model.BoxKind
import com.btcusdt.lab.model.Candle
import com.btcusdt.lab.model.CandleCorrectionRecord
import com.btcusdt.lab.model.AccountedPosition
import com.btcusdt.lab.model.AdvisorStage
import com.btcusdt.lab.model.ChartScriptAttachment
import com.btcusdt.lab.model.PositionOutcome
import com.btcusdt.lab.model.FiveEmaCandidateResult
import com.btcusdt.lab.model.FiveEmaConfig
import com.btcusdt.lab.model.SavedComboStrategy
import com.btcusdt.lab.model.ChartType
import com.btcusdt.lab.model.CombinedPresetResult
import com.btcusdt.lab.model.CustomThemePalette
import com.btcusdt.lab.model.DataProvenance
import com.btcusdt.lab.model.EquityPoint
import com.btcusdt.lab.model.JournalEdgeComponents
import com.btcusdt.lab.model.JournalEdgeScore
import com.btcusdt.lab.model.JournalNote
import com.btcusdt.lab.model.LayerVisibility
import com.btcusdt.lab.model.MarketCoverageRecord
import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.MatrixHourRow
import com.btcusdt.lab.model.MatrixMonthRow
import com.btcusdt.lab.model.NoWickBenchmarkRecord
import com.btcusdt.lab.model.PropFirmMaxLossMode
import com.btcusdt.lab.model.PropFirmSimConfig
import com.btcusdt.lab.model.PropFirmSizingBasis
import com.btcusdt.lab.model.NoWickCandidateResult
import com.btcusdt.lab.model.NoWickPeriodMetrics
import com.btcusdt.lab.model.NoWickPresetParams
import com.btcusdt.lab.model.NoWickRiskAudit
import com.btcusdt.lab.model.OptimizerCandidate
import com.btcusdt.lab.model.PackedMinuteArchive
import com.btcusdt.lab.model.ParameterStabilityRow
import com.btcusdt.lab.model.PeriodMetricSnapshot
import com.btcusdt.lab.model.PineAssetFile
import com.btcusdt.lab.model.PreTradeCase
import com.btcusdt.lab.model.PreTradeFilterSummary
import com.btcusdt.lab.model.PreservedAuditRecord
import com.btcusdt.lab.model.PriceAlert
import com.btcusdt.lab.model.RawTradeLeg
import com.btcusdt.lab.model.SavedMatrixPreset
import com.btcusdt.lab.model.SavedPineScript
import com.btcusdt.lab.model.SessionBox
import com.btcusdt.lab.model.StrategyPresetTemplate
import com.btcusdt.lab.model.StrategyRunPayload
import com.btcusdt.lab.model.ThemeMode
import com.btcusdt.lab.model.Timeframe
import com.btcusdt.lab.model.TimezoneMode
import com.btcusdt.lab.model.TokyoAlertSnapshot
import com.btcusdt.lab.model.TokyoAlertsConfig
import com.btcusdt.lab.model.TokyoZoneAlertOrder
import com.btcusdt.lab.model.VelaDrawing
import com.btcusdt.lab.model.VelaDrawingTool
import com.btcusdt.lab.model.ZoneParamConfig
import com.btcusdt.lab.model.ZonePlan
import com.btcusdt.lab.model.StrategyAdvisorResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.tukaani.xz.LZMAInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

class RepoDataLoader(private val context: Context) {

    private val prefs = context.getSharedPreferences("btc_lab_prefs", Context.MODE_PRIVATE)

    fun saveFiveEmaSelection(symbol: MarketSymbol, config: FiveEmaConfig) {
        prefs.edit()
            .putString("five_ema_selection_v1", FiveEmaEngine.encodeConfigComment(symbol, config))
            .apply()
    }

    fun loadFiveEmaSelection(): Pair<MarketSymbol, FiveEmaConfig>? {
        val raw = prefs.getString("five_ema_selection_v1", null) ?: return null
        return FiveEmaEngine.decodeConfigComment(raw)
    }

    fun saveIndicatorSettings(settings: IndicatorSettings) {
        prefs.edit().putString("indicator_settings_v1", JSONObject().apply {
            put("vwap", settings.showVwap); put("bb", settings.showBollinger); put("st", settings.showSupertrend)
            put("atr", settings.showAtrBands); put("rsi", settings.showRsi); put("macd", settings.showMacd)
            put("k", settings.showStochastic); put("custom", settings.showCustomEmas); put("sma", settings.showSma)
            put("emaLengths", JSONArray(settings.customEmaLengths)); put("smaLen", settings.smaLength)
            put("bbLen", settings.bbLength); put("bbMult", settings.bbMult); put("rsiLen", settings.rsiLength)
            put("stPeriod", settings.supertrendPeriod); put("stMult", settings.supertrendMult)
        }.toString()).apply()
    }

    fun loadIndicatorSettings(): IndicatorSettings {
        val raw = prefs.getString("indicator_settings_v1", null) ?: return IndicatorSettings()
        return runCatching {
            val o = JSONObject(raw)
            val a = o.optJSONArray("emaLengths")
            val lengths = if (a == null) listOf(5, 20, 50, 200) else (0 until a.length()).map { a.optInt(it) }.filter { it >= 2 }.ifEmpty { listOf(5, 20, 50, 200) }
            IndicatorSettings(
                showVwap = o.optBoolean("vwap"), showBollinger = o.optBoolean("bb"), showSupertrend = o.optBoolean("st"),
                showAtrBands = o.optBoolean("atr"), showRsi = o.optBoolean("rsi"), showMacd = o.optBoolean("macd"),
                showStochastic = o.optBoolean("k"), showCustomEmas = o.optBoolean("custom"), customEmaLengths = lengths,
                showSma = o.optBoolean("sma"), smaLength = o.optInt("smaLen", 20), bbLength = o.optInt("bbLen", 20),
                bbMult = o.optDouble("bbMult", 2.0), rsiLength = o.optInt("rsiLen", 14),
                supertrendPeriod = o.optInt("stPeriod", 10), supertrendMult = o.optDouble("stMult", 3.0)
            )
        }.getOrDefault(IndicatorSettings())
    }

    // --- Persisted user preferences ---

    fun loadThemeMode(): ThemeMode {
        val v = prefs.getString("theme_mode", ThemeMode.DARK_NAVY.name)
        return when (v) {
            "DARK_AMOLED" -> ThemeMode.DARK_NAVY
            "PURE_AMOLED" -> ThemeMode.PURE_AMOLED
            "LIGHT" -> ThemeMode.LIGHT
            else -> ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.DARK_NAVY
        }
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun loadTimezoneMode(): TimezoneMode {
        val v = prefs.getString("timezone_mode", TimezoneMode.IST.name)
        return TimezoneMode.entries.firstOrNull { it.name == v } ?: TimezoneMode.IST
    }

    fun saveTimezoneMode(mode: TimezoneMode) {
        prefs.edit().putString("timezone_mode", mode.name).apply()
    }

    fun loadTimeframe(): Timeframe {
        val v = prefs.getString("timeframe", Timeframe.H1.name)
        return Timeframe.entries.firstOrNull { it.name == v } ?: Timeframe.H1
    }

    fun saveTimeframe(tf: Timeframe) {
        prefs.edit().putString("timeframe", tf.name).apply()
    }

    fun loadChartType(): ChartType {
        val v = prefs.getString("chart_type", ChartType.CANDLE.name)
        return ChartType.entries.firstOrNull { it.name == v } ?: ChartType.CANDLE
    }

    fun saveChartType(type: ChartType) {
        prefs.edit().putString("chart_type", type.name).apply()
    }

    fun loadUiFocusMode(): Boolean = prefs.getBoolean("ui_focus_mode", false)

    fun saveUiFocusMode(enabled: Boolean) {
        prefs.edit().putBoolean("ui_focus_mode", enabled).apply()
    }

    fun loadLayers(): LayerVisibility {
        if (!prefs.getBoolean("layer_v2_defaults_applied", false)) {
            prefs.edit()
                .putBoolean("layer_v2_defaults_applied", true)
                .putBoolean("layer_zA", false)
                .putBoolean("layer_zB", true)
                .putBoolean("layer_zC", true)
                .putBoolean("layer_zD", false)
                .putBoolean("layer_labels", true)
                .putBoolean("layer_fills", true)
                .putBoolean("layer_rr_boxes", true)
                .putBoolean("layer_fib", true)
                .apply()
        }
        return LayerVisibility(
            showTokyo = prefs.getBoolean("layer_tokyo", true),
            showGap = prefs.getBoolean("layer_gap", true),
            showLondon = prefs.getBoolean("layer_london", true),
            showFibonacci = prefs.getBoolean("layer_fib", true),
            showZoneA = prefs.getBoolean("layer_zA", false),
            showZoneB = prefs.getBoolean("layer_zB", true),
            showZoneC = prefs.getBoolean("layer_zC", true),
            showZoneD = prefs.getBoolean("layer_zD", false),
            showLabels = prefs.getBoolean("layer_labels", true),
            showFills = prefs.getBoolean("layer_fills", true),
            showTradeMarkers = prefs.getBoolean("layer_markers", true),
            showVolume = prefs.getBoolean("layer_volume", true),
            showEmas = prefs.getBoolean("layer_emas", true),
            showAtr = prefs.getBoolean("layer_atr", true),
            atrLength = prefs.getInt("layer_atr_len", 14).coerceIn(1, 200),
            showUserDrawings = prefs.getBoolean("layer_user_drawings", true),
            showRiskRewardBoxes = prefs.getBoolean("layer_rr_boxes", true)
        )
    }

    fun saveLayers(l: LayerVisibility) {
        prefs.edit()
            .putBoolean("layer_tokyo", l.showTokyo)
            .putBoolean("layer_gap", l.showGap)
            .putBoolean("layer_london", l.showLondon)
            .putBoolean("layer_fib", l.showFibonacci)
            .putBoolean("layer_zA", l.showZoneA)
            .putBoolean("layer_zB", l.showZoneB)
            .putBoolean("layer_zC", l.showZoneC)
            .putBoolean("layer_zD", l.showZoneD)
            .putBoolean("layer_labels", l.showLabels)
            .putBoolean("layer_fills", l.showFills)
            .putBoolean("layer_markers", l.showTradeMarkers)
            .putBoolean("layer_volume", l.showVolume)
            .putBoolean("layer_emas", l.showEmas)
            .putBoolean("layer_atr", l.showAtr)
            .putInt("layer_atr_len", l.atrLength.coerceIn(1, 200))
            .putBoolean("layer_user_drawings", l.showUserDrawings)
            .putBoolean("layer_rr_boxes", l.showRiskRewardBoxes)
            .apply()
    }

    fun loadPineDraft(templateId: String): String? = prefs.getString("pine_draft_$templateId", null)

    fun savePineDraft(templateId: String, code: String) {
        prefs.edit().putString("pine_draft_$templateId", code).apply()
    }

    fun loadMt5Config(): com.btcusdt.lab.model.Mt5MetaApiConfig {
        return com.btcusdt.lab.model.Mt5MetaApiConfig(
            useLocalBridge = prefs.getBoolean("mt5_use_local", true),
            localBridgeUrl = prefs.getString("mt5_local_url", "http://192.168.1.18:8095") ?: "http://192.168.1.18:8095",
            token = prefs.getString("mt5_token", "") ?: "",
            accountId = prefs.getString("mt5_account_id", "") ?: "",
            region = prefs.getString("mt5_region", "london") ?: "london",
            brokerSymbol = prefs.getString("mt5_symbol", "BTCUSD") ?: "BTCUSD",
            allowTrading = prefs.getBoolean("mt5_allow_trading", true),
            autoRefreshSec = prefs.getInt("mt5_refresh_sec", 5)
        )
    }

    fun saveMt5Config(cfg: com.btcusdt.lab.model.Mt5MetaApiConfig) {
        prefs.edit()
            .putBoolean("mt5_use_local", cfg.useLocalBridge)
            .putString("mt5_local_url", cfg.localBridgeUrl)
            .putString("mt5_token", cfg.token)
            .putString("mt5_account_id", cfg.accountId)
            .putString("mt5_region", cfg.region)
            .putString("mt5_symbol", cfg.brokerSymbol)
            .putBoolean("mt5_allow_trading", cfg.allowTrading)
            .putInt("mt5_refresh_sec", cfg.autoRefreshSec)
            .apply()
    }

    fun saveExcludeWeekends(exclude: Boolean) {
        prefs.edit().putBoolean("exclude_weekends_v1", exclude).apply()
    }

    fun loadExcludeWeekends(): Boolean = prefs.getBoolean("exclude_weekends_v1", false)

    data class PerfTuningPrefs(
        val excludedWeekdays: Set<String> = emptySet(),
        val excludedHours: Set<Int> = emptySet(),
        val skipNewsDays: Boolean = false,
        val directionFilter: String = "BOTH",
        val slCushionR: Double = 0.0,
        val tpTrimR: Double = 0.0,
        val beMode: String = "NONE",
        val beLockTriggerR: Double = 3.0,
        val beLockProfitR: Double = 1.0
    )

    fun savePerfTuning(tuning: PerfTuningPrefs) {
        prefs.edit()
            .putStringSet("perf_excl_weekdays_v1", tuning.excludedWeekdays)
            .putString("perf_excl_hours_v1", tuning.excludedHours.sorted().joinToString(","))
            .putBoolean("perf_skip_news_v1", tuning.skipNewsDays)
            .putString("perf_dir_filter_v1", tuning.directionFilter)
            .putFloat("perf_sl_cushion_v1", tuning.slCushionR.toFloat())
            .putFloat("perf_tp_trim_v1", tuning.tpTrimR.toFloat())
            .putString("perf_be_mode_v1", tuning.beMode)
            .putFloat("perf_be_trig_v1", tuning.beLockTriggerR.toFloat())
            .putFloat("perf_be_lock_v1", tuning.beLockProfitR.toFloat())
            .apply()
    }

    fun loadPerfTuning(): PerfTuningPrefs {
        val days = prefs.getStringSet("perf_excl_weekdays_v1", emptySet())?.toSet() ?: emptySet()
        val hrs = (prefs.getString("perf_excl_hours_v1", "") ?: "")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        val skipNews = prefs.getBoolean("perf_skip_news_v1", false)
        val dir = prefs.getString("perf_dir_filter_v1", "BOTH") ?: "BOTH"
        val slC = prefs.getFloat("perf_sl_cushion_v1", 0f).toDouble()
        val tpT = prefs.getFloat("perf_tp_trim_v1", 0f).toDouble()
        val beM = prefs.getString("perf_be_mode_v1", "NONE") ?: "NONE"
        val beTr = prefs.getFloat("perf_be_trig_v1", 3f).toDouble()
        val beLk = prefs.getFloat("perf_be_lock_v1", 1f).toDouble()
        return PerfTuningPrefs(days, hrs, skipNews, dir, slC, tpT, beM, beTr, beLk)
    }

    fun saveActivePositionsCache(label: String, positions: List<AccountedPosition>) {
        runCatching {
            val arr = JSONArray()
            for (p in positions) {
                arr.put(JSONObject().apply {
                    put("id", p.id); put("zone", p.zone); put("side", p.side)
                    put("entryMs", p.entryMs); put("exitMs", p.exitMs)
                    put("entryPrice", p.entryPrice); put("exitPrice", p.exitPrice)
                    put("originalSize", p.originalSize); put("reportedPnl", p.reportedPnl)
                    put("brokerPnl", p.brokerPnl); put("outcome", p.outcome.name)
                    put("rawComment", p.rawComment); put("wr", p.isCountedInWinRate)
                    put("win", p.isWin); put("loss", p.isLoss)
                    put("mfe", p.mfe); put("mae", p.mae); put("dur", p.durationMinutes)
                    if (p.slPrice != null) put("sl", p.slPrice)
                    if (p.tpPrice != null) put("tp", p.tpPrice)
                })
            }
            val root = JSONObject().apply {
                put("label", label)
                put("positions", arr)
            }
            java.io.File(context.filesDir, "active_positions_cache_v1.json").writeText(root.toString())
        }
    }

    fun loadActivePositionsCache(expectedLabel: String): List<AccountedPosition>? {
        return runCatching {
            val f = java.io.File(context.filesDir, "active_positions_cache_v1.json")
            if (!f.exists()) return null
            val root = JSONObject(f.readText())
            if (root.optString("label") != expectedLabel) return null
            val arr = root.getJSONArray("positions")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AccountedPosition(
                    id = o.getString("id"),
                    zone = o.optString("zone", "A"),
                    side = o.getString("side"),
                    entryMs = o.getLong("entryMs"),
                    exitMs = o.getLong("exitMs"),
                    entryPrice = o.getDouble("entryPrice"),
                    exitPrice = o.getDouble("exitPrice"),
                    originalSize = o.getDouble("originalSize"),
                    reportedPnl = o.getDouble("reportedPnl"),
                    brokerPnl = o.getDouble("brokerPnl"),
                    outcome = PositionOutcome.valueOf(o.optString("outcome", "WIN")),
                    rawComment = o.optString("rawComment", ""),
                    isCountedInWinRate = o.optBoolean("wr", true),
                    isWin = o.optBoolean("win", false),
                    isLoss = o.optBoolean("loss", false),
                    mfe = o.optDouble("mfe", 0.0),
                    mae = o.optDouble("mae", 0.0),
                    legs = emptyList(),
                    durationMinutes = o.optLong("dur", 1L),
                    slPrice = if (o.has("sl")) o.getDouble("sl") else null,
                    tpPrice = if (o.has("tp")) o.getDouble("tp") else null
                )
            }
        }.getOrNull()
    }

    fun savePropFirmConfig(cfg: PropFirmSimConfig) {
        val o = JSONObject().apply {
            put("presetId", cfg.presetId)
            put("accountSize", cfg.accountSize)
            put("phasesCount", cfg.phasesCount)
            put("phase1TargetPct", cfg.phase1TargetPct)
            put("phase2TargetPct", cfg.phase2TargetPct)
            put("phase3TargetPct", cfg.phase3TargetPct)
            put("maxLossPct", cfg.maxLossPct)
            put("maxLossMode", cfg.maxLossMode.name)
            put("dailyLossPct", cfg.dailyLossPct)
            put("minTradingDays", cfg.minTradingDays)
            put("maxTradingDays", cfg.maxTradingDays)
            put("challengeFeeUsd", cfg.challengeFeeUsd)
            put("refundFeeOnPass", cfg.refundFeeOnPass)
            put("fundedTargetPayoutPct", cfg.fundedTargetPayoutPct)
            put("profitSplitPct", cfg.profitSplitPct)
            put("sizingBasis", cfg.sizingBasis.name)
            put("riskPerTradePct", cfg.riskPerTradePct)
            put("simulationsCount", cfg.simulationsCount)
            put("seed", cfg.seed)
            put("blockSize", cfg.blockSize)
            put("runRiskSweep", cfg.runRiskSweep)
            put("manualWinRatePct", cfg.manualWinRatePct)
            put("manualAvgWinR", cfg.manualAvgWinR)
            put("manualAvgLossR", cfg.manualAvgLossR)
            put("manualTradesPerDay", cfg.manualTradesPerDay)
        }
        prefs.edit().putString("prop_firm_config_v1", o.toString()).apply()
    }

    fun loadPropFirmConfig(): PropFirmSimConfig {
        val raw = prefs.getString("prop_firm_config_v1", null) ?: return PropFirmSimConfig()
        return runCatching {
            val o = JSONObject(raw)
            val def = PropFirmSimConfig()
            val mode = PropFirmMaxLossMode.entries.firstOrNull { it.name == o.optString("maxLossMode") } ?: def.maxLossMode
            val basis = PropFirmSizingBasis.entries.firstOrNull { it.name == o.optString("sizingBasis") } ?: def.sizingBasis
            def.copy(
                presetId = o.optString("presetId", def.presetId),
                accountSize = o.optDouble("accountSize", def.accountSize),
                phasesCount = o.optInt("phasesCount", def.phasesCount),
                phase1TargetPct = o.optDouble("phase1TargetPct", def.phase1TargetPct),
                phase2TargetPct = o.optDouble("phase2TargetPct", def.phase2TargetPct),
                phase3TargetPct = o.optDouble("phase3TargetPct", def.phase3TargetPct),
                maxLossPct = o.optDouble("maxLossPct", def.maxLossPct),
                maxLossMode = mode,
                dailyLossPct = o.optDouble("dailyLossPct", def.dailyLossPct),
                minTradingDays = o.optInt("minTradingDays", def.minTradingDays),
                maxTradingDays = o.optInt("maxTradingDays", def.maxTradingDays),
                challengeFeeUsd = o.optDouble("challengeFeeUsd", def.challengeFeeUsd),
                refundFeeOnPass = o.optBoolean("refundFeeOnPass", def.refundFeeOnPass),
                fundedTargetPayoutPct = o.optDouble("fundedTargetPayoutPct", def.fundedTargetPayoutPct),
                profitSplitPct = o.optDouble("profitSplitPct", def.profitSplitPct),
                sizingBasis = basis,
                riskPerTradePct = o.optDouble("riskPerTradePct", def.riskPerTradePct),
                simulationsCount = o.optInt("simulationsCount", def.simulationsCount),
                seed = o.optLong("seed", def.seed),
                blockSize = o.optInt("blockSize", def.blockSize),
                runRiskSweep = o.optBoolean("runRiskSweep", def.runRiskSweep),
                manualWinRatePct = o.optDouble("manualWinRatePct", def.manualWinRatePct),
                manualAvgWinR = o.optDouble("manualAvgWinR", def.manualAvgWinR),
                manualAvgLossR = o.optDouble("manualAvgLossR", def.manualAvgLossR),
                manualTradesPerDay = o.optDouble("manualTradesPerDay", def.manualTradesPerDay)
            )
        }.getOrDefault(PropFirmSimConfig())
    }

    fun saveChartScriptsState(scripts: List<ChartScriptAttachment>) {
        val arr = JSONArray()
        for (s in scripts) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("subtitle", s.subtitle)
                    put("kind", s.kind)
                    put("pineCode", s.pineCode)
                    put("visible", s.visible)
                    put("showStats", s.showStats)
                    put("showBoxes", s.showBoxes)
                    if (s.template != null) put("templateId", s.template.id)
                    if (s.customScriptId != null) put("customScriptId", s.customScriptId)
                    put("isMatrixPreset", s.isMatrixPreset)
                }
            )
        }
        prefs.edit().putString("chart_scripts_state_v1", arr.toString()).apply()
    }

    fun loadChartScriptsState(): List<ChartScriptAttachment>? {
        val raw = prefs.getString("chart_scripts_state_v1", null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.getJSONObject(idx)
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val tplId = o.optString("templateId").takeIf { it.isNotBlank() }
                val tpl = tplId?.let { tid -> StrategyPresetTemplate.entries.firstOrNull { it.id == tid } }
                val code = o.optString("pineCode", "")
                val parsedMatrix = if (o.optBoolean("isMatrixPreset", false) && code.isNotBlank()) {
                    NoWickMatrixEngine.parsePresetParamsFromPine(code)
                } else emptyList()
                ChartScriptAttachment(
                    id = id,
                    name = o.optString("name", id),
                    subtitle = o.optString("subtitle", ""),
                    kind = o.optString("kind", "strategy"),
                    pineCode = code,
                    visible = o.optBoolean("visible", true),
                    showStats = o.optBoolean("showStats", true),
                    showBoxes = o.optBoolean("showBoxes", true),
                    template = tpl,
                    customScriptId = o.optString("customScriptId").takeIf { it.isNotBlank() },
                    isMatrixPreset = o.optBoolean("isMatrixPreset", false) || parsedMatrix.isNotEmpty(),
                    matrixParams = parsedMatrix
                )
            }
        }.getOrNull()
    }

    // --- Vela User Chart Drawings Persistence ---

    fun loadUserDrawings(symbol: String): List<VelaDrawing> {
        val raw = prefs.getString("vela_drawings_$symbol", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.getJSONObject(idx)
                val tool = VelaDrawingTool.entries.firstOrNull { it.name == o.optString("tool") } ?: return@mapNotNull null
                VelaDrawing(
                    id = o.optString("id"),
                    symbol = o.optString("symbol", symbol),
                    tool = tool,
                    t1Ms = o.optLong("t1Ms"),
                    p1 = o.optDouble("p1"),
                    t2Ms = o.optLong("t2Ms"),
                    p2 = o.optDouble("p2"),
                    label = o.optString("label", ""),
                    createdMs = o.optLong("createdMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }


    fun saveUserDrawings(symbol: String, drawings: List<VelaDrawing>) {
        val arr = JSONArray()
        for (d in drawings) {
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("symbol", d.symbol)
                    .put("tool", d.tool.name)
                    .put("t1Ms", d.t1Ms)
                    .put("p1", d.p1)
                    .put("t2Ms", d.t2Ms)
                    .put("p2", d.p2)
                    .put("label", d.label)
                    .put("createdMs", d.createdMs)
            )
        }
        prefs.edit().putString("vela_drawings_$symbol", arr.toString()).apply()
    }

    // --- TradingView-style Price Alerts Persistence ---

    fun loadPriceAlerts(symbol: String): List<PriceAlert> {
        val raw = prefs.getString("vela_price_alerts_$symbol", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.getJSONObject(idx)
                val id = o.optString("id", "").ifBlank { return@mapNotNull null }
                val price = o.optDouble("price", Double.NaN)
                if (price.isNaN() || price <= 0.0) return@mapNotNull null
                PriceAlert(
                    id = id,
                    symbol = o.optString("symbol", symbol),
                    price = price,
                    createdMs = o.optLong("createdMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }


    fun savePriceAlerts(symbol: String, alerts: List<PriceAlert>) {
        val arr = JSONArray()
        for (a in alerts) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("symbol", a.symbol)
                    .put("price", a.price)
                    .put("createdMs", a.createdMs)
            )
        }
        prefs.edit().putString("vela_price_alerts_$symbol", arr.toString()).apply()
    }

    // --- Tokyo Alerts Persistence ---

    fun loadTokyoAlertsConfig(): TokyoAlertsConfig {
        val raw = prefs.getString("tokyo_alerts_cfg", null) ?: return TokyoAlertsConfig()
        return runCatching {
            val o = JSONObject(raw)
            TokyoAlertsConfig(
                enabled = o.optBoolean("enabled", false),
                fridayFlat = o.optBoolean("fridayFlat", true),
                brokerSymbol = o.optString("brokerSymbol", "BTCUSD"),
                riskUsdt = o.optDouble("riskUsdt", 10.0),
                bufferPoints = o.optDouble("bufferPoints", 0.0),
                lateMinutes = o.optInt("lateMinutes", 60),
                bEnabled = o.optBoolean("bEnabled", true),
                bEntryFib = o.optDouble("bEntryFib", -2.2),
                bStopFib = o.optDouble("bStopFib", -2.5),
                bTargetFib = o.optDouble("bTargetFib", -0.5),
                bBreakEvenR = o.optDouble("bBreakEvenR", 1.0),
                bExpiryMinutes = o.optInt("bExpiryMinutes", 960),
                bGapMin = o.optDouble("bGapMin", 0.0),
                bGapMax = o.optDouble("bGapMax", 1.0),
                cEnabled = o.optBoolean("cEnabled", true),
                cEntryFib = o.optDouble("cEntryFib", 2.1),
                cStopFib = o.optDouble("cStopFib", 2.6),
                cTargetFib = o.optDouble("cTargetFib", -0.5),
                cBreakEvenR = o.optDouble("cBreakEvenR", 1.5),
                cExpiryMinutes = o.optInt("cExpiryMinutes", 960),
                cGapMin = o.optDouble("cGapMin", 0.0),
                cGapMax = o.optDouble("cGapMax", 1.0)
            )
        }.getOrDefault(TokyoAlertsConfig())
    }

    fun saveTokyoAlertsConfig(cfg: TokyoAlertsConfig) {
        val o = JSONObject()
            .put("enabled", cfg.enabled)
            .put("fridayFlat", cfg.fridayFlat)
            .put("brokerSymbol", cfg.brokerSymbol)
            .put("riskUsdt", cfg.riskUsdt)
            .put("bufferPoints", cfg.bufferPoints)
            .put("lateMinutes", cfg.lateMinutes)
            .put("bEnabled", cfg.bEnabled)
            .put("bEntryFib", cfg.bEntryFib)
            .put("bStopFib", cfg.bStopFib)
            .put("bTargetFib", cfg.bTargetFib)
            .put("bBreakEvenR", cfg.bBreakEvenR)
            .put("bExpiryMinutes", cfg.bExpiryMinutes)
            .put("bGapMin", cfg.bGapMin)
            .put("bGapMax", cfg.bGapMax)
            .put("cEnabled", cfg.cEnabled)
            .put("cEntryFib", cfg.cEntryFib)
            .put("cStopFib", cfg.cStopFib)
            .put("cTargetFib", cfg.cTargetFib)
            .put("cBreakEvenR", cfg.cBreakEvenR)
            .put("cExpiryMinutes", cfg.cExpiryMinutes)
            .put("cGapMin", cfg.cGapMin)
            .put("cGapMax", cfg.cGapMax)
        prefs.edit().putString("tokyo_alerts_cfg", o.toString()).apply()
    }

    fun loadTokyoSnapshot(): TokyoAlertSnapshot? {
        val raw = prefs.getString("tokyo_alerts_snapshot", null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("orders") ?: JSONArray()
            val orders = (0 until arr.length()).map { i ->
                val jo = arr.getJSONObject(i)
                TokyoZoneAlertOrder(
                    zone = jo.getString("zone"),
                    side = jo.getString("side"),
                    entryPrice = jo.getDouble("entryPrice"),
                    stopPrice = jo.getDouble("stopPrice"),
                    targetPrice = jo.getDouble("targetPrice"),
                    riskUsdt = jo.getDouble("riskUsdt"),
                    breakEvenR = jo.getDouble("breakEvenR"),
                    expiresMs = jo.getLong("expiresMs")
                )
            }
            TokyoAlertSnapshot(
                formedMs = o.getLong("formedMs"),
                receivedMs = o.getLong("receivedMs"),
                source = o.getString("source"),
                brokerSymbol = o.getString("brokerSymbol"),
                gapLow = o.getDouble("gapLow"),
                gapHigh = o.getDouble("gapHigh"),
                gapLocation = o.getDouble("gapLocation"),
                orders = orders
            )
        }.getOrNull()
    }

    fun saveTokyoSnapshot(snap: TokyoAlertSnapshot) {
        val arr = JSONArray()
        for (ord in snap.orders) {
            arr.put(
                JSONObject()
                    .put("zone", ord.zone)
                    .put("side", ord.side)
                    .put("entryPrice", ord.entryPrice)
                    .put("stopPrice", ord.stopPrice)
                    .put("targetPrice", ord.targetPrice)
                    .put("riskUsdt", ord.riskUsdt)
                    .put("breakEvenR", ord.breakEvenR)
                    .put("expiresMs", ord.expiresMs)
            )
        }
        val o = JSONObject()
            .put("formedMs", snap.formedMs)
            .put("receivedMs", snap.receivedMs)
            .put("source", snap.source)
            .put("brokerSymbol", snap.brokerSymbol)
            .put("gapLow", snap.gapLow)
            .put("gapHigh", snap.gapHigh)
            .put("gapLocation", snap.gapLocation)
            .put("orders", arr)
        prefs.edit().putString("tokyo_alerts_snapshot", o.toString()).apply()
    }

    // --- Journal Notes Persistence ---

    fun loadJournalNotes(): List<JournalNote> {
        val raw = prefs.getString("journal_notes_v1", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                JournalNote(
                    id = o.getString("id"),
                    dateKey = o.getString("dateKey"),
                    title = o.getString("title"),
                    body = o.getString("body"),
                    tag = o.optString("tag", "Execution"),
                    updatedMs = o.optLong("updatedMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }


    fun saveJournalNotes(notes: List<JournalNote>) {
        val arr = JSONArray()
        for (n in notes) {
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("dateKey", n.dateKey)
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("tag", n.tag)
                    .put("updatedMs", n.updatedMs)
            )
        }
        prefs.edit().putString("journal_notes_v1", arr.toString()).apply()
    }

    // --- Bundled Real Historical Hourly Archive ---

    suspend fun loadHourlyArchive(): List<Candle> = withContext(Dispatchers.IO) {
        val fastBin = loadCandlesBinary("hourly_archive_v1")
        val baseList = if (fastBin.isNotEmpty()) {
            fastBin
        } else {
            val list = ArrayList<Candle>(44_000)
            val hasBundledHourly = runCatching {
                context.assets.list("data")?.contains("hourly.json") == true
            }.getOrDefault(false)

            if (hasBundledHourly) {
                runCatching {
                    context.assets.open("data/hourly.json").use { stream ->
                        JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                            reader.beginArray()
                            while (reader.hasNext()) {
                                reader.beginArray()
                                val t = reader.nextLong()
                                val o = reader.nextDouble()
                                val h = reader.nextDouble()
                                val l = reader.nextDouble()
                                val c = reader.nextDouble()
                                val v = if (reader.hasNext()) reader.nextDouble() else 0.0
                                val mins = if (reader.hasNext()) reader.nextInt() else 60
                                while (reader.hasNext()) reader.skipValue()
                                reader.endArray()
                                list.add(Candle(t, o, h, l, c, v, mins, isPartial = mins < 60))
                            }
                            reader.endArray()
                        }
                    }
                }
            }
            if (list.isNotEmpty()) saveCandlesBinary("hourly_archive_v1", list)
            list
        }

        // Merge any cached live 1H candles & closed live 1m candles beyond archive end, or fetch live if no archive was bundled
        var cached1h = loadCachedCandles("1h")
        if (baseList.isEmpty() && cached1h.isEmpty()) {
            cached1h = fetchBinanceKlines("1h", limit = 1000).getOrDefault(emptyList())
        }
        val cached1mHourly = loadCachedCandles("1m").let { m1 ->
            if (m1.isNotEmpty()) aggregateCandles(m1, 60) else emptyList()
        }
        val with1h = mergeHourlyCandlesPreferFull(baseList, cached1h)
        mergeHourlyCandlesPreferFull(with1h, cached1mHourly)
    }

    /**
     * Merges [extra] hourly candles onto [base] while preventing sparse/partial 1m-aggregated buckets
     * from overwriting complete 60-minute hourly bars.
     */
    fun mergeHourlyCandlesPreferFull(base: List<Candle>, extra: List<Candle>): List<Candle> {
        if (extra.isEmpty()) return base
        if (base.isEmpty()) return extra.sortedBy { it.openTimeMs }
        val map = LinkedHashMap<Long, Candle>(base.size + extra.size)
        for (c in base) map[c.openTimeMs] = c
        for (c in extra) {
            val prev = map[c.openTimeMs]
            if (prev == null) {
                map[c.openTimeMs] = c
            } else {
                val prevComplete = prev.minutesCovered >= 60 && !prev.isPartial
                val nextComplete = c.minutesCovered >= 60 && !c.isPartial
                if (!prevComplete || nextComplete || c.minutesCovered >= prev.minutesCovered) {
                    map[c.openTimeMs] = c
                }
            }
        }
        return map.values.sortedBy { it.openTimeMs }
    }

    /**
     * Loads the complete 5-year archive plus all live-appended 1H/1m bars up through current UTC time,
     * backfilling any missing 1H gap pages from Binance Spot API and persisting them locally.
     */
    suspend fun syncHourlyArchiveTail(currentHourly: List<Candle> = emptyList()): List<Candle> = withContext(Dispatchers.IO) {
        var combined = mergeHourlyCandlesPreferFull(loadHourlyArchive(), currentHourly)
        val nowMs = System.currentTimeMillis()
        // Scan tail for any internal hour gap (e.g., archive end 2026-11-18 -> newer WS 1h.bin bars)
        val tailStartIdx = (combined.size - 2000).coerceAtLeast(1)
        var syncFromMs: Long? = null
        for (i in tailStartIdx until combined.size) {
            if (combined[i].openTimeMs - combined[i - 1].openTimeMs > 3_600_000L) {
                syncFromMs = combined[i - 1].openTimeMs
                break
            }
        }
        val archiveEndMs = syncFromMs ?: combined.lastOrNull()?.openTimeMs
        if (archiveEndMs != null && nowMs - archiveEndMs > 300_000L) {
            val fetchedAll = ArrayList<Candle>(1024)
            var cursor = (archiveEndMs - 3_600_000L).coerceAtLeast(0L)
            for (page in 0 until 12) {
                val batch = fetchBinanceKlines("1h", limit = 1000, startTimeMs = cursor).getOrNull().orEmpty()
                if (batch.isEmpty()) break
                fetchedAll.addAll(batch)
                val lastOpen = batch.last().openTimeMs
                if (batch.size < 1000 || lastOpen + 3_600_000L >= nowMs) break
                val nextCursor = lastOpen + 1L
                if (nextCursor <= cursor) break
                cursor = nextCursor
            }
            if (fetchedAll.isNotEmpty()) {
                combined = mergeHourlyCandlesPreferFull(combined, fetchedAll)
                saveCachedCandles("1h", fetchedAll)
            }
        }
        val cached1m = loadCachedCandles("1m")
        if (cached1m.isNotEmpty()) {
            combined = mergeHourlyCandlesPreferFull(combined, aggregateCandles(cached1m, 60))
        }
        combined
    }

    fun appendLiveClosed1mToArchive(candle1m: Candle) {
        runCatching {
            val cached1m = loadCachedCandles("1m")
            val merged1m = mergeCandles(cached1m, listOf(candle1m)).takeLast(10_000)
            saveCandlesBinary("1m", merged1m)

            val hourBucket = (candle1m.openTimeMs / 3_600_000L) * 3_600_000L
            val cached1h = loadCachedCandles("1h").toMutableList()
            val lastIdx = cached1h.indexOfLast { it.openTimeMs == hourBucket }
            if (lastIdx >= 0) {
                val cur = cached1h[lastIdx]
                cached1h[lastIdx] = cur.copy(
                    high = maxOf(cur.high, candle1m.high),
                    low = minOf(cur.low, candle1m.low),
                    close = candle1m.close,
                    volume = cur.volume + candle1m.volume,
                    minutesCovered = (cur.minutesCovered + 1).coerceAtMost(60)
                )
            } else {
                cached1h.add(
                    Candle(
                        openTimeMs = hourBucket,
                        open = candle1m.open,
                        high = candle1m.high,
                        low = candle1m.low,
                        close = candle1m.close,
                        volume = candle1m.volume,
                        minutesCovered = 1,
                        isPartial = true
                    )
                )
            }
            saveCandlesBinary("1h", cached1h.takeLast(5_000))
        }
    }

    // --- Real Binance Spot API Live Sync ---

    suspend fun fetchBinanceKlines(
        interval: String,
        limit: Int = 1000,
        startTimeMs: Long? = null,
        endTimeMs: Long? = null
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder("https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=")
                .append(interval)
                .append("&limit=").append(limit.coerceIn(1, 1000))
            if (startTimeMs != null) {
                sb.append("&startTime=").append(startTimeMs)
            }
            if (endTimeMs != null) {
                sb.append("&endTime=").append(endTimeMs)
            }
            val conn = (URL(sb.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Binance HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                val out = ArrayList<Candle>(arr.length())
                val minsPerBar = intervalToMinutes(interval)
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    out.add(
                        Candle(
                            openTimeMs = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble(),
                            minutesCovered = minsPerBar,
                            isPartial = false
                        )
                    )
                }
                if (endTimeMs == null && startTimeMs == null) {
                    saveCachedCandles(interval, out)
                }
                out
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Paginates backwards up to [pages] * 1,000 Binance klines ending at [endTimeMs] (or latest if null)
     * and merges into persistent local cache so intraday charts extend days/weeks back beyond 1,000 bars.
     */
    suspend fun fetchBinanceKlinesDeep(
        interval: String,
        pages: Int = 5,
        endTimeMs: Long? = null
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val all = LinkedHashMap<Long, Candle>(pages * 1000)
            var cursorEnd = endTimeMs
            for (p in 0 until pages.coerceIn(1, 20)) {
                val batch = fetchBinanceKlines(interval, limit = 1000, endTimeMs = cursorEnd).getOrThrow()
                if (batch.isEmpty()) break
                for (c in batch) all[c.openTimeMs] = c
                val oldest = batch.first().openTimeMs
                if (batch.size < 1000) break
                val nextEnd = oldest - 1L
                if (cursorEnd != null && nextEnd >= cursorEnd) break
                cursorEnd = nextEnd
            }
            val fetched = all.values.sortedBy { it.openTimeMs }
            if (fetched.isNotEmpty()) {
                saveCachedCandles(interval, fetched)
            }
            loadCachedCandles(interval).ifEmpty { fetched }
        }
    }

    /**
     * Loads and seamlessly updates an intraday interval without leaving multi-hour/multi-day gaps
     * between cached history and the latest 1,000 live bars, and never mixing 1H archive bars.
     */
    suspend fun syncIntradaySeamless(
        interval: String,
        initialPages: Int = 5
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val stepMs = intervalToMinutes(interval).coerceAtLeast(1) * 60_000L
            val existing = loadCachedCandles(interval)
            val fresh = fetchBinanceKlines(interval, limit = 1000).getOrThrow()
            if (fresh.isEmpty()) return@runCatching existing

            val needBridge = existing.isEmpty() ||
                existing.size < initialPages * 700 ||
                (fresh.first().openTimeMs - existing.last().openTimeMs > stepMs * 2L)

            val combined = if (needBridge) {
                val all = LinkedHashMap<Long, Candle>(existing.size + initialPages * 1000)
                for (c in existing) all[c.openTimeMs] = c
                for (c in fresh) all[c.openTimeMs] = c
                var cursorEnd: Long? = fresh.first().openTimeMs - 1L
                val targetStopMs = if (existing.isNotEmpty() && existing.size >= initialPages * 700) {
                    existing.last().openTimeMs
                } else 0L
                val maxPages = if (targetStopMs > 0L) 16 else (initialPages - 1).coerceAtLeast(1)
                for (p in 0 until maxPages) {
                    val curEnd = cursorEnd ?: break
                    if (targetStopMs > 0L && curEnd < targetStopMs) break
                    val batch = fetchBinanceKlines(interval, limit = 1000, endTimeMs = curEnd).getOrThrow()
                    if (batch.isEmpty()) break
                    for (c in batch) all[c.openTimeMs] = c
                    if (batch.size < 1000) break
                    val oldest = batch.first().openTimeMs
                    if (oldest - 1L >= curEnd) break
                    cursorEnd = oldest - 1L
                }
                val merged = all.values.sortedBy { it.openTimeMs }
                saveCachedCandles(interval, merged)
                loadCachedCandles(interval).ifEmpty { merged }
            } else {
                val merged = mergeCandles(existing, fresh)
                saveCachedCandles(interval, merged)
                merged
            }

            // Ensure strictly contiguous tail if any historic cache gap exceeded 12x bar interval
            var tailStartIdx = 0
            for (i in 1 until combined.size) {
                if (combined[i].openTimeMs - combined[i - 1].openTimeMs > stepMs * 12L) {
                    tailStartIdx = i
                }
            }
            if (tailStartIdx > 0) combined.subList(tailStartIdx, combined.size) else combined
        }
    }

    suspend fun fetchBinanceM1Window(
        startTimeMs: Long,
        endTimeMs: Long
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1m&startTime=$startTimeMs&endTime=$endTimeMs&limit=480"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Binance HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                val out = ArrayList<Candle>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.getJSONArray(i)
                    out.add(
                        Candle(
                            openTimeMs = row.getLong(0),
                            open = row.getString(1).toDouble(),
                            high = row.getString(2).toDouble(),
                            low = row.getString(3).toDouble(),
                            close = row.getString(4).toDouble(),
                            volume = row.getString(5).toDouble(),
                            minutesCovered = 1,
                            isPartial = false
                        )
                    )
                }
                out
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Fetches real Dukascopy BID M1 LZMA (.bi5) candles for XAUUSD, XAGUSD, NAS100, US500
     * using the exact 24-byte binary schema from android/app/.../MarketFeeds.java.
     */
    suspend fun fetchDukascopyRecentCandles(
        symbol: MarketSymbol,
        daysBack: Int = 3
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val code = symbol.dukascopyCode ?: error("Not a Dukascopy market")
            val cacheFile = File(context.filesDir, "dukascopy_cache_${symbol.symbol}.json")
            val today = LocalDate.now(ZoneOffset.UTC)
            val days = (daysBack downTo 0)
                .map { today.minusDays(it.toLong()) }
                .filter { it.dayOfWeek != java.time.DayOfWeek.SATURDAY }
            val allCandles = ArrayList<Candle>()
            coroutineScope {
                val deferred = days.map { d -> async { fetchSingleDukascopyDay(code, d) } }
                deferred.forEach { allCandles.addAll(it.await()) }
            }

            if (allCandles.isNotEmpty()) {
                val sorted = allCandles.sortedBy { it.openTimeMs }
                runCatching {
                    val arr = JSONArray()
                    for (c in sorted) {
                        arr.put(JSONArray().put(c.openTimeMs).put(c.open).put(c.high).put(c.low).put(c.close).put(c.volume))
                    }
                    cacheFile.writeText(arr.toString())
                }
                sorted
            } else if (cacheFile.exists()) {
                val arr = JSONArray(cacheFile.readText())
                (0 until arr.length()).map { i ->
                    val r = arr.getJSONArray(i)
                    Candle(r.getLong(0), r.getDouble(1), r.getDouble(2), r.getDouble(3), r.getDouble(4), r.getDouble(5), 1, false)
                }
            } else {
                error("No active Dukascopy M1 bars returned for ${symbol.symbol}")
            }
        }
    }

    suspend fun loadMarketCoverage(): List<MarketCoverageRecord> = withContext(Dispatchers.IO) {
        val out = mutableListOf<MarketCoverageRecord>()
        runCatching {
            val raw = context.assets.open("data/market_coverage.json").bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val sym = keys.next()
                val o = root.getJSONObject(sym)
                out.add(
                    MarketCoverageRecord(
                        symbol = sym,
                        complete = o.optBoolean("complete", false),
                        status = o.optString("status", ""),
                        activeCandles = o.optInt("activeCandles", 0),
                        inactiveSourceRecords = o.optInt("inactiveSourceRecords", 0),
                        downloadedDays = o.optInt("downloadedDays", 0),
                        requestedDays = o.optInt("requestedDays", 0),
                        firstUtc = o.optString("first", ""),
                        lastUtc = o.optString("last", ""),
                        unknownMinutes = o.optInt("unknownMinutesBetweenSourceRecords", 0),
                        note = o.optString("note", "")
                    )
                )
            }
        }
        out
    }

    suspend fun loadNoWickBenchmarks(): List<NoWickBenchmarkRecord> = withContext(Dispatchers.IO) {
        val out = mutableListOf<NoWickBenchmarkRecord>()
        runCatching {
            val raw = context.assets.open("data/no_wick_benchmark.json").bufferedReader().use { it.readText() }
            val root = JSONObject(raw)
            val bars = root.optInt("bars", 526_978)
            val step = root.optInt("step", 5)
            val sourceHash = root.optString("sourceHash", "")
            val arr = root.optJSONArray("results") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    NoWickBenchmarkRecord(
                        runLabel = o.optString("run", "Run #${i + 1}"),
                        stepMinutes = step,
                        bars = bars,
                        closedTrades = o.optInt("closed", 0),
                        openTrades = o.optInt("open", 0),
                        netPnl = o.optDouble("net", 0.0),
                        maxDrawdown = o.optDouble("dd", 0.0),
                        elapsedMs = o.optLong("ms", 0L),
                        sourceHash = sourceHash,
                        ledgerHash = o.optString("ledgerHash", "")
                    )
                )
            }
        }
        out
    }

    private fun intervalToMinutes(interval: String): Int = when (interval) {
        "1m" -> 1
        "3m" -> 3
        "5m" -> 5
        "15m" -> 15
        "30m" -> 30
        "1h" -> 60
        "2h" -> 120
        "4h" -> 240
        "6h" -> 360
        "8h" -> 480
        "12h" -> 720
        "1d" -> 1440
        else -> 60
    }

    private fun cacheFile(interval: String): File = File(context.filesDir, "candles_cache_$interval.json")
    private fun binCacheFile(interval: String): File = File(context.filesDir, "candles_cache_$interval.bin")

    fun loadCachedCandles(interval: String): List<Candle> {
        val bin = loadCandlesBinary(interval)
        if (bin.isNotEmpty()) return bin
        val f = cacheFile(interval)
        if (!f.exists()) return emptyList()
        return runCatching {
            val out = ArrayList<Candle>()
            f.inputStream().use { s ->
                JsonReader(InputStreamReader(s, Charsets.UTF_8)).use { r ->
                    r.beginArray()
                    while (r.hasNext()) {
                        r.beginArray()
                        val t = r.nextLong()
                        val o = r.nextDouble()
                        val h = r.nextDouble()
                        val l = r.nextDouble()
                        val c = r.nextDouble()
                        val v = r.nextDouble()
                        val m = if (r.hasNext()) r.nextInt() else intervalToMinutes(interval)
                        r.endArray()
                        out.add(Candle(t, o, h, l, c, v, m, false))
                    }
                    r.endArray()
                }
            }
            if (out.isNotEmpty()) saveCandlesBinary(interval, out)
            out
        }.getOrDefault(emptyList())
    }

    fun loadCandlesBinary(interval: String): List<Candle> {
        val f = binCacheFile(interval)
        if (!f.exists()) return emptyList()
        return runCatching {
            DataInputStream(BufferedInputStream(f.inputStream(), 16384)).use { dis ->
                val magic = dis.readInt()
                if (magic != 0x42544331) return emptyList()
                val count = dis.readInt()
                val out = ArrayList<Candle>(count.coerceAtLeast(0))
                for (i in 0 until count) {
                    val t = dis.readLong()
                    val o = dis.readLong() / 100.0
                    val h = dis.readLong() / 100.0
                    val l = dis.readLong() / 100.0
                    val c = dis.readLong() / 100.0
                    val v = dis.readLong() / 100_000_000.0
                    val m = dis.readInt()
                    out.add(Candle(t, o, h, l, c, v, m, false))
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    fun saveCandlesBinary(interval: String, candles: List<Candle>) {
        if (candles.isEmpty()) return
        runCatching {
            val f = binCacheFile(interval)
            DataOutputStream(BufferedOutputStream(f.outputStream(), 16384)).use { dos ->
                dos.writeInt(0x42544331)
                dos.writeInt(candles.size)
                for (c in candles) {
                    dos.writeLong(c.openTimeMs)
                    dos.writeLong(Math.round(c.open * 100.0))
                    dos.writeLong(Math.round(c.high * 100.0))
                    dos.writeLong(Math.round(c.low * 100.0))
                    dos.writeLong(Math.round(c.close * 100.0))
                    dos.writeLong(Math.round(c.volume * 100_000_000.0))
                    dos.writeInt(c.minutesCovered)
                }
            }
        }
    }

    private fun saveCachedCandles(interval: String, candles: List<Candle>) {
        if (candles.isEmpty()) return
        if (interval == "1h") {
            val merged = mergeHourlyCandlesPreferFull(loadCandlesBinary("1h"), candles).takeLast(20_000)
            saveCandlesBinary(interval, merged)
        } else {
            val merged = mergeCandles(loadCandlesBinary(interval), candles).takeLast(30_000)
            saveCandlesBinary(interval, merged)
        }
    }

    fun loadCachedSubHourlyArchiveIfPresent(interval: String): List<Candle> =
        loadCandlesBinary("archive_${interval}_5y")

    /**
     * Bridges the gap between the cached sub-hourly archive (e.g. 5m/3m) and the current
     * live Binance Spot candle, regardless of which timeframe the chart is currently viewing.
     */
    suspend fun syncSubHourlyArchiveTail(
        interval: String,
        currentArchive: List<Candle> = emptyList()
    ): List<Candle> = withContext(Dispatchers.IO) {
        val stepMs = when (interval) {
            "1m" -> 60_000L
            "3m" -> 180_000L
            "5m" -> 300_000L
            "15m" -> 900_000L
            "30m" -> 1_800_000L
            else -> 300_000L
        }
        var combined = if (currentArchive.isNotEmpty()) currentArchive else loadCachedSubHourlyArchiveIfPresent(interval)
        if (combined.isEmpty()) {
            val live = syncIntradaySeamless(interval, initialPages = 5).getOrNull().orEmpty()
            return@withContext live
        }
        val nowMs = System.currentTimeMillis()
        val tailStartIdx = (combined.size - 3000).coerceAtLeast(1)
        var syncFromMs: Long? = null
        for (i in tailStartIdx until combined.size) {
            if (combined[i].openTimeMs - combined[i - 1].openTimeMs > stepMs * 2L) {
                syncFromMs = combined[i - 1].openTimeMs
                break
            }
        }
        val archiveEndMs = syncFromMs ?: combined.lastOrNull()?.openTimeMs
        if (archiveEndMs != null && nowMs - archiveEndMs > stepMs) {
            val fetchedAll = ArrayList<Candle>(2048)
            var cursor = (archiveEndMs - stepMs).coerceAtLeast(0L)
            for (page in 0 until 30) {
                val batch = fetchBinanceKlines(interval, limit = 1000, startTimeMs = cursor).getOrNull().orEmpty()
                if (batch.isEmpty()) break
                fetchedAll.addAll(batch)
                val lastOpen = batch.last().openTimeMs
                if (batch.size < 1000 || lastOpen + stepMs >= nowMs) break
                val nextCursor = lastOpen + 1L
                if (nextCursor <= cursor) break
                cursor = nextCursor
            }
            if (fetchedAll.isNotEmpty()) {
                combined = mergeCandles(combined, fetchedAll)
                saveCandlesBinary("archive_${interval}_5y", combined)
            }
        }
        combined
    }

    private fun packedMinuteFile(): File = File(context.filesDir, "archive_1m_packed_5y.bin")
    private fun xau5yPackedFile(): File = File(context.filesDir, "xauusd_1m_packed_5y.bin")
    private fun nas1005yPackedFile(): File = File(context.filesDir, "nas100_1m_packed_5y.bin")
    @Volatile
    private var xau5yPackedArchive: PackedMinuteArchive? = null
    @Volatile
    private var nas1005yPackedArchive: PackedMinuteArchive? = null

    /**
     * Reads only the 24-byte header of `archive_1m_packed_5y.bin` (`Triple(count, firstMs, lastMs)`)
     * in <1ms without allocating the full 2.63M-bar arrays on app startup.
     */
    fun readPackedMinuteArchiveHeader(file: File = packedMinuteFile()): Triple<Int, Long, Long>? {
        if (!file.exists() || file.length() < 28L) return null
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream(), 128)).use { dis ->
                val magic = dis.readInt()
                if (magic != 0x4D494E35) return null
                val count = dis.readInt()
                val firstMs = dis.readLong()
                val lastMs = dis.readLong()
                if (count > 0) Triple(count, firstMs, lastMs) else null
            }
        }.getOrNull()
    }

    fun readXau5yArchiveHeader(): Triple<Int, Long, Long>? = readPackedMinuteArchiveHeader(xau5yPackedFile())
    fun readNas1005yArchiveHeader(): Triple<Int, Long, Long>? = readPackedMinuteArchiveHeader(nas1005yPackedFile())

    /**
     * Appends newly fetched 1-minute tail bars (`openTimeMs > disk.lastMs`) to the local 5Y packed
     * archive for XAUUSD or NAS100 without gaps, matching BTC's seamless tail append behavior.
     */
    suspend fun appendTailToPackedArchive(
        symbol: MarketSymbol,
        tailBars: List<Candle>
    ): PackedMinuteArchive? = withContext(Dispatchers.IO) {
        val targetFile = when (symbol) {
            MarketSymbol.XAUUSD -> xau5yPackedFile()
            MarketSymbol.NAS100 -> nas1005yPackedFile()
            else -> return@withContext null
        }
        val disk = when (symbol) {
            MarketSymbol.XAUUSD -> xau5yPackedArchive ?: loadPackedMinuteBinary(targetFile)
            MarketSymbol.NAS100 -> nas1005yPackedArchive ?: loadPackedMinuteBinary(targetFile)
            else -> null
        } ?: return@withContext null

        val lastClose = disk.closeCents.lastOrNull()?.let { it / 100.0 } ?: 0.0
        val cleanTail = tailBars.filter {
            it.openTimeMs > disk.lastMs &&
                it.low > 0.0 &&
                it.high >= it.low &&
                (lastClose <= 0.0 || (it.close / lastClose) in 0.74..1.35)
        }
            .sortedBy { it.openTimeMs }
            .distinctBy { it.openTimeMs }
        if (cleanTail.isEmpty()) return@withContext disk

        val merged = PackedMinuteArchive(
            disk.openMs + LongArray(cleanTail.size) { cleanTail[it].openTimeMs },
            disk.openCents + IntArray(cleanTail.size) { kotlin.math.round(cleanTail[it].open * 100.0).toInt() },
            disk.highCents + IntArray(cleanTail.size) { kotlin.math.round(cleanTail[it].high * 100.0).toInt() },
            disk.lowCents + IntArray(cleanTail.size) { kotlin.math.round(cleanTail[it].low * 100.0).toInt() },
            disk.closeCents + IntArray(cleanTail.size) { kotlin.math.round(cleanTail[it].close * 100.0).toInt() }
        )
        savePackedMinuteBinary(merged, targetFile)
        if (symbol == MarketSymbol.XAUUSD) xau5yPackedArchive = merged else nas1005yPackedArchive = merged
        merged
    }

    private fun loadPackedMinuteBinary(file: File = packedMinuteFile()): PackedMinuteArchive? {
        if (!file.exists() || file.length() < 28L) return null
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream(), 65536)).use { dis ->
                val magic = dis.readInt()
                if (magic != 0x4D494E35) return null
                val count = dis.readInt()
                dis.readLong() // firstMs
                dis.readLong() // lastMs
                if (count <= 0 || count > 4_500_000) return null
                val openMs = LongArray(count)
                val openC = IntArray(count)
                val highC = IntArray(count)
                val lowC = IntArray(count)
                val closeC = IntArray(count)
                for (i in 0 until count) {
                    openMs[i] = dis.readLong()
                    openC[i] = dis.readInt()
                    highC[i] = dis.readInt()
                    lowC[i] = dis.readInt()
                    closeC[i] = dis.readInt()
                }
                PackedMinuteArchive(openMs, openC, highC, lowC, closeC)
            }
        }.getOrNull()
    }

    /** The audited, immutable FundingPips M1 archive bundled for each market. */
    suspend fun loadFundingPipsMinuteArchive(symbol: MarketSymbol, includeVolumes: Boolean = true): PackedMinuteArchive = withContext(Dispatchers.IO) {
        // Android's asset packager expands .gz inputs and drops that suffix in the APK.
        val path = "data/mt5/${symbol.mt5Symbol}.fpm1"
        DataInputStream(BufferedInputStream(context.assets.open(path), 65536)).use { input ->
            require(input.readInt() == 0x46504D31) { "Invalid FundingPips archive magic: $path" }
            val count = input.readInt()
            val scale = input.readInt()
            val first = input.readLong()
            val last = input.readLong()
            require(count in 1..3_000_000 && scale == 1000 && first < last) { "Invalid FundingPips archive header: $path" }
            val times = LongArray(count)
            val opens = IntArray(count)
            val highs = IntArray(count)
            val lows = IntArray(count)
            val closes = IntArray(count)
            val ticks = if (includeVolumes) IntArray(count) else null
            val spreads = if (includeVolumes) IntArray(count) else null
            val reals = if (includeVolumes) IntArray(count) else null
            for (i in 0 until count) {
                if (i % 4096 == 0) coroutineContext.ensureActive()
                val t = input.readLong()
                val o = input.readInt()
                val h = input.readInt()
                val l = input.readInt()
                val c = input.readInt()
                val tick = input.readInt()
                val spread = input.readInt()
                val real = input.readInt()
                require(t % 60_000L == 0L && (i == 0 || t > times[i - 1]) && l > 0 && h >= maxOf(o, c) && l <= minOf(o, c)) {
                    "Invalid FundingPips candle $i in $path"
                }
                times[i] = t
                opens[i] = o
                highs[i] = h
                lows[i] = l
                closes[i] = c
                ticks?.set(i, tick)
                spreads?.set(i, spread)
                reals?.set(i, real)
            }
            require(times.first() == first && times.last() == last && input.read() == -1) {
                "FundingPips archive length/range mismatch: $path"
            }
            PackedMinuteArchive(times, opens, highs, lows, closes, scale, ticks, spreads, reals)
        }
    }

    private fun fundingPipsTailFile(symbol: MarketSymbol): File =
        File(context.filesDir, "fundingpips_${symbol.mt5Symbol}_m1_tail_v1.bin")

    fun loadFundingPipsTail(symbol: MarketSymbol): List<Candle> {
        val file = fundingPipsTailFile(symbol)
        if (!file.exists()) return emptyList()
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream(), 16384)).use { input ->
                require(input.readInt() == 0x46505431)
                val count = input.readInt()
                require(count in 0..100_000)
                val result = ArrayList<Candle>(count)
                var previous = 0L
                repeat(count) {
                    val t = input.readLong()
                    val o = input.readInt() / 1000.0
                    val h = input.readInt() / 1000.0
                    val l = input.readInt() / 1000.0
                    val c = input.readInt() / 1000.0
                    val volume = input.readInt().toDouble()
                    require(t > previous && t % 60_000L == 0L && l > 0 && h >= maxOf(o, c) && l <= minOf(o, c))
                    result.add(Candle(t, o, h, l, c, volume, 1, false))
                    previous = t
                }
                result
            }
        }.getOrDefault(emptyList())
    }

    fun saveFundingPipsTail(symbol: MarketSymbol, candles: List<Candle>) {
        val clean = candles.sortedBy { it.openTimeMs }.distinctBy { it.openTimeMs }.takeLast(100_000)
        val file = fundingPipsTailFile(symbol)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 16384)).use { output ->
            output.writeInt(0x46505431)
            output.writeInt(clean.size)
            for (c in clean) {
                require(c.openTimeMs % 60_000L == 0L && c.low > 0 && c.high >= maxOf(c.open, c.close) && c.low <= minOf(c.open, c.close))
                output.writeLong(c.openTimeMs)
                output.writeInt(kotlin.math.round(c.open * 1000).toInt())
                output.writeInt(kotlin.math.round(c.high * 1000).toInt())
                output.writeInt(kotlin.math.round(c.low * 1000).toInt())
                output.writeInt(kotlin.math.round(c.close * 1000).toInt())
                output.writeInt(c.volume.toInt())
            }
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            require(tmp.renameTo(file)) { "Cannot save FundingPips candle tail" }
        }
    }

    private fun savePackedMinuteBinary(archive: PackedMinuteArchive, targetFile: File = packedMinuteFile()) {
        if (archive.size == 0) return
        runCatching {
            val tmp = File(context.filesDir, "${targetFile.name}.tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream(), 65536)).use { dos ->
                dos.writeInt(0x4D494E35)
                dos.writeInt(archive.size)
                dos.writeLong(archive.firstMs)
                dos.writeLong(archive.lastMs)
                for (i in 0 until archive.size) {
                    dos.writeLong(archive.openMs[i])
                    dos.writeInt(archive.openCents[i])
                    dos.writeInt(archive.highCents[i])
                    dos.writeInt(archive.lowCents[i])
                    dos.writeInt(archive.closeCents[i])
                }
            }
            tmp.renameTo(targetFile)
        }
    }

    /**
     * Loads or downloads 5 years of XAUUSD 1-minute BID candles from Dukascopy (.bi5 LZMA)
     * and caches them as a compact PackedMinuteArchive binary on-device.
     */
    suspend fun loadOrFetchNas1005YearArchive(
        yearsBack: Int = 5,
        forceRefresh: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): PackedMinuteArchive = loadOrFetchDukascopy5YearArchive(
        dukascopyCode = "USATECHIDXUSD",
        displaySymbol = "NAS100",
        targetFile = nas1005yPackedFile(),
        getMem = { nas1005yPackedArchive },
        setMem = { nas1005yPackedArchive = it },
        yearsBack = yearsBack,
        forceRefresh = forceRefresh,
        onProgress = onProgress
    )

    suspend fun loadOrFetchXauUsd5YearArchive(
        yearsBack: Int = 5,
        forceRefresh: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): PackedMinuteArchive = loadOrFetchDukascopy5YearArchive(
        dukascopyCode = "XAUUSD",
        displaySymbol = "XAUUSD",
        targetFile = xau5yPackedFile(),
        getMem = { xau5yPackedArchive },
        setMem = { xau5yPackedArchive = it },
        yearsBack = yearsBack,
        forceRefresh = forceRefresh,
        onProgress = onProgress
    )

    private suspend fun loadOrFetchDukascopy5YearArchive(
        dukascopyCode: String,
        displaySymbol: String,
        targetFile: File,
        getMem: () -> PackedMinuteArchive?,
        setMem: (PackedMinuteArchive) -> Unit,
        yearsBack: Int = 5,
        forceRefresh: Boolean = false,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): PackedMinuteArchive = withContext(Dispatchers.IO) {
        val endDate = LocalDate.now(ZoneOffset.UTC)
        if (!forceRefresh) {
            val mem = getMem()?.takeIf { it.size >= 500_000 }
            val disk = mem ?: loadPackedMinuteBinary(targetFile)?.takeIf { it.size >= 500_000 }
            if (disk != null) {
                // Self-heal any cross-symbol spike (e.g., 47K BTCUSDT tail accidentally appended to 28K NAS100)
                var validLen = disk.size
                for (i in 1 until disk.size) {
                    val prevC = disk.closeCents[i - 1]
                    val curC = disk.closeCents[i]
                    if (prevC > 0 && curC > 0 && (curC > prevC * 1.35 || curC < prevC * 0.74)) {
                        validLen = i
                        break
                    }
                }
                val cleanDisk = if (validLen < disk.size && validLen > 1000) {
                    PackedMinuteArchive(
                        disk.openMs.copyOf(validLen),
                        disk.openCents.copyOf(validLen),
                        disk.highCents.copyOf(validLen),
                        disk.lowCents.copyOf(validLen),
                        disk.closeCents.copyOf(validLen)
                    ).also { savePackedMinuteBinary(it, targetFile) }
                } else disk

                // Check for any missing weekdays in the last 45 days (fixes Nov/Dec gaps) + up to endDate
                val existingDays = HashSet<LocalDate>(64)
                val scanStartMs = endDate.minusDays(45).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                for (i in (cleanDisk.size - 1) downTo 0) {
                    val ms = cleanDisk.openMs[i]
                    if (ms < scanStartMs) break
                    existingDays.add(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
                }
                val lastCachedDate = Instant.ofEpochMilli(cleanDisk.lastMs).atZone(ZoneOffset.UTC).toLocalDate()
                val gapScanStart = minOf(lastCachedDate, endDate.minusDays(45))
                val missingDays = ArrayList<LocalDate>()
                var d = gapScanStart
                while (!d.isAfter(endDate)) {
                    if (d.dayOfWeek != java.time.DayOfWeek.SATURDAY && (!existingDays.contains(d) || !d.isBefore(lastCachedDate))) {
                        missingDays.add(d)
                    }
                    d = d.plusDays(1)
                }
                if (missingDays.isEmpty()) {
                    setMem(cleanDisk)
                    onProgress(1f, "Loaded ${cleanDisk.size} $displaySymbol 1m bars from cache")
                    return@withContext cleanDisk
                }
                val newBars = ArrayList<Candle>()
                var emptyBatches = 0
                for (bStart in missingDays.indices step 6) {
                    val bEnd = minOf(bStart + 6, missingDays.size)
                    onProgress(
                        0.08f + (bStart.toFloat() / missingDays.size.coerceAtLeast(1)) * 0.4f,
                        "Syncing ${missingDays[bStart]}..${missingDays[bEnd - 1]} (${bStart}/${missingDays.size})..."
                    )
                    val batch = (bStart until bEnd).map { idx ->
                        async { fetchSingleDukascopyDay(dukascopyCode, missingDays[idx], timeoutMs = 8_000, maxAttempts = 2) }
                    }.awaitAll()
                    val gotAny = batch.any { it.isNotEmpty() }
                    batch.forEach { newBars.addAll(it) }
                    emptyBatches = if (gotAny) 0 else emptyBatches + 1
                    if (emptyBatches >= 3) break
                }
                if (newBars.isNotEmpty()) {
                    // Merge & deduplicate by openMs
                    val byMs = java.util.TreeMap<Long, IntArray>()
                    for (i in 0 until cleanDisk.size) {
                        byMs[cleanDisk.openMs[i]] = intArrayOf(
                            cleanDisk.openCents[i], cleanDisk.highCents[i], cleanDisk.lowCents[i], cleanDisk.closeCents[i]
                        )
                    }
                    for (c in newBars) {
                        if (c.low > 0.0 && c.high >= c.low) {
                            byMs[c.openTimeMs] = intArrayOf(
                                kotlin.math.round(c.open * 100.0).toInt(),
                                kotlin.math.round(c.high * 100.0).toInt(),
                                kotlin.math.round(c.low * 100.0).toInt(),
                                kotlin.math.round(c.close * 100.0).toInt()
                            )
                        }
                    }
                    val n = byMs.size
                    val om = LongArray(n); val oc = IntArray(n); val hc = IntArray(n); val lc = IntArray(n); val cc = IntArray(n)
                    var idx = 0
                    for ((ms, ohlc) in byMs) {
                        om[idx] = ms; oc[idx] = ohlc[0]; hc[idx] = ohlc[1]; lc[idx] = ohlc[2]; cc[idx] = ohlc[3]
                        idx++
                    }
                    val merged = PackedMinuteArchive(om, oc, hc, lc, cc)
                    savePackedMinuteBinary(merged, targetFile)
                    setMem(merged)
                    onProgress(1f, "Synced ${newBars.size} $displaySymbol bars (total ${merged.size})")
                    return@withContext merged
                }
                setMem(cleanDisk)
                onProgress(1f, "Loaded ${cleanDisk.size} $displaySymbol 1m bars from cache")
                return@withContext cleanDisk
            }
        }

        val startDate = endDate.minusYears(yearsBack.toLong())
        val days = ArrayList<LocalDate>(yearsBack * 320)
        var d = startDate
        while (!d.isAfter(endDate)) {
            if (d.dayOfWeek != java.time.DayOfWeek.SATURDAY) {
                days.add(d)
            }
            d = d.plusDays(1)
        }

        val totalDays = days.size.coerceAtLeast(1)
        val dayBuckets = arrayOfNulls<List<Candle>>(days.size)
        val batchSize = 6
        var completed = 0

        for (startIdx in days.indices step batchSize) {
            val endIdx = minOf(startIdx + batchSize, days.size)
            val jobs = (startIdx until endIdx).map { idx ->
                async {
                    val dayDate = days[idx]
                    dayBuckets[idx] = fetchSingleDukascopyDay(dukascopyCode, dayDate)
                }
            }
            jobs.awaitAll()
            completed = endIdx
            val pct = completed.toFloat() / totalDays
            onProgress(pct * 0.92f, "Downloading $displaySymbol 1m: $completed / $totalDays days (${(pct * 100).toInt()}%)")
        }

        onProgress(0.95f, "Packing $displaySymbol 5-year 1m binary archive...")
        var totalBars = 0
        for (b in dayBuckets) {
            if (b != null) totalBars += b.size
        }
        val openMs = LongArray(totalBars)
        val openC = IntArray(totalBars)
        val highC = IntArray(totalBars)
        val lowC = IntArray(totalBars)
        val closeC = IntArray(totalBars)
        var ptr = 0
        for (b in dayBuckets) {
            if (b == null) continue
            for (c in b) {
                if (ptr > 0 && c.openTimeMs <= openMs[ptr - 1]) continue
                openMs[ptr] = c.openTimeMs
                openC[ptr] = kotlin.math.round(c.open * 100.0).toInt()
                highC[ptr] = kotlin.math.round(c.high * 100.0).toInt()
                lowC[ptr] = kotlin.math.round(c.low * 100.0).toInt()
                closeC[ptr] = kotlin.math.round(c.close * 100.0).toInt()
                ptr++
            }
        }
        val archive = if (ptr == totalBars) {
            PackedMinuteArchive(openMs, openC, highC, lowC, closeC)
        } else {
            PackedMinuteArchive(
                openMs.copyOf(ptr),
                openC.copyOf(ptr),
                highC.copyOf(ptr),
                lowC.copyOf(ptr),
                closeC.copyOf(ptr)
            )
        }
        if (archive.size > 0) {
            savePackedMinuteBinary(archive, targetFile)
            setMem(archive)
        }
        onProgress(1f, "Cached ${archive.size} $displaySymbol 1m bars (${startDate} to ${endDate})")
        archive
    }

    private suspend fun fetchSingleDukascopyDay(
        code: String,
        d: LocalDate,
        timeoutMs: Int = 8_000,
        maxAttempts: Int = 2
    ): List<Candle> {
        val url = String.format(
            Locale.US,
            "https://datafeed.dukascopy.com/datafeed/%s/%04d/%02d/%02d/BID_candles_min_1.bi5",
            code, d.year, d.monthValue - 1, d.dayOfMonth
        )
        for (attempt in 0 until maxAttempts) {
            val res = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs + 2_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Referer", "https://freeserv.dukascopy.com/")
                }
                try {
                    val codeResp = conn.responseCode
                    if (codeResp == 429) return@runCatching null // signal retry
                    if (codeResp != 200) return@runCatching emptyList<Candle>()
                    val raw = conn.inputStream.readBytes()
                    if (raw.isEmpty()) return@runCatching emptyList<Candle>()
                    val baseMs = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    val out = ArrayList<Candle>(1440)
                    DataInputStream(LZMAInputStream(ByteArrayInputStream(raw))).use { dis ->
                        val rec = ByteArray(24)
                        while (true) {
                            val first = dis.read()
                            if (first < 0) break
                            rec[0] = first.toByte()
                            dis.readFully(rec, 1, 23)
                            val row = DataInputStream(ByteArrayInputStream(rec))
                            val sec = Integer.toUnsignedLong(row.readInt())
                            val o = Integer.toUnsignedLong(row.readInt()) / 1000.0
                            val c = Integer.toUnsignedLong(row.readInt()) / 1000.0
                            val l = Integer.toUnsignedLong(row.readInt()) / 1000.0
                            val h = Integer.toUnsignedLong(row.readInt()) / 1000.0
                            val vol = row.readFloat().toDouble()
                            if (o == 0.0 && h == 0.0 && l == 0.0 && c == 0.0) continue
                            if (vol <= 0.0 && o == h && l == c && o == c) continue
                            if (l > 0.0 && l <= minOf(o, c) && h >= maxOf(o, c)) {
                                out.add(Candle(baseMs + sec * 1000L, o, h, l, c, vol.coerceAtLeast(0.0), 1, false))
                            }
                        }
                    }
                    out
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (res != null) return res
            if (attempt == 0) kotlinx.coroutines.delay(600L)
        }
        return emptyList()
    }

    /**
     * Loads or downloads the complete 5-year (2021-11-18 -> present) 1-minute BTCUSDT Spot archive
     * directly into packed integer-cent primitive arrays (~2.63M bars, ~63 MB heap/disk) and tops
     * up the current month via live Binance `/api/v3/klines`.
     */
    suspend fun ensurePackedMinuteFiveYearArchive(
        onProgress: (String) -> Unit = {}
    ): PackedMinuteArchive = withContext(Dispatchers.IO) {
        val archiveStartMs = 1_637_193_600_000L // 2021-11-18T00:00:00Z
        var archive = loadPackedMinuteBinary()

        if (archive == null || archive.size < 2_400_000) {
            val startYm = YearMonth.of(2021, 11)
            val nowYm = YearMonth.now(ZoneOffset.UTC)
            val months = mutableListOf<YearMonth>()
            var curYm = startYm
            while (curYm.isBefore(nowYm)) {
                months.add(curYm)
                curYm = curYm.plusMonths(1)
            }
            val totalMonths = months.size.coerceAtLeast(1)
            val doneCounter = java.util.concurrent.atomic.AtomicInteger(0)
            val sem = Semaphore(6)

            val chunks = coroutineScope {
                months.map { ym ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            val ymStr = ym.toString()
                            val url = "https://data.binance.vision/data/spot/monthly/klines/BTCUSDT/1m/BTCUSDT-1m-$ymStr.zip"
                            val parsed = runCatching {
                                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 10_000
                                    readTimeout = 25_000
                                }
                                try {
                                    if (conn.responseCode != 200) return@runCatching null
                                    val cap = 45_000
                                    var len = 0
                                    var tsArr = LongArray(cap)
                                    var oArr = IntArray(cap)
                                    var hArr = IntArray(cap)
                                    var lArr = IntArray(cap)
                                    var cArr = IntArray(cap)
                                    ZipInputStream(BufferedInputStream(conn.inputStream, 16384)).use { zis ->
                                        if (zis.nextEntry != null) {
                                            BufferedReader(InputStreamReader(zis, Charsets.UTF_8)).use { br ->
                                                var line = br.readLine()
                                                while (line != null) {
                                                    if (line.isNotEmpty() && line[0].isDigit()) {
                                                        val p1 = line.indexOf(',')
                                                        val p2 = if (p1 > 0) line.indexOf(',', p1 + 1) else -1
                                                        val p3 = if (p2 > 0) line.indexOf(',', p2 + 1) else -1
                                                        val p4 = if (p3 > 0) line.indexOf(',', p3 + 1) else -1
                                                        val p5 = if (p4 > 0) line.indexOf(',', p4 + 1) else -1
                                                        if (p5 > p4) {
                                                            val rawTs = line.substring(0, p1).toLongOrNull() ?: 0L
                                                            val tsMs = if (rawTs > 10_000_000_000_000L) rawTs / 1000L else rawTs
                                                            if (tsMs >= archiveStartMs) {
                                                                val oc = Math.round((line.substring(p1 + 1, p2).toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                                                                val hc = Math.round((line.substring(p2 + 1, p3).toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                                                                val lc = Math.round((line.substring(p3 + 1, p4).toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                                                                val cc = Math.round((line.substring(p4 + 1, p5).toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                                                                if (oc > 0 && hc >= lc && cc > 0) {
                                                                    if (len == tsArr.size) {
                                                                        val nextCap = tsArr.size + 4096
                                                                        tsArr = tsArr.copyOf(nextCap)
                                                                        oArr = oArr.copyOf(nextCap)
                                                                        hArr = hArr.copyOf(nextCap)
                                                                        lArr = lArr.copyOf(nextCap)
                                                                        cArr = cArr.copyOf(nextCap)
                                                                    }
                                                                    tsArr[len] = tsMs
                                                                    oArr[len] = oc
                                                                    hArr[len] = hc
                                                                    lArr[len] = lc
                                                                    cArr[len] = cc
                                                                    len++
                                                                }
                                                            }
                                                        }
                                                    }
                                                    line = br.readLine()
                                                }
                                            }
                                        }
                                    }
                                    if (len == 0) null
                                    else PackedMinuteArchive(
                                        tsArr.copyOf(len), oArr.copyOf(len), hArr.copyOf(len), lArr.copyOf(len), cArr.copyOf(len)
                                    )
                                } finally {
                                    conn.disconnect()
                                }
                            }.getOrNull()
                            val d = doneCounter.incrementAndGet()
                            if (d % 3 == 0 || d == totalMonths) {
                                onProgress("Syncing 5Y 1M Binance archive ($d/$totalMonths months)…")
                            }
                            parsed
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (chunks.isNotEmpty()) {
                val totalBars = chunks.sumOf { it.size }
                val allTs = LongArray(totalBars)
                val allO = IntArray(totalBars)
                val allH = IntArray(totalBars)
                val allL = IntArray(totalBars)
                val allC = IntArray(totalBars)
                var pos = 0
                for (ch in chunks) {
                    System.arraycopy(ch.openMs, 0, allTs, pos, ch.size)
                    System.arraycopy(ch.openCents, 0, allO, pos, ch.size)
                    System.arraycopy(ch.highCents, 0, allH, pos, ch.size)
                    System.arraycopy(ch.lowCents, 0, allL, pos, ch.size)
                    System.arraycopy(ch.closeCents, 0, allC, pos, ch.size)
                    pos += ch.size
                }
                archive = PackedMinuteArchive(allTs, allO, allH, allL, allC)
                savePackedMinuteBinary(archive)
            }
        }

        // Top up current month's 1m bars up to live time via Binance REST `/api/v3/klines`
        val base = archive
        if (base != null && base.size > 0) {
            val nowMs = System.currentTimeMillis()
            val lastMs = base.lastMs
            if (nowMs - lastMs > 120_000L) {
                onProgress("Topping up live 1M candles to present…")
                val tailBars = LinkedHashMap<Long, Candle>(8192)
                var cursor = lastMs + 60_000L
                for (page in 0 until 60) {
                    val batch = fetchBinanceKlines("1m", limit = 1000, startTimeMs = cursor).getOrNull().orEmpty()
                    if (batch.isEmpty()) break
                    for (c in batch) {
                        if (c.openTimeMs > lastMs) tailBars[c.openTimeMs] = c
                    }
                    val batchLast = batch.last().openTimeMs
                    if (batch.size < 1000 || batchLast + 60_000L >= nowMs) break
                    val nextCursor = batchLast + 60_000L
                    if (nextCursor <= cursor) break
                    cursor = nextCursor
                }
                if (tailBars.isNotEmpty()) {
                    val extra = tailBars.values.sortedBy { it.openTimeMs }
                    val n = base.size + extra.size
                    val first = base.firstMs
                    val last = extra.last().openTimeMs
                    val tmp = File(context.filesDir, "archive_1m_packed_5y.bin.tmp")
                    runCatching {
                        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 65536)).use { dos ->
                            dos.writeInt(0x4D494E35)
                            dos.writeInt(n)
                            dos.writeLong(first)
                            dos.writeLong(last)
                            for (i in 0 until base.size) {
                                dos.writeLong(base.openMs[i])
                                dos.writeInt(base.openCents[i])
                                dos.writeInt(base.highCents[i])
                                dos.writeInt(base.lowCents[i])
                                dos.writeInt(base.closeCents[i])
                            }
                            for (c in extra) {
                                dos.writeLong(c.openTimeMs)
                                dos.writeInt(Math.round(c.open * 100.0).toInt())
                                dos.writeInt(Math.round(c.high * 100.0).toInt())
                                dos.writeInt(Math.round(c.low * 100.0).toInt())
                                dos.writeInt(Math.round(c.close * 100.0).toInt())
                            }
                        }
                        tmp.renameTo(packedMinuteFile())
                    }
                    archive = null
                    System.gc()
                    archive = loadPackedMinuteBinary() ?: base
                }
            }
        }
        archive ?: PackedMinuteArchive(LongArray(0), IntArray(0), IntArray(0), IntArray(0), IntArray(0))
    }

    /**
     * Loads the full 5-year (2021-11-18 -> present) sub-hourly Binance Spot archive (`5m` or `3m`)
     * from cached binary, or downloads completed monthly zips from `data.binance.vision` + tops up live tail.
     */
    suspend fun ensureSubHourlyFiveYearArchive(
        interval: String,
        onProgress: (String) -> Unit = {}
    ): List<Candle> = withContext(Dispatchers.IO) {
        val stepMins = intervalToMinutes(interval).coerceAtLeast(1)
        val stepMs = stepMins * 60_000L
        val archiveStartMs = 1_637_193_600_000L // 2021-11-18T00:00:00Z
        val cacheKey = "archive_${interval}_5y"
        val minExpectedBars = if (stepMins <= 3) 650_000 else 400_000

        var candles = loadCandlesBinary(cacheKey)
        if (candles.size < minExpectedBars) {
            val startYm = YearMonth.of(2021, 11)
            val nowYm = YearMonth.now(ZoneOffset.UTC)
            val months = mutableListOf<YearMonth>()
            var curYm = startYm
            while (curYm.isBefore(nowYm)) {
                months.add(curYm)
                curYm = curYm.plusMonths(1)
            }
            val totalMonths = months.size.coerceAtLeast(1)
            var done = 0
            val sem = Semaphore(10)
            val monthlyChunks = coroutineScope {
                months.map { ym ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            val ymStr = ym.toString()
                            val url = "https://data.binance.vision/data/spot/monthly/klines/BTCUSDT/$interval/BTCUSDT-$interval-$ymStr.zip"
                            val parsed = runCatching {
                                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 10_000
                                    readTimeout = 20_000
                                }
                                try {
                                    if (conn.responseCode != 200) return@runCatching emptyList<Candle>()
                                    val list = ArrayList<Candle>(9200)
                                    ZipInputStream(BufferedInputStream(conn.inputStream, 16384)).use { zis ->
                                        val entry = zis.nextEntry
                                        if (entry != null) {
                                            BufferedReader(InputStreamReader(zis, Charsets.UTF_8)).use { br ->
                                                var line = br.readLine()
                                                while (line != null) {
                                                    if (line.isNotEmpty() && line[0].isDigit()) {
                                                        val p1 = line.indexOf(',')
                                                        val p2 = if (p1 > 0) line.indexOf(',', p1 + 1) else -1
                                                        val p3 = if (p2 > 0) line.indexOf(',', p2 + 1) else -1
                                                        val p4 = if (p3 > 0) line.indexOf(',', p3 + 1) else -1
                                                        val p5 = if (p4 > 0) line.indexOf(',', p4 + 1) else -1
                                                        val p6 = if (p5 > 0) line.indexOf(',', p5 + 1) else -1
                                                        if (p6 > p5) {
                                                            val rawTs = line.substring(0, p1).toLongOrNull() ?: 0L
                                                            val tsMs = if (rawTs > 10_000_000_000_000L) rawTs / 1000L else rawTs
                                                            if (tsMs >= archiveStartMs) {
                                                                val o = line.substring(p1 + 1, p2).toDoubleOrNull() ?: 0.0
                                                                val h = line.substring(p2 + 1, p3).toDoubleOrNull() ?: 0.0
                                                                val l = line.substring(p3 + 1, p4).toDoubleOrNull() ?: 0.0
                                                                val c = line.substring(p4 + 1, p5).toDoubleOrNull() ?: 0.0
                                                                val v = line.substring(p5 + 1, p6).toDoubleOrNull() ?: 0.0
                                                                if (o > 0.0 && h >= l && c > 0.0) {
                                                                    list.add(Candle(tsMs, o, h, l, c, v, stepMins, false))
                                                                }
                                                            }
                                                        }
                                                    }
                                                    line = br.readLine()
                                                }
                                            }
                                        }
                                    }
                                    list
                                } finally {
                                    conn.disconnect()
                                }
                            }.getOrDefault(emptyList())
                            synchronized(months) {
                                done++
                                if (done % 4 == 0 || done == totalMonths) {
                                    onProgress("Downloading 5Y Binance $interval archive ($done/$totalMonths months)…")
                                }
                            }
                            parsed
                        }
                    }
                }.awaitAll()
            }
            val mergedMap = LinkedHashMap<Long, Candle>(months.size * 9000)
            for (c in candles) mergedMap[c.openTimeMs] = c
            for (chunk in monthlyChunks) {
                for (c in chunk) mergedMap[c.openTimeMs] = c
            }
            if (mergedMap.isNotEmpty()) {
                candles = mergedMap.values.sortedBy { it.openTimeMs }
                saveCandlesBinary(cacheKey, candles)
            }
        }

        // Top up recent bars from archive tail (e.g. current month) up to live time via Binance REST klines
        val nowMs = System.currentTimeMillis()
        val lastMs = candles.lastOrNull()?.openTimeMs
        if (lastMs != null && nowMs - lastMs > stepMs) {
            onProgress("Topping up live $interval tail candles…")
            val tailMap = LinkedHashMap<Long, Candle>()
            var cursor = lastMs + stepMs
            for (page in 0 until 20) {
                val batch = fetchBinanceKlines(interval, limit = 1000, startTimeMs = cursor).getOrNull().orEmpty()
                if (batch.isEmpty()) break
                for (c in batch) tailMap[c.openTimeMs] = c
                val lastOpen = batch.last().openTimeMs
                if (batch.size < 1000 || lastOpen + stepMs >= nowMs) break
                val nextCursor = lastOpen + stepMs
                if (nextCursor <= cursor) break
                cursor = nextCursor
            }
            if (tailMap.isNotEmpty()) {
                val combinedMap = LinkedHashMap<Long, Candle>(candles.size + tailMap.size)
                for (c in candles) combinedMap[c.openTimeMs] = c
                for ((k, v) in tailMap) combinedMap[k] = v
                candles = combinedMap.values.sortedBy { it.openTimeMs }
                saveCandlesBinary(cacheKey, candles)
            }
        }
        candles
    }

    /**
     * Fetches up to [pages] * 1,000 recent 5m candles (~17 days at 5 pages) for true intraday Matrix sweeps.
     */
    suspend fun fetchBinance5mExtended(pages: Int = 5): List<Candle> = withContext(Dispatchers.IO) {
        val existing = loadCachedCandles("5m_ext")
        val all = LinkedHashMap<Long, Candle>(existing.size + pages * 1000)
        for (c in existing) all[c.openTimeMs] = c
        var endTime: Long? = null
        for (p in 0 until pages) {
            val urlStr = if (endTime == null) {
                "https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=5m&limit=1000"
            } else {
                "https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=5m&limit=1000&endTime=$endTime"
            }
            val batch = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }
                try {
                    if (conn.responseCode != 200) return@runCatching emptyList<Candle>()
                    val txt = conn.inputStream.bufferedReader().readText()
                    val arr = JSONArray(txt)
                    val list = ArrayList<Candle>(arr.length())
                    for (i in 0 until arr.length()) {
                        val row = arr.getJSONArray(i)
                        list.add(
                            Candle(
                                openTimeMs = row.getLong(0),
                                open = row.getString(1).toDouble(),
                                high = row.getString(2).toDouble(),
                                low = row.getString(3).toDouble(),
                                close = row.getString(4).toDouble(),
                                volume = row.getString(5).toDouble(),
                                minutesCovered = 5
                            )
                        )
                    }
                    list
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(emptyList())
            if (batch.isEmpty()) break
            for (c in batch) all[c.openTimeMs] = c
            endTime = batch.first().openTimeMs - 1L
        }
        val sorted = all.values.sortedBy { it.openTimeMs }
        if (sorted.isNotEmpty()) saveCandlesBinary("5m_ext", sorted.takeLast(8000))
        sorted
    }

    /**
     * Fetches real 1-second Binance klines for a recent window and packs them into 10-second OHLC integer cents
     * for verified Bar Magnifier replay.
     */
    suspend fun fetchBinance1sAs10s(startMs: Long, endMs: Long): IntArray = withContext(Dispatchers.IO) {
        val count10s = (((endMs - startMs) / 10_000L).toInt()).coerceIn(0, 3600)
        if (count10s <= 0) return@withContext IntArray(0)
        val packed = IntArray(count10s * 4)
        var cursor = startMs
        while (cursor < endMs) {
            val batchEnd = minOf(endMs, cursor + 999_000L)
            val url = "https://data-api.binance.vision/api/v3/klines?symbol=BTCUSDT&interval=1s&startTime=$cursor&endTime=$batchEnd&limit=1000"
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                try {
                    if (conn.responseCode == 200) {
                        val arr = JSONArray(conn.inputStream.bufferedReader().readText())
                        for (i in 0 until arr.length()) {
                            val r = arr.getJSONArray(i)
                            val t = r.getLong(0)
                            val bucket = ((t - startMs) / 10_000L).toInt()
                            if (bucket !in 0 until count10s) continue
                            val at = bucket * 4
                            val o = Math.round(r.getString(1).toDouble() * 100.0).toInt()
                            val h = Math.round(r.getString(2).toDouble() * 100.0).toInt()
                            val l = Math.round(r.getString(3).toDouble() * 100.0).toInt()
                            val c = Math.round(r.getString(4).toDouble() * 100.0).toInt()
                            if (packed[at] == 0) {
                                packed[at] = o; packed[at + 1] = h; packed[at + 2] = l; packed[at + 3] = c
                            } else {
                                packed[at + 1] = maxOf(packed[at + 1], h)
                                packed[at + 2] = minOf(packed[at + 2], l)
                                packed[at + 3] = c
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
            cursor = batchEnd + 1000L
        }
        packed
    }

    fun mergeCandles(base: List<Candle>, extra: List<Candle>): List<Candle> {
        if (extra.isEmpty()) return base
        val map = LinkedHashMap<Long, Candle>(base.size + extra.size)
        for (c in base) map[c.openTimeMs] = c
        for (c in extra) map[c.openTimeMs] = c
        return map.values.sortedBy { it.openTimeMs }
    }

    fun aggregateCandles(source: List<Candle>, targetMinutes: Int): List<Candle> {
        if (source.isEmpty()) return emptyList()
        val bucketMs = targetMinutes * 60_000L
        val out = ArrayList<Candle>(source.size / 2 + 1)
        var curBucket = -1L
        var o = 0.0
        var h = Double.NEGATIVE_INFINITY
        var l = Double.POSITIVE_INFINITY
        var c = 0.0
        var v = 0.0
        var mins = 0
        var partial = false

        for (bar in source) {
            val b = (bar.openTimeMs / bucketMs) * bucketMs
            if (b != curBucket) {
                if (curBucket >= 0L) {
                    out.add(Candle(curBucket, o, h, l, c, v, mins, partial || mins < targetMinutes))
                }
                curBucket = b
                o = bar.open
                h = bar.high
                l = bar.low
                c = bar.close
                v = bar.volume
                mins = bar.minutesCovered
                partial = bar.isPartial
            } else {
                if (bar.high > h) h = bar.high
                if (bar.low < l) l = bar.low
                c = bar.close
                v += bar.volume
                mins += bar.minutesCovered
                if (bar.isPartial) partial = true
            }
        }
        if (curBucket >= 0L) {
            out.add(Candle(curBucket, o, h, l, c, v, mins, partial || mins < targetMinutes))
        }
        return out
    }

    // --- Real 5-Year Selected Partial Strategy Run ---

    suspend fun loadSelectedRunPayload(): StrategyRunPayload = withContext(Dispatchers.IO) {
        var fromUtc = "2021-11-18T00:00:00.000Z"
        var toUtc = "2026-11-18T08:24:00.000Z"
        var sha = ""
        var engineDd: Double? = null
        val boxes = ArrayList<SessionBox>(11_000)
        val plans = ArrayList<ZonePlan>(5_500)
        val trades = ArrayList<RawTradeLeg>(4_200)

        context.assets.open("data/selected_run.json").use { stream ->
            JsonReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "from" -> fromUtc = reader.nextString()
                        "toExclusive" -> toUtc = reader.nextString()
                        "scriptSha256" -> sha = reader.nextString()
                        "result" -> {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "dd" -> engineDd = readNullableDouble(reader)
                                    "art" -> parseArtObject(reader, boxes, plans)
                                    "trades" -> parseTradesArray(reader, trades)
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
        }

        StrategyRunPayload(
            label = "Selected Partial (5Y PineTS Run)",
            scriptSha256 = sha,
            fromUtc = fromUtc,
            toUtc = toUtc,
            boxes = boxes,
            plans = plans,
            rawLegs = trades,
            brokerEngineDrawdown = engineDd
        )
    }

    private fun parseArtObject(
        reader: JsonReader,
        boxes: MutableList<SessionBox>,
        plans: MutableList<ZonePlan>
    ) {
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "boxes" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var left = 0L
                        var right = 0L
                        var top = 0.0
                        var bottom = 0.0
                        var borderColor = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "left" -> left = reader.nextLong()
                                "right" -> right = reader.nextLong()
                                "top" -> top = reader.nextDouble()
                                "bottom" -> bottom = reader.nextDouble()
                                "border_color" -> borderColor = readNullableString(reader) ?: ""
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        val kind = when (borderColor.lowercase()) {
                            "#a78bfa" -> BoxKind.TOKYO
                            "#f59e0b" -> BoxKind.GAP
                            "#22d3ee" -> BoxKind.LONDON
                            "#10b981" -> BoxKind.ZONE_BUY
                            "#14b8a6" -> BoxKind.ZONE_SELL
                            else -> BoxKind.TOKYO
                        }
                        val label = when (kind) {
                            BoxKind.TOKYO -> "Tokyo"
                            BoxKind.GAP -> "Gap"
                            BoxKind.LONDON -> "London"
                            BoxKind.ZONE_BUY -> "Buy Zone"
                            BoxKind.ZONE_SELL -> "Sell Zone"
                        }
                        boxes.add(SessionBox(left, right, top, bottom, kind, label))
                    }
                    reader.endArray()
                }
                "plans" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var id = ""
                        var session = 0L
                        var zone = "A"
                        var start = 0L
                        var end = 0L
                        var price = 0.0
                        var stop = 0.0
                        var initialStop = 0.0
                        var target = 0.0
                        var partialTarget: Double? = null
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = reader.nextString()
                                "session" -> session = reader.nextLong()
                                "zone" -> zone = reader.nextString()
                                "start" -> start = reader.nextLong()
                                "end" -> end = reader.nextLong()
                                "price" -> price = reader.nextDouble()
                                "stop" -> stop = reader.nextDouble()
                                "initialStop" -> initialStop = reader.nextDouble()
                                "target" -> target = reader.nextDouble()
                                "partialTarget" -> partialTarget = readNullableDouble(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        plans.add(
                            ZonePlan(
                                id = id,
                                sessionMs = session,
                                zone = zone,
                                startMs = start,
                                endMs = end,
                                entryPrice = price,
                                stopPrice = stop,
                                initialStopPrice = if (initialStop > 0.0) initialStop else stop,
                                targetPrice = target,
                                partialTargetPrice = partialTarget
                            )
                        )
                    }
                    reader.endArray()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (boxes.isNotEmpty() && plans.isNotEmpty()) {
            val plansByStart = plans.groupBy { it.startMs }
            for (i in boxes.indices) {
                val b = boxes[i]
                if (b.kind == BoxKind.ZONE_BUY || b.kind == BoxKind.ZONE_SELL) {
                    val candidates = plansByStart[b.leftMs] ?: continue
                    val matched = candidates.firstOrNull { p ->
                        val pTop = kotlin.math.max(p.entryPrice, p.initialStopPrice)
                        val pBot = kotlin.math.min(p.entryPrice, p.initialStopPrice)
                        kotlin.math.abs(pTop - b.top) < 1.0 && kotlin.math.abs(pBot - b.bottom) < 1.0
                    }
                    if (matched != null) {
                        boxes[i] = b.copy(label = "Zone ${matched.zone}")
                    }
                }
            }
        }
    }

    private fun parseTradesArray(reader: JsonReader, trades: MutableList<RawTradeLeg>) {
        reader.beginArray()
        while (reader.hasNext()) {
            var id = ""
            var entry = 0L
            var price = 0.0
            var size = 0.0
            var exit: Long? = null
            var exitPrice: Double? = null
            var exitId: String? = null
            var exitComment: String? = null
            var pnl: Double? = null
            var mfe = 0.0
            var mae = 0.0
            var highOpen: Double? = null
            var lowOpen: Double? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "id" -> id = reader.nextString()
                    "entry" -> entry = reader.nextLong()
                    "price" -> price = reader.nextDouble()
                    "size" -> size = reader.nextDouble()
                    "exit" -> exit = readNullableLong(reader)
                    "exitPrice" -> exitPrice = readNullableDouble(reader)
                    "exitId" -> exitId = readNullableString(reader)
                    "exitComment" -> exitComment = readNullableString(reader)
                    "pnl" -> pnl = readNullableDouble(reader)
                    "mfe" -> mfe = readNullableDouble(reader) ?: 0.0
                    "mae" -> mae = readNullableDouble(reader) ?: 0.0
                    "highWhileOpen" -> highOpen = readNullableDouble(reader)
                    "lowWhileOpen" -> lowOpen = readNullableDouble(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            trades.add(
                RawTradeLeg(
                    id = id,
                    entryMs = entry,
                    entryPrice = price,
                    size = size,
                    exitMs = exit,
                    exitPrice = exitPrice,
                    exitId = exitId,
                    exitComment = exitComment,
                    brokerPnl = pnl,
                    mfe = mfe,
                    mae = mae,
                    highWhileOpen = highOpen,
                    lowWhileOpen = lowOpen
                )
            )
        }
        reader.endArray()
    }

    // --- Real Strategy Pine Scripts ---

    suspend fun loadPineScript(template: StrategyPresetTemplate): String = withContext(Dispatchers.IO) {
        loadPineDraft(template.id) ?: context.assets.open(template.assetFile).bufferedReader().use { it.readText() }
    }

    suspend fun loadOriginalPineScript(template: StrategyPresetTemplate): String = withContext(Dispatchers.IO) {
        context.assets.open(template.assetFile).bufferedReader().use { it.readText() }
    }

    suspend fun listPineAssetFiles(): List<PineAssetFile> = withContext(Dispatchers.IO) {
        val names = runCatching {
            context.assets.list("strategies")?.filter { it.endsWith(".pine", ignoreCase = true) }.orEmpty()
        }.getOrDefault(emptyList())

        val preferredOrder = listOf(
            "Tokyo-London-Four-Zone-Partial.pine",
            "Tokyo-London-Four-Zone.pine",
            "Tokyo-London-Four-Zone-Ready.pine",
            "Tokyo-London-Four-Zone-Baseline.pine",
            "Tokyo-London-Fibonacci.pine",
            "No-Wick-Retest-Backtest.pine",
            "No-Wick-Retest-Close-Legacy.pine"
        )

        val sortedNames = names.sortedWith(
            compareBy<String> { name ->
                val idx = preferredOrder.indexOf(name)
                if (idx >= 0) idx else Int.MAX_VALUE
            }.thenBy { it }
        )

        sortedNames.map { fileName ->
            val path = "strategies/$fileName"
            val text = runCatching {
                context.assets.open(path).bufferedReader().use { it.readText() }
            }.getOrDefault("")
            val lines = if (text.isEmpty()) emptyList() else text.lines()
            val version = lines.firstNotNullOfOrNull { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("//@version=")) "v${trimmed.removePrefix("//@version=").trim()}" else null
            } ?: "Pine"
            val strategyTitle = Regex("""(?:strategy|indicator)\s*\(\s*"([^"]+)"""")
                .find(text)
                ?.groupValues
                ?.getOrNull(1)
                ?.takeIf { it.isNotBlank() }
                ?: fileName.removeSuffix(".pine").replace('-', ' ')
            PineAssetFile(
                fileName = fileName,
                assetPath = path,
                title = strategyTitle,
                version = version,
                lineCount = lines.size,
                byteSize = text.toByteArray(Charsets.UTF_8).size
            )
        }
    }

    suspend fun loadPineAssetContent(assetPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open(assetPath).bufferedReader().use { it.readText() }
        }.getOrDefault("// Unable to load $assetPath")
    }

    // --- Real Confluence Optimizer Matrix (125+ screened configurations) ---

    suspend fun loadOptimizerCandidates(): List<OptimizerCandidate> = withContext(Dispatchers.IO) {
        val text = context.assets.open("data/confluence_study.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val out = mutableListOf<OptimizerCandidate>()

        fun parseSnap(obj: JSONObject?): PeriodMetricSnapshot {
            if (obj == null) return PeriodMetricSnapshot(0, 0.0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
            return PeriodMetricSnapshot(
                trades = obj.optInt("trades", 0),
                pnl = obj.optDouble("pnl", 0.0),
                wins = obj.optInt("wins", 0),
                losses = obj.optInt("losses", 0),
                flat = obj.optInt("flat", 0),
                maxWins = obj.optInt("maxWins", 0),
                maxLosses = obj.optInt("maxLosses", 0),
                dd = obj.optDouble("dd", 0.0),
                pf = obj.optDouble("pf", 0.0),
                winRate = obj.optDouble("winRate", 0.0)
            )
        }

        fun parseEntry(item: JSONObject, rank: Int): OptimizerCandidate {
            val preset = item.optJSONObject("preset")
            val buffer = preset?.optDouble("buffer", 0.0) ?: 0.0
            val be = preset?.optDouble("breakEvenR", 1.5) ?: 1.5
            val carry = preset?.optString("carryMode", "zones") ?: "zones"
            val zArr = preset?.optJSONArray("zones")
            val zones = mutableListOf<ZoneParamConfig>()
            if (zArr != null) {
                for (i in 0 until zArr.length()) {
                    val z = zArr.getJSONObject(i)
                    zones.add(
                        ZoneParamConfig(
                            zone = z.optString("name", "A"),
                            isBuy = z.optInt("dir", 1) > 0,
                            enabled = true,
                            entryRatio = z.optDouble("entry", 0.0),
                            stopRatio = z.optDouble("stop", 0.0),
                            targetRatio = z.optDouble("target", 1.0),
                            breakEvenR = z.optDouble("breakEvenR", be),
                            expiryMinutes = z.optInt("expiryMinutes", 960),
                            partialPercent = (z.optDouble("partialFraction", 0.0) * 100.0).toInt(),
                            partialR = z.optDouble("partialR", 1.0)
                        )
                    )
                }
            }
            val periods = item.optJSONArray("periods")
            val train = if (periods != null && periods.length() > 0) parseSnap(periods.optJSONObject(0)) else parseSnap(null)
            val validation = if (periods != null && periods.length() > 1) parseSnap(periods.optJSONObject(1)) else parseSnap(null)
            val holdout = if (periods != null && periods.length() > 2) parseSnap(periods.optJSONObject(2)) else parseSnap(null)

            val exits = mutableMapOf<String, Int>()
            val exObj = item.optJSONObject("exitCounts")
            if (exObj != null) {
                val keys = exObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    exits[k] = exObj.optInt(k, 0)
                }
            }
            val extraBps = item.optJSONObject("extraOneBasisPointPerSide")?.optDouble("pnl")
            return OptimizerCandidate(
                rank = rank,
                name = item.optString("name", "Candidate $rank"),
                buffer = buffer,
                breakEvenR = be,
                carryMode = carry,
                all = parseSnap(item.optJSONObject("all")),
                train = train,
                validation = validation,
                holdout = holdout,
                exitCounts = exits,
                extraBpsPnl = extraBps,
                zones = zones
            )
        }

        root.optJSONObject("baseline")?.let { out.add(parseEntry(it, 0)) }
        val trials = root.optJSONArray("trials")
        if (trials != null) {
            for (i in 0 until trials.length()) {
                out.add(parseEntry(trials.getJSONObject(i), i + 1))
            }
        }
        // Rank by train + validation quality (never tuning on holdout)
        val sorted = out.sortedByDescending { c ->
            val tvPf = (c.train.pf + c.validation.pf) / 2.0
            val tvPnl = c.train.pnl + c.validation.pnl
            tvPnl * tvPf
        }.mapIndexed { idx, c -> c.copy(rank = idx + 1) }
        sorted
    }

    // --- Real Pre-Trade / Stop Study Reports ---

    suspend fun loadPreTradeSummaries(): Pair<String, List<PreTradeFilterSummary>> = withContext(Dispatchers.IO) {
        val text = context.assets.open("data/pretrade_comparison.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val method = root.optString("method", "")
        val arr = root.optJSONArray("summaries") ?: JSONArray()

        fun parseSnap(obj: JSONObject?): PeriodMetricSnapshot {
            if (obj == null) return PeriodMetricSnapshot(0, 0.0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
            return PeriodMetricSnapshot(
                trades = obj.optInt("trades", 0),
                pnl = obj.optDouble("pnl", 0.0),
                wins = obj.optInt("wins", 0),
                losses = obj.optInt("losses", 0),
                flat = obj.optInt("flat", 0),
                maxWins = obj.optInt("maxWins", 0),
                maxLosses = obj.optInt("maxLosses", 0),
                dd = obj.optDouble("dd", 0.0),
                pf = obj.optDouble("pf", 0.0),
                winRate = obj.optDouble("winRate", 0.0)
            )
        }

        val out = ArrayList<PreTradeFilterSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val periods = s.optJSONArray("periods")
            val p0 = periods?.optJSONObject(0)
            val p1 = periods?.optJSONObject(1)
            val p2 = periods?.optJSONObject(2)
            out.add(
                PreTradeFilterSummary(
                    which = s.optString("which", ""),
                    rule = s.optString("rule", ""),
                    before = parseSnap(s.optJSONObject("before")),
                    after = parseSnap(s.optJSONObject("after")),
                    actualBrokerNet = s.optDouble("actualBrokerNet", 0.0),
                    removedPositions = s.optInt("removedOriginalPositions", 0),
                    removedLosses = s.optInt("removedDecisiveLosses", 0),
                    removedWins = s.optInt("removedTPWins", 0),
                    lossDollarsAvoided = s.optDouble("lossDollarsAvoided", 0.0),
                    profitDollarsMissed = s.optDouble("profitableDollarsMissed", 0.0),
                    newPositions = s.optInt("newPositions", 0),
                    newPositionPnl = s.optDouble("newPositionPnl", 0.0),
                    trainBefore = p0?.let { parseSnap(it.optJSONObject("before")) },
                    trainAfter = p0?.let { parseSnap(it.optJSONObject("after")) },
                    valBefore = p1?.let { parseSnap(it.optJSONObject("before")) },
                    valAfter = p1?.let { parseSnap(it.optJSONObject("after")) },
                    finalBefore = p2?.let { parseSnap(it.optJSONObject("before")) },
                    finalAfter = p2?.let { parseSnap(it.optJSONObject("after")) }
                )
            )
        }
        method to out
    }

    suspend fun loadPreTradeCases(): List<PreTradeCase> = withContext(Dispatchers.IO) {
        val out = ArrayList<PreTradeCase>(2900)
        context.assets.open("data/pretrade_trades.csv").use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { br ->
                br.readLine() // skip header
                while (true) {
                    val line = br.readLine() ?: break
                    if (line.isBlank()) continue
                    val cols = parseCsvLine(line)
                    if (cols.size < 27) continue
                    out.add(
                        PreTradeCase(
                            orderId = cols[0],
                            entryUtc = cols[1],
                            entryIst = cols[2],
                            zone = cols[14],
                            outcome = cols[6],
                            reportedPnl = cols[4].toDoubleOrNull() ?: 0.0,
                            brokerPnl = cols[5].toDoubleOrNull() ?: 0.0,
                            category = cols[11],
                            wideGapWouldSkip = cols[12].equals("true", ignoreCase = true),
                            gapRangePct = cols[16].toDoubleOrNull() ?: 0.0,
                            entryAgeMin = cols[15].toIntOrNull() ?: 0,
                            atrPct = cols[20].toDoubleOrNull() ?: 0.0,
                            momentum15Atr = cols[26].toDoubleOrNull() ?: 0.0
                        )
                    )
                }
            }
        }
        out
    }

    // --- Real Data Provenance & Audit Records ---

    suspend fun loadDataProvenance(): DataProvenance = withContext(Dispatchers.IO) {
        val intrabarText = context.assets.open("data/intrabar_summary.json").bufferedReader().use { it.readText() }
        val intrabar = JSONObject(intrabarText)

        val corrText = context.assets.open("data/candle_corrections.json").bufferedReader().use { it.readText() }
        val corrRoot = JSONObject(corrText)
        val corrArr = corrRoot.optJSONArray("corrections") ?: JSONArray()
        val corrections = ArrayList<CandleCorrectionRecord>(corrArr.length())
        for (i in 0 until corrArr.length()) {
            val c = corrArr.getJSONObject(i)
            val orig = c.optJSONArray("originalOHLC")
            val prop = c.optJSONArray("proposedOHLC")
            val origList = (0 until (orig?.length() ?: 0)).map { (orig!!.getDouble(it)) / 100.0 }
            val propList = (0 until (prop?.length() ?: 0)).map { (prop!!.getDouble(it)) / 100.0 }
            corrections.add(
                CandleCorrectionRecord(
                    startMs = c.optLong("start", 0L),
                    utc = c.optString("utc", ""),
                    ist = c.optString("ist", ""),
                    originalOhlc = origList,
                    correctedOhlc = propList,
                    agreement = c.optBoolean("agreement", true),
                    sourceUrl = c.optString("minuteSource", "")
                )
            )
        }

        val gaps = intrabar.optJSONArray("chartGaps")
        val gapDesc = if (gaps != null && gaps.length() > 0) {
            val g = gaps.getJSONObject(0)
            val st = g.getJSONObject("start").optString("utc")
            val en = g.getJSONObject("endExclusive").optString("utc")
            val m = g.optInt("minutes", 80)
            "$m missing minutes ($st to $en — Binance spot halt)"
        } else "80 missing minutes (2023-03-24T12:40Z to 14:00Z)"

        val earlyArr = intrabar.optJSONArray("sourceEarlyCloses")
        val earlyList = mutableListOf<String>()
        if (earlyArr != null) {
            for (i in 0 until earlyArr.length()) {
                val e = earlyArr.getJSONObject(i)
                earlyList.add("${e.getJSONObject("open").optString("utc")} → closed ${e.getJSONObject("close").optString("utc")}")
            }
        }

        DataProvenance(
            exchange = "Binance Spot",
            symbol = "BTC/USDT",
            startUtc = intrabar.optJSONObject("start")?.optString("utc") ?: "2021-11-18T00:00:00Z",
            endUtc = intrabar.optJSONObject("endExclusive")?.optString("utc") ?: "2026-11-18T08:25:00Z",
            totalMinutes = intrabar.optInt("chartMinutes", 2_629_865),
            verifiedIntrabarMinutes = intrabar.optInt("verifiedMinutes", 2_629_864),
            intrabarDays = intrabar.optInt("days", 1827),
            missingMinutes = intrabar.optInt("missingChartMinutes", 80),
            gapDescription = gapDesc,
            earlyCloses = earlyList,
            corrections = corrections
        )
    }

    fun getPreservedAuditRecords(selectedSha: String): List<PreservedAuditRecord> = listOf(
        PreservedAuditRecord(
            title = "Selected Active Preset (Four-Zone Partial)",
            presetId = "Tokyo-London-Four-Zone-Partial.pine",
            scriptSha256 = selectedSha.ifBlank { "fca6d6eb300287c44e2981e791a0ea3637c18cdc77e27c7945c61223b83622a3" },
            dateRange = "2021-11-18 → 2026-11-18 (5Y 1m Native Bounded)",
            reportedNet = 30231.97,
            brokerNet = 29460.10,
            closedTrades = 2861,
            winRate = 29.11,
            winRateConvention = "TP/SL-only WR (684 / 2,350; 511 BE/time excluded)",
            profitFactor = 1.1916,
            drawdown = 3583.81,
            reconciliationDiff = "8.00e-11 USDT (float-exact)",
            notes = "Zone A takes 50% at 1R with lot-rounded runner; Zone B BE at 1R; A/C/D BE at 1.5R; fixed $100 risk; no compounding."
        ),
        PreservedAuditRecord(
            title = "P05 Four-Zone (Uniform 1.5R BE)",
            presetId = "Tokyo-London-Four-Zone.pine",
            scriptSha256 = "preserved-p05-1m-native-bounded",
            dateRange = "2021-11-18 → 2026-11-18 (5Y 1m Native Bounded)",
            reportedNet = 36682.69,
            brokerNet = 36683.11,
            closedTrades = 2861,
            winRate = 15.41,
            winRateConvention = "Legacy all-closed-trades WR (incl. BE & time exits)",
            profitFactor = 1.2119,
            drawdown = 4457.15,
            reconciliationDiff = "0.4166 USDT open-entry fee reconciled",
            notes = "Optimizer-selected P05 geometry (A 0.3/0/1.9, B -2.2/-2.5/-0.5, C 2.1/2.6/-0.5, D 2.8/3.4/0.3), zero buffer, uniform 1.5R BE."
        ),
        PreservedAuditRecord(
            title = "Original Tokyo-London Fibonacci",
            presetId = "Tokyo-London-Fibonacci.pine",
            scriptSha256 = "preserved-original-fib-native",
            dateRange = "2021-11-18 → 2026-11-18 (5Y 1m Native Bounded)",
            reportedNet = 9925.49,
            brokerNet = 9925.49,
            closedTrades = 772,
            winRate = 34.84,
            winRateConvention = "All closed trades",
            profitFactor = 1.16,
            drawdown = 2410.20,
            reconciliationDiff = "1.20e-10 USDT (float-exact)",
            notes = "Unchanged original 3-zone Tokyo-London Fibonacci strategy preserved for baseline parity."
        )
    )

    // --- Helpers ---

    private fun readNullableDouble(r: JsonReader): Double? {
        return if (r.peek() == JsonToken.NULL) {
            r.nextNull(); null
        } else r.nextDouble()
    }

    private fun readNullableLong(r: JsonReader): Long? {
        return if (r.peek() == JsonToken.NULL) {
            r.nextNull(); null
        } else r.nextLong()
    }

    private fun readNullableString(r: JsonReader): String? {
        return if (r.peek() == JsonToken.NULL) {
            r.nextNull(); null
        } else r.nextString()
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"'); i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    fun loadCustomPineScripts(): List<SavedPineScript> {
        val raw = prefs.getString("custom_pine_scripts_v1", null)
        val loaded = if (raw == null) emptyList() else runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedPineScript(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    kind = o.optString("kind", "strategy"),
                    code = o.getString("code"),
                    subtitle = o.optString("subtitle", "Custom Pine v6 script"),
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
        val out = loaded.toMutableList()
        if (out.none { it.id == "xau_a_zone" || it.name == "XAU-A ZONE" }) {
            val basePine = runCatching {
                context.assets.open("Tokyo-London-Four-Zone-Partial.pine").bufferedReader().use { it.readText() }
            }.getOrDefault("")
            val xauAPine = basePine
                .replace("strategy(\"Tokyo-London Fibonacci | Four Zone P05\", \"TL Four Zone P05\"", "strategy(\"XAU-A ZONE\", \"XAU-A\"")
                .replace("var array<bool> researchEnabled = array.from(true, true, true, true)", "var array<bool> researchEnabled = array.from(true, false, false, false)")
            out += SavedPineScript(
                id = "xau_a_zone",
                name = "XAU-A ZONE",
                kind = "strategy",
                code = xauAPine,
                subtitle = "XAUUSD Zone A BUY • 50% @ 1.0R • 1.5R BE",
                createdAtMs = 1796905000000L
            )
        }
        if (out.none { it.id == "tl_fib_native_research" || it.name == "TL Fib Native Research" }) {
            val nativePine = runCatching {
                context.assets.open("strategies/Tokyo-London-Native-Research.pine").bufferedReader().use { it.readText() }
            }.getOrDefault("")
            out += SavedPineScript(
                id = "tl_fib_native_research",
                name = "TL Fib Native Research",
                kind = "strategy",
                code = nativePine,
                subtitle = "36 Presets • Auto XAU/NAS • Trend EMA",
                createdAtMs = 1796906000000L
            )
        }
        return out
    }

    fun saveCustomPineScripts(list: List<SavedPineScript>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("kind", s.kind)
                put("code", s.code)
                put("subtitle", s.subtitle)
                put("createdAtMs", s.createdAtMs)
            })
        }
        prefs.edit().putString("custom_pine_scripts_v1", arr.toString()).apply()
    }

    fun loadSavedMatrixPresets(): List<SavedMatrixPreset> {
        val raw = prefs.getString("saved_matrix_presets_v1", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedMatrixPreset(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    isCombined = o.optBoolean("isCombined", false),
                    summary = o.optString("summary", ""),
                    pineCode = o.getString("pineCode"),
                    savedAtMs = o.optLong("savedAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun loadStrategyAdvisorResults(): List<StrategyAdvisorResult> {
        val raw = prefs.getString("strategy_advisor_results_v1", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val order = o.optJSONArray("order")?.let { a ->
                    (0 until a.length()).mapNotNull { AdvisorStage.entries.firstOrNull { s -> s.name == a.optString(it) } }
                } ?: return@mapNotNull null
                StrategyAdvisorResult(
                    id = o.getString("id"), symbol = MarketSymbol.valueOf(o.getString("symbol")),
                    stageOrder = order, beMode = o.optString("beMode", "NONE"),
                    beTriggerR = o.optDouble("beTriggerR", 0.0), beProfitR = o.optDouble("beProfitR", 0.0),
                    slCushionR = o.optDouble("slCushionR", 0.0), tpTrimR = o.optDouble("tpTrimR", 0.0),
                    excludedDays = o.optString("days", "").split(',').filter { it.isNotBlank() }.toSet(),
                    excludedHours = o.optString("hours", "").split(',').mapNotNull { it.toIntOrNull() }.toSet(),
                    trades = o.optInt("trades", 0), netPnl = o.optDouble("netPnl", 0.0),
                    winRate = o.optDouble("winRate", 0.0), profitFactor = o.optDouble("profitFactor", 0.0),
                    maxDrawdown = o.optDouble("maxDrawdown", 0.0), maxLossStreak = o.optInt("maxLossStreak", 0),
                    curveSmoothness = o.optDouble("curveSmoothness", 0.0), score = o.optDouble("score", 0.0),
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveStrategyAdvisorResults(list: List<StrategyAdvisorResult>) {
        val arr = JSONArray()
        list.take(50).forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id); put("symbol", r.symbol.name); put("order", JSONArray(r.stageOrder.map { it.name }))
                put("beMode", r.beMode); put("beTriggerR", r.beTriggerR); put("beProfitR", r.beProfitR)
                put("slCushionR", r.slCushionR); put("tpTrimR", r.tpTrimR)
                put("days", r.excludedDays.joinToString(",")); put("hours", r.excludedHours.joinToString(","))
                put("trades", r.trades); put("netPnl", r.netPnl); put("winRate", r.winRate); put("profitFactor", r.profitFactor)
                put("maxDrawdown", r.maxDrawdown); put("maxLossStreak", r.maxLossStreak); put("curveSmoothness", r.curveSmoothness)
                put("score", r.score); put("createdAtMs", r.createdAtMs)
            })
        }
        prefs.edit().putString("strategy_advisor_results_v1", arr.toString()).apply()
    }


    fun saveSavedMatrixPresets(list: List<SavedMatrixPreset>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("isCombined", p.isCombined)
                put("summary", p.summary)
                put("pineCode", p.pineCode)
                put("savedAtMs", p.savedAtMs)
            })
        }
        prefs.edit().putString("saved_matrix_presets_v1", arr.toString()).apply()
    }

    fun loadCustomThemePalette(): CustomThemePalette {
        val raw = prefs.getString("custom_theme_palette_v1", null) ?: return CustomThemePalette()
        return runCatching {
            val o = JSONObject(raw)
            CustomThemePalette(
                enabled = o.optBoolean("enabled", false),
                bullishHex = o.optLong("bullishHex", 0xFF10B981L),
                bearishHex = o.optLong("bearishHex", 0xFFEF4444L),
                accentHex = o.optLong("accentHex", 0xFF38BDF8L),
                tokyoAlpha = o.optDouble("tokyoAlpha", 0.14).toFloat(),
                gapAlpha = o.optDouble("gapAlpha", 0.14).toFloat(),
                londonAlpha = o.optDouble("londonAlpha", 0.12).toFloat(),
                gridAlpha = o.optDouble("gridAlpha", 0.16).toFloat()
            )
        }.getOrDefault(CustomThemePalette())
    }

    fun saveCustomThemePalette(p: CustomThemePalette) {
        val o = JSONObject().apply {
            put("enabled", p.enabled)
            put("bullishHex", p.bullishHex)
            put("bearishHex", p.bearishHex)
            put("accentHex", p.accentHex)
            put("tokyoAlpha", p.tokyoAlpha.toDouble())
            put("gapAlpha", p.gapAlpha.toDouble())
            put("londonAlpha", p.londonAlpha.toDouble())
            put("gridAlpha", p.gridAlpha.toDouble())
        }
        prefs.edit().putString("custom_theme_palette_v1", o.toString()).apply()
    }

    private fun matrixSnapshotFileName(symbolKey: String): String =
        if (symbolKey.isBlank() || symbolKey == "BTCUSDT") "matrix_fundingpips_v1_latest.json" else "matrix_fundingpips_v1_latest_${symbolKey}.json"

    suspend fun saveMatrixSnapshot(
        candidates: List<NoWickCandidateResult>,
        stability: List<ParameterStabilityRow>,
        combined: List<CombinedPresetResult>,
        symbolKey: String = "BTCUSDT"
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()
            val candArr = JSONArray()
            for (c in candidates.take(60)) {
                candArr.put(JSONObject().apply {
                    put("rank", c.rank)
                    put("tf", c.timeframeMinutes)
                    put("sh", c.startHourIst)
                    put("eh", c.endHourIst)
                    put("cap", c.dailyCap)
                    put("tr", c.trades)
                    put("w", c.wins)
                    put("l", c.losses)
                    put("be", c.beCount)
                    put("wr", c.winRate)
                    put("net", c.netPnl)
                    put("pf", c.profitFactor)
                    put("dd", c.maxDrawdown)
                    put("pm", c.positiveMonths)
                    put("cm", c.completeMonths)
                    put("pfFrac", c.positiveFraction)
                    put("frozen", c.isFrozen)
                    put("audit", JSONObject().apply {
                        put("wdl", c.audit.worstDailyLoss)
                        put("ob", c.audit.overallBreach)
                        put("db", c.audit.dailyBreaches)
                        put("me", c.audit.maxEntriesInDay)
                        put("f", c.audit.feasible)
                    })
                    c.preset?.let { put("preset", presetToJson(it)) }
                    c.screen?.let { put("screen", periodMetricsToJson(it)) }
                    c.train?.let { put("train", periodMetricsToJson(it)) }
                    c.validation?.let { put("validation", periodMetricsToJson(it)) }
                    c.holdout?.let { put("holdout", periodMetricsToJson(it)) }
                    c.full?.let { put("full", periodMetricsToJson(it)) }
                })
            }
            root.put("candidates", candArr)

            val stabArr = JSONArray()
            for (s in stability) {
                stabArr.put(JSONObject().apply {
                    put("p", s.parameter)
                    put("v", s.value)
                    put("n", s.samples)
                    put("fc", s.feasibleCount)
                    put("pf", s.positiveFraction)
                    put("es", s.avgEdgeScore)
                })
            }
            root.put("stability", stabArr)

            val combArr = JSONArray()
            for (cb in combined.take(24)) {
                combArr.put(JSONObject().apply {
                    put("id", cb.id)
                    put("presets", JSONArray(cb.presets))
                    put("params", JSONArray().apply { cb.presetParams.forEach { put(presetToJson(it)) } })
                    put("mode", cb.mode)
                    put("metrics", periodMetricsToJson(cb.metrics))
                    cb.trainMetrics?.let { put("trainMetrics", periodMetricsToJson(it)) }
                    cb.holdoutMetrics?.let { put("holdoutMetrics", periodMetricsToJson(it)) }
                })
            }
            root.put("engineVersion", 3)
            root.put("combined", combArr)
            File(context.filesDir, matrixSnapshotFileName(symbolKey)).writeText(root.toString())
        }
    }

    suspend fun loadMatrixSnapshot(symbolKey: String = "BTCUSDT"): StagedMatrixOutput? = withContext(Dispatchers.IO) {
        val f = File(context.filesDir, matrixSnapshotFileName(symbolKey))
        if (!f.exists()) return@withContext null
        runCatching {
            val root = JSONObject(f.readText())
            if (root.optInt("engineVersion", 1) < 3) return@withContext null
            val cands = ArrayList<NoWickCandidateResult>()
            val candArr = root.optJSONArray("candidates") ?: JSONArray()
            for (i in 0 until candArr.length()) {
                val o = candArr.getJSONObject(i)
                val au = o.getJSONObject("audit")
                cands.add(
                    NoWickCandidateResult(
                        rank = o.getInt("rank"),
                        timeframeMinutes = o.getInt("tf"),
                        startHourIst = o.getInt("sh"),
                        endHourIst = o.getInt("eh"),
                        dailyCap = o.getInt("cap"),
                        trades = o.getInt("tr"),
                        wins = o.getInt("w"),
                        losses = o.getInt("l"),
                        beCount = o.getInt("be"),
                        winRate = o.getDouble("wr"),
                        netPnl = o.getDouble("net"),
                        profitFactor = o.getDouble("pf"),
                        maxDrawdown = o.getDouble("dd"),
                        positiveMonths = o.getInt("pm"),
                        completeMonths = o.getInt("cm"),
                        positiveFraction = o.getDouble("pfFrac"),
                        audit = NoWickRiskAudit(au.getDouble("wdl"), au.getBoolean("ob"), au.getInt("db"), au.getInt("me"), au.getBoolean("f")),
                        preset = o.optJSONObject("preset")?.let { jsonToPreset(it) },
                        screen = o.optJSONObject("screen")?.let { jsonToPeriodMetrics(it) },
                        train = o.optJSONObject("train")?.let { jsonToPeriodMetrics(it) },
                        validation = o.optJSONObject("validation")?.let { jsonToPeriodMetrics(it) },
                        holdout = o.optJSONObject("holdout")?.let { jsonToPeriodMetrics(it) },
                        full = o.optJSONObject("full")?.let { jsonToPeriodMetrics(it) },
                        isFrozen = o.optBoolean("frozen", false)
                    )
                )
            }
            val stabs = ArrayList<ParameterStabilityRow>()
            val stabArr = root.optJSONArray("stability") ?: JSONArray()
            for (i in 0 until stabArr.length()) {
                val o = stabArr.getJSONObject(i)
                stabs.add(ParameterStabilityRow(o.getString("p"), o.getString("v"), o.getInt("n"), o.getInt("fc"), o.getDouble("pf"), o.getDouble("es")))
            }
            val combs = ArrayList<CombinedPresetResult>()
            val combArr = root.optJSONArray("combined") ?: JSONArray()
            for (i in 0 until combArr.length()) {
                val o = combArr.getJSONObject(i)
                val ps = o.optJSONArray("presets") ?: JSONArray()
                val pms = o.optJSONArray("params") ?: JSONArray()
                combs.add(
                    CombinedPresetResult(
                        id = o.getString("id"),
                        presets = (0 until ps.length()).map { ps.getString(it) },
                        presetParams = (0 until pms.length()).map { jsonToPreset(pms.getJSONObject(it)) },
                        mode = o.getString("mode"),
                        metrics = jsonToPeriodMetrics(o.getJSONObject("metrics")),
                        trainMetrics = o.optJSONObject("trainMetrics")?.let { jsonToPeriodMetrics(it) },
                        holdoutMetrics = o.optJSONObject("holdoutMetrics")?.let { jsonToPeriodMetrics(it) },
                        sampleTrades = emptyList()
                    )
                )
            }
            if (cands.isEmpty()) null else StagedMatrixOutput(cands, stabs, combs)
        }.getOrNull()
    }

    private fun presetToJson(p: NoWickPresetParams): JSONObject = JSONObject().apply {
        put("id", p.id); put("step", p.step); put("mode", p.mode); put("sh", p.startHour); put("eh", p.endHour)
        put("cap", p.cap); put("rr", p.rr); put("sa", p.stopAtr); put("al", p.atrLen); put("be", p.beR)
        put("f", p.filter); put("de", p.directionEma); put("fe", p.fastEma); put("se", p.slowEma)
        put("lv", p.levels); put("wt", p.wickTicks); put("d", p.days); put("lo", p.levelsOnly); put("ps", p.priceSide)
    }

    private fun jsonToPreset(o: JSONObject): NoWickPresetParams = NoWickPresetParams(
        id = o.getString("id"), step = o.getInt("step"), mode = o.getString("mode"),
        startHour = o.getInt("sh"), endHour = o.getInt("eh"), cap = o.getInt("cap"),
        rr = o.getDouble("rr"), stopAtr = o.getDouble("sa"), atrLen = o.getInt("al"), beR = o.getDouble("be"),
        filter = o.getString("f"), directionEma = o.getInt("de"), fastEma = o.getInt("fe"), slowEma = o.getInt("se"),
        levels = o.getInt("lv"), wickTicks = o.getInt("wt"), days = o.getString("d"),
        levelsOnly = o.getBoolean("lo"), priceSide = o.getBoolean("ps")
    )

    private fun periodMetricsToJson(m: NoWickPeriodMetrics): JSONObject = JSONObject().apply {
        put("pn", m.periodName); put("pm", m.positiveMonths); put("cm", m.completeMonths); put("pfF", m.positiveFraction)
        put("net", m.net); put("bn", m.brokerNet); put("dd", m.brokerDrawdown); put("wr", m.winRate)
        put("pf", m.profitFactor); put("ls", m.losingStreak); put("tr", m.trades); put("be", m.beCount)
        put("me", m.maxEntriesPerDay); put("avg", m.averagePerActiveDay); put("f", m.feasible)
        if (m.reasons.isNotEmpty()) put("rs", JSONArray(m.reasons))
        put("edge", JSONObject().apply {
            put("s", m.edge.score)
            put("wr", m.edge.components.winRate); put("pf", m.edge.components.profitFactor)
            put("awl", m.edge.components.avgWinLoss); put("dd", m.edge.components.drawdown)
            put("rec", m.edge.components.recovery); put("con", m.edge.components.consistency)
        })
        put("curve", JSONArray().apply {
            for (pt in m.curve) {
                put(JSONObject().apply { put("t", pt.timeMs); put("r", pt.reportedEquity); put("b", pt.brokerEquity); put("d", pt.drawdown) })
            }
        })
    }

    private fun jsonToPeriodMetrics(o: JSONObject): NoWickPeriodMetrics {
        val e = o.getJSONObject("edge")
        val cArr = o.optJSONArray("curve") ?: JSONArray()
        val curve = (0 until cArr.length()).map {
            val co = cArr.getJSONObject(it)
            EquityPoint(co.getLong("t"), co.getDouble("r"), co.getDouble("b"), co.getDouble("d"))
        }
        val rArr = o.optJSONArray("rs")
        val reasons = if (rArr != null) {
            (0 until rArr.length()).mapNotNull { idx -> rArr.optString(idx).takeIf { it.isNotBlank() } }
        } else emptyList()
        return NoWickPeriodMetrics(
            periodName = o.getString("pn"), positiveMonths = o.getInt("pm"), completeMonths = o.getInt("cm"),
            positiveFraction = o.getDouble("pfF"), net = o.getDouble("net"), brokerNet = o.getDouble("bn"),
            brokerDrawdown = o.getDouble("dd"), winRate = o.getDouble("wr"), profitFactor = o.getDouble("pf"),
            losingStreak = o.getInt("ls"), trades = o.getInt("tr"), beCount = o.getInt("be"),
            maxEntriesPerDay = o.getInt("me"), averagePerActiveDay = o.getDouble("avg"), feasible = o.getBoolean("f"),
            reasons = reasons,
            edge = JournalEdgeScore(
                score = e.getDouble("s"),
                components = JournalEdgeComponents(
                    e.getDouble("wr"), e.getDouble("pf"), e.getDouble("awl"),
                    e.getDouble("dd"), e.getDouble("rec"), e.getDouble("con")
                )
            ),
            curve = curve,
            monthlyRows = emptyList(),
            hourlyRows = emptyList()
        )
    }

    fun loadReplayTargetTime(): Pair<Int, Int> {
        val h = prefs.getInt("replay_target_hour_ist", 14).coerceIn(0, 23)
        val m = prefs.getInt("replay_target_min_ist", 0).coerceIn(0, 59)
        return h to m
    }

    fun saveReplayTargetTime(hour: Int, minute: Int) {
        prefs.edit()
            .putInt("replay_target_hour_ist", hour.coerceIn(0, 23))
            .putInt("replay_target_min_ist", minute.coerceIn(0, 59))
            .apply()
    }

    suspend fun loadBtcReplayWindow(
        targetStartMs: Long,
        interval: String = "1m",
        pages: Int = 10
    ): List<Candle> = withContext(Dispatchers.IO) {
        val barMs = intervalToMinutes(interval) * 60_000L
        var cursorMs = targetStartMs - 120L * barMs
        val out = ArrayList<Candle>(pages * 1000)
        repeat(pages) {
            val batch = fetchBinanceKlines(interval = interval, limit = 1000, startTimeMs = cursorMs).getOrNull()
                ?: return@repeat
            if (batch.isEmpty()) return@repeat
            out.addAll(batch)
            cursorMs = batch.last().openTimeMs + barMs
            if (batch.size < 1000) return@repeat
        }
        out.distinctBy { it.openTimeMs }.sortedBy { it.openTimeMs }
    }

    suspend fun loadXauReplayWindow(targetStartMs: Long, windowDays: Int = 10): List<Candle> = withContext(Dispatchers.IO) {
        val mem = xau5yPackedArchive?.takeIf { it.size >= 500_000 }
        val disk = mem ?: loadPackedMinuteBinary(xau5yPackedFile())?.takeIf { it.size >= 500_000 }
        val preMs = targetStartMs - 120L * 60_000L
        val endMs = targetStartMs + windowDays.toLong() * 86_400_000L
        if (disk != null && disk.firstMs <= targetStartMs && disk.lastMs >= targetStartMs) {
            xau5yPackedArchive = disk
            val startIdx = disk.openMs.indexOfFirst { it >= preMs }.takeIf { it >= 0 } ?: maxOf(0, disk.size - 7200)
            val out = ArrayList<Candle>(minOf(65_000, disk.size - startIdx))
            for (i in startIdx until disk.size) {
                val ms = disk.openMs[i]
                if (ms > endMs) break
                out.add(
                    Candle(
                        openTimeMs = ms,
                        open = disk.openCents[i] / disk.priceScale.toDouble(),
                        high = disk.highCents[i] / disk.priceScale.toDouble(),
                        low = disk.lowCents[i] / disk.priceScale.toDouble(),
                        close = disk.closeCents[i] / disk.priceScale.toDouble(),
                        volume = 0.0,
                        minutesCovered = 1,
                        isPartial = false
                    )
                )
                if (out.size >= 65_000) break
            }
            if (out.isNotEmpty()) return@withContext out
        }

        // Fast targeted Dukascopy fetch for just the requested window (avoids downloading 5 years!)
        val startDate = Instant.ofEpochMilli(preMs).atZone(ZoneOffset.UTC).toLocalDate()
        val endDate = minOf(
            LocalDate.now(ZoneOffset.UTC),
            Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC).toLocalDate()
        )
        val days = ArrayList<LocalDate>()
        var d = startDate
        while (!d.isAfter(endDate)) {
            if (d.dayOfWeek != java.time.DayOfWeek.SATURDAY) days.add(d)
            d = d.plusDays(1)
        }
        val collected = ArrayList<Candle>(days.size * 1400)
        coroutineScope {
            for (batch in days.chunked(5)) {
                val deferred = batch.map { day -> async { fetchSingleDukascopyDay("XAUUSD", day) } }
                deferred.forEach { collected.addAll(it.await()) }
            }
        }
        collected.distinctBy { it.openTimeMs }.sortedBy { it.openTimeMs }
    }

    fun loadBrokerBasisState(symbol: String): com.btcusdt.lab.model.BrokerBasisState {
        val apply = prefs.getBoolean("basis_apply_$symbol", false)
        val median = prefs.getFloat("basis_median_$symbol", 0f).toDouble()
        return com.btcusdt.lab.model.BrokerBasisState(
            symbol = symbol,
            applyOffset = apply,
            medianOffset = median
        )
    }

    fun saveBrokerBasisState(basis: com.btcusdt.lab.model.BrokerBasisState) {
        prefs.edit()
            .putBoolean("basis_apply_${basis.symbol}", basis.applyOffset)
            .putFloat("basis_median_${basis.symbol}", basis.medianOffset.toFloat())
            .apply()
    }

    fun loadShadowInterventions(): List<com.btcusdt.lab.model.ShadowInterventionRecord> {
        val raw = prefs.getString("shadow_interventions_v1", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                com.btcusdt.lab.model.ShadowInterventionRecord(
                    id = o.optString("id"),
                    symbol = o.optString("symbol"),
                    strategyTag = o.optString("strategyTag"),
                    side = o.optString("side"),
                    entryTimeMs = o.optLong("entryTimeMs"),
                    entryPrice = o.optDouble("entryPrice"),
                    originalSl = o.optDouble("originalSl"),
                    originalTp = o.optDouble("originalTp"),
                    volume = o.optDouble("volume"),
                    beTriggerR = if (o.has("beTriggerR") && !o.isNull("beTriggerR")) o.optDouble("beTriggerR") else null,
                    sessionCutoffMs = o.optLong("sessionCutoffMs"),
                    interventionType = o.optString("interventionType"),
                    interventionTimeMs = o.optLong("interventionTimeMs"),
                    actualExitPrice = if (o.has("actualExitPrice") && !o.isNull("actualExitPrice")) o.optDouble("actualExitPrice") else null,
                    actualPnlUsd = if (o.has("actualPnlUsd") && !o.isNull("actualPnlUsd")) o.optDouble("actualPnlUsd") else null,
                    shadowExitPrice = if (o.has("shadowExitPrice") && !o.isNull("shadowExitPrice")) o.optDouble("shadowExitPrice") else null,
                    shadowPnlUsd = if (o.has("shadowPnlUsd") && !o.isNull("shadowPnlUsd")) o.optDouble("shadowPnlUsd") else null,
                    shadowExitReason = if (o.has("shadowExitReason") && !o.isNull("shadowExitReason")) o.optString("shadowExitReason") else null,
                    deltaUsd = if (o.has("deltaUsd") && !o.isNull("deltaUsd")) o.optDouble("deltaUsd") else null
                )
            }
        }.getOrDefault(emptyList())
    }


    fun saveShadowInterventions(records: List<com.btcusdt.lab.model.ShadowInterventionRecord>) {
        val trimmed = records.takeLast(500)
        val arr = org.json.JSONArray()
        for (r in trimmed) {
            arr.put(
                org.json.JSONObject().apply {
                    put("id", r.id)
                    put("symbol", r.symbol)
                    put("strategyTag", r.strategyTag)
                    put("side", r.side)
                    put("entryTimeMs", r.entryTimeMs)
                    put("entryPrice", r.entryPrice)
                    put("originalSl", r.originalSl)
                    put("originalTp", r.originalTp)
                    put("volume", r.volume)
                    if (r.beTriggerR != null) put("beTriggerR", r.beTriggerR)
                    put("sessionCutoffMs", r.sessionCutoffMs)
                    put("interventionType", r.interventionType)
                    put("interventionTimeMs", r.interventionTimeMs)
                    if (r.actualExitPrice != null) put("actualExitPrice", r.actualExitPrice)
                    if (r.actualPnlUsd != null) put("actualPnlUsd", r.actualPnlUsd)
                    if (r.shadowExitPrice != null) put("shadowExitPrice", r.shadowExitPrice)
                    if (r.shadowPnlUsd != null) put("shadowPnlUsd", r.shadowPnlUsd)
                    if (r.shadowExitReason != null) put("shadowExitReason", r.shadowExitReason)
                    if (r.deltaUsd != null) put("deltaUsd", r.deltaUsd)
                }
            )
        }
        prefs.edit().putString("shadow_interventions_v1", arr.toString()).apply()
    }

    fun saveFiveEmaResults(symbol: String, results: List<FiveEmaCandidateResult>) {
        fun snapToJson(s: PeriodMetricSnapshot) = JSONObject().apply {
            put("trades", s.trades); put("pnl", s.pnl); put("wins", s.wins); put("losses", s.losses)
            put("flat", s.flat); put("maxWins", s.maxWins); put("maxLosses", s.maxLosses)
            put("dd", s.dd); put("pf", s.pf); put("winRate", s.winRate)
        }
        val arr = JSONArray()
        for (c in results.take(200)) {
            arr.put(JSONObject().apply {
                put("rank", c.rank); put("name", c.name); put("ema", c.emaLength)
                put("sTf", c.shortTimeframeMinutes); put("bTf", c.buyTimeframeMinutes)
                put("rr", c.rewardRisk); put("exp", c.pendingExpiry); put("dir", c.directionMode)
                put("be", c.moveStopToBreakEven); put("beR", c.breakEvenTriggerR)
                put("tr", c.enableTrailingStop); put("trS", c.trailStartR); put("trD", c.trailingDistance)
                put("sf", c.sessionFilter); put("dMax", c.dailyMaxEntries)
                put("all", snapToJson(c.all)); put("train", snapToJson(c.train))
                put("val", snapToJson(c.validation)); put("hold", snapToJson(c.holdout))
            })
        }
        prefs.edit().putString("five_ema_results_${symbol}_v1", arr.toString()).apply()
    }

    fun loadFiveEmaResults(symbol: String): List<FiveEmaCandidateResult> {
        val raw = prefs.getString("five_ema_results_${symbol}_v1", null) ?: return emptyList()
        fun jsonToSnap(o: JSONObject) = PeriodMetricSnapshot(
            trades = o.optInt("trades"), pnl = o.optDouble("pnl"), wins = o.optInt("wins"),
            losses = o.optInt("losses"), flat = o.optInt("flat"), maxWins = o.optInt("maxWins"),
            maxLosses = o.optInt("maxLosses"), dd = o.optDouble("dd"), pf = o.optDouble("pf"),
            winRate = o.optDouble("winRate")
        )
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FiveEmaCandidateResult(
                    rank = o.optInt("rank"), name = o.optString("name"),
                    emaLength = o.optInt("ema", 5),
                    shortTimeframeMinutes = o.optInt("sTf", 5),
                    buyTimeframeMinutes = o.optInt("bTf", 15),
                    rewardRisk = o.optDouble("rr", 5.0),
                    pendingExpiry = o.optInt("exp", 3),
                    directionMode = o.optString("dir", "BOTH"),
                    moveStopToBreakEven = o.optBoolean("be", false),
                    breakEvenTriggerR = o.optDouble("beR", 1.0),
                    enableTrailingStop = o.optBoolean("tr", false),
                    trailStartR = o.optDouble("trS", 1.0),
                    trailingDistance = o.optDouble("trD", 1.0),
                    sessionFilter = o.optString("sf", "ALL"),
                    dailyMaxEntries = o.optInt("dMax", 5),
                    all = jsonToSnap(o.getJSONObject("all")),
                    train = jsonToSnap(o.getJSONObject("train")),
                    validation = jsonToSnap(o.getJSONObject("val")),
                    holdout = jsonToSnap(o.getJSONObject("hold"))
                )
            }
        }.getOrDefault(emptyList())
    }


    fun saveComboStrategies(list: List<SavedComboStrategy>) {
        val arr = org.json.JSONArray()
        for (c in list.take(50)) {
            arr.put(org.json.JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("baseScriptId", c.baseScriptId)
                put("baseScriptName", c.baseScriptName)
                put("symbol", c.symbol.name)
                put("pineCode", c.pineCode)
                put("excludedWeekdays", org.json.JSONArray(c.excludedWeekdays.toList()))
                put("excludedHours", org.json.JSONArray(c.excludedHours.toList()))
                put("skipNewsDays", c.skipNewsDays)
                put("directionFilter", c.directionFilter)
                put("slCushionR", c.slCushionR)
                put("tpTrimR", c.tpTrimR)
                put("beOverrideMode", c.beOverrideMode)
                put("beLockTriggerR", c.beLockTriggerR)
                put("beLockProfitR", c.beLockProfitR)
                put("includedZones", org.json.JSONArray(c.includedZones.toList()))
                put("excludeWeekends", c.excludeWeekends)
                put("netPnl", c.netPnl)
                put("winRate", c.winRate)
                put("profitFactor", c.profitFactor)
                put("maxDd", c.maxDd)
                put("tradesCount", c.tradesCount)
                put("createdAtMs", c.createdAtMs)
            })
        }
        prefs.edit().putString("saved_combo_strategies_v1", arr.toString()).apply()
    }

    fun loadComboStrategies(): List<SavedComboStrategy> {
        val raw = prefs.getString("saved_combo_strategies_v1", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                val symName = o.optString("symbol", "BTCUSDT")
                val sym = MarketSymbol.entries.firstOrNull { it.name == symName } ?: MarketSymbol.BTCUSDT
                val wdArr = o.optJSONArray("excludedWeekdays")
                val wd = if (wdArr != null) (0 until wdArr.length()).map { wdArr.optString(it) }.toSet() else emptySet()
                val hrArr = o.optJSONArray("excludedHours")
                val hr = if (hrArr != null) (0 until hrArr.length()).map { hrArr.optInt(it) }.toSet() else emptySet()
                val zArr = o.optJSONArray("includedZones")
                val zones = if (zArr != null) (0 until zArr.length()).map { zArr.optString(it) }.toSet() else setOf("A", "B", "C", "D")
                SavedComboStrategy(
                    id = o.optString("id", "combo_$idx"),
                    name = o.optString("name", "Saved Combo"),
                    baseScriptId = o.optString("baseScriptId", ""),
                    baseScriptName = o.optString("baseScriptName", ""),
                    symbol = sym,
                    pineCode = o.optString("pineCode", ""),
                    excludedWeekdays = wd,
                    excludedHours = hr,
                    skipNewsDays = o.optBoolean("skipNewsDays", false),
                    directionFilter = o.optString("directionFilter", "ALL"),
                    slCushionR = o.optDouble("slCushionR", 0.0),
                    tpTrimR = o.optDouble("tpTrimR", 0.0),
                    beOverrideMode = o.optString("beOverrideMode", "NATIVE"),
                    beLockTriggerR = o.optDouble("beLockTriggerR", 3.0),
                    beLockProfitR = o.optDouble("beLockProfitR", 1.0),
                    includedZones = zones,
                    excludeWeekends = o.optBoolean("excludeWeekends", false),
                    netPnl = o.optDouble("netPnl", 0.0),
                    winRate = o.optDouble("winRate", 0.0),
                    profitFactor = o.optDouble("profitFactor", 0.0),
                    maxDd = o.optDouble("maxDd", 0.0),
                    tradesCount = o.optInt("tradesCount", 0),
                    createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val fmtUtc: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC)
        private val fmtIst: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.ofHoursMinutes(5, 30))

        fun formatTimestamp(ms: Long, tz: TimezoneMode): String {
            val inst = Instant.ofEpochMilli(ms)
            return if (tz == TimezoneMode.IST) "${fmtIst.format(inst)} IST" else "${fmtUtc.format(inst)} UTC"
        }
    }
}
