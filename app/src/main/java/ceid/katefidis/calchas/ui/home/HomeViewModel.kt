package ceid.katefidis.calchas.ui.home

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
 */
data class Selection(val person: Person, val channels: List<Channel>, val origin: Origin, val sourceId: String)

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
        val available = predicted.filter(graph.launcher::isAvailable)
        _selection.value = Selection(person, available.ifEmpty { listOf(Channel.CALL, Channel.SMS) }, origin, sourceId)
    }

    /** Opens a person by key, from a launcher shortcut, the widget or the Quick Settings tile. */
    fun openKey(key: String, origin: Origin) = viewModelScope.launch {
        val person = snapshot.value.suggestions.firstOrNull { it.person.key == key }?.person
            ?: withContext(Dispatchers.IO) { graph.contacts.byKey(key) ?: key.removePrefix("n:").takeIf { key.startsWith("n:") }?.let(graph.contacts::forNumber) }
            ?: return@launch
        open(person, origin)
    }

    /** Closes the details. */
    fun dismiss() { _selection.value = null }

    /** Starts the communication; returns false when it could not be started. */
    fun communicate(person: Person, channel: Channel, origin: Origin): Boolean {
        val ok = graph.launcher.start(channel, person.number)
        if (ok) viewModelScope.launch { graph.repository.recordChoice(person, channel, origin) }
        if (ok) LauncherShortcuts.reportUsed(graph.context, person)
        if (ok) _selection.value = null
        return ok
    }

    /** Opens the system screen to save [number] as a contact. */
    fun addContact(number: String) = graph.launcher.addContact(number)
}
