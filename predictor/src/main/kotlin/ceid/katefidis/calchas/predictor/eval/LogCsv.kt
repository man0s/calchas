package ceid.katefidis.calchas.predictor.eval

import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import java.io.File
import java.time.ZoneOffset

/**
 * Reads the interaction export written by the app ("Export research data"):
 * participant_id,contact_id,channel,direction,timestamp_ms,utc_offset_minutes[,unanswered]
 * Contact ids are pseudonyms; channel is a [Channel] name or its thesis code. The optional last
 * column (1 = an outgoing call nobody answered) was added in version 3; older files omit it.
 */
object LogCsv {
    const val BASE_HEADER = "participant_id,contact_id,channel,direction,timestamp_ms,utc_offset_minutes"
    const val HEADER = "$BASE_HEADER,unanswered"

    /** One person's log, with the UTC offset their local times are computed in. */
    data class Participant(val id: String, val zone: ZoneOffset, val log: List<Interaction>)

    /** Reads every participant from [file]; rows are grouped by participant id. */
    fun read(file: File): List<Participant> {
        val rows = file.readLines().filter { it.isNotBlank() }
        require(rows.firstOrNull()?.trim() in setOf(HEADER, BASE_HEADER)) { "Expected header: $HEADER" }
        return rows.drop(1).map { it.split(',') }.groupBy { it[0] }.map { (id, cells) ->
            Participant(
                id = id,
                zone = ZoneOffset.ofTotalSeconds(cells.first()[5].trim().toInt() * 60),
                log = cells.map { c ->
                    Interaction(c[1], Channel.parse(c[2]), Direction.valueOf(c[3].trim()), c[4].trim().toLong(), c.getOrNull(6)?.trim() == "1")
                },
            )
        }
    }
}
