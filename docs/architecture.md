# Architecture

Calchas has three Gradle modules:

| Module | Kind | Purpose |
|---|---|---|
| `:predictor` | Kotlin/JVM library | The domain model, the features, the rankers, the channel predictors and the offline evaluation. No Android dependency. |
| `:app` | Android application | The Phone app: data sources, telecom, UI and the surfaces outside the app. |
| `:baselineprofile` | Android test module | Generates the Baseline Profile and runs startup benchmarks on a Gradle-managed emulator. |

The "Classic FR" ranker in `:predictor` is the frequency–recency method of [Plessas, Stefanis, Komninos & Garofalakis (2013)](https://doi.org/10.4018/ijhcr.2013100104), and the first Calchas app is described in [Stefanis, Komninos, Plessas & Garofalakis (2013)](https://doi.org/10.1145/2493190.2494432). All sources are in [algorithm.md](algorithm.md#references).

## Context

```mermaid
flowchart LR
    User(["Phone user"])
    subgraph Phone
        Calchas["Calchas<br/>default Phone app"]
        Telecom["Android Telecom"]
        Providers["CallLog, Contacts,<br/>SMS providers"]
        Messengers["Viber, WhatsApp,<br/>Signal, Telegram"]
        Launcher["Launcher, Quick Settings"]
    end
    Researcher(["Researcher"])

    User -->|"picks a person"| Calchas
    Telecom -->|"calls via InCallService"| Calchas
    Calchas -->|"reads"| Providers
    Messengers -->|"notifications:<br/>sender and time only"| Calchas
    Calchas -->|"opens a chat"| Messengers
    Calchas -->|"shortcuts, widget, tile"| Launcher
    Calchas -.->|"opt-in ZIP, pseudonymised,<br/>through the file picker"| Researcher
```

The app has no internet permission. The only way data leaves it is the research export, which the user starts and saves themselves.

## Components of the app

```mermaid
flowchart TB
    subgraph ui ["ui"]
        MA["MainActivity<br/>NavHost"]
        HVM["HomeViewModel"]
        Screens["Home, PersonDetail, Dialpad,<br/>Settings, Insights, Onboarding"]
        IC["InCallActivity<br/>InCallScreen"]
    end
    subgraph surfaces ["surfaces"]
        SF["Surfaces<br/>publishes on each snapshot"]
        SC["LauncherShortcuts"]
        WG["SuggestionsWidget<br/>Glance"]
        TL["NextContactTileService"]
    end
    subgraph data ["data"]
        REPO["CommunicationRepository"]
        CLS["CallLogSource"]
        CD["ContactDirectory"]
        ST["SettingsStore<br/>DataStore"]
        DB[("Room<br/>calchas.db")]
        EXP["ResearchExport"]
        DC["DeviceContext"]
    end
    subgraph telecom ["telecom"]
        ICS["CalchasInCallService"]
        CM["CallManager"]
        CN["CallNotifications"]
    end
    MNL["MessengerNotificationListener"]
    P["predictor"]

    MA --> HVM --> REPO
    Screens --> HVM
    SF --> REPO
    SF --> SC & WG & TL
    WG & TL --> REPO
    REPO --> CLS & CD & ST & DB & DC
    REPO --> P
    EXP --> DB & REPO
    ICS --> CM --> CN
    CM --> IC
    MNL --> REPO
```

`AppGraph` in `CalchasApp.kt` builds these objects once per process and is reached through `context.graph`. There is no dependency injection framework. The graph is small and the wiring is explicit.

## Refreshing suggestions

`CommunicationRepository.refresh()` is the one path that produces what the user sees. It runs when the main screen resumes, and when the widget or tile finds the last snapshot older than 15 minutes.

```mermaid
sequenceDiagram
    autonumber
    participant VM as HomeViewModel / widget / tile
    participant R as CommunicationRepository
    participant S as Sources
    participant A as AdaptivePredictor
    participant DS as DataStore
    participant SF as Surfaces

    VM->>R: refresh()
    R->>S: call log, SMS, messenger events (last 60 days)
    S-->>R: observed interactions with people
    R->>R: re-resolve identities, merge duplicates
    R->>A: ingest(history)
    loop each outgoing interaction not learned yet
        A->>A: features just before it
        A->>A: one softmax gradient step
    end
    A-->>R: steps taken
    opt steps > 0
        R->>DS: weights, learnedUntil, update count
    end
    R->>A: rank(history, now)
    A-->>R: suggestions with reasons
    R->>R: channel order per person, recents, timeline
    R-->>VM: Snapshot
    R-)SF: snapshot flow
    SF->>SF: shortcuts, widget, tile
```

The predictor object lives as long as the process. Its `FeatureState` takes in only interactions it has not seen, so a refresh costs the new interactions plus one pass over the candidates. It does not rescan the history.

## Learning and persistence

```mermaid
flowchart TB
    Start(["refresh"]) --> Have{"Predictor in memory<br/>and stored learnedUntil<br/>not behind it?"}
    Have -- yes --> Ingest
    Have -- "no (first run, process restart,<br/>or learning reset)" --> New["New AdaptivePredictor<br/>weights and learnedUntil from DataStore<br/>(prior if missing or from an older version)"]
    New --> Ingest["ingest(history)"]
    Ingest --> Each{"Next interaction,<br/>oldest first"}
    Each -- "outgoing and<br/>newer than learnedUntil" --> Step["learn: features at t⁻,<br/>gradient step,<br/>learnedUntil = t"]
    Each -- other --> Add
    Step --> Add["add to FeatureState"]
    Add --> Each
    Each -- done --> Save["persist weights,<br/>learnedUntil, update count"]
```

Learning does not depend on where the user started a communication. A call placed from another dialer reaches the call log and is learned from like any other. Messages started from Calchas are recorded by the app itself. A message sent inside a messenger is not visible to Calchas: notifications only show incoming ones. `recordChoice` only stores the suggestion event for the insights and the research export.

Weights saved by an older version that had other features fail to decode. The ranker then starts from the prior and relearns from the history already on the phone.

## Duplicates

One communication can appear more than once: a messenger send recorded by Calchas and again from the notification, a call listed twice by some OEM dialers, or a person known by number in one source and by name in another. The repository handles this in three steps:

1. Messenger events are re-resolved to a contact, by key, then by number, then by name, so one person has one key.
2. `collapseDuplicates` keeps one record per person, channel and direction within two minutes.
3. Recents show one row per person with every channel used, and the For You list leaves out people already suggested.

## Calls

```mermaid
stateDiagram-v2
    [*] --> Ringing: onCallAdded (incoming)
    [*] --> Dialing: onCallAdded (outgoing)
    Ringing --> Active: answer
    Ringing --> Disconnected: reject / missed
    Dialing --> Active: answered
    Dialing --> Disconnected: hang up / no answer
    Active --> Holding: hold
    Holding --> Active: unhold
    Active --> Disconnected: hang up
    Disconnected --> [*]: onCallRemoved
```

`CalchasInCallService` receives calls from Telecom and hands them to `CallManager`. `CallManager` publishes a `StateFlow` that both the in-call screen and the call-style notification observe. Audio routing uses call endpoints on Android 14 and later, and the older audio route API before that.

## Data model

```mermaid
erDiagram
    MESSENGER_EVENTS {
        long id PK
        string contactKey
        string displayName
        string number
        int channel
        string direction
        long timestamp
    }
    SUGGESTION_EVENTS {
        long id PK
        long timestamp
        int utcOffsetMinutes
        string algorithm
        string shownKeys
        string shownLastChannels
        string chosenKey
        int chosenRank
        int chosenChannel
        int predictedChannel
        string origin
    }
```

The call log, contacts and SMS stay in the system providers and are read on demand. Settings, learned weights, `learnedUntil` and the pseudonym key are in DataStore. Messenger events are kept for 60 days.

Contact keys have three forms: `c:<contact id>` for saved contacts, `n:<E.164 number>` for numbers without a contact, and `m:<name>` for messenger senders that match no contact.

## Surfaces outside the app

`Surfaces` collects the repository's snapshot flow. When the set of suggested people changes, it does three things:

- **Launcher shortcuts:** it publishes the top four as dynamic shortcuts.
- **Widget:** it asks Glance to update every instance.
- **Tile:** it requests a listening-state update for the Quick Settings tile.

All three open a person through an `OpenPerson` intent. That intent records the origin (shortcut, widget or tile) for the insights.

## Build variants

```mermaid
flowchart LR
    main["src/main"] --> play["play<br/>ceid.katefidis.calchas"]
    main --> research["research<br/>ceid.katefidis.calchas.research<br/>+ READ_SMS"]
    play --> pd["playDebug"] & pr["playRelease<br/>R8, Baseline Profile"]
    research --> rd["researchDebug"] & rr["researchRelease"]
```

`BuildConfig.SMS_SOURCE` is true only in `research`. The SMS source and its setting are absent from the Play build.

## Testing

| Layer | Tool | What it covers |
|---|---|---|
| Predictor | JUnit (`:predictor:test`) | Features stay in range, decayed counts do not depend on order, ingestion is idempotent, rhythm, sequence and redial features work, learning moves weights and never sees the interaction it learns from, duplicates collapse, weights round-trip. |
| UI | Roborazzi + Robolectric | 20 screenshots: 4 screens × 5 combinations of language, theme and direction (including Arabic RTL and high contrast). |
| Static | Android Lint | Both flavors, with the reasons for any relaxed check in `app/lint.xml`. |
| Performance | Macrobenchmark | Baseline Profile generation and startup with and without it. |
