package com.example.editor

import androidx.compose.ui.graphics.Color

data class PreviewStyleTokens(
    val background: Color?,
    val cardBackground: Color?,
    val borderColor: Color?,
    val accentColor: Color?,
    val textColor: Color?,
    val mutedTextColor: Color?
)

sealed interface PreviewBlock {
    data class Badge(val text: String) : PreviewBlock
    data class Heading(val level: Int, val text: String) : PreviewBlock
    data class Paragraph(val text: String) : PreviewBlock
    data class CodeBlock(val code: String) : PreviewBlock
    data class ListItem(val text: String) : PreviewBlock
    data class DisplayValue(val label: String?, val value: String, val isAccent: Boolean) : PreviewBlock
    data class ButtonRow(val labels: List<Pair<String, Boolean>>) : PreviewBlock
    data class InputField(val placeholder: String) : PreviewBlock
    data class Link(val text: String, val href: String) : PreviewBlock
    data class Card(val children: List<PreviewBlock>) : PreviewBlock
    data object Divider : PreviewBlock
}

data class ParsedHtmlPreview(
    val title: String,
    val styleTokens: PreviewStyleTokens,
    val blocks: List<PreviewBlock>,
    val inlineStyleCount: Int,
    val inlineScriptCount: Int,
    val scriptConsoleMessages: List<String>
)

object HtmlPreviewParser {

    fun parse(html: String): ParsedHtmlPreview {
        val title = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)?.decodeEntities()?.trim().orEmpty()

        val styles = Regex("""<style[^>]*>(.*?)</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).map { it.groupValues[1] }.toList()
        val combinedCss = styles.joinToString("\n")
        val tokens = extractStyleTokens(combinedCss)

        val scripts = Regex("""<script[^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).map { it.groupValues[1] }.toList()
        val consoleHits = extractConsoleLogs(scripts.joinToString("\n"))

        val bodyRaw = Regex("""<body[^>]*>(.*?)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1) ?: html

        val cleaned = bodyRaw
            .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")

        val blocks = parseContainerBlocks(cleaned)

        return ParsedHtmlPreview(
            title = title,
            styleTokens = tokens,
            blocks = blocks,
            inlineStyleCount = styles.size,
            inlineScriptCount = scripts.size,
            scriptConsoleMessages = consoleHits
        )
    }

    private fun extractStyleTokens(css: String): PreviewStyleTokens {
        fun cssVar(name: String): Color? {
            val m = Regex("""--$name\s*:\s*(#[0-9a-fA-F]{3,8})""").find(css) ?: return null
            return parseHexColor(m.groupValues[1])
        }
        fun propColor(selector: String, prop: String): Color? {
            val block = Regex("""$selector\s*\{([^}]*)\}""", RegexOption.IGNORE_CASE).find(css)?.groupValues?.get(1) ?: return null
            val m = Regex("""\b$prop\s*:\s*(#[0-9a-fA-F]{3,8})""", RegexOption.IGNORE_CASE).find(block) ?: return null
            return parseHexColor(m.groupValues[1])
        }

        return PreviewStyleTokens(
            background = cssVar("bg") ?: propColor("body", "background(?:-color)?"),
            cardBackground = cssVar("card") ?: propColor("\\.card", "background(?:-color)?"),
            borderColor = cssVar("border"),
            accentColor = cssVar("accent") ?: propColor("\\.btn\\.primary", "background(?:-color)?"),
            textColor = cssVar("text") ?: propColor("body", "color"),
            mutedTextColor = cssVar("muted")
        )
    }

    private fun extractConsoleLogs(js: String): List<String> {
        val out = mutableListOf<String>()
        Regex("""console\.(?:log|warn|info)\(\s*["'`]([^"'`]+)["'`]""").findAll(js).forEach {
            if (out.size < 8) out.add(it.groupValues[1])
        }
        return out
    }

    private fun parseContainerBlocks(html: String): List<PreviewBlock> {
        val result = mutableListOf<PreviewBlock>()
        var remaining = html

        // Extract top-level <section class="card"> or <div class="card"> blocks in order
        val cardRegex = Regex(
            """<(section|div)\b[^>]*class=["'][^"']*card[^"']*["'][^>]*>(.*?)</\1>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        var cursor = 0
        for (match in cardRegex.findAll(remaining)) {
            if (match.range.first > cursor) {
                result.addAll(parseSimpleElements(remaining.substring(cursor, match.range.first)))
            }
            val innerBlocks = parseSimpleElements(match.groupValues[2])
            if (innerBlocks.isNotEmpty()) {
                result.add(PreviewBlock.Card(innerBlocks))
            }
            cursor = match.range.last + 1
        }
        if (cursor < remaining.length) {
            result.addAll(parseSimpleElements(remaining.substring(cursor)))
        }
        return result
    }

    private fun parseSimpleElements(html: String): List<PreviewBlock> {
        val blocks = mutableListOf<PreviewBlock>()
        val tokenRegex = Regex(
            """<(h[1-6]|p|li|pre|hr|a|input|button|div)\b([^>]*)>(.*?)</\1>|<(hr|input)\b([^>]*)/?>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val pendingButtons = mutableListOf<Pair<String, Boolean>>()
        fun flushButtons() {
            if (pendingButtons.isNotEmpty()) {
                blocks.add(PreviewBlock.ButtonRow(pendingButtons.toList()))
                pendingButtons.clear()
            }
        }

        for (match in tokenRegex.findAll(html)) {
            val selfTag = match.groupValues[4].lowercase()
            if (selfTag.isNotEmpty()) {
                flushButtons()
                when (selfTag) {
                    "hr" -> blocks.add(PreviewBlock.Divider)
                    "input" -> {
                        val attrs = match.groupValues[5]
                        val placeholder = Regex("""placeholder=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                            .find(attrs)?.groupValues?.get(1) ?: "Campo de texto"
                        blocks.add(PreviewBlock.InputField(placeholder))
                    }
                }
                continue
            }

            val tag = match.groupValues[1].lowercase()
            val attrs = match.groupValues[2]
            val inner = match.groupValues[3]
            val plainText = stripTags(inner).decodeEntities().replace(Regex("""\s+"""), " ").trim()

            when {
                tag == "button" -> {
                    if (plainText.isNotEmpty()) {
                        val isPrimary = attrs.contains("primary", ignoreCase = true)
                        pendingButtons.add(plainText to isPrimary)
                    }
                }
                tag == "div" -> {
                    val isBadge = attrs.contains("badge", ignoreCase = true)
                    val isCounter = attrs.contains("counter-value", ignoreCase = true)
                    val isClock = attrs.contains("clock", ignoreCase = true)
                    val isLabel = attrs.contains("label", ignoreCase = true)
                    val isActions = attrs.contains("actions", ignoreCase = true)
                    when {
                        isBadge && plainText.isNotEmpty() -> {
                            flushButtons()
                            blocks.add(PreviewBlock.Badge(plainText))
                        }
                        isCounter && plainText.isNotEmpty() -> {
                            flushButtons()
                            blocks.add(PreviewBlock.DisplayValue(null, plainText, isAccent = true))
                        }
                        isClock && plainText.isNotEmpty() -> {
                            flushButtons()
                            blocks.add(PreviewBlock.DisplayValue(null, plainText, isAccent = false))
                        }
                        isLabel && plainText.isNotEmpty() -> {
                            flushButtons()
                            blocks.add(PreviewBlock.Paragraph(plainText.uppercase()))
                        }
                        isActions -> {
                            blocks.addAll(parseSimpleElements(inner))
                        }
                        plainText.isNotEmpty() && !inner.contains("<div", ignoreCase = true) && !inner.contains("<button", ignoreCase = true) -> {
                            flushButtons()
                            blocks.add(PreviewBlock.Paragraph(plainText))
                        }
                        else -> {
                            blocks.addAll(parseSimpleElements(inner))
                        }
                    }
                }
                tag.startsWith("h") -> {
                    flushButtons()
                    if (plainText.isNotEmpty()) {
                        blocks.add(PreviewBlock.Heading(tag.drop(1).toIntOrNull() ?: 2, plainText))
                    }
                }
                tag == "p" -> {
                    flushButtons()
                    if (plainText.isNotEmpty()) blocks.add(PreviewBlock.Paragraph(plainText))
                }
                tag == "li" -> {
                    flushButtons()
                    if (plainText.isNotEmpty()) blocks.add(PreviewBlock.ListItem(plainText))
                }
                tag == "pre" -> {
                    flushButtons()
                    val codeText = stripTags(inner).decodeEntities().trimEnd()
                    if (codeText.isNotEmpty()) blocks.add(PreviewBlock.CodeBlock(codeText))
                }
                tag == "a" -> {
                    flushButtons()
                    val href = Regex("""href=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                        .find(attrs)?.groupValues?.get(1) ?: "#"
                    if (plainText.isNotEmpty()) blocks.add(PreviewBlock.Link(plainText, href))
                }
                tag == "hr" -> {
                    flushButtons()
                    blocks.add(PreviewBlock.Divider)
                }
                tag == "input" -> {
                    flushButtons()
                    val placeholder = Regex("""placeholder=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
                        .find(attrs)?.groupValues?.get(1) ?: "Campo de texto"
                    blocks.add(PreviewBlock.InputField(placeholder))
                }
            }
        }
        flushButtons()
        return blocks
    }

    private fun stripTags(input: String): String =
        input.replace(Regex("""<[^>]+>"""), "")

    private fun String.decodeEntities(): String = this
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace("&minus;", "−")

    private fun parseHexColor(hex: String): Color? {
        val clean = hex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                3 -> {
                    val r = "${clean[0]}${clean[0]}".toInt(16)
                    val g = "${clean[1]}${clean[1]}".toInt(16)
                    val b = "${clean[2]}${clean[2]}".toInt(16)
                    Color(r, g, b)
                }
                6 -> {
                    val rgb = clean.toLong(16)
                    Color(0xFF000000L or rgb)
                }
                8 -> Color(clean.toLong(16))
                else -> null
            }
        }.getOrNull()
    }
}
