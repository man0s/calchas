package ceid.katefidis.calchas.data

import ceid.katefidis.calchas.data.db.CalchasDatabase
import ceid.katefidis.calchas.data.db.MessengerEventEntity
import ceid.katefidis.calchas.data.db.SuggestionEventEntity
import ceid.katefidis.calchas.data.sources.CallLogSource
import ceid.katefidis.calchas.data.sources.Observed
import ceid.katefidis.calchas.data.sources.SmsSource
import ceid.katefidis.calchas.predictor.collapseDuplicates
import ceid.katefidis.calchas.predictor.AdaptivePredictor
import ceid.katefidis.calchas.predictor.AnswerPredictor
import ceid.katefidis.calchas.predictor.CallAdvice
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.predictor.ClassicFrPredictor
import ceid.katefidis.calchas.predictor.DecayedChannelPredictor
import ceid.katefidis.calchas.predictor.Direction
import ceid.katefidis.calchas.predictor.Interaction
import ceid.katefidis.calchas.predictor.PredictionContext
import ceid.katefidis.calchas.predictor.Suggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Where the user picked the person they contacted. Stored with each suggestion event for the insights. */
enum class Origin {
    SUGGESTION, RECENTS, CONTACTS, SEARCH, DIALPAD,
    /** Launcher shortcut, home screen widget and Quick Settings tile: suggestions shown outside the app. */
    SHORTCUT, WIDGET, TILE;

    /** True when the person was picked from a list of suggestions, wherever it was shown. */
    val fromSuggestions: Boolean get() = this == SUGGESTION || this == SHORTCUT || this == WIDGET || this == TILE
}

/** A suggestion ready for display: the person, the predictor's [Suggestion] and the channels to offer. */
data class SuggestedPerson(
    val person: Person,
    val suggestion: Suggestion,
    /** Channels ordered by predicted probability, best first. */
    val channels: List<Channel>,
)

/**
 * One person in the recents list: their latest interaction and the channels used recently,
 * newest first. A person appears once however many calls and messages there were.
 */
data class RecentEntry(val person: Person, val interaction: Interaction, val channels: List<Channel> = listOf(interaction.channel), val seconds: Long = 0)

/** Everything the main screen and the surfaces outside the app show, computed by [CommunicationRepository.refresh]. */
data class Snapshot(
    val suggestions: List<SuggestedPerson> = emptyList(),
    val recents: List<RecentEntry> = emptyList(),
    /** Every interaction (deduplicated), newest first, for a person's history. */
    val timeline: List<RecentEntry> = emptyList(),
    val computedAt: Long = 0,
) {
    /** Suggestions depend on the time of day; recompute ones older than a quarter of an hour. */
    fun isStale(now: Long = System.currentTimeMillis()) = now - computedAt > 15 * 60_000L
}

/**
 * The one place that combines all sources (call log, SMS, messenger events) into a history,
 * runs the predictors on it and records what the user does.
 *
 * Each [refresh] reloads the last [HISTORY_DAYS] days, merges duplicate records of one communication,
 * lets the adaptive ranker learn from the outgoing interactions it has not seen and publishes a [Snapshot].
 */
class CommunicationRepository(
    private val db: CalchasDatabase,
    private val settings: SettingsRepository,
    private val contacts: ContactDirectory,
    private val blocked: BlockedNumbers,
    private val callLog: CallLogSource,
    private val sms: SmsSource,
    private val capabilities: Capabilities,
    private val deviceContext: DeviceContext,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val channelPredictor = DecayedChannelPredictor()
    private val answerPredictor = AnswerPredictor()
    private val learnMutex = Mutex()
    private val _snapshot = MutableStateFlow(Snapshot())
    val snapshot: StateFlow<Snapshot> = _snapshot

    /** [observed] is what the predictors see; [others] are calls that only the recents show. */
    private class History(val observed: List<Observed>, val others: List<Observed>) {
        val interactions = observed.map { it.interaction }
        /** Each person with the number of the newest interaction (the list is newest first). */
        val people: Map<String, Person> = observed.asReversed().associate { it.interaction.contactKey to it.person }
    }

    /** The history of the last [refresh], so opening a person does not read all sources again. */
    @Volatile private var latest: History? = null

    private suspend fun loadHistory(now: Long, s: UserSettings): History = withContext(Dispatchers.IO) {
        val since = now - HISTORY_DAYS * DAY_MS
        val observed = ArrayList<Observed>()
        val others = ArrayList<Observed>()
        if (capabilities.callLog) callLog.read(since).let { observed += it.people; others += it.others }
        if (s.useSms && capabilities.sms) observed += sms.read(since)
        observed += db.messengerEvents().since(since).mapNotNull { e ->
            // Notification-derived events count only while enabled; conversations started in Calchas always count.
            val channel = Channel.fromCode(e.channel)
            if (!s.useMessengers && e.direction != Direction.OUTGOING.name) return@mapNotNull null
            // Resolve again on every load: someone first seen by name may have become a contact since,
            // and must then be the same person as in the call log, not a second entry.
            val person = contacts.byKey(e.contactKey)?.let { p -> if (e.number in p.numbers) p.copy(number = e.number) else p }
                ?: e.number?.let(contacts::forNumber)?.takeIf { it.isContact }
                ?: contacts.forName(e.displayName).takeIf { it.isContact }
                ?: Person(e.contactKey, e.displayName, e.number, null, null)
            Observed(Interaction(person.key, channel, Direction.valueOf(e.direction), e.timestamp), person)
        }
        History(collapseDuplicates(observed) { it.interaction }, collapseDuplicates(others) { it.interaction })
    }

    /**
     * The adaptive ranker lives as long as the process: its feature state only takes in the
     * interactions that are new since the last refresh. It is rebuilt when the learning was reset
     * in Settings (the stored learnedUntil then falls behind the live one).
     */
    private var adaptive: AdaptivePredictor? = null

    private fun adaptiveFor(s: UserSettings): AdaptivePredictor =
        adaptive?.takeIf { s.learnedUntil >= it.learnedUntil }
            ?: AdaptivePredictor(weights = s.learnedWeights, learnedUntil = s.learnedUntil).also { adaptive = it }

    /**
     * Updates the adaptive ranker and learns from every outgoing interaction it has not seen,
     * not only picks among the suggestions. Messages sent inside a messenger are not visible to Calchas, so they
     * are not learned from. On the first run this trains on the whole history on the phone.
     * The adaptive ranker keeps learning while Classic FR is selected, so switching back is seamless.
     */
    private suspend fun learn(history: List<Interaction>): AdaptivePredictor = learnMutex.withLock {
        val s = settings.current()
        val predictor = adaptiveFor(s)
        val steps = predictor.ingest(history, ZoneId.systemDefault())
        if (steps > 0) {
            settings.update {
                it.copy(learnedWeights = predictor.weights.copyOf(), learningUpdates = it.learningUpdates + steps, learnedUntil = predictor.learnedUntil)
            }
        }
        predictor
    }

    /** Recomputes suggestions and recents from all enabled sources. */
    suspend fun refresh(): Snapshot = withContext(Dispatchers.Default) {
        val s = settings.current()
        val now = clock()
        deleteExpired()
        val history = loadHistory(now, s).also { latest = it }
        val context = PredictionContext(now, ZoneId.systemDefault())
        val adaptive = learn(history.interactions)
        // Blocked people are not suggested; rank a few more so that the list stays full.
        val hidden = blocked.all().let { list -> history.people.filterValues { it.isBlockedIn(list) }.keys }
        val wanted = s.suggestionCount + hidden.size
        val ranked = when (s.algorithm) {
            Algorithm.CLASSIC -> ClassicFrPredictor(s.frequencyWindowDays, s.recencyWindowHours, s.frequencyWeight)
                .rank(history.interactions, context, wanted)
            Algorithm.ADAPTIVE -> learnMutex.withLock { adaptive.rank(history.interactions, context, wanted) }
        }
        val suggestions = ranked.filter { it.contactKey !in hidden }.take(s.suggestionCount).mapNotNull { sg ->
            val person = history.people[sg.contactKey] ?: return@mapNotNull null
            val dist = channelPredictor.distribution(sg.contactKey, history.interactions, context)
            SuggestedPerson(person, sg, dist.entries.sortedByDescending { it.value }.map { it.key })
        }
        val everything = (history.observed + history.others).sortedByDescending { it.interaction.timestampMillis }
        val byPerson = everything.groupBy { it.interaction.contactKey }
        val recents = byPerson.values.map { list ->
            RecentEntry(list.first().person, list.first().interaction, list.map { it.interaction.channel }.distinct())
        }.sortedByDescending { it.interaction.timestampMillis }.take(RECENTS_LIMIT)
        val timeline = everything.take(TIMELINE_LIMIT).map { RecentEntry(it.person, it.interaction, seconds = it.seconds) }
        Snapshot(suggestions, recents, timeline, now).also { _snapshot.value = it }
    }

    /** Channels for any person, best first, for the quick actions sheet. */
    suspend fun channelsFor(person: Person): List<Channel> = withContext(Dispatchers.Default) {
        val now = clock()
        val history = latest ?: loadHistory(now, settings.current())
        channelPredictor.distribution(person.key, history.interactions, PredictionContext(now))
            .entries.sortedByDescending { it.value }.map { it.key }
    }

    /** When [person] is most likely to pick up a call, or null when the calls so far do not show it. */
    suspend fun callAdvice(person: Person): CallAdvice? = withContext(Dispatchers.Default) {
        val now = clock()
        val history = latest ?: loadHistory(now, settings.current())
        answerPredictor.advice(person.key, history.interactions, PredictionContext(now))
    }

    /**
     * Records that the user started a communication. Stores the event with what was on screen,
     * stores in-app messenger and SMS starts as interactions, and trains the adaptive ranker.
     */
    suspend fun recordChoice(person: Person, channel: Channel, origin: Origin) = withContext(Dispatchers.IO) {
        val s = settings.current()
        val now = clock()
        val shown = _snapshot.value.suggestions
        val rank = shown.indexOfFirst { it.person.key == person.key }.takeIf { it >= 0 }?.plus(1)
        val ctx = deviceContext.snapshot(includeActivity = s.useActivity && capabilities.activityRecognition)
        db.suggestionEvents().insert(
            SuggestionEventEntity(
                timestamp = now,
                utcOffsetMinutes = ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(now)).totalSeconds / 60,
                algorithm = s.algorithm.name,
                shownKeys = shown.joinToString(",") { it.person.key },
                shownLastChannels = shown.joinToString(",") { it.suggestion.lastChannel.code.toString() },
                chosenKey = person.key,
                chosenRank = rank,
                chosenChannel = channel.code,
                predictedChannel = shown.getOrNull((rank ?: 0) - 1)?.channels?.firstOrNull()?.code,
                origin = origin.name,
                ringerMode = ctx.ringerMode,
                connectivity = ctx.connectivity,
                batteryLevel = ctx.batteryLevel,
                activityType = ctx.activityType,
                activityConfidence = ctx.activityConfidence,
            ),
        )
        if (channel != Channel.CALL) {
            // Calls reach the call log by themselves; other channels are recorded here.
            db.messengerEvents().insert(
                MessengerEventEntity(0, person.key, person.name, person.number, channel.code, Direction.OUTGOING.name, now),
            )
        }
        // No learning here: the ranker learns from this interaction once it reaches the log
        // (call log, or the messenger event above), like from any other outgoing interaction.
    }

    /** Stores a messenger interaction seen in a notification, merging bursts of messages. */
    suspend fun recordMessenger(name: String, channel: Channel, direction: Direction, timestamp: Long) = withContext(Dispatchers.IO) {
        val person = contacts.forName(name)
        val latest = db.messengerEvents().latest(person.key, channel.code)
        if (latest != null && timestamp - latest.timestamp < BURST_MS && latest.direction == direction.name) return@withContext
        db.messengerEvents().insert(MessengerEventEntity(0, person.key, person.name, person.number, channel.code, direction.name, timestamp))
        deleteExpired()
    }

    /**
     * Deletes messenger and SMS events older than [HISTORY_DAYS] days, as the privacy policy promises.
     * Also runs without messenger notifications: conversations started in Calchas are stored there too.
     */
    suspend fun deleteExpired() = db.messengerEvents().deleteBefore(clock() - HISTORY_DAYS * DAY_MS)

    /**
     * Deletes everything Calchas stored (messenger events, suggestion log, learned weights, pseudonym key).
     * The system call log and contacts are not touched.
     */
    suspend fun deleteAllData() = withContext(Dispatchers.IO) {
        db.messengerEvents().deleteAll()
        db.suggestionEvents().deleteAll()
        settings.resetLearningAndSecret()
        latest = null
        _snapshot.value = Snapshot()
    }

    /** Interactions for the research export, with the people they belong to. */
    internal suspend fun exportHistory(): List<Interaction> = loadHistory(clock(), settings.current()).interactions

    companion object {
        const val HISTORY_DAYS = 60L
        const val DAY_MS = 86_400_000L
        private const val RECENTS_LIMIT = 100
        private const val TIMELINE_LIMIT = 1000
        private const val BURST_MS = 5 * 60_000L
    }
}
