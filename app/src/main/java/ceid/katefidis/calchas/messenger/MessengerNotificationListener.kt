package ceid.katefidis.calchas.messenger

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Notes who wrote or called through a messenger app, from its notifications. Messengers
 * expose no history API, so this is the only on-device signal, as in Calchas 2.x. Only the
 * sender's name, the app and the time are kept; message text is never read or stored.
 *
 * 2.x matched app-internal notification key strings, which broke with app updates. This
 * version reads the standard MessagingStyle and call category Android defines.
 */
class MessengerNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val parsed = parse(sbn) ?: return
        scope.launch {
            if (!graph.settings.settings.first().useMessengers) return@launch
            graph.repository.recordMessenger(parsed.name, parsed.channel, parsed.direction, parsed.timestamp)
        }
    }

    /** What Calchas keeps from a notification: sender name, app, direction and time. Never the text. */
    data class Parsed(val name: String, val channel: Channel, val direction: Direction, val timestamp: Long)

    companion object {
        val PACKAGES = mapOf(
            "com.viber.voip" to Channel.VIBER,
            "com.whatsapp" to Channel.WHATSAPP,
            "com.whatsapp.w4b" to Channel.WHATSAPP,
            "org.thoughtcrime.securesms" to Channel.SIGNAL,
            "org.telegram.messenger" to Channel.TELEGRAM,
        )

        fun parse(sbn: StatusBarNotification): Parsed? {
            val channel = PACKAGES[sbn.packageName] ?: return null
            val n = sbn.notification
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
            if (n.category == Notification.CATEGORY_CALL) {
                // Ongoing call notifications repeat; keep the ringing or missed one only.
                if (n.flags and Notification.FLAG_ONGOING_EVENT != 0 && n.fullScreenIntent == null) return null
                val name = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                return name.takeIf(String::isNotEmpty)?.let { Parsed(it, channel, Direction.INCOMING, sbn.postTime) }
            }
            val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) ?: return null
            if (style.isGroupConversation) return null
            val last = style.messages.lastOrNull() ?: return null
            val sender = last.person?.name?.toString()?.trim() ?: return null // null sender = the user
            return sender.takeIf(String::isNotEmpty)?.let { Parsed(it, channel, Direction.INCOMING, last.timestamp.takeIf { t -> t > 0 } ?: sbn.postTime) }
        }
    }
}
