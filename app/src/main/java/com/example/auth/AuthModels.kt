package com.example.auth

import com.example.terminal.RemoteTerminalConfig

enum class UserRole(val raw: String, val label: String) {
    ADMIN("admin", "Administrador"),
    USER("user", "Usuário");

    companion object {
        fun fromRaw(value: String?): UserRole =
            if (value.equals("admin", ignoreCase = true)) ADMIN else USER
    }
}

enum class AuthMode {
    LOGIN,
    REGISTER
}

data class AuthUser(
    val id: String,
    val username: String,
    val email: String,
    val displayName: String,
    val role: UserRole,
    val linuxUsername: String,
    val homeDir: String,
    val shell: String,
    val uid: Int? = null,
    val gid: Int? = null,
    val osProvisioned: Boolean = false,
    val disabled: Boolean = false,
    val activeTerminals: Int = 0,
    val activeLoginSessions: Int = 0
) {
    val initials: String
        get() = displayName
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { username.take(2).uppercase() }

    val shellLabel: String
        get() = if (shell.contains("zsh", ignoreCase = true)) "Zsh" else "Bash"
}

data class BootstrapStatus(
    val needsSetup: Boolean,
    val registrationEnabled: Boolean
)

data class AuthSession(
    val token: String,
    val sessionId: String,
    val expiresAt: Long,
    val user: AuthUser
)

data class AuthUiState(
    val isInitializing: Boolean = true,
    val isAuthenticated: Boolean = false,
    val isOfflineMode: Boolean = false,
    val isSubmitting: Boolean = false,
    val isCheckingServer: Boolean = false,
    val serverUrl: String = RemoteTerminalConfig.DEFAULT_SERVER_URL,
    val lastUsername: String = "",
    val authMode: AuthMode = AuthMode.LOGIN,
    val needsSetup: Boolean = false,
    val registrationEnabled: Boolean = true,
    val currentUser: AuthUser? = null,
    val sessionToken: String? = null,
    val sessionExpiresAt: Long = 0L,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val showAccountDialog: Boolean = false,
    val isLoadingAdminUsers: Boolean = false,
    val adminUsers: List<AuthUser> = emptyList(),
    val isUpdatingProfile: Boolean = false,
    val isChangingPassword: Boolean = false,
    val accountFeedback: String? = null,
    val accountFeedbackIsError: Boolean = false
)
