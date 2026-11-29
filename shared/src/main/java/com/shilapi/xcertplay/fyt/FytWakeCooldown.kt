package com.shilapi.xcertplay.fyt

import android.content.Context
import android.os.SystemClock

/**
 * FYT sends `com.glsx.boot` and `com.fyt.boot` for the same ACC change, back to back.
 * The first off closes CarPlay; the copy is ignored. Each on replaces the wake time, and bring-up waits
 * out [cooldownMillis] from that latest wake.
 */
class FytWakeGate {
    private var offHandled = false
    private var wakeAtMillis = 0L

    /** True only for the first off since the last on. */
    fun noteOff(): Boolean {
        if (offHandled) return false
        offHandled = true
        return true
    }

    fun noteOn(nowMillis: Long) {
        offHandled = false
        wakeAtMillis = nowMillis
    }

    fun remaining(nowMillis: Long, cooldownMillis: Long): Long {
        if (wakeAtMillis == 0L || cooldownMillis <= 0L) return 0L
        return (wakeAtMillis + cooldownMillis - nowMillis).coerceAtLeast(0L)
    }
}

object FytWakeCooldown {
    const val DEFAULT_MILLIS = 3_500L
    const val MAX_MILLIS = 30_000L

    const val ACTION_FYT_OFF = "com.fyt.boot.ACCOFF"
    const val ACTION_GLSX_OFF = "com.glsx.boot.ACCOFF"
    const val ACTION_FYT_ON = "com.fyt.boot.ACCON"
    const val ACTION_GLSX_ON = "com.glsx.boot.ACCON"

    private const val PREFS = "diplay_fyt_acc"
    private const val KEY_GUARD = "disconnect"
    private const val KEY_COOLDOWN = "wake_cooldown_ms"

    private val gate = FytWakeGate()

    fun isOff(action: String?): Boolean = action == ACTION_FYT_OFF || action == ACTION_GLSX_OFF

    fun isOn(action: String?): Boolean = action == ACTION_FYT_ON || action == ACTION_GLSX_ON

    @Synchronized fun noteOff(): Boolean = gate.noteOff()

    @Synchronized fun noteOn(nowMillis: Long) = gate.noteOn(nowMillis)

    /** On for an FYT unit until the driver turns the guard off. */
    fun guardEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_GUARD, true)

    fun saveGuardEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_GUARD, enabled).apply()
    }

    fun cooldownMillis(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_COOLDOWN, DEFAULT_MILLIS)
            .coerceIn(0L, MAX_MILLIS)

    fun saveCooldownMillis(context: Context, millis: Long) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_COOLDOWN, millis.coerceIn(0L, MAX_MILLIS)).apply()
    }

    @Synchronized
    fun remainingMillis(context: Context, nowMillis: Long = SystemClock.elapsedRealtime()): Long {
        if (!FytPlatform.isFytUis8581a() || !guardEnabled(context)) return 0L
        return gate.remaining(nowMillis, cooldownMillis(context))
    }
}
