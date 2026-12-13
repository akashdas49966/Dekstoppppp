package com.akash.desktopbrowser.extension

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.documentfile.provider.DocumentFile
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.security.ZipSecurityHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedWebExtensionManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val permissions: List<String>,
    val hostPermissions: List<String>,
    val defaultPopup: String?,
    val optionsPage: String?,
    val openOptionsInTab: Boolean,
    val hasBackgroundScripts: Boolean,
    val contentScriptMatches: List<String>,
    val iconPath: String?
)

data class InstalledGeckoExtensionUi(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val enabled: Boolean,
    val isBuiltInSample: Boolean,
    val permissions: List<String>,
    val origins: List<String>,
    val hasPopup: Boolean,
    val hasOptionsPage: Boolean,
    val optionsPageUrl: String?,
    val openOptionsInTab: Boolean,
    val badgeText: String?,
    val actionTitle: String?,
    val iconBitmap: Bitmap?,
    val disabledReason: String?
)

data class ActiveExtensionPopupState(
    val extensionId: String,
    val extensionName: String,
    val iconBitmap: Bitmap?,
    val session: GeckoSession,
    val isOptionsPage: Boolean = false
)

data class ExtensionInstallPromptState(
    val extensionName: String,
    val permissions: List<String>,
    val origins: List<String>,
    val isUpdate: Boolean,
    val onDecision: (allow: Boolean, allowPrivate: Boolean) -> Unit
)

data class ExtensionRuntimeError(
    val id: String,
    val extensionId: String,
    val message: String,
    val timestampMs: Long
)

object ExtensionManifestParser {

    fun parseManifestJson(jsonText: String, fallbackName: String = "WebExtension"): ParsedWebExtensionManifest {
        val root = JSONObject(jsonText)
        val name = root.optString("name").ifBlank { fallbackName }
        val version = root.optString("version").ifBlank { "1.0.0" }
        val description = root.optString("description")

        val geckoId = root.optJSONObject("browser_specific_settings")
            ?.optJSONObject("gecko")
            ?.optString("id")
            .orEmpty()
            .ifBlank {
                root.optJSONObject("applications")
                    ?.optJSONObject("gecko")
                    ?.optString("id")
                    .orEmpty()
            }

        val perms = mutableListOf<String>()
        val hostPerms = mutableListOf<String>()
        val rawPerms = root.optJSONArray("permissions")
        if (rawPerms != null) {
            for (i in 0 until rawPerms.length()) {
                val entry = rawPerms.optString(i).trim()
                if (entry.isEmpty()) continue
                if (entry.contains("://") || entry == "<all_urls>") {
                    hostPerms.add(entry)
                } else {
                    perms.add(entry)
                }
            }
        }
        val rawHosts = root.optJSONArray("host_permissions")
        if (rawHosts != null) {
            for (i in 0 until rawHosts.length()) {
                val entry = rawHosts.optString(i).trim()
                if (entry.isNotEmpty()) hostPerms.add(entry)
            }
        }

        val actionObj = root.optJSONObject("browser_action")
            ?: root.optJSONObject("action")
            ?: root.optJSONObject("page_action")
        val defaultPopup = actionObj?.optString("default_popup")?.takeIf { it.isNotBlank() }

        val optionsUi = root.optJSONObject("options_ui")
        val optionsPage = optionsUi?.optString("page")?.takeIf { it.isNotBlank() }
            ?: root.optString("options_page").takeIf { it.isNotBlank() }
        val openOptionsInTab = optionsUi?.optBoolean("open_in_tab", false) ?: false

        val bg = root.optJSONObject("background")
        val hasBackground = bg != null && (
            bg.optJSONArray("scripts")?.length()?.let { it > 0 } == true ||
                bg.optString("page").isNotBlank() ||
                bg.optString("service_worker").isNotBlank()
            )

        val csMatches = mutableListOf<String>()
        val csArray = root.optJSONArray("content_scripts")
        if (csArray != null) {
            for (i in 0 until csArray.length()) {
                val matches = csArray.optJSONObject(i)?.optJSONArray("matches") ?: continue
                for (j in 0 until matches.length()) {
                    val m = matches.optString(j)
                    if (m.isNotBlank()) csMatches.add(m)
                }
            }
        }

        val iconsObj = root.optJSONObject("icons")
        val iconPath = iconsObj?.let { obj ->
            listOf("96", "64", "48", "32", "128", "16")
                .firstNotNullOfOrNull { k -> obj.optString(k).takeIf { it.isNotBlank() } }
                ?: obj.keys().asSequence().firstOrNull()?.let { k -> obj.optString(k).takeIf { it.isNotBlank() } }
        }

        return ParsedWebExtensionManifest(
            id = geckoId.ifBlank { name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "-") + "@local.ext" },
            name = name,
            version = version,
            description = description,
            permissions = perms.distinct(),
            hostPermissions = hostPerms.distinct(),
            defaultPopup = defaultPopup,
            optionsPage = optionsPage,
            openOptionsInTab = openOptionsInTab,
            hasBackgroundScripts = hasBackground,
            contentScriptMatches = csMatches.distinct(),
            iconPath = iconPath
        )
    }

    fun validateExtensionFileName(fileName: String): String? {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".crx") ->
                "Chrome Web Store (.crx) archives are not natively supported on Android. Install the Mozilla Firefox (.xpi) package, a compatible unpacked WebExtension folder, or a .user.js userscript."
            lower.endsWith(".xpi") || lower.endsWith(".zip") -> null
            else -> "Unsupported package format ($fileName). Select a Mozilla WebExtension (.xpi) or packaged WebExtension (.zip)."
        }
    }
}

class GeckoExtensionController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var runtime: GeckoRuntime? = null
    private var controller: WebExtensionController? = null

    private val extensionsById = ConcurrentHashMap<String, WebExtension>()
    private val actionsByExtensionId = ConcurrentHashMap<String, WebExtension.Action>()
    private val iconsByExtensionId = ConcurrentHashMap<String, Bitmap>()
    private val installedFlagsById = ConcurrentHashMap<String, Boolean>()

    private val _extensions = MutableStateFlow<List<InstalledGeckoExtensionUi>>(emptyList())
    val extensions: StateFlow<List<InstalledGeckoExtensionUi>> = _extensions.asStateFlow()

    private val _activePopup = MutableStateFlow<ActiveExtensionPopupState?>(null)
    val activePopup: StateFlow<ActiveExtensionPopupState?> = _activePopup.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<ExtensionInstallPromptState?>(null)
    val pendingInstallPrompt: StateFlow<ExtensionInstallPromptState?> = _pendingInstallPrompt.asStateFlow()

    private val _extensionErrors = MutableStateFlow<List<ExtensionRuntimeError>>(emptyList())
    val extensionErrors: StateFlow<List<ExtensionRuntimeError>> = _extensionErrors.asStateFlow()

    private val _isInstalling = MutableStateFlow(false)
    val isInstalling: StateFlow<Boolean> = _isInstalling.asStateFlow()

    var onOpenUrlInNewTab: ((url: String, isIncognito: Boolean) -> Unit)? = null
    var onCreateTabSession: ((url: String, active: Boolean) -> GeckoResult<GeckoSession>)? = null
    var onBridgeMessagePort: ((GeckoSession?, WebExtension.Port) -> Unit)? = null
    var onStatusToast: ((String) -> Unit)? = null

    private val internalPackageDir: File
        get() = File(context.filesDir, "gecko_extensions").apply { mkdirs() }

    private val globalActionDelegate = object : WebExtension.ActionDelegate {
        override fun onBrowserAction(
            extension: WebExtension,
            session: GeckoSession?,
            action: WebExtension.Action
        ) {
            if (extension.id == INTERNAL_ZOOM_EXTENSION_ID) return
            actionsByExtensionId[extension.id] = action
            resolveActionIcon(extension.id, action)
            rebuildUiList()
        }

        override fun onPageAction(
            extension: WebExtension,
            session: GeckoSession?,
            action: WebExtension.Action
        ) {
            if (extension.id == INTERNAL_ZOOM_EXTENSION_ID) return
            actionsByExtensionId[extension.id] = action
            resolveActionIcon(extension.id, action)
            rebuildUiList()
        }

        override fun onTogglePopup(
            extension: WebExtension,
            action: WebExtension.Action
        ): GeckoResult<GeckoSession>? {
            val current = _activePopup.value
            if (current != null && current.extensionId == extension.id && !current.isOptionsPage) {
                closeExtensionPopup()
                return GeckoResult.fromValue(null)
            }
            return openPopupSessionResult(extension)
        }

        override fun onOpenPopup(
            extension: WebExtension,
            action: WebExtension.Action
        ): GeckoResult<GeckoSession>? {
            return openPopupSessionResult(extension)
        }
    }

    private val sharedTabDelegate = object : WebExtension.TabDelegate {
        override fun onNewTab(
            source: WebExtension,
            createDetails: WebExtension.CreateTabDetails
        ): GeckoResult<GeckoSession>? {
            val targetUrl = createDetails.url ?: BrowserConstants.HOME_URL
            val creator = onCreateTabSession
            if (creator != null) {
                return creator(targetUrl, createDetails.active ?: true)
            }
            mainHandler.post {
                onOpenUrlInNewTab?.invoke(targetUrl, false)
            }
            return GeckoResult.fromValue(null)
        }

        override fun onOpenOptionsPage(source: WebExtension) {
            mainHandler.post {
                openExtensionOptions(source.id)
            }
        }
    }

    fun initWithRuntime(geckoRuntime: GeckoRuntime) {
        if (runtime === geckoRuntime) return
        runtime = geckoRuntime
        val extCtrl = geckoRuntime.webExtensionController
        controller = extCtrl

        extCtrl.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                if (extension.id == INTERNAL_ZOOM_EXTENSION_ID || extension.id in SAMPLE_EXTENSION_ASSETS.keys) {
                    return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, true))
                }
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                mainHandler.post {
                    _pendingInstallPrompt.value = ExtensionInstallPromptState(
                        extensionName = extension.metaData.name ?: extension.id,
                        permissions = permissions.toList(),
                        origins = origins.toList(),
                        isUpdate = false
                    ) { allow, allowPrivate ->
                        _pendingInstallPrompt.value = null
                        result.complete(WebExtension.PermissionPromptResponse(allow, allowPrivate))
                    }
                }
                return result
            }

            override fun onUpdatePrompt(
                currentlyInstalled: WebExtension,
                updatedExtension: WebExtension,
                newPermissions: Array<String>,
                newOrigins: Array<String>
            ): GeckoResult<AllowOrDeny> {
                val result = GeckoResult<AllowOrDeny>()
                mainHandler.post {
                    _pendingInstallPrompt.value = ExtensionInstallPromptState(
                        extensionName = updatedExtension.metaData.name ?: updatedExtension.id,
                        permissions = newPermissions.toList(),
                        origins = newOrigins.toList(),
                        isUpdate = true
                    ) { allow, _ ->
                        _pendingInstallPrompt.value = null
                        result.complete(if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                    }
                }
                return result
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>
            ): GeckoResult<AllowOrDeny> {
                val result = GeckoResult<AllowOrDeny>()
                mainHandler.post {
                    _pendingInstallPrompt.value = ExtensionInstallPromptState(
                        extensionName = extension.metaData.name ?: extension.id,
                        permissions = permissions.toList(),
                        origins = origins.toList(),
                        isUpdate = false
                    ) { allow, _ ->
                        _pendingInstallPrompt.value = null
                        result.complete(if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                    }
                }
                return result
            }
        })

        // Install internal zoom & dark-media CSS native messaging bridge
        extCtrl.ensureBuiltIn(
            "resource://android/assets/internal_extensions/akash_zoom/",
            INTERNAL_ZOOM_EXTENSION_ID
        ).accept(
            { ext ->
                if (ext != null) {
                    ext.setMessageDelegate(
                        object : WebExtension.MessageDelegate {
                            override fun onConnect(port: WebExtension.Port) {
                                onBridgeMessagePort?.invoke(port.sender.session, port)
                            }
                        },
                        "akashBrowserBridge"
                    )
                }
            },
            { err ->
                recordError(INTERNAL_ZOOM_EXTENSION_ID, "Internal zoom bridge error: ${err?.message ?: err}")
            }
        )

        // Ensure the 3 bundled sample WebExtensions are registered
        SAMPLE_EXTENSION_ASSETS.forEach { (id, assetUri) ->
            extCtrl.ensureBuiltIn(assetUri, id).accept(
                { ext ->
                    if (ext != null) {
                        registerExtension(ext)
                    }
                },
                { err ->
                    recordError(id, "Failed to initialize bundled sample extension: ${err?.message ?: err}")
                }
            )
        }

        refreshInstalledExtensions()
    }

    fun refreshInstalledExtensions() {
        val extCtrl = controller ?: return
        extCtrl.list().accept(
            { list ->
                list?.forEach { ext ->
                    if (ext.id != INTERNAL_ZOOM_EXTENSION_ID) {
                        registerExtension(ext)
                    }
                }
                rebuildUiList()
            },
            { err ->
                recordError("controller", "Failed to list installed WebExtensions: ${err?.message ?: err}")
            }
        )
    }

    fun restoreBundledSampleExtensions() {
        val extCtrl = controller ?: run {
            recordError("runtime", "Switch browser engine to GeckoView to install/run WebExtensions.")
            return
        }
        SAMPLE_EXTENSION_ASSETS.forEach { (id, assetUri) ->
            extCtrl.ensureBuiltIn(assetUri, id).accept(
                { ext ->
                    if (ext != null) {
                        extCtrl.enable(ext, WebExtensionController.EnableSource.USER).accept(
                            { updated ->
                                if (updated != null) registerExtension(updated)
                                mainHandler.post { onStatusToast?.invoke("Sample WebExtensions restored & enabled") }
                            },
                            { err ->
                                recordError(id, "Unable to enable sample extension: ${err?.message ?: err}")
                            }
                        )
                    }
                },
                { err ->
                    recordError(id, "Unable to restore sample extension: ${err?.message ?: err}")
                }
            )
        }
    }

    fun attachSessionActionDelegate(session: GeckoSession) {
        extensionsById.values.forEach { ext ->
            if (ext.id != INTERNAL_ZOOM_EXTENSION_ID) {
                session.webExtensionController.setActionDelegate(ext, globalActionDelegate)
            }
        }
    }

    fun setActiveSession(session: GeckoSession?) {
        val extCtrl = controller ?: return
        if (session != null) {
            extCtrl.setTabActive(session, true)
        }
    }

    fun openExtensionPopup(extensionId: String) {
        val ext = extensionsById[extensionId] ?: run {
            recordError(extensionId, "Extension not loaded in active GeckoView runtime")
            return
        }
        if (!ext.metaData.enabled) {
            onStatusToast?.invoke("Enable ${ext.metaData.name ?: extensionId} before opening its popup")
            return
        }
        val action = actionsByExtensionId[extensionId]
        if (action != null) {
            action.click()
        } else {
            // Fallback: if extension didn't register a browser action yet or has an options page
            if (!ext.metaData.optionsPageUrl.isNullOrBlank()) {
                openExtensionOptions(extensionId)
            } else {
                onStatusToast?.invoke("${ext.metaData.name ?: extensionId} does not declare a browser_action popup")
            }
        }
    }

    fun openExtensionOptions(extensionId: String) {
        val ext = extensionsById[extensionId] ?: return
        val optionsUrl = ext.metaData.optionsPageUrl
        if (optionsUrl.isNullOrBlank()) {
            onStatusToast?.invoke("${ext.metaData.name ?: extensionId} has no options page")
            return
        }
        if (ext.metaData.openOptionsPageInTab) {
            closeExtensionPopup()
            onOpenUrlInNewTab?.invoke(optionsUrl, false)
            return
        }
        val rt = runtime ?: return
        closeExtensionPopup()
        val session = createPopupGeckoSession(rt)
        session.loadUri(optionsUrl)
        _activePopup.value = ActiveExtensionPopupState(
            extensionId = ext.id,
            extensionName = "${ext.metaData.name ?: ext.id} — Settings",
            iconBitmap = iconsByExtensionId[ext.id],
            session = session,
            isOptionsPage = true
        )
    }

    fun closeExtensionPopup() {
        val existing = _activePopup.value ?: return
        _activePopup.value = null
        runCatching { existing.session.close() }
    }

    fun setExtensionEnabled(extensionId: String, enabled: Boolean) {
        val extCtrl = controller ?: return
        val ext = extensionsById[extensionId] ?: return
        if (!enabled && _activePopup.value?.extensionId == extensionId) {
            closeExtensionPopup()
        }
        val call = if (enabled) {
            extCtrl.enable(ext, WebExtensionController.EnableSource.USER)
        } else {
            extCtrl.disable(ext, WebExtensionController.EnableSource.USER)
        }
        call.accept(
            { updated ->
                if (updated != null) registerExtension(updated)
                refreshInstalledExtensions()
            },
            { err ->
                recordError(extensionId, "Failed to change extension state: ${err?.message ?: err}")
            }
        )
    }

    fun uninstallExtension(extensionId: String) {
        val extCtrl = controller ?: return
        val ext = extensionsById[extensionId] ?: return
        if (_activePopup.value?.extensionId == extensionId) {
            closeExtensionPopup()
        }
        extCtrl.uninstall(ext).accept(
            {
                extensionsById.remove(extensionId)
                actionsByExtensionId.remove(extensionId)
                iconsByExtensionId.remove(extensionId)
                rebuildUiList()
                mainHandler.post { onStatusToast?.invoke("Uninstalled ${ext.metaData.name ?: extensionId}") }
            },
            { err ->
                recordError(extensionId, "Failed to uninstall extension: ${err?.message ?: err}")
            }
        )
    }

    fun installXpiFromUrl(url: String) {
        val extCtrl = controller ?: run {
            recordError("install", "Switch to GeckoView engine before installing .xpi extensions.")
            mainHandler.post { onStatusToast?.invoke("Switch to GeckoView engine to install .xpi packages") }
            return
        }
        if (!SecurityUtils.isHttpsUrl(url)) {
            recordError("install", "Blocked insecure non-HTTPS add-on URL: $url")
            return
        }
        _isInstalling.value = true
        extCtrl.install(url).accept(
            { ext ->
                _isInstalling.value = false
                if (ext != null) {
                    registerExtension(ext)
                    mainHandler.post { onStatusToast?.invoke("Installed ${ext.metaData.name ?: ext.id}") }
                }
            },
            { err ->
                _isInstalling.value = false
                val msg = err?.message ?: err?.toString() ?: "Unknown XPI install failure"
                recordError("install", msg)
                mainHandler.post { onStatusToast?.invoke("Extension install failed: $msg") }
            }
        )
    }

    fun installPackageFromUri(uri: Uri, displayNameHint: String = "extension.xpi") {
        val extCtrl = controller
        if (extCtrl == null) {
            val msg = "Switch to GeckoView engine to install .xpi WebExtensions."
            recordError("install", msg)
            onStatusToast?.invoke(msg)
            return
        }
        val formatErr = ExtensionManifestParser.validateExtensionFileName(displayNameHint)
        if (formatErr != null) {
            recordError("install", formatErr)
            onStatusToast?.invoke(formatErr)
            return
        }

        _isInstalling.value = true
        scope.launch {
            val staged = runCatching {
                val safeName = SecurityUtils.sanitizeFileName(displayNameHint)
                val destFile = File(internalPackageDir, "${System.currentTimeMillis()}_$safeName")
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(destFile).use { out ->
                        val buf = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val r = inp.read(buf)
                            if (r <= 0) break
                            total += r
                            if (total > ZipSecurityHelper.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                throw SecurityException("Extension archive exceeds 120 MB limit")
                            }
                            out.write(buf, 0, r)
                        }
                    }
                } ?: error("Unable to open selected package URI")

                val manifestText = readManifestFromZipFile(destFile)
                    ?: error("Invalid WebExtension package: missing manifest.json")
                val parsed = ExtensionManifestParser.parseManifestJson(manifestText, safeName)
                destFile to parsed
            }

            withContext(Dispatchers.Main) {
                staged.onSuccess { (destFile, parsed) ->
                    val fileUri = Uri.fromFile(destFile).toString()
                    extCtrl.install(fileUri).accept(
                        { ext ->
                            _isInstalling.value = false
                            if (ext != null) {
                                registerExtension(ext)
                                onStatusToast?.invoke("Installed ${ext.metaData.name ?: parsed.name}")
                            }
                        },
                        { err ->
                            _isInstalling.value = false
                            val msg = formatGeckoInstallError(parsed.name, err)
                            recordError(parsed.id, msg)
                            onStatusToast?.invoke(msg)
                        }
                    )
                }.onFailure { err ->
                    _isInstalling.value = false
                    val msg = err.message ?: "Failed to read extension package"
                    recordError("package", msg)
                    onStatusToast?.invoke(msg)
                }
            }
        }
    }

    fun installUnpackedDirectory(treeUri: Uri) {
        val extCtrl = controller
        if (extCtrl == null) {
            val msg = "Switch to GeckoView engine to load unpacked WebExtensions."
            recordError("unpacked", msg)
            onStatusToast?.invoke(msg)
            return
        }
        _isInstalling.value = true
        scope.launch {
            val packed = runCatching {
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                    ?: error("Unable to access selected folder")
                val manifestDoc = rootDoc.findFile("manifest.json")
                    ?: error("Selected folder does not contain a root manifest.json")
                val manifestText = context.contentResolver.openInputStream(manifestDoc.uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                } ?: error("Unable to read manifest.json")
                val parsed = ExtensionManifestParser.parseManifestJson(
                    manifestText,
                    rootDoc.name ?: "Unpacked Extension"
                )
                val outXpi = File(internalPackageDir, "unpacked_${UUID.randomUUID()}.xpi")
                var totalBytes = 0L
                ZipOutputStream(FileOutputStream(outXpi).buffered()).use { zos ->
                    totalBytes = writeDocTreeToZip(rootDoc, "", zos, totalBytes)
                }
                outXpi to parsed
            }

            withContext(Dispatchers.Main) {
                packed.onSuccess { (xpiFile, parsed) ->
                    val fileUri = Uri.fromFile(xpiFile).toString()
                    extCtrl.install(fileUri).accept(
                        { ext ->
                            _isInstalling.value = false
                            if (ext != null) {
                                registerExtension(ext)
                                onStatusToast?.invoke("Loaded unpacked extension: ${ext.metaData.name ?: parsed.name}")
                            }
                        },
                        { err ->
                            _isInstalling.value = false
                            val msg = formatGeckoInstallError(parsed.name, err)
                            recordError(parsed.id, msg)
                            onStatusToast?.invoke(msg)
                        }
                    )
                }.onFailure { err ->
                    _isInstalling.value = false
                    val msg = err.message ?: "Unable to package unpacked folder"
                    recordError("unpacked", msg)
                    onStatusToast?.invoke(msg)
                }
            }
        }
    }

    fun clearErrors() {
        _extensionErrors.value = emptyList()
    }

    private fun formatGeckoInstallError(name: String, err: Throwable?): String {
        val raw = err?.message ?: err?.toString() ?: "Unknown error"
        return if (raw.contains("signature", ignoreCase = true) ||
            raw.contains("signed", ignoreCase = true) ||
            raw.contains("CORRUPT", ignoreCase = true)
        ) {
            "Could not install \"$name\": GeckoView release runtime requires a Mozilla-signed .xpi package for external installs ($raw)."
        } else {
            "Could not install \"$name\": $raw"
        }
    }

    private fun writeDocTreeToZip(
        dir: DocumentFile,
        prefix: String,
        zos: ZipOutputStream,
        runningBytes: Long
    ): Long {
        var total = runningBytes
        dir.listFiles().forEach { child ->
            val name = child.name ?: return@forEach
            val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
            require(ZipSecurityHelper.isSafeEntryName(relPath)) { "Unsafe file path in folder: $relPath" }
            if (child.isDirectory) {
                total = writeDocTreeToZip(child, relPath, zos, total)
            } else if (child.isFile) {
                zos.putNextEntry(ZipEntry(relPath))
                context.contentResolver.openInputStream(child.uri)?.use { inp ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val r = inp.read(buf)
                        if (r <= 0) break
                        total += r
                        if (total > ZipSecurityHelper.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            throw SecurityException("Unpacked extension exceeds 120 MB limit")
                        }
                        zos.write(buf, 0, r)
                    }
                }
                zos.closeEntry()
            }
        }
        return total
    }

    private fun readManifestFromZipFile(file: File): String? {
        var total = 0L
        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (ZipSecurityHelper.isSafeEntryName(entry.name) &&
                    !entry.isDirectory &&
                    entry.name.equals("manifest.json", ignoreCase = true)
                ) {
                    val data = ZipSecurityHelper.readEntryBounded(zis, entry.name, total)
                    return data.toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return null
    }

    private fun openPopupSessionResult(extension: WebExtension): GeckoResult<GeckoSession> {
        val rt = runtime ?: return GeckoResult.fromValue(null)
        val result = GeckoResult<GeckoSession>()
        mainHandler.post {
            closeExtensionPopup()
            val popupSession = createPopupGeckoSession(rt)
            _activePopup.value = ActiveExtensionPopupState(
                extensionId = extension.id,
                extensionName = extension.metaData.name ?: extension.id,
                iconBitmap = iconsByExtensionId[extension.id],
                session = popupSession,
                isOptionsPage = false
            )
            result.complete(popupSession)
        }
        return result
    }

    private fun createPopupGeckoSession(rt: GeckoRuntime): GeckoSession {
        val settings = GeckoSessionSettings.Builder()
            .allowJavascript(true)
            .useTrackingProtection(false)
            .build()
        return GeckoSession(settings).apply {
            contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onCloseRequest(session: GeckoSession) {
                    mainHandler.post { closeExtensionPopup() }
                }
            }
            open(rt)
        }
    }

    private fun registerExtension(extension: WebExtension) {
        if (extension.id == INTERNAL_ZOOM_EXTENSION_ID) return
        extensionsById[extension.id] = extension
        installedFlagsById[extension.id] = extension.metaData.enabled
        extension.setActionDelegate(globalActionDelegate)
        extension.setTabDelegate(sharedTabDelegate)

        extension.metaData.icon?.getBitmap(96)?.accept(
            { bmp ->
                if (bmp != null) {
                    iconsByExtensionId[extension.id] = bmp
                    rebuildUiList()
                }
            },
            { _ -> }
        )
        rebuildUiList()
    }

    private fun resolveActionIcon(extensionId: String, action: WebExtension.Action) {
        action.icon?.getBitmap(96)?.accept(
            { bmp ->
                if (bmp != null) {
                    iconsByExtensionId[extensionId] = bmp
                    rebuildUiList()
                }
            },
            { _ -> }
        )
    }

    private fun rebuildUiList() {
        val items = extensionsById.values
            .filter { it.id != INTERNAL_ZOOM_EXTENSION_ID }
            .map { ext ->
                val meta = ext.metaData
                val action = actionsByExtensionId[ext.id]
                InstalledGeckoExtensionUi(
                    id = ext.id,
                    name = meta.name?.takeIf { it.isNotBlank() } ?: ext.id,
                    version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
                    description = meta.description.orEmpty(),
                    enabled = meta.enabled,
                    isBuiltInSample = ext.id in SAMPLE_EXTENSION_ASSETS.keys,
                    permissions = meta.requiredPermissions?.toList().orEmpty(),
                    origins = meta.requiredOrigins?.toList().orEmpty(),
                    hasPopup = action != null,
                    hasOptionsPage = !meta.optionsPageUrl.isNullOrBlank(),
                    optionsPageUrl = meta.optionsPageUrl,
                    openOptionsInTab = meta.openOptionsPageInTab,
                    badgeText = action?.badgeText?.takeIf { it.isNotBlank() },
                    actionTitle = action?.title,
                    iconBitmap = iconsByExtensionId[ext.id],
                    disabledReason = if (!meta.enabled && meta.disabledFlags != 0) {
                        "Disabled (flags=${meta.disabledFlags})"
                    } else null
                )
            }
            .sortedWith(compareBy<InstalledGeckoExtensionUi>({ !it.isBuiltInSample }, { it.name.lowercase(Locale.ROOT) }))

        _extensions.value = items
    }

    private fun recordError(extensionId: String, message: String) {
        val entry = ExtensionRuntimeError(
            id = UUID.randomUUID().toString(),
            extensionId = extensionId,
            message = message,
            timestampMs = System.currentTimeMillis()
        )
        _extensionErrors.value = (listOf(entry) + _extensionErrors.value).take(40)
    }

    fun shutdown() {
        closeExtensionPopup()
    }

    companion object {
        const val INTERNAL_ZOOM_EXTENSION_ID = "akash-zoom@desktopbrowser.local"

        val SAMPLE_EXTENSION_ASSETS = linkedMapOf(
            "quick-note@akash.extensions" to "resource://android/assets/extensions/quick-note-popup/",
            "page-inspector@akash.extensions" to "resource://android/assets/extensions/page-inspector-utility/",
            "site-prefs@akash.extensions" to "resource://android/assets/extensions/site-prefs-settings/"
        )
    }
}
