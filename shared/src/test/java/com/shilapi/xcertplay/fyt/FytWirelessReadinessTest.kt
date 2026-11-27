package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.network.WirelessStartupException
import com.shilapi.xcertplay.network.WirelessStartupFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FytWirelessReadinessTest {
    @Test fun theFailureIsNotRetried() {
        val failure = FytWirelessReadiness.failure("x") as WirelessStartupException
        assertEquals(WirelessStartupFailure.BLUETOOTH_UNUSABLE, failure.reason)
        assertFalse(failure.reason.retryable)
    }
}
