package ceid.katefidis.calchas.ui.dialpad

import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.components.isolate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import android.content.ClipboardManager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.ui.components.Avatar
import ceid.katefidis.calchas.ui.components.LimitedFontScale
import ceid.katefidis.calchas.ui.components.SegmentedRow
import ceid.katefidis.calchas.ui.theme.CallGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KEYS = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

/** Twelve-key pad with letters and haptic feedback. Holding 0 gives "+", holding 1 calls the voicemail. */
@Composable
fun Keypad(onKey: (Char) -> Unit, modifier: Modifier = Modifier, onLongZero: (() -> Unit)? = null, onLongOne: (() -> Unit)? = null) {
    Column(modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { (digit, letters) -> Key(digit, letters, Modifier.weight(1f), onKey, when (digit) { "0" -> onLongZero; "1" -> onLongOne; else -> null }) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, modifier: Modifier, onKey: (Char) -> Unit, onLong: (() -> Unit)?) {
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.aspectRatio(1.5f).clip(CircleShape).combinedClickable(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.VirtualKey); onKey(digit[0]) },
            onLongClickLabel = if (digit == "1" && onLong != null) stringResource(R.string.voicemail) else null,
            onLongClick = onLong?.let { { haptics.performHapticFeedback(HapticFeedbackType.LongPress); it() } },
        ),
    ) {
        // The digits are large already, and at the largest text sizes the letters would not fit in the key.
        LimitedFontScale(1.15f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(digit, fontSize = 28.sp, style = MaterialTheme.typography.headlineSmall)
                if (digit == "1" && onLong != null) Icon(Icons.Default.Voicemail, null, Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                if (letters.isNotEmpty()) Text(letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** What can be dialled in a copied [text]: its digits, *, # and a leading +. Empty when there is no number in it. */
internal fun dialable(text: CharSequence?): String {
    val number = text?.toString()?.substringAfter("tel:").orEmpty().trim()
    // A sentence is not a number, even if it has digits in it.
    if (number.length > 40 || number.any(Char::isLetter)) return ""
    val keys = number.mapNotNull { c -> if (c.isDigit()) Character.getNumericValue(c).digitToChar() else c.takeIf { it in "*#+" } }
    return keys.filterIndexed { i, c -> c != '+' || i == 0 }.joinToString("")
}

/** A number another app asked to dial (a tel: link). A new object each time, so the same link works twice. */
class DialRequest(private val number: String) {
    var taken = false
        private set

    /** The number the first time, then null: what the user typed since must not be overwritten. */
    fun take(): String? = number.takeIf { !taken }.also { taken = true }
}

/** The keypad tab: matching contacts, the number, the pad and a call button. [typed] is the number, kept by the caller. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DialpadContent(request: DialRequest?, typed: MutableState<String> = rememberSaveable { mutableStateOf("") }, onCall: (Boolean) -> Unit) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    var number by typed
    // Set, not used as the initial value: that would lose to the saved one when Android restores the app for this link.
    LaunchedEffect(request) { request?.take()?.let { number = it } }
    val matches by produceState(emptyList(), number) {
        value = withContext(Dispatchers.IO) { if (number.length < 3) emptyList() else graph.contacts.search(number).take(3) }
    }

    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboard.current
    // Only whether there is text: reading it would make Android announce it each time the keypad opens.
    var canPaste by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused // Android tells it only to the window in front
    LaunchedEffect(focused) {
        if (focused) canPaste = context.getSystemService(ClipboardManager::class.java).primaryClipDescription?.hasMimeType("text/*") == true
    }

    fun call(raw: String) {
        // Dialled exactly as typed and before anything else: short numbers such as 112 and codes such
        // as *123# belong to no person, and an emergency call must not wait for the contacts.
        val ok = graph.launcher.start(Channel.CALL, raw)
        // Otherwise the next number typed would be added to this one.
        if (ok) number = ""
        if (ok) scope.launch {
            withContext(Dispatchers.IO) { graph.contacts.forNumber(raw) }?.let { graph.repository.recordChoice(it, Channel.CALL, Origin.DIALPAD) }
        }
        onCall(ok)
    }

    val suggestions: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            itemsIndexed(matches, key = { _, p -> p.key }) { i, p ->
                SegmentedRow(
                    i, matches.size,
                    onClick = { p.number?.let(::call) },
                    leading = { Avatar(p.name, p.photoUri, size = 40.dp) },
                    supporting = { p.number?.let { Text(ltr(it)) } },
                ) { Text(isolate(p.name)) }
            }
        }
    }
    val entry: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(48.dp))
            Text(
                ltr(number.ifEmpty { " " }),
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                // The last digits are the ones being typed: a long number shrinks instead of losing them.
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(48.dp)) {
                if (number.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                            role = Role.Button,
                            onLongClickLabel = stringResource(R.string.clear),
                            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); number = "" },
                            onClick = { number = number.dropLast(1) },
                        ),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.delete_digit)) }
                } else if (canPaste) {
                    IconButton(onClick = {
                        scope.launch { number = dialable(clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text) }
                    }) { Icon(Icons.Default.ContentPaste, stringResource(R.string.paste)) }
                }
            }
        }
    }
    val pad: @Composable (Modifier) -> Unit = { modifier ->
        Keypad(
            modifier = modifier,
            onKey = { number += it },
            onLongZero = { number += "+" },
            // Only as the first key, so that a slow press inside a number does not call anyone.
            onLongOne = { if (number.isEmpty()) onCall(graph.launcher.voicemail()) else number += "1" },
        )
    }
    val callButton: @Composable () -> Unit = {
        LargeFloatingActionButton(
            onClick = { if (number.isNotEmpty()) call(number) },
            containerColor = CallGreen,
            contentColor = Color.White,
            shape = RoundedCornerShape(32.dp),
            elevation = FloatingActionButtonDefaults.elevation(0.dp),
            modifier = Modifier.padding(bottom = 20.dp).height(72.dp).widthIn(min = 128.dp),
        ) { Icon(Icons.Default.Call, stringResource(R.string.channel_call), Modifier.size(32.dp)) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        if (height < 520.dp && maxWidth >= 520.dp) {
            // A phone on its side: the number and the call button beside the keys.
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    suggestions(Modifier.weight(1f))
                    entry()
                    callButton()
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
                    // As wide as lets all four rows fit in the height; below that the pad scrolls.
                    pad(Modifier.widthIn(max = ((height - 30.dp) * 1.125f + 76.dp).coerceAtLeast(280.dp)))
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                suggestions(Modifier.weight(1f))
                entry()
                pad(Modifier)
                Spacer(Modifier.height(20.dp))
                callButton()
            }
        }
    }
}
