package ceid.katefidis.calchas.telecom

import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import ceid.katefidis.calchas.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The in-call UI Android binds to while Calchas is the default Phone app. Telecom plays the
 * ringtone; this service shows the incoming-call notification and the in-call screen.
 */
class CalchasInCallService : InCallService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    internal var endpoints: List<CallEndpoint> = emptyList()
    private var current: CallEndpoint? = null
    private var proximity: PowerManager.WakeLock? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            CallManager.publish()
            CallNotifications.update(this@CalchasInCallService, call)
            if (state == Call.STATE_DISCONNECTED) {
                CallManager.remove(call)
                CallNotifications.cancel(this@CalchasInCallService, call)
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) = CallManager.publish()

        // Merging: the joined calls become children of a conference, which is a call of its own.
        override fun onParentChanged(call: Call, parent: Call?) {
            CallManager.publish()
            CallNotifications.update(this@CalchasInCallService, call)
        }
        override fun onChildrenChanged(call: Call, children: List<Call>) = CallManager.publish()
        override fun onCannedTextResponsesLoaded(call: Call, cannedTextResponses: List<String>) = CallManager.publish()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: List<Call>) = CallManager.publish()
    }

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
        CallNotifications.clearLeftovers(this)
        val proximity = getSystemService(PowerManager::class.java)
            .takeIf { it.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) }
            ?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "calchas:in-call") ?: return
        this.proximity = proximity
        // Here and not in the call screen, which does not notice the end of the call when the user has left it.
        scope.launch {
            combine(CallManager.ui, CallManager.audio, ::darkAtEar).collect { dark ->
                if (dark && !proximity.isHeld) proximity.acquire(3 * 60 * 60_000L) else if (!dark && proximity.isHeld) proximity.release()
            }
        }
    }

    override fun onDestroy() {
        CallManager.clear()
        scope.cancel()
        proximity?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        call.registerCallback(callback)
        CallManager.add(call)
        val number = call.details.handle?.schemeSpecificPart
        scope.launch(Dispatchers.IO) {
            val person = runCatching { graph.contacts.identify(number) }.getOrNull()
            launch(Dispatchers.Main) {
                CallManager.setIdentity(call, person?.number ?: number, person?.name?.takeIf { person.isContact }, person?.photoUri?.toString())
                CallNotifications.update(this@CalchasInCallService, call)
            }
        }
        CallNotifications.update(this, call)
        // A ringing call opens through its notification; when that cannot show it, open the screen here.
        if (CallManager.stateOf(call) != Call.STATE_RINGING || !CallNotifications.canShowIncoming(this)) {
            startActivity(InCallActivity.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        CallManager.remove(call)
        CallNotifications.cancel(this, call)
    }

    @Deprecated("Replaced by onCallEndpointChanged on API 34+")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        CallManager.onAudio(
            audioState.isMuted, audioState.route == CallAudioState.ROUTE_SPEAKER,
            outputs = CallManager.outputsOf(audioState.supportedRouteMask, audioState.route),
        )
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        CallManager.onAudio(isMuted, CallManager.audio.value.speaker, CallManager.audio.value.canSpeaker)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        current = callEndpoint
        publishAudio()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        endpoints = availableEndpoints
        publishAudio()
    }

    /** The two callbacks above come in any order, so each publishes the whole picture. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun publishAudio() {
        val outputs = endpoints.mapNotNull { e ->
            val kind = when (e.endpointType) {
                CallEndpoint.TYPE_EARPIECE -> AudioOutput.Kind.EARPIECE
                CallEndpoint.TYPE_SPEAKER -> AudioOutput.Kind.SPEAKER
                CallEndpoint.TYPE_WIRED_HEADSET -> AudioOutput.Kind.WIRED
                CallEndpoint.TYPE_BLUETOOTH -> AudioOutput.Kind.BLUETOOTH
                else -> return@mapNotNull null
            }
            AudioOutput(kind, e.identifier.toString(), active = e.identifier == current?.identifier, name = e.endpointName.toString().takeIf { kind == AudioOutput.Kind.BLUETOOTH })
        }
        CallManager.onAudio(
            CallManager.audio.value.muted, current?.endpointType == CallEndpoint.TYPE_SPEAKER,
            canSpeaker = endpoints.isEmpty() || outputs.any { it.kind == AudioOutput.Kind.SPEAKER }, outputs = outputs,
        )
    }
}
