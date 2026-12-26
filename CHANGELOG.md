# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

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
