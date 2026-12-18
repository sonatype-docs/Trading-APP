package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.btcusdt.lab.data.SilverPresetCodec
import com.btcusdt.lab.model.*
import com.btcusdt.lab.ui.components.LabEmptyState
import java.util.Locale

private fun fmt(value: Double, places: Int = 2): String =
    if (value.isInfinite()) "∞" else "%.${places}f".format(Locale.US, value)

private enum class ResultPeriod(val label: String) {
    ALL("Full range"), TRAIN("Training"), VALIDATION("Validation"), HOLDOUT("Holdout");

    fun metrics(result: SilverResult) = when (this) {
        ALL -> result.all
        TRAIN -> result.training
        VALIDATION -> result.validation
        HOLDOUT -> result.holdout
    }
}

private enum class SilverSection(val label: String) {
    RESULTS("Results"), INPUTS("Inputs"), SAVED("Saved"), RULES("Rules")
}

private enum class PresetSort(val buttonLabel: String, val menuLabel: String) {
    RANK("Validation rank", "Validation rank"),
    NET("Net P&L", "Highest net P&L"),
    PF("Profit factor", "Highest profit factor"),
    WR("Win rate", "Highest win rate"),
    DD("Drawdown", "Lowest drawdown"),
    EXPECTANCY("Expectancy", "Highest expectancy"),
    TRADES("Trades", "Most trades"),
    STREAK("Loss streak", "Shortest losing streak")
}

@Composable
fun SilverBulletScreen(
    state: SilverState,
    applying: Boolean,
    saved: List<SavedPineScript>,
    defaultSpread: (MarketSymbol) -> Double,
    onOpenDrawer: () -> Unit,
    onRun: (List<MarketSymbol>, Map<SilverAxis, List<String>>, Map<MarketSymbol, Double>, String, String, Double, Double) -> Unit,
    onCancel: () -> Unit,
    onSave: (SilverPreset) -> Unit,
    onOpen: (SilverPreset, WorkspaceDestination, String?) -> Unit
) {
    var selected by rememberSaveable { mutableStateOf(arrayListOf(MarketSymbol.NAS100.name)) }
    var entries by rememberSaveable { mutableStateOf(ArrayList(SilverAxis.entries.map { it.starter })) }
    var spreadInputs by rememberSaveable { mutableStateOf(ArrayList(MarketSymbol.entries.map { "" })) }
    var start by rememberSaveable { mutableStateOf("2021-12-10") }
    var end by rememberSaveable { mutableStateOf("2026-12-10") }
    var risk by rememberSaveable { mutableStateOf("100") }
    var step by rememberSaveable { mutableStateOf("0") }
    var section by rememberSaveable { mutableStateOf(SilverSection.INPUTS) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var market by rememberSaveable { mutableStateOf("All") }
    var frame by rememberSaveable { mutableStateOf("All") }
    var window by rememberSaveable { mutableStateOf("All") }
    var setup by rememberSaveable { mutableStateOf("All") }
    var trend by rememberSaveable { mutableStateOf("All") }
    var periodName by rememberSaveable { mutableStateOf(ResultPeriod.ALL.name) }
    val period = ResultPeriod.valueOf(periodName)
    var sort by rememberSaveable { mutableStateOf(PresetSort.RANK) }
    var trades by rememberSaveable { mutableStateOf("") }
    var pf by rememberSaveable { mutableStateOf("") }
    var winRate by rememberSaveable { mutableStateOf("") }
    var net by rememberSaveable { mutableStateOf("") }
    var drawdown by rememberSaveable { mutableStateOf("") }
    var streak by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf(0) }

    val inputs = remember(entries) { SilverAxis.entries.map { axis -> entries.getOrElse(axis.ordinal) { axis.starter } } }
    fun updateAxis(axis: SilverAxis, value: String) {
        entries = ArrayList(inputs).apply { set(axis.ordinal, value) }
    }
    val parsed = remember(inputs) { runCatching { SilverAxis.entries.associateWith { it.values(inputs[it.ordinal]) } } }
    val symbols = MarketSymbol.entries.filter { it.name in selected }
    val count = parsed.getOrNull()?.let { SilverTrendMatrix.count(symbols.size, it) }
    val savedPresets = remember(saved) { saved.mapNotNull { script -> SilverPresetCodec.decode(script.code)?.let { script to it } } }
    val savedByPreset = remember(savedPresets) { savedPresets.associate { (script, preset) -> preset to script.id } }
    val resultOptions = remember(state.results) {
        listOf(
            state.results.map { it.preset.symbol.mt5Symbol }.distinct(),
            state.results.map { it.preset.frame.toString() }.distinct(),
            state.results.map { it.preset[SilverAxis.WINDOW] }.distinct(),
            state.results.map { it.preset[SilverAxis.SETUP] }.distinct(),
            state.results.map { it.preset[SilverAxis.BIAS] }.distinct()
        )
    }
    val filtered = remember(state.results, market, frame, window, setup, trend, period, sort, trades, pf, winRate, net, drawdown, streak) {
        val rows = state.results.withIndex().filter { (_, row) ->
            val metrics = period.metrics(row)
            (market == "All" || market == row.preset.symbol.mt5Symbol) &&
                (frame == "All" || frame == row.preset.frame.toString()) &&
                (window == "All" || window == row.preset[SilverAxis.WINDOW]) &&
                (setup == "All" || setup == row.preset[SilverAxis.SETUP]) &&
                (trend == "All" || trend == row.preset[SilverAxis.BIAS]) &&
                metrics.count >= (trades.toIntOrNull() ?: 0) &&
                metrics.pf >= (pf.toDoubleOrNull() ?: 0.0) &&
                metrics.winRate >= (winRate.toDoubleOrNull() ?: 0.0) &&
                metrics.net >= (net.toDoubleOrNull() ?: Double.NEGATIVE_INFINITY) &&
                metrics.drawdown <= (drawdown.toDoubleOrNull() ?: Double.POSITIVE_INFINITY) &&
                metrics.losingStreak <= (streak.toIntOrNull() ?: Int.MAX_VALUE)
        }
        when (sort) {
            PresetSort.RANK -> rows
            PresetSort.NET -> rows.sortedByDescending { period.metrics(it.value).net }
            PresetSort.PF -> rows.sortedByDescending { period.metrics(it.value).pf }
            PresetSort.WR -> rows.sortedByDescending { period.metrics(it.value).winRate }
            PresetSort.DD -> rows.sortedBy { period.metrics(it.value).drawdown }
            PresetSort.EXPECTANCY -> rows.sortedByDescending { period.metrics(it.value).expectancy }
            PresetSort.TRADES -> rows.sortedByDescending { period.metrics(it.value).count }
            PresetSort.STREAK -> rows.sortedBy { period.metrics(it.value).losingStreak }
        }
    }

    fun loadPreset(preset: SilverPreset) {
        selected = arrayListOf(preset.symbol.name)
        entries = ArrayList(SilverAxis.entries.map { preset[it] })
        spreadInputs = ArrayList(spreadInputs).apply { set(preset.symbol.ordinal, preset.baseSpread.toString()) }
        start = preset.start
        end = preset.end
        risk = preset.risk.toString()
        step = preset.quantityStep.toString()
        section = SilverSection.INPUTS
    }

    fun run(matrix: Boolean) {
        error = ""
        runCatching {
            check(symbols.isNotEmpty()) { "Select at least one ticker." }
            val axes = parsed.getOrThrow()
            SilverDates.parse(start.trim(), end.trim())
            val riskValue = requireNumber(risk, "Fixed risk", 0.01)
            val stepValue = requireNumber(step, "Quantity step", 0.0)
            val spreads = symbols.associateWith { symbol ->
                spreadInputs[symbol.ordinal].ifBlank { defaultSpread(symbol).toString() }
                    .let { requireNumber(it, "${symbol.mt5Symbol} spread", 0.0) }
            }
            require(!matrix || count in 1L..20_000L) { "Narrow the search to at most 20,000 combinations." }
            market = "All"
            frame = "All"
            window = "All"
            setup = "All"
            trend = "All"
            page = 0
            section = SilverSection.RESULTS
            onRun(symbols, if (matrix) axes else axes.mapValues { listOf(it.value.first()) }, spreads,
                start.trim(), end.trim(), riskValue, stepValue)
        }.onFailure { error = it.message ?: "Check the settings." }
    }

    val pageSize = 30
    val pageCount = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val activePage = page.coerceIn(0, pageCount - 1)
    val filterCount = listOf(market, frame, window, setup, trend).count { it != "All" } +
        listOf(trades, pf, winRate, net, drawdown, streak).count { it.isNotBlank() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOpenDrawer) { Icon(Icons.Default.Menu, "Open navigation") }
            Text("Silver Bullet", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("FundingPips M1", style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            for (option in SilverSection.entries) {
                Tab(
                    selected = section == option,
                    onClick = { section = option },
                    modifier = Modifier.weight(1f),
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { Text(option.label, maxLines = 1) }
                )
            }
        }
        HorizontalDivider()

        if (section == SilverSection.RESULTS && state.results.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${filtered.size} of ${state.results.size} presets",
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showFilters = true }) {
                            Text(if (filterCount == 0) "Filters" else "Filters ($filterCount)")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ResultMenu("Period", period.label, ResultPeriod.entries.map { it.label }, Modifier.weight(1f)) { index ->
                            periodName = ResultPeriod.entries[index].name
                            page = 0
                        }
                        ResultMenu("Sort", sort.buttonLabel, PresetSort.entries.map { it.menuLabel }, Modifier.weight(1f)) { index ->
                            sort = PresetSort.entries[index]
                            page = 0
                        }
                    }
                }
            }
            HorizontalDivider()
        }

        key(section, activePage, sort, period) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (section == SilverSection.INPUTS) item {
                    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                    if (state.running) {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = onCancel) { Text("Cancel run") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { run(true) }) { Text("Run matrix") }
                            OutlinedButton(onClick = { run(false) }) { Text("Run first values") }
                        }
                        Text(when {
                            count == null -> "Check the matrix inputs."
                            count > 20_000 -> "More than 20,000 combinations."
                            else -> "$count ticker × preset combinations"
                        }, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (section == SilverSection.RESULTS && state.results.isEmpty()) item {
                    if (state.running) {
                        Text(state.status.ifBlank { "Running matrix…" })
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = onCancel) { Text("Cancel run") }
                    } else {
                        Text(state.status.ifBlank { "Run a backtest to see preset results." })
                        OutlinedButton(onClick = { section = SilverSection.INPUTS }) { Text("Open inputs") }
                    }
                }
                if (applying && section in listOf(SilverSection.RESULTS, SilverSection.SAVED)) {
                    item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                }
                if (section == SilverSection.RULES) item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("How the engine trades", style = MaterialTheme.typography.titleMedium)
                            Text("London 03:00, New York AM 10:00 and PM 14:00 each open a 60-minute entry window in New York local time. Complete signal bars form a three-candle FVG. FVG mode requires directional displacement. SWEEP adds a breach of the prior reference range on the opposite side. SHIFT also requires displacement to close beyond the recent structure.")
                            Text("The limit uses the chosen gap depth. The structure stop uses the sweep extreme when available. GAP uses the first two setup candles. LIQUIDITY targets the opposite reference boundary and requires the configured minimum R. HTF trend uses closed UTC H1, H4 or Daily candles. BODY uses candle direction. EMA compares the candle close with its EMA. H1 BODY requires the preceding hour. H4 and Daily use the latest candle with at least half its M1 bars present.")
                            Text("All fills use broker bid M1 plus the selected spread for ask. Stops take priority, targets start after the fill minute, and breakeven applies after a subsequent completed minute. Pending orders expire at the window end or their time limit. Positions are limited to one per ticker and can continue after the window until their maximum hold.")
                            Text("Ranges are exhaustive up to 20,000 combinations. Training, validation and final holdout use the first 60%, next 20% and last 20% of calendar days, assigned by exit time. Rank uses validation net with 10 or more closes. WR counts decisive TP/SL outcomes. Matrix net, PF and drawdown use simulated cash P&L.")
                            Text("Commission and market-exit slippage default to zero. Enter your assumptions for a cost sensitivity test. Trade sizing uses price exposure and the selected quantity step, with zero allowing fractional units.")
                        }
                    }
                }
                if (section == SilverSection.INPUTS) {
                    item {
                        Text("Tickers", style = MaterialTheme.typography.titleMedium)
                        Choices(MarketSymbol.entries.map { it.mt5Symbol }, symbols.map { it.mt5Symbol }.toSet(), !state.running) { ticker ->
                            val name = MarketSymbol.entries.first { it.mt5Symbol == ticker }.name
                            selected = ArrayList(if (name in selected) selected - name else selected + name)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(start, { start = it }, "Start · YYYY-MM-DD", Modifier.weight(1f), !state.running)
                            Field(end, { end = it }, "End · YYYY-MM-DD", Modifier.weight(1f), !state.running)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(risk, { risk = it }, "Fixed risk / trade", Modifier.weight(1f), !state.running)
                            Field(step, { step = it }, "Quantity step", Modifier.weight(1f), !state.running)
                        }
                    }
                    item {
                        val axis = SilverAxis.BIAS
                        val selectedTrends = runCatching { axis.values(inputs[axis.ordinal]) }.getOrDefault(emptyList())
                        Text("Higher timeframe trend", style = MaterialTheme.typography.titleMedium)
                        Choices(listOf("OFF", "H1", "H4", "Daily"), selectedTrends.map { if (it == "D1") "Daily" else it }.toSet(),
                            !state.running) { label ->
                            val value = if (label == "Daily") "D1" else label
                            val updated = if (value in selectedTrends) selectedTrends - value else selectedTrends + value
                            if (updated.isNotEmpty()) updateAxis(axis, updated.joinToString(","))
                        }
                        if (selectedTrends.any { it != "OFF" }) {
                            Field(inputs[SilverAxis.TREND_RULE.ordinal], { updateAxis(SilverAxis.TREND_RULE, it) },
                                SilverAxis.TREND_RULE.label, enabled = !state.running, hint = "BODY, EMA · comma-separated")
                            if (inputs[SilverAxis.TREND_RULE.ordinal].contains("EMA", ignoreCase = true)) {
                                Field(inputs[SilverAxis.TREND_LENGTH.ordinal], { updateAxis(SilverAxis.TREND_LENGTH, it) },
                                    SilverAxis.TREND_LENGTH.label, enabled = !state.running, hint = "For example 20,50")
                            }
                        }
                    }
                    items(symbols, key = { "spread-${it.name}" }) { symbol ->
                        val field = spreadInputs[symbol.ordinal]
                        Field(field, { value -> spreadInputs = ArrayList(spreadInputs).apply { set(symbol.ordinal, value) } },
                            "${symbol.mt5Symbol} spread · default ${defaultSpread(symbol)}", enabled = !state.running)
                    }
                    item {
                        Text("Matrix inputs", style = MaterialTheme.typography.titleMedium)
                        Text("Enter comma-separated values. Every combination runs on each selected ticker.")
                        TextButton(enabled = !state.running, onClick = { entries = ArrayList(SilverAxis.entries.map { it.starter }) }) {
                            Text("Reset matrix ranges")
                        }
                    }
                    items(SilverAxis.entries.filterNot { it in listOf(SilverAxis.BIAS, SilverAxis.TREND_RULE, SilverAxis.TREND_LENGTH) },
                        key = { "axis-${it.name}" }) { axis ->
                        Field(inputs[axis.ordinal], { updateAxis(axis, it) },
                            axis.label, enabled = !state.running, hint = axis.choices ?: if (axis == SilverAxis.FRAME) "1, 2, 3, 5, 10, 15, 30" else null)
                    }
                }
                if (section == SilverSection.SAVED) {
                    item {
                        Text("${savedPresets.size} saved presets", style = MaterialTheme.typography.titleMedium)
                        if (savedPresets.isEmpty()) {
                            LabEmptyState(
                                icon = Icons.Default.Bookmark,
                                title = "No saved presets yet",
                                guidance = "Save a preset from Results to reopen it here.",
                                ctaLabel = "Browse Results",
                                onCta = { section = SilverSection.RESULTS }
                            )
                        }
                    }
                    items(savedPresets, key = { "saved-${it.first.id}" }) { (script, preset) ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(script.name, style = MaterialTheme.typography.titleSmall)
                                Text(script.subtitle)
                                PresetActions(applying, { loadPreset(preset) }, null,
                                    { onOpen(preset, WorkspaceDestination.MARKET, script.id) },
                                    { onOpen(preset, WorkspaceDestination.STRATEGY_TESTER, script.id) })
                            }
                        }
                    }
                }
                if (section == SilverSection.RESULTS && state.results.isNotEmpty()) {
                    if (filtered.isEmpty()) {
                        item {
                            LabEmptyState(
                                icon = Icons.Default.Search,
                                title = "No presets match these filters",
                                guidance = "Relax minimum PF or drawdown filters to view candidates."
                            )
                        }
                    }
                    items(filtered.drop(activePage * pageSize).take(pageSize), key = { "result-${it.index}" }) { (index, result) ->
                        val preset = result.preset
                        val savedId = savedByPreset[preset]
                        var expanded by remember(preset) { mutableStateOf(false) }
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("${preset.symbol.mt5Symbol} · ${preset.frame}m · ${preset[SilverAxis.WINDOW]}",
                                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text("#${index + 1}", style = MaterialTheme.typography.labelSmall)
                                    IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(40.dp)) {
                                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (expanded) "Hide preset details" else "Show preset details")
                                    }
                                }
                                val trendLabel = when (preset[SilverAxis.BIAS]) {
                                    "OFF" -> "HTF off"
                                    else -> {
                                        val tf = if (preset[SilverAxis.BIAS] == "D1") "Daily" else preset[SilverAxis.BIAS]
                                        if (preset[SilverAxis.TREND_RULE] == "EMA") "$tf EMA ${preset[SilverAxis.TREND_LENGTH]}" else "$tf body"
                                    }
                                }
                                val targetLabel = if (preset[SilverAxis.TARGET] == "LIQUIDITY") "Liq ≥" else ""
                                Text("${preset[SilverAxis.SETUP]} · $targetLabel${preset[SilverAxis.RR]}R · $trendLabel · Spread ${fmt(preset.spread, 3)}",
                                    style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(4.dp))
                                CompactMetrics(period.metrics(result))
                                PresetActions(applying, null, if (savedId == null) ({ onSave(preset) }) else null,
                                    { onOpen(preset, WorkspaceDestination.MARKET, savedId) },
                                    { onOpen(preset, WorkspaceDestination.STRATEGY_TESTER, savedId) })
                                if (expanded) {
                                    HorizontalDivider()
                                    ResultPeriod.entries.filter { it != period }.forEach {
                                        Text(it.label, style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(top = 4.dp))
                                        CompactMetrics(it.metrics(result))
                                    }
                                    Text("${result.eligibleWindows} usable windows · ${result.incompleteWindows} with missing context or bars · ${result.openCount} open at data end")
                                    Text("${preset.start} to ${preset.end} · risk ${preset.risk} · quantity step ${preset.quantityStep}")
                                    SilverAxis.entries.forEach { Text("${it.label}  ${preset[it]}", style = MaterialTheme.typography.bodySmall) }
                                    TextButton(onClick = { loadPreset(preset) }) { Text("Load inputs") }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (section == SilverSection.RESULTS && pageCount > 1) {
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(enabled = activePage > 0, onClick = { page = activePage - 1 }) { Text("Previous") }
                Text("Page ${activePage + 1} of $pageCount", style = MaterialTheme.typography.labelMedium)
                TextButton(enabled = activePage + 1 < pageCount, onClick = { page = activePage + 1 }) { Text("Next") }
            }
        }
    }

    if (showFilters && section == SilverSection.RESULTS && state.results.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showFilters = false },
            title = { Text("Preset filters") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${filtered.size} matching presets · ${period.label}")
                    listOf(
                        Triple("Ticker", market, resultOptions[0]) to { value: String -> market = value },
                        Triple("Signal TF", frame, resultOptions[1]) to { value: String -> frame = value },
                        Triple("Window", window, resultOptions[2]) to { value: String -> window = value },
                        Triple("Setup", setup, resultOptions[3]) to { value: String -> setup = value },
                        Triple("HTF trend", trend, resultOptions[4]) to { value: String -> trend = value }
                    ).chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (filter, change) ->
                                val options = listOf("All") + filter.third
                                ResultMenu(filter.first, filter.second, options, Modifier.weight(1f)) { index ->
                                    change(options[index])
                                    page = 0
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(trades, { trades = it; page = 0 }, "Min trades", Modifier.weight(1f))
                        Field(pf, { pf = it; page = 0 }, "Min PF", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(winRate, { winRate = it; page = 0 }, "Min WR %", Modifier.weight(1f))
                        Field(net, { net = it; page = 0 }, "Min net", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(drawdown, { drawdown = it; page = 0 }, "Max DD", Modifier.weight(1f))
                        Field(streak, { streak = it; page = 0 }, "Max loss streak", Modifier.weight(1f))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    market = "All"; frame = "All"; window = "All"; setup = "All"; trend = "All"
                    trades = ""; pf = ""; winRate = ""; net = ""; drawdown = ""; streak = ""
                    page = 0
                }) { Text("Clear filters") }
            },
            confirmButton = { TextButton(onClick = { showFilters = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun ResultMenu(label: String, selected: String, options: List<String>, modifier: Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall)
                Text(selected, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium)
            }
            Text("⌄")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(text = { Text(option) }, onClick = {
                    expanded = false
                    onSelect(index)
                })
            }
        }
    }
}

private fun requireNumber(value: String, label: String, min: Double): Double {
    val parsed = value.trim().toDoubleOrNull()
    require(parsed != null && parsed.isFinite() && parsed >= min) { "$label must be at least $min." }
    return parsed
}

@Composable
private fun Choices(options: List<String>, selected: Set<String>, enabled: Boolean = true, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { option -> FilterChip(option in selected, { onSelect(option) }, { Text(option) }, enabled = enabled) }
    }
}

@Composable
private fun Field(value: String, change: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(),
                  enabled: Boolean = true, hint: String? = null) {
    OutlinedTextField(value, change, modifier, enabled = enabled, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        supportingText = hint?.let { { Text(it) } })
}

@Composable
private fun CompactMetrics(metrics: SilverMetrics) {
    MetricRow(listOf("Net" to fmt(metrics.net), "DD" to fmt(metrics.drawdown), "PF" to fmt(metrics.pf)))
    MetricRow(listOf("Trades" to metrics.count.toString(), "WR" to "${fmt(metrics.winRate, 1)}%",
        "Avg" to fmt(metrics.expectancy)))
}

@Composable
private fun MetricRow(values: List<Pair<String, String>>) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, value) in values) {
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = labelColor))
                    append("$label ")
                    pop()
                    append(value)
                },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetActions(applying: Boolean, load: (() -> Unit)?, save: (() -> Unit)?, chart: () -> Unit, strategy: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (load != null) TextButton(onClick = load) { Text("Load inputs") }
        if (save != null) TextButton(onClick = save) { Text("Save") }
        TextButton(onClick = chart, enabled = !applying) { Text("Chart") }
        TextButton(onClick = strategy, enabled = !applying) { Text("Strategy") }
    }
}
