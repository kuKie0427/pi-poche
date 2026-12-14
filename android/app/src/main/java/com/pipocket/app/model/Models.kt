package com.pipocket.app.model

enum class ExpandPolicy { ALWAYS_OPEN, LIVE_ONLY, ALWAYS_COLLAPSED }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class FontSizeMode { SM, MD, LG }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSize: FontSizeMode = FontSizeMode.MD,
    val codeWrap: Boolean = false,
    val thinkingPolicy: ExpandPolicy = ExpandPolicy.LIVE_ONLY,
    val toolPolicy: ExpandPolicy = ExpandPolicy.ALWAYS_COLLAPSED,
    val skillPolicy: ExpandPolicy = ExpandPolicy.ALWAYS_COLLAPSED,
    val subagentPolicy: ExpandPolicy = ExpandPolicy.LIVE_ONLY,
    val showJumpRail: Boolean = true,
    val defaultApprovalGate: Boolean = false,
    val autoScroll: Boolean = true,
    val enterToSend: Boolean = true,
    val customUpdateUrl: String = "",
)

data class FsEntryItem(
    val name: String,
    val path: String,
    val gitBranch: String? = null,
)

data class SessionSummaryItem(
    val id: String,
    val sessionFile: String? = null,
    val title: String,
    val workspacePath: String,
    val model: String = "claude-sonnet-4-6",
    val thinkingLevel: String = "medium",
    val updatedLabel: String = "刚刚",
    val fromTerminal: Boolean = false,
    val lockedByTerminal: Boolean = false,
)

data class GitChangedFileItem(
    val path: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val diff: String,
)

data class SlashCommandItem(
    val name: String,
    val description: String,
    val source: String,
)

data class AvailableModelItem(
    val provider: String,
    val id: String,
    val name: String? = null,
    val contextWindow: Int = 0,
)

data class SessionTelemetryItem(
    val modelProvider: String? = null,
    val modelId: String? = null,
    val thinkingLevel: String? = null,
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val cacheReadTokens: Long = 0,
    val contextTokens: Long = 0,
    val contextWindow: Long = 0,
    val ttftMs: Long? = null,
    val tps: Double? = null,
)

data class PendingApproval(
    val sessionId: String,
    val requestId: String,
    val title: String,
    val command: String,
)

data class PendingExtensionUiRequest(
    val sessionId: String,
    val requestId: String,
    val method: String, // select | input | editor | confirm
    val title: String,
    val message: String = "",
    val options: List<String> = emptyList(),
    val placeholder: String? = null,
    val prefill: String? = null,
)

data class PendingImageAttachment(
    val id: String,
    val name: String,
    val base64Data: String,
    val mimeType: String = "image/jpeg",
)

sealed interface InlinePreview {
    data class FilePreview(val path: String, val content: String, val truncated: Boolean, val totalLines: Int) : InlinePreview
    data class ImagePreview(val caption: String, val base64Data: String, val mimeType: String = "image/png") : InlinePreview
    data class WebPreview(val url: String, val port: Int, val tunnelUrl: String) : InlinePreview
}

data class ThinkingTrace(
    val duration: String,
    val live: Boolean,
    val text: String,
)

data class SkillTrigger(
    val name: String,
    val meta: String,
    val detail: String,
)

data class ToolAction(
    val id: String = "",
    val kind: String, // read | edit | bash
    val target: String,
    val stat: String,
    val detail: String,
    val additions: Int? = null,
    val deletions: Int? = null,
    val live: Boolean = false,
)

data class SubagentItem(
    val role: String,
    val model: String,
    val running: Boolean,
    val meta: String,
    val summary: String,
    val thinking: String = "",
    val tools: List<ToolAction> = emptyList(),
)

sealed interface AssistantStep {
    data class Thinking(val id: String, val duration: String, val live: Boolean, val text: String) : AssistantStep
    data class Skill(val skill: SkillTrigger) : AssistantStep
    data class Tool(val action: ToolAction) : AssistantStep
    data class Text(val text: String) : AssistantStep
}

data class ChatMessage(
    val id: String,
    val entryId: String? = null,
    val isUser: Boolean,
    val text: String,
    val queued: Boolean = false,
    val thinking: ThinkingTrace? = null,
    val skill: SkillTrigger? = null,
    val subagents: List<SubagentItem> = emptyList(),
    val tools: List<ToolAction> = emptyList(),
    val steps: List<AssistantStep> = emptyList(),
    val previews: List<InlinePreview> = emptyList(),
)
