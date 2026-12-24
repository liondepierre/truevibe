package com.local.truevibe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Fallback for tile taps when Android's Background Audio Hardening ignores a direct
 * setRingerMode() from the TileService: briefly enters the foreground (which Android
 * permits from a tile click), applies the requested mode, then stops immediately.
 */
class RingerToggleService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIFICATION_ID, notification())
            val target = intent?.getIntExtra(EXTRA_TARGET_MODE, -1) ?: -1
            if (target in RingerMath.MODE_SILENT..RingerMath.MODE_NORMAL) {
                RingerController.applyMode(this, target)
            }
        } catch (_: RuntimeException) {
            // DND without policy access, or foreground start refused; the tile re-syncs itself.
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.tile_label), NotificationManager.IMPORTANCE_MIN)
            .apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
        // Idempotent; a single call is cheaper than checking whether the channel exists first.
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vibrate_tile)
            .setContentTitle(getString(R.string.tile_label))
            .build()
    }

    companion object {
        const val EXTRA_TARGET_MODE = "target_mode"
        private const val CHANNEL_ID = "ringer_toggle"
        private const val NOTIFICATION_ID = 1001
    }
}
