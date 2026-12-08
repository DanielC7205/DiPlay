package com.shilapi.xcertplay.fyt

import android.os.ParcelUuid
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FytSdpWarmupTest {
    @Test
    fun acceptsIap2InEitherByteOrder() {
        assertTrue(FytSdpWarmup.hasIap2(arrayOf(ParcelUuid.fromString("00000000-deca-fade-deca-deafdecacafe"))))
        assertTrue(FytSdpWarmup.hasIap2(arrayOf(ParcelUuid.fromString("fecacade-afde-cade-defa-cade00000000"))))
        assertFalse(FytSdpWarmup.hasIap2(arrayOf(ParcelUuid.fromString("0000110b-0000-1000-8000-00805f9b34fb"))))
        assertFalse(FytSdpWarmup.hasIap2(null))
    }
}
