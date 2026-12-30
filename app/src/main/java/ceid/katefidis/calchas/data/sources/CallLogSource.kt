package ceid.katefidis.calchas.data.sources

import android.content.ContentResolver
import android.provider.CallLog
import ceid.katefidis.calchas.data.ContactDirectory
import ceid.katefidis.calchas.data.Person
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction

/** An interaction together with who it was with, for display. [seconds] is how long a call lasted, if known. */
data class Observed(val interaction: Interaction, val person: Person, val seconds: Long = 0)

/**
 * The calls of the log, newest first. Suggestions are made from [people]. [others] are hidden numbers
 * and short codes such as 112: nobody to suggest, but a Phone app has to list them.
 */
data class LoggedCalls(val people: List<Observed>, val others: List<Observed>)

class CallLogSource(private val resolver: ContentResolver, private val contacts: ContactDirectory) {
    /** Calls newer than [sinceMillis]. */
    fun read(sinceMillis: Long): LoggedCalls {
        val people = ArrayList<Observed>()
        val others = ArrayList<Observed>()
        resolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.DURATION),
            "${CallLog.Calls.DATE} > ?",
            arrayOf(sinceMillis.toString()),
            "${CallLog.Calls.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val direction = when (c.getInt(2)) {
                    CallLog.Calls.OUTGOING_TYPE -> Direction.OUTGOING
                    CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> Direction.INCOMING
                    CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Direction.MISSED
                    else -> continue // voicemail, blocked
                }
                val number = c.getString(0)?.takeIf { it.isNotBlank() && c.getInt(3) == CallLog.Calls.PRESENTATION_ALLOWED }
                val known = contacts.forNumber(number)
                val person = known ?: number?.let(Person::shortCode) ?: Person.HIDDEN
                // An outgoing call with zero duration was not picked up: the user will probably try again.
                val unanswered = direction == Direction.OUTGOING && c.getLong(4) == 0L
                (if (known != null) people else others) += Observed(Interaction(person.key, Channel.CALL, direction, c.getLong(1), unanswered), person, c.getLong(4))
            }
        }
        return LoggedCalls(people, others)
    }
}
