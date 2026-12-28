package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AuthController
import com.example.auth.AuthUiState
import com.example.data.SampleWorkspace
import com.example.data.WorkspaceRepository
import com.example.editor.CodeAnalyzer
import com.example.editor.CodeFormatter
import com.example.model.ActivityView
import com.example.model.BottomPanelTab
import com.example.model.CodeLanguage
import com.example.model.CommandAction
import com.example.model.Diagnostic
import com.example.model.EditorSettings
import com.example.model.EditorTab
import com.example.model.IdeDialog
import com.example.model.IdeUiState
import com.example.model.SearchMatch
import com.example.model.TerminalLine
import com.example.model.TerminalLineType
import com.example.terminal.RemoteTerminalController
import com.example.terminal.RemoteTerminalUiState
import com.example.terminal.TerminalMode
import com.example.ui.theme.EditorThemeId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WorkspaceRepository(application.applicationContext)
    private val lineIdGen = AtomicLong(1L)
    private var autoSaveJob: Job? = null
    private var statusToastJob: Job? = null
    private var searchJob: Job? = null

    private val _uiState = MutableStateFlow(IdeUiState(settings = repo.loadSettings()))
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    val remoteTerminal = RemoteTerminalController(
        context = application.applicationContext,
        scope = viewModelScope,
        onLog = { msg, isErr ->
            logOutput(msg, if (isErr) TerminalLineType.ERROR else TerminalLineType.INFO)
        },
        onRemoteFilesPulled = { pulledFiles ->
            for ((path, content) in pulledFiles) {
                repo.writeFile(path, content)
            }
            refreshGitStatus()
            refreshTree()
        },
        onShowStatus = ::showStatus
    )
    val remoteTerminalState: StateFlow<RemoteTerminalUiState> = remoteTerminal.state

    val authController = AuthController(
        context = application.applicationContext,
        scope = viewModelScope,
        onAuthenticated = { serverUrl, token, user ->
            remoteTerminal.bindAuthSession(
                serverUrl = serverUrl,
                sessionToken = token,
                linuxUsername = user.linuxUsername,
                homeDir = user.homeDir,
                autoConnect = true
            )
            _uiState.update { it.copy(isPanelOpen = true, activePanelTab = BottomPanelTab.TERMINAL) }
        },
        onLoggedOut = {
            remoteTerminal.clearAuthSession()
            _uiState.update { it.copy(isPanelOpen = false) }
        },
        onShowStatus = ::showStatus
    )
    val authState: StateFlow<AuthUiState> = authController.state

    // Pending jump request (line index 0-based -> consumed by EditorScreen)
    private val _pendingCursorOffset = MutableStateFlow<Int?>(null)
    val pendingCursorOffset: StateFlow<Int?> = _pendingCursorOffset.asStateFlow()

    val availableCommands: List<CommandAction> = listOf(
        CommandAction("file.new", "Novo Arquivo", "Arquivo"),
        CommandAction("folder.new", "Nova Pasta", "Arquivo"),
        CommandAction("file.save", "Salvar Arquivo Atual", "Arquivo", "Ctrl+S"),
        CommandAction("file.saveAll", "Salvar Todos os Arquivos", "Arquivo"),
        CommandAction("file.close", "Fechar Aba Atual", "Arquivo"),
        CommandAction("editor.find", "Localizar e Substituir", "Editar", "Ctrl+F"),
        CommandAction("editor.format", "Formatar Documento", "Editar", "Shift+Alt+F"),
        CommandAction("editor.goto", "Ir para Linha...", "Navegação", "Ctrl+G"),
        CommandAction("editor.undo", "Desfazer", "Editar", "Ctrl+Z"),
        CommandAction("editor.redo", "Refazer", "Editar", "Ctrl+Y"),
        CommandAction("editor.wrap", "Alternar Quebra de Linha", "Exibir", "Alt+Z"),
        CommandAction("editor.minimap", "Alternar Minimapa", "Exibir"),
        CommandAction("editor.lang", "Alterar Modo de Linguagem", "Editor"),
        CommandAction("view.explorer", "Mostrar Explorador", "Exibir"),
        CommandAction("view.search", "Pesquisar no Workspace", "Exibir"),
        CommandAction("view.scm", "Mostrar Controle de Código", "Exibir"),
        CommandAction("view.terminal", "Alternar Terminal", "Painel", "Ctrl+`"),
        CommandAction("view.problems", "Mostrar Problemas", "Painel"),
        CommandAction("view.output", "Mostrar Saída", "Painel"),
        CommandAction("view.settings", "Abrir Configurações", "Preferências"),
        CommandAction("run.preview", "Executar Pré-visualização HTML", "Executar", "F5"),
        CommandAction("theme.dark", "Tema: Dark Modern", "Tema"),
        CommandAction("theme.monokai", "Tema: Monokai", "Tema"),
        CommandAction("theme.github", "Tema: GitHub Dark", "Tema"),
        CommandAction("theme.light", "Tema: Light Modern", "Tema"),
        CommandAction("scm.commit", "Salvar Ponto de Controle (Commit)", "Código"),
        CommandAction("account.manage", "Conta e Identidade Linux", "Conta"),
        CommandAction("account.logout", "Sair da Conta Linux", "Conta"),
        CommandAction("app.about", "Sobre o CodeMobile", "Ajuda")
    )

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            val commits = repo.loadCommits()
            val gitChanges = repo.computeGitChanges()
            val statusMap = gitChanges.associate { it.relativePath to it.status }
            val tree = repo.listTree(_uiState.value.expandedFolders, statusMap)
            val initialFile = "index.html"
            val initialContent = repo.readFile(initialFile) ?: ""
            val readmeContent = repo.readFile("README.md")

            val initialTabs = buildList {
                add(
                    EditorTab(
                        relativePath = initialFile,
                        name = "index.html",
                        content = initialContent,
                        savedContent = initialContent,
                        language = CodeLanguage.HTML
                    )
                )
                if (readmeContent != null) {
                    add(
                        EditorTab(
                            relativePath = "README.md",
                            name = "README.md",
                            content = readmeContent,
                            savedContent = readmeContent,
                            language = CodeLanguage.MARKDOWN
                        )
                    )
                }
            }

            _uiState.update {
                it.copy(
                    workspaceName = SampleWorkspace.WORKSPACE_NAME,
                    isLoading = false,
                    files = tree,
                    tabs = initialTabs,
                    activeTabPath = initialFile,
                    gitChanges = gitChanges,
                    gitCommits = commits,
                    totalLines = initialContent.count { ch -> ch == '\n' } + 1,
                    terminalLines = listOf(
                        newLine("CodeMobile Terminal Local — Workspace: ${SampleWorkspace.WORKSPACE_NAME}", TerminalLineType.INFO),
                        newLine("Digite 'help' para ver os comandos disponíveis.", TerminalLineType.OUTPUT)
                    ),
                    outputLogs = listOf(
                        newLine("[Info] Workspace carregado (${tree.size} itens visíveis).", TerminalLineType.INFO)
                    )
                )
            }
            refreshDiagnostics()
        }
    }

    // --- Navigation & Layout ---

    fun selectActivity(activity: ActivityView, isCompact: Boolean) {
        _uiState.update { state ->
            if (isCompact && state.activeActivity == activity && state.isSidebarOpen) {
                state.copy(isSidebarOpen = false)
            } else {
                state.copy(
                    activeActivity = activity,
                    isSidebarOpen = true,
                    isPreviewActive = if (activity == ActivityView.RUN_PREVIEW) state.isPreviewActive else false
                )
            }
        }
        if (activity == ActivityView.SOURCE_CONTROL) {
            refreshGitStatus()
        }
    }

    fun toggleSidebar() {
        _uiState.update { it.copy(isSidebarOpen = !it.isSidebarOpen) }
    }

    fun closeSidebar() {
        _uiState.update { it.copy(isSidebarOpen = false) }
    }

    fun togglePanel(tab: BottomPanelTab? = null) {
        _uiState.update { state ->
            if (tab == null) {
                state.copy(isPanelOpen = !state.isPanelOpen)
            } else if (state.isPanelOpen && state.activePanelTab == tab) {
                state.copy(isPanelOpen = false)
            } else {
                state.copy(isPanelOpen = true, activePanelTab = tab)
            }
        }
    }

    fun selectPanelTab(tab: BottomPanelTab) {
        _uiState.update { it.copy(activePanelTab = tab, isPanelOpen = true) }
    }

    fun closePanel() {
        _uiState.update { it.copy(isPanelOpen = false) }
    }

    fun adjustPanelHeight(deltaFraction: Float) {
        _uiState.update {
            it.copy(panelHeightFraction = (it.panelHeightFraction + deltaFraction).coerceIn(0.2f, 0.65f))
        }
    }

    fun closePreview() {
        _uiState.update { it.copy(isPreviewActive = false) }
    }

    fun toggleMarkdownPreview() {
        val active = _uiState.value.activeTab ?: return
        if (active.language != CodeLanguage.MARKDOWN) return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.relativePath == active.relativePath) it.copy(isMarkdownPreview = !it.isMarkdownPreview) else it
                }
            )
        }
    }

    // --- File Operations ---

    fun toggleFolder(relativePath: String) {
        viewModelScope.launch {
            val nextExpanded = _uiState.value.expandedFolders.toMutableSet()
            if (!nextExpanded.add(relativePath)) {
                nextExpanded.remove(relativePath)
            }
            _uiState.update { it.copy(expandedFolders = nextExpanded) }
            refreshTree()
        }
    }

    fun openFile(relativePath: String, closeSidebarOnCompact: Boolean = false, targetLine: Int? = null) {
        viewModelScope.launch {
            val existing = _uiState.value.tabs.firstOrNull { it.relativePath == relativePath }
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        activeTabPath = relativePath,
                        isPreviewActive = false,
                        isSidebarOpen = if (closeSidebarOnCompact) false else it.isSidebarOpen,
                        totalLines = existing.content.count { ch -> ch == '\n' } + 1
                    )
                }
                if (targetLine != null) jumpToLine(targetLine)
                return@launch
            }

            val content = repo.readFile(relativePath) ?: run {
                showStatus("Não foi possível abrir $relativePath")
                return@launch
            }
            val name = relativePath.substringAfterLast('/')
            val tab = EditorTab(
                relativePath = relativePath,
                name = name,
                content = content,
                savedContent = content,
                language = CodeLanguage.fromFileName(name)
            )
            _uiState.update {
                it.copy(
                    tabs = it.tabs + tab,
                    activeTabPath = relativePath,
                    isPreviewActive = false,
                    isSidebarOpen = if (closeSidebarOnCompact) false else it.isSidebarOpen,
                    totalLines = content.count { ch -> ch == '\n' } + 1,
                    cursorLine = 1,
                    cursorColumn = 1
                )
            }
            if (targetLine != null) jumpToLine(targetLine)
            refreshDiagnostics()
        }
    }

    fun selectTab(relativePath: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.relativePath == relativePath } ?: return
        _uiState.update {
            it.copy(
                activeTabPath = relativePath,
                isPreviewActive = false,
                totalLines = tab.content.count { ch -> ch == '\n' } + 1
            )
        }
    }

    fun closeTab(relativePath: String) {
        _uiState.update { state ->
            val idx = state.tabs.indexOfFirst { it.relativePath == relativePath }
            if (idx < 0) return@update state
            val updated = state.tabs.filterNot { it.relativePath == relativePath }
            val nextActive = when {
                state.activeTabPath != relativePath -> state.activeTabPath
                updated.isEmpty() -> null
                idx < updated.size -> updated[idx].relativePath
                else -> updated.last().relativePath
            }
            state.copy(tabs = updated, activeTabPath = nextActive)
        }
    }

    fun updateActiveContent(newContent: String, cursorOffset: Int, pushUndo: Boolean = true) {
        val activePath = _uiState.value.activeTabPath ?: return
        val linesBeforeCursor = newContent.take(cursorOffset.coerceIn(0, newContent.length))
        val lineNum = linesBeforeCursor.count { it == '\n' } + 1
        val colNum = cursorOffset.coerceIn(0, newContent.length) - (linesBeforeCursor.lastIndexOf('\n') + 1) + 1
        val total = newContent.count { it == '\n' } + 1

        _uiState.update { state ->
            state.copy(
                cursorLine = lineNum,
                cursorColumn = colNum,
                totalLines = total,
                tabs = state.tabs.map { tab ->
                    if (tab.relativePath != activePath) tab
                    else if (tab.content == newContent) tab.copy(cursorOffset = cursorOffset)
                    else {
                        val nextUndo = if (pushUndo) (tab.undoStack + tab.content).takeLast(60) else tab.undoStack
                        tab.copy(
                            content = newContent,
                            undoStack = nextUndo,
                            redoStack = if (pushUndo) emptyList() else tab.redoStack,
                            cursorOffset = cursorOffset
                        )
                    }
                }
            )
        }

        if (_uiState.value.settings.autoSave) {
            autoSaveJob?.cancel()
            autoSaveJob = viewModelScope.launch {
                delay(700)
                saveActiveFile(silent = true)
            }
        }
        refreshDiagnosticsDebounced()
    }

    fun updateCursorPosition(content: String, cursorOffset: Int) {
        val safe = cursorOffset.coerceIn(0, content.length)
        val before = content.take(safe)
        val lineNum = before.count { it == '\n' } + 1
        val colNum = safe - (before.lastIndexOf('\n') + 1) + 1
        _uiState.update {
            it.copy(
                cursorLine = lineNum,
                cursorColumn = colNum,
                totalLines = content.count { ch -> ch == '\n' } + 1
            )
        }
    }

    fun consumePendingCursorOffset() {
        _pendingCursorOffset.value = null
    }

    fun requestCursorOffset(offset: Int) {
        _pendingCursorOffset.value = offset
    }

    fun undo() {
        val active = _uiState.value.activeTab ?: return
        val prev = active.undoStack.lastOrNull() ?: return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.relativePath != active.relativePath) tab
                    else tab.copy(
                        content = prev,
                        undoStack = tab.undoStack.dropLast(1),
                        redoStack = (tab.redoStack + tab.content).takeLast(60)
                    )
                }
            )
        }
        _pendingCursorOffset.value = prev.length.coerceAtMost(active.cursorOffset)
        refreshDiagnostics()
    }

    fun redo() {
        val active = _uiState.value.activeTab ?: return
        val next = active.redoStack.lastOrNull() ?: return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.relativePath != active.relativePath) tab
                    else tab.copy(
                        content = next,
                        undoStack = (tab.undoStack + tab.content).takeLast(60),
                        redoStack = tab.redoStack.dropLast(1)
                    )
                }
            )
        }
        _pendingCursorOffset.value = next.length.coerceAtMost(active.cursorOffset)
        refreshDiagnostics()
    }

    fun saveActiveFile(silent: Boolean = false) {
        val active = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            val ok = repo.writeFile(active.relativePath, active.content)
            if (ok) {
                _uiState.update { state ->
                    state.copy(
                        tabs = state.tabs.map {
                            if (it.relativePath == active.relativePath) it.copy(savedContent = active.content) else it
                        }
                    )
                }
                if (!silent) showStatus("Salvo: ${active.name}")
                remoteTerminal.pushFileToRemoteIfConnected(active.relativePath, active.content)
                refreshGitStatus()
                refreshTree()
            } else {
                showStatus("Erro ao salvar ${active.name}")
            }
        }
    }

    fun saveAllFiles() {
        viewModelScope.launch {
            val dirty = _uiState.value.tabs.filter { it.isDirty }
            var savedCount = 0
            for (tab in dirty) {
                if (repo.writeFile(tab.relativePath, tab.content)) savedCount++
            }
            _uiState.update { state ->
                state.copy(tabs = state.tabs.map { it.copy(savedContent = it.content) })
            }
            showStatus(if (savedCount == 0) "Todos os arquivos já estão salvos" else "$savedCount arquivo(s) salvo(s)")
            refreshGitStatus()
            refreshTree()
        }
    }

    fun createEntry(name: String, isDirectory: Boolean, parentPath: String) {
        val cleaned = name.trim().replace('\\', '/').trim('/')
        if (cleaned.isEmpty()) return
        val relPath = if (parentPath.isBlank()) cleaned else "$parentPath/$cleaned"
        viewModelScope.launch {
            val ok = if (isDirectory) repo.createDirectory(relPath) else repo.createFile(relPath, defaultTemplateFor(cleaned))
            if (!ok) {
                showStatus("Não foi possível criar '$cleaned' (já existe ou nome inválido)")
                return@launch
            }
            if (parentPath.isNotBlank()) {
                _uiState.update { it.copy(expandedFolders = it.expandedFolders + parentPath) }
            }
            if (isDirectory) {
                _uiState.update { it.copy(expandedFolders = it.expandedFolders + relPath) }
            }
            refreshGitStatus()
            refreshTree()
            if (!isDirectory) {
                openFile(relPath, closeSidebarOnCompact = true)
            }
            showStatus(if (isDirectory) "Pasta criada: $cleaned" else "Arquivo criado: $cleaned")
        }
    }

    fun renameEntry(oldPath: String, newName: String) {
        viewModelScope.launch {
            val newPath = repo.renameEntry(oldPath, newName)
            if (newPath == null) {
                showStatus("Não foi possível renomear '$oldPath'")
                return@launch
            }
            val newFileName = newPath.substringAfterLast('/')
            _uiState.update { state ->
                state.copy(
                    tabs = state.tabs.map { tab ->
                        if (tab.relativePath == oldPath) {
                            tab.copy(
                                relativePath = newPath,
                                name = newFileName,
                                language = CodeLanguage.fromFileName(newFileName)
                            )
                        } else tab
                    },
                    activeTabPath = if (state.activeTabPath == oldPath) newPath else state.activeTabPath
                )
            }
            refreshGitStatus()
            refreshTree()
            showStatus("Renomeado para $newFileName")
        }
    }

    fun deleteEntry(relativePath: String) {
        viewModelScope.launch {
            if (repo.deleteEntry(relativePath)) {
                _uiState.update { state ->
                    val remaining = state.tabs.filterNot {
                        it.relativePath == relativePath || it.relativePath.startsWith("$relativePath/")
                    }
                    val active = if (state.activeTabPath != null &&
                        (state.activeTabPath == relativePath || state.activeTabPath.startsWith("$relativePath/"))
                    ) remaining.firstOrNull()?.relativePath else state.activeTabPath
                    state.copy(tabs = remaining, activeTabPath = active)
                }
                refreshGitStatus()
                refreshTree()
                refreshDiagnostics()
                showStatus("Excluído: ${relativePath.substringAfterLast('/')}")
            } else {
                showStatus("Falha ao excluir")
            }
        }
    }

    fun duplicateFile(relativePath: String) {
        viewModelScope.launch {
            val newPath = repo.duplicateFile(relativePath)
            if (newPath != null) {
                refreshGitStatus()
                refreshTree()
                openFile(newPath)
                showStatus("Duplicado: ${newPath.substringAfterLast('/')}")
            }
        }
    }

    fun importExternalFile(uri: Uri, displayName: String) {
        viewModelScope.launch {
            val importedPath = repo.importFromUri(uri, displayName)
            if (importedPath != null) {
                refreshGitStatus()
                refreshTree()
                openFile(importedPath, closeSidebarOnCompact = true)
                showStatus("Importado: $importedPath")
            } else {
                showStatus("Erro ao importar arquivo")
            }
        }
    }

    fun exportActiveFile(uri: Uri) {
        val active = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            val ok = repo.exportToUri(uri, active.content)
            showStatus(if (ok) "Exportado: ${active.name}" else "Erro ao exportar arquivo")
        }
    }

    // --- Editor Helpers ---

    fun formatActiveDocument() {
        val active = _uiState.value.activeTab ?: return
        val result = CodeFormatter.format(active.content, active.language, _uiState.value.settings.tabSize)
        result.onSuccess { formatted ->
            if (formatted != active.content) {
                updateActiveContent(formatted, 0, pushUndo = true)
                logOutput("Documento formatado: ${active.name}", TerminalLineType.SUCCESS)
                showStatus("Código formatado")
            } else {
                showStatus("Já está formatado")
            }
        }.onFailure { err ->
            logOutput("Erro ao formatar ${active.name}: ${err.message}", TerminalLineType.ERROR)
            showStatus("Erro de sintaxe ao formatar")
        }
    }

    fun jumpToLine(lineNumber: Int) {
        val active = _uiState.value.activeTab ?: return
        val lines = active.content.split('\n')
        val target = lineNumber.coerceIn(1, lines.size)
        var offset = 0
        for (i in 0 until target - 1) {
            offset += lines[i].length + 1
        }
        _pendingCursorOffset.value = offset
        _uiState.update { it.copy(cursorLine = target, cursorColumn = 1, isPreviewActive = false) }
    }

    fun setActiveLanguage(language: CodeLanguage) {
        val activePath = _uiState.value.activeTabPath ?: return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map {
                    if (it.relativePath == activePath) it.copy(language = language) else it
                },
                activeDialog = null
            )
        }
        refreshDiagnostics()
        showStatus("Linguagem: ${language.displayName}")
    }

    // --- Find & Replace ---

    fun toggleFindBar() {
        _uiState.update { it.copy(showFindBar = !it.showFindBar, currentFindIndex = 0) }
    }

    fun closeFindBar() {
        _uiState.update { it.copy(showFindBar = false) }
    }

    fun updateFindQuery(query: String) {
        _uiState.update { it.copy(findQuery = query, currentFindIndex = 0) }
    }

    fun updateReplaceQuery(query: String) {
        _uiState.update { it.copy(replaceQuery = query) }
    }

    fun toggleFindCaseSensitive() {
        _uiState.update { it.copy(findCaseSensitive = !it.findCaseSensitive, currentFindIndex = 0) }
    }

    fun findMatchCount(): Int {
        val tab = _uiState.value.activeTab ?: return 0
        val q = _uiState.value.findQuery
        if (q.isEmpty()) return 0
        return countOccurrences(tab.content, q, !_uiState.value.findCaseSensitive)
    }

    fun nextFindMatch() {
        val total = findMatchCount()
        if (total == 0) return
        val next = (_uiState.value.currentFindIndex + 1) % total
        _uiState.update { it.copy(currentFindIndex = next) }
        focusFindMatch(next)
    }

    fun prevFindMatch() {
        val total = findMatchCount()
        if (total == 0) return
        val prev = if (_uiState.value.currentFindIndex - 1 < 0) total - 1 else _uiState.value.currentFindIndex - 1
        _uiState.update { it.copy(currentFindIndex = prev) }
        focusFindMatch(prev)
    }

    private fun focusFindMatch(index: Int) {
        val tab = _uiState.value.activeTab ?: return
        val q = _uiState.value.findQuery
        if (q.isEmpty()) return
        val offset = findNthOffset(tab.content, q, index, !_uiState.value.findCaseSensitive) ?: return
        _pendingCursorOffset.value = offset
        updateCursorPosition(tab.content, offset)
    }

    fun replaceCurrentMatch() {
        val tab = _uiState.value.activeTab ?: return
        val q = _uiState.value.findQuery
        if (q.isEmpty()) return
        val offset = findNthOffset(tab.content, q, _uiState.value.currentFindIndex, !_uiState.value.findCaseSensitive) ?: return
        val updated = tab.content.replaceRange(offset, offset + q.length, _uiState.value.replaceQuery)
        updateActiveContent(updated, offset + _uiState.value.replaceQuery.length, pushUndo = true)
    }

    fun replaceAllMatches() {
        val tab = _uiState.value.activeTab ?: return
        val q = _uiState.value.findQuery
        if (q.isEmpty()) return
        val updated = tab.content.replace(q, _uiState.value.replaceQuery, ignoreCase = !_uiState.value.findCaseSensitive)
        if (updated != tab.content) {
            updateActiveContent(updated, 0, pushUndo = true)
            showStatus("Substituições concluídas")
        }
    }

    // --- Global Workspace Search ---

    fun updateGlobalSearchQuery(query: String) {
        _uiState.update { it.copy(globalSearchQuery = query) }
        runGlobalSearch()
    }

    fun toggleGlobalSearchCase() {
        _uiState.update { it.copy(globalSearchCaseSensitive = !it.globalSearchCaseSensitive) }
        runGlobalSearch()
    }

    private fun runGlobalSearch() {
        searchJob?.cancel()
        val query = _uiState.value.globalSearchQuery
        val ignoreCase = !_uiState.value.globalSearchCaseSensitive
        if (query.length < 1) {
            _uiState.update { it.copy(globalSearchResults = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(120)
            val allFiles = repo.listAllRelativeFiles()
            val matches = mutableListOf<SearchMatch>()
            for (path in allFiles) {
                val content = _uiState.value.tabs.firstOrNull { it.relativePath == path }?.content
                    ?: repo.readFile(path) ?: continue
                content.lines().forEachIndexed { idx, line ->
                    val col = line.indexOf(query, ignoreCase = ignoreCase)
                    if (col >= 0 && matches.size < 200) {
                        matches.add(
                            SearchMatch(
                                relativePath = path,
                                line = idx + 1,
                                column = col + 1,
                                linePreview = line.trim().take(120),
                                matchLength = query.length
                            )
                        )
                    }
                }
            }
            _uiState.update { it.copy(globalSearchResults = matches) }
        }
    }

    // --- Source Control (Local Snapshot Diff & Commits) ---

    fun refreshGitStatus() {
        viewModelScope.launch {
            val changes = repo.computeGitChanges()
            val commits = repo.loadCommits()
            _uiState.update { it.copy(gitChanges = changes, gitCommits = commits) }
        }
    }

    fun openDiffForFile(relativePath: String) {
        viewModelScope.launch {
            val lines = repo.getFileDiff(relativePath)
            _uiState.update { it.copy(activeDialog = IdeDialog.DiffViewer(relativePath, lines)) }
        }
    }

    fun discardFileChanges(relativePath: String) {
        viewModelScope.launch {
            if (repo.discardChanges(relativePath)) {
                val restored = repo.readFile(relativePath)
                if (restored != null) {
                    _uiState.update { state ->
                        state.copy(
                            tabs = state.tabs.map {
                                if (it.relativePath == relativePath) it.copy(content = restored, savedContent = restored) else it
                            }
                        )
                    }
                } else {
                    closeTab(relativePath)
                }
                refreshGitStatus()
                refreshTree()
                refreshDiagnostics()
                showStatus("Alterações descartadas: ${relativePath.substringAfterLast('/')}")
            }
        }
    }

    fun commitLocalSnapshot(message: String) {
        viewModelScope.launch {
            // Save dirty open tabs before snapshotting
            _uiState.value.tabs.filter { it.isDirty }.forEach {
                repo.writeFile(it.relativePath, it.content)
            }
            _uiState.update { state ->
                state.copy(tabs = state.tabs.map { it.copy(savedContent = it.content) })
            }
            val commit = repo.commitSnapshot(message)
            if (commit != null) {
                logOutput("[Git Local] Commit ${commit.id}: ${commit.message} (${commit.filesCount} arq.)", TerminalLineType.SUCCESS)
                showStatus("Ponto de controle salvo (${commit.id})")
            } else {
                showStatus("Nenhuma alteração para salvar")
            }
            refreshGitStatus()
            refreshTree()
        }
    }

    // --- Live Preview & Console ---

    fun runPreview() {
        viewModelScope.launch {
            // Persist current edits before bundling
            _uiState.value.tabs.filter { it.isDirty }.forEach {
                repo.writeFile(it.relativePath, it.content)
            }
            _uiState.update { state ->
                state.copy(tabs = state.tabs.map { it.copy(savedContent = it.content) })
            }
            val active = _uiState.value.activeTab
            val targetHtml = when {
                active?.language == CodeLanguage.HTML -> active.relativePath
                repo.readFile("index.html") != null -> "index.html"
                else -> repo.listAllRelativeFiles().firstOrNull { it.endsWith(".html", ignoreCase = true) }
            }
            if (targetHtml == null) {
                showStatus("Nenhum arquivo HTML encontrado para pré-visualizar")
                logOutput("[Executar] Crie um arquivo index.html para usar o Preview ao Vivo.", TerminalLineType.ERROR)
                _uiState.update { it.copy(isPanelOpen = true, activePanelTab = BottomPanelTab.OUTPUT) }
                return@launch
            }
            val bundle = repo.buildHtmlPreviewBundle(targetHtml)
            _uiState.update {
                it.copy(
                    isPreviewActive = true,
                    previewHtmlBundle = bundle,
                    previewTitle = targetHtml
                )
            }
            logOutput("[Executar] Pré-visualização iniciada: $targetHtml", TerminalLineType.INFO)
            refreshGitStatus()
        }
    }

    fun onWebConsoleMessage(message: String, isError: Boolean) {
        logOutput("[Console] $message", if (isError) TerminalLineType.ERROR else TerminalLineType.OUTPUT)
    }

    fun logOutput(message: String, type: TerminalLineType = TerminalLineType.OUTPUT) {
        _uiState.update { state ->
            state.copy(outputLogs = (state.outputLogs + newLine(message, type)).takeLast(200))
        }
    }

    fun clearOutputLogs() {
        _uiState.update { it.copy(outputLogs = emptyList()) }
    }

    // --- Real Local Workspace Terminal ---

    fun executeTerminalCommand(rawCommand: String) {
        val cmdLine = rawCommand.trim()
        if (cmdLine.isEmpty()) return
        val cwdDisplay = if (_uiState.value.terminalCwd.isEmpty()) "/" else "/${_uiState.value.terminalCwd}"
        appendTerminal("$cwdDisplay $ $cmdLine", TerminalLineType.COMMAND)

        val parts = cmdLine.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val cmd = parts.first().lowercase()
        val args = parts.drop(1)

        viewModelScope.launch {
            when (cmd) {
                "help", "ajuda" -> {
                    appendTerminal(
                        """
                        Comandos disponíveis:
                          ls [pasta]        Lista arquivos e pastas
                          cd <pasta|..>     Muda o diretório atual
                          pwd               Mostra o diretório atual
                          cat <arquivo>     Exibe conteúdo de um arquivo
                          touch <arquivo>   Cria arquivo vazio
                          mkdir <pasta>     Cria nova pasta
                          rm <alvo>         Remove arquivo ou pasta
                          cp <orig> <dest>  Copia arquivo
                          mv <orig> <dest>  Move ou renomeia arquivo
                          grep <texto>      Busca texto em todo o projeto
                          wc <arquivo>      Conta linhas, palavras e bytes
                          open <arquivo>    Abre arquivo no editor
                          run               Executa pré-visualização HTML
                          status            Exibe arquivos modificados
                          theme <nome>      Troca tema (dark|monokai|github|light)
                          date              Data e hora atual
                          echo <texto>      Imprime mensagem
                          clear             Limpa o terminal
                        """.trimIndent(),
                        TerminalLineType.INFO
                    )
                }
                "clear", "cls" -> {
                    _uiState.update { it.copy(terminalLines = emptyList()) }
                }
                "pwd" -> {
                    val cur = _uiState.value.terminalCwd
                    appendTerminal("/${SampleWorkspace.WORKSPACE_NAME}${if (cur.isEmpty()) "" else "/$cur"}")
                }
                "date" -> {
                    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                    appendTerminal(fmt.format(Date()))
                }
                "echo" -> {
                    appendTerminal(args.joinToString(" "))
                }
                "ls", "dir" -> {
                    val target = resolveTermPath(args.firstOrNull())
                    val children = repo.listChildren(target)
                    if (children.isEmpty()) {
                        appendTerminal("(diretório vazio)", TerminalLineType.INFO)
                    } else {
                        val line = children.joinToString("  ") { if (it.isDirectory) "${it.name}/" else it.name }
                        appendTerminal(line)
                    }
                }
                "cd" -> {
                    val arg = args.firstOrNull()
                    if (arg == null || arg == "/" || arg == "~") {
                        _uiState.update { it.copy(terminalCwd = "") }
                    } else {
                        val next = resolveTermPath(arg)
                        if (repo.directoryExists(next)) {
                            _uiState.update { it.copy(terminalCwd = next) }
                        } else {
                            appendTerminal("cd: pasta não encontrada: $arg", TerminalLineType.ERROR)
                        }
                    }
                }
                "cat" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: cat <arquivo>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        val text = repo.readFile(path)
                        if (text != null) {
                            appendTerminal(text.take(2000))
                        } else {
                            appendTerminal("cat: arquivo não encontrado: $arg", TerminalLineType.ERROR)
                        }
                    }
                }
                "touch" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: touch <arquivo>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        if (repo.createFile(path, "")) {
                            appendTerminal("Criado: $path", TerminalLineType.SUCCESS)
                            refreshGitStatus()
                            refreshTree()
                        } else {
                            appendTerminal("touch: não foi possível criar $path", TerminalLineType.ERROR)
                        }
                    }
                }
                "mkdir" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: mkdir <pasta>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        if (repo.createDirectory(path)) {
                            appendTerminal("Pasta criada: $path", TerminalLineType.SUCCESS)
                            refreshTree()
                        } else {
                            appendTerminal("mkdir: não foi possível criar $path", TerminalLineType.ERROR)
                        }
                    }
                }
                "rm" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: rm <arquivo_ou_pasta>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        if (repo.deleteEntry(path)) {
                            appendTerminal("Removido: $path", TerminalLineType.SUCCESS)
                            closeTab(path)
                            refreshGitStatus()
                            refreshTree()
                        } else {
                            appendTerminal("rm: alvo não encontrado: $arg", TerminalLineType.ERROR)
                        }
                    }
                }
                "cp" -> {
                    if (args.size < 2) {
                        appendTerminal("Uso: cp <origem> <destino>", TerminalLineType.ERROR)
                    } else {
                        val src = resolveTermPath(args[0])
                        val dst = resolveTermPath(args[1])
                        if (repo.copyFile(src, dst)) {
                            appendTerminal("Copiado $src -> $dst", TerminalLineType.SUCCESS)
                            refreshGitStatus()
                            refreshTree()
                        } else {
                            appendTerminal("cp: falha ao copiar", TerminalLineType.ERROR)
                        }
                    }
                }
                "mv" -> {
                    if (args.size < 2) {
                        appendTerminal("Uso: mv <origem> <destino>", TerminalLineType.ERROR)
                    } else {
                        val src = resolveTermPath(args[0])
                        val dst = resolveTermPath(args[1])
                        if (repo.moveFile(src, dst)) {
                            appendTerminal("Movido $src -> $dst", TerminalLineType.SUCCESS)
                            refreshGitStatus()
                            refreshTree()
                        } else {
                            appendTerminal("mv: falha ao mover", TerminalLineType.ERROR)
                        }
                    }
                }
                "grep" -> {
                    val query = args.joinToString(" ")
                    if (query.isEmpty()) {
                        appendTerminal("Uso: grep <texto>", TerminalLineType.ERROR)
                    } else {
                        val all = repo.listAllRelativeFiles()
                        val hits = mutableListOf<String>()
                        for (path in all) {
                            val text = repo.readFile(path) ?: continue
                            text.lines().forEachIndexed { i, line ->
                                if (line.contains(query, ignoreCase = true) && hits.size < 30) {
                                    hits.add("$path:${i + 1}: ${line.trim()}")
                                }
                            }
                        }
                        if (hits.isEmpty()) appendTerminal("Nenhuma correspondência encontrada.")
                        else appendTerminal(hits.joinToString("\n"))
                    }
                }
                "wc" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: wc <arquivo>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        val text = repo.readFile(path)
                        if (text == null) {
                            appendTerminal("wc: arquivo não encontrado: $arg", TerminalLineType.ERROR)
                        } else {
                            val lines = text.lines().size
                            val words = text.split(Regex("""\s+""")).count { it.isNotEmpty() }
                            val bytes = text.toByteArray(Charsets.UTF_8).size
                            appendTerminal("$lines linhas  $words palavras  $bytes bytes  $path")
                        }
                    }
                }
                "open" -> {
                    val arg = args.firstOrNull()
                    if (arg == null) {
                        appendTerminal("Uso: open <arquivo>", TerminalLineType.ERROR)
                    } else {
                        val path = resolveTermPath(arg)
                        if (repo.readFile(path) != null) {
                            openFile(path)
                            appendTerminal("Aberto no editor: $path", TerminalLineType.SUCCESS)
                        } else {
                            appendTerminal("open: arquivo não encontrado: $arg", TerminalLineType.ERROR)
                        }
                    }
                }
                "status" -> {
                    val changes = repo.computeGitChanges()
                    if (changes.isEmpty()) {
                        appendTerminal("Árvore de trabalho limpa.", TerminalLineType.SUCCESS)
                    } else {
                        appendTerminal(
                            changes.joinToString("\n") { "[${it.status.badge}] ${it.relativePath} (+${it.addedLines} -${it.removedLines})" }
                        )
                    }
                }
                "run" -> {
                    runPreview()
                    appendTerminal("Iniciando pré-visualização ao vivo...", TerminalLineType.INFO)
                }
                "theme" -> {
                    when (args.firstOrNull()?.lowercase()) {
                        "dark", "modern" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.DARK_MODERN))
                        "monokai" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.MONOKAI))
                        "github" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.GITHUB_DARK))
                        "light" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.LIGHT_MODERN))
                        else -> appendTerminal("Temas: dark, monokai, github, light", TerminalLineType.INFO)
                    }
                }
                else -> appendTerminal("Comando não reconhecido: '$cmd'. Digite 'help'.", TerminalLineType.ERROR)
            }
        }
    }

    private fun resolveTermPath(input: String?): String {
        val cwd = _uiState.value.terminalCwd
        if (input.isNullOrBlank()) return cwd
        val raw = if (input.startsWith("/")) input.trimStart('/') else if (cwd.isEmpty()) input else "$cwd/$input"
        val segments = mutableListOf<String>()
        for (part in raw.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.add(part)
            }
        }
        return segments.joinToString("/")
    }

    private fun appendTerminal(text: String, type: TerminalLineType = TerminalLineType.OUTPUT) {
        _uiState.update { state ->
            state.copy(terminalLines = (state.terminalLines + newLine(text, type)).takeLast(200))
        }
    }

    // --- Command Palette ---

    fun openCommandPalette(prefill: String = ">") {
        _uiState.update { it.copy(showCommandPalette = true, commandQuery = prefill) }
    }

    fun closeCommandPalette() {
        _uiState.update { it.copy(showCommandPalette = false, commandQuery = "") }
    }

    fun updateCommandQuery(query: String) {
        _uiState.update { it.copy(commandQuery = query) }
    }

    fun executeCommand(commandId: String) {
        closeCommandPalette()
        when (commandId) {
            "file.new" -> showDialog(IdeDialog.CreateEntry(isDirectory = false, parentPath = ""))
            "folder.new" -> showDialog(IdeDialog.CreateEntry(isDirectory = true, parentPath = ""))
            "file.save" -> saveActiveFile()
            "file.saveAll" -> saveAllFiles()
            "file.close" -> _uiState.value.activeTabPath?.let(::closeTab)
            "editor.find" -> toggleFindBar()
            "editor.format" -> formatActiveDocument()
            "editor.goto" -> showDialog(IdeDialog.GoToLine)
            "editor.undo" -> undo()
            "editor.redo" -> redo()
            "editor.wrap" -> updateSettings(_uiState.value.settings.copy(wordWrap = !_uiState.value.settings.wordWrap))
            "editor.minimap" -> updateSettings(_uiState.value.settings.copy(showMinimap = !_uiState.value.settings.showMinimap))
            "editor.lang" -> showDialog(IdeDialog.LanguagePicker)
            "view.explorer" -> _uiState.update { it.copy(activeActivity = ActivityView.EXPLORER, isSidebarOpen = true) }
            "view.search" -> _uiState.update { it.copy(activeActivity = ActivityView.SEARCH, isSidebarOpen = true) }
            "view.scm" -> {
                _uiState.update { it.copy(activeActivity = ActivityView.SOURCE_CONTROL, isSidebarOpen = true) }
                refreshGitStatus()
            }
            "view.terminal" -> togglePanel(BottomPanelTab.TERMINAL)
            "view.problems" -> togglePanel(BottomPanelTab.PROBLEMS)
            "view.output" -> togglePanel(BottomPanelTab.OUTPUT)
            "view.settings" -> _uiState.update { it.copy(activeActivity = ActivityView.SETTINGS, isSidebarOpen = true) }
            "run.preview" -> runPreview()
            "theme.dark" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.DARK_MODERN))
            "theme.monokai" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.MONOKAI))
            "theme.github" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.GITHUB_DARK))
            "theme.light" -> updateSettings(_uiState.value.settings.copy(themeId = EditorThemeId.LIGHT_MODERN))
            "scm.commit" -> showDialog(IdeDialog.CommitDialog)
            "account.manage" -> {
                if (authState.value.isAuthenticated) authController.openAccountDialog()
                else authController.openSignInFromOffline()
            }
            "account.logout" -> {
                if (authState.value.isAuthenticated) authController.logout()
                else authController.openSignInFromOffline()
            }
            "app.about" -> showDialog(IdeDialog.AboutDialog)
        }
    }

    // --- Settings & Dialogs ---

    fun updateSettings(newSettings: EditorSettings) {
        repo.saveSettings(newSettings)
        _uiState.update { it.copy(settings = newSettings) }
    }

    fun showDialog(dialog: IdeDialog) {
        _uiState.update { it.copy(activeDialog = dialog) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun showStatus(message: String) {
        statusToastJob?.cancel()
        _uiState.update { it.copy(statusMessage = message) }
        statusToastJob = viewModelScope.launch {
            delay(2600)
            _uiState.update { it.copy(statusMessage = null) }
        }
    }

    // --- Diagnostics & Helpers ---

    private var diagJob: Job? = null

    private fun refreshDiagnosticsDebounced() {
        diagJob?.cancel()
        diagJob = viewModelScope.launch {
            delay(260)
            refreshDiagnostics()
        }
    }

    private fun refreshDiagnostics() {
        val list = mutableListOf<Diagnostic>()
        for (tab in _uiState.value.tabs) {
            list.addAll(CodeAnalyzer.analyze(tab.relativePath, tab.content, tab.language))
        }
        _uiState.update { it.copy(diagnostics = list) }
    }

    private suspend fun refreshTree() {
        val statusMap = _uiState.value.gitChanges.associate { it.relativePath to it.status }
        val tree = repo.listTree(_uiState.value.expandedFolders, statusMap)
        _uiState.update { it.copy(files = tree) }
    }

    private fun newLine(text: String, type: TerminalLineType): TerminalLine =
        TerminalLine(id = lineIdGen.getAndIncrement(), text = text, type = type)

    private fun countOccurrences(haystack: String, needle: String, ignoreCase: Boolean): Int {
        var count = 0
        var idx = 0
        while (idx < haystack.length) {
            val found = haystack.indexOf(needle, idx, ignoreCase = ignoreCase)
            if (found < 0) break
            count++
            idx = found + maxOf(1, needle.length)
        }
        return count
    }

    private fun findNthOffset(haystack: String, needle: String, n: Int, ignoreCase: Boolean): Int? {
        var count = 0
        var idx = 0
        while (idx < haystack.length) {
            val found = haystack.indexOf(needle, idx, ignoreCase = ignoreCase)
            if (found < 0) return null
            if (count == n) return found
            count++
            idx = found + maxOf(1, needle.length)
        }
        return null
    }

    private fun defaultTemplateFor(fileName: String): String = when (CodeLanguage.fromFileName(fileName)) {
        CodeLanguage.HTML -> """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>Nova Página</title>
            </head>
            <body>
              <h1>Olá, mundo!</h1>
            </body>
            </html>
        """.trimIndent() + "\n"
        CodeLanguage.KOTLIN -> "fun main() {\n    println(\"Olá, Kotlin!\")\n}\n"
        CodeLanguage.PYTHON -> "def main():\n    print(\"Olá, Python!\")\n\nif __name__ == \"__main__\":\n    main()\n"
        CodeLanguage.JSON -> "{\n  \"nome\": \"${fileName.substringBeforeLast('.')}\"\n}\n"
        CodeLanguage.MARKDOWN -> "# ${fileName.substringBeforeLast('.')}\n\nEscreva suas notas aqui.\n"
        else -> ""
    }

    override fun onCleared() {
        super.onCleared()
        remoteTerminal.dispose()
    }
}
