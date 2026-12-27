package com.local.truevibe

import android.app.NotificationManager

/**
 * Pure Kotlin helper for ringer-mode toggling and optional media-volume muting/restoring.
 * Constants match Android's AudioManager.RINGER_MODE_* integers.
 */
object RingerMath {
    enum class SilentDisplay { SILENT, DND, UNKNOWN }

    const val MODE_SILENT = 0
    const val MODE_VIBRATE = 1
    const val MODE_NORMAL = 2

    const val NO_SAVED_VOLUME = -1

    /**
     * Computes the next ringer mode.
     * - When [includeSilent] is false (default): toggles Vibrate <-> Normal (Silent returns to Vibrate).
     * - When [includeSilent] is true: cycles Normal -> Vibrate -> Silent -> Normal.
     */
    fun nextMode(currentMode: Int, includeSilent: Boolean = false): Int {
        if (!includeSilent) {
            return when (currentMode) {
                MODE_VIBRATE -> MODE_NORMAL
                MODE_NORMAL -> MODE_VIBRATE
                MODE_SILENT -> MODE_VIBRATE
                else -> MODE_VIBRATE
            }
        }
        return when (currentMode) {
            MODE_NORMAL -> MODE_VIBRATE
            MODE_VIBRATE -> MODE_SILENT
            MODE_SILENT -> MODE_NORMAL
            else -> MODE_VIBRATE
        }
    }

    fun isVibrate(mode: Int): Boolean = mode == MODE_VIBRATE

    fun isSilent(mode: Int): Boolean = mode == MODE_SILENT

    fun silentDisplay(interruptionFilter: Int): SilentDisplay = when (interruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_ALL -> SilentDisplay.SILENT
        NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        NotificationManager.INTERRUPTION_FILTER_ALARMS,
        NotificationManager.INTERRUPTION_FILTER_NONE -> SilentDisplay.DND
        else -> SilentDisplay.UNKNOWN
    }

    fun isMutedMode(mode: Int): Boolean = mode == MODE_VIBRATE || mode == MODE_SILENT

    /**
     * Returns true when a system ringer write is actually needed. Skips redundant writes
     * for the same mode, except when already in [MODE_SILENT] with DND off (FILTER_ALL).
     */
    fun shouldApplyMode(previousMode: Int, targetMode: Int, currentFilter: Int): Boolean {
        if (previousMode != targetMode) return true
        return targetMode == MODE_SILENT && currentFilter == NotificationManager.INTERRUPTION_FILTER_ALL
    }

    /**
     * Returns true while an app-requested DND transition ([MODE_SILENT]) is still settling
     * so an intermediate [NotificationManager.INTERRUPTION_FILTER_ALL] reading is masked as DND.
     */
    fun shouldMaskSilentAsDnd(
        currentFilter: Int,
        elapsedSinceDndRequestMs: Long,
        settleWindowMs: Long
    ): Boolean {
        return currentFilter == NotificationManager.INTERRUPTION_FILTER_ALL &&
            elapsedSinceDndRequestMs in 0 until settleWindowMs
    }

    /**
     * Returns the media volume index to store before muting, or null if already 0.
     */
    fun volumeToSaveBeforeMute(currentVolume: Int): Int? {
        return if (currentVolume > 0) currentVolume else null
    }

    /**
     * Returns the media volume index to restore when returning to Normal (Ring),
     * or null when nothing should be changed (no saved value or user already raised volume).
     */
    fun volumeToRestore(currentVolume: Int, savedVolume: Int, maxVolume: Int): Int? {
        if (savedVolume <= 0 || currentVolume > 0 || maxVolume <= 0) return null
        return savedVolume.coerceIn(0, maxVolume)
    }
}
