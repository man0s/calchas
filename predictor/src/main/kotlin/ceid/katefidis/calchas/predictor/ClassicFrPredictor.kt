package ceid.katefidis.calchas.predictor

/**
 * Frequency–Recency (FR) predictor of Plessas, Stefanis, Komninos and Garofalakis (2013),
 * https://doi.org/10.4018/ijhcr.2013100104, as implemented in Calchas 2.x and described in §3.1 and
 * §4.3.2 of the 2022 thesis, kept unchanged as the reference baseline.
 *
 * frequency(c) = interactions with c / all interactions inside the frequency window.
 * recency(c)   = 1 - age(latest c) / recency window, or 0 when outside the window.
 * score(c)     = wf · frequency + (1 - wf) · recency.
 */
class ClassicFrPredictor(
    private val frequencyWindowDays: Int = 15,
    private val recencyWindowHours: Int = 12,
    private val frequencyWeight: Double = 0.5,
) : ContactPredictor {
    override val name = "FR (2013)"

    override fun rank(history: List<Interaction>, context: PredictionContext, limit: Int): List<Suggestion> {
        val now = context.nowMillis
        val byContact = indexByContact(history, now, now - frequencyWindowDays * DAY_MS)
        val total = byContact.values.sumOf { it.size }.takeIf { it > 0 } ?: return emptyList()
        val recencyWindow = recencyWindowHours * HOUR_MS
        return byContact.map { (key, events) ->
            val latest = events.first()
            val frequency = events.size.toDouble() / total
            val age = now - latest.timestampMillis
            val recency = if (age < recencyWindow) 1.0 - age.toDouble() / recencyWindow else 0.0
            Suggestion(
                contactKey = key,
                score = frequencyWeight * frequency + (1 - frequencyWeight) * recency,
                lastChannel = latest.channel,
                lastTimestampMillis = latest.timestampMillis,
            )
        }.sortedWith(compareByDescending<Suggestion> { it.score }.thenByDescending { it.lastTimestampMillis })
            .take(limit)
    }
}

/** Most recent contact first: what the system call log shows. */
class RecencyPredictor : ContactPredictor {
    override val name = "Recency"
    override fun rank(history: List<Interaction>, context: PredictionContext, limit: Int) =
        indexByContact(history, context.nowMillis, Long.MIN_VALUE).map { (k, e) ->
            Suggestion(k, e.first().timestampMillis.toDouble(), e.first().channel, e.first().timestampMillis)
        }.sortedByDescending { it.score }.take(limit)
}

/** Most frequent contact over the last [windowDays] days. */
class FrequencyPredictor(private val windowDays: Int = 30) : ContactPredictor {
    override val name = "Frequency"
    override fun rank(history: List<Interaction>, context: PredictionContext, limit: Int) =
        indexByContact(history, context.nowMillis, context.nowMillis - windowDays * DAY_MS).map { (k, e) ->
            Suggestion(k, e.size + e.first().timestampMillis / 1e15, e.first().channel, e.first().timestampMillis)
        }.sortedByDescending { it.score }.take(limit)
}

/**
 * The FR score with both windows replaced by exponential decay, to measure what the decay
 * alone changes. The half-lives give each interaction the same total weight as the original
 * windows: a uniform 15-day window has a mean age of 7.5 days, matched by a 7.5·ln 2 ≈ 5.2-day
 * half-life; a linear 12-hour ramp has an area of 6 hours, matched by a 6·ln 2 ≈ 4.2-hour half-life.
 */
class ExponentialFrPredictor(
    frequencyWindowDays: Int = 15,
    recencyWindowHours: Int = 12,
    private val frequencyWeight: Double = 0.5,
) : ContactPredictor {
    override val name = "FR, exponential"
    private val frequencyTau = frequencyWindowDays * DAY_MS / 2.0
    private val recencyTau = recencyWindowHours * HOUR_MS / 2.0

    override fun rank(history: List<Interaction>, context: PredictionContext, limit: Int): List<Suggestion> {
        val now = context.nowMillis
        val byContact = indexByContact(history, now, Long.MIN_VALUE)
        val mass = byContact.mapValues { (_, events) -> events.sumOf { kotlin.math.exp(-(now - it.timestampMillis) / frequencyTau) } }
        val total = mass.values.sum().takeIf { it > 0 } ?: return emptyList()
        return byContact.map { (key, events) ->
            val latest = events.first()
            val recency = kotlin.math.exp(-(now - latest.timestampMillis) / recencyTau)
            Suggestion(key, frequencyWeight * mass.getValue(key) / total + (1 - frequencyWeight) * recency, latest.channel, latest.timestampMillis)
        }.sortedWith(compareByDescending<Suggestion> { it.score }.thenByDescending { it.lastTimestampMillis })
            .take(limit)
    }
}
