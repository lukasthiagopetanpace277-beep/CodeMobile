package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CodeLanguage
import com.example.model.CommandAction
import com.example.model.DiffLine
import com.example.model.DiffLineType
import com.example.model.FileNode
import com.example.model.IdeDialog
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CommandPaletteOverlay(
    query: String,
    commands: List<CommandAction>,
    files: List<FileNode>,
    onQueryChange: (String) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = IdeTheme.palette
    val isCommandMode = query.startsWith(">")
    val filter = (if (isCommandMode) query.drop(1) else query).trim()

    val filteredCommands = remember(filter, commands) {
        if (filter.isEmpty()) commands
        else commands.filter {
            it.title.contains(filter, ignoreCase = true) ||
                it.category.contains(filter, ignoreCase = true)
        }
    }
    val filteredFiles = remember(filter, files) {
        val fileNodes = files.filter { !it.isDirectory }
        if (filter.isEmpty()) fileNodes
        else fileNodes.filter { it.relativePath.contains(filter, ignoreCase = true) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .padding(top = 56.dp, start = 16.dp, end = 16.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(p.commandPaletteBg)
                .border(1.dp, p.border, RoundedCornerShape(10.dp))
                .clickable(enabled = false) {}
                .testTag("command_palette_modal")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isCommandMode) Icons.Filled.Terminal else Icons.Filled.Code,
                    contentDescription = null,
                    tint = p.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = p.textPrimary, fontFamily = InterFontFamily, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(p.accent),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (query.isEmpty()) {
                                Text(
                                    "Digite um arquivo ou '>' para comandos...",
                                    color = p.textMuted,
                                    fontSize = 13.sp,
                                    fontFamily = InterFontFamily
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("command_palette_input")
                )
            }
            HorizontalDivider(color = p.border)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
            ) {
                if (isCommandMode) {
                    items(filteredCommands, key = { it.id }) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExecuteCommand(cmd.id) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${cmd.category}: ",
                                color = p.textMuted,
                                fontSize = 12.5.sp,
                                fontFamily = InterFontFamily
                            )
                            Text(
                                text = cmd.title,
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontFamily = InterFontFamily,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (cmd.shortcut.isNotEmpty()) {
                                Text(
                                    text = cmd.shortcut,
                                    color = p.textMuted,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(p.inputBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                } else {
                    items(filteredFiles, key = { it.relativePath }) { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenFile(node.relativePath) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LanguageBadge(language = CodeLanguage.fromFileName(node.name))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = node.name,
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = node.relativePath,
                                color = p.textMuted,
                                fontSize = 11.5.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IdeDialogHost(
    dialog: IdeDialog,
    currentLanguage: CodeLanguage?,
    totalLines: Int,
    onDismiss: () -> Unit,
    onCreateEntry: (String, Boolean, String) -> Unit,
    onRenameEntry: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onGoToLine: (Int) -> Unit,
    onSelectLanguage: (CodeLanguage) -> Unit,
    onCommitSnapshot: (String) -> Unit
) {
    val p = IdeTheme.palette

    when (dialog) {
        is IdeDialog.CreateEntry -> {
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = {
                    Text(
                        if (dialog.isDirectory) "Nova Pasta" else "Novo Arquivo",
                        color = p.textPrimary,
                        fontFamily = InterFontFamily
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dialog.parentPath.isNotEmpty()) {
                            Text("Em: /${dialog.parentPath}", color = p.textSecondary, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = { Text(if (dialog.isDirectory) "ex: components" else "ex: script.js", color = p.textMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = p.textPrimary,
                                unfocusedTextColor = p.textPrimary,
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.border
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("create_entry_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onCreateEntry(name, dialog.isDirectory, dialog.parentPath)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                    ) { Text("Criar", fontFamily = InterFontFamily) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = p.textSecondary) }
                }
            )
        }

        is IdeDialog.RenameEntry -> {
            var name by remember { mutableStateOf(dialog.currentName) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("Renomear", color = p.textPrimary, fontFamily = InterFontFamily) },
                text = {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onRenameEntry(dialog.relativePath, name)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                    ) { Text("Renomear", fontFamily = InterFontFamily) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = p.textSecondary) }
                }
            )
        }

        is IdeDialog.ConfirmDelete -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("Excluir item?", color = p.textPrimary, fontFamily = InterFontFamily) },
                text = {
                    Text(
                        "Tem certeza que deseja excluir '${dialog.name}'${if (dialog.isDirectory) " e todo o seu conteúdo" else ""}?",
                        color = p.textSecondary,
                        fontFamily = InterFontFamily
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteEntry(dialog.relativePath)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.error, contentColor = p.onAccent)
                    ) { Text("Excluir", fontFamily = InterFontFamily) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = p.textSecondary) }
                }
            )
        }

        IdeDialog.GoToLine -> {
            var lineText by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("Ir para Linha", color = p.textPrimary, fontFamily = InterFontFamily) },
                text = {
                    OutlinedTextField(
                        value = lineText,
                        onValueChange = { lineText = it.filter { ch -> ch.isDigit() } },
                        placeholder = { Text("1 a $totalLines", color = p.textMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val num = lineText.toIntOrNull()
                            if (num != null) {
                                onGoToLine(num)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                    ) { Text("Ir", fontFamily = InterFontFamily) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = p.textSecondary) }
                }
            )
        }

        IdeDialog.LanguagePicker -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("Selecionar Linguagem", color = p.textPrimary, fontFamily = InterFontFamily) },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(CodeLanguage.entries) { lang ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (lang == currentLanguage) p.listSelected else Color.Transparent)
                                    .clickable { onSelectLanguage(lang) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LanguageBadge(lang)
                                Spacer(Modifier.width(8.dp))
                                Text(lang.displayName, color = p.textPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                if (lang == currentLanguage) {
                                    Icon(Icons.Filled.Check, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Fechar", color = p.textSecondary) }
                }
            )
        }

        IdeDialog.CommitDialog -> {
            var message by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("Salvar Ponto de Controle", color = p.textPrimary, fontFamily = InterFontFamily) },
                text = {
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        placeholder = { Text("Mensagem do commit local...", color = p.textMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary,
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onCommitSnapshot(message)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                    ) { Text("Commit", fontFamily = InterFontFamily) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancelar", color = p.textSecondary) }
                }
            )
        }

        is IdeDialog.DiffViewer -> {
            DiffViewerDialog(
                relativePath = dialog.relativePath,
                lines = dialog.lines,
                onDismiss = onDismiss
            )
        }

        IdeDialog.AboutDialog -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = p.commandPaletteBg,
                title = { Text("CodeMobile", color = p.textPrimary, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Editor de código para Android inspirado no VS Code.\n\n" +
                            "Inclui explorador real de arquivos, destaque de sintaxe para mais de 12 linguagens, " +
                            "pesquisa global, histórico local com Diff, terminal integrado, paleta de comandos e pré-visualização HTML ao vivo.",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontFamily = InterFontFamily
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                    ) { Text("Fechar") }
                }
            )
        }
    }
}

@Composable
private fun DiffViewerDialog(
    relativePath: String,
    lines: List<DiffLine>,
    onDismiss: () -> Unit
) {
    val p = IdeTheme.palette
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(p.editorBg)
                .border(1.dp, p.border, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.sidebarBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Diff: $relativePath",
                    color = p.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Fechar",
                    color = p.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            HorizontalDivider(color = p.border)
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                items(lines) { line ->
                    val bg = when (line.type) {
                        DiffLineType.ADDED -> p.diffAddedBg
                        DiffLineType.REMOVED -> p.diffRemovedBg
                        DiffLineType.CONTEXT -> Color.Transparent
                    }
                    val prefix = when (line.type) {
                        DiffLineType.ADDED -> "+"
                        DiffLineType.REMOVED -> "-"
                        DiffLineType.CONTEXT -> " "
                    }
                    val fg = when (line.type) {
                        DiffLineType.ADDED -> p.diffAddedFg
                        DiffLineType.REMOVED -> p.diffRemovedFg
                        DiffLineType.CONTEXT -> p.textPrimary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg)
                            .padding(horizontal = 10.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = line.oldLineNumber?.toString()?.padStart(3) ?: "   ",
                            color = p.textMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = line.newLineNumber?.toString()?.padStart(3) ?: "   ",
                            color = p.textMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$prefix ${line.text}",
                            color = fg,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }
    }
}
