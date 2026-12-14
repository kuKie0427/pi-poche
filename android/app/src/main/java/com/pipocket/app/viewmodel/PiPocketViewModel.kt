package com.pipocket.app.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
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
    val isStreaming: Boolean = false,
    val approvalGate: Boolean = false,
    val pendingApproval: PendingApproval? = null,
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
                if (conn == ConnectionState.CONNECTED) {
                    browseDirectory(_ui.value.currentFsPath)
                    _ui.value.projects.forEach { loadSessions(it) }
                }
            }
        }
        viewModelScope.launch {
            relay.latestSeq.collect { seq -> _ui.update { it.copy(latestSeq = seq) } }
        }
        viewModelScope.launch {
            relay.incoming.collect { obj -> handleHostMessage(obj) }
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
        _ui.update {
            it.copy(
                activeSession = session,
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

    fun sendPrompt(text: String, imageBase64: String? = null, imageMime: String = "image/png") {
        val session = _ui.value.activeSession ?: return
        val streaming = _ui.value.isStreaming
        val userMsg = ChatMessage(
            id = "u-${System.currentTimeMillis()}",
            isUser = true,
            text = text,
            queued = streaming,
            previews = if (imageBase64 != null) listOf(InlinePreview.ImagePreview("图片附件", imageBase64, imageMime)) else emptyList(),
        )
        _ui.update { it.copy(messages = it.messages + userMsg, isStreaming = true) }

        sendCmd("session_prompt") {
            put("sessionId", session.id)
            put("message", text)
            if (streaming) put("streamingBehavior", "steer")
            if (imageBase64 != null) {
                put("images", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "image")
                        put("data", imageBase64)
                        put("mimeType", imageMime)
                    })
                })
            }
        }
    }

    fun abortTurn() {
        val session = _ui.value.activeSession ?: return
        sendCmd("session_abort") { put("sessionId", session.id) }
        _ui.update { it.copy(isStreaming = false) }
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
                    SessionSummaryItem(
                        id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        sessionFile = o["sessionFile"]?.jsonPrimitive?.contentOrNull,
                        title = o["title"]?.jsonPrimitive?.content ?: "会话",
                        workspacePath = o["workspacePath"]?.jsonPrimitive?.content ?: wsPath,
                        model = o["model"]?.jsonPrimitive?.contentOrNull ?: "default",
                        thinkingLevel = o["thinkingLevel"]?.jsonPrimitive?.contentOrNull ?: "medium",
                        fromTerminal = o["source"]?.jsonPrimitive?.content == "terminal",
                        lockedByTerminal = o["lockedByOtherProcess"]?.jsonPrimitive?.booleanOrNull ?: false,
                    )
                } ?: emptyList()
                _ui.update { cur ->
                    cur.copy(sessionsByProject = cur.sessionsByProject + (wsPath to list))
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
                _ui.update { cur ->
                    val existing = cur.sessionsByProject[wsPath].orEmpty().filterNot { it.id == id || it.id == cur.activeSession?.id }
                    cur.copy(
                        activeSession = readySession,
                        availableModels = models,
                        availableThinkingLevels = levels,
                        telemetry = tel,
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
                RelayForegroundService.notifyAlert(getApplication(), "需要 Bash 执行审批", req.command.take(80))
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

    private fun applyPiRpcEvent(ev: JsonObject) {
        when (ev["type"]?.jsonPrimitive?.content) {
            "agent_end", "turn_end" -> {
                _ui.update { it.copy(isStreaming = false) }
                RelayForegroundService.notifyAlert(getApplication(), "Pi Pocket", "当前轮次已完成")
            }
            "message_update" -> {
                val delta = ev["assistantMessageEvent"]?.jsonObject?.get("delta")?.jsonPrimitive?.contentOrNull ?: return
                _ui.update { cur ->
                    val list = cur.messages.toMutableList()
                    val last = list.lastOrNull()
                    if (last != null && !last.isUser) {
                        list[list.lastIndex] = last.copy(text = last.text + delta)
                    } else {
                        list.add(ChatMessage(id = "a-${System.currentTimeMillis()}", isUser = false, text = delta))
                    }
                    cur.copy(messages = list)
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
