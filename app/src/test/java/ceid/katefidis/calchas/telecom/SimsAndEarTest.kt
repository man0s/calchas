package ceid.katefidis.calchas.telecom

import android.telecom.Call
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Telling two SIMs apart, and when the screen goes dark against the ear. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SimsAndEarTest {
    private fun call(state: Int) = CallUi(1, state, "+306941234567", null, null, null, canHold = true)

    @Test
    fun `different names stay as they are`() {
        assertEquals(listOf("Cosmote", "Vodafone"), simLabels(listOf("Cosmote" to "1", "Vodafone" to null)))
        assertEquals(listOf("SIM 1", "SIM 2"), simLabels(listOf(null to null, " " to null)))
    }

    @Test
    fun `two SIMs of the same carrier get their number, or their position`() {
        assertEquals(listOf("Cosmote · 691", "Cosmote · 692", "Nova"), simLabels(listOf("Cosmote" to "691", "Cosmote" to "692", "Nova" to "693")))
        assertEquals(listOf("Cosmote · SIM 1", "Cosmote · SIM 2"), simLabels(listOf("Cosmote" to "691", "Cosmote" to "")))
        assertEquals(listOf("Cosmote · SIM 1", "Cosmote · SIM 2"), simLabels(listOf("Cosmote" to "691", "Cosmote" to "691")))
    }

    @Test
    fun `the screen goes dark at the ear only during a call without loudspeaker`() {
        assertTrue(darkAtEar(listOf(call(Call.STATE_ACTIVE)), AudioUi()))
        assertTrue(darkAtEar(listOf(call(Call.STATE_DIALING)), AudioUi()))
        assertTrue(darkAtEar(listOf(call(Call.STATE_ACTIVE), call(Call.STATE_RINGING)), AudioUi()))
        assertFalse(darkAtEar(listOf(call(Call.STATE_ACTIVE)), AudioUi(speaker = true)))
        assertFalse(darkAtEar(listOf(call(Call.STATE_RINGING)), AudioUi()))
        assertFalse(darkAtEar(listOf(call(Call.STATE_SELECT_PHONE_ACCOUNT)), AudioUi()))
        assertFalse(darkAtEar(emptyList(), AudioUi()))
    }
}
