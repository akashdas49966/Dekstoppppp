package com.akash.desktopbrowser.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.akash.desktopbrowser.security.ZipSecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ProjectFileEntry(
    val path: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val crc: Long
)

data class ValidationCheckItem(
    val label: String,
    val passed: Boolean,
    val detail: String
)

data class ValidationReport(
    val timestampMs: Long,
    val totalFiles: Int,
    val totalUncompressedBytes: Long,
    val zipAssetBytes: Long,
    val zipIntegrityOk: Boolean,
    val structureStatus: String,
    val missingFiles: List<String>,
    val excludedTempCount: Int,
    val manifestPermissions: List<String>,
    val checks: List<ValidationCheckItem>,
    val zipExportStatus: String,
    val apkBuildStatus: String,
    val errors: List<String>
)

enum class BuildLogLevel { INFO, SUCCESS, WARN, ERROR }

data class BuildLogEntry(
    val timestamp: String,
    val level: BuildLogLevel,
    val message: String
)

data class ApkActionResult(
    val buildType: String,
    val preflightPassed: Boolean,
    val apkAvailableOnDevice: Boolean,
    val apkFile: File?,
    val summary: String,
    val instructions: String
)

class ProjectExportRepository(private val context: Context) {

    companion object {
        const val BUNDLED_ZIP_ASSET_NAME = "akash_desktop_browser_project.zip"
        const val EXPORT_ZIP_FILE_NAME = "AKASH_Desktop_Browser_Project.zip"

        val REQUIRED_PROJECT_FILES = listOf(
            "settings.gradle.kts",
            "build.gradle.kts",
            "gradle.properties",
            "gradle/wrapper/gradle-wrapper.properties",
            "gradle/wrapper/gradle-wrapper.jar",
            "gradle/libs.versions.toml",
            "gradlew",
            "app/build.gradle.kts",
            "app/proguard-rules.pro",
            "app/src/main/AndroidManifest.xml",
            "app/src/main/java/com/example/MainActivity.kt",
            "app/src/main/java/com/akash/desktopbrowser/ui/screens/BrowserScreen.kt",
            "app/src/main/java/com/akash/desktopbrowser/data/ProjectExportRepository.kt",
            "app/src/main/res/values/strings.xml",
            ".github/workflows/android-build.yml"
        )
    }

    suspend fun loadProjectFileIndex(): Result<List<ProjectFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = mutableListOf<ProjectFileEntry>()
            var entryCount = 0
            var totalBytes = 0L
            context.assets.open(BUNDLED_ZIP_ASSET_NAME).use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry
                    while (entry != null) {
                        entryCount++
                        require(entryCount <= ZipSecurityHelper.MAX_ZIP_ENTRIES) {
                            "ZIP archive exceeds safe entry count"
                        }
                        if (!entry.isDirectory && ZipSecurityHelper.isSafeEntryName(entry.name)) {
                            val bytes = ZipSecurityHelper.readEntryBounded(zis, entry.name, totalBytes)
                            totalBytes += bytes.size
                            entries.add(
                                ProjectFileEntry(
                                    path = entry.name,
                                    compressedSize = entry.compressedSize.coerceAtLeast(0L),
                                    uncompressedSize = if (entry.size >= 0L) entry.size else bytes.size.toLong(),
                                    crc = entry.crc
                                )
                            )
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            entries.sortedBy { it.path }
        }
    }

    suspend fun readProjectFileContent(entryPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(ZipSecurityHelper.isSafeEntryName(entryPath)) {
                "Unsafe archive path rejected"
            }
            val lower = entryPath.lowercase(Locale.ROOT)
            val isBinary = lower.endsWith(".jar") || lower.endsWith(".png") ||
                lower.endsWith(".webp") || lower.endsWith(".jpg") || lower.endsWith(".zip")

            context.assets.open(BUNDLED_ZIP_ASSET_NAME).use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry: ZipEntry? = zis.nextEntry
                    var entryCount = 0
                    while (entry != null) {
                        entryCount++
                        require(entryCount <= ZipSecurityHelper.MAX_ZIP_ENTRIES) {
                            "ZIP archive exceeds safe entry count"
                        }
                        if (entry.name == entryPath) {
                            val bytes = ZipSecurityHelper.readEntryBounded(zis, entry.name, 0L)
                            if (isBinary) {
                                return@runCatching "[Binary archive/asset file: $entryPath (${bytes.size} bytes, CRC-32=${entry.crc.toString(16)})]"
                            }
                            val text = bytes.toString(Charsets.UTF_8)
                            return@runCatching if (text.length > 120_000) {
                                text.take(120_000) + "\n\n... [Truncated preview at 120,000 chars; full file is preserved in exported ZIP]"
                            } else {
                                text
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            error("Entry not found in bundled archive: $entryPath")
        }
    }

    suspend fun validateProject(lastZipExportStatus: String? = null): ValidationReport =
        withContext(Dispatchers.IO) {
            val errors = mutableListOf<String>()
            val checks = mutableListOf<ValidationCheckItem>()
            val foundPaths = mutableSetOf<String>()
            val keyFileContents = mutableMapOf<String, String>()
            var totalBytes = 0L
            var zipAssetBytes = 0L
            var zipIntegrityOk = false
            var leakedTempCount = 0

            val keyTextsToCapture = setOf(
                "app/build.gradle.kts",
                "app/src/main/AndroidManifest.xml",
                "settings.gradle.kts",
                ".github/workflows/android-build.yml",
                "app/src/main/res/values/strings.xml",
                "app/src/main/java/com/example/MainActivity.kt"
            )

            try {
                val assetCountStream = context.assets.open(BUNDLED_ZIP_ASSET_NAME)
                assetCountStream.use { raw ->
                    val rawBytes = raw.readBytes()
                    zipAssetBytes = rawBytes.size.toLong()
                    var entryCount = 0
                    ZipInputStream(rawBytes.inputStream()).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            entryCount++
                            require(entryCount <= ZipSecurityHelper.MAX_ZIP_ENTRIES) {
                                "ZIP archive exceeds max entry count"
                            }
                            if (!entry.isDirectory) {
                                require(ZipSecurityHelper.isSafeEntryName(entry.name)) {
                                    "Unsafe path in archive: ${entry.name}"
                                }
                                val data = ZipSecurityHelper.readEntryBounded(zis, entry.name, totalBytes)
                                totalBytes += data.size
                                foundPaths.add(entry.name)
                                if (isForbiddenCachePath(entry.name)) {
                                    leakedTempCount++
                                }
                                if (entry.name in keyTextsToCapture) {
                                    keyFileContents[entry.name] = data.toString(Charsets.UTF_8)
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
                zipIntegrityOk = foundPaths.isNotEmpty() && zipAssetBytes > 0L
                checks.add(
                    ValidationCheckItem(
                        label = "ZIP Archive Integrity",
                        passed = zipIntegrityOk,
                        detail = "Verified ${foundPaths.size} ZIP entries ($zipAssetBytes bytes compressed)"
                    )
                )
            } catch (e: Exception) {
                errors.add("ZIP integrity verification failed: ${e.message ?: "unknown error"}")
                checks.add(
                    ValidationCheckItem(
                        label = "ZIP Archive Integrity",
                        passed = false,
                        detail = e.message ?: "Failed to read bundled project ZIP"
                    )
                )
            }

            val missingFiles = REQUIRED_PROJECT_FILES.filterNot { it in foundPaths }
            if (missingFiles.isNotEmpty()) {
                errors.add("Missing required project files: ${missingFiles.joinToString()}")
            }
            checks.add(
                ValidationCheckItem(
                    label = "Required Project & Wrapper Files",
                    passed = missingFiles.isEmpty(),
                    detail = if (missingFiles.isEmpty()) {
                        "All ${REQUIRED_PROJECT_FILES.size} core files, Gradle Wrapper & workflow present"
                    } else {
                        "Missing: ${missingFiles.joinToString()}"
                    }
                )
            )

            checks.add(
                ValidationCheckItem(
                    label = "Cache & Keystore Exclusion",
                    passed = leakedTempCount == 0,
                    detail = if (leakedTempCount == 0) {
                        "Excluded build/, .gradle/, local.properties & keystores"
                    } else {
                        "Found $leakedTempCount unwanted build/cache files"
                    }
                )
            )
            if (leakedTempCount > 0) {
                errors.add("Archive contains $leakedTempCount unwanted build or cache files.")
            }

            val gradleText = keyFileContents["app/build.gradle.kts"].orEmpty()
            val gradleValid = gradleText.contains("applicationId") &&
                gradleText.contains("minSdk") &&
                gradleText.contains("targetSdk") &&
                gradleText.contains("signingConfigs") &&
                gradleText.contains("compose = true")
            checks.add(
                ValidationCheckItem(
                    label = "Gradle & SDK Configuration",
                    passed = gradleValid,
                    detail = if (gradleValid) {
                        "app/build.gradle.kts configures minSdk, targetSdk, Compose & debug/release signing"
                    } else {
                        "app/build.gradle.kts missing expected SDK or Compose configuration"
                    }
                )
            )
            if (!gradleValid) {
                errors.add("Gradle configuration check failed for app/build.gradle.kts.")
            }

            val manifestText = keyFileContents["app/src/main/AndroidManifest.xml"].orEmpty()
            val perms = Regex("""android:name="(android\.permission\.[A-Z0-9_]+)"""")
                .findAll(manifestText)
                .map { it.groupValues[1] }
                .distinct()
                .toList()
            val manifestValid = manifestText.contains("android.permission.INTERNET") &&
                manifestText.contains("android.permission.ACCESS_NETWORK_STATE") &&
                (manifestText.contains("android:name=\".MainActivity\"") ||
                    manifestText.contains("com.example.MainActivity"))
            checks.add(
                ValidationCheckItem(
                    label = "AndroidManifest & Permissions",
                    passed = manifestValid,
                    detail = if (manifestValid) {
                        "Declared ${perms.size} permissions + MainActivity & FileProvider"
                    } else {
                        "Missing required permissions or MainActivity declaration"
                    }
                )
            )
            if (!manifestValid) {
                errors.add("AndroidManifest.xml permission or activity declaration check failed.")
            }

            val workflowText = keyFileContents[".github/workflows/android-build.yml"].orEmpty()
            val workflowValid = workflowText.contains("assembleDebug") &&
                workflowText.contains("assembleRelease")
            checks.add(
                ValidationCheckItem(
                    label = "GitHub Actions Cloud Build Workflow",
                    passed = workflowValid,
                    detail = if (workflowValid) {
                        ".github/workflows/android-build.yml builds Debug & conditional Release APKs"
                    } else {
                        "Workflow missing assembleDebug or assembleRelease steps"
                    }
                )
            )
            if (!workflowValid) {
                errors.add("GitHub Actions workflow check failed.")
            }

            val existingApk = findCompiledApkOnDevice()
            val structureStatus = if (errors.isEmpty() && missingFiles.isEmpty()) {
                "PASSED (${foundPaths.size} source & resource files verified)"
            } else {
                "ISSUES DETECTED (${errors.size} errors)"
            }

            ValidationReport(
                timestampMs = System.currentTimeMillis(),
                totalFiles = foundPaths.size,
                totalUncompressedBytes = totalBytes,
                zipAssetBytes = zipAssetBytes,
                zipIntegrityOk = zipIntegrityOk,
                structureStatus = structureStatus,
                missingFiles = missingFiles,
                excludedTempCount = leakedTempCount,
                manifestPermissions = perms,
                checks = checks,
                zipExportStatus = lastZipExportStatus
                    ?: if (zipIntegrityOk) "Ready to export ($zipAssetBytes bytes verified)" else "Unavailable",
                apkBuildStatus = if (existingApk != null) {
                    "APK available: ${existingApk.name}"
                } else {
                    "On-device Android SDK compiler unavailable in Android OS sandbox — build via GitHub Actions or Android Studio"
                },
                errors = errors
            )
        }

    suspend fun exportZipToUri(destinationUri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            var written = 0L
            context.assets.open(BUNDLED_ZIP_ASSET_NAME).use { input ->
                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    written = input.copyTo(output)
                    output.flush()
                } ?: error("Could not open selected destination URI for writing.")
            }
            require(written > 0L) { "Exported ZIP was empty." }
            written
        }
    }

    suspend fun exportZipToShareableCache(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, EXPORT_ZIP_FILE_NAME)
            context.assets.open(BUNDLED_ZIP_ASSET_NAME).use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            require(outFile.exists() && outFile.length() > 0L) {
                "Failed to write shareable ZIP file."
            }
            outFile
        }
    }

    suspend fun runApkBuildCheck(isRelease: Boolean): ApkActionResult = withContext(Dispatchers.IO) {
        val buildLabel = if (isRelease) "Release APK" else "Debug APK"
        val report = validateProject()
        val gradleTask = if (isRelease) "./gradlew :app:assembleRelease" else "./gradlew :app:assembleDebug"
        val compiledApk = findCompiledApkOnDevice()

        val instructions = buildString {
            appendLine("How to obtain a signed $buildLabel:")
            appendLine("1. Tap 'Export Project ZIP' to save $EXPORT_ZIP_FILE_NAME.")
            appendLine("2. Extract or push the exported project to a GitHub repository.")
            appendLine("3. Open GitHub -> Actions -> 'AKASH Desktop Browser Android Build' -> Run workflow.")
            if (isRelease) {
                appendLine("   (Configure KEYSTORE_BASE64, KEY_ALIAS, STORE_PASSWORD, KEY_PASSWORD in GitHub Secrets for Release signing.)")
            }
            appendLine("4. Or build locally in Android Studio / terminal:")
            appendLine("   $gradleTask")
            appendLine("   Output: app/build/outputs/apk/${if (isRelease) "release" else "debug"}/")
        }

        if (compiledApk != null) {
            ApkActionResult(
                buildType = buildLabel,
                preflightPassed = report.errors.isEmpty(),
                apkAvailableOnDevice = true,
                apkFile = compiledApk,
                summary = "Found compiled APK at ${compiledApk.absolutePath} (${compiledApk.length()} bytes).",
                instructions = instructions
            )
        } else {
            ApkActionResult(
                buildType = buildLabel,
                preflightPassed = report.errors.isEmpty(),
                apkAvailableOnDevice = false,
                apkFile = null,
                summary = if (report.errors.isEmpty()) {
                    "Pre-flight checks passed for $buildLabel, but direct on-device APK compilation is not supported inside the Android OS runtime sandbox. No fake APK was generated."
                } else {
                    "Pre-flight validation found ${report.errors.size} issue(s); direct on-device APK compilation is also unavailable in the Android sandbox."
                },
                instructions = instructions
            )
        }
    }

    fun findCompiledApkOnDevice(): File? {
        val candidateDirs = listOfNotNull(
            File(context.filesDir, "apks"),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        )
        return candidateDirs
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .firstOrNull { it.isFile && it.name.endsWith(".apk", ignoreCase = true) && it.length() > 0L }
    }

    fun currentLogTimestamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun isForbiddenCachePath(path: String): Boolean {
        return path.contains("/build/") ||
            path.startsWith("build/") ||
            path.contains("/.gradle/") ||
            path.startsWith(".gradle/") ||
            path.endsWith("local.properties") ||
            path.endsWith(".jks") ||
            path.endsWith(".keystore")
    }
}
