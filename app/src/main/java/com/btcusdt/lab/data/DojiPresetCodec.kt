package com.btcusdt.lab.data

import com.btcusdt.lab.model.*
import org.json.JSONObject

object DojiPresetCodec {
    private const val PREFIX = "// DOJI_NATIVE_V1 "
    fun encode(p: DojiPreset): String = PREFIX + JSONObject().apply {
        put("symbol", p.symbol.name); put("start", p.start); put("end", p.end)
        p.values.forEach { (a,v) -> put(a.name, v) }
    }.toString()
    fun decode(code: String): DojiPreset? = runCatching {
        val o = JSONObject(code.lineSequence().first().removePrefix(PREFIX))
        val values = DojiAxis.entries.associateWith { o.getString(it.name) }
        DojiPreset(MarketSymbol.valueOf(o.getString("symbol")), o.getString("start"), o.getString("end"), values)
    }.getOrNull().takeIf { code.startsWith(PREFIX) }
}
