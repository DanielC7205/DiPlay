package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FytWakeCooldownTest {
    @Test fun theSecondOffDoesNotCloseAgain() {
        val gate = FytWakeGate()
        assertTrue(gate.noteOff())
        assertFalse(gate.noteOff())
    }

    @Test fun eachOnReplacesTheWakeTimeAndArmsTheNextOff() {
        val gate = FytWakeGate()
        gate.noteOff()
        gate.noteOn(1_000)
        assertTrue(gate.noteOff())
        gate.noteOn(5_000)
        assertEquals(3_500L, gate.remaining(5_000, FytWakeCooldown.DEFAULT_MILLIS))
        assertEquals(0L, gate.remaining(8_500, FytWakeCooldown.DEFAULT_MILLIS))
    }

    @Test fun bothBroadcastNamesCount() {
        assertTrue(FytWakeCooldown.isOff("com.fyt.boot.ACCOFF"))
        assertTrue(FytWakeCooldown.isOff("com.glsx.boot.ACCOFF"))
        assertTrue(FytWakeCooldown.isOn("com.fyt.boot.ACCON"))
        assertTrue(FytWakeCooldown.isOn("com.glsx.boot.ACCON"))
        assertFalse(FytWakeCooldown.isOff("android.intent.action.SCREEN_OFF"))
        assertFalse(FytWakeCooldown.isOn(null))
    }
}
