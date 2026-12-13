package com.akash.desktopbrowser.manager

import android.app.DownloadManager as AndroidDownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import com.akash.desktopbrowser.data.BrowserRepository
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.DownloadItem
import com.akash.desktopbrowser.model.DownloadState
import com.akash.desktopbrowser.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class BrowserDownloadManager(
    private val context: Context,
    private val repository: BrowserRepository
) {
    private val systemDm =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as AndroidDownloadManager

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    val downloadsFlow: Flow<List<DownloadItem>> = repository.downloadsFlow

    suspend fun probeContentLength(url: String, userAgent: String): Long = withContext(Dispatchers.IO) {
        if (!SecurityUtils.isHttpOrHttpsUrl(url)) return@withContext -1L
        try {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", userAgent.ifBlank { BrowserConstants.DESKTOP_USER_AGENT })
                .build()
            probeClient.newCall(req).execute().use { res ->
                res.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        } catch (_: Exception) {
            -1L
        }
    }

    suspend fun enqueueDownload(
        url: String,
        fileName: String,
        userAgent: String,
        mimeType: String,
        isIncognito: Boolean
    ): Result<DownloadItem> = runCatching {
        require(SecurityUtils.isHttpOrHttpsUrl(url)) {
            "Blocked download from unsupported URL scheme"
        }
        val safeName = SecurityUtils.sanitizeFileName(fileName, fallbackPrefix = "download")
        val uri = Uri.parse(url)
        val request = AndroidDownloadManager.Request(uri).apply {
            setMimeType(mimeType)
            addRequestHeader("User-Agent", userAgent.ifBlank { BrowserConstants.DESKTOP_USER_AGENT })
            if (!isIncognito) {
                CookieManager.getInstance().getCookie(url)?.let { cookie ->
                    addRequestHeader("Cookie", cookie)
                }
            }
            setTitle(safeName)
            setDescription("Downloading via AKASH Desktop Browser")
            setNotificationVisibility(
                AndroidDownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            // Scoped storage compliant on all Android API levels without WRITE_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
            } else {
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, safeName)
            }
        }
        val dmId = systemDm.enqueue(request)
        val record = DownloadItem(
            downloadManagerId = dmId,
            fileName = safeName,
            url = url,
            mimeType = mimeType,
            state = DownloadState.DOWNLOADING
        )
        repository.saveDownload(record)
        record
    }

    suspend fun refreshStatus(records: List<DownloadItem>): List<DownloadItem> =
        withContext(Dispatchers.IO) {
            records.map { item ->
                if (item.downloadManagerId < 0L) return@map item
                try {
                    val query = AndroidDownloadManager.Query().setFilterById(item.downloadManagerId)
                    systemDm.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val status = cursor.getInt(
                                cursor.getColumnIndexOrThrow(AndroidDownloadManager.COLUMN_STATUS)
                            )
                            val downloaded = cursor.getLong(
                                cursor.getColumnIndexOrThrow(
                                    AndroidDownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
                                )
                            )
                            val total = cursor.getLong(
                                cursor.getColumnIndexOrThrow(
                                    AndroidDownloadManager.COLUMN_TOTAL_SIZE_BYTES
                                )
                            )
                            val mapped = when (status) {
                                AndroidDownloadManager.STATUS_SUCCESSFUL -> DownloadState.COMPLETED
                                AndroidDownloadManager.STATUS_RUNNING -> DownloadState.DOWNLOADING
                                AndroidDownloadManager.STATUS_PAUSED -> DownloadState.PAUSED
                                AndroidDownloadManager.STATUS_FAILED -> DownloadState.FAILED
                                else -> DownloadState.PENDING
                            }
                            item.copy(
                                bytesDownloaded = downloaded.coerceAtLeast(0L),
                                totalBytes = total,
                                state = mapped
                            )
                        } else {
                            item.copy(state = DownloadState.CANCELLED)
                        }
                    } ?: item
                } catch (_: Exception) {
                    item
                }
            }
        }

    suspend fun cancelDownload(item: DownloadItem) {
        if (item.downloadManagerId >= 0L) {
            try {
                systemDm.remove(item.downloadManagerId)
            } catch (_: Exception) {
            }
        }
        repository.deleteDownload(item.id)
    }

    suspend fun retryDownload(item: DownloadItem): Result<DownloadItem> {
        repository.deleteDownload(item.id)
        return enqueueDownload(
            url = item.url,
            fileName = item.fileName,
            userAgent = BrowserConstants.DESKTOP_USER_AGENT,
            mimeType = item.mimeType,
            isIncognito = false
        )
    }

    suspend fun clearAllRecords() {
        repository.clearAllDownloads()
    }

    fun openDownloadedFile(item: DownloadItem): Boolean {
        return try {
            val uri = systemDm.getUriForDownloadedFile(item.downloadManagerId)
            if (uri != null) {
                val safeMime = item.mimeType.ifBlank { "application/octet-stream" }
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, safeMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } else {
                openSystemDownloadsApp()
            }
        } catch (_: Exception) {
            openSystemDownloadsApp()
        }
    }

    fun openSystemDownloadsApp(): Boolean {
        return try {
            context.startActivity(
                Intent(AndroidDownloadManager.ACTION_VIEW_DOWNLOADS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Exception) {
            false
        }
    }
}
