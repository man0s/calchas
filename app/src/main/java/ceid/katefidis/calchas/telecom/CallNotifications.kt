package ceid.katefidis.calchas.telecom

import android.app.NotificationChannel
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.ui.components.isolate

/** Call-style notifications: a full-screen incoming call and an ongoing call with a hang-up action. */
object CallNotifications {
    private const val INCOMING = "incoming_calls"
    private const val ONGOING = "ongoing_calls"

    /** Creates the incoming and ongoing call channels (idempotent). */
    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(INCOMING, context.getString(R.string.channel_incoming), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // Telecom plays the ringtone.
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(ONGOING, context.getString(R.string.channel_ongoing), NotificationManager.IMPORTANCE_LOW),
        )
    }

    /**
     * Whether the notification alone makes an incoming call visible now. It does not when notifications
     * are off or the channel is turned down, so that nothing pops up. On a locked or dark screen it
     * also needs the full-screen access, which can be withdrawn on Android 14+.
     */
    fun canShowIncoming(context: Context): Boolean {
        val nm = NotificationManagerCompat.from(context)
        val importance = nm.getNotificationChannel(INCOMING)?.importance ?: NotificationManager.IMPORTANCE_HIGH
        if (!nm.areNotificationsEnabled() || importance < NotificationManager.IMPORTANCE_HIGH) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val inUse = context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        return inUse || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    }

    /** Answering opens the in-call screen itself: Android 12+ does not let a receiver do that. */
    private fun answer(context: Context, call: Call): PendingIntent = PendingIntent.getActivity(
        context, CallManager.idOf(call),
        InCallActivity.intent(context).setAction(InCallActivity.ANSWER).putExtra(CallActionReceiver.EXTRA_ID, CallManager.idOf(call)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(context: Context, call: Call, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, CallManager.idOf(call) * 4 + action.hashCode() % 4,
            Intent(context, CallActionReceiver::class.java).setAction(action).putExtra(CallActionReceiver.EXTRA_ID, CallManager.idOf(call)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Shows the notification that fits the current calls, or removes it when there are none. */
    @android.annotation.SuppressLint("MissingPermission")
    fun update(context: Context, call: Call) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        if (call.parent != null) return cancel(context, call) // the conference has its own
        val ui = CallManager.ui.value.firstOrNull { it.id == CallManager.idOf(call) }
        val title = context.getString(R.string.conference_call).takeIf { ui?.isConference == true } ?: ui?.name ?: ui?.number ?: context.getString(R.string.unknown_caller)
        // The number lets Do Not Disturb recognise the people who may call through it.
        val person = Person.Builder().setName(title).setImportant(true).setUri(call.details.handle?.toString()).build()
        val open = PendingIntent.getActivity(
            context, CallManager.idOf(call), InCallActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val state = CallManager.stateOf(call)
        val status = context.getString(
            when (state) {
                Call.STATE_RINGING -> R.string.incoming_call
                Call.STATE_HOLDING -> R.string.call_on_hold
                Call.STATE_SELECT_PHONE_ACCOUNT -> R.string.choose_sim
                else -> R.string.call_ongoing
            },
        )
        val builder = if (state == Call.STATE_RINGING) {
            NotificationCompat.Builder(context, INCOMING)
                .setStyle(
                    NotificationCompat.CallStyle.forIncomingCall(
                        person, action(context, call, CallActionReceiver.DECLINE), answer(context, call),
                    ),
                )
                .setFullScreenIntent(open, true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
        } else if (state != Call.STATE_DISCONNECTED) {
            NotificationCompat.Builder(context, ONGOING)
                .setContentTitle(title)
                .addAction(0, context.getString(R.string.hang_up), action(context, call, CallActionReceiver.HANG_UP))
                .setUsesChronometer(ui?.connectedAtMillis != null)
                .also { b -> ui?.connectedAtMillis?.let { b.setWhen(it) } }
        } else return
        nm.notify(
            CallManager.idOf(call),
            builder.setSmallIcon(R.drawable.ic_stat_call)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setContentIntent(open)
                .addPerson(person)
                .setContentText(listOfNotNull(status, ui?.sim?.let(::isolate)).joinToString(" · "))
                .build(),
        )
    }

    /** Removes those left from before the app was stopped during a call: nothing else would. Calchas posts no other kind. */
    fun clearLeftovers(context: Context) = NotificationManagerCompat.from(context).cancelAll()

    /** Removes the call notification. */
    fun cancel(context: Context, call: Call) = NotificationManagerCompat.from(context).cancel(CallManager.idOf(call))
}

/** Handles Decline and Hang up from the notification. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, 0)
        when (intent.action) {
            DECLINE -> CallManager.reject(id)
            HANG_UP -> CallManager.hangUp(id)
        }
    }

    companion object {
        const val EXTRA_ID = "call_id"
        const val DECLINE = "ceid.katefidis.calchas.DECLINE"
        const val HANG_UP = "ceid.katefidis.calchas.HANG_UP"
    }
}
