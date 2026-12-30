package ceid.katefidis.calchas.ui.home

import kotlinx.coroutines.flow.update
import ceid.katefidis.calchas.data.isBlockedIn
import ceid.katefidis.calchas.predictor.CallAdvice
import ceid.katefidis.calchas.predictor.Direction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ceid.katefidis.calchas.AppGraph
import ceid.katefidis.calchas.data.ListMode
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.data.Person
import ceid.katefidis.calchas.data.Snapshot
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.surfaces.LauncherShortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A request to open someone's details when the app starts, e.g. from a launcher shortcut. */
data class OpenRequest(val key: String, val origin: Origin, val nonce: Long = System.nanoTime())

/** What onboarding has granted: the Phone role and the permissions suggestions depend on. */
data class SetupState(val isDefaultDialer: Boolean, val contacts: Boolean, val callLog: Boolean)

/**
 * The person whose details are open: who, which channels in predicted order, where they were
 * picked and [sourceId], the on-screen element the details grow out of (shared element key).
 * [picked] is a number the user searched for; [lastUsed] is the newest number on each channel;
 * [blocked] is null when numbers cannot be blocked here; [advice] says when to call, if known.
 */
data class Selection(
    val person: Person,
    val channels: List<Channel>,
    val origin: Origin,
    val sourceId: String,
    val picked: String? = null,
    val lastUsed: Map<Channel, String> = emptyMap(),
    val blocked: Boolean? = null,
    val advice: CallAdvice? = null,
)

class HomeViewModel(private val graph: AppGraph) : ViewModel() {
    val snapshot: StateFlow<Snapshot> = graph.repository.snapshot
    val settings: StateFlow<UserSettings> = graph.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    private val _contacts = MutableStateFlow<List<Person>>(emptyList())
    val contacts = _contacts.asStateFlow()
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _results = MutableStateFlow<List<Person>>(emptyList())
    val results = _results.asStateFlow()
    private val _selection = MutableStateFlow<Selection?>(null)
    val selection = _selection.asStateFlow()
    private val _setup = MutableStateFlow(setup())
    val setup = _setup.asStateFlow()
    private val _loading = MutableStateFlow(true)
    val loading = _loading.asStateFlow()

    private fun setup() = with(graph.capabilities) { SetupState(isDefaultDialer, contacts, callLog) }

    /** Re-reads permissions, recomputes the snapshot and reloads contacts. */
    fun refresh() = viewModelScope.launch {
        _setup.value = setup()
        graph.repository.refresh()
        _contacts.value = withContext(Dispatchers.IO) { graph.contacts.allContacts() }
        _loading.value = false
    }

    private var searchJob: Job? = null

    /** Updates the contact search results for [q]. */
    fun setQuery(q: String) {
        _query.value = q
        // A slower search for earlier text must not overwrite the results of the current one.
        searchJob?.cancel()
        searchJob = viewModelScope.launch { _results.value = withContext(Dispatchers.IO) { if (q.isBlank()) emptyList() else graph.contacts.search(q) } }
    }

    /** Stores which list the main screen shows. */
    fun setListMode(mode: ListMode) = viewModelScope.launch { graph.settings.update { it.copy(listMode = mode) } }

    /** Opens [person]'s details with the channels in predicted order. [sourceId] names the tapped element. */
    fun open(person: Person, origin: Origin, sourceId: String = "${origin.name}:${person.key}") = viewModelScope.launch {
        val predicted = snapshot.value.suggestions.firstOrNull { it.person.key == person.key }?.channels
            ?: graph.repository.channelsFor(person)
        // For messengers only what the user started counts: a notification does not say which number wrote.
        val lastUsed = snapshot.value.timeline
            .filter { it.person.key == person.key && (it.interaction.channel == Channel.CALL || it.interaction.direction == Direction.OUTGOING) }
            .asReversed().mapNotNull { r -> r.person.number?.let { r.interaction.channel to it } }.toMap()
        val main = withContext(Dispatchers.IO) { graph.contacts.byKey(person.key) }?.number
        val blocked = withContext(Dispatchers.IO) { if (graph.blocked.available && person.numbers.isNotEmpty()) person.isBlockedIn(graph.blocked.all()) else null }
        val picked = person.number.takeIf { origin == Origin.SEARCH && it != main }
        // Channels never used with anyone are missing from the prediction. A messenger that lists its
        // accounts but not this contact goes last: it would probably fail.
        val available = (predicted + Channel.entries).distinct().filter(graph.launcher::isAvailable)
            .filter { !person.isShortCode || it == Channel.CALL || it == Channel.SMS }.sortedBy { ch ->
            person.isContact && ch in graph.contacts.listedMessengers && person.messengerNumbers[ch] == null && ch !in lastUsed
        }
        _selection.value = Selection(person, available.ifEmpty { listOf(Channel.CALL, Channel.SMS) }, origin, sourceId, picked, lastUsed, blocked, graph.repository.callAdvice(person))
    }

    /** Blocks or unblocks all numbers of the open person, for calls and SMS. */
    fun setBlocked(person: Person, block: Boolean) = viewModelScope.launch {
        val now = withContext(Dispatchers.IO) { graph.blocked.set(person, block); person.isBlockedIn(graph.blocked.all()) }
        _selection.update { if (it?.person?.key == person.key) it.copy(blocked = now) else it }
        graph.repository.refresh()
    }

    /** Opens a person by key, from a launcher shortcut, the widget or the Quick Settings tile. */
    fun openKey(key: String, origin: Origin) = viewModelScope.launch {
        val person = snapshot.value.suggestions.firstOrNull { it.person.key == key }?.person
            ?: withContext(Dispatchers.IO) { graph.contacts.byKey(key) ?: key.removePrefix("n:").takeIf { key.startsWith("n:") }?.let(graph.contacts::forNumber) }
            ?: return@launch
        open(person, origin)
    }

    private val handled = HashSet<Any>()

    /**
     * True the first time it is asked about [request]. The main screen starts anew after Settings,
     * and what a shortcut, a link or a notification once asked for must not happen again then.
     */
    fun isNew(request: Any?): Boolean = request != null && handled.add(request)

    /** Whether [request] still waits for the main screen. */
    fun isWaiting(request: Any?): Boolean = request != null && request !in handled

    /** Closes the details. */
    fun dismiss() { _selection.value = null }

    /** Starts the communication on [number]; returns false when it could not be started. */
    fun communicate(person: Person, channel: Channel, number: String?, origin: Origin): Boolean {
        val ok = graph.launcher.start(channel, number)
        // A service number is not a person: it must not become a suggestion.
        if (ok && !person.isShortCode) viewModelScope.launch { graph.repository.recordChoice(person.copy(number = number), channel, origin) }
        if (ok) LauncherShortcuts.reportUsed(graph.context, person)
        if (ok) _selection.value = null
        return ok
    }

    /** The missed calls are on screen: removes Android's notification about them. */
    fun missedCallsSeen() {
        if (graph.capabilities.isDefaultDialer) viewModelScope.launch(Dispatchers.IO) { graph.launcher.clearMissedCalls() }
    }

    /** Opens the system screen to save [number] as a contact. */
    fun addContact(number: String) = graph.launcher.addContact(number)
}
