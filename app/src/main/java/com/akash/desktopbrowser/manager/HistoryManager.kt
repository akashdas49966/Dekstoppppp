package com.akash.desktopbrowser.manager

import com.akash.desktopbrowser.data.BrowserRepository
import com.akash.desktopbrowser.model.HistoryClearRange
import com.akash.desktopbrowser.model.HistoryItem
import kotlinx.coroutines.flow.Flow

class HistoryManager(private val repository: BrowserRepository) {

    val historyFlow: Flow<List<HistoryItem>> = repository.historyFlow

    suspend fun recordVisit(title: String, url: String, isIncognito: Boolean) {
        if (isIncognito) return
        repository.recordHistoryVisit(title, url)
    }

    suspend fun deleteEntry(id: String) {
        repository.deleteHistoryItem(id)
    }

    suspend fun clearByRange(range: HistoryClearRange) {
        val since = range.durationMs?.let { System.currentTimeMillis() - it }
        repository.deleteHistorySince(since)
    }
}
