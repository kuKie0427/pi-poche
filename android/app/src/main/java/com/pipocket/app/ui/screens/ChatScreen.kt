package com.pipocket.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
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
    draft: String,
    pendingImages: List<PendingImageAttachment>,
    messages: List<ChatMessage>,
    settings: AppSettings,
    isStreaming: Boolean,
    agentPhase: String,
    approvalGate: Boolean,
    pendingApproval: PendingApproval?,
    pendingUiRequest: PendingExtensionUiRequest?,
    availableModels: List<AvailableModelItem>,
    availableThinkingLevels: List<String>,
    telemetry: SessionTelemetryItem,
    slashCommands: List<SlashCommandItem>,
    fileSuggestions: List<String>,
    changedFiles: List<GitChangedFileItem>,
    activeFileModal: InlinePreview.FilePreview?,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onAttachImageUris: (List<Uri>) -> Unit,
    onRemovePendingImage: (String) -> Unit,
    onSend: (String) -> Unit,
    onAbort: () -> Unit,
    onForkAt: (Int) -> Unit,
    onSelectModel: (AvailableModelItem) -> Unit,
    onSelectThinking: (String) -> Unit,
    onToggleApprovalGate: () -> Unit,
    onRespondApproval: (Boolean) -> Unit,
    onRespondUiValue: (String) -> Unit,
    onCancelUiRequest: () -> Unit,
    onSearchFiles: (String) -> Unit,
    onClickFileRef: (String) -> Unit,
    onDismissFileModal: () -> Unit,
    onUploadFileUri: (Uri, (String) -> Unit) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var draftField by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
    LaunchedEffect(draft) {
        if (draftField.text != draft) {
            draftField = TextFieldValue(draft, TextRange(draft.length))
        }
    }
    fun setDraftAtEnd(next: String) {
        draftField = TextFieldValue(next, TextRange(next.length))
        onDraftChange(next)
    }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showChangesDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var showThinkingDialog by remember { mutableStateOf(false) }
    var modelSearch by remember { mutableStateOf("") }
    var activeSubagentModal by remember { mutableStateOf<SubagentItem?>(null) }

    // Right-edge jump rail scrub state
    var railHeightPx by remember { mutableIntStateOf(1) }
    var scrubPreview by remember { mutableStateOf<Pair<Int, String>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            onAttachImageUris(uris)
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            onUploadFileUri(uri) { ref ->
                setDraftAtEnd(if (draft.isBlank()) ref else "$draft $ref")
            }
        }
    }

    val bodyFontSize = when (settings.fontSize) {
        FontSizeMode.SM -> 12.sp
        FontSizeMode.MD -> 13.sp
        FontSizeMode.LG -> 14.5.sp
    }

    // Sticky-bottom auto-scroll:
    // - Sticks to bottom while streaming if user is at bottom
    // - Snaps to bottom when user sends a message
    // - Stops immediately when user manually scrolls up
    // - Resumes automatically when user scrolls back to bottom
    var stickToBottom by remember { mutableStateOf(true) }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
            val nearBottom = lastVisible == null ||
                (lastVisible.index >= (layout.totalItemsCount - 1).coerceAtLeast(0) &&
                    (lastVisible.offset + lastVisible.size) <= layout.viewportEndOffset + 120)
            listState.isScrollInProgress to nearBottom
        }.collect { (scrolling, nearBottom) ->
            if (scrolling && !nearBottom) {
                stickToBottom = false
            } else if (nearBottom) {
                stickToBottom = true
            }
        }
    }

    val lastMsg = messages.lastOrNull()
    val lastStep = lastMsg?.steps?.lastOrNull()
    val lastStepLen = when (lastStep) {
        is AssistantStep.Thinking -> lastStep.text.length
        is AssistantStep.Text -> lastStep.text.length
        is AssistantStep.Tool -> lastStep.action.detail.length + if (lastStep.action.live) 1 else 0
        is AssistantStep.Skill -> lastStep.skill.name.length
        null -> 0
    }
    val streamScrollKey = "${messages.size}:${lastMsg?.id}:${lastMsg?.text?.length}:${lastMsg?.steps?.size}:$lastStepLen:$isStreaming:$agentPhase"

    LaunchedEffect(streamScrollKey, stickToBottom, settings.autoScroll) {
        if (settings.autoScroll && stickToBottom && messages.isNotEmpty()) {
            val targetIndex = if (isStreaming) messages.size else messages.lastIndex
            listState.scrollToItem(index = targetIndex, scrollOffset = Int.MAX_VALUE / 2)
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
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isStreaming) {
                                BreathingStatusDot()
                            }
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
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
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 18.dp),
            ) {
                if (showSlashMenu) {
                    val q = lastToken.drop(1).lowercase()
                    val matched = slashCommands.filter {
                        q.isEmpty() || it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
                    }
                    if (matched.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 210.dp)
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            itemsIndexed(matched, key = { idx, it -> "$idx:${it.source}:${it.name}" }) { _, cmd ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            setDraftAtEnd(draft.dropLast(lastToken.length) + "/${cmd.name} ")
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "/${cmd.name}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (cmd.description.isNotBlank()) {
                                        Text(
                                            text = cmd.description.replace('\n', ' ').trim(),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (showFileMenu && fileSuggestions.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(fileSuggestions, key = { idx, f -> "$idx:$f" }) { _, file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        setDraftAtEnd(draft.dropLast(lastToken.length) + "@$file ")
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Text("@$file", fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Quiet single-line telemetry strip above composer
                val statsParts = buildList {
                    if (telemetry.contextWindow > 0) {
                        val pct = ((telemetry.contextTokens * 100) / telemetry.contextWindow).coerceIn(0, 100)
                        add("ctx ${formatTok(telemetry.contextTokens)}/${formatTok(telemetry.contextWindow)} ($pct%)")
                    }
                    if (telemetry.inputTokens > 0 || telemetry.outputTokens > 0) {
                        add("in ${formatTok(telemetry.inputTokens)} · out ${formatTok(telemetry.outputTokens)}")
                    }
                    telemetry.tps?.let { add("${String.format("%.1f", it)} tok/s") }
                    telemetry.ttftMs?.let { ms ->
                        val s = if (ms >= 1000) "${String.format("%.2f", ms / 1000.0)}s" else "${ms}ms"
                        add("TTFT $s")
                    }
                }
                if (statsParts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 6.dp, end = 6.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statsParts.joinToString(" · "),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Floating unified rounded composer with Model + Thinking inside bottom-left
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                        .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                ) {
                    if (pendingImages.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pendingImages.forEach { img ->
                                val bmp = remember(img.id) {
                                    runCatching {
                                        val bytes = Base64.decode(img.base64Data, Base64.DEFAULT)
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                    }.getOrNull()
                                }
                                Box(modifier = Modifier.size(54.dp)) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = img.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(2.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xB3000000))
                                            .clickable { onRemovePendingImage(img.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "移除图片",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp, max = 120.dp),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = "/ 命令 · @ 文件 · 输入指令",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                        BasicTextField(
                            value = draftField,
                            onValueChange = { tfv ->
                                draftField = tfv
                                if (tfv.text != draft) onDraftChange(tfv.text)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            maxLines = 5,
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val modelLabel = telemetry.modelId?.substringAfterLast('/') ?: "默认模型"
                            val thinkingLabel = telemetry.thinkingLevel ?: "medium"

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                    .clickable { showModelDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "$modelLabel ▾",
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                    .clickable { showThinkingDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "思考:$thinkingLabel ▾",
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "添加图片或文件",
                                    modifier = Modifier.size(19.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("图片", fontSize = 13.5.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showAttachMenu = false
                                        imagePicker.launch("image/*")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("文件", fontSize = 13.5.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showAttachMenu = false
                                        filePicker.launch("*/*")
                                    },
                                )
                            }
                        }

                        val showStop = isStreaming && draft.isBlank() && pendingImages.isEmpty()
                        FilledIconButton(
                            onClick = {
                                if (showStop) onAbort()
                                else if (draft.isNotBlank() || pendingImages.isNotEmpty()) {
                                    val toSend = draft.trim()
                                    stickToBottom = true
                                    setDraftAtEnd("")
                                    onSend(toSend)
                                    scope.launch {
                                        if (messages.isNotEmpty()) {
                                            listState.scrollToItem(index = messages.lastIndex, scrollOffset = Int.MAX_VALUE / 2)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(34.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = if (showStop) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                                contentDescription = if (showStop) "停止" else "发送",
                                modifier = Modifier.size(18.dp),
                            )
                        }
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (msg.steps.isNotEmpty()) {
                                msg.steps.forEachIndexed { sIdx, step ->
                                    when (step) {
                                        is AssistantStep.Thinking -> {
                                            val initOpen = when (settings.thinkingPolicy) {
                                                ExpandPolicy.ALWAYS_OPEN -> true
                                                ExpandPolicy.ALWAYS_COLLAPSED -> false
                                                ExpandPolicy.LIVE_ONLY -> step.live
                                            }
                                            var open by remember(step.id, settings.thinkingPolicy, step.live) { mutableStateOf(initOpen) }
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = if (step.live) "正在思考 ›" else "思考了 ${step.duration} ›",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 11.5.sp,
                                                    modifier = Modifier.clickable { open = !open },
                                                )
                                                AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                                    Box(modifier = Modifier.padding(start = 12.dp)) {
                                                        MarkdownText(
                                                            markdown = step.text,
                                                            fontSize = 11.5.sp,
                                                            codeWrap = settings.codeWrap,
                                                            onClickFileRef = onClickFileRef,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        is AssistantStep.Skill -> {
                                            val skill = step.skill
                                            var open by remember("${msg.id}-sk-$sIdx", settings.skillPolicy) {
                                                mutableStateOf(settings.skillPolicy == ExpandPolicy.ALWAYS_OPEN)
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                        }
                                        is AssistantStep.Tool -> {
                                            val tool = step.action
                                            val initOpen = when (settings.toolPolicy) {
                                                ExpandPolicy.ALWAYS_OPEN -> true
                                                ExpandPolicy.ALWAYS_COLLAPSED -> false
                                                ExpandPolicy.LIVE_ONLY -> tool.live
                                            }
                                            var open by remember(tool.id.ifEmpty { "${msg.id}-t-$sIdx" }, settings.toolPolicy, tool.live) { mutableStateOf(initOpen) }
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .clickable { open = !open }
                                                        .padding(vertical = 3.dp, horizontal = 2.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = "${tool.kind}  ${tool.target}",
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(tool.stat, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                        is AssistantStep.Text -> {
                                            if (step.text.isNotBlank()) {
                                                MarkdownText(
                                                    markdown = step.text,
                                                    fontSize = bodyFontSize,
                                                    codeWrap = settings.codeWrap,
                                                    onClickFileRef = onClickFileRef,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                            // 1. Legacy Thinking trace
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

                            // 6. Rich Markdown Body (legacy when steps is empty) + compact icon footer tightly grouped
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (msg.steps.isEmpty() && msg.text.isNotBlank()) {
                                    MarkdownText(
                                        markdown = msg.text,
                                        fontSize = bodyFontSize,
                                        codeWrap = settings.codeWrap,
                                        onClickFileRef = onClickFileRef,
                                    )
                                }

                                // 7. Copy & Fork Icon Footer Actions (hidden while this assistant turn is still streaming)
                                val isCurrentStreamingMsg = isStreaming && idx == messages.lastIndex
                                if (!isCurrentStreamingMsg) {
                                    var copied by remember(msg.id) { mutableStateOf(false) }
                                    LaunchedEffect(copied) {
                                        if (copied) {
                                            kotlinx.coroutines.delay(1200)
                                            copied = false
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (msg.text.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .clickable {
                                                        clipboard.setText(AnnotatedString(msg.text))
                                                        copied = true
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                    contentDescription = "复制",
                                                    modifier = Modifier.size(15.dp),
                                                    tint = if (copied) Color(0xFF6EC49C) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .clickable { onForkAt(idx) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CallSplit,
                                                contentDescription = "创建分支",
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isStreaming) {
                    item(key = "__agent_live_status__") {
                        AgentLiveStatusRow(
                            phase = agentPhase.ifBlank { "正在工作" },
                        )
                    }
                }
            }

            // Subtle floating "scroll to bottom" button when user scrolled up
            AnimatedVisibility(
                visible = !stickToBottom && messages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = 12.dp),
            ) {
                Surface(
                    onClick = {
                        stickToBottom = true
                        scope.launch {
                            if (messages.isNotEmpty()) {
                                listState.animateScrollToItem(index = messages.lastIndex, scrollOffset = Int.MAX_VALUE / 2)
                            }
                        }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "回到底部",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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

    // Read-only Mobile Diff Viewer Dialog
    if (showChangesDialog) {
        var wrapDiff by remember { mutableStateOf(false) }
        val expandedFiles = remember { mutableStateMapOf<String, Boolean>() }
        AlertDialog(
            onDismissRequest = { showChangesDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("变更 (${changedFiles.size})", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(
                        onClick = { wrapDiff = !wrapDiff },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            if (wrapDiff) "折行" else "横向滚动",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                if (changedFiles.isEmpty()) {
                    Text("暂无未提交变更。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(changedFiles, key = { _, f -> f.path }) { idx, f ->
                            val isOpen = expandedFiles[f.path] ?: (idx == 0)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedFiles[f.path] = !isOpen },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        if (isOpen) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        f.path,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (f.additions > 0) {
                                        Text("+${f.additions}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color(0xFF4CAF78))
                                    }
                                    if (f.deletions > 0) {
                                        Text("-${f.deletions}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color(0xFFDF7373))
                                    }
                                }
                                if (isOpen && f.diff.isNotBlank()) {
                                    val lines = remember(f.diff) { f.diff.lines().take(180) }
                                    val scrollMod = if (wrapDiff) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                    Column(
                                        modifier = scrollMod
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(vertical = 4.dp),
                                    ) {
                                        lines.forEachIndexed { lineIdx, rawLine ->
                                            val bg = when {
                                                rawLine.startsWith("+") && !rawLine.startsWith("+++") -> Color(0x1E3DAA6D)
                                                rawLine.startsWith("-") && !rawLine.startsWith("---") -> Color(0x1EE05252)
                                                rawLine.startsWith("@@") -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                else -> Color.Transparent
                                            }
                                            val fg = when {
                                                rawLine.startsWith("+") && !rawLine.startsWith("+++") -> Color(0xFF2E8B57)
                                                rawLine.startsWith("-") && !rawLine.startsWith("---") -> Color(0xFFC94A4A)
                                                rawLine.startsWith("@@") -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(bg)
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = "${lineIdx + 1}",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                                    modifier = Modifier.width(24.dp),
                                                )
                                                Text(
                                                    text = rawLine,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 15.sp,
                                                    color = fg,
                                                    softWrap = wrapDiff,
                                                )
                                            }
                                        }
                                    }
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

    // Interactive Extension UI Request Modal (ask_question: select / input / editor)
    pendingUiRequest?.let { req ->
        var inputValue by remember(req.requestId) { mutableStateOf(req.prefill.orEmpty()) }
        AlertDialog(
            onDismissRequest = onCancelUiRequest,
            title = {
                Text(
                    text = req.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp,
                )
            },
            text = {
                when (req.method) {
                    "select" -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(req.options, key = { idx, opt -> "$idx:$opt" }) { _, option ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                        .clickable { onRespondUiValue(option) }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = option,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = inputValue,
                            onValueChange = { inputValue = it },
                            placeholder = { Text(req.placeholder ?: "输入你的回答…", fontSize = 13.sp) },
                            singleLine = req.method == "input",
                            minLines = if (req.method == "editor") 3 else 1,
                            maxLines = if (req.method == "editor") 6 else 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                if (req.method != "select") {
                    Button(
                        onClick = { onRespondUiValue(inputValue) },
                        enabled = inputValue.isNotBlank(),
                    ) { Text("提交") }
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelUiRequest) { Text("取消") }
            },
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

    // Model Picker Dialog
    if (showModelDialog) {
        val filtered = availableModels.filter {
            modelSearch.isBlank() ||
                it.id.contains(modelSearch, ignoreCase = true) ||
                it.provider.contains(modelSearch, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("选择模型", fontSize = 15.sp) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = modelSearch,
                        onValueChange = { modelSearch = it },
                        placeholder = { Text("搜索模型或 Provider", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (filtered.isEmpty()) {
                            item {
                                Text("等待电脑端返回模型列表…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            itemsIndexed(filtered, key = { _, m -> "${m.provider}/${m.id}" }) { _, m ->
                                val selected = m.id == telemetry.modelId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                        .clickable {
                                            onSelectModel(m)
                                            showModelDialog = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.id, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${m.provider}${if (m.contextWindow > 0) " · ctx ${formatTok(m.contextWindow.toLong())}" else ""}",
                                            fontSize = 10.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModelDialog = false }) { Text("关闭") } },
        )
    }

    // Thinking Level Picker Dialog
    if (showThinkingDialog) {
        AlertDialog(
            onDismissRequest = { showThinkingDialog = false },
            title = { Text("思考强度", fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    availableThinkingLevels.forEach { lv ->
                        val selected = lv == (telemetry.thinkingLevel ?: "medium")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .clickable {
                                    onSelectThinking(lv)
                                    showThinkingDialog = false
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(lv, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThinkingDialog = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun BreathingStatusDot() {
    val transition = rememberInfiniteTransition(label = "topDot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "topDotAlpha",
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(Color(0xFF6EC49C).copy(alpha = alpha)),
    )
}

@Composable
private fun AgentLiveStatusRow(phase: String) {
    val transition = rememberInfiniteTransition(label = "agentDots")
    val d0 by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, delayMillis = 0, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot0",
    )
    val d1 by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, delayMillis = 180, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot1",
    )
    val d2 by transition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, delayMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot2",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(d0, d1, d2).forEach { a ->
                Box(
                    modifier = Modifier
                        .size(4.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6EC49C).copy(alpha = a)),
                )
            }
        }
        Crossfade(targetState = phase, label = "phaseLabel") { label ->
            Text(
                text = label,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatTok(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
    else -> n.toString()
}
