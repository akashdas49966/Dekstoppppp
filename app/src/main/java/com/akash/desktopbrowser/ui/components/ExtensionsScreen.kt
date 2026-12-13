package com.akash.desktopbrowser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.data.InstalledAddonEntity
import com.akash.desktopbrowser.data.UserscriptEntity
import com.akash.desktopbrowser.extension.ExtensionRuntimeError
import com.akash.desktopbrowser.extension.FirefoxAddonCatalogItem
import com.akash.desktopbrowser.extension.InstalledGeckoExtensionUi
import com.akash.desktopbrowser.extension.PendingUserscriptInstall
import com.akash.desktopbrowser.extension.UserscriptMetadataParser
import com.akash.desktopbrowser.model.BrowserEngineType
import com.example.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtensionsAndAddonsScreen(
    geckoExtensions: List<InstalledGeckoExtensionUi>,
    extensionErrors: List<ExtensionRuntimeError>,
    isInstallingExtension: Boolean,
    userscripts: List<UserscriptEntity>,
    installedAddons: List<InstalledAddonEntity>,
    amoResults: List<FirefoxAddonCatalogItem>,
    isSearchingAddons: Boolean,
    browserEngineType: BrowserEngineType,
    pendingUserscript: PendingUserscriptInstall?,
    editingUserscript: UserscriptEntity?,
    pendingAddon: FirefoxAddonCatalogItem?,
    initialTab: Int = 0,
    onSwitchToGeckoView: () -> Unit,
    onPickXpiPackageFile: () -> Unit,
    onPickUnpackedExtensionDir: () -> Unit,
    onInstallXpiFromUrl: (String) -> Unit,
    onRestoreSampleExtensions: () -> Unit,
    onOpenExtensionPopup: (String) -> Unit,
    onOpenExtensionOptions: (String) -> Unit,
    onToggleGeckoExtension: (String, Boolean) -> Unit,
    onUninstallGeckoExtension: (String) -> Unit,
    onClearExtensionErrors: () -> Unit,
    onInstallFromUrl: (String) -> Unit,
    onPickLocalUserscriptFile: () -> Unit,
    onPrepareFromCode: (String) -> Unit,
    onConfirmInstallUserscript: () -> Unit,
    onDismissPendingUserscript: () -> Unit,
    onOpenEditUserscript: (UserscriptEntity?) -> Unit,
    onSaveEditedUserscript: (UserscriptEntity, String) -> Unit,
    onToggleUserscript: (UserscriptEntity, Boolean) -> Unit,
    onDeleteUserscript: (String) -> Unit,
    onCheckUserscriptUpdates: () -> Unit,
    onSearchFirefoxAddons: (String) -> Unit,
    onRequestInstallAddon: (FirefoxAddonCatalogItem) -> Unit,
    onConfirmInstallAddon: () -> Unit,
    onDismissPendingAddon: () -> Unit,
    onToggleAddonEnabled: (InstalledAddonEntity, Boolean) -> Unit,
    onUninstallAddon: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var showUserscriptUrlDialog by remember { mutableStateOf(false) }
    var showXpiUrlDialog by remember { mutableStateOf(false) }
    var showPasteCodeDialog by remember { mutableStateOf(false) }
    var inspectingExtension by remember { mutableStateOf<InstalledGeckoExtensionUi?>(null) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("extensions_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.extensions_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (isInstallingExtension) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }

                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.testTag("extensions_tab_webext"),
                            text = { Text("WebExtensions", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("extensions_tab_amo"),
                            text = { Text(stringResource(R.string.extensions_tab_firefox_addons), fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            modifier = Modifier.testTag("extensions_tab_userscripts"),
                            text = { Text(stringResource(R.string.extensions_tab_userscripts), fontSize = 12.sp, maxLines = 1) }
                        )
                    }
                }
            }

            // Honest Android & Chrome Web Store compatibility notice
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.extensions_chrome_notice),
                        fontSize = 11.sp
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Tab 1: Real GeckoView WebExtension Manager
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (browserEngineType != BrowserEngineType.GECKOVIEW) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "System WebView is active and does not support WebExtensions. Switch to GeckoView to run extensions and popups.",
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Button(onClick = onSwitchToGeckoView) {
                                        Text("Switch", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPickXpiPackageFile,
                                modifier = Modifier.testTag("install_xpi_package_button")
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Install .xpi / .zip", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onPickUnpackedExtensionDir,
                                modifier = Modifier.testTag("load_unpacked_extension_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Load Unpacked", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showXpiUrlDialog = true },
                                modifier = Modifier.testTag("install_xpi_url_button")
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Install from URL", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onRestoreSampleExtensions,
                                modifier = Modifier.testTag("restore_samples_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Restore Samples", fontSize = 12.sp)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (geckoExtensions.isEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("No Active WebExtensions", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text(
                                                text = "When GeckoView is active, bundled WebExtensions (Quick Note Popup, Page Inspector Utility, Site Style Settings) and installed .xpi packages run here with real popups, content scripts, and storage.",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(geckoExtensions, key = { it.id }) { ext ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("gecko_extension_card_${ext.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (ext.iconBitmap != null) {
                                                        Image(
                                                            bitmap = ext.iconBitmap.asImageBitmap(),
                                                            contentDescription = ext.name,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Default.Extension,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${ext.name} v${ext.version}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp
                                                    )
                                                    if (ext.description.isNotBlank()) {
                                                        Text(
                                                            text = ext.description,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.secondary,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Switch(
                                                    checked = ext.enabled,
                                                    onCheckedChange = { c -> onToggleGeckoExtension(ext.id, c) },
                                                    modifier = Modifier.testTag("gecko_ext_switch_${ext.id}")
                                                )
                                            }

                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (ext.hasPopup && ext.enabled) {
                                                    OutlinedButton(onClick = {
                                                        onDismiss()
                                                        onOpenExtensionPopup(ext.id)
                                                    }) {
                                                        Text("Open Popup", fontSize = 11.sp)
                                                    }
                                                }
                                                if (ext.hasOptionsPage && ext.enabled) {
                                                    OutlinedButton(onClick = {
                                                        onDismiss()
                                                        onOpenExtensionOptions(ext.id)
                                                    }) {
                                                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Options", fontSize = 11.sp)
                                                    }
                                                }
                                                TextButton(onClick = { inspectingExtension = ext }) {
                                                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Permissions (${ext.permissions.size + ext.origins.size})", fontSize = 11.sp)
                                                }
                                                if (!ext.isBuiltInSample) {
                                                    TextButton(onClick = { onUninstallGeckoExtension(ext.id) }) {
                                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Uninstall", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (extensionErrors.isNotEmpty()) {
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Extension Errors (${extensionErrors.size})",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = onClearExtensionErrors) {
                                                    Text("Clear", fontSize = 11.sp)
                                                }
                                            }
                                            extensionErrors.take(6).forEach { err ->
                                                Text(
                                                    text = "[${err.extensionId}] ${err.message}",
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 2: Firefox Add-ons (AMO API + real .xpi install into GeckoView)
                    var amoQuery by remember { mutableStateOf("") }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (browserEngineType == BrowserEngineType.WEBVIEW) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Current Engine: System WebView. Switch to GeckoView to install and execute .xpi WebExtensions from Mozilla Add-ons.",
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = amoQuery,
                                onValueChange = { amoQuery = it },
                                label = { Text("Search addons.mozilla.org (AMO)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { onSearchFirefoxAddons(amoQuery) }) {
                                if (isSearchingAddons) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Search, contentDescription = "Search AMO")
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (installedAddons.isNotEmpty()) {
                                item {
                                    Text("Saved AMO Add-ons (${installedAddons.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                items(installedAddons, key = { "inst_${it.id}" }) { addon ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${addon.name} v${addon.version}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                    Text(addon.summary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                }
                                                Switch(
                                                    checked = addon.enabled,
                                                    onCheckedChange = { c -> onToggleAddonEnabled(addon, c) }
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                                TextButton(onClick = {
                                                    if (addon.homepageUrl.isNotBlank()) {
                                                        onDismiss()
                                                        onOpenUrl(addon.homepageUrl)
                                                    }
                                                }) {
                                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Page", fontSize = 11.sp)
                                                }
                                                TextButton(onClick = { onUninstallAddon(addon.id) }) {
                                                    Text("Uninstall", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                                item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                            }

                            item {
                                Text("Recommended & Search Results (Mozilla AMO)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            items(amoResults, key = { it.id }) { item ->
                                val alreadyInstalled = installedAddons.any { it.id == item.id } ||
                                    geckoExtensions.any { it.id == item.id }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${item.name} (${item.version})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(
                                                text = item.summary,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        OutlinedButton(
                                            enabled = !alreadyInstalled,
                                            onClick = { onRequestInstallAddon(item) }
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (alreadyInstalled) "Added" else "Install", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Tab 3: Tampermonkey Userscripts (.user.js)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showUserscriptUrlDialog = true },
                                modifier = Modifier.testTag("install_userscript_url_button")
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Install from URL", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onPickLocalUserscriptFile,
                                modifier = Modifier.testTag("install_userscript_file_button")
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Local .user.js File", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showPasteCodeDialog = true },
                                modifier = Modifier.testTag("paste_userscript_button")
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Paste Script", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = onCheckUserscriptUpdates) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Check Updates", fontSize = 12.sp)
                            }
                        }

                        if (userscripts.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("No Userscripts Installed", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = "Tampermonkey-compatible .user.js scripts run in System WebView via GM_* APIs (GM_addStyle, GM_getValue/setValue, GM_xmlhttpRequest, unsafeWindow).",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(userscripts, key = { it.id }) { script ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${script.name} v${script.version}",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp
                                                    )
                                                    if (script.description.isNotBlank()) {
                                                        Text(
                                                            text = script.description,
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.secondary
                                                        )
                                                    }
                                                }
                                                Switch(
                                                    checked = script.enabled,
                                                    onCheckedChange = { c -> onToggleUserscript(script, c) }
                                                )
                                            }
                                            Text(
                                                text = "Runs on: ${script.matches.lines().filter { it.isNotBlank() }.joinToString(", ")} (${script.runAt})",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                                TextButton(onClick = { onOpenEditUserscript(script) }) {
                                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Edit", fontSize = 12.sp)
                                                }
                                                TextButton(onClick = { onDeleteUserscript(script.id) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Delete", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectingExtension?.let { ext ->
        AlertDialog(
            onDismissRequest = { inspectingExtension = null },
            icon = { Icon(Icons.Default.Security, contentDescription = null) },
            title = { Text("${ext.name} Permissions") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Extension ID: ${ext.id}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Text("Version: ${ext.version}", fontSize = 12.sp)
                    HorizontalDivider()
                    Text("API Permissions:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (ext.permissions.isEmpty()) {
                        Text("• None", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    } else {
                        ext.permissions.forEach { p -> Text("• $p", fontSize = 11.sp) }
                    }
                    Text("Host Origins:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (ext.origins.isEmpty()) {
                        Text("• None", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                    } else {
                        ext.origins.forEach { o -> Text("• $o", fontSize = 11.sp) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { inspectingExtension = null }) { Text("Close") }
            }
        )
    }

    if (showXpiUrlDialog) {
        var urlInput by remember { mutableStateOf("https://addons.mozilla.org/") }
        var urlError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showXpiUrlDialog = false },
            title = { Text("Install WebExtension (.xpi) from URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlError = null
                    },
                    label = { Text("HTTPS .xpi URL") },
                    isError = urlError != null,
                    supportingText = {
                        if (urlError != null) Text(urlError!!, color = MaterialTheme.colorScheme.error)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.startsWith("https://", true)) {
                        showXpiUrlDialog = false
                        onInstallXpiFromUrl(trimmed)
                    } else {
                        urlError = "Extension package URL must use https://"
                    }
                }) { Text("Install") }
            },
            dismissButton = { TextButton(onClick = { showXpiUrlDialog = false }) { Text("Cancel") } }
        )
    }

    if (showUserscriptUrlDialog) {
        var urlInput by remember { mutableStateOf("https://") }
        var urlError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showUserscriptUrlDialog = false },
            title = { Text("Install Userscript from URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlError = null
                    },
                    label = { Text("HTTPS Userscript URL (.user.js)") },
                    isError = urlError != null,
                    supportingText = {
                        if (urlError != null) Text(urlError!!, color = MaterialTheme.colorScheme.error)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.startsWith("https://", true)) {
                        showUserscriptUrlDialog = false
                        onInstallFromUrl(trimmed)
                    } else {
                        urlError = "Remote userscripts must use an https:// URL."
                    }
                }) { Text("Fetch & Review") }
            },
            dismissButton = { TextButton(onClick = { showUserscriptUrlDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPasteCodeDialog) {
        var codeText by remember {
            mutableStateOf(
                """
                // ==UserScript==
                // @name         Custom Helper Script
                // @namespace    https://akash.browser
                // @version      1.0
                // @description  Enhance page styling cleanly
                // @match        https://*/*
                // @grant        GM_addStyle
                // @run-at       document-end
                // ==/UserScript==
                GM_addStyle('/* custom css */');
                """.trimIndent()
            )
        }
        AlertDialog(
            onDismissRequest = { showPasteCodeDialog = false },
            title = { Text("Paste Userscript Code") },
            text = {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it },
                    minLines = 8,
                    maxLines = 14,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showPasteCodeDialog = false
                    onPrepareFromCode(codeText)
                }) { Text("Review Permissions") }
            },
            dismissButton = { TextButton(onClick = { showPasteCodeDialog = false }) { Text("Cancel") } }
        )
    }

    if (pendingUserscript != null) {
        AlertDialog(
            onDismissRequest = onDismissPendingUserscript,
            icon = { Icon(Icons.Default.Security, contentDescription = null) },
            title = { Text("Install \"${pendingUserscript.metadata.name}\"?") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Version: ${pendingUserscript.metadata.version}", fontSize = 12.sp)
                    if (pendingUserscript.metadata.description.isNotBlank()) {
                        Text(pendingUserscript.metadata.description, fontSize = 12.sp)
                    }
                    Text(
                        "Matches: ${pendingUserscript.metadata.matches.joinToString(", ")}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (pendingUserscript.metadata.connects.isEmpty()) {
                            "Declared @connect: none (network calls require confirmation)"
                        } else {
                            "Declared @connect: ${pendingUserscript.metadata.connects.joinToString(", ")}"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    HorizontalDivider()
                    Text("Requested Permissions (@grant):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    val grants = pendingUserscript.metadata.grants.ifEmpty { listOf("none") }
                    grants.forEach { grant ->
                        Text(
                            text = "• $grant: ${UserscriptMetadataParser.describeGrantPermission(grant)}",
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = onConfirmInstallUserscript) { Text("Grant & Install") } },
            dismissButton = { TextButton(onClick = onDismissPendingUserscript) { Text("Cancel") } }
        )
    }

    if (editingUserscript != null) {
        var editedCode by remember(editingUserscript.id) { mutableStateOf(editingUserscript.source) }
        AlertDialog(
            onDismissRequest = { onOpenEditUserscript(null) },
            title = { Text("Edit ${editingUserscript.name}") },
            text = {
                OutlinedTextField(
                    value = editedCode,
                    onValueChange = { editedCode = it },
                    minLines = 10,
                    maxLines = 18,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onSaveEditedUserscript(editingUserscript, editedCode) }) { Text("Save Script") }
            },
            dismissButton = { TextButton(onClick = { onOpenEditUserscript(null) }) { Text("Cancel") } }
        )
    }

    if (pendingAddon != null) {
        AlertDialog(
            onDismissRequest = onDismissPendingAddon,
            icon = { Icon(Icons.Default.Security, contentDescription = null) },
            title = { Text("Install ${pendingAddon.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pendingAddon.summary, fontSize = 12.sp)
                    HorizontalDivider()
                    Text("Requested Add-on Permissions:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    pendingAddon.permissions.forEach { p ->
                        Text("• $p", fontSize = 11.sp)
                    }
                }
            },
            confirmButton = { Button(onClick = onConfirmInstallAddon) { Text("Grant & Install") } },
            dismissButton = { TextButton(onClick = onDismissPendingAddon) { Text("Cancel") } }
        )
    }
}
