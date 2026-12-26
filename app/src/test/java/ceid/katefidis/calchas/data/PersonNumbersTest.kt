package ceid.katefidis.calchas.data

import ceid.katefidis.calchas.predictor.Channel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which number is used for a contact with a Greek and a German one. */
class PersonNumbersTest {
    private val greek = "+306977654321"
    private val german = "+4915112345678"
    private fun nikos(vararg accounts: Pair<Channel, String>) =
        Person("c:1", "Nikos", greek, null, 1, listOf(greek, german), matchAccounts(listOf(greek, german), accounts.toList()))

    @Test fun messengerGetsTheNumberItKnows() {
        val p = nikos(Channel.WHATSAPP to "4915112345678@s.whatsapp.net")
        assertEquals(german, p.numberFor(Channel.WHATSAPP))
        assertEquals(greek, p.numberFor(Channel.CALL))
        assertEquals("a number without an account is never used", german, p.numberFor(Channel.WHATSAPP, picked = greek, lastUsed = greek))
    }

    @Test fun pickedThenLastUsedThenMain() {
        val p = nikos()
        assertEquals(greek, p.numberFor(Channel.WHATSAPP))
        assertEquals(german, p.numberFor(Channel.WHATSAPP, lastUsed = german))
        assertEquals(greek, p.numberFor(Channel.WHATSAPP, picked = greek, lastUsed = german))
        assertEquals("numbers removed from the contact are not used", greek, p.numberFor(Channel.CALL, lastUsed = "+441234567890"))
    }

    @Test fun bothNumbersOnAMessenger() {
        val p = nikos(Channel.VIBER to german, Channel.VIBER to greek)
        assertEquals(listOf(greek, german), p.messengerNumbers[Channel.VIBER])
        assertEquals(german, p.numberFor(Channel.VIBER, picked = german))
    }

    @Test fun accountTextsInOtherForms() {
        assertEquals(listOf(german), nikos(Channel.WHATSAPP to "Message +49 1511 2345678").messengerNumbers[Channel.WHATSAPP])
        assertEquals(listOf(german), nikos(Channel.SIGNAL to "01511 2345678").messengerNumbers[Channel.SIGNAL])
        assertEquals("internal ids say nothing", null, nikos(Channel.WHATSAPP to "182736455@lid", Channel.TELEGRAM to "77").messengerNumbers[Channel.WHATSAPP])
    }

    @Test fun unknownPersonKeepsTheirNumber() = assertEquals(german, Person("n:$german", german, german, null, null).numberFor(Channel.SIGNAL))
}
