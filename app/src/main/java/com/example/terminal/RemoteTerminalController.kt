package com.example.terminal

import android.content.Context
import android.app.ActivityManager
import android.os.StatFs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class RemoteTerminalUiState(
    val mode: TerminalMode = TerminalMode.REMOTE_LINUX,
    val useQemuGuest: Boolean = false,
    val config: RemoteTerminalConfig = RemoteTerminalConfig(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val connectionError: String? = null,
    val sessions: List<RemoteTerminalSession> = emptyList(),
    val activeSessionId: String? = null,
    val showConfigDialog: Boolean = false,
    val isTestingHealth: Boolean = false,
    val healthResult: HealthCheckResult? = null,
    val isSyncingFiles: Boolean = false
)

class RemoteTerminalController(
    context: Context,
    private val scope: CoroutineScope,
    private val onLog: (String, Boolean) -> Unit,
    private val onRemoteFilesPulled: suspend (List<Pair<String, String>>) -> Unit,
    private val onShowStatus: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val configStore = TerminalConfigStore(appContext)
    private val lowRamDevice = (appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    private fun isConstrainedDevice(): Boolean = lowRamDevice || runCatching {
        StatFs(appContext.filesDir.absolutePath).availableBytes < 256L * 1024L * 1024L
    }.getOrDefault(false)
    private val outputLimitChars: Int get() = if (isConstrainedDevice()) 24_000 else 48_000
    private val wsApi = RemoteWorkspaceApi()
    private val sessionCounter = AtomicInteger(1)
    private var reconnectAttempt = 0
    private var reconnectJob: Job? = null
    private var manualDisconnect = false

    private val _state = MutableStateFlow(RemoteTerminalUiState(config = configStore.load()))
    val state: StateFlow<RemoteTerminalUiState> = _state.asStateFlow()

    private val wsClient = TerminalWebSocketClient { event ->
        scope.launch { handleWsEvent(event) }
    }

    fun setQemuMode(enabled: Boolean) {
        _state.update { it.copy(useQemuGuest = enabled) }
    }

    fun stopQemu() {
        if (!wsClient.sendStopQemu()) {
            onLog("[Ubuntu VM] Conecte o terminal antes de solicitar o desligamento.", true)
            return
        }
        _state.update { it.copy(sessions = emptyList(), activeSessionId = null, useQemuGuest = false) }
        onLog("[Ubuntu VM] Solicitação para desligar a VM enviada.", false)
    }

    fun setMode(mode: TerminalMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun openConfigDialog() {
        _state.update { it.copy(showConfigDialog = true, healthResult = null) }
    }

    fun dismissConfigDialog() {
        _state.update { it.copy(showConfigDialog = false) }
    }

    fun testConnection(config: RemoteTerminalConfig) {
        _state.update { it.copy(isTestingHealth = true, healthResult = null) }
        scope.launch {
            val res = wsApi.checkHealth(config)
            _state.update { it.copy(isTestingHealth = false, healthResult = res) }
        }
    }

    fun bindAuthSession(
        serverUrl: String,
        sessionToken: String,
        linuxUsername: String,
        homeDir: String,
        autoConnect: Boolean = true
    ) {
        val current = _state.value
        val identityChanged = current.config.userId != linuxUsername || current.config.serverUrl != serverUrl
        if (identityChanged) {
            manualDisconnect = true
            reconnectJob?.cancel()
            wsClient.disconnect()
        }

        val nextConfig = current.config.copy(
            serverUrl = serverUrl.trim(),
            authToken = sessionToken.trim(),
            userId = linuxUsername,
            projectId = homeDir.ifBlank { "~" }
        )
        configStore.save(nextConfig)
        _state.update {
            it.copy(
                mode = TerminalMode.REMOTE_LINUX,
                config = nextConfig,
                sessions = if (identityChanged) emptyList() else it.sessions,
                activeSessionId = if (identityChanged) null else it.activeSessionId,
                connectionState = if (identityChanged) ConnectionState.DISCONNECTED else it.connectionState,
                connectionError = null,
                showConfigDialog = false
            )
        }
        if (autoConnect) {
            connect()
            syncWorkspaceFromRemote()
        }
    }

    fun clearAuthSession() {
        manualDisconnect = true
        reconnectJob?.cancel()
        // Ask server to close active PTYs before dropping socket
        _state.value.sessions.forEach { s ->
            s.remoteSessionId?.let { wsClient.sendCloseSession(it) }
        }
        wsClient.disconnect()
        val clearedConfig = _state.value.config.copy(authToken = "", userId = "", projectId = "~")
        _state.update {
            it.copy(
                config = clearedConfig,
                connectionState = ConnectionState.DISCONNECTED,
                connectionError = null,
                sessions = emptyList(),
                activeSessionId = null,
                isSyncingFiles = false,
                showConfigDialog = false
            )
        }
    }

    fun saveAndConnect(config: RemoteTerminalConfig) {
        val merged = config.copy(
            authToken = _state.value.config.authToken,
            userId = _state.value.config.userId,
            projectId = _state.value.config.projectId
        )
        configStore.save(merged)
        _state.update {
            it.copy(
                config = merged,
                showConfigDialog = false,
                connectionError = null
            )
        }
        if (merged.isConfigured) {
            connect()
        }
    }

    fun fallbackToNativeRenderer() {
        val nextConfig = _state.value.config.copy(rendererMode = TerminalRendererMode.NATIVE_ANSI)
        configStore.save(nextConfig)
        _state.update { it.copy(config = nextConfig) }
        onLog("[Terminal] WebView reiniciou; alternado para renderizador ANSI Nativo.", true)
        onShowStatus("Alternado para ANSI Nativo")
    }

    fun connect() {
        val cfg = _state.value.config
        if (!cfg.isConfigured) {
            openConfigDialog()
            return
        }
        manualDisconnect = false
        reconnectJob?.cancel()
        _state.update { it.copy(connectionState = ConnectionState.CONNECTING, connectionError = null) }
        val started = wsClient.connect(cfg)
        if (!started) {
            _state.update { it.copy(connectionState = ConnectionState.ERROR) }
        }
    }

    fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        wsClient.disconnect()
        _state.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                connectionError = null
            )
        }
    }

    fun onAppBackground() {
        reconnectJob?.cancel()
    }

    fun onAppForeground() {
        val st = _state.value
        if (!manualDisconnect && st.config.autoReconnect && st.config.isConfigured &&
            st.connectionState == ConnectionState.RECONNECTING
        ) {
            connect()
        }
    }

    fun createNewSession() {
        val st = _state.value
        if (st.connectionState != ConnectionState.CONNECTED) {
            connect()
            return
        }
        val localId = UUID.randomUUID().toString()
        val num = sessionCounter.getAndIncrement()
        val guest = st.useQemuGuest
        val newSession = RemoteTerminalSession(localId = localId, title = if (guest) "Ubuntu VM $num" else "bash $num")
        _state.update {
            it.copy(
                sessions = it.sessions + newSession,
                activeSessionId = localId
            )
        }
        wsClient.sendCreateSession(80, 24, if (guest) "qemu" else "host")
    }

    fun selectSession(localId: String) {
        _state.update { it.copy(activeSessionId = localId) }
    }

    fun closeSession(localId: String) {
        val target = _state.value.sessions.firstOrNull { it.localId == localId } ?: return
        target.remoteSessionId?.let { wsClient.sendCloseSession(it) }
        _state.update { st ->
            val remaining = st.sessions.filterNot { it.localId == localId }
            val nextActive = if (st.activeSessionId == localId) remaining.lastOrNull()?.localId else st.activeSessionId
            st.copy(sessions = remaining, activeSessionId = nextActive)
        }
    }

    fun sendInput(localId: String, data: String) {
        val session = _state.value.sessions.firstOrNull { it.localId == localId } ?: return
        val remoteId = session.remoteSessionId ?: return
        wsClient.sendInput(remoteId, data)

        // Track typed commands (terminated with Enter) for mobile ↑/↓ history
        val trimmed = data.trimEnd('\r', '\n')
        if ((data.endsWith('\r') || data.endsWith('\n')) && trimmed.isNotBlank() && !trimmed.startsWith('\u001B')) {
            _state.update { st ->
                st.copy(
                    sessions = st.sessions.map { s ->
                        if (s.localId != localId) s
                        else s.copy(commandHistory = (s.commandHistory + trimmed).takeLast(50))
                    }
                )
            }
        }
    }

    fun clearActiveSessionOutput() {
        val activeId = _state.value.activeSessionId ?: return
        _state.update { st ->
            st.copy(
                sessions = st.sessions.map {
                    if (it.localId == activeId) it.copy(rawOutput = "") else it
                }
            )
        }
        sendInput(activeId, "\u000C")
    }

    fun resizeSession(localId: String, cols: Int, rows: Int) {
        val remoteId = _state.value.sessions.firstOrNull { it.localId == localId }?.remoteSessionId ?: return
        wsClient.sendResize(remoteId, cols, rows)
    }

    fun pushFileToRemoteIfConnected(relPath: String, content: String) {
        val st = _state.value
        if (st.connectionState != ConnectionState.CONNECTED || !st.config.isConfigured) return
        scope.launch {
            wsApi.writeFile(st.config, relPath, content).onFailure { err ->
                onLog("[Sync Railway] Falha ao enviar $relPath: ${err.message}", true)
            }
        }
    }

    fun syncWorkspaceFromRemote() {
        val st = _state.value
        if (!st.config.isConfigured) {
            openConfigDialog()
            return
        }
        _state.update { it.copy(isSyncingFiles = true) }
        scope.launch {
            val listRes = wsApi.listFiles(st.config)
            listRes.onSuccess { entries ->
                val constrained = isConstrainedDevice()
                val files = entries.filter { !it.isDirectory }.take(if (constrained) 20 else 60)
                val pulled = mutableListOf<Pair<String, String>>()
                for (entry in files) {
                    if (entry.sizeBytes <= if (constrained) 128 * 1024 else 512 * 1024) {
                        wsApi.readFile(st.config, entry.path).onSuccess { content ->
                            pulled.add(entry.path to content)
                        }
                    }
                }
                onRemoteFilesPulled(pulled)
                onLog("[Sync Railway] ${pulled.size} arquivo(s) sincronizado(s) de '${st.config.userId.ifBlank { "HOME" }}'.", false)
                onShowStatus("Sincronizado: ${pulled.size} arq.")
            }.onFailure { err ->
                onLog("[Sync Railway] Erro ao listar arquivos: ${err.message}", true)
                onShowStatus("Erro na sincronização")
            }
            _state.update { it.copy(isSyncingFiles = false) }
        }
    }

    fun dispose() {
        manualDisconnect = true
        reconnectJob?.cancel()
        wsClient.disconnect()
    }

    private suspend fun handleWsEvent(event: TerminalWsEvent) {
        when (event) {
            TerminalWsEvent.SocketOpened -> {
                reconnectAttempt = 0
                _state.update { it.copy(connectionState = ConnectionState.CONNECTED, connectionError = null) }
                onLog("[Linux Railway] WebSocket conectado.", false)

                val st = _state.value
                val existingWithRemote = st.sessions.filter { it.remoteSessionId != null }
                if (existingWithRemote.isNotEmpty()) {
                    existingWithRemote.forEach { s ->
                        wsClient.sendReconnect(s.remoteSessionId!!)
                    }
                } else {
                    createNewSession()
                }
            }

            is TerminalWsEvent.SessionStateChanged -> {
                when (event.state) {
                    "qemu_stopped" -> onLog("[Ubuntu VM] VM desligada.", false)
                    "ready" -> {
                        val sid = event.sessionId ?: return
                        _state.update { st ->
                            val alreadyMapped = st.sessions.any { it.remoteSessionId == sid }
                            val updated = if (alreadyMapped) {
                                st.sessions.map {
                                    if (it.remoteSessionId == sid) it.copy(isReady = true, isExited = false) else it
                                }
                            } else {
                                // Bind first pending session without remoteSessionId
                                var bound = false
                                st.sessions.map { s ->
                                    if (!bound && s.remoteSessionId == null) {
                                        bound = true
                                        s.copy(remoteSessionId = sid, isReady = true, isExited = false)
                                    } else s
                                }
                            }
                            st.copy(sessions = updated)
                        }
                    }
                    "not_found" -> {
                        if (event.sessionId != null) {
                            wsClient.sendCreateSession(80, 24, if (_state.value.useQemuGuest) "qemu" else "host")
                        }
                    }
                    "exited" -> {
                        val sid = event.sessionId ?: return
                        _state.update { st ->
                            st.copy(
                                sessions = st.sessions.map { s ->
                                    if (s.remoteSessionId == sid) {
                                        s.copy(
                                            isExited = true,
                                            exitCode = event.exitCode,
                                            rawOutput = s.rawOutput + "\r\n[Processo encerrado com código ${event.exitCode ?: 0}]\r\n"
                                        )
                                    } else s
                                }
                            )
                        }
                    }
                }
            }

            is TerminalWsEvent.Output -> {
                _state.update { st ->
                    st.copy(
                        sessions = st.sessions.map { s ->
                            if (s.remoteSessionId == event.sessionId) {
                                val next = (s.rawOutput + event.data).let { buf ->
                                    if (buf.length > outputLimitChars) buf.takeLast(outputLimitChars) else buf
                                }
                                s.copy(rawOutput = next)
                            } else s
                        }
                    )
                }
            }

            is TerminalWsEvent.ServerError -> {
                onLog("[Linux Railway] Erro: ${event.message}", true)
                _state.update { it.copy(connectionError = event.message) }
            }

            is TerminalWsEvent.SocketClosed -> {
                if (!manualDisconnect && _state.value.config.autoReconnect) {
                    scheduleReconnect("Conexão encerrada (${event.code}).")
                } else {
                    _state.update { it.copy(connectionState = ConnectionState.DISCONNECTED) }
                }
            }

            is TerminalWsEvent.SocketFailed -> {
                onLog("[Linux Railway] ${event.error}", true)
                if (!manualDisconnect && _state.value.config.autoReconnect) {
                    scheduleReconnect(event.error)
                } else {
                    _state.update {
                        it.copy(connectionState = ConnectionState.ERROR, connectionError = event.error)
                    }
                }
            }

            TerminalWsEvent.Pong -> Unit
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (reconnectAttempt >= 6) {
            _state.update {
                it.copy(
                    connectionState = ConnectionState.ERROR,
                    connectionError = "$reason Máximo de tentativas de reconexão atingido."
                )
            }
            return
        }
        val backoffMs = minOf(15_000L, 1_000L shl reconnectAttempt)
        reconnectAttempt++
        _state.update {
            it.copy(
                connectionState = ConnectionState.RECONNECTING,
                connectionError = "$reason Tentando reconectar (${reconnectAttempt}/6)..."
            )
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!manualDisconnect) {
                wsClient.connect(_state.value.config)
            }
        }
    }
}
