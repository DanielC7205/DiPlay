package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.network.WirelessStartupException
import com.shilapi.xcertplay.network.WirelessStartupFailure
import java.io.IOException

/**
 * Whether wireless CarPlay can start on an FYT UIS8581A head unit. Without the bypass it uses Android Bluetooth,
 * as stock CarLink does (an RFCOMM client to the iPhone's iAP2 UUID); only the unfinished com.syu.ms backend
 * stops the attempt with its cause instead of retrying.
 */
object FytWirelessReadiness {
    const val AIDL_NOT_READY = "FYT head unit: the com.syu.ms Bluetooth backend is not implemented yet. " +
        "Use USB, or choose the TCP bridge backend"

    fun blocker(isFyt: Boolean, bypassEnabled: Boolean, backend: String): String? = when {
        !isFyt || !bypassEnabled -> null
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
