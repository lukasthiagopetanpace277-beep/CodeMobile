package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MarkdownPreviewPane(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(p.editorBg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    Text(
                        text = block.text,
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = when (block.level) {
                            1 -> 24.sp
                            2 -> 19.sp
                            else -> 16.sp
                        }
                    )
                    if (block.level <= 2) {
                        HorizontalDivider(color = p.border)
                    }
                }
                is MdBlock.Bullet -> {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = "•",
                            color = p.accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(18.dp)
                        )
                        Text(
                            text = styleInlineMarkdown(block.text, p.syntax.function, p.inputBg),
                            color = p.textPrimary,
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.sidebarBg)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = block.code,
                            color = p.syntax.string,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
                is MdBlock.Paragraph -> {
                    Text(
                        text = styleInlineMarkdown(block.text, p.syntax.function, p.inputBg),
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

private fun parseMarkdownBlocks(md: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val lines = md.lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        when {
            line.trimStart().startsWith("```") -> {
                val buf = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                    buf.add(lines[i])
                    i++
                }
                result.add(MdBlock.CodeBlock(buf.joinToString("\n")))
            }
            line.startsWith("#") -> {
                val level = line.takeWhile { it == '#' }.length.coerceIn(1, 6)
                result.add(MdBlock.Heading(level, line.drop(level).trim()))
            }
            line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                result.add(MdBlock.Bullet(line.trimStart().drop(2).trim()))
            }
            line.isNotBlank() -> result.add(MdBlock.Paragraph(line.trim()))
        }
        i++
    }
    return result
}

private fun styleInlineMarkdown(
    text: String,
    codeColor: androidx.compose.ui.graphics.Color,
    codeBg: androidx.compose.ui.graphics.Color
) = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                val start = length
                append(text.substring(i + 2, end))
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                i = end + 2
                continue
            }
        }
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                val start = length
                append(text.substring(i + 1, end))
                addStyle(
                    SpanStyle(
                        color = codeColor,
                        background = codeBg,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.5.sp
                    ),
                    start,
                    length
                )
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}
