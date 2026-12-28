package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.DiffLine
import com.example.model.DiffLineType
import com.example.model.EditorSettings
import com.example.model.FileNode
import com.example.model.GitChange
import com.example.model.GitCommit
import com.example.model.GitFileStatus
import com.example.ui.theme.EditorThemeId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class WorkspaceRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("codemobile_prefs", Context.MODE_PRIVATE)
    val workspaceDir: File = File(context.filesDir, "workspaces/${SampleWorkspace.WORKSPACE_NAME}")
    private val snapshotDir: File = File(context.filesDir, "snapshots/${SampleWorkspace.WORKSPACE_NAME}")
    private val commitsFile: File = File(context.filesDir, "commits_${SampleWorkspace.WORKSPACE_NAME}.json")

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (!workspaceDir.exists() || workspaceDir.listFiles().isNullOrEmpty()) {
            workspaceDir.mkdirs()
            SampleWorkspace.initialFiles.forEach { (relPath, content) ->
                val target = resolveSafe(workspaceDir, relPath) ?: return@forEach
                target.parentFile?.mkdirs()
                target.writeText(content, Charsets.UTF_8)
            }
            takeSnapshot()
            appendCommit(
                GitCommit(
                    id = shortId(),
                    message = "Commit inicial do projeto",
                    timestampMillis = System.currentTimeMillis(),
                    filesCount = SampleWorkspace.initialFiles.size
                )
            )
        } else if (!snapshotDir.exists()) {
            takeSnapshot()
        }
    }

    suspend fun listTree(expandedFolders: Set<String>, gitStatuses: Map<String, GitFileStatus>): List<FileNode> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<FileNode>()
            fun walk(dir: File, depth: Int) {
                val children = dir.listFiles()
                    ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
                    ?: return
                for (file in children) {
                    val rel = file.relativeTo(workspaceDir).invariantSeparatorsPath
                    val isDir = file.isDirectory
                    val expanded = isDir && (rel in expandedFolders)
                    result.add(
                        FileNode(
                            relativePath = rel,
                            name = file.name,
                            isDirectory = isDir,
                            depth = depth,
                            sizeBytes = if (isDir) 0L else file.length(),
                            isExpanded = expanded,
                            gitStatus = if (isDir) null else gitStatuses[rel]
                        )
                    )
                    if (expanded) {
                        walk(file, depth + 1)
                    }
                }
            }
            walk(workspaceDir, 0)
            result
        }

    suspend fun listAllRelativeFiles(): List<String> = withContext(Dispatchers.IO) {
        if (!workspaceDir.exists()) return@withContext emptyList()
        workspaceDir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(workspaceDir).invariantSeparatorsPath }
            .sorted()
            .toList()
    }

    suspend fun readFile(relativePath: String): String? = withContext(Dispatchers.IO) {
        val file = resolveSafe(workspaceDir, relativePath) ?: return@withContext null
        if (!file.exists() || !file.isFile) return@withContext null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun writeFile(relativePath: String, content: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    suspend fun createFile(relativePath: String, content: String = ""): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        if (file.exists()) return@withContext false
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    suspend fun createDirectory(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val dir = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        if (dir.exists()) return@withContext false
        dir.mkdirs()
    }

    suspend fun renameEntry(oldRelativePath: String, newName: String): String? = withContext(Dispatchers.IO) {
        val sanitized = newName.trim().replace('/', '_')
        if (sanitized.isEmpty() || sanitized == "." || sanitized == "..") return@withContext null
        val oldFile = resolveSafe(workspaceDir, oldRelativePath) ?: return@withContext null
        if (!oldFile.exists()) return@withContext null
        val newFile = File(oldFile.parentFile ?: workspaceDir, sanitized)
        if (!isInside(workspaceDir, newFile) || newFile.exists()) return@withContext null
        return@withContext if (oldFile.renameTo(newFile)) {
            newFile.relativeTo(workspaceDir).invariantSeparatorsPath
        } else {
            null
        }
    }

    suspend fun deleteEntry(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val target = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        if (!target.exists() || target == workspaceDir) return@withContext false
        target.deleteRecursively()
    }

    suspend fun duplicateFile(relativePath: String): String? = withContext(Dispatchers.IO) {
        val src = resolveSafe(workspaceDir, relativePath) ?: return@withContext null
        if (!src.isFile) return@withContext null
        val base = src.nameWithoutExtension
        val ext = if (src.extension.isNotEmpty()) ".${src.extension}" else ""
        var counter = 1
        var candidate: File
        do {
            val suffix = if (counter == 1) "_copia" else "_copia$counter"
            candidate = File(src.parentFile ?: workspaceDir, "$base$suffix$ext")
            counter++
        } while (candidate.exists())
        return@withContext runCatching {
            src.copyTo(candidate, overwrite = false)
            candidate.relativeTo(workspaceDir).invariantSeparatorsPath
        }.getOrNull()
    }

    suspend fun copyFile(srcRel: String, dstRel: String): Boolean = withContext(Dispatchers.IO) {
        val src = resolveSafe(workspaceDir, srcRel) ?: return@withContext false
        val dst = resolveSafe(workspaceDir, dstRel) ?: return@withContext false
        if (!src.isFile) return@withContext false
        runCatching {
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
            true
        }.getOrDefault(false)
    }

    suspend fun moveFile(srcRel: String, dstRel: String): Boolean = withContext(Dispatchers.IO) {
        val src = resolveSafe(workspaceDir, srcRel) ?: return@withContext false
        val dst = resolveSafe(workspaceDir, dstRel) ?: return@withContext false
        if (!src.exists()) return@withContext false
        runCatching {
            dst.parentFile?.mkdirs()
            src.renameTo(dst)
        }.getOrDefault(false)
    }

    suspend fun directoryExists(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        if (relativePath.isBlank()) return@withContext true
        val dir = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        dir.exists() && dir.isDirectory
    }

    suspend fun listChildren(relativeDir: String): List<File> = withContext(Dispatchers.IO) {
        val dir = if (relativeDir.isBlank()) workspaceDir else (resolveSafe(workspaceDir, relativeDir) ?: return@withContext emptyList())
        dir.listFiles()?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
    }

    suspend fun importFromUri(uri: Uri, targetName: String): String? = withContext(Dispatchers.IO) {
        val cleanName = targetName.trim().replace('/', '_').ifEmpty { "importado.txt" }
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext null
            var candidate = File(workspaceDir, cleanName)
            val base = candidate.nameWithoutExtension
            val ext = if (candidate.extension.isNotEmpty()) ".${candidate.extension}" else ""
            var i = 1
            while (candidate.exists()) {
                candidate = File(workspaceDir, "${base}_$i$ext")
                i++
            }
            candidate.writeText(text, Charsets.UTF_8)
            candidate.relativeTo(workspaceDir).invariantSeparatorsPath
        }.getOrNull()
    }

    suspend fun exportToUri(uri: Uri, content: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    suspend fun buildHtmlPreviewBundle(entryHtmlPath: String): String = withContext(Dispatchers.IO) {
        fun readFileSync(rel: String): String? {
            val file = resolveSafe(workspaceDir, rel) ?: return null
            if (!file.exists() || !file.isFile) return null
            return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        }

        val rawHtml = readFileSync(entryHtmlPath) ?: return@withContext "<html><body><p>Arquivo não encontrado.</p></body></html>"
        val baseDir = entryHtmlPath.substringBeforeLast('/', "")
        fun resolveRelativeAsset(href: String): String {
            val cleaned = href.trim().removePrefix("./")
            return if (baseDir.isEmpty()) cleaned else "$baseDir/$cleaned"
        }

        // Inline local <link rel="stylesheet" href="...">
        val cssLinkRegex = Regex("""<link\b[^>]*href=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
        var bundled = cssLinkRegex.replace(rawHtml) { match ->
            val tag = match.value
            val href = match.groupValues[1]
            if (!tag.contains("stylesheet", ignoreCase = true) || href.startsWith("http", ignoreCase = true)) {
                tag
            } else {
                val cssContent = readFileSync(resolveRelativeAsset(href)) ?: readFileSync(href)
                if (cssContent != null) "<style>\n$cssContent\n</style>" else tag
            }
        }

        // Inline local <script src="..."></script>
        val scriptRegex = Regex("""<script\b[^>]*src=["']([^"']+)["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
        bundled = scriptRegex.replace(bundled) { match ->
            val src = match.groupValues[1]
            if (src.startsWith("http", ignoreCase = true)) {
                match.value
            } else {
                val jsContent = readFileSync(resolveRelativeAsset(src)) ?: readFileSync(src)
                if (jsContent != null) "<script>\n$jsContent\n</script>" else match.value
            }
        }
        bundled
    }

    // --- Local Source Control (Real Snapshot Diff & Commit History) ---

    suspend fun computeGitChanges(): List<GitChange> = withContext(Dispatchers.IO) {
        val currentFiles = workspaceDir.walkTopDown()
            .filter { it.isFile }
            .associateBy { it.relativeTo(workspaceDir).invariantSeparatorsPath }
        val snapFiles = if (snapshotDir.exists()) {
            snapshotDir.walkTopDown()
                .filter { it.isFile }
                .associateBy { it.relativeTo(snapshotDir).invariantSeparatorsPath }
        } else {
            emptyMap()
        }
        val allPaths = (currentFiles.keys + snapFiles.keys).sorted()
        val changes = mutableListOf<GitChange>()
        for (path in allPaths) {
            val cur = currentFiles[path]
            val snap = snapFiles[path]
            when {
                cur != null && snap == null -> {
                    val lines = runCatching { cur.readLines(Charsets.UTF_8).size }.getOrDefault(0)
                    changes.add(GitChange(path, GitFileStatus.ADDED, lines, 0))
                }
                cur == null && snap != null -> {
                    val lines = runCatching { snap.readLines(Charsets.UTF_8).size }.getOrDefault(0)
                    changes.add(GitChange(path, GitFileStatus.DELETED, 0, lines))
                }
                cur != null && snap != null -> {
                    val curText = runCatching { cur.readText(Charsets.UTF_8) }.getOrDefault("")
                    val snapText = runCatching { snap.readText(Charsets.UTF_8) }.getOrDefault("")
                    if (curText != snapText) {
                        val diff = computeLineDiff(snapText, curText)
                        val added = diff.count { it.type == DiffLineType.ADDED }
                        val removed = diff.count { it.type == DiffLineType.REMOVED }
                        changes.add(GitChange(path, GitFileStatus.MODIFIED, added, removed))
                    }
                }
            }
        }
        changes
    }

    suspend fun getFileDiff(relativePath: String): List<DiffLine> = withContext(Dispatchers.IO) {
        val snapFile = resolveSafe(snapshotDir, relativePath)
        val curFile = resolveSafe(workspaceDir, relativePath)
        val oldText = if (snapFile?.isFile == true) runCatching { snapFile.readText(Charsets.UTF_8) }.getOrDefault("") else ""
        val newText = if (curFile?.isFile == true) runCatching { curFile.readText(Charsets.UTF_8) }.getOrDefault("") else ""
        computeLineDiff(oldText, newText)
    }

    suspend fun discardChanges(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val snapFile = resolveSafe(snapshotDir, relativePath) ?: return@withContext false
        val curFile = resolveSafe(workspaceDir, relativePath) ?: return@withContext false
        if (snapFile.isFile) {
            curFile.parentFile?.mkdirs()
            snapFile.copyTo(curFile, overwrite = true)
            true
        } else if (curFile.exists()) {
            curFile.delete()
        } else {
            false
        }
    }

    suspend fun commitSnapshot(message: String): GitCommit? = withContext(Dispatchers.IO) {
        val changes = computeGitChanges()
        if (changes.isEmpty()) return@withContext null
        takeSnapshot()
        val commit = GitCommit(
            id = shortId(),
            message = message.trim().ifEmpty { "Atualização local" },
            timestampMillis = System.currentTimeMillis(),
            filesCount = changes.size
        )
        appendCommit(commit)
        commit
    }

    suspend fun loadCommits(): List<GitCommit> = withContext(Dispatchers.IO) {
        if (!commitsFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(commitsFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GitCommit(
                            id = obj.getString("id"),
                            message = obj.getString("message"),
                            timestampMillis = obj.getLong("timestamp"),
                            filesCount = obj.getInt("filesCount")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun takeSnapshot() {
        if (snapshotDir.exists()) snapshotDir.deleteRecursively()
        snapshotDir.mkdirs()
        workspaceDir.walkTopDown().filter { it.isFile }.forEach { src ->
            val rel = src.relativeTo(workspaceDir).invariantSeparatorsPath
            val dst = File(snapshotDir, rel)
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
        }
    }

    private fun appendCommit(commit: GitCommit) {
        val existing = if (commitsFile.exists()) {
            runCatching { JSONArray(commitsFile.readText(Charsets.UTF_8)) }.getOrDefault(JSONArray())
        } else {
            JSONArray()
        }
        val next = JSONArray()
        next.put(
            JSONObject().apply {
                put("id", commit.id)
                put("message", commit.message)
                put("timestamp", commit.timestampMillis)
                put("filesCount", commit.filesCount)
            }
        )
        val limit = minOf(existing.length(), 49)
        for (i in 0 until limit) {
            next.put(existing.get(i))
        }
        commitsFile.writeText(next.toString(2), Charsets.UTF_8)
    }

    // --- Settings Persistence ---

    fun loadSettings(): EditorSettings {
        val themeName = prefs.getString("theme_id", EditorThemeId.DARK_MODERN.name)
        val themeId = EditorThemeId.entries.firstOrNull { it.name == themeName } ?: EditorThemeId.DARK_MODERN
        return EditorSettings(
            themeId = themeId,
            fontSizeSp = prefs.getFloat("font_size", 13.5f).coerceIn(10f, 24f),
            tabSize = prefs.getInt("tab_size", 2).let { if (it == 4) 4 else 2 },
            wordWrap = prefs.getBoolean("word_wrap", false),
            showLineNumbers = prefs.getBoolean("line_numbers", true),
            showMinimap = prefs.getBoolean("show_minimap", true),
            autoSave = prefs.getBoolean("auto_save", false),
            autoCloseBrackets = prefs.getBoolean("auto_close", true),
            showAccessoryBar = prefs.getBoolean("accessory_bar", true)
        )
    }

    fun saveSettings(settings: EditorSettings) {
        prefs.edit()
            .putString("theme_id", settings.themeId.name)
            .putFloat("font_size", settings.fontSizeSp)
            .putInt("tab_size", settings.tabSize)
            .putBoolean("word_wrap", settings.wordWrap)
            .putBoolean("line_numbers", settings.showLineNumbers)
            .putBoolean("show_minimap", settings.showMinimap)
            .putBoolean("auto_save", settings.autoSave)
            .putBoolean("auto_close", settings.autoCloseBrackets)
            .putBoolean("accessory_bar", settings.showAccessoryBar)
            .apply()
    }

    // --- Helpers ---

    private fun shortId(): String = UUID.randomUUID().toString().replace("-", "").take(7)

    private fun resolveSafe(root: File, relativePath: String): File? {
        val cleaned = relativePath.trim().replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty()) return null
        val target = File(root, cleaned)
        return if (isInside(root, target)) target else null
    }

    private fun isInside(root: File, candidate: File): Boolean {
        val rootPath = root.canonicalPath
        val candidatePath = candidate.canonicalPath
        return candidatePath == rootPath || candidatePath.startsWith(rootPath + File.separator)
    }

    private fun computeLineDiff(oldText: String, newText: String): List<DiffLine> {
        val oldLines = if (oldText.isEmpty()) emptyList() else oldText.split("\n")
        val newLines = if (newText.isEmpty()) emptyList() else newText.split("\n")

        val m = oldLines.size
        val n = newLines.size
        // Guard LCS memory for huge files
        if (m * n > 90_000) {
            return buildList {
                oldLines.forEachIndexed { idx, line ->
                    add(DiffLine(DiffLineType.REMOVED, idx + 1, null, line))
                }
                newLines.forEachIndexed { idx, line ->
                    add(DiffLine(DiffLineType.ADDED, null, idx + 1, line))
                }
            }
        }

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val out = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            if (oldLines[i] == newLines[j]) {
                out.add(DiffLine(DiffLineType.CONTEXT, i + 1, j + 1, oldLines[i]))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                out.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
                i++
            } else {
                out.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
                j++
            }
        }
        while (i < m) {
            out.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
            i++
        }
        while (j < n) {
            out.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
            j++
        }
        return out
    }
}
