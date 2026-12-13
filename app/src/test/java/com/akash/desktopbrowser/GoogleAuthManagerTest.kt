package com.akash.desktopbrowser

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.akash.desktopbrowser.security.GoogleAuthManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAuthManagerTest {

    @Test
    fun `pkce s256 challenge matches sha256 base64url of verifier`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = GoogleAuthManager(context)
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"

        val expectedDigest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        val expectedChallenge = Base64.getUrlEncoder().withoutPadding().encodeToString(expectedDigest)

        assertEquals(expectedChallenge, manager.computeS256Challenge(verifier))
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", manager.computeS256Challenge(verifier))
    }

    @Test
    fun `prepareOAuthPkceRequest builds compliant authUri and validates state`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = GoogleAuthManager(context)
        manager.saveClientIdOverrides(
            webClientId = "test-web-id.apps.googleusercontent.com",
            androidClientId = "test-android-id.apps.googleusercontent.com"
        )

        val result = manager.prepareOAuthPkceRequest()
        assertTrue(result.isSuccess)
        val req = result.getOrThrow()

        assertEquals("https", req.authUri.scheme)
        assertEquals("accounts.google.com", req.authUri.host)
        assertEquals("/o/oauth2/v2/auth", req.authUri.path)
        assertEquals("S256", req.authUri.getQueryParameter("code_challenge_method"))
        assertEquals("code", req.authUri.getQueryParameter("response_type"))
        assertEquals(req.codeChallenge, req.authUri.getQueryParameter("code_challenge"))
        assertEquals(req.state, req.authUri.getQueryParameter("state"))
        assertEquals(manager.redirectUri, req.authUri.getQueryParameter("redirect_uri"))
        assertEquals("test-android-id.apps.googleusercontent.com", req.authUri.getQueryParameter("client_id"))

        // Verify redirect URI matcher
        assertTrue(manager.isOAuthRedirectUri(Uri.parse("${manager.redirectUri}?code=abc&state=${req.state}")))
        assertFalse(manager.isOAuthRedirectUri(Uri.parse("https://example.com/oauth2redirect")))

        // Mismatched state is rejected with SecurityException and clears pending session
        val mismatchUri = Uri.parse("${manager.redirectUri}?code=abc&state=tampered_state")
        val mismatchResult = manager.handleOAuthRedirectUri(mismatchUri)
        assertTrue(mismatchResult.isFailure)
        assertTrue(mismatchResult.exceptionOrNull() is SecurityException)
        assertNotNull(manager.authState.value.lastError)
        assertTrue(manager.authState.value.lastError!!.contains("state", ignoreCase = true))

        // Replaying after state consumption is rejected cleanly
        val replayResult = manager.handleOAuthRedirectUri(Uri.parse("${manager.redirectUri}?code=abc&state=${req.state}"))
        assertTrue(replayResult.isFailure)
        assertTrue(replayResult.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `handleOAuthRedirectUri reports oauth error query parameter`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = GoogleAuthManager(context)
        manager.saveClientIdOverrides("web-id.apps.googleusercontent.com", "")
        val req = manager.prepareOAuthPkceRequest().getOrThrow()

        val errorUri = Uri.parse("${manager.redirectUri}?state=${req.state}&error=access_denied&error_description=User%20cancelled")
        val result = manager.handleOAuthRedirectUri(errorUri)

        assertTrue(result.isFailure)
        val err = manager.authState.value.lastError.orEmpty()
        assertTrue("Expected error banner message, got: $err", err.contains("User cancelled"))
    }

    @Test
    fun `constantTimeEquals and isGoogleOAuthOrSignInUrl enforce strict security boundaries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = GoogleAuthManager(context)

        assertTrue(manager.constantTimeEquals("abc-123-xyz", "abc-123-xyz"))
        assertFalse(manager.constantTimeEquals("abc-123-xyz", "abc-123-xyZ"))
        assertFalse(manager.constantTimeEquals("short", "longer-token"))

        assertTrue(GoogleAuthManager.isGoogleOAuthOrSignInUrl("https://accounts.google.com/o/oauth2/v2/auth?client_id=123"))
        assertTrue(GoogleAuthManager.isGoogleOAuthOrSignInUrl("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(GoogleAuthManager.isGoogleOAuthOrSignInUrl("https://accounts.youtube.com/signin"))
        assertFalse(GoogleAuthManager.isGoogleOAuthOrSignInUrl("https://www.google.com/search?q=android"))
        assertFalse(GoogleAuthManager.isGoogleOAuthOrSignInUrl("https://evil-accounts.google.com.attacker.tld/o/oauth2/v2/auth"))
    }
}
