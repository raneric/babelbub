package app.tapslate.feature.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.tapslate.overlay.OverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The "Babelbub" tile in Quick Settings: starts or stops the bubble without opening the app.
 *
 * Stopping is direct. Starting needs the screen-capture consent dialog, which only an
 * activity can show, so the tile opens the invisible [StartBubbleActivity] and collapses
 * the panel. The tile is lit while [OverlayService.running].
 */
class BubbleTileService : TileService() {

    companion object {
        /** Asks the system to refresh the tile, e.g. after the bubble started or stopped elsewhere. */
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, BubbleTileService::class.java))
            }
        }
    }

    /** Lives while the tile is visible, so a start or stop shows on the tile right away. */
    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        scope?.cancel()
        scope = MainScope().also { s ->
            s.launch { OverlayService.running.collect(::render) }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (OverlayService.running.value) {
            OverlayService.stop(this)
            return
        }
        // The consent dialog must not show over the lock screen.
        if (isLocked) unlockAndRun(::openStarter) else openStarter()
    }

    // The Intent overload is only used below Android 14, where the PendingIntent one doesn't exist.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openStarter() {
        val intent = StartBubbleActivity.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            // The Intent variant throws on Android 14+ for apps targeting 34+; fine below that.
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(running: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
