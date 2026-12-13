package com.akash.desktopbrowser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.desktopbrowser.data.BuildLogLevel
import com.akash.desktopbrowser.ui.theme.LocalChromePalette
import com.akash.desktopbrowser.viewmodel.ProjectStudioState
import com.akash.desktopbrowser.viewmodel.StudioPanel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectExportStudio(
    state: ProjectStudioState,
    onPreviewProject: () -> Unit,
    onSelectFile: (String) -> Unit,
    onValidateProject: () -> Unit,
    onExportProjectZip: () -> Unit,
    onShareProjectZip: () -> Unit,
    onBuildDebugApk: () -> Unit,
    onBuildReleaseApk: () -> Unit,
    onDownloadApk: () -> Unit,
    onViewBuildLogs: () -> Unit,
    onSelectPanel: (StudioPanel) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)
    val palette = LocalChromePalette.current

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(
                color = palette.toolbarBackground,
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
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Return to browser"
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AKASH Desktop Browser — Android APK & ZIP Studio",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Verified Android Studio project (${state.fileIndex.size} files) · GitHub Actions CI ready",
                            fontSize = 11.sp,
                            color = palette.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("studio_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close studio")
                    }
                }
            }

            if (state.isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.accentBlue
                )
            }

            // All 7 required actions bar
            Surface(
                color = palette.surfaceCard,
                border = BorderStroke(1.dp, palette.dividerColor.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioActionButton(
                            label = "Preview Project",
                            icon = Icons.Default.Code,
                            isPrimary = state.activePanel == StudioPanel.PREVIEW,
                            testTag = "preview_project_button",
                            onClick = onPreviewProject
                        )
                        StudioActionButton(
                            label = "Validate Project",
                            icon = Icons.Default.Verified,
                            isPrimary = state.activePanel == StudioPanel.VALIDATION,
                            testTag = "validate_project_button",
                            onClick = onValidateProject
                        )
                        StudioActionButton(
                            label = "Export Project ZIP",
                            icon = Icons.Default.FolderZip,
                            isPrimary = true,
                            testTag = "export_zip_button",
                            onClick = onExportProjectZip
                        )
                        StudioActionButton(
                            label = "Build Debug APK",
                            icon = Icons.Default.Build,
                            isPrimary = false,
                            testTag = "build_debug_apk_button",
                            onClick = onBuildDebugApk
                        )
                        StudioActionButton(
                            label = "Build Release APK",
                            icon = Icons.Default.Build,
                            isPrimary = false,
                            testTag = "build_release_apk_button",
                            onClick = onBuildReleaseApk
                        )
                        StudioActionButton(
                            label = "Download APK",
                            icon = Icons.Default.CloudDownload,
                            isPrimary = false,
                            testTag = "download_apk_button",
                            onClick = onDownloadApk
                        )
                        StudioActionButton(
                            label = "View Build Logs",
                            icon = Icons.Default.Terminal,
                            isPrimary = state.activePanel == StudioPanel.LOGS,
                            testTag = "view_build_logs_button",
                            onClick = onViewBuildLogs
                        )
                        OutlinedButton(
                            onClick = onShareProjectZip,
                            modifier = Modifier.testTag("share_zip_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share ZIP", fontSize = 12.sp)
                        }
                    }

                    if (!state.lastZipExportMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.lastZipExportMessage,
                            fontSize = 12.sp,
                            color = palette.secureGreen,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Body content by selected panel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                when (state.activePanel) {
                    StudioPanel.OVERVIEW -> StudioOverviewPanel(
                        state = state,
                        onPreviewProject = onPreviewProject,
                        onValidateProject = onValidateProject,
                        onExportProjectZip = onExportProjectZip
                    )
                    StudioPanel.PREVIEW -> StudioPreviewPanel(
                        state = state,
                        onSelectFile = onSelectFile
                    )
                    StudioPanel.VALIDATION -> StudioValidationPanel(
                        state = state,
                        onRunValidation = onValidateProject
                    )
                    StudioPanel.APK_GUIDE -> StudioApkGuidePanel(
                        state = state,
                        onExportProjectZip = onExportProjectZip,
                        onSelectPanel = onSelectPanel
                    )
                    StudioPanel.LOGS -> StudioLogsPanel(state = state)
                }
            }
        }
    }
}

@Composable
private fun StudioActionButton(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    if (isPrimary) {
        Button(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StudioOverviewPanel(
    state: ProjectStudioState,
    onPreviewProject: () -> Unit,
    onValidateProject: () -> Unit,
    onExportProjectZip: () -> Unit
) {
    val palette = LocalChromePalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.surfaceCard,
            border = BorderStroke(1.dp, palette.dividerColor)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Project Deliverables & Pipeline", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "• Complete Android Studio Project (Kotlin, Jetpack Compose, WebView, Room, DataStore, ARM64 support)",
                    fontSize = 12.sp
                )
                Text(
                    "• Real Gradle Wrapper included (gradlew, gradlew.bat, gradle-wrapper.jar, gradle-wrapper.properties)",
                    fontSize = 12.sp
                )
                Text(
                    "• GitHub Actions workflow included (.github/workflows/android-build.yml) for Debug & Release APK builds",
                    fontSize = 12.sp
                )
                Text(
                    "• Temporary caches (build/, .gradle/, keystores, local.properties) are excluded automatically from ZIP export.",
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onExportProjectZip) { Text("Save Project ZIP", fontSize = 12.sp) }
                    OutlinedButton(onClick = onValidateProject) { Text("Run Validation", fontSize = 12.sp) }
                    OutlinedButton(onClick = onPreviewProject) { Text("Browse ${state.fileIndex.size} Files", fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun StudioPreviewPanel(
    state: ProjectStudioState,
    onSelectFile: (String) -> Unit
) {
    val palette = LocalChromePalette.current
    var filter by remember { mutableStateOf("") }
    val filteredFiles = remember(state.fileIndex, filter) {
        if (filter.isBlank()) state.fileIndex
        else state.fileIndex.filter { it.path.contains(filter, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            label = { Text("Filter project files (${state.fileIndex.size} total)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left file list
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.dividerColor),
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filteredFiles, key = { it.path }) { entry ->
                        val selected = entry.path == state.selectedFilePath
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) palette.accentBlue.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelectFile(entry.path) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = if (selected) palette.accentBlue else palette.secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.path,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.uncompressedSize} B",
                                    fontSize = 10.sp,
                                    color = palette.secondaryText
                                )
                            }
                        }
                        HorizontalDivider(color = palette.dividerColor.copy(alpha = 0.4f))
                    }
                }
            }

            // Right source preview
            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.dividerColor),
                color = palette.surfaceCard,
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    Text(
                        text = state.selectedFilePath ?: "Select a file to preview",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = state.selectedFileContent ?: "Tap any file on the left to inspect its contents.",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioValidationPanel(
    state: ProjectStudioState,
    onRunValidation: () -> Unit
) {
    val palette = LocalChromePalette.current
    val report = state.validationReport
    if (report == null) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Validation has not been executed yet.")
            Button(onClick = onRunValidation) { Text("Run Project Validation") }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceCard,
            border = BorderStroke(1.dp, palette.dividerColor)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Validation Report", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Project Structure: ${report.structureStatus}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Missing Files: ${if (report.missingFiles.isEmpty()) "None (0)" else report.missingFiles.joinToString()}",
                    fontSize = 12.sp
                )
                Text("ZIP Export Status: ${report.zipExportStatus}", fontSize = 12.sp)
                Text("APK Build Status: ${report.apkBuildStatus}", fontSize = 12.sp)
                Text(
                    "Declared Manifest Permissions: ${report.manifestPermissions.joinToString()}",
                    fontSize = 11.sp,
                    color = palette.secondaryText
                )
            }
        }

        report.checks.forEach { check ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.dividerColor.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (check.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                        contentDescription = null,
                        tint = if (check.passed) palette.secureGreen else palette.dangerRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(check.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(check.detail, fontSize = 11.sp, color = palette.secondaryText)
                    }
                }
            }
        }

        if (report.errors.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.dangerRed.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, palette.dangerRed)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Errors", fontWeight = FontWeight.Bold, color = palette.dangerRed)
                    report.errors.forEach { err ->
                        Text("• $err", fontSize = 12.sp, color = palette.dangerRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioApkGuidePanel(
    state: ProjectStudioState,
    onExportProjectZip: () -> Unit,
    onSelectPanel: (StudioPanel) -> Unit
) {
    val palette = LocalChromePalette.current
    val result = state.apkResult
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceCard,
            border = BorderStroke(1.dp, palette.dividerColor)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${result?.buildType ?: "Android APK"} — Build Diagnostics",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = result?.summary
                        ?: "Select Build Debug APK, Build Release APK, or Download APK above to run pre-flight verification.",
                    fontSize = 12.sp
                )
                if (result != null) {
                    HorizontalDivider()
                    Text(
                        text = result.instructions,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportProjectZip,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentBlue)
                    ) {
                        Text("Export Project ZIP", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onSelectPanel(StudioPanel.LOGS) }) {
                        Text("View Build Logs", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioLogsPanel(state: ProjectStudioState) {
    val palette = LocalChromePalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF141619),
        border = BorderStroke(1.dp, palette.dividerColor),
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(state.logs) { log ->
                val color = when (log.level) {
                    BuildLogLevel.INFO -> Color(0xFFD0D7DE)
                    BuildLogLevel.SUCCESS -> Color(0xFF7EE787)
                    BuildLogLevel.WARN -> Color(0xFFF2CC60)
                    BuildLogLevel.ERROR -> Color(0xFFFF7B72)
                }
                Text(
                    text = "[${log.timestamp}] [${log.level.name}] ${log.message}",
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}
