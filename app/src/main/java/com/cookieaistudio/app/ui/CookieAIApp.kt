package com.cookieaistudio.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
                                "${active.effectiveProviderTitle} · ${active.name} (P${active.priority})",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentPeach
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AccentPeachText,
                    selectedTextColor = AccentPeach,
                    indicatorColor = AccentPeach,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary
                )
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    colors = itemColors,
                    icon = { Icon(Icons.Default.Cookie, contentDescription = "Providers") },
                    label = { Text("Providers") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    colors = itemColors,
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Create") },
                    label = { Text("Create") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    colors = itemColors,
                    icon = { Icon(Icons.Default.OpenInBrowser, contentDescription = "Web Tools") },
                    label = { Text("Web Tools") }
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
                0 -> ProvidersScreen(
                    uiState = uiState,
                    onOpenAddModal = viewModel::openAddCookieModal,
                    onSelectAndOpenTools = { session ->
                        viewModel.selectSession(session.id, session.effectiveVideoPageUrl)
                        selectedTab = 2
                    },
                    onSelectAndOpenCreate = { session ->
                        viewModel.selectSession(session.id)
                        selectedTab = 1
                    },
                    onCheckAccount = viewModel::checkSavedSession,
                    onToggleEnabled = viewModel::toggleSessionEnabled,
                    onDeleteAccount = viewModel::deleteSession,
                    onWipeAll = viewModel::wipeAllData
                )
                1 -> StudioScreen(
                    uiState = uiState,
                    onSelectKind = viewModel::setSelectedKind,
                    onGenerate = viewModel::generateInStudio,
                    onCancel = viewModel::cancelGeneration,
                    onShare = viewModel::shareFeedMedia,
                    onDelete = viewModel::deleteFeedItem,
                    onClearFeed = viewModel::clearActiveFeed,
                    onOpenWebTools = { selectedTab = 2 },
                    onToast = viewModel::showToast
                )
                2 -> {
                    val active = uiState.activeSession
                    if (active != null) {
                        WebSessionView(
                            session = active,
                            targetUrl = uiState.webCurrentToolUrl.ifBlank { active.effectiveVideoPageUrl },
                            desktopMode = uiState.webDesktopMode,
                            blockAds = uiState.webBlockAds,
                            blockedAdsCount = uiState.blockedAdsCount,
                            reloadToken = uiState.webReloadToken,
                            pageNotice = uiState.webPageNotice,
                            detectedMedia = uiState.detectedWebMedia,
                            onSelectToolUrl = viewModel::openToolUrl,
                            onDetectedMedia = viewModel::onDetectedWebMedia,
                            onSaveCapturedMedia = { media ->
                                viewModel.saveDetectedMediaToFeed(media)
                                selectedTab = 1
                            },
                            onPageNotice = viewModel::setWebPageNotice,
                            onAdBlocked = viewModel::onAdBlocked,
                            onToggleDesktop = viewModel::toggleWebDesktopMode,
                            onToggleBlockAds = viewModel::toggleWebBlockAds,
                            onClearCookies = viewModel::clearWebViewCookies,
                            onStatusMessage = viewModel::showToast
                        )
                    }
                }
            }
        }
    }

    // Screenshot-style "Add session cookie" modal
    if (uiState.modalOpen && uiState.modalTemplate != null) {
        AddCookieModal(
            template = uiState.modalTemplate!!,
            editing = uiState.modalEditingId != null,
            checkState = uiState.modalCheck,
            onDismiss = viewModel::closeModal,
            onCheckCookie = viewModel::checkCookieLive,
            onSaveSingle = viewModel::saveSingleCookieFromModal,
            onSaveBulk = viewModel::saveBulkCookiesFromModal
        )
    }
}
