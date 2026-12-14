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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pipocket.app.service.RelayForegroundService
import com.pipocket.app.ui.screens.ChatScreen
import com.pipocket.app.ui.screens.SessionsScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        startForegroundService(Intent(this, RelayForegroundService::class.java))

        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            val snackbar = remember { SnackbarHostState() }

            LaunchedEffect(ui.toastMessage) {
                val msg = ui.toastMessage ?: return@LaunchedEffect
                snackbar.showSnackbar(msg)
                vm.clearToast()
            }

            PiPocketTheme(themeMode = ui.settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (val route = ui.route) {
                        is ScreenRoute.Workspaces -> WorkspacesScreen(
                            hosts = ui.hosts,
                            activeHostId = ui.activeHostId,
                            connectionState = ui.connectionState,
                            latestSeq = ui.latestSeq,
                            favorites = ui.favorites,
                            currentPath = ui.currentFsPath,
                            fsEntries = ui.fsEntries,
                            onSelectHost = vm::selectHost,
                            onPairUri = vm::pairFromUri,
                            onBrowse = vm::browseDirectory,
                            onToggleFavorite = vm::toggleFavorite,
                            onOpenWorkspace = { path -> vm.navigate(ScreenRoute.Sessions(path)) },
                            onOpenSettings = { vm.navigate(ScreenRoute.Settings(route)) },
                        )

                        is ScreenRoute.Sessions -> SessionsScreen(
                            workspacePath = route.workspacePath,
                            sessions = ui.sessions,
                            onBack = { vm.navigate(ScreenRoute.Workspaces) },
                            onCreateSession = { model, thinking, prompt ->
                                vm.createSession(route.workspacePath, model, thinking, prompt)
                            },
                            onOpenSession = vm::openSession,
                        )

                        is ScreenRoute.Chat -> ChatScreen(
                            title = ui.activeSession?.title ?: "会话",
                            workspacePath = route.workspacePath,
                            messages = ui.messages,
                            settings = ui.settings,
                            isStreaming = ui.isStreaming,
                            approvalGate = ui.approvalGate,
                            pendingApproval = ui.pendingApproval,
                            slashCommands = ui.slashCommands,
                            fileSuggestions = ui.fileSuggestions,
                            changedFiles = ui.changedFiles,
                            activeFileModal = ui.activeFileModal,
                            onBack = { vm.navigate(ScreenRoute.Sessions(route.workspacePath)) },
                            onSend = { vm.sendPrompt(it) },
                            onAbort = vm::abortTurn,
                            onForkAt = vm::forkSessionAt,
                            onToggleApprovalGate = vm::toggleApprovalGate,
                            onRespondApproval = vm::respondApproval,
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
                }
            }
        }
    }
}
