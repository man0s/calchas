package ceid.katefidis.calchas.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ceid.katefidis.calchas.BuildConfig
import ceid.katefidis.calchas.predictor.AdaptivePredictor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import java.util.Base64

/** The contact ranking method. */
enum class Algorithm { ADAPTIVE, CLASSIC }
/** What the main list shows below the suggestions. */
enum class ListMode { RECENTS, CONTACTS }
/** Light, dark or following the system. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Where the theme's key color comes from. */
enum class ColorSource { WALLPAPER, PRESET }

/** Material palette styles (names match com.materialkolor.PaletteStyle). */
enum class PaletteStyleOption { TonalSpot, Neutral, Vibrant, Expressive, Rainbow, FruitSalad, Monochrome, Fidelity, Content }

/** Contrast levels; SYSTEM follows the Android 14+ contrast setting. */
enum class ContrastOption(val level: Double?) { SYSTEM(null), REDUCED(-1.0), STANDARD(0.0), MEDIUM(0.5), HIGH(1.0) }

/** Built-in key colors. */
enum class ColorPreset(val argb: Long) {
    CALCHAS(0xFF5B5FC7), OCEAN(0xFF0061A4), TEAL(0xFF00696E), FOREST(0xFF2E7D32), LIME(0xFF7CB342),
    AMBER(0xFFFFB300), SUNSET(0xFFF4511E), ROSE(0xFFD81B60), LAVENDER(0xFF9C27B0), GRAPHITE(0xFF607D8B),
}

/** All user settings and the learned model state, stored in DataStore. Defaults apply to a new install. */
data class UserSettings(
    val onboardingDone: Boolean = false,
    val suggestionCount: Int = 8,
    val algorithm: Algorithm = Algorithm.ADAPTIVE,
    val frequencyWindowDays: Int = 15,
    val recencyWindowHours: Int = 12,
    val frequencyWeight: Double = 0.5,
    val useSms: Boolean = BuildConfig.SMS_SOURCE,
    val useMessengers: Boolean = false,
    val useActivity: Boolean = false,
    val showPhotos: Boolean = true,
    val listMode: ListMode = ListMode.RECENTS,
    val learnedWeights: DoubleArray? = null,
    val learningUpdates: Long = 0,
    /** Time of the newest interaction the adaptive ranker has learned from. */
    val learnedUntil: Long = Long.MIN_VALUE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorSource: ColorSource = ColorSource.WALLPAPER,
    /** Key color (ARGB) used when [colorSource] is PRESET: a [ColorPreset] or a custom color. */
    val seedColor: Long = ColorPreset.CALCHAS.argb,
    val paletteStyle: PaletteStyleOption = PaletteStyleOption.TonalSpot,
    val contrast: ContrastOption = ContrastOption.SYSTEM,
    /** Pure black backgrounds in dark mode, for OLED screens. */
    val amoled: Boolean = false,
    /** Material 3 Expressive color spec (2025) instead of the 2021 spec. */
    val expressiveColors: Boolean = true,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val suggestionCount = intPreferencesKey("suggestion_count")
        val algorithm = stringPreferencesKey("algorithm")
        val frequencyWindowDays = intPreferencesKey("frequency_window_days")
        val recencyWindowHours = intPreferencesKey("recency_window_hours")
        val frequencyWeight = doublePreferencesKey("frequency_weight")
        val useSms = booleanPreferencesKey("use_sms")
        val useMessengers = booleanPreferencesKey("use_messengers")
        val useActivity = booleanPreferencesKey("use_activity")
        val showPhotos = booleanPreferencesKey("show_photos")
        val listMode = stringPreferencesKey("list_mode")
        val learnedWeights = stringPreferencesKey("learned_weights")
        val learningUpdates = intPreferencesKey("learning_updates")
        val learnedUntil = longPreferencesKey("learned_until")
        val installSecret = stringPreferencesKey("install_secret")
        val themeMode = stringPreferencesKey("theme_mode")
        val colorSource = stringPreferencesKey("color_source")
        val seedColor = longPreferencesKey("seed_color")
        val paletteStyle = stringPreferencesKey("palette_style")
        val contrast = stringPreferencesKey("contrast")
        val amoled = booleanPreferencesKey("amoled")
        val expressiveColors = booleanPreferencesKey("expressive_colors")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map(::currentFrom)

    /** The settings as they are now. */
    suspend fun current(): UserSettings = settings.first()

    /** Changes settings atomically: [transform] receives the current value and returns the new one. */
    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { p ->
            val s = transform(currentFrom(p))
            p[Keys.onboardingDone] = s.onboardingDone
            p[Keys.suggestionCount] = s.suggestionCount.coerceIn(3, 12)
            p[Keys.algorithm] = s.algorithm.name
            p[Keys.frequencyWindowDays] = s.frequencyWindowDays.coerceIn(1, 90)
            p[Keys.recencyWindowHours] = s.recencyWindowHours.coerceIn(1, 72)
            p[Keys.frequencyWeight] = s.frequencyWeight.coerceIn(0.0, 1.0)
            p[Keys.useSms] = s.useSms
            p[Keys.useMessengers] = s.useMessengers
            p[Keys.useActivity] = s.useActivity
            p[Keys.showPhotos] = s.showPhotos
            p[Keys.listMode] = s.listMode.name
            val w = s.learnedWeights
            if (w == null) p.remove(Keys.learnedWeights) else p[Keys.learnedWeights] = AdaptivePredictor.encode(w)
            p[Keys.learningUpdates] = s.learningUpdates.toInt()
            p[Keys.learnedUntil] = s.learnedUntil
            p[Keys.themeMode] = s.themeMode.name
            p[Keys.colorSource] = s.colorSource.name
            p[Keys.seedColor] = s.seedColor
            p[Keys.paletteStyle] = s.paletteStyle.name
            p[Keys.contrast] = s.contrast.name
            p[Keys.amoled] = s.amoled
            p[Keys.expressiveColors] = s.expressiveColors
        }
    }

    private fun currentFrom(p: Preferences) = UserSettings(
        onboardingDone = p[Keys.onboardingDone] ?: false,
        suggestionCount = p[Keys.suggestionCount] ?: 8,
        algorithm = p[Keys.algorithm]?.let { runCatching { Algorithm.valueOf(it) }.getOrNull() } ?: Algorithm.ADAPTIVE,
        frequencyWindowDays = p[Keys.frequencyWindowDays] ?: 15,
        recencyWindowHours = p[Keys.recencyWindowHours] ?: 12,
        frequencyWeight = p[Keys.frequencyWeight] ?: 0.5,
        useSms = BuildConfig.SMS_SOURCE && (p[Keys.useSms] ?: true),
        useMessengers = p[Keys.useMessengers] ?: false,
        useActivity = p[Keys.useActivity] ?: false,
        showPhotos = p[Keys.showPhotos] ?: true,
        listMode = p[Keys.listMode]?.let { runCatching { ListMode.valueOf(it) }.getOrNull() } ?: ListMode.RECENTS,
        learnedWeights = AdaptivePredictor.decode(p[Keys.learnedWeights]),
        learningUpdates = (p[Keys.learningUpdates] ?: 0).toLong(),
        // Weights from a version with other features are discarded; then learning starts over from the history.
        learnedUntil = if (AdaptivePredictor.decode(p[Keys.learnedWeights]) == null) Long.MIN_VALUE else p[Keys.learnedUntil] ?: Long.MIN_VALUE,
        themeMode = p[Keys.themeMode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        colorSource = enumOr(p[Keys.colorSource], ColorSource.WALLPAPER),
        seedColor = p[Keys.seedColor] ?: ColorPreset.CALCHAS.argb,
        paletteStyle = enumOr(p[Keys.paletteStyle], PaletteStyleOption.TonalSpot),
        contrast = enumOr(p[Keys.contrast], ContrastOption.SYSTEM),
        amoled = p[Keys.amoled] ?: false,
        expressiveColors = p[Keys.expressiveColors] ?: true,
    )

    /** Random per-install key for pseudonymizing exported ids. Never leaves the device. */
    suspend fun installSecret(): ByteArray {
        var encoded: String? = null
        context.dataStore.edit { p ->
            encoded = p[Keys.installSecret] ?: Base64.getEncoder()
                .encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))
                .also { p[Keys.installSecret] = it }
        }
        return Base64.getDecoder().decode(encoded)
    }

    /** Forgets learned weights and the pseudonym key, so earlier exports cannot be linked. */
    suspend fun resetLearningAndSecret() {
        context.dataStore.edit {
            it.remove(Keys.learnedWeights)
            it.remove(Keys.learningUpdates)
            it.remove(Keys.learnedUntil)
            it.remove(Keys.installSecret)
        }
    }
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
