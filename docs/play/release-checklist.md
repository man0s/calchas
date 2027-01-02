# Google Play release checklist

Everything below is done in Play Console by the developer account owner; nothing here is automated.

## Build

- [ ] Create the upload key once and keep it outside the repository (`keytool -genkeypair -v -keystore release.jks -alias calchas -keyalg RSA -keysize 4096 -validity 10000`); fill `keystore.properties`.
- [ ] Enrol in Play App Signing (Google keeps the app signing key).
- [ ] Push to `master`. A `fix:` or `feat:` commit raises `versionName` and `versionCode` and makes the release.
- [ ] `./gradlew :app:generatePlayReleaseBaselineProfile` (refresh the profile) before that push.
- [ ] Download the `play-bundle` artifact of the Release workflow run and upload its `.aab` to the internal testing track first.

## Policy declarations

Ready texts for every form, and the script of the video, are in [declarations.md](declarations.md).

- [ ] **Permissions declaration (Call log):** core functionality "Default Phone handler". Only the default Phone handler may read the call log ([Play policy: SMS and Call Log permissions](https://support.google.com/googleplay/android-developer/answer/10208820)). Explain that Calchas is a full dialer (in-call UI, incoming call screen) and that the call log powers recents and suggestions. Include a short video of setting Calchas as the default Phone app and placing a call.
- [ ] **Contacts:** `READ_CONTACTS` needs its own declaration once the app targets API 37 ([policy](https://support.google.com/googleplay/android-developer/answer/16935362), mandatory from 27 January 2027). Reason: a Phone app shows the whole contact list and names callers, which the Contact Picker cannot do. At targetSdk 36 it is not yet in scope.
- [ ] **No SMS permission** in the Play build: confirm the merged manifest of `playRelease` has no `READ_SMS` (`app/build/intermediates/merged_manifests/playRelease/…`).
- [ ] **Full-screen intent:** declare use for incoming calls (calling apps are an allowed use).
- [ ] **Notification listener:** described in the store listing and the in-app prominent disclosure; optional and off by default.
- [ ] **No physical activity permission** in the Play build: the same manifest has no `ACTIVITY_RECOGNITION`. Health apps form: no health features.
- [ ] **Target API:** targetSdk 36 meets the requirement for new apps and updates from 31 Aug 2026 ([target API requirements](https://developer.android.com/google/play/requirements/target-sdk)).

## Data safety form

- Data collected: **none**. Data shared: **none**. The app has no Internet permission, and data processed only on the device is not "collected" under Play's definitions.
- Encryption in transit: not applicable (no transmission).
- Data deletion: users can delete all app data in Settings › Your data, or by uninstalling.

## Store listing

- [x] Texts, icon, feature graphic and phone screenshots in English and Greek: `fastlane/metadata/android/`. The other 24 languages show the English listing until they are translated and reviewed.
- [x] Privacy policy, with the developer contact: `https://man0s.github.io/calchas/privacy-policy.html`.
- [ ] Category: Communication. Content rating questionnaire. Target audience 13+.

## Before production

- [ ] Native-speaker review of all 25 translations (strings, plurals, privacy text).
- [ ] Test on Android 10, 13, 14, 16 and a foldable or tablet: default Phone role, incoming call on a locked screen, Bluetooth headset, widget, tile, shortcuts.
- [ ] Closed testing with at least 12 testers for 14 days if the developer account is a personal account created after 13 November 2023 ([Play testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465)).
