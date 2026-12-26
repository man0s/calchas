package ceid.katefidis.calchas.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import android.app.PendingIntent
import java.util.concurrent.atomic.AtomicReference

/** Context at the moment of a communication, using the thesis' codes. No location. */
data class ContextSnapshot(
    /** 1 silent, 2 vibrate, 3 normal. */
    val ringerMode: Int?,
    /** 1 offline, 2 Wi-Fi, 3 cellular. */
    val connectivity: Int?,
    val batteryLevel: Int?,
    /** Google DetectedActivity type, e.g. 0 in vehicle, 3 still, 7 walking. */
    val activityType: Int?,
    val activityConfidence: Int?,
)

class DeviceContext(private val context: Context) {
    /** The phone's state right now. Activity is included only when [includeActivity] and permitted. */
    fun snapshot(includeActivity: Boolean): ContextSnapshot {
        val audio = context.getSystemService(AudioManager::class.java)
        val ringer = when (audio?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> 1
            AudioManager.RINGER_MODE_VIBRATE -> 2
            AudioManager.RINGER_MODE_NORMAL -> 3
            else -> null
        }
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val connectivity = when {
            caps == null -> 1
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 2
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 3
            else -> 1
        }
        val battery = context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val activity = if (includeActivity) latestActivity.get() else null
        return ContextSnapshot(ringer, connectivity, battery, activity?.first, activity?.second)
    }

    /** Starts or stops low-rate activity updates. Requires ACTIVITY_RECOGNITION when starting. */
    @android.annotation.SuppressLint("MissingPermission")
    fun setActivityUpdates(enabled: Boolean) {
        val client = ActivityRecognition.getClient(context)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, ActivityReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        if (enabled) client.requestActivityUpdates(ACTIVITY_INTERVAL_MS, intent)
        else { client.removeActivityUpdates(intent); latestActivity.set(null) }
    }

    /** Receives activity recognition updates and keeps the most probable activity for the next [snapshot]. */
    class ActivityReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val result = ActivityRecognitionResult.extractResult(intent) ?: return
            val best = result.mostProbableActivity
            latestActivity.set(best.type to best.confidence)
        }
    }

    companion object {
        private const val ACTIVITY_INTERVAL_MS = 3 * 60_000L
        private val latestActivity = AtomicReference<Pair<Int, Int>?>(null)
    }
}
