package com.cookieaistudio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookieAIApp(viewModel: AppViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            "CookieAI Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val active = uiState.activeSession
                        if (active != null) {
                            Text(
                                "${active.name} • ${active.activeCookieCount()} cookie(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentCyan
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Cookie, contentDescription = "Sessions") },
                    label = { Text("Sessions") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.ChatBubble, contentDescription = "Chat") },
                    label = { Text("Chat") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.VideoLibrary, contentDescription = "Video") },
                    label = { Text("Video") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Tune, contentDescription = "Adapters") },
                    label = { Text("Adapters") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> SessionsScreen(
                    uiState = uiState,
                    onPreviewCookies = viewModel::previewCookies,
                    onSaveSession = viewModel::createOrSaveSession,
                    onSelectSession = viewModel::selectSession,
                    onDeleteSession = viewModel::deleteSession,
                    onOpenChatTab = { selectedTab = 1 },
                    onWipeAll = viewModel::wipeAllData
                )
                1 -> ChatScreen(
                    uiState = uiState,
                    onSendChat = viewModel::sendChat,
                    onFetchModels = viewModel::fetchModels,
                    onSelectModel = viewModel::setSelectedModel,
                    onClearChat = viewModel::clearActiveChat,
                    onDetectedMedia = viewModel::onDetectedWebMedia,
                    onPageNotice = viewModel::setWebPageNotice,
                    onToggleDesktop = viewModel::toggleWebDesktopMode,
                    onClearWebCookies = viewModel::clearWebViewCookies,
                    onToast = viewModel::showToast,
                    onGoVideoTab = { selectedTab = 2 }
                )
                2 -> VideoScreen(
                    uiState = uiState,
                    onGenerateVideo = viewModel::generateVideo,
                    onCancelVideo = viewModel::cancelVideoGeneration,
                    onSaveDetectedMedia = viewModel::saveDetectedWebVideo,
                    onShareVideo = viewModel::shareVideo,
                    onDeleteVideo = viewModel::deleteVideo,
                    onDetectedMedia = viewModel::onDetectedWebMedia,
                    onPageNotice = viewModel::setWebPageNotice,
                    onToggleDesktop = viewModel::toggleWebDesktopMode,
                    onClearWebCookies = viewModel::clearWebViewCookies,
                    onToast = viewModel::showToast
                )
                3 -> AdaptersScreen(
                    uiState = uiState,
                    onSaveChatAdapter = viewModel::updateChatAdapter,
                    onSaveVideoAdapter = viewModel::updateVideoAdapter,
                    onImportCurl = viewModel::applyCurlToSession,
                    onRunDiagnostic = viewModel::runDiagnostic
                )
            }
        }
    }
}
