package com.pipocket.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.pipocket.app.data.PairedHostRecord
import com.pipocket.app.model.FsEntryItem
import com.pipocket.app.model.SessionSummaryItem
import com.pipocket.app.net.ConnectionState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WorkspacesScreen(
    hosts: List<PairedHostRecord>,
    activeHostId: String?,
    connectionState: ConnectionState,
    latestSeq: Long,
    projects: List<String>,
    sessionsByProject: Map<String, List<SessionSummaryItem>>,
    currentPath: String,
    fsEntries: List<FsEntryItem>,
    onSelectHost: (String) -> Unit,
    onPairUri: (String) -> Result<PairedHostRecord>,
    onBrowse: (String) -> Unit,
    onAddProject: (String) -> Unit,
    onNewSession: (String) -> Unit,
    onOpenSession: (SessionSummaryItem) -> Unit,
    onRenameSession: (SessionSummaryItem, String) -> Unit,
    onDeleteSession: (SessionSummaryItem) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showHostSheet by remember { mutableStateOf(false) }
    var showPairDialog by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var pairInput by remember { mutableStateOf("") }
    var pairError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    var actionSession by remember { mutableStateOf<SessionSummaryItem?>(null) }
    var renameSessionTarget by remember { mutableStateOf<SessionSummaryItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteSessionTarget by remember { mutableStateOf<SessionSummaryItem?>(null) }

    val collapsedProjects = remember { mutableStateMapOf<String, Boolean>() }
    val expandedAllProjects = remember { mutableStateMapOf<String, Boolean>() }

    val activeHost = hosts.firstOrNull { it.hostId == activeHostId }
    val statusColor = when (connectionState) {
        ConnectionState.CONNECTED -> Color(0xFF6EC49C)
        ConnectionState.CONNECTING -> Color(0xFFD9A966)
        ConnectionState.DISCONNECTED -> Color(0xFFDF8286)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { showHostSheet = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                        Text(
                            text = activeHost?.hostName ?: "未配对电脑",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                },
                actions = {
                    Text("#$latestSeq", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { showPairDialog = true }) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "配对新电脑")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top bar of Project-Session Tree with "+" to add new project
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "项目与会话",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(
                            onClick = {
                                onBrowse(currentPath.ifBlank { "~" })
                                showFolderPicker = true
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "新建项目", modifier = Modifier.size(20.dp))
                        }
                    }
                    if (projects.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索项目或会话", fontSize = 12.5.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(15.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (projects.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable {
                                onBrowse("~")
                                showFolderPicker = true
                            }
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp),
                        )
                        Text("还没有工作区项目", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "点击这里或右上角 + 选择电脑目录",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                val q = searchQuery.trim()
                val visibleProjects = if (q.isEmpty()) projects else projects.filter { p ->
                    p.contains(q, ignoreCase = true) ||
                        sessionsByProject[p].orEmpty().any { it.title.contains(q, ignoreCase = true) }
                }
                itemsIndexed(visibleProjects, key = { idx, p -> "$idx:$p" }) { _, projectPath ->
                    val projectName = projectPath.substringAfterLast('/').ifEmpty { "/" }
                    val isExpanded = if (q.isNotEmpty()) true else collapsedProjects[projectPath] != true
                    val allSessions = sessionsByProject[projectPath].orEmpty()
                    val filteredSessions = if (q.isEmpty() || projectPath.contains(q, ignoreCase = true)) {
                        allSessions
                    } else {
                        allSessions.filter { it.title.contains(q, ignoreCase = true) }
                    }
                    val showAll = q.isNotEmpty() || expandedAllProjects[projectPath] == true
                    val sessions = if (showAll) filteredSessions else filteredSessions.take(4)
                    val hiddenCount = (filteredSessions.size - sessions.size).coerceAtLeast(0)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Project node row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable { collapsedProjects[projectPath] = isExpanded }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    projectName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    projectPath,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // "+" button on right side of project -> instant new session with default model
                            IconButton(
                                onClick = { onNewSession(projectPath) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "新建会话",
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }

                        // Child session leaves
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 26.dp, end = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (sessions.isEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { onNewSession(projectPath) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "暂无会话，点此或右侧 + 开始",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    sessions.forEach { sess ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                                .combinedClickable(
                                                    onClick = { onOpenSession(sess) },
                                                    onLongClick = { actionSession = sess },
                                                )
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                if (sess.fromTerminal) Icons.Rounded.Terminal else Icons.Rounded.ChatBubbleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                sess.title,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (sess.lockedByTerminal) {
                                                Text("占用中", fontSize = 10.sp, color = Color(0xFFD9A966))
                                            }
                                            Text(
                                                sess.updatedLabel,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (hiddenCount > 0) {
                                        TextButton(
                                            onClick = { expandedAllProjects[projectPath] = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                "展开全部 (${filteredSessions.size})",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    } else if (filteredSessions.size > 4 && q.isEmpty()) {
                                        TextButton(
                                            onClick = { expandedAllProjects[projectPath] = false },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                "收起",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press session action menu
    actionSession?.let { target ->
        AlertDialog(
            onDismissRequest = { actionSession = null },
            title = { Text(target.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                actionSession = null
                                renameInput = target.title
                                renameSessionTarget = target
                            }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("重命名会话", fontSize = 13.5.sp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                actionSession = null
                                deleteSessionTarget = target
                            }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFFDF8286))
                        Text("移入废纸篓", fontSize = 13.5.sp, color = Color(0xFFDF8286))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionSession = null }) { Text("取消") }
            },
        )
    }

    renameSessionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameSessionTarget = null },
            title = { Text("重命名会话", fontSize = 15.sp) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    placeholder = { Text("输入新标题", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameSession(target, renameInput)
                        renameSessionTarget = null
                    },
                    enabled = renameInput.isNotBlank(),
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renameSessionTarget = null }) { Text("取消") }
            },
        )
    }

    deleteSessionTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSessionTarget = null },
            title = { Text("移入废纸篓？", fontSize = 15.sp) },
            text = {
                Text(
                    "会话「${target.title}」将从列表移除，原文件会保留在电脑 ~/.pi/agent/sessions/.trash/ 目录中以便找回。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(target)
                        deleteSessionTarget = null
                    },
                ) { Text("移入废纸篓") }
            },
            dismissButton = {
                TextButton(onClick = { deleteSessionTarget = null }) { Text("取消") }
            },
        )
    }

    // Folder Picker Dialog for "+ 新建项目"
    if (showFolderPicker) {
        AlertDialog(
            onDismissRequest = { showFolderPicker = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("选择工作区目录", fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onBrowse("~") }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("~", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        TextButton(onClick = { onBrowse("/") }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("/", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Current path bar + up button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (currentPath != "/" && currentPath != "~") {
                            IconButton(
                                onClick = {
                                    val parent = currentPath.substringBeforeLast('/').ifEmpty { "/" }
                                    onBrowse(parent)
                                },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "上一级", modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            currentPath,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (fsEntries.isEmpty()) {
                            item {
                                Text(
                                    "当前目录下无子文件夹",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        } else {
                            items(fsEntries, key = { it.path }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onBrowse(entry.path) }
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        entry.gitBranch?.let { br ->
                                            Text("git: $br", fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            onAddProject(entry.path)
                                            showFolderPicker = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("添加", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddProject(currentPath)
                    showFolderPicker = false
                }) {
                    Text("选当前目录")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolderPicker = false }) { Text("取消") }
            },
        )
    }

    if (showHostSheet) {
        AlertDialog(
            onDismissRequest = { showHostSheet = false },
            title = { Text("切换已配对电脑") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hosts.isEmpty()) {
                        Text("暂无已配对主机，请点击右上角扫码图标绑定。")
                    } else {
                        hosts.forEach { h ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectHost(h.hostId)
                                        showHostSheet = false
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(h.hostName, fontWeight = FontWeight.SemiBold)
                                    Text(h.relayUrl, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (h.hostId == activeHostId) Icon(Icons.Rounded.Check, contentDescription = null)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHostSheet = false }) { Text("关闭") } },
        )
    }

    if (showPairDialog) {
        AlertDialog(
            onDismissRequest = { showPairDialog = false },
            title = { Text("配对电脑") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("在电脑运行 pi-pocket-daemon pair，粘贴配对链接：", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = pairInput,
                        onValueChange = { pairInput = it; pairError = null },
                        placeholder = { Text("pipocket://pair?d=...") },
                        singleLine = true,
                    )
                    pairError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onPairUri(pairInput).onSuccess {
                        pairInput = ""
                        showPairDialog = false
                    }.onFailure { err ->
                        pairError = err.message ?: "配对码解析失败"
                    }
                }) { Text("绑定") }
            },
            dismissButton = { TextButton(onClick = { showPairDialog = false }) { Text("取消") } },
        )
    }
}
