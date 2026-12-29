package com.example.terminal

enum class ConnectionState(val label: String) {
    DISCONNECTED("Desconectado"),
    CONNECTING("Conectando..."),
    CONNECTED("Conectado (Linux)"),
    RECONNECTING("Reconectando..."),
    ERROR("Erro de conexão")
}

enum class TerminalMode(val label: String) {
    REMOTE_LINUX("Linux (Railway)"),
    LOCAL_APP("Local (App)")
}

enum class TerminalRendererMode(val label: String) {
    NATIVE_ANSI("ANSI Nativo (Estável)"),
    XTERM_WEBVIEW("xterm Bridge (WebView)")
}

data class RemoteTerminalConfig(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val authToken: String = "",
    val userId: String = "default",
    val projectId: String = "meu-projeto-web",
    val rendererMode: TerminalRendererMode = TerminalRendererMode.NATIVE_ANSI,
    val autoReconnect: Boolean = true
) {
    val isConfigured: Boolean
        get() = normalizeWsUrl(serverUrl) != null && authToken.isNotBlank()

    fun resolvedWsUrl(): String? = normalizeWsUrl(serverUrl)

    fun resolvedHttpBaseUrl(): String? = normalizeHttpBaseUrl(serverUrl)

    companion object {
        const val DEFAULT_SERVER_URL = "https://ubuntu-2604-1-x64-production.up.railway.app"

        fun normalizeWsUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val withScheme = when {
                trimmed.startsWith("wss://", ignoreCase = true) -> trimmed
                trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.substring(8)
                trimmed.startsWith("ws://", ignoreCase = true) -> {
                    if (isLocalDevHost(trimmed)) trimmed else return null
                }
                trimmed.startsWith("http://", ignoreCase = true) -> {
                    if (isLocalDevHost(trimmed)) "ws://" + trimmed.substring(7) else return null
                }
                else -> "wss://$trimmed"
            }
            val clean = withScheme.substringBefore('?')
            return if (clean.endsWith("/ws/terminal")) clean else "$clean/ws/terminal"
        }

        fun normalizeHttpBaseUrl(raw: String): String? {
            val ws = normalizeWsUrl(raw) ?: return null
            val withoutPath = ws.removeSuffix("/ws/terminal").trimEnd('/')
            return when {
                withoutPath.startsWith("wss://", ignoreCase = true) -> "https://" + withoutPath.substring(6)
                withoutPath.startsWith("ws://", ignoreCase = true) -> "http://" + withoutPath.substring(5)
                else -> withoutPath
            }
        }

        private fun isLocalDevHost(url: String): Boolean {
            val afterScheme = url.substringAfter("://").lowercase()
            val host = afterScheme.substringBefore('/').substringBefore(':')
            return host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2"
        }
    }
}

data class RemoteTerminalSession(
    val localId: String,
    val title: String,
    val remoteSessionId: String? = null,
    val rawOutput: String = "",
    val isReady: Boolean = false,
    val isExited: Boolean = false,
    val exitCode: Int? = null,
    val commandHistory: List<String> = emptyList(),
    val historyCursor: Int = -1
)

data class RemoteFileEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val depth: Int
)

data class HealthCheckResult(
    val ok: Boolean,
    val message: String,
    val activeSessions: Int = 0
)

sealed interface TerminalWsEvent {
    data object SocketOpened : TerminalWsEvent
    data class SocketClosed(val code: Int, val reason: String) : TerminalWsEvent
    data class SocketFailed(val error: String) : TerminalWsEvent
    data class SessionStateChanged(
        val sessionId: String?,
        val state: String,
        val message: String? = null,
        val exitCode: Int? = null
    ) : TerminalWsEvent
    data class Output(val sessionId: String, val data: String) : TerminalWsEvent
    data class ServerError(val sessionId: String?, val message: String) : TerminalWsEvent
    data object Pong : TerminalWsEvent
}
