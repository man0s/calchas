package ceid.katefidis.calchas.data.sources

import android.content.Context

/**
 * Google Play build: physical activity is not read. Play reserves ACTIVITY_RECOGNITION for health
 * and fitness features, and the suggestions do not use it.
 */
@Suppress("UNUSED_PARAMETER")
class ActivitySource(context: Context) {
    /** Most probable activity and its confidence. */
    val latest: Pair<Int, Int>? get() = null

    fun setUpdates(enabled: Boolean) = Unit
}
