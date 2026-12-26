package ceid.katefidis.calchas.predictor

import java.time.Instant
import java.time.ZoneId

/**
 * Communication channel. The numeric [code] keeps the encoding used in the 2022 thesis
 * (Κλήση=1, SMS=2, Viber=3, WhatsApp=4) so exported data stays comparable.
 */
enum class Channel(val code: Int) {
    CALL(1), SMS(2), VIBER(3), WHATSAPP(4), SIGNAL(5), TELEGRAM(6);

    companion object {
        fun fromCode(code: Int): Channel = entries.first { it.code == code }
        fun parse(value: String): Channel =
            value.toIntOrNull()?.let(::fromCode) ?: valueOf(value.trim().uppercase())
    }
}

/** Who started the interaction. MISSED is an incoming call that was not answered. */
enum class Direction { INCOMING, OUTGOING, MISSED }

/** One communication event with one contact, from any source. */
data class Interaction(
    val contactKey: String,
    val channel: Channel,
    val direction: Direction,
    val timestampMillis: Long,
    /** An outgoing call nobody picked up (zero duration); the user is likely to try again. */
    val unanswered: Boolean = false,
)

/** The moment a prediction is made for. */
data class PredictionContext(
    val nowMillis: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
) {
    val now: Instant get() = Instant.ofEpochMilli(nowMillis)
}

/** One ranked suggestion. [features] is filled only by predictors that use features. */
data class Suggestion(
    val contactKey: String,
    val score: Double,
    val lastChannel: Channel,
    val lastTimestampMillis: Long,
    val features: DoubleArray? = null,
    /** Why this person is suggested, when one feature clearly stands out. */
    val reason: Reason? = null,
) {
    override fun equals(other: Any?): Boolean =
        other is Suggestion && other.contactKey == contactKey && other.score == score
    override fun hashCode(): Int = contactKey.hashCode() * 31 + score.hashCode()
}

/** Ranks contacts the user is likely to contact next. */
interface ContactPredictor {
    val name: String

    /**
     * Ranks candidate contacts using [history] strictly before [context]'s time.
     * [history] may be in any order. Returns at most [limit] suggestions, best first.
     */
    fun rank(history: List<Interaction>, context: PredictionContext, limit: Int): List<Suggestion>

    /** Called after the user contacted [chosenKey] while [shown] was on screen. */
    fun observe(shown: List<Suggestion>, chosenKey: String, history: List<Interaction>, context: PredictionContext) {}
}

/** One hour in milliseconds. */
internal const val HOUR_MS = 3_600_000L
/** One day in milliseconds. */
internal const val DAY_MS = 24 * HOUR_MS

/** Groups usable history by contact; drops events at or after now. Lists are newest first. */
internal fun indexByContact(history: List<Interaction>, nowMillis: Long, sinceMillis: Long): Map<String, List<Interaction>> =
    history.asSequence()
        .filter { it.timestampMillis in sinceMillis until nowMillis }
        .groupBy { it.contactKey }
        .mapValues { (_, v) -> v.sortedByDescending { it.timestampMillis } }

/** Two records of one communication arrive this close together at most (e.g. SMS logged by Calchas and by the SMS app). */
const val DUPLICATE_WINDOW_MS = 2 * 60_000L

/**
 * Collapses records of the same communication: same person, channel and direction within
 * [windowMs] of the kept record. Sources overlap (an SMS sent from Calchas is also in the SMS
 * provider; some phones log one call twice), and duplicates would inflate frequency.
 * Keeps the newest record of each group; the result is newest first.
 */
fun <T> collapseDuplicates(items: List<T>, windowMs: Long = DUPLICATE_WINDOW_MS, interaction: (T) -> Interaction): List<T> {
    val lastKept = HashMap<Triple<String, Channel, Direction>, Long>()
    return items.sortedByDescending { interaction(it).timestampMillis }.filter { item ->
        val i = interaction(item)
        val key = Triple(i.contactKey, i.channel, i.direction)
        val previous = lastKept[key]
        if (previous != null && previous - i.timestampMillis <= windowMs) false
        else { lastKept[key] = i.timestampMillis; true }
    }
}
