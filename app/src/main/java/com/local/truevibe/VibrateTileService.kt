package com.local.truevibe

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.local.truevibe.RingerMath.SilentDisplay

/**
 * Quick Settings tile: Vibrate <-> Ring, or Ring -> Vibrate -> DND -> Ring when enabled.
 *
 * A tap redraws the tile immediately, then changes the ringer on a background thread. Only if
 * Android's Background Audio Hardening ignores that call does it fall back to [RingerToggleService].
 */
class VibrateTileService : TileService() {

    private data class Look(
        @StringRes val label: Int,
        @StringRes val subtitle: Int,
        @DrawableRes val icon: Int,
        val active: Boolean
    )

    private var shown: Look? = null
    private val handler = Handler(Looper.getMainLooper())
    private val resync = Runnable { render(RingerController.currentMode(this)) }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isInitialStickyBroadcast) resync.run()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        shown = null
        val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply {
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        resync.run()
    }

    override fun onStopListening() {
        handler.removeCallbacks(resync)
        unregisterReceiver(stateReceiver)
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        resync.run()
    }

    override fun onClick() {
        super.onClick()
        val target = RingerController.nextMode(this)
        // An app-requested Silent always enables DND, so draw that rather than flicker via Silent.
        render(target, if (RingerMath.isSilent(target)) SilentDisplay.DND else null)
        RingerController.request(this, target) { applied ->
            if (applied == false) startFallback(target) else if (applied == null) resync.run()
        }
    }

    /** Background Audio Hardening ignored the direct call; a brief foreground service is allowed. */
    private fun startFallback(target: Int) {
        try {
            startForegroundService(
                Intent(this, RingerToggleService::class.java)
                    .putExtra(RingerToggleService.EXTRA_TARGET_MODE, target)
            )
        } catch (_: IllegalStateException) {
            // Foreground start refused; the delayed resync shows the real state.
        }
        handler.removeCallbacks(resync)
        handler.postDelayed(resync, RESYNC_DELAY_MS)
    }

    private fun render(
        mode: Int,
        silent: SilentDisplay? = if (RingerMath.isSilent(mode)) RingerController.silentDisplay(this) else null
    ) {
        val tile = qsTile ?: return
        val vibrate = RingerMath.isVibrate(mode)
        val look = if (!RingerController.canCycleSilent(this)) {
            val subtitle = when (silent) {
                SilentDisplay.DND -> R.string.tile_label_dnd
                SilentDisplay.SILENT -> R.string.tile_label_silent
                SilentDisplay.UNKNOWN -> R.string.status_unknown
                null -> if (vibrate) R.string.tile_subtitle_vibrate else R.string.tile_subtitle_ring
            }
            Look(R.string.tile_label, subtitle, R.drawable.ic_vibrate_tile, vibrate)
        } else when (silent) {
            SilentDisplay.DND -> Look(R.string.tile_label_dnd, R.string.tile_subtitle_dnd, R.drawable.ic_dnd_tile, true)
            SilentDisplay.SILENT ->
                Look(R.string.tile_label_silent, R.string.tile_subtitle_silent_active, R.drawable.ic_silent_tile, true)
            SilentDisplay.UNKNOWN ->
                Look(R.string.tile_label_ringer, R.string.status_unknown, android.R.drawable.ic_dialog_alert, true)
            null -> if (vibrate) {
                Look(R.string.tile_label_vibrate, R.string.tile_subtitle_vibrate, R.drawable.ic_vibrate_tile, true)
            } else {
                Look(R.string.tile_label_ring, R.string.tile_subtitle_normal, R.drawable.ic_ring_tile, false)
            }
        }
        if (look == shown) return
        shown = look

        tile.label = getString(look.label)
        tile.subtitle = getString(look.subtitle)
        tile.icon = Icon.createWithResource(this, look.icon)
        tile.state = if (look.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private companion object {
        const val RESYNC_DELAY_MS = 1_000L
    }
}
