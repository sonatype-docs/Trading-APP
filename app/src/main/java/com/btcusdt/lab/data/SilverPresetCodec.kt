package com.btcusdt.lab.data

import com.btcusdt.lab.model.MarketSymbol
import com.btcusdt.lab.model.SilverAxis
import com.btcusdt.lab.model.SilverDates
import com.btcusdt.lab.model.SilverPreset
import org.json.JSONObject

/** Stores the native configuration alongside existing saved strategy entries. */
object SilverPresetCodec {
    private const val PREFIX = "// SILVER_BULLET_V1 "

    fun encode(preset: SilverPreset): String = PREFIX + JSONObject().apply {
        put("symbol", preset.symbol.name)
        put("start", preset.start)
        put("end", preset.end)
        put("spread", preset.baseSpread)
        put("risk", preset.risk)
        put("quantityStep", preset.quantityStep)
        put("values", JSONObject().apply {
            SilverAxis.entries.forEach { put(it.name, preset[it]) }
        })
    }.toString()

    fun decode(code: String): SilverPreset? {
        if (!code.startsWith(PREFIX)) return null
        return runCatching {
            val json = JSONObject(code.lineSequence().first().removePrefix(PREFIX))
            val start = json.getString("start")
            val end = json.getString("end")
            SilverDates.parse(start, end)
            val axes = json.getJSONObject("values")
            val spread = json.getDouble("spread")
            val risk = json.getDouble("risk")
            val step = json.getDouble("quantityStep")
            require(spread.isFinite() && spread >= 0 && risk.isFinite() && risk > 0 && step.isFinite() && step >= 0)
            SilverPreset(MarketSymbol.valueOf(json.getString("symbol")), start, end, spread, risk, step,
                SilverAxis.entries.associateWith { it.values(axes.optString(it.name, it.baseline)).single() })
        }.getOrNull()
    }
}
