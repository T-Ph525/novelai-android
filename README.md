# NovelAI Android

An unofficial Android client for [NovelAI](https://novelai.net/), based on the original [AmazingGabriel16/novelai](https://github.com/AmazingGabriel16/novelai) project.

## Using the app

- Requires Android 8.0 (API 26) or later, an up-to-date Android System WebView, and an internet connection.
- NovelAI fills the app window without a native toolbar. Sign in and use the website's own editor and controls.
- The app remembers WebView cookies and the last successfully loaded NovelAI page. The launcher shortcuts can resume that page or open the stories home. Use NovelAI's own saving features for your writing.
- Android Back moves through WebView history and asks before exiting at the start of the history. Supported external links that you tap open in another app.
- Use the system file picker for website uploads. DownloadManager handles direct HTTPS downloads and saves them to Downloads on Android 10 or later, or to the app's external files on Android 8 and 9. Browser-generated blob downloads and downloads requiring WebView cookies are unsupported.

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

### If the screen is blank after sign-in

Long-press the app icon and choose **Sign-in help**. If a redirect outside NovelAI
is blocked, the app also opens that help automatically. **Open in browser** opens
the official NovelAI site; the browser and app have separate sign-in sessions.

If you'd rather retry in the app, **Allow cookies and retry** temporarily permits
third-party cookies in its WebView for up to five minutes, or until the app
screen closes. This is optional and does not clear app data. You can turn it off
sooner from Sign-in help when the dialog is available in that app instance.

To check the fix on an affected phone, use the same account and network to try
sign-in in Chrome, then in the app with default settings, then with the temporary
cookie retry. Note the Android and Android System WebView versions and which
step works. Do not include credentials, full redirect URLs or story content.
