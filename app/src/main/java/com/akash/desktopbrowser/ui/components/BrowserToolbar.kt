package com.akash.desktopbrowser.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.model.BookmarkItem
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.model.SuggestionItem
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import com.example.R

@Composable
fun BrowserToolbar(
    activeTab: BrowserTab?,
    addressInput: String,
    searchEngineName: String,
    isBookmarked: Boolean,
    isCompactChrome: Boolean,
    blockedCount: Int,
    activeExtensionCount: Int,
    adBlockActiveForSite: Boolean,
    suggestions: List<SuggestionItem>,
    showSuggestions: Boolean,
    addressFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefreshOrStop: () -> Unit,
    onHome: () -> Unit,
    onAddressChange: (String) -> Unit,
    onAddressSubmit: (String) -> Unit,
    onSuggestionSelected: (SuggestionItem) -> Unit,
    onDismissSuggestions: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onOpenZoomPopover: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onSharePage: () -> Unit,
    onOpenGoogleAccount: () -> Unit,
    onOpenSiteControls: () -> Unit,
    onOpenExtensionPanel: () -> Unit,
    onOpenExtensionsManager: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenIncognitoTab: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProjectStudio: () -> Unit,
    onSecurityBadgeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalChromePalette.current
    var overflowExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.toolbarBackground
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompactChrome) 40.dp else 46.dp)
                    .padding(horizontal = if (isCompactChrome) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    enabled = activeTab?.canGoBack == true || (activeTab?.url != null && activeTab.url != BrowserConstants.HOME_URL),
                    isCompact = isCompactChrome,
                    testTag = "nav_back_button",
                    onClick = onBack
                )
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.nav_forward),
                    enabled = activeTab?.canGoForward == true,
                    isCompact = isCompactChrome,
                    testTag = "nav_forward_button",
                    onClick = onForward
                )
                ToolbarIconButton(
                    icon = if (activeTab?.isLoading == true) Icons.Default.Close else Icons.Default.Refresh,
                    contentDescription = stringResource(if (activeTab?.isLoading == true) R.string.nav_stop else R.string.nav_reload),
                    enabled = true,
                    isCompact = isCompactChrome,
                    testTag = "nav_reload_button",
                    onClick = onRefreshOrStop
                )
                if (!isCompactChrome) {
                    ToolbarIconButton(
                        icon = Icons.Default.Home,
                        contentDescription = stringResource(R.string.nav_home),
                        enabled = true,
                        isCompact = false,
                        testTag = "nav_home_button",
                        onClick = onHome
                    )
                }

                Spacer(Modifier.width(4.dp))

                AddressBar(
                    input = addressInput,
                    currentUrl = activeTab?.url ?: "",
                    searchEngineName = searchEngineName,
                    isBookmarked = isBookmarked,
                    isDesktopMode = activeTab?.isDesktopMode ?: true,
                    isCompactChrome = isCompactChrome,
                    zoomPercent = activeTab?.zoomPercent ?: BrowserConstants.DEFAULT_ZOOM_PERCENT,
                    hasSslError = !activeTab?.sslErrorMessage.isNullOrBlank(),
                    suggestions = suggestions,
                    showSuggestions = showSuggestions,
                    focusRequester = addressFocusRequester,
                    onInputChange = onAddressChange,
                    onSubmit = onAddressSubmit,
                    onSuggestionSelected = onSuggestionSelected,
                    onDismissSuggestions = onDismissSuggestions,
                    onToggleBookmark = onToggleBookmark,
                    onToggleDesktopMode = onToggleDesktopMode,
                    onZoomClick = onOpenZoomPopover,
                    onSecurityBadgeClick = onSecurityBadgeClick,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )

                // Ad Blocker Shield button with blocked count badge
                IconButton(
                    onClick = onOpenSiteControls,
                    modifier = Modifier
                        .size(if (isCompactChrome) 30.dp else 34.dp)
                        .testTag("toolbar_shield_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (blockedCount > 0) {
                                Badge {
                                    Text(
                                        text = if (blockedCount > 99) "99+" else blockedCount.toString(),
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = stringResource(R.string.toolbar_shield),
                            tint = if (adBlockActiveForSite) palette.accentBlue else palette.secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Puzzle (Extensions Popup Panel) button visible across screen widths
                IconButton(
                    onClick = onOpenExtensionPanel,
                    modifier = Modifier
                        .size(if (isCompactChrome) 30.dp else 34.dp)
                        .testTag("extensions_puzzle_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (activeExtensionCount > 0) {
                                Badge {
                                    Text(
                                        text = if (activeExtensionCount > 9) "9+" else activeExtensionCount.toString(),
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = stringResource(R.string.toolbar_extensions_puzzle),
                            tint = if (activeExtensionCount > 0) palette.accentBlue else palette.primaryText,
                            modifier = Modifier.size(if (isCompactChrome) 17.dp else 18.dp)
                        )
                    }
                }

                if (!isCompactChrome) {
                    ToolbarIconButton(
                        icon = Icons.Default.FolderZip,
                        contentDescription = stringResource(R.string.toolbar_project_studio),
                        enabled = true,
                        isCompact = false,
                        testTag = "open_project_studio_button",
                        onClick = onOpenProjectStudio
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.Bookmarks,
                        contentDescription = stringResource(R.string.toolbar_bookmarks),
                        enabled = true,
                        isCompact = false,
                        testTag = "open_bookmarks_button",
                        onClick = onOpenBookmarks
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.Download,
                        contentDescription = stringResource(R.string.toolbar_downloads),
                        enabled = true,
                        isCompact = false,
                        testTag = "open_downloads_button",
                        onClick = onOpenDownloads
                    )
                }

                Box {
                    ToolbarIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.toolbar_menu),
                        enabled = true,
                        isCompact = isCompactChrome,
                        testTag = "browser_menu_button",
                        onClick = { overflowExpanded = true }
                    )

                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_google_account)) },
                            leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenGoogleAccount()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.site_controls_title)) },
                            leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenSiteControls()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.toolbar_extensions_puzzle)) },
                            leadingIcon = { Icon(Icons.Default.Extension, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenExtensionPanel()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_manage_extensions)) },
                            leadingIcon = { Icon(Icons.Default.Extension, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenExtensionsManager()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.toolbar_project_studio)) },
                            leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenProjectStudio()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Incognito Tab") },
                            leadingIcon = { Icon(Icons.Default.PrivacyTip, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenIncognitoTab()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("History") },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenHistory()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bookmarks") },
                            leadingIcon = { Icon(Icons.Default.Bookmarks, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenBookmarks()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Downloads") },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenDownloads()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_find_in_page)) },
                            leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenFindInPage()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_share_page)) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onSharePage()
                            }
                        )
                        HorizontalDivider()
                        val zoomVal = activeTab?.zoomPercent ?: BrowserConstants.DEFAULT_ZOOM_PERCENT
                        DropdownMenuItem(
                            text = { Text("Zoom ($zoomVal%) — Controls") },
                            leadingIcon = { Icon(Icons.Default.ZoomIn, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenZoomPopover()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Zoom In (+)") },
                            leadingIcon = { Icon(Icons.Default.ZoomIn, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onZoomIn()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Zoom Out (-)") },
                            leadingIcon = { Icon(Icons.Default.ZoomOut, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onZoomOut()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset Zoom (100%)") },
                            leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onResetZoom()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_title)) },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenSettings()
                            }
                        )
                    }
                }
            }

            if (activeTab?.isLoading == true) {
                LinearProgressIndicator(
                    progress = { (activeTab.progress.coerceIn(5, 100) / 100f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = palette.accentBlue,
                    trackColor = palette.dividerColor.copy(alpha = 0.25f)
                )
            } else {
                HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun DesktopBookmarkBar(
    bookmarks: List<BookmarkItem>,
    onOpenBookmark: (String) -> Unit,
    onManageBookmarks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalChromePalette.current
    val scroll = rememberScrollState()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp),
        color = palette.bookmarkBarBackground
    ) {
        Column {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .horizontalScroll(scroll)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bookmarks.take(14).forEach { bm ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.surfaceCard,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenBookmark(bm.url) }
                            .testTag("bookmark_bar_item_${bm.id}")
                    ) {
                        Text(
                            text = bm.title,
                            color = palette.primaryText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 140.dp)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Manage...",
                    color = palette.accentBlue,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onManageBookmarks)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("bookmark_bar_manage_button")
                )
            }
            HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    isCompact: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalChromePalette.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(if (isCompact) 30.dp else 34.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) palette.primaryText else palette.secondaryText.copy(alpha = 0.45f),
            modifier = Modifier.size(if (isCompact) 16.dp else 18.dp)
        )
    }
}
