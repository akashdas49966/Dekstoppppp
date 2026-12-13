package com.akash.desktopbrowser.viewmodel

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akash.desktopbrowser.adblock.AdBlockFilterUpdateWorker
import com.akash.desktopbrowser.adblock.AdBlockManager
import com.akash.desktopbrowser.adblock.TabAdBlockStats
import com.akash.desktopbrowser.data.ApkActionResult
import com.akash.desktopbrowser.data.BrowserRepository
import com.akash.desktopbrowser.data.BuildLogEntry
import com.akash.desktopbrowser.data.BuildLogLevel
import com.akash.desktopbrowser.data.CustomSearchValidation
import com.akash.desktopbrowser.data.FilterListEntity
import com.akash.desktopbrowser.data.InstalledAddonEntity
import com.akash.desktopbrowser.data.ProjectExportRepository
import com.akash.desktopbrowser.data.ProjectFileEntry
import com.akash.desktopbrowser.data.SiteControlEntity
import com.akash.desktopbrowser.data.SitePermissionEntity
import com.akash.desktopbrowser.data.UserscriptEntity
import com.akash.desktopbrowser.data.ValidationReport
import com.akash.desktopbrowser.engine.BrowserWebViewPool
import com.akash.desktopbrowser.engine.GeckoTabSessionPool
import com.akash.desktopbrowser.engine.WebEngineCallbacks
import com.akash.desktopbrowser.extension.ExtensionManager
import com.akash.desktopbrowser.extension.FirefoxAddonCatalogItem
import com.akash.desktopbrowser.extension.GeckoExtensionController
import com.akash.desktopbrowser.extension.PendingUserscriptInstall
import com.akash.desktopbrowser.extension.PendingUserscriptUpdate
import com.akash.desktopbrowser.manager.BookmarkManager
import com.akash.desktopbrowser.manager.BrowserDownloadManager
import com.akash.desktopbrowser.manager.BrowserTabManager
import com.akash.desktopbrowser.manager.HistoryManager
import com.akash.desktopbrowser.manager.IncognitoManager
import com.akash.desktopbrowser.model.AppThemeMode
import com.akash.desktopbrowser.model.BookmarkItem
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.model.DownloadItem
import com.akash.desktopbrowser.model.DownloadState
import com.akash.desktopbrowser.model.HistoryClearRange
import com.akash.desktopbrowser.model.HomepageBackground
import com.akash.desktopbrowser.model.ShortcutItem
import com.akash.desktopbrowser.model.SuggestionItem
import com.akash.desktopbrowser.model.WebsiteDarkMode
import com.akash.desktopbrowser.navigation.NavigationController
import com.akash.desktopbrowser.security.GoogleAuthManager
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.security.UrlNavigationPolicy
import com.example.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.io.File
import java.util.UUID

enum class BrowserModal {
    NONE,
    BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    SETTINGS,
    EXTENSIONS,
    SITE_CONTROLS,
    CLOSE_CONFIRM,
    TAB_SEARCH,
    ADD_SHORTCUT,
    EDIT_BOOKMARK,
    CUSTOMIZE_HOMEPAGE,
    GOOGLE_APPS,
    GOOGLE_ACCOUNT,
    INCOGNITO_INFO,
    SECURITY_INFO,
    CLEAR_BROWSING_DATA,
    SITE_PERMISSIONS,
    PROJECT_STUDIO
}

enum class StudioPanel {
    OVERVIEW,
    PREVIEW,
    VALIDATION,
    APK_GUIDE,
    LOGS
}

data class ProjectStudioState(
    val activePanel: StudioPanel = StudioPanel.OVERVIEW,
    val isBusy: Boolean = false,
    val fileIndex: List<ProjectFileEntry> = emptyList(),
    val selectedFilePath: String? = null,
    val selectedFileContent: String? = null,
    val validationReport: ValidationReport? = null,
    val apkResult: ApkActionResult? = null,
    val lastZipExportMessage: String? = null,
    val shareableZipFile: File? = null,
    val logs: List<BuildLogEntry> = emptyList()
)

data class ExternalSchemePrompt(
    val tabId: String,
    val scheme: String,
    val url: String
)

data class SitePermissionPrompt(
    val tabId: String,
    val host: String,
    val origin: String?,
    val permissions: List<String>,
    val isGeolocation: Boolean,
    val webPermissionRequest: PermissionRequest? = null,
    val geoCallback: GeolocationPermissions.Callback? = null
)

data class RiskyDownloadPrompt(
    val url: String,
    val userAgent: String,
    val fileName: String,
    val mimeType: String,
    val contentLength: Long,
    val sourceHost: String,
    val isIncognito: Boolean
)

data class UserscriptConnectPrompt(
    val scriptName: String,
    val scriptId: String,
    val targetHost: String,
    val onDecision: (Boolean) -> Unit
)

data class GoogleOAuthInterceptionPrompt(
    val tabId: String,
    val url: String
)

data class FindInPageUiState(
    val isVisible: Boolean = false,
    val query: String = "",
    val currentMatch: Int = 0,
    val totalMatches: Int = 0
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BrowserRepository(application)
    private val projectExportRepository = ProjectExportRepository(application)
    private val tabManager = BrowserTabManager()
    private val bookmarkManager = BookmarkManager(repository)
    private val historyManager = HistoryManager(repository)
    private val downloadManager = BrowserDownloadManager(application, repository)
    private val incognitoManager = IncognitoManager()
    val adBlockManager = AdBlockManager(application)
    val extensionManager = ExtensionManager(application)
    val geckoExtensionController = GeckoExtensionController(application)
    val googleAuthManager = GoogleAuthManager(application)
    private val windowHelper = WindowControlsStateHelper()

    val settings: StateFlow<BrowserSettings> = repository.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        BrowserSettings()
    )

    val tabs: StateFlow<List<BrowserTab>> = tabManager.tabs
    val activeTabId: StateFlow<String> = tabManager.activeTabId

    val activeTab: StateFlow<BrowserTab?> = combine(tabs, activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val hasIncognitoTabs: StateFlow<Boolean> = tabs
        .map { list -> list.any { it.isIncognito } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val folders = bookmarkManager.foldersFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val bookmarks = bookmarkManager.bookmarksFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val history = historyManager.historyFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val shortcuts = repository.shortcutsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val siteControls: StateFlow<List<SiteControlEntity>> =
        repository.siteControlsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sitePermissions: StateFlow<List<SitePermissionEntity>> =
        repository.sitePermissionsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val userscripts: StateFlow<List<UserscriptEntity>> =
        extensionManager.userscriptsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val installedAddons: StateFlow<List<InstalledAddonEntity>> =
        extensionManager.installedAddonsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filterLists: StateFlow<List<FilterListEntity>> =
        repository.filterListsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val adBlockTabStats: StateFlow<Map<String, TabAdBlockStats>> = adBlockManager.tabStats
    val isUpdatingFilters: StateFlow<Boolean> = adBlockManager.isUpdatingFilters
    val loadedFilterRuleCount: StateFlow<Int> = adBlockManager.loadedRuleCount

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _favicons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val favicons: StateFlow<Map<String, Bitmap>> = _favicons.asStateFlow()

    private val _addressInput = MutableStateFlow("")
    val addressInput: StateFlow<String> = _addressInput.asStateFlow()

    private val _suggestions = MutableStateFlow<List<SuggestionItem>>(emptyList())
    val suggestions: StateFlow<List<SuggestionItem>> = _suggestions.asStateFlow()

    private val _showSuggestions = MutableStateFlow(false)
    val showSuggestions: StateFlow<Boolean> = _showSuggestions.asStateFlow()

    private val _activeModal = MutableStateFlow(BrowserModal.NONE)
    val activeModal: StateFlow<BrowserModal> = _activeModal.asStateFlow()

    private val _editingBookmark = MutableStateFlow<BookmarkItem?>(null)
    val editingBookmark: StateFlow<BookmarkItem?> = _editingBookmark.asStateFlow()

    private val _customHomepageBg = MutableStateFlow<ImageBitmap?>(null)
    val customHomepageBg: StateFlow<ImageBitmap?> = _customHomepageBg.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _windowControls = MutableStateFlow(WindowControlsUiState())
    val windowControls: StateFlow<WindowControlsUiState> = _windowControls.asStateFlow()

    private val _isWindowMaximized = MutableStateFlow(false)
    val isWindowMaximized: StateFlow<Boolean> = _isWindowMaximized.asStateFlow()

    private val _addressFocusTick = MutableStateFlow(0)
    val addressFocusTick: StateFlow<Int> = _addressFocusTick.asStateFlow()

    private val _pendingUserscriptInstall = MutableStateFlow<PendingUserscriptInstall?>(null)
    val pendingUserscriptInstall: StateFlow<PendingUserscriptInstall?> = _pendingUserscriptInstall.asStateFlow()

    private val _pendingUserscriptUpdates = MutableStateFlow<List<PendingUserscriptUpdate>>(emptyList())
    val pendingUserscriptUpdates: StateFlow<List<PendingUserscriptUpdate>> = _pendingUserscriptUpdates.asStateFlow()

    private val _editingUserscript = MutableStateFlow<UserscriptEntity?>(null)
    val editingUserscript: StateFlow<UserscriptEntity?> = _editingUserscript.asStateFlow()

    private val _pendingAddonInstall = MutableStateFlow<FirefoxAddonCatalogItem?>(null)
    val pendingAddonInstall: StateFlow<FirefoxAddonCatalogItem?> = _pendingAddonInstall.asStateFlow()

    private val _amoAddons = MutableStateFlow<List<FirefoxAddonCatalogItem>>(extensionManager.getCuratedFirefoxAddons())
    val amoAddons: StateFlow<List<FirefoxAddonCatalogItem>> = _amoAddons.asStateFlow()

    private val _isSearchingAddons = MutableStateFlow(false)
    val isSearchingAddons: StateFlow<Boolean> = _isSearchingAddons.asStateFlow()

    private val _studioState = MutableStateFlow(ProjectStudioState())
    val studioState: StateFlow<ProjectStudioState> = _studioState.asStateFlow()

    // Phase 7 Security Prompts & App Lock States
    private val _pendingExternalSchemePrompt = MutableStateFlow<ExternalSchemePrompt?>(null)
    val pendingExternalSchemePrompt: StateFlow<ExternalSchemePrompt?> = _pendingExternalSchemePrompt.asStateFlow()

    private val _pendingSitePermissionPrompt = MutableStateFlow<SitePermissionPrompt?>(null)
    val pendingSitePermissionPrompt: StateFlow<SitePermissionPrompt?> = _pendingSitePermissionPrompt.asStateFlow()

    private val _pendingRiskyDownload = MutableStateFlow<RiskyDownloadPrompt?>(null)
    val pendingRiskyDownload: StateFlow<RiskyDownloadPrompt?> = _pendingRiskyDownload.asStateFlow()

    private val _pendingApkInstall = MutableStateFlow<DownloadItem?>(null)
    val pendingApkInstall: StateFlow<DownloadItem?> = _pendingApkInstall.asStateFlow()

    private val _pendingConnectPrompt = MutableStateFlow<UserscriptConnectPrompt?>(null)
    val pendingConnectPrompt: StateFlow<UserscriptConnectPrompt?> = _pendingConnectPrompt.asStateFlow()

    val googleAuthState = googleAuthManager.authState
    val geckoExtensions = geckoExtensionController.extensions
    val activeExtensionPopup = geckoExtensionController.activePopup
    val pendingExtensionInstallPrompt = geckoExtensionController.pendingInstallPrompt
    val extensionErrors = geckoExtensionController.extensionErrors
    val isInstallingExtension = geckoExtensionController.isInstalling

    private val _showZoomPopover = MutableStateFlow(false)
    val showZoomPopover: StateFlow<Boolean> = _showZoomPopover.asStateFlow()

    private val _showExtensionPanel = MutableStateFlow(false)
    val showExtensionPanel: StateFlow<Boolean> = _showExtensionPanel.asStateFlow()

    private val _pendingGoogleOAuthInterception = MutableStateFlow<GoogleOAuthInterceptionPrompt?>(null)
    val pendingGoogleOAuthInterception: StateFlow<GoogleOAuthInterceptionPrompt?> =
        _pendingGoogleOAuthInterception.asStateFlow()

    private val _findInPageState = MutableStateFlow(FindInPageUiState())
    val findInPageState: StateFlow<FindInPageUiState> = _findInPageState.asStateFlow()

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _requiresIncognitoUnlock = MutableStateFlow(false)
    val requiresIncognitoUnlock: StateFlow<Boolean> = _requiresIncognitoUnlock.asStateFlow()

    var pendingFileChooserCallback: ValueCallback<Array<Uri>>? = null
    var pendingFileChooserAction: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null
    var onEnterFullscreenAction: ((View, WebChromeClient.CustomViewCallback) -> Unit)? = null
    var onExitFullscreenAction: (() -> Unit)? = null
    var onRequestAndroidPermissions: ((permissions: List<String>, onResult: (Boolean) -> Unit) -> Unit)? = null
    var onRequestBiometricUnlock: ((title: String, subtitle: String, onResult: (Boolean) -> Unit) -> Unit)? = null

    private var suggestJob: Job? = null
    private var lastLoadedCustomBgUrl: String = ""
    private var lastBackgroundedAtMs: Long = 0L
    private val lastZoomHostByTab = mutableMapOf<String, String>()

    @Volatile
    private var isActivityForeground: Boolean = true

    private val rendererMessages by lazy {
        val app = getApplication<Application>()
        RendererTerminationMessages(
            crashedMessage = app.getString(R.string.renderer_crashed_msg),
            oomKilledMessage = app.getString(R.string.renderer_killed_oom_msg),
            crashLoopMessage = app.getString(R.string.renderer_crash_loop_msg)
        )
    }

    private val webCallbacks = object : WebEngineCallbacks {
        override fun onPageStarted(tabId: String, url: String) {
            tabManager.updateTab(tabId) {
                it.copy(
                    url = url,
                    isLoading = true,
                    progress = 15,
                    errorMessage = null,
                    sslErrorMessage = null,
                    sslErrorFailingUrl = null,
                    httpsUpgradeFailedUrl = null,
                    httpsFallbackOriginalUrl = null,
                    safeBrowsingWarningUrl = null,
                    safeBrowsingThreatLabel = null,
                    isRendererUnresponsive = false,
                    rendererTerminatedMessage = null,
                    pendingRendererRecovery = false
                )
            }
            if (tabId == activeTabId.value) {
                _addressInput.value = if (url == BrowserConstants.HOME_URL) "" else url
            }
            val host = SecurityUtils.extractHost(url)
            val tab = tabs.value.firstOrNull { it.id == tabId }
            if (tab != null && !tab.isIncognito && host.isNotBlank() && lastZoomHostByTab[tabId] != host) {
                lastZoomHostByTab[tabId] = host
                viewModelScope.launch {
                    val savedZoom = repository.getSiteZoomPercent(host)
                    val targetZoom = savedZoom ?: settings.value.defaultZoomPercent
                    applyZoomPercentToTab(tabId, targetZoom, persistSitePref = false)
                }
            }
        }

        override fun onPageFinished(tabId: String, url: String, title: String) {
            tabManager.updateTab(tabId) {
                RendererRecoveryStateHelper.onPageFinishedSuccessfully(
                    it.copy(
                        url = url,
                        title = title.ifBlank { url },
                        isLoading = false,
                        progress = 100
                    )
                )
            }
            if (tabId == activeTabId.value) {
                _addressInput.value = if (url == BrowserConstants.HOME_URL) "" else url
            }
            val tab = tabs.value.firstOrNull { it.id == tabId }
            if (tab != null) {
                viewModelScope.launch {
                    historyManager.recordVisit(title, url, tab.isIncognito)
                    persistSession()
                }
            }
        }

        override fun onProgressChanged(tabId: String, progress: Int) {
            tabManager.updateTab(tabId) {
                it.copy(progress = progress, isLoading = progress in 1..99)
            }
        }

        override fun onTitleChanged(tabId: String, title: String) {
            tabManager.updateTab(tabId) { it.copy(title = title) }
        }

        override fun onFaviconReceived(tabId: String, favicon: Bitmap) {
            _favicons.value = _favicons.value + (tabId to favicon)
        }

        override fun onNavStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
            tabManager.updateTab(tabId) { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
        }

        override fun onNetworkError(tabId: String, message: String) {
            tabManager.updateTab(tabId) {
                it.copy(isLoading = false, errorMessage = message)
            }
        }

        override fun onSslError(tabId: String, message: String, failingUrl: String) {
            tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = false,
                    sslErrorMessage = message,
                    sslErrorFailingUrl = failingUrl
                )
            }
        }

        override fun onHttpsUpgradeFailed(tabId: String, upgradedHttpsUrl: String, originalHttpUrl: String) {
            tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = false,
                    httpsUpgradeFailedUrl = upgradedHttpsUrl,
                    httpsFallbackOriginalUrl = originalHttpUrl
                )
            }
        }

        override fun onSafeBrowsingHit(tabId: String, url: String, threatLabel: String) {
            tabManager.updateTab(tabId) {
                it.copy(
                    isLoading = false,
                    safeBrowsingWarningUrl = url,
                    safeBrowsingThreatLabel = threatLabel
                )
            }
        }

        override fun onConfirmExternalScheme(tabId: String, scheme: String, url: String) {
            _pendingExternalSchemePrompt.value = ExternalSchemePrompt(tabId = tabId, scheme = scheme, url = url)
        }

        override fun onNavigationBlocked(tabId: String, reason: String) {
            _toastMessage.value = reason
        }

        override fun onSitePermissionRequest(
            tabId: String,
            originHost: String,
            permissions: List<String>,
            request: PermissionRequest
        ) {
            viewModelScope.launch {
                val decisions = permissions.map { perm ->
                    perm to repository.getSitePermission(originHost, perm)
                }
                if (decisions.any { it.second?.granted == false }) {
                    request.deny()
                    return@launch
                }
                if (decisions.all { it.second?.granted == true }) {
                    val androidPerms = mapSitePermsToAndroidPerms(permissions)
                    val dispatcher = onRequestAndroidPermissions
                    if (androidPerms.isNotEmpty() && dispatcher != null) {
                        dispatcher(androidPerms) { granted ->
                            if (granted) request.grant(request.resources) else request.deny()
                        }
                    } else {
                        request.grant(request.resources)
                    }
                    return@launch
                }
                _pendingSitePermissionPrompt.value = SitePermissionPrompt(
                    tabId = tabId,
                    host = originHost,
                    origin = request.origin?.toString(),
                    permissions = permissions,
                    isGeolocation = false,
                    webPermissionRequest = request
                )
            }
        }

        override fun onGeolocationPermissionRequest(
            tabId: String,
            origin: String,
            originHost: String,
            callback: GeolocationPermissions.Callback
        ) {
            viewModelScope.launch {
                val stored = repository.getSitePermission(originHost, "LOCATION")
                if (stored?.granted == false) {
                    callback.invoke(origin, false, false)
                    return@launch
                }
                if (stored?.granted == true) {
                    val dispatcher = onRequestAndroidPermissions
                    if (dispatcher != null) {
                        dispatcher(listOf(Manifest.permission.ACCESS_FINE_LOCATION)) { granted ->
                            callback.invoke(origin, granted, true)
                        }
                    } else {
                        callback.invoke(origin, true, true)
                    }
                    return@launch
                }
                _pendingSitePermissionPrompt.value = SitePermissionPrompt(
                    tabId = tabId,
                    host = originHost,
                    origin = origin,
                    permissions = listOf("LOCATION"),
                    isGeolocation = true,
                    geoCallback = callback
                )
            }
        }

        override fun onRendererTerminated(tabId: String, didCrash: Boolean) {
            tabManager.updateTab(tabId) { current ->
                RendererRecoveryStateHelper.onRendererTerminated(
                    tab = current,
                    didCrash = didCrash,
                    isActivityForeground = isActivityForeground,
                    messages = rendererMessages
                )
            }
        }

        override fun onRendererResponsiveStateChanged(tabId: String, isUnresponsive: Boolean) {
            tabManager.updateTab(tabId) { current ->
                RendererRecoveryStateHelper.onRendererResponsiveChanged(current, isUnresponsive)
            }
        }

        override fun onDownloadRequested(
            url: String,
            userAgent: String,
            fileName: String,
            mimeType: String,
            contentLength: Long,
            sourceHost: String,
            isIncognito: Boolean
        ) {
            val safeName = SecurityUtils.sanitizeFileName(fileName)
            val isRisky = SecurityUtils.isRiskyDownloadFile(safeName, mimeType) ||
                contentLength >= 50L * 1024L * 1024L
            if (isRisky) {
                viewModelScope.launch {
                    val resolvedLength = if (contentLength > 0L) {
                        contentLength
                    } else {
                        downloadManager.probeContentLength(url, userAgent)
                    }
                    _pendingRiskyDownload.value = RiskyDownloadPrompt(
                        url = url,
                        userAgent = userAgent,
                        fileName = safeName,
                        mimeType = mimeType,
                        contentLength = resolvedLength,
                        sourceHost = sourceHost.ifBlank { SecurityUtils.extractHost(url) },
                        isIncognito = isIncognito
                    )
                }
            } else {
                startEnqueuedDownload(url, safeName, userAgent, mimeType, isIncognito)
            }
        }

        override fun onOpenNewTab(url: String, isIncognito: Boolean) {
            openNewTab(url = url, isIncognito = isIncognito)
        }

        override fun onPopupBlocked(tabId: String) {
            _toastMessage.value = "Blocked unrequested pop-up window"
        }

        override fun onRedirectBlocked(tabId: String, targetUrl: String) {
            _toastMessage.value = "Blocked forced background redirect"
        }

        override fun onUserscriptUrlDetected(url: String) {
            installUserscriptFromUrl(url)
        }

        override fun onConfirmUserscriptConnect(
            scriptName: String,
            scriptId: String,
            targetHost: String,
            onDecision: (Boolean) -> Unit
        ) {
            _pendingConnectPrompt.value = UserscriptConnectPrompt(
                scriptName = scriptName,
                scriptId = scriptId,
                targetHost = targetHost,
                onDecision = onDecision
            )
        }

        override fun onShowFileChooser(
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: WebChromeClient.FileChooserParams?
        ): Boolean {
            return pendingFileChooserAction?.invoke(filePathCallback, fileChooserParams) ?: false
        }

        override fun onEnterVideoFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
            onEnterFullscreenAction?.invoke(view, callback)
        }

        override fun onExitVideoFullscreen() {
            onExitFullscreenAction?.invoke()
        }

        override fun onGoogleOAuthIntercepted(tabId: String, url: String) {
            _pendingGoogleOAuthInterception.value = GoogleOAuthInterceptionPrompt(tabId = tabId, url = url)
        }

        override fun onFindInPageResult(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int) {
            if (tabId == activeTabId.value) {
                _findInPageState.value = _findInPageState.value.copy(
                    currentMatch = activeMatchOrdinal,
                    totalMatches = numberOfMatches
                )
            }
        }

        override fun onZoomScaleChanged(tabId: String, zoomPercent: Int) {
            applyZoomPercentToTab(tabId, zoomPercent, persistSitePref = true)
        }
    }

    val webViewPool = BrowserWebViewPool(
        context = application,
        incognitoManager = incognitoManager,
        adBlockManager = adBlockManager,
        extensionManager = extensionManager,
        callbacks = webCallbacks
    )

    val geckoSessionPool = GeckoTabSessionPool(
        context = application,
        extensionManager = extensionManager,
        extensionController = geckoExtensionController,
        callbacks = webCallbacks
    )

    private val isGeckoActive: Boolean
        get() = settings.value.browserEngineType == BrowserEngineType.GECKOVIEW &&
            geckoSessionPool.runtimeInitError == null

    init {
        appendStudioLog(BuildLogLevel.INFO, "AKASH Desktop Browser initialized; GeckoView WebExtensions & OAuth security active.")
        AdBlockFilterUpdateWorker.schedulePeriodic(application)

        geckoExtensionController.onOpenUrlInNewTab = { url, isIncognito ->
            openNewTab(url = url, isIncognito = isIncognito)
        }
        geckoExtensionController.onStatusToast = { msg ->
            _toastMessage.value = msg
        }
        geckoExtensionController.onCreateTabSession = { url, active ->
            createTabSessionForExtension(url, active)
        }

        viewModelScope.launch {
            repository.seedDefaultsIfNeeded()
            val initialSettings = repository.settingsFlow.first()
            if (initialSettings.appLockEnabled) {
                _isAppLocked.value = true
            }
            _windowControls.value = _windowControls.value.copy(
                isCompactLayout = initialSettings.isCompactWindowLayout
            )
            val (savedTabs, activeId) = repository.loadSavedTabs()
            tabManager.restoreTabs(
                savedTabs = savedTabs,
                activeId = activeId,
                desktopDefault = initialSettings.desktopModeDefault,
                zoomPercent = initialSettings.defaultZoomPercent
            )
            syncAddressToActiveTab()
        }

        viewModelScope.launch {
            combine(settings, siteControls, activeTab) { current, controls, tab ->
                Triple(current, controls, tab)
            }.collect { (current, controls, tab) ->
                val uiMode = getApplication<Application>().resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK
                val isSystemDark = uiMode == Configuration.UI_MODE_NIGHT_YES
                val isAppDark = WindowControlsStateHelper.isEffectiveDarkTheme(
                    settings = current,
                    isSystemDark = isSystemDark,
                    isIncognito = tab?.isIncognito == true
                )
                val darkMap = controls.associate { it.host.lowercase() to it.darkModeOverride }
                val insecureMap = controls.associate { it.host.lowercase() to it.allowInsecureContent }
                webViewPool.updateGlobalSettings(current, isAppDark, darkMap, insecureMap)
                geckoSessionPool.updateGlobalSettings(current, isAppDark, darkMap)

                if (current.homepageBackground == HomepageBackground.CUSTOM_IMAGE &&
                    current.customBackgroundUrl.isNotBlank() &&
                    current.customBackgroundUrl != lastLoadedCustomBgUrl
                ) {
                    lastLoadedCustomBgUrl = current.customBackgroundUrl
                    _customHomepageBg.value = repository.loadBitmapFromUrl(current.customBackgroundUrl)
                } else if (current.homepageBackground != HomepageBackground.CUSTOM_IMAGE) {
                    lastLoadedCustomBgUrl = ""
                    _customHomepageBg.value = null
                }
            }
        }

        viewModelScope.launch {
            downloadManager.downloadsFlow.collect { records ->
                _downloads.value = downloadManager.refreshStatus(records)
            }
        }

        viewModelScope.launch {
            while (isActive) {
                delay(1500L)
                val current = _downloads.value
                if (current.any {
                        it.state == DownloadState.DOWNLOADING || it.state == DownloadState.PENDING
                    }
                ) {
                    _downloads.value = downloadManager.refreshStatus(current)
                }
            }
        }
    }

    fun getOrCreateActiveWebView(tab: BrowserTab): WebView {
        return webViewPool.getOrCreateWebView(tab, settings.value)
    }

    fun getOrCreateActiveGeckoView(tab: BrowserTab): GeckoView? {
        val view = geckoSessionPool.getOrCreateGeckoView(tab, settings.value)
        if (view == null && geckoSessionPool.runtimeInitError != null) {
            _toastMessage.value = "GeckoView unavailable (${geckoSessionPool.runtimeInitError}); falling back to WebView"
        }
        return view
    }

    private fun createTabSessionForExtension(url: String, active: Boolean): GeckoResult<GeckoSession> {
        val currentSettings = settings.value
        val targetUrl = url.ifBlank { BrowserConstants.HOME_URL }
        val tab = tabManager.openTab(
            url = targetUrl,
            isIncognito = false,
            isDesktopMode = currentSettings.desktopModeDefault,
            zoomPercent = currentSettings.defaultZoomPercent,
            maxTabs = currentSettings.maxTabCount
        ) ?: return GeckoResult.fromValue(null)
        val session = geckoSessionPool.getOrCreateSession(tab, currentSettings)
        if (active) {
            geckoSessionPool.setTabActive(tab.id)
            syncAddressToActiveTab()
        }
        viewModelScope.launch { persistSession() }
        return GeckoResult.fromValue(session)
    }

    fun selectTab(tabId: String) {
        tabManager.selectTab(tabId)
        _showSuggestions.value = false
        geckoSessionPool.setTabActive(tabId)
        syncAddressToActiveTab()
        val selected = tabs.value.firstOrNull { it.id == tabId }
        if (selected != null &&
            selected.pendingRendererRecovery &&
            selected.consecutiveRendererCrashes < RendererRecoveryStateHelper.MAX_CONSECUTIVE_AUTO_CRASHES &&
            isActivityForeground
        ) {
            reloadRecoveredTab(selected.id)
        }
        viewModelScope.launch { persistSession() }
    }

    fun openNewTab(url: String = BrowserConstants.HOME_URL, isIncognito: Boolean = false) {
        val currentSettings = settings.value
        val tab = tabManager.openTab(
            url = url,
            isIncognito = isIncognito,
            isDesktopMode = currentSettings.desktopModeDefault,
            zoomPercent = currentSettings.defaultZoomPercent,
            maxTabs = currentSettings.maxTabCount
        )
        if (tab == null) {
            _toastMessage.value = "Tab limit reached (${currentSettings.maxTabCount} tabs)."
            return
        }
        syncAddressToActiveTab()
        viewModelScope.launch { persistSession() }
    }

    fun closeTab(tabId: String) {
        val currentSettings = settings.value
        val (closing, remainingIncognito) = tabManager.closeTab(
            tabId = tabId,
            desktopDefault = currentSettings.desktopModeDefault,
            zoomPercent = currentSettings.defaultZoomPercent
        )
        if (closing != null) {
            webViewPool.destroyTab(closing.id, closing.isIncognito, remainingIncognito)
            geckoSessionPool.destroyTab(closing.id)
            lastZoomHostByTab.remove(closing.id)
            _favicons.value = _favicons.value - closing.id
        }
        syncAddressToActiveTab()
        viewModelScope.launch { persistSession() }
    }

    fun closeAllTabs() {
        val allIds = tabs.value.map { it.id }
        allIds.forEach { id ->
            val currentSettings = settings.value
            val (closing, remainingIncognito) = tabManager.closeTab(
                tabId = id,
                desktopDefault = currentSettings.desktopModeDefault,
                zoomPercent = currentSettings.defaultZoomPercent
            )
            if (closing != null) {
                webViewPool.destroyTab(closing.id, closing.isIncognito, remainingIncognito)
                geckoSessionPool.destroyTab(closing.id)
                lastZoomHostByTab.remove(closing.id)
                _favicons.value = _favicons.value - closing.id
            }
        }
        syncAddressToActiveTab()
        viewModelScope.launch { persistSession() }
    }

    fun onAddressInputChanged(input: String) {
        _addressInput.value = input
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            _suggestions.value = emptyList()
            _showSuggestions.value = false
            return
        }
        val isIncognito = activeTab.value?.isIncognito == true
        suggestJob?.cancel()
        if (isIncognito) {
            _suggestions.value = emptyList()
            _showSuggestions.value = false
            return
        }
        suggestJob = viewModelScope.launch {
            delay(250L)
            val list = repository.fetchSearchSuggestions(
                query = trimmed,
                engine = settings.value.searchEngine,
                isIncognito = false,
                bookmarks = bookmarks.value,
                history = history.value
            )
            _suggestions.value = list
            _showSuggestions.value = list.isNotEmpty()
        }
    }

    fun dismissSuggestions() {
        _showSuggestions.value = false
    }

    fun navigateFromAddressBar(rawInput: String) {
        _showSuggestions.value = false
        val trimmed = rawInput.trim()
        val typedScheme = SecurityUtils.extractScheme(trimmed)
        if (typedScheme in SecurityUtils.BLOCKED_DANGEROUS_SCHEMES) {
            _toastMessage.value = "Blocked '$typedScheme:' URL from address bar for security"
            return
        }
        val target = NavigationController.resolveInputToUrl(trimmed, settings.value)
        navigateToUrl(target)
    }

    fun searchSelectedText(selectedText: String) {
        val trimmed = selectedText.trim()
        if (trimmed.isEmpty()) return
        val searchUrl = NavigationController.buildQuerySearchUrl(
            query = trimmed,
            engine = settings.value.searchEngine,
            customSearchUrlTemplate = settings.value.customSearchUrlTemplate
        )
        openNewTab(url = searchUrl, isIncognito = activeTab.value?.isIncognito == true)
    }

    fun searchCurrentWebViewSelection() {
        val tab = activeTab.value ?: return
        webViewPool.evaluateInTab(tab.id, "(window.getSelection() || '').toString()") { raw ->
            val unquoted = raw?.trim()?.removeSurrounding("\"")?.replace("\\n", " ")?.trim().orEmpty()
            if (unquoted.isNotBlank() && unquoted != "null") {
                searchSelectedText(unquoted)
            }
        }
    }

    fun navigateToUrl(url: String) {
        _showSuggestions.value = false
        val tab = activeTab.value ?: return
        val policy = SecurityUtils.evaluateNavigationUrl(
            rawUrl = url,
            httpsOnlyModeEnabled = settings.value.httpsOnlyModeEnabled,
            isAppAssetHost = true
        )
        when (policy) {
            is UrlNavigationPolicy.Block -> {
                _toastMessage.value = policy.reason
                return
            }
            is UrlNavigationPolicy.ConfirmExternalScheme -> {
                _pendingExternalSchemePrompt.value = ExternalSchemePrompt(tab.id, policy.scheme, policy.url)
                return
            }
            is UrlNavigationPolicy.AllowWeb -> {
                if ((policy.normalizedUrl.startsWith("http://", true) || policy.normalizedUrl.startsWith("https://", true)) &&
                    extensionManager.isUserscriptUrl(policy.normalizedUrl)
                ) {
                    installUserscriptFromUrl(policy.normalizedUrl)
                    return
                }
                val finalUrl = policy.normalizedUrl
                val host = SecurityUtils.extractHost(finalUrl)
                tabManager.updateTab(tab.id) {
                    it.copy(
                        url = finalUrl,
                        errorMessage = null,
                        sslErrorMessage = null,
                        sslErrorFailingUrl = null,
                        httpsUpgradeFailedUrl = null,
                        httpsFallbackOriginalUrl = null,
                        safeBrowsingWarningUrl = null,
                        safeBrowsingThreatLabel = null,
                        isRendererUnresponsive = false,
                        rendererTerminatedMessage = null,
                        pendingRendererRecovery = false
                    )
                }
                _addressInput.value = if (finalUrl == BrowserConstants.HOME_URL) "" else finalUrl
                if (finalUrl != BrowserConstants.HOME_URL) {
                    viewModelScope.launch {
                        if (!tab.isIncognito && host.isNotBlank()) {
                            lastZoomHostByTab[tab.id] = host
                            val savedZoom = repository.getSiteZoomPercent(host) ?: settings.value.defaultZoomPercent
                            applyZoomPercentToTab(tab.id, savedZoom, persistSitePref = false)
                        }
                        if (isGeckoActive) {
                            if (geckoSessionPool.findSession(tab.id) != null) {
                                geckoSessionPool.loadTabUrl(tab.id, finalUrl)
                            }
                        } else {
                            webViewPool.findWebView(tab.id)?.let { wv ->
                                webViewPool.loadTabUrl(wv, tab.id, finalUrl)
                            }
                        }
                    }
                }
                viewModelScope.launch { persistSession() }
            }
        }
    }

    fun goHome() {
        val home = settings.value.homepageUrl.ifBlank { BrowserConstants.HOME_URL }
        navigateToUrl(home)
    }

    fun goBack(): Boolean {
        val tab = activeTab.value ?: return false
        if (!tab.httpsUpgradeFailedUrl.isNullOrBlank() ||
            !tab.sslErrorMessage.isNullOrBlank() ||
            !tab.safeBrowsingWarningUrl.isNullOrBlank()
        ) {
            goBackFromSecurityWarning(tab.id)
            return true
        }
        if (tab.url == BrowserConstants.HOME_URL) return false
        if (isGeckoActive) {
            return if (tab.canGoBack) {
                geckoSessionPool.goBack(tab.id)
                true
            } else {
                navigateToUrl(BrowserConstants.HOME_URL)
                true
            }
        }
        val wv = webViewPool.findWebView(tab.id)
        return if (wv != null && wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            navigateToUrl(BrowserConstants.HOME_URL)
            true
        }
    }

    fun goForward() {
        val tab = activeTab.value ?: return
        if (isGeckoActive) {
            if (tab.canGoForward) geckoSessionPool.goForward(tab.id)
            return
        }
        if (tab.url == BrowserConstants.HOME_URL) {
            val wv = webViewPool.findWebView(tab.id)
            val forwardUrl = wv?.url
            if (wv != null && !forwardUrl.isNullOrBlank() && forwardUrl != BrowserConstants.HOME_URL) {
                tabManager.updateTab(tab.id) { it.copy(url = forwardUrl) }
                _addressInput.value = forwardUrl
            }
            return
        }
        val wv = webViewPool.findWebView(tab.id)
        if (wv != null && wv.canGoForward()) {
            wv.goForward()
        }
    }

    fun refreshOrStop() {
        val tab = activeTab.value ?: return
        if (tab.url == BrowserConstants.HOME_URL) return
        if (isGeckoActive) {
            if (tab.isLoading) geckoSessionPool.stopLoading(tab.id) else geckoSessionPool.reload(tab.id)
            return
        }
        val wv = webViewPool.findWebView(tab.id) ?: return
        if (tab.isLoading) wv.stopLoading() else wv.reload()
    }

    fun toggleDesktopMode() {
        val tab = activeTab.value ?: return
        val next = !tab.isDesktopMode
        tabManager.updateTab(tab.id) { it.copy(isDesktopMode = next) }
        if (isGeckoActive) {
            geckoSessionPool.setDesktopMode(tab.id, next)
        } else {
            webViewPool.findWebView(tab.id)?.let { wv ->
                webViewPool.applySettings(wv, tab.copy(isDesktopMode = next), settings.value)
                if (tab.url != BrowserConstants.HOME_URL) wv.reload()
            }
        }
        _toastMessage.value = if (next) "Desktop User-Agent enabled" else "Mobile User-Agent enabled"
        viewModelScope.launch { persistSession() }
    }

    fun openZoomPopover() {
        _showExtensionPanel.value = false
        _showZoomPopover.value = true
    }

    fun closeZoomPopover() {
        _showZoomPopover.value = false
    }

    fun adjustZoom(deltaPercent: Int) {
        val tab = activeTab.value ?: return
        val next = if (deltaPercent == 10 || deltaPercent == -10) {
            BrowserConstants.nextZoomStep(tab.zoomPercent, deltaPercent > 0)
        } else {
            (tab.zoomPercent + deltaPercent).coerceIn(
                BrowserConstants.MIN_ZOOM_PERCENT,
                BrowserConstants.MAX_ZOOM_PERCENT
            )
        }
        applyZoomPercentToTab(tab.id, next, persistSitePref = true)
    }

    fun setZoomPercentExact(zoomPercent: Int) {
        val tab = activeTab.value ?: return
        applyZoomPercentToTab(tab.id, zoomPercent, persistSitePref = true)
    }

    fun resetZoom() {
        val tab = activeTab.value ?: return
        applyZoomPercentToTab(tab.id, BrowserConstants.DEFAULT_ZOOM_PERCENT, persistSitePref = true)
    }

    fun clearSiteZoomPreferences() {
        viewModelScope.launch {
            repository.clearAllSiteZoomPrefs()
            _toastMessage.value = "Cleared all saved per-site zoom preferences"
        }
    }

    private fun applyZoomPercentToTab(tabId: String, zoomPercent: Int, persistSitePref: Boolean) {
        val clamped = zoomPercent.coerceIn(
            BrowserConstants.MIN_ZOOM_PERCENT,
            BrowserConstants.MAX_ZOOM_PERCENT
        )
        val currentTab = tabs.value.firstOrNull { it.id == tabId } ?: return
        val updatedTab = currentTab.copy(zoomPercent = clamped)
        tabManager.updateTab(tabId) { it.copy(zoomPercent = clamped) }
        webViewPool.findWebView(tabId)?.let { wv ->
            webViewPool.applySettings(wv, updatedTab, settings.value)
        }
        geckoSessionPool.applyZoom(tabId, clamped)

        if (persistSitePref && !updatedTab.isIncognito && updatedTab.url != BrowserConstants.HOME_URL) {
            val host = SecurityUtils.extractHost(updatedTab.url)
            if (host.isNotBlank()) {
                lastZoomHostByTab[tabId] = host
                viewModelScope.launch {
                    repository.setSiteZoomPercent(host, clamped)
                    persistSession()
                }
            }
        }
    }

    fun toggleCurrentPageBookmark() {
        val tab = activeTab.value ?: return
        if (tab.url == BrowserConstants.HOME_URL) {
            _toastMessage.value = "Open a webpage to bookmark it."
            return
        }
        viewModelScope.launch {
            val added = bookmarkManager.toggleBookmark(tab.title, tab.url, bookmarks.value)
            _toastMessage.value = if (added) "Bookmark saved" else "Bookmark removed"
        }
    }

    fun saveBookmark(id: String?, title: String, url: String, folderId: String) {
        viewModelScope.launch {
            bookmarkManager.addOrUpdateBookmark(id, title, url, folderId)
            _editingBookmark.value = null
            _activeModal.value = BrowserModal.BOOKMARKS
        }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { bookmarkManager.removeBookmarkById(id) }
    }

    fun createBookmarkFolder(name: String) {
        viewModelScope.launch { bookmarkManager.createFolder(name) }
    }

    fun deleteBookmarkFolder(folderId: String) {
        viewModelScope.launch { bookmarkManager.deleteFolder(folderId) }
    }

    fun openEditBookmark(item: BookmarkItem?) {
        _editingBookmark.value = item
        _activeModal.value = BrowserModal.EDIT_BOOKMARK
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch { historyManager.deleteEntry(id) }
    }

    fun clearHistory(range: HistoryClearRange) {
        viewModelScope.launch {
            historyManager.clearByRange(range)
            _toastMessage.value = "History cleared (${range.label})"
        }
    }

    fun clearWebCacheAndCookies(clearCookies: Boolean, clearCache: Boolean, clearSiteData: Boolean) {
        webViewPool.clearBrowsingData(clearCookies, clearCache, clearSiteData)
        geckoSessionPool.clearBrowsingData(clearCookies, clearCache, clearSiteData)
        _toastMessage.value = "Selected site data cleared"
    }

    fun clearBrowsingData(
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        clearDownloads: Boolean,
        clearSitePermissions: Boolean,
        range: HistoryClearRange
    ) {
        viewModelScope.launch {
            if (clearHistory) {
                historyManager.clearByRange(range)
            }
            if (clearCookies || clearCache || clearSiteData) {
                webViewPool.clearBrowsingData(clearCookies, clearCache, clearSiteData)
                geckoSessionPool.clearBrowsingData(clearCookies, clearCache, clearSiteData)
            }
            if (clearDownloads) {
                val cutoff = if (range.durationMs == null) null else System.currentTimeMillis() - range.durationMs
                repository.deleteDownloadsSince(cutoff)
            }
            if (clearSitePermissions) {
                val cutoff = if (range.durationMs == null) null else System.currentTimeMillis() - range.durationMs
                repository.clearSitePermissionsSince(cutoff)
            }
            _toastMessage.value = "Cleared selected browsing data (${range.label})"
        }
    }

    fun performClearOnExitIfEnabled() {
        if (!settings.value.clearDataOnExit) return
        webViewPool.clearBrowsingData(clearCookies = true, clearCache = true, clearSiteData = true)
        geckoSessionPool.clearBrowsingData(clearCookies = true, clearCache = true, clearSiteData = true)
        viewModelScope.launch {
            historyManager.clearByRange(HistoryClearRange.ALL_TIME)
        }
    }

    fun saveShortcut(title: String, url: String) {
        val cleanUrl = NavigationController.resolveInputToUrl(url, settings.value)
        viewModelScope.launch {
            repository.saveShortcut(
                ShortcutItem(
                    id = "sc_${UUID.randomUUID()}",
                    title = title.ifBlank { cleanUrl },
                    url = cleanUrl,
                    iconType = "web",
                    sortOrder = shortcuts.value.size
                )
            )
            _activeModal.value = BrowserModal.NONE
        }
    }

    fun deleteShortcut(id: String) {
        viewModelScope.launch { repository.deleteShortcut(id) }
    }

    // --- Downloads & APK confirmation ---

    private fun startEnqueuedDownload(
        url: String,
        fileName: String,
        userAgent: String,
        mimeType: String,
        isIncognito: Boolean
    ) {
        viewModelScope.launch {
            val res = downloadManager.enqueueDownload(url, fileName, userAgent, mimeType, isIncognito)
            res.onSuccess {
                _toastMessage.value = "Downloading ${it.fileName}"
                _activeModal.value = BrowserModal.DOWNLOADS
            }.onFailure { err ->
                _toastMessage.value = "Download failed: ${err.message ?: "Unknown error"}"
            }
        }
    }

    fun confirmRiskyDownload() {
        val pending = _pendingRiskyDownload.value ?: return
        _pendingRiskyDownload.value = null
        startEnqueuedDownload(
            url = pending.url,
            fileName = pending.fileName,
            userAgent = pending.userAgent,
            mimeType = pending.mimeType,
            isIncognito = pending.isIncognito
        )
    }

    fun dismissRiskyDownload() {
        _pendingRiskyDownload.value = null
        _toastMessage.value = "Download cancelled"
    }

    fun requestOpenDownloadedFile(item: DownloadItem) {
        if (SecurityUtils.isApkFile(item.fileName, item.mimeType)) {
            _pendingApkInstall.value = item
        } else {
            openDownloadedFile(item)
        }
    }

    fun confirmApkInstall() {
        val item = _pendingApkInstall.value ?: return
        _pendingApkInstall.value = null
        openDownloadedFile(item)
    }

    fun dismissApkInstall() {
        _pendingApkInstall.value = null
    }

    fun openDownloadedFile(item: DownloadItem) {
        if (!downloadManager.openDownloadedFile(item)) {
            _toastMessage.value = "No viewer available for ${item.fileName}"
        }
    }

    fun openSystemDownloads() {
        if (!downloadManager.openSystemDownloadsApp()) {
            _toastMessage.value = "Downloads app unavailable"
        }
    }

    fun cancelDownload(item: DownloadItem) {
        viewModelScope.launch { downloadManager.cancelDownload(item) }
    }

    fun retryDownload(item: DownloadItem) {
        viewModelScope.launch { downloadManager.retryDownload(item) }
    }

    fun clearDownloadHistory() {
        viewModelScope.launch { downloadManager.clearAllRecords() }
    }

    // --- Phase 7 Security Warnings & Site Permissions ---

    fun allowHttpFallbackForCurrentTab(tabId: String) {
        val tab = tabs.value.firstOrNull { it.id == tabId } ?: return
        val httpUrl = tab.httpsFallbackOriginalUrl ?: return
        tabManager.updateTab(tabId) {
            it.copy(
                httpsUpgradeFailedUrl = null,
                httpsFallbackOriginalUrl = null,
                url = httpUrl
            )
        }
        _addressInput.value = httpUrl
        if (isGeckoActive) {
            geckoSessionPool.allowHttpFallbackForSessionAndLoad(tabId, httpUrl)
        } else {
            webViewPool.allowHttpFallbackForSessionAndLoad(tabId, httpUrl)
        }
    }

    fun proceedPendingSslError(tabId: String) {
        tabManager.updateTab(tabId) {
            it.copy(sslErrorMessage = null, sslErrorFailingUrl = null, isLoading = true)
        }
        webViewPool.proceedPendingSslError(tabId)
    }

    fun cancelPendingSslError(tabId: String) {
        webViewPool.cancelPendingSslError(tabId)
        goBackFromSecurityWarning(tabId)
    }

    fun resolveSafeBrowsingWarning(tabId: String, proceed: Boolean) {
        tabManager.updateTab(tabId) {
            it.copy(safeBrowsingWarningUrl = null, safeBrowsingThreatLabel = null)
        }
        webViewPool.resolveSafeBrowsingHit(tabId, proceed)
        if (!proceed) {
            val wv = webViewPool.findWebView(tabId)
            if (wv == null || !wv.canGoBack()) {
                navigateToUrl(BrowserConstants.HOME_URL)
            }
        }
    }

    fun goBackFromSecurityWarning(tabId: String) {
        webViewPool.cancelPendingSslError(tabId)
        webViewPool.resolveSafeBrowsingHit(tabId, proceed = false)
        tabManager.updateTab(tabId) {
            it.copy(
                sslErrorMessage = null,
                sslErrorFailingUrl = null,
                httpsUpgradeFailedUrl = null,
                httpsFallbackOriginalUrl = null,
                safeBrowsingWarningUrl = null,
                safeBrowsingThreatLabel = null
            )
        }
        val wv = webViewPool.findWebView(tabId)
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            navigateToUrl(BrowserConstants.HOME_URL)
        }
    }

    fun confirmExternalScheme() {
        val prompt = _pendingExternalSchemePrompt.value ?: return
        _pendingExternalSchemePrompt.value = null
        webViewPool.launchConfirmedExternalUri(prompt.tabId, prompt.url)
    }

    fun dismissExternalScheme() {
        _pendingExternalSchemePrompt.value = null
    }

    fun resolveSitePermissionPrompt(allow: Boolean, rememberDecision: Boolean) {
        val prompt = _pendingSitePermissionPrompt.value ?: return
        _pendingSitePermissionPrompt.value = null

        if (!allow) {
            if (rememberDecision) {
                viewModelScope.launch {
                    prompt.permissions.forEach { perm ->
                        repository.setSitePermission(prompt.host, perm, granted = false)
                    }
                }
            }
            if (prompt.isGeolocation) {
                prompt.geoCallback?.invoke(prompt.origin.orEmpty(), false, rememberDecision)
            } else {
                prompt.webPermissionRequest?.deny()
            }
            return
        }

        val androidPerms = mapSitePermsToAndroidPerms(prompt.permissions)
        val finishAllow: (Boolean) -> Unit = { sysGranted ->
            if (sysGranted) {
                if (rememberDecision) {
                    viewModelScope.launch {
                        prompt.permissions.forEach { perm ->
                            repository.setSitePermission(prompt.host, perm, granted = true)
                        }
                    }
                }
                if (prompt.isGeolocation) {
                    prompt.geoCallback?.invoke(prompt.origin.orEmpty(), true, rememberDecision)
                } else {
                    prompt.webPermissionRequest?.let { req -> req.grant(req.resources) }
                }
            } else {
                if (prompt.isGeolocation) {
                    prompt.geoCallback?.invoke(prompt.origin.orEmpty(), false, false)
                } else {
                    prompt.webPermissionRequest?.deny()
                }
                _toastMessage.value = "System permission denied by user"
            }
        }

        val dispatcher = onRequestAndroidPermissions
        if (androidPerms.isNotEmpty() && dispatcher != null) {
            dispatcher(androidPerms, finishAllow)
        } else {
            finishAllow(true)
        }
    }

    fun setSitePermission(host: String, permission: String, granted: Boolean) {
        if (host.isBlank()) return
        viewModelScope.launch {
            repository.setSitePermission(host, permission, granted)
        }
    }

    fun revokeSitePermission(host: String, permission: String) {
        viewModelScope.launch {
            repository.revokeSitePermission(host, permission)
        }
    }

    fun clearAllSitePermissions() {
        viewModelScope.launch {
            repository.clearSitePermissionsSince(null)
            _toastMessage.value = "All remembered site permissions cleared"
        }
    }

    private fun mapSitePermsToAndroidPerms(sitePerms: List<String>): List<String> =
        sitePerms.mapNotNull { perm ->
            when (perm) {
                "CAMERA" -> Manifest.permission.CAMERA
                "MICROPHONE" -> Manifest.permission.RECORD_AUDIO
                "LOCATION" -> Manifest.permission.ACCESS_FINE_LOCATION
                else -> null
            }
        }.distinct()

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        val next = transform(settings.value)
        viewModelScope.launch { repository.updateSettings(next) }
    }

    fun validateCustomSearchTemplate(template: String): CustomSearchValidation =
        repository.searchEngineRepository.validateCustomTemplate(template)

    fun setBrowserEngine(engineType: BrowserEngineType) {
        updateSettings { it.copy(browserEngineType = engineType) }
        if (engineType == BrowserEngineType.GECKOVIEW) {
            val rt = geckoSessionPool.ensureRuntimeInitialized()
            if (rt != null) {
                _toastMessage.value = "Mozilla GeckoView engine active with WebExtensions"
            } else {
                _toastMessage.value = "GeckoView init warning: ${geckoSessionPool.runtimeInitError ?: "unavailable"}"
            }
        } else {
            geckoExtensionController.closeExtensionPopup()
            _toastMessage.value = "Switched to System WebView engine"
        }
    }

    // --- Phase 2 Ad Blocker actions ---

    fun updateAdBlockFiltersNow() {
        viewModelScope.launch {
            val res = adBlockManager.refreshAllFilterLists()
            res.onSuccess { count ->
                _toastMessage.value = "Updated filter lists ($count active rules)"
            }.onFailure { err ->
                _toastMessage.value = "Filter update failed: ${err.message ?: "Network error"}"
            }
        }
    }

    fun updateCustomAdBlockRules(rulesText: String) {
        updateSettings { it.copy(customAdBlockRules = rulesText) }
        viewModelScope.launch {
            adBlockManager.reloadCustomRules(rulesText)
            _toastMessage.value = "Custom ad-block rules applied"
        }
    }

    fun setSiteAdBlockEnabled(host: String, enabled: Boolean) {
        if (host.isBlank()) return
        viewModelScope.launch {
            repository.setSiteAdBlockEnabled(host, enabled)
            _toastMessage.value = if (enabled) "Ads blocked on $host" else "Ads allowed on $host"
            activeTab.value?.let { tab ->
                if (tab.url != BrowserConstants.HOME_URL) {
                    if (isGeckoActive) geckoSessionPool.reload(tab.id)
                    else webViewPool.findWebView(tab.id)?.reload()
                }
            }
        }
    }

    fun setSiteDarkModeOverride(host: String, mode: String) {
        if (host.isBlank()) return
        viewModelScope.launch {
            repository.setSiteDarkModeOverride(host, mode)
            _toastMessage.value = "Site theme set to $mode for $host"
            activeTab.value?.let { tab ->
                if (tab.url != BrowserConstants.HOME_URL) {
                    if (isGeckoActive) geckoSessionPool.reload(tab.id)
                    else webViewPool.findWebView(tab.id)?.reload()
                }
            }
        }
    }

    fun setSiteAllowInsecureContent(host: String, allow: Boolean) {
        if (host.isBlank()) return
        viewModelScope.launch {
            repository.setSiteAllowInsecureContent(host, allow)
            _toastMessage.value = if (allow) {
                "Mixed insecure content allowed for $host"
            } else {
                "Mixed insecure content blocked on $host"
            }
            activeTab.value?.let { tab ->
                if (tab.url != BrowserConstants.HOME_URL) {
                    if (isGeckoActive) geckoSessionPool.reload(tab.id)
                    else webViewPool.findWebView(tab.id)?.reload()
                }
            }
        }
    }

    // --- Phase 3 Extensions & Userscripts ---

    fun installUserscriptFromUrl(url: String) {
        viewModelScope.launch {
            val res = extensionManager.fetchUserscriptFromUrl(url)
            res.onSuccess { pending ->
                _pendingUserscriptInstall.value = pending
                _activeModal.value = BrowserModal.EXTENSIONS
            }.onFailure { err ->
                _toastMessage.value = "Userscript load failed: ${err.message ?: "Error"}"
            }
        }
    }

    fun installUserscriptFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = extensionManager.readUserscriptFromUri(uri)
            res.onSuccess { pending ->
                _pendingUserscriptInstall.value = pending
                _activeModal.value = BrowserModal.EXTENSIONS
            }.onFailure { err ->
                _toastMessage.value = "Userscript file error: ${err.message ?: "Error"}"
            }
        }
    }

    fun prepareUserscriptFromCode(code: String) {
        if (code.isBlank()) return
        runCatching {
            extensionManager.prepareUserscriptFromCode(code)
        }.onSuccess {
            _pendingUserscriptInstall.value = it
        }.onFailure { err ->
            _toastMessage.value = err.message ?: "Invalid userscript"
        }
    }

    fun confirmInstallUserscript() {
        val pending = _pendingUserscriptInstall.value ?: return
        viewModelScope.launch {
            val saved = extensionManager.installUserscript(pending)
            _pendingUserscriptInstall.value = null
            _toastMessage.value = "Installed userscript: ${saved.name}"
        }
    }

    fun dismissPendingUserscript() {
        _pendingUserscriptInstall.value = null
    }

    fun openEditUserscript(script: UserscriptEntity?) {
        _editingUserscript.value = script
    }

    fun saveEditedUserscript(script: UserscriptEntity, newSource: String) {
        viewModelScope.launch {
            val pending = extensionManager.prepareUserscriptFromCode(newSource)
            extensionManager.installUserscript(pending, existingId = script.id)
            _editingUserscript.value = null
            _toastMessage.value = "Saved changes to ${pending.metadata.name}"
        }
    }

    fun toggleUserscriptEnabled(script: UserscriptEntity, enabled: Boolean) {
        viewModelScope.launch { extensionManager.setUserscriptEnabled(script, enabled) }
    }

    fun deleteUserscript(id: String) {
        viewModelScope.launch {
            extensionManager.deleteUserscript(id)
            _toastMessage.value = "Userscript removed"
        }
    }

    fun checkForUserscriptUpdates() {
        viewModelScope.launch {
            val res = extensionManager.checkForUserscriptUpdates()
            res.onSuccess { candidates ->
                if (candidates.isEmpty()) {
                    _toastMessage.value = "All userscripts are up to date"
                } else {
                    _pendingUserscriptUpdates.value = candidates
                }
            }.onFailure {
                _toastMessage.value = "Userscript update check failed"
            }
        }
    }

    fun approveUserscriptUpdate(update: PendingUserscriptUpdate) {
        viewModelScope.launch {
            val saved = extensionManager.approveUserscriptUpdate(update)
            _pendingUserscriptUpdates.value =
                _pendingUserscriptUpdates.value.filterNot { it.existing.id == update.existing.id }
            _toastMessage.value = "Updated userscript: ${saved.name} v${saved.version}"
        }
    }

    fun dismissUserscriptUpdate(scriptId: String) {
        _pendingUserscriptUpdates.value =
            _pendingUserscriptUpdates.value.filterNot { it.existing.id == scriptId }
    }

    fun resolveUserscriptConnect(allow: Boolean) {
        val prompt = _pendingConnectPrompt.value ?: return
        _pendingConnectPrompt.value = null
        prompt.onDecision(allow)
    }

    fun searchFirefoxAddons(query: String) {
        viewModelScope.launch {
            _isSearchingAddons.value = true
            extensionManager.searchMozillaAddons(query)
                .onSuccess { list -> _amoAddons.value = list }
                .onFailure { _toastMessage.value = "Unable to search Mozilla Add-ons right now" }
            _isSearchingAddons.value = false
        }
    }

    fun requestInstallAddon(item: FirefoxAddonCatalogItem) {
        _pendingAddonInstall.value = item
    }

    fun confirmInstallAddon() {
        val pending = _pendingAddonInstall.value ?: return
        viewModelScope.launch {
            runCatching {
                extensionManager.installFirefoxAddon(pending)
            }.onSuccess {
                _pendingAddonInstall.value = null
                if (isGeckoActive && pending.downloadUrl.isNotBlank()) {
                    geckoExtensionController.installXpiFromUrl(pending.downloadUrl)
                } else {
                    _toastMessage.value = "Saved ${pending.name}. Switch to GeckoView to execute .xpi WebExtensions."
                }
            }.onFailure { err ->
                _pendingAddonInstall.value = null
                _toastMessage.value = err.message ?: "Blocked untrusted add-on source"
            }
        }
    }

    fun dismissPendingAddon() {
        _pendingAddonInstall.value = null
    }

    fun toggleAddonEnabled(addon: InstalledAddonEntity, enabled: Boolean) {
        viewModelScope.launch { extensionManager.setAddonEnabled(addon, enabled) }
    }

    fun uninstallAddon(id: String) {
        viewModelScope.launch {
            extensionManager.uninstallAddon(id)
            _toastMessage.value = "Add-on removed"
        }
    }

    // --- Real GeckoView Extension Panel & Popups ---

    fun openExtensionPanel() {
        _showZoomPopover.value = false
        if (settings.value.browserEngineType == BrowserEngineType.GECKOVIEW) {
            geckoSessionPool.ensureRuntimeInitialized()
            geckoExtensionController.refreshInstalledExtensions()
        }
        _showExtensionPanel.value = true
    }

    fun closeExtensionPanel() {
        _showExtensionPanel.value = false
    }

    fun openExtensionPopup(extensionId: String) {
        _showExtensionPanel.value = false
        geckoExtensionController.openExtensionPopup(extensionId)
    }

    fun openExtensionOptions(extensionId: String) {
        _showExtensionPanel.value = false
        geckoExtensionController.openExtensionOptions(extensionId)
    }

    fun closeActiveExtensionPopup() {
        geckoExtensionController.closeExtensionPopup()
    }

    fun toggleGeckoExtension(extensionId: String, enabled: Boolean) {
        geckoExtensionController.setExtensionEnabled(extensionId, enabled)
    }

    fun uninstallGeckoExtension(extensionId: String) {
        geckoExtensionController.uninstallExtension(extensionId)
    }

    fun installXpiPackageFromUri(uri: Uri, displayNameHint: String) {
        geckoSessionPool.ensureRuntimeInitialized()
        geckoExtensionController.installPackageFromUri(uri, displayNameHint)
    }

    fun installUnpackedExtensionDir(treeUri: Uri) {
        geckoSessionPool.ensureRuntimeInitialized()
        geckoExtensionController.installUnpackedDirectory(treeUri)
    }

    fun installXpiFromUrl(url: String) {
        geckoSessionPool.ensureRuntimeInitialized()
        geckoExtensionController.installXpiFromUrl(url)
    }

    fun restoreSampleExtensions() {
        geckoSessionPool.ensureRuntimeInitialized()
        geckoExtensionController.restoreBundledSampleExtensions()
    }

    fun clearExtensionErrors() {
        geckoExtensionController.clearErrors()
    }

    // --- Find in Page & Share ---

    fun openFindInPage() {
        val tab = activeTab.value ?: return
        if (tab.url == BrowserConstants.HOME_URL) {
            _toastMessage.value = "Open a webpage to use Find in Page"
            return
        }
        _findInPageState.value = _findInPageState.value.copy(isVisible = true)
    }

    fun closeFindInPage() {
        val tab = activeTab.value
        if (tab != null) {
            if (isGeckoActive) geckoSessionPool.clearFindInPage(tab.id)
            else webViewPool.findWebView(tab.id)?.clearMatches()
        }
        _findInPageState.value = FindInPageUiState()
    }

    fun updateFindQuery(query: String) {
        _findInPageState.value = _findInPageState.value.copy(query = query)
        val tab = activeTab.value ?: return
        if (isGeckoActive) {
            geckoSessionPool.findInPage(tab.id, query)
        } else {
            val wv = webViewPool.findWebView(tab.id)
            if (query.isBlank()) {
                wv?.clearMatches()
                _findInPageState.value = _findInPageState.value.copy(currentMatch = 0, totalMatches = 0)
            } else {
                wv?.findAllAsync(query)
            }
        }
    }

    fun findNextInPage(forward: Boolean) {
        val tab = activeTab.value ?: return
        if (_findInPageState.value.query.isBlank()) return
        if (isGeckoActive) {
            geckoSessionPool.findNext(tab.id, forward)
        } else {
            webViewPool.findWebView(tab.id)?.findNext(forward)
        }
    }

    fun shareCurrentPage(activity: Activity) {
        val tab = activeTab.value ?: return
        val shareUrl = tab.url.takeIf { it != BrowserConstants.HOME_URL && it.isNotBlank() } ?: run {
            _toastMessage.value = "Open a webpage to share it"
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tab.title.ifBlank { "Shared Page" })
            putExtra(Intent.EXTRA_TEXT, shareUrl)
        }
        runCatching {
            activity.startActivity(Intent.createChooser(intent, "Share webpage"))
        }
    }

    // --- Compliant Google Sign-In & OAuth 2.0 PKCE ---

    fun signInWithCredentialManager(activity: Activity) {
        viewModelScope.launch {
            val res = googleAuthManager.signInWithCredentialManager(activity)
            res.onSuccess { account ->
                _toastMessage.value = "Signed in as ${account.email}"
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "Google Sign-In failed"
            }
        }
    }

    fun launchOAuthPkce(activity: Activity, authTabLauncher: ActivityResultLauncher<Intent>?) {
        val res = googleAuthManager.launchOAuthWithAuthTabOrCustomTab(activity, authTabLauncher)
        res.onFailure { err ->
            _toastMessage.value = err.message ?: "OAuth 2.0 launch failed"
        }
    }

    fun handleOAuthRedirectUri(uri: Uri) {
        viewModelScope.launch {
            val res = googleAuthManager.handleOAuthRedirectUri(uri)
            res.onSuccess { account ->
                _toastMessage.value = "Signed in as ${account.email}"
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "OAuth redirect validation failed"
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            googleAuthManager.signOut()
            _toastMessage.value = "Signed out of Google account"
        }
    }

    fun saveGoogleClientIds(webClientId: String, androidClientId: String) {
        googleAuthManager.saveClientIdOverrides(webClientId, androidClientId)
        _toastMessage.value = "Saved Google OAuth Client IDs"
    }

    fun launchSiteGoogleSignInInCustomTab(activity: Activity, targetUrl: String) {
        _pendingGoogleOAuthInterception.value = null
        googleAuthManager.launchSiteGoogleSignInInCustomTab(activity, targetUrl)
            .onFailure { err ->
                _toastMessage.value = err.message ?: "Unable to open Chrome Custom Tab"
            }
    }

    fun switchInterceptedTabToGeckoView() {
        val prompt = _pendingGoogleOAuthInterception.value ?: return
        _pendingGoogleOAuthInterception.value = null
        setBrowserEngine(BrowserEngineType.GECKOVIEW)
        navigateToUrl(prompt.url)
    }

    fun dismissGoogleOAuthInterception() {
        _pendingGoogleOAuthInterception.value = null
    }

    // --- Phase 6 Theme & Window Controls ---

    fun cycleThemeMode() {
        val next = WindowControlsStateHelper.nextThemeMode(settings.value.themeMode)
        updateSettings { it.copy(themeMode = next) }
        _toastMessage.value = "Theme: ${next.label}"
    }

    fun setThemeMode(mode: AppThemeMode) = updateSettings { it.copy(themeMode = mode) }

    fun setWebsiteDarkMode(mode: WebsiteDarkMode) = updateSettings { it.copy(websiteDarkMode = mode) }

    fun toggleFullscreen() {
        _windowControls.value = windowHelper.toggleFullscreen(_windowControls.value)
    }

    fun exitFullscreen() {
        _windowControls.value = windowHelper.exitFullscreen(_windowControls.value)
    }

    fun setShowExitFullscreenChip(show: Boolean) {
        _windowControls.value = _windowControls.value.copy(showExitFullscreenChip = show)
    }

    fun toggleCompactLayout() {
        val updated = windowHelper.toggleCompactLayout(_windowControls.value)
        _windowControls.value = updated
        updateSettings { it.copy(isCompactWindowLayout = updated.isCompactLayout) }
        _isWindowMaximized.value = !updated.isCompactLayout
    }

    fun onSystemWindowMetricsChanged(widthDp: Int, inPip: Boolean) {
        _windowControls.value = windowHelper.onSystemWindowWidthChanged(
            current = _windowControls.value,
            widthDp = widthDp,
            inPictureInPicture = inPip
        )
    }

    fun requestFocusAddressBar() {
        _addressFocusTick.value += 1
    }

    fun openModal(modal: BrowserModal) {
        _showSuggestions.value = false
        _showZoomPopover.value = false
        _showExtensionPanel.value = false
        _activeModal.value = modal
        if (modal == BrowserModal.PROJECT_STUDIO && _studioState.value.fileIndex.isEmpty()) {
            previewProjectFiles(openPanel = false)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun onTrimMemory() {
        webViewPool.trimMemory()
        geckoSessionPool.trimMemory()
    }

    fun warmUpWebView() {
        webViewPool.warmUpWebViewAsync()
    }

    fun dismissUnresponsiveWarning(tabId: String) {
        tabManager.updateTab(tabId) {
            RendererRecoveryStateHelper.onRendererResponsiveChanged(it, false)
        }
    }

    fun reloadRecoveredTab(tabId: String) {
        val target = tabs.value.firstOrNull { it.id == tabId } ?: return
        if (isGeckoActive) {
            geckoSessionPool.destroyTab(tabId)
        } else {
            webViewPool.evictTabForRecovery(tabId)
        }
        if (target.url == BrowserConstants.HOME_URL || target.url.isBlank()) {
            tabManager.updateTab(tabId) {
                RendererRecoveryStateHelper.onPageFinishedSuccessfully(it)
            }
            return
        }
        tabManager.updateTab(tabId) {
            RendererRecoveryStateHelper.clearForManualReload(it)
        }
        if (!isGeckoActive) {
            webViewPool.findWebView(tabId)?.loadUrl(target.url)
        }
    }

    fun enableCompatibilityRenderingAndReload(tabId: String?) {
        val next = settings.value.copy(webViewSoftwareRendering = true)
        viewModelScope.launch {
            repository.updateSettings(next)
            _toastMessage.value = getApplication<Application>().getString(R.string.settings_webview_compat_title) + " enabled"
            if (tabId != null) {
                reloadRecoveredTab(tabId)
            }
        }
    }

    // --- App Lock & Incognito Lock ---

    fun unlockAppWithBiometric() {
        val dispatcher = onRequestBiometricUnlock ?: run {
            _isAppLocked.value = false
            return
        }
        dispatcher(
            "Unlock AKASH Desktop Browser",
            "Authenticate with biometric or device screen lock"
        ) { success ->
            if (success) {
                _isAppLocked.value = false
                _requiresIncognitoUnlock.value = false
            }
        }
    }

    fun unlockIncognitoWithBiometric() {
        val dispatcher = onRequestBiometricUnlock ?: run {
            _requiresIncognitoUnlock.value = false
            return
        }
        dispatcher(
            "Unlock Incognito Tabs",
            "Authenticate to view private Incognito tabs"
        ) { success ->
            if (success) {
                _requiresIncognitoUnlock.value = false
            } else {
                // Switch back to first standard tab if user cancels incognito unlock
                val normalTab = tabs.value.firstOrNull { !it.isIncognito }
                if (normalTab != null) {
                    selectTab(normalTab.id)
                    _requiresIncognitoUnlock.value = false
                }
            }
        }
    }

    fun onActivityPaused() {
        isActivityForeground = false
        lastBackgroundedAtMs = System.currentTimeMillis()
        webViewPool.onPause()
    }

    fun onActivityResumed() {
        isActivityForeground = true
        webViewPool.onResume()

        val curSettings = settings.value
        if (lastBackgroundedAtMs > 0L) {
            val elapsedMs = System.currentTimeMillis() - lastBackgroundedAtMs
            if (curSettings.appLockEnabled && elapsedMs >= curSettings.appLockTimeoutSeconds * 1000L) {
                _isAppLocked.value = true
            } else if (curSettings.incognitoLockEnabled && activeTab.value?.isIncognito == true) {
                _requiresIncognitoUnlock.value = true
            }
        }

        val current = activeTab.value
        if (current != null &&
            current.pendingRendererRecovery &&
            current.consecutiveRendererCrashes < RendererRecoveryStateHelper.MAX_CONSECUTIVE_AUTO_CRASHES
        ) {
            reloadRecoveredTab(current.id)
        }
    }

    // --- Project Studio Actions ---

    fun openProjectStudio(panel: StudioPanel = StudioPanel.OVERVIEW) {
        _showSuggestions.value = false
        _activeModal.value = BrowserModal.PROJECT_STUDIO
        _studioState.value = _studioState.value.copy(activePanel = panel)
        if (_studioState.value.fileIndex.isEmpty()) {
            previewProjectFiles(openPanel = false)
        }
    }

    fun setStudioPanel(panel: StudioPanel) {
        _studioState.value = _studioState.value.copy(activePanel = panel)
    }

    fun previewProjectFiles(openPanel: Boolean = true) {
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(
                isBusy = true,
                activePanel = if (openPanel) StudioPanel.PREVIEW else _studioState.value.activePanel
            )
            appendStudioLog(BuildLogLevel.INFO, "Indexing Android Studio project files inside bundled ZIP...")
            val result = projectExportRepository.loadProjectFileIndex()
            result.onSuccess { entries ->
                val defaultFile = entries.firstOrNull { it.path == "app/build.gradle.kts" }
                    ?: entries.firstOrNull { it.path == ".github/workflows/android-build.yml" }
                    ?: entries.firstOrNull()
                val content = defaultFile?.let {
                    projectExportRepository.readProjectFileContent(it.path).getOrNull()
                }
                _studioState.value = _studioState.value.copy(
                    isBusy = false,
                    fileIndex = entries,
                    selectedFilePath = defaultFile?.path,
                    selectedFileContent = content
                )
                appendStudioLog(BuildLogLevel.SUCCESS, "Indexed ${entries.size} source, Gradle, wrapper, and resource files.")
            }.onFailure { err ->
                _studioState.value = _studioState.value.copy(isBusy = false)
                appendStudioLog(BuildLogLevel.ERROR, "Failed to preview project files: ${err.message}")
                _toastMessage.value = "Project preview failed: ${err.message}"
            }
        }
    }

    fun selectPreviewFile(path: String) {
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isBusy = true, selectedFilePath = path)
            val content = projectExportRepository.readProjectFileContent(path)
                .getOrElse { "Unable to load $path: ${it.message}" }
            _studioState.value = _studioState.value.copy(
                isBusy = false,
                selectedFileContent = content
            )
        }
    }

    fun validateProjectArchive() {
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(
                isBusy = true,
                activePanel = StudioPanel.VALIDATION
            )
            appendStudioLog(BuildLogLevel.INFO, "Running project structure, manifest, Gradle, and ZIP integrity validation...")
            val report = projectExportRepository.validateProject(_studioState.value.lastZipExportMessage)
            _studioState.value = _studioState.value.copy(
                isBusy = false,
                validationReport = report
            )
            if (report.errors.isEmpty()) {
                appendStudioLog(
                    BuildLogLevel.SUCCESS,
                    "Validation passed: ${report.totalFiles} files verified, ZIP=${report.zipAssetBytes} bytes, 0 leaked build caches."
                )
            } else {
                appendStudioLog(
                    BuildLogLevel.WARN,
                    "Validation reported ${report.errors.size} issue(s): ${report.errors.joinToString("; ")}"
                )
            }
        }
    }

    fun handleZipSavedToUri(uri: Uri) {
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isBusy = true)
            appendStudioLog(BuildLogLevel.INFO, "Exporting ${ProjectExportRepository.EXPORT_ZIP_FILE_NAME} to selected folder...")
            val exportRes = projectExportRepository.exportZipToUri(uri)
            exportRes.onSuccess { bytes ->
                val msg = "Exported ${ProjectExportRepository.EXPORT_ZIP_FILE_NAME} ($bytes bytes)"
                appendStudioLog(BuildLogLevel.SUCCESS, msg)
                val refreshed = projectExportRepository.validateProject(msg)
                _studioState.value = _studioState.value.copy(
                    isBusy = false,
                    lastZipExportMessage = msg,
                    validationReport = refreshed
                )
                _toastMessage.value = msg
            }.onFailure { err ->
                val msg = "ZIP export failed: ${err.message ?: "unknown error"}"
                appendStudioLog(BuildLogLevel.ERROR, msg)
                _studioState.value = _studioState.value.copy(isBusy = false, lastZipExportMessage = msg)
                _toastMessage.value = msg
            }
        }
    }

    fun prepareShareableZip(onReady: (File) -> Unit) {
        viewModelScope.launch {
            _studioState.value = _studioState.value.copy(isBusy = true)
            appendStudioLog(BuildLogLevel.INFO, "Preparing verified ZIP export for sharing...")
            val res = projectExportRepository.exportZipToShareableCache()
            res.onSuccess { file ->
                val msg = "Shareable ZIP ready (${file.length()} bytes): ${file.name}"
                appendStudioLog(BuildLogLevel.SUCCESS, msg)
                _studioState.value = _studioState.value.copy(
                    isBusy = false,
                    shareableZipFile = file,
                    lastZipExportMessage = msg
                )
                onReady(file)
            }.onFailure { err ->
                val msg = "ZIP export preparation failed: ${err.message}"
                appendStudioLog(BuildLogLevel.ERROR, msg)
                _studioState.value = _studioState.value.copy(isBusy = false)
                _toastMessage.value = msg
            }
        }
    }

    fun runApkBuildAction(isRelease: Boolean) {
        viewModelScope.launch {
            val label = if (isRelease) "Release APK" else "Debug APK"
            _studioState.value = _studioState.value.copy(
                isBusy = true,
                activePanel = StudioPanel.APK_GUIDE
            )
            appendStudioLog(BuildLogLevel.INFO, "Starting $label pre-flight validation and environment check...")
            val res = projectExportRepository.runApkBuildCheck(isRelease)
            _studioState.value = _studioState.value.copy(
                isBusy = false,
                apkResult = res
            )
            appendStudioLog(
                level = if (res.apkAvailableOnDevice) BuildLogLevel.SUCCESS else BuildLogLevel.WARN,
                message = res.summary
            )
            _toastMessage.value = if (res.apkAvailableOnDevice) {
                "$label ready"
            } else {
                "Android SDK compiler unavailable on-device — use exported ZIP + GitHub Actions"
            }
        }
    }

    fun checkApkDownloadAction(onOpenApk: (File) -> Unit) {
        viewModelScope.launch {
            val existing = projectExportRepository.findCompiledApkOnDevice()
            if (existing != null) {
                appendStudioLog(BuildLogLevel.SUCCESS, "Opening APK artifact: ${existing.absolutePath}")
                onOpenApk(existing)
            } else {
                appendStudioLog(
                    BuildLogLevel.WARN,
                    "Download APK requested: no compiled APK found in app storage (on-device compilation is unavailable in Android OS sandbox). Showing cloud build instructions."
                )
                val res = projectExportRepository.runApkBuildCheck(isRelease = false)
                _studioState.value = _studioState.value.copy(
                    activePanel = StudioPanel.APK_GUIDE,
                    apkResult = res
                )
                _toastMessage.value = "No on-device APK generated; export ZIP and run GitHub Actions to download APK"
            }
        }
    }

    private fun appendStudioLog(level: BuildLogLevel, message: String) {
        val entry = BuildLogEntry(
            timestamp = projectExportRepository.currentLogTimestamp(),
            level = level,
            message = message
        )
        _studioState.value = _studioState.value.copy(
            logs = (_studioState.value.logs + entry).takeLast(120)
        )
    }

    private fun syncAddressToActiveTab() {
        val current = activeTab.value
        _addressInput.value = when {
            current == null || current.url == BrowserConstants.HOME_URL -> ""
            else -> current.url
        }
    }

    private suspend fun persistSession() {
        repository.saveTabSession(tabs.value, activeTabId.value)
    }

    override fun onCleared() {
        webViewPool.destroyAll()
        geckoExtensionController.shutdown()
        geckoSessionPool.destroyAll()
        super.onCleared()
    }
}
