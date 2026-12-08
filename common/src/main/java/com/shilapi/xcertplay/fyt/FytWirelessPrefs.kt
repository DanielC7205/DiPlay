package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.AirPlayPersistence

object FytWirelessPrefs {
    private const val PREFS = "diplay_fyt_wireless"
    private const val KEY_BYPASS = "fyt_bt_bypass"
    private const val KEY_BACKEND = "fyt_bt_backend"
    private const val KEY_HEAD_UNIT_MAC = "fyt_head_unit_bt_mac"
    private const val KEY_PHONE_MAC = "fyt_phone_bt_mac"
    private const val KEY_PHONE_NAME = "fyt_phone_bt_name"
    private const val KEY_TCP_HOST = "fyt_tcp_host"
    private const val KEY_TCP_PORT = "fyt_tcp_port"
    private const val KEY_CLUSTER_DEFAULTED = "fyt_cluster_defaults_applied"
    private const val KEY_FPS_DEFAULTED = "fyt_fps_defaults_applied"
    private const val FYT_DEFAULT_FPS = 30

    fun bypassEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BYPASS, false)

    fun saveBypass(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_BYPASS, enabled).apply()
    }

    fun backend(context: Context): String = FytWirelessPrefsReader.backend(context)

    fun saveBackend(context: Context, backend: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_BACKEND, backend).apply()
    }

    fun headUnitMac(context: Context): String? = FytWirelessPrefsReader.headUnitMac(context)

    fun saveHeadUnitMac(context: Context, mac: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_HEAD_UNIT_MAC, mac?.trim()?.ifEmpty { null })
            .apply()
    }

    fun phoneMac(context: Context): String? = FytWirelessPrefsReader.phoneMac(context)

    fun savePhone(context: Context, mac: String, name: String = "iPhone") {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PHONE_MAC, mac.trim().uppercase())
            .putString(KEY_PHONE_NAME, name.trim().ifEmpty { "iPhone" })
            .apply()
        com.shilapi.xcertplay.DiPlayPreferences.savePhone(context, mac, name)
    }

    fun tcpHost(context: Context): String = FytWirelessPrefsReader.tcpHost(context)

    fun saveTcpHost(context: Context, host: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TCP_HOST, host.trim().ifEmpty { FytWirelessPrefsReader.DEFAULT_TCP_HOST })
            .apply()
    }

    fun tcpPort(context: Context): Int = FytWirelessPrefsReader.tcpPort(context)

    fun saveTcpPort(context: Context, port: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_TCP_PORT, port.coerceIn(1, 65_535))
            .apply()
    }

    /** FYT units have no BYD cluster receiver; turn off the virtual cluster stream unless the driver opts in later. */
    fun applyPlatformDefaults(context: Context) {
        if (!FytPlatform.isFytUis8581a()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // OMX.sprd.h264.decoder runs out of buffers on 60 fps navigation; applied once so drivers can raise it.
        if (!prefs.getBoolean(KEY_FPS_DEFAULTED, false)) {
            prefs.edit().putBoolean(KEY_FPS_DEFAULTED, true).apply()
            if (AirPlayPersistence.loadFps(context) > FYT_DEFAULT_FPS) AirPlayPersistence.saveFps(context, FYT_DEFAULT_FPS)
        }
        if (prefs.getBoolean(KEY_CLUSTER_DEFAULTED, false)) return
        prefs.edit().putBoolean(KEY_CLUSTER_DEFAULTED, true).apply()
        if (!AirPlayPersistence.loadClusterMapEnabled(context)) return
        AirPlayPersistence.saveClusterMapEnabled(context, false)
    }
}