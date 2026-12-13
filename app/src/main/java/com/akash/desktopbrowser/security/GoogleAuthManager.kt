package com.akash.desktopbrowser.security

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

data class GoogleAuthAccount(
    val email: String,
    val displayName: String,
    val photoUrl: String? = null,
    val authMethod: String,
    val signedInAtMs: Long = System.currentTimeMillis()
)

data class GoogleAuthState(
    val account: GoogleAuthAccount? = null,
    val isSigningIn: Boolean = false,
    val lastError: String? = null,
    val lastStatusMessage: String? = null,
    val hasConfiguredWebClientId: Boolean = false,
    val hasConfiguredAndroidClientId: Boolean = false,
    val redirectUri: String = ""
)

data class OAuthPkceRequest(
    val authUri: Uri,
    val state: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val nonce: String,
    val redirectUri: String
)

class GoogleAuthManager(private val context: Context) {

    private val vault = SecureVault(context, "akash_google_auth_vault")
    private val secureRandom = SecureRandom()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val redirectScheme: String = BuildConfig.APPLICATION_ID
    val redirectUri: String = "${BuildConfig.APPLICATION_ID}://oauth2redirect"

    private val _authState = MutableStateFlow(loadInitialState())
    val authState: StateFlow<GoogleAuthState> = _authState.asStateFlow()

    private fun loadInitialState(): GoogleAuthState {
        val email = vault.getString(KEY_EMAIL)
        val name = vault.getString(KEY_NAME)
        val photo = vault.getString(KEY_PHOTO)
        val method = vault.getString(KEY_METHOD)
        val signedInAt = vault.getString(KEY_SIGNED_IN_AT)?.toLongOrNull() ?: 0L
        val account = if (!email.isNullOrBlank()) {
            GoogleAuthAccount(
                email = email,
                displayName = name?.takeIf { it.isNotBlank() } ?: email,
                photoUrl = photo?.takeIf { it.isNotBlank() },
                authMethod = method?.takeIf { it.isNotBlank() } ?: "OAuth 2.0",
                signedInAtMs = signedInAt
            )
        } else {
            null
        }
        return GoogleAuthState(
            account = account,
            hasConfiguredWebClientId = resolveWebClientId() != null,
            hasConfiguredAndroidClientId = resolveAndroidClientId() != null,
            redirectUri = redirectUri
        )
    }

    fun resolveWebClientId(): String? {
        val override = vault.getString(KEY_CUSTOM_WEB_CLIENT_ID)?.trim()
        if (!override.isNullOrBlank() && !isPlaceholderClientId(override)) return override
        val fromBuild = BuildConfig.GOOGLE_OAUTH_CLIENT_ID.trim()
        return fromBuild.takeIf { it.isNotBlank() && !isPlaceholderClientId(it) }
    }

    fun resolveAndroidClientId(): String? {
        val override = vault.getString(KEY_CUSTOM_ANDROID_CLIENT_ID)?.trim()
        if (!override.isNullOrBlank() && !isPlaceholderClientId(override)) return override
        val fromBuild = BuildConfig.GOOGLE_ANDROID_CLIENT_ID.trim()
        return fromBuild.takeIf { it.isNotBlank() && !isPlaceholderClientId(it) }
    }

    fun saveClientIdOverrides(webClientId: String, androidClientId: String) {
        val cleanWeb = webClientId.trim()
        val cleanAndroid = androidClientId.trim()
        if (cleanWeb.isNotEmpty()) {
            vault.putString(KEY_CUSTOM_WEB_CLIENT_ID, cleanWeb)
        } else {
            vault.remove(KEY_CUSTOM_WEB_CLIENT_ID)
        }
        if (cleanAndroid.isNotEmpty()) {
            vault.putString(KEY_CUSTOM_ANDROID_CLIENT_ID, cleanAndroid)
        } else {
            vault.remove(KEY_CUSTOM_ANDROID_CLIENT_ID)
        }
        _authState.value = _authState.value.copy(
            hasConfiguredWebClientId = resolveWebClientId() != null,
            hasConfiguredAndroidClientId = resolveAndroidClientId() != null,
            lastError = null,
            lastStatusMessage = "OAuth Client ID settings updated."
        )
    }

    fun clearError() {
        _authState.value = _authState.value.copy(lastError = null)
    }

    fun clearStatusMessage() {
        _authState.value = _authState.value.copy(lastStatusMessage = null)
    }

    suspend fun signInWithCredentialManager(activity: Activity): Result<GoogleAuthAccount> {
        val webClientId = resolveWebClientId()
        if (webClientId == null) {
            val msg = "Google Sign-In requires a configured Web OAuth Client ID (GOOGLE_OAUTH_CLIENT_ID in Secrets or Browser Settings -> Google Account)."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return Result.failure(IllegalStateException(msg))
        }

        _authState.value = _authState.value.copy(isSigningIn = true, lastError = null, lastStatusMessage = null)
        return try {
            val credentialManager = CredentialManager.create(activity)
            val nonce = generateUrlSafeToken(24)

            val response = try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setNonce(nonce)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                credentialManager.getCredential(context = activity, request = request)
            } catch (_: NoCredentialException) {
                val buttonOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .setNonce(nonce)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(buttonOption)
                    .build()
                credentialManager.getCredential(context = activity, request = fallbackRequest)
            }

            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val email = googleCred.id
                val displayName = googleCred.displayName ?: email
                val photoUrl = googleCred.profilePictureUri?.toString()
                val account = GoogleAuthAccount(
                    email = email,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    authMethod = "Android Credential Manager"
                )
                persistSignedInAccount(account)
                _authState.value = _authState.value.copy(
                    account = account,
                    isSigningIn = false,
                    lastError = null,
                    lastStatusMessage = "Signed in as ${account.email} via Credential Manager."
                )
                Result.success(account)
            } else {
                val msg = "Unexpected credential type returned by Credential Manager."
                _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: GetCredentialCancellationException) {
            val msg = "Google Sign-In was cancelled."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            Result.failure(e)
        } catch (e: GoogleIdTokenParsingException) {
            val msg = "Invalid Google ID token received: ${e.message ?: "parse error"}"
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            Result.failure(e)
        } catch (e: GetCredentialException) {
            val msg = "Credential Manager sign-in failed: ${e.errorMessage ?: e.type}"
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            Result.failure(e)
        } catch (e: Exception) {
            val msg = "Google Sign-In failed: ${e.message ?: "unknown error"}"
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            Result.failure(e)
        }
    }

    fun prepareOAuthPkceRequest(): Result<OAuthPkceRequest> {
        val clientId = resolveAndroidClientId() ?: resolveWebClientId()
        if (clientId == null) {
            val msg = "Google OAuth 2.0 PKCE requires GOOGLE_ANDROID_CLIENT_ID (or GOOGLE_OAUTH_CLIENT_ID) in Secrets or Browser Settings -> Google Account."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return Result.failure(IllegalStateException(msg))
        }
        val state = generateUrlSafeToken(32)
        val codeVerifier = generateUrlSafeToken(64)
        val codeChallenge = computeS256Challenge(codeVerifier)
        val nonce = generateUrlSafeToken(24)

        val pendingJson = JSONObject().apply {
            put("state", state)
            put("codeVerifier", codeVerifier)
            put("nonce", nonce)
            put("clientId", clientId)
            put("redirectUri", redirectUri)
            put("createdAtMs", System.currentTimeMillis())
        }.toString()
        vault.putString(KEY_PENDING_OAUTH, pendingJson)

        val authUri = Uri.Builder()
            .scheme("https")
            .authority("accounts.google.com")
            .path("/o/oauth2/v2/auth")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", "openid email profile")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("nonce", nonce)
            .appendQueryParameter("prompt", "select_account")
            .build()

        _authState.value = _authState.value.copy(
            isSigningIn = true,
            lastError = null,
            lastStatusMessage = null
        )
        return Result.success(
            OAuthPkceRequest(
                authUri = authUri,
                state = state,
                codeVerifier = codeVerifier,
                codeChallenge = codeChallenge,
                nonce = nonce,
                redirectUri = redirectUri
            )
        )
    }

    fun launchOAuthWithAuthTabOrCustomTab(
        activity: Activity,
        authTabLauncher: ActivityResultLauncher<Intent>?
    ): Result<String> {
        val reqResult = prepareOAuthPkceRequest()
        val req = reqResult.getOrElse { return Result.failure(it) }

        return try {
            val packageName = CustomTabsClient.getPackageName(activity, null)
            if (authTabLauncher != null && !packageName.isNullOrBlank()) {
                val authTabIntent = AuthTabIntent.Builder().build()
                authTabIntent.launch(authTabLauncher, req.authUri, redirectScheme)
                Result.success("Launched Android Auth Tab ($packageName)")
            } else {
                val customTabs = CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                    .build()
                customTabs.launchUrl(activity, req.authUri)
                Result.success("Launched Chrome Custom Tab")
            }
        } catch (e: Exception) {
            runCatching {
                val customTabs = CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build()
                customTabs.launchUrl(activity, req.authUri)
                return Result.success("Launched Custom Tab fallback")
            }.getOrElse { fallbackErr ->
                vault.remove(KEY_PENDING_OAUTH)
                val msg = "No compatible browser found for secure OAuth Tab: ${fallbackErr.message ?: e.message}"
                _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
                Result.failure(fallbackErr)
            }
        }
    }

    fun launchSiteGoogleSignInInCustomTab(activity: Activity, targetUrl: String): Result<Unit> {
        if (!SecurityUtils.isHttpsUrl(targetUrl)) {
            return Result.failure(IllegalArgumentException("Google Sign-In URL must use HTTPS."))
        }
        return runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(false)
                .build()
            customTabs.launchUrl(activity, Uri.parse(targetUrl))
        }.onFailure { err ->
            _authState.value = _authState.value.copy(
                lastError = "Unable to open Chrome Custom Tab for Google Sign-In: ${err.message}"
            )
        }
    }

    fun isOAuthRedirectUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals(redirectScheme, ignoreCase = true) &&
            uri.host.equals("oauth2redirect", ignoreCase = true)
    }

    suspend fun handleOAuthRedirectUri(uri: Uri): Result<GoogleAuthAccount> = withContext(Dispatchers.IO) {
        if (!isOAuthRedirectUri(uri)) {
            return@withContext Result.failure(IllegalArgumentException("Unrecognized redirect URI"))
        }

        val rawPending = vault.getString(KEY_PENDING_OAUTH)
        vault.remove(KEY_PENDING_OAUTH)
        if (rawPending.isNullOrBlank()) {
            val msg = "OAuth session expired or was not initiated from this browser."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val pending = runCatching { JSONObject(rawPending) }.getOrNull()
        val expectedState = pending?.optString("state").orEmpty()
        val codeVerifier = pending?.optString("codeVerifier").orEmpty()
        val clientId = pending?.optString("clientId").orEmpty()
        val storedRedirect = pending?.optString("redirectUri").orEmpty()
        val createdAtMs = pending?.optLong("createdAtMs") ?: 0L

        if (expectedState.isBlank() || codeVerifier.isBlank() || clientId.isBlank()) {
            val msg = "Corrupted OAuth PKCE state; please retry sign-in."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        if (System.currentTimeMillis() - createdAtMs > OAUTH_STATE_TTL_MS) {
            val msg = "OAuth authorization timed out (over 10 minutes). Please try again."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val returnedState = uri.getQueryParameter("state").orEmpty()
        if (!constantTimeEquals(expectedState, returnedState)) {
            val msg = "OAuth security check failed: state parameter mismatch."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(SecurityException(msg))
        }

        val oauthError = uri.getQueryParameter("error")
        if (!oauthError.isNullOrBlank()) {
            val desc = uri.getQueryParameter("error_description")?.takeIf { it.isNotBlank() } ?: oauthError
            val msg = "Google authorization failed: $desc"
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val code = uri.getQueryParameter("code").orEmpty()
        if (code.isBlank()) {
            val msg = "Google authorization did not return an authorization code."
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        return@withContext exchangeCodeWithPkce(
            code = code,
            codeVerifier = codeVerifier,
            clientId = clientId,
            redirectUri = storedRedirect.ifBlank { redirectUri }
        )
    }

    private fun exchangeCodeWithPkce(
        code: String,
        codeVerifier: String,
        clientId: String,
        redirectUri: String
    ): Result<GoogleAuthAccount> {
        return try {
            val formBody = FormBody.Builder()
                .add("client_id", clientId)
                .add("code", code)
                .add("code_verifier", codeVerifier)
                .add("redirect_uri", redirectUri)
                .add("grant_type", "authorization_code")
                .build()

            val tokenReq = Request.Builder()
                .url("https://oauth2.googleapis.com/token")
                .post(formBody)
                .build()

            val tokenJson = httpClient.newCall(tokenReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errDesc = runCatching {
                        val obj = JSONObject(body)
                        obj.optString("error_description").ifBlank { obj.optString("error") }
                    }.getOrNull()
                    val msg = "OAuth token exchange failed (HTTP ${res.code})${if (!errDesc.isNullOrBlank()) ": $errDesc" else ""}"
                    _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
                    return Result.failure(IllegalStateException(msg))
                }
                JSONObject(body)
            }

            val accessToken = tokenJson.optString("access_token")
            if (accessToken.isBlank()) {
                val msg = "OAuth token response missing access_token."
                _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
                return Result.failure(IllegalStateException(msg))
            }

            val userReq = Request.Builder()
                .url("https://openidconnect.googleapis.com/v1/userinfo")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val userObj = httpClient.newCall(userReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = "Failed to fetch Google account profile (HTTP ${res.code})."
                    _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
                    return Result.failure(IllegalStateException(msg))
                }
                JSONObject(body)
            }

            val email = userObj.optString("email").takeIf { it.isNotBlank() }
                ?: userObj.optString("sub").ifBlank { "google-user" }
            val name = userObj.optString("name").takeIf { it.isNotBlank() } ?: email
            val picture = userObj.optString("picture").takeIf { it.isNotBlank() }

            val account = GoogleAuthAccount(
                email = email,
                displayName = name,
                photoUrl = picture,
                authMethod = "OAuth 2.0 PKCE (Auth Tab)"
            )
            persistSignedInAccount(account)
            _authState.value = _authState.value.copy(
                account = account,
                isSigningIn = false,
                lastError = null,
                lastStatusMessage = "Signed in as ${account.email} via OAuth 2.0 PKCE."
            )
            Result.success(account)
        } catch (e: Exception) {
            val msg = "OAuth token exchange failed: ${e.message ?: "network error"}"
            _authState.value = _authState.value.copy(isSigningIn = false, lastError = msg)
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        vault.remove(KEY_EMAIL)
        vault.remove(KEY_NAME)
        vault.remove(KEY_PHOTO)
        vault.remove(KEY_METHOD)
        vault.remove(KEY_SIGNED_IN_AT)
        vault.remove(KEY_PENDING_OAUTH)
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
        _authState.value = _authState.value.copy(
            account = null,
            isSigningIn = false,
            lastError = null,
            lastStatusMessage = "Signed out of Google account."
        )
    }

    private fun persistSignedInAccount(account: GoogleAuthAccount) {
        vault.putString(KEY_EMAIL, account.email)
        vault.putString(KEY_NAME, account.displayName)
        if (!account.photoUrl.isNullOrBlank()) {
            vault.putString(KEY_PHOTO, account.photoUrl)
        } else {
            vault.remove(KEY_PHOTO)
        }
        vault.putString(KEY_METHOD, account.authMethod)
        vault.putString(KEY_SIGNED_IN_AT, account.signedInAtMs.toString())
    }

    fun generateUrlSafeToken(byteLength: Int): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun computeS256Challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8)
        )
    }

    companion object {
        private const val OAUTH_STATE_TTL_MS = 10 * 60 * 1000L
        private const val KEY_EMAIL = "google_email"
        private const val KEY_NAME = "google_name"
        private const val KEY_PHOTO = "google_photo"
        private const val KEY_METHOD = "google_method"
        private const val KEY_SIGNED_IN_AT = "google_signed_in_at"
        private const val KEY_PENDING_OAUTH = "oauth_pending_state"
        private const val KEY_CUSTOM_WEB_CLIENT_ID = "custom_google_web_client_id"
        private const val KEY_CUSTOM_ANDROID_CLIENT_ID = "custom_google_android_client_id"

        fun isPlaceholderClientId(value: String): Boolean {
            return value == "YOUR_GOOGLE_WEB_CLIENT_ID" ||
                value == "YOUR_GOOGLE_ANDROID_CLIENT_ID" ||
                value.startsWith("YOUR_", ignoreCase = true)
        }

        /**
         * Detects Google OAuth / Sign-In endpoints where embedded Android WebView
         * is rejected with `403 disallowed_useragent` under Google's security policy.
         */
        fun isGoogleOAuthOrSignInUrl(url: String): Boolean {
            val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
            val host = uri.host?.lowercase().orEmpty()
            if (host != "accounts.google.com" && host != "accounts.youtube.com") return false
            val path = uri.path?.lowercase().orEmpty()
            return path.startsWith("/o/oauth2") ||
                path.startsWith("/v3/signin") ||
                path.startsWith("/signin") ||
                path.startsWith("/servicelogin") ||
                path.startsWith("/accountchooser") ||
                path.startsWith("/interactiveLogin", ignoreCase = true)
        }
    }
}
