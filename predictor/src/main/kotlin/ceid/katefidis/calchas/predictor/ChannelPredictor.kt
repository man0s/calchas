package ceid.katefidis.calchas.predictor

import java.time.Instant
import kotlin.math.exp
import kotlin.math.ln

/** Predicts the channel the user will use with a given contact. */
interface ChannelPredictor {
    val name: String
    /** The most likely channel for [contactKey] at [context]'s time. */
    fun predict(contactKey: String, history: List<Interaction>, context: PredictionContext): Channel
}

/** Always the most common channel overall. Equivalent to the majority-class baseline. */
class MajorityChannelPredictor : ChannelPredictor {
    override val name = "Majority class"
    override fun predict(contactKey: String, history: List<Interaction>, context: PredictionContext): Channel =
        history.filter { it.timestampMillis < context.nowMillis }
            .groupingBy { it.channel }.eachCount().maxByOrNull { it.value }?.key ?: Channel.CALL
}

/** The channel last used with this contact; the thesis' strongest feature (last_chosen_channel). */
class LastChannelPredictor : ChannelPredictor {
    override val name = "Last channel"
    private val fallback = MajorityChannelPredictor()
    override fun predict(contactKey: String, history: List<Interaction>, context: PredictionContext): Channel =
        history.filter { it.contactKey == contactKey && it.timestampMillis < context.nowMillis }
            .maxByOrNull { it.timestampMillis }?.channel ?: fallback.predict(contactKey, history, context)
}

/**
 * Recency-weighted channel distribution per contact, boosted at the same time of day and
 * smoothed toward the user's overall channel mix.
 */
class DecayedChannelPredictor(
    private val halfLifeDays: Double = 14.0,
    private val hourBoost: Double = 1.0,
    private val priorStrength: Double = 0.5,
) : ChannelPredictor {
    override val name = "Decayed channel mix"

    /** The probability of each channel for [contactKey], summing to 1. */
    fun distribution(contactKey: String, history: List<Interaction>, context: PredictionContext): Map<Channel, Double> {
        val now = context.nowMillis
        val tau = halfLifeDays * DAY_MS / ln(2.0)
        val nowHour = Instant.ofEpochMilli(now).atZone(context.zone).hour
        val global = HashMap<Channel, Double>()
        val own = HashMap<Channel, Double>()
        for (e in history) {
            if (e.timestampMillis >= now) continue
            global.merge(e.channel, 1.0, Double::plus)
            if (e.contactKey != contactKey) continue
            val hour = Instant.ofEpochMilli(e.timestampMillis).atZone(context.zone).hour
            val w = exp(-(now - e.timestampMillis) / tau) * (if (circularHourDistance(hour, nowHour) <= 1) 1 + hourBoost else 1.0)
            own.merge(e.channel, w, Double::plus)
        }
        val globalTotal = global.values.sum().takeIf { it > 0 } ?: return mapOf(Channel.CALL to 1.0)
        val scores = Channel.entries.associateWith { ch ->
            (own[ch] ?: 0.0) + priorStrength * (global[ch] ?: 0.0) / globalTotal
        }
        val total = scores.values.sum()
        return scores.mapValues { it.value / total }
    }

    override fun predict(contactKey: String, history: List<Interaction>, context: PredictionContext): Channel =
        distribution(contactKey, history, context).maxBy { it.value }.key
}
