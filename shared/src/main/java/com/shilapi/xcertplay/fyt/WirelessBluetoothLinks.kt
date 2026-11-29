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
        if (!FytPlatform.isFytUis8581a()) return null
        val host = FytWirelessPrefsReader.tcpHost(context)
        // The com.syu.ms backend is unfinished, so a loopback endpoint starts the root helper either way.
        if (FytRootBluetoothBridgeLauncher.isLoopback(host)) {
            FytRootBluetoothBridgeLauncher.ensure(context, FytWirelessPrefsReader.tcpPort(context))
        }
        tcp.attach(context)
        return tcp.takeIf { it.isAvailable() }
    }
}