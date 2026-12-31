package ceid.katefidis.calchas.ui

import android.telecom.Call
import android.telecom.CallAudioState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import ceid.katefidis.calchas.telecom.AudioOutput
import ceid.katefidis.calchas.telecom.AudioUi
import ceid.katefidis.calchas.telecom.CallManager
import ceid.katefidis.calchas.telecom.CallUi
import ceid.katefidis.calchas.ui.components.isolate
import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.dialpad.DialRequest
import ceid.katefidis.calchas.ui.dialpad.DialpadContent
import ceid.katefidis.calchas.ui.dialpad.dialable
import ceid.katefidis.calchas.ui.home.ReturnToCallBar
import ceid.katefidis.calchas.ui.incall.InCallScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The sound output, the way back to a call, and pasting and clearing on the keypad. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class CallExtrasTest {
    @get:Rule val rule = createComposeRule()
    private val call = CallUi(1, Call.STATE_ACTIVE, "+306941234567", "Maria", null, 1L, canHold = true)

    @Suppress("DEPRECATION")
    private fun outputs(supported: Int, route: Int) = CallManager.outputsOf(supported, route)

    @Test
    @Suppress("DEPRECATION")
    fun `a choice of outputs needs Bluetooth and something else`() {
        val phone = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER
        assertFalse(AudioUi(outputs = outputs(phone, CallAudioState.ROUTE_EARPIECE)).hasChoice)
        val all = outputs(phone or CallAudioState.ROUTE_BLUETOOTH, CallAudioState.ROUTE_BLUETOOTH)
        assertTrue(AudioUi(outputs = all).hasChoice)
        assertEquals(listOf(AudioOutput.Kind.BLUETOOTH), all.filter { it.active }.map { it.kind })
    }

    @Test
    @Suppress("DEPRECATION")
    fun `the outputs are listed with the current one selected`() {
        rule.mainClock.autoAdvance = false
        val all = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER or CallAudioState.ROUTE_BLUETOOTH
        rule.setContent { MaterialTheme { InCallScreen(listOf(call), AudioUi(outputs = outputs(all, CallAudioState.ROUTE_BLUETOOTH))) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("Audio", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Bluetooth").assertIsSelected()
        rule.onNodeWithText("Phone").assertIsDisplayed()
        rule.onNodeWithText("Speaker").assertIsDisplayed()
    }

    @Test
    @Suppress("DEPRECATION")
    fun `the list of outputs does not come back with the next headset`() {
        rule.mainClock.autoAdvance = false
        val phone = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER
        val with = AudioUi(outputs = outputs(phone or CallAudioState.ROUTE_BLUETOOTH, CallAudioState.ROUTE_BLUETOOTH))
        var audio by mutableStateOf(with)
        rule.setContent { MaterialTheme { InCallScreen(listOf(call), audio) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("Audio", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Bluetooth").assertIsDisplayed()
        audio = AudioUi(outputs = outputs(phone, CallAudioState.ROUTE_EARPIECE))
        rule.mainClock.advanceTimeBy(500)
        audio = with
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Bluetooth").assertDoesNotExist()
    }

    @Test
    fun `the call shows its SIM and the newest call comes first`() {
        rule.mainClock.autoAdvance = false
        val newer = call.copy(id = 2, name = "Nikos", sim = "Vodafone")
        rule.setContent { MaterialTheme { InCallScreen(listOf(call.copy(sim = "Cosmote"), newer), AudioUi()) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText(isolate("Vodafone")).assertIsDisplayed()
        rule.onNodeWithText(isolate("Cosmote")).assertDoesNotExist()
    }

    @Test
    fun `the bar leads back to the call`() {
        var opened = 0
        rule.setContent { MaterialTheme { ReturnToCallBar(call) { opened++ } } }
        rule.onNodeWithText("Return to call").performClick()
        rule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun `only a number can be pasted`() {
        assertEquals("+306941234567", dialable("+30 694 123-4567"))
        assertEquals("+306941234567", dialable("tel:+306941234567"))
        assertEquals("02079460958", dialable("(020) 7946 0958"))
        assertEquals("*123#", dialable("*123#"))
        assertEquals("694", dialable("٦٩٤"))
        assertEquals("", dialable("Meet at 18:30"))
        assertEquals("", dialable(null))
    }

    @Test
    fun `holding the delete key clears the number`() {
        rule.setContent { MaterialTheme { DialpadContent(DialRequest("12345")) {} } }
        rule.onNodeWithContentDescription("Delete digit").performClick()
        rule.onNodeWithText(ltr("1234")).assertIsDisplayed()
        rule.onNodeWithContentDescription("Delete digit").performTouchInput { longClick() }
        rule.onNodeWithText(ltr("1234")).assertDoesNotExist()
        rule.onNodeWithContentDescription("Delete digit").assertDoesNotExist()
    }
}
