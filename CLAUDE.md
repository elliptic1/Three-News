# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A Kotlin and Jetpack Compose Android app that shows the top three headlines from a chosen outlet's public RSS feed
in a full-screen 3-pane layout (portrait and landscape variants) and in a home-screen widget. Tapping a
story opens the original article in a browser. The widget opens the app. Package / applicationId **`com.tbse.threenews`**,
targetSdk/compileSdk 36, minSdk 23. Free, no ads, no accounts. Uses Google Analytics for Firebase.

## Build & test

Requires JDK 17–21 (use `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`; Gradle 8.14 does not run on JDK 25)
and Android SDK platform 36. AGP 8.13.1, Gradle 8.14.3 via the wrapper.

To enable Analytics locally, place the Three News Firebase configuration from `tbse-play-apps`
in `mobile/google-services.json` (gitignored). On the release machine the shared copy is at
`~/firebase-config/com.tbse.threenews/google-services.json`.

```sh
./gradlew test                      # JVM unit tests (RssFeedParserTest uses kxml2 as a real XmlPullParser)
./gradlew :mobile:assembleDebug     # debug APK
./gradlew :mobile:bundleRelease     # signed release AAB (R8 + resource shrinking)
python3 tools/make_graphics.py .    # regenerates launcher icons + play/ icon & feature graphic
```

Release signing reads `~/keys/threenews-upload.properties` (storeFile/storePassword/keyAlias/keyPassword).
The key is **never committed**; without that file the release build is unsigned. The old committed
`keystore.jks` was removed in 2026 and must be treated as compromised.

## Sources

The `NewsSource` enum in the `:mobile` domain package defines the source ID, attribution name, and
feed URL. The sources are BBC News, ABC News, Sky News, Ars Technica, and WIRED. Use plain-text
attribution for outlets.

## Architecture

- `data/` handles RSS parsing, per-source JSON caching, DataStore settings, and Firebase Analytics.
- `domain/` holds news sources, headline models, display defaults, and night-dimming logic.
- `ui/` holds the Compose screens and the ViewModel. The ambient screen uses Coil for photos.
- `widget/` renders the home-screen widget for the selected source.
- `worker/` refreshes the selected feed through WorkManager, with network constraints from DataStore.

Headlines appear in feed order. Foreground refresh runs while the activity is visible. Settings
changes are observed through DataStore, including the full-screen display, refresh interval, and
metered-network policy.

- `play/` holds the Play Store kit (listing text, form answers, graphics, privacy policy source). The
  privacy policy and contact page are served from the `gh-pages` branch at
  https://elliptic1.github.io/Three-News/.
