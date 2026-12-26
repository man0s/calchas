package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.exp
import kotlin.math.pow
import java.util.Random

/**
 * Generates SYNTHETIC communication logs for tests and pipeline smoke runs. The generator
 * encodes assumptions (Zipf popularity, daily rhythms, bursts, call-backs after missed calls,
 * redials after unanswered calls, replies to messages, a few people called at a regular interval
 * and pairs called one after the other). A method that models one of these patterns will look
 * good on it by construction: results show that code works, not how well a method works on people.
 */
class SyntheticLog(private val seed: Long = 42, private val days: Int = 120, private val contacts: Int = 40) {
    private val zone = ZoneOffset.ofHours(2)

    /** The synthetic log of participant [index]; the same index always gives the same log. */
    fun participant(index: Int): LogCsv.Participant {
        val rnd = Random(seed * 1_000 + index)
        val profiles = (0 until contacts).map { c ->
            val popularity = 1.0 / (c + 1.0).pow(1.1)
            val peaks = List(1 + rnd.nextInt(2)) { 8 + rnd.nextInt(14) }
            val weekendBias = 0.4 + rnd.nextDouble() * 1.4
            val channelMix = when (rnd.nextInt(10)) {
                in 0..5 -> doubleArrayOf(0.85, 0.03, 0.10, 0.02)
                in 6..7 -> doubleArrayOf(0.30, 0.02, 0.63, 0.05)
                else -> doubleArrayOf(0.35, 0.05, 0.05, 0.55)
            }
            // About one in eight people is called at a regular interval (every 2–7 days, ±10 %).
            val period = if (rnd.nextInt(8) == 0) (2 + rnd.nextInt(6)) * 24.0 else 0.0
            Profile("c$c", popularity, peaks, weekendBias, channelMix, period, rnd.nextDouble() * period)
        }
        // Pairs: after calling the first, the user often calls the second within half an hour.
        val follows = (0 until contacts / 8).associate { (rnd.nextInt(contacts)) to rnd.nextInt(contacts) }.filter { it.key != it.value }
        val start = Instant.parse("2026-01-05T00:00:00Z").toEpochMilli()
        val events = ArrayList<Interaction>()
        val excitation = DoubleArray(contacts)
        val dailyRate = 6.0
        for (h in 0 until days * 24) {
            val t = start + h * 3_600_000L
            val local = Instant.ofEpochMilli(t).atZone(zone)
            val weekend = local.dayOfWeek.value >= 6
            profiles.forEachIndexed { i, p ->
                if (p.period > 0 && (h - p.phase) >= 0 && ((h - p.phase) % p.period) < 1.0) {
                    val jitter = ((rnd.nextDouble() - 0.5) * 0.2 * p.period * 3_600_000).toLong()
                    events += Interaction(p.key, Channel.CALL, Direction.OUTGOING, t + jitter.coerceAtLeast(0))
                }
                val rhythm = p.peaks.sumOf { exp(-0.5 * ((local.hour - it) / 1.5).pow(2)) } + 0.02
                val lambda = dailyRate / 24 * p.popularity * rhythm * (if (weekend) p.weekendBias else 1.0) * 3 + excitation[i]
                if (rnd.nextDouble() < lambda.coerceAtMost(0.9)) {
                    val ts = t + rnd.nextInt(3_600_000)
                    val channel = pick(rnd, p.channelMix)
                    val u = rnd.nextDouble()
                    val direction = when {
                        u < 0.5 -> Direction.OUTGOING
                        u < 0.85 || channel != Channel.CALL -> Direction.INCOMING
                        else -> Direction.MISSED
                    }
                    val unanswered = direction == Direction.OUTGOING && channel == Channel.CALL && rnd.nextDouble() < 0.2
                    events += Interaction(p.key, channel, direction, ts, unanswered)
                    excitation[i] += 0.15
                    if (direction == Direction.MISSED && rnd.nextDouble() < 0.6) {
                        events += Interaction(p.key, Channel.CALL, Direction.OUTGOING, ts + rnd.nextInt(3 * 3_600_000))
                    }
                    if (unanswered && rnd.nextDouble() < 0.6) {
                        events += Interaction(p.key, Channel.CALL, Direction.OUTGOING, ts + 5 * 60_000 + rnd.nextInt(40 * 60_000))
                    }
                    if (direction == Direction.INCOMING && channel != Channel.CALL && rnd.nextDouble() < 0.5) {
                        events += Interaction(p.key, channel, Direction.OUTGOING, ts + 60_000 + rnd.nextInt(2 * 3_600_000))
                    }
                    if (direction == Direction.OUTGOING) follows[i]?.let { next ->
                        if (rnd.nextDouble() < 0.5) events += Interaction(profiles[next].key, Channel.CALL, Direction.OUTGOING, ts + 2 * 60_000 + rnd.nextInt(20 * 60_000))
                    }
                }
                excitation[i] *= 0.7
            }
        }
        return LogCsv.Participant("synthetic-$index", zone, events.sortedBy { it.timestampMillis })
    }

    /**
     * A control for [participant]: the same times, channels and directions, with the people shuffled
     * among them. Each person is contacted as often as before but at random moments, so only
     * frequency is informative and a gain from any other feature would be a mistake.
     */
    fun shuffled(index: Int): LogCsv.Participant {
        val base = participant(index)
        val people = base.log.map { it.contactKey }.shuffled(Random(seed * 31 + index))
        return base.copy(log = base.log.mapIndexed { i, e -> e.copy(contactKey = people[i]) })
    }

    /**
     * The log of participant [index] with new outcomes for all outgoing calls, to test the answer
     * model. With [timePattern] each person has hours in which they pick up (90 %) and others in
     * which they rarely do (35 %). Without it each person has one rate all day, so any advice about
     * the time is a false alarm. Who is contacted and when stays the same.
     */
    fun participantWithAnswers(index: Int, timePattern: Boolean): LogCsv.Participant {
        val base = participant(index)
        val rnd = Random(seed * 7_000 + index)
        val reachable = (0 until contacts).associate { "c$it" to (7 + rnd.nextInt(12)).let { from -> from until from + 5 + rnd.nextInt(5) } }
        val rate = (0 until contacts).associate { "c$it" to 0.5 + rnd.nextDouble() * 0.45 }
        return base.copy(log = base.log.map { e ->
            if (e.channel != Channel.CALL || e.direction != Direction.OUTGOING) return@map e
            val hour = Instant.ofEpochMilli(e.timestampMillis).atZone(zone).hour
            val p = if (!timePattern) rate.getValue(e.contactKey) else if (hour in reachable.getValue(e.contactKey)) 0.9 else 0.35
            e.copy(unanswered = rnd.nextDouble() >= p)
        })
    }

    private fun pick(rnd: Random, mix: DoubleArray): Channel {
        var u = rnd.nextDouble() * mix.sum()
        mix.forEachIndexed { i, w -> u -= w; if (u <= 0) return Channel.fromCode(i + 1) }
        return Channel.CALL
    }

    private class Profile(
        val key: String,
        val popularity: Double,
        val peaks: List<Int>,
        val weekendBias: Double,
        val channelMix: DoubleArray,
        /** Hours between regular calls, or 0. */
        val period: Double,
        val phase: Double,
    )
}
