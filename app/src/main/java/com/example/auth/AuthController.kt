package com.example.auth

import android.content.Context
import com.example.terminal.RemoteTerminalConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthController(
    context: Context,
    private val scope: CoroutineScope,
    private val onAuthenticated: (serverUrl: String, token: String, user: AuthUser) -> Unit,
    private val onLoggedOut: () -> Unit,
    private val onShowStatus: (String) -> Unit
) {
    private val store = AuthSessionStore(context)
    private val api = AuthApiClient()

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        restoreInitialState()
    }

    private fun restoreInitialState() {
        val saved = store.load()
        _state.update {
            it.copy(
                serverUrl = saved.serverUrl,
                lastUsername = saved.lastUsername,
                isOfflineMode = saved.offlineMode && saved.sessionToken == null
            )
        }

        val token = saved.sessionToken
        if (saved.serverUrl.isNotBlank() && !token.isNullOrBlank()) {
            scope.launch {
                val meRes = api.fetchMe(saved.serverUrl, token)
                meRes.onSuccess { (user, expiresAt) ->
                    _state.update {
                        it.copy(
                            isInitializing = false,
                            isAuthenticated = true,
                            isOfflineMode = false,
                            currentUser = user,
                            sessionToken = token,
                            sessionExpiresAt = expiresAt,
                            errorMessage = null
                        )
                    }
                    onAuthenticated(saved.serverUrl, token, user)
                }.onFailure { err ->
                    val isUnauthorized = err is AuthApiException && (err.statusCode == 401 || err.statusCode == 403)
                    if (isUnauthorized) {
                        store.clearSession()
                    }
                    _state.update {
                        it.copy(
                            isInitializing = false,
                            isAuthenticated = false,
                            sessionToken = null,
                            currentUser = null,
                            errorMessage = if (isUnauthorized) {
                                "Sua sessão expirou. Faça login novamente."
                            } else {
                                "Não foi possível validar sua sessão (${err.message ?: "erro de rede"})."
                            }
                        )
                    }
                }
            }
        } else {
            _state.update { it.copy(isInitializing = false) }
            if (saved.serverUrl.isNotBlank()) {
                checkServer(saved.serverUrl, silent = true)
            }
        }
    }

    fun setAuthMode(mode: AuthMode) {
        _state.update { it.copy(authMode = mode, errorMessage = null, infoMessage = null) }
    }

    fun clearMessages() {
        _state.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun checkServer(rawServerUrl: String, silent: Boolean = false) {
        val cleaned = rawServerUrl.trim()
        if (RemoteTerminalConfig.normalizeHttpBaseUrl(cleaned) == null) {
            if (!silent) {
                _state.update {
                    it.copy(errorMessage = "URL inválida. Use https://seu-app.up.railway.app (ou http://localhost em dev).")
                }
            }
            return
        }
        store.saveServerUrl(cleaned)
        _state.update { it.copy(serverUrl = cleaned, isCheckingServer = !silent, errorMessage = null, infoMessage = null) }
        scope.launch {
            api.checkBootstrapStatus(cleaned).onSuccess { status ->
                _state.update {
                    it.copy(
                        isCheckingServer = false,
                        needsSetup = status.needsSetup,
                        registrationEnabled = status.registrationEnabled,
                        authMode = if (status.needsSetup) AuthMode.REGISTER else it.authMode,
                        infoMessage = when {
                            silent -> null
                            status.needsSetup -> "Servidor online! Crie a conta inicial de administrador."
                            else -> "Servidor online e pronto para login."
                        }
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCheckingServer = false,
                        errorMessage = if (silent) null else (err.message ?: "Não foi possível conectar ao servidor.")
                    )
                }
            }
        }
    }

    fun login(serverUrl: String, identifier: String, password: String, rememberMe: Boolean) {
        val cleanedUrl = serverUrl.trim()
        val cleanedId = identifier.trim()
        if (cleanedUrl.isBlank()) {
            _state.update { it.copy(errorMessage = "Informe a URL do servidor backend na Railway.") }
            return
        }
        if (cleanedId.isBlank() || password.isBlank()) {
            _state.update { it.copy(errorMessage = "Informe usuário/e-mail e senha.") }
            return
        }

        _state.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null, serverUrl = cleanedUrl) }
        scope.launch {
            api.login(cleanedUrl, cleanedId, password, rememberMe).onSuccess { session ->
                store.saveSession(cleanedUrl, session.user.username, session.token, session.expiresAt, rememberMe)
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        isAuthenticated = true,
                        isOfflineMode = false,
                        lastUsername = session.user.username,
                        currentUser = session.user,
                        sessionToken = session.token,
                        sessionExpiresAt = session.expiresAt,
                        needsSetup = false,
                        errorMessage = null,
                        infoMessage = null
                    )
                }
                onAuthenticated(cleanedUrl, session.token, session.user)
                onShowStatus("Conectado como ${session.user.username} (${session.user.linuxUsername})")
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.message ?: "Falha ao autenticar."
                    )
                }
            }
        }
    }

    fun register(
        serverUrl: String,
        username: String,
        email: String,
        displayName: String,
        password: String,
        confirmPassword: String,
        rememberMe: Boolean,
        shell: String = "/bin/bash"
    ) {
        val cleanedUrl = serverUrl.trim()
        if (cleanedUrl.isBlank()) {
            _state.update { it.copy(errorMessage = "Informe a URL do servidor backend na Railway.") }
            return
        }
        if (username.trim().length < 3) {
            _state.update { it.copy(errorMessage = "Nome de usuário deve ter pelo menos 3 caracteres.") }
            return
        }
        if (!email.contains("@")) {
            _state.update { it.copy(errorMessage = "Informe um endereço de e-mail válido.") }
            return
        }
        if (password.length < 8) {
            _state.update { it.copy(errorMessage = "A senha deve ter pelo menos 8 caracteres.") }
            return
        }
        if (password != confirmPassword) {
            _state.update { it.copy(errorMessage = "As senhas não coincidem.") }
            return
        }

        _state.update { it.copy(isSubmitting = true, errorMessage = null, infoMessage = null, serverUrl = cleanedUrl) }
        scope.launch {
            api.register(cleanedUrl, username, email, password, displayName, rememberMe, shell)
                .onSuccess { session ->
                    store.saveSession(cleanedUrl, session.user.username, session.token, session.expiresAt, rememberMe)
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            isAuthenticated = true,
                            isOfflineMode = false,
                            lastUsername = session.user.username,
                            currentUser = session.user,
                            sessionToken = session.token,
                            sessionExpiresAt = session.expiresAt,
                            needsSetup = false,
                            errorMessage = null,
                            infoMessage = null
                        )
                    }
                    onAuthenticated(cleanedUrl, session.token, session.user)
                    onShowStatus("Conta criada: ${session.user.linuxUsername}")
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = err.message ?: "Não foi possível criar a conta."
                        )
                    }
                }
        }
    }

    fun continueOffline() {
        store.setOfflineMode(true)
        _state.update {
            it.copy(
                isOfflineMode = true,
                isAuthenticated = false,
                errorMessage = null,
                infoMessage = null
            )
        }
        onShowStatus("Modo local offline ativo")
    }

    fun openSignInFromOffline() {
        store.setOfflineMode(false)
        _state.update {
            it.copy(
                isOfflineMode = false,
                showAccountDialog = false,
                errorMessage = null,
                infoMessage = null
            )
        }
        val url = _state.value.serverUrl
        if (url.isNotBlank()) {
            checkServer(url, silent = true)
        }
    }

    fun logout() {
        val url = _state.value.serverUrl
        val token = _state.value.sessionToken
        store.clearSession()
        store.setOfflineMode(false)

        if (!token.isNullOrBlank() && url.isNotBlank()) {
            scope.launch {
                api.logout(url, token)
            }
        }

        _state.update {
            it.copy(
                isAuthenticated = false,
                isOfflineMode = false,
                currentUser = null,
                sessionToken = null,
                sessionExpiresAt = 0L,
                showAccountDialog = false,
                adminUsers = emptyList(),
                accountFeedback = null,
                errorMessage = null,
                infoMessage = "Sessão encerrada com segurança."
            )
        }
        onLoggedOut()
        onShowStatus("Você saiu da conta")
    }

    fun openAccountDialog() {
        _state.update { it.copy(showAccountDialog = true, accountFeedback = null, accountFeedbackIsError = false) }
        val user = _state.value.currentUser
        if (user?.role == UserRole.ADMIN) {
            loadAdminUsers()
        }
    }

    fun dismissAccountDialog() {
        _state.update { it.copy(showAccountDialog = false, accountFeedback = null) }
    }

    fun updateProfile(displayName: String, shell: String) {
        val st = _state.value
        val token = st.sessionToken ?: return
        _state.update { it.copy(isUpdatingProfile = true, accountFeedback = null) }
        scope.launch {
            api.updateProfile(st.serverUrl, token, displayName, shell).onSuccess { updated ->
                _state.update {
                    it.copy(
                        isUpdatingProfile = false,
                        currentUser = updated,
                        accountFeedback = "Perfil atualizado. Novos terminais usarão ${updated.shellLabel}.",
                        accountFeedbackIsError = false
                    )
                }
            }.onFailure { err ->
                handlePossibleAuthFailure(err)
                _state.update {
                    it.copy(
                        isUpdatingProfile = false,
                        accountFeedback = err.message ?: "Erro ao atualizar perfil.",
                        accountFeedbackIsError = true
                    )
                }
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmNewPassword: String) {
        if (newPassword.length < 8) {
            _state.update {
                it.copy(accountFeedback = "Nova senha deve ter pelo menos 8 caracteres.", accountFeedbackIsError = true)
            }
            return
        }
        if (newPassword != confirmNewPassword) {
            _state.update {
                it.copy(accountFeedback = "A confirmação da nova senha não coincide.", accountFeedbackIsError = true)
            }
            return
        }
        val st = _state.value
        val token = st.sessionToken ?: return
        _state.update { it.copy(isChangingPassword = true, accountFeedback = null) }
        scope.launch {
            api.changePassword(st.serverUrl, token, currentPassword, newPassword).onSuccess {
                _state.update {
                    it.copy(
                        isChangingPassword = false,
                        accountFeedback = "Senha alterada. Outras sessões foram revogadas.",
                        accountFeedbackIsError = false
                    )
                }
            }.onFailure { err ->
                handlePossibleAuthFailure(err)
                _state.update {
                    it.copy(
                        isChangingPassword = false,
                        accountFeedback = err.message ?: "Falha ao alterar senha.",
                        accountFeedbackIsError = true
                    )
                }
            }
        }
    }

    fun loadAdminUsers() {
        val st = _state.value
        val token = st.sessionToken ?: return
        _state.update { it.copy(isLoadingAdminUsers = true) }
        scope.launch {
            api.listAdminUsers(st.serverUrl, token).onSuccess { list ->
                _state.update { it.copy(isLoadingAdminUsers = false, adminUsers = list) }
            }.onFailure { err ->
                handlePossibleAuthFailure(err)
                _state.update {
                    it.copy(
                        isLoadingAdminUsers = false,
                        accountFeedback = err.message ?: "Erro ao carregar usuários.",
                        accountFeedbackIsError = true
                    )
                }
            }
        }
    }

    fun toggleUserDisabled(target: AuthUser) {
        val st = _state.value
        val token = st.sessionToken ?: return
        scope.launch {
            api.updateAdminUser(st.serverUrl, token, target.id, disabled = !target.disabled)
                .onSuccess { updated ->
                    _state.update {
                        it.copy(
                            adminUsers = it.adminUsers.map { u -> if (u.id == updated.id) updated.copy(activeLoginSessions = u.activeLoginSessions) else u },
                            accountFeedback = if (updated.disabled) "Conta ${updated.username} desativada e sessões encerradas." else "Conta ${updated.username} reativada.",
                            accountFeedbackIsError = false
                        )
                    }
                }.onFailure { err ->
                    _state.update {
                        it.copy(accountFeedback = err.message ?: "Erro ao alterar status.", accountFeedbackIsError = true)
                    }
                }
        }
    }

    fun toggleUserRole(target: AuthUser) {
        val st = _state.value
        val token = st.sessionToken ?: return
        val nextRole = if (target.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
        scope.launch {
            api.updateAdminUser(st.serverUrl, token, target.id, role = nextRole)
                .onSuccess { updated ->
                    _state.update {
                        it.copy(
                            adminUsers = it.adminUsers.map { u -> if (u.id == updated.id) updated.copy(activeLoginSessions = u.activeLoginSessions) else u },
                            accountFeedback = "Papel de ${updated.username} alterado para ${updated.role.label}.",
                            accountFeedbackIsError = false
                        )
                    }
                }.onFailure { err ->
                    _state.update {
                        it.copy(accountFeedback = err.message ?: "Erro ao alterar papel.", accountFeedbackIsError = true)
                    }
                }
        }
    }

    fun forceKillUserSessions(target: AuthUser) {
        val st = _state.value
        val token = st.sessionToken ?: return
        scope.launch {
            api.forceKillUserSessions(st.serverUrl, token, target.id)
                .onSuccess { (revoked, killed) ->
                    _state.update {
                        it.copy(
                            accountFeedback = "${target.username}: $revoked sessão(ões) e $killed terminal(is) encerrados.",
                            accountFeedbackIsError = false
                        )
                    }
                    loadAdminUsers()
                }.onFailure { err ->
                    _state.update {
                        it.copy(accountFeedback = err.message ?: "Erro ao encerrar sessões.", accountFeedbackIsError = true)
                    }
                }
        }
    }

    private fun handlePossibleAuthFailure(err: Throwable) {
        if (err is AuthApiException && err.statusCode == 401) {
            logout()
        }
    }
}
