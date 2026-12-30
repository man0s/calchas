package ceid.katefidis.calchas.ui.home

import ceid.katefidis.calchas.predictor.CallAdvice
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.Schedule
import android.text.format.DateFormat
import java.util.Calendar
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Block
import android.text.format.DateUtils
import ceid.katefidis.calchas.data.Person
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.RecentEntry
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.ui.components.Avatar
import ceid.katefidis.calchas.ui.components.ChannelIcon
import ceid.katefidis.calchas.ui.components.DirectionIcon
import ceid.katefidis.calchas.ui.components.SegmentedRow
import ceid.katefidis.calchas.ui.components.channelLabel
import ceid.katefidis.calchas.ui.components.relativeTime
import ceid.katefidis.calchas.ui.components.displayName
import ceid.katefidis.calchas.ui.components.isolate
import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.components.sharedBounds
import ceid.katefidis.calchas.ui.components.sharedElement

/**
 * Who someone is and how to reach them: the predicted channel as the main action, the other
 * channels beside it and your recent history with them. Full screen on phones (growing out of
 * the tapped avatar), the detail pane on tablets and unfolded foldables.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetail(
    selection: Selection,
    history: List<RecentEntry>,
    showPhotos: Boolean,
    onCommunicate: (Channel, String?) -> Unit,
    onAddContact: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onBlock: (Boolean) -> Unit = {},
) {
    val person = selection.person
    var picked by rememberSaveable(selection.sourceId) { mutableStateOf(selection.picked) }
    var confirmBlock by remember { mutableStateOf(false) }
    if (confirmBlock) BlockDialog(person, onConfirm = { confirmBlock = false; onBlock(true) }, onDismiss = { confirmBlock = false })
    val numberFor = { channel: Channel -> person.numberFor(channel, picked, selection.lastUsed[channel]) }
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(displayName(person), person.photoUri, size = 112.dp, showPhoto = showPhotos, modifier = Modifier.sharedElement("avatar:${selection.sourceId}"))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        isolate(displayName(person)),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.sharedBounds("name:${selection.sourceId}"),
                    )
                    if (person.numbers.size > 1) {
                        Numbers(person, selected = picked ?: numberFor(selection.channels.first()), selection.channels) { picked = it }
                    } else {
                        person.number?.takeIf { it != person.name }?.let { Text(ltr(it), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Spacer(Modifier.height(28.dp))
                    val number = person.number
                    if (number == null) {
                        if (!person.isHidden) Text(stringResource(R.string.no_number), textAlign = TextAlign.Center)
                    } else {
                        Actions(selection.channels) { onCommunicate(it, numberFor(it)) }
                        selection.advice?.let { Advice(it) }
                        if (!person.isContact) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { onAddContact(number) }) {
                                Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.add_contact))
                            }
                        }
                    }
                }
            }
            if (history.isNotEmpty()) {
                item(key = "history") {
                    Text(
                        stringResource(R.string.history),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp),
                    )
                }
                itemsIndexed(history, key = { _, r -> "h" + r.interaction.channel + r.interaction.timestampMillis }) { i, r ->
                    SegmentedRow(
                        i, history.size,
                        leading = { ChannelIcon(r.interaction.channel, Modifier.size(24.dp), MaterialTheme.colorScheme.primary) },
                        supporting = {
                            val time = relativeTime(r.interaction.timestampMillis)
                            Text(if (r.seconds > 0) "$time · ${DateUtils.formatElapsedTime(r.seconds)}" else time)
                        },
                        trailing = { DirectionIcon(r.interaction.direction, Modifier.size(20.dp)) },
                    ) { Text(channelLabel(r.interaction.channel)) }
                }
            }
            selection.blocked?.let { blocked ->
                item(key = "block") {
                    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                        TextButton(
                            onClick = { if (blocked) onBlock(false) else confirmBlock = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(Icons.Default.Block, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (blocked) R.string.unblock else R.string.block))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockDialog(person: Person, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.block_title, isolate(person.name))) },
        text = { Text(stringResource(R.string.block_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.block)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The numbers of a contact who has several. The [selected] one is used for calls and SMS, and for
 * messengers that have not said which number they know. Each number carries the icons of the
 * [channels] known to have it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Numbers(person: Person, selected: String?, channels: List<Channel>, onPick: (String) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        person.numbers.forEach { n ->
            val known = channels.filter { n in person.messengerNumbers[it].orEmpty() }
            FilterChip(
                selected = n == selected,
                onClick = { onPick(n) },
                label = { Text(ltr(n)) },
                trailingIcon = if (known.isEmpty()) null else {
                    { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { known.forEach { ChannelIcon(it, Modifier.size(16.dp)) } } }
                },
            )
        }
    }
}

/** When this person usually picks up, from the user's own calls to them. */
@Composable
private fun Advice(advice: CallAdvice) {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    fun time(hour: Int) = format.format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour % 24); set(Calendar.MINUTE, 0) }.time)
    Surface(
        Modifier.fillMaxWidth().padding(top = 16.dp).testTag("call_advice"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                if (advice.now) stringResource(R.string.advice_now)
                else stringResource(R.string.advice_later, isolate(time(advice.fromHour)), isolate(time(advice.toHour))),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Actions(channels: List<Channel>, onCommunicate: (Channel) -> Unit) {
    val first = channels.first()
    Button(
        onClick = { onCommunicate(first) },
        modifier = Modifier.fillMaxWidth().height(64.dp),
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        ChannelIcon(first, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimary)
        Spacer(Modifier.width(10.dp))
        Text(channelLabel(first), style = MaterialTheme.typography.titleMedium)
    }
    Text(
        stringResource(R.string.predicted_channel),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        channels.drop(1).forEach { ch ->
            FilledTonalButton(onClick = { onCommunicate(ch) }, modifier = Modifier.weight(1f).height(56.dp)) {
                ChannelIcon(ch, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

/** The detail pane before anyone is picked (two-pane layout). */
@Composable
fun PersonDetailPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.TouchApp, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.select_person),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
