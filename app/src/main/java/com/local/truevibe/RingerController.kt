package com.local.truevibe

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Single entry point for reading and changing the ringer, shared by the tile,
 * the settings screen and [RingerToggleService].
 */
object RingerController {

    private const val NONE = -1

    private val Context.audio get() = getSystemService(AudioManager::class.java)
    private val Context.notifications get() = getSystemService(NotificationManager::class.java)

    // System calls (especially DND changes) can take 100+ ms, so they run off the main thread,
    // one at a time, in tap order.
    private val worker by lazy { Executors.newSingleThreadExecutor() }
    private val main = Handler(Looper.getMainLooper())

    // Last requested mode not yet applied, so rapid taps continue from what the user sees.
    private val pendingMode = AtomicInteger(NONE)

    fun currentMode(context: Context): Int =
        pendingMode.get().takeIf { it != NONE } ?: context.audio.ringerMode

    /**
     * Applies [targetMode] in the background. [onDone] runs on the main thread with
     * true if applied, false if Android ignored it, or null if blocked by Do Not Disturb.
     */
    fun request(context: Context, targetMode: Int, onDone: (Boolean?) -> Unit) {
        val app = context.applicationContext
        pendingMode.set(targetMode)
        worker.execute {
            val result = try {
                applyMode(app, targetMode)
            } catch (_: SecurityException) {
                null
            }
            pendingMode.compareAndSet(targetMode, NONE)
            main.post { onDone(result) }
        }
    }

    fun hasPolicyAccess(context: Context): Boolean =
        context.notifications.isNotificationPolicyAccessGranted

    fun canCycleSilent(context: Context): Boolean =
        VibePrefs(context).includeSilentMode && hasPolicyAccess(context)

    fun nextMode(context: Context): Int =
        RingerMath.nextMode(currentMode(context), canCycleSilent(context))

    fun silentDisplay(context: Context): RingerMath.SilentDisplay =
        RingerMath.silentDisplay(context.notifications.currentInterruptionFilter)

    /**
     * Sets [targetMode] and mutes/restores media if enabled. Returns false when Android
     * silently ignored the request (Background Audio Hardening), so nothing else changed.
     * Idempotent: re-applying the current mode never changes media volume twice.
     */
    fun applyMode(context: Context, targetMode: Int): Boolean {
        val audio = context.audio
        val previousMode = audio.ringerMode
        audio.ringerMode = targetMode
        if (audio.ringerMode != targetMode) return false

        val prefs = VibePrefs(context)
        if (!prefs.muteMediaWithVibrate) return true

        val media = AudioManager.STREAM_MUSIC
        val currentVolume = audio.getStreamVolume(media)
        if (RingerMath.isMutedMode(targetMode) && !RingerMath.isMutedMode(previousMode)) {
            RingerMath.volumeToSaveBeforeMute(currentVolume)?.let {
                prefs.savedMediaVolume = it
                audio.setStreamVolume(media, 0, 0)
            }
        } else if (targetMode == RingerMath.MODE_NORMAL && prefs.savedMediaVolume != RingerMath.NO_SAVED_VOLUME) {
            RingerMath.volumeToRestore(currentVolume, prefs.savedMediaVolume, audio.getStreamMaxVolume(media))
                ?.let { audio.setStreamVolume(media, it, 0) }
            prefs.clearSavedMediaVolume()
        }
        return true
    }
}
