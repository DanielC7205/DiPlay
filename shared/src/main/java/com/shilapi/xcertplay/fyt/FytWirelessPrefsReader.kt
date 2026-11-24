package com.shilapi.xcertplay.fyt

import android.content.Context
import java.util.UUID

/** Shared-module read-only view of FYT wireless prefs (written from common). */
object FytWirelessPrefsReader {
    private const val PREFS = "diplay_fyt_wireless"
    private const val KEY_BYPASS = "fyt_bt_bypass"
    private const val KEY_BACKEND = "fyt_bt_backend"
    private const val KEY_HEAD_UNIT_MAC = "fyt_head_unit_bt_mac"
    private const val KEY_PHONE_MAC = "fyt_phone_bt_mac"
    private const val KEY_PHONE_NAME = "fyt_phone_bt_name"
    private const val KEY_TCP_HOST = "fyt_tcp_host"
    private const val KEY_TCP_PORT = "fyt_tcp_port"

    const val BACKEND_TCP = "tcp"
    const val BACKEND_AIDL = "aidl"

    fun bypassEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BYPASS, false)

    fun backend(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BACKEND, BACKEND_TCP)
            ?: BACKEND_TCP

    fun headUnitMac(context: Context): String? =
        macOrNull(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HEAD_UNIT_MAC, null))

    fun phoneMac(context: Context): String? =
        macOrNull(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PHONE_MAC, null))

    fun phoneName(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PHONE_NAME, null)?.trim()?.ifEmpty { null }

    fun tcpHost(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TCP_HOST, DEFAULT_TCP_HOST)
            ?: DEFAULT_TCP_HOST

    fun tcpPort(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_TCP_PORT, DEFAULT_TCP_PORT)

    fun iap2ServiceUuid(): UUID = UUID.fromString(IAP2_IPHONE_UUID)

    const val DEFAULT_TCP_HOST = "127.0.0.1"
    const val DEFAULT_TCP_PORT = 15_555
    private const val IAP2_IPHONE_UUID = "00000000-deca-fade-deca-deafdecacafe"
    private val MAC = Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")

    private fun macOrNull(raw: String?): String? =
        raw?.trim()?.takeIf { MAC.matches(it) }
}