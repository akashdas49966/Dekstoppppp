package com.akash.desktopbrowser.manager

import com.akash.desktopbrowser.data.BrowserRepository
import com.akash.desktopbrowser.model.BookmarkFolder
import com.akash.desktopbrowser.model.BookmarkItem
import kotlinx.coroutines.flow.Flow

class BookmarkManager(private val repository: BrowserRepository) {

    val foldersFlow: Flow<List<BookmarkFolder>> = repository.foldersFlow
    val bookmarksFlow: Flow<List<BookmarkItem>> = repository.bookmarksFlow

    suspend fun addOrUpdateBookmark(
        id: String? = null,
        title: String,
        url: String,
        folderId: String = BookmarkItem.DEFAULT_FOLDER_ID
    ) {
        val cleanUrl = normalizeBookmarkUrl(url)
        val item = BookmarkItem(
            id = id ?: java.util.UUID.randomUUID().toString(),
            title = title.ifBlank { cleanUrl },
            url = cleanUrl,
            folderId = folderId
        )
        repository.saveBookmark(item)
    }

    suspend fun removeBookmarkById(id: String) {
        repository.deleteBookmarkById(id)
    }

    suspend fun toggleBookmark(title: String, url: String, existingBookmarks: List<BookmarkItem>): Boolean {
        val match = existingBookmarks.firstOrNull { it.url.equals(url, ignoreCase = true) }
        return if (match != null) {
            repository.deleteBookmarkById(match.id)
            false
        } else {
            addOrUpdateBookmark(title = title, url = url)
            true
        }
    }

    suspend fun createFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        repository.saveFolder(BookmarkFolder(name = clean))
    }

    suspend fun deleteFolder(folderId: String) {
        repository.deleteFolder(folderId)
    }

    private fun normalizeBookmarkUrl(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t
        else "https://$t"
    }
}
