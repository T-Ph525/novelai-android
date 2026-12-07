# NovelAI Android

An unofficial Android client for [NovelAI](https://novelai.net/), based on the original [AmazingGabriel16/novelai](https://github.com/AmazingGabriel16/novelai) project.

## Using the app

- Requires Android 8.0 (API 26) or later, an up-to-date Android System WebView, and an internet connection.
- NovelAI fills the app window without a native toolbar. Sign in and use the website's own editor and controls.
- The app remembers WebView cookies and the last successfully loaded NovelAI page. The launcher shortcuts can resume that page or open the stories home. Use NovelAI's own saving features for your writing.
- Android Back moves through WebView history and asks before exiting at the start of the history. Supported external links that you tap open in another app.
- Use the system file picker for website uploads. DownloadManager handles direct HTTPS downloads and saves them to Downloads on Android 10 or later, or to the app's external files on Android 8 and 9. Browser-generated blob downloads and downloads requiring WebView cookies are unsupported.

## Troubleshooting

The WebView uses the website viewport and fits wider pages to the screen. Pinch to zoom is available without on-screen zoom buttons. On Android 14 and earlier, the WebView fills the available window and Android handles system bars and keyboard resizing. Android 15 and later use explicit window insets. Diagnostic logs record native WebView dimensions, window position, visible rectangle, density, and numeric CSS viewport dimensions, scale and scroll offsets.


If the authenticated page stays blank, use Android Back to reach the exit dialog and choose **Reload page**, or use the **Open NovelAI home** launcher shortcut. These actions preserve stored cookies and website data. Keep Android System WebView up to date.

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
