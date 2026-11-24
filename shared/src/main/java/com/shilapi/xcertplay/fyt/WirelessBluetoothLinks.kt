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
            FytWirelessPrefsReader.BACKEND_AIDL -> aidl
            else -> tcp
        }
        return provider.takeIf { it.isAvailable() }
    }
}