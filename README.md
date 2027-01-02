<div align="center">

<img src="docs/assets/logo.svg" width="132" alt="Calchas logo: a crystal ball with a phone inside">

# Calchas

**The phone app that knows who you will call next.**

[![CI](https://github.com/man0s/calchas/actions/workflows/android.yaml/badge.svg)](https://github.com/man0s/calchas/actions/workflows/android.yaml) [![Latest release](https://img.shields.io/github/v/release/man0s/calchas?color=5b48e0&label=release)](https://github.com/man0s/calchas/releases/latest) [![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#install) [![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)](#for-developers) [![MIT license](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

### [⬇ Download the APK](https://github.com/man0s/calchas/releases/latest/download/calchas.apk)

[Website](https://man0s.github.io/calchas/) · [How to install](#install) · [How it works](#how-it-works) · [Contribute](#contributing)

<br>

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Home screen with eight suggested people and recent calls">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="A person, with the usual way to reach them as the main button">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="Incoming call screen">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="24%" alt="The home screen in three colour themes and languages">

</div>

## Hello 👋

You open the phone app, scroll, search, tap. Most of the time it is for one of the same few people.

Calchas puts them in front of you. It looks at when and how you usually talk to each person, and suggests who you probably want **right now**, and whether to call, text or open WhatsApp, Viber, Signal or Telegram. It learns from your own habits, on your phone, and **nothing ever leaves it**.

The name comes from the seer of Greek mythology who foretold the fall of Troy. This one only does phone calls.

## What you get

| Feature | What it does for you |
|---|---|
| 🔮 **Suggestions with a reason** | *Missed call*, *Usual time*, *Try again*, *Time to call*: when one reason stands out, you see it. |
| 💬 **The right app for each person** | The way you usually reach someone is the big button. People with several numbers work too. |
| ⏰ **When to call** | If your past calls show it, you see when someone usually picks up. |
| 📞 **A complete phone app** | Calls, keypad, recents, contacts, conference calls, choice of SIM and blocked numbers. |
| 🏠 **Without opening the app** | Home screen widget, launcher shortcuts and a Quick Settings tile. |
| 📊 **Honest about itself** | The Insights screen shows how often it guesses right for you, and what it has learned. |
| 🎨 **Yours to style** | Wallpaper colours, ten presets or your own, with light, dark and pure black themes. |
| 🌍 **26 languages** | From Greek and German to Arabic, Hindi and Japanese. |

## Private by design

- **No internet permission.** The app has no way to send your data anywhere.
- **No account, no ads, no analytics, no location.**
- **Your messages stay private.** If you allow messenger notifications, Calchas keeps only who wrote and when, never the text, and skips group chats.
- **You are in control.** *Delete all data* removes everything Calchas has stored. Your call log and contacts are not touched.

More in the [privacy policy](docs/privacy-policy.md).

## Install

Calchas is not on Google Play yet. Until then, **[download calchas.apk](https://github.com/man0s/calchas/releases/latest/download/calchas.apk)** on a phone with Android 10 or later, and follow these steps. The wording can differ a little from phone to phone.

| 1. Allow the source | 2. Install | 3. Pass Play Protect | 4. Allow restricted settings | 5. Make it your Phone app |
|---|---|---|---|---|
| <img src="docs/assets/img/install/1-allow-source.png" width="170" alt="Switch that allows installs from this source"> | <img src="docs/assets/img/install/2-install.png" width="170" alt="Android asks whether to install Calchas"> | <img src="docs/assets/img/install/3-play-protect.png" width="170" alt="Play Protect recommends an app scan"> | <img src="docs/assets/img/install/4-restricted-settings.png" width="170" alt="App info menu with Allow restricted settings"> | <img src="docs/assets/img/install/5-default-phone-app.png" width="170" alt="Android asks which app should be the default Phone app"> |
| Download the APK and open it. The first time, Android asks you to allow installs from the browser or file manager you used: turn on **Allow from this source**. | Android asks whether you want to install this app. Tap **Install** and wait a few seconds. | Play Protect does not know the app yet. Tap **Scan app**, or **More details** and then **Install without scanning**. | Only for apps installed from a file. If Android says *App was denied access*, open **Settings › Apps › Calchas**, tap **⋮** and choose **Allow restricted settings**. | Open Calchas, tap **Set as default Phone app**, choose **Calchas**, then allow contacts, calls and notifications. |

<details>
<summary><b>Why does Android warn me?</b></summary>
<br>

Android warns about every app that does not come from a store, and Play Protect does not know this one yet. Restricted settings are an extra lock on sensitive roles, such as the default Phone app, for apps installed from a file. If you want to check the file first, each [release](https://github.com/man0s/calchas/releases) lists its SHA-256 sums in `SHA256SUMS`.

</details>

<details>
<summary><b>How do I update?</b></summary>
<br>

Without internet permission Calchas cannot update itself. Install the new APK over the old one, and your data stays. Version 2.x has to be uninstalled first, because it was signed with another key.

</details>

<details>
<summary><b>Why does it have to be my default Phone app?</b></summary>
<br>

Android lets only the default Phone app show calls, and Google Play allows only such apps to read the call log, which is what Calchas learns from. You can switch back at any time in the Android settings.

</details>

<details>
<summary><b>What is calchas-research.apk?</b></summary>
<br>

A second build for field studies, which can also learn from your SMS history. Google Play does not allow that for a Phone app. It installs next to the normal one. Most people want `calchas.apk`.

</details>

<details>
<summary><b>Is there an iPhone version?</b></summary>
<br>

It is planned but not started, and it will do less. Apple lets a [default dialer app](https://developer.apple.com/documentation/livecommunicationkit/preparing-your-app-to-be-the-default-dialer-app) see calls only from the moment it became the default, so it cannot learn from earlier ones.

</details>

## How it works

```mermaid
flowchart LR
    A["📞 Your calls<br/>and messages"] --> B["🧮 14 signals<br/>for each person"]
    B --> C["🔮 Suggestions<br/>app, widget, shortcuts"]
    C --> D["👆 You contact<br/>someone"]
    D -->|"Calchas learns"| B
```

1. **Remember.** Calchas looks at the last 60 days of calls and messages. Recent ones count more, and old ones fade out.
2. **Compare.** Everyone you have been in touch with gets a score from 14 simple signals, listed below.
3. **Learn.** Each time you contact someone, the weights of the signals move a little toward your habits.

| Signals | What they look at |
|---|---|
| How much | how much of your communication is with this person, and how often you start it |
| How recently | contact in the last hours, days and weeks |
| When | the same time of day, the same day of the week, weekday or weekend |
| Something open | a missed call, a message you have not answered, a call of yours that nobody picked up |
| Patterns | people you call at regular intervals, and people you usually call one after the other |

Calls and messages you start from Calchas are learned from. Android does not show apps what you send inside a messenger, so those messages are not. The maths, the sources and the evaluation method are in [docs/algorithm.md](docs/algorithm.md).

## For developers

You need JDK 21 and the Android SDK (platform 37.2).

```sh
git clone https://github.com/man0s/calchas.git
cd calchas
./gradlew assemblePlayDebug
```

The ranking code is plain Kotlin without Android. The same classes run in the app and in the evaluation on a laptop, so what is measured is what ships. See [docs/architecture.md](docs/architecture.md) for the full picture.

<details>
<summary><b>Modules</b></summary>
<br>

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
fastlane/             store listing texts and images
tools/                rebuilds the images of the listing and the site
```

</details>

<details>
<summary><b>Build variants and commands</b></summary>
<br>

| Flavor | Application id | Distribution | Sources |
|---|---|---|---|
| `play` | `ceid.katefidis.calchas` | Google Play | Call log (as the default Phone app), messages started in Calchas, optional messenger notifications |
| `research` | `ceid.katefidis.calchas.research` | Sideloaded field studies | The same, plus the SMS history (`READ_SMS`, which Play does not allow for a Phone app) and, optionally, physical activity (`ACTIVITY_RECOGNITION`, which Play allows only for health features) |

```sh
./gradlew assemblePlayDebug               # debug APK
./gradlew bundlePlayRelease               # Play bundle (needs signing, see below)
./gradlew :predictor:test                 # ranking, features, replay evaluation
./gradlew verifyRoborazziPlayDebug        # screenshots against app/src/test/screenshots
./gradlew recordRoborazziPlayDebug        # re-record them after an intended UI change
./gradlew lintPlayDebug lintResearchDebug
./gradlew :app:generatePlayReleaseBaselineProfile   # on a Gradle-managed emulator
```

</details>

<details>
<summary><b>Signing and releases</b></summary>
<br>

Release signing reads `keystore.properties` in the project root, which is never committed. It can also read the environment variables `CALCHAS_STORE_FILE`, `CALCHAS_STORE_PASSWORD`, `CALCHAS_KEY_ALIAS` and `CALCHAS_KEY_PASSWORD`:

```properties
store_file=release.jks
store_password=…
key_alias=calchas
key_password=…
```

Releases follow the commit messages: `fix:` raises the patch version, `feat:` the minor one and `feat!:` the major one. The [release workflow](.github/workflows/release.yaml) runs on every push to `master`: it tests, builds and signs the app, saves the new version, `versionCode` and changelog, and publishes both APKs on GitHub. Pushes with other commit types, such as `docs:`, release nothing. It needs the signing key as repository secrets, listed at the top of the workflow.

The Play submission steps are in [docs/play/release-checklist.md](docs/play/release-checklist.md).

</details>

<details>
<summary><b>Evaluation and results on synthetic data</b></summary>
<br>

The `predictor` module runs on any JVM. It replays an interaction log **prequentially**: each outgoing interaction is predicted from the past only, then revealed and learned from. It reports Hit@k, mean reciprocal rank (MRR), time per prediction, channel accuracy and macro-F1. All of them are macro-averaged over participants.

```sh
./gradlew :predictor:run --args="--csv interactions.csv"              # a research export
./gradlew :predictor:run --args="--synthetic 8 --ablation"            # synthetic smoke test
```

`--answers` in front of the source evaluates when people pick up instead. The method and its synthetic results are in [docs/algorithm.md](docs/algorithm.md#when-someone-picks-up).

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

</details>

## Contributing

Bug reports, ideas, translations and code are all welcome, and so are first contributions. Not all 20 translations have been checked by a native speaker, so fixing a sentence in your language is a great way to start.

- 🐛 Something wrong, or an idea? [Open an issue](https://github.com/man0s/calchas/issues).
- 🛠 Want to change the code or a translation? Read [CONTRIBUTING.md](CONTRIBUTING.md).
- 🔒 Found a security problem? Please report it privately, as described in [SECURITY.md](SECURITY.md).

What changed in each version is in the [changelog](CHANGELOG.md).

## Research and credits

| 2013 | 2022 | 2026 |
|---|---|---|
| <img src="docs/assets/img/history/2013.webp" width="220" alt="The first Calchas: a black list of people under a blue bar with a search field"> | <img src="docs/assets/img/history/2022.webp" width="220" alt="The thesis version: a light grey list of people, each with the app last used to reach them"> | <img src="docs/assets/img/history/2026.webp" width="220" alt="Version 3: eight suggested people, some with a reason such as Missed call or Usual time"> |
| The original: frequency and recency | The thesis: SMS, Viber and WhatsApp join in | Version 3: learns on the phone |

<sub>The first two screenshots are from the thesis, with private details covered. The names in the third are made up.</sub>

The first Calchas, and the frequency–recency (FR) method behind it, come from the work of **A. Plessas, V. Stefanis, A. Komninos and J. Garofalakis**: the [method (2013)](https://doi.org/10.4018/ijhcr.2013100104), the [app (2013)](https://doi.org/10.1145/2493190.2494432) and its [field evaluation (2017)](https://doi.org/10.1016/j.pmcj.2016.04.011). Their method is still in the app as *Classic FR*.

The diploma thesis *«Πρόγνωση επικοινωνίας σε κινητές συσκευές»* ("Communication prediction on mobile devices", University of Patras, 2022) by Emmanouil Katefidis rebuilt the app on that method and added messengers. It is in Greek: [PDF](https://nemertes.library.upatras.gr/bitstreams/6c800867-1d4c-4a73-9619-281365773f44/download), [library record](https://nemertes.library.upatras.gr/items/45b703a7-d389-427f-b0b4-f1fb615611df/full). Version 3 is a rewrite with a new model that learns on the phone.

All sources are listed in [docs/algorithm.md](docs/algorithm.md#references).

## License

[MIT](LICENSE). Use it, change it, share it. The libraries inside the app have their own licences, listed in [third_party_notices.txt](app/src/main/assets/third_party_notices.txt) and in the app under *Settings › About*.

Using Calchas in research? GitHub shows the citation under **Cite this repository**.
