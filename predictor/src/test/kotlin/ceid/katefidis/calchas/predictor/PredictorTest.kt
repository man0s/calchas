package ceid.katefidis.calchas.predictor

import ceid.katefidis.calchas.predictor.eval.ClassificationMetrics
import ceid.katefidis.calchas.predictor.eval.LogCsv
import ceid.katefidis.calchas.predictor.eval.RankingMetrics
import ceid.katefidis.calchas.predictor.eval.Replay
import ceid.katefidis.calchas.predictor.eval.SyntheticLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

class PredictorTest {
    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-03-10T12:00:00Z").toEpochMilli()
    private fun at(hoursAgo: Double, key: String, ch: Channel = Channel.CALL, dir: Direction = Direction.OUTGOING) =
        Interaction(key, ch, dir, now - (hoursAgo * HOUR_MS).toLong())
    private val ctx = PredictionContext(now, zone)

    @Test
    fun `classic FR reproduces the thesis formula`() {
        // 4 interactions in the window: A three times (latest 3 h ago), B once (latest 1 h ago).
        val history = listOf(at(3.0, "A"), at(30.0, "A"), at(50.0, "A"), at(1.0, "B"))
        val ranked = ClassicFrPredictor(frequencyWindowDays = 15, recencyWindowHours = 12, frequencyWeight = 0.5)
            .rank(history, ctx, 8)
        val a = ranked.first { it.contactKey == "A" }.score
        val b = ranked.first { it.contactKey == "B" }.score
        assertEquals(0.5 * 0.75 + 0.5 * (1 - 3.0 / 12), a, 1e-9)
        assertEquals(0.5 * 0.25 + 0.5 * (1 - 1.0 / 12), b, 1e-9)
        assertEquals(listOf("A", "B"), ranked.map { it.contactKey })
    }

    @Test
    fun `future events never leak into a prediction`() {
        val history = listOf(at(2.0, "A"), at(-1.0, "FUTURE"))
        listOf(ClassicFrPredictor(), AdaptivePredictor(), RecencyPredictor(), FrequencyPredictor()).forEach { p ->
            assertTrue(p.name, p.rank(history, ctx, 8).none { it.contactKey == "FUTURE" })
        }
    }

    @Test
    fun `features stay inside the unit interval`() {
        val history = (1..200).map { at(it * 1.7, "c${it % 7}", dir = Direction.entries[it % 3]) }
        val state = FeatureState(zone).apply { ingest(history) }
        state.features(state.candidates(now), now).forEach { x ->
            x.forEachIndexed { i, v -> assertTrue("${Feature.entries[i]} = $v", v in 0.0..1.0) }
        }
    }

    @Test
    fun `decayed counts do not depend on the order interactions arrive in`() {
        val history = (1..60).map { at(it * 3.3, "c${it % 5}") }
        val inOrder = FeatureState(zone).apply { ingest(history) }
        val shuffled = FeatureState(zone).apply { history.shuffled(java.util.Random(1)).chunked(7).forEach { ingest(it) } }
        val a = inOrder.features(inOrder.candidates(now).sortedBy { it.key }, now)
        val b = shuffled.features(shuffled.candidates(now).sortedBy { it.key }, now)
        a.zip(b).forEach { (x, y) ->
            listOf(Feature.FREQUENCY, Feature.VOLUME, Feature.DECAY_HOUR, Feature.DECAY_DAY, Feature.DECAY_WEEK, Feature.HOUR_AFFINITY, Feature.WEEKDAY_AFFINITY)
                .forEach { f -> assertEquals(f.name, x[f.ordinal], y[f.ordinal], 1e-9) }
        }
    }

    @Test
    fun `ingesting the same history twice changes nothing`() {
        val history = (1..30).map { at(it * 5.0, "c${it % 4}") }
        val state = FeatureState(zone)
        assertEquals(30, state.ingest(history))
        assertEquals(0, state.ingest(history))
    }

    @Test
    fun `a person called at a regular interval becomes due`() {
        // Called every 72 hours for a month; the last call was 72 hours ago.
        val history = (1..10).map { at(it * 72.0, "Weekly") } + (1..40).map { at(it * 7.0 + 1, "Other${it % 4}") }
        val state = FeatureState(zone).apply { ingest(history) }
        val weekly = state.features(state.candidates(now), now)[state.candidates(now).indexOfFirst { it.key == "Weekly" }]
        assertTrue(weekly[Feature.RHYTHM_DUE.ordinal] > 0.8)
    }

    @Test
    fun `the person usually contacted next gets the sequence feature`() {
        val history = (1..10).flatMap { d -> listOf(at(d * 24.0, "First"), at(d * 24.0 - 0.2, "Second")) } +
            at(0.1, "First") + (1..20).map { at(it * 11.0, "Other${it % 3}") }
        val state = FeatureState(zone).apply { ingest(history) }
        val c = state.candidates(now)
        val x = state.features(c, now)
        assertTrue(x[c.indexOfFirst { it.key == "Second" }][Feature.SEQUENCE.ordinal] > 0.3)
        assertEquals(0.0, x[c.indexOfFirst { it.key == "Other1" }][Feature.SEQUENCE.ordinal], 1e-12)
    }

    @Test
    fun `an unanswered own call suggests a redial with a reason`() {
        val history = (1..20).map { at(it * 3.0, "Frequent") } + Interaction("Busy", Channel.CALL, Direction.OUTGOING, now - 10 * 60_000L, unanswered = true)
        val top = AdaptivePredictor(learning = false).rank(history, ctx, 2).first()
        assertEquals("Busy", top.contactKey)
        assertEquals(Reason.REDIAL, top.reason)
    }

    @Test
    fun `an unreturned missed call is boosted`() {
        val history = (1..10).map { at(it * 5.0, "Frequent") } + at(0.5, "Caller", dir = Direction.MISSED)
        assertEquals("Caller", AdaptivePredictor(learning = false).rank(history, ctx, 2).first().contactKey)
    }

    @Test
    fun `learning from the log moves weights toward the user's habits`() {
        val p = AdaptivePredictor()
        val before = p.weights[Feature.HOUR_AFFINITY.ordinal]
        // Every day the user calls "Noon" at noon and "Busy" twice in the evening.
        val history = (1..20).flatMap { d -> listOf(at(d * 24.0, "Noon"), at(d * 24.0 - 6, "Busy"), at(d * 24.0 - 7, "Busy")) }
        val steps = p.ingest(history, zone)
        assertTrue(p.weights[Feature.HOUR_AFFINITY.ordinal] > before)
        assertEquals("Noon", p.rank(history, ctx, 1).first().contactKey)
        assertTrue(steps > 40)
        // Already learned: ingesting the same history again takes no new steps.
        assertEquals(0, p.ingest(history, zone))
    }

    @Test
    fun `learning never sees the interaction it learns from`() {
        // If the chosen interaction leaked into its own features, DECAY_HOUR would be pushed up for any log.
        val p = AdaptivePredictor()
        val history = (1..300).map { at(it * 13.0, "c${(it * 7) % 11}") }
        p.ingest(history, zone)
        assertTrue(p.weights[Feature.DECAY_HOUR.ordinal] < AdaptivePredictor.prior[Feature.DECAY_HOUR.ordinal] + 1.0)
    }

    @Test
    fun `weights round-trip through storage`() {
        val w = AdaptivePredictor.prior
        assertTrue(AdaptivePredictor.decode(AdaptivePredictor.encode(w))!!.contentEquals(w))
        assertEquals(null, AdaptivePredictor.decode("1,2"))
    }

    /** Calls to "a" on 20 days: at 10:30, answered as [morning] says, and at 19:30, always answered. */
    private fun answerLog(morning: (Int) -> Boolean): List<Interaction> = (1..20).flatMap { d ->
        val day = java.time.LocalDate.of(2026, 3, 1).plusDays(d.toLong()).atStartOfDay(java.time.ZoneOffset.UTC)
        listOf(
            Interaction("a", Channel.CALL, Direction.OUTGOING, day.withHour(10).withMinute(30).toInstant().toEpochMilli(), unanswered = !morning(d)),
            Interaction("a", Channel.CALL, Direction.OUTGOING, day.withHour(19).withMinute(30).toInstant().toEpochMilli()),
        )
    }

    private fun wednesdayAt(hour: Int) = PredictionContext(java.time.LocalDateTime.of(2026, 3, 25, hour, 15).toInstant(java.time.ZoneOffset.UTC).toEpochMilli(), java.time.ZoneOffset.UTC)

    @Test
    fun `call advice names the hours in which a person answers`() {
        val log = answerLog { it % 4 == 0 }
        val p = AnswerPredictor()
        assertTrue(p.probability("a", log, wednesdayAt(19)) > p.probability("a", log, wednesdayAt(10)) + 0.2)
        val morning = p.advice("a", log, wednesdayAt(10))!!
        assertTrue(!morning.now && 19 in morning.fromHour until morning.toHour)
        assertTrue(p.advice("a", log, wednesdayAt(19))!!.now)
    }

    @Test
    fun `there is no call advice without a clear difference or enough calls`() {
        val p = AnswerPredictor()
        assertEquals(null, p.advice("a", answerLog { true }, wednesdayAt(10)))
        assertEquals(null, p.advice("a", answerLog { false }.take(6), wednesdayAt(10)))
        assertEquals(null, p.advice("nobody", answerLog { false }, wednesdayAt(10)))
    }

    @Test
    fun `answer estimates use only earlier calls and count quick retries once`() {
        val log = answerLog { false }
        val now = wednesdayAt(10)
        val future = Interaction("a", Channel.CALL, Direction.OUTGOING, now.nowMillis + 1, unanswered = true)
        val p = AnswerPredictor()
        assertEquals(p.probability("a", log, now), p.probability("a", log + future, now), 1e-12)
        val call = Interaction("a", Channel.CALL, Direction.OUTGOING, now.nowMillis - 3_600_000, unanswered = true)
        assertEquals(1, attempts(listOf(call, call.copy(timestampMillis = call.timestampMillis + 60_000)), now).size)
    }

    @Test
    fun `channel predictors follow the contact's own habit`() {
        val history = (1..10).map { at(it * 10.0, "X", Channel.CALL) } + (1..4).map { at(it * 3.0, "V", Channel.VIBER) }
        assertEquals(Channel.CALL, MajorityChannelPredictor().predict("V", history, ctx))
        assertEquals(Channel.VIBER, LastChannelPredictor().predict("V", history, ctx))
        assertEquals(Channel.VIBER, DecayedChannelPredictor().predict("V", history, ctx))
        assertEquals(Channel.CALL, LastChannelPredictor().predict("unknown", history, ctx))
    }

    @Test
    fun `metrics compute hit rate, MRR and macro F1`() {
        val r = RankingMetrics(listOf(1, 3))
        r.record(1); r.record(3); r.record(null); r.record(2)
        assertEquals(0.25, r.hitAt(1), 1e-9)
        assertEquals(0.75, r.hitAt(3), 1e-9)
        assertEquals((1 + 1.0 / 3 + 0.5) / 4, r.mrr, 1e-9)

        val c = ClassificationMetrics()
        repeat(8) { c.record(Channel.CALL, Channel.CALL) }
        repeat(2) { c.record(Channel.VIBER, Channel.CALL) }
        assertEquals(0.8, c.accuracy, 1e-9)
        // F1(CALL) = 16/18, F1(VIBER) = 0: a majority guesser scores high accuracy, low macro-F1.
        assertEquals((16.0 / 18) / 2, c.macroF1, 1e-9)
    }

    @Test
    fun `replay runs end to end on synthetic data`() {
        val p = SyntheticLog(seed = 7, days = 40, contacts = 15).participant(0)
        val result = Replay().run(p.log, listOf(ClassicFrPredictor(), AdaptivePredictor()), listOf(LastChannelPredictor()), p.zone)
        val fr = result.ranking.getValue("FR (2013)")
        assertTrue(fr.targets > 50)
        assertTrue(fr.hitAt(8) in 0.0..1.0)
        assertEquals(fr.targets, result.channel.getValue("Last channel").total)
    }

    @Test
    fun `csv export format is read back`() {
        val f = File.createTempFile("calchas", ".csv")
        f.writeText("${LogCsv.HEADER}\np1,a1b2,CALL,OUTGOING,1767225600000,120\np1,c3d4,3,INCOMING,1767225700000,120\n")
        val p = LogCsv.read(f).single()
        assertEquals(ZoneOffset.ofHours(2), p.zone)
        assertEquals(Channel.VIBER, p.log[1].channel)
        f.delete()
    }

    @Test
    fun duplicateRecordsOfOneCommunicationCollapse() {
        val t = 1_000_000_000L
        val items = listOf(
            Interaction("a", Channel.SMS, Direction.OUTGOING, t),
            Interaction("a", Channel.SMS, Direction.OUTGOING, t + 30_000), // same SMS from a second source
            Interaction("a", Channel.SMS, Direction.OUTGOING, t + 10 * 60_000), // a later SMS
            Interaction("a", Channel.CALL, Direction.OUTGOING, t + 20_000), // other channel
            Interaction("b", Channel.SMS, Direction.OUTGOING, t + 5_000), // other person
        )
        val kept = collapseDuplicates(items) { it }
        assertEquals(4, kept.size)
        assertEquals(listOf(t + 10 * 60_000, t + 30_000, t + 20_000, t + 5_000), kept.map { it.timestampMillis })
    }

    @Test
    fun `the shuffled control keeps how often each person is contacted and when anyone is`() {
        val original = ceid.katefidis.calchas.predictor.eval.SyntheticLog(days = 30).participant(0).log
        val control = ceid.katefidis.calchas.predictor.eval.SyntheticLog(days = 30).shuffled(0).log
        assertEquals(original.map { it.timestampMillis to it.channel }, control.map { it.timestampMillis to it.channel })
        assertEquals(original.groupingBy { it.contactKey }.eachCount(), control.groupingBy { it.contactKey }.eachCount())
        assertTrue(original.map { it.contactKey } != control.map { it.contactKey })
    }
}
