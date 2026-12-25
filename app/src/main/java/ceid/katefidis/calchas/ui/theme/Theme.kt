package ceid.katefidis.calchas.ui.theme

import android.annotation.SuppressLint
import android.app.UiModeManager
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import ceid.katefidis.calchas.data.ColorPreset
import ceid.katefidis.calchas.data.ColorSource
import ceid.katefidis.calchas.data.ContrastOption
import ceid.katefidis.calchas.data.PaletteStyleOption
import ceid.katefidis.calchas.data.ThemeMode
import ceid.katefidis.calchas.data.UserSettings
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme
import com.materialkolor.rememberDynamicColorScheme

/** Semantic call colors: answer and hang up keep their meaning in every theme. */
val CallGreen = Color(0xFF1B873F)
/** Fixed colours for call actions, the same in every theme so they are always recognisable. */
val CallRed = Color(0xFFD3302F)

/** Everything that decides the colors, taken from [UserSettings]. */
data class ThemeChoice(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val source: ColorSource = ColorSource.WALLPAPER,
    val seed: Long = ColorPreset.CALCHAS.argb,
    val style: PaletteStyleOption = PaletteStyleOption.TonalSpot,
    val contrast: ContrastOption = ContrastOption.SYSTEM,
    val amoled: Boolean = false,
    val expressive: Boolean = true,
) {
    companion object {
        fun of(s: UserSettings) = ThemeChoice(s.themeMode, s.colorSource, s.seedColor, s.paletteStyle, s.contrast, s.amoled, s.expressiveColors)
    }
}

/** Wallpaper-based colours (Material You) exist from Android 12. */
val supportsWallpaperColors: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Whether [choice] resolves to dark right now. */
@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Builds the Material 3 color scheme for [choice]:
 * - key color from the wallpaper (Material You, Android 12+) or a preset/custom color;
 * - any of the nine Material palette styles, generated with the Material HCT algorithm;
 * - contrast from the setting or the Android 14+ system contrast;
 * - optional pure-black dark mode.
 * The unmodified wallpaper scheme is the system's own, so Calchas matches other apps exactly.
 */
@Composable
fun colorSchemeFor(choice: ThemeChoice, dark: Boolean = isDark(choice.mode)): ColorScheme {
    val context = LocalContext.current
    val systemContrast = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(UiModeManager::class.java)?.contrast?.toDouble() ?: 0.0
        } else 0.0
    }
    val contrast = choice.contrast.level ?: systemContrast
    val wallpaper = choice.source == ColorSource.WALLPAPER && supportsWallpaperColors
    if (wallpaper && choice.style == PaletteStyleOption.TonalSpot && contrast == 0.0 && !(choice.amoled && dark)) {
        return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    @SuppressLint("NewApi") // wallpaper is true only on Android 12+
    val seed = if (wallpaper) colorResource(android.R.color.system_accent1_500) else Color(choice.seed)
    return rememberDynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        isAmoled = choice.amoled && dark,
        style = PaletteStyle.valueOf(choice.style.name),
        contrastLevel = contrast,
        specVersion = if (choice.expressive) ColorSpec.SpecVersion.SPEC_2025 else ColorSpec.SpecVersion.SPEC_2021,
    )
}

/** Material 3 Expressive theme with spring motion and animated color changes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CalchasTheme(choice: ThemeChoice = ThemeChoice(), content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(colorSchemeFor(choice)),
        motionScheme = MotionScheme.expressive(),
        typography = CalchasTypography,
        content = content,
    )
}
