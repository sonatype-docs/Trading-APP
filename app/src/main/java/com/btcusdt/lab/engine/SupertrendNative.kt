package com.btcusdt.lab.engine

import android.content.res.AssetManager
import androidx.annotation.Keep
import com.btcusdt.lab.model.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

@Keep
object SupertrendNative {
    init { System.loadLibrary("supertrend") }

    private external fun open(assets: AssetManager, assetPath: String, settings: DoubleArray): Long
    private external fun close(handle: Long)
    private external fun evaluate(handle: Long, frame: Int, length: Int, factor: Int, family: Int,
                                  variants: DoubleArray, details: Boolean): DoubleArray

    class Session internal constructor(private val handle: Long) : AutoCloseable {
        private var open = true
        private fun run(presets: List<SupertrendPreset>, details: Boolean): DoubleArray {
            check(open)
            val first = presets.first()
            val variants = DoubleArray(presets.size * 4)
            presets.forEachIndexed { index, preset ->
                variants[index * 4] = preset.stop
                variants[index * 4 + 1] = preset.target
                variants[index * 4 + 2] = if (preset.trail) 1.0 else 0.0
                variants[index * 4 + 3] = preset.nativeSide
            }
            return evaluate(handle, first.frame, first.length, (first.factor * 1000).roundToInt(), first.family.ordinal,
                variants, details)
        }

        fun batch(presets: List<SupertrendPreset>): List<SupertrendResult> {
            val values = run(presets, false)
            check(values.size == presets.size * 44) { "Incomplete Supertrend matrix batch" }
            return presets.mapIndexed { index, preset ->
                SupertrendResult(preset, List(4) { phase ->
                    val i = index * 44 + phase * 11
                    SupertrendMetrics(values[i].toInt(), values[i+1].toInt(), values[i+2].toInt(), values[i+3],
                        values[i+4], values[i+5], values[i+6], values[i+7], values[i+8].toInt(),
                        values[i+9].toInt(), values[i+10].toInt())
                })
            }
        }

        fun ledger(preset: SupertrendPreset): List<RawTradeLeg> {
            val data = run(listOf(preset), true)
            check(data.size % 12 == 0) { "Incomplete Supertrend trade ledger" }
            return List(data.size / 12) { row ->
                val i = row * 12
                val time = data[i].toLong() * 60_000L
                val buy = data[i+2] > 0
                val entry = data[i+3]
                val high = data[i+10]
                val low = data[i+11]
                val exit = when (data[i+6].toInt().toChar()) {
                    'T' -> "TP"
                    'S' -> "SL"
                    'F' -> "TIME Supertrend flip"
                    else -> "TIME cutoff"
                }
                val id = "ST-${preset.symbol.mt5Symbol}-$time-A"
                RawTradeLeg(id, time, entry, data[i+7] * data[i+2], data[i+1].toLong() * 60_000L, data[i+4],
                    "X-$id", exit, data[i+5], if (buy) high-entry else entry-low, if (buy) entry-low else high-entry,
                    high, low, data[i+8], data[i+9])
            }
        }

        override fun close() {
            if (open) {
                open = false
                close(handle)
            }
        }
    }

    fun session(assets: AssetManager, symbol: MarketSymbol, g: SupertrendSettings, c: SupertrendCosts): Session {
        g.validate()
        val dates = g.dates().map { it / 60_000.0 }
        val settings = (dates + listOf(c.point, c.fallbackSpread, c.commissionPerUnit, c.commissionPerSideRate,
            if (g.historicalSpread) 1.0 else 0.0, g.slippagePoints, g.stress,
            g.first.toDouble(), g.last.toDouble(), g.cutoff.toDouble(), g.hold.toDouble(), 0.0, g.cap.toDouble(),
            if (g.weekdays) 1.0 else 0.0, g.risk)).toDoubleArray()
        return Session(open(assets, "data/mt5/${symbol.mt5Symbol}.fpm1", settings))
    }

    suspend fun matrix(
        assets: AssetManager, symbols: List<MarketSymbol>, families: List<SupertrendFamily>,
        axes: Map<SupertrendAxis,List<String>>, settings: SupertrendSettings, costs: Map<MarketSymbol,SupertrendCosts>,
        onProgress: (Int, MarketSymbol) -> Unit
    ): List<SupertrendResult> {
        val context = currentCoroutineContext()
        val results = ArrayList<SupertrendResult>()
        for (symbol in symbols) {
            context.ensureActive()
            session(assets, symbol, settings, costs.getValue(symbol)).use { engine ->
                for (frame in axes.getValue(SupertrendAxis.FRAME))
                    for (length in axes.getValue(SupertrendAxis.LENGTH))
                        for (factor in axes.getValue(SupertrendAxis.FACTOR))
                            for (family in families) {
                                val orders = sequence {
                                    for (stop in axes.getValue(SupertrendAxis.STOP))
                                        for (target in axes.getValue(SupertrendAxis.TARGET))
                                            for (trail in axes.getValue(SupertrendAxis.TRAIL))
                                                for (side in axes.getValue(SupertrendAxis.SIDE))
                                                    yield(SupertrendPreset(symbol, family, frame.toInt(), length.toInt(),
                                                        factor.toDouble(), stop.toDouble(), target.toDouble(), trail == "TRAIL",
                                                        side, settings, costs.getValue(symbol)))
                                }
                                for (chunk in orders.chunked(32)) {
                                    context.ensureActive()
                                    results.addAll(engine.batch(chunk))
                                    onProgress(results.size, symbol)
                                }
                            }
            }
        }
        return results.sortedWith(compareByDescending<SupertrendResult> { it.tier }.thenByDescending { it.rankScore }
            .thenByDescending { it[SupertrendPeriod.VALIDATION].trades })
    }
}
