package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EditorThemeId
import com.example.ui.theme.FileBadgeBash
import com.example.ui.theme.FileBadgeCss
import com.example.ui.theme.FileBadgeHtml
import com.example.ui.theme.FileBadgeJava
import com.example.ui.theme.FileBadgeJs
import com.example.ui.theme.FileBadgeJson
import com.example.ui.theme.FileBadgeKotlin
import com.example.ui.theme.FileBadgeMarkdown
import com.example.ui.theme.FileBadgePython
import com.example.ui.theme.FileBadgeSql
import com.example.ui.theme.FileBadgeText
import com.example.ui.theme.FileBadgeTs
import com.example.ui.theme.FileBadgeXml

enum class CodeLanguage(
    val displayName: String,
    val badge: String,
    val badgeColor: Color,
    val extensions: List<String>
) {
    KOTLIN("Kotlin", "KT", FileBadgeKotlin, listOf("kt", "kts")),
    JAVA("Java", "JV", FileBadgeJava, listOf("java")),
    JAVASCRIPT("JavaScript", "JS", FileBadgeJs, listOf("js", "mjs", "cjs", "jsx")),
    TYPESCRIPT("TypeScript", "TS", FileBadgeTs, listOf("ts", "tsx")),
    PYTHON("Python", "PY", FileBadgePython, listOf("py")),
    HTML("HTML", "<>", FileBadgeHtml, listOf("html", "htm")),
    CSS("CSS", "#", FileBadgeCss, listOf("css", "scss")),
    JSON("JSON", "{}", FileBadgeJson, listOf("json")),
    MARKDOWN("Markdown", "MD", FileBadgeMarkdown, listOf("md", "markdown")),
    XML("XML", "</>", FileBadgeXml, listOf("xml", "svg")),
    BASH("Shell", "\$_", FileBadgeBash, listOf("sh", "bash", "zsh")),
    SQL("SQL", "SQ", FileBadgeSql, listOf("sql")),
    PLAIN("Texto", "TX", FileBadgeText, listOf("txt", "log", "env", "gitignore"));

    companion object {
        fun fromFileName(name: String): CodeLanguage {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN
        }
    }
}

data class FileNode(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val depth: Int = 0,
    val sizeBytes: Long = 0L,
    val isExpanded: Boolean = true,
    val gitStatus: GitFileStatus? = null
)

enum class GitFileStatus(val badge: String, val label: String) {
    MODIFIED("M", "Modificado"),
    ADDED("A", "Adicionado"),
    DELETED("D", "Removido")
}

data class GitChange(
    val relativePath: String,
    val status: GitFileStatus,
    val addedLines: Int,
    val removedLines: Int
)

data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String
)

enum class DiffLineType {
    CONTEXT,
    ADDED,
    REMOVED
}

data class GitCommit(
    val id: String,
    val message: String,
    val timestampMillis: Long,
    val filesCount: Int
)

data class EditorTab(
    val relativePath: String,
    val name: String,
    val content: String,
    val savedContent: String,
    val language: CodeLanguage,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val cursorOffset: Int = 0,
    val isMarkdownPreview: Boolean = false
) {
    val isDirty: Boolean get() = content != savedContent
}

enum class ActivityView(val title: String) {
    EXPLORER("EXPLORADOR"),
    SEARCH("PESQUISAR"),
    SOURCE_CONTROL("CONTROLE DE CÓDIGO"),
    RUN_PREVIEW("EXECUTAR E VISUALIZAR"),
    SETTINGS("CONFIGURAÇÕES")
}

enum class BottomPanelTab(val title: String) {
    PROBLEMS("PROBLEMAS"),
    OUTPUT("SAÍDA"),
    TERMINAL("TERMINAL")
}

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    INFO
}

data class Diagnostic(
    val relativePath: String,
    val line: Int,
    val column: Int,
    val message: String,
    val severity: DiagnosticSeverity
)

data class SearchMatch(
    val relativePath: String,
    val line: Int,
    val column: Int,
    val linePreview: String,
    val matchLength: Int
)

enum class TerminalLineType {
    COMMAND,
    OUTPUT,
    ERROR,
    SUCCESS,
    INFO
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val type: TerminalLineType = TerminalLineType.OUTPUT
)

data class EditorSettings(
    val themeId: EditorThemeId = EditorThemeId.DARK_MODERN,
    val fontSizeSp: Float = 13.5f,
    val tabSize: Int = 2,
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
    val showMinimap: Boolean = true,
    val autoSave: Boolean = false,
    val autoCloseBrackets: Boolean = true,
    val showAccessoryBar: Boolean = true
)

data class CommandAction(
    val id: String,
    val title: String,
    val category: String,
    val shortcut: String = ""
)

sealed interface IdeDialog {
    data class CreateEntry(val isDirectory: Boolean, val parentPath: String) : IdeDialog
    data class RenameEntry(val relativePath: String, val currentName: String) : IdeDialog
    data class ConfirmDelete(val relativePath: String, val name: String, val isDirectory: Boolean) : IdeDialog
    data object GoToLine : IdeDialog
    data object LanguagePicker : IdeDialog
    data object CommitDialog : IdeDialog
    data class DiffViewer(val relativePath: String, val lines: List<DiffLine>) : IdeDialog
    data object AboutDialog : IdeDialog
}

data class IdeUiState(
    val workspaceName: String = "meu-projeto-web",
    val isLoading: Boolean = true,
    val files: List<FileNode> = emptyList(),
    val expandedFolders: Set<String> = setOf("src"),
    val tabs: List<EditorTab> = emptyList(),
    val activeTabPath: String? = null,
    val activeActivity: ActivityView = ActivityView.EXPLORER,
    val isSidebarOpen: Boolean = false,
    val isPanelOpen: Boolean = false,
    val activePanelTab: BottomPanelTab = BottomPanelTab.TERMINAL,
    val panelHeightFraction: Float = 0.34f,
    val showCommandPalette: Boolean = false,
    val commandQuery: String = "",
    val showFindBar: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val findCaseSensitive: Boolean = false,
    val currentFindIndex: Int = 0,
    val globalSearchQuery: String = "",
    val globalSearchCaseSensitive: Boolean = false,
    val globalSearchResults: List<SearchMatch> = emptyList(),
    val diagnostics: List<Diagnostic> = emptyList(),
    val outputLogs: List<TerminalLine> = emptyList(),
    val terminalLines: List<TerminalLine> = emptyList(),
    val terminalCwd: String = "",
    val gitChanges: List<GitChange> = emptyList(),
    val gitCommits: List<GitCommit> = emptyList(),
    val isPreviewActive: Boolean = false,
    val previewHtmlBundle: String = "",
    val previewTitle: String = "index.html",
    val settings: EditorSettings = EditorSettings(),
    val activeDialog: IdeDialog? = null,
    val statusMessage: String? = null,
    val cursorLine: Int = 1,
    val cursorColumn: Int = 1,
    val totalLines: Int = 1
) {
    val activeTab: EditorTab? get() = tabs.firstOrNull { it.relativePath == activeTabPath }
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}
