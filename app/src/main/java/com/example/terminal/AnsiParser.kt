package com.example.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Real VT100/ANSI SGR escape sequence parser producing Compose AnnotatedString
 * with authentic terminal colors, bold/italic/underline, clear-screen, and carriage returns.
 */
object AnsiParser {

    private val baseColors = mapOf(
        30 to Color(0xFF1E1E1E),
        31 to Color(0xFFF14C4C),
        32 to Color(0xFF89D185),
        33 to Color(0xFFCCA700),
        34 to Color(0xFF3B8EEA),
        35 to Color(0xFFBC3FBC),
        36 to Color(0xFF29B8DB),
        37 to Color(0xFFE5E5E5),
        90 to Color(0xFF767676),
        91 to Color(0xFFF48771),
        92 to Color(0xFFA6E22E),
        93 to Color(0xFFF5F543),
        94 to Color(0xFF569CD6),
        95 to Color(0xFFD670D6),
        96 to Color(0xFF4EC9B0),
        97 to Color(0xFFFFFFFF)
    )

    fun toAnnotatedString(raw: String, defaultColor: Color): AnnotatedString {
        if (raw.isEmpty()) return AnnotatedString("")
        val cleaned = normalizeTerminalBuffer(raw)
        return buildAnnotatedString {
            var i = 0
            val n = cleaned.length
            var curColor = defaultColor
            var curBg: Color? = null
            var bold = false
            var italic = false
            var underline = false

            fun appendStyled(text: String) {
                if (text.isEmpty()) return
                val start = length
                append(text)
                addStyle(
                    SpanStyle(
                        color = curColor,
                        background = curBg ?: Color.Unspecified,
                        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = if (underline) TextDecoration.Underline else TextDecoration.None
                    ),
                    start,
                    length
                )
            }

            val acc = StringBuilder()
            while (i < n) {
                val ch = cleaned[i]
                if (ch == '\u001B' && i + 1 < n) {
                    val next = cleaned[i + 1]
                    if (next == '[') {
                        appendStyled(acc.toString())
                        acc.setLength(0)
                        var j = i + 2
                        while (j < n && cleaned[j] !in 'A'..'Z' && cleaned[j] !in 'a'..'z') j++
                        if (j < n) {
                            val cmd = cleaned[j]
                            val params = cleaned.substring(i + 2, j)
                            if (cmd == 'm') {
                                val codes = if (params.isEmpty()) listOf(0)
                                else params.split(';').mapNotNull { it.toIntOrNull() }
                                var k = 0
                                while (k < codes.size) {
                                    when (val c = codes[k]) {
                                        0 -> {
                                            curColor = defaultColor
                                            curBg = null
                                            bold = false
                                            italic = false
                                            underline = false
                                        }
                                        1 -> bold = true
                                        3 -> italic = true
                                        4 -> underline = true
                                        22 -> bold = false
                                        23 -> italic = false
                                        24 -> underline = false
                                        39 -> curColor = defaultColor
                                        49 -> curBg = null
                                        in 30..37, in 90..97 -> curColor = baseColors[c] ?: defaultColor
                                        in 40..47 -> curBg = baseColors[c - 10]
                                        in 100..107 -> curBg = baseColors[c - 10]
                                        38 -> if (k + 2 < codes.size && codes[k + 1] == 5) {
                                            curColor = xterm256(codes[k + 2])
                                            k += 2
                                        } else if (k + 4 < codes.size && codes[k + 1] == 2) {
                                            curColor = Color(
                                                codes[k + 2].coerceIn(0, 255),
                                                codes[k + 3].coerceIn(0, 255),
                                                codes[k + 4].coerceIn(0, 255)
                                            )
                                            k += 4
                                        }
                                    }
                                    k++
                                }
                            }
                            i = j + 1
                            continue
                        }
                    } else if (next == ']') {
                        // Skip OSC sequences (window title, etc.)
                        appendStyled(acc.toString())
                        acc.setLength(0)
                        var j = i + 2
                        while (j < n && cleaned[j] != '\u0007' && !(cleaned[j] == '\u001B' && j + 1 < n && cleaned[j + 1] == '\\')) {
                            j++
                        }
                        i = if (j < n && cleaned[j] == '\u001B') j + 2 else j + 1
                        continue
                    }
                }
                acc.append(ch)
                i++
            }
            appendStyled(acc.toString())
        }
    }

    /**
     * Resolves clear-screen (ESC[2J), backspace, and carriage returns into a clean display buffer
     * while preserving SGR color sequences (`ESC[...m`).
     */
    fun normalizeTerminalBuffer(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        val n = raw.length
        while (i < n) {
            val ch = raw[i]
            if (ch == '\u001B' && i + 1 < n && raw[i + 1] == '[') {
                var j = i + 2
                while (j < n && raw[j] !in 'A'..'Z' && raw[j] !in 'a'..'z') j++
                if (j < n) {
                    val params = raw.substring(i + 2, j)
                    val cmd = raw[j]
                    if (cmd == 'J' && (params == "2" || params == "3")) {
                        out.setLength(0)
                        i = j + 1
                        continue
                    }
                    if (cmd == 'K') {
                        i = j + 1
                        continue
                    }
                    if (cmd == 'm') {
                        out.append(raw, i, j + 1)
                        i = j + 1
                        continue
                    }
                    i = j + 1
                    continue
                }
            }
            when (ch) {
                '\r' -> {
                    if (i + 1 < n && raw[i + 1] == '\n') {
                        out.append('\n')
                        i += 2
                        continue
                    }
                    val lastNl = out.lastIndexOf("\n")
                    out.setLength(if (lastNl >= 0) lastNl + 1 else 0)
                }
                '\b', '\u007F' -> {
                    if (out.isNotEmpty() && out.last() != '\n') {
                        out.deleteCharAt(out.length - 1)
                    }
                }
                else -> out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private fun xterm256(index: Int): Color {
        val idx = index.coerceIn(0, 255)
        if (idx < 16) return baseColors[if (idx < 8) 30 + idx else 90 + (idx - 8)] ?: Color.White
        if (idx >= 232) {
            val v = 8 + (idx - 232) * 10
            return Color(v, v, v)
        }
        val c = idx - 16
        val r = (c / 36) * 51
        val g = ((c % 36) / 6) * 51
        val b = (c % 6) * 51
        return Color(r, g, b)
    }
}
