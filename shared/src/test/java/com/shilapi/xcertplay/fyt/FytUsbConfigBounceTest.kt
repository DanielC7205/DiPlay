package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FytUsbConfigBounceTest {
    @Test
    fun bouncesOnlyAfterFailureWhenStillInTarget() {
        assertTrue(FytUsbConfigBounce.shouldBounce(armedNow = true, activeConfiguration = 6, target = 6))
        assertFalse(FytUsbConfigBounce.shouldBounce(armedNow = false, activeConfiguration = 6, target = 6))
        assertFalse(FytUsbConfigBounce.shouldBounce(armedNow = true, activeConfiguration = 1, target = 6))
        assertFalse(FytUsbConfigBounce.shouldBounce(armedNow = true, activeConfiguration = null, target = 6))
    }
}
