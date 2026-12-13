package com.akash.desktopbrowser.extension

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.akash.desktopbrowser.data.BrowserDatabase
import com.akash.desktopbrowser.data.InstalledAddonEntity
import com.akash.desktopbrowser.data.UserscriptEntity
import com.akash.desktopbrowser.security.SecureVault
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.security.VerifiedXpiInspection
import com.akash.desktopbrowser.security.ZipSecurityHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class PendingUserscriptInstall(
    val source: String,
    val metadata: ParsedUserscriptMetadata,
    val updateUrl: String
)

data class PendingUserscriptUpdate(
    val existing: UserscriptEntity,
    val candidate: PendingUserscriptInstall,
    val diffSummary: String
)

data class FirefoxAddonCatalogItem(
    val id: String,
    val slug: String,
    val name: String,
    val summary: String,
    val version: String,
    val permissions: List<String>,
    val homepageUrl: String,
    val downloadUrl: String = ""
)

class ExtensionManager(private val context: Context) {

    private val dao = BrowserDatabase.getInstance(context).browserDao()
    private val legacyGmPrefs = context.getSharedPreferences("akash_gm_storage", Context.MODE_PRIVATE)
    private val gmVault = SecureVault(context, "akash_gm_storage_secure")
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val approvedConnectHosts = ConcurrentHashMap<String, MutableSet<String>>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val requireCacheDir: File
        get() = File(context.filesDir, "userscript_requires").apply { mkdirs() }

    val userscriptsFlow: Flow<List<UserscriptEntity>> = dao.observeUserscripts()
    val installedAddonsFlow: Flow<List<InstalledAddonEntity>> = dao.observeInstalledAddons()

    @Volatile
    private var cachedScripts: List<UserscriptEntity> = emptyList()

    init {
        scope.launch {
            migrateLegacyGmPrefsIfPresent()
            dao.observeUserscripts().collect { scripts ->
                cachedScripts = scripts
            }
        }
    }

    private fun migrateLegacyGmPrefsIfPresent() {
        val legacyEntries = legacyGmPrefs.all
        if (legacyEntries.isEmpty()) return
        legacyEntries.forEach { (k, v) ->
            if (v is String && gmVault.getString(k) == null) {
                gmVault.putString(k, v)
            }
        }
        legacyGmPrefs.edit().clear().apply()
    }

    fun isUserscriptUrl(url: String): Boolean {
        val withoutQuery = url.substringBefore('?').substringBefore('#')
        return withoutQuery.endsWith(".user.js", ignoreCase = true)
    }

    suspend fun fetchUserscriptFromUrl(url: String): Result<PendingUserscriptInstall> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(SecurityUtils.isHttpsUrl(url)) {
                    "Remote userscripts must use an HTTPS URL for security."
                }
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AkashDesktopBrowser/2.0")
                    .build()
                val source = httpClient.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code} fetching userscript")
                    readBoundedText(res, SecurityUtils.MAX_USERSCRIPT_BYTES)
                }
                require(source.isNotBlank()) { "Empty userscript response" }
                val fallback = Uri.parse(url).lastPathSegment?.removeSuffix(".user.js") ?: "Userscript"
                val meta = UserscriptMetadataParser.parse(source, fallbackName = fallback)
                PendingUserscriptInstall(
                    source = source,
                    metadata = meta,
                    updateUrl = meta.updateUrl.takeIf { SecurityUtils.isHttpsUrl(it) } ?: url
                )
            }
        }

    suspend fun readUserscriptFromUri(uri: Uri): Result<PendingUserscriptInstall> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = context.contentResolver.openInputStream(uri)?.use { stream ->
                    readStreamBounded(stream, SecurityUtils.MAX_USERSCRIPT_BYTES)
                } ?: error("Unable to open selected userscript file")
                val meta = UserscriptMetadataParser.parse(source)
                PendingUserscriptInstall(
                    source = source,
                    metadata = meta,
                    updateUrl = meta.updateUrl
                )
            }
        }

    fun prepareUserscriptFromCode(source: String): PendingUserscriptInstall {
        require(source.toByteArray(Charsets.UTF_8).size <= SecurityUtils.MAX_USERSCRIPT_BYTES) {
            "Userscript source exceeds 2 MB limit"
        }
        val meta = UserscriptMetadataParser.parse(source)
        return PendingUserscriptInstall(
            source = source,
            metadata = meta,
            updateUrl = meta.updateUrl
        )
    }

    suspend fun installUserscript(pending: PendingUserscriptInstall, existingId: String? = null): UserscriptEntity =
        withContext(Dispatchers.IO) {
            val meta = pending.metadata
            meta.requires.forEach { reqUrl ->
                cacheRequiredLibrary(reqUrl)
            }
            val entity = UserscriptEntity(
                id = existingId ?: "us_${UUID.randomUUID()}",
                name = meta.name,
                namespace = meta.namespace,
                version = meta.version,
                description = meta.description,
                source = pending.source,
                enabled = true,
                matches = meta.matches.joinToString("\n"),
                excludes = meta.excludes.joinToString("\n"),
                runAt = meta.runAt,
                grants = meta.grants.joinToString("\n"),
                requires = meta.requires.joinToString("\n"),
                connects = meta.connects.joinToString("\n"),
                updateUrl = pending.updateUrl,
                installedAt = System.currentTimeMillis()
            )
            dao.upsertUserscript(entity)
            entity
        }

    suspend fun setUserscriptEnabled(script: UserscriptEntity, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            dao.upsertUserscript(script.copy(enabled = enabled))
        }

    suspend fun deleteUserscript(id: String) = withContext(Dispatchers.IO) {
        approvedConnectHosts.remove(id)
        dao.deleteUserscript(id)
    }

    /**
     * Checks remote HTTPS update URLs and returns pending updates with a line diff summary
     * instead of silently overwriting installed userscripts.
     */
    suspend fun checkForUserscriptUpdates(): Result<List<PendingUserscriptUpdate>> = withContext(Dispatchers.IO) {
        runCatching {
            val scripts = dao.getAllUserscripts().filter { SecurityUtils.isHttpsUrl(it.updateUrl) }
            val candidates = mutableListOf<PendingUserscriptUpdate>()
            scripts.forEach { script ->
                fetchUserscriptFromUrl(script.updateUrl).onSuccess { candidate ->
                    if (candidate.metadata.version != script.version || candidate.source != script.source) {
                        candidates.add(
                            PendingUserscriptUpdate(
                                existing = script,
                                candidate = candidate,
                                diffSummary = buildDiffSummary(
                                    oldVersion = script.version,
                                    newVersion = candidate.metadata.version,
                                    oldSource = script.source,
                                    newSource = candidate.source,
                                    oldGrants = script.grants.lines().filter { it.isNotBlank() },
                                    newGrants = candidate.metadata.grants
                                )
                            )
                        )
                    }
                }
            }
            candidates
        }
    }

    suspend fun approveUserscriptUpdate(update: PendingUserscriptUpdate): UserscriptEntity =
        installUserscript(update.candidate, existingId = update.existing.id)

    fun hasMatchingEnabledScripts(url: String): Boolean =
        getMatchingScripts(url, runAt = null).isNotEmpty()

    fun getMatchingScripts(url: String, runAt: String? = null): List<UserscriptEntity> {
        return cachedScripts.filter { script ->
            script.enabled &&
                (runAt == null || script.runAt == runAt) &&
                UserscriptMetadataParser.matchesUrl(
                    url = url,
                    matches = script.matches.lines().filter { it.isNotBlank() },
                    excludes = script.excludes.lines().filter { it.isNotBlank() }
                )
        }
    }

    fun buildWrappedInjectionJs(
        script: UserscriptEntity,
        bridgeToken: String,
        expectedOrigin: String = ""
    ): String {
        val grants = script.grants.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val requiresCode = script.requires.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { url ->
                val f = File(requireCacheDir, "${url.hashCode()}.js")
                if (f.exists()) f.readText() else null
            }
            .joinToString("\n")

        val infoJson = JSONObject().apply {
            put("scriptHandler", "Akash TamperBridge")
            put("version", "2.0.0")
            put(
                "script",
                JSONObject().apply {
                    put("name", script.name)
                    put("namespace", script.namespace)
                    put("version", script.version)
                    put("description", script.description)
                    put("run-at", script.runAt)
                    put("grants", JSONArray(grants.toList()))
                }
            )
        }.toString()

        val idLit = JSONObject.quote(script.id)
        val tokenLit = JSONObject.quote(bridgeToken)
        val originLit = JSONObject.quote(expectedOrigin)
        val usesUnsafe = "unsafeWindow" in grants

        return """
            (function() {
              try {
                if (window.top !== window.self) return;
                var __expOrigin = $originLit;
                if (__expOrigin && window.location && window.location.origin && window.location.origin !== __expOrigin) return;
                var __sid = $idLit;
                var __tok = $tokenLit;
                var GM_info = $infoJson;
                var __cbMap = window.__akashGmCallbacks || (window.__akashGmCallbacks = {});
                var GM_addStyle = function(css) {
                  var s = document.createElement('style');
                  s.textContent = String(css || '');
                  (document.head || document.documentElement).appendChild(s);
                  return s;
                };
                var GM_getValue = function(k, defVal) {
                  if (!window.AkashGmBridge) return defVal;
                  var raw = window.AkashGmBridge.gmGetValue(__tok, __sid, String(k));
                  if (raw === null || raw === undefined || raw === "__AKASH_UNSET__") return defVal;
                  try { return JSON.parse(raw); } catch(e) { return raw; }
                };
                var GM_setValue = function(k, v) {
                  if (!window.AkashGmBridge) return;
                  var serialized = JSON.stringify(v === undefined ? null : v);
                  window.AkashGmBridge.gmSetValue(__tok, __sid, String(k), serialized || "null");
                };
                var GM_deleteValue = function(k) {
                  if (window.AkashGmBridge) window.AkashGmBridge.gmDeleteValue(__tok, __sid, String(k));
                };
                var GM_listValues = function() {
                  if (!window.AkashGmBridge) return [];
                  try { return JSON.parse(window.AkashGmBridge.gmListValues(__tok, __sid)); } catch(e) { return []; }
                };
                var GM_openInTab = function(url, openInBg) {
                  if (window.AkashGmBridge) window.AkashGmBridge.gmOpenInTab(__tok, __sid, String(url), !!openInBg);
                };
                var GM_setClipboard = function(text) {
                  if (window.AkashGmBridge) window.AkashGmBridge.gmSetClipboard(__tok, __sid, String(text || ''));
                };
                var GM_notification = function(detailsOrText, title) {
                  if (!window.AkashGmBridge) return;
                  var text = typeof detailsOrText === 'string' ? detailsOrText : (detailsOrText && detailsOrText.text) || '';
                  var hdr = title || (typeof detailsOrText === 'object' && detailsOrText && detailsOrText.title) || GM_info.script.name;
                  window.AkashGmBridge.gmNotification(__tok, __sid, String(hdr), String(text));
                };
                var GM_xmlhttpRequest = function(details) {
                  if (!window.AkashGmBridge || !details || !details.url) return;
                  var reqId = 'xhr_' + Math.random().toString(36).slice(2);
                  __cbMap[reqId] = details;
                  window.AkashGmBridge.gmXmlHttpRequest(__tok, __sid, reqId, JSON.stringify({
                    url: details.url,
                    method: details.method || 'GET',
                    headers: details.headers || {},
                    data: details.data || null
                  }));
                };
                var unsafeWindow = ${if (usesUnsafe) "window" else "Object.create(window)"};
                var window = unsafeWindow;
                $requiresCode
                ${script.source}
              } catch (err) {
                console.error('[AKASH Userscript Error]', err);
              }
            })();
        """.trimIndent()
    }

    fun attachGmBridge(
        webView: WebView,
        bridgeToken: String,
        mainFrameUrlProvider: () -> String,
        onConnectConfirm: (scriptName: String, scriptId: String, targetHost: String, onDecision: (Boolean) -> Unit) -> Unit = { _, _, _, cb -> cb(false) },
        onOpenTab: (String) -> Unit,
        onNotify: (String) -> Unit
    ) {
        webView.addJavascriptInterface(
            AkashGmJsBridge(
                context = context,
                webView = webView,
                expectedToken = bridgeToken,
                httpClient = httpClient,
                vault = gmVault,
                mainHandler = mainHandler,
                mainFrameUrlProvider = mainFrameUrlProvider,
                approvedHostsLookup = { sid -> approvedConnectHosts[sid]?.toSet().orEmpty() },
                approveHostForScript = { sid, host ->
                    approvedConnectHosts.getOrPut(sid) { ConcurrentHashMap.newKeySet() }.add(host.lowercase())
                },
                onConnectConfirm = onConnectConfirm,
                onOpenTab = onOpenTab,
                onNotify = onNotify,
                scriptLookup = { sid -> cachedScripts.firstOrNull { it.id == sid } }
            ),
            "AkashGmBridge"
        )
    }

    // --- Firefox Add-ons (AMO API & catalog, origin-pinned & XPI signature verified) ---

    fun getCuratedFirefoxAddons(): List<FirefoxAddonCatalogItem> = listOf(
        FirefoxAddonCatalogItem(
            id = "uBlock0@raymondhill.net",
            slug = "ublock-origin",
            name = "uBlock Origin",
            summary = "Efficient wide-spectrum content blocker powered by EasyList, EasyPrivacy, and custom filters.",
            version = "1.61.2",
            permissions = listOf("Access your data for all websites", "Block network requests", "Access browser tabs"),
            homepageUrl = "https://addons.mozilla.org/en-US/android/addon/ublock-origin/"
        ),
        FirefoxAddonCatalogItem(
            id = "addon@darkreader.org",
            slug = "darkreader",
            name = "Dark Reader",
            summary = "Dark mode for every website with brightness, contrast, and sepia controls.",
            version = "4.9.96",
            permissions = listOf("Access your data for all websites", "Input data to the clipboard"),
            homepageUrl = "https://addons.mozilla.org/en-US/android/addon/darkreader/"
        ),
        FirefoxAddonCatalogItem(
            id = "{446900e4-71c2-419f-a6a7-df9c091e268b}",
            slug = "bitwarden-password-manager",
            name = "Bitwarden Password Manager",
            summary = "Free and open-source password manager with encrypted vault sync.",
            version = "2025.2.0",
            permissions = listOf("Access your data for all websites", "Access browser tabs", "Modify clipboard"),
            homepageUrl = "https://addons.mozilla.org/en-US/android/addon/bitwarden-password-manager/"
        ),
        FirefoxAddonCatalogItem(
            id = "jid1-MnnxcxisBPnSXQ@jetpack",
            slug = "privacy-badger17",
            name = "Privacy Badger",
            summary = "Automatically learns to block invisible trackers and spying scripts.",
            version = "2024.7.17",
            permissions = listOf("Access your data for all websites", "Access browser tabs"),
            homepageUrl = "https://addons.mozilla.org/en-US/android/addon/privacy-badger17/"
        ),
        FirefoxAddonCatalogItem(
            id = "sponsorBlocker@ajay.app",
            slug = "sponsorblock",
            name = "SponsorBlock for YouTube",
            summary = "Skip sponsored segments, intros, and reminders in YouTube videos.",
            version = "5.10",
            permissions = listOf("Access your data for youtube.com", "Store local settings"),
            homepageUrl = "https://addons.mozilla.org/en-US/android/addon/sponsorblock/"
        )
    )

    suspend fun searchMozillaAddons(query: String): Result<List<FirefoxAddonCatalogItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = query.trim()
                if (clean.isEmpty()) return@runCatching getCuratedFirefoxAddons()
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = "https://addons.mozilla.org/api/v5/addons/search/?q=$encoded&app=android&type=extension&page_size=12"
                require(SecurityUtils.isMozillaAddonOrigin(url))
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AkashDesktopBrowser/2.0")
                    .build()
                val jsonText = httpClient.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) error("AMO API HTTP ${res.code}")
                    readBoundedText(res, SecurityUtils.MAX_USERSCRIPT_BYTES)
                }
                val root = JSONObject(jsonText)
                val results = root.optJSONArray("results") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val guid = item.optString("guid").ifBlank { item.optString("slug") }
                        val name = extractLocalizedString(item.opt("name"), item.optString("slug"))
                        val summary = extractLocalizedString(item.opt("summary"), "")
                        val currentVer = item.optJSONObject("current_version")
                        val version = currentVer?.optString("version").orEmpty().ifBlank { "1.0" }
                        val fileObj = currentVer?.optJSONObject("file")
                        val permsArr = fileObj?.optJSONArray("permissions")
                        val perms = buildList {
                            if (permsArr != null) {
                                for (p in 0 until permsArr.length()) {
                                    add(permsArr.optString(p))
                                }
                            }
                        }
                        val homeUrl = item.optString("url")
                        val dlUrl = fileObj?.optString("url").orEmpty()
                        add(
                            FirefoxAddonCatalogItem(
                                id = guid,
                                slug = item.optString("slug"),
                                name = name,
                                summary = summary,
                                version = version,
                                permissions = perms.ifEmpty { listOf("Standard WebExtension API access") },
                                homepageUrl = if (SecurityUtils.isMozillaAddonOrigin(homeUrl)) homeUrl else "",
                                downloadUrl = if (SecurityUtils.isMozillaAddonOrigin(dlUrl)) dlUrl else ""
                            )
                        )
                    }
                }
            }
        }

    suspend fun installFirefoxAddon(item: FirefoxAddonCatalogItem) = withContext(Dispatchers.IO) {
        require(item.homepageUrl.isBlank() || SecurityUtils.isMozillaAddonOrigin(item.homepageUrl)) {
            "Add-on homepage URL must belong to Mozilla Add-ons (addons.mozilla.org)."
        }
        require(item.downloadUrl.isBlank() || SecurityUtils.isMozillaAddonOrigin(item.downloadUrl)) {
            "Add-on download URL must belong to Mozilla Add-ons CDN."
        }
        dao.upsertInstalledAddon(
            InstalledAddonEntity(
                id = item.id,
                slug = item.slug,
                name = item.name,
                summary = item.summary,
                version = item.version,
                permissionsText = item.permissions.joinToString("\n"),
                homepageUrl = item.homepageUrl,
                enabled = true,
                installedAt = System.currentTimeMillis()
            )
        )
    }

    fun verifyXpiArchive(inputStream: InputStream): VerifiedXpiInspection =
        ZipSecurityHelper.inspectSignedXpiArchive(inputStream)

    suspend fun setAddonEnabled(addon: InstalledAddonEntity, enabled: Boolean) =
        withContext(Dispatchers.IO) {
            dao.upsertInstalledAddon(addon.copy(enabled = enabled))
        }

    suspend fun uninstallAddon(id: String) = withContext(Dispatchers.IO) {
        dao.deleteInstalledAddon(id)
    }

    private fun extractLocalizedString(raw: Any?, fallback: String): String {
        return when (raw) {
            is String -> raw
            is JSONObject -> raw.optString("en-US")
                .ifBlank {
                    val keys = raw.keys()
                    if (keys.hasNext()) raw.optString(keys.next()) else ""
                }
                .ifBlank { fallback }
            else -> fallback
        }
    }

    private fun cacheRequiredLibrary(url: String) {
        if (!SecurityUtils.isHttpsUrl(url)) return
        try {
            val out = File(requireCacheDir, "${url.hashCode()}.js")
            if (out.exists() && out.length() > 0L) return
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val code = readBoundedText(res, SecurityUtils.MAX_USERSCRIPT_BYTES)
                    if (code.isNotBlank()) {
                        out.writeText(code)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun readBoundedText(res: Response, maxBytes: Int): String {
        val len = res.body?.contentLength() ?: -1L
        if (len > maxBytes) {
            throw SecurityException("Response exceeds max size limit (${maxBytes / (1024 * 1024)} MB)")
        }
        val stream = res.body?.byteStream() ?: return ""
        return readStreamBounded(stream, maxBytes)
    }

    private fun readStreamBounded(stream: InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        stream.use { inp ->
            while (true) {
                val read = inp.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw SecurityException("Userscript exceeds max size limit (${maxBytes / (1024 * 1024)} MB)")
                }
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun buildDiffSummary(
        oldVersion: String,
        newVersion: String,
        oldSource: String,
        newSource: String,
        oldGrants: List<String>,
        newGrants: List<String>
    ): String {
        val oldLines = oldSource.lines()
        val newLines = newSource.lines()
        val addedLines = newLines.count { it !in oldLines }
        val removedLines = oldLines.count { it !in newLines }
        val newPermissions = newGrants.filter { it !in oldGrants }
        return buildString {
            appendLine("Version: $oldVersion -> $newVersion")
            appendLine("Changes: +$addedLines added / -$removedLines removed lines")
            if (newPermissions.isNotEmpty()) {
                appendLine("New permissions requested: ${newPermissions.joinToString()}")
            } else {
                appendLine("Permissions unchanged")
            }
        }.trim()
    }

    companion object {
        const val CHROME_EXTENSION_NOTICE =
            "Chrome Web Store extensions (.crx) are not supported on Android System WebView. Use the Firefox add-on version or install a Tampermonkey-compatible userscript (.user.js)."
    }
}

private class AkashGmJsBridge(
    private val context: Context,
    private val webView: WebView,
    private val expectedToken: String,
    private val httpClient: OkHttpClient,
    private val vault: SecureVault,
    private val mainHandler: Handler,
    private val mainFrameUrlProvider: () -> String,
    private val approvedHostsLookup: (String) -> Set<String>,
    private val approveHostForScript: (String, String) -> Unit,
    private val onConnectConfirm: (String, String, String, (Boolean) -> Unit) -> Unit,
    private val onOpenTab: (String) -> Unit,
    private val onNotify: (String) -> Unit,
    private val scriptLookup: (String) -> UserscriptEntity?
) {

    private fun authorizeCall(token: String, scriptId: String, requiredGrant: String? = null): UserscriptEntity? {
        if (token.isBlank() || token != expectedToken) return null
        if (scriptId.isBlank() || scriptId.length > 128) return null
        val script = scriptLookup(scriptId) ?: return null
        if (!script.enabled) return null

        val currentUrl = mainFrameUrlProvider()
        if (!SecurityUtils.isHttpOrHttpsUrl(currentUrl)) return null
        val originMatchesScript = UserscriptMetadataParser.matchesUrl(
            url = currentUrl,
            matches = script.matches.lines().filter { it.isNotBlank() },
            excludes = script.excludes.lines().filter { it.isNotBlank() }
        )
        if (!originMatchesScript) return null

        if (requiredGrant != null) {
            val grants = script.grants.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            if (grants.isNotEmpty() && requiredGrant !in grants) return null
        }
        return script
    }

    @JavascriptInterface
    fun gmGetValue(token: String, scriptId: String, key: String): String {
        if (key.isBlank() || key.length > 256) return "__AKASH_UNSET__"
        if (authorizeCall(token, scriptId, "GM_getValue") == null) return "__AKASH_UNSET__"
        return vault.getString("${scriptId}::$key", "__AKASH_UNSET__") ?: "__AKASH_UNSET__"
    }

    @JavascriptInterface
    fun gmSetValue(token: String, scriptId: String, key: String, serializedValue: String) {
        if (key.isBlank() || key.length > 256 || serializedValue.length > 1_048_576) return
        if (authorizeCall(token, scriptId, "GM_setValue") == null) return
        vault.putString("${scriptId}::$key", serializedValue)
    }

    @JavascriptInterface
    fun gmDeleteValue(token: String, scriptId: String, key: String) {
        if (key.isBlank() || key.length > 256) return
        if (authorizeCall(token, scriptId, "GM_deleteValue") == null) return
        vault.remove("${scriptId}::$key")
    }

    @JavascriptInterface
    fun gmListValues(token: String, scriptId: String): String {
        if (authorizeCall(token, scriptId, "GM_listValues") == null) return "[]"
        val keys = vault.keysWithPrefix("${scriptId}::")
        return JSONArray(keys).toString()
    }

    @JavascriptInterface
    fun gmOpenInTab(token: String, scriptId: String, url: String, @Suppress("UNUSED_PARAMETER") inBackground: Boolean) {
        if (url.length > SecurityUtils.MAX_URL_LENGTH) return
        if (authorizeCall(token, scriptId, "GM_openInTab") == null) return
        if (SecurityUtils.isHttpOrHttpsUrl(url)) {
            mainHandler.post { onOpenTab(url) }
        }
    }

    @JavascriptInterface
    fun gmSetClipboard(token: String, scriptId: String, text: String) {
        if (text.length > 262_144) return
        if (authorizeCall(token, scriptId, "GM_setClipboard") == null) return
        mainHandler.post {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Userscript Clipboard", text))
        }
    }

    @JavascriptInterface
    fun gmNotification(token: String, scriptId: String, title: String, text: String) {
        if (title.length > 256 || text.length > 2048) return
        if (authorizeCall(token, scriptId, "GM_notification") == null) return
        mainHandler.post { onNotify("$title: $text") }
    }

    @JavascriptInterface
    fun gmXmlHttpRequest(token: String, scriptId: String, reqId: String, detailsJson: String) {
        if (reqId.length > 128 || detailsJson.length > 1_048_576) return
        val script = authorizeCall(token, scriptId, "GM_xmlhttpRequest") ?: return
        val pageHost = SecurityUtils.extractHost(mainFrameUrlProvider())

        Thread {
            try {
                val obj = JSONObject(detailsJson)
                val targetUrl = obj.getString("url").trim()
                if (targetUrl.length > SecurityUtils.MAX_URL_LENGTH) {
                    dispatchXhrError(reqId, "Target URL exceeds allowed length")
                    return@Thread
                }
                if (!SecurityUtils.isHttpsUrl(targetUrl)) {
                    dispatchXhrError(reqId, "Blocked non-HTTPS GM_xmlhttpRequest URL")
                    return@Thread
                }
                val targetHost = SecurityUtils.extractHost(targetUrl)
                val declaredConnects = script.connects.lines().filter { it.isNotBlank() }
                val allowed = UserscriptMetadataParser.isConnectHostAllowed(
                    targetUrl = targetUrl,
                    pageHost = pageHost,
                    declaredConnects = declaredConnects,
                    approvedHosts = approvedHostsLookup(script.id)
                )
                if (!allowed) {
                    val userApproved = AtomicBoolean(false)
                    val latch = CountDownLatch(1)
                    mainHandler.post {
                        onConnectConfirm(script.name, script.id, targetHost) { granted ->
                            userApproved.set(granted)
                            latch.countDown()
                        }
                    }
                    latch.await(60, TimeUnit.SECONDS)
                    if (!userApproved.get()) {
                        dispatchXhrError(reqId, "Blocked undeclared @connect host: $targetHost")
                        return@Thread
                    }
                    approveHostForScript(script.id, targetHost)
                }

                val method = obj.optString("method", "GET").uppercase()
                if (method !in ALLOWED_METHODS) {
                    dispatchXhrError(reqId, "Unsupported HTTP method: $method")
                    return@Thread
                }
                val headersObj = obj.optJSONObject("headers")
                val dataStr = if (obj.isNull("data")) null else obj.optString("data")

                val builder = Request.Builder().url(targetUrl)
                if (headersObj != null) {
                    val keys = headersObj.keys()
                    while (keys.hasNext()) {
                        val h = keys.next()
                        if (h.length <= 128 && headersObj.optString(h).length <= 4096) {
                            builder.header(h, headersObj.optString(h))
                        }
                    }
                }
                val body = if (method == "POST" || method == "PUT" || method == "PATCH") {
                    (dataStr ?: "").toRequestBody("text/plain; charset=utf-8".toMediaTypeOrNull())
                } else null
                builder.method(method, body)

                httpClient.newCall(builder.build()).execute().use { res ->
                    val respText = res.body?.string().orEmpty().take(SecurityUtils.MAX_USERSCRIPT_BYTES)
                    val payload = JSONObject().apply {
                        put("status", res.code)
                        put("statusText", res.message)
                        put("responseText", respText)
                        put("finalUrl", res.request.url.toString())
                    }.toString()

                    val dispatchJs = """
                        (function() {
                          var map = window.__akashGmCallbacks;
                          if (map && map[${JSONObject.quote(reqId)}]) {
                            var d = map[${JSONObject.quote(reqId)}];
                            delete map[${JSONObject.quote(reqId)}];
                            if (typeof d.onload === 'function') d.onload($payload);
                          }
                        })();
                    """.trimIndent()
                    mainHandler.post { webView.evaluateJavascript(dispatchJs, null) }
                }
            } catch (e: Exception) {
                dispatchXhrError(reqId, e.message ?: "Request failed")
            }
        }.start()
    }

    private fun dispatchXhrError(reqId: String, message: String) {
        val errPayload = JSONObject().apply { put("error", message) }.toString()
        val dispatchJs = """
            (function() {
              var map = window.__akashGmCallbacks;
              if (map && map[${JSONObject.quote(reqId)}]) {
                var d = map[${JSONObject.quote(reqId)}];
                delete map[${JSONObject.quote(reqId)}];
                if (typeof d.onerror === 'function') d.onerror($errPayload);
              }
            })();
        """.trimIndent()
        mainHandler.post { webView.evaluateJavascript(dispatchJs, null) }
    }

    companion object {
        private val ALLOWED_METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
    }
}
