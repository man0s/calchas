package ceid.katefidis.calchas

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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.ui.home.HomeViewModel
import ceid.katefidis.calchas.ui.home.MainScreen
import ceid.katefidis.calchas.ui.home.Tab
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
        val dialNumber = dialNumber(intent)
        openRequest = OpenPerson.parse(intent)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(initial)
            CalchasTheme(ThemeChoice.of(settings)) {
                App(settings, dialNumber)
            }
        }
    }

    /** Someone to open, from a launcher shortcut, the widget or the Quick Settings tile. */
    private var openRequest by mutableStateOf<OpenRequest?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        OpenPerson.parse(intent)?.let { openRequest = it }
    }

    /** A tel: number from DIAL/VIEW intents, which a default Phone app must handle. */
    private fun dialNumber(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_DIAL || it.action == Intent.ACTION_VIEW }
            ?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            ?: if (intent?.action == Intent.ACTION_DIAL) "" else null

    @androidx.compose.runtime.Composable
    private fun App(settings: UserSettings, dialNumber: String?) {
        val nav = rememberNavController()
        val home: HomeViewModel = viewModel(factory = remember { viewModelFactory { initializer { HomeViewModel(graph) } } })
        LaunchedEffect(openRequest) { if (openRequest != null) nav.popBackStack("main", inclusive = false) }
        // Test tags double as resource ids so UI Automator (baseline profile generator) can find them.
        NavHost(nav, modifier = Modifier.semantics { testTagsAsResourceId = true }, startDestination = if (settings.onboardingDone) "main" else "onboarding") {
            composable("onboarding") {
                OnboardingScreen(onDone = { nav.navigate("main") { popUpTo("onboarding") { inclusive = true } } })
            }
            composable("main") {
                MainScreen(
                    vm = home,
                    initialTab = if (dialNumber != null) Tab.KEYPAD else Tab.FOR_YOU,
                    initialNumber = dialNumber.orEmpty(),
                    openRequest = openRequest,
                    onSettings = { nav.navigate("settings") },
                    onInsights = { nav.navigate("insights") },
                    onFinishSetup = { nav.navigate("onboarding") },
                )
            }
            composable("settings") {
                SettingsScreen(onBack = nav::popBackStack, onAppearance = { nav.navigate("appearance") }, onPrivacy = { nav.navigate("privacy") })
            }
            composable("appearance") { AppearanceScreen(onBack = nav::popBackStack) }
            composable("privacy") { PrivacyScreen(onBack = nav::popBackStack) }
            composable("insights") { InsightsScreen(onBack = nav::popBackStack) }
        }
    }
}
