package ceid.katefidis.calchas.ui.incall

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.FilledTonalButton
import ceid.katefidis.calchas.ui.components.isolate
import ceid.katefidis.calchas.ui.components.ltr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.telecom.AudioOutput
import ceid.katefidis.calchas.telecom.AudioUi
import ceid.katefidis.calchas.telecom.CallManager
import ceid.katefidis.calchas.telecom.CallUi
import ceid.katefidis.calchas.ui.components.Avatar
import ceid.katefidis.calchas.ui.dialpad.Keypad
import ceid.katefidis.calchas.ui.theme.CallGreen
import ceid.katefidis.calchas.ui.theme.CallRed
import kotlinx.coroutines.delay

/** Incoming call (answer/decline) or ongoing call (mute, speaker, hold, keypad, hang up) for [calls]. */
@Composable
fun InCallScreen(calls: List<CallUi>, audio: AudioUi, onAddCall: () -> Unit = {}) {
    val primary = calls.firstOrNull { it.isRinging } ?: calls.firstOrNull { it.needsSim } ?: calls.lastOrNull { it.isActive || it.isDialing } ?: calls.firstOrNull() ?: return
    val others = calls.filter { it.id != primary.id }
    var keypad by remember { mutableStateOf(false) }
    var digits by remember { mutableStateOf("") }

    var replying by remember(primary.id) { mutableStateOf(false) }
    if (replying && primary.isRinging) ReplyDialog(primary.replies, onSend = { replying = false; CallManager.rejectWith(primary.id, it) }, onDismiss = { replying = false })

    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(audio.hasChoice) { if (!audio.hasChoice) choosing = false } // or it would come back with the next headset
    if (choosing && audio.hasChoice) OutputDialog(audio.outputs, onPick = { choosing = false; CallManager.setOutput(it) }, onDismiss = { choosing = false })

    // Who is calling and for how long. [compact] on short screens, where the keypad needs the room.
    val info: @Composable (Boolean) -> Unit = { compact ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            others.forEach { o ->
                val resume = Modifier.clickable(enabled = o.isOnHold && !primary.isRinging, onClickLabel = stringResource(R.string.swap_calls)) { CallManager.toggleHold(o.id) }
                Text(
                    modifier = resume.padding(12.dp),
                    text =
                    stringResource(R.string.other_call, titleOf(o), stringResource(
                        when {
                            o.isOnHold -> R.string.call_on_hold
                            o.isRinging -> R.string.incoming_call
                            o.needsSim -> R.string.choose_sim
                            else -> R.string.call_ongoing
                        },
                    )),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!compact) Spacer(Modifier.height(32.dp))
            val title = titleOf(primary)
            if (!compact || !keypad) {
                Avatar(title, primary.photoUri?.let(android.net.Uri::parse), size = if (compact) 72.dp else 112.dp)
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (primary.name != null) primary.number?.let { Text(ltr(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.height(8.dp))
            Text(status(primary), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            primary.sim?.let {
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SimCard, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text(isolate(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            primary.participants.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name?.let(::isolate) ?: stringResource(R.string.unknown_caller), style = MaterialTheme.typography.bodyLarge)
                    if (p.canHangUp) IconButton(onClick = { CallManager.hangUp(p.id) }) { Icon(Icons.Default.CallEnd, stringResource(R.string.hang_up), tint = CallRed) }
                    else Spacer(Modifier.height(48.dp))
                }
            }
            if (keypad) Text(digits, style = MaterialTheme.typography.headlineSmall)
        }
    }
    // What there is to choose during the call: a SIM, the keypad, or mute, speaker and hold.
    val options: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (primary.needsSim) {
                primary.sims.forEach { sim ->
                    FilledTonalButton(onClick = { CallManager.chooseSim(primary.id, sim) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(56.dp)) {
                        Text(sim.label)
                    }
                }
            } else if (keypad) {
                Keypad(onKey = { d -> digits += d; CallManager.dtmf(primary.id, d) })
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle(Icons.Default.MicOff, stringResource(R.string.mute), audio.muted) { CallManager.setMuted(!audio.muted) }
                    if (audio.hasChoice) Toggle(outputIcon(audio.outputs.firstOrNull { it.active }?.kind), stringResource(R.string.audio_output), !audio.outputs.any { it.active && it.kind == AudioOutput.Kind.EARPIECE }) { choosing = true }
                    else if (audio.canSpeaker) Toggle(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.speaker), audio.speaker) { CallManager.setSpeaker(!audio.speaker) }
                    if (primary.canHold) Toggle(Icons.Default.Pause, stringResource(R.string.hold), primary.isOnHold) { CallManager.toggleHold(primary.id) }
                }
            }
        }
    }
    // Answering and ending the call. Always on screen, whatever else has to scroll.
    val actions: @Composable () -> Unit = {
        if (primary.isRinging) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (primary.replies.isNotEmpty()) {
                    TextButton(onClick = { replying = true }, modifier = Modifier.padding(bottom = 16.dp)) {
                        Icon(Icons.Default.Sms, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reply_message))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundAction(Icons.Default.CallEnd, stringResource(R.string.decline), CallRed) { CallManager.reject(primary.id) }
                    RoundAction(Icons.Default.Call, stringResource(R.string.answer), CallGreen) { CallManager.answer(primary.id) }
                }
            }
        } else if (primary.needsSim) {
            RoundAction(Icons.Default.CallEnd, stringResource(R.string.cancel), CallRed) { CallManager.hangUp(primary.id) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Toggle(Icons.Default.Dialpad, stringResource(R.string.keypad), keypad) { keypad = !keypad }
                RoundAction(Icons.Default.CallEnd, stringResource(R.string.hang_up), CallRed) { CallManager.hangUp(primary.id) }
                when {
                    primary.canMerge -> Toggle(Icons.AutoMirrored.Filled.CallMerge, stringResource(R.string.merge_calls), false) { CallManager.merge(primary.id) }
                    others.isEmpty() && !primary.isDialing -> Toggle(Icons.Default.AddIcCall, stringResource(R.string.add_call), false, onAddCall)
                    else -> Spacer(Modifier.size(64.dp))
                }
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val short = maxHeight < 520.dp
            if (short && maxWidth >= 520.dp) {
                // A phone on its side: the caller on one half, the buttons on the other.
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) { info(true) }
                        if (!primary.isRinging) actions()
                    }
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
                        if (primary.isRinging) actions() else options()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        info(short)
                        if (short && !primary.isRinging) options() // split screen
                    }
                    if (!short && !primary.isRinging) {
                        options()
                        Spacer(Modifier.height(if (keypad && !primary.needsSim) 16.dp else 24.dp))
                    }
                    actions()
                    if (!short) Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun outputIcon(kind: AudioOutput.Kind?): ImageVector = when (kind) {
    AudioOutput.Kind.BLUETOOTH -> Icons.Default.BluetoothAudio
    AudioOutput.Kind.WIRED -> Icons.Default.Headset
    AudioOutput.Kind.EARPIECE -> Icons.Default.PhoneInTalk
    AudioOutput.Kind.SPEAKER, null -> Icons.AutoMirrored.Filled.VolumeUp
}

/** Where the sound goes: the phone at the ear, its loudspeaker or a headset. */
@Composable
private fun OutputDialog(outputs: List<AudioOutput>, onPick: (AudioOutput) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_output)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                outputs.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().selectable(o.active, role = Role.RadioButton) { onPick(o) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(outputIcon(o.kind), null)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            o.name ?: stringResource(
                                when (o.kind) {
                                    AudioOutput.Kind.EARPIECE -> R.string.audio_phone
                                    AudioOutput.Kind.SPEAKER -> R.string.speaker
                                    AudioOutput.Kind.WIRED -> R.string.audio_headset
                                    AudioOutput.Kind.BLUETOOTH -> R.string.audio_bluetooth
                                },
                            ),
                            Modifier.weight(1f),
                        )
                        RadioButton(o.active, onClick = null)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The messages to decline with. Android keeps the list; the Phone settings of the system can change it. */
@Composable
private fun ReplyDialog(replies: List<String>, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reply_message)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                replies.forEach { r -> TextButton(onClick = { onSend(r) }, modifier = Modifier.fillMaxWidth()) { Text(r, Modifier.fillMaxWidth()) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun titleOf(call: CallUi): String = when {
    call.isConference -> stringResource(R.string.conference_call)
    else -> call.name?.let(::isolate) ?: call.number?.let(::ltr) ?: stringResource(R.string.unknown_caller)
}

@Composable
private fun status(call: CallUi): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.connectedAtMillis) {
        while (call.connectedAtMillis != null) { now = System.currentTimeMillis(); delay(1_000) }
    }
    return when {
        call.isRinging -> stringResource(R.string.incoming_call)
        call.needsSim -> stringResource(R.string.choose_sim)
        call.isDialing -> stringResource(R.string.calling)
        call.isOnHold -> stringResource(R.string.call_on_hold)
        call.connectedAtMillis != null -> {
            android.text.format.DateUtils.formatElapsedTime(((now - call.connectedAtMillis) / 1000).coerceAtLeast(0))
        }
        else -> stringResource(R.string.call_ongoing)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingActionButton(onClick = onClick, containerColor = color, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)) {
            Icon(icon, label, Modifier.size(32.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Toggle(icon: ImageVector, label: String, checked: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconToggleButton(checked = checked, onCheckedChange = { onClick() }, modifier = Modifier.size(64.dp)) { Icon(icon, label) }
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}
