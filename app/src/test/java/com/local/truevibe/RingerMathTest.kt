package com.local.truevibe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingerMathTest {

    @Test
    fun normalTogglesToVibrate() {
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(RingerMath.MODE_NORMAL))
    }

    @Test
    fun vibrateTogglesToNormal() {
        assertEquals(RingerMath.MODE_NORMAL, RingerMath.nextMode(RingerMath.MODE_VIBRATE))
    }

    @Test
    fun silentTargetsVibrate() {
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(RingerMath.MODE_SILENT))
    }

    @Test
    fun unknownModeDefaultsToVibrate() {
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(-1))
        assertEquals(RingerMath.MODE_VIBRATE, RingerMath.nextMode(99))
    }

    @Test
    fun modeHelpersMatchConstants() {
        assertTrue(RingerMath.isVibrate(RingerMath.MODE_VIBRATE))
        assertFalse(RingerMath.isVibrate(RingerMath.MODE_NORMAL))
        assertFalse(RingerMath.isVibrate(RingerMath.MODE_SILENT))

        assertTrue(RingerMath.isSilent(RingerMath.MODE_SILENT))
        assertFalse(RingerMath.isSilent(RingerMath.MODE_VIBRATE))
        assertFalse(RingerMath.isSilent(RingerMath.MODE_NORMAL))
    }
}
