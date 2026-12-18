package com.btcusdt.lab.data

import android.content.res.AssetManager
import com.btcusdt.lab.model.*
import org.json.JSONObject

object SupertrendPresetCodec {
    private const val PREFIX = "// SUPERTREND_NATIVE_V1 "

    fun encode(p: SupertrendPreset): String = PREFIX + JSONObject().apply {
        put("symbol", p.symbol.name)
        put("family", p.family.name)
        put("frame", p.frame)
        put("length", p.length)
        put("factor", p.factor)
        put("stop", p.stop)
        put("target", p.target)
        put("trail", p.trail)
        put("side", p.side)
        with(p.settings) {
            put("start", start); put("validation", validation); put("holdout", holdout); put("end", end)
            put("risk", risk); put("historical", historicalSpread); put("slip", slippagePoints); put("stress", stress)
            put("first", first); put("last", last); put("cutoff", cutoff); put("hold", hold)
            put("cap", cap); put("weekdays", weekdays)
        }
        with(p.costs) {
            put("point", point); put("spread", fallbackSpread)
            put("flatFee", commissionPerUnit); put("feeRate", commissionPerSideRate)
        }
    }.toString()

    fun isNative(code: String): Boolean = code.startsWith(PREFIX)

    fun decode(code: String): SupertrendPreset? {
        if (!isNative(code)) return null
        return runCatching {
            val o = JSONObject(code.lineSequence().first().removePrefix(PREFIX))
            val g = SupertrendSettings(o.getString("start"), o.getString("validation"), o.getString("holdout"),
                o.getString("end"), o.getDouble("risk"), o.getBoolean("historical"), o.getDouble("slip"),
                o.getDouble("stress"), o.getInt("first"), o.getInt("last"), o.getInt("cutoff"), o.getInt("hold"),
                o.getInt("cap"), o.getBoolean("weekdays")).also { it.validate() }
            val c = SupertrendCosts(o.getDouble("point"), o.getDouble("spread"), o.getDouble("flatFee"), o.getDouble("feeRate"))
            require(c.point.isFinite() && c.point > 0 && listOf(c.fallbackSpread,c.commissionPerUnit,c.commissionPerSideRate)
                .all { it.isFinite() && it >= 0 })
            fun number(axis: SupertrendAxis, key: String) = axis.values(o.get(key).toString()).single()
            SupertrendPreset(MarketSymbol.valueOf(o.getString("symbol")), SupertrendFamily.valueOf(o.getString("family")),
                number(SupertrendAxis.FRAME,"frame").toInt(), number(SupertrendAxis.LENGTH,"length").toInt(),
                number(SupertrendAxis.FACTOR,"factor").toDouble(), number(SupertrendAxis.STOP,"stop").toDouble(),
                number(SupertrendAxis.TARGET,"target").toDouble(), o.getBoolean("trail"), number(SupertrendAxis.SIDE,"side"), g, c)
        }.getOrNull()
    }

    fun research(assets: AssetManager): List<SupertrendResult> {
        val root = JSONObject(assets.open("data/supertrend-mobile-shortlist.json").bufferedReader().use { it.readText() })
        val d = root.getJSONArray("dates")
        val settings = SupertrendSettings(d.getString(0), d.getString(1), d.getString(2), d.getString(3))
        val rows = root.getJSONArray("rows")
        fun stats(m: JSONObject) = SupertrendMetrics(m.getInt("trades"), m.getInt("wins"), m.getInt("losses"),
            m.getDouble("net"), m.getDouble("gross_win"), m.getDouble("gross_loss"), m.getDouble("closed_dd"),
            m.getDouble("m1_dd"), m.getInt("timed"), m.getInt("loss_streak"), m.getInt("positive_months"))
        return List(rows.length()) { index ->
            val o = rows.getJSONObject(index)
            val p = o.getJSONArray("params")
            val rowSettings = settings.copy(cap = o.optInt("cap", settings.cap))
            val symbol = MarketSymbol.entries.first { it.mt5Symbol == o.getString("symbol") }
            val preset = SupertrendPreset(symbol, SupertrendFamily.entries[p.getInt(0)], p.getInt(1),
                p.getInt(2), p.getDouble(3), listOf(1.5,2.25)[p.getInt(4)], listOf(1.25,1.75,2.5)[p.getInt(5)],
                p.getInt(6)==1, "BOTH", rowSettings, SupertrendCosts.research(symbol))
            SupertrendResult(preset, listOf("train","validation","holdout","stress").map { stats(o.getJSONObject(it)) })
        }
    }
}
