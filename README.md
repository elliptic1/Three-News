# Three-News

A native Android news-display app. It shows the top three headlines from a
chosen source, both in-app (a full-screen 3-pane layout) and via a home-screen
widget. Headlines come from the news outlets' own public RSS feeds (BBC News, ABC News,
Sky News, Ars Technica, WIRED) — free, no API key required. Each story shows its
image, the outlet's name and publish time, and opens the original article in the
browser. News is refreshed in the background with WorkManager and cached in a
`ContentProvider`.

Three News is not affiliated with any news organization.

## Build

Requires JDK 17–21 and the Android SDK platform 36.

```sh
./gradlew test
./gradlew :mobile:bundleRelease
```

Release signing reads `~/keys/threenews-upload.properties`; the upload key is
never committed. See `CLAUDE.md` for architecture notes and `play/` for the
Play Store kit. Privacy policy: https://elliptic1.github.io/Three-News/privacy-policy.html
