package ceid.katefidis.calchas.telecom

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import ceid.katefidis.calchas.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

/** When an incoming call needs the call screen itself, because its notification would not show it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [NotificationAccess::class])
class IncomingCallVisibilityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun unlockedWithFullAccess() {
        CallNotifications.createChannels(context)
        phone(locked = false, screenOn = true)
        NotificationAccess.fullScreen = true
    }

    private fun phone(locked: Boolean, screenOn: Boolean) {
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(locked)
        shadowOf(context.getSystemService(PowerManager::class.java)).turnScreenOn(screenOn)
    }

    @Test
    fun `with full-screen access the notification is enough, also on a locked phone`() {
        assertTrue(CallNotifications.canShowIncoming(context))
        phone(locked = true, screenOn = false)
        assertTrue(CallNotifications.canShowIncoming(context))
    }

    @Test
    fun `without full-screen access it is enough only while the phone is in use`() {
        NotificationAccess.fullScreen = false
        assertTrue(CallNotifications.canShowIncoming(context))
        phone(locked = true, screenOn = true)
        assertFalse(CallNotifications.canShowIncoming(context))
        phone(locked = false, screenOn = false)
        assertFalse(CallNotifications.canShowIncoming(context))
    }

    @Test
    fun `it is not enough when notifications are off or turned down`() {
        shadowOf(notifications).setNotificationsEnabled(false)
        assertFalse(CallNotifications.canShowIncoming(context))
        shadowOf(notifications).setNotificationsEnabled(true)
        notifications.getNotificationChannel("incoming_calls").importance = NotificationManager.IMPORTANCE_LOW
        assertFalse(CallNotifications.canShowIncoming(context))
    }

    @Test
    fun `a notification left from a crash during a call goes away`() {
        notifications.notify(7, Notification.Builder(context, "ongoing_calls").setSmallIcon(R.drawable.ic_stat_call).setOngoing(true).build())
        assertEquals(1, shadowOf(notifications).size())
        val service = Robolectric.buildService(CalchasInCallService::class.java).create()
        assertEquals(0, shadowOf(notifications).size())
        service.destroy()
    }
}

/** Robolectric does not model the full-screen access of Android 14+. */
@Implements(NotificationManager::class)
class NotificationAccess : ShadowNotificationManager() {
    @Implementation
    fun canUseFullScreenIntent(): Boolean = fullScreen

    companion object {
        var fullScreen = true
    }
}
