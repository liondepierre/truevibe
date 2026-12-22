package com.local.truevibe

/**
 * Pure Kotlin helper for ringer-mode toggling matching Android's
 * AudioManager.RINGER_MODE_* integer constants.
 */
object RingerMath {
    const val MODE_SILENT = 0
    const val MODE_VIBRATE = 1
    const val MODE_NORMAL = 2

    /**
     * Toggles between Vibrate and Normal (Ring).
     * When currently Silent, attempts to return to Vibrate.
     */
    fun nextMode(currentMode: Int): Int {
        return when (currentMode) {
            MODE_VIBRATE -> MODE_NORMAL
            MODE_NORMAL -> MODE_VIBRATE
            MODE_SILENT -> MODE_VIBRATE
            else -> MODE_VIBRATE
        }
    }

    fun isVibrate(mode: Int): Boolean = mode == MODE_VIBRATE

    fun isSilent(mode: Int): Boolean = mode == MODE_SILENT
}
