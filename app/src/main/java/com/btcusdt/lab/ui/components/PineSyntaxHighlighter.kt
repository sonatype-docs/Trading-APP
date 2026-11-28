package com.btcusdt.lab.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.btcusdt.lab.ui.theme.LabColors

object PineSyntaxHighlighter {

    private val KEYWORDS = hashSetOf(
        "if", "else", "for", "to", "by", "while", "switch",
        "break", "continue", "return", "var", "varip", "const",
        "import", "export", "method", "type", "enum",
        "and", "or", "not", "true", "false", "na", "as"
    )

    private val TYPES = hashSetOf(
        "int", "float", "bool", "string", "color",
        "line", "box", "label", "table", "polyline",
        "array", "matrix", "map", "series", "simple"
    )

    private val NAMESPACES = hashSetOf(
        "strategy", "indicator", "library", "input", "math", "str",
        "array", "ta", "request", "box", "line", "label", "table",
        "color", "syminfo", "timeframe", "barstate", "barmerge",
        "runtime", "session", "ticker", "currency", "display",
        "location", "shape", "size", "style", "xloc", "yloc",
        "extend", "format", "position", "order", "dividends", "splits"
    )

    private val BUILTINS = hashSetOf(
        "time", "time_close", "timenow", "timestamp",
        "year", "month", "weekofyear", "dayofmonth", "dayofweek",
        "hour", "minute", "second", "nz", "fixnan", "na",
        "plot", "plotshape", "plotchar", "plotbar", "plotcandle",
        "bgcolor", "barcolor", "fill", "hline", "alert", "alertcondition",
        "open", "high", "low", "close", "volume", "hl2", "hlc3", "ohlc4", "hlcc4",
        "bar_index", "last_bar_index", "last_bar_time"
    )

    fun highlightLine(
        line: String,
        lab: LabColors,
        searchQuery: String = "",
        isFocusedMatchLine: Boolean = false
    ): AnnotatedString {
        if (line.isEmpty()) return AnnotatedString("")

        return buildAnnotatedString {
            append(line)

            val len = line.length
            var i = 0

            while (i < len) {
                val ch = line[i]

                // 1. Comments & Compiler Directives (//@version=6, // ...)
                if (ch == '/' && i + 1 < len && line[i + 1] == '/') {
                    val isDirective = i + 2 < len && line[i + 2] == '@'
                    addStyle(
                        style = if (isDirective) {
                            SpanStyle(
                                color = lab.warningAmber,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            SpanStyle(
                                color = lab.textMuted,
                                fontStyle = FontStyle.Italic
                            )
                        },
                        start = i,
                        end = len
                    )
                    break
                }

                // 2. String literals ("..." or '...')
                if (ch == '"' || ch == '\'') {
                    val quote = ch
                    var j = i + 1
                    while (j < len) {
                        if (line[j] == '\\' && j + 1 < len) {
                            j += 2
                            continue
                        }
                        if (line[j] == quote) {
                            j++
                            break
                        }
                        j++
                    }
                    addStyle(
                        style = SpanStyle(color = lab.bullish),
                        start = i,
                        end = j
                    )
                    i = j
                    continue
                }

                // 3. Hex Color literals (#rrggbb or #rrggbbaa)
                if (ch == '#') {
                    var j = i + 1
                    while (j < len && isHexDigit(line[j])) j++
                    val hexLen = j - i - 1
                    if (hexLen == 6 || hexLen == 8) {
                        val swatch = parseHexColor(line.substring(i + 1, j))
                        addStyle(
                            style = SpanStyle(
                                color = if (swatch != null && isReadableOnBg(swatch, lab.isDark)) swatch else lab.tokyoPurple,
                                background = swatch?.copy(alpha = 0.16f) ?: Color.Transparent,
                                fontWeight = FontWeight.SemiBold
                            ),
                            start = i,
                            end = j
                        )
                        i = j
                        continue
                    }
                }

                // 4. Numeric literals (digits, decimals, scientific notation)
                if (ch.isDigit() || (ch == '.' && i + 1 < len && line[i + 1].isDigit())) {
                    var j = i
                    var seenDot = ch == '.'
                    if (seenDot) j++
                    while (j < len) {
                        val c = line[j]
                        if (c.isDigit()) {
                            j++
                        } else if (c == '.' && !seenDot && j + 1 < len && line[j + 1].isDigit()) {
                            seenDot = true
                            j++
                        } else if ((c == 'e' || c == 'E') && j + 1 < len &&
                            (line[j + 1].isDigit() || ((line[j + 1] == '+' || line[j + 1] == '-') && j + 2 < len && line[j + 2].isDigit()))
                        ) {
                            j++
                            if (line[j] == '+' || line[j] == '-') j++
                        } else {
                            break
                        }
                    }
                    addStyle(
                        style = SpanStyle(color = lab.warningAmber),
                        start = i,
                        end = j
                    )
                    i = j
                    continue
                }

                // 5. Identifiers, Keywords, Types, Namespaces, Function Calls
                if (ch.isLetter() || ch == '_') {
                    var j = i + 1
                    while (j < len && (line[j].isLetterOrDigit() || line[j] == '_')) {
                        j++
                    }
                    val word = line.substring(i, j)
                    val prevNonSpace = previousNonSpaceChar(line, i)
                    val nextNonSpace = nextNonSpaceChar(line, j)

                    val style = when {
                        word in KEYWORDS -> SpanStyle(
                            color = lab.tokyoPurple,
                            fontWeight = FontWeight.Bold
                        )
                        word in TYPES && prevNonSpace != '.' -> SpanStyle(
                            color = lab.londonCyan,
                            fontWeight = FontWeight.Medium
                        )
                        word in NAMESPACES && nextNonSpace == '.' -> SpanStyle(
                            color = lab.accentCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        prevNonSpace == '.' -> SpanStyle(
                            color = lab.accentCyan
                        )
                        word in BUILTINS -> SpanStyle(
                            color = lab.accentCyan
                        )
                        nextNonSpace == '(' -> SpanStyle(
                            color = lab.accentCyan,
                            fontWeight = FontWeight.Medium
                        )
                        else -> SpanStyle(color = lab.textPrimary)
                    }
                    addStyle(style = style, start = i, end = j)
                    i = j
                    continue
                }

                // 6. Operators & punctuation
                if (ch in OPERATORS) {
                    addStyle(
                        style = SpanStyle(color = lab.textSecondary),
                        start = i,
                        end = i + 1
                    )
                }

                i++
            }

            // Overlay search match highlights
            if (searchQuery.isNotBlank()) {
                val query = searchQuery
                var searchFrom = 0
                while (searchFrom < line.length) {
                    val idx = line.indexOf(query, startIndex = searchFrom, ignoreCase = true)
                    if (idx < 0) break
                    addStyle(
                        style = SpanStyle(
                            background = if (isFocusedMatchLine) {
                                lab.warningAmber.copy(alpha = 0.45f)
                            } else {
                                lab.warningAmber.copy(alpha = 0.25f)
                            },
                            color = lab.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        start = idx,
                        end = idx + query.length
                    )
                    searchFrom = idx + query.length.coerceAtLeast(1)
                }
            }
        }
    }

    private val OPERATORS = hashSetOf(
        '=', '+', '-', '*', '/', '%', '!', '<', '>', '?', ':',
        '(', ')', '[', ']', '{', '}', ',', '.'
    )

    private fun isHexDigit(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    private fun parseHexColor(hex: String): Color? {
        return runCatching {
            val v = hex.toLong(16)
            when (hex.length) {
                6 -> Color((0xFF000000L or v).toInt())
                8 -> {
                    // Pine Script uses #RRGGBBAA
                    val r = ((v shr 24) and 0xFF).toInt()
                    val g = ((v shr 16) and 0xFF).toInt()
                    val b = ((v shr 8) and 0xFF).toInt()
                    val a = (v and 0xFF).toInt()
                    Color(red = r, green = g, blue = b, alpha = a)
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun isReadableOnBg(color: Color, isDarkBg: Boolean): Boolean {
        val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
        return if (isDarkBg) luminance > 0.28f else luminance < 0.72f
    }

    private fun previousNonSpaceChar(s: String, index: Int): Char? {
        var p = index - 1
        while (p >= 0) {
            if (!s[p].isWhitespace()) return s[p]
            p--
        }
        return null
    }

    private fun nextNonSpaceChar(s: String, index: Int): Char? {
        var n = index
        while (n < s.length) {
            if (!s[n].isWhitespace()) return s[n]
            n++
        }
        return null
    }
}
