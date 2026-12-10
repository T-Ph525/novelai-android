# NovelAI Android

An unofficial Android client for [NovelAI](https://novelai.net/), based on the original [AmazingGabriel16/novelai](https://github.com/AmazingGabriel16/novelai) project.

## Using the app

- Requires Android 8.0 (API 26) or later, an up-to-date Android System WebView, and an internet connection.
- NovelAI fills the app window without a native toolbar. Sign in and use the website's own editor and controls.
- The app remembers WebView cookies and the last successfully loaded NovelAI page. The launcher shortcuts can resume that page or open the stories home. Use NovelAI's own saving features for your writing.
- Android Back moves through WebView history and opens a menu with reload, home, browser, and exit options at the start of the history. Supported external links that you tap open in another app.
- Use the system file picker for website uploads. DownloadManager handles direct HTTPS downloads and saves them to Downloads on Android 10 or later, or to the app's external files on Android 8 and 9. Browser-generated blob downloads and downloads requiring WebView cookies are unsupported.

## Regex find & replace

- Select text in the NovelAI editor, open Android's text selection menu (including its overflow), and choose **Regex find & replace** if available.
- Enter a regex and replacement (leave it empty to delete matches), choose optional case-insensitive, multiline or dot-all flags, and preview the replacement.
- Choose **Replace selected text** when the editor exposes an editable selection through Android's text processing API. Otherwise use **Copy result**, return to the editor and paste manually.
- The existing app menu (Android Back at the beginning of WebView history) also opens a standalone regex tool for pasted text.
- Uses Kotlin/Java regex syntax, including capture references such as `$1`. Processing is local; no story content is uploaded or logged. Input and output are limited to 100,000 characters. Complex expressions can exceed the preview time limit; use simpler expressions if that occurs.
- Direct replacement depends on the website editor and Android WebView exposing editable text processing; always review the result and preserve a backup of important writing.

## Troubleshooting

The WebView uses NovelAI’s mobile viewport and supports pinch to zoom.

If the library is blank after signing in, use the **Open NovelAI home** launcher shortcut or select **Reload page** from the app menu. These actions preserve cookies and website storage. Keep Android System WebView up to date. The app menu also lets you open the current page in your browser.

For a bug report, collect logcat entries tagged `NovelAIWebView`. The app records the renderer exit status, numeric network and HTTP errors, and JavaScript error categories. It does not record raw console messages, URLs, account credentials or story content.

## Building locally

Use JDK 17, Android SDK platform 35, and the checked-in Gradle wrapper. Open the project in Android Studio or run:

```sh
./gradlew :app:assembleDebug :app:assembleRelease \
  :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintDebug :app:lintRelease
```

Use `gradlew.bat` on Windows. A release build is unsigned by default. To sign locally, set `ANDROID_RELEASE_KEYSTORE_FILE`, `ANDROID_RELEASE_STORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS` and `ANDROID_RELEASE_KEY_PASSWORD` in your environment. Keep the keystore and passwords outside the repository.

## GitHub Actions

Open **Actions → Build and validate Android APKs → Run workflow**. Select the branch to validate. The workflow runs only on manual dispatch. It builds both variants, runs unit-test tasks and lint, and uploads the debug APK and lint reports. It does not create tags or publish releases.

For a distributable APK, use a trusted commit on `master` and select **Sign a release APK from master**. Configure these repository Actions secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_RELEASE_KEYSTORE_BASE64` | Base64-encoded release keystore |
| `ANDROID_RELEASE_STORE_PASSWORD` | Keystore password |
| `ANDROID_RELEASE_KEY_ALIAS` | Signing key alias |
| `ANDROID_RELEASE_KEY_PASSWORD` | Signing key password |

Set the Actions variable `ANDROID_RELEASE_CERT_SHA256` to the intended signing certificate's SHA-256 fingerprint. The signed APK is uploaded only if Android's APK signer verifies it and the fingerprint matches. Reuse the same release key and keep a secure backup for future upgrades.

## Upgrading from older releases

The published v2.0.1 and v2.0.1b APKs were signed with different Android debug certificates. A build signed with a new release key cannot upgrade those installs in place. Before uninstalling the old APK, export or sync any writing and settings held only on your device from inside NovelAI. Then install the new signed APK and sign in again. Uninstalling removes local WebView data. Future updates signed with the same release key can install over that version.
