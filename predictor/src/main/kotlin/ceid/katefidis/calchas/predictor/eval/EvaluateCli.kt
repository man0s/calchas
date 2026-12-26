package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.AdaptivePredictor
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
 * Prints macro-averaged (over participants) Hit@k, MRR, channel accuracy and macro-F1, the
 * time per prediction and, with --ablation, what each feature adds to the adaptive ranker.
 */
fun main(args: Array<String>) {
    val participants = when (args.getOrNull(0)) {
        "--csv" -> LogCsv.read(File(requireNotNull(args.getOrNull(1)) { "Missing CSV path" }))
        "--synthetic" -> {
            val n = args.getOrNull(1)?.toInt() ?: 8
            println("> SYNTHETIC DATA: generated logs, not people. Use only to check the pipeline.\n")
            (0 until n).map { SyntheticLog().participant(it) }
        }
        else -> error("Usage: --csv <file> | --synthetic <participants> [--ablation]")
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

private fun pct(x: Double) = String.format(Locale.ROOT, "%.1f%%", 100 * x)
private fun f3(x: Double) = String.format(Locale.ROOT, "%.3f", x)
