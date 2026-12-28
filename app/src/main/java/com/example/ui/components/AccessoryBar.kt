package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.IdeTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun CodeAccessoryBar(
    canUndo: Boolean,
    canRedo: Boolean,
    tabSize: Int,
    onInsertSnippet: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMoveCursor: (Int) -> Unit
) {
    val p = IdeTheme.palette
    val symbols = listOf(
        "Tab" to " ".repeat(tabSize),
        "{" to "{",
        "}" to "}",
        "(" to "(",
        ")" to ")",
        "[" to "[",
        "]" to "]",
        "<" to "<",
        ">" to ">",
        "=" to "=",
        ";" to ";",
        ":" to ":",
        "=>" to " => ",
        "\"" to "\"",
        "'" to "'",
        "/" to "/",
        "\\" to "\\",
        "_" to "_",
        "$" to "$",
        "!" to "!",
        "&" to "&",
        "|" to "|"
    )

    Column(modifier = Modifier.fillMaxWidth().background(p.sidebarBg)) {
        HorizontalDivider(thickness = 1.dp, color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Undo / Redo / Cursor nudge
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = canUndo, onClick = onUndo)
                    .testTag("accessory_undo"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    stringResource(R.string.cd_undo),
                    tint = if (canUndo) p.textPrimary else p.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = canRedo, onClick = onRedo)
                    .testTag("accessory_redo"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    stringResource(R.string.cd_redo),
                    tint = if (canRedo) p.textPrimary else p.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onMoveCursor(-1) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    stringResource(R.string.cd_cursor_left),
                    tint = p.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onMoveCursor(1) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    stringResource(R.string.cd_cursor_right),
                    tint = p.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            symbols.forEach { (label, snippet) ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .minimumInteractiveComponentSize()
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(p.inputBg)
                        .clickable { onInsertSnippet(snippet) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = p.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
