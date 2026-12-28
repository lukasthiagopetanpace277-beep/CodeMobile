package com.example.editor

import com.example.model.CodeLanguage
import org.json.JSONArray
import org.json.JSONObject

object CodeFormatter {

    fun format(code: String, language: CodeLanguage, tabSize: Int): Result<String> {
        val indentUnit = " ".repeat(tabSize)
        return when (language) {
            CodeLanguage.JSON -> runCatching {
                val trimmed = code.trim()
                if (trimmed.isEmpty()) return@runCatching ""
                if (trimmed.startsWith("[")) {
                    JSONArray(trimmed).toString(tabSize) + "\n"
                } else {
                    JSONObject(trimmed).toString(tabSize) + "\n"
                }
            }
            CodeLanguage.KOTLIN, CodeLanguage.JAVA, CodeLanguage.JAVASCRIPT,
            CodeLanguage.TYPESCRIPT, CodeLanguage.CSS -> Result.success(formatBraceLanguage(code, indentUnit))
            CodeLanguage.HTML, CodeLanguage.XML -> Result.success(formatMarkup(code, indentUnit))
            else -> Result.success(code.lines().joinToString("\n") { it.trimEnd() })
        }
    }

    private fun formatBraceLanguage(code: String, indentUnit: String): String {
        val out = StringBuilder()
        var level = 0
        for (rawLine in code.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                out.append('\n')
                continue
            }
            if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                level = (level - 1).coerceAtLeast(0)
            }
            out.append(indentUnit.repeat(level)).append(trimmed).append('\n')

            val opens = trimmed.count { it == '{' }
            val closes = trimmed.count { it == '}' }
            val startsWithClose = trimmed.startsWith("}")
            level = (level + opens - closes + if (startsWithClose) 1 else 0).coerceAtLeast(0)
        }
        return out.toString().trimEnd() + "\n"
    }

    private fun formatMarkup(code: String, indentUnit: String): String {
        val voidTags = setOf("meta", "link", "br", "hr", "img", "input", "source", "!doctype")
        val out = StringBuilder()
        var level = 0
        for (rawLine in code.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                out.append('\n')
                continue
            }
            val isClosing = trimmed.startsWith("</")
            if (isClosing) {
                level = (level - 1).coerceAtLeast(0)
            }
            out.append(indentUnit.repeat(level)).append(trimmed).append('\n')

            if (!isClosing && trimmed.startsWith("<") && !trimmed.startsWith("<!") && !trimmed.endsWith("/>")) {
                val tagName = trimmed.drop(1).takeWhile { it.isLetterOrDigit() || it == '-' || it == '!' }.lowercase()
                val closesSameLine = trimmed.contains("</$tagName>")
                if (tagName.isNotEmpty() && tagName !in voidTags && !closesSameLine && !trimmed.contains("</")) {
                    level++
                }
            }
        }
        return out.toString().trimEnd() + "\n"
    }
}
