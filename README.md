# Akash Desktop Browser

Native Android desktop-style web browser built with **Kotlin**, **Jetpack Compose (Material 3)**, **Android WebView**, **Room**, **DataStore**, **WorkManager**, and **OkHttp**.

---

## Key Features
- **Desktop Workspace & Multi-Tab Browsing**: Tab strip with favicons, tab search, zoom controls (`50%–200%`), desktop/mobile User-Agent toggle, bookmarks manager, bookmark bar, browsing history, downloads manager, voice search, file chooser, and fullscreen HTML5 video.
- **Incognito Isolation**: Dedicated ephemeral WebView profiles, third-party cookies disabled, no history/suggestion persistence, and in-memory-only ad-blocker counters.
- **Configurable Search Engines**: 10 built-in engines (`Google`, `DuckDuckGo`, `Bing`, `Brave Search`, `Yahoo`, `Ecosia`, `Startpage`, `Qwant`, `Yandex`, `Wikipedia`) + validated `Custom` `%s` templates and live debounced search suggestions.
- **Built-in Ad & Tracker Blocker**: Request-level network blocking (HTTP 204), cosmetic element hiding (`##` / `#@#`), pop-up & cross-origin redirect blocker, per-site allowlist & blocked domain inspector, and 7-day background updates.
- **Tampermonkey-Compatible Userscripts & Firefox Add-on Catalog**: Run `.user.js` scripts on Android WebView (`GM_*` APIs) and browse/manage Mozilla Add-ons (`addons.mozilla.org`), with `BrowserEngine` abstraction for future GeckoView WebExtensions bundling.
- **AMOLED Dark Mode & Desktop Window Controls**: Instant Light / Dark / System / AMOLED `#000000` theme cycling, webpage darkening with per-site overrides, Android Picture-in-Picture (`16:9` small floating window), immersive Full Screen, adaptive compact/expanded layout, and physical keyboard shortcuts.
- **Built-in APK Build & Project ZIP Export Studio**: Inspect, validate, and export the entire Android Studio project cleanly as `AKASH_Desktop_Browser_Project.zip`.

---

## How to Install & Manage Userscripts
1. Open the toolbar **Extensions** icon (puzzle piece) or **Menu -> Extensions & Add-ons**.
2. Choose one of three ways to add a `.user.js` script:
   - **Tap any `.user.js` link while browsing** — Akash Desktop Browser automatically intercepts `.user.js` URLs and opens the permission consent review dialog.
   - **Install from URL** — Paste an `https://.../script.user.js` link to fetch and inspect headers.
   - **Local `.user.js` File** — Pick a `.user.js` file from device storage without needing broad storage permissions.
   - **Paste Script** — Write or paste custom `==UserScript==` code directly.
3. Review the `@match` URLs and `@grant` permissions (`GM_addStyle`, `GM_getValue`, `GM_setValue`, `GM_xmlhttpRequest`, `GM_openInTab`, `GM_setClipboard`, `GM_notification`, `unsafeWindow`), then tap **Grant & Install**.
4. Toggle scripts on/off, edit source code inline, or tap **Check Updates** inside the Userscripts tab.

> **Note:** Chrome Web Store extensions are not supported on Android. Use the Firefox add-on version or a `.user.js` userscript instead.

---

## How to Add & Update Ad-Blocker Filter Lists
1. Open **Browser Settings -> Privacy and Ad blocking**.
2. Built-in support covers **EasyList**, **EasyPrivacy**, **uBlock filters**, **AdGuard Base**, and **Peter Lowe's host list**, synced automatically every **7 days** via `WorkManager` (Wi-Fi preferred).
3. Tap **Update now** at any time to download and compile the latest rules on a background dispatcher.
4. To add extra filter subscriptions, enter one `https://` URL per line under **Custom Filter List URLs** and tap **Update now**.
5. To add custom domain blocks or cosmetic CSS rules (e.g., `||ads.example.com^` or `##.banner-ad`), enter them under **Custom Ad-Block Rules** and tap **Apply Custom Rules**.
6. To pause ad blocking or view blocked domains for the current website, tap the **Shield** icon in the toolbar (`Site Shield & Controls`).

---

## How to Change the Default Search Engine
1. Open **Browser Settings -> Search**.
2. Select any built-in search engine (`Google` is default, plus `DuckDuckGo`, `Bing`, `Brave Search`, `Yahoo`, `Ecosia`, `Startpage`, `Qwant`, `Yandex`, or `Wikipedia`).
3. Or choose **Custom** and enter a URL template containing `%s` (for example `https://search.example.com/?q=%s`), verify the error-free validation and **Final URL preview**, and tap **Save**.
4. Your selection immediately updates the address bar, live search suggestions, homepage search box, voice search, and long-press **"Search with `<Engine>`"** text selection action.

---

## Desktop Window Controls & Keyboard Shortcuts
- **Top Bar Controls**: `[Theme Cycle] [Minimize] [Small window (PiP)] [Big/Restore] [Full screen] [Close]` (collapses cleanly into an overflow menu on narrow screens `< 480dp`).
- **Keyboard Shortcuts**:
  - `F11`: Toggle Full Screen
  - `Ctrl + T`: New Tab
  - `Ctrl + W`: Close Current Tab
  - `Ctrl + Shift + N`: New Incognito Tab
  - `Ctrl + L`: Focus Address Bar
  - `Ctrl + D`: Bookmark / Unbookmark Current Page
  - `Ctrl + Shift + D`: Open Bookmarks Manager
  - `Alt + Left / Right`: Back / Forward

---

## Building the APK
- **Local Gradle Build**:
  ```bash
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
  ```
- **GitHub Actions CI**: Workflow configured at `.github/workflows/android-build.yml` to build Debug and Release APKs and upload downloadable artifacts.
