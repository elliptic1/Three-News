# Three News release

Use Xcode 26.2 or newer. The committed project can be built directly. Run `xcodegen generate --spec ios/project.yml` after changing the source file list or target settings.

## App Store Connect setup

1. Open [Apps](https://appstoreconnect.apple.com/apps). Choose **+ → New App**. Select **iOS**, enter **Three News** as the name, choose **English (U.S.)**, select **com.tbse.threenews**, and enter **three-news-ios** as the SKU. Use full access unless this app should be restricted to specific team members. Click **Create**.
2. Publish the updated privacy policy from `play/privacy-policy.html` at the URL in the listing. This repository serves the live page from `gh-pages`. In the app record, open **App Privacy → Get Started**, select **Yes, we collect data from this app**, and publish the data types in [metadata.md](metadata.md). Mark each type **Analytics**, **Not Linked to You**, and **Not Used for Tracking**. Apple’s public API supports the policy URL and has no endpoint for publishing the privacy questionnaire.
3. Set `ASC_KEY_ID` and `ASC_ISSUER_ID` for a team API key. Put its `AuthKey_<key-id>.p8` in `~/.appstoreconnect/private_keys/` or the directory specified by `API_PRIVATE_KEYS_DIR`. Set `ASC_REVIEW_PHONE` to the App Review contact’s phone if the new record does not have one.

Run from the repository root:

```sh
ios/appstore/publish_asc.py
```

The script uses `uv`, uploads `ios/build/export/ThreeNews.ipa`, waits for Apple to process it, assigns it to internal TestFlight groups, sets up the App Store version, uploads its screenshots, and submits it for review. Use `--prepare-only` to upload and complete the listing without submitting, or `--internal-tester EMAIL` to add an eligible existing tester. Use `--verify-local` to check the IPA and listing files without contacting Apple. Apple may ask for account-specific agreements, contact details, or regional declarations in App Store Connect. The submission uses manual release after review and configures all available territories for a new availability record.

## Configure Firebase for a build

The iOS Firebase app is `1:599790673078:ios:cf0923c7b8750373e4da17` in project `tbse-play-apps`. Download and copy the app configuration before archiving:

```sh
firebase_config_dir="$HOME/firebase-config/com.tbse.threenews"
mkdir -p "$firebase_config_dir"
firebase apps:sdkconfig ios 1:599790673078:ios:cf0923c7b8750373e4da17 \
  --project tbse-play-apps --out "$firebase_config_dir/GoogleService-Info.plist"
cp "$firebase_config_dir/GoogleService-Info.plist" ios/ThreeNews/GoogleService-Info.plist
```

The Xcode build copies the file into the app if present. Clean checkouts can build, run, and test with analytics disabled. Use `-FIRDebugEnabled` as a launch argument to inspect analytics in Xcode logs and Firebase DebugView.

## Rebuild the signed IPA

```sh
asc_keys_dir="${API_PRIVATE_KEYS_DIR:-$HOME/.appstoreconnect/private_keys}"
xcodebuild -project ios/ThreeNews.xcodeproj -scheme ThreeNews -configuration Release \
  -destination 'generic/platform=iOS' -archivePath ios/build/ThreeNews-1.0.xcarchive \
  -allowProvisioningUpdates -authenticationKeyPath "$asc_keys_dir/AuthKey_$ASC_KEY_ID.p8" \
  -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID" archive

xcodebuild -exportArchive -archivePath ios/build/ThreeNews-1.0.xcarchive \
  -exportOptionsPlist ios/appstore/ExportOptions.plist -exportPath ios/build/export \
  -allowProvisioningUpdates -authenticationKeyPath "$asc_keys_dir/AuthKey_$ASC_KEY_ID.p8" \
  -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID"
```
