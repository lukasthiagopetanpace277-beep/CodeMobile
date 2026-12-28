package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.SyntaxVisualTransformation
import com.example.model.EditorSettings
import com.example.model.EditorTab
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CodeEditorPane(
    tab: EditorTab,
    settings: EditorSettings,
    cursorLine: Int,
    pendingCursorOffset: Int?,
    showFindBar: Boolean,
    findQuery: String,
    replaceQuery: String,
    findCaseSensitive: Boolean,
    findMatchCount: Int,
    currentFindIndex: Int,
    onContentChange: (String, Int) -> Unit,
    onCursorChange: (String, Int) -> Unit,
    onConsumePendingCursor: () -> Unit,
    onUpdateFindQuery: (String) -> Unit,
    onUpdateReplaceQuery: (String) -> Unit,
    onToggleFindCase: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceCurrent: () -> Unit,
    onReplaceAll: () -> Unit,
    onCloseFind: () -> Unit,
    textFieldValueHolder: (TextFieldValue, (TextFieldValue) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    var fieldValue by remember(tab.relativePath) {
        mutableStateOf(
            TextFieldValue(
                text = tab.content,
                selection = TextRange(tab.cursorOffset.coerceIn(0, tab.content.length))
            )
        )
    }

    // Sync external updates (undo/redo, format, discard, symbol insert)
    LaunchedEffect(tab.content, pendingCursorOffset) {
        val nextOffset = (pendingCursorOffset ?: fieldValue.selection.start).coerceIn(0, tab.content.length)
        if (tab.content != fieldValue.text || pendingCursorOffset != null) {
            fieldValue = TextFieldValue(
                text = tab.content,
                selection = TextRange(nextOffset)
            )
            if (pendingCursorOffset != null) {
                onConsumePendingCursor()
            }
        }
    }

    // Expose live TextFieldValue so AccessoryBar can insert snippets at exact cursor
    textFieldValueHolder(fieldValue) { updated ->
        fieldValue = updated
        if (updated.text != tab.content) {
            onContentChange(updated.text, updated.selection.start)
        } else {
            onCursorChange(updated.text, updated.selection.start)
        }
    }

    val lineHeightSp = (settings.fontSizeSp * 1.48f).sp
    val lineCount = remember(fieldValue.text) { fieldValue.text.count { it == '\n' } + 1 }
    val gutterWidth = remember(lineCount) {
        val digits = lineCount.toString().length.coerceAtLeast(2)
        (digits * 9 + 18).dp
    }

    val visualTransformation = remember(tab.language, p, showFindBar, findQuery, findCaseSensitive, currentFindIndex) {
        SyntaxVisualTransformation(
            language = tab.language,
            palette = p,
            findQuery = if (showFindBar) findQuery else "",
            findCaseSensitive = findCaseSensitive,
            currentFindIndex = currentFindIndex
        )
    }

    Column(modifier = modifier.fillMaxSize().background(p.editorBg)) {
        AnimatedVisibility(visible = showFindBar) {
            FindReplaceBar(
                findQuery = findQuery,
                replaceQuery = replaceQuery,
                caseSensitive = findCaseSensitive,
                matchCount = findMatchCount,
                currentIndex = currentFindIndex,
                onFindChange = onUpdateFindQuery,
                onReplaceChange = onUpdateReplaceQuery,
                onToggleCase = onToggleFindCase,
                onPrev = onPrevMatch,
                onNext = onNextMatch,
                onReplace = onReplaceCurrent,
                onReplaceAll = onReplaceAll,
                onClose = onCloseFind
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Scrollable code + gutter surface
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(vScroll)
                    .padding(vertical = 8.dp)
            ) {
                if (settings.showLineNumbers) {
                    Column(
                        modifier = Modifier
                            .width(gutterWidth)
                            .background(p.editorGutterBg)
                            .padding(end = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (line in 1..lineCount) {
                            val isActive = line == cursorLine
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isActive) p.editorActiveLineBg else p.editorGutterBg),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = line.toString(),
                                    color = if (isActive) p.editorActiveLineNumber else p.editorLineNumber,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = (settings.fontSizeSp * 0.92f).sp,
                                    lineHeight = lineHeightSp,
                                    textAlign = TextAlign.End,
                                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                val editorModifier = Modifier
                    .weight(1f)
                    .let { if (!settings.wordWrap) it.horizontalScroll(hScroll) else it }
                    .padding(start = 6.dp, end = 24.dp, bottom = 140.dp)

                BasicTextField(
                    value = fieldValue,
                    onValueChange = { incoming ->
                        val processed = applySmartEditing(
                            previous = fieldValue,
                            incoming = incoming,
                            autoClose = settings.autoCloseBrackets
                        )
                        fieldValue = processed
                        if (processed.text != tab.content) {
                            onContentChange(processed.text, processed.selection.start)
                        } else {
                            onCursorChange(processed.text, processed.selection.start)
                        }
                    },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = lineHeightSp,
                        color = p.syntax.plain
                    ),
                    cursorBrush = SolidColor(p.accent),
                    visualTransformation = visualTransformation,
                    modifier = editorModifier.testTag("code_editor_input")
                )
            }

            // Optional VS Code style Minimap
            if (settings.showMinimap) {
                CodeMinimap(
                    code = fieldValue.text,
                    activeLine = cursorLine,
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                        .background(p.editorBg)
                )
            }
        }
    }
}

@Composable
private fun CodeMinimap(
    code: String,
    activeLine: Int,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val lines = remember(code) { code.lines().take(240) }
    Canvas(modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
        val barH = 2.dp.toPx()
        val step = 4.dp.toPx()
        val maxW = size.width
        lines.forEachIndexed { idx, raw ->
            val y = idx * step
            if (y > size.height) return@Canvas
            val trimmed = raw.trimStart()
            if (idx + 1 == activeLine) {
                drawRect(
                    color = p.accent.copy(alpha = 0.25f),
                    topLeft = Offset(0f, y - 1f),
                    size = Size(maxW, step + 1f)
                )
            }
            if (trimmed.isNotEmpty()) {
                val indentRatio = (raw.length - trimmed.length).coerceAtMost(20) / 80f
                val lenRatio = (trimmed.length.coerceAtMost(72)) / 72f
                val x = indentRatio * maxW
                val w = (lenRatio * (maxW - x)).coerceAtLeast(3f)
                val color = when {
                    trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("/*") -> p.syntax.comment
                    trimmed.startsWith("<") -> p.syntax.tag
                    trimmed.startsWith("fun ") || trimmed.startsWith("function ") || trimmed.startsWith("def ") -> p.syntax.function
                    trimmed.contains("class ") || trimmed.contains("interface ") -> p.syntax.type
                    trimmed.contains("\"") || trimmed.contains("'") -> p.syntax.string
                    else -> p.textMuted
                }
                drawRect(
                    color = color.copy(alpha = 0.55f),
                    topLeft = Offset(x, y),
                    size = Size(w, barH)
                )
            }
        }
    }
}

@Composable
private fun FindReplaceBar(
    findQuery: String,
    replaceQuery: String,
    caseSensitive: Boolean,
    matchCount: Int,
    currentIndex: Int,
    onFindChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    val p = IdeTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(p.sidebarBg)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = findQuery,
                onValueChange = onFindChange,
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                cursorBrush = SolidColor(p.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(p.inputBg)
                            .border(1.dp, p.inputBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (findQuery.isEmpty()) {
                            Text("Localizar...", color = p.textMuted, fontSize = 12.sp, fontFamily = InterFontFamily)
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).testTag("find_input")
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (matchCount == 0) "0/0" else "${currentIndex + 1}/$matchCount",
                color = p.textSecondary,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (caseSensitive) p.accentContainer else p.inputBg)
                    .clickable(onClick = onToggleCase)
                    .testTag("find_case_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aa",
                    color = if (caseSensitive) p.accent else p.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily
                )
            }
            IconButton(onClick = onPrev) {
                Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.cd_prev_match), tint = p.textPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.cd_next_match), tint = p.textPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, stringResource(R.string.cd_close_search), tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = replaceQuery,
                onValueChange = onReplaceChange,
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                cursorBrush = SolidColor(p.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(p.inputBg)
                            .border(1.dp, p.inputBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (replaceQuery.isEmpty()) {
                            Text("Substituir por...", color = p.textMuted, fontSize = 12.sp, fontFamily = InterFontFamily)
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).testTag("replace_input")
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Substituir",
                color = p.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = InterFontFamily,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onReplace)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Text(
                text = "Tudo",
                color = p.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = InterFontFamily,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onReplaceAll)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = p.border)
    }
}

@Composable
fun WelcomeEmptyEditor(
    onNewFile: () -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onRunPreview: () -> Unit,
    onOpenTerminal: () -> Unit
) {
    val p = IdeTheme.palette
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.editorBg)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Code,
                contentDescription = null,
                tint = p.accent.copy(alpha = 0.7f),
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = "CodeMobile",
                color = p.textPrimary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp
            )
            Text(
                text = "Abra um arquivo no Explorador ou inicie rapidamente",
                color = p.textSecondary,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onNewFile,
                colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                modifier = Modifier.fillMaxWidth(0.75f).testTag("welcome_new_file")
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Novo Arquivo", fontFamily = InterFontFamily)
            }
            OutlinedButton(
                onClick = onOpenExplorer,
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Text("Abrir Explorador", color = p.textPrimary, fontFamily = InterFontFamily)
            }
            OutlinedButton(
                onClick = onOpenCommandPalette,
                modifier = Modifier.fillMaxWidth(0.75f)
            ) {
                Icon(Icons.Filled.Search, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Paleta de Comandos", color = p.textPrimary, fontFamily = InterFontFamily)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Executar Preview",
                    color = p.success,
                    fontSize = 12.5.sp,
                    fontFamily = InterFontFamily,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onRunPreview)
                        .padding(8.dp)
                )
                Text(
                    text = "Abrir Terminal",
                    color = p.info,
                    fontSize = 12.5.sp,
                    fontFamily = InterFontFamily,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onOpenTerminal)
                        .padding(8.dp)
                )
            }
        }
    }
}

private fun applySmartEditing(
    previous: TextFieldValue,
    incoming: TextFieldValue,
    autoClose: Boolean
): TextFieldValue {
    if (!autoClose) return incoming
    val prevText = previous.text
    val nextText = incoming.text
    if (nextText.length != prevText.length + 1) return incoming
    val pos = incoming.selection.start
    if (pos <= 0 || pos > nextText.length) return incoming

    val inserted = nextText[pos - 1]
    // Auto-indent on Enter
    if (inserted == '\n') {
        val beforeNewline = nextText.substring(0, pos - 1)
        val lineStart = beforeNewline.lastIndexOf('\n') + 1
        val currentLine = beforeNewline.substring(lineStart)
        val indent = currentLine.takeWhile { it == ' ' || it == '\t' }
        val prevChar = beforeNewline.trimEnd().lastOrNull()
        val extraIndent = if (prevChar == '{' || prevChar == '(' || prevChar == '[') "  " else ""
        val insertion = indent + extraIndent
        if (insertion.isNotEmpty()) {
            val updated = nextText.substring(0, pos) + insertion + nextText.substring(pos)
            return TextFieldValue(updated, TextRange(pos + insertion.length))
        }
        return incoming
    }

    // Auto-close brackets and quotes
    val pair = when (inserted) {
        '(' -> ')'
        '{' -> '}'
        '[' -> ']'
        '"' -> '"'
        '\'' -> '\''
        else -> null
    } ?: return incoming

    // Skip closing if next char is already the same quote/bracket
    val nextChar = if (pos < nextText.length) nextText[pos] else null
    if ((inserted == '"' || inserted == '\'') && nextChar == inserted) {
        return incoming
    }

    val updated = nextText.substring(0, pos) + pair + nextText.substring(pos)
    return TextFieldValue(updated, TextRange(pos))
}
