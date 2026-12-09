package com.shilapi.xcertplay.fyt

import android.content.Context
import android.os.Process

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
        // A platform signature alone does not lift the RFCOMM block; CarLink gets through as the shared
        // android.uid.systemui user. A build in that user, or the system user, opens the socket itself.
        if (Process.myUid() == Process.SYSTEM_UID || sharesSystemUiUser(context)) return null
        val host = FytWirelessPrefsReader.tcpHost(context)
        // The com.syu.ms backend is unfinished, so a loopback endpoint starts the root helper either way.
        if (FytRootBluetoothBridgeLauncher.isLoopback(host)) {
            FytRootBluetoothBridgeLauncher.ensure(context, FytWirelessPrefsReader.tcpPort(context))
        }
        tcp.attach(context)
        return tcp.takeIf { it.isAvailable() }
    }

    @Suppress("DEPRECATION")
    private fun sharesSystemUiUser(context: Context): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).sharedUserId == SYSTEMUI_SHARED_USER
        }.getOrDefault(false)

    private const val SYSTEMUI_SHARED_USER = "android.uid.systemui"
}