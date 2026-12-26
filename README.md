# Calchas

<p align="center"><img src="docs/play/icon-512.png" width="128" alt="Calchas icon"></p>

<p align="center">
  <a href="https://github.com/man0s/calchas/actions/workflows/android.yaml"><img src="https://github.com/man0s/calchas/actions/workflows/android.yaml/badge.svg" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84.svg" alt="Android 10+">
  <img src="https://img.shields.io/badge/Kotlin-2.5-7F52FF.svg" alt="Kotlin 2.5">
</p>

**A phone app that knows who you will call next.** Calchas is a default Phone app for Android that puts the people you are most likely to contact right now at the top, by call, SMS, Viber, WhatsApp, Signal or Telegram. It learns on the phone from your own habits, and nothing ever leaves the device.

The first Calchas, and the frequency–recency (FR) method behind it, come from the work of Plessas, Stefanis, Komninos and Garofalakis ([2013](https://doi.org/10.4018/ijhcr.2013100104), [2013](https://doi.org/10.1145/2493190.2494432), [2017](https://doi.org/10.1016/j.pmcj.2016.04.011)). The diploma thesis *«Πρόγνωση επικοινωνίας σε κινητές συσκευές»* ("Communication prediction on mobile devices", University of Patras, 2022) rebuilt the app on that method and added messengers. Version 3 is a rewrite for current Android and Google Play, with a new on-device learning ranker.

<p align="center">
  <img src="app/src/test/screenshots/home_en_light.png" width="22%" alt="Suggestions">
  <img src="app/src/test/screenshots/details_el_dark.png" width="22%" alt="Person details in Greek, dark theme">
  <img src="app/src/test/screenshots/home_ar_rtl_sunset.png" width="22%" alt="Arabic, right to left">
  <img src="app/src/test/screenshots/incoming_call_de_amoled_ocean.png" width="22%" alt="Incoming call, AMOLED">
</p>

## Contents

- [Install](#install)
- [Features](#features)
- [Privacy](#privacy)
- [How suggestions work](#how-suggestions-work)
- [Architecture](#architecture)
- [Building](#building)
- [Evaluation](#evaluation)
- [Project layout](#project-layout)
- [Platforms](#platforms)
- [Contributing](#contributing)
- [License](#license)

## Install

Until Calchas is on Google Play, install it from the APK: **[download calchas.apk](https://github.com/man0s/calchas/releases/latest/download/calchas.apk)** (Android 10 or later). The wording of these screens can differ a little from phone to phone.

| 1. Allow the source | 2. Install | 3. Pass Play Protect | 4. Allow restricted settings | 5. Make it your Phone app |
|---|---|---|---|---|
| <img src="docs/assets/img/install/1-allow-source.png" width="170" alt="Switch that allows installs from this source"> | <img src="docs/assets/img/install/2-install.png" width="170" alt="Android asks whether to install Calchas"> | <img src="docs/assets/img/install/3-play-protect.png" width="170" alt="Play Protect recommends an app scan"> | <img src="docs/assets/img/install/4-restricted-settings.png" width="170" alt="App info menu with Allow restricted settings"> | <img src="docs/assets/img/install/5-default-phone-app.png" width="170" alt="Android asks which app should be the default Phone app"> |
| Download the APK and open it. The first time, Android asks you to allow installs from the browser or file manager you used: turn on **Allow from this source**. | Tap **Install**. | Play Protect does not know the app yet. Tap **Scan app**, or **More details** and then **Install without scanning**. | Only for apps installed from a file. If Android says *App was denied access*, open **Settings › Apps › Calchas**, tap **⋮** and choose **Allow restricted settings**. | Open Calchas, tap **Set as default Phone app**, choose **Calchas**, then allow contacts, calls and notifications. |

- **Updates:** Calchas has no internet permission, so it cannot update itself. Install the new APK over the old one; your data stays. Version 2.x has to be uninstalled first, because it was signed with another key.
- **Research build:** `calchas-research.apk` on the [releases page](https://github.com/man0s/calchas/releases) also learns from the SMS history. It installs next to the normal app.
- **Check the file:** each release lists SHA-256 sums in `SHA256SUMS`.

## Features

- **Suggestions with reasons.** An adaptive ranker scores everyone you have been in touch with in the last two months on 14 features. The features cover how often and how recently you talk, the usual time and day, unreturned missed calls, unanswered messages and your own unanswered calls. They also cover people you contact at a regular interval and people you usually contact one after the other. When one reason stands out, the tile says it: *Missed call*, *Usual time*, *Try again*, *Time to call*.
- **Learns from what you do.** Every outgoing call in the call log and every message you start from Calchas is a training example (in the research build, sent SMS too). Android offers no way to see messages you send inside a messenger, so those are not learned from. A new install trains at once on the history already on the phone. The original frequency–recency method (Plessas et al., 2013) is still available as "Classic FR".
- **The right channel.** For each person, the channels you use with them are ranked by a time-decayed estimate that also weighs the time of day. The most likely one is the main button.
- **A complete Phone app.** Incoming and ongoing call screens, call-style notifications, keypad, recents (one row per person, no duplicates) and contacts. Android lets only the default Phone app read the call log.
- **Outside the app.** Launcher shortcuts (long-press the icon), a resizable home screen widget and a Quick Settings tile all show the current suggestions.
- **Insights.** How well suggestions work for you, measured on the phone (Hit@1, Hit@4, mean reciprocal rank, channel accuracy), and the weights the model has learned.
- **Material 3 Expressive.** Wallpaper colours, or ten presets plus a custom colour. Nine palette styles, contrast levels, pure black for OLED, and light, dark or system theme. Shared element transitions, predictive back, and a two-pane layout on tablets and foldables.
- **20 languages.** English, Greek, German, French, Spanish, Italian, Portuguese (Brazil), Dutch, Polish, Russian, Ukrainian, Turkish, Arabic (right to left), Hindi, Japanese, Korean, Chinese (Simplified and Traditional), Indonesian and Vietnamese. The language follows the system's per-app language setting.

## Privacy

- **No internet permission.** It is removed from the merged manifest, so the app cannot send anything.
- Messenger notifications are optional. Calchas reads only the **sender name and time**, never the message text, and skips group chats.
- No location, no account, no analytics. Backups and device transfer exclude all app data.
- The research export is opt-in. It writes a ZIP to a place you choose. Identifiers are pseudonymised by HMAC-SHA256 under a key that stays on the phone.
- *Delete all data* removes everything Calchas stored. Your call log and contacts are not touched.

See the [privacy policy](docs/privacy-policy.md).

## How suggestions work

```mermaid
flowchart LR
    subgraph Sources
        CL["Call log<br/>(with unanswered calls)"]
        SMS["SMS<br/>(research build)"]
        MSG["Messenger events<br/>(notifications, own sends)"]
    end
    CL & SMS & MSG --> H["History<br/>last 60 days,<br/>duplicates merged"]
    H --> FS["FeatureState<br/>exponentially decayed<br/>counters per person"]
    FS -->|"each new outgoing<br/>interaction"| L["Learning step<br/>softmax SGD"]
    L --> W[("Weights<br/>DataStore")]
    W --> R["Score = w · x<br/>+ reason"]
    FS --> R
    R --> UI["Suggestions<br/>app, widget, tile, shortcuts"]
```

Each person is described by 14 features in `[0, 1]`. They are computed from counters that decay exponentially, so recent behaviour counts more and nothing has to be rescanned:

| Group | Features |
|---|---|
| How much | share of interactions (14-day half-life), log of the decayed count, share started by you |
| How recently | decayed recency at 1 hour, 1 day and 1 week half-lives |
| When | same time of day (±1 h), weekday or weekend, same day of the week |
| Something open | unreturned missed call, unanswered incoming message, your own call not answered |
| Patterns | due by your usual interval with this person, usually contacted right after the previous person |

The score is a weighted sum of the features. The weights start from a hand-set prior and learn from every outgoing interaction. For each one, the ranker computes the features as they were just before it. It then takes one gradient step that makes the person actually contacted more likely among all candidates. The details are in [docs/algorithm.md](docs/algorithm.md).

## Architecture

```mermaid
flowchart TB
    subgraph app [":app — Android"]
        UI["ui<br/>Compose screens and view models"]
        SUR["surfaces<br/>shortcuts, widget, tile"]
        TEL["telecom<br/>InCallService, notifications"]
        MSGL["messenger<br/>notification listener"]
        DATA["data<br/>CommunicationRepository,<br/>sources, settings, Room"]
        UI --> DATA
        SUR --> DATA
        TEL --> DATA
        MSGL --> DATA
    end
    subgraph predictor [":predictor — plain Kotlin, JVM"]
        MODEL["Model and features"]
        RANK["Rankers<br/>Adaptive, Classic FR, baselines"]
        CHAN["Channel predictors"]
        EVAL["eval<br/>replay, CSV, synthetic logs, CLI"]
    end
    BP[":baselineprofile<br/>profile generator, benchmarks"]
    DATA --> RANK & CHAN
    RANK --> MODEL
    EVAL --> RANK & CHAN
    BP -. "drives" .-> app
    ANDROID["Android: Telecom, CallLog,<br/>Contacts, NotificationListener"] <--> TEL & DATA & MSGL
```

The ranking code has no Android dependency. The same classes run in the app and in the evaluation CLI on a laptop, so what is measured is what ships. More diagrams are in [docs/architecture.md](docs/architecture.md): the refresh sequence, learning, call handling and the data model.

## Building

Requirements: JDK 21 and the Android SDK (platform 37.2). The phone needs Android 10 (API 29) or later.

| Flavor | Application id | Distribution | Sources |
|---|---|---|---|
| `play` | `ceid.katefidis.calchas` | Google Play | Call log (as the default Phone app), messages started in Calchas, optional messenger notifications |
| `research` | `ceid.katefidis.calchas.research` | Sideloaded field studies | The same, plus the SMS history (`READ_SMS`, which Play does not allow for a Phone app) |

```sh
./gradlew assemblePlayDebug               # debug APK
./gradlew bundlePlayRelease               # Play bundle (needs signing, see below)
./gradlew :predictor:test                 # ranking, features, replay evaluation
./gradlew verifyRoborazziPlayDebug        # screenshots against app/src/test/screenshots
./gradlew recordRoborazziPlayDebug        # re-record them after an intended UI change
./gradlew lintPlayDebug lintResearchDebug
./gradlew :app:generatePlayReleaseBaselineProfile   # on a Gradle-managed emulator
```

Release signing reads `keystore.properties` in the project root, which is never committed. It can also read the environment variables `CALCHAS_STORE_FILE`, `CALCHAS_STORE_PASSWORD`, `CALCHAS_KEY_ALIAS` and `CALCHAS_KEY_PASSWORD`:

```properties
store_file=release.jks
store_password=…
key_alias=calchas
key_password=…
```

To publish a release, set `versionName` and `versionCode`, describe the version in `CHANGELOG.md` and push a tag such as `v3.0.0`. The [release workflow](.github/workflows/release.yaml) tests, builds and signs the app, then publishes both APKs on GitHub. It needs the signing key as repository secrets, listed at the top of the workflow.

The Play submission steps are in [docs/play/release-checklist.md](docs/play/release-checklist.md).

## Evaluation

The `predictor` module runs on any JVM. It replays an interaction log **prequentially**: each outgoing interaction is predicted from the past only, then revealed and learned from. It reports Hit@k, mean reciprocal rank (MRR), time per prediction, channel accuracy and macro-F1. All of them are macro-averaged over participants.

```sh
./gradlew :predictor:run --args="--csv interactions.csv"              # a research export
./gradlew :predictor:run --args="--synthetic 8 --ablation"            # synthetic smoke test
```

`--ablation` retrains the adaptive ranker once without each feature and reports the change in MRR.

> [!WARNING]
> The numbers below come from **synthetic** logs (`SyntheticLog`). The generator builds in the patterns the new features look for, so it favours the adaptive ranker by construction. They show that the pipeline works. They are not evidence of how well any method works for people. That needs real exports from a field study.

| Ranker (synthetic, 8 participants, 17,586 targets) | Hit@1 | Hit@3 | Hit@8 | MRR | ms/prediction |
|---|---|---|---|---|---|
| Recency | 21.1% | 51.4% | 72.9% | 0.401 | 0.02 |
| Frequency | 28.0% | 46.9% | 65.3% | 0.420 | 0.02 |
| FR (2013) | 31.3% | 54.8% | 75.8% | 0.470 | 0.01 |
| FR, exponential | 30.8% | 54.7% | 74.8% | 0.466 | 0.03 |
| Adaptive, prior only | 34.6% | 58.9% | 77.0% | 0.503 | 0.03 |
| Adaptive, online | 36.2% | 61.3% | 79.9% | 0.523 | 0.03 |

The CSV format is `participant_id,contact_id,channel,direction,timestamp_ms,utc_offset_minutes,unanswered`. Files from version 2 without the last column are accepted.

## Project layout

```
predictor/            ranking and channel models, features, replay evaluation (JVM, no Android)
  Model.kt            Interaction, Suggestion, ContactPredictor, duplicate merging
  Features.kt         Feature, Reason, FeatureState (incremental decayed counters)
  AdaptivePredictor   the learning ranker
  ClassicFrPredictor  the FR method (Plessas et al., 2013), its exponential variant, recency and frequency baselines
  ChannelPredictor    majority, last and decayed channel predictors
  eval/               prequential replay, CSV format, synthetic logs, command line
app/                  the Android app
  data/               repository, call log, SMS, messenger events, contacts, settings, Room
  telecom/            InCallService, call notifications, in-call activity
  messenger/          notification listener for messenger senders
  surfaces/           launcher shortcuts, home screen widget, Quick Settings tile
  ui/                 Compose: home, person details, keypad, in-call, settings, insights, onboarding
baselineprofile/      Baseline Profile generator and startup benchmarks
docs/                 architecture, algorithm, privacy policy, Play checklist
```

## Platforms

| Platform | Status |
|---|---|
| Android 10+ | Available from source; Google Play release in preparation |
| iOS | Planned, not started |

The iOS version will do less than the Android one. Apple lets a [default dialer app](https://developer.apple.com/documentation/livecommunicationkit/preparing-your-app-to-be-the-default-dialer-app) see calls only from the moment it became the default, so it cannot learn from earlier history.

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. Report security issues privately as described in [SECURITY.md](SECURITY.md).

## License

Calchas is released under the [MIT License](LICENSE). The thesis (in Greek) is available as a [PDF](https://nemertes.library.upatras.gr/bitstreams/6c800867-1d4c-4a73-9619-281365773f44/download) from [Nemertes](https://nemertes.library.upatras.gr/items/45b703a7-d389-427f-b0b4-f1fb615611df/full), the University of Patras repository. The sources of the algorithm are listed in [docs/algorithm.md](docs/algorithm.md#references).
