package com.example.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ActivityView
import com.example.model.BottomPanelTab
import com.example.model.IdeDialog
import com.example.ui.components.CodeAccessoryBar
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.CommandPaletteOverlay
import com.example.ui.components.IdeActivityBar
import com.example.ui.components.IdeBottomPanel
import com.example.ui.components.IdeBreadcrumbs
import com.example.ui.components.IdeDialogHost
import com.example.ui.components.IdeSidebar
import com.example.ui.components.IdeStatusBar
import com.example.ui.components.IdeTabBar
import com.example.ui.components.IdeTopTitleBar
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.AccountManagementDialog
import com.example.ui.components.AuthScreen
import com.example.ui.components.LivePreviewPane
import com.example.ui.components.MarkdownPreviewPane
import com.example.ui.components.TerminalConnectionDialog
import com.example.ui.components.WelcomeEmptyEditor
import com.example.ui.theme.CodeMobileTheme
import com.example.ui.theme.IdeTheme
import com.example.viewmodel.IdeViewModel

@Composable
fun IdeScreen(viewModel: IdeViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val remoteState by viewModel.remoteTerminalState.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val pendingCursor by viewModel.pendingCursorOffset.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.remoteTerminal.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.remoteTerminal.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // SAF zero-permission file import / export launchers
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val displayName = resolveDisplayName(context.contentResolver, uri) ?: "importado.txt"
            viewModel.importExternalFile(uri, displayName)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportActiveFile(uri)
        }
    }

    // Track active editor TextFieldValue reference for exact cursor-position symbol insertion
    var latestFieldValue by remember { mutableStateOf(TextFieldValue()) }
    var latestFieldUpdater by remember { mutableStateOf<(TextFieldValue) -> Unit>({}) }

    CodeMobileTheme(themeId = state.settings.themeId) {
        val p = IdeTheme.palette

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(p.titleBarBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isCompact = maxWidth < 700.dp

            // Handle system Back gracefully inside overlays/drawers
            BackHandler(
                enabled = state.showCommandPalette || state.isPreviewActive ||
                    state.showFindBar || (isCompact && state.isSidebarOpen)
            ) {
                when {
                    state.showCommandPalette -> viewModel.closeCommandPalette()
                    state.isPreviewActive -> viewModel.closePreview()
                    state.showFindBar -> viewModel.closeFindBar()
                    isCompact && state.isSidebarOpen -> viewModel.closeSidebar()
                }
            }

            if (state.isLoading || authState.isInitializing) {
                Box(modifier = Modifier.fillMaxSize().background(p.editorBg), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.accent)
                }
                return@BoxWithConstraints
            }

            if (!authState.isAuthenticated && !authState.isOfflineMode) {
                AuthScreen(
                    state = authState,
                    onCheckServer = { url -> viewModel.authController.checkServer(url) },
                    onSwitchMode = viewModel.authController::setAuthMode,
                    onLogin = viewModel.authController::login,
                    onRegister = viewModel.authController::register,
                    onContinueOffline = viewModel.authController::continueOffline
                )
                return@BoxWithConstraints
            }

            val activeTab = state.activeTab

            Column(modifier = Modifier.fillMaxSize()) {
                // Top VS Code title & command palette bar
                IdeTopTitleBar(
                    workspaceName = state.workspaceName,
                    activeTab = activeTab,
                    isSidebarOpen = state.isSidebarOpen,
                    onToggleSidebar = viewModel::toggleSidebar,
                    onOpenCommandPalette = { viewModel.openCommandPalette(">") },
                    onRunPreview = viewModel::runPreview,
                    onSaveFile = { viewModel.saveActiveFile() },
                    onSaveAll = viewModel::saveAllFiles,
                    onFormatCode = viewModel::formatActiveDocument,
                    onToggleFind = viewModel::toggleFindBar,
                    onTogglePanel = { viewModel.togglePanel() },
                    onToggleMarkdownPreview = viewModel::toggleMarkdownPreview,
                    onExportFile = {
                        exportLauncher.launch(activeTab?.name ?: "codigo.txt")
                    },
                    onOpenAbout = { viewModel.showDialog(IdeDialog.AboutDialog) },
                    accountInitials = authState.currentUser?.initials,
                    onOpenAccount = {
                        if (authState.isAuthenticated) {
                            viewModel.authController.openAccountDialog()
                        } else {
                            viewModel.authController.openSignInFromOffline()
                        }
                    }
                )

                // Middle Workspace: ActivityBar + Sidebar + Editor/Preview + BottomPanel
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        IdeActivityBar(
                            activeActivity = state.activeActivity,
                            isSidebarOpen = state.isSidebarOpen,
                            gitChangeCount = state.gitChanges.size,
                            onSelectActivity = { activity -> viewModel.selectActivity(activity, isCompact) },
                            onToggleTerminal = { viewModel.togglePanel(BottomPanelTab.TERMINAL) }
                        )

                        // Permanent split sidebar on tablets/expanded screens
                        if (!isCompact && state.isSidebarOpen) {
                            IdeSidebar(
                                activeActivity = state.activeActivity,
                                workspaceName = state.workspaceName,
                                files = state.files,
                                activeTabPath = state.activeTabPath,
                                searchQuery = state.globalSearchQuery,
                                searchCaseSensitive = state.globalSearchCaseSensitive,
                                searchResults = state.globalSearchResults,
                                gitChanges = state.gitChanges,
                                gitCommits = state.gitCommits,
                                settings = state.settings,
                                showCloseButton = false,
                                onCloseSidebar = viewModel::closeSidebar,
                                onOpenFile = { path, line -> viewModel.openFile(path, false, line) },
                                onToggleFolder = viewModel::toggleFolder,
                                onNewFile = { parent -> viewModel.showDialog(IdeDialog.CreateEntry(false, parent)) },
                                onNewFolder = { parent -> viewModel.showDialog(IdeDialog.CreateEntry(true, parent)) },
                                onImportFile = { importLauncher.launch(arrayOf("text/*", "application/json", "application/javascript", "*/*")) },
                                onRenameEntry = { node -> viewModel.showDialog(IdeDialog.RenameEntry(node.relativePath, node.name)) },
                                onDeleteEntry = { node -> viewModel.showDialog(IdeDialog.ConfirmDelete(node.relativePath, node.name, node.isDirectory)) },
                                onDuplicateFile = viewModel::duplicateFile,
                                onSearchQueryChange = viewModel::updateGlobalSearchQuery,
                                onToggleSearchCase = viewModel::toggleGlobalSearchCase,
                                onRefreshGit = viewModel::refreshGitStatus,
                                onOpenCommitDialog = { viewModel.showDialog(IdeDialog.CommitDialog) },
                                onOpenDiff = viewModel::openDiffForFile,
                                onDiscardChanges = viewModel::discardFileChanges,
                                onRunPreview = viewModel::runPreview,
                                onFormatCode = viewModel::formatActiveDocument,
                                onUpdateSettings = viewModel::updateSettings,
                                modifier = Modifier.width(276.dp)
                            )
                        }

                        // Main Editor / Preview Column
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (state.isPreviewActive) {
                                LivePreviewPane(
                                    title = state.previewTitle,
                                    htmlBundle = state.previewHtmlBundle,
                                    onConsoleMessage = viewModel::onWebConsoleMessage,
                                    onOpenConsole = { viewModel.selectPanelTab(BottomPanelTab.OUTPUT) },
                                    onRefresh = viewModel::runPreview,
                                    onClose = viewModel::closePreview,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                if (state.tabs.isNotEmpty()) {
                                    IdeTabBar(
                                        tabs = state.tabs,
                                        activeTabPath = state.activeTabPath,
                                        onSelectTab = viewModel::selectTab,
                                        onCloseTab = viewModel::closeTab
                                    )
                                }
                                if (activeTab != null) {
                                    IdeBreadcrumbs(
                                        workspaceName = state.workspaceName,
                                        activeTab = activeTab
                                    )
                                    if (activeTab.isMarkdownPreview) {
                                        MarkdownPreviewPane(
                                            markdown = activeTab.content,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        CodeEditorPane(
                                            tab = activeTab,
                                            settings = state.settings,
                                            cursorLine = state.cursorLine,
                                            pendingCursorOffset = pendingCursor,
                                            showFindBar = state.showFindBar,
                                            findQuery = state.findQuery,
                                            replaceQuery = state.replaceQuery,
                                            findCaseSensitive = state.findCaseSensitive,
                                            findMatchCount = viewModel.findMatchCount(),
                                            currentFindIndex = state.currentFindIndex,
                                            onContentChange = viewModel::updateActiveContent,
                                            onCursorChange = viewModel::updateCursorPosition,
                                            onConsumePendingCursor = viewModel::consumePendingCursorOffset,
                                            onUpdateFindQuery = viewModel::updateFindQuery,
                                            onUpdateReplaceQuery = viewModel::updateReplaceQuery,
                                            onToggleFindCase = viewModel::toggleFindCaseSensitive,
                                            onPrevMatch = viewModel::prevFindMatch,
                                            onNextMatch = viewModel::nextFindMatch,
                                            onReplaceCurrent = viewModel::replaceCurrentMatch,
                                            onReplaceAll = viewModel::replaceAllMatches,
                                            onCloseFind = viewModel::closeFindBar,
                                            textFieldValueHolder = { value, updater ->
                                                latestFieldValue = value
                                                latestFieldUpdater = updater
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    Box(modifier = Modifier.weight(1f)) {
                                        WelcomeEmptyEditor(
                                            onNewFile = { viewModel.showDialog(IdeDialog.CreateEntry(false, "")) },
                                            onOpenExplorer = { viewModel.selectActivity(ActivityView.EXPLORER, isCompact) },
                                            onOpenCommandPalette = { viewModel.openCommandPalette(">") },
                                            onRunPreview = viewModel::runPreview,
                                            onOpenTerminal = { viewModel.togglePanel(BottomPanelTab.TERMINAL) }
                                        )
                                    }
                                }
                            }

                            // Collapsible Bottom Panel (Problems / Output / Terminal)
                            if (state.isPanelOpen) {
                                IdeBottomPanel(
                                    activeTab = state.activePanelTab,
                                    diagnostics = state.diagnostics,
                                    outputLogs = state.outputLogs,
                                    terminalLines = state.terminalLines,
                                    terminalCwd = state.terminalCwd,
                                    remoteTerminalState = remoteState,
                                    onSelectTab = viewModel::selectPanelTab,
                                    onClosePanel = viewModel::closePanel,
                                    onClearOutput = viewModel::clearOutputLogs,
                                    onExecuteCommand = viewModel::executeTerminalCommand,
                                    onJumpToDiagnostic = { diag ->
                                        viewModel.openFile(diag.relativePath, targetLine = diag.line)
                                    },
                                    onDragResize = viewModel::adjustPanelHeight,
                                    onSetTerminalMode = viewModel.remoteTerminal::setMode,
                                    onSetQemuMode = viewModel.remoteTerminal::setQemuMode,
                                    onStopQemu = viewModel.remoteTerminal::stopQemu,
                                    onConnectRemote = viewModel.remoteTerminal::connect,
                                    onDisconnectRemote = viewModel.remoteTerminal::disconnect,
                                    onOpenRemoteConfig = viewModel.remoteTerminal::openConfigDialog,
                                    onNewRemoteSession = viewModel.remoteTerminal::createNewSession,
                                    onSelectRemoteSession = viewModel.remoteTerminal::selectSession,
                                    onCloseRemoteSession = viewModel.remoteTerminal::closeSession,
                                    onSendRemoteInput = viewModel.remoteTerminal::sendInput,
                                    onResizeRemoteSession = viewModel.remoteTerminal::resizeSession,
                                    onClearRemoteTerminal = viewModel.remoteTerminal::clearActiveSessionOutput,
                                    onSyncRemoteWorkspace = viewModel.remoteTerminal::syncWorkspaceFromRemote,
                                    onFallbackRemoteToNative = viewModel.remoteTerminal::fallbackToNativeRenderer,
                                    onSignInRemote = viewModel.authController::openSignInFromOffline,
                                    modifier = Modifier.fillMaxHeight(state.panelHeightFraction)
                                )
                            }
                        }
                    }

                    // Slide-over sidebar drawer on compact phones
                    if (isCompact) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isSidebarOpen,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable(onClick = viewModel::closeSidebar)
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isSidebarOpen,
                            enter = slideInHorizontally(initialOffsetX = { -it }),
                            exit = slideOutHorizontally(targetOffsetX = { -it })
                        ) {
                            IdeSidebar(
                                activeActivity = state.activeActivity,
                                workspaceName = state.workspaceName,
                                files = state.files,
                                activeTabPath = state.activeTabPath,
                                searchQuery = state.globalSearchQuery,
                                searchCaseSensitive = state.globalSearchCaseSensitive,
                                searchResults = state.globalSearchResults,
                                gitChanges = state.gitChanges,
                                gitCommits = state.gitCommits,
                                settings = state.settings,
                                showCloseButton = true,
                                onCloseSidebar = viewModel::closeSidebar,
                                onOpenFile = { path, line -> viewModel.openFile(path, true, line) },
                                onToggleFolder = viewModel::toggleFolder,
                                onNewFile = { parent -> viewModel.showDialog(IdeDialog.CreateEntry(false, parent)) },
                                onNewFolder = { parent -> viewModel.showDialog(IdeDialog.CreateEntry(true, parent)) },
                                onImportFile = { importLauncher.launch(arrayOf("text/*", "application/json", "application/javascript", "*/*")) },
                                onRenameEntry = { node -> viewModel.showDialog(IdeDialog.RenameEntry(node.relativePath, node.name)) },
                                onDeleteEntry = { node -> viewModel.showDialog(IdeDialog.ConfirmDelete(node.relativePath, node.name, node.isDirectory)) },
                                onDuplicateFile = viewModel::duplicateFile,
                                onSearchQueryChange = viewModel::updateGlobalSearchQuery,
                                onToggleSearchCase = viewModel::toggleGlobalSearchCase,
                                onRefreshGit = viewModel::refreshGitStatus,
                                onOpenCommitDialog = { viewModel.showDialog(IdeDialog.CommitDialog) },
                                onOpenDiff = viewModel::openDiffForFile,
                                onDiscardChanges = viewModel::discardFileChanges,
                                onRunPreview = {
                                    viewModel.closeSidebar()
                                    viewModel.runPreview()
                                },
                                onFormatCode = viewModel::formatActiveDocument,
                                onUpdateSettings = viewModel::updateSettings,
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }

                // Mobile coding symbol accessory bar
                if (activeTab != null && !activeTab.isMarkdownPreview && !state.isPreviewActive && state.settings.showAccessoryBar) {
                    CodeAccessoryBar(
                        canUndo = activeTab.undoStack.isNotEmpty(),
                        canRedo = activeTab.redoStack.isNotEmpty(),
                        tabSize = state.settings.tabSize,
                        onInsertSnippet = { snippet ->
                            val cur = latestFieldValue
                            val start = cur.selection.min.coerceIn(0, cur.text.length)
                            val end = cur.selection.max.coerceIn(0, cur.text.length)
                            val updatedText = cur.text.replaceRange(start, end, snippet)
                            val nextCursor = start + snippet.length
                            latestFieldUpdater(TextFieldValue(updatedText, TextRange(nextCursor)))
                        },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onMoveCursor = { delta ->
                            val cur = latestFieldValue
                            val next = (cur.selection.start + delta).coerceIn(0, cur.text.length)
                            latestFieldUpdater(cur.copy(selection = TextRange(next)))
                        }
                    )
                }

                // VS Code bottom status bar
                IdeStatusBar(
                    gitChangeCount = state.gitChanges.size,
                    errorCount = state.errorCount,
                    warningCount = state.warningCount,
                    cursorLine = state.cursorLine,
                    cursorColumn = state.cursorColumn,
                    tabSize = state.settings.tabSize,
                    language = activeTab?.language,
                    statusMessage = state.statusMessage,
                    onClickGit = { viewModel.selectActivity(ActivityView.SOURCE_CONTROL, isCompact) },
                    onClickProblems = { viewModel.togglePanel(BottomPanelTab.PROBLEMS) },
                    onClickCursor = { viewModel.showDialog(IdeDialog.GoToLine) },
                    onClickLanguage = { if (activeTab != null) viewModel.showDialog(IdeDialog.LanguagePicker) },
                    onToggleTabSize = {
                        val next = if (state.settings.tabSize == 2) 4 else 2
                        viewModel.updateSettings(state.settings.copy(tabSize = next))
                    }
                )
            }

            // Command Palette Modal
            if (state.showCommandPalette) {
                CommandPaletteOverlay(
                    query = state.commandQuery,
                    commands = viewModel.availableCommands,
                    files = state.files,
                    onQueryChange = viewModel::updateCommandQuery,
                    onExecuteCommand = viewModel::executeCommand,
                    onOpenFile = { path ->
                        viewModel.closeCommandPalette()
                        viewModel.openFile(path, closeSidebarOnCompact = isCompact)
                    },
                    onDismiss = viewModel::closeCommandPalette
                )
            }

            // Active Dialog Host
            state.activeDialog?.let { dialog ->
                IdeDialogHost(
                    dialog = dialog,
                    currentLanguage = activeTab?.language,
                    totalLines = state.totalLines,
                    onDismiss = viewModel::dismissDialog,
                    onCreateEntry = viewModel::createEntry,
                    onRenameEntry = viewModel::renameEntry,
                    onDeleteEntry = viewModel::deleteEntry,
                    onGoToLine = viewModel::jumpToLine,
                    onSelectLanguage = viewModel::setActiveLanguage,
                    onCommitSnapshot = viewModel::commitLocalSnapshot
                )
            }

            if (remoteState.showConfigDialog) {
                TerminalConnectionDialog(
                    initialConfig = remoteState.config,
                    isTesting = remoteState.isTestingHealth,
                    healthResult = remoteState.healthResult,
                    onTestConnection = viewModel.remoteTerminal::testConnection,
                    onSaveAndConnect = viewModel.remoteTerminal::saveAndConnect,
                    onDismiss = viewModel.remoteTerminal::dismissConfigDialog
                )
            }

            if (authState.showAccountDialog && authState.isAuthenticated) {
                AccountManagementDialog(
                    state = authState,
                    onDismiss = viewModel.authController::dismissAccountDialog,
                    onUpdateProfile = viewModel.authController::updateProfile,
                    onChangePassword = viewModel.authController::changePassword,
                    onLogout = viewModel.authController::logout,
                    onRefreshUsers = viewModel.authController::loadAdminUsers,
                    onToggleUserDisabled = viewModel.authController::toggleUserDisabled,
                    onToggleUserRole = viewModel.authController::toggleUserRole,
                    onForceKillSessions = viewModel.authController::forceKillUserSessions
                )
            }
        }
    }
}

private fun resolveDisplayName(contentResolver: android.content.ContentResolver, uri: Uri): String? {
    return runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
}
