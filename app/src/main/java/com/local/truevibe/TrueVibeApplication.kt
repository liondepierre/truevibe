package com.local.truevibe

import android.app.Application
import com.google.android.material.color.DynamicColors

/**
 * Applies Material 3 Dynamic Color to activities with zero background work.
 */
class TrueVibeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
