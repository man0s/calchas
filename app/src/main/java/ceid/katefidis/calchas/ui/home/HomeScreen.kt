package ceid.katefidis.calchas.ui.home

import ceid.katefidis.calchas.ui.dialpad.DialRequest
import kotlinx.coroutines.flow.drop
import ceid.katefidis.calchas.data.matching
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.KeyboardOptions
import ceid.katefidis.calchas.graph
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.window.core.layout.WindowSizeClass
import ceid.katefidis.calchas.ui.components.LocalSharedScopes
import ceid.katefidis.calchas.ui.components.displayName
import androidx.compose.material.icons.filled.Call
import androidx.compose.foundation.layout.statusBarsPadding
import ceid.katefidis.calchas.ui.theme.CallGreen
import ceid.katefidis.calchas.telecom.InCallActivity
import ceid.katefidis.calchas.telecom.CallManager
import ceid.katefidis.calchas.telecom.CallUi
import ceid.katefidis.calchas.ui.components.isolate
import ceid.katefidis.calchas.ui.components.AppLogo
import ceid.katefidis.calchas.ui.components.compactElapsed
import ceid.katefidis.calchas.ui.components.reasonLabel
import ceid.katefidis.calchas.ui.components.ltr
import ceid.katefidis.calchas.ui.components.SharedScopes
import ceid.katefidis.calchas.ui.components.sharedBounds
import ceid.katefidis.calchas.ui.components.sharedElement
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AppBarWithSearch
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.data.Person
import ceid.katefidis.calchas.data.RecentEntry
import ceid.katefidis.calchas.data.SuggestedPerson
import ceid.katefidis.calchas.predictor.Channel
import ceid.katefidis.calchas.ui.components.Avatar
import ceid.katefidis.calchas.ui.components.ChannelIcon
import ceid.katefidis.calchas.ui.components.DirectionIcon
import ceid.katefidis.calchas.ui.components.SegmentedRow
import ceid.katefidis.calchas.ui.components.channelLabel
import ceid.katefidis.calchas.ui.components.relativeTime
import ceid.katefidis.calchas.ui.components.LimitedFontScale
import ceid.katefidis.calchas.ui.dialpad.DialpadContent
import kotlinx.coroutines.launch

/** Android asked for the call list, from its missed call notification. A new object each time. */
class RecentsRequest

/** The main screen's destinations, with their label and selected/unselected icons. */
enum class Tab(val label: Int, val selected: ImageVector, val unselected: ImageVector) {
    FOR_YOU(R.string.tab_for_you, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    RECENTS(R.string.recents, Icons.Filled.History, Icons.Outlined.History),
    CONTACTS(R.string.contacts, Icons.Filled.Contacts, Icons.Outlined.Contacts),
    KEYPAD(R.string.dialpad, Icons.Filled.Dialpad, Icons.Outlined.Dialpad),
}

/**
 * Main screen. Adaptive navigation (bottom bar on phones, rail on tablets and foldables)
 * between suggestions, recents, contacts and the keypad. Picking someone opens their details:
 * on phones the tapped avatar grows into a full screen (shared element, predictive back),
 * on wide windows the details fill a second pane beside the list.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScreen(
    vm: HomeViewModel,
    dialRequest: DialRequest?,
    openRequest: OpenRequest?,
    recentsRequest: RecentsRequest?,
    onSettings: () -> Unit,
    onInsights: () -> Unit,
    onFinishSetup: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(if (dialRequest != null) Tab.KEYPAD else if (recentsRequest != null) Tab.RECENTS else Tab.FOR_YOU) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.could_not_start)
    val notify: (Boolean) -> Unit = { ok -> if (!ok) scope.launch { snackbar.showSnackbar(failed) } }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    // Hoisted so each tab keeps its scroll position while details are open or tabs change.
    val forYouList = rememberLazyListState()
    val recentsList = rememberLazyListState()
    val contactsList = rememberLazyListState()
    val contactsFilter = rememberTextFieldState()
    // Here and not in the keypad: turning a large phone changes the layout, and what is kept inside it is lost.
    val typed = rememberSaveable { mutableStateOf("") }
    val wide = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(dialRequest) { if (vm.isNew(dialRequest)) { vm.dismiss(); tab = Tab.KEYPAD } }
    LaunchedEffect(recentsRequest) { if (vm.isNew(recentsRequest)) { vm.dismiss(); tab = Tab.RECENTS } }
    LaunchedEffect(openRequest) { openRequest?.takeIf(vm::isNew)?.let { vm.openKey(it.key, it.origin) } }

    val detail: @Composable (Selection, Modifier) -> Unit = { sel, modifier ->
        PersonDetail(
            selection = sel,
            history = snapshot.timeline.filter { it.person.key == sel.person.key }.take(20),
            showPhotos = settings.showPhotos,
            onCommunicate = { ch, number -> notify(vm.communicate(sel.person, ch, number, sel.origin)) },
            onAddContact = vm::addContact,
            onBlock = { vm.setBlocked(sel.person, it) },
            onClose = vm::dismiss,
            modifier = modifier,
        )
    }

    val shell: @Composable () -> Unit = {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                Tab.entries.forEach { t ->
                    item(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(if (tab == t) t.selected else t.unselected, null) },
                        label = { LimitedFontScale(1.3f) { Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                        modifier = Modifier.testTag("tab_${t.name.lowercase()}"),
                    )
                }
            },
        ) {
            Scaffold(topBar = { ReturnToCall() }) { padding ->
                Row(Modifier.padding(padding)) {
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(tab, label = "tab") { current ->
                            when (current) {
                                Tab.FOR_YOU -> ForYou(vm, forYouList, onSettings, onInsights, onFinishSetup) { tab = it }
                                Tab.RECENTS -> Recents(vm, recentsList)
                                Tab.CONTACTS -> Contacts(vm, contactsList, contactsFilter)
                                Tab.KEYPAD -> DialpadContent(dialRequest, typed, onCall = { ok -> notify(ok) })
                            }
                        }
                    }
                    // The keypad calls directly and never fills the pane, and a phone on its side has no room for both.
                    if (wide && tab != Tab.KEYPAD) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.width(420.dp).fillMaxHeight().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                        ) {
                            AnimatedContent(selection, contentKey = { it?.sourceId }, label = "pane") { sel ->
                                if (sel == null) PersonDetailPlaceholder() else detail(sel, Modifier)
                            }
                        }
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (wide) {
            shell()
            BackHandler(enabled = selection != null) { vm.dismiss() }
        } else {
            SharedTransitionLayout {
                AnimatedContent(
                    selection,
                    contentKey = { it?.sourceId },
                    transitionSpec = { fadeIn(tween(300, delayMillis = 60)) togetherWith fadeOut(tween(200)) },
                    label = "details",
                ) { sel ->
                    CompositionLocalProvider(LocalSharedScopes provides SharedScopes(this@SharedTransitionLayout, this)) {
                        if (sel == null) shell()
                        else PredictiveBackSurface(onBack = vm::dismiss) { detail(sel, Modifier.navigationBarsPadding()) }
                    }
                }
            }
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (selection == null && !wide) 88.dp else 16.dp),
        )
    }
}

/** The way back to the call screen, which the user may have left without a notification to return by. */
@Composable
private fun ReturnToCall() {
    val calls by CallManager.ui.collectAsStateWithLifecycle()
    val call = calls.firstOrNull { !it.isRinging } ?: calls.firstOrNull() ?: return
    val context = LocalContext.current
    ReturnToCallBar(call) { context.startActivity(InCallActivity.intent(context)) }
}

@Composable
internal fun ReturnToCallBar(call: CallUi, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = CallGreen,
        contentColor = Color.White,
        modifier = modifier.fillMaxWidth().testTag("return_to_call"),
    ) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Call, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.return_to_call), style = MaterialTheme.typography.labelLarge)
            (call.name ?: call.number)?.let {
                Text(" · " + isolate(it), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Full-screen details that shrink with the back gesture (predictive back), so the list behind
 * can be previewed before letting go.
 */
@Composable
private fun PredictiveBackSurface(onBack: () -> Unit, content: @Composable () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler { events ->
        try {
            events.collect { progress = it.progress }
            onBack()
        } catch (e: CancellationException) {
            progress = 0f
            throw e
        }
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize().graphicsLayer {
            val scale = 1f - 0.1f * progress
            scaleX = scale
            scaleY = scale
            shape = RoundedCornerShape(32.dp * progress)
            clip = true
        },
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ForYou(vm: HomeViewModel, listState: LazyListState, onSettings: () -> Unit, onInsights: () -> Unit, onFinishSetup: () -> Unit, goTo: (Tab) -> Unit) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val setup by vm.setup.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize().testTag("for_you_list"), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item { AppSearchBar(vm, onSettings, onInsights) }
        if (!setup.contacts || (!setup.callLog && !setup.isDefaultDialer)) {
            item { SetupCard(setup.isDefaultDialer, onFinishSetup) }
        }
        item { SectionTitle(stringResource(R.string.suggestions)) }
        item {
            when {
                loading && snapshot.suggestions.isEmpty() ->
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                snapshot.suggestions.isEmpty() -> EmptyText(stringResource(R.string.no_suggestions))
                else -> SuggestionsCard(snapshot.suggestions, settings.showPhotos) { s -> vm.open(s.person, Origin.SUGGESTION, "s:${s.person.key}") }
            }
        }
        // People already among the suggestions are not repeated below them.
        val suggested = snapshot.suggestions.mapTo(HashSet()) { it.person.key }
        val otherRecents = snapshot.recents.filter { it.person.key !in suggested }
        if (otherRecents.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.recents), Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { goTo(Tab.RECENTS) }) { Text(stringResource(R.string.see_all)) }
                }
            }
            recentItems(otherRecents.take(5), settings.showPhotos, vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSearchBar(vm: HomeViewModel, onSettings: () -> Unit, onInsights: () -> Unit) {
    val results by vm.results.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val searchState = rememberSearchBarState()
    val text = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect(vm::setQuery) }
    val collapse: () -> Unit = { scope.launch { searchState.animateToCollapsed() }; text.clearText() }

    val input = @Composable {
        SearchBarDefaults.InputField(
            textFieldState = text,
            searchBarState = searchState,
            onSearch = { },
            placeholder = { Text(stringResource(R.string.search_contacts)) },
            leadingIcon = {
                if (searchState.currentValue == SearchBarValue.Expanded) {
                    IconButton(onClick = collapse) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                } else AppLogo(size = 30.dp)
            },
        )
    }
    AppBarWithSearch(
        state = searchState,
        inputField = input,
        actions = {
            IconButton(onClick = onInsights) { Icon(Icons.Default.Insights, stringResource(R.string.insights)) }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
        },
    )
    ExpandedFullScreenSearchBar(state = searchState, inputField = input) {
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            if (text.text.isNotBlank() && results.isEmpty()) item { EmptyText(stringResource(R.string.no_results)) }
            itemsIndexed(results, key = { _, p -> p.key }) { i, p ->
                PersonRow(p, settings.showPhotos, i, results.size) { collapse(); vm.open(p, Origin.SEARCH) }
            }
        }
    }
}

@Composable
private fun Recents(vm: HomeViewModel, listState: LazyListState) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.missedCallsSeen()
        onPauseOrDispose { }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("recents_list"), state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
        item { ScreenTitle(stringResource(R.string.recents)) }
        if (snapshot.recents.isEmpty()) item { EmptyText(stringResource(R.string.no_recents)) }
        recentItems(snapshot.recents, settings.showPhotos, vm)
    }
}

/**
 * All contacts by initial letter, under a search field that stays in place while the list scrolls.
 * Typing filters the list; tapping a person opens the ways to contact them. [filter] is held by
 * the caller, so the text is still there after going back from a person.
 */
@Composable
private fun Contacts(vm: HomeViewModel, listState: LazyListState, filter: TextFieldState) {
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val query = filter.text.toString()
    val searching = query.isNotBlank()
    val shown = remember(contacts, query) { contacts.matching(query) }
    val groups = remember(shown) { shown.groupBy { it.name.firstOrNull()?.uppercaseChar()?.takeIf(Char::isLetter) ?: '#' } }
    val focus = LocalFocusManager.current

    BackHandler(enabled = searching) { filter.clearText(); focus.clearFocus() }
    // Start from the best match on new text (drop(1): not when coming back to the screen).
    LaunchedEffect(filter) { snapshotFlow { filter.text.toString() }.drop(1).collect { listState.scrollToItem(0) } }
    // The keyboard covers half of the list, so it goes away as soon as the user scrolls.
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) focus.clearFocus() }

    Column(Modifier.fillMaxSize()) {
        ContactSearchField(filter, onSearch = focus::clearFocus)
        LazyColumn(Modifier.fillMaxSize().testTag("contacts_list"), state = listState, contentPadding = PaddingValues(bottom = 8.dp)) {
            when {
                contacts.isEmpty() -> item { EmptyText(stringResource(R.string.no_contacts)) }
                shown.isEmpty() -> item { EmptyText(stringResource(R.string.no_results)) }
                searching -> itemsIndexed(shown, key = { _, p -> p.key }) { i, p ->
                    PersonRow(p, settings.showPhotos, i, shown.size, "c:${p.key}") { vm.open(p, Origin.SEARCH, "c:${p.key}") }
                }
                // One segmented group per initial letter.
                else -> groups.forEach { (letter, people) ->
                    item(key = "h$letter") { SectionTitle(letter.toString()) }
                    itemsIndexed(people, key = { _, p -> p.key }) { i, p ->
                        PersonRow(p, settings.showPhotos, i, people.size, "c:${p.key}") { vm.open(p, Origin.CONTACTS, "c:${p.key}") }
                    }
                }
            }
        }
    }
}

/** A pill-shaped search field with a button that clears it. */
@Composable
internal fun ContactSearchField(state: TextFieldState, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    TextField(
        state = state,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("contacts_search"),
        placeholder = { Text(stringResource(R.string.search_contacts)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (state.text.isNotEmpty()) {
            { IconButton(onClick = { state.clearText() }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) } }
        } else null,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Search),
        onKeyboardAction = { onSearch() },
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

private fun LazyListScope.recentItems(recents: List<RecentEntry>, showPhotos: Boolean, vm: HomeViewModel) {
    itemsIndexed(recents, key = { _, r -> "r" + r.person.key }) { i, r ->
        val id = "r:${r.person.key}"
        SegmentedRow(
            i, recents.size,
            onClick = { vm.open(r.person, Origin.RECENTS, id) },
                supporting = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DirectionIcon(r.interaction.direction, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        r.channels.forEach { ch ->
                            ChannelIcon(ch, Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(relativeTime(r.interaction.timestampMillis))
                    }
                },
                leading = { Avatar(displayName(r.person), r.person.photoUri, size = 40.dp, showPhoto = showPhotos, modifier = Modifier.sharedElement("avatar:$id")) },
                trailing = if (!r.person.isContact && r.person.number != null) {
                    { IconButton(onClick = { vm.addContact(r.person.number) }) { Icon(Icons.Default.PersonAdd, stringResource(R.string.add_contact)) } }
                } else null,
        ) { Text(isolate(displayName(r.person)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sharedBounds("name:$id")) }
    }
}

/** The suggestions, four per row, in a tonal card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuggestionsCard(suggestions: List<SuggestedPerson>, showPhotos: Boolean, onOpen: (SuggestedPerson) -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            maxItemsInEachRow = 4,
        ) {
            suggestions.forEach { s -> SuggestionTile(s, showPhotos) { onOpen(s) } }
        }
    }
}

@Composable
private fun SuggestionTile(s: SuggestedPerson, showPhoto: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Avatar(s.person.name, s.person.photoUri, size = 60.dp, showPhoto = showPhoto, modifier = Modifier.sharedElement("avatar:s:${s.person.key}"))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.align(Alignment.BottomEnd).size(24.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { ChannelIcon(s.channels.firstOrNull() ?: s.suggestion.lastChannel, Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (s.person.isContact) {
            Text(isolate(s.person.name), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.sharedBounds("name:s:${s.person.key}"))
        } else {
            // A number without a contact must be readable in full: it shrinks to fit the tile
            // instead of being cut off with an ellipsis.
            val graph = LocalContext.current.graph
            Text(
                ltr(remember(s.person.key) { graph.phoneNumbers.shortLabel(s.person) }),
                maxLines = 1,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
                modifier = Modifier.padding(horizontal = 2.dp).sharedBounds("name:s:${s.person.key}"),
            )
        }
        // Why this person, when something stands out (a missed call, the usual time); otherwise how long ago.
        val reason = reasonLabel(s.suggestion.reason)
        Text(
            reason ?: compactElapsed(s.suggestion.lastTimestampMillis),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
            color = if (reason != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One person in a segmented list; [sourceId] makes the avatar and name shared elements. */
@Composable
internal fun PersonRow(person: Person, showPhoto: Boolean, index: Int, count: Int, sourceId: String? = null, onClick: () -> Unit) {
    SegmentedRow(
        index, count, onClick = onClick,
        leading = { Avatar(person.name, person.photoUri, size = 40.dp, showPhoto = showPhoto, modifier = Modifier.sharedElement(sourceId?.let { "avatar:$it" })) },
        supporting = person.number?.takeIf { person.isContact }?.let { n -> { Text(ltr(n)) } },
    ) { Text(isolate(person.name), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sharedBounds(sourceId?.let { "name:$it" })) }
}

@Composable
private fun ScreenTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 32.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SetupCard(isDefaultDialer: Boolean, onFinishSetup: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.setup_incomplete_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(if (isDefaultDialer) R.string.setup_incomplete_permissions else R.string.setup_incomplete_dialer))
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onFinishSetup) { Text(stringResource(R.string.finish_setup)) }
        }
    }
}
