package com.akash.desktopbrowser

import com.akash.desktopbrowser.manager.BrowserTabManager
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.SearchEngine
import com.akash.desktopbrowser.navigation.NavigationController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserAndExportTest {

    @Test
    fun `navigation controller resolves hosts, urls, home, and search terms`() {
        assertEquals(
            BrowserConstants.HOME_URL,
            NavigationController.resolveInputToUrl("", SearchEngine.GOOGLE)
        )
        assertEquals(
            BrowserConstants.HOME_URL,
            NavigationController.resolveInputToUrl("about:home", SearchEngine.GOOGLE)
        )
        assertEquals(
            "https://github.com",
            NavigationController.resolveInputToUrl("github.com", SearchEngine.GOOGLE)
        )
        assertEquals(
            "http://example.org/test",
            NavigationController.resolveInputToUrl("http://example.org/test", SearchEngine.BING)
        )
        assertEquals(
            "https://www.google.com/search?q=android+compose",
            NavigationController.resolveInputToUrl("android compose", SearchEngine.GOOGLE)
        )
    }

    @Test
    fun `tab manager handles open, limit, incognito counts, and fallback close`() {
        val manager = BrowserTabManager()
        manager.restoreTabs(emptyList(), null, desktopDefault = true, zoomPercent = 100)
        assertEquals(1, manager.tabs.value.size)

        val second = manager.openTab(
            url = "https://www.google.com",
            isIncognito = true,
            isDesktopMode = true,
            zoomPercent = 100,
            maxTabs = 2
        )
        assertNotNull(second)
        assertEquals(2, manager.tabs.value.size)

        val blocked = manager.openTab(
            url = "https://github.com",
            isIncognito = false,
            isDesktopMode = true,
            zoomPercent = 100,
            maxTabs = 2
        )
        assertNull(blocked)

        val (closed, remainingIncognito) = manager.closeTab(second!!.id, desktopDefault = true, zoomPercent = 100)
        assertEquals(second.id, closed?.id)
        assertEquals(0, remainingIncognito)
        assertTrue(manager.tabs.value.isNotEmpty())
    }
}
