package com.local.truevibe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder

/**
 * Ephemeral foreground service invoked exclusively when the user taps the Quick Settings tile.
 *
 * Android 17's Background Audio Hardening silently ignores AudioManager.setRingerMode() from
 * a TileService unless the app holds either a visible Activity or an active non-short
 * foreground service. This service enters foreground for a few milliseconds solely to apply
 * the ringer-mode change in place (without collapsing the Quick Settings shade or flashing
 * an Activity), then immediately calls stopForeground() and stopSelf().
 */
class RingerToggleService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vibrate_tile)
            .setContentTitle(getString(R.string.tile_label))
            .setOngoing(false)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val audioManager = getSystemService(AudioManager::class.java)
            if (audioManager != null) {
                val targetMode = intent?.getIntExtra(EXTRA_TARGET_MODE, -1) ?: -1
                val nextMode = if (targetMode in RingerMath.MODE_SILENT..RingerMath.MODE_NORMAL) {
                    targetMode
                } else {
                    RingerMath.nextMode(
                        currentMode = audioManager.ringerMode,
                        includeSilent = RingerController.canCycleSilent(this)
                    )
                }
                RingerController.applyMode(this, nextMode)
            }
        } catch (_: SecurityException) {
            // Device is likely in Do Not Disturb / Silent without policy access.
        } finally {
            VibrateTileService.requestUpdate(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.tile_label),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val EXTRA_TARGET_MODE = "target_mode"
        private const val CHANNEL_ID = "ringer_toggle"
        private const val NOTIFICATION_ID = 1001
    }
}
