package ceid.katefidis.calchas.telecom

import android.content.Intent
import android.os.Build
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
import kotlinx.coroutines.launch

/**
 * The in-call UI Android binds to while Calchas is the default Phone app. Telecom plays the
 * ringtone; this service shows the incoming-call notification and the in-call screen.
 */
class CalchasInCallService : InCallService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    internal var endpoints: List<CallEndpoint> = emptyList()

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
    }

    override fun onDestroy() {
        CallManager.clear()
        scope.cancel()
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
        CallManager.onAudio(audioState.isMuted, audioState.route == CallAudioState.ROUTE_SPEAKER)
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        CallManager.onAudio(isMuted, CallManager.audio.value.speaker, CallManager.audio.value.canSpeaker)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        CallManager.onAudio(CallManager.audio.value.muted, callEndpoint.endpointType == CallEndpoint.TYPE_SPEAKER, CallManager.audio.value.canSpeaker)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        endpoints = availableEndpoints
        val a = CallManager.audio.value
        CallManager.onAudio(a.muted, a.speaker, availableEndpoints.any { it.endpointType == CallEndpoint.TYPE_SPEAKER })
    }
}
