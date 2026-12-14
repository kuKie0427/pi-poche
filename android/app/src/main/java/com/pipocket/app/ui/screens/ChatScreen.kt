package com.pipocket.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pipocket.app.model.*
import com.pipocket.app.ui.components.MarkdownText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    title: String,
    workspacePath: String,
    messages: List<ChatMessage>,
    settings: AppSettings,
    isStreaming: Boolean,
    approvalGate: Boolean,
    pendingApproval: PendingApproval?,
    slashCommands: List<SlashCommandItem>,
    fileSuggestions: List<String>,
    changedFiles: List<GitChangedFileItem>,
    activeFileModal: InlinePreview.FilePreview?,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onAbort: () -> Unit,
    onForkAt: (Int) -> Unit,
    onToggleApprovalGate: () -> Unit,
    onRespondApproval: (Boolean) -> Unit,
    onSearchFiles: (String) -> Unit,
    onClickFileRef: (String) -> Unit,
    onDismissFileModal: () -> Unit,
    onUploadFileUri: (Uri, (String) -> Unit) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    var showChangesDialog by remember { mutableStateOf(false) }
    var activeSubagentModal by remember { mutableStateOf<SubagentItem?>(null) }

    // Right-edge jump rail scrub state
    var railHeightPx by remember { mutableIntStateOf(1) }
    var scrubPreview by remember { mutableStateOf<Pair<Int, String>?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            onUploadFileUri(uri) { ref ->
                draft = if (draft.isBlank()) ref else "$draft $ref"
            }
        }
    }

    val bodyFontSize = when (settings.fontSize) {
        FontSizeMode.SM -> 12.5.sp
        FontSizeMode.MD -> 14.sp
        FontSizeMode.LG -> 15.5.sp
    }

    LaunchedEffect(messages.size) {
        if (settings.autoScroll && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    // Autocomplete token detection
    val lastToken = draft.split(Regex("\\s+")).lastOrNull().orEmpty()
    val showSlashMenu = lastToken.startsWith("/")
    val showFileMenu = lastToken.startsWith("@")
    LaunchedEffect(lastToken) {
        if (lastToken.startsWith("@")) {
            onSearchFiles(lastToken.drop(1))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isStreaming) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF6EC49C)))
                        }
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    TextButton(
                        onClick = onToggleApprovalGate,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            text = if (approvalGate) "审批" else "自动",
                            fontSize = 11.5.sp,
                            color = if (approvalGate) Color(0xFFD9A966) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { showChangesDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("± ${changedFiles.size}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置", modifier = Modifier.size(20.dp))
                    }
                },
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                if (showSlashMenu) {
                    val q = lastToken.drop(1).lowercase()
                    val matched = slashCommands.filter { it.name.lowercase().contains(q) }.take(6)
                    if (matched.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            matched.forEach { cmd ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            draft = draft.dropLast(lastToken.length) + "/${cmd.name} "
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("/${cmd.name}", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(cmd.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else if (showFileMenu && fileSuggestions.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        fileSuggestions.take(6).forEach { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        draft = draft.dropLast(lastToken.length) + "@$file "
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Text("@$file", fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = { filePicker.launch("*/*") }) {
                        Icon(Icons.Rounded.Add, contentDescription = "上传文件或图片")
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("/ 命令 · @ 文件 · 输入指令", fontSize = 13.sp) },
                        shape = RoundedCornerShape(14.dp),
                        maxLines = 4,
                    )
                    val showStop = isStreaming && draft.isBlank()
                    FilledIconButton(
                        onClick = {
                            if (showStop) onAbort()
                            else if (draft.isNotBlank()) {
                                onSend(draft.trim())
                                draft = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = if (showStop) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                            contentDescription = if (showStop) "停止" else "发送",
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 24.dp, top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                    if (msg.isUser) {
                        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .clip(RoundedCornerShape(16.dp, 16.dp, 5.dp, 16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                MarkdownText(
                                    markdown = msg.text,
                                    fontSize = bodyFontSize,
                                    codeWrap = settings.codeWrap,
                                    onClickFileRef = onClickFileRef,
                                )
                            }
                            if (msg.queued) {
                                Text("Steer 排队", fontSize = 10.5.sp, color = Color(0xFFD9A966), modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            // 1. Thinking trace
                            msg.thinking?.let { thinking ->
                                val initOpen = when (settings.thinkingPolicy) {
                                    ExpandPolicy.ALWAYS_OPEN -> true
                                    ExpandPolicy.ALWAYS_COLLAPSED -> false
                                    ExpandPolicy.LIVE_ONLY -> thinking.live
                                }
                                var open by remember(msg.id, settings.thinkingPolicy, thinking.live) { mutableStateOf(initOpen) }
                                Text(
                                    text = if (thinking.live) "正在思考 ›" else "思考了 ${thinking.duration} ›",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    modifier = Modifier.clickable { open = !open },
                                )
                                AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                    Text(
                                        text = thinking.text,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.5.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.padding(start = 12.dp),
                                    )
                                }
                            }

                            // 2. Skill pill
                            msg.skill?.let { skill ->
                                var open by remember(msg.id, settings.skillPolicy) {
                                    mutableStateOf(settings.skillPolicy == ExpandPolicy.ALWAYS_OPEN)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0x1CD4B48C))
                                        .clickable { open = !open }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("✦ ${skill.name}  ${skill.meta}", fontSize = 12.sp, color = Color(0xFFB48C5E))
                                }
                                AnimatedVisibility(open) {
                                    Text(
                                        text = skill.detail,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(10.dp),
                                    )
                                }
                            }

                            // 3. Subagents
                            if (msg.subagents.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(start = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    msg.subagents.forEach { sub ->
                                        val initOpen = when (settings.subagentPolicy) {
                                            ExpandPolicy.ALWAYS_OPEN -> true
                                            ExpandPolicy.ALWAYS_COLLAPSED -> false
                                            ExpandPolicy.LIVE_ONLY -> sub.running
                                        }
                                        var open by remember(sub.role, settings.subagentPolicy, sub.running) { mutableStateOf(initOpen) }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(7.dp))
                                                .clickable { open = !open }
                                                .padding(vertical = 4.dp, horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Box(
                                                    Modifier.size(6.dp).clip(CircleShape)
                                                        .background(if (sub.running) Color(0xFFD9A966) else Color(0xFF6EC49C)),
                                                )
                                                Text(sub.role, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                Text(sub.model, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(if (sub.running) "运行中" else sub.meta, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        AnimatedVisibility(open) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(sub.summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                TextButton(
                                                    onClick = { activeSubagentModal = sub },
                                                    contentPadding = PaddingValues(0.dp),
                                                ) {
                                                    Text("完整过程 ›", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Cardless Tool Rows
                            if (msg.tools.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    msg.tools.forEach { tool ->
                                        val initOpen = when (settings.toolPolicy) {
                                            ExpandPolicy.ALWAYS_OPEN -> true
                                            ExpandPolicy.ALWAYS_COLLAPSED -> false
                                            ExpandPolicy.LIVE_ONLY -> tool.live
                                        }
                                        var open by remember(tool.target, settings.toolPolicy, tool.live) { mutableStateOf(initOpen) }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(7.dp))
                                                .clickable { open = !open }
                                                .padding(vertical = 4.dp, horizontal = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "${tool.kind}  ${tool.target}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(tool.stat, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        AnimatedVisibility(open) {
                                            val detailMod = if (settings.codeWrap) {
                                                Modifier.fillMaxWidth()
                                            } else {
                                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .padding(10.dp),
                                            ) {
                                                Text(tool.detail, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = detailMod)
                                            }
                                        }
                                    }
                                }
                            }

                            // 5. Inline Previews (File / Image / Localhost WebView)
                            msg.previews.forEach { preview ->
                                when (preview) {
                                    is InlinePreview.ImagePreview -> {
                                        val bmp = remember(preview.base64Data) {
                                            runCatching {
                                                val bytes = Base64.decode(preview.base64Data, Base64.DEFAULT)
                                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                            }.getOrNull()
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = preview.caption,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 190.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                            )
                                        }
                                    }
                                    is InlinePreview.WebPreview -> {
                                        var expanded by remember { mutableStateOf(true) }
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(preview.url, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp)
                                                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                                    Text(if (expanded) "收起" else "展开", fontSize = 11.sp)
                                                }
                                            }
                                            AnimatedVisibility(expanded) {
                                                AndroidView(
                                                    factory = { ctx ->
                                                        WebView(ctx).apply {
                                                            this.settings.javaScriptEnabled = true
                                                            loadUrl(preview.tunnelUrl)
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(220.dp)
                                                        .clip(RoundedCornerShape(12.dp)),
                                                )
                                            }
                                        }
                                    }
                                    is InlinePreview.FilePreview -> {
                                        TextButton(onClick = { onClickFileRef(preview.path) }) {
                                            Text("查看文件 ${preview.path}", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            // 6. Rich Markdown Body
                            if (msg.text.isNotBlank()) {
                                MarkdownText(
                                    markdown = msg.text,
                                    fontSize = bodyFontSize,
                                    codeWrap = settings.codeWrap,
                                    onClickFileRef = onClickFileRef,
                                )
                            }

                            // 7. Copy & Fork Footer Actions
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (msg.text.isNotBlank()) {
                                    TextButton(
                                        onClick = { clipboard.setText(AnnotatedString(msg.text)) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("复制", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                TextButton(
                                    onClick = { onForkAt(idx) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("分支", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Right-edge User Message Scrub Jump Rail
            if (settings.showJumpRail) {
                val userIndices = messages.mapIndexedNotNull { i, m -> if (m.isUser) i else null }
                if (userIndices.size >= 2) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(24.dp)
                            .fillMaxHeight(0.7f)
                            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
                            .pointerInput(userIndices) {
                                detectVerticalDragGestures(
                                    onDragEnd = { scrubPreview = null },
                                    onDragCancel = { scrubPreview = null },
                                ) { change, _ ->
                                    val ratio = (change.position.y / railHeightPx).coerceIn(0f, 1f)
                                    val pick = (ratio * (userIndices.size - 1)).toInt().coerceIn(0, userIndices.lastIndex)
                                    val msgIdx = userIndices[pick]
                                    scrubPreview = (pick + 1) to messages[msgIdx].text.take(26)
                                    scope.launch { listState.scrollToItem(msgIdx) }
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        userIndices.forEachIndexed { idx, targetIdx ->
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                    .clickable { scope.launch { listState.animateScrollToItem(targetIdx) } },
                            )
                        }
                    }

                    scrubPreview?.let { (num, snippet) ->
                        Surface(
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 30.dp),
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = 4.dp,
                        ) {
                            Text(
                                text = "$num/${userIndices.size} · $snippet",
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Read-only Changes Dialog
    if (showChangesDialog) {
        AlertDialog(
            onDismissRequest = { showChangesDialog = false },
            title = { Text("Changes（只读）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (changedFiles.isEmpty()) {
                        Text("暂无未提交变更。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        changedFiles.forEach { f ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${f.path}  +${f.additions} -${f.deletions}", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                if (f.diff.isNotBlank()) {
                                    Text(f.diff.take(600), fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showChangesDialog = false }) { Text("关闭") } },
        )
    }

    // Inline File Reader Modal
    activeFileModal?.let { file ->
        AlertDialog(
            onDismissRequest = onDismissFileModal,
            title = { Text(file.path, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
            text = {
                Text(
                    text = file.content,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier.heightIn(max = 360.dp).horizontalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = onDismissFileModal) { Text("关闭") } },
        )
    }

    // Subagent Full Context Modal
    activeSubagentModal?.let { sub ->
        AlertDialog(
            onDismissRequest = { activeSubagentModal = null },
            title = { Text("${sub.role} · ${sub.model}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sub.thinking.isNotBlank()) {
                        Text(sub.thinking, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(sub.summary, fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { activeSubagentModal = null }) { Text("关闭") } },
        )
    }

    // Bash Approval Modal
    pendingApproval?.let { req ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(req.title) },
            text = {
                Text(req.command, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            },
            confirmButton = {
                Button(onClick = { onRespondApproval(true) }) { Text("允许执行") }
            },
            dismissButton = {
                TextButton(onClick = { onRespondApproval(false) }) { Text("拒绝") }
            },
        )
    }
}
