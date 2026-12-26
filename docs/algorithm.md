# The ranking algorithm

This document describes how Calchas decides who to suggest. The code is in `predictor/src/main/kotlin/ceid/katefidis/calchas/predictor/`.

## The problem

At any moment *t* the user may contact one person *c* out of the people *C(t)* they have been in touch with recently. The ranker orders *C(t)* so that the person actually contacted next appears as high as possible. It may use only interactions before *t*.

An **interaction** is `(person, channel, direction, time, unanswered)`. Channel is one of call, SMS, Viber, WhatsApp, Signal or Telegram. Direction is outgoing, incoming or missed. `unanswered` marks an outgoing call that nobody picked up (zero duration in the call log).

## From the 2022 thesis to version 3

The thesis method, **FR**, scores each person as

```math
\mathrm{FR}(c) = \alpha \cdot \frac{n_c^{15d}}{\sum_{c'} n_{c'}^{15d}} + (1-\alpha) \cdot \max\!\left(0, 1 - \frac{t - t_c^{\text{last}}}{12\,h}\right), \qquad \alpha = 0.5
```

Here *n*<sub>c</sub><sup>15d</sup> is the number of interactions with *c* in the last 15 days. FR is simple and works, but it has three limits:

1. Its windows are hard edges. An interaction counts fully for 15 days and then not at all, and recency is zero after 12 hours.
2. It knows nothing of time of day, the day of the week, open loops (a missed call, an unanswered message) or regular patterns.
3. Its two weights are fixed for everyone.

Version 3 keeps FR as "Classic FR" and adds an **adaptive linear ranker** over exponentially decayed features that learns its weights on the phone.

## Exponential decay

Every count is a sum of decaying contributions. An interaction at time *s* contributes $`e^{-(t-s)/\tau}`$ at time *t*, where $`\tau = h / \ln 2`$ for a half-life *h*. Such a sum can be kept as one number and a reference time:

```math
m(t) = m(t_{\text{ref}}) \cdot e^{-(t - t_{\text{ref}})/\tau}
```

Adding an interaction at *s* ≥ *t*<sub>ref</sub> means decaying to *s* and adding 1. An interaction that arrives late (*s* < *t*<sub>ref</sub>) adds $`e^{-(t_{\text{ref}}-s)/\tau}`$ instead. Either way the result is the same as if the interactions had arrived in time order. The test `decayed counts do not depend on the order interactions arrive in` checks this.

`FeatureState` keeps these counters per person and updates them one interaction at a time. Updating costs O(1) per interaction, and computing features costs O(candidates). This replaces a rescan of 60 days of history on every refresh.

```mermaid
classDiagram
    class FeatureState {
        +zone: ZoneId
        -contacts: Map~String, ContactState~
        -total, totalRef
        -transitions: prev to next, decayed
        -lastOutgoing: Interaction
        -seen: Set~Interaction~
        +ingest(history, before) Int
        +prune(cutoff)
        ~candidates(now) List~ContactState~
        ~features(candidates, now) List~DoubleArray~
    }
    class ContactState {
        key
        ref
        mass[4]: 1 h, 1 d, 1 w, 14 d half-lives
        outgoing
        hours[24]: 30 d half-life
        weekdays[7]: 30 d half-life
        latest: Interaction
        sessionStart, lastEvent
        gapMean, gapVar, gaps
    }
    class AdaptivePredictor {
        +weights: DoubleArray
        +learnedUntil: Long
        +updates: Long
        +ingest(history, zone) Int
        +rank(history, context, limit) List~Suggestion~
        -learn(state, chosenKey, now)
    }
    class Suggestion {
        contactKey
        score
        lastChannel
        lastTimestampMillis
        features
        reason: Reason
    }
    FeatureState "1" *-- "many" ContactState
    AdaptivePredictor "1" *-- "1" FeatureState
    AdaptivePredictor ..> Suggestion : produces
```

## Features

All features are in [0, 1]. Each candidate *c* at time *t* gets the following values:

| # | Feature | Definition | Reason shown |
|---|---|---|---|
| 1 | `FREQUENCY` | $`m_c^{14d}(t) / \sum_{c'} m_{c'}^{14d}(t)`$: share of all decayed interactions | Frequent |
| 2 | `VOLUME` | $`\ln(1+m_c^{14d}) / \ln(1+\max_{c'} m_{c'}^{14d})`$: absolute amount, relative to the busiest person | Frequent |
| 3–5 | `DECAY_HOUR`, `DECAY_DAY`, `DECAY_WEEK` | $`1 - e^{-m_c^{h}(t)}`$ for half-lives of 1 hour, 1 day and 1 week | Recent |
| 6 | `HOUR_AFFINITY` | Smoothed lift of interactions within ±1 hour of the current hour | Usual time |
| 7 | `DAYTYPE_AFFINITY` | Smoothed lift for weekday or weekend, whichever *t* is | Usual day |
| 8 | `WEEKDAY_AFFINITY` | Smoothed lift for the current day of the week | Usual day |
| 9 | `OUTGOING_SHARE` | Share of decayed interactions the user started | — |
| 10 | `UNRETURNED_MISSED` | $`e^{-a/6h}`$ if the latest interaction is a missed call less than a day old (*a* = its age) | Missed call |
| 11 | `UNREPLIED_MESSAGE` | $`e^{-a/3h}`$ if the latest interaction is an incoming message less than a day old | Awaiting reply |
| 12 | `REDIAL` | $`e^{-a/1h}`$ if the latest interaction is the user's own unanswered call less than 6 hours old | Try again |
| 13 | `RHYTHM_DUE` | Gaussian in $`\ln a`$ around the person's usual gap between contacts | Time to call |
| 14 | `SEQUENCE` | How often the user contacts *c* right after the person they just contacted | Often next |

**Smoothed lift.** Hour and day affinities compare the share of a person's interactions in the matching bins with what a uniform spread would give (*p*<sub>0</sub> = 3/24 for three hours, 1/7 for a day, 2/7 or 5/7 for weekend or weekday). Three pseudo-counts pull people with little history toward the uniform share:

```math
\text{lift} = \min\!\left(1, \frac{(k + 3 p_0)/(n + 3)}{2 p_0}\right)
```

A value of 0.5 means "as expected", and 1 means twice as often or more.

**Rhythm.** Interactions more than 2 hours apart start a new *session*. For each person the ranker keeps an exponentially weighted mean *μ* and variance *σ*² (α = 0.3) of the log of the time between session starts. After three or more gaps, and when the last contact is more than 2 hours old:

```math
\text{RhythmDue}(c) = \exp\!\left(-\tfrac{1}{2}\left(\frac{\ln a - \mu}{\max(\sigma, 0.35)}\right)^2\right)
```

It is 1 when the time since the last contact equals the usual gap. The log scale makes "a day late" matter less for a monthly call than for a daily one.

**Sequence.** For outgoing interactions less than 30 minutes apart, the ranker counts transitions *prev → next* in a decayed matrix with a 30-day half-life. Right after the user contacts *prev*, the feature for *c* is

```math
\text{Sequence}(c) = e^{-\Delta/15\,\text{min}} \cdot \frac{T_{\text{prev}\to c}}{\sum_{c'} T_{\text{prev}\to c'} + 1}
```

Here Δ is the time since that contact.

Rhythm and sequence need time order, so they are updated only by interactions that arrive in order. Counts are updated by every interaction.

## Scoring and reasons

```math
s(c) = \mathbf{w} \cdot \mathbf{x}(c)
```

The **reason** for a suggestion is the feature that sets the person apart most from the other candidates:

```math
j^* = \arg\max_{j:\, w_j > 0,\ \text{reason}(j) \neq \varnothing} w_j \,(x_j(c) - \bar{x}_j)
```

It is shown only when that contribution exceeds 0.15. "Recent" and "Frequent" are not shown on the tile, because the elapsed time already says so.

## Learning

Each outgoing interaction *e* = (*c*\*, *t*) is a training example. The ranker computes the candidates' features **from the state just before *e*** and treats the choice as a softmax over candidates:

```math
P(c \mid t) = \frac{e^{s(c)}}{\sum_{c' \in C(t)} e^{s(c')}}
```

It takes one stochastic gradient step on the log-likelihood, with L2 shrinkage toward the prior **w**<sub>0</sub>:

```math
\mathbf{w} \leftarrow \mathbf{w} + \eta \left( \mathbf{x}(c^*) - \mathbb{E}_{P}[\mathbf{x}] - \lambda (\mathbf{w} - \mathbf{w}_0) \right), \qquad \eta = 0.05,\ \lambda = 0.01
```

Weights are clipped to [−10, 10]. A person contacted for the first time, or not for months, has an all-zero feature vector, which is added to the candidates for that step.

The learning hook runs inside `FeatureState.ingest` before each interaction is added. The interaction is therefore never part of its own features. The test `learning never sees the interaction it learns from` guards this.

```mermaid
sequenceDiagram
    participant H as history (oldest first)
    participant F as FeatureState
    participant A as AdaptivePredictor
    H->>F: interaction e
    alt e is outgoing and newer than learnedUntil
        F->>A: before(e)
        A->>F: candidates(t), features(t)
        A->>A: softmax gradient step
        A->>A: learnedUntil = t
    end
    F->>F: add(e): decay counters, add 1
```

`learnedUntil` is stored with the weights, so each interaction is learned from once, across restarts. A new install has no stored state, so the ranker learns from the whole history on the phone at the first refresh.

**Prior weights** (in feature order): frequency 2.0, volume 1.0, recency 1.5 / 1.5 / 1.0, hour 1.0, day type 0.5, weekday 0.5, outgoing share 0.5, missed call 4.0, unreplied message 2.0, redial 5.0, rhythm 1.0, sequence 2.0. They are set by hand so that a new user gets reasonable suggestions before any learning. Learning then moves them toward the user's habits, and the shrinkage keeps a person with little history close to them.

## Channel prediction

For the chosen person, `DecayedChannelPredictor` estimates the probability of each channel. It uses interactions with that person weighted by recency, adds a boost for interactions at the same time of day, and smooths toward the user's overall channel mix. The most likely channel becomes the main button.

## Evaluation method

The replay in `eval/Replay.kt` is **prequential**, or test-then-train:

1. Interactions are processed in time order.
2. After a 14-day warm-up, each outgoing interaction is a target. Every ranker ranks all candidates using only earlier interactions, and the rank of the person actually contacted is recorded. The channel predictors predict its channel.
3. The interaction is then revealed, and learning rankers learn from it.

Metrics are Hit@k (the share of targets in the top *k*), mean reciprocal rank, accuracy and macro-F1 for channels. All are averaged per participant first, then over participants, so heavy users do not dominate.

This fixes the main issues of the thesis' §5.3 analysis:

- **No random split.** A random train/test split lets the model learn from the future. Prequential replay never does.
- **The right task and model.** The target (which person, which channel) is categorical. It is evaluated with ranking and classification metrics, not a regressor with MAPE or R².
- **Baselines.** Majority class and last channel are reported next to every channel predictor. In the thesis data about 82% of interactions were calls, so a channel accuracy has to be read against that.
- **No leakage through features.** The thesis' strongest feature, the last chosen channel, came from the same record as the target. Here every feature, including the last channel, is computed only from interactions before the target.

`--ablation` reruns the adaptive ranker with each feature held at zero, to show how much each one contributes on a given dataset.

> [!IMPORTANT]
> No results on real people exist yet for version 3. The figures in the README come from synthetic logs whose generator contains the very patterns the new features detect. Real evaluation needs research exports from a field study (`research` flavor, *Settings → Research export*).
