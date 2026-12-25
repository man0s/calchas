package ceid.katefidis.calchas.data.sources

import android.content.ContentResolver
import android.provider.CallLog
import ceid.katefidis.calchas.data.ContactDirectory
import ceid.katefidis.calchas.data.Person
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction

/** An interaction together with who it was with, for display. */
data class Observed(val interaction: Interaction, val person: Person)

class CallLogSource(private val resolver: ContentResolver, private val contacts: ContactDirectory) {
    /** Calls newer than [sinceMillis], newest first. Hidden and short-code numbers are skipped. */
    fun read(sinceMillis: Long): List<Observed> {
        val result = ArrayList<Observed>()
        resolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.DURATION),
            "${CallLog.Calls.DATE} > ?",
            arrayOf(sinceMillis.toString()),
            "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(3) != CallLog.Calls.PRESENTATION_ALLOWED) continue
                val direction = when (c.getInt(2)) {
                    CallLog.Calls.OUTGOING_TYPE -> Direction.OUTGOING
                    CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> Direction.INCOMING
                    CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Direction.MISSED
                    else -> continue // voicemail, blocked
                }
                val person = contacts.forNumber(c.getString(0)) ?: continue
                // An outgoing call with zero duration was not picked up: the user will probably try again.
                val unanswered = direction == Direction.OUTGOING && c.getLong(4) == 0L
                result += Observed(Interaction(person.key, Channel.CALL, direction, c.getLong(1), unanswered), person)
            }
        }
        return result
    }
}
