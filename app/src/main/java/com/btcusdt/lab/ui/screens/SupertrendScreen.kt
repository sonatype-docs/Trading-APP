package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.btcusdt.lab.data.SupertrendPresetCodec
import com.btcusdt.lab.model.*
import com.btcusdt.lab.ui.components.LabEmptyState
import java.time.LocalTime
import java.util.Locale

private enum class STPage(val title: String) {
    RESEARCH("Research"), MATRIX("Matrix"), RESULTS("Results"), SAVED("Saved")
}

private enum class STSort(val title: String) {
    RANK("Validation rank"), NET("Net P&L"), DD("Lowest drawdown"), PF("Profit factor"),
    WR("Win rate"), PAYOFF("Payoff"), AVG("Expectancy"), TRADES("Trade count"), STREAK("Loss streak")
}

private fun dec(x: Double) = if (x.isInfinite()) "∞" else "%.2f".format(Locale.US,x)
private fun clock(minute: Int): String = LocalTime.of(minute / 60, minute % 60).toString()

@Composable
fun SupertrendScreen(
    state: SupertrendState, saved: List<SavedPineScript>, applying: Boolean,
    loadResearch: () -> Unit, openDrawer: () -> Unit, cancel: () -> Unit,
    run: (List<MarketSymbol>, List<SupertrendFamily>, Map<SupertrendAxis,List<String>>, SupertrendSettings,
        Map<MarketSymbol,SupertrendCosts>) -> Unit,
    save: (SupertrendPreset) -> Unit,
    open: (SupertrendPreset, WorkspaceDestination, String?) -> Unit
) {
    LaunchedEffect(Unit) { loadResearch() }
    var page by rememberSaveable { mutableStateOf(STPage.RESEARCH) }
    var tickers by rememberSaveable { mutableStateOf(arrayListOf(MarketSymbol.XAUUSD.name)) }
    var families by rememberSaveable { mutableStateOf(ArrayList(SupertrendFamily.entries.map { it.name })) }
    var axes by rememberSaveable { mutableStateOf(ArrayList(SupertrendAxis.entries.map { it.starter })) }
    var dates by rememberSaveable { mutableStateOf(arrayListOf("2021-12-11","2024-12-01","2025-12-01","2026-12-01")) }
    var execution by rememberSaveable { mutableStateOf(arrayListOf("100","06:00","20:00","21:00","480","1","1","1.5")) }
    var feeInputs by rememberSaveable { mutableStateOf(ArrayList(List(MarketSymbol.entries.size * 3) { "" })) }
    var historical by rememberSaveable { mutableStateOf(true) }
    var weekdays by rememberSaveable { mutableStateOf(true) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(false) }
    var filterTicker by rememberSaveable { mutableStateOf("All") }
    var filterFamily by rememberSaveable { mutableStateOf("All") }
    var filterTf by rememberSaveable { mutableStateOf("All") }
    var passOnly by rememberSaveable { mutableStateOf(false) }
    var limits by rememberSaveable { mutableStateOf(ArrayList(List(7) { "" })) }
    var period by rememberSaveable { mutableStateOf(SupertrendPeriod.HOLDOUT) }
    var sort by rememberSaveable { mutableStateOf(STSort.RANK) }
    var offset by rememberSaveable { mutableStateOf(0) }

    val parsed = remember(axes) { runCatching { SupertrendAxis.entries.associateWith { it.values(axes[it.ordinal]) } } }
    val count = parsed.getOrNull()?.values?.fold(tickers.size.toLong()*families.size) { acc, axis ->
        (acc*axis.size).coerceAtMost(100_001L)
    }
    val persisted = remember(saved) { saved.mapNotNull { row -> SupertrendPresetCodec.decode(row.code)?.let { it to row.id } }.toMap() }
    val source = if (page == STPage.RESEARCH) state.research else state.results
    val filterOptions = remember(source) {
        listOf(source.map { it.preset.symbol.mt5Symbol }.distinct(), source.map { it.preset.family.label }.distinct(),
            source.map { it.preset.frame }.distinct().sorted().map { "${it}m" })
    }
    val rows = remember(source, filterTicker, filterFamily, filterTf, passOnly, limits, sort, period) {
        val selected = source.withIndex().filter { (_,row) ->
            val m = row[period]
            (!passOnly || row.passed) &&
                (filterTicker=="All" || row.preset.symbol.mt5Symbol==filterTicker) &&
                (filterFamily=="All" || row.preset.family.label==filterFamily) &&
                (filterTf=="All" || "${row.preset.frame}m"==filterTf) &&
                m.trades >= (limits[0].toIntOrNull() ?: 0) && m.pf >= (limits[1].toDoubleOrNull() ?: 0.0) &&
                m.wr*100 >= (limits[2].toDoubleOrNull() ?: 0.0) && m.net >= (limits[3].toDoubleOrNull() ?: Double.NEGATIVE_INFINITY) &&
                m.m1Dd <= (limits[4].toDoubleOrNull() ?: Double.POSITIVE_INFINITY) &&
                m.payoff >= (limits[5].toDoubleOrNull() ?: 0.0) && m.streak <= (limits[6].toIntOrNull() ?: Int.MAX_VALUE)
        }
        when(sort) {
            STSort.RANK -> selected
            STSort.NET -> selected.sortedByDescending { it.value[period].net }
            STSort.DD -> selected.sortedBy { it.value[period].m1Dd }
            STSort.PF -> selected.sortedByDescending { it.value[period].pf }
            STSort.WR -> selected.sortedByDescending { it.value[period].wr }
            STSort.PAYOFF -> selected.sortedByDescending { it.value[period].payoff }
            STSort.AVG -> selected.sortedByDescending { it.value[period].avg }
            STSort.TRADES -> selected.sortedByDescending { it.value[period].trades }
            STSort.STREAK -> selected.sortedBy { it.value[period].streak }
        }
    }

    fun load(p: SupertrendPreset) {
        tickers = arrayListOf(p.symbol.name); families = arrayListOf(p.family.name)
        axes = arrayListOf(p.frame.toString(),p.length.toString(),p.factor.toString(),p.stop.toString(),p.target.toString(),
            if(p.trail) "TRAIL" else "FIXED",p.side)
        val s=p.settings
        dates = arrayListOf(s.start,s.validation,s.holdout,s.end)
        execution = arrayListOf(s.risk.toString(),clock(s.first),clock(s.last),clock(s.cutoff),s.hold.toString(),
            s.cap.toString(),s.slippagePoints.toString(),s.stress.toString())
        historical=s.historicalSpread; weekdays=s.weekdays
        feeInputs=ArrayList(feeInputs).apply {
            set(p.symbol.ordinal*3,p.costs.fallbackSpread.toString())
            set(p.symbol.ordinal*3+1,p.costs.commissionPerUnit.toString())
            set(p.symbol.ordinal*3+2,(p.costs.commissionPerSideRate*100).toString())
        }
        page=STPage.MATRIX
    }

    fun start(full: Boolean) {
        error=""
        runCatching {
            val symbols=MarketSymbol.entries.filter { it.name in tickers }
            val rules=SupertrendFamily.entries.filter { it.name in families }
            require(symbols.isNotEmpty() && rules.isNotEmpty()) { "Select at least one ticker and rule." }
            val parsedAxes=parsed.getOrThrow()
            require(!full || count in 1L..100_000L) { "Narrow the matrix to at most 100,000 combinations." }
            fun minutes(text: String): Int {
                val time=LocalTime.parse(text.trim())
                require(time.second==0 && time.nano==0) { "Use HH:mm for session times." }
                return time.hour*60+time.minute
            }
            val s=SupertrendSettings(dates[0].trim(),dates[1].trim(),dates[2].trim(),dates[3].trim(),
                execution[0].toDouble(),historical,execution[6].toDouble(),execution[7].toDouble(),
                minutes(execution[1]),minutes(execution[2]),minutes(execution[3]),
                execution[4].toInt(),execution[5].toInt(),weekdays).also { it.validate() }
            val c=symbols.associateWith { symbol ->
                val base=SupertrendCosts.research(symbol)
                fun value(index: Int, default: Double): Double {
                    val number=feeInputs[symbol.ordinal*3+index].trim().ifBlank { default.toString() }.toDouble()
                    require(number.isFinite() && number>=0) { "Costs must be finite and nonnegative." }
                    return number
                }
                SupertrendCosts(base.point,value(0,base.fallbackSpread),value(1,base.commissionPerUnit),
                    value(2,base.commissionPerSideRate*100)/100)
            }
            page=STPage.RESULTS; offset=0; filterTicker="All"; filterFamily="All"; filterTf="All"
            run(symbols,rules,if(full) parsedAxes else parsedAxes.mapValues { listOf(it.value.first()) },s,c)
        }.onFailure { error=it.message ?: "Check matrix inputs." }
    }

    val listPage = offset.coerceAtMost(((rows.size-1)/20).coerceAtLeast(0))
    val listMode = page==STPage.RESULTS || page==STPage.RESEARCH
    val filterCount = listOf(filterTicker,filterFamily,filterTf).count { it!="All" }+
        limits.count { it.isNotBlank() }+if(passOnly) 1 else 0
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end=12.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=openDrawer) { Icon(Icons.Default.Menu,"Open navigation") }
            Text("Supertrend",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            Text("FundingPips M1",style=MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth()) {
            STPage.entries.forEach { tab ->
                Tab(page==tab,{ page=tab;offset=0;filterTicker="All";filterFamily="All";filterTf="All" },
                    modifier=Modifier.weight(1f),text={Text(tab.title,maxLines=1)})
            }
        }
        HorizontalDivider()
        if (listMode && source.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("${rows.size} of ${source.size} presets",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    TextButton(onClick={filter=true}) { Text(if(filterCount==0) "Filters" else "Filters ($filterCount)") }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    STMenu("Period · ${period.label}",SupertrendPeriod.entries.map { it.label },Modifier.weight(1f)) {
                        period=SupertrendPeriod.entries[it];offset=0
                    }
                    STMenu("Sort · ${sort.title}",STSort.entries.map { it.title },Modifier.weight(1f)) {
                        sort=STSort.entries[it];offset=0
                    }
                }
            }
            HorizontalDivider()
        }
        key(page,listPage,period,sort) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(10.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if (applying) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                when(page) {
                    STPage.RESEARCH,STPage.RESULTS -> {
                        if(page==STPage.RESEARCH) item {
                            Text("Frozen research · 50 distinct presets · 32,400 combinations · 15/30m · caps 1–3/day",
                                style=MaterialTheme.typography.bodySmall)
                        }
                        if(page==STPage.RESULTS && (state.running || source.isEmpty())) item {
                            Text(state.status.ifBlank { "Run a matrix to see results." })
                            if(state.running) {
                                LinearProgressIndicator(progress={state.progress},modifier=Modifier.fillMaxWidth())
                                OutlinedButton(onClick=cancel) { Text("Cancel matrix") }
                            } else OutlinedButton(onClick={page=STPage.MATRIX}) { Text("Open matrix") }
                        }
                        if(source.isNotEmpty() && rows.isEmpty()) item {
                            LabEmptyState(
                                icon = Icons.Default.Search,
                                title = "No matching presets",
                                guidance = "Adjust period or sort filters to view Supertrend results."
                            )
                        }
                        items(rows.drop(listPage*20).take(20),key={it.index}) { (index,row) ->
                            STResultCard(index+1,row,period,applying,persisted[row.preset], { load(row.preset) },save,open)
                        }
                    }
                    STPage.SAVED -> {
                        item { Text("${persisted.size} saved presets",style=MaterialTheme.typography.titleMedium) }
                        if(persisted.isEmpty()) item {
                            LabEmptyState(
                                icon = Icons.Default.Bookmark,
                                title = "No saved presets yet",
                                guidance = "Save a preset from Research or Results to pin it here.",
                                ctaLabel = "Open Results",
                                onCta = { page = STPage.RESULTS }
                            )
                        }
                        items(persisted.entries.toList(),key={it.value}) { (preset,id) ->
                            val savedName = saved.firstOrNull { it.id == id }?.name ?: preset.label
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(savedName,style=MaterialTheme.typography.titleSmall)
                                    Text("ATR ${preset.length} × ${preset.factor} · SL ${preset.stop} ATR · ${preset.target}R · " +
                                        "${if(preset.trail) "Trail" else "Fixed"} · cap ${preset.settings.cap}/day",
                                        style=MaterialTheme.typography.labelMedium)
                                    STActions(preset,id,applying,null,open,{load(preset)})
                                }
                            }
                        }
                    }
                    STPage.MATRIX -> {
                        item {
                            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
                            if(state.running) {
                                Text(state.status)
                                LinearProgressIndicator(progress={state.progress},modifier=Modifier.fillMaxWidth())
                                OutlinedButton(onClick=cancel) { Text("Cancel matrix") }
                            } else {
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Button(onClick={start(true)}) { Text("Run matrix") }
                                    OutlinedButton(onClick={start(false)}) { Text("Run first values") }
                                }
                            }
                            Text(if(count==null) "Check matrix values." else if(count>100_000) "More than 100,000 combinations" else "$count combinations")
                        }
                        item {
                            Text("Tickers",style=MaterialTheme.typography.titleMedium)
                            STChips(MarketSymbol.entries.map { it.mt5Symbol },MarketSymbol.entries.filter { it.name in tickers }.map { it.mt5Symbol }.toSet()) { ticker ->
                                val name=MarketSymbol.entries.first { it.mt5Symbol==ticker }.name
                                tickers=ArrayList(if(name in tickers) tickers-name else tickers+name)
                            }
                        }
                        item {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("Entry rules",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                                TextButton(onClick={families=ArrayList(SupertrendFamily.entries.map { it.name })}) { Text("All") }
                                TextButton(onClick={families=arrayListOf()}) { Text("Clear") }
                                TextButton(onClick={showRules=!showRules}) { Text(if(showRules) "Hide rules" else "Rules") }
                            }
                        }
                        items(SupertrendFamily.entries.chunked(2)) { pair ->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                pair.forEach { family ->
                                    Column(Modifier.weight(1f)) {
                                        FilterChip(family.name in families,{
                                            families=ArrayList(if(family.name in families) families-family.name else families+family.name)
                                        },{Text(family.label)}, modifier=Modifier.fillMaxWidth())
                                        if(showRules) Text(family.rule,style=MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        item { Text("Matrix ranges",style=MaterialTheme.typography.titleMedium) }
                        item { Text("Enter comma-separated values. Every selected combination uses M1 fills.",style=MaterialTheme.typography.bodySmall) }
                        items(SupertrendAxis.entries) { axis ->
                            STField(axes[axis.ordinal],{v->axes=ArrayList(axes).apply{set(axis.ordinal,v)}},axis.label,
                                hint=when(axis) { SupertrendAxis.TRAIL -> "FIXED, TRAIL"; SupertrendAxis.SIDE -> "BOTH, LONG, SHORT"; else -> null })
                        }
                        item {
                            TextButton(onClick={advanced=!advanced}) { Text(if(advanced) "Hide dates, sessions and costs" else "Dates, sessions and costs") }
                        }
                        if(advanced) {
                            item {
                                Text("UTC date splits",style=MaterialTheme.typography.titleMedium)
                                Text("YYYY-MM-DD. End date is exclusive.",style=MaterialTheme.typography.bodySmall)
                            }
                            items(listOf("Training starts","Validation starts","Holdout starts","End date").withIndex().toList()) { (index,label) ->
                                STField(dates[index],{v->dates=ArrayList(dates).apply{set(index,v)}},label)
                            }
                            item {
                                Text("Execution",style=MaterialTheme.typography.titleMedium)
                                STChips(listOf("Historical spreads","Weekdays only"),
                                    listOfNotNull("Historical spreads".takeIf { historical },"Weekdays only".takeIf { weekdays }).toSet()) {
                                    if(it=="Historical spreads") historical=!historical else weekdays=!weekdays
                                }
                            }
                            items(listOf("Risk per trade · USD","Entry start · UTC HH:mm","Entry end · UTC HH:mm","Flat by · UTC HH:mm",
                                "Maximum hold · minutes","Trades per day","Slippage · points","Cost stress · multiplier").withIndex().toList()) { (index,label) ->
                                STField(execution[index],{v->execution=ArrayList(execution).apply{set(index,v)}},label)
                            }
                            items(MarketSymbol.entries.filter { it.name in tickers }) { symbol ->
                                val costs=SupertrendCosts.research(symbol)
                                Text(symbol.mt5Symbol,style=MaterialTheme.typography.titleMedium)
                                listOf("Fallback or fixed spread" to costs.fallbackSpread,"Round-trip fee per unit" to costs.commissionPerUnit,
                                    "Commission per side · percent" to costs.commissionPerSideRate*100).forEachIndexed { index,(label,value) ->
                                    val i=symbol.ordinal*3+index
                                    STField(feeInputs[i],{v->feeInputs=ArrayList(feeInputs).apply{set(i,v)}},label,hint="Research default $value")
                                }
                            }
                        }
                    }
                }
            }
        }
        if(listMode && rows.size>20) {
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                TextButton(enabled=listPage>0,onClick={offset=listPage-1}) { Text("Previous") }
                Text("Page ${listPage+1} of ${(rows.size+19)/20}",style=MaterialTheme.typography.labelMedium)
                TextButton(enabled=(listPage+1)*20<rows.size,onClick={offset=listPage+1}) { Text("Next") }
            }
        }
    }

    if(filter && listMode) AlertDialog(
        onDismissRequest={filter=false},title={Text("Preset filters")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${rows.size} matches · ${period.label}")
                STChips(listOf("Passed holdout and stress"),if(passOnly) setOf("Passed holdout and stress") else emptySet()) {
                    passOnly=!passOnly;offset=0
                }
                listOf(Triple("Ticker",filterTicker,filterOptions[0]) to { v:String -> filterTicker=v },
                    Triple("Rule",filterFamily,filterOptions[1]) to { v:String -> filterFamily=v },
                    Triple("Signal TF",filterTf,filterOptions[2]) to { v:String -> filterTf=v }).forEach { (f,set) ->
                    val options=listOf("All")+f.third
                    STMenu("${f.first} · ${f.second}",options,Modifier.fillMaxWidth()) {set(options[it]);offset=0}
                }
                listOf("Min trades","Min PF","Min WR %","Min net","Max M1 DD","Min payoff","Max loss streak")
                    .withIndex().chunked(2).forEach { group ->
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            group.forEach { (i,label) ->
                                STField(limits[i],{v->limits=ArrayList(limits).apply{set(i,v)};offset=0},label,Modifier.weight(1f))
                            }
                        }
                    }
            }
        },
        dismissButton={TextButton(onClick={
            filterTicker="All";filterFamily="All";filterTf="All";passOnly=false;offset=0
            limits=ArrayList(List(7){""})
        }) {Text("Clear filters")}},
        confirmButton={TextButton(onClick={filter=false}) {Text("Done")}}
    )
}

@Composable
private fun STResultCard(rank: Int,row: SupertrendResult,period: SupertrendPeriod,applying: Boolean,savedId: String?,
                         load: ()->Unit,save: (SupertrendPreset)->Unit,
                         open: (SupertrendPreset,WorkspaceDestination,String?)->Unit) {
    val p=row.preset
    var expanded by remember(p) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("${p.symbol.mt5Symbol} · ${p.frame}m · ${p.family.label} · cap ${p.settings.cap}/day",
                    Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                Text(if(row.passed) "#$rank · Pass" else "#$rank",style=MaterialTheme.typography.labelSmall)
                IconButton(onClick={expanded=!expanded},modifier=Modifier.size(40.dp)) {
                    Icon(if(expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        if(expanded) "Hide preset details" else "Show preset details")
                }
            }
            Text("ATR ${p.length} × ${p.factor} · SL ${p.stop} ATR · ${p.target}R · ${if(p.trail) "Trail" else "Fixed"} · ${p.side}",
                style=MaterialTheme.typography.labelMedium)
            STMetrics(row[period])
            STActions(p,savedId,applying,save,open,null)
            if(expanded) {
                HorizontalDivider()
                Text(p.family.rule,Modifier.padding(vertical=4.dp))
                Text("${p.settings.start} to ${p.settings.end} UTC · $${p.settings.risk} risk · ${p.settings.stress}× cost stress",
                    style=MaterialTheme.typography.bodySmall)
                Text("Cash WR includes timed exits. Strategy uses its TP/SL reporting convention.",style=MaterialTheme.typography.bodySmall)
                SupertrendPeriod.entries.filter { it!=period }.forEach {
                    Text(it.label,Modifier.padding(top=8.dp),style=MaterialTheme.typography.labelMedium)
                    STMetrics(row[it])
                }
                TextButton(onClick=load) {Text("Load matrix inputs")}
            }
        }
    }
}

@Composable
private fun STMetrics(m: SupertrendMetrics) {
    val groups=listOf(listOf("Net ${dec(m.net)}","DD ${dec(m.m1Dd)}","PF ${dec(m.pf)}"),
        listOf("Trades ${m.trades}","WR ${dec(m.wr*100)}%","Payoff ${dec(m.payoff)}"))
    groups.forEach { group -> Row(Modifier.fillMaxWidth()) {
        group.forEach { Text(it,Modifier.weight(1f),style=MaterialTheme.typography.labelMedium) }
    } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun STActions(p: SupertrendPreset,id: String?,busy: Boolean,save: ((SupertrendPreset)->Unit)?,
                      open: (SupertrendPreset,WorkspaceDestination,String?)->Unit,load: (()->Unit)?) {
    FlowRow(Modifier.fillMaxWidth()) {
        if(save!=null) TextButton(enabled=id==null,onClick={save(p)}) {Text(if(id==null) "Save" else "Saved")}
        if(load!=null) TextButton(onClick=load) {Text("Load inputs")}
        TextButton(enabled=!busy,onClick={open(p,WorkspaceDestination.MARKET,id)}) {Text("Chart")}
        TextButton(enabled=!busy,onClick={open(p,WorkspaceDestination.STRATEGY_TESTER,id)}) {Text("Strategy")}
    }
}

@Composable
private fun STMenu(label: String,options: List<String>,modifier: Modifier,onSelect:(Int)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=6.dp)) {
            Text(label,style=MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded,{expanded=false}) {
            options.forEachIndexed { i,text -> DropdownMenuItem(text={Text(text)},onClick={expanded=false;onSelect(i)}) }
        }
    }
}

@Composable
private fun STChips(labels: List<String>,selected: Set<String>,click:(String)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        labels.forEach { label -> FilterChip(label in selected,{click(label)},{Text(label)}) }
    }
}

@Composable
private fun STField(value:String, change:(String)->Unit,label:String,modifier:Modifier=Modifier.fillMaxWidth(),hint:String?=null) {
    OutlinedTextField(value,change,modifier,label={Text(label)},singleLine=true,supportingText=hint?.let { { Text(it) } })
}
