package com.akash.desktopbrowser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.akash.desktopbrowser.extension.ActiveExtensionPopupState
import com.akash.desktopbrowser.extension.ExtensionInstallPromptState
import com.akash.desktopbrowser.extension.InstalledGeckoExtensionUi
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import org.mozilla.geckoview.GeckoView

/**
 * Floating Chrome-style Extension Panel anchored below the toolbar Puzzle button.
 */
@Composable
fun ExtensionPanelOverlay(
    extensions: List<InstalledGeckoExtensionUi>,
    browserEngineType: BrowserEngineType,
    onSwitchToGeckoView: () -> Unit,
    onOpenExtensionPopup: (String) -> Unit,
    onOpenExtensionOptions: (String) -> Unit,
    onToggleExtensionEnabled: (String, Boolean) -> Unit,
    onManageExtensions: () -> Unit,
    onInstallExtensions: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalChromePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("extension_panel_scrim")
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.toolbarBackground,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, palette.dividerColor),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 10.dp, start = 16.dp)
                .widthIn(min = 280.dp, max = 360.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("extension_panel_card")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = null,
                        tint = palette.accentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Extensions",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = palette.primaryText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("extension_panel_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close extensions panel",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                HorizontalDivider(
                    color = palette.dividerColor.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                if (browserEngineType != BrowserEngineType.GECKOVIEW) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "System WebView does not execute WebExtensions. Switch to the Mozilla GeckoView engine to run real extensions and popups.",
                                fontSize = 12.sp,
                                color = palette.primaryText
                            )
                            Button(
                                onClick = {
                                    onSwitchToGeckoView()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("extension_panel_switch_gecko_button")
                            ) {
                                Text("Enable GeckoView Engine")
                            }
                        }
                    }
                } else if (extensions.isEmpty()) {
                    Text(
                        text = "No WebExtensions installed yet. Install .xpi packages or open Manage Extensions to restore bundled samples.",
                        fontSize = 12.sp,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(extensions, key = { it.id }) { ext ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.surfaceCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (ext.enabled) palette.dividerColor else palette.dividerColor.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = ext.enabled) {
                                        onOpenExtensionPopup(ext.id)
                                    }
                                    .testTag("extension_panel_item_${ext.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.accentBlue.copy(alpha = 0.12f)),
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
                                                contentDescription = ext.name,
                                                tint = palette.accentBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = ext.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (ext.enabled) palette.primaryText else palette.secondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (!ext.badgeText.isNullOrBlank()) {
                                                Spacer(Modifier.width(6.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = palette.accentBlue.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = ext.badgeText,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.accentBlue,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (ext.enabled) {
                                                if (ext.hasPopup) "Tap to open popup · v${ext.version}"
                                                else "Active · v${ext.version}"
                                            } else {
                                                "Disabled · v${ext.version}"
                                            },
                                            fontSize = 11.sp,
                                            color = palette.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (ext.hasOptionsPage && ext.enabled) {
                                        IconButton(
                                            onClick = { onOpenExtensionOptions(ext.id) },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("extension_panel_options_${ext.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = "Extension settings",
                                                tint = palette.secondaryText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = ext.enabled,
                                        onCheckedChange = { checked ->
                                            onToggleExtensionEnabled(ext.id, checked)
                                        },
                                        modifier = Modifier.testTag("extension_panel_switch_${ext.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = palette.dividerColor.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onManageExtensions()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("extension_panel_manage_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Manage", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onInstallExtensions()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("extension_panel_install_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Install", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Compact Chrome-style floating popup window rendering the extension's actual default_popup
 * or options_ui HTML/CSS/JS inside a dedicated GeckoView session.
 */
@Composable
fun ActiveExtensionPopupWindow(
    popupState: ActiveExtensionPopupState,
    hasOptionsPage: Boolean,
    onOpenOptions: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val palette = LocalChromePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose
            )
            .testTag("active_extension_popup_scrim")
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.toolbarBackground,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, palette.dividerColor),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 10.dp, start = 14.dp, bottom = 16.dp)
                .widthIn(min = 290.dp, max = 380.dp)
                .heightIn(min = 240.dp, max = 500.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("active_extension_popup_window")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (popupState.iconBitmap != null) {
                        Image(
                            bitmap = popupState.iconBitmap.asImageBitmap(),
                            contentDescription = popupState.extensionName,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = popupState.extensionName,
                            tint = palette.accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = popupState.extensionName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasOptionsPage && !popupState.isOptionsPage) {
                        IconButton(
                            onClick = { onOpenOptions(popupState.extensionId) },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("active_extension_popup_options_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Extension options",
                                tint = palette.secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("active_extension_popup_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close extension popup",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.7f))

                key(popupState.extensionId, popupState.isOptionsPage, popupState.session) {
                    DisposableEffect(popupState.session) {
                        onDispose { }
                    }
                    AndroidView(
                        factory = { ctx ->
                            GeckoView(ctx).apply {
                                setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                                setSession(popupState.session)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun ExtensionPermissionPromptDialog(
    prompt: ExtensionInstallPromptState
) {
    ApplyTapjackingFilter()
    var allowPrivate by remember(prompt) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { prompt.onDecision(false, false) },
        icon = { Icon(Icons.Default.Security, contentDescription = null) },
        title = {
            Text(
                text = if (prompt.isUpdate) {
                    "Update ${prompt.extensionName}?"
                } else {
                    "Add ${prompt.extensionName}?"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Requested WebExtension Permissions:",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
                val allPerms = (prompt.permissions + prompt.origins).distinct()
                if (allPerms.isEmpty()) {
                    Text("• Standard extension UI permissions", fontSize = 12.sp)
                } else {
                    allPerms.take(10).forEach { perm ->
                        Text("• $perm", fontSize = 11.sp)
                    }
                }
                if (!prompt.isUpdate) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { allowPrivate = !allowPrivate },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = allowPrivate, onCheckedChange = { allowPrivate = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Allow in Incognito (Private) tabs", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { prompt.onDecision(true, allowPrivate) },
                modifier = Modifier.testTag("gecko_ext_perm_allow_button")
            ) {
                Text("Add Extension")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { prompt.onDecision(false, false) },
                modifier = Modifier.testTag("gecko_ext_perm_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
