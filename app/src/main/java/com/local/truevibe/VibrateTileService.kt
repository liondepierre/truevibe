package com.local.truevibe

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/**
 * Zero-battery Quick Settings tile that toggles Vibrate <-> Ring by default, or cycles
 * Ring -> Vibrate -> Silent -> Ring with matching icons when "Include Silent mode" is enabled.
 *
 * Delegates the setRingerMode() call to the ephemeral [RingerToggleService] so Android 17's
 * Background Audio Hardening allows the change while keeping the shade open.
 */
class VibrateTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile(currentMode())
    }

    override fun onTileAdded() {
        super.onTileAdded()
        syncTile(currentMode())
    }

    override fun onClick() {
        super.onClick()
        val mode = currentMode()
        val nextMode = RingerMath.nextMode(
            currentMode = mode,
            includeSilent = RingerController.canCycleSilent(this)
        )

        // Optimistically update the tile right away so feedback feels instant.
        syncTile(nextMode)

        val intent = Intent(this, RingerToggleService::class.java).apply {
            putExtra(RingerToggleService.EXTRA_TARGET_MODE, nextMode)
        }
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (_: Throwable) {
            // Re-sync actual system state if service launch was refused.
            syncTile(currentMode())
        }
    }

    private fun currentMode(): Int {
        val audioManager = getSystemService(AudioManager::class.java) ?: return RingerMath.MODE_NORMAL
        return audioManager.ringerMode
    }

    private fun syncTile(mode: Int) {
        val tile = qsTile ?: return
        val threeWayMode = RingerController.canCycleSilent(this)

        if (threeWayMode) {
            when {
                RingerMath.isVibrate(mode) -> {
                    tile.label = getString(R.string.tile_label_vibrate)
                    tile.subtitle = getString(R.string.tile_subtitle_vibrate)
                    tile.icon = Icon.createWithResource(this, R.drawable.ic_vibrate_tile)
                    tile.state = Tile.STATE_ACTIVE
                }
                RingerMath.isSilent(mode) -> {
                    tile.label = getString(R.string.tile_label_silent)
                    tile.subtitle = getString(R.string.tile_subtitle_silent_active)
                    tile.icon = Icon.createWithResource(this, R.drawable.ic_silent_tile)
                    tile.state = Tile.STATE_ACTIVE
                }
                else -> {
                    tile.label = getString(R.string.tile_label_ring)
                    tile.subtitle = getString(R.string.tile_subtitle_normal)
                    tile.icon = Icon.createWithResource(this, R.drawable.ic_ring_tile)
                    tile.state = Tile.STATE_INACTIVE
                }
            }
        } else {
            tile.label = getString(R.string.tile_label)
            tile.icon = Icon.createWithResource(this, R.drawable.ic_vibrate_tile)
            when {
                RingerMath.isVibrate(mode) -> {
                    tile.state = Tile.STATE_ACTIVE
                    tile.subtitle = getString(R.string.tile_subtitle_vibrate)
                }
                RingerMath.isSilent(mode) -> {
                    tile.state = Tile.STATE_INACTIVE
                    tile.subtitle = getString(R.string.tile_subtitle_silent)
                }
                else -> {
                    tile.state = Tile.STATE_INACTIVE
                    tile.subtitle = getString(R.string.tile_subtitle_ring)
                }
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestUpdate(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, VibrateTileService::class.java)
                )
            } catch (_: Throwable) {
                // Safe no-op during early boot or if tile is not yet added.
            }
        }
    }
}
