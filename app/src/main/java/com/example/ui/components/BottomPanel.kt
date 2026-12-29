package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BottomPanelTab
import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.TerminalLine
import com.example.model.TerminalLineType
import com.example.terminal.RemoteTerminalUiState
import com.example.terminal.TerminalMode
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun IdeBottomPanel(
    activeTab: BottomPanelTab,
    diagnostics: List<Diagnostic>,
    outputLogs: List<TerminalLine>,
    terminalLines: List<TerminalLine>,
    terminalCwd: String,
    remoteTerminalState: RemoteTerminalUiState,
    onSelectTab: (BottomPanelTab) -> Unit,
    onClosePanel: () -> Unit,
    onClearOutput: () -> Unit,
    onExecuteCommand: (String) -> Unit,
    onJumpToDiagnostic: (Diagnostic) -> Unit,
    onDragResize: (Float) -> Unit,
    onSetTerminalMode: (TerminalMode) -> Unit,
    onSetQemuMode: (Boolean) -> Unit,
    onStopQemu: () -> Unit,
    onConnectRemote: () -> Unit,
    onDisconnectRemote: () -> Unit,
    onOpenRemoteConfig: () -> Unit,
    onNewRemoteSession: () -> Unit,
    onSelectRemoteSession: (String) -> Unit,
    onCloseRemoteSession: (String) -> Unit,
    onSendRemoteInput: (String, String) -> Unit,
    onResizeRemoteSession: (String, Int, Int) -> Unit,
    onClearRemoteTerminal: () -> Unit,
    onSyncRemoteWorkspace: () -> Unit,
    onFallbackRemoteToNative: () -> Unit,
    onSignInRemote: () -> Unit = onOpenRemoteConfig,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(p.panelBg)
    ) {
        // Drag resize handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        onDragResize(-dragAmount / 1800f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            HorizontalDivider(thickness = 1.dp, color = p.border)
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(p.border)
            )
        }

        // Panel tabs header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomPanelTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val label = if (tab == BottomPanelTab.PROBLEMS && diagnostics.isNotEmpty()) {
                    "${tab.title} (${diagnostics.size})"
                } else tab.title

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 10.dp)
                        .testTag("panel_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) p.textPrimary else p.textSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(p.accent)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (activeTab == BottomPanelTab.OUTPUT || activeTab == BottomPanelTab.TERMINAL) {
                IconButton(
                    onClick = {
                        when {
                            activeTab == BottomPanelTab.OUTPUT -> onClearOutput()
                            remoteTerminalState.mode == TerminalMode.REMOTE_LINUX -> onClearRemoteTerminal()
                            else -> onExecuteCommand("clear")
                        }
                    }
                ) {
                    Icon(
                        Icons.Filled.DeleteSweep,
                        stringResource(R.string.cd_clear_output),
                        tint = p.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onClosePanel) {
                Icon(
                    Icons.Filled.Close,
                    stringResource(R.string.cd_close_panel),
                    tint = p.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = p.border)

        when (activeTab) {
            BottomPanelTab.PROBLEMS -> ProblemsView(diagnostics, onJumpToDiagnostic, Modifier.weight(1f))
            BottomPanelTab.OUTPUT -> LogsView(outputLogs, "Nenhuma saída registrada ainda.", Modifier.weight(1f))
            BottomPanelTab.TERMINAL -> Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(p.titleBarBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TerminalMode.entries.forEach { mode ->
                        val selected = remoteTerminalState.mode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) p.accentContainer else p.inputBg)
                                .clickable { onSetTerminalMode(mode) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("terminal_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) p.accent else p.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = InterFontFamily
                            )
                        }
                    }
                    if (remoteTerminalState.mode == TerminalMode.REMOTE_LINUX) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (remoteTerminalState.useQemuGuest) p.accentContainer else p.inputBg)
                                .clickable { onSetQemuMode(!remoteTerminalState.useQemuGuest) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (remoteTerminalState.useQemuGuest) "Ubuntu VM ativa" else "Ubuntu VM",
                                color = if (remoteTerminalState.useQemuGuest) p.accent else p.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = InterFontFamily
                            )
                        }
                        Box(
                            modifier = Modifier.clickable(onClick = onStopQemu).padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Desligar VM", color = p.textSecondary, fontSize = 10.sp, fontFamily = InterFontFamily)
                        }
                    }
                }
                HorizontalDivider(color = p.border)

                if (remoteTerminalState.mode == TerminalMode.REMOTE_LINUX) {
                    RemoteTerminalView(
                        config = remoteTerminalState.config,
                        connectionState = remoteTerminalState.connectionState,
                        connectionError = remoteTerminalState.connectionError,
                        sessions = remoteTerminalState.sessions,
                        activeSessionId = remoteTerminalState.activeSessionId,
                        isSyncingFiles = remoteTerminalState.isSyncingFiles,
                        onConnect = onConnectRemote,
                        onDisconnect = onDisconnectRemote,
                        onOpenConfig = onOpenRemoteConfig,
                        onNewSession = onNewRemoteSession,
                        onSelectSession = onSelectRemoteSession,
                        onCloseSession = onCloseRemoteSession,
                        onSendInput = onSendRemoteInput,
                        onResize = onResizeRemoteSession,
                        onSyncWorkspace = onSyncRemoteWorkspace,
                        onFallbackToNative = onFallbackRemoteToNative,
                        onSignIn = onSignInRemote,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TerminalView(terminalLines, terminalCwd, onExecuteCommand, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ProblemsView(
    diagnostics: List<Diagnostic>,
    onJump: (Diagnostic) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    if (diagnostics.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Nenhum problema detectado nos arquivos abertos.",
                color = p.textMuted,
                fontSize = 12.sp,
                fontFamily = InterFontFamily
            )
        }
        return
    }
    LazyColumn(modifier = modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(diagnostics, key = { "${it.relativePath}:${it.line}:${it.column}:${it.message}" }) { item ->
            val icon = when (item.severity) {
                DiagnosticSeverity.ERROR -> Icons.Filled.ErrorOutline
                DiagnosticSeverity.WARNING -> Icons.Filled.WarningAmber
                DiagnosticSeverity.INFO -> Icons.Filled.Info
            }
            val color = when (item.severity) {
                DiagnosticSeverity.ERROR -> p.error
                DiagnosticSeverity.WARNING -> p.warning
                DiagnosticSeverity.INFO -> p.info
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onJump(item) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.message,
                        color = p.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = InterFontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.relativePath} [${item.line}, ${item.column}]",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun LogsView(
    lines: List<TerminalLine>,
    emptyText: String,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, color = p.textMuted, fontSize = 12.sp, fontFamily = InterFontFamily)
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(lines, key = { it.id }) { line ->
            val color = when (line.type) {
                TerminalLineType.COMMAND -> p.accent
                TerminalLineType.ERROR -> p.error
                TerminalLineType.SUCCESS -> p.success
                TerminalLineType.INFO -> p.info
                TerminalLineType.OUTPUT -> p.textPrimary
            }
            Text(
                text = line.text,
                color = color,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun TerminalView(
    lines: List<TerminalLine>,
    cwd: String,
    onExecuteCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    var command by remember { mutableStateOf("") }
    val prompt = if (cwd.isEmpty()) "/ $" else "/$cwd $"

    Column(modifier = modifier.fillMaxWidth()) {
        LogsView(lines, "Terminal pronto. Digite 'help'.", Modifier.weight(1f))
        HorizontalDivider(color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.titleBarBg)
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = prompt,
                color = p.success,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = command,
                onValueChange = { command = it },
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        onExecuteCommand(command)
                        command = ""
                    }
                ),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (command.isEmpty()) {
                            Text("Digite um comando (ex: ls, help, run)", color = p.textMuted, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).testTag("terminal_input")
            )
            IconButton(
                onClick = {
                    onExecuteCommand(command)
                    command = ""
                },
                modifier = Modifier.testTag("terminal_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.cd_send_command), tint = p.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}
