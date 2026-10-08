package com.shilapi.xcertplay

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PhoneProfileStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("diplay_phone_profiles", Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences("diplay", Context.MODE_PRIVATE).edit().clear().apply()
    }

    @Test
    fun preferredPhoneIsStrictByDefault() {
        PhoneProfileStore.addOrUpdate(context, "AA:BB:CC:DD:EE:01", "Alice")
        PhoneProfileStore.setPreferred(context, "AA:BB:CC:DD:EE:01")
        assertTrue(PhoneProfileStore.strictPreferredOnly(context))
        assertTrue(PhoneProfileStore.allowsWirelessTo(context, "AA:BB:CC:DD:EE:01"))
        assertFalse(PhoneProfileStore.allowsWirelessTo(context, "AA:BB:CC:DD:EE:02"))
    }

    @Test
    fun legacyPhoneMigratesToProfiles() {
        context.getSharedPreferences("diplay", Context.MODE_PRIVATE).edit()
            .putString("phone_address", "11:22:33:44:55:66")
            .putString("phone_name", "Legacy")
            .apply()
        PhoneProfileStore.migrateLegacyIfNeeded(context)
        assertEquals("11:22:33:44:55:66", PhoneProfileStore.wirelessTargetAddress(context))
        assertEquals("Legacy", PhoneProfileStore.preferredProfile(context)?.name)
    }
}
