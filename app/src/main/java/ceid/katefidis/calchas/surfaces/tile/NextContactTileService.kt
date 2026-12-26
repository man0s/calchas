package ceid.katefidis.calchas.surfaces.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ceid.katefidis.calchas.MainActivity
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Origin
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.surfaces.OpenPerson
import ceid.katefidis.calchas.surfaces.quietly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick Settings tile: shows who you will most likely contact next; tap to open their details. */
class NextContactTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refresh: Job? = null

    override fun onStartListening() {
        render()
        val snapshot = graph.repository.snapshot.value
        if (snapshot.isStale() && graph.capabilities.contacts && refresh?.isActive != true) {
            refresh = scope.launch { quietly { graph.repository.refresh() }; render() }
        }
    }

    override fun onStopListening() {
        refresh?.cancel()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render() {
        val tile = qsTile ?: return
        val top = graph.repository.snapshot.value.suggestions.firstOrNull()
        tile.label = getString(R.string.tile_label)
        tile.subtitle = top?.person?.let(graph.phoneNumbers::shortLabel) ?: getString(R.string.tile_empty)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_call)
        tile.state = if (top != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val top = graph.repository.snapshot.value.suggestions.firstOrNull()
        val intent = top?.let { OpenPerson.intent(this, it.person.key, Origin.TILE) }
            ?: Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        unlockAndRun {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }
}
