package com.shilapi.xcertplay.fyt

import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * After a wired session dies mid-flight on FYT, the iPhone stays in configuration 6 with a stale
 * NCM link and ignores carplay-start-session. Bouncing through configuration 1 makes it rebuild
 * the USB network. Only the first attempt after a failure bounces, so clean reconnects stay fast.
 */
object FytUsbConfigBounce {
    private const val TAG = "FytUsbConfigBounce"
    private const val SETTLE_MILLIS = 150L
    private val armed = AtomicBoolean(false)

    fun noteFailure() {
        if (FytPlatform.isFytUis8581a()) armed.set(true)
    }

    internal fun shouldBounce(armedNow: Boolean, activeConfiguration: Int?, target: Int): Boolean =
        armedNow && activeConfiguration == target

    /** Returns the connection to use from now on (a reopen replaces it). */
    fun maybeBounce(
        connection: UsbDeviceConnection,
        device: UsbDevice,
        target: UsbConfiguration,
        activeConfiguration: Int?,
        usbManager: UsbManager,
        onDiagnostic: (String) -> Unit,
    ): UsbDeviceConnection {
        if (!FytPlatform.isFytUis8581a()) return connection
        if (!shouldBounce(armed.getAndSet(false), activeConfiguration, target.id)) return connection
        val other = (0 until device.configurationCount).map(device::getConfiguration).firstOrNull { it.id != target.id }
        val bounced = other != null && connection.setConfiguration(other)
        if (bounced) {
            Thread.sleep(SETTLE_MILLIS)
            connection.setConfiguration(target)
            runCatching { onDiagnostic("FYT USB bounce config ${other!!.id} -> ${target.id}") }
            return connection
        }
        Log.w(TAG, "setConfiguration(${other?.id}) refused; resetting the USB connection instead")
        val reset = runCatching {
            UsbDeviceConnection::class.java.getMethod("resetDevice").invoke(connection) as Boolean
        }.getOrDefault(false)
        connection.close()
        if (reset) Thread.sleep(SETTLE_MILLIS)
        val reopened = usbManager.openDevice(device)
            ?: throw com.shilapi.xcertplay.transport.IphoneUsbException.DeviceUnavailable(
                "UsbManager could not reopen the iPhone",
            )
        runCatching { onDiagnostic("FYT USB bounce reopened connection") }
        return reopened
    }
}
