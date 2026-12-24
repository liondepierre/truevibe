package com.local.truevibe

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

/**
 * Applies ringer-mode changes and, when enabled by the user, mutes/restores
 * STREAM_MUSIC media volume. Must be called from an Android 17 hardening-allowed
 * context (visible Activity or ephemeral foreground service).
 */
object RingerController {

    fun hasPolicyAccess(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun canCycleSilent(context: Context): Boolean {
        return VibePrefs(context).includeSilentMode && hasPolicyAccess(context)
    }

    fun applyMode(context: Context, targetMode: Int) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        val prefs = VibePrefs(context)

        val previousMode = audioManager.ringerMode
        audioManager.ringerMode = targetMode

        if (!prefs.muteMediaWithVibrate) return

        val currentMediaVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxMediaVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

        if (RingerMath.isMutedMode(targetMode) && !RingerMath.isMutedMode(previousMode)) {
            RingerMath.volumeToSaveBeforeMute(currentMediaVolume)?.let { toSave ->
                prefs.savedMediaVolume = toSave
            }
            if (currentMediaVolume > 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            }
        } else if (targetMode == RingerMath.MODE_NORMAL) {
            val toRestore = RingerMath.volumeToRestore(
                currentVolume = currentMediaVolume,
                savedVolume = prefs.savedMediaVolume,
                maxVolume = maxMediaVolume
            )
            if (toRestore != null) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, toRestore, 0)
            }
            prefs.clearSavedMediaVolume()
        }
    }
}
