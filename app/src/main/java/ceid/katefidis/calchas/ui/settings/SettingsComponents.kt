package ceid.katefidis.calchas.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.ui.components.GroupedItem
import ceid.katefidis.calchas.ui.components.SegmentedRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.SliderState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment

/** The large collapsing top bar of settings screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTopBar(title: String, onBack: () -> Unit, scroll: androidx.compose.material3.TopAppBarScrollBehavior) {
    LargeTopAppBar(
        title = { Text(title) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        scrollBehavior = scroll,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

/** A setting that opens something or shows a value; [index]/[count] place it in its group. */
@Composable
fun SettingRow(
    index: Int, count: Int, title: String, summary: String? = null, icon: ImageVector? = null,
    enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null,
    // Last, so that a trailing lambda at the call site is the click action. When it came before
    // `trailing`, a trailing lambda became the composable slot and ran on every composition:
    // scrolling the Language or Export row into view opened those screens by itself.
    onClick: (() -> Unit)? = null,
) {
    SegmentedRow(
        index, count, onClick = onClick, enabled = enabled,
        leading = icon?.let { { Icon(it, null, tint = MaterialTheme.colorScheme.primary) } },
        supporting = summary?.let { { Text(it) } },
        trailing = trailing,
    ) { Text(title) }
}

/** An on/off setting; the whole row toggles. */
@Composable
fun SwitchRow(index: Int, count: Int, title: String, summary: String?, checked: Boolean, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SegmentedRow(
        index, count, onClick = { onChange(!checked) }, enabled = enabled,
        leading = icon?.let { { Icon(it, null, tint = MaterialTheme.colorScheme.primary) } },
        supporting = summary?.let { { Text(it) } },
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    ) { Text(title) }
}

/** A numeric setting with its current value shown at the end of the title line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderRow(index: Int, count: Int, title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    GroupedItem(index, count) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            val state = remember(range, steps) { SliderState(value, steps, trackRange = range) }
            LaunchedEffect(value) { if (state.value != value) state.value = value }
            Slider(state, modifier = Modifier.padding(horizontal = 16.dp), onValueChange = { state.value = it; onChange(it) })
        }
    }
}
