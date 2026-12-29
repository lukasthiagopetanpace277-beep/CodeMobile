package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.terminal.AnsiParser
import com.example.terminal.ConnectionState
import com.example.terminal.RemoteTerminalConfig
import com.example.terminal.RemoteTerminalSession
import com.example.terminal.TerminalRendererMode
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.json.JSONObject

@Composable
fun RemoteTerminalView(
    config: RemoteTerminalConfig,
    connectionState: ConnectionState,
    connectionError: String?,
    sessions: List<RemoteTerminalSession>,
    activeSessionId: String?,
    isSyncingFiles: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenConfig: () -> Unit,
    onNewSession: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onSendInput: (String, String) -> Unit,
    onResize: (String, Int, Int) -> Unit,
    onSyncWorkspace: () -> Unit,
    onFallbackToNative: () -> Unit,
    onSignIn: () -> Unit = onOpenConfig,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val clipboard = LocalClipboardManager.current
    val activeSession = sessions.firstOrNull { it.localId == activeSessionId } ?: sessions.firstOrNull()
    var inputText by remember { mutableStateOf("") }
    var historyIdx by remember(activeSession?.localId) { mutableStateOf(-1) }

    val statusColor = when (connectionState) {
        ConnectionState.CONNECTED -> p.success
        ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> p.warning
        ConnectionState.ERROR -> p.error
        ConnectionState.DISCONNECTED -> p.textMuted
    }

    Column(modifier = modifier.fillMaxSize().background(p.panelBg)) {
        // Multi-session tabs & connection status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(p.titleBarBg)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (sessions.isEmpty()) {
                    Text(
                        text = connectionState.label,
                        color = p.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = InterFontFamily
                    )
                } else {
                    sessions.forEach { session ->
                        val selected = session.localId == activeSession?.localId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (selected) p.listSelected else p.panelBg)
                                .clickable { onSelectSession(session.localId) }
                                .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = session.title,
                                color = if (selected) p.textPrimary else p.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(20.dp)
                                    .clickable { onCloseSession(session.localId) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Close, "Fechar terminal", tint = p.textMuted, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }

            if (connectionState == ConnectionState.CONNECTED) {
                IconButton(onClick = onSyncWorkspace, enabled = !isSyncingFiles) {
                    Icon(
                        Icons.Filled.Sync,
                        "Sincronizar arquivos com servidor Linux",
                        tint = if (isSyncingFiles) p.accent else p.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onNewSession, modifier = Modifier.testTag("new_remote_terminal_button")) {
                    Icon(Icons.Filled.Add, "Novo Terminal Linux", tint = p.textPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDisconnect) {
                    Icon(Icons.Filled.PowerSettingsNew, "Desconectar", tint = p.error, modifier = Modifier.size(16.dp))
                }
            }
            IconButton(onClick = onOpenConfig, modifier = Modifier.testTag("remote_terminal_config_button")) {
                Icon(Icons.Filled.Settings, "Configurar Railway", tint = p.textSecondary, modifier = Modifier.size(17.dp))
            }
        }
        HorizontalDivider(color = p.border)

        if (connectionState != ConnectionState.CONNECTED || activeSession == null) {
            // Honest onboarding / reconnect state when Railway server isn't connected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when {
                            connectionState == ConnectionState.CONNECTING -> "Conectando ao servidor Linux..."
                            connectionState == ConnectionState.RECONNECTING -> "Reconectando à sessão PTY..."
                            !config.isConfigured -> "Faça login para usar o Terminal Linux"
                            else -> "Terminal Linux desconectado (${config.userId})"
                        },
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = connectionError
                            ?: if (!config.isConfigured) {
                                "Cada conta inicia automaticamente uma sessão Bash/Zsh real com seu próprio usuário Linux isolado na Railway."
                            } else {
                                "Toque em Conectar para retomar sua sessão autenticada (${config.userId})."
                            },
                        color = if (connectionError != null) p.error else p.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!config.isConfigured) {
                            Button(
                                onClick = onSignIn,
                                colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                            ) {
                                Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Entrar / Criar Conta", fontSize = 12.sp)
                            }
                        } else if (connectionState != ConnectionState.CONNECTING) {
                            Button(
                                onClick = onConnect,
                                colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)
                            ) {
                                Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Conectar", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(onClick = onOpenConfig) {
                            Icon(Icons.Filled.Settings, null, tint = p.textSecondary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Configurar", color = p.textPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
            return@Column
        }

        if (config.serverUrl.contains("ubuntu-2604-1-x64-production.up.railway.app", ignoreCase = true)) {
            Text(
                text = "Node.js e npm já estão instalados neste servidor: use node --version e npm --version. O usuário Linux do CodeMobile não possui privilégios sudo; instalações do sistema são administradas pelo servidor.",
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.titleBarBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                color = p.textSecondary,
                fontFamily = InterFontFamily,
                fontSize = 10.sp,
                lineHeight = 13.sp
            )
        }

        // Real PTY output viewport (Native ANSI by default, optional xterm WebView bridge)
        if (config.rendererMode == TerminalRendererMode.XTERM_WEBVIEW) {
            XtermBridgeViewport(
                rawOutput = activeSession.rawOutput,
                sessionKey = activeSession.localId,
                onInput = { data -> onSendInput(activeSession.localId, data) },
                onResize = { cols, rows -> onResize(activeSession.localId, cols, rows) },
                onFallback = onFallbackToNative,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            NativeAnsiViewport(
                rawOutput = activeSession.rawOutput,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }

        // Mobile Linux special keys bar
        HorizontalDivider(color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(p.titleBarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val keys = listOf(
                "Ctrl+C" to "\u0003",
                "Ctrl+D" to "\u0004",
                "Ctrl+Z" to "\u001A",
                "Ctrl+L" to "\u000C",
                "TAB" to "\t",
                "ESC" to "\u001B",
                "↑" to "\u001B[A",
                "↓" to "\u001B[B",
                "←" to "\u001B[D",
                "→" to "\u001B[C",
                "|" to "|",
                "/" to "/",
                "~" to "~",
                "-" to "-"
            )
            keys.forEach { (label, seq) ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(p.inputBg)
                        .clickable {
                            when (label) {
                                "↑" -> {
                                    val hist = activeSession.commandHistory
                                    if (hist.isNotEmpty()) {
                                        val next = (historyIdx + 1).coerceAtMost(hist.lastIndex)
                                        historyIdx = next
                                        inputText = hist[hist.lastIndex - next]
                                    } else {
                                        onSendInput(activeSession.localId, seq)
                                    }
                                }
                                "↓" -> {
                                    val hist = activeSession.commandHistory
                                    if (historyIdx > 0) {
                                        historyIdx--
                                        inputText = hist[hist.lastIndex - historyIdx]
                                    } else {
                                        historyIdx = -1
                                        inputText = ""
                                    }
                                }
                                else -> onSendInput(activeSession.localId, seq)
                            }
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (label == "Ctrl+C") p.error else p.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(p.inputBg)
                    .clickable {
                        val plain = AnsiParser.normalizeTerminalBuffer(activeSession.rawOutput)
                            .replace(Regex("""\u001B\[[0-9;]*m"""), "")
                        clipboard.setText(AnnotatedString(plain))
                    }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ContentCopy, "Copiar saída", tint = p.textSecondary, modifier = Modifier.size(13.dp))
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(p.inputBg)
                    .clickable {
                        clipboard.getText()?.text?.let { pasted ->
                            inputText += pasted
                        }
                    }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ContentPaste, "Colar", tint = p.textSecondary, modifier = Modifier.size(13.dp))
            }
        }

        // Command input bar (forwards real input + newline to PTY stdin)
        HorizontalDivider(color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.sidebarBg)
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$",
                color = p.success,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Spacer(Modifier.width(6.dp))
            BasicTextField(
                value = inputText,
                onValueChange = { inputText = it },
                singleLine = true,
                textStyle = TextStyle(color = p.textPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        onSendInput(activeSession.localId, inputText + "\r")
                        inputText = ""
                        historyIdx = -1
                    }
                ),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                "Enviar comando para Bash Linux...",
                                color = p.textMuted,
                                fontSize = 11.5.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).testTag("remote_terminal_input")
            )
            IconButton(
                onClick = {
                    onSendInput(activeSession.localId, inputText + "\r")
                    inputText = ""
                    historyIdx = -1
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "Enviar para PTY", tint = p.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun NativeAnsiViewport(
    rawOutput: String,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    val scroll = rememberScrollState()
    val styled = remember(rawOutput, p.textPrimary) {
        AnsiParser.toAnnotatedString(rawOutput, p.textPrimary)
    }
    val blinkTransition = rememberInfiniteTransition(label = "cursor_blink")
    val cursorAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "cursor_alpha"
    )

    LaunchedEffect(styled.length) {
        scroll.scrollTo(scroll.maxValue)
    }

    Box(
        modifier = modifier
            .background(p.editorBg)
            .verticalScroll(scroll)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        SelectionContainer {
            Column {
                Text(
                    text = styled,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(7.dp)
                        .height(13.dp)
                        .alpha(cursorAlpha)
                        .background(p.accent)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun XtermBridgeViewport(
    rawOutput: String,
    sessionKey: String,
    onInput: (String) -> Unit,
    onResize: (Int, Int) -> Unit,
    onFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnInput by rememberUpdatedState(onInput)
    val currentOnResize by rememberUpdatedState(onResize)
    val currentOnFallback by rememberUpdatedState(onFallback)
    var lastWrittenLen by remember(sessionKey) { mutableStateOf(0) }
    var isReady by remember(sessionKey) { mutableStateOf(false) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onInput(data: String) {
                            currentOnInput(data)
                        }

                        @JavascriptInterface
                        fun onResize(cols: Int, rows: Int) {
                            currentOnResize(cols, rows)
                        }

                        @JavascriptInterface
                        fun onReady() {
                            post { isReady = true }
                        }
                    },
                    "AndroidTerminal"
                )
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        view?.let { destroySafely(it) }
                        currentOnFallback()
                        return true
                    }
                }
                loadUrl("file:///android_asset/xterm/index.html")
            }
        },
        update = { webView ->
            if (!isReady) return@AndroidView
            if (rawOutput.length < lastWrittenLen) {
                webView.evaluateJavascript("window.TermBridge && window.TermBridge.clear();", null)
                lastWrittenLen = 0
            }
            if (rawOutput.length > lastWrittenLen) {
                val delta = rawOutput.substring(lastWrittenLen)
                lastWrittenLen = rawOutput.length
                val escaped = JSONObject.quote(delta)
                webView.evaluateJavascript("window.TermBridge && window.TermBridge.write($escaped);", null)
            }
        },
        onRelease = { webView ->
            destroySafely(webView)
        }
    )
}

private fun destroySafely(webView: WebView) {
    runCatching {
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeAllViews()
        webView.destroy()
    }
}
