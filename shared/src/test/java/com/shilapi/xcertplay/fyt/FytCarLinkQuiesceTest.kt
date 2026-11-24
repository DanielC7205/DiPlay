package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FytCarLinkQuiesceTest {
    @Test fun modApkPackageIsPrimaryTarget() {
        assertEquals("com.syu.carlink", FytCarLinkQuiesce.PRIMARY_CARLINK_PACKAGE)
        assertTrue(FytCarLinkQuiesce.defaultTargets.contains(FytCarLinkQuiesce.PRIMARY_CARLINK_PACKAGE))
    }
}