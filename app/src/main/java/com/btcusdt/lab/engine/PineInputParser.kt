package com.btcusdt.lab.engine

/**
 * Kotlin port of dist/pine-inputs.mjs.
 * Parses Pine Script v6 input.* declarations into dynamic form fields and applies edited values back into source.
 */
data class PineScriptTitle(
    val kind: String,
    val name: String
)

data class PineInputDef(
    val variable: String,
    val type: String, // bool, float, int, string, session, time, color
    val title: String,
    val group: String,
    val value: String,
    val rawDefault: String,
    val start: Int,
    val end: Int,
    val min: Double? = null,
    val max: Double? = null,
    val step: Double? = null,
    val options: List<String>? = null
)

object PineInputParser {

    fun pineTitle(code: String): PineScriptTitle {
        val regex = Regex("""^\s*(strategy|indicator)\s*\(\s*(['"])(.*?)\2""", RegexOption.MULTILINE)
        val match = regex.find(code)
        return PineScriptTitle(
            kind = match?.groupValues?.getOrNull(1) ?: "script",
            name = match?.groupValues?.getOrNull(3) ?: "Untitled Pine script"
        )
    }

    private fun unquote(value: String): String {
        val text = value.trim()
        if (text.length >= 2 && ((text.startsWith("\"") && text.endsWith("\"")) || (text.startsWith("'") && text.endsWith("'")))) {
            return text.substring(1, text.length - 1)
                .replace("\\\"", "\"")
                .replace("\\'", "'")
                .replace("\\\\", "\\")
        }
        return text
    }

    private fun splitTop(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        var depth = 0
        var quote: Char? = null
        var escape = false
        for (i in text.indices) {
            val ch = text[i]
            if (quote != null) {
                if (escape) escape = false
                else if (ch == '\\') escape = true
                else if (ch == quote) quote = null
                continue
            }
            if (ch == '"' || ch == '\'') {
                quote = ch
                continue
            }
            when (ch) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> depth--
                ',' -> if (depth == 0) {
                    out.add(text.substring(start, i).trim())
                    start = i + 1
                }
            }
        }
        out.add(text.substring(start).trim())
        return out
    }

    private fun callEnd(code: String, openIdx: Int): Int {
        var depth = 0
        var quote: Char? = null
        var escape = false
        for (i in openIdx until code.length) {
            val ch = code[i]
            if (quote != null) {
                if (escape) escape = false
                else if (ch == '\\') escape = true
                else if (ch == quote) quote = null
                continue
            }
            if (ch == '"' || ch == '\'') {
                quote = ch
                continue
            }
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth == 0) return i
            }
        }
        return -1
    }

    private fun named(parts: List<String>, key: String): String? {
        val r = Regex("""^$key\s*=\s*(.*)$""", RegexOption.DOT_MATCHES_ALL)
        return parts.firstNotNullOfOrNull { part -> r.find(part)?.groupValues?.getOrNull(1)?.trim() }
    }

    private fun literalDisplay(raw: String, type: String): String {
        val text = raw.trim()
        return when (type) {
            "bool" -> if (text == "true") "true" else "false"
            "float", "int" -> text.toDoubleOrNull()?.let {
                if (type == "int") it.toLong().toString() else text
            } ?: text
            "time" -> text
            else -> unquote(text)
        }
    }

    fun parsePineInputs(code: String): List<PineInputDef> {
        val constants = mutableMapOf<String, String>()
        val constRegex = Regex("""\bstring\s+([A-Za-z_]\w*)\s*=\s*(['"])(.*?)\2""")
        for (m in constRegex.findAll(code)) {
            constants[m.groupValues[1]] = m.groupValues[3]
        }

        val found = mutableListOf<PineInputDef>()
        val inputRegex = Regex("""\binput\.(bool|float|int|string|session|time|color)\s*\(""")
        val varRegex = Regex("""([A-Za-z_]\w*)\s*=\s*$""")

        var cursor = 0
        while (cursor < code.length) {
            val match = inputRegex.find(code, cursor) ?: break
            val open = code.indexOf('(', match.range.first)
            val end = if (open >= 0) callEnd(code, open) else -1
            if (end < 0) {
                cursor = match.range.last + 1
                continue
            }
            val before = code.substring((match.range.first - 160).coerceAtLeast(0), match.range.first)
            val variable = varRegex.find(before)?.groupValues?.getOrNull(1)
            if (variable == null) {
                cursor = end + 1
                continue
            }

            val body = code.substring(open + 1, end)
            val parts = splitTop(body)
            val rawDefault = parts.getOrNull(0) ?: ""
            val type = match.groupValues[1]
            val titleRaw = named(parts, "title") ?: parts.getOrNull(1) ?: "\"$variable\""
            val groupRaw = named(parts, "group")
            val optionsRaw = named(parts, "options")
            val options = if (optionsRaw != null && optionsRaw.startsWith("[") && optionsRaw.endsWith("]")) {
                splitTop(optionsRaw.substring(1, optionsRaw.length - 1)).map { unquote(it) }
            } else null

            val rel = body.indexOf(rawDefault).coerceAtLeast(0)
            val start = open + 1 + rel

            found.add(
                PineInputDef(
                    variable = variable,
                    type = type,
                    title = unquote(titleRaw),
                    group = groupRaw?.let { constants[it] ?: unquote(it) } ?: "Inputs",
                    value = literalDisplay(rawDefault, type),
                    rawDefault = rawDefault,
                    start = start,
                    end = start + rawDefault.length,
                    min = named(parts, "minval")?.toDoubleOrNull(),
                    max = named(parts, "maxval")?.toDoubleOrNull(),
                    step = named(parts, "step")?.toDoubleOrNull(),
                    options = options
                )
            )
            cursor = end + 1
        }

        // Also parse zone geometry array<float> tuples (entryFibs, stopFibs, targetFibs)
        val arrayRegex = Regex("""\barray<float>\s+(entryFibs|stopFibs|targetFibs)\s*=\s*array\.from\s*\(([^)]+)\)""")
        for (m in arrayRegex.findAll(code)) {
            val varName = m.groupValues[1]
            val rawArgs = m.groupValues[2]
            val startIdx = m.groups[2]?.range?.first ?: continue
            val endIdx = (m.groups[2]?.range?.last ?: continue) + 1
            found.add(
                PineInputDef(
                    variable = varName,
                    type = "array_float",
                    title = "$varName (A, B, C, D)",
                    group = "04 / Zone Geometry Arrays",
                    value = rawArgs.trim(),
                    rawDefault = rawArgs,
                    start = startIdx,
                    end = endIdx
                )
            )
        }
        return found
    }

    private fun encodeLiteral(value: String, type: String): String {
        return when (type) {
            "bool" -> if (value.equals("true", ignoreCase = true)) "true" else "false"
            "int" -> value.toDoubleOrNull()?.toLong()?.toString() ?: "0"
            "float" -> value.toDoubleOrNull()?.toString() ?: "0.0"
            "array_float" -> value.split(',').mapNotNull { it.trim().toDoubleOrNull() }.joinToString(", ").ifEmpty { value }
            "time" -> {
                val trimmed = value.trim()
                if (trimmed.startsWith("timestamp(") || trimmed.toLongOrNull() != null) trimmed
                else "\"$trimmed\""
            }
            else -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        }
    }

    fun applyPineInputs(code: String, values: Map<String, String>): String {
        val edits = parsePineInputs(code)
            .filter { values.containsKey(it.variable) }
            .sortedByDescending { it.start }
        var updated = code
        for (input in edits) {
            val v = values[input.variable] ?: continue
            val encoded = encodeLiteral(v, input.type)
            updated = updated.substring(0, input.start) + encoded + updated.substring(input.end)
        }
        return updated
    }
}
