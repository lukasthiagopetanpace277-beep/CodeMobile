package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActivityView
import com.example.model.CodeLanguage
import com.example.model.EditorTab
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun IdeTopTitleBar(
    workspaceName: String,
    activeTab: EditorTab?,
    isSidebarOpen: Boolean,
    onToggleSidebar: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onRunPreview: () -> Unit,
    onSaveFile: () -> Unit,
    onSaveAll: () -> Unit,
    onFormatCode: () -> Unit,
    onToggleFind: () -> Unit,
    onTogglePanel: () -> Unit,
    onToggleMarkdownPreview: () -> Unit,
    onExportFile: () -> Unit,
    onOpenAbout: () -> Unit,
    accountInitials: String? = null,
    onOpenAccount: () -> Unit = {}
) {
    val p = IdeTheme.palette
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().background(p.titleBarBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleSidebar,
                modifier = Modifier.testTag("toggle_sidebar_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.cd_toggle_sidebar),
                    tint = if (isSidebarOpen) p.accent else p.activityBarFg,
                    modifier = Modifier.size(22.dp)
                )
            }

            // VS Code style center Command Palette search pill
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.inputBg)
                    .clickable(onClick = onOpenCommandPalette)
                    .padding(horizontal = 10.dp)
                    .testTag("command_palette_trigger"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_command_palette),
                    tint = p.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = activeTab?.name ?: workspaceName,
                    color = p.textPrimary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (activeTab?.language == CodeLanguage.MARKDOWN) {
                IconButton(
                    onClick = onToggleMarkdownPreview,
                    modifier = Modifier.testTag("markdown_preview_button")
                ) {
                    Icon(
                        imageVector = if (activeTab.isMarkdownPreview) Icons.Filled.Code else Icons.Filled.Visibility,
                        contentDescription = "Alternar Pré-visualização Markdown",
                        tint = if (activeTab.isMarkdownPreview) p.accent else p.activityBarFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            IconButton(
                onClick = onRunPreview,
                modifier = Modifier.testTag("run_preview_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_run_preview),
                    tint = p.success,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = onOpenAccount,
                modifier = Modifier.testTag("top_account_button")
            ) {
                if (!accountInitials.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(p.accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = accountInitials,
                            color = p.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = "Entrar ou gerenciar conta",
                        tint = p.activityBarFg,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("more_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = p.activityBarFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(p.commandPaletteBg)
                ) {
                    DropdownMenuItem(
                        text = { Text("Salvar arquivo", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.Save, null, tint = p.textSecondary) },
                        onClick = { menuExpanded = false; onSaveFile() }
                    )
                    DropdownMenuItem(
                        text = { Text("Salvar todos", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.Save, null, tint = p.textSecondary) },
                        onClick = { menuExpanded = false; onSaveAll() }
                    )
                    DropdownMenuItem(
                        text = { Text("Formatar código", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.AutoFixHigh, null, tint = p.textSecondary) },
                        onClick = { menuExpanded = false; onFormatCode() }
                    )
                    DropdownMenuItem(
                        text = { Text("Localizar e substituir", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.Search, null, tint = p.textSecondary) },
                        onClick = { menuExpanded = false; onToggleFind() }
                    )
                    DropdownMenuItem(
                        text = { Text("Terminal / Painel", color = p.textPrimary, fontFamily = InterFontFamily) },
                        leadingIcon = { Icon(Icons.Filled.Terminal, null, tint = p.textSecondary) },
                        onClick = { menuExpanded = false; onTogglePanel() }
                    )
                    if (activeTab != null) {
                        DropdownMenuItem(
                            text = { Text("Exportar arquivo", color = p.textPrimary, fontFamily = InterFontFamily) },
                            leadingIcon = { Icon(Icons.Filled.FileDownload, null, tint = p.textSecondary) },
                            onClick = { menuExpanded = false; onExportFile() }
                        )
                    }
                    HorizontalDivider(color = p.border)
                    DropdownMenuItem(
                        text = { Text("Sobre o CodeMobile", color = p.textPrimary, fontFamily = InterFontFamily) },
                        onClick = { menuExpanded = false; onOpenAbout() }
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = p.border)
    }
}

@Composable
fun IdeActivityBar(
    activeActivity: ActivityView,
    isSidebarOpen: Boolean,
    gitChangeCount: Int,
    onSelectActivity: (ActivityView) -> Unit,
    onToggleTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette

    Row(modifier = modifier.fillMaxHeight().background(p.activityBarBg)) {
        Column(
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ActivityBarIcon(
                selected = isSidebarOpen && activeActivity == ActivityView.EXPLORER,
                activeIcon = Icons.Filled.FolderCopy,
                inactiveIcon = Icons.Outlined.FolderCopy,
                contentDescription = stringResource(R.string.cd_activity_explorer),
                testTag = "activity_explorer",
                onClick = { onSelectActivity(ActivityView.EXPLORER) }
            )
            ActivityBarIcon(
                selected = isSidebarOpen && activeActivity == ActivityView.SEARCH,
                activeIcon = Icons.Filled.Search,
                inactiveIcon = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.cd_activity_search),
                testTag = "activity_search",
                onClick = { onSelectActivity(ActivityView.SEARCH) }
            )
            ActivityBarIcon(
                selected = isSidebarOpen && activeActivity == ActivityView.SOURCE_CONTROL,
                activeIcon = Icons.Filled.AccountTree,
                inactiveIcon = Icons.Outlined.AccountTree,
                contentDescription = stringResource(R.string.cd_activity_scm),
                badgeCount = gitChangeCount,
                testTag = "activity_scm",
                onClick = { onSelectActivity(ActivityView.SOURCE_CONTROL) }
            )
            ActivityBarIcon(
                selected = isSidebarOpen && activeActivity == ActivityView.RUN_PREVIEW,
                activeIcon = Icons.Filled.PlayArrow,
                inactiveIcon = Icons.Outlined.PlayArrow,
                contentDescription = stringResource(R.string.cd_activity_run),
                testTag = "activity_run",
                onClick = { onSelectActivity(ActivityView.RUN_PREVIEW) }
            )

            Spacer(Modifier.weight(1f))

            ActivityBarIcon(
                selected = false,
                activeIcon = Icons.Filled.Terminal,
                inactiveIcon = Icons.Filled.Terminal,
                contentDescription = stringResource(R.string.cd_toggle_panel),
                testTag = "activity_terminal",
                onClick = onToggleTerminal
            )
            ActivityBarIcon(
                selected = isSidebarOpen && activeActivity == ActivityView.SETTINGS,
                activeIcon = Icons.Filled.Settings,
                inactiveIcon = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_activity_settings),
                testTag = "activity_settings",
                onClick = { onSelectActivity(ActivityView.SETTINGS) }
            )
        }
        VerticalDivider(thickness = 1.dp, color = p.border)
    }
}

@Composable
private fun ActivityBarIcon(
    selected: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    contentDescription: String,
    testTag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val p = IdeTheme.palette
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(2.5.dp)
                    .height(28.dp)
                    .background(p.activityBarIndicator)
            )
        }
        Icon(
            imageVector = if (selected) activeIcon else inactiveIcon,
            contentDescription = contentDescription,
            tint = if (selected) p.activityBarFg else p.activityBarInactive,
            modifier = Modifier.size(22.dp)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 7.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(p.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    color = p.onAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily
                )
            }
        }
    }
}

@Composable
fun IdeTabBar(
    tabs: List<EditorTab>,
    activeTabPath: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit
) {
    val p = IdeTheme.palette
    Column(modifier = Modifier.fillMaxWidth().background(p.tabBarBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isActive = tab.relativePath == activeTabPath
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .background(if (isActive) p.tabActiveBg else p.tabInactiveBg)
                        .clickable { onSelectTab(tab.relativePath) }
                        .testTag("tab_${tab.name}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.fillMaxHeight()) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(p.tabActiveBorder)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 12.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LanguageBadge(language = tab.language)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.name,
                                color = if (isActive) p.textPrimary else p.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1
                            )
                            if (tab.isDirty) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(p.textPrimary)
                                )
                            }
                            IconButton(
                                onClick = { onCloseTab(tab.relativePath) },
                                modifier = Modifier.testTag("close_tab_${tab.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_tab),
                                    tint = if (isActive) p.textSecondary else p.textMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = p.border)
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = p.border)
    }
}

@Composable
fun IdeBreadcrumbs(
    workspaceName: String,
    activeTab: EditorTab
) {
    val p = IdeTheme.palette
    val segments = remember(activeTab.relativePath) { activeTab.relativePath.split('/') }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(p.editorBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = workspaceName,
            color = p.textMuted,
            fontFamily = InterFontFamily,
            fontSize = 11.sp
        )
        segments.forEachIndexed { idx, segment ->
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = p.textMuted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = segment,
                color = if (idx == segments.lastIndex) p.textPrimary else p.textSecondary,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                fontWeight = if (idx == segments.lastIndex) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}

@Composable
fun IdeStatusBar(
    gitChangeCount: Int,
    errorCount: Int,
    warningCount: Int,
    cursorLine: Int,
    cursorColumn: Int,
    tabSize: Int,
    language: CodeLanguage?,
    statusMessage: String?,
    onClickGit: () -> Unit,
    onClickProblems: () -> Unit,
    onClickCursor: () -> Unit,
    onClickLanguage: () -> Unit,
    onToggleTabSize: () -> Unit
) {
    val p = IdeTheme.palette
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(p.statusBarBg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left branch / local snapshot badge
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(p.statusBarRemoteBg)
                    .clickable(onClick = onClickGit)
                    .padding(horizontal = 10.dp)
                    .testTag("status_git"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountTree,
                    contentDescription = "Controle de Código",
                    tint = p.statusBarRemoteFg,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (gitChangeCount > 0) "main ($gitChangeCount)" else "main",
                    color = p.statusBarRemoteFg,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Error / Warning indicator
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onClickProblems)
                    .padding(horizontal = 8.dp)
                    .testTag("status_problems"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Erros",
                    tint = if (errorCount > 0) p.error else p.statusBarFg.copy(alpha = 0.8f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = errorCount.toString(),
                    color = p.statusBarFg,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = "Avisos",
                    tint = if (warningCount > 0) p.warning else p.statusBarFg.copy(alpha = 0.8f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = warningCount.toString(),
                    color = p.statusBarFg,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage,
                    color = p.statusBarFg,
                    fontSize = 11.sp,
                    fontFamily = InterFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            // Right cursor / tab size / language
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onClickCursor)
                    .padding(horizontal = 7.dp)
                    .testTag("status_cursor"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ln $cursorLine, Col $cursorColumn",
                    color = p.statusBarFg,
                    fontSize = 11.sp,
                    fontFamily = InterFontFamily
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onToggleTabSize)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Esp: $tabSize",
                    color = p.statusBarFg,
                    fontSize = 11.sp,
                    fontFamily = InterFontFamily
                )
            }

            if (language != null) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable(onClick = onClickLanguage)
                        .padding(horizontal = 8.dp)
                        .testTag("status_language"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = language.displayName,
                        color = p.statusBarFg,
                        fontSize = 11.sp,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun LanguageBadge(language: CodeLanguage, modifier: Modifier = Modifier) {
    Text(
        text = language.badge,
        color = language.badgeColor,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        modifier = modifier.width(20.dp)
    )
}
