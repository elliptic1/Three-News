# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A native Android app (Java) that shows the top three headlines from a chosen outlet's public RSS feed
in a full-screen 3-pane layout (portrait and landscape variants) and in a home-screen widget. Tapping a
story opens the original article in the browser. Package / applicationId **`com.tbse.threenews`**,
targetSdk/compileSdk 36, minSdk 23. Free, no ads, no accounts. Uses Google Analytics for Firebase.

## Build & test

Requires JDK 17–21 (use `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`; Gradle 8.14 does not run on JDK 25)
and Android SDK platform 36. AGP 8.13.1, Gradle 8.14.3 via the wrapper.

For builds, place the Three News Firebase configuration from `tbse-play-apps` in
`mobile/google-services.json` (gitignored). On the release machine the shared copy is at
`~/firebase-config/com.tbse.threenews/google-services.json`.

```sh
./gradlew test                      # JVM unit tests (RssParserTest uses kxml2 as a real XmlPullParser)
./gradlew :mobile:assembleDebug     # debug APK
./gradlew :mobile:bundleRelease     # signed release AAB (R8 + resource shrinking)
python3 tools/make_graphics.py .    # regenerates launcher icons + play/ icon & feature graphic
```

Release signing reads `~/keys/threenews-upload.properties` (storeFile/storePassword/keyAlias/keyPassword).
The key is **never committed**; without that file the release build is unsigned. The old committed
`keystore.jks` was removed in 2026 and must be treated as compromised.

## Sources

Three **index-aligned** arrays in `mysyncadapter/src/main/res/values/`: `newssources.xml` (slug, stored in
the `news_source` pref and `SOURCE` column), `newssourcesnames.xml` (plain-text attribution), `newsfeeds.xml`
(HTTPS feed URL). Keep them the same length/order. Only outlets whose feed terms permit (or do not restrict)
use in a third-party reader are listed: BBC News, ABC News, Sky News, Ars Technica, WIRED. NYT, NBC News and
The Guardian were removed (their terms limit feeds to personal, non-commercial use by individuals).
Never use outlet logos; attribution is plain text only.

## Architecture

- **`:mysyncadapter`** (`com.tbse.threenews.mysyncadapter`, library; name is historical) — data layer:
  `RssParser` (pure, unit-tested), `NewsRepository` (blocking HTTPS fetch → parse → replace rows; keeps
  old rows on any failure and records a `Status` in prefs), `Sources` (array lookups),
  `MyContentProvider` (unexported SQLite cache; `bulkInsert` on `CONTENT_URI` atomically replaces all rows).
- **`:mobile`** (`com.tbse.threenews`) — `MainNewsActivity` (3 `NewsStoryFragment` panes, edge-to-edge photos with headline overlays, status/empty
  state, settings overlay, About dialog with privacy/contact links), `MyAppWidget`, `NewsRefreshWorker`
  and `RefreshScheduler` (WorkManager: hourly periodic + unique one-off "refresh-now").

The original SyncAdapter / dummy account / repeating alarm were replaced by WorkManager in 2026.
Stories are shown in feed order (`_ID ASC`). The app reads data only through the ContentProvider.

### Things to watch

- `android.nonTransitiveRClass=false` is deliberate: `:mobile` uses library resources via its R class.
  Library pref-key strings are prefixed `pref_` so app strings can't silently override them.
- targetSdk 36: the news display hides the system bars and keeps the screen awake. Caption and menu
  insets keep controls clear of cutouts, and Settings restores the system bars. The display refreshes
  every five minutes while resumed. Back is handled by the fragment back stack.
- `play/` holds the Play Store kit (listing text, form answers, graphics, privacy policy source). The
  privacy policy and contact page are served from the `gh-pages` branch at
  https://elliptic1.github.io/Three-News/.
