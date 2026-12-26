package ceid.katefidis.calchas.ui.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.data.db.SuggestionEventEntity
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.predictor.AdaptivePredictor
import ceid.katefidis.calchas.predictor.Feature
import ceid.katefidis.calchas.ui.components.GroupedItem
import ceid.katefidis.calchas.ui.components.Section
import ceid.katefidis.calchas.ui.settings.SettingsTopBar
import kotlin.math.abs

/** How well suggestions work for this user, computed on the device from the event log. */
data class Stats(
    val total: Int,
    val fromSuggestions: Double,
    val hit1: Double,
    val hit4: Double,
    val hitShown: Double,
    val mrr: Double,
    val channelAccuracy: Double?,
) {
    companion object {
        fun of(events: List<SuggestionEventEntity>): Stats {
            val withShown = events.filter { it.shownKeys.isNotEmpty() }
            val n = withShown.size.coerceAtLeast(1).toDouble()
            val predicted = events.filter { it.predictedChannel != null }
            return Stats(
                total = events.size,
                fromSuggestions = events.count { e -> Origin.entries.any { it.name == e.origin && it.fromSuggestions } } / events.size.coerceAtLeast(1).toDouble(),
                hit1 = withShown.count { it.chosenRank == 1 } / n,
                hit4 = withShown.count { (it.chosenRank ?: 99) <= 4 } / n,
                hitShown = withShown.count { it.chosenRank != null } / n,
                mrr = withShown.sumOf { e -> e.chosenRank?.let { 1.0 / it } ?: 0.0 } / n,
                channelAccuracy = predicted.takeIf { it.isNotEmpty() }?.let { p -> p.count { it.predictedChannel == it.chosenChannel } / p.size.toDouble() },
            )
        }
    }
}

/** How well suggestions work for this user, measured on the phone, and the learned weights. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InsightsScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val stats by produceState<Stats?>(null) { value = Stats.of(graph.database.suggestionEvents().all()) }
    val settings by graph.settings.settings.collectAsStateWithLifecycle(UserSettings())
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { SettingsTopBar(stringResource(R.string.insights), onBack, scroll) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            val s = stats
            item {
                Text(
                    stringResource(R.string.insights_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
            if (s == null || s.total == 0) {
                item { Text(stringResource(R.string.insights_empty), modifier = Modifier.padding(32.dp)) }
            } else {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.stat_total), s.total.toString(), Modifier.weight(1f))
                        StatTile(stringResource(R.string.stat_from_suggestions), pct(s.fromSuggestions), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    Section(stringResource(R.string.stat_accuracy)) {
                        val rows = listOfNotNull(
                            stringResource(R.string.stat_hit1) to s.hit1,
                            stringResource(R.string.stat_hit4) to s.hit4,
                            stringResource(R.string.stat_hit_shown) to s.hitShown,
                            stringResource(R.string.stat_mrr) to s.mrr,
                            s.channelAccuracy?.let { stringResource(R.string.stat_channel) to it },
                        )
                        rows.forEachIndexed { i, (label, v) -> Meter(i, rows.size, label, v) }
                    }
                }
            }
            item {
                Section(stringResource(R.string.learned_weights)) {
                    val w = settings.learnedWeights ?: AdaptivePredictor.prior
                    val max = w.maxOf { abs(it) }.coerceAtLeast(1e-9)
                    Feature.entries.forEachIndexed { i, f -> Meter(i, Feature.entries.size, featureLabel(f), abs(w[i]) / max, "%.2f".format(w[i])) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier) {
        Column(Modifier.padding(20.dp)) {
            Text(value, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Meter(index: Int, count: Int, label: String, value: Double, valueText: String = pct(value)) {
    GroupedItem(index, count) {
        Column(Modifier.padding(16.dp)) {
            Row {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            LinearWavyProgressIndicator(progress = { value.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun pct(x: Double) = "%.0f%%".format(100 * x)

@Composable
private fun featureLabel(f: Feature) = stringResource(
    when (f) {
        Feature.FREQUENCY -> R.string.feature_frequency
        Feature.VOLUME -> R.string.feature_volume
        Feature.DECAY_HOUR -> R.string.feature_decay_hour
        Feature.DECAY_DAY -> R.string.feature_decay_day
        Feature.DECAY_WEEK -> R.string.feature_decay_week
        Feature.HOUR_AFFINITY -> R.string.feature_hour
        Feature.DAYTYPE_AFFINITY -> R.string.feature_daytype
        Feature.WEEKDAY_AFFINITY -> R.string.feature_weekday
        Feature.OUTGOING_SHARE -> R.string.feature_outgoing
        Feature.UNRETURNED_MISSED -> R.string.feature_missed
        Feature.UNREPLIED_MESSAGE -> R.string.feature_unreplied
        Feature.REDIAL -> R.string.feature_redial
        Feature.RHYTHM_DUE -> R.string.feature_due
        Feature.SEQUENCE -> R.string.feature_sequence
    },
)
