package ceid.katefidis.calchas.surfaces.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import ceid.katefidis.calchas.MainActivity
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.surfaces.OpenPerson
import ceid.katefidis.calchas.surfaces.PersonIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class WidgetPerson(val key: String, val name: String, val photo: Bitmap)

/** Home screen widget: the people you are most likely to contact now. Tap one to open their details. */
class SuggestionsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = context.graph
        var snapshot = graph.repository.snapshot.value
        // Suggestions depend on the time of day: recompute when the widget wakes up and they are stale.
        if (snapshot.isStale() && graph.capabilities.contacts) {
            snapshot = runCatching { graph.repository.refresh() }.getOrDefault(snapshot)
        }
        val showPhotos = graph.settings.current().showPhotos
        val size = (56 * context.resources.displayMetrics.density).toInt()
        val people = withContext(Dispatchers.IO) {
            snapshot.suggestions.take(10).map { s ->
                WidgetPerson(s.person.key, graph.phoneNumbers.shortLabel(s.person), PersonIcons.bitmap(context, s.person, size, showPhotos, adaptive = false))
            }
        }
        provideContent { GlanceTheme { Content(people) } }
    }
}

/** The broadcast receiver the launcher talks to; Glance does the rest. */
class SuggestionsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SuggestionsWidget()
}

@Composable
private fun Content(people: List<WidgetPerson>) {
    val context = LocalContext.current
    val size = LocalSize.current
    val columns = (size.width.value / 76f).toInt().coerceIn(1, 5)
    val rows = if (size.height.value >= 170f) 2 else 1
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(28.dp)
            .background(GlanceTheme.colors.widgetBackground).padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (people.isEmpty()) {
            Text(
                context.getString(R.string.widget_empty),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, textAlign = TextAlign.Center),
                modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(Intent(context, MainActivity::class.java))).padding(12.dp),
            )
            return@Box
        }
        Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            people.take(columns * rows).chunked(columns).forEach { row ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { p ->
                        Column(
                            GlanceModifier.defaultWeight().cornerRadius(20.dp)
                                .clickable(actionStartActivity(OpenPerson.intent(context, p.key, Origin.WIDGET))).padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(ImageProvider(p.photo), contentDescription = p.name, modifier = GlanceModifier.size(48.dp))
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                p.name, maxLines = 1,
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, textAlign = TextAlign.Center),
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(GlanceModifier.defaultWeight()) }
                }
            }
        }
    }
}
