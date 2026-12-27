package com.local.truevibe

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors

/**
 * Single entry point for reading and changing the ringer, shared by the tile,
 * the settings screen and [RingerToggleService].
 *
 * All ringer writes run serialized on one background daemon thread and coalesce
 * rapid taps down to the latest requested target mode.
 */
object RingerController {

    private const val NONE = -1
    private const val DND_SETTLE_WINDOW_MS = 1_000L
    private const val FALLBACK_MAX_WAIT_MS = 1_500L

    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "truevibe-ringer").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
    }

    val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var cachedAppContext: Context? = null
    @Volatile private var cachedAudio: AudioManager? = null
    @Volatile private var cachedNotifications: NotificationManager? = null
    @Volatile private var cachedPrefs: VibePrefs? = null

    private val lock = Any()
    private var nextRequestId = 0
    private var pendingTarget = NONE
    private var pendingFallback = false
    private var fallbackStartedAtMs = 0L
    private var lastDndRequestAtMs = 0L
    private var workerRunning = false
    private var lastCallback: ((Boolean?) -> Unit)? = null

    private fun appContext(context: Context): Context =
        cachedAppContext ?: context.applicationContext.also { cachedAppContext = it }

    fun audioManager(context: Context): AudioManager =
        cachedAudio ?: appContext(context).getSystemService(AudioManager::class.java).also {
            cachedAudio = it
        }

    fun notificationManager(context: Context): NotificationManager =
        cachedNotifications ?: appContext(context).getSystemService(NotificationManager::class.java).also {
            cachedNotifications = it
        }

    fun prefs(context: Context): VibePrefs =
        cachedPrefs ?: VibePrefs(appContext(context)).also { cachedPrefs = it }

    private fun activePendingTargetLocked(nowMs: Long): Int {
        if (pendingFallback && (nowMs - fallbackStartedAtMs) >= FALLBACK_MAX_WAIT_MS) {
            pendingFallback = false
            pendingTarget = NONE
            lastCallback = null
        }
        return pendingTarget
    }

    fun currentMode(context: Context): Int {
        val pending = synchronized(lock) { activePendingTargetLocked(SystemClock.elapsedRealtime()) }
        return if (pending != NONE) pending else audioManager(context).ringerMode
    }

    /**
     * Reads the display mode and Silent/DND state with zero heap allocation.
     * An app-requested Silent enables DND, so report DND while pending, while a fallback
     * handoff is in flight, or during the brief OS filter settle window.
     */
    inline fun withDisplayState(
        context: Context,
        block: (mode: Int, silent: RingerMath.SilentDisplay?) -> Unit
    ) {
        val snapshot = readDisplayState(context)
        val mode = snapshot shr 3
        val silent = when (snapshot and 0x7) {
            SILENT_DND -> RingerMath.SilentDisplay.DND
            SILENT_TRUE -> RingerMath.SilentDisplay.SILENT
            SILENT_UNKNOWN -> RingerMath.SilentDisplay.UNKNOWN
            else -> null
        }
        block(mode, silent)
    }

    @PublishedApi
    internal const val SILENT_NONE = 0
    @PublishedApi
    internal const val SILENT_DND = 1
    @PublishedApi
    internal const val SILENT_TRUE = 2
    @PublishedApi
    internal const val SILENT_UNKNOWN = 3

    @PublishedApi
    internal fun readDisplayState(context: Context): Int {
        val now = SystemClock.elapsedRealtime()
        val pending: Int
        val lastDndAt: Long
        synchronized(lock) {
            pending = activePendingTargetLocked(now)
            lastDndAt = lastDndRequestAtMs
        }
        if (pending != NONE) {
            val silentCode = if (RingerMath.isSilent(pending)) SILENT_DND else SILENT_NONE
            return (pending shl 3) or silentCode
        }
        val mode = audioManager(context).ringerMode
        if (!RingerMath.isSilent(mode)) {
            if (lastDndAt != 0L) {
                synchronized(lock) {
                    if (pendingTarget == NONE && lastDndRequestAtMs == lastDndAt) {
                        lastDndRequestAtMs = 0L
                    }
                }
            }
            return (mode shl 3) or SILENT_NONE
        }
        val filter = notificationManager(context).currentInterruptionFilter
        val elapsedSinceDnd = if (lastDndAt != 0L) now - lastDndAt else -1L
        val silentCode = if (RingerMath.shouldMaskSilentAsDnd(filter, elapsedSinceDnd, DND_SETTLE_WINDOW_MS)) {
            SILENT_DND
        } else {
            if (lastDndAt != 0L) {
                synchronized(lock) {
                    if (pendingTarget == NONE && lastDndRequestAtMs == lastDndAt) {
                        lastDndRequestAtMs = 0L
                    }
                }
            }
            when (RingerMath.silentDisplay(filter)) {
                RingerMath.SilentDisplay.DND -> SILENT_DND
                RingerMath.SilentDisplay.SILENT -> SILENT_TRUE
                RingerMath.SilentDisplay.UNKNOWN -> SILENT_UNKNOWN
            }
        }
        return (mode shl 3) or silentCode
    }

    /**
     * Requests [targetMode] asynchronously. Rapid calls coalesce so only the latest target
     * is applied to Android system services. [onDone] runs on the main thread for the latest
     * request with true if applied, false if Android ignored it (Background Audio Hardening),
     * or null if blocked by Do Not Disturb / SecurityException.
     */
    fun request(context: Context, targetMode: Int, onDone: (Boolean?) -> Unit) {
        val app = appContext(context)
        val shouldStart: Boolean
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            ++nextRequestId
            pendingTarget = targetMode
            pendingFallback = false
            lastCallback = onDone
            lastDndRequestAtMs = if (RingerMath.isSilent(targetMode)) now else 0L
            shouldStart = !workerRunning
            if (shouldStart) workerRunning = true
        }
        if (shouldStart) {
            worker.execute { drainLoop(app, isFallback = false) }
        }
    }

    /**
     * Runs queued ringer updates from inside a foreground [RingerToggleService] on the
     * shared [worker] thread, ensuring strict serialization and zero main-thread stalls.
     * Calls [onFinished] on the worker thread once drained (safe for stopForeground/stopSelf).
     */
    fun executeFallback(service: Service, fallbackTarget: Int, onFinished: () -> Unit) {
        val app = appContext(service)
        val shouldStart: Boolean
        synchronized(lock) {
            if (pendingTarget == NONE && fallbackTarget in RingerMath.MODE_SILENT..RingerMath.MODE_NORMAL) {
                pendingTarget = fallbackTarget
            }
            if (RingerMath.isSilent(pendingTarget)) {
                lastDndRequestAtMs = SystemClock.elapsedRealtime()
            }
            pendingFallback = false
            shouldStart = !workerRunning
            if (shouldStart) workerRunning = true
        }
        if (shouldStart) {
            worker.execute {
                try {
                    drainLoop(app, isFallback = true)
                } finally {
                    onFinished()
                }
            }
        } else {
            // An already-running worker drain will apply the latest pendingTarget under this
            // process's foreground elevation; finish once the worker becomes idle.
            worker.execute { onFinished() }
        }
    }

    /** Clears pending fallback state if Android refused to start [RingerToggleService]. */
    fun cancelFallback() {
        synchronized(lock) {
            if (pendingFallback) {
                pendingFallback = false
                pendingTarget = NONE
                lastCallback = null
            }
        }
    }

    private fun drainLoop(app: Context, isFallback: Boolean) {
        while (true) {
            val target: Int
            val seq: Int
            synchronized(lock) {
                target = pendingTarget
                seq = nextRequestId
                if (target == NONE) {
                    workerRunning = false
                    return
                }
            }
            val result = try {
                applyMode(app, target)
            } catch (_: SecurityException) {
                null
            }

            val now = SystemClock.elapsedRealtime()
            val callbackToInvoke: ((Boolean?) -> Unit)?
            val exitNow: Boolean
            synchronized(lock) {
                if (nextRequestId != seq) {
                    // A newer tap arrived while this Binder call was in flight; loop and apply
                    // only the latest target (skipping superseded callbacks).
                    callbackToInvoke = null
                    exitNow = false
                } else {
                    callbackToInvoke = lastCallback
                    lastCallback = null
                    if (result == false && !isFallback) {
                        // Keep pendingTarget locked across the RingerToggleService handoff
                        // so no intermediate broadcast can clear or flash the tile.
                        pendingFallback = true
                        fallbackStartedAtMs = now
                    } else {
                        pendingTarget = NONE
                        pendingFallback = false
                        if (RingerMath.isSilent(target) && result == true) {
                            lastDndRequestAtMs = now
                        }
                    }
                    workerRunning = false
                    exitNow = true
                }
            }
            if (callbackToInvoke != null && (!isFallback || result == null)) {
                mainHandler.post { callbackToInvoke(result) }
            }
            if (exitNow) return
        }
    }

    fun hasPolicyAccess(context: Context): Boolean =
        notificationManager(context).isNotificationPolicyAccessGranted

    fun canCycleSilent(context: Context): Boolean =
        prefs(context).includeSilentMode && hasPolicyAccess(context)

    fun nextMode(context: Context, includeSilent: Boolean = canCycleSilent(context)): Int =
        RingerMath.nextMode(currentMode(context), includeSilent)

    /**
     * Sets [targetMode] and mutes/restores media if enabled. Returns false when Android
     * silently ignored the request (Background Audio Hardening), so nothing else changed.
     * Idempotent: skips redundant system writes and never changes media volume twice.
     */
    fun applyMode(context: Context, targetMode: Int): Boolean {
        val audio = audioManager(context)
        val notifications = notificationManager(context)
        val previousMode = audio.ringerMode
        val preFilter = if (previousMode == RingerMath.MODE_SILENT || targetMode == RingerMath.MODE_SILENT) {
            notifications.currentInterruptionFilter
        } else {
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }
        if (RingerMath.shouldApplyMode(previousMode, targetMode, preFilter)) {
            audio.ringerMode = targetMode
            if (audio.ringerMode != targetMode) return false
        }

        val prefs = prefs(context)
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
