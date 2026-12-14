package com.pipocket.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pipocket.app.BuildConfig
import com.pipocket.app.model.*
import com.pipocket.app.update.ReleaseInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    availableUpdate: ReleaseInfo?,
    isCheckingUpdate: Boolean,
    downloadProgress: Float?,
    onUpdate: (AppSettings) -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("显示与行为") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SectionTitle("外观")
            SegmentedRow(
                label = "主题模式",
                options = listOf(ThemeMode.SYSTEM to "跟随系统", ThemeMode.LIGHT to "浅色", ThemeMode.DARK to "深色"),
                selected = settings.themeMode,
                onSelect = { onUpdate(settings.copy(themeMode = it)) },
            )
            SegmentedRow(
                label = "正文字号",
                options = listOf(FontSizeMode.SM to "小", FontSizeMode.MD to "标准", FontSizeMode.LG to "大"),
                selected = settings.fontSize,
                onSelect = { onUpdate(settings.copy(fontSize = it)) },
            )
            SegmentedRow(
                label = "代码块换行",
                options = listOf(false to "横向滚动", true to "自动折行"),
                selected = settings.codeWrap,
                onSelect = { onUpdate(settings.copy(codeWrap = it)) },
            )

            SectionTitle("显示颗粒度")
            SegmentedRow(
                label = "思考过程",
                options = listOf(
                    ExpandPolicy.ALWAYS_OPEN to "默认展开",
                    ExpandPolicy.LIVE_ONLY to "进行时展开",
                    ExpandPolicy.ALWAYS_COLLAPSED to "始终折叠",
                ),
                selected = settings.thinkingPolicy,
                onSelect = { onUpdate(settings.copy(thinkingPolicy = it)) },
            )
            SegmentedRow(
                label = "工具调用详情",
                options = listOf(
                    ExpandPolicy.ALWAYS_OPEN to "默认展开",
                    ExpandPolicy.LIVE_ONLY to "执行时展开",
                    ExpandPolicy.ALWAYS_COLLAPSED to "始终折叠",
                ),
                selected = settings.toolPolicy,
                onSelect = { onUpdate(settings.copy(toolPolicy = it)) },
            )
            SegmentedRow(
                label = "Skill 规则详情",
                options = listOf(
                    ExpandPolicy.ALWAYS_OPEN to "默认展开",
                    ExpandPolicy.ALWAYS_COLLAPSED to "始终折叠",
                ),
                selected = settings.skillPolicy,
                onSelect = { onUpdate(settings.copy(skillPolicy = it)) },
            )
            SegmentedRow(
                label = "Subagent 详情",
                options = listOf(
                    ExpandPolicy.ALWAYS_OPEN to "默认展开",
                    ExpandPolicy.LIVE_ONLY to "运行时展开",
                    ExpandPolicy.ALWAYS_COLLAPSED to "始终折叠",
                ),
                selected = settings.subagentPolicy,
                onSelect = { onUpdate(settings.copy(subagentPolicy = it)) },
            )
            SegmentedRow(
                label = "右侧用户消息跳转条",
                options = listOf(true to "开启", false to "关闭"),
                selected = settings.showJumpRail,
                onSelect = { onUpdate(settings.copy(showJumpRail = it)) },
            )

            SectionTitle("会话与安全")
            SegmentedRow(
                label = "默认 Bash 审批",
                options = listOf(false to "自动执行", true to "需手机审批"),
                selected = settings.defaultApprovalGate,
                onSelect = { onUpdate(settings.copy(defaultApprovalGate = it)) },
            )
            SegmentedRow(
                label = "新消息自动滚底",
                options = listOf(true to "开启", false to "关闭"),
                selected = settings.autoScroll,
                onSelect = { onUpdate(settings.copy(autoScroll = it)) },
            )
            SegmentedRow(
                label = "键盘 Enter 发送",
                options = listOf(true to "Enter 发送", false to "仅按钮发送"),
                selected = settings.enterToSend,
                onSelect = { onUpdate(settings.copy(enterToSend = it)) },
            )

            SectionTitle("版本与更新")
            Text(
                "Pi Poche v${BuildConfig.VERSION_NAME} (${BuildConfig.GITHUB_REPO})",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = settings.customUpdateUrl,
                onValueChange = { onUpdate(settings.copy(customUpdateUrl = it)) },
                label = { Text("自定义更新源 URL（留空默认 GitHub Releases）", fontSize = 12.sp) },
                placeholder = { Text("https://.../version.json", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onCheckUpdate,
                    enabled = !isCheckingUpdate && downloadProgress == null,
                ) {
                    Text(if (isCheckingUpdate) "检查中…" else "检查更新", fontSize = 12.sp)
                }
                if (availableUpdate?.hasUpdate == true) {
                    Button(
                        onClick = onInstallUpdate,
                        enabled = downloadProgress == null,
                    ) {
                        Text("下载 v${availableUpdate.versionName}", fontSize = 12.sp)
                    }
                }
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (value, title) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                ) {
                    Text(title, maxLines = 1)
                }
            }
        }
    }
}
