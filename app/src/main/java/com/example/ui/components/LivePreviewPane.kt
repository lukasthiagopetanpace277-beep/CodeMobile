package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.editor.HtmlPreviewParser
import com.example.editor.PreviewBlock
import com.example.editor.PreviewStyleTokens
import com.example.editor.SyntaxHighlighter
import com.example.model.CodeLanguage
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@Composable
fun LivePreviewPane(
    title: String,
    htmlBundle: String,
    onConsoleMessage: (String, Boolean) -> Unit,
    onOpenConsole: () -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val context = LocalContext.current
    var showSource by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val parsed = remember(htmlBundle, refreshTick) { HtmlPreviewParser.parse(htmlBundle) }

    LaunchedEffect(parsed) {
        onConsoleMessage(
            "Preview renderizado: ${parsed.blocks.size} bloco(s), ${parsed.inlineStyleCount} CSS, ${parsed.inlineScriptCount} JS.",
            false
        )
        parsed.scriptConsoleMessages.forEach { msg ->
            onConsoleMessage("console.log → $msg", false)
        }
    }

    val canvasBg = parsed.styleTokens.background ?: p.editorBg
    val fgColor = parsed.styleTokens.textColor ?: p.textPrimary
    val mutedColor = parsed.styleTokens.mutedTextColor ?: p.textSecondary
    val accentColor = parsed.styleTokens.accentColor ?: p.accent
    val cardBg = parsed.styleTokens.cardBackground ?: p.sidebarBg
    val cardBorder = parsed.styleTokens.borderColor ?: p.border

    Column(modifier = modifier.fillMaxSize().background(p.editorBg)) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(p.sidebarBg)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Public, null, tint = p.success, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (parsed.title.isNotBlank()) parsed.title else title,
                color = p.textPrimary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { showSource = !showSource },
                modifier = Modifier.testTag("preview_toggle_source")
            ) {
                Icon(
                    imageVector = if (showSource) Icons.Filled.Visibility else Icons.Filled.Code,
                    contentDescription = if (showSource) "Ver Visual" else "Ver HTML Combinado",
                    tint = if (showSource) p.accent else p.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = {
                    openInExternalBrowser(context, title, htmlBundle, onConsoleMessage)
                },
                modifier = Modifier.testTag("preview_external_browser")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Abrir no navegador externo",
                    tint = p.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onOpenConsole) {
                Icon(Icons.Filled.Terminal, "Ver Console", tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    refreshTick++
                    onRefresh()
                },
                modifier = Modifier.testTag("preview_refresh_button")
            ) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.cd_refresh), tint = p.textPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("preview_close_button")
            ) {
                Icon(Icons.Filled.Close, stringResource(R.string.cd_close_panel), tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = p.border)

        if (showSource) {
            val highlighted = remember(htmlBundle, p) {
                SyntaxHighlighter.highlight(htmlBundle, CodeLanguage.HTML, p)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(p.editorBg)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = highlighted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(canvasBg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Honest engine status chip
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.sidebarBg.copy(alpha = 0.85f))
                        .border(1.dp, cardBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$title • ${parsed.inlineStyleCount} CSS • ${parsed.inlineScriptCount} JS",
                        color = mutedColor,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp
                    )
                }

                if (parsed.blocks.isEmpty()) {
                    Text(
                        text = "Nenhum conteúdo HTML visível encontrado em $title.",
                        color = mutedColor,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp
                    )
                } else {
                    parsed.blocks.forEach { block ->
                        RenderPreviewBlock(
                            block = block,
                            fgColor = fgColor,
                            mutedColor = mutedColor,
                            accentColor = accentColor,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            tokens = parsed.styleTokens,
                            onInteraction = { msg -> onConsoleMessage(msg, false) }
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RenderPreviewBlock(
    block: PreviewBlock,
    fgColor: Color,
    mutedColor: Color,
    accentColor: Color,
    cardBg: Color,
    cardBorder: Color,
    tokens: PreviewStyleTokens,
    onInteraction: (String) -> Unit
) {
    val p = IdeTheme.palette
    when (block) {
        is PreviewBlock.Badge -> {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = block.text,
                    color = accentColor,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
        is PreviewBlock.Heading -> {
            Text(
                text = block.text,
                color = fgColor,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = when (block.level) {
                    1 -> 26.sp
                    2 -> 20.sp
                    3 -> 17.sp
                    else -> 15.sp
                },
                lineHeight = when (block.level) {
                    1 -> 32.sp
                    2 -> 26.sp
                    else -> 22.sp
                }
            )
        }
        is PreviewBlock.Paragraph -> {
            Text(
                text = block.text,
                color = mutedColor,
                fontFamily = InterFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp
            )
        }
        is PreviewBlock.ListItem -> {
            Row(verticalAlignment = Alignment.Top) {
                Text("•", color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                Text(
                    text = block.text,
                    color = fgColor,
                    fontFamily = InterFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                )
            }
        }
        is PreviewBlock.CodeBlock -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.sidebarBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = block.code,
                    color = p.syntax.string,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp
                )
            }
        }
        is PreviewBlock.DisplayValue -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!block.label.isNullOrBlank()) {
                    Text(
                        text = block.label,
                        color = mutedColor,
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp
                    )
                }
                Text(
                    text = block.value,
                    color = if (block.isAccent) p.syntax.type else p.syntax.function,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (block.isAccent) 44.sp else 28.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        is PreviewBlock.ButtonRow -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            ) {
                block.labels.forEach { (label, isPrimary) ->
                    if (isPrimary) {
                        Button(
                            onClick = { onInteraction("[Preview] Clique em botão: \"$label\"") },
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(label, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onInteraction("[Preview] Clique em botão: \"$label\"") },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(label, color = fgColor, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        is PreviewBlock.InputField -> {
            var input by remember { mutableStateOf("") }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(block.placeholder, color = mutedColor) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = fgColor,
                    unfocusedTextColor = fgColor,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = cardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        is PreviewBlock.Link -> {
            Text(
                text = block.text,
                color = accentColor,
                fontFamily = InterFontFamily,
                fontSize = 13.5.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { onInteraction("[Preview] Link: ${block.href}") }
                    .padding(vertical = 4.dp)
            )
        }
        is PreviewBlock.Card -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                block.children.forEach { child ->
                    RenderPreviewBlock(
                        block = child,
                        fgColor = fgColor,
                        mutedColor = mutedColor,
                        accentColor = accentColor,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        tokens = tokens,
                        onInteraction = onInteraction
                    )
                }
            }
        }
        PreviewBlock.Divider -> HorizontalDivider(color = cardBorder)
    }
}

private fun openInExternalBrowser(
    context: android.content.Context,
    title: String,
    htmlBundle: String,
    onConsoleMessage: (String, Boolean) -> Unit
) {
    runCatching {
        val dir = File(context.cacheDir, "preview").apply { mkdirs() }
        val safeName = title.substringAfterLast('/').ifBlank { "index.html" }
        val outFile = File(dir, safeName)
        outFile.writeText(htmlBundle, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/html")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Abrir HTML no navegador")
        context.startActivity(chooser)
        onConsoleMessage("[Preview] Aberto no navegador externo: $safeName", false)
    }.onFailure { err ->
        onConsoleMessage("Não foi possível abrir navegador externo: ${err.message}", true)
    }
}
