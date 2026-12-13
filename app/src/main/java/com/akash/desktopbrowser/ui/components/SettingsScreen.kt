package com.akash.desktopbrowser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.data.CustomSearchValidation
import com.akash.desktopbrowser.data.FilterListEntity
import com.akash.desktopbrowser.model.AppThemeMode
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.SearchEngine
import com.akash.desktopbrowser.model.WebsiteDarkMode
import com.akash.desktopbrowser.navigation.NavigationController
import com.akash.desktopbrowser.security.GoogleAuthState
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserSettingsScreen(
    settings: BrowserSettings,
    googleAuthState: GoogleAuthState = GoogleAuthState(),
    filterLists: List<FilterListEntity>,
    isUpdatingFilters: Boolean,
    loadedFilterRuleCount: Int,
    onValidateCustomSearch: (String) -> CustomSearchValidation,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSetBrowserEngine: (BrowserEngineType) -> Unit,
    onUpdateFiltersNow: () -> Unit,
    onApplyCustomAdBlockRules: (String) -> Unit,
    onClearSiteData: (Boolean, Boolean, Boolean) -> Unit,
    onClearSiteZoomPreferences: () -> Unit = {},
    onSignInCredentialManager: () -> Unit = {},
    onSignInOAuthPkce: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onSaveGoogleClientIds: (String, String) -> Unit = { _, _ -> },
    onOpenClearBrowsingData: () -> Unit = {},
    onOpenSitePermissions: () -> Unit = {},
    onTrimMemory: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenProjectStudio: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    var customSearchDraft by remember(settings.customSearchUrlTemplate) {
        mutableStateOf(settings.customSearchUrlTemplate)
    }
    var customSearchError by remember { mutableStateOf<String?>(null) }
    var homepageDraft by remember(settings.homepageUrl) { mutableStateOf(settings.homepageUrl) }
    var customFilterUrlsDraft by remember(settings.customFilterListUrls) {
        mutableStateOf(settings.customFilterListUrls)
    }
    var customAdRulesDraft by remember(settings.customAdBlockRules) {
        mutableStateOf(settings.customAdBlockRules)
    }

    val previewUrl = remember(settings.searchEngine, customSearchDraft) {
        NavigationController.buildQuerySearchUrl(
            query = "android desktop browser",
            engine = settings.searchEngine,
            customSearchUrlTemplate = customSearchDraft
        )
    }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US) }
    val lastUpdatedLabel = if (settings.lastFilterListUpdateMs > 0L) {
        dateFormatter.format(Date(settings.lastFilterListUpdateMs))
    } else {
        stringResource(R.string.adblock_never_updated)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to browser"
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // SECTION 0: GOOGLE ACCOUNT & OAUTH 2.0
                var showOAuthConfig by remember { mutableStateOf(false) }
                var webClientIdDraft by remember { mutableStateOf("") }
                var androidClientIdDraft by remember { mutableStateOf("") }

                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_google_account),
                    icon = Icons.Default.AccountCircle
                ) {
                    val account = googleAuthState.account
                    if (account != null) {
                        Text(
                            text = "${account.displayName} (${account.email})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Signed in via ${account.authMethod}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out", fontSize = 12.sp)
                        }
                    } else {
                        Text(
                            text = "Sign in cleanly using Android Credential Manager or OAuth 2.0 PKCE via Chrome Custom Tab / Auth Tab (WebView Google OAuth is blocked per Google security policy).",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSignInCredentialManager,
                                enabled = !googleAuthState.isSigningIn,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_google_credman_button")
                            ) {
                                Text("Credential Manager", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onSignInOAuthPkce,
                                enabled = !googleAuthState.isSigningIn,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_google_pkce_button")
                            ) {
                                Text("OAuth 2.0 PKCE", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    if (!googleAuthState.lastError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(googleAuthState.lastError, fontSize = 11.sp)
                            }
                        }
                    }

                    if (googleAuthState.redirectUri.isNotBlank()) {
                        Text(
                            text = "OAuth Redirect URI: ${googleAuthState.redirectUri}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    TextButton(onClick = { showOAuthConfig = !showOAuthConfig }) {
                        Text(
                            text = if (showOAuthConfig) "Hide OAuth Client ID Settings" else "Configure OAuth Client IDs",
                            fontSize = 12.sp
                        )
                    }

                    if (showOAuthConfig) {
                        OutlinedTextField(
                            value = webClientIdDraft,
                            onValueChange = { webClientIdDraft = it },
                            label = { Text("Google Web OAuth Client ID (Credential Manager)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = androidClientIdDraft,
                            onValueChange = { androidClientIdDraft = it },
                            label = { Text("Google Android OAuth Client ID (PKCE Auth Tab)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSaveGoogleClientIds(webClientIdDraft, androidClientIdDraft) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save OAuth Client IDs")
                        }
                    }
                }

                // SECTION 1: SEARCH (Phase 1 & 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_search),
                    icon = Icons.Default.Search
                ) {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings { it.copy(searchEngine = engine) }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.searchEngine == engine,
                                onClick = {
                                    onUpdateSettings { it.copy(searchEngine = engine) }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.displayName, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                if (engine != SearchEngine.CUSTOM) {
                                    Text(
                                        text = engine.searchUrlTemplate,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (settings.searchEngine == SearchEngine.CUSTOM) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = customSearchDraft,
                            onValueChange = {
                                customSearchDraft = it
                                customSearchError = when (val res = onValidateCustomSearch(it)) {
                                    is CustomSearchValidation.Valid -> null
                                    is CustomSearchValidation.Invalid -> res.errorMessage
                                }
                            },
                            label = { Text(stringResource(R.string.search_custom_template_label)) },
                            placeholder = { Text("https://search.example.com/?q=%s") },
                            isError = customSearchError != null,
                            supportingText = {
                                if (customSearchError != null) {
                                    Text(customSearchError!!, color = MaterialTheme.colorScheme.error)
                                }
                            },
                            singleLine = true,
                            trailingIcon = {
                                TextButton(onClick = {
                                    when (val res = onValidateCustomSearch(customSearchDraft)) {
                                        is CustomSearchValidation.Valid -> {
                                            customSearchError = null
                                            onUpdateSettings {
                                                it.copy(
                                                    searchEngine = SearchEngine.CUSTOM,
                                                    customSearchUrlTemplate = res.template
                                                )
                                            }
                                        }
                                        is CustomSearchValidation.Invalid -> {
                                            customSearchError = res.errorMessage
                                        }
                                    }
                                }) {
                                    Text("Save")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_search_template_input")
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = stringResource(R.string.search_preview_label),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = previewUrl,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // SECTION 2: PRIVACY AND AD BLOCKING (Phase 2 & 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_privacy),
                    icon = Icons.Default.Security
                ) {
                    SettingsToggleRow(
                        title = stringResource(R.string.adblock_global_label),
                        subtitle = "$loadedFilterRuleCount active rules compiled (requests, cosmetic CSS & hosts)",
                        checked = settings.adBlockEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(adBlockEnabled = c) } }
                    )
                    SettingsToggleRow(
                        title = stringResource(R.string.adblock_popups_redirects),
                        subtitle = "Ignore unrequested window.open & rapid cross-origin redirects",
                        checked = settings.blockPopupsAndRedirects,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(blockPopupsAndRedirects = c) } }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.adblock_last_updated, lastUpdatedLabel),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Auto-updates every 7 days via WorkManager (Wi-Fi preferred)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onUpdateFiltersNow,
                            enabled = !isUpdatingFilters,
                            modifier = Modifier.testTag("adblock_update_now_button")
                        ) {
                            if (isUpdatingFilters) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.adblock_updating), fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.adblock_update_now), fontSize = 12.sp)
                            }
                        }
                    }

                    if (filterLists.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Cached Filter Lists:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            filterLists.forEach { list ->
                                Text(
                                    text = "• ${list.name} (${list.ruleCount} rules)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customFilterUrlsDraft,
                        onValueChange = {
                            customFilterUrlsDraft = it
                            onUpdateSettings { s -> s.copy(customFilterListUrls = it) }
                        },
                        label = { Text("Custom Filter List URLs (one https:// URL per line)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customAdRulesDraft,
                        onValueChange = { customAdRulesDraft = it },
                        label = { Text("Custom Ad-Block Rules (e.g. ||example.com^ or ##.ad-slot)") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onApplyCustomAdBlockRules(customAdRulesDraft) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply Custom Rules")
                    }

                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "HTTPS-Only Mode",
                        subtitle = "Automatically upgrade http:// pages to HTTPS and warn before insecure fallback",
                        checked = settings.httpsOnlyModeEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(httpsOnlyModeEnabled = c) } },
                        switchModifier = Modifier.testTag("settings_https_only_switch")
                    )
                    SettingsToggleRow(
                        title = "Send Do Not Track & Global Privacy Control",
                        subtitle = "Attach DNT: 1 and Sec-GPC: 1 headers to outgoing requests",
                        checked = settings.sendDntAndGpcHeaders,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(sendDntAndGpcHeaders = c) } }
                    )
                    SettingsToggleRow(
                        title = "JavaScript",
                        subtitle = "Allow websites and userscripts to execute JavaScript",
                        checked = settings.javaScriptEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(javaScriptEnabled = c) } }
                    )
                    SettingsToggleRow(
                        title = "Cookies & Site Storage",
                        subtitle = "Keep sign-ins active across standard sessions",
                        checked = settings.cookiesEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(cookiesEnabled = c) } }
                    )
                    SettingsToggleRow(
                        title = "Third-Party Cookies",
                        subtitle = "Blocked by default across all tabs for stronger cross-site privacy",
                        checked = settings.thirdPartyCookiesEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(thirdPartyCookiesEnabled = c) } }
                    )
                    SettingsToggleRow(
                        title = "Google Safe Browsing",
                        subtitle = "Warn before dangerous or phishing pages",
                        checked = settings.safeBrowsingEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(safeBrowsingEnabled = c) } }
                    )
                    SettingsToggleRow(
                        title = "Clear Browsing Data on Exit",
                        subtitle = "Automatically clear history, cookies, cache, and site storage when exiting",
                        checked = settings.clearDataOnExit,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(clearDataOnExit = c) } }
                    )

                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "App Lock (Biometric / Screen Lock)",
                        subtitle = "Require authentication after leaving the app and mask app switcher previews",
                        checked = settings.appLockEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(appLockEnabled = c) } },
                        switchModifier = Modifier.testTag("settings_app_lock_switch")
                    )
                    if (settings.appLockEnabled) {
                        Text("Auto-lock timeout", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Immediately", 60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (secs, label) ->
                                FilterChip(
                                    selected = settings.appLockTimeoutSeconds == secs,
                                    onClick = { onUpdateSettings { it.copy(appLockTimeoutSeconds = secs) } },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    SettingsToggleRow(
                        title = "Lock Incognito Tabs",
                        subtitle = "Require biometric or device PIN when returning to Incognito tabs",
                        checked = settings.incognitoLockEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(incognitoLockEnabled = c) } }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenSitePermissions, modifier = Modifier.weight(1f)) {
                            Text("Site Permissions", fontSize = 12.sp)
                        }
                        Button(
                            onClick = onOpenClearBrowsingData,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_clear_browsing_data_button")
                        ) {
                            Text("Clear Data…", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTrimMemory, modifier = Modifier.weight(1f)) {
                            Text("Trim WebView RAM", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onClearSiteData(true, true, true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Quick Clear Cache", fontSize = 12.sp)
                        }
                    }
                }

                // SECTION 3: EXTENSIONS (Phase 3 & 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_extensions),
                    icon = Icons.Default.Extension
                ) {
                    Text(
                        text = stringResource(R.string.extensions_chrome_notice),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Button(
                        onClick = onOpenExtensions,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manage Userscripts & Firefox Add-ons")
                    }
                }

                // SECTION 4: ENGINE (Phase 3B & 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_engine),
                    icon = Icons.Default.Build
                ) {
                    BrowserEngineType.entries.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetBrowserEngine(type) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.browserEngineType == type,
                                onClick = { onSetBrowserEngine(type) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(type.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (type == BrowserEngineType.WEBVIEW) {
                                        "Lightweight native engine with Tampermonkey userscripts & fast ad-blocker. Does not run WebExtension .xpi popups."
                                    } else {
                                        "Default engine with real Mozilla WebExtension (.xpi) execution, popup UI, background scripts, and native page zoom."
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_webview_compat_title),
                        subtitle = stringResource(R.string.settings_webview_compat_subtitle),
                        checked = settings.webViewSoftwareRendering,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(webViewSoftwareRendering = enabled) }
                        },
                        switchModifier = Modifier.testTag("webview_compat_rendering_switch")
                    )
                }

                // SECTION 5: APPEARANCE (Phase 6A & 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_appearance),
                    icon = Icons.Default.Palette
                ) {
                    Text("App Theme", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = stringResource(R.string.theme_amoled_black),
                        subtitle = "Use pure #000000 black surfaces across browser chrome and menus",
                        checked = settings.amoledBlackEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(amoledBlackEnabled = c) } }
                    )

                    Text(
                        text = stringResource(R.string.theme_web_dark_mode),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WebsiteDarkMode.entries.forEach { wMode ->
                            FilterChip(
                                selected = settings.websiteDarkMode == wMode,
                                onClick = { onUpdateSettings { it.copy(websiteDarkMode = wMode) } },
                                label = { Text(wMode.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = stringResource(R.string.theme_scheduled_dark),
                        subtitle = "Automatically activate Dark Mode between ${settings.darkScheduleStartHour}:00 and ${settings.darkScheduleEndHour}:00",
                        checked = settings.scheduledDarkModeEnabled,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(scheduledDarkModeEnabled = c) } }
                    )

                    if (settings.scheduledDarkModeEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(darkScheduleStartHour = (it.darkScheduleStartHour + 1) % 24)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Start: ${settings.darkScheduleStartHour}:00", fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(darkScheduleEndHour = (it.darkScheduleEndHour + 1) % 24)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("End: ${settings.darkScheduleEndHour}:00", fontSize = 12.sp) }
                        }
                    }

                    OutlinedTextField(
                        value = homepageDraft,
                        onValueChange = { homepageDraft = it },
                        label = { Text("Homepage URL") },
                        singleLine = true,
                        trailingIcon = {
                            TextButton(onClick = {
                                onUpdateSettings {
                                    it.copy(homepageUrl = homepageDraft.trim().ifBlank { BrowserConstants.HOME_URL })
                                }
                            }) { Text("Set") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    SettingsToggleRow(
                        title = "Desktop User-Agent by Default",
                        subtitle = "Identify browser as Desktop Chrome 132",
                        checked = settings.desktopModeDefault,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(desktopModeDefault = c) } }
                    )
                    SettingsToggleRow(
                        title = "Show Bookmarks Bar",
                        subtitle = "Display quick desktop bookmarks under toolbar",
                        checked = settings.showBookmarkBar,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(showBookmarkBar = c) } }
                    )

                    HorizontalDivider()
                    Text(
                        text = "Default Page Zoom: ${settings.defaultZoomPercent}% (50% – 300%)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Slider(
                        value = settings.defaultZoomPercent.coerceIn(
                            BrowserConstants.MIN_ZOOM_PERCENT,
                            BrowserConstants.MAX_ZOOM_PERCENT
                        ).toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(
                                BrowserConstants.MIN_ZOOM_PERCENT,
                                BrowserConstants.MAX_ZOOM_PERCENT
                            )
                            onUpdateSettings { it.copy(defaultZoomPercent = snapped) }
                        },
                        valueRange = BrowserConstants.MIN_ZOOM_PERCENT.toFloat()..BrowserConstants.MAX_ZOOM_PERCENT.toFloat(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_default_zoom_slider")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onUpdateSettings { it.copy(defaultZoomPercent = BrowserConstants.DEFAULT_ZOOM_PERCENT) } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset Default (100%)", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onClearSiteZoomPreferences,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_clear_site_zoom_button")
                        ) {
                            Text("Clear Per-Site Zooms", fontSize = 12.sp)
                        }
                    }
                }

                // SECTION 6: ABOUT (Phase 4)
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_about),
                    icon = Icons.Default.Info
                ) {
                    Text(
                        text = "${BrowserConstants.APP_NAME} v${BrowserConstants.APP_VERSION}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Native Kotlin + Jetpack Compose Desktop Browser with AdBlocker, Userscripts, GeckoView WebExtensions contract, Picture-in-Picture, AMOLED Dark Mode, and Project ZIP Export.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    OutlinedButton(
                        onClick = onOpenProjectStudio,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open APK Build & ZIP Export Studio")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = switchModifier
        )
    }
}
