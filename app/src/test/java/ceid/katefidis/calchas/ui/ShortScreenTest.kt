package ceid.katefidis.calchas.ui

import android.telecom.Call
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ceid.katefidis.calchas.telecom.AudioUi
import ceid.katefidis.calchas.telecom.CallUi
import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.dialpad.DialRequest
import ceid.katefidis.calchas.ui.dialpad.DialpadContent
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

/** Calling, answering and hanging up must be possible on every screen: on its side, small or split. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = SIDEWAYS)
class ShortScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun show(call: CallUi) {
        // The clock of an ongoing call ticks for ever, so the test moves the time itself.
        rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme { InCallScreen(listOf(call), AudioUi()) } }
        rule.mainClock.advanceTimeBy(500)
    }

    private fun call(state: Int, replies: List<String> = emptyList()) =
        CallUi(1, state, "+306941234567", "Maria Papadopoulou", null, 1L, canHold = true, replies = replies)

    /** On screen in full: a button squeezed by its neighbours still counts as displayed. */
    private fun whole(description: String, size: Dp) {
        val node = rule.onNodeWithContentDescription(description, useUnmergedTree = true).assertIsDisplayed()
        val seen = with(rule.density) { node.fetchSemanticsNode().boundsInRoot.height.toDp() }
        assertEquals(description, size.value, seen.value, 0.5f)
    }

    private fun ongoing() {
        show(call(Call.STATE_ACTIVE))
        whole("Hang up", 32.dp)
        whole("Mute", 24.dp)
        rule.onNodeWithContentDescription("Keypad", useUnmergedTree = true).performClick()
        rule.mainClock.advanceTimeBy(500)
        whole("Hang up", 32.dp)
        rule.onNodeWithText("5").assertIsDisplayed()
        rule.onNodeWithText("#").assertIsDisplayed()
    }

    @Test fun `ongoing call, on its side`() = ongoing()

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun `ongoing call, on its side on a small phone`() = ongoing()

    @Test @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `ongoing call, small phone`() = ongoing()

    @Test @Config(qualifiers = "w411dp-h400dp-mdpi")
    fun `ongoing call, split screen`() {
        show(call(Call.STATE_ACTIVE))
        whole("Hang up", 32.dp)
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun `ringing, on its side with quick replies`() {
        show(call(Call.STATE_RINGING, listOf("I'll call you back.")))
        whole("Answer", 32.dp)
        whole("Decline", 32.dp)
        rule.onNodeWithText("Reply with message").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w411dp-h891dp-mdpi")
    fun `quick replies are offered only when Android can send them`() {
        show(call(Call.STATE_RINGING, listOf("I'll call you back.")))
        rule.onNodeWithText("Reply with message").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("I'll call you back.").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w411dp-h891dp-mdpi")
    fun `no quick replies for a hidden number`() {
        show(call(Call.STATE_RINGING))
        rule.onNodeWithText("Reply with message").assertDoesNotExist()
    }

    private fun keypad() {
        rule.setContent { MaterialTheme { DialpadContent(null) {} } }
        rule.onNodeWithText("0").assertIsDisplayed()
        whole("Call", 32.dp)
    }

    @Test fun `keypad, on its side`() = keypad()

    @Test @Config(qualifiers = "w640dp-h360dp-land-mdpi")
    fun `keypad, on its side on a small phone`() = keypad()

    /** What is left between the tabs and the bar that leads back to the call. */
    @Test @Config(qualifiers = "w891dp-h250dp-land-mdpi")
    fun `keypad, on its side during a call`() {
        keypad()
        val bottom = rule.onNodeWithText("#").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("the last row ends at $bottom", with(rule.density) { bottom.toDp() } <= 250.dp)
    }

    @Test @Config(qualifiers = "w411dp-h891dp-mdpi")
    fun `the keypad is empty after a call`() {
        val results = ArrayList<Boolean>()
        rule.setContent { MaterialTheme { DialpadContent(DialRequest("5550104")) { results += it } } }
        rule.onNodeWithText(ltr("5550104")).assertIsDisplayed()
        rule.onNodeWithContentDescription("Call", useUnmergedTree = true).performClick()
        rule.runOnIdle { assertEquals(listOf(true), results) }
        rule.onNodeWithText(ltr("5550104")).assertDoesNotExist()
    }

    /** Android closed the app in the background, and a tel: link brings it back. */
    @Test @Config(qualifiers = "w411dp-h891dp-mdpi")
    fun `a link wins over the number typed before`() {
        var request = DialRequest("5550104")
        val state = StateRestorationTester(rule)
        state.setContent { MaterialTheme { DialpadContent(request) {} } }
        rule.onNodeWithText(ltr("5550104")).assertIsDisplayed()
        request = DialRequest("5550102")
        state.emulateSavedInstanceStateRestore()
        rule.onNodeWithText(ltr("5550102")).assertIsDisplayed()
        // The same link again, after a rotation, does not undo what was typed since.
        rule.onNodeWithText("3").performClick()
        state.emulateSavedInstanceStateRestore()
        rule.onNodeWithText(ltr("55501023")).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w411dp-h891dp-mdpi")
    fun `the letters fit in the keys at the largest text size`() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { MaterialTheme { DialpadContent(null) {} } }
        }
        val key = rule.onNodeWithText("2").fetchSemanticsNode().boundsInRoot
        val letters = rule.onNodeWithText("ABC", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue(letters.positionInRoot.y + letters.size.height <= key.bottom)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `a long number is readable to its last digit`() {
        val number = "00491711234567890"
        rule.setContent { MaterialTheme { DialpadContent(DialRequest(number)) {} } }
        val layouts = ArrayList<TextLayoutResult>()
        rule.onNodeWithText(ltr(number)).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        rule.runOnIdle { assertFalse(layouts.single().hasVisualOverflow) }
    }

    @Test @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun `holding 1 calls the voicemail only as the first key`() {
        val results = ArrayList<Boolean>()
        rule.setContent { MaterialTheme { DialpadContent(null) { results += it } } }
        rule.onNodeWithText("1").performTouchInput { longClick() }
        rule.runOnIdle { assertEquals("no voicemail number in this test", listOf(false), results) }
        rule.onNodeWithText("2").performClick()
        rule.onNodeWithText("1").performTouchInput { longClick() }
        rule.runOnIdle { assertEquals(1, results.size) }
    }
}

private const val SIDEWAYS = "w891dp-h411dp-land-mdpi"
