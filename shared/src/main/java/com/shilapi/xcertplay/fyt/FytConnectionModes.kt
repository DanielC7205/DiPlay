package com.shilapi.xcertplay.fyt

import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import com.shilapi.xcertplay.network.WifiDirectSupport

/**
 * FYT-specific connection hints without changing upstream [WifiDirectSupport] behavior.
 */
object FytConnectionModes {
    data class Snapshot(
        val manualHotspot: ModeHint,
        val wifiDirect: ModeHint,
        val existingWifi: ModeHint,
    )

    data class ModeHint(val selectable: Boolean, val note: String)

    /** On FYT, keep Wi-Fi Direct selectable when the system service exists even if upstream probes fail early. */
    fun wifiDirectSelectable(context: Context): Boolean {
        if (!FytPlatform.isFytUis8581a()) return WifiDirectSupport.available(context)
        return WifiDirectSupport.available(context) ||
            context.getSystemService(WifiP2pManager::class.java) != null
    }

    fun snapshot(context: Context): Snapshot? {
        if (!FytPlatform.isFytUis8581a()) return null
        val p2pManager = context.getSystemService(WifiP2pManager::class.java) != null
        val upstreamP2p = WifiDirectSupport.available(context)
        return Snapshot(
            manualHotspot = ModeHint(
                selectable = true,
                note = "Recommended on UIS8581A: use the car hotspot on wlan0 (your diagnostic logs show this path works).",
            ),
            wifiDirect = ModeHint(
                selectable = upstreamP2p,
                note = when {
                    upstreamP2p -> "Wi-Fi Direct may work if the firmware exposes a P2P manager; test before relying on it."
                    p2pManager -> "P2P manager exists but DiPlay still probes the driver; if connect fails, use built-in hotspot."
                    else -> "This firmware often has no Wi-Fi Direct service on UIS8581A; built-in hotspot is the reliable mode."
                },
            ),
            existingWifi = ModeHint(
                selectable = true,
                note = "Use when the head unit and iPhone share the same LAN (router or phone hotspot). Set interface if Android hides wlan/eth.",
            ),
        )
    }
}