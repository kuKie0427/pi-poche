package com.pipocket.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.pipocket.app.net.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspacesScreen(
    hosts: List<PairedHostRecord>,
    activeHostId: String?,
    connectionState: ConnectionState,
    latestSeq: Long,
    favorites: List<String>,
    currentPath: String,
    fsEntries: List<FsEntryItem>,
    onSelectHost: (String) -> Unit,
    onPairUri: (String) -> Result<PairedHostRecord>,
    onBrowse: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenWorkspace: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var showHostSheet by remember { mutableStateOf(false) }
    var showPairDialog by remember { mutableStateOf(false) }
    var pairInput by remember { mutableStateOf("") }
    var pairError by remember { mutableStateOf<String?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (favorites.isNotEmpty()) {
                item {
                    Text("常用", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(favorites, key = { "fav-$it" }) { favPath ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onOpenWorkspace(favPath) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(favPath.substringAfterLast('/').ifEmpty { "/" }, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(favPath, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("目录", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { onBrowse("~") }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(28.dp)) {
                            Text("~", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                        FilledTonalButton(onClick = { onBrowse("/") }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(28.dp)) {
                            Text("/", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(currentPath, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { onOpenWorkspace(currentPath) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text("选为工作区", fontSize = 11.sp)
                    }
                }
            }

            items(fsEntries, key = { it.path }) { entry ->
                val isFav = entry.path in favorites
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBrowse(entry.path) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.name, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        entry.gitBranch?.let { br ->
                            Text("git: $br", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { onToggleFavorite(entry.path) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "收藏",
                            tint = if (isFav) Color(0xFFD9A966) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    TextButton(onClick = { onOpenWorkspace(entry.path) }) {
                        Text("打开", fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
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
            confirmButton = {
                TextButton(onClick = { showHostSheet = false }) { Text("关闭") }
            },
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
            dismissButton = {
                TextButton(onClick = { showPairDialog = false }) { Text("取消") }
            },
        )
    }
}
