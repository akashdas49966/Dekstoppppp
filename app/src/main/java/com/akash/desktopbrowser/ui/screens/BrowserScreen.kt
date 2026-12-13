package com.akash.desktopbrowser.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.desktopbrowser.adblock.TabAdBlockStats
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.ui.components.ActiveExtensionPopupWindow
import com.akash.desktopbrowser.ui.components.AddShortcutDialog
import com.akash.desktopbrowser.ui.components.ApkInstallConfirmDialog
import com.akash.desktopbrowser.ui.components.AppLockOverlay
import com.akash.desktopbrowser.ui.components.BookmarksManagerDialog
import com.akash.desktopbrowser.ui.components.BrowserSettingsScreen
import com.akash.desktopbrowser.ui.components.BrowserTabBar
import com.akash.desktopbrowser.ui.components.BrowserToolbar
import com.akash.desktopbrowser.ui.components.ChromeZoomPopoverOverlay
import com.akash.desktopbrowser.ui.components.ClearBrowsingDataDialog
import com.akash.desktopbrowser.ui.components.CloseConfirmDialog
import com.akash.desktopbrowser.ui.components.CustomizeHomepageDialog
import com.akash.desktopbrowser.ui.components.DesktopBookmarkBar
import com.akash.desktopbrowser.ui.components.DesktopHomepage
import com.akash.desktopbrowser.ui.components.DownloadsManagerDialog
import com.akash.desktopbrowser.ui.components.EditBookmarkDialog
import com.akash.desktopbrowser.ui.components.ExtensionPanelOverlay
import com.akash.desktopbrowser.ui.components.ExtensionPermissionPromptDialog
import com.akash.desktopbrowser.ui.components.ExtensionsAndAddonsScreen
import com.akash.desktopbrowser.ui.components.ExternalSchemeConfirmDialog
import com.akash.desktopbrowser.ui.components.FindInPageBar
import com.akash.desktopbrowser.ui.components.GoogleAccountDialog
import com.akash.desktopbrowser.ui.components.GoogleAppsLauncherDialog
import com.akash.desktopbrowser.ui.components.GoogleOAuthInterceptionDialog
import com.akash.desktopbrowser.ui.components.HistoryManagerDialog
import com.akash.desktopbrowser.ui.components.HttpsOnlyWarningPage
import com.akash.desktopbrowser.ui.components.IncognitoDisclosureDialog
import com.akash.desktopbrowser.ui.components.ProjectExportStudio
import com.akash.desktopbrowser.ui.components.RiskyDownloadConfirmDialog
import com.akash.desktopbrowser.ui.components.SafeBrowsingWarningPage
import com.akash.desktopbrowser.ui.components.SecurityStatusDialog
import com.akash.desktopbrowser.ui.components.SiteControlsBottomSheet
import com.akash.desktopbrowser.ui.components.SitePermissionPromptDialog
import com.akash.desktopbrowser.ui.components.SitePermissionsDialog
import com.akash.desktopbrowser.ui.components.SslErrorWarningPage
import com.akash.desktopbrowser.ui.components.TabSearchDialog
import com.akash.desktopbrowser.ui.components.UserscriptConnectConfirmDialog
import com.akash.desktopbrowser.ui.components.UserscriptUpdateReviewDialog
import com.akash.desktopbrowser.ui.theme.AkashDesktopTheme
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import com.akash.desktopbrowser.viewmodel.BrowserModal
import com.akash.desktopbrowser.viewmodel.BrowserViewModel
import com.akash.desktopbrowser.viewmodel.StudioPanel
import com.akash.desktopbrowser.viewmodel.WindowControlsStateHelper
import com.example.R
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    isInPictureInPicture: Boolean,
    onVoiceSearch: () -> Unit,
    onPickUserscriptFile: () -> Unit,
    onPickXpiPackageFile: () -> Unit,
    onPickUnpackedExtensionDir: () -> Unit,
    onSignInCredentialManager: () -> Unit,
    onSignInOAuthPkce: () -> Unit,
    onOpenSiteGoogleSignInInCustomTab: (String) -> Unit,
    onShareCurrentPage: () -> Unit,
    onMinimizeWindow: () -> Unit,
    onEnterPipMode: () -> Unit,
    onSetImmersiveFullscreen: (Boolean) -> Unit,
    onExitApp: () -> Unit,
    onRequestExportZip: () -> Unit,
    onShareExportZip: (File) -> Unit,
    onOpenCompiledApk: (File) -> Unit,
    onEffectiveThemeChanged: (Boolean) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val favicons by viewModel.favicons.collectAsStateWithLifecycle()
    val addressInput by viewModel.addressInput.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val showSuggestions by viewModel.showSuggestions.collectAsStateWithLifecycle()
    val activeModal by viewModel.activeModal.collectAsStateWithLifecycle()
    val editingBookmark by viewModel.editingBookmark.collectAsStateWithLifecycle()
    val customBg by viewModel.customHomepageBg.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()

    val windowControls by viewModel.windowControls.collectAsStateWithLifecycle()
    val addressFocusTick by viewModel.addressFocusTick.collectAsStateWithLifecycle()
    val adBlockTabStats by viewModel.adBlockTabStats.collectAsStateWithLifecycle()
    val siteControls by viewModel.siteControls.collectAsStateWithLifecycle()
    val sitePermissions by viewModel.sitePermissions.collectAsStateWithLifecycle()
    val filterLists by viewModel.filterLists.collectAsStateWithLifecycle()
    val isUpdatingFilters by viewModel.isUpdatingFilters.collectAsStateWithLifecycle()
    val loadedFilterRuleCount by viewModel.loadedFilterRuleCount.collectAsStateWithLifecycle()

    val userscripts by viewModel.userscripts.collectAsStateWithLifecycle()
    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val amoAddons by viewModel.amoAddons.collectAsStateWithLifecycle()
    val isSearchingAddons by viewModel.isSearchingAddons.collectAsStateWithLifecycle()
    val pendingUserscriptInstall by viewModel.pendingUserscriptInstall.collectAsStateWithLifecycle()
    val pendingUserscriptUpdates by viewModel.pendingUserscriptUpdates.collectAsStateWithLifecycle()
    val editingUserscript by viewModel.editingUserscript.collectAsStateWithLifecycle()
    val pendingAddonInstall by viewModel.pendingAddonInstall.collectAsStateWithLifecycle()

    val googleAuthState by viewModel.googleAuthState.collectAsStateWithLifecycle()
    val geckoExtensions by viewModel.geckoExtensions.collectAsStateWithLifecycle()
    val activeExtensionPopup by viewModel.activeExtensionPopup.collectAsStateWithLifecycle()
    val pendingExtensionInstallPrompt by viewModel.pendingExtensionInstallPrompt.collectAsStateWithLifecycle()
    val extensionErrors by viewModel.extensionErrors.collectAsStateWithLifecycle()
    val isInstallingExtension by viewModel.isInstallingExtension.collectAsStateWithLifecycle()
    val showZoomPopover by viewModel.showZoomPopover.collectAsStateWithLifecycle()
    val showExtensionPanel by viewModel.showExtensionPanel.collectAsStateWithLifecycle()
    val pendingGoogleOAuthInterception by viewModel.pendingGoogleOAuthInterception.collectAsStateWithLifecycle()
    val findInPageState by viewModel.findInPageState.collectAsStateWithLifecycle()

    val pendingExternalScheme by viewModel.pendingExternalSchemePrompt.collectAsStateWithLifecycle()
    val pendingSitePermission by viewModel.pendingSitePermissionPrompt.collectAsStateWithLifecycle()
    val pendingRiskyDownload by viewModel.pendingRiskyDownload.collectAsStateWithLifecycle()
    val pendingApkInstall by viewModel.pendingApkInstall.collectAsStateWithLifecycle()
    val pendingConnectPrompt by viewModel.pendingConnectPrompt.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val requiresIncognitoUnlock by viewModel.requiresIncognitoUnlock.collectAsStateWithLifecycle()

    val isIncognitoActive = activeTab?.isIncognito == true
    val isSystemDark = isSystemInDarkTheme()
    val effectiveDark = remember(settings, isSystemDark, isIncognitoActive) {
        WindowControlsStateHelper.isEffectiveDarkTheme(
            settings = settings,
            isSystemDark = isSystemDark,
            isIncognito = isIncognitoActive
        )
    }

    LaunchedEffect(effectiveDark) {
        onEffectiveThemeChanged(effectiveDark)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val addressFocusRequester = remember { FocusRequester() }
    var savedFullscreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (savedFullscreen && !windowControls.isFullscreen) {
            viewModel.toggleFullscreen()
        }
    }

    LaunchedEffect(windowControls.isFullscreen) {
        savedFullscreen = windowControls.isFullscreen
        onSetImmersiveFullscreen(windowControls.isFullscreen)
    }

    LaunchedEffect(windowControls.isFullscreen, windowControls.showExitFullscreenChip) {
        if (windowControls.isFullscreen && windowControls.showExitFullscreenChip) {
            delay(3000L)
            viewModel.setShowExitFullscreenChip(false)
        }
    }

    LaunchedEffect(toastMsg) {
        toastMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(addressFocusTick) {
        if (addressFocusTick > 0) {
            runCatching { addressFocusRequester.requestFocus() }
        }
    }

    BackHandler(
        enabled = windowControls.isFullscreen ||
            activeModal != BrowserModal.NONE ||
            (activeTab != null && activeTab!!.url != BrowserConstants.HOME_URL)
    ) {
        when {
            windowControls.isFullscreen -> viewModel.exitFullscreen()
            activeModal != BrowserModal.NONE -> viewModel.openModal(BrowserModal.NONE)
            else -> viewModel.goBack()
        }
    }

    val currentHost = remember(activeTab?.url) {
        val url = activeTab?.url.orEmpty()
        if (url.isBlank() || url == BrowserConstants.HOME_URL) ""
        else Uri.parse(url).host?.lowercase().orEmpty()
    }
    val currentSiteControl = remember(siteControls, currentHost) {
        siteControls.firstOrNull { it.host.equals(currentHost, ignoreCase = true) }
    }
    val siteAdBlockEnabled = currentSiteControl?.adBlockEnabled ?: true
    val siteDarkOverride = currentSiteControl?.darkModeOverride ?: "AUTO"
    val siteAllowInsecureContent = currentSiteControl?.allowInsecureContent ?: false
    val effectiveAdBlockOnSite = settings.adBlockEnabled && siteAdBlockEnabled
    val currentTabStats = activeTab?.id?.let { adBlockTabStats[it] } ?: TabAdBlockStats()

    val showChrome = !isInPictureInPicture && !windowControls.isFullscreen

    AkashDesktopTheme(settings = settings, isIncognito = isIncognitoActive) {
        val palette = LocalChromePalette.current

        Scaffold(
            contentWindowInsets = if (isInPictureInPicture || windowControls.isFullscreen) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing
            },
            snackbarHost = {
                if (!isInPictureInPicture) {
                    SnackbarHost(hostState = snackbarHostState)
                }
            },
            containerColor = palette.tabStripBackground
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            keyEvent.key == Key.F11 -> {
                                viewModel.toggleFullscreen()
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.isShiftPressed && keyEvent.key == Key.N -> {
                                viewModel.openNewTab(isIncognito = true)
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.isShiftPressed && keyEvent.key == Key.D -> {
                                viewModel.openModal(BrowserModal.BOOKMARKS)
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.key == Key.T -> {
                                viewModel.openNewTab(isIncognito = isIncognitoActive)
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.key == Key.W -> {
                                activeTab?.let { viewModel.closeTab(it.id) }
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.key == Key.L -> {
                                viewModel.requestFocusAddressBar()
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.key == Key.D -> {
                                viewModel.toggleCurrentPageBookmark()
                                true
                            }
                            keyEvent.isCtrlPressed && keyEvent.key == Key.F -> {
                                viewModel.openFindInPage()
                                true
                            }
                            keyEvent.isCtrlPressed && (keyEvent.key == Key.Equals || keyEvent.key == Key.NumPadAdd) -> {
                                viewModel.adjustZoom(+10)
                                true
                            }
                            keyEvent.isCtrlPressed && (keyEvent.key == Key.Minus || keyEvent.key == Key.NumPadSubtract) -> {
                                viewModel.adjustZoom(-10)
                                true
                            }
                            keyEvent.isCtrlPressed && (keyEvent.key == Key.Zero || keyEvent.key == Key.NumPad0) -> {
                                viewModel.resetZoom()
                                true
                            }
                            keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft -> {
                                viewModel.goBack()
                                true
                            }
                            keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight -> {
                                viewModel.goForward()
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                val widthDp = maxWidth.value.toInt()
                LaunchedEffect(widthDp, isInPictureInPicture) {
                    viewModel.onSystemWindowMetricsChanged(widthDp, isInPictureInPicture)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (showChrome) {
                        BrowserTabBar(
                            tabs = tabs,
                            activeTabId = activeTabId,
                            favicons = favicons,
                            isIncognitoSession = isIncognitoActive,
                            themeMode = settings.themeMode,
                            isCompactChrome = windowControls.shouldUseCompactChrome,
                            onSelectTab = viewModel::selectTab,
                            onCloseTab = viewModel::closeTab,
                            onNewTab = { viewModel.openNewTab(isIncognito = isIncognitoActive) },
                            onTabSearch = { viewModel.openModal(BrowserModal.TAB_SEARCH) },
                            onCycleTheme = viewModel::cycleThemeMode,
                            onMinimizeWindow = onMinimizeWindow,
                            onSmallWindowPip = onEnterPipMode,
                            onToggleBigRestore = viewModel::toggleCompactLayout,
                            onFullscreenToggle = viewModel::toggleFullscreen,
                            onCloseWindow = { viewModel.openModal(BrowserModal.CLOSE_CONFIRM) }
                        )

                        val isCurrentBookmarked = activeTab?.url?.let { currentUrl ->
                            bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }
                        } == true

                        BrowserToolbar(
                            activeTab = activeTab,
                            addressInput = addressInput,
                            searchEngineName = settings.searchEngine.displayName,
                            isBookmarked = isCurrentBookmarked,
                            isCompactChrome = windowControls.shouldUseCompactChrome,
                            blockedCount = currentTabStats.blockedCount,
                            activeExtensionCount = geckoExtensions.count { it.enabled },
                            adBlockActiveForSite = effectiveAdBlockOnSite,
                            suggestions = suggestions,
                            showSuggestions = showSuggestions,
                            addressFocusRequester = addressFocusRequester,
                            onBack = { viewModel.goBack() },
                            onForward = { viewModel.goForward() },
                            onRefreshOrStop = { viewModel.refreshOrStop() },
                            onHome = { viewModel.goHome() },
                            onAddressChange = viewModel::onAddressInputChanged,
                            onAddressSubmit = viewModel::navigateFromAddressBar,
                            onSuggestionSelected = { suggestion ->
                                val target = suggestion.url ?: suggestion.text
                                viewModel.navigateFromAddressBar(target)
                            },
                            onDismissSuggestions = viewModel::dismissSuggestions,
                            onToggleBookmark = viewModel::toggleCurrentPageBookmark,
                            onToggleDesktopMode = viewModel::toggleDesktopMode,
                            onZoomIn = { viewModel.adjustZoom(+10) },
                            onZoomOut = { viewModel.adjustZoom(-10) },
                            onResetZoom = viewModel::resetZoom,
                            onOpenZoomPopover = viewModel::openZoomPopover,
                            onOpenFindInPage = viewModel::openFindInPage,
                            onSharePage = onShareCurrentPage,
                            onOpenGoogleAccount = { viewModel.openModal(BrowserModal.GOOGLE_ACCOUNT) },
                            onOpenSiteControls = { viewModel.openModal(BrowserModal.SITE_CONTROLS) },
                            onOpenExtensionPanel = viewModel::openExtensionPanel,
                            onOpenExtensionsManager = { viewModel.openModal(BrowserModal.EXTENSIONS) },
                            onOpenBookmarks = { viewModel.openModal(BrowserModal.BOOKMARKS) },
                            onOpenHistory = { viewModel.openModal(BrowserModal.HISTORY) },
                            onOpenDownloads = { viewModel.openModal(BrowserModal.DOWNLOADS) },
                            onOpenIncognitoTab = { viewModel.openNewTab(isIncognito = true) },
                            onOpenSettings = { viewModel.openModal(BrowserModal.SETTINGS) },
                            onOpenProjectStudio = { viewModel.openProjectStudio(StudioPanel.OVERVIEW) },
                            onSecurityBadgeClick = { viewModel.openModal(BrowserModal.SECURITY_INFO) }
                        )

                        if (!windowControls.shouldUseCompactChrome &&
                            settings.showBookmarkBar &&
                            bookmarks.isNotEmpty() &&
                            !isIncognitoActive
                        ) {
                            DesktopBookmarkBar(
                                bookmarks = bookmarks,
                                onOpenBookmark = viewModel::navigateToUrl,
                                onManageBookmarks = { viewModel.openModal(BrowserModal.BOOKMARKS) }
                            )
                        }

                        FindInPageBar(
                            visible = findInPageState.isVisible,
                            query = findInPageState.query,
                            currentMatch = findInPageState.currentMatch,
                            totalMatches = findInPageState.totalMatches,
                            onQueryChange = viewModel::updateFindQuery,
                            onFindNext = viewModel::findNextInPage,
                            onClose = viewModel::closeFindInPage
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(palette.activeTabBackground)
                    ) {
                        val current = activeTab
                        when {
                            current == null || current.url == BrowserConstants.HOME_URL -> {
                                DesktopHomepage(
                                    isIncognito = current?.isIncognito == true,
                                    settings = settings,
                                    googleAuthState = googleAuthState,
                                    shortcuts = shortcuts,
                                    bookmarks = bookmarks,
                                    recentHistory = history,
                                    customBackgroundBitmap = customBg,
                                    onSearchSubmit = viewModel::navigateFromAddressBar,
                                    onVoiceSearch = onVoiceSearch,
                                    onOpenUrl = viewModel::navigateToUrl,
                                    onAddShortcut = { viewModel.openModal(BrowserModal.ADD_SHORTCUT) },
                                    onDeleteShortcut = viewModel::deleteShortcut,
                                    onOpenCustomize = { viewModel.openModal(BrowserModal.CUSTOMIZE_HOMEPAGE) },
                                    onOpenGoogleApps = { viewModel.openModal(BrowserModal.GOOGLE_APPS) },
                                    onOpenGoogleAccount = { viewModel.openModal(BrowserModal.GOOGLE_ACCOUNT) },
                                    onOpenIncognitoInfo = { viewModel.openModal(BrowserModal.INCOGNITO_INFO) },
                                    onOpenProjectStudio = { viewModel.openProjectStudio(StudioPanel.OVERVIEW) }
                                )
                            }

                            !current.rendererTerminatedMessage.isNullOrBlank() -> {
                                RendererTerminatedPage(
                                    message = current.rendererTerminatedMessage,
                                    softwareRenderingEnabled = settings.webViewSoftwareRendering,
                                    onReload = { viewModel.reloadRecoveredTab(current.id) },
                                    onEnableCompatibilityRendering = {
                                        viewModel.enableCompatibilityRenderingAndReload(current.id)
                                    },
                                    onGoHome = viewModel::goHome
                                )
                            }

                            !current.safeBrowsingWarningUrl.isNullOrBlank() -> {
                                SafeBrowsingWarningPage(
                                    url = current.safeBrowsingWarningUrl,
                                    threatLabel = current.safeBrowsingThreatLabel ?: "Dangerous site warning",
                                    onBackToSafety = { viewModel.resolveSafeBrowsingWarning(current.id, proceed = false) },
                                    onIgnoreRisk = { viewModel.resolveSafeBrowsingWarning(current.id, proceed = true) }
                                )
                            }

                            !current.httpsUpgradeFailedUrl.isNullOrBlank() &&
                                !current.httpsFallbackOriginalUrl.isNullOrBlank() -> {
                                HttpsOnlyWarningPage(
                                    httpsUrl = current.httpsUpgradeFailedUrl,
                                    httpUrl = current.httpsFallbackOriginalUrl,
                                    onGoBack = { viewModel.goBackFromSecurityWarning(current.id) },
                                    onContinueHttp = { viewModel.allowHttpFallbackForCurrentTab(current.id) }
                                )
                            }

                            !current.sslErrorMessage.isNullOrBlank() -> {
                                SslErrorWarningPage(
                                    failingUrl = current.sslErrorFailingUrl.orEmpty(),
                                    message = current.sslErrorMessage,
                                    onBackToSafety = { viewModel.cancelPendingSslError(current.id) },
                                    onProceedTemporary = { viewModel.proceedPendingSslError(current.id) }
                                )
                            }

                            !current.errorMessage.isNullOrBlank() -> {
                                BlockedErrorPage(
                                    title = "Unable to Load Webpage",
                                    message = current.errorMessage,
                                    onGoHome = viewModel::goHome,
                                    onReload = viewModel::refreshOrStop
                                )
                            }

                            else -> {
                                val useGecko = settings.browserEngineType == BrowserEngineType.GECKOVIEW &&
                                    viewModel.geckoSessionPool.runtimeInitError == null
                                key(current.id, current.webViewGeneration, useGecko) {
                                    if (useGecko) {
                                        AndroidView(
                                            factory = {
                                                viewModel.getOrCreateActiveGeckoView(current)
                                                    ?: viewModel.getOrCreateActiveWebView(current)
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        AndroidView(
                                            factory = { viewModel.getOrCreateActiveWebView(current) },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }

                        if (showChrome && !isInPictureInPicture) {
                            ChromeZoomPopoverOverlay(
                                visible = showZoomPopover,
                                zoomPercent = activeTab?.zoomPercent ?: settings.defaultZoomPercent,
                                currentHost = currentHost,
                                isIncognito = isIncognitoActive,
                                onZoomIn = { viewModel.adjustZoom(+10) },
                                onZoomOut = { viewModel.adjustZoom(-10) },
                                onResetZoom = viewModel::resetZoom,
                                onSetZoomExact = viewModel::setZoomPercentExact,
                                onDismiss = viewModel::closeZoomPopover
                            )

                            if (showExtensionPanel) {
                                ExtensionPanelOverlay(
                                    extensions = geckoExtensions,
                                    browserEngineType = settings.browserEngineType,
                                    onSwitchToGeckoView = { viewModel.setBrowserEngine(BrowserEngineType.GECKOVIEW) },
                                    onOpenExtensionPopup = viewModel::openExtensionPopup,
                                    onOpenExtensionOptions = viewModel::openExtensionOptions,
                                    onToggleExtensionEnabled = viewModel::toggleGeckoExtension,
                                    onManageExtensions = { viewModel.openModal(BrowserModal.EXTENSIONS) },
                                    onInstallExtensions = { viewModel.openModal(BrowserModal.EXTENSIONS) },
                                    onDismiss = viewModel::closeExtensionPanel
                                )
                            }

                            activeExtensionPopup?.let { popupState ->
                                val hasOptions = geckoExtensions
                                    .firstOrNull { it.id == popupState.extensionId }
                                    ?.hasOptionsPage == true
                                ActiveExtensionPopupWindow(
                                    popupState = popupState,
                                    hasOptionsPage = hasOptions,
                                    onOpenOptions = viewModel::openExtensionOptions,
                                    onClose = viewModel::closeActiveExtensionPopup
                                )
                            }
                        }

                        val showUnresponsiveBanner = current != null &&
                            current.isRendererUnresponsive &&
                            current.rendererTerminatedMessage.isNullOrBlank() &&
                            !isInPictureInPicture

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showUnresponsiveBanner,
                            enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(12.dp)
                        ) {
                            val bannerTabId = current?.id
                            if (bannerTabId != null) {
                                RendererUnresponsiveBanner(
                                    softwareRenderingEnabled = settings.webViewSoftwareRendering,
                                    onWait = { viewModel.dismissUnresponsiveWarning(bannerTabId) },
                                    onReload = { viewModel.reloadRecoveredTab(bannerTabId) },
                                    onEnableCompatibilityRendering = {
                                        viewModel.enableCompatibilityRenderingAndReload(bannerTabId)
                                    }
                                )
                            }
                        }

                        // Fullscreen floating reveal zone + auto-hiding Exit Full Screen pill (Phase 6B.4)
                        if (windowControls.isFullscreen && !isInPictureInPicture) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(24.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        viewModel.setShowExitFullscreenChip(true)
                                    }
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = windowControls.showExitFullscreenChip,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = palette.toolbarBackground.copy(alpha = 0.94f),
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(1.dp, palette.dividerColor),
                                    modifier = Modifier
                                        .clickable { viewModel.exitFullscreen() }
                                        .testTag("exit_fullscreen_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FullscreenExit,
                                            contentDescription = stringResource(R.string.window_ctrl_exit_fullscreen),
                                            tint = palette.accentBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.window_ctrl_exit_fullscreen),
                                            color = palette.primaryText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isInPictureInPicture) {
                    when (activeModal) {
                        BrowserModal.SETTINGS -> BrowserSettingsScreen(
                            settings = settings,
                            googleAuthState = googleAuthState,
                            filterLists = filterLists,
                            isUpdatingFilters = isUpdatingFilters,
                            loadedFilterRuleCount = loadedFilterRuleCount,
                            onValidateCustomSearch = viewModel::validateCustomSearchTemplate,
                            onUpdateSettings = viewModel::updateSettings,
                            onSetBrowserEngine = viewModel::setBrowserEngine,
                            onUpdateFiltersNow = viewModel::updateAdBlockFiltersNow,
                            onApplyCustomAdBlockRules = viewModel::updateCustomAdBlockRules,
                            onClearSiteData = viewModel::clearWebCacheAndCookies,
                            onClearSiteZoomPreferences = viewModel::clearSiteZoomPreferences,
                            onSignInCredentialManager = onSignInCredentialManager,
                            onSignInOAuthPkce = onSignInOAuthPkce,
                            onSignOutGoogle = viewModel::signOutGoogle,
                            onSaveGoogleClientIds = viewModel::saveGoogleClientIds,
                            onOpenClearBrowsingData = { viewModel.openModal(BrowserModal.CLEAR_BROWSING_DATA) },
                            onOpenSitePermissions = { viewModel.openModal(BrowserModal.SITE_PERMISSIONS) },
                            onTrimMemory = viewModel::onTrimMemory,
                            onOpenExtensions = { viewModel.openModal(BrowserModal.EXTENSIONS) },
                            onOpenProjectStudio = { viewModel.openProjectStudio(StudioPanel.OVERVIEW) },
                            onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                        )

                        BrowserModal.EXTENSIONS -> ExtensionsAndAddonsScreen(
                            geckoExtensions = geckoExtensions,
                            extensionErrors = extensionErrors,
                            isInstallingExtension = isInstallingExtension,
                            userscripts = userscripts,
                            installedAddons = installedAddons,
                            amoResults = amoAddons,
                            isSearchingAddons = isSearchingAddons,
                            browserEngineType = settings.browserEngineType,
                            pendingUserscript = pendingUserscriptInstall,
                            editingUserscript = editingUserscript,
                            pendingAddon = pendingAddonInstall,
                            onSwitchToGeckoView = { viewModel.setBrowserEngine(BrowserEngineType.GECKOVIEW) },
                            onPickXpiPackageFile = onPickXpiPackageFile,
                            onPickUnpackedExtensionDir = onPickUnpackedExtensionDir,
                            onInstallXpiFromUrl = viewModel::installXpiFromUrl,
                            onRestoreSampleExtensions = viewModel::restoreSampleExtensions,
                            onOpenExtensionPopup = viewModel::openExtensionPopup,
                            onOpenExtensionOptions = viewModel::openExtensionOptions,
                            onToggleGeckoExtension = viewModel::toggleGeckoExtension,
                            onUninstallGeckoExtension = viewModel::uninstallGeckoExtension,
                            onClearExtensionErrors = viewModel::clearExtensionErrors,
                            onInstallFromUrl = viewModel::installUserscriptFromUrl,
                            onPickLocalUserscriptFile = onPickUserscriptFile,
                            onPrepareFromCode = viewModel::prepareUserscriptFromCode,
                            onConfirmInstallUserscript = viewModel::confirmInstallUserscript,
                            onDismissPendingUserscript = viewModel::dismissPendingUserscript,
                            onOpenEditUserscript = viewModel::openEditUserscript,
                            onSaveEditedUserscript = viewModel::saveEditedUserscript,
                            onToggleUserscript = viewModel::toggleUserscriptEnabled,
                            onDeleteUserscript = viewModel::deleteUserscript,
                            onCheckUserscriptUpdates = viewModel::checkForUserscriptUpdates,
                            onSearchFirefoxAddons = viewModel::searchFirefoxAddons,
                            onRequestInstallAddon = viewModel::requestInstallAddon,
                            onConfirmInstallAddon = viewModel::confirmInstallAddon,
                            onDismissPendingAddon = viewModel::dismissPendingAddon,
                            onToggleAddonEnabled = viewModel::toggleAddonEnabled,
                            onUninstallAddon = viewModel::uninstallAddon,
                            onOpenUrl = viewModel::navigateToUrl,
                            onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                        )

                        BrowserModal.PROJECT_STUDIO -> ProjectExportStudio(
                            state = studioState,
                            onPreviewProject = { viewModel.previewProjectFiles(openPanel = true) },
                            onSelectFile = viewModel::selectPreviewFile,
                            onValidateProject = viewModel::validateProjectArchive,
                            onExportProjectZip = onRequestExportZip,
                            onShareProjectZip = {
                                viewModel.prepareShareableZip(onShareExportZip)
                            },
                            onBuildDebugApk = { viewModel.runApkBuildAction(isRelease = false) },
                            onBuildReleaseApk = { viewModel.runApkBuildAction(isRelease = true) },
                            onDownloadApk = { viewModel.checkApkDownloadAction(onOpenCompiledApk) },
                            onViewBuildLogs = { viewModel.setStudioPanel(StudioPanel.LOGS) },
                            onSelectPanel = viewModel::setStudioPanel,
                            onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                        )

                        else -> Unit
                    }
                }
            }
        }

        if (!isInPictureInPicture) {
            when (activeModal) {
                BrowserModal.SITE_CONTROLS -> SiteControlsBottomSheet(
                    pageHost = currentHost,
                    isIncognito = isIncognitoActive,
                    globalAdBlockEnabled = settings.adBlockEnabled,
                    siteAdBlockEnabled = siteAdBlockEnabled,
                    siteDarkModeOverride = siteDarkOverride,
                    siteAllowInsecureContent = siteAllowInsecureContent,
                    tabStats = currentTabStats,
                    onToggleSiteAdBlock = { enabled ->
                        if (currentHost.isNotBlank()) {
                            viewModel.setSiteAdBlockEnabled(currentHost, enabled)
                        }
                    },
                    onSelectSiteThemeOverride = { mode ->
                        if (currentHost.isNotBlank()) {
                            viewModel.setSiteDarkModeOverride(currentHost, mode)
                        }
                    },
                    onToggleAllowInsecureContent = { allow ->
                        if (currentHost.isNotBlank()) {
                            viewModel.setSiteAllowInsecureContent(currentHost, allow)
                        }
                    },
                    onOpenSettings = { viewModel.openModal(BrowserModal.SETTINGS) },
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.CLOSE_CONFIRM -> CloseConfirmDialog(
                    tabCount = tabs.size,
                    onCloseThisTab = {
                        viewModel.openModal(BrowserModal.NONE)
                        activeTab?.let { viewModel.closeTab(it.id) }
                    },
                    onCloseAllTabs = {
                        viewModel.openModal(BrowserModal.NONE)
                        viewModel.closeAllTabs()
                    },
                    onExitApp = {
                        viewModel.openModal(BrowserModal.NONE)
                        onExitApp()
                    },
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.TAB_SEARCH -> TabSearchDialog(
                    tabs = tabs,
                    activeTabId = activeTabId,
                    onSelectTab = viewModel::selectTab,
                    onCloseTab = viewModel::closeTab,
                    onNewTab = { viewModel.openNewTab(isIncognito = false) },
                    onNewIncognitoTab = { viewModel.openNewTab(isIncognito = true) },
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.BOOKMARKS -> BookmarksManagerDialog(
                    folders = folders,
                    bookmarks = bookmarks,
                    onOpenUrl = viewModel::navigateToUrl,
                    onEditBookmark = viewModel::openEditBookmark,
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onCreateFolder = viewModel::createBookmarkFolder,
                    onDeleteFolder = viewModel::deleteBookmarkFolder,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.EDIT_BOOKMARK -> EditBookmarkDialog(
                    initial = editingBookmark,
                    defaultTitle = activeTab?.title ?: "",
                    defaultUrl = activeTab?.url?.takeIf { it != BrowserConstants.HOME_URL } ?: "https://",
                    folders = folders,
                    onSave = viewModel::saveBookmark,
                    onDismiss = { viewModel.openModal(BrowserModal.BOOKMARKS) }
                )

                BrowserModal.HISTORY -> HistoryManagerDialog(
                    history = history,
                    onOpenUrl = viewModel::navigateToUrl,
                    onDeleteItem = viewModel::deleteHistoryItem,
                    onClearRange = viewModel::clearHistory,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.DOWNLOADS -> DownloadsManagerDialog(
                    downloads = downloads,
                    onOpenFile = viewModel::requestOpenDownloadedFile,
                    onRetry = viewModel::retryDownload,
                    onCancelOrDelete = viewModel::cancelDownload,
                    onOpenSystemDownloads = viewModel::openSystemDownloads,
                    onClearHistory = viewModel::clearDownloadHistory,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.ADD_SHORTCUT -> AddShortcutDialog(
                    onSave = viewModel::saveShortcut,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.CUSTOMIZE_HOMEPAGE -> CustomizeHomepageDialog(
                    settings = settings,
                    onUpdateSettings = viewModel::updateSettings,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.GOOGLE_APPS -> GoogleAppsLauncherDialog(
                    onOpenUrl = viewModel::navigateToUrl,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.GOOGLE_ACCOUNT -> GoogleAccountDialog(
                    authState = googleAuthState,
                    onSignInCredentialManager = onSignInCredentialManager,
                    onSignInOAuthPkce = onSignInOAuthPkce,
                    onSignOut = viewModel::signOutGoogle,
                    onOpenSettings = { viewModel.openModal(BrowserModal.SETTINGS) },
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.INCOGNITO_INFO -> IncognitoDisclosureDialog(
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.SECURITY_INFO -> SecurityStatusDialog(
                    url = activeTab?.url ?: "",
                    sslErrorMessage = activeTab?.sslErrorMessage,
                    safeBrowsingEnabled = settings.safeBrowsingEnabled,
                    adBlockEnabled = settings.adBlockEnabled,
                    onDismiss = { viewModel.openModal(BrowserModal.NONE) }
                )

                BrowserModal.CLEAR_BROWSING_DATA -> ClearBrowsingDataDialog(
                    onClear = viewModel::clearBrowsingData,
                    onDismiss = { viewModel.openModal(BrowserModal.SETTINGS) }
                )

                BrowserModal.SITE_PERMISSIONS -> SitePermissionsDialog(
                    permissions = sitePermissions,
                    onRevoke = viewModel::revokeSitePermission,
                    onClearAll = viewModel::clearAllSitePermissions,
                    onDismiss = { viewModel.openModal(BrowserModal.SETTINGS) }
                )

                BrowserModal.NONE,
                BrowserModal.SETTINGS,
                BrowserModal.EXTENSIONS,
                BrowserModal.PROJECT_STUDIO -> Unit
            }

            pendingExtensionInstallPrompt?.let { prompt ->
                ExtensionPermissionPromptDialog(prompt = prompt)
            }

            pendingGoogleOAuthInterception?.let { prompt ->
                GoogleOAuthInterceptionDialog(
                    targetUrl = prompt.url,
                    onOpenInCustomTab = { onOpenSiteGoogleSignInInCustomTab(prompt.url) },
                    onSwitchTabToGeckoView = viewModel::switchInterceptedTabToGeckoView,
                    onSignInCredentialManager = {
                        viewModel.dismissGoogleOAuthInterception()
                        onSignInCredentialManager()
                    },
                    onDismiss = viewModel::dismissGoogleOAuthInterception
                )
            }

            pendingExternalScheme?.let { prompt ->
                ExternalSchemeConfirmDialog(
                    scheme = prompt.scheme,
                    url = prompt.url,
                    onConfirm = viewModel::confirmExternalScheme,
                    onDismiss = viewModel::dismissExternalScheme
                )
            }

            pendingSitePermission?.let { prompt ->
                SitePermissionPromptDialog(
                    prompt = prompt,
                    onDecision = viewModel::resolveSitePermissionPrompt
                )
            }

            pendingRiskyDownload?.let { prompt ->
                RiskyDownloadConfirmDialog(
                    prompt = prompt,
                    onConfirm = viewModel::confirmRiskyDownload,
                    onDismiss = viewModel::dismissRiskyDownload
                )
            }

            pendingApkInstall?.let { apkItem ->
                ApkInstallConfirmDialog(
                    item = apkItem,
                    onConfirm = viewModel::confirmApkInstall,
                    onDismiss = viewModel::dismissApkInstall
                )
            }

            pendingConnectPrompt?.let { prompt ->
                UserscriptConnectConfirmDialog(
                    prompt = prompt,
                    onAllow = { viewModel.resolveUserscriptConnect(allow = true) },
                    onDeny = { viewModel.resolveUserscriptConnect(allow = false) }
                )
            }

            pendingUserscriptUpdates.firstOrNull()?.let { update ->
                UserscriptUpdateReviewDialog(
                    update = update,
                    onApprove = { viewModel.approveUserscriptUpdate(update) },
                    onSkip = { viewModel.dismissUserscriptUpdate(update.existing.id) }
                )
            }
        }

        if (isAppLocked) {
            AppLockOverlay(
                isIncognitoOnly = false,
                onUnlock = viewModel::unlockAppWithBiometric
            )
        } else if (requiresIncognitoUnlock && isIncognitoActive) {
            AppLockOverlay(
                isIncognitoOnly = true,
                onUnlock = viewModel::unlockIncognitoWithBiometric
            )
        }
    }
}

@Composable
private fun BlockedErrorPage(
    title: String,
    message: String,
    onGoHome: () -> Unit,
    onReload: () -> Unit
) {
    val palette = LocalChromePalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = title,
                tint = palette.dangerRed,
                modifier = Modifier.size(48.dp)
            )
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.primaryText)
            Text(
                text = message,
                fontSize = 13.sp,
                color = palette.secondaryText,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onGoHome) { Text("Back to Homepage") }
                Button(onClick = onReload) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RendererTerminatedPage(
    message: String,
    softwareRenderingEnabled: Boolean,
    onReload: () -> Unit,
    onEnableCompatibilityRendering: () -> Unit,
    onGoHome: () -> Unit
) {
    val palette = LocalChromePalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.toolbarBackground,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, palette.dividerColor),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = stringResource(R.string.renderer_crashed_title),
                    tint = palette.dangerRed,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = stringResource(R.string.renderer_crashed_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.primaryText,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = palette.secondaryText,
                    textAlign = TextAlign.Center
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onReload,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("renderer_recover_reload_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.renderer_action_reload))
                    }
                    if (!softwareRenderingEnabled) {
                        OutlinedButton(
                            onClick = onEnableCompatibilityRendering,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("renderer_enable_compat_button")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.renderer_action_enable_compat))
                        }
                    }
                    OutlinedButton(
                        onClick = onGoHome,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("renderer_go_home_button")
                    ) {
                        Text("Back to Homepage")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RendererUnresponsiveBanner(
    softwareRenderingEnabled: Boolean,
    onWait: () -> Unit,
    onReload: () -> Unit,
    onEnableCompatibilityRendering: () -> Unit
) {
    val palette = LocalChromePalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.toolbarBackground,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, palette.dividerColor),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("renderer_unresponsive_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = stringResource(R.string.renderer_unresponsive_msg),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.renderer_unresponsive_msg),
                    color = palette.primaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(
                    onClick = onWait,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("renderer_wait_button")
                ) {
                    Text(stringResource(R.string.renderer_action_wait))
                }
                Button(
                    onClick = onReload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("renderer_unresponsive_reload_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.renderer_action_reload))
                }
                if (!softwareRenderingEnabled) {
                    OutlinedButton(
                        onClick = onEnableCompatibilityRendering,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("renderer_unresponsive_compat_button")
                    ) {
                        Text(stringResource(R.string.renderer_action_enable_compat))
                    }
                }
            }
        }
    }
}
