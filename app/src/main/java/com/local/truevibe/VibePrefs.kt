package com.local.truevibe

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Device-protected settings (readable before first unlock, so the tile works after reboot).
 * The underlying SharedPreferences is resolved once per process.
 */
class VibePrefs(context: Context) {

    private val prefs: SharedPreferences = resolve(context)

    var muteMediaWithVibrate: Boolean
        get() = prefs.getBoolean(KEY_MUTE_MEDIA_WITH_VIBRATE, false)
        set(value) = prefs.edit { putBoolean(KEY_MUTE_MEDIA_WITH_VIBRATE, value) }

    var includeSilentMode: Boolean
        get() = prefs.getBoolean(KEY_INCLUDE_SILENT_MODE, false)
        set(value) = prefs.edit { putBoolean(KEY_INCLUDE_SILENT_MODE, value) }

    var savedMediaVolume: Int
        get() = prefs.getInt(KEY_SAVED_MEDIA_VOLUME, RingerMath.NO_SAVED_VOLUME)
        set(value) = prefs.edit { putInt(KEY_SAVED_MEDIA_VOLUME, value) }

    fun clearSavedMediaVolume() {
        savedMediaVolume = RingerMath.NO_SAVED_VOLUME
    }

    companion object {
        private const val PREFS_NAME = "truevibe_prefs"
        private const val KEY_MUTE_MEDIA_WITH_VIBRATE = "mute_media_with_vibrate"
        private const val KEY_INCLUDE_SILENT_MODE = "include_silent_mode"
        private const val KEY_SAVED_MEDIA_VOLUME = "saved_media_volume"

        @Volatile
        private var cached: SharedPreferences? = null

        private fun resolve(context: Context): SharedPreferences = cached ?: synchronized(this) {
            cached ?: context.applicationContext.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .also { cached = it }
        }
    }
}
