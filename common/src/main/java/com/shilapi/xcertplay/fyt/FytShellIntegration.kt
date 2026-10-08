package com.shilapi.xcertplay.fyt

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.Log
import com.shilapi.xcertplay.AirPlayPersistence

/**
 * FYT (SYU / lejia launcher) shell hooks: PiP rectangle for embedded CarPlay above the dock.
 * Requires platform / sharedUserId signing to set [sys.lsec.pip_rect] on many units.
 */
object FytShellIntegration {
    private const val TAG = "DiPlay-FYT"
    private const val PROP_PIP_RECT = "sys.lsec.pip_rect"
    private const val PROP_RADIUS = "persist.lsec.radius"

    fun isLikelyFytHeadUnit(): Boolean {
        val props = listOf(
            systemProperty("ro.fyt.platform"),
            systemProperty("ro.board.platform"),
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
        ).joinToString(" ").lowercase()
        return props.contains("fyt") ||
            props.contains("uis7862") ||
            props.contains("uis8581") ||
            props.contains("syu")
    }

    /**
     * Apply launcher PiP inset so CarPlay video sits above the FYT bottom bar.
     * Values are device-specific; override via saved prefs when we add a UI editor.
     */
    fun applyEmbeddedCarPlayRect(context: Context, rect: Rect? = null) {
        if (!isLikelyFytHeadUnit()) return
        val metrics = context.resources.displayMetrics
        val r = rect ?: defaultRectFor(metrics.widthPixels, metrics.heightPixels)
        val value = "${r.left} ${r.top} ${r.right} ${r.bottom}"
        if (setSystemProperty(PROP_PIP_RECT, value)) {
            Log.i(TAG, "set $PROP_PIP_RECT=$value")
        } else {
            Log.w(TAG, "could not set $PROP_PIP_RECT (needs system permissions?)")
        }
        setSystemProperty(PROP_RADIUS, "12")
    }

    fun clearEmbeddedCarPlayRect() {
        if (!isLikelyFytHeadUnit()) return
        setSystemProperty(PROP_PIP_RECT, "")
    }

    /** Advertise FYT-friendly accessory strings when OEM label is unset. */
    fun defaultManufacturerIfBlank(context: Context): String? {
        if (!isLikelyFytHeadUnit()) return null
        val current = AirPlayPersistence.loadManufacturer(context).trim()
        if (current.isNotEmpty() && !current.equals("Android", ignoreCase = true)) return null
        return "FYT"
    }

    fun defaultModelIfBlank(context: Context): String? {
        if (!isLikelyFytHeadUnit()) return null
        val current = AirPlayPersistence.loadModel(context).trim()
        if (current.isNotEmpty()) return null
        return Build.MODEL.ifBlank { "Car Stereo" }
    }

    private fun defaultRectFor(width: Int, height: Int): Rect {
        // Matches common 1280×720 FYT launcher21 defaults (see CarLink launcher mod).
        if (width == 1024 && height == 600) {
            return Rect(165, 80, 1245, 520)
        }
        val bottomInset = (height * 0.14f).toInt().coerceAtLeast(72)
        return Rect(0, 0, width, height - bottomInset)
    }

    private fun systemProperty(key: String): String =
        runCatching {
            val c = Class.forName("android.os.SystemProperties")
            c.getMethod("get", String::class.java, String::class.java)
                .invoke(null, key, "") as String
        }.getOrDefault("")

    private fun setSystemProperty(key: String, value: String): Boolean =
        runCatching {
            val c = Class.forName("android.os.SystemProperties")
            c.getMethod("set", String::class.java, String::class.java)
                .invoke(null, key, value)
            true
        }.getOrDefault(false)
}
