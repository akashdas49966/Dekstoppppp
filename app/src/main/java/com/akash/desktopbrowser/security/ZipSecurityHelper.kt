package com.akash.desktopbrowser.security

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class VerifiedXpiInspection(
    val isValid: Boolean,
    val hasManifestJson: Boolean,
    val hasMozillaSignature: Boolean,
    val entryCount: Int,
    val summary: String
)

object ZipSecurityHelper {

    const val MAX_ZIP_ENTRIES = 5000
    const val MAX_SINGLE_ENTRY_BYTES = 25L * 1024L * 1024L // 25 MB
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 120L * 1024L * 1024L // 120 MB

    fun isSafeEntryName(rawEntryName: String): Boolean {
        if (rawEntryName.isBlank()) return false
        if (rawEntryName.startsWith("/") || rawEntryName.startsWith("\\")) return false
        if (rawEntryName.contains("\\")) return false
        if (rawEntryName.contains('\u0000')) return false
        if (rawEntryName.length >= 2 && rawEntryName[1] == ':' && rawEntryName[0].isLetter()) return false

        val normalizedSegments = rawEntryName.split('/')
        if (normalizedSegments.any { it == ".." || it == "." }) return false
        return true
    }

    fun resolveSafeTargetFile(entryName: String, targetDir: File): File {
        require(isSafeEntryName(entryName)) { "Unsafe ZIP entry path rejected: $entryName" }
        val canonicalBase = targetDir.canonicalFile
        val outFile = File(canonicalBase, entryName).canonicalFile
        val expectedPrefix = canonicalBase.path + File.separator
        require(outFile.path.startsWith(expectedPrefix)) {
            "ZIP path traversal blocked for entry: $entryName"
        }
        return outFile
    }

    fun readEntryBounded(
        zis: ZipInputStream,
        entryName: String,
        runningTotalBytes: Long,
        maxEntryBytes: Long = MAX_SINGLE_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES
    ): ByteArray {
        require(isSafeEntryName(entryName)) { "Unsafe ZIP entry path rejected: $entryName" }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var entryBytes = 0L
        while (true) {
            val read = zis.read(buffer)
            if (read <= 0) break
            entryBytes += read
            if (entryBytes > maxEntryBytes) {
                throw SecurityException("ZIP entry '$entryName' exceeds maximum allowed uncompressed size")
            }
            if (runningTotalBytes + entryBytes > maxTotalBytes) {
                throw SecurityException("ZIP archive exceeds maximum total uncompressed size limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun inspectSignedXpiArchive(inputStream: InputStream): VerifiedXpiInspection {
        var entryCount = 0
        var totalBytes = 0L
        var hasManifest = false
        var hasRsa = false
        var hasSf = false
        var hasMf = false

        ZipInputStream(inputStream.buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    return VerifiedXpiInspection(
                        isValid = false,
                        hasManifestJson = false,
                        hasMozillaSignature = false,
                        entryCount = entryCount,
                        summary = "Rejected .xpi: exceeds maximum entry count ($MAX_ZIP_ENTRIES)"
                    )
                }
                if (!isSafeEntryName(entry.name)) {
                    return VerifiedXpiInspection(
                        isValid = false,
                        hasManifestJson = false,
                        hasMozillaSignature = false,
                        entryCount = entryCount,
                        summary = "Rejected .xpi: unsafe ZIP path '${entry.name}'"
                    )
                }
                if (!entry.isDirectory) {
                    val data = readEntryBounded(zis, entry.name, totalBytes)
                    totalBytes += data.size
                    val lower = entry.name.lowercase(Locale.ROOT)
                    if (lower == "manifest.json") hasManifest = true
                    if (lower == "meta-inf/mozilla.rsa") hasRsa = true
                    if (lower == "meta-inf/mozilla.sf") hasSf = true
                    if (lower == "meta-inf/manifest.mf") hasMf = true
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val signed = hasRsa && hasSf && hasMf
        val valid = hasManifest && signed
        val summary = when {
            valid -> "Verified signed Mozilla .xpi ($entryCount entries, manifest.json + META-INF/mozilla.rsa present)"
            !hasManifest -> "Rejected .xpi: missing WebExtension manifest.json"
            else -> "Rejected .xpi: missing cryptographic Mozilla signature (META-INF/mozilla.rsa)"
        }
        return VerifiedXpiInspection(
            isValid = valid,
            hasManifestJson = hasManifest,
            hasMozillaSignature = signed,
            entryCount = entryCount,
            summary = summary
        )
    }
}
