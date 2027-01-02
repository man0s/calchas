package ceid.katefidis.calchas.data.sources

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import java.util.concurrent.atomic.AtomicReference

/** Research build: physical activity when a conversation starts, kept for the research export only. */
class ActivitySource(private val context: Context) {
    /** Most probable activity (Google DetectedActivity type) and its confidence. */
    val latest: Pair<Int, Int>? get() = latestActivity.get()

    /** Starts or stops low-rate activity updates. Requires ACTIVITY_RECOGNITION when starting. */
    @android.annotation.SuppressLint("MissingPermission")
    fun setUpdates(enabled: Boolean) {
        val client = ActivityRecognition.getClient(context)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, Receiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        if (enabled) client.requestActivityUpdates(INTERVAL_MS, intent)
        else { client.removeActivityUpdates(intent); latestActivity.set(null) }
    }

    /** Receives activity recognition updates and keeps the most probable activity for [latest]. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val result = ActivityRecognitionResult.extractResult(intent) ?: return
            val best = result.mostProbableActivity
            latestActivity.set(best.type to best.confidence)
        }
    }

    companion object {
        private const val INTERVAL_MS = 3 * 60_000L
        private val latestActivity = AtomicReference<Pair<Int, Int>?>(null)
    }
}
