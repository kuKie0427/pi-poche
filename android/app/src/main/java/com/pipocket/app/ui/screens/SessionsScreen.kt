package com.pipocket.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pipocket.app.model.SessionSummaryItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    workspacePath: String,
    sessions: List<SessionSummaryItem>,
    onBack: () -> Unit,
    onCreateSession: (model: String, thinking: String, prompt: String) -> Unit,
    onOpenSession: (SessionSummaryItem) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf("claude-sonnet-4-6") }
    var selectedThinking by remember { mutableStateOf("medium") }
    var firstPrompt by remember { mutableStateOf("") }

    val wsName = workspacePath.substringAfterLast('/').ifEmpty { "/" }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text(wsName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(workspacePath, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    FilledTonalButton(onClick = { showCreateDialog = true }) {
                        Text("+ 新建", fontSize = 12.sp)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sessions.isEmpty()) {
                item {
                    Text("暂无历史会话，点击右上角「+ 新建」开始。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            } else {
                items(sessions, key = { it.id }) { sess ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onOpenSession(sess) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            if (sess.fromTerminal) Icons.Rounded.Terminal else Icons.Rounded.Smartphone,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(sess.title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (sess.lockedByTerminal) {
                                    Text("占用中", fontSize = 10.sp, color = Color(0xFFD9A966))
                                }
                            }
                            Text(
                                "${sess.model} · ${sess.thinkingLevel} · ${sess.updatedLabel}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val models = listOf("claude-sonnet-4-6", "gemini-4-hydrogen", "gpt-5.3-codex")
        val thinkingLevels = listOf("off", "low", "medium", "high")
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("新建 pi 会话") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("模型", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        models.forEach { m ->
                            FilterChip(
                                selected = selectedModel == m,
                                onClick = { selectedModel = m },
                                label = { Text(m.substringBefore("-4-6").substringAfter("claude-"), fontSize = 11.sp) },
                            )
                        }
                    }
                    Text("Thinking", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        thinkingLevels.forEach { lv ->
                            FilterChip(
                                selected = selectedThinking == lv,
                                onClick = { selectedThinking = lv },
                                label = { Text(lv, fontSize = 11.sp) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = firstPrompt,
                        onValueChange = { firstPrompt = it },
                        placeholder = { Text("首条指令（可选）") },
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = firstPrompt.trim()
                    firstPrompt = ""
                    showCreateDialog = false
                    onCreateSession(selectedModel, selectedThinking, p)
                }) { Text("启动") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("取消") }
            },
        )
    }
}
