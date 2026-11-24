package com.shilapi.xcertplay

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saved iPhones for wireless CarPlay. Connection only starts when the user taps Connect;
 * [DiPlayPreferences.autoConnect] is separate and off by default.
 */
data class PhoneProfile(
    val address: String,
    val name: String,
    val lastUsedAt: Long = 0L,
)

object PhoneProfileStore {
    private const val PREFS = "diplay_phone_profiles"
    private const val KEY_PROFILES = "profiles_json"
    private const val KEY_PREFERRED = "preferred_address"
    private const val KEY_STRICT = "strict_preferred_only"

    fun migrateLegacyIfNeeded(context: Context) {
        val legacy = context.getSharedPreferences("diplay", Context.MODE_PRIVATE)
        val address = legacy.getString("phone_address", null)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return
        if (readProfiles(context).any { it.address.equals(address, ignoreCase = true) }) {
            return
        }
        val name = legacy.getString("phone_name", null) ?: "iPhone"
        val now = System.currentTimeMillis()
        persist(context, readProfiles(context) + PhoneProfile(address, name, now))
        if (preferredAddress(context) == null) {
            prefs(context).edit().putString(KEY_PREFERRED, address).apply()
            saveStrictPreferredOnly(context, true)
            syncLegacyPhone(context, address, name)
        }
    }

    fun list(context: Context): List<PhoneProfile> {
        migrateLegacyIfNeeded(context)
        return readProfiles(context)
    }

    private fun readProfiles(context: Context): List<PhoneProfile> {
        val raw = prefs(context).getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val mac = o.optString("address", "").trim()
                    if (mac.isEmpty()) continue
                    add(
                        PhoneProfile(
                            address = mac,
                            name = o.optString("name", "iPhone"),
                            lastUsedAt = o.optLong("lastUsedAt", 0L),
                        ),
                    )
                }
            }.sortedByDescending { it.lastUsedAt }
        }.getOrDefault(emptyList())
    }

    fun preferredAddress(context: Context): String? =
        prefs(context).getString(KEY_PREFERRED, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun preferredProfile(context: Context): PhoneProfile? {
        val mac = preferredAddress(context) ?: return null
        return list(context).firstOrNull { it.address.equals(mac, ignoreCase = true) }
            ?: PhoneProfile(mac, "iPhone")
    }

    fun strictPreferredOnly(context: Context): Boolean {
        if (preferredAddress(context) == null) return false
        return prefs(context).getBoolean(KEY_STRICT, true)
    }

    fun saveStrictPreferredOnly(context: Context, strict: Boolean) {
        prefs(context).edit().putBoolean(KEY_STRICT, strict).apply()
    }

    fun setPreferred(context: Context, address: String) {
        val mac = address.trim()
        prefs(context).edit().putString(KEY_PREFERRED, mac).apply()
        saveStrictPreferredOnly(context, true)
        val profile = list(context).firstOrNull { it.address.equals(mac, ignoreCase = true) }
        syncLegacyPhone(context, mac, profile?.name ?: "iPhone")
    }

    fun addOrUpdate(context: Context, address: String, name: String) {
        val mac = address.trim()
        if (mac.isEmpty()) return
        val now = System.currentTimeMillis()
        val existing = list(context).filterNot { it.address.equals(mac, ignoreCase = true) }
        val updated = existing + PhoneProfile(mac, name.ifBlank { "iPhone" }, now)
        persist(context, updated)
        if (preferredAddress(context) == null) {
            setPreferred(context, mac)
        }
    }

    fun markUsed(context: Context, address: String) {
        val mac = address.trim()
        val profiles = list(context).map {
            if (it.address.equals(mac, ignoreCase = true)) {
                it.copy(lastUsedAt = System.currentTimeMillis())
            } else {
                it
            }
        }
        persist(context, profiles)
    }

    fun wirelessTargetAddress(context: Context): String? {
        migrateLegacyIfNeeded(context)
        val legacy = context.getSharedPreferences("diplay", Context.MODE_PRIVATE)
            .getString("phone_address", null)?.trim()?.takeIf { it.isNotEmpty() }
        return preferredAddress(context) ?: legacy
    }

    fun allowsWirelessTo(context: Context, deviceAddress: String): Boolean {
        if (!strictPreferredOnly(context)) return true
        val preferred = preferredAddress(context) ?: return true
        return preferred.equals(deviceAddress.trim(), ignoreCase = true)
    }

    private fun persist(context: Context, profiles: List<PhoneProfile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(
                JSONObject()
                    .put("address", p.address)
                    .put("name", p.name)
                    .put("lastUsedAt", p.lastUsedAt),
            )
        }
        prefs(context).edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun syncLegacyPhone(context: Context, address: String, name: String) {
        context.getSharedPreferences("diplay", Context.MODE_PRIVATE).edit()
            .putString("phone_address", address)
            .putString("phone_name", name)
            .apply()
    }
}
