package ceid.katefidis.calchas.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Messenger interactions (Viber, WhatsApp, ...) seen as notifications, and messenger or SMS
 * conversations the user started from Calchas. Calls come live from the system call log.
 */
@Entity(tableName = "messenger_events", indices = [Index("timestamp"), Index("contactKey")])
data class MessengerEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactKey: String,
    val displayName: String,
    val number: String?,
    val channel: Int,
    val direction: String,
    val timestamp: Long,
)

/**
 * One communication the user started, with the suggestions that were on screen and the
 * context at that moment. Mirrors the thesis' event_details table without location.
 */
@Entity(tableName = "suggestion_events", indices = [Index("timestamp")])
data class SuggestionEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val utcOffsetMinutes: Int,
    val algorithm: String,
    /** Comma-separated contact keys in display order. */
    val shownKeys: String,
    /** Comma-separated channel codes of the last interaction of each shown suggestion. */
    val shownLastChannels: String,
    val chosenKey: String,
    /** 1-based rank of the chosen contact among the shown suggestions; null when not shown. */
    val chosenRank: Int?,
    val chosenChannel: Int,
    val predictedChannel: Int?,
    /** Where the user started from: SUGGESTION, RECENTS, CONTACTS, SEARCH or DIALPAD. */
    val origin: String,
    val ringerMode: Int?,
    val connectivity: Int?,
    val batteryLevel: Int?,
    val activityType: Int?,
    val activityConfidence: Int?,
)

/** Messenger interactions (from notifications or started in Calchas). */
@Dao
interface MessengerEventDao {
    /** Stores one interaction. */
    @Insert
    suspend fun insert(event: MessengerEventEntity)

    /** Interactions after [since], newest first. */
    @Query("SELECT * FROM messenger_events WHERE timestamp > :since ORDER BY timestamp DESC")
    suspend fun since(since: Long): List<MessengerEventEntity>

    /** The newest interaction with [key] on [channel], to merge bursts of messages. */
    @Query("SELECT * FROM messenger_events WHERE contactKey = :key AND channel = :channel ORDER BY timestamp DESC LIMIT 1")
    suspend fun latest(key: String, channel: Int): MessengerEventEntity?

    /** Retention: removes interactions older than [before]. */
    @Query("DELETE FROM messenger_events WHERE timestamp < :before")
    suspend fun deleteBefore(before: Long)

    @Query("DELETE FROM messenger_events")
    suspend fun deleteAll()
}

/** The log of communications started in Calchas, for insights and the research export. */
@Dao
interface SuggestionEventDao {
    /** Stores one event. */
    @Insert
    suspend fun insert(event: SuggestionEventEntity)

    /** All events, oldest first. */
    @Query("SELECT * FROM suggestion_events ORDER BY timestamp")
    suspend fun all(): List<SuggestionEventEntity>

    /** Number of stored events. */
    @Query("SELECT COUNT(*) FROM suggestion_events")
    suspend fun count(): Int

    @Query("DELETE FROM suggestion_events")
    suspend fun deleteAll()
}

/** The app's Room database. Schemas are exported to app/schemas for migrations. */
@Database(entities = [MessengerEventEntity::class, SuggestionEventEntity::class], version = 1)
abstract class CalchasDatabase : RoomDatabase() {
    /** Messenger interactions. */
    abstract fun messengerEvents(): MessengerEventDao
    /** Suggestion events. */
    abstract fun suggestionEvents(): SuggestionEventDao

    companion object {
        /** Opens (or creates) calchas.db in the app's private storage. */
        fun create(context: Context): CalchasDatabase =
            Room.databaseBuilder(context, CalchasDatabase::class.java, "calchas.db").build()
    }
}
