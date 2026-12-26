package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.ChannelPredictor
import ceid.katefidis.calchas.predictor.ContactPredictor
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import ceid.katefidis.calchas.predictor.PredictionContext
import java.time.ZoneId

/** Hit@k and mean reciprocal rank over the targets recorded so far. */
class RankingMetrics(val ks: List<Int>) {
    var targets = 0
        private set
    private val hits = IntArray(ks.size)
    private var reciprocalRankSum = 0.0

    /** [rank] is 1-based, or null when the contact was not ranked at all. */
    fun record(rank: Int?) {
        targets++
        if (rank == null) return
        reciprocalRankSum += 1.0 / rank
        ks.forEachIndexed { i, k -> if (rank <= k) hits[i]++ }
    }

    /** Share of targets ranked within the first [k]. */
    fun hitAt(k: Int): Double = if (targets == 0) 0.0 else hits[ks.indexOf(k)].toDouble() / targets
    val mrr: Double get() = if (targets == 0) 0.0 else reciprocalRankSum / targets
}

/** Accuracy and macro-F1 of channel predictions, from a confusion matrix. */
class ClassificationMetrics {
    private val confusion = HashMap<Pair<Channel, Channel>, Int>()
    var total = 0
        private set

    /** Records one prediction. */
    fun record(actual: Channel, predicted: Channel) {
        total++
        confusion.merge(actual to predicted, 1, Int::plus)
    }

    val accuracy: Double
        get() = if (total == 0) 0.0 else confusion.filterKeys { it.first == it.second }.values.sum().toDouble() / total

    /** Unweighted mean of per-class F1 over the classes that occur as actual labels. */
    val macroF1: Double
        get() {
            val classes = confusion.keys.map { it.first }.distinct()
            if (classes.isEmpty()) return 0.0
            return classes.map { c ->
                val tp = confusion[c to c] ?: 0
                val fp = confusion.filterKeys { it.second == c && it.first != c }.values.sum()
                val fn = confusion.filterKeys { it.first == c && it.second != c }.values.sum()
                if (tp == 0) 0.0 else 2.0 * tp / (2.0 * tp + fp + fn)
            }.average()
        }
}

/** Metrics per predictor name. */
data class ReplayResult(
    val ranking: Map<String, RankingMetrics>,
    val channel: Map<String, ClassificationMetrics>,
)

/**
 * Prequential (test-then-train) replay of one person's log in time order. Each outgoing
 * interaction after the warm-up is a target: every predictor ranks contacts from strictly
 * earlier history, the target's rank is recorded, then learning predictors observe the
 * choice. No future data reaches any prediction, unlike a random train/test split.
 */
class Replay(
    private val ks: List<Int> = listOf(1, 3, 5, 8),
    private val warmupDays: Int = 14,
    private val historyDays: Int = 60,
    private val shownCount: Int = 8,
    /** If given, accumulates the nanoseconds each predictor spends ranking, by name. */
    private val timings: MutableMap<String, Long>? = null,
) {
    /** Replays [log] for every predictor. Predictors are fresh per participant, so learning never crosses people. */
    fun run(
        log: List<Interaction>,
        contactPredictors: List<ContactPredictor>,
        channelPredictors: List<ChannelPredictor>,
        zone: ZoneId,
    ): ReplayResult {
        val sorted = log.sortedBy { it.timestampMillis }
        val ranking = contactPredictors.associate { it.name to RankingMetrics(ks) }
        val channel = channelPredictors.associate { it.name to ClassificationMetrics() }
        if (sorted.isEmpty()) return ReplayResult(ranking, channel)
        val start = sorted.first().timestampMillis + warmupDays * DAY
        var lower = 0
        var upper = 0
        for (target in sorted) {
            val t = target.timestampMillis
            while (upper < sorted.size && sorted[upper].timestampMillis < t) upper++
            while (sorted[lower].timestampMillis < t - historyDays * DAY) lower++
            if (target.direction != Direction.OUTGOING || t < start) continue
            val history = sorted.subList(lower, upper)
            val context = PredictionContext(t, zone)
            for (p in contactPredictors) {
                val started = System.nanoTime()
                val ranked = p.rank(history, context, Int.MAX_VALUE)
                timings?.merge(p.name, System.nanoTime() - started, Long::plus)
                val index = ranked.indexOfFirst { it.contactKey == target.contactKey }
                ranking.getValue(p.name).record(if (index < 0) null else index + 1)
                p.observe(ranked.take(shownCount), target.contactKey, history, context)
            }
            for (c in channelPredictors) {
                channel.getValue(c.name).record(target.channel, c.predict(target.contactKey, history, context))
            }
        }
        return ReplayResult(ranking, channel)
    }

    private companion object {
        const val DAY = 86_400_000L
    }
}
