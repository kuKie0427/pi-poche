package com.pipocket.app.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pipocket.app.crypto.E2eeCrypto
import com.pipocket.app.data.AppStore
import com.pipocket.app.data.PairedHostRecord
import com.pipocket.app.model.*
import com.pipocket.app.net.ConnectionState
import com.pipocket.app.net.LocalTunnelProxy
import com.pipocket.app.net.PairedHostConfig
import com.pipocket.app.net.RelayClient
import com.pipocket.app.net.TunnelHttpResponse
import com.pipocket.app.service.RelayForegroundService
import com.pipocket.app.update.AppUpdater
import com.pipocket.app.update.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.util.UUID

@Serializable
private data class PairingUriPayload(
    val v: Int = 1,
    val relayUrl: String,
    val hostId: String,
    val hostName: String,
    val roomToken: String,
    val hostPublicKeySpkiBase64: String,
)

sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data class Chat(val workspacePath: String, val sessionId: String) : ScreenRoute
    data class Settings(val returnTo: ScreenRoute) : ScreenRoute
}

data class PiPocketUiState(
    val route: ScreenRoute = ScreenRoute.Home,
    val settings: AppSettings = AppSettings(),
    val hosts: List<PairedHostRecord> = emptyList(),
    val activeHostId: String? = null,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val latestSeq: Long = 0,
    val projects: List<String> = emptyList(),
    val sessionsByProject: Map<String, List<SessionSummaryItem>> = emptyMap(),
    val currentFsPath: String = "~",
    val fsEntries: List<FsEntryItem> = emptyList(),
    val activeSession: SessionSummaryItem? = null,
    val availableModels: List<AvailableModelItem> = emptyList(),
    val availableThinkingLevels: List<String> = listOf("off", "low", "medium", "high"),
    val telemetry: SessionTelemetryItem = SessionTelemetryItem(),
    val messages: List<ChatMessage> = emptyList(),
    val draftsBySession: Map<String, String> = emptyMap(),
    val pendingImages: List<PendingImageAttachment> = emptyList(),
    val isStreaming: Boolean = false,
    val agentPhase: String = "",
    val approvalGate: Boolean = false,
    val pendingApproval: PendingApproval? = null,
    val pendingUiRequest: PendingExtensionUiRequest? = null,
    val slashCommands: List<SlashCommandItem> = DEFAULT_COMMANDS,
    val fileSuggestions: List<String> = emptyList(),
    val changesBranch: String? = null,
    val changedFiles: List<GitChangedFileItem> = emptyList(),
    val activeFileModal: InlinePreview.FilePreview? = null,
    val availableUpdate: ReleaseInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val updateDownloadProgress: Float? = null,
    val toastMessage: String? = null,
) {
    companion object {
        val DEFAULT_COMMANDS = listOf(
            SlashCommandItem("model", "切换模型", "builtin"),
            SlashCommandItem("thinking", "调整思考深度", "builtin"),
            SlashCommandItem("compact", "压缩上下文", "builtin"),
            SlashCommandItem("new", "新建会话", "builtin"),
            SlashCommandItem("skill:tdd", "TDD Skill", "skill"),
            SlashCommandItem("skill:code-review", "Code Review Skill", "skill"),
            SlashCommandItem("subagent", "派发并行子 Agent", "extension"),
        )
    }
}

class PiPocketViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AppStore(application)
    private val relay = RelayClient()
    private val json = Json { ignoreUnknownKeys = true }
    private val tunnelProxy = LocalTunnelProxy { req -> relay.sendEncrypted(req) }

    private val _ui = MutableStateFlow(PiPocketUiState())
    val ui: StateFlow<PiPocketUiState> = _ui.asStateFlow()
    private var isAppInForeground: Boolean = true
    private var lastStatusNotifText: String = ""

    fun setAppForeground(inForeground: Boolean) {
        val wasBg = !isAppInForeground
        isAppInForeground = inForeground
        if (inForeground && wasBg && relay.state.value == ConnectionState.CONNECTED) {
            val active = _ui.value.activeSession
            if (active != null && _ui.value.route is ScreenRoute.Chat) {
                sendCmd("session_open") {
                    put("workspacePath", active.workspacePath)
                    put("sessionId", active.id)
                    active.sessionFile?.let { f -> put("sessionFile", f) }
                }
            }
        }
    }

    private fun updateLiveStatus(text: String) {
        if (text == lastStatusNotifText) return
        lastStatusNotifText = text
        RelayForegroundService.updateStatus(getApplication(), text)
    }

    init {
        viewModelScope.launch {
            store.settingsFlow.collect { s ->
                _ui.update { it.copy(settings = s, approvalGate = s.defaultApprovalGate) }
            }
        }
        viewModelScope.launch {
            combine(store.hostsFlow, store.activeHostIdFlow, store.favoritesFlow) { hosts, activeId, projects ->
                Triple(hosts, activeId, projects)
            }.collect { (hosts, activeId, projects) ->
                val resolvedId = activeId ?: hosts.firstOrNull()?.hostId
                _ui.update { it.copy(hosts = hosts, activeHostId = resolvedId, projects = projects) }
                val active = hosts.firstOrNull { it.hostId == resolvedId }
                if (active != null && relay.state.value == ConnectionState.DISCONNECTED) {
                    connectHost(active)
                }
                if (relay.state.value == ConnectionState.CONNECTED) {
                    projects.forEach { loadSessions(it) }
                }
            }
        }
        viewModelScope.launch {
            relay.state.collect { conn ->
                _ui.update { it.copy(connectionState = conn) }
                when (conn) {
                    ConnectionState.CONNECTED -> {
                        updateLiveStatus("已连接")
                        browseDirectory(_ui.value.currentFsPath)
                        loadAllSessions()
                        _ui.value.projects.forEach { loadSessions(it) }
                        val active = _ui.value.activeSession
                        if (active != null && _ui.value.route is ScreenRoute.Chat) {
                            sendCmd("session_open") {
                                put("workspacePath", active.workspacePath)
                                put("sessionId", active.id)
                                active.sessionFile?.let { f -> put("sessionFile", f) }
                            }
                        }
                    }
                    ConnectionState.CONNECTING -> updateLiveStatus("正在连接中继…")
                    ConnectionState.DISCONNECTED -> updateLiveStatus("等待重连…")
                }
            }
        }
        viewModelScope.launch {
            relay.latestSeq.collect { seq -> _ui.update { it.copy(latestSeq = seq) } }
        }
        viewModelScope.launch {
            relay.incoming.collect { obj ->
                runCatching { handleHostMessage(obj) }.onFailure { err ->
                    showToast("消息解析异常: ${err.message}")
                }
            }
        }
    }

    private fun connectHost(record: PairedHostRecord) {
        val aesKey = E2eeCrypto.deriveSharedAesKey(record.localPrivateKeyPkcs8Base64, record.hostPublicKeySpkiBase64)
        relay.connect(
            PairedHostConfig(
                hostId = record.hostId,
                hostName = record.hostName,
                relayUrl = record.relayUrl,
                roomToken = record.roomToken,
                peerId = record.peerId,
                localPublicKeySpkiBase64 = record.localPublicKeySpkiBase64,
                aesKey = aesKey,
            ),
        )
    }

    fun pairFromUri(uriText: String): Result<PairedHostRecord> = runCatching {
        val cleaned = uriText.trim()
        val encoded = if (cleaned.startsWith("pipocket://")) {
            Uri.parse(cleaned).getQueryParameter("d") ?: error("缺少配对参数 d")
        } else {
            cleaned
        }
        val decodedBytes = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val payload = json.decodeFromString<PairingUriPayload>(String(decodedBytes, Charsets.UTF_8))
        val localKeys = E2eeCrypto.generateX25519KeyPair()
        val record = PairedHostRecord(
            hostId = payload.hostId,
            hostName = payload.hostName,
            relayUrl = payload.relayUrl,
            roomToken = payload.roomToken,
            hostPublicKeySpkiBase64 = payload.hostPublicKeySpkiBase64,
            localPrivateKeyPkcs8Base64 = localKeys.privateKeyPkcs8Base64,
            localPublicKeySpkiBase64 = localKeys.publicKeySpkiBase64,
            peerId = "android-${UUID.randomUUID().toString().take(8)}",
        )
        viewModelScope.launch {
            store.saveHost(record)
            connectHost(record)
            showToast("已绑定 ${record.hostName}")
        }
        record
    }

    fun selectHost(hostId: String) {
        viewModelScope.launch {
            store.setActiveHost(hostId)
            val record = _ui.value.hosts.firstOrNull { it.hostId == hostId } ?: return@launch
            relay.disconnect()
            connectHost(record)
        }
    }

    fun updateSettings(settings: AppSettings) {
        viewModelScope.launch { store.saveSettings(settings) }
    }

    fun addProject(path: String) {
        viewModelScope.launch {
            if (path !in _ui.value.projects) {
                store.toggleFavorite(path)
            }
            loadSessions(path)
            showToast("已添加项目 ${path.substringAfterLast('/').ifEmpty { "/" }}")
        }
    }

    fun removeProject(path: String) {
        viewModelScope.launch {
            if (path in _ui.value.projects) {
                store.toggleFavorite(path)
            }
        }
    }

    fun navigate(route: ScreenRoute) {
        _ui.update { it.copy(route = route) }
        when (route) {
            is ScreenRoute.Home -> _ui.value.projects.forEach { loadSessions(it) }
            is ScreenRoute.Chat -> requestWorkspaceChanges(route.workspacePath)
            is ScreenRoute.Settings -> Unit
        }
    }

    fun browseDirectory(path: String) {
        _ui.update { it.copy(currentFsPath = path) }
        sendCmd("fs_list") { put("path", path) }
    }

    fun loadAllSessions() {
        sendCmd("sessions_list") {
            put("workspacePath", "*")
        }
    }

    fun loadSessions(workspacePath: String) {
        sendCmd("sessions_list") { put("workspacePath", workspacePath) }
    }

    fun createQuickSession(workspacePath: String) {
        val tempId = "sess-${System.currentTimeMillis()}"
        val summary = SessionSummaryItem(
            id = tempId,
            title = "新会话",
            workspacePath = workspacePath,
            model = "default",
            thinkingLevel = "medium",
        )
        _ui.update { cur ->
            val currentList = cur.sessionsByProject[workspacePath].orEmpty()
            cur.copy(
                activeSession = summary,
                sessionsByProject = cur.sessionsByProject + (workspacePath to (listOf(summary) + currentList)),
                messages = emptyList(),
                route = ScreenRoute.Chat(workspacePath, tempId),
            )
        }
        sendCmd("session_create") {
            put("workspacePath", workspacePath)
        }
        requestWorkspaceChanges(workspacePath)
    }

    fun openSession(session: SessionSummaryItem) {
        val switching = _ui.value.activeSession?.id != session.id
        _ui.update {
            it.copy(
                activeSession = session,
                messages = if (switching) emptyList() else it.messages,
                route = ScreenRoute.Chat(session.workspacePath, session.id),
            )
        }
        sendCmd("session_open") {
            put("workspacePath", session.workspacePath)
            put("sessionId", session.id)
            session.sessionFile?.let { f -> put("sessionFile", f) }
        }
        requestWorkspaceChanges(session.workspacePath)
    }

    fun forkSessionAt(messageIndex: Int) {
        val session = _ui.value.activeSession ?: return
        val targetMsg = _ui.value.messages.getOrNull(messageIndex) ?: return
        val entryId = targetMsg.entryId ?: targetMsg.id
        sendCmd("session_fork") {
            put("sessionId", session.id)
            put("entryId", entryId)
        }
        val forked = session.copy(
            id = "fork-${System.currentTimeMillis()}",
            title = "分支 · ${session.title.removePrefix("分支 · ")}",
        )
        _ui.update { cur ->
            val currentList = cur.sessionsByProject[forked.workspacePath].orEmpty()
            cur.copy(
                activeSession = forked,
                messages = cur.messages.take(messageIndex + 1),
                sessionsByProject = cur.sessionsByProject + (forked.workspacePath to (listOf(forked) + currentList)),
                route = ScreenRoute.Chat(forked.workspacePath, forked.id),
            )
        }
        showToast("已创建分支会话")
    }

    fun updateDraft(sessionId: String, text: String) {
        _ui.update { cur ->
            cur.copy(draftsBySession = cur.draftsBySession + (sessionId to text))
        }
    }

    fun attachImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val resolver = getApplication<Application>().contentResolver
            val added = mutableListOf<PendingImageAttachment>()
            for (uri in uris) {
                runCatching {
                    val raw = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                    val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@runCatching
                    val maxDim = 1920
                    val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
                        val ratio = maxDim.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * ratio).toInt().coerceAtLeast(1),
                            (bmp.height * ratio).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else bmp
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    var name = "image.jpg"
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && idx >= 0) name = cursor.getString(idx)
                    }
                    added.add(
                        PendingImageAttachment(
                            id = "img-${System.currentTimeMillis()}-${added.size}",
                            name = name,
                            base64Data = b64,
                            mimeType = "image/jpeg",
                        ),
                    )
                }
            }
            if (added.isNotEmpty()) {
                _ui.update { it.copy(pendingImages = it.pendingImages + added) }
            }
        }
    }

    fun removePendingImage(id: String) {
        _ui.update { cur ->
            cur.copy(pendingImages = cur.pendingImages.filterNot { it.id == id })
        }
    }

    fun renameSession(session: SessionSummaryItem, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        _ui.update { cur ->
            val updatedList = cur.sessionsByProject[session.workspacePath].orEmpty().map { s ->
                if (s.id == session.id) s.copy(title = trimmed) else s
            }
            cur.copy(
                sessionsByProject = cur.sessionsByProject + (session.workspacePath to updatedList),
                activeSession = if (cur.activeSession?.id == session.id) cur.activeSession.copy(title = trimmed) else cur.activeSession,
            )
        }
        sendCmd("session_rename") {
            put("workspacePath", session.workspacePath)
            put("sessionId", session.id)
            session.sessionFile?.let { f -> put("sessionFile", f) }
            put("title", trimmed)
        }
        showToast("已重命名会话")
    }

    fun deleteSession(session: SessionSummaryItem) {
        _ui.update { cur ->
            val updatedList = cur.sessionsByProject[session.workspacePath].orEmpty().filterNot { it.id == session.id }
            cur.copy(
                sessionsByProject = cur.sessionsByProject + (session.workspacePath to updatedList),
            )
        }
        sendCmd("session_delete") {
            put("workspacePath", session.workspacePath)
            put("sessionId", session.id)
            session.sessionFile?.let { f -> put("sessionFile", f) }
        }
        showToast("已移入废纸篓")
    }

    fun sendPrompt(text: String, imageBase64: String? = null, imageMime: String = "image/png") {
        val session = _ui.value.activeSession ?: return
        val pending = _ui.value.pendingImages
        val allImages = buildList {
            if (imageBase64 != null) {
                add(PendingImageAttachment("inline-${System.currentTimeMillis()}", "图片附件", imageBase64, imageMime))
            }
            addAll(pending)
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty() && allImages.isEmpty()) return

        val streaming = _ui.value.isStreaming
        val userMsg = ChatMessage(
            id = "u-${System.currentTimeMillis()}",
            isUser = true,
            text = cleanText.ifEmpty { "[图片]" },
            queued = streaming,
            previews = allImages.map { InlinePreview.ImagePreview(it.name, it.base64Data, it.mimeType) },
        )
        _ui.update { cur ->
            val routeSessionId = (cur.route as? ScreenRoute.Chat)?.sessionId
            val cleanedDrafts = cur.draftsBySession - session.id - listOfNotNull(routeSessionId)
            cur.copy(
                messages = cur.messages + userMsg,
                isStreaming = true,
                agentPhase = "正在思考",
                pendingImages = emptyList(),
                draftsBySession = cleanedDrafts,
            )
        }
        updateLiveStatus("正在处理请求…")

        sendCmd("session_prompt") {
            put("sessionId", session.id)
            put("message", cleanText.ifEmpty { "请查看附带的图片" })
            if (streaming) put("streamingBehavior", "steer")
            if (allImages.isNotEmpty()) {
                put("images", buildJsonArray {
                    allImages.forEach { img ->
                        add(buildJsonObject {
                            put("type", "image")
                            put("data", img.base64Data)
                            put("mimeType", img.mimeType)
                        })
                    }
                })
            }
        }
    }

    fun abortTurn() {
        val session = _ui.value.activeSession ?: return
        sendCmd("session_abort") { put("sessionId", session.id) }
        _ui.update { it.copy(isStreaming = false, agentPhase = "") }
    }

    fun selectModel(model: AvailableModelItem) {
        val session = _ui.value.activeSession ?: return
        _ui.update { cur ->
            cur.copy(
                activeSession = session.copy(model = model.id),
                telemetry = cur.telemetry.copy(
                    modelProvider = model.provider,
                    modelId = model.id,
                    contextWindow = if (model.contextWindow > 0) model.contextWindow.toLong() else cur.telemetry.contextWindow,
                ),
            )
        }
        sendCmd("session_set_model") {
            put("sessionId", session.id)
            put("provider", model.provider)
            put("modelId", model.id)
        }
        showToast("已切换模型 ${model.id}")
    }

    fun selectThinkingLevel(level: String) {
        val session = _ui.value.activeSession ?: return
        _ui.update { cur ->
            cur.copy(
                activeSession = session.copy(thinkingLevel = level),
                telemetry = cur.telemetry.copy(thinkingLevel = level),
            )
        }
        sendCmd("session_set_thinking") {
            put("sessionId", session.id)
            put("level", level)
        }
        showToast("思考强度已设为 $level")
    }

    fun toggleApprovalGate() {
        val next = !_ui.value.approvalGate
        _ui.update { it.copy(approvalGate = next) }
        val session = _ui.value.activeSession ?: return
        sendCmd("session_set_approval_gate") {
            put("sessionId", session.id)
            put("enabled", next)
        }
    }

    fun respondApproval(confirmed: Boolean) {
        val req = _ui.value.pendingApproval ?: return
        _ui.update { it.copy(pendingApproval = null) }
        sendCmd("approval_response") {
            put("sessionId", req.sessionId)
            put("requestId", req.requestId)
            put("confirmed", confirmed)
        }
    }

    fun respondExtensionUiValue(value: String) {
        val req = _ui.value.pendingUiRequest ?: return
        _ui.update { it.copy(pendingUiRequest = null) }
        sendCmd("extension_ui_response") {
            put("sessionId", req.sessionId)
            put("requestId", req.requestId)
            put("value", value)
        }
        updateLiveStatus("正在处理回答…")
    }

    fun cancelExtensionUiRequest() {
        val req = _ui.value.pendingUiRequest ?: return
        _ui.update { it.copy(pendingUiRequest = null) }
        sendCmd("extension_ui_response") {
            put("sessionId", req.sessionId)
            put("requestId", req.requestId)
            put("cancelled", true)
        }
    }

    fun searchWorkspaceFiles(query: String) {
        val ws = _ui.value.activeSession?.workspacePath ?: return
        sendCmd("fs_search_files") {
            put("workspacePath", ws)
            put("query", query)
            put("limit", 20)
        }
    }

    fun requestFilePreview(relativePath: String) {
        val ws = _ui.value.activeSession?.workspacePath ?: return
        sendCmd("fs_read_file") {
            put("workspacePath", ws)
            put("relativePath", relativePath)
            put("maxLines", 500)
        }
    }

    fun dismissFileModal() {
        _ui.update { it.copy(activeFileModal = null) }
    }

    fun requestWorkspaceChanges(workspacePath: String) {
        sendCmd("session_get_changes") { put("workspacePath", workspacePath) }
    }

    fun startLocalWebPreview(port: Int): String = tunnelProxy.start(port)

    fun uploadFileUri(uri: Uri, onCompleteInsertRef: (String) -> Unit) {
        val ws = _ui.value.activeSession?.workspacePath ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val resolver = getApplication<Application>().contentResolver
            var fileName = "upload.bin"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) fileName = cursor.getString(idx)
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
            if (bytes.size > 20 * 1024 * 1024) {
                showToast("文件超过 20MB 上限")
                return@launch
            }
            val chunkSize = 128 * 1024
            val totalChunks = ((bytes.size + chunkSize - 1) / chunkSize).coerceAtLeast(1)
            val uploadId = UUID.randomUUID().toString()
            for (i in 0 until totalChunks) {
                val start = i * chunkSize
                val end = minOf(bytes.size, start + chunkSize)
                val slice = bytes.copyOfRange(start, end)
                sendCmd("upload_chunk") {
                    put("workspacePath", ws)
                    put("uploadId", uploadId)
                    put("fileName", fileName)
                    put("chunkIndex", i)
                    put("totalChunks", totalChunks)
                    put("totalBytes", bytes.size)
                    put("dataBase64", Base64.encodeToString(slice, Base64.NO_WRAP))
                }
            }
            onCompleteInsertRef("@.pi-pocket/uploads/$fileName ")
            showToast("已分片加密上传 $fileName")
        }
    }

    private fun handleHostMessage(obj: JsonObject) {
        when (obj["type"]?.jsonPrimitive?.content) {
            "fs_list_result" -> {
                val path = obj["path"]?.jsonPrimitive?.content ?: "~"
                val entries = obj["entries"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    FsEntryItem(
                        name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        path = o["path"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        gitBranch = o["gitBranch"]?.jsonPrimitive?.contentOrNull,
                    )
                } ?: emptyList()
                _ui.update { it.copy(currentFsPath = path, fsEntries = entries) }
            }
            "fs_read_file_result" -> {
                val preview = InlinePreview.FilePreview(
                    path = obj["relativePath"]?.jsonPrimitive?.content ?: "",
                    content = obj["content"]?.jsonPrimitive?.content ?: "",
                    truncated = obj["truncated"]?.jsonPrimitive?.booleanOrNull ?: false,
                    totalLines = obj["totalLines"]?.jsonPrimitive?.intOrNull ?: 0,
                )
                _ui.update { it.copy(activeFileModal = preview) }
            }
            "fs_search_files_result" -> {
                val files = obj["files"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                _ui.update { it.copy(fileSuggestions = files) }
            }
            "sessions_list_result" -> {
                val wsPath = obj["workspacePath"]?.jsonPrimitive?.content ?: return
                val list = obj["sessions"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    val updatedMs = o["updatedAt"]?.jsonPrimitive?.doubleOrNull?.toLong()
                    SessionSummaryItem(
                        id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        sessionFile = o["sessionFile"]?.jsonPrimitive?.contentOrNull,
                        title = o["title"]?.jsonPrimitive?.content ?: "会话",
                        workspacePath = o["workspacePath"]?.jsonPrimitive?.content ?: wsPath,
                        model = o["model"]?.jsonPrimitive?.contentOrNull ?: "default",
                        thinkingLevel = o["thinkingLevel"]?.jsonPrimitive?.contentOrNull ?: "medium",
                        updatedLabel = formatRelativeTime(updatedMs),
                        fromTerminal = o["source"]?.jsonPrimitive?.content == "terminal",
                        lockedByTerminal = o["lockedByOtherProcess"]?.jsonPrimitive?.booleanOrNull ?: false,
                    )
                } ?: emptyList()
                if (wsPath == "*") {
                    val grouped = list.groupBy { it.workspacePath }
                    _ui.update { cur ->
                        val mergedProjects = (cur.projects + grouped.keys).distinct()
                        cur.copy(
                            projects = mergedProjects,
                            sessionsByProject = cur.sessionsByProject + grouped,
                        )
                    }
                } else {
                    _ui.update { cur ->
                        cur.copy(sessionsByProject = cur.sessionsByProject + (wsPath to list))
                    }
                }
            }
            "session_ready" -> {
                val sObj = obj["session"]?.jsonObject ?: return
                val id = sObj["id"]?.jsonPrimitive?.content ?: return
                val wsPath = sObj["workspacePath"]?.jsonPrimitive?.content ?: _ui.value.activeSession?.workspacePath.orEmpty()
                val readySession = SessionSummaryItem(
                    id = id,
                    sessionFile = sObj["sessionFile"]?.jsonPrimitive?.contentOrNull,
                    title = sObj["title"]?.jsonPrimitive?.content ?: "新会话",
                    workspacePath = wsPath,
                    model = sObj["model"]?.jsonPrimitive?.contentOrNull ?: "default",
                    thinkingLevel = sObj["thinkingLevel"]?.jsonPrimitive?.contentOrNull ?: "medium",
                    fromTerminal = false,
                    lockedByTerminal = false,
                )
                val models = obj["availableModels"]?.jsonArray?.mapNotNull { el ->
                    val m = el.jsonObject
                    AvailableModelItem(
                        provider = m["provider"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        id = m["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        name = m["name"]?.jsonPrimitive?.contentOrNull,
                        contextWindow = m["contextWindow"]?.jsonPrimitive?.intOrNull ?: 0,
                    )
                } ?: _ui.value.availableModels
                val levels = obj["availableThinkingLevels"]?.jsonArray?.map { it.jsonPrimitive.content }
                    ?: _ui.value.availableThinkingLevels
                val tel = obj["telemetry"]?.jsonObject?.let { parseTelemetry(it) } ?: _ui.value.telemetry
                val historyMsgs = obj["messages"]?.jsonArray?.let { parseHistoryMessages(it) }
                val cmds = obj["commands"]?.jsonArray?.mapNotNull { el ->
                    val c = el.jsonObject
                    val name = c["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    SlashCommandItem(
                        name = name,
                        description = c["description"]?.jsonPrimitive?.contentOrNull ?: "",
                        source = c["source"]?.jsonPrimitive?.contentOrNull ?: "builtin",
                    )
                }?.takeIf { it.isNotEmpty() }
                _ui.update { cur ->
                    val existing = cur.sessionsByProject[wsPath].orEmpty().filterNot { it.id == id || it.id == cur.activeSession?.id }
                    val resolvedMessages = when {
                        historyMsgs != null && historyMsgs.isNotEmpty() -> historyMsgs
                        historyMsgs != null && cur.messages.isEmpty() -> emptyList()
                        else -> cur.messages
                    }
                    val curRoute = cur.route
                    val nextRoute = if (curRoute is ScreenRoute.Chat && curRoute.workspacePath == wsPath) {
                        ScreenRoute.Chat(wsPath, id)
                    } else curRoute
                    val oldRouteId = (curRoute as? ScreenRoute.Chat)?.sessionId
                    val migratedDrafts = if (oldRouteId != null && oldRouteId != id && cur.draftsBySession.containsKey(oldRouteId)) {
                        (cur.draftsBySession - oldRouteId) + (id to cur.draftsBySession[oldRouteId].orEmpty())
                    } else cur.draftsBySession
                    cur.copy(
                        route = nextRoute,
                        activeSession = readySession,
                        availableModels = models,
                        availableThinkingLevels = levels,
                        telemetry = tel,
                        messages = resolvedMessages,
                        draftsBySession = migratedDrafts,
                        slashCommands = cmds ?: cur.slashCommands,
                        sessionsByProject = cur.sessionsByProject + (wsPath to (listOf(readySession) + existing)),
                    )
                }
            }
            "session_telemetry" -> {
                val telObj = obj["telemetry"]?.jsonObject ?: return
                val parsed = parseTelemetry(telObj)
                _ui.update { cur ->
                    cur.copy(
                        telemetry = parsed,
                        activeSession = cur.activeSession?.copy(
                            model = parsed.modelId ?: cur.activeSession.model,
                            thinkingLevel = parsed.thinkingLevel ?: cur.activeSession.thinkingLevel,
                        ),
                    )
                }
            }
            "session_changes_result" -> {
                val branch = obj["branch"]?.jsonPrimitive?.contentOrNull
                val files = obj["files"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    GitChangedFileItem(
                        path = o["path"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        status = o["status"]?.jsonPrimitive?.content ?: "M",
                        additions = o["additions"]?.jsonPrimitive?.intOrNull ?: 0,
                        deletions = o["deletions"]?.jsonPrimitive?.intOrNull ?: 0,
                        diff = o["diff"]?.jsonPrimitive?.content ?: "",
                    )
                } ?: emptyList()
                _ui.update { it.copy(changesBranch = branch, changedFiles = files) }
            }
            "approval_request" -> {
                val req = PendingApproval(
                    sessionId = obj["sessionId"]?.jsonPrimitive?.content ?: "",
                    requestId = obj["requestId"]?.jsonPrimitive?.content ?: "",
                    title = obj["title"]?.jsonPrimitive?.content ?: "Bash 审批",
                    command = obj["command"]?.jsonPrimitive?.content ?: "",
                )
                _ui.update { it.copy(pendingApproval = req) }
                updateLiveStatus("等待 Bash 审批")
                if (!isAppInForeground) {
                    RelayForegroundService.notifyAlert(getApplication(), "需要 Bash 执行审批", req.command.take(80))
                }
            }
            "extension_ui_request" -> {
                val method = obj["method"]?.jsonPrimitive?.contentOrNull ?: return
                if (method == "notify") {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull
                    if (!msg.isNullOrBlank()) showToast(msg)
                    return
                }
                val req = PendingExtensionUiRequest(
                    sessionId = obj["sessionId"]?.jsonPrimitive?.contentOrNull ?: "",
                    requestId = obj["requestId"]?.jsonPrimitive?.contentOrNull ?: "",
                    method = method,
                    title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "请确认",
                    message = obj["message"]?.jsonPrimitive?.contentOrNull ?: "",
                    options = (obj["options"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
                    placeholder = obj["placeholder"]?.jsonPrimitive?.contentOrNull,
                    prefill = obj["prefill"]?.jsonPrimitive?.contentOrNull,
                )
                _ui.update { it.copy(pendingUiRequest = req) }
                updateLiveStatus("等待你的回答")
                if (!isAppInForeground) {
                    RelayForegroundService.notifyAlert(getApplication(), "Pi 等待你的回答", req.title.take(80), idOffset = 2)
                }
            }
            "http_tunnel_response" -> {
                val tunnelId = obj["tunnelId"]?.jsonPrimitive?.content ?: return
                val status = obj["status"]?.jsonPrimitive?.intOrNull ?: 200
                val headers = obj["headers"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap()
                val body = Base64.decode(obj["bodyBase64"]?.jsonPrimitive?.content ?: "", Base64.DEFAULT)
                tunnelProxy.onTunnelResponse(tunnelId, TunnelHttpResponse(status, headers, body))
            }
            "pi_rpc_event" -> {
                val ev = obj["event"]?.jsonObject ?: return
                applyPiRpcEvent(ev)
            }
        }
    }

    private fun formatRelativeTime(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "刚刚"
        val diffSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "刚刚"
            diffSec < 3600 -> "${diffSec / 60} 分钟前"
            diffSec < 86400 -> "${diffSec / 3600} 小时前"
            diffSec < 86400 * 7 -> "${diffSec / 86400} 天前"
            else -> java.text.SimpleDateFormat("MM-dd", java.util.Locale.getDefault()).format(java.util.Date(epochMs))
        }
    }

    private fun parseHistoryMessages(arr: JsonArray): List<ChatMessage> {
        val result = mutableListOf<ChatMessage>()
        arr.forEachIndexed { idx, el ->
            val m = runCatching { el.jsonObject }.getOrNull() ?: return@forEachIndexed
            val role = m["role"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
            when (role) {
                "user" -> {
                    val contentEl = m["content"]
                    val textBuilder = StringBuilder()
                    val previews = mutableListOf<InlinePreview>()
                    when (contentEl) {
                        is JsonPrimitive -> textBuilder.append(contentEl.content)
                        is JsonArray -> {
                            contentEl.forEach { partEl ->
                                val part = runCatching { partEl.jsonObject }.getOrNull() ?: return@forEach
                                when (part["type"]?.jsonPrimitive?.contentOrNull) {
                                    "text" -> {
                                        val t = part["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                        if (t.isNotEmpty()) {
                                            if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                                            textBuilder.append(t)
                                        }
                                    }
                                    "image" -> {
                                        val data = part["data"]?.jsonPrimitive?.contentOrNull
                                        val mime = part["mimeType"]?.jsonPrimitive?.contentOrNull ?: "image/png"
                                        if (!data.isNullOrBlank()) {
                                            previews.add(InlinePreview.ImagePreview("图片附件", data, mime))
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                    val text = textBuilder.toString().trim()
                    if (text.isNotEmpty() || previews.isNotEmpty()) {
                        result.add(
                            ChatMessage(
                                id = "hist-u-$idx",
                                isUser = true,
                                text = text,
                                previews = previews,
                            ),
                        )
                    }
                }
                "assistant" -> {
                    val contentArr = runCatching { m["content"]?.jsonArray }.getOrNull()
                    val textParts = mutableListOf<String>()
                    val stepList = mutableListOf<AssistantStep>()

                    contentArr?.forEachIndexed { bIdx, blockEl ->
                        val b = runCatching { blockEl.jsonObject }.getOrNull() ?: return@forEachIndexed
                        when (b["type"]?.jsonPrimitive?.contentOrNull) {
                            "text" -> {
                                val t = b["text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                                if (t.isNotEmpty()) {
                                    textParts.add(t)
                                    stepList.add(AssistantStep.Text(t))
                                }
                            }
                            "thinking" -> {
                                val t = (b["thinking"]?.jsonPrimitive?.contentOrNull
                                    ?: b["text"]?.jsonPrimitive?.contentOrNull
                                    ?: "").trim()
                                if (t.isNotEmpty()) {
                                    stepList.add(
                                        AssistantStep.Thinking(
                                            id = "hist-th-$idx-$bIdx",
                                            duration = "思考过程",
                                            live = false,
                                            text = t,
                                        ),
                                    )
                                }
                            }
                            "toolCall" -> {
                                val callId = b["id"]?.jsonPrimitive?.contentOrNull ?: "hist-tc-$idx-$bIdx"
                                val name = b["name"]?.jsonPrimitive?.contentOrNull ?: "tool"
                                val args = runCatching { b["arguments"]?.jsonObject }.getOrNull()
                                val target = extractToolTarget(name, args)
                                if (name == "read" && (target.endsWith("SKILL.md") || target.contains("/skills/"))) {
                                    val skillName = target.substringBeforeLast("/SKILL.md").substringAfterLast('/')
                                    if (skillName.isNotBlank()) {
                                        stepList.add(AssistantStep.Skill(SkillTrigger(name = skillName, meta = "已加载", detail = target)))
                                    }
                                }
                                stepList.add(
                                    AssistantStep.Tool(
                                        ToolAction(
                                            id = callId,
                                            kind = name,
                                            target = target,
                                            stat = "完成",
                                            detail = args?.toString()?.take(600) ?: "",
                                            live = false,
                                        ),
                                    ),
                                )
                            }
                        }
                    }

                    val bodyText = textParts.joinToString("\n").trim()
                    if (stepList.isNotEmpty()) {
                        val prev = result.lastOrNull()
                        if (prev != null && !prev.isUser) {
                            val mergedText = listOf(prev.text, bodyText).filter { it.isNotBlank() }.joinToString("\n\n")
                            result[result.lastIndex] = prev.copy(
                                text = mergedText,
                                steps = prev.steps + stepList,
                            )
                        } else {
                            result.add(
                                ChatMessage(
                                    id = "hist-a-$idx",
                                    isUser = false,
                                    text = bodyText,
                                    steps = stepList,
                                ),
                            )
                        }
                    }
                }
                "toolResult" -> {
                    val callId = m["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                    val isError = m["isError"]?.jsonPrimitive?.booleanOrNull == true
                    val output = extractToolOutput(m)
                    val lastIdx = result.indexOfLast { msg ->
                        !msg.isUser && msg.steps.any { it is AssistantStep.Tool && it.action.id == callId }
                    }
                    if (lastIdx >= 0) {
                        val msg = result[lastIdx]
                        result[lastIdx] = msg.copy(
                            steps = msg.steps.map { step ->
                                if (step is AssistantStep.Tool && step.action.id == callId) {
                                    step.copy(
                                        action = step.action.copy(
                                            stat = if (isError) "失败" else "完成",
                                            detail = if (output.isNotEmpty()) output.take(4000) else step.action.detail,
                                        ),
                                    )
                                } else step
                            },
                        )
                    }
                }
            }
        }
        return result
    }

    private fun parseTelemetry(o: JsonObject): SessionTelemetryItem = SessionTelemetryItem(
        modelProvider = o["modelProvider"]?.jsonPrimitive?.contentOrNull,
        modelId = o["modelId"]?.jsonPrimitive?.contentOrNull,
        thinkingLevel = o["thinkingLevel"]?.jsonPrimitive?.contentOrNull,
        inputTokens = o["inputTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        outputTokens = o["outputTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        cacheReadTokens = o["cacheReadTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        contextTokens = o["contextTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        contextWindow = o["contextWindow"]?.jsonPrimitive?.longOrNull ?: 0L,
        ttftMs = o["ttftMs"]?.jsonPrimitive?.longOrNull,
        tps = o["tps"]?.jsonPrimitive?.doubleOrNull,
    )

    private var thinkingStartMs: Long = 0L

    private fun formatElapsed(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        return if (safe >= 1000L) String.format("%.1fs", safe / 1000.0) else "${safe}ms"
    }

    private fun extractToolOutput(obj: JsonObject?): String {
        if (obj == null) return ""
        val contentArr = obj["content"] as? JsonArray ?: return ""
        return contentArr.mapNotNull { el ->
            ((el as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }.joinToString("\n").trim()
    }

    private fun jsonElementToSummary(el: JsonElement?): String? = when (el) {
        is JsonPrimitive -> el.contentOrNull
        is JsonArray -> el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", ").takeIf { it.isNotBlank() }
        else -> null
    }

    private fun extractToolTarget(toolName: String, args: JsonObject?): String {
        if (args == null) return toolName
        val preferredKeys = when (toolName) {
            "bash" -> listOf("command")
            "read", "write", "edit" -> listOf("path", "file_path")
            "grep", "find", "ls" -> listOf("pattern", "path", "glob")
            "outline" -> listOf("paths", "path")
            else -> listOf("path", "paths", "command", "query", "url", "name", "to")
        }
        for (k in preferredKeys) {
            val v = jsonElementToSummary(args[k])
            if (!v.isNullOrBlank()) return v.lineSequence().firstOrNull()?.take(80) ?: v.take(80)
        }
        for (el in args.values) {
            val v = jsonElementToSummary(el)
            if (!v.isNullOrBlank()) return v.lineSequence().firstOrNull()?.take(80) ?: v.take(80)
        }
        return toolName
    }

    private fun updateLastAssistant(transform: (ChatMessage) -> ChatMessage) {
        _ui.update { cur ->
            val list = cur.messages.toMutableList()
            val last = list.lastOrNull()
            if (last != null && !last.isUser) {
                list[list.lastIndex] = transform(last)
            } else {
                list.add(transform(ChatMessage(id = "a-${System.currentTimeMillis()}", isUser = false, text = "")))
            }
            cur.copy(messages = list)
        }
    }

    private fun finalizeLiveThinking(steps: List<AssistantStep>, elapsed: String?): List<AssistantStep> =
        steps.map { step ->
            if (step is AssistantStep.Thinking && step.live) {
                step.copy(live = false, duration = elapsed ?: step.duration)
            } else step
        }

    private fun clearQueuedBadges(messages: List<ChatMessage>): List<ChatMessage> =
        if (messages.any { it.queued }) messages.map { if (it.queued) it.copy(queued = false) else it } else messages

    private fun friendlyToolPhase(toolName: String): String = when (toolName.lowercase()) {
        "bash" -> "正在执行命令"
        "read" -> "正在读取文件"
        "edit" -> "正在编辑代码"
        "write" -> "正在写入文件"
        "grep", "find", "ls" -> "正在检索代码"
        "outline" -> "正在分析结构"
        "ask_question" -> "等待你的回答"
        else -> "正在调用 $toolName"
    }

    private fun applyPiRpcEvent(ev: JsonObject) {
        when (ev["type"]?.jsonPrimitive?.content) {
            "agent_start" -> {
                _ui.update { cur ->
                    cur.copy(
                        isStreaming = true,
                        agentPhase = cur.agentPhase.ifBlank { "正在思考" },
                        messages = clearQueuedBadges(cur.messages),
                    )
                }
            }
            "turn_end" -> {
                val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                thinkingStartMs = 0L
                _ui.update { cur ->
                    val list = cur.messages.toMutableList()
                    val last = list.lastOrNull()
                    if (last != null && !last.isUser) {
                        val fixedSteps = finalizeLiveThinking(last.steps, elapsed)
                        list[list.lastIndex] = last.copy(steps = fixedSteps)
                    }
                    cur.copy(messages = list, agentPhase = "正在继续")
                }
            }
            "agent_end" -> {
                val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                thinkingStartMs = 0L
                _ui.update { cur ->
                    val list = clearQueuedBadges(cur.messages).toMutableList()
                    val last = list.lastOrNull()
                    if (last != null && !last.isUser) {
                        val fixedSteps = finalizeLiveThinking(last.steps, elapsed).map { step ->
                            if (step is AssistantStep.Tool && step.action.live) {
                                step.copy(action = step.action.copy(live = false, stat = if (step.action.stat == "运行中") "完成" else step.action.stat))
                            } else step
                        }
                        list[list.lastIndex] = last.copy(steps = fixedSteps)
                    }
                    cur.copy(isStreaming = false, agentPhase = "", messages = list)
                }
                updateLiveStatus("已连接")
                if (!isAppInForeground) {
                    val title = _ui.value.activeSession?.title ?: "Pi Poche"
                    RelayForegroundService.notifyAlert(getApplication(), title, "当前轮次已完成")
                }
            }
            "thinking_level_changed" -> {
                val level = ev["level"]?.jsonPrimitive?.contentOrNull ?: return
                _ui.update { cur ->
                    cur.copy(
                        telemetry = cur.telemetry.copy(thinkingLevel = level),
                        activeSession = cur.activeSession?.copy(thinkingLevel = level),
                    )
                }
            }
            "message_update" -> {
                val ame = ev["assistantMessageEvent"]?.jsonObject ?: return
                val evType = ame["type"]?.jsonPrimitive?.contentOrNull ?: return
                when (evType) {
                    "thinking_start" -> {
                        val prevElapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                        thinkingStartMs = System.currentTimeMillis()
                        updateLiveStatus("正在思考…")
                        _ui.update { it.copy(isStreaming = true, agentPhase = "正在思考", messages = clearQueuedBadges(it.messages)) }
                        updateLastAssistant { msg ->
                            val closed = finalizeLiveThinking(msg.steps, prevElapsed)
                            val newStep = AssistantStep.Thinking(
                                id = "th-${System.currentTimeMillis()}-${closed.size}",
                                duration = "思考中",
                                live = true,
                                text = "",
                            )
                            msg.copy(steps = closed + newStep)
                        }
                    }
                    "thinking_delta" -> {
                        val delta = ame["delta"]?.jsonPrimitive?.contentOrNull ?: return
                        if (thinkingStartMs == 0L) thinkingStartMs = System.currentTimeMillis()
                        val elapsed = formatElapsed(System.currentTimeMillis() - thinkingStartMs)
                        updateLastAssistant { msg ->
                            val steps = msg.steps.toMutableList()
                            val lastStep = steps.lastOrNull()
                            if (lastStep is AssistantStep.Thinking && lastStep.live) {
                                steps[steps.lastIndex] = lastStep.copy(
                                    duration = elapsed,
                                    text = lastStep.text + delta,
                                )
                            } else {
                                steps.add(
                                    AssistantStep.Thinking(
                                        id = "th-${System.currentTimeMillis()}-${steps.size}",
                                        duration = elapsed,
                                        live = true,
                                        text = delta,
                                    ),
                                )
                            }
                            msg.copy(steps = steps)
                        }
                    }
                    "thinking_end" -> {
                        val finalContent = ame["content"]?.jsonPrimitive?.contentOrNull
                        val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else "0.1s"
                        thinkingStartMs = 0L
                        updateLastAssistant { msg ->
                            val steps = msg.steps.toMutableList()
                            val idx = steps.indexOfLast { it is AssistantStep.Thinking && it.live }
                            if (idx >= 0) {
                                val curTh = steps[idx] as AssistantStep.Thinking
                                val resolved = if (!finalContent.isNullOrEmpty() && curTh.text.isEmpty()) finalContent else curTh.text
                                steps[idx] = curTh.copy(duration = elapsed, live = false, text = resolved)
                            }
                            msg.copy(steps = steps)
                        }
                    }
                    "text_start" -> {
                        val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                        thinkingStartMs = 0L
                        updateLiveStatus("正在回复…")
                        _ui.update { it.copy(isStreaming = true, agentPhase = "正在回复", messages = clearQueuedBadges(it.messages)) }
                        updateLastAssistant { msg ->
                            msg.copy(steps = finalizeLiveThinking(msg.steps, elapsed))
                        }
                    }
                    "text_delta" -> {
                        val delta = ame["delta"]?.jsonPrimitive?.contentOrNull ?: return
                        val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                        if (thinkingStartMs > 0L) thinkingStartMs = 0L
                        updateLastAssistant { msg ->
                            val steps = finalizeLiveThinking(msg.steps, elapsed).toMutableList()
                            val lastStep = steps.lastOrNull()
                            if (lastStep is AssistantStep.Text) {
                                steps[steps.lastIndex] = lastStep.copy(text = lastStep.text + delta)
                            } else {
                                steps.add(AssistantStep.Text(delta))
                            }
                            val combinedText = steps.filterIsInstance<AssistantStep.Text>().joinToString("\n\n") { it.text }
                            msg.copy(text = combinedText, steps = steps)
                        }
                    }
                    else -> {
                        // Ignore toolcall_start/toolcall_delta/toolcall_end/text_end/start/done/error raw deltas
                    }
                }
            }
            "tool_execution_start" -> {
                val toolCallId = ev["toolCallId"]?.jsonPrimitive?.contentOrNull ?: "tc-${System.currentTimeMillis()}"
                val toolName = ev["toolName"]?.jsonPrimitive?.contentOrNull ?: "tool"
                val args = ev["args"]?.jsonObject
                val target = extractToolTarget(toolName, args)
                val elapsed = if (thinkingStartMs > 0L) formatElapsed(System.currentTimeMillis() - thinkingStartMs) else null
                if (thinkingStartMs > 0L) thinkingStartMs = 0L
                val phaseLabel = friendlyToolPhase(toolName)
                updateLiveStatus("$phaseLabel…")
                _ui.update { it.copy(isStreaming = true, agentPhase = phaseLabel, messages = clearQueuedBadges(it.messages)) }
                updateLastAssistant { msg ->
                    val steps = finalizeLiveThinking(msg.steps, elapsed).toMutableList()
                    val isSkill = toolName == "read" && (target.endsWith("SKILL.md") || target.contains("/skills/"))
                    val skillName = target.substringBeforeLast("/SKILL.md").substringAfterLast('/')
                    if (isSkill && skillName.isNotBlank()) {
                        steps.add(AssistantStep.Skill(SkillTrigger(name = skillName, meta = "已加载", detail = target)))
                    }
                    val action = ToolAction(
                        id = toolCallId,
                        kind = toolName,
                        target = target,
                        stat = "运行中",
                        detail = args?.toString()?.take(600) ?: "",
                        live = true,
                    )
                    steps.add(AssistantStep.Tool(action))
                    msg.copy(steps = steps)
                }
            }
            "tool_execution_update" -> {
                val toolCallId = ev["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return
                val partial = extractToolOutput(ev["partialResult"]?.jsonObject)
                if (partial.isEmpty()) return
                updateLastAssistant { msg ->
                    val updated = msg.steps.map { step ->
                        if (step is AssistantStep.Tool && step.action.id == toolCallId) {
                            step.copy(action = step.action.copy(detail = partial.take(4000)))
                        } else step
                    }
                    msg.copy(steps = updated)
                }
            }
            "tool_execution_end" -> {
                val toolCallId = ev["toolCallId"]?.jsonPrimitive?.contentOrNull ?: return
                val isError = ev["isError"]?.jsonPrimitive?.booleanOrNull == true
                val durationMs = ev["durationMs"]?.jsonPrimitive?.longOrNull
                val output = extractToolOutput(ev["result"]?.jsonObject)
                val statLabel = when {
                    isError -> "失败"
                    durationMs != null -> formatElapsed(durationMs)
                    else -> "完成"
                }
                _ui.update { it.copy(agentPhase = "正在分析结果") }
                updateLastAssistant { msg ->
                    val updated = msg.steps.map { step ->
                        if (step is AssistantStep.Tool && step.action.id == toolCallId) {
                            step.copy(
                                action = step.action.copy(
                                    live = false,
                                    stat = statLabel,
                                    detail = if (output.isNotEmpty()) output.take(4000) else step.action.detail,
                                ),
                            )
                        } else step
                    }
                    msg.copy(steps = updated)
                }
            }
        }
    }

    private fun sendCmd(type: String, builder: JsonObjectBuilder.() -> Unit) {
        relay.sendEncrypted(
            buildJsonObject {
                put("id", "req-${System.currentTimeMillis()}")
                put("type", type)
                builder()
            },
        )
    }

    fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    fun checkForUpdate(silent: Boolean = false) {
        if (_ui.value.isCheckingUpdate) return
        viewModelScope.launch {
            _ui.update { it.copy(isCheckingUpdate = true) }
            AppUpdater.checkForUpdate(_ui.value.settings.customUpdateUrl)
                .onSuccess { info ->
                    _ui.update { it.copy(isCheckingUpdate = false, availableUpdate = info) }
                    if (!silent) {
                        showToast(if (info.hasUpdate) "发现新版本 v${info.versionName}" else "已是最新版本")
                    }
                }
                .onFailure { err ->
                    _ui.update { it.copy(isCheckingUpdate = false) }
                    if (!silent) showToast("检查更新失败: ${err.message}")
                }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _ui.value.availableUpdate ?: return
        if (_ui.value.updateDownloadProgress != null) return
        viewModelScope.launch {
            _ui.update { it.copy(updateDownloadProgress = 0f) }
            AppUpdater.downloadAndInstall(getApplication(), info.apkUrl) { progress ->
                _ui.update { it.copy(updateDownloadProgress = progress) }
            }.onSuccess {
                _ui.update { it.copy(updateDownloadProgress = null) }
            }.onFailure { err ->
                _ui.update { it.copy(updateDownloadProgress = null) }
                showToast("更新下载失败: ${err.message}")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tunnelProxy.stop()
        relay.disconnect()
    }
}
