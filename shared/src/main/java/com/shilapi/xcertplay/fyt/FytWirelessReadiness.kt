package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.network.WirelessStartupException
import com.shilapi.xcertplay.network.WirelessStartupFailure
import java.io.IOException

/**
 * Whether wireless CarPlay can start on an FYT UIS8581A head unit. Its Android Bluetooth cannot open the iPhone's
 * iAP2 link (the radio belongs to com.syu.ms), so without a working bypass every attempt fails the same way; the
 * attempt stops with its cause instead of retrying.
 */
object FytWirelessReadiness {
    const val BYPASS_OFF = "FYT head unit: Android Bluetooth cannot reach the iPhone here. " +
        "Use USB, or turn on the FYT Bluetooth bypass with a running TCP bridge"
    const val AIDL_NOT_READY = "FYT head unit: the com.syu.ms Bluetooth backend is not implemented yet. " +
        "Use USB, or choose the TCP bridge backend"

    fun blocker(isFyt: Boolean, bypassEnabled: Boolean, backend: String): String? = when {
        !isFyt -> null
        !bypassEnabled -> BYPASS_OFF
        backend == FytWirelessPrefsReader.BACKEND_AIDL -> AIDL_NOT_READY
        else -> null
    }

    fun check(context: Context) {
        blocker(
            isFyt = FytPlatform.isFytUis8581a(),
            bypassEnabled = FytWirelessPrefsReader.bypassEnabled(context),
            backend = FytWirelessPrefsReader.backend(context),
        )?.let { throw failure(it) }
    }

    fun failure(message: String, cause: Throwable? = null): IOException =
        WirelessStartupException(WirelessStartupFailure.BLUETOOTH_UNUSABLE, message).apply {
            if (cause != null) initCause(cause)
        }
}
