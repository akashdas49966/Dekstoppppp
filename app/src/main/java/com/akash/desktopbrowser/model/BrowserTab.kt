package com.akash.desktopbrowser.model

import androidx.annotation.DrawableRes
import com.example.R
import java.util.UUID

object BrowserConstants {
    const val APP_NAME = "AKASH Desktop Browser"
    const val APP_VERSION = "2.0.0"
    const val HOME_URL = "about:home"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"

    const val MIN_ZOOM_PERCENT = 50
    const val MAX_ZOOM_PERCENT = 300
    const val DEFAULT_ZOOM_PERCENT = 100
    val ZOOM_STEPS = listOf(50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200, 250, 300)

    fun nextZoomStep(currentPercent: Int, zoomIn: Boolean): Int {
        val clamped = currentPercent.coerceIn(MIN_ZOOM_PERCENT, MAX_ZOOM_PERCENT)
        return if (zoomIn) {
            ZOOM_STEPS.firstOrNull { it > clamped } ?: MAX_ZOOM_PERCENT
        } else {
            ZOOM_STEPS.lastOrNull { it < clamped } ?: MIN_ZOOM_PERCENT
        }
    }
}

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val searchUrlTemplate: String,
    val suggestUrlTemplate: String,
    @DrawableRes val iconRes: Int = R.drawable.ic_search_engine_default
) {
    GOOGLE(
        id = "google",
        displayName = "Google",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        suggestUrlTemplate = "https://suggestqueries.google.com/complete/search?client=firefox&q=%s"
    ),
    DUCKDUCKGO(
        id = "duckduckgo",
        displayName = "DuckDuckGo",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        suggestUrlTemplate = "https://duckduckgo.com/ac/?q=%s&type=list"
    ),
    BING(
        id = "bing",
        displayName = "Bing",
        searchUrlTemplate = "https://www.bing.com/search?q=%s",
        suggestUrlTemplate = "https://api.bing.com/osjson.aspx?query=%s"
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave Search",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        suggestUrlTemplate = "https://search.brave.com/api/suggest?q=%s"
    ),
    YAHOO(
        id = "yahoo",
        displayName = "Yahoo",
        searchUrlTemplate = "https://search.yahoo.com/search?p=%s",
        suggestUrlTemplate = "https://search.yahoo.com/sugg/ff?output=fxjson&command=%s"
    ),
    ECOSIA(
        id = "ecosia",
        displayName = "Ecosia",
        searchUrlTemplate = "https://www.ecosia.org/search?q=%s",
        suggestUrlTemplate = "https://ac.ecosia.org/?q=%s"
    ),
    STARTPAGE(
        id = "startpage",
        displayName = "Startpage",
        searchUrlTemplate = "https://www.startpage.com/sp/search?query=%s",
        suggestUrlTemplate = "https://www.startpage.com/osuggestions?q=%s"
    ),
    QWANT(
        id = "qwant",
        displayName = "Qwant",
        searchUrlTemplate = "https://www.qwant.com/?q=%s",
        suggestUrlTemplate = "https://api.qwant.com/v3/suggest/?q=%s&locale=en_US"
    ),
    YANDEX(
        id = "yandex",
        displayName = "Yandex",
        searchUrlTemplate = "https://yandex.com/search/?text=%s",
        suggestUrlTemplate = "https://suggest.yandex.com/suggest-ff.cgi?part=%s"
    ),
    WIKIPEDIA(
        id = "wikipedia",
        displayName = "Wikipedia",
        searchUrlTemplate = "https://en.wikipedia.org/w/index.php?search=%s",
        suggestUrlTemplate = "https://en.wikipedia.org/w/api.php?action=opensearch&search=%s"
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        suggestUrlTemplate = ""
    );

    companion object {
        fun fromId(id: String?): SearchEngine =
            entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

enum class HomepageBackground(
    val id: String,
    val label: String,
    val colorHex: Long,
    val isDark: Boolean
) {
    CLEAN_WHITE("white", "Clean White", 0xFFFFFFFF, false),
    SOFT_SLATE("slate", "Soft Slate", 0xFFF4F6F9, false),
    WARM_PAPER("warm", "Warm Paper", 0xFFFAF7F2, false),
    SKY_MIST("sky", "Sky Mist", 0xFFEFF5FB, false),
    CHARCOAL_DARK("charcoal", "Charcoal Dark", 0xFF1F2227, true),
    CUSTOM_IMAGE("custom_image", "Custom Image URL", 0xFFFFFFFF, false);

    companion object {
        fun fromId(id: String?): HomepageBackground =
            entries.firstOrNull { it.id == id } ?: CLEAN_WHITE
    }
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = BrowserConstants.HOME_URL,
    val title: String = "New Tab",
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = true,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorMessage: String? = null,
    val sslErrorMessage: String? = null,
    val sslErrorFailingUrl: String? = null,
    val httpsUpgradeFailedUrl: String? = null,
    val httpsFallbackOriginalUrl: String? = null,
    val safeBrowsingWarningUrl: String? = null,
    val safeBrowsingThreatLabel: String? = null,
    val isRendererUnresponsive: Boolean = false,
    val rendererTerminatedMessage: String? = null,
    val consecutiveRendererCrashes: Int = 0,
    val pendingRendererRecovery: Boolean = false,
    val webViewGeneration: Int = 0,
    val zoomPercent: Int = 100,
    val sortOrder: Int = 0
)
