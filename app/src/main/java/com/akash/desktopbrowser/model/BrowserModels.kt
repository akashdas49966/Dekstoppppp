package com.akash.desktopbrowser.model

import java.util.UUID

data class BookmarkFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val folderId: String = DEFAULT_FOLDER_ID,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEFAULT_FOLDER_ID = "bookmarks_bar"
    }
}

data class HistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

enum class HistoryClearRange(val label: String, val durationMs: Long?) {
    LAST_HOUR("Last hour", 60L * 60L * 1000L),
    LAST_24_HOURS("Last 24 hours", 24L * 60L * 60L * 1000L),
    LAST_7_DAYS("Last 7 days", 7L * 24L * 60L * 60L * 1000L),
    LAST_30_DAYS("Last 30 days", 30L * 24L * 60L * 60L * 1000L),
    ALL_TIME("All time", null)
}

enum class DownloadState(val label: String) {
    PENDING("Pending"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val downloadManagerId: Long,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val state: DownloadState = DownloadState.PENDING,
    val timestamp: Long = System.currentTimeMillis()
)

data class ShortcutItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val iconType: String = "web",
    val sortOrder: Int = 0
)

data class SuggestionItem(
    val text: String,
    val url: String? = null,
    val subtitle: String? = null
)
