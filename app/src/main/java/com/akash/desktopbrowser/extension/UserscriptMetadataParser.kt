package com.akash.desktopbrowser.extension

import com.akash.desktopbrowser.security.SecurityUtils
import java.util.Locale

data class ParsedUserscriptMetadata(
    val name: String,
    val namespace: String,
    val version: String,
    val description: String,
    val matches: List<String>,
    val excludes: List<String>,
    val runAt: String,
    val grants: List<String>,
    val requires: List<String>,
    val connects: List<String> = emptyList(),
    val updateUrl: String
)

object UserscriptMetadataParser {

    fun parse(source: String, fallbackName: String = "Untitled Userscript"): ParsedUserscriptMetadata {
        val headerStart = source.indexOf("==UserScript==")
        val headerEnd = source.indexOf("==/UserScript==")

        var name = fallbackName
        var namespace = "akash.userscript"
        var version = "1.0"
        var description = ""
        val matches = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        var runAt = "document-end"
        val grants = mutableListOf<String>()
        val requires = mutableListOf<String>()
        val connects = mutableListOf<String>()
        var updateUrl = ""

        if (headerStart in 0 until headerEnd) {
            val block = source.substring(headerStart, headerEnd)
            val directiveRegex = Regex("""^\s*//\s*@([a-zA-Z0-9_-]+)\s+(.+)$""")
            block.lineSequence().forEach { line ->
                val match = directiveRegex.find(line) ?: return@forEach
                val key = match.groupValues[1].trim().lowercase(Locale.ROOT)
                val value = match.groupValues[2].trim()
                if (value.isEmpty()) return@forEach
                when (key) {
                    "name" -> name = value
                    "namespace" -> namespace = value
                    "version" -> version = value
                    "description" -> description = value
                    "match", "include" -> matches.add(value)
                    "exclude" -> excludes.add(value)
                    "run-at" -> runAt = normalizeRunAt(value)
                    "grant" -> grants.add(value)
                    "require" -> requires.add(value)
                    "connect" -> connects.add(value.lowercase(Locale.ROOT))
                    "updateurl", "downloadurl" -> if (updateUrl.isEmpty()) updateUrl = value
                }
            }
        }

        if (matches.isEmpty()) {
            matches.add("*://*/*")
        }

        return ParsedUserscriptMetadata(
            name = name,
            namespace = namespace,
            version = version,
            description = description,
            matches = matches.distinct(),
            excludes = excludes.distinct(),
            runAt = runAt,
            grants = grants.distinct(),
            requires = requires.distinct(),
            connects = connects.distinct(),
            updateUrl = updateUrl
        )
    }

    fun matchesUrl(url: String, matches: List<String>, excludes: List<String>): Boolean {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            return false
        }
        val excluded = excludes.any { patternMatchesUrl(it, url) }
        if (excluded) return false
        return matches.any { patternMatchesUrl(it, url) }
    }

    fun isConnectHostAllowed(
        targetUrl: String,
        pageHost: String,
        declaredConnects: List<String>,
        approvedHosts: Set<String> = emptySet()
    ): Boolean {
        val targetHost = SecurityUtils.extractHost(targetUrl).lowercase(Locale.ROOT)
        if (targetHost.isEmpty()) return false

        val cleanPageHost = pageHost.lowercase(Locale.ROOT)
        val cleanApproved = approvedHosts.map { it.lowercase(Locale.ROOT) }.toSet()
        if (targetHost in cleanApproved) return true

        val normalizedConnects = declaredConnects.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        if ("*" in normalizedConnects) return true

        val isSameSite = cleanPageHost.isNotEmpty() &&
            (targetHost == cleanPageHost || targetHost.endsWith(".$cleanPageHost"))
        if ("self" in normalizedConnects && isSameSite) return true

        return normalizedConnects.any { declared ->
            declared != "self" && (targetHost == declared || targetHost.endsWith(".$declared"))
        }
    }

    fun describeGrantPermission(grant: String): String = when (grant) {
        "none" -> "No special API permissions (runs in sandbox only)"
        "GM_addStyle" -> "Inject custom CSS styles into matching pages"
        "GM_getValue", "GM_setValue", "GM_deleteValue", "GM_listValues" ->
            "Store and read encrypted local script preferences on this device"
        "GM_xmlhttpRequest" -> "Make HTTPS requests (restricted to @connect domains)"
        "GM_openInTab" -> "Open new browser tabs"
        "GM_setClipboard" -> "Copy text to the device clipboard"
        "GM_notification" -> "Display status notifications in the browser"
        "unsafeWindow" -> "Access the page's global JavaScript window object directly"
        else -> "Permission: $grant"
    }

    private fun normalizeRunAt(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "document-start" -> "document-start"
        "document-idle" -> "document-idle"
        else -> "document-end"
    }

    private fun patternMatchesUrl(pattern: String, url: String): Boolean {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed == "*" || trimmed == "*://*/*" || trimmed == "<all_urls>") return true

        return try {
            if (trimmed.startsWith("/") && trimmed.endsWith("/") && trimmed.length > 2) {
                Regex(trimmed.substring(1, trimmed.length - 1), RegexOption.IGNORE_CASE).containsMatchIn(url)
            } else if (trimmed.contains("://")) {
                val schemePart = trimmed.substringBefore("://")
                val rest = trimmed.substringAfter("://")
                val hostPart = rest.substringBefore('/', "*")
                val pathPart = if (rest.contains('/')) "/" + rest.substringAfter('/') else "/*"

                val schemeRegex = if (schemePart == "*") "(https?)" else Regex.escape(schemePart)
                val hostRegex = when {
                    hostPart == "*" -> """[^/]+"""
                    hostPart.startsWith("*.") -> {
                        val rootHost = Regex.escape(hostPart.removePrefix("*."))
                        """([^/]+\.)?$rootHost"""
                    }
                    else -> wildcardToRegex(hostPart)
                }
                val pathRegex = wildcardToRegex(pathPart)
                Regex("^$schemeRegex://$hostRegex$pathRegex$", RegexOption.IGNORE_CASE).matches(url)
            } else {
                Regex("^${wildcardToRegex(trimmed)}$", RegexOption.IGNORE_CASE).matches(url)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun wildcardToRegex(input: String): String {
        val sb = StringBuilder()
        for (ch in input) {
            when (ch) {
                '*' -> sb.append(".*")
                '.', '?', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
