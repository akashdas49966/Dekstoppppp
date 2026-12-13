package com.akash.desktopbrowser.manager

import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BrowserTabManager {

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    fun restoreTabs(savedTabs: List<BrowserTab>, activeId: String?, desktopDefault: Boolean, zoomPercent: Int) {
        if (savedTabs.isNotEmpty()) {
            _tabs.value = savedTabs
            _activeTabId.value = savedTabs.firstOrNull { it.id == activeId }?.id ?: savedTabs.first().id
        } else {
            val initial = BrowserTab(
                url = BrowserConstants.HOME_URL,
                title = "New Tab",
                isDesktopMode = desktopDefault,
                zoomPercent = zoomPercent
            )
            _tabs.value = listOf(initial)
            _activeTabId.value = initial.id
        }
    }

    fun getActiveTab(): BrowserTab? {
        val id = _activeTabId.value
        return _tabs.value.firstOrNull { it.id == id } ?: _tabs.value.firstOrNull()
    }

    fun openTab(
        url: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        zoomPercent: Int,
        maxTabs: Int,
        select: Boolean = true
    ): BrowserTab? {
        if (_tabs.value.size >= maxTabs) {
            return null
        }
        val tab = BrowserTab(
            url = url,
            title = if (url == BrowserConstants.HOME_URL) {
                if (isIncognito) "Incognito Tab" else "New Tab"
            } else url,
            isIncognito = isIncognito,
            isDesktopMode = isDesktopMode,
            zoomPercent = zoomPercent,
            sortOrder = _tabs.value.size
        )
        _tabs.update { it + tab }
        if (select) {
            _activeTabId.value = tab.id
        }
        return tab
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { current ->
            current.map { if (it.id == tabId) transform(it) else it }
        }
    }

    fun closeTab(
        tabId: String,
        desktopDefault: Boolean,
        zoomPercent: Int
    ): Pair<BrowserTab?, Int> {
        val current = _tabs.value
        val index = current.indexOfFirst { it.id == tabId }
        if (index < 0) return null to current.count { it.isIncognito }

        val closing = current[index]
        val remaining = current.filterNot { it.id == tabId }
        val remainingIncognito = remaining.count { it.isIncognito }

        if (remaining.isEmpty()) {
            val replacement = BrowserTab(
                url = BrowserConstants.HOME_URL,
                title = "New Tab",
                isIncognito = false,
                isDesktopMode = desktopDefault,
                zoomPercent = zoomPercent
            )
            _tabs.value = listOf(replacement)
            _activeTabId.value = replacement.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val nextIdx = (index - 1).coerceIn(0, remaining.lastIndex)
                _activeTabId.value = remaining[nextIdx].id
            }
        }
        return closing to remainingIncognito
    }
}
