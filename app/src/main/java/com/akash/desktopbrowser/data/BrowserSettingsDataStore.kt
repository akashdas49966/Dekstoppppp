package com.akash.desktopbrowser.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akash.desktopbrowser.model.AppThemeMode
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.HomepageBackground
import com.akash.desktopbrowser.model.SearchEngine
import com.akash.desktopbrowser.model.WebsiteDarkMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

private val Context.browserSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akash_browser_settings"
)

class BrowserSettingsDataStore(context: Context) {

    private val dataStore = context.applicationContext.browserSettingsDataStore

    val settingsFlow: Flow<BrowserSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences())
            else throw exception
        }
        .map { prefs ->
            BrowserSettings(
                searchEngine = SearchEngine.fromId(prefs[KEY_SEARCH_ENGINE]),
                customSearchUrlTemplate = prefs[KEY_CUSTOM_SEARCH_URL] ?: "",
                homepageUrl = prefs[KEY_HOMEPAGE_URL] ?: BrowserConstants.HOME_URL,
                desktopModeDefault = prefs[KEY_DESKTOP_DEFAULT] ?: true,
                themeMode = AppThemeMode.fromId(prefs[KEY_THEME_MODE]),
                amoledBlackEnabled = prefs[KEY_AMOLED_BLACK] ?: false,
                websiteDarkMode = WebsiteDarkMode.fromId(prefs[KEY_WEBSITE_DARK_MODE]),
                scheduledDarkModeEnabled = prefs[KEY_SCHEDULED_DARK] ?: false,
                darkScheduleStartHour = (prefs[KEY_DARK_START_HOUR] ?: 20).coerceIn(0, 23),
                darkScheduleEndHour = (prefs[KEY_DARK_END_HOUR] ?: 7).coerceIn(0, 23),
                isCompactWindowLayout = prefs[KEY_COMPACT_LAYOUT] ?: false,
                fontSizeSp = (prefs[KEY_FONT_SIZE] ?: 16).coerceIn(12, 24),
                defaultZoomPercent = (prefs[KEY_ZOOM_PERCENT] ?: 100).coerceIn(
                    BrowserConstants.MIN_ZOOM_PERCENT,
                    BrowserConstants.MAX_ZOOM_PERCENT
                ),
                maxTabCount = (prefs[KEY_MAX_TABS] ?: 8).coerceIn(4, 16),
                javaScriptEnabled = prefs[KEY_JAVASCRIPT] ?: true,
                cookiesEnabled = prefs[KEY_COOKIES] ?: true,
                thirdPartyCookiesEnabled = prefs[KEY_THIRD_PARTY_COOKIES] ?: false,
                safeBrowsingEnabled = prefs[KEY_SAFE_BROWSING] ?: true,
                httpsOnlyModeEnabled = prefs[KEY_HTTPS_ONLY] ?: true,
                sendDntAndGpcHeaders = prefs[KEY_SEND_DNT_GPC] ?: true,
                clearDataOnExit = prefs[KEY_CLEAR_DATA_ON_EXIT] ?: false,
                appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
                appLockTimeoutSeconds = (prefs[KEY_APP_LOCK_TIMEOUT_SEC] ?: 60).coerceIn(0, 300),
                incognitoLockEnabled = prefs[KEY_INCOGNITO_LOCK_ENABLED] ?: false,
                adBlockEnabled = prefs[KEY_AD_BLOCK] ?: true,
                blockPopupsAndRedirects = prefs[KEY_BLOCK_POPUPS] ?: true,
                customFilterListUrls = prefs[KEY_CUSTOM_FILTER_URLS] ?: "",
                customAdBlockRules = prefs[KEY_CUSTOM_ADBLOCK_RULES] ?: "",
                lastFilterListUpdateMs = prefs[KEY_LAST_FILTER_UPDATE_MS] ?: 0L,
                browserEngineType = BrowserEngineType.fromId(prefs[KEY_BROWSER_ENGINE]),
                webViewSoftwareRendering = prefs[KEY_WEBVIEW_SOFTWARE_RENDERING]
                    ?: defaultSoftwareRenderingForEnvironment(),
                showBookmarkBar = prefs[KEY_SHOW_BOOKMARK_BAR] ?: true,
                showHomepageShortcuts = prefs[KEY_SHOW_SHORTCUTS] ?: true,
                showRecentlyVisited = prefs[KEY_SHOW_RECENTS] ?: true,
                homepageBackground = HomepageBackground.fromId(prefs[KEY_HOMEPAGE_BG]),
                customBackgroundUrl = prefs[KEY_CUSTOM_BG_URL] ?: ""
            )
        }

    val searchEngineFlow: Flow<Pair<SearchEngine, String>> =
        settingsFlow.map { it.searchEngine to it.customSearchUrlTemplate }

    suspend fun updateSettings(settings: BrowserSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_SEARCH_ENGINE] = settings.searchEngine.id
            prefs[KEY_CUSTOM_SEARCH_URL] = settings.customSearchUrlTemplate
            prefs[KEY_HOMEPAGE_URL] = settings.homepageUrl
            prefs[KEY_DESKTOP_DEFAULT] = settings.desktopModeDefault
            prefs[KEY_THEME_MODE] = settings.themeMode.id
            prefs[KEY_AMOLED_BLACK] = settings.amoledBlackEnabled
            prefs[KEY_WEBSITE_DARK_MODE] = settings.websiteDarkMode.id
            prefs[KEY_SCHEDULED_DARK] = settings.scheduledDarkModeEnabled
            prefs[KEY_DARK_START_HOUR] = settings.darkScheduleStartHour.coerceIn(0, 23)
            prefs[KEY_DARK_END_HOUR] = settings.darkScheduleEndHour.coerceIn(0, 23)
            prefs[KEY_COMPACT_LAYOUT] = settings.isCompactWindowLayout
            prefs[KEY_FONT_SIZE] = settings.fontSizeSp.coerceIn(12, 24)
            prefs[KEY_ZOOM_PERCENT] = settings.defaultZoomPercent.coerceIn(
                BrowserConstants.MIN_ZOOM_PERCENT,
                BrowserConstants.MAX_ZOOM_PERCENT
            )
            prefs[KEY_MAX_TABS] = settings.maxTabCount.coerceIn(4, 16)
            prefs[KEY_JAVASCRIPT] = settings.javaScriptEnabled
            prefs[KEY_COOKIES] = settings.cookiesEnabled
            prefs[KEY_THIRD_PARTY_COOKIES] = settings.thirdPartyCookiesEnabled
            prefs[KEY_SAFE_BROWSING] = settings.safeBrowsingEnabled
            prefs[KEY_HTTPS_ONLY] = settings.httpsOnlyModeEnabled
            prefs[KEY_SEND_DNT_GPC] = settings.sendDntAndGpcHeaders
            prefs[KEY_CLEAR_DATA_ON_EXIT] = settings.clearDataOnExit
            prefs[KEY_APP_LOCK_ENABLED] = settings.appLockEnabled
            prefs[KEY_APP_LOCK_TIMEOUT_SEC] = settings.appLockTimeoutSeconds.coerceIn(0, 300)
            prefs[KEY_INCOGNITO_LOCK_ENABLED] = settings.incognitoLockEnabled
            prefs[KEY_AD_BLOCK] = settings.adBlockEnabled
            prefs[KEY_BLOCK_POPUPS] = settings.blockPopupsAndRedirects
            prefs[KEY_CUSTOM_FILTER_URLS] = settings.customFilterListUrls
            prefs[KEY_CUSTOM_ADBLOCK_RULES] = settings.customAdBlockRules
            prefs[KEY_LAST_FILTER_UPDATE_MS] = settings.lastFilterListUpdateMs
            prefs[KEY_BROWSER_ENGINE] = settings.browserEngineType.id
            prefs[KEY_WEBVIEW_SOFTWARE_RENDERING] = settings.webViewSoftwareRendering
            prefs[KEY_SHOW_BOOKMARK_BAR] = settings.showBookmarkBar
            prefs[KEY_SHOW_SHORTCUTS] = settings.showHomepageShortcuts
            prefs[KEY_SHOW_RECENTS] = settings.showRecentlyVisited
            prefs[KEY_HOMEPAGE_BG] = settings.homepageBackground.id
            prefs[KEY_CUSTOM_BG_URL] = settings.customBackgroundUrl
        }
    }

    suspend fun updateFilterLastUpdatedTimestamp(timestampMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_FILTER_UPDATE_MS] = timestampMs
        }
    }

    companion object {
        private val KEY_SEARCH_ENGINE = stringPreferencesKey("search_engine")
        private val KEY_CUSTOM_SEARCH_URL = stringPreferencesKey("custom_search_url")
        private val KEY_HOMEPAGE_URL = stringPreferencesKey("homepage_url")
        private val KEY_DESKTOP_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black_enabled")
        private val KEY_WEBSITE_DARK_MODE = stringPreferencesKey("website_dark_mode")
        private val KEY_SCHEDULED_DARK = booleanPreferencesKey("scheduled_dark_mode")
        private val KEY_DARK_START_HOUR = intPreferencesKey("dark_schedule_start_hour")
        private val KEY_DARK_END_HOUR = intPreferencesKey("dark_schedule_end_hour")
        private val KEY_COMPACT_LAYOUT = booleanPreferencesKey("is_compact_window_layout")
        private val KEY_FONT_SIZE = intPreferencesKey("font_size_sp")
        private val KEY_ZOOM_PERCENT = intPreferencesKey("default_zoom_percent")
        private val KEY_MAX_TABS = intPreferencesKey("max_tab_count")
        private val KEY_JAVASCRIPT = booleanPreferencesKey("javascript_enabled")
        private val KEY_COOKIES = booleanPreferencesKey("cookies_enabled")
        private val KEY_THIRD_PARTY_COOKIES = booleanPreferencesKey("third_party_cookies")
        private val KEY_SAFE_BROWSING = booleanPreferencesKey("safe_browsing_enabled")
        private val KEY_HTTPS_ONLY = booleanPreferencesKey("https_only_mode_enabled")
        private val KEY_SEND_DNT_GPC = booleanPreferencesKey("send_dnt_and_gpc_headers")
        private val KEY_CLEAR_DATA_ON_EXIT = booleanPreferencesKey("clear_data_on_exit")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_APP_LOCK_TIMEOUT_SEC = intPreferencesKey("app_lock_timeout_seconds")
        private val KEY_INCOGNITO_LOCK_ENABLED = booleanPreferencesKey("incognito_lock_enabled")
        private val KEY_AD_BLOCK = booleanPreferencesKey("ad_block_enabled")
        private val KEY_BLOCK_POPUPS = booleanPreferencesKey("block_popups_redirects")
        private val KEY_CUSTOM_FILTER_URLS = stringPreferencesKey("custom_filter_list_urls")
        private val KEY_CUSTOM_ADBLOCK_RULES = stringPreferencesKey("custom_adblock_rules")
        private val KEY_LAST_FILTER_UPDATE_MS = longPreferencesKey("last_filter_list_update_ms")
        private val KEY_BROWSER_ENGINE = stringPreferencesKey("browser_engine_type")
        private val KEY_WEBVIEW_SOFTWARE_RENDERING = booleanPreferencesKey("webview_software_rendering")
        private val KEY_SHOW_BOOKMARK_BAR = booleanPreferencesKey("show_bookmark_bar")
        private val KEY_SHOW_SHORTCUTS = booleanPreferencesKey("show_homepage_shortcuts")
        private val KEY_SHOW_RECENTS = booleanPreferencesKey("show_recently_visited")
        private val KEY_HOMEPAGE_BG = stringPreferencesKey("homepage_bg")
        private val KEY_CUSTOM_BG_URL = stringPreferencesKey("custom_bg_url")

        private fun defaultSoftwareRenderingForEnvironment(): Boolean {
            val hardware = Build.HARDWARE.orEmpty().lowercase()
            val product = Build.PRODUCT.orEmpty().lowercase()
            val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
            val model = Build.MODEL.orEmpty().lowercase()
            val isEmulator = hardware.contains("ranchu") ||
                hardware.contains("goldfish") ||
                hardware.contains("cuttlefish") ||
                hardware.contains("vsoc") ||
                product.contains("sdk_gphone") ||
                product.contains("emulator") ||
                model.contains("emulator") ||
                model.contains("android sdk built for") ||
                fingerprint.contains("generic")
            if (!isEmulator) return false

            val hasRenderNode = runCatching {
                val driDir = File("/dev/dri")
                driDir.exists() && driDir.listFiles()?.any { it.name.startsWith("renderD") } == true
            }.getOrDefault(false)
            return !hasRenderNode
        }
    }
}
