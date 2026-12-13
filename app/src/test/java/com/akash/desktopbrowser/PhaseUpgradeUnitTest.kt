package com.akash.desktopbrowser

import com.akash.desktopbrowser.adblock.AdBlockRuleEngine
import com.akash.desktopbrowser.adblock.RequestResourceType
import com.akash.desktopbrowser.data.CustomSearchValidation
import com.akash.desktopbrowser.data.SearchEngineRepository
import com.akash.desktopbrowser.extension.UserscriptMetadataParser
import com.akash.desktopbrowser.model.AppThemeMode
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.SearchEngine
import com.akash.desktopbrowser.viewmodel.WindowControlsStateHelper
import com.akash.desktopbrowser.viewmodel.WindowControlsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseUpgradeUnitTest {

    // --- Phase 1: Search Engine Repository & URL Builder ---

    @Test
    fun `search repository includes all built-in engines and builds urls properly`() {
        val repo = SearchEngineRepository()
        val engines = repo.getAllEngines()
        assertEquals(SearchEngine.entries.size, engines.size)

        val ddgUrl = repo.buildSearchUrl("kotlin compose", SearchEngine.DUCKDUCKGO)
        assertEquals("https://duckduckgo.com/?q=kotlin+compose", ddgUrl)

        val braveUrl = repo.buildSearchUrl("android adblock", SearchEngine.BRAVE)
        assertEquals("https://search.brave.com/search?q=android+adblock", braveUrl)

        val invalidCustom = repo.validateCustomTemplate("https://mysearch.example.com/?q=missing")
        assertTrue(invalidCustom is CustomSearchValidation.Invalid)

        val validCustom = repo.validateCustomTemplate("https://kagi.com/search?q=%s")
        assertTrue(validCustom is CustomSearchValidation.Valid)
        val builtCustom = repo.buildSearchUrl("privacy", SearchEngine.CUSTOM, "https://kagi.com/search?q=%s")
        assertEquals("https://kagi.com/search?q=privacy", builtCustom)
    }

    @Test
    fun `search suggestion parser supports OpenSearch and object payloads`() {
        val repo = SearchEngineRepository()
        val openSearch = """["android",["android studio","android compose","android jetpack"]]"""
        val parsed = repo.parseSuggestionPayload(openSearch)
        assertEquals(listOf("android studio", "android compose", "android jetpack"), parsed.map { it.text })

        val qwantFormat = """{"data":{"items":[{"value":"qwant maps"},{"value":"qwant news"}]}}"""
        val parsedQwant = repo.parseSuggestionPayload(qwantFormat)
        assertEquals(listOf("qwant maps", "qwant news"), parsedQwant.map { it.text })
    }

    // --- Phase 2: AdBlocker Filter Parser & Matcher ---

    @Test
    fun `adblock engine handles domain rules, exceptions, important, options, regex, and main-frame safety`() {
        val engine = AdBlockRuleEngine()
        val rules = listOf(
            "! Comment line",
            "||doubleclick.net^",
            "||allowedads.example.com^",
            "@@||allowedads.example.com^",
            "||forcedads.example.com^\$important",
            "@@||forcedads.example.com^",
            "||tracker.thirdparty.net^\$third-party,script",
            "||banner.site.org^\$image,domain=news.org|~allowed.news.org",
            "|https://cdn.example.net/ads/*",
            "/pixel-[0-9]+\\.js/",
            "##.ad-banner-global",
            "example.com##.sponsored-box",
            "example.com#@#.ad-banner-global"
        )
        val customUserRules = listOf("||blocked-site-by-user.test^")
        val index = engine.compileLines(rules.asSequence(), customUserRules.asSequence())

        // Subresource on doubleclick.net is blocked
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://ad.doubleclick.net/pixel.js",
                requestHost = "ad.doubleclick.net",
                pageHost = "news.org",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )

        // Exception rule allows allowedads.example.com
        assertFalse(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://allowedads.example.com/banner.png",
                requestHost = "allowedads.example.com",
                pageHost = "news.org",
                isMainFrame = false,
                resourceType = RequestResourceType.IMAGE
            )
        )

        // $important overrides @@ exception
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://forcedads.example.com/ad.js",
                requestHost = "forcedads.example.com",
                pageHost = "news.org",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )

        // $third-party,script blocks third-party script, allows first-party or image
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://tracker.thirdparty.net/t.js",
                requestHost = "tracker.thirdparty.net",
                pageHost = "blog.com",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )
        assertFalse(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://tracker.thirdparty.net/t.js",
                requestHost = "tracker.thirdparty.net",
                pageHost = "thirdparty.net",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )

        // $domain=news.org|~allowed.news.org
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://banner.site.org/a.png",
                requestHost = "banner.site.org",
                pageHost = "news.org",
                isMainFrame = false,
                resourceType = RequestResourceType.IMAGE
            )
        )
        assertFalse(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://banner.site.org/a.png",
                requestHost = "banner.site.org",
                pageHost = "allowed.news.org",
                isMainFrame = false,
                resourceType = RequestResourceType.IMAGE
            )
        )

        // Main frame document is NOT blocked by normal rules, only by explicit user blocklist
        assertFalse(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://doubleclick.net/",
                requestHost = "doubleclick.net",
                pageHost = "doubleclick.net",
                isMainFrame = true,
                resourceType = RequestResourceType.DOCUMENT
            )
        )
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://blocked-site-by-user.test/",
                requestHost = "blocked-site-by-user.test",
                pageHost = "blocked-site-by-user.test",
                isMainFrame = true,
                resourceType = RequestResourceType.DOCUMENT
            )
        )

        // Prefix & regex rules
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://cdn.example.net/ads/top.js",
                requestHost = "cdn.example.net",
                pageHost = "site.com",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )
        assertTrue(
            engine.shouldBlock(
                index = index,
                requestUrl = "https://metrics.site.com/pixel-42.js",
                requestHost = "metrics.site.com",
                pageHost = "site.com",
                isMainFrame = false,
                resourceType = RequestResourceType.SCRIPT
            )
        )

        // Cosmetic CSS: example.com excludes .ad-banner-global and adds .sponsored-box
        val cssExample = engine.buildCosmeticCssForDomain(index, "sub.example.com")
        assertTrue(cssExample.contains(".sponsored-box"))
        assertFalse(cssExample.contains(".ad-banner-global"))

        val cssOther = engine.buildCosmeticCssForDomain(index, "other.org")
        assertTrue(cssOther.contains(".ad-banner-global"))
    }

    // --- Phase 3A: Userscript Metadata Parser & Matcher ---

    @Test
    fun `userscript metadata parser extracts directives and matches urls accurately`() {
        val source = """
            // ==UserScript==
            // @name         Clean Reader Mode
            // @namespace    https://akash.browser/scripts
            // @version      2.1.4
            // @description  Beautifies article layouts
            // @match        https://*.wikipedia.org/wiki/*
            // @exclude      https://en.wikipedia.org/wiki/Special:*
            // @run-at       document-start
            // @grant        GM_addStyle
            // @grant        GM_getValue
            // @require      https://cdn.example.org/helper.js
            // @updateURL    https://cdn.example.org/clean.user.js
            // ==/UserScript==
            GM_addStyle('body { max-width: 900px; }');
        """.trimIndent()

        val meta = UserscriptMetadataParser.parse(source)
        assertEquals("Clean Reader Mode", meta.name)
        assertEquals("2.1.4", meta.version)
        assertEquals("document-start", meta.runAt)
        assertEquals(listOf("GM_addStyle", "GM_getValue"), meta.grants)
        assertEquals(listOf("https://cdn.example.org/helper.js"), meta.requires)
        assertEquals("https://cdn.example.org/clean.user.js", meta.updateUrl)

        assertTrue(
            UserscriptMetadataParser.matchesUrl(
                url = "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
                matches = meta.matches,
                excludes = meta.excludes
            )
        )
        assertFalse(
            UserscriptMetadataParser.matchesUrl(
                url = "https://en.wikipedia.org/wiki/Special:Search",
                matches = meta.matches,
                excludes = meta.excludes
            )
        )
    }

    // --- Phase 6A & 6C: Dark Mode Logic & Fullscreen/Window Controls State ---

    @Test
    fun `theme cycling, scheduled dark hours, and incognito override work deterministically`() {
        assertEquals(AppThemeMode.DARK, WindowControlsStateHelper.nextThemeMode(AppThemeMode.LIGHT))
        assertEquals(AppThemeMode.SYSTEM, WindowControlsStateHelper.nextThemeMode(AppThemeMode.DARK))
        assertEquals(AppThemeMode.LIGHT, WindowControlsStateHelper.nextThemeMode(AppThemeMode.SYSTEM))

        val scheduledLight = BrowserSettings(
            themeMode = AppThemeMode.LIGHT,
            scheduledDarkModeEnabled = true,
            darkScheduleStartHour = 21,
            darkScheduleEndHour = 7
        )
        assertTrue(WindowControlsStateHelper.isEffectiveDarkTheme(scheduledLight, isSystemDark = false, isIncognito = false, hourOfDay24 = 23))
        assertTrue(WindowControlsStateHelper.isEffectiveDarkTheme(scheduledLight, isSystemDark = false, isIncognito = false, hourOfDay24 = 5))
        assertFalse(WindowControlsStateHelper.isEffectiveDarkTheme(scheduledLight, isSystemDark = false, isIncognito = false, hourOfDay24 = 14))

        // Incognito always enforces dark mode
        assertTrue(
            WindowControlsStateHelper.isEffectiveDarkTheme(
                BrowserSettings(themeMode = AppThemeMode.LIGHT),
                isSystemDark = false,
                isIncognito = true,
                hourOfDay24 = 12
            )
        )
    }

    @Test
    fun `window controls helper toggles fullscreen, exits cleanly, and tracks compact layout`() {
        val helper = WindowControlsStateHelper()
        val initial = WindowControlsUiState()
        assertFalse(initial.isFullscreen)

        val entered = helper.toggleFullscreen(initial)
        assertTrue(entered.isFullscreen)
        assertTrue(entered.showExitFullscreenChip)

        val exited = helper.exitFullscreen(entered)
        assertFalse(exited.isFullscreen)
        assertFalse(exited.showExitFullscreenChip)

        val compact = helper.toggleCompactLayout(exited)
        assertTrue(compact.isCompactLayout)
        assertTrue(compact.shouldUseCompactChrome)

        val narrowSystem = helper.onSystemWindowWidthChanged(exited, widthDp = 412, inPictureInPicture = false)
        assertTrue(narrowSystem.isWindowCompactBySystem)
        assertTrue(narrowSystem.shouldUseCompactChrome)
    }

    @Test
    fun `renderer recovery helper handles crashes, crash loop cap, background deferral, and reset`() {
        val messages = com.akash.desktopbrowser.viewmodel.RendererTerminationMessages(
            crashedMessage = "crashed",
            oomKilledMessage = "oom",
            crashLoopMessage = "loop"
        )
        val initialTab = com.akash.desktopbrowser.model.BrowserTab(
            url = "https://example.com",
            isLoading = true,
            isRendererUnresponsive = true
        )

        // First foreground crash offers normal crash message and increments crash count
        val firstCrash = com.akash.desktopbrowser.viewmodel.RendererRecoveryStateHelper.onRendererTerminated(
            tab = initialTab,
            didCrash = true,
            isActivityForeground = true,
            messages = messages
        )
        assertEquals(1, firstCrash.consecutiveRendererCrashes)
        assertEquals("crashed", firstCrash.rendererTerminatedMessage)
        assertFalse(firstCrash.isLoading)
        assertFalse(firstCrash.isRendererUnresponsive)
        assertFalse(firstCrash.pendingRendererRecovery)

        // Second consecutive crash enters crash-loop guard
        val secondCrash = com.akash.desktopbrowser.viewmodel.RendererRecoveryStateHelper.onRendererTerminated(
            tab = firstCrash,
            didCrash = true,
            isActivityForeground = true,
            messages = messages
        )
        assertEquals(2, secondCrash.consecutiveRendererCrashes)
        assertEquals("loop", secondCrash.rendererTerminatedMessage)
        assertFalse(secondCrash.pendingRendererRecovery)

        // Successful page finish clears crash loop counter and error state
        val recovered = com.akash.desktopbrowser.viewmodel.RendererRecoveryStateHelper.onPageFinishedSuccessfully(secondCrash)
        assertEquals(0, recovered.consecutiveRendererCrashes)
        assertEquals(null, recovered.rendererTerminatedMessage)
        assertFalse(recovered.pendingRendererRecovery)

        // Background OOM termination defers recovery until foreground resume without incrementing crash loop counter
        val bgKilled = com.akash.desktopbrowser.viewmodel.RendererRecoveryStateHelper.onRendererTerminated(
            tab = recovered,
            didCrash = false,
            isActivityForeground = false,
            messages = messages
        )
        assertEquals(0, bgKilled.consecutiveRendererCrashes)
        assertEquals("oom", bgKilled.rendererTerminatedMessage)
        assertTrue(bgKilled.pendingRendererRecovery)

        // Manual reload clears banners and increments webViewGeneration so Compose recreates AndroidView
        val manualReload = com.akash.desktopbrowser.viewmodel.RendererRecoveryStateHelper.clearForManualReload(bgKilled)
        assertEquals(1, manualReload.webViewGeneration)
        assertEquals(null, manualReload.rendererTerminatedMessage)
        assertFalse(manualReload.isRendererUnresponsive)
        assertFalse(manualReload.pendingRendererRecovery)

        // Default BrowserSettings keeps hardware rendering unless Compatibility Rendering is toggled
        val defaults = BrowserSettings()
        assertFalse(defaults.webViewSoftwareRendering)
        assertTrue(defaults.copy(webViewSoftwareRendering = true).webViewSoftwareRendering)
    }
}
