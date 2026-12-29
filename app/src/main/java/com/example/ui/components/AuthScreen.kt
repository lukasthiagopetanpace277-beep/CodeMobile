package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.AuthMode
import com.example.auth.AuthUiState
import com.example.terminal.RemoteTerminalConfig
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AuthScreen(
    state: AuthUiState,
    onCheckServer: (String) -> Unit,
    onSwitchMode: (AuthMode) -> Unit,
    onLogin: (serverUrl: String, identifier: String, password: String, rememberMe: Boolean) -> Unit,
    onRegister: (
        serverUrl: String,
        username: String,
        email: String,
        displayName: String,
        password: String,
        confirmPassword: String,
        rememberMe: Boolean,
        shell: String
    ) -> Unit,
    onContinueOffline: () -> Unit
) {
    val p = IdeTheme.palette

    var serverUrl by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var identifier by remember(state.lastUsername) { mutableStateOf(state.lastUsername) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }
    var selectedShell by remember { mutableStateOf("/bin/bash") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = p.textPrimary,
        unfocusedTextColor = p.textPrimary,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.border,
        focusedLabelColor = p.accent,
        unfocusedLabelColor = p.textSecondary,
        focusedContainerColor = p.inputBg,
        unfocusedContainerColor = p.inputBg
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.editorBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(p.sidebarBg)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Brand header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.accentContainer)
                        .border(1.dp, p.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = "CodeMobile Linux",
                        tint = p.accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CodeMobile",
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "IDE & Terminal Linux Autenticado",
                        color = p.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp
                    )
                }
            }

            if (state.needsSetup) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.accentContainer)
                        .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Configuração inicial: a primeira conta criada será Administrador do servidor.",
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            // Server URL + Check button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Servidor Linux (Railway)") },
                    placeholder = { Text(RemoteTerminalConfig.DEFAULT_SERVER_URL, color = p.textMuted, fontSize = 11.5.sp) },
                    leadingIcon = { Icon(Icons.Filled.Dns, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(1f).testTag("auth_server_url_input")
                )
                OutlinedButton(
                    onClick = { onCheckServer(serverUrl) },
                    enabled = !state.isCheckingServer && !state.isSubmitting && serverUrl.isNotBlank(),
                    modifier = Modifier.height(54.dp).testTag("auth_check_server_button")
                ) {
                    if (state.isCheckingServer) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.accent)
                    } else {
                        Text("Verificar", color = p.textPrimary, fontSize = 12.sp, fontFamily = InterFontFamily)
                    }
                }
            }

            // Mode switcher tabs
            val canRegister = state.needsSetup || state.registrationEnabled
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.inputBg)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AuthTabButton(
                    title = "Entrar",
                    selected = state.authMode == AuthMode.LOGIN,
                    onClick = { onSwitchMode(AuthMode.LOGIN) },
                    modifier = Modifier.weight(1f).testTag("auth_tab_login")
                )
                if (canRegister) {
                    AuthTabButton(
                        title = if (state.needsSetup) "Criar Admin" else "Criar conta",
                        selected = state.authMode == AuthMode.REGISTER,
                        onClick = { onSwitchMode(AuthMode.REGISTER) },
                        modifier = Modifier.weight(1f).testTag("auth_tab_register")
                    )
                }
            }

            if (state.authMode == AuthMode.LOGIN) {
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it },
                    label = { Text("Usuário ou e-mail") },
                    leadingIcon = { Icon(Icons.Filled.Person, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("auth_login_identifier_input")
                )
            } else {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Nome de usuário (ex: joao_dev)") },
                    supportingText = {
                        val preview = username.trim().lowercase().replace(Regex("""[^a-z0-9_]"""), "_")
                        if (preview.isNotBlank()) {
                            Text(
                                text = "Identidade Linux: cm_$preview",
                                color = p.accent,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        }
                    },
                    leadingIcon = { Icon(Icons.Filled.Person, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("auth_register_username_input")
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("E-mail") },
                    leadingIcon = { Icon(Icons.Filled.Email, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("auth_register_email_input")
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Nome de exibição (opcional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Preferred Linux shell
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Shell:",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = InterFontFamily
                    )
                    listOf("/bin/bash" to "Bash", "/bin/zsh" to "Zsh").forEach { (path, label) ->
                        val selected = selectedShell == path
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) p.accentContainer else p.inputBg)
                                .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(6.dp))
                                .clickable { selectedShell = path }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) p.accent else p.textPrimary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Senha") },
                leadingIcon = { Icon(Icons.Filled.Lock, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        modifier = Modifier.testTag("auth_toggle_password_visibility")
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha",
                            tint = p.textSecondary
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
            )

            if (state.authMode == AuthMode.REGISTER) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirmar senha") },
                    leadingIcon = { Icon(Icons.Filled.Lock, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { rememberMe = !rememberMe },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = rememberMe,
                    onCheckedChange = { rememberMe = it },
                    colors = CheckboxDefaults.colors(checkedColor = p.accent, uncheckedColor = p.textMuted),
                    modifier = Modifier.testTag("auth_remember_me_checkbox")
                )
                Text(
                    text = "Permanecer conectado neste dispositivo",
                    color = p.textPrimary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp
                )
            }

            // Status / Error banners
            if (state.errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.diffRemovedBg)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.ErrorOutline, null, tint = p.error, modifier = Modifier.size(18.dp))
                    Text(
                        text = state.errorMessage,
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            if (state.infoMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.diffAddedBg)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, null, tint = p.success, modifier = Modifier.size(18.dp))
                    Text(
                        text = state.infoMessage,
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            Button(
                onClick = {
                    if (state.authMode == AuthMode.LOGIN) {
                        onLogin(serverUrl, identifier, password, rememberMe)
                    } else {
                        onRegister(serverUrl, username, email, displayName, password, confirmPassword, rememberMe, selectedShell)
                    }
                },
                enabled = !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auth_submit_button")
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        color = p.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Autenticando...", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold)
                } else {
                    Text(
                        text = when {
                            state.authMode == AuthMode.REGISTER && state.needsSetup -> "Criar Conta Administrador"
                            state.authMode == AuthMode.REGISTER -> "Criar Conta e Conectar"
                            else -> "Entrar no Terminal Linux"
                        },
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }

            HorizontalDivider(color = p.border)

            TextButton(
                onClick = onContinueOffline,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("auth_offline_button")
            ) {
                Icon(Icons.Filled.Code, null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Continuar offline (apenas Editor Local)",
                    color = p.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp
                )
            }

            Text(
                text = "Cada conta possui identidade Linux própria (cm_<usuário>) com diretório pessoal isolado e execução sem privilégios de root.",
                color = p.textMuted,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 15.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AuthTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) p.sidebarBg else p.inputBg)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) p.accent.copy(alpha = 0.5f) else p.inputBg,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) p.textPrimary else p.textSecondary,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 13.sp
        )
    }
}
