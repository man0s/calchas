package ceid.katefidis.calchas.predictor

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Features of one candidate contact at prediction time. All values lie in [0, 1] so the
 * learned weights stay comparable and readable. Every count is an exponentially decayed
 * count: an interaction's weight halves every half-life instead of dropping from 1 to 0
 * at the edge of a window, so there are no cliffs and the state updates in O(1).
 */
enum class Feature(val label: String) {
    FREQUENCY("Share of interactions, 14-day half-life"),
    VOLUME("Log decayed interaction count"),
    DECAY_HOUR("Recency, 1 h half-life"),
    DECAY_DAY("Recency, 1 day half-life"),
    DECAY_WEEK("Recency, 1 week half-life"),
    HOUR_AFFINITY("Same time of day"),
    DAYTYPE_AFFINITY("Same weekday/weekend"),
    WEEKDAY_AFFINITY("Same day of the week"),
    OUTGOING_SHARE("Share initiated by the user"),
    UNRETURNED_MISSED("Unreturned missed call"),
    UNREPLIED_MESSAGE("Unanswered incoming message"),
    REDIAL("Own call not answered"),
    RHYTHM_DUE("Due by the usual interval"),
    SEQUENCE("Usually contacted right after the previous person"),
}

/** Why a person is suggested: the feature that sets them apart most from the other candidates. */
enum class Reason { MISSED_CALL, UNREPLIED_MESSAGE, REDIAL, USUAL_TIME, USUAL_DAY, DUE, AFTER_PREVIOUS, RECENT, FREQUENT }

/** The [Reason] a feature stands for in explanations, if any. */
internal val Feature.reason: Reason?
    get() = when (this) {
        Feature.UNRETURNED_MISSED -> Reason.MISSED_CALL
        Feature.UNREPLIED_MESSAGE -> Reason.UNREPLIED_MESSAGE
        Feature.REDIAL -> Reason.REDIAL
        Feature.HOUR_AFFINITY -> Reason.USUAL_TIME
        Feature.DAYTYPE_AFFINITY, Feature.WEEKDAY_AFFINITY -> Reason.USUAL_DAY
        Feature.RHYTHM_DUE -> Reason.DUE
        Feature.SEQUENCE -> Reason.AFTER_PREVIOUS
        Feature.DECAY_HOUR, Feature.DECAY_DAY, Feature.DECAY_WEEK -> Reason.RECENT
        Feature.FREQUENCY, Feature.VOLUME -> Reason.FREQUENT
        Feature.OUTGOING_SHARE -> null
    }

/** Half-lives of the decayed counts, in milliseconds. */
object HalfLife {
    const val HOUR = HOUR_MS
    const val DAY = DAY_MS
    const val WEEK = 7 * DAY_MS
    const val FREQUENCY = 14 * DAY_MS
    const val RHYTHM = 30 * DAY_MS
}

/** The time constant of an exponential decay with the given half-life: e^(-t/tau) halves every half-life. */
internal fun tau(halfLifeMs: Long) = halfLifeMs / ln(2.0)

/**
 * Exponentially decayed counts per contact, kept up to date one interaction at a time.
 *
 * Each accumulator is stored as its value at the contact's reference time: a newer interaction
 * first decays everything to its own time and then adds 1; an older one (out of order) adds its
 * already-decayed weight. Both give the same counts, so ingestion order does not matter for them.
 * Rhythm and sequence need time order and are updated only by interactions newer than everything
 * seen so far. Hours and weekdays are taken in [zone].
 */
class FeatureState(val zone: ZoneId) {
    /** The decayed counts and rhythm of one contact. */
    internal class ContactState(val key: String) {
        var ref = Long.MIN_VALUE
        /** Decayed counts with half-lives HOUR, DAY, WEEK, FREQUENCY. */
        val mass = DoubleArray(4)
        var outgoing = 0.0 // FREQUENCY half-life
        val hours = DoubleArray(24) // RHYTHM half-life
        val weekdays = DoubleArray(7) // RHYTHM half-life
        var latest: Interaction? = null
        // Rhythm: sessions are interactions more than SESSION_GAP apart; log-gaps tracked by EWMA.
        var sessionStart = Long.MIN_VALUE
        var lastEvent = Long.MIN_VALUE
        var gapMean = 0.0
        var gapVar = 0.0
        var gaps = 0
    }

    private val taus = longArrayOf(HalfLife.HOUR, HalfLife.DAY, HalfLife.WEEK, HalfLife.FREQUENCY).map(::tau).toDoubleArray()
    private val frequencyTau = tau(HalfLife.FREQUENCY)
    private val rhythmTau = tau(HalfLife.RHYTHM)

    internal val contacts = HashMap<String, ContactState>()
    private val seen = HashSet<Interaction>()

    // Global decayed total for the frequency share, at reference time totalRef.
    private var total = 0.0
    private var totalRef = Long.MIN_VALUE

    // Sequence: decayed counts of "contacted b within SEQUENCE_WINDOW after a", per a.
    private val transitions = HashMap<String, HashMap<String, Double>>()
    private val transitionRef = HashMap<String, Long>()
    private var lastOutgoing: Interaction? = null
    private var newest = Long.MIN_VALUE

    /** Interactions currently remembered by the duplicate filter. */
    val size: Int get() = seen.size

    /**
     * Adds the interactions not seen before, oldest first. [before] runs for each new interaction
     * just before it is added, while the state holds only what preceded it: the hook for learning.
     */
    fun ingest(history: Collection<Interaction>, before: ((Interaction) -> Unit)? = null): Int {
        val fresh = history.filter { it !in seen }.sortedBy { it.timestampMillis }
        for (e in fresh) {
            before?.invoke(e)
            add(e)
        }
        return fresh.size
    }

    /** Forgets interactions older than [cutoff] from the duplicate filter; their decayed counts stay. */
    fun prune(cutoff: Long) {
        seen.removeAll { it.timestampMillis < cutoff }
    }

    private fun add(e: Interaction) {
        seen += e
        val t = e.timestampMillis
        val c = contacts.getOrPut(e.contactKey) { ContactState(e.contactKey) }
        val inOrder = t >= newest
        newest = max(newest, t)

        if (c.ref == Long.MIN_VALUE) c.ref = t
        val rhythmWeight: Double
        val frequencyWeight: Double
        if (t >= c.ref) {
            val dt = (t - c.ref).toDouble()
            for (k in c.mass.indices) c.mass[k] = c.mass[k] * exp(-dt / taus[k]) + 1.0
            c.outgoing *= exp(-dt / frequencyTau)
            val r = exp(-dt / rhythmTau)
            for (h in c.hours.indices) c.hours[h] *= r
            for (d in c.weekdays.indices) c.weekdays[d] *= r
            c.ref = t
            rhythmWeight = 1.0
            frequencyWeight = 1.0
        } else {
            val dt = (c.ref - t).toDouble()
            for (k in c.mass.indices) c.mass[k] += exp(-dt / taus[k])
            rhythmWeight = exp(-dt / rhythmTau)
            frequencyWeight = exp(-dt / frequencyTau)
        }
        if (e.direction == Direction.OUTGOING) c.outgoing += frequencyWeight
        val local = Instant.ofEpochMilli(t).atZone(zone)
        c.hours[local.hour] += rhythmWeight
        c.weekdays[local.dayOfWeek.value - 1] += rhythmWeight
        if (c.latest.let { it == null || t >= it.timestampMillis }) c.latest = e

        if (totalRef == Long.MIN_VALUE) totalRef = t
        if (t >= totalRef) {
            total = total * exp(-(t - totalRef) / frequencyTau) + 1.0
            totalRef = t
        } else {
            total += exp(-(totalRef - t) / frequencyTau)
        }

        if (!inOrder) return

        // Rhythm: the gap between the starts of consecutive sessions, on a log scale.
        if (c.sessionStart == Long.MIN_VALUE) {
            c.sessionStart = t
        } else if (t - c.lastEvent > SESSION_GAP_MS) {
            val g = ln((t - c.sessionStart).toDouble())
            if (c.gaps == 0) c.gapMean = g
            val d = g - c.gapMean
            c.gapMean += GAP_ALPHA * d
            c.gapVar = (1 - GAP_ALPHA) * (c.gapVar + GAP_ALPHA * d * d)
            c.gaps++
            c.sessionStart = t
        }
        c.lastEvent = t

        // Sequence: who the user contacts right after whom.
        if (e.direction == Direction.OUTGOING) {
            val prev = lastOutgoing
            if (prev != null && prev.contactKey != e.contactKey && t - prev.timestampMillis <= SEQUENCE_WINDOW_MS) {
                val row = transitions.getOrPut(prev.contactKey) { HashMap() }
                val decay = exp(-(t - (transitionRef[prev.contactKey] ?: t)) / rhythmTau)
                row.replaceAll { _, v -> v * decay }
                row.merge(e.contactKey, 1.0, Double::plus)
                transitionRef[prev.contactKey] = t
            }
            lastOutgoing = e
        }
    }

    /** Contacts heard from within [CANDIDATE_DAYS] days before [now]. */
    internal fun candidates(now: Long): List<ContactState> = contacts.values.filter { c ->
        val t = c.latest?.timestampMillis ?: return@filter false
        t < now && now - t <= CANDIDATE_DAYS * DAY_MS
    }

    /** Feature vectors for [candidates] at [now], in the same order. */
    internal fun features(candidates: List<ContactState>, now: Long): List<DoubleArray> {
        if (candidates.isEmpty()) return emptyList()
        val nowLocal = Instant.ofEpochMilli(now).atZone(zone)
        val hour = nowLocal.hour
        val weekday = nowLocal.dayOfWeek.value - 1
        val weekend = nowLocal.dayOfWeek.isWeekend()
        val totalNow = total * exp(-(now - totalRef).coerceAtLeast(0) / frequencyTau)
        val frequencyMass = candidates.map { it.mass[3] * exp(-(now - it.ref).coerceAtLeast(0) / taus[3]) }
        val maxMass = frequencyMass.max()

        // Sequence context: the last person the user contacted, if that was a moment ago.
        val prev = lastOutgoing?.takeIf { now - it.timestampMillis in 0..SEQUENCE_WINDOW_MS }
        val row = prev?.let { transitions[it.contactKey] }
        val rowDecay = prev?.let { exp(-(now - (transitionRef[it.contactKey] ?: now)).coerceAtLeast(0) / rhythmTau) } ?: 0.0
        val rowTotal = (row?.values?.sum() ?: 0.0) * rowDecay
        val freshness = prev?.let { exp(-(now - it.timestampMillis).toDouble() / (SEQUENCE_WINDOW_MS / 2)) } ?: 0.0

        return candidates.mapIndexed { i, c ->
            val x = DoubleArray(Feature.entries.size)
            val dt = (now - c.ref).coerceAtLeast(0).toDouble()
            val mass = frequencyMass[i]
            x[Feature.FREQUENCY.ordinal] = if (totalNow > 0) min(1.0, mass / totalNow) else 0.0
            x[Feature.VOLUME.ordinal] = if (maxMass > 0) ln(1.0 + mass) / ln(1.0 + maxMass) else 0.0
            x[Feature.DECAY_HOUR.ordinal] = 1.0 - exp(-c.mass[0] * exp(-dt / taus[0]))
            x[Feature.DECAY_DAY.ordinal] = 1.0 - exp(-c.mass[1] * exp(-dt / taus[1]))
            x[Feature.DECAY_WEEK.ordinal] = 1.0 - exp(-c.mass[2] * exp(-dt / taus[2]))

            // Shares do not change with the common decay factor, so the stored bins are used as they are.
            val n = c.hours.sum()
            val nearHour = c.hours[(hour + 23) % 24] + c.hours[hour] + c.hours[(hour + 1) % 24]
            x[Feature.HOUR_AFFINITY.ordinal] = smoothedLift(nearHour, n, 3 / 24.0)
            val weekendMass = c.weekdays[5] + c.weekdays[6]
            x[Feature.DAYTYPE_AFFINITY.ordinal] =
                if (weekend) smoothedLift(weekendMass, n, 2 / 7.0) else smoothedLift(n - weekendMass, n, 5 / 7.0)
            x[Feature.WEEKDAY_AFFINITY.ordinal] = smoothedLift(c.weekdays[weekday], n, 1 / 7.0)
            x[Feature.OUTGOING_SHARE.ordinal] = if (c.mass[3] > 0) min(1.0, c.outgoing / c.mass[3]) else 0.0

            val latest = c.latest!!
            val age = (now - latest.timestampMillis).toDouble()
            x[Feature.UNRETURNED_MISSED.ordinal] =
                if (latest.direction == Direction.MISSED && age < DAY_MS) exp(-age / (6 * HOUR_MS)) else 0.0
            x[Feature.UNREPLIED_MESSAGE.ordinal] =
                if (latest.direction == Direction.INCOMING && latest.channel != Channel.CALL && age < DAY_MS) exp(-age / (3 * HOUR_MS)) else 0.0
            x[Feature.REDIAL.ordinal] =
                if (latest.direction == Direction.OUTGOING && latest.unanswered && age < 6 * HOUR_MS) exp(-age / HOUR_MS) else 0.0

            x[Feature.RHYTHM_DUE.ordinal] = if (c.gaps >= MIN_GAPS && age > SESSION_GAP_MS) {
                val z = (ln(age) - c.gapMean) / max(sqrt(c.gapVar), MIN_LOG_SD)
                exp(-0.5 * z * z)
            } else 0.0

            x[Feature.SEQUENCE.ordinal] =
                if (row != null && prev!!.contactKey != c.key) freshness * (row[c.key] ?: 0.0) * rowDecay / (rowTotal + 1.0) else 0.0
            x
        }
    }

    private fun smoothedLift(matches: Double, n: Double, prior: Double, strength: Double = 3.0): Double {
        val share = (matches + strength * prior) / (n + strength)
        return min(1.0, share / (2 * prior)).coerceAtLeast(0.0)
    }

    companion object {
        const val CANDIDATE_DAYS = 90L
        const val SESSION_GAP_MS = 2 * HOUR_MS
        const val SEQUENCE_WINDOW_MS = 30 * 60_000L
        private const val GAP_ALPHA = 0.3
        private const val MIN_GAPS = 3
        private const val MIN_LOG_SD = 0.35
    }
}

/** Saturday or Sunday. */
internal fun DayOfWeek.isWeekend() = this == DayOfWeek.SATURDAY || this == DayOfWeek.SUNDAY

/** Distance between two hours of the day on a 24-hour clock (23 and 1 are 2 apart). */
internal fun circularHourDistance(a: Int, b: Int): Int {
    val d = abs(a - b)
    return min(d, 24 - d)
}
