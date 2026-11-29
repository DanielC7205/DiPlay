package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FytAccOffTest {
    @Test fun theReceiverNamesAreTheFytPair() {
        assertTrue(FytWakeCooldown.isOff(FytWakeCooldown.ACTION_FYT_OFF))
        assertTrue(FytWakeCooldown.isOff(FytWakeCooldown.ACTION_GLSX_OFF))
        assertTrue(FytWakeCooldown.isOn(FytWakeCooldown.ACTION_FYT_ON))
        assertTrue(FytWakeCooldown.isOn(FytWakeCooldown.ACTION_GLSX_ON))
        assertFalse(FytWakeCooldown.isOff(FytWakeCooldown.ACTION_FYT_ON))
    }
}
