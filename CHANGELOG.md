# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [3.2.8] — 2027-01-02

### Fixed

- Remove the physical activity permission from the Google Play version.

## [3.2.7] — 2026-12-31

### Added

- With two SIMs, the call screen and the notification show which one a call is on.

### Fixed

- The screen no longer goes dark near the hand after a call that ended while another app was open.
- People allowed through Do Not Disturb light up the screen when they call.
- Two SIMs of the same carrier can be told apart, by their number or position.
- The list of audio outputs does not come back by itself when a headset reconnects.

## [3.2.6] — 2026-12-31

### Fixed

- Turning a large phone keeps the number on the keypad, typed or tapped in another app.

## [3.2.5] — 2026-12-31

### Fixed

- The keypad has its call button again with the phone on its side, also on large phones and during a call.
- A phone number tapped in another app is shown on the keypad also when Android had closed Calchas in the background.
- The keypad is empty after a call, so that the next number is not added to the last one.
- No second notification stays behind when the app is stopped during a call.
- The letters on the keys and the names of the tabs fit at the largest text size.

## [3.2.4] — 2026-12-30

### Added

- A bar that leads back to the call screen while a call is on.
- Choice of where the sound goes when a Bluetooth headset is connected: headset, phone or loudspeaker.
- How long each call lasted, in the history of a person.
- Paste a number on the keypad, and hold the delete key to clear it.

### Fixed

- Finishing the setup opens the Android settings when a permission was refused for good.

## [3.2.3] — 2026-12-30

### Added

- Decline a call with a message, from the list of quick replies set in Android.
- Hold 1 on the keypad to call the voicemail.

### Changed

- The privacy policy says how long the log of conversations is kept.

### Fixed

- With the phone on its side, the button to hang up and the call button of the keypad were cut off.
- Calls from hidden numbers, and calls with short numbers such as 112, were missing from the recents.
- Someone opened from a shortcut or the widget no longer opens again on the way back from Settings.
- The suggestions stay complete after a number is saved as a contact or its calls are deleted.
- Long numbers shrink on the keypad instead of losing their last digits.
- Android's missed call notification opens the recents, and goes away once they have been seen.

## [3.2.2] — 2026-12-30

### Changed

- The privacy text in the app also covers the blocked numbers, the messenger accounts of contacts and how long events are kept, as the website does.

### Fixed

- An incoming call on a locked phone opens the call screen also when Android does not allow Calchas full-screen notifications, or when the notifications for incoming calls are turned down.
- Messenger and SMS conversations started in Calchas are deleted after 60 days also when messenger notifications are off.

## [3.2.1] — 2026-12-27

### Changed

- The privacy policy, in the app and on the website, gives an email address for questions: e.katefidis@outlook.com.

## [3.2.0] — 2026-12-27

### Added

- When to call: a person's page says when they usually pick up, if your past calls to them show a clear difference.
- Six more languages: Romanian, Bulgarian, Albanian, Serbian (Cyrillic and Latin), Czech and Swedish; 26 in total.
- Licences of the libraries, in Settings under About.

### Changed

- Contact photos are kept in memory while you scroll (at most 8 MB, released in the background), so they do not load again.
- The names of ended calls and the remembered phone numbers can no longer pile up in memory.
- The frequency–recency method is credited to its authors, Plessas, Stefanis, Komninos and Garofalakis (2013), in the app and the documentation, with a list of sources.

## [3.1.0] — 2026-12-26

### Added

- Conference calls: add a call, switch between two calls, merge them, and let single people go.
- Blocking of a person's numbers, with the phone's own list. Blocked people are not suggested.
- Contacts with several numbers: all are shown and can be picked. A messenger is opened with the number that has an account on it, and calls use the number of the last call.
- Choice of SIM during a call, on phones set to ask every time.

### Fixed

- Short numbers and codes, such as 112 or `*123#`, could not be dialled from the keypad.
- With notifications turned off, an incoming call rang without a screen to answer it.
- Answering from the notification did not open the call screen on Android 12 and later.
- Contacts without history offered only a call; SMS and messengers are now there too.
- Turning the loudspeaker off sent the sound to the earpiece instead of the Bluetooth headset.
- A phone link was ignored while Calchas was already open.
- Contacts saved without a country code were read as numbers of the country the phone was in, not of the SIM.
- Calling without the permission to call closed the app.
- Activity recognition, when turned on, stopped after a restart of the phone.
- Suggestions showed and called the oldest number used with a person instead of the newest.

### Changed

- Screens slide in and out; going back follows the gesture.
- A person opens faster, without reading the whole history again.
- Suggestions and recents load faster with many contacts and calls: the system is no longer asked about every number.

## [3.0.0] — 2026-12-26

A rewrite of the app for current Android and Google Play.

### Added

- Adaptive ranker that learns on the phone from every outgoing interaction, with 14 exponentially decayed features. They include day of the week, unanswered messages, redial after an unanswered call, a regular rhythm with a person and who usually comes next.
- "Why suggested" labels: missed call, awaiting reply, try again, usual time, usual day, time to call, often next.
- Default Phone app: in-call screens, call-style notifications, keypad, recents and contacts.
- Search field at the top of Contacts that filters the list by name or number, ignoring accents.
- Channel prediction per person for call, SMS, Viber, WhatsApp, Signal and Telegram.
- Launcher shortcuts, a home screen widget and a Quick Settings tile.
- Insights screen with on-device accuracy and learned weights.
- Material 3 Expressive themes: wallpaper or preset colours, palette styles, contrast, pure black, shared element transitions, predictive back, two-pane layout.
- 20 languages, right-to-left support and per-app language.
- `play` and `research` flavors; opt-in, pseudonymised research export.
- Offline evaluation CLI: prequential replay, ablation, timing, synthetic logs.
- Baseline Profile and startup benchmarks; screenshot tests; CI.

### Changed

- Rewritten in Kotlin and Jetpack Compose, from the 2019–2022 Java app.
- Features are kept as incremental counters instead of rescanning the history on every refresh.
- Recents show one row per person. Duplicate records of one communication are merged.

### Removed

- Location collection and the internet permission.

## [2.x] — 2022

The app of the diploma thesis «Πρόγνωση επικοινωνίας σε κινητές συσκευές» (University of Patras), with the frequency–recency (FR) ranking.
