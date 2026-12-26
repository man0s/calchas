package ceid.katefidis.calchas.surfaces

import android.content.Context
import android.content.Intent
import ceid.katefidis.calchas.MainActivity
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.ui.home.OpenRequest

/** The intent that opens someone's details in the app, used by shortcuts, the widget and the tile. */
object OpenPerson {
    const val ACTION = "ceid.katefidis.calchas.action.OPEN_PERSON"
    private const val EXTRA_KEY = "person_key"
    private const val EXTRA_ORIGIN = "origin"

    /** An intent that opens the details of the person with [key], recording [origin]. */
    fun intent(context: Context, key: String, origin: Origin): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION)
            // A distinct data URI per person keeps PendingIntents for different people apart.
            .setData(android.net.Uri.fromParts("calchas", key, origin.name))
            .putExtra(EXTRA_KEY, key)
            .putExtra(EXTRA_ORIGIN, origin.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** The request carried by [intent], or null when it is not an [OpenPerson] intent. */
    fun parse(intent: Intent?): OpenRequest? {
        if (intent?.action != ACTION) return null
        val key = intent.getStringExtra(EXTRA_KEY) ?: return null
        val origin = Origin.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_ORIGIN) } ?: Origin.SHORTCUT
        return OpenRequest(key, origin)
    }
}

/**
 * Runs work for a surface outside the app (launcher, widget, tile) where a failure such as
 * launcher rate limiting must not crash the app; the next refresh simply tries again.
 */
internal inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("Calchas", "Surface update failed", e)
    }
}
