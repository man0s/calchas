package ceid.katefidis.calchas.predictor

import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/** Estimates how likely someone is to pick up a call from the user. */
interface AnswerModel {
    val name: String
    /** The probability that [contactKey] answers a call at [context]'s time, from calls strictly before it. */
    fun probability(contactKey: String, history: List<Interaction>, context: PredictionContext): Double
}

/**
 * When to call someone. The window is in whole local hours, [fromHour] until [toHour] (exclusive,
 * at most 24), and never crosses midnight. [now] means the present moment is already a good one.
 */
data class CallAdvice(val now: Boolean, val fromHour: Int, val toHour: Int, val probability: Double)

/** The same answer rate for everyone: the baseline any model has to beat. */
class OverallAnswerRate : AnswerModel {
    override val name = "Overall rate"
    override fun probability(contactKey: String, history: List<Interaction>, context: PredictionContext): Double =
        overallRate(attempts(history, context))
}

/**
 * Answer rate by person and time of day, from the user's own past calls.
 *
 * The estimate is hierarchical. The rate of a person starts from the user's overall rate, and the
 * rate at an hour starts from the rate of the person, with [priorCalls] and [priorAtHour]
 * pseudo-calls. With little evidence the estimate therefore stays close to the more general one. Calls count less with
 * age, with distance from the hour in question, and when one is on a weekday and the other is not.
 *
 * With [useTime] off only the person's overall rate is used, which shows what the time of day adds.
 */
class AnswerPredictor(
    private val halfLifeDays: Double = 30.0,
    private val hourSigma: Double = 1.5,
    private val otherDayType: Double = 0.3,
    private val priorCalls: Double = 2.0,
    private val useTime: Boolean = true,
    private val priorAtHour: Double = 4.0,
    private val minZ: Double = 1.5,
) : AnswerModel {
    override val name = if (useTime) "Person and time" else "Person rate"

    override fun probability(contactKey: String, history: List<Interaction>, context: PredictionContext): Double {
        val all = attempts(history, context)
        val own = all.filter { it.key == contactKey }
        val person = personRate(own, overallRate(all))
        val t = context.now.atZone(context.zone)
        return if (useTime) atHour(own, person, t.hour + t.minute / 60.0, t.dayOfWeek.value >= 6).rate else person
    }

    /**
     * Advice for calling [contactKey] on a day like today, or null when the calls so far do not
     * clearly show a better or worse time. Silence is the normal case: it takes [MIN_CALLS] calls,
     * [MIN_UNANSWERED] of them unanswered, a difference of [MIN_GAIN] that remains after smoothing,
     * and a window whose answer rate lies [minZ] standard errors above that of the other hours.
     */
    fun advice(contactKey: String, history: List<Interaction>, context: PredictionContext): CallAdvice? {
        val all = attempts(history, context)
        val own = all.filter { it.key == contactKey }
        if (own.size < MIN_CALLS || own.count { !it.answered } < MIN_UNANSWERED) return null
        val person = personRate(own, overallRate(all))
        val t = context.now.atZone(context.zone)
        val weekend = t.dayOfWeek.value >= 6
        // An hour is judged at its middle, and only where the user has really called.
        val hours = (0..23).map { atHour(own, person, it + 0.5, weekend) }
        val best = hours.indices.filter { hours[it].evidence >= MIN_EVIDENCE }.maxByOrNull { hours[it].rate } ?: return null
        val worst = hours.filter { it.evidence >= MIN_EVIDENCE }.minOf { it.rate }
        if (hours[best].rate - worst < MIN_GAIN) return null
        fun good(h: Int) = h in 0..23 && hours[h].evidence >= MIN_EVIDENCE && hours[h].rate >= hours[best].rate - TOLERANCE
        var from = best
        var to = best + 1
        while (to - from < MAX_WINDOW && (good(from - 1) || good(to))) {
            if (good(to) && (!good(from - 1) || hours[to].rate >= hours[from - 1].rate)) to++ else from--
        }
        if (separation(own, from, to, weekend) < minZ) return null
        val now = atHour(own, person, t.hour + t.minute / 60.0, weekend)
        return when {
            t.hour in from until to -> CallAdvice(true, from, to, now.rate)
            hours[best].rate - now.rate >= MIN_GAIN -> CallAdvice(false, from, to, hours[best].rate)
            else -> null
        }
    }

    private fun personRate(own: List<Attempt>, overall: Double): Double {
        val n = own.sumOf { decay(it) }
        return (own.sumOf { if (it.answered) decay(it) else 0.0 } + priorCalls * overall) / (n + priorCalls)
    }

    /** The answer [rate] at one hour and the weight of the calls near it, the [evidence]. */
    private class Estimate(val rate: Double, val evidence: Double)

    private fun atHour(own: List<Attempt>, person: Double, hour: Double, weekend: Boolean): Estimate {
        var n = 0.0
        var answered = 0.0
        for (a in own) {
            val d = abs(a.hour - hour).let { min(it, 24 - it) } / hourSigma
            val w = decay(a) * exp(-0.5 * d * d) * (if (a.weekend == weekend) 1.0 else otherDayType)
            n += w
            if (a.answered) answered += w
        }
        return Estimate((answered + priorAtHour * person) / (n + priorAtHour), n)
    }

    /** How many standard errors the answer rate inside the window lies above the rate outside it. */
    private fun separation(own: List<Attempt>, from: Int, to: Int, weekend: Boolean): Double {
        fun weight(a: Attempt) = decay(a) * (if (a.weekend == weekend) 1.0 else otherDayType)
        val (inside, outside) = own.partition { it.hour >= from && it.hour < to }
        val n1 = inside.sumOf(::weight)
        val n2 = outside.sumOf(::weight)
        if (n1 == 0.0 || n2 == 0.0) return 0.0
        val y1 = inside.sumOf { if (it.answered) weight(it) else 0.0 }
        val y2 = outside.sumOf { if (it.answered) weight(it) else 0.0 }
        val pooled = (y1 + y2) / (n1 + n2)
        return (y1 / n1 - y2 / n2) / sqrt((pooled * (1 - pooled) * (1 / n1 + 1 / n2)).coerceAtLeast(1e-9))
    }

    private fun decay(a: Attempt) = exp(-a.ageDays * ln(2.0) / halfLifeDays)

    companion object {
        const val MIN_CALLS = 8
        const val MIN_UNANSWERED = 2
        const val MIN_EVIDENCE = 2.5
        const val MIN_GAIN = 0.2
        private const val TOLERANCE = 0.07
        private const val MAX_WINDOW = 4
    }
}

/** One call the user made, with what matters for the answer rate. */
internal class Attempt(val key: String, val answered: Boolean, val hour: Double, val weekend: Boolean, val ageDays: Double)

/**
 * The calls the user made before now. Trying again within [RETRY_MS] of an unanswered call, again
 * without an answer, is one situation and not several, so it counts once.
 */
internal fun attempts(history: List<Interaction>, context: PredictionContext): List<Attempt> {
    val lastUnanswered = HashMap<String, Long>()
    return history.filter { it.channel == Channel.CALL && it.direction == Direction.OUTGOING && it.timestampMillis < context.nowMillis }
        .sortedBy { it.timestampMillis }
        .mapNotNull { i ->
            if (i.unanswered) {
                val previous = lastUnanswered.put(i.contactKey, i.timestampMillis)
                if (previous != null && i.timestampMillis - previous <= RETRY_MS) return@mapNotNull null
            }
            val t = Instant.ofEpochMilli(i.timestampMillis).atZone(context.zone)
            Attempt(i.contactKey, !i.unanswered, t.hour + t.minute / 60.0, t.dayOfWeek.value >= 6, (context.nowMillis - i.timestampMillis) / DAY_MS.toDouble())
        }
}

/** The share of calls answered, starting from four in five before there are any. */
internal fun overallRate(all: List<Attempt>): Double = (all.count { it.answered } + 4.0) / (all.size + 5.0)

private const val RETRY_MS = 15 * 60_000L
