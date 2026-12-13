package com.akash.desktopbrowser.adblock

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

enum class RequestResourceType {
    DOCUMENT,
    SCRIPT,
    IMAGE,
    STYLESHEET,
    XHR,
    SUBDOCUMENT,
    OTHER
}

data class AdBlockRuleOptions(
    val thirdParty: Boolean? = null,
    val resourceTypes: Set<RequestResourceType> = emptySet(),
    val includedDomains: Set<String> = emptySet(),
    val excludedDomains: Set<String> = emptySet(),
    val important: Boolean = false
)

data class CompiledPatternRule(
    val rawPattern: String,
    val isException: Boolean,
    val regex: Regex,
    val options: AdBlockRuleOptions
)

data class HostRuleEntry(
    val isException: Boolean,
    val options: AdBlockRuleOptions
)

data class CosmeticRule(
    val domains: Set<String>,
    val excludedDomains: Set<String>,
    val selector: String,
    val isException: Boolean
)

data class CompiledAdBlockIndex(
    val fastBlockHosts: Set<String> = emptySet(),
    val fastAllowHosts: Set<String> = emptySet(),
    val fastImportantHosts: Set<String> = emptySet(),
    val hostRulesWithOptions: Map<String, List<HostRuleEntry>> = emptyMap(),
    val patternBlockRules: List<CompiledPatternRule> = emptyList(),
    val patternAllowRules: List<CompiledPatternRule> = emptyList(),
    val genericCosmeticSelectors: List<String> = emptyList(),
    val genericCosmeticExceptions: Set<String> = emptySet(),
    val domainCosmeticRules: Map<String, List<CosmeticRule>> = emptyMap(),
    val customUserBlockHosts: Set<String> = emptySet(),
    val totalRuleCount: Int = 0
)

class AdBlockRuleEngine {

    fun compileLines(
        lines: Sequence<String>,
        customUserLines: Sequence<String> = emptySequence()
    ): CompiledAdBlockIndex {
        val fastBlockHosts = HashSet<String>(8192)
        val fastAllowHosts = HashSet<String>(1024)
        val fastImportantHosts = HashSet<String>(256)
        val hostRulesWithOptions = HashMap<String, MutableList<HostRuleEntry>>(1024)
        val patternBlockRules = ArrayList<CompiledPatternRule>(256)
        val patternAllowRules = ArrayList<CompiledPatternRule>(64)
        val genericSelectors = LinkedHashSet<String>(256)
        val genericExceptions = HashSet<String>(64)
        val domainCosmetics = HashMap<String, MutableList<CosmeticRule>>(256)
        val customUserBlockHosts = HashSet<String>(64)

        var count = 0

        fun processLine(rawLine: String, isUserCustom: Boolean) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[Adblock")) return

            // Cosmetic rules: domain##selector or ##selector or domain#@#selector or #@#selector
            val exceptionIdx = line.indexOf("#@#")
            if (exceptionIdx >= 0) {
                val domainsPart = line.substring(0, exceptionIdx).trim()
                val selector = line.substring(exceptionIdx + 3).trim()
                if (selector.isNotEmpty() && isSafeCssSelector(selector)) {
                    count++
                    if (domainsPart.isEmpty()) {
                        genericExceptions.add(selector)
                    } else {
                        parseCosmeticDomains(domainsPart, selector, isException = true, domainCosmetics)
                    }
                }
                return
            }

            val hideIdx = line.indexOf("##")
            if (hideIdx >= 0 && !line.contains("#?#") && !line.contains("#\$#")) {
                val domainsPart = line.substring(0, hideIdx).trim()
                val selector = line.substring(hideIdx + 2).trim()
                if (selector.isNotEmpty() && isSafeCssSelector(selector)) {
                    count++
                    if (domainsPart.isEmpty()) {
                        if (genericSelectors.size < 1500 || isUserCustom) {
                            genericSelectors.add(selector)
                        }
                    } else {
                        parseCosmeticDomains(domainsPart, selector, isException = false, domainCosmetics)
                    }
                }
                return
            }

            // Network rule
            val isException = line.startsWith("@@")
            val withoutAt = if (isException) line.substring(2) else line

            // Hosts-file format fallback e.g. "0.0.0.0 ads.example.com" or "127.0.0.1 tracker.net"
            if (!isException && (withoutAt.startsWith("0.0.0.0 ") || withoutAt.startsWith("127.0.0.1 "))) {
                val host = withoutAt.substringAfter(' ').substringBefore('#').trim().lowercase()
                if (isSimpleDomain(host)) {
                    fastBlockHosts.add(host)
                    if (isUserCustom) customUserBlockHosts.add(host)
                    count++
                }
                return
            }

            val dollarIdx = withoutAt.lastIndexOf('$')
            val patternPart: String
            val optionsPart: String
            if (dollarIdx > 0 && !withoutAt.startsWith("/")) {
                patternPart = withoutAt.substring(0, dollarIdx).trim()
                optionsPart = withoutAt.substring(dollarIdx + 1).trim()
            } else if (dollarIdx > 0 && withoutAt.startsWith("/") && withoutAt.indexOf('/', 1) < dollarIdx) {
                patternPart = withoutAt.substring(0, dollarIdx).trim()
                optionsPart = withoutAt.substring(dollarIdx + 1).trim()
            } else {
                patternPart = withoutAt.trim()
                optionsPart = ""
            }

            if (patternPart.isEmpty()) return

            val options = parseOptions(optionsPart)
            if (options == null) return // Unsupported/skip option such as $csp= or invalid

            val hasOptions = options.thirdParty != null ||
                options.resourceTypes.isNotEmpty() ||
                options.includedDomains.isNotEmpty() ||
                options.excludedDomains.isNotEmpty()

            // Fast path: ||domain^ or ||domain^$...
            if (patternPart.startsWith("||")) {
                val rest = patternPart.removePrefix("||")
                val cleanHost = rest.removeSuffix("^")
                if (isSimpleDomain(cleanHost)) {
                    count++
                    if (!hasOptions) {
                        when {
                            isException -> fastAllowHosts.add(cleanHost.lowercase())
                            options.important -> {
                                fastImportantHosts.add(cleanHost.lowercase())
                                if (isUserCustom) customUserBlockHosts.add(cleanHost.lowercase())
                            }
                            else -> {
                                fastBlockHosts.add(cleanHost.lowercase())
                                if (isUserCustom) customUserBlockHosts.add(cleanHost.lowercase())
                            }
                        }
                    } else {
                        hostRulesWithOptions
                            .getOrPut(cleanHost.lowercase()) { mutableListOf() }
                            .add(HostRuleEntry(isException = isException, options = options))
                    }
                    return
                }
            }

            // General pattern rule (prefix |https://..., /regex/, * and ^ wildcards)
            if (isUserCustom && isSimpleDomain(patternPart.lowercase())) {
                val host = patternPart.lowercase()
                fastBlockHosts.add(host)
                customUserBlockHosts.add(host)
                count++
                return
            }

            val compiledRegex = compilePatternToRegex(patternPart) ?: return
            count++
            val rule = CompiledPatternRule(
                rawPattern = patternPart,
                isException = isException,
                regex = compiledRegex,
                options = options
            )
            if (isException) {
                if (patternAllowRules.size < 400 || isUserCustom) patternAllowRules.add(rule)
            } else {
                if (patternBlockRules.size < 1200 || isUserCustom) patternBlockRules.add(rule)
            }
        }

        lines.forEach { processLine(it, isUserCustom = false) }
        customUserLines.forEach { processLine(it, isUserCustom = true) }

        return CompiledAdBlockIndex(
            fastBlockHosts = fastBlockHosts,
            fastAllowHosts = fastAllowHosts,
            fastImportantHosts = fastImportantHosts,
            hostRulesWithOptions = hostRulesWithOptions,
            patternBlockRules = patternBlockRules,
            patternAllowRules = patternAllowRules,
            genericCosmeticSelectors = genericSelectors.toList(),
            genericCosmeticExceptions = genericExceptions,
            domainCosmeticRules = domainCosmetics,
            customUserBlockHosts = customUserBlockHosts,
            totalRuleCount = count
        )
    }

    fun shouldBlock(
        index: CompiledAdBlockIndex,
        requestUrl: String,
        requestHost: String,
        pageHost: String,
        isMainFrame: Boolean,
        resourceType: RequestResourceType
    ): Boolean {
        val cleanReqHost = requestHost.lowercase()
        val cleanPageHost = pageHost.lowercase()
        val isThirdParty = cleanPageHost.isNotEmpty() && !isSameSiteOrSubdomain(cleanReqHost, cleanPageHost)

        // Never block main frame document unless host is on user-defined blocklist
        if (isMainFrame) {
            return matchesHostSet(cleanReqHost, index.customUserBlockHosts)
        }

        // 1) Check $important host blocks first
        if (matchesHostSet(cleanReqHost, index.fastImportantHosts)) {
            return true
        }

        val evaluatePatterns = requestUrl.length <= MAX_PATTERN_EVAL_URL_LENGTH

        // 2) Check important pattern block rules
        if (evaluatePatterns) {
            for (rule in index.patternBlockRules) {
                if (rule.options.important &&
                    matchesOptions(rule.options, cleanPageHost, isThirdParty, resourceType) &&
                    rule.regex.containsMatchIn(requestUrl)
                ) {
                    return true
                }
            }
        }

        // 3) Check exception (allow) rules
        if (matchesHostSet(cleanReqHost, index.fastAllowHosts)) {
            return false
        }
        val optionRulesMatched = collectHostOptionEntries(cleanReqHost, index.hostRulesWithOptions)
        for (entry in optionRulesMatched) {
            if (entry.isException && matchesOptions(entry.options, cleanPageHost, isThirdParty, resourceType)) {
                return false
            }
        }
        if (evaluatePatterns) {
            for (rule in index.patternAllowRules) {
                if (matchesOptions(rule.options, cleanPageHost, isThirdParty, resourceType) &&
                    rule.regex.containsMatchIn(requestUrl)
                ) {
                    return false
                }
            }
        }

        // 4) Check fast host block map/set (O(labels) lookup)
        if (matchesHostSet(cleanReqHost, index.fastBlockHosts)) {
            return true
        }

        // 5) Check host rules with options
        for (entry in optionRulesMatched) {
            if (!entry.isException && matchesOptions(entry.options, cleanPageHost, isThirdParty, resourceType)) {
                return true
            }
        }

        // 6) Check general pattern rules
        if (evaluatePatterns) {
            for (rule in index.patternBlockRules) {
                if (!rule.options.important &&
                    matchesOptions(rule.options, cleanPageHost, isThirdParty, resourceType) &&
                    rule.regex.containsMatchIn(requestUrl)
                ) {
                    return true
                }
            }
        }

        return false
    }

    fun buildCosmeticCssForDomain(index: CompiledAdBlockIndex, pageHost: String): String {
        val cleanHost = pageHost.lowercase()
        val domainExceptions = HashSet<String>()
        val activeSelectors = LinkedHashSet<String>()

        // Walk domain and parent suffixes (e.g. sub.example.com -> example.com)
        var cursor = cleanHost
        val matchedDomainRules = ArrayList<CosmeticRule>()
        while (cursor.isNotEmpty()) {
            index.domainCosmeticRules[cursor]?.let { matchedDomainRules.addAll(it) }
            val dot = cursor.indexOf('.')
            cursor = if (dot >= 0 && dot + 1 < cursor.length) cursor.substring(dot + 1) else ""
        }

        for (rule in matchedDomainRules) {
            if (rule.excludedDomains.any { cleanHost == it || cleanHost.endsWith(".$it") }) continue
            if (rule.isException) {
                domainExceptions.add(rule.selector)
            } else {
                activeSelectors.add(rule.selector)
            }
        }

        val combinedGeneric = index.genericCosmeticSelectors
            .asSequence()
            .filter { it !in index.genericCosmeticExceptions && it !in domainExceptions }
            .take(350)
            .toList()

        val allSelectors = (combinedGeneric + activeSelectors.filterNot { it in domainExceptions }).distinct()
        if (allSelectors.isEmpty()) return ""

        // Chunk selectors in groups of 40 so invalid selectors don't break entire stylesheet
        return allSelectors.chunked(40).joinToString("\n") { chunk ->
            "${chunk.joinToString(", ")} { display: none !important; }"
        }
    }

    fun serializeCache(index: CompiledAdBlockIndex, outputStream: OutputStream) {
        DataOutputStream(outputStream.buffered()).use { out ->
            out.writeInt(CACHE_MAGIC)
            out.writeInt(index.totalRuleCount)
            writeStringSet(out, index.fastBlockHosts)
            writeStringSet(out, index.fastAllowHosts)
            writeStringSet(out, index.fastImportantHosts)
            writeStringSet(out, index.customUserBlockHosts)
            writeStringList(out, index.genericCosmeticSelectors)
            writeStringSet(out, index.genericCosmeticExceptions)
            out.flush()
        }
    }

    fun deserializeCache(inputStream: InputStream): CompiledAdBlockIndex? {
        return try {
            DataInputStream(inputStream.buffered()).use { inp ->
                val magic = inp.readInt()
                if (magic != CACHE_MAGIC) return null
                val totalCount = inp.readInt()
                val fastBlock = readStringSet(inp)
                val fastAllow = readStringSet(inp)
                val fastImportant = readStringSet(inp)
                val customUser = readStringSet(inp)
                val genericCosmetic = readStringList(inp)
                val genericExceptions = readStringSet(inp)
                CompiledAdBlockIndex(
                    fastBlockHosts = fastBlock,
                    fastAllowHosts = fastAllow,
                    fastImportantHosts = fastImportant,
                    customUserBlockHosts = customUser,
                    genericCosmeticSelectors = genericCosmetic,
                    genericCosmeticExceptions = genericExceptions,
                    totalRuleCount = totalCount
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun matchesHostSet(host: String, set: Set<String>): Boolean {
        if (host.isEmpty() || set.isEmpty()) return false
        var cursor = host
        while (cursor.isNotEmpty()) {
            if (cursor in set) return true
            val dot = cursor.indexOf('.')
            cursor = if (dot >= 0 && dot + 1 < cursor.length) cursor.substring(dot + 1) else ""
        }
        return false
    }

    private fun collectHostOptionEntries(
        host: String,
        map: Map<String, List<HostRuleEntry>>
    ): List<HostRuleEntry> {
        if (host.isEmpty() || map.isEmpty()) return emptyList()
        var out: MutableList<HostRuleEntry>? = null
        var cursor = host
        while (cursor.isNotEmpty()) {
            map[cursor]?.let { entries ->
                val target = out ?: ArrayList<HostRuleEntry>(entries.size).also { out = it }
                target.addAll(entries)
            }
            val dot = cursor.indexOf('.')
            cursor = if (dot >= 0 && dot + 1 < cursor.length) cursor.substring(dot + 1) else ""
        }
        return out ?: emptyList()
    }

    private fun isSameSiteOrSubdomain(hostA: String, hostB: String): Boolean {
        if (hostA == hostB) return true
        return hostA.endsWith(".$hostB") || hostB.endsWith(".$hostA")
    }

    private fun matchesOptions(
        options: AdBlockRuleOptions,
        pageHost: String,
        isThirdParty: Boolean,
        resourceType: RequestResourceType
    ): Boolean {
        options.thirdParty?.let { requiredThirdParty ->
            if (isThirdParty != requiredThirdParty) return false
        }
        if (options.resourceTypes.isNotEmpty() && resourceType !in options.resourceTypes) {
            return false
        }
        if (options.includedDomains.isNotEmpty()) {
            val matchedIncluded = pageHost.isNotEmpty() &&
                options.includedDomains.any { pageHost == it || pageHost.endsWith(".$it") }
            if (!matchedIncluded) return false
        }
        if (options.excludedDomains.isNotEmpty()) {
            val matchedExcluded = pageHost.isNotEmpty() &&
                options.excludedDomains.any { pageHost == it || pageHost.endsWith(".$it") }
            if (matchedExcluded) return false
        }
        return true
    }

    private fun parseOptions(raw: String): AdBlockRuleOptions? {
        if (raw.isEmpty()) return AdBlockRuleOptions()
        var thirdParty: Boolean? = null
        val resourceTypes = HashSet<RequestResourceType>()
        val includedDomains = HashSet<String>()
        val excludedDomains = HashSet<String>()
        var important = false

        for (tokenRaw in raw.split(',')) {
            val token = tokenRaw.trim().lowercase()
            when {
                token.isEmpty() -> Unit
                token == "third-party" -> thirdParty = true
                token == "~third-party" || token == "first-party" -> thirdParty = false
                token == "script" -> resourceTypes.add(RequestResourceType.SCRIPT)
                token == "image" -> resourceTypes.add(RequestResourceType.IMAGE)
                token == "stylesheet" -> resourceTypes.add(RequestResourceType.STYLESHEET)
                token == "xmlhttprequest" || token == "xhr" -> resourceTypes.add(RequestResourceType.XHR)
                token == "subdocument" -> resourceTypes.add(RequestResourceType.SUBDOCUMENT)
                token == "important" -> important = true
                token.startsWith("domain=") -> {
                    val domainsRaw = token.removePrefix("domain=")
                    domainsRaw.split('|').forEach { d ->
                        val clean = d.trim()
                        if (clean.startsWith("~")) {
                            val ex = clean.removePrefix("~")
                            if (ex.isNotEmpty()) excludedDomains.add(ex)
                        } else if (clean.isNotEmpty()) {
                            includedDomains.add(clean)
                        }
                    }
                }
                token.startsWith("csp=") || token.startsWith("redirect") || token.startsWith("rewrite") -> {
                    return null
                }
            }
        }

        return AdBlockRuleOptions(
            thirdParty = thirdParty,
            resourceTypes = resourceTypes,
            includedDomains = includedDomains,
            excludedDomains = excludedDomains,
            important = important
        )
    }

    private fun parseCosmeticDomains(
        domainsPart: String,
        selector: String,
        isException: Boolean,
        target: HashMap<String, MutableList<CosmeticRule>>
    ) {
        val included = HashSet<String>()
        val excluded = HashSet<String>()
        domainsPart.split(',').forEach { raw ->
            val d = raw.trim().lowercase()
            if (d.startsWith("~")) {
                excluded.add(d.removePrefix("~"))
            } else if (d.isNotEmpty()) {
                included.add(d)
            }
        }
        val rule = CosmeticRule(
            domains = included,
            excludedDomains = excluded,
            selector = selector,
            isException = isException
        )
        included.forEach { domain ->
            target.getOrPut(domain) { mutableListOf() }.add(rule)
        }
    }

    fun isSafeRegexPattern(rawRegex: String): Boolean {
        if (rawRegex.isEmpty() || rawRegex.length > MAX_REGEX_LENGTH) return false
        if (NESTED_QUANTIFIER_REGEX.containsMatchIn(rawRegex)) return false
        if (ADJACENT_QUANTIFIER_REGEX.containsMatchIn(rawRegex)) return false
        val quantifiers = rawRegex.count { it == '*' || it == '+' || it == '{' }
        val alternations = rawRegex.count { it == '|' }
        return quantifiers <= 10 && alternations <= 8
    }

    private fun compilePatternToRegex(pattern: String): Regex? {
        if (pattern.length > MAX_REGEX_LENGTH) return null
        return try {
            if (pattern.startsWith("/") && pattern.endsWith("/") && pattern.length > 2) {
                val inner = pattern.substring(1, pattern.length - 1)
                if (!isSafeRegexPattern(inner)) return null
                Regex(inner, RegexOption.IGNORE_CASE)
            } else {
                var p = pattern
                val anchorStart = p.startsWith("|") && !p.startsWith("||")
                if (anchorStart) p = p.removePrefix("|")
                val anchorHost = p.startsWith("||")
                if (anchorHost) p = p.removePrefix("||")
                val anchorEnd = p.endsWith("|")
                if (anchorEnd) p = p.removeSuffix("|")

                if (p.count { it == '*' } > 8) return null

                val sb = StringBuilder()
                if (anchorStart) sb.append("^")
                if (anchorHost) sb.append("""^https?://([^/]+\.)?""")
                for (ch in p) {
                    when (ch) {
                        '*' -> sb.append(".*")
                        '^' -> sb.append("""([/:?&=]|$)""")
                        '.', '+', '?', '(', ')', '[', ']', '{', '}', '\\', '$', '|' -> {
                            sb.append('\\').append(ch)
                        }
                        else -> sb.append(ch)
                    }
                }
                if (anchorEnd) sb.append("$")
                Regex(sb.toString(), RegexOption.IGNORE_CASE)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isSimpleDomain(text: String): Boolean {
        if (text.isEmpty() || text.length > 253) return false
        if (text.contains('/') || text.contains('*') || text.contains('^') || text.contains(' ')) return false
        return text.contains('.') && !text.startsWith('.') && !text.endsWith('.')
    }

    private fun isSafeCssSelector(selector: String): Boolean =
        selector.length <= 240 && !selector.contains('{') && !selector.contains('}')

    private fun writeStringSet(out: DataOutputStream, set: Set<String>) {
        out.writeInt(set.size)
        set.forEach { out.writeUTF(it) }
    }

    private fun readStringSet(inp: DataInputStream): Set<String> {
        val size = inp.readInt().coerceIn(0, 250_000)
        val set = HashSet<String>(size)
        repeat(size) { set.add(inp.readUTF()) }
        return set
    }

    private fun writeStringList(out: DataOutputStream, list: List<String>) {
        out.writeInt(list.size)
        list.forEach { out.writeUTF(it) }
    }

    private fun readStringList(inp: DataInputStream): List<String> {
        val size = inp.readInt().coerceIn(0, 50_000)
        val list = ArrayList<String>(size)
        repeat(size) { list.add(inp.readUTF()) }
        return list
    }

    companion object {
        private const val CACHE_MAGIC = 0x414B4142
        private const val MAX_REGEX_LENGTH = 140
        private const val MAX_PATTERN_EVAL_URL_LENGTH = 2048
        private val NESTED_QUANTIFIER_REGEX = Regex("""\([^)]*[+*][^)]*\)[+*{]""")
        private val ADJACENT_QUANTIFIER_REGEX = Regex("""([+*]|\{[^}]+\})\s*([+*?]|\{[^}]+\})""")
    }
}
