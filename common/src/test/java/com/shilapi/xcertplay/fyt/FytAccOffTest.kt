package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FytAccOffTest {
    @Test fun bothFytSleepBroadcastsCount() {
        assertTrue(FytAccOff.handles("com.fyt.boot.ACCOFF"))
        assertTrue(FytAccOff.handles("com.glsx.boot.ACCOFF"))
    }

    @Test fun otherBroadcastsDoNot() {
        assertFalse(FytAccOff.handles("com.fyt.boot.ACCON"))
        assertFalse(FytAccOff.handles(null))
    }
}
