package ceid.katefidis.calchas.data

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import ceid.katefidis.calchas.BuildConfig
import ceid.katefidis.calchas.messenger.MessengerNotificationListener

/**
 * What Calchas may read right now. Google Play allows call log access only while the app is
 * the default Phone app, so the play build stops reading it as soon as the role is lost.
 */
class Capabilities(private val context: Context) {
    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val isDefaultDialer: Boolean
        get() = context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    val contacts: Boolean get() = granted(Manifest.permission.READ_CONTACTS)

    val callLog: Boolean
        get() = granted(Manifest.permission.READ_CALL_LOG) && (BuildConfig.SMS_SOURCE || isDefaultDialer)

    val sms: Boolean get() = BuildConfig.SMS_SOURCE && granted("android.permission.READ_SMS")

    val activityRecognition: Boolean get() = BuildConfig.ACTIVITY_SOURCE && granted(Manifest.permission.ACTIVITY_RECOGNITION)

    val notifications: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)

    val messengerAccess: Boolean
        get() {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, MessengerNotificationListener::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
}
