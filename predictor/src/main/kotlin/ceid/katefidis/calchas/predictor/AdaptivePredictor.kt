package ceid.katefidis.calchas.predictor

import java.time.ZoneId
import kotlin.math.exp

/**
 * Linear ranker over [Feature]s that learns on the device from every outgoing interaction.
 *
 * score(c) = w · x(c). The features come from a [FeatureState] of exponentially decayed counts
 * that is updated one interaction at a time, so a refresh costs O(new interactions + candidates)
 * instead of a rescan of the whole history.
 *
 * Learning: each outgoing interaction newer than [learnedUntil] is a training example, scored
 * from the state just before it (nothing later is visible). The weights take one gradient step
 * on the softmax (listwise) log-likelihood of the person contacted among all candidates, with L2
 * shrinkage toward [prior]. A new install therefore starts from a sensible fixed heuristic, trains
 * at once on the history already on the phone and then follows the user's habits as they change.
 */
class AdaptivePredictor(
    weights: DoubleArray? = null,
    learnedUntil: Long = Long.MIN_VALUE,
    private val learningRate: Double = 0.05,
    private val l2: Double = 0.01,
    val learning: Boolean = true,
    /** Features held at zero, for ablation studies. */
    private val disabled: Set<Feature> = emptySet(),
    override val name: String = when {
        disabled.isNotEmpty() -> "Adaptive without " + disabled.joinToString { it.name.lowercase() }
        learning -> "Adaptive (online)"
        else -> "Adaptive (prior)"
    },
) : ContactPredictor {

    val weights: DoubleArray = (weights ?: prior).copyOf().also {
        require(it.size == Feature.entries.size) { "Expected ${Feature.entries.size} weights, got ${it.size}" }
    }

    /** Timestamp of the newest interaction learned from; persisted with the weights. */
    var learnedUntil: Long = learnedUntil
        private set

    var updates: Long = 0
        private set

    private var state: FeatureState? = null

    /**
     * Brings the feature state up to date with [history] (interactions already seen are skipped)
     * and learns from the new outgoing ones. Returns the number of learning steps taken.
     */
    fun ingest(history: Collection<Interaction>, zone: ZoneId): Int {
        // Someone who left the history (saved as a contact, calls deleted, a source turned off) must not
        // stay a candidate: start over from the history, which keeps the weights.
        val people = history.mapTo(HashSet()) { it.contactKey }
        val s = state?.takeIf { it.zone == zone && people.containsAll(it.contacts.keys) } ?: FeatureState(zone).also { state = it }
        var steps = 0
        s.ingest(history) { e ->
            if (learning && e.direction == Direction.OUTGOING && e.timestampMillis > learnedUntil) {
                if (learn(s, e.contactKey, e.timestampMillis)) steps++
                learnedUntil = e.timestampMillis
            }
        }
        s.prune(history.minOfOrNull { it.timestampMillis } ?: Long.MIN_VALUE)
        updates += steps
        return steps
    }

    override fun rank(history: List<Interaction>, context: PredictionContext, limit: Int): List<Suggestion> {
        ingest(history.filter { it.timestampMillis < context.nowMillis }, context.zone)
        return scoreAll(context.nowMillis).sortedWith(
            compareByDescending<Suggestion> { it.score }.thenByDescending { it.lastTimestampMillis },
        ).take(limit)
    }

    private fun featureMatrix(s: FeatureState, now: Long): Pair<List<FeatureState.ContactState>, List<DoubleArray>> {
        val candidates = s.candidates(now)
        val xs = s.features(candidates, now)
        if (disabled.isNotEmpty()) xs.forEach { x -> disabled.forEach { x[it.ordinal] = 0.0 } }
        return candidates to xs
    }

    private fun scoreAll(now: Long): List<Suggestion> {
        val s = state ?: return emptyList()
        val (candidates, xs) = featureMatrix(s, now)
        if (candidates.isEmpty()) return emptyList()
        // What sets a person apart: their feature value above the candidates' average, times its weight.
        val mean = DoubleArray(weights.size).also { m -> xs.forEach { x -> for (j in x.indices) m[j] += x[j] / xs.size } }
        return candidates.mapIndexed { i, c ->
            val x = xs[i]
            val reason = Feature.entries
                .filter { it.reason != null && weights[it.ordinal] > 0 }
                .maxByOrNull { weights[it.ordinal] * (x[it.ordinal] - mean[it.ordinal]) }
                ?.takeIf { weights[it.ordinal] * (x[it.ordinal] - mean[it.ordinal]) > REASON_THRESHOLD }
                ?.reason
            val latest = c.latest!!
            Suggestion(c.key, dot(weights, x), latest.channel, latest.timestampMillis, x, reason)
        }
    }

    /** One softmax gradient step toward [chosenKey] being contacted at [now]. */
    private fun learn(s: FeatureState, chosenKey: String, now: Long): Boolean {
        val (candidates, xs) = featureMatrix(s, now)
        if (candidates.size < 2) return false
        val index = candidates.indexOfFirst { it.key == chosenKey }
        // Someone new (or not heard from in months) has no history: an all-zero feature vector.
        val all = if (index >= 0) xs else xs + DoubleArray(weights.size)
        val chosen = all[if (index >= 0) index else all.lastIndex]

        val scores = all.map { dot(weights, it) }
        val maxScore = scores.max()
        val expScores = scores.map { exp(it - maxScore) }
        val z = expScores.sum()
        val expected = DoubleArray(weights.size)
        all.forEachIndexed { i, x ->
            val p = expScores[i] / z
            for (j in x.indices) expected[j] += p * x[j]
        }
        for (j in weights.indices) {
            val gradient = chosen[j] - expected[j] - l2 * (weights[j] - prior[j])
            weights[j] = (weights[j] + learningRate * gradient).coerceIn(-10.0, 10.0)
        }
        return true
    }

    companion object {
        private const val REASON_THRESHOLD = 0.15

        /** Hand-set starting weights, in [Feature] order. */
        val prior = doubleArrayOf(
            2.0, // FREQUENCY
            1.0, // VOLUME
            1.5, // DECAY_HOUR
            1.5, // DECAY_DAY
            1.0, // DECAY_WEEK
            1.0, // HOUR_AFFINITY
            0.5, // DAYTYPE_AFFINITY
            0.5, // WEEKDAY_AFFINITY
            0.5, // OUTGOING_SHARE
            4.0, // UNRETURNED_MISSED
            2.0, // UNREPLIED_MESSAGE
            5.0, // REDIAL
            1.0, // RHYTHM_DUE
            2.0, // SEQUENCE
        )

        fun encode(weights: DoubleArray): String = weights.joinToString(",")

        /** Null for missing or outdated weights (e.g. from a version with other features): learning starts over. */
        fun decode(value: String?): DoubleArray? =
            value?.split(',')?.mapNotNull { it.toDoubleOrNull() }?.toDoubleArray()?.takeIf { it.size == prior.size }
    }
}

/** Dot product of two equally long vectors. */
internal fun dot(a: DoubleArray, b: DoubleArray): Double {
    var s = 0.0
    for (i in a.indices) s += a[i] * b[i]
    return s
}
