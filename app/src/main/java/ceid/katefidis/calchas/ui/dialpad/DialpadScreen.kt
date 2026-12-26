package ceid.katefidis.calchas.ui.dialpad

import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.components.isolate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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

/** Twelve-key pad with letters, haptic feedback and long-press 0 for "+". */
@Composable
fun Keypad(onKey: (Char) -> Unit, modifier: Modifier = Modifier, onLongZero: (() -> Unit)? = null) {
    Column(modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { (digit, letters) -> Key(digit, letters, Modifier.weight(1f), onKey, if (digit == "0") onLongZero else null) }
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
            onLongClick = onLong?.let { { haptics.performHapticFeedback(HapticFeedbackType.LongPress); it() } },
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(digit, fontSize = 28.sp, style = MaterialTheme.typography.headlineSmall)
            if (letters.isNotEmpty()) Text(letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A number another app asked to dial (a tel: link). A new object each time, so the same link works twice. */
class DialRequest(val number: String)

/** The keypad tab: matching contacts, the number, the pad and a call button. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DialpadContent(request: DialRequest?, onCall: (Boolean) -> Unit) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    var number by rememberSaveable(request) { mutableStateOf(request?.number.orEmpty()) }
    val matches by produceState(emptyList(), number) {
        value = withContext(Dispatchers.IO) { if (number.length < 3) emptyList() else graph.contacts.search(number).take(3) }
    }

    fun call(raw: String) {
        // Dialled exactly as typed and before anything else: short numbers such as 112 and codes such
        // as *123# belong to no person, and an emergency call must not wait for the contacts.
        val ok = graph.launcher.start(Channel.CALL, raw)
        if (ok) scope.launch {
            withContext(Dispatchers.IO) { graph.contacts.forNumber(raw) }?.let { graph.repository.recordChoice(it, Channel.CALL, Origin.DIALPAD) }
        }
        onCall(ok)
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            itemsIndexed(matches, key = { _, p -> p.key }) { i, p ->
                SegmentedRow(
                    i, matches.size,
                    onClick = { p.number?.let(::call) },
                    leading = { Avatar(p.name, p.photoUri, size = 40.dp) },
                    supporting = { p.number?.let { Text(ltr(it)) } },
                ) { Text(isolate(p.name)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(48.dp))
            Text(
                ltr(number.ifEmpty { " " }),
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(48.dp)) {
                if (number.isNotEmpty()) {
                    IconButton(onClick = { number = number.dropLast(1) }) {
                        Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.delete_digit))
                    }
                }
            }
        }
        Keypad(onKey = { number += it }, onLongZero = { number += "+" })
        Spacer(Modifier.height(20.dp))
        LargeFloatingActionButton(
            onClick = { if (number.isNotEmpty()) call(number) },
            containerColor = CallGreen,
            contentColor = Color.White,
            shape = RoundedCornerShape(32.dp),
            elevation = FloatingActionButtonDefaults.elevation(0.dp),
            modifier = Modifier.padding(bottom = 20.dp).height(72.dp).widthIn(min = 128.dp),
        ) { Icon(Icons.Default.Call, stringResource(R.string.channel_call), Modifier.size(32.dp)) }
    }
}
