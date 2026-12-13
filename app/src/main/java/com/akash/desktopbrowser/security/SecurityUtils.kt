package com.akash.desktopbrowser.security

import java.net.URI
import java.util.Locale

sealed interface UrlNavigationPolicy {
    data class AllowWeb(val normalizedUrl: String, val wasUpgradedToHttps: Boolean = false) : UrlNavigationPolicy
    data class ConfirmExternalScheme(val scheme: String, val url: String) : UrlNavigationPolicy
    data class Block(val scheme: String, val reason: String) : UrlNavigationPolicy
}

object SecurityUtils {

    const val MAX_URL_LENGTH = 4096
    const val MAX_FILENAME_LENGTH = 120
    const val MAX_USERSCRIPT_BYTES = 2 * 1024 * 1024 // 2 MB
    const val MAX_FILTER_LIST_BYTES = 25 * 1024 * 1024 // 25 MB

    val CONFIRMABLE_EXTERNAL_SCHEMES = setOf("mailto", "tel", "intent")
    val BLOCKED_DANGEROUS_SCHEMES = setOf("javascript", "data", "file", "vbscript", "blob")
    val RISKY_DOWNLOAD_EXTENSIONS = setOf(
        "apk", "apks", "xapk", "exe", "msi", "bat", "cmd", "sh", "vbs", "vbe",
        "js", "jse", "jar", "scr", "ps1", "psm1", "com", "pif", "reg", "hta", "deb", "rpm", "dmg", "pkg"
    )

    fun extractScheme(url: String): String {
        val trimmed = url.trim()
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0) return ""
        return trimmed.substring(0, colonIdx).lowercase(Locale.ROOT)
    }

    fun extractHost(url: String): String {
        return try {
            val trimmed = url.trim()
            if (!trimmed.contains("://")) return ""
            URI(trimmed).host?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Exception) {
            url.substringAfter("://", "")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .substringAfter('@')
                .lowercase(Locale.ROOT)
        }
    }

    fun extractOrigin(url: String): String {
        return try {
            val trimmed = url.trim()
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return ""
            val host = uri.host?.lowercase(Locale.ROOT) ?: return ""
            val port = uri.port
            if (port != -1 && !((scheme == "http" && port == 80) || (scheme == "https" && port == 443))) {
                "$scheme://$host:$port"
            } else {
                "$scheme://$host"
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun isHttpsUrl(url: String): Boolean =
        url.trim().startsWith("https://", ignoreCase = true)

    fun isHttpOrHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun upgradeHttpToHttps(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
    }

    fun shouldUpgradeToHttps(
        url: String,
        httpsOnlyModeEnabled: Boolean,
        sessionAllowedHttpHosts: Set<String>
    ): Boolean {
        if (!httpsOnlyModeEnabled) return false
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return false
        val host = extractHost(trimmed)
        if (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1") {
            return false
        }
        return host !in sessionAllowedHttpHosts
    }

    fun evaluateNavigationUrl(
        rawUrl: String,
        httpsOnlyModeEnabled: Boolean,
        sessionAllowedHttpHosts: Set<String> = emptySet(),
        isAppAssetHost: Boolean = false
    ): UrlNavigationPolicy {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlNavigationPolicy.Block("", "Empty URL")
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return UrlNavigationPolicy.Block("long", "URL exceeds safe length limit")
        }
        if (trimmed.equals("about:home", ignoreCase = true) || trimmed.equals("about:blank", ignoreCase = true)) {
            return UrlNavigationPolicy.AllowWeb(trimmed.lowercase(Locale.ROOT))
        }

        val scheme = extractScheme(trimmed)
        if (scheme in BLOCKED_DANGEROUS_SCHEMES) {
            return UrlNavigationPolicy.Block(
                scheme = scheme,
                reason = "Blocked '$scheme:' URL for security"
            )
        }

        if (scheme == "http" || scheme == "https") {
            if (isAppAssetHost && extractHost(trimmed) == "appassets.androidplatform.net") {
                return UrlNavigationPolicy.AllowWeb(trimmed)
            }
            return if (shouldUpgradeToHttps(trimmed, httpsOnlyModeEnabled, sessionAllowedHttpHosts)) {
                UrlNavigationPolicy.AllowWeb(upgradeHttpToHttps(trimmed), wasUpgradedToHttps = true)
            } else {
                UrlNavigationPolicy.AllowWeb(trimmed)
            }
        }

        if (scheme in CONFIRMABLE_EXTERNAL_SCHEMES) {
            return UrlNavigationPolicy.ConfirmExternalScheme(scheme = scheme, url = trimmed)
        }

        return UrlNavigationPolicy.Block(
            scheme = scheme.ifBlank { "unknown" },
            reason = "Unsupported or blocked URL scheme '${scheme.ifBlank { "unknown" }}'"
        )
    }

    fun validateIncomingExternalIntentUrl(rawUrl: String?, isUserScriptContentUri: Boolean = false): Boolean {
        if (rawUrl.isNullOrBlank() || rawUrl.length > MAX_URL_LENGTH) return false
        val scheme = extractScheme(rawUrl)
        if (scheme in BLOCKED_DANGEROUS_SCHEMES) return false
        return when (scheme) {
            "http", "https" -> true
            "content" -> isUserScriptContentUri
            else -> false
        }
    }

    fun sanitizeFileName(rawName: String?, fallbackPrefix: String = "download"): String {
        val cleanedBase = rawName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("""[\u0000-\u001F\u007F\\\\/:*?"<>|]"""), "_")
            .trim()
            .trimStart('.')
            .take(MAX_FILENAME_LENGTH)

        return if (cleanedBase.isBlank() || cleanedBase == "." || cleanedBase == "..") {
            "${fallbackPrefix}_${System.currentTimeMillis()}"
        } else {
            cleanedBase
        }
    }

    fun isRiskyDownloadFile(fileName: String, mimeType: String? = null): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in RISKY_DOWNLOAD_EXTENSIONS) return true
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return mime == "application/vnd.android.package-archive" ||
            mime == "application/x-msdownload" ||
            mime == "application/java-archive" ||
            mime == "application/x-sh"
    }

    fun isApkFile(fileName: String, mimeType: String? = null): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext == "apk" || mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)
    }

    fun isMozillaAddonOrigin(url: String): Boolean {
        if (!isHttpsUrl(url)) return false
        val host = extractHost(url)
        return host == "addons.mozilla.org" ||
            host.endsWith(".addons.mozilla.org") ||
            host == "addons.cdn.mozilla.net"
    }

    fun sanitizeLogUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val host = extractHost(url)
        val scheme = extractScheme(url)
        return if (scheme.isNotEmpty() && host.isNotEmpty()) "$scheme://$host/..." else "[redacted-url]"
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.2f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
