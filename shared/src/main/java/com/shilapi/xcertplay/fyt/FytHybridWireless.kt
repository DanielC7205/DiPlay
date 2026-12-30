package com.shilapi.xcertplay.fyt

import android.content.Context
import java.util.concurrent.Executors

/**
 * Hybrid mode: DiPlay runs wired CarPlay and stock CarLink keeps wireless CarPlay through FYT's native
 * `CarplayServer`. The native daemons own the iPhone's USB device whenever they run, so DiPlay stops them for a
 * wired session ([claimUsb]) and starts them again when the session ends or the iPhone has left USB
 * ([releaseUsb]). CarLink itself stays enabled. Needs root, like [FytNativeCarPlay].
 */
object FytHybridWireless {
    private const val PREFS = "diplay_fyt_wireless"
    private const val KEY_ENABLED = "fyt_hybrid_native_wireless"

    private val shell = Executors.newSingleThreadExecutor { Thread(it, "DiPlay-FYT-hybrid").apply { isDaemon = true } }
    @Volatile private var claimed = false

    fun enabled(context: Context): Boolean =
        FytPlatform.isFytUis8581a() &&
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun saveEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Before DiPlay opens the iPhone over USB. Repeated calls during one claim do nothing. */
    fun claimUsb(context: Context, log: (String) -> Unit) {
        if (!enabled(context) || claimed) return
        claimed = true
        val app = context.applicationContext
        shell.execute { log("FYT hybrid: native CarPlay stopped for wired DiPlay=${FytNativeCarPlay.stop(app)}") }
    }

    /** When DiPlay opens: a run that was killed during a claim left the daemons stopped. */
    fun recover(context: Context, log: (String) -> Unit) {
        if (!enabled(context) || claimed) return
        val app = context.applicationContext
        shell.execute { log("FYT hybrid: native CarPlay recovery=${FytNativeCarPlay.start(app)}") }
    }

    /** After DiPlay's wired session ends, so CarLink can take wireless CarPlay again. */
    fun releaseUsb(context: Context, log: (String) -> Unit) {
        if (!claimed) return
        claimed = false
        val app = context.applicationContext
        shell.execute { log("FYT hybrid: native CarPlay started for CarLink wireless=${FytNativeCarPlay.start(app)}") }
    }
}
