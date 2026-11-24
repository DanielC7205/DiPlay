package com.shilapi.xcertplay.fyt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import java.io.IOException
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Scaffold for com.syu.ms / FinalBt UART SPP. Binding and frame relay still need firmware verification.
 */
class FytAidlWirelessBluetoothProvider : WirelessBluetoothLinkProvider {
    @Volatile private var appContext: Context? = null
    @Volatile private var bound: IBinder? = null
    private val binding = AtomicBoolean(false)

    fun attach(context: Context) {
        appContext = context.applicationContext
        tryBindMainServer()
    }

    private fun tryBindMainServer() {
        val ctx = appContext ?: return
        if (!binding.compareAndSet(false, true)) return
        val intent = Intent().setComponent(ComponentName(MAIN_SERVER_PKG, MAIN_SERVER_CLS))
        runCatching {
            ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }.onFailure {
            binding.set(false)
            Log.w(TAG, "could not bind $MAIN_SERVER_PKG: ${it.message}")
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            bound = service
            Log.i(TAG, "bound to ${name?.flattenToShortString()}")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bound = null
            binding.set(false)
        }
    }

    override fun isAvailable(): Boolean = appContext != null

    override fun localAddress(): String? {
        val ctx = appContext ?: return null
        return FytWirelessPrefsReader.headUnitMac(ctx)
    }

    override fun bondedPhones(): List<WirelessBluetoothLinkProvider.Phone> {
        val ctx = appContext ?: return emptyList()
        val mac = FytWirelessPrefsReader.phoneMac(ctx) ?: return emptyList()
        return listOf(WirelessBluetoothLinkProvider.Phone(mac, FytWirelessPrefsReader.phoneName(ctx) ?: "iPhone"))
    }

    override fun openRfcomm(phone: WirelessBluetoothLinkProvider.Phone, serviceUuid: UUID): WirelessBluetoothLinkProvider.LinkStreams {
        if (bound == null) {
            tryBindMainServer()
            val latch = CountDownLatch(1)
            Thread {
                Thread.sleep(500)
                latch.countDown()
            }.start()
            latch.await(600, TimeUnit.MILLISECONDS)
        }
        if (bound == null) {
            throw IOException(
                "FYT AIDL Bluetooth transport is not ready (com.syu.ms not bound). Use TCP bridge for testing.",
            )
        }
        // Placeholder pipes until FinalBt RFCOMM is wired; keeps the provider interface stable.
        val input = PipedInputStream()
        val output = PipedOutputStream(input)
        return WirelessBluetoothLinkProvider.LinkStreams(input, output) {
            runCatching { input.close() }
            runCatching { output.close() }
        }
    }

    private companion object {
        private const val TAG = "DiPlay-FYT-BT"
        private const val MAIN_SERVER_PKG = "com.syu.ms"
        private const val MAIN_SERVER_CLS = "com.syu.ms.MainServer"
    }
}