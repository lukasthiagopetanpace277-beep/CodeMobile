package com.example.auth

import com.example.terminal.RemoteTerminalConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AuthApiException(val statusCode: Int, override val message: String) : Exception(message)

class AuthApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun checkBootstrapStatus(serverUrl: String): Result<BootstrapStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val req = Request.Builder()
                .url("$base/api/auth/bootstrap-status")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val detail = extractError(body, "Servidor indisponível (HTTP ${res.code}).")
                    throw AuthApiException(res.code, formatHttpError(res.code, detail))
                }
                parseBootstrapStatus(JSONObject(body))
            }
        }
    }

    suspend fun register(
        serverUrl: String,
        username: String,
        email: String,
        password: String,
        displayName: String,
        rememberMe: Boolean,
        shell: String = "/bin/bash"
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val payload = JSONObject()
                .put("username", username.trim())
                .put("email", email.trim())
                .put("password", password)
                .put("displayName", displayName.trim().ifBlank { username.trim() })
                .put("rememberMe", rememberMe)
                .put("shell", shell)
            val req = Request.Builder()
                .url("$base/api/auth/register")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Erro ao criar conta (HTTP ${res.code})."))
                }
                parseAuthSession(JSONObject(body))
            }
        }
    }

    suspend fun login(
        serverUrl: String,
        identifier: String,
        password: String,
        rememberMe: Boolean
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val payload = JSONObject()
                .put("identifier", identifier.trim())
                .put("password", password)
                .put("rememberMe", rememberMe)
            val req = Request.Builder()
                .url("$base/api/auth/login")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Credenciais inválidas."))
                }
                parseAuthSession(JSONObject(body))
            }
        }
    }

    suspend fun logout(serverUrl: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val req = Request.Builder()
                .url("$base/api/auth/logout")
                .addHeader("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { _ -> }
        }
    }

    suspend fun fetchMe(serverUrl: String, token: String): Result<Pair<AuthUser, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val req = Request.Builder()
                .url("$base/api/auth/me")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Sessão expirada."))
                }
                val json = JSONObject(body)
                val user = parseAuthUser(json.getJSONObject("user"))
                val expiresAt = json.optJSONObject("session")?.optLong("expiresAt", 0L) ?: 0L
                user to expiresAt
            }
        }
    }

    suspend fun refreshSession(serverUrl: String, token: String): Result<Pair<AuthUser, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = requireBaseUrl(serverUrl)
                val req = Request.Builder()
                    .url("$base/api/auth/refresh")
                    .addHeader("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw AuthApiException(res.code, extractError(body, "Não foi possível renovar a sessão."))
                    }
                    val json = JSONObject(body)
                    parseAuthUser(json.getJSONObject("user")) to json.optLong("expiresAt", 0L)
                }
            }
        }

    suspend fun updateProfile(
        serverUrl: String,
        token: String,
        displayName: String,
        shell: String
    ): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val payload = JSONObject()
                .put("displayName", displayName.trim())
                .put("shell", shell)
            val req = Request.Builder()
                .url("$base/api/auth/me")
                .addHeader("Authorization", "Bearer $token")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Falha ao atualizar perfil."))
                }
                parseAuthUser(JSONObject(body).getJSONObject("user"))
            }
        }
    }

    suspend fun changePassword(
        serverUrl: String,
        token: String,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val payload = JSONObject()
                .put("currentPassword", currentPassword)
                .put("newPassword", newPassword)
            val req = Request.Builder()
                .url("$base/api/auth/me/password")
                .addHeader("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Erro ao alterar senha."))
                }
            }
        }
    }

    suspend fun listAdminUsers(serverUrl: String, token: String): Result<List<AuthUser>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = requireBaseUrl(serverUrl)
                val req = Request.Builder()
                    .url("$base/api/admin/users")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw AuthApiException(res.code, extractError(body, "Sem permissão administrativa."))
                    }
                    val arr = JSONObject(body).getJSONArray("users")
                    buildList {
                        for (i in 0 until arr.length()) {
                            add(parseAuthUser(arr.getJSONObject(i)))
                        }
                    }
                }
            }
        }

    suspend fun updateAdminUser(
        serverUrl: String,
        token: String,
        targetUserId: String,
        role: UserRole? = null,
        disabled: Boolean? = null
    ): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val payload = JSONObject()
            if (role != null) payload.put("role", role.raw)
            if (disabled != null) payload.put("disabled", disabled)
            val req = Request.Builder()
                .url("$base/api/admin/users/$targetUserId")
                .addHeader("Authorization", "Bearer $token")
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Falha ao atualizar usuário."))
                }
                parseAuthUser(JSONObject(body).getJSONObject("user"))
            }
        }
    }

    suspend fun forceKillUserSessions(
        serverUrl: String,
        token: String,
        targetUserId: String
    ): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = requireBaseUrl(serverUrl)
            val req = Request.Builder()
                .url("$base/api/admin/users/$targetUserId/sessions")
                .addHeader("Authorization", "Bearer $token")
                .delete()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw AuthApiException(res.code, extractError(body, "Falha ao encerrar sessões."))
                }
                val json = JSONObject(body)
                json.optInt("revokedSessions", 0) to json.optInt("closedTerminals", 0)
            }
        }
    }

    private fun requireBaseUrl(rawUrl: String): String =
        RemoteTerminalConfig.normalizeHttpBaseUrl(rawUrl)
            ?: throw AuthApiException(0, "URL inválida. Use https://seu-app.up.railway.app (ou http://localhost apenas em dev).")

    private fun extractError(body: String, fallback: String): String =
        parseErrorBody(body, fallback)

    private fun formatHttpError(code: Int, detail: String): String = formatStatusError(code, detail)

    companion object {
        fun parseErrorBody(body: String, fallback: String): String =
            runCatching {
                val json = JSONObject(body)
                json.optString("error")
                    .ifBlank { json.optString("message") }
                    .ifBlank { fallback }
            }.getOrDefault(fallback)

        fun formatStatusError(code: Int, detail: String): String = when (code) {
            502 -> "Servidor não respondeu na Railway (HTTP 502: $detail). Verifique se o backend terminal-backend está ativo e escutando na porta PORT configurada no domínio."
            503 -> "Serviço temporariamente indisponível (HTTP 503: $detail)."
            504 -> "Tempo esgotado no servidor (HTTP 504: $detail)."
            404 -> "Rota /api/auth/bootstrap-status não encontrada (HTTP 404). Confirme se o serviço publicado é o terminal-backend."
            else -> detail
        }

        fun parseBootstrapStatus(json: JSONObject): BootstrapStatus = BootstrapStatus(
            needsSetup = json.optBoolean("needsSetup", false),
            registrationEnabled = json.optBoolean("registrationEnabled", true)
        )

        fun parseAuthUser(json: JSONObject): AuthUser = AuthUser(
            id = json.getString("id"),
            username = json.getString("username"),
            email = json.optString("email", ""),
            displayName = json.optString("displayName", json.getString("username")),
            role = UserRole.fromRaw(json.optString("role", "user")),
            linuxUsername = json.optString("linuxUsername", ""),
            homeDir = json.optString("homeDir", ""),
            shell = json.optString("shell", "/bin/bash"),
            uid = if (json.has("uid") && !json.isNull("uid")) json.optInt("uid") else null,
            gid = if (json.has("gid") && !json.isNull("gid")) json.optInt("gid") else null,
            osProvisioned = json.optBoolean("osProvisioned", false),
            disabled = json.optBoolean("disabled", false),
            activeTerminals = json.optInt("activeTerminals", 0),
            activeLoginSessions = json.optInt("activeLoginSessions", 0)
        )

        fun parseAuthSession(json: JSONObject): AuthSession = AuthSession(
            token = json.getString("token"),
            sessionId = json.optString("sessionId", ""),
            expiresAt = json.optLong("expiresAt", 0L),
            user = parseAuthUser(json.getJSONObject("user"))
        )
    }
}
