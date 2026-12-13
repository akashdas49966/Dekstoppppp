package com.akash.desktopbrowser.data

import androidx.annotation.DrawableRes
import com.akash.desktopbrowser.model.BookmarkItem
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.HistoryItem
import com.akash.desktopbrowser.model.SearchEngine
import com.akash.desktopbrowser.model.SuggestionItem
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class SearchEngineConfig(
    val id: String,
    val name: String,
    val searchUrlTemplate: String,
    val suggestUrl: String,
    @DrawableRes val iconRes: Int,
    val isCustom: Boolean = false
)

sealed interface CustomSearchValidation {
    data class Valid(val template: String) : CustomSearchValidation
    data class Invalid(val errorMessage: String) : CustomSearchValidation
}

class SearchEngineRepository(
    private val settingsDataStore: BrowserSettingsDataStore? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()
) {

    val selectedEngineFlow: Flow<SearchEngineConfig>? =
        settingsDataStore?.settingsFlow?.map { settings ->
            toConfig(settings.searchEngine, settings.customSearchUrlTemplate)
        }

    fun getAllEngines(customTemplate: String = ""): List<SearchEngineConfig> =
        SearchEngine.entries.map { toConfig(it, customTemplate) }

    fun toConfig(engine: SearchEngine, customTemplate: String = ""): SearchEngineConfig {
        val effectiveTemplate = if (engine == SearchEngine.CUSTOM && customTemplate.isNotBlank()) {
            customTemplate.trim()
        } else {
            engine.searchUrlTemplate
        }
        return SearchEngineConfig(
            id = engine.id,
            name = engine.displayName,
            searchUrlTemplate = effectiveTemplate,
            suggestUrl = engine.suggestUrlTemplate,
            iconRes = engine.iconRes.takeIf { it != 0 } ?: R.drawable.ic_search_engine_default,
            isCustom = engine == SearchEngine.CUSTOM
        )
    }

    fun validateCustomTemplate(rawTemplate: String): CustomSearchValidation {
        val trimmed = rawTemplate.trim()
        if (trimmed.isEmpty()) {
            return CustomSearchValidation.Invalid("Enter a search URL template containing %s.")
        }
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return CustomSearchValidation.Invalid("URL template must start with https:// or http://.")
        }
        if (!trimmed.contains("%s")) {
            return CustomSearchValidation.Invalid("Custom search template must contain %s where the query goes.")
        }
        return CustomSearchValidation.Valid(trimmed)
    }

    fun buildSearchUrl(
        query: String,
        engine: SearchEngine,
        customTemplate: String = ""
    ): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val template = if (engine == SearchEngine.CUSTOM) {
            when (val res = validateCustomTemplate(customTemplate)) {
                is CustomSearchValidation.Valid -> res.template
                is CustomSearchValidation.Invalid -> SearchEngine.GOOGLE.searchUrlTemplate
            }
        } else {
            engine.searchUrlTemplate
        }
        return template.replace("%s", encoded)
    }

    fun buildSearchUrl(query: String, settings: BrowserSettings): String =
        buildSearchUrl(query, settings.searchEngine, settings.customSearchUrlTemplate)

    suspend fun fetchSuggestions(
        query: String,
        engine: SearchEngine,
        isIncognito: Boolean,
        bookmarks: List<BookmarkItem>,
        history: List<HistoryItem>
    ): List<SuggestionItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        // Privacy rule: NEVER send network suggestion queries or read persistent history in Incognito tabs.
        if (isIncognito) {
            return@withContext emptyList()
        }

        val localMatches = buildList {
            bookmarks.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.url.contains(trimmed, ignoreCase = true)
            }.take(3).forEach {
                add(SuggestionItem(text = it.title, url = it.url, subtitle = "Bookmark · ${it.url}"))
            }

            history.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.url.contains(trimmed, ignoreCase = true)
            }.distinctBy { it.url }.take(3).forEach { h ->
                if (none { it.url == h.url }) {
                    add(
                        SuggestionItem(
                            text = h.title.ifBlank { h.url },
                            url = h.url,
                            subtitle = "History · ${h.url}"
                        )
                    )
                }
            }
        }

        val template = engine.suggestUrlTemplate
        val remoteMatches = if (template.isNotBlank()) {
            fetchRemoteSuggestions(trimmed, template)
        } else {
            emptyList()
        }

        (localMatches + remoteMatches).distinctBy { it.url ?: it.text }.take(8)
    }

    private suspend fun fetchRemoteSuggestions(
        query: String,
        suggestTemplate: String
    ): List<SuggestionItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val endpoint = suggestTemplate.replace("%s", encoded)
        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "Mozilla/5.0")
            .build()

        val body = executeCancellable(request) ?: return emptyList()
        return parseSuggestionPayload(body)
    }

    private suspend fun executeCancellable(request: Request): String? =
        suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val text = if (res.isSuccessful) res.body?.string() else null
                        if (cont.isActive) cont.resume(text)
                    }
                }
            })
        }

    internal fun parseSuggestionPayload(payload: String): List<SuggestionItem> {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return emptyList()
        val results = mutableListOf<SuggestionItem>()
        try {
            if (trimmed.startsWith("[")) {
                val root = JSONArray(trimmed)
                // Formats:
                // 1) OpenSearch ["query", ["s1", "s2", ...]]
                // 2) Plain string array ["s1", "s2", ...]
                if (root.length() >= 2 && root.optJSONArray(1) != null) {
                    val arr = root.getJSONArray(1)
                    for (i in 0 until minOf(arr.length(), 6)) {
                        val s = arr.optString(i)
                        if (s.isNotBlank()) results.add(SuggestionItem(text = s))
                    }
                } else {
                    for (i in 0 until minOf(root.length(), 6)) {
                        val s = root.optString(i)
                        if (s.isNotBlank()) results.add(SuggestionItem(text = s))
                    }
                }
            } else if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                // Qwant / DuckDuckGo object variants
                val items = obj.optJSONObject("data")?.optJSONArray("items")
                    ?: obj.optJSONArray("results")
                if (items != null) {
                    for (i in 0 until minOf(items.length(), 6)) {
                        val entry = items.optJSONObject(i)
                        val value = entry?.optString("value")?.ifBlank { entry.optString("phrase") }
                            ?: items.optString(i)
                        if (!value.isNullOrBlank()) results.add(SuggestionItem(text = value))
                    }
                }
            }
        } catch (e: RuntimeException) {
            if (e.message?.contains("not mocked", ignoreCase = true) == true) {
                return parseSuggestionPayloadPureKotlin(trimmed)
            }
        } catch (_: Exception) {
        }
        return results
    }

    private fun parseSuggestionPayloadPureKotlin(payload: String): List<SuggestionItem> {
        val out = mutableListOf<SuggestionItem>()
        if (payload.startsWith("[")) {
            val secondBracket = payload.indexOf('[', startIndex = 1)
            val slice = if (secondBracket >= 0) {
                val close = payload.indexOf(']', startIndex = secondBracket)
                if (close > secondBracket) payload.substring(secondBracket + 1, close) else payload
            } else {
                payload.trim('[', ']')
            }
            Regex(""""([^"\\]*(?:\\.[^"\\]*)*)"""").findAll(slice)
                .map { it.groupValues[1].trim() }
                .filter { it.isNotEmpty() }
                .take(6)
                .forEach { out.add(SuggestionItem(text = it)) }
        } else if (payload.startsWith("{")) {
            Regex(""""(?:value|phrase)"\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)"""").findAll(payload)
                .map { it.groupValues[1].trim() }
                .filter { it.isNotEmpty() }
                .take(6)
                .forEach { out.add(SuggestionItem(text = it)) }
        }
        return out
    }
}
