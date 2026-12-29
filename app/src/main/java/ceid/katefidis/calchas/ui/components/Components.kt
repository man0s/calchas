package ceid.katefidis.calchas.ui.components

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import ceid.katefidis.calchas.data.PhotoCache
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.layout.requiredSize
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

/** A circular contact photo, or the first letter on a tonal colour picked from the name. */
@Composable
fun Avatar(name: String, photoUri: Uri?, modifier: Modifier = Modifier, size: Dp = 48.dp, showPhoto: Boolean = true) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val shown = photoUri.takeIf { showPhoto }
    val photo by produceState(shown?.let { PhotoCache.get(it, pixels) }, shown, pixels) {
        value = shown?.let { PhotoCache.get(it, pixels) ?: withContext(Dispatchers.IO) { PhotoCache.load(context.contentResolver, it, pixels) } }
    }
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
    )
    val (bg, fg) = palette[name.hashCode().absoluteValue % palette.size]
    Box(modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        val bitmap = photo
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            val initial = name.firstOrNull { it.isLetter() }?.uppercase()
            if (initial != null) {
                Text(initial, color = fg, fontSize = (size.value * 0.42f).sp, style = MaterialTheme.typography.titleMedium)
            } else {
                // A bare number has no initial: show a person outline instead of "#".
                Icon(Icons.Default.Person, contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.55f))
            }
        }
    }
}

/** The icon of a communication channel (brand icons for messengers). */
@Composable
fun ChannelIcon(channel: Channel, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val description = channelLabel(channel)
    when (channel) {
        Channel.CALL -> Icon(Icons.Default.Call, description, modifier, tint)
        Channel.SMS -> Icon(Icons.Default.Sms, description, modifier, tint)
        Channel.VIBER -> Icon(painterResource(R.drawable.ic_viber_24dp), description, modifier, Color.Unspecified)
        Channel.WHATSAPP -> Icon(painterResource(R.drawable.ic_whatsapp_24dp), description, modifier, Color.Unspecified)
        Channel.SIGNAL, Channel.TELEGRAM -> Icon(Icons.AutoMirrored.Filled.Chat, description, modifier, tint)
    }
}

/** An arrow for outgoing and incoming, in red for missed. */
@Composable
fun DirectionIcon(direction: Direction, modifier: Modifier = Modifier) {
    when (direction) {
        Direction.OUTGOING -> Icon(Icons.AutoMirrored.Filled.CallMade, stringResource(R.string.direction_outgoing), modifier, MaterialTheme.colorScheme.onSurfaceVariant)
        Direction.INCOMING -> Icon(Icons.AutoMirrored.Filled.CallReceived, stringResource(R.string.direction_incoming), modifier, MaterialTheme.colorScheme.onSurfaceVariant)
        Direction.MISSED -> Icon(Icons.AutoMirrored.Filled.CallMissed, stringResource(R.string.direction_missed), modifier, MaterialTheme.colorScheme.error)
    }
}

/** The localised name of a channel. */
@Composable
fun channelLabel(channel: Channel): String = stringResource(
    when (channel) {
        Channel.CALL -> R.string.channel_call
        Channel.SMS -> R.string.channel_sms
        Channel.VIBER -> R.string.channel_viber
        Channel.WHATSAPP -> R.string.channel_whatsapp
        Channel.SIGNAL -> R.string.channel_signal
        Channel.TELEGRAM -> R.string.channel_telegram
    },
)

/** The name to show for [person]; callers who hid their number have none of their own. */
@Composable
fun displayName(person: ceid.katefidis.calchas.data.Person): String = if (person.isHidden) stringResource(R.string.unknown_caller) else person.name

/** "5 minutes ago", "Yesterday" and so on, in the app's language. */
fun relativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String =
    DateUtils.getRelativeTimeSpanString(timestamp, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()

/**
 * A phone number always reads left to right, also in Arabic: wrapped in a left-to-right isolate
 * so "+30 694 123 4567" does not come out as "4567 123 694 30+".
 */
fun ltr(number: String): String = "\u2066$number\u2069"

/** A name keeps its own direction inside text of the other direction (first strong isolate). */
fun isolate(name: String): String = "\u2068$name\u2069"

/**
 * The Calchas mark: the launcher icon's crystal ball on its indigo background, as a circle.
 * The adaptive icon's layers are 108 dp with the visible part in the middle 72 dp, hence the 1.5 scale.
 */
@Composable
fun AppLogo(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        val layer = Modifier.requiredSize(size * 1.5f)
        Image(painterResource(R.drawable.ic_launcher_background), null, layer)
        Image(painterResource(R.drawable.ic_launcher_foreground), null, layer)
    }
}

/**
 * Elapsed time in the locale's narrowest form ("47m", "47λ", "2 ч"), for tight spaces such as
 * the suggestion tiles, where "ago" is implied.
 */
@Composable
fun compactElapsed(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val minutes = ((now - timestamp) / 60_000L).coerceAtLeast(1)
    val (value, unit) = when {
        minutes < 60 -> minutes to android.icu.util.MeasureUnit.MINUTE
        minutes < 24 * 60 -> minutes / 60 to android.icu.util.MeasureUnit.HOUR
        minutes < 7 * 24 * 60 -> minutes / (24 * 60) to android.icu.util.MeasureUnit.DAY
        else -> minutes / (7 * 24 * 60) to android.icu.util.MeasureUnit.WEEK
    }
    // Creating a formatter is slow; the text changes once a minute at most.
    return remember(locale, value, unit) {
        android.icu.text.MeasureFormat.getInstance(locale, android.icu.text.MeasureFormat.FormatWidth.NARROW)
            .format(android.icu.util.Measure(value, unit))
    }
}

/** A short label for why someone is suggested; null for reasons the time already conveys (recent, frequent). */
@Composable
fun reasonLabel(reason: ceid.katefidis.calchas.predictor.Reason?): String? = when (reason) {
    ceid.katefidis.calchas.predictor.Reason.MISSED_CALL -> stringResource(R.string.reason_missed_call)
    ceid.katefidis.calchas.predictor.Reason.UNREPLIED_MESSAGE -> stringResource(R.string.reason_unreplied)
    ceid.katefidis.calchas.predictor.Reason.REDIAL -> stringResource(R.string.reason_redial)
    ceid.katefidis.calchas.predictor.Reason.USUAL_TIME -> stringResource(R.string.reason_usual_time)
    ceid.katefidis.calchas.predictor.Reason.USUAL_DAY -> stringResource(R.string.reason_usual_day)
    ceid.katefidis.calchas.predictor.Reason.DUE -> stringResource(R.string.reason_due)
    ceid.katefidis.calchas.predictor.Reason.AFTER_PREVIOUS -> stringResource(R.string.reason_after_previous)
    ceid.katefidis.calchas.predictor.Reason.RECENT, ceid.katefidis.calchas.predictor.Reason.FREQUENT, null -> null
}
