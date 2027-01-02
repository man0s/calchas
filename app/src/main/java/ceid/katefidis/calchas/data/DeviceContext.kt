package ceid.katefidis.calchas.data

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import ceid.katefidis.calchas.data.sources.ActivitySource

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
    private val activitySource = ActivitySource(context)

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
        val activity = if (includeActivity) activitySource.latest else null
        return ContextSnapshot(ringer, connectivity, battery, activity?.first, activity?.second)
    }

    /** Starts or stops the activity updates; does nothing in the Google Play build. */
    fun setActivityUpdates(enabled: Boolean) = activitySource.setUpdates(enabled)
}
