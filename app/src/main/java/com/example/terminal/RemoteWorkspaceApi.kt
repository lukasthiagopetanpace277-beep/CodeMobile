package com.example.terminal

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class RemoteWorkspaceApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(config: RemoteTerminalConfig): HealthCheckResult = withContext(Dispatchers.IO) {
        val base = config.resolvedHttpBaseUrl()
            ?: return@withContext HealthCheckResult(false, "URL inválida. Use https://... ou wss://...")
        val req = Request.Builder().url("$base/health").get().build()
        runCatching {
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@use HealthCheckResult(false, "Servidor retornou HTTP ${res.code}.")
                }
                val json = JSONObject(body)
                val sessions = json.optInt("activeSessions", 0)
                val needsSetup = json.optBoolean("needsSetup", false)
                val usersCount = json.optInt("usersCount", 0)
                if (needsSetup) {
                    HealthCheckResult(true, "Servidor online (aguardando criação do administrador).", sessions)
                } else {
                    HealthCheckResult(true, "Servidor online ($usersCount conta(s), $sessions PTY ativo(s)).", sessions)
                }
            }
        }.getOrElse { err ->
            HealthCheckResult(false, err.message ?: "Não foi possível conectar ao servidor.")
        }
    }

    suspend fun listFiles(config: RemoteTerminalConfig): Result<List<RemoteFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.resolvedHttpBaseUrl() ?: error("URL inválida")
            val req = Request.Builder()
                .url("$base/api/fs/list")
                .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${extractError(body)}")
                val arr = JSONObject(body).getJSONArray("entries")
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            RemoteFileEntry(
                                path = obj.getString("path"),
                                name = obj.getString("name"),
                                isDirectory = obj.getBoolean("isDirectory"),
                                sizeBytes = obj.optLong("sizeBytes", 0L),
                                depth = obj.optInt("depth", 0)
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun readFile(config: RemoteTerminalConfig, relPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.resolvedHttpBaseUrl() ?: error("URL inválida")
            val url = "$base/api/fs/read".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("path", relPath)
                .build()
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}: ${extractError(body)}")
                JSONObject(body).getString("content")
            }
        }
    }

    suspend fun writeFile(config: RemoteTerminalConfig, relPath: String, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = config.resolvedHttpBaseUrl() ?: error("URL inválida")
                val payload = JSONObject()
                    .put("path", relPath)
                    .put("content", content)
                val req = Request.Builder()
                    .url("$base/api/fs/write")
                    .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${extractError(res.body?.string().orEmpty())}")
                }
            }
        }

    suspend fun mkdir(config: RemoteTerminalConfig, relPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.resolvedHttpBaseUrl() ?: error("URL inválida")
            val payload = JSONObject()
                .put("path", relPath)
            val req = Request.Builder()
                .url("$base/api/fs/mkdir")
                .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}: ${extractError(res.body?.string().orEmpty())}")
            }
        }
    }

    suspend fun deleteEntry(config: RemoteTerminalConfig, relPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = config.resolvedHttpBaseUrl() ?: error("URL inválida")
            val url = "$base/api/fs/delete".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("path", relPath)
                .build()
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
                .delete()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}: ${extractError(res.body?.string().orEmpty())}")
            }
        }
    }

    private fun extractError(body: String): String =
        runCatching {
            val json = JSONObject(body)
            json.optString("error")
                .ifBlank { json.optString("message") }
                .ifBlank { body.take(120) }
        }.getOrDefault(body.take(120))
}
