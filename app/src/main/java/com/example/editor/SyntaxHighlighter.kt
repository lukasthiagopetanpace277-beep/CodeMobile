package com.example.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.model.CodeLanguage
import com.example.ui.theme.IdePalette

class SyntaxVisualTransformation(
    private val language: CodeLanguage,
    private val palette: IdePalette,
    private val findQuery: String = "",
    private val findCaseSensitive: Boolean = false,
    private val currentFindIndex: Int = 0
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = SyntaxHighlighter.highlight(
            code = text.text,
            language = language,
            palette = palette,
            findQuery = findQuery,
            findCaseSensitive = findCaseSensitive,
            currentFindIndex = currentFindIndex
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

object SyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var", "const",
        "data", "sealed", "enum", "override", "open", "abstract", "private", "protected",
        "internal", "public", "companion", "suspend", "inline", "reified", "typealias",
        "this", "super", "null", "true", "false", "is", "as", "in", "by", "out", "lateinit"
    )
    private val kotlinControl = setOf(
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw"
    )

    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements",
        "public", "private", "protected", "static", "final", "abstract", "void", "int",
        "long", "double", "float", "boolean", "char", "byte", "short", "new", "this",
        "super", "null", "true", "false", "instanceof", "synchronized", "volatile"
    )
    private val javaControl = setOf(
        "if", "else", "switch", "case", "default", "for", "while", "do", "return",
        "break", "continue", "try", "catch", "finally", "throw", "throws"
    )

    private val jsKeywords = setOf(
        "const", "let", "var", "function", "class", "extends", "new", "this", "super",
        "import", "export", "from", "default", "async", "await", "typeof", "instanceof",
        "void", "delete", "in", "of", "true", "false", "null", "undefined", "interface",
        "type", "enum", "implements", "private", "public", "protected", "readonly", "as"
    )
    private val jsControl = setOf(
        "if", "else", "switch", "case", "for", "while", "do", "return", "break",
        "continue", "try", "catch", "finally", "throw", "yield"
    )

    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "lambda", "with", "global", "nonlocal",
        "and", "or", "not", "is", "in", "True", "False", "None", "self", "async", "await",
        "pass", "del", "assert"
    )
    private val pythonControl = setOf(
        "if", "elif", "else", "for", "while", "return", "break", "continue",
        "try", "except", "finally", "raise", "yield", "match", "case"
    )

    private val sqlKeywords = setOf(
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
        "CREATE", "TABLE", "ALTER", "DROP", "JOIN", "INNER", "LEFT", "RIGHT", "ON",
        "GROUP", "BY", "ORDER", "ASC", "DESC", "LIMIT", "AS", "AND", "OR", "NOT", "NULL",
        "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "DISTINCT", "COUNT", "SUM", "AVG", "INDEX"
    )

    private val bashKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac",
        "function", "return", "exit", "export", "local", "echo", "cd", "ls", "mkdir", "rm",
        "cp", "mv", "cat", "grep", "chmod", "chown", "sudo", "true", "false"
    )

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: IdePalette,
        findQuery: String = "",
        findCaseSensitive: Boolean = false,
        currentFindIndex: Int = 0
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val syntax = palette.syntax

        return buildAnnotatedString {
            append(code)
            addStyle(SpanStyle(color = syntax.plain), 0, code.length)

            when (language) {
                CodeLanguage.HTML, CodeLanguage.XML -> highlightMarkup(code, this, palette)
                CodeLanguage.CSS -> highlightCss(code, this, palette)
                CodeLanguage.JSON -> highlightJson(code, this, palette)
                CodeLanguage.MARKDOWN -> highlightMarkdown(code, this, palette)
                CodeLanguage.PYTHON -> highlightCodeLike(
                    code, this, palette,
                    keywords = pythonKeywords,
                    control = pythonControl,
                    hashComment = true,
                    slashComment = false
                )
                CodeLanguage.BASH -> highlightCodeLike(
                    code, this, palette,
                    keywords = bashKeywords,
                    control = emptySet(),
                    hashComment = true,
                    slashComment = false
                )
                CodeLanguage.SQL -> highlightCodeLike(
                    code, this, palette,
                    keywords = sqlKeywords,
                    control = emptySet(),
                    hashComment = false,
                    slashComment = false,
                    dashComment = true,
                    caseInsensitiveKeywords = true
                )
                CodeLanguage.KOTLIN -> highlightCodeLike(
                    code, this, palette,
                    keywords = kotlinKeywords,
                    control = kotlinControl,
                    hashComment = false,
                    slashComment = true
                )
                CodeLanguage.JAVA -> highlightCodeLike(
                    code, this, palette,
                    keywords = javaKeywords,
                    control = javaControl,
                    hashComment = false,
                    slashComment = true
                )
                CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> highlightCodeLike(
                    code, this, palette,
                    keywords = jsKeywords,
                    control = jsControl,
                    hashComment = false,
                    slashComment = true
                )
                CodeLanguage.PLAIN -> Unit
            }

            if (findQuery.isNotEmpty()) {
                val ignoreCase = !findCaseSensitive
                var searchFrom = 0
                var matchIdx = 0
                while (searchFrom < code.length) {
                    val found = code.indexOf(findQuery, searchFrom, ignoreCase = ignoreCase)
                    if (found < 0) break
                    val bg = if (matchIdx == currentFindIndex) palette.findCurrentMatchBg else palette.findMatchBg
                    addStyle(SpanStyle(background = bg), found, found + findQuery.length)
                    searchFrom = found + maxOf(1, findQuery.length)
                    matchIdx++
                }
            }
        }
    }

    private fun highlightCodeLike(
        code: String,
        builder: AnnotatedString.Builder,
        palette: IdePalette,
        keywords: Set<String>,
        control: Set<String>,
        hashComment: Boolean,
        slashComment: Boolean,
        dashComment: Boolean = false,
        caseInsensitiveKeywords: Boolean = false
    ) {
        val syntax = palette.syntax
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            val next = if (i + 1 < n) code[i + 1] else '\u0000'

            // Single-line comments
            if ((slashComment && c == '/' && next == '/') ||
                (hashComment && c == '#') ||
                (dashComment && c == '-' && next == '-')
            ) {
                val start = i
                while (i < n && code[i] != '\n') i++
                builder.addStyle(SpanStyle(color = syntax.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }

            // Block comments /* ... */
            if (slashComment && c == '/' && next == '*') {
                val start = i
                i += 2
                while (i + 1 < n && !(code[i] == '*' && code[i + 1] == '/')) i++
                i = minOf(n, i + 2)
                builder.addStyle(SpanStyle(color = syntax.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }

            // Strings: ", ', `
            if (c == '"' || c == '\'' || c == '`') {
                val quote = c
                val start = i
                i++
                // Triple quotes
                if (i + 1 < n && code[i] == quote && code[i + 1] == quote) {
                    i += 2
                    while (i + 2 < n && !(code[i] == quote && code[i + 1] == quote && code[i + 2] == quote)) i++
                    i = minOf(n, i + 3)
                } else {
                    while (i < n && code[i] != quote && code[i] != '\n') {
                        if (code[i] == '\\' && i + 1 < n) i += 2 else i++
                    }
                    if (i < n && code[i] == quote) i++
                }
                builder.addStyle(SpanStyle(color = syntax.string), start, i)
                continue
            }

            // Annotations / decorators
            if (c == '@' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '_')) {
                val start = i
                i++
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                builder.addStyle(SpanStyle(color = syntax.annotation), start, i)
                continue
            }

            // Numbers
            if (c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '_')) i++
                builder.addStyle(SpanStyle(color = syntax.number), start, i)
                continue
            }

            // Identifiers & keywords
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                val word = code.substring(start, i)
                val checkWord = if (caseInsensitiveKeywords) word.uppercase() else word
                val lookaheadIdx = skipSpaces(code, i)
                when {
                    checkWord in control -> builder.addStyle(SpanStyle(color = syntax.controlKeyword), start, i)
                    checkWord in keywords -> builder.addStyle(SpanStyle(color = syntax.keyword), start, i)
                    lookaheadIdx < n && code[lookaheadIdx] == '(' -> builder.addStyle(SpanStyle(color = syntax.function), start, i)
                    word[0].isUpperCase() -> builder.addStyle(SpanStyle(color = syntax.type), start, i)
                }
                continue
            }

            i++
        }
    }

    private fun highlightMarkup(code: String, builder: AnnotatedString.Builder, palette: IdePalette) {
        val syntax = palette.syntax
        val n = code.length
        var i = 0
        while (i < n) {
            if (code.startsWith("<!--", i)) {
                val start = i
                val end = code.indexOf("-->", i + 4)
                i = if (end >= 0) end + 3 else n
                builder.addStyle(SpanStyle(color = syntax.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }
            if (code[i] == '<') {
                val start = i
                i++
                if (i < n && (code[i] == '/' || code[i] == '!' || code[i] == '?')) i++
                val tagStart = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '-' || code[i] == ':' || code[i] == '_')) i++
                if (i > tagStart) {
                    builder.addStyle(SpanStyle(color = syntax.tag), start, i)
                }
                // Attributes until '>'
                while (i < n && code[i] != '>') {
                    val ch = code[i]
                    if (ch == '"' || ch == '\'') {
                        val q = ch
                        val s = i
                        i++
                        while (i < n && code[i] != q) i++
                        if (i < n) i++
                        builder.addStyle(SpanStyle(color = syntax.string), s, i)
                    } else if (ch.isLetter() || ch == '_' || ch == ':') {
                        val aStart = i
                        while (i < n && (code[i].isLetterOrDigit() || code[i] == '-' || code[i] == ':' || code[i] == '_')) i++
                        builder.addStyle(SpanStyle(color = syntax.attribute), aStart, i)
                    } else {
                        i++
                    }
                }
                if (i < n && code[i] == '>') {
                    builder.addStyle(SpanStyle(color = syntax.textMutedFallback(palette)), i, i + 1)
                    i++
                }
                continue
            }
            i++
        }
    }

    private fun com.example.ui.theme.SyntaxColors.textMutedFallback(palette: IdePalette) = palette.textMuted

    private fun highlightCss(code: String, builder: AnnotatedString.Builder, palette: IdePalette) {
        val syntax = palette.syntax
        val n = code.length
        var i = 0
        var insideBraces = false
        while (i < n) {
            val c = code[i]
            val next = if (i + 1 < n) code[i + 1] else '\u0000'
            if (c == '/' && next == '*') {
                val start = i
                i += 2
                while (i + 1 < n && !(code[i] == '*' && code[i + 1] == '/')) i++
                i = minOf(n, i + 2)
                builder.addStyle(SpanStyle(color = syntax.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }
            if (c == '{') {
                insideBraces = true
                i++
                continue
            }
            if (c == '}') {
                insideBraces = false
                i++
                continue
            }
            if (c == '"' || c == '\'') {
                val q = c
                val start = i
                i++
                while (i < n && code[i] != q && code[i] != '\n') i++
                if (i < n && code[i] == q) i++
                builder.addStyle(SpanStyle(color = syntax.string), start, i)
                continue
            }
            if (c == '#' && insideBraces) {
                val start = i
                i++
                while (i < n && code[i].isLetterOrDigit()) i++
                builder.addStyle(SpanStyle(color = syntax.number), start, i)
                continue
            }
            if (c.isDigit() && insideBraces) {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '%')) i++
                builder.addStyle(SpanStyle(color = syntax.number), start, i)
                continue
            }
            if (!insideBraces && (c.isLetter() || c == '.' || c == '#' || c == ':' || c == '-')) {
                val start = i
                while (i < n && code[i] != '{' && code[i] != ',' && code[i] != '\n' && code[i] != ';') i++
                builder.addStyle(SpanStyle(color = syntax.function), start, i)
                continue
            }
            if (insideBraces && (c.isLetter() || c == '-')) {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '-')) i++
                val nextNonSpace = skipSpaces(code, i)
                if (nextNonSpace < n && code[nextNonSpace] == ':') {
                    builder.addStyle(SpanStyle(color = syntax.property), start, i)
                } else {
                    builder.addStyle(SpanStyle(color = syntax.string), start, i)
                }
                continue
            }
            i++
        }
    }

    private fun highlightJson(code: String, builder: AnnotatedString.Builder, palette: IdePalette) {
        val syntax = palette.syntax
        val n = code.length
        var i = 0
        while (i < n) {
            val c = code[i]
            if (c == '"') {
                val start = i
                i++
                while (i < n && code[i] != '"') {
                    if (code[i] == '\\' && i + 1 < n) i += 2 else i++
                }
                if (i < n) i++
                val nextNonSpace = skipSpaces(code, i)
                val color = if (nextNonSpace < n && code[nextNonSpace] == ':') syntax.property else syntax.string
                builder.addStyle(SpanStyle(color = color), start, i)
                continue
            }
            if (c.isDigit() || (c == '-' && i + 1 < n && code[i + 1].isDigit())) {
                val start = i
                i++
                while (i < n && (code[i].isDigit() || code[i] == '.' || code[i] == 'e' || code[i] == 'E' || code[i] == '+' || code[i] == '-')) i++
                builder.addStyle(SpanStyle(color = syntax.number), start, i)
                continue
            }
            if (c.isLetter()) {
                val start = i
                while (i < n && code[i].isLetter()) i++
                val word = code.substring(start, i)
                if (word == "true" || word == "false" || word == "null") {
                    builder.addStyle(SpanStyle(color = syntax.keyword), start, i)
                }
                continue
            }
            i++
        }
    }

    private fun highlightMarkdown(code: String, builder: AnnotatedString.Builder, palette: IdePalette) {
        val syntax = palette.syntax
        var lineStart = 0
        var inCodeBlock = false
        while (lineStart <= code.length) {
            val lineEnd = code.indexOf('\n', lineStart).let { if (it < 0) code.length else it }
            val line = code.substring(lineStart, lineEnd)
            when {
                line.trimStart().startsWith("```") -> {
                    inCodeBlock = !inCodeBlock
                    builder.addStyle(SpanStyle(color = syntax.comment), lineStart, lineEnd)
                }
                inCodeBlock -> {
                    builder.addStyle(SpanStyle(color = syntax.string), lineStart, lineEnd)
                }
                line.startsWith("#") -> {
                    builder.addStyle(SpanStyle(color = syntax.keyword, fontWeight = FontWeight.Bold), lineStart, lineEnd)
                }
                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                    val bulletIdx = line.indexOfFirst { it == '-' || it == '*' }
                    if (bulletIdx >= 0) {
                        builder.addStyle(SpanStyle(color = syntax.controlKeyword, fontWeight = FontWeight.Bold), lineStart + bulletIdx, lineStart + bulletIdx + 1)
                    }
                }
            }
            if (!inCodeBlock) {
                var idx = lineStart
                while (idx < lineEnd) {
                    if (code[idx] == '`') {
                        val close = code.indexOf('`', idx + 1)
                        if (close in (idx + 1)..lineEnd) {
                            builder.addStyle(SpanStyle(color = syntax.function, background = palette.inputBg), idx, close + 1)
                            idx = close + 1
                            continue
                        }
                    }
                    if (idx + 1 < lineEnd && code[idx] == '*' && code[idx + 1] == '*') {
                        val close = code.indexOf("**", idx + 2)
                        if (close in (idx + 2) until lineEnd) {
                            builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = syntax.type), idx, close + 2)
                            idx = close + 2
                            continue
                        }
                    }
                    idx++
                }
            }
            if (lineEnd == code.length) break
            lineStart = lineEnd + 1
        }
    }

    private fun skipSpaces(code: String, from: Int): Int {
        var i = from
        while (i < code.length && (code[i] == ' ' || code[i] == '\t')) i++
        return i
    }
}
