# Play Console answers: Three News (copy/paste, in the order Play Console asks)

Package: **com.tbse.threenews** · versionCode **1** · versionName **1.0**
Developer contact email: **elliptic1@gmail.com**

---

## 1. Create app
- **App name:** Three News
- **Default language:** English (United States) – en-US
- **App or game:** App
- **Free or paid:** Free
- **Declarations:** tick Developer Program Policies, Play App Signing terms, and US export laws.

## 2. Set up your app → App content

### Privacy policy
- **Privacy policy URL:** https://elliptic1.github.io/Three-News/privacy-policy.html

### App access
- **All functionality is available without special access** (no login, no account).

### Ads
- **Does your app contain ads?** No, my app does not contain ads.

### Content rating (IARC questionnaire)
- **Email:** elliptic1@gmail.com
- **Category:** Reference, News, or Educational
- Violence: **No** · Sexuality: **No** · Language: **No** · Controlled substance: **No** · Crude humor: **No** · Gambling / simulated gambling: **No**
- If asked whether the app shows **news / real-world events that may include violence or mature themes** (headlines and photos from outlets' feeds): **Yes** – answer this honestly. Headlines and photos come unedited from the outlets' feeds.
- Does the app let users interact or exchange content with each other? **No**
- Does the app share the user's current physical location with other users? **No**
- Does the app allow users to purchase digital goods? **No**
- Does the app contain unrestricted internet access / a web browser? **No**. Articles open in the user's own browser app, not inside Three News.
- Is the app a web browser or search engine? **No**
- **Expected rating:** Everyone or Teen / PEGI 3–12. News content can raise the rating, and that is acceptable.

### Target audience and content
- **Target age groups:** **18 and over**. Optionally also 16–17. Do **not** pick any group under 13.
- **Could the app unintentionally appeal to children?** No
- **Store listing appeals to children?** No

### News apps (News declaration)
- **Is your app a news app?** **Yes**. It is a news aggregator / headline reader.
- **Publisher / app type:** Aggregator. It shows headlines from third-party publishers' public RSS feeds and creates no original news content.
- **Content sources:** BBC News, ABC News, Sky News, Ars Technica, WIRED. Each story shows the outlet's name and publish time, and links to the original article on the publisher's site.
- **Contact / website URL (also reachable in-app via menu → About → Contact):** https://elliptic1.github.io/Three-News/
- **Contact email:** elliptic1@gmail.com
- **Monetization:** None (no ads, no subscriptions, no affiliate links)

### COVID-19 contact tracing and status apps
- **My app is not a publicly available COVID-19 contact tracing or status app.**

### Data safety
- **Does your app collect or share any of the required user data types?** **No**
- **Is all of the user data collected by your app encrypted in transit?** (only asked if Yes above) – N/A. All feeds are fetched over HTTPS anyway.
- **Do you provide a way for users to request that their data is deleted?** N/A (nothing is collected; uninstalling removes local data)
- Explanation, if a free-text box appears: "Three News has no accounts, ads, analytics or SDKs that collect data. It downloads public RSS feeds and images directly from the chosen news outlet over HTTPS and stores headlines and settings only on the device. No data is sent to the developer or to anyone else."

### Government apps
- **Is your app developed by or on behalf of a government?** No

### Financial features
- **My app doesn't provide any financial features.**

### Health
- **My app does not have any health features.**

### Advertising ID
- **Does your app use advertising ID?** No (the app has no ads or analytics, and AD_ID is not in the manifest).

### Permissions declared in the manifest (for reference, no declaration form needed)
- `INTERNET` – download RSS feeds and images
- `ACCESS_NETWORK_STATE` – check whether online, and whether on Wi-Fi for the optional Wi-Fi-only mode
- Plus the WorkManager library's standard `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED` entries, used only to keep the hourly background refresh scheduled. There is no foreground service and no location, camera, contacts, storage or exact-alarm permission.

## 3. Store settings
- **App category:** News & Magazines
- **Tags (optional):** News, Headlines
- **Email address:** elliptic1@gmail.com
- **Phone / website:** leave phone blank. Website: https://elliptic1.github.io/Three-News/

## 4. Main store listing
- **App name:** Three News
- **Short description:** The top three headlines from the outlet you pick, plus a home-screen widget.
- **Full description:** copy from `store-listing.md` → "Full description"
- **App icon:** icon-512.png
- **Feature graphic:** feature-graphic-1024x500.png
- **Phone screenshots:** phone-1 … phone-4 (1080×1920 each)
- **AI-generated images?** None. The icon and feature graphic were drawn in code with Python/Pillow (simple shapes and DejaVu Sans text; script at `tools/make_graphics.py` in the repo). Screenshots are real captures from the app on an Android emulator. No outlet logos or trademarks appear in any graphic. Outlet names appear only as plain text inside the app screenshots.

## 5. Pricing and distribution
- **Price:** Free
- **In-app purchases:** None
- **Countries:** all available (or start with United States / United Kingdom)

## 6. Release (Production, or Internal testing first)
- **Upload:** com.tbse.threenews-1.0.aab (versionCode 1, versionName 1.0, targetSdk 36, minSdk 23)
- **Play App Signing:** accept the default (Google manages the app signing key; ours is the upload key)
- **Release name:** 1.0
- **Release notes (en-US):**
  First release: the top three headlines from BBC News, ABC News, Sky News, Ars Technica or WIRED, with a home-screen widget. Tap a story to read it on the publisher's site.

## Upload key (back this up!)
`~/keys/threenews-upload.jks` + `~/keys/threenews-upload.properties` (the passwords are inside the properties file), on Todd's Linux machine.
Upload certificate SHA-256: 99:4D:82:13:86:B3:08:7C:1F:56:30:69:8D:0D:C2:3A:40:BD:C7:29:8D:31:1C:16:72:6D:5E:D1:E3:75:0D:74
If lost, Google can reset the upload key, but back it up anyway.
