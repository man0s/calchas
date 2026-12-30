package ceid.katefidis.calchas

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import ceid.katefidis.calchas.surfaces.OpenPerson
import ceid.katefidis.calchas.ui.home.OpenRequest
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Intent
import android.os.Bundle
import android.provider.CallLog
import ceid.katefidis.calchas.ui.home.RecentsRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.ui.home.HomeViewModel
import ceid.katefidis.calchas.ui.home.MainScreen
import ceid.katefidis.calchas.ui.dialpad.DialRequest
import ceid.katefidis.calchas.ui.insights.InsightsScreen
import ceid.katefidis.calchas.ui.onboarding.OnboardingScreen
import ceid.katefidis.calchas.ui.settings.AppearanceScreen
import ceid.katefidis.calchas.ui.settings.PrivacyScreen
import ceid.katefidis.calchas.ui.settings.SettingsScreen
import ceid.katefidis.calchas.ui.theme.CalchasTheme
import ceid.katefidis.calchas.ui.theme.ThemeChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * The single activity of the app: onboarding, the main screen with its tabs, settings and insights.
 *
 * It also handles the intents a default Phone app must accept (DIAL and VIEW with a tel: number) and
 * [OpenPerson] intents from launcher shortcuts, the widget and the Quick Settings tile.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Settings are a small local file; read once so the first frame has the right theme.
        val initial = runBlocking { graph.settings.settings.first() }
        // After a rotation the same intent is still there but was already handled, unless the rotation came first.
        if (savedInstanceState == null || savedInstanceState.getBoolean(WAITING)) handle(intent)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(initial)
            CalchasTheme(ThemeChoice.of(settings)) {
                App(settings)
            }
        }
    }

    private val home: HomeViewModel by viewModels { viewModelFactory { initializer { HomeViewModel(graph) } } }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(WAITING, dialRequest?.taken == false || home.isWaiting(openRequest) || home.isWaiting(recentsRequest))
    }

    /** Someone to open, from a launcher shortcut, the widget or the Quick Settings tile. */
    private var openRequest by mutableStateOf<OpenRequest?>(null)
    /** A number to dial, from a tel: link or another app. */
    private var dialRequest by mutableStateOf<DialRequest?>(null)

    /** The call list, asked for by the missed call notification of Android. */
    private var recentsRequest by mutableStateOf<RecentsRequest?>(null)

    private fun handle(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW && intent.type == CallLog.Calls.CONTENT_TYPE) recentsRequest = RecentsRequest()
        OpenPerson.parse(intent)?.let { openRequest = it }
        dialNumber(intent)?.let { dialRequest = DialRequest(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** A tel: number from DIAL/VIEW intents, which a default Phone app must handle. */
    private fun dialNumber(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_DIAL || it.action == Intent.ACTION_VIEW }
            ?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            ?: if (intent?.action == Intent.ACTION_DIAL) "" else null

    @androidx.compose.runtime.Composable
    private fun App(settings: UserSettings) {
        val nav = rememberNavController()
        // Fixed for this start: the graph would be rebuilt, mid-animation, when onboarding ends.
        val start = rememberSaveable { if (settings.onboardingDone) "main" else "onboarding" }
        // Ignored while a screen is already leaving, so a double tap does not go back twice.
        val back: @androidx.compose.runtime.Composable () -> () -> Unit = { dropUnlessResumed { nav.popBackStack() } }
        LaunchedEffect(openRequest, dialRequest, recentsRequest) { if (openRequest != null || dialRequest != null || recentsRequest != null) nav.popBackStack("main", inclusive = false) }
        // Test tags double as resource ids so UI Automator (baseline profile generator) can find them.
        NavHost(
            nav,
            modifier = Modifier.background(MaterialTheme.colorScheme.background).semantics { testTagsAsResourceId = true },
            startDestination = start,
            // A new screen slides in over the old one, which moves a little; back is the exact
            // reverse and follows the finger during the back gesture. Start and End mirror in RTL.
            enterTransition = { slideIntoContainer(SlideDirection.Start, tween(SLIDE_MS)) },
            exitTransition = { slideOutOfContainer(SlideDirection.Start, tween(SLIDE_MS)) { it / 4 } },
            popEnterTransition = { slideIntoContainer(SlideDirection.End, tween(SLIDE_MS)) { it / 4 } },
            popExitTransition = { slideOutOfContainer(SlideDirection.End, tween(SLIDE_MS)) },
        ) {
            composable("onboarding") {
                OnboardingScreen(onDone = { nav.navigate("main") { popUpTo("onboarding") { inclusive = true } } })
            }
            composable("main") {
                MainScreen(
                    vm = home,
                    dialRequest = dialRequest,
                    openRequest = openRequest,
                    recentsRequest = recentsRequest,
                    onSettings = { nav.navigate("settings") },
                    onInsights = { nav.navigate("insights") },
                    onFinishSetup = { nav.navigate("onboarding") },
                )
            }
            composable("settings") {
                SettingsScreen(onBack = back(), onAppearance = { nav.navigate("appearance") }, onPrivacy = { nav.navigate("privacy") })
            }
            composable("appearance") { AppearanceScreen(onBack = back()) }
            composable("privacy") { PrivacyScreen(onBack = back()) }
            composable("insights") { InsightsScreen(onBack = back()) }
        }
    }
}

/** Saved when what the intent asks for was not shown yet. */
private const val WAITING = "waiting"

/** Duration of the slide between screens. */
private const val SLIDE_MS = 320
