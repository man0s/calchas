package ceid.katefidis.calchas.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private fun Modifier.rowPadding() = padding(horizontal = 16.dp, vertical = ListItemDefaults.SegmentedGap / 2)

/**
 * One row of a Material 3 Expressive segmented list (as in Android 16 Settings): large outer
 * corners, small inner corners that morph when pressed. Clickable when [onClick] is set.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedRow(
    index: Int,
    count: Int,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    headline: @Composable () -> Unit,
) {
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val modifier = Modifier.rowPadding().fillMaxWidth()
    if (onClick != null) {
        ListItem(
            onClick = onClick, modifier = modifier, enabled = enabled,
            leadingContent = leading, supportingContent = supporting, trailingContent = trailing,
            shapes = shapes, colors = colors, content = headline,
        )
    } else {
        ListItem(
            modifier = modifier, enabled = enabled,
            leadingContent = leading, supportingContent = supporting, trailingContent = trailing,
            shapes = shapes, colors = colors, content = headline,
        )
    }
}

/** A segmented-list container for custom content (sliders, pickers). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupedItem(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = ListItemDefaults.segmentedShapes(index, count).shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.rowPadding().fillMaxWidth(),
    ) { content() }
}

/** A titled section of segmented rows. */
@Composable
fun Section(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 32.dp, top = 8.dp, bottom = 8.dp),
            )
        }
        content()
    }
}
