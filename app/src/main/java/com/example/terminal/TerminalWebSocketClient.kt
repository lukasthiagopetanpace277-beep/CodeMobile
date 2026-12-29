package com.example.terminal

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TerminalWebSocketClient(
    private val onEvent: (TerminalWsEvent) -> Unit
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Keep WebSocket open
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null

    fun connect(config: RemoteTerminalConfig): Boolean {
        val wsUrl = config.resolvedWsUrl() ?: run {
            onEvent(TerminalWsEvent.SocketFailed("URL inválida. Use wss://seu-servidor.up.railway.app"))
            return false
        }
        if (config.authToken.isBlank()) {
            onEvent(TerminalWsEvent.SocketFailed("Faça login para iniciar uma sessão no terminal Linux."))
            return false
        }

        disconnect()

        val request = Request.Builder()
            .url(wsUrl)
            .addHeader("Authorization", "Bearer ${config.authToken.trim()}")
            .build()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onEvent(TerminalWsEvent.SocketOpened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseServerMessage(text)?.let(onEvent)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onEvent(TerminalWsEvent.SocketClosed(code, reason))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = when (response?.code) {
                    401 -> "Sessão expirada ou inválida (401). Faça login novamente."
                    403 -> "Acesso recusado pelo servidor (403 Forbidden)."
                    else -> t.message ?: "Falha na conexão WebSocket."
                }
                onEvent(TerminalWsEvent.SocketFailed(msg))
            }
        })
        return true
    }

    fun sendCreateSession(cols: Int, rows: Int, target: String = "host"): Boolean {
        val payload = JSONObject()
            .put("type", "create_session")
            .put("cols", cols)
            .put("rows", rows)
            .put("target", if (target == "qemu") "qemu" else "host")
        return sendRaw(payload)
    }

    fun sendStopQemu(): Boolean = sendRaw(JSONObject().put("type", "stop_qemu"))

    fun sendReconnect(sessionId: String): Boolean {
        val payload = JSONObject()
            .put("type", "reconnect")
            .put("sessionId", sessionId)
        return sendRaw(payload)
    }

    fun sendInput(sessionId: String, data: String): Boolean {
        val payload = JSONObject()
            .put("type", "input")
            .put("sessionId", sessionId)
            .put("data", data)
        return sendRaw(payload)
    }

    fun sendResize(sessionId: String, cols: Int, rows: Int): Boolean {
        val payload = JSONObject()
            .put("type", "resize")
            .put("sessionId", sessionId)
            .put("cols", cols)
            .put("rows", rows)
        return sendRaw(payload)
    }

    fun sendCloseSession(sessionId: String): Boolean {
        val payload = JSONObject()
            .put("type", "close_session")
            .put("sessionId", sessionId)
        return sendRaw(payload)
    }

    fun sendPing(): Boolean = sendRaw(JSONObject().put("type", "ping"))

    fun disconnect() {
        runCatching { webSocket?.close(1000, "Client disconnected") }
        webSocket = null
    }

    private fun sendRaw(json: JSONObject): Boolean {
        val ws = webSocket ?: return false
        return ws.send(json.toString())
    }

    companion object {
        fun parseServerMessage(raw: String): TerminalWsEvent? {
            return runCatching {
                val obj = JSONObject(raw)
                when (obj.optString("type")) {
                    "output" -> {
                        val sid = obj.optString("sessionId")
                        val data = obj.optString("data")
                        if (sid.isNotEmpty()) TerminalWsEvent.Output(sid, data) else null
                    }
                    "session_state" -> TerminalWsEvent.SessionStateChanged(
                        sessionId = obj.optString("sessionId").takeIf { it.isNotEmpty() },
                        state = obj.optString("state"),
                        message = obj.optString("message").takeIf { it.isNotEmpty() },
                        exitCode = if (obj.has("exitCode") && !obj.isNull("exitCode")) obj.optInt("exitCode") else null
                    )
                    "error" -> TerminalWsEvent.ServerError(
                        sessionId = obj.optString("sessionId").takeIf { it.isNotEmpty() },
                        message = obj.optString("message", "Erro desconhecido no servidor.")
                    )
                    "pong" -> TerminalWsEvent.Pong
                    else -> null
                }
            }.getOrNull()
        }
    }
}
