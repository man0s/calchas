package ceid.katefidis.calchas.comms

import android.content.ComponentName
import android.content.Context
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoicemailTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val telecom = shadowOf(context.getSystemService(TelecomManager::class.java))
    private val sim = PhoneAccountHandle(ComponentName(context, "Sim"), "1")

    @Test
    fun `calls the voicemail when the SIM has one`() {
        telecom.setDefaultOutgoingPhoneAccount("tel", sim)
        telecom.setVoicemailNumber(sim, "123")
        assertTrue(Launcher(context).voicemail())
        assertEquals("voicemail", telecom.onlyOutgoingCall.address.scheme)
    }

    @Test
    fun `says so when there is no voicemail number`() {
        telecom.setDefaultOutgoingPhoneAccount("tel", sim)
        assertFalse(Launcher(context).voicemail())
        assertTrue(telecom.allOutgoingCalls.isEmpty())
    }
}
