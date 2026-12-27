package com.local.truevibe

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.local.truevibe.RingerMath.SilentDisplay

/**
 * Quick Settings tile: Vibrate <-> Ring, or Ring -> Vibrate -> DND -> Ring when enabled.
 *
 * A tap redraws the tile immediately, then changes the ringer on a background thread with
 * tap coalescing. Only if Android's Background Audio Hardening ignores that call does it
 * fall back to [RingerToggleService].
 */
class VibrateTileService : TileService() {

    private data class Look(
        @param:StringRes @get:StringRes val label: Int,
        @param:StringRes @get:StringRes val subtitle: Int,
        @param:DrawableRes @get:DrawableRes val icon: Int,
        val active: Boolean
    )

    private var shown: Look? = null
    private var receiverRegistered = false
    private val iconCache = HashMap<Int, Icon>(5)
    private val stringCache = HashMap<Int, String>(12)

    private val resync = Runnable {
        val threeWay = RingerController.canCycleSilent(this)
        RingerController.withDisplayState(this) { mode, silent ->
            render(mode, silent, threeWay)
        }
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isInitialStickyBroadcast) resync.run()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                stateReceiver,
                STATE_FILTER,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        resync.run()
    }

    override fun onStopListening() {
        RingerController.mainHandler.removeCallbacks(resync)
        unregisterStateReceiver()
        super.onStopListening()
    }

    override fun onDestroy() {
        RingerController.mainHandler.removeCallbacks(resync)
        unregisterStateReceiver()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        stringCache.clear()
        shown = null
    }

    override fun onTileAdded() {
        super.onTileAdded()
        shown = null
        resync.run()
    }

    override fun onClick() {
        super.onClick()
        val threeWay = RingerController.canCycleSilent(this)
        val target = RingerController.nextMode(this, threeWay)
        // An app-requested Silent always enables DND, so draw that rather than flicker via Silent.
        render(target, if (RingerMath.isSilent(target)) SilentDisplay.DND else null, threeWay)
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
            RingerController.cancelFallback()
        }
        RingerController.mainHandler.removeCallbacks(resync)
        RingerController.mainHandler.postDelayed(resync, RESYNC_DELAY_MS)
    }

    private fun unregisterStateReceiver() {
        if (!receiverRegistered) return
        receiverRegistered = false
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered by the system.
        }
    }

    private fun cachedIcon(@DrawableRes resId: Int): Icon =
        iconCache.getOrPut(resId) { Icon.createWithResource(this, resId) }

    private fun cachedString(@StringRes resId: Int): String =
        stringCache.getOrPut(resId) { getString(resId) }

    private fun render(mode: Int, silent: SilentDisplay?, threeWay: Boolean) {
        val tile = qsTile ?: return
        val vibrate = RingerMath.isVibrate(mode)
        val look = if (!threeWay) {
            val subtitle = when (silent) {
                SilentDisplay.DND -> R.string.tile_label_dnd
                SilentDisplay.SILENT -> R.string.tile_label_silent
                SilentDisplay.UNKNOWN -> R.string.status_unknown
                null -> if (vibrate) R.string.tile_subtitle_vibrate else R.string.tile_subtitle_ring
            }
            Look(R.string.tile_label, subtitle, R.drawable.ic_vibrate_tile, vibrate)
        } else when (silent) {
            SilentDisplay.DND -> LOOK_DND
            SilentDisplay.SILENT -> LOOK_SILENT
            SilentDisplay.UNKNOWN -> LOOK_UNKNOWN
            null -> if (vibrate) LOOK_VIBRATE else LOOK_RING
        }
        if (look == shown) return
        shown = look

        tile.label = cachedString(look.label)
        tile.subtitle = cachedString(look.subtitle)
        tile.icon = cachedIcon(look.icon)
        tile.state = if (look.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private companion object {
        const val RESYNC_DELAY_MS = 1_000L

        val STATE_FILTER = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION).apply {
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }

        val LOOK_DND = Look(R.string.tile_label_dnd, R.string.tile_subtitle_dnd, R.drawable.ic_dnd_tile, true)
        val LOOK_SILENT = Look(R.string.tile_label_silent, R.string.tile_subtitle_silent_active, R.drawable.ic_silent_tile, true)
        val LOOK_UNKNOWN = Look(R.string.tile_label_ringer, R.string.status_unknown, android.R.drawable.ic_dialog_alert, true)
        val LOOK_VIBRATE = Look(R.string.tile_label_vibrate, R.string.tile_subtitle_vibrate, R.drawable.ic_vibrate_tile, true)
        val LOOK_RING = Look(R.string.tile_label_ring, R.string.tile_subtitle_normal, R.drawable.ic_ring_tile, false)
    }
}
