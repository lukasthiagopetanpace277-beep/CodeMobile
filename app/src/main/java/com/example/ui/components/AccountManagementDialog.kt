package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.AuthUiState
import com.example.auth.AuthUser
import com.example.auth.UserRole
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AccountManagementDialog(
    state: AuthUiState,
    onDismiss: () -> Unit,
    onUpdateProfile: (displayName: String, shell: String) -> Unit,
    onChangePassword: (current: String, next: String, confirm: String) -> Unit,
    onLogout: () -> Unit,
    onRefreshUsers: () -> Unit,
    onToggleUserDisabled: (AuthUser) -> Unit,
    onToggleUserRole: (AuthUser) -> Unit,
    onForceKillSessions: (AuthUser) -> Unit
) {
    val p = IdeTheme.palette
    val user = state.currentUser ?: return
    val isAdmin = user.role == UserRole.ADMIN
    var activeTab by remember { mutableStateOf(0) } // 0 = Conta & Linux, 1 = Admin

    var displayName by remember(user.displayName) { mutableStateOf(user.displayName) }
    var selectedShell by remember(user.shell) { mutableStateOf(user.shell) }
    var showPasswordSection by remember { mutableStateOf(false) }
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(p.accentContainer)
                        .border(1.dp, p.accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = user.initials,
                        color = p.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName,
                        color = p.textPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "${user.username} • ${user.role.label}",
                        color = p.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAdmin) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.inputBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModalTab("Conta & Linux", activeTab == 0, { activeTab = 0 }, Modifier.weight(1f))
                        ModalTab(
                            "Admin (${state.adminUsers.size})",
                            activeTab == 1,
                            {
                                activeTab = 1
                                onRefreshUsers()
                            },
                            Modifier.weight(1f).testTag("account_admin_tab")
                        )
                    }
                }

                if (state.accountFeedback != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (state.accountFeedbackIsError) p.diffRemovedBg else p.diffAddedBg)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (state.accountFeedbackIsError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (state.accountFeedbackIsError) p.error else p.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.accountFeedback,
                            color = p.textPrimary,
                            fontSize = 11.5.sp,
                            fontFamily = InterFontFamily
                        )
                    }
                }

                if (activeTab == 0) {
                    // Linux Identity card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.editorBg)
                            .border(1.dp, p.border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Terminal, null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Identidade Linux Associada",
                                color = p.accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = InterFontFamily
                            )
                        }
                        IdentityLine("Usuário Linux", user.linuxUsername)
                        IdentityLine("UID / GID", if (user.uid != null && user.gid != null) "${user.uid} / ${user.gid}" else "Provisionado no deploy Railway")
                        IdentityLine("Diretório HOME", user.homeDir)
                        IdentityLine("Shell", user.shell)
                        IdentityLine("Status SO", if (user.osProvisioned) "Conta Linux ativa" else "Isolamento por pasta (sem root)")
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Nome de exibição") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Shell:", color = p.textSecondary, fontSize = 12.sp, fontFamily = InterFontFamily)
                        listOf("/bin/bash" to "Bash", "/bin/zsh" to "Zsh").forEach { (path, label) ->
                            val selected = selectedShell == path || (path == "/bin/bash" && !selectedShell.contains("zsh"))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) p.accentContainer else p.inputBg)
                                    .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(6.dp))
                                    .clickable { selectedShell = path }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) p.accent else p.textPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { onUpdateProfile(displayName, selectedShell) },
                        enabled = !state.isUpdatingProfile && displayName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        if (state.isUpdatingProfile) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.onAccent)
                        } else {
                            Text("Salvar perfil", fontSize = 12.5.sp, fontFamily = InterFontFamily)
                        }
                    }

                    HorizontalDivider(color = p.border)

                    OutlinedButton(
                        onClick = { showPasswordSection = !showPasswordSection },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Key, null, tint = p.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (showPasswordSection) "Ocultar alteração de senha" else "Alterar senha",
                            color = p.textPrimary,
                            fontSize = 12.sp
                        )
                    }

                    if (showPasswordSection) {
                        OutlinedTextField(
                            value = currentPw,
                            onValueChange = { currentPw = it },
                            label = { Text("Senha atual") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newPw,
                            onValueChange = { newPw = it },
                            label = { Text("Nova senha (mín. 8 caract.)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = confirmPw,
                            onValueChange = { confirmPw = it },
                            label = { Text("Confirmar nova senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onChangePassword(currentPw, newPw, confirmPw)
                                currentPw = ""
                                newPw = ""
                                confirmPw = ""
                            },
                            enabled = !state.isChangingPassword && currentPw.isNotBlank() && newPw.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Atualizar senha", fontSize = 12.sp)
                        }
                    }

                    HorizontalDivider(color = p.border)

                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.fillMaxWidth().height(44.dp).testTag("account_logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, tint = p.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sair da conta e encerrar terminal", color = p.error, fontSize = 12.5.sp)
                    }
                } else {
                    // Admin User Management Tab
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Usuários cadastrados",
                            color = p.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = InterFontFamily
                        )
                        IconButton(onClick = onRefreshUsers, enabled = !state.isLoadingAdminUsers) {
                            Icon(Icons.Filled.Refresh, "Atualizar usuários", tint = p.accent, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (state.isLoadingAdminUsers) {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = p.accent, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        state.adminUsers.forEach { target ->
                            val isSelf = target.id == user.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(p.editorBg)
                                    .border(1.dp, if (target.disabled) p.error.copy(alpha = 0.5f) else p.border, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = target.username + if (isSelf) " (você)" else "",
                                            color = p.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            fontFamily = InterFontFamily
                                        )
                                        Text(
                                            text = "${target.linuxUsername} • ${target.role.label}" + if (target.disabled) " • DESATIVADA" else "",
                                            color = if (target.disabled) p.error else p.textSecondary,
                                            fontSize = 11.sp,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                    Text(
                                        text = "${target.activeTerminals} PTY",
                                        color = p.accent,
                                        fontSize = 10.5.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                                if (!isSelf) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TextButton(onClick = { onToggleUserRole(target) }) {
                                            Icon(Icons.Filled.AdminPanelSettings, null, tint = p.accent, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (target.role == UserRole.ADMIN) "Rebaixar" else "Admin",
                                                fontSize = 11.sp,
                                                color = p.textPrimary
                                            )
                                        }
                                        TextButton(onClick = { onToggleUserDisabled(target) }) {
                                            Icon(Icons.Filled.Block, null, tint = if (target.disabled) p.success else p.warning, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (target.disabled) "Reativar" else "Desativar",
                                                fontSize = 11.sp,
                                                color = p.textPrimary
                                            )
                                        }
                                        TextButton(onClick = { onForceKillSessions(target) }) {
                                            Icon(Icons.Filled.PowerSettingsNew, null, tint = p.error, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Encerrar", fontSize = 11.sp, color = p.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = p.accent)
            }
        }
    )
}

@Composable
private fun ModalTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = IdeTheme.palette
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) p.sidebarBg else p.inputBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) p.textPrimary else p.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontFamily = InterFontFamily
        )
    }
}

@Composable
private fun IdentityLine(label: String, value: String) {
    val p = IdeTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = p.textMuted,
            fontSize = 11.sp,
            fontFamily = InterFontFamily
        )
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 11.sp,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}
