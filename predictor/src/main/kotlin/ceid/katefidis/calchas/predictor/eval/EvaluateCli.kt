package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.AdaptivePredictor
import ceid.katefidis.calchas.predictor.AnswerPredictor
import ceid.katefidis.calchas.predictor.OverallAnswerRate
import ceid.katefidis.calchas.predictor.ClassicFrPredictor
import ceid.katefidis.calchas.predictor.ContactPredictor
import ceid.katefidis.calchas.predictor.DecayedChannelPredictor
import ceid.katefidis.calchas.predictor.ExponentialFrPredictor
import ceid.katefidis.calchas.predictor.Feature
import ceid.katefidis.calchas.predictor.FrequencyPredictor
import ceid.katefidis.calchas.predictor.LastChannelPredictor
import ceid.katefidis.calchas.predictor.MajorityChannelPredictor
import ceid.katefidis.calchas.predictor.RecencyPredictor
import java.io.File
import java.util.Locale

/**
 * Usage:
 *   ./gradlew :predictor:run --args="--csv export.csv [--ablation]"
 *   ./gradlew :predictor:run --args="--synthetic 8 [--ablation]"
 *   ./gradlew :predictor:run --args="--synthetic 30 --seed 2026 [--shuffled]"  (another set of logs; the control)
 *   ./gradlew :predictor:run --args="--answers --csv export.csv"  (or --synthetic 8)
 * With --answers it evaluates who picks up and when, instead of who is contacted.
 * Prints macro-averaged (over participants) Hit@k, MRR, channel accuracy and macro-F1, the
 * time per prediction and, with --ablation, what each feature adds to the adaptive ranker.
 */
fun main(args: Array<String>) {
    if (args.getOrNull(0) == "--answers") return answers(args.drop(1))
    val participants = when (args.getOrNull(0)) {
        "--csv" -> LogCsv.read(File(requireNotNull(args.getOrNull(1)) { "Missing CSV path" }))
        "--synthetic" -> {
            val n = args.getOrNull(1)?.toInt() ?: 8
            println("> SYNTHETIC DATA: generated logs, not people. Use only to check the pipeline.\n")
            val source = SyntheticLog(seed(args))
            if ("--shuffled" in args) println("> Control: the people are shuffled among the interactions, so only frequency is informative.\n")
            (0 until n).map { if ("--shuffled" in args) source.shuffled(it) else source.participant(it) }
        }
        else -> error("Usage: --csv <file> | --synthetic <participants> [--seed <n>] [--shuffled] [--ablation]")
    }
    val ablation = "--ablation" in args
    val ks = listOf(1, 3, 5, 8)

    fun predictors(): List<ContactPredictor> = buildList {
        add(RecencyPredictor())
        add(FrequencyPredictor())
        add(ClassicFrPredictor())
        add(ExponentialFrPredictor())
        add(AdaptivePredictor(learning = false))
        add(AdaptivePredictor())
        if (ablation) Feature.entries.forEach { add(AdaptivePredictor(disabled = setOf(it), name = "− ${it.name.lowercase()}")) }
    }

    val timings = HashMap<String, Long>()
    val perParticipant = participants.map { p ->
        Replay(ks, timings = timings).run(
            p.log,
            predictors(),
            listOf(MajorityChannelPredictor(), LastChannelPredictor(), DecayedChannelPredictor()),
            p.zone,
        )
    }
    val targets = perParticipant.sumOf { it.ranking.values.first().targets }
    println("Participants: ${participants.size}, targets (outgoing after warm-up): $targets\n")

    fun mrr(name: String) = perParticipant.map { it.ranking.getValue(name) }.filter { it.targets > 0 }.map { it.mrr }.average()

    println("| Contact predictor | " + ks.joinToString(" | ") { "Hit@$it" } + " | MRR | ms/prediction |")
    println("|---|" + ks.joinToString("") { "---|" } + "---|---|")
    perParticipant.first().ranking.keys.filterNot { it.startsWith("−") }.forEach { name ->
        val m = perParticipant.map { it.ranking.getValue(name) }.filter { it.targets > 0 }
        val ms = (timings[name] ?: 0L) / 1e6 / targets.coerceAtLeast(1)
        val cells = ks.map { k -> pct(m.map { it.hitAt(k) }.average()) } + f3(m.map { it.mrr }.average()) + String.format(Locale.ROOT, "%.2f", ms)
        println("| $name | " + cells.joinToString(" | ") + " |")
    }

    if (ablation) {
        val full = mrr("Adaptive (online)")
        println("\n| Feature removed | MRR | Change |\n|---|---|---|")
        Feature.entries.map { it to mrr("− ${it.name.lowercase()}") }.sortedBy { it.second }.forEach { (f, m) ->
            println("| ${f.label} | ${f3(m)} | ${String.format(Locale.ROOT, "%+.3f", m - full)} |")
        }
    }

    println("\n| Channel predictor | Accuracy | Macro-F1 |\n|---|---|---|")
    perParticipant.first().channel.keys.forEach { name ->
        val m = perParticipant.map { it.channel.getValue(name) }.filter { it.total > 0 }
        println("| $name | ${pct(m.map { it.accuracy }.average())} | ${f3(m.map { it.macroF1 }.average())} |")
    }
}

/** Evaluates the answer model on an export, or on synthetic logs with and without a time pattern. */
private fun answers(args: List<String>) {
    val sets = when (args.getOrNull(0)) {
        "--csv" -> mapOf("Export" to LogCsv.read(File(requireNotNull(args.getOrNull(1)) { "Missing CSV path" })))
        "--synthetic" -> {
            println("> SYNTHETIC DATA: generated logs, not people. Use only to check the pipeline.\n")
            val n = args.getOrNull(1)?.toInt() ?: 8
            val source = SyntheticLog(seed(args))
            mapOf(
                "Synthetic, people answer at certain hours" to (0 until n).map { source.participantWithAnswers(it, timePattern = true) },
                "Synthetic, no time pattern" to (0 until n).map { source.participantWithAnswers(it, timePattern = false) },
            )
        }
        else -> error("Usage: --answers --csv <file> | --answers --synthetic <participants>")
    }
    for ((title, people) in sets) {
        val results = people.map { AnswerReplay().run(it.log, listOf(OverallAnswerRate(), AnswerPredictor(useTime = false), AnswerPredictor()), AnswerPredictor(), it.zone) }
            .filter { it.advice.calls > 0 }
        println("### $title: ${results.size} participants, ${results.sumOf { it.advice.calls }} calls\n")
        println("| Answer model | Brier | Log loss | AUC |\n|---|---|---|---|")
        results.first().models.keys.forEach { name ->
            val m = results.map { it.models.getValue(name) }
            println("| $name | ${f3(m.map { it.brier }.average())} | ${f3(m.map { it.logLoss }.average())} | ${f3(m.map { it.auc }.filterNot(Double::isNaN).average())} |")
        }
        val a = results.map { it.advice }
        val calls = a.sumOf { it.calls }.toDouble()
        println("\n| Advice before the call | Share of calls | Answered |\n|---|---|---|")
        println("| Good time now | ${pct(a.sumOf { it.good } / calls)} | ${pct(a.sumOf { it.goodAnswered }.toDouble() / a.sumOf { it.good })} |")
        println("| Better at another time | ${pct(a.sumOf { it.later } / calls)} | ${pct(a.sumOf { it.laterAnswered }.toDouble() / a.sumOf { it.later })} |")
        println("| All calls | 100% | ${pct(a.sumOf { it.answered } / calls)} |\n")
    }
}

/** The value after --seed; 42 when it is not given. */
private fun seed(args: Array<String>) = seed(args.asList())
private fun seed(args: List<String>): Long = args.indexOf("--seed").let { if (it < 0) 42L else args[it + 1].toLong() }

private fun pct(x: Double) = String.format(Locale.ROOT, "%.1f%%", 100 * x)
private fun f3(x: Double) = String.format(Locale.ROOT, "%.3f", x)
