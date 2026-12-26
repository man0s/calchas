package ceid.katefidis.calchas.data

import android.content.ContentResolver
import android.net.Uri
import ceid.katefidis.calchas.data.db.CalchasDatabase
import ceid.katefidis.calchas.predictor.eval.LogCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a ZIP the user chose to create, with pseudonymized ids only:
 * interactions.csv (the predictor's LogCsv format) and events.csv (suggestion events).
 * Nothing is sent anywhere by the app; the user decides where the file goes.
 */
class ResearchExport(
    private val resolver: ContentResolver,
    private val db: CalchasDatabase,
    private val repository: CommunicationRepository,
    private val settings: SettingsRepository,
) {
    /** Writes the ZIP (interactions.csv and events.csv) to [uri]. Returns the number of interactions written. */
    suspend fun write(target: Uri): Int = withContext(Dispatchers.IO) {
        val p = Pseudonymizer(settings.installSecret())
        val participant = p.id("participant")
        val zone = ZoneId.systemDefault()
        val interactions = repository.exportHistory().sortedBy { it.timestampMillis }
        val events = db.suggestionEvents().all()
        requireNotNull(resolver.openOutputStream(target)) { "Cannot open $target" }.use { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("interactions.csv"))
                zip.write(buildString {
                    appendLine(LogCsv.HEADER)
                    interactions.forEach {
                        val offset = zone.rules.getOffset(Instant.ofEpochMilli(it.timestampMillis)).totalSeconds / 60
                        appendLine("$participant,${p.id(it.contactKey)},${it.channel.name},${it.direction.name},${it.timestampMillis},$offset,${if (it.unanswered) 1 else 0}")
                    }
                }.toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("events.csv"))
                zip.write(buildString {
                    appendLine(
                        "participant_id,timestamp_ms,utc_offset_minutes,algorithm,origin,shown,shown_last_channels," +
                            "chosen,chosen_rank,chosen_channel,predicted_channel,ringer_mode,connectivity,battery_level,activity_type,activity_confidence",
                    )
                    events.forEach { e ->
                        val shown = e.shownKeys.split(',').filter(String::isNotEmpty).joinToString(";") { p.id(it) }
                        appendLine(
                            listOf(
                                participant, e.timestamp, e.utcOffsetMinutes, e.algorithm, e.origin, shown,
                                e.shownLastChannels.replace(',', ';'), p.id(e.chosenKey), e.chosenRank ?: "", e.chosenChannel,
                                e.predictedChannel ?: "", e.ringerMode ?: "", e.connectivity ?: "", e.batteryLevel ?: "",
                                e.activityType ?: "", e.activityConfidence ?: "",
                            ).joinToString(","),
                        )
                    }
                }.toByteArray())
                zip.closeEntry()
            }
        }
        interactions.size + events.size
    }
}
