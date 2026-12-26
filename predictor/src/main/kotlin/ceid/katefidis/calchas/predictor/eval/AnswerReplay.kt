package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.AnswerModel
import ceid.katefidis.calchas.predictor.AnswerPredictor
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import ceid.katefidis.calchas.predictor.PredictionContext
import java.time.ZoneId
import kotlin.math.ln

/** Quality of answer probabilities: Brier score and log loss (lower is better) and AUC (0.5 = no better than chance). */
class ProbabilityMetrics {
    private val predictions = ArrayList<Pair<Double, Boolean>>()
    val total get() = predictions.size

    /** Records the predicted [probability] of an answer and whether the call was [answered]. */
    fun record(probability: Double, answered: Boolean) { predictions += probability to answered }

    val brier get() = predictions.map { (p, y) -> (p - if (y) 1.0 else 0.0).let { it * it } }.average()
    val logLoss get() = predictions.map { (p, y) -> -ln((if (y) p else 1 - p).coerceAtLeast(1e-6)) }.average()

    /** The chance that an answered call got a higher probability than an unanswered one; ties count half. */
    val auc: Double
        get() {
            val yes = predictions.filter { it.second }.map { it.first }
            val no = predictions.filter { !it.second }.map { it.first }
            if (yes.isEmpty() || no.isEmpty()) return Double.NaN
            return yes.sumOf { a -> no.sumOf { b -> if (a > b) 1.0 else if (a == b) 0.5 else 0.0 } } / yes.size / no.size
        }
}

/** What the advice said before each call, and how the calls went. */
class AdviceMetrics {
    var calls = 0; var good = 0; var goodAnswered = 0; var later = 0; var laterAnswered = 0; var answered = 0
}

/** Answer results of one participant. */
class AnswerResult(val models: Map<String, ProbabilityMetrics>, val advice: AdviceMetrics)

/**
 * Prequential replay of the calls the user made: whether each one was answered is predicted from
 * strictly earlier calls, as in [Replay].
 */
class AnswerReplay(private val warmupDays: Int = 14, private val historyDays: Int = 60) {
    /** Replays [log] for the [models] and for the advice of [advisor]. */
    fun run(log: List<Interaction>, models: List<AnswerModel>, advisor: AnswerPredictor, zone: ZoneId): AnswerResult {
        val calls = log.filter { it.channel == Channel.CALL && it.direction == Direction.OUTGOING }.sortedBy { it.timestampMillis }
        val metrics = models.associate { it.name to ProbabilityMetrics() }
        val advice = AdviceMetrics()
        val start = (calls.firstOrNull() ?: return AnswerResult(metrics, advice)).timestampMillis + warmupDays * DAY
        for (call in calls) {
            val t = call.timestampMillis
            if (t < start) continue
            val history = calls.filter { it.timestampMillis in t - historyDays * DAY until t }
            val context = PredictionContext(t, zone)
            val answered = !call.unanswered
            models.forEach { metrics.getValue(it.name).record(it.probability(call.contactKey, history, context), answered) }
            advice.calls++
            if (answered) advice.answered++
            advisor.advice(call.contactKey, history, context)?.let {
                if (it.now) { advice.good++; if (answered) advice.goodAnswered++ } else { advice.later++; if (answered) advice.laterAnswered++ }
            }
        }
        return AnswerResult(metrics, advice)
    }

    private companion object { const val DAY = 86_400_000L }
}
