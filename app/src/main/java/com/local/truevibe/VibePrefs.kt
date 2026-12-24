package com.local.truevibe

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight device-protected SharedPreferences wrapper used only for the optional
 * "Also mute media volume" setting and temporarily remembering the pre-mute volume.
 */
class VibePrefs(context: Context) {

    private val prefs: SharedPreferences = resolvePrefs(context.applicationContext)

    var muteMediaWithVibrate: Boolean
        get() = prefs.getBoolean(KEY_MUTE_MEDIA_WITH_VIBRATE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_MUTE_MEDIA_WITH_VIBRATE, value).apply()
        }

    var includeSilentMode: Boolean
        get() = prefs.getBoolean(KEY_INCLUDE_SILENT_MODE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_INCLUDE_SILENT_MODE, value).apply()
        }

    var savedMediaVolume: Int
        get() = prefs.getInt(KEY_SAVED_MEDIA_VOLUME, RingerMath.NO_SAVED_VOLUME)
        set(value) {
            prefs.edit().putInt(KEY_SAVED_MEDIA_VOLUME, value).apply()
        }

    fun clearSavedMediaVolume() {
        savedMediaVolume = RingerMath.NO_SAVED_VOLUME
    }

    companion object {
        private const val PREFS_NAME = "truevibe_prefs"
        private const val KEY_MUTE_MEDIA_WITH_VIBRATE = "mute_media_with_vibrate"
        private const val KEY_INCLUDE_SILENT_MODE = "include_silent_mode"
        private const val KEY_SAVED_MEDIA_VOLUME = "saved_media_volume"

        private fun resolvePrefs(appContext: Context): SharedPreferences {
            val storageContext = try {
                appContext.createDeviceProtectedStorageContext() ?: appContext
            } catch (_: Throwable) {
                appContext
            }
            return try {
                storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            } catch (_: Throwable) {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
        }
    }
}
