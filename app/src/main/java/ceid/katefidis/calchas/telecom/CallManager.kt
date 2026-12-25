package ceid.katefidis.calchas.telecom

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** One call as the UI sees it. */
data class CallUi(
    val id: Int,
    val state: Int,
    val number: String?,
    val name: String?,
    val photoUri: String?,
    val connectedAtMillis: Long?,
    val canHold: Boolean,
) {
    val isRinging get() = state == Call.STATE_RINGING
    val isActive get() = state == Call.STATE_ACTIVE
    val isOnHold get() = state == Call.STATE_HOLDING
    val isDialing get() = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_NEW
}

/** Audio state shown on the in-call screen. */
data class AudioUi(val muted: Boolean = false, val speaker: Boolean = false, val canSpeaker: Boolean = true)

/** Shared state between [CalchasInCallService], its notifications and the in-call screen. */
object CallManager {
    private val calls = LinkedHashMap<Int, Call>()
    private val _ui = MutableStateFlow<List<CallUi>>(emptyList())
    val ui: StateFlow<List<CallUi>> = _ui
    private val _audio = MutableStateFlow(AudioUi())
    val audio: StateFlow<AudioUi> = _audio
    private val names = HashMap<Int, Triple<String?, String?, String?>>()

    internal var service: CalchasInCallService? = null

    /** A stable id for [call] while it exists. */
    internal fun idOf(call: Call) = System.identityHashCode(call)

    /** The call state, read the way each Android version supports. */
    @Suppress("DEPRECATION")
    internal fun stateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    /** Tracks a new call. */
    internal fun add(call: Call) { calls[idOf(call)] = call; publish() }
    /** Forgets a call that ended. */
    internal fun remove(call: Call) { calls.remove(idOf(call)); names.remove(idOf(call)); publish() }

    /** Sets the caller's number, contact name and photo once they are resolved. */
    internal fun setIdentity(call: Call, number: String?, name: String?, photo: String?) {
        names[idOf(call)] = Triple(number, name, photo); publish()
    }

    /** Publishes the current calls to [ui]. */
    internal fun publish() {
        _ui.value = calls.values.map { c ->
            val id = idOf(c)
            val (number, name, photo) = names[id] ?: Triple(c.details.handle?.schemeSpecificPart, null, null)
            CallUi(
                id = id,
                state = stateOf(c),
                number = number,
                name = name,
                photoUri = photo,
                connectedAtMillis = c.details.connectTimeMillis.takeIf { it > 0 },
                canHold = c.details.can(Call.Details.CAPABILITY_HOLD),
            )
        }
    }

    private fun call(id: Int) = calls[id]

    /** Answers call [id] (audio only). */
    fun answer(id: Int) = call(id)?.answer(VideoProfile.STATE_AUDIO_ONLY)
    /** Rejects ringing call [id]. */
    fun reject(id: Int) = call(id)?.reject(false, null)
    /** Ends call [id]. */
    fun hangUp(id: Int) = call(id)?.disconnect()
    /** Holds call [id], or resumes it when held. */
    fun toggleHold(id: Int) = call(id)?.let { if (stateOf(it) == Call.STATE_HOLDING) it.unhold() else it.hold() }
    /** Sends one keypad tone on call [id]. */
    fun dtmf(id: Int, digit: Char) = call(id)?.run { playDtmfTone(digit); stopDtmfTone() }

    /** Mutes or unmutes the microphone. */
    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    /** Routes audio to the loudspeaker or back to the earpiece (call endpoints on Android 14+). */
    @Suppress("DEPRECATION")
    fun setSpeaker(on: Boolean) {
        val s = service ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val wanted = if (on) CallEndpoint.TYPE_SPEAKER else CallEndpoint.TYPE_EARPIECE
            val endpoint = s.endpoints.firstOrNull { it.endpointType == wanted }
                ?: s.endpoints.firstOrNull { !on && it.endpointType != CallEndpoint.TYPE_SPEAKER }
                ?: return
            s.requestCallEndpointChange(endpoint, s.mainExecutor) { }
        } else {
            s.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
        }
    }

    /** Updates the audio state from the in-call service callbacks. */
    internal fun onAudio(muted: Boolean, speaker: Boolean, canSpeaker: Boolean = true) =
        _audio.update { AudioUi(muted, speaker, canSpeaker) }
}
