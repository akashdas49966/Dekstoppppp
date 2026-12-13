package com.akash.desktopbrowser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.adblock.TabAdBlockStats
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteControlsBottomSheet(
    pageHost: String,
    isIncognito: Boolean,
    globalAdBlockEnabled: Boolean,
    siteAdBlockEnabled: Boolean,
    siteDarkModeOverride: String,
    siteAllowInsecureContent: Boolean = false,
    tabStats: TabAdBlockStats,
    onToggleSiteAdBlock: (Boolean) -> Unit,
    onSelectSiteThemeOverride: (String) -> Unit,
    onToggleAllowInsecureContent: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val hostLabel = pageHost.ifBlank { "Homepage (about:home)" }
    val domainEntries = tabStats.blockedDomains.entries
        .sortedByDescending { it.value }
        .toList()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.site_controls_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        text = hostLabel,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isIncognito) {
                Text(
                    text = "Incognito protection active: ads & trackers are blocked using cached rules; per-tab counts are kept in memory only.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (siteAdBlockEnabled && globalAdBlockEnabled) {
                                stringResource(R.string.adblock_site_blocked)
                            } else {
                                stringResource(R.string.adblock_site_allowed)
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = stringResource(R.string.adblock_blocked_count, tabStats.blockedCount),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Switch(
                        checked = siteAdBlockEnabled,
                        enabled = pageHost.isNotBlank() && globalAdBlockEnabled,
                        onCheckedChange = onToggleSiteAdBlock,
                        modifier = Modifier.testTag("site_adblock_switch")
                    )
                }
            }

            if (pageHost.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Page Dark Mode Override",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = siteDarkModeOverride == "AUTO",
                            onClick = { onSelectSiteThemeOverride("AUTO") },
                            label = { Text(stringResource(R.string.site_theme_auto)) }
                        )
                        FilterChip(
                            selected = siteDarkModeOverride == "DARK",
                            onClick = { onSelectSiteThemeOverride("DARK") },
                            label = { Text(stringResource(R.string.site_theme_dark)) }
                        )
                        FilterChip(
                            selected = siteDarkModeOverride == "LIGHT",
                            onClick = { onSelectSiteThemeOverride("LIGHT") },
                            label = { Text(stringResource(R.string.site_theme_light)) }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow insecure mixed content", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            Text(
                                "Blocked by default. Enable only if trusted HTTP subresources are missing.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Switch(
                            checked = siteAllowInsecureContent,
                            onCheckedChange = onToggleAllowInsecureContent,
                            modifier = Modifier.testTag("site_allow_insecure_switch")
                        )
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Blocked Domains on This Tab (${domainEntries.size})",
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )

            if (domainEntries.isEmpty()) {
                Text(
                    text = "No blocked tracker or ad domains recorded on this tab yet.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                    items(domainEntries, key = { it.key }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = entry.key,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${entry.value}x",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Configure Filter Lists & Privacy Settings")
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
