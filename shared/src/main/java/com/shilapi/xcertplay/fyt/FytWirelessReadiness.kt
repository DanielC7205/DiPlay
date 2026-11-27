package com.shilapi.xcertplay.fyt

import com.shilapi.xcertplay.network.WirelessStartupException
import com.shilapi.xcertplay.network.WirelessStartupFailure
import java.io.IOException

/** Wireless start-up failures that come from an FYT Bluetooth bridge; they stop the attempt instead of retrying. */
object FytWirelessReadiness {
    fun failure(message: String, cause: Throwable? = null): IOException =
        WirelessStartupException(WirelessStartupFailure.BLUETOOTH_UNUSABLE, message).apply {
            if (cause != null) initCause(cause)
        }
}
