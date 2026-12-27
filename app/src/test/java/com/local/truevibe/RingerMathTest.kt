package com.local.truevibe

import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingerMathTest {

    @Test
    fun silentDisplayDistinguishesDndFromTrueSilentAndUnknown() {
        assertEquals(RingerMath.SilentDisplay.SILENT,
            RingerMath.silentDisplay(NotificationManager.INTERRUPTION_FILTER_ALL))
        for (filter in listOf(
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            NotificationManager.INTERRUPTION_FILTER_ALARMS,
            NotificationManager.INTERRUPTION_FILTER_NONE
        )) {
            assertEquals(RingerMath.SilentDisplay.DND, RingerMath.silentDisplay(filter))
        }
        assertEquals(RingerMath.SilentDisplay.UNKNOWN,
            RingerMath.silentDisplay(NotificationManager.INTERRUPTION_FILTER_UNKNOWN))
    }

    @Test
    fun normalTogglesToVibrate() {
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(RingerMath.MODE_NORMAL))
    }

    @Test
    fun vibrateTogglesToNormal() {
        assertEquals(RingerMath.MODE_NORMAL, RingerMath.nextMode(RingerMath.MODE_VIBRATE))
    }

    @Test
    fun silentTargetsVibrateWhenTwoWay() {
        assertEquals(
            RingerMath.MODE_VIBRATE,
            RingerMath.nextMode(RingerMath.MODE_SILENT, includeSilent = false)
        )
    }

    @Test
    fun threeWayCycleRotatesRingVibrateSilentRing() {
        assertEquals(
            RingerMath.MODE_VIBRATE,
            RingerMath.nextMode(RingerMath.MODE_NORMAL, includeSilent = true)
        )
        assertEquals(
            RingerMath.MODE_SILENT,
            RingerMath.nextMode(RingerMath.MODE_VIBRATE, includeSilent = true)
        )
        assertEquals(
            RingerMath.MODE_NORMAL,
            RingerMath.nextMode(RingerMath.MODE_SILENT, includeSilent = true)
        )
    }

    @Test
    fun unknownModeDefaultsToVibrate() {
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(-1, includeSilent = false))
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(99, includeSilent = true))
    }

    @Test
    fun modeHelpersMatchConstants() {
        assertTrue(RingerMath.isVibrate(RingerMath.MODE_VIBRATE))
        assertFalse(RingerMath.isVibrate(RingerMath.MODE_NORMAL))
        assertFalse(RingerMath.isVibrate(RingerMath.MODE_SILENT))

        assertTrue(RingerMath.isSilent(RingerMath.MODE_SILENT))
        assertFalse(RingerMath.isSilent(RingerMath.MODE_VIBRATE))
        assertFalse(RingerMath.isSilent(RingerMath.MODE_NORMAL))

        assertTrue(RingerMath.isMutedMode(RingerMath.MODE_VIBRATE))
        assertTrue(RingerMath.isMutedMode(RingerMath.MODE_SILENT))
        assertFalse(RingerMath.isMutedMode(RingerMath.MODE_NORMAL))
    }

    @Test
    fun volumeToSaveOnlySavesPositiveValues() {
        assertEquals(null, RingerMath.volumeToSaveBeforeMute(0))
        assertEquals(null, RingerMath.volumeToSaveBeforeMute(-1))
        assertEquals(12, RingerMath.volumeToSaveBeforeMute(12))
    }

    @Test
    fun volumeToRestoreRespectsSavedAndManualAdjustments() {
        // Normal restore when still muted at 0
        assertEquals(12, RingerMath.volumeToRestore(currentVolume = 0, savedVolume = 12, maxVolume = 25))
        // Clamp if saved exceeds max
        assertEquals(25, RingerMath.volumeToRestore(currentVolume = 0, savedVolume = 30, maxVolume = 25))
        // Do not overwrite if user manually raised volume
        assertEquals(null, RingerMath.volumeToRestore(currentVolume = 8, savedVolume = 12, maxVolume = 25))
        // Do not restore if nothing was saved
        assertEquals(null, RingerMath.volumeToRestore(currentVolume = 0, savedVolume = -1, maxVolume = 25))
        assertEquals(null, RingerMath.volumeToRestore(currentVolume = 0, savedVolume = 0, maxVolume = 25))
    }

    @Test
    fun shouldApplyModeSkipsRedundantWritesExceptSilentWithoutDnd() {
        assertFalse(RingerMath.shouldApplyMode(RingerMath.MODE_NORMAL, RingerMath.MODE_NORMAL, NotificationManager.INTERRUPTION_FILTER_ALL))
        assertFalse(RingerMath.shouldApplyMode(RingerMath.MODE_VIBRATE, RingerMath.MODE_VIBRATE, NotificationManager.INTERRUPTION_FILTER_ALL))
        assertFalse(RingerMath.shouldApplyMode(RingerMath.MODE_SILENT, RingerMath.MODE_SILENT, NotificationManager.INTERRUPTION_FILTER_PRIORITY))
        assertTrue(RingerMath.shouldApplyMode(RingerMath.MODE_SILENT, RingerMath.MODE_SILENT, NotificationManager.INTERRUPTION_FILTER_ALL))
        assertTrue(RingerMath.shouldApplyMode(RingerMath.MODE_VIBRATE, RingerMath.MODE_SILENT, NotificationManager.INTERRUPTION_FILTER_ALL))
        assertTrue(RingerMath.shouldApplyMode(RingerMath.MODE_NORMAL, RingerMath.MODE_VIBRATE, NotificationManager.INTERRUPTION_FILTER_ALL))
    }

    @Test
    fun shouldMaskSilentAsDndOnlyWithinSettleWindowForFilterAll() {
        assertTrue(RingerMath.shouldMaskSilentAsDnd(NotificationManager.INTERRUPTION_FILTER_ALL, 0L, 1_000L))
        assertTrue(RingerMath.shouldMaskSilentAsDnd(NotificationManager.INTERRUPTION_FILTER_ALL, 999L, 1_000L))
        assertFalse(RingerMath.shouldMaskSilentAsDnd(NotificationManager.INTERRUPTION_FILTER_ALL, 1_000L, 1_000L))
        assertFalse(RingerMath.shouldMaskSilentAsDnd(NotificationManager.INTERRUPTION_FILTER_ALL, -1L, 1_000L))
        assertFalse(RingerMath.shouldMaskSilentAsDnd(NotificationManager.INTERRUPTION_FILTER_PRIORITY, 100L, 1_000L))
    }
}
