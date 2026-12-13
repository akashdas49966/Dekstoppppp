package com.akash.desktopbrowser

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.akash.desktopbrowser.extension.InstalledGeckoExtensionUi
import com.akash.desktopbrowser.model.BrowserEngineType
import com.akash.desktopbrowser.model.BrowserSettings
import com.akash.desktopbrowser.ui.components.ChromeZoomPopoverOverlay
import com.akash.desktopbrowser.ui.components.ExtensionPanelOverlay
import com.akash.desktopbrowser.ui.components.FindInPageBar
import com.akash.desktopbrowser.ui.theme.AkashDesktopTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserOverlaysUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `chrome zoom popover displays percentage and invokes zoom callbacks`() {
        var zoomInCount = 0
        var zoomOutCount = 0
        var resetCount = 0

        composeRule.setContent {
            AkashDesktopTheme(settings = BrowserSettings(), isIncognito = false) {
                ChromeZoomPopoverOverlay(
                    visible = true,
                    zoomPercent = 125,
                    currentHost = "github.com",
                    isIncognito = false,
                    onZoomIn = { zoomInCount++ },
                    onZoomOut = { zoomOutCount++ },
                    onResetZoom = { resetCount++ },
                    onSetZoomExact = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("zoom_popover_card").assertIsDisplayed()
        composeRule.onNodeWithTag("zoom_percent_label", useUnmergedTree = true).assertTextEquals("125%")

        composeRule.onNodeWithTag("zoom_in_button").performClick()
        composeRule.onNodeWithTag("zoom_out_button").performClick()
        composeRule.onNodeWithTag("zoom_reset_button").performClick()

        assertEquals(1, zoomInCount)
        assertEquals(1, zoomOutCount)
        assertEquals(1, resetCount)
    }

    @Test
    fun `extension panel renders installed items, toggles switch, and triggers manage and install`() {
        val sampleExtension = InstalledGeckoExtensionUi(
            id = "quick-note@akash.extensions",
            name = "Quick Note & Counter",
            version = "1.0.0",
            description = "Popup scratchpad",
            enabled = true,
            isBuiltInSample = true,
            permissions = listOf("storage"),
            origins = emptyList(),
            hasPopup = true,
            hasOptionsPage = false,
            optionsPageUrl = null,
            openOptionsInTab = false,
            badgeText = "3",
            actionTitle = "Quick Note",
            iconBitmap = null,
            disabledReason = null
        )

        var toggled: Pair<String, Boolean>? = null
        var managed = false
        var installed = false
        var dismissed = false

        composeRule.setContent {
            AkashDesktopTheme(settings = BrowserSettings(), isIncognito = false) {
                ExtensionPanelOverlay(
                    extensions = listOf(sampleExtension),
                    browserEngineType = BrowserEngineType.GECKOVIEW,
                    onSwitchToGeckoView = {},
                    onOpenExtensionPopup = {},
                    onOpenExtensionOptions = {},
                    onToggleExtensionEnabled = { id, en -> toggled = id to en },
                    onManageExtensions = { managed = true },
                    onInstallExtensions = { installed = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("extension_panel_card").assertIsDisplayed()
        composeRule.onNodeWithTag("extension_panel_item_quick-note@akash.extensions").assertIsDisplayed()
        composeRule.onNodeWithTag("extension_panel_switch_quick-note@akash.extensions").performClick()
        assertEquals("quick-note@akash.extensions" to false, toggled)

        composeRule.onNodeWithTag("extension_panel_manage_button").performClick()
        assertTrue(managed)

        composeRule.onNodeWithTag("extension_panel_install_button").performClick()
        assertTrue(installed)

        composeRule.onNodeWithTag("extension_panel_scrim").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `find in page bar tracks query input, match count, and navigation callbacks`() {
        var latestQuery = ""
        var nextForwardCalls = 0
        var prevBackwardCalls = 0
        var closed = false

        composeRule.setContent {
            AkashDesktopTheme(settings = BrowserSettings(), isIncognito = false) {
                FindInPageBar(
                    visible = true,
                    query = "compose",
                    currentMatch = 1,
                    totalMatches = 5,
                    onQueryChange = { latestQuery = it },
                    onFindNext = { forward -> if (forward) nextForwardCalls++ else prevBackwardCalls++ },
                    onClose = { closed = true }
                )
            }
        }

        composeRule.onNodeWithTag("find_match_count").assertTextEquals("2 / 5")
        composeRule.onNodeWithTag("find_next_button").performClick()
        composeRule.onNodeWithTag("find_prev_button").performClick()
        composeRule.onNodeWithTag("find_in_page_input").performTextInput("ui")
        composeRule.onNodeWithTag("find_close_button").performClick()

        assertEquals(1, nextForwardCalls)
        assertEquals(1, prevBackwardCalls)
        assertTrue(latestQuery.contains("ui"))
        assertTrue(closed)
    }
}
