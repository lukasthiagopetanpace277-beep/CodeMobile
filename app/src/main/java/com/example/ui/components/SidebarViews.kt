package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActivityView
import com.example.model.CodeLanguage
import com.example.model.EditorSettings
import com.example.model.FileNode
import com.example.model.GitChange
import com.example.model.GitCommit
import com.example.model.GitFileStatus
import com.example.model.SearchMatch
import com.example.ui.theme.EditorThemeId
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IdeSidebar(
    activeActivity: ActivityView,
    workspaceName: String,
    files: List<FileNode>,
    activeTabPath: String?,
    searchQuery: String,
    searchCaseSensitive: Boolean,
    searchResults: List<SearchMatch>,
    gitChanges: List<GitChange>,
    gitCommits: List<GitCommit>,
    settings: EditorSettings,
    showCloseButton: Boolean,
    onCloseSidebar: () -> Unit,
    onOpenFile: (String, Int?) -> Unit,
    onToggleFolder: (String) -> Unit,
    onNewFile: (String) -> Unit,
    onNewFolder: (String) -> Unit,
    onImportFile: () -> Unit,
    onRenameEntry: (FileNode) -> Unit,
    onDeleteEntry: (FileNode) -> Unit,
    onDuplicateFile: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearchCase: () -> Unit,
    onRefreshGit: () -> Unit,
    onOpenCommitDialog: () -> Unit,
    onOpenDiff: (String) -> Unit,
    onDiscardChanges: (String) -> Unit,
    onRunPreview: () -> Unit,
    onFormatCode: () -> Unit,
    onUpdateSettings: (EditorSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette

    Row(modifier = modifier.fillMaxHeight().background(p.sidebarBg)) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Sidebar header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeActivity.title,
                    color = p.textSecondary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeActivity == ActivityView.EXPLORER) {
                    IconButton(onClick = { onNewFile("") }, modifier = Modifier.testTag("sidebar_new_file")) {
                        Icon(Icons.Filled.NoteAdd, stringResource(R.string.cd_new_file), tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onNewFolder("") }, modifier = Modifier.testTag("sidebar_new_folder")) {
                        Icon(Icons.Filled.CreateNewFolder, stringResource(R.string.cd_new_folder), tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onImportFile, modifier = Modifier.testTag("sidebar_import_file")) {
                        Icon(Icons.Filled.FileUpload, stringResource(R.string.cd_import_file), tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                if (showCloseButton) {
                    IconButton(onClick = onCloseSidebar) {
                        Icon(Icons.Filled.Close, stringResource(R.string.cd_close_panel), tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = p.border)

            when (activeActivity) {
                ActivityView.EXPLORER -> ExplorerContent(
                    workspaceName = workspaceName,
                    files = files,
                    activeTabPath = activeTabPath,
                    onOpenFile = { onOpenFile(it, null) },
                    onToggleFolder = onToggleFolder,
                    onNewFileIn = onNewFile,
                    onNewFolderIn = onNewFolder,
                    onRename = onRenameEntry,
                    onDelete = onDeleteEntry,
                    onDuplicate = onDuplicateFile
                )
                ActivityView.SEARCH -> GlobalSearchContent(
                    query = searchQuery,
                    caseSensitive = searchCaseSensitive,
                    results = searchResults,
                    onQueryChange = onSearchQueryChange,
                    onToggleCase = onToggleSearchCase,
                    onOpenMatch = { path, line -> onOpenFile(path, line) }
                )
                ActivityView.SOURCE_CONTROL -> SourceControlContent(
                    changes = gitChanges,
                    commits = gitCommits,
                    onRefresh = onRefreshGit,
                    onCommit = onOpenCommitDialog,
                    onOpenDiff = onOpenDiff,
                    onDiscard = onDiscardChanges
                )
                ActivityView.RUN_PREVIEW -> RunPreviewSidebar(
                    onRunPreview = onRunPreview,
                    onFormatCode = onFormatCode,
                    onOpenIndexHtml = { onOpenFile("index.html", null) }
                )
                ActivityView.SETTINGS -> SettingsSidebarContent(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }
        VerticalDivider(thickness = 1.dp, color = p.border)
    }
}

@Composable
private fun ExplorerContent(
    workspaceName: String,
    files: List<FileNode>,
    activeTabPath: String?,
    onOpenFile: (String) -> Unit,
    onToggleFolder: (String) -> Unit,
    onNewFileIn: (String) -> Unit,
    onNewFolderIn: (String) -> Unit,
    onRename: (FileNode) -> Unit,
    onDelete: (FileNode) -> Unit,
    onDuplicate: (String) -> Unit
) {
    val p = IdeTheme.palette
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(p.titleBarBg)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = workspaceName.uppercase(Locale.getDefault()),
                color = p.textPrimary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.4.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (files.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Pasta vazia. Crie um arquivo acima.",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    fontFamily = InterFontFamily
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(files, key = { it.relativePath }) { node ->
                    FileTreeRow(
                        node = node,
                        isSelected = !node.isDirectory && node.relativePath == activeTabPath,
                        onClick = {
                            if (node.isDirectory) onToggleFolder(node.relativePath) else onOpenFile(node.relativePath)
                        },
                        onNewFileIn = { onNewFileIn(node.relativePath) },
                        onNewFolderIn = { onNewFolderIn(node.relativePath) },
                        onRename = { onRename(node) },
                        onDelete = { onDelete(node) },
                        onDuplicate = { onDuplicate(node.relativePath) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FileTreeRow(
    node: FileNode,
    isSelected: Boolean,
    onClick: () -> Unit,
    onNewFileIn: () -> Unit,
    onNewFolderIn: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit
) {
    val p = IdeTheme.palette
    var menuOpen by remember { mutableStateOf(false) }
    val statusColor = when (node.gitStatus) {
        GitFileStatus.MODIFIED -> p.warning
        GitFileStatus.ADDED -> p.success
        GitFileStatus.DELETED -> p.error
        null -> if (isSelected) p.textPrimary else p.textSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .background(if (isSelected) p.listSelected else p.sidebarBg)
            .clickable(onClick = onClick)
            .padding(start = (8 + node.depth * 14).dp, end = 2.dp)
            .testTag("tree_item_${node.name}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (node.isExpanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_folder_toggle),
                tint = p.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = if (node.isExpanded) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                contentDescription = null,
                tint = p.info,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Spacer(Modifier.width(12.dp))
            LanguageBadge(language = CodeLanguage.fromFileName(node.name))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = node.name,
            color = statusColor,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (node.gitStatus != null) {
            Text(
                text = node.gitStatus.badge,
                color = statusColor,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreHoriz,
                    contentDescription = stringResource(R.string.cd_file_actions),
                    tint = p.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.background(p.commandPaletteBg)
            ) {
                if (node.isDirectory) {
                    DropdownMenuItem(
                        text = { Text("Novo arquivo aqui", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.NoteAdd, null, tint = p.textSecondary) },
                        onClick = { menuOpen = false; onNewFileIn() }
                    )
                    DropdownMenuItem(
                        text = { Text("Nova pasta aqui", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null, tint = p.textSecondary) },
                        onClick = { menuOpen = false; onNewFolderIn() }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Duplicar", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.FileCopy, null, tint = p.textSecondary) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Renomear", color = p.textPrimary, fontFamily = InterFontFamily) },
                    leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null, tint = p.textSecondary) },
                    onClick = { menuOpen = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Excluir", color = p.error, fontFamily = InterFontFamily) },
                    leadingIcon = { Icon(Icons.Filled.Delete, null, tint = p.error) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun GlobalSearchContent(
    query: String,
    caseSensitive: Boolean,
    results: List<SearchMatch>,
    onQueryChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onOpenMatch: (String, Int) -> Unit
) {
    val p = IdeTheme.palette
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                cursorBrush = SolidColor(p.accent),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.inputBg)
                            .border(1.dp, p.inputBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text("Buscar em todos os arquivos...", color = p.textMuted, fontSize = 12.sp, fontFamily = InterFontFamily)
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).testTag("global_search_input")
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (caseSensitive) p.accentContainer else p.inputBg)
                    .clickable(onClick = onToggleCase),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Aa",
                    color = if (caseSensitive) p.accent else p.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (query.isEmpty()) "Digite um termo para buscar no workspace."
            else "${results.size} resultado(s) encontrado(s)",
            color = p.textMuted,
            fontSize = 11.5.sp,
            fontFamily = InterFontFamily
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(results, key = { "${it.relativePath}:${it.line}:${it.column}" }) { match ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(p.titleBarBg)
                        .clickable { onOpenMatch(match.relativePath, match.line) }
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = match.relativePath,
                            color = p.info,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = InterFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":${match.line}",
                            color = p.textMuted,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = match.linePreview,
                        color = p.textSecondary,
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

@Composable
private fun SourceControlContent(
    changes: List<GitChange>,
    commits: List<GitCommit>,
    onRefresh: () -> Unit,
    onCommit: () -> Unit,
    onOpenDiff: (String) -> Unit,
    onDiscard: (String) -> Unit
) {
    val p = IdeTheme.palette
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Alterações Locais (${changes.size})",
                color = p.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = InterFontFamily
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.cd_refresh), tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        Button(
            onClick = onCommit,
            enabled = changes.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
            modifier = Modifier.fillMaxWidth().testTag("scm_commit_button")
        ) {
            Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Salvar Ponto de Controle", fontFamily = InterFontFamily, fontSize = 12.5.sp)
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (changes.isEmpty()) {
                item {
                    Text(
                        text = "Nenhuma alteração pendente desde o último ponto de controle.",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        fontFamily = InterFontFamily,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(changes, key = { it.relativePath }) { change ->
                    val badgeColor = when (change.status) {
                        GitFileStatus.MODIFIED -> p.warning
                        GitFileStatus.ADDED -> p.success
                        GitFileStatus.DELETED -> p.error
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.titleBarBg)
                            .clickable { onOpenDiff(change.relativePath) }
                            .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Difference, null, tint = badgeColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = change.relativePath.substringAfterLast('/'),
                                color = p.textPrimary,
                                fontSize = 12.5.sp,
                                fontFamily = InterFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "+${change.addedLines}  -${change.removedLines}",
                                color = p.textMuted,
                                fontSize = 10.5.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        Text(
                            text = change.status.badge,
                            color = badgeColor,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        IconButton(onClick = { onDiscard(change.relativePath) }) {
                            Icon(Icons.Filled.Undo, stringResource(R.string.cd_discard_changes), tint = p.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (commits.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, null, tint = p.textSecondary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "HISTÓRICO LOCAL",
                            color = p.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = InterFontFamily
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
                items(commits, key = { it.id }) { commit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.titleBarBg)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = commit.message,
                            color = p.textPrimary,
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${commit.id} • ${commit.filesCount} arq. • ${fmt.format(Date(commit.timestampMillis))}",
                            color = p.textMuted,
                            fontSize = 10.5.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RunPreviewSidebar(
    onRunPreview: () -> Unit,
    onFormatCode: () -> Unit,
    onOpenIndexHtml: () -> Unit
) {
    val p = IdeTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Pré-visualização Web ao Vivo",
            color = p.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily
        )
        Text(
            text = "Empacota automaticamente o arquivo HTML ativo com seus arquivos CSS e JS locais do workspace e captura logs do console na aba Saída.",
            color = p.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = InterFontFamily
        )
        Button(
            onClick = onRunPreview,
            colors = ButtonDefaults.buttonColors(containerColor = p.success, contentColor = p.activityBarBg),
            modifier = Modifier.fillMaxWidth().testTag("sidebar_run_preview")
        ) {
            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Executar Preview HTML", fontWeight = FontWeight.SemiBold, fontFamily = InterFontFamily)
        }
        HorizontalDivider(color = p.border)
        Text(
            text = "Ações Rápidas",
            color = p.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .background(p.titleBarBg)
                .clickable(onClick = onOpenIndexHtml)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Description, null, tint = p.info, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Abrir index.html", color = p.textPrimary, fontSize = 12.5.sp, fontFamily = InterFontFamily)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .background(p.titleBarBg)
                .clickable(onClick = onFormatCode)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.PlayArrow, null, tint = p.warning, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Formatar arquivo atual", color = p.textPrimary, fontSize = 12.5.sp, fontFamily = InterFontFamily)
        }
    }
}

@Composable
private fun SettingsSidebarContent(
    settings: EditorSettings,
    onUpdateSettings: (EditorSettings) -> Unit
) {
    val p = IdeTheme.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "TEMA DE CORES",
            color = p.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily
        )
        EditorThemeId.entries.forEach { theme ->
            val selected = settings.themeId == theme
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) p.listSelected else p.titleBarBg)
                    .clickable { onUpdateSettings(settings.copy(themeId = theme)) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("theme_${theme.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = theme.displayName,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontFamily = InterFontFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (selected) {
                    Icon(Icons.Filled.Check, null, tint = p.accent, modifier = Modifier.size(16.dp))
                }
            }
        }

        HorizontalDivider(color = p.border)
        Text(
            text = "FONTE: ${settings.fontSizeSp.toInt()} sp",
            color = p.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily
        )
        Slider(
            value = settings.fontSizeSp,
            onValueChange = { onUpdateSettings(settings.copy(fontSizeSp = it)) },
            valueRange = 10f..22f,
            steps = 11,
            colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Indentação", color = p.textPrimary, fontSize = 12.5.sp, fontFamily = InterFontFamily)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 4).forEach { size ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (settings.tabSize == size) p.accent else p.inputBg)
                            .clickable { onUpdateSettings(settings.copy(tabSize = size)) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$size esp.",
                            color = if (settings.tabSize == size) p.onAccent else p.textPrimary,
                            fontSize = 11.5.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
        }

        SettingSwitchRow("Quebra de linha", settings.wordWrap) {
            onUpdateSettings(settings.copy(wordWrap = it))
        }
        SettingSwitchRow("Números de linha", settings.showLineNumbers) {
            onUpdateSettings(settings.copy(showLineNumbers = it))
        }
        SettingSwitchRow("Minimapa de código", settings.showMinimap) {
            onUpdateSettings(settings.copy(showMinimap = it))
        }
        SettingSwitchRow("Salvamento automático", settings.autoSave) {
            onUpdateSettings(settings.copy(autoSave = it))
        }
        SettingSwitchRow("Fechar colchetes/aspas", settings.autoCloseBrackets) {
            onUpdateSettings(settings.copy(autoCloseBrackets = it))
        }
        SettingSwitchRow("Barra de símbolos", settings.showAccessoryBar) {
            onUpdateSettings(settings.copy(showAccessoryBar = it))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = IdeTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = p.textPrimary,
            fontSize = 12.5.sp,
            fontFamily = InterFontFamily,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent)
        )
    }
}
