package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class FytPlatformTest {
    @Test
    fun uis8581DetectionOnSprdBoard() {
        org.robolectric.shadows.ShadowBuild.setBoard("uis8581a2h10")
        org.robolectric.shadows.ShadowBuild.setHardware("uis8581a")
        assertTrue(FytPlatform.isFytUis8581a())
    }

    @Test
    fun genericDeviceIsNotFyt() {
        org.robolectric.shadows.ShadowBuild.setBoard("generic")
        org.robolectric.shadows.ShadowBuild.setHardware("ranchu")
        assertFalse(FytPlatform.isFytUis8581a())
    }
}