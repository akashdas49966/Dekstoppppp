package com.akash.desktopbrowser.model

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: LIGHT
    }
}

enum class WebsiteDarkMode(val id: String, val label: String) {
    AUTO("auto", "Auto (follow app theme)"),
    ON("on", "Always Dark"),
    OFF("off", "Always Light");

    companion object {
        fun fromId(id: String?): WebsiteDarkMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class BrowserEngineType(val id: String, val label: String) {
    WEBVIEW("webview", "System WebView"),
    GECKOVIEW("geckoview", "Firefox GeckoView (WebExtensions)");

    companion object {
        fun fromId(id: String?): BrowserEngineType =
            entries.firstOrNull { it.id == id } ?: GECKOVIEW
    }
}

data class BrowserSettings(
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val customSearchUrlTemplate: String = "",
    val homepageUrl: String = BrowserConstants.HOME_URL,
    val desktopModeDefault: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val amoledBlackEnabled: Boolean = false,
    val websiteDarkMode: WebsiteDarkMode = WebsiteDarkMode.AUTO,
    val scheduledDarkModeEnabled: Boolean = false,
    val darkScheduleStartHour: Int = 20,
    val darkScheduleEndHour: Int = 7,
    val isCompactWindowLayout: Boolean = false,
    val fontSizeSp: Int = 16,
    val defaultZoomPercent: Int = 100,
    val maxTabCount: Int = 8,
    val javaScriptEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val thirdPartyCookiesEnabled: Boolean = false,
    val safeBrowsingEnabled: Boolean = true,
    val httpsOnlyModeEnabled: Boolean = true,
    val sendDntAndGpcHeaders: Boolean = true,
    val clearDataOnExit: Boolean = false,
    val appLockEnabled: Boolean = false,
    val appLockTimeoutSeconds: Int = 60,
    val incognitoLockEnabled: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val blockPopupsAndRedirects: Boolean = true,
    val customFilterListUrls: String = "",
    val customAdBlockRules: String = "",
    val lastFilterListUpdateMs: Long = 0L,
    val browserEngineType: BrowserEngineType = BrowserEngineType.GECKOVIEW,
    val webViewSoftwareRendering: Boolean = false,
    val showBookmarkBar: Boolean = true,
    val showHomepageShortcuts: Boolean = true,
    val showRecentlyVisited: Boolean = true,
    val homepageBackground: HomepageBackground = HomepageBackground.CLEAN_WHITE,
    val customBackgroundUrl: String = "",
    val downloadLocationLabel: String = "Internal Storage / Downloads (System Downloads)"
)
