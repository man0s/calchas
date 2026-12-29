package ceid.katefidis.calchas

import android.content.Context
import android.content.Intent
import android.provider.CallLog
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
}
