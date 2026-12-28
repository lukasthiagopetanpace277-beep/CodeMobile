package com.example.editor

import com.example.model.CodeLanguage
import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object CodeAnalyzer {

    fun analyze(relativePath: String, content: String, language: CodeLanguage): List<Diagnostic> {
        val issues = mutableListOf<Diagnostic>()
        if (content.isBlank()) return issues

        // JSON syntax validation
        if (language == CodeLanguage.JSON) {
            val trimmed = content.trim()
            try {
                if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    JSONObject(trimmed)
                }
            } catch (e: JSONException) {
                val msg = e.message ?: "Erro de sintaxe JSON"
                val line = extractJsonLine(msg, content)
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = line,
                        column = 1,
                        message = "JSON inválido: $msg",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }

        // Balanced brackets check for code languages
        if (language in listOf(
                CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.JAVASCRIPT,
                CodeLanguage.TYPESCRIPT, CodeLanguage.CSS, CodeLanguage.JSON, CodeLanguage.PYTHON
            )
        ) {
            issues.addAll(checkBrackets(relativePath, content))
        }

        // TODO / FIXME markers
        content.lineSequence().forEachIndexed { index, line ->
            val todoIdx = line.indexOf("TODO", ignoreCase = false)
            if (todoIdx >= 0) {
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = index + 1,
                        column = todoIdx + 1,
                        message = line.substring(todoIdx).trim().take(72),
                        severity = DiagnosticSeverity.INFO
                    )
                )
            }
            val fixmeIdx = line.indexOf("FIXME", ignoreCase = false)
            if (fixmeIdx >= 0) {
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = index + 1,
                        column = fixmeIdx + 1,
                        message = line.substring(fixmeIdx).trim().take(72),
                        severity = DiagnosticSeverity.WARNING
                    )
                )
            }
        }

        return issues
    }

    private fun checkBrackets(path: String, content: String): List<Diagnostic> {
        val result = mutableListOf<Diagnostic>()
        data class OpenToken(val char: Char, val line: Int, val col: Int)
        val stack = ArrayDeque<OpenToken>()
        var line = 1
        var col = 0
        var i = 0
        val n = content.length

        while (i < n) {
            val c = content[i]
            val next = if (i + 1 < n) content[i + 1] else '\u0000'
            if (c == '\n') {
                line++
                col = 0
                i++
                continue
            }
            col++

            // Skip line comments
            if (c == '/' && next == '/') {
                while (i < n && content[i] != '\n') i++
                continue
            }
            // Skip block comments
            if (c == '/' && next == '*') {
                i += 2
                while (i + 1 < n && !(content[i] == '*' && content[i + 1] == '/')) {
                    if (content[i] == '\n') {
                        line++
                        col = 0
                    }
                    i++
                }
                i += 2
                continue
            }
            // Skip strings
            if (c == '"' || c == '\'' || c == '`') {
                val quote = c
                i++
                while (i < n && content[i] != quote) {
                    if (content[i] == '\\') {
                        i += 2
                        continue
                    }
                    if (content[i] == '\n') {
                        if (quote != '`') break
                        line++
                        col = 0
                    }
                    i++
                }
                i++
                continue
            }

            when (c) {
                '(', '{', '[' -> stack.addLast(OpenToken(c, line, col))
                ')', '}', ']' -> {
                    val expected = when (c) {
                        ')' -> '('
                        '}' -> '{'
                        else -> '['
                    }
                    if (stack.isEmpty()) {
                        result.add(
                            Diagnostic(path, line, col, "Fechamento inesperado '$c'", DiagnosticSeverity.ERROR)
                        )
                    } else if (stack.last().char != expected) {
                        val open = stack.removeLast()
                        result.add(
                            Diagnostic(
                                path, line, col,
                                "Esperado fechamento para '${open.char}' (linha ${open.line}), encontrado '$c'",
                                DiagnosticSeverity.ERROR
                            )
                        )
                    } else {
                        stack.removeLast()
                    }
                }
            }
            i++
        }

        for (unclosed in stack) {
            result.add(
                Diagnostic(
                    path,
                    unclosed.line,
                    unclosed.col,
                    "Delimitador '${unclosed.char}' não foi fechado",
                    DiagnosticSeverity.WARNING
                )
            )
        }
        return result.take(15)
    }

    private fun extractJsonLine(message: String, content: String): Int {
        val charMatch = Regex("""character\s+(\d+)""").find(message)
        val charIndex = charMatch?.groupValues?.get(1)?.toIntOrNull() ?: return 1
        return content.take(charIndex.coerceAtMost(content.length)).count { it == '\n' } + 1
    }
}
