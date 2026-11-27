package com.shilapi.xcertplay.fyt

import android.content.Context

object WirelessBluetoothLinks {
    private val tcp = TcpBridgeWirelessBluetoothProvider()
    private val aidl = FytAidlWirelessBluetoothProvider()

    fun warmUp(context: Context) {
        if (!FytPlatform.isFytUis8581a()) return
        tcp.attach(context)
        aidl.attach(context)
    }

    fun active(context: Context): WirelessBluetoothLinkProvider? {
        if (!FytPlatform.isFytUis8581a() || !FytWirelessPrefsReader.bypassEnabled(context)) return null
        val provider = when (FytWirelessPrefsReader.backend(context)) {
            // The com.syu.ms backend is unfinished: fall back to Android Bluetooth, as stock CarLink does.
            FytWirelessPrefsReader.BACKEND_AIDL -> return null
            else -> tcp
        }
        return provider.takeIf { it.isAvailable() }
    }
}