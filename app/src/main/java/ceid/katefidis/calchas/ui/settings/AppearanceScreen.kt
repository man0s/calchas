package ceid.katefidis.calchas.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.ColorPreset
import ceid.katefidis.calchas.data.ColorSource
import ceid.katefidis.calchas.data.ContrastOption
import ceid.katefidis.calchas.data.PaletteStyleOption
import ceid.katefidis.calchas.data.ThemeMode
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.ui.components.GroupedItem
import ceid.katefidis.calchas.ui.components.Section
import ceid.katefidis.calchas.ui.theme.ThemeChoice
import ceid.katefidis.calchas.ui.theme.colorSchemeFor
import ceid.katefidis.calchas.ui.theme.isDark
import ceid.katefidis.calchas.ui.theme.supportsWallpaperColors
import kotlinx.coroutines.launch

/**
 * Theme settings: light/dark/system, pure black, key color (wallpaper, presets or a custom
 * hue), Material palette style, contrast and color spec. The app re-themes live.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val graph = LocalContext.current.graph
    val s by graph.settings.settings.collectAsStateWithLifecycle(UserSettings())
    val scope = rememberCoroutineScope()
    fun update(f: (UserSettings) -> UserSettings) = scope.launch { graph.settings.update(f) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val choice = ThemeChoice.of(s)
    val dark = isDark(s.themeMode)

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { SettingsTopBar(stringResource(R.string.appearance), onBack, scroll) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { Preview() }
            item {
                Section(stringResource(R.string.theme_mode)) {
                    GroupedItem(0, 2) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp)) {
                            ThemeMode.entries.forEachIndexed { i, m ->
                                SegmentedButton(
                                    selected = s.themeMode == m,
                                    onClick = { update { it.copy(themeMode = m) } },
                                    shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                                ) { Text(stringResource(themeModeLabel(m))) }
                            }
                        }
                    }
                    SwitchRow(1, 2, stringResource(R.string.amoled), stringResource(R.string.amoled_summary), s.amoled, Icons.Default.DarkMode) { v ->
                        update { it.copy(amoled = v) }
                    }
                }
            }
            item {
                Section(stringResource(R.string.color_source)) {
                    GroupedItem(0, 2) {
                        Column(Modifier.padding(16.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (supportsWallpaperColors) {
                                    Swatch(
                                        choice.copy(source = ColorSource.WALLPAPER), dark,
                                        selected = s.colorSource == ColorSource.WALLPAPER,
                                        label = stringResource(R.string.wallpaper_colors),
                                        badge = true,
                                    ) { update { it.copy(colorSource = ColorSource.WALLPAPER) } }
                                }
                                ColorPreset.entries.forEach { p ->
                                    Swatch(
                                        choice.copy(source = ColorSource.PRESET, seed = p.argb), dark,
                                        selected = s.colorSource == ColorSource.PRESET && s.seedColor == p.argb,
                                        label = stringResource(presetLabel(p)),
                                    ) { update { it.copy(colorSource = ColorSource.PRESET, seedColor = p.argb) } }
                                }
                            }
                        }
                    }
                    GroupedItem(1, 2) { CustomColor(s) { argb -> update { it.copy(colorSource = ColorSource.PRESET, seedColor = argb) } } }
                }
            }
            item {
                Section(stringResource(R.string.palette_style)) {
                    GroupedItem(0, 1) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PaletteStyleOption.entries.forEach { st ->
                                Swatch(
                                    choice.copy(style = st), dark,
                                    selected = s.paletteStyle == st,
                                    label = stringResource(styleLabel(st)),
                                ) { update { it.copy(paletteStyle = st) } }
                            }
                        }
                    }
                }
            }
            item {
                Section(stringResource(R.string.contrast)) {
                    GroupedItem(0, 2) {
                        FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ContrastOption.entries.forEach { c ->
                                FilterChip(
                                    selected = s.contrast == c,
                                    onClick = { update { it.copy(contrast = c) } },
                                    label = { Text(stringResource(contrastLabel(c))) },
                                    leadingIcon = if (s.contrast == c) { { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) } } else null,
                                )
                            }
                        }
                    }
                    SwitchRow(1, 2, stringResource(R.string.expressive_colors), stringResource(R.string.expressive_colors_summary), s.expressiveColors, Icons.Default.Contrast) { v ->
                        update { it.copy(expressiveColors = v) }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** A small mock of the app in the current theme. */
@Composable
private fun Preview() {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = c.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(16.dp).height(140.dp).border(1.dp, c.outlineVariant, RoundedCornerShape(28.dp)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Surface(shape = CircleShape, color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().height(32.dp)) {}
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(c.primaryContainer, c.secondaryContainer, c.tertiaryContainer, c.primary).forEach { col ->
                    Box(Modifier.size(36.dp).padding(0.dp)) { Canvas(Modifier.size(36.dp)) { drawCircle(col) } }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = CircleShape, color = c.primary, modifier = Modifier.width(96.dp).height(28.dp)) {}
                Surface(shape = CircleShape, color = c.secondaryContainer, modifier = Modifier.width(64.dp).height(28.dp)) {}
                Surface(shape = CircleShape, color = c.tertiary, modifier = Modifier.width(28.dp).height(28.dp)) {}
            }
        }
    }
}

/** A circle split into primary, secondary and tertiary, like the Android wallpaper picker. */
@Composable
private fun Swatch(choice: ThemeChoice, dark: Boolean, selected: Boolean, label: String, badge: Boolean = false, onClick: () -> Unit) {
    val scheme = colorSchemeFor(choice, dark)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(72.dp).clickable(onClick = onClick).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(56.dp)) {
                drawCircle(scheme.surfaceContainerHighest)
                drawArc(scheme.primary, 180f, 180f, true, topLeft = Offset(6f, 6f), size = Size(size.width - 12, size.height - 12))
                drawArc(scheme.secondary, 90f, 90f, true, topLeft = Offset(6f, 6f), size = Size(size.width - 12, size.height - 12))
                drawArc(scheme.tertiary, 0f, 90f, true, topLeft = Offset(6f, 6f), size = Size(size.width - 12, size.height - 12))
                if (selected) drawCircle(scheme.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
            }
            if (selected) {
                Surface(shape = CircleShape, color = scheme.primaryContainer, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Check, null, tint = scheme.onPrimaryContainer, modifier = Modifier.padding(4.dp))
                }
            } else if (badge) {
                Icon(Icons.Default.Wallpaper, null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Any key color from a hue slider. */
@Composable
private fun CustomColor(s: UserSettings, onPick: (Long) -> Unit) {
    val initialHue = remember(s.seedColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(s.seedColor.toInt(), it) }[0]
    }
    var hue by remember(initialHue) { mutableFloatStateOf(initialHue) }
    val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.75f)))
    val isCustom = s.colorSource == ColorSource.PRESET && ColorPreset.entries.none { it.argb == s.seedColor }
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.custom_color), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Canvas(Modifier.size(28.dp)) {
                drawCircle(color)
                if (isCustom) drawCircle(Color.White, radius = 6f)
            }
        }
        Box(Modifier.padding(top = 12.dp)) {
            Canvas(Modifier.fillMaxWidth().height(12.dp).padding(horizontal = 10.dp)) {
                drawRoundRect(
                    Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 0.65f, 0.75f))) }),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f),
                )
            }
            val state = remember(initialHue) { SliderState(initialHue, trackRange = 0f..360f) }
            Slider(
                state,
                onValueChange = { state.value = it; hue = it },
                onValueChangeFinished = {
                    onPick(Color(android.graphics.Color.HSVToColor(floatArrayOf(state.value, 0.65f, 0.75f))).toArgb().toLong() and 0xFFFFFFFFL)
                },
                colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
            )
        }
    }
}

/** The string resource naming a [ThemeMode]. */
fun themeModeLabel(m: ThemeMode) = when (m) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun presetLabel(p: ColorPreset) = when (p) {
    ColorPreset.CALCHAS -> R.string.preset_calchas
    ColorPreset.OCEAN -> R.string.preset_ocean
    ColorPreset.TEAL -> R.string.preset_teal
    ColorPreset.FOREST -> R.string.preset_forest
    ColorPreset.LIME -> R.string.preset_lime
    ColorPreset.AMBER -> R.string.preset_amber
    ColorPreset.SUNSET -> R.string.preset_sunset
    ColorPreset.ROSE -> R.string.preset_rose
    ColorPreset.LAVENDER -> R.string.preset_lavender
    ColorPreset.GRAPHITE -> R.string.preset_graphite
}

private fun styleLabel(s: PaletteStyleOption) = when (s) {
    PaletteStyleOption.TonalSpot -> R.string.style_tonal_spot
    PaletteStyleOption.Neutral -> R.string.style_neutral
    PaletteStyleOption.Vibrant -> R.string.style_vibrant
    PaletteStyleOption.Expressive -> R.string.style_expressive
    PaletteStyleOption.Rainbow -> R.string.style_rainbow
    PaletteStyleOption.FruitSalad -> R.string.style_fruit_salad
    PaletteStyleOption.Monochrome -> R.string.style_monochrome
    PaletteStyleOption.Fidelity -> R.string.style_fidelity
    PaletteStyleOption.Content -> R.string.style_content
}

private fun contrastLabel(c: ContrastOption) = when (c) {
    ContrastOption.SYSTEM -> R.string.contrast_system
    ContrastOption.REDUCED -> R.string.contrast_reduced
    ContrastOption.STANDARD -> R.string.contrast_standard
    ContrastOption.MEDIUM -> R.string.contrast_medium
    ContrastOption.HIGH -> R.string.contrast_high
}
