package com.akash.desktopbrowser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.manager.IncognitoManager
import com.akash.desktopbrowser.model.BookmarkFolder
import com.akash.desktopbrowser.model.BookmarkItem
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.model.BrowserTab
import com.akash.desktopbrowser.model.DownloadItem
import com.akash.desktopbrowser.model.DownloadState
import com.akash.desktopbrowser.model.HistoryClearRange
import com.akash.desktopbrowser.model.HistoryItem
import com.akash.desktopbrowser.model.HomepageBackground
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TabSearchDialog(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tabs, query) {
        if (query.isBlank()) tabs
        else tabs.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.url.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open Tabs (${tabs.size})") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Filter open tabs") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(filtered, key = { it.id }) { tab ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (tab.id == activeTabId) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (tab.isIncognito) "[Incognito] ${tab.title}" else tab.title,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tab.url,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onCloseTab(tab.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close tab", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    onNewIncognitoTab()
                    onDismiss()
                }) { Text("+ Incognito") }
                Button(onClick = {
                    onNewTab()
                    onDismiss()
                }) { Text("+ New Tab") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun BookmarksManagerDialog(
    folders: List<BookmarkFolder>,
    bookmarks: List<BookmarkItem>,
    onOpenUrl: (String) -> Unit,
    onEditBookmark: (BookmarkItem?) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var newFolderName by remember { mutableStateOf("") }
    val shown = remember(bookmarks, selectedFolderId) {
        if (selectedFolderId == null) bookmarks
        else bookmarks.filter { it.folderId == selectedFolderId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bookmarks Manager") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("New folder") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(newFolderName)
                            newFolderName = ""
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Create folder")
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null },
                        label = { Text("All (${bookmarks.size})", fontSize = 11.sp) }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(folder.name, fontSize = 11.sp)
                                }
                            }
                        )
                    }
                }
                if (selectedFolderId != null && selectedFolderId != BookmarkItem.DEFAULT_FOLDER_ID) {
                    TextButton(onClick = {
                        selectedFolderId?.let(onDeleteFolder)
                        selectedFolderId = null
                    }) {
                        Text("Delete selected folder")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(shown, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenUrl(item.url)
                                    onDismiss()
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.url, fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onEditBookmark(item) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit bookmark", modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDeleteBookmark(item.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onEditBookmark(null) }) { Text("+ Add Bookmark") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun EditBookmarkDialog(
    initial: BookmarkItem?,
    defaultTitle: String,
    defaultUrl: String,
    folders: List<BookmarkFolder>,
    onSave: (id: String?, title: String, url: String, folderId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: defaultTitle) }
    var url by remember { mutableStateOf(initial?.url ?: defaultUrl) }
    var folderId by remember { mutableStateOf(initial?.folderId ?: BookmarkItem.DEFAULT_FOLDER_ID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Bookmark" else "Edit Bookmark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Folder", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                folders.forEach { f ->
                    FilterChip(
                        selected = folderId == f.id,
                        onClick = { folderId = f.id },
                        label = { Text(f.name) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (url.isNotBlank()) onSave(initial?.id, title, url, folderId)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryManagerDialog(
    history: List<HistoryItem>,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearRange: (HistoryClearRange) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    val filtered = remember(history, query) {
        if (query.isBlank()) history
        else history.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.url.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Browsing History") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search history") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("Clear browsing history:", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HistoryClearRange.entries.forEach { range ->
                        OutlinedButton(
                            onClick = { onClearRange(range) },
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(range.label, fontSize = 10.sp)
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                if (filtered.isEmpty()) {
                    Text("No history entries recorded.", fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(filtered, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenUrl(item.url)
                                        onDismiss()
                                    }
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${fmt.format(Date(item.visitedAt))} · ${item.url}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDeleteItem(item.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete history entry", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun DownloadsManagerDialog(
    downloads: List<DownloadItem>,
    onOpenFile: (DownloadItem) -> Unit,
    onRetry: (DownloadItem) -> Unit,
    onCancelOrDelete: (DownloadItem) -> Unit,
    onOpenSystemDownloads: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Downloads Manager") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (downloads.isEmpty()) {
                    Text(
                        "No downloads yet. Files downloaded from webpages will track live progress here.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(downloads, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = item.fileName,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(item.state.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (item.state == DownloadState.DOWNLOADING && item.totalBytes > 0L) {
                                        Spacer(Modifier.height(4.dp))
                                        val pct = (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                                        LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                                    }
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        if (item.state == DownloadState.COMPLETED) {
                                            TextButton(onClick = { onOpenFile(item) }) {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Open", fontSize = 12.sp)
                                            }
                                        }
                                        if (item.state == DownloadState.FAILED || item.state == DownloadState.CANCELLED) {
                                            TextButton(onClick = { onRetry(item) }) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Retry", fontSize = 12.sp)
                                            }
                                        }
                                        TextButton(onClick = { onCancelOrDelete(item) }) {
                                            Text("Remove", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (downloads.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) { Text("Clear List") }
                }
                Button(onClick = onOpenSystemDownloads) { Text("System Downloads") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun CloseConfirmDialog(
    tabCount: Int,
    onCloseThisTab: () -> Unit,
    onCloseAllTabs: () -> Unit,
    onExitApp: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.close_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (tabCount > 1) {
                        stringResource(R.string.close_dialog_multi_msg, tabCount)
                    } else {
                        stringResource(R.string.close_dialog_single_msg)
                    },
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                if (tabCount > 1) {
                    OutlinedButton(
                        onClick = onCloseThisTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_this_tab_button")
                    ) {
                        Text(stringResource(R.string.close_this_tab))
                    }
                    OutlinedButton(
                        onClick = onCloseAllTabs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_all_tabs_button")
                    ) {
                        Text(stringResource(R.string.close_all_tabs))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onExitApp,
                modifier = Modifier.testTag("confirm_exit_app_button")
            ) {
                Text(stringResource(R.string.exit_app))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AddShortcutDialog(
    onSave: (title: String, url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Homepage Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (e.g. github.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (url.isNotBlank()) onSave(title, url) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeHomepageDialog(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var customUrl by remember(settings.customBackgroundUrl) { mutableStateOf(settings.customBackgroundUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Homepage") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Background Style", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HomepageBackground.entries.forEach { bg ->
                        FilterChip(
                            selected = settings.homepageBackground == bg,
                            onClick = { onUpdateSettings { it.copy(homepageBackground = bg) } },
                            label = { Text(bg.label, fontSize = 11.sp) }
                        )
                    }
                }
                if (settings.homepageBackground == HomepageBackground.CUSTOM_IMAGE) {
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        label = { Text("Background Image HTTPS URL") },
                        singleLine = true,
                        trailingIcon = {
                            TextButton(onClick = {
                                onUpdateSettings { it.copy(customBackgroundUrl = customUrl.trim()) }
                            }) { Text("Load") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SettingSwitchRow(
                    title = "Show Quick Shortcuts",
                    subtitle = "Display shortcut icons below search bar",
                    checked = settings.showHomepageShortcuts,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(showHomepageShortcuts = c) } }
                )
                SettingSwitchRow(
                    title = "Show Recently Visited",
                    subtitle = "Display recent pages on the New Tab page",
                    checked = settings.showRecentlyVisited,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(showRecentlyVisited = c) } }
                )
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun GoogleAppsLauncherDialog(
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val apps = listOf(
        "Google Search" to "https://www.google.com",
        "Gmail" to "https://mail.google.com",
        "Google Drive" to "https://drive.google.com",
        "Google Docs" to "https://docs.google.com",
        "Google Sheets" to "https://sheets.google.com",
        "Google Calendar" to "https://calendar.google.com",
        "YouTube" to "https://www.youtube.com",
        "Google Maps" to "https://maps.google.com",
        "GitHub" to "https://github.com"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Web Apps") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                items(apps) { (name, url) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onOpenUrl(url)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(url.removePrefix("https://"), fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun IncognitoDisclosureDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.PrivacyTip, contentDescription = null) },
        title = { Text("Incognito Privacy Disclosure") },
        text = { Text(IncognitoManager.PRIVACY_LIMITATION_SUMMARY, fontSize = 13.sp) },
        confirmButton = { Button(onClick = onDismiss) { Text("Got it") } }
    )
}

@Composable
fun SecurityStatusDialog(
    url: String,
    sslErrorMessage: String?,
    safeBrowsingEnabled: Boolean,
    adBlockEnabled: Boolean,
    onDismiss: () -> Unit
) {
    val isHttps = url.startsWith("https://", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, contentDescription = null) },
        title = {
            Text(
                when {
                    !sslErrorMessage.isNullOrBlank() -> "Certificate Blocked (Strict SSL)"
                    isHttps -> "Connection is Secure (HTTPS)"
                    else -> "Page Connection Info"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("URL: ${url.ifBlank { "about:home" }}", fontSize = 12.sp)
                if (!sslErrorMessage.isNullOrBlank()) {
                    Text(sslErrorMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Text(
                    "Safe Browsing: ${if (safeBrowsingEnabled) "Active" else "Off"}",
                    fontSize = 12.sp
                )
                Text(
                    "Ad & Tracker Blocker: ${if (adBlockEnabled) "Active" else "Off"}",
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } }
    )
}
