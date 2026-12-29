package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.terminal.HealthCheckResult
import com.example.terminal.RemoteTerminalConfig
import com.example.terminal.TerminalRendererMode
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun TerminalConnectionDialog(
    initialConfig: RemoteTerminalConfig,
    isTesting: Boolean,
    healthResult: HealthCheckResult?,
    onTestConnection: (RemoteTerminalConfig) -> Unit,
    onSaveAndConnect: (RemoteTerminalConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val p = IdeTheme.palette
    var serverUrl by remember { mutableStateOf(initialConfig.serverUrl) }
    var rendererMode by remember { mutableStateOf(initialConfig.rendererMode) }
    var autoReconnect by remember { mutableStateOf(initialConfig.autoReconnect) }

    val draft = initialConfig.copy(
        serverUrl = serverUrl.trim(),
        rendererMode = rendererMode,
        autoReconnect = autoReconnect
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = p.textPrimary,
        unfocusedTextColor = p.textPrimary,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.border,
        focusedLabelColor = p.accent,
        unfocusedLabelColor = p.textSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.commandPaletteBg,
        title = {
            Text(
                text = "Terminal Linux (Railway)",
                color = p.textPrimary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initialConfig.userId.isNotBlank()) {
                        "Autenticação vinculada à sua conta Linux: ${initialConfig.userId} (${initialConfig.projectId})."
                    } else {
                        "Conecte ao backend Node.js + node-pty implantado na Railway (pasta /terminal-backend)."
                    },
                    color = p.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("URL do Servidor (WSS / HTTPS)") },
                    placeholder = { Text(RemoteTerminalConfig.DEFAULT_SERVER_URL, color = p.textMuted) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("railway_url_input")
                )

                Text(
                    text = "Renderizador do Terminal",
                    color = p.textSecondary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
                TerminalRendererMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { rendererMode = mode }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = rendererMode == mode,
                            onClick = { rendererMode = mode },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textMuted)
                        )
                        Text(
                            text = mode.label,
                            color = p.textPrimary,
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Reconexão automática",
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp
                    )
                    Switch(
                        checked = autoReconnect,
                        onCheckedChange = { autoReconnect = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent)
                    )
                }

                if (healthResult != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (healthResult.ok) p.diffAddedBg else p.diffRemovedBg)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (healthResult.ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = if (healthResult.ok) p.success else p.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = healthResult.message,
                            color = p.textPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onTestConnection(draft) },
                    enabled = !isTesting && draft.resolvedHttpBaseUrl() != null,
                    modifier = Modifier.fillMaxWidth().testTag("railway_test_button")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = p.accent)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Testar /health", color = p.textPrimary, fontFamily = InterFontFamily)
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAndConnect(draft) },
                enabled = draft.resolvedHttpBaseUrl() != null,
                colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                modifier = Modifier.testTag("railway_connect_button")
            ) {
                Text("Salvar", fontFamily = InterFontFamily)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = p.textSecondary)
            }
        }
    )
}
