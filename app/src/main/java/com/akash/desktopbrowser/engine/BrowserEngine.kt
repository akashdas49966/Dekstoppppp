package com.akash.desktopbrowser.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.URLUtil
import android.webkit.WebView
import com.akash.desktopbrowser.extension.ExtensionManager
import com.akash.desktopbrowser.extension.GeckoExtensionController
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.model.WebsiteDarkMode
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.security.UrlNavigationPolicy
import com.example.BuildConfig
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.util.concurrent.ConcurrentHashMap

/**
 * Engine-agnostic browser engine contract allowing System WebView and Mozilla GeckoView
 * implementations to share navigation, JS/bridge execution, zoom, desktop UA switching, and Find-in-Page.
 */
interface BrowserEngine {
    val engineType: BrowserEngineType
    val supportsFullWebExtensions: Boolean

    fun loadUrl(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stopLoading()
    fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)? = null)
    fun setDesktopMode(enabled: Boolean)
    fun setZoomPercent(zoomPercent: Int)
    fun findInPage(query: String)
    fun findNext(forward: Boolean)
    fun clearFindInPage()
    fun destroy()
}

/**
 * System WebView implementation + androidx.webkit.
 */
class WebViewBrowserEngine(
    private val context: Context,
    private val webView: WebView,
    private val settings: BrowserSettings,
    private val tab: BrowserTab,
    private val onApplySettings: (WebView, BrowserTab, BrowserSettings) -> Unit
) : BrowserEngine {

    override val engineType: BrowserEngineType = BrowserEngineType.WEBVIEW
    override val supportsFullWebExtensions: Boolean = false

    override fun loadUrl(url: String) {
        webView.loadUrl(url)
    }

    override fun goBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    override fun goForward() {
        if (webView.canGoForward()) webView.goForward()
    }

    override fun reload() {
        webView.reload()
    }

    override fun stopLoading() {
        webView.stopLoading()
    }

    override fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)?) {
        webView.evaluateJavascript(script) { value -> onResult?.invoke(value) }
    }

    override fun setDesktopMode(enabled: Boolean) {
        val updated = tab.copy(isDesktopMode = enabled)
        onApplySettings(webView, updated, settings)
    }

    override fun setZoomPercent(zoomPercent: Int) {
        val updated = tab.copy(
            zoomPercent = zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT)
        )
        onApplySettings(webView, updated, settings)
    }

    override fun findInPage(query: String) {
        webView.findAllAsync(query)
    }

    override fun findNext(forward: Boolean) {
        webView.findNext(forward)
    }

    override fun clearFindInPage() {
        webView.clearMatches()
    }

    override fun destroy() {
        webView.stopLoading()
        webView.destroy()
    }
}

/**
 * Real Mozilla GeckoView engine adapter for individual tabs.
 */
class GeckoViewBrowserEngine(
    private val pool: GeckoTabSessionPool,
    private val tabId: String
) : BrowserEngine {

    override val engineType: BrowserEngineType = BrowserEngineType.GECKOVIEW
    override val supportsFullWebExtensions: Boolean = true

    override fun loadUrl(url: String) {
        pool.loadTabUrl(tabId, url)
    }

    override fun goBack() {
        pool.goBack(tabId)
    }

    override fun goForward() {
        pool.goForward(tabId)
    }

    override fun reload() {
        pool.reload(tabId)
    }

    override fun stopLoading() {
        pool.stopLoading(tabId)
    }

    override fun evaluateJavascript(script: String, onResult: ((String?) -> Unit)?) {
        // Arbitrary arbitrary eval is intentionally routed through WebExtension content scripts.
        onResult?.invoke(null)
    }

    override fun setDesktopMode(enabled: Boolean) {
        pool.setDesktopMode(tabId, enabled)
    }

    override fun setZoomPercent(zoomPercent: Int) {
        pool.applyZoom(tabId, zoomPercent)
    }

    override fun findInPage(query: String) {
        pool.findInPage(tabId, query)
    }

    override fun findNext(forward: Boolean) {
        pool.findNext(tabId, forward)
    }

    override fun clearFindInPage() {
        pool.clearFindInPage(tabId)
    }

    override fun destroy() {
        pool.destroyTab(tabId)
    }
}

/**
 * Manages a singleton GeckoRuntime and an LRU-bounded pool of GeckoSessions (max 4 live sessions
 * for memory efficiency on 6GB Android devices like Samsung Galaxy M21).
 */
class GeckoTabSessionPool(
    private val context: Context,
    private val extensionManager: ExtensionManager,
    val extensionController: GeckoExtensionController,
    private val callbacks: WebEngineCallbacks
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val maxLiveSessions = 4

    private val liveSessions = LinkedHashMap<String, GeckoSession>(8, 0.75f, true)
    private val liveViews = LinkedHashMap<String, GeckoView>(8, 0.75f, true)
    private val sessionToTabId = ConcurrentHashMap<GeckoSession, String>()
    private val zoomBridgePorts = ConcurrentHashMap<GeckoSession, WebExtension.Port>()
    private val tabMeta = ConcurrentHashMap<String, BrowserTab>()
    private val currentUrls = ConcurrentHashMap<String, String>()
    private val pendingHttpsUpgrades = ConcurrentHashMap<String, Pair<String, String>>()
    private val sessionAllowedHttpHosts = ConcurrentHashMap.newKeySet<String>()
    private val lastFindQueryByTab = ConcurrentHashMap<String, String>()

    @Volatile
    private var currentSettings = BrowserSettings()

    @Volatile
    private var isAppDarkEffective = false

    @Volatile
    private var siteDarkOverrides: Map<String, String> = emptyMap()

    @Volatile
    private var runtime: GeckoRuntime? = null

    @Volatile
    var runtimeInitError: String? = null
        private set

    init {
        extensionController.onBridgeMessagePort = { session, port ->
            if (session != null) {
                zoomBridgePorts[session] = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onDisconnect(p: WebExtension.Port) {
                        zoomBridgePorts.remove(session, p)
                    }
                })
                val tabId = sessionToTabId[session]
                val tab = tabId?.let { tabMeta[it] }
                val zoom = tab?.zoomPercent ?: currentSettings.defaultZoomPercent
                val host = tabId?.let { SecurityUtils.extractHost(currentUrls[it].orEmpty()) }.orEmpty()
                sendZoomBridgeMessage(port, zoom, resolveEffectiveDarkening(host))
            }
        }
    }

    @Synchronized
    fun ensureRuntimeInitialized(): GeckoRuntime? {
        runtime?.let { return it }
        return try {
            val rtSettings = GeckoRuntimeSettings.Builder()
                .extensionsProcessEnabled(true)
                .extensionsWebAPIEnabled(true)
                .doubleTapZoomingEnabled(true)
                .forceUserScalableEnabled(true)
                .lowMemoryDetection(true)
                .globalPrivacyControlEnabled(currentSettings.sendDntAndGpcHeaders)
                .consoleOutput(BuildConfig.DEBUG)
                .preferredColorScheme(
                    if (isAppDarkEffective) GeckoRuntimeSettings.COLOR_SCHEME_DARK
                    else GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
                )
                .build()
            val created = GeckoRuntime.create(context.applicationContext, rtSettings)
            runtime = created
            runtimeInitError = null
            extensionController.initWithRuntime(created)
            created
        } catch (t: Throwable) {
            runtimeInitError = t.message ?: t::class.java.simpleName
            null
        }
    }

    fun updateGlobalSettings(
        settings: BrowserSettings,
        appDarkEffective: Boolean,
        siteDarkMap: Map<String, String>
    ) {
        currentSettings = settings
        isAppDarkEffective = appDarkEffective
        siteDarkOverrides = siteDarkMap

        runtime?.settings?.let { rtSettings ->
            rtSettings.setGlobalPrivacyControl(settings.sendDntAndGpcHeaders)
            rtSettings.preferredColorScheme = if (appDarkEffective) {
                GeckoRuntimeSettings.COLOR_SCHEME_DARK
            } else {
                GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            }
        }

        liveSessions.forEach { (tabId, session) ->
            tabMeta[tabId]?.let { tab ->
                applySessionSettings(session, tab, settings)
                val host = SecurityUtils.extractHost(currentUrls[tabId].orEmpty())
                zoomBridgePorts[session]?.let { port ->
                    sendZoomBridgeMessage(port, tab.zoomPercent, resolveEffectiveDarkening(host))
                }
            }
        }
    }

    fun getOrCreateGeckoView(tab: BrowserTab, settings: BrowserSettings): GeckoView? {
        currentSettings = settings
        tabMeta[tab.id] = tab
        val rt = ensureRuntimeInitialized() ?: return null

        val session = getOrCreateSession(tab, settings, rt)
        extensionController.setActiveSession(session)

        val view = liveViews[tab.id] ?: GeckoView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
        }.also {
            liveViews[tab.id] = it
        }

        if (view.session !== session) {
            view.setSession(session)
        }
        return view
    }

    fun getOrCreateSession(
        tab: BrowserTab,
        settings: BrowserSettings = currentSettings,
        rt: GeckoRuntime? = ensureRuntimeInitialized()
    ): GeckoSession {
        tabMeta[tab.id] = tab
        liveSessions[tab.id]?.let { existing ->
            applySessionSettings(existing, tab, settings)
            return existing
        }
        evictOldestIfNeeded(protectTabId = tab.id)

        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.isIncognito)
            .useTrackingProtection(settings.adBlockEnabled)
            .allowJavascript(settings.javaScriptEnabled)
            .userAgentMode(
                if (tab.isDesktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (tab.isDesktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .build()

        val session = GeckoSession(sessionSettings)
        sessionToTabId[session] = tab.id
        liveSessions[tab.id] = session

        attachDelegates(session, tab.id)
        if (rt != null) {
            session.open(rt)
            extensionController.attachSessionActionDelegate(session)
        }
        if (tab.url != BrowserConstants.HOME_URL && tab.url.isNotBlank()) {
            loadTabUrl(tab.id, tab.url)
        }
        return session
    }

    fun findSession(tabId: String): GeckoSession? = liveSessions[tabId]

    fun setTabActive(tabId: String) {
        val session = liveSessions[tabId] ?: return
        extensionController.setActiveSession(session)
    }

    fun loadTabUrl(tabId: String, rawUrl: String) {
        val session = liveSessions[tabId] ?: return
        val policy = SecurityUtils.evaluateNavigationUrl(
            rawUrl = rawUrl,
            httpsOnlyModeEnabled = currentSettings.httpsOnlyModeEnabled,
            sessionAllowedHttpHosts = sessionAllowedHttpHosts,
            isAppAssetHost = true
        )
        when (policy) {
            is UrlNavigationPolicy.Block -> {
                callbacks.onNavigationBlocked(tabId, policy.reason)
            }
            is UrlNavigationPolicy.ConfirmExternalScheme -> {
                callbacks.onConfirmExternalScheme(tabId, policy.scheme, policy.url)
            }
            is UrlNavigationPolicy.AllowWeb -> {
                val targetUrl = policy.normalizedUrl
                if (policy.wasUpgradedToHttps) {
                    pendingHttpsUpgrades[tabId] = targetUrl to rawUrl
                } else {
                    pendingHttpsUpgrades.remove(tabId)
                }
                currentUrls[tabId] = targetUrl
                session.loadUri(targetUrl)
            }
        }
    }

    fun allowHttpFallbackForSessionAndLoad(tabId: String, originalHttpUrl: String) {
        val host = SecurityUtils.extractHost(originalHttpUrl)
        if (host.isNotEmpty()) {
            sessionAllowedHttpHosts.add(host)
        }
        pendingHttpsUpgrades.remove(tabId)
        liveSessions[tabId]?.let { loadTabUrl(tabId, originalHttpUrl) }
    }

    fun goBack(tabId: String) {
        liveSessions[tabId]?.goBack()
    }

    fun goForward(tabId: String) {
        liveSessions[tabId]?.goForward()
    }

    fun reload(tabId: String) {
        liveSessions[tabId]?.reload()
    }

    fun stopLoading(tabId: String) {
        liveSessions[tabId]?.stop()
    }

    fun setDesktopMode(tabId: String, enabled: Boolean) {
        val session = liveSessions[tabId] ?: return
        val tab = tabMeta[tabId]?.copy(isDesktopMode = enabled) ?: return
        tabMeta[tabId] = tab
        applySessionSettings(session, tab, currentSettings)
        session.reload()
    }

    fun applyZoom(tabId: String, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT)
        tabMeta[tabId] = tabMeta[tabId]?.copy(zoomPercent = clamped) ?: return
        val session = liveSessions[tabId] ?: return
        val host = SecurityUtils.extractHost(currentUrls[tabId].orEmpty())
        zoomBridgePorts[session]?.let { port ->
            sendZoomBridgeMessage(port, clamped, resolveEffectiveDarkening(host))
        }
    }

    fun findInPage(tabId: String, query: String) {
        val session = liveSessions[tabId] ?: return
        if (query.isBlank()) {
            clearFindInPage(tabId)
            return
        }
        lastFindQueryByTab[tabId] = query
        session.finder.find(query, 0).accept(
            { res ->
                mainHandler.post {
                    callbacks.onFindInPageResult(tabId, res?.current ?: 0, res?.total ?: 0)
                }
            },
            { _ -> }
        )
    }

    fun findNext(tabId: String, forward: Boolean) {
        val session = liveSessions[tabId] ?: return
        val flags = if (forward) 0 else GeckoSession.FINDER_FIND_BACKWARDS
        val query = lastFindQueryByTab[tabId]
        session.finder.find(query, flags).accept(
            { res ->
                mainHandler.post {
                    callbacks.onFindInPageResult(tabId, res?.current ?: 0, res?.total ?: 0)
                }
            },
            { _ -> }
        )
    }

    fun clearFindInPage(tabId: String) {
        lastFindQueryByTab.remove(tabId)
        liveSessions[tabId]?.finder?.clear()
        callbacks.onFindInPageResult(tabId, 0, 0)
    }

    fun trimMemory() {
        val keys = liveSessions.keys.toList()
        if (keys.size <= 1) return
        keys.dropLast(1).forEach { key ->
            evictSessionOnly(key)
        }
    }

    fun destroyTab(tabId: String) {
        evictSessionOnly(tabId)
        tabMeta.remove(tabId)
        currentUrls.remove(tabId)
        pendingHttpsUpgrades.remove(tabId)
        lastFindQueryByTab.remove(tabId)
    }

    fun clearBrowsingData(clearCookies: Boolean, clearCache: Boolean, clearSiteData: Boolean) {
        val storage = runtime?.storageController ?: return
        var flags = 0L
        if (clearCookies) flags = flags or StorageController.ClearFlags.COOKIES
        if (clearCache) flags = flags or StorageController.ClearFlags.ALL_CACHES
        if (clearSiteData) flags = flags or StorageController.ClearFlags.SITE_DATA
        if (flags != 0L) {
            runCatching { storage.clearData(flags) }
        }
    }

    fun destroyAll() {
        liveViews.values.forEach { view ->
            runCatching { view.releaseSession() }
            (view.parent as? ViewGroup)?.removeView(view)
        }
        liveViews.clear()
        liveSessions.values.forEach { session ->
            zoomBridgePorts.remove(session)
            sessionToTabId.remove(session)
            runCatching { session.close() }
        }
        liveSessions.clear()
        tabMeta.clear()
        currentUrls.clear()
        pendingHttpsUpgrades.clear()
        lastFindQueryByTab.clear()
    }

    private fun applySessionSettings(session: GeckoSession, tab: BrowserTab, settings: BrowserSettings) {
        session.settings.allowJavascript = settings.javaScriptEnabled
        session.settings.useTrackingProtection = settings.adBlockEnabled
        session.settings.userAgentMode = if (tab.isDesktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        session.settings.viewportMode = if (tab.isDesktopMode) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
    }

    private fun sendZoomBridgeMessage(port: WebExtension.Port, zoomPercent: Int, darkProtect: Boolean) {
        runCatching {
            port.postMessage(
                JSONObject().apply {
                    put("type", "setZoom")
                    put("zoomPercent", zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT))
                }
            )
            port.postMessage(
                JSONObject().apply {
                    put("type", "setDarkProtect")
                    put("enabled", darkProtect)
                }
            )
        }
    }

    private fun resolveEffectiveDarkening(tabHost: String): Boolean {
        val cleanHost = tabHost.lowercase()
        val siteOverride = if (cleanHost.isNotEmpty()) siteDarkOverrides[cleanHost] else null
        return when (siteOverride) {
            "DARK" -> true
            "LIGHT" -> false
            else -> when (currentSettings.websiteDarkMode) {
                WebsiteDarkMode.ON -> true
                WebsiteDarkMode.OFF -> false
                WebsiteDarkMode.AUTO -> isAppDarkEffective
            }
        }
    }

    private fun evictOldestIfNeeded(protectTabId: String) {
        if (liveSessions.size < maxLiveSessions) return
        val candidate = liveSessions.keys.firstOrNull { it != protectTabId } ?: return
        evictSessionOnly(candidate)
    }

    private fun evictSessionOnly(tabId: String) {
        liveViews.remove(tabId)?.let { view ->
            runCatching { view.releaseSession() }
            (view.parent as? ViewGroup)?.removeView(view)
        }
        liveSessions.remove(tabId)?.let { session ->
            zoomBridgePorts.remove(session)
            sessionToTabId.remove(session)
            runCatching { session.close() }
        }
    }

    private fun attachDelegates(session: GeckoSession, tabId: String) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val safeUrl = url.orEmpty()
                if (safeUrl.isNotBlank() && !safeUrl.startsWith("moz-extension://")) {
                    currentUrls[tabId] = safeUrl
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                mainHandler.post {
                    val tab = tabMeta[tabId] ?: return@post
                    val updated = tab.copy(canGoBack = canGoBack)
                    tabMeta[tabId] = updated
                    callbacks.onNavStateChanged(tabId, canGoBack, updated.canGoForward)
                }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                mainHandler.post {
                    val tab = tabMeta[tabId] ?: return@post
                    val updated = tab.copy(canGoForward = canGoForward)
                    tabMeta[tabId] = updated
                    callbacks.onNavStateChanged(tabId, updated.canGoBack, canGoForward)
                }
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                if (uri.startsWith("moz-extension://") || uri.startsWith("about:")) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                if (SecurityUtils.isHttpOrHttpsUrl(uri) && extensionManager.isUserscriptUrl(uri)) {
                    mainHandler.post { callbacks.onUserscriptUrlDetected(uri) }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                val policy = SecurityUtils.evaluateNavigationUrl(
                    rawUrl = uri,
                    httpsOnlyModeEnabled = currentSettings.httpsOnlyModeEnabled,
                    sessionAllowedHttpHosts = sessionAllowedHttpHosts,
                    isAppAssetHost = true
                )
                return when (policy) {
                    is UrlNavigationPolicy.Block -> {
                        mainHandler.post { callbacks.onNavigationBlocked(tabId, policy.reason) }
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    is UrlNavigationPolicy.ConfirmExternalScheme -> {
                        mainHandler.post {
                            callbacks.onConfirmExternalScheme(tabId, policy.scheme, policy.url)
                        }
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    is UrlNavigationPolicy.AllowWeb -> {
                        if (policy.wasUpgradedToHttps) {
                            pendingHttpsUpgrades[tabId] = policy.normalizedUrl to uri
                            mainHandler.post { session.loadUri(policy.normalizedUrl) }
                            GeckoResult.fromValue(AllowOrDeny.DENY)
                        } else {
                            GeckoResult.fromValue(AllowOrDeny.ALLOW)
                        }
                    }
                }
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val isIncognito = tabMeta[tabId]?.isIncognito ?: false
                mainHandler.post { callbacks.onOpenNewTab(uri, isIncognito) }
                return GeckoResult.fromValue(null)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                val failedUrl = uri.orEmpty()
                mainHandler.post {
                    val upgraded = pendingHttpsUpgrades.remove(tabId)
                    if (upgraded != null && SecurityUtils.extractHost(upgraded.first) == SecurityUtils.extractHost(failedUrl)) {
                        callbacks.onHttpsUpgradeFailed(tabId, upgraded.first, upgraded.second)
                        return@post
                    }
                    when (error.category) {
                        WebRequestError.ERROR_CATEGORY_SAFEBROWSING -> {
                            callbacks.onSafeBrowsingHit(tabId, failedUrl, "Safe Browsing Threat (${error.code})")
                        }
                        WebRequestError.ERROR_CATEGORY_SECURITY -> {
                            callbacks.onSslError(
                                tabId,
                                "Secure connection failed (code ${error.code}).",
                                failedUrl
                            )
                        }
                        else -> {
                            callbacks.onNetworkError(tabId, "Unable to load page (${error.message ?: "error ${error.code}"})")
                        }
                    }
                }
                return null
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                currentUrls[tabId] = url
                mainHandler.post { callbacks.onPageStarted(tabId, url) }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                mainHandler.post { callbacks.onProgressChanged(tabId, progress) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                mainHandler.post {
                    val url = currentUrls[tabId] ?: tabMeta[tabId]?.url.orEmpty()
                    val title = tabMeta[tabId]?.title?.takeIf { it.isNotBlank() } ?: url
                    val zoom = tabMeta[tabId]?.zoomPercent ?: BrowserConstants.DEFAULT_ZOOM_PERCENT
                    val host = SecurityUtils.extractHost(url)
                    zoomBridgePorts[session]?.let { port ->
                        sendZoomBridgeMessage(port, zoom, resolveEffectiveDarkening(host))
                    }
                    if (success) {
                        pendingHttpsUpgrades.remove(tabId)
                        callbacks.onPageFinished(tabId, url, title)
                    } else {
                        callbacks.onProgressChanged(tabId, 100)
                    }
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    mainHandler.post {
                        tabMeta[tabId]?.let { tabMeta[tabId] = it.copy(title = title) }
                        callbacks.onTitleChanged(tabId, title)
                    }
                }
            }

            override fun onCrash(session: GeckoSession) {
                mainHandler.post {
                    evictSessionOnly(tabId)
                    callbacks.onRendererTerminated(tabId, didCrash = true)
                }
            }

            override fun onKill(session: GeckoSession) {
                mainHandler.post {
                    evictSessionOnly(tabId)
                    callbacks.onRendererTerminated(tabId, didCrash = false)
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val url = response.uri
                if (!SecurityUtils.isHttpOrHttpsUrl(url)) return
                val mime = response.headers["Content-Type"] ?: "application/octet-stream"
                val disp = response.headers["Content-Disposition"]
                val len = response.headers["Content-Length"]?.toLongOrNull() ?: -1L
                val fileName = SecurityUtils.sanitizeFileName(URLUtil.guessFileName(url, disp, mime))
                val isIncognito = tabMeta[tabId]?.isIncognito ?: false
                val host = SecurityUtils.extractHost(url)
                mainHandler.post {
                    callbacks.onDownloadRequested(
                        url = url,
                        userAgent = BrowserConstants.DESKTOP_USER_AGENT,
                        fileName = fileName,
                        mimeType = mime,
                        contentLength = len,
                        sourceHost = host,
                        isIncognito = isIncognito
                    )
                }
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                // Delegate system permissions safely via Android runtime flow when needed
                callback.reject()
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            }
        }
    }
}
