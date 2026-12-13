package com.akash.desktopbrowser.manager

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

class IncognitoManager {

    val isMultiProfileSupported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun configureWebViewProfile(webView: WebView) {
        if (isMultiProfileSupported) {
            try {
                WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)
            } catch (_: Exception) {
            }
        }
    }

    fun endIncognitoSessionIfNoTabsLeft(remainingIncognitoTabs: Int, lastClosedWebView: WebView? = null) {
        if (remainingIncognitoTabs > 0) return
        if (isMultiProfileSupported) {
            try {
                ProfileStore.getInstance().deleteProfile(INCOGNITO_PROFILE_NAME)
            } catch (_: Exception) {
            }
        } else {
            try {
                CookieManager.getInstance().removeSessionCookies(null)
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                lastClosedWebView?.clearCache(true)
                lastClosedWebView?.clearFormData()
                lastClosedWebView?.clearHistory()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val INCOGNITO_PROFILE_NAME = "akash_incognito_profile"
        const val PRIVACY_LIMITATION_SUMMARY =
            "Incognito mode keeps browsing history, form inputs, and private cookies out of AKASH Desktop Browser's local storage once all private tabs are closed. It does NOT hide your network activity from your ISP, Wi-Fi administrator, employer, or the websites you visit."
    }
}
