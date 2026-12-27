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
 * permits from a tile click), drains the latest requested mode on [RingerController]'s
 * shared worker thread, then stops immediately.
 */
class RingerToggleService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val target = intent?.getIntExtra(EXTRA_TARGET_MODE, -1) ?: -1
        try {
            startForeground(NOTIFICATION_ID, getOrCreateNotification())
            RingerController.executeFallback(this, target) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        } catch (_: RuntimeException) {
            RingerController.cancelFallback()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun getOrCreateNotification(): Notification {
        cachedNotification?.let { return it }
        synchronized(Companion) {
            cachedNotification?.let { return it }
            if (!channelCreated) {
                val label = getString(R.string.tile_label)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    label,
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                RingerController.notificationManager(this).createNotificationChannel(channel)
                channelCreated = true
            }
            return Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_vibrate_tile)
                .setContentTitle(getString(R.string.tile_label))
                .build()
                .also { cachedNotification = it }
        }
    }

    companion object {
        const val EXTRA_TARGET_MODE = "target_mode"
        private const val CHANNEL_ID = "ringer_toggle"
        private const val NOTIFICATION_ID = 1001

        @Volatile private var channelCreated = false
        @Volatile private var cachedNotification: Notification? = null
    }
}
