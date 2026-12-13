package com.akash.desktopbrowser.adblock

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import com.akash.desktopbrowser.data.BrowserDatabase
import com.akash.desktopbrowser.data.BrowserSettingsDataStore
import com.akash.desktopbrowser.data.FilterListEntity
import com.akash.desktopbrowser.security.SecurityUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class TabAdBlockStats(
    val blockedCount: Int = 0,
    val blockedDomains: Map<String, Int> = emptyMap()
)

class AdBlockManager(private val context: Context) {

    private val dao = BrowserDatabase.getInstance(context).browserDao()
    private val settingsStore = BrowserSettingsDataStore(context)
    private val ruleEngine = AdBlockRuleEngine()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val compiledIndex = AtomicReference(buildDefaultSeedIndex())
    private val allowlistedHosts = ConcurrentHashMap.newKeySet<String>()

    private val _tabStats = MutableStateFlow<Map<String, TabAdBlockStats>>(emptyMap())
    val tabStats: StateFlow<Map<String, TabAdBlockStats>> = _tabStats.asStateFlow()

    private val _isUpdatingFilters = MutableStateFlow(false)
    val isUpdatingFilters: StateFlow<Boolean> = _isUpdatingFilters.asStateFlow()

    private val _loadedRuleCount = MutableStateFlow(compiledIndex.get().totalRuleCount)
    val loadedRuleCount: StateFlow<Int> = _loadedRuleCount.asStateFlow()

    private val cacheFile: File
        get() = File(context.filesDir, "adblock_compiled_cache_v1.dat")

    private val rawFilterDir: File
        get() = File(context.filesDir, "adblock_lists").apply { mkdirs() }

    init {
        scope.launch {
            seedDefaultFilterListsIfNeeded()
            loadCachedOrCompileOnBackground()
            dao.observeSiteControls().collect { controls ->
                allowlistedHosts.clear()
                controls.filter { !it.adBlockEnabled }.forEach { allowlistedHosts.add(it.host.lowercase()) }
            }
        }
    }

    private suspend fun seedDefaultFilterListsIfNeeded() {
        if (dao.getAllFilterLists().isEmpty()) {
            dao.upsertFilterLists(DEFAULT_FILTER_LISTS)
        }
    }

    private suspend fun loadCachedOrCompileOnBackground() = withContext(Dispatchers.IO) {
        val loaded = if (cacheFile.exists() && cacheFile.length() > 0L) {
            cacheFile.inputStream().use { ruleEngine.deserializeCache(it) }
        } else {
            null
        }

        if (loaded != null && loaded.totalRuleCount > 0) {
            val settings = settingsStore.settingsFlow.first()
            val mergedWithCustom = if (settings.customAdBlockRules.isNotBlank()) {
                recompileFromDiskAndCustom(settings.customAdBlockRules)
            } else {
                loaded
            }
            compiledIndex.set(mergedWithCustom)
            _loadedRuleCount.value = mergedWithCustom.totalRuleCount
        } else {
            val compiled = recompileFromDiskAndCustom(settingsStore.settingsFlow.first().customAdBlockRules)
            compiledIndex.set(compiled)
            _loadedRuleCount.value = compiled.totalRuleCount
        }
    }

    fun isSiteAllowlisted(pageHost: String): Boolean {
        val clean = pageHost.lowercase()
        if (clean.isEmpty()) return false
        return allowlistedHosts.any { clean == it || clean.endsWith(".$it") }
    }

    fun shouldInterceptAndBlock(
        tabId: String,
        isIncognito: Boolean,
        adBlockGloballyEnabled: Boolean,
        request: WebResourceRequest,
        pageHost: String
    ): WebResourceResponse? {
        if (!adBlockGloballyEnabled) return null
        if (!request.isForMainFrame && isSiteAllowlisted(pageHost)) return null

        val url = request.url.toString()
        val reqHost = request.url.host?.lowercase() ?: return null
        val resourceType = inferResourceType(url, request)

        val blocked = ruleEngine.shouldBlock(
            index = compiledIndex.get(),
            requestUrl = url,
            requestHost = reqHost,
            pageHost = pageHost,
            isMainFrame = request.isForMainFrame,
            resourceType = resourceType
        )

        if (!blocked) return null

        // Record per-tab stats strictly in memory (Incognito also uses ad blocker, never writes stats to disk)
        recordBlockedHit(tabId, reqHost, isIncognito)
        return emptyBlockedResponse()
    }

    fun buildCosmeticCss(pageHost: String, adBlockGloballyEnabled: Boolean): String {
        if (!adBlockGloballyEnabled || pageHost.isBlank() || isSiteAllowlisted(pageHost)) {
            return ""
        }
        return ruleEngine.buildCosmeticCssForDomain(compiledIndex.get(), pageHost)
    }

    fun buildCosmeticInjectionScript(pageHost: String, adBlockGloballyEnabled: Boolean): String? {
        val css = buildCosmeticCss(pageHost, adBlockGloballyEnabled)
        if (css.isBlank()) return null
        val escapedCss = css
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("$", "\\$")
        return """
            (function() {
              try {
                var id = 'akash-cosmetic-filter-style';
                var style = document.getElementById(id);
                if (!style) {
                  style = document.createElement('style');
                  style.id = id;
                  (document.head || document.documentElement).appendChild(style);
                }
                style.textContent = `$escapedCss`;
              } catch (e) {}
            })();
        """.trimIndent()
    }

    fun resetTabStats(tabId: String) {
        _tabStats.value = _tabStats.value + (tabId to TabAdBlockStats())
    }

    fun clearTab(tabId: String) {
        _tabStats.value = _tabStats.value - tabId
    }

    suspend fun refreshAllFilterLists(): Result<Int> = withContext(Dispatchers.IO) {
        _isUpdatingFilters.value = true
        try {
            seedDefaultFilterListsIfNeeded()
            val settings = settingsStore.settingsFlow.first()
            val dbLists = dao.getAllFilterLists().filter { it.enabled }.toMutableList()

            val customUrls = settings.customFilterListUrls
                .lines()
                .map { it.trim() }
                .filter { SecurityUtils.isHttpsUrl(it) }

            customUrls.forEachIndexed { idx, url ->
                if (dbLists.none { it.url == url }) {
                    dbLists.add(
                        FilterListEntity(
                            id = "custom_$idx",
                            name = "Custom List ${idx + 1}",
                            url = url,
                            enabled = true
                        )
                    )
                }
            }

            var updatedAny = false
            dbLists.forEach { list ->
                if (!SecurityUtils.isHttpsUrl(list.url)) return@forEach
                val text = downloadListText(list.url)
                if (!text.isNullOrBlank()) {
                    val out = File(rawFilterDir, "${list.id}.txt")
                    val tmp = File(rawFilterDir, "${list.id}.txt.tmp")
                    tmp.writeText(text)
                    if (!tmp.renameTo(out)) {
                        out.writeText(text)
                        tmp.delete()
                    }
                    val lineCount = text.lineSequence().count {
                        val t = it.trim()
                        t.isNotEmpty() && !t.startsWith("!") && !t.startsWith("[")
                    }
                    dao.upsertFilterList(
                        list.copy(
                            ruleCount = lineCount,
                            lastUpdatedMs = System.currentTimeMillis()
                        )
                    )
                    updatedAny = true
                }
            }

            val recompiled = recompileFromDiskAndCustom(settings.customAdBlockRules)
            if (recompiled.totalRuleCount > 0) {
                compiledIndex.set(recompiled)
                _loadedRuleCount.value = recompiled.totalRuleCount
                writeCompiledCacheAtomically(recompiled)
            }

            val now = System.currentTimeMillis()
            if (updatedAny) {
                settingsStore.updateFilterLastUpdatedTimestamp(now)
            }
            Result.success(recompiled.totalRuleCount)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isUpdatingFilters.value = false
        }
    }

    suspend fun reloadCustomRules(customRulesText: String) = withContext(Dispatchers.IO) {
        val recompiled = recompileFromDiskAndCustom(customRulesText)
        compiledIndex.set(recompiled)
        _loadedRuleCount.value = recompiled.totalRuleCount
        writeCompiledCacheAtomically(recompiled)
    }

    private fun writeCompiledCacheAtomically(index: CompiledAdBlockIndex) {
        val tmp = File(context.filesDir, "adblock_compiled_cache_v1.dat.tmp")
        tmp.outputStream().use { ruleEngine.serializeCache(index, it) }
        if (!tmp.renameTo(cacheFile)) {
            cacheFile.outputStream().use { ruleEngine.serializeCache(index, it) }
            tmp.delete()
        }
    }

    private fun recompileFromDiskAndCustom(customRulesText: String): CompiledAdBlockIndex {
        val fileLines = sequence {
            yieldAll(BUILTIN_SEED_RULES)
            rawFilterDir.listFiles()?.filter { it.isFile && it.extension == "txt" }?.forEach { file ->
                file.bufferedReader().useLines { lines ->
                    for (line in lines) yield(line)
                }
            }
        }
        return ruleEngine.compileLines(
            lines = fileLines,
            customUserLines = customRulesText.lineSequence()
        )
    }

    private fun downloadListText(url: String): String? {
        if (!SecurityUtils.isHttpsUrl(url)) return null
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AkashDesktopBrowser/2.0")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body ?: return null
                val contentLength = body.contentLength()
                if (contentLength > SecurityUtils.MAX_FILTER_LIST_BYTES) return null

                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                body.byteStream().use { inp ->
                    while (true) {
                        val read = inp.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > SecurityUtils.MAX_FILTER_LIST_BYTES) return null
                        out.write(buf, 0, read)
                    }
                }
                val text = out.toString(Charsets.UTF_8.name())
                val prefix = text.trimStart().take(32)
                if (prefix.startsWith("<!doctype", ignoreCase = true) ||
                    prefix.startsWith("<html", ignoreCase = true)
                ) {
                    return null
                }
                text
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun recordBlockedHit(tabId: String, host: String, @Suppress("UNUSED_PARAMETER") isIncognito: Boolean) {
        val currentMap = _tabStats.value
        val existing = currentMap[tabId] ?: TabAdBlockStats()
        val updatedDomains = existing.blockedDomains.toMutableMap()
        updatedDomains[host] = (updatedDomains[host] ?: 0) + 1
        _tabStats.value = currentMap + (
            tabId to existing.copy(
                blockedCount = existing.blockedCount + 1,
                blockedDomains = updatedDomains
            )
        )
    }

    private fun inferResourceType(url: String, request: WebResourceRequest): RequestResourceType {
        if (request.isForMainFrame) return RequestResourceType.DOCUMENT
        val lower = url.substringBefore('?').lowercase()
        val accept = request.requestHeaders["Accept"]?.lowercase().orEmpty()
        return when {
            lower.endsWith(".js") || accept.contains("javascript") -> RequestResourceType.SCRIPT
            lower.endsWith(".css") || accept.contains("text/css") -> RequestResourceType.STYLESHEET
            lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".svg") ||
                accept.contains("image/") -> RequestResourceType.IMAGE
            accept.contains("application/json") || lower.contains("/api/") -> RequestResourceType.XHR
            lower.endsWith(".html") || lower.endsWith(".htm") -> RequestResourceType.SUBDOCUMENT
            else -> RequestResourceType.OTHER
        }
    }

    private fun buildDefaultSeedIndex(): CompiledAdBlockIndex =
        ruleEngine.compileLines(BUILTIN_SEED_RULES.asSequence())

    private fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            mapOf("Access-Control-Allow-Origin" to "*"),
            ByteArrayInputStream(ByteArray(0))
        )

    companion object {
        val DEFAULT_FILTER_LISTS = listOf(
            FilterListEntity(
                id = "easylist",
                name = "EasyList",
                url = "https://easylist.to/easylist/easylist.txt",
                enabled = true
            ),
            FilterListEntity(
                id = "easyprivacy",
                name = "EasyPrivacy",
                url = "https://easylist.to/easylist/easyprivacy.txt",
                enabled = true
            ),
            FilterListEntity(
                id = "ublock_filters",
                name = "uBlock filters",
                url = "https://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt",
                enabled = true
            ),
            FilterListEntity(
                id = "adguard_base",
                name = "AdGuard Base",
                url = "https://filters.adtidy.org/extension/ublock/filters/2.txt",
                enabled = true
            ),
            FilterListEntity(
                id = "peter_lowe",
                name = "Peter Lowe's Ad & Tracking Server List",
                url = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0",
                enabled = true
            )
        )

        private val BUILTIN_SEED_RULES = listOf(
            "||doubleclick.net^",
            "||googlesyndication.com^",
            "||googleadservices.com^",
            "||adservice.google.com^",
            "||ads.pubmatic.com^",
            "||adnxs.com^",
            "||criteo.com^",
            "||outbrain.com^",
            "||taboola.com^",
            "||scorecardresearch.com^",
            "||quantserve.com^",
            "||moatads.com^",
            "||amazon-adsystem.com^",
            "||adsrvr.org^",
            "||rubiconproject.com^",
            "||openx.net^",
            "||casalemedia.com^",
            "||adcolony.com^",
            "||applovin.com^",
            "||chartboost.com^",
            "||facebook.com/tr^\$third-party",
            "||google-analytics.com^\$third-party",
            "||googletagmanager.com^\$third-party",
            "||hotjar.com^\$third-party",
            "||mixpanel.com^\$third-party",
            "||segment.io^\$third-party",
            "##.adsbygoogle",
            "##.ad-banner",
            "##[data-ad-slot]",
            "##.sponsored-content"
        )
    }
}
