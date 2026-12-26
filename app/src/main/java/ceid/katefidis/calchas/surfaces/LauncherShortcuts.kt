package ceid.katefidis.calchas.surfaces

import ceid.katefidis.calchas.graph
import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.data.Person
import kotlin.math.min

/**
 * Long-press the app icon: the people you are most likely to contact now, best first.
 * Not long-lived, so they disappear from the system as soon as they leave the suggestions.
 */
object LauncherShortcuts {
    private const val MAX = 4

    /** A stable shortcut id for [person] that does not reveal their number. */
    fun id(person: Person) = "person-" + Integer.toHexString(person.key.hashCode())

    /** Replaces the dynamic shortcuts with the first [MAX] of [people], best first. */
    fun publish(context: Context, people: List<Person>, showPhotos: Boolean) {
        val numbers = context.graph.phoneNumbers
        val count = min(MAX, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context))
        val shortcuts = people.take(count).mapIndexed { rank, person ->
            val size = (108 * context.resources.displayMetrics.density).toInt()
            ShortcutInfoCompat.Builder(context, id(person))
                .setShortLabel(numbers.shortLabel(person))
                .setLongLabel(person.name)
                .setIcon(IconCompat.createWithAdaptiveBitmap(PersonIcons.bitmap(context, person, size, showPhotos, adaptive = true)))
                .setIntent(OpenPerson.intent(context, person.key, Origin.SHORTCUT))
                .setRank(rank)
                .build()
        }
        // Rate-limited in the background; the next foreground refresh tries again.
        quietly { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }

    /** Tells the launcher this person was contacted, which improves its own predictions. */
    fun reportUsed(context: Context, person: Person) {
        quietly { ShortcutManagerCompat.reportShortcutUsed(context, id(person)) }
    }

    /** Removes all shortcuts, e.g. after the user deleted their data. */
    fun clear(context: Context) {
        quietly { ShortcutManagerCompat.removeAllDynamicShortcuts(context) }
    }
}
