package com.example.auth

import android.content.Context
import com.example.terminal.RemoteTerminalConfig

data class StoredAuthData(
    val serverUrl: String = RemoteTerminalConfig.DEFAULT_SERVER_URL,
    val lastUsername: String = "",
    val sessionToken: String? = null,
    val sessionExpiresAt: Long = 0L,
    val rememberMe: Boolean = true,
    val offlineMode: Boolean = false
)

class AuthSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("codemobile_auth_session", Context.MODE_PRIVATE)

    fun load(): StoredAuthData {
        val token = prefs.getString("session_token", null)?.takeIf { it.isNotBlank() }
        val expiresAt = prefs.getLong("session_expires_at", 0L)
        return StoredAuthData(
            serverUrl = prefs.getString("server_url", RemoteTerminalConfig.DEFAULT_SERVER_URL)
                ?.ifBlank { RemoteTerminalConfig.DEFAULT_SERVER_URL }
                ?: RemoteTerminalConfig.DEFAULT_SERVER_URL,
            lastUsername = prefs.getString("last_username", "") ?: "",
            sessionToken = token,
            sessionExpiresAt = expiresAt,
            rememberMe = prefs.getBoolean("remember_me", true),
            offlineMode = prefs.getBoolean("offline_mode", false)
        )
    }

    fun saveServerUrl(serverUrl: String) {
        prefs.edit()
            .putString("server_url", serverUrl.trim())
            .apply()
    }

    fun saveSession(
        serverUrl: String,
        username: String,
        token: String,
        expiresAt: Long,
        rememberMe: Boolean
    ) {
        val editor = prefs.edit()
            .putString("server_url", serverUrl.trim())
            .putString("last_username", username.trim())
            .putBoolean("remember_me", rememberMe)
            .putBoolean("offline_mode", false)

        if (rememberMe) {
            editor.putString("session_token", token)
                .putLong("session_expires_at", expiresAt)
        } else {
            editor.remove("session_token")
                .remove("session_expires_at")
        }
        editor.apply()
    }

    fun setOfflineMode(enabled: Boolean) {
        prefs.edit()
            .putBoolean("offline_mode", enabled)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove("session_token")
            .remove("session_expires_at")
            .apply()
    }
}
