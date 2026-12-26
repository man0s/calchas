package ceid.katefidis.calchas.data.sources

import android.content.ContentResolver
import android.provider.Telephony
import ceid.katefidis.calchas.data.ContactDirectory
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction

/** Research build: received and sent SMS, as in Calchas 2.x. */
class SmsSource(private val resolver: ContentResolver, private val contacts: ContactDirectory) {
    fun read(sinceMillis: Long): List<Observed> {
        val result = ArrayList<Observed>()
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.TYPE} IN (?, ?)",
            arrayOf(sinceMillis.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString(), Telephony.Sms.MESSAGE_TYPE_SENT.toString()),
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val person = contacts.forNumber(c.getString(0)) ?: continue
                val direction = if (c.getInt(2) == Telephony.Sms.MESSAGE_TYPE_SENT) Direction.OUTGOING else Direction.INCOMING
                result += Observed(Interaction(person.key, Channel.SMS, direction, c.getLong(1)), person)
            }
        }
        return result
    }
}
