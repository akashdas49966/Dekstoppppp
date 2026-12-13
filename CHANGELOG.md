# Changelog — Akash Desktop Browser

## v1.1.1 (WebView Renderer Stability & Compatibility)
- Added `WebViewClient.onRenderProcessGone` handling across main and popup-helper WebViews so renderer crashes or GPU/rendernode failures safely clean up dead WebViews without terminating the app, guard against crash loops, defer background recovery until foreground resume, and offer per-tab recovery actions (`Reload Page`, `Use Compatibility Rendering`, `Back to Homepage`).
- Attached `WebViewRenderProcessClient` (`WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE`) to detect frozen/unresponsive pages and display a dismissible Material 3 warning banner (`Wait`, `Reload Page`, `Use Compatibility Rendering`).
- Added persistent `WebView Compatibility Rendering` (`View.LAYER_TYPE_SOFTWARE`) in `BrowserSettings` / `BrowserSettingsDataStore` under `Settings -> Engine`.
- Cached `WebSettings.getDefaultUserAgent` per session and added non-blocking asynchronous WebView startup warm-up.

## v1.1.0 (Phases 1–6 Upgrade)

### Phase 1 — Search Engine Settings & Suggestions
- Added `SearchEngineRepository` and expanded `SearchEngine` enum (`Google`, `DuckDuckGo`, `Bing`, `Brave Search`, `Yahoo`, `Ecosia`, `Startpage`, `Qwant`, `Yandex`, `Wikipedia`, plus `Custom` `%s` URL template with live validation).
- Persisted selected search engine and custom URL template in `BrowserSettingsDataStore` as reactive `Flow`s.
- Integrated selected search engine across address bar navigation, voice search, `DesktopHomepage` search box, and long-press WebView `"Search with <engine>"` action mode.
- Added debounced (250 ms), cancellable search suggestions via OkHttp in `AddressBar`, disabled automatically in Incognito tabs.
- Added unified `Search` section in Settings with radio options, custom template validator, and live final URL preview.

### Phase 2 — Built-in Ad & Tracker Blocker
- Added `AdBlockRuleEngine` and `AdBlockManager` with `BrowserWebView.shouldInterceptRequest` interception returning HTTP 204 empty responses while protecting main-frame documents (unless explicitly on a user blocklist).
- Supported EasyList, EasyPrivacy, uBlock filters, AdGuard Base, and Peter Lowe's host list syntax: `||domain^`, `|https://...`, `/regex/`, `*`, `^`, `$third-party`, `$script`, `$image`, `$stylesheet`, `$xmlhttprequest`, `$subdocument`, `$domain=`, `$important`, and `@@` exceptions.
- Added cosmetic element hiding (`##selector`, `domain##selector`, `#@#` exceptions) injected at document start (`WebViewCompat.addDocumentStartJavaScript` with `onPageStarted` fallback).
- Added background compilation, disk serialization cache, lazy startup loading, and 7-day WorkManager periodic updates (`AdBlockFilterUpdateWorker`, Wi-Fi preferred + exponential backoff) alongside an `"Update now"` trigger and last-updated timestamp.
- Added Room v2 `site_controls` table for per-site allowlists, toolbar Shield badge counter, `SiteControlsBottomSheet` listing blocked domains, popup/forced-redirect protection, and custom filter list URLs / custom rules.
- Incognito sessions block ads using cached rules and keep per-tab stats in memory only.

### Phase 3 — Extensions & Userscripts
- **3A (Userscripts):** Added `UserscriptMetadataParser`, `ExtensionManager`, Room `userscripts` table, and `ExtensionsAndAddonsScreen` (`Userscripts (.user.js)` tab) supporting `.user.js` auto-detection, local file import via `OpenDocument`, paste-to-install, inline editing, update checks, and `@grant` permission confirmation.
- Implemented Tampermonkey-compatible sandboxed injection and nonce-guarded `GM_*` JS bridge (`GM_addStyle`, `GM_getValue`, `GM_setValue`, `GM_deleteValue`, `GM_listValues`, `GM_xmlhttpRequest` via OkHttp, `GM_openInTab`, `GM_setClipboard`, `GM_notification`, `GM_info`, `unsafeWindow`).
- **3B (Firefox Add-ons & Engine Abstraction):** Added `BrowserEngine` interface, `WebViewBrowserEngine`, and a clearly marked compiling `GeckoViewEngine` stub with TODOs for bundling `org.mozilla.geckoview` when needed.
- Added live `addons.mozilla.org` (AMO) search + curated Firefox add-ons catalog + permission prompt + Room `installed_addons` persistence, alongside an explicit Chrome Web Store unsupported notice.

### Phase 4 & 5 — Unified Settings, Polish & Verification
- Replaced `BrowserSettingsDialog` with full-screen Material 3 `BrowserSettingsScreen` organized into `Search`, `Privacy and Ad blocking`, `Extensions`, `Engine`, `Appearance`, and `About`.
- Added/migrated all core UI strings to `res/values/strings.xml`, updated `AndroidManifest.xml`, `proguard-rules.pro`, and Gradle dependencies (`WorkManager`, `Material3 WindowSizeClass`, `OkHttp`).
- Added unit tests covering `AdBlockRuleEngine`, `UserscriptMetadataParser`, `SearchEngineRepository`, `WindowControlsStateHelper`, and Robolectric archive integrity.

### Phase 6 — Dark Mode & Desktop Window Controls
- **6A:** Added instant `System default`, `Light`, and `Dark` theme switching plus optional `AMOLED Black (#000000)` surface mode, scheduled Dark Mode hours, `WebSettingsCompat.setAlgorithmicDarkeningAllowed` / `FORCE_DARK` fallback (`Auto`, `On`, `Off`), per-site `Dark here` / `Light here` overrides, media-protection CSS (`img, video, picture, canvas { filter: none !important; }`), and reactive `enableEdgeToEdge` system bar styles.
- **6B & 6C:** Replaced placeholder top-bar buttons with `[Theme Cycle] [Minimize] [Small window (PiP)] [Big/Restore] [Full screen] [Close]`, tooltips, `>=40dp` hit targets, and `< 480dp` overflow menu collapse.
- Wired real Android `moveTaskToBack`, 16:9 Picture-in-Picture (`PictureInPictureParams` + `RemoteAction` Play/Pause & Expand, or toast fallback on unsupported devices), immersive `WindowInsetsControllerCompat` fullscreen with 3s auto-hiding `"Exit full screen"` pill + Back handling, Close confirmation dialog, adaptive `BoxWithConstraints` compact chrome, and hardware keyboard shortcuts (`F11`, `Ctrl+T/W/Shift+N/L/D/Shift+D`, `Alt+Left/Right`).

### Honest Platform Notes & Limitations
- Chrome Web Store `.crx` extensions are not supported on Android WebView; users should install Tampermonkey `.user.js` scripts or Firefox add-ons.
- Full `.xpi` Firefox WebExtension execution requires bundling the external Mozilla GeckoView AAR in `GeckoViewEngine.kt` (currently a compiling adapter stub with explicit `TODO`s); `System WebView` remains the active default runtime.
