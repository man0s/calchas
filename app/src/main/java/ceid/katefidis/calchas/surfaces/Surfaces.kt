package ceid.katefidis.calchas.surfaces

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import androidx.glance.appwidget.updateAll
import ceid.katefidis.calchas.data.CommunicationRepository
import ceid.katefidis.calchas.data.SettingsRepository
import ceid.katefidis.calchas.surfaces.tile.NextContactTileService
import ceid.katefidis.calchas.surfaces.widget.SuggestionsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the suggestions shown outside the app (launcher shortcuts, home screen widget,
 * Quick Settings tile) in step with the app. Only reacts when the suggested people change.
 */
class Surfaces(
    private val context: Context,
    private val repository: CommunicationRepository,
    private val settings: SettingsRepository,
    scope: CoroutineScope,
) {
    init {
        scope.launch {
            repository.snapshot
                .drop(1) // the empty value before the first refresh is not a change
                .map { s -> s.suggestions.map { it.person } }
                .distinctUntilChanged { a, b -> a.map { it.key } == b.map { it.key } }
                .collect { people ->
                    if (people.isEmpty()) LauncherShortcuts.clear(context)
                    else LauncherShortcuts.publish(context, people, settings.current().showPhotos)
                    quietly { SuggestionsWidget().updateAll(context) }
                    quietly { TileService.requestListeningState(context, ComponentName(context, NextContactTileService::class.java)) }
                }
        }
    }
}
