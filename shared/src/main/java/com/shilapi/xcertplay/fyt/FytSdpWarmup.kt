package com.shilapi.xcertplay.fyt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.ParcelUuid
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * FYT's Bluetooth stack has no RFCOMM channel for the iPhone until SDP has found its iAP2 record,
 * so connect() fails in ~20 ms. Stock CarLink only connects once getUuids() lists iAP2 (in either
 * byte order); this runs the SDP query first and waits for that record.
 */
object FytSdpWarmup {
    private const val TIMEOUT_MILLIS = 8_000L
    private val IAP2 = ParcelUuid.fromString("00000000-deca-fade-deca-deafdecacafe")
    private val IAP2_SWAPPED = ParcelUuid.fromString("fecacade-afde-cade-defa-cade00000000")

    fun hasIap2(uuids: Array<out ParcelUuid>?): Boolean =
        uuids != null && uuids.any { it == IAP2 || it == IAP2_SWAPPED }

    @SuppressLint("MissingPermission")
    fun await(context: Context, device: BluetoothDevice, log: (String) -> Unit) {
        if (!FytPlatform.isFytUis8581a()) return
        if (hasIap2(runCatching { device.uuids }.getOrNull())) {
            log("FYT SDP iAP2 already cached")
            return
        }
        val found = CountDownLatch(1)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val target = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                if (target?.address != device.address) return
                val uuids = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
                    ?.filterIsInstance<ParcelUuid>()?.toTypedArray()
                if (hasIap2(uuids) || hasIap2(runCatching { device.uuids }.getOrNull())) found.countDown()
            }
        }
        val app = context.applicationContext
        app.registerReceiver(receiver, IntentFilter(BluetoothDevice.ACTION_UUID))
        val started = System.nanoTime()
        try {
            val requested = runCatching { device.fetchUuidsWithSdp() }.getOrDefault(false)
            val ok = found.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            val elapsed = (System.nanoTime() - started) / 1_000_000
            log("FYT SDP requested=$requested iap2=$ok elapsedMs=$elapsed")
        } finally {
            runCatching { app.unregisterReceiver(receiver) }
        }
    }
}
