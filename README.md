# Three-News

A Kotlin and Jetpack Compose Android news-display app. It shows the top three headlines from a
chosen source, both in-app (a full-screen 3-pane layout) and via a home-screen
widget. Headlines come from the news outlets' own public RSS feeds (BBC News, ABC News,
Sky News, Ars Technica, WIRED). The display stays awake and shows three full-bleed
photos with headlines and outlet names. Tap a story to open the article or open
News options to change outlets. Headlines refresh every five minutes while the
app is open by default. WorkManager refreshes the selected feed in the background. The widget opens Three News.

Three News is not affiliated with any news organization.

## Build

Requires JDK 17–21 and Android SDK platform 36. Place the Three News Firebase
configuration at `mobile/google-services.json` to enable Analytics locally. CI
installs this file from its Firebase secret.

```sh
./gradlew test
./gradlew assembleDebug
./gradlew :mobile:bundleRelease
```

Release signing reads `~/keys/threenews-upload.properties`; the upload key is
never committed. See `CLAUDE.md` for architecture notes and `play/` for the
Play Store kit. Privacy policy: https://elliptic1.github.io/Three-News/privacy-policy.html


## Play releases

The Android Play publish workflow runs tests and uploads a fresh signed bundle
on pushes to `develop` (internal testing) and `main` (production). Set the
release name in `mobile/build.gradle.kts` and update the text in
`play/release-notes/whatsnew-en-US` before shipping a new version. CI derives
the version code from the run number shared by both tracks.

Configure these GitHub Actions secrets using the Three News upload key and
Firebase config, plus a Google Play service account with release access for
`com.tbse.threenews`.

| Secret | Source |
| --- | --- |
| `THREENEWS_KEYSTORE_B64` | Base64-encoded Three News upload keystore |
| `THREENEWS_STORE_PASSWORD` | Upload signing property `storePassword` |
| `THREENEWS_KEY_ALIAS` | Upload signing property `keyAlias` |
| `THREENEWS_KEY_PASSWORD` | Upload signing property `keyPassword` |
| `THREENEWS_FIREBASE_CONFIG_JSON` | Three News `google-services.json` |
| `PLAY_SERVICE_ACCOUNT_JSON` | Google Play service account key JSON |
| `NTFY_TOPIC` (optional) | Three News notification topic on `ntfy.mininews.app` |
