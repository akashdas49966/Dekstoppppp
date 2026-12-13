package com.akash.desktopbrowser.navigation

import com.akash.desktopbrowser.data.SearchEngineRepository
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.SearchEngine
import java.net.URLEncoder

object NavigationController {

    private val searchRepo = SearchEngineRepository()

    fun resolveInputToUrl(
        rawInput: String,
        engine: SearchEngine,
        customSearchUrlTemplate: String = ""
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return BrowserConstants.HOME_URL
        if (trimmed.equals(BrowserConstants.HOME_URL, ignoreCase = true)) {
            return BrowserConstants.HOME_URL
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val looksLikeHost = !trimmed.contains(" ") &&
            trimmed.contains(".") &&
            !trimmed.startsWith(".") &&
            !trimmed.endsWith(".")
        return if (looksLikeHost) {
            "https://$trimmed"
        } else {
            searchRepo.buildSearchUrl(trimmed, engine, customSearchUrlTemplate)
        }
    }

    fun resolveInputToUrl(rawInput: String, settings: BrowserSettings): String =
        resolveInputToUrl(rawInput, settings.searchEngine, settings.customSearchUrlTemplate)

    fun buildQuerySearchUrl(
        query: String,
        engine: SearchEngine,
        customSearchUrlTemplate: String = ""
    ): String = searchRepo.buildSearchUrl(query, engine, customSearchUrlTemplate)

    @Suppress("unused")
    fun encodeQuery(query: String): String = URLEncoder.encode(query.trim(), "UTF-8")
}
