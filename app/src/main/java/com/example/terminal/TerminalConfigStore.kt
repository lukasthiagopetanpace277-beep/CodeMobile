package com.example.terminal

import android.content.Context

class TerminalConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("codemobile_remote_terminal", Context.MODE_PRIVATE)

    fun load(): RemoteTerminalConfig {
        val rendererName = prefs.getString("renderer_mode", TerminalRendererMode.NATIVE_ANSI.name)
        val renderer = TerminalRendererMode.entries.firstOrNull { it.name == rendererName }
            ?: TerminalRendererMode.NATIVE_ANSI
        return RemoteTerminalConfig(
            serverUrl = prefs.getString("server_url", "") ?: "",
            authToken = "",
            userId = prefs.getString("user_id", "") ?: "",
            projectId = prefs.getString("project_id", "~")?.ifBlank { "~" } ?: "~",
            rendererMode = renderer,
            autoReconnect = prefs.getBoolean("auto_reconnect", true)
        )
    }

    fun save(config: RemoteTerminalConfig) {
        prefs.edit()
            .putString("server_url", config.serverUrl.trim())
            .remove("auth_token")
            .putString("user_id", config.userId.trim())
            .putString("project_id", config.projectId.trim().ifBlank { "~" })
            .putString("renderer_mode", config.rendererMode.name)
            .putBoolean("auto_reconnect", config.autoReconnect)
            .apply()
    }
}
