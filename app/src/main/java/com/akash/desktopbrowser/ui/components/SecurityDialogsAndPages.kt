package com.akash.desktopbrowser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.data.SitePermissionEntity
import com.akash.desktopbrowser.extension.PendingUserscriptUpdate
import com.akash.desktopbrowser.model.DownloadItem
import com.akash.desktopbrowser.model.HistoryClearRange
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import com.akash.desktopbrowser.viewmodel.RiskyDownloadPrompt
import com.akash.desktopbrowser.viewmodel.SitePermissionPrompt
import com.akash.desktopbrowser.viewmodel.UserscriptConnectPrompt

/**
 * Tapjacking defense: prevents security-sensitive dialogs and warning controls
 * from accepting touch events while partially or fully obscured by another window overlay.
 */
@Composable
fun ApplyTapjackingFilter() {
    val view = LocalView.current
    SideEffect {
        view.rootView.filterTouchesWhenObscured = true
    }
}

@Composable
fun HttpsOnlyWarningPage(
    httpsUrl: String,
    httpUrl: String,
    onGoBack: () -> Unit,
    onContinueHttp: () -> Unit
) {
    ApplyTapjackingFilter()
    val palette = LocalChromePalette.current
    val host = remember(httpUrl) { SecurityUtils.extractHost(httpUrl).ifBlank { httpUrl } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.toolbarBackground,
            border = BorderStroke(1.dp, palette.dividerColor),
            tonalElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Http,
                    contentDescription = "HTTPS Unavailable",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "HTTPS-Only Mode: Secure Connection Unavailable",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.primaryText,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "This site ($host) did not respond over encrypted HTTPS ($httpsUrl). Continuing over unencrypted HTTP may expose traffic on your network.",
                    fontSize = 13.sp,
                    color = palette.secondaryText,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Button(
                        onClick = onGoBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("https_only_go_back_button")
                    ) {
                        Text("Go back")
                    }
                    OutlinedButton(
                        onClick = onContinueHttp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("https_only_continue_button")
                    ) {
                        Text("Continue anyway")
                    }
                }
            }
        }
    }
}

@Composable
fun SafeBrowsingWarningPage(
    url: String,
    threatLabel: String,
    onBackToSafety: () -> Unit,
    onIgnoreRisk: () -> Unit
) {
    ApplyTapjackingFilter()
    var showAdvanced by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
            tonalElevation = 4.dp,
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GppBad,
                    contentDescription = "Safe Browsing Warning",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(52.dp)
                )
                Text(
                    text = "Dangerous Site Blocked",
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$threatLabel detected on ${SecurityUtils.extractHost(url).ifBlank { url }}. Google Safe Browsing flagged this page for phishing, malware, or deceptive behavior.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onBackToSafety,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("safebrowsing_back_button")
                ) {
                    Text("Back to safety")
                }
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Hide advanced options" else "Advanced")
                }
                if (showAdvanced) {
                    OutlinedButton(
                        onClick = onIgnoreRisk,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Ignore Safe Browsing warning and proceed (unsafe)", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SslErrorWarningPage(
    failingUrl: String,
    message: String,
    onBackToSafety: () -> Unit,
    onProceedTemporary: () -> Unit
) {
    ApplyTapjackingFilter()
    var showAdvanced by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
            tonalElevation = 3.dp,
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Certificate Error",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Your Connection Is Not Private",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (failingUrl.isNotBlank()) {
                    Text(
                        text = SecurityUtils.extractHost(failingUrl).ifBlank { failingUrl },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Button(
                    onClick = onBackToSafety,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ssl_back_to_safety_button")
                ) {
                    Text("Back to safety")
                }
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Hide Advanced" else "Advanced")
                }
                if (showAdvanced) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Bypassing certificate verification can expose sensitive data. This override applies only to this tab in the current session and is never saved permanently.",
                                fontSize = 11.sp
                            )
                            OutlinedButton(
                                onClick = onProceedTemporary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ssl_continue_anyway_button")
                            ) {
                                Text("Advanced: continue anyway (unsafe)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockOverlay(
    isIncognitoOnly: Boolean,
    onUnlock: () -> Unit
) {
    ApplyTapjackingFilter()
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.widthIn(max = 400.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Fingerprint,
                    contentDescription = "Locked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
                Text(
                    text = if (isIncognitoOnly) "Incognito Tabs Locked" else "AKASH Desktop Browser Locked",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isIncognitoOnly) {
                        "Authenticate with biometric or screen lock to access your Incognito tabs."
                    } else {
                        "Authenticate with biometric or device PIN to resume browsing."
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onUnlock,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_lock_unlock_button")
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock")
                }
            }
        }
    }
}

@Composable
fun ExternalSchemeConfirmDialog(
    scheme: String,
    url: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ApplyTapjackingFilter()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Security, contentDescription = null) },
        title = { Text("Open External App?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "A webpage wants to open an external application for scheme \"$scheme:\".",
                    fontSize = 13.sp
                )
                Text(
                    text = url.take(220),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("confirm_external_scheme_button")) {
                Text("Open App")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Block") }
        }
    )
}

@Composable
fun SitePermissionPromptDialog(
    prompt: SitePermissionPrompt,
    onDecision: (allow: Boolean, remember: Boolean) -> Unit
) {
    ApplyTapjackingFilter()
    var rememberDecision by remember(prompt) { mutableStateOf(true) }
    val permLabels = prompt.permissions.joinToString(" & ") { p ->
        when (p) {
            "CAMERA" -> "Camera"
            "MICROPHONE" -> "Microphone"
            "LOCATION" -> "Precise Location"
            "NOTIFICATIONS" -> "Notifications"
            else -> p
        }
    }

    AlertDialog(
        onDismissRequest = { onDecision(false, false) },
        icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
        title = { Text("Site Permission Request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${prompt.host} wants to access: $permLabels",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rememberDecision = !rememberDecision },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rememberDecision,
                        onCheckedChange = { rememberDecision = it }
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Remember my decision for ${prompt.host}", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDecision(true, rememberDecision) },
                modifier = Modifier.testTag("site_perm_allow_button")
            ) {
                Text("Allow")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onDecision(false, rememberDecision) },
                modifier = Modifier.testTag("site_perm_deny_button")
            ) {
                Text("Block")
            }
        }
    )
}

@Composable
fun RiskyDownloadConfirmDialog(
    prompt: RiskyDownloadPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ApplyTapjackingFilter()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Confirm File Download") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "This file type may contain executable or installable software. Only download files from sources you trust.",
                    fontSize = 12.sp
                )
                HorizontalDivider()
                Text("File: ${prompt.fileName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Size: ${SecurityUtils.formatByteSize(prompt.contentLength)}", fontSize = 12.sp)
                Text("Source site: ${prompt.sourceHost.ifBlank { "Unknown host" }}", fontSize = 12.sp)
                if (prompt.mimeType.isNotBlank()) {
                    Text("Type: ${prompt.mimeType}", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("confirm_risky_download_button")) {
                Text("Download File")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ApkInstallConfirmDialog(
    item: DownloadItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ApplyTapjackingFilter()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Install Android Package (.apk)?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Opening \"${item.fileName}\" will hand it over to the Android Package Installer. Installing apps outside a trusted store carries security risks.",
                    fontSize = 12.sp
                )
                Text(
                    text = "Source: ${SecurityUtils.extractHost(item.url).ifBlank { item.url }}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("confirm_apk_install_button")) {
                Text("Continue to Installer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun UserscriptUpdateReviewDialog(
    update: PendingUserscriptUpdate,
    onApprove: () -> Unit,
    onSkip: () -> Unit
) {
    ApplyTapjackingFilter()
    AlertDialog(
        onDismissRequest = onSkip,
        icon = { Icon(Icons.Default.Security, contentDescription = null) },
        title = { Text("Review Userscript Update") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${update.existing.name}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = update.diffSummary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (update.candidate.metadata.grants.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Grants in new version:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    update.candidate.metadata.grants.forEach { g ->
                        Text("• $g", fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onApprove) { Text("Approve Update") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("Skip") }
        }
    )
}

@Composable
fun UserscriptConnectConfirmDialog(
    prompt: UserscriptConnectPrompt,
    onAllow: () -> Unit,
    onDeny: () -> Unit
) {
    ApplyTapjackingFilter()
    AlertDialog(
        onDismissRequest = onDeny,
        icon = { Icon(Icons.Default.Security, contentDescription = null) },
        title = { Text("Userscript Network Request") },
        text = {
            Text(
                text = "The userscript \"${prompt.scriptName}\" is requesting to connect to undeclared domain \"${prompt.targetHost}\" via GM_xmlhttpRequest. Allow this request?",
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(onClick = onAllow) { Text("Allow Domain") }
        },
        dismissButton = {
            TextButton(onClick = onDeny) { Text("Block") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClearBrowsingDataDialog(
    onClear: (
        clearHistory: Boolean,
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        clearDownloads: Boolean,
        clearPermissions: Boolean,
        range: HistoryClearRange
    ) -> Unit,
    onDismiss: () -> Unit
) {
    ApplyTapjackingFilter()
    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }
    var clearSiteData by remember { mutableStateOf(true) }
    var clearDownloads by remember { mutableStateOf(false) }
    var clearPermissions by remember { mutableStateOf(false) }
    var selectedRange by remember { mutableStateOf(HistoryClearRange.ALL_TIME) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null) },
        title = { Text("Clear Browsing Data") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Time range:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HistoryClearRange.entries.forEach { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            label = { Text(range.label, fontSize = 11.sp) }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ClearCheckRow("Browsing history", clearHistory) { clearHistory = it }
                ClearCheckRow("Cookies & active sign-ins", clearCookies) { clearCookies = it }
                ClearCheckRow("Cached WebView images & files", clearCache) { clearCache = it }
                ClearCheckRow("Site storage (localStorage / IndexedDB)", clearSiteData) { clearSiteData = it }
                ClearCheckRow("Download history records", clearDownloads) { clearDownloads = it }
                ClearCheckRow("Remembered site permissions", clearPermissions) { clearPermissions = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onClear(
                        clearHistory,
                        clearCookies,
                        clearCache,
                        clearSiteData,
                        clearDownloads,
                        clearPermissions,
                        selectedRange
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_clear_browsing_data_button")
            ) {
                Text("Clear Data")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ClearCheckRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp)
    }
}

@Composable
fun SitePermissionsDialog(
    permissions: List<SitePermissionEntity>,
    onRevoke: (host: String, permission: String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
        title = { Text("Remembered Site Permissions") },
        text = {
            if (permissions.isEmpty()) {
                Text(
                    text = "No per-site Camera, Microphone, Location, or Notification permissions saved yet.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(permissions, key = { "${it.host}::${it.permission}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.host, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                Text(
                                    text = "${entry.permission} · ${if (entry.granted) "Allowed" else "Blocked"}",
                                    fontSize = 11.sp,
                                    color = if (entry.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(onClick = { onRevoke(entry.host, entry.permission) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Revoke permission", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (permissions.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Reset All") }
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}
