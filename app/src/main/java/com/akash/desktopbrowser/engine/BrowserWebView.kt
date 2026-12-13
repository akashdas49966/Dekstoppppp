package com.akash.desktopbrowser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.SafeBrowsingResponseCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import com.akash.desktopbrowser.adblock.AdBlockManager
import com.akash.desktopbrowser.extension.ExtensionManager
import com.akash.desktopbrowser.manager.IncognitoManager
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.model.WebsiteDarkMode
import com.akash.desktopbrowser.security.GoogleAuthManager
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.security.UrlNavigationPolicy
import com.example.BuildConfig
import kotlin.math.roundToInt
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

interface WebEngineCallbacks {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onFaviconReceived(tabId: String, favicon: Bitmap)
    fun onNavStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onNetworkError(tabId: String, message: String)
    fun onSslError(tabId: String, message: String, failingUrl: String)
    fun onHttpsUpgradeFailed(tabId: String, upgradedHttpsUrl: String, originalHttpUrl: String)
    fun onSafeBrowsingHit(tabId: String, url: String, threatLabel: String)
    fun onConfirmExternalScheme(tabId: String, scheme: String, url: String)
    fun onNavigationBlocked(tabId: String, reason: String)
    fun onSitePermissionRequest(tabId: String, originHost: String, permissions: List<String>, request: PermissionRequest)
    fun onGeolocationPermissionRequest(tabId: String, origin: String, originHost: String, callback: GeolocationPermissions.Callback)
    fun onRendererTerminated(tabId: String, didCrash: Boolean)
    fun onRendererResponsiveStateChanged(tabId: String, isUnresponsive: Boolean)
    fun onDownloadRequested(
        url: String,
        userAgent: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        sourceHost: String,
        isIncognito: Boolean
    )
    fun onOpenNewTab(url: String, isIncognito: Boolean)
    fun onPopupBlocked(tabId: String)
    fun onRedirectBlocked(tabId: String, targetUrl: String)
    fun onUserscriptUrlDetected(url: String)
    fun onConfirmUserscriptConnect(
        scriptName: String,
        scriptId: String,
        targetHost: String,
        onDecision: (Boolean) -> Unit
    )
    fun onShowFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams?
    ): Boolean
    fun onEnterVideoFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onExitVideoFullscreen()
    fun onGoogleOAuthIntercepted(tabId: String, url: String)
    fun onFindInPageResult(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int)
    fun onZoomScaleChanged(tabId: String, zoomPercent: Int)
}

class BrowserWebViewPool(
    private val context: Context,
    private val incognitoManager: IncognitoManager,
    private val adBlockManager: AdBlockManager,
    private val extensionManager: ExtensionManager,
    private val callbacks: WebEngineCallbacks
) {
    private val maxLiveWebViews = 4
    private val liveViews = LinkedHashMap<String, WebView>(8, 0.75f, true)
    private val savedStates = mutableMapOf<String, Bundle>()
    private val tabMeta = mutableMapOf<String, BrowserTab>()
    private val pageHosts = mutableMapOf<String, String>()
    private val pageStartTimestamps = mutableMapOf<String, Long>()
    private val lastUserTouchTimestamps = mutableMapOf<String, Long>()
    private val bridgeTokens = mutableMapOf<String, String>()
    private val bridgeAttachedTabs = mutableSetOf<String>()
    private val currentMainFrameUrls = ConcurrentHashMap<String, String>()
    private val cosmeticDocStartHandlers = mutableMapOf<String, ScriptHandler>()

    // Phase 7 Security state (never persisted for SSL bypass or temporary HTTP fallback)
    private val sessionAllowedHttpHosts = ConcurrentHashMap.newKeySet<String>()
    private val pendingHttpsUpgrades = ConcurrentHashMap<String, Pair<String, String>>() // tabId -> (httpsUrl, httpUrl)
    private val sessionSslAllowedTabHosts = ConcurrentHashMap.newKeySet<String>() // "$tabId::$host"
    private val pendingSslHandlers = ConcurrentHashMap<String, Pair<SslErrorHandler, String>>()
    private val pendingSafeBrowsingCallbacks = ConcurrentHashMap<String, SafeBrowsingResponseCompat>()

    private val assetLoader: WebViewAssetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()

    private val cachedMobileUserAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }
            .getOrElse { BrowserConstants.DESKTOP_USER_AGENT }
    }

    @Volatile
    private var currentSettings = BrowserSettings()

    @Volatile
    private var isAppDarkThemeEffective = false

    @Volatile
    private var siteDarkOverrides: Map<String, String> = emptyMap()

    @Volatile
    private var siteInsecureContentAllowed: Map<String, Boolean> = emptyMap()

    @Volatile
    private var startupWarmedUp = false

    init {
        runCatching {
            WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        }
    }

    fun warmUpWebViewAsync() {
        if (startupWarmedUp) return
        startupWarmedUp = true
        Executors.newSingleThreadExecutor().execute {
            runCatching {
                WebViewCompat.getCurrentWebViewPackage(context)
            }
        }
    }

    fun updateGlobalSettings(
        settings: BrowserSettings,
        appDarkEffective: Boolean,
        siteDarkMap: Map<String, String>,
        siteInsecureMap: Map<String, Boolean> = emptyMap()
    ) {
        currentSettings = settings
        isAppDarkThemeEffective = appDarkEffective
        siteDarkOverrides = siteDarkMap
        siteInsecureContentAllowed = siteInsecureMap
        liveViews.forEach { (tabId, webView) ->
            tabMeta[tabId]?.let { tab ->
                applySettings(webView, tab, settings)
            }
        }
    }

    fun findWebView(tabId: String): WebView? = liveViews[tabId]

    fun wrapAsEngine(tab: BrowserTab): BrowserEngine? {
        val wv = liveViews[tab.id] ?: return null
        return WebViewBrowserEngine(context, wv, currentSettings, tab, ::applySettings)
    }

    fun evaluateInTab(tabId: String, script: String, onResult: ((String?) -> Unit)? = null) {
        liveViews[tabId]?.evaluateJavascript(script) { value -> onResult?.invoke(value) }
    }

    fun getOrCreateWebView(tab: BrowserTab, settings: BrowserSettings): WebView {
        currentSettings = settings
        tabMeta[tab.id] = tab

        liveViews[tab.id]?.let { existing ->
            applySettings(existing, tab, settings)
            return existing
        }

        evictOldestIfNeeded(protectTabId = tab.id)

        val webView = createConfiguredWebView(tab, settings)
        liveViews[tab.id] = webView

        val saved = savedStates.remove(tab.id)
        if (saved != null) {
            webView.restoreState(saved)
        } else if (tab.url != BrowserConstants.HOME_URL && tab.url.isNotBlank()) {
            loadTabUrl(webView, tab.id, tab.url)
        }
        return webView
    }

    fun loadTabUrl(webView: WebView, tabId: String, rawUrl: String) {
        clearPendingSecurityHandlers(tabId)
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
                if (GoogleAuthManager.isGoogleOAuthOrSignInUrl(targetUrl)) {
                    callbacks.onGoogleOAuthIntercepted(tabId, targetUrl)
                    return
                }
                if (policy.wasUpgradedToHttps) {
                    pendingHttpsUpgrades[tabId] = targetUrl to rawUrl
                } else {
                    pendingHttpsUpgrades.remove(tabId)
                }
                val initialHost = SecurityUtils.extractHost(targetUrl)
                pageHosts[tabId] = initialHost
                currentMainFrameUrls[tabId] = targetUrl
                syncGmBridgeForUrl(webView, tabId, targetUrl)
                updateDocumentStartInjectors(webView, tabId, initialHost, targetUrl)
                val headers = buildPrivacyHeaders()
                if (headers.isNotEmpty()) {
                    webView.loadUrl(targetUrl, headers)
                } else {
                    webView.loadUrl(targetUrl)
                }
            }
        }
    }

    fun applyZoom(tabId: String, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT)
        tabMeta[tabId]?.let { tabMeta[tabId] = it.copy(zoomPercent = clamped) }
        liveViews[tabId]?.let { wv -> applyPageZoomJs(wv, clamped) }
    }

    fun allowHttpFallbackForSessionAndLoad(tabId: String, originalHttpUrl: String) {
        val host = SecurityUtils.extractHost(originalHttpUrl)
        if (host.isNotEmpty()) {
            sessionAllowedHttpHosts.add(host)
        }
        pendingHttpsUpgrades.remove(tabId)
        liveViews[tabId]?.let { wv ->
            loadTabUrl(wv, tabId, originalHttpUrl)
        }
    }

    fun proceedPendingSslError(tabId: String) {
        val pair = pendingSslHandlers.remove(tabId) ?: return
        val handler = pair.first
        val host = pair.second
        if (host.isNotEmpty()) {
            sessionSslAllowedTabHosts.add("$tabId::$host")
        }
        runCatching { handler.proceed() }
    }

    fun cancelPendingSslError(tabId: String) {
        val pair = pendingSslHandlers.remove(tabId) ?: return
        runCatching { pair.first.cancel() }
    }

    fun resolveSafeBrowsingHit(tabId: String, proceed: Boolean) {
        val cb = pendingSafeBrowsingCallbacks.remove(tabId) ?: return
        runCatching {
            if (proceed) cb.proceed(true) else cb.backToSafety(true)
        }
    }

    fun launchConfirmedExternalUri(tabId: String, uriString: String) {
        val uri = Uri.parse(uriString)
        val isIncognito = tabMeta[tabId]?.isIncognito ?: false
        handleExternalUri(uri, isIncognito)
    }

    fun evictTabForRecovery(tabId: String) {
        clearPendingSecurityHandlers(tabId)
        cosmeticDocStartHandlers.remove(tabId)?.remove()
        savedStates.remove(tabId)
        bridgeAttachedTabs.remove(tabId)
        currentMainFrameUrls.remove(tabId)
        liveViews.remove(tabId)?.let { oldView ->
            (oldView.parent as? ViewGroup)?.removeView(oldView)
            runCatching { oldView.stopLoading() }
            runCatching { oldView.destroy() }
        }
    }

    fun resolveEffectiveWebDarkening(tabHost: String): Boolean {
        val cleanHost = tabHost.lowercase()
        val siteOverride = if (cleanHost.isNotEmpty()) siteDarkOverrides[cleanHost] else null
        return when (siteOverride) {
            "DARK" -> true
            "LIGHT" -> false
            else -> when (currentSettings.websiteDarkMode) {
                WebsiteDarkMode.ON -> true
                WebsiteDarkMode.OFF -> false
                WebsiteDarkMode.AUTO -> isAppDarkThemeEffective
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, tab: BrowserTab, settings: BrowserSettings) {
        tabMeta[tab.id] = tab
        val targetLayer = if (settings.webViewSoftwareRendering) {
            View.LAYER_TYPE_SOFTWARE
        } else {
            View.LAYER_TYPE_NONE
        }
        if (webView.layerType != targetLayer) {
            webView.setLayerType(targetLayer, null)
        }

        val ws = webView.settings
        ws.javaScriptEnabled = settings.javaScriptEnabled
        ws.domStorageEnabled = !tab.isIncognito || incognitoManager.isMultiProfileSupported
        ws.databaseEnabled = !tab.isIncognito || incognitoManager.isMultiProfileSupported

        // 7A.1: Disable local file & content access for web pages (use WebViewAssetLoader for app assets)
        ws.allowFileAccess = false
        ws.allowContentAccess = false
        ws.allowFileAccessFromFileURLs = false
        ws.allowUniversalAccessFromFileURLs = false

        ws.useWideViewPort = tab.isDesktopMode
        ws.loadWithOverviewMode = tab.isDesktopMode
        ws.setSupportZoom(true)
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.defaultFontSize = settings.fontSizeSp.coerceIn(12, 24)
        ws.textZoom = 100
        ws.javaScriptCanOpenWindowsAutomatically = !settings.blockPopupsAndRedirects
        ws.setSupportMultipleWindows(true)
        applyPageZoomJs(webView, tab.zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT))

        // 7A.2: Never allow mixed content by default; per-site explicit override enables compatibility mode
        val currentHost = pageHosts[tab.id].orEmpty()
        val allowMixed = currentHost.isNotEmpty() && siteInsecureContentAllowed[currentHost] == true
        ws.mixedContentMode = if (allowMixed) {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        } else {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }

        ws.cacheMode = if (tab.isIncognito && !incognitoManager.isMultiProfileSupported) {
            WebSettings.LOAD_NO_CACHE
        } else {
            WebSettings.LOAD_DEFAULT
        }

        val targetUa = if (tab.isDesktopMode) BrowserConstants.DESKTOP_USER_AGENT else cachedMobileUserAgent
        if (ws.userAgentString != targetUa) {
            ws.userAgentString = targetUa
        }

        // 7A.10: Block third-party cookies by default; honor user preference outside Incognito
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(settings.cookiesEnabled)
            cookieManager.setAcceptThirdPartyCookies(
                webView,
                settings.cookiesEnabled && settings.thirdPartyCookiesEnabled && !tab.isIncognito
            )
        }

        // 7A.4: Enable Safe Browsing API
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(ws, settings.safeBrowsingEnabled)
        }

        val allowDark = resolveEffectiveWebDarkening(currentHost)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(ws, allowDark)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(
                ws,
                if (allowDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            )
            if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
                WebSettingsCompat.setForceDarkStrategy(
                    ws,
                    WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING
                )
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createConfiguredWebView(tab: BrowserTab, settings: BrowserSettings): WebView {
        val token = bridgeTokens.getOrPut(tab.id) { UUID.randomUUID().toString() }

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
            isHorizontalScrollBarEnabled = true
            isVerticalScrollBarEnabled = true
        }

        webView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_UP) {
                lastUserTouchTimestamps[tab.id] = System.currentTimeMillis()
            }
            false
        }

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
            if (isDoneCounting) {
                callbacks.onFindInPageResult(tab.id, activeMatchOrdinal, numberOfMatches)
            }
        }

        if (tab.isIncognito) {
            runCatching { incognitoManager.configureWebViewProfile(webView) }
        }

        applySettings(webView, tab, settings)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
            runCatching {
                WebViewCompat.setWebViewRenderProcessClient(
                    webView,
                    object : WebViewRenderProcessClient() {
                        override fun onRenderProcessUnresponsive(
                            view: WebView,
                            renderer: WebViewRenderProcess?
                        ) {
                            callbacks.onRendererResponsiveStateChanged(tab.id, true)
                        }

                        override fun onRenderProcessResponsive(
                            view: WebView,
                            renderer: WebViewRenderProcess?
                        ) {
                            callbacks.onRendererResponsiveStateChanged(tab.id, false)
                        }
                    }
                )
            }
        }

        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                if (request.url.host.equals("appassets.androidplatform.net", ignoreCase = true)) {
                    return assetLoader.shouldInterceptRequest(request.url)
                }
                val liveTab = tabMeta[tab.id] ?: tab
                val pageHost = pageHosts[tab.id].orEmpty()
                val blocked = adBlockManager.shouldInterceptAndBlock(
                    tabId = tab.id,
                    isIncognito = liveTab.isIncognito,
                    adBlockGloballyEnabled = currentSettings.adBlockEnabled,
                    request = request,
                    pageHost = pageHost
                )
                if (blocked != null) return blocked
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url
                val urlStr = uri.toString()
                val scheme = uri.scheme?.lowercase().orEmpty()

                if ((scheme == "http" || scheme == "https") && extensionManager.isUserscriptUrl(urlStr)) {
                    callbacks.onUserscriptUrlDetected(urlStr)
                    return true
                }

                // 7A.6: Block javascript:, data:, file:, and unallowlisted schemes; require confirmation for mailto/tel/intent
                val policy = SecurityUtils.evaluateNavigationUrl(
                    rawUrl = urlStr,
                    httpsOnlyModeEnabled = currentSettings.httpsOnlyModeEnabled,
                    sessionAllowedHttpHosts = sessionAllowedHttpHosts,
                    isAppAssetHost = true
                )

                when (policy) {
                    is UrlNavigationPolicy.Block -> {
                        if (request.isForMainFrame) {
                            callbacks.onNavigationBlocked(tab.id, policy.reason)
                        }
                        return true
                    }
                    is UrlNavigationPolicy.ConfirmExternalScheme -> {
                        if (request.isForMainFrame) {
                            callbacks.onConfirmExternalScheme(tab.id, policy.scheme, policy.url)
                        }
                        return true
                    }
                    is UrlNavigationPolicy.AllowWeb -> {
                        if (request.isForMainFrame && GoogleAuthManager.isGoogleOAuthOrSignInUrl(policy.normalizedUrl)) {
                            callbacks.onGoogleOAuthIntercepted(tab.id, policy.normalizedUrl)
                            return true
                        }
                        // Pop-up / forced redirect guard on main frame
                        if (request.isForMainFrame && currentSettings.blockPopupsAndRedirects) {
                            val currentHost = pageHosts[tab.id].orEmpty()
                            val targetHost = SecurityUtils.extractHost(policy.normalizedUrl)
                            val startMs = pageStartTimestamps[tab.id] ?: 0L
                            val touchMs = lastUserTouchTimestamps[tab.id] ?: 0L
                            val now = System.currentTimeMillis()
                            val within1SecOfLoad = startMs > 0L && (now - startMs) <= 1000L
                            val recentGesture = request.hasGesture() || (now - touchMs) <= 1500L
                            val crossOrigin = currentHost.isNotEmpty() &&
                                targetHost.isNotEmpty() &&
                                targetHost != currentHost &&
                                !targetHost.endsWith(".$currentHost") &&
                                !currentHost.endsWith(".$targetHost")
                            if (within1SecOfLoad && !recentGesture && crossOrigin) {
                                callbacks.onRedirectBlocked(tab.id, policy.normalizedUrl)
                                return true
                            }
                        }

                        if (request.isForMainFrame) {
                            syncGmBridgeForUrl(view, tab.id, policy.normalizedUrl)
                        }

                        // 7A.3: Auto-upgrade http:// -> https:// on main-frame navigation
                        if (request.isForMainFrame && policy.wasUpgradedToHttps) {
                            pendingHttpsUpgrades[tab.id] = policy.normalizedUrl to urlStr
                            val headers = buildPrivacyHeaders()
                            if (headers.isNotEmpty()) {
                                view.loadUrl(policy.normalizedUrl, headers)
                            } else {
                                view.loadUrl(policy.normalizedUrl)
                            }
                            return true
                        }
                        return false
                    }
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val host = SecurityUtils.extractHost(url)
                pageHosts[tab.id] = host
                currentMainFrameUrls[tab.id] = url
                pageStartTimestamps[tab.id] = System.currentTimeMillis()
                adBlockManager.resetTabStats(tab.id)

                tabMeta[tab.id]?.let { liveTab -> applySettings(view, liveTab, currentSettings) }
                syncGmBridgeForUrl(view, tab.id, url)
                updateDocumentStartInjectors(view, tab.id, host, url)

                if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    adBlockManager.buildCosmeticInjectionScript(host, currentSettings.adBlockEnabled)?.let { js ->
                        view.evaluateJavascript(js, null)
                    }
                    injectUserscripts(view, url, "document-start", token)
                }

                injectReferrerPrivacyPolicy(view)
                injectDarkMediaProtectionCss(view, host)

                callbacks.onRendererResponsiveStateChanged(tab.id, false)
                callbacks.onPageStarted(tab.id, url)
                callbacks.onNavStateChanged(tab.id, view.canGoBack(), view.canGoForward())
                if (favicon != null) {
                    callbacks.onFaviconReceived(tab.id, favicon)
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                pendingHttpsUpgrades.remove(tab.id)
                val host = SecurityUtils.extractHost(url)
                pageHosts[tab.id] = host
                currentMainFrameUrls[tab.id] = url

                adBlockManager.buildCosmeticInjectionScript(host, currentSettings.adBlockEnabled)?.let { js ->
                    view.evaluateJavascript(js, null)
                }
                injectReferrerPrivacyPolicy(view)
                injectDarkMediaProtectionCss(view, host)
                val targetZoom = tabMeta[tab.id]?.zoomPercent ?: BrowserConstants.DEFAULT_ZOOM_PERCENT
                applyPageZoomJs(view, targetZoom)
                injectUserscripts(view, url, "document-end", token)
                injectUserscripts(view, url, "document-idle", token)

                val title = view.title?.takeIf { it.isNotBlank() } ?: url
                callbacks.onRendererResponsiveStateChanged(tab.id, false)
                callbacks.onPageFinished(tab.id, url, title)
                callbacks.onNavStateChanged(tab.id, view.canGoBack(), view.canGoForward())
            }

            override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
                super.onScaleChanged(view, oldScale, newScale)
                val density = view.context.resources.displayMetrics.density.coerceAtLeast(1f)
                val touchElapsed = System.currentTimeMillis() - (lastUserTouchTimestamps[tab.id] ?: 0L)
                if (touchElapsed in 0L..1200L) {
                    val computed = ((newScale / density) * 100f).roundToInt()
                        .coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT)
                    val prev = tabMeta[tab.id]?.zoomPercent ?: 100
                    if (kotlin.math.abs(computed - prev) >= 5) {
                        tabMeta[tab.id] = tabMeta[tab.id]?.copy(zoomPercent = computed) ?: tab
                        callbacks.onZoomScaleChanged(tab.id, computed)
                    }
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail.didCrash()
                } else {
                    true
                }
                clearPendingSecurityHandlers(tab.id)
                cosmeticDocStartHandlers.remove(tab.id)?.remove()
                savedStates.remove(tab.id)
                bridgeAttachedTabs.remove(tab.id)
                currentMainFrameUrls.remove(tab.id)
                liveViews.remove(tab.id)
                (view.parent as? ViewGroup)?.removeView(view)
                runCatching { view.destroy() }
                callbacks.onRendererTerminated(tab.id, didCrash)
                return true
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceErrorCompat
            ) {
                super.onReceivedError(view, request, error)
                if (!request.isForMainFrame) return

                val upgraded = pendingHttpsUpgrades.remove(tab.id)
                val failedUrl = request.url.toString()
                if (upgraded != null &&
                    SecurityUtils.extractHost(upgraded.first) == SecurityUtils.extractHost(failedUrl)
                ) {
                    callbacks.onHttpsUpgradeFailed(tab.id, upgraded.first, upgraded.second)
                    return
                }

                val msg = if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_ERROR_GET_DESCRIPTION)) {
                    error.description.toString()
                } else {
                    "Unable to reach webpage"
                }
                callbacks.onNetworkError(tab.id, msg)
            }

            override fun onSafeBrowsingHit(
                view: WebView,
                request: WebResourceRequest,
                threatType: Int,
                callback: SafeBrowsingResponseCompat
            ) {
                if (!WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_RESPONSE_BACK_TO_SAFETY)) {
                    super.onSafeBrowsingHit(view, request, threatType, callback)
                    return
                }
                if (!request.isForMainFrame) {
                    callback.backToSafety(false)
                    return
                }
                pendingSafeBrowsingCallbacks.remove(tab.id)?.let { stale ->
                    runCatching { stale.backToSafety(false) }
                }
                pendingSafeBrowsingCallbacks[tab.id] = callback
                val label = when (threatType) {
                    SAFE_BROWSING_THREAT_MALWARE -> "Malware detected"
                    SAFE_BROWSING_THREAT_PHISHING -> "Phishing / Social engineering detected"
                    SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> "Harmful or unwanted software"
                    SAFE_BROWSING_THREAT_BILLING -> "Deceptive billing risk"
                    else -> "Dangerous site warning"
                }
                callbacks.onSafeBrowsingHit(tab.id, request.url.toString(), label)
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError
            ) {
                val failingUrl = error.url.orEmpty()
                val failingHost = SecurityUtils.extractHost(failingUrl)

                val upgraded = pendingHttpsUpgrades[tab.id]
                if (upgraded != null && SecurityUtils.extractHost(upgraded.first) == failingHost) {
                    pendingHttpsUpgrades.remove(tab.id)
                    handler.cancel()
                    callbacks.onHttpsUpgradeFailed(tab.id, upgraded.first, upgraded.second)
                    return
                }

                // Temporary session-only user approval for this specific tab + host (never saved)
                if (failingHost.isNotEmpty() && "${tab.id}::$failingHost" in sessionSslAllowedTabHosts) {
                    handler.proceed()
                    return
                }

                // 7A.5: Never call handler.proceed() automatically. Keep pending handler for explicit "Advanced: continue anyway" or cancel on exit/back.
                pendingSslHandlers.remove(tab.id)?.first?.let { stale ->
                    runCatching { stale.cancel() }
                }
                pendingSslHandlers[tab.id] = handler to failingHost

                val detail = when (error.primaryError) {
                    SslError.SSL_EXPIRED -> "The security certificate for this website has expired."
                    SslError.SSL_IDMISMATCH -> "The certificate does not match the hostname ($failingHost)."
                    SslError.SSL_UNTRUSTED -> "The certificate authority is not trusted by Android."
                    SslError.SSL_NOTYETVALID -> "The certificate validity period has not started yet."
                    else -> "Invalid or compromised SSL/TLS certificate."
                }
                callbacks.onSslError(
                    tab.id,
                    "Connection to ${failingHost.ifBlank { "this site" }} was stopped.\n$detail",
                    failingUrl
                )
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                callbacks.onProgressChanged(tab.id, newProgress)
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleChanged(tab.id, title)
                }
            }

            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                if (icon != null) {
                    callbacks.onFaviconReceived(tab.id, icon)
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val host = request.origin?.host?.lowercase().orEmpty()
                val mapped = buildList {
                    request.resources.forEach { res ->
                        when (res) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> add("CAMERA")
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> add("MICROPHONE")
                        }
                    }
                }.distinct()
                if (mapped.isEmpty() || host.isEmpty()) {
                    request.deny()
                    return
                }
                callbacks.onSitePermissionRequest(tab.id, host, mapped, request)
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                if (origin.isNullOrBlank() || callback == null) return
                val host = SecurityUtils.extractHost(origin).ifBlank {
                    Uri.parse(origin).host?.lowercase().orEmpty()
                }
                if (host.isEmpty()) {
                    callback.invoke(origin, false, false)
                    return
                }
                callbacks.onGeolocationPermissionRequest(tab.id, origin, host, callback)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (currentSettings.blockPopupsAndRedirects && !isUserGesture) {
                    callbacks.onPopupBlocked(tab.id)
                    return false
                }
                val extraUrl = view?.hitTestResult?.extra
                val incognito = tabMeta[tab.id]?.isIncognito ?: tab.isIncognito
                if (!extraUrl.isNullOrBlank()) {
                    val policy = SecurityUtils.evaluateNavigationUrl(
                        extraUrl,
                        currentSettings.httpsOnlyModeEnabled,
                        sessionAllowedHttpHosts
                    )
                    if (policy is UrlNavigationPolicy.AllowWeb) {
                        callbacks.onOpenNewTab(policy.normalizedUrl, incognito)
                    } else if (policy is UrlNavigationPolicy.ConfirmExternalScheme) {
                        callbacks.onConfirmExternalScheme(tab.id, policy.scheme, policy.url)
                    }
                    return false
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val helper = WebView(context).apply {
                    setLayerType(
                        if (currentSettings.webViewSoftwareRendering) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
                        null
                    )
                }
                helper.webViewClient = object : WebViewClientCompat() {
                    override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                        val policy = SecurityUtils.evaluateNavigationUrl(
                            request.url.toString(),
                            currentSettings.httpsOnlyModeEnabled,
                            sessionAllowedHttpHosts
                        )
                        if (policy is UrlNavigationPolicy.AllowWeb) {
                            callbacks.onOpenNewTab(policy.normalizedUrl, incognito)
                        }
                        runCatching { helper.destroy() }
                        return true
                    }

                    override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                        val policy = SecurityUtils.evaluateNavigationUrl(
                            url,
                            currentSettings.httpsOnlyModeEnabled,
                            sessionAllowedHttpHosts
                        )
                        if (policy is UrlNavigationPolicy.AllowWeb) {
                            callbacks.onOpenNewTab(policy.normalizedUrl, incognito)
                        }
                        runCatching {
                            helper.stopLoading()
                            helper.destroy()
                        }
                    }

                    override fun onRenderProcessGone(
                        v: WebView,
                        detail: RenderProcessGoneDetail
                    ): Boolean {
                        runCatching { helper.destroy() }
                        return true
                    }
                }
                transport.webView = helper
                resultMsg.sendToTarget()
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                return callbacks.onShowFileChooser(filePathCallback, fileChooserParams)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    callbacks.onEnterVideoFullscreen(view, callback)
                }
            }

            override fun onHideCustomView() {
                callbacks.onExitVideoFullscreen()
            }
        }

        webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            if (!SecurityUtils.isHttpOrHttpsUrl(url)) {
                callbacks.onNavigationBlocked(tab.id, "Blocked download from non-web URL scheme")
                return@DownloadListener
            }
            if (extensionManager.isUserscriptUrl(url)) {
                callbacks.onUserscriptUrlDetected(url)
                return@DownloadListener
            }
            val safeMime = mimetype ?: "application/octet-stream"
            val guessed = SecurityUtils.sanitizeFileName(
                URLUtil.guessFileName(url, contentDisposition, safeMime)
            )
            val isIncognito = tabMeta[tab.id]?.isIncognito ?: tab.isIncognito
            val sourceHost = SecurityUtils.extractHost(url).ifBlank { pageHosts[tab.id].orEmpty() }
            callbacks.onDownloadRequested(
                url = url,
                userAgent = userAgent ?: BrowserConstants.DESKTOP_USER_AGENT,
                fileName = guessed,
                mimeType = safeMime,
                contentLength = contentLength,
                sourceHost = sourceHost,
                isIncognito = isIncognito
            )
        })

        return webView
    }

    private fun syncGmBridgeForUrl(webView: WebView, tabId: String, url: String) {
        val token = bridgeTokens.getOrPut(tabId) { UUID.randomUUID().toString() }
        val shouldExpose = currentSettings.javaScriptEnabled && extensionManager.hasMatchingEnabledScripts(url)
        if (shouldExpose) {
            if (tabId !in bridgeAttachedTabs) {
                extensionManager.attachGmBridge(
                    webView = webView,
                    bridgeToken = token,
                    mainFrameUrlProvider = { currentMainFrameUrls[tabId].orEmpty() },
                    onConnectConfirm = { scriptName, scriptId, targetHost, onDecision ->
                        callbacks.onConfirmUserscriptConnect(scriptName, scriptId, targetHost, onDecision)
                    },
                    onOpenTab = { openUrl ->
                        callbacks.onOpenNewTab(openUrl, tabMeta[tabId]?.isIncognito ?: false)
                    },
                    onNotify = { _ -> }
                )
                bridgeAttachedTabs.add(tabId)
            }
        } else {
            if (tabId in bridgeAttachedTabs) {
                runCatching { webView.removeJavascriptInterface("AkashGmBridge") }
                bridgeAttachedTabs.remove(tabId)
            }
        }
    }

    private fun updateDocumentStartInjectors(
        webView: WebView,
        tabId: String,
        host: String,
        fullUrl: String
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        cosmeticDocStartHandlers.remove(tabId)?.remove()

        val cosmeticJs = adBlockManager.buildCosmeticInjectionScript(host, currentSettings.adBlockEnabled).orEmpty()
        val token = bridgeTokens[tabId] ?: return
        val expectedOrigin = SecurityUtils.extractOrigin(fullUrl)
        val startScripts = if (host.isNotEmpty() && currentSettings.javaScriptEnabled) {
            extensionManager.getMatchingScripts(fullUrl, "document-start")
        } else {
            emptyList()
        }
        val combinedStartJs = buildString {
            if (cosmeticJs.isNotBlank()) appendLine(cosmeticJs)
            startScripts.forEach { script ->
                appendLine(extensionManager.buildWrappedInjectionJs(script, token, expectedOrigin))
            }
        }
        if (combinedStartJs.isNotBlank() && expectedOrigin.isNotBlank()) {
            try {
                // Scope DOCUMENT_START_SCRIPT strictly to this origin so cross-origin iframes never receive the userscript/bridge token.
                cosmeticDocStartHandlers[tabId] = WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    combinedStartJs,
                    setOf(expectedOrigin)
                )
            } catch (_: Exception) {
            }
        }
    }

    private fun injectUserscripts(
        webView: WebView,
        url: String,
        runAt: String,
        bridgeToken: String
    ) {
        if (!currentSettings.javaScriptEnabled) return
        val expectedOrigin = SecurityUtils.extractOrigin(url)
        val matching = extensionManager.getMatchingScripts(url, runAt)
        matching.forEach { script ->
            val wrapped = extensionManager.buildWrappedInjectionJs(script, bridgeToken, expectedOrigin)
            webView.evaluateJavascript(wrapped, null)
        }
    }

    private fun injectReferrerPrivacyPolicy(view: WebView) {
        val js = """
            (function() {
              try {
                if (!document.querySelector('meta[name="referrer"]')) {
                  var m = document.createElement('meta');
                  m.name = 'referrer';
                  m.content = 'strict-origin-when-cross-origin';
                  (document.head || document.documentElement).appendChild(m);
                }
              } catch (e) {}
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    private fun injectDarkMediaProtectionCss(webView: WebView, host: String) {
        if (!resolveEffectiveWebDarkening(host)) return
        val js = """
            (function() {
              try {
                var id = 'akash-dark-media-protect';
                if (!document.getElementById(id)) {
                  var s = document.createElement('style');
                  s.id = id;
                  s.textContent = ':root { color-scheme: dark; } img, video, picture, canvas { filter: none !important; }';
                  (document.head || document.documentElement).appendChild(s);
                }
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun applyPageZoomJs(webView: WebView, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(BrowserConstants.MIN_ZOOM_PERCENT, BrowserConstants.MAX_ZOOM_PERCENT)
        val scaleStr = String.format(java.util.Locale.US, "%.2f", clamped / 100.0)
        val js = """
            (function() {
              try {
                var root = document.documentElement;
                if (!root) return;
                root.style.transition = 'zoom 160ms ease-out';
                root.style.zoom = '$scaleStr';
                window.__akashZoomPercent = $clamped;
              } catch (e) {}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun buildPrivacyHeaders(): Map<String, String> {
        return if (currentSettings.sendDntAndGpcHeaders) {
            mapOf("DNT" to "1", "Sec-GPC" to "1")
        } else {
            emptyMap()
        }
    }

    private fun clearPendingSecurityHandlers(tabId: String) {
        pendingSslHandlers.remove(tabId)?.first?.let { runCatching { it.cancel() } }
        pendingSafeBrowsingCallbacks.remove(tabId)?.let { runCatching { it.backToSafety(false) } }
        pendingHttpsUpgrades.remove(tabId)
    }

    private fun handleExternalUri(uri: Uri, isIncognito: Boolean): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme !in SecurityUtils.CONFIRMABLE_EXTERNAL_SCHEMES) return true
        return try {
            val intent = if (scheme == "intent") {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                val fallback = intent.getStringExtra("browser_fallback_url")
                if (!fallback.isNullOrBlank() && SecurityUtils.isHttpOrHttpsUrl(fallback)) {
                    callbacks.onOpenNewTab(fallback, isIncognito)
                }
            }
            true
        } catch (_: Exception) {
            true
        }
    }

    private fun evictOldestIfNeeded(protectTabId: String) {
        if (liveViews.size < maxLiveWebViews) return
        val candidateKey = liveViews.keys.firstOrNull { it != protectTabId } ?: return
        clearPendingSecurityHandlers(candidateKey)
        val oldView = liveViews.remove(candidateKey) ?: return
        bridgeAttachedTabs.remove(candidateKey)
        cosmeticDocStartHandlers.remove(candidateKey)?.remove()
        val bundle = Bundle()
        oldView.saveState(bundle)
        savedStates[candidateKey] = bundle
        (oldView.parent as? ViewGroup)?.removeView(oldView)
        oldView.destroy()
    }

    fun trimMemory() {
        val activeKeys = liveViews.keys.toList()
        if (activeKeys.size <= 1) return
        activeKeys.dropLast(1).forEach { key ->
            clearPendingSecurityHandlers(key)
            bridgeAttachedTabs.remove(key)
            cosmeticDocStartHandlers.remove(key)?.remove()
            liveViews.remove(key)?.let { oldView ->
                val bundle = Bundle()
                oldView.saveState(bundle)
                savedStates[key] = bundle
                (oldView.parent as? ViewGroup)?.removeView(oldView)
                oldView.destroy()
            }
        }
    }

    fun onPause() {
        liveViews.values.forEach { it.onPause() }
    }

    fun onResume() {
        liveViews.values.forEach { it.onResume() }
    }

    fun destroyTab(tabId: String, wasIncognito: Boolean, remainingIncognitoCount: Int) {
        clearPendingSecurityHandlers(tabId)
        savedStates.remove(tabId)
        tabMeta.remove(tabId)
        pageHosts.remove(tabId)
        pageStartTimestamps.remove(tabId)
        lastUserTouchTimestamps.remove(tabId)
        bridgeTokens.remove(tabId)
        bridgeAttachedTabs.remove(tabId)
        currentMainFrameUrls.remove(tabId)
        cosmeticDocStartHandlers.remove(tabId)?.remove()
        adBlockManager.clearTab(tabId)

        sessionSslAllowedTabHosts.removeAll { it.startsWith("$tabId::") }

        val closedView = liveViews.remove(tabId)
        closedView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            if (wasIncognito && !incognitoManager.isMultiProfileSupported) {
                runCatching {
                    wv.clearCache(true)
                    wv.clearFormData()
                    wv.clearHistory()
                }
            }
            wv.destroy()
        }
        if (wasIncognito) {
            incognitoManager.endIncognitoSessionIfNoTabsLeft(remainingIncognitoCount, closedView)
        }
    }

    fun clearBrowsingData(clearCookies: Boolean, clearCache: Boolean, clearSiteData: Boolean) {
        if (clearCookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        if (clearSiteData) {
            WebStorage.getInstance().deleteAllData()
        }
        liveViews.values.forEach { wv ->
            if (clearCache) wv.clearCache(true)
            wv.clearFormData()
        }
    }

    fun destroyAll() {
        pendingSslHandlers.keys.toList().forEach { cancelPendingSslError(it) }
        pendingSafeBrowsingCallbacks.keys.toList().forEach { resolveSafeBrowsingHit(it, proceed = false) }
        cosmeticDocStartHandlers.values.forEach { it.remove() }
        cosmeticDocStartHandlers.clear()
        liveViews.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        liveViews.clear()
        savedStates.clear()
        tabMeta.clear()
        pageHosts.clear()
        bridgeTokens.clear()
        bridgeAttachedTabs.clear()
        currentMainFrameUrls.clear()
    }
}
