package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.network.WirelessStartupException
import com.shilapi.xcertplay.network.WirelessStartupFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FytWirelessReadinessTest {
    @Test fun otherHeadUnitsAreNeverBlocked() {
        assertNull(FytWirelessReadiness.blocker(isFyt = false, bypassEnabled = false, backend = "aidl"))
    }

    @Test fun fytWithoutAWorkingBypassStopsWithItsCause() {
        assertEquals(FytWirelessReadiness.BYPASS_OFF,
            FytWirelessReadiness.blocker(isFyt = true, bypassEnabled = false, backend = "tcp"))
        assertEquals(FytWirelessReadiness.AIDL_NOT_READY,
            FytWirelessReadiness.blocker(isFyt = true, bypassEnabled = true, backend = FytWirelessPrefsReader.BACKEND_AIDL))
        assertNull(FytWirelessReadiness.blocker(isFyt = true, bypassEnabled = true, backend = FytWirelessPrefsReader.BACKEND_TCP))
    }

    @Test fun theFailureIsNotRetried() {
        val failure = FytWirelessReadiness.failure("x") as WirelessStartupException
        assertEquals(WirelessStartupFailure.BLUETOOTH_UNUSABLE, failure.reason)
        assertFalse(failure.reason.retryable)
    }
}
