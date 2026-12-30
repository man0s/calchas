package ceid.katefidis.calchas

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.CallLog
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import ceid.katefidis.calchas.ui.components.ltr
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What another app or a notification asked for happens once, not again on every return to the main screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class RequestsTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the call list opens once`() {
        runBlocking { context.graph.settings.update { it.copy(onboardingDone = true) } }
        val request = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE)
        ActivityScenario.launch<MainActivity>(request).use {
            rule.onNodeWithTag("tab_recents").assertIsSelected()
            rule.onNodeWithTag("tab_for_you").performClick()
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithContentDescription("Back").performClick()
            rule.onNodeWithTag("tab_for_you").assertIsSelected()
        }
    }

    @Test
    fun `a link survives a rotation before the first frame`() {
        runBlocking { context.graph.settings.update { it.copy(onboardingDone = true) } }
        val request = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_DIAL).setData("tel:5550104".toUri())
        val saved = Bundle()
        // Created and closed again without ever being on screen.
        Robolectric.buildActivity(MainActivity::class.java, request).create().start().saveInstanceState(saved).stop().destroy()
        val second = Robolectric.buildActivity(MainActivity::class.java, request).setup(saved)
        rule.onNodeWithTag("tab_keypad").assertIsSelected()
        rule.onNodeWithText(ltr("5550104")).assertExists()
        // Shown by now: another rotation does not undo what was typed since.
        rule.onNodeWithContentDescription("Delete digit", useUnmergedTree = true).performClick()
        rule.onNodeWithText(ltr("555010")).assertExists()
        second.recreate()
        rule.onNodeWithText(ltr("555010")).assertExists()
        second.pause().stop().destroy()
    }

    /** Upright and on its side a large phone has different layouts. */
    @Test
    fun `turning the phone keeps the number on the keypad`() {
        runBlocking { context.graph.settings.update { it.copy(onboardingDone = true) } }
        val request = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_DIAL).setData("tel:5550104".toUri())
        ActivityScenario.launch<MainActivity>(request).use { scenario ->
            for (turned in listOf("w914dp-h411dp-land-mdpi", "w411dp-h914dp-port-mdpi")) {
                RuntimeEnvironment.setQualifiers(turned)
                scenario.recreate()
                rule.onNodeWithText(ltr("5550104")).assertExists()
            }
        }
    }
}
