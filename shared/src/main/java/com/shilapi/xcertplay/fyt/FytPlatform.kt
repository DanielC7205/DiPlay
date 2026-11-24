package com.shilapi.xcertplay.fyt

import android.os.Build

/** FYT / SYU head units where Android Bluetooth RFCOMM does not reach the UART module. */
object FytPlatform {
    fun isLikelyFytHeadUnit(): Boolean {
        val props = listOf(
            systemProperty("ro.fyt.platform"),
            systemProperty("ro.board.platform"),
            Build.BOARD,
            Build.HARDWARE,
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
            Build.DEVICE,
        ).joinToString(" ").lowercase()
        return props.contains("fyt") ||
            props.contains("uis7862") ||
            props.contains("uis8581") ||
            props.contains("syu") ||
            props.contains("sprd")
    }

    fun isFytUis8581a(): Boolean {
        if (!isLikelyFytHeadUnit()) return false
        val haystack = listOf(
            Build.BOARD,
            Build.HARDWARE,
            Build.DEVICE,
            Build.MODEL,
            systemProperty("ro.board.platform"),
        ).joinToString(" ").lowercase()
        return haystack.contains("uis8581") || haystack.contains("8581")
    }

    private fun systemProperty(key: String): String =
        runCatching {
            val c = Class.forName("android.os.SystemProperties")
            c.getMethod("get", String::class.java, String::class.java)
                .invoke(null, key, "") as String
        }.getOrDefault("")
}