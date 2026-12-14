package com.pipocket.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pipocket.app.service.RelayForegroundService
import com.pipocket.app.ui.screens.ChatScreen
import com.pipocket.app.ui.screens.SettingsScreen
import com.pipocket.app.ui.screens.WorkspacesScreen
import com.pipocket.app.ui.theme.PiPocketTheme
import com.pipocket.app.viewmodel.PiPocketViewModel
import com.pipocket.app.viewmodel.ScreenRoute

class MainActivity : ComponentActivity() {
    private val vm: PiPocketViewModel by viewModels()

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Best effort on Android 13+ */ }

    override fun onStart() {
        super.onStart()
        vm.setAppForeground(true)
    }

    override fun onStop() {
        super.onStop()
        vm.setAppForeground(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashFile = File(cacheDir, "last_crash.txt")
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                crashFile.writeText(throwable.stackTraceToString().take(6000))
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
        val previousCrashText = runCatching {
            if (crashFile.exists()) crashFile.readText().takeIf { it.isNotBlank() } else null
        }.getOrNull()

        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching {
            startForegroundService(Intent(this, RelayForegroundService::class.java))
        }

        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            val snackbar = remember { SnackbarHostState() }
            val clipboard = LocalClipboardManager.current
            var crashReport by remember { mutableStateOf(previousCrashText) }

            LaunchedEffect(ui.toastMessage) {
                val msg = ui.toastMessage ?: return@LaunchedEffect
                snackbar.showSnackbar(msg)
                vm.clearToast()
            }

            PiPocketTheme(themeMode = ui.settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (val route = ui.route) {
                        is ScreenRoute.Home -> WorkspacesScreen(
                            hosts = ui.hosts,
                            activeHostId = ui.activeHostId,
                            connectionState = ui.connectionState,
                            latestSeq = ui.latestSeq,
                            projects = ui.projects,
                            sessionsByProject = ui.sessionsByProject,
                            currentPath = ui.currentFsPath,
                            fsEntries = ui.fsEntries,
                            onSelectHost = vm::selectHost,
                            onPairUri = vm::pairFromUri,
                            onBrowse = vm::browseDirectory,
                            onAddProject = vm::addProject,
                            onNewSession = vm::createQuickSession,
                            onOpenSession = vm::openSession,
                            onRenameSession = vm::renameSession,
                            onDeleteSession = vm::deleteSession,
                            onOpenSettings = { vm.navigate(ScreenRoute.Settings(route)) },
                        )

                        is ScreenRoute.Chat -> ChatScreen(
                            title = ui.activeSession?.title ?: "会话",
                            workspacePath = route.workspacePath,
                            draft = ui.draftsBySession[route.sessionId].orEmpty(),
                            pendingImages = ui.pendingImages,
                            messages = ui.messages,
                            settings = ui.settings,
                            isStreaming = ui.isStreaming,
                            agentPhase = ui.agentPhase,
                            approvalGate = ui.approvalGate,
                            pendingApproval = ui.pendingApproval,
                            pendingUiRequest = ui.pendingUiRequest,
                            availableModels = ui.availableModels,
                            availableThinkingLevels = ui.availableThinkingLevels,
                            telemetry = ui.telemetry,
                            slashCommands = ui.slashCommands,
                            fileSuggestions = ui.fileSuggestions,
                            changedFiles = ui.changedFiles,
                            activeFileModal = ui.activeFileModal,
                            onBack = { vm.navigate(ScreenRoute.Home) },
                            onDraftChange = { vm.updateDraft(route.sessionId, it) },
                            onAttachImageUris = vm::attachImageUris,
                            onRemovePendingImage = vm::removePendingImage,
                            onSend = { vm.sendPrompt(it) },
                            onAbort = vm::abortTurn,
                            onForkAt = vm::forkSessionAt,
                            onSelectModel = vm::selectModel,
                            onSelectThinking = vm::selectThinkingLevel,
                            onToggleApprovalGate = vm::toggleApprovalGate,
                            onRespondApproval = vm::respondApproval,
                            onRespondUiValue = vm::respondExtensionUiValue,
                            onCancelUiRequest = vm::cancelExtensionUiRequest,
                            onSearchFiles = vm::searchWorkspaceFiles,
                            onClickFileRef = vm::requestFilePreview,
                            onDismissFileModal = vm::dismissFileModal,
                            onUploadFileUri = vm::uploadFileUri,
                            onOpenSettings = { vm.navigate(ScreenRoute.Settings(route)) },
                        )

                        is ScreenRoute.Settings -> SettingsScreen(
                            settings = ui.settings,
                            availableUpdate = ui.availableUpdate,
                            isCheckingUpdate = ui.isCheckingUpdate,
                            downloadProgress = ui.updateDownloadProgress,
                            onUpdate = vm::updateSettings,
                            onCheckUpdate = { vm.checkForUpdate(silent = false) },
                            onInstallUpdate = vm::downloadAndInstallUpdate,
                            onBack = { vm.navigate(route.returnTo) },
                        )
                    }

                    SnackbarHost(
                        hostState = snackbar,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp),
                    )

                    crashReport?.let { trace ->
                        AlertDialog(
                            onDismissRequest = {
                                crashFile.delete()
                                crashReport = null
                            },
                            title = { Text("上次运行发生异常", fontSize = 15.sp) },
                            text = {
                                Text(
                                    text = trace,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState()),
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(trace))
                                        crashFile.delete()
                                        crashReport = null
                                    },
                                ) { Text("复制并关闭") }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        crashFile.delete()
                                        crashReport = null
                                    },
                                ) { Text("忽略") }
                            },
                        )
                    }
                }
            }
        }
    }
}
