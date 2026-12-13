package com.example

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.ActionMode
import android.view.View
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.auth.AuthTabIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.akash.desktopbrowser.data.ProjectExportRepository
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.security.SecurityUtils
import com.akash.desktopbrowser.ui.screens.BrowserScreen
import com.akash.desktopbrowser.viewmodel.BrowserViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : FragmentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var isWindowFullscreen = false
    private var isVideoFullscreen = false
    private var isInPictureInPictureState by mutableStateOf(false)

    private var pendingRuntimePermissionResult: ((Boolean) -> Unit)? = null

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> {
                    val tabId = viewModel.activeTab.value?.id ?: return
                    viewModel.webViewPool.evaluateInTab(
                        tabId,
                        "(function(){var m=document.querySelector('video,audio');if(m){if(m.paused)m.play();else m.pause();}})();"
                    )
                }
                ACTION_PIP_EXPAND -> {
                    val expandIntent = Intent(this@MainActivity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    startActivity(expandIntent)
                }
            }
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = viewModel.pendingFileChooserCallback
        viewModel.pendingFileChooserCallback = null
        if (callback != null) {
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            callback.onReceiveValue(uris)
        }
    }

    private val openUserscriptLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.installUserscriptFromUri(uri)
        }
    }

    private val pickXpiPackageLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val displayName = resolveDisplayName(uri) ?: "extension.xpi"
            viewModel.installXpiPackageFromUri(uri, displayName)
        }
    }

    private val pickUnpackedExtensionLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.installUnpackedExtensionDir(treeUri)
        }
    }

    private val authTabLauncher = AuthTabIntent.registerActivityResultLauncher(this) { result ->
        if (result.resultCode == AuthTabIntent.RESULT_OK && result.resultUri != null) {
            viewModel.handleOAuthRedirectUri(result.resultUri!!)
        } else if (result.resultCode == AuthTabIntent.RESULT_CANCELED) {
            Toast.makeText(this, "Google Sign-In was cancelled.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "Google Sign-In interrupted (code ${result.resultCode}).",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                viewModel.navigateFromAddressBar(spoken)
            }
        }
    }

    private val exportZipDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.handleZipSavedToUri(uri)
        }
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.isNotEmpty() && grants.values.all { it }
        pendingRuntimePermissionResult?.invoke(allGranted)
        pendingRuntimePermissionResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyEdgeToEdgeTheme(dark = false)
        viewModel.warmUpWebView()

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_EXPAND)
        }
        ContextCompat.registerReceiver(this, pipActionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.settings, viewModel.hasIncognitoTabs) { settings, hasIncognito ->
                    settings.appLockEnabled || hasIncognito
                }.collect { shouldSecure ->
                    updateSecureWindowFlag(shouldSecure)
                }
            }
        }

        viewModel.onRequestAndroidPermissions = { permissions, onResult ->
            val missing = permissions.filter { perm ->
                ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isEmpty()) {
                onResult(true)
            } else {
                pendingRuntimePermissionResult?.invoke(false)
                pendingRuntimePermissionResult = onResult
                runtimePermissionsLauncher.launch(missing.toTypedArray())
            }
        }

        viewModel.onRequestBiometricUnlock = { title, subtitle, onResult ->
            authenticateWithBiometrics(title, subtitle, onResult)
        }

        viewModel.pendingFileChooserAction = { callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams? ->
            try {
                viewModel.pendingFileChooserCallback?.onReceiveValue(null)
                viewModel.pendingFileChooserCallback = callback
                val chooserIntent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                fileChooserLauncher.launch(chooserIntent)
                true
            } catch (_: Exception) {
                viewModel.pendingFileChooserCallback = null
                false
            }
        }

        viewModel.onEnterFullscreenAction = { view, callback ->
            enterVideoFullscreen(view, callback)
        }
        viewModel.onExitFullscreenAction = {
            exitVideoFullscreen()
        }

        setContent {
            BrowserScreen(
                viewModel = viewModel,
                isInPictureInPicture = isInPictureInPictureState,
                onVoiceSearch = { launchVoiceSearch() },
                onPickUserscriptFile = {
                    openUserscriptLauncher.launch(
                        arrayOf("application/javascript", "text/javascript", "text/plain", "*/*")
                    )
                },
                onPickXpiPackageFile = {
                    pickXpiPackageLauncher.launch(
                        arrayOf(
                            "application/x-xpinstall",
                            "application/zip",
                            "application/octet-stream",
                            "*/*"
                        )
                    )
                },
                onPickUnpackedExtensionDir = {
                    pickUnpackedExtensionLauncher.launch(null)
                },
                onSignInCredentialManager = {
                    viewModel.signInWithCredentialManager(this)
                },
                onSignInOAuthPkce = {
                    viewModel.launchOAuthPkce(this, authTabLauncher)
                },
                onOpenSiteGoogleSignInInCustomTab = { targetUrl ->
                    viewModel.launchSiteGoogleSignInInCustomTab(this, targetUrl)
                },
                onShareCurrentPage = {
                    viewModel.shareCurrentPage(this)
                },
                onMinimizeWindow = { moveTaskToBack(true) },
                onEnterPipMode = { enterPipWindow() },
                onSetImmersiveFullscreen = { enabled ->
                    isWindowFullscreen = enabled
                    applySystemBarsFullscreen(isWindowFullscreen || isVideoFullscreen)
                },
                onExitApp = {
                    viewModel.performClearOnExitIfEnabled()
                    finishAndRemoveTask()
                },
                onRequestExportZip = {
                    exportZipDocumentLauncher.launch(ProjectExportRepository.EXPORT_ZIP_FILE_NAME)
                },
                onShareExportZip = { file -> shareProjectZip(file) },
                onOpenCompiledApk = { file -> openApkFile(file) },
                onEffectiveThemeChanged = { dark -> applyEdgeToEdgeTheme(dark) }
            )
        }

        handleExternalIntent(intent)
    }

    override fun onDestroy() {
        if (isFinishing) {
            viewModel.performClearOnExitIfEnabled()
        }
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPictureInPictureState = isInPictureInPictureMode
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val dpWidth = newConfig.screenWidthDp
        if (dpWidth > 0) {
            viewModel.onSystemWindowMetricsChanged(dpWidth, isInPictureInPictureState)
        }
    }

    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        if (mode != null && viewModel.activeTab.value?.url != BrowserConstants.HOME_URL) {
            val engineName = viewModel.settings.value.searchEngine.displayName
            val label = getString(R.string.search_selected_text_action, engineName)
            val menu = mode.menu
            if (menu != null && menu.findItem(MENU_ID_SEARCH_WITH_ENGINE) == null) {
                menu.add(0, MENU_ID_SEARCH_WITH_ENGINE, 0, label)
                    .setOnMenuItemClickListener {
                        viewModel.searchCurrentWebViewSelection()
                        mode.finish()
                        true
                    }
            }
        }
    }

    override fun onPause() {
        viewModel.onActivityPaused()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            viewModel.onTrimMemory()
        }
    }

    private fun updateSecureWindowFlag(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun authenticateWithBiometrics(
        title: String,
        subtitle: String,
        onResult: (Boolean) -> Unit
    ) {
        val manager = BiometricManager.from(this)
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

        val canAuth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(authenticators)
        } else {
            @Suppress("DEPRECATION")
            manager.canAuthenticate()
        }

        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val hasDeviceSecurity = keyguard?.isDeviceSecure == true

        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS && !hasDeviceSecurity) {
            Toast.makeText(
                this,
                "Set a device screen lock or biometric in Android Settings to enforce App Lock.",
                Toast.LENGTH_SHORT
            ).show()
            onResult(true)
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                    onResult(false)
                }

                override fun onAuthenticationFailed() {
                    // System keeps prompt open for retry
                }
            }
        )

        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            infoBuilder.setAllowedAuthenticators(authenticators)
        } else {
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            prompt.authenticate(infoBuilder.build())
        }.onFailure {
            onResult(false)
        }
    }

    private fun applyEdgeToEdgeTheme(dark: Boolean) {
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(transparent)
            } else {
                SystemBarStyle.light(transparent, transparent)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(transparent)
            } else {
                SystemBarStyle.light(transparent, transparent)
            }
        )
    }

    @SuppressLint("NewApi")
    private fun enterPipWindow() {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (!supported) {
            Toast.makeText(this, getString(R.string.pip_not_supported), Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val playPausePending = PendingIntent.getBroadcast(
                this,
                101,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val expandPending = PendingIntent.getBroadcast(
                this,
                102,
                Intent(ACTION_PIP_EXPAND).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val actions = listOf(
                RemoteAction(
                    Icon.createWithResource(this, android.R.drawable.ic_media_play),
                    getString(R.string.pip_action_play_pause),
                    getString(R.string.pip_action_play_pause),
                    playPausePending
                ),
                RemoteAction(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_view),
                    getString(R.string.pip_action_expand),
                    getString(R.string.pip_action_expand),
                    expandPending
                )
            )

            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .setActions(actions)
                .build()
            if (!enterPictureInPictureMode(params)) {
                Toast.makeText(this, getString(R.string.pip_not_supported), Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.pip_not_supported), Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleExternalIntent(incoming: Intent?) {
        val uri = incoming?.data ?: return
        if (viewModel.googleAuthManager.isOAuthRedirectUri(uri)) {
            viewModel.handleOAuthRedirectUri(uri)
            return
        }
        val dataUrl = uri.toString()
        val scheme = uri.scheme?.lowercase().orEmpty()
        val isUserScriptContent = scheme == "content" && isUserScriptContentUri(uri)

        if (!SecurityUtils.validateIncomingExternalIntentUrl(dataUrl, isUserScriptContentUri = isUserScriptContent)) {
            Toast.makeText(this, "Blocked unsafe external URL", Toast.LENGTH_SHORT).show()
            return
        }

        when {
            dataUrl.endsWith(".user.js", ignoreCase = true) && scheme == "https" -> {
                viewModel.installUserscriptFromUrl(dataUrl)
            }
            dataUrl.endsWith(".xpi", ignoreCase = true) && scheme == "https" -> {
                viewModel.installXpiFromUrl(dataUrl)
            }
            scheme == "content" && isUserScriptContent -> {
                viewModel.installUserscriptFromUri(uri)
            }
            scheme == "http" || scheme == "https" -> {
                viewModel.openNewTab(url = dataUrl, isIncognito = false)
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun isUserScriptContentUri(uri: Uri): Boolean {
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        if (mime.contains("javascript") || mime == "text/plain") return true
        val displayName = resolveDisplayName(uri).orEmpty()
        return displayName.endsWith(".user.js", ignoreCase = true)
    }

    private fun launchVoiceSearch() {
        try {
            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
                )
                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    "Search with ${viewModel.settings.value.searchEngine.displayName}"
                )
            }
            voiceSearchLauncher.launch(speechIntent)
        } catch (_: Exception) {
        }
    }

    private fun shareProjectZip(file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, ProjectExportRepository.EXPORT_ZIP_FILE_NAME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Export AKASH Desktop Browser Project ZIP"))
        } catch (_: Exception) {
        }
    }

    private fun openApkFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            }
        } catch (_: Exception) {
        }
    }

    private fun enterVideoFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        exitVideoFullscreen()
        customVideoView = view
        customViewCallback = callback
        isVideoFullscreen = true
        val decor = window.decorView as FrameLayout
        decor.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        applySystemBarsFullscreen(true)
    }

    private fun exitVideoFullscreen() {
        customVideoView?.let { view ->
            val decor = window.decorView as? FrameLayout
            decor?.removeView(view)
        }
        customVideoView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        isVideoFullscreen = false
        applySystemBarsFullscreen(isWindowFullscreen)
    }

    private fun applySystemBarsFullscreen(fullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        private const val MENU_ID_SEARCH_WITH_ENGINE = 0x51A01
        private const val ACTION_PIP_PLAY_PAUSE = "com.akash.desktopbrowser.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_EXPAND = "com.akash.desktopbrowser.PIP_EXPAND"
    }
}
