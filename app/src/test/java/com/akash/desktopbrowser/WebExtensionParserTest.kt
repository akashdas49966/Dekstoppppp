package com.akash.desktopbrowser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.akash.desktopbrowser.extension.ExtensionManifestParser
import com.akash.desktopbrowser.security.ZipSecurityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebExtensionParserTest {

    @Test
    fun `bundled extension manifests parse popups, options, permissions, and scripts accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val quickNoteJson = context.assets.open("extensions/quick-note-popup/manifest.json")
            .bufferedReader().use { it.readText() }
        val quickNote = ExtensionManifestParser.parseManifestJson(quickNoteJson)
        assertEquals("quick-note@akash.extensions", quickNote.id)
        assertEquals("Quick Note & Counter", quickNote.name)
        assertEquals("popup.html", quickNote.defaultPopup)
        assertTrue(quickNote.hasBackgroundScripts)
        assertTrue("storage" in quickNote.permissions)
        assertNull(quickNote.optionsPage)

        val inspectorJson = context.assets.open("extensions/page-inspector-utility/manifest.json")
            .bufferedReader().use { it.readText() }
        val inspector = ExtensionManifestParser.parseManifestJson(inspectorJson)
        assertEquals("page-inspector@akash.extensions", inspector.id)
        assertEquals("popup.html", inspector.defaultPopup)
        assertTrue("activeTab" in inspector.permissions)
        assertTrue("<all_urls>" in inspector.hostPermissions)
        assertTrue(inspector.contentScriptMatches.contains("https://*/*"))

        val sitePrefsJson = context.assets.open("extensions/site-prefs-settings/manifest.json")
            .bufferedReader().use { it.readText() }
        val sitePrefs = ExtensionManifestParser.parseManifestJson(sitePrefsJson)
        assertEquals("site-prefs@akash.extensions", sitePrefs.id)
        assertEquals("popup.html", sitePrefs.defaultPopup)
        assertEquals("options.html", sitePrefs.optionsPage)
        assertFalse(sitePrefs.openOptionsInTab)
    }

    @Test
    fun `validateExtensionFileName accepts xpi and zip while explaining crx limitation`() {
        assertNull(ExtensionManifestParser.validateExtensionFileName("ublock_origin.xpi"))
        assertNull(ExtensionManifestParser.validateExtensionFileName("custom_addon.zip"))

        val crxErr = ExtensionManifestParser.validateExtensionFileName("chrome_ext.crx")
        assertNotNull(crxErr)
        assertTrue(crxErr!!.contains("Chrome Web Store (.crx)", ignoreCase = true))

        val unknownErr = ExtensionManifestParser.validateExtensionFileName("readme.txt")
        assertNotNull(unknownErr)
    }

    @Test
    fun `ZipSecurityHelper blocks path traversal and accepts valid extension paths`() {
        assertTrue(ZipSecurityHelper.isSafeEntryName("manifest.json"))
        assertTrue(ZipSecurityHelper.isSafeEntryName("popup/popup.html"))
        assertTrue(ZipSecurityHelper.isSafeEntryName("META-INF/mozilla.rsa"))

        assertFalse(ZipSecurityHelper.isSafeEntryName("../evil.js"))
        assertFalse(ZipSecurityHelper.isSafeEntryName("popup/../../evil.js"))
        assertFalse(ZipSecurityHelper.isSafeEntryName("/etc/passwd"))
        assertFalse(ZipSecurityHelper.isSafeEntryName("C:\\Windows\\system.ini"))
        assertFalse(ZipSecurityHelper.isSafeEntryName("sub\\file.js"))
        assertFalse(ZipSecurityHelper.isSafeEntryName(""))
    }
}
