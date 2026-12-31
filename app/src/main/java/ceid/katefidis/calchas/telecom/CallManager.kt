package ceid.katefidis.calchas.telecom

import android.telecom.TelecomManager
import android.telecom.PhoneAccountHandle
import android.os.Looper
import android.os.Handler
import android.annotation.SuppressLint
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
    /** The SIMs to choose from, while the call waits for that choice. */
    val sims: List<Sim> = emptyList(),
    /** Whether this call can be joined with another one now. */
    val canMerge: Boolean = false,
    val isConference: Boolean = false,
    /** The people in a conference; they are not listed as calls of their own. */
    val participants: List<Participant> = emptyList(),
    /** Short messages to decline with, as set in Android; empty when the caller cannot be sent one. */
    val replies: List<String> = emptyList(),
    /** The SIM the call is on, when the phone has more than one. */
    val sim: String? = null,
) {
    val needsSim get() = state == Call.STATE_SELECT_PHONE_ACCOUNT
    val isRinging get() = state == Call.STATE_RINGING
    val isActive get() = state == Call.STATE_ACTIVE
    val isOnHold get() = state == Call.STATE_HOLDING
    val isDialing get() = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_NEW
}

/** Someone in a conference call. [canHangUp] is false when the network does not let single people go. */
data class Participant(val id: Int, val name: String?, val canHangUp: Boolean)

/** A SIM (or other calling account) a call can be made with. */
data class Sim(val handle: PhoneAccountHandle, val label: String)

/** Labels that tell the SIMs apart: two of the same carrier have the same name, so theirs gets the number or the position. */
internal fun simLabels(sims: List<Pair<String?, String?>>): List<String> {
    val names = sims.mapIndexed { i, (label, _) -> label?.takeIf(String::isNotBlank) ?: "SIM ${i + 1}" }
    val numbers = sims.map { (_, number) -> number?.takeIf(String::isNotBlank) }
    return names.mapIndexed { i, name ->
        val same = names.indices.filter { names[it] == name }
        when {
            same.size == 1 -> name
            same.map { numbers[it] }.let { null !in it && it.toSet().size == it.size } -> "$name · ${numbers[i]}"
            else -> "$name · SIM ${i + 1}"
        }
    }
}

/** Whether the screen should go dark against the ear: during a call, but not on loudspeaker, while ringing or choosing a SIM. */
internal fun darkAtEar(calls: List<CallUi>, audio: AudioUi) = calls.any { !it.isRinging && !it.needsSim } && !audio.speaker

/** Audio state shown on the in-call screen. */
data class AudioUi(
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val canSpeaker: Boolean = true,
    /** Where the sound can go. */
    val outputs: List<AudioOutput> = emptyList(),
) {
    /** With a headset connected on or off is not enough: the user picks from [outputs]. */
    val hasChoice get() = outputs.any { it.kind == AudioOutput.Kind.BLUETOOTH } && outputs.size > 1
}

/** A place the sound of the call can go. [name] is that of a Bluetooth device, if known; [id] tells several apart. */
data class AudioOutput(val kind: Kind, val id: String, val active: Boolean, val name: String? = null) {
    enum class Kind { EARPIECE, SPEAKER, WIRED, BLUETOOTH }
}

/** Shared state between [CalchasInCallService], its notifications and the in-call screen. */
object CallManager {
    private val calls = LinkedHashMap<Int, Call>()
    private val _ui = MutableStateFlow<List<CallUi>>(emptyList())
    val ui: StateFlow<List<CallUi>> = _ui
    private val _audio = MutableStateFlow(AudioUi())
    val audio: StateFlow<AudioUi> = _audio
    private val names = HashMap<Int, Triple<String?, String?, String?>>()

    internal var service: CalchasInCallService? = null

    /** Every SIM of the phone, read again for each new call. */
    private var phoneSims: List<Sim> = emptyList()

    /** A stable id for [call] while it exists. */
    internal fun idOf(call: Call) = System.identityHashCode(call)

    /** The call state, read the way each Android version supports. */
    @Suppress("DEPRECATION")
    internal fun stateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    /** Tracks a new call. */
    internal fun add(call: Call) { calls[idOf(call)] = call; phoneSims = sims(null); publish() }
    /** Forgets a call that ended. */
    internal fun remove(call: Call) { calls.remove(idOf(call)); names.remove(idOf(call)); publish() }

    /** Forgets everything when Android unbinds the service, also if a call was not reported as removed. */
    internal fun clear() { calls.clear(); names.clear(); service = null; _audio.value = AudioUi(); publish() }

    /** Sets the caller's number, contact name and photo once they are resolved. */
    internal fun setIdentity(call: Call, number: String?, name: String?, photo: String?) {
        // The lookup can finish after a short call has ended; its name must not stay for another one.
        if (idOf(call) !in calls) return
        names[idOf(call)] = Triple(number, name, photo); publish()
    }

    /** Publishes the current calls to [ui]. */
    internal fun publish() {
        _ui.value = calls.values.filter { it.parent == null }.map { c ->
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
                sims = if (stateOf(c) == Call.STATE_SELECT_PHONE_ACCOUNT) sims(c) else emptyList(),
                canMerge = c.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || c.conferenceableCalls.isNotEmpty(),
                isConference = c.details.hasProperty(Call.Details.PROPERTY_CONFERENCE),
                replies = if (stateOf(c) == Call.STATE_RINGING && c.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) c.cannedTextResponses.orEmpty() else emptyList(),
                participants = c.children.map { p ->
                    val who = names[idOf(p)]
                    Participant(idOf(p), who?.second ?: who?.first ?: p.details.handle?.schemeSpecificPart, p.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE))
                },
                sim = phoneSims.takeIf { it.size > 1 }?.firstOrNull { it.handle == c.details.accountHandle }?.label,
            )
        }
    }

    private fun call(id: Int) = calls[id]

    /** The accounts Telecom offers for [call], or all that can call when it names none or there is no call. */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission") // the default Phone app may read them
    private fun sims(call: Call?): List<Sim> {
        val telecom = service?.getSystemService(TelecomManager::class.java) ?: return emptyList()
        val offered = call?.details?.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
        return try {
            val handles = offered?.takeIf { it.isNotEmpty() } ?: telecom.callCapablePhoneAccounts
            val labels = simLabels(handles.map { h -> telecom.getPhoneAccount(h).let { it?.label?.toString() to it?.address?.schemeSpecificPart } })
            handles.zip(labels, ::Sim)
        } catch (_: SecurityException) {
            offered.orEmpty().mapIndexed { i, h -> Sim(h, "SIM ${i + 1}") }
        }
    }

    /** Continues call [id] with the chosen SIM, for this call only. */
    fun chooseSim(id: Int, sim: Sim) { call(id)?.phoneAccountSelected(sim.handle, false) }

    /** Answers call [id] (audio only). */
    fun answer(id: Int) = call(id)?.answer(VideoProfile.STATE_AUDIO_ONLY)
    /** Rejects ringing call [id]. */
    fun reject(id: Int) = call(id)?.reject(false, null)
    /** Rejects ringing call [id]; Android sends the caller [message] by SMS. */
    fun rejectWith(id: Int, message: String) = call(id)?.reject(true, message)
    /** Ends call [id]. */
    fun hangUp(id: Int) = call(id)?.disconnect()
    /** Holds call [id], or resumes it when held. */
    fun toggleHold(id: Int) = call(id)?.let { if (stateOf(it) == Call.STATE_HOLDING) it.unhold() else it.hold() }
    /** Joins call [id] with the other one into a conference. */
    fun merge(id: Int) {
        val c = call(id) ?: return
        val other = c.conferenceableCalls.firstOrNull()
        if (other != null) c.conference(other) else c.mergeConference()
    }
    /** Sends one keypad tone on call [id]. */
    fun dtmf(id: Int, digit: Char) {
        val c = call(id) ?: return
        c.playDtmfTone(digit)
        // Phone menus miss tones that are too short.
        tones.removeCallbacksAndMessages(null)
        tones.postDelayed({ c.stopDtmfTone() }, TONE_MS)
    }
    private val tones = Handler(Looper.getMainLooper())
    private const val TONE_MS = 150L

    /** Mutes or unmutes the microphone. */
    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    /** Routes audio to the loudspeaker, or back to the headset (Bluetooth, then wired) or the earpiece. */
    @Suppress("DEPRECATION")
    fun setSpeaker(on: Boolean) {
        val s = service ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val wanted = if (on) listOf(CallEndpoint.TYPE_SPEAKER)
            else listOf(CallEndpoint.TYPE_BLUETOOTH, CallEndpoint.TYPE_WIRED_HEADSET, CallEndpoint.TYPE_EARPIECE)
            val endpoint = wanted.firstNotNullOfOrNull { type -> s.endpoints.firstOrNull { it.endpointType == type } } ?: return
            s.requestCallEndpointChange(endpoint, s.mainExecutor) { }
        } else {
            val bluetooth = (s.callAudioState?.supportedRouteMask ?: 0) and CallAudioState.ROUTE_BLUETOOTH != 0
            s.setAudioRoute(
                when {
                    on -> CallAudioState.ROUTE_SPEAKER
                    bluetooth -> CallAudioState.ROUTE_BLUETOOTH
                    else -> CallAudioState.ROUTE_WIRED_OR_EARPIECE
                },
            )
        }
    }

    /** Sends the sound to [output]. */
    @Suppress("DEPRECATION")
    fun setOutput(output: AudioOutput) {
        val s = service ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val endpoint = s.endpoints.firstOrNull { it.identifier.toString() == output.id } ?: return
            s.requestCallEndpointChange(endpoint, s.mainExecutor) { }
        } else {
            s.setAudioRoute(
                when (output.kind) {
                    AudioOutput.Kind.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                    AudioOutput.Kind.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
                    AudioOutput.Kind.WIRED, AudioOutput.Kind.EARPIECE -> CallAudioState.ROUTE_WIRED_OR_EARPIECE
                },
            )
        }
    }

    /** The outputs in a [CallAudioState], up to Android 13. */
    @Suppress("DEPRECATION")
    internal fun outputsOf(supported: Int, route: Int): List<AudioOutput> = listOf(
        CallAudioState.ROUTE_EARPIECE to AudioOutput.Kind.EARPIECE,
        CallAudioState.ROUTE_WIRED_HEADSET to AudioOutput.Kind.WIRED,
        CallAudioState.ROUTE_BLUETOOTH to AudioOutput.Kind.BLUETOOTH,
        CallAudioState.ROUTE_SPEAKER to AudioOutput.Kind.SPEAKER,
    ).filter { (bit, _) -> supported and bit != 0 }.map { (bit, kind) -> AudioOutput(kind, kind.name, active = route == bit) }

    /** Updates the audio state from the in-call service callbacks. */
    internal fun onAudio(muted: Boolean, speaker: Boolean, canSpeaker: Boolean = true, outputs: List<AudioOutput> = _audio.value.outputs) =
        _audio.update { AudioUi(muted, speaker, canSpeaker, outputs) }
}
